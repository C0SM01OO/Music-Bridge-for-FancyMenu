package dev.musicbridge.fancymenu.smtc;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import static dev.musicbridge.fancymenu.smtc.HelperProcess.requireOk;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The real helper must never outlive the game, whatever happens to it. Only "hello" is sent. What the mod does when it
 * is closed is part of {@link SmtcBridgeClientTest} and {@link WindowsHelperLauncherTest}.
 */
@EnabledOnOs(OS.WINDOWS)
class HelperShutdownTest {

    private static final int END_SECONDS = 10;

    @TempDir
    Path directory;

    @AfterEach
    void deletePrograms() throws Exception {
        TestFiles.deleteContent(this.directory);
    }

    /** Starts the real helper in the same way as the mod. */
    private static HelperProcess helperFor(ProcessHandle game) throws IOException {
        return new HelperProcess(WindowsHelperLauncher.gameArguments(game).toArray(String[]::new));
    }

    @Test
    void closedStdinEndsTheHelperWhileTheGameIsRunning() throws Exception {
        try (HelperProcess helper = helperFor(ProcessHandle.current())) {
            requireOk(helper.ask("hello", Map.of()));
            helper.process.getOutputStream().close();
            assertEquals(0, helper.awaitExit());
        }
    }

    /** This test keeps stdin open, like a program that has inherited it. Only the watched process can end the helper. */
    @Test
    void killedGameEndsTheHelperAlthoughStdinStaysOpen() throws Exception {
        Process game = new ProcessBuilder("ping", "-n", "60", "127.0.0.1")
                .redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
        try (HelperProcess helper = helperFor(game.toHandle())) {
            requireOk(helper.ask("hello", Map.of()));
            assertTrue(helper.process.isAlive());

            game.destroyForcibly().waitFor();
            assertEquals(0, helper.awaitExit());
        } finally {
            game.destroyForcibly();
        }
    }

    @Test
    void helperEndsAtOnceIfTheGameIsAlreadyGone() throws Exception {
        Process game = new ProcessBuilder("cmd", "/c", "exit").start();
        long pid = game.pid();
        game.waitFor();
        try (HelperProcess helper = new HelperProcess("--parent-pid", Long.toString(pid))) {
            assertEquals(0, helper.awaitExit());
        }
    }

    /** Windows can give the number of the game to a new program before the helper looks at it. */
    @Test
    void helperEndsAtOnceIfTheNumberBelongsToAnotherProgram() throws Exception {
        try (HelperProcess helper = new HelperProcess("--parent-pid", Long.toString(ProcessHandle.current().pid()),
                "--parent-start", "1766380000000")) {
            assertEquals(0, helper.awaitExit());
        }
    }

    /** The mod asks the helper to end and waits for it, although Java is already shutting down. */
    @Test
    void normalEndOfTheGameClosesTheHelperInAnOrderlyWay() throws Exception {
        try (LineProcess game = startGame("service")) {
            ProcessHandle helper = helperOf(game);
            assertEquals(0, game.awaitExit());
            assertTrue(helper == null || !helper.isAlive(), "the game has waited for the helper");
            Path log = this.directory.resolve("installed").resolve("requests.log");
            assertTrue(Files.readString(log).contains("\"cmd\":\"shutdown\""), "the helper was asked to end");
        }
    }

    private LineProcess startGame(String mode) throws Exception {
        Files.createDirectories(this.directory.resolve("installed"));
        // The class path is longer than some limits of Windows allow, so it goes through a file.
        Path options = Files.writeString(this.directory.resolve("options.txt"),
                "-cp \"" + System.getProperty("java.class.path").replace('\\', '/') + "\"");
        List<String> command = new ArrayList<>(FakeLauncher.javaCommand());
        command.addAll(List.of("@" + options, FakeGame.class.getName(),
                this.directory.resolve("installed").toString(), mode));
        return new LineProcess(this.directory, command);
    }

    private static ProcessHandle helperOf(LineProcess game) throws InterruptedException {
        String line = game.read();
        while (!line.startsWith("helper ")) {
            line = game.read();
        }
        return ProcessHandle.of(Long.parseLong(line.substring(7))).orElse(null);
    }

    @Test
    void killedGameLeavesNoHelperBehind() throws Exception {
        try (LineProcess game = startGame("wait")) {
            ProcessHandle helper = helperOf(game);
            assertTrue(helper.isAlive());
            game.process.destroyForcibly().waitFor();

            helper.onExit().get(END_SECONDS, TimeUnit.SECONDS);
        }
    }

    @Test
    void gameThatEndsWithoutClosingTheModLeavesNoHelperBehind() throws Exception {
        try (LineProcess game = startGame("exit")) {
            ProcessHandle helper = helperOf(game);
            assertEquals(0, game.awaitExit());
            if (helper != null) {
                helper.onExit().get(END_SECONDS, TimeUnit.SECONDS);
            }
        }
    }
}
