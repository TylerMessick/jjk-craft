package com.tylermessick.jjkcraft.entity.tenshadows;

import com.tylermessick.jjkcraft.combat.EpicFightBridge;
import com.tylermessick.jjkcraft.combat.Freeze;
import com.tylermessick.jjkcraft.anim.JjkAnimations;
import com.tylermessick.jjkcraft.entity.SpellFx;
import com.tylermessick.jjkcraft.move.Fx;
import com.tylermessick.jjkcraft.move.Moves;
import com.tylermessick.jjkcraft.move.Owned;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.animation.RawAnimation;

/**
 * Nue, the winged owl shikigami. Tap: rises from the shadow, climbs above its summoner and dives on the target
 * wrapped in lightning (10 HP and a 20 t stun on contact), then pulls up and circles, diving again at whatever its
 * summoner fights. Hold: climbs over the summoner, takes them by the shoulders and carries them for carry_t ticks;
 * the rider steers with their look and forward/back keys, and the flight ends safely (slow falling) on time or on sneak.
 */
public class Nue extends Shikigami {
    public static final int DIVE = 1;
    public static final int M_TAKEOFF = 0, M_HOVER = 1, M_DIVE = 2, M_PULLUP = 3, M_APPROACH = 4, M_CARRY = 5, M_LAND = 6;
    private static final EntityDataAccessor<Byte> MODE = SynchedEntityData.defineId(Nue.class, EntityDataSerializers.BYTE);
    private static final RawAnimation FLY = RawAnimation.begin().thenLoop("fly");
    private static final RawAnimation CARRY = RawAnimation.begin().thenLoop("carry");
    private static final RawAnimation DIVE_ANIM = RawAnimation.begin().thenPlayAndHold("dive");

    private boolean carryCast;
    private float diveDamage = 10;
    private int stunT = 20, carryT = 300, rediveT = 100;
    private float carrySpeed = 0.72f;
    private int modeT, carryLeft, rediveCd;
    private float circle;
    @Nullable private LivingEntity diveTarget;
    @Nullable private SpellFx arcs;

    public Nue(EntityType<? extends Nue> type, Level level) {
        super(type, level);
        emergeTicks = 13;
        dispelTicks = 23;
        shikiId = "nue";
        setNoGravity(true);
    }

    public static AttributeSupplier.Builder attributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 40).add(Attributes.MOVEMENT_SPEED, 0.3)
                .add(Attributes.FLYING_SPEED, 0.6).add(Attributes.FOLLOW_RANGE, 40).add(Attributes.KNOCKBACK_RESISTANCE, 0.5);
    }

    public void configure(boolean carry, float diveDamage, int stunT, int carryT, int rediveT, float carrySpeed) {
        this.carryCast = carry;
        this.diveDamage = diveDamage;
        this.stunT = stunT;
        this.carryT = carryT;
        this.rediveT = rediveT;
        this.carrySpeed = carrySpeed;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(MODE, (byte) M_TAKEOFF);
    }

    public int mode() { return entityData.get(MODE); }
    public boolean diving() { return mode() == M_DIVE; }
    public boolean carrying() { return mode() == M_CARRY; }

    private void mode(int m) {
        entityData.set(MODE, (byte) m);
        modeT = 0;
    }

    @Override
    protected int summonAnimTicks() { return 22; }

    @Override
    protected void onActive() {
        mode(carryCast ? M_APPROACH : M_TAKEOFF);
        if (level() instanceof ServerLevel sl) {
            arcs = SpellFx.create(sl, "nue_arc", "ten_shadows", position());
            arcs.setFollow(this).setLife(0).setSize(1.3f).setStyle(getId());
            arcs.setOwner(owner());
            sl.addFreshEntity(arcs);
            if (ownerUuid != null) Owned.add(ownerUuid, arcs);
        }
        if (move != null) Moves.play(this, move.sounds().travel(), 0.8f, 1.0f);
    }

    @Override
    protected void onDispel() {
        if (arcs != null) arcs.discard();
        if (carrying()) endCarry();
    }

    // ---------------------------------------------------------------- server flight

    @Override
    protected void activeTick() {
        modeT++;
        if (rediveCd > 0) rediveCd--;
        LivingEntity o = owner();
        if (o == null) return;
        switch (mode()) {
            case M_TAKEOFF -> {
                Vec3 to = hoverPoint(o);
                steer(to, 0.45, 0.25);
                if (modeT > 10 || position().distanceTo(to) < 1.0) {
                    LivingEntity t = pickTarget(20);
                    if (t != null) startDive(t);
                    else mode(M_HOVER);
                }
            }
            case M_HOVER -> {
                circle += 0.07f;
                steer(hoverPoint(o), 0.38, 0.12);
                if (rediveCd == 0 && modeT % 5 == 0) {
                    LivingEntity t = pickTarget(16);
                    if (t != null) startDive(t);
                }
            }
            case M_DIVE -> diveTick();
            case M_PULLUP -> {
                Vec3 up = getDeltaMovement().multiply(0.82, 1, 0.82).add(0, 0.14, 0);
                setDeltaMovement(up.y > 0.7 ? new Vec3(up.x, 0.7, up.z) : up);
                faceVelocity();
                if (modeT > 14) mode(M_HOVER);
            }
            case M_APPROACH -> {
                Vec3 to = o.position().add(0, o.getBbHeight() + HANG, 0);
                steer(to, 0.5, 0.35);
                faceTowards(position().add(Vec3.directionFromRotation(0, o.getYRot())));
                if (position().distanceTo(to) < 0.5 || modeT > 24) {
                    if (o.startRiding(this, true)) {
                        mode(M_CARRY);
                        carryLeft = carryT;
                        setDeltaMovement(new Vec3(0, 0.35, 0));
                        if (move != null) Moves.play(this, move.sounds().impact(), 0.7f, 1.4f);
                    } else {
                        mode(M_LAND);
                    }
                }
            }
            case M_CARRY -> {
                // the hanging loop starts a moment after the ride (Epic Fight switches the rider's motion to SIT on its
                // first riding tick and would replace a clip started with it), then is renewed once per 40-tick cycle
                if (modeT % 40 == 3) JjkAnimations.play(o, "nue_hang");
                if (getControllingPassenger() == null) {
                    endCarry();
                } else if (--carryLeft <= 0) {
                    ejectPassengers();
                    endCarry();
                } else if (carryLeft % 20 == 0 && move != null) {
                    Moves.play(this, move.sounds().travel(), 0.35f, 1.2f);
                }
            }
            case M_LAND -> {
                Vec3 g = Fx.surface(level(), position().add(0, 0.5, 0));
                if (position().y - g.y > 0.25) {
                    steer(new Vec3(getX(), g.y, getZ()), 0.35, 0.2);
                } else {
                    setDeltaMovement(Vec3.ZERO);
                    dispel();
                }
                if (modeT > 80) dispel();
            }
            default -> {}
        }
    }

    @Override
    protected void lifeEnded() {
        // out of time in the air: come down first, then sink
        if (carrying()) ejectPassengers();
        clearAction();
        if (mode() != M_LAND) mode(M_LAND);
    }

    private Vec3 hoverPoint(LivingEntity o) {
        double r = 3.2;
        return o.position().add(Math.cos(circle) * r, 5.0 + Math.sin(circle * 2.3) * 0.4, Math.sin(circle) * r);
    }

    /** Accelerates toward {@code to} at up to {@code max} blocks per tick. */
    private void steer(Vec3 to, double max, double accel) {
        Vec3 d = to.subtract(position());
        double len = d.length();
        Vec3 want = len < 1e-3 ? Vec3.ZERO : d.scale(Math.min(max, len * 0.35) / len);
        Vec3 v = getDeltaMovement();
        setDeltaMovement(v.add(want.subtract(v).scale(accel * 2)));
        faceVelocity();
    }

    private void faceVelocity() {
        Vec3 v = getDeltaMovement();
        if (v.horizontalDistanceSqr() > 0.002) {
            float yaw = (float) (Mth.atan2(v.z, v.x) * Mth.RAD_TO_DEG) - 90f;
            float cur = getYRot();
            float ny = cur + Mth.clamp(Mth.wrapDegrees(yaw - cur), -18f, 18f);
            setYRot(ny);
            yBodyRot = ny;
            yHeadRot = ny;
        }
    }

    private void startDive(LivingEntity t) {
        diveTarget = t;
        setTarget(t);
        mode(M_DIVE);
        action(DIVE);
        if (move != null) Moves.play(this, move.sounds().travel(), 1.0f, 0.8f);
    }

    private void diveTick() {
        LivingEntity t = diveTarget;
        if (t == null || !validTarget(t) || modeT > 45) {
            clearAction();
            mode(M_PULLUP);
            rediveCd = rediveT / 2;
            return;
        }
        Vec3 aim = t.position().add(0, t.getBbHeight() * 0.6, 0);
        Vec3 me = position().add(0, getBbHeight() * 0.4, 0);
        Vec3 d = aim.subtract(me);
        // a short wind-up (the clip's rise and fold, 0.25 s), then the drop
        double speed = modeT < 5 ? 0.15 : Math.min(1.7, 0.55 + (modeT - 5) * 0.14);
        // the dive clip's big upstroke peaks at 0.18 s and the wings come down into the tuck: one heavy beat there
        if (modeT == 4) Moves.play(this, "minecraft:entity.phantom.flap", 1.0f, 0.65f);
        Vec3 v = d.normalize().scale(speed);
        if (modeT < 5) v = v.add(0, 0.12, 0);
        setDeltaMovement(v);
        faceTowards(aim);
        double gap = Math.sqrt(t.getBoundingBox().distanceToSqr(me));
        if (modeT >= 5 && gap < 1.0 + speed) {
            float dealt = strike(t, diveDamage);
            long now = level().getGameTime();
            if (dealt > 0) {
                Freeze.hold(t, now + stunT, Freeze.Kind.STAGGER);
                EpicFightBridge.stagger(t, stunT / 20f);
            }
            Fx.knock(t, Fx.flat(d), 0.4);
            spawnStrike(t, d);
            if (move != null) {
                Moves.play(t, move.sounds().impact(), 1.2f, 1.0f);
                Moves.play(t, "minecraft:entity.lightning_bolt.impact", 0.5f, 1.6f);
            }
            clearAction();
            setDeltaMovement(Fx.flat(d).scale(0.5).add(0, 0.55, 0));
            mode(M_PULLUP);
            rediveCd = rediveT;
        }
    }

    private void spawnStrike(LivingEntity t, Vec3 dir) {
        if (!(level() instanceof ServerLevel sl)) return;
        Vec3 at = Fx.surface(sl, t.position().add(0, 0.5, 0));
        SpellFx fx = SpellFx.create(sl, "nue_strike", "ten_shadows", at);
        fx.setSize(1.2f + t.getBbWidth()).setLife(12).setStyle(getId() * 7 + tickCount).setLen(t.getBbHeight());
        fx.setDir(Fx.flat(dir));
        fx.setTarget(position().add(0, getBbHeight() * 0.5, 0));
        fx.setOwner(owner());
        sl.addFreshEntity(fx);
        if (ownerUuid != null) Owned.add(ownerUuid, fx);
    }

    // ---------------------------------------------------------------- carrying (client-controlled while ridden)

    private void endCarry() {
        LivingEntity o = owner();
        if (o != null) {
            JjkAnimations.stop(o, "nue_hang");
            o.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 80, 0, false, false, true));
            o.resetFallDistance();
        }
        if (mode() == M_CARRY) mode(M_LAND);
    }

    @Override
    protected void removePassenger(Entity p) {
        super.removePassenger(p);
        if (!level().isClientSide && mode() == M_CARRY) endCarry();
    }

    @Override
    protected boolean canAddPassenger(Entity e) {
        return getPassengers().isEmpty() && ownerUuid != null && ownerUuid.equals(e.getUUID());
    }

    /** While carrying, the rider's eyes sit inside the Nue's box: don't let the rider's crosshair pick its own ride. */
    @Override
    public boolean isPickable() {
        return !isVehicle() && super.isPickable();
    }

    @Override
    @Nullable
    public LivingEntity getControllingPassenger() {
        return getFirstPassenger() instanceof Player p && mode() == M_CARRY ? p : null;
    }

    @Override
    protected void positionRider(Entity passenger, MoveFunction f) {
        if (!hasPassenger(passenger)) return;
        // hanging from the talons (nue_hang pose: hands up over the head, so the head sits HANG under the feet)
        f.accept(passenger, getX(), getY() - passenger.getBbHeight() - HANG, getZ());
    }

    /** Gap from the rider's head to the Nue's feet: the raised hands (nue_hang) close it at the talons. */
    private static final double HANG = 0.14;

    @Override
    public void remove(RemovalReason reason) {
        // discarded mid-carry (technique change, logout): never leave the rider in the hanging loop
        if (!level().isClientSide && mode() == M_CARRY && owner() instanceof LivingEntity o) JjkAnimations.stop(o, "nue_hang");
        super.remove(reason);
    }

    @Override
    public boolean shouldRiderSit() { return false; }

    @Override
    protected void tickRidden(Player p, Vec3 input) {
        super.tickRidden(p, input);
        setYRot(p.getYRot());
        yRotO = getYRot();
        yBodyRot = getYRot();
        yHeadRot = getYRot();
    }

    @Override
    protected Vec3 getRiddenInput(Player p, Vec3 in) {
        return new Vec3(p.xxa, 0, p.zza);
    }

    @Override
    public void travel(Vec3 in) {
        if (getControllingPassenger() instanceof Player p) {
            Vec3 look = p.getLookAngle();
            Vec3 right = new Vec3(-look.z, 0, look.x).normalize();
            double fwd = in.z, side = in.x;
            Vec3 want = look.scale(fwd > 0 ? carrySpeed : fwd < 0 ? -carrySpeed * 0.35 : 0.0).add(right.scale(-side * carrySpeed * 0.5));
            // keep the rider clear of the ground: the Nue holds at least 2.3 blocks above whatever is under it
            var hit = level().clip(new ClipContext(position(), position().add(0, -2.7, 0),
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, this));
            if (hit.getType() != HitResult.Type.MISS) want = new Vec3(want.x, Math.max(want.y, 0.22), want.z);
            if (fwd == 0 && side == 0) want = want.add(0, Math.sin(tickCount * 0.25) * 0.02, 0);
            Vec3 v = getDeltaMovement();
            v = v.add(want.subtract(v).scale(0.16));
            setDeltaMovement(v);
            move(MoverType.SELF, v);
            calculateEntityAnimation(true);
            return;
        }
        // server-steered flight: velocity is set by the AI each tick, no gravity, no ground friction
        move(MoverType.SELF, getDeltaMovement());
        calculateEntityAnimation(true);
    }

    @Override
    protected float tickHeadTurn(float yRot, float amount) {
        return amount; // the body follows the flight direction set by the AI, not the walk heading
    }

    @Override
    protected void checkFallDamage(double y, boolean onGround, net.minecraft.world.level.block.state.BlockState s, net.minecraft.core.BlockPos p) {}

    // ---------------------------------------------------------------- animation

    @Override
    protected RawAnimation moveAnim(AnimationState<Shikigami> st) {
        if (carrying()) return CARRY;
        if (mode() == M_TAKEOFF && stateTicks() < 3) return IDLE;
        return onGround() && getDeltaMovement().lengthSqr() < 0.01 ? IDLE : FLY;
    }

    @Override
    @Nullable
    protected RawAnimation actionAnim(int id) {
        return id == DIVE ? DIVE_ANIM : null;
    }

    @Override
    public float poolRadius() { return 1.9f; }
}
