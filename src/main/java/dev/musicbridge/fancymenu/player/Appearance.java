package dev.musicbridge.fancymenu.player;

import net.minecraft.util.Mth;

/**
 * Something that is only visible for a while after it has changed. Like {@link Fade}, it does not depend on the number
 * of frames per second.
 */
public final class Appearance<T> {

    /** For the beginning, and once more for the end. */
    static final int STEP_MS = 300;

    /** Null if every value is a new one. */
    private T last;
    private long fromMs;
    private long untilMs;

    /**
     * Must be called with every frame.
     *
     * @param visibleMs how long it stays, together with the beginning and the end
     * @param animated  otherwise it appears and disappears at once
     * @return from 0 for invisible to 1
     */
    public float update(T value, int visibleMs, boolean animated, long nowMs) {
        if (!value.equals(this.last)) {
            // Whatever is still visible must not disappear for a moment.
            this.fromMs = nowMs - Math.round(alpha(nowMs) * STEP_MS);
            this.untilMs = nowMs + visibleMs;
            this.last = value;
        }
        return animated ? alpha(nowMs) : nowMs < this.untilMs ? 1 : 0;
    }

    private float alpha(long nowMs) {
        return Mth.clamp((float) Math.min(nowMs - this.fromMs, this.untilMs - nowMs) / STEP_MS, 0, 1);
    }

    /** Whatever comes next appears, even if it is the same as before. */
    public void restart() {
        this.last = null;
        this.untilMs = 0;
    }
}
