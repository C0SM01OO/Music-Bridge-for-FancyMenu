package dev.musicbridge.fancymenu.service;

import dev.musicbridge.fancymenu.config.BridgeConfig;
import dev.musicbridge.fancymenu.config.SourceMode;
import dev.musicbridge.fancymenu.model.MusicSource;
import dev.musicbridge.fancymenu.smtc.PlayerSession;
import dev.musicbridge.fancymenu.smtc.PlayerSession.Status;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.stream.Stream;

/**
 * Decides which player is shown. Has no threads and no clock of its own, and belongs to a single thread.
 *
 * <p>A playing session is better than a paused one, and a paused one is better than the rest. If that is equal, the
 * preferred source is better. With {@link SourceMode#MAIN_PLAYER}, the order of the user decides between players that
 * play. Everything else does not justify a change: the selected player stays. The order then only decides if nothing is
 * selected yet.
 *
 * <p>Flicker is avoided in two ways: another player has to be the better one for a while, and a session that vanishes
 * is kept for a while, because players sometimes create a new one for the next track.
 *
 * <p>The user can choose a player. This choice comes before everything else. If that player ends, the automatic choice
 * takes over until the player is back.
 */
final class SourceSelector {

    /** A session of a known player. */
    record Candidate(PlayerSession session, MusicSource source) {
    }

    private static final long NEVER = Long.MIN_VALUE;

    private Candidate selected;
    /** Recognises the player the user has chosen. It is null if the choice is automatic. */
    private Predicate<Candidate> wanted;
    private long missingSince = NEVER;
    private long inferiorSince = NEVER;

    /**
     * @param candidates all sessions that exist right now
     * @param nowMs      a clock that never jumps
     */
    Optional<Candidate> update(List<Candidate> candidates, BridgeConfig.Source config, long nowMs) {
        if (this.selected != null) {
            Optional<Candidate> same = findSelected(candidates);
            if (same.isPresent()) {
                this.selected = same.get();
                this.missingSince = NEVER;
            } else {
                this.missingSince = this.missingSince == NEVER ? nowMs : this.missingSince;
                if (nowMs - this.missingSince < config.stateHoldMs()) {
                    return Optional.of(this.selected);
                }
                select(null);
            }
        }
        if (!isWanted(this.selected)) {
            Optional<Candidate> returned = mostActive(candidates.stream().filter(this::isWanted));
            if (returned.isPresent()) {
                select(returned.get());
            } else {
                selectAutomatically(candidates, config, nowMs);
            }
        }
        return Optional.ofNullable(this.selected);
    }

    private void selectAutomatically(List<Candidate> candidates, BridgeConfig.Source config, long nowMs) {
        List<Candidate> allowed = config.autoSelect() ? candidates
                : candidates.stream().filter(candidate -> isPreferred(candidate, config)).toList();
        Comparator<Candidate> quality = Comparator.<Candidate>comparingInt(candidate -> activity(candidate.session()))
                .thenComparing(candidate -> !isPreferred(candidate, config))
                .thenComparingInt(candidate -> rank(candidate, config));
        Optional<Candidate> best = allowed.stream().min(quality
                .thenComparingInt(candidate -> config.tieBreakOrder().indexOf(candidate.source()))
                .thenComparing(candidate -> !candidate.session().current()));

        if (this.selected == null || !allowed.contains(this.selected)) {
            select(best.orElse(null));
        } else if (quality.compare(best.orElseThrow(), this.selected) >= 0) {
            this.inferiorSince = NEVER;
        } else {
            this.inferiorSince = this.inferiorSince == NEVER ? nowMs : this.inferiorSince;
            if (nowMs - this.inferiorSince >= config.switchDelayMs()) {
                select(best.get());
            }
        }
    }

    /** Selects the next player on behalf of the user. Returns false if there is no other one. */
    boolean selectNext(List<Candidate> candidates, BridgeConfig.Source config) {
        // Windows reports the sessions in any order. Without a fixed one some could never be reached.
        List<Candidate> ordered = candidates.stream()
                .sorted(Comparator
                        .<Candidate>comparingInt(candidate -> config.tieBreakOrder().indexOf(candidate.source()))
                        .thenComparing(candidate -> candidate.session().aumid())
                        .thenComparing(candidate -> candidate.session().ref().id()))
                .toList();
        int current = this.selected == null ? -1 : findSelected(ordered).map(ordered::indexOf).orElse(-1);
        if (ordered.isEmpty() || ordered.size() == 1 && current == 0) {
            return false;
        }
        Candidate next = ordered.get((current + 1) % ordered.size());
        this.wanted = candidate -> candidate.session().aumid().equals(next.session().aumid());
        select(next);
        return true;
    }

    /** Selects a certain player on behalf of the user. Returns false and changes nothing if it has no session. */
    boolean select(MusicSource source, List<Candidate> candidates) {
        Predicate<Candidate> choice = candidate -> candidate.source() == source;
        Optional<Candidate> best = mostActive(candidates.stream().filter(choice));
        best.ifPresent(candidate -> {
            this.wanted = choice;
            select(candidate);
        });
        return best.isPresent();
    }

    /** Forgets the choice of the user. */
    void selectAutomatically() {
        this.wanted = null;
    }

    private boolean isWanted(Candidate candidate) {
        return candidate != null && this.wanted != null && this.wanted.test(candidate);
    }

    private static Optional<Candidate> mostActive(Stream<Candidate> candidates) {
        return candidates.min(Comparator.<Candidate>comparingInt(candidate -> activity(candidate.session()))
                .thenComparing(candidate -> !candidate.session().current()));
    }

    private void select(Candidate candidate) {
        this.selected = candidate;
        this.missingSince = NEVER;
        this.inferiorSince = NEVER;
    }

    /**
     * Finds the selected session again. If it is gone, another session of the same application takes its place. That
     * happens when a player creates a new session and after a restart of the helper, which assigns new ids.
     */
    private Optional<Candidate> findSelected(List<Candidate> candidates) {
        PlayerSession old = this.selected.session();
        return candidates.stream()
                .filter(candidate -> candidate.session().aumid().equals(old.aumid()))
                .min(Comparator.<Candidate, Boolean>comparing(candidate -> !candidate.session().ref().equals(old.ref()))
                        .thenComparing(candidate -> !candidate.session().track().equals(old.track()))
                        .thenComparingInt(candidate -> activity(candidate.session())));
    }

    private static boolean isPreferred(Candidate candidate, BridgeConfig.Source config) {
        return config.preferred().filter(source -> source == candidate.source()).isPresent();
    }

    /**
     * The smaller, the better. Players that do not play are all equal: whoever pauses the browser wants to continue
     * there and not see another player.
     */
    private static int rank(Candidate candidate, BridgeConfig.Source config) {
        boolean matters = config.mode() == SourceMode.MAIN_PLAYER && candidate.session().status() == Status.PLAYING;
        return matters ? config.tieBreakOrder().indexOf(candidate.source()) : 0;
    }

    /** The smaller, the better. */
    private static int activity(PlayerSession session) {
        return switch (session.status()) {
            case PLAYING -> 0;
            case PAUSED -> 1;
            case STOPPED, OPENED, CHANGING, UNKNOWN -> 2;
            // Only a remainder. Windows removes it soon.
            case CLOSED -> 3;
        };
    }
}
