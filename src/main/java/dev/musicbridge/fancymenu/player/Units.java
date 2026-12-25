package dev.musicbridge.fancymenu.player;

/**
 * Where the units are on the screen in which a player is drawn.
 *
 * @param size    of one unit
 * @param columns how many of them fit side by side
 * @param pixel   the size of a pixel of the window
 */
public record Units(float left, float top, float size, int columns, float pixel) {

    /**
     * A unit gets whole pixels of the window. Otherwise letters and icons would look uneven.
     *
     * @param rows how many units there have to be from top to bottom
     */
    public static Units of(Area area, int rows, double guiScale) {
        double windowHeight = area.height() * guiScale;
        double windowWidth = area.width() * guiScale;
        boolean tiny = windowHeight < rows;
        double pixels = tiny ? windowHeight / rows : Math.floor(windowHeight / rows);
        int columns = (int) (windowWidth / pixels);
        double above = tiny ? 0 : Math.floor((windowHeight - rows * pixels) / 2);
        double before = tiny ? 0 : Math.floor((windowWidth - columns * pixels) / 2);
        return new Units((float) (area.left() + before / guiScale), (float) (area.top() + above / guiScale),
                (float) (pixels / guiScale), columns, (float) (1 / guiScale));
    }

    public float x(float unit) {
        return this.left + unit * this.size;
    }

    public float y(float unit) {
        return this.top + unit * this.size;
    }

    /** The opposite of {@link #x}: where something on the screen is, in units. */
    public double column(double x) {
        return (x - this.left) / this.size;
    }

    /** The opposite of {@link #y}. */
    public double row(double y) {
        return (y - this.top) / this.size;
    }

    /** The same units, but the first row is somewhere else. */
    Units startingAt(float newTop) {
        return new Units(this.left, newTop, this.size, this.columns, this.pixel);
    }

    /** The closest place where a pixel of the window begins. Something tiny could leave the player that way. */
    float whole(float position) {
        return this.size < this.pixel ? position : Math.round(position / this.pixel) * this.pixel;
    }

    /**
     * Letters need whole pixels too.
     *
     * @param wanted the size of the letters, where 1 is the usual one
     * @return the same or a little less, because larger ones could be too large for their line
     */
    public float letters(float wanted) {
        float pixels = this.size / this.pixel;
        float whole = (float) Math.floor(wanted * pixels + 0.01) / pixels;
        return whole > 0 ? whole : wanted;
    }
}
