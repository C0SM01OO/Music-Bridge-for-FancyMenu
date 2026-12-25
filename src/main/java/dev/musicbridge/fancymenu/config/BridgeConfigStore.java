package dev.musicbridge.fancymenu.config;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.electronwill.nightconfig.core.io.WritingException;
import com.electronwill.nightconfig.toml.TomlFormat;
import com.mojang.logging.LogUtils;
import org.slf4j.Logger;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.UnaryOperator;

/**
 * The file side of the configuration.
 *
 * <p>In the game Forge opens, repairs and watches the file; {@link #attach} hands its content to this class. What
 * Forge does not handle is added here: a file that Forge could not open would stop the game from loading, so
 * {@link #prepare} deals with it first.
 *
 * <p>Log messages contain the file name only, because full paths include the name of the Windows user.
 */
public final class BridgeConfigStore {

    /** Who is responsible for the file after {@link #prepare}. */
    public enum Preparation {
        /** Forge can open or create the file. */
        FILE_READY,
        /** The file is unusable. Settings are already attached, but exist only in memory. */
        MEMORY_ONLY
    }

    public enum SaveResult {
        /** The file already contains these settings, so it was not written. */
        UNCHANGED,
        SAVED,
        /** The settings are active, but could not be written. The next save tries again. */
        NOT_PERSISTED
    }

    private static final Logger LOGGER = LogUtils.getLogger();

    private final BridgeConfigSpec spec;
    private Path file;
    private CommentedConfig data;
    private boolean memoryOnly;
    /** What the file contained when it was last read or written. Empty if it has to be written completely. */
    private Map<List<String>, Object> known = Map.of();

    public BridgeConfigStore(BridgeConfigSpec spec) {
        this.spec = Objects.requireNonNull(spec, "spec");
    }

    /**
     * Checks the file before Forge opens it. A file that is not valid TOML is renamed, never deleted, so that Forge
     * can start with a fresh one. A file that merely cannot be accessed is left untouched.
     */
    public synchronized Preparation prepare(Path file) {
        this.file = file;
        if (Files.notExists(file)) {
            return Preparation.FILE_READY;
        }

        byte[] bytes;
        try {
            bytes = Files.readAllBytes(file);
        } catch (IOException exception) {
            LOGGER.error("Cannot read config file {} ({}). Using default settings without saving them.",
                    file.getFileName(), exception.getClass().getSimpleName());
            return useMemory(CommentedConfig.inMemory());
        }

        CommentedConfig content;
        try {
            content = parse(bytes);
        } catch (CharacterCodingException | RuntimeException exception) {
            // The TOML parser reports broken input with several kinds of runtime exceptions.
            return setAside(file, exception) ? Preparation.FILE_READY : useMemory(CommentedConfig.inMemory());
        }

        if (!Files.isWritable(file) && !this.spec.forgeSpec().isCorrect(content)) {
            // Forge would try to write the repaired file and fail while the game is loading.
            LOGGER.warn("Config file {} needs a repair but is read-only. Settings are repaired in memory only.",
                    file.getFileName());
            return useMemory(content);
        }
        return Preparation.FILE_READY;
    }

    /** Uses content that Forge has loaded and repaired. */
    public synchronized void attach(CommentedConfig loaded) {
        this.data = Objects.requireNonNull(loaded, "loaded");
        this.known = values(loaded);
    }

    /** Reads valid settings from the attached content and logs everything that had to be repaired. */
    public synchronized BridgeConfig load() {
        requireAttached();
        return BridgeConfigReader.read(this.spec, issue -> LOGGER.warn("Config: {}", issue));
    }

    /**
     * Changes the active settings and writes the file if it does not contain them already. Several changes cause a single
     * write. Reads the file first, because Forge's file watcher misses some edits, and they must not be overwritten.
     */
    public synchronized SaveResult change(BridgeConfig active, UnaryOperator<BridgeConfig> change) {
        requireAttached();
        // The content is not complete if Forge has read a file that was just being written.
        put(active);
        boolean writable = !this.memoryOnly && takeOverEdits();
        put(change.apply(load()));

        Map<List<String>, Object> wanted = values(this.data);
        if (wanted.equals(this.known)) {
            return SaveResult.UNCHANGED;
        }
        if (!writable) {
            return SaveResult.NOT_PERSISTED;
        }
        try {
            this.spec.forgeSpec().save();
        } catch (WritingException exception) {
            Throwable cause = exception.getCause() == null ? exception : exception.getCause();
            LOGGER.error("Cannot write the config file ({}). The settings stay active until the game is closed.",
                    cause.getClass().getSimpleName());
            return SaveResult.NOT_PERSISTED;
        }
        this.known = wanted;
        return SaveResult.SAVED;
    }

    /**
     * Finds out what has changed in the file and does the same with the attached content. A file that is damaged by now
     * is renamed.
     *
     * @return false if the file must not be written, because edits in it would be lost
     */
    private boolean takeOverEdits() {
        CommentedConfig content;
        try {
            content = parse(Files.readAllBytes(this.file));
        } catch (NoSuchFileException exception) {
            content = CommentedConfig.inMemory();
        } catch (CharacterCodingException | RuntimeException exception) {
            if (!setAside(this.file, exception)) {
                return false;
            }
            content = CommentedConfig.inMemory();
        } catch (IOException exception) {
            LOGGER.error("Cannot read config file {} ({}). Changes stay active until the game is closed.",
                    this.file.getFileName(), exception.getClass().getSimpleName());
            return false;
        }

        if (content.isEmpty()) {
            this.known = Map.of();
            return true;
        }
        Map<List<String>, Object> found = values(content);
        // Forge repairs the edits it notices in the same way.
        this.spec.forgeSpec().correct(content);
        values(content).forEach((path, value) -> {
            if (!value.equals(this.known.get(path))) {
                put(path, value);
            }
        });
        this.spec.forgeSpec().afterReload();
        this.known = found;
        return true;
    }

    private Map<List<String>, Object> values(CommentedConfig content) {
        Map<List<String>, Object> values = new HashMap<>();
        for (BridgeConfigSpec.Entry entry : this.spec.entries()) {
            Object value = content.get(entry.path());
            // Forge stores default enum values as objects, while values read from a file are strings.
            values.put(entry.path(), value instanceof Enum<?> constant ? constant.name() : value);
        }
        return values;
    }

    private static CommentedConfig parse(byte[] bytes) throws CharacterCodingException {
        String text = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
        return TomlFormat.instance().createParser().parse(text);
    }

    /** Renames a damaged file. Returns false if that is not possible. */
    private static boolean setAside(Path file, Exception reason) {
        Path backup;
        int number = 1;
        do {
            backup = file.resolveSibling(file.getFileName() + ".corrupt-" + number++);
        } while (Files.exists(backup));

        try {
            Files.move(file, backup);
        } catch (IOException exception) {
            LOGGER.error("Config file {} is damaged and cannot be renamed ({}). Settings are not saved.",
                    file.getFileName(), exception.getClass().getSimpleName());
            return false;
        }
        LOGGER.warn("Config file {} is damaged ({}). It was renamed to {} and replaced by a new one.",
                file.getFileName(), reason.getClass().getSimpleName(), backup.getFileName());
        return true;
    }

    private Preparation useMemory(CommentedConfig content) {
        this.spec.forgeSpec().setConfig(content);
        this.data = content;
        this.memoryOnly = true;
        this.known = values(content);
        return Preparation.MEMORY_ONLY;
    }

    private void put(BridgeConfig config) {
        for (BridgeConfigSpec.Entry entry : this.spec.entries()) {
            put(entry.path(), entry.fileValue().apply(config));
        }
        // Drops the values Forge has cached, so that later reads see the new ones.
        this.spec.forgeSpec().afterReload();
    }

    /**
     * Changes a value without going through {@code ConfigValue.set}, which would write the file once per value while
     * Forge's file watcher may already be reading it again.
     */
    private void put(List<String> path, Object value) {
        Object section = this.data.valueMap().get(path.get(0));
        if (!(section instanceof CommentedConfig)) {
            section = this.data.createSubConfig();
            this.data.valueMap().put(path.get(0), section);
        }
        ((CommentedConfig) section).valueMap().put(path.get(1), value);
    }

    private void requireAttached() {
        if (this.data == null) {
            throw new IllegalStateException("The configuration has not been loaded yet");
        }
    }
}
