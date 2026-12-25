package dev.musicbridge.fancymenu.smtc;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;

import static dev.musicbridge.fancymenu.smtc.HelperProcess.errorCode;
import static dev.musicbridge.fancymenu.smtc.HelperProcess.requireOk;
import static dev.musicbridge.fancymenu.smtc.HelperProcess.text;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * Tests the helper against real media sessions of Windows. The sessions belong to silent test players, and commands
 * are only ever sent to them, so the music of the user is not affected. Run with {@code gradlew smtcTest}.
 */
@Tag("smtc")
class SmtcSessionTest {

    private static final String ALL_COMMANDS =
            "play,pause,stop,next,previous,seek,fastForward,rewind,setShuffle,setRepeat,setRate";
    private static final String TITLE = "Zażółć „gęślą” \\ jaźń ♪ 🎵";

    private final String aumid = "FMMB.Test." + ProcessHandle.current().pid();
    private final List<LineProcess> players = new ArrayList<>();
    private HelperProcess helper;

    @TempDir
    Path directory;

    @BeforeEach
    void startHelper() throws Exception {
        this.helper = new HelperProcess();
    }

    @AfterEach
    void closeEverything() {
        this.helper.close();
        this.players.forEach(LineProcess::close);
    }

    private LineProcess startPlayer(String aumid, String commands) throws Exception {
        LineProcess player = new LineProcess(LineProcess.program("fmmb.test.fakePlayer"), aumid, commands);
        this.players.add(player);
        return player;
    }

    private static void tell(LineProcess player, Object... input) throws InterruptedException {
        List<String> parts = new ArrayList<>();
        for (Object part : input) {
            parts.add(part.toString());
        }
        player.send(String.join("\t", parts));
        assertEquals("ok", player.read());
    }

    /** Windows passes changes on with a short delay. Other sessions are ignored. */
    private JsonObject awaitSession(String aumid, Predicate<JsonObject> condition) throws InterruptedException {
        long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(LineProcess.TIMEOUT_SECONDS);
        while (System.nanoTime() < end) {
            for (JsonObject session : sessions(aumid)) {
                if (condition.test(session)) {
                    return session;
                }
            }
            Thread.sleep(50);
        }
        return fail("the session did not reach the expected state");
    }

    private List<JsonObject> sessions(String aumid) throws InterruptedException {
        List<JsonObject> sessions = new ArrayList<>();
        for (JsonElement session : requireOk(this.helper.ask("getState", Map.of())).getAsJsonArray("sessions")) {
            if (session.getAsJsonObject().get("aumid").getAsString().equals(aumid)) {
                sessions.add(session.getAsJsonObject());
            }
        }
        return sessions;
    }

    private JsonObject control(JsonObject session, String action, Map<String, Object> arguments)
            throws InterruptedException {
        Map<String, Object> fields = new HashMap<>(arguments);
        fields.put("sessionId", session.get("sessionId").getAsString());
        fields.put("action", action);
        return this.helper.ask("control", fields);
    }

    private JsonObject cover(JsonObject session) throws InterruptedException {
        return this.helper.ask("getCover", Map.of("sessionId", session.get("sessionId").getAsString(),
                "trackKey", session.get("trackKey").getAsString()));
    }

    /** Noise cannot be compressed, so the size of the file is roughly width x height x 3 bytes. */
    private Path image(int size) throws Exception {
        BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_INT_RGB);
        Random random = new Random(size);
        for (int x = 0; x < size; x++) {
            for (int y = 0; y < size; y++) {
                image.setRGB(x, y, random.nextInt());
            }
        }
        Path file = this.directory.resolve(size + ".png");
        ImageIO.write(image, "png", file.toFile());
        return file;
    }

    @Test
    void readsMetadataTimelineAndCapabilities() throws Exception {
        LineProcess player = startPlayer(this.aumid, "play,pause,next,seek");
        tell(player, "track", TITLE, "Wykonawca — Album", "Płyta", 200_000, 10_000, "");
        tell(player, "status", "Playing");

        JsonObject session = awaitSession(this.aumid,
                s -> TITLE.equals(text(s, "title")) && "playing".equals(text(s, "status")));
        assertEquals("Wykonawca — Album", text(session, "artist"));
        assertEquals("Płyta", text(session, "album"));
        assertEquals(200_000, session.get("durationMs").getAsLong());
        assertEquals(10_000, session.get("positionMs").getAsLong());
        assertTrue(Math.abs(System.currentTimeMillis() - session.get("positionUpdatedAtMs").getAsLong()) < 15_000);
        assertFalse(session.get("hasThumbnail").getAsBoolean());
        assertEquals("NO_COVER", errorCode(cover(session)));

        JsonObject caps = session.getAsJsonObject("caps");
        for (String offered : List.of("pause", "playPause", "next", "seek")) {
            assertTrue(caps.get(offered).getAsBoolean(), offered);
        }
        for (String missing : List.of("previous", "stop", "fastForward", "rewind", "setShuffle", "setRepeat",
                "setRate")) {
            assertFalse(caps.get(missing).getAsBoolean(), missing);
        }
    }

    @Test
    void readsTheExactCoverAndNoticesAChangedTrack() throws Exception {
        Path cover = image(300);
        LineProcess player = startPlayer(this.aumid, "play,pause");
        tell(player, "track", "first", "artist", "", 1000, 0, cover);
        tell(player, "status", "Playing");

        JsonObject first = awaitSession(this.aumid, s -> s.get("hasThumbnail").getAsBoolean());
        JsonObject answer = requireOk(cover(first));
        assertEquals("image/png", answer.get("mime").getAsString());
        assertEquals(text(first, "trackKey"), answer.get("trackKey").getAsString());
        assertArrayEquals(Files.readAllBytes(cover), Base64.getDecoder().decode(answer.get("dataBase64").getAsString()));

        tell(player, "track", "second", "artist", "", 1000, 0, "");
        JsonObject second = awaitSession(this.aumid, s -> "second".equals(text(s, "title")));
        assertEquals(text(first, "sessionId"), text(second, "sessionId"));
        assertNotEquals(text(first, "trackKey"), text(second, "trackKey"));
        assertEquals("TRACK_CHANGED", errorCode(cover(first)));
    }

    @Test
    void coverBeyondTheLimitIsRejected() throws Exception {
        Path cover = image(1300);
        assertTrue(Files.size(cover) > 4 * 1024 * 1024);
        LineProcess player = startPlayer(this.aumid, "play,pause");
        tell(player, "track", "large", "", "", 1000, 0, cover);
        tell(player, "status", "Playing");

        assertEquals("TOO_LARGE", errorCode(cover(awaitSession(this.aumid, s -> s.get("hasThumbnail").getAsBoolean()))));
    }

    @Test
    void everyCommandReachesThePlayer() throws Exception {
        LineProcess player = startPlayer(this.aumid, ALL_COMMANDS);
        tell(player, "track", "track", "", "", 200_000, 0, "");
        tell(player, "status", "Playing");
        JsonObject session = awaitSession(this.aumid, s -> "playing".equals(text(s, "status"))
                && s.getAsJsonObject("caps").entrySet().stream()
                .allMatch(cap -> cap.getKey().equals("play") || cap.getValue().getAsBoolean()));

        requireOk(control(session, "next", Map.of()));
        assertEquals("event\tnext", player.read());
        requireOk(control(session, "previous", Map.of()));
        assertEquals("event\tprevious", player.read());
        requireOk(control(session, "fastForward", Map.of()));
        assertEquals("event\tfastForward", player.read());
        requireOk(control(session, "rewind", Map.of()));
        assertEquals("event\trewind", player.read());
        requireOk(control(session, "seek", Map.of("positionMs", 75_250)));
        assertEquals("event\tseek 75250", player.read());
        requireOk(control(session, "setShuffle", Map.of("shuffle", true)));
        assertEquals("event\tsetShuffle True", player.read());
        requireOk(control(session, "setRepeat", Map.of("repeat", "track")));
        assertEquals("event\tsetRepeat Track", player.read());
        requireOk(control(session, "setRate", Map.of("rate", 1.5)));
        assertEquals("event\tsetRate 150", player.read());
        // Compared as texts, because the values are null until Windows has passed them on.
        awaitSession(this.aumid, s -> "1.5".equals(text(s, "playbackRate"))
                && "true".equals(text(s, "shuffle")) && "track".equals(text(s, "repeat")));

        requireOk(control(session, "pause", Map.of()));
        assertEquals("event\tpause", player.read());
        awaitSession(this.aumid, s -> "paused".equals(text(s, "status")));
        requireOk(control(session, "play", Map.of()));
        assertEquals("event\tplay", player.read());
        awaitSession(this.aumid, s -> "playing".equals(text(s, "status")));
        requireOk(control(session, "playPause", Map.of()));
        assertEquals("event\tpause", player.read());
        awaitSession(this.aumid, s -> "paused".equals(text(s, "status")));
        requireOk(control(session, "stop", Map.of()));
        assertEquals("event\tstop", player.read());
    }

    @Test
    void unsupportedAndPointlessCommandsAreNotSent() throws Exception {
        LineProcess player = startPlayer(this.aumid, "play,pause,seek");
        tell(player, "track", "track", "", "", 200_000, 0, "");
        tell(player, "status", "Playing");
        JsonObject session = awaitSession(this.aumid, s -> "playing".equals(text(s, "status"))
                && !s.get("durationMs").isJsonNull() && s.getAsJsonObject("caps").get("seek").getAsBoolean());

        for (String action : List.of("next", "previous", "stop", "fastForward", "rewind")) {
            assertEquals("UNSUPPORTED", errorCode(control(session, action, Map.of())), action);
        }
        assertEquals("UNSUPPORTED", errorCode(control(session, "setShuffle", Map.of("shuffle", true))));
        assertEquals("BAD_REQUEST", errorCode(control(session, "seek", Map.of("positionMs", 200_001))));
        requireOk(control(session, "play", Map.of()));
        assertNull(player.output.poll(500, TimeUnit.MILLISECONDS), "nothing may reach the player");
    }

    @Test
    void severalPlayersAreKeptApartAndDisappearWhenTheyEnd() throws Exception {
        LineProcess one = startPlayer(this.aumid, "play,pause,next");
        tell(one, "track", "one", "", "", 1000, 0, "");
        tell(one, "status", "Playing");
        JsonObject first = awaitSession(this.aumid, s -> "one".equals(text(s, "title")));

        LineProcess two = startPlayer(this.aumid, "play,pause,next");
        tell(two, "track", "two", "", "", 1000, 0, "");
        tell(two, "status", "Paused");
        JsonObject second = awaitSession(this.aumid, s -> "two".equals(text(s, "title")));
        assertNotEquals(text(first, "sessionId"), text(second, "sessionId"));

        requireOk(control(second, "next", Map.of()));
        assertEquals("event\tnext", two.read());
        assertNull(one.output.poll(300, TimeUnit.MILLISECONDS), "the other player must not react");

        one.close();
        long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(LineProcess.TIMEOUT_SECONDS);
        while (sessions(this.aumid).size() != 1 && System.nanoTime() < end) {
            Thread.sleep(50);
        }
        List<JsonObject> remaining = sessions(this.aumid);
        assertEquals(1, remaining.size());
        assertEquals(text(second, "sessionId"), text(remaining.get(0), "sessionId"));
        assertEquals("NO_SESSION", errorCode(control(first, "next", Map.of())));
    }
}
