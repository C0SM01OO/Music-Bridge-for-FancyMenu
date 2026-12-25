package dev.musicbridge.fancymenu.cover;

import dev.musicbridge.fancymenu.config.BridgeConfig;
import dev.musicbridge.fancymenu.validation.Checks;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.FileSystemException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.regex.Pattern;

/**
 * Keeps covers as PNG files below {@link BridgeConfig.Covers#BASE_DIRECTORY}. An image source is the path relative to
 * that directory, because the editor of FancyMenu always puts the directory in front of it.
 *
 * <p>Covers only matter while the game is running. Files that an earlier game has left behind are therefore deleted at
 * the beginning. Only files with the names this class gives them are ever deleted or replaced. The image for the time
 * without a cover stays, and the user can replace it.
 */
public final class FileCoverStore implements CoverStore {

    private static final Pattern HASH = Pattern.compile("[0-9a-f]{32}");
    private static final Pattern OWN_FILE = Pattern.compile("cover-(?:[0-9a-f]{32}\\.png|\\d+\\.tmp)");
    private static final String NONE = "cover-none.png";
    private static final int MOVE_ATTEMPTS = 5;
    private static final int MOVE_PAUSE_MS = 20;

    private final Path base;
    private final String directory;
    private final Consumer<String> forget;
    private final Set<String> added = ConcurrentHashMap.newKeySet();

    /**
     * @param directory relative to {@link BridgeConfig.Covers#BASE_DIRECTORY}
     * @param forget    makes FancyMenu forget what it knows about an image source
     */
    public FileCoverStore(Path gameDirectory, String directory, Consumer<String> forget) throws IOException {
        this.base = gameDirectory.resolve(BridgeConfig.Covers.BASE_DIRECTORY);
        this.directory = Checks.relativeDirectory("directory", directory);
        this.forget = Objects.requireNonNull(forget, "forget");
        Files.createDirectories(this.base.resolve(directory));
        deleteOldFiles();
        if (Files.notExists(this.base.resolve(none()))) {
            // Otherwise it could be an image the user has put there instead.
            write(NONE, CoverProcessor.transparentPng());
        }
    }

    private void deleteOldFiles() throws IOException {
        try (DirectoryStream<Path> files = Files.newDirectoryStream(this.base.resolve(this.directory), "cover-*")) {
            for (Path file : files) {
                if (OWN_FILE.matcher(file.getFileName().toString()).matches()
                        && Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
                    deleteQuietly(file);
                }
            }
        }
    }

    @Override
    public String add(String hash, byte[] png) throws IOException {
        if (!HASH.matcher(hash).matches()) {
            throw new IllegalArgumentException("not a hash");
        }
        String name = "cover-" + hash + ".png";
        String source = source(name);
        if (write(name, png)) {
            // FancyMenu remembers if it could not find the file before.
            this.forget.accept(source);
        }
        this.added.add(source);
        return source;
    }

    @Override
    public boolean contains(String source) {
        return this.added.contains(source) && Files.isRegularFile(this.base.resolve(source));
    }

    @Override
    public void remove(String source) {
        if (this.added.remove(source)) {
            this.forget.accept(source);
            deleteQuietly(this.base.resolve(source));
        }
    }

    @Override
    public void clear() {
        List.copyOf(this.added).forEach(this::remove);
    }

    @Override
    public String none() {
        return source(NONE);
    }

    private String source(String name) {
        return this.directory + "/" + name;
    }

    /** Never leaves an incomplete file behind. Returns false if the file already existed. */
    private boolean write(String name, byte[] content) throws IOException {
        Path file = this.base.resolve(this.directory).resolve(name);
        if (isComplete(file, content)) {
            return false;
        }
        // The user may have deleted the directory in the meantime.
        Files.createDirectories(file.getParent());
        Path temporary = Files.createTempFile(file.getParent(), "cover-", ".tmp");
        try {
            Files.write(temporary, content);
            move(temporary, file, content);
        } finally {
            Files.deleteIfExists(temporary);
        }
        return true;
    }

    private static void move(Path from, Path to, byte[] content) throws IOException {
        for (int attempt = 1; ; attempt++) {
            try {
                Files.move(from, to, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                return;
            } catch (FileSystemException exception) {
                // An antivirus program or a second game can use one of the files for a moment.
                if (isComplete(to, content)) {
                    return;
                }
                if (attempt >= MOVE_ATTEMPTS) {
                    throw exception;
                }
                pause();
            }
        }
    }

    private static void pause() throws IOException {
        try {
            Thread.sleep(MOVE_PAUSE_MS);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IOException("interrupted", exception);
        }
    }

    private static boolean isComplete(Path file, byte[] content) throws IOException {
        return Files.isRegularFile(file) && Files.size(file) == content.length
                && Arrays.equals(Files.readAllBytes(file), content);
    }

    /** If this is not possible now, the next game deletes the file. */
    private static void deleteQuietly(Path file) {
        try {
            Files.deleteIfExists(file);
        } catch (IOException exception) {
            // See above.
        }
    }
}
