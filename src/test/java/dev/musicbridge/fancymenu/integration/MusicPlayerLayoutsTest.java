package dev.musicbridge.fancymenu.integration;

import de.keksuccino.fancymenu.customization.ScreenCustomization;
import de.keksuccino.fancymenu.customization.element.AbstractElement;
import de.keksuccino.fancymenu.customization.element.ElementRegistry;
import de.keksuccino.fancymenu.customization.element.SerializedElement;
import de.keksuccino.fancymenu.customization.layout.Layout;
import de.keksuccino.fancymenu.customization.layout.LayoutHandler;
import de.keksuccino.fancymenu.customization.screen.identifier.ScreenIdentifierHandler;
import dev.musicbridge.fancymenu.config.BridgeConfig;
import dev.musicbridge.fancymenu.cover.MemoryCovers;
import dev.musicbridge.fancymenu.integration.MusicPlayerLayouts.Choice;
import dev.musicbridge.fancymenu.integration.MusicPlayerLayouts.Menu;
import dev.musicbridge.fancymenu.integration.MusicPlayerLayouts.Place;
import dev.musicbridge.fancymenu.service.MusicService;
import dev.musicbridge.fancymenu.smtc.FakePlayers;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** With the real layouts of FancyMenu, which are files in the working directory of the tests. */
class MusicPlayerLayoutsTest {

    private static final List<Place> CORNERS =
            List.of(Place.TOP_RIGHT, Place.TOP_LEFT, Place.BOTTOM_RIGHT, Place.BOTTOM_LEFT);
    private static final Choice NOTHING = new Choice(Place.OFF,
            List.of(Place.OFF, Place.BESIDE_MENU, Place.TOP_RIGHT, Place.TOP_LEFT, Place.BOTTOM_RIGHT,
                    Place.BOTTOM_LEFT));
    private static final Map<Menu, String> SCREENS = Map.of(Menu.MAIN, "title_screen", Menu.PAUSE, "pause_screen");
    private static final int WIDTH = 960;

    private final MusicPlayerLayouts layouts = new MusicPlayerLayouts() {
        @Override
        Screen example(Menu menu) {
            assertEquals(SCREENS.get(menu), ScreenIdentifierHandler.getIdentifierOfScreen(super.example(menu)));
            return RealMenu.screen(menu);
        }
    };
    private TestGame game;

    @BeforeEach
    void newGame() {
        this.game = new TestGame(new TitleScreen(), WIDTH, 505, 2);
        if (!ElementRegistry.hasBuilder(MusicPlayerElementBuilder.ID)) {
            ElementRegistry.register(ShownPlayer.builder(new MusicService(() -> BridgeConfig.DEFAULTS,
                    FakePlayers::new, settings -> new MemoryCovers("test", settings)), () -> BridgeConfig.DEFAULTS));
        }
        clean();
    }

    /** Other tests in the same process also use FancyMenu. */
    private static void clean() {
        for (File file : Objects.requireNonNull(LayoutHandler.LAYOUT_DIR.listFiles())) {
            assertTrue(file.delete(), file.getName());
        }
        ScreenCustomization.CUSTOMIZABLE_MENUS_FILE.delete();
        restart();
    }

    @AfterEach
    void closeGame() {
        clean();
        this.game.close();
    }

    /** FancyMenu forgets everything that is not in its files. */
    private static void restart() {
        LayoutHandler.reloadLayouts();
    }

    /** What FancyMenu shows when the menu opens. */
    private static List<Layout> shown(Menu menu) {
        return ScreenCustomization.isCustomizationEnabledForScreen(RealMenu.screen(menu), true)
                ? LayoutHandler.getEnabledLayoutsForScreenIdentifier(SCREENS.get(menu), true) : List.of();
    }

    private static AbstractElement player(Layout layout) {
        List<AbstractElement> players = layout.serializedElements.stream()
                .filter(element -> element.getValue("element_type").equals(MusicPlayerElementBuilder.ID))
                .<AbstractElement>map(element -> Objects.requireNonNull(ElementRegistry.getBuilder(
                        MusicPlayerElementBuilder.ID)).deserializeElementInternal(element)).toList();
        assertEquals(1, players.size());
        return players.get(0);
    }

    /** A layout somebody has made in the editor. */
    private static Path userLayout(Menu menu, String... elements) throws IOException {
        return userLayout(SCREENS.get(menu), menu, elements);
    }

    private static Path userLayout(String identifier, Menu menu, String... elements) throws IOException {
        Path file = Files.writeString(LayoutHandler.LAYOUT_DIR.toPath().resolve("mine.txt"), """
                type = fancymenu_layout

                layout-meta {
                  identifier = %s
                  render_custom_elements_behind_vanilla = true
                  last_edited_time = 1797927583005
                  is_enabled = true
                  layout_index = 0
                }

                customization {
                  action = setscale
                  scale = 2.0
                }
                """.formatted(identifier) + String.join("", elements));
        ScreenCustomization.setCustomizationForScreenEnabled(RealMenu.screen(menu), true);
        restart();
        return file;
    }

    private static String element(String type, String more) {
        return """

                element {
                  element_type = %s
                  instance_identifier = %s-1
                  anchor_point = mid-centered
                  x = -50
                  y = 20
                  width = 180
                  height = 40
                  %s
                }
                """.formatted(type, type, more);
    }

    // --- on and off ---

    @ParameterizedTest
    @EnumSource(Menu.class)
    void nothingAppearsByItself(Menu menu) {
        assertEquals(NOTHING, this.layouts.choice(menu));
        assertEquals(List.of(), shown(menu));
        assertEquals(List.of(), List.of(Objects.requireNonNull(LayoutHandler.LAYOUT_DIR.list())));
    }

    @ParameterizedTest
    @EnumSource(Menu.class)
    void everyChoiceSurvivesARestart(Menu menu) {
        Menu other = menu == Menu.MAIN ? Menu.PAUSE : Menu.MAIN;
        for (Place place : List.of(Place.TOP_RIGHT, Place.TOP_LEFT, Place.OFF, Place.BOTTOM_RIGHT, Place.BOTTOM_LEFT,
                Place.OFF, Place.BOTTOM_LEFT)) {
            this.layouts.show(menu, place, WIDTH);
            for (int i = 0; i < 2; i++) {
                assertEquals(new Choice(place, NOTHING.choices()), this.layouts.choice(menu));
                assertEquals(place == Place.OFF ? 0 : 1, shown(menu).size());
                shown(menu).forEach(MusicPlayerLayoutsTest::player);
                restart();
            }
        }
        assertEquals(NOTHING, this.layouts.choice(other));
        assertEquals(List.of(), shown(other));
    }

    @Test
    void bothMenusCanShowThePlayer() {
        this.layouts.show(Menu.MAIN, Place.TOP_LEFT, WIDTH);
        this.layouts.show(Menu.PAUSE, Place.BOTTOM_RIGHT, WIDTH);
        restart();
        assertEquals(Place.TOP_LEFT, this.layouts.choice(Menu.MAIN).current());
        assertEquals(Place.BOTTOM_RIGHT, this.layouts.choice(Menu.PAUSE).current());
    }

    /** FancyMenu shows no layouts at all in this menu then, so the button must say the same. */
    @Test
    void aMenuWithoutLayoutsDoesNotShowThePlayer() {
        this.layouts.show(Menu.MAIN, Place.TOP_LEFT, WIDTH);
        ScreenCustomization.setCustomizationForScreenEnabled(RealMenu.screen(Menu.MAIN), false);
        assertEquals(NOTHING, this.layouts.choice(Menu.MAIN));

        this.layouts.show(Menu.MAIN, Place.OFF, WIDTH);
        assertFalse(ScreenCustomization.isCustomizationEnabledForScreen(RealMenu.screen(Menu.MAIN), true));
        this.layouts.show(Menu.MAIN, Place.TOP_LEFT, WIDTH);
        assertEquals(Place.TOP_LEFT, this.layouts.choice(Menu.MAIN).current());
        assertEquals(1, shown(Menu.MAIN).size());
    }

    @Test
    void aFileThatCannotBeWrittenIsAnError() throws IOException {
        Files.createDirectory(LayoutHandler.LAYOUT_DIR.toPath().resolve("music_player_main_menu.txt"));
        assertThrows(IllegalStateException.class, () -> this.layouts.show(Menu.MAIN, Place.TOP_LEFT, WIDTH));
    }

    // --- where ---

    /** {@link PlayerInMenusTest} checks that it hides nothing there. */
    @Test
    void thePlayerIsInTheCorners() {
        assertEquals(new ScreenRectangle(736, 18, 220, 26), area(Menu.MAIN, Place.TOP_RIGHT, 960, 505));
        assertEquals(new ScreenRectangle(4, 18, 220, 26), area(Menu.MAIN, Place.TOP_LEFT, 960, 505));
        assertEquals(new ScreenRectangle(736, 465, 220, 26), area(Menu.MAIN, Place.BOTTOM_RIGHT, 960, 505));
        assertEquals(new ScreenRectangle(4, 435, 220, 26), area(Menu.MAIN, Place.BOTTOM_LEFT, 960, 505));
        assertEquals(new ScreenRectangle(736, 475, 220, 26), area(Menu.PAUSE, Place.BOTTOM_RIGHT, 960, 505));
        assertEquals(new ScreenRectangle(4, 475, 220, 26), area(Menu.PAUSE, Place.BOTTOM_LEFT, 960, 505));
        // Below the menu bar of FancyMenu only if the logo leaves enough space: (712 - 256) / 2 = 220 + 2 * 4.
        assertEquals(18, area(Menu.MAIN, Place.TOP_RIGHT, 712, 400).top());
        assertEquals(4, area(Menu.MAIN, Place.TOP_RIGHT, 711, 400).top());
    }

    private ScreenRectangle area(Menu menu, Place corner, int width, int height) {
        this.layouts.show(menu, corner, width);
        assertEquals(corner, this.layouts.choice(menu).current());
        this.game.resize(width, height, 2);
        AbstractElement player = player(shown(menu).get(0));
        return new ScreenRectangle(player.getAbsoluteX(), player.getAbsoluteY(), player.getAbsoluteWidth(),
                player.getAbsoluteHeight());
    }

    /** There the player is a card, and in a corner it is a bar again. Everything else stays as the user wants it. */
    @ParameterizedTest
    @EnumSource(Menu.class)
    void besideTheMenuThePlayerIsACard(Menu menu) {
        int top = menu == Menu.MAIN ? 212 : 172;
        assertEquals(new ScreenRectangle(626, top, 96, 106), area(menu, Place.BESIDE_MENU, 960, 505));
        assertEquals(PlayerOptions.Variant.CARD, options(menu).variant.get());
        assertTrue(options(menu).avoidButtons.getBoolean());

        SerializedElement saved = shown(menu).get(0).serializedElements.get(0);
        Map.of("show_time", "false", "text_size", "1.5").forEach(saved::putProperty);
        assertEquals(new ScreenRectangle(736, 18, 220, 34), area(menu, Place.TOP_RIGHT, 960, 505));
        assertEquals(PlayerOptions.Variant.BAR, options(menu).variant.get());
        assertFalse(options(menu).showTime.getBoolean());
        assertEquals(new ScreenRectangle(626, top, 96, 118), area(menu, Place.BESIDE_MENU, 960, 505));
        assertFalse(options(menu).showTime.getBoolean());
    }

    private static PlayerOptions options(Menu menu) {
        return ((MusicPlayerElement) player(shown(menu).get(0))).options;
    }

    /** Whoever chooses a card in the layout editor gets it in every corner. */
    @Test
    void aCardCanBeInACorner() {
        this.layouts.show(Menu.MAIN, Place.TOP_RIGHT, WIDTH);
        SerializedElement saved = shown(Menu.MAIN).get(0).serializedElements.get(0);
        Map.of("variant", "card", "width", "96", "height", "106", "x", "-100").forEach(saved::putProperty);
        assertEquals(Place.TOP_RIGHT, this.layouts.choice(Menu.MAIN).current());
        assertEquals(new ScreenRectangle(4, 355, 96, 106), area(Menu.MAIN, Place.BOTTOM_LEFT, 960, 505));
        assertEquals(PlayerOptions.Variant.CARD, options(Menu.MAIN).variant.get());
    }

    // --- layouts of the user ---

    @Test
    void theLayoutsOfTheUserStayAsTheyAre() throws IOException {
        Path file = userLayout(Menu.MAIN, element("text_v2", "source = Hello"));
        byte[] before = Files.readAllBytes(file);
        for (Place place : List.of(Place.TOP_RIGHT, Place.BOTTOM_LEFT, Place.OFF)) {
            this.layouts.show(Menu.MAIN, place, WIDTH);
            restart();
            assertEquals(place, this.layouts.choice(Menu.MAIN).current());
            // The one with the player is on top.
            List<Layout> shown = shown(Menu.MAIN);
            assertTrue(shown.stream().anyMatch(layout -> layout.getLayoutName().equals("mine")));
            assertTrue(shown.stream().allMatch(layout -> layout.layoutIndex == (layout.getLayoutName().equals("mine") ? 0 : 100)));
        }
        assertArrayEquals(before, Files.readAllBytes(file));
    }

    /** Two of them would only be confusing. */
    @Test
    void aPlayerInALayoutOfTheUserIsEnough() throws IOException {
        userLayout(Menu.MAIN, element(MusicPlayerElementBuilder.ID, ""));
        assertEquals(new Choice(Place.USER_LAYOUT, List.of(Place.USER_LAYOUT)), this.layouts.choice(Menu.MAIN));
        assertEquals(NOTHING, this.layouts.choice(Menu.PAUSE));

        Objects.requireNonNull(LayoutHandler.getLayout("mine")).setEnabled(false, false);
        assertEquals(NOTHING, this.layouts.choice(Menu.MAIN));
        Objects.requireNonNull(LayoutHandler.getLayout("mine")).setEnabled(true, false);
        ScreenCustomization.setCustomizationForScreenEnabled(RealMenu.screen(Menu.MAIN), false);
        assertEquals(NOTHING, this.layouts.choice(Menu.MAIN));
    }

    /** FancyMenu shows universal layouts in all menus. */
    @Test
    void theUserCanShowThePlayerEverywhere() throws IOException {
        userLayout("%fancymenu:universal_layout%", Menu.PAUSE, element(MusicPlayerElementBuilder.ID, ""));
        assertEquals(Place.USER_LAYOUT, this.layouts.choice(Menu.PAUSE).current());
        assertEquals(NOTHING, this.layouts.choice(Menu.MAIN), "there are no layouts in the main menu");
    }

    /** The own one can still be turned off if the user adds a second player. */
    @Test
    void theOwnLayoutCountsFirst() throws IOException {
        this.layouts.show(Menu.MAIN, Place.TOP_RIGHT, WIDTH);
        userLayout(Menu.MAIN, element(MusicPlayerElementBuilder.ID, ""));
        assertEquals(new Choice(Place.TOP_RIGHT, NOTHING.choices()), this.layouts.choice(Menu.MAIN));

        Objects.requireNonNull(LayoutHandler.getLayout("music_player_main_menu")).serializedElements.clear();
        assertEquals(Place.USER_LAYOUT, this.layouts.choice(Menu.MAIN).current());
    }

    /** The layout editor can change everything in the layout with the player as well. */
    @Test
    void changesOfTheUserStay() {
        this.layouts.show(Menu.MAIN, Place.TOP_RIGHT, WIDTH);
        Layout layout = Objects.requireNonNull(LayoutHandler.getLayout("music_player_main_menu"));
        SerializedElement player = layout.serializedElements.get(0);
        Map.of("x", "-333", "y", "77", "width", "300", "height", "52", "show_cover", "false").forEach(player::putProperty);
        layout.layoutIndex = 3;
        layout.saveToFileIfPossible();
        restart();

        Choice own = this.layouts.choice(Menu.MAIN);
        assertEquals(Place.OWN, own.current());
        assertEquals(Stream.concat(NOTHING.choices().stream(), Stream.of(Place.OWN)).toList(), own.choices());

        this.layouts.show(Menu.MAIN, Place.OFF, WIDTH);
        restart();
        assertEquals(new Choice(Place.OFF, own.choices()), this.layouts.choice(Menu.MAIN), "it is still known");
        this.layouts.show(Menu.MAIN, Place.OWN, WIDTH);
        restart();
        assertEquals(own, this.layouts.choice(Menu.MAIN));
        assertPlayer(-333, 77);

        this.layouts.show(Menu.MAIN, Place.TOP_RIGHT, WIDTH);
        restart();
        assertEquals(new Choice(Place.TOP_RIGHT, NOTHING.choices()), this.layouts.choice(Menu.MAIN));
        assertPlayer(-304, 18);
        assertEquals(3, shown(Menu.MAIN).get(0).layoutIndex);
    }

    @Test
    void otherElementsInTheLayoutStay() {
        this.layouts.show(Menu.MAIN, Place.TOP_RIGHT, WIDTH);
        Layout layout = Objects.requireNonNull(LayoutHandler.getLayout("music_player_main_menu"));
        SerializedElement other = new SerializedElement();
        Map.of("element_type", "text_v2", "instance_identifier", "other").forEach(other::putProperty);
        layout.serializedElements.add(other);
        layout.lastEditedTime = -1;
        for (Place place : NOTHING.choices()) {
            this.layouts.show(Menu.MAIN, place, WIDTH);
            // FancyMenu lists the last edited layouts first.
            assertEquals(place == Place.OFF, layout.lastEditedTime == -1);
            assertEquals(place, this.layouts.choice(Menu.MAIN).current());
            assertEquals(layout, LayoutHandler.getLayout("music_player_main_menu"));
            assertEquals(2, layout.serializedElements.size());
            assertTrue(layout.serializedElements.contains(other));
        }
    }

    private static void assertPlayer(int x, int y) {
        MusicPlayerElement player = (MusicPlayerElement) player(shown(Menu.MAIN).get(0));
        assertEquals(List.of(x, y, 300, 52),
                List.of(player.posOffsetX, player.posOffsetY, player.baseWidth, player.baseHeight));
        assertFalse(player.options.showCover.getBoolean());
        assertTrue(player.options.showButtons.getBoolean());
    }

    @Test
    void aDeletedLayoutComesBack() {
        this.layouts.show(Menu.PAUSE, Place.TOP_RIGHT, WIDTH);
        LayoutHandler.deleteLayout(Objects.requireNonNull(LayoutHandler.getLayout("music_player_pause_menu")), false);
        assertEquals(NOTHING, this.layouts.choice(Menu.PAUSE));
        this.layouts.show(Menu.PAUSE, Place.TOP_LEFT, WIDTH);
        restart();
        assertEquals(Place.TOP_LEFT, this.layouts.choice(Menu.PAUSE).current());
    }

    /** Somebody has removed only the player from it. */
    @Test
    void aLayoutWithoutThePlayerGetsOne() {
        this.layouts.show(Menu.PAUSE, Place.TOP_RIGHT, WIDTH);
        Layout layout = Objects.requireNonNull(LayoutHandler.getLayout("music_player_pause_menu"));
        layout.serializedElements.clear();
        assertEquals(NOTHING, this.layouts.choice(Menu.PAUSE));
        this.layouts.show(Menu.PAUSE, Place.TOP_LEFT, WIDTH);
        assertEquals(Place.TOP_LEFT, this.layouts.choice(Menu.PAUSE).current());
    }
}
