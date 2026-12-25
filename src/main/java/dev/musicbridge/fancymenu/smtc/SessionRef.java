package dev.musicbridge.fancymenu.smtc;

/**
 * Identifies a media session. The helper counts its sessions from the beginning after every start, so the number of
 * the start is part of the identity. Otherwise a command could reach the wrong player after a restart.
 */
public record SessionRef(int helperRun, String id) {

    @Override
    public String toString() {
        return this.helperRun + "/" + this.id;
    }
}
