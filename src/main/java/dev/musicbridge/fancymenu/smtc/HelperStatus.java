package dev.musicbridge.fancymenu.smtc;

import dev.musicbridge.fancymenu.smtc.HelperException.Reason;

import java.util.Optional;

/** @param problem why the helper is not running; empty unless it has failed */
public record HelperStatus(State state, Optional<Reason> problem) {

    public enum State {
        /** Not needed yet. It starts with the first request. */
        IDLE,
        RUNNING,
        /** It has failed and will be started again after a waiting time. */
        WAITING,
        /** It has failed for good. */
        FAILED,
        CLOSED
    }
}
