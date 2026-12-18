package com.tylermessick.jjkcraft.hub;

import com.tylermessick.jjkcraft.entity.SpellFx;
import com.tylermessick.jjkcraft.move.Fx;
import com.tylermessick.jjkcraft.move.Hit;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.List;
import java.util.UUID;

/**
 * The Jujutsu High examiner: an original NPC sorcerer (grey haori, paper-veil mask with a painted eye) who stands in the
 * exam arena. Right-click while an exam is due to take it; the exam's data sets its HP, damage, speed and techniques.
 * It only takes damage from its examinee during an exam and yields (never dies) at the exam's yield fraction.
 */
public class ExaminerEntity extends PathfinderMob implements GeoEntity {
    private static final EntityDataAccessor<String> ACTION = SynchedEntityData.defineId(ExaminerEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Integer> ACTION_SEQ = SynchedEntityData.defineId(ExaminerEntity.class, EntityDataSerializers.INT);
    /** 0 idle, 1 fighting, 2 yielded (kneeling). */
    private static final EntityDataAccessor<Integer> MODE = SynchedEntityData.defineId(ExaminerEntity.class, EntityDataSerializers.INT);

    public static final int IDLE = 0, FIGHT = 1, YIELDED = 2;

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private int lastSeq = -1;

    // server state
    BlockPos home;
    float homeYaw;
    UUID examinee;
    String examId = "";
    HubTables.Exam exam;
    int modeTicks, moveCd, actionT = -1;
    String move = "";
    Vec3 moveAim = Vec3.ZERO;

    public ExaminerEntity(EntityType<? extends ExaminerEntity> type, Level level) {
        super(type, level);
        setPersistenceRequired();
        xpReward = 0;
    }

    public static AttributeSupplier.Builder attributes() {
        return PathfinderMob.createMobAttributes().add(Attributes.MAX_HEALTH, 70).add(Attributes.MOVEMENT_SPEED, 0.3)
                .add(Attributes.ATTACK_DAMAGE, 4).add(Attributes.FOLLOW_RANGE, 40).add(Attributes.ARMOR, 2)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.6);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(ACTION, "");
        b.define(ACTION_SEQ, 0);
        b.define(MODE, IDLE);
    }

    public int mode() {
        return entityData.get(MODE);
    }

    void setMode(int m) {
        entityData.set(MODE, m);
        modeTicks = 0;
    }

    public void play(String clip) {
        entityData.set(ACTION, clip);
        entityData.set(ACTION_SEQ, entityData.get(ACTION_SEQ) + 1);
    }

    public void setHome(BlockPos p, float yaw) {
        home = p.immutable();
        homeYaw = yaw;
    }

    public BlockPos home() {
        return home == null ? blockPosition() : home;
    }

    public String examId() {
        return examId;
    }

    public UUID examinee() {
        return examinee;
    }

    // ---------------------------------------------------------------- exam control (called by Exams)

    void begin(ServerPlayer p, HubTables.Exam ex) {
        if (home == null) setHome(blockPosition(), getYRot());
        examinee = p.getUUID();
        examId = ex.id();
        exam = ex;
        attr(Attributes.MAX_HEALTH, ex.hp());
        attr(Attributes.MOVEMENT_SPEED, ex.speed());
        attr(Attributes.ARMOR, ex.armor());
        attr(Attributes.ATTACK_DAMAGE, ex.damage());
        setHealth(ex.hp());
        setTarget(p);
        setMode(FIGHT);
        moveCd = 30;
        actionT = -1;
        play("bow");
    }

    /** Ends the bout: yielded (kneel then stand) or reset at once. */
    void end(boolean yielded) {
        examinee = null;
        examId = "";
        exam = null;
        setTarget(null);
        getNavigation().stop();
        actionT = -1;
        if (yielded) {
            setMode(YIELDED);
            play("yield");
        } else {
            setMode(IDLE);
            play("bow");
        }
    }

    private void attr(net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> a, double v) {
        var i = getAttribute(a);
        if (i != null) i.setBaseValue(v);
    }

    @Override
    public InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        if (player instanceof ServerPlayer sp) Exams.interact(sp, this);
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    // ---------------------------------------------------------------- damage

    @Override
    public boolean hurt(DamageSource src, float amount) {
        if (level().isClientSide) return false;
        if (src.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) return super.hurt(src, amount);
        if (mode() != FIGHT || exam == null) return false;
        var attacker = src.getEntity();
        if (attacker == null || !attacker.getUUID().equals(examinee)) {
            if (!(attacker instanceof net.minecraft.world.entity.OwnableEntity o) || o.getOwner() == null || !o.getOwner().getUUID().equals(examinee)) return false;
        }
        float floor = getMaxHealth() * exam.yieldFrac();
        boolean hit = super.hurt(src, amount);
        if (hit && getHealth() <= floor + 0.01f) {
            setHealth(Math.max(1f, floor));
            if (level().getServer() != null && level().getServer().getPlayerList().getPlayer(examinee) instanceof ServerPlayer sp) {
                Exams.finish(sp, this, true);
            } else if (attacker instanceof ServerPlayer sp) {
                Exams.finish(sp, this, true);
            }
        }
        return hit;
    }

    @Override
    public void die(DamageSource src) {
        if (src.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) super.die(src);
        else if (mode() == FIGHT && exam != null) setHealth(Math.max(1f, getMaxHealth() * exam.yieldFrac())); // hurt() then sees the yield
        else setHealth(getMaxHealth());
    }

    @Override
    public boolean removeWhenFarAway(double d) {
        return false;
    }

    @Override
    public boolean isPushable() {
        return mode() == FIGHT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource s) {
        return net.minecraft.sounds.SoundEvents.PLAYER_HURT;
    }

    // ---------------------------------------------------------------- AI

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(8, new net.minecraft.world.entity.ai.goal.LookAtPlayerGoal(this, Player.class, 10f));
    }

    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel sl)) return;
        modeTicks++;
        switch (mode()) {
            case FIGHT -> fightTick(sl);
            case YIELDED -> {
                if (modeTicks > 70) {
                    setMode(IDLE);
                    setHealth(getMaxHealth());
                }
            }
            default -> idleTick();
        }
    }

    private void idleTick() {
        if (getHealth() < getMaxHealth()) setHealth(getMaxHealth());
        if (home != null && blockPosition().distSqr(home) > 2.5) {
            getNavigation().moveTo(home.getX() + 0.5, home.getY(), home.getZ() + 0.5, 0.9);
        } else if (home != null && getNavigation().isDone() && level().getNearestPlayer(this, 8) == null) {
            setYRot(Mth.approachDegrees(getYRot(), homeYaw, 6));
            yBodyRot = getYRot();
            yHeadRot = getYRot();
        }
    }

    private void fightTick(ServerLevel sl) {
        ServerPlayer p = examinee == null ? null : sl.getServer().getPlayerList().getPlayer(examinee);
        if (p == null || !p.isAlive() || p.level() != level() || exam == null
                || (home != null && p.blockPosition().distSqr(home) > 48 * 48)) {
            if (p != null) Exams.finish(p, this, false);
            else end(false);
            return;
        }
        setTarget(p);
        getLookControl().setLookAt(p, 40, 40);
        double dist = distanceTo(p);
        if (actionT >= 0) {
            actionTick(sl, p, ++actionT);
            return;
        }
        if (modeTicks < 24) return; // the opening bow
        if (moveCd > 0) moveCd--;
        List<String> moves = exam.moves();
        String pick = null;
        if (moveCd <= 0) {
            if (moves.contains("flash") && dist > 3 && random.nextFloat() < 0.35f) pick = "flash";
            else if (moves.contains("stomp") && dist < 4.5 && random.nextFloat() < 0.45f) pick = "stomp";
            else if (moves.contains("talisman") && dist > 4 && dist < 16 && random.nextFloat() < 0.6f) pick = "talisman";
            else if (moves.contains("dash") && dist > 6) pick = "dash";
        }
        if (pick == null && dist < 2.9) pick = "strike";
        if (pick != null) {
            move = pick;
            actionT = 0;
            moveAim = p.position().subtract(position()).multiply(1, 0, 1).normalize();
            getNavigation().stop();
            setYRot((float) Math.toDegrees(Math.atan2(-moveAim.x, moveAim.z)));
            yBodyRot = getYRot();
            play(switch (pick) {
                case "strike" -> "strike";
                case "dash" -> "dash";
                case "talisman" -> "talisman";
                case "stomp" -> "stomp";
                default -> "flash";
            });
            actionTick(sl, p, 0);
        } else {
            getNavigation().moveTo(p, 1.15);
        }
    }

    private float dmg(float mult) {
        return exam == null ? 4 : exam.damage() * mult;
    }

    private void sound(SoundEvent s, float pitch) {
        level().playSound(null, getX(), getY(), getZ(), s, SoundSource.HOSTILE, 1f, pitch);
    }

    /** Move timelines (ticks from the start of the clip; contact frames match the examiner's clips). */
    private void actionTick(ServerLevel sl, ServerPlayer p, int t) {
        switch (move) {
            case "strike" -> {
                // three-hit palm combo: contacts at 5, 12, 20; ends 30
                if (t == 5 || t == 12 || t == 20) {
                    Vec3 dir = Vec3.directionFromRotation(0, getYRot());
                    if (distanceTo(p) < 3.3 && dir.dot(p.position().subtract(position()).normalize()) > 0.2) {
                        Hit.strike(this, null, p, dmg(t == 20 ? 1.4f : 0.8f), List.of(Hit.MELEE));
                        Fx.knock(p, dir, t == 20 ? 0.9 : 0.25);
                        sound(HubReg.EXAMINER_STRIKE.get(), t == 20 ? 0.8f : 1.1f);
                        fx(sl, "hub_palm", position().add(dir.scale(1.0)).add(0, 1.3, 0), dir, 1f, 9, t == 20 ? 1 : 0);
                    } else {
                        sound(net.minecraft.sounds.SoundEvents.PLAYER_ATTACK_SWEEP, 1.4f);
                    }
                    setDeltaMovement(dir.scale(0.22));
                }
                if (t >= 30) done(18);
            }
            case "dash" -> {
                // a low burst of speed that stops just short of the target, an after-image streak behind it
                if (t == 4) {
                    Vec3 to = p.position().subtract(position());
                    double len = Math.max(0, to.horizontalDistance() - 1.8);
                    Vec3 dir = to.multiply(1, 0, 1).normalize();
                    Vec3 dest = Fx.surface(level(), position().add(dir.scale(Math.min(len, 12))).add(0, 1.5, 0));
                    fx(sl, "hub_dash", position(), dir, (float) Math.min(len, 12), 14, 0);
                    Fx.teleport(this, dest);
                    sound(net.minecraft.sounds.SoundEvents.PLAYER_ATTACK_SWEEP, 0.6f);
                }
                if (t >= 12) {
                    actionT = -1;
                    moveCd = 4;
                    if (distanceTo(p) < 3) { move = "strike"; actionT = 0; play("strike"); }
                }
            }
            case "talisman" -> {
                // three paper talismans thrown in a fan at contact 9; each roots what it touches
                if (t == 9) {
                    sound(HubReg.TALISMAN.get(), 1f);
                    Vec3 eye = position().add(0, 1.45, 0);
                    for (int i = -1; i <= 1; i++) {
                        Vec3 aim = p.position().add(0, 1.0, 0).subtract(eye).normalize().yRot(i * 0.16f);
                        SpellFx f = fx(sl, "hub_talisman", eye.add(aim.scale(0.6)), aim, 0.5f, 26, i + 1);
                        f.setDeltaMovement(aim.scale(0.75));
                    }
                }
                if (t >= 12 && t <= 30 && (t & 1) == 0) {
                    for (SpellFx f : sl.getEntitiesOfClass(SpellFx.class, getBoundingBox().inflate(24), e -> "hub_talisman".equals(e.kind()) && e.ownerId() == getId())) {
                        if (f.getBoundingBox().inflate(0.6).intersects(p.getBoundingBox())) {
                            Hit.strike(this, null, p, dmg(0.5f), List.of(Hit.PROJECTILE));
                            Fx.root(p, 30);
                            fx(sl, "hub_bind", p.position(), Vec3.directionFromRotation(0, p.getYRot()), 1f, 30, 0).setFollow(p);
                            f.discard();
                        }
                    }
                }
                if (t >= 30) done(24);
            }
            case "stomp" -> {
                // a cursed-energy stomp: the ring runs out over the ground at contact 11
                if (t == 11) {
                    sound(HubReg.EXAMINER_STOMP.get(), 1f);
                    fx(sl, "hub_shock", position(), Vec3.directionFromRotation(0, getYRot()), 4.5f, 22, 0);
                    for (LivingEntity e : Fx.around(level(), position(), 4.5, this)) {
                        if (!(e instanceof Player) || !e.getUUID().equals(examinee)) continue;
                        if (!e.onGround()) continue;
                        Hit.strike(this, null, e, dmg(1.2f), List.of());
                        e.setDeltaMovement(e.getDeltaMovement().add(0, 0.55, 0));
                    }
                }
                if (t >= 28) done(36);
            }
            case "flash" -> {
                // vanishes and reappears behind the target, then strikes
                if (t == 3) {
                    Vec3 back = Vec3.directionFromRotation(0, p.getYRot()).scale(-1.6);
                    Vec3 dest = Fx.surface(level(), p.position().add(back).add(0, 1.5, 0));
                    fx(sl, "hub_flash", position(), Vec3.directionFromRotation(0, getYRot()), 1f, 10, 0);
                    Fx.teleport(this, dest);
                    fx(sl, "hub_flash", dest, Vec3.directionFromRotation(0, getYRot()), 1f, 10, 1);
                    sound(net.minecraft.sounds.SoundEvents.ENDERMAN_TELEPORT, 1.6f);
                }
                if (t >= 6) {
                    move = "strike";
                    actionT = 0;
                    play("strike");
                }
            }
            default -> done(10);
        }
    }

    private void done(int cd) {
        actionT = -1;
        moveCd = exam == null ? cd : Math.max(cd, exam.moveCdT() / 2 + random.nextInt(Math.max(1, exam.moveCdT())));
    }

    private SpellFx fx(ServerLevel sl, String kind, Vec3 at, Vec3 dir, float size, int life, int style) {
        SpellFx f = SpellFx.create(sl, kind, "", at);
        f.setDir(dir).setSize(size).setLife(life).setStyle(style).setOwner(this);
        sl.addFreshEntity(f);
        return f;
    }

    // ---------------------------------------------------------------- save

    @Override
    public void addAdditionalSaveData(CompoundTag t) {
        super.addAdditionalSaveData(t);
        if (home != null) t.putLong("Home", home.asLong());
        t.putFloat("HomeYaw", homeYaw);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag t) {
        super.readAdditionalSaveData(t);
        if (t.contains("Home")) home = BlockPos.of(t.getLong("Home"));
        homeYaw = t.getFloat("HomeYaw");
        setMode(IDLE); // an exam never survives a reload
    }

    // ---------------------------------------------------------------- animation

    private static final RawAnimation IDLE_A = RawAnimation.begin().thenLoop("idle"), WALK = RawAnimation.begin().thenLoop("walk"),
            RUN = RawAnimation.begin().thenLoop("run"), GUARD = RawAnimation.begin().thenLoop("guard"),
            KNEEL = RawAnimation.begin().thenPlayAndHold("yield");

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar c) {
        c.add(new AnimationController<>(this, "base", 4, this::base));
        c.add(new AnimationController<>(this, "action", 2, this::action));
    }

    private PlayState base(AnimationState<ExaminerEntity> st) {
        if (mode() == YIELDED) return st.setAndContinue(KNEEL);
        if (st.isMoving()) {
            double dx = getX() - xo, dz = getZ() - zo;
            return st.setAndContinue(dx * dx + dz * dz > 0.03 ? RUN : WALK);
        }
        return st.setAndContinue(mode() == FIGHT ? GUARD : IDLE_A);
    }

    private PlayState action(AnimationState<ExaminerEntity> st) {
        String clip = entityData.get(ACTION);
        int seq = entityData.get(ACTION_SEQ);
        if (clip.isEmpty() || mode() == YIELDED) return PlayState.STOP;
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
}
