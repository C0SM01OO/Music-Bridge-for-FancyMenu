package dev.musicbridge.fancymenu.service;

import dev.musicbridge.fancymenu.model.MusicSource;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Recognises players by the Windows id of their application. Other applications, for example video players, are
 * ignored. docs/HELPER.md lists which of these ids have been checked with the real application.
 */
public final class KnownPlayers {

    /** Beginnings of the ids in lower case. The rest differs between versions and installations. */
    private static final Map<MusicSource, List<String>> PREFIXES = Map.of(
            MusicSource.APPLE_MUSIC, List.of("appleinc.applemusic"),
            MusicSource.SPOTIFY, List.of("spotify"),
            MusicSource.BROWSER, List.of("chrome", "msedge", "brave", "operasoftware.", "vivaldi", "firefox",
                    // Firefox uses a checksum of its folder. These belong to the usual folders.
                    "308046b0af4a39cb", "e7cf176e110c211b"));

    private KnownPlayers() {
    }

    public static Optional<MusicSource> sourceOf(String aumid) {
        String id = aumid.toLowerCase(Locale.ROOT);
        return PREFIXES.entrySet().stream()
                .filter(entry -> entry.getValue().stream().anyMatch(id::startsWith))
                .map(Map.Entry::getKey)
                .findAny();
    }
}
