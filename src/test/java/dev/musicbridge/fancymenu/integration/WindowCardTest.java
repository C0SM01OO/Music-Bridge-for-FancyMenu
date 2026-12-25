package dev.musicbridge.fancymenu.integration;

import dev.musicbridge.fancymenu.config.BridgeConfig;
import dev.musicbridge.fancymenu.config.CoverMode;
import dev.musicbridge.fancymenu.config.HudCorner;
import dev.musicbridge.fancymenu.config.HudMode;
import dev.musicbridge.fancymenu.config.NoSessionBehavior;
import dev.musicbridge.fancymenu.config.WindowPlace;
import dev.musicbridge.fancymenu.cover.TestImages;
import dev.musicbridge.fancymenu.integration.RealMenu.Size;
import dev.musicbridge.fancymenu.integration.RealWindow.Kind;
import dev.musicbridge.fancymenu.integration.RecordedGraphics.Area;
import dev.musicbridge.fancymenu.integration.RecordedGraphics.Drawing;
import dev.musicbridge.fancymenu.integration.ShownHud.WindowKind;
import dev.musicbridge.fancymenu.player.PlayerColors;
import dev.musicbridge.fancymenu.player.PlayerStyle;
import dev.musicbridge.fancymenu.smtc.FakePlayers;
import dev.musicbridge.fancymenu.smtc.HelperException;
import dev.musicbridge.fancymenu.smtc.PlayerSession.Status;
import dev.musicbridge.fancymenu.smtc.TestLog;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.awt.Color;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The player at the windows of the game, with their real classes and with Forge's events. How it looks between everything
 * else needs a client test.
 */
class WindowCardTest extends PlayerFixture {

    private static final Size FULL_HD = new Size(480, 270, 4);
    private static final int LEFT = 0;
    private static final int RIGHT = 1;
    private static final PlayerColors COLORS = PlayerStyle.NORMAL.colors();
    /** The player above the inventory. */
    private static final Area CARD = new Area(156, 26, 324, 52);
    /** The middle of its three buttons, which end two units before its right edge. */
    private static final int[] BUTTONS = {285, 300, 315};
    private static final int BUTTON_Y = 37;
    /** Its bar goes from 183 to 322. */
    private static final int BAR_Y = 49;

    private ShownHud shown;

    WindowCardTest() {
        super(settings("window", CoverMode.DYNAMIC_TEXTURE).with(BridgeConfig.DEFAULTS.hud().withEnabled(true)));
    }

    @BeforeEach
    void enterTheGame() throws InterruptedException {
        this.game.resize(480, 270, 4);
        this.shown = new ShownHud(this.music, () -> this.config);
        RealWindow.drink(0);
        play(track("title", "artist"));
    }

    private void use(BridgeConfig.Screens screens) {
        this.config = this.config.with(screens);
    }

    private void use(WindowPlace place) {
        use(new BridgeConfig.Screens(true, true, true, true, place));
    }

    private AbstractContainerScreen<?> open(Kind kind) {
        return RealWindow.open(kind, this.game, FULL_HD);
    }

    /** With the mouse far away. */
    private List<Drawing> draw() {
        return this.shown.drawWindow(-1, -1);
    }

    private static Area card(List<Drawing> drawings) {
        List<Area> backgrounds = rectangles(drawings, COLORS.background());
        assertEquals(1, backgrounds.size(), drawings.toString());
        return backgrounds.get(0);
    }

    /** The upper line of the picture on every button. */
    private static List<String> icons(List<Drawing> drawings) {
        List<Area> parts = rectangles(drawings, COLORS.button().icon()).stream()
                .filter(area -> area.top() == BUTTON_Y - 4 && area.bottom() == BUTTON_Y - 3).toList();
        return Arrays.stream(BUTTONS).mapToObj(button -> IntStream.range(button - 4, button + 4)
                .mapToObj(x -> parts.stream().anyMatch(part -> x >= part.left() && x < part.right()) ? "#" : ".")
                .collect(Collectors.joining())).toList();
    }

    /** @return whether the window gets the click and its end */
    private List<Boolean> click(double x, double y, int button) {
        return List.of(this.shown.press(x, y, button), this.shown.release(x, y, button));
    }

    private static final List<Boolean> TAKEN = List.of(false, false);
    private static final List<Boolean> UNTOUCHED = List.of(true, true);

    private void awaitCommands(String... expected) throws InterruptedException {
        await(() -> this.players.commands.equals(List.of(expected)));
    }

    private void assertNoCommands() throws InterruptedException {
        Thread.sleep(50);
        assertEquals(List.of(), this.players.commands);
    }

    // --- where it is ---

    @Test
    void theInventoryHasAPlayerWithButtonsAtItsUpperEdge() {
        open(Kind.INVENTORY);
        List<Drawing> drawings = draw();
        assertEquals(CARD, card(drawings));
        assertTrue(drawings.stream().allMatch(drawing -> CARD.contains(shown(drawing))));
        assertEquals(List.of("title", "artist"), texts(drawings));
        // A line and a triangle, two lines, and a triangle and a line.
        assertEquals(List.of("##.....#", "###..###", "#.....##"), icons(drawings));
        assertTrue(rectangles(drawings, COLORS.bar()).contains(new Area(183, 48, 218, 50)), drawings.toString());
        assertTrue(this.shown.commands <= 4, this.shown.commands + " commands for one frame");
    }

    @ParameterizedTest
    @EnumSource(Kind.class)
    void everyWindowHasItOutsideOfItself(Kind kind) {
        AbstractContainerScreen<?> screen = open(kind);
        Area card = card(draw());
        dev.musicbridge.fancymenu.player.Area window = RealWindow.area(screen);
        assertTrue(card.bottom() <= window.top() + 2 || card.right() <= window.left(), kind + ": " + card);
    }

    @ParameterizedTest
    @CsvSource({"ABOVE, 156, 26", "BELOW, 156, 218", "LEFT, 56, 52", "RIGHT, 328, 52"})
    void theUserChoosesTheEdge(WindowPlace place, int left, int top) {
        use(place);
        open(Kind.CRAFTING);
        Area card = card(draw());
        assertEquals(List.of((float) left, (float) top), List.of(card.left(), card.top()));
    }

    /** Clicks have to move together with it. */
    @Test
    void followsTheWindowWhenTheRecipeBookOpens() throws InterruptedException {
        AbstractContainerScreen<?> screen = open(Kind.INVENTORY);
        draw();
        RealWindow.resize(Kind.INVENTORY, screen, this.game, FULL_HD, true);
        assertEquals(new Area(CARD.left() + 77, CARD.top(), CARD.right() + 77, CARD.bottom()), card(draw()));
        assertEquals(UNTOUCHED, click(BUTTONS[0] - 77, BUTTON_Y, LEFT));
        assertEquals(TAKEN, click(BUTTONS[1] + 77, BUTTON_Y, LEFT));
        awaitCommands("playPause s1");
        RealWindow.resize(Kind.INVENTORY, screen, this.game, FULL_HD, false);
        assertEquals(CARD, card(draw()));
    }

    @Test
    void anotherSizeOfTheScreenMovesItToo() throws InterruptedException {
        AbstractContainerScreen<?> screen = open(Kind.CRAFTING);
        draw();
        for (Size size : List.of(new Size(960, 540, 2), new Size(320, 240, 2), new Size(1920, 1080, 1), FULL_HD)) {
            RealWindow.resize(Kind.CRAFTING, screen, this.game, size, false);
            Area card = card(draw());
            dev.musicbridge.fancymenu.player.Area window = RealWindow.area(screen);
            assertEquals(new Area(window.left() + 4, window.top() - 26, window.right() - 4, window.top()), card);
        }
        assertEquals(TAKEN, click(BUTTONS[2], BUTTON_Y, LEFT));
        awaitCommands("next s1");
    }

    /** It never disappears behind the settings for the corner. */
    @Test
    void theSizeAndTheOpacityCountHereAsWell() {
        this.config = this.config.with(new BridgeConfig.Hud(true, HudMode.ALWAYS, 5, HudCorner.TOP_LEFT, 90, 90, 200, 50));
        open(Kind.INVENTORY);
        List<Drawing> drawings = draw();
        assertEquals(List.of(new Area(72, 0, 408, 52)), rectangles(drawings, 0x40000000));
    }

    /** Then the player appears for a few seconds only while somebody plays. A window without it would be a riddle. */
    @Test
    void alwaysStaysAtAWindow() {
        this.config = this.config.with(new BridgeConfig.Hud(true, HudMode.AFTER_TRACK_CHANGE, 1,
                HudCorner.BOTTOM_RIGHT, 4, 4, 100, 100));
        open(Kind.CHEST);
        for (int i = 0; i < 5; i++) {
            assertNotNull(card(draw()));
            this.nowMs += 60_000;
        }
    }

    // --- when it is there ---

    @ParameterizedTest
    @EnumSource(Kind.class)
    void everyKindOfWindowHasItsOwnSwitch(Kind kind) {
        open(kind);
        assertFalse(draw().isEmpty());
        boolean inventory = kind == Kind.INVENTORY || kind == Kind.CREATIVE;
        boolean crafting = kind == Kind.CRAFTING;
        use(new BridgeConfig.Screens(false, inventory, crafting, !inventory && !crafting, WindowPlace.ABOVE));
        assertFalse(draw().isEmpty(), "the other switches do not matter");
        for (WindowPlace place : WindowPlace.values()) {
            use(new BridgeConfig.Screens(true, !inventory, !crafting, inventory || crafting, place));
            assertEquals(List.of(), draw());
        }
        assertEquals(UNTOUCHED, click(BUTTONS[1], BUTTON_Y, LEFT));
    }

    @Test
    void f1AndF3HideItAtWindowsToo() {
        open(Kind.INVENTORY);
        List<Drawing> usual = draw();
        for (WindowPlace place : List.of(WindowPlace.HUD, WindowPlace.ABOVE)) {
            use(place);
            Minecraft.getInstance().options.hideGui = true;
            assertEquals(List.of(), draw());
            assertEquals(UNTOUCHED, click(BUTTONS[1], BUTTON_Y, LEFT));
            Minecraft.getInstance().options.hideGui = false;
            Minecraft.getInstance().options.renderDebug = true;
            assertEquals(List.of(), draw());
            assertEquals(UNTOUCHED, click(BUTTONS[1], BUTTON_Y, LEFT));
            Minecraft.getInstance().options.renderDebug = false;
        }
        assertEquals(usual, draw());
    }

    @Test
    void withoutMusicThereIsNothingAndClicksBelongToTheWindow() throws InterruptedException {
        open(Kind.INVENTORY);
        draw();
        this.players.answer();
        this.music.refresh();
        await(() -> !this.music.state().hasTrack());
        assertEquals(List.of(), draw());
        for (int button : BUTTONS) {
            assertEquals(UNTOUCHED, click(button, BUTTON_Y, LEFT));
        }
    }

    @Test
    void isOffTogetherWithThePlayerInTheGame() {
        open(Kind.INVENTORY);
        draw();
        this.config = this.config.with(BridgeConfig.DEFAULTS.hud());
        assertEquals(List.of(), draw());
        assertEquals(UNTOUCHED, click(BUTTONS[1], BUTTON_Y, LEFT));
    }

    /** The usual player without buttons, but not as dark as the game behind the window. */
    @Test
    void canStayInItsCorner() {
        List<Drawing> usual = this.shown.draw();
        assertFalse(usual.isEmpty());
        open(Kind.INVENTORY);
        use(WindowPlace.HUD);
        assertEquals(usual, draw());
        assertEquals(UNTOUCHED, click(BUTTONS[1], BUTTON_Y, LEFT));
    }

    @Test
    void menusAndBooksHaveNone() {
        TitleScreen other = new TitleScreen();
        other.width = 480;
        other.height = 270;
        Minecraft.getInstance().screen = other;
        assertEquals(List.of(), draw());
    }

    /** The player never hides an item or its description, except for windows that tell nothing before their end. */
    @Test
    void isDrawnExactlyOnce() {
        open(Kind.CHEST);
        List<Drawing> usual = draw();
        assertTrue(this.shown.isBehindWindow);
        assertEquals(usual, this.shown.drawWindow(-1, -1, WindowKind.OTHER_BACKGROUND));
        assertFalse(this.shown.isBehindWindow);
        assertTrue(this.shown.isBehindItems);
        assertEquals(usual, this.shown.drawWindow(-1, -1, WindowKind.SPECIAL));
        assertFalse(this.shown.isBehindItems);
        assertEquals(usual, draw());
        assertEquals(1, rectangles(usual, COLORS.background()).size());
    }

    /** Mods show questions above a window. Forge draws both, but only the upper one gets clicks. */
    @Test
    void isNotThereBelowAnotherScreen() {
        AbstractContainerScreen<?> below = open(Kind.INVENTORY);
        AbstractContainerScreen<?> above = open(Kind.CHEST);
        this.config = this.config.with(BridgeConfig.DEFAULTS.hud().withEnabled(true));
        assertEquals(List.of(), this.shown.drawBelow(below));
        assertEquals(CARD.left(), card(draw()).left());
        Minecraft.getInstance().screen = new TitleScreen();
        assertEquals(List.of(), this.shown.drawBelow(above));
    }

    // --- chat ---

    @Test
    void theChatMovesItAboveTheInput() {
        List<Drawing> usual = this.shown.draw();
        assertEquals(266, card(usual).bottom());
        ChatScreen chat = new ChatScreen("");
        chat.width = 480;
        chat.height = 270;
        Minecraft.getInstance().screen = chat;
        for (HudCorner corner : List.of(HudCorner.BOTTOM_LEFT, HudCorner.BOTTOM_RIGHT)) {
            this.config = this.config.with(new BridgeConfig.Hud(true, HudMode.ALWAYS, 5, corner, 4, 4, 100, 100));
            // ChatScreen.render fills the line for the input from 256 on. The messages end at 230.
            assertEquals(List.of(230F, 256F), List.of(card(this.shown.draw()).top(), card(this.shown.draw()).bottom()));
        }
        this.config = this.config.with(new BridgeConfig.Hud(true, HudMode.ALWAYS, 5, HudCorner.BOTTOM_RIGHT, 4, 40, 100,
                100));
        assertEquals(230, card(this.shown.draw()).bottom(), "it is already high enough");
        this.config = this.config.with(new BridgeConfig.Hud(true, HudMode.ALWAYS, 5, HudCorner.TOP_RIGHT, 4, 4, 100, 100));
        assertEquals(4, card(this.shown.draw()).top());

        use(new BridgeConfig.Screens(false, true, true, true, WindowPlace.ABOVE));
        assertEquals(List.of(), this.shown.draw());
        Minecraft.getInstance().screen = null;
        assertFalse(this.shown.draw().isEmpty());
    }

    // --- clicks ---

    @Test
    void theButtonsControlThePlayer() throws InterruptedException {
        open(Kind.INVENTORY);
        String[] commands = {"previous s1", "playPause s1", "next s1"};
        for (int i = 0; i < 3; i++) {
            this.players.commands.clear();
            draw();
            assertEquals(TAKEN, click(BUTTONS[i], BUTTON_Y, LEFT));
            awaitCommands(commands[i]);
            assertEquals(i + 1, this.shown.clicks);
            Thread.sleep(270);
        }
    }

    @Test
    void theMiddleIconShowsWhatItDoes() throws InterruptedException {
        open(Kind.INVENTORY);
        play(track("title", "artist").status(Status.PAUSED));
        assertEquals(List.of("##.....#", "##......", "#.....##"), icons(draw()));
    }

    @Test
    void onlyTheButtonUnderTheMouseIsMarked() {
        open(Kind.INVENTORY);
        assertEquals(List.of(), marked(-1, -1));
        for (int button : BUTTONS) {
            assertEquals(List.of(new Area(button - 7, BUTTON_Y - 7, button + 7, BUTTON_Y + 7)), marked(button, BUTTON_Y));
        }
        assertEquals(List.of(), marked(200, 30));
    }

    private List<Area> marked(int mouseX, int mouseY) {
        return rectangles(this.shown.drawWindow(mouseX, mouseY), COLORS.marked().plate()).stream()
                .filter(area -> area.right() - area.left() == 14).toList();
    }

    /** The window would throw away what the mouse holds. */
    @ParameterizedTest
    @ValueSource(ints = {LEFT, RIGHT, 2})
    void aClickOnTheCardNeverReachesTheWindow(int button) throws InterruptedException {
        open(Kind.INVENTORY);
        draw();
        // On the title.
        assertEquals(TAKEN, click(200, 30, button));
        assertNoCommands();
        assertEquals(0, this.shown.clicks);
        if (button != LEFT) {
            assertEquals(TAKEN, click(BUTTONS[1], BUTTON_Y, button));
            assertNoCommands();
        }
    }

    @Test
    void allOtherClicksBelongToTheWindow() throws InterruptedException {
        AbstractContainerScreen<?> screen = open(Kind.LARGE_CHEST);
        Area card = card(draw());
        assertEquals(new Area(156, 0, 324, 26), card);
        dev.musicbridge.fancymenu.player.Area window = RealWindow.area(screen);
        assertEquals(24, window.top(), "two units of the card are behind the window");
        for (int x = 0; x < 480; x += 3) {
            for (int y = 0; y < 270; y++) {
                boolean isOnCard = x >= card.left() && x < card.right() && y < 24;
                assertEquals(isOnCard ? TAKEN : UNTOUCHED, click(x, y, RIGHT), x + ", " + y);
            }
        }
        assertNoCommands();
    }

    /** Somebody drags an item out of the window and lets it go above the player. */
    @Test
    void whatBeganInTheWindowEndsInTheWindow() throws InterruptedException {
        open(Kind.INVENTORY);
        draw();
        assertTrue(this.shown.press(200, 100, LEFT));
        assertTrue(this.shown.drag(BUTTONS[1], BUTTON_Y, LEFT));
        assertTrue(this.shown.release(BUTTONS[1], BUTTON_Y, LEFT));
        assertNoCommands();

        // The other way round, the window must not hear anything.
        assertFalse(this.shown.press(200, 30, LEFT));
        assertFalse(this.shown.drag(200, 100, LEFT));
        assertFalse(this.shown.release(200, 100, LEFT));
        assertTrue(this.shown.release(200, 100, LEFT), "only once");
    }

    @Test
    void everyButtonOfTheMouseIsOnItsOwn() {
        open(Kind.INVENTORY);
        draw();
        assertFalse(this.shown.press(200, 30, LEFT));
        assertTrue(this.shown.press(200, 100, RIGHT));
        assertTrue(this.shown.drag(200, 100, RIGHT));
        assertTrue(this.shown.release(200, 100, RIGHT));
        assertFalse(this.shown.release(200, 100, LEFT));
    }

    /** The mouse is held while the window closes and another one opens. */
    @Test
    void aClickEndsWithItsWindow() {
        open(Kind.INVENTORY);
        draw();
        assertFalse(this.shown.press(200, 30, LEFT));
        open(Kind.CHEST);
        assertTrue(this.shown.drag(200, 30, LEFT));
        assertTrue(this.shown.release(200, 30, LEFT));
        assertTrue(this.shown.press(200, 30, LEFT), "this window has not shown any player yet");

        draw();
        assertFalse(this.shown.press(200, 30, LEFT));
        Minecraft.getInstance().screen = null;
        this.shown.draw();
        open(Kind.CHEST);
        assertTrue(this.shown.release(200, 30, LEFT));
    }

    /** Somebody lets the button go while another program is in front. */
    @Test
    void theEndOfAClickCanBeMissing() {
        open(Kind.INVENTORY);
        draw();
        assertFalse(this.shown.press(200, 30, LEFT));
        assertTrue(this.shown.press(200, 100, LEFT));
        assertTrue(this.shown.drag(210, 100, LEFT));
        assertTrue(this.shown.release(210, 100, LEFT));
    }

    /** Mods like JEI go back to the same window. */
    @Test
    void theSameWindowCanComeBack() {
        AbstractContainerScreen<?> screen = open(Kind.INVENTORY);
        draw();
        assertFalse(this.shown.press(200, 30, LEFT));
        Minecraft.getInstance().screen = null;
        this.shown.draw();
        Minecraft.getInstance().screen = screen;
        assertTrue(this.shown.release(200, 30, LEFT));
        assertEquals(CARD, card(draw()));
    }

    /** The connection to the server ends. The game does not draw anything in the world any more. */
    @Test
    void nothingOfAClosedWindowIsKept() {
        AbstractContainerScreen<?> screen = open(Kind.CHEST);
        draw();
        assertFalse(this.shown.press(200, 40, LEFT));
        this.shown.close(screen);
        assertTrue(this.shown.release(200, 40, LEFT));
        assertEquals(UNTOUCHED, click(200, 40, LEFT));
    }

    @Test
    void whatThePlayerDoesNotAcceptIsGrayAndDoesNothing() throws InterruptedException {
        play(track("other", "artist").controls(true, false, false, true));
        open(Kind.INVENTORY);
        assertEquals(List.of(), marked(BUTTONS[0], BUTTON_Y));
        assertFalse(rectangles(draw(), COLORS.inactive().icon()).isEmpty());
        assertEquals(TAKEN, click(BUTTONS[0], BUTTON_Y, LEFT));
        assertEquals(TAKEN, click(BUTTONS[2], BUTTON_Y, LEFT));
        assertNoCommands();
        assertEquals(0, this.shown.clicks);
    }

    // --- bar ---

    @Test
    void theBarJumpsAndCanBeDragged() throws InterruptedException {
        open(Kind.INVENTORY);
        draw();
        assertFalse(this.shown.press(183 + 139 * 0.5, BAR_Y, LEFT));
        awaitCommands("seek s1 100000");
        assertEquals(1, this.shown.clicks);
        assertEquals(253, barEnd());
        assertFalse(this.shown.drag(1_000, 200, LEFT));
        assertEquals(322, barEnd(), "the mouse can leave the bar");
        await(() -> this.players.commands.contains("seek s1 200000"));
        assertFalse(this.shown.release(1_000, 200, LEFT));
        int sent = this.players.commands.size();
        assertTrue(this.shown.drag(200, BAR_Y, LEFT));
        Thread.sleep(300);
        assertEquals(sent, this.players.commands.size());

        // The click began on the title, so it does not move the bar.
        this.shown.press(200, 30, LEFT);
        this.shown.drag(200, BAR_Y, LEFT);
        this.shown.release(200, BAR_Y, LEFT);
        Thread.sleep(300);
        assertEquals(sent, this.players.commands.size());
    }

    /** The bar must not stay at a place where the music is not. */
    @Test
    void aFailedJumpIsTakenBackAtOnce() throws InterruptedException {
        open(Kind.INVENTORY);
        assertEquals(218, barEnd());
        CompletableFuture<Void> answer = new CompletableFuture<>();
        this.players.answerCommands(() -> answer);
        draw();
        assertFalse(this.shown.press(183 + 139 * 0.5, BAR_Y, LEFT));
        awaitCommands("seek s1 100000");
        assertEquals(253, barEnd(), "nobody knows yet");
        FakePlayers.failed(HelperException.Reason.REJECTED).whenComplete((nothing, problem) ->
                answer.completeExceptionally(problem));
        await(() -> barEnd() == 218);
    }

    /** Somebody moves the bar to its end and still holds it while the next track begins. That one must not be skipped. */
    @Test
    void theBarOfTheNextTrackNeedsANewClick() throws InterruptedException {
        open(Kind.INVENTORY);
        draw();
        this.shown.press(300, BAR_Y, LEFT);
        assertFalse(this.shown.drag(322, BAR_Y, LEFT));
        await(() -> this.players.commands.contains("seek s1 200000"));
        this.players.commands.clear();

        // Even if both have the same duration.
        play(track("next", "artist"));
        draw();
        Thread.sleep(300);
        assertFalse(this.shown.drag(330, BAR_Y, LEFT));
        play(track("title", "artist"));
        draw();
        assertFalse(this.shown.drag(330, BAR_Y, LEFT), "the click still belongs to the card");
        assertFalse(this.shown.release(330, BAR_Y, LEFT));
        assertNoCommands();
        this.shown.press(183, BAR_Y, LEFT);
        awaitCommands("seek s1 0");
    }

    /** Only the last one of many jumps is sent. The others end without an effect, but the bar stays at the last one. */
    @Test
    void theBarStaysAtTheMouseDuringManyJumps() throws InterruptedException {
        open(Kind.INVENTORY);
        draw();
        this.shown.press(200, BAR_Y, LEFT);
        for (int x = 201; x <= 300; x++) {
            this.shown.drag(x, BAR_Y, LEFT);
        }
        Thread.sleep(50);
        assertEquals(300, barEnd());
        await(() -> this.players.commands.size() == 2);
        assertEquals(300, barEnd());
    }

    /** The game only knows one of them as the button that drags. */
    @Test
    void onlyTheLeftButtonDragsTheBar() throws InterruptedException {
        open(Kind.INVENTORY);
        draw();
        this.shown.press(200, BAR_Y, LEFT);
        await(() -> this.players.commands.size() == 1);
        this.shown.press(200, BAR_Y, RIGHT);
        // After this time, the next jump would be sent at once.
        Thread.sleep(300);
        assertFalse(this.shown.drag(300, BAR_Y, RIGHT));
        Thread.sleep(50);
        assertEquals(1, this.players.commands.size());
    }

    @Test
    void theBarUnderTheMouseHasAMark() {
        open(Kind.INVENTORY);
        List<Drawing> usual = draw();
        assertEquals(usual, this.shown.drawWindow(200, 30));
        for (int y : new int[] {46, BAR_Y, 51}) {
            assertFalse(usual.equals(this.shown.drawWindow(200, y)), "at " + y);
        }
        // At a large chest, a part of the card is behind the window. The bar must not react there.
        open(Kind.LARGE_CHEST);
        usual = draw();
        assertFalse(usual.equals(this.shown.drawWindow(200, 23)));
        assertEquals(usual, this.shown.drawWindow(200, 24));
    }

    private float barEnd() {
        return rectangles(draw(), COLORS.bar()).stream().filter(area -> area.top() == 48).findFirst().orElseThrow().right();
    }

    /** Whoever holds the mouse at the end of the music must not cause a problem. */
    @Test
    void theMusicCanEndWhileSomebodyDrags() throws InterruptedException {
        open(Kind.INVENTORY);
        draw();
        this.shown.press(200, BAR_Y, LEFT);
        this.players.answer();
        this.music.refresh();
        await(() -> !this.music.state().hasTrack());
        assertEquals(List.of(), draw());
        assertFalse(this.shown.drag(250, BAR_Y, LEFT));
        assertFalse(this.shown.release(250, BAR_Y, LEFT));
    }

    @Test
    void aLockedBarSaysSoAndDoesNotPretendToWork() throws Exception {
        AbstractContainerScreen<?> screen = open(Kind.INVENTORY);
        this.shown.drawWindow(250, BAR_Y);
        assertNull(tooltip(screen), "nothing to explain");

        play(track("other", "artist").controls(true, true, true, false));
        List<Drawing> drawings = this.shown.drawWindow(250, BAR_Y);
        assertEquals("This app does not allow jumping to another position.", tooltip(screen));
        assertEquals(List.of(), rectangles(drawings, COLORS.bar()).stream().filter(area -> area.top() >= 48).toList());
        assertTrue(rectangles(drawings, COLORS.text()).contains(new Area(183, 49, 218, 50)), drawings.toString());
        assertEquals(TAKEN, click(250, BAR_Y, LEFT));
        assertNoCommands();
        assertEquals(0, this.shown.clicks);
        assertEquals(drawings, this.shown.drawWindow(250, BAR_Y), "the bar has not moved");
    }

    /** The app is closed. It would be wrong to blame it. */
    @Test
    void theLastTrackHasNoTooltip() throws Exception {
        this.config = this.config.with(new BridgeConfig.Behavior(true, false, true, NoSessionBehavior.KEEP_LAST_TRACK, 3000));
        AbstractContainerScreen<?> screen = open(Kind.INVENTORY);
        this.players.answer();
        this.music.refresh();
        await(() -> !this.music.state().controls().playPause());
        assertFalse(this.shown.drawWindow(250, BAR_Y).isEmpty());
        assertNull(tooltip(screen));
        assertEquals(TAKEN, click(250, BAR_Y, LEFT));
        assertNoCommands();
    }

    private static String tooltip(Screen screen) throws ReflectiveOperationException {
        Field field = Screen.class.getDeclaredField("deferredTooltipRendering");
        field.setAccessible(true);
        Object tooltip = field.get(screen);
        if (tooltip == null) {
            return null;
        }
        field.set(screen, null);
        Method lines = tooltip.getClass().getDeclaredMethod("tooltip");
        lines.setAccessible(true);
        @SuppressWarnings("unchecked")
        List<FormattedCharSequence> texts = (List<FormattedCharSequence>) lines.invoke(tooltip);
        return text(texts);
    }

    // --- the rest ---

    @Test
    void noTextureStaysAfterTheWindow() throws Exception {
        this.players.answerCovers(key -> CompletableFuture.completedFuture(TestImages.image("png", 300, 300, Color.RED)));
        play(withCover("a"));
        open(Kind.INVENTORY);
        await(() -> cover(draw()) != null);
        ResourceLocation texture = texture(cover(draw()));
        this.nowMs += 5_000;
        assertEquals(texture, texture(cover(draw())), "it is still needed");

        use(new BridgeConfig.Screens(true, false, true, true, WindowPlace.ABOVE));
        this.nowMs += 1_100;
        draw();
        assertTrue(isGone(texture));
    }

    /** Without this, the game would close with an error. */
    @Test
    void aProblemIsReportedOnceAndTheWindowStillWorks() {
        open(Kind.INVENTORY);
        draw();
        BridgeConfig usual = this.config;
        boolean[] isBroken = {true};
        this.shown = new ShownHud(this.music, () -> this.config, new CoverTextures() {
            @Override
            void removeUnused() {
                if (isBroken[0]) {
                    throw new IllegalStateException("secret title");
                }
            }
        });
        open(Kind.INVENTORY);
        try (TestLog log = new TestLog(MusicHud.class)) {
            draw();
            assertEquals(List.of(), draw());
            assertEquals(1, log.messages.size());
            assertFalse(log.messages.get(0).contains("secret"), log.messages.get(0));
        }
        assertEquals(UNTOUCHED, click(BUTTONS[1], BUTTON_Y, LEFT));

        // Turning it off and on again helps.
        isBroken[0] = false;
        this.config = usual.with(BridgeConfig.DEFAULTS.hud());
        draw();
        this.config = usual;
        assertEquals(CARD, card(draw()));
    }
}
