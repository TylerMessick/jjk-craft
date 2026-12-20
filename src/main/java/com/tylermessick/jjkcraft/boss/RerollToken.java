package com.tylermessick.jjkcraft.boss;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.core.Awakening;
import com.tylermessick.jjkcraft.core.CeSystem;
import com.tylermessick.jjkcraft.core.GameData;
import com.tylermessick.jjkcraft.core.ModAttachments;
import com.tylermessick.jjkcraft.core.Origin;
import com.tylermessick.jjkcraft.core.SorcererData;
import com.tylermessick.jjkcraft.core.Stats;
import com.tylermessick.jjkcraft.data.JjkRegistries;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Reroll Token (boss drop; Build spec: "Only Reroll Tokens change it"). Each token carries one technique
 * (custom data "technique"): Cindercrown's sets Disaster Flames, Patchwork's Idle Transfiguration. Using it replaces the
 * holder's technique with that one (a non-sorcerer becomes a sorcerer at full CE), plays the awakening chime, and is
 * consumed. A player who already has that technique keeps the token.
 */
public class RerollToken extends Item {
    public RerollToken(Properties p) {
        super(p);
    }

    public static ItemStack of(String technique) {
        ItemStack s = new ItemStack(BossReg.REROLL_TOKEN.get());
        CompoundTag t = new CompoundTag();
        t.putString("technique", technique);
        s.set(DataComponents.CUSTOM_DATA, CustomData.of(t));
        return s;
    }

    @Nullable
    public static String technique(ItemStack s) {
        CustomData d = s.get(DataComponents.CUSTOM_DATA);
        if (d == null) return null;
        String t = d.copyTag().getString("technique");
        return t.isEmpty() ? null : t;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack s = player.getItemInHand(hand);
        String tech = technique(s);
        if (tech == null || !(player instanceof ServerPlayer p)) return InteractionResultHolder.pass(s);
        ResourceLocation id = JjkCraft.id(tech);
        if (JjkRegistries.technique(level.registryAccess(), id).isEmpty()) return InteractionResultHolder.fail(s);
        SorcererData d = p.getData(ModAttachments.SORCERER);
        if (id.equals(d.technique)) {
            p.displayClientMessage(Component.translatable("jjkcraft.reroll.same"), true);
            return InteractionResultHolder.fail(s);
        }
        if (d.origin == Origin.NON_SORCERER || d.origin == Origin.HEAVENLY_RESTRICTION) {
            d.origin = Origin.SORCERER;
            d.ce = GameData.grade(d.gradeIndex).maxCe();
        }
        Awakening.setTechnique(p, d, id);
        Stats.apply(p);
        CeSystem.sync(p, true);
        p.sendSystemMessage(Component.translatable("jjkcraft.reroll.done", Component.translatable("technique.jjkcraft." + tech)
                .withStyle(ChatFormatting.AQUA)));
        level.playSound(null, p.blockPosition(), SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 1f, 0.6f);
        level.playSound(null, p.blockPosition(), SoundEvents.WARDEN_HEARTBEAT, SoundSource.PLAYERS, 1f, 0.8f);
        if (!p.getAbilities().instabuild) s.shrink(1);
        return InteractionResultHolder.consume(s);
    }

    @Override
    public void appendHoverText(ItemStack s, TooltipContext ctx, List<Component> lines, TooltipFlag flag) {
        String tech = technique(s);
        if (tech != null) lines.add(Component.translatable("technique.jjkcraft." + tech).withStyle(ChatFormatting.AQUA));
        lines.add(Component.translatable("item.jjkcraft.reroll_token.desc").withStyle(ChatFormatting.GRAY));
    }

    @Override
    public Component getName(ItemStack s) {
        String tech = technique(s);
        return tech == null ? super.getName(s) : Component.translatable("item.jjkcraft.reroll_token.of", Component.translatable("technique.jjkcraft." + tech));
    }
}
