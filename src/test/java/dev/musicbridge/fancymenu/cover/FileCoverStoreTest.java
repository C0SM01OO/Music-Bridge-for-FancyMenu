package dev.musicbridge.fancymenu.cover;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.FileInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FileCoverStoreTest {

    private static final String HASH = "0123456789abcdef0123456789abcdef";
    private static final String OTHER_HASH = "f".repeat(32);
    private static final byte[] PNG = {1, 2, 3};

    @TempDir
    Path game;
    private Path base;
    private Path covers;
    /** What FancyMenu was told to forget, and whether the file existed at that moment. */
    private final List<String> forgotten = new ArrayList<>();

    @BeforeEach
    void findDirectories() {
        this.base = this.game.resolve("config/fancymenu/assets");
        this.covers = this.base.resolve("music/covers");
    }

    private FileCoverStore open() throws IOException {
        return new FileCoverStore(this.game, "music/covers",
                source -> this.forgotten.add(source + " " + Files.exists(this.base.resolve(source))));
    }

    private List<String> files() throws IOException {
        try (Stream<Path> files = Files.list(this.covers)) {
            return files.map(file -> file.getFileName().toString()).sorted().toList();
        }
    }

    private static String fileName(String hash) {
        return "cover-" + hash + ".png";
    }

    // --- adding ---

    /** The editor always puts "config/fancymenu/assets/" in front of what the user enters. */
    @Test
    void theSourceIsAPathInsideTheAssetsOfFancyMenu() throws IOException {
        String source = open().add(HASH, PNG);

        assertEquals("music/covers/" + fileName(HASH), source);
        assertArrayEquals(PNG, Files.readAllBytes(this.game.resolve("config/fancymenu/assets/" + source)));
        assertEquals(List.of(fileName(HASH), "cover-none.png"), files());
    }

    /** FancyMenu remembers sources that did not work, for example because the file was already deleted. */
    @Test
    void fancyMenuLooksAgainAfterAFileHasAppeared() throws IOException {
        FileCoverStore store = open();
        String source = store.add(HASH, PNG);
        assertEquals(List.of(source + " true"), this.forgotten);
    }

    @Test
    void aCoverIsWrittenOnlyOnce() throws IOException {
        FileCoverStore store = open();
        store.add(HASH, PNG);
        FileTime old = FileTime.fromMillis(1_000_000_000_000L);
        Files.setLastModifiedTime(this.covers.resolve(fileName(HASH)), old);
        this.forgotten.clear();

        store.add(HASH, PNG);
        assertEquals(old, Files.getLastModifiedTime(this.covers.resolve(fileName(HASH))));
        assertEquals(List.of(), this.forgotten, "the texture can stay in use");
    }

    @Test
    void aDamagedFileIsReplaced() throws IOException {
        FileCoverStore store = open();
        for (byte[] damaged : List.of(new byte[0], new byte[]{1, 2, 4}, new byte[100])) {
            Files.write(this.covers.resolve(fileName(HASH)), damaged);
            store.add(HASH, PNG);
            assertArrayEquals(PNG, Files.readAllBytes(this.covers.resolve(fileName(HASH))));
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "abc", "../../../../evil0123456789abcdef01", "0123456789ABCDEF0123456789ABCDEF",
            "0123456789abcdef0123456789abcdef0"})
    void onlyHashesCanBecomeFileNames(String hash) throws IOException {
        FileCoverStore store = open();
        assertThrows(IllegalArgumentException.class, () -> store.add(hash, PNG));
        assertEquals(List.of("cover-none.png"), files());
    }

    // --- without a cover ---

    @Test
    void thereIsAnImageForTheTimeWithoutACover() throws IOException {
        String none = open().none();
        assertEquals(0, TestImages.decode(Files.readAllBytes(this.base.resolve(none))).getRGB(0, 0) >>> 24);
    }

    @Test
    void theUserCanReplaceTheImageForTheTimeWithoutACover() throws IOException {
        Files.createDirectories(this.covers);
        Files.write(this.covers.resolve("cover-none.png"), new byte[]{9});
        FileCoverStore store = open();
        store.clear();
        open();
        assertArrayEquals(new byte[]{9}, Files.readAllBytes(this.base.resolve(store.none())));
    }

    // --- removing ---

    @Test
    void fancyMenuLetsGoOfTheFileBeforeItIsDeleted() throws IOException {
        FileCoverStore store = open();
        String source = store.add(HASH, PNG);
        String other = store.add(OTHER_HASH, PNG);
        this.forgotten.clear();

        assertTrue(store.contains(source));
        store.remove(source);
        assertEquals(List.of(source + " true"), this.forgotten);
        assertFalse(store.contains(source));
        assertTrue(store.contains(other));
        assertEquals(List.of(fileName(OTHER_HASH), "cover-none.png"), files().stream().sorted().toList());

        store.remove(source);
        assertEquals(1, this.forgotten.size(), "nothing happens the second time");
    }

    @Test
    void clearRemovesAllCovers() throws IOException {
        FileCoverStore store = open();
        for (int i = 0; i < 20; i++) {
            store.add(String.format("%032x", i), PNG);
        }
        store.clear();
        assertEquals(List.of("cover-none.png"), files());
        assertEquals(40, this.forgotten.size());
    }

    @ParameterizedTest
    @ValueSource(strings = {"cover-none.png", "photo.png", "cover-0123456789abcdef0123456789abcdef.png"})
    void filesThatWereNotAddedAreNeverRemoved(String name) throws IOException {
        FileCoverStore store = open();
        Path file = this.covers.resolve(name);
        Files.write(file, PNG);
        store.remove("music/covers/" + name);
        store.remove("music/covers/../../../../" + name);
        store.clear();
        assertTrue(Files.exists(file));
        assertEquals(List.of(), this.forgotten);
    }

    // --- leftovers ---

    @Test
    void onlyOwnLeftoversAreDeletedAtTheBeginning() throws IOException {
        List<String> leftovers = List.of(fileName(HASH), fileName(OTHER_HASH), "cover-1234567890123.tmp");
        List<String> others = List.of("cover-none.png", "cover-1.png", "cover.png", "photo.png", "cover-abc.tmp",
                fileName(HASH) + ".bak", "my-" + fileName(HASH), "cover-" + "0".repeat(31) + ".png",
                "cover-" + "0".repeat(33) + ".png", "cover-" + "A".repeat(32) + ".png", "cover-" + "0".repeat(32) + ".jpg");
        Files.createDirectories(this.covers.resolve("sub"));
        Files.createDirectories(this.covers.resolve(fileName("b".repeat(32))));
        for (String name : Stream.concat(leftovers.stream(), others.stream()).toList()) {
            Files.write(this.covers.resolve(name), PNG);
        }
        Files.write(this.covers.resolve("sub").resolve(fileName(HASH)), PNG);
        Files.write(this.base.resolve(fileName(HASH)), PNG);

        open();
        List<String> expected = Stream.concat(others.stream(), Stream.of("sub", fileName("b".repeat(32)))).sorted().toList();
        assertEquals(expected, files());
        assertTrue(Files.exists(this.covers.resolve("sub").resolve(fileName(HASH))));
        assertTrue(Files.exists(this.base.resolve(fileName(HASH))));
    }

    // --- problems ---

    @Test
    void aDirectoryThatWasDeletedIsCreatedAgain() throws IOException {
        FileCoverStore store = open();
        String source = store.add(HASH, PNG);
        for (String name : files()) {
            Files.delete(this.covers.resolve(name));
        }
        Files.delete(this.covers);
        assertFalse(store.contains(source));

        assertEquals(source, store.add(HASH, PNG));
        assertTrue(store.contains(source));
    }

    @Test
    void anUnusablePlaceIsReported() throws IOException {
        Files.createDirectories(this.base);
        Files.writeString(this.base.resolve("music"), "a file", StandardCharsets.UTF_8);
        assertThrows(IOException.class, this::open);
        assertThrows(IllegalArgumentException.class, () -> new FileCoverStore(this.game, "../..", source -> { }));
        assertEquals("a file", Files.readString(this.base.resolve("music")));
    }

    /** Windows does not delete a file that another program is reading. */
    @Test
    @EnabledOnOs(OS.WINDOWS)
    void filesThatAreInUseAreDeletedByTheNextGame() throws IOException {
        FileCoverStore store = open();
        String source = store.add(HASH, PNG);
        try (FileInputStream reader = new FileInputStream(this.base.resolve(source).toFile())) {
            assertEquals(1, reader.read());
            store.clear();
            assertTrue(Files.exists(this.base.resolve(source)), "this test is useless if the file can be deleted");
            assertFalse(store.contains(source));

            assertEquals(source, store.add(HASH, PNG), "still complete, so it can be used again");
            store.clear();
        }
        open();
        assertEquals(List.of("cover-none.png"), files());
    }

    /** For example two games with the same profile. */
    @Test
    void severalStoresCanShareADirectory() throws Exception {
        FileCoverStore first = open();
        FileCoverStore second = open();
        ExecutorService threads = Executors.newFixedThreadPool(4);
        try {
            List<Future<String>> results = new ArrayList<>();
            for (int i = 0; i < 200; i++) {
                String hash = String.format("%032x", i / 4);
                byte[] png = ("image " + i / 4).repeat(2_000).getBytes(StandardCharsets.UTF_8);
                FileCoverStore store = i % 2 == 0 ? first : second;
                Callable<String> task = () -> store.add(hash, png);
                results.add(threads.submit(task));
            }
            for (int i = 0; i < 200; i++) {
                Path file = this.base.resolve(results.get(i).get());
                assertEquals(("image " + i / 4).repeat(2_000), Files.readString(file));
            }
        } finally {
            threads.shutdown();
        }
        assertEquals(51, files().size(), "no temporary files are left");
    }
}
