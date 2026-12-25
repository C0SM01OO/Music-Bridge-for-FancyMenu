package dev.musicbridge.fancymenu.integration;

import dev.musicbridge.fancymenu.config.WindowPlace;
import dev.musicbridge.fancymenu.player.Area;
import dev.musicbridge.fancymenu.player.CoverSide;
import dev.musicbridge.fancymenu.player.FreeSpace.Place;
import dev.musicbridge.fancymenu.player.PlayerForm;
import dev.musicbridge.fancymenu.player.PlayerParts;
import dev.musicbridge.fancymenu.player.PlayerShape;
import net.minecraft.util.Mth;

import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import static dev.musicbridge.fancymenu.config.WindowPlace.ABOVE;
import static dev.musicbridge.fancymenu.config.WindowPlace.BELOW;
import static dev.musicbridge.fancymenu.config.WindowPlace.LEFT;
import static dev.musicbridge.fancymenu.config.WindowPlace.RIGHT;

/** Finds a place for the player at the edge of a window. It only touches the window and hides nothing. */
final class WindowSpace {

    /** Above and below. There is not enough space for the time beside the title. */
    static final PlayerForm FLAT = PlayerForm.of(PlayerShape.BAR, CoverSide.LEFT,
            new PlayerParts(true, true, true, false, false, true, true), false, 1);
    /** On the left and on the right, the best one first. */
    static final List<PlayerForm> TALL = Stream.of(PlayerShape.CARD, PlayerShape.SMALL, PlayerShape.MINI)
            .map(shape -> PlayerForm.of(shape, shape == PlayerShape.CARD ? CoverSide.TOP : CoverSide.LEFT,
                    new PlayerParts(true, true, true, false, true, true, true), false, 1)).toList();

    /** The corners of a window are round. */
    private static final int CORNER = 4;
    /** The cover, the buttons and enough letters of the title. */
    private static final int MIN_COLUMNS = 114;
    /**
     * So much of the player above a window can be behind it, because it is empty at its lower end. In a game window with 1080
     * lines, there are only 24 units above a large chest.
     */
    private static final int BEHIND = 2;

    private WindowSpace() {
    }

    /**
     * @param wanted the edge the user has chosen
     * @param unit   the size the user has chosen. If there is no space for it, the usual one is good enough.
     * @param taken  what must stay visible outside of the window
     * @return empty if there is no space at any edge
     */
    static Optional<Place> find(WindowPlace wanted, double unit, Area window, Area screen, List<Area> taken) {
        for (WindowPlace edge : edges(wanted)) {
            for (double size : unit > 1 ? new double[] {unit, 1} : new double[] {unit}) {
                Optional<Place> free = places(edge, size, window, screen).filter(place -> screen.contains(place.area())
                        && taken.stream().noneMatch(place.area()::overlaps)).findFirst();
                if (free.isPresent()) {
                    return free;
                }
            }
        }
        return Optional.empty();
    }

    /** The wanted one, then the opposite one, then the others. */
    private static List<WindowPlace> edges(WindowPlace wanted) {
        return switch (wanted) {
            case ABOVE, HUD -> List.of(ABOVE, BELOW, LEFT, RIGHT);
            case BELOW -> List.of(BELOW, ABOVE, LEFT, RIGHT);
            case LEFT -> List.of(LEFT, RIGHT, ABOVE, BELOW);
            case RIGHT -> List.of(RIGHT, LEFT, ABOVE, BELOW);
        };
    }

    private static Stream<Place> places(WindowPlace edge, double unit, Area window, Area screen) {
        if (edge == LEFT || edge == RIGHT) {
            return TALL.stream().map(form -> {
                int width = units(form.shape().width(), unit);
                int height = units(form.rows(), unit);
                return new Place(form, Area.of(edge == LEFT ? window.left() - width : window.right(),
                        Math.max(screen.top(), Math.min(window.top(), screen.bottom() - height)), width, height));
            });
        }
        // As much of the title as in the usual size, but a large player is wider than the window then. If that is too much,
        // a part of the title is enough.
        int columns = Mth.clamp(window.width() - 2 * CORNER, MIN_COLUMNS, FLAT.shape().width());
        return IntStream.of(columns, MIN_COLUMNS).mapToObj(count ->
                flat(edge, units(count, unit), units(FLAT.rows(), unit), window, screen));
    }

    private static Place flat(WindowPlace edge, int width, int height, Area window, Area screen) {
        int behind = Math.min(BEHIND, Math.max(0, height - (window.top() - screen.top())));
        return new Place(FLAT, Area.of(window.left() + Math.floorDiv(window.width() - width, 2),
                edge == ABOVE ? window.top() - height + behind : window.bottom(), width, height));
    }

    private static int units(int count, double unit) {
        return Mth.ceil(count * unit);
    }
}
