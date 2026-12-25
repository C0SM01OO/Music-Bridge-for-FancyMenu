package dev.musicbridge.fancymenu.config;

import dev.musicbridge.fancymenu.model.MusicSource;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The strict value object, without any file. */
class BridgeConfigTest {

    private static final List<MusicSource> ORDER = List.of(MusicSource.values());

    private static BridgeConfig.Source source(boolean auto, Optional<MusicSource> preferred, List<MusicSource> order,
                                              int refresh) {
        return new BridgeConfig.Source(auto, SourceMode.MAIN_PLAYER, preferred, order, refresh, 0, 0);
    }

    private static BridgeConfig.Covers covers(String directory, int target, int maximum) {
        return new BridgeConfig.Covers(true, CoverMode.PNG_FILE, directory, target, maximum, 64, 32);
    }

    private static BridgeConfig.Display display(String title, int updateInterval) {
        return new BridgeConfig.Display(title, "", "", MissingMetadataBehavior.USE_FALLBACK, true, true,
                updateInterval);
    }

    @Test
    void defaultsAreSafe() {
        BridgeConfig config = BridgeConfig.DEFAULTS;

        assertTrue(config.behavior().enabled());
        assertTrue(config.behavior().autoRefresh());
        assertEquals(false, config.behavior().diagnosticLogging());
        assertEquals(3000, config.behavior().helperTimeoutMs());
        assertTrue(config.source().autoSelect());
        assertEquals(Optional.empty(), config.source().preferred());
        assertEquals(MusicSource.BROWSER, config.source().tieBreakOrder().get(2));
        assertEquals(1000, config.source().refreshIntervalMs());
        assertEquals(1500, config.source().switchDelayMs());
        assertEquals("fmmusicbridge/covers", config.covers().directory());
        assertEquals(CoverMode.PNG_FILE, config.covers().mode());
        assertEquals(32, config.covers().cacheSize());
        assertEquals("", config.display().fallbackTitle());
    }

    @Test
    void valuesOutsideTheirRangeAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> source(true, Optional.empty(), ORDER, 249));
        assertThrows(IllegalArgumentException.class, () -> source(true, Optional.empty(), ORDER, 10_001));
        assertThrows(IllegalArgumentException.class, () -> covers("covers", 31, 256));
        assertThrows(IllegalArgumentException.class, () -> covers("covers", 32, 8193));
        for (int cacheSize : new int[]{1, 501}) {
            assertThrows(IllegalArgumentException.class,
                    () -> new BridgeConfig.Covers(true, CoverMode.PNG_FILE, "covers", 32, 256, 64, cacheSize));
        }
        assertThrows(IllegalArgumentException.class, () -> display("", 49));
        assertThrows(IllegalArgumentException.class,
                () -> new BridgeConfig.Behavior(true, false, true, NoSessionBehavior.SHOW_FALLBACK, 499));
        for (int[] wrong : new int[][] {{0, 4, 4, 100, 100}, {61, 4, 4, 100, 100}, {5, -1, 4, 100, 100},
                {5, 4, 201, 100, 100}, {5, 4, 4, 49, 100}, {5, 4, 4, 201, 100}, {5, 4, 4, 100, 9}, {5, 4, 4, 100, 101}}) {
            assertThrows(IllegalArgumentException.class, () -> new BridgeConfig.Hud(true, HudMode.ALWAYS, wrong[0],
                    HudCorner.TOP_LEFT, wrong[1], wrong[2], wrong[3], wrong[4]));
        }
    }

    @Test
    void contradictoryCombinationsAreRejected() {
        BridgeConfig defaults = BridgeConfig.DEFAULTS;
        assertThrows(IllegalArgumentException.class, () -> source(false, Optional.empty(), ORDER, 1000));
        assertThrows(IllegalArgumentException.class, () -> covers("covers", 512, 256));
        BridgeConfig fast = defaults.with(source(true, Optional.empty(), ORDER, 250));
        assertThrows(IllegalArgumentException.class, () -> fast.with(display("", 251)));
    }

    @Test
    void tieBreakOrderMustListEverySourceOnce() {
        assertThrows(IllegalArgumentException.class, () -> source(true, Optional.empty(), List.of(), 1000));
        assertThrows(IllegalArgumentException.class,
                () -> source(true, Optional.empty(), List.of(MusicSource.SPOTIFY), 1000));
        assertThrows(IllegalArgumentException.class, () -> source(true, Optional.empty(),
                List.of(MusicSource.SPOTIFY, MusicSource.SPOTIFY, MusicSource.BROWSER), 1000));
    }

    @Test
    void nullsUnsafePathsAndBadTextsAreRejected() {
        BridgeConfig defaults = BridgeConfig.DEFAULTS;
        assertThrows(NullPointerException.class, () -> defaults.with((BridgeConfig.Source) null));
        assertThrows(NullPointerException.class, () -> defaults.with((BridgeConfig.Covers) null));
        assertThrows(NullPointerException.class, () -> defaults.with((BridgeConfig.Behavior) null));
        assertThrows(NullPointerException.class, () -> defaults.with((BridgeConfig.Display) null));
        assertThrows(NullPointerException.class, () -> defaults.with((BridgeConfig.Look) null));
        assertThrows(NullPointerException.class, () -> new BridgeConfig.Look(null, true, true));
        assertThrows(NullPointerException.class, () -> defaults.with((BridgeConfig.Hud) null));
        assertThrows(NullPointerException.class,
                () -> new BridgeConfig.Hud(true, null, 5, HudCorner.TOP_LEFT, 4, 4, 100, 100));
        assertThrows(NullPointerException.class,
                () -> new BridgeConfig.Hud(true, HudMode.ALWAYS, 5, null, 4, 4, 100, 100));
        assertThrows(NullPointerException.class, () -> source(true, null, ORDER, 1000));
        assertThrows(NullPointerException.class,
                () -> new BridgeConfig.Source(true, null, Optional.empty(), ORDER, 1000, 0, 0));
        assertThrows(NullPointerException.class, () -> defaults.with((BridgeConfig.Screens) null));
        assertThrows(NullPointerException.class, () -> new BridgeConfig.Screens(true, true, true, true, null));
        assertThrows(NullPointerException.class, () -> covers(null, 32, 256));
        assertThrows(NullPointerException.class, () -> display(null, 50));
        assertThrows(IllegalArgumentException.class, () -> covers("../outside", 32, 256));
        assertThrows(IllegalArgumentException.class, () -> display("x".repeat(129), 50));
        assertThrows(IllegalArgumentException.class, () -> display("a\nb", 50));
    }

    @Test
    void laterChangesToAPassedListHaveNoEffect() {
        List<MusicSource> order = new ArrayList<>(ORDER);
        BridgeConfig.Source source = source(true, Optional.empty(), order, 1000);
        order.clear();

        assertEquals(ORDER, source.tieBreakOrder());
        assertThrows(UnsupportedOperationException.class, () -> source.tieBreakOrder().clear());
    }
}
