package dev.musicbridge.fancymenu.service;

import dev.musicbridge.fancymenu.config.BridgeConfig;
import dev.musicbridge.fancymenu.config.NoSessionBehavior;
import dev.musicbridge.fancymenu.model.MusicSource;
import dev.musicbridge.fancymenu.model.MusicState;
import dev.musicbridge.fancymenu.model.PlaybackStatus;
import dev.musicbridge.fancymenu.model.PlayerControls;
import dev.musicbridge.fancymenu.model.RepeatMode;
import dev.musicbridge.fancymenu.service.PlayerTracker.Moment;
import dev.musicbridge.fancymenu.smtc.FakePlayers;
import dev.musicbridge.fancymenu.smtc.PlayerSession;
import dev.musicbridge.fancymenu.smtc.PlayerSession.Status;
import dev.musicbridge.fancymenu.smtc.TestSession;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.Random;

import static dev.musicbridge.fancymenu.smtc.PlayerSession.Status.CHANGING;
import static dev.musicbridge.fancymenu.smtc.PlayerSession.Status.PAUSED;
import static dev.musicbridge.fancymenu.smtc.PlayerSession.Status.PLAYING;
import static dev.musicbridge.fancymenu.smtc.PlayerSession.Status.STOPPED;
import static dev.musicbridge.fancymenu.smtc.TestSession.session;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlayerTrackerTest {

    private final PlayerTracker tracker = new PlayerTracker(KnownPlayers::sourceOf);
    private BridgeConfig config = TestConfigs.FAST;
    private Moment now = new Moment(5_000_000, Instant.parse("2026-12-22T12:00:00Z"));

    private void pass(long ms) {
        this.now = new Moment(this.now.ms() + ms, this.now.wall().plusMillis(ms));
    }

    private void read(TestSession... sessions) {
        this.tracker.onSessions(List.of(sessions).stream().map(TestSession::build).toList(), this.now);
    }

    private MusicState state() {
        return this.tracker.state(this.config, this.now);
    }

    private long position() {
        return state().position().orElseThrow().toMillis();
    }

    private long positionAfter(long ms) {
        pass(ms);
        return position();
    }

    // --- position ---

    @Test
    void positionGoesOnWhilePlaying() {
        read(session().position(10_000, this.now.wall()));

        assertEquals(10_000, position());
        assertEquals(10_050, positionAfter(50));
        assertEquals(12_500, positionAfter(2_450));
    }

    @Test
    void positionStandsStillDuringAPause() {
        read(session().status(PAUSED).position(10_000, this.now.wall().minusSeconds(60)));

        assertEquals(10_000, position());
        assertEquals(10_000, positionAfter(5_000));
    }

    @ParameterizedTest
    @CsvSource({"STOPPED", "OPENED", "CLOSED", "UNKNOWN"})
    void positionOnlyGoesOnWhilePlaying(Status status) {
        read(session().status(status).position(10_000, this.now.wall().minusSeconds(60)));

        assertEquals(10_000, positionAfter(5_000));
    }

    @Test
    void theAgeOfTheReportCounts() {
        read(session().position(10_000, this.now.wall().minusMillis(3_000)));

        assertEquals(13_000, position());
        assertEquals(14_000, positionAfter(1_000));
    }

    @Test
    void reportsFromTheFutureDoNotMoveThePositionBack() {
        read(session().position(10_000, this.now.wall().plusMillis(3_000)));

        assertEquals(10_000, position());
        assertEquals(11_000, positionAfter(1_000));
    }

    @Test
    void withoutATimeTheReportCountsFromTheRead() {
        read(session().positionWithoutTime(10_000));

        assertEquals(11_000, positionAfter(1_000));
    }

    @ParameterizedTest
    @CsvSource({"2, 14000", "0.5, 11000", "1.25, 12500"})
    void playbackRateChangesTheSpeed(double rate, long expected) {
        read(session().rate(rate).position(10_000, this.now.wall()));

        assertEquals(expected, positionAfter(2_000));
        assertEquals(OptionalDouble.of(rate), state().playbackRate());
    }

    @Test
    void unknownRateCountsAsNormalSpeedButStaysUnknown() {
        read(session().withoutRate().position(10_000, this.now.wall()));

        assertEquals(12_000, positionAfter(2_000));
        assertEquals(OptionalDouble.empty(), state().playbackRate());
    }

    @Test
    void positionNeverExceedsTheDuration() {
        read(session().duration(200_000).position(199_000, this.now.wall()));

        assertEquals(200_000, positionAfter(60_000));
        assertEquals(1.0, state().getProgress().orElseThrow());
        assertEquals(Optional.of(Duration.ZERO), state().getRemainingTime());
    }

    /** Between two tracks a player can report the position of the previous one. */
    @Test
    void reportedPositionBeyondTheDurationIsLimited() {
        read(session().status(PAUSED).duration(100_000).position(150_000, this.now.wall()));

        assertEquals(100_000, position());
        assertEquals(Optional.of(Duration.ofSeconds(100)), state().reportedPosition());
    }

    @Test
    void withoutADurationThereIsNoProgress() {
        read(session().withoutDuration().position(10_000, this.now.wall()));

        assertEquals(3_610_000, positionAfter(3_600_000), "a live stream has no end");
        assertEquals(OptionalDouble.empty(), state().getProgress());
        assertEquals(Optional.empty(), state().getRemainingTime());
        assertFalse(state().hasDuration());
    }

    @Test
    void withoutAPositionNothingIsInvented() {
        read(session());
        pass(5_000);

        assertEquals(Optional.empty(), state().position());
        assertEquals(Optional.empty(), state().reportedPosition());
        assertEquals(OptionalDouble.empty(), state().getProgress());
    }

    @Test
    void reportedAndEstimatedPositionAreToldApart() {
        read(session().position(10_000, this.now.wall()));
        pass(4_000);

        assertEquals(Optional.of(Duration.ofSeconds(14)), state().position());
        assertEquals(Optional.of(Duration.ofSeconds(10)), state().reportedPosition());
    }

    @Test
    void withoutInterpolationThePositionOnlyChangesWithARead() {
        BridgeConfig.Display display = TestConfigs.FAST.display();
        this.config = TestConfigs.FAST.with(
                new BridgeConfig.Display("", "", "", display.missingMetadata(), true, false, 50));
        Instant start = this.now.wall();
        read(session().position(10_000, start));
        assertEquals(10_000, positionAfter(900));

        read(session().position(10_000, start));
        assertEquals(10_900, position());
        assertEquals(10_900, positionAfter(500));
    }

    @Test
    void jumpsOfTheUserAreShownAtOnce() {
        read(session().position(10_000, this.now.wall()));
        assertEquals(15_000, positionAfter(5_000));

        read(session().position(100_000, this.now.wall()));
        assertEquals(100_000, position());

        pass(1_000);
        read(session().position(20_000, this.now.wall()));
        assertEquals(20_000, position());
        assertEquals(21_000, positionAfter(1_000));
    }

    /** Apple Music reports whole seconds, but a little less than one per second. */
    @Test
    void smallStepsBackAreHidden() {
        read(session().position(10_000, this.now.wall()));
        assertEquals(11_000, positionAfter(1_000));

        read(session().position(10_600, this.now.wall()));
        assertEquals(11_000, position());
        assertEquals(11_000, positionAfter(300));
        assertEquals(11_100, positionAfter(200));
    }

    @Test
    void aPauseDoesNotMoveThePositionBack() {
        read(session().position(64_000, this.now.wall()));
        assertEquals(64_700, positionAfter(700));

        read(session().status(PAUSED).position(64_000, this.now.wall()));
        assertEquals(64_700, position());
        assertEquals(64_700, positionAfter(5_000));
    }

    @Test
    void theNextTrackStartsFromItsOwnPosition() {
        read(session().track("one", "a", "b").position(500, this.now.wall()));
        assertEquals(900, positionAfter(400));

        read(session().track("two", "a", "b").position(100, this.now.wall()));
        assertEquals(100, position(), "this is a new track and not a small step back");
    }

    @Test
    void anotherPlayerStartsFromItsOwnPosition() {
        read(session().ref(1, "s1").position(1_000, this.now.wall()));
        assertEquals(1_000, position());

        read(session().ref(1, "s2").position(600, this.now.wall()));
        assertEquals(600, position());
    }

    /** Some players only report a position when the track changes or the user jumps, but not for a pause. */
    @Test
    void aPauseWithoutANewReportStopsThePosition() {
        Instant report = this.now.wall();
        read(session().position(10_000, report));
        pass(5_000);
        read(session().status(PAUSED).position(10_000, report));
        assertEquals(15_000, position());

        pass(60_000);
        read(session().status(PAUSED).position(10_000, report));
        assertEquals(15_000, position());

        read(session().position(10_000, report));
        assertEquals(15_000, position(), "the pause must not count as playing time");
        assertEquals(17_000, positionAfter(2_000));

        read(session().position(17_100, this.now.wall()));
        assertEquals(17_100, position(), "a new report counts again");
    }

    @Test
    void aJumpOfTheSystemClockDoesNotMoveThePosition() {
        Instant report = this.now.wall();
        read(session().position(10_000, report));
        this.now = new Moment(this.now.ms() + 1_000, this.now.wall().plusSeconds(3_600));
        assertEquals(11_000, position());

        read(session().position(10_000, report));
        assertEquals(11_000, position());
        assertEquals(12_000, positionAfter(1_000));
    }

    @Test
    void aNewSpeedDoesNotChangeWhatHasAlreadyBeenPlayed() {
        Instant report = this.now.wall();
        read(session().position(10_000, report));
        pass(10_000);
        read(session().rate(2).position(10_000, report));

        assertEquals(20_000, position());
        assertEquals(24_000, positionAfter(2_000));
    }

    // --- metadata ---

    @Test
    void everythingThePlayerReportsIsPassedOn() {
        read(session().track("Song", "Singer", "Record").modes(true, RepeatMode.LIST));
        MusicState state = state();

        assertEquals(PlaybackStatus.PLAYING, state.status());
        assertEquals(Optional.of("Song"), state.title());
        assertEquals(Optional.of("Singer"), state.artist());
        assertEquals(Optional.of("Record"), state.album());
        assertEquals(Optional.of(Duration.ofSeconds(200)), state.duration());
        assertEquals(Optional.of(true), state.shuffle());
        assertEquals(Optional.of(RepeatMode.LIST), state.repeat());
        assertEquals(Optional.of(FakePlayers.SPOTIFY), state.sourceId());
        assertTrue(state.coverAvailable());
        assertEquals(this.now.wall(), state.updatedAt());
    }

    @Test
    void whatThePlayerDoesNotReportStaysUnknown() {
        read(session().track("", " ", "").withoutDuration().withoutRate().thumbnail(false));
        MusicState state = state();

        assertFalse(state.hasTrack());
        assertEquals(Optional.empty(), state.artist());
        assertEquals(Optional.empty(), state.album());
        assertEquals(Optional.empty(), state.duration());
        assertEquals(Optional.empty(), state.shuffle());
        assertEquals(Optional.empty(), state.repeat());
        assertFalse(state.coverAvailable());
        assertTrue(state.isPlaying());
    }

    @Test
    void lateMetadataKeepsThePreviousTrackAndItsCover() {
        read(session().track("Song", "Singer", "Record"));
        read(session().withoutMetadata());
        assertEquals(Optional.of("Song"), state().title());
        assertTrue(state().coverAvailable(), "the cover belongs to the track that is still shown");

        read(session().withoutMetadata());
        assertEquals(Optional.of("Song"), state().title());

        read(session().track("Next", "Singer", "Record").thumbnail(false));
        assertEquals(Optional.of("Next"), state().title());
        assertFalse(state().coverAvailable());
    }

    @Test
    void lateMetadataIsNotTakenFromAnotherSession() {
        read(session().ref(1, "s1").track("Song", "Singer", "Record"));
        read(session().ref(2, "s1").withoutMetadata());

        assertFalse(state().hasTrack());
    }

    @Test
    void changingTracksIsNotAPause() {
        read(session().status(PLAYING).position(10_000, this.now.wall()));
        read(session().status(CHANGING).position(10_000, this.now.wall()));
        assertEquals(PlaybackStatus.PLAYING, state().status());

        read(session().status(PAUSED));
        read(session().status(CHANGING));
        read(session().status(CHANGING));
        assertEquals(PlaybackStatus.PAUSED, state().status());
    }

    @ParameterizedTest
    @CsvSource({"PLAYING, PLAYING", "PAUSED, PAUSED", "STOPPED, STOPPED", "OPENED, STOPPED", "CLOSED, STOPPED",
            "CHANGING, UNKNOWN", "UNKNOWN, UNKNOWN"})
    void everyStatusOfWindowsHasAMeaning(Status reported, PlaybackStatus expected) {
        read(session().status(reported));

        assertEquals(expected, state().status());
    }

    @Test
    void artistAndAlbumOfAppleMusicAreSeparated() {
        read(session().of(FakePlayers.APPLE).track("Song", "Singer \u2014 Record", ""));
        assertEquals(Optional.of("Singer"), state().artist());
        assertEquals(Optional.of("Record"), state().album());

        read(session().of(FakePlayers.SPOTIFY).track("Song", "Singer \u2014 Record", ""));
        assertEquals(Optional.of("Singer \u2014 Record"), state().artist(), "only Apple Music joins the two");
        assertEquals(Optional.empty(), state().album());
    }

    @Test
    void separationCanBeTurnedOff() {
        BridgeConfig.Display display = TestConfigs.FAST.display();
        this.config = TestConfigs.FAST.with(
                new BridgeConfig.Display("", "", "", display.missingMetadata(), false, true, 50));
        read(session().of(FakePlayers.APPLE).track("Song", "Singer \u2014 Record", ""));

        assertEquals(Optional.of("Singer \u2014 Record"), state().artist());
    }

    @Test
    void otherApplicationsAreIgnored() {
        read(session().of("VideoLAN.VLC"));
        assertEquals(MusicState.unavailable(this.now.wall()), state());
        assertEquals(Optional.empty(), this.tracker.selected(this.config, this.now));

        read(session().of("VideoLAN.VLC"), session().ref(1, "s2").of(FakePlayers.APPLE));
        assertEquals(Optional.of(FakePlayers.APPLE), state().sourceId());
    }

    // --- gaps ---

    @Test
    void aShortFailureIsNotVisible() {
        read(session().position(10_000, this.now.wall()));
        this.tracker.onFailure(this.now);
        pass(PlayerTracker.MAX_GAP_MS - 1);
        this.tracker.onFailure(this.now);

        assertTrue(state().hasTrack());
        assertEquals(10_000 + PlayerTracker.MAX_GAP_MS - 1, position(), "the music goes on in the meantime");
    }

    @Test
    void aLongFailureEndsTheState() {
        read(session());
        this.tracker.onFailure(this.now);
        pass(PlayerTracker.MAX_GAP_MS);
        this.tracker.onFailure(this.now);
        assertEquals(MusicState.unavailable(this.now.wall()), state());

        read(session());
        assertTrue(state().hasTrack());
        pass(PlayerTracker.MAX_GAP_MS);
        this.tracker.onFailure(this.now);
        assertTrue(state().hasTrack(), "every failure counts from its own beginning");
    }

    private void whenNothingPlays(NoSessionBehavior behavior) {
        BridgeConfig.Behavior old = TestConfigs.FAST.behavior();
        this.config = TestConfigs.FAST.with(new BridgeConfig.Behavior(old.enabled(), old.diagnosticLogging(),
                old.autoRefresh(), behavior, old.helperTimeoutMs()));
    }

    @Test
    void theLastTrackCanStayVisible() {
        whenNothingPlays(NoSessionBehavior.KEEP_LAST_TRACK);
        read(session().track("Song", "Singer", "Record").modes(false, RepeatMode.OFF).position(50_000, this.now.wall()));
        assertEquals(51_000, positionAfter(1_000));
        assertEquals(TestSession.EVERYTHING, state().controls());

        read();
        MusicState last = state();
        assertEquals(PlaybackStatus.STOPPED, last.status());
        assertEquals(PlayerControls.NONE, last.controls());
        assertEquals(Optional.of("Song"), last.title());
        assertEquals(Optional.of(Duration.ofMillis(51_000)), last.position());
        assertEquals(51_000, positionAfter(10_000), "nothing is playing any more");
        assertEquals(this.now.wall(), state().updatedAt());
        assertEquals(Optional.empty(), this.tracker.selected(this.config, this.now), "commands have no target");
    }

    @Test
    void withoutATrackThereIsNothingToKeep() {
        whenNothingPlays(NoSessionBehavior.KEEP_LAST_TRACK);
        assertEquals(MusicState.unavailable(this.now.wall()), state());

        read(session().track("", "", ""));
        assertEquals(PlaybackStatus.PLAYING, state().status());
        read();
        assertEquals(MusicState.unavailable(this.now.wall()), state());
    }

    @Test
    void normallyNothingStaysVisible() {
        whenNothingPlays(NoSessionBehavior.SHOW_FALLBACK);
        read(session());
        assertTrue(state().hasTrack());
        read();

        assertEquals(MusicState.unavailable(this.now.wall()), state());
    }

    /** Some players close their session for a moment between two tracks. */
    @Test
    void aVanishedSessionIsKeptForAMoment() {
        this.config = TestConfigs.with(TestConfigs.source(true, Optional.empty(), List.of(MusicSource.values()), 0, 1_000));
        read(session().track("Song", "Singer", "Record").position(10_000, this.now.wall()));
        assertTrue(state().hasTrack());

        read();
        assertEquals(10_000, position());
        read();
        assertEquals(10_999, positionAfter(999));
        assertEquals(Optional.of("Song"), state().title());
        pass(1);
        assertFalse(state().hasTrack());
    }

    @Test
    void aPlayerCanVanishRightAfterItWasChosen() {
        this.config = TestConfigs.with(TestConfigs.source(true, Optional.empty(), List.of(MusicSource.values()), 0, 1_000));
        TestSession first = session().ref(1, "s1").of(FakePlayers.SPOTIFY).position(10_000, this.now.wall());
        read(first, session().ref(1, "s2").of(FakePlayers.APPLE).status(PAUSED).position(5_000, this.now.wall()));
        assertEquals(Optional.of(FakePlayers.SPOTIFY), state().sourceId());

        assertTrue(this.tracker.selectNext(this.config));
        read(first);
        assertEquals(Optional.of(FakePlayers.APPLE), state().sourceId());
        assertEquals(5_000, position());
        pass(1_000);
        assertEquals(Optional.of(FakePlayers.SPOTIFY), state().sourceId());
    }

    @Test
    void stoppedPlayerKeepsItsTrack() {
        read(session().status(STOPPED).track("Song", "Singer", "Record").position(0, this.now.wall()));
        MusicState state = state();

        assertEquals(PlaybackStatus.STOPPED, state.status());
        assertEquals(Optional.of("Song"), state.title());
        assertEquals(OptionalDouble.of(0), state.getProgress());
    }

    /** What is shown must fit together at every moment, whatever the players do. */
    @Test
    void everyMixtureOfReportsGivesAValidState() {
        this.config = TestConfigs.with(TestConfigs.source(true, Optional.empty(), List.of(MusicSource.values()), 1_500,
                1_000));
        Random random = new Random(7);
        Status[] statuses = Status.values();
        for (int i = 0; i < 20_000; i++) {
            pass(random.nextInt(2_000));
            TestSession next = session().ref(1 + random.nextInt(2), "s" + random.nextInt(2))
                    .status(statuses[random.nextInt(statuses.length)])
                    .track("t" + random.nextInt(3), "a", random.nextBoolean() ? "b" : "")
                    .duration(random.nextInt(5_000)).rate(0.25 + random.nextInt(8));
            if (random.nextInt(4) > 0) {
                next.position(random.nextInt(9_000), this.now.wall().plusMillis(random.nextInt(20_000) - 15_000));
            }
            if (random.nextInt(5) == 0) {
                next.withoutMetadata();
            }
            switch (random.nextInt(8)) {
                case 0 -> read();
                case 1 -> this.tracker.onFailure(this.now);
                default -> read(next);
            }
            MusicState state = state();
            assertTrue(state.position().isEmpty() || !state.position().get().isNegative());
        }
    }

    @Test
    void sessionsOfTheHelperAreNotChanged() {
        PlayerSession session = session().status(CHANGING).withoutMetadata().build();
        this.tracker.onSessions(List.of(session), this.now);

        assertEquals(CHANGING, session.status());
        assertEquals(Optional.empty(), session.track());
    }
}
