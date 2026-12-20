package com.tylermessick.jjkcraft.client.tools;

import com.tylermessick.jjkcraft.tool.forge.ForgeMenu;
import com.tylermessick.jjkcraft.tool.forge.ForgeRecipes;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/**
 * The Cursed Forge screen: the recipes down the left as tool icons, the selected tool's parts on the right (have / need,
 * red when short) and the Forge button; the player's inventory below. Drawn in the forge's own colours: soot black,
 * brass, violet fire.
 */
public class ForgeScreen extends AbstractContainerScreen<ForgeMenu> {
    private Button forge;

    public ForgeScreen(ForgeMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        imageWidth = 176;
        imageHeight = 198;
        inventoryLabelY = 105;
    }

    @Override
    protected void init() {
        super.init();
        for (int i = 0; i < ForgeRecipes.ALL.size(); i++) {
            int id = i;
            addRenderableWidget(Button.builder(Component.empty(), b -> minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id))
                    .bounds(leftPos + 8, topPos + 18 + i * 17, 22, 16).build());
        }
        forge = addRenderableWidget(Button.builder(Component.translatable("jjkcraft.forge.forge"),
                b -> minecraft.gameMode.handleInventoryButtonClick(menu.containerId, ForgeMenu.FORGE)).bounds(leftPos + 112, topPos + 80, 56, 18).build());
    }

    @Override
    protected void renderBg(GuiGraphics g, float partial, int mx, int my) {
        int x = leftPos, y = topPos;
        g.fill(x, y, x + imageWidth, y + imageHeight, 0xFF8A7238);
        g.fill(x + 2, y + 2, x + imageWidth - 2, y + imageHeight - 2, 0xFF1E1B24);
        g.fill(x + 36, y + 16, x + imageWidth - 6, y + 102, 0xFF141218);
        for (int k = 0; k < 6; k++) g.fill(x + 40 + k * 22, y + 100 - k % 2, x + 52 + k * 22, y + 102, 0xFF6A40D8); // the fire's glow, along the panel's foot
        for (int r = 0; r < 4; r++) for (int c = 0; c < 9; c++) {
            int sx = x + 7 + c * 18, sy = y + (r == 3 ? 173 : 115 + r * 18);
            g.fill(sx, sy, sx + 18, sy + 18, 0xFF37323F);
            g.fill(sx + 1, sy + 1, sx + 17, sy + 17, 0xFF141218);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mx, int my) {
        g.drawString(font, title, 8, 6, 0xFFE8D9A8, false);
        g.drawString(font, playerInventoryTitle, 8, inventoryLabelY, 0xFFB0A080, false);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        super.render(g, mx, my, partial);
        int sel = Math.max(0, Math.min(ForgeRecipes.ALL.size() - 1, menu.selected()));
        for (int i = 0; i < ForgeRecipes.ALL.size(); i++) {
            ForgeRecipes.Recipe r = ForgeRecipes.ALL.get(i);
            g.renderItem(new ItemStack(r.item()), leftPos + 11, topPos + 18 + i * 17);
            if (i == sel) g.renderOutline(leftPos + 7, topPos + 17 + i * 17, 24, 18, 0xFFE8D9A8);
        }
        ForgeRecipes.Recipe r = ForgeRecipes.ALL.get(sel);
        ItemStack out = new ItemStack(r.item());
        g.drawString(font, out.getHoverName(), leftPos + 40, topPos + 20, 0xFFE8D9A8, false);
        // the description wrapped to the panel at three-quarter size (four lines at most), never cut mid-word
        var lines = font.split(Component.translatable(r.item().getDescriptionId() + ".desc"), 168);
        g.pose().pushPose();
        g.pose().translate(leftPos + 40, topPos + 30, 0);
        g.pose().scale(0.75f, 0.75f, 1f);
        for (int k = 0; k < Math.min(4, lines.size()); k++) g.drawString(font, lines.get(k), 0, k * 9, 0xFF9A90A8, false);
        g.pose().popPose();
        g.drawString(font, Component.translatable("jjkcraft.forge.needs"), leftPos + 40, topPos + 60, 0xFFB0A080, false);
        boolean ok = true;
        for (int k = 0; k < r.parts().size(); k++) {
            ForgeRecipes.Part p = r.parts().get(k);
            int have = ForgeRecipes.have(menu.inventory(), p.get());
            boolean enough = have >= p.count() || menu.inventory().player.getAbilities().instabuild;
            ok &= enough;
            int py = topPos + 67 + k * 11;
            g.pose().pushPose();
            g.pose().translate(leftPos + 40, py - 2, 0);
            g.pose().scale(0.75f, 0.75f, 1f);
            g.renderItem(new ItemStack(p.get()), 0, 0);
            g.pose().popPose();
            g.drawString(font, have + " / " + p.count(), leftPos + 60, py, enough ? 0xFF9AD89A : 0xFFE06060, false);
        }
        forge.active = ok;
        renderTooltip(g, mx, my);
    }
}
