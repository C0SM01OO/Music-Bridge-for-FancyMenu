package dev.musicbridge.fancymenu.config;

import dev.musicbridge.fancymenu.model.MusicSource;
import dev.musicbridge.fancymenu.player.PlayerStyle;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Files that were written by earlier versions of this mod. Then a user has changed some of the values. Version 0.2.0 wrote
 * the same file as 0.1.0.
 */
class OldConfigsTest {

    @TempDir
    Path directory;

    @ParameterizedTest
    @ValueSource(strings = {"0.1.0", "0.3.0"})
    void everythingTheUserHasChosenStays(String version) throws IOException {
        Path path = this.directory.resolve("fmmusicbridge-client.toml");
        try (InputStream old = Objects.requireNonNull(getClass().getResourceAsStream("/old-configs/" + version + ".toml"))) {
            Files.copy(old, path);
        }
        List<String> before = settings(path);

        BridgeConfig expected = new BridgeConfig(
                new BridgeConfig.Source(true, SourceMode.MAIN_PLAYER, Optional.of(MusicSource.SPOTIFY),
                        List.of(MusicSource.SPOTIFY, MusicSource.BROWSER, MusicSource.APPLE_MUSIC), 1000, 2500, 1000),
                new BridgeConfig.Covers(true, CoverMode.DYNAMIC_TEXTURE, "fmmusicbridge/covers", 512, 2048, 4096, 32),
                new BridgeConfig.Behavior(true, false, true, NoSessionBehavior.KEEP_LAST_TRACK, 3000),
                new BridgeConfig.Display("Cisza: za\u017c\u00f3\u0142\u0107", "", "", MissingMetadataBehavior.USE_FALLBACK,
                        false, true, 250),
                BridgeConfig.DEFAULTS.look(), BridgeConfig.DEFAULTS.hud(),
                // What is new starts with its usual value.
                BridgeConfig.DEFAULTS.screens());
        if (version.equals("0.3.0")) {
            expected = expected.with(new BridgeConfig.Look(PlayerStyle.NORMAL, true, false))
                    .with(new BridgeConfig.Hud(true, HudMode.AFTER_TRACK_CHANGE, 12, HudCorner.TOP_LEFT, 30, 4, 150, 60));
        }
        try (TestConfigFile file = new TestConfigFile(path)) {
            assertEquals(expected, file.manager.current());
            BridgeConfig changed = expected.with(new BridgeConfig.Screens(true, false, true, true, WindowPlace.RIGHT));
            assertEquals(BridgeConfigStore.SaveResult.SAVED, file.save(changed));
            expected = changed;
        }
        try (TestConfigFile file = new TestConfigFile(path)) {
            assertEquals(expected, file.manager.current());
        }
        List<String> after = settings(path);
        assertTrue(after.containsAll(before), "nothing is missing");
        assertTrue(after.size() > before.size(), "the new settings are there");
    }

    /** Without comments and empty lines. */
    private static List<String> settings(Path path) throws IOException {
        return Files.readAllLines(path).stream().map(String::strip).filter(line -> !line.isEmpty() && !line.startsWith("#"))
                .toList();
    }
}
