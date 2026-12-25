package dev.musicbridge.fancymenu.service;

import dev.musicbridge.fancymenu.config.BridgeConfig;
import dev.musicbridge.fancymenu.config.NoSessionBehavior;
import dev.musicbridge.fancymenu.model.MusicSource;
import dev.musicbridge.fancymenu.model.MusicState;
import dev.musicbridge.fancymenu.model.PlaybackStatus;
import dev.musicbridge.fancymenu.model.PlayerControls;
import dev.musicbridge.fancymenu.service.SourceSelector.Candidate;
import dev.musicbridge.fancymenu.smtc.PlayerSession;
import dev.musicbridge.fancymenu.smtc.PlayerSession.Status;
import dev.musicbridge.fancymenu.smtc.PlayerSession.Track;
import dev.musicbridge.fancymenu.smtc.SessionRef;

import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;

/**
 * Turns the answers of the helper into the state that is shown. Has no threads and no clock of its own, and belongs
 * to a single thread.
 */
final class PlayerTracker {

    /** The last state stays valid for this long while the helper does not answer, for example during a restart. */
    static final long MAX_GAP_MS = 10_000;

    /**
     * Apple Music reports whole seconds, but slightly less than one per second. Calculated positions would therefore
     * jump back by some milliseconds again and again. Real jumps are larger than this.
     */
    static final long MAX_JITTER_MS = 1_000;

    private static final long NEVER = Long.MIN_VALUE;

    private final Function<String, Optional<MusicSource>> sourceOf;
    private final SourceSelector selector = new SourceSelector();

    private List<Candidate> candidates = List.of();
    private final Map<SessionRef, PlayedPosition> positions = new HashMap<>();
    private Moment readAt;
    private long failingSince = NEVER;

    private SessionRef shownSession;
    private Optional<Track> shownTrack = Optional.empty();
    private long shownPositionMs;
    private MusicState lastState;

    /**
     * The same point in time on two clocks.
     *
     * @param ms   never jumps; used for every duration
     * @param wall the system time; used to understand the time stamps of the player
     */
    record Moment(long ms, Instant wall) {

        static Moment now() {
            return new Moment(System.nanoTime() / 1_000_000, Instant.now());
        }
    }

    /** @param sourceOf recognises players by their application id; sessions of other applications are ignored */
    PlayerTracker(Function<String, Optional<MusicSource>> sourceOf) {
        this.sourceOf = sourceOf;
    }

    void onSessions(List<PlayerSession> sessions, Moment now) {
        this.candidates = sessions.stream()
                .flatMap(session -> this.sourceOf.apply(session.aumid())
                        .map(source -> new Candidate(completed(session), source)).stream())
                .toList();
        updatePositions(now);
        this.readAt = now;
        this.failingSince = NEVER;
    }

    private void updatePositions(Moment now) {
        Set<SessionRef> known = new HashSet<>();
        // The selection can hold on to the shown session for a moment after it has vanished.
        known.add(this.shownSession);
        for (Candidate candidate : this.candidates) {
            PlayerSession session = candidate.session();
            if (session.positionMs().isPresent()) {
                PlayedPosition previous = this.positions.get(session.ref());
                this.positions.put(session.ref(), PlayedPosition.of(previous, session, now));
                known.add(session.ref());
            }
        }
        this.positions.keySet().retainAll(known);
    }

    void onFailure(Moment now) {
        if (this.failingSince == NEVER) {
            this.failingSince = now.ms();
        }
    }

    /** Fills in what the player did not report in time from the previous answer about the same session. */
    private PlayerSession completed(PlayerSession session) {
        Optional<PlayerSession> previous = this.candidates.stream().map(Candidate::session)
                .filter(old -> old.ref().equals(session.ref())).findAny();
        PlayerSession result = session;
        if (session.track().isEmpty() && previous.isPresent()) {
            result = result.withTrackOf(previous.get());
        }
        if (session.status() == Status.CHANGING) {
            // A short moment between two tracks. Nobody has pressed pause.
            result = result.withStatus(previous.map(PlayerSession::status).orElse(Status.UNKNOWN));
        }
        return result;
    }

    /** The player that is shown right now. Commands go to this one. */
    Optional<Candidate> selected(BridgeConfig config, Moment now) {
        boolean lost = this.failingSince != NEVER && now.ms() - this.failingSince >= MAX_GAP_MS;
        return this.selector.update(lost ? List.of() : this.candidates, config.source(), now.ms());
    }

    boolean selectNext(BridgeConfig config) {
        return this.selector.selectNext(this.candidates, config.source());
    }

    boolean select(MusicSource source) {
        return this.selector.select(source, this.candidates);
    }

    void selectAutomatically() {
        this.selector.selectAutomatically();
    }

    MusicState state(BridgeConfig config, Moment now) {
        Optional<Candidate> selected = selected(config, now);
        if (selected.isPresent()) {
            this.lastState = describe(selected.get(), config, now);
            return this.lastState;
        }
        this.shownSession = null;
        if (config.behavior().noSession() == NoSessionBehavior.KEEP_LAST_TRACK && this.lastState != null
                && this.lastState.hasTrack()) {
            return stopped(this.lastState, now);
        }
        return MusicState.unavailable(now.wall());
    }

    private MusicState describe(Candidate selected, BridgeConfig config, Moment now) {
        PlayerSession session = selected.session();
        MusicState.Builder state = MusicState.builder(session.ref().toString(), session.aumid(),
                status(session.status()), now.wall()).controls(session.controls()).coverAvailable(session.hasThumbnail());
        session.track().ifPresent(track -> {
            TrackTexts texts = TrackTexts.of(track);
            if (selected.source() == MusicSource.APPLE_MUSIC && config.display().splitArtistAlbum()) {
                texts = texts.withSeparateAlbum();
            }
            state.title(texts.title()).artist(texts.artist()).album(texts.album());
        });
        session.durationMs().ifPresent(duration -> state.duration(Duration.ofMillis(duration)));
        session.playbackRate().ifPresent(state::playbackRate);
        session.shuffle().ifPresent(state::shuffle);
        session.repeat().ifPresent(state::repeat);
        if (session.positionMs().isPresent()) {
            long reported = session.positionMs().getAsLong();
            state.reportedPosition(Duration.ofMillis(Math.min(reported, session.durationMs().orElse(reported))));
            state.position(Duration.ofMillis(positionMs(session, config.display().interpolatePosition(), now)));
        }
        return state.build();
    }

    private long positionMs(PlayerSession session, boolean interpolate, Moment now) {
        // Missing if the session was chosen and vanished before it could be shown.
        long position = this.positions.computeIfAbsent(session.ref(), ref -> PlayedPosition.of(null, session, this.readAt))
                .at(interpolate ? now.ms() : this.readAt.ms());
        boolean sameTrack = session.ref().equals(this.shownSession) && session.track().equals(this.shownTrack);
        if (sameTrack && position < this.shownPositionMs && this.shownPositionMs - position < MAX_JITTER_MS) {
            position = this.shownPositionMs;
        }
        position = Math.min(position, session.durationMs().orElse(Long.MAX_VALUE));
        this.shownSession = session.ref();
        this.shownTrack = session.track();
        this.shownPositionMs = position;
        return position;
    }

    private static PlaybackStatus status(Status status) {
        return switch (status) {
            case PLAYING -> PlaybackStatus.PLAYING;
            case PAUSED -> PlaybackStatus.PAUSED;
            case STOPPED, OPENED, CLOSED -> PlaybackStatus.STOPPED;
            case CHANGING, UNKNOWN -> PlaybackStatus.UNKNOWN;
        };
    }

    private static MusicState stopped(MusicState state, Moment now) {
        return new MusicState(PlaybackStatus.STOPPED, state.sessionId(), state.sourceId(), state.title(),
                state.artist(), state.album(), state.position(), state.reportedPosition(), state.duration(),
                state.playbackRate(), state.shuffle(), state.repeat(), state.volume(), PlayerControls.NONE,
                state.coverAvailable(), state.cover(), now.wall());
    }
}
