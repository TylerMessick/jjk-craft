package com.tylermessick.jjkcraft.sentencing;

import com.tylermessick.jjkcraft.JjkCraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The mod's action log (Design tab, Deadly Sentencing trial): what every living thing did that a court can charge.
 * Kills of players, villagers and iron golems (marked provoked when the victim struck the killer first within 10 s),
 * damage done to players and villagers, broken binding vows, and blocks broken within 32 blocks of a village's meeting
 * point (griefing). Saved with the world (overworld SavedData "jjkcraft_action_log"); the court reads the last three
 * in-game days ({@link #WINDOW_T}).
 */
@EventBusSubscriber(modid = JjkCraft.MOD_ID)
public final class ActionLog extends SavedData {
    public static final long WINDOW_T = 72000L;
    static final int MAX_ENTRIES = 160;
    static final int PROVOKE_T = 200;
    static final int GRIEF_RADIUS = 32;

    public enum Kind { PLAYER_KILL, VILLAGER_KILL, GOLEM_KILL, VOW_BROKEN, HARM_PLAYER, HARM_VILLAGER, GRIEF }

    public record Entry(Kind kind, long tick, float amount, boolean provoked, String note) {
        CompoundTag save() {
            CompoundTag t = new CompoundTag();
            t.putString("k", kind.name());
            t.putLong("t", tick);
            t.putFloat("a", amount);
            t.putBoolean("p", provoked);
            t.putString("n", note);
            return t;
        }

        static Entry load(CompoundTag t) {
            Kind k;
            try {
                k = Kind.valueOf(t.getString("k"));
            } catch (IllegalArgumentException e) {
                return null;
            }
            return new Entry(k, t.getLong("t"), t.getFloat("a"), t.getBoolean("p"), t.getString("n"));
        }
    }

    private final Map<UUID, List<Entry>> log = new HashMap<>();
    /** (attacker, victim) -> last tick the attacker struck the victim; for "provoked" kills. In memory only. */
    private static final Map<Long, Long> STRUCK = new HashMap<>();

    public static ActionLog get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(ActionLog::new, ActionLog::load), "jjkcraft_action_log");
    }

    static ActionLog load(CompoundTag tag, HolderLookup.Provider p) {
        ActionLog a = new ActionLog();
        CompoundTag all = tag.getCompound("log");
        for (String k : all.getAllKeys()) {
            UUID id;
            try {
                id = UUID.fromString(k);
            } catch (IllegalArgumentException e) {
                continue;
            }
            List<Entry> l = new ArrayList<>();
            for (Tag t : all.getList(k, Tag.TAG_COMPOUND)) {
                Entry en = Entry.load((CompoundTag) t);
                if (en != null) l.add(en);
            }
            a.log.put(id, l);
        }
        return a;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider p) {
        CompoundTag all = new CompoundTag();
        log.forEach((id, l) -> {
            ListTag lt = new ListTag();
            for (Entry e : l) lt.add(e.save());
            all.put(id.toString(), lt);
        });
        tag.put("log", all);
        return tag;
    }

    public void add(UUID who, Entry e) {
        List<Entry> l = log.computeIfAbsent(who, k -> new ArrayList<>());
        // repeated harm within 5 s folds into one entry, so a long fight is one line of the record
        if (!l.isEmpty() && (e.kind == Kind.HARM_PLAYER || e.kind == Kind.HARM_VILLAGER || e.kind == Kind.GRIEF)) {
            Entry last = l.get(l.size() - 1);
            if (last.kind == e.kind && e.tick - last.tick < 100) {
                l.set(l.size() - 1, new Entry(e.kind, e.tick, last.amount + e.amount, last.provoked, last.note));
                setDirty();
                return;
            }
        }
        l.add(e);
        while (l.size() > MAX_ENTRIES) l.remove(0);
        setDirty();
    }

    /** The entries of {@code who} in the last {@link #WINDOW_T} ticks, oldest first. */
    public List<Entry> recent(UUID who, long now) {
        List<Entry> l = log.get(who);
        if (l == null) return List.of();
        List<Entry> out = new ArrayList<>();
        for (Entry e : l) if (now - e.tick <= WINDOW_T) out.add(e);
        return out;
    }

    public void clear(UUID who) {
        if (log.remove(who) != null) setDirty();
    }

    // ------------------------------------------------------------------ recording

    public static void record(Entity who, Kind kind, float amount, String note) {
        record(who, kind, amount, false, note);
    }

    public static void record(Entity who, Kind kind, float amount, boolean provoked, String note) {
        if (who == null || who.level().isClientSide || who.getServer() == null) return;
        get(who.getServer()).add(who.getUUID(), new Entry(kind, who.level().getGameTime(), amount, provoked, note));
    }

    public static List<Entry> recent(Entity who) {
        if (who.getServer() == null) return List.of();
        return get(who.getServer()).recent(who.getUUID(), who.level().getGameTime());
    }

    private static long pair(Entity a, Entity b) {
        return ((long) a.getUUID().hashCode() << 32) ^ (b.getUUID().hashCode() & 0xffffffffL);
    }

    @Nullable
    private static LivingEntity attacker(net.minecraft.world.damagesource.DamageSource src) {
        Entity e = src.getEntity();
        return e instanceof LivingEntity le ? le : null;
    }

    static boolean charged(LivingEntity victim) {
        return victim instanceof Player || victim instanceof AbstractVillager || victim instanceof IronGolem;
    }

    @SubscribeEvent
    static void onDamage(LivingDamageEvent.Post e) {
        LivingEntity victim = e.getEntity();
        if (victim.level().isClientSide) return;
        LivingEntity by = attacker(e.getSource());
        if (by == null || by == victim || e.getNewDamage() <= 0) return;
        STRUCK.put(pair(by, victim), victim.level().getGameTime());
        if (STRUCK.size() > 4096) STRUCK.clear();
        // harm counts only the health it took: overkill on a death is the kill's count, not extra harm
        float dealt = Math.min(e.getNewDamage(), victim.getHealth() + victim.getAbsorptionAmount());
        if (victim instanceof Player) record(by, Kind.HARM_PLAYER, dealt, victim.getName().getString());
        else if (victim instanceof AbstractVillager) record(by, Kind.HARM_VILLAGER, dealt, victim.getName().getString());
    }

    @SubscribeEvent
    static void onDeath(LivingDeathEvent e) {
        LivingEntity victim = e.getEntity();
        if (victim.level().isClientSide || !charged(victim)) return;
        LivingEntity by = attacker(e.getSource());
        if (by == null || by == victim) return;
        Long struck = STRUCK.get(pair(victim, by));
        boolean provoked = struck != null && victim.level().getGameTime() - struck <= PROVOKE_T;
        Kind k = victim instanceof Player ? Kind.PLAYER_KILL : victim instanceof AbstractVillager ? Kind.VILLAGER_KILL : Kind.GOLEM_KILL;
        record(by, k, 1f, provoked, victim.getName().getString());
    }

    @SubscribeEvent
    static void onBreak(BlockEvent.BreakEvent e) {
        Player p = e.getPlayer();
        if (!(e.getLevel() instanceof ServerLevel level) || p == null || p.isCreative()) return;
        BlockPos pos = e.getPos();
        boolean village = level.getPoiManager().findClosest(h -> h.is(PoiTypes.MEETING), pos, GRIEF_RADIUS, PoiManager.Occupancy.ANY).isPresent();
        if (village) record(p, Kind.GRIEF, 1f, "village");
    }

    @SubscribeEvent
    static void onStopping(ServerStoppingEvent e) {
        STRUCK.clear();
    }
}
