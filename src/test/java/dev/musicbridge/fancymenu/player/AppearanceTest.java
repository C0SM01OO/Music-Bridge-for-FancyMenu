package dev.musicbridge.fancymenu.player;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AppearanceTest {

    private static final int VISIBLE_MS = 5_000;

    private final Appearance<String> appearance = new Appearance<>();

    private void assertAlpha(double expected, String value, long ms) {
        assertEquals(expected, this.appearance.update(value, VISIBLE_MS, true, ms), 1e-3);
    }

    @Test
    void everyNewValueIsVisibleForAWhile() {
        assertAlpha(0, "a", 10_000);
        assertAlpha(0.5, "a", 10_150);
        assertAlpha(1, "a", 10_300);
        assertAlpha(1, "a", 14_700);
        assertAlpha(0.5, "a", 14_850);
        assertAlpha(0, "a", 15_000);
        assertAlpha(0, "a", 99_000);
        assertAlpha(0, "b", 100_000);
        assertAlpha(1, "b", 101_000);
        assertAlpha(0, "b", 105_000);
    }

    /** With slow and with fast computers, and even if a frame takes a whole second. */
    @ParameterizedTest
    @ValueSource(ints = {1, 4, 7, 16, 33, 50, 100, 1_000})
    void theNumberOfFramesDoesNotMatter(int msPerFrame) {
        long start = 7_000;
        for (long ms = 0; ms <= 6_000; ms += msPerFrame) {
            assertAlpha(ms < 300 ? ms / 300.0 : ms < 4_700 ? 1 : Math.max(0, (5_000 - ms) / 300.0), "a", start + ms);
        }
    }

    /** Whoever skips several tracks sees all of them, and nothing flickers. */
    @Test
    void aChangeMakesItStayLonger() {
        assertAlpha(0, "a", 0);
        assertAlpha(1, "a", 3_000);
        assertAlpha(1, "b", 4_000);
        assertAlpha(1, "b", 8_700);
        assertAlpha(0.5, "b", 8_850);
        // It has almost gone when the next one comes.
        assertAlpha(0.5, "c", 8_850);
        assertAlpha(1, "c", 9_000);
        assertAlpha(1, "c", 13_550);
        assertAlpha(0, "c", 13_850);
        assertAlpha(0, "a", 13_900);
        assertAlpha(1, "a", 14_200);
    }

    @Test
    void withoutAnimationsThereIsNothingInBetween() {
        for (long ms = 0; ms <= 6_000; ms += 10) {
            assertEquals(ms < VISIBLE_MS ? 1 : 0, this.appearance.update("a", VISIBLE_MS, false, 1_000 + ms));
        }
    }

    @Test
    void itCanBeginAgain() {
        assertAlpha(0, "a", 0);
        assertAlpha(1, "a", 1_000);
        this.appearance.restart();
        assertAlpha(0, "a", 1_100);
        assertAlpha(1, "a", 5_500);
        assertAlpha(0, "a", 6_100);
        assertTrue(VISIBLE_MS > 2 * Appearance.STEP_MS);
    }
}
