package dev.musicbridge.fancymenu.integration;

import de.keksuccino.fancymenu.util.rendering.ui.widget.CustomizableWidget;
import de.keksuccino.fancymenu.util.rendering.ui.widget.UniqueWidget;
import dev.musicbridge.fancymenu.player.Area;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;

import java.util.ArrayList;
import java.util.List;

/**
 * What a menu shows apart from the player: the buttons at their current places, also those of other mods and of layouts,
 * and in the main menu the logo, the versions and the copyright. FancyMenu turns these texts into widgets.
 */
final class MenuWidgets {

    /** Turned text, which only fills a small part of its place. */
    private static final String SPLASH = "minecraft_splash_widget";

    private MenuWidgets() {
    }

    static List<Area> of(Screen screen) {
        List<Area> areas = new ArrayList<>();
        for (GuiEventListener child : screen.children()) {
            if (child instanceof AbstractWidget widget && widget.visible && !isHidden(widget)
                    && !isBackground(widget, screen)) {
                areas.add(Area.of(widget.getX(), widget.getY(), widget.getWidth(), widget.getHeight()));
            }
        }
        return areas;
    }

    static boolean isHidden(GuiEventListener widget) {
        // FancyMenu adds both interfaces to all widgets of the game.
        return widget instanceof CustomizableWidget customizable && customizable.isHiddenFancyMenu()
                || widget instanceof UniqueWidget unique && SPLASH.equals(unique.getWidgetIdentifierFancyMenu());
    }

    /** Something this large is no button. The player could never be anywhere then. */
    private static boolean isBackground(AbstractWidget widget, Screen screen) {
        return widget.getWidth() > screen.width / 2 && widget.getHeight() > screen.height / 2;
    }
}
