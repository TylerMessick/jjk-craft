package com.tylermessick.jjkcraft.boss;

import com.tylermessick.jjkcraft.entity.curse.CurseEntity;
import com.tylermessick.jjkcraft.entity.idle.IdleEntities;
import com.tylermessick.jjkcraft.entity.idle.TransfiguredHuman;
import com.tylermessick.jjkcraft.move.BossCast;
import com.tylermessick.jjkcraft.move.Fx;
import com.tylermessick.jjkcraft.move.Hit;
import com.tylermessick.jjkcraft.move.Owned;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Patchwork, the stitched soul-sculptor curse (original design): a tall, gaunt body sewn together from patches of
 * mismatched skin, a face of two halves joined by a seam of cyan stitches, a long stitched mantle, needle-tipped fingers
 * on arms a little too long. Hits that do not touch the soul do half damage to it. Phase 1: Stitch Lash (an arm
 * reshaped into a long blade), Soul Touch (the Idle Transfiguration executor), Transfigured Horde (stitched bodies
 * climb out of pools around it). Phase 2 (2/3 HP): Spike Shell, a bigger horde. Phase 3 (1/3 HP): it expands
 * Self-Embodiment of Perfection and takes on Instant Spirit Body. Drops a Cursed Finger and a Reroll Token (Idle
 * Transfiguration).
 */
public class Patchwork extends DisasterBoss {
    public static final String ID = "patchwork";
    public static final float SOUL_RESIST = 0.5f;
    static final List<Move> MOVES = List.of(
            mv("stitch_lash", 1, 3, 0, 7.5f, 34, 10, 12, "attack_lash", "line:1.2:7.5", false),
            mv("soul_touch", 1, 3, 0, 3.4f, 80, 8, 8, "attack_touch", "", false),
            mv("transfigured_horde", 1, 3, 0, 30, 260, 20, 12, "attack_horde", "circle:4:0:self", true),
            mv("spike_shell", 2, 3, 0, 5, 140, 14, 16, "attack_spikes", "circle:5:0:self", true),
            mv("instant_spirit_body", 3, 3, 0, 30, 2400, 16, 20, "attack_spirit", "", true));

    public Patchwork(EntityType<? extends CurseEntity> type, Level level) {
        super(type, level);
    }

    @Override public String bossId() { return ID; }
    @Override protected List<Move> moves() { return MOVES; }
    @Override protected int paletteIndex() { return 3; }
    @Override protected double prefRange() { return 2.6; }
    @Override protected String domain() { return "self_embodiment_of_perfection"; }
    @Override protected String rerollTechnique() { return "idle_transfiguration"; }

    @Override
    protected float defend(DamageSource src, float amount) {
        return soulHit(src) ? amount : amount * SOUL_RESIST;
    }

    @Override
    protected void onPhaseImpact(int n) {
        sound("stitch", 2f, n == 3 ? 0.7f : 0.85f);
        fx("pw_unravel", position(), fwd(), n == 3 ? 6f : 4.5f, 30, n);
        for (LivingEntity e : Fx.around(level(), position(), 5, this))
            if (!(e instanceof CurseEntity)) Fx.knock(e, e.position().subtract(position()), 0.9);
    }

    @Override
    protected void onWind(Move m, LivingEntity target) {
        sound(switch (m.id()) { case "stitch_lash" -> "swing"; case "transfigured_horde" -> "horde"; default -> "stitch"; }, 1.1f, 1f);
    }

    public int hordeAlive() {
        return (int) Owned.entities(getUUID(), TransfiguredHuman.class).stream().filter(LivingEntity::isAlive).count();
    }

    @Override
    protected void act(Move m, @Nullable LivingEntity target, int t) {
        float hard = phase() >= 3 ? 1.25f : 1f;
        Vec3 dir = aim.subtract(position()).multiply(1, 0, 1);
        if (dir.lengthSqr() < 1e-4) dir = fwd();
        dir = dir.normalize();
        switch (m.id()) {
            case "stitch_lash" -> {
                if (t == 2) {
                    int n = strip(position(), dir, 7.5, 1.2, 11 * hard, 0.8, Hit.MELEE);
                    sound("slam", 1f, n > 0 ? 1f : 1.2f);
                    fx("pw_lash", position().add(0, 1.9, 0), dir, 7.5f, 10, 0);
                }
            }
            case "soul_touch" -> {
                if (t == 0) {
                    face(target != null ? target.position() : aim);
                    BossCast.cast(this, "soul_touch", target != null ? target.getEyePosition().subtract(getEyePosition()).normalize() : dir, target);
                }
            }
            case "transfigured_horde" -> {
                if (t == 0 && level() instanceof ServerLevel sl) {
                    int want = phase() >= 3 ? 5 : phase() == 2 ? 4 : 3;
                    int n = Math.min(want, 6 - hordeAlive());
                    sound("horde", 1.6f, 0.9f);
                    for (int i = 0; i < n; i++) {
                        double a = Math.PI * 2 * i / Math.max(1, n) + random.nextDouble() * 0.4;
                        Vec3 at = position().add(Math.sin(a) * 3.2, 0, Math.cos(a) * 3.2);
                        TransfiguredHuman h = new TransfiguredHuman(IdleEntities.TRANSFIGURED_HUMAN.get(), sl);
                        h.moveTo(at.x, at.y, at.z, getYRot(), 0);
                        h.setVariant(i % 3);
                        h.setup(this, null, 900, 30f);
                        h.setSlamDamage(5f);
                        if (target != null) h.setCastTarget(target);
                        sl.addFreshEntity(h);
                        Owned.add(getUUID(), h);
                        h.pool(at, 1.0f, 24, null);
                    }
                }
            }
            case "spike_shell" -> {
                if (t == 0) {
                    blast(position(), 5.2, 14 * hard, 1.3);
                    fx("pw_spikes", position(), fwd(), 5f, 22, 0);
                    sound("spike", 1.6f, 1f);
                }
            }
            case "instant_spirit_body" -> {
                if (t == 0) BossCast.cast(this, "instant_spirit_body", dir, target);
            }
            default -> {}
        }
    }
}
