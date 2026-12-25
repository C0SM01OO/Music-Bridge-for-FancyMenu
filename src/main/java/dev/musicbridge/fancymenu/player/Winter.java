package dev.musicbridge.fancymenu.player;

import java.util.List;
import java.util.function.IntUnaryOperator;

/**
 * Snow that lies on a player and, on a card, coloured lights below it. Everything is in units and begins in the upper
 * left corner of the player.
 *
 * @param shade  the lower edge of the snow
 * @param wire   holds the lights
 * @param lights their colours, one after the other
 */
public record Winter(int snow, int shade, int wire, List<Integer> lights) {

    /** How many rows of a card the snow and the lights need, with a gap below them. */
    static final int ROWS = 12;
    /** So much of the snow is above the frame of a card. */
    private static final int ABOVE = 2;

    /** How high the snow is above the frame, and how far it hangs down below it. Both repeat. */
    private static final String HILLS = "000011112222222211110000111122222111100001111000";
    private static final String DRIPS = "112332112223321111234432111223211112332211122321";
    /** The snow on players that are not a card. It is only a thin line, because the title begins right below it. */
    private static final String THIN = "11111011100111111000111011111100";

    private static final int LIGHT_DISTANCE = 12;
    private static final int WIRE_TOP = 4;
    private static final int WIRE_SAG = 2;

    /** How many units at the top stay free for the snow that lies on the frame. */
    public int above(PlayerShape shape) {
        return shape == PlayerShape.CARD ? ABOVE : 0;
    }

    /**
     * @param gap       there is no snow between its left and its right side, but this does not matter for a card
     * @param twinkling otherwise the time does not matter
     */
    public void draw(PlayerPainter painter, PlayerShape shape, int columns, Area gap, boolean twinkling, long ms) {
        if (shape == PlayerShape.CARD) {
            drawSnow(painter, columns);
            drawLights(painter, columns, twinkling, ms);
        } else {
            drawThinSnow(painter, columns, gap);
        }
    }

    private void drawThinSnow(PlayerPainter painter, int columns, Area gap) {
        for (Area part : gap.isEmpty() ? List.of(Area.of(0, 0, columns, 1))
                : List.of(Area.of(0, 0, gap.left(), 1), new Area(gap.right(), 0, columns, 1))) {
            painter.fill(part, this.snow);
        }
        IntUnaryOperator height = x -> x >= gap.left() && x < gap.right() ? 0 : digit(THIN, x);
        forEachRun(columns, height, (start, end) -> {
            if (height.applyAsInt(start) > 0) {
                painter.fill(new Area(start, 1, end, 2), this.shade);
            }
        });
    }

    private void drawSnow(PlayerPainter painter, int columns) {
        forEachRun(columns, x -> 10 * digit(HILLS, x) + digit(DRIPS, x), (start, end) -> {
            int bottom = ABOVE + digit(DRIPS, start);
            painter.fill(new Area(start, ABOVE - digit(HILLS, start), end, bottom), this.snow);
            painter.fill(new Area(start, bottom, end, bottom + 1), this.shade);
        });
    }

    /** Neighbouring columns that look the same need only one rectangle. */
    private static void forEachRun(int columns, IntUnaryOperator look, IntBinaryConsumer run) {
        for (int start = 0; start < columns; ) {
            int end = start + 1;
            while (end < columns && look.applyAsInt(end) == look.applyAsInt(start)) {
                end++;
            }
            run.accept(start, end);
            start = end;
        }
    }

    private interface IntBinaryConsumer {
        void accept(int start, int end);
    }

    private static int digit(String digits, int column) {
        return digits.charAt(column % digits.length()) - '0';
    }

    private void drawLights(PlayerPainter painter, int columns, boolean twinkling, long ms) {
        int count = Math.max(1, columns / LIGHT_DISTANCE);
        double distance = (double) columns / count;
        for (int x = 1; x < columns - 1; x++) {
            double part = (x + 0.5) / distance % 1;
            int sag = (int) Math.round(4 * part * (1 - part) * WIRE_SAG);
            painter.fill(Area.of(x, WIRE_TOP + sag, 1, 1), this.wire);
        }
        for (int i = 0; i < count; i++) {
            int x = (int) Math.round((i + 0.5) * distance) - 1;
            int top = WIRE_TOP + WIRE_SAG;
            int color = this.lights.get(i % this.lights.size());
            float brightness = twinkling ? brightness(i, ms) : 1;
            painter.fill(Area.of(x - 1, top, 4, 4), withAlpha(color, brightness * 0.25F));
            painter.fill(Area.of(x, top, 2, 1), this.wire);
            painter.fill(Area.of(x, top + 1, 2, 3), mixed(this.wire, color, brightness));
            painter.fill(Area.of(x, top + 1, 1, 1), mixed(color, this.snow, brightness * 0.6F));
        }
    }

    /** Every light has its own rhythm, and none of them ever goes out. */
    static float brightness(int light, long ms) {
        double period = 2_600 + 410 * (light * 7 % 5);
        return (float) (0.8 + 0.2 * Math.cos(2 * Math.PI * ms / period + light * 2.1));
    }

    private static int withAlpha(int color, float alpha) {
        return Math.round(255 * alpha) << 24 | color & 0xFFFFFF;
    }

    /** @param part of the second colour */
    static int mixed(int first, int second, float part) {
        int color = 0;
        for (int shift = 0; shift < 32; shift += 8) {
            int from = first >>> shift & 0xFF;
            int to = second >>> shift & 0xFF;
            color |= Math.round(from + (to - from) * part) << shift;
        }
        return color;
    }
}
