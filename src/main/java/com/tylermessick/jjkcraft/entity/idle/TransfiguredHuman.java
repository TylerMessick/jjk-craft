package com.tylermessick.jjkcraft.entity.idle;

import com.tylermessick.jjkcraft.entity.SpellFx;
import com.tylermessick.jjkcraft.entity.tenshadows.Shikigami;
import com.tylermessick.jjkcraft.move.Owned;
import com.tylermessick.jjkcraft.move.idle.ItFx;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animation.RawAnimation;

/**
 * A Transfigured Human (Idle Transfiguration): a body the caster reshaped by touching its soul. Hunched, one arm grown
 * far too long and ending in a club of knuckles, the face pulled into a vertical mouth, a stitched seam down the chest;
 * it shambles after the caster and swings the long arm down on what the caster fights. Its skin keeps a hint of what it
 * was (variant: villager, zombie, skeleton). The caster can launch it as a Polymorphic Soul Isomer.
 * Shares the summon plumbing with the shikigami (owner, emerge/dispel states, targets), but rises and folds in flesh,
 * never in a shadow pool.
 */
public class TransfiguredHuman extends Shikigami {
    public static final int FROM_VILLAGER = 0, FROM_ZOMBIE = 1, FROM_SKELETON = 2;
    public static final int SLAM = 1;
    private static final EntityDataAccessor<Integer> VARIANT = net.minecraft.network.syncher.SynchedEntityData.defineId(TransfiguredHuman.class, EntityDataSerializers.INT);
    private static final RawAnimation SLAM_ANIM = RawAnimation.begin().thenPlay("attack");
    /** Tick the long arm lands in the attack clip (0.4 s). */
    public static final int SLAM_CONTACT = 8, SLAM_LEN = 16;

    private int slamT = -1, slamCd;
    @Nullable private LivingEntity slamTarget;
    private float slamDamage = 5f;

    public TransfiguredHuman(EntityType<? extends TransfiguredHuman> type, Level level) {
        super(type, level);
        emergeTicks = 16;
        dispelTicks = 12;
    }

    public static AttributeSupplier.Builder attributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 30).add(Attributes.MOVEMENT_SPEED, 0.27)
                .add(Attributes.FOLLOW_RANGE, 24).add(Attributes.ATTACK_DAMAGE, 5).add(Attributes.STEP_HEIGHT, 1.1)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.2);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(VARIANT, FROM_VILLAGER);
    }

    public void setVariant(int v) { entityData.set(VARIANT, v); }
    public int variant() { return entityData.get(VARIANT); }
    public void setSlamDamage(float d) { this.slamDamage = d; }

    @Override
    protected int summonAnimTicks() { return 22; }
    @Override protected double strideRun() { return 0.16; }
    @Override protected double strideWalk() { return 0.09; }

    @Override
    protected void activeTick() {
        if (slamCd > 0) slamCd--;
        if (slamT >= 0) {
            slamTick();
            return;
        }
        LivingEntity t = pickTarget(14);
        setTarget(t);
        if (t == null) {
            followOwner(3.5, 1.0, (getId() % 3 - 1) * 1.4);
            return;
        }
        double gap = distanceTo(t) - (t.getBbWidth() + getBbWidth()) / 2;
        if (slamCd == 0 && gap < 1.9 && Math.abs(t.getY() - getY()) < 1.6) {
            slamT = 0;
            slamTarget = t;
            getNavigation().stop();
            faceTowards(t.position());
            action(SLAM);
            return;
        }
        getNavigation().moveTo(t, gap > 5 ? 1.35 : 1.1);
        getLookControl().setLookAt(t, 40, 30);
    }

    private void slamTick() {
        slamT++;
        LivingEntity t = slamTarget;
        if (t != null && t.isAlive() && slamT < SLAM_CONTACT) faceTowards(t.position());
        if (slamT == SLAM_CONTACT && t != null && t.isAlive() && distanceTo(t) < 3.2) {
            strike(t, slamDamage, "melee");
            Vec3 d = t.position().subtract(position()).multiply(1, 0, 1);
            if (d.lengthSqr() > 1e-4) t.push(d.normalize().x * 0.35, 0.15, d.normalize().z * 0.35);
            if (move() != null) com.tylermessick.jjkcraft.move.Moves.play(t, move().sounds().impact(), 0.5f, 0.75f);
        }
        if (slamT >= SLAM_LEN) {
            slamT = -1;
            slamTarget = null;
            slamCd = 18;
            clearAction();
        }
    }

    @Nullable
    @Override
    protected RawAnimation actionAnim(int id) {
        return id == SLAM ? SLAM_ANIM : null;
    }

    /** Flesh, not shadow: the body rises from and folds into a pool of its own reshaping (it_pool). */
    @Override
    public SpellFx pool(Vec3 at, float radius, int life, @Nullable Vec3 from) {
        ServerLevel sl = (ServerLevel) level();
        SpellFx fx = SpellFx.create(sl, ItFx.POOL, "idle_transfiguration", at);
        fx.setSize(radius).setLife(life).setStyle(getId() * 31 + tickCount).setTarget(from);
        fx.setDir(Vec3.directionFromRotation(0, getYRot()));
        fx.setOwner(owner());
        sl.addFreshEntity(fx);
        if (ownerUuid() != null) Owned.add(ownerUuid(), fx);
        return fx;
    }
}
