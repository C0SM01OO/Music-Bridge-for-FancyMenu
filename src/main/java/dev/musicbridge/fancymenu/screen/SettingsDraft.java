package dev.musicbridge.fancymenu.screen;

import dev.musicbridge.fancymenu.config.BridgeConfig;
import dev.musicbridge.fancymenu.config.HudCorner;
import dev.musicbridge.fancymenu.config.HudMode;
import dev.musicbridge.fancymenu.config.NoSessionBehavior;
import dev.musicbridge.fancymenu.config.SourceMode;
import dev.musicbridge.fancymenu.config.WindowPlace;
import dev.musicbridge.fancymenu.model.MusicSource;
import dev.musicbridge.fancymenu.player.PlayerStyle;

import java.util.List;
import java.util.Optional;

/** The settings on the screen while somebody changes them. */
final class SettingsDraft {

    boolean enabled;
    boolean covers;
    SourceMode sourceMode;
    List<MusicSource> order;
    /** Empty if the mod decides by itself. */
    Optional<MusicSource> player;
    /** Only has an effect together with {@link #player}. */
    boolean onlyThisPlayer;
    boolean keepLastTrack;
    boolean splitArtistAlbum;
    boolean smoothPosition;
    boolean detailedLog;
    PlayerStyle style;
    boolean animations;
    boolean twinkle;
    boolean hudEnabled;
    HudMode hudMode;
    int hudSeconds;
    HudCorner hudCorner;
    int hudOffsetX;
    int hudOffsetY;
    int hudScalePercent;
    int hudOpacityPercent;
    boolean inChat;
    boolean inInventory;
    boolean inCrafting;
    boolean inContainers;
    WindowPlace windowPlace;

    SettingsDraft(BridgeConfig config) {
        this.enabled = config.behavior().enabled();
        this.covers = config.covers().enabled();
        this.sourceMode = config.source().mode();
        this.order = config.source().tieBreakOrder();
        this.player = config.source().preferred();
        this.onlyThisPlayer = !config.source().autoSelect();
        this.keepLastTrack = config.behavior().noSession() == NoSessionBehavior.KEEP_LAST_TRACK;
        this.splitArtistAlbum = config.display().splitArtistAlbum();
        this.smoothPosition = config.display().interpolatePosition();
        this.detailedLog = config.behavior().diagnosticLogging();
        this.style = config.look().style();
        this.animations = config.look().animations();
        this.twinkle = config.look().twinkle();
        this.hudEnabled = config.hud().enabled();
        this.hudMode = config.hud().mode();
        this.hudSeconds = config.hud().seconds();
        this.hudCorner = config.hud().corner();
        this.hudOffsetX = config.hud().offsetX();
        this.hudOffsetY = config.hud().offsetY();
        this.hudScalePercent = config.hud().scalePercent();
        this.hudOpacityPercent = config.hud().opacityPercent();
        this.inChat = config.screens().chat();
        this.inInventory = config.screens().inventory();
        this.inCrafting = config.screens().crafting();
        this.inContainers = config.screens().containers();
        this.windowPlace = config.screens().place();
    }

    /** Whether there is anything to place at a window. */
    boolean isInAnyWindow() {
        return this.inInventory || this.inCrafting || this.inContainers;
    }

    /** Leaves all settings alone that are not on the screen. */
    BridgeConfig applyTo(BridgeConfig config) {
        BridgeConfig.Source source = config.source();
        BridgeConfig.Covers images = config.covers();
        BridgeConfig.Behavior behavior = config.behavior();
        BridgeConfig.Display display = config.display();
        return new BridgeConfig(
                new BridgeConfig.Source(this.player.isEmpty() || !this.onlyThisPlayer, this.sourceMode, this.player,
                        this.order, source.refreshIntervalMs(), source.switchDelayMs(), source.stateHoldMs()),
                new BridgeConfig.Covers(this.covers, images.mode(), images.directory(), images.targetSizePx(),
                        images.maxSourceSizePx(), images.maxDataKiB(), images.cacheSize()),
                new BridgeConfig.Behavior(this.enabled, this.detailedLog, behavior.autoRefresh(),
                        this.keepLastTrack ? NoSessionBehavior.KEEP_LAST_TRACK : NoSessionBehavior.SHOW_FALLBACK,
                        behavior.helperTimeoutMs()),
                new BridgeConfig.Display(display.fallbackTitle(), display.fallbackArtist(), display.fallbackAlbum(),
                        display.missingMetadata(), this.splitArtistAlbum, this.smoothPosition,
                        display.updateIntervalMs()),
                new BridgeConfig.Look(this.style, this.animations, this.twinkle),
                new BridgeConfig.Hud(this.hudEnabled, this.hudMode, this.hudSeconds, this.hudCorner, this.hudOffsetX,
                        this.hudOffsetY, this.hudScalePercent, this.hudOpacityPercent),
                new BridgeConfig.Screens(this.inChat, this.inInventory, this.inCrafting, this.inContainers,
                        this.windowPlace));
    }
}
