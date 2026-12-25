package dev.musicbridge.fancymenu.integration;

import de.keksuccino.fancymenu.customization.element.AbstractElement;
import de.keksuccino.fancymenu.customization.element.ElementRegistry;
import de.keksuccino.fancymenu.customization.element.SerializedElement;
import de.keksuccino.fancymenu.customization.element.anchor.ElementAnchorPoints;
import de.keksuccino.fancymenu.customization.layout.Layout;
import de.keksuccino.fancymenu.customization.layout.LayoutHandler;
import de.keksuccino.fancymenu.util.rendering.ui.widget.CustomizableWidget;
import dev.musicbridge.fancymenu.config.BridgeConfig;
import dev.musicbridge.fancymenu.cover.MemoryCovers;
import dev.musicbridge.fancymenu.integration.MusicPlayerLayouts.Menu;
import dev.musicbridge.fancymenu.integration.MusicPlayerLayouts.Place;
import dev.musicbridge.fancymenu.integration.RealMenu.Size;
import dev.musicbridge.fancymenu.integration.RecordedGraphics.Drawing;
import dev.musicbridge.fancymenu.player.Area;
import dev.musicbridge.fancymenu.player.PlayerShape;
import dev.musicbridge.fancymenu.service.MusicService;
import dev.musicbridge.fancymenu.smtc.FakePlayers;
import dev.musicbridge.fancymenu.smtc.TestSession;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The player in the menus of the game, in every size a window can have. */
class PlayerInMenusTest {

    private static final int[][] WINDOWS = {{854, 480}, {960, 540}, {1024, 768}, {1280, 720}, {1280, 1024}, {1366, 768},
            {1600, 900}, {1600, 1200}, {1920, 1010}, {1920, 1080}, {1920, 1200}, {2560, 1080}, {2560, 1440},
            {3440, 1440}, {3840, 2160}};
    private static final List<Place> CORNERS =
            List.of(Place.TOP_RIGHT, Place.TOP_LEFT, Place.BOTTOM_RIGHT, Place.BOTTOM_LEFT);
    private static final List<Place> PLACES =
            Stream.concat(CORNERS.stream(), Stream.of(Place.BESIDE_MENU)).toList();
    /** The usual sizes of the player on the screen. */
    private static final Map<List<Integer>, PlayerShape> SHAPES = Map.of(List.of(220, 26), PlayerShape.BAR,
            List.of(96, 106), PlayerShape.CARD, List.of(80, 42), PlayerShape.SMALL, List.of(32, 45), PlayerShape.MINI);

    private final FakePlayers players = new FakePlayers();
    private final MusicService music = new MusicService(() -> BridgeConfig.DEFAULTS, () -> this.players,
            settings -> new MemoryCovers("test", settings));
    private final MusicPlayerLayouts layouts = new MusicPlayerLayouts() {
        @Override
        Screen example(Menu menu) {
            return RealMenu.screen(menu);
        }
    };
    private TestLanguage language;
    private TestGame game;

    @BeforeEach
    void playMusic() throws Exception {
        this.language = new TestLanguage("en_us");
        this.game = new TestGame(new TitleScreen(), 960, 505, 2);
        // FancyMenu keeps the builder of the first test, which needs no music of its own.
        if (!ElementRegistry.hasBuilder(MusicPlayerElementBuilder.ID)) {
            ElementRegistry.register(ShownPlayer.builder(this.music, () -> BridgeConfig.DEFAULTS));
        }
        clean();
        this.players.answer(TestSession.session().track("a long title that does not fit", "artist", "album")
                .thumbnail(false).positionWithoutTime(50_000).build());
        this.music.start();
        while (this.music.state().title().isEmpty()) {
            Thread.sleep(5);
        }
    }

    @AfterEach
    void close() throws IOException {
        clean();
        this.game.close();
        this.language.close();
        this.music.closeAndWait(Duration.ofSeconds(5));
    }

    private static void clean() {
        for (File file : Objects.requireNonNull(LayoutHandler.LAYOUT_DIR.listFiles())) {
            assertTrue(file.delete(), file.getName());
        }
        LayoutHandler.reloadLayouts();
    }

    /** The different sizes of the interface that are possible in the windows, with every scale that can be chosen. */
    private static Set<Size> sizes() {
        Set<Size> sizes = new LinkedHashSet<>();
        for (int[] window : WINDOWS) {
            for (int option = 0; option <= 4; option++) {
                sizes.add(Size.of(window[0], window[1], option, false));
                sizes.add(Size.of(window[0], window[1], option, true));
            }
        }
        return sizes;
    }

    /** The player of a layout, but with the music of this test. */
    private ShownPlayer player(Layout layout) {
        SerializedElement saved = layout.serializedElements.stream()
                .filter(element -> MusicPlayerElementBuilder.ID.equals(element.getValue("element_type"))).findFirst()
                .orElseThrow();
        AbstractElement element = Objects.requireNonNull(
                ShownPlayer.builder(this.music, () -> BridgeConfig.DEFAULTS).deserializeElementInternal(saved));
        element.setParentLayout(layout);
        return new ShownPlayer(element);
    }

    private ShownPlayer player(Menu menu, Place place, int width) {
        // FancyMenu only expects menus of a real game here.
        Minecraft.getInstance().screen = new TitleScreen();
        this.layouts.show(menu, place, width);
        return player(Objects.requireNonNull(LayoutHandler.getLayout(
                menu == Menu.MAIN ? "music_player_main_menu" : "music_player_pause_menu")));
    }

    /** Everything that is visible, together with the snow. Empty if there is no player at all. */
    private static Optional<Area> area(List<Drawing> drawings) {
        return drawings.stream().filter(drawing -> drawing.clip() == null).map(drawing -> new Area(
                (int) Math.floor(drawing.area().left() + 0.01), (int) Math.floor(drawing.area().top() + 0.01),
                (int) Math.ceil(drawing.area().right() - 0.01), (int) Math.ceil(drawing.area().bottom() - 0.01)))
                .reduce((first, second) -> new Area(Math.min(first.left(), second.left()),
                        Math.min(first.top(), second.top()), Math.max(first.right(), second.right()),
                        Math.max(first.bottom(), second.bottom())));
    }

    private static PlayerShape shape(Area area) {
        return Objects.requireNonNull(SHAPES.get(List.of(area.width(), area.height())), "unknown size " + area);
    }

    // --- every size ---

    /** Only the Unicode font makes the interface so large that even Minecraft's own buttons do not fit any more. */
    private static boolean isTooSmallForTheGame(Size size) {
        return size.width() < 320 || size.height() < 240;
    }

    @ParameterizedTest
    @EnumSource(Menu.class)
    void thePlayerIsInEveryCornerWithoutHidingAnything(Menu menu) {
        assertTrue(sizes().size() > 35, "" + sizes());
        assertTrue(sizes().contains(new Size(427, 240, 2)) && sizes().contains(new Size(3840, 2160, 1)));
        Set<Size> withoutPlayer = new HashSet<>();
        for (Size size : sizes()) {
            for (Place corner : CORNERS) {
                ShownPlayer player = player(menu, corner, size.width());
                for (int versions = 4; versions <= 5; versions++) {
                    Screen screen = RealMenu.open(menu, this.game, size, versions);
                    List<Drawing> drawings = player.draw();
                    String where = menu + " " + corner + " " + size + " " + versions;
                    if (drawings.isEmpty() && isTooSmallForTheGame(size)) {
                        withoutPlayer.add(size);
                        continue;
                    }
                    Area area = area(drawings).orElseThrow(() -> new AssertionError("no player: " + where));
                    assertTrue(Area.of(0, 0, size.width(), size.height()).contains(area), where + ": " + area);
                    RealMenu.widgets(screen).forEach(widget -> assertTrue(!area.overlaps(widget),
                            where + ": " + area + " hides " + widget));
                    boolean isRight = corner == Place.TOP_RIGHT || corner == Place.BOTTOM_RIGHT;
                    boolean isTop = corner == Place.TOP_RIGHT || corner == Place.TOP_LEFT;
                    assertEquals(isRight, area.left() + area.right() > size.width(), where + ": " + area);
                    assertEquals(isTop, area.top() + area.bottom() < size.height(), where + ": " + area);
                    assertNotEquals(PlayerShape.CARD, shape(area), where);
                }
            }
        }
        assertEquals(Set.of(new Size(256, 192, 4), new Size(267, 200, 6)), withoutPlayer);
    }

    /** The card is always to the right of the buttons. Only where a menu fills almost everything, it is smaller. */
    @ParameterizedTest
    @EnumSource(Menu.class)
    void theCardIsBesideTheButtons(Menu menu) {
        Set<Size> withoutPlayer = new HashSet<>();
        Set<Size> small = new HashSet<>();
        for (Size size : sizes()) {
            ShownPlayer player = player(menu, Place.BESIDE_MENU, size.width());
            Screen screen = RealMenu.open(menu, this.game, size, 5);
            Optional<Area> found = area(player.draw());
            if (found.isEmpty()) {
                withoutPlayer.add(size);
                continue;
            }
            Area area = found.get();
            assertTrue(Area.of(0, 0, size.width(), size.height()).contains(area), size + ": " + area);
            RealMenu.widgets(screen).forEach(widget -> assertTrue(!area.overlaps(widget),
                    size + ": " + area + " hides " + widget));
            assertTrue(area.left() >= size.width() / 2 + 100, size + ": " + area);
            if (shape(area) != PlayerShape.CARD) {
                small.add(size);
            } else if (size.width() >= 2 * (146 + 96 + 2)) {
                // The title of the pause menu ends at 49.
                int top = menu == Menu.MAIN ? size.height() / 2 - 40 : Math.max(49, size.height() / 2 - 80);
                assertEquals(Area.of(size.width() / 2 + 146, top, 96, 106), area, "" + size);
            }
        }
        assertTrue(small.stream().allMatch(size -> size.width() < 420), menu + " " + small);
        assertTrue(withoutPlayer.stream().allMatch(PlayerInMenusTest::isTooSmallForTheGame), menu + " " + withoutPlayer);
    }

    /** Whoever changes the size of the window does not choose the place again. */
    @Test
    void theWindowCanChangeAfterwards() {
        for (Place corner : PLACES) {
            ShownPlayer player = player(Menu.MAIN, corner, 1920);
            for (Size size : sizes()) {
                Screen screen = RealMenu.open(Menu.MAIN, this.game, size, 4);
                Optional<Area> area = area(player.draw());
                assertTrue(area.isPresent() || isTooSmallForTheGame(size), "no player: " + corner + size);
                assertTrue(RealMenu.widgets(screen).stream().noneMatch(widget -> area.filter(widget::overlaps).isPresent()),
                        corner + " " + size + " " + area);
            }
        }
    }

    // --- which player ---

    @ParameterizedTest
    @CsvSource({
            // As much as possible: 854x480, 1280x720, 1920x1080 and 3840x2160 with "auto".
            "854, 480, 0, TOP_RIGHT, BAR", "854, 480, 0, BOTTOM_RIGHT, SMALL", "854, 480, 0, BOTTOM_LEFT, SMALL",
            "1280, 720, 0, BOTTOM_RIGHT, SMALL", "3840, 2160, 0, BOTTOM_LEFT, SMALL",
            "1920, 1080, 0, BOTTOM_RIGHT, BAR", "1920, 1080, 0, BOTTOM_LEFT, SMALL", "1920, 1080, 2, BOTTOM_LEFT, BAR",
            "854, 480, 1, BOTTOM_RIGHT, BAR", "1920, 1080, 0, TOP_LEFT, BAR",
            // Almost square windows leave the least space beside the buttons.
            "1280, 1024, 0, BOTTOM_LEFT, MINI", "1280, 960, 0, BOTTOM_RIGHT, MINI",
            "854, 480, 0, BESIDE_MENU, CARD", "1280, 720, 0, BESIDE_MENU, CARD", "1920, 1080, 4, BESIDE_MENU, CARD",
            "1920, 1010, 2, BESIDE_MENU, CARD", "3840, 2160, 4, BESIDE_MENU, CARD", "1024, 768, 0, BESIDE_MENU, MINI",
            "1280, 1024, 0, BESIDE_MENU, MINI", "1600, 1200, 0, BESIDE_MENU, MINI"})
    void thePlayerIsAsLargeAsPossible(int width, int height, int option, Place corner, PlayerShape expected) {
        Size size = Size.of(width, height, option, false);
        ShownPlayer player = player(Menu.MAIN, corner, size.width());
        RealMenu.open(Menu.MAIN, this.game, size, 4);
        assertEquals(expected, shape(area(player.draw()).orElseThrow()));
    }

    /** Whoever moves the player in the layout editor gets exactly what the editor shows. */
    @Test
    void onlyThePlayersOfThisModMoveByThemselves() {
        Size size = Size.of(854, 480, 0, false);
        ShownPlayer player = player(Menu.MAIN, Place.BOTTOM_RIGHT, size.width());
        RealMenu.open(Menu.MAIN, this.game, size, 4);
        assertEquals(new Area(343, 184, 423, 226), area(player.draw()).orElseThrow());

        player.element.options.avoidButtons.set(false);
        assertEquals(new Area(203, 200, 423, 226), area(player.draw()).orElseThrow());
        player.element.options.avoidButtons.set(true);
        this.game.openEditor();
        assertEquals(new Area(203, 200, 423, 226), area(player.draw()).orElseThrow());
    }

    /** Other mods and the user can add buttons, move them or hide them. */
    @Test
    void theButtonsOfOthersCountAsWell() {
        Size size = new Size(960, 505, 2);
        ShownPlayer player = player(Menu.MAIN, Place.BOTTOM_RIGHT, size.width());
        Screen screen = RealMenu.open(Menu.MAIN, this.game, size, 4);
        assertEquals(new Area(736, 465, 956, 491), area(player.draw()).orElseThrow());

        Button other = Button.builder(Component.empty(), pressed -> { }).bounds(700, 480, 60, 20).build();
        RealMenu.add(screen, other);
        assertEquals(new Area(736, 454, 956, 480), area(player.draw()).orElseThrow(), "above it");
        other.setY(470);
        assertEquals(new Area(736, 444, 956, 470), area(player.draw()).orElseThrow());
        other.setY(460);
        assertEquals(new Area(876, 449, 956, 491), area(player.draw()).orElseThrow(), "beside it, but smaller");
        other.visible = false;
        assertEquals(new Area(736, 465, 956, 491), area(player.draw()).orElseThrow());

        // Something that fills the whole screen is no button, but a long list at the side is in the way.
        other.visible = true;
        other.setPosition(0, 0);
        other.setWidth(960);
        other.setHeight(505);
        assertEquals(new Area(736, 465, 956, 491), area(player.draw()).orElseThrow());
        other.setX(800);
        other.setWidth(60);
        assertEquals(new Area(876, 449, 956, 491), area(player.draw()).orElseThrow());
    }

    /** It has a large area, but it is only a line that goes up. */
    @Test
    void theYellowTextIsNoObstacle() {
        Size size = new Size(960, 505, 2);
        ShownPlayer player = player(Menu.MAIN, Place.TOP_RIGHT, size.width())
                .at(ElementAnchorPoints.TOP_LEFT, 610, 60, 220, 26);
        RealMenu.open(Menu.MAIN, this.game, size, 4);
        assertEquals(new Area(610, 60, 830, 86), area(player.draw()).orElseThrow());
        player.at(ElementAnchorPoints.TOP_LEFT, 600, 60, 220, 26);
        assertEquals(new Area(600, 81, 820, 107), area(player.draw()).orElseThrow(), "the logo is one");
    }

    /** FancyMenu leaves them where they were, and they still say that they are visible. */
    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void buttonsThatALayoutHidesDoNotCount(boolean hidden) {
        GuiEventListener widget = (GuiEventListener) Proxy.newProxyInstance(PlayerInMenusTest.class.getClassLoader(),
                new Class<?>[]{GuiEventListener.class, CustomizableWidget.class}, (proxy, method, arguments) -> {
                    assertEquals("isHiddenFancyMenu", method.getName());
                    return hidden;
                });
        assertEquals(hidden, MenuWidgets.isHidden(widget));
    }

    /** The controls are where the player is, and they are gone together with it. */
    @Test
    void theControlsMoveTogetherWithThePlayer() {
        Size size = Size.of(854, 480, 0, false);
        ShownPlayer player = player(Menu.MAIN, Place.BOTTOM_RIGHT, size.width());
        Screen screen = RealMenu.open(Menu.MAIN, this.game, size, 4);
        player.element.getWidgetsToRegister().forEach(control ->
                RealMenu.add(screen, (AbstractWidget) control));
        for (int frame = 0; frame < 3; frame++) {
            Area area = area(player.draw()).orElseThrow();
            assertEquals(new Area(343, 184, 423, 226), area, "its own controls are not in the way");
            for (Area control : controls(player)) {
                assertTrue(area.contains(control), "" + control);
            }
            assertEquals(4, controls(player).size());
        }

        for (int y = 0; y < size.height(); y += 20) {
            for (int x = 0; x < size.width(); x += 40) {
                RealMenu.add(screen, Button.builder(Component.empty(), pressed -> { }).bounds(x, y, 40, 20).build());
            }
        }
        assertEquals(List.of(), player.draw(), "no space at all");
        assertEquals(List.of(), controls(player));
    }

    private static List<Area> controls(ShownPlayer player) {
        List<Area> controls = new ArrayList<>();
        player.element.getWidgetsToRegister().forEach(listener -> {
            var control = (AbstractWidget) listener;
            if (control.visible) {
                controls.add(Area.of(control.getX(), control.getY(), control.getWidth(), control.getHeight()));
            }
        });
        return controls;
    }
}
