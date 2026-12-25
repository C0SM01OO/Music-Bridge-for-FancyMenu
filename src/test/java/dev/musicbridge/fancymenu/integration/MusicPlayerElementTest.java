package dev.musicbridge.fancymenu.integration;

import de.keksuccino.fancymenu.customization.element.anchor.ElementAnchorPoints;
import dev.musicbridge.fancymenu.config.BridgeConfig;
import dev.musicbridge.fancymenu.config.CoverMode;
import dev.musicbridge.fancymenu.config.MissingMetadataBehavior;
import dev.musicbridge.fancymenu.cover.TestImages;
import dev.musicbridge.fancymenu.integration.RecordedGraphics.Area;
import dev.musicbridge.fancymenu.integration.RecordedGraphics.Drawing;
import dev.musicbridge.fancymenu.integration.RecordedGraphics.Kind;
import dev.musicbridge.fancymenu.player.PlayerStyle;
import dev.musicbridge.fancymenu.smtc.FakePlayers;
import dev.musicbridge.fancymenu.smtc.HelperException;
import dev.musicbridge.fancymenu.smtc.HelperStatus;
import dev.musicbridge.fancymenu.smtc.PlayerSession.Status;
import dev.musicbridge.fancymenu.smtc.TestLog;
import dev.musicbridge.fancymenu.smtc.TestSession;
import net.minecraft.client.InputType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.navigation.FocusNavigationEvent;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

import java.awt.Color;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The music player as FancyMenu draws it, but with a list instead of a window. */
class MusicPlayerElementTest extends PlayerFixture {

    private static final BridgeConfig DEFAULTS = withCovers(CoverMode.PNG_FILE);
    private static final String HELP = "Start a song in Apple Music, Spotify or a browser";
    private static final int BACKGROUND = 0x80000000;
    private static final int WHITE = 0xFFFFFFFF;
    private static final int SHADE = 0x40FFFFFF;
    private static final Area EVERYTHING = new Area(0, 0, 220, 26);

    MusicPlayerElementTest() {
        super(DEFAULTS);
    }

    private static BridgeConfig withCovers(CoverMode mode) {
        return settings("element", mode);
    }

    /** The first text of the player. */
    private String title() {
        return texts(this.player.draw()).get(0);
    }

    // --- what it shows ---

    @Test
    void showsTheTrack() throws InterruptedException {
        play(track("title", "artist"));
        List<Drawing> drawings = this.player.draw();
        assertEquals(List.of("title", "artist", "0:50 / 3:20"), texts(drawings));
        assertEquals(List.of(EVERYTHING), rectangles(drawings, BACKGROUND));
        // 191 units for 200 seconds.
        assertEquals(new Area(27, 20, 218, 26), area(bar()));
        assertTrue(rectangles(drawings, SHADE).contains(new Area(75, 22, 218, 24)));
        assertTrue(rectangles(drawings, WHITE).contains(new Area(27, 22, 75, 24)));
        assertEquals(List.of(new Area(174, 4, 188, 18), new Area(189, 4, 203, 18), new Area(204, 4, 218, 18)),
                List.of(area(control(0)), area(control(1)), area(control(2))));
        assertEquals(List.of(true, true, true, true), visible());
        assertTrue(control(0).active && control(1).active && control(2).active);
    }

    @Test
    void saysThatThereIsNoMusic() {
        List<Drawing> drawings = this.player.draw();
        assertEquals("No music", texts(drawings).get(0));
        assertTrue(HELP.startsWith(texts(drawings).get(1).replace("...", "")), "and what to do: " + texts(drawings));
        assertEquals(2, texts(drawings).size());
        assertEquals(List.of(true, true, true, false), visible());
        assertFalse(control(0).active || control(1).active || control(2).active);
        assertEquals(List.of(), rectangles(drawings, WHITE), "gray buttons and no progress");
    }

    /** The music could be playing, only the mod does not know it. */
    @Test
    void saysWhyItCannotShowAnything() throws InterruptedException {
        this.players.broken = true;
        this.music.start();
        await(() -> this.music.helperStatus().state() == HelperStatus.State.FAILED);
        this.player.at(ElementAnchorPoints.TOP_LEFT, 0, 0, 440, 26);
        assertEquals(List.of("No connection", "See Mods > FancyMenu Music Bridge > Config"),
                texts(this.player.draw()));
        this.players.broken = false;
        this.nowMs += 250;
        assertEquals(List.of("No music", HELP), texts(this.player.draw()));

        BridgeConfig.Behavior on = DEFAULTS.behavior();
        this.config = DEFAULTS.with(new BridgeConfig.Behavior(false, on.diagnosticLogging(), on.autoRefresh(),
                on.noSession(), on.helperTimeoutMs()));
        List<String> off = List.of("The mod is off", "Turn it on in Mods > FancyMenu Music Bridge > Config");
        assertEquals(off, texts(this.player.draw()));
        this.players.broken = true;
        this.nowMs += 250;
        assertEquals(off, texts(this.player.draw()));
    }

    /** Radio stations have no end, and some players report no position. */
    @Test
    void showsOnlyWhatIsKnown() throws InterruptedException {
        play(track("title", "").withoutDuration());
        assertEquals(List.of("title", "0:50"), texts(this.player.draw()));
        assertFalse(bar().visible);

        play(TestSession.session().track("other", "", "").thumbnail(false));
        assertEquals(List.of("other"), texts(this.player.draw()));
        assertFalse(bar().visible);

        play(TestSession.session().track("third", "artist", "").thumbnail(false));
        assertEquals(List.of("third", "artist"), texts(this.player.draw()));
    }

    @Test
    void theSettingsDecideWhatReplacesMissingTexts() throws InterruptedException {
        this.config = withFallbacks("Nothing", MissingMetadataBehavior.USE_FALLBACK);
        assertEquals(List.of("Nothing", "Nobody"), texts(this.player.draw()));
        this.config = withFallbacks("Nothing", MissingMetadataBehavior.LEAVE_EMPTY);
        assertEquals(List.of("Nothing", "Nobody"), texts(this.player.draw()), "there is no player at all");

        this.players.answer(TestSession.session().withoutMetadata().build());
        this.music.start();
        await(() -> this.music.state().sessionId().isPresent());
        assertEquals(List.of("Spotify"), texts(this.player.draw()));
        this.config = withFallbacks("Nothing", MissingMetadataBehavior.USE_FALLBACK);
        assertEquals(List.of("Nothing", "Nobody"), texts(this.player.draw()));
        this.config = DEFAULTS;
        assertEquals(List.of("Spotify"), texts(this.player.draw()), "better than nothing");
    }

    private static BridgeConfig withFallbacks(String title, MissingMetadataBehavior missing) {
        return DEFAULTS.with(new BridgeConfig.Display(title, "Nobody", "", missing, true, true, 250));
    }

    /** Titles come from the internet. */
    @Test
    void titlesHaveNoSpecialMeaning() throws InterruptedException {
        String title = "\u00a7k{\"placeholder\":\"fmmb_artist\"} &c %s {\"text\":\"x\"}";
        play(track(title, "\u00a7cartist"));
        this.player.at(ElementAnchorPoints.TOP_LEFT, 0, 0, 440, 26);
        assertEquals(List.of(title.substring(1), "cartist", "0:50 / 3:20"), texts(this.player.draw()));
    }

    @Test
    void theIconOfTheMiddleButtonShowsWhatItDoes() throws InterruptedException {
        play(track("title", "artist"));
        Area pause = new Area(192, 7, 195, 8);
        assertTrue(rectangles(this.player.draw(), WHITE).containsAll(List.of(pause, new Area(197, 7, 200, 8))));
        play(track("title", "artist").status(Status.PAUSED));
        List<Area> icons = rectangles(this.player.draw(), WHITE);
        assertFalse(icons.contains(pause));
        assertTrue(icons.contains(new Area(192, 7, 194, 8)));
    }

    @Test
    void theLogTellsWhyNothingHappens() throws InterruptedException {
        play(track("title", "artist"));
        this.player.draw();
        this.players.answerCommands(() -> FakePlayers.failed(HelperException.Reason.REJECTED));
        try (TestLog log = new TestLog(CommandLog.class)) {
            ((AbstractButton) control(2)).onPress();
            await(() -> log.messages.size() == 1);
            Thread.sleep(300);
            bar().onClick(100, 23);
            await(() -> log.messages.size() == 2);
            assertEquals(List.of("The action fmmb_next_track had no effect: REJECTED",
                    "The action fmmb_seek had no effect: REJECTED"), log.messages);
        }
    }

    /** Apple Music often accepts neither the previous track nor another position. */
    @Test
    void whatThePlayerDoesNotAcceptIsGray() throws InterruptedException {
        play(track("title", "artist").controls(true, false, false, false));
        List<Drawing> drawings = new ArrayList<>();
        this.player.draw(drawings::add, 100, 23);
        assertEquals(List.of(false, true, false, false),
                List.of(control(0).active, control(1).active, control(2).active, bar().active));
        assertEquals(List.of(true, true, true, true), visible());
        assertEquals(Set.of(0, 2), rectangles(drawings, 0xFF606060).stream().map(gray -> IntStream.range(0, 3)
                .filter(button -> area(control(button)).contains(gray)).findFirst().orElseThrow())
                .collect(Collectors.toSet()));
        // The progress is still there, but only as a thin line in another colour.
        assertEquals(List.of(), rectangles(drawings, WHITE).stream().filter(white -> white.top() >= 22).toList());
        assertTrue(rectangles(drawings, 0xFFC0C0C0).contains(new Area(27, 23, 75, 24)), drawings.toString());
        assertEquals("This app does not allow jumping to another position.",
                text(Objects.requireNonNull(bar().getTooltip()).toCharSequence(Minecraft.getInstance())));

        // This app is closed. It would be wrong to blame it.
        play(track("last", "artist").controls(false, false, false, false));
        this.player.draw();
        assertFalse(bar().active);
        assertNull(bar().getTooltip());

        play(track("other", "artist").controls(false, true, true, true));
        this.player.draw();
        assertEquals(List.of(true, false, true, true),
                List.of(control(0).active, control(1).active, control(2).active, bar().active));
        assertNull(bar().getTooltip());
    }

    // --- options ---

    @Test
    void everyPartCanBeHidden() throws InterruptedException {
        play(track("title", "artist"));
        MusicPlayerElement element = this.player.element;
        element.options.showTime.set(false);
        assertEquals(List.of("title", "artist"), texts(this.player.draw()));
        element.options.showButtons.set(false);
        List<Drawing> drawings = this.player.draw();
        assertEquals(List.of(false, false, false, true), visible());
        assertEquals(1, rectangles(drawings, WHITE).size(), "only the progress");
        element.options.showProgress.set(false);
        assertEquals(List.of(), rectangles(this.player.draw(), WHITE));
        assertFalse(bar().visible);
        // The rest stays in the middle.
        assertEquals(27, this.player.draw().stream().filter(drawing -> drawing.text().equals("title")).findAny()
                .orElseThrow().area().left());
        element.options.showCover.set(false);
        assertEquals(List.of(new Area(2, 4, 2 + new GameFont().width("title"), 13)), this.player.draw().stream()
                .filter(drawing -> drawing.text().equals("title")).map(Drawing::area).toList());
        element.options.background.set("#FF000000");
        assertEquals(List.of("title", "artist"), texts(this.player.draw()));
        assertEquals(2, this.player.draw().size(), "nothing is behind the texts");
    }

    @Test
    void canDisappearWithoutMusic() throws InterruptedException {
        this.player.draw();
        this.player.element.options.hideWithoutMusic.set(true);
        assertEquals(List.of(), this.player.draw());
        assertEquals(List.of(false, false, false, false), visible(), "nobody can click on it");

        play(track("title", "artist"));
        assertEquals(List.of("title", "artist", "0:50 / 3:20"), texts(this.player.draw()));
        assertEquals(List.of(true, true, true, true), visible());
    }

    /** Otherwise nobody could move it or change it back. */
    @Test
    void isAlwaysVisibleInTheEditor() {
        this.player.element.options.hideWithoutMusic.set(true);
        this.game.openEditor();
        assertEquals("No music", title());
        assertFalse(this.player.element.supportsRotation() || this.player.element.supportsTilting());
    }

    /** FancyMenu lets elements appear and disappear slowly. */
    @Test
    void everythingFadesTogether() throws InterruptedException {
        play(track("title", "artist"));
        MusicPlayerElement element = this.player.element;
        List<Drawing> full = this.player.draw();
        for (float opacity : new float[]{0.5F, 0.02F, 0.01F, 0}) {
            element.opacity = opacity;
            List<Drawing> faded = new ArrayList<>();
            element.renderTick_Head();
            element.render(RecordedGraphics.create(faded::add), -1, -1, 0);
            // Minecraft shows texts with less than 4 of 255 as if they were opaque.
            assertEquals(opacity < 0.0157F ? 0 : full.size(), faded.size());
            for (int i = 0; i < faded.size(); i++) {
                assertEquals(Math.round((full.get(i).color() >>> 24) * opacity), faded.get(i).color() >>> 24);
                assertEquals(full.get(i).color() & 0xFFFFFF, faded.get(i).color() & 0xFFFFFF);
            }
            assertEquals(!faded.isEmpty(), control(0).visible);
        }
    }

    // --- size ---

    @ParameterizedTest
    @CsvSource({"220, 26, 2", "220, 26, 1", "300, 52, 3", "221, 27, 1.5", "1000, 26, 2", "150, 26, 2", "110, 26, 2",
            "71, 26, 2", "70, 26, 2", "30, 26, 2", "25, 26, 2", "10, 26, 2", "220, 200, 2", "220, 9, 2", "5, 5, 4",
            "1, 1, 1", "0, 26, 2", "220, 0, 2"})
    void nothingLeavesTheElement(int width, int height, double guiScale) throws InterruptedException {
        this.game.resize(1920, 1010, guiScale);
        this.player.at(ElementAnchorPoints.TOP_LEFT, 30, 40, width, height);
        Area element = new Area(30 - 0.01F, 40 - 0.01F, 30 + width + 0.01F, 40 + height + 0.01F);
        for (int state = 0; state < 3; state++) {
            if (state > 0) {
                play(track("a very long title that never fits into the element".repeat(state), "a rather long artist")
                        .duration(36_000_000));
            }
            for (int options = 0; options < 16; options++) {
                this.player.element.options.showCover.set((options & 1) == 0);
                this.player.element.options.showButtons.set((options & 2) == 0);
                this.player.element.options.showProgress.set((options & 4) == 0);
                this.player.element.options.showTime.set((options & 8) == 0);
                for (Drawing drawing : this.player.draw()) {
                    assertTrue(element.contains(shown(drawing)), drawing.toString());
                    assertTrue(drawing.clip() == null || drawing.clip().left() < drawing.clip().right(), "" + drawing);
                    assertTrue(drawing.area().left() < drawing.area().right() || drawing.text().isEmpty(), "" + drawing);
                }
                for (int i = 0; i < 4; i++) {
                    Area control = area(control(i));
                    assertTrue(!control(i).visible || new Area(29.5F, 39.5F, 30.5F + width, 40.5F + height)
                            .contains(control), "" + control);
                }
            }
        }
    }

    @Test
    void longTextsMoveBetweenTheOtherParts() throws InterruptedException {
        this.config = DEFAULTS.with(new BridgeConfig.Look(PlayerStyle.NORMAL, true, false));
        play(track("a very long title that never fits into the element", "a rather long artist"));
        List<Float> starts = new ArrayList<>();
        for (this.nowMs = 0; this.nowMs < 200_000; this.nowMs += 100) {
            List<Drawing> texts = this.player.draw().stream().filter(drawing -> drawing.kind() == Kind.TEXT).toList();
            Drawing title = texts.get(0);
            assertTrue(title.area().left() <= 27 && title.area().right() >= 170 && title.area().top() == 2, title.toString());
            starts.add(title.area().left());
            // With space for the accents of capital letters.
            assertEquals(new Area(27, -1, 171, 12), title.clip());
            float time = texts.get(2).area().left();
            assertNull(texts.get(2).clip());
            assertTrue(shown(texts.get(1)).right() <= time - 3, "the artist and the time do not touch");
        }
        assertEquals(27, starts.stream().max(Float::compare).orElseThrow(), "the beginning can be read");
        float end = starts.stream().min(Float::compare).orElseThrow();
        assertEquals(171, end + new GameFont().width("a very long title that never fits into the element"), 1, "the end too");
    }

    // --- controls ---

    @Test
    void theButtonsControlThePlayer() throws InterruptedException {
        play(track("title", "artist"));
        this.player.draw();
        List<String> expected = List.of("previous s1", "playPause s1", "next s1");
        for (int i = 0; i < 3; i++) {
            ((AbstractButton) control(i)).onPress();
            int commands = i + 1;
            await(() -> this.players.commands.size() == commands);
            assertEquals(expected.get(i), this.players.commands.get(i));
            Thread.sleep(300);
        }
        assertEquals(List.of("Music: Previous Track", "Music: Play / Pause", "Music: Next Track"),
                List.of(control(0).getMessage().getString(), control(1).getMessage().getString(),
                        control(2).getMessage().getString()));
    }

    @Test
    void onlyTheButtonUnderTheMouseIsMarked() throws InterruptedException {
        play(track("title", "artist"));
        this.player.element.options.showCover.set(false);
        this.player.element.options.showProgress.set(false);
        assertEquals(List.of(), rectangles(this.player.draw(), SHADE));
        List<Drawing> drawings = new ArrayList<>();
        this.player.draw(drawings::add, 195, 10);
        assertEquals(List.of(area(control(1))), rectangles(drawings, SHADE));

        // After a click the button has the focus, but the mouse is already somewhere else.
        control(0).setFocused(true);
        assertEquals(List.of(), rectangles(this.player.draw(), SHADE));
        this.game.lastInput(InputType.KEYBOARD_TAB);
        assertEquals(List.of(area(control(0))), rectangles(this.player.draw(), SHADE));
    }

    @Test
    void aButtonWithoutEffectIsNeverMarked() {
        this.player.element.options.showCover.set(false);
        List<Drawing> drawings = new ArrayList<>();
        this.player.draw(drawings::add, 195, 10);
        assertTrue(area(control(1)).contains(new Area(195, 10, 195, 10)));
        assertEquals(List.of(), rectangles(drawings, SHADE));
    }

    @Test
    void theBarGrowsUnderTheMouse() throws InterruptedException {
        play(track("title", "artist"));
        List<Drawing> drawings = new ArrayList<>();
        this.player.draw(drawings::add, 100, 21);
        assertTrue(rectangles(drawings, SHADE).contains(new Area(75, 22, 218, 25)));
        assertTrue(rectangles(drawings, WHITE).contains(new Area(27, 22, 75, 25)));
    }

    /** The keyboard comes to the buttons of the menu first and can also use the ones of the player. */
    @Test
    void theKeyboardFindsTheButtonsButNotTheBar() throws InterruptedException {
        play(track("title", "artist"));
        this.player.draw();
        FocusNavigationEvent tab = new FocusNavigationEvent.TabNavigation(true);
        for (int i = 0; i < 3; i++) {
            assertEquals(1, control(i).getTabOrderGroup());
            assertEquals(control(i), Objects.requireNonNull(control(i).nextFocusPath(tab)).component());
        }
        assertNull(bar().nextFocusPath(tab));
    }

    @Test
    void theBarJumpsToAnotherPosition() throws InterruptedException {
        play(track("title", "artist"));
        this.player.draw();
        bar().onClick(27 + 191 * 0.75, 23);
        await(() -> this.players.commands.equals(List.of("seek s1 150000")));

        // The player still reports the old position.
        assertProgress("2:30 / 3:20", 143);
        this.nowMs += 999;
        assertProgress("2:30 / 3:20", 143);
        this.nowMs += 1;
        assertProgress("0:50 / 3:20", 48);
    }

    private void assertProgress(String time, int units) {
        List<Drawing> drawings = this.player.draw();
        assertEquals(time, texts(drawings).get(2));
        assertTrue(rectangles(drawings, WHITE).contains(new Area(27, 22, 27 + units, 24)));
    }

    /** The mouse can leave the bar while it is being dragged. */
    @Test
    void draggingStopsAtTheEnds() throws InterruptedException {
        play(track("title", "artist"));
        this.player.draw();
        bar().onClick(100, 23);
        bar().mouseDragged(5_000, 0, 0, 1, 0);
        assertProgress("3:20 / 3:20", 191);
        await(() -> this.players.commands.contains("seek s1 200000"));
        bar().mouseDragged(-5, 0, 0, 1, 0);
        assertEquals("0:00 / 3:20", texts(this.player.draw()).get(2));
        await(() -> this.players.commands.contains("seek s1 0"));
    }

    /** Somebody still holds the bar while the next track begins, or while the app stops accepting this. */
    @Test
    void draggingStopsWithTheTrack() throws InterruptedException {
        play(track("title", "artist"));
        this.player.draw();
        bar().onClick(218, 23);
        await(() -> this.players.commands.equals(List.of("seek s1 200000")));
        Thread.sleep(300);
        play(track("next", "artist").positionWithoutTime(1_000));
        this.player.draw();
        this.nowMs += 1_000;
        bar().mouseDragged(218, 23, 0, 1, 0);
        assertEquals("0:01 / 3:20", texts(this.player.draw()).get(2));

        bar().onClick(27, 23);
        await(() -> this.players.commands.size() == 2);
        this.players.answer(track("next", "artist").positionWithoutTime(1_000).controls(true, true, true, false).build());
        this.music.refresh();
        await(() -> !this.music.state().controls().seek());
        this.player.draw();
        this.nowMs += 1_000;
        Thread.sleep(300);
        bar().mouseDragged(218, 23, 0, 1, 0);
        assertEquals("0:01 / 3:20", texts(this.player.draw()).get(2));
        assertEquals(2, this.players.commands.size());
    }

    @Test
    void aJumpDoesNotCountForTheNextTrack() throws InterruptedException {
        play(track("title", "artist"));
        this.player.draw();
        bar().onClick(218, 23);
        play(track("next", "artist").duration(100_000).positionWithoutTime(1_000));
        assertEquals("0:01 / 1:40", texts(this.player.draw()).get(2));
    }

    /** Between two frames the track can end. */
    @Test
    void aClickAfterTheEndOfTheMusicDoesNothing() throws InterruptedException {
        play(track("title", "artist"));
        this.player.draw();
        this.players.answer();
        this.music.refresh();
        await(() -> this.music.state().sessionId().isEmpty());
        this.player.draw();
        bar().onClick(100, 23);
        assertEquals("No music", title());
        assertEquals(List.of(), this.players.commands);
    }

    // --- cover ---

    @ParameterizedTest
    @EnumSource(CoverMode.class)
    void theCoverHasExactlyTheSizeOnTheScreen(CoverMode mode) throws InterruptedException {
        this.config = withCovers(mode);
        String redTrack = withCover("red").build().track().orElseThrow().key();
        this.players.answerCovers(key -> CompletableFuture.completedFuture(TestImages.image("png", 300, 300,
                key.equals(redTrack) ? Color.RED : Color.BLUE)));
        play(withCover("red"));
        ResourceLocation red = awaitCover(44, Color.RED);
        assertEquals(red, awaitCover(44, Color.RED), "not again in every frame");

        play(withCover("blue"));
        ResourceLocation blue = awaitCover(44, Color.BLUE);
        assertIsSoonGone(red);
        this.game.resize(480, 252, 4);
        ResourceLocation large = awaitCover(88, Color.BLUE);
        assertIsSoonGone(blue);

        // Less than one pixel.
        this.game.resize(960, 505, 0.25);
        this.player.at(ElementAnchorPoints.TOP_LEFT, 0, 0, 1, 1);
        assertIsSoonGone(large);
        this.game.resize(480, 252, 4);
        this.player.at(ElementAnchorPoints.TOP_LEFT, 0, 0, 220, 26);
        large = awaitCover(88, Color.BLUE);
        List<Drawing> faded = new ArrayList<>();
        this.player.element.opacity = 0.5F;
        RecordedGraphics graphics = RecordedGraphics.create(faded::add);
        this.player.element.render(graphics, -1, -1, 0);
        graphics.assertNothingIsLeft();
        assertEquals(List.of(0x80000000), faded.stream().filter(drawing -> drawing.kind() == Kind.TEXTURE)
                .map(Drawing::color).toList());
        this.player.element.opacity = 1;

        play(track("third", "artist"));
        await(() -> this.music.state().cover().isEmpty());
        assertTrue(this.player.draw().stream().noneMatch(drawing -> drawing.kind() == Kind.TEXTURE));
        assertIsSoonGone(large);

        play(withCover("red"));
        ResourceLocation last = awaitCover(88, Color.RED);
        this.player.element.onDestroyElement();
        assertTrue(isGone(last));
    }

    /** The cover could be needed again in the next frame. */
    private void assertIsSoonGone(ResourceLocation texture) {
        this.nowMs += 999;
        this.player.draw();
        assertFalse(isGone(texture));
        this.nowMs++;
        this.player.draw();
        assertTrue(isGone(texture));
    }

    /**
     * Undo and redo in the layout editor create all elements again. Nobody tells the old ones that they are gone, so their
     * covers used to stay in the memory of the graphics card until the game ended.
     */
    @Test
    void playersThatVanishWithoutAWordLeaveNoCoverBehind() throws InterruptedException {
        this.players.answerCovers(key -> CompletableFuture.completedFuture(TestImages.image("png", 300, 300, Color.RED)));
        MusicPlayerElementBuilder builder = ShownPlayer.builder(this.music, () -> this.config);
        play(withCover("red"));
        Set<ResourceLocation> covers = new HashSet<>();
        MusicPlayerElement last = null;
        for (int step = 0; step < 20; step++) {
            last = builder.buildDefaultInstance();
            this.player = new ShownPlayer(last).at(ElementAnchorPoints.TOP_LEFT, 0, 0,
                    220 * (step + 1), 26 * (step + 1));
            covers.add(awaitCover(44 * (step + 1), Color.RED));
            this.nowMs += 700;
        }
        assertEquals(20, covers.size());
        this.player.draw();
        assertTrue(covers.stream().filter(cover -> !isGone(cover)).count() <= 3, "only those of the last moment");

        Objects.requireNonNull(last).onDestroyElement();
        assertTrue(covers.stream().allMatch(this::isGone));
        awaitCover(880, Color.RED);
    }

    /** Several players show the same music. */
    @Test
    void aPlayerThatEndsDoesNotTakeTheCoverOfAnotherOne() throws InterruptedException {
        this.players.answerCovers(key -> CompletableFuture.completedFuture(TestImages.image("png", 300, 300, Color.RED)));
        MusicPlayerElementBuilder builder = ShownPlayer.builder(this.music, () -> this.config);
        ShownPlayer other = new ShownPlayer(builder.buildDefaultInstance()).at(ElementAnchorPoints.TOP_LEFT, 0, 50, 220, 26);
        this.player = new ShownPlayer(builder.buildDefaultInstance()).at(ElementAnchorPoints.TOP_LEFT, 0, 0, 220, 26);
        play(withCover("red"));
        ResourceLocation cover = awaitCover(44, Color.RED);
        assertTrue(other.draw().stream().anyMatch(drawing -> drawing.text().equals(cover.toString())), "the same texture");
        other.element.onDestroyElement();
        awaitCover(44, Color.RED);
    }

    // --- work in every frame ---

    /** One for all rectangles, one for the cover and one for all texts. It used to be one for each: about 50. */
    @Test
    void aFrameOnlyNeedsAFewCommands() throws InterruptedException {
        this.players.answerCovers(key -> CompletableFuture.completedFuture(TestImages.image("png", 300, 300, Color.RED)));
        play(withCover("red").positionWithoutTime(50_000));
        awaitCover(44, Color.RED);
        assertTrue(this.player.draw().size() > 30, "many small rectangles");
        assertEquals(3, this.player.commands);

        // Texts that move are cut off on their own.
        play(track("a very long title that never fits into the element", "a rather long artist that does not fit"));
        this.player.draw();
        assertEquals(2, this.player.commands);
        this.config = DEFAULTS.with(new BridgeConfig.Look(PlayerStyle.NORMAL, true, false));
        this.player.draw();
        assertEquals(4, this.player.commands);
    }
}
