package dev.musicbridge.fancymenu.smtc;

import dev.musicbridge.fancymenu.smtc.HelperException.Reason;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Installs and starts the real helper from the resources of the mod. Only "hello" and "shutdown" are ever sent. */
@EnabledOnOs(OS.WINDOWS)
class WindowsHelperLauncherTest {

    private static final int TIMEOUT_MS = 20_000;

    @TempDir
    Path directory;

    private final List<Process> processes = new ArrayList<>();

    @AfterEach
    void endPrograms() throws Exception {
        for (Process process : this.processes) {
            process.destroyForcibly().waitFor();
        }
        TestThreads.assertNoneLeft();
        TestFiles.deleteContent(this.directory);
    }

    private Process launch() throws HelperException {
        Process process = new WindowsHelperLauncher(HelperPackage.class::getResourceAsStream, this.directory).launch();
        this.processes.add(process);
        return process;
    }

    @Test
    void packedHelperIsInstalledAnswersAndEnds() throws Exception {
        Process process = launch();
        HelperConnection connection = new HelperConnection(process, () -> { }, System::currentTimeMillis);

        String version = HelperProtocol.helperVersion(connection.ask("hello", Map.of(), TIMEOUT_MS));
        assertTrue(version.matches("\\d+\\.\\d+\\.\\d+.*"), version);
        connection.close(TIMEOUT_MS);
        assertEquals(0, process.exitValue(), "the helper has to end by itself");
    }

    @Test
    void theHelperKnowsWhichProcessIsTheGame() {
        ProcessHandle game = ProcessHandle.current();
        assertEquals(List.of("--parent-pid", Long.toString(game.pid()),
                "--parent-start", Long.toString(game.info().startInstant().orElseThrow().toEpochMilli())),
                WindowsHelperLauncher.gameArguments(game));
    }

    /** What runs is what was compiled: the program in the mod, the installed one and the build result are the same. */
    @Test
    void installedProgramIsTheCompiledOne() throws Exception {
        Process process = launch();
        Path running = Path.of(process.info().command().orElseThrow());

        assertTrue(running.startsWith(this.directory.toRealPath()) || running.startsWith(this.directory), "location");
        assertArrayEquals(Files.readAllBytes(Path.of(LineProcess.program("fmmb.test.helper"))),
                Files.readAllBytes(running));
    }

    @Test
    void severalGamesCanUseTheSameHelper() throws Exception {
        List<HelperConnection> connections = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            connections.add(new HelperConnection(launch(), () -> { }, System::currentTimeMillis));
        }
        for (HelperConnection connection : connections) {
            HelperProtocol.helperVersion(connection.ask("hello", Map.of(), TIMEOUT_MS));
        }
        connections.get(0).close(TIMEOUT_MS);
        assertFalse(this.processes.get(0).isAlive());
        HelperProtocol.helperVersion(connections.get(1).ask("hello", Map.of(), TIMEOUT_MS));
        for (HelperConnection connection : connections) {
            connection.close(TIMEOUT_MS);
        }
    }

    @Test
    void repeatedStartsLeaveNothingBehind() throws Exception {
        for (int i = 0; i < 10; i++) {
            Process process = launch();
            HelperConnection connection = new HelperConnection(process, () -> { }, System::currentTimeMillis);
            HelperProtocol.helperVersion(connection.ask("hello", Map.of(), TIMEOUT_MS));
            connection.close(TIMEOUT_MS);
            assertTrue(process.waitFor(1, TimeUnit.SECONDS));
        }
    }

    @Test
    void fileThatIsNotAProgramIsBlockedForGood() {
        byte[] text = "this is not a program".getBytes(StandardCharsets.UTF_8);
        Function<String, InputStream> resources = name -> new ByteArrayInputStream(name.equals(HelperPackage.PROGRAM)
                ? text : ("sha256=" + HelperPackage.sha256(text)).getBytes(StandardCharsets.US_ASCII));

        HelperException exception = assertThrows(HelperException.class,
                () -> new WindowsHelperLauncher(resources, this.directory).launch());
        assertEquals(Reason.BLOCKED, exception.reason());
        assertFalse(exception.getMessage().contains(this.directory.getFileName().toString()), "no paths in messages");
    }

    @ParameterizedTest
    @CsvSource({"5,START_FAILED", "32,START_FAILED", "193,BLOCKED", "225,BLOCKED", "226,BLOCKED", "1260,BLOCKED",
            "4551,BLOCKED"})
    void windowsErrorsAreTranslated(int code, Reason expected) {
        HelperException exception = WindowsHelperLauncher.startFailure(new IOException(
                "Cannot run program \"C:\\Users\\name\\x.exe\": CreateProcess error=" + code + ", text"));

        assertEquals(expected, exception.reason());
        assertFalse(exception.getMessage().contains("Users"), "no paths in messages");
    }

    @Test
    void otherStartErrorsAreNotFinal() {
        assertEquals(Reason.START_FAILED, WindowsHelperLauncher.startFailure(new IOException("C:\\Users")).reason());
        assertEquals(Reason.START_FAILED, WindowsHelperLauncher.startFailure(new IOException()).reason());
    }
}
