package dev.musicbridge.fancymenu.integration;

import com.mojang.blaze3d.platform.Window;
import de.keksuccino.fancymenu.mixin.mixins.common.client.IMixinPauseScreen;
import de.keksuccino.fancymenu.util.rendering.ui.widget.RendererWidget;
import dev.musicbridge.fancymenu.integration.MusicPlayerLayouts.Menu;
import dev.musicbridge.fancymenu.player.Area;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.PlainTextButton;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;

/** The main menu and the pause menu with their buttons where the game puts them. */
public final class RealMenu {

    /**
     * The size of the interface in a window.
     *
     * @param width  in units of the interface, like the height
     */
    public record Size(int width, int height, double guiScale) {

        /** Calculated by the game itself. @param option 0 for "auto" */
        public static Size of(int windowWidth, int windowHeight, int option, boolean forceUnicode) {
            Window window = TestGame.create(Window.class);
            set(Window.class, window, "framebufferWidth", windowWidth);
            set(Window.class, window, "framebufferHeight", windowHeight);
            window.setGuiScale(window.calculateScale(option, forceUnicode));
            return new Size(window.getGuiScaledWidth(), window.getGuiScaledHeight(), window.getGuiScale());
        }
    }

    /** In the game, FancyMenu adds this method to the original. */
    private static final class OpenPauseScreen extends PauseScreen implements IMixinPauseScreen {

        OpenPauseScreen() {
            super(true);
        }

        @Override
        public boolean get_showPauseMenu_FancyMenu() {
            return true;
        }
    }

    private RealMenu() {
    }

    /** Still without its buttons. */
    static Screen screen(Menu menu) {
        return menu == Menu.MAIN ? new TitleScreen() : new OpenPauseScreen();
    }

    /**
     * @param versions how many lines there are in the lower left corner of the main menu. Forge has four, other mods can
     *                 add more.
     */
    public static Screen open(Menu menu, TestGame game, Size size, int versions) {
        Screen screen = screen(menu);
        screen.width = size.width();
        screen.height = size.height();
        set(Screen.class, screen, "minecraft", Minecraft.getInstance());
        set(Screen.class, screen, "font", new GameFont());
        if (menu == Menu.PAUSE) {
            // One of the buttons depends on it.
            SharedConstants.tryDetectVersion();
            call(PauseScreen.class, screen, "init", new Class<?>[0]);
        } else {
            addMainMenu(screen, versions);
        }
        Minecraft.getInstance().screen = screen;
        game.resize(size.width(), size.height(), size.guiScale());
        return screen;
    }

    /** See TitleScreen.init and FancyMenu's MixinTitleScreen. Not everything in there works without a running game. */
    private static void addMainMenu(Screen screen, int versions) {
        int middle = screen.width / 2;
        int top = screen.height / 4 + 48;
        call(TitleScreen.class, screen, "createNormalMenuOptions", new Class<?>[]{int.class, int.class}, top, 24);
        add(screen, button("mods", middle - 100, top + 48, 98));
        add(screen, button("language", middle - 124, top + 84, 20));
        add(screen, button("options", middle - 100, top + 84, 98));
        add(screen, button("quit", middle + 2, top + 84, 98));
        add(screen, button("accessibility", middle + 104, top + 84, 20));
        int copyright = screen.getMinecraft().font.width(TitleScreen.COPYRIGHT_TEXT);
        add(screen, new PlainTextButton(screen.width - copyright - 2, screen.height - 10, copyright, 10,
                TitleScreen.COPYRIGHT_TEXT, pressed -> { }, screen.getMinecraft().font));
        add(screen, text("minecraft_logo_widget", middle - 128, 30, 256, 51));
        add(screen, text("minecraft_splash_widget", middle + 123 - 50, 69 - 20, 100, 40));
        add(screen, text("minecraft_branding_widget", 2, screen.height - 10 * versions, 134, 10 * versions - 1));
    }

    private static AbstractWidget button(String name, int x, int y, int width) {
        return Button.builder(Component.literal(name), pressed -> { }).bounds(x, y, width, 20).build();
    }

    private static AbstractWidget text(String identifier, int x, int y, int width, int height) {
        return new RendererWidget(x, y, width, height, (graphics, mouseX, mouseY, partial, left, top, w, h, widget) -> { })
                .setWidgetIdentifierFancyMenu(identifier);
    }

    static void add(Screen screen, AbstractWidget widget) {
        call(Screen.class, screen, "addWidget", new Class<?>[]{GuiEventListener.class},
                widget);
    }

    /** Everything that has to stay visible. */
    static List<Area> widgets(Screen screen) {
        return screen.children().stream().map(AbstractWidget.class::cast)
                .filter(widget -> !(widget instanceof RendererWidget text
                        && "minecraft_splash_widget".equals(text.getWidgetIdentifierFancyMenu())))
                .map(widget -> Area.of(widget.getX(), widget.getY(), widget.getWidth(), widget.getHeight())).toList();
    }

    private static void set(Class<?> type, Object object, String name, Object value) {
        try {
            Field field = type.getDeclaredField(name);
            field.setAccessible(true);
            field.set(object, value);
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private static void call(Class<?> type, Object object, String name, Class<?>[] parameters, Object... values) {
        try {
            Method method = type.getDeclaredMethod(name, parameters);
            method.setAccessible(true);
            method.invoke(object, values);
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException(exception);
        }
    }
}
