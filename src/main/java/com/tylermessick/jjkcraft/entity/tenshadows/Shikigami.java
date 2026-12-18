package com.tylermessick.jjkcraft.entity.tenshadows;

import com.tylermessick.jjkcraft.data.MoveDef;
import com.tylermessick.jjkcraft.entity.SpellFx;
import com.tylermessick.jjkcraft.move.Hit;
import com.tylermessick.jjkcraft.move.Moves;
import com.tylermessick.jjkcraft.move.Owned;
import com.tylermessick.jjkcraft.move.tenshadows.TenShadowsMoves;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * A Ten Shadows shikigami: rises out of its summoner's shadow (GeckoLib "summon", invulnerable and without AI until it
 * is out), acts on its own AI, and sinks back ("dispel") when its time is up, its summoner leaves or dies, or the
 * technique changes (then {@link Owned} discards it at once). Allied to its summoner and the summoner's other
 * shikigami: it never targets them and they cannot hurt it. Destroyed in a fight, it is gone for a day
 * ({@link TenShadowsMoves#markDestroyed}). Never saved.
 *
 * <p>Animation: controller "base" plays summon / dispel / idle / walk / run (or the subclass's own loop), controller
 * "action" plays the synced action (bite, dive, tongue, spray, stomp) from its first frame each time its sequence
 * number changes, so a triggered beat always lands on the server tick that started it.
 */
public abstract class Shikigami extends PathfinderMob implements GeoEntity {
    public static final int EMERGE = 0, ACTIVE = 1, DISPEL = 2;
    private static final EntityDataAccessor<Integer> OWNER_ID = SynchedEntityData.defineId(Shikigami.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Byte> STATE = SynchedEntityData.defineId(Shikigami.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Integer> ACTION = SynchedEntityData.defineId(Shikigami.class, EntityDataSerializers.INT);

    protected static final RawAnimation SUMMON = RawAnimation.begin().thenPlayAndHold("summon");
    protected static final RawAnimation DISPEL_ANIM = RawAnimation.begin().thenPlayAndHold("dispel");
    protected static final RawAnimation IDLE = RawAnimation.begin().thenLoop("idle");
    protected static final RawAnimation WALK = RawAnimation.begin().thenLoop("walk");
    protected static final RawAnimation RUN = RawAnimation.begin().thenLoop("run");

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    @Nullable protected UUID ownerUuid;
    /** The summoner as given at setup (server); looked up by UUID when it is gone (relog, dimension change). */
    @Nullable private LivingEntity ownerRef;
    @Nullable protected MoveDef move;
    /** Ticks left before it dispels on its own; -1 = until told. */
    protected int life = -1;
    protected int stateTicks;
    /** Ticks the summon rise takes (no AI, invulnerable). */
    protected int emergeTicks = 14;
    /** Ticks from dispel start until it is gone. */
    protected int dispelTicks = 22;
    /** Destroyed-for-a-day bookkeeping id; null = exempt (rabbits). */
    @Nullable protected String shikiId;
    @Nullable protected LivingEntity castTarget;
    private int lastActionSeq = -1;

    protected Shikigami(EntityType<? extends Shikigami> type, Level level) {
        super(type, level);
        this.xpReward = 0;
    }

    // ---------------------------------------------------------------- setup

    /** Called by the executor right after creation, before it is added to the level. */
    public void setup(LivingEntity owner, @Nullable MoveDef move, int lifeTicks, float hp) {
        this.ownerUuid = owner.getUUID();
        this.ownerRef = owner;
        this.move = move;
        this.life = lifeTicks;
        entityData.set(OWNER_ID, owner.getId());
        var maxHp = getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH);
        if (maxHp != null && hp > 0) maxHp.setBaseValue(hp);
        setHealth(getMaxHealth());
    }

    public void setCastTarget(@Nullable LivingEntity t) { this.castTarget = t; }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(OWNER_ID, -1);
        b.define(STATE, (byte) EMERGE);
        b.define(ACTION, 0);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
    }

    // ---------------------------------------------------------------- state

    public int state() { return entityData.get(STATE); }
    protected void setState(int s) {
        entityData.set(STATE, (byte) s);
        stateTicks = 0;
    }
    public boolean active() { return state() == ACTIVE && isAlive(); }
    public boolean dispelling() { return state() == DISPEL; }
    public int stateTicks() { return stateTicks; }

    /** The action id currently playing (0 = none); low 8 bits id, the rest a sequence number. */
    public int actionId() { return entityData.get(ACTION) & 0xFF; }
    public int actionSeq() { return entityData.get(ACTION) >>> 8; }

    protected void action(int id) {
        int seq = (actionSeq() + 1) & 0xFFFFFF;
        entityData.set(ACTION, (seq << 8) | (id & 0xFF));
    }

    protected void clearAction() {
        entityData.set(ACTION, entityData.get(ACTION) & ~0xFF);
    }

    public int ownerId() { return entityData.get(OWNER_ID); }

    @Nullable
    public LivingEntity owner() {
        if (level() instanceof ServerLevel sl) {
            if (ownerUuid == null) return null;
            if (ownerRef != null && !ownerRef.isRemoved()) return ownerRef;
            Entity e = sl.getEntity(ownerUuid);
            return e instanceof LivingEntity le ? le : null;
        }
        Entity e = level().getEntity(ownerId());
        return e instanceof LivingEntity le ? le : null;
    }

    @Nullable public UUID ownerUuid() { return ownerUuid; }
    @Nullable public MoveDef move() { return move; }

    /** Starts sinking back into the shadow (no-op if already sinking). */
    public void dispel() {
        if (level().isClientSide || state() == DISPEL || isRemoved()) return;
        clearAction();
        setState(DISPEL);
        getNavigation().stop();
        setDeltaMovement(Vec3.ZERO);
        onDispel();
        pool(position(), poolRadius(), dispelTicks + 6, null);
        if (move != null) Moves.play(this, move.sounds().cast(), 0.6f, 0.8f);
    }

    protected void onDispel() {}

    /** Radius of the shadow pool it rises from and sinks into. */
    public float poolRadius() { return getBbWidth() * 0.9f + 0.4f; }

    /** A ts_pool shape owned by the summoner. */
    public SpellFx pool(Vec3 at, float radius, int life, @Nullable Vec3 from) {
        ServerLevel sl = (ServerLevel) level();
        SpellFx fx = SpellFx.create(sl, "ts_pool", "ten_shadows", at);
        fx.setSize(radius).setLife(life).setStyle(getId() * 31 + tickCount).setTarget(from);
        fx.setDir(Vec3.directionFromRotation(0, getYRot()));
        LivingEntity o = owner();
        fx.setOwner(o);
        sl.addFreshEntity(fx);
        if (ownerUuid != null) Owned.add(ownerUuid, fx);
        return fx;
    }

    // ---------------------------------------------------------------- ticking

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) return;
        stateTicks++;
        LivingEntity o = owner();
        if (o == null || !o.isAlive() || o.level() != level()) {
            if (o == null && ownerUuid != null && level().getServer() != null
                    && level().getServer().getPlayerList().getPlayer(ownerUuid) == null) {
                discard();
                return;
            }
            dispel();
        }
        switch (state()) {
            case EMERGE -> {
                if (stateTicks >= emergeTicks) {
                    setState(ACTIVE);
                    onActive();
                }
            }
            case ACTIVE -> {
                if (life > 0 && --life == 0) lifeEnded();
                else if (o != null && distanceToSqr(o) > 40 * 40) dispel();
            }
            case DISPEL -> {
                if (stateTicks >= dispelTicks) discard();
            }
            default -> {}
        }
    }

    protected void onActive() {}

    /** Its time is up (default: sink back now). */
    protected void lifeEnded() { dispel(); }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (active()) activeTick();
    }

    @Override
    protected boolean isImmobile() {
        // rising or sinking: no goals, no walking
        return super.isImmobile() || state() != ACTIVE;
    }

    /** One tick of the shikigami's own AI while active (server). */
    protected abstract void activeTick();

    // ---------------------------------------------------------------- targets

    /** Never the summoner, the summoner's shikigami, or anything already dead. */
    public boolean validTarget(@Nullable LivingEntity e) {
        if (e == null || !e.isAlive() || e == this || e.isSpectator() || isAlliedTo(e)) return false;
        if (e instanceof Player p && (p.isCreative() || p.isSpectator())) return false;
        LivingEntity o = owner();
        if (o != null && (e == o || e.distanceToSqr(o) > 32 * 32)) return false;
        return e.level() == level();
    }

    /**
     * What to go for: the current target, the target it was cast at, what the summoner just hit, what just hit the
     * summoner, else the nearest hostile mob near the summoner. Other players only when they fight the summoner.
     */
    @Nullable
    protected LivingEntity pickTarget(double range) {
        LivingEntity cur = getTarget();
        if (validTarget(cur)) return cur;
        if (validTarget(castTarget)) return castTarget;
        LivingEntity o = owner();
        if (o == null) return null;
        LivingEntity hit = o.getLastHurtMob();
        if (hit != null && o.tickCount - o.getLastHurtMobTimestamp() < 200 && validTarget(hit)) return hit;
        LivingEntity by = o.getLastHurtByMob();
        if (validTarget(by)) return by;
        AABB box = o.getBoundingBox().inflate(range);
        List<Mob> mobs = level().getEntitiesOfClass(Mob.class, box, m -> m instanceof Enemy && validTarget(m));
        Mob best = null;
        double bd = Double.MAX_VALUE;
        for (Mob m : mobs) {
            double d = m.distanceToSqr(o);
            if (d < bd) { bd = d; best = m; }
        }
        return best;
    }

    /** Hit.strike with the summoner as the attacker (Output, Zone and PvP rules apply). */
    protected float strike(LivingEntity target, float damage, String... tags) {
        LivingEntity o = owner();
        return Hit.strike(o != null ? o : this, move, target, damage, List.of(tags));
    }

    /** Keeps close to the summoner when idle; rises out of their shadow again if left far behind. */
    protected void followOwner(double keep, double speed, double sideOffset) {
        LivingEntity o = owner();
        if (o == null) return;
        double d = distanceTo(o);
        if (d > 22) {
            Vec3 back = Vec3.directionFromRotation(0, o.getYRot()).scale(-1.5);
            Vec3 side = new Vec3(-back.z, 0, back.x).normalize().scale(sideOffset);
            Vec3 to = com.tylermessick.jjkcraft.move.Fx.surface(level(), o.position().add(back).add(side).add(0, 1, 0));
            teleportTo(to.x, to.y, to.z);
            pool(to, poolRadius(), 20, null);
            getNavigation().stop();
            return;
        }
        if (d > keep) {
            Vec3 back = Vec3.directionFromRotation(0, o.getYRot()).scale(-1.2);
            Vec3 side = new Vec3(-back.z, 0, back.x).normalize().scale(sideOffset);
            Vec3 to = o.position().add(back).add(side);
            getNavigation().moveTo(to.x, to.y, to.z, d > keep * 2 ? speed * 1.4 : speed);
        } else if (getNavigation().isDone()) {
            getLookControl().setLookAt(o, 30, 30);
        }
    }

    protected void faceTowards(Vec3 p) {
        double dx = p.x - getX(), dz = p.z - getZ();
        float yaw = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90f;
        setYRot(yaw);
        yBodyRot = yaw;
        yHeadRot = yaw;
    }

    // ---------------------------------------------------------------- allies and damage

    @Override
    public boolean isAlliedTo(Entity e) {
        if (e == null) return false;
        if (ownerUuid != null) {
            if (ownerUuid.equals(e.getUUID())) return true;
            if (e instanceof Shikigami s && ownerUuid.equals(s.ownerUuid)) return true;
        }
        return super.isAlliedTo(e);
    }

    @Override
    public boolean canAttack(LivingEntity e) {
        return !isAlliedTo(e) && super.canAttack(e);
    }

    @Override
    public boolean hurt(DamageSource src, float amount) {
        if (level().isClientSide) return false;
        if (state() != ACTIVE && !src.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) return false;
        Entity by = src.getEntity();
        if (by != null && isAlliedTo(by)) return false;
        return super.hurt(src, amount);
    }

    @Override
    public void die(DamageSource src) {
        if (!level().isClientSide && !isRemoved() && state() != DISPEL) {
            clearAction();
            LivingEntity o = owner();
            if (shikiId != null && o instanceof Player p) TenShadowsMoves.markDestroyed(p, shikiId, this);
            pool(position(), poolRadius() * 1.15f, 30, null);
            if (move != null) Moves.play(this, move.sounds().impact(), 0.8f, 0.6f);
        }
        super.die(src);
    }

    @Override
    protected void tickDeath() {
        // sink into the shadow instead of falling over (the renderer plays "dispel" while dying)
        if (++deathTime >= 20 && !level().isClientSide && !isRemoved()) {
            remove(RemovalReason.KILLED);
        }
    }

    @Override public boolean removeWhenFarAway(double d) { return false; }
    @Override public boolean shouldBeSaved() { return false; }
    @Override protected boolean shouldDespawnInPeaceful() { return false; }
    @Override public boolean isPushable() { return active(); }
    @Override protected void doPush(Entity e) { if (!isAlliedTo(e)) super.doPush(e); }
    @Override public boolean canBeLeashed() { return false; }
    @Override public boolean causeFallDamage(float d, float m, DamageSource s) { return false; }
    @Override public void readAdditionalSaveData(CompoundTag t) { super.readAdditionalSaveData(t); discard(); }

    // ---------------------------------------------------------------- animation

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar c) {
        c.add(new AnimationController<>(this, "base", 3, this::basePredicate));
        c.add(new AnimationController<>(this, "action", 2, this::actionPredicate));
    }

    protected PlayState basePredicate(AnimationState<Shikigami> st) {
        if (state() == DISPEL || isDeadOrDying()) return cycle(st, DISPEL_ANIM, 1.0);
        if (state() == EMERGE || (tickCount < summonAnimTicks() && !st.isMoving() && actionId() == 0)) return cycle(st, SUMMON, 1.0);
        RawAnimation a = moveAnim(st);
        // feet keep pace with the ground: the walk/run cycle plays faster at a higher ground speed (no sliding)
        double v = groundSpeed();
        double want = a == RUN ? Mth.clamp(v / strideRun(), 0.8, 2.4) : a == WALK ? Mth.clamp(v / strideWalk(), 0.7, 1.8) : 1.0;
        return cycle(st, a, want);
    }

    /** Client: the base clip's playback speed now. GeckoLib scales the whole elapsed time by it, so it only changes in
     *  steps of a quarter (and with the clip), never every frame, or the cycle would jump. */
    private double baseSpeed = 1.0;
    @Nullable private RawAnimation baseClip;

    private PlayState cycle(AnimationState<Shikigami> st, RawAnimation a, double want) {
        double q = Math.round(want * 4) / 4.0;
        if (a != baseClip) {
            baseClip = a;
            baseSpeed = q;
        } else if (Math.abs(q - baseSpeed) >= 0.5) {
            baseSpeed = q;
        }
        st.getController().setAnimationSpeed(baseSpeed);
        return st.setAndContinue(a);
    }

    /** Horizontal blocks moved this tick, from the rendered position (client-side velocity is not reliable for mobs). */
    protected double groundSpeed() {
        double dx = getX() - xo, dz = getZ() - zo;
        return Math.sqrt(dx * dx + dz * dz);
    }

    /** Ground speed (blocks per tick) at which the run clip plays at 1x: its stride over its cycle. */
    protected double strideRun() { return 0.3; }
    protected double strideWalk() { return 0.12; }

    /** The base loop once out: idle, walk or run by default. */
    protected RawAnimation moveAnim(AnimationState<Shikigami> st) {
        if (!st.isMoving()) return IDLE;
        return groundSpeed() > 0.2 ? RUN : WALK;
    }

    /** Length of the "summon" clip in ticks (it keeps playing after the rise unless the creature moves). */
    protected int summonAnimTicks() { return emergeTicks + 10; }

    protected PlayState actionPredicate(AnimationState<Shikigami> st) {
        int id = actionId();
        if (id == 0 || state() != ACTIVE) {
            lastActionSeq = -1;
            return PlayState.STOP;
        }
        RawAnimation a = actionAnim(id);
        if (a == null) return PlayState.STOP;
        int seq = actionSeq();
        if (seq != lastActionSeq) {
            lastActionSeq = seq;
            st.getController().forceAnimationReset();
        }
        return st.setAndContinue(a);
    }

    /** The clip for an action id, or null. */
    @Nullable
    protected RawAnimation actionAnim(int id) { return null; }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }

    public static boolean sameOwner(Entity a, @Nullable UUID owner) {
        return a instanceof Shikigami s && owner != null && Objects.equals(s.ownerUuid, owner);
    }
}
