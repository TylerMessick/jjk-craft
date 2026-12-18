package com.tylermessick.jjkcraft.domain;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.anim.JjkAnimations;
import com.tylermessick.jjkcraft.cinematic.CinematicData;
import com.tylermessick.jjkcraft.cinematic.CinematicLock;
import com.tylermessick.jjkcraft.combat.EpicFightBridge;
import com.tylermessick.jjkcraft.combat.Freeze;
import com.tylermessick.jjkcraft.config.JjkConfig;
import com.tylermessick.jjkcraft.core.CeMath;
import com.tylermessick.jjkcraft.core.CeSystem;
import com.tylermessick.jjkcraft.core.ModAttachments;
import com.tylermessick.jjkcraft.core.SorcererData;
import com.tylermessick.jjkcraft.data.DomainDef;
import com.tylermessick.jjkcraft.entity.domain.BarrierEntity;
import com.tylermessick.jjkcraft.move.Fx;
import com.tylermessick.jjkcraft.move.Moves;
import com.tylermessick.jjkcraft.net.S2CCastEnd;
import com.tylermessick.jjkcraft.net.S2CDomainState;
import com.tylermessick.jjkcraft.registry.ModRegistries;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * One Domain Expansion, from the cast to the collapse (Build spec section 5, Domain lifecycle):
 * <pre>
 * CASTING 12t (sign; terrain copied into the cell meanwhile) --clash rule--> CLASH (see {@link Clash})
 * CASTING --done--> BUILDING 20t: occupants moved into the cell keeping their offsets, barrier shells close
 * BUILDING --> ACTIVE: sure-hit every interval_t on each occupant no counter blocks; domainDuration timer
 * ACTIVE --timer | barrier hp 0 | owner dead / gone / technique changed | server stop--> COLLAPSE:
 *   everyone back to their entry spot, owner burnout, broken barrier stuns the owner 40t, the cell is wiped
 * </pre>
 * Open domains run in place at radius 40 with no barrier; incomplete ones in place at domainRadius with no barrier;
 * their occupants are whoever stands in range.
 */
public final class DomainInstance implements DomainView {
    public static final int CAST_T = 12, BUILD_T = 20, COLLAPSE_T = 20, STUN_T = 40, OPEN_RADIUS = 40;
    public static final float INTERRUPT_HP_FRACTION = 0.25f, INTERRUPT_REFUND = 0.5f;
    static final String RETURN_TAG = "jjkcraft_domain_return";

    public enum End { TIMER, BROKEN, OWNER_DEAD, OWNER_GONE, TECHNIQUE, SERVER_STOP, COMMAND, CLASH_LOST, CLASH_TIE, INTERRUPTED, RELEASED }

    /** Someone moved into the cell: where to put them back. */
    static final class Occupant {
        Entity entity;
        final UUID uuid;
        final ResourceKey<Level> entryDim;
        final Vec3 entryPos;
        final float yRot, xRot;

        Occupant(Entity e, ResourceKey<Level> dim, Vec3 pos) {
            entity = e; uuid = e.getUUID(); entryDim = dim; entryPos = pos; yRot = e.getYRot(); xRot = e.getXRot();
        }
    }

    private static int nextId = 1;

    public final int id = nextId++;
    public final long uid = new java.util.Random().nextLong();
    final DomainDef def;
    LivingEntity owner;
    final UUID ownerId;
    final boolean ownerIsPlayer;
    final int grade, mastery, refinement;
    /** Mob casters' clash press accuracy (Build spec: 0.5 .. 0.9 by grade). */
    final float accuracy;
    final float radius;
    final String type;
    int phase = S2CDomainState.CASTING;
    long phaseStart;
    final long castStart;
    long activeStart, endTick;
    int duration;
    float ceSpent;
    boolean released;
    @Nullable Clash clash;
    /** Phase to go back to after a clash this (already built) domain wins. */
    int phaseBeforeClash;
    long clashStartedAt;
    End endReason;

    ServerLevel world;
    Vec3 center;
    BlockPos centerBlock;
    @Nullable DomainCells.Cell cell;
    @Nullable DomainCells.Copy copy;
    @Nullable BarrierEntity outer, inner;
    float outerHp, innerHp;
    @Nullable Occupant ownerOcc;
    final List<Occupant> occupants = new ArrayList<>();
    /** Players who were sent this domain's state and must get NONE when it ends or they leave. */
    final Set<UUID> told = new HashSet<>();
    /** Entities forced in by a clash win (the loser), captured whatever their distance. */
    final List<LivingEntity> forced = new ArrayList<>();
    private boolean sureHitStarted, sureHitFailed;

    DomainInstance(LivingEntity owner, DomainDef def, int grade, int mastery, float accuracy, long now) {
        this.owner = owner;
        this.ownerId = owner.getUUID();
        this.ownerIsPlayer = owner instanceof Player;
        this.def = def;
        this.grade = CeMath.clampGrade(grade);
        this.mastery = Math.max(0, Math.min(5, mastery));
        this.refinement = CeMath.refinement(def.baseRefinement(), this.grade, this.mastery);
        this.accuracy = accuracy;
        this.type = def.type();
        this.radius = "open".equals(type) ? OPEN_RADIUS : CeMath.domainRadius(this.grade, this.mastery);
        this.castStart = now;
        this.phaseStart = now;
        this.world = (ServerLevel) owner.level();
        this.center = owner.position();
        this.centerBlock = BlockPos.containing(center);
        this.outerHp = def.barrierHp().outside();
        this.innerHp = def.barrierHp().inside();
    }

    public boolean closed() {
        return "closed".equals(type);
    }

    public int phase() {
        return phase;
    }

    public int refinement() {
        return refinement;
    }

    public String domainId() {
        return def.id();
    }

    // ---------------------------------------------------------------- accessors (commands, tests, HUD)

    public Vec3 centerInWorld() {
        return center;
    }

    public ServerLevel worldLevel() {
        return world;
    }

    @Nullable
    public BarrierEntity outerBarrier() {
        return outer;
    }

    @Nullable
    public BarrierEntity innerBarrier() {
        return inner;
    }

    public float outerHp() {
        return outerHp;
    }

    public float innerHp() {
        return innerHp;
    }

    @Nullable
    public End endReason() {
        return endReason;
    }

    @Nullable
    public DomainCells.Cell cell() {
        return cell;
    }

    /** Sets the time left of an ACTIVE domain (or the duration it will have once ACTIVE). */
    public void setRemaining(int ticks) {
        if (phase == S2CDomainState.ACTIVE) {
            endTick = world.getGameTime() + ticks;
            sendAll();
        } else duration = ticks;
    }

    // ---------------------------------------------------------------- DomainView

    @Override
    public DomainDef def() {
        return def;
    }

    @Override
    public LivingEntity owner() {
        return owner;
    }

    @Override
    public ServerLevel level() {
        return closed() && cell != null && phase >= S2CDomainState.BUILDING && phase != S2CDomainState.COLLAPSE ? cell.level : world;
    }

    @Override
    public Vec3 center() {
        return closed() && cell != null && phase >= S2CDomainState.BUILDING && phase != S2CDomainState.COLLAPSE ? cellCenter() : center;
    }

    @Override
    public float radius() {
        return radius;
    }

    @Override
    public long startTick() {
        return castStart;
    }

    @Override
    public long endTick() {
        return phase == S2CDomainState.CASTING ? castStart + CAST_T : endTick;
    }

    @Override
    public List<LivingEntity> occupants() {
        List<LivingEntity> out = new ArrayList<>();
        for (Occupant o : occupants) if (o.entity instanceof LivingEntity le && le.isAlive() && !le.isRemoved()) out.add(le);
        return out;
    }

    Vec3 cellCenter() {
        return toCell(center);
    }

    Vec3 toCell(Vec3 worldPos) {
        return worldPos.subtract(centerBlock.getX(), centerBlock.getY(), centerBlock.getZ())
                .add(cell.origin.getX(), cell.origin.getY(), cell.origin.getZ());
    }

    Vec3 toWorld(Vec3 cellPos) {
        return cellPos.subtract(cell.origin.getX(), cell.origin.getY(), cell.origin.getZ())
                .add(centerBlock.getX(), centerBlock.getY(), centerBlock.getZ());
    }

    boolean hasMember(Entity e) {
        if (e == null) return false;
        if (e.getUUID().equals(ownerId)) return true;
        for (Occupant o : occupants) if (o.uuid.equals(e.getUUID())) return true;
        return false;
    }

    boolean hasOccupant(Entity e) {
        for (Occupant o : occupants) if (o.uuid.equals(e.getUUID())) return true;
        return false;
    }

    // ---------------------------------------------------------------- CASTING

    /** Starts the cast: sign, clip, sound, terrain copy into a fresh cell (closed domains). */
    void beginCasting(long now) {
        phase = S2CDomainState.CASTING;
        phaseStart = now;
        int seed = (int) (now * 31L + owner.getId() * 7919L);
        if (owner instanceof ServerPlayer sp) {
            PacketDistributor.sendToPlayersTrackingEntityAndSelf(sp, new com.tylermessick.jjkcraft.net.S2CCastStart(sp.getId(), "domain_expansion", seed, true, false));
        }
        PacketDistributor.sendToPlayersTrackingEntity(owner, new com.tylermessick.jjkcraft.net.S2CDomainCast(owner.getId(), def.id(), seed));
        if (owner instanceof ServerPlayer sp) PacketDistributor.sendToPlayer(sp, new com.tylermessick.jjkcraft.net.S2CDomainCast(owner.getId(), def.id(), seed));
        JjkAnimations.play(owner, "sign_summon");
        Moves.play(owner, "jjkcraft:domain.cast", 1.2f, 1f);
        Fx.root(owner, CAST_T + 2);
        if (closed()) {
            cell = DomainCells.allocate(world, centerBlock, (int) Math.ceil(radius));
            copy = DomainCells.copy(world, centerBlock, cell, (int) Math.ceil(radius));
        }
        sendAll();
    }

    /** Cancels a domain that never built (released key, interrupt, lost or tied clash, owner gone). */
    void cancel(End why, float refund, boolean burnout, long now) {
        endReason = why;
        if (cell != null) {
            DomainCells.release(cell);
            cell = null;
        }
        SorcererData d = ownerData();
        if (d != null) {
            if (refund > 0) d.ce = Math.min(CeSystem.maxCe(d), d.ce + ceSpent * refund);
            if (burnout) d.burnoutUntil = now + CeMath.burnoutTicks(d.gradeIndex);
            if (owner instanceof ServerPlayer sp) CeSystem.sync(sp, true);
        }
        if (owner instanceof ServerPlayer sp && !sp.isRemoved()) {
            int r = why == End.INTERRUPTED || why == End.RELEASED || why == End.CLASH_LOST || why == End.CLASH_TIE ? S2CCastEnd.INTERRUPTED : S2CCastEnd.CLEANUP;
            PacketDistributor.sendToPlayersTrackingEntityAndSelf(sp, new S2CCastEnd(sp.getId(), "domain_expansion", r));
            JjkAnimations.stop(sp, "sign_summon");
        }
        phase = S2CDomainState.NONE;
        sendNoneToAll();
    }

    // ---------------------------------------------------------------- BUILDING

    /** CASTING (or a won clash) -> BUILDING: capture, cinematic, barrier shells, move everyone into the cell. */
    void beginBuilding(long now) {
        phase = S2CDomainState.BUILDING;
        phaseStart = now;
        if (copy != null) {
            while (!copy.step(Integer.MAX_VALUE)) { /* finish the copy now */ }
        }
        if (owner instanceof ServerPlayer sp) {
            PacketDistributor.sendToPlayersTrackingEntityAndSelf(sp, new S2CCastEnd(sp.getId(), "domain_expansion", S2CCastEnd.FINISHED));
        }
        List<LivingEntity> caught = capture();
        String cine = def.cinematic().orElse(null);
        if (cine != null && CinematicData.exists(cine)) {
            List<Entity> parts = new ArrayList<>(caught);
            CinematicLock.begin(cine, owner, parts, () -> {});
        }
        Moves.play(world, center.add(0, 1, 0), "jjkcraft:domain.barrier_close", 2.5f, 1f);
        if (closed()) {
            outer = spawnBarrier(world, center, false, now);
            ownerOcc = new Occupant(owner, world.dimension(), owner.position());
            Entity mo = DomainManager.move(owner, cell.level, toCell(owner.position()), owner.getYRot(), owner.getXRot());
            ownerOcc.entity = mo;
            if (mo instanceof LivingEntity le) owner = le;
            mark(mo);
            for (LivingEntity e : caught) {
                Occupant o = new Occupant(e, world.dimension(), e.position());
                Entity m = DomainManager.move(e, cell.level, toCell(e.position()), e.getYRot(), e.getXRot());
                o.entity = m;
                occupants.add(o);
                mark(m);
            }
            inner = spawnBarrier(cell.level, cellCenter(), true, now);
            Moves.play(cell.level, cellCenter().add(0, 1, 0), "jjkcraft:domain.barrier_close", 2.5f, 1f);
        } else {
            for (LivingEntity e : caught) occupants.add(new Occupant(e, world.dimension(), e.position()));
        }
        forced.clear();
        sendAll();
    }

    /** Everyone the domain takes in: living entities within the radius, players first, capped, plus anyone forced in. */
    List<LivingEntity> capture() {
        int cap = JjkConfig.SERVER_SPEC.isLoaded() ? JjkConfig.MAX_DOMAIN_OCCUPANTS.get() : 16;
        AABB box = new AABB(center, center).inflate(radius);
        List<LivingEntity> in = new ArrayList<>(world.getEntitiesOfClass(LivingEntity.class, box, e -> capturable(e)
                && e.position().add(0, e.getBbHeight() * 0.5, 0).distanceToSqr(center) <= radius * radius));
        in.sort(Comparator.<LivingEntity>comparingInt(e -> e instanceof Player ? 0 : 1).thenComparingDouble(e -> e.distanceToSqr(center)));
        List<LivingEntity> out = new ArrayList<>();
        for (LivingEntity f : forced) if (capturable(f) && !out.contains(f)) out.add(f);
        for (LivingEntity e : in) {
            if (out.size() >= cap) break;
            if (!out.contains(e)) out.add(e);
        }
        return out;
    }

    boolean capturable(LivingEntity e) {
        if (e == owner || e.getUUID().equals(ownerId) || !e.isAlive() || e.isRemoved() || e.isSpectator()) return false;
        if (e instanceof ArmorStand) return false;
        if (e.level() != world) return false;
        DomainInstance other = DomainManager.memberOf(e);
        return other == null || other == this;
    }

    private BarrierEntity spawnBarrier(ServerLevel level, Vec3 at, boolean innerSide, long now) {
        BarrierEntity b = ModRegistries.DOMAIN_BARRIER.get().create(level);
        if (b == null) return null;
        b.moveTo(at.x, at.y, at.z, 0, 0);
        b.setDomainId(def.id());
        b.setRadius(radius);
        b.setHpFraction(1f);
        b.setOwnerId(owner.getId());
        b.setInner(innerSide);
        b.setPhase(S2CDomainState.BUILDING, (int) now);
        b.domainUid = uid;
        level.addFreshEntity(b);
        return b;
    }

    /** Remembers where a player goes back to if they log out inside (returned on their next login). */
    void mark(Entity e) {
        if (!(e instanceof ServerPlayer sp) || sp instanceof net.neoforged.neoforge.common.util.FakePlayer) return;
        Occupant o = e.getUUID().equals(ownerId) ? ownerOcc : null;
        if (o == null) for (Occupant x : occupants) if (x.uuid.equals(e.getUUID())) o = x;
        if (o == null) {
            // marked before being added (the owner): use the world spot
            o = ownerOcc;
        }
        if (o == null) return;
        CompoundTag t = new CompoundTag();
        t.putString("dim", o.entryDim.location().toString());
        t.putDouble("x", o.entryPos.x);
        t.putDouble("y", o.entryPos.y);
        t.putDouble("z", o.entryPos.z);
        t.putFloat("yRot", o.yRot);
        t.putFloat("xRot", o.xRot);
        t.putLong("uid", uid);
        sp.getPersistentData().put(RETURN_TAG, t);
    }

    /** A counter-domain that won from inside a built domain takes over that domain's place in the world. */
    void relocate(ServerLevel newWorld, Vec3 newCenter) {
        if (cell != null) DomainCells.release(cell);
        cell = null;
        copy = null;
        world = newWorld;
        center = newCenter;
        centerBlock = BlockPos.containing(newCenter);
        if (closed()) {
            cell = DomainCells.allocate(world, centerBlock, (int) Math.ceil(radius));
            copy = DomainCells.copy(world, centerBlock, cell, (int) Math.ceil(radius));
        }
    }

    /** Brings {@code e} into this built domain (a clash loser): into the cell for closed types, a little inside the shell. */
    void pullIn(LivingEntity e) {
        if (!closed() || cell == null) {
            occupants.add(new Occupant(e, e.level().dimension(), e.position()));
            if (e instanceof ServerPlayer sp) send(sp);
            return;
        }
        Occupant o = new Occupant(e, e.level().dimension(), e.position());
        Vec3 rel = e.level() == world ? e.position().subtract(center) : new Vec3(radius * 0.5, 0, 0);
        double max = radius * 0.6;
        Vec3 flat = new Vec3(rel.x, 0, rel.z);
        if (flat.length() > max) flat = flat.normalize().scale(max);
        Vec3 want = cellCenter().add(flat.x, 0, flat.z);
        Entity m = DomainManager.move(e, cell.level, DomainManager.safeSpot(cell.level, e, want), e.getYRot(), e.getXRot());
        o.entity = m;
        occupants.add(o);
        mark(m);
        if (m instanceof ServerPlayer sp) send(sp);
    }

    // ---------------------------------------------------------------- ACTIVE

    void beginActive(long now) {
        phase = S2CDomainState.ACTIVE;
        phaseStart = now;
        activeStart = now;
        endTick = now + duration;
        setBarrierPhase(S2CDomainState.ACTIVE, now);
        SorcererData d = ownerData();
        if (d != null) {
            d.domainCasts++;
            DomainManager.recomputeMastery(d);
            if (owner instanceof ServerPlayer sp) CeSystem.sync(sp, true);
        }
        try {
            SureHits.get(def.sureHit().executor()).start(this, def.sureHit().params());
            sureHitStarted = true;
        } catch (Throwable t) {
            sureHitFailed(t);
        }
        sendAll();
    }

    void setBarrierPhase(int p, long now) {
        if (outer != null && !outer.isRemoved()) outer.setPhase(p, (int) now);
        if (inner != null && !inner.isRemoved()) inner.setPhase(p, (int) now);
    }

    private void sureHitFailed(Throwable t) {
        if (!sureHitFailed) JjkCraft.LOG.error("sure-hit '{}' of domain {} failed", def.sureHit().executor(), def.id(), t);
        sureHitFailed = true;
    }

    void tickActive(long now) {
        if (!closed()) trackInPlace(now);
        if (sureHitFailed) return;
        SureHit sh = SureHits.get(def.sureHit().executor());
        int interval = Math.max(1, def.sureHit().intervalT());
        try {
            if ((now - activeStart) % interval == 0) {
                for (LivingEntity o : occupants()) {
                    if (!Counters.blocksSureHit(o, owner)) sh.apply(this, o, def.sureHit().params());
                }
            }
            sh.tick(this, def.sureHit().params());
        } catch (Throwable t) {
            sureHitFailed(t);
        }
    }

    /** Open and incomplete domains: occupants are whoever stands in range now; tell players who enter or leave. */
    void trackInPlace(long now) {
        AABB box = new AABB(center, center).inflate(radius);
        List<LivingEntity> in = world.getEntitiesOfClass(LivingEntity.class, box, e -> capturable(e)
                && e.position().distanceToSqr(center) <= radius * radius);
        Set<UUID> ids = new HashSet<>();
        for (LivingEntity e : in) ids.add(e.getUUID());
        occupants.removeIf(o -> {
            boolean gone = !ids.contains(o.uuid);
            if (gone && o.entity instanceof ServerPlayer sp) sendNone(sp);
            return gone;
        });
        for (LivingEntity e : in) {
            if (hasOccupant(e)) continue;
            occupants.add(new Occupant(e, world.dimension(), e.position()));
            if (e instanceof ServerPlayer sp) send(sp);
        }
    }

    /** Barrier shells: nobody gets out of the cell, nobody gets into the cast site; projectiles hit the shell. */
    void enforceShells(long now) {
        if (!closed()) return;
        if (cell != null && inner != null) {
            Vec3 c = cellCenter();
            AABB box = new AABB(c, c).inflate(radius + 6);
            for (Entity e : cell.level.getEntities((Entity) null, box, x -> !(x instanceof BarrierEntity))) {
                if (e instanceof Projectile pr) {
                    projectileAtShell(pr, c, true, now);
                    continue;
                }
                if (!(e instanceof LivingEntity || e instanceof ItemEntity) || e.isSpectator()) continue;
                keepInside(e, c);
            }
        }
        if (outer != null) {
            AABB box = new AABB(center, center).inflate(radius + 6);
            for (Entity e : world.getEntities((Entity) null, box, x -> !(x instanceof BarrierEntity))) {
                if (e instanceof Projectile pr) {
                    projectileAtShell(pr, center, false, now);
                    continue;
                }
                if (!(e instanceof LivingEntity) || e.isSpectator()) continue;
                keepOutside(e, center);
            }
        }
    }

    private void keepInside(Entity e, Vec3 c) {
        Vec3 mid = e.position().add(0, e.getBbHeight() * 0.5, 0);
        double max = radius - (e.getBbWidth() * 0.5 + 0.35);
        Vec3 d = mid.subtract(c);
        double len = d.length();
        if (len <= max || len < 1e-4) return;
        Vec3 n = d.scale(1 / len);
        Vec3 to = c.add(n.scale(max)).subtract(0, e.getBbHeight() * 0.5, 0);
        Vec3 v = e.getDeltaMovement();
        double out = v.dot(n);
        if (out > 0) e.setDeltaMovement(v.subtract(n.scale(out * 1.4)));
        Fx.teleport(e, to);
    }

    private void keepOutside(Entity e, Vec3 c) {
        Vec3 mid = e.position().add(0, e.getBbHeight() * 0.5, 0);
        double min = radius + e.getBbWidth() * 0.5 + 0.35;
        Vec3 d = mid.subtract(c);
        double len = d.length();
        if (len >= min) return;
        Vec3 n = len < 1e-4 ? new Vec3(1, 0, 0) : d.scale(1 / len);
        if (len < radius - 2) {
            // stuck inside (over the occupant cap, or arrived through blocks): out over the top of the shell
            n = new Vec3(n.x, Math.max(0.2, n.y), n.z).normalize();
        }
        Vec3 to = c.add(n.scale(min)).subtract(0, e.getBbHeight() * 0.5, 0);
        Vec3 v = e.getDeltaMovement();
        double in = v.dot(n);
        if (in < 0) e.setDeltaMovement(v.subtract(n.scale(in * 1.4)));
        Fx.teleport(e, to);
    }

    private void projectileAtShell(Projectile pr, Vec3 c, boolean innerSide, long now) {
        Vec3 prev = new Vec3(pr.xo, pr.yo, pr.zo);
        double r2 = (double) radius * radius;
        boolean wasIn = prev.distanceToSqr(c) < r2, isIn = pr.position().distanceToSqr(c) < r2;
        if (wasIn == isIn) return;
        // crossing the shell: the shell takes the hit and the projectile drops off it
        boolean fromInside = wasIn;
        if (fromInside == innerSide) {
            float dmg = pr instanceof AbstractArrow a ? (float) (a.getDeltaMovement().length() * a.getBaseDamage()) : 2f;
            DomainManager.hitBarrier(innerSide ? inner : outer, dmg, pr.getOwner(), now);
        }
        pr.setPos(prev);
        pr.setDeltaMovement(pr.getDeltaMovement().scale(-0.1));
        pr.hurtMarked = true;
    }

    // ---------------------------------------------------------------- COLLAPSE

    /** ACTIVE/BUILDING -> COLLAPSE: everyone home, burnout, stun on a broken barrier, the cell released. */
    void collapse(End why, long now) {
        if (phase == S2CDomainState.COLLAPSE || phase == S2CDomainState.NONE) return;
        endReason = why;
        if (owner != null) com.tylermessick.jjkcraft.cinematic.CinematicLock.stop(owner); // (domain content hook) the expansion cinematic ends with it
        if (sureHitStarted) {
            try {
                SureHits.get(def.sureHit().executor()).stop(this, def.sureHit().params());
            } catch (Throwable t) {
                sureHitFailed(t);
            }
            sureHitStarted = false;
        }
        returnEveryone();
        if (inner != null) inner.discard();
        inner = null;
        if (cell != null) {
            DomainCells.release(cell);
        }
        phase = S2CDomainState.COLLAPSE;
        phaseStart = now;
        if (outer != null) outer.setPhase(S2CDomainState.COLLAPSE, (int) now);
        Vec3 at = center.add(0, 1, 0);
        if (why == End.BROKEN) Moves.play(world, at, "jjkcraft:domain.barrier_break", 3f, 1f);
        else Moves.play(world, at, "jjkcraft:domain.collapse", 2.5f, 1f);
        SorcererData d = ownerData();
        boolean ownerHere = owner != null && owner.isAlive() && !owner.isRemoved();
        if (d != null && why != End.SERVER_STOP) {
            d.burnoutUntil = Math.max(d.burnoutUntil, now + CeMath.burnoutTicks(d.gradeIndex));
            if (owner instanceof ServerPlayer sp && ownerHere) CeSystem.sync(sp, true);
        }
        if (why == End.BROKEN && ownerHere) stun(owner, now);
        sendAll();
    }

    static void stun(LivingEntity e, long now) {
        Freeze.hold(e, now + STUN_T, Freeze.Kind.HITSTOP);
        Fx.root(e, STUN_T);
        EpicFightBridge.stagger(e, STUN_T / 20f);
    }

    /** Puts the owner, every occupant and anything else alive or dropped in the cell back where it belongs. */
    void returnEveryone() {
        if (!closed() || cell == null) return;
        List<Occupant> all = new ArrayList<>(occupants);
        if (ownerOcc != null) all.add(0, ownerOcc);
        for (Occupant o : all) {
            Entity e = o.entity;
            if (e == null || e.isRemoved() || !e.isAlive()) continue;
            // an owner logging out is saved where they stand and comes back on their next login (RETURN_TAG)
            if (o == ownerOcc && endReason == End.OWNER_GONE) continue;
            if (e.level() != cell.level || !cell.box().inflate(8).contains(e.position())) continue;
            ServerLevel to = world.getServer().getLevel(o.entryDim);
            if (to == null) to = world;
            Vec3 safe = DomainManager.safeSpot(to, e, o.entryPos);
            Entity moved = DomainManager.move(e, to, safe, e.getYRot(), e.getXRot());
            o.entity = moved;
            if (o == ownerOcc && moved instanceof LivingEntity le) owner = le;
            if (moved instanceof ServerPlayer sp) sp.getPersistentData().remove(RETURN_TAG);
        }
        // strays: summons made inside, drops, anything that was not an occupant goes back by its offset
        for (Entity e : cell.level.getEntities((Entity) null, cell.box(), x -> !(x instanceof BarrierEntity))) {
            if (e instanceof Projectile) {
                e.discard();
                continue;
            }
            if (!(e instanceof LivingEntity || e instanceof ItemEntity || e instanceof net.minecraft.world.entity.ExperienceOrb)) {
                e.discard();
                continue;
            }
            if (e instanceof ServerPlayer sp && sp.getPersistentData().contains(RETURN_TAG)) {
                DomainManager.returnByTag(sp);
                continue;
            }
            Vec3 back = toWorld(e.position());
            DomainManager.move(e, world, DomainManager.safeSpot(world, e, back), e.getYRot(), e.getXRot());
        }
    }

    // ---------------------------------------------------------------- tick

    void tick(long now) {
        switch (phase) {
            case S2CDomainState.CASTING -> {
                if (!ownerValid()) {
                    cancel(End.OWNER_GONE, 0, false, now);
                    return;
                }
                if (copy != null && !copy.done()) copy.step(DomainCells.copyBudget());
                if (released && ownerIsPlayer) {
                    cancel(End.RELEASED, 1f, false, now);
                    return;
                }
                if (owner instanceof Player) Fx.root(owner, 3);
                if (now - phaseStart >= CAST_T) beginBuilding(now);
            }
            case S2CDomainState.CLASH -> {
                if (owner != null) Fx.root(owner, 3);
            }
            case S2CDomainState.BUILDING -> {
                if (!ownerValid()) {
                    collapse(ownerEnd(), now);
                    return;
                }
                if (!closed()) trackInPlace(now);
                dropGone();
                enforceShells(now);
                if (now - phaseStart >= BUILD_T) beginActive(now);
            }
            case S2CDomainState.ACTIVE -> {
                if (!ownerValid()) {
                    collapse(ownerEnd(), now);
                    return;
                }
                dropGone();
                enforceShells(now);
                tickActive(now);
                if (now >= endTick) collapse(End.TIMER, now);
            }
            case S2CDomainState.COLLAPSE -> {
                if (now - phaseStart >= COLLAPSE_T) {
                    if (outer != null) outer.discard();
                    outer = null;
                    phase = S2CDomainState.NONE;
                    sendNoneToAll();
                }
            }
            default -> {
            }
        }
    }

    private End ownerEnd() {
        if (owner == null || owner.isRemoved()) return owner != null && owner.isDeadOrDying() ? End.OWNER_DEAD : End.OWNER_GONE;
        if (!owner.isAlive()) return End.OWNER_DEAD;
        return End.TECHNIQUE;
    }

    /** The owner is still here, alive and holding the technique the domain belongs to. */
    boolean ownerValid() {
        if (owner == null || owner.isRemoved() || !owner.isAlive()) return false;
        if (owner instanceof ServerPlayer sp && !(sp instanceof net.neoforged.neoforge.common.util.FakePlayer)
                && sp.server.getPlayerList().getPlayer(sp.getUUID()) == null) return false;
        SorcererData d = ownerData();
        return d == null || d.technique != null && d.technique.getPath().equals(def.technique());
    }

    /** Occupants who died, left the server or left the cell by other means are no longer in the domain. */
    private void dropGone() {
        occupants.removeIf(o -> {
            Entity e = o.entity;
            boolean gone = e == null || e.isRemoved() || !e.isAlive();
            if (!gone && closed() && cell != null && e.level() != cell.level) gone = true;
            if (gone && e instanceof ServerPlayer sp && !sp.isRemoved()) sendNone(sp);
            return gone;
        });
    }

    @Nullable
    SorcererData ownerData() {
        return owner instanceof Player p ? p.getData(ModAttachments.SORCERER) : null;
    }

    // ---------------------------------------------------------------- S2C_DomainState

    S2CDomainState stateFor(ServerPlayer viewer) {
        boolean inCell = closed() && cell != null && viewer.level() == cell.level && phase != S2CDomainState.COLLAPSE;
        Vec3 c = inCell ? cellCenter() : center;
        return new S2CDomainState(phase, def.id(), def.interior(), owner == null ? -1 : owner.getId(), c.x, c.y, c.z, radius,
                castStart, endTick());
    }

    void send(ServerPlayer p) {
        if (p instanceof net.neoforged.neoforge.common.util.FakePlayer) return;
        told.add(p.getUUID());
        PacketDistributor.sendToPlayer(p, stateFor(p));
    }

    void sendNone(ServerPlayer p) {
        if (p instanceof net.neoforged.neoforge.common.util.FakePlayer) return;
        told.remove(p.getUUID());
        PacketDistributor.sendToPlayer(p, S2CDomainState.none());
    }

    /** The current phase to the owner and every occupant (and anyone told before who is still around). */
    void sendAll() {
        Set<UUID> sent = new HashSet<>();
        if (owner instanceof ServerPlayer sp && !sp.isRemoved()) {
            send(sp);
            sent.add(sp.getUUID());
        }
        for (Occupant o : occupants) {
            if (o.entity instanceof ServerPlayer sp && !sp.isRemoved()) {
                send(sp);
                sent.add(sp.getUUID());
            }
        }
        for (UUID u : new ArrayList<>(told)) {
            if (sent.contains(u)) continue;
            ServerPlayer sp = world.getServer().getPlayerList().getPlayer(u);
            if (sp != null) send(sp);
        }
    }

    void sendNoneToAll() {
        for (UUID u : new ArrayList<>(told)) {
            ServerPlayer sp = world.getServer().getPlayerList().getPlayer(u);
            if (sp != null) sendNone(sp);
        }
        told.clear();
    }

    @Override
    public String toString() {
        return def.id() + "#" + id + "[" + phaseName(phase) + " r=" + radius + " ref=" + refinement + " occ=" + occupants.size()
                + (cell != null ? " cell=" + cell.index : "") + "]";
    }

    public static String phaseName(int p) {
        return switch (p) {
            case S2CDomainState.CASTING -> "CASTING";
            case S2CDomainState.CLASH -> "CLASH";
            case S2CDomainState.BUILDING -> "BUILDING";
            case S2CDomainState.ACTIVE -> "ACTIVE";
            case S2CDomainState.COLLAPSE -> "COLLAPSE";
            default -> "NONE";
        };
    }
}
