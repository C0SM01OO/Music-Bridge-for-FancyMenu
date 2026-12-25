package dev.musicbridge.fancymenu.integration;

import de.keksuccino.fancymenu.customization.ScreenCustomization;
import de.keksuccino.fancymenu.customization.element.AbstractElement;
import de.keksuccino.fancymenu.customization.element.ElementBuilder;
import de.keksuccino.fancymenu.customization.element.ElementRegistry;
import de.keksuccino.fancymenu.customization.element.SerializedElement;
import de.keksuccino.fancymenu.customization.element.anchor.ElementAnchorPoint;
import de.keksuccino.fancymenu.customization.element.anchor.ElementAnchorPoints;
import de.keksuccino.fancymenu.customization.layout.Layout;
import de.keksuccino.fancymenu.customization.layout.LayoutHandler;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;
import java.util.stream.Stream;

/**
 * Shows the music player in menus of the game without the layout editor. Every menu gets a layout of its own for this,
 * which FancyMenu shows together with those of the user. The layouts of the user are never changed.
 *
 * <p>Everything here belongs to the thread of the game, like the layouts of FancyMenu. FancyMenu also writes its small
 * files on this thread and offers no other way.
 */
public class MusicPlayerLayouts {

    /** Above other layouts. Otherwise their images could hide the player. */
    private static final int LAYOUT_INDEX = 100;
    private static final int MARGIN = 4;
    /** The menu bar of FancyMenu hides about this much at the top as long as it is turned on. */
    private static final int MENU_BAR = 14;
    private static final int LOGO_WIDTH = 256;
    /** To the right of the center. The buttons end at 100, and icons that some mods add next to them a little later. */
    private static final int BESIDE_MENU = 146;
    private static final List<Place> CORNERS =
            List.of(Place.TOP_RIGHT, Place.TOP_LEFT, Place.BOTTOM_RIGHT, Place.BOTTOM_LEFT);
    /** Where the settings of the mod can put the player. */
    private static final List<Place> PLACES =
            Stream.concat(Stream.of(Place.BESIDE_MENU), CORNERS.stream()).toList();

    /** A menu of the game that can show the player. */
    public enum Menu {

        /** There are texts in the lower corners: the versions on the left and the copyright on the right. */
        MAIN("title_screen", "music_player_main_menu", TitleScreen::new, 40, 10, -40),
        PAUSE("pause_screen", "music_player_pause_menu", () -> new PauseScreen(true), 0, 0, -80);

        private final String screen;
        private final String layout;
        private final Supplier<Screen> example;
        private final int textsBottomLeft;
        private final int textsBottomRight;
        /** Where the card begins, seen from the center of the screen. */
        private final int card;

        Menu(String screen, String layout, Supplier<Screen> example, int textsBottomLeft, int textsBottomRight, int card) {
            this.screen = screen;
            this.layout = layout;
            this.example = example;
            this.textsBottomLeft = textsBottomLeft;
            this.textsBottomRight = textsBottomRight;
            this.card = card;
        }
    }

    /** Where the player is in a menu. */
    public enum Place {
        OFF,
        /** As a card to the right of the buttons. */
        BESIDE_MENU,
        TOP_RIGHT, TOP_LEFT, BOTTOM_RIGHT, BOTTOM_LEFT,
        /** Where the user has moved it in the layout editor. */
        OWN,
        /** In a layout of the user. */
        USER_LAYOUT
    }

    /** @param choices all places that can be chosen, including the current one. If it is the only one, nothing can. */
    public record Choice(Place current, List<Place> choices) {
    }

    private record Position(ElementAnchorPoint anchor, int x, int y) {

        static Position of(AbstractElement player) {
            return new Position(player.anchorPoint, player.posOffsetX, player.posOffsetY);
        }

        void apply(AbstractElement player) {
            player.anchorPoint = this.anchor;
            player.posOffsetX = this.x;
            player.posOffsetY = this.y;
        }
    }

    /** Where the player is now, and where it could be. */
    public Choice choice(Menu menu) {
        Layout own = LayoutHandler.getLayout(menu.layout);
        Optional<SerializedElement> player = own == null ? Optional.empty() : player(own);
        boolean customized = ScreenCustomization.isCustomizationEnabledForScreen(example(menu), true);
        boolean shown = customized && player.isPresent() && own.isEnabled();
        if (customized && !shown && LayoutHandler.getEnabledLayoutsForScreenIdentifier(menu.screen, true).stream()
                .anyMatch(layout -> player(layout).isPresent())) {
            return new Choice(Place.USER_LAYOUT, List.of(Place.USER_LAYOUT));
        }
        List<Place> choices = new ArrayList<>(List.of(Place.OFF));
        choices.addAll(PLACES);
        Place saved = player.map(element -> place(menu, builder().deserializeElementInternal(element))).orElse(Place.OFF);
        if (saved == Place.OWN) {
            choices.add(Place.OWN);
        }
        return new Choice(shown ? saved : Place.OFF, choices);
    }

    /**
     * Shows the player at another place or hides it. Everything else the user has changed in the layout stays.
     *
     * @param screenWidth the width of the current screen
     */
    public void show(Menu menu, Place place, int screenWidth) {
        Layout layout = LayoutHandler.getLayout(menu.layout);
        if (layout == null) {
            layout = Layout.buildForScreen(menu.screen);
            layout.layoutFile = new File(LayoutHandler.LAYOUT_DIR, menu.layout + ".txt");
            layout.layoutIndex = LAYOUT_INDEX;
            LayoutHandler.addLayout(layout, false);
        }
        if (PLACES.contains(place)) {
            Optional<SerializedElement> saved = player(layout);
            MusicPlayerElement player = (MusicPlayerElement) (saved.isPresent()
                    ? builder().deserializeElementInternal(saved.get()) : builder().buildDefaultInstance());
            player.setParentLayout(layout);
            boolean wasBesideMenu = saved.isPresent() && place(menu, player) == Place.BESIDE_MENU;
            if (place == Place.BESIDE_MENU || wasBesideMenu) {
                player.use(place == Place.BESIDE_MENU ? PlayerOptions.Variant.CARD : PlayerOptions.Variant.BAR);
            }
            boolean besideLogo = (screenWidth - LOGO_WIDTH) / 2 >= player.baseWidth + 2 * MARGIN;
            position(menu, place, player, besideLogo ? MENU_BAR : 0).apply(player);
            player.options.avoidButtons.set(true);
            saved.ifPresent(layout.serializedElements::remove);
            layout.serializedElements.add(builder().serializeElementInternal(player));
            layout.updateLastEditedTime();
        }
        // This also saves the layout.
        layout.setEnabled(place != Place.OFF, false);
        if (!layout.layoutFile.isFile()) {
            throw new IllegalStateException("FancyMenu has not saved the layout");
        }
        if (place != Place.OFF) {
            ScreenCustomization.setCustomizationForScreenEnabled(example(menu), true);
        }
    }

    /** Whether this mod has made the layout. */
    static boolean isOwn(Layout layout) {
        return Arrays.stream(Menu.values()).anyMatch(menu -> menu.layout.equals(layout.getLayoutName()));
    }

    /** FancyMenu wants to have a screen, although only its class matters. */
    Screen example(Menu menu) {
        return menu.example.get();
    }

    private static ElementBuilder<?, ?> builder() {
        ElementBuilder<?, ?> builder = ElementRegistry.getBuilder(MusicPlayerElementBuilder.ID);
        if (builder == null) {
            throw new IllegalStateException("FancyMenu does not know the music player");
        }
        return builder;
    }

    private static Optional<SerializedElement> player(Layout layout) {
        return layout.serializedElements.stream()
                .filter(element -> MusicPlayerElementBuilder.ID.equals(element.getValue("element_type"))).findFirst();
    }

    private static Place place(Menu menu, AbstractElement player) {
        Position current = Position.of(player);
        return PLACES.stream().filter(place -> current.equals(position(menu, place, player, 0))
                || current.equals(position(menu, place, player, MENU_BAR))).findFirst().orElse(Place.OWN);
    }

    /** Positions are relative to the corner or to the center of the screen. */
    private static Position position(Menu menu, Place place, AbstractElement player, int menuBar) {
        int right = -player.baseWidth - MARGIN;
        int bottom = -player.baseHeight - MARGIN;
        return switch (place) {
            case BESIDE_MENU -> new Position(ElementAnchorPoints.MID_CENTERED, BESIDE_MENU, menu.card);
            case TOP_RIGHT -> new Position(ElementAnchorPoints.TOP_RIGHT, right, MARGIN + menuBar);
            case TOP_LEFT -> new Position(ElementAnchorPoints.TOP_LEFT, MARGIN, MARGIN + menuBar);
            case BOTTOM_RIGHT -> new Position(ElementAnchorPoints.BOTTOM_RIGHT, right, bottom - menu.textsBottomRight);
            case BOTTOM_LEFT -> new Position(ElementAnchorPoints.BOTTOM_LEFT, MARGIN, bottom - menu.textsBottomLeft);
            default -> throw new IllegalArgumentException("not a place for the player");
        };
    }
}
