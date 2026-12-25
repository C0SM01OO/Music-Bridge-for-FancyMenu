package dev.musicbridge.fancymenu.model;

import java.util.Locale;
import java.util.Optional;

/** The kinds of players the user can prefer or rank. */
public enum MusicSource {
    APPLE_MUSIC,
    SPOTIFY,
    /** Any web browser. Windows does not reveal which site is playing. */
    BROWSER;

    /** Finds a source by its name, ignoring case. Never throws. */
    public static Optional<MusicSource> byName(Object name) {
        if (name instanceof String text) {
            for (MusicSource source : values()) {
                if (source.name().equals(text.toUpperCase(Locale.ROOT))) {
                    return Optional.of(source);
                }
            }
        }
        return Optional.empty();
    }
}
