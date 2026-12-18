package com.tylermessick.jjkcraft.move.strawdoll;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.entity.SpellFx;
import com.tylermessick.jjkcraft.move.Ctx;
import com.tylermessick.jjkcraft.move.Fx;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Every cursed nail in the world, by owner: flight (with the hit predicted one tick ahead, so server and clients both
 * move the nail exactly onto what it hits), embedding in entities and blocks, and the marks Hairpin detonates.
 *
 * <p>A nail is one {@link SpellFx} of kind {@link SdFx#NAIL}, owned by its caster through {@link Ctx#own}, so
 * technique change, death and logout discard it. Its position is the nail tip. In an entity it follows the host and
 * keeps its tip offset and direction in the host's body frame ({@code target} = local offset, aim = local direction,
 * style {@link SdFx#NAIL_IN_ENTITY}); in a block it stays put (style {@link SdFx#NAIL_IN_BLOCK}) and drops out when the
 * block goes.
 */
@EventBusSubscriber(modid = JjkCraft.MOD_ID)
public final class Nails {
    private Nails() {}

    public enum State { FLYING, IN_ENTITY, IN_BLOCK }

    public static final class Nail {
        public final SpellFx fx;
        final Ctx ctx;
        final UUID owner;
        final float damage, gravity, range;
        final int markLife, maxMarks;
        Vec3 vel;
        double travelled;
        State state = State.FLYING;
        @Nullable Entity host;
        @Nullable BlockPos block;
        /** Tip offset and direction in the host's body frame (IN_ENTITY). */
        Vec3 localOff = Vec3.ZERO, localDir = new Vec3(0, 0, 1);
        /** World tip and direction (IN_BLOCK, and FLYING). */
        Vec3 tip, dir;
        long embeddedAt;
        boolean primed;
        // the hit predicted for the next tick
        @Nullable Entity pendingEntity;
        @Nullable Vec3 pendingEntityOff;
        @Nullable BlockHitResult pendingBlock;

        Nail(SpellFx fx, Ctx ctx, Vec3 tip, Vec3 vel) {
            this.fx = fx;
            this.ctx = ctx;
            this.owner = ctx.caster().getUUID();
            this.damage = ctx.f("damage");
            this.gravity = ctx.params().f("gravity", 0f);
            this.range = ctx.f("range");
            this.markLife = ctx.params().i("mark_life_t", 600);
            this.maxMarks = ctx.params().i("max_marks", 24);
            this.tip = tip;
            this.vel = vel;
            this.dir = vel.normalize();
        }

        public State state() { return state; }
        @Nullable public Entity host() { return host; }
        public boolean alive() { return !fx.isRemoved(); }
        public Ctx ctx() { return ctx; }

        /** Where the tip is now, in the world. */
        public Vec3 worldTip() {
            if (state == State.IN_ENTITY && host != null) return host.position().add(rotY(localOff, bodyYaw(host)));
            return tip;
        }

        /** The direction the nail points (tip first), in the world. */
        public Vec3 worldDir() {
            if (state == State.IN_ENTITY && host != null) return rotY(localDir, bodyYaw(host));
            return dir;
        }
    }

    private static final Map<UUID, List<Nail>> NAILS = new HashMap<>();

    /** Throws one nail: tip at {@code from}, moving {@code vel} blocks per tick. */
    public static Nail launch(Ctx ctx, Vec3 from, Vec3 vel, float size) {
        SpellFx fx = ctx.fx(SdFx.NAIL).at(from).size(size).life(0).style(0).dir(vel).spawn();
        Nail n = new Nail(fx, ctx, from, vel);
        NAILS.computeIfAbsent(n.owner, k -> new ArrayList<>()).add(n);
        predict(n, (ServerLevel) fx.level());
        return n;
    }

    /** The owner's embedded nails (marks), nearest to {@code from} first. */
    public static List<Nail> marks(UUID owner, Vec3 from, double range) {
        List<Nail> out = new ArrayList<>();
        List<Nail> l = NAILS.get(owner);
        if (l == null) return out;
        for (Nail n : l) {
            if (!n.alive() || n.state == State.FLYING || n.primed) continue;
            if (n.worldTip().distanceToSqr(from) <= range * range) out.add(n);
        }
        out.sort(Comparator.comparingDouble(n -> n.worldTip().distanceToSqr(from)));
        return out;
    }

    /** Marks Hairpin has claimed: drawn brighter until they burst, and no longer offered to another Hairpin. */
    public static void prime(Nail n) {
        n.primed = true;
        n.fx.setStyle(n.fx.style() | SdFx.NAIL_PRIMED);
    }

    public static void remove(Nail n) {
        if (!n.fx.isRemoved()) n.fx.discard();
    }

    public static int count(UUID owner) {
        List<Nail> l = NAILS.get(owner);
        if (l == null) return 0;
        int c = 0;
        for (Nail n : l) if (n.alive()) c++;
        return c;
    }

    // ---------------------------------------------------------------- frames

    /** Body yaw of a host: the frame embedded nails ride in. */
    public static float bodyYaw(Entity e) {
        return e instanceof LivingEntity le ? le.yBodyRot : e.getYRot();
    }

    /** Turns a vector about +Y by {@code deg} degrees (same sense as a Minecraft yaw step). */
    public static Vec3 rotY(Vec3 v, float deg) {
        double a = Math.toRadians(deg), c = Math.cos(a), s = Math.sin(a);
        return new Vec3(v.x * c - v.z * s, v.y, v.x * s + v.z * c);
    }

    // ---------------------------------------------------------------- ticking

    @SubscribeEvent
    static void onTick(ServerTickEvent.Post e) {
        if (NAILS.isEmpty()) return;
        Iterator<Map.Entry<UUID, List<Nail>>> it = NAILS.entrySet().iterator();
        while (it.hasNext()) {
            List<Nail> l = it.next().getValue();
            l.removeIf(n -> !n.alive());
            if (l.isEmpty()) {
                it.remove();
                continue;
            }
            for (Nail n : new ArrayList<>(l)) {
                try {
                    tick(n);
                } catch (Throwable t) {
                    JjkCraft.LOG.error("straw doll nail failed", t);
                    remove(n);
                }
            }
        }
    }

    private static void tick(Nail n) {
        ServerLevel level = (ServerLevel) n.fx.level();
        switch (n.state) {
            case FLYING -> {
                n.tip = n.fx.position();
                if (n.pendingEntity != null || n.pendingBlock != null) {
                    land(n, level);
                    return;
                }
                n.travelled += n.vel.length();
                if (n.travelled > n.range) {
                    remove(n);
                    return;
                }
                n.vel = n.vel.add(0, -n.gravity, 0);
                predict(n, level);
            }
            case IN_ENTITY -> {
                if (n.host == null || !n.host.isAlive() || n.host.isRemoved() || n.host.level() != level) remove(n);
            }
            case IN_BLOCK -> {
                if (n.block != null && level.getGameTime() % 5 == 0 && level.getBlockState(n.block).getCollisionShape(level, n.block).isEmpty()) {
                    remove(n);
                }
            }
        }
    }

    /** Looks one tick ahead: if the nail would hit something, aim its motion exactly at the contact point. */
    private static void predict(Nail n, ServerLevel level) {
        Vec3 from = n.fx.position();
        Vec3 to = from.add(n.vel);
        BlockHitResult bh = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, n.fx));
        Vec3 end = bh.getType() == HitResult.Type.MISS ? to : bh.getLocation();
        Entity caster = n.ctx.caster();
        EntityHitResult eh = ProjectileUtil.getEntityHitResult(level, n.fx, from, end, new AABB(from, end).inflate(1.0),
                x -> x instanceof LivingEntity && x != caster && x.isAlive() && !x.isSpectator() && x.isPickable(), 0.15f);
        Vec3 d = n.vel.normalize();
        if (eh != null) {
            Vec3 tip = eh.getLocation().add(d.scale(0.14));
            n.pendingEntity = eh.getEntity();
            n.pendingEntityOff = tip.subtract(eh.getEntity().position());
            n.fx.setDeltaMovement(tip.subtract(from));
        } else if (bh.getType() != HitResult.Type.MISS) {
            n.pendingBlock = bh;
            n.fx.setDeltaMovement(bh.getLocation().add(d.scale(0.14)).subtract(from));
        } else {
            n.fx.setDeltaMovement(n.vel);
        }
        n.dir = d;
        orient(n.fx, d);
    }

    /** The predicted contact happened this tick: embed, damage, sound. */
    private static void land(Nail n, ServerLevel level) {
        Vec3 d = n.vel.normalize();
        Entity host = n.pendingEntity;
        BlockHitResult bh = n.pendingBlock;
        n.pendingEntity = null;
        n.pendingBlock = null;
        n.fx.setDeltaMovement(Vec3.ZERO);
        if (host != null) {
            if (!host.isAlive() || host.isRemoved()) {
                // the target went away during the last tick: keep flying from here
                predict(n, level);
                return;
            }
            float dealt = n.ctx.hit(host, n.damage);
            if (dealt <= 0) {
                remove(n); // turned away (Infinity, invulnerable, cinematic lock): nothing embeds
                return;
            }
            Fx.knock(host, d, n.ctx.params().f("push", 0.12f));
            Vec3 tipWorld = host.position().add(n.pendingEntityOff);
            float yaw = bodyYaw(host);
            n.host = host;
            n.localOff = rotY(tipWorld.subtract(host.position()), -yaw);
            n.localDir = rotY(d, -yaw);
            n.state = State.IN_ENTITY;
            n.fx.setFollow(host);
            n.fx.setTarget(n.localOff);
            orient(n.fx, n.localDir);
            n.fx.setStyle(SdFx.NAIL_IN_ENTITY);
            n.ctx.sound("impact", tipWorld, 0.7f, 1.15f);
            n.ctx.fx(SdFx.LAUNCH).at(tipWorld.subtract(d.scale(0.12))).dir(d.scale(-1)).style(1).life(6).spawn();
        } else if (bh != null) {
            n.tip = bh.getLocation().add(d.scale(0.14));
            n.block = bh.getBlockPos();
            n.state = State.IN_BLOCK;
            n.fx.setPos(n.tip);
            orient(n.fx, d);
            n.fx.setStyle(SdFx.NAIL_IN_BLOCK);
            n.ctx.sound("impact", n.tip, 0.55f, 1.35f);
            n.ctx.fx(SdFx.LAUNCH).at(n.tip.subtract(d.scale(0.16))).dir(d.scale(-1)).style(1).life(6).spawn();
        }
        n.embeddedAt = level.getGameTime();
        n.fx.setLife(n.fx.tickCount + n.markLife);
        capMarks(n.owner, n.maxMarks);
    }

    /** Sets the shape's aim without touching its motion (nails keep speed 0 and manage their own velocity). */
    private static void orient(SpellFx fx, Vec3 d) {
        Vec3 v = fx.getDeltaMovement();
        fx.setDir(d);
        fx.setDeltaMovement(v);
    }

    private static void capMarks(UUID owner, int max) {
        List<Nail> l = NAILS.get(owner);
        if (l == null) return;
        List<Nail> embedded = new ArrayList<>();
        for (Nail n : l) if (n.alive() && n.state != State.FLYING && !n.primed) embedded.add(n);
        if (embedded.size() <= max) return;
        embedded.sort(Comparator.comparingLong(n -> n.embeddedAt));
        for (int i = 0; i < embedded.size() - max; i++) remove(embedded.get(i));
    }

    @SubscribeEvent
    static void onStopping(ServerStoppingEvent e) {
        NAILS.clear();
    }
}
