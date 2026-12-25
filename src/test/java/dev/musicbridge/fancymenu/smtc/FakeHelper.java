package dev.musicbridge.fancymenu.smtc;

import java.io.BufferedReader;
import java.io.FileDescriptor;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Arrays;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Stands in for the helper program in tests. It is a process of its own and speaks the same protocol, but has nothing
 * to do with the media sessions of Windows. Every command and every kind of failure can be tested with it.
 *
 * <p>Arguments are rules of the form {@code command=behaviour}, or {@code command#2=behaviour} for the second request
 * of this kind only. A request without a rule gets a valid answer. Behaviours:
 * <ul>
 * <li>{@code silent}: no answer
 * <li>{@code delay:ms}: the valid answer, but later
 * <li>{@code twice}: the valid answer two times
 * <li>{@code error:CODE}: an error of the protocol
 * <li>{@code exit:code}: the program ends without an answer
 * <li>{@code raw:base64}: these bytes and a line end instead of the answer
 * <li>{@code flood:count}: this many bytes without a line end
 * <li>{@code stderr:count}: this many messages on stderr, then the valid answer
 * </ul>
 * {@code eof=ignore} keeps the program running after stdin was closed. {@code log=file} records every request.
 * {@code players=folder} takes the sessions from the last file in this folder, and {@code covers=folder} the covers from
 * files with the key of the track as name.
 *
 * <p>Only uses the Java library, so that it starts quickly.
 */
public final class FakeHelper {

    private static final int MAX_LIFETIME_MS = 60_000;
    private static final Pattern ID = Pattern.compile("\"id\":(\\d+)");
    private static final Pattern COMMAND = Pattern.compile("\"cmd\":\"(\\w+)\"");
    private static final Pattern TRACK_KEY = Pattern.compile("\"trackKey\":\"([^\"]+)\"");

    private final Map<String, String> rules = new HashMap<>();
    private final Map<String, Integer> counts = new HashMap<>();
    private final OutputStream output = new FileOutputStream(FileDescriptor.out);

    private FakeHelper(String[] arguments) {
        for (String argument : arguments) {
            int index = argument.indexOf('=');
            this.rules.put(argument.substring(0, index), argument.substring(index + 1));
        }
    }

    public static void main(String[] arguments) throws Exception {
        // Not even a test that went wrong may leave this program behind.
        Thread limit = new Thread(() -> {
            sleep(MAX_LIFETIME_MS);
            Runtime.getRuntime().halt(99);
        });
        limit.setDaemon(true);
        limit.start();
        new FakeHelper(arguments).serve();
    }

    private void serve() throws IOException {
        BufferedReader input = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));
        String line;
        while ((line = input.readLine()) != null) {
            if (this.rules.containsKey("log")) {
                Files.writeString(Path.of(this.rules.get("log")), line + "\n", StandardOpenOption.CREATE,
                        StandardOpenOption.APPEND);
            }
            String command = find(COMMAND, line);
            int count = this.counts.merge(command, 1, Integer::sum);
            String behaviour = this.rules.getOrDefault(command + "#" + count,
                    this.rules.getOrDefault(command, "answer"));
            react(behaviour, line, command, count);
            if (command.equals("shutdown") && !behaviour.equals("silent")) {
                return;
            }
        }
        if ("ignore".equals(this.rules.get("eof"))) {
            sleep(MAX_LIFETIME_MS);
        }
    }

    private void react(String behaviour, String request, String command, int count) throws IOException {
        String argument = behaviour.substring(behaviour.indexOf(':') + 1);
        switch (behaviour.split(":")[0]) {
            case "answer" -> write(answer(request, command, count));
            case "twice" -> {
                write(answer(request, command, count));
                write(answer(request, command, count));
            }
            case "delay" -> {
                sleep(Integer.parseInt(argument));
                write(answer(request, command, count));
            }
            case "error" -> write("{\"v\":1,\"id\":" + find(ID, request) + ",\"ok\":false,\"error\":{\"code\":\""
                    + argument + "\",\"message\":\"a secret title\"}}");
            case "exit" -> Runtime.getRuntime().halt(Integer.parseInt(argument));
            case "raw" -> {
                this.output.write(Base64.getDecoder().decode(argument));
                this.output.write('\n');
            }
            case "flood" -> {
                byte[] block = new byte[64 * 1024];
                Arrays.fill(block, (byte) 'x');
                for (int left = Integer.parseInt(argument); left > 0; left -= block.length) {
                    this.output.write(block, 0, Math.min(left, block.length));
                }
            }
            case "stderr" -> {
                for (int i = 0; i < Integer.parseInt(argument); i++) {
                    System.err.println("message " + i);
                }
                write(answer(request, command, count));
            }
            case "silent" -> {
            }
            default -> throw new IllegalArgumentException(behaviour);
        }
    }

    private String answer(String request, String command, int count) throws IOException {
        return "{\"v\":1,\"id\":" + find(ID, request) + ",\"ok\":true," + switch (command) {
            case "hello" -> "\"type\":\"hello\",\"helperVersion\":\"fake\"}";
            case "getState" -> "\"type\":\"state\",\"sessions\":" + sessions(count) + "}";
            case "getCover" -> "\"type\":\"cover\",\"trackKey\":\"" + find(TRACK_KEY, request)
                    + "\",\"mime\":\"image/png\",\"dataBase64\":\"" + cover(find(TRACK_KEY, request)) + "\"}";
            default -> "\"type\":\"" + command + "\"}";
        };
    }

    private String sessions(int count) throws IOException {
        String folder = this.rules.get("players");
        if (folder == null) {
            return "[" + session("s1", "AppleInc.AppleMusicWin_x!App", "playing", "read " + count) + ","
                    + session("s2", "Spotify.exe", "paused", "other") + "]";
        }
        String[] files = Path.of(folder).toFile().list();
        Arrays.sort(files);
        return Files.readString(Path.of(folder, files[files.length - 1]));
    }

    private String cover(String trackKey) throws IOException {
        String folder = this.rules.get("covers");
        return folder == null ? "AQID" : Base64.getEncoder().encodeToString(Files.readAllBytes(Path.of(folder, trackKey)));
    }

    /** Has the same fields as an answer of the real helper. */
    public static String session(String id, String aumid, String status, String title) {
        return "{\"sessionId\":\"" + id + "\",\"aumid\":\"" + aumid + "\",\"isCurrent\":true,\"status\":\"" + status
                + "\",\"title\":\"" + title + "\",\"artist\":\"artist\",\"album\":\"album\",\"trackKey\":\"key-"
                + title.replace(' ', '-') + "\",\"hasThumbnail\":true,\"durationMs\":200000,\"positionMs\":1000,"
                + "\"positionUpdatedAtMs\":1797891597000,\"playbackRate\":1,\"shuffle\":null,\"repeat\":null,"
                + "\"caps\":{\"play\":false,\"pause\":true,\"playPause\":true,\"stop\":true,\"next\":true,"
                + "\"previous\":true,\"seek\":true,\"fastForward\":false,\"rewind\":false,\"setShuffle\":false,"
                + "\"setRepeat\":false,\"setRate\":false}}";
    }

    private void write(String line) throws IOException {
        this.output.write((line + "\n").getBytes(StandardCharsets.UTF_8));
    }

    private static String find(Pattern pattern, String text) {
        Matcher matcher = pattern.matcher(text);
        return matcher.find() ? matcher.group(1) : "";
    }

    private static void sleep(int ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        }
    }
}
