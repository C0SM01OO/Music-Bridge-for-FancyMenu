package dev.musicbridge.fancymenu.player;

/**
 * All colours of a player, with alpha first. Zero means that there is nothing at all.
 *
 * @param frame    the line around the player
 * @param title    the name of the track
 * @param text     all other texts, and the note that stands for a missing cover
 * @param bar      how much of the track has been played
 * @param barRest  the rest of the track
 * @param noCover  behind the note
 * @param button   how a button usually looks
 * @param marked   with the mouse or the keyboard
 * @param inactive if the music player does not accept the command
 */
public record PlayerColors(int background, int frame, int title, int text, int bar, int barRest, int noCover,
                           Button button, Button marked, Button inactive) {

    /**
     * @param plate  behind the icon
     * @param border around the plate
     */
    public record Button(int icon, int plate, int border) {
    }

    /** The same colours, except for those the user has chosen. Null means that there is no such choice. */
    public PlayerColors with(Integer ownBackground, Integer ownTitle, Integer ownText, Integer ownBar) {
        return new PlayerColors(ownBackground == null ? this.background : ownBackground, this.frame,
                ownTitle == null ? this.title : ownTitle, ownText == null ? this.text : ownText,
                ownBar == null ? this.bar : ownBar, this.barRest, this.noCover, this.button, this.marked,
                this.inactive);
    }
}
