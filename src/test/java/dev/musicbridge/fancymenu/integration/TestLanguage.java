package dev.musicbridge.fancymenu.integration;

import net.minecraft.client.resources.language.FormattedBidiReorder;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.FormattedCharSequence;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/** A language file of this mod, read by Minecraft. Minecraft uses it together with its own texts until it is closed. */
public final class TestLanguage extends Language implements AutoCloseable {

    public final Map<String, String> texts = new LinkedHashMap<>();
    /** What Minecraft has asked for. */
    public final Set<String> used = new LinkedHashSet<>();
    private final Language previous = Language.getInstance();

    public TestLanguage(String code) throws IOException {
        try (InputStream file = TestLanguage.class.getResourceAsStream("/assets/fmmusicbridge/lang/" + code + ".json")) {
            Language.loadFromJson(file, this.texts::put);
        }
        activate(this);
    }

    /** Minecraft keeps the language in two places. */
    private static void activate(Language language) {
        Language.inject(language);
        try {
            Method setLanguage = I18n.class.getDeclaredMethod("setLanguage", Language.class);
            setLanguage.setAccessible(true);
            setLanguage.invoke(null, language);
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException(exception);
        }
    }

    @Override
    public String getOrDefault(String key, String defaultText) {
        this.used.add(key);
        return this.texts.containsKey(key) ? this.texts.get(key) : this.previous.getOrDefault(key, defaultText);
    }

    @Override
    public boolean has(String key) {
        return this.texts.containsKey(key) || this.previous.has(key);
    }

    @Override
    public boolean isDefaultRightToLeft() {
        return false;
    }

    /** Like the languages of the game. */
    @Override
    public FormattedCharSequence getVisualOrder(FormattedText text) {
        return FormattedBidiReorder.reorder(text, isDefaultRightToLeft());
    }

    @Override
    public void close() {
        activate(this.previous);
    }
}
