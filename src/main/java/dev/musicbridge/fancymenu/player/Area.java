package dev.musicbridge.fancymenu.player;

/** A rectangle. Its right and its lower edge do not belong to it any more. */
public record Area(int left, int top, int right, int bottom) {

    public static Area of(int x, int y, int width, int height) {
        return new Area(x, y, x + width, y + height);
    }

    public int width() {
        return this.right - this.left;
    }

    public int height() {
        return this.bottom - this.top;
    }

    public boolean isEmpty() {
        return width() <= 0 || height() <= 0;
    }

    public boolean contains(Area other) {
        return this.left <= other.left && this.top <= other.top
                && this.right >= other.right && this.bottom >= other.bottom;
    }

    public boolean contains(double x, double y) {
        return x >= this.left && x < this.right && y >= this.top && y < this.bottom;
    }

    /** Rectangles that only touch each other do not overlap. */
    public boolean overlaps(Area other) {
        return this.left < other.right && other.left < this.right && this.top < other.bottom && other.top < this.bottom;
    }

    public Area moved(int x, int y) {
        return new Area(this.left + x, this.top + y, this.right + x, this.bottom + y);
    }
}
