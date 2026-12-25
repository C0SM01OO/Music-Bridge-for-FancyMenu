package dev.musicbridge.fancymenu.integration;

import com.mojang.logging.LogUtils;
import dev.musicbridge.fancymenu.config.BridgeConfig;
import dev.musicbridge.fancymenu.config.HudMode;
import dev.musicbridge.fancymenu.config.WindowPlace;
import dev.musicbridge.fancymenu.model.MusicState;
import dev.musicbridge.fancymenu.player.Appearance;
import dev.musicbridge.fancymenu.player.Area;
import dev.musicbridge.fancymenu.player.CoverSide;
import dev.musicbridge.fancymenu.player.PlayerForm;
import dev.musicbridge.fancymenu.player.PlayerPainter;
import dev.musicbridge.fancymenu.player.PlayerParts;
import dev.musicbridge.fancymenu.player.PlayerShape;
import dev.musicbridge.fancymenu.service.MusicService;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraftforge.client.event.ContainerScreenEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.client.gui.overlay.IGuiOverlay;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.IEventBus;
import org.slf4j.Logger;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * The music player in the game. While somebody plays or writes in the chat, it is small and has no buttons. At a window
 * like the inventory, there is a {@link WindowCard} instead. FancyMenu cannot change any of
 * them: its layouts only exist for screens.
 */
public final class MusicHud implements IGuiOverlay {

    static final String NAME = "music_player";

    static final PlayerForm FORM = PlayerForm.of(PlayerShape.BAR, CoverSide.LEFT,
            new PlayerParts(true, true, true, false, false, true, false), false, 1);
    /** Longer titles move. */
    private static final int COLUMNS = 130;
    /** With less than this, a smaller player is better than one that only shows a few letters. */
    private static final int MIN_COLUMNS = 70;

    /** From the middle of the screen to the end of the hotbar. Bosses have the same space at the top. */
    private static final int MIDDLE = 91;
    /** What somebody has in the other hand is beside the hotbar. */
    private static final int OTHER_HAND = 29;
    private static final int GAP = 4;
    /** The line in which somebody writes. The messages begin 26 units above it, which is just enough space. */
    private static final int CHAT_INPUT = 14;

    private static final Logger LOGGER = LogUtils.getLogger();

    private final MusicService music;
    private final Supplier<BridgeConfig> config;
    private final CoverTextures covers;
    private final PlayerView view;
    private final WindowCard card;
    private final Appearance<Track> appearance = new Appearance<>();
    private boolean isOn;
    private boolean hasFailed;
    /** Of the current frame of a screen. */
    private int mouseX;
    private int mouseY;
    private boolean isDrawn;

    private record Track(Optional<String> title, Optional<String> artist) {
    }

    /** @param clickSound for the buttons at a window */
    MusicHud(MusicService music, Supplier<BridgeConfig> config, CoverTextures covers, Runnable clickSound) {
        this.music = music;
        this.config = config;
        this.covers = covers;
        this.view = new PlayerView(music, config, covers);
        this.card = new WindowCard(music, config, covers, clickSound);
    }

    /**
     * @param modBus  of this mod, before Forge asks for overlays
     * @param gameBus tells what happens in screens
     */
    public static void register(IEventBus modBus, IEventBus gameBus, MusicService music, Supplier<BridgeConfig> config) {
        new MusicHud(music, config, new CoverTextures(), () -> Minecraft.getInstance().getSoundManager()
                .play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1))).listen(modBus, gameBus);
    }

    void listen(IEventBus modBus, IEventBus gameBus) {
        // Below everything the game wants to tell, like the chat and the titles.
        modBus.addListener((RegisterGuiOverlaysEvent event) ->
                event.registerBelow(VanillaGuiOverlay.POTION_ICONS.id(), NAME, this));
        gameBus.addListener((ScreenEvent.Render.Pre event) -> {
            this.mouseX = event.getMouseX();
            this.mouseY = event.getMouseY();
            this.isDrawn = false;
        });
        // After the game was darkened and before the window. That way, the player hides nothing.
        gameBus.addListener((ScreenEvent.BackgroundRendered event) ->
                renderAtWindow(event.getScreen(), event.getGuiGraphics()));
        // FancyMenu can replace the dark background. Then the first event is missing. The items are still in front of this.
        gameBus.addListener((ContainerScreenEvent.Render.Background event) ->
                renderAtWindow(event.getContainerScreen(), event.getGuiGraphics()));
        // Only for windows of other mods that draw everything on their own.
        gameBus.addListener((ScreenEvent.Render.Post event) ->
                renderAtWindow(event.getScreen(), event.getGuiGraphics()));
        gameBus.addListener((ScreenEvent.MouseButtonPressed.Pre event) -> {
            if (this.card.press(event.getScreen(), event.getMouseX(), event.getMouseY(), event.getButton())) {
                event.setCanceled(true);
            }
        });
        gameBus.addListener((ScreenEvent.MouseDragged.Pre event) -> {
            if (this.card.drag(event.getScreen(), event.getMouseX(), event.getMouseButton())) {
                event.setCanceled(true);
            }
        });
        gameBus.addListener((ScreenEvent.MouseButtonReleased.Pre event) -> {
            if (this.card.release(event.getScreen(), event.getButton())) {
                event.setCanceled(true);
            }
        });
        // Otherwise the world would stay in memory if the connection ends while a window is open.
        gameBus.addListener((ScreenEvent.Closing event) -> this.card.forget());
    }

    /** Comes with every frame of the game, also below a screen. */
    @Override
    public void render(ForgeGui gui, GuiGraphics graphics, float partialTick, int width, int height) {
        BridgeConfig settings = this.config.get();
        if (!settings.hud().enabled()) {
            turnOff();
            return;
        }
        this.isOn = true;
        OpenScreen open = OpenScreen.of(Minecraft.getInstance().screen);
        if (open.isWindow()) {
            // Its own events come later in this frame.
            return;
        }
        this.card.forget();
        guard(() -> {
            if (isVisible(open, settings)) {
                gui.setupOverlayRenderState(true, false);
                drawSmall(graphics, settings, width, height, open == OpenScreen.CHAT ? height - CHAT_INPUT : height);
            }
            this.covers.removeUnused();
        });
    }

    private void renderAtWindow(Screen screen, GuiGraphics graphics) {
        BridgeConfig settings = this.config.get();
        // Forge can show several screens on top of each other. Only the last one gets clicks.
        if (!settings.hud().enabled() || this.isDrawn || screen != Minecraft.getInstance().screen
                || !(screen instanceof AbstractContainerScreen<?> window)) {
            return;
        }
        this.isDrawn = true;
        boolean isVisible = isVisible(OpenScreen.of(screen), settings);
        if (!isVisible || settings.screens().place() == WindowPlace.HUD) {
            this.card.forget();
        }
        guard(() -> {
            if (isVisible && settings.screens().place() == WindowPlace.HUD) {
                drawSmall(graphics, settings, screen.width, screen.height, screen.height);
            } else if (isVisible) {
                this.card.draw(graphics, window, settings, Minecraft.getInstance().getWindow().getGuiScale(), this.mouseX,
                        this.mouseY);
            }
            this.covers.removeUnused();
        });
    }

    /** Does nothing any more after a problem. Forge would report it again with every frame, or the game would crash. */
    private void guard(Runnable drawing) {
        if (this.hasFailed) {
            return;
        }
        try {
            drawing.run();
        } catch (RuntimeException | LinkageError problem) {
            // The message is missing because it could contain a title.
            this.hasFailed = true;
            this.card.forget();
            LOGGER.error("The music player in the game is gone until somebody turns it off and on again: {} at {}",
                    problem.getClass().getSimpleName(), Arrays.toString(problem.getStackTrace()));
        }
    }

    /** Costs nothing if this player has not been there before. */
    private void turnOff() {
        if (this.isOn) {
            this.isOn = false;
            this.hasFailed = false;
            this.appearance.restart();
            this.card.forget();
            this.covers.removeAll();
        }
    }

    private static boolean isVisible(OpenScreen open, BridgeConfig settings) {
        Minecraft game = Minecraft.getInstance();
        return open.isAllowed(settings.screens()) && !game.options.hideGui && !game.options.renderDebug;
    }

    /** @param lowest above this, the player hides nothing the user needs now */
    private void drawSmall(GuiGraphics graphics, BridgeConfig settings, int width, int height, int lowest) {
        MusicState state = this.music.state();
        BridgeConfig.Hud hud = settings.hud();
        if (!state.hasTrack()) {
            return;
        }
        float opacity = hud.opacityPercent() / 100F * (hud.mode() == HudMode.ALWAYS ? 1
                : this.appearance.update(new Track(state.title(), state.artist()), 1_000 * hud.seconds(),
                        settings.look().animations(), Util.getMillis()));
        Area area = area(hud, width, height, Minecraft.getInstance().getWindow().getGuiScale());
        area = area.moved(0, Math.min(0, lowest - area.bottom()));
        if (area.isEmpty() || PlayerPainter.isInvisible(opacity)) {
            return;
        }
        this.view.next(state, state.position(), FORM, area, look(settings, opacity))
                .draw(graphics, List.of(), PlayerView.BarLook.PLAIN);
    }

    /** The colours of the menu, but nothing that twinkles or falls. */
    static PlayerView.Look look(BridgeConfig settings, float opacity) {
        return new PlayerView.Look(settings.look().style().colors(), Optional.empty(), settings.look().animations(),
                false, opacity);
    }

    /** The size the user has chosen, compared with the usual one. A unit needs whole pixels of the window. */
    static double unit(BridgeConfig.Hud hud, double guiScale) {
        return Math.max(minPixels(guiScale), Math.round(guiScale * hud.scalePercent() / 100)) / guiScale;
    }

    /** Less than half of the usual size would be hard to read. */
    private static double minPixels(double guiScale) {
        return Math.ceil(guiScale / 2);
    }

    /**
     * Never in the middle of the screen, so that it does not cover the hotbar or the health of a boss. If there is not
     * enough space beside them, everything gets smaller.
     *
     * @param width of the screen in units of the game, like the height
     */
    static Area area(BridgeConfig.Hud hud, int width, int height, double guiScale) {
        boolean isTop = hud.corner().isTop();
        int space = width / 2 - MIDDLE - (isTop ? 0 : OTHER_HAND) - GAP;
        int side = Math.min(hud.offsetX(), Math.max(0, space - MIN_COLUMNS));
        space -= side;
        double pixels = Math.max(minPixels(guiScale), Math.min(Math.round(unit(hud, guiScale) * guiScale),
                Math.floor(space * guiScale / MIN_COLUMNS)));
        int hudWidth = Math.min(space, (int) Math.ceil(COLUMNS * pixels / guiScale));
        int hudHeight = (int) Math.ceil(FORM.rows() * pixels / guiScale);
        int edge = Math.max(0, Math.min(hud.offsetY(), height - hudHeight));
        return Area.of(hud.corner().isLeft() ? side : width - side - hudWidth,
                isTop ? edge : height - edge - hudHeight, hudWidth, hudHeight);
    }
}
