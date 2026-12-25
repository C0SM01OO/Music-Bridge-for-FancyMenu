package dev.musicbridge.fancymenu.smtc;

import dev.musicbridge.fancymenu.smtc.HelperException.Reason;
import dev.musicbridge.fancymenu.smtc.HelperInstaller.VerifiedProgram;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Installs the helper from the mod file and starts it directly, without a shell. */
public final class WindowsHelperLauncher implements HelperLauncher {

    /**
     * Windows error codes that do not go away by trying again: not a valid program (193), wrong processor (216), virus
     * detected (225, 226), blocked by a policy (1260) and by Smart App Control (4551).
     */
    private static final Set<Integer> BLOCKED = Set.of(193, 216, 225, 226, 1260, 4551);
    private static final Pattern ERROR_CODE = Pattern.compile("error=(\\d{1,9})");

    private final Function<String, InputStream> resources;
    private final Path root;

    public WindowsHelperLauncher() {
        this(WindowsHelperLauncher.class::getResourceAsStream, null);
    }

    /** @param root the installation folder, or null for the usual one */
    WindowsHelperLauncher(Function<String, InputStream> resources, Path root) {
        this.resources = resources;
        this.root = root;
    }

    @Override
    public Process launch() throws HelperException {
        if (!System.getProperty("os.name").startsWith("Windows")) {
            throw new HelperException(Reason.UNSUPPORTED_SYSTEM, "the helper needs Windows");
        }
        HelperInstaller installer = new HelperInstaller(HelperPackage.read(this.resources),
                this.root != null ? this.root : defaultRoot());
        // The program stays locked until Windows has loaded it, so what runs is what was checked.
        try (VerifiedProgram program = installer.open()) {
            List<String> command = new ArrayList<>(List.of(program.path().toString()));
            command.addAll(gameArguments(ProcessHandle.current()));
            return new ProcessBuilder(command).directory(program.path().getParent().toFile()).start();
        } catch (IOException exception) {
            throw startFailure(exception);
        }
    }

    /**
     * Tells the helper which process is the game. The number alone is not enough, because Windows gives the number of an
     * ended process to a new one.
     */
    static List<String> gameArguments(ProcessHandle game) {
        List<String> arguments = new ArrayList<>(List.of("--parent-pid", Long.toString(game.pid())));
        game.info().startInstant().ifPresent(
                start -> arguments.addAll(List.of("--parent-start", Long.toString(start.toEpochMilli()))));
        return arguments;
    }

    /**
     * The local application data of the user. Other accounts cannot write there, which is not guaranteed for the game
     * folder.
     */
    private static Path defaultRoot() throws HelperException {
        try {
            String data = System.getenv("LOCALAPPDATA");
            Path folder = data != null && !data.isBlank() ? Path.of(data)
                    : Path.of(System.getProperty("user.home"), "AppData", "Local");
            if (folder.isAbsolute()) {
                return folder.resolve("FancyMenuMusicBridge").resolve("helper");
            }
        } catch (InvalidPathException exception) {
            // Reported below. The message of the exception contains the path.
        }
        throw new HelperException(Reason.INSTALL_FAILED, "Windows does not name a folder for application data");
    }

    /** Java puts the full path into its message, so only the number is used. */
    static HelperException startFailure(IOException exception) {
        Matcher matcher = ERROR_CODE.matcher(String.valueOf(exception.getMessage()));
        if (!matcher.find()) {
            return new HelperException(Reason.START_FAILED,
                    "the helper cannot be started (" + exception.getClass().getSimpleName() + ")");
        }
        int code = Integer.parseInt(matcher.group(1));
        return BLOCKED.contains(code)
                ? new HelperException(Reason.BLOCKED, "Windows does not allow the helper to run, error " + code)
                : new HelperException(Reason.START_FAILED, "the helper cannot be started, Windows error " + code);
    }
}
