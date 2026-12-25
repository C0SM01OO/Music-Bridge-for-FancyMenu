package dev.musicbridge.fancymenu.config;

import com.electronwill.nightconfig.core.file.CommentedFileConfig;
import com.electronwill.nightconfig.core.io.WritingMode;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Opens a config file with the same NightConfig options and in the same order as Forge 47.4.29 does
 * ({@code ConfigFileTypeHandler.reader}), but without Forge's life cycle, file watcher or any global state.
 */
public final class TestConfigFile implements AutoCloseable {

    final BridgeConfigSpec spec = new BridgeConfigSpec();
    public final BridgeConfigManager manager = new BridgeConfigManager(new BridgeConfigStore(this.spec));
    final CommentedFileConfig file;

    /** How often the file was written since it was opened. */
    public int writes;

    /** Prepares and opens the file. {@link #file} is null if it must not be opened by Forge. */
    public TestConfigFile(Path path) {
        this.file = this.manager.prepare(path) ? open(path) : null;
        if (this.file != null) {
            this.file.load();
            this.spec.registeredSpec().acceptConfig(this.file);
            this.manager.onLoaded(this.file);
            this.writes = 0;
        }
    }

    public BridgeConfigStore.SaveResult save(BridgeConfig config) {
        return this.manager.change(previous -> config);
    }

    /** What Forge's file watcher does after the file was edited ({@code ConfigFileTypeHandler.ConfigWatcher}). */
    void reload() {
        this.file.load();
        if (!this.spec.registeredSpec().isCorrect(this.file)) {
            this.spec.registeredSpec().correct(this.file);
            this.file.save();
        }
        this.spec.registeredSpec().afterReload();
        this.manager.onLoaded(this.file);
    }

    @Override
    public void close() {
        if (this.file != null) {
            this.file.close();
        }
    }

    private CommentedFileConfig open(Path path) {
        CommentedFileConfig opened = CommentedFileConfig.builder(path).sync().preserveInsertionOrder()
                .onFileNotFound((missing, format) -> {
                    Files.createDirectories(missing.getParent());
                    Files.createFile(missing);
                    format.initEmptyFile(missing);
                    return false;
                })
                .writingMode(WritingMode.REPLACE).build();
        // Forge enables autosave, which saves after every set(). Doing the same here makes each write countable.
        return (CommentedFileConfig) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{CommentedFileConfig.class}, (proxy, method, arguments) -> {
                    try {
                        Object result = method.invoke(opened, arguments);
                        if (method.getName().equals("save")) {
                            this.writes++;
                        } else if (method.getName().equals("set")) {
                            this.writes++;
                            opened.save();
                        }
                        return result;
                    } catch (InvocationTargetException exception) {
                        throw exception.getCause();
                    }
                });
    }
}
