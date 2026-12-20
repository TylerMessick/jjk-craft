package com.tylermessick.jjkcraft.tool;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.combat.BlackFlash;
import com.tylermessick.jjkcraft.core.Awakening;
import com.tylermessick.jjkcraft.core.CeSystem;
import com.tylermessick.jjkcraft.core.ModAttachments;
import com.tylermessick.jjkcraft.core.SorcererData;
import com.tylermessick.jjkcraft.data.Technique;
import com.tylermessick.jjkcraft.domain.CounterSystem;
import com.tylermessick.jjkcraft.domain.Counters;
import com.tylermessick.jjkcraft.entity.SpellFx;
import com.tylermessick.jjkcraft.entity.curse.CurseEntity;
import com.tylermessick.jjkcraft.move.CastPipeline;
import com.tylermessick.jjkcraft.move.CastPipeline.Reject;
import com.tylermessick.jjkcraft.move.Hit;
import com.tylermessick.jjkcraft.move.Moves;
import com.tylermessick.jjkcraft.move.Owned;
import com.tylermessick.jjkcraft.move.limitless.InfinitySystem;
import com.tylermessick.jjkcraft.vow.VowSounds;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.util.List;

/**
 * Cursed tool hit effects (Design tab, Cursed tools).
 * <ul>
 *   <li>Slaughter Demon: +15% damage to Grade 3 and lower curses.</li>
 *   <li>Cursed Nunchaku: every 4-hit chain (hits under 1.25 s apart) builds a stack; at 4 stacks the next hit opens a
 *       Black Flash window 2 ticks wider (reinforcement still makes the flash), and the stacks are spent.</li>
 *   <li>Dragon-Bone: stores 20% of the damage its holder takes (up to 40); the next hit releases it all as a jet burst.</li>
 *   <li>Split Soul Katana: every hit is soul damage (ignores armor and hardness; passes Infinity as a soul attack).</li>
 *   <li>Inverted Spear of Heaven: passes Infinity (InfinitySystem); hits nullify the target's techniques for 3 s: drops
 *       Infinity, ends Simple Domain and Amplification, unsummons one shikigami, technique moves sealed 60 ticks.</li>
 *   <li>Playful Cloud: pure physical force; damage scales with the user's own melee damage, never with CE.</li>
 *   <li>Hollow Wicker Basket: held in either hand it counters sure-hit like Simple Domain for 4 CE/s; both hands are
 *       locked (no attacks, no technique moves).</li>
 *   <li>Cursed Spectacles: a non-sorcerer sees curses (tag jjkcraft:reveals_curses); putting them on awakens.</li>
 * </ul>
 */
@EventBusSubscriber(modid = JjkCraft.MOD_ID)
public final class ToolEffects {
    private ToolEffects() {}

    public static final float SLAUGHTER_MULT = 1.15f, DRAGON_STORE = 0.20f, CLOUD_PER_DAMAGE = 0.35f;
    public static final int DRAGON_CAP = 40, CHAIN_GAP_T = 25, NULLIFY_T = 60;
    public static final float BASKET_CE_PER_S = 4f;

    public static void init() {
        Counters.BASKET_OK = Counters.BASKET_OK.and(ToolEffects::basketPaid);
        var prev = CastPipeline.GATE;
        CastPipeline.GATE = (p, m) -> {
            Reject r = prev.apply(p, m);
            if (r != Reject.NONE) return r;
            return holdsBasket(p) ? Reject.STATE : Reject.NONE;
        };
    }

    public static boolean is(ItemStack s, CursedTools.Spec spec) {
        return s.getItem() instanceof CursedToolItem t ? t.spec == spec : spec == CursedTools.S_SPECTACLES && s.getItem() instanceof CursedTools.SpectaclesItem;
    }

    public static boolean holdsBasket(Player p) {
        return is(p.getMainHandItem(), CursedTools.S_BASKET) || is(p.getOffhandItem(), CursedTools.S_BASKET);
    }

    static boolean basketPaid(Player p) {
        SorcererData d = p.getData(ModAttachments.SORCERER);
        return !d.origin.hasCe() || d.ce > 0;
    }

    // ------------------------------------------------------------------ per-stack state

    static CompoundTag tag(ItemStack s) {
        return s.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
    }

    static void put(ItemStack s, CompoundTag t) {
        s.set(DataComponents.CUSTOM_DATA, CustomData.of(t));
    }

    public static int charge(ItemStack s) {
        return Math.round(tag(s).getFloat("stored"));
    }

    public static int stacks(ItemStack s) {
        return tag(s).getInt("stacks");
    }

    // ------------------------------------------------------------------ hits

    /** A plain melee blow by a player (not a technique hit, not one of the tools' own follow-ups). */
    static ServerPlayer meleeBy(DamageSource src) {
        if (!(src.getDirectEntity() instanceof ServerPlayer p) || src.getEntity() != p) return null;
        if (!Hit.tags(src).isEmpty()) return null;
        return p;
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    static void onIncoming(LivingIncomingDamageEvent e) {
        LivingEntity target = e.getEntity();
        if (target.level().isClientSide) return;
        ServerPlayer p = meleeBy(e.getSource());
        if (p == null) return;
        ItemStack held = p.getMainHandItem();
        if (!(held.getItem() instanceof CursedToolItem tool)) return;
        CursedTools.Spec s = tool.spec;
        long now = p.level().getGameTime();
        if (s == CursedTools.S_SLAUGHTER && target instanceof CurseEntity c && c.grade() <= 1) e.setAmount(e.getAmount() * SLAUGHTER_MULT);
        else if (s == CursedTools.S_CLOUD) {
            double user = p.getAttributeValue(Attributes.ATTACK_DAMAGE) - (s.damage() - 1);
            e.setAmount((float) (e.getAmount() * (1 + CLOUD_PER_DAMAGE * Math.max(0, user - 1))));
        } else if (s == CursedTools.S_DRAGON) {
            CompoundTag t = tag(held);
            float stored = t.getFloat("stored");
            if (stored >= 1) {
                e.setAmount(e.getAmount() + stored);
                t.putFloat("stored", 0);
                put(held, t);
                Vec3 dir = target.position().subtract(p.position());
                dir = new Vec3(dir.x, 0, dir.z).normalize();
                target.setDeltaMovement(target.getDeltaMovement().add(dir.scale(0.4 + stored / 40.0)).add(0, 0.25, 0));
                target.hurtMarked = true;
                spawn((ServerLevel) p.level(), "tool_jet", p, target.position().add(0, target.getBbHeight() * 0.5, 0), dir,
                        Math.min(2.5f, 0.8f + stored / 20f), 16);
                p.level().playSound(null, target.blockPosition(), VowSounds.JET.get(), SoundSource.PLAYERS, 1.2f, 1f);
            }
        } else if (s == CursedTools.S_KATANA) {
            // re-dealt as soul damage: armor and hardness do not matter, and Infinity lets a soul attack through
            float amount = e.getAmount();
            e.setCanceled(true);
            Hit.strike(p, null, target, amount, List.of(Hit.SOUL, Hit.RAW, Hit.MELEE, "cursed_tool"));
            spawn((ServerLevel) p.level(), "tool_soul_cut", p, target.position().add(0, target.getBbHeight() * 0.55, 0),
                    p.getLookAngle(), Math.max(1f, target.getBbHeight() / 1.8f), 12);
            p.level().playSound(null, target.blockPosition(), VowSounds.SOUL_CUT.get(), SoundSource.PLAYERS, 0.9f, 1f);
        }
    }

    /** After the hit landed: Nunchaku chains, Inverted Spear nullification; Dragon-Bone stores what its holder takes. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void onDamaged(LivingDamageEvent.Post e) {
        LivingEntity victim = e.getEntity();
        if (victim.level().isClientSide || e.getNewDamage() <= 0) return;
        long now = victim.level().getGameTime();
        if (victim instanceof Player holder && is(holder.getMainHandItem(), CursedTools.S_DRAGON)) {
            ItemStack s = holder.getMainHandItem();
            CompoundTag t = tag(s);
            t.putFloat("stored", Math.min(DRAGON_CAP, t.getFloat("stored") + e.getNewDamage() * DRAGON_STORE));
            put(s, t);
        }
        DamageSource src = e.getSource();
        if (!(src.getDirectEntity() instanceof ServerPlayer p) || src.getEntity() != p) return;
        ItemStack held = p.getMainHandItem();
        if (is(held, CursedTools.S_SPEAR) && (Hit.tags(src).isEmpty() || Hit.tags(src).contains("chain_spear"))) nullify(victim, p, now);
        if (is(held, CursedTools.S_NUNCHAKU) && Hit.tags(src).isEmpty()) nunchaku(p, held, victim, e.getNewDamage(), now);
    }

    static void nunchaku(ServerPlayer p, ItemStack s, LivingEntity target, float dealt, long now) {
        CompoundTag t = tag(s);
        int stacks = t.getInt("stacks");
        if (stacks >= 4) {
            SorcererData d = p.getData(ModAttachments.SORCERER);
            BlackFlash.open(p, new BlackFlash.Window(target.getId(), now, BlackFlash.window(d, now) + 2, dealt));
            t.putInt("stacks", 0);
            t.putInt("chain", 0);
            put(s, t);
            p.level().playSound(null, p.blockPosition(), VowSounds.NUNCHAKU.get(), SoundSource.PLAYERS, 1f, 1.4f);
            spawn((ServerLevel) p.level(), "tool_nunchaku", p, target.position().add(0, target.getBbHeight() * 0.6, 0), p.getLookAngle(), 1.2f, 10);
            return;
        }
        long last = t.getLong("last");
        int chain = now - last <= CHAIN_GAP_T ? t.getInt("chain") + 1 : 1;
        if (chain >= 4) {
            chain = 0;
            stacks = Math.min(4, stacks + 1);
            p.level().playSound(null, p.blockPosition(), VowSounds.NUNCHAKU.get(), SoundSource.PLAYERS, 0.7f, 0.8f + 0.15f * stacks);
        }
        t.putInt("chain", chain);
        t.putInt("stacks", stacks);
        t.putLong("last", now);
        put(s, t);
    }

    /**
     * Inverted Spear of Heaven: the target's active techniques are nullified for 3 s. Infinity drops, Simple Domain and
     * Amplification end, one shikigami (or other summon) is unsummoned, technique moves are sealed.
     */
    public static void nullify(LivingEntity t, LivingEntity by, long now) {
        boolean any = false;
        if (InfinitySystem.active(t)) {
            InfinitySystem.disable(t);
            any = true;
        }
        if (t instanceof ServerPlayer p) {
            SorcererData d = p.getData(ModAttachments.SORCERER);
            any |= stopOneToggle(p, true);
            if (d.simpleDomainOn) { CounterSystem.setSimpleDomain(p, false, "spear"); any = true; }
            if (d.amplificationOn) { CounterSystem.setAmplification(p, false, "spear"); any = true; }
            d.sealedUntil = Math.max(d.sealedUntil, now + NULLIFY_T);
            CeSystem.sync(p, true);
        }
        any |= unsummonOne(t);
        if (t.level() instanceof ServerLevel sl) {
            spawn(sl, "tool_nullify", by, t.position(), new Vec3(0, 1, 0), t.getBbHeight(), 20).setFollow(t);
            if (any) sl.playSound(null, t.blockPosition(), VowSounds.SPEAR.get(), SoundSource.PLAYERS, 1.1f, 1f);
        }
    }

    /** Switches off running technique toggles (all of them when {@code all}, else the first). True if any was on. */
    static boolean stopOneToggle(ServerPlayer p, boolean all) {
        SorcererData d = p.getData(ModAttachments.SORCERER);
        Technique tech = Moves.technique(p.registryAccess(), d).orElse(null);
        boolean any = false;
        if (tech != null) {
            for (var en : tech.slots().entrySet()) {
                if (CastPipeline.toggleOn(p, en.getValue())) {
                    CastPipeline.press(p, en.getKey().split("_")[0], false, p.getLookAngle(), -1);
                    any = true;
                    if (!all) return true;
                }
            }
        }
        if (d.infinityOn && InfinitySystem.active(p)) {
            InfinitySystem.disable(p);
            any = true;
        }
        return any;
    }

    /** Discards one living thing the target summoned (shikigami, decoys). */
    static boolean unsummonOne(LivingEntity t) {
        for (LivingEntity e : Owned.entities(t.getUUID(), LivingEntity.class)) {
            if (!e.isAlive()) continue;
            if (e.level() instanceof ServerLevel sl) spawn(sl, "tool_nullify", t, e.position(), new Vec3(0, 1, 0), e.getBbHeight(), 16);
            e.discard();
            Owned.forget(t.getUUID(), e);
            return true;
        }
        return false;
    }

    /** Black Rope: dispels one active technique or summon of the target. */
    public static boolean dispelOne(LivingEntity t) {
        if (t instanceof ServerPlayer p) {
            if (stopOneToggle(p, false)) return true;
            SorcererData d = p.getData(ModAttachments.SORCERER);
            if (d.simpleDomainOn) { CounterSystem.setSimpleDomain(p, false, "rope"); return true; }
            if (d.amplificationOn) { CounterSystem.setAmplification(p, false, "rope"); return true; }
            if (unsummonOne(p)) return true;
            if (CastPipeline.current(p) != null) { CastPipeline.cleanup(p, false); return true; }
            return false;
        }
        if (InfinitySystem.active(t)) { InfinitySystem.disable(t); return true; }
        return unsummonOne(t);
    }

    static SpellFx spawn(ServerLevel level, String kind, Entity owner, Vec3 at, Vec3 dir, float size, int life) {
        SpellFx fx = SpellFx.create(level, kind, "", at);
        fx.setOwner(owner).setSize(size).setLife(life).setDir(dir);
        level.addFreshEntity(fx);
        return fx;
    }

    // ------------------------------------------------------------------ Hollow Wicker Basket, Cursed Spectacles

    @SubscribeEvent
    static void onTick(PlayerTickEvent.Post e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        SorcererData d = p.getData(ModAttachments.SORCERER);
        if (holdsBasket(p) && d.origin.hasCe() && d.ce > 0) {
            d.ce = Math.max(0f, d.ce - BASKET_CE_PER_S / 20f);
            if (d.ce <= 0) p.displayClientMessage(Component.translatable("jjkcraft.tool.basket_empty").withStyle(ChatFormatting.RED), true);
        }
        if (p.tickCount % 20 == 0 && is(p.getItemBySlot(EquipmentSlot.HEAD), CursedTools.S_SPECTACLES) && !d.awakened()) {
            Awakening.awaken(p);
        }
    }

    @SubscribeEvent
    static void onAttack(AttackEntityEvent e) {
        if (!e.getEntity().level().isClientSide && holdsBasket(e.getEntity())) e.setCanceled(true);
    }

    @SubscribeEvent
    static void onUse(PlayerInteractEvent.RightClickItem e) {
        Player p = e.getEntity();
        if (p.level().isClientSide || !holdsBasket(p)) return;
        ItemStack s = e.getItemStack();
        if (!is(s, CursedTools.S_BASKET)) e.setCanceled(true); // both hands are on the basket
    }

    static Item item(CursedTools.Spec s) {
        return net.minecraft.core.registries.BuiltInRegistries.ITEM.get(JjkCraft.id(s.id()));
    }

    static boolean inHand(Player p, CursedTools.Spec s, InteractionHand h) {
        return is(p.getItemInHand(h), s);
    }
}
