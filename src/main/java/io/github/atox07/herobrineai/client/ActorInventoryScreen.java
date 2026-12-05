package io.github.atox07.herobrineai.client;

import io.github.atox07.herobrineai.ActorContainer;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.resources.I18n;
import net.minecraft.inventory.Slot;

final class ActorInventoryScreen extends GuiContainer {
    private static final String[] EQUIPMENT_LABELS = {"hand", "boots", "legs", "chest", "head"};
    private final ActorContainer container;

    ActorInventoryScreen(ActorContainer container) {
        super(container);
        this.container = container;
        xSize = 176;
        ySize = 224;
    }

    @Override protected void drawGuiContainerBackgroundLayer(float delta, int mouseX, int mouseY) {
        drawRect(guiLeft, guiTop, guiLeft + xSize, guiTop + ySize, 0xff121824);
        drawRect(guiLeft, guiTop, guiLeft + xSize, guiTop + 2, 0xff9a60fb);
        for (Object item : container.inventorySlots) {
            Slot slot = (Slot) item;
            int x = guiLeft + slot.xDisplayPosition;
            int y = guiTop + slot.yDisplayPosition;
            drawRect(x - 1, y - 1, x + 17, y + 17, 0xff3d465c);
            drawRect(x, y, x + 16, y + 16, 0xff242c3d);
        }
    }

    @Override protected void drawGuiContainerForegroundLayer(int mouseX, int mouseY) {
        String title = container.title();
        if (title.isEmpty()) title = I18n.format("gui.herobrineai.inventory");
        fontRendererObj.drawString(fontRendererObj.trimStringToWidth(title, 160), 8, 8, 0xf0f1f5);
        for (int i = 0; i < EQUIPMENT_LABELS.length; i++) {
            String label = I18n.format("gui.herobrineai.gear." + EQUIPMENT_LABELS[i]);
            int x = ActorContainer.EQUIPMENT_X + i * ActorContainer.EQUIPMENT_STEP + 8;
            fontRendererObj.drawString(label, x - fontRendererObj.getStringWidth(label) / 2, 44, 0xa2afc6);
        }
        fontRendererObj.drawString(I18n.format("gui.herobrineai.backpack"), 8, 55, 0xa2afc6);
        fontRendererObj.drawString(I18n.format("container.inventory"), 8, 131, 0xa2afc6);
    }
}
