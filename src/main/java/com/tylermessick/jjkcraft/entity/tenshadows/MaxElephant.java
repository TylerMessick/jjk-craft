package com.tylermessick.jjkcraft.entity.tenshadows;

import com.tylermessick.jjkcraft.entity.SpellFx;
import com.tylermessick.jjkcraft.move.Fx;
import com.tylermessick.jjkcraft.move.Moves;
import com.tylermessick.jjkcraft.move.Owned;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animation.RawAnimation;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Max Elephant. Rises out of a wide pool in front of its summoner, rears and stamps (front feet land 0.62 s into the
 * "stomp" clip), then raises its trunk and lets the flood go ("spray", water from 0.8 s): a wave {@code width} blocks
 * wide rolls forward along the ground for {@code range} blocks, hitting everything in it once for {@code damage} and
 * washing it away. The water is drawn (flood_wave), never placed as blocks, so nothing is left behind.
 */
public class MaxElephant extends Shikigami {
    public static final int STOMP = 1, SPRAY = 2;
    private static final RawAnimation STOMP_ANIM = RawAnimation.begin().thenPlayAndHold("stomp");
    private static final RawAnimation SPRAY_ANIM = RawAnimation.begin().thenPlayAndHold("spray");

    /** Script ticks after the rise. */
    /** Beats in ticks of the active phase, on the clips' keyframes: the stomp clip's front feet land at 0.64 s (13 t
     *  after it starts), the spray clip's trunk sweeps up from 0.35 s (7 t) and the water leaves it at 0.8 s (16 t). */
    public static final int T_STOMP = 2, T_LAND = T_STOMP + 13, T_SPRAY = 22, T_SWEEP = T_SPRAY + 7, T_WATER = T_SPRAY + 16;

    private float damage = 8, width = 6, range = 12, knockback = 1.5f;
    private int travelT = 22;
    private int t;
    private Vec3 dir = new Vec3(0, 0, 1);
    @Nullable private List<Vec3> path;
    private final Set<UUID> hit = new HashSet<>();
    private double lastFront;

    public MaxElephant(EntityType<? extends MaxElephant> type, Level level) {
        super(type, level);
        emergeTicks = 18;
        dispelTicks = 26;
        shikiId = "max_elephant";
    }

    public static AttributeSupplier.Builder attributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 120).add(Attributes.MOVEMENT_SPEED, 0.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0).add(Attributes.ARMOR, 8);
    }

    public void configure(Vec3 flatDir, float damage, float width, float range, float knockback, int travelT) {
        this.dir = Fx.flat(flatDir);
        this.damage = damage;
        this.width = width;
        this.range = range;
        this.knockback = knockback;
        this.travelT = Math.max(4, travelT);
    }

    @Override
    protected int summonAnimTicks() { return 20; }

    @Override
    protected void activeTick() {
        t++;
        faceTowards(position().add(dir));
        getNavigation().stop();
        if (t == T_STOMP) action(STOMP);
        if (t == T_LAND) stompLand();
        if (t == T_SPRAY) action(SPRAY);
        if (t == T_SWEEP && move != null) Moves.play(this, move.sounds().travel(), 1.0f, 0.7f);
        if (t == T_WATER) startWave();
        if (t > T_WATER && path != null) waveTick(t - T_WATER);
        if (t == T_WATER + travelT + 10) clearAction();
        if (t >= T_WATER + travelT + 18) dispel();
    }

    /** Front feet hit the ground: a splash at each foot and a shove for anything right under them. */
    private void stompLand() {
        if (!(level() instanceof ServerLevel sl)) return;
        Vec3 right = new Vec3(-dir.z, 0, dir.x);
        Vec3 front = position().add(dir.scale(1.0));
        SpellFx fx = SpellFx.create(sl, "elephant_stomp", "ten_shadows", Fx.surface(sl, front.add(0, 0.6, 0)));
        fx.setSize(0.55f).setLife(16).setStyle(getId());
        fx.setDir(dir);
        fx.setOwner(owner());
        sl.addFreshEntity(fx);
        if (ownerUuid != null) Owned.add(ownerUuid, fx);
        for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, new AABB(front, front).inflate(2.2, 1.5, 2.2),
                x -> x != this && !isAlliedTo(x) && x.isAlive())) {
            Fx.knock(e, Fx.flat(e.position().subtract(front)), 0.5);
        }
        if (move != null) Moves.play(this, move.sounds().impact(), 0.8f, 0.55f);
        Moves.play(this, "minecraft:entity.ravager.step", 1.2f, 0.6f);
        Moves.play(this, "minecraft:entity.generic.splash", 0.8f, 0.7f);
    }

    private Vec3 trunkTip() {
        return position().add(dir.scale(2.2)).add(0, 3.3, 0);
    }

    private void startWave() {
        if (!(level() instanceof ServerLevel sl)) return;
        Vec3 start = position().add(dir.scale(2.4));
        path = Fx.groundPath(sl, start.add(0, 0.6, 0), dir, range, 0.5);
        double len = (path.size() - 1) * 0.5;
        SpellFx fx = SpellFx.create(sl, "flood_wave", "ten_shadows", path.get(0));
        fx.setSize(width).setLen((float) Math.max(1, len)).setStyle(travelT).setLife(travelT + 44);
        fx.setDir(dir);
        fx.setTarget(trunkTip());
        fx.setOwner(owner());
        sl.addFreshEntity(fx);
        if (ownerUuid != null) Owned.add(ownerUuid, fx);
        Moves.play(this, "minecraft:entity.generic.splash", 1.4f, 0.5f);
        Moves.play(this, "minecraft:ambient.underwater.exit", 1.0f, 0.6f);
        if (move != null) Moves.play(this, move.sounds().impact(), 1.0f, 0.8f);
    }

    /** The front's distance along the path at tick k of the wave (ease-out like the drawn wave). */
    public static double front(double len, int travelT, double k) {
        double p = Math.min(1, k / travelT);
        return len * (1 - (1 - p) * (1 - p));
    }

    private void waveTick(int k) {
        if (path == null || path.isEmpty() || k > travelT + 2) return;
        double len = (path.size() - 1) * 0.5;
        double s = front(len, travelT, k);
        double from = Math.max(0, lastFront - 1.0);
        lastFront = s;
        ServerLevel sl = (ServerLevel) level();
        LivingEntity o = owner();
        for (int i = (int) (from / 0.5); i <= Math.min(path.size() - 1, (int) (s / 0.5)); i++) {
            Vec3 p = path.get(i);
            AABB box = new AABB(p.x - width / 2, p.y - 0.5, p.z - width / 2, p.x + width / 2, p.y + 2.6, p.z + width / 2);
            for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, box, x -> x != this && x != o && !isAlliedTo(x) && x.isAlive())) {
                // inside the wave's width across the path (the box is axis-aligned; measure across the direction)
                Vec3 rel = e.position().subtract(p);
                double across = Math.abs(rel.x * -dir.z + rel.z * dir.x);
                if (across > width / 2 + e.getBbWidth() / 2) continue;
                if (!hit.add(e.getUUID())) continue;
                strike(e, damage);
                e.clearFire();
                Fx.knock(e, dir.add(0, 0.25, 0), knockback);
                Moves.play(e, "minecraft:entity.player.splash.high_speed", 0.8f, 1.0f);
            }
        }
    }

    @Override
    @Nullable
    protected RawAnimation actionAnim(int id) {
        return switch (id) { case STOMP -> STOMP_ANIM; case SPRAY -> SPRAY_ANIM; default -> null; };
    }

    @Override
    public boolean isPushable() { return false; }

    @Override
    public float poolRadius() { return 2.8f; }
}
