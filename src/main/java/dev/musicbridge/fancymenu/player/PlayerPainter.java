package dev.musicbridge.fancymenu.player;

import dev.musicbridge.fancymenu.player.PlayerPlan.Line;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;

import java.util.function.BiConsumer;

/** Draws the parts of a player for one frame. Positions are in units if nothing else is said. */
public final class PlayerPainter {

    /** How far accents on capital letters are above the line, for letters of the usual size. */
    public static final int ACCENT = 3;
    static final int LETTER = 8;

    private final GuiGraphics graphics;
    private final Font font;
    private final Units units;
    private final float opacity;

    /** @param opacity from 0 to 1, for everything together */
    public PlayerPainter(GuiGraphics graphics, Font font, Units units, float opacity) {
        this.graphics = graphics;
        this.font = font;
        this.units = units;
        this.opacity = Mth.clamp(opacity, 0, 1);
    }

    /** Draws the same way, but more transparent. */
    public PlayerPainter faded(float alpha) {
        return alpha == 1 ? this : new PlayerPainter(this.graphics, this.font, this.units, this.opacity * alpha);
    }

    /** Minecraft treats texts that are almost transparent as opaque. So it is better to draw nothing at all then. */
    public static boolean isInvisible(float opacity) {
        return Math.round(255 * Mth.clamp(opacity, 0, 1)) >>> 2 == 0;
    }

    /**
     * Draws several rectangles and texts with as few commands for the graphics card as possible. Minecraft would
     * otherwise send every single rectangle. Images do not belong in here, because they would appear below the
     * rectangles.
     */
    @SuppressWarnings("deprecation")
    public void together(Runnable drawing) {
        this.graphics.drawManaged(drawing);
    }

    /**
     * Fills the whole player. With a frame, its corners look a little round.
     *
     * @param area  on the screen, not in units
     * @param above how many units stay free at the top
     * @param gap   the upper line of the frame is missing between its left and its right side
     */
    public void background(Area area, int above, int color, int frame, Area gap) {
        int line = Math.max(1, Math.round(this.units.size() / this.units.pixel()));
        // The frame needs exact pixels, because the player does not always consist of whole units.
        int width = Mth.floor(area.width() / this.units.pixel() + 0.01F);
        int height = Mth.floor(area.height() / this.units.pixel() + 0.01F);
        if (frame == 0 || width < 3 * line || height < (above + 3) * line) {
            fill(area, color);
            return;
        }
        int top = above * line;
        this.graphics.pose().pushPose();
        this.graphics.pose().translate(area.left(), area.top(), 0);
        this.graphics.pose().scale(this.units.pixel(), this.units.pixel(), 1);
        fill(new Area(line, top + line, width - line, height - line), color);
        if (gap.isEmpty()) {
            fill(new Area(line, top, width - line, top + line), frame);
        } else {
            int gapLeft = Math.max(line, pixels(this.units.x(gap.left()) - area.left()));
            int gapRight = Math.min(width - line, pixels(this.units.x(gap.right()) - area.left()));
            fill(new Area(line, top, gapLeft, top + line), frame);
            fill(new Area(gapLeft, top, gapRight, top + line), color);
            fill(new Area(gapRight, top, width - line, top + line), frame);
        }
        fill(new Area(line, height - line, width - line, height), frame);
        fill(new Area(0, top + line, line, height - line), frame);
        fill(new Area(width - line, top + line, width, height - line), frame);
        this.graphics.pose().popPose();
    }

    private int pixels(float distance) {
        return Math.round(distance / this.units.pixel());
    }

    /** Only {@link #fill}, {@link #icon} and {@link #button} need this. The other methods do it by themselves. */
    public void inUnits(Runnable drawing) {
        inUnits(this.units, drawing);
    }

    /** The first row is at the upper edge of the player and not where its parts begin. */
    public void inUnitsFrom(Area area, Runnable drawing) {
        inUnits(this.units.startingAt(area.top()), drawing);
    }

    private void inUnits(Units used, Runnable drawing) {
        this.graphics.pose().pushPose();
        this.graphics.pose().translate(used.left(), used.top(), 0);
        this.graphics.pose().scale(used.size(), used.size(), 1);
        drawing.run();
        this.graphics.pose().popPose();
    }

    /** Nothing happens if the area is empty or the colour is completely transparent. */
    public void fill(Area area, int color) {
        int faded = withOpacity(color);
        if (faded >>> 24 != 0 && !area.isEmpty()) {
            this.graphics.fill(area.left(), area.top(), area.right(), area.bottom(), faded);
        }
    }

    public void icon(PixelIcon icon, Area area, int color) {
        icon.forEachRectangle(area, rectangle -> fill(rectangle, color));
    }

    public void button(PixelIcon icon, Area area, PlayerColors.Button colors) {
        if (colors.border() == 0) {
            fill(area, colors.plate());
        } else {
            fill(new Area(area.left() + 1, area.top(), area.right() - 1, area.top() + 1), colors.border());
            fill(new Area(area.left() + 1, area.bottom() - 1, area.right() - 1, area.bottom()), colors.border());
            fill(new Area(area.left(), area.top() + 1, area.left() + 1, area.bottom() - 1), colors.border());
            fill(new Area(area.right() - 1, area.top() + 1, area.right(), area.bottom() - 1), colors.border());
            fill(new Area(area.left() + 1, area.top() + 1, area.right() - 1, area.bottom() - 1), colors.plate());
        }
        icon(icon, area, colors.icon());
    }

    /** @param drawing gets graphics that use units, and the opacity */
    public void image(BiConsumer<GuiGraphics, Float> drawing) {
        inUnits(() -> drawing.accept(this.graphics, this.opacity));
    }

    /**
     * A text that can be longer than its line. Whatever is outside of the line stays invisible.
     *
     * @param width   of the text, in units
     * @param letters the size of the letters, where 1 is the usual one
     * @param offset  how far the text has moved to the left
     * @param rows    from one line of text to the next
     */
    public void text(FormattedCharSequence text, Line line, int width, float letters, float offset, int rows,
                     int color) {
        int faded = withOpacity(color);
        if (isInvisible((faded >>> 24) / 255F)) {
            return;
        }
        int space = line.right() - line.left();
        float left = line.left() + (width > space ? -offset : line.centered() ? (space - width) / 2F : 0);
        // Smaller letters than planned are in the middle of their line.
        float top = line.top() + (rows - PlayerForm.LINE_GAP - LETTER * letters) / 2;
        if (width > space) {
            // Not inside of the units, because FancyMenu does not expect a different scale here.
            this.graphics.enableScissor(Mth.floor(this.units.x(line.left())),
                    Mth.floor(this.units.y(top - ACCENT * letters)), Mth.ceil(this.units.x(line.right())),
                    Mth.ceil(this.units.y(top + (LETTER + 2) * letters)));
        }
        this.graphics.pose().pushPose();
        this.graphics.pose().translate(this.units.whole(this.units.x(left)), this.units.whole(this.units.y(top)), 0);
        this.graphics.pose().scale(this.units.size() * letters, this.units.size() * letters, 1);
        this.graphics.drawString(this.font, text, 0, 0, faded);
        this.graphics.pose().popPose();
        if (width > space) {
            this.graphics.disableScissor();
        }
    }

    private int withOpacity(int color) {
        return Math.round((color >>> 24) * this.opacity) << 24 | color & 0xFFFFFF;
    }
}
