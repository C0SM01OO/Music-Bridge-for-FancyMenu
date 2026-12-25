package dev.musicbridge.fancymenu.service;

import dev.musicbridge.fancymenu.smtc.HelperException;

/** What happened to a command of the user. */
public enum CommandResult {
    /** Windows has passed the command on. The player reacts a moment later. */
    ACCEPTED,
    /** It came too soon after the previous command and was ignored. */
    RATE_LIMITED,
    /** There is no player, or the wanted one is not running. */
    NO_PLAYER,
    /** The player does not offer this command right now. */
    UNSUPPORTED,
    /** The player or Windows refused the command. */
    REJECTED,
    /** Nobody knows whether the command had an effect. */
    NO_ANSWER,
    /** The mod is turned off, or the helper is not running. */
    UNAVAILABLE;

    static CommandResult of(Throwable failure) {
        if (failure == null) {
            return ACCEPTED;
        }
        return switch (HelperException.reasonOf(failure)) {
            case NO_SESSION -> NO_PLAYER;
            case UNSUPPORTED -> UNSUPPORTED;
            case REJECTED -> REJECTED;
            case PLAYER_TIMEOUT, NO_ANSWER, CONNECTION_LOST -> NO_ANSWER;
            default -> UNAVAILABLE;
        };
    }
}
