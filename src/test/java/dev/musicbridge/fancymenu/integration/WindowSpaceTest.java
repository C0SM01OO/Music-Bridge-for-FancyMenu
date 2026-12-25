package dev.musicbridge.fancymenu.integration;

import dev.musicbridge.fancymenu.config.WindowPlace;
import dev.musicbridge.fancymenu.integration.RealMenu.Size;
import dev.musicbridge.fancymenu.integration.RealWindow.Kind;
import dev.musicbridge.fancymenu.player.Area;
import dev.musicbridge.fancymenu.player.FreeSpace.Place;
import dev.musicbridge.fancymenu.player.PlayerShape;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** With the windows of the game in all usual sizes of the screen. */
class WindowSpaceTest {

    private static final List<WindowPlace> EDGES =
            List.of(WindowPlace.ABOVE, WindowPlace.BELOW, WindowPlace.LEFT, WindowPlace.RIGHT);
    /** The interface of a window with 1920 x 1080 pixels. */
    private static final Size FULL_HD = new Size(480, 270, 4);

    private TestGame game;

    @BeforeEach
    void open() {
        this.game = new TestGame(new TitleScreen(), 480, 270, 4);
        RealWindow.drink(0);
    }

    @AfterEach
    void close() {
        this.game.close();
    }

    private static List<Size> sizes() {
        return Stream.of(new int[] {854, 480}, new int[] {960, 505}, new int[] {1024, 768}, new int[] {1280, 720},
                        new int[] {1280, 1024}, new int[] {1366, 768}, new int[] {1600, 1200}, new int[] {1920, 1080},
                        new int[] {2560, 1080}, new int[] {2560, 1440}, new int[] {3840, 2160})
                .flatMap(window -> Stream.of(0, 1, 2, 3, 4).map(option -> Size.of(window[0], window[1], option, false)))
                .distinct().toList();
    }

    private static Optional<Place> find(WindowPlace wanted, double unit, AbstractContainerScreen<?> screen) {
        Area window = RealWindow.area(screen);
        return WindowSpace.find(wanted, unit, window, Area.of(0, 0, screen.width, screen.height),
                WindowSurroundings.of(screen, window));
    }

    /** At which edge it is. */
    private static WindowPlace edge(Area card, Area window) {
        return card.bottom() <= window.top() + 2 ? WindowPlace.ABOVE : card.top() >= window.bottom() - 2 ? WindowPlace.BELOW
                : card.right() <= window.left() ? WindowPlace.LEFT : WindowPlace.RIGHT;
    }

    /** What the user sees in a usual window. */
    @Test
    void inFullHdItIsAboveTheWindow() {
        AbstractContainerScreen<?> inventory = RealWindow.open(Kind.INVENTORY, this.game, FULL_HD);
        assertEquals(new Area(156, 26, 324, 52), find(WindowPlace.ABOVE, 1, inventory).orElseThrow().area());
        assertEquals(new Area(156, 218, 324, 244), find(WindowPlace.BELOW, 1, inventory).orElseThrow().area());
        assertEquals(new Area(56, 52, 152, 151), find(WindowPlace.LEFT, 1, inventory).orElseThrow().area());
        assertEquals(new Area(328, 52, 424, 151), find(WindowPlace.RIGHT, 1, inventory).orElseThrow().area());
    }

    /** There are only 24 units, but the two lower ones of the player are empty anyway. */
    @Test
    void aLargeChestLeavesJustEnoughSpace() {
        AbstractContainerScreen<?> chest = RealWindow.open(Kind.LARGE_CHEST, this.game, FULL_HD);
        assertEquals(new Area(156, 0, 324, 26), find(WindowPlace.ABOVE, 1, chest).orElseThrow().area());
        assertEquals(new Area(156, 0, 324, 26), find(WindowPlace.BELOW, 1, chest).orElseThrow().area(),
                "below, the window would hide the upper end of the letters");
        // One unit less is not enough any more.
        RealWindow.resize(Kind.LARGE_CHEST, chest, this.game, new Size(480, 268, 4), false);
        assertEquals(WindowPlace.LEFT, edge(find(WindowPlace.ABOVE, 1, chest).orElseThrow().area(),
                RealWindow.area(chest)));
    }

    @Test
    void theRecipeBookMovesItTogetherWithTheWindow() {
        for (Kind kind : List.of(Kind.INVENTORY, Kind.CRAFTING)) {
            AbstractContainerScreen<?> screen = RealWindow.open(kind, this.game, FULL_HD);
            Area before = find(WindowPlace.ABOVE, 1, screen).orElseThrow().area();
            RealWindow.resize(kind, screen, this.game, FULL_HD, true);
            assertEquals(before.moved(77, 0), find(WindowPlace.ABOVE, 1, screen).orElseThrow().area());
            assertEquals(WindowPlace.RIGHT, edge(find(WindowPlace.LEFT, 1, screen).orElseThrow().area(),
                    RealWindow.area(screen)), "the book is on the left");
        }
    }

    /** They are above and below the window. */
    @Test
    void theTabsOfTheCreativeModeStayFree() {
        AbstractContainerScreen<?> creative = RealWindow.open(Kind.CREATIVE, this.game, FULL_HD);
        Area window = RealWindow.area(creative);
        assertEquals(WindowPlace.LEFT, edge(find(WindowPlace.ABOVE, 1, creative).orElseThrow().area(), window));
        assertEquals(WindowPlace.LEFT, edge(find(WindowPlace.BELOW, 1, creative).orElseThrow().area(), window));
        assertEquals(WindowPlace.RIGHT, edge(find(WindowPlace.RIGHT, 1, creative).orElseThrow().area(), window));
        RealWindow.drink(1);
        assertEquals(WindowPlace.LEFT, edge(find(WindowPlace.RIGHT, 1, creative).orElseThrow().area(), window));
    }

    @Test
    void potionsStayVisible() {
        AbstractContainerScreen<?> inventory = RealWindow.open(Kind.INVENTORY, this.game, FULL_HD);
        RealWindow.drink(1);
        assertEquals(WindowPlace.LEFT, edge(find(WindowPlace.RIGHT, 1, inventory).orElseThrow().area(),
                RealWindow.area(inventory)));
        assertEquals(WindowPlace.ABOVE, edge(find(WindowPlace.ABOVE, 1, inventory).orElseThrow().area(),
                RealWindow.area(inventory)));
    }

    /** On the sides, a smaller player is better than another side. */
    @ParameterizedTest
    @CsvSource({"480, CARD", "366, SMALL", "320, MINI", "240, MINI"})
    void onTheSidesItGetsSmaller(int width, PlayerShape expected) {
        Size size = new Size(width, 300, 2);
        Place place = find(WindowPlace.LEFT, 1, RealWindow.open(Kind.CHEST, this.game, size)).orElseThrow();
        assertEquals(expected, place.form().shape());
        assertEquals((width - 176) / 2, place.area().right());
    }

    /** Whoever wants it larger still wants it at that edge. */
    @Test
    void theUsualSizeIsBetterThanAnotherEdge() {
        AbstractContainerScreen<?> screen = RealWindow.open(Kind.INVENTORY, this.game, FULL_HD);
        assertEquals(new Area(72, 0, 408, 52), find(WindowPlace.ABOVE, 2, screen).orElseThrow().area());
        assertEquals(new Area(114, 13, 366, 52), find(WindowPlace.ABOVE, 1.5, screen).orElseThrow().area());
        // Above this one there are only 51 units.
        screen = RealWindow.open(Kind.CHEST, this.game, FULL_HD);
        assertEquals(new Area(72, 0, 408, 52), find(WindowPlace.ABOVE, 2, screen).orElseThrow().area());
        screen = RealWindow.open(Kind.LARGE_CHEST, this.game, FULL_HD);
        assertEquals(new Area(156, 0, 324, 26), find(WindowPlace.ABOVE, 2, screen).orElseThrow().area());
    }

    /** Whatever happens: it hides nothing, stays on the screen and touches its window. */
    @ParameterizedTest
    @EnumSource(Kind.class)
    void nothingIsHiddenInAnySize(Kind kind) {
        int[] found = new int[2];
        for (Size size : sizes()) {
            for (boolean book : kind.hasBook() ? new boolean[] {false, true} : new boolean[] {false}) {
                for (int potions = 0; potions <= 1; potions++) {
                    RealWindow.drink(potions);
                    AbstractContainerScreen<?> screen = RealWindow.open(kind, this.game, size, book);
                    Area window = RealWindow.area(screen);
                    List<Area> around = WindowSurroundings.of(screen, window);
                    for (WindowPlace wanted : EDGES) {
                        for (double pixels = Math.ceil(size.guiScale() / 2); pixels <= 2 * size.guiScale(); pixels++) {
                            Optional<Place> place = find(wanted, pixels / size.guiScale(), screen);
                            String name = size + ", book " + book + ", potions " + potions + ", " + wanted + ", " + pixels
                                    + " pixels: " + place;
                            found[place.isPresent() ? 1 : 0]++;
                            place.map(Place::area).ifPresent(card -> {
                                assertTrue(new Area(0, 0, size.width(), size.height()).contains(card), name);
                                assertTrue(around.stream().noneMatch(card::overlaps), name);
                                Area visible = new Area(window.left(), window.top() + 2, window.right(), window.bottom() - 2);
                                assertFalse(card.overlaps(visible), name);
                                assertTrue(new Area(window.left() - 1, window.top() - 1, window.right() + 1,
                                        window.bottom() + 1).overlaps(card), name);
                            });
                        }
                    }
                }
            }
        }
        assertTrue(found[1] > 0 && found[0] <= found[1] / 20, found[0] + " times without a place, " + found[1] + " with");
    }

    /** Beside the recipe book, there is not enough space for a large player with a long title. */
    @Test
    void aLargePlayerCanHaveAShorterTitle() {
        AbstractContainerScreen<?> screen = RealWindow.open(Kind.INVENTORY, this.game, FULL_HD, true);
        assertEquals(new Area(203, 0, 431, 52), find(WindowPlace.ABOVE, 2, screen).orElseThrow().area());
    }

    /** Windows of other mods can be anywhere. */
    @Test
    void aWindowAtTheEdgeOfTheScreenHasItOnTheOppositeSide() {
        Area screen = new Area(0, 0, 480, 270);
        Area top = Area.of(150, 5, 176, 100);
        assertEquals(WindowPlace.BELOW, edge(WindowSpace.find(WindowPlace.ABOVE, 1, top, screen, List.of()).orElseThrow()
                .area(), top));
        Area bottom = Area.of(150, 165, 176, 100);
        assertEquals(WindowPlace.ABOVE, edge(WindowSpace.find(WindowPlace.BELOW, 1, bottom, screen, List.of())
                .orElseThrow().area(), bottom));
        Area left = Area.of(5, 50, 176, 100);
        assertEquals(WindowPlace.RIGHT, edge(WindowSpace.find(WindowPlace.LEFT, 1, left, screen, List.of()).orElseThrow()
                .area(), left));
    }

    /** The player beside it can be higher than the window. */
    @Test
    void aLowWindowAtTheBottomPushesItUp() {
        Area window = Area.of(150, 230, 176, 40);
        Area card = WindowSpace.find(WindowPlace.LEFT, 1, window, new Area(0, 0, 480, 270), List.of()).orElseThrow()
                .area();
        assertEquals(new Area(54, 171, 150, 270), card);
    }

    /** Then there is no player, because it would hide a part of the window. */
    @Test
    void aWindowThatFillsTheScreenHasNoPlayer() {
        AbstractContainerScreen<?> chest = RealWindow.open(Kind.LARGE_CHEST, this.game, new Size(200, 230, 1));
        for (WindowPlace wanted : EDGES) {
            assertEquals(Optional.empty(), find(wanted, 1, chest));
        }
    }

    /** The windows of some mods are very wide. */
    @Test
    void aWideWindowDoesNotStretchThePlayer() {
        assertEquals(new Area(130, 54, 350, 80), WindowSpace.find(WindowPlace.ABOVE, 1, Area.of(40, 80, 400, 100),
                new Area(0, 0, 480, 270), List.of()).orElseThrow().area());
    }

    /** Windows of other mods can be very narrow. The player needs some space for the title. */
    @Test
    void aNarrowWindowHasAWiderPlayer() {
        assertEquals(new Area(183, 54, 297, 80), WindowSpace.find(WindowPlace.ABOVE, 1, Area.of(200, 80, 80, 100),
                new Area(0, 0, 480, 270), List.of()).orElseThrow().area());
        // Close to the edge of the screen, there is only space beside it.
        assertEquals(WindowPlace.RIGHT, edge(WindowSpace.find(WindowPlace.ABOVE, 1, Area.of(2, 80, 80, 100),
                new Area(0, 0, 480, 270), List.of()).orElseThrow().area(), Area.of(2, 80, 80, 100)));
    }
}
