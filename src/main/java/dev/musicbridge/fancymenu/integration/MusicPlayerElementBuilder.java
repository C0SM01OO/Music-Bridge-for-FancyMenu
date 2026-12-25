package dev.musicbridge.fancymenu.integration;

import de.keksuccino.fancymenu.customization.element.AbstractElement;
import de.keksuccino.fancymenu.customization.element.ElementBuilder;
import de.keksuccino.fancymenu.customization.element.SerializedElement;
import de.keksuccino.fancymenu.customization.layout.editor.LayoutEditorScreen;
import de.keksuccino.fancymenu.util.LocalizationUtils;
import dev.musicbridge.fancymenu.config.BridgeConfig;
import dev.musicbridge.fancymenu.service.MusicService;
import net.minecraft.network.chat.Component;

import java.util.function.Supplier;

/** Creates the music player for layouts, and the entry for it in the menu of the layout editor. */
final class MusicPlayerElementBuilder extends ElementBuilder<MusicPlayerElement, MusicPlayerEditorElement> {

    /** Saved layouts contain this. */
    static final String ID = "fmmb_music_player";

    private final MusicService music;
    private final Supplier<BridgeConfig> config;
    private final CoverTextures covers;

    MusicPlayerElementBuilder(MusicService music, Supplier<BridgeConfig> config, CoverTextures covers) {
        super(ID);
        this.music = music;
        this.config = config;
        this.covers = covers;
    }

    @Override
    public MusicPlayerElement buildDefaultInstance() {
        return new MusicPlayerElement(this, this.music, this.config, this.covers);
    }

    /** FancyMenu reads and writes the position, the size and the options by itself. */
    @Override
    public MusicPlayerElement deserializeElement(SerializedElement serialized) {
        MusicPlayerElement element = buildDefaultInstance();
        element.options.readVersion(serialized);
        return element;
    }

    @Override
    protected SerializedElement serializeElement(MusicPlayerElement element, SerializedElement serializeTo) {
        return serializeTo;
    }

    @Override
    public MusicPlayerEditorElement wrapIntoEditorElement(MusicPlayerElement element, LayoutEditorScreen editor) {
        return new MusicPlayerEditorElement(element, editor);
    }

    @Override
    public Component getDisplayName(AbstractElement element) {
        return Component.translatable(MusicPlayerElement.TEXTS + "name");
    }

    @Override
    public Component[] getDescription(AbstractElement element) {
        return LocalizationUtils.splitLocalizedLines(MusicPlayerElement.TEXTS + "desc");
    }
}
