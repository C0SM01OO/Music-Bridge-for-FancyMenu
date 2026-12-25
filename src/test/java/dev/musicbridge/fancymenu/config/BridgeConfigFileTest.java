package dev.musicbridge.fancymenu.config;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.electronwill.nightconfig.core.file.CommentedFileConfig;
import com.electronwill.nightconfig.core.io.ParsingException;
import com.electronwill.nightconfig.core.io.WritingException;
import com.sun.nio.file.ExtendedOpenOption;
import dev.musicbridge.fancymenu.config.BridgeConfigStore.SaveResult;
import dev.musicbridge.fancymenu.model.MusicSource;
import dev.musicbridge.fancymenu.player.PlayerStyle;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

/** ForgeConfigSpec, real files and the bridge's own classes together, without Minecraft or Forge's life cycle. */
class BridgeConfigFileTest {

    private static final BridgeConfig DEFAULTS = BridgeConfig.DEFAULTS;

    /** Differs from the defaults in every single setting. */
    private static final BridgeConfig CUSTOM = new BridgeConfig(
            new BridgeConfig.Source(false, SourceMode.ACTIVE_PLAYER, Optional.of(MusicSource.SPOTIFY),
                    List.of(MusicSource.BROWSER, MusicSource.SPOTIFY, MusicSource.APPLE_MUSIC), 2000, 100, 200),
            new BridgeConfig.Covers(false, CoverMode.DYNAMIC_TEXTURE, "my covers/small", 128, 512, 100, 8),
            new BridgeConfig.Behavior(false, true, false, NoSessionBehavior.KEEP_LAST_TRACK, 5000),
            new BridgeConfig.Display("Nic nie gra \u266a", "\"?\"", "C:\\brak", MissingMetadataBehavior.LEAVE_EMPTY,
                    false, false, 500),
            new BridgeConfig.Look(PlayerStyle.NORMAL, false, false),
            new BridgeConfig.Hud(true, HudMode.AFTER_TRACK_CHANGE, 9, HudCorner.TOP_LEFT, 11, 13, 150, 60),
            new BridgeConfig.Screens(false, false, false, false, WindowPlace.LEFT));

    @TempDir
    Path directory;

    private Path path;

    @BeforeEach
    void setUp() {
        this.path = this.directory.resolve("config").resolve("test-client.toml");
    }

    @AfterEach
    void makeDeletable() {
        this.path.toFile().setWritable(true);
    }

    private void write(String content) throws IOException {
        Files.createDirectories(this.path.getParent());
        Files.writeString(this.path, content);
    }

    private BridgeConfig read(String content) throws IOException {
        write(content);
        return reopen();
    }

    private BridgeConfig reopen() {
        try (TestConfigFile config = new TestConfigFile(this.path)) {
            return config.manager.current();
        }
    }

    private void makeReadOnly() {
        assertTrue(this.path.toFile().setReadOnly());
        assumeFalse(Files.isWritable(this.path), "this user can write read-only files");
    }

    private Path backup(int number) {
        return this.path.resolveSibling(this.path.getFileName() + ".corrupt-" + number);
    }

    // --- defaults, saving and reading ---

    @Test
    void missingFileIsCreatedWithDefaults() throws IOException {
        assertEquals(DEFAULTS, reopen());

        String content = Files.readString(this.path);
        for (BridgeConfigSpec.Entry entry : new BridgeConfigSpec().entries()) {
            assertTrue(content.contains(entry.path().get(1) + " = "), () -> "missing " + entry.path());
        }
        assertTrue(content.contains("#Milliseconds between two reads of the player."), content);
        assertEquals(DEFAULTS, reopen());
    }

    @Test
    void everySettingSurvivesSavingAndReopening() {
        for (BridgeConfigSpec.Entry entry : new BridgeConfigSpec().entries()) {
            assertNotEquals(entry.fileValue().apply(DEFAULTS), entry.fileValue().apply(CUSTOM),
                    () -> "CUSTOM does not cover " + entry.path());
        }

        try (TestConfigFile config = new TestConfigFile(this.path)) {
            assertEquals(SaveResult.SAVED, config.save(CUSTOM));
            assertEquals(CUSTOM, config.manager.current());
        }
        assertEquals(CUSTOM, reopen());
        assertEquals(CUSTOM, reopen());
    }

    /** They all have the same type, so they are easy to mix up. */
    @Test
    void everySwitchOfTheScreensHasItsOwnKey() throws IOException {
        List<String> keys = List.of("chat", "inventory", "crafting", "containers");
        for (int on = 0; on < 4; on++) {
            BridgeConfig expected = DEFAULTS.with(new BridgeConfig.Screens(on == 0, on == 1, on == 2, on == 3,
                    WindowPlace.ABOVE));
            try (TestConfigFile config = new TestConfigFile(this.path)) {
                assertEquals(SaveResult.SAVED, config.save(expected));
            }
            assertEquals(expected, reopen());
            String screens = Files.readString(this.path).split("\\[screens]")[1];
            for (String key : keys) {
                assertTrue(screens.contains("\t" + key + " = " + (keys.indexOf(key) == on)), key + ": " + screens);
            }
        }
    }

    @Test
    void smallestAndLargestValuesSurvive() {
        BridgeConfig smallest = new BridgeConfig(
                new BridgeConfig.Source(true, SourceMode.MAIN_PLAYER, Optional.empty(), DEFAULTS.source().tieBreakOrder(), 250, 0, 0),
                new BridgeConfig.Covers(true, CoverMode.PNG_FILE, "a", 32, 256, 64, 2),
                new BridgeConfig.Behavior(true, false, true, NoSessionBehavior.SHOW_FALLBACK, 500),
                new BridgeConfig.Display("", "", "", MissingMetadataBehavior.USE_FALLBACK, true, true, 50),
                DEFAULTS.look(), new BridgeConfig.Hud(true, HudMode.ALWAYS, 1, HudCorner.TOP_RIGHT, 0, 0, 50, 10),
                DEFAULTS.screens());
        String longest = "x".repeat(128);
        BridgeConfig largest = new BridgeConfig(
                new BridgeConfig.Source(true, SourceMode.MAIN_PLAYER, Optional.empty(), DEFAULTS.source().tieBreakOrder(), 10_000, 10_000, 5_000),
                new BridgeConfig.Covers(true, CoverMode.PNG_FILE, longest, 1024, 8192, 4096, 500),
                new BridgeConfig.Behavior(true, false, true, NoSessionBehavior.SHOW_FALLBACK, 30_000),
                new BridgeConfig.Display(longest, longest, longest, MissingMetadataBehavior.USE_FALLBACK, true, true,
                        1_000), DEFAULTS.look(),
                new BridgeConfig.Hud(true, HudMode.ALWAYS, 60, HudCorner.BOTTOM_LEFT, 200, 200, 200, 100), DEFAULTS.screens());

        for (BridgeConfig expected : List.of(smallest, largest)) {
            try (TestConfigFile config = new TestConfigFile(this.path)) {
                assertEquals(SaveResult.SAVED, config.save(expected));
            }
            assertEquals(expected, reopen());
        }
    }

    @Test
    void unchangedSettingsAreNotWritten() {
        try (TestConfigFile config = new TestConfigFile(this.path)) {
            assertEquals(SaveResult.UNCHANGED, config.save(DEFAULTS));
            config.save(CUSTOM);
            config.writes = 0;
            assertEquals(SaveResult.UNCHANGED, config.save(CUSTOM));
            assertEquals(0, config.writes);
        }
        try (TestConfigFile config = new TestConfigFile(this.path)) {
            assertEquals(SaveResult.UNCHANGED, config.save(config.manager.current()));
            assertEquals(0, config.writes);
        }
    }

    @Test
    void severalChangesCauseOneWrite() {
        try (TestConfigFile config = new TestConfigFile(this.path)) {
            config.save(CUSTOM);
            assertEquals(1, config.writes);
        }
    }

    @Test
    void incompleteFileKeepsItsValuesAndGainsTheMissingOnes() throws IOException {
        assertEquals(2500, read("[source]\nrefreshIntervalMs = 2500\n").source().refreshIntervalMs());

        String content = Files.readString(this.path);
        assertTrue(content.contains("refreshIntervalMs = 2500"), content);
        assertTrue(content.contains("helperTimeoutMs = 3000"), content);
    }

    /** Editors often empty a file before they write it, and Forge's file watcher may read it in between. */
    @Test
    void fileThatIsBeingRewrittenIsNotReplacedByDefaults() throws IOException {
        try (TestConfigFile config = new TestConfigFile(this.path)) {
            config.save(CUSTOM);
            String edited = Files.readString(this.path).replace("refreshIntervalMs = 2000", "refreshIntervalMs = 4000");

            write("");
            config.reload();
            assertEquals(CUSTOM, config.manager.current());
            assertEquals(0, Files.size(this.path), "the file still belongs to the editor");

            write(edited);
            config.reload();
            assertEquals(4000, config.manager.current().source().refreshIntervalMs());
            assertEquals(edited, Files.readString(this.path));
        }
    }

    @Test
    void savingAfterTheFileWasEmptiedWritesEverySetting() throws IOException {
        try (TestConfigFile config = new TestConfigFile(this.path)) {
            config.save(CUSTOM);
            write("");
            config.reload();

            assertEquals(SaveResult.SAVED, config.save(CUSTOM));
        }
        assertEquals(CUSTOM, reopen());
    }

    @Test
    void editedFileIsPickedUpOnReload() throws IOException {
        try (TestConfigFile config = new TestConfigFile(this.path)) {
            write(Files.readString(this.path).replace("refreshIntervalMs = 1000", "refreshIntervalMs = 4000"));
            config.reload();
            assertEquals(4000, config.manager.current().source().refreshIntervalMs());
        }
    }

    // --- invalid values ---

    @ParameterizedTest
    @CsvSource({"249, 250", "-5, 250", "10001, 10000", "99999999999, 10000", "inf, 10000", "-inf, 250", "nan, 1000"})
    void numbersOutsideTheRangeAreRepaired(String written, int expected) throws IOException {
        assertEquals(expected, read("[source]\nrefreshIntervalMs = " + written + "\n").source().refreshIntervalMs());
    }

    @Test
    void valuesOfTheWrongTypeBecomeDefaults() throws IOException {
        BridgeConfig config = read("""
                covers = 5
                [source]
                autoSelect = "maybe"
                preferredSource = 7
                tieBreakOrder = "SPOTIFY"
                refreshIntervalMs = "fast"
                switchDelayMs = [1, 2]
                stateHoldMs = 300
                [behavior]
                noSession = "EXPLODE"
                enabled = 1
                [display]
                fallbackTitle = 12
                [display.missingMetadata]
                a = 1
                """);

        BridgeConfig.Source source = DEFAULTS.source();
        assertEquals(DEFAULTS.with(new BridgeConfig.Source(source.autoSelect(), source.mode(), source.preferred(),
                source.tieBreakOrder(), source.refreshIntervalMs(), source.switchDelayMs(), 300)), config);
    }

    @ParameterizedTest
    @ValueSource(strings = {"''", "'/etc'", "'../../saves'", "'C:/Windows'", "'a\\b'", "'NUL'", "'a/./b'"})
    void unsafeDirectoriesBecomeTheDefault(String written) throws IOException {
        assertEquals(DEFAULTS.covers().directory(), read("[covers]\ndirectory = " + written + "\n").covers().directory());
    }

    @Test
    void invalidTextsBecomeDefaults() throws IOException {
        BridgeConfig config = read("[display]\nfallbackTitle = \"a\\nb\"\nfallbackArtist = \"" + "x".repeat(129)
                + "\"\nfallbackAlbum = \"ok\"\n");

        assertEquals("", config.display().fallbackTitle());
        assertEquals("", config.display().fallbackArtist());
        assertEquals("ok", config.display().fallbackAlbum());
    }

    @Test
    void namesAreReadIgnoringCase() throws IOException {
        BridgeConfig config = read("[source]\npreferredSource = \"spotify\"\n[covers]\nmode = \"dynamic_texture\"\n");

        assertEquals(Optional.of(MusicSource.SPOTIFY), config.source().preferred());
        assertEquals(CoverMode.DYNAMIC_TEXTURE, config.covers().mode());
    }

    @Test
    void contradictorySettingsAreRepairedInMemoryButStayInTheFile() throws IOException {
        BridgeConfig config = read("""
                [source]
                autoSelect = false
                refreshIntervalMs = 250
                [covers]
                targetSizePx = 1024
                maxSourceSizePx = 256
                [display]
                updateIntervalMs = 900
                """);

        assertTrue(config.source().autoSelect());
        assertEquals(256, config.covers().targetSizePx());
        assertEquals(250, config.display().updateIntervalMs());
        String content = Files.readString(this.path);
        assertTrue(content.contains("autoSelect = false") && content.contains("targetSizePx = 1024")
                && content.contains("updateIntervalMs = 900"), content);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "['SPOTIFY']                       | SPOTIFY, APPLE_MUSIC, BROWSER",
            "['BROWSER', 'BROWSER']            | BROWSER, APPLE_MUSIC, SPOTIFY",
            "['winamp', 'spotify', 3]          | SPOTIFY, APPLE_MUSIC, BROWSER",
            "[]                                | APPLE_MUSIC, SPOTIFY, BROWSER"
    }, quoteCharacter = '`')
    void incompleteTieBreakOrderIsCompleted(String written, String expected) throws IOException {
        assertEquals(List.of(expected.split(", ")).stream().map(MusicSource::valueOf).toList(),
                read("[source]\ntieBreakOrder = " + written + "\n").source().tieBreakOrder());
    }

    @Test
    void everyRepairIsReported() {
        BridgeConfigSpec spec = new BridgeConfigSpec();
        CommentedConfig content = CommentedConfig.inMemory();
        content.set("source.autoSelect", false);
        content.set("source.switchDelayMs", Double.NaN);
        spec.forgeSpec().setConfig(content);
        content.set("source.switchDelayMs", 99_999);
        spec.forgeSpec().afterReload();

        List<String> issues = new java.util.ArrayList<>();
        BridgeConfig config = BridgeConfigReader.read(spec, issues::add);

        assertEquals(1500, config.source().switchDelayMs());
        assertEquals(2, issues.size(), issues::toString);
        assertTrue(issues.get(0).contains("source.autoSelect"), issues::toString);
        assertTrue(issues.get(1).contains("source.switchDelayMs"), issues::toString);
    }

    // --- damaged and inaccessible files ---

    @ParameterizedTest
    @ValueSource(strings = {"[source", "[source]\nrefreshIntervalMs = = 5\n", "refreshIntervalMs", "a = \"open", "{}",
            "[source]\nrefreshIntervalMs = 12abc\n", "\uFEFF[source]\nrefreshIntervalMs = 2500\n",
            "\u0000\u0000\u0000\u0000"})
    void damagedFileIsKeptAsBackupAndReplacedByDefaults(String content) throws IOException {
        assertEquals(DEFAULTS, read(content));

        assertEquals(content, Files.readString(backup(1)));
        assertEquals(DEFAULTS, reopen());
        assertFalse(Files.exists(backup(2)), "the new file must be valid");
    }

    @Test
    void fileThatIsNotTextIsKeptAsBackup() throws IOException {
        byte[] bytes = {(byte) 0xFF, (byte) 0xFE, 0x41, 0x00, (byte) 0xC3};
        Files.createDirectories(this.path.getParent());
        Files.write(this.path, bytes);

        assertEquals(DEFAULTS, reopen());
        assertArrayEquals(bytes, Files.readAllBytes(backup(1)));
    }

    @Test
    void olderBackupsAreNotOverwritten() throws IOException {
        read("[first");
        read("[second");

        assertEquals("[first", Files.readString(backup(1)));
        assertEquals("[second", Files.readString(backup(2)));
    }

    @Test
    void emptyFileBecomesDefaults() throws IOException {
        assertEquals(DEFAULTS, read(""));
        assertFalse(Files.exists(backup(1)));
    }

    @Test
    void withoutPreparationForgeCannotOpenADamagedFile() throws IOException {
        write("[source");
        // Documents why BridgeConfigStore.prepare exists. Should this ever stop failing, prepare can be simplified.
        try (CommentedFileConfig file = CommentedFileConfig.builder(this.path).sync().build()) {
            assertThrows(ParsingException.class, file::load);
        }
    }

    @Test
    void damageDuringTheGameKeepsTheActiveSettingsAndSavingRestoresAllOfThem() throws IOException {
        try (TestConfigFile config = new TestConfigFile(this.path)) {
            config.save(CUSTOM);
            write("[source]\nrefreshIntervalMs = 5000\n[covers");
            assertThrows(ParsingException.class, config::reload);
            assertEquals(CUSTOM, config.manager.current());

            assertEquals(SaveResult.SAVED, config.save(CUSTOM));
        }
        assertEquals(CUSTOM, reopen());
    }

    @Test
    void failedWriteKeepsTheSettingsActiveAndIsRetried() throws IOException {
        reopen();
        byte[] before = Files.readAllBytes(this.path);
        makeReadOnly();

        try (TestConfigFile config = new TestConfigFile(this.path)) {
            assertEquals(SaveResult.NOT_PERSISTED, config.save(CUSTOM));
            assertEquals(CUSTOM, config.manager.current());
            assertArrayEquals(before, Files.readAllBytes(this.path));

            assertTrue(this.path.toFile().setWritable(true));
            assertEquals(SaveResult.SAVED, config.save(CUSTOM));
            assertEquals(SaveResult.UNCHANGED, config.save(CUSTOM));
        }
        assertEquals(CUSTOM, reopen());
    }

    @Test
    void readOnlyFileThatNeedsARepairIsUsedFromMemory() throws IOException {
        String content = "[source]\nrefreshIntervalMs = 2500\nswitchDelayMs = -1\n";
        write(content);
        makeReadOnly();

        try (TestConfigFile config = new TestConfigFile(this.path)) {
            assertNull(config.file, "Forge must not open this file");
            assertEquals(2500, config.manager.current().source().refreshIntervalMs());
            assertEquals(0, config.manager.current().source().switchDelayMs());
            assertEquals(SaveResult.NOT_PERSISTED, config.save(CUSTOM));
            assertEquals(CUSTOM, config.manager.current());
        }
        assertEquals(content, Files.readString(this.path));
    }

    @Test
    void withoutPreparationForgeCannotRepairAReadOnlyFile() throws IOException {
        write("[source]\nswitchDelayMs = -1\n");
        makeReadOnly();
        try (CommentedFileConfig file = CommentedFileConfig.builder(this.path).sync().build()) {
            file.load();
            assertThrows(WritingException.class, () -> new BridgeConfigSpec().forgeSpec().setConfig(file));
        }
    }

    @Test
    void unreadablePathFallsBackToDefaultsInMemory() throws IOException {
        Files.createDirectories(this.path);

        try (TestConfigFile config = new TestConfigFile(this.path)) {
            assertNull(config.file);
            assertEquals(DEFAULTS, config.manager.current());
        }
        assertTrue(Files.isDirectory(this.path));
    }

    // --- changes in the game ---

    private static BridgeConfig turnedOff(BridgeConfig config) {
        BridgeConfig.Behavior old = config.behavior();
        return config.with(new BridgeConfig.Behavior(false, old.diagnosticLogging(), old.autoRefresh(), old.noSession(),
                old.helperTimeoutMs()));
    }

    /** NightConfig misses some edits. Without a second look at the file they would be overwritten. */
    @Test
    void changingASettingKeepsEditsForgeHasMissed() throws IOException {
        try (TestConfigFile config = new TestConfigFile(this.path)) {
            write(Files.readString(this.path).replace("refreshIntervalMs = 1000", "refreshIntervalMs = 4000")
                    .replace("mode = \"PNG_FILE\"", "mode = \"DYNAMIC_TEXTURE\""));

            assertEquals(SaveResult.SAVED, config.manager.change(BridgeConfigFileTest::turnedOff));
            BridgeConfig active = config.manager.current();
            assertEquals(4000, active.source().refreshIntervalMs());
            assertEquals(CoverMode.DYNAMIC_TEXTURE, active.covers().mode());
            assertFalse(active.behavior().enabled());
            assertEquals(1, config.writes);

            assertEquals(SaveResult.UNCHANGED, config.manager.change(BridgeConfigFileTest::turnedOff));
            assertEquals(1, config.writes);
            assertEquals(active, reopen());
        }
    }

    @Test
    void missedEditsBecomeActiveEvenWithoutAnotherChange() throws IOException {
        try (TestConfigFile config = new TestConfigFile(this.path)) {
            write(Files.readString(this.path).replace("refreshIntervalMs = 1000", "refreshIntervalMs = 4000"));

            assertEquals(SaveResult.UNCHANGED, config.manager.change(current -> current));
            assertEquals(4000, config.manager.current().source().refreshIntervalMs());
            assertEquals(0, config.writes);
        }
    }

    @Test
    void missedEditMayUndoAnEditForgeHasNoticed() throws IOException {
        try (TestConfigFile config = new TestConfigFile(this.path)) {
            String original = Files.readString(this.path);
            config.manager.change(current -> current);
            write(original.replace("refreshIntervalMs = 1000", "refreshIntervalMs = 4000"));
            config.reload();
            assertEquals(4000, config.manager.current().source().refreshIntervalMs());

            write(original);
            assertEquals(SaveResult.UNCHANGED, config.manager.change(current -> current));
            assertEquals(DEFAULTS, config.manager.current());
        }
    }

    @Test
    void missedEditsAreRepairedLikeAllOthers() throws IOException {
        try (TestConfigFile config = new TestConfigFile(this.path)) {
            config.save(CUSTOM);
            write(Files.readString(this.path).replace("refreshIntervalMs = 2000", "refreshIntervalMs = 99999")
                    .replace("switchDelayMs = 100", "switchDelayMs = \"text\"").replace("stateHoldMs = 200", ""));

            assertEquals(SaveResult.SAVED, config.manager.change(current -> current));
            BridgeConfig.Source source = config.manager.current().source();
            assertEquals(List.of(10_000, 1500, 1000),
                    List.of(source.refreshIntervalMs(), source.switchDelayMs(), source.stateHoldMs()));
            assertEquals(config.manager.current(), reopen());
        }
    }

    @Test
    void changingASettingKeepsADamagedFileAsBackup() throws IOException {
        try (TestConfigFile config = new TestConfigFile(this.path)) {
            config.save(CUSTOM);
            write("[source]\nrefreshIntervalMs = 5000\n[covers");
            // Leaves incomplete settings behind.
            assertThrows(ParsingException.class, config::reload);

            assertEquals(SaveResult.SAVED, config.manager.change(current -> current));
            assertEquals(CUSTOM, config.manager.current());
        }
        assertEquals("[source]\nrefreshIntervalMs = 5000\n[covers", Files.readString(backup(1)));
        assertEquals(CUSTOM, reopen());
    }

    @Test
    void changesThatCouldNotBeWrittenAreNotForgotten() throws IOException {
        reopen();
        makeReadOnly();
        try (TestConfigFile config = new TestConfigFile(this.path)) {
            assertEquals(SaveResult.NOT_PERSISTED, config.manager.change(BridgeConfigFileTest::turnedOff));
            assertEquals(SaveResult.NOT_PERSISTED, config.manager.change(current -> current));
            assertEquals(turnedOff(DEFAULTS), config.manager.current());

            assertTrue(this.path.toFile().setWritable(true));
            write(Files.readString(this.path).replace("refreshIntervalMs = 1000", "refreshIntervalMs = 4000"));
            assertEquals(SaveResult.SAVED, config.manager.change(current -> current));
            assertFalse(config.manager.current().behavior().enabled());
            assertEquals(4000, config.manager.current().source().refreshIntervalMs());
            assertEquals(config.manager.current(), reopen());
        }
    }

    @Test
    void changingASettingRestoresAnEmptyOrDeletedFile() throws IOException {
        try (TestConfigFile config = new TestConfigFile(this.path)) {
            config.save(CUSTOM);
            write("");
            assertEquals(SaveResult.SAVED, config.manager.change(current -> current));
            assertEquals(CUSTOM, reopen());

            write("");
            config.reload();
            assertEquals(SaveResult.SAVED, config.manager.change(current -> current));
            assertEquals(CUSTOM, reopen());

            Files.delete(this.path);
            assertEquals(SaveResult.SAVED, config.manager.change(current -> current));
            assertEquals(CUSTOM, reopen());
        }
        assertFalse(Files.exists(backup(1)));
    }

    /** For example because an editor is still using it. */
    @Test
    @EnabledOnOs(OS.WINDOWS)
    void damagedFileThatCannotBeRenamedIsNotOverwritten() throws IOException {
        try (TestConfigFile config = new TestConfigFile(this.path)) {
            write("[source");
            try (FileChannel ignored = FileChannel.open(this.path, Set.of(StandardOpenOption.READ,
                    ExtendedOpenOption.NOSHARE_DELETE))) {
                assertEquals(SaveResult.NOT_PERSISTED, config.manager.change(BridgeConfigFileTest::turnedOff));
            }
            assertEquals("[source", Files.readString(this.path));
            assertEquals(turnedOff(DEFAULTS), config.manager.current());

            assertEquals(SaveResult.SAVED, config.manager.change(current -> current));
            assertEquals(turnedOff(DEFAULTS), config.manager.current());
        }
        assertEquals(turnedOff(DEFAULTS), reopen());
        assertEquals("[source", Files.readString(backup(1)));
    }

    @Test
    void unreadableFileIsNotOverwritten() throws IOException {
        try (TestConfigFile config = new TestConfigFile(this.path)) {
            Files.delete(this.path);
            Files.createDirectory(this.path);

            assertEquals(SaveResult.UNCHANGED, config.manager.change(current -> current));
            assertEquals(SaveResult.NOT_PERSISTED, config.manager.change(BridgeConfigFileTest::turnedOff));
            assertEquals(turnedOff(DEFAULTS), config.manager.current());
            Files.delete(this.path);

            assertEquals(SaveResult.SAVED, config.manager.change(current -> current));
        }
        assertEquals(turnedOff(DEFAULTS), reopen());
    }

    @Test
    void settingsThatOnlyExistInMemoryCanBeChanged() throws IOException {
        Files.createDirectories(this.path);
        try (TestConfigFile config = new TestConfigFile(this.path)) {
            assertEquals(SaveResult.UNCHANGED, config.manager.change(current -> current));
            assertEquals(SaveResult.NOT_PERSISTED, config.manager.change(BridgeConfigFileTest::turnedOff));
            assertEquals(turnedOff(DEFAULTS), config.manager.current());
            assertEquals(SaveResult.NOT_PERSISTED, config.manager.change(current -> current));
            assertEquals(turnedOff(DEFAULTS), config.manager.current());
        }
    }

    // --- access ---

    @Test
    void defaultsAreActiveUntilTheFileIsLoaded() {
        BridgeConfigManager manager = new BridgeConfigManager(new BridgeConfigStore(new BridgeConfigSpec()));

        assertEquals(DEFAULTS, manager.current());
        assertThrows(IllegalStateException.class, () -> manager.change(previous -> CUSTOM));
        assertEquals(DEFAULTS, manager.current());
    }

    @Test
    void instancesDoNotShareState() {
        Path other = this.directory.resolve("other-client.toml");
        try (TestConfigFile first = new TestConfigFile(this.path); TestConfigFile second = new TestConfigFile(other)) {
            first.save(CUSTOM);
            assertEquals(DEFAULTS, second.manager.current());
        }
    }

    @Test
    void fileIsUtf8() throws IOException {
        try (TestConfigFile config = new TestConfigFile(this.path)) {
            config.save(CUSTOM);
        }
        assertTrue(new String(Files.readAllBytes(this.path), StandardCharsets.UTF_8).contains("\u266a"));
    }
}
