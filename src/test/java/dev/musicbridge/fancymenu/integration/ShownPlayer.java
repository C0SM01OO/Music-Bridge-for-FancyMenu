package dev.musicbridge.fancymenu.integration;

import de.keksuccino.fancymenu.customization.element.AbstractElement;
import de.keksuccino.fancymenu.customization.element.anchor.ElementAnchorPoint;
import de.keksuccino.fancymenu.customization.element.anchor.ElementAnchorPoints;
import dev.musicbridge.fancymenu.config.BridgeConfig;
import dev.musicbridge.fancymenu.service.MusicService;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** The music player as part of a menu. Needs a {@link TestGame}, but no window: only the commands for OpenGL are left out. */
public final class ShownPlayer {

    public final MusicPlayerElement element;
    /** What the last frame has sent to the graphics card. */
    public int commands;

    public ShownPlayer(MusicService music, Supplier<BridgeConfig> config) {
        this(builder(music, config).buildDefaultInstance());
        at(ElementAnchorPoints.TOP_LEFT, 0, 0, 220, 26);
    }

    /** @param element with the options and the position it has in a layout */
    ShownPlayer(AbstractElement element) {
        this.element = (MusicPlayerElement) element;
        try {
            Field depthTest = AbstractElement.class.getDeclaredField("allowDepthTestManipulation");
            depthTest.setAccessible(true);
            if (!depthTest.getBoolean(this.element)) {
                throw new AssertionError("other elements could hide parts of the player");
            }
            depthTest.set(this.element, false);
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException(exception);
        }
    }

    static MusicPlayerElementBuilder builder(MusicService music, Supplier<BridgeConfig> config) {
        return new MusicPlayerElementBuilder(music, config, covers());
    }

    /** Works without a window. */
    static CoverTextures covers() {
        return new CoverTextures() {
            @Override
            void blend(boolean enabled) {
            }
        };
    }

    public ShownPlayer at(ElementAnchorPoint anchor, int x, int y, int width, int height) {
        // FancyMenu would keep a distance to the edges of the screen.
        this.element.stayOnScreen = false;
        this.element.anchorPoint = anchor;
        this.element.posOffsetX = x;
        this.element.posOffsetY = y;
        this.element.baseWidth = width;
        this.element.baseHeight = height;
        return this;
    }

    /** One frame of the game, drawn by FancyMenu. */
    public void draw(Consumer<RecordedGraphics.Drawing> drawings, int mouseX, int mouseY) {
        RecordedGraphics graphics = RecordedGraphics.create(drawings);
        this.element.renderInternal(graphics, mouseX, mouseY, 0);
        graphics.assertNothingIsLeft();
        this.commands = graphics.commands();
    }

    /** One frame while the mouse is somewhere else. */
    public List<RecordedGraphics.Drawing> draw() {
        List<RecordedGraphics.Drawing> drawings = new ArrayList<>();
        draw(drawings::add, -1, -1);
        return drawings;
    }
}
