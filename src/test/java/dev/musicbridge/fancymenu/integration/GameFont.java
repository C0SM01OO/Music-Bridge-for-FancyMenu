package dev.musicbridge.fancymenu.integration;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.font.GlyphInfo;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.font.FontSet;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/** The letters of Minecraft in their real size, read from the files of the game. Nothing here needs a window. */
public final class GameFont extends Font {

    private static final String FILES = "/assets/minecraft/";
    private static final Map<Integer, Glyph> GLYPHS = new HashMap<>();
    /** Only the widths. Drawing would need a window. */
    private static final FontSet WIDTHS = new FontSet(null, null) {
        @Override
        public GlyphInfo getGlyphInfo(int letter, boolean filterFishyGlyphs) {
            return (GlyphInfo.SpaceGlyphInfo) () -> advance(letter);
        }
    };

    static {
        try (InputStream file = open("font/include/default.json")) {
            JsonObject font = JsonParser.parseReader(new InputStreamReader(file, StandardCharsets.UTF_8)).getAsJsonObject();
            for (JsonElement provider : font.getAsJsonArray("providers")) {
                read(provider.getAsJsonObject());
            }
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    /**
     * One letter in the image that contains it.
     *
     * @param ascent how far the base line is below the upper edge
     */
    public record Glyph(BufferedImage image, int x, int y, int width, int height, int ascent) {
    }

    public GameFont() {
        super(location -> WIDTHS, false);
    }

    private static InputStream open(String file) {
        return Objects.requireNonNull(GameFont.class.getResourceAsStream(FILES + file), file);
    }

    private static void read(JsonObject provider) throws IOException {
        BufferedImage image;
        try (InputStream file = open("textures/" + provider.get("file").getAsString().replace("minecraft:", ""))) {
            image = ImageIO.read(file);
        }
        JsonArray rows = provider.getAsJsonArray("chars");
        int height = image.getHeight() / rows.size();
        for (int row = 0; row < rows.size(); row++) {
            int[] letters = rows.get(row).getAsString().codePoints().toArray();
            int width = image.getWidth() / letters.length;
            for (int column = 0; column < letters.length; column++) {
                int x = column * width;
                int y = row * height;
                int used = width;
                while (used > 0 && isEmpty(image, x + used - 1, y, height)) {
                    used--;
                }
                // The first file that contains a letter wins, as in the game.
                GLYPHS.putIfAbsent(letters[column],
                        new Glyph(image, x, y, used, height, provider.get("ascent").getAsInt()));
            }
        }
    }

    private static boolean isEmpty(BufferedImage image, int x, int top, int height) {
        for (int y = top; y < top + height; y++) {
            if (image.getRGB(x, y) >>> 24 != 0) {
                return false;
            }
        }
        return true;
    }

    /** Null for a space and for letters that are only in the font for all languages. */
    public static Glyph glyph(int letter) {
        return letter == ' ' ? null : GLYPHS.get(letter);
    }

    /** With the gap to the next letter. */
    public static int advance(int letter) {
        Glyph glyph = glyph(letter);
        return letter == '\u200c' ? 0 : letter == ' ' ? 4 : glyph == null ? 9 : glyph.width() + 1;
    }
}
