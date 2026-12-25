package dev.musicbridge.fancymenu.config;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.mojang.logging.LogUtils;
import org.slf4j.Logger;

import java.nio.file.Path;
import java.util.Arrays;
import java.util.Objects;
import java.util.function.UnaryOperator;

/**
 * Gives the rest of the mod access to the current settings.
 *
 * <p>{@link #current()} is safe on any thread, never blocks and never returns null: until the file is loaded it
 * returns the defaults. Forge reports changes to the file on a thread of its own.
 */
public final class BridgeConfigManager {

    private static final Logger LOGGER = LogUtils.getLogger();

    private final BridgeConfigStore store;
    private volatile BridgeConfig current = BridgeConfig.DEFAULTS;

    public BridgeConfigManager(BridgeConfigStore store) {
        this.store = Objects.requireNonNull(store, "store");
    }

    /** Checks the file and returns whether it should be registered with Forge. */
    public synchronized boolean prepare(Path file) {
        if (this.store.prepare(file) == BridgeConfigStore.Preparation.FILE_READY) {
            return true;
        }
        this.current = this.store.load();
        return false;
    }

    /**
     * Must be called whenever Forge has loaded or reloaded the file.
     *
     * @return false if the file was empty. It is probably being rewritten, so the current settings stay active.
     */
    public synchronized boolean onLoaded(CommentedConfig loaded) {
        if (loaded.isEmpty()) {
            return false;
        }
        this.store.attach(loaded);
        this.current = this.store.load();
        return true;
    }

    public BridgeConfig current() {
        return this.current;
    }

    /**
     * Changes the current settings and writes them if necessary. Edits in the file that Forge has missed become active
     * as well. The change becomes active even if writing fails.
     */
    public synchronized BridgeConfigStore.SaveResult change(UnaryOperator<BridgeConfig> change) {
        BridgeConfigStore.SaveResult result = this.store.change(this.current, change);
        this.current = this.store.load();
        return result;
    }

    /**
     * Same as {@link #change}, but never fails. Must not be called on the thread of the game, because it waits for the
     * disk.
     *
     * @return whether the file now contains the settings. Otherwise the log tells why.
     */
    public boolean save(UnaryOperator<BridgeConfig> change) {
        try {
            return change(change) != BridgeConfigStore.SaveResult.NOT_PERSISTED;
        } catch (RuntimeException | Error problem) {
            // Without its message. It could contain a path and with it the name of the Windows user.
            LOGGER.error("Cannot save the settings: {} at {}", problem.getClass().getSimpleName(),
                    Arrays.toString(problem.getStackTrace()));
            return false;
        }
    }
}
