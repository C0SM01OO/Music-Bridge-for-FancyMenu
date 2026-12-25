package dev.musicbridge.fancymenu.smtc;

import com.mojang.logging.LogUtils;
import com.sun.nio.file.ExtendedOpenOption;
import dev.musicbridge.fancymenu.smtc.HelperException.Reason;
import org.slf4j.Logger;

import java.io.Closeable;
import java.io.IOException;
import java.nio.channels.Channels;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.List;
import java.util.concurrent.locks.LockSupport;
import java.util.stream.Stream;

/**
 * Copies the helper program from the mod file to a folder and checks it before every start.
 *
 * <p>Each build of the helper has its own folder, named after its checksum, because Windows does not allow replacing
 * a program while another game is using it.
 */
final class HelperInstaller {

    static final String PROGRAM_NAME = "fmmb-smtc-helper.exe";

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final int FOLDER_NAME_LENGTH = 16;
    private static final int MAX_ATTEMPTS = 5;
    private static final long PAUSE_NANOS = 20_000_000;

    private final HelperPackage helper;
    private final Path root;

    /** @param root the folder for all versions; it should only be writable for the current user */
    HelperInstaller(HelperPackage helper, Path root) {
        this.helper = helper;
        this.root = root;
    }

    /** A checked program. Nobody can change, replace or delete the file until this object is closed. */
    record VerifiedProgram(Path path, FileChannel lock) implements Closeable {

        /** Never fails, because the caller already owns a running program at this point. */
        @Override
        public void close() {
            try {
                this.lock.close();
            } catch (IOException exception) {
                LOGGER.debug("The file of the helper stays locked ({}).", exception.getClass().getSimpleName());
            }
        }
    }

    /**
     * Returns the program, after installing or repairing it if necessary.
     *
     * <p>Another game can install, use or delete the same file at the same moment, and Windows then refuses to replace
     * it. The next look usually finds a good program, so a problem is only reported if it does not go away.
     */
    VerifiedProgram open() throws HelperException {
        Path folder = this.root.resolve(this.helper.sha256().substring(0, FOLDER_NAME_LENGTH));
        Path file = folder.resolve(PROGRAM_NAME);
        HelperException problem = null;
        for (int attempt = 0; attempt < MAX_ATTEMPTS; attempt++) {
            if (attempt > 0) {
                LockSupport.parkNanos(PAUSE_NANOS);
            }
            boolean written = false;
            try {
                if (Files.exists(file)) {
                    VerifiedProgram program = verify(file);
                    if (program != null) {
                        return program;
                    }
                    LOGGER.warn("The installed helper was changed. It is replaced by the one from the mod file.");
                }
                Files.createDirectories(folder);
                install(file);
                written = true;
                deleteOtherVersions(folder);
                VerifiedProgram program = verify(file);
                if (program != null) {
                    return program;
                }
                problem = new HelperException(Reason.NOT_TRUSTED,
                        "the installed helper was changed right after it was written");
            } catch (NoSuchFileException exception) {
                problem = written ? new HelperException(Reason.BLOCKED,
                        "the helper disappeared after it was written; an antivirus program may have removed it")
                        : installFailure(exception);
            } catch (IOException exception) {
                problem = installFailure(exception);
            }
        }
        throw problem;
    }

    private static HelperException installFailure(IOException exception) {
        return new HelperException(Reason.INSTALL_FAILED,
                "the helper cannot be installed (" + exception.getClass().getSimpleName() + ")");
    }

    /** Returns null if the content is wrong. The check and the lock use the same open file. */
    private VerifiedProgram verify(Path file) throws IOException, HelperException {
        FileChannel lock = FileChannel.open(file, StandardOpenOption.READ, ExtendedOpenOption.NOSHARE_WRITE,
                ExtendedOpenOption.NOSHARE_DELETE);
        boolean verified = false;
        try {
            // One byte more than expected is enough to notice a longer file.
            byte[] content = Channels.newInputStream(lock).readNBytes(this.helper.program().length + 1);
            if (!HelperPackage.sha256(content).equals(this.helper.sha256())) {
                return null;
            }
            requireNoOtherFiles(file);
            verified = true;
            return new VerifiedProgram(file, lock);
        } finally {
            if (!verified) {
                lock.close();
            }
        }
    }

    /** Windows would load libraries and settings that lie next to the program. */
    private static void requireNoOtherFiles(Path file) throws IOException, HelperException {
        try (Stream<Path> files = Files.list(file.getParent())) {
            if (files.anyMatch(other -> !other.getFileName().toString().equals(PROGRAM_NAME))) {
                throw new HelperException(Reason.NOT_TRUSTED, "there are unknown files in the folder of the helper");
            }
        }
    }

    /** Other programs never see a half-written file, because it gets its name only when it is complete. */
    private void install(Path file) throws IOException {
        Path temporary = Files.createTempFile(this.root, "helper", ".tmp");
        try {
            Files.write(temporary, this.helper.program());
            Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    /** Only touches folders this class has created. Versions that are in use cannot be deleted and stay. */
    private void deleteOtherVersions(Path current) throws IOException {
        List<Path> others;
        try (Stream<Path> folders = Files.list(this.root)) {
            others = folders.filter(folder -> !folder.equals(current)
                    && folder.getFileName().toString().matches("[0-9a-f]{" + FOLDER_NAME_LENGTH + "}")).toList();
        }
        for (Path folder : others) {
            try {
                Files.deleteIfExists(folder.resolve(PROGRAM_NAME));
                Files.deleteIfExists(folder);
            } catch (IOException exception) {
                LOGGER.debug("An older helper stays installed ({}).", exception.getClass().getSimpleName());
            }
        }
    }
}
