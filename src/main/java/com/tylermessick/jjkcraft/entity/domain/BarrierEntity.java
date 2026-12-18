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
    protected void readAdditionalSaveData(CompoundTag tag) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}
}
