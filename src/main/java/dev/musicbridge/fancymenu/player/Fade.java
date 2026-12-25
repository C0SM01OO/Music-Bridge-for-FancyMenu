package dev.musicbridge.fancymenu.player;

/**
 * Replaces something gently: the old one disappears, then the new one appears. Only the time matters, so this takes
 * just as long with 30 frames per second as with 300.
 */
public final class Fade<T> {

    /** For each of the two steps. */
    public static final int STEP_MS = 200;
    /** After a longer break, nobody remembers what was there before. */
    private static final int BREAK_MS = 500;

    /** Null before the first frame. */
    private T value;
    /** How much of the second step is done, from 0 to {@link #STEP_MS}. The first step goes back to 0. */
    private long visibleMs;
    private long sinceMs;
    private long lastFrameMs;

    /**
     * Must be called with every frame.
     *
     * @param wanted   what should be visible as soon as possible
     * @param animated otherwise it is visible at once
     */
    public void update(T wanted, boolean animated, long nowMs) {
        long passed = nowMs - this.lastFrameMs;
        this.lastFrameMs = nowMs;
        if (this.value == null || !animated || passed >= BREAK_MS) {
            if (!wanted.equals(this.value)) {
                this.value = wanted;
                this.sinceMs = nowMs;
            }
            this.visibleMs = STEP_MS;
            return;
        }
        if (!wanted.equals(this.value)) {
            if (passed < this.visibleMs) {
                this.visibleMs -= passed;
                return;
            }
            passed -= this.visibleMs;
            this.visibleMs = 0;
            this.value = wanted;
            this.sinceMs = nowMs;
        }
        this.visibleMs = Math.min(STEP_MS, this.visibleMs + passed);
    }

    /** What is visible now. */
    public T value() {
        return this.value;
    }

    /** From 0 to 1. */
    public float alpha() {
        return (float) this.visibleMs / STEP_MS;
    }

    /** Since when {@link #value} is visible. */
    public long sinceMs() {
        return this.sinceMs;
    }
}
