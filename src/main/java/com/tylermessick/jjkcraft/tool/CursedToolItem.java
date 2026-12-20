package com.tylermessick.jjkcraft.tool;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;

/** A cursed tool: its grade, its signature effect in the tooltip, its use ability (ToolAbilities) and charge bar. */
public class CursedToolItem extends Item {
    public final CursedTools.Spec spec;

    public CursedToolItem(CursedTools.Spec spec, Properties p) {
        super(p);
        this.spec = spec;
    }

    static final String[] GRADES = {"grade.jjkcraft.0", "grade.jjkcraft.1", "grade.jjkcraft.2", "grade.jjkcraft.3",
            "grade.jjkcraft.4", "grade.jjkcraft.5"};

    static void tooltip(CursedTools.Spec s, List<Component> l) {
        l.add(Component.translatable("jjkcraft.tool.grade", Component.translatable(GRADES[s.grade()])).withStyle(ChatFormatting.DARK_PURPLE));
        l.add(Component.translatable("item.jjkcraft." + s.id() + ".desc").withStyle(ChatFormatting.GRAY));
        if (s.unique()) l.add(Component.translatable("jjkcraft.tool.unique").withStyle(ChatFormatting.GOLD));
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> l, TooltipFlag f) {
        tooltip(spec, l);
        int charge = ToolEffects.charge(stack);
        if (spec == CursedTools.S_DRAGON && charge > 0) l.add(Component.translatable("jjkcraft.tool.stored", charge).withStyle(ChatFormatting.AQUA));
        if (spec == CursedTools.S_NUNCHAKU) l.add(Component.translatable("jjkcraft.tool.stacks", ToolEffects.stacks(stack)).withStyle(ChatFormatting.AQUA));
        if (spec == CursedTools.S_PRISON) l.add(Component.translatable("jjkcraft.tool.prison_hint").withStyle(ChatFormatting.DARK_GRAY));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player p, InteractionHand hand) {
        ItemStack s = p.getItemInHand(hand);
        if (level.isClientSide) return ToolAbilities.hasUse(spec) ? InteractionResultHolder.success(s) : InteractionResultHolder.pass(s);
        return ToolAbilities.use((net.minecraft.server.level.ServerPlayer) p, hand, s, spec);
    }

    @Override
    public boolean isBarVisible(ItemStack s) {
        return spec == CursedTools.S_DRAGON ? ToolEffects.charge(s) > 0 : spec == CursedTools.S_NUNCHAKU ? ToolEffects.stacks(s) > 0 : super.isBarVisible(s);
    }

    @Override
    public int getBarWidth(ItemStack s) {
        if (spec == CursedTools.S_DRAGON) return Math.round(13f * Math.min(1f, ToolEffects.charge(s) / (float) ToolEffects.DRAGON_CAP));
        if (spec == CursedTools.S_NUNCHAKU) return Math.round(13f * ToolEffects.stacks(s) / 4f);
        return super.getBarWidth(s);
    }

    @Override
    public int getBarColor(ItemStack s) {
        if (spec == CursedTools.S_DRAGON) return Mth.hsvToRgb(0.52f, 0.7f, 1f);
        if (spec == CursedTools.S_NUNCHAKU) return ToolEffects.stacks(s) >= 4 ? 0xE8E8FF : 0x8E5BD8;
        return super.getBarColor(s);
    }

    @Override
    public boolean isFoil(ItemStack s) {
        return spec == CursedTools.S_NUNCHAKU && ToolEffects.stacks(s) >= 4;
    }
}
