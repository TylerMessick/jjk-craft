package com.tylermessick.jjkcraft.boss;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.cinematic.CinematicLock;
import com.tylermessick.jjkcraft.data.JjkRegistries;
import com.tylermessick.jjkcraft.domain.DomainManager;
import com.tylermessick.jjkcraft.entity.SpellFx;
import com.tylermessick.jjkcraft.entity.curse.CurseEntity;
import com.tylermessick.jjkcraft.hub.FingerLedger;
import com.tylermessick.jjkcraft.move.BossCast;
import com.tylermessick.jjkcraft.move.CastPipeline;
import com.tylermessick.jjkcraft.move.Fx;
import com.tylermessick.jjkcraft.move.Hit;
import net.minecraft.core.registries.BuiltInRegistries;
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
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The M6 disaster-curse bosses (Rootmaw, Tidewyrm, Cindercrown, Patchwork). Shared here: three phases changing at 2/3
 * and 1/3 HP, each change a 2.5 s cinematic boss_&lt;id&gt;_p&lt;n&gt; (Cinematic Lock, no damage taken meanwhile) with the
 * boss bar renamed and recoloured; telegraphed moves (a wind-up that faces the aim it locks, a ground telegraph shaped
 * like the move and the move's name on the boss bar as a warning, then the move's own ticks); HP +60% per extra player
 * within 48 blocks (only ever up, keeping the fraction); the Phase 3 domain where the boss has one; the signature drops
 * (Cursed Fingers from the Finger Ledger, a Reroll Token); a spawn clip held before it fights.
 */
public abstract class DisasterBoss extends CurseEntity {
    private static final EntityDataAccessor<Integer> PHASE = SynchedEntityData.defineId(DisasterBoss.class, EntityDataSerializers.INT);
    /** Boss-specific synced value (Rootmaw's intact bark plates, Patchwork's form, ...). */
    protected static final EntityDataAccessor<Integer> AUX = SynchedEntityData.defineId(DisasterBoss.class, EntityDataSerializers.INT);
    /** 1 while a phase change holds the boss (the phase clip plays). */
    private static final EntityDataAccessor<Boolean> CHANGING = SynchedEntityData.defineId(DisasterBoss.class, EntityDataSerializers.BOOLEAN);

    public static final float BOSS_RANGE = 48f, PER_PLAYER = 0.6f;
    public static final int PHASE_T = 52, SPAWN_T = 40;

    /** One telegraphed move: usable in phases [minPhase, maxPhase] at a distance in [minR, maxR]. */
    public record Move(String id, int minPhase, int maxPhase, float minR, float maxR, int cooldown, int wind, int len,
                       String clip, String telegraph, boolean warn) {}

    protected enum S { SPAWN, CHASE, WIND, ACT, PHASE }

    protected final ServerBossEvent bar;
    protected S state = S.SPAWN;
    protected int t;
    @Nullable protected Move cur;
    /** Where the current move was aimed when its wind-up began (dodge by leaving it). */
    protected Vec3 aim = Vec3.ZERO;
    protected final Map<String, Integer> cds = new HashMap<>();
    private int scaledPlayers = 1, globalCd = 20;
    private boolean domainDone;

    protected DisasterBoss(EntityType<? extends CurseEntity> type, Level level) {
        super(type, level);
        bar = new ServerBossEvent(Component.translatable("entity.jjkcraft." + bossId()), barColor(1), BossEvent.BossBarOverlay.NOTCHED_10);
        bar.setDarkenScreen(true);
        xpReward = 300;
    }

    // ---------------------------------------------------------------- per boss

    public abstract String bossId();

    protected abstract List<Move> moves();

    /** Wind-up began: telegraph extras beyond the ground marker (sounds, charge FX). */
    protected void onWind(Move m, LivingEntity target) {}

    /** One tick of the move's active part; t counts from 0. */
    protected abstract void act(Move m, @Nullable LivingEntity target, int t);

    /** Phase n just began (after the threshold, as its cinematic starts). */
    protected void onPhase(int n) {}

    /** The impact moment of phase n's cinematic. */
    protected void onPhaseImpact(int n) {}

    protected void bossTick(ServerLevel sl, @Nullable LivingEntity target) {}

    /** Damage after the boss's own defences (bark, soul resistance). */
    protected float defend(DamageSource src, float amount) { return amount; }

    @Nullable protected String domain() { return null; }

    protected int fingers() { return 1; }

    /** Technique a Reroll Token from this boss sets, or null for none. */
    @Nullable protected String rerollTechnique() { return null; }

    /** Distance it walks in to before it attacks. */
    protected double prefRange() { return 3.0; }

    protected double chaseSpeed() { return phase() >= 3 ? 1.25 : phase() == 2 ? 1.12 : 1.0; }

    protected BossEvent.BossBarColor barColor(int phase) {
        return phase >= 3 ? BossEvent.BossBarColor.RED : phase == 2 ? BossEvent.BossBarColor.YELLOW : BossEvent.BossBarColor.PURPLE;
    }

    /** 0 Rootmaw, 1 Tidewyrm, 2 Cindercrown, 3 Patchwork: the telegraph and FX colours on the client. */
    protected abstract int paletteIndex();

    // ---------------------------------------------------------------- synced state

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(PHASE, 1);
        b.define(AUX, 0);
        b.define(CHANGING, false);
    }

    public int phase() { return entityData.get(PHASE); }
    public int aux() { return entityData.get(AUX); }
    public boolean changing() { return entityData.get(CHANGING); }
    public String stateName() { return state.name() + (cur != null ? ":" + cur.id() : ""); }

    @Override
    public boolean removeWhenFarAway(double d) { return false; }

    @Override
    public boolean causeFallDamage(float d, float m, DamageSource s) { return false; }

    @Override
    public boolean fireImmune() { return true; }

    // ---------------------------------------------------------------- bar and scaling

    @Override
    public void stopSeenByPlayer(ServerPlayer p) {
        super.stopSeenByPlayer(p);
        bar.removePlayer(p);
    }

    @Override
    public void remove(RemovalReason r) {
        bar.removeAllPlayers();
        if (!level().isClientSide) BossCast.cleanup(this);
        super.remove(r);
    }

    /** Extra fighters for GameTests (FakePlayers are not in the level's player list). */
    public static final Map<java.util.UUID, Player> TEST_FIGHTERS = new java.util.concurrent.ConcurrentHashMap<>();

    /** Players who count for the fight: alive, not spectating, within 48 blocks (and test fighters). */
    public List<Player> fighters() {
        List<Player> out = new ArrayList<>();
        if (!(level() instanceof ServerLevel sl)) return out;
        for (Object o : sl.players()) if (o instanceof ServerPlayer p && counts(p)) out.add(p);
        for (Player p : TEST_FIGHTERS.values()) if (p.level() == sl && !out.contains(p) && counts(p)) out.add(p);
        return out;
    }

    private boolean counts(Player p) {
        return p.isAlive() && !p.isSpectator() && p.distanceTo(this) <= BOSS_RANGE;
    }

    /** Effective HP multiplier for a fight with {@code players} players (+60% per extra player). */
    public static float scaledHp(float base, int players) {
        return base * (1 + PER_PLAYER * (Math.max(1, players) - 1));
    }

    public float baseHp() {
        return def().map(d -> d.hp()).orElse(600f);
    }

    /**
     * Re-reads who is fighting: bar members, and the HP scale (only ever up). Vanilla caps max health at 1024, under
     * these bosses' scaled HP, so the scale divides incoming damage instead: the bar's fraction stays the same and the
     * effective HP is max HP x scale.
     */
    public void updateBar() {
        List<Player> near = fighters();
        for (ServerPlayer p : List.copyOf(bar.getPlayers())) if (!near.contains(p)) bar.removePlayer(p);
        for (Player p : near) if (p instanceof ServerPlayer sp && sp.connection != null && !(p instanceof net.neoforged.neoforge.common.util.FakePlayer)) bar.addPlayer(sp);
        bar.setProgress(Mth.clamp(getHealth() / getMaxHealth(), 0, 1));
        int n = Math.max(1, near.size());
        if (n > scaledPlayers) scaledPlayers = n;
    }

    public int scaledPlayers() { return scaledPlayers; }

    /** Current damage divisor from the player count. */
    public float hpScale() { return scaledHp(1f, scaledPlayers); }

    /** Max HP counting the player scaling. */
    public float effectiveMaxHp() { return getMaxHealth() * hpScale(); }

    private void barName() {
        bar.setName(Component.translatable("jjkcraft.boss." + bossId() + "_p" + phase()));
        bar.setColor(barColor(phase()));
    }

    /** The boss bar warns of a move: its name between warning marks, for its wind-up. */
    protected void warn(Move m) {
        bar.setName(Component.translatable("jjkcraft.boss.warn", Component.translatable("jjkcraft.boss.move." + m.id())));
        bar.setColor(BossEvent.BossBarColor.WHITE);
    }

    // ---------------------------------------------------------------- brain

    /** Called by the curse behaviour every server tick. */
    final void serverTick() {
        ServerLevel sl = (ServerLevel) level();
        if (tickCount % 10 == 0 || tickCount < 3) updateBar();
        LivingEntity target = getTarget();
        if (target == null || !target.isAlive() || target.distanceTo(this) > 40 || (target instanceof Player p && (p.isCreative() || p.isSpectator()))) {
            target = null;
            Player best = null;
            for (Player p : fighters()) if (!p.isCreative() && (best == null || p.distanceToSqr(this) < best.distanceToSqr(this))) best = p;
            setTarget(best);
            target = best;
        }
        cds.replaceAll((k, v) -> Math.max(0, v - 1));
        if (globalCd > 0) globalCd--;
        bossTick(sl, target);
        int want = phase() == 1 && getHealth() <= getMaxHealth() * (2f / 3f) ? 2 : phase() == 2 && getHealth() <= getMaxHealth() / 3f ? 3 : 0;
        if (state != S.PHASE && state != S.SPAWN && want > 0) {
            beginPhase(sl, want);
            return;
        }
        t++;
        switch (state) {
            case SPAWN -> {
                getNavigation().stop();
                if (t >= SPAWN_T) go(S.CHASE);
            }
            case PHASE -> {
                getNavigation().stop();
                setDeltaMovement(0, getDeltaMovement().y, 0);
                if (t >= PHASE_T) endPhase(sl);
            }
            case CHASE -> chase(target);
            case WIND -> {
                getNavigation().stop();
                setDeltaMovement(getDeltaMovement().multiply(0.3, 1, 0.3));
                face(aim);
                if (t >= cur.wind()) {
                    barName();
                    go(S.ACT);
                    t = 0;
                    act(cur, target, 0);
                }
            }
            case ACT -> {
                act(cur, target, t);
                if (t >= cur.len()) {
                    cds.put(cur.id(), cur.cooldown());
                    globalCd = phase() >= 3 ? 8 : 14;
                    cur = null;
                    go(S.CHASE);
                }
            }
        }
    }

    protected void go(S s) {
        state = s;
        t = 0;
    }

    private void chase(@Nullable LivingEntity target) {
        if (target == null) {
            if (t % 40 == 0) getNavigation().stop();
            return;
        }
        double d = distanceTo(target);
        if (globalCd <= 0) {
            Move pick = null;
            for (Move m : moves()) {
                if (phase() < m.minPhase() || phase() > m.maxPhase() || d < m.minR() || d > m.maxR()) continue;
                if (cds.getOrDefault(m.id(), 0) > 0) continue;
                if (pick == null || m.minPhase() > pick.minPhase()) pick = m;   // newest phase move first
            }
            if (pick != null) {
                begin(pick, target);
                return;
            }
        }
        getLookControl().setLookAt(target, 30, 30);
        if (d > prefRange()) {
            if (t % 5 == 0) getNavigation().moveTo(target, chaseSpeed());
        } else getNavigation().stop();
    }

    /** Starts {@code m} now against {@code target} (used by the AI and by the smoke scene). */
    public void begin(Move m, @Nullable LivingEntity target) {
        getNavigation().stop();
        cur = m;
        aim = target != null ? target.position() : position().add(Vec3.directionFromRotation(0, getYRot()).scale(6));
        face(aim);
        go(S.WIND);
        if (!m.clip().isEmpty()) playAction(m.clip());
        if (m.warn()) warn(m);
        if (!m.telegraph().isEmpty()) telegraph(m);
        if (target != null) onWind(m, target);
    }

    /** Starts the move named {@code id} (smoke and tests). */
    public boolean force(String id) {
        for (Move m : moves()) if (m.id().equals(id)) {
            if (state == S.PHASE || state == S.SPAWN) go(S.CHASE);
            begin(m, getTarget());
            return true;
        }
        return false;
    }

    /** The ground telegraph: a "bo_tele" shape over the area the move will hit. style 0 circle, 1 line, 2 ring, 3 cone. */
    protected void telegraph(Move m) {
        if (!(level() instanceof ServerLevel sl)) return;
        String[] p = m.telegraph().split(":");
        int style = switch (p[0]) { case "line" -> 1; case "ring" -> 2; case "cone" -> 3; default -> 0; };
        float size = p.length > 1 ? Float.parseFloat(p[1]) : 3f;
        float len = p.length > 2 ? Float.parseFloat(p[2]) : 0f;
        boolean self = p.length > 3 && p[3].equals("self");
        Vec3 at = style == 1 || style == 3 || self ? position() : aim;
        Vec3 dir = aim.subtract(position()).multiply(1, 0, 1);
        if (dir.lengthSqr() < 1e-4) dir = Vec3.directionFromRotation(0, getYRot());
        SpellFx f = SpellFx.create(sl, "bo_tele", "", at);
        f.setDir(dir.normalize()).setSize(size).setLen(len).setLife(m.wind() + 4).setStyle(style | (paletteIndex() << 4)).setOwner(this);
        sl.addFreshEntity(f);
        sound("telegraph", 1f, 1f);
    }

    protected void face(Vec3 at) {
        double dx = at.x - getX(), dz = at.z - getZ();
        if (dx * dx + dz * dz < 1e-4) return;
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        setYRot(yaw);
        yBodyRot = yaw;
        yHeadRot = yaw;
        double dy = at.y - getEyeY();
        setXRot((float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz))));
    }

    public Vec3 fwd() {
        return Vec3.directionFromRotation(0, getYRot());
    }

    // ---------------------------------------------------------------- phases

    private void beginPhase(ServerLevel sl, int n) {
        getNavigation().stop();
        BossCast.stop(this);
        cur = null;
        go(S.PHASE);
        entityData.set(PHASE, n);
        entityData.set(CHANGING, true);
        barName();
        playAction("phase" + n);
        sound("phase", 2f, 1f);
        onPhase(n);
        List<Entity> targets = new ArrayList<>(fighters());
        CinematicLock.begin("boss_" + bossId() + "_p" + n, this, targets, () -> onPhaseImpact(n));
    }

    private void endPhase(ServerLevel sl) {
        entityData.set(CHANGING, false);
        go(S.CHASE);
        globalCd = 10;
        if (phase() >= 3 && !domainDone && domain() != null) {
            domainDone = true;
            castDomain(sl);
        }
    }

    /** Ends a running phase change at once (tests). */
    public void finishPhase() {
        if (state == S.PHASE && level() instanceof ServerLevel sl) {
            CinematicLock.stop(this);
            endPhase(sl);
        }
    }

    public boolean inPhaseChange() { return state == S.PHASE; }

    /** Ends the spawn hold at once (tests). */
    public void finishSpawn() {
        if (state == S.SPAWN) go(S.CHASE);
    }

    protected void castDomain(ServerLevel sl) {
        String id = domain();
        var def = JjkRegistries.domain(sl.getServer(), id);
        if (def.isEmpty()) {
            JjkCraft.LOG.warn("{}: domain {} missing", bossId(), id);
            return;
        }
        DomainManager.cast(this, def.get(), 5, 0, 0f);
    }

    // ---------------------------------------------------------------- damage and death

    float onHurt(DamageSource src, float amount) {
        if (src.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) return amount;   // /kill
        if (state == S.PHASE || state == S.SPAWN) return 0f;
        if (amount <= 0) return amount;
        return defend(src, amount) / hpScale();
    }

    /** True if the hit strikes the soul (soul damage, Black Flash, a soul technique). */
    public static boolean soulHit(DamageSource src) {
        return src.is(Hit.TECHNIQUE_SOUL) || src.is(com.tylermessick.jjkcraft.combat.BlackFlash.DAMAGE) || Hit.tags(src).contains(Hit.SOUL)
                || Hit.tags(src).contains(Hit.BLACK_FLASH) || com.tylermessick.jjkcraft.move.idle.IdleEvents.hitsSoul(src)
                || (src.getEntity() instanceof LivingEntity le && le.getMainHandItem().is(BuiltInRegistries.ITEM.get(JjkCraft.id("split_soul_katana"))));
    }

    void onDied() {
        bar.setProgress(0);
        sound("death", 2.2f, 1f);
        if (!(level() instanceof ServerLevel sl)) return;
        BossCast.cleanup(this);
        CinematicLock.stop(this);
        var dm = DomainManager.ownedBy(this);
        if (dm != null) DomainManager.end(dm, com.tylermessick.jjkcraft.domain.DomainInstance.End.OWNER_DEAD);
        for (int i = 0; i < fingers(); i++) {
            ItemStack finger = FingerLedger.get(sl.getServer()).claim(bossId());
            if (finger.isEmpty()) break;
            var it = spawnAtLocation(finger, 1.5f);
            if (it != null) {
                it.setGlowingTag(true);
                it.setUnlimitedLifetime();
            }
        }
        String tech = rerollTechnique();
        if (tech != null) {
            var it = spawnAtLocation(RerollToken.of(tech), 1.5f);
            if (it != null) {
                it.setGlowingTag(true);
                it.setUnlimitedLifetime();
            }
        }
        BossLairs.bossDied(sl, this);
    }

    @Override
    public int deathHoldTicks() { return 60; }

    // ---------------------------------------------------------------- helpers

    protected void sound(String key, float vol, float pitch) {
        SoundEvent s = BossReg.sound(bossId() + "." + key);
        if (s != null) level().playSound(null, getX(), getY(), getZ(), s, SoundSource.HOSTILE, vol, pitch);
    }

    protected void soundAt(String key, Vec3 at, float vol, float pitch) {
        SoundEvent s = BossReg.sound(bossId() + "." + key);
        if (s != null) level().playSound(null, at.x, at.y, at.z, s, SoundSource.HOSTILE, vol, pitch);
    }

    protected SpellFx fx(String kind, Vec3 at, Vec3 dir, float size, int life, int style) {
        ServerLevel sl = (ServerLevel) level();
        SpellFx f = SpellFx.create(sl, kind, "", at);
        f.setDir(dir).setSize(size).setLife(life).setStyle(style).setOwner(this);
        sl.addFreshEntity(f);
        return f;
    }

    /** Damage to every non-curse living within r of at (inside a vertical band), falling off to 60% at the edge. */
    protected int blast(Vec3 at, double r, float dmg, double knock, String... tags) {
        int n = 0;
        for (LivingEntity e : Fx.around(level(), at, r, this)) {
            if (e instanceof CurseEntity || Math.abs(e.getY() - at.y) > 4) continue;
            float k = (float) Mth.clamp(1.2 - e.distanceTo(this) * 0 - e.position().distanceTo(at) / (r * 2.5), 0.6, 1);
            Hit.strike(this, null, e, dmg * k, List.of(tags));
            if (knock > 0) Fx.knock(e, e.position().subtract(at).add(0, 0.5, 0), knock);
            n++;
        }
        return n;
    }

    /** Damage along a strip from the boss toward dir, width w, length len. */
    protected int strip(Vec3 from, Vec3 dir, double len, double w, float dmg, double knock, String... tags) {
        Vec3 d = dir.multiply(1, 0, 1).normalize();
        int n = 0;
        for (LivingEntity e : Fx.around(level(), from.add(d.scale(len / 2)), len / 2 + w, this)) {
            if (e instanceof CurseEntity) continue;
            Vec3 rel = e.position().subtract(from);
            double along = rel.dot(d), side = Math.abs(rel.x * -d.z + rel.z * d.x);
            if (along < -0.5 || along > len || side > w || Math.abs(rel.y) > 4) continue;
            Hit.strike(this, null, e, dmg, List.of(tags));
            if (knock > 0) Fx.knock(e, d.add(0, 0.6, 0), knock);
            n++;
        }
        return n;
    }

    /** Melee arc in front: cone half-angle deg, reach r. */
    protected int swipe(double deg, double r, float dmg, double knock) {
        int n = 0;
        Vec3 dir = fwd();
        for (LivingEntity e : Fx.cone(level(), position().add(0, 1.2, 0), dir, deg, r, this)) {
            if (e instanceof CurseEntity) continue;
            Hit.strike(this, null, e, dmg, List.of(Hit.MELEE));
            Fx.knock(e, dir.add(0, 0.4, 0), knock);
            n++;
        }
        return n;
    }

    protected static Move mv(String id, int minPhase, int maxPhase, float minR, float maxR, int cd, int wind, int len, String clip,
                             String tele, boolean warn) {
        return new Move(id, minPhase, maxPhase, minR, maxR, cd, wind, len, clip, tele, warn);
    }

    // ---------------------------------------------------------------- save

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("Phase", phase());
        tag.putInt("Aux", aux());
        tag.putBoolean("DomainDone", domainDone);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        entityData.set(PHASE, Math.max(1, tag.getInt("Phase")));
        entityData.set(AUX, tag.getInt("Aux"));
        domainDone = tag.getBoolean("DomainDone");
        scaledPlayers = 1;
        state = S.CHASE;
        barName();
    }

    // ---------------------------------------------------------------- animation

    private static final RawAnimation SPAWN_A = RawAnimation.begin().thenPlay("spawn").thenLoop("idle");

    @Override
    protected PlayState base(AnimationState<CurseEntity> st) {
        if (!isDeadOrDying() && tickCount < SPAWN_T) return st.setAndContinue(SPAWN_A);
        return super.base(st);
    }
}
