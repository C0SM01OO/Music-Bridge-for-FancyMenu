package dev.musicbridge.fancymenu.player;

import dev.musicbridge.fancymenu.player.PlayerColors.Button;

import java.util.List;
import java.util.Optional;

/**
 * How a player looks. Everything that differs between two styles is here, so a new one only needs another entry and its
 * name in the language files.
 */
public enum PlayerStyle {

    /** Plain and dark, like the menus of the game. */
    NORMAL(new PlayerColors(0x80000000, 0, 0xFFFFFFFF, 0xFFC0C0C0, 0xFFFFFFFF, 0x40FFFFFF, 0x40FFFFFF,
            new Button(0xFFFFFFFF, 0, 0),
            new Button(0xFFFFFFFF, 0x40FFFFFF, 0),
            new Button(0xFF606060, 0, 0)), null),

    /** A cosy winter evening: violet, gold and snow. */
    CHRISTMAS(new PlayerColors(0xBF1E1640, 0xFFE8B84A, 0xFFFFF3D6, 0xFFD3C3F7, 0xFFF2C14E, 0xFF4A3B73, 0xFF2E2358,
            new Button(0xFFFFF3D6, 0xFF3A2C63, 0xFF5B478F),
            new Button(0xFFFFD75A, 0xFF5A4590, 0xFFE8B84A),
            new Button(0xFF6E678A, 0xFF2A2148, 0xFF3A3058)),
            new Winter(0xFFF4F8FF, 0xFFC3D3EE, 0xFF2F4A38, List.of(0xFFFF5A4F, 0xFFFFD75A, 0xFF5FD66B, 0xFF5FB4FF)));

    private final PlayerColors colors;
    private final Winter ornaments;

    PlayerStyle(PlayerColors colors, Winter ornaments) {
        this.colors = colors;
        this.ornaments = ornaments;
    }

    public PlayerColors colors() {
        return this.colors;
    }

    public Optional<Winter> ornaments() {
        return Optional.ofNullable(this.ornaments);
    }
}
