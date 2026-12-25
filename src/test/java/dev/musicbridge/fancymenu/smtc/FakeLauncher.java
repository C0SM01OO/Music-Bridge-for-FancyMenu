package dev.musicbridge.fancymenu.smtc;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** Starts {@link FakeHelper} instead of the real program and remembers every process. */
public final class FakeLauncher implements HelperLauncher, AutoCloseable {

    private final Path log;
    private final List<String[]> rulesPerStart;
    private final List<Process> processes = new ArrayList<>();

    /** @param rules the rules for every start */
    public FakeLauncher(Path directory, String... rules) {
        this(directory, List.<String[]>of(rules));
    }

    /** @param rulesPerStart the rules of the first start, of the second one and so on; the last ones stay valid */
    public FakeLauncher(Path directory, List<String[]> rulesPerStart) {
        this.log = directory.resolve("requests.log");
        this.rulesPerStart = rulesPerStart;
    }

    @Override
    public synchronized Process launch() throws HelperException {
        String[] rules = this.rulesPerStart.get(Math.min(this.processes.size(), this.rulesPerStart.size() - 1));
        List<String> command = new ArrayList<>(javaCommand());
        command.addAll(List.of("-cp", testClasses().toString(), FakeHelper.class.getName(), "log=" + this.log));
        command.addAll(List.of(rules));
        try {
            Process process = withoutOptions(new ProcessBuilder(command)).start();
            this.processes.add(process);
            return process;
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    /** Java with the options that make a small program start quickly. */
    static List<String> javaCommand() {
        return List.of(Path.of(System.getProperty("java.home"), "bin", "java").toString(), "-Xshare:auto",
                "-XX:TieredStopAtLevel=1", "-XX:+UseSerialGC", "-XX:-UsePerfData", "-Xmx64m");
    }

    /** Java would report these variables on stderr. */
    static ProcessBuilder withoutOptions(ProcessBuilder builder) {
        builder.environment().remove("JAVA_TOOL_OPTIONS");
        return builder;
    }

    private static Path testClasses() {
        try {
            return Path.of(FakeHelper.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        } catch (URISyntaxException exception) {
            throw new IllegalStateException(exception);
        }
    }

    public synchronized int starts() {
        return this.processes.size();
    }

    public synchronized Process process(int index) {
        return this.processes.get(index);
    }

    /** All requests that have arrived so far, in this order and without the protocol version. */
    public List<String> requests() {
        try {
            return Files.exists(this.log) ? Files.readAllLines(this.log) : List.of();
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    public long requests(String command) {
        return requests().stream().filter(line -> line.contains("\"cmd\":\"" + command + "\"")).count();
    }

    public synchronized void assertNothingIsRunning() throws InterruptedException {
        for (Process process : this.processes) {
            assertTrue(process.waitFor(5, TimeUnit.SECONDS), "a helper was left behind");
        }
    }

    @Override
    public synchronized void close() {
        this.processes.forEach(Process::destroyForcibly);
    }
}
