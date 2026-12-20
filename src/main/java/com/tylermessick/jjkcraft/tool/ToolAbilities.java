package com.tylermessick.jjkcraft.tool;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.combat.Freeze;
import com.tylermessick.jjkcraft.entity.SpellFx;
import com.tylermessick.jjkcraft.entity.curse.CurseEntity;
import com.tylermessick.jjkcraft.move.Fx;
import com.tylermessick.jjkcraft.move.Hit;
import com.tylermessick.jjkcraft.move.Scheduler;
import com.tylermessick.jjkcraft.vow.VowSounds;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Cursed tool abilities on use (right click).
 * <ul>
 *   <li>Kamutoke: a lightning strike on the target (or spot) under the crosshair within 12 blocks, 16 HP; 60 s cooldown
 *       (canon: one use per CE refill).</li>
 *   <li>Chain of a Thousand Miles: lashes out up to 30 blocks, 6 HP and a tug; with the Inverted Spear in the other hand
 *       the spear flies on the chain (9 HP, passes Infinity, nullifies).</li>
 *   <li>Black Rope: wraps the target within 6 blocks for 2 s and dispels one active technique or summon; 5 uses.</li>
 *   <li>Inventory Curse: opens its 27-slot belly; it holds anything, unique tools too (not itself).</li>
 *   <li>Prison Realm: opens on a boss-tier target within 4 blocks; held there 1 s straight, it seals the target for
 *       1 minute. One use per world, recharged after 7 days.</li>
 * </ul>
 */
@EventBusSubscriber(modid = JjkCraft.MOD_ID)
public final class ToolAbilities {
    private ToolAbilities() {}

    public static final int KAMUTOKE_RANGE = 12, KAMUTOKE_CD_T = 1200, CHAIN_RANGE = 30, CHAIN_CD_T = 30, ROPE_RANGE = 6, ROPE_USES = 5,
            ROPE_WRAP_T = 40, PRISON_RANGE = 4, PRISON_HOLD_T = 20, PRISON_SEAL_T = 1200;
    public static final long PRISON_RECHARGE_T = 7L * 24000L;
    public static final float KAMUTOKE_DAMAGE = 16, CHAIN_DAMAGE = 6, CHAIN_SPEAR_DAMAGE = 9;

    public static boolean hasUse(CursedTools.Spec s) {
        return s == CursedTools.S_KAMUTOKE || s == CursedTools.S_CHAIN || s == CursedTools.S_ROPE || s == CursedTools.S_INVENTORY
                || s == CursedTools.S_PRISON;
    }

    public static InteractionResultHolder<ItemStack> use(ServerPlayer p, InteractionHand hand, ItemStack s, CursedTools.Spec spec) {
        boolean ok;
        if (spec == CursedTools.S_KAMUTOKE) ok = kamutoke(p, s);
        else if (spec == CursedTools.S_CHAIN) ok = chain(p, s);
        else if (spec == CursedTools.S_ROPE) ok = rope(p, hand, s);
        else if (spec == CursedTools.S_INVENTORY) ok = InventoryCurse.open(p, hand);
        else if (spec == CursedTools.S_PRISON) ok = prison(p);
        else return InteractionResultHolder.pass(s);
        return ok ? InteractionResultHolder.success(s) : InteractionResultHolder.fail(s);
    }

    // ------------------------------------------------------------------ Kamutoke

    static boolean kamutoke(ServerPlayer p, ItemStack s) {
        ServerLevel level = p.serverLevel();
        Vec3 look = p.getLookAngle();
        LivingEntity t = Fx.lookTarget(p, look, KAMUTOKE_RANGE);
        Vec3 at = t != null ? t.position() : Fx.surface(level, Fx.rayEnd(p, look, KAMUTOKE_RANGE).add(0, 0.5, 0));
        p.getCooldowns().addCooldown(s.getItem(), KAMUTOKE_CD_T);
        p.swing(InteractionHand.MAIN_HAND, true);
        SpellFx fx = SpellFx.create(level, "tool_lightning", "", at);
        fx.setOwner(p).setSize(1f).setLen(24f).setLife(14).setStyle((int) (level.getGameTime() & 0xffff));
        fx.setTarget(p.getEyePosition().add(look.scale(0.6)));
        level.addFreshEntity(fx);
        level.playSound(null, at.x, at.y, at.z, VowSounds.KAMUTOKE.get(), SoundSource.PLAYERS, 3f, 1f);
        for (LivingEntity e : Fx.around(level, at.add(0, 1, 0), 1.8, p)) {
            Hit.strike(p, null, e, KAMUTOKE_DAMAGE, List.of(Hit.RAW, "lightning", "cursed_tool"));
            e.igniteForSeconds(2);
        }
        return true;
    }

    // ------------------------------------------------------------------ Chain

    static boolean chain(ServerPlayer p, ItemStack s) {
        ServerLevel level = p.serverLevel();
        Vec3 look = p.getLookAngle();
        LivingEntity t = Fx.lookTarget(p, look, CHAIN_RANGE);
        boolean spear = ToolEffects.is(p.getOffhandItem(), CursedTools.S_SPEAR);
        Vec3 end = t != null ? t.position().add(0, t.getBbHeight() * 0.55, 0) : Fx.rayEnd(p, look, CHAIN_RANGE);
        int travel = Math.max(3, (int) Math.ceil(p.getEyePosition().distanceTo(end) / 6.0));
        p.getCooldowns().addCooldown(s.getItem(), CHAIN_CD_T);
        p.swing(InteractionHand.MAIN_HAND, true);
        SpellFx fx = SpellFx.create(level, "tool_chain", "", p.position());
        fx.setOwner(p).setFollow(p).setSize(spear ? 1 : 0).setLen(travel).setLife(travel + 10).setTarget(end);
        level.addFreshEntity(fx);
        level.playSound(null, p.blockPosition(), VowSounds.CHAIN.get(), SoundSource.PLAYERS, 1f, 1f);
        if (t == null) return true;
        Scheduler.schedule(p.getUUID(), travel, () -> {
            if (!t.isAlive() || t.distanceTo(p) > CHAIN_RANGE + 2) return;
            List<String> tags = spear ? List.of(Hit.RAW, "inverted_spear", "chain_spear", "cursed_tool") : List.of(Hit.RAW, "cursed_tool");
            float dealt = Hit.strike(p, null, t, spear ? CHAIN_SPEAR_DAMAGE : CHAIN_DAMAGE, tags);
            if (spear && dealt > 0) ToolEffects.nullify(t, p, level.getGameTime());
            Vec3 pull = p.position().subtract(t.position()).normalize().scale(0.55);
            t.setDeltaMovement(t.getDeltaMovement().add(pull.x, 0.2, pull.z));
            t.hurtMarked = true;
            level.playSound(null, t.blockPosition(), VowSounds.CHAIN.get(), SoundSource.PLAYERS, 0.8f, 1.4f);
        });
        return true;
    }

    // ------------------------------------------------------------------ Black Rope

    static boolean rope(ServerPlayer p, InteractionHand hand, ItemStack s) {
        LivingEntity t = Fx.lookTarget(p, p.getLookAngle(), ROPE_RANGE);
        if (t == null) return false;
        ServerLevel level = p.serverLevel();
        Fx.root(t, ROPE_WRAP_T);
        boolean dispelled = ToolEffects.dispelOne(t);
        SpellFx fx = SpellFx.create(level, "tool_rope", "", t.position());
        fx.setOwner(p).setFollow(t).setSize(t.getBbHeight()).setLen(t.getBbWidth()).setLife(ROPE_WRAP_T).setStyle(dispelled ? 1 : 0);
        fx.setTarget(p.position());
        level.addFreshEntity(fx);
        level.playSound(null, t.blockPosition(), VowSounds.ROPE.get(), SoundSource.PLAYERS, 1f, 1f);
        p.swing(hand, true);
        s.hurtAndBreak(1, p, hand == InteractionHand.MAIN_HAND ? net.minecraft.world.entity.EquipmentSlot.MAINHAND : net.minecraft.world.entity.EquipmentSlot.OFFHAND);
        p.getCooldowns().addCooldown(s.getItem(), 20);
        return true;
    }

    // ------------------------------------------------------------------ Prison Realm

    /** One use per world: when it was last used (SavedData). */
    public static final class PrisonData extends SavedData {
        long lastUse = Long.MIN_VALUE;

        static PrisonData get(MinecraftServer s) {
            return s.overworld().getDataStorage().computeIfAbsent(new SavedData.Factory<>(PrisonData::new, PrisonData::load), "jjkcraft_prison_realm");
        }

        static PrisonData load(CompoundTag t, HolderLookup.Provider p) {
            PrisonData d = new PrisonData();
            d.lastUse = t.contains("last") ? t.getLong("last") : Long.MIN_VALUE;
            return d;
        }

        @Override
        public CompoundTag save(CompoundTag t, HolderLookup.Provider p) {
            if (lastUse != Long.MIN_VALUE) t.putLong("last", lastUse);
            return t;
        }
    }

    public static long prisonReadyIn(MinecraftServer s) {
        PrisonData d = PrisonData.get(s);
        if (d.lastUse == Long.MIN_VALUE) return 0;
        return Math.max(0, d.lastUse + PRISON_RECHARGE_T - s.overworld().getGameTime());
    }

    public static void resetPrison(MinecraftServer s) {
        PrisonData d = PrisonData.get(s);
        d.lastUse = Long.MIN_VALUE;
        d.setDirty();
    }

    /** Boss-tier: Grade 1 and above curses, bosses, players, or anything with 100+ max HP. */
    public static boolean bossTier(LivingEntity e) {
        if (e instanceof Player) return true;
        if (e instanceof CurseEntity c && c.grade() >= 3) return true;
        return e.getMaxHealth() >= 100;
    }

    record Opening(UUID user, UUID target, ServerLevel level, long start, SpellFx fx) {}

    private static final Map<UUID, Opening> OPENING = new HashMap<>();
    private static final Map<UUID, Long> SEALED = new HashMap<>();

    static boolean prison(ServerPlayer p) {
        long wait = prisonReadyIn(p.server);
        if (wait > 0) {
            p.displayClientMessage(Component.translatable("jjkcraft.tool.prison_recharging", (wait + 23999) / 24000).withStyle(ChatFormatting.GRAY), true);
            return false;
        }
        if (OPENING.containsKey(p.getUUID())) return false;
        LivingEntity t = Fx.lookTarget(p, p.getLookAngle(), PRISON_RANGE);
        if (t == null) {
            p.displayClientMessage(Component.translatable("jjkcraft.tool.prison_no_target").withStyle(ChatFormatting.GRAY), true);
            return false;
        }
        if (!bossTier(t)) {
            p.displayClientMessage(Component.translatable("jjkcraft.tool.prison_too_weak").withStyle(ChatFormatting.GRAY), true);
            return false;
        }
        ServerLevel level = p.serverLevel();
        SpellFx fx = SpellFx.create(level, "tool_prison", "", t.position());
        fx.setOwner(p).setFollow(t).setSize(Math.max(t.getBbWidth(), t.getBbHeight())).setStyle(0).setLife(PRISON_HOLD_T + 6);
        level.addFreshEntity(fx);
        OPENING.put(p.getUUID(), new Opening(p.getUUID(), t.getUUID(), level, level.getGameTime(), fx));
        level.playSound(null, t.blockPosition(), VowSounds.PRISON_OPEN.get(), SoundSource.PLAYERS, 1.3f, 1f);
        return true;
    }

    public static boolean sealed(LivingEntity e) {
        Long until = SEALED.get(e.getUUID());
        return until != null && until > e.level().getGameTime();
    }

    @SubscribeEvent
    static void onServerTick(ServerTickEvent.Post e) {
        if (OPENING.isEmpty() && SEALED.isEmpty()) return;
        for (Iterator<Opening> it = OPENING.values().iterator(); it.hasNext(); ) {
            Opening o = it.next();
            ServerPlayer user = o.level.getServer().getPlayerList().getPlayer(o.user);
            var ent = o.level.getEntity(o.target);
            long now = o.level.getGameTime();
            if (user == null || !(ent instanceof LivingEntity t) || !t.isAlive() || user.level() != o.level || t.distanceTo(user) > PRISON_RANGE + 0.5) {
                o.fx.discard();
                it.remove();
                continue;
            }
            if (now - o.start >= PRISON_HOLD_T) {
                it.remove();
                o.fx.discard();
                seal(user, t, now);
            }
        }
        SEALED.entrySet().removeIf(en -> en.getValue() < e.getServer().overworld().getGameTime() - 40);
    }

    static void seal(ServerPlayer user, LivingEntity t, long now) {
        ServerLevel level = (ServerLevel) t.level();
        PrisonData d = PrisonData.get(level.getServer());
        d.lastUse = level.getServer().overworld().getGameTime();
        d.setDirty();
        SEALED.put(t.getUUID(), now + PRISON_SEAL_T);
        Freeze.hold(t, now + PRISON_SEAL_T, Freeze.Kind.CINEMATIC);
        SpellFx fx = SpellFx.create(level, "tool_prison", "", t.position());
        fx.setOwner(user).setFollow(t).setSize(Math.max(t.getBbWidth(), t.getBbHeight())).setStyle(1).setLife(PRISON_SEAL_T);
        level.addFreshEntity(fx);
        level.playSound(null, t.blockPosition(), VowSounds.PRISON_SEAL.get(), SoundSource.PLAYERS, 1.6f, 1f);
        user.displayClientMessage(Component.translatable("jjkcraft.tool.prison_sealed", t.getDisplayName()).withStyle(ChatFormatting.DARK_PURPLE), true);
    }

    /** A sealed target takes no damage while it is in the Prison Realm. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    static void onIncoming(LivingIncomingDamageEvent e) {
        if (!SEALED.isEmpty() && sealed(e.getEntity())) e.setCanceled(true);
    }

    @SubscribeEvent
    static void onStopping(ServerStoppingEvent e) {
        OPENING.clear();
        SEALED.clear();
    }

    static boolean isPlayer(Player p) { return p != null; }
}
