package com.tylermessick.jjkcraft.domain;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.cinematic.CinematicLock;
import com.tylermessick.jjkcraft.combat.Freeze;
import com.tylermessick.jjkcraft.core.CeSystem;
import com.tylermessick.jjkcraft.core.ModAttachments;
import com.tylermessick.jjkcraft.core.SorcererData;
import com.tylermessick.jjkcraft.data.DomainDef;
import com.tylermessick.jjkcraft.data.JjkRegistries;
import com.tylermessick.jjkcraft.entity.domain.BarrierEntity;
import com.tylermessick.jjkcraft.move.CastPipeline;
import com.tylermessick.jjkcraft.move.CastPipeline.Reject;
import com.tylermessick.jjkcraft.move.Moves;
import com.tylermessick.jjkcraft.net.S2CCastRejected;
import com.tylermessick.jjkcraft.net.S2CDomainState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Every running domain, its server tick, and the events that end or interrupt one. Entry points for the key
 * ({@link #tryCast}), mobs and tests ({@link #cast}), the barrier ({@link #hitBarrier}) and other systems
 * ({@link #inDomainNotOwner}, {@link #memberOf}).
 */
@EventBusSubscriber(modid = JjkCraft.MOD_ID)
public final class DomainManager {
    private DomainManager() {}

    static final List<DomainInstance> ALL = new ArrayList<>();
    /** Grade index the domain_expansion move unlocks at (moves.csv: 4 = Grade 1). */
    public static final int UNLOCK_GRADE_FALLBACK = 4;

    public static List<DomainInstance> all() {
        return List.copyOf(ALL);
    }

    // ---------------------------------------------------------------- casting

    /** The domain this player's technique expands, if any. */
    public static Optional<DomainDef> domainOf(Player p) {
        SorcererData d = p.getData(ModAttachments.SORCERER);
        return Moves.technique(p.registryAccess(), d).flatMap(t -> t.domain())
                .flatMap(id -> JjkRegistries.domain(p.registryAccess(), id.contains(":") ? ResourceLocation.parse(id) : JjkCraft.id(id)));
    }

    /** A technique's own domain unlock (M5: Malevolent Shrine opens at 10 fingers instead of a grade); null = the grade rule. */
    public static java.util.function.BiFunction<ServerPlayer, DomainDef, Boolean> UNLOCK = (p, def) -> null;

    static int unlockGrade(Player p) {
        return Moves.get(p.registryAccess(), "domain_expansion").map(m -> m.unlock().grade()).orElse(UNLOCK_GRADE_FALLBACK);
    }

    /** Checks a player's Domain Expansion in the cast pipeline's order. Nothing is spent. */
    public static Reject validate(ServerPlayer p) {
        long now = p.level().getGameTime();
        SorcererData d = p.getData(ModAttachments.SORCERER);
        if (!p.isAlive() || p.isSpectator() || !d.awakened()) return Reject.STATE;
        Optional<DomainDef> def = domainOf(p);
        if (def.isEmpty()) return Reject.NOT_OWNED;
        Boolean own = UNLOCK.apply(p, def.get());
        if (own != null ? !own : d.gradeIndex < unlockGrade(p)) return Reject.LOCKED;
        if (d.burnedOut(now)) return Reject.BURNOUT;
        if (Freeze.isLocked(p) || CinematicLock.isActive(p)) return Reject.CINEMATIC;
        if (d.ce < def.get().ce()) return Reject.LOW_CE;
        if (d.simpleDomainOn || d.amplificationOn) return Reject.STATE;
        DomainInstance mine = ownedBy(p);
        if (mine != null && mine.phase != S2CDomainState.COLLAPSE) return Reject.BUSY;
        if (CastPipeline.phase(p) != null) return Reject.BUSY;
        return Reject.NONE;
    }

    /** The domain key went down: validate, spend domain.ce, start CASTING (or a clash). */
    public static Reject tryCast(ServerPlayer p) {
        Reject r = validate(p);
        if (r != Reject.NONE) {
            PacketDistributor.sendToPlayer(p, new S2CCastRejected("g", "domain_expansion", r.ordinal()));
            return r;
        }
        SorcererData d = p.getData(ModAttachments.SORCERER);
        DomainDef def = domainOf(p).orElseThrow();
        DomainInstance inst = cast(p, def, d.gradeIndex, d.domainMastery, 0f);
        inst.ceSpent = def.ce();
        d.ce = Math.max(0, d.ce - def.ce());
        inst.duration = com.tylermessick.jjkcraft.core.CeMath.domainDuration(d.ce);
        CeSystem.sync(p, true);
        return Reject.NONE;
    }

    /**
     * Starts a domain for any caster without the player checks (mobs, bosses, tests, /jjk domain). Duration is the
     * formula on the caster's current CE for players, 400t for others; callers may change {@code duration}.
     */
    public static DomainInstance cast(LivingEntity caster, DomainDef def, int grade, int mastery, float accuracy) {
        long now = caster.level().getGameTime();
        DomainInstance inst = new DomainInstance(caster, def, grade, mastery, accuracy <= 0 ? mobAccuracy(grade) : accuracy, now);
        SorcererData d = caster instanceof Player p ? p.getData(ModAttachments.SORCERER) : null;
        inst.duration = com.tylermessick.jjkcraft.core.CeMath.domainDuration(d == null ? 0 : d.ce);
        ALL.add(inst);
        inst.beginCasting(now);
        Clash.maybeStart(inst, now);
        JjkCraft.LOG.info("domain {} cast by {} at {} (clash {})", inst, caster.getName().getString(), caster.blockPosition(),
                inst.clash == null ? "none" : inst.clash.id);
        return inst;
    }

    /** Mobs and bosses press clash beats with a fixed accuracy by grade: 0.5 at Grade 4 up to 0.9 at Special. */
    public static float mobAccuracy(int grade) {
        return 0.5f + 0.08f * com.tylermessick.jjkcraft.core.CeMath.clampGrade(grade);
    }

    /** The domain key came up: a cast that has not finished its 12 ticks (and is not clashing) is called off. */
    public static void release(ServerPlayer p) {
        DomainInstance i = ownedBy(p);
        if (i != null && i.phase == S2CDomainState.CASTING && i.clash == null) i.released = true;
    }

    // ---------------------------------------------------------------- queries

    @Nullable
    public static DomainInstance ownedBy(Entity e) {
        for (DomainInstance i : ALL) if (i.ownerId.equals(e.getUUID()) && i.phase != S2CDomainState.NONE) return i;
        return null;
    }

    /** The domain {@code e} is the owner or an occupant of (built or in range), or null. */
    @Nullable
    public static DomainInstance memberOf(Entity e) {
        for (DomainInstance i : ALL) {
            if (i.phase == S2CDomainState.NONE || i.phase == S2CDomainState.COLLAPSE) continue;
            if (i.hasMember(e)) return i;
        }
        return null;
    }

    /** regen x0.25: inside someone else's built domain (Build spec section 3, inDomainNotOwner). */
    public static boolean inDomainNotOwner(Player p) {
        for (DomainInstance i : ALL) {
            if (i.phase != S2CDomainState.BUILDING && i.phase != S2CDomainState.ACTIVE) continue;
            if (!i.ownerId.equals(p.getUUID()) && i.hasOccupant(p)) return true;
        }
        return false;
    }

    @Nullable
    static DomainInstance byUid(long uid) {
        for (DomainInstance i : ALL) if (i.uid == uid) return i;
        return null;
    }

    // ---------------------------------------------------------------- tick

    @SubscribeEvent
    static void onServerTick(ServerTickEvent.Post e) {
        DomainCells.tick();
        if (ALL.isEmpty()) return;
        for (DomainInstance i : new ArrayList<>(ALL)) {
            long now = i.world.getGameTime();
            try {
                i.tick(now);
            } catch (Throwable t) {
                JjkCraft.LOG.error("domain {} failed; collapsing it", i, t);
                try {
                    if (i.phase == S2CDomainState.CASTING) i.cancel(DomainInstance.End.COMMAND, 0, false, now);
                    else i.collapse(DomainInstance.End.COMMAND, now);
                } catch (Throwable ignored) {
                    i.phase = S2CDomainState.NONE;
                }
            }
        }
        Clash.tickAll();
        ALL.removeIf(i -> i.phase == S2CDomainState.NONE);
    }

    /** Ends a domain now, whatever its phase (commands, tests). */
    public static void end(DomainInstance i, DomainInstance.End why) {
        long now = i.world.getGameTime();
        if (i.clash != null) i.clash.abort();
        if (i.phase == S2CDomainState.CASTING || i.phase == S2CDomainState.CLASH && i.activeStart == 0) i.cancel(why, 0, false, now);
        else i.collapse(why, now);
    }

    /** Runs a domain to the end of its collapse at once (tests, server stop). */
    public static void finish(DomainInstance i) {
        end(i, DomainInstance.End.COMMAND);
        if (i.phase == S2CDomainState.COLLAPSE) {
            if (i.outer != null) i.outer.discard();
            i.outer = null;
            i.phase = S2CDomainState.NONE;
            i.sendNoneToAll();
        }
        ALL.remove(i);
    }

    // ---------------------------------------------------------------- barrier

    /** Damage to a barrier shell: the outer shell counts hits from outside, the inner shell hits from inside. */
    public static void hitBarrier(@Nullable BarrierEntity b, float amount, @Nullable Entity attacker, long now) {
        if (b == null || amount <= 0) return;
        DomainInstance i = byUid(b.domainUid);
        if (i == null || (i.phase != S2CDomainState.ACTIVE && i.phase != S2CDomainState.BUILDING)) return;
        float max;
        if (b.inner()) {
            i.innerHp = Math.max(0, i.innerHp - amount);
            max = i.def.barrierHp().inside();
            b.setHpFraction(max <= 0 ? 0 : i.innerHp / max);
        } else {
            i.outerHp = Math.max(0, i.outerHp - amount);
            max = i.def.barrierHp().outside();
            b.setHpFraction(max <= 0 ? 0 : i.outerHp / max);
        }
        Vec3 at = attacker != null ? attacker.position().add(0, attacker.getBbHeight() * 0.6, 0) : b.position();
        Moves.play(b.level(), at, "jjkcraft:domain.barrier_hit", 1.2f, 0.9f + b.level().random.nextFloat() * 0.2f);
        if (i.innerHp <= 0 || i.outerHp <= 0) i.collapse(DomainInstance.End.BROKEN, now);
    }

    /** True when no running domain owns {@code b} (left over after a crash or a missed cleanup). */
    public static boolean barrierOrphan(BarrierEntity b) {
        DomainInstance i = byUid(b.domainUid);
        return i == null || i.phase == S2CDomainState.NONE || (b.inner() ? i.inner != b : i.outer != b);
    }

    /** Which side of a shell {@code e} stands on decides whether its hit counts on that shell. */
    static boolean onHittingSide(BarrierEntity b, Entity e) {
        double d = e.position().add(0, e.getBbHeight() * 0.5, 0).distanceTo(b.position());
        return b.inner() ? d < b.radius() : d > b.radius();
    }

    /** C2S_BarrierHit: a melee swing at a shell, checked for reach on the server; damage = the player's attack. */
    public static void onMeleeBarrier(ServerPlayer p, int id) {
        if (!(p.level().getEntity(id) instanceof BarrierEntity b)) return;
        if (!onHittingSide(b, p) || Freeze.isLocked(p)) return;
        Vec3 eye = p.getEyePosition();
        Vec3 look = p.getLookAngle();
        double t = raySphere(eye, look, b.position(), b.radius());
        double reach = p.entityInteractionRange() + 1.5;
        if (t < 0 || t > reach) return;
        float dmg = (float) p.getAttributeValue(Attributes.ATTACK_DAMAGE) * Math.max(0.2f, p.getAttackStrengthScale(0.5f));
        hitBarrier(b, Math.max(1f, dmg), p, p.level().getGameTime());
    }

    /** Distance along {@code dir} (unit) from {@code from} to the sphere's surface, or -1 when it misses. */
    public static double raySphere(Vec3 from, Vec3 dir, Vec3 c, double r) {
        Vec3 oc = from.subtract(c);
        double b = oc.dot(dir), cc = oc.lengthSqr() - r * r, disc = b * b - cc;
        if (disc < 0) return -1;
        double s = Math.sqrt(disc);
        double t0 = -b - s, t1 = -b + s;
        if (t0 >= 0) return t0;
        return t1 >= 0 ? t1 : -1;
    }

    @SubscribeEvent
    static void onExplosion(ExplosionEvent.Detonate e) {
        if (ALL.isEmpty() || !(e.getLevel() instanceof ServerLevel sl)) return;
        Vec3 at = e.getExplosion().center();
        float power = e.getExplosion().radius();
        for (DomainInstance i : new ArrayList<>(ALL)) {
            for (BarrierEntity b : new BarrierEntity[]{i.outer, i.inner}) {
                if (b == null || b.level() != sl) continue;
                double d = at.distanceTo(b.position());
                double gap = Math.abs(d - b.radius());
                boolean side = b.inner() ? d < b.radius() : d > b.radius();
                if (side && gap <= power * 2) hitBarrier(b, (float) (power * 7 * (1 - gap / (power * 2 + 0.01))), e.getExplosion().getDirectSourceEntity(), sl.getGameTime());
            }
            // nothing outside the domain is hurt by blasts in the cell, and the cast site is shielded from outside blasts
            if (i.outer != null && i.outer.level() == sl && at.distanceTo(i.center) > i.radius) {
                e.getAffectedBlocks().removeIf(bp -> bp.getCenter().distanceTo(i.center) < i.radius);
            }
        }
    }

    // ---------------------------------------------------------------- caster protection

    /** CASTING: the caster takes only a hit of 25%+ max HP, which interrupts the cast; CLASH: untouchable. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    static void onIncoming(LivingIncomingDamageEvent e) {
        LivingEntity t = e.getEntity();
        if (t.level().isClientSide || ALL.isEmpty()) return;
        DomainInstance i = ownedBy(t);
        if (i == null) return;
        long now = t.level().getGameTime();
        if (i.phase == S2CDomainState.CLASH) {
            e.setCanceled(true);
            return;
        }
        if (i.phase != S2CDomainState.CASTING) return;
        if (e.getSource().getEntity() == t) return;
        if (now - i.castStart < DomainInstance.CAST_T && e.getAmount() >= DomainInstance.INTERRUPT_HP_FRACTION * t.getMaxHealth()) {
            i.cancel(DomainInstance.End.INTERRUPTED, DomainInstance.INTERRUPT_REFUND, false, now);
            return;
        }
        e.setCanceled(true);
    }

    // ---------------------------------------------------------------- lifecycle events

    @SubscribeEvent
    static void onDeath(LivingDeathEvent e) {
        if (ALL.isEmpty() || e.getEntity().level().isClientSide) return;
        LivingEntity dead = e.getEntity();
        for (DomainInstance i : new ArrayList<>(ALL)) {
            long now = i.world.getGameTime();
            if (i.ownerId.equals(dead.getUUID())) {
                if (i.clash != null) i.clash.forfeit(i, now);
                else if (i.phase == S2CDomainState.CASTING) i.cancel(DomainInstance.End.OWNER_DEAD, 0, false, now);
                else i.collapse(DomainInstance.End.OWNER_DEAD, now);
            }
        }
        if (dead instanceof ServerPlayer sp) sp.getPersistentData().remove(DomainInstance.RETURN_TAG);
    }

    @SubscribeEvent
    static void onLogout(PlayerEvent.PlayerLoggedOutEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer sp)) return;
        for (DomainInstance i : new ArrayList<>(ALL)) {
            long now = i.world.getGameTime();
            if (i.ownerId.equals(sp.getUUID())) {
                if (i.clash != null) i.clash.forfeit(i, now);
                else if (i.phase == S2CDomainState.CASTING) i.cancel(DomainInstance.End.OWNER_GONE, 0, false, now);
                else {
                    // the owner stays in the cell to be saved; they come back on their next login (RETURN_TAG)
                    i.collapse(DomainInstance.End.OWNER_GONE, now);
                }
            }
            i.told.remove(sp.getUUID());
        }
    }

    @SubscribeEvent
    static void onLogin(PlayerEvent.PlayerLoggedInEvent e) {
        if (e.getEntity() instanceof ServerPlayer sp) returnByTag(sp);
    }

    @SubscribeEvent
    static void onRespawn(PlayerEvent.PlayerRespawnEvent e) {
        if (e.getEntity() instanceof ServerPlayer sp) sp.getPersistentData().remove(DomainInstance.RETURN_TAG);
    }

    /** A player who logged out inside a domain (or was left in a cell) goes back to where they entered it. */
    static void returnByTag(ServerPlayer sp) {
        CompoundTag t = sp.getPersistentData().getCompound(DomainInstance.RETURN_TAG);
        if (t.isEmpty()) return;
        DomainInstance live = byUid(t.getLong("uid"));
        if (live != null && live.hasMember(sp) && live.phase != S2CDomainState.COLLAPSE) return;
        sp.getPersistentData().remove(DomainInstance.RETURN_TAG);
        ResourceLocation dim = ResourceLocation.tryParse(t.getString("dim"));
        ServerLevel to = dim == null ? null : sp.server.getLevel(ResourceKey.create(Registries.DIMENSION, dim));
        if (to == null) to = sp.server.overworld();
        Vec3 pos = new Vec3(t.getDouble("x"), t.getDouble("y"), t.getDouble("z"));
        move(sp, to, safeSpot(to, sp, pos), t.getFloat("yRot"), t.getFloat("xRot"));
        JjkCraft.LOG.info("returned {} from a domain cell to {} {}", sp.getGameProfile().getName(), to.dimension().location(), pos);
    }

    @SubscribeEvent
    static void onStarted(ServerStartedEvent e) {
        try {
            DomainCells.wipeLeftovers(e.getServer());
        } catch (Throwable t) {
            JjkCraft.LOG.error("could not wipe leftover domain cells", t);
        }
    }

    @SubscribeEvent
    static void onStopping(ServerStoppingEvent e) {
        for (DomainInstance i : new ArrayList<>(ALL)) {
            long now = i.world.getGameTime();
            try {
                if (i.clash != null) i.clash.abort();
                if (i.phase == S2CDomainState.CASTING || i.phase == S2CDomainState.CLASH && i.activeStart == 0) i.cancel(DomainInstance.End.SERVER_STOP, 1f, false, now);
                else i.collapse(DomainInstance.End.SERVER_STOP, now);
                if (i.outer != null) i.outer.discard();
            } catch (Throwable t) {
                JjkCraft.LOG.error("domain {} failed to collapse on server stop", i, t);
            }
        }
        ALL.clear();
        Clash.clear();
        DomainCells.wipeAllNow();
    }

    // ---------------------------------------------------------------- mastery

    /** domainMastery 0..5: +1 per 5 domains expanded, +1 per clash won (Build spec leaves the steps open). */
    public static void recomputeMastery(SorcererData d) {
        d.domainMastery = Math.min(5, d.domainCasts / 5 + d.clashWins);
    }

    // ---------------------------------------------------------------- moving entities

    /**
     * Moves {@code e} to {@code pos} in {@code to}, across dimensions if needed. Players stay the same object; a mob
     * that changes dimension comes back as a new entity (same UUID), which is returned. Holds follow the move.
     */
    public static Entity move(Entity e, ServerLevel to, Vec3 pos, float yRot, float xRot) {
        if (e.isPassenger()) e.stopRiding();
        if (e.isVehicle()) e.ejectPassengers();
        Entity out = e;
        if (e instanceof FakePlayer fp) {
            if (fp.level() != to) fp.setServerLevel(to);
            fp.moveTo(pos.x, pos.y, pos.z, yRot, xRot);
        } else if (e instanceof ServerPlayer sp) {
            sp.teleportTo(to, pos.x, pos.y, pos.z, yRot, xRot);
        } else if (e.level() == to) {
            e.teleportTo(to, pos.x, pos.y, pos.z, Set.of(), yRot, xRot);
        } else {
            Entity n = e.changeDimension(new DimensionTransition(to, pos, Vec3.ZERO, yRot, xRot, DimensionTransition.DO_NOTHING));
            if (n != null) out = n;
        }
        out.setDeltaMovement(Vec3.ZERO);
        out.resetFallDistance();
        out.hurtMarked = true;
        Freeze.moved(e, out);
        return out;
    }

    /** {@code want} if {@code e} fits there; otherwise the nearest spot that fits (up first, then outward). */
    public static Vec3 safeSpot(ServerLevel level, Entity e, Vec3 want) {
        if (fits(level, e, want)) return want;
        if (JjkCraft.LOG.isDebugEnabled() || Boolean.getBoolean("jjkcraft.domainDebug") || net.neoforged.fml.loading.FMLEnvironment.production == false) {
            AABB box = e.getDimensions(e.getPose()).makeBoundingBox(want).deflate(0.01);
            StringBuilder why = new StringBuilder();
            for (net.minecraft.world.phys.shapes.VoxelShape vs : level.getBlockCollisions(e, box)) why.append(" block ").append(vs.bounds());
            for (net.minecraft.world.phys.shapes.VoxelShape vs : level.getEntityCollisions(e, box)) why.append(" entity ").append(vs.bounds());
            JjkCraft.LOG.info("domain return: {} does not fit at {} ({}):{}", e.getName().getString(), want, box, why);
        }
        for (int up = 1; up <= 8; up++) {
            Vec3 p = want.add(0, up, 0);
            if (fits(level, e, p)) return p;
        }
        for (int r = 1; r <= 6; r++) {
            for (int dx = -r; dx <= r; dx++)
                for (int dz = -r; dz <= r; dz++) {
                    if (Math.abs(dx) != r && Math.abs(dz) != r) continue;
                    for (int dy = -2; dy <= 4; dy++) {
                        Vec3 p = want.add(dx, dy, dz);
                        if (fits(level, e, p) && !level.getBlockState(BlockPos.containing(p).below()).isAir()) return p;
                    }
                }
        }
        int top = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(want.x), (int) Math.floor(want.z));
        return new Vec3(want.x, Math.max(want.y, top), want.z);
    }

    private static boolean fits(ServerLevel level, Entity e, Vec3 at) {
        // a hair smaller than the body, so standing on a floor or against a wall still fits
        AABB box = e.getDimensions(e.getPose()).makeBoundingBox(at).deflate(0.01);
        return level.noCollision(e, box);
    }

    // ---------------------------------------------------------------- debug

    public static String describe() {
        StringBuilder sb = new StringBuilder();
        for (DomainInstance i : ALL) sb.append(i).append(' ');
        sb.append("cells{").append(DomainCells.describe()).append('}');
        return sb.toString();
    }

    public static Level levelOf(DomainInstance i) {
        return i.world;
    }

    @SuppressWarnings("unused")
    private static MinecraftServer server(DomainInstance i) {
        return i.world.getServer();
    }
}
