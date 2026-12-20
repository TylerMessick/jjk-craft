package com.tylermessick.jjkcraft.move.shrine;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.core.ModAttachments;
import com.tylermessick.jjkcraft.core.Origin;
import com.tylermessick.jjkcraft.core.SorcererData;
import com.tylermessick.jjkcraft.data.MoveDef;
import com.tylermessick.jjkcraft.entity.SpellFx;
import com.tylermessick.jjkcraft.move.Ctx;
import com.tylermessick.jjkcraft.move.Fx;
import com.tylermessick.jjkcraft.move.Moves;
import io.netty.buffer.ByteBuf;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * Takeover (Build spec Fingers formula): a Vessel with 15+ fingers who is hit while under 6 HP has a 10% chance per hit
 * to lose their body for {@link #DURATION_T} ticks. The server drives them: they turn on the nearest living thing within
 * {@link #SEEK_R} blocks, allies and other players included, close in and strike it, and throw a Dismantle every
 * {@link #DISMANTLE_EVERY} ticks at anything further off. Their own input is locked and their camera tinted red. They
 * cannot die while it lasts: damage that would take them below 1 HP stops at 1 and ends the Takeover.
 *
 * <p>M7 hook: {@link #KINGS_VESSEL} reports the King's Vessel form (20 fingers, B held 40t); while it is on no Takeover
 * rolls happen. The form itself is not built here.
 */
@EventBusSubscriber(modid = JjkCraft.MOD_ID)
public final class Takeover {
    private Takeover() {}

    public static final int DURATION_T = 400, MIN_FINGERS = 15, DISMANTLE_EVERY = 30, STRIKE_EVERY = 10;
    /** After a Takeover ends no roll can start another for this long (it would otherwise re-roll on the hit that ended it). */
    public static final int AFTER_T = 200;
    private static final Map<UUID, Long> ENDED = new HashMap<>();
    public static final float HP_BELOW = 6f, CHANCE = 0.10f, SEEK_R = 16f;

    /** M7: true while a player is in the King's Vessel form (no Takeover rolls then). */
    public static Predicate<Player> KINGS_VESSEL = p -> false;
    /** Tests: replaces the 10% roll. */
    public static java.util.function.DoubleSupplier ROLL = Math::random;

    private static final class State {
        long until;
        ServerPlayer player;
        SpellFx fx;
        int targetId = -1;
        long lastStrike, lastSlash;
    }

    private static final Map<UUID, State> ACTIVE = new HashMap<>();

    public static boolean active(LivingEntity e) {
        return e != null && ACTIVE.containsKey(e.getUUID());
    }

    /** CastPipeline.STUNNED: a body under Takeover casts nothing of its own. */
    public static boolean stunned(ServerPlayer p) {
        return active(p);
    }

    public static boolean canRoll(Player p) {
        SorcererData d = p.getData(ModAttachments.SORCERER);
        Long ended = ENDED.get(p.getUUID());
        if (ended != null && p.level().getGameTime() - ended < AFTER_T) return false;
        return d.origin == Origin.VESSEL && d.fingers >= MIN_FINGERS && !active(p) && !KINGS_VESSEL.test(p);
    }

    public static void start(ServerPlayer p, int ticks) {
        State s = ACTIVE.computeIfAbsent(p.getUUID(), u -> new State());
        long now = p.level().getGameTime();
        s.until = now + ticks;
        s.player = p;
        if (s.fx == null || s.fx.isRemoved()) {
            s.fx = SpellFx.create(p.serverLevel(), Sr.TAKEOVER, "shrine", p.position());
            s.fx.setOwner(p);
            s.fx.setFollow(p).setSize(p.getBbWidth()).setLen(p.getBbHeight()).setStyle(0).setLife(ticks + 4);
            p.level().addFreshEntity(s.fx);
        }
        PacketDistributor.sendToPlayer(p, new S2CTakeover(true, ticks));
        p.displayClientMessage(Component.translatable("jjkcraft.takeover.start").withStyle(ChatFormatting.DARK_RED), true);
        Moves.play(p, "jjkcraft:shrine.takeover", 1.6f, 1f);
        JjkCraft.LOG.info("takeover: {} for {}t", p.getName().getString(), ticks);
    }

    public static void end(ServerPlayer p, boolean quiet) {
        State s = ACTIVE.remove(p.getUUID());
        if (s == null) return;
        ENDED.put(p.getUUID(), p.level().getGameTime());
        if (s.fx != null) s.fx.discard();
        PacketDistributor.sendToPlayer(p, new S2CTakeover(false, 0));
        if (!quiet) p.displayClientMessage(Component.translatable("jjkcraft.takeover.end").withStyle(ChatFormatting.GRAY), true);
        JjkCraft.LOG.info("takeover ended: {}", p.getName().getString());
    }

    // ---------------------------------------------------------------- the roll and the floor

    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void onDamage(LivingDamageEvent.Pre e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || !active(p)) return;
        float hp = p.getHealth();
        if (e.getNewDamage() >= hp - 1f) {
            e.setNewDamage(Math.max(0f, hp - 1f));
            // hp reached 1: the body is handed back once this hit is through
            p.server.execute(() -> end(p, false));
        }
    }

    @SubscribeEvent
    static void onDamaged(LivingDamageEvent.Post e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || !p.isAlive() || e.getNewDamage() <= 0) return;
        if (p.getHealth() >= HP_BELOW || !canRoll(p)) return;
        if (ROLL.getAsDouble() < CHANCE) start(p, DURATION_T);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    static void onDeath(LivingDeathEvent e) {
        if (e.getEntity() instanceof ServerPlayer p && active(p)) {
            e.setCanceled(true);
            p.setHealth(1f);
            end(p, false);
        }
    }

    @SubscribeEvent
    static void onLogout(PlayerEvent.PlayerLoggedOutEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) end(p, true);
    }

    // ---------------------------------------------------------------- the AI

    @SubscribeEvent
    static void onTick(ServerTickEvent.Post e) {
        if (ACTIVE.isEmpty()) return;
        MinecraftServer server = e.getServer();
        for (UUID id : new ArrayList<>(ACTIVE.keySet())) {
            State s = ACTIVE.get(id);
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (p == null && s.player != null && !s.player.isRemoved()) p = s.player; // test fake players are not in the list
            if (p == null) {
                if (s.fx != null) s.fx.discard();
                ACTIVE.remove(id);
                continue;
            }
            if (!p.isAlive() || p.level().getGameTime() >= s.until) {
                end(p, false);
                continue;
            }
            drive(p, s);
        }
    }

    private static void drive(ServerPlayer p, State s) {
        long now = p.level().getGameTime();
        LivingEntity t = p.level().getEntity(s.targetId) instanceof LivingEntity le && le.isAlive() && le.distanceToSqr(p) < SEEK_R * SEEK_R * 1.6 ? le : null;
        if (t == null || now % 20 == 0) {
            List<LivingEntity> near = Fx.around(p.level(), p.position(), SEEK_R, p);
            near.removeIf(LivingEntity::isSpectator);
            t = near.stream().min((a, b) -> Double.compare(a.distanceToSqr(p), b.distanceToSqr(p))).orElse(null);
            s.targetId = t == null ? -1 : t.getId();
        }
        if (t == null) return;
        p.lookAt(EntityAnchorArgument.Anchor.EYES, t.getEyePosition());
        double dist = Math.sqrt(t.distanceToSqr(p));
        Vec3 to = Fx.flat(t.position().subtract(p.position()));
        if (dist > 2.6) {
            Vec3 v = p.getDeltaMovement();
            double y = p.onGround() && p.horizontalCollision ? 0.42 : v.y;
            p.setDeltaMovement(to.x * 0.34, y, to.z * 0.34);
            p.hurtMarked = true;
        }
        if (dist <= 3.2 && now - s.lastStrike >= STRIKE_EVERY) {
            s.lastStrike = now;
            p.swing(InteractionHand.MAIN_HAND, true);
            p.attack(t);
        } else if (dist > 4 && now - s.lastSlash >= DISMANTLE_EVERY) {
            s.lastSlash = now;
            MoveDef m = Moves.get(p.registryAccess(), "dismantle").orElse(null);
            if (m != null) {
                Vec3 look = t.getBoundingBox().getCenter().subtract(p.getEyePosition()).normalize();
                Ctx ctx = new Ctx(p, m, look, t.getId(), false, (int) now);
                p.swing(InteractionHand.MAIN_HAND, true);
                Dismantle.slash(ctx, p.getEyePosition().add(0, -0.18, 0), look, Dismantle.nextRoll(p), ctx.f("damage"), ctx.f("range"), ctx.f("arc") / 2f);
            }
        }
    }

    public static void clearAll() {
        ACTIVE.clear();
        ENDED.clear();
    }

    // ---------------------------------------------------------------- network

    /** S2C: the local player's body was taken (true, for ticks) or handed back (false). */
    public record S2CTakeover(boolean on, int ticks) implements CustomPacketPayload {
        public static final Type<S2CTakeover> TYPE = new Type<>(JjkCraft.id("shrine_takeover"));
        public static final StreamCodec<ByteBuf, S2CTakeover> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.BOOL, S2CTakeover::on, ByteBufCodecs.VAR_INT, S2CTakeover::ticks, S2CTakeover::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    @EventBusSubscriber(modid = JjkCraft.MOD_ID, bus = EventBusSubscriber.Bus.MOD)
    static final class Net {
        @SubscribeEvent
        static void register(RegisterPayloadHandlersEvent e) {
            e.registrar("1").playToClient(S2CTakeover.TYPE, S2CTakeover.STREAM_CODEC,
                    (p, ctx) -> ctx.enqueueWork(() -> com.tylermessick.jjkcraft.client.shrine.ShrineClient.onTakeover(p.on(), p.ticks())));
        }
    }
}
