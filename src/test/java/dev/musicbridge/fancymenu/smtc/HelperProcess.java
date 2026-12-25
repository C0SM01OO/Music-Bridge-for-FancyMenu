package dev.musicbridge.fancymenu.smtc;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * Test client of the real helper program. Failure messages contain error codes only, because the answers can contain
 * what the user is listening to.
 *
 * <p>Only tests with the tag "smtc" may read or control the media sessions of Windows. They belong to the task
 * {@code smtcTest}, which sets the property. In all other tests such a request fails before it is sent.
 */
final class HelperProcess extends LineProcess {

    private static final Gson GSON = new Gson();
    private static final boolean SMTC_ALLOWED = Boolean.getBoolean("fmmb.test.smtc");
    private static final Pattern USES_SMTC = Pattern.compile("getState|getCover|control");

    private long lastId;

    HelperProcess(String... arguments) throws IOException {
        super(program("fmmb.test.helper"), arguments);
    }

    /** Sends a request with a new id and returns the answer after checking the parts that all answers share. */
    JsonObject ask(String command, Map<String, Object> fields) throws InterruptedException {
        JsonObject request = new JsonObject();
        request.addProperty("v", 1);
        request.addProperty("id", ++this.lastId);
        request.addProperty("cmd", command);
        fields.forEach((name, value) -> request.add(name, GSON.toJsonTree(value)));
        send(GSON.toJson(request));

        JsonObject answer = readAnswer();
        assertEquals(this.lastId, answer.get("id").getAsLong());
        return answer;
    }

    @Override
    void send(byte[] bytes) {
        if (!SMTC_ALLOWED && USES_SMTC.matcher(new String(bytes, StandardCharsets.ISO_8859_1)).find()) {
            fail("this request belongs to a test with the tag \"smtc\"");
        }
        super.send(bytes);
    }

    JsonObject readAnswer() throws InterruptedException {
        JsonObject answer = GSON.fromJson(read(), JsonObject.class);
        assertEquals(1, answer.get("v").getAsInt());
        assertTrue(answer.has("id") && answer.has("ok"), "id and ok must always be present");
        return answer;
    }

    static JsonObject requireOk(JsonObject answer) {
        assertTrue(answer.get("ok").getAsBoolean(), () -> "unexpected error " + errorCode(answer));
        return answer;
    }

    static String errorCode(JsonObject answer) {
        assertFalse(answer.get("ok").getAsBoolean(), "an error was expected");
        return answer.getAsJsonObject("error").get("code").getAsString();
    }

    static String text(JsonObject object, String name) {
        JsonElement value = object.get(name);
        return value.isJsonNull() ? null : value.getAsString();
    }
}
