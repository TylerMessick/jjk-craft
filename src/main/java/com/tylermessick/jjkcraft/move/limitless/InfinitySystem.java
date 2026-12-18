package com.tylermessick.jjkcraft.move.limitless;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.combat.BlackFlash;
import com.tylermessick.jjkcraft.core.ModAttachments;
import com.tylermessick.jjkcraft.core.SorcererData;
import com.tylermessick.jjkcraft.entity.SpellFx;
import com.tylermessick.jjkcraft.move.Hit;
import com.tylermessick.jjkcraft.move.Moves;
import com.tylermessick.jjkcraft.move.Owned;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Infinity (Limitless, Z): while on, space around the holder never finishes closing. Projectiles heading in slow down
 * geometrically (each tick they cover a fixed share of what is left), hang {@code stop_radius} blocks out, and drop when
 * Infinity ends or after {@code hang_t}. Living attackers are held {@code melee_gap} blocks off the body, so their
 * fists stop short, and every melee, projectile or technique hit without a bypass is cancelled where it meets the
 * shell. Bypass: the move's {@code bypass} list (Domain Amplification, sure-hit, Inverted Spear, Black Flash, soul).
 *
 * <p>State lives here, keyed by holder, not in the cast pipeline, so any LivingEntity can hold Infinity (tests use a
 * fake player that is not in the server's player list).
 */
@EventBusSubscriber(modid = JjkCraft.MOD_ID)
public final class InfinitySystem {
    private InfinitySystem() {}

    /** Scoreboard tag on a projectile entity that lets it through Infinity (Inverted Spear throws, test arrows). */
    public static final String BYPASS_TAG = "jjkcraft.bypass_infinity";

    public record Holder(LivingEntity entity, float stop, float gap, float slowShare, float slowZone, int hangT, Set<String> bypass) {}

    private static final class Held {
        final UUID holder;
        final boolean prevNoGravity;
        @Nullable Vec3 pos;      // set once it hangs
        Vec3 dir;                // its heading when it was caught
        int hangTicks;
        @Nullable SpellFx fx;

        Held(UUID holder, boolean prevNoGravity, Vec3 dir) {
            this.holder = holder;
            this.prevNoGravity = prevNoGravity;
            this.dir = dir;
        }
    }

    private static final Map<UUID, Holder> ACTIVE = new HashMap<>();
    private static final Map<Projectile, Held> HELD = new HashMap<>();
    /** Projectiles Infinity let go of (they keep falling, never caught again). */
    private static final Set<Projectile> DROPPED = java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());
    /** Last ripple tick per attacker, so a flurry of hits makes one ripple at a time. */
    private static final Map<Integer, Long> RIPPLE = new HashMap<>();

    // ---------------------------------------------------------------- on / off

    public static void enable(LivingEntity e, float stop, float gap, float slowShare, float slowZone, int hangT, List<String> bypass) {
        ACTIVE.put(e.getUUID(), new Holder(e, stop, gap, slowShare, slowZone, hangT, new HashSet<>(bypass)));
        if (e instanceof Player p) p.getData(ModAttachments.SORCERER).infinityOn = true;
    }

    public static void disable(LivingEntity e) {
        ACTIVE.remove(e.getUUID());
        if (e instanceof Player p) p.getData(ModAttachments.SORCERER).infinityOn = false;
        // everything it was holding drops where it hangs
        Iterator<Map.Entry<Projectile, Held>> it = HELD.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Projectile, Held> en = it.next();
            if (en.getValue().holder.equals(e.getUUID())) {
                drop(en.getKey(), en.getValue());
                it.remove();
            }
        }
    }

    @Nullable
    public static Holder holder(Entity e) {
        Holder h = ACTIVE.get(e.getUUID());
        return h != null && h.entity == e ? h : null;
    }

    public static boolean active(Entity e) {
        return holder(e) != null;
    }

    /** Number of projectiles currently hanging (or slowing) in front of {@code e}. */
    public static int holding(Entity e) {
        int n = 0;
        for (Held h : HELD.values()) if (h.holder.equals(e.getUUID())) n++;
        return n;
    }

    // ---------------------------------------------------------------- bypass rules

    static boolean bypassedBy(Holder h, @Nullable Entity attacker, Set<String> tags) {
        if (attacker == h.entity) return true;
        if (attacker instanceof Player p) {
            SorcererData d = p.getData(ModAttachments.SORCERER);
            if (d.amplificationOn && h.bypass.contains("amplification")) return true;
            if (h.bypass.contains("inverted_spear") && heldSpear(p)) return true;
        }
        if (tags.contains(Hit.IGNORES_INFINITY)) return true;
        for (String b : h.bypass) if (tags.contains(b)) return true;
        return false;
    }

    private static boolean heldSpear(LivingEntity e) {
        var id = BuiltInRegistries.ITEM.getKey(e.getMainHandItem().getItem());
        return id.getPath().contains("inverted_spear");
    }

    /** The Hit blocker: technique hits on a holder are cancelled unless they carry a bypass tag. */
    static boolean blocksTechnique(Hit.Info info) {
        Holder h = holder(info.target());
        if (h == null || bypassedBy(h, info.attacker(), info.tags())) return false;
        if (info.attacker() != null) ripple(h, info.attacker(), info.attacker().getBoundingBox().getCenter());
        return true;
    }

    // ---------------------------------------------------------------- damage

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    static void onIncoming(LivingIncomingDamageEvent e) {
        LivingEntity target = e.getEntity();
        if (target.level().isClientSide) return;
        Holder h = holder(target);
        if (h == null) return;
        DamageSource src = e.getSource();
        if (src instanceof Hit.TechniqueDamageSource) return; // the Hit blocker already judged it
        if (src.is(BlackFlash.DAMAGE)) return;                // Black Flash distorts space: it lands
        Entity direct = src.getDirectEntity(), cause = src.getEntity();
        if (direct == null && cause == null) return;          // falls, fire, drowning: not an attack
        Set<String> tags = new HashSet<>();
        if (direct != null) tags.addAll(direct.getTags());
        if (direct != null && direct.getTags().contains(BYPASS_TAG)) return;
        if (bypassedBy(h, cause, tags)) return;
        boolean projectile = direct instanceof Projectile || src.is(DamageTypeTags.IS_PROJECTILE);
        boolean melee = !projectile && direct instanceof LivingEntity && !src.is(DamageTypeTags.IS_EXPLOSION);
        if (!projectile && !melee) return;
        e.setCanceled(true);
        Entity from = direct != null ? direct : cause;
        if (melee) ripple(h, from, from.getBoundingBox().getCenter().add(0, from.getBbHeight() * 0.15, 0));
    }

    /** A projectile that would still touch the holder (spawned inside the shell, too fast) never lands. */
    @SubscribeEvent
    static void onImpact(ProjectileImpactEvent e) {
        if (!(e.getRayTraceResult() instanceof net.minecraft.world.phys.EntityHitResult r)) return;
        Holder h = holder(r.getEntity());
        if (h == null) return;
        Projectile p = e.getProjectile();
        if (p.getTags().contains(BYPASS_TAG) || bypassedBy(h, p.getOwner(), p.getTags())) return;
        e.setCanceled(true);
        if (!HELD.containsKey(p) && !DROPPED.contains(p)) {
            Vec3 v = p.getDeltaMovement();
            catchAt(h, p, v.lengthSqr() < 1e-6 ? h.entity.position().subtract(p.position()).normalize() : v.normalize());
        }
    }

    // ---------------------------------------------------------------- per tick

    @SubscribeEvent
    static void onLevelTick(LevelTickEvent.Post e) {
        if (!(e.getLevel() instanceof ServerLevel level) || (ACTIVE.isEmpty() && HELD.isEmpty())) return;
        long now = level.getGameTime();
        for (Holder h : new ArrayList<>(ACTIVE.values())) {
            LivingEntity le = h.entity;
            if (le.level() != level) continue;
            if (le.isRemoved() || !le.isAlive()) {
                disable(le);
                continue;
            }
            projectiles(level, h);
            bodies(level, h);
        }
        // held projectiles: keep them hanging, let them go when they run out of momentum
        Iterator<Map.Entry<Projectile, Held>> it = HELD.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Projectile, Held> en = it.next();
            Projectile p = en.getKey();
            Held st = en.getValue();
            if (p.level() != level) continue;
            Holder h = ACTIVE.get(st.holder);
            if (p.isRemoved() || h == null) {
                if (!p.isRemoved()) drop(p, st);
                else if (st.fx != null) st.fx.discard();
                it.remove();
                continue;
            }
            if (st.pos == null) continue; // still slowing
            st.hangTicks++;
            AABB shell = h.entity.getBoundingBox().inflate(h.stop);
            Vec3 c = p.position();
            // the holder walked into it: space keeps it at the shell's edge
            if (shell.contains(c)) {
                Vec3 out = c.subtract(h.entity.getBoundingBox().getCenter());
                out = new Vec3(out.x, 0, out.z);
                if (out.lengthSqr() < 1e-4) out = st.dir.scale(-1);
                Vec3 edge = pushOut(shell, c, out.normalize());
                st.pos = edge;
            }
            if (st.hangTicks >= h.hangT || st.pos.distanceTo(shell.getCenter()) > shell.getSize() + 4) {
                drop(p, st);
                it.remove();
                continue;
            }
            hang(p, st);
        }
        RIPPLE.values().removeIf(t -> now - t > 200);
    }

    /** Catch and slow every projectile heading into the shell. */
    private static void projectiles(ServerLevel level, Holder h) {
        AABB body = h.entity.getBoundingBox();
        AABB shell = body.inflate(h.stop);
        for (Projectile p : level.getEntitiesOfClass(Projectile.class, shell.inflate(h.slowZone + 10))) {
            if (HELD.containsKey(p) || DROPPED.contains(p) || p.getOwner() == h.entity) continue;
            if (p.getTags().contains(BYPASS_TAG) || bypassedBy(h, p.getOwner(), p.getTags())) continue;
            Vec3 v = p.getDeltaMovement();
            double speed = v.length();
            Vec3 c = p.position();
            if (shell.contains(c)) {
                catchAt(h, p, speed < 1e-3 ? body.getCenter().subtract(c).normalize() : v.scale(1 / speed));
                continue;
            }
            if (speed < 0.05) continue;
            Vec3 dir = v.scale(1 / speed);
            var entry = shell.clip(c, c.add(dir.scale(h.slowZone + speed * 3 + 2)));
            if (entry.isEmpty()) continue; // passing by
            double s = entry.get().distanceTo(c);
            if (s > h.slowZone + speed) continue; // not close yet
            catchAt(h, p, dir);
        }
    }

    private static void catchAt(Holder h, Projectile p, Vec3 dir) {
        Held st = new Held(h.entity.getUUID(), p.isNoGravity(), dir);
        HELD.put(p, st);
        p.setNoGravity(true);
        // the dimple in space where it presses in, facing back the way it came
        SpellFx fx = SpellFx.create((ServerLevel) p.level(), "infinity_dimple", "limitless", p.position());
        fx.setOwner(h.entity);
        fx.setSize(0.75f);
        fx.setLife(0);
        fx.setDir(dir.scale(-1));
        fx.setFollow(p);
        p.level().addFreshEntity(fx);
        Owned.add(h.entity.getUUID(), fx);
        st.fx = fx;
        slow(h, p, st);
    }

    /** Called for slowing projectiles every tick (also from {@link #onLevelTick} through the HELD loop). */
    private static void slow(Holder h, Projectile p, Held st) {
        AABB shell = h.entity.getBoundingBox().inflate(h.stop);
        Vec3 c = p.position();
        if (shell.contains(c)) {
            st.pos = pushOut(shell, c, st.dir.scale(-1));
            hang(p, st);
            return;
        }
        var entry = shell.clip(c, c.add(st.dir.scale(64)));
        double s = entry.map(x -> x.distanceTo(c)).orElse(0.0);
        if (entry.isEmpty() || s < 0.04) {
            st.pos = c;
            hang(p, st);
            return;
        }
        // Zeno's approach: cover a fixed share of what is left, so it never arrives
        double step = s * h.slowShare;
        p.setDeltaMovement(st.dir.scale(Math.max(step, 1e-3)));
        p.hasImpulse = true;
        p.hurtMarked = true;
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    static void onLevelTickSlow(LevelTickEvent.Pre e) {
        if (!(e.getLevel() instanceof ServerLevel level) || HELD.isEmpty()) return;
        for (Map.Entry<Projectile, Held> en : new ArrayList<>(HELD.entrySet())) {
            Projectile p = en.getKey();
            Held st = en.getValue();
            if (p.level() != level || p.isRemoved() || st.pos != null) continue;
            Holder h = ACTIVE.get(st.holder);
            if (h != null) slow(h, p, st);
        }
    }

    private static void hang(Projectile p, Held st) {
        p.setNoGravity(true);
        if (st.pos != null && p.position().distanceToSqr(st.pos) > 1e-6) p.setPos(st.pos);
        // a whisper of motion along its heading keeps arrows pointing the way they flew
        p.setDeltaMovement(st.dir.scale(1e-4));
        p.hasImpulse = true;
        p.hurtMarked = true;
    }

    private static void drop(Projectile p, Held st) {
        p.setNoGravity(st.prevNoGravity);
        p.setDeltaMovement(st.dir.scale(0.02).add(0, -0.05, 0));
        p.hasImpulse = true;
        p.hurtMarked = true;
        DROPPED.add(p);
        if (st.fx != null) st.fx.discard();
    }

    private static Vec3 pushOut(AABB shell, Vec3 c, Vec3 out) {
        var exit = shell.clip(c.add(out.scale(16)), c);
        return exit.map(x -> x.add(out.scale(0.02))).orElse(c);
    }

    /** Living bodies (mobs, players) are held {@code gap} blocks off the holder: fists stop short. */
    private static void bodies(ServerLevel level, Holder h) {
        if (h.gap <= 0) return;
        AABB body = h.entity.getBoundingBox();
        AABB keep = body.inflate(h.gap, 0, h.gap);
        for (LivingEntity o : level.getEntitiesOfClass(LivingEntity.class, keep, x -> x != h.entity && x.isAlive() && !x.isSpectator())) {
            if (o.isPassengerOfSameVehicle(h.entity) || o.getVehicle() == h.entity || h.entity.getVehicle() == o) continue;
            if (bypassedBy(h, o, o.getTags())) continue;
            Vec3 d = o.position().subtract(h.entity.position());
            d = new Vec3(d.x, 0, d.z);
            if (d.lengthSqr() < 1e-4) d = Lm.fwd(o.getLookAngle()).scale(-1);
            Vec3 n = d.normalize();
            double need = Math.abs(n.x) * (body.getXsize() / 2 + h.gap + o.getBbWidth() / 2)
                    + Math.abs(n.z) * (body.getZsize() / 2 + h.gap + o.getBbWidth() / 2);
            double have = d.length();
            if (have >= need) continue;
            Vec3 to = h.entity.position().add(n.scale(need)).add(0, o.getY() - h.entity.getY(), 0);
            Vec3 v = o.getDeltaMovement();
            double inward = v.dot(n);
            if (o instanceof Player) {
                o.setDeltaMovement(v.subtract(n.scale(Math.min(0, inward))).add(n.scale((need - have) * 0.5)));
                o.hurtMarked = true;
            } else {
                o.setPos(to.x, o.getY(), to.z);
                if (inward < 0) o.setDeltaMovement(v.subtract(n.scale(inward)));
            }
        }
    }

    /** The space distortion where an attack meets the shell (throttled per attacker). */
    static void ripple(Holder h, Entity from, Vec3 at) {
        long now = h.entity.level().getGameTime();
        Long last = RIPPLE.get(from.getId());
        if (last != null && now - last < 6) return;
        RIPPLE.put(from.getId(), now);
        Vec3 c = h.entity.getBoundingBox().getCenter();
        Vec3 out = at.subtract(c);
        out = new Vec3(out.x, out.y * 0.35, out.z);
        if (out.lengthSqr() < 1e-4) out = Lm.fwd(h.entity.getLookAngle());
        out = out.normalize();
        AABB shell = h.entity.getBoundingBox().inflate(h.stop * 0.8);
        Vec3 p = pushOut(shell, new Vec3(c.x, at.y, c.z), out);
        ServerLevel level = (ServerLevel) h.entity.level();
        SpellFx fx = SpellFx.create(level, "infinity_ripple", "limitless", p);
        fx.setOwner(h.entity);
        fx.setSize(0.9f);
        fx.setLife(12);
        fx.setDir(out);
        level.addFreshEntity(fx);
        Owned.add(h.entity.getUUID(), fx);
        Moves.play(level, p, "jjkcraft:infinity.impact", 0.7f, 0.9f + level.random.nextFloat() * 0.2f);
    }

    @SubscribeEvent
    static void onStopping(ServerStoppingEvent e) {
        ACTIVE.clear();
        HELD.clear();
        RIPPLE.clear();
    }
}
