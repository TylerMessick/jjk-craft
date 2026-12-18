package com.tylermessick.jjkcraft.move.boogie;

import com.tylermessick.jjkcraft.combat.Freeze;
import com.tylermessick.jjkcraft.core.ModAttachments;
import com.tylermessick.jjkcraft.core.SorcererData;
import com.tylermessick.jjkcraft.entity.SpellFx;
import com.tylermessick.jjkcraft.move.Owned;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Boogie Woogie core: what can be swapped, the swap itself, and tagging.
 * <ul>
 *   <li>Swappable (Design tab): anything with cursed energy within 30 blocks: players, mobs, curses, shikigami, and
 *       thrown things (dropped items, projectiles).</li>
 *   <li>A swap is instant and keeps momentum: each body arrives where the other stood with its own velocity, rotation
 *       and fall distance untouched.</li>
 *   <li>Tags: the last two bodies a Boogie Woogie user hit, or held under the crosshair for {@link #LOOK_T} ticks.</li>
 * </ul>
 */
public final class Boogie {
    private Boogie() {}

    public static final String TECHNIQUE = "boogie_woogie";
    public static final int LOOK_T = 6;

    record Tag(UUID id, long at, int fxId) {}

    private static final Map<UUID, Deque<Tag>> TAGS = new HashMap<>();
    private static final Map<UUID, int[]> LOOKING = new HashMap<>(); // player -> {entity id, ticks}

    public static boolean swappable(Entity e, Entity caster, double range) {
        if (e == null || e == caster || !e.isAlive() || e.isSpectator() || e instanceof SpellFx) return false;
        if (e.level() != caster.level() || e.distanceToSqr(caster) > range * range) return false;
        return e instanceof LivingEntity || e instanceof ItemEntity || e instanceof Projectile;
    }

    /** The swappable thing under the crosshair within {@code range} (boxes grown by {@code inflate} for small things). */
    @Nullable
    public static Entity pick(LivingEntity c, Vec3 look, double range, float inflate) {
        Vec3 from = c.getEyePosition();
        Vec3 end = com.tylermessick.jjkcraft.move.Fx.rayEnd(c, look, range);
        AABB box = c.getBoundingBox().expandTowards(look.scale(range)).inflate(1.5);
        EntityHitResult hit = ProjectileUtil.getEntityHitResult(c.level(), c, from, end, box, x -> swappable(x, c, range), inflate);
        return hit != null ? hit.getEntity() : null;
    }

    /** Swaps two things' positions; each keeps its own velocity. */
    public static void swap(Entity a, Entity b) {
        Vec3 pa = a.position(), pb = b.position();
        Vec3 va = a.getDeltaMovement(), vb = b.getDeltaMovement();
        float fa = a.fallDistance, fb = b.fallDistance;
        if (a.isPassenger()) a.stopRiding();
        if (b.isPassenger()) b.stopRiding();
        moveTo(a, pb, va, a.getYRot(), a.getXRot());
        moveTo(b, pa, vb, b.getYRot(), b.getXRot());
        a.fallDistance = fa;
        b.fallDistance = fb;
    }

    /** Puts a thing at {@code pos} with velocity {@code v} and the given facing (players are told directly). */
    public static void moveTo(Entity e, Vec3 pos, Vec3 v, float yaw, float pitch) {
        if (e instanceof ServerPlayer sp && !(sp instanceof net.neoforged.neoforge.common.util.FakePlayer)) {
            sp.connection.teleport(pos.x, pos.y, pos.z, yaw, pitch);
        } else {
            e.moveTo(pos.x, pos.y, pos.z, yaw, pitch);
            if (e instanceof LivingEntity le) {
                le.yHeadRot = yaw;
                le.yBodyRot = yaw;
            }
        }
        e.setDeltaMovement(v);
        e.hurtMarked = true;
        e.hasImpulse = true;
        Freeze.moved(e, e); // a held body stays held, at its new spot
    }

    // ---------------------------------------------------------------- tags

    static boolean isUser(ServerPlayer p) {
        SorcererData d = p.getData(ModAttachments.SORCERER);
        return d.technique != null && TECHNIQUE.equals(d.technique.getPath());
    }

    public static void tag(ServerPlayer p, Entity e) {
        Deque<Tag> q = TAGS.computeIfAbsent(p.getUUID(), k -> new ArrayDeque<>());
        if (!q.isEmpty() && q.peekLast().id.equals(e.getUUID())) {
            Tag last = q.pollLast();
            q.addLast(new Tag(last.id, p.level().getGameTime(), last.fxId));
            return;
        }
        q.removeIf(t -> {
            if (!t.id.equals(e.getUUID())) return false;
            discardFx(p, t);
            return true;
        });
        while (q.size() >= 2) discardFx(p, q.pollFirst());
        ServerLevel l = (ServerLevel) p.level();
        SpellFx fx = SpellFx.create(l, BwFx.TAG, TECHNIQUE, e.position());
        fx.setOwner(p);
        fx.setFollow(e);
        fx.setSize(e.getBbWidth());
        fx.setLen(e.getBbHeight());
        fx.setLife(600);
        fx.setStyle(1);
        l.addFreshEntity(fx);
        Owned.add(p.getUUID(), fx);
        for (Tag t : q) if (l.getEntity(t.fxId) instanceof SpellFx old) old.setStyle(0);
        q.addLast(new Tag(e.getUUID(), l.getGameTime(), fx.getId()));
    }

    private static void discardFx(ServerPlayer p, Tag t) {
        if (((ServerLevel) p.level()).getEntity(t.fxId) instanceof SpellFx f) f.discard();
    }

    /** The two most recent tagged things still swappable (older first), or an empty list. */
    public static List<Entity> lastTwo(ServerPlayer p, double range, int maxAge) {
        Deque<Tag> q = TAGS.get(p.getUUID());
        List<Entity> out = new ArrayList<>();
        if (q == null) return out;
        ServerLevel l = (ServerLevel) p.level();
        long now = l.getGameTime();
        for (Tag t : q) {
            Entity e = l.getEntity(t.id);
            if (e != null && now - t.at <= maxAge && swappable(e, p, range)) out.add(e);
        }
        return out.size() == 2 ? out : new ArrayList<>();
    }

    public static void forget(UUID player) {
        TAGS.remove(player);
        LOOKING.remove(player);
    }

    static void onTick(PlayerTickEvent.Post e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || p.tickCount % 2 != 0 || !isUser(p)) return;
        Entity t = pick(p, p.getLookAngle(), 30, 0.4f);
        int[] st = LOOKING.computeIfAbsent(p.getUUID(), k -> new int[]{-1, 0});
        if (t == null) {
            st[0] = -1;
            st[1] = 0;
            return;
        }
        if (st[0] != t.getId()) {
            st[0] = t.getId();
            st[1] = 0;
        }
        st[1] += 2;
        if (st[1] == LOOK_T || st[1] == LOOK_T + 1) tag(p, t);
    }

    static void onHurt(LivingIncomingDamageEvent e) {
        if (e.getEntity().level().isClientSide) return;
        if (e.getSource().getEntity() instanceof ServerPlayer p && isUser(p) && e.getEntity() != p) tag(p, e.getEntity());
    }
}
