package dev.musicbridge.fancymenu.screen;

import com.mojang.blaze3d.platform.InputConstants;
import dev.musicbridge.fancymenu.validation.IntRange;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NumberSliderTest {

    private static final int ENTER = InputConstants.KEY_RETURN;

    private final List<Integer> changes = new ArrayList<>();

    private NumberSlider slider(int min, int max, int step, int number) {
        return new NumberSlider(Component.literal("a"), new IntRange(min, max), step, number,
                value -> Component.literal(value + "%"), this.changes::add);
    }

    /** From the middle of the handle at the left end to the one at the right end. */
    private static void drag(NumberSlider slider, double place) {
        slider.onClick(slider.getX() + 4 + place * (slider.getWidth() - 8), slider.getY());
    }

    @ParameterizedTest
    @CsvSource({"50, 200, 25", "10, 100, 5", "0, 200, 2", "1, 60, 1"})
    void theMouseReachesEveryStep(int min, int max, int step) {
        NumberSlider slider = slider(min, max, step, min);
        for (int number = min; number <= max; number += step) {
            drag(slider, (double) (number - min) / (max - min));
            assertEquals(number, slider.number());
            assertEquals("a: " + number + "%", slider.getMessage().getString());
        }
        assertEquals((max - min) / step, this.changes.size(), "every change is reported once");
        for (double place : new double[] {-5, 7}) {
            drag(slider, place);
            assertEquals(place < 0 ? min : max, slider.number());
        }
    }

    /** Forge's own slider forgets to report these changes, and small steps of Minecraft's one change nothing. */
    @ParameterizedTest
    @CsvSource({"50, 200, 25", "10, 100, 5", "0, 200, 2", "1, 60, 1"})
    void theKeyboardMovesByOneStep(int min, int max, int step) {
        NumberSlider slider = slider(min, max, step, min);
        assertFalse(slider.keyPressed(InputConstants.KEY_RIGHT, 0, 0), "this goes to the next button");
        assertEquals(min, slider.number());
        assertTrue(slider.keyPressed(ENTER, 0, 0));
        assertEquals(List.of(), this.changes);
        for (int number = min + step; number <= max; number += step) {
            assertTrue(slider.keyPressed(InputConstants.KEY_RIGHT, 0, 0));
            assertEquals(number, slider.number());
            assertEquals(number, this.changes.get(this.changes.size() - 1));
        }
        slider.keyPressed(InputConstants.KEY_RIGHT, 0, 0);
        assertEquals(max, slider.number());
        slider.keyPressed(InputConstants.KEY_LEFT, 0, 0);
        assertEquals(max - step, slider.number());
        assertEquals("a: " + (max - step) + "%", slider.getMessage().getString());
        slider.keyPressed(ENTER, 0, 0);
        assertFalse(slider.keyPressed(InputConstants.KEY_LEFT, 0, 0));
        assertEquals(max - step, slider.number());
    }

    /** Dragging calls the slider for every pixel. Only a new number is a change. */
    @Test
    void movingWithinOneStepIsNoChange() {
        NumberSlider slider = slider(0, 200, 25, 100);
        for (double place : new double[] {0.46, 0.48, 0.5, 0.52, 0.54}) {
            drag(slider, place);
            assertEquals(100, slider.number());
        }
        assertEquals(List.of(), this.changes);
        drag(slider, 0.6);
        drag(slider, 0.61);
        assertEquals(List.of(125), this.changes);
    }

    /** The file allows every number. Only looking at it must not change it. */
    @Test
    void aNumberBetweenTwoStepsStaysUntilSomebodyMovesTheSlider() {
        NumberSlider slider = slider(50, 200, 25, 111);
        assertEquals(111, slider.number());
        assertEquals("a: 111%", slider.getMessage().getString());
        assertEquals(List.of(), this.changes);
        slider.keyPressed(ENTER, 0, 0);
        slider.keyPressed(InputConstants.KEY_RIGHT, 0, 0);
        assertEquals(125, slider.number());
        slider.keyPressed(InputConstants.KEY_LEFT, 0, 0);
        assertEquals(100, slider.number());
    }
}
