package dev.musicbridge.fancymenu.smtc;

import com.google.gson.JsonObject;
import com.mojang.logging.LogUtils;
import dev.musicbridge.fancymenu.model.RepeatMode;
import dev.musicbridge.fancymenu.smtc.HelperException.Effect;
import dev.musicbridge.fancymenu.smtc.HelperException.Reason;
import org.slf4j.Logger;

import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.IntSupplier;
import java.util.function.LongSupplier;

/**
 * Talks to the media sessions of Windows through the helper program and keeps that program running.
 *
 * <p>One thread of this class does the work: it starts the program when it is needed, sends one request after the other
 * and restarts the program as far as {@link RestartPolicy} allows. Commands and reads wait in separate queues, and
 * commands go first.
 *
 * <p>A command is never sent twice, not even if its result is unknown.
 */
public final class SmtcBridgeClient implements PlayerConnection {

    static final int MAX_COMMANDS = 16;
    static final int MAX_READS = 4;
    /** Pressing "next" must not take effect long after the user has forgotten about it. */
    static final int COMMAND_LIFETIME_MS = 5_000;
    /** An antivirus program can delay the first start considerably. */
    static final int START_TIMEOUT_MS = 15_000;

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final int CLOSE_GRACE_MS = 1_000;

    private final HelperLauncher launcher;
    private final IntSupplier timeoutMs;
    private final LongSupplier clockMs;
    private final int startTimeoutMs;
    private final RestartPolicy policy;
    private final Thread worker;

    private final Object lock = new Object();
    private final Deque<Task<?>> commands = new ArrayDeque<>();
    private final Deque<Task<?>> reads = new ArrayDeque<>();
    private boolean retryRequested;
    private boolean closed;

    private volatile HelperStatus status = new HelperStatus(HelperStatus.State.IDLE, Optional.empty());
    private volatile HelperConnection connection;

    /** Only used by the worker thread. */
    private int helperRun;

    private interface AnswerReader<T> {
        T read(JsonObject answer, int helperRun) throws HelperException;
    }

    /** @param session the session the request refers to, or null */
    private record Task<T>(String command, SessionRef session, Map<String, Object> fields, AnswerReader<T> reader,
                           long createdAt, CompletableFuture<T> result) {

        Task(String command, SessionRef session, Map<String, Object> fields, AnswerReader<T> reader,
             long createdAt) {
            this(command, session, fields, reader, createdAt, new CompletableFuture<>());
        }

        void answer(JsonObject answer, int helperRun) throws HelperException {
            this.result.complete(this.reader.read(answer, helperRun));
        }
    }

    /** @param timeoutMs how long to wait for an answer; asked before every request */
    public SmtcBridgeClient(HelperLauncher launcher, IntSupplier timeoutMs) {
        this(launcher, timeoutMs, () -> TimeUnit.NANOSECONDS.toMillis(System.nanoTime()), START_TIMEOUT_MS);
    }

    /** @param clockMs a clock that never jumps */
    SmtcBridgeClient(HelperLauncher launcher, IntSupplier timeoutMs, LongSupplier clockMs, int startTimeoutMs) {
        this.launcher = Objects.requireNonNull(launcher, "launcher");
        this.timeoutMs = Objects.requireNonNull(timeoutMs, "timeoutMs");
        this.clockMs = clockMs;
        this.startTimeoutMs = startTimeoutMs;
        this.policy = new RestartPolicy(clockMs);
        this.worker = new Thread(this::work, "fmmb-helper");
        this.worker.setDaemon(true);
        this.worker.start();
    }

    // --- requests ---

    /** Calls that have not been processed yet share one request. */
    @Override
    @SuppressWarnings("unchecked")
    public CompletableFuture<List<PlayerSession>> readSessions() {
        synchronized (this.lock) {
            for (Task<?> waiting : this.reads) {
                if (waiting.command().equals("getState")) {
                    return ((CompletableFuture<List<PlayerSession>>) waiting.result()).copy();
                }
            }
            return add(this.reads, MAX_READS, new Task<>("getState", null, Map.of(), HelperProtocol::sessions,
                    this.clockMs.getAsLong()));
        }
    }

    @Override
    public CompletableFuture<CoverImage> readCover(SessionRef session, String trackKey) {
        AnswerReader<CoverImage> reader = (answer, run) -> {
            CoverImage cover = HelperProtocol.cover(answer);
            if (!cover.trackKey().equals(trackKey)) {
                throw new HelperException(Reason.TRACK_CHANGED, "the helper sent the cover of another track");
            }
            return cover;
        };
        return add(this.reads, MAX_READS, new Task<>("getCover", session,
                Map.of("sessionId", session.id(), "trackKey", trackKey), reader, this.clockMs.getAsLong()));
    }

    @Override
    public CompletableFuture<Void> control(SessionRef session, PlayerAction action) {
        return command(session, Map.of("sessionId", session.id(), "action", action.protocolName()));
    }

    @Override
    public CompletableFuture<Void> seek(SessionRef session, Duration position) {
        return command(session,
                Map.of("sessionId", session.id(), "action", "seek", "positionMs", position.toMillis()));
    }

    @Override
    public CompletableFuture<Void> setShuffle(SessionRef session, boolean shuffle) {
        return command(session, Map.of("sessionId", session.id(), "action", "setShuffle", "shuffle", shuffle));
    }

    @Override
    public CompletableFuture<Void> setRepeat(SessionRef session, RepeatMode mode) {
        return command(session, Map.of("sessionId", session.id(), "action", "setRepeat",
                "repeat", HelperProtocol.repeatName(mode)));
    }

    private CompletableFuture<Void> command(SessionRef session, Map<String, Object> fields) {
        return add(this.commands, MAX_COMMANDS, new Task<>("control", session, fields, (answer, run) -> {
            HelperProtocol.requireType(answer, "control");
            return null;
        }, this.clockMs.getAsLong()));
    }

    private <T> CompletableFuture<T> add(Deque<Task<?>> queue, int limit, Task<T> task) {
        synchronized (this.lock) {
            if (this.closed) {
                task.result().completeExceptionally(new HelperException(Reason.CLOSED, "the connection is closed"));
            } else if (queue.size() >= limit) {
                task.result().completeExceptionally(
                        new HelperException(Reason.OVERLOADED, "too many requests are waiting"));
            } else {
                queue.add(task);
                this.lock.notifyAll();
            }
        }
        // Nobody can cancel a request that others are waiting for as well.
        return task.result().copy();
    }

    @Override
    public void retry() {
        synchronized (this.lock) {
            this.retryRequested = true;
            this.lock.notifyAll();
        }
    }

    @Override
    public HelperStatus status() {
        return this.status;
    }

    // --- closing ---

    @Override
    public void close() {
        synchronized (this.lock) {
            if (!this.closed) {
                this.closed = true;
                this.lock.notifyAll();
                // Inside the lock, so that it arrives before the worker starts to clean up.
                this.worker.interrupt();
            }
        }
    }

    /** Also ends a helper that does not want to end. */
    @Override
    public void closeAndWait(Duration timeout) {
        close();
        try {
            this.worker.join(Math.max(1, timeout.toMillis()));
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        }
        HelperConnection remaining = this.connection;
        if (remaining != null) {
            remaining.kill();
        }
    }

    // --- worker thread ---

    private void work() {
        try {
            while (true) {
                Task<?> task = awaitWork();
                noticeLostConnection();
                if (task != null) {
                    execute(task);
                }
            }
        } catch (InterruptedException exception) {
            // Only close() interrupts this thread.
        } finally {
            cleanUp();
        }
    }

    /** Returns the next request, or null if the connection needs attention. */
    private Task<?> awaitWork() throws InterruptedException {
        synchronized (this.lock) {
            while (true) {
                if (this.closed) {
                    throw new InterruptedException();
                }
                if (this.retryRequested) {
                    this.retryRequested = false;
                    if (this.policy.retry()) {
                        this.status = new HelperStatus(HelperStatus.State.IDLE, Optional.empty());
                    }
                }
                Task<?> task = this.commands.isEmpty() ? this.reads.poll() : this.commands.poll();
                if (task != null || this.connection != null && this.connection.problem() != null) {
                    return task;
                }
                this.lock.wait();
            }
        }
    }

    private void wake() {
        synchronized (this.lock) {
            this.lock.notifyAll();
        }
    }

    private void execute(Task<?> task) throws InterruptedException {
        try {
            // Reads have a natural limit: whoever asks for them waits for the answer before asking again.
            if (task.command().equals("control") && this.clockMs.getAsLong() - task.createdAt() > COMMAND_LIFETIME_MS) {
                throw new HelperException(Reason.OVERLOADED, "the command has waited for too long");
            }
            HelperConnection helper = connect();
            if (task.session() != null && task.session().helperRun() != this.helperRun) {
                throw new HelperException(Reason.NO_SESSION, "the session belongs to a previous start of the helper");
            }
            JsonObject answer = helper.ask(task.command(), task.fields(), this.timeoutMs.getAsInt());
            task.answer(answer, this.helperRun);
        } catch (HelperException exception) {
            fail(task, exception);
        } catch (InterruptedException exception) {
            task.result().completeExceptionally(new HelperException(Reason.CLOSED, "the connection was closed"));
            throw exception;
        } catch (RuntimeException | Error exception) {
            fail(task, new HelperException(Reason.INTERNAL, describe(exception)));
        }
    }

    private HelperConnection connect() throws HelperException, InterruptedException {
        if (this.connection != null) {
            return this.connection;
        }
        if (!this.policy.mayStart()) {
            throw new HelperException(Reason.NOT_RUNNING, "the helper is not running");
        }
        this.helperRun++;
        this.connection = open(Objects.requireNonNull(this.launcher.launch(), "process"));
        String version;
        try {
            version = HelperProtocol.helperVersion(this.connection.ask("hello", Map.of(),
                    Math.max(this.startTimeoutMs, this.timeoutMs.getAsInt())));
        } catch (HelperException exception) {
            throw exception.reason().effect() != Effect.NONE ? exception
                    : new HelperException(Reason.START_FAILED, exception.getMessage());
        }
        this.status = new HelperStatus(HelperStatus.State.RUNNING, Optional.empty());
        LOGGER.info("The helper {} is running.", version);
        return this.connection;
    }

    private HelperConnection open(Process process) {
        try {
            return new HelperConnection(process, this::wake, this.clockMs);
        } catch (RuntimeException | Error exception) {
            // For example if no more threads can be started. Nobody else knows this process.
            process.destroyForcibly();
            throw exception;
        }
    }

    private void fail(Task<?> task, HelperException exception) throws InterruptedException {
        try {
            if (exception.reason().effect() != Effect.NONE) {
                stopHelper(exception);
            }
        } finally {
            task.result().completeExceptionally(exception);
        }
    }

    private void noticeLostConnection() throws InterruptedException {
        HelperException problem = this.connection == null ? null : this.connection.problem();
        if (problem != null) {
            stopHelper(problem);
        }
    }

    private void stopHelper(HelperException exception) throws InterruptedException {
        if (Thread.currentThread().isInterrupted()) {
            // Closing can make the installation or the start fail. That is not worth a message.
            throw new InterruptedException();
        }
        HelperConnection failed = this.connection;
        String exitCode = "";
        if (failed != null) {
            OptionalInt code = exception.reason() == Reason.CONNECTION_LOST ? failed.exitCode() : OptionalInt.empty();
            exitCode = code.isPresent() ? ", exit code " + code.getAsInt() : "";
            failed.kill();
            this.connection = null;
        }
        this.policy.failed(exception.reason().effect() == Effect.GIVE_UP);

        boolean givenUp = this.policy.hasGivenUp();
        this.status = new HelperStatus(givenUp ? HelperStatus.State.FAILED : HelperStatus.State.WAITING,
                Optional.of(exception.reason()));
        if (givenUp) {
            LOGGER.error("The helper does not work: {}{} ({}). There will be no music information until the player is "
                    + "refreshed manually.", exception.getMessage(), exitCode, exception.reason());
        } else {
            LOGGER.warn("The helper has stopped: {}{} ({}). Next start in {} s at the earliest.",
                    exception.getMessage(), exitCode, exception.reason(), (this.policy.waitMs() + 999) / 1000);
        }
    }

    private void cleanUp() {
        // The interruption has done its job. It would prevent the helper from ending in an orderly way.
        Thread.interrupted();
        synchronized (this.lock) {
            // Not set yet if an unexpected error has ended this thread. Nobody would answer new requests.
            this.closed = true;
            HelperException reason = new HelperException(Reason.CLOSED, "the connection was closed");
            this.commands.forEach(task -> task.result().completeExceptionally(reason));
            this.reads.forEach(task -> task.result().completeExceptionally(reason));
            this.commands.clear();
            this.reads.clear();
        }
        if (this.connection != null) {
            this.connection.close(CLOSE_GRACE_MS);
            this.connection = null;
            LOGGER.info("The helper was stopped.");
        }
        this.status = new HelperStatus(HelperStatus.State.CLOSED, Optional.empty());
    }

    /** Without the message, which could contain a path. */
    private static String describe(Throwable exception) {
        StackTraceElement[] trace = exception.getStackTrace();
        return "unexpected " + exception.getClass().getSimpleName() + (trace.length == 0 ? "" : " at " + trace[0]);
    }
}
