package dev.musicbridge.fancymenu.player;

import dev.musicbridge.fancymenu.player.PlayerPlan.Content;
import dev.musicbridge.fancymenu.player.PlayerPlan.Line;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlayerPlanTest {

    private static final PlayerParts ALL = new PlayerParts(true, true, true, false, true, true, true);
    /** Title and artist, "0:00 / 0:00", "0:00" and "0:00". */
    private static final Content MUSIC = new Content(2, 55, 24, 24, true);

    private static PlayerForm usual(PlayerShape shape) {
        return form(shape, shape == PlayerShape.CARD ? CoverSide.TOP : CoverSide.LEFT, ALL);
    }

    private static PlayerForm form(PlayerShape shape, CoverSide side, PlayerParts parts) {
        return PlayerForm.of(shape, side, parts, true, 1);
    }

    private static PlayerPlan plan(PlayerShape shape, Content content, int columns) {
        return PlayerPlan.of(usual(shape), content, columns);
    }

    private static Line line(int left, int top, int right) {
        return new Line(left, top, right, false);
    }

    private static Line centered(int left, int top, int right) {
        return new Line(left, top, right, true);
    }

    /** All combinations that make a difference. Only the number of the texts matters, not which ones they are. */
    private static List<PlayerParts> allParts() {
        List<PlayerParts> parts = new ArrayList<>();
        for (int i = 0; i < 16; i++) {
            for (int lines = 0; lines <= 3; lines++) {
                parts.add(new PlayerParts((i & 1) == 0, lines > 0, lines > 1, lines > 2, (i & 2) == 0, (i & 4) == 0,
                        (i & 8) == 0));
            }
        }
        return parts;
    }

    private static Stream<Area> areas(PlayerForm form, PlayerPlan plan) {
        Stream<Line> lines = Stream.concat(plan.lines().stream(),
                Stream.of(plan.time(), plan.start(), plan.end()).filter(Objects::nonNull));
        int height = Math.round(PlayerPainter.LETTER * form.letters());
        return Stream.concat(Stream.concat(Stream.of(plan.cover(), plan.bar()).filter(Objects::nonNull),
                plan.buttons().stream()),
                lines.map(line -> new Area(line.left(), line.top(), line.right(), line.top() + height)));
    }

    // --- everything that is possible ---

    @ParameterizedTest
    @EnumSource(PlayerShape.class)
    void nothingOverlapsAndNothingLeavesThePlayer(PlayerShape shape) {
        for (PlayerParts parts : allParts()) {
            for (CoverSide side : CoverSide.values()) {
                for (float letters : new float[]{0.5F, 1, 1.5F, 2}) {
                    if (letters > 1 && (shape == PlayerShape.SMALL || shape == PlayerShape.MINI)) {
                        continue;
                    }
                    PlayerForm form = PlayerForm.of(shape, side, parts, letters < 1, letters);
                    for (int lines = 0; lines <= Math.min(form.maxLines(), parts.lines()); lines++) {
                        for (int start : parts.time() ? new int[]{0, 16, 25, 60} : new int[]{0}) {
                            int end = start == 60 ? 0 : start;
                            check(form, new Content(lines, start == 0 ? 0 : start + end + 7, start, end, parts.bar()));
                        }
                    }
                }
            }
        }
    }

    private static void check(PlayerForm form, Content content) {
        for (int columns = 1; columns <= 300; columns += columns < 120 ? 1 : 20) {
            PlayerPlan plan = PlayerPlan.of(form, content, columns);
            List<Area> areas = areas(form, plan).toList();
            Area player = Area.of(0, 0, columns, form.rows());
            for (int i = 0; i < areas.size(); i++) {
                if (areas.get(i).isEmpty() || !player.contains(areas.get(i))) {
                    throw new AssertionError("outside: " + form + " " + content + " " + columns + " " + plan);
                }
                for (int j = i + 1; j < areas.size(); j++) {
                    if (areas.get(i).overlaps(areas.get(j))) {
                        throw new AssertionError("overlap: " + form + " " + content + " " + columns + " " + plan);
                    }
                }
            }
            assertTrue(plan.time() == null || plan.start() == null && plan.end() == null);
        }
    }

    /** What the user has not chosen is never there, and everything else has its place in a player of the usual width. */
    @ParameterizedTest
    @EnumSource(PlayerShape.class)
    void everyPartCanBeMissing(PlayerShape shape) {
        for (PlayerParts parts : allParts()) {
            for (CoverSide side : CoverSide.values()) {
                PlayerForm form = form(shape, side, parts);
                int lines = Math.min(form.maxLines(), parts.lines());
                PlayerPlan plan = PlayerPlan.of(form, new Content(lines, parts.time() ? 55 : 0, parts.time() ? 24 : 0,
                        parts.time() ? 24 : 0, parts.bar()), shape.width());
                assertEquals(parts.cover(), plan.cover() != null, "" + form);
                assertEquals(lines, plan.lines().size(), "" + form);
                assertEquals(parts.bar(), plan.bar() != null, "" + form);
                assertEquals(parts.buttons() ? 3 : 0, plan.buttons().size(), "" + form);
                boolean hasTime = plan.time() != null || plan.start() != null;
                assertEquals(parts.time() && shape != PlayerShape.MINI, hasTime, "" + form);
            }
        }
    }

    // --- the usual sizes, exactly ---

    /** As in version 0.2.0, because layouts contain this size. */
    @Test
    void bar() {
        assertEquals(26, usual(PlayerShape.BAR).rows());
        assertEquals(new PlayerPlan(Area.of(2, 2, 22, 22), List.of(line(27, 2, 171), line(27, 12, 112)),
                line(116, 12, 171), null, null, new Area(27, 22, 218, 24),
                List.of(Area.of(174, 4, 14, 14), Area.of(189, 4, 14, 14), Area.of(204, 4, 14, 14))),
                plan(PlayerShape.BAR, MUSIC, 220));
    }

    @Test
    void theCoverOfABarCanBeElsewhere() {
        PlayerPlan right = PlayerPlan.of(form(PlayerShape.BAR, CoverSide.RIGHT, ALL), MUSIC, 220);
        assertEquals(Area.of(196, 2, 22, 22), right.cover());
        assertEquals(new Area(2, 22, 193, 24), right.bar());
        assertEquals(Area.of(179, 4, 14, 14), right.buttons().get(2));
        assertEquals(line(2, 2, 146), right.lines().get(0));

        PlayerForm top = form(PlayerShape.BAR, CoverSide.TOP, ALL);
        assertEquals(68, top.rows());
        PlayerPlan below = PlayerPlan.of(top, MUSIC, 220);
        assertEquals(Area.of(90, 2, 40, 40), below.cover());
        assertEquals(new Area(2, 64, 218, 66), below.bar());
        assertEquals(26, form(PlayerShape.BAR, CoverSide.TOP, new PlayerParts(false, true, true, false, true, true, true))
                .rows());
    }

    @Test
    void card() {
        assertEquals(96, PlayerShape.CARD.width());
        assertEquals(106, usual(PlayerShape.CARD).rows());
        assertEquals(new PlayerPlan(Area.of(28, 12, 40, 40), List.of(centered(6, 55, 90), centered(6, 65, 90)), null,
                line(6, 75, 30), line(66, 75, 90), Area.of(34, 77, 28, 3),
                List.of(Area.of(21, 87, 14, 14), Area.of(41, 87, 14, 14), Area.of(61, 87, 14, 14))),
                plan(PlayerShape.CARD, MUSIC, 96));
    }

    /** Without ornaments, the cover begins closer to the edge. */
    @Test
    void aPlainCardIsShorter() {
        PlayerForm plain = PlayerForm.of(PlayerShape.CARD, CoverSide.TOP, ALL, false, 1);
        assertEquals(99, plain.rows());
        assertEquals(Area.of(28, 5, 40, 40), PlayerPlan.of(plain, MUSIC, 96).cover());
    }

    @Test
    void theCoverOfACardCanBeBesideTheTexts() {
        PlayerForm left = form(PlayerShape.CARD, CoverSide.LEFT, ALL);
        assertEquals(78, left.rows());
        PlayerPlan plan = PlayerPlan.of(left, MUSIC, 120);
        assertEquals(Area.of(6, 12, 32, 32), plan.cover());
        assertEquals(List.of(line(41, 19, 114), line(41, 29, 114)), plan.lines());
        plan = PlayerPlan.of(form(PlayerShape.CARD, CoverSide.RIGHT, ALL), MUSIC, 120);
        assertEquals(Area.of(82, 12, 32, 32), plan.cover());
        assertEquals(List.of(line(6, 19, 79), line(6, 29, 79)), plan.lines());
    }

    /** First the length of the track disappears, then what has passed. The progress says the most. */
    @ParameterizedTest
    @CsvSource({"24, 24, true, true, 34, 62", "26, 26, true, true, 36, 60", "27, 27, true, false, 37, 90",
            "56, 56, true, false, 66, 90", "57, 57, false, false, 6, 90", "0, 0, false, false, 6, 90"})
    void theProgressOfACardNeedsSpace(int start, int end, boolean hasStart, boolean hasEnd, int barLeft, int barRight) {
        PlayerPlan plan = plan(PlayerShape.CARD, new Content(2, 0, start, end, true), 96);
        assertEquals(List.of(hasStart, hasEnd), List.of(plan.start() != null, plan.end() != null));
        assertEquals(new Area(barLeft, 77, barRight, 80), plan.bar());
    }

    /** Radio stations have no end. */
    @Test
    void withoutProgressTheTimeIsInTheMiddle() {
        assertEquals(centered(6, 75, 90), plan(PlayerShape.CARD, new Content(1, 24, 24, 0, false), 96).time());
        assertEquals(List.of(centered(6, 60, 90)), plan(PlayerShape.CARD, new Content(1, 24, 24, 0, false), 96).lines());
        PlayerPlan withoutBar = plan(PlayerShape.CARD, new Content(2, 85, 30, 48, false), 96);
        assertNull(withoutBar.time());
        assertEquals(centered(6, 75, 90), withoutBar.start());
    }

    @Test
    void small() {
        assertEquals(42, usual(PlayerShape.SMALL).rows());
        assertEquals(new PlayerPlan(Area.of(2, 2, 22, 22), List.of(line(27, 4, 78), line(27, 14, 78)), null,
                line(2, 27, 32), null, new Area(2, 38, 78, 40),
                List.of(Area.of(34, 24, 14, 14), Area.of(49, 24, 14, 14), Area.of(64, 24, 14, 14))),
                plan(PlayerShape.SMALL, MUSIC, 80));
        assertEquals(List.of(line(27, 9, 78)), plan(PlayerShape.SMALL, new Content(1, 55, 24, 24, true), 80).lines(),
                "one line is in the middle of the cover");

        PlayerForm withoutButtons = form(PlayerShape.SMALL, CoverSide.LEFT,
                new PlayerParts(true, true, true, false, true, true, false));
        assertEquals(line(2, 27, 78), PlayerPlan.of(withoutButtons, MUSIC, 80).time());
        assertNull(PlayerPlan.of(withoutButtons, MUSIC, 80).start());
        assertNotNull(plan(PlayerShape.SMALL, new Content(2, 70, 30, 30, true), 80).start());
        assertNull(plan(PlayerShape.SMALL, new Content(2, 70, 31, 31, true), 80).start());
    }

    @Test
    void mini() {
        assertEquals(45, usual(PlayerShape.MINI).rows());
        assertEquals(new PlayerPlan(Area.of(2, 2, 28, 28), List.of(), null, null, null, Area.of(2, 41, 28, 2),
                List.of(Area.of(1, 30, 10, 10), Area.of(11, 30, 10, 10), Area.of(21, 30, 10, 10))),
                plan(PlayerShape.MINI, new Content(0, 55, 24, 24, true), 32));
        PlayerForm withoutCover = form(PlayerShape.MINI, CoverSide.LEFT,
                new PlayerParts(false, true, true, false, true, true, true));
        assertEquals(27, withoutCover.rows());
        assertEquals(new PlayerPlan(null, List.of(line(2, 3, 30)), null, null, null, Area.of(2, 23, 28, 2),
                List.of(Area.of(1, 12, 10, 10), Area.of(11, 12, 10, 10), Area.of(21, 12, 10, 10))),
                PlayerPlan.of(withoutCover, new Content(1, 55, 24, 24, true), 32));
    }

    @Test
    void lessSpaceMeansLessParts() {
        assertNotNull(plan(PlayerShape.BAR, MUSIC, 171).time());
        assertNull(plan(PlayerShape.BAR, MUSIC, 170).time());
        assertEquals(3, plan(PlayerShape.BAR, MUSIC, 74).buttons().size());
        assertEquals(0, plan(PlayerShape.BAR, MUSIC, 73).buttons().size());
        assertNotNull(plan(PlayerShape.BAR, MUSIC, 26).cover());
        assertNull(plan(PlayerShape.BAR, MUSIC, 25).cover());
        assertEquals(3, plan(PlayerShape.CARD, MUSIC, 56).buttons().size());
        assertEquals(0, plan(PlayerShape.CARD, MUSIC, 55).buttons().size());
        assertEquals(Area.of(6, 22, 20, 20), plan(PlayerShape.CARD, MUSIC, 32).cover());
        assertNull(plan(PlayerShape.CARD, MUSIC, 19).cover());
        assertEquals(3, plan(PlayerShape.SMALL, MUSIC, 49).buttons().size());
        assertEquals(0, plan(PlayerShape.SMALL, MUSIC, 48).buttons().size());
        Content mini = new Content(0, 55, 24, 24, true);
        assertEquals(List.of(), areas(usual(PlayerShape.MINI), plan(PlayerShape.MINI, mini, 29)).toList());
        assertNotNull(plan(PlayerShape.MINI, mini, 30).cover());
    }

    // --- what the user can change ---

    /** Every part that is missing makes a card shorter. A bar always has space for two lines. */
    @Test
    void theHeightDependsOnTheParts() {
        assertEquals(106 - 43, card(new PlayerParts(false, true, true, false, true, true, true)));
        assertEquals(106 - 10, card(new PlayerParts(true, true, false, false, true, true, true)));
        assertEquals(106 + 10, card(new PlayerParts(true, true, true, true, true, true, true)));
        assertEquals(106 - 16, card(new PlayerParts(true, true, true, false, true, true, false)));
        assertEquals(106, card(new PlayerParts(true, true, true, false, false, true, true)));
        assertEquals(106 - 10, card(new PlayerParts(true, true, true, false, false, false, true)));
        assertEquals(26, form(PlayerShape.BAR, CoverSide.LEFT, new PlayerParts(false, false, false, false, false, false,
                false)).rows());
    }

    private static int card(PlayerParts parts) {
        return form(PlayerShape.CARD, CoverSide.TOP, parts).rows();
    }

    @ParameterizedTest
    @CsvSource({"0.5, 6, 26, 98", "0.9, 9, 26, 104", "1, 10, 26, 106", "1.5, 14, 34, 118", "2, 18, 42, 130"})
    void largerLettersNeedMoreSpace(float letters, int line, int bar, int card) {
        assertEquals(line, PlayerForm.of(PlayerShape.BAR, CoverSide.LEFT, ALL, true, letters).line());
        assertEquals(bar, PlayerForm.of(PlayerShape.BAR, CoverSide.LEFT, ALL, true, letters).rows());
        assertEquals(card, PlayerForm.of(PlayerShape.CARD, CoverSide.TOP, ALL, true, letters).rows());
    }

    /** They have to fit where hardly anything else does. */
    @Test
    void theSmallPlayersNeverHaveLargeLetters() {
        List<PlayerForm> smaller = PlayerForm.of(PlayerShape.CARD, CoverSide.RIGHT, ALL, true, 2).smaller();
        assertEquals(List.of(PlayerShape.SMALL, PlayerShape.MINI), smaller.stream().map(PlayerForm::shape).toList());
        assertEquals(List.of(42, 45), smaller.stream().map(PlayerForm::rows).toList());
        assertEquals(List.of(1F, 1F), smaller.stream().map(PlayerForm::letters).toList());
        assertEquals(List.of(), form(PlayerShape.MINI, CoverSide.LEFT, ALL).smaller());
    }
}
