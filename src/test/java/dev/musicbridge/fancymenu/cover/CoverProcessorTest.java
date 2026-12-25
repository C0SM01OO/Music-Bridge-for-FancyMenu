package dev.musicbridge.fancymenu.cover;

import dev.musicbridge.fancymenu.config.BridgeConfig;
import dev.musicbridge.fancymenu.smtc.CoverImage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Random;

import static dev.musicbridge.fancymenu.cover.TestImages.decode;
import static dev.musicbridge.fancymenu.cover.TestImages.encode;
import static dev.musicbridge.fancymenu.cover.TestImages.image;
import static dev.musicbridge.fancymenu.cover.TestImages.pngWithSize;
import static dev.musicbridge.fancymenu.cover.TestImages.settings;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CoverProcessorTest {

    private static final BridgeConfig.Covers SETTINGS = settings(256, 2048, 4096);

    private static BufferedImage process(CoverImage image, BridgeConfig.Covers settings) throws UnusableCoverException {
        return decode(CoverProcessor.toPng(image, settings));
    }

    private static void assertColor(Color expected, int actual) {
        Color color = new Color(actual, true);
        String message = "expected " + expected + " but was " + color + " with alpha " + color.getAlpha();
        assertEquals(expected.getAlpha(), color.getAlpha(), message);
        if (expected.getAlpha() > 0) {
            assertTrue(Math.abs(expected.getRed() - color.getRed()) <= 3
                    && Math.abs(expected.getGreen() - color.getGreen()) <= 3
                    && Math.abs(expected.getBlue() - color.getBlue()) <= 3, message);
        }
    }

    private static UnusableCoverException assertUnusable(CoverImage image, BridgeConfig.Covers settings) {
        return assertThrows(UnusableCoverException.class, () -> CoverProcessor.toPng(image, settings));
    }

    // --- formats and size ---

    @ParameterizedTest
    @ValueSource(strings = {"jpeg", "png", "gif", "bmp"})
    void commonFormatsBecomeAPng(String format) throws UnusableCoverException {
        Color color = new Color(200, 60, 30);
        byte[] result = CoverProcessor.toPng(image(format, 600, 600, color), SETTINGS);

        assertArrayEquals(new byte[]{(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10}, Arrays.copyOf(result, 8));
        BufferedImage png = decode(result);
        assertEquals(256, png.getWidth());
        assertEquals(256, png.getHeight());
        assertColor(color, png.getRGB(0, 0));
        assertColor(color, png.getRGB(128, 128));
        assertColor(color, png.getRGB(255, 255));
    }

    @ParameterizedTest
    @CsvSource({"32, 32", "255, 255", "256, 256", "257, 256", "1, 1"})
    void smallImagesAreNotEnlarged(int size, int expected) throws UnusableCoverException {
        assertEquals(expected, process(image("png", size, size, Color.BLUE), SETTINGS).getWidth());
    }

    @ParameterizedTest
    @CsvSource({"640, 360, 0, 56", "360, 640, 56, 0"})
    void imagesThatAreNotSquareGetTransparentBorders(int width, int height, int borderX, int borderY)
            throws UnusableCoverException {
        BufferedImage png = process(image("jpeg", width, height, Color.GREEN), SETTINGS);

        assertEquals(256, png.getWidth());
        assertEquals(256, png.getHeight());
        assertColor(Color.GREEN, png.getRGB(128, 128));
        assertColor(Color.GREEN, png.getRGB(borderX, borderY));
        assertColor(Color.GREEN, png.getRGB(255 - borderX, 255 - borderY));
        assertColor(new Color(0, true), png.getRGB(Math.max(0, borderX - 1), Math.max(0, borderY - 1)));
        assertColor(new Color(0, true), png.getRGB(255, 255));
        assertColor(new Color(0, true), png.getRGB(0, 0));
    }

    @Test
    void extremeProportionsAreNoProblem() throws UnusableCoverException {
        BufferedImage png = process(image("png", 2048, 1, Color.RED), SETTINGS);

        assertEquals(256, png.getWidth());
        assertEquals(256, png.getHeight());
        assertColor(Color.RED, png.getRGB(100, 127));
    }

    @Test
    void transparencyStays() throws UnusableCoverException {
        BufferedImage source = new BufferedImage(512, 512, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = source.createGraphics();
        graphics.setColor(Color.RED);
        graphics.fillRect(0, 0, 256, 512);
        graphics.dispose();
        BufferedImage png = process(image("png", source), SETTINGS);

        assertColor(Color.RED, png.getRGB(20, 20));
        assertColor(new Color(0, true), png.getRGB(200, 20));
    }

    @Test
    void opaqueImagesStayOpaque() throws UnusableCoverException {
        assertFalse(process(image("jpeg", 300, 300, Color.RED), SETTINGS).getColorModel().hasAlpha());
    }

    /** Skipping pixels would turn this pattern into black, white or stripes. */
    @Test
    void largeImagesAreAveraged() throws UnusableCoverException {
        BufferedImage source = new BufferedImage(2048, 2048, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < 2048; y++) {
            for (int x = 0; x < 2048; x++) {
                source.setRGB(x, y, (x + y) % 2 == 0 ? 0xFFFFFF : 0);
            }
        }
        BufferedImage png = process(image("png", source), settings(100, 2048, 4096));

        for (int i = 0; i < 100; i++) {
            assertEquals(127, png.getRGB(i, 99 - i) & 0xFF, 12);
        }
    }

    @Test
    void veryLargeImagesAreReadWithFewerPixels() throws UnusableCoverException {
        BridgeConfig.Covers settings = settings(1024, 8192, 4096);

        assertEquals(1024, process(image("jpeg", 2049, 2049, Color.RED), settings).getWidth());
        assertColor(Color.RED, process(image("jpeg", 5000, 3000, Color.RED), settings).getRGB(512, 512));
    }

    @Test
    void theSameImageAlwaysGivesTheSameFile() throws UnusableCoverException {
        CoverImage image = image("jpeg", 600, 600, Color.ORANGE);

        assertArrayEquals(CoverProcessor.toPng(image, SETTINGS), CoverProcessor.toPng(image, SETTINGS));
    }

    @Test
    void onlyThePixelsAreTakenOver() throws UnusableCoverException {
        byte[] jpeg = image("jpeg", 64, 64, Color.RED).data();
        byte[] secret = "secret comment".getBytes(StandardCharsets.US_ASCII);
        byte[] data = new byte[jpeg.length + secret.length + 4];
        System.arraycopy(jpeg, 0, data, 0, 2);
        data[2] = (byte) 0xFF;
        data[3] = (byte) 0xFE;
        data[5] = (byte) (secret.length + 2);
        System.arraycopy(secret, 0, data, 6, secret.length);
        System.arraycopy(jpeg, 2, data, 6 + secret.length, jpeg.length - 2);

        byte[] png = CoverProcessor.toPng(new CoverImage("k", "image/jpeg", data), SETTINGS);
        assertFalse(new String(png, StandardCharsets.ISO_8859_1).contains("secret"));
    }

    // --- limits ---

    @Test
    void theAmountOfDataIsLimited() throws UnusableCoverException {
        BridgeConfig.Covers settings = settings(32, 2048, 64);
        byte[] png = image("png", 8, 8, Color.RED).data();
        // Whatever follows the end of a PNG is ignored.
        assertEquals(8, process(new CoverImage("k", "image/png", Arrays.copyOf(png, 64 * 1024)), settings).getWidth());

        assertUnusable(new CoverImage("k", "image/png", Arrays.copyOf(png, 64 * 1024 + 1)), settings);
    }

    @ParameterizedTest
    @CsvSource({"300, 300, true", "301, 300, false", "300, 301, false"})
    void theSizeOfTheImageIsLimited(int width, int height, boolean usable) throws UnusableCoverException {
        BridgeConfig.Covers settings = settings(64, 300, 4096);
        CoverImage image = image("png", width, height, Color.RED);
        if (usable) {
            assertEquals(64, process(image, settings).getWidth());
        } else {
            assertUnusable(image, settings);
        }
    }

    /** Such an image would need several gigabytes, so it must be rejected before it is decoded. */
    @ParameterizedTest
    @CsvSource({"50000, 50000", "2147483647, 2147483647", "2147483647, 1", "0, 0", "-1, -1"})
    void hugeImagesInSmallFilesAreRejected(int width, int height) {
        assertUnusable(new CoverImage("k", "image/png", pngWithSize(width, height)), SETTINGS);
    }

    // --- damaged data ---

    @ParameterizedTest
    @ValueSource(strings = {"image/webp", "image/tiff", "image/svg+xml", "application/octet-stream", "", "text/html"})
    void otherFormatsAreRejected(String mime) {
        assertUnusable(new CoverImage("k", mime, image("png", 8, 8, Color.RED).data()), SETTINGS);
    }

    @ParameterizedTest
    @ValueSource(strings = {"jpeg", "png", "gif", "bmp"})
    void anotherFormatThanAnnouncedIsRejected(String format) {
        String other = format.equals("png") ? "jpeg" : "png";

        assertUnusable(new CoverImage("k", "image/" + format, image(other, 8, 8, Color.RED).data()), SETTINGS);
    }

    @ParameterizedTest
    @ValueSource(strings = {"jpeg", "png", "gif", "bmp"})
    void emptyAndShortDataIsRejected(String format) {
        byte[] data = image(format, 64, 64, Color.RED).data();
        for (int length : new int[]{0, 1, 4, 10}) {
            assertUnusable(new CoverImage("k", "image/" + format, Arrays.copyOf(data, length)), SETTINGS);
        }
    }

    /** Whatever the damage is: either there is a picture, or the documented exception. */
    @ParameterizedTest
    @ValueSource(strings = {"jpeg", "png", "gif", "bmp"})
    void damagedImagesNeverCauseAnotherException(String format) {
        Random random = new Random(3);
        BufferedImage source = new BufferedImage(48, 48, BufferedImage.TYPE_INT_RGB);
        for (int i = 0; i < 48 * 48; i++) {
            source.setRGB(i % 48, i / 48, random.nextInt());
        }
        byte[] good = encode(format, source);
        int unusable = 0;
        for (int i = 0; i < 400; i++) {
            byte[] data = random.nextInt(3) == 0 ? Arrays.copyOf(good, random.nextInt(good.length)) : good.clone();
            for (int k = random.nextInt(6); k >= 0 && data.length > 0; k--) {
                data[random.nextInt(random.nextBoolean() ? Math.min(60, data.length) : data.length)] =
                        (byte) random.nextInt();
            }
            try {
                assertTrue(process(new CoverImage("k", "image/" + format, data), SETTINGS).getWidth() <= 256);
            } catch (UnusableCoverException exception) {
                unusable++;
            }
        }
        assertTrue(unusable > 40, "only " + unusable + " of 400 images were rejected");
    }

    @Test
    void theTransparentImageShowsNothing() throws IOException {
        BufferedImage image = decode(CoverProcessor.transparentPng());

        assertEquals(1, image.getWidth());
        assertEquals(0, image.getRGB(0, 0) >>> 24);
    }
}
