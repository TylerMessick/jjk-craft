package com.tylermessick.jjkcraft.entity;

import com.tylermessick.jjkcraft.move.Fx;
import com.tylermessick.jjkcraft.registry.ModRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

/**
 * The one synced technique shape (Build spec section 8). Carries what the client renderer needs to draw a kind:
 * kind, technique (palette), size, len, life, style, speed, follow entity, yaw/pitch from {@link Fx#aim} and an optional
 * target point. No gravity, no collision, never saved (it is discarded if a chunk ever loads one). The server moves it
 * (velocity is applied each tick on both sides so projectiles stay smooth); a follow shape sits on its entity instead.
 *
 * <p>Spawn from an executor with {@code ctx.fx("blue_orb").at(p).size(1.5f).life(60).spawn()} (owned by the caster and
 * cleaned up with it), or {@link #create} for shapes nobody owns. Draw it by registering the kind on the client:
 * {@code SpellKinds.register("blue_orb", BlueDraw::orb)}.
 */
public class SpellFx extends Entity {
    private static final EntityDataAccessor<String> KIND = SynchedEntityData.defineId(SpellFx.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<String> TECH = SynchedEntityData.defineId(SpellFx.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Float> SIZE = SynchedEntityData.defineId(SpellFx.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> LEN = SynchedEntityData.defineId(SpellFx.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> LIFE = SynchedEntityData.defineId(SpellFx.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> STYLE = SynchedEntityData.defineId(SpellFx.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> SPEED = SynchedEntityData.defineId(SpellFx.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> FOLLOW = SynchedEntityData.defineId(SpellFx.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> OWNER = SynchedEntityData.defineId(SpellFx.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> YAW = SynchedEntityData.defineId(SpellFx.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> PITCH = SynchedEntityData.defineId(SpellFx.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Vector3f> TARGET = SynchedEntityData.defineId(SpellFx.class, EntityDataSerializers.VECTOR3);
    private static final EntityDataAccessor<Boolean> HAS_TARGET = SynchedEntityData.defineId(SpellFx.class, EntityDataSerializers.BOOLEAN);

    public SpellFx(EntityType<? extends SpellFx> type, Level level) {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        b.define(KIND, "");
        b.define(TECH, "");
        b.define(SIZE, 1f);
        b.define(LEN, 0f);
        b.define(LIFE, 20);
        b.define(STYLE, 0);
        b.define(SPEED, 0f);
        b.define(FOLLOW, -1);
        b.define(OWNER, -1);
        b.define(YAW, 0f);
        b.define(PITCH, 0f);
        b.define(TARGET, new Vector3f());
        b.define(HAS_TARGET, false);
    }

    // ---------------------------------------------------------------- data

    public String kind() { return entityData.get(KIND); }
    public String technique() { return entityData.get(TECH); }
    public float size() { return entityData.get(SIZE); }
    public float len() { return entityData.get(LEN); }
    /** Lifetime in ticks; 0 or less = until discarded by its owner. */
    public int life() { return entityData.get(LIFE); }
    public int style() { return entityData.get(STYLE); }
    public float speed() { return entityData.get(SPEED); }
    public int followId() { return entityData.get(FOLLOW); }
    public int ownerId() { return entityData.get(OWNER); }
    /** Shape yaw, atan2(dx, dz) degrees; see {@link Fx#aim}. */
    public float aimYaw() { return entityData.get(YAW); }
    /** Shape pitch, vanilla xRot convention (negative = up). */
    public float aimPitch() { return entityData.get(PITCH); }
    public Vec3 aimDir() { return Fx.dir(aimYaw(), aimPitch()); }
    @Nullable public Vec3 target() { return entityData.get(HAS_TARGET) ? new Vec3(entityData.get(TARGET)) : null; }

    public SpellFx setKind(String v) { entityData.set(KIND, v); return this; }
    public SpellFx setTechnique(String v) { entityData.set(TECH, v); return this; }
    public SpellFx setSize(float v) { entityData.set(SIZE, v); return this; }
    public SpellFx setLen(float v) { entityData.set(LEN, v); return this; }
    public SpellFx setLife(int v) { entityData.set(LIFE, v); return this; }
    public SpellFx setStyle(int v) { entityData.set(STYLE, v); return this; }
    public SpellFx setSpeed(float v) { entityData.set(SPEED, v); return this; }
    public SpellFx setFollow(@Nullable Entity e) { entityData.set(FOLLOW, e == null ? -1 : e.getId()); return this; }
    public SpellFx setOwner(@Nullable Entity e) { entityData.set(OWNER, e == null ? -1 : e.getId()); return this; }

    /** Points the shape along {@code dir} (yaw/pitch from {@link Fx#aim}); also sets the velocity if speed > 0. */
    public SpellFx setDir(Vec3 dir) {
        Fx.Aim a = Fx.aim(dir);
        entityData.set(YAW, a.yaw());
        entityData.set(PITCH, a.pitch());
        setYRot(a.yaw());
        setXRot(a.pitch());
        if (speed() > 0) setDeltaMovement(dir.normalize().scale(speed()));
        return this;
    }

    public SpellFx setTarget(@Nullable Vec3 t) {
        entityData.set(HAS_TARGET, t != null);
        if (t != null) entityData.set(TARGET, t.toVector3f());
        return this;
    }

    @Nullable
    public Entity follow() {
        int id = followId();
        return id < 0 ? null : level().getEntity(id);
    }

    // ---------------------------------------------------------------- ticking

    @Override
    public void tick() {
        super.tick();
        Entity f = follow();
        if (f != null) {
            setPos(f.getX(), f.getY(), f.getZ());
        } else if (getDeltaMovement().lengthSqr() > 0) {
            setPos(position().add(getDeltaMovement()));
        }
        if (!level().isClientSide) {
            int life = life();
            if ((life > 0 && tickCount >= life) || (followId() >= 0 && (f == null || f.isRemoved()))) discard();
        }
    }

    // ---------------------------------------------------------------- creation

    /** A new shape at {@code pos}, not yet added to the level. */
    public static SpellFx create(ServerLevel level, String kind, String technique, Vec3 pos) {
        SpellFx fx = new SpellFx(ModRegistries.SPELL_FX.get(), level);
        fx.setKind(kind).setTechnique(technique);
        fx.setPos(pos);
        return fx;
    }

    // ---------------------------------------------------------------- vanilla behaviour off

    @Override
    public boolean isPickable() { return false; }

    @Override
    public boolean isPushable() { return false; }

    @Override
    public PushReaction getPistonPushReaction() { return PushReaction.IGNORE; }

    @Override
    public boolean isAttackable() { return false; }

    @Override
    public boolean shouldBeSaved() { return false; }

    @Override
    public boolean shouldRenderAtSqrDistance(double d) {
        double r = Math.max(64, (len() + size()) * 8);
        return d < r * r;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        discard(); // never saved; if one ever loads, it goes
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}
}
