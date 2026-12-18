package com.tylermessick.jjkcraft.entity.idle;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * A Polymorphic Soul Isomer in flight: a Transfigured Human folded into a fleshy missile, a knot of fused torsos with
 * grasping arms trailing behind and a mouth at the front. The executor (IsomerLaunch) moves it on the server; it only
 * carries what the client needs to draw it (owner, age) and turns along its velocity. Never saved.
 */
public class SoulIsomer extends Entity implements GeoEntity {
    private static final EntityDataAccessor<Integer> OWNER = SynchedEntityData.defineId(SoulIsomer.class, EntityDataSerializers.INT);
    private static final RawAnimation FLY = RawAnimation.begin().thenPlay("unfold").thenLoop("fly");
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    public SoulIsomer(EntityType<? extends SoulIsomer> type, Level level) {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        b.define(OWNER, -1);
    }

    public void setOwnerId(int id) { entityData.set(OWNER, id); }
    public int ownerId() { return entityData.get(OWNER); }

    @Override
    public void tick() {
        super.tick();
        Vec3 v = getDeltaMovement();
        if (v.lengthSqr() > 1e-6) {
            setPos(position().add(v));
            float yaw = (float) Math.toDegrees(Math.atan2(-v.x, v.z));
            float pitch = (float) -Math.toDegrees(Math.atan2(v.y, Math.sqrt(v.x * v.x + v.z * v.z)));
            yRotO = getYRot();
            xRotO = getXRot();
            setYRot(yaw);
            setXRot(pitch);
        }
        if (!level().isClientSide && tickCount > 200) discard();
    }

    @Override public boolean isPickable() { return false; }
    @Override public boolean isPushable() { return false; }
    @Override public PushReaction getPistonPushReaction() { return PushReaction.IGNORE; }
    @Override public boolean shouldBeSaved() { return false; }
    @Override protected void readAdditionalSaveData(CompoundTag tag) { discard(); }
    @Override protected void addAdditionalSaveData(CompoundTag tag) {}

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar c) {
        c.add(new AnimationController<>(this, "base", 2, st -> st.setAndContinue(FLY)));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }
}
