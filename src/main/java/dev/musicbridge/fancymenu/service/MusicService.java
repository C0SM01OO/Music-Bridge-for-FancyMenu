package dev.musicbridge.fancymenu.service;

import com.mojang.logging.LogUtils;
import dev.musicbridge.fancymenu.config.BridgeConfig;
import dev.musicbridge.fancymenu.cover.CoverLoader;
import dev.musicbridge.fancymenu.model.MusicSource;
import dev.musicbridge.fancymenu.model.MusicState;
import dev.musicbridge.fancymenu.model.RepeatMode;
import dev.musicbridge.fancymenu.service.PlayerTracker.Moment;
import dev.musicbridge.fancymenu.service.SourceSelector.Candidate;
import dev.musicbridge.fancymenu.smtc.HelperStatus;
import dev.musicbridge.fancymenu.smtc.PlayerAction;
import dev.musicbridge.fancymenu.smtc.PlayerConnection;
import dev.musicbridge.fancymenu.smtc.PlayerSession;
import dev.musicbridge.fancymenu.smtc.SessionRef;
import org.slf4j.Logger;

import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Keeps the state of the music player up to date and passes commands on to it.
 *
 * <p>Every method can be called from any thread, also from the one that renders the game, and returns immediately. The
 * only exception is {@link #closeAndWait}. The work is done by one thread of this class and by the connection.
 */
public final class MusicService implements AutoCloseable {

    /** Faster clicks are usually accidents. */
    static final int MIN_COMMAND_INTERVAL_MS = 250;
    /** Players need a moment until they report what a command has changed. */
    static final int READ_AFTER_COMMAND_MS = 300;
    /** Until then players have reported where they are after a jump. */
    static final int JUMP_LIFETIME_MS = 1_000;
    /** Until then players have reported a new mode for shuffle or repeat. */
    static final int MODE_LIFETIME_MS = 2_000;
    /** How often a mod that is turned off looks whether it has been turned on again. */
    static final int DISABLED_INTERVAL_MS = 1_000;

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final long NOT_REQUESTED = Long.MAX_VALUE;
    /** Long ago, but far enough from the smallest number to calculate with it. */
    private static final long NEVER = Long.MIN_VALUE / 2;

    private final Supplier<BridgeConfig> config;
    private final Supplier<? extends PlayerConnection> connector;
    private final Supplier<Moment> clock;
    private final ScheduledThreadPoolExecutor worker;
    /** Only used by the worker thread, apart from the methods that allow more. */
    private final CoverLoader covers;

    private final Object lock = new Object();
    private boolean started;
    private ScheduledFuture<?> nextUpdate;

    private volatile boolean closed;
    private volatile PlayerConnection connection;
    private volatile MusicState state;

    // Only used by the worker thread.
    private PlayerTracker tracker = new PlayerTracker(KnownPlayers::sourceOf);
    private boolean reading;
    private long lastReadMs = NEVER;
    private long requestedReadMs = NOT_REQUESTED;
    private long lastCommandMs = NEVER;
    private Jump lastJump;
    /** The same as the last jump, as long as it has not been sent. */
    private Jump waitingJump;
    private Mode<Boolean> lastShuffle;
    private Mode<RepeatMode> lastRepeat;
    private String lastProblem = "";
    private String lastDescription = "";

    /** @param result what whoever has asked for the jump waits for */
    private record Jump(PlayerSession session, Duration position, long atMs, CompletableFuture<CommandResult> result) {

        boolean isIn(PlayerSession other) {
            return this.session.ref().equals(other.ref()) && this.session.track().equals(other.track());
        }
    }

    /** What the user has asked for last. */
    private record Mode<T>(SessionRef session, T value, long atMs, CompletableFuture<Void> answer) {
    }

    /**
     * @param config    the current settings; asked again and again, so that changes take effect immediately
     * @param connector connects to the players; asked for a new connection each time the mod is turned on
     * @param covers    creates the place for the covers; asked again when the settings for covers change
     */
    public MusicService(Supplier<BridgeConfig> config, Supplier<? extends PlayerConnection> connector,
                        CoverLoader.Factory covers) {
        this(config, connector, covers, Moment::now);
    }

    MusicService(Supplier<BridgeConfig> config, Supplier<? extends PlayerConnection> connector,
                 CoverLoader.Factory covers, Supplier<Moment> clock) {
        this.config = Objects.requireNonNull(config, "config");
        this.connector = Objects.requireNonNull(connector, "connector");
        this.clock = clock;
        this.state = MusicState.unavailable(clock.get().wall());
        this.worker = new ScheduledThreadPoolExecutor(1, task -> {
            Thread thread = new Thread(task, "fmmb-service");
            thread.setDaemon(true);
            return thread;
        });
        this.worker.setRemoveOnCancelPolicy(true);
        this.covers = new CoverLoader(covers, this.worker, this::updateSoon);
    }

    /** Begins to read the players. Only the first call has an effect. */
    public void start() {
        synchronized (this.lock) {
            if (!this.started && !this.closed) {
                this.started = true;
                this.worker.execute(this::update);
            }
        }
    }

    // --- what is playing ---

    /** What was known a moment ago. Never null. */
    public MusicState state() {
        return this.state;
    }

    /** The image source layouts should use while the state has no cover. It shows nothing and may be empty. */
    public String noCover() {
        return this.covers.none();
    }

    /** Whether the connection to the players works. */
    public HelperStatus helperStatus() {
        PlayerConnection current = this.connection;
        return current != null ? current.status()
                : new HelperStatus(this.closed ? HelperStatus.State.CLOSED : HelperStatus.State.IDLE, Optional.empty());
    }

    /**
     * Reads the players and the current cover as soon as possible, and tries again to connect to the players if that has
     * failed for good.
     */
    public void refresh() {
        onWorker(false, () -> {
            if (this.connection != null) {
                this.connection.retry();
            }
            this.covers.retry();
            this.requestedReadMs = this.clock.get().ms();
            return CompletableFuture.completedFuture(true);
        }).thenRun(this::updateSoon);
    }

    // --- commands ---

    /** Sends a command to the player that is shown. The future never fails. */
    public CompletableFuture<CommandResult> control(PlayerAction action) {
        return command((players, session) -> players.control(session.ref(), action));
    }

    /** Turns shuffle on, or off if it is on. The future never fails. */
    public CompletableFuture<CommandResult> toggleShuffle() {
        return command((players, session) -> {
            boolean shuffle = !mode(this.lastShuffle, session, session.shuffle()).orElse(false);
            CompletableFuture<Void> answer = players.setShuffle(session.ref(), shuffle);
            this.lastShuffle = new Mode<>(session.ref(), shuffle, this.clock.get().ms(), answer);
            return answer;
        });
    }

    /** Goes on from no repeat to the whole list, then to one track and back to no repeat. The future never fails. */
    public CompletableFuture<CommandResult> nextRepeatMode() {
        return command((players, session) -> {
            RepeatMode mode = switch (mode(this.lastRepeat, session, session.repeat()).orElse(RepeatMode.OFF)) {
                case OFF -> RepeatMode.LIST;
                case LIST -> RepeatMode.TRACK;
                case TRACK -> RepeatMode.OFF;
            };
            CompletableFuture<Void> answer = players.setRepeat(session.ref(), mode);
            this.lastRepeat = new Mode<>(session.ref(), mode, this.clock.get().ms(), answer);
            return answer;
        });
    }

    /** The mode of the player, or what it will be after a command the player has not reported yet. */
    private <T> Optional<T> mode(Mode<T> last, PlayerSession session, Optional<T> reported) {
        return last != null && last.session().equals(session.ref()) && !last.answer().isCompletedExceptionally()
                && this.clock.get().ms() - last.atMs() < MODE_LIFETIME_MS ? Optional.of(last.value()) : reported;
    }

    /**
     * Jumps to a position in the current track, but not beyond its end. A slider calls this very often while it is
     * moved. Only the newest position is sent then, with the first update that is not too soon after the previous
     * command. The future never fails.
     */
    public CompletableFuture<CommandResult> seek(Duration position) {
        if (position.isNegative()) {
            throw new IllegalArgumentException("The position must not be negative");
        }
        return jump(session -> Optional.of(position));
    }

    /**
     * Jumps forwards, or backwards if the distance is negative. Several calls add up, even if the player has not reported
     * its new position yet. The future never fails.
     */
    public CompletableFuture<CommandResult> seekBy(Duration distance) {
        return jump(session -> position(session).map(position -> position.plus(distance)));
    }

    private CompletableFuture<CommandResult> command(
            BiFunction<PlayerConnection, PlayerSession, CompletableFuture<Void>> command) {
        return onWorker(CommandResult.UNAVAILABLE, () -> withPlayer(
                session -> mustWait() ? completed(CommandResult.RATE_LIMITED) : send(session, command)));
    }

    private CompletableFuture<CommandResult> jump(Function<PlayerSession, Optional<Duration>> target) {
        return onWorker(CommandResult.UNAVAILABLE, () -> withPlayer(session -> {
            Optional<Duration> position = target.apply(session);
            if (position.isEmpty()) {
                return completed(CommandResult.UNSUPPORTED);
            }
            endWaitingJump(CommandResult.RATE_LIMITED);
            Jump jump = new Jump(session, inside(session, position.get()), this.clock.get().ms(),
                    new CompletableFuture<>());
            this.lastJump = jump;
            this.waitingJump = jump;
            sendWaitingJump();
            return jump.result();
        }));
    }

    // --- sending commands, only on the worker thread ---

    private CompletableFuture<CommandResult> withPlayer(
            Function<PlayerSession, CompletableFuture<CommandResult>> command) {
        if (this.connection == null) {
            return completed(CommandResult.UNAVAILABLE);
        }
        return this.tracker.selected(this.config.get(), this.clock.get())
                .map(selected -> command.apply(selected.session()))
                .orElseGet(() -> completed(CommandResult.NO_PLAYER));
    }

    private boolean mustWait() {
        return this.clock.get().ms() - this.lastCommandMs < MIN_COMMAND_INTERVAL_MS;
    }

    private CompletableFuture<CommandResult> send(PlayerSession session,
            BiFunction<PlayerConnection, PlayerSession, CompletableFuture<Void>> command) {
        this.lastCommandMs = this.clock.get().ms();
        this.requestedReadMs = this.lastCommandMs + READ_AFTER_COMMAND_MS;
        return command.apply(this.connection, session).handle((done, failure) -> CommandResult.of(failure));
    }

    private void sendWaitingJump() {
        if (this.waitingJump == null || mustWait()) {
            return;
        }
        Jump jump = this.waitingJump;
        this.waitingJump = null;
        CompletableFuture<CommandResult> result = completed(CommandResult.UNAVAILABLE);
        try {
            result = withPlayer(session -> jump.isIn(session)
                    ? send(session, (players, current) -> players.seek(current.ref(), jump.position()))
                    : completed(CommandResult.NO_PLAYER));
        } finally {
            // Also after an unexpected error. Someone may be waiting.
            result.thenAccept(jump.result()::complete);
        }
    }

    private void endWaitingJump(CommandResult result) {
        if (this.waitingJump != null) {
            this.waitingJump.result().complete(result);
            this.waitingJump = null;
        }
    }

    /** Where the track is, or where it will be after a jump the player has not reported yet. */
    private Optional<Duration> position(PlayerSession session) {
        Moment now = this.clock.get();
        if (this.lastJump != null && this.lastJump.isIn(session) && now.ms() - this.lastJump.atMs() < JUMP_LIFETIME_MS) {
            return Optional.of(this.lastJump.position());
        }
        return this.tracker.state(this.config.get(), now).position();
    }

    private static Duration inside(PlayerSession session, Duration position) {
        Duration end = Duration.ofMillis(session.durationMs().orElse(Long.MAX_VALUE));
        return position.isNegative() ? Duration.ZERO : position.compareTo(end) > 0 ? end : position;
    }

    private static CompletableFuture<CommandResult> completed(CommandResult result) {
        return CompletableFuture.completedFuture(result);
    }

    // --- choice of the player ---

    /** Shows the next player and stays with it. The result is false if there is no other one. */
    public CompletableFuture<Boolean> selectNext() {
        return select(() -> this.tracker.selectNext(this.config.get()));
    }

    /**
     * Shows a certain player and stays with it. If it ends, the automatic choice takes over until it is back. The result
     * is false if the player is not running.
     */
    public CompletableFuture<Boolean> select(MusicSource source) {
        return select(() -> this.tracker.select(source));
    }

    /** Goes back to the automatic choice. */
    public CompletableFuture<Boolean> selectAutomatically() {
        return select(() -> {
            this.tracker.selectAutomatically();
            return true;
        });
    }

    private CompletableFuture<Boolean> select(Supplier<Boolean> choice) {
        CompletableFuture<Boolean> result =
                onWorker(false, () -> CompletableFuture.completedFuture(choice.get()));
        result.thenRun(this::updateSoon);
        return result;
    }

    // --- closing ---

    /** Stops everything in the background. All futures that are still open complete. */
    @Override
    public void close() {
        synchronized (this.lock) {
            boolean first = !this.closed;
            this.closed = true;
            if (first) {
                this.worker.execute(() -> {
                    endWaitingJump(CommandResult.UNAVAILABLE);
                    this.covers.close();
                });
            }
            // Tasks that are waiting still run. They notice that this service is closed and complete their futures.
            this.worker.shutdown();
            if (this.nextUpdate != null) {
                this.nextUpdate.cancel(false);
            }
        }
        PlayerConnection current = this.connection;
        if (current != null) {
            current.close();
        }
        this.state = MusicState.unavailable(this.clock.get().wall());
    }

    /** Same as {@link #close()}, but waits for the end. Never call this on the thread that renders the game. */
    public void closeAndWait(Duration timeout) {
        long end = System.nanoTime() + timeout.toNanos();
        close();
        try {
            this.worker.awaitTermination(timeout.toNanos(), TimeUnit.NANOSECONDS);
            this.covers.awaitEnd(Duration.ofNanos(Math.max(0, end - System.nanoTime())));
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        }
        PlayerConnection current = this.connection;
        if (current != null) {
            current.closeAndWait(Duration.ofNanos(Math.max(0, end - System.nanoTime())));
        }
    }

    /**
     * Also closes this service when Java ends, even after a crash of the game. This runs on a thread of its own.
     *
     * @param timeout how long the end of Java may be delayed at most
     */
    public void closeWithJava(Duration timeout) {
        Runtime.getRuntime().addShutdownHook(new Thread(() -> closeAndWait(timeout), "fmmb-shutdown"));
    }

    // --- worker thread ---

    /** Runs a task on the worker thread. The future gets the other value if the task fails or cannot run any more. */
    private <T> CompletableFuture<T> onWorker(T otherwise, Supplier<CompletableFuture<T>> task) {
        CompletableFuture<T> result = new CompletableFuture<>();
        Runnable work = () -> {
            try {
                CompletableFuture<T> answer = this.closed ? CompletableFuture.completedFuture(otherwise) : task.get();
                answer.whenComplete((value, failure) -> result.complete(failure == null ? value : otherwise));
            } catch (RuntimeException | Error problem) {
                report(problem);
                result.complete(otherwise);
            }
        };
        // An executor that ends while it gets a task can drop the task silently. With the lock, closing has to wait.
        synchronized (this.lock) {
            if (this.closed) {
                result.complete(otherwise);
            } else {
                this.worker.execute(work);
            }
        }
        return result;
    }

    private void updateSoon() {
        schedule(0);
    }

    /** There is never more than one update waiting. */
    private void schedule(int delayMs) {
        synchronized (this.lock) {
            if (!this.closed && this.started) {
                if (this.nextUpdate != null) {
                    this.nextUpdate.cancel(false);
                }
                this.nextUpdate = this.worker.schedule(this::update, delayMs, TimeUnit.MILLISECONDS);
            }
        }
    }

    private void update() {
        int pauseMs = DISABLED_INTERVAL_MS;
        try {
            BridgeConfig settings = this.config.get();
            if (!settings.behavior().enabled()) {
                disconnect();
            } else if (connect()) {
                sendWaitingJump();
                readIfNecessary(settings);
                // Not later. If only the cover fails, the texts still change as often as usual.
                pauseMs = settings.display().updateIntervalMs();
                publish(settings);
            }
            this.lastProblem = "";
        } catch (RuntimeException | Error problem) {
            // The next update may work again. The game goes on in any case.
            report(problem);
        }
        schedule(pauseMs);
    }

    /** Without an effect after the end. The result tells whether there is a connection. */
    private boolean connect() {
        if (this.connection == null && !this.closed) {
            this.connection = this.connector.get();
            if (this.closed) {
                // close() may have looked for a connection just before there was one.
                this.connection.close();
            }
        }
        return this.connection != null;
    }

    private void disconnect() {
        this.state = MusicState.unavailable(this.clock.get().wall());
        if (this.connection != null) {
            LOGGER.info("The mod was turned off.");
            endWaitingJump(CommandResult.UNAVAILABLE);
            this.connection.close();
            this.connection = null;
            this.reading = false;
            this.lastReadMs = NEVER;
            this.tracker = new PlayerTracker(KnownPlayers::sourceOf);
            // Not earlier. Until now the state could contain a cover.
            this.covers.clear();
        }
    }

    private void readIfNecessary(BridgeConfig settings) {
        long now = this.clock.get().ms();
        boolean due = settings.behavior().autoRefresh()
                && now - this.lastReadMs >= settings.source().refreshIntervalMs();
        if (this.reading || !due && now < this.requestedReadMs) {
            return;
        }
        this.lastReadMs = now;
        this.requestedReadMs = NOT_REQUESTED;
        PlayerConnection source = this.connection;
        CompletableFuture<List<PlayerSession>> answer = source.readSessions();
        // Not earlier. If the request itself fails, nobody would ever reset this.
        this.reading = true;
        answer.whenCompleteAsync((sessions, failure) -> {
            // The connection is a different one if the mod was turned off in the meantime.
            if (source == this.connection && !this.closed) {
                this.reading = false;
                try {
                    if (failure == null) {
                        this.tracker.onSessions(sessions, this.clock.get());
                    } else {
                        this.tracker.onFailure(this.clock.get());
                    }
                    updateSoon();
                } catch (RuntimeException | Error problem) {
                    report(problem);
                }
            }
        }, this.worker);
    }

    private void publish(BridgeConfig settings) {
        Moment now = this.clock.get();
        MusicState current = this.tracker.state(settings, now);
        Optional<String> cover = Optional.empty();
        try {
            cover = cover(settings, current, now);
        } finally {
            // A problem with the cover is no reason to show an old title.
            this.state = current.withCover(cover);
            if (this.closed) {
                this.state = MusicState.unavailable(now.wall());
            }
        }
        if (settings.behavior().diagnosticLogging()) {
            String problem = this.covers.problem();
            String description = "status " + current.status() + ", source " + current.sourceId().orElse("none")
                    + ", track " + (current.hasTrack() ? "known" : "unknown") + ", cover "
                    + (cover.isPresent() ? "ready" : !problem.isEmpty() ? "failed: " + problem
                    : current.coverAvailable() ? "expected" : "none") + ", helper " + helperStatus().state();
            if (!description.equals(this.lastDescription)) {
                LOGGER.info("Player: {}", description);
            }
            this.lastDescription = description;
        }
    }

    private Optional<String> cover(BridgeConfig settings, MusicState current, Moment now) {
        this.covers.use(settings.covers());
        Optional<Candidate> selected = this.tracker.selected(settings, now);
        if (selected.isPresent()) {
            return this.covers.cover(selected.get().session(), this.connection, now.ms());
        }
        // The player has ended, but its last track is still shown.
        return current.hasTrack() ? this.covers.last() : Optional.empty();
    }

    /** Reports a problem once and not with every update. The text of an exception could contain metadata. */
    private void report(Throwable problem) {
        Throwable cause = problem;
        while (cause.getCause() != null) {
            cause = cause.getCause();
        }
        StackTraceElement[] trace = cause.getStackTrace();
        String description = cause.getClass().getSimpleName() + (trace.length == 0 ? "" : " at " + trace[0]);
        if (!description.equals(this.lastProblem)) {
            LOGGER.error("The player could not be updated: {}", description);
        }
        this.lastProblem = description;
    }
}
