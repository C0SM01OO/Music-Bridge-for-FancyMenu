package dev.musicbridge.fancymenu.integration;

import dev.musicbridge.fancymenu.integration.RealMenu.Size;
import dev.musicbridge.fancymenu.integration.RealWindow.Kind;
import dev.musicbridge.fancymenu.player.Area;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.InBedChatScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.CraftingMenu;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** With the real classes of the windows. The numbers are from the classes that draw what is around them. */
class WindowSurroundingsTest {

    private static final Size FULL_HD = new Size(480, 270, 4);

    private TestGame game;

    @BeforeEach
    void open() {
        this.game = new TestGame(new TitleScreen(), 480, 270, 4);
    }

    @AfterEach
    void close() {
        this.game.close();
    }

    private static List<Area> around(AbstractContainerScreen<?> screen) {
        return WindowSurroundings.of(screen, RealWindow.area(screen));
    }

    @Test
    void everyScreenIsRecognised() {
        assertEquals(OpenScreen.NONE, OpenScreen.of(null));
        assertEquals(OpenScreen.CHAT, OpenScreen.of(new ChatScreen("")));
        assertEquals(OpenScreen.CHAT, OpenScreen.of(new InBedChatScreen()));
        assertEquals(OpenScreen.OTHER, OpenScreen.of(new TitleScreen()));
        for (Kind kind : Kind.values()) {
            OpenScreen expected = switch (kind) {
                case INVENTORY, CREATIVE -> OpenScreen.INVENTORY;
                case CRAFTING -> OpenScreen.CRAFTING;
                case CHEST, LARGE_CHEST -> OpenScreen.CONTAINER;
            };
            assertEquals(expected, OpenScreen.of(RealWindow.open(kind, this.game, FULL_HD)), kind.toString());
        }
        // The crafting tables of other mods have their own screens, but usually the menu of the game.
        AbstractContainerScreen<?> other = RealWindow.open(Kind.CHEST, this.game, FULL_HD);
        TestGame.set(AbstractContainerScreen.class, other, "menu", TestGame.create(CraftingMenu.class));
        assertEquals(OpenScreen.CRAFTING, OpenScreen.of(other));
    }

    @ParameterizedTest
    @EnumSource(value = Kind.class, names = "CREATIVE", mode = EnumSource.Mode.EXCLUDE)
    void usuallyThereIsNothing(Kind kind) {
        RealWindow.drink(0);
        assertEquals(List.of(), around(RealWindow.open(kind, this.game, FULL_HD)));
    }

    @Test
    void theRecipeBookIsBesideTheWindow() {
        for (Kind kind : List.of(Kind.INVENTORY, Kind.CRAFTING)) {
            AbstractContainerScreen<?> screen = RealWindow.open(kind, this.game, FULL_HD, true);
            // RecipeBookComponent.render draws it at (480 - 147) / 2 - 86, and its tabs begin 30 units before it.
            Area book = new Area(80 - 30, 52, 80 + 147, 218);
            assertEquals(List.of(book), around(screen));
            assertEquals(new Area(229, 52, 405, 218), RealWindow.area(screen));

            // In a small window, the book is in front.
            RealWindow.resize(kind, screen, this.game, new Size(378, 240, 2), true);
            assertEquals(List.of(new Area(115 - 30, 37, 115 + 147, 203)), around(screen));
            assertEquals(101, RealWindow.area(screen).left());
        }
    }

    @Test
    void potionsAreOnTheRight() {
        RealWindow.drink(2);
        AbstractContainerScreen<?> screen = RealWindow.open(Kind.INVENTORY, this.game, FULL_HD);
        assertEquals(List.of(new Area(330, 52, 450, 218)), around(screen));
        RealWindow.resize(Kind.INVENTORY, screen, this.game, new Size(320, 240, 2), false);
        assertEquals(List.of(new Area(250, 37, 282, 203)), around(screen), "without their names");
        RealWindow.resize(Kind.INVENTORY, screen, this.game, new Size(240, 240, 2), false);
        assertEquals(List.of(), around(screen), "not enough space for them");
        assertEquals(List.of(), around(RealWindow.open(Kind.CHEST, this.game, FULL_HD)), "only at the inventory");
    }

    @Test
    void theCreativeModeHasTabsAboveAndBelow() {
        AbstractContainerScreen<?> screen = RealWindow.open(Kind.CREATIVE, this.game, FULL_HD);
        assertEquals(List.of(new Area(142, 35, 337, 67), new Area(142, 203, 337, 235)), around(screen));
    }

    @Test
    void theButtonsOfOtherModsCountAsWell() {
        AbstractContainerScreen<?> screen = RealWindow.open(Kind.CHEST, this.game, FULL_HD);
        Button button = Button.builder(Component.literal("sort"), pressed -> { }).bounds(330, 51, 20, 20).build();
        RealWindow.add(screen, button);
        assertEquals(List.of(new Area(330, 51, 350, 71)), around(screen));
        button.visible = false;
        assertEquals(List.of(), around(screen));
    }

    /** The window accepts clicks there, so the player must not take them away. */
    @Test
    void placesForItemsOutsideOfTheWindowCountAsWell() {
        AbstractContainerScreen<?> screen = RealWindow.open(Kind.CHEST, this.game, FULL_HD);
        RealWindow.addSlot(screen, 1, 1, true);
        RealWindow.addSlot(screen, 176 - 17, 168 - 17, true);
        RealWindow.addSlot(screen, 180, 20, false);
        assertEquals(List.of(), around(screen), "inside, or not in use");

        int[][] places = {{0, 20}, {20, 0}, {176 - 16, 20}, {20, 168 - 16}, {-22, 8}};
        for (int[] place : places) {
            RealWindow.addSlot(screen, place[0], place[1], true);
        }
        assertEquals(Arrays.stream(places).map(place -> Area.of(152 + place[0] - 1, 51 + place[1] - 1, 18, 18)).toList(),
                around(screen));
        assertEquals(new Area(152, 51, 328, 219), RealWindow.area(screen));
    }
}
