package dev.musicbridge.fancymenu.player;

import java.util.function.Consumer;

/** Small drawings that consist of squares, like those of Minecraft. */
public enum PixelIcon {

    PREVIOUS(
            "##.....#",
            "##....##",
            "##..####",
            "##.#####",
            "##.#####",
            "##..####",
            "##....##",
            "##.....#"),
    PLAY(
            "##......",
            "####....",
            "######..",
            "########",
            "########",
            "######..",
            "####....",
            "##......"),
    PAUSE(
            "###..###",
            "###..###",
            "###..###",
            "###..###",
            "###..###",
            "###..###",
            "###..###",
            "###..###"),
    NEXT(
            "#.....##",
            "##....##",
            "####..##",
            "#####.##",
            "#####.##",
            "####..##",
            "##....##",
            "#.....##"),
    NOTE(
            "...#######",
            "...#######",
            "...#.....#",
            "...#.....#",
            "...#.....#",
            "...#.....#",
            ".###...###",
            "####..####",
            "####..####",
            ".##....##."),
    SNOWFLAKE(
            "...#...",
            ".#.#.#.",
            "..###..",
            "#######",
            "..###..",
            ".#.#.#.",
            "...#...");

    private final String[] rows;

    PixelIcon(String... rows) {
        this.rows = rows;
    }

    /** The rectangles of the icon in the middle of an area. An icon that is larger than the area stands out evenly. */
    void forEachRectangle(Area area, Consumer<Area> action) {
        int x = Math.floorDiv(area.left() + area.right() - this.rows[0].length(), 2);
        int y = Math.floorDiv(area.top() + area.bottom() - this.rows.length, 2);
        for (String row : this.rows) {
            for (int start = row.indexOf('#'); start >= 0; ) {
                int end = row.indexOf('.', start) < 0 ? row.length() : row.indexOf('.', start);
                action.accept(new Area(x + start, y, x + end, y + 1));
                start = row.indexOf('#', end);
            }
            y++;
        }
    }
}
