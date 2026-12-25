package dev.musicbridge.fancymenu.player;

/** Moves a text that is too long to and fro, with a break at both ends. Only the time matters, not the frames. */
public final class Scrolling {

    static final int BREAK_MS = 2_000;
    /** Slow enough to read along. */
    static final int UNITS_PER_SECOND = 25;

    private Scrolling() {
    }

    /**
     * @param tooLong how much of the text does not fit, in units
     * @param ms      how long the text has been visible
     * @return how far the text has moved to the left
     */
    public static float offset(int tooLong, long ms) {
        long way = tooLong * 1_000L / UNITS_PER_SECOND;
        long time = Math.floorMod(ms, 2 * (BREAK_MS + way));
        // The way back is the same in reverse.
        long distance = time < BREAK_MS + way ? time - BREAK_MS : 2 * (BREAK_MS + way) - time;
        return (float) tooLong * Math.max(0, Math.min(way, distance)) / Math.max(1, way);
    }
}
