package dev.musicbridge.fancymenu.integration;

import com.mojang.blaze3d.platform.NativeImage;
import de.keksuccino.fancymenu.util.file.type.types.ImageFileType;
import de.keksuccino.fancymenu.util.resource.ResourceHandler;
import de.keksuccino.fancymenu.util.resource.ResourceHandlers;
import de.keksuccino.fancymenu.util.resource.ResourceSource;
import de.keksuccino.fancymenu.util.resource.ResourceSourceType;
import de.keksuccino.fancymenu.util.resource.resources.texture.ITexture;
import de.keksuccino.fancymenu.util.resource.resources.texture.PngTexture;
import dev.musicbridge.fancymenu.config.BridgeConfig;

import java.io.IOException;

/** The images FancyMenu keeps in memory. The methods can be called from any thread if they do not say otherwise. */
final class FancyMenuImages implements TextureCoverStore.Textures {

    private static final String LOCATION = ResourceSourceType.LOCATION.getSourcePrefix();
    private static final String LOCAL = ResourceSourceType.LOCAL.getSourcePrefix();

    private static ResourceHandler<ITexture, ImageFileType> images() {
        // Not stored, because other mods can replace it.
        return ResourceHandlers.getImageHandler();
    }

    /**
     * Makes FancyMenu close a file and look at it again when it is needed the next time.
     *
     * @param path relative to {@link BridgeConfig.Covers#BASE_DIRECTORY}
     */
    static void forgetFile(String path) {
        String key = ResourceSource.of(local(path)).getSourceWithPrefix();
        // The first call forgets a failure, but does not always find the image. The second one does.
        images().release(key, true);
        images().release(key, false);
    }

    private static String local(String path) {
        return LOCAL + "/" + BridgeConfig.Covers.BASE_DIRECTORY + "/" + path;
    }

    /**
     * The pixels of a cover. Unlike the other methods, this one belongs to the thread that renders the game, and the
     * result is only valid during the current frame.
     *
     * @param cover the image source from the state of the player
     * @return null if there is no such image, or if FancyMenu is still reading it
     */
    static NativeImage pixels(String cover) {
        boolean isFile = !cover.contains(":");
        if (!isFile && !images().hasResource(LOCATION + cover)) {
            // FancyMenu would look for it in the resource packs and remember that it does not exist.
            return null;
        }
        ITexture image = images().get(isFile ? local(cover) : LOCATION + cover);
        // As soon as the image has a location, FancyMenu only removes it on this thread, so never while it is being used.
        return image instanceof PngTexture png && png.isLoadingCompleted() && png.getResourceLocation() != null
                ? png.getNativeImage() : null;
    }

    @Override
    public void register(String location, byte[] png) throws IOException {
        images().registerIfKeyAbsent(LOCATION + location, PngTexture.of(NativeImage.read(png)));
    }

    @Override
    public boolean isRegistered(String location) {
        return images().hasResource(LOCATION + location);
    }

    @Override
    public void release(String location) {
        images().release(LOCATION + location, false);
    }
}
