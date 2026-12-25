package dev.musicbridge.fancymenu.smtc;

import com.google.gson.JsonObject;
import dev.musicbridge.fancymenu.smtc.HelperException.Reason;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Base64;
import java.util.Map;
import java.util.OptionalInt;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** One connection to a fake helper, which is a process of its own. */
class HelperConnectionTest {

    private static final int PATIENT_MS = 10_000;

    @TempDir
    Path directory;

    private final CountDownLatch lost = new CountDownLatch(1);
    private final AtomicLong skippedMs = new AtomicLong();
    private FakeLauncher launcher;
    private HelperConnection connection;

    private void connect(String... rules) throws Exception {
        this.launcher = new FakeLauncher(this.directory, rules);
        this.connection = new HelperConnection(this.launcher.launch(), this.lost::countDown,
                () -> TimeUnit.NANOSECONDS.toMillis(System.nanoTime()) + this.skippedMs.get());
    }

    @AfterEach
    void nothingIsLeftBehind() throws Exception {
        this.connection.kill();
        this.launcher.assertNothingIsRunning();
        TestThreads.assertNoneLeft();
    }

    private JsonObject ask(String command, int timeoutMs) throws Exception {
        return this.connection.ask(command, Map.of(), timeoutMs);
    }

    private Reason failure(String command, int timeoutMs) {
        return assertThrows(HelperException.class, () -> ask(command, timeoutMs)).reason();
    }

    @Test
    void everyRequestGetsItsAnswer() throws Exception {
        connect();

        assertEquals("fake", HelperProtocol.helperVersion(ask("hello", PATIENT_MS)));
        assertEquals(2, HelperProtocol.sessions(ask("getState", PATIENT_MS), 1).size());
        assertEquals("read 2", HelperProtocol.sessions(ask("getState", PATIENT_MS), 1).get(0).track().orElseThrow()
                .title());
        assertNull(this.connection.problem());
    }

    @Test
    void errorOfTheHelperOnlyAffectsItsRequest() throws Exception {
        connect("control=error:UNSUPPORTED", "getCover=error:SOMETHING_NEW");

        HelperException unsupported = assertThrows(HelperException.class, () -> ask("control", PATIENT_MS));
        assertEquals(Reason.UNSUPPORTED, unsupported.reason());
        assertFalse(unsupported.getMessage().contains("secret"), "the text of the helper stays out of the log");
        assertEquals(Reason.HELPER_ERROR, failure("getCover", PATIENT_MS));
        assertNull(this.connection.problem());
        ask("getState", PATIENT_MS);
    }

    @Test
    void lateAnswerIsIgnored() throws Exception {
        connect("getState#1=delay:800");
        ask("hello", PATIENT_MS);

        assertEquals(Reason.NO_ANSWER, failure("getState", 100));
        assertEquals("read 2", HelperProtocol.sessions(ask("getState", PATIENT_MS), 1).get(0).track().orElseThrow()
                .title());
        assertNull(this.connection.problem());
    }

    @Test
    void helperThatDoesNotAnswerAnyMoreIsGivenUp() throws Exception {
        connect("getState=silent");
        ask("hello", PATIENT_MS);

        assertEquals(Reason.NO_ANSWER, failure("getState", 100));
        this.skippedMs.addAndGet(HelperConnection.MAX_WORK_MS / 2);
        assertEquals(Reason.NO_ANSWER, failure("getState", 100));
        this.skippedMs.addAndGet(HelperConnection.MAX_WORK_MS / 2);
        assertEquals(Reason.CONNECTION_LOST, failure("getState", 100));
        assertTrue(this.lost.await(5, TimeUnit.SECONDS));
        assertEquals(Reason.CONNECTION_LOST, failure("hello", PATIENT_MS));
        assertEquals(4, this.launcher.requests().size(), "a lost connection must not be used any more");
    }

    /** A slow player and a short timeout in the settings must not lead to one restart after the other. */
    @Test
    void slowHelperIsNotGivenUp() throws Exception {
        connect("getState#1=delay:900", "getState#2=delay:900");
        ask("hello", PATIENT_MS);

        for (int i = 0; i < 5; i++) {
            assertEquals(Reason.NO_ANSWER, failure("getState", 50));
        }
        this.skippedMs.addAndGet(HelperConnection.MAX_WORK_MS - 2_000);
        assertEquals("read 6", HelperProtocol.sessions(ask("getState", PATIENT_MS), 1).get(0).track().orElseThrow()
                .title());
        assertNull(this.connection.problem());
    }

    /** Otherwise the pipe would be full at some point, and writing would block. */
    @Test
    void tooManyUnansweredRequestsAreNotAccepted() throws Exception {
        connect("getState=silent");
        ask("hello", PATIENT_MS);

        for (int i = 1; i < HelperConnection.MAX_UNANSWERED; i++) {
            assertEquals(Reason.NO_ANSWER, failure("getState", 20));
        }
        assertEquals(Reason.CONNECTION_LOST, failure("getState", 20));
    }

    @Test
    void skippedAnswerBreaksTheProtocol() throws Exception {
        connect("getState#1=silent");
        ask("hello", PATIENT_MS);

        assertEquals(Reason.NO_ANSWER, failure("getState", 100));
        assertEquals(Reason.INVALID_ANSWER, failure("getState", PATIENT_MS));
    }

    @Test
    void answerNobodyAskedForBreaksTheProtocol() throws Exception {
        connect("hello=twice");
        ask("hello", PATIENT_MS);

        assertTrue(this.lost.await(5, TimeUnit.SECONDS));
        assertEquals(Reason.INVALID_ANSWER, this.connection.problem().reason());
    }

    static Stream<String> brokenLines() {
        return Stream.of("", "broken", "[]", "{}", "null", "{\"v\":1", "{\"v\":2,\"id\":1,\"ok\":true}",
                "{\"v\":1,\"id\":null,\"ok\":true}", "{\"v\":1,\"id\":7,\"ok\":true}", "{\"v\":1,\"id\":1}",
                "{\"v\":1,\"id\":1,\"ok\":false}", "{\"v\":1,\"id\":1,\"ok\":true} {}");
    }

    @ParameterizedTest
    @MethodSource("brokenLines")
    void brokenAnswerEndsTheConnectionAtOnce(String line) throws Exception {
        connect("hello=raw:" + Base64.getEncoder().encodeToString(line
                .getBytes(StandardCharsets.UTF_8)));

        assertEquals(Reason.INVALID_ANSWER, failure("hello", PATIENT_MS));
        assertTrue(this.lost.await(5, TimeUnit.SECONDS));
    }

    @Test
    void answerThatIsNotUtf8EndsTheConnection() throws Exception {
        connect("hello=raw:" + Base64.getEncoder().encodeToString(new byte[]{'{', (byte) 0xC3, 0x28, '}'}));

        assertEquals(Reason.INVALID_ANSWER, failure("hello", PATIENT_MS));
    }

    @Test
    void endlessLineEndsTheConnection() throws Exception {
        connect("hello=flood:" + 2 * HelperProtocol.MAX_ANSWER_BYTES);

        assertEquals(Reason.INVALID_ANSWER, failure("hello", PATIENT_MS));
    }

    @Test
    void crashIsNoticedWithoutWaitingForTheTimeout() throws Exception {
        connect("getState=exit:3");
        ask("hello", PATIENT_MS);

        long start = System.nanoTime();
        assertEquals(Reason.CONNECTION_LOST, failure("getState", 25_000));
        assertTrue(TimeUnit.NANOSECONDS.toSeconds(System.nanoTime() - start) < 10);
        assertEquals(OptionalInt.of(3), this.connection.exitCode());
    }

    @Test
    void manyMessagesDoNotBlockTheHelper() throws Exception {
        connect("hello=stderr:20000");

        assertEquals("fake", HelperProtocol.helperVersion(ask("hello", PATIENT_MS)));
    }

    @Test
    void closingEndsTheHelperInAnOrderlyWay() throws Exception {
        connect();
        ask("hello", PATIENT_MS);
        this.connection.close(PATIENT_MS);

        assertEquals(0, this.launcher.process(0).waitFor(), "the helper has to end by itself");
        assertEquals(1, this.launcher.requests("shutdown"));
        assertEquals(Reason.CONNECTION_LOST, failure("hello", PATIENT_MS));
    }

    @ParameterizedTest
    @ValueSource(strings = {"shutdown=silent", "shutdown=exit:1"})
    void closingEndsEveryHelper(String rule) throws Exception {
        connect(rule, "eof=ignore");
        ask("hello", PATIENT_MS);
        this.connection.close(300);

        this.launcher.assertNothingIsRunning();
    }
}
