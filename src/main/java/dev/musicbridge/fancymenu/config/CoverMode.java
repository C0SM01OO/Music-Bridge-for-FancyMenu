package dev.musicbridge.fancymenu.config;

/** How a cover image is handed to FancyMenu. */
public enum CoverMode {
    /** As a PNG file inside the game directory. Layouts use it as a local image source. */
    PNG_FILE,
    /** As a texture that exists only in memory. Layouts use it as a Minecraft resource. */
    DYNAMIC_TEXTURE
}
