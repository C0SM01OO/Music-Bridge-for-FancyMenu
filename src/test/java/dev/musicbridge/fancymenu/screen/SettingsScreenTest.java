package dev.musicbridge.fancymenu.screen;

import dev.musicbridge.fancymenu.config.BridgeConfig;
import dev.musicbridge.fancymenu.config.BridgeConfigManager;
import dev.musicbridge.fancymenu.config.BridgeConfigSpec;
import dev.musicbridge.fancymenu.config.BridgeConfigStore;
import dev.musicbridge.fancymenu.config.HudCorner;
import dev.musicbridge.fancymenu.config.HudMode;
import dev.musicbridge.fancymenu.config.NoSessionBehavior;
import dev.musicbridge.fancymenu.config.TestConfigFile;
import dev.musicbridge.fancymenu.config.WindowPlace;
import dev.musicbridge.fancymenu.cover.MemoryCovers;
import dev.musicbridge.fancymenu.integration.GameFont;
import dev.musicbridge.fancymenu.integration.MusicPlayerLayouts;
import dev.musicbridge.fancymenu.integration.MusicPlayerLayouts.Choice;
import dev.musicbridge.fancymenu.integration.MusicPlayerLayouts.Menu;
import dev.musicbridge.fancymenu.integration.MusicPlayerLayouts.Place;
import dev.musicbridge.fancymenu.integration.RecordedGraphics;
import dev.musicbridge.fancymenu.integration.TestLanguage;
import dev.musicbridge.fancymenu.model.MusicSource;
import dev.musicbridge.fancymenu.model.MusicState;
import dev.musicbridge.fancymenu.model.PlaybackStatus;
import dev.musicbridge.fancymenu.player.PlayerStyle;
import dev.musicbridge.fancymenu.service.MusicService;
import dev.musicbridge.fancymenu.smtc.FakePlayers;
import dev.musicbridge.fancymenu.smtc.HelperException.Reason;
import dev.musicbridge.fancymenu.smtc.HelperStatus;
import dev.musicbridge.fancymenu.smtc.PlayerSession.Status;
import dev.musicbridge.fancymenu.smtc.TestLog;
import dev.musicbridge.fancymenu.smtc.TestSession;
import dev.musicbridge.fancymenu.smtc.TestThreads;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraftforge.client.ConfigScreenHandler.ConfigScreenFactory;
import net.minecraftforge.fml.IExtensionPoint;
import net.minecraftforge.fml.ModLoadingContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Queue;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** With the real buttons of Minecraft and a real config file. Only drawing the screen needs a running game. */
class SettingsScreenTest {

    private static final BridgeConfig DEFAULTS = BridgeConfig.DEFAULTS;

    /** What the buttons on the screen change, in the order in which they appear. */
    private static final List<Function<SettingsScreenTest, Object>> OPTIONS = List.of(
            test -> test.layouts.places.get(Menu.MAIN),
            test -> test.layouts.places.get(Menu.PAUSE),
            test -> test.saved().look().style(),
            test -> test.saved().covers().enabled(),
            test -> test.saved().look().animations(),
            test -> test.saved().look().twinkle(),
            test -> test.saved().hud().enabled(),
            test -> test.saved().hud().mode(),
            test -> test.saved().hud().corner(),
            test -> test.saved().screens().chat(),
            test -> test.saved().screens().inventory(),
            test -> test.saved().screens().crafting(),
            test -> test.saved().screens().containers(),
            test -> test.saved().screens().place(),
            test -> test.saved().source().mode(),
            test -> test.saved().source().tieBreakOrder(),
            test -> test.saved().source().preferred(),
            test -> test.saved().source().autoSelect(),
            test -> test.saved().behavior().enabled(),
            test -> test.saved().behavior().noSession(),
            test -> test.saved().display().splitArtistAlbum(),
            test -> test.saved().display().interpolatePosition(),
            test -> test.saved().behavior().diagnosticLogging());
    private static final int ONLY_THIS_PLAYER = 17;
    /** The same for the sliders. */
    private static final List<Function<SettingsScreenTest, Integer>> NUMBERS = List.of(
            test -> test.saved().hud().seconds(),
            test -> test.saved().hud().offsetX(),
            test -> test.saved().hud().offsetY(),
            test -> test.saved().hud().scalePercent(),
            test -> test.saved().hud().opacityPercent());
    private static final int LIST_TOP = 46;
    private static final int LIST_BOTTOM = 190;

    @TempDir
    Path directory;

    private final FakePlayers players = new FakePlayers().answer(
            TestSession.session().of(FakePlayers.APPLE).ref(1, "s1").status(Status.PLAYING).track("a", "b", "c").build(),
            TestSession.session().of(FakePlayers.SPOTIFY).ref(1, "s2").status(Status.PAUSED).track("d", "e", "f").build());
    private final MusicService music = new MusicService(() -> DEFAULTS, () -> this.players,
            settings -> new MemoryCovers("test", settings));
    private final FakeLayouts layouts = new FakeLayouts();
    private TestLanguage language;
    private TestConfigFile file;
    private int closed;
    /** Both run a task at once, unless a test wants to look at the time in between. */
    private Executor disk = Runnable::run;
    private Executor game = Runnable::run;

    @BeforeEach
    void open() throws IOException {
        this.language = new TestLanguage("en_us");
        this.file = new TestConfigFile(this.directory.resolve("test.toml"));
    }

    @AfterEach
    void nothingIsLeft() throws Exception {
        this.language.close();
        this.file.close();
        this.music.closeAndWait(Duration.ofSeconds(5));
        TestThreads.assertNoneLeft();
    }

    private BridgeConfig saved() {
        return this.file.manager.current();
    }

    /** The real ones have a test of their own. */
    private static final class FakeLayouts extends MusicPlayerLayouts {

        final Map<Menu, Place> places = new EnumMap<>(Map.of(Menu.MAIN, Place.OFF, Menu.PAUSE, Place.OFF));
        final List<String> changes = new ArrayList<>();
        List<Place> choices = List.of(Place.values());
        Throwable problem;

        @Override
        public Choice choice(Menu menu) {
            fail();
            return new Choice(this.places.get(menu), this.choices);
        }

        @Override
        public void show(Menu menu, Place place, int screenWidth) {
            fail();
            this.places.put(menu, place);
            this.changes.add(menu + " " + place + " " + screenWidth);
        }

        private void fail() {
            if (this.problem instanceof Error error) {
                throw error;
            } else if (this.problem != null) {
                throw (RuntimeException) this.problem;
            }
        }
    }

    /** The screen in the smallest window. */
    private final class TestScreen extends SettingsScreen {

        TestScreen() {
            this(SettingsScreenTest.this.file.manager);
        }

        TestScreen(BridgeConfigManager config) {
            super(null, SettingsScreenTest.this.music, config, SettingsScreenTest.this.layouts, SettingsScreenTest.this.disk,
                    SettingsScreenTest.this.game);
            this.font = new GameFont();
            resize(320, 240);
        }

        void resize(int newWidth, int newHeight) {
            this.width = newWidth;
            this.height = newHeight;
            rebuildWidgets();
        }

        /** Those of the list first. */
        List<AbstractWidget> widgets() {
            return Stream.concat(list().children().stream().flatMap(row -> row.widgets().stream()),
                    children().stream().filter(child -> child != list()).map(AbstractWidget.class::cast)).toList();
        }

        /** The buttons that have several values. */
        List<CycleButton<?>> options() {
            return widgets().stream().filter(CycleButton.class::isInstance).<CycleButton<?>>map(CycleButton.class::cast)
                    .toList();
        }

        List<NumberSlider> sliders() {
            return widgets().stream().filter(NumberSlider.class::isInstance).map(NumberSlider.class::cast).toList();
        }

        NumberSlider slider(String label) {
            return sliders().stream().filter(slider -> slider.getMessage().getString().startsWith(label + ": "))
                    .findAny().orElseThrow();
        }

        List<String> headings() {
            return list().children().stream().filter(row -> row.widgets().isEmpty()).map(row -> row.heading.getString())
                    .toList();
        }

        CycleButton<?> option(String label) {
            return options().stream().filter(button -> button.getMessage().getString().startsWith(label + ": "))
                    .findAny().orElseThrow();
        }

        void press(String label) {
            widgets().stream().filter(Button.class::isInstance).map(Button.class::cast)
                    .filter(button -> button.getMessage().getString().equals(label)).findAny().orElseThrow().onPress();
        }

        List<RecordedGraphics.Drawing> lines() {
            List<RecordedGraphics.Drawing> lines = new ArrayList<>();
            drawTexts(RecordedGraphics.create(lines::add));
            return lines;
        }

        @Override
        boolean isShown() {
            return SettingsScreenTest.this.closed == 0;
        }

        @Override
        public void onClose() {
            SettingsScreenTest.this.closed++;
        }
    }

    /** A click needs the keyboard of the game, because it asks for the shift key. Scrolling does the same. */
    private static void next(CycleButton<?> button) {
        button.mouseScrolled(0, 0, -1);
    }

    /** @param place from 0 for the left end to 1 */
    private static void slide(NumberSlider slider, double place) {
        slider.onClick(slider.getX() + 4 + place * (slider.getWidth() - 8), slider.getY() + 10);
    }

    private static void await(BooleanSupplier condition) throws InterruptedException {
        long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (!condition.getAsBoolean()) {
            assertTrue(System.nanoTime() < end, "this never happened");
            Thread.sleep(5);
        }
    }

    // --- settings ---

    @Test
    void everyButtonChangesItsSetting() {
        for (int i = 0; i < OPTIONS.size(); i++) {
            // All except this one also work alone.
            this.file.save(i != ONLY_THIS_PLAYER ? DEFAULTS : withPlayer(MusicSource.SPOTIFY));
            this.closed = 0;
            List<Object> before = values();
            TestScreen screen = new TestScreen();
            assertEquals(OPTIONS.size(), screen.options().size());
            next(screen.options().get(i));
            screen.press("Done");

            List<Object> after = values();
            for (int j = 0; j < OPTIONS.size(); j++) {
                assertEquals(i == j, !before.get(j).equals(after.get(j)), i + ", " + j);
            }
            assertEquals(1, this.closed);
        }
    }

    @Test
    void everySliderChangesItsSetting() {
        for (int i = 0; i < NUMBERS.size(); i++) {
            this.file.save(DEFAULTS);
            TestScreen screen = new TestScreen();
            assertEquals(NUMBERS.size(), screen.sliders().size());
            List<Integer> before = NUMBERS.stream().map(number -> number.apply(this)).toList();
            slide(screen.sliders().get(i), 0.5);
            screen.press("Done");

            for (int j = 0; j < NUMBERS.size(); j++) {
                int after = NUMBERS.get(j).apply(this);
                assertEquals(i == j, before.get(j) != after, i + ", " + j);
                assertEquals(i == j ? screen.sliders().get(i).number() : before.get(j), after);
            }
        }
        assertEquals(DEFAULTS.hud().scalePercent(), saved().hud().scalePercent());
    }

    private List<Object> values() {
        return OPTIONS.stream().map(option -> option.apply(this)).toList();
    }

    private static BridgeConfig withPlayer(MusicSource source) {
        SettingsDraft draft = new SettingsDraft(DEFAULTS);
        draft.player = Optional.of(source);
        return draft.applyTo(DEFAULTS);
    }

    @Test
    void doneWritesEverythingAtOnce() throws IOException {
        TestScreen screen = new TestScreen();
        next(screen.option("Covers"));
        next(screen.option("Keep Last Track"));
        assertEquals(DEFAULTS, this.file.manager.current(), "nothing changes before the end");
        screen.press("Done");

        assertEquals(1, this.closed);
        assertEquals(1, this.file.writes);
        BridgeConfig saved = this.file.manager.current();
        assertFalse(saved.covers().enabled());
        assertEquals(NoSessionBehavior.KEEP_LAST_TRACK, saved.behavior().noSession());
        assertTrue(Files.readString(this.directory.resolve("test.toml")).contains("noSession = \"KEEP_LAST_TRACK\""));
    }

    @Test
    void cancelChangesNothing() {
        TestScreen screen = new TestScreen();
        screen.options().forEach(SettingsScreenTest::next);
        screen.press("Cancel");

        assertEquals(1, this.closed);
        assertEquals(DEFAULTS, this.file.manager.current());
        assertEquals(0, this.file.writes);
        assertEquals(List.of(), this.layouts.changes);
    }

    // --- the music player in the menus ---

    @Test
    void theMusicPlayerCanBeInEveryCorner() {
        TestScreen screen = new TestScreen();
        List<String> shown = new ArrayList<>();
        for (int i = 0; i < Place.values().length; i++) {
            shown.add(screen.option("Main Menu").getMessage().getString());
            next(screen.option("Main Menu"));
        }
        assertEquals(List.of("Main Menu: OFF", "Main Menu: Beside Menu", "Main Menu: Top Right", "Main Menu: Top Left",
                "Main Menu: Bottom Right", "Main Menu: Bottom Left", "Main Menu: Custom Position",
                "Main Menu: Your Layout"), shown);
        assertEquals("Main Menu: OFF", screen.option("Main Menu").getMessage().getString());
        assertEquals("Pause Menu: OFF", screen.option("Pause Menu").getMessage().getString());
    }

    @Test
    void onlyMenusWithAnotherChoiceChange() {
        this.layouts.places.put(Menu.PAUSE, Place.OWN);
        TestScreen screen = new TestScreen();
        assertEquals("Pause Menu: Custom Position", screen.option("Pause Menu").getMessage().getString());
        next(screen.option("Main Menu"));
        next(screen.option("Main Menu"));
        assertEquals(List.of(), this.layouts.changes, "nothing changes before the end");
        screen.resize(800, 600);
        screen.press("Done");
        assertEquals(List.of("MAIN TOP_RIGHT 800"), this.layouts.changes);
        assertEquals(1, this.closed);

        // The same place again is no change either.
        this.closed = 0;
        screen = new TestScreen();
        next(screen.option("Main Menu"));
        screen.option("Main Menu").mouseScrolled(0, 0, 1);
        screen.press("Done");
        assertEquals(1, this.layouts.changes.size());
        assertEquals(1, this.closed);
    }

    /** It would be in the menu twice. */
    @Test
    void theButtonExplainsThatAnotherLayoutHasThePlayer() throws ReflectiveOperationException {
        TestScreen screen = new TestScreen();
        assertTrue(screen.option("Main Menu").active);
        assertTrue(tooltip(screen.option("Main Menu")).startsWith("Where the music player is in the main menu."));

        this.layouts.places.put(Menu.MAIN, Place.USER_LAYOUT);
        this.layouts.choices = List.of(Place.USER_LAYOUT);
        screen = new TestScreen();
        assertEquals("Main Menu: Your Layout", screen.option("Main Menu").getMessage().getString());
        assertFalse(screen.option("Main Menu").active);
        assertTrue(tooltip(screen.option("Main Menu")).startsWith("One of your own layouts already contains"));
    }

    /** All other settings still work. */
    @Test
    void anotherFancyMenuOnlyDisablesTheMenus() {
        for (Throwable problem : List.of(new NoSuchMethodError("secret"), new IllegalStateException("secret"))) {
            this.closed = 0;
            this.file.save(DEFAULTS);
            this.layouts.problem = problem;
            try (TestLog log = new TestLog(PlaceDraft.class)) {
                TestScreen screen = new TestScreen();
                for (String menu : List.of("Main Menu", "Pause Menu")) {
                    assertEquals(menu + ": OFF", screen.option(menu).getMessage().getString());
                    assertFalse(screen.option(menu).active);
                }
                assertEquals("The menu was not changed. The log contains details.", screen.footer().getString());
                next(screen.option("Covers"));
                screen.press("Done");
                assertEquals(1, this.closed);
                assertFalse(saved().covers().enabled());
                assertEquals(2, log.messages.size());
                assertTrue(log.messages.get(0).startsWith(
                        "Cannot use the layouts of FancyMenu: " + problem.getClass().getSimpleName() + " at ["));
                assertFalse(log.messages.toString().contains("secret"), "the message could be private");
            }
        }
    }

    @Test
    void theScreenStaysOpenIfFancyMenuRefusesAPlace() {
        TestScreen screen = new TestScreen();
        next(screen.option("Main Menu"));
        next(screen.option("Pause Menu"));
        next(screen.option("Covers"));
        this.layouts.problem = new IllegalStateException();
        try (TestLog log = new TestLog(PlaceDraft.class)) {
            screen.press("Done");
            assertEquals(2, log.messages.size());
        }
        assertEquals(0, this.closed);
        assertEquals("The menu was not changed. The log contains details.", screen.footer().getString());
        assertFalse(saved().covers().enabled(), "this has worked");

        this.layouts.problem = null;
        screen.press("Done");
        assertEquals(1, this.closed);
        assertEquals("More settings: config/fmmusicbridge-client.toml", screen.footer().getString());
        assertEquals(List.of("MAIN BESIDE_MENU 320", "PAUSE BESIDE_MENU 320"), this.layouts.changes);
    }

    // --- saving ---

    @Test
    void theScreenStaysOpenIfSavingFails() throws IOException {
        Path path = this.directory.resolve("test.toml");
        TestScreen screen = new TestScreen();
        assertEquals("More settings: config/fmmusicbridge-client.toml", screen.footer().getString());
        next(screen.option("Covers"));
        next(screen.option("Main Menu"));
        Files.delete(path);
        Files.createDirectory(path);
        screen.press("Done");

        assertEquals(0, this.closed);
        assertEquals("Active, but not saved. The log contains details.", screen.footer().getString());
        assertFalse(this.file.manager.current().covers().enabled());

        Files.delete(path);
        screen.press("Done");
        assertEquals(1, this.closed);
        assertTrue(Files.readString(path).contains("enabled = false"));
        assertEquals(1, this.layouts.changes.size(), "this had already worked");
    }

    /** Antivirus software can make this slow. */
    @Test
    void theGameDoesNotWaitForTheDisk() {
        Queue<Runnable> onDisk = new ArrayDeque<>();
        Queue<Runnable> inGame = new ArrayDeque<>();
        this.disk = onDisk::add;
        this.game = inGame::add;
        TestScreen screen = new TestScreen();
        next(screen.option("Covers"));
        screen.press("Done");
        screen.press("Done");
        // Too late for this time.
        next(screen.option("Detailed Log"));
        assertEquals(DEFAULTS, this.file.manager.current());
        assertEquals(1, onDisk.size());

        onDisk.remove().run();
        assertEquals(1, this.file.writes);
        assertFalse(this.file.manager.current().covers().enabled());
        assertFalse(this.file.manager.current().behavior().diagnosticLogging());
        assertEquals(0, this.closed, "only the thread of the game may change the screen");
        assertEquals(1, inGame.size());

        inGame.remove().run();
        assertEquals(1, this.closed);
    }

    @Test
    void whoeverLeavesEarlyIsNotBroughtBack() {
        Queue<Runnable> onDisk = new ArrayDeque<>();
        this.disk = onDisk::add;
        TestScreen screen = new TestScreen();
        next(screen.option("Covers"));
        screen.press("Done");
        screen.press("Cancel");
        onDisk.remove().run();
        assertEquals(1, this.closed);
        assertFalse(this.file.manager.current().covers().enabled());
    }

    @Test
    void anUnexpectedErrorIsShown() {
        TestScreen screen = new TestScreen(new BridgeConfigManager(new BridgeConfigStore(new BridgeConfigSpec())));
        try (TestLog log = new TestLog(BridgeConfigManager.class)) {
            for (int i = 1; i <= 2; i++) {
                screen.press("Done");
                assertEquals(0, this.closed);
                assertEquals("Active, but not saved. The log contains details.", screen.footer().getString());
                assertEquals(i, log.messages.size());
            }
            assertTrue(log.messages.get(0).startsWith("Cannot save the settings: IllegalStateException at ["));
            assertFalse(log.messages.get(0).contains("has not been loaded"), "the message could be private");
        }
    }

    @Test
    void onlyThisPlayerNeedsAPlayer() {
        TestScreen screen = new TestScreen();
        assertFalse(screen.option("Only This Player").active);
        for (String expected : List.of("Apple Music", "Spotify", "Browser")) {
            next(screen.option("Player"));
            assertEquals("Player: " + expected, screen.option("Player").getMessage().getString());
            assertTrue(screen.option("Only This Player").active);
        }
        next(screen.option("Player"));
        assertEquals("Player: Automatic", screen.option("Player").getMessage().getString());
        assertFalse(screen.option("Only This Player").active);
    }

    /** All of them, so that every order can be reached with the same button. */
    @Test
    void theButtonGoesThroughEveryOrderOfThePlayers() {
        TestScreen screen = new TestScreen();
        List<String> shown = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            shown.add(screen.option("Order").getMessage().getString());
            next(screen.option("Order"));
        }
        assertEquals(List.of("Order: Apple Music, Spotify, Browser", "Order: Apple Music, Browser, Spotify",
                "Order: Spotify, Apple Music, Browser", "Order: Spotify, Browser, Apple Music",
                "Order: Browser, Apple Music, Spotify", "Order: Browser, Spotify, Apple Music"), shown);
        assertEquals(shown.get(0), screen.option("Order").getMessage().getString());

        next(screen.option("Order"));
        next(screen.option("Order"));
        screen.press("Done");
        assertEquals(List.of(MusicSource.SPOTIFY, MusicSource.APPLE_MUSIC, MusicSource.BROWSER),
                saved().source().tieBreakOrder());
        assertEquals(shown.get(2), new TestScreen().option("Order").getMessage().getString());
    }

    /** There is nothing to choose from any more. */
    @Test
    void withOnlyOnePlayerModeAndOrderHaveNoEffect() {
        TestScreen screen = new TestScreen();
        assertEquals("Show: Main Player", screen.option("Show").getMessage().getString());
        next(screen.option("Player"));
        assertTrue(screen.option("Show").active && screen.option("Order").active);
        next(screen.option("Only This Player"));
        assertFalse(screen.option("Show").active || screen.option("Order").active);
        assertFalse(new SettingsDraft(DEFAULTS).onlyThisPlayer);
        screen.resize(330, 250);
        assertFalse(screen.option("Show").active || screen.option("Order").active);
        next(screen.option("Only This Player"));
        assertTrue(screen.option("Show").active && screen.option("Order").active);
    }

    /** They belong to the player in the game, and the last one only matters if there is a window with it. */
    @Test
    void thePlacesInTheGameNeedThePlayerInTheGame() {
        TestScreen screen = new TestScreen();
        List<String> switches = List.of("Chat", "Inventory", "Crafting Table", "Chests and Others");
        for (String name : switches) {
            assertEquals(name + ": ON", screen.option(name).getMessage().getString());
            assertFalse(screen.option(name).active);
        }
        assertEquals("Place at the Window: Above", screen.option("Place at the Window").getMessage().getString());
        assertFalse(screen.option("Place at the Window").active);

        next(screen.option("Show in the Game"));
        assertTrue(switches.stream().allMatch(name -> screen.option(name).active));
        for (String name : switches) {
            assertTrue(screen.option("Place at the Window").active);
            next(screen.option(name));
        }
        assertFalse(screen.option("Place at the Window").active);
        next(screen.option("Crafting Table"));
        assertTrue(screen.option("Place at the Window").active);
        next(screen.option("Place at the Window"));
        screen.press("Done");
        assertEquals(new BridgeConfig.Screens(false, false, true, false, WindowPlace.BELOW), saved().screens());
    }

    /** The lights are an animation. */
    @Test
    void theLightsNeedAnimations() {
        TestScreen screen = new TestScreen();
        assertTrue(screen.option("Twinkling Lights").active);
        next(screen.option("Animations"));
        assertFalse(screen.option("Twinkling Lights").active);
        screen.press("Done");
        assertEquals(new BridgeConfig.Look(PlayerStyle.CHRISTMAS, false, true), saved().look());
        assertFalse(new TestScreen().option("Twinkling Lights").active);
    }

    /** Nothing else has an effect as long as there is no player in the game. */
    @Test
    void thePlayerInTheGameHasToBeTurnedOnFirst() {
        TestScreen screen = new TestScreen();
        assertEquals("Show in the Game: OFF", screen.option("Show in the Game").getMessage().getString());
        assertEquals("When: Always", screen.option("When").getMessage().getString());
        assertEquals("Corner: Bottom Right", screen.option("Corner").getMessage().getString());
        assertFalse(screen.option("When").active || screen.option("Corner").active);
        assertTrue(screen.sliders().stream().noneMatch(slider -> slider.active));

        next(screen.option("Show in the Game"));
        assertTrue(screen.option("When").active && screen.option("Corner").active);
        assertEquals(List.of("Distance to Side: 4", "Distance to Edge: 4", "Size: 100%", "Opacity: 100%"),
                screen.sliders().stream().filter(slider -> slider.active).map(slider -> slider.getMessage().getString())
                        .toList());
        next(screen.option("When"));
        assertEquals("When: After New Track", screen.option("When").getMessage().getString());
        assertTrue(screen.slider("Visible for").active);
        slide(screen.slider("Visible for"), 0);
        assertEquals("Visible for: 1 s", screen.slider("Visible for").getMessage().getString());
        screen.press("Done");
        assertEquals(new BridgeConfig.Hud(true, HudMode.AFTER_TRACK_CHANGE, 1, HudCorner.BOTTOM_RIGHT, 4, 4, 100, 100),
                saved().hud());

        next(screen.option("Show in the Game"));
        assertTrue(screen.sliders().stream().noneMatch(slider -> slider.active));
        assertTrue(new TestScreen().slider("Visible for").active);
    }

    /** After Christmas, one button is enough. */
    @Test
    void theUsualStyleCanComeBack() {
        TestScreen screen = new TestScreen();
        assertEquals("Style: Christmas", screen.option("Style").getMessage().getString());
        next(screen.option("Style"));
        assertEquals("Style: Normal", screen.option("Style").getMessage().getString());
        screen.press("Done");
        assertEquals(PlayerStyle.NORMAL, saved().look().style());
    }

    // --- window ---

    @Test
    void anotherWindowSizeKeepsTheChanges() {
        TestScreen screen = new TestScreen();
        screen.options().forEach(SettingsScreenTest::next);
        screen.list().setScrollAmount(50);
        List<String> before = screen.options().stream().map(button -> button.getMessage().getString()).toList();
        screen.resize(330, 250);
        assertEquals(before, screen.options().stream().map(button -> button.getMessage().getString()).toList());
        assertTrue(screen.option("Only This Player").active);
        assertEquals(50, screen.list().getScrollAmount(), "the list stays where it was");
        screen.resize(800, 700);
        assertEquals(0, screen.list().getScrollAmount(), "there is space for everything");
    }

    @Test
    void everythingFitsIntoTheSmallestWindow() {
        TestScreen screen = new TestScreen();
        List<ScreenRectangle> areas = new ArrayList<>(screen.children().stream().filter(AbstractWidget.class::isInstance)
                .map(GuiEventListener::getRectangle).toList());
        assertEquals(2, areas.size());
        for (RecordedGraphics.Drawing line : screen.lines()) {
            RecordedGraphics.Area area = line.area();
            areas.add(new ScreenRectangle((int) area.left(), (int) area.top(), (int) (area.right() - area.left()),
                    (int) (area.bottom() - area.top())));
        }
        assertEquals(new ScreenRectangle(0, LIST_TOP, 320, LIST_BOTTOM - LIST_TOP), screen.list().getRectangle());
        areas.add(screen.list().getRectangle());
        assertEquals(2 + 4 + 1, areas.size());
        assertNothingOverlaps(areas, 240);
    }

    private static void assertNothingOverlaps(List<ScreenRectangle> areas, int height) {
        for (int i = 0; i < areas.size(); i++) {
            ScreenRectangle area = areas.get(i);
            assertTrue(area.left() >= 0 && area.right() <= 320 && area.top() >= 0 && area.bottom() <= height, "" + area);
            for (ScreenRectangle other : areas.subList(0, i)) {
                assertNull(area.intersection(other));
            }
        }
    }

    @Test
    void everySettingCanBeReached() {
        TestScreen screen = new TestScreen();
        SettingsList list = screen.list();
        List<AbstractWidget> buttons = list.children().stream().flatMap(row -> row.widgets().stream()).toList();
        assertEquals(OPTIONS.size() + NUMBERS.size() + 2, buttons.size());
        assertNothingOverlaps(buttons.stream().map(AbstractWidget::getRectangle).toList(), 1_000);
        // The scroll bar needs 6 units.
        assertTrue(buttons.stream().allMatch(button -> button.getX() >= 4 && button.getX() + button.getWidth() <= 312));

        Set<AbstractWidget> seen = new HashSet<>();
        for (int scrolled = 0; scrolled < list.getMaxScroll() + 20; scrolled += 20) {
            list.setScrollAmount(scrolled);
            list.placeRows();
            buttons.stream().filter(button -> button.getY() >= LIST_TOP && button.getY() + button.getHeight() <= LIST_BOTTOM)
                    .forEach(seen::add);
        }
        assertEquals(new HashSet<>(buttons), seen);
    }

    /** Every button would like to have the wheel for itself. Whoever only wants to scroll must not change anything. */
    @Test
    void theWheelOnlyScrolls() {
        TestScreen screen = new TestScreen();
        List<String> before = screen.widgets().stream().map(widget -> widget.getMessage().getString()).toList();
        for (int i = 0; i < 40; i++) {
            double scrolled = screen.list().getScrollAmount();
            assertTrue(screen.mouseScrolled(100, LIST_TOP + 34, -1));
            screen.list().placeRows();
            assertTrue(screen.list().getScrollAmount() > scrolled || scrolled == screen.list().getMaxScroll());
        }
        assertEquals(screen.list().getMaxScroll(), screen.list().getScrollAmount());
        assertEquals(before, screen.widgets().stream().map(widget -> widget.getMessage().getString()).toList());
    }

    /** Minecraft moves longer labels to and fro. That is hard to read. */
    @ParameterizedTest
    @ValueSource(strings = {"en_us", "pl_pl"})
    void noTextIsTooLong(String code) throws IOException {
        this.language.close();
        this.language = new TestLanguage(code);
        GameFont font = new GameFont();
        TestScreen screen = new TestScreen();
        for (int i = 0; i < Place.values().length; i++) {
            for (AbstractWidget widget : screen.widgets()) {
                String label = widget.getMessage().getString();
                assertTrue(font.width(label) <= widget.getWidth() - 4, label);
            }
            screen.options().forEach(SettingsScreenTest::next);
            screen.sliders().forEach(slider -> slide(slider, 1));
        }
        List<Component> lines = new ArrayList<>(List.of(screen.getTitle(), screen.footer(),
                SettingsScreen.text("not_saved"), SettingsScreen.text("not_placed"),
                StatusTexts.player(MusicState.unavailable(Instant.EPOCH))));
        screen.list().children().forEach(row -> lines.add(row.heading));
        for (HelperStatus.State state : HelperStatus.State.values()) {
            for (Reason reason : Reason.values()) {
                lines.add(StatusTexts.connection(true, new HelperStatus(state, Optional.of(reason))));
            }
        }
        for (Component line : lines) {
            assertTrue(font.width(line) <= 300, line.getString());
        }
    }

    /** What almost everybody wants to change comes first and can be seen without scrolling. */
    @Test
    void theMostImportantSettingsAreAtTheTop() {
        TestScreen screen = new TestScreen();
        assertEquals(List.of("Music Player in the Menus", "Music Player in the Game",
                "Music Player in Inventory and Chat", "Music Source", "Technical Settings"), screen.headings());
        for (String option : List.of("Main Menu", "Pause Menu", "Style", "Covers", "Animations")) {
            assertTrue(screen.option(option).getY() + 20 <= LIST_BOTTOM, option);
        }
        assertTrue(screen.option("Main Menu").getY() < screen.option("Music Bridge").getY());
        assertEquals(304, screen.option("Music Bridge").getWidth(), "it is for the whole mod");
    }

    /** Only titles can be too long. */
    @Test
    void theLinesOfTheScreen() throws Exception {
        TestScreen screen = new TestScreen();
        List<String> lines = screen.lines().stream().map(RecordedGraphics.Drawing::text).toList();
        assertEquals(List.of("FancyMenu Music Bridge", "No player is running. Start Apple Music or Spotify.",
                "The mod has not looked for players yet.", "More settings: config/fmmusicbridge-client.toml"), lines);
        assertEquals(1, screen.lines().stream().map(RecordedGraphics.Drawing::color).filter(color -> color == 0xFFFFFF)
                .distinct().count());

        this.players.answer(TestSession.session().of(FakePlayers.SPOTIFY).track("title ".repeat(30), "b", "c").build());
        this.music.start();
        await(() -> this.music.state().hasTrack());
        String line = screen.lines().get(1).text();
        assertTrue(line.startsWith("Spotify (") && line.endsWith("...") && new GameFont().width(line) <= 300, line);

        this.layouts.problem = new IllegalStateException();
        try (TestLog log = new TestLog(PlaceDraft.class)) {
            assertEquals(0xFF5555, new TestScreen().lines().get(3).color());
            assertNotEquals(0xFF5555, screen.lines().get(3).color());
            assertEquals(2, log.messages.size());
        }
    }

    // --- players ---

    @Test
    void buttonsControlTheChoiceOfThePlayer() throws Exception {
        this.music.start();
        await(() -> this.music.state().title().equals(Optional.of("a")));
        TestScreen screen = new TestScreen();
        screen.press("Show Next Player");
        await(() -> this.music.state().title().equals(Optional.of("d")));
        assertEquals(List.of(), this.players.commands, "the players themselves stay as they are");

        assertEquals(0, this.players.retries.get());
        screen.press("Refresh");
        await(() -> this.players.retries.get() == 1);
    }

    @Test
    void theStatusNamesPlayerAndTrack() {
        MusicState.Builder state = MusicState.builder("s", FakePlayers.SPOTIFY, PlaybackStatus.PLAYING, Instant.EPOCH);
        assertEquals("Spotify (playing)", StatusTexts.player(state.build()).getString());
        assertEquals("Spotify (playing): 100%s cA - x",
                StatusTexts.player(state.title("100%s \u00a7cA").artist("x").build()).getString());
        assertEquals("No player is running. Start Apple Music or Spotify.",
                StatusTexts.player(MusicState.unavailable(Instant.EPOCH)).getString());
    }

    @ParameterizedTest
    @CsvSource({"RUNNING,,The connection to the players works.", "FAILED,BLOCKED,Helper blocked (antivirus or Windows). Allow it and Refresh.",
            "FAILED,CONNECTION_LOST,Helper stopped. Click Refresh or restart the game."})
    void theStatusExplainsTheConnection(HelperStatus.State state, Reason reason, String expected) {
        HelperStatus status = new HelperStatus(state, Optional.ofNullable(reason));
        assertEquals(expected, StatusTexts.connection(true, status).getString());
        assertEquals("The mod is turned off.", StatusTexts.connection(false, status).getString());
    }

    // --- the rest ---

    @ParameterizedTest
    @ValueSource(strings = {"en_us", "pl_pl"})
    void everythingHasATranslation(String code) throws Exception {
        this.language.close();
        this.language = new TestLanguage(code);
        TestScreen screen = new TestScreen();
        Set<String> shown = new HashSet<>(screen.lines().stream().map(RecordedGraphics.Drawing::text).toList());
        shown.addAll(screen.headings());
        for (int i = 0; i < Place.values().length; i++) {
            for (AbstractWidget widget : screen.widgets()) {
                shown.add(widget.getMessage().getString());
                shown.add(tooltip(widget));
            }
            screen.options().forEach(SettingsScreenTest::next);
        }
        shown.add(SettingsScreen.text("not_saved").getString());
        shown.add(SettingsScreen.text("not_placed").getString());
        for (PlaybackStatus status : PlaybackStatus.values()) {
            shown.add(StatusTexts.player(MusicState.builder("s", "Spotify", status, Instant.EPOCH).build()).getString());
        }
        shown.add(StatusTexts.player(MusicState.unavailable(Instant.EPOCH)).getString());
        for (boolean enabled : List.of(true, false)) {
            for (HelperStatus.State state : HelperStatus.State.values()) {
                for (Reason reason : Reason.values()) {
                    shown.add(StatusTexts.connection(enabled, new HelperStatus(state, Optional.of(reason))).getString());
                }
            }
        }
        for (String text : shown) {
            assertFalse(text.isBlank() || text.contains("fmmusicbridge.") || text.contains("%s") || text.contains("%%"),
                    text);
        }
        this.language.texts.keySet().removeIf(key -> !key.startsWith("fmmusicbridge.settings."));
        this.language.used.removeIf(key -> !key.startsWith("fmmusicbridge.settings."));
        assertEquals(new TreeSet<>(this.language.texts.keySet()), new TreeSet<>(this.language.used));
    }

    /** Done and Cancel have none. */
    private static String tooltip(AbstractWidget widget) throws ReflectiveOperationException {
        Tooltip tooltip = widget.getTooltip();
        if (tooltip == null) {
            assertTrue(Set.of("Done", "Cancel").contains(widget.getMessage().getString()), "a tooltip is missing");
            return "none";
        }
        Field message = Tooltip.class.getDeclaredField("message");
        message.setAccessible(true);
        return ((Component) message.get(tooltip)).getString();
    }

    @Test
    void forgeOpensTheScreen() {
        Supplier<?>[] registered = {null};
        ModLoadingContext context = new ModLoadingContext() {
            @Override
            public <T extends Record & IExtensionPoint<T>> void registerExtensionPoint(
                    Class<? extends IExtensionPoint<T>> point, Supplier<T> extension) {
                assertEquals(ConfigScreenFactory.class, point);
                registered[0] = extension;
            }
        };
        SettingsScreen.register(context, this.music, this.file.manager, () -> this.layouts);

        try (TestLog log = new TestLog(PlaceDraft.class)) {
            Screen first = ((ConfigScreenFactory) registered[0].get()).screenFunction().apply(null, null);
            assertInstanceOf(SettingsScreen.class, first);
            assertNotEquals(first, ((ConfigScreenFactory) registered[0].get()).screenFunction().apply(null, null));
            assertEquals(List.of(), log.messages, "the layouts can be used");
        }
    }
}
