package dev.musicbridge.fancymenu.integration;

import de.keksuccino.fancymenu.util.resource.ResourceHandlers;
import de.keksuccino.fancymenu.util.resource.ResourceSource;
import de.keksuccino.fancymenu.util.resource.ResourceSourceType;
import de.keksuccino.fancymenu.util.resource.ResourceSupplier;
import de.keksuccino.fancymenu.util.resource.resources.texture.ITexture;
import dev.musicbridge.fancymenu.FancyMenuMusicBridge;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** With the real image handling of FancyMenu. Only drawing the images on the screen needs a running game. */
class TextureCoverStoreTest {

    private static final String HASH = "0123456789abcdef0123456789abcdef";
    private static final byte[] PNG = Base64.getDecoder().decode("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk"
            + "+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==");

    private final TextureCoverStore store = new TextureCoverStore(FancyMenuMusicBridge.MOD_ID, new FancyMenuImages());

    @AfterEach
    void removeEverything() {
        this.store.clear();
        ResourceHandlers.getImageHandler().releaseAll();
    }

    /** What an image element does with a source of the type "Minecraft Resource". */
    private static ITexture shown(String source) {
        return ResourceSupplier.image(ResourceSourceType.LOCATION.getSourcePrefix() + source).get();
    }

    @Test
    void layoutsFindTheTextureUnderItsSource() throws IOException {
        String source = this.store.add(HASH, PNG);

        assertNotNull(ResourceLocation.tryParse(source), source);
        ITexture texture = shown(source);
        assertTrue(texture.isReady() && texture.isLoadingCompleted() && !texture.isLoadingFailed());
        assertEquals(1, texture.getWidth());
        assertEquals(1, texture.getHeight());
        assertTrue(this.store.contains(source));
    }

    @Test
    void theSameCoverIsRegisteredOnlyOnce() throws IOException {
        String source = this.store.add(HASH, PNG);
        ITexture texture = shown(source);
        assertEquals(source, this.store.add(HASH, PNG));
        assertSame(texture, shown(source));
        assertNotEquals(source, this.store.add("f".repeat(32), PNG));
    }

    @Test
    void removedTexturesAreClosed() throws IOException {
        String source = this.store.add(HASH, PNG);
        String other = this.store.add("f".repeat(32), PNG);
        ITexture texture = shown(source);

        this.store.remove(source);
        assertTrue(texture.isClosed());
        assertFalse(this.store.contains(source));
        assertTrue(this.store.contains(other));
        this.store.remove(source);

        ITexture otherTexture = shown(other);
        this.store.clear();
        assertTrue(otherTexture.isClosed());
        assertFalse(this.store.contains(other));
    }

    /** FancyMenu does this when the resources of the game are loaded again. */
    @Test
    void afterAReloadTheCoverGetsANewName() throws IOException {
        String source = this.store.add(HASH, PNG);
        ITexture texture = shown(source);
        ResourceHandlers.reloadAll();
        assertTrue(texture.isClosed());
        assertFalse(this.store.contains(source));

        String next = this.store.add(HASH, PNG);
        assertNotEquals(source, next);
        assertTrue(shown(next).isReady());
        this.store.remove(source);
        assertTrue(this.store.contains(next));
    }

    @Test
    void withoutACoverNothingIsShown() {
        assertFalse(ResourceSource.isDispatchable(ResourceSourceType.LOCATION.getSourcePrefix() + this.store.none()));
        assertNull(shown(this.store.none()));
    }

    @Test
    void onlyOwnTexturesAreRemoved() throws IOException {
        FancyMenuImages images = new FancyMenuImages();
        images.register("other:texture", PNG);
        this.store.remove("other:texture");
        this.store.clear();
        assertTrue(images.isRegistered("other:texture"));
        assertFalse(this.store.contains("other:texture"));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 1, 20, 60})
    void damagedImagesAreReported(int length) {
        byte[] damaged = Arrays.copyOf(PNG, length);
        assertThrows(IOException.class, () -> this.store.add(HASH, damaged));
        assertFalse(new FancyMenuImages().isRegistered("fmmusicbridge:cover/" + HASH + "-1"));
        assertEquals("", this.store.none());
    }

    /** Neither a file that does not exist nor strange names may cause an exception on the thread of the covers. */
    @Test
    void forgettingUnknownFilesIsFine() {
        for (String path : List.of("fmmusicbridge/covers/cover-none.png", "", "a b/c.png", "../../x.png")) {
            assertDoesNotThrow(() -> FancyMenuImages.forgetFile(path), path);
        }
    }
}
