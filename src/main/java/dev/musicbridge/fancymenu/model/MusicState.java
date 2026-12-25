package dev.musicbridge.fancymenu.model;

import dev.musicbridge.fancymenu.validation.Checks;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalDouble;

/**
 * An immutable, always consistent snapshot of the player.
 *
 * <p>Unknown information is an empty {@link Optional}, never null or a magic number. Invalid values are rejected with
 * an exception instead of being silently repaired. Two inputs are treated as "unknown" on purpose: blank track texts
 * and a duration of zero, which is how Windows reports a missing duration.
 *
 * <p>Without a session everything else is unknown as well; see {@link #unavailable(Instant)}.
 *
 * @param status           what the player is doing
 * @param sessionId        identifies the media session; present exactly when {@code sourceId} is
 * @param sourceId         identifies the application that owns the session
 * @param title            track title
 * @param artist           track artist
 * @param album            track album
 * @param position         estimated playback position at {@code updatedAt}; never beyond a known duration
 * @param reportedPosition the last position the player itself has reported; {@code position} continues from it
 * @param duration         track length; always longer than zero when present
 * @param playbackRate     1.0 is normal speed
 * @param shuffle          whether the player picks the tracks at random
 * @param repeat           what happens at the end of the track or list
 * @param volume           player volume from 0.0 to 1.0
 * @param controls         what the player accepts at the moment
 * @param coverAvailable   whether the player offers a cover image
 * @param cover            image source of the finished cover for layouts; empty until it is ready
 * @param updatedAt        when this information was read
 */
public record MusicState(
        PlaybackStatus status,
        Optional<String> sessionId,
        Optional<String> sourceId,
        Optional<String> title,
        Optional<String> artist,
        Optional<String> album,
        Optional<Duration> position,
        Optional<Duration> reportedPosition,
        Optional<Duration> duration,
        OptionalDouble playbackRate,
        Optional<Boolean> shuffle,
        Optional<RepeatMode> repeat,
        OptionalDouble volume,
        PlayerControls controls,
        boolean coverAvailable,
        Optional<String> cover,
        Instant updatedAt
) {

    public static final int MAX_TEXT_LENGTH = 1024;
    public static final int MAX_ID_LENGTH = 512;

    public MusicState {
        Objects.requireNonNull(status, "status");
        Objects.requireNonNull(sessionId, "sessionId").ifPresent(id -> Checks.identifier("sessionId", id, MAX_ID_LENGTH));
        Objects.requireNonNull(sourceId, "sourceId").ifPresent(id -> Checks.identifier("sourceId", id, MAX_ID_LENGTH));
        title = trackText("title", title);
        artist = trackText("artist", artist);
        album = trackText("album", album);
        Objects.requireNonNull(duration, "duration").ifPresent(value -> Checks.nonNegative("duration", value));
        duration = duration.filter(value -> !value.isZero());
        checkPosition("position", position, duration);
        checkPosition("reportedPosition", reportedPosition, duration);
        Objects.requireNonNull(playbackRate, "playbackRate").ifPresent(value -> Checks.positive("playbackRate", value));
        Objects.requireNonNull(shuffle, "shuffle");
        Objects.requireNonNull(repeat, "repeat");
        Objects.requireNonNull(volume, "volume");
        if (volume.isPresent()) {
            volume = OptionalDouble.of(Checks.unitInterval("volume", volume.getAsDouble()));
        }
        Objects.requireNonNull(controls, "controls");
        Objects.requireNonNull(cover, "cover").ifPresent(value -> Checks.identifier("cover", value, MAX_ID_LENGTH));
        Objects.requireNonNull(updatedAt, "updatedAt");

        if (sessionId.isPresent() != sourceId.isPresent()) {
            throw new IllegalArgumentException("sessionId and sourceId must be present together");
        }
        if (sessionId.isEmpty() && (status != PlaybackStatus.UNKNOWN || coverAvailable || cover.isPresent()
                || title.isPresent() || artist.isPresent() || album.isPresent() || position.isPresent()
                || reportedPosition.isPresent() || duration.isPresent() || playbackRate.isPresent()
                || shuffle.isPresent() || repeat.isPresent() || volume.isPresent()
                || !controls.equals(PlayerControls.NONE))) {
            throw new IllegalArgumentException("A state without a session must not carry playback information");
        }
    }

    /** The state to use when there is no media session. */
    public static MusicState unavailable(Instant updatedAt) {
        return new MusicState(PlaybackStatus.UNKNOWN, Optional.empty(), Optional.empty(), Optional.empty(),
                Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(),
                OptionalDouble.empty(), Optional.empty(), Optional.empty(), OptionalDouble.empty(), PlayerControls.NONE,
                false, Optional.empty(), updatedAt);
    }

    /** Starts a state for an existing session. Everything that is not set afterwards stays unknown. */
    public static Builder builder(String sessionId, String sourceId, PlaybackStatus status, Instant updatedAt) {
        return new Builder(sessionId, sourceId, status, updatedAt);
    }

    public boolean isPlaying() {
        return this.status == PlaybackStatus.PLAYING;
    }

    /** Whether a track is known. A session can play without reporting a title. */
    public boolean hasTrack() {
        return this.title.isPresent();
    }

    public boolean hasDuration() {
        return this.duration.isPresent();
    }

    /** Playback progress from 0.0 to 1.0, or empty when the position or the duration is unknown. */
    public OptionalDouble getProgress() {
        if (this.position.isEmpty() || this.duration.isEmpty()) {
            return OptionalDouble.empty();
        }
        // The duration is never zero here, and seconds as double cannot overflow for any Duration.
        return OptionalDouble.of(Math.min(1.0, seconds(this.position.get()) / seconds(this.duration.get())));
    }

    /** Time left in the track, or empty when the position or the duration is unknown. */
    public Optional<Duration> getRemainingTime() {
        return this.duration.flatMap(total -> this.position.map(total::minus));
    }

    /** The same state with another cover. */
    public MusicState withCover(Optional<String> newCover) {
        return new MusicState(this.status, this.sessionId, this.sourceId, this.title, this.artist, this.album,
                this.position, this.reportedPosition, this.duration, this.playbackRate, this.shuffle, this.repeat,
                this.volume, this.controls, this.coverAvailable, newCover, this.updatedAt);
    }

    /**
     * Leaves out the track texts, the session id and the name of the cover, so that logging a state does not expose what
     * the user plays.
     */
    @Override
    public String toString() {
        return "MusicState[status=" + this.status
                + ", source=" + this.sourceId.orElse("none")
                + ", hasTrack=" + hasTrack()
                + ", position=" + this.position.map(Duration::toString).orElse("unknown")
                + ", duration=" + this.duration.map(Duration::toString).orElse("unknown")
                + ", playbackRate=" + text(this.playbackRate)
                + ", shuffle=" + this.shuffle.map(String::valueOf).orElse("unknown")
                + ", repeat=" + this.repeat.map(String::valueOf).orElse("unknown")
                + ", volume=" + text(this.volume)
                + ", controls=" + this.controls
                + ", coverAvailable=" + this.coverAvailable
                + ", hasCover=" + this.cover.isPresent()
                + ", updatedAt=" + this.updatedAt + "]";
    }

    private static Optional<String> trackText(String name, Optional<String> value) {
        Objects.requireNonNull(value, name).ifPresent(text -> Checks.text(name, text, MAX_TEXT_LENGTH));
        return value.filter(text -> !text.isBlank());
    }

    private static void checkPosition(String name, Optional<Duration> position, Optional<Duration> duration) {
        Objects.requireNonNull(position, name).ifPresent(value -> Checks.nonNegative(name, value));
        if (position.isPresent() && duration.isPresent() && position.get().compareTo(duration.get()) > 0) {
            throw new IllegalArgumentException(
                    name + " " + position.get() + " is beyond the duration " + duration.get());
        }
    }

    private static double seconds(Duration value) {
        return value.getSeconds() + value.getNano() / 1_000_000_000.0;
    }

    private static String text(OptionalDouble value) {
        return value.isPresent() ? String.valueOf(value.getAsDouble()) : "unknown";
    }

    /** Collects the optional parts of a {@link MusicState}. All validation happens in {@link #build()}. */
    public static final class Builder {

        private final String sessionId;
        private final String sourceId;
        private final PlaybackStatus status;
        private final Instant updatedAt;
        private Optional<String> title = Optional.empty();
        private Optional<String> artist = Optional.empty();
        private Optional<String> album = Optional.empty();
        private Optional<Duration> position = Optional.empty();
        private Optional<Duration> reportedPosition = Optional.empty();
        private Optional<Duration> duration = Optional.empty();
        private OptionalDouble playbackRate = OptionalDouble.empty();
        private Optional<Boolean> shuffle = Optional.empty();
        private Optional<RepeatMode> repeat = Optional.empty();
        private OptionalDouble volume = OptionalDouble.empty();
        private PlayerControls controls = PlayerControls.NONE;
        private boolean coverAvailable;
        private Optional<String> cover = Optional.empty();

        private Builder(String sessionId, String sourceId, PlaybackStatus status, Instant updatedAt) {
            this.sessionId = Objects.requireNonNull(sessionId, "sessionId");
            this.sourceId = Objects.requireNonNull(sourceId, "sourceId");
            this.status = Objects.requireNonNull(status, "status");
            this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt");
        }

        public Builder title(String value) {
            this.title = Optional.of(value);
            return this;
        }

        public Builder artist(String value) {
            this.artist = Optional.of(value);
            return this;
        }

        public Builder album(String value) {
            this.album = Optional.of(value);
            return this;
        }

        public Builder position(Duration value) {
            this.position = Optional.of(value);
            return this;
        }

        public Builder reportedPosition(Duration value) {
            this.reportedPosition = Optional.of(value);
            return this;
        }

        public Builder duration(Duration value) {
            this.duration = Optional.of(value);
            return this;
        }

        public Builder playbackRate(double value) {
            this.playbackRate = OptionalDouble.of(value);
            return this;
        }

        public Builder shuffle(boolean value) {
            this.shuffle = Optional.of(value);
            return this;
        }

        public Builder repeat(RepeatMode value) {
            this.repeat = Optional.of(value);
            return this;
        }

        public Builder volume(double value) {
            this.volume = OptionalDouble.of(value);
            return this;
        }

        public Builder controls(PlayerControls value) {
            this.controls = value;
            return this;
        }

        public Builder coverAvailable(boolean value) {
            this.coverAvailable = value;
            return this;
        }

        public Builder cover(String value) {
            this.cover = Optional.of(value);
            return this;
        }

        public MusicState build() {
            return new MusicState(this.status, Optional.of(this.sessionId), Optional.of(this.sourceId), this.title,
                    this.artist, this.album, this.position, this.reportedPosition, this.duration, this.playbackRate,
                    this.shuffle, this.repeat, this.volume, this.controls, this.coverAvailable, this.cover, this.updatedAt);
        }
    }
}
