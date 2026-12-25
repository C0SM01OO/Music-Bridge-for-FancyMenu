package dev.musicbridge.fancymenu.integration;

import com.mojang.blaze3d.platform.InputConstants;
import dev.musicbridge.fancymenu.config.BridgeConfig;
import dev.musicbridge.fancymenu.integration.PlayerView.BarLook;
import dev.musicbridge.fancymenu.model.MusicState;
import dev.musicbridge.fancymenu.model.PlayerControls;
import dev.musicbridge.fancymenu.player.Area;
import dev.musicbridge.fancymenu.player.PixelIcon;
import dev.musicbridge.fancymenu.player.PlayerPlan;
import dev.musicbridge.fancymenu.player.Units;
import dev.musicbridge.fancymenu.service.MusicService;
import dev.musicbridge.fancymenu.smtc.PlayerAction;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * The player with buttons at the edge of a window, for example of the inventory.
 *
 * <p>It is not part of the window, because a window counts everything outside of itself as "throw away what the mouse
 * holds". So it takes a click before the window hears about it, together with its end. All other clicks stay as they are.
 */
final class WindowCard {

    private final MusicService music;
    private final PlayerView view;
    private final Seeking seeking;
    private final Runnable clickSound;
    private final List<CardButton> buttons = List.of(
            new CardButton("previous_track", PlayerAction.PREVIOUS, PlayerControls::previous),
            new CardButton("play_pause", PlayerAction.PLAY_PAUSE, PlayerControls::playPause),
            new CardButton("next_track", PlayerAction.NEXT, PlayerControls::next));

    /** Null if there was no card in the last frame. Clicks only count for what was there to see. */
    private Shown shown;
    /** The buttons of the mouse that were pressed on the card, and the window at which it was. */
    private final Map<Integer, Screen> pressed = new HashMap<>();

    private record CardButton(PlayerAction action, Predicate<PlayerControls> possible, CommandLog log) {

        CardButton(String name, PlayerAction action, Predicate<PlayerControls> possible) {
            this(action, possible, new CommandLog("fmmb_" + name));
        }

        PixelIcon icon(boolean isPlaying) {
            return switch (this.action) {
                case PREVIOUS -> PixelIcon.PREVIOUS;
                case NEXT -> PixelIcon.NEXT;
                default -> isPlaying ? PixelIcon.PAUSE : PixelIcon.PLAY;
            };
        }
    }

    /** What the last frame has shown and where. */
    private record Shown(Screen screen, Area window, Area card, PlayerPlan plan, Units units, MusicState state) {

        /** The card can be a little behind the window. Clicks there still belong to the window. */
        boolean isHit(double x, double y) {
            return this.card.contains(x, y) && !this.window.contains(x, y);
        }

        /** @return negative if there is no button */
        int button(double x, double y) {
            for (int i = 0; i < this.plan.buttons().size(); i++) {
                if (this.plan.buttons().get(i).contains(this.units.column(x), this.units.row(y))) {
                    return i;
                }
            }
            return -1;
        }

        boolean isOnBar(double x, double y) {
            Area bar = this.plan.bar();
            return bar != null && new Area(bar.left(), bar.top() - Seeking.BAR_MARGIN, bar.right(),
                    bar.bottom() + Seeking.BAR_MARGIN).contains(this.units.column(x), this.units.row(y));
        }

        /** How much of the bar is on the left. */
        double share(double x) {
            return (this.units.column(x) - this.plan.bar().left()) / this.plan.bar().width();
        }
    }

    WindowCard(MusicService music, Supplier<BridgeConfig> config, CoverTextures covers, Runnable clickSound) {
        this.music = music;
        this.view = new PlayerView(music, config, covers);
        this.seeking = new Seeking(music);
        this.clickSound = clickSound;
    }

    /** Must be called with every frame of the window. Nothing appears if there is no music or no space. */
    void draw(GuiGraphics graphics, AbstractContainerScreen<?> screen, BridgeConfig settings, double guiScale,
              int mouseX, int mouseY) {
        this.shown = null;
        MusicState state = this.music.state();
        if (!state.hasTrack()) {
            return;
        }
        Area window = Area.of(screen.getGuiLeft(), screen.getGuiTop(), screen.getXSize(), screen.getYSize());
        WindowSpace.find(settings.screens().place(), MusicHud.unit(settings.hud(), guiScale), window,
                Area.of(0, 0, screen.width, screen.height), WindowSurroundings.of(screen, window)).ifPresent(place -> {
            PlayerView.Frame frame = this.view.next(state, this.seeking.position(state), place.form(), place.area(),
                    MusicHud.look(settings, settings.hud().opacityPercent() / 100F));
            this.shown = new Shown(screen, window, place.area(), frame.plan(), frame.units(), state);
            boolean isOnBar = this.shown.isHit(mouseX, mouseY) && this.shown.isOnBar(mouseX, mouseY);
            int marked = this.shown.button(mouseX, mouseY);
            boolean canSeek = state.controls().seek();
            List<PlayerView.Button> looks = new ArrayList<>(this.buttons.size());
            for (CardButton button : this.buttons) {
                looks.add(new PlayerView.Button(button.icon(state.isPlaying()), button.possible().test(state.controls()),
                        looks.size() == marked));
            }
            frame.draw(graphics, looks, !canSeek ? BarLook.LOCKED : isOnBar ? BarLook.MARKED : BarLook.PLAIN);
            if (isOnBar && Seeking.isRefused(state.controls())) {
                screen.setTooltipForNextRenderPass(Tooltip.splitTooltip(Minecraft.getInstance(),
                        Component.translatable(Seeking.LOCKED)));
            }
        });
    }

    /** There is no window any more. */
    void forget() {
        this.shown = null;
        this.pressed.clear();
        this.seeking.release();
    }

    /**
     * @param button of the mouse, like in the next two methods
     * @return whether the click was on the card, so that the window must not get it
     */
    boolean press(Screen screen, double x, double y, int button) {
        // The end of the last click can be missing, for example if the mouse was outside of the game.
        this.pressed.remove(button);
        boolean isLeft = button == InputConstants.MOUSE_BUTTON_LEFT;
        if (isLeft) {
            this.seeking.release();
        }
        if (this.shown == null || this.shown.screen() != screen || !this.shown.isHit(x, y)) {
            return false;
        }
        this.pressed.put(button, screen);
        if (isLeft) {
            click(x, y);
        }
        return true;
    }

    private void click(double x, double y) {
        PlayerControls controls = this.shown.state().controls();
        int hit = this.shown.button(x, y);
        if (hit >= 0) {
            CardButton button = this.buttons.get(hit);
            if (button.possible().test(controls)) {
                this.clickSound.run();
                button.log().follow(this.music.control(button.action()));
            }
        } else if (this.shown.isOnBar(x, y) && controls.seek()) {
            this.clickSound.run();
            this.seeking.press(this.shown.state(), this.shown.share(x));
        }
    }

    /** @return whether this belongs to a click on the card */
    boolean drag(Screen screen, double x, int button) {
        if (this.pressed.get(button) != screen) {
            return false;
        }
        boolean hasBar = this.shown != null && this.shown.plan().bar() != null;
        if (hasBar && button == InputConstants.MOUSE_BUTTON_LEFT) {
            this.seeking.drag(this.shown.state(), this.shown.share(x));
        }
        return true;
    }

    /** @return whether the click has begun on the card. Otherwise the window would throw away what the mouse holds. */
    boolean release(Screen screen, int button) {
        return this.pressed.remove(button) == screen;
    }
}
