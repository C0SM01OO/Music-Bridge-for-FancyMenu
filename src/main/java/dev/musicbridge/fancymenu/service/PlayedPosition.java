package dev.musicbridge.fancymenu.service;

import dev.musicbridge.fancymenu.service.PlayerTracker.Moment;
import dev.musicbridge.fancymenu.smtc.PlayerSession;
import dev.musicbridge.fancymenu.smtc.PlayerSession.Status;
import dev.musicbridge.fancymenu.smtc.PlayerSession.Track;

import java.util.Optional;
import java.util.OptionalLong;

/**
 * Calculates the position of one session between the reports of the player.
 *
 * <p>Players report a position together with the time it belongs to. Some do so every second, others only when the
 * track changes or the user jumps. A pause without a new report must not count as playing time, so the calculation
 * begins anew whenever the speed changes.
 *
 * @param track       the report belongs to this track
 * @param reportedMs  what the player has reported
 * @param updatedAtMs when it did so, by the system clock
 * @param positionMs  the position at {@code sinceMs}
 * @param sinceMs     by the clock that never jumps
 * @param speed       0 unless the player is playing
 */
record PlayedPosition(Optional<Track> track, long reportedMs, OptionalLong updatedAtMs, long positionMs, long sinceMs,
                      double speed) {

    private static final double NORMAL_SPEED = 1.0;

    /**
     * @param previous what was known about the same session before, or null
     * @param session  must have a position
     * @param readAt   when the session was read
     */
    static PlayedPosition of(PlayedPosition previous, PlayerSession session, Moment readAt) {
        long reported = session.positionMs().orElseThrow();
        double speed = session.status() == Status.PLAYING ? session.playbackRate().orElse(NORMAL_SPEED) : 0;
        if (previous != null && previous.isSameReport(session)) {
            return previous.speed == speed ? previous : new PlayedPosition(previous.track, reported,
                    previous.updatedAtMs, previous.at(readAt.ms()), readAt.ms(), speed);
        }
        long now = readAt.wall().toEpochMilli();
        // The clock may have been set back since the report.
        long age = Math.max(0, now - session.positionUpdatedAtMs().orElse(now));
        return new PlayedPosition(session.track(), reported, session.positionUpdatedAtMs(), reported,
                readAt.ms() - age, speed);
    }

    /** Without a time nobody can tell whether the player has confirmed the position or not reported anything new. */
    private boolean isSameReport(PlayerSession session) {
        return this.updatedAtMs.isPresent() && this.updatedAtMs.equals(session.positionUpdatedAtMs())
                && this.reportedMs == session.positionMs().orElseThrow() && this.track.equals(session.track());
    }

    long at(long ms) {
        return this.positionMs + (long) (Math.max(0, ms - this.sinceMs) * this.speed);
    }
}
