package com.tylermessick.jjkcraft.combat;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.cinematic.CinematicLock;
import com.tylermessick.jjkcraft.core.CeMath;
import com.tylermessick.jjkcraft.core.CeSystem;
import com.tylermessick.jjkcraft.core.GameData;
import com.tylermessick.jjkcraft.core.ModAttachments;
import com.tylermessick.jjkcraft.core.SorcererData;
import com.tylermessick.jjkcraft.core.Tracked;
import com.tylermessick.jjkcraft.entity.TrainingDummy;
import com.tylermessick.jjkcraft.net.S2CFxSpawn;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Black Flash (Build spec section 5). On a reinforced melee contact at tick T against X, the window is
 * [T+1, T+blackFlashWindow]. The same player's next attack input inside it replaces the follow-up hit with a Black Flash:
 * damage x2.5, stagger 30t, ignores Infinity, hitstop 8t, cinematic black_flash, Zone, +250 XP, RCT fatigue reset.
 * The client stamps its attack with its own tick; the server uses the earlier of the two when they are within 3t.
 */
public final class BlackFlash {
    private BlackFlash() {}

    public static final ResourceKey<DamageType> DAMAGE = ResourceKey.create(Registries.DAMAGE_TYPE, JjkCraft.id("black_flash"));
    public static final int PING_TOLERANCE_T = 3;
    public static final int STAGGER_T = 30;
    public static final int SUPPRESS_FOLLOWUP_T = 8;

    /** An open window after a reinforced contact. */
    public record Window(int targetId, long contactTick, int windowTicks, float hitDamage) {}

    private static final Map<UUID, Window> OPEN = new HashMap<>();
    private static final Map<UUID, Long> SUPPRESS_UNTIL = new HashMap<>();

    public enum Result { NONE, IGNORED, HIT, EARLY, LATE }

    /** The tick to judge an input by: the client stamp when it is within tolerance of the server tick, using the earlier. */
    public static long effectiveTick(long serverTick, long clientTick) {
        return Math.abs(clientTick - serverTick) <= PING_TOLERANCE_T ? Math.min(serverTick, clientTick) : serverTick;
    }

    /** Pure judgement of an input against a window. IGNORED = the input belongs to the contact hit itself. */
    public static Result judge(Window w, long serverTick, long clientTick) {
        if (w == null) return Result.NONE;
        long t = effectiveTick(serverTick, clientTick);
        if (t <= w.contactTick()) return Result.IGNORED;
        if (t <= w.contactTick() + w.windowTicks()) return Result.HIT;
        return Result.LATE;
    }

    public static int window(SorcererData d, long now) {
        return CeMath.blackFlashWindow(GameData.grade(d.gradeIndex).control(), d.inZone(now));
    }

    /** Called on every melee contact by a player; opens a window when the attacker is reinforcing. */
    public static void onContact(ServerPlayer attacker, LivingEntity target, float damage, long now) {
        SorcererData d = attacker.getData(ModAttachments.SORCERER);
        if (!d.reinforcing) {
            OPEN.remove(attacker.getUUID());
            return;
        }
        OPEN.put(attacker.getUUID(), new Window(target.getId(), now, window(d, now), damage));
        Sounds.play(target, Sounds.REINFORCE_HIT, SoundSource.PLAYERS, 0.8f, 0.95f + attacker.getRandom().nextFloat() * 0.1f);
    }

    /** True if a normal hit from {@code attacker} should be dropped because a Black Flash just replaced it. */
    public static boolean suppressed(ServerPlayer attacker, long now) {
        Long until = SUPPRESS_UNTIL.get(attacker.getUUID());
        return until != null && now < until;
    }

    public static Window openWindow(ServerPlayer p) {
        return OPEN.get(p.getUUID());
    }

    public static void open(ServerPlayer p, Window w) {
        OPEN.put(p.getUUID(), w);
    }

    /** Attack input from the client. Returns what happened, for tests and the training dummy readout. */
    public static Result onAttackInput(ServerPlayer p, long clientTick) {
        long now = p.level().getGameTime();
        Window w = OPEN.get(p.getUUID());
        Result r = judge(w, now, clientTick);
        if (r == Result.NONE || r == Result.IGNORED) return r;
        OPEN.remove(p.getUUID());
        Entity e = p.level().getEntity(w.targetId());
        long t = effectiveTick(now, clientTick);
        if (r == Result.LATE) {
            if (e instanceof TrainingDummy dummy) dummy.readoutLate((int) (t - w.contactTick() - w.windowTicks()));
            return r;
        }
        SorcererData d = p.getData(ModAttachments.SORCERER);
        if (!(e instanceof LivingEntity target) || !target.isAlive() || !d.reinforcing || target.distanceToSqr(p) > 36) return Result.NONE;
        trigger(p, target, w.hitDamage() * CeMath.BLACK_FLASH_MULT, (int) (t - w.contactTick()));
        return Result.HIT;
    }

    public static void trigger(ServerPlayer p, LivingEntity target, float damage, int timing) {
        ServerLevel level = p.serverLevel();
        long now = level.getGameTime();
        SorcererData d = p.getData(ModAttachments.SORCERER);
        SUPPRESS_UNTIL.put(p.getUUID(), now + SUPPRESS_FOLLOWUP_T);
        d.blackFlashCount++;
        d.xp += CeMath.XP_FOR_BLACK_FLASH;
        d.rctFatigue = 0;
        boolean wasInZone = d.inZone(now);
        Zone.extend(d, now);
        Vec3 dir = target.position().subtract(p.position()).multiply(1, 0, 1);
        Vec3 push = dir.lengthSqr() < 1e-4 ? p.getLookAngle().multiply(1, 0, 1).normalize() : dir.normalize();
        int seed = (int) (now * 7919 + target.getId());
        Vec3 c = target.position().add(0, target.getBbHeight() * 0.55, 0);
        // bystanders and participants all see the lightning; the camera takeover is the cinematic
        PacketDistributor.sendToPlayersNear(level, null, c.x, c.y, c.z, 64,
                new S2CFxSpawn("black_flash", target.getId(), p.getId(), c.x, c.y, c.z, (float) push.x, (float) push.z, seed));
        Sounds.play(target, Sounds.BLACK_FLASH_CRACK, SoundSource.PLAYERS, 1.2f, 1f);
        CinematicLock.begin("black_flash", p, List.of(target), () -> {
            target.invulnerableTime = 0;
            DamageSource src = new DamageSource(level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(DAMAGE), p);
            target.hurt(src, damage);
            Sounds.play(target, Sounds.BLACK_FLASH_THUNDER, SoundSource.PLAYERS, 1.4f, 0.9f);
            if (target instanceof TrainingDummy dummy) dummy.readoutBlackFlash(damage, timing);
        }, () -> {
            target.knockback(1.6, -push.x, -push.z);
            target.hurtMarked = true;
            Freeze.hold(target, level.getGameTime() + STAGGER_T, Freeze.Kind.STAGGER);
            EpicFightBridge.stagger(target, STAGGER_T / 20f);
            Sounds.play(target, Sounds.BLACK_FLASH_TAIL, SoundSource.PLAYERS, 0.8f, 1f);
        });
        if (!wasInZone) Sounds.play(p, Sounds.ZONE_ENTER, SoundSource.PLAYERS, 1f, 1f);
        CeSystem.sync(p, true);
        Tracked.mark(p);
        JjkCraft.LOG.debug("Black Flash by {} on {} for {}", p.getGameProfile().getName(), target, damage);
    }

    public static void forget(ServerPlayer p) {
        OPEN.remove(p.getUUID());
        SUPPRESS_UNTIL.remove(p.getUUID());
    }
}
