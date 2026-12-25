package dev.musicbridge.fancymenu.integration;

import de.keksuccino.fancymenu.customization.element.editor.AbstractEditorElement;
import de.keksuccino.fancymenu.customization.layout.editor.LayoutEditorScreen;
import de.keksuccino.fancymenu.util.properties.Property;
import de.keksuccino.fancymenu.util.rendering.ui.contextmenu.v2.ContextMenu;
import de.keksuccino.fancymenu.util.rendering.ui.icon.MaterialIcon;
import de.keksuccino.fancymenu.util.rendering.ui.icon.MaterialIcons;
import de.keksuccino.fancymenu.util.rendering.ui.tooltip.UITooltip;
import dev.musicbridge.fancymenu.player.PlayerForm;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/** The music player in the layout editor. A right click on it opens its options. */
final class MusicPlayerEditorElement extends AbstractEditorElement<MusicPlayerEditorElement, MusicPlayerElement> {

    /** The size of the element belongs to this one. Null before the first frame. */
    private PlayerForm sizedFor;

    MusicPlayerEditorElement(MusicPlayerElement element, LayoutEditorScreen editor) {
        super(element, editor);
    }

    /** The constructor of FancyMenu calls this. */
    @Override
    public void init() {
        super.init();
        PlayerOptions options = this.element.options;
        ContextMenu menu = this.rightClickMenu;
        add(menu, options.variant, MaterialIcons.DASHBOARD, true);
        add(menu, options.style, MaterialIcons.STYLE, true);

        ContextMenu parts = subMenu("parts", MaterialIcons.VIEW_AGENDA);
        add(parts, options.showCover, MaterialIcons.IMAGE, false);
        add(parts, options.showTitle, MaterialIcons.TITLE, false);
        add(parts, options.showArtist, MaterialIcons.ARTIST, false);
        add(parts, options.showAlbum, MaterialIcons.ALBUM, false);
        add(parts, options.showTime, MaterialIcons.TIMER, false);
        add(parts, options.showProgress, MaterialIcons.LINEAR_SCALE, false);
        add(parts, options.showButtons, MaterialIcons.SMART_BUTTON, false);
        add(parts, options.showOrnaments, MaterialIcons.AC_UNIT, true);

        ContextMenu look = subMenu("look", MaterialIcons.PALETTE);
        add(look, options.cover, MaterialIcons.ART_TRACK, false);
        add(look, options.textSize, MaterialIcons.FORMAT_SIZE, true);
        add(look, options.titleColor, MaterialIcons.FORMAT_COLOR_TEXT, true);
        add(look, options.textColor, MaterialIcons.FORMAT_COLOR_TEXT, true);
        add(look, options.barColor, MaterialIcons.BRUSH, true);
        add(look, options.background, MaterialIcons.FORMAT_COLOR_FILL, true);

        add(menu, options.hideWithoutMusic, MaterialIcons.VISIBILITY_OFF, true);
        add(menu, options.avoidButtons, MaterialIcons.FIT_SCREEN, true);
        menu.addSeparatorEntry("fmmb_before_restore_defaults");
        menu.addClickableEntry("fmmb_restore_defaults", text("restore_defaults"), (opened, entry) -> {
            this.editor.history.saveSnapshot();
            this.element.restoreDefaults();
            this.sizedFor = null;
        }).setIcon(MaterialIcons.RESTART_ALT).setTooltipSupplier((opened, entry) -> tooltip("restore_defaults"));
    }

    private ContextMenu subMenu(String name, MaterialIcon icon) {
        ContextMenu menu = new ContextMenu();
        this.rightClickMenu.addSubMenuEntry("fmmb_" + name, text(name), menu).setIcon(icon);
        return menu;
    }

    private void add(ContextMenu menu, Property<?> option, MaterialIcon icon, boolean needsExplanation) {
        var entry = option.buildContextMenuEntryAndAddTo(menu, this).setIcon(icon);
        if (needsExplanation) {
            entry.setTooltipSupplier((opened, shown) -> tooltip(option.getKey()));
        }
    }

    private static Component text(String name) {
        return Component.translatable(MusicPlayerElement.TEXTS + name);
    }

    private static UITooltip tooltip(String name) {
        return UITooltip.of(text(name + ".desc"));
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partial) {
        keepUnits();
        super.render(graphics, mouseX, mouseY, partial);
    }

    /** Some options change how much space the player needs. Its letters stay as large as they were. */
    void keepUnits() {
        PlayerForm form = this.element.options.form(true);
        if (this.sizedFor != null && !form.equals(this.sizedFor)) {
            double unit = (double) this.element.baseHeight / this.sizedFor.rows();
            if (form.shape() != this.sizedFor.shape()) {
                this.element.baseWidth = (int) Math.round(form.shape().width() * unit);
            }
            this.element.baseHeight = (int) Math.round(form.rows() * unit);
        }
        this.sizedFor = form;
    }
}
