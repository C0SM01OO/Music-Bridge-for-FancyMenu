package dev.musicbridge.fancymenu.smtc;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.fail;

/** Runs a program that talks in UTF-8 lines. Reading has a time limit, and closing always ends the program. */
class LineProcess implements AutoCloseable {

    static final int TIMEOUT_SECONDS = 10;

    final Process process;
    final BlockingQueue<String> output = new LinkedBlockingQueue<>();

    LineProcess(String program, String... arguments) throws IOException {
        this(null, command(program, arguments));
    }

    /** @param directory the working directory, or null for the current one */
    LineProcess(Path directory, List<String> command) throws IOException {
        this.process = new ProcessBuilder(command).directory(directory == null ? null : directory.toFile())
                .redirectError(ProcessBuilder.Redirect.DISCARD).start();
        Thread reader = new Thread(this::readOutput, "line-process-reader");
        reader.setDaemon(true);
        reader.start();
    }

    private static List<String> command(String program, String... arguments) {
        List<String> command = new ArrayList<>(List.of(program));
        command.addAll(List.of(arguments));
        return command;
    }

    /** Path of a program built by gradle/helper.gradle. */
    static String program(String property) {
        String path = System.getProperty(property);
        return path != null ? path : fail("Run this test with Gradle: the system property " + property + " is missing");
    }

    void send(String line) {
        send((line + "\n").getBytes(StandardCharsets.UTF_8));
    }

    void send(byte[] bytes) {
        try {
            OutputStream stdin = this.process.getOutputStream();
            stdin.write(bytes);
            stdin.flush();
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    String read() throws InterruptedException {
        String line = this.output.poll(TIMEOUT_SECONDS, TimeUnit.SECONDS);
        return line != null ? line : fail("no answer within " + TIMEOUT_SECONDS + " seconds");
    }

    /** Waits for the end of the program and returns its exit code. */
    int awaitExit() throws InterruptedException {
        if (!this.process.waitFor(TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
            fail("the program is still running after " + TIMEOUT_SECONDS + " seconds");
        }
        return this.process.exitValue();
    }

    @Override
    public void close() {
        this.process.destroyForcibly();
    }

    private void readOutput() {
        try (var lines = new BufferedReader(
                new InputStreamReader(this.process.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = lines.readLine()) != null) {
                this.output.add(line);
            }
        } catch (IOException exception) {
            // The program was closed.
        }
    }
}
