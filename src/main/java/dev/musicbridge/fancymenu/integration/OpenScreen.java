package dev.musicbridge.fancymenu.integration;

import dev.musicbridge.fancymenu.config.BridgeConfig;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.EffectRenderingInventoryScreen;
import net.minecraft.world.inventory.CraftingMenu;

/** What is open during the game, as far as it matters for the music player. */
enum OpenScreen {
    NONE,
    CHAT,
    /** Also in creative mode. */
    INVENTORY,
    CRAFTING,
    /** Everything else with items, also from other mods. */
    CONTAINER,
    /** A menu, a book or the map, for example. */
    OTHER;

    static OpenScreen of(Screen screen) {
        if (screen == null) {
            return NONE;
        } else if (screen instanceof ChatScreen) {
            return CHAT;
        } else if (screen instanceof EffectRenderingInventoryScreen<?>) {
            return INVENTORY;
        } else if (screen instanceof AbstractContainerScreen<?> window) {
            return window.getMenu() instanceof CraftingMenu ? CRAFTING : CONTAINER;
        }
        return OTHER;
    }

    /** Whether the user wants to see the player here. */
    boolean isAllowed(BridgeConfig.Screens settings) {
        return switch (this) {
            case NONE -> true;
            case CHAT -> settings.chat();
            case INVENTORY -> settings.inventory();
            case CRAFTING -> settings.crafting();
            case CONTAINER -> settings.containers();
            case OTHER -> false;
        };
    }

    /** Something with an edge at which there can be a player. */
    boolean isWindow() {
        return this == INVENTORY || this == CRAFTING || this == CONTAINER;
    }
}
