package dev.musicbridge.fancymenu.player;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FreeSpaceTest {

    private static final PlayerParts ALL = new PlayerParts(true, true, true, false, true, true, true);
    private static final PlayerForm BAR = PlayerForm.of(PlayerShape.BAR, CoverSide.LEFT, ALL, true, 1);
    private static final PlayerForm WITHOUT_COVER = PlayerForm.of(PlayerShape.BAR, CoverSide.LEFT,
            new PlayerParts(false, true, true, false, true, true, true), true, 1);
    private static final Area SCREEN = Area.of(0, 0, 480, 270);
    private static final Area BOTTOM_RIGHT = Area.of(256, 230, 220, 26);

    private record Found(PlayerShape shape, Area area) {
    }

    private static Optional<Found> search(PlayerForm form, Area wanted, List<Area> taken) {
        return FreeSpace.find(form, wanted, SCREEN, taken).map(place -> new Found(place.form().shape(), place.area()));
    }

    private static Found find(Area wanted, Area... taken) {
        return search(BAR, wanted, List.of(taken)).orElseThrow();
    }

    @Test
    void nothingChangesIfThereIsEnoughSpace() {
        assertEquals(new Found(PlayerShape.BAR, BOTTOM_RIGHT), find(BOTTOM_RIGHT));
        // They only touch it.
        assertEquals(new Found(PlayerShape.BAR, BOTTOM_RIGHT),
                find(BOTTOM_RIGHT, new Area(0, 0, 480, 230), new Area(0, 230, 256, 270), new Area(256, 256, 480, 270)));
    }

    /** At most one row of buttons, and always the shorter way. */
    @ParameterizedTest
    @CsvSource({"250, 260, 224", "225, 235, 235", "240, 246, 214", "233, 239, 239", "232, 254, 206"})
    void aSmallObstacleOnlyMovesThePlayer(int top, int bottom, int expected) {
        assertEquals(new Found(PlayerShape.BAR, BOTTOM_RIGHT.moved(0, expected - 230)),
                find(BOTTOM_RIGHT, new Area(300, top, 310, bottom)));
    }

    @Test
    void furtherAwayTheSmallerPlayerIsBetter() {
        assertEquals(new Found(PlayerShape.BAR, BOTTOM_RIGHT.moved(0, -24)),
                find(BOTTOM_RIGHT, new Area(300, 232, 310, 270)));
        assertEquals(PlayerShape.SMALL, find(BOTTOM_RIGHT, new Area(300, 231, 310, 270)).shape());
    }

    @Test
    void aSecondObstacleCanBeInTheWay() {
        assertEquals(Area.of(256, 220, 220, 26), find(BOTTOM_RIGHT, new Area(300, 246, 310, 256), new Area(256, 0, 480, 215))
                .area());
        // Above the first one is the second one, so the only way is down.
        assertEquals(Area.of(256, 244, 220, 26), find(BOTTOM_RIGHT, new Area(300, 238, 310, 244), new Area(256, 0, 480, 230))
                .area());
    }

    /** It begins in the corner where the user wanted to have the large one. */
    @Test
    void theSmallerPlayerIsInTheSameCorner() {
        Area wall = new Area(230, 0, 250, 270);
        assertEquals(new Found(PlayerShape.SMALL, Area.of(396, 214, 80, 42)), find(Area.of(256, 230, 220, 26),
                new Area(350, 200, 360, 270)));
        assertEquals(new Found(PlayerShape.SMALL, Area.of(4, 214, 80, 42)), find(Area.of(4, 230, 220, 26),
                new Area(110, 200, 120, 270)));
        assertEquals(new Found(PlayerShape.SMALL, Area.of(396, 4, 80, 42)), find(Area.of(256, 4, 220, 26),
                new Area(300, 0, 310, 60)));
        assertEquals(new Found(PlayerShape.SMALL, Area.of(4, 4, 80, 42)), find(Area.of(4, 4, 220, 26), wall,
                new Area(200, 0, 210, 60)));
        // The other end is still better than an even smaller one.
        assertEquals(new Found(PlayerShape.SMALL, Area.of(256, 214, 80, 42)), find(BOTTOM_RIGHT,
                new Area(400, 0, 480, 270)));
    }

    @Test
    void theSmallestPlayerIsTheLastChoice() {
        Area left = new Area(0, 0, 440, 270);
        assertEquals(new Found(PlayerShape.MINI, Area.of(444, 211, 32, 45)), find(BOTTOM_RIGHT, left));
        assertEquals(Optional.empty(), search(BAR, BOTTOM_RIGHT, List.of(left, new Area(440, 200, 460, 215), new Area(460, 238, 470, 250))));
        // Without a cover, less height is enough.
        assertEquals(new Found(PlayerShape.MINI, Area.of(444, 218, 32, 27)), search(
                WITHOUT_COVER, BOTTOM_RIGHT, List.of(left, new Area(440, 200, 460, 215),
                        new Area(460, 245, 470, 250))).orElseThrow());
    }

    /** Whoever has made the player twice as large does not get tiny letters if there is enough space for large ones. */
    @Test
    void aLargePlayerIsReplacedByALargeOne() {
        Area wanted = Area.of(36, 200, 440, 52);
        assertEquals(new Found(PlayerShape.SMALL, Area.of(316, 168, 160, 84)), find(wanted, new Area(100, 100, 110, 270)));
        assertEquals(new Found(PlayerShape.MINI, Area.of(412, 162, 64, 90)), find(wanted, new Area(0, 100, 400, 270)));
        assertEquals(new Found(PlayerShape.SMALL, Area.of(396, 210, 80, 42)), find(wanted, new Area(0, 0, 390, 270),
                new Area(390, 0, 480, 190)));
    }

    /** A card is only a little wider than the small player, so both have their place at the same edge. */
    @Test
    void aCardIsReplacedToo() {
        PlayerForm card = PlayerForm.of(PlayerShape.CARD, CoverSide.TOP, ALL, true, 1);
        Area wanted = Area.of(376, 95, 96, 106);
        assertEquals(Optional.of(new Found(PlayerShape.CARD, wanted)), search(card, wanted, List.of()));
        assertEquals(Optional.of(new Found(PlayerShape.CARD, wanted.moved(0, 15))),
                search(card, wanted, List.of(new Area(340, 0, 480, 110))));
        assertEquals(Optional.of(new Found(PlayerShape.SMALL, Area.of(392, 159, 80, 42))),
                search(card, wanted, List.of(new Area(340, 0, 390, 270))));
        assertEquals(Optional.of(new Found(PlayerShape.MINI, Area.of(440, 156, 32, 45))),
                search(card, wanted, List.of(new Area(340, 0, 420, 270))));
    }

    @Test
    void thePlayerNeverLeavesTheScreenAndNeverHidesAnything() {
        Random random = new Random(1);
        int found = 0;
        for (int round = 0; round < 20_000; round++) {
            List<Area> taken = new ArrayList<>();
            for (int i = random.nextInt(8); i > 0; i--) {
                taken.add(Area.of(random.nextInt(480), random.nextInt(270), 10 + random.nextInt(150), 5 + random.nextInt(30)));
            }
            Area wanted = Area.of(random.nextInt(500) - 10, random.nextInt(290) - 10, 100 + random.nextInt(200),
                    20 + random.nextInt(40));
            Optional<Found> place = search(BAR, wanted, taken);
            place.map(Found::area).ifPresent(area -> assertTrue(SCREEN.contains(area)
                    && taken.stream().noneMatch(area::overlaps), wanted + " " + area + " " + taken));
            found += place.isPresent() ? 1 : 0;
        }
        assertTrue(found > 10_000, "" + found);
    }
}
