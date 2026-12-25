package dev.musicbridge.fancymenu.integration;

import de.keksuccino.fancymenu.customization.action.ActionRegistry;
import de.keksuccino.fancymenu.customization.element.ElementRegistry;
import de.keksuccino.fancymenu.customization.placeholder.PlaceholderRegistry;
import dev.musicbridge.fancymenu.FancyMenuMusicBridge;
import dev.musicbridge.fancymenu.config.BridgeConfig;
import dev.musicbridge.fancymenu.cover.CoverStore;
import dev.musicbridge.fancymenu.cover.FileCoverStore;
import dev.musicbridge.fancymenu.service.MusicService;

import java.io.IOException;
import java.nio.file.Path;
import java.util.function.Supplier;

/** Makes the music available to the layouts of FancyMenu. */
public final class FancyMenuIntegration {

    private FancyMenuIntegration() {
    }

    /**
     * Adds the placeholders, the actions and the music player. FancyMenu offers no way to remove them again.
     *
     * <p>This must happen before FancyMenu reads its layouts, because it drops actions and elements it does not know. Its
     * lists of them are not made for several threads.
     */
    public static void register(MusicService music, Supplier<BridgeConfig> config) {
        new MusicPlaceholders(music::state, music::noCover, config).all().forEach(PlaceholderRegistry::register);
        new MusicActions(music).all().forEach(ActionRegistry::register);
        ElementRegistry.register(new MusicPlayerElementBuilder(music, config, new CoverTextures()));
    }

    /** Opens the place from which layouts can show covers. */
    public static CoverStore openCovers(Path gameDirectory, BridgeConfig.Covers settings) throws IOException {
        return switch (settings.mode()) {
            case PNG_FILE -> new FileCoverStore(gameDirectory, settings.directory(), FancyMenuImages::forgetFile);
            case DYNAMIC_TEXTURE -> new TextureCoverStore(FancyMenuMusicBridge.MOD_ID, new FancyMenuImages());
        };
    }
}
