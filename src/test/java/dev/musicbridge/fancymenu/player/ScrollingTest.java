package dev.musicbridge.fancymenu.player;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ScrollingTest {

    /** 50 units take two seconds, and at both ends there is a break of two seconds. */
    @ParameterizedTest
    @CsvSource({"0, 0", "1999, 0", "2000, 0", "2500, 12.5", "3000, 25", "4000, 50", "5999, 50", "6000, 50", "6500, 37.5",
            "7000, 25", "8000, 0", "9999, 0", "10000, 0", "10500, 12.5", "80000000, 0", "80003000, 25"})
    void movesToAndFro(long ms, float expected) {
        assertEquals(expected, Scrolling.offset(50, ms), 1e-3);
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 7, 50, 333, 20_000})
    void theSpeedIsAlwaysTheSame(int tooLong) {
        float last = 0;
        boolean end = false;
        long cycle = 2 * (Scrolling.BREAK_MS + tooLong * 1_000L / Scrolling.UNITS_PER_SECOND);
        for (long ms = 0; ms < 2 * cycle; ms += 20) {
            float offset = Scrolling.offset(tooLong, ms);
            assertTrue(offset >= 0 && offset <= tooLong, "" + offset);
            assertEquals(last, offset, 0.02 * Scrolling.UNITS_PER_SECOND + 0.01);
            end |= offset == tooLong;
            last = offset;
        }
        assertTrue(end, "the end can be read");
    }

    @Test
    void whatFitsStays() {
        for (long ms = 0; ms < 20_000; ms += 100) {
            assertEquals(0, Scrolling.offset(0, ms));
        }
    }
}
