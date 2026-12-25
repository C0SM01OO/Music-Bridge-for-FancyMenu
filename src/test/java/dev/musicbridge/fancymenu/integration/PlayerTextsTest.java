package dev.musicbridge.fancymenu.integration;

import dev.musicbridge.fancymenu.config.BridgeConfig;
import dev.musicbridge.fancymenu.cover.MemoryCovers;
import dev.musicbridge.fancymenu.integration.PlayerTexts.Texts;
import dev.musicbridge.fancymenu.model.MusicState;
import dev.musicbridge.fancymenu.model.PlaybackStatus;
import dev.musicbridge.fancymenu.player.CoverSide;
import dev.musicbridge.fancymenu.player.PlayerForm;
import dev.musicbridge.fancymenu.player.PlayerParts;
import dev.musicbridge.fancymenu.player.PlayerShape;
import dev.musicbridge.fancymenu.service.MusicService;
import dev.musicbridge.fancymenu.smtc.FakePlayers;
import net.minecraft.Util;
import net.minecraft.network.chat.Component;
import net.minecraft.util.TimeSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Which texts there are is part of {@link MusicPlayerElementTest}. This is about the moments when they change. */
class PlayerTextsTest {

    private static final Optional<Duration> START = Optional.of(Duration.ofSeconds(5));

    private final GameFont font = new GameFont();
    private final MusicState state = state("song");
    private final MusicService music = new MusicService(() -> BridgeConfig.DEFAULTS, FakePlayers::new,
            settings -> new MemoryCovers("test", settings));
    private final PlayerTexts texts = new PlayerTexts(this.music, () -> this.config);
    private BridgeConfig config = BridgeConfig.DEFAULTS;
    private final TimeSource.NanoTimeSource realTime = Util.timeSource;
    private long nowMs = 10_000;
    private TestLanguage language;

    private static MusicState state(String title) {
        return MusicState.builder("s", "app", PlaybackStatus.PLAYING, Instant.EPOCH).title(title)
                .duration(Duration.ofMinutes(3)).build();
    }

    @BeforeEach
    void stopTheClock() throws IOException {
        this.language = new TestLanguage("en_us");
        Util.timeSource = () -> TimeUnit.MILLISECONDS.toNanos(this.nowMs);
    }

    @AfterEach
    void startTheClock() throws IOException {
        Util.timeSource = this.realTime;
        this.language.close();
    }

    private static List<String> strings(Texts texts) {
        return Stream.of(texts.track().title(), texts.time(), texts.start(), texts.end())
                .map(text -> text.text().getString()).toList();
    }

    /** A game with 200 frames per second would otherwise create several thousand texts in a second. */
    @Test
    void theTextsStayUntilSomethingChanges() {
        Texts first = this.texts.get(this.state, START, this.font);
        assertEquals(List.of("song", "0:05 / 3:00", "0:05", "3:00"), strings(first));
        assertEquals(this.font.width("0:05 / 3:00"), first.time().width());
        this.nowMs += 249;
        // Not the same object, because the service calculates the position again and again.
        assertSame(first, this.texts.get(this.state, Optional.of(Duration.ofSeconds(5)), this.font));

        // A new language or font, for example.
        this.nowMs++;
        Texts later = this.texts.get(this.state, START, this.font);
        assertNotSame(first, later);
        this.nowMs += 249;
        assertSame(later, this.texts.get(this.state, START, this.font));
    }

    /** Checked with the pictures of all letters in the usual font of the game. */
    @Test
    void accentsAboveTheLineAreNoticed() {
        for (int letter = 0x21; letter < 0x2000; letter++) {
            GameFont.Glyph glyph = GameFont.glyph(letter);
            // Unicode does not know that these have something above the line. They are rare.
            if (glyph != null && Character.isLetter(letter) && "ģƇƓǄǅǆҊҋҐᚡᚵẚ".indexOf(letter) < 0) {
                boolean isAbove = false;
                for (int y = 0; y < glyph.ascent() - 7; y++) {
                    for (int x = 0; x < glyph.width(); x++) {
                        isAbove |= glyph.image().getRGB(glyph.x() + x, glyph.y() + y) >>> 24 != 0;
                    }
                }
                assertTrue(!isAbove || isHigh(Character.toString(letter)), Integer.toHexString(letter));
            }
        }
        assertTrue(isHigh("Zażółć gęślą jaźń"));
        for (String usual : List.of("", "Title 123", "Łąkę", "夜に駆ける", "🎄")) {
            assertFalse(isHigh(usual), usual);
        }
    }

    private boolean isHigh(String text) {
        return PlayerTexts.Text.of(Component.literal(text), this.font).isHigh();
    }

    @Test
    void everyChangeIsVisibleAtOnce() {
        assertEquals("song", strings(this.texts.get(this.state, START, this.font)).get(0));
        assertEquals("0:06 / 3:00", strings(this.texts.get(this.state, Optional.of(Duration.ofSeconds(6)), this.font)).get(1));
        assertEquals("song", strings(this.texts.get(this.state, START, this.font)).get(0));
        assertEquals("other", strings(this.texts.get(state("other"), START, this.font)).get(0));

        MusicState nothing = MusicState.unavailable(Instant.EPOCH);
        assertEquals(List.of("No music", "", "", ""),
                strings(this.texts.get(nothing, Optional.empty(), this.font)));
        BridgeConfig.Behavior old = this.config.behavior();
        this.config = this.config.with(new BridgeConfig.Behavior(false, old.diagnosticLogging(), old.autoRefresh(),
                old.noSession(), old.helperTimeoutMs()));
        assertEquals("The mod is off", strings(this.texts.get(nothing, Optional.empty(), this.font)).get(0));
    }

    // --- which lines there are ---

    private List<String> lines(MusicState shown, PlayerShape shape, boolean title, boolean artist, boolean album) {
        PlayerForm form = PlayerForm.of(shape, CoverSide.TOP, new PlayerParts(shape != PlayerShape.MINI, title, artist,
                album, true, true, true), true, 1);
        return this.texts.get(shown, Optional.empty(), this.font).track().lines(form).stream()
                .map(line -> (line.isTitle() ? "*" : "") + line.text().text().getString()).toList();
    }

    private static MusicState track(String title, String artist, String album) {
        return MusicState.builder("s", FakePlayers.SPOTIFY, PlaybackStatus.PLAYING, Instant.EPOCH).title(title)
                .artist(artist).album(album).build();
    }

    @Test
    void theUserDecidesWhichLinesThereAre() {
        MusicState track = track("song", "singer", "record");
        assertEquals(List.of("*song", "singer", "record"), lines(track, PlayerShape.CARD, true, true, true));
        assertEquals(List.of("*song", "singer"), lines(track, PlayerShape.CARD, true, true, false));
        assertEquals(List.of("*song", "record"), lines(track, PlayerShape.CARD, true, false, true));
        assertEquals(List.of("singer", "record"), lines(track, PlayerShape.BAR, false, true, true));
        assertEquals(List.of("record"), lines(track, PlayerShape.SMALL, false, false, true));
        assertEquals(List.of(), lines(track, PlayerShape.BAR, false, false, false));
    }

    /** A bar only has space for two lines. */
    @Test
    void artistAndAlbumCanShareALine() {
        for (PlayerShape shape : List.of(PlayerShape.BAR, PlayerShape.SMALL)) {
            assertEquals(List.of("*song", "singer - record"),
                    lines(track("song", "singer", "record"), shape, true, true, true));
            assertEquals(List.of("*song", "record"), lines(track("song", "", "record"), shape, true, true, true));
            assertEquals(List.of("*song", "singer"), lines(track("song", "singer", ""), shape, true, true, true));
            assertEquals(List.of("*song"), lines(track("song", "", ""), shape, true, true, true));
        }
        assertEquals(List.of("*song"), lines(track("song", "singer", "record"), PlayerShape.MINI, true, true, true));
    }

    @Test
    void whatIsUnknownNeedsNoLine() {
        assertEquals(List.of("*song", "record"), lines(track("song", " ", "record"), PlayerShape.CARD, true, true, true));
        assertEquals(List.of("*Spotify"), lines(track("", "", ""), PlayerShape.CARD, true, true, true));
        assertEquals(List.of(), lines(track("song", "", ""), PlayerShape.CARD, false, true, true));
    }

    /** The message is more important than what the user has chosen, as long as there is a line for it. */
    @Test
    void withoutMusicTheLinesSayWhatToDo() {
        MusicState nothing = MusicState.unavailable(Instant.EPOCH);
        String help = "Start a song in Apple Music, Spotify or a browser";
        assertEquals(List.of("*No music", help), lines(nothing, PlayerShape.CARD, true, true, true));
        assertEquals(List.of("*No music", help), lines(nothing, PlayerShape.BAR, false, true, true));
        assertEquals(List.of("*No music"), lines(nothing, PlayerShape.CARD, false, true, false));
        assertEquals(List.of(), lines(nothing, PlayerShape.CARD, false, false, false));
    }
}
