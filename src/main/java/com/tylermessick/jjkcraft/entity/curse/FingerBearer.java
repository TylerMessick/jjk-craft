package com.tylermessick.jjkcraft.entity.curse;

import com.tylermessick.jjkcraft.cinematic.CinematicLock;
import com.tylermessick.jjkcraft.entity.SpellFx;
import com.tylermessick.jjkcraft.hub.FingerLedger;
import com.tylermessick.jjkcraft.hub.HubReg;
import com.tylermessick.jjkcraft.hub.detention.Detention;
import com.tylermessick.jjkcraft.move.Fx;
import com.tylermessick.jjkcraft.move.Hit;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.ai.navigation.WallClimberNavigation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.ClipContext;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * The Finger Bearer (Special grade boss, Detention Center; Design tab, Bosses): an original curse grown round a Cursed
 * Finger. Phase 1 crawls up the lair's walls and pounces from them, swipes with four arms that it regrows when they are
 * torn off. At half HP it stops for the phase cinematic (boss_finger_bearer_p2) as a second mouth tears open in its
 * chest; Phase 2 is faster and that mouth spits Grade 3 curses. HP +60% per extra player within 48 blocks; boss bar for
 * everyone in that range. Drops the next Finger Bearer finger from the Finger Ledger and its data's Special Core.
 */
public class FingerBearer extends CurseEntity {
    private static final EntityDataAccessor<Integer> PHASE = SynchedEntityData.defineId(FingerBearer.class, EntityDataSerializers.INT);
    /** Bits 0..3: limb torn off. Bits 4..7: limb regrowing (the regrow clip plays). */
    private static final EntityDataAccessor<Integer> LIMBS = SynchedEntityData.defineId(FingerBearer.class, EntityDataSerializers.INT);
    /** 0 ground, 1 climbing, 2 clinging, 3 airborne. */
    private static final EntityDataAccessor<Integer> MODE = SynchedEntityData.defineId(FingerBearer.class, EntityDataSerializers.INT);

    public static final String CINEMATIC = "boss_finger_bearer_p2";
    public static final float SEVER_EVERY = 35f, REGROW_HEAL = 8f, BOSS_RANGE = 48f, PER_PLAYER = 0.6f;
    static final String[] SPIT_CURSES = {"roppongi_lump", "hospital_hand", "stair_crawler", "bus_stop_mother", "mirror_twin", "school_bell"};

    enum S { CHASE, CLAW, SEEK_WALL, CLIMB, CLING, WIND, AIR, RECOVER, SPIT, TRANSFORM }

    private final ServerBossEvent bar = new ServerBossEvent(Component.translatable("entity.jjkcraft.finger_bearer"),
            BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.NOTCHED_10);
    private S state = S.CHASE;
    private float transformYaw;
    private int t, clawCd = 20, pounceCd = 60, spitCd = 80, clawSide;
    private float sinceSever;
    private final long[] regrowAt = new long[4];
    private final int[] regrowEnd = new int[4];
    private Vec3 wallPoint, wallNormal, leapFrom;
    private double climbStart;
    private final List<UUID> spawned = new ArrayList<>();
    private int scaledPlayers = 1;

    public FingerBearer(EntityType<? extends CurseEntity> type, Level level) {
        super(type, level);
        bar.setDarkenScreen(true);
        xpReward = 120;
    }

    static void register() {
        CurseBehaviors.register("finger_bearer", new CurseBehavior() {
            @Override
            public void tick(CurseEntity e) {
                if (e instanceof FingerBearer b) b.bossTick();
            }

            @Override
            public float hurt(CurseEntity e, DamageSource src, float amount) {
                return e instanceof FingerBearer b ? b.onHurt(src, amount) : amount;
            }

            @Override
            public void died(CurseEntity e, DamageSource src) {
                if (e instanceof FingerBearer b) b.onDied();
            }
        });
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(PHASE, 1);
        b.define(LIMBS, 0);
        b.define(MODE, 0);
    }

    public int phase() { return entityData.get(PHASE); }
    public int limbs() { return entityData.get(LIMBS); }
    public int mode() { return entityData.get(MODE); }
    public String stateName() { return state.name(); }

    @Override
    protected PathNavigation createNavigation(Level level) {
        return new WallClimberNavigation(this, level);
    }

    @Override
    public boolean onClimbable() {
        return mode() == 1 || mode() == 2;
    }

    @Override
    public boolean causeFallDamage(float d, float m, DamageSource s) {
        return false;
    }

    @Override
    public boolean removeWhenFarAway(double d) {
        return false;
    }

    // ---------------------------------------------------------------- boss bar and scaling

    @Override
    public void startSeenByPlayer(ServerPlayer p) {
        super.startSeenByPlayer(p);
    }

    @Override
    public void stopSeenByPlayer(ServerPlayer p) {
        super.stopSeenByPlayer(p);
        bar.removePlayer(p);
    }

    @Override
    public void remove(RemovalReason r) {
        bar.removeAllPlayers();
        super.remove(r);
    }

    private List<ServerPlayer> playersNear() {
        return ((ServerLevel) level()).getPlayers(p -> p.isAlive() && !p.isSpectator() && p.distanceTo(this) <= BOSS_RANGE);
    }

    private void updateBar() {
        List<ServerPlayer> near = playersNear();
        for (ServerPlayer p : List.copyOf(bar.getPlayers())) if (!near.contains(p)) bar.removePlayer(p);
        for (ServerPlayer p : near) bar.addPlayer(p);
        bar.setProgress(Mth.clamp(getHealth() / getMaxHealth(), 0, 1));
        // HP +60% per extra player within 48 blocks (Design tab, Bosses); only ever up, keeping the fraction
        int n = Math.max(1, near.size());
        if (n > scaledPlayers) {
            float base = def().map(d -> d.hp()).orElse(300f);
            float frac = getHealth() / getMaxHealth();
            var hp = getAttribute(Attributes.MAX_HEALTH);
            if (hp != null) {
                hp.setBaseValue(base * (1 + PER_PLAYER * (n - 1)));
                setHealth(getMaxHealth() * frac);
            }
            scaledPlayers = n;
        }
    }

    /** Max HP for a fight with {@code players} players (Design tab: +60% per extra player). */
    public static float scaledHp(float base, int players) {
        return base * (1 + PER_PLAYER * (Math.max(1, players) - 1));
    }

    // ---------------------------------------------------------------- brain

    void bossTick() {
        ServerLevel sl = (ServerLevel) level();
        if (tickCount % 10 == 0) updateBar();
        regrowTick(sl);
        LivingEntity target = getTarget();
        if (target == null || !target.isAlive() || target.distanceTo(this) > 40) {
            Player p = sl.getNearestPlayer(this, 32);
            if (p != null && !p.isCreative() && !p.isSpectator()) setTarget(target = p);
        }
        if (clawCd > 0) clawCd--;
        if (pounceCd > 0) pounceCd--;
        if (spitCd > 0) spitCd--;
        if (state != S.TRANSFORM && phase() == 1 && getHealth() <= getMaxHealth() * 0.5f) {
            beginTransform(sl);
            return;
        }
        t++;
        switch (state) {
            case TRANSFORM -> {
                setDeltaMovement(0, getDeltaMovement().y, 0);
                setYRot(transformYaw);
                yBodyRot = transformYaw;
                yHeadRot = transformYaw;
                if (t >= 52) go(S.CHASE);
            }
            case CHASE -> chase(sl, target);
            case CLAW -> claw(sl, target);
            case SEEK_WALL -> seekWall(target);
            case CLIMB -> climb();
            case CLING -> cling(target);
            case WIND -> {
                setDeltaMovement(0, getDeltaMovement().y, 0);
                if (target != null) face(target.position());
                if (t >= 12) launch(sl, target);
            }
            case AIR -> air(sl);
            case RECOVER -> {
                if (t >= 14) go(S.CHASE);
            }
            case SPIT -> spit(sl, target);
        }
    }

    private void go(S s) {
        state = s;
        t = 0;
        if (s == S.CHASE || s == S.CLAW || s == S.RECOVER || s == S.SPIT || s == S.WIND || s == S.TRANSFORM) {
            entityData.set(MODE, 0);
            setNoGravity(false);
        }
    }

    private void face(Vec3 at) {
        double dx = at.x - getX(), dz = at.z - getZ();
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        setYRot(yaw);
        yBodyRot = yaw;
        yHeadRot = yaw;
    }

    private void chase(ServerLevel sl, LivingEntity target) {
        if (target == null) {
            if (t % 40 == 0) getNavigation().stop();
            return;
        }
        double d = distanceTo(target);
        boolean p2 = phase() == 2;
        if (p2 && spitCd <= 0 && d > 3 && d < 22 && countSpawned(sl) < 3) {
            go(S.SPIT);
            getNavigation().stop();
            playAction("spit");
            return;
        }
        if (pounceCd <= 0 && d > 4.5 && d < 20) {
            Vec3[] wall = findWall(sl, target);
            getNavigation().stop();
            if (wall != null) {
                wallPoint = wall[0];
                wallNormal = wall[1];
                go(S.SEEK_WALL);
            } else {
                go(S.WIND);
                playAction("pounce_wind");
            }
            return;
        }
        if (d < 3.6 && clawCd <= 0) {
            getNavigation().stop();
            go(S.CLAW);
            playAction((clawSide++ & 1) == 0 ? "claw" : "claw_b");
            return;
        }
        if (t % 5 == 0) getNavigation().moveTo(target, p2 ? 1.3 : 1.05);
        if (t % 60 == 0) sound(HubReg.FB_SKITTER.get(), 0.7f, 0.9f + random.nextFloat() * 0.2f);
    }

    /** Claw swipe: contact on tick 7 (the claw clip's 0.35 s), a 100 degree cone 3.8 blocks deep. */
    private void claw(ServerLevel sl, LivingEntity target) {
        if (target != null && t < 7) face(target.position());
        if (t == 7) {
            Vec3 dir = Vec3.directionFromRotation(0, getYRot());
            float dmg = 9f * armFactor() * (phase() == 2 ? 1.25f : 1f);
            boolean any = false;
            for (LivingEntity e : Fx.cone(level(), position().add(0, 1.2, 0), dir, 50, 3.8, this)) {
                if (e instanceof CurseEntity) continue;
                Hit.strike(this, null, e, dmg, List.of(Hit.MELEE));
                Fx.knock(e, dir, 0.7);
                any = true;
            }
            sound(HubReg.FB_CLAW.get(), 1f, any ? 0.9f : 1.2f);
            fx(sl, "fb_claw", position().add(dir.scale(1.6)).add(0, 1.5, 0), dir, 1.8f, 8, clawSide & 1);
        }
        if (t >= 16) {
            clawCd = phase() == 2 ? 16 : 24;
            go(S.CHASE);
        }
    }

    /** Fraction of claw damage left with torn limbs (each of 4 arms carries a quarter of the swipe, the rest is bulk). */
    private float armFactor() {
        int gone = Integer.bitCount(limbs() & 0xF);
        return 1f - 0.15f * gone;
    }

    /** A wall within 9 blocks with 5 blocks of climb above, roughly between us and the target (or beside us). */
    private Vec3[] findWall(ServerLevel sl, LivingEntity target) {
        Vec3 eye = position().add(0, 1.0, 0);
        Vec3[] best = null;
        double bestScore = 1e9;
        Vec3 toT = target.position().subtract(position()).multiply(1, 0, 1).normalize();
        for (int k = 0; k < 12; k++) {
            double a = Math.PI * 2 * k / 12;
            Vec3 dir = new Vec3(Math.sin(a), 0, Math.cos(a));
            BlockHitResult hit = sl.clip(new ClipContext(eye, eye.add(dir.scale(9)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
            if (hit.getType() != HitResult.Type.BLOCK || hit.getDirection().getAxis() == Direction.Axis.Y) continue;
            BlockPos wall = hit.getBlockPos();
            boolean tall = true;
            for (int y = 1; y <= 5; y++) if (sl.getBlockState(wall.above(y)).isAir()) { tall = false; break; }
            if (!tall) continue;
            Vec3 n = Vec3.atLowerCornerOf(hit.getDirection().getNormal());
            double score = hit.getLocation().distanceTo(eye) + 3 * (1 - dir.dot(toT.scale(-1)));
            if (score < bestScore) {
                bestScore = score;
                best = new Vec3[]{hit.getLocation().add(n.scale(getBbWidth() / 2 + 0.1)), n};
            }
        }
        return best;
    }

    private void seekWall(LivingEntity target) {
        if (wallPoint == null || t > 80) {
            pounceCd = 40;
            go(S.CHASE);
            return;
        }
        double d = position().multiply(1, 0, 1).distanceTo(wallPoint.multiply(1, 0, 1));
        if (d < 0.9 || (horizontalCollision && d < 2.5)) {
            getNavigation().stop();
            face(position().subtract(wallNormal));
            climbStart = getY();
            go(S.CLIMB);
            entityData.set(MODE, 1);
            setNoGravity(true);
            sound(HubReg.FB_SKITTER.get(), 1f, 1.1f);
            return;
        }
        if (t % 4 == 0) getNavigation().moveTo(wallPoint.x, wallPoint.y, wallPoint.z, phase() == 2 ? 1.5 : 1.25);
    }

    private void climb() {
        face(position().subtract(wallNormal));
        setDeltaMovement(wallNormal.scale(-0.04).add(0, 0.24, 0));
        boolean ceiling = !level().getBlockState(BlockPos.containing(getX(), getBoundingBox().maxY + 0.4, getZ())).isAir();
        if (getY() - climbStart >= 4.2 || ceiling || t > 36) {
            setDeltaMovement(Vec3.ZERO);
            go(S.CLING);
            entityData.set(MODE, 2);
            setNoGravity(true);
            playAction("cling_hiss");
            sound(HubReg.FB_ROAR.get(), 0.6f, 1.4f);
        }
    }

    private void cling(LivingEntity target) {
        setDeltaMovement(Vec3.ZERO);
        face(position().subtract(wallNormal));
        if (target != null) getLookControl().setLookAt(target, 60, 60);
        if (t >= (phase() == 2 ? 10 : 18)) launch((ServerLevel) level(), target);
    }

    /** Leaps on a ballistic arc at where the target will be. */
    private void launch(ServerLevel sl, LivingEntity target) {
        if (target == null) {
            go(S.CHASE);
            return;
        }
        Vec3 aim = target.position().add(target.getDeltaMovement().multiply(6, 0, 6));
        Vec3 d = aim.subtract(position());
        double horiz = d.horizontalDistance();
        int ft = (int) Mth.clamp(horiz / 0.85, 8, 22);
        double g = 0.08;
        Vec3 v = new Vec3(d.x / ft, (d.y + 0.5 * g * ft * ft) / ft, d.z / ft);
        face(aim);
        leapFrom = position();
        setNoGravity(false);
        setDeltaMovement(v);
        hurtMarked = true;
        go(S.AIR);
        entityData.set(MODE, 3);
        playAction("pounce");
        sound(HubReg.FB_POUNCE.get(), 1.2f, 0.9f + random.nextFloat() * 0.15f);
    }

    private void air(ServerLevel sl) {
        LivingEntity hitBody = null;
        for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(0.3), x -> x != this && !(x instanceof CurseEntity))) hitBody = e;
        if ((t > 2 && onGround()) || hitBody != null || t > 40) slam(sl);
    }

    /** Landing: a crushing slam round the impact point. */
    private void slam(ServerLevel sl) {
        boolean p2 = phase() == 2;
        float dmg = p2 ? 18f : 14f;
        for (LivingEntity e : Fx.around(level(), position(), 3.2, this)) {
            if (e instanceof CurseEntity) continue;
            Hit.strike(this, null, e, dmg * (float) Mth.clamp(1.25 - e.distanceTo(this) / 4.0, 0.5, 1), List.of(Hit.MELEE));
            Fx.knock(e, e.position().subtract(position()).add(0, 0.6, 0), 1.0);
        }
        setDeltaMovement(getDeltaMovement().multiply(0.1, 0, 0.1));
        sound(HubReg.FB_SLAM.get(), 1.4f, 0.8f + random.nextFloat() * 0.1f);
        Vec3 dir = leapFrom == null ? Vec3.directionFromRotation(0, getYRot()) : position().subtract(leapFrom).multiply(1, 0, 1).normalize();
        fx(sl, "fb_slam", position(), dir, 3.4f, 26, 0);
        pounceCd = p2 ? 70 + random.nextInt(40) : 120 + random.nextInt(50);
        go(S.RECOVER);
        playAction("slam");
    }

    // ---------------------------------------------------------------- phase 2

    private void beginTransform(ServerLevel sl) {
        getNavigation().stop();
        go(S.TRANSFORM);
        faceOpenSide(sl);
        entityData.set(PHASE, 2);
        bar.setColor(BossEvent.BossBarColor.PURPLE);
        bar.setName(Component.translatable("jjkcraft.boss.finger_bearer_p2"));
        playAction("phase2");
        List<Entity> targets = new ArrayList<>(playersNear());
        sound(HubReg.FB_MOUTH.get(), 1.6f, 1f);
        CinematicLock.begin(CINEMATIC, this, targets, () -> {
            // the second mouth's first scream: a shove outward
            sound(HubReg.FB_ROAR.get(), 2f, 0.7f);
            fx(sl, "fb_scream", position().add(0, 1.6, 0), Vec3.directionFromRotation(0, getYRot()), 6f, 24, 0);
            for (LivingEntity e : Fx.around(level(), position(), 6, this)) {
                if (e instanceof CurseEntity) continue;
                Fx.knock(e, e.position().subtract(position()), 0.9);
            }
        });
        spitCd = 40;
        pounceCd = 30;
    }

    /**
     * Turns to the side with the most open floor before the Phase 2 cinematic: its camera sits a few blocks in front of the
     * Bearer, and in a cell block that would otherwise land inside a wall.
     */
    private void faceOpenSide(ServerLevel sl) {
        Vec3 eye = position().add(0, 1.6, 0);
        float best = getYRot();
        double bestD = -1;
        for (int k = 0; k < 16; k++) {
            float yaw = getYRot() + k * 22.5f;
            Vec3 dir = Vec3.directionFromRotation(0, yaw);
            var hit = sl.clip(new net.minecraft.world.level.ClipContext(eye, eye.add(dir.scale(8)),
                    net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, this));
            double d = hit.getLocation().distanceTo(eye) - k * 0.01;   // ties keep the current facing
            if (d > bestD) {
                bestD = d;
                best = yaw;
            }
        }
        transformYaw = best;
        setYRot(best);
        yRotO = best;
        yBodyRot = best;
        yBodyRotO = best;
        yHeadRot = best;
        yHeadRotO = best;
    }

    /** Spit: the chest mouth heaves on tick 12 and throws a Grade 3 curse in a bile arc at the target. */
    private void spit(ServerLevel sl, LivingEntity target) {
        if (target != null && t < 12) face(target.position());
        if (t == 12 && target != null) {
            List<String> ids = new ArrayList<>();
            for (String id : SPIT_CURSES) if (CurseEntities.TYPES.containsKey(id)) ids.add(id);
            String id = ids.get(random.nextInt(ids.size()));
            CurseEntity c = CurseEntities.type(id).create(sl);
            Vec3 fwd = Vec3.directionFromRotation(0, getYRot());
            Vec3 mouth = position().add(fwd.scale(1.0)).add(0, 1.7, 0);
            if (c != null) {
                c.moveTo(mouth.x, mouth.y, mouth.z, getYRot(), 0);
                Vec3 d = target.position().subtract(mouth);
                int ft = 14;
                c.setDeltaMovement(d.x / ft * 0.8, (d.y + 0.5 * 0.08 * ft * ft) / ft, d.z / ft * 0.8);
                c.setTarget(target);
                c.getPersistentData().putUUID("jjkcraft_spawner", getUUID());
                sl.addFreshEntity(c);
                spawned.add(c.getUUID());
                SpellFx f = fx(sl, "fb_bile", mouth, fwd, 1f, 22, 0);
                f.setFollow(c);
            }
            fx(sl, "fb_spit", mouth, fwd, 1.2f, 12, 0);
            sound(HubReg.FB_SPIT.get(), 1.3f, 0.9f + random.nextFloat() * 0.2f);
        }
        if (t >= 24) {
            spitCd = 170 + random.nextInt(60);
            go(S.CHASE);
        }
    }

    private int countSpawned(ServerLevel sl) {
        spawned.removeIf(u -> {
            Entity e = sl.getEntity(u);
            return e == null || !e.isAlive();
        });
        return spawned.size();
    }

    // ---------------------------------------------------------------- limbs

    float onHurt(DamageSource src, float amount) {
        if (state == S.TRANSFORM) return 0f;
        if (amount <= 0) return amount;
        sinceSever += amount;
        if (sinceSever >= SEVER_EVERY && getHealth() - amount > 0) {
            sinceSever = 0;
            int intact = ~limbs() & 0xF;
            if (intact != 0) {
                int k;
                do k = random.nextInt(4); while ((intact & (1 << k)) == 0);
                sever(k);
            }
        }
        return amount;
    }

    /** Tears limb k off (0 big right arm, 1 left arm, 2 small left arm, 3 back arm); it regrows after 8 s (6 s in Phase 2). */
    public void sever(int k) {
        entityData.set(LIMBS, (limbs() | (1 << k)) & ~(1 << (k + 4)));
        regrowAt[k] = level().getGameTime() + (phase() == 2 ? 120 : 160);
        sound(HubReg.FB_SEVER.get(), 1.2f, 0.9f + random.nextFloat() * 0.2f);
        if (level() instanceof ServerLevel sl) fx(sl, "fb_ichor", limbPos(k), Vec3.directionFromRotation(0, getYRot()), 1f, 30, k);
    }

    private Vec3 limbPos(int k) {
        Vec3 fwd = Vec3.directionFromRotation(0, getYRot()), right = new Vec3(-fwd.z, 0, fwd.x);
        double side = k == 0 ? -1.0 : k == 3 ? 0.2 : 1.0;
        double h = k == 2 ? 1.3 : k == 3 ? 2.6 : 2.0;
        return position().add(right.scale(side)).add(0, h, 0).add(fwd.scale(k == 3 ? -0.6 : 0.2));
    }

    private void regrowTick(ServerLevel sl) {
        long now = sl.getGameTime();
        int l = limbs();
        for (int k = 0; k < 4; k++) {
            if ((l & (1 << k)) != 0 && now >= regrowAt[k]) {
                l = (l & ~(1 << k)) | (1 << (k + 4));
                regrowEnd[k] = tickCount + 30;
                heal(REGROW_HEAL);
                sound(HubReg.FB_REGROW.get(), 1f, 0.9f + random.nextFloat() * 0.2f);
                fx(sl, "fb_regrow", limbPos(k), Vec3.directionFromRotation(0, getYRot()), 1f, 30, k);
            } else if ((l & (1 << (k + 4))) != 0 && tickCount >= regrowEnd[k]) {
                l &= ~(1 << (k + 4));
            }
        }
        if (l != limbs()) entityData.set(LIMBS, l);
    }

    // ---------------------------------------------------------------- death

    void onDied() {
        bar.setProgress(0);
        sound(HubReg.FB_DEATH.get(), 2f, 1f);
        if (level() instanceof ServerLevel sl) {
            ItemStack finger = FingerLedger.get(sl.getServer()).claim("finger_bearer");
            if (!finger.isEmpty()) {
                var it = spawnAtLocation(finger, 1.5f);
                if (it != null) it.setGlowingTag(true);
            }
            Detention.bearerDied(sl, blockPosition());
        }
    }

    /** The death clip holds 2.5 s before the body dissolves. */
    @Override
    public int deathHoldTicks() {
        return 50;
    }

    @Override
    protected void tickDeath() {
        super.tickDeath();
        // ichor seeps out of it while it lies there
        if (deathTime % 6 == 0 && deathTime < 40 && level() instanceof ServerLevel sl) {
            fx(sl, "fb_ichor", position().add(0, 0.6 + random.nextDouble(), 0), Vec3.directionFromRotation(0, getYRot()), 1.4f, 24, deathTime & 3);
        }
    }

    // ---------------------------------------------------------------- helpers

    private void sound(SoundEvent s, float vol, float pitch) {
        level().playSound(null, getX(), getY(), getZ(), s, SoundSource.HOSTILE, vol, pitch);
    }

    private SpellFx fx(ServerLevel sl, String kind, Vec3 at, Vec3 dir, float size, int life, int style) {
        SpellFx f = SpellFx.create(sl, kind, "", at);
        f.setDir(dir).setSize(size).setLife(life).setStyle(style).setOwner(this);
        sl.addFreshEntity(f);
        return f;
    }

    /** Test hook: jump straight to the phase-two threshold handling. */
    public boolean transforming() {
        return state == S.TRANSFORM;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("Phase", phase());
        tag.putInt("Scaled", scaledPlayers);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        entityData.set(PHASE, Math.max(1, tag.getInt("Phase")));
        scaledPlayers = 1; // the base HP is applied again on load, so scale again from one player
        if (phase() == 2) bar.setColor(BossEvent.BossBarColor.PURPLE);
    }

    // ---------------------------------------------------------------- animation

    private static final RawAnimation CLIMB = RawAnimation.begin().thenLoop("climb"), CLING = RawAnimation.begin().thenLoop("cling"),
            AIRBORNE = RawAnimation.begin().thenLoop("airborne"), MOUTH_SHUT = RawAnimation.begin().thenLoop("mouth_shut"),
            MOUTH = RawAnimation.begin().thenPlay("mouth_open").thenLoop("mouth_loop");

    @Override
    protected PlayState base(AnimationState<CurseEntity> st) {
        if (!isDeadOrDying()) {
            switch (mode()) {
                case 1 -> { return st.setAndContinue(CLIMB); }
                case 2 -> { return st.setAndContinue(CLING); }
                case 3 -> { return st.setAndContinue(AIRBORNE); }
                default -> {}
            }
        }
        return super.base(st);
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar c) {
        super.registerControllers(c);
        c.add(new AnimationController<>(this, "mouth", 0, st -> st.setAndContinue(phase() >= 2 ? MOUTH : MOUTH_SHUT)));
        for (int k = 0; k < 4; k++) {
            int limb = k;
            RawAnimation gone = RawAnimation.begin().thenLoop("limb" + k + "_gone"), regrow = RawAnimation.begin().thenPlay("limb" + k + "_regrow");
            c.add(new AnimationController<>(this, "limb" + k, 0, st -> {
                int l = limbs();
                if ((l & (1 << limb)) != 0) return st.setAndContinue(gone);
                if ((l & (1 << (limb + 4))) != 0) return st.setAndContinue(regrow);
                st.getController().forceAnimationReset();
                return PlayState.STOP;
            }));
        }
    }
}
