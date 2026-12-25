package dev.musicbridge.fancymenu.integration;

import de.keksuccino.fancymenu.customization.placeholder.PlaceholderRegistry;
import de.keksuccino.fancymenu.customization.variables.VariableHandler;
import de.keksuccino.fancymenu.util.rendering.text.markdown.MarkdownRenderer.MarkdownLineAlignment;
import de.keksuccino.fancymenu.util.rendering.text.markdown.MarkdownTextFragment;
import de.keksuccino.fancymenu.util.rendering.text.markdown.MarkdownTextFragment.HeadlineType;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Duration;
import java.util.List;
import java.util.Random;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

/** Titles that contain something FancyMenu would react to, shown with the real code of FancyMenu. */
class PlainTextTest {

    private static volatile String title = "";
    private static int calls;

    @BeforeAll
    static void register() {
        PlaceholderRegistry.register(new MusicPlaceholder("text_test", () -> PlainText.of(title)));
        VariableHandler.setVariable("name", "secret");
    }

    @AfterAll
    static void forget() {
        VariableHandler.clearVariables();
    }

    /** FancyMenu keeps values for some milliseconds, but not if the text in the layout is another one. */
    private static String layoutShowing(String text) {
        title = text;
        return "{\"placeholder\":\"fmmb_text_test\",\"values\":{\"call\":\"" + ++calls + "\"}}";
    }

    /** What a person sees: no separators, and characters that look the same are the same. */
    private static String seen(String text) {
        return text.replace("\u200c", "").replace('\u2217', '*').replace('\u02cd', '_').replace('\u223c', '~')
                .replace('\u02cb', '`');
    }

    private static void assertShownAsItIs(String text) {
        String expected = text.replace("\u00a7", "");
        assertEquals(expected, seen(FancyMenuTexts.label(layoutShowing(text))), "label of a button");
        assertPlain(expected, FancyMenuTexts.fragments(layoutShowing(text)));
    }

    private static void assertPlain(String expected, List<MarkdownTextFragment> fragments) {
        assertEquals(expected, seen(fragments.stream().map(fragment -> fragment.text).collect(Collectors.joining())),
                "text element");
        for (MarkdownTextFragment fragment : fragments) {
            assertFalse(fragment.bold || fragment.italic || fragment.strikethrough || fragment.underlined, expected);
            assertFalse(fragment.separationLine || fragment.table || fragment.plainText || fragment.calloutMarker, expected);
            assertNull(fragment.hyperlink, expected);
            assertNull(fragment.imageSupplier, expected);
            assertNull(fragment.clickEvent, expected);
            assertNull(fragment.hoverEvent, expected);
            assertNull(fragment.textColor, expected);
            assertNull(fragment.font, expected);
            assertNull(fragment.quoteContext, expected);
            assertNull(fragment.codeBlockContext, expected);
            assertEquals(0, fragment.bulletListLevel, expected);
            assertEquals(HeadlineType.NONE, fragment.headlineType, expected);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"placeholder\":\"fmmb_text_test\"}", "x{\"placeholder\":\"fmmb_text_test\"}x",
            "{ \"placeholder\":\"fmmb_text_test\"}", "{%n%\"placeholder\":\"fmmb_text_test\"}", "$$name", "$$name$$",
            "&cred", "&#ff0000&red", "\u00a7cred", "\u00a7", "Drum&bass", "[]", "[Intro]", "[Intro] # 1", "[\"a\",\"b\"]",
            "{\"text\":\"a\"}", "*a*", "**a**", "_a_", "__a__", "~a~", "~~a~~", "`a`", "```a```", "++a++", "[a](https://example.org)",
            "![a](https://example.org/a.png)", "[![a](https://example.org/a.png)](https://example.org)", "%#ff0000%a%#%",
            "%!!alt%a%!!%", ";;a;;", "# a", "## a", "### a", "> a", "- a", "* a", "+ a", "~ a", "1. a",
            "1) a", "---", "***", "___", "C++ Song", "^^^a", "|||a", "\\*a\\*", "a<br>b", "a%n%b", "a\\nb",
            "> [!NOTE] a", "| a | b |"})
    void showsWhatOtherProgramsReport(String text) {
        // An endless loop does not react to the interruption, but the test ends.
        assertTimeoutPreemptively(Duration.ofSeconds(10), () -> assertShownAsItIs(text));
    }

    /** Layouts can put any texts next to each other. */
    @Test
    void neighboursDoNotBelongTogether() {
        String twice = layoutShowing("*NSYNC_~`");
        assertPlain("*NSYNC_~`*NSYNC_~`", FancyMenuTexts.fragments(twice + twice));
        for (String[] texts : new String[][]{{"a&", "cb"}, {"a$", "$name"}, {"[a]", "(b)"}, {"a%", "#ff0000%b%#%"},
                {"a;", ";b;;"}, {"a+", "+b++"}, {"{", "\"placeholder\":\"fmmb_text_test\"}"}, {"\\", "nb"}}) {
            assertPlain(texts[0] + texts[1], FancyMenuTexts.fragments(layoutShowing(texts[0]) + texts[1]));
        }
    }

    /** These markers stand in lines of their own, before and after the text. */
    @ParameterizedTest
    @ValueSource(strings = {"^^^", "|||"})
    void theLayoutDecidesAboutTheAlignment(String marker) {
        List<MarkdownTextFragment> fragments =
                FancyMenuTexts.fragments(marker + "\n" + layoutShowing(marker) + "\n" + marker);
        assertPlain(marker, fragments);
        assertEquals(marker.equals("^^^") ? MarkdownLineAlignment.CENTERED : MarkdownLineAlignment.RIGHT,
                fragments.get(0).alignment);
    }

    /** Combinations nobody has thought of. */
    @Test
    void showsAnyCombination() {
        String[] parts = {"{", "}", "\"placeholder\"", ":", "\"fmmb_text_test\"", "$$", "$", "name", "&", "c", "l", "#",
                "ff0000", "\u00a7", "[", "]", "(", ")", "https://example.org", "!", "*", "**", "_", "__", "~", "~~", "`",
                "```", "+", "++", "%", "%#", "%!!", "n", "%n%", ";", ";;", "-", "---", ">", "<", "<br>", "br", "|", "|||",
                "^", "^^^", "\\", " ", "  ", "1", "1.", "1)", "a", "B", "\u200c", "\ud83c\udfb5", "\u3042", "'", "/", "="};
        Random random = new Random(7);
        for (int i = 0; i < 20_000; i++) {
            String text = random.ints(1 + random.nextInt(8), 0, parts.length).mapToObj(part -> parts[part])
                    .collect(Collectors.joining()).strip().replace("\u200c", "");
            assertShownAsItIs(text);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "R&B", "AT&T", "Simon & Garfunkel", "A$AP Rocky", "Ke$ha", "99 Luftballons", "100% Pure Love",
            "Song (Remix) [Live] 2", "No. 1", "#1 Hit", "What's Up?", "\"Heroes\"", "AC/DC", "a - b", "a; b", ">:(",
            "\u017b\u00f3\u0142w", "\u7c73\u6d25\u7384\u5e2b", "\ud83c\udfb5"})
    void ordinaryTitlesStayAsTheyAre(String text) {
        assertEquals(text, PlainText.of(text));
        assertShownAsItIs(text);
    }

    /** The user may use formatting in the settings. */
    @Test
    void ownTextsKeepTheirFormatting() {
        assertEquals("&7**No music**", PlainText.withoutPlaceholders("&7**No music**"));
        String placeholder = layoutShowing("wrong");
        assertEquals("wrong", FancyMenuTexts.label(placeholder));
        assertEquals(placeholder, seen(FancyMenuTexts.label(PlainText.withoutPlaceholders(placeholder))));
    }
}
