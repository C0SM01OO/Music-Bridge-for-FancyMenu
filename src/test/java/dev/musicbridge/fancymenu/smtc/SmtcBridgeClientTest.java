package dev.musicbridge.fancymenu.smtc;

import dev.musicbridge.fancymenu.model.RepeatMode;
import dev.musicbridge.fancymenu.smtc.HelperException.Reason;
import dev.musicbridge.fancymenu.smtc.HelperStatus.State;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BooleanSupplier;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The complete client with fake helpers, which are processes of their own. */
class SmtcBridgeClientTest {

    private static final int TIMEOUT_MS = 10_000;

    @TempDir
    Path directory;

    /** Added to the real time, so that a test does not have to wait for a restart. */
    private final AtomicLong skippedMs = new AtomicLong();
    private FakeLauncher launcher;
    private SmtcBridgeClient client;
    private volatile int timeoutMs = TIMEOUT_MS;
    private int startTimeoutMs = SmtcBridgeClient.START_TIMEOUT_MS;

    private void open(String... rules) {
        open(List.<String[]>of(rules));
    }

    private void open(List<String[]> rulesPerStart) {
        this.launcher = new FakeLauncher(this.directory, rulesPerStart);
        this.client = client(this.launcher);
    }

    private SmtcBridgeClient client(HelperLauncher usedLauncher) {
        return new SmtcBridgeClient(usedLauncher, () -> this.timeoutMs,
                () -> TimeUnit.NANOSECONDS.toMillis(System.nanoTime()) + this.skippedMs.get(), this.startTimeoutMs);
    }

    @AfterEach
    void nothingIsLeftBehind() throws Exception {
        this.client.closeAndWait(Duration.ofSeconds(10));
        if (this.launcher != null) {
            this.launcher.assertNothingIsRunning();
        }
        TestThreads.assertNoneLeft();
    }

    private static <T> T get(CompletableFuture<T> future) throws Exception {
        return future.get(20, TimeUnit.SECONDS);
    }

    private static Reason failure(CompletableFuture<?> future) {
        ExecutionException exception = assertThrows(ExecutionException.class, () -> get(future));
        return HelperException.reasonOf(exception);
    }

    private static String title(List<PlayerSession> sessions) {
        return sessions.get(0).track().orElseThrow().title();
    }

    private static void await(BooleanSupplier condition) throws InterruptedException {
        long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (!condition.getAsBoolean()) {
            assertTrue(System.nanoTime() < end, "the expected state was not reached");
            Thread.sleep(5);
        }
    }

    private List<String> commands() {
        return this.launcher.requests().stream().map(line -> line.replaceAll(".*\"cmd\":\"(\\w+)\".*", "$1")).toList();
    }

    // --- normal use ---

    @Test
    void helperStartsWithTheFirstRequest() throws Exception {
        open();
        assertEquals(State.IDLE, this.client.status().state());
        assertEquals(0, this.launcher.starts());

        List<PlayerSession> sessions = get(this.client.readSessions());
        assertEquals(List.of("s1", "s2"), sessions.stream().map(session -> session.ref().id()).toList());
        assertEquals(new HelperStatus(State.RUNNING, Optional.empty()), this.client.status());
        assertEquals("read 2", title(get(this.client.readSessions())));
        assertEquals(1, this.launcher.starts());
    }

    /** What was sent with an action, in the order of the requests. */
    private static List<String> fields(List<String> requests, String action, String field) {
        return requests.stream().filter(line -> line.contains("\"action\":\"" + action + "\""))
                .map(line -> Pattern.compile(field).matcher(line).results().findAny().orElseThrow().group()).toList();
    }

    @Test
    void everyKindOfRequestReachesTheHelper() throws Exception {
        open();
        SessionRef session = get(this.client.readSessions()).get(0).ref();

        assertEquals("key-read-1", get(this.client.readCover(session, "key-read-1")).trackKey());
        for (PlayerAction action : PlayerAction.values()) {
            get(this.client.control(session, action));
        }
        for (RepeatMode mode : RepeatMode.values()) {
            get(this.client.setRepeat(session, mode));
        }
        get(this.client.setShuffle(session, true));
        get(this.client.setShuffle(session, false));
        get(this.client.seek(session, Duration.ofSeconds(75)));

        List<String> requests = this.launcher.requests();
        assertTrue(requests.get(2).contains("\"trackKey\":\"key-read-1\""));
        assertEquals(List.of("\"repeat\":\"none\"", "\"repeat\":\"track\"", "\"repeat\":\"list\""),
                fields(requests, "setRepeat", "\"repeat\":\"\\w+\""));
        assertEquals(List.of("\"shuffle\":true", "\"shuffle\":false"), fields(requests, "setShuffle", "\"shuffle\":\\w+"));
        for (String action : List.of("play", "pause", "playPause", "next", "previous")) {
            assertEquals(1, requests.stream().filter(line -> line.contains("\"action\":\"" + action + "\"")).count());
        }
        assertTrue(requests.get(requests.size() - 1).contains("\"positionMs\":75000"));
        assertTrue(requests.stream().filter(line -> line.contains("control"))
                .allMatch(line -> line.contains("\"sessionId\":\"s1\"")));
    }

    @Test
    void waitingReadsShareOneRequest() throws Exception {
        open("getState#1=delay:400");
        CompletableFuture<List<PlayerSession>> first = this.client.readSessions();
        await(() -> this.launcher.requests("getState") == 1);
        CompletableFuture<List<PlayerSession>> second = this.client.readSessions();
        CompletableFuture<List<PlayerSession>> third = this.client.readSessions();

        assertEquals("read 1", title(get(first)));
        assertEquals("read 2", title(get(second)));
        assertEquals("read 2", title(get(third)));
        assertEquals(2, this.launcher.requests("getState"));
    }

    @Test
    void callersOfASharedRequestCannotDisturbEachOther() throws Exception {
        open("getState#1=delay:400");
        this.client.readSessions();
        await(() -> this.launcher.requests("getState") == 1);
        CompletableFuture<List<PlayerSession>> cancelled = this.client.readSessions();
        CompletableFuture<List<PlayerSession>> other = this.client.readSessions();
        cancelled.cancel(true);

        assertEquals("read 2", title(get(other)));
    }

    @Test
    void commandsGoFirst() throws Exception {
        open("getState#2=delay:400");
        SessionRef session = get(this.client.readSessions()).get(0).ref();
        CompletableFuture<?> running = this.client.readSessions();
        await(() -> this.launcher.requests("getState") == 2);
        CompletableFuture<?> cover = this.client.readCover(session, "key");
        CompletableFuture<?> command = this.client.control(session, PlayerAction.NEXT);
        get(CompletableFuture.allOf(running, cover, command));

        assertEquals(List.of("hello", "getState", "getState", "control", "getCover"), commands());
    }

    @Test
    void tooManyWaitingRequestsAreRejectedAtOnce() throws Exception {
        open("getState#2=delay:600");
        SessionRef session = get(this.client.readSessions()).get(0).ref();
        this.client.readSessions();
        await(() -> this.launcher.requests("getState") == 2);

        List<CompletableFuture<?>> accepted = new ArrayList<>();
        for (int i = 0; i < SmtcBridgeClient.MAX_COMMANDS; i++) {
            accepted.add(this.client.control(session, PlayerAction.NEXT));
        }
        for (int i = 0; i < SmtcBridgeClient.MAX_READS; i++) {
            accepted.add(this.client.readCover(session, "key" + i));
        }
        CompletableFuture<?> command = this.client.control(session, PlayerAction.NEXT);
        CompletableFuture<?> cover = this.client.readCover(session, "key");
        assertTrue(command.isDone() && cover.isDone());
        assertEquals(Reason.OVERLOADED, failure(command));
        assertEquals(Reason.OVERLOADED, failure(cover));
        for (CompletableFuture<?> future : accepted) {
            get(future);
        }
    }

    @Test
    void commandThatHasWaitedForTooLongIsNotSent() throws Exception {
        open("getState#2=delay:300");
        SessionRef session = get(this.client.readSessions()).get(0).ref();
        this.client.readSessions();
        await(() -> this.launcher.requests("getState") == 2);
        CompletableFuture<?> command = this.client.control(session, PlayerAction.NEXT);
        this.skippedMs.addAndGet(SmtcBridgeClient.COMMAND_LIFETIME_MS + 1);

        assertEquals(Reason.OVERLOADED, failure(command));
        assertEquals(0, this.launcher.requests("control"));
    }

    @Test
    void errorOfThePlayerDoesNotRestartTheHelper() throws Exception {
        open("control=error:UNSUPPORTED", "getCover=error:NO_COVER");
        SessionRef session = get(this.client.readSessions()).get(0).ref();
        for (int i = 0; i < 10; i++) {
            assertEquals(Reason.UNSUPPORTED, failure(this.client.control(session, PlayerAction.NEXT)));
            assertEquals(Reason.NO_COVER, failure(this.client.readCover(session, "key")));
        }

        get(this.client.readSessions());
        assertEquals(1, this.launcher.starts());
        assertEquals(State.RUNNING, this.client.status().state());
    }

    /** Such a picture must not appear next to the wrong title. It is no reason to restart the helper, though. */
    @Test
    void coverOfAnotherTrackIsRejected() throws Exception {
        String answer = "{\"v\":1,\"id\":3,\"ok\":true,\"type\":\"cover\",\"trackKey\":\"other\",\"mime\":\"image/png\","
                + "\"dataBase64\":\"AQID\"}";
        open("getCover=raw:" + Base64.getEncoder().encodeToString(answer.getBytes(StandardCharsets.UTF_8)));
        SessionRef session = get(this.client.readSessions()).get(0).ref();
        assertEquals(Reason.TRACK_CHANGED, failure(this.client.readCover(session, "key")));

        get(this.client.readSessions());
        assertEquals(1, this.launcher.starts());
    }

    // --- failures and restarts ---

    /** The first start can take long, for example because of an antivirus program. Later answers are fast. */
    @Test
    void theHelperMayStartSlowly() throws Exception {
        this.timeoutMs = 500;
        open("hello=delay:1500");
        assertEquals("read 1", title(get(this.client.readSessions())));
        assertEquals(1, this.launcher.starts());
    }

    /** Whoever allows more time for answers also allows it for the start. */
    @Test
    void theLongerOfBothTimeoutsCountsForTheStart() throws Exception {
        this.startTimeoutMs = 200;
        open("hello=delay:1500");
        assertEquals("read 1", title(get(this.client.readSessions())));
    }

    @Test
    void crashedHelperIsRestartedAfterAMoment() throws Exception {
        open("getState#2=exit:5");
        SessionRef old = get(this.client.readSessions()).get(0).ref();
        assertEquals(Reason.CONNECTION_LOST, failure(this.client.readSessions()));
        assertEquals(new HelperStatus(State.WAITING, Optional.of(Reason.CONNECTION_LOST)), this.client.status());
        assertEquals(Reason.NOT_RUNNING, failure(this.client.readSessions()));
        assertEquals(1, this.launcher.starts());

        this.skippedMs.addAndGet(1_000);
        SessionRef current = get(this.client.readSessions()).get(0).ref();
        assertEquals(2, this.launcher.starts());
        assertEquals(new HelperStatus(State.RUNNING, Optional.empty()), this.client.status());
        assertFalse(current.equals(old), "the ids of two starts must not be confused");
    }

    @Test
    void crashIsNoticedWithoutARequest() throws Exception {
        open();
        get(this.client.readSessions());
        this.launcher.process(0).destroyForcibly();

        await(() -> this.client.status().state() == State.WAITING);
        assertEquals(Optional.of(Reason.CONNECTION_LOST), this.client.status().problem());
    }

    @Test
    void commandForASessionOfAPreviousStartIsNotSent() throws Exception {
        open("getState#2=exit:5");
        SessionRef old = get(this.client.readSessions()).get(0).ref();
        failure(this.client.readSessions());
        this.skippedMs.addAndGet(1_000);
        get(this.client.readSessions());

        assertEquals(Reason.NO_SESSION, failure(this.client.control(old, PlayerAction.NEXT)));
        assertEquals(Reason.NO_SESSION, failure(this.client.readCover(old, "key")));
        assertEquals(0, this.launcher.requests("control") + this.launcher.requests("getCover"));
    }

    @Test
    void commandIsNeverSentTwice() throws Exception {
        open("control=exit:1");
        SessionRef session = get(this.client.readSessions()).get(0).ref();
        assertEquals(Reason.CONNECTION_LOST, failure(this.client.control(session, PlayerAction.NEXT)));
        this.skippedMs.addAndGet(1_000);
        get(this.client.readSessions());

        assertEquals(1, this.launcher.requests("control"));
    }

    @Test
    void helperThatHangsIsReplaced() throws Exception {
        open(List.of(new String[]{"getState=silent", "eof=ignore"}, new String[0]));
        this.timeoutMs = 100;
        assertEquals(Reason.NO_ANSWER, failure(this.client.readSessions()));
        this.skippedMs.addAndGet(HelperConnection.MAX_WORK_MS);
        assertEquals(Reason.CONNECTION_LOST, failure(this.client.readSessions()));
        assertTrue(this.launcher.process(0).waitFor(5, TimeUnit.SECONDS), "a helper that hangs must be ended");

        this.timeoutMs = TIMEOUT_MS;
        this.skippedMs.addAndGet(1_000);
        assertEquals("read 1", title(get(this.client.readSessions())));
    }

    /**
     * A request that fails inside the mod says nothing about the helper. Otherwise a helper that hangs would go
     * unnoticed, and the requests it does not read would fill the pipe until writing blocks for ever.
     */
    @Test
    void requestsThatWereNotSentDoNotHideAHelperThatHangs() throws Exception {
        open("getState=silent", "eof=ignore");
        this.timeoutMs = 100;
        SessionRef unknown = new SessionRef(0, "s1");
        List<Reason> reasons = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            reasons.add(failure(this.client.readSessions()));
            if (i < 2) {
                assertEquals(Reason.NO_SESSION, failure(this.client.control(unknown, PlayerAction.NEXT)));
                this.skippedMs.addAndGet(HelperConnection.MAX_WORK_MS / 2);
            }
        }

        assertEquals(List.of(Reason.NO_ANSWER, Reason.NO_ANSWER, Reason.CONNECTION_LOST), reasons);
    }

    @Test
    void helperThatAlwaysFailsIsGivenUpUntilTheUserRetries() throws Exception {
        open("hello=exit:1");
        for (int i = 1; i <= RestartPolicy.MAX_FAILURES; i++) {
            assertEquals(Reason.CONNECTION_LOST, failure(this.client.readSessions()));
            assertEquals(i, this.launcher.starts());
            this.skippedMs.addAndGet(RestartPolicy.MAX_DELAY_MS);
        }
        assertEquals(new HelperStatus(State.FAILED, Optional.of(Reason.CONNECTION_LOST)), this.client.status());

        assertEquals(Reason.NOT_RUNNING, failure(this.client.readSessions()));
        assertEquals(RestartPolicy.MAX_FAILURES, this.launcher.starts());
        this.client.retry();
        await(() -> this.client.status().state() == State.IDLE);
        assertEquals(Reason.CONNECTION_LOST, failure(this.client.readSessions()));
        assertEquals(RestartPolicy.MAX_FAILURES + 1, this.launcher.starts());
        assertEquals(State.WAITING, this.client.status().state());
    }

    @ParameterizedTest
    @ValueSource(strings = {"hello=silent", "hello=error:INTERNAL", "hello=raw:e30=", "hello=exit:0"})
    void helperThatDoesNotIntroduceItselfIsNotUsed(String rule) throws Exception {
        this.launcher = new FakeLauncher(this.directory, rule, "eof=ignore");
        this.client = new SmtcBridgeClient(this.launcher, () -> 500, () -> 0, 2_000);

        failure(this.client.readSessions());
        assertEquals(State.WAITING, this.client.status().state());
        assertEquals(0, this.launcher.requests("getState"));
        this.launcher.assertNothingIsRunning();
    }

    @Test
    void blockedHelperIsNotStartedAgain() throws Exception {
        AtomicInteger starts = new AtomicInteger();
        this.client = client(() -> {
            starts.incrementAndGet();
            throw new HelperException(Reason.BLOCKED, "blocked");
        });

        assertEquals(Reason.BLOCKED, failure(this.client.readSessions()));
        assertEquals(new HelperStatus(State.FAILED, Optional.of(Reason.BLOCKED)), this.client.status());
        this.skippedMs.addAndGet(RestartPolicy.WINDOW_MS);
        assertEquals(Reason.NOT_RUNNING, failure(this.client.readSessions()));
        assertEquals(1, starts.get());
    }

    /** Whatever happens inside the client, nobody may wait for an answer for ever. */
    @Test
    void unexpectedErrorsNeverLeaveAFutureOpen() throws Exception {
        for (Throwable problem : List.of(new IllegalStateException("secret"), new OutOfMemoryError("secret"),
                new StackOverflowError(), new NoClassDefFoundError("secret"))) {
            HelperLauncher failing = () -> {
                if (problem instanceof Error error) {
                    throw error;
                }
                throw (RuntimeException) problem;
            };
            try (SmtcBridgeClient broken = client(failing)) {
                assertEquals(Reason.INTERNAL, failure(broken.readSessions()), problem.toString());
                assertEquals(State.FAILED, broken.status().state(), problem.toString());
                assertEquals(Reason.NOT_RUNNING, failure(broken.readSessions()), problem.toString());
            }
        }
        this.client = client(() -> null);
        failure(this.client.readSessions());
    }

    // --- closing ---

    @Test
    void closingCompletesEverythingThatIsWaiting() throws Exception {
        open("getState#2=silent");
        SessionRef session = get(this.client.readSessions()).get(0).ref();
        List<CompletableFuture<?>> futures = new ArrayList<>(List.of(this.client.readSessions()));
        await(() -> this.launcher.requests("getState") == 2);
        futures.add(this.client.readSessions());
        futures.add(this.client.readCover(session, "key"));
        futures.add(this.client.control(session, PlayerAction.NEXT));
        this.client.close();
        futures.add(this.client.readSessions());

        for (CompletableFuture<?> future : futures) {
            assertEquals(Reason.CLOSED, failure(future));
        }
        await(() -> this.client.status().state() == State.CLOSED);
        assertEquals(0, this.launcher.requests("control"));
    }

    @Test
    void closingLetsTheHelperEndByItself() throws Exception {
        open();
        get(this.client.readSessions());
        this.client.close();

        assertEquals(0, this.launcher.process(0).waitFor());
        assertEquals(1, this.launcher.requests("shutdown"));
    }

    @Test
    void closingEndsAHelperThatRefusesToEnd() throws Exception {
        open("shutdown=silent", "eof=ignore");
        get(this.client.readSessions());
        long start = System.nanoTime();
        this.client.closeAndWait(Duration.ofMillis(200));

        this.launcher.assertNothingIsRunning();
        assertTrue(TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start) < 3_000);
    }

    @Test
    void closingWithoutAHelperStartsNone() throws Exception {
        open();
        this.client.close();
        this.client.close();
        this.client.closeAndWait(Duration.ofSeconds(5));

        assertEquals(State.CLOSED, this.client.status().state());
        assertEquals(Reason.CLOSED, failure(this.client.readSessions()));
        assertEquals(0, this.launcher.starts());
    }

    @Test
    void closingDuringTheStartLeavesNoHelperBehind() throws Exception {
        for (int i = 0; i < 6; i++) {
            open("hello=delay:200");
            CompletableFuture<?> read = this.client.readSessions();
            Thread.sleep(i * 60L);
            this.client.closeAndWait(Duration.ofSeconds(10));

            assertTrue(read.isDone());
            this.launcher.assertNothingIsRunning();
        }
    }

    @Test
    void canBeOpenedAndClosedAgainAndAgain() throws Exception {
        for (int i = 0; i < 6; i++) {
            open();
            get(this.client.readSessions());
            this.client.closeAndWait(Duration.ofSeconds(10));
            this.launcher.assertNothingIsRunning();
            TestThreads.assertNoneLeft();
        }
    }

    @Test
    void manyThreadsAndCrashesLeaveNoFutureOpen() throws Exception {
        open(List.of(new String[]{"getState#20=exit:1"}, new String[]{"getCover#5=exit:1"},
                new String[]{"control#9=raw:e30="}, new String[0]));
        ExecutorService threads = Executors.newFixedThreadPool(8);
        long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(15);
        List<Future<List<CompletableFuture<?>>>> results = new ArrayList<>();
        for (int thread = 0; thread < 8; thread++) {
            results.add(threads.submit(() -> {
                List<CompletableFuture<?>> futures = new ArrayList<>();
                for (int i = 0; this.launcher.starts() < 4 && System.nanoTime() < end || i < 50; i++) {
                    SessionRef session = new SessionRef(ThreadLocalRandom.current().nextInt(1, 5), "s1");
                    futures.add(switch (i % 4) {
                        case 0 -> this.client.control(session, PlayerAction.NEXT);
                        case 1 -> this.client.readCover(session, "key");
                        default -> this.client.readSessions();
                    });
                    this.skippedMs.addAndGet(20);
                    Thread.sleep(1);
                }
                return futures;
            }));
        }
        List<CompletableFuture<?>> all = new ArrayList<>();
        for (Future<List<CompletableFuture<?>>> result : results) {
            all.addAll(result.get(25, TimeUnit.SECONDS));
        }
        threads.shutdown();
        this.client.closeAndWait(Duration.ofSeconds(10));

        assertTrue(all.stream().allMatch(CompletableFuture::isDone));
        assertTrue(all.stream().anyMatch(future -> !future.isCompletedExceptionally()));
        assertEquals(4, this.launcher.starts(), "every crash leads to one restart");
    }
}
