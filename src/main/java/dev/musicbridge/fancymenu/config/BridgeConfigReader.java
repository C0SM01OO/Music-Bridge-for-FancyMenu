package dev.musicbridge.fancymenu.config;

import dev.musicbridge.fancymenu.model.MusicSource;
import dev.musicbridge.fancymenu.validation.IntRange;
import net.minecraftforge.common.ForgeConfigSpec.IntValue;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Turns the values Forge has loaded into a valid {@link BridgeConfig}.
 *
 * <p>Forge already repairs single values of the wrong type or range. This class covers what Forge cannot: numbers it
 * lets through ({@code nan} is read as 0) and settings that contradict each other. Every repair is reported. The file
 * itself is left alone, so the user can still see and fix what they wrote.
 */
final class BridgeConfigReader {

    private final BridgeConfigSpec spec;
    private final Consumer<String> issues;

    private BridgeConfigReader(BridgeConfigSpec spec, Consumer<String> issues) {
        this.spec = spec;
        this.issues = issues;
    }

    static BridgeConfig read(BridgeConfigSpec spec, Consumer<String> issues) {
        BridgeConfigReader reader = new BridgeConfigReader(spec, issues);
        BridgeConfig.Source source = reader.source();
        return new BridgeConfig(source, reader.covers(), reader.behavior(), reader.display(source), reader.look(),
                reader.hud(), reader.screens());
    }

    private BridgeConfig.Source source() {
        Optional<MusicSource> preferred = MusicSource.byName(this.spec.preferredSource.get());
        boolean autoSelect = this.spec.autoSelect.get();
        if (!autoSelect && preferred.isEmpty()) {
            this.issues.accept("source.autoSelect is off but no preferredSource is set; selecting automatically");
            autoSelect = true;
        }
        return new BridgeConfig.Source(autoSelect, this.spec.sourceMode.get(), preferred, tieBreakOrder(),
                number(this.spec.refreshIntervalMs, BridgeConfig.Source.REFRESH_INTERVAL_MS),
                number(this.spec.switchDelayMs, BridgeConfig.Source.SWITCH_DELAY_MS),
                number(this.spec.stateHoldMs, BridgeConfig.Source.STATE_HOLD_MS));
    }

    private List<MusicSource> tieBreakOrder() {
        List<? extends String> configured = this.spec.tieBreakOrder.get();
        Set<MusicSource> order = new LinkedHashSet<>();
        configured.forEach(name -> MusicSource.byName(name).ifPresent(order::add));
        order.addAll(BridgeConfig.DEFAULTS.source().tieBreakOrder());
        if (order.size() != configured.size()) {
            this.issues.accept("source.tieBreakOrder does not list every source exactly once; using " + order);
        }
        return List.copyOf(order);
    }

    private BridgeConfig.Covers covers() {
        int maxSourceSize = number(this.spec.maxSourceSizePx, BridgeConfig.Covers.MAX_SOURCE_SIZE_PX);
        int targetSize = atMost(maxSourceSize, number(this.spec.targetSizePx, BridgeConfig.Covers.TARGET_SIZE_PX),
                "covers.targetSizePx exceeds covers.maxSourceSizePx");
        return new BridgeConfig.Covers(this.spec.coversEnabled.get(), this.spec.coverMode.get(),
                this.spec.coverDirectory.get(), targetSize, maxSourceSize,
                number(this.spec.maxDataKiB, BridgeConfig.Covers.MAX_DATA_KIB),
                number(this.spec.coverCacheSize, BridgeConfig.Covers.CACHE_SIZE));
    }

    private BridgeConfig.Behavior behavior() {
        return new BridgeConfig.Behavior(this.spec.enabled.get(), this.spec.diagnosticLogging.get(),
                this.spec.autoRefresh.get(), this.spec.noSession.get(),
                number(this.spec.helperTimeoutMs, BridgeConfig.Behavior.HELPER_TIMEOUT_MS));
    }

    private BridgeConfig.Display display(BridgeConfig.Source source) {
        int updateInterval = atMost(source.refreshIntervalMs(),
                number(this.spec.updateIntervalMs, BridgeConfig.Display.UPDATE_INTERVAL_MS),
                "display.updateIntervalMs exceeds source.refreshIntervalMs");
        return new BridgeConfig.Display(this.spec.fallbackTitle.get(), this.spec.fallbackArtist.get(),
                this.spec.fallbackAlbum.get(), this.spec.missingMetadata.get(), this.spec.splitArtistAlbum.get(),
                this.spec.interpolatePosition.get(), updateInterval);
    }

    private BridgeConfig.Look look() {
        return new BridgeConfig.Look(this.spec.style.get(), this.spec.animations.get(), this.spec.twinkle.get());
    }

    private BridgeConfig.Hud hud() {
        return new BridgeConfig.Hud(this.spec.hudEnabled.get(), this.spec.hudMode.get(),
                number(this.spec.hudSeconds, BridgeConfig.Hud.SECONDS), this.spec.hudCorner.get(),
                number(this.spec.hudOffsetX, BridgeConfig.Hud.OFFSET),
                number(this.spec.hudOffsetY, BridgeConfig.Hud.OFFSET),
                number(this.spec.hudScalePercent, BridgeConfig.Hud.SCALE_PERCENT),
                number(this.spec.hudOpacityPercent, BridgeConfig.Hud.OPACITY_PERCENT));
    }

    private BridgeConfig.Screens screens() {
        return new BridgeConfig.Screens(this.spec.inChat.get(), this.spec.inInventory.get(), this.spec.inCrafting.get(),
                this.spec.inContainers.get(), this.spec.windowPlace.get());
    }

    private int number(IntValue setting, IntRange range) {
        int value = setting.get();
        if (range.contains(value)) {
            return value;
        }
        this.issues.accept(String.join(".", setting.getPath()) + " is not a usable number; using "
                + setting.getDefault());
        return setting.getDefault();
    }

    private int atMost(int limit, int value, String problem) {
        if (value <= limit) {
            return value;
        }
        this.issues.accept(problem + "; using " + limit);
        return limit;
    }
}
