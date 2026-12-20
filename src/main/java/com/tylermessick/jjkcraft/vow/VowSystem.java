package com.tylermessick.jjkcraft.vow;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.core.CeSystem;
import com.tylermessick.jjkcraft.core.ModAttachments;
import com.tylermessick.jjkcraft.core.SorcererData;
import com.tylermessick.jjkcraft.core.VowInstance;
import com.tylermessick.jjkcraft.data.MoveDef;
import com.tylermessick.jjkcraft.move.CastPipeline;
import com.tylermessick.jjkcraft.move.CastPipeline.Reject;
import com.tylermessick.jjkcraft.move.Hit;
import com.tylermessick.jjkcraft.move.Moves;
import com.tylermessick.jjkcraft.sentencing.ActionLog;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * Runs the vows: bind and drop (Sorcerer Profile Vows screen, /jjk vow), the 20-tick break check, the lock a broken
 * vow leaves (SorcererData.vowLockUntil: every technique move refused LOCKED for 24000 ticks), the Output multiplier
 * (Hit.VOW_MULT) and tool_vow's melee rule. Hooks are set once from {@link #init()}.
 */
@EventBusSubscriber(modid = JjkCraft.MOD_ID)
public final class VowSystem {
    private VowSystem() {}

    public enum Result { OK, LOW_GRADE, UNKNOWN, ALREADY, NEEDS_PARAM, BAD_PARAM, LOCKED, NOT_BOUND }

    public static void init() {
        Hit.VOW_MULT = (attacker, move, target) -> attacker instanceof Player p ? Vows.mult(p, move, target) : 1f;
        var prevGate = CastPipeline.GATE;
        CastPipeline.GATE = (p, m) -> {
            Reject r = prevGate.apply(p, m);
            if (r != Reject.NONE) return r;
            return locked(p) ? Reject.LOCKED : Reject.NONE;
        };
        var prevCommit = CastPipeline.COMMIT;
        CastPipeline.COMMIT = (p, m) -> {
            Reject r = prevCommit.apply(p, m);
            if (r != Reject.NONE) return r;
            return commit(p, m);
        };
    }

    public static boolean locked(Player p) {
        return p.getData(ModAttachments.SORCERER).vowLockUntil > p.level().getGameTime();
    }

    /** time_vow: a technique cast by day breaks the vow (and the cast is refused: every technique is now locked). */
    static Reject commit(ServerPlayer p, MoveDef m) {
        if (Vows.has(p, "time_vow") && Vows.daytime(p)) {
            breakVow(p, "time_vow", "jjkcraft.vow.break.day_cast");
            return Reject.LOCKED;
        }
        if (Vows.has(p, "restricted_range")) {
            VowInstance v = Vows.find(p.getData(ModAttachments.SORCERER), "restricted_range");
            if (v != null && v.param().equals(m.id())) {
                var t = com.tylermessick.jjkcraft.move.Fx.lookTarget(p, p.getLookAngle(), 64);
                if (t != null && t.distanceTo(p) > Vows.RESTRICT_RANGE) {
                    p.displayClientMessage(Component.translatable("jjkcraft.vow.restricted_far"), true);
                    return Reject.STATE;
                }
            }
        }
        return Reject.NONE;
    }

    // ------------------------------------------------------------------ bind / drop / break

    public static Result bind(ServerPlayer p, String id, String param) {
        SorcererData d = p.getData(ModAttachments.SORCERER);
        Vows.Def def = Vows.def(id);
        if (def == null) return Result.UNKNOWN;
        if (!d.awakened() || d.gradeIndex < Vows.MIN_GRADE) return Result.LOW_GRADE;
        if (locked(p)) return Result.LOCKED;
        if (Vows.find(d, id) != null) return Result.ALREADY;
        if (def.needsParam()) {
            if (param == null || param.isEmpty()) return Result.NEEDS_PARAM;
            if (!paramOk(p, id, param)) return Result.BAD_PARAM;
        } else param = "";
        d.vows.add(new VowInstance(id, param, p.level().getGameTime()));
        p.level().playSound(null, p.blockPosition(), VowSounds.BIND.get(), SoundSource.PLAYERS, 0.9f, 1f);
        p.displayClientMessage(Component.translatable("jjkcraft.vow.bound", Component.translatable("jjkcraft.vow." + id))
                .withStyle(ChatFormatting.GOLD), true);
        CeSystem.sync(p, true);
        return Result.OK;
    }

    static boolean paramOk(ServerPlayer p, String id, String param) {
        if (id.equals("restricted_range")) {
            SorcererData d = p.getData(ModAttachments.SORCERER);
            var m = Moves.get(p.registryAccess(), param);
            return m.isPresent() && Moves.owns(p.registryAccess(), d, m.get());
        }
        if (id.equals("tool_vow")) return com.tylermessick.jjkcraft.tool.CursedTools.isTool(param);
        return true;
    }

    /** Drops a vow. Within one game day of binding it, dropping is breaking it. */
    public static Result drop(ServerPlayer p, String id) {
        SorcererData d = p.getData(ModAttachments.SORCERER);
        VowInstance v = Vows.find(d, id);
        if (v == null) return Result.NOT_BOUND;
        long now = p.level().getGameTime();
        if (now - v.since() < Vows.EARLY_DROP_T) {
            breakVow(p, id, "jjkcraft.vow.break.early_drop");
            return Result.OK;
        }
        d.vows.remove(v);
        p.displayClientMessage(Component.translatable("jjkcraft.vow.released", Component.translatable("jjkcraft.vow." + id)), true);
        CeSystem.sync(p, true);
        return Result.OK;
    }

    /** Breaks a vow: it is gone and every technique move is locked for 24000 ticks; the break goes on the record. */
    public static void breakVow(ServerPlayer p, String id, String reasonKey) {
        SorcererData d = p.getData(ModAttachments.SORCERER);
        d.vows.removeIf(v -> v.id().equals(id));
        long now = p.level().getGameTime();
        d.vowLockUntil = now + Vows.LOCK_T;
        CastPipeline.cleanup(p, false);
        ActionLog.record(p, ActionLog.Kind.VOW_BROKEN, 1f, id);
        p.level().playSound(null, p.blockPosition(), VowSounds.BREAK.get(), SoundSource.PLAYERS, 1.1f, 1f);
        p.displayClientMessage(Component.translatable("jjkcraft.vow.broken", Component.translatable("jjkcraft.vow." + id),
                Component.translatable(reasonKey)).withStyle(ChatFormatting.RED), false);
        VowNet.sendBroken(p, id);
        CeSystem.sync(p, true);
    }

    /** True while one of the player's technique moves (cast or toggle) is running. */
    static boolean techniqueRunning(Player p) {
        if (!(p instanceof ServerPlayer sp)) return false;
        MoveDef m = CastPipeline.current(sp);
        if (m != null && !"any".equals(m.technique())) return true;
        SorcererData d = p.getData(ModAttachments.SORCERER);
        return d.infinityOn;
    }

    @SubscribeEvent
    static void onTick(PlayerTickEvent.Post e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        long now = p.level().getGameTime();
        if ((now + p.getId()) % Vows.CHECK_EVERY_T != 0) return;
        SorcererData d = p.getData(ModAttachments.SORCERER);
        if (d.vows.isEmpty()) return;
        for (VowInstance v : java.util.List.copyOf(d.vows)) {
            Vows.Def def = Vows.def(v.id());
            if (def == null) {
                d.vows.remove(v);
                continue;
            }
            if (def.violated(p, v)) {
                breakVow(p, v.id(), "jjkcraft.vow.break.violated");
                return;
            }
        }
    }

    /** tool_vow: hitting with the vowed tool at 50% HP or more breaks the vow; under 50% its hits deal +25%. */
    @SubscribeEvent(priority = EventPriority.LOW)
    static void onMelee(LivingIncomingDamageEvent e) {
        if (!(e.getSource().getDirectEntity() instanceof ServerPlayer p) || e.getSource().getEntity() != p) return;
        if (!Hit.tags(e.getSource()).isEmpty() || !Vows.holdsVowedTool(p)) return;
        if (p.getHealth() >= p.getMaxHealth() * 0.5f) {
            breakVow(p, "tool_vow", "jjkcraft.vow.break.tool_hp");
            return;
        }
        e.setAmount(e.getAmount() * Vows.TOOL_VOW_MULT);
    }
}
