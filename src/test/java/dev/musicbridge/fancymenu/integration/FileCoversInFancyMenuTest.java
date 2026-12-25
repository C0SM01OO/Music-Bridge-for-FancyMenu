package dev.musicbridge.fancymenu.integration;

import de.keksuccino.fancymenu.util.file.GameDirectoryUtils;
import de.keksuccino.fancymenu.util.resource.ResourceHandlers;
import de.keksuccino.fancymenu.util.resource.ResourceSourceType;
import de.keksuccino.fancymenu.util.resource.ResourceSupplier;
import de.keksuccino.fancymenu.util.resource.resources.texture.ITexture;
import dev.musicbridge.fancymenu.config.BridgeConfig;
import dev.musicbridge.fancymenu.cover.FileCoverStore;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Cover files with the real image handling of FancyMenu, which reads files on threads of its own. Outside of a running
 * game it uses the working directory, which belongs to the tests.
 */
class FileCoversInFancyMenuTest {

    private static final String HASH = "0123456789abcdef0123456789abcdef";
    private static final byte[] PNG = png(1);

    private final Path game = GameDirectoryUtils.getGameDirectory().toPath();
    private final Path assets = this.game.resolve(BridgeConfig.Covers.BASE_DIRECTORY);

    /** A red square. */
    private static byte[] png(int size) {
        BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_INT_RGB);
        for (int i = 0; i < size * size; i++) {
            image.setRGB(i % size, i / size, 0xFF0000);
        }
        ByteArrayOutputStream result = new ByteArrayOutputStream();
        try {
            ImageIO.write(image, "png", result);
        } catch (IOException exception) {
            throw new IllegalStateException(exception);
        }
        return result.toByteArray();
    }

    @AfterEach
    void removeEverything() throws IOException {
        ResourceHandlers.getImageHandler().releaseAll();
        Path own = this.assets.resolve("fmmb-test");
        try (Stream<Path> files = Files.walk(own)) {
            files.sorted(Comparator.reverseOrder()).map(Path::toFile).forEach(File::delete);
        }
        assertFalse(Files.exists(own), "no file is still in use");
        for (Path parent = this.assets; !parent.equals(this.game); parent = parent.getParent()) {
            // Has no effect if there is anything else in it.
            parent.toFile().delete();
        }
    }

    private FileCoverStore open() throws IOException {
        return new FileCoverStore(this.game, "fmmb-test/covers", FancyMenuImages::forgetFile);
    }

    /** What an image element does with a source of the type "Local". */
    private static ITexture shown(String source) {
        return ResourceSupplier.image(ResourceSourceType.LOCAL.getSourcePrefix() + "/" + BridgeConfig.Covers.BASE_DIRECTORY
                + "/" + source).get();
    }

    private static void await(BooleanSupplier condition) throws InterruptedException {
        long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (!condition.getAsBoolean()) {
            assertTrue(System.nanoTime() < end, "this never happened");
            Thread.sleep(2);
        }
    }

    @Test
    void layoutsFindTheFileUnderItsSource() throws Exception {
        FileCoverStore store = open();
        String source = store.add(HASH, png(7));
        ITexture texture = shown(source);
        await(texture::isLoadingCompleted);
        assertEquals(7, texture.getWidth());

        assertEquals(source, store.add(HASH, png(7)));
        assertSame(texture, shown(source), "a cover that returns is not loaded again");

        ITexture none = shown(store.none());
        await(none::isLoadingCompleted);
        assertEquals(1, none.getWidth());
    }

    @Test
    void theFileCanBeDeletedAlthoughFancyMenuShowsIt() throws Exception {
        FileCoverStore store = open();
        String source = store.add(HASH, PNG);
        ITexture texture = shown(source);
        await(texture::isLoadingCompleted);
        store.remove(source);
        assertTrue(texture.isClosed());
        assertFalse(Files.exists(this.assets.resolve(source)));
    }

    /** FancyMenu keeps the file open while it reads it. Windows would not delete it then. */
    @Test
    void theFileCanBeDeletedWhileFancyMenuIsReadingIt() throws Exception {
        FileCoverStore store = open();
        byte[] large = png(1500);
        for (int i = 0; i < 10; i++) {
            String source = store.add(String.format("%032x", i), large);
            ITexture texture = shown(source);
            Thread.sleep(i);
            store.remove(source);
            assertTrue(texture.isClosed());
            assertFalse(Files.exists(this.assets.resolve(source)));
        }
    }

    /** A layout can ask for a cover a moment after it was removed. That must not have a lasting effect. */
    @Test
    void aFileThatWasMissingIsFoundLater() throws Exception {
        FileCoverStore store = open();
        String source = store.add(HASH, PNG);
        store.remove(source);
        ITexture missing = shown(source);
        assertTrue(missing == null || missing.isLoadingFailed());

        assertEquals(source, store.add(HASH, PNG));
        ITexture found = shown(source);
        assertNotSame(missing, found);
        await(found::isLoadingCompleted);
    }

    @Test
    void theNextGameCanReplaceTheFilesOfThePreviousOne() throws Exception {
        String source = open().add(HASH, PNG);
        await(shown(source)::isLoadingCompleted);
        ResourceHandlers.reloadAll();

        FileCoverStore next = open();
        assertFalse(next.contains(source));
        assertEquals(List.of("cover-none.png"), Stream.of(this.assets.resolve("fmmb-test/covers").toFile().list()).toList());
    }
}
