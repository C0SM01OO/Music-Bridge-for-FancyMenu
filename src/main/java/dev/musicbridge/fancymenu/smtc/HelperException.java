package dev.musicbridge.fancymenu.smtc;

import java.util.Objects;

/**
 * Something between the mod and the player did not work. Messages end up in the log, so they never contain paths or
 * track metadata.
 */
public final class HelperException extends Exception {

    /** What a problem means for the running helper program. */
    enum Effect {
        /** Only this request failed. */
        NONE,
        /** The helper has to be started again. */
        RESTART,
        /** Starting it again would fail in the same way. */
        GIVE_UP
    }

    public enum Reason {
        /** The media session does not exist any more. */
        NO_SESSION(Effect.NONE),
        NO_COVER(Effect.NONE),
        /** The session already plays another track than the requested one. */
        TRACK_CHANGED(Effect.NONE),
        /** The cover is larger than the protocol allows. */
        TOO_LARGE(Effect.NONE),
        /** The player does not offer this command right now. */
        UNSUPPORTED(Effect.NONE),
        /** The player or Windows refused the command. */
        REJECTED(Effect.NONE),
        /** The helper works, but the player did not react in time. */
        PLAYER_TIMEOUT(Effect.NONE),
        /** This Windows has no media sessions. */
        SMTC_UNAVAILABLE(Effect.NONE),
        /** The helper reported another problem. */
        HELPER_ERROR(Effect.NONE),
        /** The helper did not answer in time. It is started again if this goes on. */
        NO_ANSWER(Effect.NONE),
        /** Too many requests are waiting, or this one has waited for too long. */
        OVERLOADED(Effect.NONE),
        /** The helper is not running at the moment. */
        NOT_RUNNING(Effect.NONE),
        /** The game is closing or the mod was turned off. */
        CLOSED(Effect.NONE),

        /** The helper has ended. */
        CONNECTION_LOST(Effect.RESTART),
        /** The helper sent something that is not part of the protocol. */
        INVALID_ANSWER(Effect.RESTART),
        /** The helper could not be written to its folder, for example because of missing permissions. */
        INSTALL_FAILED(Effect.RESTART),
        /** Windows could not start the program. */
        START_FAILED(Effect.RESTART),

        /** Windows or an antivirus program does not allow the helper to run. */
        BLOCKED(Effect.GIVE_UP),
        /** The installed file is not the one that belongs to the mod, or files were added to its folder. */
        NOT_TRUSTED(Effect.GIVE_UP),
        /** The mod file contains no usable helper. */
        PACKAGE_DAMAGED(Effect.GIVE_UP),
        /** The helper only exists for Windows. */
        UNSUPPORTED_SYSTEM(Effect.GIVE_UP),
        /** A bug in the mod. */
        INTERNAL(Effect.GIVE_UP);

        private final Effect effect;

        Reason(Effect effect) {
            this.effect = effect;
        }

        Effect effect() {
            return this.effect;
        }
    }

    private final Reason reason;

    HelperException(Reason reason, String message) {
        super(message);
        this.reason = Objects.requireNonNull(reason, "reason");
    }

    public Reason reason() {
        return this.reason;
    }

    /** The reason of a failed future, whatever it was wrapped in. */
    public static Reason reasonOf(Throwable failure) {
        for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
            if (cause instanceof HelperException exception) {
                return exception.reason();
            }
        }
        return Reason.INTERNAL;
    }
}
