package com.tylermessick.jjkcraft.entity.curse;

import com.tylermessick.jjkcraft.data.CurseDef;
import com.tylermessick.jjkcraft.data.JjkRegistries;
import com.tylermessick.jjkcraft.world.Exorcism;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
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
 * curse data, behaviour from {@link CurseBehaviors} (default "melee_basic", see {@link CurseMelee}). GeckoLib
 * controllers (section 8): "base" loops spawn / idle / walk / run / death by those clip names, "action" plays a
 * one-shot clip set with {@link #playAction(String)} (an attack's "anim"), "face" plays "face" if the model has one.
 * <p>
 * Life cycle: stats from the data are applied on the first server tick (again after a reload, without healing);
 * the behaviour's goals are added once per loaded entity. On death the "death" clip plays and holds for
 * {@link #deathHoldTicks()} ticks, then the body dissolves into cursed residue and is removed; exorcism rewards
 * (XP, Negative Energy drop, {@link com.tylermessick.jjkcraft.world.CurseExorcisedEvent}) go out from {@link Exorcism}.
 * Curse owners use the public API and {@link #state()} for their own data.
 */
public class CurseEntity extends Monster implements GeoEntity {
    private static final EntityDataAccessor<String> ACTION = SynchedEntityData.defineId(CurseEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Integer> ACTION_SEQ = SynchedEntityData.defineId(CurseEntity.class, EntityDataSerializers.INT);

    /** Ticks the death clip holds before the body dissolves (state int "death_t" overrides it per curse). */
    public static final int DEATH_HOLD_T = 30;

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private final CompoundTag state = new CompoundTag();
    private boolean statsApplied;
    private boolean goalsAdded;
    private boolean exorcised;
    private int lastSeq = -1;
    private CurseDef cachedDef;

    public CurseEntity(EntityType<? extends CurseEntity> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder attributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 20).add(Attributes.MOVEMENT_SPEED, 0.25)
                .add(Attributes.ATTACK_DAMAGE, 2).add(Attributes.FOLLOW_RANGE, 32).add(Attributes.ARMOR, 0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0).add(Attributes.STEP_HEIGHT, 0.6);
    }

    /** The curse id, e.g. "fly_head". */
    public String curseId() {
        ResourceLocation k = BuiltInRegistries.ENTITY_TYPE.getKey(getType());
        return k.getPath();
    }

    public Optional<CurseDef> def() {
        if (cachedDef != null) return Optional.of(cachedDef);
        Optional<CurseDef> d = level().registryAccess().registry(JjkRegistries.CURSE)
                .flatMap(r -> r.getOptional(com.tylermessick.jjkcraft.JjkCraft.id(curseId())));
        d.ifPresent(x -> cachedDef = x);
        return d;
    }

    /** Grade index 0 (Grade 4) .. 5 (Special). */
    public int grade() {
        return def().map(CurseDef::grade).orElse(0);
    }

    public CurseBehavior behavior() {
        return CurseBehaviors.get(def().map(CurseDef::ai).orElse(CurseMelee.MELEE_BASIC));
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

    /** The clip the action controller is playing or last played ("" for none). */
    public String currentAction() {
        return entityData.get(ACTION);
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

    /** Applies the data's stats. Safe to call again: only changed base values are written. */
    public void applyStats(CurseDef d) {
        setBase(Attributes.MAX_HEALTH, d.hp());
        setBase(Attributes.ARMOR, d.armor());
        setBase(Attributes.MOVEMENT_SPEED, d.speed());
        float dmg = 0;
        for (CurseDef.Attack a : d.attacks()) dmg = Math.max(dmg, a.damage());
        if (dmg > 0) setBase(Attributes.ATTACK_DAMAGE, dmg);
        int tier = CurseGrades.tier(d.grade());
        setBase(Attributes.FOLLOW_RANGE, 24 + 8 * tier);
        setBase(Attributes.KNOCKBACK_RESISTANCE, Math.min(0.9, 0.2 * tier));
        setBase(Attributes.STEP_HEIGHT, getBbHeight() > 2.0f ? 1.1 : 0.6);
    }

    private void setBase(Holder<Attribute> attr, double v) {
        AttributeInstance a = getAttribute(attr);
        if (a != null && a.getBaseValue() != v) a.setBaseValue(v);
    }

    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel)) return;
        if (!statsApplied || !goalsAdded) {
            Optional<CurseDef> d = def();
            if (d.isPresent()) {
                if (!statsApplied) {
                    statsApplied = true;
                    boolean fresh = !state.getBoolean("stats_done");
                    applyStats(d.get());
                    if (fresh) {
                        setHealth(getMaxHealth());
                        state.putBoolean("stats_done", true);
                    }
                }
                if (!goalsAdded) {
                    goalsAdded = true;
                    behavior().goals(this);
                }
            } else if (!goalsAdded) {
                // no data (yet): fight with the default melee so a curse is never inert
                goalsAdded = true;
                CurseBehaviors.get(CurseMelee.MELEE_BASIC).goals(this);
            }
        }
        if (isAlive()) behavior().tick(this);
    }

    @Override
    public boolean hurt(DamageSource src, float amount) {
        if (level() instanceof ServerLevel) amount = behavior().hurt(this, src, amount);
        if (amount <= 0) return false;
        return super.hurt(src, amount);
    }

    @Override
    public void die(DamageSource src) {
        boolean first = !dead && !isRemoved();
        if (level() instanceof ServerLevel && first) behavior().died(this, src);
        super.die(src);
        if (first && !exorcised && level() instanceof ServerLevel) {
            exorcised = true;
            Exorcism.onExorcised(this, src);
        }
    }

    private static final net.minecraft.core.particles.DustParticleOptions ASH =
            new net.minecraft.core.particles.DustParticleOptions(new org.joml.Vector3f(0.20f, 0.08f, 0.26f), 0.55f);
    private static final net.minecraft.core.particles.DustParticleOptions ASH_HOT =
            new net.minecraft.core.particles.DustParticleOptions(new org.joml.Vector3f(0.55f, 0.22f, 0.62f), 0.4f);

    /** Ticks the death clip holds before the body dissolves. */
    public int deathHoldTicks() {
        return state.contains("death_t") ? Mth.clamp(state.getInt("death_t"), 1, 200) : DEATH_HOLD_T;
    }

    @Override
    protected void tickDeath() {
        ++deathTime;
        if (level() instanceof ServerLevel sl) {
            int hold = deathHoldTicks();
            // the body starts shedding residue in the last third of the hold, then comes apart
            if (deathTime > hold * 2 / 3 && deathTime < hold && deathTime % 3 == 0) residue(sl, 0.35f);
            if (deathTime >= hold && !isRemoved()) {
                residue(sl, 1f);
                sl.playSound(null, getX(), getY(), getZ(), SoundEvents.SOUL_ESCAPE.value(), SoundSource.HOSTILE, 1.0f, 0.6f);
                remove(RemovalReason.KILLED);
            }
        }
    }

    /**
     * Dissolve: the body comes apart in horizontal bands from the feet up. Every particle starts on the body's outline
     * and lifts and drifts inward along it (no random scatter).
     */
    private void residue(ServerLevel sl, float amount) {
        float w = getBbWidth() * 0.5f, h = getBbHeight();
        int bands = Math.max(2, Math.round(h * 2.5f * amount));
        int ring = Math.max(6, Math.round(getBbWidth() * 6));
        for (int b = 0; b < bands; b++) {
            double y = getY() + h * (b + 0.5) / bands;
            for (int i = 0; i < ring; i++) {
                double a = (i + b * 0.5) * Math.PI * 2 / ring;
                double cx = Math.sin(a) * w, cz = Math.cos(a) * w;
                // violet-black ash flakes peel off the outline and lift away, a little outward
                // dust is world-lit and reads as black at night, so every other flake is a self-lit violet mote
                if (i % 2 == 0) sl.sendParticles(ASH, getX() + cx, y, getZ() + cz, 0, cx * 0.6, 1.0, cz * 0.6, 0.05);
                else sl.sendParticles(ParticleTypes.REVERSE_PORTAL, getX() + cx, y, getZ() + cz, 0, cx * 0.3, 0.6, cz * 0.3, 0.06);
                if (amount >= 1f && b == bands / 2 && i % 4 == 0)
                    sl.sendParticles(ASH_HOT, getX() + cx * 0.5, y, getZ() + cz * 0.5, 0, 0, 1, 0, 0.04);
            }
        }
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

    // ---- sound hook (m4-curses-low): a curse's own jjkcraft:curse.<id>.ambient / hurt / death when that event is
    // registered (curse owners register theirs, e.g. entity/curse/low/CurseLowSounds), the vanilla monster sounds otherwise
    private net.minecraft.sounds.SoundEvent curseSound(String layer, net.minecraft.sounds.SoundEvent fallback) {
        net.minecraft.sounds.SoundEvent s = BuiltInRegistries.SOUND_EVENT.get(com.tylermessick.jjkcraft.JjkCraft.id("curse." + curseId() + "." + layer));
        return s != null ? s : fallback;
    }

    @Override
    protected net.minecraft.sounds.SoundEvent getAmbientSound() {
        return curseSound("ambient", super.getAmbientSound());
    }

    @Override
    protected net.minecraft.sounds.SoundEvent getHurtSound(DamageSource src) {
        return curseSound("hurt", super.getHurtSound(src));
    }

    @Override
    protected net.minecraft.sounds.SoundEvent getDeathSound() {
        return curseSound("death", super.getDeathSound());
    }

    @Override
    protected int getBaseExperienceReward() {
        return 3 + 4 * CurseGrades.tier(grade());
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
        // stats are re-applied on the next tick without healing. Goals are not touched here: an entity read from disk is a
        // new instance whose goals are added on its first tick, and a /data merge on a live one must not add them twice.
        statsApplied = false;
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

    /**
     * Invisible to anyone who cannot see curses (a non-sorcerer): their client draws only the shimmer, and HUD marks
     * that honour invisibility (Epic Fight's target indicator, name tags) stay off the unseen curse.
     */
    @Override
    public boolean isInvisibleTo(Player player) {
        return !com.tylermessick.jjkcraft.world.CurseVisibility.seesCurses(player) || super.isInvisibleTo(player);
    }

    @Override
    protected boolean shouldDespawnInPeaceful() {
        return true;
    }
}
