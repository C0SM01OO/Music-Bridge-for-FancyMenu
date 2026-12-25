package dev.musicbridge.fancymenu.integration;

import dev.musicbridge.fancymenu.player.Area;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.EffectRenderingInventoryScreen;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
import net.minecraft.client.gui.screens.recipebook.RecipeUpdateListener;
import net.minecraft.world.inventory.Slot;

import java.util.List;

/**
 * What the game shows around a window: buttons and places for items, also those of other mods, the recipe book, potion
 * effects and the tabs of the creative mode. All numbers are from the classes that draw these things.
 */
final class WindowSurroundings {

    private static final int BOOK_WIDTH = 147;
    private static final int BOOK_HEIGHT = 166;
    /** How far the tabs of the book are outside of it. */
    private static final int BOOK_TABS = 30;
    /** The book moves so far to the left to leave space for the window. */
    private static final int BOOK_SHIFT = 86;
    /** With less than this, the book is in front of the window instead. */
    private static final int BOOK_BESIDE_WINDOW = 379;

    private static final int EFFECTS_GAP = 2;
    private static final int EFFECTS_WIDTH = 120;
    /** Without names. With less space than this, there are no effects at all. */
    private static final int EFFECTS_SMALL_WIDTH = 32;
    /** The game moves many effects closer together, so that they never need more than this. */
    private static final int EFFECTS_HEIGHT = 166;

    private static final int CREATIVE_TABS = 32;

    /** With its border. */
    private static final int SLOT = 18;

    private WindowSurroundings() {
    }

    /** @param window the place of the window on the screen */
    static List<Area> of(AbstractContainerScreen<?> screen, Area window) {
        List<Area> areas = MenuWidgets.of(screen);
        if (screen instanceof RecipeUpdateListener listener && isOpen(listener.getRecipeBookComponent())) {
            int left = (screen.width - BOOK_WIDTH) / 2 - (screen.width < BOOK_BESIDE_WINDOW ? 0 : BOOK_SHIFT);
            areas.add(Area.of(left - BOOK_TABS, (screen.height - BOOK_HEIGHT) / 2, BOOK_TABS + BOOK_WIDTH, BOOK_HEIGHT));
        }
        if (screen instanceof EffectRenderingInventoryScreen<?> && hasEffects()) {
            int left = window.right() + EFFECTS_GAP;
            int space = screen.width - left;
            if (space >= EFFECTS_SMALL_WIDTH) {
                areas.add(Area.of(left, window.top(), space < EFFECTS_WIDTH ? EFFECTS_SMALL_WIDTH : EFFECTS_WIDTH,
                        EFFECTS_HEIGHT));
            }
        }
        if (screen instanceof CreativeModeInventoryScreen) {
            areas.add(Area.of(window.left(), window.top() - CREATIVE_TABS, window.width(), CREATIVE_TABS));
            areas.add(Area.of(window.left(), window.bottom(), window.width(), CREATIVE_TABS));
        }
        for (Slot slot : screen.getMenu().slots) {
            if (slot.isActive() && !isInside(slot, window)) {
                areas.add(Area.of(window.left() + slot.x - 1, window.top() + slot.y - 1, SLOT, SLOT));
            }
        }
        return areas;
    }

    /** The place of a slot is relative to the window. */
    private static boolean isInside(Slot slot, Area window) {
        return slot.x > 0 && slot.y > 0 && slot.x + SLOT - 1 <= window.width() && slot.y + SLOT - 1 <= window.height();
    }

    /** Some mods remove the book from the window. */
    private static boolean isOpen(RecipeBookComponent book) {
        return book != null && book.isVisible();
    }

    private static boolean hasEffects() {
        Minecraft game = Minecraft.getInstance();
        return game.player != null && !game.player.getActiveEffects().isEmpty();
    }
}
