package dev.musicbridge.fancymenu.cover;

import dev.musicbridge.fancymenu.config.BridgeConfig;
import dev.musicbridge.fancymenu.smtc.CoverImage;

import javax.imageio.ImageIO;
import javax.imageio.ImageReadParam;
import javax.imageio.ImageReader;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.MemoryCacheImageInputStream;
import javax.imageio.stream.MemoryCacheImageOutputStream;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Iterator;
import java.util.Set;

/**
 * Turns the image of a player into a small square PNG.
 *
 * <p>The data is untrusted. The amount of data and the size of the image are checked before anything is decoded, only
 * a few formats are accepted, and the result is written from scratch, so nothing but the pixels is taken over.
 */
final class CoverProcessor {

    /** The formats Java can read. The helper recognises them by the data and not by what the player claims. */
    private static final Set<String> FORMATS = Set.of("image/jpeg", "image/png", "image/gif", "image/bmp");

    /** Of larger images only every second, third ... pixel is read. This limits the memory to 16 MiB. */
    static final int MAX_DECODED_SIZE_PX = 2048;

    private CoverProcessor() {
    }

    /**
     * Images that are not square get transparent borders, so that a layout never distorts them. Small images are not
     * enlarged.
     */
    static byte[] toPng(CoverImage image, BridgeConfig.Covers settings) throws UnusableCoverException {
        if (image.data().length > settings.maxDataKiB() * 1024) {
            throw new UnusableCoverException("the image has more data than covers.maxDataKiB allows");
        }
        if (!FORMATS.contains(image.mime())) {
            throw new UnusableCoverException("the format of the image is not supported");
        }
        try {
            BufferedImage decoded = decode(image, settings.maxSourceSizePx());
            return write(square(decoded, settings.targetSizePx()));
        } catch (IOException | RuntimeException exception) {
            // The decoders report broken data with several kinds of exceptions.
            throw new UnusableCoverException("the image is damaged");
        }
    }

    /** An image that shows nothing. */
    static byte[] transparentPng() throws IOException {
        return write(new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB));
    }

    private static BufferedImage decode(CoverImage image, int maxSizePx) throws IOException, UnusableCoverException {
        Iterator<ImageReader> readers = ImageIO.getImageReadersByMIMEType(image.mime());
        if (!readers.hasNext()) {
            throw new UnusableCoverException("this version of Java cannot read the format of the image");
        }
        ImageReader reader = readers.next();
        // Never uses temporary files, unlike the methods of ImageIO.
        try (ImageInputStream input = new MemoryCacheImageInputStream(new ByteArrayInputStream(image.data()))) {
            reader.setInput(input, true, true);
            int size = Math.max(reader.getWidth(0), reader.getHeight(0));
            if (size > maxSizePx) {
                throw new UnusableCoverException("the image is larger than covers.maxSourceSizePx allows");
            }
            int step = Math.max(1, (size + MAX_DECODED_SIZE_PX - 1) / MAX_DECODED_SIZE_PX);
            ImageReadParam parameters = reader.getDefaultReadParam();
            parameters.setSourceSubsampling(step, step, 0, 0);
            return reader.read(0, parameters);
        } finally {
            reader.dispose();
        }
    }

    private static BufferedImage square(BufferedImage image, int maxSizePx) {
        int longer = Math.max(image.getWidth(), image.getHeight());
        int size = Math.min(longer, maxSizePx);
        int width = Math.max(1, Math.round((float) image.getWidth() * size / longer));
        int height = Math.max(1, Math.round((float) image.getHeight() * size / longer));

        BufferedImage current = image;
        // A single large step would skip pixels.
        while (current.getWidth() >= 2 * width && current.getHeight() >= 2 * height) {
            int halfWidth = current.getWidth() / 2;
            int halfHeight = current.getHeight() / 2;
            current = draw(current, 0, 0, halfWidth, halfHeight, halfWidth, halfHeight);
        }
        return draw(current, (size - width) / 2, (size - height) / 2, width, height, size, size);
    }

    /** Draws an image into a new one that is transparent wherever nothing is drawn. */
    private static BufferedImage draw(BufferedImage image, int x, int y, int width, int height, int fullWidth,
                                      int fullHeight) {
        boolean opaque = !image.getColorModel().hasAlpha() && width == fullWidth && height == fullHeight;
        BufferedImage result = new BufferedImage(fullWidth, fullHeight,
                opaque ? BufferedImage.TYPE_INT_RGB : BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = result.createGraphics();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            graphics.drawImage(image, x, y, width, height, null);
        } finally {
            graphics.dispose();
        }
        return result;
    }

    private static byte[] write(BufferedImage image) throws IOException {
        Iterator<ImageWriter> writers = ImageIO.getImageWritersByFormatName("png");
        if (!writers.hasNext()) {
            throw new IOException("this version of Java cannot write PNG");
        }
        ImageWriter writer = writers.next();
        ByteArrayOutputStream result = new ByteArrayOutputStream();
        try (MemoryCacheImageOutputStream output = new MemoryCacheImageOutputStream(result)) {
            writer.setOutput(output);
            writer.write(image);
        } finally {
            writer.dispose();
        }
        return result.toByteArray();
    }
}
