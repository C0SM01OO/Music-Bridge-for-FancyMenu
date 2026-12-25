package dev.musicbridge.fancymenu.integration;

import de.keksuccino.fancymenu.util.rendering.text.ComponentParser;
import de.keksuccino.fancymenu.util.rendering.text.markdown.MarkdownParser;
import de.keksuccino.fancymenu.util.rendering.text.markdown.MarkdownRenderer;
import de.keksuccino.fancymenu.util.rendering.text.markdown.MarkdownTextFragment;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.FormattedText;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.List;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

/** Shows texts with the real code of FancyMenu, but without a running game. */
final class FancyMenuTexts {

    private FancyMenuTexts() {
    }

    /** What a button shows. */
    static String label(String text) {
        return ComponentParser.fromJsonOrPlainText(text).getString();
    }

    /** What a text element shows, with everything turned on that the editor offers. */
    static List<MarkdownTextFragment> fragments(String text) {
        try {
            // The public constructor needs the fonts of a running game.
            Constructor<MarkdownRenderer> constructor =
                    MarkdownRenderer.class.getDeclaredConstructor(Font.class, Supplier.class, LongSupplier.class);
            constructor.setAccessible(true);
            MarkdownRenderer renderer = constructor.newInstance(new SimpleFont(), (Supplier<?>) () -> null,
                    (LongSupplier) () -> 0);
            renderer.setExtendedBulletListMarkersEnabled(true);
            renderer.setNumberedListsEnabled(true);
            renderer.setCalloutsEnabled(true);
            renderer.setText(text);
            Method replacePlaceholders = MarkdownRenderer.class.getDeclaredMethod("buildRenderText");
            replacePlaceholders.setAccessible(true);
            return MarkdownParser.parse(renderer, (String) replacePlaceholders.invoke(renderer), true);
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException(exception);
        }
    }

    /** All characters have the same width. */
    private static final class SimpleFont extends Font {

        SimpleFont() {
            super(location -> null, false);
        }

        @Override
        public int width(String text) {
            return 6 * text.length();
        }

        @Override
        public int width(FormattedText text) {
            return width(text.getString());
        }
    }
}
