package dev.musicbridge.fancymenu.integration;

import de.keksuccino.fancymenu.customization.placeholder.DeserializedPlaceholderString;
import dev.musicbridge.fancymenu.config.BridgeConfig;
import dev.musicbridge.fancymenu.config.BridgeConfig.Display;
import dev.musicbridge.fancymenu.config.MissingMetadataBehavior;
import dev.musicbridge.fancymenu.model.MusicState;
import dev.musicbridge.fancymenu.model.PlaybackStatus;
import dev.musicbridge.fancymenu.model.RepeatMode;
import dev.musicbridge.fancymenu.smtc.FakePlayers;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MusicPlaceholdersTest {

    private static final String NO_COVER = "fmmb/covers/cover-none.png";

    private volatile MusicState state = MusicState.unavailable(Instant.EPOCH);
    private volatile BridgeConfig config = fallbacks(MissingMetadataBehavior.USE_FALLBACK);

    private final List<MusicPlaceholder> placeholders =
            new MusicPlaceholders(() -> this.state, () -> NO_COVER, () -> this.config).all();

    private static BridgeConfig fallbacks(MissingMetadataBehavior missingMetadata) {
        Display display = BridgeConfig.DEFAULTS.display();
        return BridgeConfig.DEFAULTS.with(new Display("&7no title", "no artist",
                "no {\"placeholder\":\"fmmb_album\"}", missingMetadata, display.splitArtistAlbum(),
                display.interpolatePosition(), display.updateIntervalMs()));
    }

    private static MusicState.Builder playing() {
        return MusicState.builder("s1", FakePlayers.SPOTIFY, PlaybackStatus.PLAYING, Instant.EPOCH);
    }

    private String value(String name) {
        MusicPlaceholder found = this.placeholders.stream()
                .filter(placeholder -> placeholder.getIdentifier().equals("fmmb_" + name)).findAny().orElseThrow();
        return found.getReplacementFor(new DeserializedPlaceholderString("fmmb_" + name, null, ""));
    }

    private void assertValue(String expected, String name) {
        assertEquals(expected, value(name), name);
    }

    @Test
    void showsAPlayerThatReportsEverything() {
        this.state = playing().title("Title").artist("Artist").album("Album").position(Duration.ofMillis(65_900))
                .duration(Duration.ofMillis(207_100)).playbackRate(1).shuffle(true).repeat(RepeatMode.LIST)
                .coverAvailable(true).cover("fmmb/covers/abc.png").build();
        assertValue("Title", "title");
        assertValue("Artist", "artist");
        assertValue("Album", "album");
        assertValue("playing", "status");
        assertValue("spotify", "source");
        assertValue("1:05", "position");
        assertValue("3:27", "duration");
        assertValue("2:22", "remaining");
        assertValue("31.8", "progress");
        assertValue("true", "shuffle");
        assertValue("list", "repeat");
        assertValue("1", "playback_rate");
        assertValue("fmmb/covers/abc.png", "cover");
        assertValue("true", "has_cover");
    }

    @Test
    void showsThatThereIsNoPlayer() {
        for (MissingMetadataBehavior behavior : MissingMetadataBehavior.values()) {
            this.config = fallbacks(behavior);
            assertValue("&7no title", "title");
            assertValue("no artist", "artist");
            assertValue("no {\u200c\"placeholder\":\"fmmb_album\"}", "album");
            assertValue("none", "status");
            assertUnknown();
            assertValue("", "source");
            assertValue("", "source_name");
        }
    }

    @Test
    void showsAPlayerThatReportsNothing() {
        this.state = playing().build();
        assertValue("&7no title", "title");
        assertValue("no artist", "artist");
        assertValue("playing", "status");
        assertValue("spotify", "source");
        assertUnknown();

        this.config = fallbacks(MissingMetadataBehavior.LEAVE_EMPTY);
        assertValue("", "title");
        this.state = playing().title("Title").build();
        assertValue("Title", "title");
        assertValue("", "artist");
        assertValue("", "album");
    }

    private void assertUnknown() {
        for (String name : List.of("progress", "shuffle", "repeat", "playback_rate")) {
            assertValue("", name);
        }
        for (String name : List.of("position", "duration", "remaining")) {
            assertValue("--:--", name);
        }
        assertValue(NO_COVER, "cover");
        assertValue("false", "has_cover");
    }

    @Test
    void textsOfThePlayerAreNoInstructions() {
        this.state = playing().title("$$secret").artist("{\"placeholder\":\"x\"}").album("*a*").build();
        assertValue("$\u200c$secret", "title");
        assertValue("{\u200c\"placeholder\":\"x\"}", "artist");
        assertValue("\u2217a\u2217", "album");
    }

    @ParameterizedTest
    @CsvSource({"0,0:00", "999,0:00", "1000,0:01", "59999,0:59", "60000,1:00", "600000,10:00", "3599999,59:59",
            "3600000,1:00:00", "3723000,1:02:03", "360000000,100:00:00"})
    void timesAreEasyToRead(long ms, String expected) {
        this.state = playing().position(Duration.ofMillis(ms)).duration(Duration.ofDays(9)).build();
        assertValue(expected, "position");
        this.state = playing().duration(Duration.ofMillis(Math.max(1, ms))).build();
        assertValue(expected, "duration");
    }

    /** Everything a layout shows at the same time must fit together. */
    @Test
    void positionAndRemainingTimeAddUp() {
        for (long ms = 0; ms <= 10_500; ms += 50) {
            this.state = playing().position(Duration.ofMillis(ms)).duration(Duration.ofMillis(10_500)).build();
            assertEquals(10, seconds(value("position")) + seconds(value("remaining")));
        }
    }

    private static int seconds(String time) {
        return Integer.parseInt(time.substring(0, 1)) * 60 + Integer.parseInt(time.substring(2));
    }

    /** Progress bars only understand digits with a dot. */
    @Test
    void numbersDoNotDependOnTheLanguage() {
        Locale before = Locale.getDefault();
        try {
            for (String language : List.of("pl-PL", "de-DE", "ar-EG-u-nu-arab")) {
                Locale.setDefault(Locale.forLanguageTag(language));
                this.state = playing().position(Duration.ofSeconds(75)).duration(Duration.ofSeconds(600))
                        .playbackRate(1.25).build();
                assertValue("1:15", "position");
                assertValue("12.5", "progress");
                assertValue("1.25", "playback_rate");
                this.state = playing().duration(Duration.ofHours(12)).build();
                assertValue("12:00:00", "duration");
            }
        } finally {
            Locale.setDefault(before);
        }
    }

    @Test
    void theProgressReachesBothEnds() {
        this.state = playing().position(Duration.ZERO).duration(Duration.ofSeconds(200)).build();
        assertValue("0.0", "progress");
        this.state = playing().position(Duration.ofSeconds(200)).duration(Duration.ofSeconds(200)).build();
        assertValue("100.0", "progress");
        assertValue("0:00", "remaining");
    }

    @ParameterizedTest
    @CsvSource({"1,1", "0.5,0.5", "10,10", "100,100", "0.0001,0.0001"})
    void speedsAreOrdinaryNumbers(double rate, String expected) {
        this.state = playing().playbackRate(rate).build();
        assertValue(expected, "playback_rate");
    }

    @ParameterizedTest
    @EnumSource(PlaybackStatus.class)
    void everyStatusHasAName(PlaybackStatus status) {
        this.state = MusicState.builder("s1", FakePlayers.APPLE, status, Instant.EPOCH).shuffle(false)
                .repeat(RepeatMode.OFF).build();
        assertValue(status.name().toLowerCase(Locale.ROOT), "status");
        assertValue("apple_music", "source");
        assertValue("false", "shuffle");
        assertValue("off", "repeat");
    }
}
