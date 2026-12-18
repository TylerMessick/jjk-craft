package com.tylermessick.jjkcraft.hub;

import com.tylermessick.jjkcraft.core.ModAttachments;
import com.tylermessick.jjkcraft.core.Origin;
import com.tylermessick.jjkcraft.core.SorcererData;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * Cursed Finger N of 20 (Build spec: cursed_finger_01.._20; Fingers formula). Eaten over 1.6 s: a non-Vessel takes
 * 20 HP and gains nothing; a Vessel's finger count rises and finger N is marked eaten (the shrine unlocks, Takeover and
 * the Finger Ledger screen are M5). The item is used up either way.
 */
public class CursedFingerItem extends Item {
    public static final float NON_VESSEL_DAMAGE = 20f;
    /** Set by the Shrine package (M5): runs after a Vessel's finger count rose. */
    public static java.util.function.BiConsumer<ServerPlayer, Integer> ON_VESSEL_EAT = (p, i) -> {};
    private final int index;

    public CursedFingerItem(int index, Properties p) {
        super(p);
        this.index = index;
    }

    public int index() {
        return index;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack s) {
        return UseAnim.EAT;
    }

    @Override
    public int getUseDuration(ItemStack s, LivingEntity e) {
        return 32;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        return ItemUtils.startUsingInstantly(level, player, hand);
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity e) {
        if (e instanceof ServerPlayer p) {
            eat(p, index);
            if (!p.getAbilities().instabuild) stack.shrink(1);
        }
        return stack;
    }

    /** The Fingers formula's first line, shared with tests: returns true if the eater was a Vessel. */
    public static boolean eat(ServerPlayer p, int index) {
        SorcererData d = p.getData(ModAttachments.SORCERER);
        p.level().playSound(null, p.blockPosition(), HubReg.FINGER_EAT.get(), SoundSource.PLAYERS, 1f, 1f);
        if (d.origin != Origin.VESSEL) {
            p.hurt(p.damageSources().magic(), NON_VESSEL_DAMAGE);
            p.displayClientMessage(Component.translatable("jjkcraft.finger.rejected"), true);
            return false;
        }
        HubData h = p.getData(HubReg.HUB);
        if ((h.fingerBits & (1 << index)) == 0) {
            h.fingerBits |= 1 << index;
            d.fingers = Math.min(20, d.fingers + 1);
            ON_VESSEL_EAT.accept(p, index); // M5 Shrine: mask, Takeover meter, unlock messages
        }
        com.tylermessick.jjkcraft.core.CeSystem.sync(p, true);
        p.displayClientMessage(Component.translatable("jjkcraft.finger.eaten", d.fingers), true);
        return true;
    }

    @Override
    public void appendHoverText(ItemStack s, TooltipContext ctx, List<Component> tip, TooltipFlag flag) {
        tip.add(Component.translatable("item.jjkcraft.cursed_finger.number", index + 1).withStyle(ChatFormatting.DARK_RED));
        tip.add(Component.translatable("item.jjkcraft.cursed_finger.source",
                Component.translatable("jjkcraft.ledger." + HubTables.sourceOf(index))).withStyle(ChatFormatting.GRAY));
        tip.add(Component.translatable("item.jjkcraft.cursed_finger.desc").withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
    }
}
