package dev.musicbridge.fancymenu.player;

/** How the parts of the music player are arranged. */
public enum PlayerShape {

    /** Everything side by side. */
    BAR(220),
    /** Everything below each other, with a large cover. */
    CARD(96),
    /** Replaces the others in small windows. Its buttons are below the texts, so it fits beside a menu. */
    SMALL(80),
    /** Even smaller: only the cover, the buttons and the progress. */
    MINI(32);

    private final int width;

    PlayerShape(int width) {
        this.width = width;
    }

    /** The usual one, in units. The height depends on the parts, see {@link PlayerForm#rows}. */
    public int width() {
        return this.width;
    }
}
