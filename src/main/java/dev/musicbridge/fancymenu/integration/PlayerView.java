package dev.musicbridge.fancymenu.integration;

import dev.musicbridge.fancymenu.config.BridgeConfig;
import dev.musicbridge.fancymenu.integration.PlayerTexts.Text;
import dev.musicbridge.fancymenu.integration.PlayerTexts.Texts;
import dev.musicbridge.fancymenu.integration.PlayerTexts.Track;
import dev.musicbridge.fancymenu.model.MusicState;
import dev.musicbridge.fancymenu.player.Area;
import dev.musicbridge.fancymenu.player.Fade;
import dev.musicbridge.fancymenu.player.PixelIcon;
import dev.musicbridge.fancymenu.player.PlayerColors;
import dev.musicbridge.fancymenu.player.PlayerForm;
import dev.musicbridge.fancymenu.player.PlayerPainter;
import dev.musicbridge.fancymenu.player.PlayerPlan;
import dev.musicbridge.fancymenu.player.PlayerShape;
import dev.musicbridge.fancymenu.player.Scrolling;
import dev.musicbridge.fancymenu.player.Units;
import dev.musicbridge.fancymenu.player.Winter;
import dev.musicbridge.fancymenu.service.MusicService;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * Draws a player, the same way in menus and in the game. Every player needs its own view, because it remembers what was
 * there before. That way, a new track replaces the last one gently.
 */
final class PlayerView {

    /** New covers come a little later than new titles. Until then, the old one is better than none. */
    private static final int COVER_WAIT_MS = 700;
    private static final String NO_COVER = "";
    private static final Area NO_GAP = Area.of(0, 0, 0, 0);
    /** So many are used by the frame and by snow. */
    private static final int ROWS_AT_THE_TOP = 2;

    private final PlayerTexts texts;
    private final CoverTextures covers;
    private final Fade<Track> track = new Fade<>();
    private final Fade<String> cover = new Fade<>();
    private long lastCoverMs;
    private final Shortened[] shortened = new Shortened[PlayerForm.MAX_LINES];

    /**
     * What the user has chosen.
     *
     * @param ornaments empty if there are none
     * @param animated  whether anything moves
     * @param twinkling whether the lights do that too
     */
    record Look(PlayerColors colors, Optional<Winter> ornaments, boolean animated, boolean twinkling, float opacity) {
    }

    /** How a button is at the moment. */
    record Button(PixelIcon icon, boolean active, boolean marked) {
    }

    enum BarLook {
        PLAIN,
        /** The mouse is there, and a click has an effect. */
        MARKED,
        /** Whoever could click there sees that the music player does not allow it. */
        LOCKED
    }

    private record Shortened(Text text, int width, FormattedCharSequence result) {
    }

    PlayerView(MusicService music, Supplier<BridgeConfig> config, CoverTextures covers) {
        this.texts = new PlayerTexts(music, config);
        this.covers = covers;
    }

    /**
     * Begins a frame. Nothing is drawn yet.
     *
     * @param position can differ from the state for a moment
     */
    Frame next(MusicState state, Optional<Duration> position, PlayerForm form, Area area, Look look) {
        return new Frame(state, position, form, area, look);
    }

    /** Everything that belongs to one frame. */
    final class Frame {

        private final Font font = Minecraft.getInstance().font;
        private final double guiScale = Minecraft.getInstance().getWindow().getGuiScale();
        private final long now = Util.getMillis();
        private final PlayerForm form;
        private final Area area;
        private final Look look;
        private final Units units;
        private final float letters;
        private final Texts current;
        private final List<PlayerTexts.Line> lines;
        /** From 0 to 1, or negative if it is unknown. */
        private final float progress;
        private final PlayerPlan plan;
        private final int coverSize;

        private Frame(MusicState state, Optional<Duration> position, PlayerForm form, Area area, Look look) {
            this.form = form;
            this.area = area;
            this.look = look;
            this.units = Units.of(area, form.rows(), this.guiScale);
            this.letters = this.units.letters(form.letters());
            this.current = PlayerView.this.texts.get(state, position, this.font);
            PlayerView.this.track.update(this.current.track(), look.animated(), this.now);
            this.lines = PlayerView.this.track.value().lines(form);
            this.progress = position.isEmpty() || !state.hasDuration() ? -1
                    : Mth.clamp((float) position.get().toMillis() / state.duration().orElseThrow().toMillis(), 0, 1);
            boolean time = form.parts().time();
            this.plan = PlayerPlan.of(form, new PlayerPlan.Content(this.lines.size(),
                    time ? width(this.current.time()) : 0, time ? width(this.current.start()) : 0,
                    time ? width(this.current.end()) : 0, form.parts().bar() && this.progress >= 0),
                    this.units.columns());
            this.coverSize = this.plan.cover() == null ? 0 : Math.max(1,
                    (int) Math.round(this.plan.cover().width() * this.units.size() * this.guiScale));
            if (this.plan.cover() != null) {
                PlayerView.this.cover.update(wantedCover(state), look.animated(), this.now);
            }
        }

        PlayerPlan plan() {
            return this.plan;
        }

        Units units() {
            return this.units;
        }

        /** In units and with letters of the current size. */
        private int width(Text text) {
            return Mth.ceil(text.width() * this.letters);
        }

        private String wantedCover(MusicState state) {
            PlayerView view = PlayerView.this;
            if (state.cover().isPresent() && view.covers.get(state.cover().get(), this.coverSize) != null) {
                view.lastCoverMs = this.now;
                return state.cover().get();
            }
            boolean isComing = state.coverAvailable() && this.now - view.lastCoverMs < COVER_WAIT_MS;
            return isComing && view.cover.value() != null ? view.cover.value() : NO_COVER;
        }

        /**
         * @param buttons what is in the places for the buttons
         */
        void draw(GuiGraphics graphics, List<Button> buttons, BarLook bar) {
            PlayerPainter painter = new PlayerPainter(graphics, this.font, this.units, this.look.opacity());
            painter.together(() -> {
                drawBackground(painter);
                painter.inUnits(() -> drawParts(painter, buttons, bar));
            });
            Fade<String> shown = PlayerView.this.cover;
            ResourceLocation image = this.plan.cover() == null || shown.value().equals(NO_COVER) ? null
                    : PlayerView.this.covers.get(shown.value(), this.coverSize);
            if (image != null) {
                painter.faded(shown.alpha()).image((inUnits, opacity) ->
                        PlayerView.this.covers.draw(inUnits, image, this.plan.cover(), opacity));
            }
            painter.together(() -> drawTexts(painter));
        }

        private void drawBackground(PlayerPainter painter) {
            PlayerColors colors = this.look.colors();
            PlayerShape shape = this.form.shape();
            Optional<Winter> winter = this.look.ornaments();
            Area gap = shape == PlayerShape.CARD ? NO_GAP : gapAboveTitle();
            painter.background(this.area, winter.map(ornaments -> ornaments.above(shape)).orElse(0),
                    colors.background(), colors.frame(), gap);
            winter.ifPresent(ornaments -> painter.inUnitsFrom(this.area, () ->
                    ornaments.draw(painter, shape, this.units.columns(), gap, this.look.twinkling(), this.now)));
        }

        /** Accents need the place of the frame and the snow. Both would make them hard to read. */
        private Area gapAboveTitle() {
            if (this.plan.lines().isEmpty() || !this.lines.get(0).text().isHigh()) {
                return NO_GAP;
            }
            PlayerPlan.Line line = this.plan.lines().get(0);
            boolean isBelow = line.top() - PlayerPainter.ACCENT * this.letters >= ROWS_AT_THE_TOP;
            int width = Math.min(width(this.lines.get(0).text()), line.right() - line.left());
            return isBelow ? NO_GAP : Area.of(line.left() - 1, 0, width + 2, ROWS_AT_THE_TOP);
        }

        private void drawParts(PlayerPainter painter, List<Button> buttons, BarLook bar) {
            PlayerColors colors = this.look.colors();
            Fade<String> shownCover = PlayerView.this.cover;
            if (this.plan.cover() != null && shownCover.value().equals(NO_COVER)) {
                PlayerPainter faded = painter.faded(shownCover.alpha());
                faded.fill(this.plan.cover(), colors.noCover());
                faded.icon(PixelIcon.NOTE, this.plan.cover(), colors.text());
            }
            for (int i = 0; i < Math.min(buttons.size(), this.plan.buttons().size()); i++) {
                Button button = buttons.get(i);
                painter.button(button.icon(), this.plan.buttons().get(i),
                        !button.active() ? colors.inactive() : button.marked() ? colors.marked() : colors.button());
            }
            if (this.plan.bar() != null) {
                drawBar(painter, bar);
            }
        }

        private void drawBar(PlayerPainter painter, BarLook barLook) {
            Area bar = this.plan.bar();
            PlayerColors colors = this.look.colors();
            int reached = bar.left() + Math.round(this.progress * bar.width());
            if (barLook == BarLook.LOCKED) {
                // Only a thin line without a marker, in the colour of the texts. That is no slider.
                int top = bar.top() + bar.height() / 2;
                painter.fill(new Area(reached, top, bar.right(), top + 1), colors.barRest());
                painter.fill(new Area(bar.left(), top, reached, top + 1), colors.text());
                return;
            }
            int bottom = bar.bottom() + (barLook == BarLook.MARKED ? 1 : 0);
            painter.fill(new Area(reached, bar.top(), bar.right(), bottom), colors.barRest());
            painter.fill(new Area(bar.left(), bar.top(), reached, bottom), colors.bar());
            if (this.form.shape() == PlayerShape.CARD) {
                this.look.ornaments().ifPresent(winter -> painter.icon(PixelIcon.SNOWFLAKE,
                        new Area(reached, bar.top(), reached + 1, bar.bottom()), winter.snow()));
            }
        }

        private void drawTexts(PlayerPainter painter) {
            PlayerColors colors = this.look.colors();
            PlayerPainter faded = painter.faded(PlayerView.this.track.alpha());
            for (int i = 0; i < this.plan.lines().size(); i++) {
                PlayerTexts.Line line = this.lines.get(i);
                drawLine(faded, i, line.text(), this.plan.lines().get(i),
                        line.isTitle() ? colors.title() : colors.text());
            }
            drawTime(painter, this.current.time(), this.plan.time());
            drawTime(painter, this.current.start(), this.plan.start());
            drawTime(painter, this.current.end(), this.plan.end());
        }

        private void drawLine(PlayerPainter painter, int number, Text text, PlayerPlan.Line line, int color) {
            int width = width(text);
            int space = line.right() - line.left();
            if (width <= space || this.look.animated()) {
                painter.text(text.text().getVisualOrderText(), line, width, this.letters,
                        Scrolling.offset(Math.max(0, width - space), this.now - PlayerView.this.track.sinceMs()),
                        this.form.line(), color);
                return;
            }
            Shortened last = PlayerView.this.shortened[number];
            int letters = Mth.floor(space / this.letters);
            if (last == null || last.width() != letters || !last.text().equals(text)) {
                last = new Shortened(text, letters, shorten(text, letters));
                PlayerView.this.shortened[number] = last;
            }
            painter.text(last.result(), line, Mth.ceil(this.font.width(last.result()) * this.letters), this.letters, 0,
                    this.form.line(), color);
        }

        private FormattedCharSequence shorten(Text text, int width) {
            FormattedText begin = this.font.substrByWidth(text.text(),
                    Math.max(0, width - this.font.width(CommonComponents.ELLIPSIS)));
            return Language.getInstance().getVisualOrder(FormattedText.composite(begin, CommonComponents.ELLIPSIS));
        }

        private void drawTime(PlayerPainter painter, Text text, PlayerPlan.Line line) {
            if (line != null) {
                painter.text(text.text().getVisualOrderText(), line, width(text), this.letters, 0, this.form.line(),
                        this.look.colors().text());
            }
        }
    }
}
