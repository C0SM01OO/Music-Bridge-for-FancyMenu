package dev.musicbridge.fancymenu.integration;

import de.keksuccino.fancymenu.customization.element.SerializedElement;
import de.keksuccino.fancymenu.util.properties.Property;
import de.keksuccino.fancymenu.util.properties.PropertyHolder;
import de.keksuccino.fancymenu.util.rendering.DrawableColor;
import dev.musicbridge.fancymenu.config.BridgeConfig;
import dev.musicbridge.fancymenu.player.CoverSide;
import dev.musicbridge.fancymenu.player.PlayerForm;
import dev.musicbridge.fancymenu.player.PlayerParts;
import dev.musicbridge.fancymenu.player.PlayerShape;
import dev.musicbridge.fancymenu.player.PlayerStyle;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

/** What can be changed about a player in the layout editor. FancyMenu saves all of it in the layout. */
final class PlayerOptions {

    private static final float MIN_LETTERS = 0.5F;
    private static final float MAX_LETTERS = 2;
    private static final String AVOID_BUTTONS = "avoid_buttons";
    private static final String STYLE = "style";
    /** How older versions have saved a background that nobody has changed. */
    private static final String OLD_BACKGROUND = "#00000080";

    private final PropertyHolder element;

    final Property<Variant> variant;
    final Property<Style> style;

    final Property.BooleanProperty showCover;
    final Property.BooleanProperty showTitle;
    final Property.BooleanProperty showArtist;
    final Property.BooleanProperty showAlbum;
    final Property.BooleanProperty showTime;
    final Property.BooleanProperty showProgress;
    final Property.BooleanProperty showButtons;
    final Property.BooleanProperty showOrnaments;

    final Property<Cover> cover;
    final Property.FloatProperty textSize;
    final Property.ColorProperty titleColor;
    final Property.ColorProperty textColor;
    final Property.ColorProperty barColor;
    final Property.ColorProperty background;

    final Property.BooleanProperty hideWithoutMusic;
    final Property.BooleanProperty avoidButtons;

    /** Everything except for the variant. */
    private final List<Property<?>> looks;

    /** Whether the version that has saved the layout knew these options. */
    private boolean knowsAvoiding = true;
    private boolean knowsStyles = true;

    /** The arrangements one can choose. The smaller ones only appear when there is not enough space. */
    enum Variant {
        BAR(PlayerShape.BAR), CARD(PlayerShape.CARD);

        private final PlayerShape shape;

        Variant(PlayerShape shape) {
            this.shape = shape;
        }
    }

    enum Style {
        /** The one from the settings of the mod. */
        SETTINGS, NORMAL, CHRISTMAS;

        PlayerStyle in(BridgeConfig config) {
            return this == SETTINGS ? config.look().style() : PlayerStyle.valueOf(name());
        }
    }

    enum Cover {
        /** Where it is best for the variant. */
        AUTOMATIC, LEFT, RIGHT, TOP;

        CoverSide in(Variant variant) {
            CoverSide usual = variant == Variant.CARD ? CoverSide.TOP : CoverSide.LEFT;
            return this == AUTOMATIC ? usual : CoverSide.valueOf(name());
        }
    }

    PlayerOptions(PropertyHolder element) {
        this.element = element;
        this.variant = choice("variant", Variant.BAR);
        this.style = choice(STYLE, Style.SETTINGS);
        this.showCover = flag("show_cover", true);
        this.showTitle = flag("show_title", true);
        this.showArtist = flag("show_artist", true);
        this.showAlbum = flag("show_album", false);
        this.showTime = flag("show_time", true);
        this.showProgress = flag("show_progress", true);
        this.showButtons = flag("show_buttons", true);
        this.showOrnaments = flag("show_ornaments", true);
        this.cover = choice("cover_side", Cover.AUTOMATIC);
        this.textSize = element.putProperty(Property.floatProperty("text_size", 1,
                MusicPlayerElement.TEXTS + "text_size",
                Property.NumericInputBehavior.<Float>builder().rangeInput(MIN_LETTERS, MAX_LETTERS).build()));
        this.titleColor = color("title_color");
        this.textColor = color("text_color");
        this.barColor = color("bar_color");
        this.background = color("background");
        this.hideWithoutMusic = flag("hide_without_music", false);
        this.avoidButtons = flag(AVOID_BUTTONS, false);
        this.looks = List.of(this.style, this.showCover, this.showTitle, this.showArtist, this.showAlbum, this.showTime,
                this.showProgress, this.showButtons, this.showOrnaments, this.cover, this.textSize, this.titleColor,
                this.textColor, this.barColor, this.background, this.hideWithoutMusic, this.avoidButtons);
    }

    private Property.BooleanProperty flag(String name, boolean value) {
        return this.element.putProperty(Property.booleanProperty(name, value, MusicPlayerElement.TEXTS + name));
    }

    private <E extends Enum<E>> Property<E> choice(String name, E value) {
        String text = MusicPlayerElement.TEXTS + name;
        return this.element.putProperty(Property.enumProperty(name, value, text,
                chosen -> text + "." + chosen.name().toLowerCase(Locale.ROOT)));
    }

    /** Without a value, the colour comes from the style. */
    private Property.ColorProperty color(String name) {
        return this.element.putProperty(Property.hexColorProperty(name, "", true, MusicPlayerElement.TEXTS + name));
    }

    // --- layouts of older versions ---

    void readVersion(SerializedElement saved) {
        this.knowsAvoiding = saved.getValue(AVOID_BUTTONS) != null;
        this.knowsStyles = saved.getValue(STYLE) != null;
    }

    /** Players in layouts of the user stay as they are. The others are controlled by the settings of the mod. */
    void update(boolean isOwnLayout) {
        if (!this.knowsAvoiding && isOwnLayout) {
            this.avoidButtons.set(true);
        }
        if (!this.knowsStyles) {
            if (!isOwnLayout) {
                this.style.set(Style.NORMAL);
            }
            if (OLD_BACKGROUND.equalsIgnoreCase(this.background.get())) {
                this.background.resetToDefault();
            }
        }
        this.knowsAvoiding = true;
        this.knowsStyles = true;
    }

    /** The variant stays, because it is more than only a look. */
    void restoreDefaults(boolean isOwnLayout) {
        this.looks.forEach(Property::resetToDefault);
        this.avoidButtons.set(isOwnLayout);
    }

    // --- what they mean ---

    /** @param withOrnaments whether a card gets space for them */
    PlayerForm form(boolean withOrnaments) {
        Variant chosen = or(this.variant.get(), Variant.BAR);
        PlayerParts parts = new PlayerParts(this.showCover.getBoolean(), this.showTitle.getBoolean(),
                this.showArtist.getBoolean(), this.showAlbum.getBoolean(), this.showTime.getBoolean(),
                this.showProgress.getBoolean(), this.showButtons.getBoolean());
        // This way round, because a layout can also contain "NaN".
        float letters = this.textSize.getFloat();
        letters = letters > MIN_LETTERS ? Math.min(MAX_LETTERS, letters) : MIN_LETTERS;
        CoverSide coverSide = or(this.cover.get(), Cover.AUTOMATIC).in(chosen);
        return PlayerForm.of(chosen.shape, coverSide, parts, withOrnaments, letters);
    }

    PlayerView.Look look(BridgeConfig config, float opacity) {
        PlayerStyle used = or(this.style.get(), Style.SETTINGS).in(config);
        BridgeConfig.Look look = config.look();
        return new PlayerView.Look(used.colors().with(own(this.background), own(this.titleColor), own(this.textColor),
                own(this.barColor)), this.showOrnaments.getBoolean() ? used.ornaments() : Optional.empty(),
                look.animations(), look.animations() && look.twinkle(), opacity);
    }

    /** Null if the user has not chosen a colour, or something that is none. */
    private static Integer own(Property.ColorProperty color) {
        return color.getHex().isBlank() || color.getDrawable() == DrawableColor.EMPTY ? null
                : color.getDrawable().getColorInt();
    }

    private static <T> T or(T value, T otherwise) {
        return value == null ? otherwise : value;
    }
}
