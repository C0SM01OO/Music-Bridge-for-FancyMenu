package dev.musicbridge.fancymenu.integration;

import de.keksuccino.fancymenu.customization.element.anchor.ElementAnchorPoints;
import de.keksuccino.fancymenu.customization.layout.Layout;
import de.keksuccino.fancymenu.util.rendering.ui.contextmenu.v2.ContextMenu.ClickableContextMenuEntry;
import dev.musicbridge.fancymenu.config.CoverMode;
import dev.musicbridge.fancymenu.integration.PlayerOptions.Cover;
import dev.musicbridge.fancymenu.integration.PlayerOptions.Style;
import dev.musicbridge.fancymenu.integration.PlayerOptions.Variant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What happens to a player while somebody changes its options in the layout editor. */
class MusicPlayerEditorElementTest extends PlayerFixture {

    private MusicPlayerElement element;
    private MusicPlayerEditorElement editor;

    MusicPlayerEditorElementTest() {
        super(settings("editor", CoverMode.DYNAMIC_TEXTURE));
    }

    @BeforeEach
    void openEditor() {
        this.element = this.player.element;
        this.editor = new MusicPlayerEditorElement(this.element, this.game.openEditor());
    }

    /** The size after the next frame of the editor. */
    private List<Integer> size() {
        this.editor.keepUnits();
        return List.of(this.element.baseWidth, this.element.baseHeight);
    }

    /** Otherwise, a card would be 26 units high at first, and nobody could read anything. */
    @Test
    void aCardGetsItsOwnSize() {
        assertEquals(List.of(220, 26), size());
        this.element.options.variant.set(Variant.CARD);
        assertEquals(List.of(96, 106), size());
        assertEquals(List.of(96, 106), size(), "only once");
        this.element.options.variant.set(Variant.BAR);
        assertEquals(List.of(220, 26), size());
    }

    @Test
    void aLargePlayerStaysLarge() {
        this.player.at(ElementAnchorPoints.TOP_LEFT, 0, 0, 440, 52);
        size();
        this.element.options.variant.set(Variant.CARD);
        assertEquals(List.of(192, 212), size());
        this.element.options.showButtons.set(false);
        assertEquals(List.of(192, 180), size());
        this.element.options.showButtons.set(true);
        assertEquals(List.of(192, 212), size());
    }

    /** The cover goes to another place, and there are more or larger texts. The letters stay as they are. */
    @Test
    void everyOptionThatNeedsSpaceGetsIt() {
        this.element.use(Variant.CARD);
        assertEquals(List.of(96, 106), size());
        this.element.options.showAlbum.set(true);
        assertEquals(List.of(96, 116), size());
        this.element.options.showCover.set(false);
        assertEquals(List.of(96, 73), size());
        this.element.options.showCover.set(true);
        this.element.options.cover.set(Cover.RIGHT);
        assertEquals(List.of(96, 78), size());
        this.element.options.textSize.set(2F);
        assertEquals(List.of(96, 106), size());
    }

    /** What only changes the look also has no effect on the size, not even the snow. */
    @Test
    void theStyleNeedsNoOtherSize() {
        this.element.use(Variant.CARD);
        size();
        this.element.options.style.set(Style.NORMAL);
        this.element.options.showOrnaments.set(false);
        this.element.options.barColor.set("#123456");
        assertEquals(List.of(96, 106), size());
    }

    /** Whoever drags an edge of the player gets exactly that. */
    @Test
    void theUserCanChooseAnySize() {
        size();
        this.player.at(ElementAnchorPoints.TOP_LEFT, 0, 0, 301, 47);
        assertEquals(List.of(301, 47), size());
    }

    @Test
    void theDefaultsComeBack() {
        for (Variant variant : Variant.values()) {
            for (boolean isOwn : new boolean[]{false, true}) {
                Layout layout = new Layout("title_screen");
                layout.layoutFile = new File(isOwn ? "music_player_main_menu.txt" : "mine.txt");
                this.element.setParentLayout(layout);
                PlayerOptions options = this.element.options;
                options.variant.set(variant);
                options.style.set(Style.CHRISTMAS);
                options.showTitle.set(false);
                options.showAlbum.set(true);
                options.cover.set(Cover.RIGHT);
                options.textSize.set(2F);
                options.titleColor.set("#FF0000");
                options.hideWithoutMusic.set(true);
                options.avoidButtons.set(!isOwn);
                this.player.at(ElementAnchorPoints.TOP_LEFT, 7, 8, 500, 90);
                size();

                this.element.restoreDefaults();
                assertEquals(variant == Variant.CARD ? List.of(96, 106) : List.of(220, 26),
                        List.of(this.element.baseWidth, this.element.baseHeight));
                assertEquals(variant, options.variant.get());
                assertEquals(Style.SETTINGS, options.style.get());
                assertTrue(options.showTitle.getBoolean());
                assertFalse(options.showAlbum.getBoolean() || options.hideWithoutMusic.getBoolean());
                assertEquals(Cover.AUTOMATIC, options.cover.get());
                assertEquals(1, options.textSize.getFloat());
                assertEquals("", options.titleColor.get());
                assertEquals(isOwn, options.avoidButtons.getBoolean(), "as in a new layout from the settings");
                assertEquals(List.of(7, 8), List.of(this.element.posOffsetX, this.element.posOffsetY));
            }
        }
    }

    /** FancyMenu adds its own entries first. */
    @Test
    void theOptionsAreInTheRightClickMenu() {
        List<String> own = this.editor.rightClickMenu.getEntries().stream()
                .filter(ClickableContextMenuEntry.class::isInstance).map(entry -> entry.getIdentifier())
                .dropWhile(name -> !name.equals("menu_entry_variant")).toList();
        assertEquals(List.of("menu_entry_variant", "menu_entry_style", "fmmb_parts", "fmmb_look",
                "menu_entry_hide_without_music", "menu_entry_avoid_buttons", "fmmb_restore_defaults"), own);
    }
}
