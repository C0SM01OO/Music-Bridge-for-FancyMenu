package dev.musicbridge.fancymenu.screen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.ContainerObjectSelectionList;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import java.util.List;

/** Settings in two columns, with a heading above every group. Scrolls if the window is not high enough. */
final class SettingsList extends ContainerObjectSelectionList<SettingsList.Row> {

    static final int BUTTON_WIDTH = 148;
    static final int BUTTON_HEIGHT = 20;
    private static final int BUTTON_DISTANCE = 8;
    /** Of both columns. The smallest window has just enough space for them and the scroll bar. */
    static final int WIDTH = 2 * BUTTON_WIDTH + BUTTON_DISTANCE;
    static final int ROW_HEIGHT = 24;
    private static final int SCROLL_BAR_DISTANCE = 2;
    /** Closer to the row below, because the heading belongs to that one. */
    private static final int HEADING_TOP = 9;
    private static final int WHITE = 0xFFFFFF;

    /** Either a heading or buttons side by side. */
    static final class Row extends ContainerObjectSelectionList.Entry<Row> {

        final Component heading;
        private final List<AbstractWidget> widgets;

        private Row(Component heading, List<AbstractWidget> widgets) {
            this.heading = heading;
            this.widgets = widgets;
        }

        @Override
        public List<? extends GuiEventListener> children() {
            return this.widgets;
        }

        @Override
        public List<? extends NarratableEntry> narratables() {
            return this.widgets;
        }

        List<AbstractWidget> widgets() {
            return this.widgets;
        }

        @Override
        public void render(GuiGraphics graphics, int index, int top, int left, int width, int height, int mouseX,
                           int mouseY, boolean isMouseOver, float partialTick) {
            if (this.widgets.isEmpty()) {
                graphics.drawCenteredString(Minecraft.getInstance().font, this.heading, left + width / 2,
                        top + HEADING_TOP, WHITE);
            }
            this.widgets.forEach(widget -> widget.render(graphics, mouseX, mouseY, partialTick));
        }
    }

    /**
     * @param width of the screen, like the height
     * @param top   where the list begins
     */
    SettingsList(Minecraft minecraft, int width, int height, int top, int bottom) {
        super(minecraft, width, height, top, bottom, ROW_HEIGHT);
    }

    void addHeading(Component text) {
        addEntry(new Row(text, List.of()));
    }

    void addRow(AbstractWidget left, AbstractWidget right) {
        addEntry(new Row(CommonComponents.EMPTY, List.of(left, right)));
    }

    /** For settings that are more important than the others of their group. */
    void addWideRow(AbstractWidget widget) {
        widget.setWidth(WIDTH);
        addEntry(new Row(CommonComponents.EMPTY, List.of(widget)));
    }

    /** Buttons know their position even if the list has not drawn them yet. */
    void placeRows() {
        for (int i = 0; i < getItemCount(); i++) {
            int left = this.x0 + this.width / 2 - WIDTH / 2;
            for (AbstractWidget widget : getEntry(i).widgets()) {
                widget.setPosition(left, getRowTop(i));
                left += BUTTON_WIDTH + BUTTON_DISTANCE;
            }
        }
    }

    @Override
    public int getRowWidth() {
        return WIDTH;
    }

    @Override
    protected int getScrollbarPosition() {
        return this.x0 + this.width / 2 + WIDTH / 2 + SCROLL_BAR_DISTANCE;
    }

    /** A button that is only partly in the list does not react to a mouse that is outside. */
    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        placeRows();
        boolean isInside = isMouseOver(mouseX, mouseY);
        super.render(graphics, isInside ? mouseX : -1, isInside ? mouseY : -1, partialTick);
    }
}
