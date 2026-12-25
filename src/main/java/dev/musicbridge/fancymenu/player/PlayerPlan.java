package dev.musicbridge.fancymenu.player;

import java.util.List;
import java.util.stream.IntStream;

import static dev.musicbridge.fancymenu.player.PlayerForm.BAR;
import static dev.musicbridge.fancymenu.player.PlayerForm.BUTTON;
import static dev.musicbridge.fancymenu.player.PlayerForm.CARD_BAR;
import static dev.musicbridge.fancymenu.player.PlayerForm.CARD_COVER;
import static dev.musicbridge.fancymenu.player.PlayerForm.CARD_EDGE;
import static dev.musicbridge.fancymenu.player.PlayerForm.CARD_GAP;
import static dev.musicbridge.fancymenu.player.PlayerForm.CARD_SIDE_COVER;
import static dev.musicbridge.fancymenu.player.PlayerForm.COVER;
import static dev.musicbridge.fancymenu.player.PlayerForm.EDGE;
import static dev.musicbridge.fancymenu.player.PlayerForm.LINE_GAP;
import static dev.musicbridge.fancymenu.player.PlayerForm.MINI_BUTTON;
import static dev.musicbridge.fancymenu.player.PlayerForm.MINI_COVER;

/**
 * Where the parts of a player are, in units. Whatever does not fit is missing, so everything can be null, except the
 * two lists, which are empty then.
 *
 * @param lines for the texts of the track, from top to bottom
 * @param time  what has passed and how long the track is, as one text
 * @param start only what has passed. There is never this one together with {@code time}.
 * @param end   only how long the track is
 */
public record PlayerPlan(Area cover, List<Line> lines, Line time, Line start, Line end, Area bar, List<Area> buttons) {

    private static final int BUTTONS = 3;
    private static final int MAX_BUTTON_GAP = 6;
    /** Less than this is not enough for a text next to the time. */
    private static final int MIN_TEXT = 40;
    /** Less than this says nothing about the progress. */
    private static final int MIN_BAR = 24;
    /** The marker on the progress needs some space at both ends. */
    private static final int BAR_GAP = 4;
    private static final int MIN_COVER = 8;

    /** One line of text. A longer text is cut off at both ends. */
    public record Line(int left, int top, int right, boolean centered) {
    }

    /**
     * What there is to show at the moment.
     *
     * @param lines how many texts of the track there are, at most {@link PlayerForm#maxLines}
     * @param time  the width of the text, or 0 if there is none, like the next two
     * @param bar   whether the progress is known
     */
    public record Content(int lines, int time, int start, int end, boolean bar) {
    }

    /** @param columns how many units there are side by side */
    public static PlayerPlan of(PlayerForm form, Content content, int columns) {
        return switch (form.shape()) {
            case BAR -> bar(form, content, columns);
            case CARD -> card(form, content, columns);
            case SMALL -> small(form, content, columns);
            case MINI -> mini(form, content, columns);
        };
    }

    /** The cover comes first, then the buttons. The texts get the rest. */
    private static PlayerPlan bar(PlayerForm form, Content content, int columns) {
        int left = EDGE;
        int right = columns - EDGE;
        int top = form.rows() - form.barRows() + EDGE;
        int bottom = form.rows() - EDGE;
        Area cover = form.hasCoverOnTop() ? coverOnTop(left, EDGE, right) : null;
        int size = bottom - top;
        if (form.parts().cover() && !form.hasCoverOnTop() && right - left >= size) {
            boolean isRight = form.coverSide() == CoverSide.RIGHT;
            cover = Area.of(isRight ? right - size : left, top, size, size);
            left = isRight ? left : cover.right() + EDGE + 1;
            right = isRight ? cover.left() - EDGE - 1 : right;
        }
        Area bar = null;
        if (content.bar() && left < right) {
            bar = new Area(left, bottom - BAR, right, bottom);
            bottom = bar.top() - EDGE;
        }
        List<Area> buttons = List.of();
        if (form.parts().buttons() && right - left >= BUTTONS * (BUTTON + 1)) {
            buttons = buttons(right, (top + bottom - BUTTON) / 2, BUTTON, 1);
            right = buttons.get(0).left() - 1;
        }
        right -= EDGE;

        // The time is at the end of the last line. A title that stands alone keeps its line for itself.
        int timeLeft = right - content.time();
        boolean timeFits = content.time() > 0 && timeLeft - left >= MIN_TEXT;
        int lines = content.lines();
        int allLines = timeFits ? Math.min(2, lines + 1) : lines;
        int first = middle(top, bottom, allLines, form.line());
        int last = first + (allLines - 1) * form.line();
        List<Line> texts = lines(left, first, right, lines, form, false);
        if (timeFits && lines == 2) {
            texts = List.of(texts.get(0), line(left, last, timeLeft - 2 * EDGE));
        }
        return new PlayerPlan(cover, texts, timeFits ? line(timeLeft, last, right) : null, null, null, bar, buttons);
    }

    /** Everything in the middle, with the time at both ends of the progress. */
    private static PlayerPlan card(PlayerForm form, Content content, int columns) {
        int left = CARD_EDGE + 1;
        int right = columns - left;
        int top = form.top();
        int bottom = top + form.textRows();
        Area cover = null;
        List<Line> texts;
        if (form.parts().cover() && !form.hasCoverOnTop() && right - left >= CARD_SIDE_COVER) {
            boolean isRight = form.coverSide() == CoverSide.RIGHT;
            cover = Area.of(isRight ? right - CARD_SIDE_COVER : left, top, CARD_SIDE_COVER, CARD_SIDE_COVER);
            texts = lines(isRight ? left : cover.right() + CARD_GAP,
                    middle(top, bottom - CARD_GAP, content.lines(), form.line()),
                    isRight ? cover.left() - CARD_GAP : right, content.lines(), form, false);
        } else {
            if (form.hasCoverOnTop()) {
                cover = coverOnTop(left, top, right);
                top += CARD_COVER + CARD_GAP;
            }
            texts = lines(left, middle(top, bottom - LINE_GAP, content.lines(), form.line()), right, content.lines(),
                    form, true);
        }
        TimeRow time = TimeRow.of(content, left, bottom + (form.timeRows() - form.line()) / 2, right, form.line());

        int gap = Math.min(MAX_BUTTON_GAP, (right - left - BUTTONS * BUTTON) / (BUTTONS - 1));
        int buttonsRight = (columns + BUTTONS * BUTTON + (BUTTONS - 1) * gap) / 2;
        List<Area> buttons = form.parts().buttons() && gap >= 1
                ? buttons(buttonsRight, bottom + form.timeRows() + LINE_GAP, BUTTON, gap) : List.of();
        return new PlayerPlan(cover, texts, time.both(), time.start(), time.end(), time.bar(), buttons);
    }

    /** The time and the progress in one line. If there is not enough space for everything, the length goes first. */
    private record TimeRow(Line both, Line start, Line end, Area bar) {

        static TimeRow of(Content content, int left, int top, int right, int line) {
            int space = right - left;
            if (content.bar() && space > 0) {
                int end = rest(space, content.start(), content.end()) < MIN_BAR ? 0 : content.end();
                int start = rest(space, content.start(), end) < MIN_BAR ? 0 : content.start();
                int barLeft = start == 0 ? left : left + start + BAR_GAP;
                return new TimeRow(null, start == 0 ? null : line(left, top, left + start),
                        end == 0 ? null : line(right - end, top, right),
                        Area.of(barLeft, top + (line - LINE_GAP - CARD_BAR) / 2, rest(space, start, end), CARD_BAR));
            }
            Line middle = new Line(left, top, right, true);
            boolean bothFit = content.time() > 0 && content.time() <= space;
            return new TimeRow(bothFit ? middle : null,
                    !bothFit && content.start() > 0 && content.start() <= space ? middle : null, null, null);
        }

        private static int rest(int space, int start, int end) {
            return space - (start == 0 ? 0 : start + BAR_GAP) - (end == 0 ? 0 : end + BAR_GAP);
        }
    }

    /** The cover with the texts beside it, below them the time with the buttons, and the bar at the bottom. */
    private static PlayerPlan small(PlayerForm form, Content content, int columns) {
        int right = columns - EDGE;
        int top = EDGE + COVER;
        Area cover = form.parts().cover() && right - EDGE >= COVER ? Area.of(EDGE, EDGE, COVER, COVER) : null;
        int left = cover == null ? EDGE : cover.right() + EDGE + 1;
        List<Area> buttons = form.parts().buttons() && right - EDGE >= BUTTONS * (BUTTON + 1)
                ? buttons(right, top, BUTTON, 1) : List.of();
        int timeRight = buttons.isEmpty() ? right : buttons.get(0).left() - EDGE;
        boolean timeFits = content.time() > 0 && EDGE + content.time() <= timeRight;
        boolean startFits = !timeFits && content.start() > 0 && EDGE + content.start() <= timeRight;
        Line time = line(EDGE, middle(top, top + BUTTON, 1, form.line()), timeRight);
        return new PlayerPlan(cover,
                lines(left, middle(EDGE, top, content.lines(), form.line()), right, content.lines(), form, false),
                timeFits ? time : null, startFits ? time : null, null,
                content.bar() && right > EDGE ? Area.of(EDGE, top + BUTTON, right - EDGE, BAR) : null, buttons);
    }

    /** The cover takes the place of the texts. Only without it, there is the title. */
    private static PlayerPlan mini(PlayerForm form, Content content, int columns) {
        if (columns < BUTTONS * MINI_BUTTON) {
            return new PlayerPlan(null, List.of(), null, null, null, null, List.of());
        }
        int left = (columns - MINI_COVER) / 2;
        int right = left + MINI_COVER;
        int top = form.rows() - EDGE - BAR - 1 - MINI_BUTTON;
        return new PlayerPlan(form.parts().cover() ? Area.of(left, EDGE, MINI_COVER, MINI_COVER) : null,
                lines(left, middle(EDGE, top, content.lines(), form.line()), right, content.lines(), form, false),
                null, null, null, content.bar() ? Area.of(left, top + MINI_BUTTON + 1, MINI_COVER, BAR) : null,
                form.parts().buttons() ? buttons(right + 1, top, MINI_BUTTON, 0) : List.of());
    }

    /** In the middle of its place, and smaller if the player is narrow. */
    private static Area coverOnTop(int left, int top, int right) {
        int size = Math.min(CARD_COVER, right - left);
        return size < MIN_COVER ? null
                : Area.of(left + (right - left - size) / 2, top + (CARD_COVER - size) / 2, size, size);
    }

    /** Side by side, with the last one at the right edge. */
    private static List<Area> buttons(int right, int top, int size, int gap) {
        return IntStream.range(0, BUTTONS)
                .mapToObj(i -> Area.of(right - (BUTTONS - i) * (size + gap) + gap, top, size, size)).toList();
    }

    /** The first of several lines that are together in the middle. */
    private static int middle(int top, int bottom, int lines, int line) {
        return Math.floorDiv(top + bottom - lines * line + LINE_GAP, 2);
    }

    private static List<Line> lines(int left, int first, int right, int count, PlayerForm form, boolean centered) {
        return left >= right ? List.of() : IntStream.range(0, count)
                .mapToObj(i -> new Line(left, first + i * form.line(), right, centered)).toList();
    }

    private static Line line(int left, int top, int right) {
        return new Line(left, top, right, false);
    }
}
