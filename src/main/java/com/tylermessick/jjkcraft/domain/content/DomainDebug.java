package com.tylermessick.jjkcraft.domain.content;

import com.google.gson.JsonElement;
import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.data.DomainDef;
import com.tylermessick.jjkcraft.data.JjkRegistries;
import com.tylermessick.jjkcraft.domain.Counters;
import com.tylermessick.jjkcraft.domain.DomainView;
import com.tylermessick.jjkcraft.domain.SureHit;
import com.tylermessick.jjkcraft.domain.SureHits;
import com.tylermessick.jjkcraft.entity.TrainingDummy;
import com.tylermessick.jjkcraft.entity.domain.BarrierEntity;
import com.tylermessick.jjkcraft.net.S2CDomainState;
import com.tylermessick.jjkcraft.registry.ModRegistries;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * Debug stand-ins for the domain content, so its looks and sure-hits can be checked without the domain core (smoke
 * scene, by hand). Not a domain: no instance, no teleport, no burnout.
 * <ul>
 * <li>/jjk debug domainrun &lt;domain&gt; &lt;self|victim&gt; &lt;cinematic&gt; &lt;ticks&gt;: a stand-in domain of that
 * id centred where the caster stands (you, or for "victim" the nearest training dummy, with you inside): its
 * expansion cinematic (when cinematic is 1) through {@link DomainFx#playExpansion}, then the real sure-hit applied every
 * interval_t to everyone in radius 12 without a counter, S2C_DomainState ACTIVE to the players in it (so the interior
 * shows), COLLAPSE for the last 10 ticks, then NONE;</li>
 * <li>/jjk debug shikigami_restore: brings every destroyed shikigami back and undoes Totality;</li>
 * <li>/jjk debug barrier &lt;domain&gt; &lt;x y z&gt; &lt;radius&gt; &lt;phase&gt; &lt;hp&gt; &lt;inner&gt;: a barrier entity with
 * that synced state (phase 3 BUILDING, 4 ACTIVE, 5 COLLAPSE), removed after 200 ticks;</li>
 * </ul>
 */
@EventBusSubscriber(modid = JjkCraft.MOD_ID)
public final class DomainDebug {
    private DomainDebug() {}

    static final float RADIUS = 12f;

    static final class StandIn implements DomainView {
        final DomainDef def;
        final LivingEntity owner;
        final ServerLevel level;
        final Vec3 center;
        long start, end;
        boolean running;
        final List<LivingEntity> occ = new ArrayList<>();

        StandIn(DomainDef def, LivingEntity owner, Vec3 center, long start, long end) {
            this.def = def; this.owner = owner; this.level = (ServerLevel) owner.level(); this.center = center; this.start = start; this.end = end;
        }

        @Override public DomainDef def() { return def; }
        @Override public LivingEntity owner() { return owner; }
        @Override public ServerLevel level() { return level; }
        @Override public Vec3 center() { return center; }
        @Override public float radius() { return RADIUS; }
        @Override public long startTick() { return start; }
        @Override public long endTick() { return end; }
        @Override public List<LivingEntity> occupants() { return occ; }

        SureHit sh() { return SureHits.get(def.sureHit().executor()); }
        Map<String, JsonElement> params() { return def.sureHit().params(); }
    }

    private static final List<StandIn> RUNNING = new ArrayList<>();
    private static final List<BarrierEntity> BARRIERS = new ArrayList<>();
    private static final Map<BarrierEntity, Long> BARRIER_END = new java.util.IdentityHashMap<>();

    @SubscribeEvent
    static void onCommands(RegisterCommandsEvent e) {
        e.getDispatcher().register(Commands.literal("jjk").then(Commands.literal("debug").requires(s -> s.hasPermission(2))
                .then(Commands.literal("domainrun").then(Commands.argument("domain", StringArgumentType.word())
                        .then(Commands.argument("who", StringArgumentType.word())
                                .then(Commands.argument("cinematic", IntegerArgumentType.integer(0, 1))
                                        .then(Commands.argument("ticks", IntegerArgumentType.integer(20, 2400)).executes(DomainDebug::run))))))
                .then(Commands.literal("shikigami_restore").executes(c -> {
                    // every shikigami back (none destroyed, no Totality), so a garden scene starts from the two dogs
                    var sd = com.tylermessick.jjkcraft.move.tenshadows.TenShadowsMoves.data(c.getSource().getPlayerOrException());
                    sd.destroyedUntil.clear();
                    sd.totality = false;
                    return 1;
                }))
                .then(Commands.literal("barrier").then(Commands.argument("domain", StringArgumentType.word())
                        .then(Commands.argument("x", FloatArgumentType.floatArg()).then(Commands.argument("y", FloatArgumentType.floatArg())
                                .then(Commands.argument("z", FloatArgumentType.floatArg()).then(Commands.argument("radius", FloatArgumentType.floatArg(1, 64))
                                        .then(Commands.argument("phase", IntegerArgumentType.integer(0, 5)).then(Commands.argument("hp", FloatArgumentType.floatArg(0, 1))
                                                .then(Commands.argument("inner", IntegerArgumentType.integer(0, 1)).executes(DomainDebug::barrier))))))))))));
    }

    private static int run(CommandContext<CommandSourceStack> c) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        String id = StringArgumentType.getString(c, "domain");
        boolean self = !"victim".equals(StringArgumentType.getString(c, "who"));
        boolean cine = IntegerArgumentType.getInteger(c, "cinematic") == 1;
        int ticks = IntegerArgumentType.getInteger(c, "ticks");
        DomainDef def = JjkRegistries.domain(p.server, id).orElse(null);
        if (def == null) {
            c.getSource().sendFailure(Component.literal("no domain " + id));
            return 0;
        }
        LivingEntity owner = p;
        if (!self) {
            List<TrainingDummy> d = p.level().getEntitiesOfClass(TrainingDummy.class, p.getBoundingBox().inflate(16));
            if (d.isEmpty()) {
                c.getSource().sendFailure(Component.literal("victim mode needs a training dummy within 16 blocks as the caster"));
                return 0;
            }
            owner = d.get(0);
        }
        long now = p.level().getGameTime();
        StandIn s = new StandIn(def, owner, owner.position(), now, now + ticks);
        RUNNING.add(s);
        List<Entity> inside = new ArrayList<>(occupants(s));
        if (!self) inside.add(p);
        if (cine) {
            DomainFx.playExpansion(def, owner, inside, () -> begin(s), () -> {});
        } else {
            begin(s);
        }
        return 1;
    }

    private static List<LivingEntity> occupants(StandIn s) {
        AABB box = new AABB(s.center, s.center).inflate(RADIUS);
        List<LivingEntity> out = new ArrayList<>();
        for (LivingEntity e : s.level.getEntitiesOfClass(LivingEntity.class, box, e -> e.isAlive() && e != s.owner)) {
            if (e.position().distanceToSqr(s.center) <= RADIUS * RADIUS) out.add(e);
        }
        return out;
    }

    private static void begin(StandIn s) {
        long now = s.level.getGameTime();
        s.end = now + (s.end - s.start);
        s.start = now;
        s.running = true;
        s.sh().start(s, s.params());
        sendState(s, S2CDomainState.ACTIVE);
    }

    private static void sendState(StandIn s, int phase) {
        List<ServerPlayer> to = new ArrayList<>();
        for (ServerPlayer sp : s.level.players()) if (sp == s.owner || sp.position().distanceToSqr(s.center) <= (RADIUS + 4) * (RADIUS + 4)) to.add(sp);
        S2CDomainState st = phase == S2CDomainState.NONE ? S2CDomainState.none()
                : new S2CDomainState(phase, JjkCraft.id(s.def.id()).toString(), s.def.interior(), s.owner.getId(), s.center.x, s.center.y, s.center.z,
                RADIUS, s.start, s.end);
        for (ServerPlayer sp : to) PacketDistributor.sendToPlayer(sp, st);
    }

    @SubscribeEvent
    static void onTick(ServerTickEvent.Post e) {
        Iterator<StandIn> it = RUNNING.iterator();
        while (it.hasNext()) {
            StandIn s = it.next();
            if (!s.running) continue;
            long now = s.level.getGameTime();
            if (now >= s.end || s.owner.isRemoved()) {
                s.sh().stop(s, s.params());
                sendState(s, S2CDomainState.NONE);
                it.remove();
                continue;
            }
            if (now == s.end - 10) sendState(s, S2CDomainState.COLLAPSE);
            s.occ.clear();
            s.occ.addAll(occupants(s));
            if ((now - s.start) % Math.max(1, s.def.sureHit().intervalT()) == 0) {
                for (LivingEntity o : s.occ) if (!Counters.blocksSureHit(o, s.owner)) s.sh().apply(s, o, s.params());
            }
            s.sh().tick(s, s.params());
        }
        Iterator<BarrierEntity> bi = BARRIERS.iterator();
        while (bi.hasNext()) {
            BarrierEntity b = bi.next();
            Long end = BARRIER_END.get(b);
            if (b.isRemoved() || end == null || b.level().getGameTime() >= end) {
                if (!b.isRemoved()) b.discard();
                BARRIER_END.remove(b);
                bi.remove();
            }
        }
    }

    private static int barrier(CommandContext<CommandSourceStack> c) {
        ServerLevel level = c.getSource().getLevel();
        BarrierEntity b = new BarrierEntity(ModRegistries.DOMAIN_BARRIER.get(), level);
        b.setPos(FloatArgumentType.getFloat(c, "x"), FloatArgumentType.getFloat(c, "y"), FloatArgumentType.getFloat(c, "z"));
        b.setDomainId(JjkCraft.id(StringArgumentType.getString(c, "domain")).toString());
        b.setRadius(FloatArgumentType.getFloat(c, "radius"));
        b.setHpFraction(FloatArgumentType.getFloat(c, "hp"));
        b.setPhase(IntegerArgumentType.getInteger(c, "phase"), (int) level.getGameTime());
        Entity src = c.getSource().getEntity();
        b.setOwnerId(src == null ? -1 : src.getId());
        b.setInner(IntegerArgumentType.getInteger(c, "inner") == 1);
        level.addFreshEntity(b);
        BARRIERS.add(b);
        BARRIER_END.put(b, level.getGameTime() + 200);
        return 1;
    }

    /** Ends every stand-in (server stop). */
    @SubscribeEvent
    static void onStopping(net.neoforged.neoforge.event.server.ServerStoppingEvent e) {
        for (StandIn s : RUNNING) if (s.running) s.sh().stop(s, s.params());
        RUNNING.clear();
        BARRIERS.clear();
        BARRIER_END.clear();
    }
}
