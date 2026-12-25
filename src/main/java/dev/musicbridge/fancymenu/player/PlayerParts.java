package dev.musicbridge.fancymenu.player;

/** What the user wants to see. Whether the player reports it is another question. */
public record PlayerParts(boolean cover, boolean title, boolean artist, boolean album, boolean time, boolean bar,
                          boolean buttons) {

    /** How many lines of text there are if each one stands alone. */
    public int lines() {
        return (this.title ? 1 : 0) + (this.artist ? 1 : 0) + (this.album ? 1 : 0);
    }
}
