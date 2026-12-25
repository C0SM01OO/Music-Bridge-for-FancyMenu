package dev.musicbridge.fancymenu.smtc;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonPrimitive;
import com.google.gson.TypeAdapter;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import dev.musicbridge.fancymenu.model.MusicState;
import dev.musicbridge.fancymenu.model.PlayerControls;
import dev.musicbridge.fancymenu.model.RepeatMode;
import dev.musicbridge.fancymenu.smtc.HelperException.Reason;
import dev.musicbridge.fancymenu.smtc.PlayerSession.Status;
import dev.musicbridge.fancymenu.smtc.PlayerSession.Track;

import java.io.IOException;
import java.io.StringReader;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.OptionalLong;
import java.util.regex.Pattern;

/**
 * Version 1 of the protocol described in docs/HELPER.md. Everything that does not match it is reported as
 * {@link Reason#INVALID_ANSWER}. Additional fields are allowed and ignored.
 */
final class HelperProtocol {

    static final int VERSION = 1;
    static final int MAX_ANSWER_BYTES = 6 * 1024 * 1024;
    static final int MAX_COVER_BYTES = 4 * 1024 * 1024;

    private static final double MAX_PLAYBACK_RATE = 16.0;
    /** The largest range JSON numbers have everywhere. As milliseconds it is far beyond any track or date. */
    private static final long MAX_INTEGER = 1L << 53;
    private static final Pattern TOKEN = Pattern.compile("[!-~]{1,64}");
    private static final TypeAdapter<JsonElement> JSON = new Gson().getAdapter(JsonElement.class);

    private static final Map<String, Status> STATUSES = Map.of(
            "closed", Status.CLOSED,
            "opened", Status.OPENED,
            "changing", Status.CHANGING,
            "stopped", Status.STOPPED,
            "playing", Status.PLAYING,
            "paused", Status.PAUSED,
            "unknown", Status.UNKNOWN);

    private static final Map<String, RepeatMode> REPEAT_MODES = Map.of(
            "none", RepeatMode.OFF,
            "track", RepeatMode.TRACK,
            "list", RepeatMode.LIST);

    private static final Map<String, Reason> ERRORS = Map.of(
            "NO_SESSION", Reason.NO_SESSION,
            "NO_COVER", Reason.NO_COVER,
            "TRACK_CHANGED", Reason.TRACK_CHANGED,
            "TOO_LARGE", Reason.TOO_LARGE,
            "UNSUPPORTED", Reason.UNSUPPORTED,
            "REJECTED", Reason.REJECTED,
            // The only invalid argument the mod can send is a position beyond the end of the track.
            "BAD_REQUEST", Reason.REJECTED,
            "TIMEOUT", Reason.PLAYER_TIMEOUT,
            "SMTC_UNAVAILABLE", Reason.SMTC_UNAVAILABLE);

    private HelperProtocol() {
    }

    /** One answer: either the body of a success or the error the helper has reported. */
    record Answer(long id, JsonObject body, HelperException error) {
    }

    static byte[] request(long id, String command, Map<String, Object> fields) {
        JsonObject request = new JsonObject();
        request.addProperty("v", VERSION);
        request.addProperty("id", id);
        request.addProperty("cmd", command);
        fields.forEach((name, value) -> request.add(name, value instanceof Number number ? new JsonPrimitive(number)
                : value instanceof Boolean flag ? new JsonPrimitive(flag) : new JsonPrimitive((String) value)));
        return (request + "\n").getBytes(StandardCharsets.UTF_8);
    }

    static String repeatName(RepeatMode mode) {
        return REPEAT_MODES.entrySet().stream().filter(entry -> entry.getValue() == mode).findAny().orElseThrow()
                .getKey();
    }

    static Answer answer(byte[] line) throws HelperException {
        JsonObject body = parse(line);
        if (integer(body, "v").orElseThrow(() -> invalid("v")) != VERSION) {
            throw invalid("v");
        }
        long id = integer(body, "id").orElseThrow(() -> invalid("id"));
        if (flag(body, "ok")) {
            return new Answer(id, body, null);
        }
        if (!(body.get("error") instanceof JsonObject error)) {
            throw invalid("error");
        }
        // The text of the helper is not used. It is meant for people who use the helper directly.
        String code = text(error, "code", 64);
        return new Answer(id, body, new HelperException(ERRORS.getOrDefault(code, Reason.HELPER_ERROR),
                "the helper reported " + (TOKEN.matcher(code).matches() ? code : "an unknown error")));
    }

    static String helperVersion(JsonObject answer) throws HelperException {
        requireType(answer, "hello");
        return token(answer, "helperVersion");
    }

    static List<PlayerSession> sessions(JsonObject answer, int helperRun) throws HelperException {
        requireType(answer, "state");
        if (!(answer.get("sessions") instanceof JsonArray list)) {
            throw invalid("sessions");
        }
        List<PlayerSession> sessions = new ArrayList<>();
        for (JsonElement element : list) {
            if (!(element instanceof JsonObject session)) {
                throw invalid("sessions");
            }
            sessions.add(session(session, helperRun));
        }
        return List.copyOf(sessions);
    }

    static CoverImage cover(JsonObject answer) throws HelperException {
        requireType(answer, "cover");
        byte[] data;
        try {
            data = Base64.getDecoder().decode(text(answer, "dataBase64", MAX_ANSWER_BYTES));
        } catch (IllegalArgumentException exception) {
            throw invalid("dataBase64");
        }
        if (data.length == 0 || data.length > MAX_COVER_BYTES) {
            throw invalid("dataBase64");
        }
        return new CoverImage(token(answer, "trackKey"), token(answer, "mime"), data);
    }

    static void requireType(JsonObject answer, String type) throws HelperException {
        if (!type.equals(text(answer, "type", 64))) {
            throw invalid("type");
        }
    }

    private static PlayerSession session(JsonObject json, int helperRun) throws HelperException {
        Status status = STATUSES.get(text(json, "status", 64));
        if (status == null) {
            throw invalid("status");
        }
        String aumid = text(json, "aumid", MusicState.MAX_ID_LENGTH);
        if (aumid.isBlank()) {
            throw invalid("aumid");
        }
        return new PlayerSession(new SessionRef(helperRun, token(json, "sessionId")), aumid, flag(json, "isCurrent"),
                status, track(json), flag(json, "hasThumbnail"), integer(json, "durationMs"),
                integer(json, "positionMs"), integer(json, "positionUpdatedAtMs"), playbackRate(json),
                shuffle(json), repeat(json), controls(json));
    }

    private static Optional<Track> track(JsonObject json) throws HelperException {
        if (isNull(json, "title") && isNull(json, "artist") && isNull(json, "album") && isNull(json, "trackKey")) {
            return Optional.empty();
        }
        return Optional.of(new Track(text(json, "title", MusicState.MAX_TEXT_LENGTH),
                text(json, "artist", MusicState.MAX_TEXT_LENGTH), text(json, "album", MusicState.MAX_TEXT_LENGTH),
                token(json, "trackKey")));
    }

    private static OptionalDouble playbackRate(JsonObject json) throws HelperException {
        if (isNull(json, "playbackRate")) {
            return OptionalDouble.empty();
        }
        JsonPrimitive value = primitive(json, "playbackRate");
        double rate = value.isNumber() ? value.getAsDouble() : Double.NaN;
        // Written so that NaN fails as well.
        if (!(rate > 0 && rate <= MAX_PLAYBACK_RATE)) {
            throw invalid("playbackRate");
        }
        return OptionalDouble.of(rate);
    }

    private static Optional<Boolean> shuffle(JsonObject json) throws HelperException {
        return isNull(json, "shuffle") ? Optional.empty() : Optional.of(flag(json, "shuffle"));
    }

    private static Optional<RepeatMode> repeat(JsonObject json) throws HelperException {
        if (isNull(json, "repeat")) {
            return Optional.empty();
        }
        RepeatMode mode = REPEAT_MODES.get(text(json, "repeat", 64));
        if (mode == null) {
            throw invalid("repeat");
        }
        return Optional.of(mode);
    }

    private static PlayerControls controls(JsonObject json) throws HelperException {
        if (!(json.get("caps") instanceof JsonObject caps)) {
            throw invalid("caps");
        }
        return new PlayerControls(flag(caps, "playPause"), flag(caps, "next"), flag(caps, "previous"), flag(caps, "seek"));
    }

    private static JsonObject parse(byte[] line) throws HelperException {
        try {
            // A decoder of its own reports broken UTF-8 instead of replacing it.
            String text = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(line)).toString();
            JsonReader reader = new JsonReader(new StringReader(text));
            JsonElement element = JSON.read(reader);
            if (reader.peek() == JsonToken.END_DOCUMENT && element instanceof JsonObject object) {
                return object;
            }
        } catch (IOException | JsonParseException | IllegalStateException | NumberFormatException exception) {
            // The message of the exception can contain a part of the text, so it is not used.
        }
        throw new HelperException(Reason.INVALID_ANSWER, "the helper sent a line that is not a JSON object");
    }

    private static boolean isNull(JsonObject json, String name) throws HelperException {
        if (!json.has(name)) {
            throw invalid(name);
        }
        return json.get(name).isJsonNull();
    }

    private static JsonPrimitive primitive(JsonObject json, String name) throws HelperException {
        if (json.get(name) instanceof JsonPrimitive value) {
            return value;
        }
        throw invalid(name);
    }

    private static boolean flag(JsonObject json, String name) throws HelperException {
        JsonPrimitive value = primitive(json, name);
        if (!value.isBoolean()) {
            throw invalid(name);
        }
        return value.getAsBoolean();
    }

    private static String text(JsonObject json, String name, int maxLength) throws HelperException {
        JsonPrimitive value = primitive(json, name);
        if (!value.isString() || value.getAsString().length() > maxLength) {
            throw invalid(name);
        }
        return value.getAsString();
    }

    private static String token(JsonObject json, String name) throws HelperException {
        String value = text(json, name, 64);
        if (!TOKEN.matcher(value).matches()) {
            throw invalid(name);
        }
        return value;
    }

    /** A non-negative integer, or empty for null. */
    private static OptionalLong integer(JsonObject json, String name) throws HelperException {
        if (isNull(json, name)) {
            return OptionalLong.empty();
        }
        JsonPrimitive value = primitive(json, name);
        try {
            long number = Long.parseLong(value.getAsString());
            if (value.isNumber() && number >= 0 && number <= MAX_INTEGER) {
                return OptionalLong.of(number);
            }
        } catch (NumberFormatException exception) {
            // Reported below.
        }
        throw invalid(name);
    }

    private static HelperException invalid(String field) {
        return new HelperException(Reason.INVALID_ANSWER, "the helper sent an invalid \"" + field + "\"");
    }
}
