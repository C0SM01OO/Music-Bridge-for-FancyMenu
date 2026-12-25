package dev.musicbridge.fancymenu.screen;

import dev.musicbridge.fancymenu.config.BridgeConfig;
import dev.musicbridge.fancymenu.config.CoverMode;
import dev.musicbridge.fancymenu.config.MissingMetadataBehavior;
import dev.musicbridge.fancymenu.config.HudCorner;
import dev.musicbridge.fancymenu.config.HudMode;
import dev.musicbridge.fancymenu.config.NoSessionBehavior;
import dev.musicbridge.fancymenu.config.SourceMode;
import dev.musicbridge.fancymenu.config.WindowPlace;
import dev.musicbridge.fancymenu.model.MusicSource;
import dev.musicbridge.fancymenu.player.PlayerStyle;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SettingsDraftTest {

    /** Differs from the defaults in every single setting. */
    private static final BridgeConfig CUSTOM = new BridgeConfig(
            new BridgeConfig.Source(false, SourceMode.ACTIVE_PLAYER, Optional.of(MusicSource.SPOTIFY),
                    List.of(MusicSource.BROWSER, MusicSource.SPOTIFY, MusicSource.APPLE_MUSIC), 2000, 100, 200),
            new BridgeConfig.Covers(false, CoverMode.DYNAMIC_TEXTURE, "my covers/small", 128, 512, 100, 8),
            new BridgeConfig.Behavior(false, true, false, NoSessionBehavior.KEEP_LAST_TRACK, 5000),
            new BridgeConfig.Display("title", "artist", "album", MissingMetadataBehavior.LEAVE_EMPTY, false, false, 500),
            new BridgeConfig.Look(PlayerStyle.NORMAL, false, false),
            new BridgeConfig.Hud(true, HudMode.AFTER_TRACK_CHANGE, 9, HudCorner.TOP_LEFT, 11, 13, 150, 60),
            new BridgeConfig.Screens(false, false, false, false, WindowPlace.LEFT));

    @Test
    void withoutAChangeEverythingStaysTheSame() {
        for (BridgeConfig config : List.of(BridgeConfig.DEFAULTS, CUSTOM)) {
            assertEquals(config, new SettingsDraft(config).applyTo(config));
        }
    }

    /** All of them have the same type, so they are easy to mix up. */
    @Test
    void everySwitchOfTheScreensIsOnItsOwn() {
        for (int on = 0; on < 4; on++) {
            BridgeConfig config = CUSTOM.with(new BridgeConfig.Screens(on == 0, on == 1, on == 2, on == 3, WindowPlace.LEFT));
            SettingsDraft draft = new SettingsDraft(config);
            assertEquals(config, draft.applyTo(BridgeConfig.DEFAULTS.with(config.source()).with(config.covers())
                    .with(config.behavior()).with(config.display())));
            assertEquals(List.of(on == 0, on == 1, on == 2, on == 3),
                    List.of(draft.inChat, draft.inInventory, draft.inCrafting, draft.inContainers));
            assertEquals(on != 0, draft.isInAnyWindow(), "the chat is no window");
        }
    }

    /** Somebody can edit the file while the screen is open. */
    @Test
    void onlyTheSettingsOnTheScreenAreReplaced() {
        BridgeConfig.Source source = CUSTOM.source();
        BridgeConfig.Covers covers = CUSTOM.covers();
        BridgeConfig.Behavior behavior = CUSTOM.behavior();
        BridgeConfig.Display display = CUSTOM.display();
        assertEquals(new BridgeConfig(
                new BridgeConfig.Source(true, SourceMode.MAIN_PLAYER, Optional.empty(), List.of(MusicSource.values()),
                        source.refreshIntervalMs(), source.switchDelayMs(), source.stateHoldMs()),
                new BridgeConfig.Covers(true, covers.mode(), covers.directory(), covers.targetSizePx(),
                        covers.maxSourceSizePx(), covers.maxDataKiB(), covers.cacheSize()),
                new BridgeConfig.Behavior(true, false, behavior.autoRefresh(), NoSessionBehavior.SHOW_FALLBACK,
                        behavior.helperTimeoutMs()),
                new BridgeConfig.Display(display.fallbackTitle(), display.fallbackArtist(), display.fallbackAlbum(),
                        display.missingMetadata(), true, true, display.updateIntervalMs()),
                new BridgeConfig.Look(PlayerStyle.CHRISTMAS, true, true),
                new BridgeConfig.Hud(false, HudMode.ALWAYS, 5, HudCorner.BOTTOM_RIGHT, 4, 4, 100, 100),
                new BridgeConfig.Screens(true, true, true, true, WindowPlace.ABOVE)),
                new SettingsDraft(BridgeConfig.DEFAULTS).applyTo(CUSTOM));
    }

    /** Otherwise there would be no player at all. */
    @Test
    void withoutAPlayerTheChoiceIsAlwaysAutomatic() {
        SettingsDraft draft = new SettingsDraft(CUSTOM);
        draft.player = Optional.empty();
        BridgeConfig.Source source = draft.applyTo(CUSTOM).source();
        assertTrue(source.autoSelect() && source.preferred().isEmpty());
    }
}
