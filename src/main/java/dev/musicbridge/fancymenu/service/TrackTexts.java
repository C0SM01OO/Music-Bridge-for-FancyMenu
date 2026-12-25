package dev.musicbridge.fancymenu.service;

import dev.musicbridge.fancymenu.smtc.PlayerSession.Track;

/** The texts of a track as they are shown. */
record TrackTexts(String title, String artist, String album) {

    /** What Apple Music puts between the artist and the album: an em dash with spaces. */
    private static final String SEPARATOR = " \u2014 ";

    static TrackTexts of(Track track) {
        return new TrackTexts(clean(track.title()), clean(track.artist()), clean(track.album()));
    }

    /**
     * Separates "Artist — Album". Splits at the first separator, because it is more common in the names of albums than
     * in those of artists. Nothing changes if there already is an album.
     */
    TrackTexts withSeparateAlbum() {
        int index = this.artist.indexOf(SEPARATOR);
        if (!this.album.isEmpty() || index < 0) {
            return this;
        }
        String first = this.artist.substring(0, index).strip();
        String second = this.artist.substring(index + SEPARATOR.length()).strip();
        return first.isEmpty() || second.isEmpty() ? this : new TrackTexts(this.title, first, second);
    }

    /** Players can report line breaks and other control characters, which a layout cannot show. */
    private static String clean(String text) {
        StringBuilder result = new StringBuilder(text);
        for (int i = 0; i < result.length(); i++) {
            if (Character.isISOControl(result.charAt(i))) {
                result.setCharAt(i, ' ');
            }
        }
        return result.toString().strip();
    }
}
