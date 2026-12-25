package dev.musicbridge.fancymenu.screen;

import dev.musicbridge.fancymenu.FancyMenuMusicBridge;
import dev.musicbridge.fancymenu.config.BridgeConfig;
import dev.musicbridge.fancymenu.config.BridgeConfigManager;
import dev.musicbridge.fancymenu.config.HudCorner;
import dev.musicbridge.fancymenu.config.HudMode;
import dev.musicbridge.fancymenu.config.SourceMode;
import dev.musicbridge.fancymenu.config.WindowPlace;
import dev.musicbridge.fancymenu.integration.MusicPlayerLayouts;
import dev.musicbridge.fancymenu.integration.MusicPlayerLayouts.Menu;
import dev.musicbridge.fancymenu.integration.MusicPlayerLayouts.Place;
import dev.musicbridge.fancymenu.model.MusicSource;
import dev.musicbridge.fancymenu.player.PlayerStyle;
import dev.musicbridge.fancymenu.service.MusicService;
import dev.musicbridge.fancymenu.validation.IntRange;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.network.chat.MutableComponent;
import net.minecraftforge.client.ConfigScreenHandler.ConfigScreenFactory;
import net.minecraftforge.fml.ModLoadingContext;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.Executor;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;
import java.util.function.Supplier;
import java.util.stream.Stream;

/**
 * Shows whether the connection to the players works, puts the music player into menus and changes the settings most
 * people need. What almost everybody wants to change is at the top. All others are only in the config file.
 */
public class SettingsScreen extends Screen {

    private static final int LIST_TOP = 46;
    /** From the lower edge of the screen. */
    private static final int LIST_BOTTOM = 50;
    private static final int TEXT_BORDER = 10;
    private static final int WHITE = 0xFFFFFF;
    private static final int GRAY = 0xA0A0A0;
    private static final int RED = 0xFF5555;
    /** Every order there is. */
    private static final List<List<MusicSource>> ORDERS = Stream.of(MusicSource.values())
            .flatMap(first -> Stream.of(MusicSource.values()).filter(second -> second != first)
                    .map(second -> Stream.concat(Stream.of(first, second), Stream.of(MusicSource.values())).distinct()
                            .toList())).toList();

    private final Screen parent;
    private final MusicService music;
    private final BridgeConfigManager config;
    private final SettingsDraft draft;
    private final PlaceDraft places;
    private final Executor disk;
    private final Executor game;
    /** What the widgets of {@link #onlyIf} depend on. */
    private final Map<AbstractWidget, BooleanSupplier> conditions = new HashMap<>();
    /** Null before the first {@link #init}. */
    private SettingsList list;
    private boolean saving;
    private boolean saveProblem;

    /**
     * @param disk runs what has to wait for the disk
     * @param game runs tasks on the thread of the game
     */
    SettingsScreen(Screen parent, MusicService music, BridgeConfigManager config, MusicPlayerLayouts layouts,
                   Executor disk, Executor game) {
        super(text("title"));
        this.parent = parent;
        this.music = music;
        this.config = config;
        this.draft = new SettingsDraft(config.current());
        this.places = new PlaceDraft(layouts);
        this.disk = disk;
        this.game = game;
    }

    /** Opens the screen with the button "Config" in Forge's list of mods. */
    public static void register(ModLoadingContext context, MusicService music, BridgeConfigManager config,
                                Supplier<MusicPlayerLayouts> layouts) {
        context.registerExtensionPoint(ConfigScreenFactory.class, () -> new ConfigScreenFactory((minecraft, parent) ->
                new SettingsScreen(parent, music, config, layouts.get(), Util.ioPool(), minecraft)));
    }

    static MutableComponent text(String key, Object... values) {
        return Component.translatable("fmmusicbridge.settings." + key, values);
    }

    /** Called again whenever the size of the window changes. */
    @Override
    protected void init() {
        this.conditions.clear();
        double scrolled = this.list == null ? 0 : this.list.getScrollAmount();
        this.list = new SettingsList(this.minecraft, this.width, this.height, LIST_TOP, this.height - LIST_BOTTOM);
        addMenus();
        addGame();
        addMusic();
        addTechnical();
        this.list.setScrollAmount(scrolled);
        this.list.placeRows();
        addWidget(this.list);

        int left = this.width / 2 - SettingsList.WIDTH / 2;
        int top = this.height - SettingsList.BUTTON_HEIGHT - 8;
        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, button -> save())
                .bounds(left, top, SettingsList.BUTTON_WIDTH, SettingsList.BUTTON_HEIGHT).build());
        addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, button -> onClose())
                .bounds(left + SettingsList.WIDTH - SettingsList.BUTTON_WIDTH, top, SettingsList.BUTTON_WIDTH,
                        SettingsList.BUTTON_HEIGHT).build());
    }

    private void addMenus() {
        SettingsDraft settings = this.draft;
        this.list.addHeading(text("menus"));
        this.list.addRow(place("main_menu", Menu.MAIN), place("pause_menu", Menu.PAUSE));
        this.list.addRow(choice("style", PlayerStyle.values(), settings.style, value -> settings.style = value),
                flag("covers", settings.covers, value -> settings.covers = value));
        this.list.addRow(flag("animations", settings.animations, value -> settings.animations = value),
                onlyIf(() -> settings.animations,
                        flag("twinkle", settings.twinkle, value -> settings.twinkle = value)));
    }

    private void addGame() {
        SettingsDraft settings = this.draft;
        BooleanSupplier isOn = () -> settings.hudEnabled;
        this.list.addHeading(text("hud"));
        this.list.addRow(flag("hud_enabled", settings.hudEnabled, value -> settings.hudEnabled = value),
                onlyIf(isOn, choice("hud_mode", HudMode.values(), settings.hudMode,
                        value -> settings.hudMode = value)));
        this.list.addRow(onlyIf(isOn, button("hud_corner", CycleButton.<HudCorner>builder(
                                corner -> text("place." + name(corner))).withValues(HudCorner.values())
                        .withInitialValue(settings.hudCorner), value -> settings.hudCorner = value)),
                onlyIf(() -> settings.hudEnabled && settings.hudMode == HudMode.AFTER_TRACK_CHANGE,
                        slider("hud_seconds", BridgeConfig.Hud.SECONDS, 1, settings.hudSeconds,
                                number -> text("hud_seconds.value", number), value -> settings.hudSeconds = value)));
        this.list.addRow(onlyIf(isOn, slider("hud_offset_x", BridgeConfig.Hud.OFFSET, 2, settings.hudOffsetX,
                        SettingsScreen::plain, value -> settings.hudOffsetX = value)),
                onlyIf(isOn, slider("hud_offset_y", BridgeConfig.Hud.OFFSET, 2, settings.hudOffsetY,
                        SettingsScreen::plain, value -> settings.hudOffsetY = value)));
        this.list.addRow(onlyIf(isOn, slider("hud_scale", BridgeConfig.Hud.SCALE_PERCENT, 25,
                        settings.hudScalePercent, SettingsScreen::percent, value -> settings.hudScalePercent = value)),
                onlyIf(isOn, slider("hud_opacity", BridgeConfig.Hud.OPACITY_PERCENT, 5, settings.hudOpacityPercent,
                        SettingsScreen::percent, value -> settings.hudOpacityPercent = value)));

        this.list.addHeading(text("screens"));
        this.list.addRow(onlyIf(isOn, flag("in_chat", settings.inChat, value -> settings.inChat = value)),
                onlyIf(isOn, flag("in_inventory", settings.inInventory, value -> settings.inInventory = value)));
        this.list.addRow(onlyIf(isOn, flag("in_crafting", settings.inCrafting, value -> settings.inCrafting = value)),
                onlyIf(isOn, flag("in_containers", settings.inContainers, value -> settings.inContainers = value)));
        this.list.addWideRow(onlyIf(() -> settings.hudEnabled && settings.isInAnyWindow(),
                choice("window_place", WindowPlace.values(), settings.windowPlace,
                        value -> settings.windowPlace = value)));
    }

    private void addMusic() {
        SettingsDraft settings = this.draft;
        BooleanSupplier hasChoice = () -> settings.player.isEmpty() || !settings.onlyThisPlayer;
        this.list.addHeading(text("music"));
        this.list.addWideRow(onlyIf(hasChoice, choice("source_mode", SourceMode.values(), settings.sourceMode,
                value -> settings.sourceMode = value)));
        this.list.addWideRow(onlyIf(hasChoice, button("source_order", CycleButton.<List<MusicSource>>builder(
                        order -> ComponentUtils.formatList(order, Component.literal(", "), StatusTexts::name)).withValues(ORDERS)
                .withInitialValue(settings.order), value -> settings.order = value)));

        List<Optional<MusicSource>> players = new ArrayList<>(List.of(Optional.empty()));
        for (MusicSource source : MusicSource.values()) {
            players.add(Optional.of(source));
        }
        CycleButton.Builder<Optional<MusicSource>> names = CycleButton.builder(
                player -> player.map(StatusTexts::name).orElseGet(() -> text("player.any")));
        this.list.addRow(button("player", names.withValues(players).withInitialValue(settings.player),
                        value -> settings.player = value),
                onlyIf(() -> settings.player.isPresent(), flag("only_player", settings.onlyThisPlayer,
                        value -> settings.onlyThisPlayer = value)));
        // These two are no settings and have an effect at once.
        this.list.addRow(button("next_player", this.music::selectNext), button("refresh", this.music::refresh));
    }

    private void addTechnical() {
        SettingsDraft settings = this.draft;
        this.list.addHeading(text("technical"));
        this.list.addWideRow(flag("enabled", settings.enabled, value -> settings.enabled = value));
        this.list.addRow(flag("keep_last_track", settings.keepLastTrack, value -> settings.keepLastTrack = value),
                flag("split_album", settings.splitArtistAlbum, value -> settings.splitArtistAlbum = value));
        this.list.addRow(flag("smooth_position", settings.smoothPosition, value -> settings.smoothPosition = value),
                flag("detailed_log", settings.detailedLog, value -> settings.detailedLog = value));
    }

    SettingsList list() {
        return this.list;
    }

    private CycleButton<Place> place(String name, Menu menu) {
        List<Place> choices = this.places.choices(menu);
        CycleButton<Place> button = CycleButton.<Place>builder(
                        place -> place == Place.OFF ? CommonComponents.OPTION_OFF : text(key(place)))
                .withValues(choices).withInitialValue(this.places.get(menu))
                .withTooltip(place -> tooltip(place == Place.USER_LAYOUT ? key(place) : name))
                .create(0, 0, SettingsList.BUTTON_WIDTH, SettingsList.BUTTON_HEIGHT, text(name),
                        (pressed, place) -> this.places.set(menu, place));
        button.active = choices.size() > 1;
        return button;
    }

    private static String key(Place place) {
        return "place." + name(place);
    }

    /** A widget that has no effect without another setting. It cannot be used until that one is right. */
    private <W extends AbstractWidget> W onlyIf(BooleanSupplier condition, W widget) {
        widget.active = condition.getAsBoolean();
        this.conditions.put(widget, condition);
        return widget;
    }

    private CycleButton<Boolean> flag(String name, boolean value, Consumer<Boolean> change) {
        return button(name, CycleButton.onOffBuilder(value), change);
    }

    /** The texts are below the name of the setting. */
    private <E extends Enum<E>> CycleButton<E> choice(String name, E[] values, E value, Consumer<E> change) {
        return button(name, CycleButton.<E>builder(shown -> text(name + "." + name(shown))).withValues(values)
                .withInitialValue(value), change);
    }

    private <T> CycleButton<T> button(String name, CycleButton.Builder<T> values, Consumer<T> change) {
        return values.withTooltip(value -> tooltip(name)).create(0, 0, SettingsList.BUTTON_WIDTH,
                SettingsList.BUTTON_HEIGHT, text(name), (button, value) -> {
                    change.accept(value);
                    this.conditions.forEach((widget, condition) -> widget.active = condition.getAsBoolean());
                });
    }

    private static String name(Enum<?> value) {
        return value.name().toLowerCase(Locale.ROOT);
    }

    private static NumberSlider slider(String name, IntRange range, int step, int value, IntFunction<Component> format,
                                       IntConsumer change) {
        NumberSlider slider = new NumberSlider(text(name), range, step, value, format, change);
        slider.setTooltip(tooltip(name));
        return slider;
    }

    private static Component plain(int number) {
        return Component.literal(String.valueOf(number));
    }

    private static Component percent(int number) {
        return text("percent", number);
    }

    private static Button button(String name, Runnable action) {
        return Button.builder(text(name), button -> action.run()).width(SettingsList.BUTTON_WIDTH)
                .tooltip(tooltip(name)).build();
    }

    private static Tooltip tooltip(String name) {
        return Tooltip.create(text(name + ".tooltip"));
    }

    /**
     * The game does not wait until the file is written. The screen closes afterwards. Only FancyMenu saves its small
     * layouts at once.
     */
    private void save() {
        if (this.saving) {
            return;
        }
        this.saving = true;
        this.places.save(this.width);
        // The buttons still work in the meantime, so the other thread gets a copy.
        SettingsDraft chosen = new SettingsDraft(this.draft.applyTo(this.config.current()));
        this.disk.execute(() -> {
            boolean success = this.config.save(chosen::applyTo);
            this.game.execute(() -> saved(success));
        });
    }

    private void saved(boolean success) {
        this.saving = false;
        this.saveProblem = !success;
        if (success && !this.places.hasFailed() && isShown()) {
            onClose();
        }
    }

    /** Whoever has left the screen in the meantime stays where they are. */
    boolean isShown() {
        return Objects.requireNonNull(this.minecraft).screen == this;
    }

    @Override
    public void onClose() {
        Objects.requireNonNull(this.minecraft).setScreen(this.parent);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics);
        this.list.render(graphics, mouseX, mouseY, partialTick);
        // The list also fills the space above and below it.
        drawTexts(graphics);
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    void drawTexts(GuiGraphics graphics) {
        drawLine(graphics, this.title, 8, WHITE);
        drawLine(graphics, StatusTexts.player(this.music.state()), 22, GRAY);
        boolean isEnabled = this.config.current().behavior().enabled();
        drawLine(graphics, StatusTexts.connection(isEnabled, this.music.helperStatus()), 33, GRAY);
        drawLine(graphics, footer(), this.height - 44, this.saveProblem || this.places.hasFailed() ? RED : GRAY);
    }

    Component footer() {
        return this.saveProblem ? text("not_saved") : this.places.hasFailed() ? text("not_placed")
                : text("file", "config/" + FancyMenuMusicBridge.CONFIG_FILE);
    }

    /** Titles can be longer than the screen is wide. */
    private void drawLine(GuiGraphics graphics, Component line, int y, int color) {
        int space = this.width - 2 * TEXT_BORDER;
        String shown = line.getString();
        if (this.font.width(shown) > space) {
            shown = this.font.plainSubstrByWidth(shown, space - this.font.width("...")) + "...";
        }
        graphics.drawCenteredString(this.font, shown, this.width / 2, y, color);
    }
}
