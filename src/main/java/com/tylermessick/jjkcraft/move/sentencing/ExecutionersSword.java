package com.tylermessick.jjkcraft.move.sentencing;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.data.MoveDef;
import com.tylermessick.jjkcraft.move.CastPipeline;
import com.tylermessick.jjkcraft.move.Ctx;
import com.tylermessick.jjkcraft.move.Fx;
import com.tylermessick.jjkcraft.move.MoveExecutor;
import com.tylermessick.jjkcraft.sentencing.Sanctions;
import com.tylermessick.jjkcraft.vow.VowSounds;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Executioner's Sword (executor "verdict_weapon", requires=death_penalty): only after a Death Penalty verdict. The gavel
 * turns into the sword in the caster's hand and stays for {@code dur_t} ticks (60 s). Every hit of the sword on the
 * convicted kills it outright: the cast's own cut on the clip's contact frame (if the convicted stands within
 * {@code reach}) and every melee blow while the sword is drawn. Anyone else takes an ordinary blow.
 */
@EventBusSubscriber(modid = JjkCraft.MOD_ID)
public final class ExecutionersSword implements MoveExecutor {
    record Drawn(UUID convicted, long until) {}

    private static final Map<UUID, Drawn> DRAWN = new HashMap<>();
    private boolean cut;

    @Override
    public CastPipeline.Reject precheck(ServerPlayer caster, MoveDef move) {
        if (Sanctions.conviction(caster) == null) {
            caster.displayClientMessage(Component.translatable("jjkcraft.trial.no_conviction").withStyle(ChatFormatting.GRAY), true);
            return CastPipeline.Reject.NEEDS;
        }
        return CastPipeline.Reject.NONE;
    }

    @Override
    public void start(Ctx ctx) {
        Sanctions.Conviction cv = Sanctions.conviction(ctx.caster());
        if (cv == null) return;
        int dur = ctx.params().i("dur_t", 1200);
        long now = ctx.level().getGameTime();
        DRAWN.put(ctx.caster().getUUID(), new Drawn(cv.convicted(), now + dur));
        // the sword stays in hand after the cast: the prop is not owned by the cast (it would go with the cast)
        SentencingMoves.fx(ctx.level(), SentencingMoves.FX_PROP, ctx.caster().position()).follow(ctx.caster())
                .style(SentencingMoves.PROP_SWORD).size(1).life(dur).spawn();
    }

    @Override
    public boolean tick(Ctx ctx) {
        if (cut) return false;
        if (!ctx.pastContact()) return true;
        cut = true;
        LivingEntity c = ctx.caster();
        Drawn d = DRAWN.get(c.getUUID());
        Vec3 flat = Fx.flat(c.getLookAngle());
        Vec3 slash = c.position().add(flat.scale(1.6)).add(0, 1.1, 0);
        ctx.sound("travel", slash, 1f, 0.9f);
        if (d == null) return false;
        Entity e = ctx.level().getEntity(d.convicted());
        if (e instanceof LivingEntity t && t.isAlive() && t.distanceTo(c) <= ctx.f("reach") + t.getBbWidth()) execute(c, t);
        else ctx.fx(SentencingMoves.FX_EXECUTE).at(slash).dir(flat).size(1f).style(1).life(10).spawn();
        return false;
    }

    /** True while {@code e} holds the drawn sword. */
    public static boolean drawn(Entity e) {
        Drawn d = DRAWN.get(e.getUUID());
        if (d == null) return false;
        if (d.until() < e.level().getGameTime()) {
            DRAWN.remove(e.getUUID());
            return false;
        }
        return true;
    }

    @Nullable
    public static UUID convictedOf(Entity e) {
        return drawn(e) ? DRAWN.get(e.getUUID()).convicted() : null;
    }

    /** Kills the convicted outright: a cut no armor, Infinity or totem saves. */
    static void execute(LivingEntity by, LivingEntity t) {
        Sanctions.clearConviction(by);
        DRAWN.remove(by.getUUID());
        ServerLevel level = (ServerLevel) t.level();
        for (com.tylermessick.jjkcraft.entity.SpellFx f : level.getEntitiesOfClass(com.tylermessick.jjkcraft.entity.SpellFx.class,
                by.getBoundingBox().inflate(3), f -> f.followId() == by.getId() && SentencingMoves.FX_PROP.equals(f.kind())
                        && (f.style() & SentencingMoves.PROP_SWORD) != 0)) {
            // the sword fades out over its last ticks (the client reads len as the tick the sword was put away)
            f.setLife(f.tickCount + 16);
            f.setLen(f.tickCount);
        }
        Vec3 at = t.position().add(0, t.getBbHeight() * 0.55, 0);
        Vec3 dir = Fx.flat(t.position().subtract(by.position()));
        SentencingMoves.fx(level, SentencingMoves.FX_EXECUTE, at).dir(dir.lengthSqr() < 1e-4 ? by.getLookAngle() : dir)
                .size(Math.max(1f, t.getBbHeight() / 1.8f)).life(24).spawn();
        level.playSound(null, t.blockPosition(), VowSounds.EXECUTE.get(), SoundSource.PLAYERS, 1.6f, 1f);
        DamageSource src = level.damageSources().source(net.minecraft.world.damagesource.DamageTypes.GENERIC_KILL, by);
        t.invulnerableTime = 0;
        t.hurt(src, Float.MAX_VALUE);
        if (t.isAlive()) {
            t.setHealth(0f);
            t.die(src);
        }
    }

    /** A melee blow with the sword drawn: on the convicted, the execution. */
    @SubscribeEvent
    static void onMelee(LivingIncomingDamageEvent e) {
        if (DRAWN.isEmpty() || e.getEntity().level().isClientSide) return;
        if (!(e.getSource().getDirectEntity() instanceof LivingEntity by) || e.getSource().getEntity() != by) return;
        UUID cv = convictedOf(by);
        if (cv == null || !cv.equals(e.getEntity().getUUID())) return;
        e.setCanceled(true);
        execute(by, e.getEntity());
    }

    @SubscribeEvent
    static void onStopping(ServerStoppingEvent e) {
        DRAWN.clear();
    }

    @Override
    public List<Entity> previewTargets(Ctx ctx) {
        Drawn d = DRAWN.get(ctx.caster().getUUID());
        if (d == null) return List.of();
        Entity e = ctx.level().getEntity(d.convicted());
        return e == null ? List.of() : List.of(e);
    }
}
