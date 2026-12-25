package dev.musicbridge.fancymenu.integration;

import dev.musicbridge.fancymenu.config.BridgeConfig;
import dev.musicbridge.fancymenu.config.CoverMode;
import dev.musicbridge.fancymenu.config.HudCorner;
import dev.musicbridge.fancymenu.config.HudMode;
import dev.musicbridge.fancymenu.cover.TestImages;
import dev.musicbridge.fancymenu.integration.RealMenu.Size;
import dev.musicbridge.fancymenu.integration.RecordedGraphics.Drawing;
import dev.musicbridge.fancymenu.player.Area;
import dev.musicbridge.fancymenu.player.PlayerColors;
import dev.musicbridge.fancymenu.player.PlayerStyle;
import dev.musicbridge.fancymenu.player.Units;
import dev.musicbridge.fancymenu.smtc.TestLog;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.gui.overlay.IGuiOverlay;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.awt.Color;
import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** With real music, but without a real game. How it looks between everything else in the game needs a client test. */
class MusicHudTest extends PlayerFixture {

    private static final BridgeConfig.Hud OFF = BridgeConfig.DEFAULTS.hud();
    private static final BridgeConfig.Hud ON = OFF.withEnabled(true);

    private ShownHud shown;

    MusicHudTest() {
        super(settings("hud", CoverMode.DYNAMIC_TEXTURE).with(ON));
    }

    @BeforeEach
    void enterTheGame() {
        this.game.resize(480, 270, 2);
        this.shown = new ShownHud(this.music, () -> this.config);
    }

    private void use(BridgeConfig.Hud hud) {
        this.config = this.config.with(hud);
    }

    private static BridgeConfig.Hud at(HudCorner corner, int offsetX, int offsetY, int scale) {
        return new BridgeConfig.Hud(true, HudMode.ALWAYS, 5, corner, offsetX, offsetY, scale, 100);
    }

    private static BridgeConfig.Hud forSeconds(int seconds) {
        return new BridgeConfig.Hud(true, HudMode.AFTER_TRACK_CHANGE, seconds, HudCorner.BOTTOM_RIGHT, 4, 4, 100, 100);
    }

    private static Stream<Size> sizes() {
        return Stream.of(new int[] {854, 480}, new int[] {960, 505}, new int[] {1024, 768}, new int[] {1280, 720},
                        new int[] {1280, 1024}, new int[] {1366, 768}, new int[] {1600, 1200}, new int[] {1920, 1080},
                        new int[] {2560, 1080}, new int[] {2560, 1440}, new int[] {3840, 2160})
                .flatMap(window -> Stream.of(0, 1, 2, 3, 4).map(option -> Size.of(window[0], window[1], option, false)));
    }

    private static Area place(BridgeConfig.Hud hud, Size size) {
        return MusicHud.area(hud, size.width(), size.height(), size.guiScale());
    }

    // --- when it is there ---

    /** No service, no textures and no memory: whoever does not want this player does not pay for it. */
    @Test
    void costsNothingWhenItIsTurnedOff() {
        assertFalse(BridgeConfig.DEFAULTS.hud().enabled());
        MusicHud off = new MusicHud(null, () -> BridgeConfig.DEFAULTS, null, null);
        var memory = assertInstanceOf(com.sun.management.ThreadMXBean.class, ManagementFactory.getThreadMXBean());
        long thread = Thread.currentThread().getId();
        long before = memory.getThreadAllocatedBytes(thread);
        for (int i = 0; i < 100_000; i++) {
            off.render(null, null, 0, 480, 270);
        }
        long used = memory.getThreadAllocatedBytes(thread) - before;
        assertTrue(used < 10_000, used + " bytes for 100,000 frames");
    }

    @Test
    void showsTheTrackAndNothingToClick() throws Exception {
        play(track("title", "artist"));
        List<Drawing> drawings = this.shown.draw();
        assertEquals(List.of("title", "artist"), texts(drawings));
        assertTrue(this.shown.commands <= 4, this.shown.commands + " commands for one frame");

        Area area = place(ON, new Size(480, 270, 2));
        RecordedGraphics.Area all = new RecordedGraphics.Area(area.left(), area.top(), area.right(), area.bottom());
        assertTrue(drawings.stream().allMatch(drawing -> all.contains(shown(drawing))));
        PlayerColors colors = PlayerStyle.NORMAL.colors();
        assertEquals(List.of(all), rectangles(drawings, colors.background()));
        assertEquals(1, rectangles(drawings, colors.bar()).size());
        assertEquals(colors.noCover(), colors.barRest());
        assertEquals(2, rectangles(drawings, colors.barRest()).size(), "the place for the cover has the same colour");
        assertEquals(0, rectangles(drawings, colors.button().plate()).size());
    }

    /** The colours are the same as in the menu, but there is no snow and there are no lights. */
    @Test
    void hasTheColoursOfTheStyleWithoutItsOrnaments() throws Exception {
        play(track("title", "artist"));
        this.config = this.config.with(new BridgeConfig.Look(PlayerStyle.CHRISTMAS, true, true));
        this.nowMs += 5_000;
        List<Drawing> drawings = this.shown.draw();
        PlayerColors colors = PlayerStyle.CHRISTMAS.colors();
        assertEquals(1, rectangles(drawings, colors.background()).size());
        assertEquals(4, rectangles(drawings, colors.frame()).size());
        List<Integer> known = List.of(colors.background(), colors.frame(), colors.bar(), colors.barRest(),
                colors.noCover(), colors.title(), colors.text());
        assertTrue(drawings.stream().allMatch(drawing -> known.contains(drawing.color())), drawings.toString());
        this.nowMs += 700;
        assertEquals(drawings, this.shown.draw(), "nothing twinkles");
    }

    @Test
    void isHiddenBehindF1F3AndEveryScreen() throws Exception {
        play(track("title", "artist"));
        Minecraft minecraft = Minecraft.getInstance();
        List<Drawing> usual = this.shown.draw();
        assertFalse(usual.isEmpty());

        minecraft.options.hideGui = true;
        assertEquals(List.of(), this.shown.draw());
        minecraft.options.hideGui = false;
        assertEquals(usual, this.shown.draw());

        minecraft.options.renderDebug = true;
        assertEquals(List.of(), this.shown.draw());
        minecraft.options.renderDebug = false;
        assertEquals(usual, this.shown.draw());

        minecraft.screen = new TitleScreen();
        assertEquals(List.of(), this.shown.draw());
        minecraft.screen = null;
        assertEquals(usual, this.shown.draw());
    }

    @Test
    void isOnlyThereWithMusic() throws Exception {
        assertEquals(List.of(), this.shown.draw());
        play(track("title", "artist"));
        assertFalse(this.shown.draw().isEmpty());
        this.players.answer();
        this.music.refresh();
        await(() -> !this.music.state().hasTrack());
        assertEquals(List.of(), this.shown.draw());
    }

    // --- after a new track ---

    private int opacity() {
        return rectangles(this.shown.draw(), PlayerStyle.NORMAL.colors().background()).size() == 1 ? 100
                : this.shown.draw().isEmpty() ? 0 : 50;
    }

    /** The same with 5 and with 200 frames per second. */
    @ParameterizedTest
    @ValueSource(ints = {5, 16, 100, 200})
    void canBeThereOnlyAfterANewTrack(int msPerFrame) throws Exception {
        use(forSeconds(3));
        this.config = this.config.with(new BridgeConfig.Look(PlayerStyle.NORMAL, true, true));
        for (String title : List.of("a", "b")) {
            play(track(title, "artist"));
            for (int ms = 0; ms <= 10_000; ms += msPerFrame) {
                int expected = ms >= 300 && ms <= 2_700 ? 100 : ms >= 5 && ms <= 2_995 ? 50 : 0;
                assertEquals(expected, opacity(), ms + " ms");
                this.nowMs += msPerFrame;
            }
        }
    }

    @Test
    void withoutAnimationsItAppearsAtOnce() throws Exception {
        use(forSeconds(3));
        play(track("title", "artist"));
        assertEquals(100, opacity());
        this.nowMs += 2_999;
        assertEquals(100, opacity());
        this.nowMs += 1;
        assertEquals(0, opacity());
    }

    /** Otherwise nothing at all would happen after pressing the key for it. */
    @Test
    void turningItOnShowsTheCurrentTrackAgain() throws Exception {
        use(forSeconds(3));
        play(track("title", "artist"));
        this.shown.draw();
        this.nowMs += 60_000;
        assertEquals(List.of(), this.shown.draw());
        use(forSeconds(3).withEnabled(false));
        assertEquals(List.of(), this.shown.draw());
        use(forSeconds(3));
        assertEquals(List.of("title", "artist"), texts(this.shown.draw()));
    }

    // --- cover ---

    @Test
    void noTextureStaysWhenItIsTurnedOff() throws Exception {
        this.players.answerCovers(key -> CompletableFuture.completedFuture(TestImages.image("png", 300, 300, Color.RED)));
        play(withCover("a"));
        await(() -> cover(this.shown.draw()) != null);
        Drawing cover = cover(this.shown.draw());
        assertNotNull(cover);
        ResourceLocation texture = texture(cover);
        assertFalse(isGone(texture));
        assertEquals(44, cover.area().right() * 2 - cover.area().left() * 2);

        use(OFF);
        this.shown.draw();
        assertTrue(isGone(texture));
        use(ON);
        assertNotNull(cover(this.shown.draw()));

        // The same behind a screen that stays open for a while.
        texture = texture(cover(this.shown.draw()));
        Minecraft.getInstance().screen = new TitleScreen();
        this.nowMs += 1_100;
        this.shown.draw();
        assertTrue(isGone(texture));
        Minecraft.getInstance().screen = null;
        assertNotNull(cover(this.shown.draw()));
        use(OFF);
        this.shown.draw();
    }

    // --- place ---

    /** All numbers are from the classes of the game: Gui, BossHealthOverlay, ChatComponent and SubtitleOverlay. */
    @Test
    void theUsualPlaceCoversNothingOfTheGame() {
        sizes().forEach(size -> {
            int width = size.width();
            int height = size.height();
            int chatHeight = ChatComponent.getHeight(ChatComponent.defaultUnfocusedPct());
            assertEquals(90, chatHeight);
            Map<String, Area> others = Map.of(
                    "hotbar with both hands", new Area(width / 2 - 120, height - 24, width / 2 + 120, height),
                    "attack indicator", new Area(width / 2 - 113, height - 20, width / 2 + 115, height - 2),
                    "health, food, armour", new Area(width / 2 - 91, height - 60, width / 2 + 91, height - 22),
                    "bosses", new Area(width / 2 - 91, 3, width / 2 + 91, height / 3 + 9),
                    "chat", new Area(0, height - 40 - chatHeight, 4 + ChatComponent.getWidth(1) + 8, height - 40),
                    "effects", new Area(width - 25 * 10, 1, width, 51),
                    "subtitles", new Area(width - 200, height / 2, width, height - 30),
                    "microphone of Simple Voice Chat", Area.of(16, height - 32, 16, 16),
                    "minimap of Xaero", Area.of(0, 0, 130, 130));
            Area hud = place(ON, size);
            assertTrue(new Area(0, 0, width, height).contains(hud), size + ": " + hud);
            others.forEach((name, other) -> assertFalse(hud.overlaps(other), size + ", " + name + ": " + hud));
            if (width >= 427) {
                assertTrue(hud.height() == MusicHud.FORM.rows() && hud.width() >= 85, size + ": " + hud);
            }
        });
    }

    /** With every setting, it stays on the screen and beside the middle. The letters never get too small. */
    @ParameterizedTest
    @EnumSource(HudCorner.class)
    void everyCornerHasSpaceForIt(HudCorner corner) {
        sizes().forEach(size -> {
            for (int offset : new int[] {0, 4, 50, 200}) {
                for (int scale : new int[] {50, 75, 100, 125, 150, 200}) {
                    Area hud = place(at(corner, offset, offset, scale), size);
                    String name = size + ", " + offset + ", " + scale + "%: " + hud;
                    assertTrue(new Area(0, 0, size.width(), size.height()).contains(hud), name);
                    // With a small gap, so that it does not stick to the hotbar or to the health of a boss.
                    int middle = (corner.isTop() ? 91 : 120) + 4;
                    assertFalse(hud.overlaps(new Area(size.width() / 2 - middle, 0, size.width() / 2 + middle,
                            size.height())), name);
                    Units units = Units.of(hud, MusicHud.FORM.rows(), size.guiScale());
                    assertTrue(units.size() >= 0.5F && units.size() <= 2, name);
                    assertEquals(Math.rint(units.size() * size.guiScale()), units.size() * size.guiScale(), 1e-3, name);
                    if (size.width() >= 480 && offset <= 4 && scale == 100) {
                        assertEquals(1, units.size(), name);
                        assertTrue(units.columns() >= 70, name);
                    }
                }
            }
        });
    }

    /** A wide but low window, for example beside another program. The largest offset must not push it away. */
    @ParameterizedTest
    @EnumSource(HudCorner.class)
    void aLowWindowKeepsItOnTheScreen(HudCorner corner) {
        Size size = Size.of(1920, 480, 2, false);
        assertEquals(new Size(960, 240, 2), size);
        Area hud = place(at(corner, 200, 200, 200), size);
        assertTrue(new Area(0, 0, size.width(), size.height()).contains(hud), size + ": " + hud);
        assertEquals(corner.isTop() ? 188 : 0, hud.top(), hud.toString());
    }

    @ParameterizedTest
    @EnumSource(HudCorner.class)
    void isDrawnInItsCorner(HudCorner corner) throws Exception {
        use(at(corner, 6, 8, 100));
        play(track("title", "artist"));
        RecordedGraphics.Area all = this.shown.draw().get(0).area();
        assertEquals(6, corner.isLeft() ? all.left() : 480 - all.right());
        assertEquals(8, corner.isTop() ? all.top() : 270 - all.bottom());
    }

    @Test
    void theOffsetIsMeasuredFromTheCorner() {
        Size size = new Size(960, 540, 2);
        assertEquals(new Area(10, 20, 140, 46), place(at(HudCorner.TOP_LEFT, 10, 20, 100), size));
        assertEquals(new Area(820, 20, 950, 46), place(at(HudCorner.TOP_RIGHT, 10, 20, 100), size));
        assertEquals(new Area(10, 494, 140, 520), place(at(HudCorner.BOTTOM_LEFT, 10, 20, 100), size));
        assertEquals(new Area(820, 494, 950, 520), place(at(HudCorner.BOTTOM_RIGHT, 10, 20, 100), size));
        assertEquals(new Area(0, 0, 260, 52), place(at(HudCorner.TOP_LEFT, 0, 0, 200), size));
        assertEquals(new Area(0, 0, 65, 13), place(at(HudCorner.TOP_LEFT, 0, 0, 50), size));
    }

    @ParameterizedTest
    @ValueSource(ints = {10, 40, 75, 100})
    void theOpacityCountsForEverything(int percent) throws Exception {
        play(track("title", "artist"));
        List<Integer> usual = this.shown.draw().stream().map(Drawing::color).toList();
        use(new BridgeConfig.Hud(true, HudMode.ALWAYS, 5, HudCorner.BOTTOM_RIGHT, 4, 4, 100, percent));
        List<Integer> colors = this.shown.draw().stream().map(Drawing::color).toList();
        assertEquals(usual.size(), colors.size());
        for (int i = 0; i < usual.size(); i++) {
            assertEquals((usual.get(i) >>> 24) * percent / 100F, colors.get(i) >>> 24, 1);
            assertEquals(usual.get(i) & 0xFFFFFF, colors.get(i) & 0xFFFFFF);
        }
    }

    // --- the rest ---

    @Test
    void longAndForeignTextsStayInTheirPlace() throws Exception {
        this.config = this.config.with(new BridgeConfig.Look(PlayerStyle.NORMAL, true, true));
        Area area = place(ON, new Size(480, 270, 2));
        RecordedGraphics.Area all = new RecordedGraphics.Area(area.left(), area.top(), area.right(), area.bottom());
        for (String title : List.of("Zażółć gęślą jaźń, a potem jeszcze raz od początku",
                "\u591c\u306b\u99c6\u3051\u308b \u591c\u306b\u99c6\u3051\u308b \u591c\u306b\u99c6\u3051\u308b",
                "\ud83c\udf84 Jingle Bells \ud83c\udf84 Jingle all the way \ud83c\udf84", "x")) {
            play(track(title, ""));
            for (int i = 0; i < 200; i++) {
                this.nowMs += 50;
                List<Drawing> drawings = this.shown.draw();
                assertTrue(drawings.stream().allMatch(drawing -> all.contains(shown(drawing))), title);
                if (i > 20) {
                    assertEquals(List.of(title), texts(drawings));
                }
            }
        }
    }

    /** Forge would write the same problem to the log with every frame. */
    @Test
    void aProblemIsReportedOnlyOnce() throws Exception {
        boolean[] isBroken = {true};
        ShownHud broken = new ShownHud(this.music, () -> this.config, new CoverTextures() {
            @Override
            void removeUnused() {
                if (isBroken[0]) {
                    throw new IllegalStateException("secret title");
                }
            }
        });
        play(track("title", "artist"));
        try (TestLog log = new TestLog(MusicHud.class)) {
            for (int i = 0; i < 10; i++) {
                broken.draw();
            }
            assertEquals(1, log.messages.size());
            assertTrue(log.messages.get(0).contains("IllegalStateException at ["), log.messages.get(0));
            assertFalse(log.messages.get(0).contains("secret"));
            assertEquals(List.of(), broken.draw());

            isBroken[0] = false;
            use(OFF);
            broken.draw();
            use(ON);
            assertFalse(broken.draw().isEmpty());
            assertEquals(1, log.messages.size());
        }
    }

    @Test
    void forgeDrawsItBelowTheChat() {
        TestBus modBus = new TestBus();
        this.shown.hud.listen(modBus.bus, new TestBus().bus);
        Map<ResourceLocation, IGuiOverlay> overlays = new HashMap<>();
        List<ResourceLocation> order = new ArrayList<>();
        for (VanillaGuiOverlay overlay : VanillaGuiOverlay.values()) {
            overlays.put(overlay.id(), (gui, graphics, partialTick, width, height) -> { });
            order.add(overlay.id());
        }
        int before = order.size();
        modBus.send(0, new RegisterGuiOverlaysEvent(overlays, order));
        assertEquals(before + 1, order.size());
        int place = order.indexOf(order.stream().filter(id -> id.getPath().equals(MusicHud.NAME)).findAny().orElseThrow());
        assertInstanceOf(MusicHud.class, overlays.get(order.get(place)));
        assertEquals(VanillaGuiOverlay.SLEEP_FADE.id(), order.get(place - 1));
        for (VanillaGuiOverlay above : List.of(VanillaGuiOverlay.POTION_ICONS, VanillaGuiOverlay.CHAT_PANEL,
                VanillaGuiOverlay.TITLE_TEXT, VanillaGuiOverlay.PLAYER_LIST)) {
            assertTrue(order.indexOf(above.id()) > place);
        }
    }

}
