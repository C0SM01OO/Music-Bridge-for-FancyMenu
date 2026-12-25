package dev.musicbridge.fancymenu.smtc;

/** Starts the helper program. */
@FunctionalInterface
public interface HelperLauncher {

    Process launch() throws HelperException;
}
