package dev.musicbridge.fancymenu;

import com.mojang.logging.LogUtils;
import dev.musicbridge.fancymenu.config.BridgeConfigManager;
import dev.musicbridge.fancymenu.config.BridgeConfigSpec;
import dev.musicbridge.fancymenu.config.BridgeConfigStore;
import dev.musicbridge.fancymenu.integration.FancyMenuIntegration;
import dev.musicbridge.fancymenu.integration.MusicHud;
import dev.musicbridge.fancymenu.integration.MusicKeys;
import dev.musicbridge.fancymenu.integration.MusicPlayerLayouts;
import dev.musicbridge.fancymenu.screen.SettingsScreen;
import dev.musicbridge.fancymenu.service.MusicService;
import dev.musicbridge.fancymenu.smtc.SmtcBridgeClient;
import dev.musicbridge.fancymenu.smtc.WindowsHelperLauncher;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.GameShuttingDownEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.config.ModConfigEvent;
import net.minecraftforge.fml.event.lifecycle.FMLConstructModEvent;
import net.minecraftforge.fml.event.lifecycle.FMLLoadCompleteEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.fml.loading.FMLPaths;
import org.slf4j.Logger;

import java.time.Duration;

/** Mod entry point. The mod is client-only and stays inactive on a dedicated server. */
@Mod(FancyMenuMusicBridge.MOD_ID)
public final class FancyMenuMusicBridge {

    public static final String MOD_ID = "fmmusicbridge";
    public static final String CONFIG_FILE = MOD_ID + "-client.toml";

    private static final Duration CLOSE_TIMEOUT = Duration.ofSeconds(2);
    private static final Logger LOGGER = LogUtils.getLogger();

    private final BridgeConfigManager config;
    private final MusicService music;

    public FancyMenuMusicBridge(FMLJavaModLoadingContext context) {
        if (FMLEnvironment.dist != Dist.CLIENT) {
            LOGGER.info("FancyMenu Music Bridge is client-only and stays inactive on a dedicated server.");
            this.config = null;
            this.music = null;
            return;
        }
        BridgeConfigSpec spec = new BridgeConfigSpec();
        this.config = new BridgeConfigManager(new BridgeConfigStore(spec));
        this.music = new MusicService(this.config::current, () -> new SmtcBridgeClient(new WindowsHelperLauncher(),
                () -> this.config.current().behavior().helperTimeoutMs()),
                covers -> FancyMenuIntegration.openCovers(FMLPaths.GAMEDIR.get(), covers));
        closeWithTheGame();
        SettingsScreen.register(context, this.music, this.config, MusicPlayerLayouts::new);
        // Otherwise Forge must not open the file. The settings only exist in memory then.
        if (this.config.prepare(FMLPaths.CONFIGDIR.get().resolve(CONFIG_FILE))) {
            registerConfig(context, spec);
        }
        IEventBus modBus = context.getModEventBus();
        MusicHud.register(modBus, MinecraftForge.EVENT_BUS, this.music, this.config::current);
        MusicKeys.register(modBus, MinecraftForge.EVENT_BUS, this.music, this.config);
        // Runs on the main thread, after the constructors of all mods and before FancyMenu reads its layouts.
        modBus.addListener((FMLConstructModEvent event) -> event.enqueueWork(this::extendFancyMenu));
        // Not earlier, because now the settings are loaded and FancyMenu is ready for the covers.
        modBus.addListener((FMLLoadCompleteEvent event) -> this.music.start());
        LOGGER.info("FancyMenu Music Bridge loaded.");
    }

    private void extendFancyMenu() {
        try {
            FancyMenuIntegration.register(this.music, this.config::current);
        } catch (RuntimeException | LinkageError problem) {
            // Probably a version of FancyMenu that works differently. That is no reason to stop the game.
            LOGGER.error("Layouts cannot show the music because FancyMenu does not accept everything this mod adds.",
                    problem);
        }
    }

    private void registerConfig(FMLJavaModLoadingContext context, BridgeConfigSpec spec) {
        // The mod event bus only delivers events for this mod's own config files.
        IEventBus modBus = context.getModEventBus();
        modBus.addListener((ModConfigEvent.Loading event) -> onConfigLoaded(event));
        modBus.addListener((ModConfigEvent.Reloading event) -> onConfigLoaded(event));
        context.registerConfig(ModConfig.Type.CLIENT, spec.registeredSpec(), CONFIG_FILE);
    }

    private void onConfigLoaded(ModConfigEvent event) {
        if (this.config.onLoaded(event.getConfig().getConfigData())) {
            LOGGER.info("Configuration loaded. Enabled: {}", this.config.current().behavior().enabled());
        }
    }

    /**
     * The event comes on the main thread, so closing only begins there. When Java ends, the helper gets a moment to end
     * in an orderly way. If even that does not happen, it notices the end of the game by itself.
     */
    private void closeWithTheGame() {
        MinecraftForge.EVENT_BUS.addListener((GameShuttingDownEvent event) -> this.music.close());
        this.music.closeWithJava(CLOSE_TIMEOUT);
    }
}
