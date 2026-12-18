package com.tylermessick.jjkcraft.item.strawdoll;

import com.tylermessick.jjkcraft.move.strawdoll.StrawDollMoves;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

/**
 * A Remnant: a scrap torn from something a Straw Doll user hit, linked to that entity's UUID. Nailed to the straw doll
 * with Resonance, it carries the curse to its owner anywhere within range, through walls.
 */
public class RemnantItem extends Item {
    public RemnantItem(Properties p) {
        super(p);
    }

    @Override
    public Component getName(ItemStack stack) {
        RemnantLink link = stack.get(StrawDollMoves.REMNANT_LINK.get());
        return link == null ? super.getName(stack) : Component.translatable("item.jjkcraft.remnant.of", link.name());
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> lines, TooltipFlag flag) {
        RemnantLink link = stack.get(StrawDollMoves.REMNANT_LINK.get());
        if (link == null) {
            lines.add(Component.translatable("item.jjkcraft.remnant.blank").withStyle(ChatFormatting.DARK_GRAY));
            return;
        }
        lines.add(Component.translatable("item.jjkcraft.remnant.hint").withStyle(ChatFormatting.GOLD));
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return false;
    }
}
