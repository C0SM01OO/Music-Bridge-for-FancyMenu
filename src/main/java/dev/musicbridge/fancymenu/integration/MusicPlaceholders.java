package dev.musicbridge.fancymenu.integration;

import dev.musicbridge.fancymenu.config.BridgeConfig;
import dev.musicbridge.fancymenu.config.MissingMetadataBehavior;
import dev.musicbridge.fancymenu.model.MusicSource;
import dev.musicbridge.fancymenu.model.MusicState;
import dev.musicbridge.fancymenu.service.KnownPlayers;
import net.minecraft.client.resources.language.I18n;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * What layouts can show. docs/FANCYMENU.md describes every value.
 *
 * <p>FancyMenu asks for the values again and again while it draws a frame. All of them are in memory.
 */
final class MusicPlaceholders {

    private static final String UNKNOWN_TIME = "--:--";

    private final Supplier<MusicState> state;
    private final Supplier<String> noCover;
    private final Supplier<BridgeConfig> config;

    MusicPlaceholders(Supplier<MusicState> state, Supplier<String> noCover, Supplier<BridgeConfig> config) {
        this.state = state;
        this.noCover = noCover;
        this.config = config;
    }

    List<MusicPlaceholder> all() {
        return List.of(
                text("title", MusicState::title, BridgeConfig.Display::fallbackTitle),
                text("artist", MusicState::artist, BridgeConfig.Display::fallbackArtist),
                text("album", MusicState::album, BridgeConfig.Display::fallbackAlbum),
                value("status", MusicPlaceholders::status),
                value("source", state -> source(state).map(MusicPlaceholders::id).orElse("")),
                value("source_name", state -> source(state).map(source -> I18n.get(nameKey(source))).orElse("")),
                value("position", state -> time(state.position().map(Duration::toSeconds))),
                value("duration", state -> time(state.duration().map(Duration::toSeconds))),
                // Whole seconds, so that this and the position always add up to the duration that is shown.
                value("remaining", state -> time(state.duration()
                        .flatMap(end -> state.position().map(position -> end.toSeconds() - position.toSeconds())))),
                value("progress", state -> percent(state.getProgress())),
                value("shuffle", state -> state.shuffle().map(String::valueOf).orElse("")),
                value("repeat", state -> state.repeat().map(MusicPlaceholders::id).orElse("")),
                value("playback_rate", state -> number(state.playbackRate())),
                value("cover", state -> state.cover().orElseGet(this.noCover)),
                value("has_cover", state -> String.valueOf(state.cover().isPresent())));
    }

    private MusicPlaceholder value(String name, Function<MusicState, String> value) {
        return new MusicPlaceholder(name, () -> value.apply(this.state.get()));
    }

    private MusicPlaceholder text(String name, Function<MusicState, Optional<String>> text,
                                  Function<BridgeConfig.Display, String> fallback) {
        return value(name, state -> {
            Optional<String> known = text.apply(state);
            if (known.isPresent()) {
                return PlainText.of(known.get());
            }
            BridgeConfig.Display display = this.config.get().display();
            return fallback(state, display, fallback.apply(display));
        });
    }

    /** What the user wants to see if the player does not know a text. */
    static String fallback(MusicState state, BridgeConfig.Display display, String text) {
        // Only for a player that does not know something. Without a player there is always the fallback.
        boolean leaveEmpty = display.missingMetadata() == MissingMetadataBehavior.LEAVE_EMPTY
                && state.sessionId().isPresent();
        return leaveEmpty ? "" : PlainText.withoutPlaceholders(text);
    }

    private static String status(MusicState state) {
        return state.sessionId().isPresent() ? id(state.status()) : "none";
    }

    static Optional<MusicSource> source(MusicState state) {
        return state.sourceId().flatMap(KnownPlayers::sourceOf);
    }

    static String nameKey(MusicSource source) {
        return "fmmusicbridge.players." + id(source);
    }

    private static String id(Enum<?> value) {
        return value.name().toLowerCase(Locale.ROOT);
    }

    static String time(Optional<Long> known) {
        if (known.isEmpty()) {
            return UNKNOWN_TIME;
        }
        long seconds = known.get();
        long hours = seconds / 3600;
        return hours > 0 ? String.format(Locale.ROOT, "%d:%02d:%02d", hours, seconds / 60 % 60, seconds % 60)
                : String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60);
    }

    /** With a decimal place, so that a progress bar does not move in steps. */
    private static String percent(OptionalDouble progress) {
        return progress.isEmpty() ? "" : String.format(Locale.ROOT, "%.1f", 100 * progress.getAsDouble());
    }

    private static String number(OptionalDouble value) {
        return value.isEmpty() ? ""
                : BigDecimal.valueOf(value.getAsDouble()).stripTrailingZeros().toPlainString();
    }
}
