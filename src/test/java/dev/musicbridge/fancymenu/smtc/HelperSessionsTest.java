package dev.musicbridge.fancymenu.smtc;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Set;

import static dev.musicbridge.fancymenu.smtc.HelperProcess.errorCode;
import static dev.musicbridge.fancymenu.smtc.HelperProcess.requireOk;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Requests of the real helper that open the media sessions of Windows, whatever players are running. No command reaches
 * any of them. Run with {@code gradlew smtcTest}.
 */
@Tag("smtc")
class HelperSessionsTest {

    @Test
    void readsTheSessionsOfWindowsWhateverTheyAre() throws Exception {
        try (HelperProcess helper = new HelperProcess()) {
            JsonArray sessions = requireOk(helper.ask("getState", Map.of())).getAsJsonArray("sessions");
            for (JsonElement element : sessions) {
                JsonObject session = element.getAsJsonObject();
                assertTrue(session.get("sessionId").getAsString().matches("s\\d+"));
                assertFalse(session.get("aumid").getAsString().isBlank());
                assertTrue(Set.of("closed", "opened", "changing", "stopped", "playing", "paused", "unknown")
                        .contains(session.get("status").getAsString()));
                assertEquals(12, session.getAsJsonObject("caps").size());
                if (!session.get("durationMs").isJsonNull() && !session.get("positionMs").isJsonNull()) {
                    assertTrue(session.get("positionMs").getAsLong() <= session.get("durationMs").getAsLong());
                }
            }
        }
    }

    @Test
    void unknownSessionIsReported() throws Exception {
        try (HelperProcess helper = new HelperProcess()) {
            assertEquals("NO_SESSION", errorCode(helper.ask("control", Map.of("sessionId", "s999", "action", "next"))));
            assertEquals("NO_SESSION",
                    errorCode(helper.ask("getCover", Map.of("sessionId", "s999", "trackKey", "abc"))));
        }
    }

    @Test
    void invalidCommandIsRejectedAndTheHelperKeepsWorking() throws Exception {
        try (HelperProcess helper = new HelperProcess()) {
            helper.send("{\"v\":1,\"id\":1,\"cmd\":\"control\",\"sessionId\":\"s1\",\"action\":\"seek\","
                    + "\"positionMs\":-5}");
            assertEquals("BAD_REQUEST", errorCode(helper.readAnswer()));
            requireOk(helper.ask("hello", Map.of()));
        }
    }

    @Test
    void endsWhenStdinIsClosedAfterSessionsWereRead() throws Exception {
        try (HelperProcess helper = new HelperProcess()) {
            requireOk(helper.ask("getState", Map.of()));
            helper.process.getOutputStream().close();
            assertEquals(0, helper.awaitExit());
        }
    }
}
