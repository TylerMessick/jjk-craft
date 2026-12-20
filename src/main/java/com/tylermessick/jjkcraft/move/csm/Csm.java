package com.tylermessick.jjkcraft.move.csm;

import com.tylermessick.jjkcraft.entity.SpellFx;
import com.tylermessick.jjkcraft.entity.curse.CurseEntities;
import com.tylermessick.jjkcraft.entity.curse.CurseEntity;
import com.tylermessick.jjkcraft.move.Owned;
import com.tylermessick.jjkcraft.move.Fx;
import com.tylermessick.jjkcraft.move.techb.TechB;
import com.tylermessick.jjkcraft.move.techb.TechBData;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingExperienceDropEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The Curse Roster and released curses (Design tab, Cursed Spirit Manipulation).
 * <ul>
 *   <li>Absorbed curses are stored by id and grade in {@link TechBData#roster} (8 slots; Special grade takes 2).</li>
 *   <li>A released curse is a real curse entity of that kind, fighting for its master for its time: it hunts what the
 *       master fights (what the master hit, what hit the master, else the nearest hostile near the master), never the
 *       master or the master's other curses, leaves no drops, is not saved, and walks home when it strays. When its
 *       time runs out it returns to the roster; killed, it is gone from the roster.</li>
 *   <li>A mount (Prism Serpent) is released the same way but flown by {@link MountRam}; it takes only
 *       {@code damage_taken} of any damage.</li>
 * </ul>
 */
public final class Csm {
    private Csm() {}

    public static final String TECHNIQUE = "cursed_spirit_manipulation";
    public static final String OWNER_KEY = "jjkcraft_sm_owner";

    static final class Ally {
        final UUID owner;
        final UUID id;
        final long until;
        final float damageTaken;
        final boolean mount;

        Ally(UUID owner, UUID id, long until, float damageTaken, boolean mount) {
            this.owner = owner; this.id = id; this.until = until; this.damageTaken = damageTaken; this.mount = mount;
        }
    }

    static final Map<UUID, Ally> ALLIES = new HashMap<>();

    @Nullable
    static Ally ally(Entity e) {
        return e == null ? null : ALLIES.get(e.getUUID());
    }

    /** True if a and b are the same master's side (the master and its released curses). */
    static boolean friends(Entity a, Entity b) {
        UUID oa = a instanceof ServerPlayer ? a.getUUID() : ALLIES.containsKey(a.getUUID()) ? ALLIES.get(a.getUUID()).owner : null;
        UUID ob = b instanceof ServerPlayer ? b.getUUID() : ALLIES.containsKey(b.getUUID()) ? ALLIES.get(b.getUUID()).owner : null;
        return oa != null && oa.equals(ob);
    }

    /** Spawns a stored curse for its master at {@code pos}. Null if the type is unknown. */
    @Nullable
    static CurseEntity spawn(ServerPlayer owner, TechBData.Entry e, Vec3 pos, int life, float damageTaken, boolean mount) {
        ServerLevel l = owner.serverLevel();
        if (!CurseEntities.TYPES.containsKey(e.curse)) return null;
        EntityType<CurseEntity> type = CurseEntities.type(e.curse);
        CurseEntity c = type.create(l);
        if (c == null) return null;
        float yaw = owner.getYRot();
        c.moveTo(pos.x, pos.y, pos.z, yaw, 0);
        c.yHeadRot = yaw;
        c.yBodyRot = yaw;
        c.finalizeSpawn(l, l.getCurrentDifficultyAt(c.blockPosition()), MobSpawnType.MOB_SUMMONED, null);
        c.getPersistentData().putUUID(OWNER_KEY, owner.getUUID());
        c.setPersistenceRequired();
        l.addFreshEntity(c);
        Owned.add(owner.getUUID(), c);
        e.out = c.getUUID();
        ALLIES.put(c.getUUID(), new Ally(owner.getUUID(), c.getUUID(), l.getGameTime() + life, damageTaken, mount));
        TechB.sync(owner, true);
        return c;
    }

    /** Sends a released curse home: it unravels and its roster slot is filled again. */
    static void recall(ServerPlayer owner, Entity curse) {
        ALLIES.remove(curse.getUUID());
        if (curse.level() instanceof ServerLevel l && curse.isAlive()) {
            SpellFx fx = SpellFx.create(l, SmFx.RECALL, TECHNIQUE, curse.position());
            fx.setOwner(owner);
            fx.setSize(curse.getBbHeight());
            fx.setLen(curse.getBbWidth());
            fx.setTarget(owner.position().add(0, 1.2, 0));
            fx.setLife(18);
            l.addFreshEntity(fx);
            Owned.add(owner.getUUID(), fx);
        }
        if (curse.isPassenger() || curse.isVehicle()) curse.ejectPassengers();
        curse.discard();
        Owned.forget(owner.getUUID(), curse);
        TechBData b = TechB.data(owner);
        for (TechBData.Entry e : b.roster) if (curse.getUUID().equals(e.out)) e.out = null;
        TechB.sync(owner, true);
    }

    /** Every master's released curses come home (cleanup: death, logout, technique change). */
    static void recallAll(MinecraftServer server, UUID owner) {
        ServerPlayer p = server.getPlayerList().getPlayer(owner);
        Iterator<Ally> it = ALLIES.values().iterator();
        while (it.hasNext()) {
            Ally a = it.next();
            if (!a.owner.equals(owner)) continue;
            it.remove();
            for (ServerLevel l : server.getAllLevels()) {
                Entity e = l.getEntity(a.id);
                if (e != null) e.discard();
            }
        }
        if (p != null) {
            for (TechBData.Entry e : TechB.data(p).roster) e.out = null;
            TechB.sync(p, true);
        }
    }

    // ---------------------------------------------------------------- the allies' minds

    static void onServerTick(ServerTickEvent.Post e) {
        if (ALLIES.isEmpty()) return;
        MinecraftServer server = e.getServer();
        for (Ally a : List.copyOf(ALLIES.values())) {
            ServerPlayer owner = server.getPlayerList().getPlayer(a.owner);
            Entity ent = null;
            for (ServerLevel l : server.getAllLevels()) {
                ent = l.getEntity(a.id);
                if (ent != null) break;
            }
            if (ent == null || !ent.isAlive()) {
                if (ent == null || ent.isRemoved()) ALLIES.remove(a.id);
                continue;
            }
            if (owner == null || owner.level() != ent.level()) {
                ALLIES.remove(a.id);
                ent.discard();
                continue;
            }
            if (ent.level().getGameTime() >= a.until && !a.mount) {
                recall(owner, ent);
                continue;
            }
            if (a.mount || !(ent instanceof Mob m)) continue;
            think(owner, m);
        }
    }

    private static boolean validFoe(ServerPlayer owner, LivingEntity t, Mob self) {
        return t != null && t.isAlive() && t != owner && !friends(owner, t) && t.level() == self.level() && t.distanceTo(owner) < 28
                && !(t instanceof ServerPlayer sp && (sp.isCreative() || sp.isSpectator()));
    }

    private static void think(ServerPlayer owner, Mob m) {
        LivingEntity t = m.getTarget();
        if (t != null && !validFoe(owner, t, m)) {
            m.setTarget(null);
            t = null;
        }
        if (m.tickCount % 5 == 0) {
            LivingEntity want = null;
            LivingEntity hit = owner.getLastHurtMob();
            if (hit != null && owner.tickCount - owner.getLastHurtMobTimestamp() < 200 && validFoe(owner, hit, m)) want = hit;
            LivingEntity by = owner.getLastHurtByMob();
            if (want == null && by != null && validFoe(owner, by, m)) want = by;
            if (want == null && t == null) {
                for (LivingEntity x : Fx.around(m.level(), owner.position(), 14, owner)) {
                    if (x != m && x instanceof Enemy && validFoe(owner, x, m)) {
                        want = x;
                        break;
                    }
                }
            }
            if (want != null && want != t) m.setTarget(want);
        }
        double d = m.distanceTo(owner);
        if (m.getTarget() == null) {
            if (d > 24) {
                Vec3 p = Fx.surface(m.level(), owner.position().add(owner.getLookAngle().scale(-2)).add(0, 1, 0));
                m.teleportTo(p.x, p.y, p.z);
            } else if (d > 5 && m.tickCount % 10 == 0) {
                m.getNavigation().moveTo(owner, 1.1);
            }
        }
    }

    // ---------------------------------------------------------------- events

    static void onChangeTarget(LivingChangeTargetEvent e) {
        LivingEntity t = e.getNewAboutToBeSetTarget();
        if (t == null || e.getEntity().level().isClientSide) return;
        Ally a = ally(e.getEntity());
        if (a != null && friends(e.getEntity(), t)) e.setCanceled(true);
    }

    static void onDamage(LivingIncomingDamageEvent e) {
        LivingEntity v = e.getEntity();
        if (v.level().isClientSide || ALLIES.isEmpty()) return;
        Entity src = e.getSource().getEntity();
        if (src != null && src != v && friends(src, v)) {
            e.setCanceled(true);
            return;
        }
        Ally a = ally(v);
        if (a != null && a.damageTaken < 1f) e.setAmount(e.getAmount() * a.damageTaken);
    }

    static void onDeath(LivingDeathEvent e) {
        Ally a = ALLIES.remove(e.getEntity().getUUID());
        if (a == null) return;
        ServerPlayer owner = e.getEntity().level().getServer() == null ? null : e.getEntity().level().getServer().getPlayerList().getPlayer(a.owner);
        if (owner == null) return;
        TechBData b = TechB.data(owner);
        b.roster.removeIf(x -> e.getEntity().getUUID().equals(x.out));
        if (!b.roster.isEmpty()) b.selected = Math.floorMod(b.selected, b.roster.size());
        TechB.sync(owner, true);
    }

    static void onDrops(LivingDropsEvent e) {
        if (ALLIES.containsKey(e.getEntity().getUUID()) || e.getEntity().getPersistentData().hasUUID(OWNER_KEY)) e.setCanceled(true);
    }

    static void onXp(LivingExperienceDropEvent e) {
        if (ALLIES.containsKey(e.getEntity().getUUID()) || e.getEntity().getPersistentData().hasUUID(OWNER_KEY)) e.setCanceled(true);
    }

    /** A released curse saved by a crash or a forced save comes back as nothing: allies are never loaded as wild curses. */
    static void onJoin(EntityJoinLevelEvent e) {
        if (e.getLevel().isClientSide || !e.loadedFromDisk()) return;
        if (e.getEntity() instanceof CurseEntity c && c.getPersistentData().hasUUID(OWNER_KEY) && !ALLIES.containsKey(c.getUUID())) e.setCanceled(true);
    }
}
