package com.tylermessick.jjkcraft.entity.tenshadows;

import com.tylermessick.jjkcraft.entity.SpellFx;
import com.tylermessick.jjkcraft.move.Fx;
import com.tylermessick.jjkcraft.move.Moves;
import com.tylermessick.jjkcraft.move.Owned;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;
import software.bernie.geckolib.animation.RawAnimation;

/**
 * Toad. Rises beside its summoner already facing the target, shoots its tongue (the tongue_1..8 chain is stretched by
 * the renderer to the real distance and aimed at the target), and either reels the target in to the summoner and holds
 * it bound, or (summoner sneaking) binds it where it stands. A missed lash snaps back. The toad sinks when done.
 */
public class Toad extends Shikigami {
    public static final int TONGUE = 1;
    private static final EntityDataAccessor<Vector3f> TONGUE_END = SynchedEntityData.defineId(Toad.class, EntityDataSerializers.VECTOR3);
    private static final EntityDataAccessor<Float> TONGUE_EXT = SynchedEntityData.defineId(Toad.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> TONGUE_TARGET = SynchedEntityData.defineId(Toad.class, EntityDataSerializers.INT);
    private static final RawAnimation TONGUE_ANIM = RawAnimation.begin().thenPlayAndHold("tongue");

    /** Ticks: lash out, reel in, snap back. */
    public static final int OUT_T = 5, REEL_T = 10, BACK_T = 5;

    @Nullable private LivingEntity grab;
    private Vec3 whiff = Vec3.ZERO;
    private boolean pull = true, grabbed;
    private int bindT = 40, bindLeft, t, backFrom = -1;
    private float pullStrength = 1.2f;
    private Vec3 holdPoint = Vec3.ZERO;

    public Toad(EntityType<? extends Toad> type, Level level) {
        super(type, level);
        emergeTicks = 13;
        dispelTicks = 20;
        shikiId = "toad";
    }

    public static AttributeSupplier.Builder attributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 24).add(Attributes.MOVEMENT_SPEED, 0.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(TONGUE_END, new Vector3f());
        b.define(TONGUE_EXT, 0f);
        b.define(TONGUE_TARGET, -1);
    }

    /** @param target what to grab (null: lash at {@code whiff} and miss) */
    public void configure(@Nullable LivingEntity target, Vec3 whiff, boolean pull, int bindT, float pullStrength, Vec3 holdPoint) {
        this.grab = target;
        this.whiff = whiff;
        this.pull = pull;
        this.bindT = bindT;
        this.pullStrength = pullStrength;
        this.holdPoint = holdPoint;
        entityData.set(TONGUE_END, (target != null ? center(target) : whiff).toVector3f());
        entityData.set(TONGUE_TARGET, target != null ? target.getId() : -1);
    }

    /** Client: tongue extension last tick and this tick, for smooth frames. */
    public float clientExtO, clientExt;

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) {
            clientExtO = clientExt;
            clientExt = tongueExt();
        }
    }

    public Vec3 tongueEnd() { return new Vec3(entityData.get(TONGUE_END)); }
    public float tongueExt() { return entityData.get(TONGUE_EXT); }
    public int tongueTarget() { return entityData.get(TONGUE_TARGET); }

    /** Where the tongue leaves the mouth (model point 0, 8, -15 px turned by the body yaw). */
    public Vec3 mouth(float yawDeg) {
        Vec3 f = Vec3.directionFromRotation(0, yawDeg);
        return position().add(f.scale(15 / 16.0)).add(0, 8 / 16.0, 0);
    }

    private static Vec3 center(LivingEntity e) {
        return e.position().add(0, e.getBbHeight() * 0.55, 0);
    }

    @Override
    protected int summonAnimTicks() { return 13; }

    @Override
    protected void onActive() {
        action(TONGUE);
        t = 0;
    }

    @Override
    protected void activeTick() {
        t++;
        LivingEntity g = grab;
        boolean alive = g != null && g.isAlive() && validTarget(g);
        Vec3 end = alive ? center(g) : whiff;
        faceTowards(end);
        entityData.set(TONGUE_END, end.toVector3f());
        // the jaw opens over the first 4 ticks of the clip, then the tongue lashes out
        int lash = t - 4;
        if (backFrom < 0) {
            if (lash < 0) {
                setExt(0);
            } else if (lash < OUT_T) {
                setExt((lash + 1) / (float) OUT_T);
                if (lash == 0 && move != null) Moves.play(this, move.sounds().travel(), 0.9f, 1.0f);
            } else if (!grabbed) {
                if (alive && mouth(getYRot()).distanceTo(end) < 16) {
                    grabbed = true;
                    if (move != null) Moves.play(g, move.sounds().impact(), 1.0f, 1.0f);
                    Fx.root(g, pull ? REEL_T + bindT : bindT);
                    bindLeft = bindT;
                    if (!pull) bind(g);
                } else {
                    backFrom = t;
                }
            } else if (alive) {
                if (pull && lash < OUT_T + REEL_T) {
                    reel(g, 1.0);
                    if (lash == OUT_T + REEL_T - 1) bind(g);
                } else if (bindLeft-- > 0) {
                    if (pull) reel(g, 0.35);
                } else {
                    backFrom = t;
                }
            } else {
                backFrom = t;
            }
        } else {
            int k = t - backFrom;
            setExt(Math.max(0f, 1f - k / (float) BACK_T));
            if (k == 1) clearAction();
            if (k >= BACK_T + 3) {
                setTongueTarget(-1);
                dispel();
            }
        }
    }

    private void setExt(float e) { entityData.set(TONGUE_EXT, Mth.clamp(e, 0f, 1f)); }
    private void setTongueTarget(int id) { entityData.set(TONGUE_TARGET, id); }

    /** Pulls the held target toward the hold point in front of the summoner. */
    private void reel(LivingEntity g, double k) {
        Vec3 to = holdPoint.add(0, 0.1, 0);
        Vec3 d = to.subtract(g.position());
        double len = d.length();
        if (len < 0.4) {
            g.setDeltaMovement(g.getDeltaMovement().scale(0.3));
        } else {
            double v = Math.min(len * 0.45, pullStrength) * k;
            g.setDeltaMovement(d.scale(v / len).add(0, len > 2 ? 0.08 : 0.0, 0));
        }
        g.hurtMarked = true;
        g.resetFallDistance();
    }

    private void bind(LivingEntity g) {
        if (!(level() instanceof ServerLevel sl)) return;
        SpellFx fx = SpellFx.create(sl, "toad_bind", "ten_shadows", g.position());
        fx.setFollow(g).setLife(bindT + 6).setSize(g.getBbWidth()).setLen(g.getBbHeight()).setStyle(getId());
        fx.setOwner(owner());
        sl.addFreshEntity(fx);
        if (ownerUuid != null) Owned.add(ownerUuid, fx);
        if (move != null) Moves.play(g, move.sounds().impact(), 0.8f, 0.7f);
    }

    @Override
    protected void onDispel() {
        setExt(0);
    }

    @Override
    @Nullable
    protected RawAnimation actionAnim(int id) {
        return id == TONGUE ? TONGUE_ANIM : null;
    }

    @Override
    public boolean isPushable() { return false; }

    @Override
    public float poolRadius() { return 1.9f; }
}
