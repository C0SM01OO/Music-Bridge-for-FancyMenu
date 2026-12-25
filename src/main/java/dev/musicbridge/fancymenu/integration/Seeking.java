package dev.musicbridge.fancymenu.integration;

import dev.musicbridge.fancymenu.model.MusicState;
import dev.musicbridge.fancymenu.model.PlayerControls;
import dev.musicbridge.fancymenu.service.CommandResult;
import dev.musicbridge.fancymenu.service.MusicService;
import net.minecraft.Util;
import net.minecraft.util.Mth;

import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Jumps to another position of the track. Players need a moment until they report it. Until then, the chosen one is shown,
 * but not if it is known that the jump has failed.
 */
final class Seeking {

    /** How far around the bar a click still counts, in units. The bar alone would be hard to hit. */
    static final int BAR_MARGIN = 2;
    static final String LOCKED = MusicPlayerElement.TEXTS + "seek_locked";
    private static final int REPORT_MS = 1_000;

    private final MusicService music;
    private final CommandLog log = new CommandLog("fmmb_seek");
    /** Empty as long as nobody has used the bar. The answer comes from another thread. */
    private final AtomicReference<Jump> last = new AtomicReference<>();
    /** The track whose bar the mouse holds, or null. */
    private Track held;

    /** @param end the duration of the track to which the position belongs */
    private record Jump(Duration position, Duration end, long timeMs) {
    }

    private record Track(Optional<String> session, Optional<String> title, Optional<String> artist,
                         Optional<Duration> duration) {

        static Track of(MusicState state) {
            return new Track(state.sessionId(), state.title(), state.artist(), state.duration());
        }
    }

    Seeking(MusicService music) {
        this.music = music;
    }

    /** Whether to tell the user that the app does not want this. If it accepts nothing at all, it is not running any more. */
    static boolean isRefused(PlayerControls controls) {
        return !controls.seek() && !controls.equals(PlayerControls.NONE);
    }

    Optional<Duration> position(MusicState state) {
        Jump jump = this.last.get();
        boolean isNew = jump != null && Util.getMillis() - jump.timeMs() < REPORT_MS
                && state.duration().equals(Optional.of(jump.end()));
        return isNew ? Optional.of(jump.position()) : state.position();
    }

    /**
     * The mouse is pressed on the bar.
     *
     * @param share of the bar, from 0 to 1. Outside of the bar, its ends count.
     */
    void press(MusicState state, double share) {
        this.held = Track.of(state);
        jump(state, share);
    }

    /**
     * The mouse moves and is still pressed. If the next track has begun meanwhile, nothing happens until the next click.
     * Otherwise, whoever moves the bar to its end would skip that track as well.
     */
    void drag(MusicState state, double share) {
        if (!Track.of(state).equals(this.held)) {
            this.held = null;
        } else if (state.controls().seek()) {
            jump(state, share);
        }
    }

    void release() {
        this.held = null;
    }

    private void jump(MusicState state, double share) {
        if (state.duration().isEmpty()) {
            return;
        }
        Duration end = state.duration().get();
        Jump jump = new Jump(Duration.ofMillis(Math.round(Mth.clamp(share, 0, 1) * end.toMillis())), end,
                Util.getMillis());
        this.last.set(jump);
        CompletableFuture<CommandResult> answer = this.music.seek(jump.position());
        this.log.follow(answer);
        answer.thenAccept(result -> {
            if (result != CommandResult.ACCEPTED) {
                // Not if there is already a newer one.
                this.last.compareAndSet(jump, null);
            }
        });
    }
}
