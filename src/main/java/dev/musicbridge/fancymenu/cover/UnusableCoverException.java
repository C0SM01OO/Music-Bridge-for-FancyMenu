package dev.musicbridge.fancymenu.cover;

/** The image of the player cannot be shown, and asking for it again would not help. */
final class UnusableCoverException extends Exception {

    /** @param message must not contain anything about the track, because it may end up in the log */
    UnusableCoverException(String message) {
        super(message);
    }
}
