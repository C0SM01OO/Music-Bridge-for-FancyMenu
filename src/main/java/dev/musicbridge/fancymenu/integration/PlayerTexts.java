package dev.musicbridge.fancymenu.integration;

import de.keksuccino.fancymenu.customization.element.AbstractElement;
import dev.musicbridge.fancymenu.config.BridgeConfig;
import dev.musicbridge.fancymenu.model.MusicState;
import dev.musicbridge.fancymenu.player.PlayerForm;
import dev.musicbridge.fancymenu.player.PlayerParts;
import dev.musicbridge.fancymenu.service.MusicService;
import dev.musicbridge.fancymenu.smtc.HelperStatus;
import net.minecraft.Util;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;

import java.text.Normalizer;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

/** The texts of a player. They are put together when something changes, and not again for every frame. */
final class PlayerTexts {

    /** Notices a new language or font, for example. */
    private static final int MAX_AGE_MS = 250;

    private final MusicService music;
    private final Supplier<BridgeConfig> config;

    /** Everything below belongs to the last answer. */
    private MusicState state;
    private BridgeConfig usedConfig;
    private Optional<Duration> position = Optional.empty();
    private long timeMs;
    private Texts texts;

    /**
     * @param width  in the font of the game, and 0 if there is nothing to see
     * @param isHigh some letters have an accent, which can be above the line
     */
    record Text(Component text, int width, boolean isHigh) {

        static Text of(Component text, Font font) {
            String letters = text.getString();
            return new Text(text, letters.isBlank() ? 0 : font.width(text), hasAccents(letters));
        }

        /** Something above a letter. A tail below it, as in Polish or French, does not matter. */
        private static boolean hasAccents(String letters) {
            return Normalizer.normalize(letters, Normalizer.Form.NFD).chars()
                    .anyMatch(mark -> mark >= 0x300 && mark <= 0x314 || mark == 0x342);
        }

        boolean isEmpty() {
            return this.width == 0;
        }
    }

    /** One line of a player. */
    record Line(Text text, boolean isTitle) {
    }

    /**
     * What belongs to one track and changes together with it.
     *
     * @param artistAndAlbum for players without space for a third line
     * @param isMessage      there is no music, and the first two texts say why and what helps
     */
    record Track(Text title, Text artist, Text album, Text artistAndAlbum, boolean isMessage) {

        /** Only what the user wants to see, and only as many lines as the player has space for. */
        List<Line> lines(PlayerForm form) {
            PlayerParts parts = form.parts();
            boolean together = parts.title() && parts.artist() && parts.album() && form.maxLines() == 2;
            List<Line> lines = new ArrayList<>(PlayerForm.MAX_LINES);
            if (parts.title() || this.isMessage) {
                lines.add(new Line(this.title, true));
            }
            if (parts.artist() || this.isMessage) {
                lines.add(new Line(together && !this.isMessage ? this.artistAndAlbum : this.artist, false));
            }
            if (parts.album() && !together && !this.isMessage) {
                lines.add(new Line(this.album, false));
            }
            lines.removeIf(line -> line.text().isEmpty());
            return lines.subList(0, Math.min(lines.size(), Math.min(form.maxLines(), parts.lines())));
        }
    }

    /**
     * @param time  what has passed and the length of the track, if it is known
     * @param start only what has passed
     * @param end   only the length
     */
    record Texts(Track track, Text time, Text start, Text end) {
    }

    PlayerTexts(MusicService music, Supplier<BridgeConfig> config) {
        this.music = music;
        this.config = config;
    }

    /** @param shownPosition can differ from the state for a moment, because players report a jump late */
    Texts get(MusicState current, Optional<Duration> shownPosition, Font font) {
        long now = Util.getMillis();
        BridgeConfig currentConfig = this.config.get();
        if (this.texts == null || current != this.state || currentConfig != this.usedConfig
                || !shownPosition.equals(this.position) || now - this.timeMs >= MAX_AGE_MS) {
            this.state = current;
            this.usedConfig = currentConfig;
            this.position = shownPosition;
            this.timeMs = now;
            this.texts = create(font);
        }
        return this.texts;
    }

    private Texts create(Font font) {
        String start = this.position.isEmpty() ? "" : MusicPlaceholders.time(this.position.map(Duration::toSeconds));
        String end = start.isEmpty() || !this.state.hasDuration() ? ""
                : MusicPlaceholders.time(this.state.duration().map(Duration::toSeconds));
        return new Texts(track(font), Text.of(Component.literal(end.isEmpty() ? start : start + " / " + end), font),
                Text.of(Component.literal(start), font), Text.of(Component.literal(end), font));
    }

    private Track track(Font font) {
        BridgeConfig.Display display = this.usedConfig.display();
        Optional<String> player = MusicPlaceholders.source(this.state).map(MusicPlaceholders::nameKey);
        String problem = whyThereIsNoMusic();
        Optional<Component> ownTitle = text(this.state.title(), display.fallbackTitle());
        Text title = Text.of(ownTitle.orElseGet(() -> Component.translatable(player.orElse(problem))), font);
        boolean needsHelp = player.isEmpty() && ownTitle.isEmpty();
        Text artist = Text.of(text(this.state.artist(), display.fallbackArtist()).orElseGet(() ->
                needsHelp ? Component.translatable(problem + ".help") : Component.empty()), font);
        Text album = Text.of(text(this.state.album(), display.fallbackAlbum()).orElseGet(Component::empty), font);
        Text both = album.isEmpty() ? artist : artist.isEmpty() ? album
                : Text.of(Component.empty().append(artist.text()).append(" - ").append(album.text()), font);
        return new Track(title, artist, album, both, player.isEmpty());
    }

    private String whyThereIsNoMusic() {
        boolean broken = this.music.helperStatus().state() == HelperStatus.State.FAILED;
        return MusicPlayerElement.TEXTS + (!this.usedConfig.behavior().enabled() ? "turned_off"
                : broken ? "no_connection" : "no_music");
    }

    /** What the player reports, otherwise what the user wants to see instead. */
    private Optional<Component> text(Optional<String> known, String fallback) {
        if (known.isPresent()) {
            return Optional.of(Component.literal(known.get().replace("\u00a7", "")));
        }
        String wanted = MusicPlaceholders.fallback(this.state, this.usedConfig.display(), fallback);
        return wanted.isBlank() ? Optional.empty() : Optional.of(AbstractElement.buildComponent(wanted));
    }
}
