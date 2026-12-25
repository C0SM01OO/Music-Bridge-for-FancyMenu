package dev.musicbridge.fancymenu.config;

/** What decides if several players are running. */
public enum SourceMode {
    /** Of all players that play, the one that comes first in the order of the user. */
    MAIN_PLAYER,
    /** The one that plays. As long as it does, no other one takes its place. */
    ACTIVE_PLAYER
}
