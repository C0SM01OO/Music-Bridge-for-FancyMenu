package dev.musicbridge.fancymenu.player;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FadeTest {

    private final Fade<String> fade = new Fade<>();

    private void frame(String wanted, long ms) {
        this.fade.update(wanted, true, ms);
    }

    private void assertShows(String value, double alpha) {
        assertEquals(value, this.fade.value());
        assertEquals(alpha, this.fade.alpha(), 1e-4);
    }

    /** Whoever opens a menu does not have to wait. */
    @Test
    void theFirstOneIsThereAtOnce() {
        frame("a", 1_000);
        assertShows("a", 1);
        assertEquals(1_000, this.fade.sinceMs());
    }

    @Test
    void theOldOneDisappearsBeforeTheNewOneAppears() {
        frame("a", 0);
        frame("a", 100);
        frame("b", 150);
        assertShows("a", 0.75);
        frame("b", 250);
        assertShows("a", 0.25);
        frame("b", 300);
        assertShows("b", 0);
        assertEquals(300, this.fade.sinceMs());
        frame("b", 400);
        assertShows("b", 0.5);
        frame("b", 500);
        assertShows("b", 1);
        frame("b", 900);
        assertShows("b", 1);
    }

    /** The result only depends on the time. A slow computer sees less steps, but not a slower change. */
    @ParameterizedTest
    @ValueSource(ints = {1, 3, 7, 16, 33, 50, 100, 199})
    void theNumberOfFramesDoesNotMatter(int msPerFrame) {
        frame("a", 0);
        for (long ms = msPerFrame; ms <= 1_000; ms += msPerFrame) {
            frame("b", ms);
            double progress = ms / (double) Fade.STEP_MS;
            assertShows(progress < 1 ? "a" : "b", progress < 1 ? 1 - progress : Math.min(1, progress - 1));
        }
    }

    /** Nothing ever jumps, even if somebody skips several tracks. */
    @Test
    void severalChangesInARowStaySmooth() {
        Random random = new Random(3);
        frame("0", 0);
        String last = "0";
        double lastAlpha = 1;
        String wanted = "0";
        for (long ms = 10; ms < 60_000; ms += 10) {
            if (random.nextInt(ms < 30_000 ? 8 : 60) == 0) {
                wanted = String.valueOf(random.nextInt(4));
            }
            frame(wanted, ms);
            if (this.fade.value().equals(last)) {
                assertEquals(lastAlpha, this.fade.alpha(), 0.0501);
            } else {
                assertTrue(lastAlpha <= 0.0501 && this.fade.alpha() <= 0.0501, "only invisible ones are replaced");
            }
            last = this.fade.value();
            lastAlpha = this.fade.alpha();
        }
        for (long ms = 60_000; ms <= 60_400; ms += 10) {
            frame(wanted, ms);
        }
        assertShows(wanted, 1);
    }

    /** A track that was only there for a moment is never visible. */
    @Test
    void onlyTheLastOneCounts() {
        frame("a", 0);
        frame("b", 100);
        frame("c", 150);
        frame("c", 210);
        assertEquals("c", this.fade.value());

        frame("c", 1_000);
        frame("b", 1_100);
        assertShows("c", 0.5);
        frame("c", 1_150);
        assertShows("c", 0.75);
    }

    @Test
    void withoutAnimationsEverythingChangesAtOnce() {
        frame("a", 0);
        for (String value : List.of("b", "c", "a")) {
            this.fade.update(value, false, 10);
            assertShows(value, 1);
        }
    }

    /** A menu was closed, or the player was hidden. */
    @Test
    void afterABreakNothingIsLeftToReplace() {
        frame("a", 0);
        frame("b", 499);
        assertEquals("b", this.fade.value());
        frame("c", 999);
        assertShows("c", 1);
        assertEquals(999, this.fade.sinceMs());
    }
}
