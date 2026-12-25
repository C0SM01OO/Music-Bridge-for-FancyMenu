package dev.musicbridge.fancymenu.integration;

import dev.musicbridge.fancymenu.config.BridgeConfig;
import dev.musicbridge.fancymenu.service.MusicService;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraftforge.client.event.ContainerScreenEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.client.gui.overlay.ForgeGui;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/** Draws the player in the game without a window. No screen is open. */
public final class ShownHud {

    final MusicHud hud;
    /** What the last frame has sent to the graphics card. */
    public int commands;
    /** How often there was the sound of a button. */
    int clicks;
    private final QuietGui gui = TestGame.create(QuietGui.class);
    /** Forge's events about screens. The listeners are in the order of {@link MusicHud#listen}. */
    private final TestBus screens = new TestBus();

    /** Never made by its constructor, because that one needs the whole game. */
    private static final class QuietGui extends ForgeGui {

        private QuietGui() {
            super(null);
        }

        /** Only possible with a window. */
        @Override
        public void setupOverlayRenderState(boolean blend, boolean depthTest) {
        }
    }

    public ShownHud(MusicService music, Supplier<BridgeConfig> config) {
        this(music, config, ShownPlayer.covers());
    }

    ShownHud(MusicService music, Supplier<BridgeConfig> config, CoverTextures covers) {
        this.hud = new MusicHud(music, config, covers, () -> this.clicks++);
        this.hud.listen(new TestBus().bus, this.screens.bus);
        Minecraft.getInstance().screen = null;
    }

    /** Whether the last window was drawn over the player, and whether at least its items were. */
    boolean isBehindWindow;
    boolean isBehindItems;

    /** One frame of the game. */
    public List<RecordedGraphics.Drawing> draw() {
        List<RecordedGraphics.Drawing> drawings = new ArrayList<>();
        RecordedGraphics graphics = RecordedGraphics.create(drawings::add);
        this.hud.render(this.gui, graphics, 0, Minecraft.getInstance().getWindow().getGuiScaledWidth(),
                Minecraft.getInstance().getWindow().getGuiScaledHeight());
        graphics.assertNothingIsLeft();
        this.commands = graphics.commands();
        return drawings;
    }

    /** One frame of the game with an open window. The game comes first and then the window. */
    List<RecordedGraphics.Drawing> drawWindow(int mouseX, int mouseY) {
        return drawWindow(mouseX, mouseY, WindowKind.USUAL);
    }

    /** What a window tells while it is drawn. */
    enum WindowKind {
        USUAL,
        /** FancyMenu has replaced the dark background. */
        OTHER_BACKGROUND,
        /** From a mod that does not use the methods of the game. */
        SPECIAL
    }

    List<RecordedGraphics.Drawing> drawWindow(int mouseX, int mouseY, WindowKind kind) {
        List<RecordedGraphics.Drawing> drawings = draw();
        if (!drawings.isEmpty()) {
            throw new AssertionError("this would be below the dark background");
        }
        RecordedGraphics graphics = RecordedGraphics.create(drawings::add);
        Screen screen = Minecraft.getInstance().screen;
        this.screens.send(0, new ScreenEvent.Render.Pre(screen, graphics, mouseX, mouseY, 0));
        if (kind == WindowKind.USUAL) {
            this.screens.send(1, new ScreenEvent.BackgroundRendered(screen, graphics));
        }
        this.isBehindWindow = !drawings.isEmpty();
        if (kind != WindowKind.SPECIAL && screen instanceof AbstractContainerScreen<?> window) {
            this.screens.send(2, new ContainerScreenEvent.Render.Background(window, graphics, mouseX, mouseY));
        }
        this.isBehindItems = !drawings.isEmpty();
        this.screens.send(3, new ScreenEvent.Render.Post(screen, graphics, mouseX, mouseY, 0));
        graphics.assertNothingIsLeft();
        this.commands = graphics.commands();
        return drawings;
    }

    /** Another screen is in front of this one. */
    List<RecordedGraphics.Drawing> drawBelow(Screen screen) {
        List<RecordedGraphics.Drawing> drawings = new ArrayList<>();
        RecordedGraphics graphics = RecordedGraphics.create(drawings::add);
        this.screens.send(0, new ScreenEvent.Render.Pre(screen, graphics, 0, 0, 0));
        this.screens.send(1, new ScreenEvent.BackgroundRendered(screen, graphics));
        if (screen instanceof AbstractContainerScreen<?> window) {
            this.screens.send(2, new ContainerScreenEvent.Render.Background(window, graphics, 0, 0));
        }
        this.screens.send(3, new ScreenEvent.Render.Post(screen, graphics, 0, 0, 0));
        return drawings;
    }

    /** The game closes it, for example because the connection to the server has ended. */
    void close(Screen screen) {
        this.screens.send(7, new ScreenEvent.Closing(screen));
    }

    /** @return whether the window gets this click, like in the next two methods */
    boolean press(double x, double y, int button) {
        return send(4, new ScreenEvent.MouseButtonPressed.Pre(Minecraft.getInstance().screen, x, y, button));
    }

    boolean drag(double x, double y, int button) {
        return send(5, new ScreenEvent.MouseDragged.Pre(Minecraft.getInstance().screen, x, y, button, 1, 0));
    }

    boolean release(double x, double y, int button) {
        return send(6, new ScreenEvent.MouseButtonReleased.Pre(Minecraft.getInstance().screen, x, y, button));
    }

    private boolean send(int listener, ScreenEvent event) {
        this.screens.send(listener, event);
        return !event.isCanceled();
    }
}
