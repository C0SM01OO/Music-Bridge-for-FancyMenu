package dev.musicbridge.fancymenu.integration;

import java.util.regex.Pattern;

/**
 * Changes a text of another program so that a layout shows it as it is.
 *
 * <p>Any website can choose the title a browser reports. FancyMenu looks for placeholders, variables and formatting codes
 * in it, and text elements also for links and for images from the internet. A title with its own placeholder in it would
 * even keep the game busy forever.
 */
final class PlainText {

    private static final String SECTION_SIGN = "\u00a7";

    /** Keeps two characters apart. It has no width in the fonts of Minecraft and FancyMenu. */
    private static final String SEPARATOR = "\u200c";

    /** What gets a separator behind it. The end counts as well, because the layout can go on with anything. */
    private static final Pattern MEANINGFUL = Pattern.compile(
            "\\{" // placeholders, and labels in the JSON format
                    + "|\\$(?=\\$|$)" // variables
                    + "|&(?=[0-9a-z]|$)" // colours
                    + "|](?=\\(|$)" // links and images, and JSON again
                    + "|%(?=[#!n]|$)" // colours, fonts and line breaks
                    + "|<(?=br>)|\\\\" // line breaks and escaped characters
                    + "|;(?=;|$)|\\+(?=\\+|$)"); // plain and underlined text

    /** What only has a meaning at the beginning: headings, quotes, lists, separation lines and the alignment. */
    private static final Pattern MEANINGFUL_FIRST = Pattern.compile(
            "#{1,3} |> |[-+] |\\d+[.)] |-{3}|\\^{3}|\\|{3}");

    private PlainText() {
    }

    static String of(String text) {
        // Minecraft can never show a section sign, only the formatting it stands for.
        String result = text.replace(SECTION_SIGN, "")
                // Two of these make a text bold, for example, even if one of them is in the title and one in the artist.
                // Separators do not help here, but there are characters that look the same.
                .replace('*', '\u2217').replace('_', '\u02cd').replace('~', '\u223c').replace('`', '\u02cb');
        result = MEANINGFUL.matcher(result).replaceAll("$0" + SEPARATOR);
        return MEANINGFUL_FIRST.matcher(result).lookingAt() ? SEPARATOR + result : result;
    }

    /** For texts of the user. Formatting stays possible, but nothing that could go on forever. */
    static String withoutPlaceholders(String text) {
        return text.replace("{", "{" + SEPARATOR);
    }
}
