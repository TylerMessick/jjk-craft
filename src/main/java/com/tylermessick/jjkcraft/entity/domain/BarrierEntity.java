package com.tylermessick.jjkcraft.entity.domain;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/**
 * A closed domain's barrier: the shell left at the cast site in the world (hit from outside) and the shell around the
 * instance cell (hit from inside). The domain core owns its behaviour (hp, damage, breaking); the domain content agent
 * owns its renderer (client/domain/BarrierRenderer) and reads only the synced getters below.
 */
public class BarrierEntity extends Entity {
    private static final EntityDataAccessor<String> DOMAIN = SynchedEntityData.defineId(BarrierEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Float> RADIUS = SynchedEntityData.defineId(BarrierEntity.class, EntityDataSerializers.FLOAT);
    /** 0..1 of max hp, for cracks. */
    private static final EntityDataAccessor<Float> HP = SynchedEntityData.defineId(BarrierEntity.class, EntityDataSerializers.FLOAT);
    /** S2CDomainState phase constants (BUILDING while it closes, ACTIVE, COLLAPSE while it shatters). */
    private static final EntityDataAccessor<Integer> PHASE = SynchedEntityData.defineId(BarrierEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> OWNER = SynchedEntityData.defineId(BarrierEntity.class, EntityDataSerializers.INT);
    /** True for the shell seen from inside the instance cell. */
    private static final EntityDataAccessor<Boolean> INNER = SynchedEntityData.defineId(BarrierEntity.class, EntityDataSerializers.BOOLEAN);
    /** Server game tick of the current phase's start. */
    private static final EntityDataAccessor<Integer> PHASE_TICK = SynchedEntityData.defineId(BarrierEntity.class, EntityDataSerializers.INT);

    /** Server only: the domain instance this shell belongs to (DomainInstance.uid); 0 = none, the shell removes itself. */
    public long domainUid;

    public BarrierEntity(EntityType<? extends BarrierEntity> type, Level level) {
        super(type, level);
        noPhysics = true;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        b.define(DOMAIN, "");
        b.define(RADIUS, 16f);
        b.define(HP, 1f);
        b.define(PHASE, 0);
        b.define(OWNER, -1);
        b.define(INNER, false);
        b.define(PHASE_TICK, 0);
    }

    public String domainId() { return entityData.get(DOMAIN); }
    public float radius() { return entityData.get(RADIUS); }
    public float hpFraction() { return entityData.get(HP); }
    public int phase() { return entityData.get(PHASE); }
    public int ownerId() { return entityData.get(OWNER); }
    public boolean inner() { return entityData.get(INNER); }
    public int phaseTick() { return entityData.get(PHASE_TICK); }

    public void setDomainId(String v) { entityData.set(DOMAIN, v); }
    public void setRadius(float v) { entityData.set(RADIUS, v); }
    public void setHpFraction(float v) { entityData.set(HP, v); }
    public void setPhase(int v, int tick) { entityData.set(PHASE, v); entityData.set(PHASE_TICK, tick); }
    public void setOwnerId(int v) { entityData.set(OWNER, v); }
    public void setInner(boolean v) { entityData.set(INNER, v); }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide && (tickCount % 20 == 0)
                && com.tylermessick.jjkcraft.domain.DomainManager.barrierOrphan(this)) discard();
    }

    /**
     * Anything that hurts the shell directly (a technique's hit, a command) damages this side's barrier hp.
     * Player melee reaches the shell through C2S_BarrierHit, since the sphere is far bigger than any hitbox.
     */
    @Override
    public boolean hurt(net.minecraft.world.damagesource.DamageSource source, float amount) {
        if (level().isClientSide || isInvulnerableTo(source)) return false;
        com.tylermessick.jjkcraft.domain.DomainManager.hitBarrier(this, amount, source.getEntity(), level().getGameTime());
        return true;
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean ignoreExplosion(net.minecraft.world.level.Explosion explosion) {
        return true;
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    /** Barrier shells span the whole domain; keep them rendered from anywhere inside or near. */
    @Override
    public boolean shouldRenderAtSqrDistance(double d) {
        double r = radius() + 96;
        return d < r * r;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}
}
