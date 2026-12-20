package com.tylermessick.jjkcraft.boss;

import com.tylermessick.jjkcraft.core.CeSystem;
import com.tylermessick.jjkcraft.core.ModAttachments;
import com.tylermessick.jjkcraft.core.SorcererData;
import com.tylermessick.jjkcraft.entity.curse.CurseEntity;
import com.tylermessick.jjkcraft.move.Fx;
import com.tylermessick.jjkcraft.move.Hit;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * Rootmaw, the forest disaster curse (original design): a towering body of braided roots and bark plates, a hollow
 * knot for a head split by a jaw of splintered wood, branch antlers budding pale flowers, gold sap glowing in its seams.
 * Its bark armor (four plates, AUX bits 0..3) turns plain hits to 35%; only soul damage or Black Flash cracks a plate.
 * Phase 1: Branch Sweep, Root Eruption (a line of roots bursting toward the target), Seed Volley. Phase 2 (2/3 HP): the
 * bark bursts and flowers bloom across the arena; Flower Field (slows and drains cursed energy), triple root lines; the
 * bark regrows two plates after 15 s. Phase 3 (1/3 HP): Root Cage closes a ring of roots on its prey, everything faster.
 * Drops the Split Soul Katana (unique, ToolSources) and a Cursed Finger.
 */
public class Rootmaw extends DisasterBoss {
    public static final String ID = "rootmaw";
    public static final float BARK_FACTOR = 0.35f, FIELD_R = 7f;
    static final List<Move> MOVES = List.of(
            mv("branch_sweep", 1, 3, 0, 4.8f, 30, 10, 12, "attack_sweep", "cone:4.8", false),
            mv("root_eruption", 1, 3, 4, 22, 90, 18, 26, "attack_roots", "line:1.6:20", true),
            mv("seed_volley", 1, 3, 6, 20, 120, 14, 24, "attack_seeds", "", false),
            mv("flower_field", 2, 3, 0, 16, 300, 20, 26, "attack_bloom", "circle:7", true),
            mv("root_cage", 3, 3, 0, 14, 200, 24, 30, "attack_cage", "ring:4.5", true));

    private final List<Vec3> seeds = new ArrayList<>();
    @Nullable private Vec3 field;
    private int fieldEnd, regrowAt = -1, blockFxCd;

    public Rootmaw(EntityType<? extends CurseEntity> type, Level level) {
        super(type, level);
        entityData.set(AUX, 0xF);
    }

    @Override public String bossId() { return ID; }
    @Override protected List<Move> moves() { return MOVES; }
    @Override protected int paletteIndex() { return 0; }
    @Override protected double prefRange() { return 3.2; }

    public int plates() { return Integer.bitCount(aux() & 0xF); }

    // ---------------------------------------------------------------- bark

    @Override
    protected float defend(DamageSource src, float amount) {
        int intact = aux() & 0xF;
        if (intact == 0) return amount;
        if (soulHit(src)) {
            int k = Integer.numberOfTrailingZeros(intact);
            for (int i = 0; i < 4; i++) if ((intact & (1 << i)) != 0 && random.nextInt(4 - i) == 0) { k = i; break; }
            crack(k);
            return amount;
        }
        if (blockFxCd <= 0) {
            blockFxCd = 10;
            sound("bark_block", 1f, 0.9f + random.nextFloat() * 0.2f);
            fx("rm_splinter", position().add(0, 2.4, 0), fwd(), 0.6f, 10, 0);
        }
        return amount * BARK_FACTOR;
    }

    /** Cracks bark plate k off (0 chest, 1 back, 2 left shoulder, 3 right shoulder). */
    public void crack(int k) {
        entityData.set(AUX, aux() & ~(1 << k));
        sound("bark_crack", 1.6f, 0.9f + random.nextFloat() * 0.15f);
        if (level() instanceof ServerLevel) fx("rm_bark", platePos(k), fwd(), 1.2f, 30, k);
    }

    private Vec3 platePos(int k) {
        Vec3 f = fwd(), r = new Vec3(-f.z, 0, f.x);
        return switch (k) {
            case 0 -> position().add(f.scale(0.9)).add(0, 3.0, 0);
            case 1 -> position().add(f.scale(-0.9)).add(0, 3.0, 0);
            case 2 -> position().add(r.scale(-1.2)).add(0, 3.8, 0);
            default -> position().add(r.scale(1.2)).add(0, 3.8, 0);
        };
    }

    // ---------------------------------------------------------------- phases

    @Override
    protected void onPhase(int n) {
        if (n == 2) {
            for (int k = 0; k < 4; k++) if ((aux() & (1 << k)) != 0) crack(k);
            regrowAt = tickCount + 300;
        }
    }

    @Override
    protected void onPhaseImpact(int n) {
        sound("bloom", 2f, n == 3 ? 0.8f : 1f);
        fx("rm_bloomwave", position(), fwd(), n == 3 ? 18f : 14f, 50, n);
        for (LivingEntity e : Fx.around(level(), position(), 7, this)) {
            if (e instanceof CurseEntity) continue;
            Fx.knock(e, e.position().subtract(position()), 1.0);
        }
    }

    @Override
    protected void bossTick(ServerLevel sl, @Nullable LivingEntity target) {
        if (blockFxCd > 0) blockFxCd--;
        if (regrowAt > 0 && tickCount >= regrowAt && phase() == 2) {
            regrowAt = -1;
            entityData.set(AUX, aux() | 0b0011);
            sound("bark_crack", 1.2f, 0.6f);
            fx("rm_regrow", position().add(0, 2.5, 0), fwd(), 1.5f, 30, 0);
        }
        if (field != null) {
            if (tickCount >= fieldEnd) field = null;
            else if (tickCount % 10 == 0) {
                for (Player p : fighters()) {
                    if (p.position().distanceTo(field) > FIELD_R || Math.abs(p.getY() - field.y) > 3) continue;
                    p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30, 1, false, true));
                    SorcererData d = p.getData(ModAttachments.SORCERER);
                    if (d.ce > 0) {
                        d.ce = Math.max(0, d.ce - 5);
                        if (p instanceof ServerPlayer sp && sp.connection != null) CeSystem.sync(sp, false);
                    }
                    Hit.strike(this, null, p, 1f, List.of(Hit.SURE_HIT));
                }
            }
        }
    }

    public boolean fieldActive() { return field != null; }

    // ---------------------------------------------------------------- moves

    @Override
    protected void onWind(Move m, LivingEntity target) {
        sound(m.id().equals("branch_sweep") ? "swing" : "roar", 1.2f, 1.1f);
        if (m.id().equals("root_eruption") && phase() >= 2) {
            // the fan: two more lines 25 degrees either side
            Vec3 d = aim.subtract(position());
            for (int s = -1; s <= 1; s += 2) {
                Vec3 side = d.yRot((float) Math.toRadians(25 * s));
                fx("bo_tele", position(), side.normalize(), 1.6f, m.wind() + 4, 1 | (paletteIndex() << 4)).setLen(20);
            }
        }
        if (m.id().equals("seed_volley")) {
            seeds.clear();
            int n = phase() >= 2 ? 7 : 5;
            for (int i = 0; i < n; i++) {
                double a = Math.PI * 2 * i / n, r = i == 0 ? 0 : 2.2 + random.nextDouble();
                seeds.add(aim.add(Math.sin(a) * r, 0, Math.cos(a) * r));
                fx("bo_tele", seeds.get(i), Vec3.directionFromRotation(0, getYRot()), 1.6f, m.wind() + 14, paletteIndex() << 4);
            }
        }
    }

    @Override
    protected void act(Move m, @Nullable LivingEntity target, int t) {
        Vec3 dir = aim.subtract(position()).multiply(1, 0, 1);
        if (dir.lengthSqr() < 1e-4) dir = fwd();
        dir = dir.normalize();
        float hard = phase() >= 3 ? 1.25f : 1f;
        switch (m.id()) {
            case "branch_sweep" -> {
                if (t == 2) {
                    int n = swipe(60, 4.8, 12 * hard, 1.0);
                    sound("slam", 1.2f, n > 0 ? 0.9f : 1.15f);
                    fx("rm_sweep", position().add(0, 2.2, 0), fwd(), 4.6f, 10, 0);
                }
            }
            case "root_eruption" -> {
                if (t == 0) sound("root_burst", 1.6f, 0.9f);
                if (t % 2 == 0 && t <= 18) {
                    int k = t / 2;
                    double at = 2 + k * 2.0;
                    List<Vec3> dirs = new ArrayList<>(List.of(dir));
                    if (phase() >= 2) { dirs.add(dir.yRot((float) Math.toRadians(25))); dirs.add(dir.yRot((float) Math.toRadians(-25))); }
                    for (Vec3 d : dirs) {
                        Vec3 p = position().add(d.scale(at));
                        fx("rm_root", p, d, 1.0f + 0.05f * k, 26, k);
                        strip(position().add(d.scale(at - 1.0)), d, 2.0, 0.9, 14 * hard, 0, Hit.MELEE);
                        for (LivingEntity e : Fx.around(level(), p, 1.4, this))
                            if (!(e instanceof CurseEntity)) e.setDeltaMovement(e.getDeltaMovement().add(0, 0.55, 0));
                    }
                    if (k % 3 == 0) soundAt("root_burst", position().add(dir.scale(at)), 1f, 0.9f + k * 0.03f);
                }
            }
            case "seed_volley" -> {
                if (t == 0) {
                    sound("swing", 1f, 1.4f);
                    Vec3 bud = position().add(0, 4.6, 0);
                    for (Vec3 s : seeds) fx("rm_seed", bud, s.subtract(bud).normalize(), 0.35f, 12, 0).setTarget(s);
                }
                if (t == 11) for (Vec3 s : seeds) {
                    blast(s, 1.9, 6 * hard, 0.5, Hit.PROJECTILE);
                    fx("rm_burst", s, fwd(), 1.9f, 22, 0);
                    soundAt("root_burst", s, 0.7f, 1.4f);
                }
            }
            case "flower_field" -> {
                if (t == 4) {
                    field = aim;
                    fieldEnd = tickCount + 200;
                    sound("bloom", 1.8f, 1f);
                    fx("rm_field", aim, fwd(), FIELD_R, 200, 0);
                }
            }
            case "root_cage" -> {
                if (t == 0) {
                    sound("root_burst", 1.8f, 0.7f);
                    fx("rm_cage", aim, fwd(), 4.5f, 40, 0);
                }
                if (t == 14) {
                    sound("slam", 1.8f, 0.7f);
                    for (LivingEntity e : Fx.around(level(), aim, 4.6, this)) {
                        if (e instanceof CurseEntity || Math.abs(e.getY() - aim.y) > 4) continue;
                        Hit.strike(this, null, e, 20, List.of(Hit.MELEE));
                        e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 4, false, true));
                    }
                }
            }
            default -> {}
        }
    }

    // ---------------------------------------------------------------- animation: bark plates

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar c) {
        super.registerControllers(c);
        for (int k = 0; k < 4; k++) {
            int plate = k;
            RawAnimation gone = RawAnimation.begin().thenLoop("plate" + k + "_gone");
            c.add(new AnimationController<>(this, "plate" + k, 0, st -> {
                if ((aux() & (1 << plate)) == 0) return st.setAndContinue(gone);
                st.getController().forceAnimationReset();
                return PlayState.STOP;
            }));
        }
    }
}
