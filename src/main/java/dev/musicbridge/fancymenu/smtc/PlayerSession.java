package dev.musicbridge.fancymenu.smtc;

import dev.musicbridge.fancymenu.model.PlayerControls;
import dev.musicbridge.fancymenu.model.RepeatMode;

import java.util.Optional;
import java.util.OptionalDouble;
import java.util.OptionalLong;

/**
 * One media session as the helper has reported it. Empty values are unknown to the player.
 *
 * @param aumid               the Windows id of the application
 * @param current             whether Windows considers this the main session
 * @param track               empty if the player did not answer in time; the previous track is probably still valid
 * @param hasThumbnail        whether there is a cover; only known together with the track
 * @param positionMs          position at {@code positionUpdatedAtMs}
 * @param positionUpdatedAtMs system time in milliseconds since 1970
 * @param playbackRate        1.0 is normal speed
 * @param controls            what the player accepts; the helper refuses everything else
 */
public record PlayerSession(SessionRef ref, String aumid, boolean current, Status status, Optional<Track> track,
                            boolean hasThumbnail, OptionalLong durationMs, OptionalLong positionMs,
                            OptionalLong positionUpdatedAtMs, OptionalDouble playbackRate, Optional<Boolean> shuffle,
                            Optional<RepeatMode> repeat, PlayerControls controls) {

    public enum Status {
        CLOSED, OPENED, CHANGING, STOPPED, PLAYING, PAUSED, UNKNOWN
    }

    /** @param key identifies the track, so that a cover can be matched to it */
    public record Track(String title, String artist, String album, String key) {

        /** Leaves out the texts, so that logging does not expose what the user plays. */
        @Override
        public String toString() {
            return "Track[]";
        }
    }

    public PlayerSession withStatus(Status newStatus) {
        return new PlayerSession(this.ref, this.aumid, this.current, newStatus, this.track, this.hasThumbnail,
                this.durationMs, this.positionMs, this.positionUpdatedAtMs, this.playbackRate, this.shuffle,
                this.repeat, this.controls);
    }

    /** Takes over everything that belongs to the metadata of the other session. */
    public PlayerSession withTrackOf(PlayerSession other) {
        return new PlayerSession(this.ref, this.aumid, this.current, this.status, other.track, other.hasThumbnail,
                this.durationMs, this.positionMs, this.positionUpdatedAtMs, this.playbackRate, this.shuffle,
                this.repeat, this.controls);
    }
}
