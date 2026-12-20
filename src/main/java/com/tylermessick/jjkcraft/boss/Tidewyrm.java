package com.tylermessick.jjkcraft.boss;

import com.tylermessick.jjkcraft.entity.curse.CurseEntity;
import com.tylermessick.jjkcraft.move.Fx;
import com.tylermessick.jjkcraft.move.Hit;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Tidewyrm, the ocean disaster curse (original design): a coral-crusted shell hunched on four crab legs, a long eel neck
 * ringed with small eyes, a deep-sea lantern hanging over a hooked beak, two arms ending in fin blades. Phase 1: Fin
 * Slash, Tide Surge (a wave rolling out along a line), Fish Swarm (a school of shikigami fish that circles and bites its
 * prey). Phase 2 (2/3 HP): Whirlpool pulls everyone in, two schools at once. Phase 3 (1/3 HP): it expands Horizon of the
 * Captivating Skandha, a beach domain whose sure-hit is shikigami bites. Drops two Cursed Fingers.
 */
public class Tidewyrm extends DisasterBoss {
    public static final String ID = "tidewyrm";
    static final List<Move> MOVES = List.of(
            mv("fin_slash", 1, 3, 0, 4.6f, 28, 9, 12, "attack_fin", "cone:4.6", false),
            mv("tide_surge", 1, 3, 3, 18, 100, 16, 18, "attack_surge", "line:3:18", true),
            mv("fish_swarm", 1, 3, 5, 26, 140, 14, 44, "attack_swarm", "", false),
            mv("whirlpool", 2, 3, 0, 14, 220, 20, 62, "attack_whirl", "circle:6", true));

    private final Set<Integer> waveHit = new HashSet<>();
    @Nullable private LivingEntity quarry;

    public Tidewyrm(EntityType<? extends CurseEntity> type, Level level) {
        super(type, level);
    }

    @Override public String bossId() { return ID; }
    @Override protected List<Move> moves() { return MOVES; }
    @Override protected int paletteIndex() { return 1; }
    @Override protected double prefRange() { return 4.5; }
    @Override protected int fingers() { return 2; }
    @Override protected String domain() { return "horizon_of_the_captivating_skandha"; }

    @Override
    protected void onPhaseImpact(int n) {
        sound("wave", 2f, n == 3 ? 0.7f : 0.85f);
        fx("tw_splash", position(), fwd(), n == 3 ? 9f : 7f, 30, n);
        for (LivingEntity e : Fx.around(level(), position(), 6, this))
            if (!(e instanceof CurseEntity)) Fx.knock(e, e.position().subtract(position()), 0.9);
    }

    @Override
    protected void onWind(Move m, LivingEntity target) {
        quarry = target;
        switch (m.id()) {
            case "fin_slash" -> sound("swing", 1f, 1.1f);
            case "fish_swarm" -> sound("swarm", 1.2f, 1f);
            default -> sound("roar", 1.4f, 1f);
        }
    }

    @Override
    protected void act(Move m, @Nullable LivingEntity target, int t) {
        Vec3 dir = aim.subtract(position()).multiply(1, 0, 1);
        if (dir.lengthSqr() < 1e-4) dir = fwd();
        dir = dir.normalize();
        float hard = phase() >= 3 ? 1.25f : 1f;
        switch (m.id()) {
            case "fin_slash" -> {
                if (t == 2) {
                    int n = swipe(60, 4.6, 11 * hard, 0.9);
                    sound("slam", 1f, n > 0 ? 1f : 1.2f);
                    fx("tw_fin", position().add(0, 2.0, 0), fwd(), 4.4f, 10, t & 1);
                }
            }
            case "tide_surge" -> {
                if (t == 0) {
                    waveHit.clear();
                    sound("wave", 1.8f, 1f);
                    fx("tw_wave", position(), dir, 3f, 22, 0).setLen(18);
                }
                // the wave front runs out 18 blocks in 14 ticks
                double front = Math.min(18, (t + 1) * 18.0 / 14);
                for (LivingEntity e : Fx.around(level(), position().add(dir.scale(front / 2)), front / 2 + 3, this)) {
                    if (e instanceof CurseEntity || waveHit.contains(e.getId())) continue;
                    Vec3 rel = e.position().subtract(position());
                    double along = rel.dot(dir), side = Math.abs(rel.x * -dir.z + rel.z * dir.x);
                    if (along < front - 2.5 || along > front + 0.5 || side > 3 || Math.abs(rel.y) > 4) continue;
                    waveHit.add(e.getId());
                    Hit.strike(this, null, e, 12 * hard, List.of(Hit.MELEE));
                    Fx.knock(e, dir.add(0, 0.5, 0), 1.6);
                    e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 1, false, true));
                }
            }
            case "fish_swarm" -> {
                LivingEntity q = quarry != null && quarry.isAlive() ? quarry : target;
                if (q == null) return;
                if (t == 0) {
                    int schools = phase() >= 2 ? 2 : 1;
                    for (int s = 0; s < schools; s++) fx("tw_swarm", position().add(0, 3, 0), fwd(), 1.4f, 46, s).setFollow(q);
                }
                if (t >= 6 && t % 8 == 6) {
                    for (LivingEntity e : Fx.around(level(), q.position(), 2.4, this)) {
                        if (e instanceof CurseEntity) continue;
                        Hit.strike(this, null, e, (phase() >= 2 ? 4 : 3) * hard, List.of(Hit.PROJECTILE));
                    }
                    soundAt("bite", q.position(), 1f, 0.9f + random.nextFloat() * 0.2f);
                }
            }
            case "whirlpool" -> {
                if (t == 0) {
                    sound("whirl", 1.8f, 1f);
                    fx("tw_whirl", aim, fwd(), 6f, 64, 0);
                }
                for (LivingEntity e : Fx.around(level(), aim, 7, this)) {
                    if (e instanceof CurseEntity || Math.abs(e.getY() - aim.y) > 3) continue;
                    Vec3 in = aim.subtract(e.position()).multiply(1, 0, 1);
                    Vec3 sw = new Vec3(-in.z, 0, in.x).normalize().scale(0.06);
                    e.setDeltaMovement(e.getDeltaMovement().add(in.normalize().scale(0.07)).add(sw));
                    e.hurtMarked = true;
                    if (t % 10 == 5) Hit.strike(this, null, e, 2 * hard, List.of(Hit.RAW));
                }
                if (t == 58) {
                    blast(aim, 3, 12 * hard, 1.4);
                    fx("tw_splash", aim, fwd(), 4f, 24, 0);
                    soundAt("wave", aim, 1.6f, 1.2f);
                }
            }
            default -> {}
        }
    }
}
