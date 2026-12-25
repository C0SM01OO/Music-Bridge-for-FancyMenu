package dev.musicbridge.fancymenu.service;

import dev.musicbridge.fancymenu.model.MusicSource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Locale;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

class KnownPlayersTest {

    @ParameterizedTest
    @CsvSource({
            "AppleInc.AppleMusicWin_nzyj5cx40ttqa!App,APPLE_MUSIC",
            "Spotify.exe,SPOTIFY",
            "SpotifyAB.SpotifyMusic_zpdnekdrzrea0!Spotify,SPOTIFY",
            "Chrome,BROWSER",
            "Chrome.UserData.Profile1,BROWSER",
            "MSEdge,BROWSER",
            "Brave,BROWSER",
            "OperaSoftware.OperaWebBrowser.1700000000,BROWSER",
            "Vivaldi.ABCDEF,BROWSER",
            "Firefox,BROWSER",
            "308046B0AF4A39CB,BROWSER"})
    void playersAreRecognised(String aumid, MusicSource expected) {
        assertEquals(Optional.of(expected), KnownPlayers.sourceOf(aumid));
    }

    /** A video or a voice chat must not appear as music. */
    @ParameterizedTest
    @ValueSource(strings = {"", "vlc.exe", "Microsoft.ZuneVideo_8wekyb3d8bbwe!Microsoft.ZuneVideo", "Discord",
            "AppleInc.AppleTVWin_nzyj5cx40ttqa!App", "com.example.spotify"})
    void otherApplicationsAreIgnored(String aumid) {
        assertEquals(Optional.empty(), KnownPlayers.sourceOf(aumid));
    }

    /** Turkish has two kinds of i. The result must not depend on the language of the computer. */
    @Test
    void theLanguageOfTheComputerDoesNotMatter() {
        Locale before = Locale.getDefault();
        try {
            Locale.setDefault(Locale.forLanguageTag("tr"));
            assertEquals(Optional.of(MusicSource.SPOTIFY), KnownPlayers.sourceOf("SPOTIFY.EXE"));
            assertEquals(Optional.of(MusicSource.APPLE_MUSIC), KnownPlayers.sourceOf("APPLEINC.APPLEMUSICWIN_X!APP"));
        } finally {
            Locale.setDefault(before);
        }
    }
}
