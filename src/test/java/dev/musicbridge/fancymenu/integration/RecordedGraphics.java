package dev.musicbridge.fancymenu.integration;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import org.joml.Vector4f;

import java.util.function.Consumer;

/** Reports what would appear on the screen. All coordinates are those of the screen. */
public final class RecordedGraphics extends GuiGraphics {

    private PoseStack pose;
    private Consumer<Drawing> drawings;
    private Area clip;
    private float alpha;
    private boolean together;
    /** What the graphics card has not received yet, or null if there is nothing. */
    private Kind waiting;
    private int commands;

    public record Area(float left, float top, float right, float bottom) {

        public boolean contains(Area other) {
            return this.left <= other.left && this.top <= other.top && this.right >= other.right
                    && this.bottom >= other.bottom;
        }
    }

    /**
     * @param text  the text, the name of the texture or an empty text for a rectangle
     * @param color with alpha
     * @param clip  where the drawing is visible, or null for everywhere
     */
    public record Drawing(Kind kind, String text, Area area, int color, Area clip) {
    }

    public enum Kind {
        RECTANGLE, TEXT, TEXTURE
    }

    /** Never used, because the constructor of GuiGraphics loads all items of the game. */
    private RecordedGraphics() {
        super(null, null);
    }

    public static RecordedGraphics create(Consumer<Drawing> drawings) {
        RecordedGraphics graphics = TestGame.create(RecordedGraphics.class);
        graphics.pose = new PoseStack();
        graphics.drawings = drawings;
        graphics.alpha = 1;
        return graphics;
    }

    /** Whatever an element changes also counts for everything that is drawn after it. */
    public void assertNothingIsLeft() {
        if (this.clip != null || this.alpha != 1 || !this.pose.clear() || this.together) {
            throw new AssertionError("the next element would look different");
        }
    }

    /** How many commands the graphics card has received. Minecraft sends every rectangle and every text at once. */
    public int commands() {
        return this.commands;
    }

    /** Collects rectangles and texts. Only a different kind or another clip needs a new command. */
    @Override
    @SuppressWarnings("deprecation")
    public void drawManaged(Runnable drawing) {
        this.together = true;
        drawing.run();
        send();
        this.together = false;
    }

    private void send() {
        this.commands += this.waiting == null ? 0 : 1;
        this.waiting = null;
    }

    private void collect(Kind kind) {
        if (kind == Kind.TEXTURE && this.together) {
            throw new AssertionError("this image would be below what was drawn before");
        }
        if (this.waiting != kind) {
            send();
        }
        this.waiting = kind;
        if (!this.together) {
            send();
        }
    }

    private void add(Kind kind, String text, float left, float top, float right, float bottom, int color) {
        collect(kind);
        Vector4f start = new Vector4f(left, top, 0, 1).mul(this.pose.last().pose());
        Vector4f end = new Vector4f(right, bottom, 0, 1).mul(this.pose.last().pose());
        this.drawings.accept(new Drawing(kind, text, new Area(start.x, start.y, end.x, end.y), color, this.clip));
    }

    @Override
    public PoseStack pose() {
        return this.pose;
    }

    @Override
    public void fill(int left, int top, int right, int bottom, int color) {
        add(Kind.RECTANGLE, "", left, top, right, bottom, color);
    }

    @Override
    public int drawString(Font font, Component text, int left, int top, int color) {
        return drawString(font, text.getString(), left, top, color);
    }

    @Override
    public int drawString(Font font, FormattedCharSequence text, int left, int top, int color) {
        StringBuilder letters = new StringBuilder();
        text.accept((position, style, letter) -> {
            letters.appendCodePoint(letter);
            return true;
        });
        return drawString(font, letters.toString(), left, top, color);
    }

    @Override
    public int drawString(Font font, String text, int left, int top, int color) {
        add(Kind.TEXT, text, left, top, left + font.width(text), top + font.lineHeight, color);
        return left + font.width(text);
    }

    @Override
    public void blit(ResourceLocation texture, int left, int top, int width, int height, float u, float v, int uWidth,
                     int vHeight, int textureWidth, int textureHeight) {
        add(Kind.TEXTURE, texture.toString(), left, top, left + width, top + height, Math.round(255 * this.alpha) << 24);
    }

    @Override
    public void setColor(float red, float green, float blue, float newAlpha) {
        this.alpha = newAlpha;
    }

    /** The positions are never changed by the scale that is active. */
    @Override
    public void enableScissor(int left, int top, int right, int bottom) {
        send();
        this.clip = new Area(left, top, right, bottom);
    }

    @Override
    public void disableScissor() {
        send();
        this.clip = null;
    }
}
