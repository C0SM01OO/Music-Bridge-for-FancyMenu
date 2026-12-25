package dev.musicbridge.fancymenu.smtc;

/**
 * A cover as the player provides it. The data is untrusted and has not been decoded yet.
 *
 * @param mime detected from the data, {@code application/octet-stream} if unknown
 */
public record CoverImage(String trackKey, String mime, byte[] data) {
}
