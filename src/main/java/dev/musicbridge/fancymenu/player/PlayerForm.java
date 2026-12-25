package dev.musicbridge.fancymenu.player;

import java.util.List;
import java.util.stream.Stream;

/**
 * Everything that decides about the size of a player. It never depends on the track, so the player always stays the
 * same while the music plays.
 *
 * @param coverSide only counts for the bar and the card
 * @param top       how many units are above the first part of a card
 * @param line      from one line of text to the next, in units. {@link #LINE} for letters of the usual size.
 */
public record PlayerForm(PlayerShape shape, CoverSide coverSide, PlayerParts parts, int top, int line) {

    public static final int MAX_LINES = 3;
    static final int LINE = 10;
    /** The letters are smaller than the lines. */
    static final int LINE_GAP = 2;

    /** Between the parts and the edge, except on a card. */
    static final int EDGE = 2;
    static final int BUTTON = 14;
    static final int BAR = 2;
    static final int COVER = 22;

    static final int CARD_BAR = 3;
    static final int CARD_EDGE = 5;
    static final int CARD_COVER = 40;
    /** If it is beside the texts. */
    static final int CARD_SIDE_COVER = 32;
    static final int CARD_GAP = 3;

    static final int MINI_COVER = 28;
    static final int MINI_BUTTON = 10;

    /**
     * @param ornaments only a card has space for them
     * @param letters   their size, where 1 is the usual one
     */
    public static PlayerForm of(PlayerShape shape, CoverSide coverSide, PlayerParts parts, boolean ornaments,
                                float letters) {
        return new PlayerForm(shape, coverSide, parts, ornaments ? Winter.ROWS : CARD_EDGE,
                Math.round(PlayerPainter.LETTER * letters) + LINE_GAP);
    }

    /** The size of the letters, where 1 is the usual one. */
    public float letters() {
        return (float) (this.line - LINE_GAP) / PlayerPainter.LETTER;
    }

    /** How many texts of the track can be below each other. */
    public int maxLines() {
        return switch (this.shape) {
            case BAR, SMALL -> 2;
            case CARD -> MAX_LINES;
            case MINI -> this.parts.cover() ? 0 : 1;
        };
    }

    /** How many units there are from top to bottom. */
    public int rows() {
        return switch (this.shape) {
            case BAR -> barRows() + (hasCoverOnTop() ? CARD_COVER + EDGE : 0);
            case CARD -> cardRows();
            case SMALL -> EDGE + COVER + BUTTON + BAR + EDGE;
            case MINI -> EDGE + (this.parts.cover() ? MINI_COVER : LINE) + MINI_BUTTON + 1 + BAR + EDGE;
        };
    }

    /** Two lines of text above the progress. Without large letters, the cover needs a little more than that. */
    int barRows() {
        return Math.max(COVER + 2 * EDGE, 2 * this.line - LINE_GAP + BAR + 3 * EDGE);
    }

    private int cardRows() {
        return this.top + textRows() + timeRows() + (this.parts.buttons() ? LINE_GAP + BUTTON : 0) + CARD_EDGE;
    }

    /** The cover, the texts and the gap below them. */
    int textRows() {
        int texts = this.parts.lines() * this.line;
        return hasCoverOnTop() ? CARD_COVER + CARD_GAP + texts
                : this.parts.cover() ? Math.max(CARD_SIDE_COVER, texts - LINE_GAP) + CARD_GAP : texts;
    }

    int timeRows() {
        return this.parts.time() || this.parts.bar() ? Math.max(LINE, this.line) : 0;
    }

    boolean hasCoverOnTop() {
        return this.parts.cover() && this.coverSide == CoverSide.TOP;
    }

    /** What can replace this one, the best one first. Large letters would not leave space for anything else there. */
    List<PlayerForm> smaller() {
        return Stream.of(PlayerShape.SMALL, PlayerShape.MINI).filter(small -> small.width() < this.shape.width())
                .map(small -> new PlayerForm(small, CoverSide.LEFT, this.parts, 0, Math.min(LINE, this.line))).toList();
    }
}
