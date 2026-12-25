package dev.musicbridge.fancymenu.integration;

import de.keksuccino.fancymenu.customization.element.anchor.ElementAnchorPoints;
import de.keksuccino.fancymenu.util.properties.Property;
import dev.musicbridge.fancymenu.config.BridgeConfig;
import dev.musicbridge.fancymenu.config.CoverMode;
import dev.musicbridge.fancymenu.cover.TestImages;
import dev.musicbridge.fancymenu.integration.PlayerOptions.Cover;
import dev.musicbridge.fancymenu.integration.PlayerOptions.Style;
import dev.musicbridge.fancymenu.integration.PlayerOptions.Variant;
import dev.musicbridge.fancymenu.integration.RecordedGraphics.Area;
import dev.musicbridge.fancymenu.integration.RecordedGraphics.Drawing;
import dev.musicbridge.fancymenu.integration.RecordedGraphics.Kind;
import dev.musicbridge.fancymenu.player.CoverSide;
import dev.musicbridge.fancymenu.player.PlayerColors;
import dev.musicbridge.fancymenu.player.PlayerForm;
import dev.musicbridge.fancymenu.player.PlayerParts;
import dev.musicbridge.fancymenu.player.PlayerShape;
import dev.musicbridge.fancymenu.player.PlayerStyle;
import dev.musicbridge.fancymenu.smtc.CoverImage;
import dev.musicbridge.fancymenu.smtc.TestSession;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.awt.Color;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The card, the styles, everything the user can change about them, and what moves. */
class PlayerLookTest extends PlayerFixture {

    private static final BridgeConfig STILL = settings("look", CoverMode.DYNAMIC_TEXTURE).with(look(false, false));
    private static final PlayerColors COLORS = PlayerStyle.CHRISTMAS.colors();
    private static final int SNOW = 0xFFF4F8FF;
    private static final String LONG = "a very long title that never fits into the player, whatever its size is";

    PlayerLookTest() {
        super(STILL);
    }

    private static BridgeConfig.Look look(boolean animations, boolean twinkle) {
        return new BridgeConfig.Look(PlayerStyle.CHRISTMAS, animations, twinkle);
    }

    private PlayerOptions options() {
        return this.player.element.options;
    }

    private void useCard() {
        options().variant.set(Variant.CARD);
        this.player.at(ElementAnchorPoints.TOP_LEFT, 0, 0, 96, 106);
    }

    private static Drawing text(List<Drawing> drawings, String text) {
        return drawings.stream().filter(drawing -> drawing.kind() == Kind.TEXT && drawing.text().equals(text)).findAny()
                .orElseThrow(() -> new AssertionError(text + " is not in " + texts(drawings)));
    }

    // --- card ---

    @Test
    void theCardShowsEverythingBelowEachOther() throws InterruptedException {
        useCard();
        play(track("title", "artist"));
        List<Drawing> drawings = this.player.draw();
        assertEquals(List.of("title", "artist", "0:50", "3:20"), texts(drawings));
        assertEquals(List.of(new Area(1, 3, 95, 105)), rectangles(drawings, COLORS.background()));
        assertEquals(List.of(new Area(28, 12, 68, 52)), rectangles(drawings, COLORS.noCover()));
        // 36 units for 200 seconds.
        assertEquals(List.of(new Area(30, 77, 39, 80)), rectangles(drawings, COLORS.bar()));
        assertEquals(List.of(new Area(39, 77, 66, 80)), rectangles(drawings, COLORS.barRest()));
        assertEquals(new Area(30, 75, 66, 82), area(bar()));
        assertEquals(List.of(new Area(21, 87, 35, 101), new Area(41, 87, 55, 101), new Area(61, 87, 75, 101)),
                List.of(area(control(0)), area(control(1)), area(control(2))));
        Drawing title = text(drawings, "title");
        assertEquals(COLORS.title(), title.color());
        assertEquals(96, title.area().left() + title.area().right(), 1, "in the middle");
        assertEquals(List.of(55F, 65F, 75F, 75F), drawings.stream().filter(drawing -> drawing.kind() == Kind.TEXT)
                .map(drawing -> drawing.area().top()).toList());
        assertEquals(20, text(drawings, "3:20").area().right() - text(drawings, "3:20").area().left());
        assertEquals(90, text(drawings, "3:20").area().right());
    }

    @Test
    void theControlsOfTheCardWork() throws InterruptedException {
        useCard();
        play(track("title", "artist"));
        List<Drawing> drawings = new ArrayList<>();
        this.player.draw(drawings::add, 48, 94);
        // One of the lights has the same colour.
        List<Area> golden = rectangles(drawings, COLORS.marked().icon()).stream().filter(area -> area.top() > 50).toList();
        assertFalse(golden.isEmpty());
        assertTrue(golden.stream().allMatch(area(control(1))::contains), "only the button under the mouse");
        assertTrue(rectangles(drawings, COLORS.marked().border()).stream()
                .anyMatch(border -> border.equals(new Area(42, 87, 54, 88))));

        bar().onClick(48, 78);
        await(() -> this.players.commands.equals(List.of("seek s1 100000")));
        assertEquals(List.of("title", "artist", "1:40", "3:20"), texts(this.player.draw()));
    }

    @Test
    void withoutMusicTheCardSaysWhatToDo() {
        useCard();
        this.player.at(ElementAnchorPoints.TOP_LEFT, 0, 0, 400, 106);
        List<Drawing> drawings = this.player.draw();
        assertEquals(List.of("No music", "Start a song in Apple Music, Spotify or a browser"), texts(drawings));
        assertEquals(List.of(), rectangles(drawings, COLORS.bar()));
        assertEquals(List.of(), rectangles(drawings, COLORS.button().icon()), "nothing to press");
        assertFalse(rectangles(drawings, COLORS.inactive().icon()).isEmpty());
    }

    // --- options ---

    @Test
    void theStyleComesFromTheSettingsUnlessTheUserHasChosenOne() {
        for (Style chosen : Style.values()) {
            options().style.set(chosen);
            for (PlayerStyle general : PlayerStyle.values()) {
                this.config = STILL.with(new BridgeConfig.Look(general, false, false));
                boolean isChristmas = chosen == Style.CHRISTMAS
                        || chosen == Style.SETTINGS && general == PlayerStyle.CHRISTMAS;
                PlayerColors colors = isChristmas ? COLORS : PlayerStyle.NORMAL.colors();
                List<Drawing> drawings = this.player.draw();
                assertEquals(1, rectangles(drawings, colors.background()).size(), chosen + " " + general);
                assertEquals(isChristmas, !rectangles(drawings, SNOW).isEmpty(), chosen + " " + general);
            }
        }
    }

    @Test
    void everyColourCanBeReplaced() throws InterruptedException {
        play(track("title", "artist"));
        options().titleColor.set("#112233");
        options().textColor.set("#445566FF");
        options().barColor.set("#77889980");
        options().background.set("#00112240");
        for (Variant variant : Variant.values()) {
            options().variant.set(variant);
            List<Drawing> drawings = this.player.draw();
            assertEquals(0xFF112233, text(drawings, "title").color());
            assertEquals(0xFF445566, text(drawings, "artist").color());
            assertEquals(1, rectangles(drawings, 0x80778899).size());
            assertEquals(1, rectangles(drawings, 0x40001122).size());
            for (int replaced : new int[]{COLORS.title(), COLORS.text(), COLORS.bar(), COLORS.background()}) {
                assertTrue(drawings.stream().noneMatch(drawing -> drawing.kind() == Kind.TEXT && drawing.color() == replaced));
            }
            useCard();
        }
        List.of(options().titleColor, options().textColor, options().barColor, options().background)
                .forEach(Property::resetToDefault);
        assertEquals(COLORS.title(), text(this.player.draw(), "title").color());
        assertEquals(1, rectangles(this.player.draw(), COLORS.background()).size());
    }

    @Test
    void theUserDecidesAboutEveryText() throws InterruptedException {
        useCard();
        play(track("title", "artist"));
        options().showAlbum.set(true);
        assertEquals(List.of("title", "artist", "album", "0:50", "3:20"), texts(this.player.draw()));
        options().showTitle.set(false);
        assertEquals(List.of("artist", "album", "0:50", "3:20"), texts(this.player.draw()));
        options().showArtist.set(false);
        options().showTime.set(false);
        List<Drawing> drawings = this.player.draw();
        assertEquals(List.of("album"), texts(drawings));
        assertEquals(COLORS.text(), text(drawings, "album").color(), "only the title has its own colour");
    }

    @Test
    void ornamentsCanBeHidden() throws InterruptedException {
        play(track("title", "artist"));
        for (Variant variant : Variant.values()) {
            options().variant.set(variant);
            options().showOrnaments.set(true);
            assertFalse(rectangles(this.player.draw(), SNOW).isEmpty());
            int with = this.player.draw().size();
            options().showOrnaments.set(false);
            assertEquals(List.of(), rectangles(this.player.draw(), SNOW), "also no snowflake on the progress");
            assertTrue(this.player.draw().size() < with - 10);
            useCard();
        }
        // The card is a little shorter then, and in the middle of the element.
        assertEquals(new Area(28, 8.5F, 68, 48.5F), rectangles(this.player.draw(), COLORS.noCover()).get(0));
    }

    @ParameterizedTest
    @CsvSource({"BAR, AUTOMATIC, 2, 2, 22", "BAR, LEFT, 2, 2, 22", "BAR, RIGHT, 196, 2, 22", "BAR, TOP, 90, 2, 40",
            "CARD, AUTOMATIC, 90, 12, 40", "CARD, TOP, 90, 12, 40", "CARD, LEFT, 6, 12, 32", "CARD, RIGHT, 182, 12, 32"})
    void theCoverCanBeOnEverySide(Variant variant, Cover side, int left, int top, int size) throws InterruptedException {
        play(track("title", "artist"));
        options().variant.set(variant);
        options().cover.set(side);
        PlayerForm form = options().form(true);
        this.player.at(ElementAnchorPoints.TOP_LEFT, 0, 0, 220, form.rows());
        List<Drawing> drawings = this.player.draw();
        Area cover = new Area(left, top, left + size, top + size);
        assertEquals(List.of(cover), rectangles(drawings, COLORS.noCover()));
        assertTrue(drawings.stream().filter(drawing -> drawing.kind() == Kind.TEXT)
                .noneMatch(drawing -> overlap(drawing.area(), cover)));
    }

    private static boolean overlap(Area first, Area second) {
        return first.left() < second.right() && second.left() < first.right() && first.top() < second.bottom()
                && second.top() < first.bottom();
    }

    @ParameterizedTest
    @ValueSource(floats = {0.5F, 1, 1.5F, 2})
    void lettersCanBeLargerOrSmaller(float size) throws InterruptedException {
        play(track("title", "artist"));
        options().textSize.set(size);
        for (Variant variant : Variant.values()) {
            options().variant.set(variant);
            this.player.at(ElementAnchorPoints.TOP_LEFT, 0, 0, 220, options().form(true).rows());
            List<Drawing> texts = this.player.draw().stream().filter(drawing -> drawing.kind() == Kind.TEXT).toList();
            assertTrue(texts.size() >= 2);
            for (Drawing text : texts) {
                // Nine rows, but the last one only belongs to letters like "g".
                assertEquals(9 * size, text.area().bottom() - text.area().top(), 1e-3);
            }
            Area title = texts.get(0).area();
            Area artist = texts.get(1).area();
            assertTrue(title.top() + 8 * size < artist.top(), title + " " + artist);
            assertTrue(artist.top() + 8 * size < bar().getY() + 2 || artist.right() < bar().getX(), artist.toString());
        }
    }

    // --- size ---

    /** Whatever somebody chooses, the player never draws outside of its element. */
    @ParameterizedTest
    @CsvSource({"96, 106, 2", "96, 106, 1", "192, 212, 3", "97, 107, 1.5", "300, 106, 2", "56, 106, 2", "40, 106, 2",
            "19, 106, 2", "96, 300, 2", "96, 20, 2", "5, 5, 4", "1, 1, 1", "0, 106, 2", "96, 0, 2"})
    void nothingLeavesTheCard(int width, int height, double guiScale) throws InterruptedException {
        this.game.resize(1920, 1010, guiScale);
        options().variant.set(Variant.CARD);
        this.player.at(ElementAnchorPoints.TOP_LEFT, 30, 40, width, height);
        play(track(LONG, "a rather long artist").duration(36_000_000));
        Area element = new Area(30 - 0.01F, 40 - 0.01F, 30 + width + 0.01F, 40 + height + 0.01F);
        for (int choice = 0; choice < 4 * 3 * 16; choice++) {
            options().cover.set(Cover.values()[choice % 4]);
            options().textSize.set(new float[]{0.5F, 1, 2}[choice / 4 % 3]);
            int parts = choice / 12;
            options().showCover.set((parts & 1) == 0);
            options().showAlbum.set((parts & 2) == 0);
            options().showProgress.set((parts & 4) == 0);
            options().showOrnaments.set((parts & 8) == 0);
            for (Drawing drawing : this.player.draw()) {
                assertTrue(element.contains(shown(drawing)), choice + ": " + drawing);
            }
            for (int i = 0; i < 4; i++) {
                assertTrue(!control(i).visible || new Area(29.5F, 39.5F, 30.5F + width, 40.5F + height)
                        .contains(area(control(i))), choice + ": " + area(control(i)));
            }
        }
    }

    // --- texts of every kind ---

    @ParameterizedTest
    @ValueSource(strings = {"Zażółć gęślą jaźń ŻÓŁĆ", "夜に駆ける - とても長い日本語のタイトルです、画面に収まりません", "🎄🎶 Merry 👨‍👩‍👧‍👦 Christmas 🎅🏽🎄🎶🎄🎶🎄🎶🎄🎶",
            "שלום עולם", "x", "WWWWWWWWWWWWWWWWWWWWWWWWWWWWWWWWWWWWWWWWWWWWWWWW", "\ud83c broken \udf84 emoji"})
    void everyKindOfTextStaysInItsPlace(String title) throws InterruptedException {
        play(track(title, title));
        for (Variant variant : Variant.values()) {
            for (boolean animated : new boolean[]{false, true}) {
                this.config = STILL.with(look(animated, animated));
                Area element = animated ? new Area(0, 0, 96, 106) : new Area(0, 0, 60, 106);
                options().variant.set(variant);
                this.player.at(ElementAnchorPoints.TOP_LEFT, 0, 0, (int) element.right(), (int) element.bottom());
                for (int frame = 0; frame < 40; frame++) {
                    this.nowMs += 330;
                    List<Drawing> drawings = this.player.draw();
                    assertTrue(drawings.stream().allMatch(drawing -> element.contains(shown(drawing))), title);
                    for (String text : texts(drawings)) {
                        assertTrue(animated || new GameFont().width(text) <= 96, text);
                    }
                }
            }
        }
    }

    /**
     * Letters like "Ż" or "ó" reach into the rows of the frame and the snow. Without a gap in both, the accents would
     * be white on white.
     */
    @ParameterizedTest
    @CsvSource({"BAR, true", "BAR, false", "SMALL, true", "MINI, true"})
    void nothingIsBehindAccents(PlayerShape shape, boolean ornaments) throws InterruptedException {
        PlayerForm form = PlayerForm.of(shape, CoverSide.LEFT, new PlayerParts(shape != PlayerShape.MINI, true, true,
                false, true, true, true), ornaments, 1);
        PlayerView.Look look = new PlayerView.Look(COLORS,
                ornaments ? PlayerStyle.CHRISTMAS.ornaments() : Optional.empty(), true, false, 1);
        for (String title : List.of("Żółć", "Miód", "Étude", LONG + " ó", "Zebra", "Łąka", "夜に駆ける")) {
            play(track(title, "artist"));
            List<Drawing> drawings = new ArrayList<>();
            new PlayerView(this.music, () -> this.config, ShownPlayer.covers()).next(this.music.state(),
                    this.music.state().position(), form, new dev.musicbridge.fancymenu.player.Area(0, 0, shape.width(),
                            form.rows()), look).draw(RecordedGraphics.create(drawings::add), List.of(), PlayerView.BarLook.PLAIN);
            Area letters = shown(text(drawings, title));
            // One more column on the left, so that an accent at the edge of a letter does not touch the frame.
            assertEquals(!List.of("Zebra", "Łąka", "夜に駆ける").contains(title),
                    colorsIn(drawings, new Area(letters.left() - 1, 0, letters.right(), 2))
                            .equals(Set.of(COLORS.background())), title);
            int edge = ornaments ? SNOW : COLORS.frame();
            for (Area beside : List.of(new Area(1, 0, letters.left() - 1, 1),
                    new Area(letters.right() + 1, 0, shape.width() - 1, 1))) {
                assertTrue(beside.left() >= beside.right() || colorsIn(drawings, beside).contains(edge)
                        && !colorsIn(drawings, beside).contains(COLORS.background()), title + " " + beside);
            }
        }
    }

    private static Set<Integer> colorsIn(List<Drawing> drawings, Area area) {
        return drawings.stream().filter(drawing -> drawing.kind() == Kind.RECTANGLE && overlap(drawing.area(), area))
                .map(Drawing::color).collect(Collectors.toSet());
    }

    /** Without animations a long text ends with dots, but never in the middle of a letter. */
    @Test
    void longTextsEndWithDots() throws InterruptedException {
        useCard();
        play(track(LONG, "🎄".repeat(60)));
        List<String> texts = texts(this.player.draw());
        assertTrue(LONG.startsWith(texts.get(0).replace("...", "")), texts.get(0));
        assertTrue(texts.get(0).endsWith("...") && texts.get(1).endsWith("..."), texts.toString());
        assertEquals("", texts.get(1).replace("🎄", "").replace("...", ""));
        int width = new GameFont().width(texts.get(0));
        assertTrue(width <= 84 && width > 74, "as much as possible: " + width);
        assertNull(text(this.player.draw(), texts.get(0)).clip());

        play(track("short", "artist"));
        assertEquals(List.of("short", "artist"), texts(this.player.draw()).subList(0, 2));
    }

    @Test
    void unknownTextsLeaveNoGap() throws InterruptedException {
        useCard();
        play(TestSession.session().track("title", "", "").thumbnail(false).withoutDuration());
        List<Drawing> drawings = this.player.draw();
        assertEquals(List.of("title"), texts(drawings));
        assertEquals(60, text(drawings, "title").area().top(), "in the middle of both lines");
        assertEquals(List.of(), rectangles(drawings, COLORS.bar()));
        assertFalse(bar().visible);
    }

    // --- animations ---

    @Test
    void nothingMovesWithoutAnimations() throws InterruptedException {
        useCard();
        play(track(LONG, "artist"));
        List<Drawing> first = this.player.draw();
        for (int i = 0; i < 50; i++) {
            this.nowMs += 777;
            assertEquals(first, this.player.draw());
        }
        this.config = STILL.with(look(false, true));
        assertEquals(first, this.player.draw(), "the lights are an animation too");
    }

    @Test
    void theLightsCanTwinkle() throws InterruptedException {
        useCard();
        play(track("title", "artist"));
        this.config = STILL.with(look(true, false));
        List<Drawing> still = this.player.draw();
        this.nowMs += 400;
        assertEquals(still, this.player.draw());

        this.config = STILL.with(look(true, true));
        List<Drawing> before = this.player.draw();
        this.nowMs += 400;
        List<Drawing> after = this.player.draw();
        List<Drawing> changed = IntStream.range(0, before.size()).filter(i -> !before.get(i).equals(after.get(i)))
                .mapToObj(before::get).toList();
        assertFalse(changed.isEmpty());
        assertTrue(changed.stream().allMatch(light -> light.area().bottom() <= 11), "only the lights: " + changed);
        assertEquals(before.stream().map(Drawing::area).toList(), after.stream().map(Drawing::area).toList());
    }

    private static int alpha(Drawing drawing) {
        return drawing.color() >>> 24;
    }

    @Test
    void aNewTrackReplacesTheLastOneGently() throws InterruptedException {
        this.config = STILL.with(look(true, false));
        play(track("first", "one"));
        assertEquals(255, alpha(text(this.player.draw(), "first")), "at once, because there was nothing before");
        play(track("second", "two").duration(100_000));
        List<String> frames = new ArrayList<>();
        for (int i = 0; i <= 8; i++) {
            List<Drawing> drawings = this.player.draw();
            List<Drawing> texts = drawings.stream().filter(drawing -> drawing.kind() == Kind.TEXT).toList();
            frames.add(texts.size() == 1 ? "-" : texts.get(0).text() + " " + alpha(texts.get(0)));
            assertEquals("0:50 / 1:40", texts.get(texts.size() - 1).text(), "the time is right at once");
            assertEquals(255, alpha(texts.get(texts.size() - 1)));
            this.nowMs += 50;
        }
        assertEquals(List.of("first 255", "first 191", "first 128", "first 64", "-", "second 64", "second 128",
                "second 191", "second 255"), frames);
    }

    /** With 30 frames per second a text moves as fast as with 300. */
    @Test
    void theSpeedOnlyDependsOnTheTime() throws InterruptedException {
        this.config = STILL.with(look(true, false));
        play(track(LONG, "artist"));
        for (int frameMs : new int[]{3, 16, 33, 100, 250}) {
            this.nowMs = 1_000_000;
            this.player = new ShownPlayer(this.music, () -> this.config);
            List<Float> way = new ArrayList<>();
            for (int second = 0; second <= 9; second += 3) {
                for (long end = 1_000_000 + second * 1_000; this.nowMs < end; this.nowMs += frameMs) {
                    this.player.draw();
                }
                this.nowMs = 1_000_000 + second * 1_000;
                way.add(text(this.player.draw(), LONG).area().left());
            }
            assertEquals(List.of(27F, 27F - 25, 27F - 100, 27F - 175), way,
                    "two seconds of rest, then 25 units per second, with a frame every " + frameMs + " ms");
            this.player.element.onDestroyElement();
        }
    }

    // --- cover ---

    private static CoverImage image(Color color) {
        return TestImages.image("png", 300, 300, color);
    }

    /** The cover needs a moment longer than the title. An empty place in between would only flicker. */
    @Test
    void theOldCoverStaysUntilTheNextOneIsThere() throws InterruptedException {
        CompletableFuture<CoverImage> blue = new CompletableFuture<>();
        String redTrack = withCover("red").build().track().orElseThrow().key();
        this.players.answerCovers(key -> key.equals(redTrack) ? CompletableFuture.completedFuture(image(Color.RED)) : blue);
        play(withCover("red"));
        ResourceLocation red = texture(awaitCover(Color.RED));

        play(withCover("blue"));
        this.nowMs += 699;
        assertEquals(red, texture(cover(this.player.draw())));
        assertEquals("blue", texts(this.player.draw()).get(0));
        this.nowMs++;
        assertNull(cover(this.player.draw()), "it takes too long");
        assertEquals(1, rectangles(this.player.draw(), COLORS.noCover()).size());
        blue.complete(image(Color.BLUE));
        assertEquals(new Area(2, 2, 24, 24), awaitCover(Color.BLUE).area());
    }

    /** The next track has none, and the player says so. */
    @Test
    void aCoverNeverStaysWithTheWrongTrack() throws InterruptedException {
        this.players.answerCovers(key -> CompletableFuture.completedFuture(image(Color.RED)));
        play(withCover("red"));
        awaitCover(Color.RED);
        play(track("without", "artist"));
        await(() -> this.music.state().cover().isEmpty());
        assertNull(cover(this.player.draw()));
    }

    @Test
    void aNewCoverAppearsGently() throws InterruptedException {
        String redTrack = withCover("red").build().track().orElseThrow().key();
        this.players.answerCovers(key -> CompletableFuture.completedFuture(
                image(key.equals(redTrack) ? Color.RED : Color.BLUE)));
        play(withCover("red"));
        awaitCover(Color.RED);
        this.config = STILL.with(look(true, false));
        assertEquals(255, alpha(cover(this.player.draw())));

        play(withCover("blue"));
        await(() -> this.music.state().cover().isPresent());
        // FancyMenu reads the image in the background. As long as the time stands still, nothing changes.
        await(() -> {
            Drawing shown = cover(this.player.draw());
            this.nowMs++;
            return shown != null && alpha(shown) < 255;
        });
        List<String> frames = new ArrayList<>();
        for (int i = 0; i < 40; i++) {
            Drawing shown = cover(this.player.draw());
            frames.add(shown == null ? "nothing" : (color(texture(shown)).equals(Color.RED) ? "red " : "blue ") + alpha(shown));
            this.nowMs += 11;
        }
        assertEquals("blue 255", frames.get(39));
        assertTrue(frames.indexOf("blue 255") > frames.size() / 2, frames.toString());
        List<Integer> red = frames.stream().filter(frame -> frame.startsWith("red")).map(frame -> number(frame)).toList();
        List<Integer> blue = frames.stream().filter(frame -> frame.startsWith("blue")).map(frame -> number(frame)).toList();
        assertEquals(red.stream().sorted((first, second) -> second - first).toList(), red);
        assertEquals(blue.stream().sorted().toList(), blue);
        assertTrue(red.size() > 10 && blue.size() > 10, frames.toString());
        assertTrue(frames.stream().noneMatch("nothing"::equals), "the note never appears in between: " + frames);
    }

    private static int number(String frame) {
        return Integer.parseInt(frame.substring(frame.indexOf(' ') + 1));
    }

    /** Somebody presses "next" again and again. */
    @Test
    void manyTracksInAShortTime() throws InterruptedException {
        this.config = STILL.with(look(true, true));
        useCard();
        this.players.answerCovers(key -> CompletableFuture.completedFuture(image(new Color(key.hashCode() & 0xFFFFFF))));
        Set<ResourceLocation> covers = new HashSet<>();
        for (int i = 0; i < 25; i++) {
            play(withCover("track " + i));
            for (int frame = 0; frame < 8; frame++) {
                Drawing shown = cover(this.player.draw());
                if (shown != null) {
                    covers.add(texture(shown));
                }
                this.nowMs += 16;
            }
        }
        Color last = new Color(withCover("track 24").build().track().orElseThrow().key().hashCode() & 0xFFFFFF);
        await(() -> {
            this.nowMs += 16;
            Drawing shown = cover(this.player.draw());
            return shown != null && alpha(shown) == 255 && color(texture(shown)).equals(last);
        });
        List<Drawing> drawings = this.player.draw();
        assertEquals(255, alpha(text(drawings, "track 24")));
        covers.remove(texture(cover(drawings)));
        for (int i = 0; i < 70; i++) {
            this.nowMs += 16;
            this.player.draw();
        }
        assertTrue(covers.stream().allMatch(this::isGone), "nobody needs the covers in between any more");
    }

    // --- work in every frame ---

    /** One for the rectangles, one for the cover, one for all short texts and one for every text that moves. */
    @Test
    void aCardOnlyNeedsAFewCommands() throws InterruptedException {
        useCard();
        this.players.answerCovers(key -> CompletableFuture.completedFuture(image(Color.RED)));
        play(withCover("red").positionWithoutTime(50_000));
        awaitCover(Color.RED);
        this.config = STILL.with(look(true, true));
        assertTrue(this.player.draw().size() > 100, "many small rectangles");
        assertEquals(3, this.player.commands);
        play(TestSession.session().track(LONG, LONG, "red").positionWithoutTime(50_000));
        this.player.draw();
        this.nowMs += 500;
        this.player.draw();
        assertEquals(5, this.player.commands);
        assertNotEquals(0, texts(this.player.draw()).size());
    }
}
