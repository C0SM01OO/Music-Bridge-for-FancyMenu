package dev.musicbridge.fancymenu.validation;

/** An inclusive range of allowed integers. */
public record IntRange(int min, int max) {

    public IntRange {
        if (min > max) {
            throw new IllegalArgumentException("Range minimum " + min + " is above its maximum " + max);
        }
    }

    public boolean contains(int value) {
        return value >= this.min && value <= this.max;
    }

    /** Returns {@code value} unchanged, or throws if it is outside this range. */
    public int require(String name, int value) {
        if (!contains(value)) {
            throw new IllegalArgumentException(name + " must be between " + this.min + " and " + this.max + ", got " + value);
        }
        return value;
    }
}
