package dev.musicbridge.fancymenu.integration;

import de.keksuccino.fancymenu.customization.action.Action;
import de.keksuccino.fancymenu.customization.action.ActionInstance;
import de.keksuccino.fancymenu.customization.action.ActionRegistry;
import de.keksuccino.fancymenu.customization.element.ElementRegistry;
import de.keksuccino.fancymenu.customization.element.SerializedElement;
import de.keksuccino.fancymenu.customization.placeholder.Placeholder;
import de.keksuccino.fancymenu.customization.placeholder.PlaceholderParser;
import de.keksuccino.fancymenu.customization.placeholder.PlaceholderRegistry;
import de.keksuccino.fancymenu.util.file.GameDirectoryUtils;
import de.keksuccino.fancymenu.util.rendering.ui.contextmenu.v2.ContextMenu;
import de.keksuccino.fancymenu.util.rendering.ui.contextmenu.v2.ContextMenu.ClickableContextMenuEntry;
import de.keksuccino.fancymenu.util.rendering.ui.contextmenu.v2.ContextMenu.SubMenuContextMenuEntry;
import de.keksuccino.fancymenu.util.resource.ResourceSupplier;
import de.keksuccino.fancymenu.util.resource.resources.texture.ITexture;
import dev.musicbridge.fancymenu.config.BridgeConfig;
import dev.musicbridge.fancymenu.config.CoverMode;
import dev.musicbridge.fancymenu.cover.CoverStore;
import dev.musicbridge.fancymenu.cover.FileCoverStore;
import dev.musicbridge.fancymenu.cover.TestImages;
import dev.musicbridge.fancymenu.model.MusicSource;
import dev.musicbridge.fancymenu.model.MusicState;
import dev.musicbridge.fancymenu.model.PlaybackStatus;
import dev.musicbridge.fancymenu.player.CoverSide;
import dev.musicbridge.fancymenu.player.PlayerForm;
import dev.musicbridge.fancymenu.player.PlayerShape;
import dev.musicbridge.fancymenu.player.PlayerStyle;
import dev.musicbridge.fancymenu.service.MusicService;
import dev.musicbridge.fancymenu.smtc.FakePlayers;
import dev.musicbridge.fancymenu.smtc.PlayerSession;
import dev.musicbridge.fancymenu.smtc.TestSession;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.awt.Color;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The placeholders and actions in the real registries of FancyMenu, used in the same way as by a layout. */
class FancyMenuIntegrationTest {

    private static final Path GAME = GameDirectoryUtils.getGameDirectory().toPath();
    private static final PlayerSession SESSION = TestSession.session().track("*NSYNC", "$$artist", "[Album]")
            .duration(200_000).positionWithoutTime(50_000).build();

    private static final FakePlayers PLAYERS = new FakePlayers().answer(SESSION).answerCovers(
            track -> CompletableFuture.completedFuture(TestImages.image("png", 9, 9, Color.RED)));
    private static final MusicService MUSIC = new MusicService(() -> BridgeConfig.DEFAULTS, () -> PLAYERS,
            settings -> FancyMenuIntegration.openCovers(GAME, settings));

    /** FancyMenu cannot forget what has been registered, so this happens only once. */
    @BeforeAll
    static void register() throws InterruptedException {
        FancyMenuIntegration.register(MUSIC, () -> BridgeConfig.DEFAULTS);
        MUSIC.start();
        await(() -> MUSIC.state().hasTrack());
    }

    @AfterAll
    static void close() throws InterruptedException {
        MUSIC.closeAndWait(Duration.ofSeconds(5));
    }

    private static void await(BooleanSupplier condition) throws InterruptedException {
        long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (!condition.getAsBoolean()) {
            assertTrue(System.nanoTime() < end, "this never happened");
            Thread.sleep(5);
        }
    }

    private static List<Placeholder> placeholders() {
        return PlaceholderRegistry.getPlaceholders().stream()
                .filter(placeholder -> placeholder instanceof MusicPlaceholder).toList();
    }

    private static List<Action> actions() {
        return ActionRegistry.getActions().stream().filter(action -> action instanceof MusicAction).toList();
    }

    /** The editor inserts this text into the layout. */
    private static String inLayout(Placeholder placeholder) {
        return placeholder.getDefaultPlaceholderString().toString();
    }

    @Test
    void layoutsCanShowEveryPlaceholder() {
        assertEquals(15, placeholders().size());
        for (Placeholder placeholder : placeholders()) {
            String shown = PlaceholderParser.replacePlaceholders("a " + inLayout(placeholder) + " b");
            assertTrue(shown.startsWith("a ") && shown.endsWith(" b"), shown);
            assertFalse(shown.contains("placeholder"), shown);
        }
        assertEquals("$\u200c$artist - \u2217NSYNC (0:50 / 3:20)", PlaceholderParser.replacePlaceholders(
                "{\"placeholder\":\"fmmb_artist\"} - {\"placeholder\":\"fmmb_title\"} "
                        + "({\"placeholder\":\"fmmb_position\"} / {\"placeholder\":\"fmmb_duration\"})"));
    }

    /** The editor saves this source if one chooses the type "Local" and inserts the placeholder as the path. */
    @Test
    void imageElementsShowTheCover() throws InterruptedException {
        ResourceSupplier<ITexture> image = ResourceSupplier.image(
                "[source:local]/config/fancymenu/assets/{\"placeholder\":\"fmmb_cover\"}");
        await(() -> {
            ITexture texture = image.get();
            return texture != null && texture.isLoadingCompleted() && texture.getWidth() == 9;
        });
        assertEquals("true", PlaceholderParser.replacePlaceholders("{\"placeholder\":\"fmmb_has_cover\"}"));
    }

    @Test
    void theSettingsDecideWhereCoversAre() throws IOException {
        for (CoverMode mode : CoverMode.values()) {
            BridgeConfig.Covers settings = new BridgeConfig.Covers(true, mode, "elsewhere/images", 256, 2048, 4096, 32);
            CoverStore store = FancyMenuIntegration.openCovers(GAME, settings);
            assertEquals(mode == CoverMode.PNG_FILE ? FileCoverStore.class : TextureCoverStore.class, store.getClass());
        }
        assertTrue(Files.exists(GAME.resolve("config/fancymenu/assets/elsewhere/images/cover-none.png")));
    }

    @Test
    void layoutsKeepEveryAction() {
        assertEquals(11, actions().size());
        for (Action action : actions()) {
            ActionInstance saved = new ActionInstance(action, action.getValuePreset());
            List<ActionInstance> loaded = ActionInstance.deserializeAll(saved.serialize());
            assertEquals(1, loaded.size(), action.getIdentifier());
            assertEquals(action, loaded.get(0).action);
        }
    }

    /** What the documentation recommends for sliders. FancyMenu replaces the variable by the value of the slider. */
    @Test
    void slidersCanSeek() throws InterruptedException {
        ActionInstance action = new ActionInstance(ActionRegistry.getAction("fmmb_seek"), "$$value%");
        action.addValuePlaceholder("value", () -> "12.5");
        action.execute();
        await(() -> PLAYERS.commands.contains("seek s1 25000"));
    }

    // --- the music player ---

    private static MusicPlayerElementBuilder playerBuilder() {
        return (MusicPlayerElementBuilder) Objects.requireNonNull(ElementRegistry.getBuilder("fmmb_music_player"));
    }

    /** All options of the player in a layout, with their defaults and with other values. */
    private static final Map<String, String> USUAL = Map.ofEntries(Map.entry("variant", "bar"), Map.entry("style", "settings"),
            Map.entry("show_cover", "true"), Map.entry("show_title", "true"), Map.entry("show_artist", "true"),
            Map.entry("show_album", "false"), Map.entry("show_time", "true"), Map.entry("show_progress", "true"),
            Map.entry("show_buttons", "true"), Map.entry("show_ornaments", "true"), Map.entry("cover_side", "automatic"),
            Map.entry("text_size", "1.0"), Map.entry("title_color", ""), Map.entry("text_color", ""),
            Map.entry("bar_color", ""), Map.entry("background", ""), Map.entry("hide_without_music", "false"),
            Map.entry("avoid_buttons", "false"), Map.entry("width", "220"), Map.entry("height", "26"));
    private static final Map<String, String> OTHER = Map.ofEntries(Map.entry("variant", "card"), Map.entry("style", "normal"),
            Map.entry("show_cover", "false"), Map.entry("show_title", "false"), Map.entry("show_artist", "false"),
            Map.entry("show_album", "true"), Map.entry("show_time", "false"), Map.entry("show_progress", "false"),
            Map.entry("show_buttons", "false"), Map.entry("show_ornaments", "false"), Map.entry("cover_side", "right"),
            Map.entry("text_size", "1.5"), Map.entry("title_color", "#112233"), Map.entry("text_color", "#223344"),
            Map.entry("bar_color", "#334455"), Map.entry("background", "#11223344"),
            Map.entry("hide_without_music", "true"), Map.entry("avoid_buttons", "true"), Map.entry("width", "300"),
            Map.entry("height", "40"));

    @Test
    void layoutsKeepTheOptionsOfThePlayer() {
        MusicPlayerElement element = playerBuilder().buildDefaultInstance();
        assertEquals(USUAL, options(element));
        assertEquals(USUAL, options(reloaded(element)));

        SerializedElement saved = Objects.requireNonNull(playerBuilder().serializeElementInternal(element));
        OTHER.forEach(saved::putProperty);
        MusicPlayerElement other = (MusicPlayerElement) playerBuilder().deserializeElementInternal(saved);
        assertEquals(OTHER, options(other));
        assertEquals(OTHER, options(reloaded(other)));
    }

    /** Somebody has edited the file, or it comes from a later version. */
    @Test
    void unknownValuesAreNoReasonToLoseThePlayer() {
        SerializedElement saved = Objects.requireNonNull(
                playerBuilder().serializeElementInternal(playerBuilder().buildDefaultInstance()));
        Map.of("variant", "ball", "style", "easter", "cover_side", "", "text_size", "NaN", "show_title", "x",
                "title_color", "green", "background", "#12").forEach(saved::putProperty);
        MusicPlayerElement element = (MusicPlayerElement) playerBuilder().deserializeElementInternal(saved);
        assertEquals(PlayerForm.of(PlayerShape.BAR, CoverSide.LEFT, element.options.form(true).parts(), true, 0.5F),
                element.options.form(true));
        assertEquals(PlayerStyle.CHRISTMAS.colors(), element.options.look(BridgeConfig.DEFAULTS, 1).colors());
    }

    private static MusicPlayerElement reloaded(MusicPlayerElement element) {
        return (MusicPlayerElement) playerBuilder().deserializeElementInternal(
                Objects.requireNonNull(playerBuilder().serializeElementInternal(element)));
    }

    /** As they are in the layout, so nobody can forget one. */
    private static Map<String, String> options(MusicPlayerElement element) {
        SerializedElement saved = Objects.requireNonNull(playerBuilder().serializeElementInternal(element));
        return USUAL.keySet().stream().collect(Collectors.toMap(name -> name,
                name -> Objects.requireNonNull(saved.getValue(name), name)));
    }

    /** The labels of all entries that appear after a right click on the player, and what they explain. */
    private static List<String> editorMenu() {
        try (TestGame game = new TestGame(new TitleScreen(), 960, 505, 2)) {
            MusicPlayerEditorElement element = Objects.requireNonNull(playerBuilder().wrapIntoEditorElementInternal(
                    playerBuilder().buildDefaultInstance(), game.openEditor()));
            return entries(element.rightClickMenu)
                    .flatMap(entry -> Stream.concat(Stream.of(entry.getLabel().getString()), tooltip(entry))).toList();
        }
    }

    /** Together with those of our own sub menus. The ones of FancyMenu need more of the game than a test has. */
    private static Stream<ClickableContextMenuEntry<?>> entries(ContextMenu menu) {
        return menu.getEntries().stream().filter(ClickableContextMenuEntry.class::isInstance)
                .<ClickableContextMenuEntry<?>>map(entry -> (ClickableContextMenuEntry<?>) entry)
                .flatMap(entry -> Stream.concat(Stream.of(entry), entry.getIdentifier().startsWith("fmmb_")
                        && entry instanceof SubMenuContextMenuEntry sub ? entries(sub.getSubContextMenu()) : Stream.of()));
    }

    private static Stream<String> tooltip(ClickableContextMenuEntry<?> entry) {
        // Those of FancyMenu need more of the game than a test has.
        return entry.getLabel().getString().startsWith("fancymenu.") || entry.getTooltip() == null ? Stream.of()
                : entry.getTooltip().getTooltipContent().stream().map(Component::getString);
    }

    @Test
    void theEditorOffersEveryOption() throws IOException {
        try (TestLanguage language = new TestLanguage("en_us")) {
            List<String> labels = editorMenu();
            for (String option : List.of("Variant: Bar", "Style: From the Settings", "Visible Parts", "Show Cover: ",
                    "Show Title: ", "Show Artist: ", "Show Album: ", "Show Time: ", "Show Progress Bar: ",
                    "Show Buttons: ", "Show Ornaments: ", "Cover, Text and Colors", "Cover Position: Automatic",
                    "Text Size", "Title Color", "Color of the Other Texts", "Progress Bar Color", "Background Color",
                    "Hide Without Music: ", "Avoid Buttons: ", "Restore Defaults")) {
                assertEquals(1, labels.stream().filter(label -> label.startsWith(option)).count(), option + labels);
            }
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"en_us", "pl_pl"})
    void everythingHasATranslation(String code) throws Exception {
        try (TestLanguage language = new TestLanguage(code)) {
            Set<String> shown = new HashSet<>();
            for (Placeholder placeholder : placeholders()) {
                assertTrue(shown.add(placeholder.getDisplayName()), "the same name twice");
                shown.addAll(placeholder.getDescription());
                shown.add(placeholder.getCategory());
            }
            for (Action action : actions()) {
                assertTrue(shown.add(action.getDisplayName().getString()), "the same name twice");
                shown.add(action.getDescription().getString());
                if (action.hasValue()) {
                    shown.add(action.getValueDisplayName().getString());
                }
            }
            for (MusicSource source : MusicSource.values()) {
                shown.add(sourceName(source));
            }
            shown.add(playerBuilder().getDisplayName(null).getString());
            for (Component line : playerBuilder().getDescription(null)) {
                shown.add(line.getString());
            }
            // The other entries are from FancyMenu, whose own texts are missing here.
            shown.addAll(editorMenu().stream().filter(label -> !label.startsWith("fancymenu.")).toList());
            for (String nothing : List.of("no_music", "no_connection", "turned_off")) {
                shown.add(Component.translatable("fmmusicbridge.element." + nothing).getString());
                shown.add(Component.translatable("fmmusicbridge.element." + nothing + ".help").getString());
            }
            shown.add(Component.translatable(Seeking.LOCKED).getString());
            for (Map.Entry<String, List<? extends Enum<?>>> choice : Map.of("variant", List.of(PlayerOptions.Variant.values()),
                    "style", List.of(PlayerOptions.Style.values()), "cover_side",
                    List.of(PlayerOptions.Cover.values())).entrySet()) {
                for (Enum<?> value : choice.getValue()) {
                    shown.add(Component.translatable("fmmusicbridge.element." + choice.getKey() + "."
                            + value.name().toLowerCase(Locale.ROOT)).getString());
                }
            }
            for (String text : shown) {
                assertFalse(text.isBlank() || text.contains("fmmusicbridge.") || text.contains("Format error")
                        || text.contains("%%"), text);
            }
            // SettingsScreenTest and MusicKeysTest check the others.
            language.texts.keySet().removeIf(key -> Stream.of("settings.", "key.", "hud.")
                    .anyMatch(group -> key.startsWith("fmmusicbridge." + group)));
            language.used.removeIf(key -> !key.startsWith("fmmusicbridge."));
            assertEquals(new TreeSet<>(language.texts.keySet()), new TreeSet<>(language.used), "used and existing texts");
        }
    }

    private static String sourceName(MusicSource source) {
        String aumid = Map.of(MusicSource.APPLE_MUSIC, FakePlayers.APPLE, MusicSource.SPOTIFY, FakePlayers.SPOTIFY,
                MusicSource.BROWSER, "Chrome").get(source);
        MusicState state = MusicState.builder("s", aumid, PlaybackStatus.PLAYING, Instant.EPOCH).build();
        List<MusicPlaceholder> all = new MusicPlaceholders(() -> state, () -> "", () -> BridgeConfig.DEFAULTS).all();
        assertEquals(source.name().toLowerCase(Locale.ROOT), value(all, "source"));
        return value(all, "source_name");
    }

    private static String value(List<MusicPlaceholder> placeholders, String name) {
        return placeholders.stream().filter(placeholder -> placeholder.getIdentifier().equals("fmmb_" + name)).findAny()
                .orElseThrow().getReplacementFor(null);
    }
}
