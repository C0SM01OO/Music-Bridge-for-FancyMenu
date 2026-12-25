package dev.musicbridge.fancymenu.smtc;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.function.LongSupplier;

/**
 * Decides when the helper may be started again, so that a broken helper never leads to an endless loop.
 *
 * <p>Every failure of the last ten minutes doubles the waiting time: 1, 2, 4 ... at most 60 seconds. The eighth one
 * ends the automatic restarts. After that only {@link #retry} helps, at most once per minute.
 */
final class RestartPolicy {

    static final int MAX_FAILURES = 8;
    static final long WINDOW_MS = 10 * 60 * 1000L;
    static final long MAX_DELAY_MS = 60 * 1000L;

    private final LongSupplier clockMs;
    private final Deque<Long> failures = new ArrayDeque<>();
    private boolean givenUp;

    /** @param clockMs a clock that never jumps */
    RestartPolicy(LongSupplier clockMs) {
        this.clockMs = clockMs;
    }

    /** Records that the helper could not be started or has stopped working. */
    void failed(boolean permanent) {
        long now = this.clockMs.getAsLong();
        this.failures.removeIf(time -> now - time > WINDOW_MS);
        this.failures.add(now);
        this.givenUp = permanent || this.failures.size() >= MAX_FAILURES;
    }

    boolean hasGivenUp() {
        return this.givenUp;
    }

    /** Milliseconds until the next automatic start is allowed. Meaningless after giving up. */
    long waitMs() {
        if (this.failures.isEmpty()) {
            return 0;
        }
        long delay = Math.min(MAX_DELAY_MS, 1000L << (this.failures.size() - 1));
        return Math.max(0, this.failures.getLast() + delay - this.clockMs.getAsLong());
    }

    boolean mayStart() {
        return !this.givenUp && waitMs() == 0;
    }

    /** Allows new attempts after giving up, because the user asked for it. Returns whether that changed anything. */
    boolean retry() {
        if (!this.givenUp || this.clockMs.getAsLong() - this.failures.getLast() < MAX_DELAY_MS) {
            return false;
        }
        this.givenUp = false;
        this.failures.clear();
        return true;
    }
}
