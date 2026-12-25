package dev.musicbridge.fancymenu.service;

import dev.musicbridge.fancymenu.smtc.PlayerSession.Track;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TrackTextsTest {

    private static TrackTexts texts(String title, String artist, String album) {
        return TrackTexts.of(new Track(title, artist, album, "key"));
    }

    @Test
    void textsAreShownAsTheyAre() {
        TrackTexts texts = texts("Zażółć gęślą jaźń", "Sigur Rós", "( )");

        assertEquals(new TrackTexts("Zażółć gęślą jaźń", "Sigur Rós", "( )"), texts);
    }

    @Test
    void controlCharactersAndSpacesAroundTheTextAreRemoved() {
        assertEquals(new TrackTexts("a b", "c  d", ""), texts(" a\nb\t", "c\r\nd", "\u0000\u007f"));
    }

    @Test
    void artistAndAlbumAreSeparatedAtTheFirstDash() {
        assertEquals(new TrackTexts("t", "Singer", "Record"), texts("t", "Singer \u2014 Record", "").withSeparateAlbum());
        assertEquals(new TrackTexts("t", "Singer", "Record \u2014 Deluxe"),
                texts("t", "Singer \u2014 Record \u2014 Deluxe", "").withSeparateAlbum());
    }

    @Test
    void anExistingAlbumIsNeverReplaced() {
        TrackTexts texts = texts("t", "Singer \u2014 Record", "Other");

        assertEquals(texts, texts.withSeparateAlbum());
    }

    @ParameterizedTest
    @ValueSource(strings = {"Singer", "", "Singer - Record", "Singer\u2014Record", "Singer \u2014", "\u2014 Record",
            "Singer \u2014 \t"})
    void otherTextsStayTogether(String artist) {
        TrackTexts texts = texts("t", artist, "");

        assertEquals(texts, texts.withSeparateAlbum());
    }
}
