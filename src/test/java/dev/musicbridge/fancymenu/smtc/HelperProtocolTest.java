package dev.musicbridge.fancymenu.smtc;

import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.util.Map;

import static dev.musicbridge.fancymenu.smtc.HelperProcess.errorCode;
import static dev.musicbridge.fancymenu.smtc.HelperProcess.requireOk;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/**
 * Starts the real helper program and checks the protocol and its life cycle. Nothing here touches the media sessions of
 * Windows: the helper opens them with the first request that needs them, and such requests are part of
 * {@link HelperSessionsTest}.
 */
@EnabledOnOs(OS.WINDOWS)
class HelperProtocolTest {

    @Test
    void introducesItselfAndShutsDown() throws Exception {
        try (HelperProcess helper = new HelperProcess()) {
            JsonObject hello = requireOk(helper.ask("hello", Map.of()));
            assertEquals("hello", hello.get("type").getAsString());
            assertFalse(hello.get("helperVersion").getAsString().isBlank());

            requireOk(helper.ask("shutdown", Map.of()));
            assertEquals(0, helper.awaitExit());
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "broken", "{\"v\":1", "[]", "{\"v\":2,\"id\":1,\"cmd\":\"hello\"}",
            "{\"v\":1,\"id\":1,\"cmd\":\"exec\"}"})
    void invalidRequestIsRejectedAndTheHelperKeepsWorking(String request) throws Exception {
        try (HelperProcess helper = new HelperProcess()) {
            helper.send(request);
            assertEquals("BAD_REQUEST", errorCode(helper.readAnswer()));
            requireOk(helper.ask("hello", Map.of()));
        }
    }

    @Test
    void oversizedAndNonUtf8RequestsAreRejectedAndTheHelperKeepsWorking() throws Exception {
        try (HelperProcess helper = new HelperProcess()) {
            helper.send("x".repeat(1_000_000));
            assertEquals("TOO_LARGE", errorCode(helper.readAnswer()));
            helper.send(new byte[]{(byte) 0xC3, 0x28, '\n'});
            assertEquals("BAD_REQUEST", errorCode(helper.readAnswer()));
            requireOk(helper.ask("hello", Map.of()));
        }
    }

    @Test
    void answersInOrderWhenRequestsArriveTogether() throws Exception {
        try (HelperProcess helper = new HelperProcess()) {
            StringBuilder requests = new StringBuilder();
            for (int id = 0; id < 200; id++) {
                requests.append("{\"v\":1,\"id\":").append(id).append(",\"cmd\":\"hello\"}\r\n");
            }
            helper.send(requests.toString());
            for (int id = 0; id < 200; id++) {
                assertEquals(id, requireOk(helper.readAnswer()).get("id").getAsInt());
            }
        }
    }

    @Test
    void unknownArgumentsAreRejected() throws IOException, InterruptedException {
        try (HelperProcess helper = new HelperProcess("--unknown")) {
            assertEquals(2, helper.awaitExit());
        }
    }
}
