package dev.musicbridge.fancymenu.service;

import dev.musicbridge.fancymenu.config.BridgeConfig;
import dev.musicbridge.fancymenu.config.CoverMode;
import dev.musicbridge.fancymenu.cover.CoverStore;
import dev.musicbridge.fancymenu.cover.MemoryCovers;
import dev.musicbridge.fancymenu.cover.TestImages;
import dev.musicbridge.fancymenu.model.MusicSource;
import dev.musicbridge.fancymenu.model.MusicState;
import dev.musicbridge.fancymenu.model.RepeatMode;
import dev.musicbridge.fancymenu.service.PlayerTracker.Moment;
import dev.musicbridge.fancymenu.smtc.CoverImage;
import dev.musicbridge.fancymenu.smtc.FakePlayers;
import dev.musicbridge.fancymenu.smtc.HelperException.Reason;
import dev.musicbridge.fancymenu.smtc.HelperStatus.State;
import dev.musicbridge.fancymenu.smtc.PlayerAction;
import dev.musicbridge.fancymenu.smtc.PlayerConnection;
import dev.musicbridge.fancymenu.smtc.PlayerSession;
import dev.musicbridge.fancymenu.smtc.PlayerSession.Status;
import dev.musicbridge.fancymenu.smtc.TestLog;
import dev.musicbridge.fancymenu.smtc.TestSession;
import dev.musicbridge.fancymenu.smtc.TestThreads;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.awt.Color;
import java.io.IOException;
import java.lang.reflect.Field;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

import static dev.musicbridge.fancymenu.smtc.FakePlayers.APPLE;
import static dev.musicbridge.fancymenu.smtc.FakePlayers.SPOTIFY;
import static dev.musicbridge.fancymenu.smtc.FakePlayers.session;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The service without any process. Time only passes when a test says so. */
class MusicServiceTest {

    private static final Instant START = Instant.parse("2026-12-22T00:00:00Z");
    private static final PlayerSession PLAYING = session("s1", APPLE, Status.PLAYING, "first");
    private static final PlayerSession PAUSED = session("s2", SPOTIFY, Status.PAUSED, "second");

    private final AtomicLong nowMs = new AtomicLong(1_000_000);
    private final List<FakePlayers> connections = new CopyOnWriteArrayList<>();
    private volatile BridgeConfig config = TestConfigs.FAST;
    private volatile Supplier<FakePlayers> next = () -> new FakePlayers().answer(PLAYING, PAUSED);

    private final List<MemoryCovers> stores = new CopyOnWriteArrayList<>();
    private volatile Supplier<CoverStore> nextStore = this::openStore;

    /** When the settings were read, by the real clock. Every update does so once. */
    private final List<Long> updates = Collections.synchronizedList(new ArrayList<>());

    private final MusicService service = new MusicService(() -> {
        this.updates.add(System.nanoTime());
        return this.config;
    }, this::connect, settings -> this.nextStore.get(),
            () -> new Moment(this.nowMs.get(), START.plusMillis(this.nowMs.get())));

    private CoverStore openStore() {
        MemoryCovers store = new MemoryCovers("store" + (this.stores.size() + 1), this.config.covers());
        this.stores.add(store);
        return store;
    }

    private PlayerConnection connect() {
        FakePlayers players = this.next.get();
        this.connections.add(players);
        return players;
    }

    @AfterEach
    void nothingIsLeft() throws Exception {
        this.service.closeAndWait(Duration.ofSeconds(5));
        TestThreads.assertNoneLeft();
        this.stores.forEach(store -> assertEquals(Map.of(), store.covers));
    }

    private static void await(BooleanSupplier condition) throws InterruptedException {
        long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (!condition.getAsBoolean()) {
            assertTrue(System.nanoTime() < end, "this never happened");
            Thread.sleep(5);
        }
    }

    /** Long enough for several updates. For tests that something does not happen. */
    private static void waitForSomeUpdates() throws InterruptedException {
        Thread.sleep(160);
    }

    private static <T> T get(CompletableFuture<T> future) throws Exception {
        return future.get(5, TimeUnit.SECONDS);
    }

    private FakePlayers startAndAwaitTrack() throws InterruptedException {
        this.service.start();
        await(() -> this.service.state().hasTrack());
        return this.connections.get(0);
    }

    private String title() {
        return this.service.state().title().orElse("");
    }

    // --- reading ---

    @Test
    void nothingHappensBeforeTheStart() throws Exception {
        waitForSomeUpdates();
        assertEquals(List.of(), this.connections);
        assertFalse(this.service.state().hasTrack());
        assertEquals(State.IDLE, this.service.helperStatus().state());
        assertEquals(CommandResult.UNAVAILABLE, get(this.service.control(PlayerAction.NEXT)));
    }

    @Test
    void showsThePlayerThatPlays() throws Exception {
        startAndAwaitTrack();
        MusicState state = this.service.state();
        assertEquals("first", state.title().orElseThrow());
        assertEquals(APPLE, state.sourceId().orElseThrow());
        assertTrue(state.isPlaying());
        assertEquals(State.RUNNING, this.service.helperStatus().state());
    }

    @Test
    void readsOncePerInterval() throws Exception {
        FakePlayers players = startAndAwaitTrack();
        waitForSomeUpdates();
        assertEquals(1, players.reads.get(), "no time has passed");

        for (int expected = 2; expected <= 4; expected++) {
            int reads = expected;
            this.nowMs.addAndGet(250);
            await(() -> players.reads.get() == reads);
        }
        this.nowMs.addAndGet(249);
        waitForSomeUpdates();
        assertEquals(4, players.reads.get());
    }

    @Test
    void anotherStartChangesNothing() throws Exception {
        FakePlayers players = startAndAwaitTrack();
        this.service.start();
        this.service.start();
        waitForSomeUpdates();
        assertEquals(1, this.connections.size());
        assertEquals(1, players.reads.get());
    }

    /** A slow player must neither stop the game nor lead to a queue of requests. */
    @Test
    void slowAnswerIsWaitedForWithoutBlocking() throws Exception {
        CompletableFuture<List<PlayerSession>> answer = new CompletableFuture<>();
        this.next = () -> new FakePlayers().answer(() -> answer);
        this.service.start();
        await(() -> this.connections.size() == 1 && this.connections.get(0).reads.get() == 1);

        this.nowMs.addAndGet(5_000);
        this.service.refresh();
        waitForSomeUpdates();
        assertEquals(1, this.connections.get(0).reads.get());
        assertFalse(this.service.state().hasTrack());

        answer.complete(List.of(PLAYING));
        await(() -> title().equals("first"));
    }

    @Test
    void failedReadsAreRepeatedAndTheStateSurvivesAShortGap() throws Exception {
        FakePlayers players = startAndAwaitTrack();
        players.answer(() -> FakePlayers.failed(Reason.CONNECTION_LOST));
        this.nowMs.addAndGet(250);
        await(() -> players.reads.get() == 2);
        // The gap begins when the failure is processed, which is a moment after the request.
        waitForSomeUpdates();
        this.nowMs.addAndGet(PlayerTracker.MAX_GAP_MS - 1);
        await(() -> players.reads.get() == 3);
        waitForSomeUpdates();
        assertEquals("first", title());

        this.nowMs.addAndGet(1);
        await(() -> !this.service.state().hasTrack());

        players.answer(PAUSED);
        this.nowMs.addAndGet(250);
        await(() -> title().equals("second"));
    }

    @Test
    void withoutAutomaticRefreshOnlyRequestsLeadToReads() throws Exception {
        this.config = TestConfigs.behaving(true, false);
        this.service.start();
        await(() -> this.connections.size() == 1);
        FakePlayers players = this.connections.get(0);
        this.nowMs.addAndGet(60_000);
        waitForSomeUpdates();
        assertEquals(0, players.reads.get());

        this.service.refresh();
        await(() -> this.service.state().hasTrack());
        assertEquals(1, players.reads.get());
        assertEquals(1, players.retries.get(), "also restarts a helper that was given up");
    }

    // --- on and off ---

    @Test
    void doesNothingWhileTurnedOff() throws Exception {
        this.config = TestConfigs.behaving(false, true);
        this.service.start();
        this.service.refresh();
        waitForSomeUpdates();
        assertEquals(List.of(), this.connections);
        assertEquals(CommandResult.UNAVAILABLE, get(this.service.control(PlayerAction.PLAY)));
        assertFalse(get(this.service.selectNext()));
    }

    @Test
    void canBeTurnedOffAndOnWhileRunning() throws Exception {
        FakePlayers first = startAndAwaitTrack();
        CompletableFuture<List<PlayerSession>> late = new CompletableFuture<>();
        first.answer(() -> late);
        this.nowMs.addAndGet(250);
        await(() -> first.reads.get() == 2);

        this.config = TestConfigs.behaving(false, true);
        await(() -> first.closed);
        await(() -> !this.service.state().hasTrack());

        this.next = () -> new FakePlayers().answer(PAUSED);
        this.config = TestConfigs.FAST;
        await(() -> title().equals("second"));
        assertEquals(2, this.connections.size());

        late.complete(List.of(PLAYING));
        waitForSomeUpdates();
        assertEquals("second", title(), "the answer of the closed connection is ignored");
    }

    /** Only the lower limit is checked. A busy computer can always take longer. */
    @Test
    void theSettingsDecideHowOftenValuesChange() throws Exception {
        this.config = TestConfigs.updatingEvery(300);
        this.service.start();
        await(() -> this.updates.size() >= 3);
        for (int i = 1; i < 3; i++) {
            long pauseMs = TimeUnit.NANOSECONDS.toMillis(this.updates.get(i) - this.updates.get(i - 1));
            assertTrue(pauseMs >= 299, pauseMs + " ms");
        }
    }

    @Test
    void theLogOnlyContainsDetailsOnRequestAndNeverWhatIsPlayed() throws Exception {
        this.config = TestConfigs.logging(false);
        try (TestLog log = new TestLog(MusicService.class)) {
            startAndAwaitTrack();
            waitForSomeUpdates();
            assertEquals(List.of(), log.messages);
            this.config = TestConfigs.logging(true);
            await(() -> !log.messages.isEmpty());
            waitForSomeUpdates();
            // Another line appears when something changes, for example the state of the cover.
            for (String message : log.messages) {
                assertTrue(message.startsWith("Player: status PLAYING, source " + APPLE + ", track known, cover "), message);
                assertFalse(message.contains("first") || message.contains("artist") || message.contains("album"), message);
            }
            assertEquals(Set.copyOf(log.messages).size(), log.messages.size(), "nothing appears twice");
        }
    }

    // --- commands ---

    @Test
    void commandsGoToTheShownPlayer() throws Exception {
        FakePlayers players = startAndAwaitTrack();
        for (PlayerAction action : PlayerAction.values()) {
            this.nowMs.addAndGet(MusicService.MIN_COMMAND_INTERVAL_MS);
            assertEquals(CommandResult.ACCEPTED, get(this.service.control(action)));
        }
        this.nowMs.addAndGet(MusicService.MIN_COMMAND_INTERVAL_MS);
        assertEquals(CommandResult.ACCEPTED, get(this.service.seek(Duration.ofSeconds(90))));
        assertEquals(List.of("play s1", "pause s1", "playPause s1", "next s1", "previous s1", "seek s1 90000"),
                players.commands);
    }

    @Test
    void repeatedClicksAreIgnored() throws Exception {
        FakePlayers players = startAndAwaitTrack();
        assertEquals(CommandResult.ACCEPTED, get(this.service.control(PlayerAction.NEXT)));
        assertEquals(CommandResult.RATE_LIMITED, get(this.service.control(PlayerAction.NEXT)));
        this.nowMs.addAndGet(MusicService.MIN_COMMAND_INTERVAL_MS - 1);
        assertEquals(CommandResult.RATE_LIMITED, get(this.service.control(PlayerAction.NEXT)));
        this.nowMs.addAndGet(1);
        assertEquals(CommandResult.ACCEPTED, get(this.service.control(PlayerAction.NEXT)));
        assertEquals(List.of("next s1", "next s1"), players.commands);
    }

    @Test
    void thePlayerIsReadSoonAfterACommand() throws Exception {
        this.config = TestConfigs.behaving(true, false);
        this.service.start();
        this.service.refresh();
        await(() -> this.service.state().hasTrack());
        FakePlayers players = this.connections.get(0);
        get(this.service.control(PlayerAction.PAUSE));
        waitForSomeUpdates();
        assertEquals(1, players.reads.get(), "too early, the player has not reacted yet");

        this.nowMs.addAndGet(MusicService.READ_AFTER_COMMAND_MS);
        await(() -> players.reads.get() == 2);
    }

    @ParameterizedTest
    @CsvSource({"NO_SESSION,NO_PLAYER", "UNSUPPORTED,UNSUPPORTED", "REJECTED,REJECTED", "PLAYER_TIMEOUT,NO_ANSWER",
            "NO_ANSWER,NO_ANSWER", "CONNECTION_LOST,NO_ANSWER", "OVERLOADED,UNAVAILABLE", "NOT_RUNNING,UNAVAILABLE",
            "BLOCKED,UNAVAILABLE", "UNSUPPORTED_SYSTEM,UNAVAILABLE", "SMTC_UNAVAILABLE,UNAVAILABLE"})
    void failedCommandsAreExplained(Reason reason, CommandResult expected) throws Exception {
        startAndAwaitTrack().answerCommands(() -> FakePlayers.failed(reason));
        assertEquals(expected, get(this.service.control(PlayerAction.NEXT)));
        assertEquals(1, this.connections.get(0).commands.size(), "nothing is sent twice");
    }

    @Test
    void commandsNeedAPlayer() throws Exception {
        this.next = FakePlayers::new;
        this.service.start();
        await(() -> this.connections.size() == 1 && this.connections.get(0).reads.get() == 1);
        assertEquals(CommandResult.NO_PLAYER, get(this.service.control(PlayerAction.PLAY)));
        assertEquals(CommandResult.NO_PLAYER, get(this.service.seek(Duration.ZERO)));
        assertEquals(CommandResult.NO_PLAYER, get(this.service.toggleShuffle()));
        assertEquals(CommandResult.NO_PLAYER, get(this.service.nextRepeatMode()));
        assertThrows(IllegalArgumentException.class, () -> this.service.seek(Duration.ofMillis(-1)));
        assertEquals(List.of(), this.connections.get(0).commands);
    }

    private void click(Supplier<CompletableFuture<CommandResult>> button) throws Exception {
        this.nowMs.addAndGet(MusicService.MIN_COMMAND_INTERVAL_MS);
        assertEquals(CommandResult.ACCEPTED, get(button.get()));
    }

    /** The player reports a change some time later. Until then every click builds on the one before. */
    @Test
    void shuffleIsTurnedOnAndOff() throws Exception {
        this.next = () -> new FakePlayers().answer(TestSession.session().modes(true, RepeatMode.OFF).build());
        FakePlayers players = startAndAwaitTrack();
        click(this.service::toggleShuffle);
        assertEquals(CommandResult.RATE_LIMITED, get(this.service.toggleShuffle()));
        click(this.service::toggleShuffle);
        click(this.service::toggleShuffle);
        assertEquals(List.of("shuffle s1 false", "shuffle s1 true", "shuffle s1 false"), players.commands);

        // The player did not do what it was asked for, or somebody has changed it there.
        this.nowMs.addAndGet(MusicService.MODE_LIFETIME_MS);
        click(this.service::toggleShuffle);
        assertEquals("shuffle s1 false", players.commands.get(3));
    }

    @Test
    void repeatGoesThroughAllModes() throws Exception {
        this.next = () -> new FakePlayers().answer(TestSession.session().modes(false, RepeatMode.TRACK).build());
        FakePlayers players = startAndAwaitTrack();
        for (int i = 0; i < 4; i++) {
            click(this.service::nextRepeatMode);
        }
        assertEquals(List.of("repeat s1 OFF", "repeat s1 LIST", "repeat s1 TRACK", "repeat s1 OFF"), players.commands);

        this.nowMs.addAndGet(MusicService.MODE_LIFETIME_MS);
        click(this.service::nextRepeatMode);
        assertEquals("repeat s1 OFF", players.commands.get(4));
    }

    /** Otherwise the second click would ask for what the player does anyway. */
    @Test
    void afterAFailureTheNextClickAsksForTheSameAgain() throws Exception {
        FakePlayers players = startAndAwaitTrack();
        players.answerCommands(() -> FakePlayers.failed(Reason.REJECTED));
        for (int i = 0; i < 2; i++) {
            this.nowMs.addAndGet(MusicService.MIN_COMMAND_INTERVAL_MS);
            assertEquals(CommandResult.REJECTED, get(this.service.toggleShuffle()));
            this.nowMs.addAndGet(MusicService.MIN_COMMAND_INTERVAL_MS);
            assertEquals(CommandResult.REJECTED, get(this.service.nextRepeatMode()));
        }
        assertEquals(List.of("shuffle s1 true", "repeat s1 LIST", "shuffle s1 true", "repeat s1 LIST"),
                players.commands);
    }

    @Test
    void anUnknownModeCountsAsOff() throws Exception {
        FakePlayers players = startAndAwaitTrack();
        click(this.service::toggleShuffle);
        click(this.service::nextRepeatMode);
        assertEquals(List.of("shuffle s1 true", "repeat s1 LIST"), players.commands);
    }

    @Test
    void everyPlayerHasItsOwnModes() throws Exception {
        PlayerSession first = TestSession.session().of(APPLE).modes(false, RepeatMode.OFF).build();
        PlayerSession second = TestSession.session().of(SPOTIFY).ref(1, "s2").modes(false, RepeatMode.OFF).build();
        this.next = () -> new FakePlayers().answer(first, second);
        FakePlayers players = startAndAwaitTrack();
        click(this.service::toggleShuffle);
        click(this.service::nextRepeatMode);
        assertTrue(get(this.service.select(MusicSource.SPOTIFY)));
        click(this.service::toggleShuffle);
        click(this.service::nextRepeatMode);
        assertEquals(List.of("shuffle s1 true", "repeat s1 LIST", "shuffle s2 true", "repeat s2 LIST"),
                players.commands);
    }

    /** A slider asks for a new position with every movement of the mouse. */
    @Test
    void theNewestOfManyJumpsCounts() throws Exception {
        FakePlayers players = startAndAwaitTrack();
        CompletableFuture<CommandResult> first = this.service.seek(Duration.ofSeconds(10));
        CompletableFuture<CommandResult> second = this.service.seek(Duration.ofSeconds(20));
        CompletableFuture<CommandResult> third = this.service.seek(Duration.ofSeconds(30));
        assertEquals(CommandResult.ACCEPTED, get(first));
        assertEquals(CommandResult.RATE_LIMITED, get(second));
        waitForSomeUpdates();
        assertFalse(third.isDone());
        assertEquals(CommandResult.RATE_LIMITED, get(this.service.control(PlayerAction.PAUSE)));

        this.nowMs.addAndGet(MusicService.MIN_COMMAND_INTERVAL_MS);
        assertEquals(CommandResult.ACCEPTED, get(third));
        assertEquals(List.of("seek s1 10000", "seek s1 30000"), players.commands);
    }

    /** Pressing "10 seconds forwards" three times means 30 seconds, no matter how fast the player reacts. */
    @Test
    void relativeJumpsAddUp() throws Exception {
        this.next = () -> new FakePlayers().answer(TestSession.session().positionWithoutTime(1_000).build());
        FakePlayers players = startAndAwaitTrack();
        assertEquals(CommandResult.ACCEPTED, get(this.service.seekBy(Duration.ofSeconds(10))));
        this.nowMs.addAndGet(MusicService.MIN_COMMAND_INTERVAL_MS);
        assertEquals(CommandResult.ACCEPTED, get(this.service.seekBy(Duration.ofSeconds(10))));
        CompletableFuture<CommandResult> third = this.service.seekBy(Duration.ofSeconds(10));
        this.nowMs.addAndGet(MusicService.MIN_COMMAND_INTERVAL_MS);
        assertEquals(CommandResult.ACCEPTED, get(third));
        assertEquals(List.of("seek s1 11000", "seek s1 21000", "seek s1 31000"), players.commands);

        // Some time later the player has reported where it really is.
        players.answer(TestSession.session().positionWithoutTime(60_000).build());
        this.nowMs.addAndGet(MusicService.JUMP_LIFETIME_MS);
        await(() -> this.service.state().position().equals(Optional.of(Duration.ofSeconds(60))));
        assertEquals(CommandResult.ACCEPTED, get(this.service.seekBy(Duration.ofSeconds(-10))));
        assertEquals("seek s1 50000", players.commands.get(3));
    }

    @Test
    void jumpsStayInsideTheTrack() throws Exception {
        PlayerSession endless = TestSession.session().withoutDuration().positionWithoutTime(5_000).build();
        FakePlayers players = startAndAwaitTrack();
        for (Runnable jump : List.<Runnable>of(() -> this.service.seekBy(Duration.ofSeconds(-100)),
                () -> this.service.seekBy(Duration.ofSeconds(500)), () -> this.service.seek(Duration.ofSeconds(500)))) {
            int sent = players.commands.size();
            jump.run();
            await(() -> players.commands.size() == sent + 1);
            this.nowMs.addAndGet(10_000);
        }
        assertEquals(List.of("seek s1 0", "seek s1 200000", "seek s1 200000"), players.commands);

        players.answer(endless);
        await(() -> title().equals("title"));
        assertEquals(CommandResult.ACCEPTED, get(this.service.seek(Duration.ofSeconds(500))));
        assertEquals("seek s1 500000", players.commands.get(3));
    }

    @Test
    void aRelativeJumpNeedsAPosition() throws Exception {
        this.next = () -> new FakePlayers().answer(TestSession.session().build());
        FakePlayers players = startAndAwaitTrack();
        assertEquals(Optional.empty(), this.service.state().position());
        assertEquals(CommandResult.UNSUPPORTED, get(this.service.seekBy(Duration.ofSeconds(10))));
        assertEquals(CommandResult.ACCEPTED, get(this.service.seek(Duration.ofSeconds(10))));
        assertEquals(List.of("seek s1 10000"), players.commands);
    }

    @Test
    void aWaitingJumpBelongsToItsTrack() throws Exception {
        FakePlayers players = startAndAwaitTrack();
        get(this.service.control(PlayerAction.NEXT));
        CompletableFuture<CommandResult> jump = this.service.seek(Duration.ofSeconds(100));
        waitForSomeUpdates();
        players.answer(session("s1", APPLE, Status.PLAYING, "next"));
        this.service.refresh();
        await(() -> title().equals("next"));
        this.nowMs.addAndGet(MusicService.MIN_COMMAND_INTERVAL_MS);
        assertEquals(CommandResult.NO_PLAYER, get(jump));
        assertEquals(List.of("next s1"), players.commands);
    }

    @Test
    void waitingJumpsAlwaysEnd() throws Exception {
        FakePlayers players = startAndAwaitTrack();
        get(this.service.control(PlayerAction.PLAY));
        CompletableFuture<CommandResult> turnedOff = this.service.seek(Duration.ofSeconds(1));
        this.config = TestConfigs.behaving(false, true);
        assertEquals(CommandResult.UNAVAILABLE, get(turnedOff));

        this.config = TestConfigs.FAST;
        this.nowMs.addAndGet(MusicService.MIN_COMMAND_INTERVAL_MS);
        await(() -> this.service.state().hasTrack());
        this.connections.get(1).answerCommands(() -> {
            throw new IllegalStateException("test");
        });
        assertEquals(CommandResult.UNAVAILABLE, get(this.service.control(PlayerAction.PLAY)));
        CompletableFuture<CommandResult> failing = this.service.seek(Duration.ofSeconds(2));
        this.nowMs.addAndGet(MusicService.MIN_COMMAND_INTERVAL_MS);
        assertEquals(CommandResult.UNAVAILABLE, get(failing));

        CompletableFuture<CommandResult> closed = this.service.seek(Duration.ofSeconds(3));
        assertFalse(get(this.service.select(MusicSource.BROWSER)), "comes after the jump");
        this.service.close();
        assertEquals(CommandResult.UNAVAILABLE, get(closed));
        assertEquals(List.of("play s1"), players.commands);
        assertEquals(List.of("play s1", "seek s1 2000"), this.connections.get(1).commands);
    }

    @Test
    void theUserCanChooseThePlayer() throws Exception {
        FakePlayers players = startAndAwaitTrack();
        assertTrue(get(this.service.selectNext()));
        await(() -> title().equals("second"));
        assertEquals(CommandResult.ACCEPTED, get(this.service.control(PlayerAction.PLAY)));
        assertEquals(List.of("play s2"), players.commands);

        assertTrue(get(this.service.select(MusicSource.APPLE_MUSIC)));
        await(() -> title().equals("first"));
        assertFalse(get(this.service.select(MusicSource.BROWSER)));

        assertTrue(get(this.service.select(MusicSource.SPOTIFY)));
        await(() -> title().equals("second"));
        assertTrue(get(this.service.selectAutomatically()));
        await(() -> title().equals("first"));
    }

    // --- covers ---

    /** The first track is red, all others are blue. */
    private static CompletableFuture<CoverImage> cover(String trackKey) {
        return CompletableFuture.completedFuture(TestImages.image("png", 8, 8, color(trackKey.substring(4))));
    }

    private static Color color(String title) {
        return title.equals("first") ? Color.RED : Color.BLUE;
    }

    private static FakePlayers playersWithCovers(PlayerSession... sessions) {
        return new FakePlayers().answer(sessions).answerCovers(MusicServiceTest::cover);
    }

    private void awaitCover() throws InterruptedException {
        await(() -> this.service.state().cover().isPresent());
    }

    private Color shownColor() {
        return this.stores.get(this.stores.size() - 1).colorOf(this.service.state().cover().orElseThrow());
    }

    @Test
    void theCoverBelongsToTheTrack() throws Exception {
        assertEquals("", this.service.noCover());
        this.next = () -> playersWithCovers(PLAYING, PAUSED);
        FakePlayers players = startAndAwaitTrack();
        awaitCover();
        assertEquals("first", title());
        assertEquals(Color.RED, shownColor());
        assertEquals("store1/none", this.service.noCover());
        assertEquals(List.of("key-first"), players.covers);

        this.service.selectNext();
        await(() -> title().equals("second") && this.service.state().cover().isPresent());
        // Both tracks belong to the same album, so the first cover may be visible for a moment.
        await(() -> shownColor().equals(Color.BLUE));
        assertEquals(List.of("key-first", "key-second"), players.covers);
    }

    /** Title and cover are always published together, so they must fit at any time. */
    @Test
    void titleAndCoverAlwaysFit() throws Exception {
        PlayerSession first = TestSession.session().track("first", "a", "A").build();
        PlayerSession other = TestSession.session().track("other", "b", "B").build();
        this.next = () -> new FakePlayers().answer(first).answerCovers(
                key -> cover(key.equals(first.track().orElseThrow().key()) ? "key-first" : "key-other"));
        FakePlayers players = startAndAwaitTrack();
        int withCover = 0;
        for (int i = 0; i < 500; i++) {
            if (i % 50 == 0) {
                players.answer(i % 100 == 0 ? first : other);
            }
            this.nowMs.addAndGet(50);
            Thread.sleep(1);
            MusicState state = this.service.state();
            Optional<String> source = state.cover();
            if (source.isPresent()) {
                withCover++;
                assertEquals(color(state.title().orElseThrow()), this.stores.get(0).colorOf(source.get()));
            }
        }
        assertTrue(withCover > 50, "only " + withCover + " times");
    }

    @Test
    void aSlowCoverDelaysNothingElse() throws Exception {
        CompletableFuture<CoverImage> answer = new CompletableFuture<>();
        this.next = () -> new FakePlayers().answer(PLAYING).answerCovers(key -> answer);
        FakePlayers players = startAndAwaitTrack();
        await(() -> players.covers.size() == 1);
        this.nowMs.addAndGet(250);
        await(() -> players.reads.get() == 2);
        assertEquals(CommandResult.ACCEPTED, get(this.service.control(PlayerAction.PAUSE)));
        assertEquals(Optional.empty(), this.service.state().cover());
        assertTrue(this.service.state().coverAvailable());

        answer.complete(TestImages.image("png", 8, 8, Color.RED));
        awaitCover();
    }

    @Test
    void refreshReadsTheCoverAgain() throws Exception {
        this.next = () -> new FakePlayers().answer(PLAYING);
        FakePlayers players = startAndAwaitTrack();
        for (int i = 0; i < 10; i++) {
            this.nowMs.addAndGet(10_000);
            waitForSomeUpdates();
        }
        int attempts = players.covers.size();
        assertTrue(attempts > 1 && attempts < 10, attempts + " attempts");
        assertEquals(Optional.empty(), this.service.state().cover());

        players.answerCovers(MusicServiceTest::cover);
        this.service.refresh();
        awaitCover();
    }

    @Test
    void turningOffRemovesTheCovers() throws Exception {
        this.next = () -> playersWithCovers(PLAYING);
        startAndAwaitTrack();
        awaitCover();
        this.config = TestConfigs.behaving(false, true);
        await(() -> this.stores.get(0).covers.isEmpty());
        assertEquals(Optional.empty(), this.service.state().cover());

        this.config = TestConfigs.FAST;
        awaitCover();
        assertEquals(2, this.stores.size());

        this.config = TestConfigs.with(new BridgeConfig.Covers(false, CoverMode.PNG_FILE, "covers", 256, 2048, 4096, 32));
        await(() -> this.service.state().cover().isEmpty());
        assertTrue(this.service.state().hasTrack());
        await(() -> this.stores.get(1).covers.isEmpty());
    }

    @Test
    void theLastTrackKeepsItsCover() throws Exception {
        this.config = TestConfigs.keepingTheLastTrack();
        this.next = () -> playersWithCovers(PLAYING);
        FakePlayers players = startAndAwaitTrack();
        awaitCover();
        players.answer();
        this.nowMs.addAndGet(250);
        await(() -> !this.service.state().isPlaying());
        waitForSomeUpdates();
        assertEquals("first", title());
        assertEquals(Color.RED, shownColor());

        this.config = TestConfigs.FAST;
        await(() -> !this.service.state().hasTrack());
        assertEquals(Optional.empty(), this.service.state().cover());
    }

    @Test
    void problemsWithCoversDoNotAffectTheTexts() throws Exception {
        List<Supplier<CoverStore>> broken = List.of(() -> {
            throw new IllegalStateException("test");
        }, () -> {
            throw new NoClassDefFoundError("test");
        }, BrokenCovers::new);
        this.next = () -> playersWithCovers(PLAYING);
        this.service.start();
        for (Supplier<CoverStore> store : broken) {
            this.nextStore = store;
            this.config = TestConfigs.FAST;
            await(() -> title().equals("first"));
            FakePlayers players = this.connections.get(this.connections.size() - 1);
            int before = this.updates.size();
            // Would take too long if every update waited as long as after other problems.
            await(() -> this.updates.size() >= before + 8);
            players.answer(PAUSED);
            this.nowMs.addAndGet(20_000);
            await(() -> title().equals("second"));
            assertEquals(Optional.empty(), this.service.state().cover());
            assertEquals(CommandResult.ACCEPTED, get(this.service.control(PlayerAction.PLAY)));

            this.config = TestConfigs.behaving(false, true);
            await(() -> !this.service.state().hasTrack());
        }
    }

    /** For example because another version of FancyMenu works differently. */
    private static final class BrokenCovers implements CoverStore {

        @Override
        public String add(String hash, byte[] png) throws IOException {
            return "source";
        }

        @Override
        public boolean contains(String source) {
            throw new NoSuchMethodError("test");
        }

        @Override
        public void remove(String source) {
            throw new NoSuchMethodError("test");
        }

        @Override
        public void clear() {
            throw new NoSuchMethodError("test");
        }

        @Override
        public String none() {
            return "none";
        }
    }

    // --- problems ---

    @Test
    void goesOnAfterUnexpectedErrors() throws Exception {
        this.next = () -> {
            throw new NoClassDefFoundError("test");
        };
        this.service.start();
        waitForSomeUpdates();
        assertFalse(this.service.state().hasTrack());

        this.next = () -> new FakePlayers().answer(PLAYING);
        await(() -> this.service.state().hasTrack());

        FakePlayers players = this.connections.get(0);
        players.answerCommands(() -> {
            throw new IllegalStateException("test");
        });
        assertEquals(CommandResult.UNAVAILABLE, get(this.service.control(PlayerAction.NEXT)));

        players.answer(() -> {
            throw new StackOverflowError("test");
        });
        this.nowMs.addAndGet(250);
        await(() -> players.reads.get() == 2);
        waitForSomeUpdates();
        players.answer(PAUSED);
        this.nowMs.addAndGet(10_000);
        await(() -> title().equals("second"));
    }

    // --- closing ---

    @Test
    void closingEndsEverything() throws Exception {
        FakePlayers players = startAndAwaitTrack();
        this.service.closeAndWait(Duration.ofSeconds(5));
        assertTrue(players.closed);
        assertTrue(players.waited.compareTo(Duration.ofSeconds(3)) > 0, "the rest of the time is for the connection");
        TestThreads.assertNoneLeft();
        assertFalse(this.service.state().hasTrack());

        this.service.close();
        this.service.start();
        this.service.refresh();
        assertEquals(CommandResult.UNAVAILABLE, get(this.service.control(PlayerAction.NEXT)));
        assertFalse(get(this.service.selectNext()));
        waitForSomeUpdates();
        assertEquals(1, this.connections.size());
        assertEquals(List.of(), players.commands);
        assertFalse(this.service.state().hasTrack());
        TestThreads.assertNoneLeft();
    }

    @Test
    void closingBeforeTheStartIsFine() throws Exception {
        this.service.closeAndWait(Duration.ofSeconds(5));
        this.service.start();
        waitForSomeUpdates();
        assertEquals(List.of(), this.connections);
        assertEquals(State.CLOSED, this.service.helperStatus().state());
    }

    /** The game can end while the connection is being created. */
    @Test
    void closingWhileConnectingClosesTheNewConnection() throws Exception {
        CountDownLatch connecting = new CountDownLatch(1);
        CountDownLatch goOn = new CountDownLatch(1);
        this.next = () -> {
            connecting.countDown();
            try {
                assertTrue(goOn.await(5, TimeUnit.SECONDS));
            } catch (InterruptedException exception) {
                throw new IllegalStateException(exception);
            }
            return new FakePlayers().answer(PLAYING);
        };
        this.service.start();
        assertTrue(connecting.await(5, TimeUnit.SECONDS));
        this.service.close();
        goOn.countDown();
        await(() -> this.connections.size() == 1 && this.connections.get(0).closed);
        TestThreads.assertNoneLeft();
        assertFalse(this.service.state().hasTrack());
    }

    @Test
    void noFutureStaysOpenWhenManyThreadsUseAServiceThatIsClosed() throws Exception {
        startAndAwaitTrack();
        List<CompletableFuture<?>> all = new CopyOnWriteArrayList<>();
        List<Thread> threads = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            Thread thread = new Thread(() -> {
                for (int j = 0; j < 500; j++) {
                    all.add(this.service.control(PlayerAction.NEXT));
                    all.add(this.service.selectNext());
                    this.service.refresh();
                }
            });
            threads.add(thread);
            thread.start();
        }
        Thread.sleep(5);
        this.service.close();
        for (Thread thread : threads) {
            thread.join(10_000);
        }
        assertEquals(8 * 500 * 2, all.size());
        get(CompletableFuture.allOf(all.toArray(CompletableFuture[]::new)));
        assertFalse(this.service.state().hasTrack());
    }

    /**
     * An executor that ends between its own check and the moment when it gets a task drops the task and tells nobody.
     * By chance that happens once in thousands of times, so here closing begins exactly in between.
     */
    @Test
    void aCommandThatArrivesDuringTheEndIsAnswered() throws Exception {
        Thread commands = Thread.currentThread();
        Thread closing = new Thread(this.service::close);
        ScheduledThreadPoolExecutor worker = new ScheduledThreadPoolExecutor(1) {
            @Override
            public boolean isShutdown() {
                boolean result = super.isShutdown();
                if (Thread.currentThread() == commands && closing.getState() == Thread.State.NEW) {
                    closing.start();
                    try {
                        // It can also be right that closing has to wait for the command.
                        awaitTermination(300, TimeUnit.MILLISECONDS);
                    } catch (InterruptedException exception) {
                        throw new IllegalStateException(exception);
                    }
                }
                return result;
            }
        };
        Field field = MusicService.class.getDeclaredField("worker");
        field.setAccessible(true);
        field.set(this.service, worker);

        CompletableFuture<CommandResult> command = this.service.control(PlayerAction.NEXT);
        assertEquals(CommandResult.UNAVAILABLE, get(command));
        closing.join(5_000);
        assertTrue(worker.awaitTermination(5, TimeUnit.SECONDS));
    }

    /** The game can end at any moment. That is no reason for an error in the log. */
    @Test
    void closingDuringTheFirstUpdateIsNoError() {
        MusicService[] closing = {null};
        closing[0] = new MusicService(() -> {
            closing[0].close();
            return this.config;
        }, this::connect, settings -> openStore());
        try (TestLog log = new TestLog(MusicService.class)) {
            closing[0].start();
            closing[0].closeAndWait(Duration.ofSeconds(5));
            assertEquals(List.of(), log.messages);
        }
        assertEquals(List.of(), this.connections);
    }
}
