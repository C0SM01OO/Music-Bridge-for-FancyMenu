package dev.musicbridge.fancymenu.integration;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.musicbridge.fancymenu.player.Area;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

import java.util.HashMap;
import java.util.Map;

/**
 * Covers in exactly the size in which they are on the screen. Minecraft does not smooth textures. Of a larger one, only
 * every sixth pixel or so would be visible.
 *
 * <p>All players share them. A texture that nobody draws any more disappears by itself, because FancyMenu does not tell
 * every element that it is gone: Undo in the layout editor replaces all elements without a word.
 *
 * <p>Everything here belongs to the thread that renders the game.
 */
public class CoverTextures {

    /** Long enough for a cover that is only missing for a few frames. */
    private static final int UNUSED_MS = 1_000;

    private final Map<Key, Texture> textures = new HashMap<>();

    private record Key(String cover, int size) {
    }

    private static final class Texture {

        private final ResourceLocation location;
        private long lastUseMs;

        Texture(ResourceLocation location) {
            this.location = location;
        }
    }

    /**
     * @param cover an image source
     * @param size  in pixels of the window
     * @return null if there is no such cover, or if FancyMenu is still reading it
     */
    ResourceLocation get(String cover, int size) {
        Key key = new Key(cover, size);
        Texture texture = this.textures.get(key);
        if (texture == null) {
            NativeImage original = FancyMenuImages.pixels(cover);
            if (original == null) {
                return null;
            }
            NativeImage small = new NativeImage(size, size, false);
            original.resizeSubRectTo(0, 0, original.getWidth(), original.getHeight(), small);
            texture = new Texture(Minecraft.getInstance().getTextureManager()
                    .register("fmmb_cover", new DynamicTexture(small)));
            this.textures.put(key, texture);
        }
        texture.lastUseMs = Util.getMillis();
        return texture.location;
    }

    void draw(GuiGraphics graphics, ResourceLocation texture, Area area, float opacity) {
        // Covers that are not square have transparent borders.
        blend(true);
        graphics.setColor(1, 1, 1, opacity);
        graphics.blit(texture, area.left(), area.top(), area.width(), area.height(), 0, 0, area.width(), area.height(),
                area.width(), area.height());
        graphics.setColor(1, 1, 1, 1);
        blend(false);
    }

    /** The only step that is not possible without a window. */
    void blend(boolean enabled) {
        if (enabled) {
            RenderSystem.enableBlend();
        } else {
            RenderSystem.disableBlend();
        }
    }

    /** Must be called with every frame of a player. */
    void removeUnused() {
        long now = Util.getMillis();
        this.textures.values().removeIf(texture -> {
            boolean unused = now - texture.lastUseMs >= UNUSED_MS;
            if (unused) {
                release(texture);
            }
            return unused;
        });
    }

    /** Whoever still needs one of them gets it again with the next frame. */
    void removeAll() {
        this.textures.values().forEach(CoverTextures::release);
        this.textures.clear();
    }

    private static void release(Texture texture) {
        Minecraft.getInstance().getTextureManager().release(texture.location);
    }
}
