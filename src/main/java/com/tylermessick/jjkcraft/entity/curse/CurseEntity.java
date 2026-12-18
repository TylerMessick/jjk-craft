package com.tylermessick.jjkcraft.entity.curse;

import com.tylermessick.jjkcraft.data.CurseDef;
import com.tylermessick.jjkcraft.data.JjkRegistries;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.Optional;

/**
 * Every curse (Build spec sections 4 and 6). Its id is its entity type's path; stats, attacks and drops come from the
 * curse data, behaviour from {@link CurseBehaviors}. GeckoLib controllers (section 8): "base" loops spawn / idle / walk /
 * run / death by those clip names, "action" plays a one-shot clip set with {@link #playAction(String)} (an attack's
 * "anim"), "face" plays "face" if the model has one. The domain-era world agent owns this class; curse owners use its
 * public API and {@link #state()} for their own data.
 */
public class CurseEntity extends Monster implements GeoEntity {
    private static final EntityDataAccessor<String> ACTION = SynchedEntityData.defineId(CurseEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Integer> ACTION_SEQ = SynchedEntityData.defineId(CurseEntity.class, EntityDataSerializers.INT);

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private final CompoundTag state = new CompoundTag();
    private boolean statsApplied;
    private int lastSeq = -1;

    public CurseEntity(EntityType<? extends CurseEntity> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder attributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 20).add(Attributes.MOVEMENT_SPEED, 0.25)
                .add(Attributes.ATTACK_DAMAGE, 2).add(Attributes.FOLLOW_RANGE, 32).add(Attributes.ARMOR, 0);
    }

    /** The curse id, e.g. "fly_head". */
    public String curseId() {
        ResourceLocation k = BuiltInRegistries.ENTITY_TYPE.getKey(getType());
        return k.getPath();
    }

    public Optional<CurseDef> def() {
        return level().registryAccess().registry(JjkRegistries.CURSE).flatMap(r -> r.getOptional(com.tylermessick.jjkcraft.JjkCraft.id(curseId())));
    }

    /** Grade index 0 (Grade 4) .. 5 (Special). */
    public int grade() {
        return def().map(CurseDef::grade).orElse(0);
    }

    public CurseBehavior behavior() {
        return def().map(d -> CurseBehaviors.get(d.ai())).orElse(CurseBehaviors.NONE);
    }

    /** Per-curse scratch data for behaviours (saved with the entity). */
    public CompoundTag state() {
        return state;
    }

    /** Plays a one-shot clip on the "action" controller on every client (an attack's "anim"). */
    public void playAction(String clip) {
        entityData.set(ACTION, clip);
        entityData.set(ACTION_SEQ, entityData.get(ACTION_SEQ) + 1);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(ACTION, "");
        b.define(ACTION_SEQ, 0);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(7, new WaterAvoidingRandomStrollGoal(this, 0.8));
        goalSelector.addGoal(8, new LookAtPlayerGoal(this, Player.class, 12f));
        goalSelector.addGoal(9, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    @Override
    public void tick() {
        super.tick();
        if (level() instanceof ServerLevel && !statsApplied) {
            statsApplied = true;
            def().ifPresent(d -> {
                var hp = getAttribute(Attributes.MAX_HEALTH);
                if (hp != null && hp.getBaseValue() != d.hp()) {
                    hp.setBaseValue(d.hp());
                    setHealth(d.hp());
                }
                var ar = getAttribute(Attributes.ARMOR);
                if (ar != null) ar.setBaseValue(d.armor());
                var sp = getAttribute(Attributes.MOVEMENT_SPEED);
                if (sp != null) sp.setBaseValue(d.speed());
                behavior().goals(this);
            });
        }
        if (level() instanceof ServerLevel && isAlive()) behavior().tick(this);
    }

    @Override
    public boolean hurt(DamageSource src, float amount) {
        if (level() instanceof ServerLevel) amount = behavior().hurt(this, src, amount);
        if (amount <= 0) return false;
        return super.hurt(src, amount);
    }

    @Override
    public void die(DamageSource src) {
        if (level() instanceof ServerLevel) behavior().died(this, src);
        super.die(src);
    }

    @Override
    protected void dropCustomDeathLoot(ServerLevel level, DamageSource src, boolean recent) {
        super.dropCustomDeathLoot(level, src, recent);
        def().ifPresent(d -> d.drops().forEach(dr -> {
            if (random.nextFloat() < dr.chance()) {
                BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(dr.item())).ifPresent(it -> spawnAtLocation(new ItemStack(it)));
            }
        }));
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.put("CurseState", state.copy());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("CurseState")) {
            for (String k : tag.getCompound("CurseState").getAllKeys()) state.put(k, tag.getCompound("CurseState").get(k));
        }
        statsApplied = true;
    }

    // ---------------------------------------------------------------- animation

    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("idle"), WALK = RawAnimation.begin().thenLoop("walk"),
            RUN = RawAnimation.begin().thenLoop("run"), DEATH = RawAnimation.begin().thenPlayAndHold("death"),
            SPAWN = RawAnimation.begin().thenPlay("spawn"), FACE = RawAnimation.begin().thenLoop("face");

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar c) {
        c.add(new AnimationController<>(this, "base", 3, this::base));
        c.add(new AnimationController<>(this, "action", 2, this::action));
        c.add(new AnimationController<>(this, "face", 4, st -> st.setAndContinue(FACE)));
    }

    protected PlayState base(AnimationState<CurseEntity> st) {
        if (isDeadOrDying()) return st.setAndContinue(DEATH);
        if (tickCount < 20 && !st.isMoving()) return st.setAndContinue(SPAWN);
        if (!st.isMoving()) return st.setAndContinue(IDLE);
        double dx = getX() - xo, dz = getZ() - zo;
        return st.setAndContinue(dx * dx + dz * dz > 0.04 ? RUN : WALK);
    }

    protected PlayState action(AnimationState<CurseEntity> st) {
        String clip = entityData.get(ACTION);
        int seq = entityData.get(ACTION_SEQ);
        if (clip.isEmpty() || isDeadOrDying()) return PlayState.STOP;
        if (seq != lastSeq) {
            lastSeq = seq;
            st.getController().forceAnimationReset();
        }
        return st.setAndContinue(RawAnimation.begin().thenPlay(clip));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }

    @Override
    protected boolean shouldDespawnInPeaceful() {
        return true;
    }
}
