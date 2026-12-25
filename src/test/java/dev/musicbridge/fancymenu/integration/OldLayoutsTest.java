package dev.musicbridge.fancymenu.integration;

import de.keksuccino.fancymenu.customization.ScreenCustomization;
import de.keksuccino.fancymenu.customization.element.AbstractElement;
import de.keksuccino.fancymenu.customization.element.ElementRegistry;
import de.keksuccino.fancymenu.customization.element.SerializedElement;
import de.keksuccino.fancymenu.customization.layout.Layout;
import de.keksuccino.fancymenu.customization.layout.LayoutHandler;
import dev.musicbridge.fancymenu.config.BridgeConfig;
import dev.musicbridge.fancymenu.cover.MemoryCovers;
import dev.musicbridge.fancymenu.integration.MusicPlayerLayouts.Menu;
import dev.musicbridge.fancymenu.integration.MusicPlayerLayouts.Place;
import dev.musicbridge.fancymenu.player.CoverSide;
import dev.musicbridge.fancymenu.player.PlayerColors;
import dev.musicbridge.fancymenu.player.PlayerForm;
import dev.musicbridge.fancymenu.player.PlayerParts;
import dev.musicbridge.fancymenu.player.PlayerShape;
import dev.musicbridge.fancymenu.player.PlayerStyle;
import dev.musicbridge.fancymenu.service.MusicService;
import dev.musicbridge.fancymenu.smtc.FakePlayers;
import net.minecraft.client.gui.screens.Screen;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Layouts that were saved by earlier versions of this mod. The texts are copies of real files. */
class OldLayoutsTest {

    /** Everything that FancyMenu 3.11.2 writes for every element, whatever it is. */
    private static final String ELEMENT = """
            type = fancymenu_layout

            layout-meta {
              identifier = title_screen
              render_custom_elements_behind_vanilla = false
              last_edited_time = 1797936484100
              is_enabled = true
              widget_identifier_revision = 2
              randommode = false
              randomgroup = 1
              randomonlyfirsttime = false
              layout_index = 100
              [loading_requirement_container_meta:c3a65bf0-3f89-4af6-b2dd-22ef1f901d26-1797936483920] = \
            [groups:][instances:]
            }

            element {
              element_type = fmmb_music_player
              instance_identifier = f19e0441-9244-40e5-866c-392db60b10fa-1797936484085
              appearance_delay = no_delay
              disappearance_delay = no_delay
              fade_in_v2 = no_fading
              fade_out = no_fading
              auto_sizing = false
              auto_sizing_base_screen_width = 0
              auto_sizing_base_screen_height = 0
              auto_sizing_base_gui_scale = 0.0
              sticky_anchor = false
            %s
              stay_on_screen = true
              element_loading_requirement_container_identifier = 55a199ac-9927-40cc-a79e-781531a9f56c-1797936484085
              [loading_requirement_container_meta:55a199ac-9927-40cc-a79e-781531a9f56c-1797936484085] = \
            [groups:][instances:]
              enable_parallax = false
              invert_parallax = false
              animated_offset_x = 0
              animated_offset_y = 0
              load_once_per_session = false
              layer_hidden_in_editor = false
              advanced_rotation_mode = false
              advanced_vertical_tilt_mode = false
              advanced_horizontal_tilt_mode = false
              should_be_affected_by_decoration_overlays = false
              in_editor_color = #FFC800FF
              advanced_posx = -2147483648
              advanced_posy = -2147483648
              advanced_width = -2147483648
              advanced_height = -2147483648
              stretch_x = false
              stretch_y = false
              appearance_delay_seconds = 1.0
              disappearance_delay_seconds = 1.0
              fade_in_speed = 1.0
              fade_out_speed = 1.0
              base_opacity = 1.0
              parallax_intensity_x = 0.5
              parallax_intensity_y = 0.5
              rotation_degrees = 0.0
              advanced_rotation_degrees = 0.0
              vertical_tilt_degrees = 0.0
              advanced_vertical_tilt_degrees = 0.0
              horizontal_tilt_degrees = 0.0
              advanced_horizontal_tilt_degrees = 0.0
            %s
            }
            """;

    /** Chosen in the settings: bottom right. */
    private static final String OWN_PLACE = """
              anchor_point = bottom-right
              x = -224
              y = -40
              width = 220
              height = 26""";
    private static final String OWN_OPTIONS = """
              show_cover = true
              show_buttons = true
              show_progress = true
              show_time = true
              hide_without_music = false
              background = #00000080""";
    /** Changed in the layout editor. */
    private static final String EDITED_PLACE = """
              anchor_point = mid-centered
              x = 131
              y = -40
              width = 440
              height = 52""";
    private static final String EDITED_OPTIONS = """
              show_cover = false
              show_buttons = true
              show_progress = true
              show_time = false
              hide_without_music = true
              background = #20108060""";
    /** What the versions have added one after the other, always at the end. */
    private static final String IN_0_2_0 = "\n  avoid_buttons = %s";
    private static final String IN_0_3_0 = """

              variant = card
              style = %s
              show_title = true
              show_artist = false
              show_album = true
              show_ornaments = false
              cover_side = left
              text_size = 1.5
              title_color = #FF0000
              text_color =
              bar_color = #00FF00""";

    private final MusicService music = new MusicService(() -> BridgeConfig.DEFAULTS, FakePlayers::new,
            settings -> new MemoryCovers("test", settings));
    private final MusicPlayerLayouts layouts = new MusicPlayerLayouts() {
        @Override
        Screen example(Menu menu) {
            return RealMenu.screen(menu);
        }
    };
    private TestGame game;

    @BeforeEach
    void openGame() {
        this.game = new TestGame(RealMenu.screen(Menu.MAIN), 960, 505, 2);
        if (!ElementRegistry.hasBuilder(MusicPlayerElementBuilder.ID)) {
            ElementRegistry.register(ShownPlayer.builder(this.music, () -> BridgeConfig.DEFAULTS));
        }
        clean();
    }

    @AfterEach
    void closeGame() {
        clean();
        this.game.close();
    }

    private static void clean() {
        for (File file : Objects.requireNonNull(LayoutHandler.LAYOUT_DIR.listFiles())) {
            assertTrue(file.delete(), file.getName());
        }
        LayoutHandler.reloadLayouts();
        // Whoever has layouts has turned this on.
        ScreenCustomization.setCustomizationForScreenEnabled(RealMenu.screen(Menu.MAIN), true);
    }

    /** Reads the file like the game does. */
    private MusicPlayerElement load(String name, String place, String options) throws IOException {
        Files.writeString(LayoutHandler.LAYOUT_DIR.toPath().resolve(name + ".txt"), ELEMENT.formatted(place, options));
        LayoutHandler.reloadLayouts();
        Layout layout = Objects.requireNonNull(LayoutHandler.getLayout(name));
        List<SerializedElement> saved = layout.serializedElements;
        assertEquals(1, saved.size());
        AbstractElement element = Objects.requireNonNull(Objects.requireNonNull(
                ElementRegistry.getBuilder(MusicPlayerElementBuilder.ID)).deserializeElementInternal(saved.get(0)));
        element.setParentLayout(layout);
        return (MusicPlayerElement) element;
    }

    private static List<Integer> area(MusicPlayerElement element) {
        return List.of(element.getAbsoluteX(), element.getAbsoluteY(), element.getAbsoluteWidth(),
                element.getAbsoluteHeight());
    }

    /** Only those that exist in every version. */
    private static List<Object> options(MusicPlayerElement element) {
        PlayerOptions options = element.options;
        return List.of(options.showCover.getBoolean(), options.showButtons.getBoolean(),
                options.showProgress.getBoolean(), options.showTime.getBoolean(), options.hideWithoutMusic.getBoolean(),
                Objects.requireNonNull(options.background.get()));
    }

    private static final PlayerForm OLD_FORM = PlayerForm.of(PlayerShape.BAR, CoverSide.LEFT,
            new PlayerParts(true, true, true, false, true, true, true), true, 1);

    /** The settings screen has chosen this place. In a small window, the player covered buttons there. */
    @Test
    void thePlayerFromTheSettingsAvoidsTheButtonsNow() throws IOException {
        MusicPlayerElement element = load("music_player_main_menu", OWN_PLACE, OWN_OPTIONS);
        assertEquals(List.of(736, 465, 220, 26), area(element));
        assertTrue(element.options.avoidButtons.getBoolean());
        assertEquals(Place.BOTTOM_RIGHT, this.layouts.choice(Menu.MAIN).current());
    }

    /** It never had a look of its own, so now it gets the one from the settings. */
    @Test
    void thePlayerFromTheSettingsHasTheNewStyle() throws IOException {
        for (String saved : List.of("", IN_0_2_0.formatted(true))) {
            MusicPlayerElement element = load("music_player_main_menu", OWN_PLACE, OWN_OPTIONS + saved);
            assertEquals(List.of(true, true, true, true, false, ""), options(element));
            assertEquals(OLD_FORM, element.options.form(true));
            for (PlayerStyle style : PlayerStyle.values()) {
                PlayerView.Look look = element.options.look(
                        BridgeConfig.DEFAULTS.with(new BridgeConfig.Look(style, true, true)), 1);
                assertEquals(style.colors(), look.colors());
                assertEquals(style.ornaments(), look.ornaments());
            }
            clean();
        }
    }

    /** Somebody has put it exactly there. */
    @Test
    void thePlayerOfTheUserStaysWhereItIs() throws IOException {
        for (String saved : List.of("", IN_0_2_0.formatted(false))) {
            MusicPlayerElement element = load("my menu", EDITED_PLACE, EDITED_OPTIONS + saved);
            // FancyMenu keeps two pixels between the element and the edge of the screen.
            assertEquals(List.of(518, 212, 440, 52), area(element));
            assertEquals(List.of(false, true, true, false, true, "#20108060"), options(element));
            assertEquals(false, element.options.avoidButtons.getBoolean());
            assertEquals(Place.USER_LAYOUT, this.layouts.choice(Menu.MAIN).current());
            clean();
        }
    }

    /** Whoever has made a layout wants it to stay as it is, whatever the settings say. */
    @Test
    void thePlayerOfTheUserLooksAsBefore() throws IOException {
        PlayerColors before = PlayerStyle.NORMAL.colors();
        for (String options : List.of(OWN_OPTIONS, OWN_OPTIONS + IN_0_2_0.formatted(false))) {
            MusicPlayerElement element = load("my menu", OWN_PLACE, options);
            assertEquals(PlayerOptions.Style.NORMAL, element.options.style.get());
            assertEquals(OLD_FORM, element.options.form(true));
            PlayerView.Look look = element.options.look(BridgeConfig.DEFAULTS, 1);
            assertEquals(PlayerStyle.CHRISTMAS, BridgeConfig.DEFAULTS.look().style());
            assertEquals(before, look.colors());
            assertEquals(Optional.empty(), look.ornaments());
            clean();
        }
        MusicPlayerElement edited = load("my menu", EDITED_PLACE, EDITED_OPTIONS);
        assertEquals(before.with(0x60201080, null, null, null), edited.options.look(BridgeConfig.DEFAULTS, 1).colors());
    }

    /** Turning it off is a decision too. */
    @Test
    void whatIsSavedCounts() throws IOException {
        for (boolean avoid : new boolean[]{true, false}) {
            MusicPlayerElement element = load("music_player_main_menu", OWN_PLACE,
                    OWN_OPTIONS + IN_0_2_0.formatted(avoid));
            assertEquals(avoid, element.options.avoidButtons.getBoolean());
            clean();
        }
    }

    /** Nothing is changed any more as soon as this version has saved the layout. */
    @Test
    void whatThisVersionSavesCounts() throws IOException {
        for (String name : List.of("music_player_main_menu", "my menu")) {
            for (PlayerOptions.Style style : PlayerOptions.Style.values()) {
                MusicPlayerElement element = load(name, OWN_PLACE, OWN_OPTIONS + IN_0_2_0.formatted(false)
                        + IN_0_3_0.formatted(style.name().toLowerCase(Locale.ROOT)));
                assertEquals(style, element.options.style.get());
                assertEquals("#00000080", element.options.background.get(), "somebody has chosen this colour again");
                assertEquals(PlayerForm.of(PlayerShape.CARD, CoverSide.LEFT,
                        new PlayerParts(true, true, false, true, true, true, true), false, 1.5F), element.options.form(false));
                PlayerView.Look look = element.options.look(BridgeConfig.DEFAULTS, 1);
                assertEquals(Optional.empty(), look.ornaments());
                PlayerColors expected = (style == PlayerOptions.Style.NORMAL ? PlayerStyle.NORMAL : PlayerStyle.CHRISTMAS)
                        .colors().with(0x80000000, 0xFFFF0000, null, 0xFF00FF00);
                assertEquals(expected, look.colors());
                clean();
            }
        }
    }
}
