package dev.musicbridge.fancymenu.model;

/**
 * What a player accepts at the moment. That can change with every track. Everything else has no effect.
 *
 * @param seek whether the position can be changed
 */
public record PlayerControls(boolean playPause, boolean next, boolean previous, boolean seek) {

    public static final PlayerControls NONE = new PlayerControls(false, false, false, false);
}
