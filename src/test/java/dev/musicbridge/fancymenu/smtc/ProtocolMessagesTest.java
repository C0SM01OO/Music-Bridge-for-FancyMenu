package dev.musicbridge.fancymenu.smtc;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.musicbridge.fancymenu.model.MusicState;
import dev.musicbridge.fancymenu.model.PlayerControls;
import dev.musicbridge.fancymenu.model.RepeatMode;
import dev.musicbridge.fancymenu.smtc.HelperException.Reason;
import dev.musicbridge.fancymenu.smtc.HelperProtocol.Answer;
import dev.musicbridge.fancymenu.smtc.PlayerSession.Status;
import dev.musicbridge.fancymenu.smtc.PlayerSession.Track;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.OptionalLong;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Writing requests and reading answers, without any process. */
class ProtocolMessagesTest {

    private static final String SESSION = FakeHelper.session("s1", "Spotify.exe", "playing", "title");

    private static JsonObject json(String text) {
        return JsonParser.parseString(text).getAsJsonObject();
    }

    private static Answer answer(String line) throws HelperException {
        return HelperProtocol.answer(line.getBytes(StandardCharsets.UTF_8));
    }

    private static PlayerSession read(JsonObject session) throws HelperException {
        JsonObject answer = json("{\"type\":\"state\",\"sessions\":[]}");
        answer.getAsJsonArray("sessions").add(session);
        return HelperProtocol.sessions(answer, 3).get(0);
    }

    private static PlayerSession readWith(String field, String value) throws HelperException {
        JsonObject session = json(SESSION);
        session.add(field, JsonParser.parseString(value));
        return read(session);
    }

    private static void assertInvalid(org.junit.jupiter.api.function.Executable action) {
        HelperException exception = assertThrows(HelperException.class, action);
        assertEquals(Reason.INVALID_ANSWER, exception.reason());
        assertFalse(exception.getMessage().contains("secret"), "messages may end up in the log");
    }

    @Test
    void requestsHaveTheDocumentedForm() {
        assertEquals("{\"v\":1,\"id\":1,\"cmd\":\"hello\"}\n", text(HelperProtocol.request(1, "hello", Map.of())));
        assertEquals("{\"v\":1,\"id\":2,\"cmd\":\"control\",\"positionMs\":75000}\n",
                text(HelperProtocol.request(2, "control", Map.of("positionMs", 75_000L))));
        assertEquals("{\"v\":1,\"id\":2,\"cmd\":\"control\",\"shuffle\":true}\n",
                text(HelperProtocol.request(2, "control", Map.of("shuffle", true))));
        assertEquals("{\"v\":1,\"id\":3,\"cmd\":\"getCover\",\"trackKey\":\"a\\\"\\nb\"}\n",
                text(HelperProtocol.request(3, "getCover", Map.of("trackKey", "a\"\nb"))),
                "a request must always stay in one line");
    }

    private static String text(byte[] bytes) {
        return new String(bytes, StandardCharsets.UTF_8);
    }

    @Test
    void successAndErrorAreToldApart() throws HelperException {
        Answer success = answer("{\"v\":1,\"id\":5,\"ok\":true,\"type\":\"control\",\"new\":[1]}");
        assertEquals(5, success.id());
        assertEquals("control", success.body().get("type").getAsString());

        Answer error = answer("{\"v\":1,\"id\":6,\"ok\":false,\"error\":{\"code\":\"NO_COVER\",\"message\":\"x\"}}");
        assertEquals(6, error.id());
        assertEquals(Reason.NO_COVER, error.error().reason());
    }

    @ParameterizedTest
    @CsvSource({"NO_SESSION,NO_SESSION", "NO_COVER,NO_COVER", "TRACK_CHANGED,TRACK_CHANGED", "TOO_LARGE,TOO_LARGE",
            "UNSUPPORTED,UNSUPPORTED", "REJECTED,REJECTED", "BAD_REQUEST,REJECTED", "TIMEOUT,PLAYER_TIMEOUT",
            "SMTC_UNAVAILABLE,SMTC_UNAVAILABLE", "INTERNAL,HELPER_ERROR", "FUTURE_CODE,HELPER_ERROR"})
    void everyErrorCodeHasAReason(String code, Reason expected) throws HelperException {
        assertEquals(expected, answer("{\"v\":1,\"id\":1,\"ok\":false,\"error\":{\"code\":\"" + code
                + "\",\"message\":\"\"}}").error().reason());
    }

    @Test
    void errorTextsNeverReachTheLog() throws HelperException {
        String message = answer("{\"v\":1,\"id\":1,\"ok\":false,\"error\":{\"code\":\"a secret title\","
                + "\"message\":\"a secret title\"}}").error().getMessage();

        assertFalse(message.contains("secret"), message);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "secret", "null", "[]", "5", "{", "{}", "{\"v\":1}", "{\"v\":1,\"id\":1}",
            "{\"v\":1,\"id\":1,\"ok\":\"true\"}", "{\"v\":1,\"id\":1,\"ok\":1}", "{\"v\":2,\"id\":1,\"ok\":true}",
            "{\"v\":null,\"id\":1,\"ok\":true}", "{\"v\":\"1\",\"id\":1,\"ok\":true}",
            "{\"v\":1,\"id\":null,\"ok\":true}", "{\"v\":1,\"id\":-1,\"ok\":true}",
            "{\"v\":1,\"id\":1.5,\"ok\":true}", "{\"v\":1,\"id\":99999999999999999999,\"ok\":true}",
            "{\"v\":1,\"id\":[1],\"ok\":true}", "{\"v\":1,\"id\":1,\"ok\":false}",
            "{\"v\":1,\"id\":1,\"ok\":false,\"error\":\"secret\"}", "{\"v\":1,\"id\":1,\"ok\":false,\"error\":{}}",
            "{\"v\":1,\"id\":1,\"ok\":true} secret"})
    void linesThatDoNotMatchTheProtocolAreRejected(String line) {
        assertInvalid(() -> answer(line));
    }

    @Test
    void brokenUtf8IsRejectedInsteadOfReplaced() {
        assertInvalid(() -> HelperProtocol.answer(
                new byte[]{'{', '"', 'v', '"', ':', '1', ',', '"', (byte) 0xC3, 0x28, '"', ':', '1', '}'}));
    }

    /** A recursive parser would end with a stack overflow here. */
    @Test
    void deepNestingIsRejected() {
        assertInvalid(() -> answer("{\"a\":" + "[".repeat(1_000_000)));
        assertInvalid(() -> answer("{\"a\":" + "[".repeat(500_000) + "]".repeat(500_000) + "}"));
    }

    @Test
    void sessionIsReadCompletely() throws HelperException {
        PlayerSession session = read(json(SESSION));

        assertEquals(new SessionRef(3, "s1"), session.ref());
        assertEquals("Spotify.exe", session.aumid());
        assertTrue(session.current());
        assertEquals(Status.PLAYING, session.status());
        assertEquals(Optional.of(new Track("title", "artist", "album", "key-title")), session.track());
        assertTrue(session.hasThumbnail());
        assertEquals(OptionalLong.of(200_000), session.durationMs());
        assertEquals(OptionalLong.of(1_000), session.positionMs());
        assertEquals(OptionalLong.of(1_797_891_597_000L), session.positionUpdatedAtMs());
        assertEquals(OptionalDouble.of(1), session.playbackRate());
        assertEquals(Optional.empty(), session.shuffle());
        assertEquals(Optional.empty(), session.repeat());
        assertEquals(new PlayerControls(true, true, true, true), session.controls());
    }

    @ParameterizedTest
    @ValueSource(strings = {"playPause", "next", "previous", "seek"})
    void whatThePlayerAcceptsIsRead(String command) throws HelperException {
        JsonObject json = json(SESSION);
        JsonObject commands = json.getAsJsonObject("caps");
        commands.addProperty(command, false);
        assertEquals(new PlayerControls(!command.equals("playPause"), !command.equals("next"),
                !command.equals("previous"), !command.equals("seek")), read(json).controls());

        commands.addProperty(command, "true");
        assertInvalid(() -> read(json));
        commands.remove(command);
        assertInvalid(() -> read(json));
    }

    @Test
    void unknownValuesAreAllowed() throws HelperException {
        JsonObject json = json(SESSION);
        for (String field : List.of("title", "artist", "album", "trackKey", "durationMs", "positionMs",
                "positionUpdatedAtMs", "playbackRate", "shuffle", "repeat")) {
            json.add(field, null);
        }
        PlayerSession session = read(json);

        assertEquals(Optional.empty(), session.track());
        assertEquals(OptionalLong.empty(), session.durationMs());
        assertEquals(OptionalLong.empty(), session.positionMs());
        assertEquals(OptionalLong.empty(), session.positionUpdatedAtMs());
        assertEquals(OptionalDouble.empty(), session.playbackRate());
        assertEquals(Optional.empty(), session.shuffle());
        assertEquals(Optional.empty(), session.repeat());
    }

    
    void playbackModesAreRead() throws HelperException {
        assertEquals(Optional.of(true), readWith("shuffle", "true").shuffle());
        assertEquals(Optional.of(false), readWith("shuffle", "false").shuffle());
        assertEquals(Optional.of(RepeatMode.OFF), readWith("repeat", "\"none\"").repeat());
        assertEquals(Optional.of(RepeatMode.TRACK), readWith("repeat", "\"track\"").repeat());
        assertEquals(Optional.of(RepeatMode.LIST), readWith("repeat", "\"list\"").repeat());
        assertEquals(OptionalDouble.of(1.5), readWith("playbackRate", "1.5").playbackRate());
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "sessionId|null", "sessionId|\"\"", "sessionId|\"a b\"", "sessionId|7", "aumid|\" \"", "aumid|null",
            "isCurrent|\"true\"", "status|\"dancing\"", "status|null", "title|7", "title|null", "trackKey|\"\"",
            "hasThumbnail|null", "durationMs|-1", "durationMs|1.5", "durationMs|\"5\"", "positionMs|true",
            "positionMs|9223372036854775807", "durationMs|9223372036854775807",
            "positionUpdatedAtMs|9223372036854775807",
            "playbackRate|0", "playbackRate|-1", "playbackRate|17", "playbackRate|\"1\"", "playbackRate|\"NaN\"",
            "playbackRate|true", "shuffle|\"true\"", "shuffle|1", "repeat|\"all\"", "repeat|\"\"", "repeat|true",
            "caps|null", "caps|[]", "caps|{}"})
    void invalidSessionFieldsAreRejected(String field, String value) {
        assertInvalid(() -> readWith(field, value));
    }

    @ParameterizedTest
    @ValueSource(strings = {"sessionId", "aumid", "isCurrent", "status", "title", "artist", "album", "trackKey",
            "hasThumbnail", "durationMs", "positionMs", "positionUpdatedAtMs", "playbackRate", "shuffle", "repeat",
            "caps"})
    void missingSessionFieldsAreRejected(String field) {
        JsonObject session = json(SESSION);
        session.remove(field);

        assertInvalid(() -> read(session));
    }

    @Test
    void textsAreLimited() throws HelperException {
        String longest = "x".repeat(MusicState.MAX_TEXT_LENGTH);
        assertEquals(longest, readWith("title", "\"" + longest + "\"").track().orElseThrow().title());
        assertInvalid(() -> readWith("title", "\"" + longest + "x\""));
        assertInvalid(() -> readWith("aumid", "\"" + "x".repeat(MusicState.MAX_ID_LENGTH + 1) + "\""));
        assertInvalid(() -> readWith("sessionId", "\"" + "x".repeat(65) + "\""));
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"type\":\"state\"}", "{\"type\":\"state\",\"sessions\":{}}",
            "{\"type\":\"state\",\"sessions\":[1]}", "{\"type\":\"cover\",\"sessions\":[]}", "{\"sessions\":[]}"})
    void answerOfAnotherKindIsNotAState(String answer) {
        assertInvalid(() -> HelperProtocol.sessions(json(answer), 1));
    }

    private static CoverImage cover(byte[] data) throws HelperException {
        return HelperProtocol.cover(json("{\"type\":\"cover\",\"trackKey\":\"abc\",\"mime\":\"image/png\","
                + "\"dataBase64\":\"" + Base64.getEncoder().encodeToString(data) + "\"}"));
    }

    @Test
    void coverIsDecodedAndLimited() throws HelperException {
        CoverImage small = cover(new byte[]{1, 2, 3});
        assertEquals("abc", small.trackKey());
        assertEquals("image/png", small.mime());
        assertArrayEquals(new byte[]{1, 2, 3}, small.data());

        assertEquals(HelperProtocol.MAX_COVER_BYTES, cover(new byte[HelperProtocol.MAX_COVER_BYTES]).data().length);
        assertInvalid(() -> cover(new byte[HelperProtocol.MAX_COVER_BYTES + 1]));
        assertInvalid(() -> cover(new byte[0]));
        assertInvalid(() -> HelperProtocol.cover(json("{\"type\":\"cover\",\"trackKey\":\"abc\","
                + "\"mime\":\"image/png\",\"dataBase64\":\"not base64!\"}")));
    }

    @Test
    void trackIsNotPartOfAnyLogMessage() throws HelperException {
        assertFalse(read(json(FakeHelper.session("s1", "x", "playing", "secret"))).toString().contains("secret"));
    }
}
