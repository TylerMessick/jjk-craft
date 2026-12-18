package com.tylermessick.jjkcraft.entity.tenshadows;

import com.tylermessick.jjkcraft.entity.SpellFx;
import com.tylermessick.jjkcraft.move.Fx;
import com.tylermessick.jjkcraft.move.Moves;
import com.tylermessick.jjkcraft.move.Owned;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animation.RawAnimation;

/**
 * Divine Dogs (white and black) and Divine Dog: Totality. Each dog runs to its own side of the target (white left,
 * black right of the line from the summoner, as the pair works in the show), stops a lunge away and springs in: the
 * body is driven across the gap (root motion over server ticks 2 to 4, so with the client's 2 to 3 tick position lag it
 * arrives as the "bite" clip's jaw shuts at 0.30 s = tick 6), the snap sounds and the bite lands on tick 6. The bite
 * mark (dog_bite) follows the bitten body. Totality is the same wolf at Totality's size and strength.
 */
public class DivineDog extends Shikigami {
    public static final int WHITE = 0, BLACK = 1, TOTALITY = 2;
    public static final int BITE = 1;
    /** Life of the bite mark (dog_bite): long enough to read as a hit, not a flicker. */
    public static final int BITE_LIFE = 18;
    private static final EntityDataAccessor<Integer> VARIANT = net.minecraft.network.syncher.SynchedEntityData.defineId(DivineDog.class, EntityDataSerializers.INT);
    private static final RawAnimation BITE_ANIM = RawAnimation.begin().thenPlayAndHold("bite");

    private float biteDamage = 5;
    private int biteCd;
    private int biteT = -1;
    @Nullable private LivingEntity biteTarget;

    public DivineDog(EntityType<? extends DivineDog> type, Level level) {
        super(type, level);
        emergeTicks = 14;
        dispelTicks = 22;
    }

    public static AttributeSupplier.Builder attributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 30).add(Attributes.MOVEMENT_SPEED, 0.34)
                .add(Attributes.FOLLOW_RANGE, 32).add(Attributes.ATTACK_DAMAGE, 5).add(Attributes.STEP_HEIGHT, 1.1)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.3);
    }

    public static AttributeSupplier.Builder totalityAttributes() {
        return attributes().add(Attributes.MAX_HEALTH, 80).add(Attributes.MOVEMENT_SPEED, 0.36)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.7).add(Attributes.STEP_HEIGHT, 1.6);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(VARIANT, WHITE);
    }

    public void setVariant(int v) {
        entityData.set(VARIANT, v);
        shikiId = switch (v) {
            case BLACK -> "divine_dog_black";
            case TOTALITY -> "divine_dog_totality";
            default -> "divine_dog_white";
        };
        if (v == TOTALITY) { emergeTicks = 17; dispelTicks = 26; }
    }

    public int variant() { return entityData.get(VARIANT); }
    public boolean totality() { return variant() == TOTALITY; }
    public String shikiId() { return shikiId; }

    public void setBiteDamage(float d) { this.biteDamage = d; }

    /** White flanks left, black right; Totality comes straight on. */
    private int side() {
        return switch (variant()) { case WHITE -> -1; case BLACK -> 1; default -> 0; };
    }

    private double reach() { return totality() ? 1.9 : 1.2; }

    /** How far out it stops on its flank before springing in (gap to the target's box). */
    private double lungeGap() { return totality() ? 2.1 : 1.7; }

    /** Tick the jaw shuts in the bite clip (0.30 s at the clip's speed; Totality's clip runs 1.18x slower). */
    private int shutTick() { return totality() ? 7 : 6; }

    @Override
    protected int summonAnimTicks() { return totality() ? 43 : 37; }

    // run clip: a 0.5 s gallop of about 2.2 blocks (Totality 0.59 s, 3.4 blocks); walk: 1 s, about 1.3 blocks
    @Override protected double strideRun() { return totality() ? 0.29 : 0.22; }
    @Override protected double strideWalk() { return totality() ? 0.09 : 0.065; }

    @Override
    protected void activeTick() {
        if (biteCd > 0) biteCd--;
        if (biteT >= 0) {
            biteTick();
            return;
        }
        LivingEntity t = pickTarget(14);
        setTarget(t);
        if (t == null) {
            followOwner(4.5, 1.0, side() == 0 ? 0 : side() * 1.3);
            return;
        }
        double gap = distanceTo(t) - (t.getBbWidth() + getBbWidth()) / 2;
        LivingEntity o = owner();
        Vec3 from = o != null ? o.position() : position();
        Vec3 d = Fx.flat(t.position().subtract(from));
        Vec3 perp = new Vec3(-d.z, 0, d.x);
        double flankDist = t.getBbWidth() / 2 + getBbWidth() / 2 + lungeGap();
        Vec3 flank = t.position().add(perp.scale(side() * flankDist)).add(d.scale(side() == 0 ? -flankDist : -0.35));
        double toFlank = Fx.flat(position().subtract(flank)).length();
        boolean level = Math.abs(t.getY() - getY()) < 1.2;
        if (biteCd == 0 && level && (gap < reach() || (gap < lungeGap() + 0.9 && toFlank < 1.3))) {
            startBite(t);
            return;
        }
        if (gap > 5 || toFlank > 0.6) {
            getNavigation().moveTo(flank.x, flank.y, flank.z, gap > 4 ? 1.55 : 1.15);
        } else {
            getNavigation().stop();
        }
        getLookControl().setLookAt(t, 40, 30);
    }

    private void startBite(LivingEntity t) {
        biteTarget = t;
        biteT = 0;
        getNavigation().stop();
        getMoveControl().setWantedPosition(getX(), getY(), getZ(), 0);
        faceTowards(t.position());
        action(BITE);
        setDeltaMovement(Vec3.ZERO.add(0, getDeltaMovement().y, 0));
        if (move != null) Moves.play(this, move.sounds().travel(), 0.7f, totality() ? 0.75f : 1.1f);
    }

    /** Where the lunge ends: just short of the target's box along the line to it. */
    private Vec3 contact(LivingEntity t) {
        Vec3 dir = Fx.flat(t.position().subtract(position()));
        double stop = (t.getBbWidth() + getBbWidth()) / 2 - 0.05;
        return t.position().subtract(dir.scale(stop));
    }

    private void biteTick() {
        biteT++;
        LivingEntity t = biteTarget;
        boolean live = t != null && t.isAlive();
        if (live && biteT <= shutTick()) faceTowards(t.position());
        // root motion: a hair back on tick 1 (the clip's antic), then across the gap on ticks 2-4 with a low hop
        if (live && biteT <= 5) {
            Vec3 dir = Fx.flat(t.position().subtract(position()));
            Vec3 left = contact(t).subtract(position());
            double dist = Math.max(0, left.x * dir.x + left.z * dir.z);
            double step = switch (biteT) {
                case 1 -> -0.06;
                case 2 -> dist * 0.42;
                case 3 -> dist * 0.62;
                case 4 -> dist;
                default -> 0.04;
            };
            double vy = biteT == 2 ? (totality() ? 0.2 : 0.24) : getDeltaMovement().y;
            setDeltaMovement(dir.x * step, vy, dir.z * step);
            hurtMarked = true;
        }
        if (biteT == shutTick()) {
            Moves.play(this, "minecraft:entity.evoker_fangs.attack", totality() ? 1.0f : 0.8f, totality() ? 0.75f : 1.25f);
            if (live) {
                double gap = distanceTo(t) - (t.getBbWidth() + getBbWidth()) / 2;
                if (gap < reach() + 0.6 && validTarget(t)) {
                    float dealt = strike(t, biteDamage);
                    Vec3 dir = Fx.flat(t.position().subtract(position()));
                    Fx.knock(t, dir, totality() ? 0.7 : 0.35);
                    spawnBite(t, dir);
                    if (dealt > 0 && move != null) Moves.play(t, move.sounds().impact(), 0.9f, totality() ? 0.7f : 1.0f);
                }
            }
        }
        if (biteT >= (totality() ? 21 : 18)) {
            clearAction();
            biteT = -1;
            biteTarget = null;
            biteCd = totality() ? 14 : 12;
        }
    }

    private void spawnBite(LivingEntity t, Vec3 dir) {
        if (!(level() instanceof ServerLevel sl)) return;
        SpellFx fx = SpellFx.create(sl, "dog_bite", "ten_shadows", t.position());
        fx.setSize(totality() ? 1.4f : 0.95f).setLife(BITE_LIFE).setStyle(variant());
        fx.setDir(dir);
        fx.setFollow(t);
        fx.setOwner(owner());
        sl.addFreshEntity(fx);
        if (ownerUuid != null) Owned.add(ownerUuid, fx);
    }

    @Override
    @Nullable
    protected RawAnimation actionAnim(int id) {
        return id == BITE ? BITE_ANIM : null;
    }

    @Override
    public float poolRadius() { return totality() ? 2.4f : 1.5f; }
}
