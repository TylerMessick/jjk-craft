package com.tylermessick.jjkcraft.move.blood;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * Blood Packs (Design tab, Blood Manipulation): a pack stores 10 HP worth of blood that pays a move's hp_cost before the
 * caster's own health does. It never heals. The store lives in the player's persistent data ("jjkcraft_blood", capped
 * at 40) and survives death, like a carried pack would.
 */
public final class BloodReserve {
    private BloodReserve() {}

    static final String KEY = "jjkcraft_blood";
    public static final float PER_PACK = 10f, CAP = 40f;

    public static float get(Player p) {
        return p.getPersistentData().getFloat(KEY);
    }

    public static void set(Player p, float v) {
        p.getPersistentData().putFloat(KEY, Math.max(0f, Math.min(CAP, v)));
    }

    /** Pays {@code hp} from the store; returns what is left for the caster's health. */
    public static float pay(ServerPlayer p, float hp) {
        float have = get(p);
        if (have <= 0 || hp <= 0) return hp;
        float used = Math.min(have, hp);
        set(p, have - used);
        return hp - used;
    }

    public static final class PackItem extends Item {
        public PackItem(Properties props) {
            super(props);
        }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player p, InteractionHand hand) {
            ItemStack st = p.getItemInHand(hand);
            if (get(p) >= CAP) return InteractionResultHolder.fail(st);
            if (!level.isClientSide) {
                set(p, get(p) + PER_PACK);
                if (!p.getAbilities().instabuild) st.shrink(1);
                level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.HONEY_DRINK, SoundSource.PLAYERS, 0.8f, 0.7f);
                p.displayClientMessage(Component.translatable("jjkcraft.blood_pack.stored", String.format(java.util.Locale.ROOT, "%.0f", get(p))), true);
            }
            return InteractionResultHolder.sidedSuccess(st, level.isClientSide);
        }

        @Override
        public void appendHoverText(ItemStack st, TooltipContext ctx, List<Component> lines, TooltipFlag flag) {
            lines.add(Component.translatable("item.jjkcraft.blood_pack.desc").withStyle(net.minecraft.ChatFormatting.DARK_RED));
        }
    }
}
