package dev.musicbridge.fancymenu.cover;

import dev.musicbridge.fancymenu.config.BridgeConfig;
import dev.musicbridge.fancymenu.config.CoverMode;
import dev.musicbridge.fancymenu.smtc.CoverImage;
import dev.musicbridge.fancymenu.smtc.FakePlayers;
import dev.musicbridge.fancymenu.smtc.HelperException.Reason;
import dev.musicbridge.fancymenu.smtc.TestSession;
import dev.musicbridge.fancymenu.smtc.TestThreads;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.awt.Color;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

import static dev.musicbridge.fancymenu.smtc.TestSession.session;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** This test is the owner of the loader: it decides when time passes and when results are taken over. */
class CoverLoaderTest {

    private static final Optional<String> NOTHING = Optional.empty();

    /** What the loader wants to run on the thread of its owner. */
    private final BlockingQueue<Runnable> tasks = new LinkedBlockingQueue<>();
    private final List<MemoryCovers> stores = new CopyOnWriteArrayList<>();
    private volatile boolean brokenStores;
    /** The color of the cover each track has. */
    private final Map<String, Color> colors = new HashMap<>();
    private final FakePlayers players = new FakePlayers().answerCovers(this::answer);
    private int changes;
    private long nowMs = 1_000;
    private final CoverLoader loader = new CoverLoader(this::openStore, this.tasks::add, () -> this.changes++);

    private CoverStore openStore(BridgeConfig.Covers settings) throws IOException {
        if (this.brokenStores) {
            throw new IOException("test");
        }
        MemoryCovers store = new MemoryCovers("store" + (this.stores.size() + 1), settings);
        this.stores.add(store);
        return store;
    }

    private CompletableFuture<CoverImage> answer(String trackKey) {
        Color color = this.colors.get(trackKey);
        return color == null ? FakePlayers.failed(Reason.NO_COVER)
                : CompletableFuture.completedFuture(TestImages.image("png", 8, 8, color));
    }

    private static BridgeConfig.Covers limit(int cacheSize) {
        return new BridgeConfig.Covers(true, CoverMode.PNG_FILE, "covers", 256, 2048, 4096, cacheSize);
    }

    private static BridgeConfig.Covers turnedOff() {
        return new BridgeConfig.Covers(false, CoverMode.PNG_FILE, "covers", 256, 2048, 4096, 10);
    }

    @AfterEach
    void nothingIsLeft() throws Exception {
        this.loader.close();
        this.loader.awaitEnd(Duration.ofSeconds(5));
        TestThreads.assertNoneLeft();
        this.stores.forEach(store -> assertEquals(Map.of(), store.covers));
    }

    // --- helpers ---

    private void await(BooleanSupplier condition) throws InterruptedException {
        long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (!condition.getAsBoolean()) {
            assertTrue(System.nanoTime() < end, "this never happened");
            Runnable task = this.tasks.poll(2, TimeUnit.MILLISECONDS);
            if (task != null) {
                task.run();
            }
        }
    }

    /** For tests that something does not happen. */
    private void waitAMoment() throws InterruptedException {
        long end = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(40);
        await(() -> System.nanoTime() > end);
    }

    private void use(BridgeConfig.Covers settings) throws InterruptedException {
        int before = this.stores.size();
        this.loader.use(settings);
        await(() -> this.stores.size() > before && !this.loader.none().isEmpty());
        waitAMoment();
    }

    /** Tracks of the same artist and album. Each one has a cover of its own unless a test says otherwise. */
    private TestSession track(String title, String album, Color color) {
        TestSession session = session().track(title, "artist", album);
        this.colors.put(key(session), color);
        return session;
    }

    private static String key(TestSession session) {
        return session.build().track().orElseThrow().key();
    }

    private Optional<String> show(TestSession session) {
        return this.loader.cover(session.build(), this.players, this.nowMs);
    }

    /** Shows the track until its own cover is there. */
    private String load(TestSession session) throws InterruptedException {
        Color color = this.colors.get(key(session));
        await(() -> show(session).filter(source -> color.equals(store().colorOf(source))).isPresent());
        return show(session).orElseThrow();
    }

    /** Unlike {@link #load}, this is not content with the cover of another track of the album. */
    private void loadItself(TestSession session) throws InterruptedException {
        int before = this.changes;
        show(session);
        await(() -> this.changes > before);
        load(session);
    }

    private MemoryCovers store() {
        return this.stores.get(this.stores.size() - 1);
    }

    private int requests() {
        return this.players.covers.size();
    }

    // --- loading ---

    @Test
    void aCoverIsReadOnlyOnce() throws Exception {
        use(limit(10));
        TestSession track = track("a", "A", Color.RED);
        assertEquals(NOTHING, show(track), "nobody waits for the player");
        String source = load(track);
        assertEquals(1, this.changes);

        for (int i = 0; i < 20; i++) {
            this.nowMs += 1_000;
            assertEquals(Optional.of(source), show(track));
        }
        waitAMoment();
        assertEquals(List.of(key(track)), this.players.covers);
        assertEquals("", this.loader.problem());
    }

    @Test
    void aTrackThatReturnsIsNotReadAgain() throws Exception {
        use(limit(10));
        TestSession first = track("a", "A", Color.RED);
        TestSession second = track("b", "B", Color.BLUE);
        String source = load(first);
        load(second);
        assertEquals(Optional.of(source), show(first));
        load(second);
        assertEquals(2, requests());

        load(session().of(FakePlayers.APPLE).track("a", "artist", "A"));
        assertEquals(3, requests(), "another player can have another cover for the same track");
    }

    @Test
    void nothingIsReadWithoutATrackOrACover() throws Exception {
        use(limit(10));
        TestSession track = track("a", "A", Color.RED);
        assertEquals(NOTHING, show(session().withoutMetadata()));
        assertEquals(NOTHING, show(track.thumbnail(false)));
        waitAMoment();
        assertEquals(0, requests());

        load(track.thumbnail(true));
        assertEquals(1, requests(), "the player has reported the cover later than the title");
    }

    /** What is shown must never belong to another track, however long the player needs for its answers. */
    @Test
    void aTrackChangeDuringAReadDoesNotMixThingsUp() throws Exception {
        use(limit(10));
        TestSession first = track("a", "A", Color.RED);
        TestSession second = track("b", "B", Color.BLUE);
        Map<String, CompletableFuture<CoverImage>> answers = new HashMap<>();
        this.players.answerCovers(key -> answers.computeIfAbsent(key, any -> new CompletableFuture<>()));

        show(first);
        assertEquals(NOTHING, show(second));
        assertEquals(1, requests(), "one read after the other");
        answers.get(key(first)).complete(TestImages.image("png", 8, 8, Color.RED));
        await(() -> this.changes == 1);
        assertEquals(NOTHING, show(second));
        assertEquals(List.of(key(first), key(second)), this.players.covers);
        answers.get(key(second)).complete(TestImages.image("png", 8, 8, Color.BLUE));
        load(second);

        load(first);
        assertEquals(2, requests(), "the late answer was kept for its own track");
    }

    @Test
    void aFailedRequestDoesNotBlockTheNextOne() throws Exception {
        use(limit(10));
        TestSession track = track("a", "A", Color.RED);
        this.players.answerCovers(key -> {
            throw new IllegalStateException("test");
        });
        assertThrows(IllegalStateException.class, () -> show(track));
        this.players.answerCovers(this::answer);
        this.nowMs += CoverLoader.RETRY_MS;
        load(track);
    }

    // --- tracks of an album ---

    @Test
    void tracksOfAnAlbumKeepTheCoverWhileTheNextOneIsLoading() throws Exception {
        use(limit(10));
        String source = load(track("a", "A", Color.RED));
        this.players.answerCovers(key -> new CompletableFuture<>());
        for (String title : List.of("b", "c", "d")) {
            assertEquals(Optional.of(source), show(track(title, "A", Color.RED)), "also when somebody skips tracks");
        }
        assertEquals(NOTHING, show(track("e", "B", Color.RED)));
        assertEquals(NOTHING, show(session().track("f", "other artist", "A")));
        assertEquals(Optional.of(source), show(track("g", "A", Color.RED)), "back to the album");
    }

    @Test
    void differentCoversOfAnAlbumAreRespected() throws Exception {
        use(limit(10));
        load(track("a", "A", Color.RED));
        load(track("b", "A", Color.BLUE));
        load(track("a", "A", Color.RED));
        assertEquals(2, requests());
    }

    /** An empty album is not an album that tracks have in common. */
    @Test
    void tracksWithoutAnAlbumDoNotShareACover() throws Exception {
        use(limit(10));
        load(track("a", "", Color.RED));
        assertEquals(NOTHING, show(track("b", "", Color.BLUE)));
        load(track("b", "", Color.BLUE));
    }

    // --- players that report the cover later than the title ---

    @Test
    void theCoverOfThePreviousTrackIsNotTakenForTheNewOne() throws Exception {
        use(limit(10));
        load(track("a", "A", Color.RED));
        TestSession next = track("b", "B", Color.RED);
        assertEquals(NOTHING, show(next));
        waitAMoment();
        assertEquals(NOTHING, show(next));
        assertEquals(2, requests());

        this.colors.put(key(next), Color.BLUE);
        this.nowMs += CoverLoader.RETRY_MS;
        load(next);
        waitAMoment();
        this.nowMs += 60_000;
        show(next);
        assertEquals(3, requests(), "the right one was found");
    }

    @Test
    void theOldCoverIsAlsoRecognisedWhenTracksWereSkipped() throws Exception {
        use(limit(10));
        load(track("a", "A", Color.RED));
        this.players.answerCovers(key -> FakePlayers.failed(Reason.TRACK_CHANGED));
        show(track("b", "B", Color.GREEN));
        waitAMoment();
        this.players.answerCovers(this::answer);
        TestSession next = track("c", "C", Color.RED);
        show(next);
        waitAMoment();
        assertEquals(NOTHING, show(next));
    }

    /** For example singles with a common cover. */
    @Test
    void aCoverThatStaysTheSameIsAcceptedALittleLater() throws Exception {
        use(limit(10));
        String source = load(track("a", "A", Color.RED));
        TestSession next = track("b", "B", Color.RED);
        show(next);
        waitAMoment();
        this.nowMs += CoverLoader.RETRY_MS;
        show(next);
        waitAMoment();
        assertEquals(Optional.of(source), show(next));

        for (int i = 0; i < 20; i++) {
            this.nowMs += 60_000;
            show(next);
            waitAMoment();
        }
        assertEquals(1 + CoverLoader.MAX_ATTEMPTS, requests(), "this must come to an end");
        assertEquals(1, store().covers.size());
    }

    // --- failures ---

    @Test
    void aMissingCoverIsAskedForAFewTimesWithGrowingPauses() throws Exception {
        use(limit(10));
        TestSession track = track("a", "A", null);
        for (int attempt = 1; attempt < CoverLoader.MAX_ATTEMPTS; attempt++) {
            show(track);
            waitAMoment();
            assertEquals(attempt, requests());
            this.nowMs += attempt * CoverLoader.RETRY_MS - 1;
            show(track);
            waitAMoment();
            assertEquals(attempt, requests(), "too early");
            this.nowMs++;
        }
        for (int i = 0; i < 5; i++) {
            show(track);
            waitAMoment();
            this.nowMs += 60_000;
        }
        assertEquals(CoverLoader.MAX_ATTEMPTS, requests());
        assertEquals("NO_COVER", this.loader.problem());
        assertEquals(0, this.changes);

        this.colors.put(key(track), Color.RED);
        this.loader.retry();
        load(track);
        assertEquals("", this.loader.problem());
    }

    @Test
    void aNewSessionStartsFromTheBeginning() throws Exception {
        use(limit(10));
        TestSession track = track("a", "A", null);
        for (int i = 0; i < 10; i++) {
            show(track);
            waitAMoment();
            this.nowMs += 60_000;
        }
        assertEquals(CoverLoader.MAX_ATTEMPTS, requests());
        this.colors.put(key(track), Color.RED);
        assertEquals(NOTHING, show(track));
        load(track.ref(2, "s1"));
    }

    @Test
    void imagesThatCannotBeUsedAreNotReadAgain() throws Exception {
        use(limit(10));
        Map<CompletableFuture<CoverImage>, String> answers = Map.of(
                CompletableFuture.completedFuture(new CoverImage("k", "image/png", new byte[]{1, 2, 3})),
                "the image is damaged",
                CompletableFuture.completedFuture(new CoverImage("k", "image/webp", new byte[]{1, 2, 3})),
                "the format of the image is not supported",
                CompletableFuture.completedFuture(new CoverImage("k", "image/png", new byte[4096 * 1024 + 1])),
                "the image has more data than covers.maxDataKiB allows",
                CompletableFuture.completedFuture(new CoverImage("k", "image/png", TestImages.pngWithSize(3_000, 1))),
                "the image is larger than covers.maxSourceSizePx allows",
                FakePlayers.failed(Reason.TOO_LARGE), "TOO_LARGE");
        int expected = 0;
        for (Map.Entry<CompletableFuture<CoverImage>, String> answer : answers.entrySet()) {
            expected++;
            TestSession track = track("track " + expected, "A", Color.RED);
            this.players.answerCovers(key -> answer.getKey());
            show(track);
            await(() -> !this.loader.problem().isEmpty());
            assertEquals(answer.getValue(), this.loader.problem());
            this.nowMs += 60_000;
            show(track);
            waitAMoment();
            assertEquals(expected, requests());
            this.players.answerCovers(this::answer);
            load(track("good", "good " + expected, new Color(0, 255, 10 * expected)));
            assertEquals("", this.loader.problem(), "only the current track matters");
            expected++;
        }
    }

    @ParameterizedTest
    @EnumSource(value = Reason.class, names = {"CLOSED", "NOT_RUNNING", "OVERLOADED", "CONNECTION_LOST", "NO_ANSWER",
            "INVALID_ANSWER", "TRACK_CHANGED"})
    void passingProblemsAreFollowedByAnotherAttempt(Reason reason) throws Exception {
        use(limit(10));
        TestSession track = track("a", "A", Color.RED);
        this.players.answerCovers(key -> FakePlayers.failed(reason));
        show(track);
        await(() -> this.loader.problem().equals(reason.toString()));
        this.players.answerCovers(this::answer);
        this.nowMs += CoverLoader.RETRY_MS;
        load(track);
    }

    // --- a request of the user ---

    @Test
    void theUserCanHaveTheCoverReadAgain() throws Exception {
        use(limit(10));
        TestSession track = track("a", "A", Color.RED);
        String old = load(track);
        this.colors.put(key(track), Color.BLUE);
        this.loader.retry();
        assertEquals(Optional.of(old), show(track), "stays until the new one is there");
        load(track);
        assertEquals(2, requests());
        waitAMoment();
        assertEquals(List.of(old), store().removed, "nobody needs the old one any more");
    }

    // --- limit ---

    @Test
    void onlyTheLatestCoversAreKept() throws Exception {
        use(limit(3));
        List<Color> all = List.of(Color.RED, Color.GREEN, Color.BLUE, Color.YELLOW, Color.CYAN);
        List<String> sources = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            sources.add(load(track("track " + i, "album " + i, all.get(i))));
            if (i == 2) {
                load(track("track 0", "album 0", Color.RED));
            }
        }
        waitAMoment();
        assertEquals(List.of(sources.get(1), sources.get(2)), store().removed, "sorted by the last use");
        assertEquals(3, store().covers.size());
        assertEquals(5, requests());

        load(track("track 1", "album 1", Color.GREEN));
        assertEquals(6, requests());
        waitAMoment();
        assertEquals(3, store().covers.size());
        assertEquals(sources.get(0), store().removed.get(2));
    }

    @Test
    void anAlbumCountsAsOneCover() throws Exception {
        use(limit(2));
        load(track("single", "S", Color.BLUE));
        for (int i = 0; i < 10; i++) {
            loadItself(track("track " + i, "A", Color.RED));
        }
        waitAMoment();
        assertEquals(2, store().covers.size());
        load(track("single", "S", Color.BLUE));
        assertEquals(11, requests());
    }

    @Test
    void theNumberOfTracksIsLimitedToo() throws Exception {
        use(limit(500));
        TestSession single = track("single", "S", Color.BLUE);
        load(single);
        for (int i = 1; i < CoverLoader.MAX_TRACKS; i++) {
            loadItself(track("track " + i, "A", Color.RED));
        }
        waitAMoment();
        assertEquals(List.of(), store().removed);
        loadItself(track("one more", "A", Color.RED));
        waitAMoment();
        assertEquals(1, store().removed.size(), "the cover of the oldest track goes with it");
        assertEquals(1, store().covers.size());
    }

    // --- settings ---

    @Test
    void nothingHappensWhileCoversAreTurnedOff() throws Exception {
        TestSession track = track("a", "A", Color.RED);
        this.loader.use(turnedOff());
        assertEquals(NOTHING, show(track));
        waitAMoment();
        assertEquals(List.of(), this.stores);
        assertEquals("", this.loader.none());
        assertEquals(0, requests());

        use(limit(10));
        assertEquals("store1/none", this.loader.none());
        load(track);
        this.loader.use(turnedOff());
        assertEquals(NOTHING, show(track));
        assertEquals(NOTHING, this.loader.last());
        await(() -> store().covers.isEmpty());
        assertEquals("store1/none", this.loader.none(), "layouts can still ask for this one");
    }

    @Test
    void newSettingsReplaceAllCovers() throws Exception {
        use(limit(10));
        TestSession track = track("a", "A", Color.RED);
        load(track);
        this.loader.use(limit(10));
        assertEquals(1, this.stores.size(), "nothing has changed");

        use(limit(11));
        assertEquals(2, this.stores.size());
        assertEquals(11, store().settings.cacheSize());
        assertEquals("store2/none", this.loader.none());
        assertTrue(load(track).startsWith("store2/"));
        assertEquals(Map.of(), this.stores.get(0).covers);
    }

    @Test
    void anAnswerForTheOldSettingsIsDropped() throws Exception {
        use(limit(10));
        TestSession track = track("a", "A", Color.RED);
        CompletableFuture<CoverImage> late = new CompletableFuture<>();
        this.players.answerCovers(key -> late);
        show(track);
        use(limit(11));
        this.players.answerCovers(this::answer);
        assertEquals(NOTHING, show(track));
        assertEquals(1, requests());

        late.complete(TestImages.image("png", 8, 8, Color.BLUE));
        assertTrue(load(track).startsWith("store2/"));
        await(() -> this.stores.get(0).removed.size() == 1);
        assertEquals(Map.of(), this.stores.get(0).covers);
    }

    @Test
    void anUnusablePlaceIsNotTriedAgainAndAgain() throws Exception {
        this.brokenStores = true;
        TestSession track = track("a", "A", Color.RED);
        for (int i = 0; i < 5; i++) {
            this.loader.use(limit(10));
            assertEquals(NOTHING, show(track));
            assertEquals(NOTHING, this.loader.last());
            waitAMoment();
        }
        assertEquals(0, requests());

        this.brokenStores = false;
        this.loader.use(limit(10));
        waitAMoment();
        assertEquals(List.of(), this.stores);
        this.loader.retry();
        use(limit(10));
        load(track);
    }

    // --- covers that disappear ---

    /** FancyMenu removes all textures when the resources of the game are loaded again. */
    @Test
    void aLostCoverIsReadAgain() throws Exception {
        use(limit(10));
        TestSession first = track("a", "A", Color.RED);
        TestSession second = track("b", "A", Color.RED);
        load(first);
        load(second);
        store().covers.clear();
        assertEquals(NOTHING, this.loader.last());
        assertEquals(NOTHING, show(second));
        load(second);
        assertEquals(3, requests());
        load(first);
        assertEquals(4, requests());
    }

    @Test
    void theLastCoverStaysAvailable() throws Exception {
        use(limit(10));
        assertEquals(NOTHING, this.loader.last());
        String source = load(track("a", "A", Color.RED));
        assertEquals(Optional.of(source), this.loader.last());
        this.players.answerCovers(key -> new CompletableFuture<>());
        show(track("b", "A", Color.RED));
        assertEquals(Optional.of(source), this.loader.last(), "this is what was visible");
        show(track("c", "C", Color.RED));
        assertEquals(NOTHING, this.loader.last());
    }

    // --- closing ---

    @Test
    void closingRemovesEverything() throws Exception {
        use(limit(10));
        load(track("a", "A", Color.RED));
        CompletableFuture<CoverImage> late = new CompletableFuture<>();
        this.players.answerCovers(key -> late);
        TestSession next = track("b", "B", Color.BLUE);
        show(next);
        this.loader.close();
        this.loader.awaitEnd(Duration.ofSeconds(5));
        assertEquals(Map.of(), store().covers);

        late.complete(TestImages.image("png", 8, 8, Color.BLUE));
        waitAMoment();
        this.loader.use(limit(11));
        assertEquals(NOTHING, show(next));
        this.loader.retry();
        this.loader.clear();
        this.loader.close();
        assertEquals(1, this.stores.size());
        assertEquals(Map.of(), store().covers);
        TestThreads.assertNoneLeft();
    }

    @Test
    void closingALoaderThatWasNeverUsedIsFine() throws Exception {
        this.loader.close();
        this.loader.awaitEnd(Duration.ofSeconds(5));
        TestThreads.assertNoneLeft();
    }

    // --- everything together ---

    @Test
    void realFilesAreWrittenAndRemoved(@TempDir Path game) throws Exception {
        List<String> forgotten = new CopyOnWriteArrayList<>();
        CoverLoader real = new CoverLoader(
                settings -> new FileCoverStore(game, settings.directory(), forgotten::add), this.tasks::add, () -> { });
        Path assets = game.resolve(BridgeConfig.Covers.BASE_DIRECTORY);
        FakePlayers player = new FakePlayers().answerCovers(
                key -> CompletableFuture.completedFuture(TestImages.image("jpeg", 640, 360, Color.ORANGE)));
        try {
            real.use(BridgeConfig.DEFAULTS.covers());
            await(() -> real.cover(session().build(), player, 0).isPresent());
            String source = real.cover(session().build(), player, 0).orElseThrow();
            assertTrue(source.matches("fmmusicbridge/covers/cover-[0-9a-f]{32}\\.png"), source);
            assertEquals(256, TestImages.decode(Files.readAllBytes(assets.resolve(source))).getWidth());
            assertTrue(Files.exists(assets.resolve(real.none())));
        } finally {
            real.close();
            real.awaitEnd(Duration.ofSeconds(5));
        }
        try (var files = Files.list(assets.resolve("fmmusicbridge/covers"))) {
            assertEquals(List.of("cover-none.png"), files.map(file -> file.getFileName().toString()).toList());
        }
    }

    /** Whatever happens: the right cover or none, never more than allowed, and nothing is left behind. */
    @Test
    void randomTrackChangesNeverShowAWrongCover() throws Exception {
        Random random = new Random(5);
        List<TestSession> tracks = new ArrayList<>();
        Map<String, Color> albumColors = new HashMap<>();
        for (int i = 0; i < 30; i++) {
            String album = "album " + i / 3;
            albumColors.computeIfAbsent(album, any -> new Color(random.nextInt(0xFFFFFF)));
            tracks.add(track("track " + i, album, albumColors.get(album)));
        }
        Map<CompletableFuture<CoverImage>, CompletableFuture<CoverImage>> waiting = new HashMap<>();
        this.players.answerCovers(key -> {
            CompletableFuture<CoverImage> result = new CompletableFuture<>();
            waiting.put(result, switch (random.nextInt(8)) {
                case 0 -> FakePlayers.failed(Reason.NO_COVER);
                case 1 -> FakePlayers.failed(Reason.TRACK_CHANGED);
                default -> answer(key);
            });
            return result;
        });
        int cacheSize = 4;
        use(limit(cacheSize));
        TestSession current = tracks.get(0);
        int visible = 0;
        for (int step = 0; step < 4_000; step++) {
            this.nowMs += random.nextInt(400);
            if (random.nextInt(12) == 0) {
                current = tracks.get(random.nextInt(tracks.size()));
            }
            if (random.nextInt(1_000) == 0) {
                cacheSize = 7 - cacheSize;
                use(limit(cacheSize));
            }
            if (random.nextInt(3) == 0) {
                waiting.forEach((result, answer) -> answer.whenComplete((image, failure) -> {
                    if (failure == null) {
                        result.complete(image);
                    } else {
                        result.completeExceptionally(failure);
                    }
                }));
                waiting.clear();
            }
            // Mostly without waiting, because a wait takes much longer than a step.
            Runnable task = random.nextInt(20) == 0 ? this.tasks.poll(5, TimeUnit.MILLISECONDS) : this.tasks.poll();
            if (task != null) {
                task.run();
            }
            Optional<String> source = show(current);
            if (source.isPresent()) {
                visible++;
                assertEquals(this.colors.get(key(current)), store().colorOf(source.get()));
            }
            assertTrue(store().covers.size() <= cacheSize + 2, "at most one more is being added and one being removed");
        }
        assertTrue(visible > 1_000, "only visible in " + visible + " of 4000 steps");
        assertFalse(store().removed.isEmpty());
        waiting.forEach((result, answer) -> result.cancel(true));
    }
}
