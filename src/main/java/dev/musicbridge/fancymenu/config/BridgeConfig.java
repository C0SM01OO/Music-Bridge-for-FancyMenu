package dev.musicbridge.fancymenu.config;

import dev.musicbridge.fancymenu.model.MusicSource;
import dev.musicbridge.fancymenu.player.PlayerStyle;
import dev.musicbridge.fancymenu.validation.Checks;
import dev.musicbridge.fancymenu.validation.IntRange;

import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * An immutable set of valid settings, independent of Forge and of any file.
 *
 * <p>The constructors reject invalid values and contradictory combinations. Repairing values that come from a file is
 * the job of {@link BridgeConfigReader}.
 */
public record BridgeConfig(Source source, Covers covers, Behavior behavior, Display display, Look look, Hud hud,
                           Screens screens) {

    /** The single definition of all default values. */
    public static final BridgeConfig DEFAULTS = new BridgeConfig(
            new Source(true, SourceMode.MAIN_PLAYER, Optional.empty(), List.of(MusicSource.values()), 1000, 1500, 1000),
            new Covers(true, CoverMode.PNG_FILE, "fmmusicbridge/covers", 256, 2048, 4096, 32),
            new Behavior(true, false, true, NoSessionBehavior.SHOW_FALLBACK, 3000),
            new Display("", "", "", MissingMetadataBehavior.USE_FALLBACK, true, true, 250),
            new Look(PlayerStyle.CHRISTMAS, true, true),
            new Hud(false, HudMode.ALWAYS, 5, HudCorner.BOTTOM_RIGHT, 4, 4, 100, 100),
            new Screens(true, true, true, true, WindowPlace.ABOVE));

    public BridgeConfig {
        Objects.requireNonNull(source, "source");
        Objects.requireNonNull(covers, "covers");
        Objects.requireNonNull(behavior, "behavior");
        Objects.requireNonNull(display, "display");
        Objects.requireNonNull(look, "look");
        Objects.requireNonNull(hud, "hud");
        Objects.requireNonNull(screens, "screens");
        if (display.updateIntervalMs() > source.refreshIntervalMs()) {
            throw new IllegalArgumentException("display.updateIntervalMs must not exceed source.refreshIntervalMs");
        }
    }

    public BridgeConfig with(Source other) {
        return new BridgeConfig(other, this.covers, this.behavior, this.display, this.look, this.hud, this.screens);
    }

    public BridgeConfig with(Covers other) {
        return new BridgeConfig(this.source, other, this.behavior, this.display, this.look, this.hud, this.screens);
    }

    public BridgeConfig with(Behavior other) {
        return new BridgeConfig(this.source, this.covers, other, this.display, this.look, this.hud, this.screens);
    }

    public BridgeConfig with(Display other) {
        return new BridgeConfig(this.source, this.covers, this.behavior, other, this.look, this.hud, this.screens);
    }

    public BridgeConfig with(Look other) {
        return new BridgeConfig(this.source, this.covers, this.behavior, this.display, other, this.hud, this.screens);
    }

    public BridgeConfig with(Hud other) {
        return new BridgeConfig(this.source, this.covers, this.behavior, this.display, this.look, other, this.screens);
    }

    public BridgeConfig with(Screens other) {
        return new BridgeConfig(this.source, this.covers, this.behavior, this.display, this.look, this.hud, other);
    }

    /**
     * Which player is used and how often it is read.
     *
     * @param autoSelect        choose between all players; otherwise only {@code preferred} is used
     * @param mode              what decides between them; only for {@code autoSelect}
     * @param preferred         the player to favour; required when {@code autoSelect} is off
     * @param tieBreakOrder     every source exactly once; the first one is the main player
     * @param refreshIntervalMs time between two reads
     * @param switchDelayMs     how long another player must be the better choice before switching to it
     * @param stateHoldMs       how long the last state survives a vanished session, to avoid flicker between tracks
     */
    public record Source(boolean autoSelect, SourceMode mode, Optional<MusicSource> preferred,
                         List<MusicSource> tieBreakOrder, int refreshIntervalMs, int switchDelayMs, int stateHoldMs) {

        public static final IntRange REFRESH_INTERVAL_MS = new IntRange(250, 10_000);
        public static final IntRange SWITCH_DELAY_MS = new IntRange(0, 10_000);
        public static final IntRange STATE_HOLD_MS = new IntRange(0, 5_000);

        public Source {
            Objects.requireNonNull(mode, "source.mode");
            Objects.requireNonNull(preferred, "source.preferred");
            tieBreakOrder = List.copyOf(tieBreakOrder);
            if (tieBreakOrder.size() != MusicSource.values().length
                    || !EnumSet.copyOf(tieBreakOrder).equals(EnumSet.allOf(MusicSource.class))) {
                throw new IllegalArgumentException("source.tieBreakOrder must contain every source exactly once");
            }
            REFRESH_INTERVAL_MS.require("source.refreshIntervalMs", refreshIntervalMs);
            SWITCH_DELAY_MS.require("source.switchDelayMs", switchDelayMs);
            STATE_HOLD_MS.require("source.stateHoldMs", stateHoldMs);
            if (!autoSelect && preferred.isEmpty()) {
                throw new IllegalArgumentException("source.preferred is required when source.autoSelect is off");
            }
        }
    }

    /**
     * How cover images are processed.
     *
     * @param directory       relative to {@link #BASE_DIRECTORY}
     * @param targetSizePx    largest edge length of the finished cover
     * @param maxSourceSizePx larger images from the player are ignored
     * @param maxDataKiB      larger image data from the player is ignored
     * @param cacheSize       how many finished covers are kept
     */
    public record Covers(boolean enabled, CoverMode mode, String directory, int targetSizePx, int maxSourceSizePx,
                         int maxDataKiB, int cacheSize) {

        /** Relative to the game directory. The editor of FancyMenu only accepts files from here. */
        public static final String BASE_DIRECTORY = "config/fancymenu/assets";

        public static final IntRange TARGET_SIZE_PX = new IntRange(32, 1024);
        public static final IntRange MAX_SOURCE_SIZE_PX = new IntRange(256, 8192);
        public static final IntRange MAX_DATA_KIB = new IntRange(64, 4096);
        /** Not less than two, because a layout can still show the previous cover for a moment. */
        public static final IntRange CACHE_SIZE = new IntRange(2, 500);

        public Covers {
            Objects.requireNonNull(mode, "covers.mode");
            Checks.relativeDirectory("covers.directory", directory);
            TARGET_SIZE_PX.require("covers.targetSizePx", targetSizePx);
            MAX_SOURCE_SIZE_PX.require("covers.maxSourceSizePx", maxSourceSizePx);
            MAX_DATA_KIB.require("covers.maxDataKiB", maxDataKiB);
            CACHE_SIZE.require("covers.cacheSize", cacheSize);
            if (targetSizePx > maxSourceSizePx) {
                throw new IllegalArgumentException("covers.targetSizePx must not exceed covers.maxSourceSizePx");
            }
        }
    }

    /**
     * General behaviour of the mod.
     *
     * @param autoRefresh     read the player periodically; otherwise only on request
     * @param helperTimeoutMs how long to wait for an answer from the helper process
     */
    public record Behavior(boolean enabled, boolean diagnosticLogging, boolean autoRefresh,
                           NoSessionBehavior noSession, int helperTimeoutMs) {

        public static final IntRange HELPER_TIMEOUT_MS = new IntRange(500, 30_000);

        public Behavior {
            Objects.requireNonNull(noSession, "behavior.noSession");
            HELPER_TIMEOUT_MS.require("behavior.helperTimeoutMs", helperTimeoutMs);
        }
    }

    /**
     * What layouts show.
     *
     * @param splitArtistAlbum    Apple Music reports artist and album as one text; separate the two
     * @param interpolatePosition advance the position smoothly between two reads
     * @param updateIntervalMs    how often shown values may change; at most the refresh interval
     */
    public record Display(String fallbackTitle, String fallbackArtist, String fallbackAlbum,
                          MissingMetadataBehavior missingMetadata, boolean splitArtistAlbum,
                          boolean interpolatePosition, int updateIntervalMs) {

        public static final int MAX_FALLBACK_LENGTH = 128;
        public static final IntRange UPDATE_INTERVAL_MS = new IntRange(50, 1_000);

        public Display {
            Checks.text("display.fallbackTitle", fallbackTitle, MAX_FALLBACK_LENGTH);
            Checks.text("display.fallbackArtist", fallbackArtist, MAX_FALLBACK_LENGTH);
            Checks.text("display.fallbackAlbum", fallbackAlbum, MAX_FALLBACK_LENGTH);
            Objects.requireNonNull(missingMetadata, "display.missingMetadata");
            UPDATE_INTERVAL_MS.require("display.updateIntervalMs", updateIntervalMs);
        }
    }

    /**
     * How the music player of this mod looks.
     *
     * @param style      for all players that have no style of their own in the layout editor
     * @param animations long texts move, and a new track replaces the last one gently
     * @param twinkle    the lights of a style change their brightness, but only together with {@code animations}
     */
    public record Look(PlayerStyle style, boolean animations, boolean twinkle) {

        public Look {
            Objects.requireNonNull(style, "look.style");
        }
    }

    /**
     * The small music player in the game. It uses the colours of {@link Look}.
     *
     * @param seconds how long it stays after a new track; only for {@link HudMode#AFTER_TRACK_CHANGE}
     * @param offsetX the distance to the side of the screen, in the units of Minecraft's buttons
     * @param offsetY the distance to the upper or lower edge
     */
    public record Hud(boolean enabled, HudMode mode, int seconds, HudCorner corner, int offsetX, int offsetY,
                      int scalePercent, int opacityPercent) {

        public static final IntRange SECONDS = new IntRange(1, 60);
        public static final IntRange OFFSET = new IntRange(0, 200);
        public static final IntRange SCALE_PERCENT = new IntRange(50, 200);
        /** Texts that are almost transparent would be visible again in Minecraft. */
        public static final IntRange OPACITY_PERCENT = new IntRange(10, 100);

        public Hud {
            Objects.requireNonNull(mode, "hud.mode");
            Objects.requireNonNull(corner, "hud.corner");
            SECONDS.require("hud.seconds", seconds);
            OFFSET.require("hud.offsetX", offsetX);
            OFFSET.require("hud.offsetY", offsetY);
            SCALE_PERCENT.require("hud.scalePercent", scalePercent);
            OPACITY_PERCENT.require("hud.opacityPercent", opacityPercent);
        }

        public Hud withEnabled(boolean other) {
            return new Hud(other, this.mode, this.seconds, this.corner, this.offsetX, this.offsetY, this.scalePercent,
                    this.opacityPercent);
        }
    }

    /**
     * The music player in the game while a screen is open. Only has an effect together with {@link Hud#enabled}.
     *
     * @param crafting   only the crafting table; the small grid is part of the inventory
     * @param containers chests and all other windows with items
     * @param place      where it is in a window; the chat always has the usual place
     */
    public record Screens(boolean chat, boolean inventory, boolean crafting, boolean containers, WindowPlace place) {

        public Screens {
            Objects.requireNonNull(place, "screens.place");
        }
    }
}
