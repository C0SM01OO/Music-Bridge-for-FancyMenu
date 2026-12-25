package dev.musicbridge.fancymenu.model;

/** What the player is currently doing. */
public enum PlaybackStatus {
    PLAYING,
    PAUSED,
    STOPPED,
    /** There is no session, or the player did not report a usable status. */
    UNKNOWN
}
