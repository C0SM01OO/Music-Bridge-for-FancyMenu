package dev.musicbridge.fancymenu.player;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UnitsTest {

    @ParameterizedTest
    @CsvSource({
            // The usual sizes of the interface, then an element of double height.
            "26, 1, 1", "26, 2, 1", "26, 3, 1", "26, 4, 1", "52, 2, 2", "60, 2, 2",
            // Between two sizes, the smaller one, because uneven letters would be hard to read.
            "51, 2, 1.5", "27, 1, 1", "26, 1.5, 0.6666667", "13, 4, 0.5",
            // Less than one pixel for a unit.
            "13, 1, 0.5"})
    void aUnitHasWholePixels(int height, double guiScale, float expected) {
        Units units = Units.of(Area.of(10, 20, 220, height), 26, guiScale);
        assertEquals(expected, units.size(), 1e-6);
        assertTrue(units.y(0) >= 20 && units.y(26) <= 20 + height + 1e-4, "" + units);
        assertEquals(units.y(0) - 20, 20 + height - units.y(26), 1.01 / guiScale, "in the middle");
        assertTrue(units.x(0) >= 10 && units.x(units.columns()) <= 230 + 1e-4, "" + units);
        assertTrue((units.columns() + 1) * units.size() > 220 - 1e-4, "as many as possible: " + units);
        if (expected * guiScale >= 1) {
            assertEquals(units.x(0) - 10, 230 - units.x(units.columns()), 1.01 / guiScale, "in the middle");
        }
    }

    @ParameterizedTest
    @CsvSource({"26, 1, 1, 1", "26, 2, 1.5, 1.5", "26, 1, 1.5, 1", "26, 3, 1.5, 1.3333334", "26, 4, 1.25, 1.25",
            "26, 2, 0.5, 0.5", "26, 3, 0.5, 0.3333333", "52, 1, 0.75, 0.5", "26, 3, 2, 2",
            // There is nothing smaller than a pixel, so these letters cannot be even.
            "26, 1, 0.5, 0.5", "13, 1, 1, 1"})
    void lettersHaveWholePixelsToo(int height, double guiScale, float wanted, float expected) {
        assertEquals(expected, Units.of(Area.of(10, 20, 220, height), 26, guiScale).letters(wanted), 1e-6);
    }

    @Test
    void textsBeginWhereAPixelBegins() {
        Units units = Units.of(Area.of(10, 20, 220, 26), 26, 3);
        for (float position = 10; position < 12; position += 0.05F) {
            float whole = units.whole(position);
            assertEquals(Math.round(whole * 3), whole * 3, 1e-4);
            assertEquals(position, whole, 1 / 6F + 1e-4);
        }
    }

    /** It has nothing in it that could look uneven, but a text must not leave it. */
    @Test
    void nothingMovesInATinyPlayer() {
        Units units = Units.of(Area.of(10, 20, 1, 1), 26, 1);
        assertEquals(20.6F, units.whole(20.6F));
    }

    /** Dividing and multiplying again is not exact. The player must not begin one pixel above its place because of that. */
    @Test
    void evenATinyPlayerIsInItsPlace() {
        for (int rows : new int[]{26, 27, 42, 45, 106}) {
            for (int height = 1; height < rows; height++) {
                assertEquals(20, Units.of(Area.of(10, 20, 220, height), rows, 1).top(), rows + " " + height);
            }
        }
    }

    @ParameterizedTest
    @CsvSource({"26, 1", "42, 1", "52, 0.5", "13, 2"})
    void theNumberOfRowsIsAlwaysTheSame(int rows, float expected) {
        assertEquals(expected, Units.of(Area.of(0, 0, 100, rows == 26 ? 26 : rows == 42 ? 42 : 26), rows, 2).size(), 1e-6);
    }
}
