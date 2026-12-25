package dev.musicbridge.fancymenu.integration;

import dev.musicbridge.fancymenu.config.BridgeConfig;
import dev.musicbridge.fancymenu.cover.TestImages;
import dev.musicbridge.fancymenu.model.MusicState;
import dev.musicbridge.fancymenu.service.MusicService;
import dev.musicbridge.fancymenu.smtc.FakeHelper;
import dev.musicbridge.fancymenu.smtc.FakeLauncher;
import dev.musicbridge.fancymenu.smtc.FakePlayers;
import dev.musicbridge.fancymenu.smtc.SmtcBridgeClient;
import dev.musicbridge.fancymenu.smtc.TestThreads;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.screens.TitleScreen;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** All parts of the mod together, from the helper process to the values and buttons of a layout. */
class WholeModTest {

    private static final BridgeConfig DEFAULTS = BridgeConfig.DEFAULTS;
    private static final BridgeConfig CONFIG = DEFAULTS
            .with(new BridgeConfig.Display("Nothing", "", "", DEFAULTS.display().missingMetadata(), true, true, 50))
            .with(new BridgeConfig.Source(true, DEFAULTS.source().mode(), DEFAULTS.source().preferred(),
                    DEFAULTS.source().tieBreakOrder(), 250, 0, 500));

    @TempDir
    Path directory;

    private int answers;

    private void show(String... sessions) throws IOException {
        Path players = Files.createDirectories(this.directory.resolve("players"));
        Path file = Files.writeString(this.directory.resolve("next"), "[" + String.join(",", sessions) + "]");
        // The helper always reads the last file. It never sees one that is not complete.
        Files.move(file, players.resolve(String.valueOf(++this.answers)));
    }

    private static String session(String title, String album) {
        return FakeHelper.session("s1", FakePlayers.APPLE, "playing", title)
                .replace("\"album\":\"album\"", "\"album\":\"" + album + "\"");
    }

    private void cover(String title, Color color) throws IOException {
        Files.write(Files.createDirectories(this.directory.resolve("covers")).resolve("key-" + title),
                TestImages.image("png", 300, 300, color).data());
    }

    private static void await(Callable<Boolean> condition) throws Exception {
        long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(15);
        while (!condition.call()) {
            assertTrue(System.nanoTime() < end, "this never happened");
            Thread.sleep(5);
        }
    }

    @Test
    void followsThePlayerFromTheFirstTrackToTheEnd() throws Exception {
        Path game = this.directory.resolve("game");
        cover("first", Color.RED);
        cover("second", Color.BLUE);
        show(session("first", "one"));
        try (TestGame running = new TestGame(new TitleScreen(), 427, 240, 2);
             FakeLauncher launcher = new FakeLauncher(this.directory, "players=" + this.directory.resolve("players"),
                "covers=" + this.directory.resolve("covers"))) {
            MusicService music = new MusicService(() -> CONFIG, () -> new SmtcBridgeClient(launcher, () -> 3000),
                    settings -> FancyMenuIntegration.openCovers(game, settings));
            Layout layout = new Layout(game, music);
            ShownPlayer player = new ShownPlayer(music, () -> CONFIG);
            assertEquals(List.of("Nothing", "none", "false"), layout.values("title", "status", "has_cover"));
            assertEquals("Nothing", player.draw().stream().map(RecordedGraphics.Drawing::text)
                    .filter(text -> !text.isEmpty()).findFirst().orElseThrow());

            music.start();
            await(() -> layout.values("title", "has_cover").equals(List.of("first", "true")));
            assertEquals(Color.RED, layout.color(layout.value("cover")));
            assertEquals(List.of("playing", "apple_music", "3:20"), layout.values("status", "source", "duration"));

            show(session("second", "two"));
            await(() -> {
                MusicState state = music.state();
                boolean changed = state.title().orElseThrow().equals("second");
                assertFalse(changed && state.cover().isPresent() && layout.color(state.cover().get()).equals(Color.RED),
                        "the cover of the previous track");
                return changed && state.cover().isPresent();
            });
            assertEquals(Color.BLUE, layout.color(layout.value("cover")));
            assertTrue(player.draw().stream().anyMatch(drawing -> drawing.text().equals("second")));

            ((AbstractButton) player.element.getWidgetsToRegister().get(2)).onPress();
            layout.press("seek", "50%");
            await(() -> launcher.requests("control") == 2);
            List<String> commands = launcher.requests().stream().filter(line -> line.contains("control")).toList();
            assertTrue(commands.get(0).contains("\"action\":\"next\""), commands.get(0));
            assertTrue(commands.get(1).contains("\"action\":\"seek\"") && commands.get(1).contains("\"positionMs\":100000"),
                    commands.get(1));

            launcher.process(0).destroyForcibly();
            await(() -> launcher.starts() == 2 && layout.values("title", "has_cover").equals(List.of("second", "true")));

            show();
            await(() -> layout.values("title", "status", "has_cover").equals(List.of("Nothing", "none", "false")));
            assertEquals(new Color(0, true), layout.color(layout.value("cover")), "transparent");

            music.closeAndWait(Duration.ofSeconds(5));
            launcher.assertNothingIsRunning();
            TestThreads.assertNoneLeft();
            assertEquals(List.of("cover-none.png"), layout.files());
        }
    }

    /** What FancyMenu does with the placeholders and actions of the mod. */
    private static final class Layout {

        private final Path assets;
        private final List<MusicPlaceholder> placeholders;
        private final List<MusicAction> actions;

        Layout(Path game, MusicService music) {
            this.assets = game.resolve("config/fancymenu/assets");
            this.placeholders = new MusicPlaceholders(music::state, music::noCover, () -> CONFIG).all();
            this.actions = new MusicActions(music).all();
        }

        String value(String name) {
            return this.placeholders.stream().filter(placeholder -> placeholder.getIdentifier().equals("fmmb_" + name))
                    .findAny().orElseThrow().getReplacementFor(null);
        }

        List<String> values(String... names) {
            return Stream.of(names).map(this::value).toList();
        }

        void press(String name, String value) {
            this.actions.stream().filter(action -> action.getIdentifier().equals("fmmb_" + name)).findAny().orElseThrow()
                    .execute(value);
        }

        Color color(String source) throws IOException {
            return new Color(ImageIO.read(this.assets.resolve(source).toFile()).getRGB(0, 0), true);
        }

        List<String> files() throws IOException {
            try (Stream<Path> files = Files.list(this.assets.resolve(CONFIG.covers().directory()))) {
                return files.map(file -> file.getFileName().toString()).toList();
            }
        }
    }
}
