package com.tylermessick.jjkcraft.sentencing;

import com.tylermessick.jjkcraft.move.sentencing.SentencingMoves;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.Level;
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

import java.util.UUID;

/**
 * Judgeman: Deadly Sentencing's shikigami, an original design (tools/art/gen_judgeman.py): a tall, faceless arbiter in
 * layered indigo robes with brass trim and a parchment stole, a brass mask split by one lit vertical seam, scales of
 * judgement on the chest, the gavel in its right hand; it floats, its hem fraying into cursed energy.
 * <ul>
 *   <li>DECOY (move Judgeman): rises in front of the caster for {@code dur_t} ticks and draws aggro (taunt): hostile
 *       mobs within 16 blocks turn on it. It can be struck; at 0 HP or when its time is up it sinks away.</li>
 *   <li>JUDGE (the domain): seated above the bench, untouchable; reads the charge and slams the gavel for the verdict.</li>
 * </ul>
 */
public class Judgeman extends PathfinderMob implements GeoEntity {
    public static final int DECOY = 0, JUDGE = 1;
    public static final int ACT_NONE = 0, ACT_READ = 1, ACT_SLAM = 2, ACT_RISE = 3, ACT_VANISH = 4;
    public static final int VANISH_T = 14;
    static final double TAUNT_RANGE = 16;

    private static final EntityDataAccessor<Integer> MODE = SynchedEntityData.defineId(Judgeman.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> ACTION = SynchedEntityData.defineId(Judgeman.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> ACTION_SEQ = SynchedEntityData.defineId(Judgeman.class, EntityDataSerializers.INT);

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    @Nullable private UUID owner;
    private int life = 200;
    private int vanishing = -1;
    private int lastSeq = -1;

    public Judgeman(EntityType<? extends Judgeman> type, Level level) {
        super(type, level);
        setNoGravity(true);
        setPersistenceRequired();
    }

    public static AttributeSupplier.Builder attributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 40).add(Attributes.ARMOR, 6)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0).add(Attributes.MOVEMENT_SPEED, 0.0);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(MODE, DECOY);
        b.define(ACTION, ACT_NONE);
        b.define(ACTION_SEQ, 0);
    }

    public int mode() {
        return entityData.get(MODE);
    }

    public int action() {
        return entityData.get(ACTION);
    }

    public void act(int action) {
        entityData.set(ACTION, action);
        entityData.set(ACTION_SEQ, entityData.get(ACTION_SEQ) + 1);
    }

    /** As the decoy summoned by {@code caster} for {@code ticks}. */
    public void decoy(LivingEntity caster, int ticks) {
        owner = caster.getUUID();
        life = ticks;
        entityData.set(MODE, DECOY);
        act(ACT_RISE);
    }

    /** As the judge on the bench of {@code caster}'s domain: no AI, untouchable. */
    public void seat(LivingEntity caster) {
        owner = caster.getUUID();
        life = Integer.MAX_VALUE;
        entityData.set(MODE, JUDGE);
        setNoAi(true);
        setInvulnerable(true);
        setSilent(true);
    }

    @Nullable
    public UUID owner() {
        return owner;
    }

    @Override
    public void tick() {
        super.tick();
        setDeltaMovement(getDeltaMovement().multiply(0.5, 0, 0.5));
        if (level().isClientSide) return;
        if (vanishing >= 0) {
            if (++vanishing >= VANISH_T) discard();
            return;
        }
        if (mode() == DECOY) {
            if (--life <= 0) {
                vanish();
                return;
            }
            if (tickCount % 10 == 0) taunt();
            // hover a little above the ground in front of the caster
            if (tickCount % 4 == 0 && onGround()) setPos(getX(), getY() + 0.05, getZ());
        }
    }

    /** Draws aggro: every hostile mob within 16 blocks turns on Judgeman. */
    void taunt() {
        for (Mob m : level().getEntitiesOfClass(Mob.class, getBoundingBox().inflate(TAUNT_RANGE), m -> m instanceof Enemy && m.isAlive() && m != this)) {
            if (owner != null && owner.equals(m.getUUID())) continue;
            if (m.getTarget() != this) m.setTarget(this);
        }
    }

    public void vanish() {
        if (vanishing >= 0) return;
        vanishing = 0;
        act(ACT_VANISH);
        setInvulnerable(true);
        if (level() instanceof ServerLevel sl)
            SentencingMoves.fx(sl, SentencingMoves.FX_JUDGEMAN, position()).size(1).style(1).life(VANISH_T + 4).spawn();
    }

    @Override
    public boolean hurt(DamageSource src, float amount) {
        if (mode() == JUDGE || vanishing >= 0) return false;
        return super.hurt(src, amount);
    }

    @Override
    public void die(DamageSource src) {
        if (mode() == DECOY && !level().isClientSide) {
            setHealth(1f);
            vanish();
            return;
        }
        super.die(src);
    }

    @Override
    public boolean isPushable() {
        return mode() == DECOY && vanishing < 0;
    }

    @Override
    protected void doPush(Entity e) {}

    @Override
    public boolean removeWhenFarAway(double d) {
        return false;
    }

    @Override
    public boolean shouldShowName() {
        return false;
    }

    @Override
    public Vec3 getLeashOffset() {
        return Vec3.ZERO;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag t) {
        super.addAdditionalSaveData(t);
        t.putInt("JudgeMode", mode());
        t.putInt("Life", life);
        if (owner != null) t.putUUID("Owner", owner);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag t) {
        super.readAdditionalSaveData(t);
        entityData.set(MODE, t.getInt("JudgeMode"));
        life = t.getInt("Life");
        if (t.hasUUID("Owner")) owner = t.getUUID("Owner");
        // a judge outlives no domain: one saved with the world is gone on load
        if (mode() == JUDGE) discard();
    }

    // ------------------------------------------------------------------ GeckoLib

    private static final RawAnimation FLOAT = RawAnimation.begin().thenLoop("float"), SEATED = RawAnimation.begin().thenLoop("seated");

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar c) {
        c.add(new AnimationController<>(this, "base", 5, this::base));
        c.add(new AnimationController<>(this, "action", 2, this::action));
    }

    private PlayState base(AnimationState<Judgeman> st) {
        return st.setAndContinue(mode() == JUDGE ? SEATED : FLOAT);
    }

    private PlayState action(AnimationState<Judgeman> st) {
        int a = action();
        int seq = entityData.get(ACTION_SEQ);
        if (a == ACT_NONE) return PlayState.STOP;
        if (seq != lastSeq) {
            lastSeq = seq;
            st.getController().forceAnimationReset();
        }
        String clip = switch (a) {
            case ACT_READ -> "read";
            case ACT_SLAM -> "slam";
            case ACT_RISE -> "rise";
            default -> "vanish";
        };
        return st.setAndContinue(RawAnimation.begin().thenPlayAndHold(clip));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }
}
