package dev.musicbridge.fancymenu.cover;

import dev.musicbridge.fancymenu.config.BridgeConfig;
import dev.musicbridge.fancymenu.config.CoverMode;
import dev.musicbridge.fancymenu.smtc.CoverImage;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.zip.CRC32;

/** Images like those of the players. */
public final class TestImages {

    static final String KEY = "0123456789abcdef";

    private TestImages() {
    }

    static BridgeConfig.Covers settings(int targetSizePx, int maxSourceSizePx, int maxDataKiB) {
        return new BridgeConfig.Covers(true, CoverMode.PNG_FILE, "covers", targetSizePx, maxSourceSizePx, maxDataKiB, 32);
    }

    /** One color. JPEG and the others only differ slightly from it after decoding. */
    public static CoverImage image(String format, int width, int height, Color color) {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        graphics.setColor(color);
        graphics.fillRect(0, 0, width, height);
        graphics.dispose();
        return image(format, image);
    }

    static CoverImage image(String format, BufferedImage image) {
        return new CoverImage(KEY, "image/" + format, encode(format, image));
    }

    static byte[] encode(String format, BufferedImage image) {
        try {
            ByteArrayOutputStream result = new ByteArrayOutputStream();
            if (!ImageIO.write(image, format, result)) {
                throw new IllegalArgumentException(format);
            }
            return result.toByteArray();
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    static BufferedImage decode(byte[] png) {
        try {
            return ImageIO.read(new ByteArrayInputStream(png));
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    /** The beginning of a PNG that claims to have this size, followed by hardly any data. */
    static byte[] pngWithSize(int width, int height) {
        ByteBuffer header = ByteBuffer.allocate(17);
        header.put("IHDR".getBytes(StandardCharsets.US_ASCII)).putInt(width).putInt(height)
                .put(new byte[]{8, 6, 0, 0, 0});
        CRC32 checksum = new CRC32();
        checksum.update(header.array());
        return ByteBuffer.allocate(8 + 4 + 17 + 4 + 8).put(new byte[]{(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10})
                .putInt(13).put(header.array()).putInt((int) checksum.getValue()).putInt(4)
                .put("IDAT".getBytes(StandardCharsets.US_ASCII)).array();
    }
}
