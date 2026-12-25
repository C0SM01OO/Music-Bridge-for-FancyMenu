package dev.musicbridge.fancymenu.smtc;

import com.google.gson.JsonObject;
import com.mojang.logging.LogUtils;
import dev.musicbridge.fancymenu.smtc.HelperException.Reason;
import dev.musicbridge.fancymenu.smtc.HelperProtocol.Answer;
import org.slf4j.Logger;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.OptionalInt;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.LongSupplier;

/**
 * One running helper program. Requests are sent by a single thread; two more threads read what the program writes, so
 * it can never block because of a full pipe.
 *
 * <p>Once something is wrong with the connection it stays unusable, and a new program has to be started.
 */
final class HelperConnection {

    private static final Logger LOGGER = LogUtils.getLogger();
    /** The helper limits every wait for a player itself. If it needs longer than this for one request, it hangs. */
    static final int MAX_WORK_MS = 10_000;
    /** So few requests always fit into the pipe, which holds 4096 bytes. Writing can therefore never block. */
    static final int MAX_UNANSWERED = 10;

    private static final int MAX_MESSAGE_BYTES = 512;
    private static final int MAX_MESSAGES = 20;

    private final Process process;
    private final Runnable onLost;
    private final LongSupplier clockMs;
    private final Deque<Question> unanswered = new ArrayDeque<>();
    private HelperException problem;
    private long lastId;
    /** When the helper could begin with the oldest request that is still unanswered. */
    private long workingSinceMs;

    private record Question(long id, CompletableFuture<JsonObject> answer) {
    }

    /**
     * @param onLost  called once, on another thread, when the connection becomes unusable
     * @param clockMs a clock that never jumps
     */
    HelperConnection(Process process, Runnable onLost, LongSupplier clockMs) {
        this.process = process;
        this.onLost = onLost;
        this.clockMs = clockMs;
        startDaemon("fmmb-helper-stdout", this::readAnswers);
        startDaemon("fmmb-helper-stderr", this::readMessages);
    }

    private static void startDaemon(String name, Runnable task) {
        Thread thread = new Thread(task, name);
        thread.setDaemon(true);
        thread.start();
    }

    /**
     * Sends a request and waits for its answer. An answer that arrives after the timeout is ignored. The connection is
     * only given up if the helper is stuck, because a slow player can also delay an answer.
     */
    JsonObject ask(String command, Map<String, Object> fields, int timeoutMs)
            throws HelperException, InterruptedException {
        try {
            return send(command, fields).get(timeoutMs, TimeUnit.MILLISECONDS);
        } catch (TimeoutException exception) {
            if (hangs()) {
                HelperException reason =
                        new HelperException(Reason.CONNECTION_LOST, "the helper does not answer any more");
                lose(reason);
                throw reason;
            }
            throw new HelperException(Reason.NO_ANSWER, "the helper did not answer within " + timeoutMs + " ms");
        } catch (ExecutionException exception) {
            throw (HelperException) exception.getCause();
        }
    }

    private CompletableFuture<JsonObject> send(String command, Map<String, Object> fields) throws HelperException {
        CompletableFuture<JsonObject> answer = new CompletableFuture<>();
        long id;
        synchronized (this) {
            if (this.problem != null) {
                throw this.problem;
            }
            id = ++this.lastId;
            if (this.unanswered.isEmpty()) {
                this.workingSinceMs = this.clockMs.getAsLong();
            }
            this.unanswered.add(new Question(id, answer));
        }
        try {
            OutputStream stdin = this.process.getOutputStream();
            stdin.write(HelperProtocol.request(id, command, fields));
            stdin.flush();
        } catch (IOException exception) {
            lose(new HelperException(Reason.CONNECTION_LOST, "the helper does not accept requests any more"));
        }
        return answer;
    }

    private synchronized boolean hangs() {
        return this.unanswered.size() >= MAX_UNANSWERED || !this.unanswered.isEmpty()
                && this.clockMs.getAsLong() - this.workingSinceMs >= MAX_WORK_MS;
    }

    /** The reason why this connection cannot be used any more, or null. */
    synchronized HelperException problem() {
        return this.problem;
    }

    /** Waits a moment, because Windows reports the end of the pipes before the end of the process. */
    OptionalInt exitCode() throws InterruptedException {
        return this.process.waitFor(200, TimeUnit.MILLISECONDS)
                ? OptionalInt.of(this.process.exitValue()) : OptionalInt.empty();
    }

    /** Ends the program: first by asking it, then by closing its input, finally by force. */
    void close(int graceMs) {
        try {
            send("shutdown", Map.of());
            this.process.getOutputStream().close();
            this.process.waitFor(graceMs, TimeUnit.MILLISECONDS);
        } catch (HelperException | IOException exception) {
            // It is ending already.
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        } finally {
            kill();
        }
    }

    void kill() {
        this.process.destroyForcibly();
    }

    private void readAnswers() {
        HelperException reason;
        try (InputStream stdout = this.process.getInputStream()) {
            LimitedLines lines = new LimitedLines(stdout, HelperProtocol.MAX_ANSWER_BYTES);
            byte[] line;
            while ((line = lines.next()) != null) {
                accept(HelperProtocol.answer(line));
            }
            reason = new HelperException(Reason.CONNECTION_LOST, "the helper has ended");
        } catch (IOException exception) {
            reason = new HelperException(Reason.CONNECTION_LOST, "the helper cannot be read any more");
        } catch (HelperException exception) {
            reason = exception;
        } catch (RuntimeException | Error exception) {
            // For example too little memory for a large cover. Whoever is waiting still has to get an answer.
            reason = new HelperException(Reason.CONNECTION_LOST,
                    "the answers cannot be read (" + exception.getClass().getSimpleName() + ")");
        }
        lose(reason);
    }

    /** The helper answers in the order of the requests, so the oldest one is always next. */
    private void accept(Answer answer) throws HelperException {
        Question question;
        synchronized (this) {
            question = this.unanswered.peek();
            if (question == null || question.id() != answer.id()) {
                throw new HelperException(Reason.INVALID_ANSWER, "the helper answered something that was not asked");
            }
            this.unanswered.remove();
            this.workingSinceMs = this.clockMs.getAsLong();
        }
        if (answer.error() != null) {
            question.answer().completeExceptionally(answer.error());
        } else {
            question.answer().complete(answer.body());
        }
    }

    private void lose(HelperException reason) {
        synchronized (this) {
            if (this.problem != null) {
                return;
            }
            this.problem = reason;
            // Nobody can add a request any more, so nothing is forgotten.
            this.unanswered.forEach(question -> question.answer().completeExceptionally(reason));
            this.unanswered.clear();
        }
        this.onLost.run();
    }

    /** The helper writes short technical messages without metadata to stderr. */
    private void readMessages() {
        try (InputStream stderr = this.process.getErrorStream()) {
            try {
                LimitedLines lines = new LimitedLines(stderr, MAX_MESSAGE_BYTES);
                byte[] line;
                for (int count = 0; count < MAX_MESSAGES && (line = lines.next()) != null; count++) {
                    LOGGER.info("Helper: {}",
                            new String(line, StandardCharsets.US_ASCII).replaceAll("[^ -~]", "").strip());
                }
            } catch (HelperException exception) {
                LOGGER.debug("Further messages of the helper are ignored.");
            }
            stderr.transferTo(OutputStream.nullOutputStream());
        } catch (IOException exception) {
            // The program was ended.
        }
    }
}
