package dev.musicbridge.fancymenu.integration;

import de.keksuccino.fancymenu.customization.element.AbstractElement;
import de.keksuccino.fancymenu.customization.element.ElementBuilder;
import de.keksuccino.fancymenu.customization.layout.Layout;
import dev.musicbridge.fancymenu.config.BridgeConfig;
import dev.musicbridge.fancymenu.model.MusicState;
import dev.musicbridge.fancymenu.model.PlayerControls;
import dev.musicbridge.fancymenu.player.Area;
import dev.musicbridge.fancymenu.player.FreeSpace;
import dev.musicbridge.fancymenu.player.PixelIcon;
import dev.musicbridge.fancymenu.player.PlayerForm;
import dev.musicbridge.fancymenu.player.PlayerPainter;
import dev.musicbridge.fancymenu.player.PlayerPlan;
import dev.musicbridge.fancymenu.player.Units;
import dev.musicbridge.fancymenu.service.MusicService;
import dev.musicbridge.fancymenu.smtc.PlayerAction;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ComponentPath;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.navigation.FocusNavigationEvent;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * A complete music player for layouts: cover, title, artist, time, progress and buttons.
 *
 * <p>It is drawn in units. Their number from top to bottom only depends on the {@link PlayerForm}, so everything grows
 * with the height of the element.
 */
final class MusicPlayerElement extends AbstractElement {

    static final String TEXTS = "fmmusicbridge.element.";

    final PlayerOptions options = new PlayerOptions(this);

    private final MusicService music;
    private final Supplier<BridgeConfig> config;
    private final CoverTextures covers;
    private final PlayerView view;
    private final Seeking seeking;
    private final List<ActionButton> buttons = List.of(
            new ActionButton("previous_track", PlayerAction.PREVIOUS, PlayerControls::previous,
                    () -> PixelIcon.PREVIOUS),
            new ActionButton("play_pause", PlayerAction.PLAY_PAUSE, PlayerControls::playPause,
                    () -> this.state.isPlaying() ? PixelIcon.PAUSE : PixelIcon.PLAY),
            new ActionButton("next_track", PlayerAction.NEXT, PlayerControls::next, () -> PixelIcon.NEXT));
    private final SeekBar seekBar = new SeekBar();
    private final List<AbstractWidget> controls =
            List.of(this.buttons.get(0), this.buttons.get(1), this.buttons.get(2), this.seekBar);

    /** Belongs to the current frame. */
    private MusicState state;

    MusicPlayerElement(ElementBuilder<?, ?> builder, MusicService music, Supplier<BridgeConfig> config,
                       CoverTextures covers) {
        super(builder);
        this.music = music;
        this.config = config;
        this.covers = covers;
        this.view = new PlayerView(music, config, covers);
        this.seeking = new Seeking(music);
        this.allowDepthTestManipulation = true;
        // The places one can click would not turn with it.
        setSupportsRotation(false);
        setSupportsTilting(false);
        useNaturalSize();
    }

    // --- in the layout ---

    /** FancyMenu calls this after it has read the options. */
    @Override
    public void setParentLayout(Layout layout) {
        super.setParentLayout(layout);
        if (layout != null) {
            this.options.update(MusicPlayerLayouts.isOwn(layout));
        }
    }

    void restoreDefaults() {
        this.options.restoreDefaults(getParentLayout() != null && MusicPlayerLayouts.isOwn(getParentLayout()));
        useNaturalSize();
    }

    /** A different arrangement also needs a different size. */
    void use(PlayerOptions.Variant variant) {
        if (this.options.variant.get() != variant) {
            this.options.variant.set(variant);
            useNaturalSize();
        }
    }

    /** A unit is as large as a pixel of Minecraft's own buttons then. There is always space for ornaments. */
    private void useNaturalSize() {
        PlayerForm form = this.options.form(true);
        this.baseWidth = form.shape().width();
        this.baseHeight = form.rows();
    }

    @Override
    public boolean shouldRender() {
        boolean hidden = this.options.hideWithoutMusic.getBoolean() && !isEditor()
                && this.music.state().sessionId().isEmpty();
        return !hidden && super.shouldRender();
    }

    /** The screen passes clicks and keys on to them. The layout editor does not. */
    @Override
    public List<GuiEventListener> getWidgetsToRegister() {
        return List.copyOf(this.controls);
    }

    @Override
    public void onDestroyElement() {
        super.onDestroyElement();
        this.covers.removeAll();
    }

    /**
     * Comes with every frame. {@link #render} follows only if the element is visible, and must not find its own
     * controls when it looks for buttons.
     */
    @Override
    public void renderTick_Head() {
        super.renderTick_Head();
        this.controls.forEach(control -> control.visible = false);
    }

    /** At the end, so that whatever this player has drawn counts as used. */
    @Override
    public void renderTick_Tail() {
        super.renderTick_Tail();
        this.covers.removeUnused();
    }

    // --- drawing ---

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        Area wanted = Area.of(getAbsoluteX(), getAbsoluteY(), getAbsoluteWidth(), getAbsoluteHeight());
        if (wanted.isEmpty() || PlayerPainter.isInvisible(this.opacity)) {
            return;
        }
        this.state = this.music.state();
        PlayerView.Look look = this.options.look(this.config.get(), this.opacity);
        place(wanted, this.options.form(look.ornaments().isPresent())).ifPresent(place -> {
            PlayerView.Frame frame = this.view.next(this.state, this.seeking.position(this.state), place.form(),
                    place.area(), look);
            placeControls(frame.plan(), frame.units());
            // They only look where the mouse is. Everything is drawn together afterwards.
            this.controls.forEach(control -> control.render(graphics, mouseX, mouseY, partialTick));
            frame.draw(graphics, this.buttons.stream().map(ActionButton::look).toList(),
                    this.seekBar.look());
        });
    }

    /** Where the player is, which is not always where it should be. Empty if there is no space for it. */
    private Optional<FreeSpace.Place> place(Area wanted, PlayerForm form) {
        Screen screen = Minecraft.getInstance().screen;
        if (!this.options.avoidButtons.getBoolean() || isEditor() || screen == null) {
            return Optional.of(new FreeSpace.Place(form, wanted));
        }
        return FreeSpace.find(form, wanted, Area.of(0, 0, screen.width, screen.height), MenuWidgets.of(screen));
    }

    // --- controls ---

    private void placeControls(PlayerPlan plan, Units units) {
        for (int i = 0; i < plan.buttons().size(); i++) {
            ActionButton button = this.buttons.get(i);
            button.active = button.possible.test(this.state.controls());
            place(button, plan.buttons().get(i), units);
        }
        if (plan.bar() != null) {
            this.seekBar.allow(this.state.controls());
            Area bar = plan.bar();
            place(this.seekBar, new Area(bar.left(), bar.top() - Seeking.BAR_MARGIN, bar.right(),
                    bar.bottom() + Seeking.BAR_MARGIN), units);
        }
    }

    private static void place(AbstractWidget control, Area area, Units units) {
        control.visible = true;
        control.setX(Math.round(units.x(area.left())));
        control.setY(Math.round(units.y(area.top())));
        control.setWidth(Math.round(area.width() * units.size()));
        control.setHeight(Math.round(area.height() * units.size()));
    }

    private final class ActionButton extends AbstractButton {

        private final PlayerAction action;
        private final Predicate<PlayerControls> possible;
        private final Supplier<PixelIcon> icon;
        private final CommandLog log;

        ActionButton(String name, PlayerAction action, Predicate<PlayerControls> possible, Supplier<PixelIcon> icon) {
            super(0, 0, 0, 0, Component.translatable("fmmusicbridge.actions." + name));
            this.action = action;
            this.possible = possible;
            this.icon = icon;
            this.log = new CommandLog("fmmb_" + name);
            // The tab key comes to the buttons of the menu first.
            setTabOrderGroup(1);
        }

        /** Minecraft leaves the focus on a button after a click. That is only helpful for the keyboard. */
        PlayerView.Button look() {
            return new PlayerView.Button(this.icon.get(), this.active, isHovered()
                    || isFocused() && Minecraft.getInstance().getLastInputType().isKeyboard());
        }

        @Override
        public void onPress() {
            this.log.follow(MusicPlayerElement.this.music.control(this.action));
        }

        @Override
        protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {
            defaultButtonNarrationText(output);
        }
    }

    /** Shows the progress. A click or dragging the mouse jumps to another position. */
    private final class SeekBar extends AbstractWidget {

        SeekBar() {
            super(0, 0, 0, 0, Component.translatable("fmmusicbridge.actions.seek"));
        }

        /** Some apps do not let anybody else change the position. */
        void allow(PlayerControls controls) {
            this.active = controls.seek();
            if (!Seeking.isRefused(controls)) {
                setTooltip(null);
            } else if (getTooltip() == null) {
                setTooltip(Tooltip.create(Component.translatable(Seeking.LOCKED)));
            }
        }

        PlayerView.BarLook look() {
            return !this.active ? PlayerView.BarLook.LOCKED
                    : isHovered() ? PlayerView.BarLook.MARKED : PlayerView.BarLook.PLAIN;
        }

        @Override
        public void onClick(double mouseX, double mouseY) {
            MusicPlayerElement.this.seeking.press(MusicPlayerElement.this.state, share(mouseX));
        }

        @Override
        protected void onDrag(double mouseX, double mouseY, double dragX, double dragY) {
            MusicPlayerElement.this.seeking.drag(MusicPlayerElement.this.state, share(mouseX));
        }

        private double share(double mouseX) {
            return (mouseX - getX()) / getWidth();
        }

        @Override
        protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        }

        /** The keyboard could not do anything here. */
        @Override
        public ComponentPath nextFocusPath(FocusNavigationEvent event) {
            return null;
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {
            defaultButtonNarrationText(output);
        }
    }
}
