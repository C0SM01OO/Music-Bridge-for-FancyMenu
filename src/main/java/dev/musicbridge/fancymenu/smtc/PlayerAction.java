package dev.musicbridge.fancymenu.smtc;

/** The commands without arguments that the mod sends. The helper knows some more; see docs/HELPER.md. */
public enum PlayerAction {
    PLAY("play"),
    PAUSE("pause"),
    PLAY_PAUSE("playPause"),
    NEXT("next"),
    PREVIOUS("previous");

    private final String protocolName;

    PlayerAction(String protocolName) {
        this.protocolName = protocolName;
    }

    String protocolName() {
        return this.protocolName;
    }
}
