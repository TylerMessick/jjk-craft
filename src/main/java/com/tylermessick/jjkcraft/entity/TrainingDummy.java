package com.tylermessick.jjkcraft.entity;

import com.tylermessick.jjkcraft.combat.Sounds;
import com.tylermessick.jjkcraft.net.S2CFxSpawn;
import com.tylermessick.jjkcraft.registry.ModRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.PacketDistributor;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * Training dummy (Jujutsu High training yard): never dies, heals between bouts, and reports every hit as a floating
 * number plus Black Flash timing ("BLACK FLASH +1t" or "late by 2t"). Sneak-use picks it back up.
 */
public class TrainingDummy extends Mob implements GeoEntity {
    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("idle");
    private static final RawAnimation HIT = RawAnimation.begin().thenPlay("hit");
    private static final RawAnimation HEAVY = RawAnimation.begin().thenPlay("black_flash");

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private long lastHurtTick;
    private float bout;

    public TrainingDummy(EntityType<? extends TrainingDummy> type, Level level) {
        super(type, level);
        setPersistenceRequired();
    }

    public static AttributeSupplier.Builder attributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 1000).add(Attributes.KNOCKBACK_RESISTANCE, 1.0)
                .add(Attributes.MOVEMENT_SPEED, 0);
    }

    @Override
    protected void registerGoals() {}

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean removeWhenFarAway(double d) {
        return false;
    }

    @Override
    public void knockback(double strength, double x, double z) {}

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (level().isClientSide || isInvulnerableTo(source)) return false;
        if (source.getEntity() == null && !source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) return false;
        float before = getHealth();
        boolean hit = super.hurt(source, amount);
        if (hit) {
            float dealt = Math.max(0, before - getHealth());
            long now = level().getGameTime();
            if (now - lastHurtTick > 100) bout = 0;
            bout += dealt;
            lastHurtTick = now;
            if (getHealth() < 100) setHealth(getMaxHealth());
            if (!source.is(com.tylermessick.jjkcraft.combat.BlackFlash.DAMAGE)) {
                readout("dmg", dealt, 0);
                triggerAnim("main", "hit");
            }
            Sounds.play(this, Sounds.DUMMY_HIT, SoundSource.NEUTRAL, 0.7f, 0.9f + random.nextFloat() * 0.2f);
        }
        return hit;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return null;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return null;
    }

    @Override
    public void die(DamageSource source) {
        setHealth(getMaxHealth());
    }

    /**
     * /kill removes it. Without this the vanilla kill (a generic-kill hit) reached die(), which refills health, so
     * "kill @e[type=jjkcraft:training_dummy]" left every dummy standing and a following summon stacked a second one.
     */
    @Override
    public void kill() {
        remove(RemovalReason.KILLED);
    }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide && level().getGameTime() - lastHurtTick > 100 && getHealth() < getMaxHealth()) {
            setHealth(getMaxHealth());
        }
    }

    public void readoutBlackFlash(float damage, int timing) {
        readout("bf", damage, timing);
        triggerAnim("main", "black_flash");
    }

    public void readoutLate(int ticksLate) {
        readout("late", ticksLate, 0);
    }

    private void readout(String what, float value, int extra) {
        if (!(level() instanceof ServerLevel sl)) return;
        PacketDistributor.sendToPlayersNear(sl, null, getX(), getY(), getZ(), 48,
                new S2CFxSpawn("dummy_" + what, getId(), 0, getX(), getY() + getBbHeight() + 0.3, getZ(), value, extra, (int) (bout * 10)));
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (player.isShiftKeyDown()) {
            if (!level().isClientSide) {
                if (!player.getAbilities().instabuild) player.getInventory().add(new ItemStack(ModRegistries.TRAINING_DUMMY_ITEM.get()));
                discard();
            }
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        return InteractionResult.PASS;
    }

    @Override
    public boolean canBeLeashed() {
        return false;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "main", 2, state -> state.setAndContinue(IDLE))
                .triggerableAnim("hit", HIT).triggerableAnim("black_flash", HEAVY));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }

    @Override
    public boolean isAffectedByPotions() {
        return false;
    }

    @Override
    public boolean canBeAffected(net.minecraft.world.effect.MobEffectInstance effect) {
        return false;
    }

    public static boolean isDummy(LivingEntity e) {
        return e instanceof TrainingDummy;
    }
}
