package dev.musicbridge.fancymenu.service;

import dev.musicbridge.fancymenu.config.BridgeConfig;
import dev.musicbridge.fancymenu.config.BridgeConfig.Behavior;
import dev.musicbridge.fancymenu.config.BridgeConfig.Covers;
import dev.musicbridge.fancymenu.config.BridgeConfig.Display;
import dev.musicbridge.fancymenu.config.BridgeConfig.Source;
import dev.musicbridge.fancymenu.config.NoSessionBehavior;
import dev.musicbridge.fancymenu.config.SourceMode;
import dev.musicbridge.fancymenu.model.MusicSource;

import java.util.List;
import java.util.Optional;

/** Settings for tests that differ from the defaults in one way. */
final class TestConfigs {

    /** Everything as fast as the settings allow. */
    static final BridgeConfig FAST = behaving(true, true);

    private TestConfigs() {
    }

    static BridgeConfig behaving(boolean enabled, boolean autoRefresh) {
        BridgeConfig config = BridgeConfig.DEFAULTS;
        return config.with(new Display("", "", "", config.display().missingMetadata(), true, true, 50))
                .with(source(true, Optional.empty(), List.of(MusicSource.values()), 0, 0))
                .with(new Behavior(enabled, true, autoRefresh, NoSessionBehavior.SHOW_FALLBACK, 3000));
    }

    static Source source(boolean autoSelect, Optional<MusicSource> preferred, List<MusicSource> order,
                         int switchDelayMs, int stateHoldMs) {
        return new Source(autoSelect, SourceMode.ACTIVE_PLAYER, preferred, order, 250, switchDelayMs, stateHoldMs);
    }

    static BridgeConfig with(Covers covers) {
        return FAST.with(covers);
    }

    static BridgeConfig logging(boolean details) {
        return FAST.with(new Behavior(true, details, true, NoSessionBehavior.SHOW_FALLBACK, 3000));
    }

    /** Without reading the player, because every answer causes an additional update. */
    static BridgeConfig updatingEvery(int ms) {
        BridgeConfig config = behaving(true, false);
        return config.with(BridgeConfig.DEFAULTS.source())
                .with(new Display("", "", "", config.display().missingMetadata(), true, true, ms));
    }

    /** After the end of a player its last track stays visible. */
    static BridgeConfig keepingTheLastTrack() {
        return FAST.with(new Behavior(true, true, true, NoSessionBehavior.KEEP_LAST_TRACK, 3000));
    }

    static BridgeConfig with(Source source) {
        return FAST.with(source);
    }
}
