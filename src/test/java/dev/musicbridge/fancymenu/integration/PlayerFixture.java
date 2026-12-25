package dev.musicbridge.fancymenu.integration;

import de.keksuccino.fancymenu.util.file.GameDirectoryUtils;
import dev.musicbridge.fancymenu.config.BridgeConfig;
import dev.musicbridge.fancymenu.config.CoverMode;
import dev.musicbridge.fancymenu.integration.RecordedGraphics.Area;
import dev.musicbridge.fancymenu.integration.RecordedGraphics.Drawing;
import dev.musicbridge.fancymenu.integration.RecordedGraphics.Kind;
import dev.musicbridge.fancymenu.player.PlayerStyle;
import dev.musicbridge.fancymenu.service.MusicService;
import dev.musicbridge.fancymenu.smtc.FakePlayers;
import dev.musicbridge.fancymenu.smtc.PlayerSession;
import dev.musicbridge.fancymenu.smtc.PlayerSession.Status;
import dev.musicbridge.fancymenu.smtc.TestSession;
import dev.musicbridge.fancymenu.smtc.TestThreads;
import net.minecraft.Util;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.TimeSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;

import java.awt.Color;
import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A menu with one player in it. The test decides which music there is, how the time passes and what the user wants. */
abstract class PlayerFixture {

    final FakePlayers players = new FakePlayers();
    volatile BridgeConfig config;
    final MusicService music = new MusicService(() -> this.config, () -> this.players,
            covers -> FancyMenuIntegration.openCovers(GameDirectoryUtils.getGameDirectory().toPath(), covers));
    private final TimeSource.NanoTimeSource realTime = Util.timeSource;
    long nowMs = 5_000;
    private TestLanguage language;
    TestGame game;
    ShownPlayer player;

    PlayerFixture(BridgeConfig config) {
        this.config = config;
    }

    /**
     * Plain and without anything that moves.
     *
     * @param folder for the covers, because other tests can run at the same time
     */
    static BridgeConfig settings(String folder, CoverMode mode) {
        BridgeConfig.Covers covers = BridgeConfig.DEFAULTS.covers();
        return BridgeConfig.DEFAULTS.with(new BridgeConfig.Covers(true, mode, folder, 512, covers.maxSourceSizePx(),
                covers.maxDataKiB(), covers.cacheSize())).with(new BridgeConfig.Look(PlayerStyle.NORMAL, false, false));
    }

    @BeforeEach
    void openMenu() throws IOException {
        this.language = new TestLanguage("en_us");
        this.game = new TestGame(new TitleScreen(), 960, 505, 2);
        this.player = new ShownPlayer(this.music, () -> this.config);
        Util.timeSource = () -> TimeUnit.MILLISECONDS.toNanos(this.nowMs);
    }

    @AfterEach
    void closeMenu() throws Exception {
        this.player.element.onDestroyElement();
        this.music.closeAndWait(Duration.ofSeconds(5));
        Util.timeSource = this.realTime;
        this.game.close();
        this.language.close();
        TestThreads.assertNoneLeft();
    }

    static void await(BooleanSupplier condition) throws InterruptedException {
        long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (!condition.getAsBoolean()) {
            assertTrue(System.nanoTime() < end, "this never happened");
            Thread.sleep(5);
        }
    }

    // --- music ---

    static TestSession track(String title, String artist) {
        return TestSession.session().track(title, artist, "album").thumbnail(false).positionWithoutTime(50_000);
    }

    /** Every track has its own album. Otherwise the previous cover stays until the next one is ready. */
    static TestSession withCover(String title) {
        return TestSession.session().track(title, "artist", title);
    }

    void play(TestSession session) throws InterruptedException {
        PlayerSession playing = session.build();
        this.players.answer(playing);
        this.music.start();
        this.music.refresh();
        String title = playing.track().orElseThrow().title();
        await(() -> this.music.state().title().orElse("").equals(title)
                && this.music.state().isPlaying() == (playing.status() == Status.PLAYING));
    }

    // --- what is there ---

    static List<String> texts(List<Drawing> drawings) {
        return drawings.stream().filter(drawing -> drawing.kind() == Kind.TEXT).map(Drawing::text).toList();
    }

    /** All lines of a tooltip in one. */
    static String text(List<FormattedCharSequence> lines) {
        StringBuilder text = new StringBuilder();
        for (FormattedCharSequence line : lines) {
            if (!text.isEmpty()) {
                text.append(' ');
            }
            line.accept((index, style, character) -> text.appendCodePoint(character) != null);
        }
        return text.toString();
    }

    static List<Area> rectangles(List<Drawing> drawings, int color) {
        return drawings.stream().filter(drawing -> drawing.kind() == Kind.RECTANGLE && drawing.color() == color)
                .map(Drawing::area).toList();
    }

    /** What is really visible of it. */
    static Area shown(Drawing drawing) {
        Area area = drawing.area();
        Area clip = drawing.clip();
        if (clip == null) {
            return area;
        }
        return new Area(Math.max(area.left(), clip.left()), Math.max(area.top(), clip.top()),
                Math.min(area.right(), clip.right()), Math.min(area.bottom(), clip.bottom()));
    }

    AbstractWidget control(int index) {
        return (AbstractWidget) this.player.element.getWidgetsToRegister().get(index);
    }

    AbstractWidget bar() {
        return control(3);
    }

    static Area area(AbstractWidget widget) {
        return new Area(widget.getX(), widget.getY(), widget.getX() + widget.getWidth(), widget.getY() + widget.getHeight());
    }

    List<Boolean> visible() {
        return List.of(control(0).visible, control(1).visible, control(2).visible, control(3).visible);
    }

    // --- cover ---

    boolean isGone(ResourceLocation texture) {
        return this.game.textures.getTexture(texture, null) == null;
    }

    Color color(ResourceLocation cover) {
        DynamicTexture texture = (DynamicTexture) this.game.textures.getTexture(cover, null);
        int abgr = Objects.requireNonNull(texture.getPixels()).getPixelRGBA(5, 5);
        return new Color(abgr & 0xFF, abgr >> 8 & 0xFF, abgr >> 16 & 0xFF);
    }

    /** The only cover in this frame, or null. */
    static Drawing cover(List<Drawing> drawings) {
        List<Drawing> covers = drawings.stream().filter(drawing -> drawing.kind() == Kind.TEXTURE).toList();
        assertTrue(covers.size() <= 1, covers.toString());
        return covers.isEmpty() ? null : covers.get(0);
    }

    static ResourceLocation texture(Drawing cover) {
        return Objects.requireNonNull(ResourceLocation.tryParse(cover.text()));
    }

    /** Until the new cover is ready, the previous one is still there. */
    Drawing awaitCover(Color color) throws InterruptedException {
        Drawing[] found = new Drawing[1];
        await(() -> {
            found[0] = cover(this.player.draw());
            return found[0] != null && color(texture(found[0])).equals(color);
        });
        return found[0];
    }

    ResourceLocation awaitCover(int pixels, Color color) throws InterruptedException {
        Drawing cover = awaitCover(color);
        float unit = this.player.element.baseHeight / 26F;
        assertEquals(new Area(2 * unit, 2 * unit, 24 * unit, 24 * unit), cover.area());
        DynamicTexture texture = (DynamicTexture) this.game.textures.getTexture(texture(cover), null);
        assertEquals(List.of(pixels, pixels), List.of(Objects.requireNonNull(texture.getPixels()).getWidth(),
                texture.getPixels().getHeight()));
        assertTrue(cover.color() != 0);
        return texture(cover);
    }
}
