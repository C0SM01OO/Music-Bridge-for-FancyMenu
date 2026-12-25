package dev.musicbridge.fancymenu.integration;

import dev.musicbridge.fancymenu.integration.RealMenu.Size;
import dev.musicbridge.fancymenu.player.Area;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.gui.screens.inventory.CraftingScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.NonNullList;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.Slot;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;

/**
 * The windows of the game at the place where the game puts them, but without items. Their constructors would need a world
 * and a player.
 */
public final class RealWindow {

    /** With the size it has in the game. */
    public enum Kind {
        INVENTORY(InventoryScreen.class, InventoryMenu.class, 176, 166),
        CREATIVE(CreativeModeInventoryScreen.class, CreativeModeInventoryScreen.ItemPickerMenu.class, 195, 136),
        CRAFTING(CraftingScreen.class, CraftingMenu.class, 176, 166),
        CHEST(ContainerScreen.class, ChestMenu.class, 176, 168),
        LARGE_CHEST(ContainerScreen.class, ChestMenu.class, 176, 222);

        final Class<? extends AbstractContainerScreen<?>> screen;
        final Class<? extends AbstractContainerMenu> menu;
        final int width;
        final int height;

        @SuppressWarnings("unchecked")
        Kind(Class<?> screen, Class<? extends AbstractContainerMenu> menu, int width, int height) {
            this.screen = (Class<? extends AbstractContainerScreen<?>>) screen;
            this.menu = menu;
            this.width = width;
            this.height = height;
        }

        boolean hasBook() {
            return this == INVENTORY || this == CRAFTING;
        }
    }

    static {
        TestGame.loadRegistries();
    }

    private RealWindow() {
    }

    public static AbstractContainerScreen<?> open(Kind kind, TestGame game, Size size) {
        return open(kind, game, size, false);
    }

    /** @param book whether the recipe book is open. The game decides where the window is then. */
    public static AbstractContainerScreen<?> open(Kind kind, TestGame game, Size size, boolean book) {
        AbstractContainerScreen<?> screen = TestGame.create(kind.screen);
        for (String list : new String[] {"children", "renderables", "narratables"}) {
            set(Screen.class, screen, list, new ArrayList<>());
        }
        set(Screen.class, screen, "minecraft", Minecraft.getInstance());
        set(Screen.class, screen, "font", new GameFont());
        AbstractContainerMenu menu = TestGame.create(kind.menu);
        set(AbstractContainerMenu.class, menu, "slots", NonNullList.create());
        set(AbstractContainerScreen.class, screen, "menu", menu);
        set(AbstractContainerScreen.class, screen, "imageWidth", kind.width);
        set(AbstractContainerScreen.class, screen, "imageHeight", kind.height);
        if (kind.hasBook()) {
            set(kind.screen, screen, "recipeBookComponent", TestGame.create(RecipeBookComponent.class));
        }
        Minecraft.getInstance().screen = screen;
        resize(kind, screen, game, size, book);
        return screen;
    }

    /** Like the game after another window size, another scale or a click on the book. */
    static void resize(Kind kind, AbstractContainerScreen<?> screen, TestGame game, Size size, boolean book) {
        game.resize(size.width(), size.height(), size.guiScale());
        int left = (size.width() - kind.width) / 2;
        if (kind.hasBook()) {
            RecipeBookComponent component = (RecipeBookComponent) get(kind.screen, screen, "recipeBookComponent");
            set(RecipeBookComponent.class, component, "visible", book);
            set(RecipeBookComponent.class, component, "widthTooNarrow", size.width() < 379);
            left = component.updateScreenPosition(size.width(), kind.width);
        }
        set(AbstractContainerScreen.class, screen, "leftPos", left);
        set(AbstractContainerScreen.class, screen, "topPos", (size.height() - kind.height) / 2);
    }

    static Area area(AbstractContainerScreen<?> screen) {
        return Area.of(screen.getGuiLeft(), screen.getGuiTop(), screen.getXSize(), screen.getYSize());
    }

    static void add(AbstractContainerScreen<?> screen, AbstractWidget widget) {
        RealMenu.add(screen, widget);
    }

    /** @param x of the item, relative to the window */
    static void addSlot(AbstractContainerScreen<?> screen, int x, int y, boolean isActive) {
        screen.getMenu().slots.add(new Slot(null, 0, x, y) {
            @Override
            public boolean isActive() {
                return isActive;
            }
        });
    }

    /** The player of the game drank so many potions. */
    static void drink(int potions) {
        LocalPlayer player = TestGame.create(LocalPlayer.class);
        Map<MobEffect, MobEffectInstance> effects = new HashMap<>();
        for (int i = 0; i < potions; i++) {
            effects.put(TestGame.create(MobEffect.class), TestGame.create(MobEffectInstance.class));
        }
        set(LivingEntity.class, player, "activeEffects", effects);
        Minecraft.getInstance().player = player;
    }

    private static Object get(Class<?> type, Object object, String name) {
        try {
            return field(type, name).get(object);
        } catch (IllegalAccessException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private static void set(Class<?> type, Object object, String name, Object value) {
        try {
            field(type, name).set(object, value);
        } catch (IllegalAccessException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private static Field field(Class<?> type, String name) {
        try {
            Field field = type.getDeclaredField(name);
            field.setAccessible(true);
            return field;
        } catch (NoSuchFieldException exception) {
            throw new IllegalStateException(exception);
        }
    }
}
