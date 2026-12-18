package com.tylermessick.jjkcraft.entity.tenshadows;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.animation.RawAnimation;

/**
 * One rabbit of Rabbit Escape: bursts out of the shadow, then hops in a loose swirl around its summoner (away when
 * too close, back when too far, always circling), so the crowd of white bodies hides who is in the middle. Decoys:
 * hostile mobs are turned onto them. One hit kills one; lost rabbits do not count as destroyed shikigami.
 */
public class ShadowRabbit extends Shikigami {
    private static final RawAnimation HOP = RawAnimation.begin().thenLoop("hop");

    private float spin = 1, radius = 8, phase;
    private int hopCd;

    public ShadowRabbit(EntityType<? extends ShadowRabbit> type, Level level) {
        super(type, level);
        emergeTicks = 8;
        dispelTicks = 12;
        shikiId = null;
    }

    public static AttributeSupplier.Builder attributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 1).add(Attributes.MOVEMENT_SPEED, 0.3)
                .add(Attributes.STEP_HEIGHT, 1.0);
    }

    public void configure(float spin, float radius, float phase, float yaw) {
        this.spin = spin;
        this.radius = radius;
        this.phase = phase;
        setYRot(yaw);
        yBodyRot = yaw;
        yHeadRot = yaw;
        this.hopCd = 0;
    }

    @Override
    protected int summonAnimTicks() { return 10; }

    @Override
    protected void onActive() {
        hop(1.35);
    }

    @Override
    protected void activeTick() {
        if (hopCd > 0) hopCd--;
        if (hopCd == 0 && onGround()) hop(1.0);
    }

    private void hop(double power) {
        LivingEntity o = owner();
        Vec3 c = o != null ? o.position() : position();
        Vec3 rel = position().subtract(c);
        rel = new Vec3(rel.x, 0, rel.z);
        double dist = rel.length();
        Vec3 out = dist < 1e-3 ? Vec3.directionFromRotation(0, getYRot()) : rel.scale(1 / dist);
        Vec3 tan = new Vec3(-out.z, 0, out.x).scale(spin);
        double inner = Math.max(2.2, radius * 0.35);
        double push = dist < inner ? 1.1 : dist > radius ? -0.9 : 0.15 * Math.sin(tickCount * 0.21 + phase);
        double wob = Math.sin(tickCount * 0.37 + phase * 3) * 0.35;
        Vec3 d = tan.scale(0.9).add(out.scale(push)).add(tan.scale(wob)).normalize();
        double v = 0.33 * power * (0.85 + 0.3 * Mth.sin(phase * 7));
        setDeltaMovement(d.x * v, 0.36 * Math.min(1.2, power), d.z * v);
        hurtMarked = true;
        float yaw = (float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90f;
        setYRot(yaw);
        yBodyRot = yaw;
        yHeadRot = yaw;
        hopCd = 9 + (int) (Math.abs(Mth.sin(phase * 13)) * 3);
    }

    @Override
    protected RawAnimation moveAnim(AnimationState<Shikigami> st) {
        return onGround() && getDeltaMovement().horizontalDistanceSqr() < 0.002 ? IDLE : HOP;
    }

    @Override
    public float poolRadius() { return 0.55f; }
}
