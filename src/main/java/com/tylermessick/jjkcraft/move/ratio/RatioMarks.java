package com.tylermessick.jjkcraft.move.ratio;

import com.tylermessick.jjkcraft.entity.SpellFx;
import com.tylermessick.jjkcraft.move.Hit;
import com.tylermessick.jjkcraft.move.Moves;
import com.tylermessick.jjkcraft.move.Owned;
import com.tylermessick.jjkcraft.move.techb.TechB;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * The 7:3 weak point (Design tab, Ratio). A marked body carries a line at seven tenths of its height; any hit its marker
 * lands on that line is a forced critical for {@code crit_mult} (2x). "On the line" is read from the attacker's aim:
 * where the look ray meets the body's box (or its closest pass by the body's axis), within {@code tolerance} of the
 * height (at least {@code tolerance_min} blocks). A technique hit tagged {@link #LINE} (Cleaver Rush's last stroke)
 * always lands on the line, marked or not. Overtime's +50% Output is applied here too.
 */
public final class RatioMarks {
    private RatioMarks() {}

    /** Hit tag: this hit lands on the 7:3 line whatever the aim. */
    public static final String LINE = "ratio_line";

    public record Mark(UUID owner, long until, float line, float tol, float tolMin, float mult, int fxId) {}

    static final Map<UUID, Mark> MARKS = new HashMap<>();

    public static void mark(ServerPlayer owner, LivingEntity t, int life, float line, float tol, float tolMin, float mult, int fxId) {
        Mark old = MARKS.get(t.getUUID());
        if (old != null && t.level() instanceof ServerLevel l && l.getEntity(old.fxId) instanceof SpellFx f && f != null) f.discard();
        MARKS.put(t.getUUID(), new Mark(owner.getUUID(), t.level().getGameTime() + life, line, tol, tolMin, mult, fxId));
    }

    public static Optional<Mark> markOf(LivingEntity t) {
        Mark m = MARKS.get(t.getUUID());
        if (m == null) return Optional.empty();
        if (m.until <= t.level().getGameTime() || !t.isAlive()) {
            MARKS.remove(t.getUUID());
            return Optional.empty();
        }
        return Optional.of(m);
    }

    public static void clearOwner(UUID owner) {
        MARKS.values().removeIf(m -> m.owner.equals(owner));
    }

    /** Height (blocks above the feet) the attacker's aim meets the body at. */
    static double aimHeight(LivingEntity attacker, LivingEntity t) {
        Vec3 eye = attacker.getEyePosition(), look = attacker.getLookAngle();
        AABB box = t.getBoundingBox().inflate(0.15);
        Optional<Vec3> hit = box.clip(eye, eye.add(look.scale(8)));
        if (hit.isPresent()) return hit.get().y - t.getY();
        // closest pass of the look ray by the body's vertical axis
        Vec3 axis = t.position();
        Vec3 w = eye.subtract(axis);
        double b = look.y, d = look.dot(w), e = w.y, a = 1, c = 1;
        double den = a * c - b * b;
        double sAxis = den < 1e-6 ? e : (a * e - b * d) / den;
        return Math.max(0, Math.min(t.getBbHeight(), sAxis));
    }

    /** True if this hit from {@code attacker} lands on the 7:3 line of {@code t}. */
    public static boolean onLine(LivingEntity attacker, LivingEntity t, Mark m) {
        double h = t.getBbHeight();
        double tol = Math.max(m.tolMin, m.tol * h);
        return Math.abs(aimHeight(attacker, t) - m.line * h) <= tol;
    }

    /** Damage hook (registered by RatioMoves): line criticals and Overtime's Output. */
    static void onDamage(LivingIncomingDamageEvent e) {
        LivingEntity t = e.getEntity();
        if (t.level().isClientSide) return;
        DamageSource src = e.getSource();
        Entity a = src.getEntity();
        if (!(a instanceof ServerPlayer p)) return;
        if (TechB.OVERTIME.getOrDefault(p.getUUID(), false)) e.setAmount(e.getAmount() * Overtime.output(p));
        boolean forced = Hit.tags(src).contains(LINE);
        Optional<Mark> m = markOf(t);
        boolean mine = m.isPresent() && m.get().owner.equals(p.getUUID());
        if (!forced && !mine) return;
        // only blows: direct melee or a technique's melee hit (not arrows, not area blasts)
        boolean melee = src.getDirectEntity() == p && (!(src instanceof Hit.TechniqueDamageSource) || Hit.tags(src).contains(Hit.MELEE));
        if (!forced && !melee) return;
        float mult = mine ? m.get().mult : 2f;
        double y;
        if (forced) {
            y = (mine ? m.get().line : 0.7f) * t.getBbHeight();
        } else {
            if (!onLine(p, t, m.get())) return;
            y = aimHeight(p, t);
        }
        e.setAmount(e.getAmount() * mult);
        ServerLevel l = (ServerLevel) t.level();
        Vec3 at = new Vec3(t.getX(), t.getY() + y, t.getZ());
        Vec3 side = at.subtract(p.getEyePosition());
        Vec3 face = new Vec3(side.x, 0, side.z).normalize().scale(-t.getBbWidth() * 0.5);
        SpellFx fx = SpellFx.create(l, RaFx.CRIT, "ratio", at.add(face));
        fx.setOwner(p);
        fx.setFollow(null);
        fx.setDir(p.getLookAngle());
        fx.setSize(Math.max(0.8f, t.getBbWidth() * 1.6f));
        fx.setLife(14);
        l.addFreshEntity(fx);
        Owned.add(p.getUUID(), fx);
        Moves.play(l, at, "jjkcraft:ratio_mark.impact", 1.1f, 1f);
    }
}
