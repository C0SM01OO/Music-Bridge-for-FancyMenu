package dev.musicbridge.fancymenu.config;

import dev.musicbridge.fancymenu.model.MusicSource;
import dev.musicbridge.fancymenu.player.PlayerStyle;
import dev.musicbridge.fancymenu.validation.Checks;
import dev.musicbridge.fancymenu.validation.IntRange;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.common.ForgeConfigSpec.BooleanValue;
import net.minecraftforge.common.ForgeConfigSpec.ConfigValue;
import net.minecraftforge.common.ForgeConfigSpec.EnumValue;
import net.minecraftforge.common.ForgeConfigSpec.IntValue;
import net.minecraftforge.fml.config.IConfigSpec;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;

/**
 * Describes the config file to Forge: keys, comments, defaults and allowed values.
 *
 * <p>This class only defines the settings. It does not touch files and holds no static state, so every test can
 * create its own instance. All defaults come from {@link BridgeConfig#DEFAULTS}.
 */
public final class BridgeConfigSpec {

    /** File value of {@code preferredSource} that stands for "no preference". */
    static final String NO_SOURCE = "NONE";

    final BooleanValue autoSelect;
    final EnumValue<SourceMode> sourceMode;
    final ConfigValue<String> preferredSource;
    final ConfigValue<List<? extends String>> tieBreakOrder;
    final IntValue refreshIntervalMs;
    final IntValue switchDelayMs;
    final IntValue stateHoldMs;

    final BooleanValue coversEnabled;
    final EnumValue<CoverMode> coverMode;
    final ConfigValue<String> coverDirectory;
    final IntValue targetSizePx;
    final IntValue maxSourceSizePx;
    final IntValue maxDataKiB;
    final IntValue coverCacheSize;

    final BooleanValue enabled;
    final BooleanValue diagnosticLogging;
    final BooleanValue autoRefresh;
    final EnumValue<NoSessionBehavior> noSession;
    final IntValue helperTimeoutMs;

    final ConfigValue<String> fallbackTitle;
    final ConfigValue<String> fallbackArtist;
    final ConfigValue<String> fallbackAlbum;
    final EnumValue<MissingMetadataBehavior> missingMetadata;
    final BooleanValue splitArtistAlbum;
    final BooleanValue interpolatePosition;
    final IntValue updateIntervalMs;

    final EnumValue<PlayerStyle> style;
    final BooleanValue animations;
    final BooleanValue twinkle;

    final BooleanValue hudEnabled;
    final EnumValue<HudMode> hudMode;
    final IntValue hudSeconds;
    final EnumValue<HudCorner> hudCorner;
    final IntValue hudOffsetX;
    final IntValue hudOffsetY;
    final IntValue hudScalePercent;
    final IntValue hudOpacityPercent;

    final BooleanValue inChat;
    final BooleanValue inInventory;
    final BooleanValue inCrafting;
    final BooleanValue inContainers;
    final EnumValue<WindowPlace> windowPlace;

    private final List<Entry> entries = new ArrayList<>();
    private final ForgeConfigSpec forgeSpec;
    private final ReloadSafeSpec registeredSpec;

    /** One key of the file and how to get its file value from a {@link BridgeConfig}. */
    record Entry(List<String> path, Function<BridgeConfig, Object> fileValue) {
    }

    public BridgeConfigSpec() {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();

        builder.comment("Which music player is used and how often it is read.").push("source");
        builder.comment("Choose between all players that are running. If false, only preferredSource is used.");
        this.autoSelect = flag(builder, "autoSelect", config -> config.source().autoSelect());
        builder.comment("MAIN_PLAYER shows the first player in tieBreakOrder that plays, so by default a browser is the last choice.",
                "ACTIVE_PLAYER stays with the player that plays, even if another one starts.");
        this.sourceMode = choice(builder, "mode", config -> config.source().mode());
        builder.comment("The player to favour: NONE, APPLE_MUSIC, SPOTIFY or BROWSER. It comes before tieBreakOrder.");
        this.preferredSource = text(builder, "preferredSource",
                config -> config.source().preferred().map(Enum::name).orElse(NO_SOURCE),
                value -> NO_SOURCE.equalsIgnoreCase(String.valueOf(value)) || MusicSource.byName(value).isPresent());
        builder.comment("The order of the players. The first one is the main player.");
        this.tieBreakOrder = builder.defineList("tieBreakOrder", names(BridgeConfig.DEFAULTS),
                value -> MusicSource.byName(value).isPresent());
        register(this.tieBreakOrder, BridgeConfigSpec::names);
        builder.comment("Milliseconds between two reads of the player.");
        this.refreshIntervalMs = integer(builder, "refreshIntervalMs", BridgeConfig.Source.REFRESH_INTERVAL_MS,
                config -> config.source().refreshIntervalMs());
        builder.comment("Milliseconds another player must be the better choice before the mod switches to it.");
        this.switchDelayMs = integer(builder, "switchDelayMs", BridgeConfig.Source.SWITCH_DELAY_MS,
                config -> config.source().switchDelayMs());
        builder.comment("Milliseconds the last state is kept when a player vanishes, to avoid flicker. 0 turns it off.");
        this.stateHoldMs = integer(builder, "stateHoldMs", BridgeConfig.Source.STATE_HOLD_MS,
                config -> config.source().stateHoldMs());
        builder.pop();

        builder.comment("Cover images.").push("covers");
        builder.comment("Load cover images.");
        this.coversEnabled = flag(builder, "enabled", config -> config.covers().enabled());
        builder.comment("PNG_FILE writes images to the directory below. Layouts use them as a local image source.",
                "DYNAMIC_TEXTURE keeps them in memory. Layouts use them as a Minecraft resource.");
        this.coverMode = choice(builder, "mode", config -> config.covers().mode());
        builder.comment("Image directory inside of config/fancymenu/assets. Use '/' between folders.");
        this.coverDirectory = text(builder, "directory", config -> config.covers().directory(),
                Checks::isRelativeDirectory);
        builder.comment("Largest edge length of the finished cover in pixels. Must not exceed maxSourceSizePx.");
        this.targetSizePx = integer(builder, "targetSizePx", BridgeConfig.Covers.TARGET_SIZE_PX,
                config -> config.covers().targetSizePx());
        builder.comment("Images with a longer edge than this are ignored.");
        this.maxSourceSizePx = integer(builder, "maxSourceSizePx", BridgeConfig.Covers.MAX_SOURCE_SIZE_PX,
                config -> config.covers().maxSourceSizePx());
        builder.comment("Images with more data than this are ignored.");
        this.maxDataKiB = integer(builder, "maxDataKiB", BridgeConfig.Covers.MAX_DATA_KIB,
                config -> config.covers().maxDataKiB());
        builder.comment("How many finished covers are kept. The ones that were not used for the longest time are deleted.");
        this.coverCacheSize = integer(builder, "cacheSize", BridgeConfig.Covers.CACHE_SIZE,
                config -> config.covers().cacheSize());
        builder.pop();

        builder.comment("General behaviour.").push("behavior");
        builder.comment("Turns the whole mod on or off.");
        this.enabled = flag(builder, "enabled", config -> config.behavior().enabled());
        builder.comment("Write additional details to the log.");
        this.diagnosticLogging = flag(builder, "diagnosticLogging", config -> config.behavior().diagnosticLogging());
        builder.comment("Read the player periodically. If false, it is only read on request.");
        this.autoRefresh = flag(builder, "autoRefresh", config -> config.behavior().autoRefresh());
        builder.comment("What to show while no player is available.");
        this.noSession = choice(builder, "noSession", config -> config.behavior().noSession());
        builder.comment("Milliseconds to wait for an answer from the helper process.");
        this.helperTimeoutMs = integer(builder, "helperTimeoutMs", BridgeConfig.Behavior.HELPER_TIMEOUT_MS,
                config -> config.behavior().helperTimeoutMs());
        builder.pop();

        builder.comment("What FancyMenu layouts show.").push("display");
        builder.comment("Shown when there is no title.");
        this.fallbackTitle = fallback(builder, "fallbackTitle", config -> config.display().fallbackTitle());
        builder.comment("Shown when there is no artist.");
        this.fallbackArtist = fallback(builder, "fallbackArtist", config -> config.display().fallbackArtist());
        builder.comment("Shown when there is no album.");
        this.fallbackAlbum = fallback(builder, "fallbackAlbum", config -> config.display().fallbackAlbum());
        builder.comment("What to show for information the player does not report.");
        this.missingMetadata = choice(builder, "missingMetadata", config -> config.display().missingMetadata());
        builder.comment("Apple Music reports artist and album as one text. Separate the two.");
        this.splitArtistAlbum = flag(builder, "splitArtistAlbum", config -> config.display().splitArtistAlbum());
        builder.comment("Advance the position smoothly between two reads.");
        this.interpolatePosition = flag(builder, "interpolatePosition",
                config -> config.display().interpolatePosition());
        builder.comment("Milliseconds between two changes of a shown value. Must not exceed refreshIntervalMs.");
        this.updateIntervalMs = integer(builder, "updateIntervalMs", BridgeConfig.Display.UPDATE_INTERVAL_MS,
                config -> config.display().updateIntervalMs());
        builder.pop();

        builder.comment("How the music player looks.").push("look");
        builder.comment("For all players that have no style of their own in the layout editor.");
        this.style = choice(builder, "style", config -> config.look().style());
        builder.comment("Move long texts, and replace the last track gently.");
        this.animations = flag(builder, "animations", config -> config.look().animations());
        builder.comment("Let the lights of the CHRISTMAS style twinkle. Needs animations.");
        this.twinkle = flag(builder, "twinkle", config -> config.look().twinkle());
        builder.pop();

        builder.comment("The small music player in the game.").push("hud");
        builder.comment("Show it. There is also a key for this in the controls of the game.");
        this.hudEnabled = flag(builder, "enabled", config -> config.hud().enabled());
        builder.comment("ALWAYS shows it as long as there is music, AFTER_TRACK_CHANGE only for a few seconds.");
        this.hudMode = choice(builder, "mode", config -> config.hud().mode());
        builder.comment("How many seconds it stays in the mode AFTER_TRACK_CHANGE.");
        this.hudSeconds = integer(builder, "seconds", BridgeConfig.Hud.SECONDS, config -> config.hud().seconds());
        builder.comment("The corner of the screen.");
        this.hudCorner = choice(builder, "corner", config -> config.hud().corner());
        builder.comment("The distance to the side of the screen, in the units of Minecraft's buttons.");
        this.hudOffsetX = integer(builder, "offsetX", BridgeConfig.Hud.OFFSET, config -> config.hud().offsetX());
        builder.comment("The distance to the upper or lower edge.");
        this.hudOffsetY = integer(builder, "offsetY", BridgeConfig.Hud.OFFSET, config -> config.hud().offsetY());
        builder.comment("The size. It gets smaller by itself if there is not enough space.");
        this.hudScalePercent = integer(builder, "scalePercent", BridgeConfig.Hud.SCALE_PERCENT,
                config -> config.hud().scalePercent());
        builder.comment("100 is not transparent at all.");
        this.hudOpacityPercent = integer(builder, "opacityPercent", BridgeConfig.Hud.OPACITY_PERCENT,
                config -> config.hud().opacityPercent());
        builder.pop();

        builder.comment("The music player in the game while a screen is open. Needs enabled = true in [hud].").push("screens");
        builder.comment("In the chat.");
        this.inChat = flag(builder, "chat", config -> config.screens().chat());
        builder.comment("In the inventory, also in creative mode.");
        this.inInventory = flag(builder, "inventory", config -> config.screens().inventory());
        builder.comment("At the crafting table.");
        this.inCrafting = flag(builder, "crafting", config -> config.screens().crafting());
        builder.comment("In chests and all other windows with items.");
        this.inContainers = flag(builder, "containers", config -> config.screens().containers());
        builder.comment("ABOVE, BELOW, LEFT or RIGHT is a player with buttons at this edge of the window. If there is no space,",
                "it is at another edge. HUD is the usual place in the corner, without buttons.");
        this.windowPlace = choice(builder, "place", config -> config.screens().place());
        builder.pop();

        this.forgeSpec = builder.build();
        this.registeredSpec = new ReloadSafeSpec(this.forgeSpec);
    }

    /** The definition to register with Forge. */
    public IConfigSpec<?> registeredSpec() {
        return this.registeredSpec;
    }

    ForgeConfigSpec forgeSpec() {
        return this.forgeSpec;
    }

    List<Entry> entries() {
        return List.copyOf(this.entries);
    }

    private static List<String> names(BridgeConfig config) {
        return config.source().tieBreakOrder().stream().map(Enum::name).toList();
    }

    private BooleanValue flag(ForgeConfigSpec.Builder builder, String key, Function<BridgeConfig, Boolean> setting) {
        return register(builder.define(key, setting.apply(BridgeConfig.DEFAULTS).booleanValue()), setting);
    }

    private IntValue integer(ForgeConfigSpec.Builder builder, String key, IntRange range,
                             ToIntFunction<BridgeConfig> setting) {
        return register(builder.defineInRange(key, setting.applyAsInt(BridgeConfig.DEFAULTS), range.min(), range.max()),
                setting::applyAsInt);
    }

    private <E extends Enum<E>> EnumValue<E> choice(ForgeConfigSpec.Builder builder, String key,
                                                    Function<BridgeConfig, E> setting) {
        return register(builder.defineEnum(key, setting.apply(BridgeConfig.DEFAULTS)),
                config -> setting.apply(config).name());
    }

    private ConfigValue<String> fallback(ForgeConfigSpec.Builder builder, String key,
                                         Function<BridgeConfig, String> setting) {
        return text(builder, key, setting, value -> Checks.isText(value, BridgeConfig.Display.MAX_FALLBACK_LENGTH));
    }

    private ConfigValue<String> text(ForgeConfigSpec.Builder builder, String key,
                                     Function<BridgeConfig, String> setting, Predicate<Object> valid) {
        return register(builder.define(key, setting.apply(BridgeConfig.DEFAULTS), valid), setting);
    }

    private <V extends ConfigValue<?>> V register(V value, Function<BridgeConfig, ?> fileValue) {
        this.entries.add(new Entry(List.copyOf(value.getPath()), fileValue::apply));
        return value;
    }
}
