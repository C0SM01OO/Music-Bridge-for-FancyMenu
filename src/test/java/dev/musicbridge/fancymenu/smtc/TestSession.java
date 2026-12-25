package dev.musicbridge.fancymenu.smtc;

import dev.musicbridge.fancymenu.model.PlayerControls;
import dev.musicbridge.fancymenu.model.RepeatMode;
import dev.musicbridge.fancymenu.smtc.PlayerSession.Status;
import dev.musicbridge.fancymenu.smtc.PlayerSession.Track;

import java.time.Instant;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.OptionalLong;

/** Builds sessions for tests. Without any changes it is a player that plays, reports everything and accepts everything. */
public final class TestSession {

    public static final PlayerControls EVERYTHING = new PlayerControls(true, true, true, true);

    private SessionRef ref = new SessionRef(1, "s1");
    private String aumid = FakePlayers.SPOTIFY;
    private Status status = Status.PLAYING;
    private Optional<Track> track = Optional.of(new Track("title", "artist", "album", "key"));
    private boolean thumbnail = true;
    private OptionalLong duration = OptionalLong.of(200_000);
    private OptionalLong position = OptionalLong.empty();
    private OptionalLong updatedAt = OptionalLong.empty();
    private OptionalDouble rate = OptionalDouble.of(1);
    private Optional<Boolean> shuffle = Optional.empty();
    private Optional<RepeatMode> repeat = Optional.empty();
    private PlayerControls controls = EVERYTHING;

    public static TestSession session() {
        return new TestSession();
    }

    public TestSession ref(int helperRun, String id) {
        this.ref = new SessionRef(helperRun, id);
        return this;
    }

    public TestSession of(String application) {
        this.aumid = application;
        return this;
    }

    public TestSession status(Status value) {
        this.status = value;
        return this;
    }

    /** The key depends on all texts, as in the helper. */
    public TestSession track(String title, String artist, String album) {
        this.track = Optional.of(new Track(title, artist, album, "key" + (title + '\0' + artist + '\0' + album).hashCode()));
        return this;
    }

    /** What the helper reports if the player does not provide the metadata in time. */
    public TestSession withoutMetadata() {
        this.track = Optional.empty();
        this.thumbnail = false;
        return this;
    }

    public TestSession thumbnail(boolean value) {
        this.thumbnail = value;
        return this;
    }

    public TestSession duration(long ms) {
        this.duration = OptionalLong.of(ms);
        return this;
    }

    public TestSession withoutDuration() {
        this.duration = OptionalLong.empty();
        return this;
    }

    /** The position the player has reported and when it did so. */
    public TestSession position(long ms, Instant time) {
        this.position = OptionalLong.of(ms);
        this.updatedAt = OptionalLong.of(time.toEpochMilli());
        return this;
    }

    public TestSession positionWithoutTime(long ms) {
        this.position = OptionalLong.of(ms);
        this.updatedAt = OptionalLong.empty();
        return this;
    }

    public TestSession rate(double value) {
        this.rate = OptionalDouble.of(value);
        return this;
    }

    public TestSession withoutRate() {
        this.rate = OptionalDouble.empty();
        return this;
    }

    public TestSession modes(boolean shuffling, RepeatMode repeating) {
        this.shuffle = Optional.of(shuffling);
        this.repeat = Optional.of(repeating);
        return this;
    }

    public TestSession controls(boolean playPause, boolean next, boolean previous, boolean seek) {
        this.controls = new PlayerControls(playPause, next, previous, seek);
        return this;
    }

    public PlayerSession build() {
        return new PlayerSession(this.ref, this.aumid, false, this.status, this.track, this.thumbnail, this.duration,
                this.position, this.updatedAt, this.rate, this.shuffle, this.repeat, this.controls);
    }
}
