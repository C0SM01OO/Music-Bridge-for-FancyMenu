package dev.musicbridge.fancymenu.cover;

import java.io.IOException;

/**
 * Keeps finished covers in a place where layouts can use them. An image source is the text a layout needs to find an
 * image; what it looks like depends on the kind of store.
 *
 * <p>The methods can be called from any thread, but not from the one that renders the game, because they can access
 * files.
 */
public interface CoverStore {

    /**
     * Adds a cover. The same image can be added again and may get the same source.
     *
     * @param hash identifies the content of the image; consists of digits and small letters
     * @return the image source. The image behind it never changes, because FancyMenu would not notice that.
     */
    String add(String hash, byte[] png) throws IOException;

    /** Whether the cover can still be used. Others can remove it, for example by reloading the resources of the game. */
    boolean contains(String source);

    /** Removes a cover that was added before. Anything else stays untouched. */
    void remove(String source);

    /** Removes all covers that were added. */
    void clear();

    /** The source of an image that shows nothing, for the time without a cover. */
    String none();
}
