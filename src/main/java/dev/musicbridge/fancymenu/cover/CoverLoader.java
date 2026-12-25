package dev.musicbridge.fancymenu.cover;

import com.mojang.logging.LogUtils;
import dev.musicbridge.fancymenu.config.BridgeConfig;
import dev.musicbridge.fancymenu.smtc.CoverImage;
import dev.musicbridge.fancymenu.smtc.HelperException;
import dev.musicbridge.fancymenu.smtc.HelperException.Reason;
import dev.musicbridge.fancymenu.smtc.PlayerConnection;
import dev.musicbridge.fancymenu.smtc.PlayerSession;
import dev.musicbridge.fancymenu.smtc.SessionRef;
import org.slf4j.Logger;

import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * Provides the covers of the tracks that are shown. A cover is read from the player when its track is shown for the
 * first time. After that it is kept until the limit of the settings is reached.
 *
 * <p>All methods belong to one thread, the owner. Only {@link #none()} and {@link #awaitEnd} can be called from
 * anywhere. Decoding and storing take too long for the owner and happen on a thread of this class.
 */
public final class CoverLoader implements AutoCloseable {

    /**
     * How often a cover is asked for. Many players report a new track some time before its cover, so the first answer
     * can be missing or still belong to the previous track.
     */
    static final int MAX_ATTEMPTS = 4;
    /** Pause after the first attempt. It grows with every further one. */
    static final long RETRY_MS = 1_500;
    static final int MAX_TRACKS = 1_000;

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final int IDLE_SECONDS = 30;

    private final Factory stores;
    private final Executor owner;
    private final Runnable changed;
    private final ThreadPoolExecutor worker;

    /** Null while covers are turned off. */
    private Open open;
    private Attempts attempts;
    /** What was shown last. */
    private Shown shown;
    /** The last track before the current one that had a cover. */
    private Shown before;
    private boolean loading;
    /** Whether the current cover is read again although it is known. */
    private boolean checkAgain;

    private volatile String none = "";

    /** Creates the place where covers are kept. This runs on the thread of the loader. */
    public interface Factory {
        CoverStore open(BridgeConfig.Covers settings) throws IOException;
    }

    private record Track(String application, String key) {
    }

    private record Cover(String hash, String source) {
    }

    /** @param cover null if there was none */
    private record Shown(Track track, PlayerSession.Track texts, Cover cover) {

        /** Titles that are not part of an album have an empty text here, which does not mean that they share a cover. */
        boolean hasSameAlbum(PlayerSession.Track other) {
            return !this.texts.album().isBlank() && this.texts.album().equals(other.album())
                    && this.texts.artist().equals(other.artist());
        }
    }

    /**
     * Everything that depends on the settings.
     *
     * @param covers the known covers, sorted by their last use
     * @param stored all covers that are in the store
     */
    private record Open(BridgeConfig.Covers settings, CompletableFuture<CoverStore> store, Map<Track, Cover> covers,
                        Set<Cover> stored) {

        Open(BridgeConfig.Covers settings, CompletableFuture<CoverStore> store) {
            this(settings, store, new LinkedHashMap<>(16, 0.75f, true), new HashSet<>());
        }

        /** The store if it is ready, otherwise null. */
        CoverStore ready() {
            return this.store.isDone() && !this.store.isCompletedExceptionally() ? this.store.join() : null;
        }
    }

    /** The attempts to read one cover. A new session of the same player starts from the beginning. */
    private static final class Attempts {

        private final SessionRef session;
        private final Track track;
        private int count;
        private long nextMs = Long.MIN_VALUE;
        private boolean finished;
        private String problem = "";

        private Attempts(SessionRef session, Track track) {
            this.session = session;
            this.track = track;
        }
    }

    /**
     * @param owner   runs tasks on the thread this object belongs to
     * @param changed called on that thread when a cover has become available
     */
    public CoverLoader(Factory stores, Executor owner, Runnable changed) {
        this.stores = Objects.requireNonNull(stores, "stores");
        this.owner = Objects.requireNonNull(owner, "owner");
        this.changed = Objects.requireNonNull(changed, "changed");
        this.worker = new ThreadPoolExecutor(1, 1, IDLE_SECONDS, TimeUnit.SECONDS, new LinkedBlockingQueue<>(), task -> {
            Thread thread = new Thread(task, "fmmb-covers");
            thread.setDaemon(true);
            return thread;
        });
        // Covers are rare. There is no need for a thread that waits for them all the time.
        this.worker.allowCoreThreadTimeOut(true);
    }

    /** Must be called before a cover is asked for. New settings remove all covers. */
    public void use(BridgeConfig.Covers settings) {
        if (this.open == null ? !settings.enabled() : this.open.settings().equals(settings)) {
            return;
        }
        clear();
        if (settings.enabled() && !this.worker.isShutdown()) {
            this.open = new Open(settings, CompletableFuture.supplyAsync(() -> create(settings), this.worker));
        }
    }

    private CoverStore create(BridgeConfig.Covers settings) {
        try {
            CoverStore store = this.stores.open(settings);
            this.none = store.none();
            return store;
        } catch (IOException | RuntimeException | LinkageError exception) {
            // The message could contain a path.
            LOGGER.error("Covers cannot be shown because their place is not usable ({}).",
                    exception.getClass().getSimpleName());
            throw new CompletionException(exception);
        }
    }

    /** The image source of the cover, or empty as long as there is none. In that case it is loaded in the background. */
    public Optional<String> cover(PlayerSession session, PlayerConnection players, long nowMs) {
        CoverStore store = this.open == null ? null : this.open.ready();
        if (store == null || session.track().isEmpty()) {
            return Optional.empty();
        }
        PlayerSession.Track texts = session.track().get();
        Track track = new Track(session.aumid(), texts.key());
        if (this.shown != null && this.shown.cover() != null && !this.shown.track().equals(track)) {
            this.before = this.shown;
        }

        Cover cover = this.open.covers().get(track);
        boolean lost = cover != null && !store.contains(cover.source());
        if (lost) {
            this.open.covers().values().removeIf(cover::equals);
            cover = null;
        }
        if (lost || this.attempts == null || !this.attempts.track.equals(track)
                || !this.attempts.session.equals(session.ref())) {
            this.attempts = new Attempts(session.ref(), track);
        }
        if (session.hasThumbnail()) {
            load(texts, cover != null, players, nowMs);
        }
        if (cover == null && this.before != null && this.before.hasSameAlbum(texts)
                && store.contains(this.before.cover().source())) {
            // Most likely the right one. Otherwise the cover would disappear for a moment with every track of an album.
            cover = this.before.cover();
        }
        this.shown = new Shown(track, texts, cover);
        return Optional.ofNullable(cover).map(Cover::source);
    }

    /** The cover that was shown last, for the time after the player has ended. */
    public Optional<String> last() {
        CoverStore store = this.open == null ? null : this.open.ready();
        return store == null || this.shown == null || this.shown.cover() == null ? Optional.empty()
                : Optional.of(this.shown.cover().source()).filter(store::contains);
    }

    /** What layouts should use while there is no cover. It stays usable afterwards. Can be called from any thread. */
    public String none() {
        return this.none;
    }

    /** Why the current cover could not be loaded; empty if there was no problem. Never contains anything private. */
    public String problem() {
        return this.attempts == null ? "" : this.attempts.problem;
    }

    /** Reads the current cover again, also if this has failed too often before. Meant for a request of the user. */
    public void retry() {
        this.attempts = null;
        this.checkAgain = true;
        if (this.open != null && this.open.store().isCompletedExceptionally()) {
            this.open = null;
        }
    }

    // --- loading ---

    private void load(PlayerSession.Track texts, boolean known, PlayerConnection players, long nowMs) {
        Attempts current = this.attempts;
        if (known && current.count == 0 && !this.checkAgain) {
            // It was loaded when the track was shown before.
            current.finished = true;
        }
        if (this.loading || current.finished || nowMs < current.nextMs) {
            return;
        }
        current.count++;
        current.nextMs = nowMs + current.count * RETRY_MS;
        this.checkAgain = false;
        Open target = this.open;
        Shown previous = this.before;
        CompletableFuture<CoverImage> answer = players.readCover(current.session, current.track.key());
        // Not earlier. If the request itself fails, nobody would ever reset this.
        this.loading = true;
        answer.thenApplyAsync(image -> store(target, image), this.worker).whenCompleteAsync((cover, failure) -> {
            this.loading = false;
            if (target != this.open) {
                // The settings have changed in the meantime, and nobody else knows this cover.
                if (cover != null) {
                    later(target, store -> store.remove(cover.source()));
                }
            } else if (failure != null) {
                failed(current, failure);
            } else {
                loaded(current, cover, previous, texts);
            }
        }, this.owner);
    }

    /** Runs on the thread of this class. */
    private static Cover store(Open target, CoverImage image) {
        try {
            byte[] png = CoverProcessor.toPng(image, target.settings());
            String hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(png), 0, 16);
            return new Cover(hash, target.store().join().add(hash, png));
        } catch (UnusableCoverException | IOException exception) {
            throw new CompletionException(exception);
        } catch (NoSuchAlgorithmException exception) {
            throw new AssertionError(exception);
        }
    }

    private void loaded(Attempts current, Cover cover, Shown previous, PlayerSession.Track texts) {
        this.open.stored().add(cover);
        boolean probablyOld = previous != null && previous.cover().hash().equals(cover.hash())
                && !previous.hasSameAlbum(texts);
        current.finished = !probablyOld || current.count >= MAX_ATTEMPTS;
        current.problem = "";
        // The cover of the previous track is only accepted if the player still claims this a moment later.
        boolean accepted = !probablyOld || current.count > 1;
        if (accepted) {
            this.open.covers().put(current.track, cover);
        }
        removeSurplus();
        if (accepted) {
            this.changed.run();
        }
    }

    private void failed(Attempts current, Throwable failure) {
        Throwable cause = failure;
        while (cause instanceof CompletionException && cause.getCause() != null) {
            cause = cause.getCause();
        }
        boolean hopeless = cause instanceof UnusableCoverException
                || cause instanceof HelperException exception && exception.reason() == Reason.TOO_LARGE;
        current.finished = hopeless || current.count >= MAX_ATTEMPTS;
        current.problem = cause instanceof UnusableCoverException ? cause.getMessage()
                : cause instanceof HelperException exception ? exception.reason().toString()
                : cause.getClass().getSimpleName();
    }

    /** Forgets what was not used for the longest time. Several tracks can share a cover, like those of an album. */
    private void removeSurplus() {
        Map<Track, Cover> covers = this.open.covers();
        Iterator<Cover> oldest = covers.values().iterator();
        while (covers.size() > MAX_TRACKS || Set.copyOf(covers.values()).size() > this.open.settings().cacheSize()) {
            oldest.next();
            oldest.remove();
        }
        this.open.stored().removeIf(cover -> {
            boolean unused = !covers.containsValue(cover);
            if (unused) {
                later(this.open, store -> store.remove(cover.source()));
            }
            return unused;
        });
    }

    /** Does nothing if this object is closed already. The next game removes what is left. */
    private void later(Open target, Consumer<CoverStore> task) {
        target.store().thenAcceptAsync(task, this.worker);
    }

    // --- end ---

    /** Removes all covers, for example because the mod was turned off. */
    public void clear() {
        if (this.open != null) {
            later(this.open, CoverStore::clear);
            this.open = null;
        }
        this.attempts = null;
        this.checkAgain = false;
        this.shown = null;
        this.before = null;
    }

    /** Removes all covers in the background. */
    @Override
    public void close() {
        clear();
        this.worker.shutdown();
    }

    /** Waits until everything is removed. Never call this on the thread that renders the game. */
    public void awaitEnd(Duration timeout) throws InterruptedException {
        this.worker.awaitTermination(timeout.toNanos(), TimeUnit.NANOSECONDS);
    }
}
