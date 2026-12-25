package dev.musicbridge.fancymenu.smtc;

import dev.musicbridge.fancymenu.model.RepeatMode;
import dev.musicbridge.fancymenu.smtc.HelperException.Reason;
import dev.musicbridge.fancymenu.smtc.PlayerSession.Status;
import dev.musicbridge.fancymenu.smtc.PlayerSession.Track;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.OptionalLong;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import java.util.function.Supplier;

/** Stands in for the connection to the players. It has no process and no thread, and the test decides every answer. */
public final class FakePlayers implements PlayerConnection {

    public static final String APPLE = "AppleInc.AppleMusicWin_x!App";
    public static final String SPOTIFY = "Spotify.exe";

    public final List<String> commands = new CopyOnWriteArrayList<>();
    /** The keys of the tracks whose cover was asked for. */
    public final List<String> covers = new CopyOnWriteArrayList<>();
    public final AtomicInteger reads = new AtomicInteger();
    public final AtomicInteger retries = new AtomicInteger();
    public volatile boolean closed;
    /** Whether the connection has failed for good. */
    public volatile boolean broken;
    public volatile Duration waited;

    private volatile Supplier<CompletableFuture<List<PlayerSession>>> sessions =
            () -> CompletableFuture.completedFuture(List.of());
    private volatile Supplier<CompletableFuture<Void>> commandAnswer = () -> CompletableFuture.completedFuture(null);
    private volatile Function<String, CompletableFuture<CoverImage>> coverAnswer = key -> failed(Reason.NO_COVER);

    public static PlayerSession session(String id, String aumid, Status status, String title) {
        return new PlayerSession(new SessionRef(1, id), aumid, false, status,
                Optional.of(new Track(title, "artist", "album", "key-" + title)), true, OptionalLong.of(200_000),
                OptionalLong.of(1_000), OptionalLong.empty(), OptionalDouble.of(1), Optional.empty(), Optional.empty(),
                TestSession.EVERYTHING);
    }

    public static <T> CompletableFuture<T> failed(Reason reason) {
        return CompletableFuture.failedFuture(new HelperException(reason, "test"));
    }

    public FakePlayers answer(PlayerSession... current) {
        return answer(() -> CompletableFuture.completedFuture(List.of(current)));
    }

    public FakePlayers answer(Supplier<CompletableFuture<List<PlayerSession>>> answer) {
        this.sessions = answer;
        return this;
    }

    public FakePlayers answerCommands(Supplier<CompletableFuture<Void>> answer) {
        this.commandAnswer = answer;
        return this;
    }

    /** The answer can depend on the key of the track. */
    public FakePlayers answerCovers(Function<String, CompletableFuture<CoverImage>> answer) {
        this.coverAnswer = answer;
        return this;
    }

    @Override
    public CompletableFuture<List<PlayerSession>> readSessions() {
        this.reads.incrementAndGet();
        return this.sessions.get();
    }

    @Override
    public CompletableFuture<CoverImage> readCover(SessionRef session, String trackKey) {
        this.covers.add(trackKey);
        return this.coverAnswer.apply(trackKey);
    }

    @Override
    public CompletableFuture<Void> control(SessionRef session, PlayerAction action) {
        this.commands.add(action.protocolName() + " " + session.id());
        return this.commandAnswer.get();
    }

    @Override
    public CompletableFuture<Void> seek(SessionRef session, Duration position) {
        this.commands.add("seek " + session.id() + " " + position.toMillis());
        return this.commandAnswer.get();
    }

    @Override
    public CompletableFuture<Void> setShuffle(SessionRef session, boolean shuffle) {
        this.commands.add("shuffle " + session.id() + " " + shuffle);
        return this.commandAnswer.get();
    }

    @Override
    public CompletableFuture<Void> setRepeat(SessionRef session, RepeatMode mode) {
        this.commands.add("repeat " + session.id() + " " + mode);
        return this.commandAnswer.get();
    }

    @Override
    public HelperStatus status() {
        return this.broken ? new HelperStatus(HelperStatus.State.FAILED, Optional.of(Reason.BLOCKED))
                : new HelperStatus(this.closed ? HelperStatus.State.CLOSED : HelperStatus.State.RUNNING, Optional.empty());
    }

    @Override
    public void retry() {
        this.retries.incrementAndGet();
    }

    @Override
    public void close() {
        this.closed = true;
    }

    @Override
    public void closeAndWait(Duration timeout) {
        this.closed = true;
        this.waited = timeout;
    }
}
