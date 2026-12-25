package dev.musicbridge.fancymenu.smtc;

import dev.musicbridge.fancymenu.model.RepeatMode;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * The connection to the media players of the computer.
 *
 * <p>All methods can be called from any thread and return immediately, except for {@link #closeAndWait}. Every future
 * is completed, at the latest when the connection is closed. A future that fails does so with a {@link HelperException}.
 * Futures complete on a thread of the connection, so continue them with the {@code ...Async} methods.
 */
public interface PlayerConnection extends AutoCloseable {

    /** Reads all media sessions. */
    CompletableFuture<List<PlayerSession>> readSessions();

    /** Reads the cover of a track. Fails with {@code TRACK_CHANGED} if the session plays another one by now. */
    CompletableFuture<CoverImage> readCover(SessionRef session, String trackKey);

    /** Success means that Windows has passed the command on, not that the player has already reacted. */
    CompletableFuture<Void> control(SessionRef session, PlayerAction action);

    /** @param position not negative */
    CompletableFuture<Void> seek(SessionRef session, Duration position);

    CompletableFuture<Void> setShuffle(SessionRef session, boolean shuffle);

    CompletableFuture<Void> setRepeat(SessionRef session, RepeatMode mode);

    HelperStatus status();

    /** Allows new attempts if the connection has failed for good. Meant for a request of the user. */
    void retry();

    /** Cancels everything that is waiting and disconnects in the background. */
    @Override
    void close();

    /** Same as {@link #close()}, but waits for the end. Never call this on the thread that renders the game. */
    void closeAndWait(Duration timeout);
}
