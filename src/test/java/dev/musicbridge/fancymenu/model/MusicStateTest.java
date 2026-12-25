package dev.musicbridge.fancymenu.model;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.lang.reflect.Modifier;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.Optional;
import java.util.OptionalDouble;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MusicStateTest {

    private static final Instant NOW = Instant.parse("2026-12-21T22:00:00Z");
    private static final Duration LENGTH = Duration.ofSeconds(200);

    private static MusicState.Builder session(PlaybackStatus status) {
        return MusicState.builder("session-1", "player.exe", status, NOW);
    }

    private static MusicState.Builder track(PlaybackStatus status) {
        return session(status).title("Title").artist("Artist").album("Album")
                .position(Duration.ofSeconds(50)).duration(LENGTH).volume(0.5).coverAvailable(true);
    }

    @Test
    void playingStateExposesEverything() {
        MusicState state = track(PlaybackStatus.PLAYING).build();

        assertTrue(state.isPlaying());
        assertTrue(state.hasTrack());
        assertTrue(state.hasDuration());
        assertEquals(PlaybackStatus.PLAYING, state.status());
        assertEquals(Optional.of("Title"), state.title());
        assertEquals(Optional.of("Artist"), state.artist());
        assertEquals(Optional.of("Album"), state.album());
        assertEquals(Optional.of("session-1"), state.sessionId());
        assertEquals(Optional.of("player.exe"), state.sourceId());
        assertEquals(OptionalDouble.of(0.5), state.volume());
        assertTrue(state.coverAvailable());
        assertEquals(NOW, state.updatedAt());
        assertEquals(0.25, state.getProgress().orElseThrow(), 1e-9);
        assertEquals(Optional.of(Duration.ofSeconds(150)), state.getRemainingTime());
    }

    @ParameterizedTest
    @EnumSource(value = PlaybackStatus.class, names = {"PAUSED", "STOPPED", "UNKNOWN"})
    void otherStatusesKeepTheTrackButAreNotPlaying(PlaybackStatus status) {
        MusicState state = track(status).build();

        assertEquals(status, state.status());
        assertFalse(state.isPlaying());
        assertTrue(state.hasTrack());
        assertEquals(0.25, state.getProgress().orElseThrow(), 1e-9);
    }

    @Test
    void missingMetadataIsUnknownNotNull() {
        MusicState state = session(PlaybackStatus.PLAYING).build();

        assertTrue(state.isPlaying());
        assertFalse(state.hasTrack());
        assertFalse(state.hasDuration());
        assertEquals(Optional.empty(), state.title());
        assertEquals(Optional.empty(), state.artist());
        assertEquals(Optional.empty(), state.album());
        assertEquals(OptionalDouble.empty(), state.volume());
        assertEquals(OptionalDouble.empty(), state.getProgress());
        assertEquals(Optional.empty(), state.getRemainingTime());
    }

    @Test
    void blankTextsCountAsUnknown() {
        MusicState state = session(PlaybackStatus.PLAYING).title("  ").artist("").album(" ").build();

        assertFalse(state.hasTrack());
        assertEquals(Optional.empty(), state.artist());
        assertEquals(Optional.empty(), state.album());
    }

    @Test
    void missingDurationLeavesProgressUnknown() {
        MusicState state = session(PlaybackStatus.PLAYING).position(Duration.ofSeconds(5)).build();

        assertEquals(Optional.of(Duration.ofSeconds(5)), state.position());
        assertEquals(OptionalDouble.empty(), state.getProgress());
        assertEquals(Optional.empty(), state.getRemainingTime());
    }

    @Test
    void missingPositionLeavesProgressUnknown() {
        MusicState state = session(PlaybackStatus.PLAYING).duration(LENGTH).build();

        assertTrue(state.hasDuration());
        assertEquals(OptionalDouble.empty(), state.getProgress());
        assertEquals(Optional.empty(), state.getRemainingTime());
    }

    @Test
    void positionMayBeZero() {
        MusicState state = session(PlaybackStatus.PLAYING).position(Duration.ZERO).duration(LENGTH).build();

        assertEquals(0.0, state.getProgress().orElseThrow());
        assertEquals(Optional.of(LENGTH), state.getRemainingTime());
    }

    @Test
    void positionMayEqualDuration() {
        MusicState state = session(PlaybackStatus.PLAYING).position(LENGTH).duration(LENGTH).build();

        assertEquals(1.0, state.getProgress().orElseThrow());
        assertEquals(Optional.of(Duration.ZERO), state.getRemainingTime());
    }

    @Test
    void positionBeyondDurationIsRejected() {
        MusicState.Builder builder = session(PlaybackStatus.PLAYING).position(LENGTH.plusNanos(1)).duration(LENGTH);
        assertThrows(IllegalArgumentException.class, builder::build);
    }

    @Test
    void negativeTimesAreRejected() {
        MusicState.Builder position = session(PlaybackStatus.PLAYING).position(Duration.ofMillis(-1));
        MusicState.Builder duration = session(PlaybackStatus.PLAYING).duration(Duration.ofMillis(-1));
        assertThrows(IllegalArgumentException.class, position::build);
        assertThrows(IllegalArgumentException.class, duration::build);
    }

    @Test
    void zeroDurationIsUnknownSoNothingIsDividedByZero() {
        MusicState state = session(PlaybackStatus.PLAYING)
                .position(Duration.ofSeconds(5)).duration(Duration.ZERO).build();

        assertFalse(state.hasDuration());
        assertEquals(OptionalDouble.empty(), state.getProgress());
        assertEquals(Optional.empty(), state.getRemainingTime());
    }

    @Test
    void extremeDurationsDoNotOverflow() {
        Duration longest = Duration.ofSeconds(Long.MAX_VALUE, 999_999_999);
        MusicState full = session(PlaybackStatus.PLAYING).position(longest).duration(longest).build();
        MusicState tiny = session(PlaybackStatus.PLAYING).position(Duration.ofNanos(1)).duration(Duration.ofNanos(2))
                .build();

        assertEquals(1.0, full.getProgress().orElseThrow());
        assertEquals(Optional.of(Duration.ZERO), full.getRemainingTime());
        assertEquals(0.5, tiny.getProgress().orElseThrow(), 1e-9);
    }

    // --- details of the player ---

    @Test
    void detailsOfThePlayerAreKept() {
        MusicState state = track(PlaybackStatus.PLAYING).reportedPosition(Duration.ofSeconds(48)).playbackRate(1.5)
                .shuffle(true).repeat(RepeatMode.TRACK).cover("covers/a.png").build();

        assertEquals(Optional.of(Duration.ofSeconds(50)), state.position());
        assertEquals(Optional.of(Duration.ofSeconds(48)), state.reportedPosition());
        assertEquals(OptionalDouble.of(1.5), state.playbackRate());
        assertEquals(Optional.of(true), state.shuffle());
        assertEquals(Optional.of(RepeatMode.TRACK), state.repeat());
        assertEquals(Optional.of("covers/a.png"), state.cover());
        assertEquals(0.25, state.getProgress().orElseThrow(), 1e-9, "calculated from the estimated position");
    }

    @Test
    void detailsThatThePlayerDoesNotReportAreUnknown() {
        MusicState state = track(PlaybackStatus.PLAYING).build();

        assertEquals(Optional.empty(), state.reportedPosition());
        assertEquals(OptionalDouble.empty(), state.playbackRate());
        assertEquals(Optional.empty(), state.shuffle(), "not the same as turned off");
        assertEquals(Optional.empty(), state.repeat());
        assertEquals(Optional.empty(), state.cover());
        assertTrue(state.coverAvailable(), "the player has one, but it is not ready yet");
    }

    @ParameterizedTest
    @ValueSource(doubles = {0.0, -0.0, -1.0, Double.NaN, Double.POSITIVE_INFINITY})
    void invalidPlaybackRateIsRejected(double rate) {
        MusicState.Builder builder = session(PlaybackStatus.PLAYING).playbackRate(rate);
        assertThrows(IllegalArgumentException.class, builder::build);
    }

    @Test
    void theReportedPositionMustFitTheTrackAsWell() {
        MusicState.Builder negative = session(PlaybackStatus.PLAYING).reportedPosition(Duration.ofMillis(-1));
        MusicState.Builder beyond = session(PlaybackStatus.PLAYING).reportedPosition(LENGTH.plusNanos(1)).duration(LENGTH);
        assertThrows(IllegalArgumentException.class, negative::build);
        assertThrows(IllegalArgumentException.class, beyond::build);
    }

    @Test
    void withCoverChangesNothingElse() {
        MusicState state = track(PlaybackStatus.PLAYING).reportedPosition(Duration.ZERO).playbackRate(2)
                .shuffle(false).repeat(RepeatMode.LIST).controls(new PlayerControls(true, false, true, false)).build();
        MusicState changed = state.withCover(Optional.of("covers/a.png"));

        assertEquals(Optional.of("covers/a.png"), changed.cover());
        assertNotEquals(state, changed);
        assertEquals(state, changed.withCover(Optional.empty()));
    }

    @Test
    void theCoverMustBeUsableAndBelongToASession() {
        MusicState state = track(PlaybackStatus.PLAYING).build();
        for (String cover : new String[]{"", " ", "a\nb", "x".repeat(MusicState.MAX_ID_LENGTH + 1)}) {
            assertThrows(IllegalArgumentException.class, () -> state.withCover(Optional.of(cover)));
        }
        assertThrows(IllegalArgumentException.class,
                () -> MusicState.unavailable(NOW).withCover(Optional.of("covers/a.png")));
        assertEquals(MusicState.unavailable(NOW), MusicState.unavailable(NOW).withCover(Optional.empty()));
    }

    @ParameterizedTest
    @ValueSource(doubles = {0.0, 0.5, 1.0})
    void volumeAcceptsTheUnitInterval(double volume) {
        assertEquals(OptionalDouble.of(volume), session(PlaybackStatus.PLAYING).volume(volume).build().volume());
    }

    @ParameterizedTest
    @ValueSource(doubles = {-0.01, 1.01, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY})
    void invalidVolumeIsRejected(double volume) {
        MusicState.Builder builder = session(PlaybackStatus.PLAYING).volume(volume);
        assertThrows(IllegalArgumentException.class, builder::build);
    }

    @Test
    void equalStatesAreEqualAndDifferentOnesAreNot() {
        MusicState state = track(PlaybackStatus.PLAYING).build();
        MusicState same = track(PlaybackStatus.PLAYING).build();

        assertEquals(state, same);
        assertEquals(state.hashCode(), same.hashCode());
        assertNotEquals(state, track(PlaybackStatus.PAUSED).build());
        assertNotEquals(state, track(PlaybackStatus.PLAYING).title("Other").build());
        assertNotEquals(state, track(PlaybackStatus.PLAYING).position(Duration.ofSeconds(51)).build());
        assertNotEquals(state, track(PlaybackStatus.PLAYING).coverAvailable(false).build());
    }

    @Test
    void negativeZeroVolumeEqualsZeroVolume() {
        MusicState negative = session(PlaybackStatus.PLAYING).volume(-0.0).build();
        MusicState zero = session(PlaybackStatus.PLAYING).volume(0.0).build();

        assertEquals(zero, negative);
        assertEquals(zero.hashCode(), negative.hashCode());
    }

    @Test
    void nullIsRejectedEverywhere() {
        MusicState.Builder builder = session(PlaybackStatus.PLAYING);
        assertThrows(NullPointerException.class, () -> builder.title(null));
        assertThrows(NullPointerException.class, () -> builder.artist(null));
        assertThrows(NullPointerException.class, () -> builder.album(null));
        assertThrows(NullPointerException.class, () -> builder.position(null));
        assertThrows(NullPointerException.class, () -> builder.duration(null));
        assertThrows(NullPointerException.class, () -> builder.reportedPosition(null));
        assertThrows(NullPointerException.class, () -> builder.repeat(null));
        assertThrows(NullPointerException.class, () -> builder.cover(null));
        assertThrows(NullPointerException.class, () -> MusicState.builder(null, "p", PlaybackStatus.PLAYING, NOW));
        assertThrows(NullPointerException.class, () -> MusicState.builder("s", null, PlaybackStatus.PLAYING, NOW));
        assertThrows(NullPointerException.class, () -> MusicState.builder("s", "p", null, NOW));
        assertThrows(NullPointerException.class, () -> MusicState.unavailable(null));
    }

    @Test
    void everyConstructorComponentRejectsNull() throws ReflectiveOperationException {
        var components = MusicState.class.getRecordComponents();
        var constructor = MusicState.class.getConstructor(
                Arrays.stream(components).map(component -> component.getType()).toArray(Class<?>[]::new));
        MusicState valid = track(PlaybackStatus.PLAYING).build();

        for (int index = 0; index < components.length; index++) {
            if (components[index].getType().isPrimitive()) {
                continue;
            }
            Object[] arguments = new Object[components.length];
            for (int other = 0; other < components.length; other++) {
                arguments[other] = other == index ? null : components[other].getAccessor().invoke(valid);
            }
            var failure = assertThrows(java.lang.reflect.InvocationTargetException.class,
                    () -> constructor.newInstance(arguments), components[index].getName());
            assertEquals(NullPointerException.class, failure.getCause().getClass(), components[index].getName());
        }
    }

    @Test
    void allFieldsAreFinal() {
        assertTrue(Modifier.isFinal(MusicState.class.getModifiers()));
        assertTrue(Arrays.stream(MusicState.class.getDeclaredFields())
                .allMatch(field -> Modifier.isFinal(field.getModifiers())));
    }

    @Test
    void changingTheBuilderDoesNotChangeABuiltState() {
        MusicState.Builder builder = track(PlaybackStatus.PLAYING);
        MusicState state = builder.build();
        builder.title("Changed");

        assertEquals(Optional.of("Title"), state.title());
    }

    @Test
    void blankOrOverlongIdentifiersAndTextsAreRejected() {
        String longId = "x".repeat(MusicState.MAX_ID_LENGTH + 1);
        String longText = "x".repeat(MusicState.MAX_TEXT_LENGTH + 1);
        assertThrows(IllegalArgumentException.class,
                () -> MusicState.builder(" ", "player.exe", PlaybackStatus.PLAYING, NOW).build());
        assertThrows(IllegalArgumentException.class,
                () -> MusicState.builder("session-1", "", PlaybackStatus.PLAYING, NOW).build());
        assertThrows(IllegalArgumentException.class,
                () -> MusicState.builder(longId, "player.exe", PlaybackStatus.PLAYING, NOW).build());
        assertThrows(IllegalArgumentException.class, () -> session(PlaybackStatus.PLAYING).title(longText).build());
    }

    @Test
    void unavailableStateKnowsNothing() {
        MusicState state = MusicState.unavailable(NOW);

        assertEquals(PlaybackStatus.UNKNOWN, state.status());
        assertFalse(state.isPlaying());
        assertFalse(state.hasTrack());
        assertFalse(state.hasDuration());
        assertFalse(state.coverAvailable());
        assertEquals(Optional.empty(), state.sessionId());
        assertEquals(OptionalDouble.empty(), state.getProgress());
        assertEquals(state, MusicState.unavailable(NOW));
    }

    @Test
    void playbackInformationWithoutASessionIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> sessionless(PlaybackStatus.PLAYING, Optional.empty()));
        assertThrows(IllegalArgumentException.class, () -> sessionless(PlaybackStatus.UNKNOWN, Optional.of("Title")));
        assertThrows(IllegalArgumentException.class, () -> new MusicState(PlaybackStatus.PLAYING,
                Optional.of("session-1"), Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(),
                Optional.empty(), Optional.empty(), Optional.empty(), OptionalDouble.empty(), Optional.empty(),
                Optional.empty(), OptionalDouble.empty(), PlayerControls.NONE, false, Optional.empty(), NOW));
    }

    @Test
    void detailsWithoutASessionAreRejected() {
        MusicState none = MusicState.unavailable(NOW);
        MusicState full = track(PlaybackStatus.PLAYING).reportedPosition(Duration.ZERO).playbackRate(1).shuffle(true)
                .repeat(RepeatMode.OFF).controls(new PlayerControls(false, true, false, false)).cover("covers/a.png")
                .build();
        for (int detail = 0; detail < 6; detail++) {
            MusicState position = detail == 0 ? full : none;
            MusicState rate = detail == 1 ? full : none;
            MusicState shuffle = detail == 2 ? full : none;
            MusicState repeat = detail == 3 ? full : none;
            MusicState cover = detail == 4 ? full : none;
            MusicState controls = detail == 5 ? full : none;
            assertThrows(IllegalArgumentException.class, () -> new MusicState(PlaybackStatus.UNKNOWN, Optional.empty(),
                    Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(),
                    position.reportedPosition(), Optional.empty(), rate.playbackRate(), shuffle.shuffle(),
                    repeat.repeat(), OptionalDouble.empty(), controls.controls(), false, cover.cover(), NOW),
                    "detail " + detail);
        }
    }

    private static MusicState sessionless(PlaybackStatus status, Optional<String> title) {
        return new MusicState(status, Optional.empty(), Optional.empty(), title, Optional.empty(), Optional.empty(),
                Optional.empty(), Optional.empty(), Optional.empty(), OptionalDouble.empty(), Optional.empty(),
                Optional.empty(), OptionalDouble.empty(), PlayerControls.NONE, false, Optional.empty(), NOW);
    }

    @Test
    void toStringHelpsDebuggingWithoutExposingTheTrack() {
        String text = track(PlaybackStatus.PLAYING).title("Secret song").artist("Secret artist").cover("Secret cover")
                .build().toString();

        assertTrue(text.contains("PLAYING") && text.contains("player.exe") && text.contains("hasTrack=true"), text);
        assertFalse(text.contains("Secret") || text.contains("session-1"), text);
    }

    @Test
    void sourceNamesAreFoundIgnoringCase() {
        assertEquals(Optional.of(MusicSource.SPOTIFY), MusicSource.byName("spotify"));
        assertEquals(Optional.empty(), MusicSource.byName("winamp"));
        assertEquals(Optional.empty(), MusicSource.byName(null));
        assertEquals(Optional.empty(), MusicSource.byName(1));
    }
}
