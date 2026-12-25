package dev.musicbridge.fancymenu.screen;

import com.mojang.logging.LogUtils;
import dev.musicbridge.fancymenu.integration.MusicPlayerLayouts;
import dev.musicbridge.fancymenu.integration.MusicPlayerLayouts.Choice;
import dev.musicbridge.fancymenu.integration.MusicPlayerLayouts.Menu;
import dev.musicbridge.fancymenu.integration.MusicPlayerLayouts.Place;
import org.slf4j.Logger;

import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Where the user wants to see the music player. The layouts of FancyMenu only change when this is saved.
 *
 * <p>If FancyMenu does not work as expected, the player stays where it is, and all other settings can still be used.
 */
final class PlaceDraft {

    private static final Logger LOGGER = LogUtils.getLogger();

    private final MusicPlayerLayouts layouts;
    private final Map<Menu, Choice> saved = new EnumMap<>(Menu.class);
    private final Map<Menu, Place> chosen = new EnumMap<>(Menu.class);
    private boolean failed;

    PlaceDraft(MusicPlayerLayouts layouts) {
        this.layouts = layouts;
        for (Menu menu : Menu.values()) {
            Choice choice = new Choice(Place.OFF, List.of(Place.OFF));
            try {
                choice = layouts.choice(menu);
            } catch (RuntimeException | LinkageError problem) {
                report(problem);
            }
            this.saved.put(menu, choice);
            this.chosen.put(menu, choice.current());
        }
    }

    List<Place> choices(Menu menu) {
        return this.saved.get(menu).choices();
    }

    Place get(Menu menu) {
        return this.chosen.get(menu);
    }

    void set(Menu menu, Place place) {
        this.chosen.put(menu, place);
    }

    /** Whether FancyMenu has refused something the last time it was asked. */
    boolean hasFailed() {
        return this.failed;
    }

    /** Only touches the menus for which the user has chosen something else. */
    void save(int screenWidth) {
        this.failed = false;
        this.chosen.forEach((menu, place) -> {
            if (place == this.saved.get(menu).current()) {
                return;
            }
            try {
                this.layouts.show(menu, place, screenWidth);
                this.saved.put(menu, new Choice(place, choices(menu)));
            } catch (RuntimeException | LinkageError problem) {
                report(problem);
            }
        });
    }

    private void report(Throwable problem) {
        this.failed = true;
        // Without its message. It could contain a path and with it the name of the Windows user.
        LOGGER.error("Cannot use the layouts of FancyMenu: {} at {}", problem.getClass().getSimpleName(),
                Arrays.toString(problem.getStackTrace()));
    }
}
