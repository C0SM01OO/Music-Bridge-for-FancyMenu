package dev.musicbridge.fancymenu.integration;

import com.mojang.authlib.minecraft.UserApiService;
import com.mojang.blaze3d.platform.Window;
import de.keksuccino.fancymenu.customization.layout.editor.LayoutEditorScreen;
import net.minecraft.client.InputType;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.Options;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ReloadableResourceManager;
import net.minecraft.server.packs.resources.ResourceManager;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * As much of a running game as elements of a layout need: a window with a screen, the font and the place for textures.
 * Nothing is opened, started or drawn. Everything else in it is missing.
 */
public final class TestGame implements AutoCloseable {

    public final TextureManager textures = new TextureManager(ResourceManager.Empty.INSTANCE);
    private final Minecraft game = create(Minecraft.class);
    private final Window window = create(Window.class);

    public TestGame(Screen screen, int width, int height, double guiScale) {
        set(Minecraft.class, this.game, "window", this.window);
        set(Minecraft.class, this.game, "font", new GameFont());
        set(Minecraft.class, this.game, "textureManager", this.textures);
        set(Minecraft.class, this.game, "gameThread", Thread.currentThread());
        set(Minecraft.class, this.game, "resourceManager", new ReloadableResourceManager(PackType.CLIENT_RESOURCES));
        set(Minecraft.class, this.game, "userApiService", UserApiService.OFFLINE);
        Options options = create(Options.class);
        set(Options.class, options, "forceUnicodeFont", OptionInstance.createBoolean("options.forceUnicodeFont", false));
        set(Minecraft.class, this.game, "options", options);
        this.game.screen = screen;
        resize(width, height, guiScale);
        lastInput(InputType.MOUSE);
        set(Minecraft.class, null, "instance", this.game);
    }

    /** @param width of the screen, so in units of its buttons and not in pixels */
    public void resize(int width, int height, double guiScale) {
        this.game.screen.width = width;
        this.game.screen.height = height;
        set(Window.class, this.window, "guiScale", guiScale);
        set(Window.class, this.window, "guiScaledWidth", width);
        set(Window.class, this.window, "guiScaledHeight", height);
    }

    /** The lists of items, effects and so on. Many classes of the game need them. */
    static void loadRegistries() {
        SharedConstants.tryDetectVersion();
        try {
            Bootstrap.bootStrap();
        } catch (ExceptionInInitializerError expected) {
            // The last step needs a running Forge. The lists are complete before that.
        }
    }

    /** The layout editor of FancyMenu, but without any content. */
    public LayoutEditorScreen openEditor() {
        LayoutEditorScreen editor = create(LayoutEditorScreen.class);
        editor.width = this.game.screen.width;
        editor.height = this.game.screen.height;
        set(LayoutEditorScreen.class, null, "currentInstance", editor);
        return editor;
    }

    /** A final constant of Forge, which cannot be replaced in the usual way. */
    static void setConstant(Class<?> type, String name, Object value) {
        try {
            Class<?> unsafe = Class.forName("sun.misc.Unsafe");
            Field instance = unsafe.getDeclaredField("theUnsafe");
            instance.setAccessible(true);
            Field field = type.getDeclaredField(name);
            Object base = unsafe.getMethod("staticFieldBase", Field.class).invoke(instance.get(null), field);
            long offset = (long) unsafe.getMethod("staticFieldOffset", Field.class).invoke(instance.get(null), field);
            unsafe.getMethod("putObjectVolatile", Object.class, long.class, Object.class)
                    .invoke(instance.get(null), base, offset, value);
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException(exception);
        }
    }

    /** From now on the game can ask whether Ctrl, Shift or Alt is held. The answer is always no, without a window. */
    void useKeys() {
        set(Window.class, this.window, "window", 1L);
    }

    public void lastInput(InputType type) {
        set(Minecraft.class, this.game, "lastInputType", type);
    }

    @Override
    public void close() {
        set(LayoutEditorScreen.class, null, "currentInstance", null);
        set(Minecraft.class, null, "instance", null);
    }

    /** An object without its constructor. Those of the game need a window or load too much. */
    static <T> T create(Class<T> type) {
        try {
            Class<?> unsafe = Class.forName("sun.misc.Unsafe");
            Field instance = unsafe.getDeclaredField("theUnsafe");
            instance.setAccessible(true);
            Method allocate = unsafe.getMethod("allocateInstance", Class.class);
            return type.cast(allocate.invoke(instance.get(null), type));
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException(exception);
        }
    }

    static void set(Class<?> type, Object object, String name, Object value) {
        try {
            Field field = type.getDeclaredField(name);
            field.setAccessible(true);
            field.set(object, value);
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException(exception);
        }
    }
}
