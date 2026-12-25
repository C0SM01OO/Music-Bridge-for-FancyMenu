package dev.musicbridge.fancymenu.integration;

import dev.musicbridge.fancymenu.config.BridgeConfig;
import dev.musicbridge.fancymenu.cover.MemoryCovers;
import dev.musicbridge.fancymenu.service.MusicService;
import dev.musicbridge.fancymenu.smtc.FakePlayers;
import dev.musicbridge.fancymenu.smtc.HelperException.Reason;
import dev.musicbridge.fancymenu.smtc.PlayerSession;
import dev.musicbridge.fancymenu.smtc.PlayerSession.Status;
import dev.musicbridge.fancymenu.smtc.TestLog;
import dev.musicbridge.fancymenu.smtc.TestSession;
import dev.musicbridge.fancymenu.smtc.TestThreads;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The actions with the real service, but without real players. */
class MusicActionsTest {

    /** Two hours long, and one minute of it has been played. */
    private static final PlayerSession FILM_MUSIC = TestSession.session().of(FakePlayers.APPLE).ref(1, "s1")
            .status(Status.PAUSED).duration(7_200_000).positionWithoutTime(60_000).track("film", "artist", "album").build();
    private static final PlayerSession OTHER = TestSession.session().of(FakePlayers.SPOTIFY).ref(1, "s2")
            .status(Status.PAUSED).track("other", "artist", "album").build();

    private final FakePlayers players = new FakePlayers().answer(FILM_MUSIC, OTHER);
    private final MusicService music = new MusicService(() -> BridgeConfig.DEFAULTS, () -> this.players,
            settings -> new MemoryCovers("test", settings));
    private final List<MusicAction> actions = new MusicActions(this.music).all();

    @AfterEach
    void nothingIsLeft() throws Exception {
        this.music.closeAndWait(Duration.ofSeconds(5));
        TestThreads.assertNoneLeft();
    }

    private static void await(BooleanSupplier condition) throws InterruptedException {
        long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (!condition.getAsBoolean()) {
            assertTrue(System.nanoTime() < end, "this never happened");
            Thread.sleep(5);
        }
    }

    private void start() throws InterruptedException {
        this.music.start();
        awaitTitle("film");
    }

    private void awaitTitle(String expected) throws InterruptedException {
        await(() -> this.music.state().title().orElse("").equals(expected));
    }

    private void execute(String name, String value) {
        this.actions.stream().filter(action -> action.getIdentifier().equals("fmmb_" + name)).findAny().orElseThrow()
                .execute(value);
    }

    /** The service does everything in the order in which it was asked. */
    private void awaitTheService() throws Exception {
        this.music.selectAutomatically().get(5, TimeUnit.SECONDS);
    }

    @ParameterizedTest
    @CsvSource({"play_pause,playPause s1", "play,play s1", "pause,pause s1", "next_track,next s1",
            "previous_track,previous s1", "toggle_shuffle,shuffle s1 true", "next_repeat_mode,repeat s1 LIST"})
    void buttonsControlThePlayer(String name, String command) throws Exception {
        start();
        // FancyMenu passes no value to actions that have none.
        execute(name, null);
        awaitTheService();
        assertEquals(List.of(command), this.players.commands);
    }

    @ParameterizedTest
    @CsvSource({"90,90000", "1:30,90000", "1:30.5,90500", "1:02:03,3723000", "0,0", "99999,7200000", "25%,1800000",
            "0%,0", "100%,7200000", "' 12.5 % ',900000", "4.2E-4%,30", "+10,70000", "+1:00,120000", "-10,50000", "-2:00,0"})
    void jumpsToAPosition(String value, long expectedMs) throws Exception {
        start();
        execute("seek", value);
        awaitTheService();
        assertEquals(List.of("seek s1 " + expectedMs), this.players.commands);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "abc", "+", "-", "%", ":", "1:", ":1", "1:2:3:4", "--5", "+-5", "1:-5", "-5%", "5%%",
            "NaN", "NaN%", "Infinity", "-Infinity", "1e99", "1e99%", "$$value%", "{\"placeholder\":\"x\"}"})
    void ignoresPositionsWithoutAMeaning(String value) throws Exception {
        start();
        execute("seek", value);
        awaitTheService();
        assertEquals(List.of(), this.players.commands);
    }

    @Test
    void choosesThePlayer() throws Exception {
        this.players.answer(TestSession.session().of(FakePlayers.APPLE).ref(1, "s1").status(Status.PLAYING)
                .track("film", "artist", "album").build(), OTHER);
        start();
        execute("select_player", " Spotify ");
        awaitTitle("other");
        execute("select_player", "winamp");
        execute("select_player", "browser");
        execute("select_player", null);
        execute("next_track", null);
        await(() -> this.players.commands.equals(List.of("next s2")));
        execute("select_player", "auto");
        awaitTitle("film");
        execute("next_player", null);
        awaitTitle("other");
    }

    @Test
    void readsThePlayerAgain() throws Exception {
        start();
        this.players.answer(OTHER);
        execute("refresh", null);
        await(() -> this.players.retries.get() == 1);
        assertEquals(List.of(), this.players.commands);
    }

    @Test
    void theLogTellsOnceWhyNothingHappens() throws Exception {
        start();
        this.players.answerCommands(() -> FakePlayers.failed(Reason.REJECTED));
        try (TestLog log = new TestLog(CommandLog.class)) {
            next();
            next();
            String rejected = "The action fmmb_next_track had no effect: REJECTED";
            assertEquals(List.of(rejected), log.messages);
            execute("seek", "Secret song");
            execute("seek", "Secret artist");
            String unusable = "The action fmmb_seek had no effect: its value cannot be used";
            assertEquals(List.of(rejected, unusable), log.messages);

            this.players.answerCommands(() -> CompletableFuture.completedFuture(null));
            next();
            this.players.answerCommands(() -> FakePlayers.failed(Reason.REJECTED));
            next();
            assertEquals(List.of(rejected, unusable, rejected), log.messages, "a new problem");
            // This comes too soon after the last command and changes nothing.
            execute("next_track", null);
            awaitTheService();
            next();
            assertEquals(List.of(rejected, unusable, rejected), log.messages);
        }
    }

    /** Commands that follow each other too quickly are ignored. */
    private void next() throws Exception {
        Thread.sleep(300);
        execute("next_track", null);
        awaitTheService();
    }

    /** An exception would make FancyMenu write a long error into the log for every click. */
    @Test
    void nothingFailsWithoutAPlayer() throws Exception {
        for (MusicAction action : this.actions) {
            action.execute(action.getValuePreset());
        }
        execute("seek", "50%");
        this.players.answer();
        this.music.start();
        await(() -> this.players.reads.get() > 0);
        for (MusicAction action : this.actions) {
            action.execute(action.getValuePreset());
        }
        awaitTheService();
        this.music.close();
        for (MusicAction action : this.actions) {
            action.execute(action.getValuePreset());
        }
        assertEquals(List.of(), this.players.commands);
    }
}
