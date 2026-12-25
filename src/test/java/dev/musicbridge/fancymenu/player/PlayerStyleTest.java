package dev.musicbridge.fancymenu.player;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlayerStyleTest {

    /** What the eye sees of a colour that covers another one. */
    private static int over(int color, int below) {
        return Winter.mixed(below, color, (color >>> 24) / 255F) | 0xFF000000;
    }

    /** The contrast of the web guidelines for texts, from 1 to 21. From 4.5 on, everybody can read a small text. */
    private static double contrast(int first, int second) {
        double a = luminance(first);
        double b = luminance(second);
        return (Math.max(a, b) + 0.05) / (Math.min(a, b) + 0.05);
    }

    private static double luminance(int color) {
        return 0.2126 * linear(color >> 16) + 0.7152 * linear(color >> 8) + 0.0722 * linear(color);
    }

    private static double linear(int channel) {
        double value = (channel & 0xFF) / 255.0;
        return value <= 0.04045 ? value / 12.92 : Math.pow((value + 0.055) / 1.055, 2.4);
    }

    /** Snow falls behind the player, so the worst background is white. */
    @ParameterizedTest
    @ValueSource(ints = {0xFF000000, 0xFFFFFFFF, 0xFFE07B4C, 0xFF2B3F7A})
    void theChristmasStyleIsReadableEverywhere(int behind) {
        PlayerColors colors = PlayerStyle.CHRISTMAS.colors();
        int background = over(colors.background(), behind);
        assertTrue(contrast(colors.title(), background) >= 4.5, "title " + contrast(colors.title(), background));
        assertTrue(contrast(colors.text(), background) >= 4.5, "text " + contrast(colors.text(), background));
        assertTrue(contrast(colors.button().icon(), colors.button().plate()) >= 4.5);
        assertTrue(contrast(colors.marked().icon(), colors.marked().plate()) >= 4.5);
        assertTrue(contrast(colors.bar(), colors.barRest()) >= 3);
    }

    /** About 75 percent, as the background of the menu should shine through. */
    @Test
    void theChristmasBackgroundIsTransparent() {
        assertEquals(0.75, (PlayerStyle.CHRISTMAS.colors().background() >>> 24) / 255.0, 0.01);
    }

    @Test
    void theButtonsOfAStyleDiffer() {
        for (PlayerStyle style : PlayerStyle.values()) {
            PlayerColors colors = style.colors();
            assertNotEquals(colors.button(), colors.marked());
            assertNotEquals(colors.button(), colors.inactive());
            assertNotEquals(colors.marked(), colors.inactive());
        }
    }

    @Test
    void onlyTheColoursOfTheUserAreReplaced() {
        PlayerColors usual = PlayerStyle.CHRISTMAS.colors();
        assertEquals(usual, usual.with(null, null, null, null));
        PlayerColors own = usual.with(1, 2, 3, 4);
        assertEquals(List.of(1, 2, 3, 4), List.of(own.background(), own.title(), own.text(), own.bar()));
        assertEquals(List.of(usual.frame(), usual.barRest(), usual.noCover(), usual.button(), usual.marked(),
                usual.inactive()), List.of(own.frame(), own.barRest(), own.noCover(), own.button(), own.marked(),
                own.inactive()));
    }

    // --- ornaments ---

    /** Every light changes a little all the time, but never at the same moment as the others, and none goes out. */
    @Test
    void theLightsTwinkleGently() {
        List<Float> last = new ArrayList<>();
        for (long ms = 0; ms < 60_000; ms += 50) {
            List<Float> brightness = new ArrayList<>();
            for (int light = 0; light < 8; light++) {
                float now = Winter.brightness(light, ms);
                assertTrue(now >= 0.6F - 1e-4 && now <= 1 + 1e-4, "" + now);
                assertTrue(last.isEmpty() || Math.abs(now - last.get(light)) < 0.05, "this would be a flash");
                brightness.add(now);
            }
            assertTrue(brightness.stream().distinct().count() > 4, "" + brightness);
            last = brightness;
        }
    }

    @Test
    void coloursCanBeMixed() {
        assertEquals(0xFF102030, Winter.mixed(0xFF102030, 0xFFFFFFFF, 0));
        assertEquals(0xFFFFFFFF, Winter.mixed(0xFF102030, 0xFFFFFFFF, 1));
        assertEquals(0x80808080, Winter.mixed(0, 0xFFFFFFFF, 0.5F));
    }
}
