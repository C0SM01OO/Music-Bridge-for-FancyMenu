package dev.musicbridge.fancymenu.screen;

import com.mojang.blaze3d.platform.InputConstants;
import dev.musicbridge.fancymenu.validation.IntRange;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import java.util.function.IntConsumer;
import java.util.function.IntFunction;

/**
 * Chooses a number. The one from Forge does not tell about changes with the keyboard, and Minecraft's own one moves
 * less than one step then.
 */
final class NumberSlider extends AbstractSliderButton {

    private final Component name;
    private final IntRange range;
    private final int step;
    private final IntFunction<Component> text;
    private final IntConsumer change;
    private int number;

    /**
     * @param step   the distance between two numbers one can choose
     * @param number what is chosen now. It can be between two steps.
     * @param text   what is behind the name
     */
    NumberSlider(Component name, IntRange range, int step, int number, IntFunction<Component> text,
                 IntConsumer change) {
        super(0, 0, SettingsList.BUTTON_WIDTH, SettingsList.BUTTON_HEIGHT, Component.empty(), 0);
        this.name = name;
        this.range = range;
        this.step = step;
        this.text = text;
        this.change = change;
        show(number);
    }

    int number() {
        return this.number;
    }

    private void show(int chosen) {
        this.number = chosen;
        this.value = (double) (chosen - this.range.min()) / (this.range.max() - this.range.min());
        updateMessage();
    }

    /** The closest step, but always inside the range. */
    private void choose(double wanted) {
        int chosen = Mth.clamp((int) Math.round(wanted / this.step) * this.step, this.range.min(), this.range.max());
        if (chosen != this.number) {
            this.change.accept(chosen);
        }
        show(chosen);
    }

    /** With the mouse. */
    @Override
    protected void applyValue() {
        choose(this.range.min() + this.value * (this.range.max() - this.range.min()));
    }

    @Override
    public boolean keyPressed(int key, int scanCode, int modifiers) {
        int before = this.number;
        boolean isUsed = super.keyPressed(key, scanCode, modifiers);
        if (isUsed && (key == InputConstants.KEY_LEFT || key == InputConstants.KEY_RIGHT)) {
            choose(before + (key == InputConstants.KEY_LEFT ? -this.step : this.step));
        }
        return isUsed;
    }

    @Override
    protected void updateMessage() {
        setMessage(CommonComponents.optionNameValue(this.name, this.text.apply(this.number)));
    }
}
