package dev.musicbridge.fancymenu.integration;

import de.keksuccino.fancymenu.customization.placeholder.DeserializedPlaceholderString;
import de.keksuccino.fancymenu.customization.placeholder.Placeholder;
import net.minecraft.client.resources.language.I18n;

import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;

/** A placeholder without parameters. The language files contain its name and its description. */
final class MusicPlaceholder extends Placeholder {

    private static final String KEY = "fmmusicbridge.placeholders.";

    private final String name;
    private final Supplier<String> value;

    /** @param value must return immediately and be usable on any thread */
    MusicPlaceholder(String name, Supplier<String> value) {
        super("fmmb_" + name);
        this.name = name;
        this.value = Objects.requireNonNull(value, "value");
    }

    @Override
    public String getReplacementFor(DeserializedPlaceholderString placeholder) {
        return this.value.get();
    }

    /** Always possible, so there is no need to look at the current thread. */
    @Override
    public boolean checkAsync() {
        return true;
    }

    @Override
    public List<String> getValueNames() {
        return List.of();
    }

    @Override
    public String getDisplayName() {
        return I18n.get(KEY + this.name);
    }

    @Override
    public List<String> getDescription() {
        return I18n.get(KEY + this.name + ".desc").lines().toList();
    }

    @Override
    public String getCategory() {
        return I18n.get(KEY + "category");
    }

    @Override
    public DeserializedPlaceholderString getDefaultPlaceholderString() {
        return new DeserializedPlaceholderString(getIdentifier(), null, "");
    }
}
