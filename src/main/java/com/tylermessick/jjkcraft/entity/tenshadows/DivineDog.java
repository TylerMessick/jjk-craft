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
 * black right of the line from the summoner, as the pair works in the show), then lunges and bites; the bite lands
 * when the jaw shuts in the "bite" clip (0.30 s). Totality is the same wolf at Totality's size and strength.
 */
public class DivineDog extends Shikigami {
    public static final int WHITE = 0, BLACK = 1, TOTALITY = 2;
    public static final int BITE = 1;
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

    @Override
    protected int summonAnimTicks() { return totality() ? 43 : 37; }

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
        if (gap < reach() && biteCd == 0) {
            startBite(t);
            return;
        }
        LivingEntity o = owner();
        Vec3 from = o != null ? o.position() : position();
        Vec3 d = Fx.flat(t.position().subtract(from));
        Vec3 perp = new Vec3(-d.z, 0, d.x);
        double flankDist = (t.getBbWidth() / 2 + getBbWidth() / 2 + 0.6);
        Vec3 flank = t.position().add(perp.scale(side() * flankDist)).add(d.scale(side() == 0 ? -flankDist : -0.2));
        double toFlank = position().distanceTo(flank);
        if (gap > 5 || toFlank > 1.2) {
            getNavigation().moveTo(flank.x, flank.y, flank.z, gap > 4 ? 1.55 : 1.15);
        } else {
            getNavigation().moveTo(t, 1.1);
        }
        getLookControl().setLookAt(t, 40, 30);
    }

    private void startBite(LivingEntity t) {
        biteTarget = t;
        biteT = 0;
        getNavigation().stop();
        faceTowards(t.position());
        action(BITE);
        Vec3 d = t.position().subtract(position());
        Vec3 f = Fx.flat(d);
        setDeltaMovement(getDeltaMovement().add(f.scale(totality() ? 0.42 : 0.5)).add(0, 0.18, 0));
        hurtMarked = true;
        if (move != null) Moves.play(this, move.sounds().travel(), 0.7f, totality() ? 0.75f : 1.1f);
    }

    private void biteTick() {
        biteT++;
        LivingEntity t = biteTarget;
        if (t != null && t.isAlive() && biteT <= 6) faceTowards(t.position());
        if (biteT == 6 && t != null && t.isAlive()) {
            double gap = distanceTo(t) - (t.getBbWidth() + getBbWidth()) / 2;
            if (gap < reach() + 1.0 && validTarget(t)) {
                float dealt = strike(t, biteDamage);
                Vec3 dir = Fx.flat(t.position().subtract(position()));
                Fx.knock(t, dir, totality() ? 0.7 : 0.35);
                spawnBite(t, dir);
                if (dealt > 0 && move != null) Moves.play(t, move.sounds().impact(), 0.9f, totality() ? 0.7f : 1.0f);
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
        Vec3 at = t.position().add(0, t.getBbHeight() * 0.55, 0).subtract(dir.scale(t.getBbWidth() * 0.5));
        SpellFx fx = SpellFx.create(sl, "dog_bite", "ten_shadows", at);
        fx.setSize(totality() ? 1.4f : 0.95f).setLife(10).setStyle(variant());
        fx.setDir(dir);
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
