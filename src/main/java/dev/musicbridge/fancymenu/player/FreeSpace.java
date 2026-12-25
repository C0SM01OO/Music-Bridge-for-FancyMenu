package dev.musicbridge.fancymenu.player;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

/** Finds a place where the player hides nothing in a menu. If there is not enough space, the player becomes smaller. */
public final class FreeSpace {

    /** About one row of buttons. Any further, the player would no longer be where the user wants it. */
    private static final int MAX_SHIFT = 24;

    /** The player in a certain form at a certain place on the screen. */
    public record Place(PlayerForm form, Area area) {
    }

    private FreeSpace() {
    }

    /**
     * @param form   the one the user has chosen
     * @param wanted where the user wants to have it
     * @param screen the whole screen
     * @param taken  what must stay visible
     * @return empty if not even the smallest player fits anywhere near
     */
    public static Optional<Place> find(PlayerForm form, Area wanted, Area screen, List<Area> taken) {
        Optional<Area> large = free(wanted, screen, taken);
        if (large.isPresent()) {
            return Optional.of(new Place(form, large.get()));
        }
        // Whoever has a larger player gets larger replacements too, as long as they fit.
        double unit = (double) wanted.height() / form.rows();
        for (double size : unit > 1 ? new double[]{unit, 1} : new double[]{unit}) {
            for (PlayerForm smaller : form.smaller()) {
                int width = (int) Math.ceil(smaller.shape().width() * size);
                int height = (int) Math.ceil(smaller.rows() * size);
                Optional<Area> area = corners(wanted, width, height, screen).map(corner -> free(corner, screen, taken))
                        .flatMap(Optional::stream).findFirst();
                if (area.isPresent()) {
                    return Optional.of(new Place(smaller, area.get()));
                }
            }
        }
        return Optional.empty();
    }

    /** The smaller player begins in the corner of the larger one that is closest to the edges of the screen. */
    private static Stream<Area> corners(Area wanted, int width, int height, Area screen) {
        int right = wanted.right() - width;
        int bottom = wanted.bottom() - height;
        boolean isRight = wanted.left() + wanted.right() > screen.left() + screen.right();
        boolean isBottom = wanted.top() + wanted.bottom() > screen.top() + screen.bottom();
        int top = isBottom ? bottom : wanted.top();
        return Stream.of(isRight ? right : wanted.left(), isRight ? wanted.left() : right)
                .map(left -> Area.of(left, top, width, height));
    }

    /** The place itself, or the nearest one above or below it that is right next to what is in the way. */
    private static Optional<Area> free(Area wanted, Area screen, List<Area> taken) {
        List<Integer> shifts = new ArrayList<>(List.of(0));
        for (Area other : taken) {
            shifts.add(other.top() - wanted.bottom());
            shifts.add(other.bottom() - wanted.top());
        }
        return new LinkedHashSet<>(shifts).stream().filter(shift -> Math.abs(shift) <= MAX_SHIFT)
                .sorted(Comparator.comparingInt(Math::abs)).map(shift -> wanted.moved(0, shift))
                .filter(area -> screen.contains(area) && taken.stream().noneMatch(area::overlaps)).findFirst();
    }
}
