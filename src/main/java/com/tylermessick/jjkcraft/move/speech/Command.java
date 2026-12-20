package com.tylermessick.jjkcraft.move.speech;

import com.tylermessick.jjkcraft.combat.Freeze;
import com.tylermessick.jjkcraft.data.MoveDef;
import com.tylermessick.jjkcraft.move.CastPipeline;
import com.tylermessick.jjkcraft.move.Ctx;
import com.tylermessick.jjkcraft.move.Fx;
import com.tylermessick.jjkcraft.move.MoveExecutor;
import com.tylermessick.jjkcraft.move.Params;
import com.tylermessick.jjkcraft.move.techb.TechB;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Cursed Speech commands (executors "command_cone" and "command_area"). The hand comes off the mouth seal on the clip's
 * contact frame (cs_command: contact 4) and the word leaves the mouth as a cone of wavefronts; each body takes the
 * command when the wavefront reaches it.
 * <ul>
 *   <li>command_cone (Don't Move, Blast Away, Sleep): everything in a {@code cone_deg} cone out to {@code range}.</li>
 *   <li>command_area (Get Crushed, Explode): the word flies to the crosshair point (the body under the crosshair,
 *       else the ground under the look within {@code reach}) and lands on everything within {@code radius}.</li>
 * </ul>
 * Strain is checked before anything is spent ({@link Speech#precheck}) and added when the word leaves the mouth.
 */
final class Command implements MoveExecutor {
    private final boolean area;
    private int strain;
    private boolean spoken;
    private int lastEffectTick;
    private Vec3 center;

    Command(boolean area) {
        this.area = area;
    }

    // ---------------------------------------------------------------- targets

    static Vec3 mouth(LivingEntity c, Vec3 look) {
        return c.getEyePosition().add(0, -0.13, 0).add(Fx.flat(look).scale(0.22));
    }

    static List<LivingEntity> coneTargets(LivingEntity c, Vec3 look, Params p) {
        return Fx.cone(c.level(), c.getEyePosition(), look, p.f("cone_deg", 30f), p.f("range", 10f), c);
    }

    static Vec3 areaCenter(LivingEntity c, Vec3 look, Params p) {
        float reach = p.f("reach", 14f);
        LivingEntity t = Fx.lookTarget(c, look, reach);
        if (t != null) return t.position();
        return Fx.surface(c.level(), Fx.lookPoint(c, look, reach));
    }

    static List<LivingEntity> areaTargets(LivingEntity c, Vec3 center, Params p) {
        float r = p.f("radius", 4f);
        return Fx.around(c.level(), center.add(0, 0.6, 0), r + 0.5, c);
    }

    private List<LivingEntity> targets(LivingEntity c, Vec3 look, Params p) {
        if (area) return areaTargets(c, areaCenter(c, look, p), p);
        return coneTargets(c, look, p);
    }

    @Override
    public CastPipeline.Reject precheck(ServerPlayer caster, MoveDef move) {
        Params p = new Params(move);
        strain = Speech.effective(caster, p.i("strain", 0), targets(caster, caster.getLookAngle(), p));
        return Speech.precheck(caster, strain);
    }

    @Override
    public List<Entity> previewTargets(Ctx ctx) {
        return new ArrayList<>(targets(ctx.caster(), ctx.look(), ctx.params()));
    }

    // ---------------------------------------------------------------- the word

    @Override
    public void start(Ctx ctx) {
        LivingEntity c = ctx.caster();
        String cmd = ctx.s("command");
        ctx.fx(CsFx.SEAL).follow(c).dir(ctx.look()).style(CsFx.commandIndex(cmd)).life(ctx.inCinematic() ? 14 : 20).spawn();
        if (area) center = areaCenter(c, ctx.look(), ctx.params());
    }

    @Override
    public boolean tick(Ctx ctx) {
        if (!spoken) {
            if (!ctx.inCinematic() && !ctx.pastContact()) return true;
            spoken = true;
            speak(ctx);
        }
        return ctx.activeTicks() <= lastEffectTick + 1;
    }

    private void speak(Ctx ctx) {
        LivingEntity c = ctx.caster();
        Params p = ctx.params();
        String cmd = ctx.s("command");
        Vec3 look = ctx.look();
        Vec3 m = mouth(c, look);
        int style = CsFx.commandIndex(cmd);
        if (ctx.player() != null) Speech.spend(ctx.player(), strain);
        ctx.sound("travel", m);
        int now = ctx.activeTicks();
        if (area) {
            Vec3 to = center.add(0, 0.9, 0);
            float dist = (float) to.distanceTo(m);
            int press = p.i("press_t", 6);
            ctx.fx(CsFx.VOICE).at(m).dir(to.subtract(m)).len(dist).size(9f).style(style).life(press + 10).spawn();
            lastEffectTick = now + press;
            ctx.schedule(press, () -> land(ctx, cmd));
            return;
        }
        float range = p.f("range", 10f), cone = p.f("cone_deg", 30f);
        int wave = p.i("wave_t", 7);
        ctx.fx(CsFx.VOICE).at(m).dir(look).len(range).size(cone).style(style).life(wave + 10).spawn();
        for (LivingEntity t : coneTargets(c, look, p)) {
            double d = t.getBoundingBox().getCenter().distanceTo(m);
            int delay = Math.max(1, (int) Math.round(wave * Math.min(1, d / range)));
            lastEffectTick = Math.max(lastEffectTick, now + delay);
            ctx.schedule(delay, () -> {
                if (t.isAlive()) obey(ctx, cmd, t, look);
            });
        }
        if (lastEffectTick == 0) lastEffectTick = now + wave;
    }

    /** One body takes a cone command. */
    private static void obey(Ctx ctx, String cmd, LivingEntity t, Vec3 look) {
        LivingEntity c = ctx.caster();
        Params p = ctx.params();
        Vec3 chest = t.position().add(0, t.getBbHeight() * 0.55, 0);
        switch (cmd) {
            case "dont_move" -> {
                int rt = p.i("root_t", 40);
                Fx.root(t, rt);
                if (t instanceof Mob mob) mob.getNavigation().stop();
                ctx.fx(CsFx.BIND).follow(t).size(t.getBbWidth()).len(t.getBbHeight()).life(rt).spawn();
                ctx.sound("impact", chest, 0.8f, 1.1f);
            }
            case "blast_away" -> {
                Vec3 dir = Fx.flat(t.position().subtract(c.position()));
                if (dir.lengthSqr() < 1e-4) dir = Fx.flat(look);
                dir = dir.normalize().add(0, 0.28, 0);
                // about 0.091 b/t of launch speed per block of air travel (as Red's 20-block knockback)
                Fx.knock(t, dir, p.f("knockback", 12f) * 0.091f);
                ctx.fx(CsFx.BLAST).at(chest).dir(dir).size(Math.max(0.8f, t.getBbHeight() * 0.6f)).life(12).spawn();
                ctx.sound("impact", chest, 1f, 0.95f);
            }
            case "sleep" -> {
                int st;
                if (t instanceof Player pl) {
                    st = p.i("player_blackout_t", 30);
                    if (pl instanceof ServerPlayer sp) TechB.blackout(sp, st);
                    Fx.effect(pl, MobEffects.MOVEMENT_SLOWDOWN, st, 2);
                } else {
                    st = p.i("mob_sleep_t", 100);
                    Freeze.hold(t, ctx.level().getGameTime() + st, Freeze.Kind.STAGGER);
                    SpeechMoves.SLEEPING.put(t.getUUID(), ctx.level().getGameTime() + st);
                    if (t instanceof Mob mob) mob.setTarget(null);
                }
                ctx.fx(CsFx.SLEEP).follow(t).size(t.getBbWidth()).len(t.getBbHeight()).life(st + 6).spawn();
                ctx.sound("impact", chest, 0.7f, 0.8f);
            }
            default -> {}
        }
    }

    /** An area command lands at the centre. */
    private void land(Ctx ctx, String cmd) {
        LivingEntity c = ctx.caster();
        Params p = ctx.params();
        float r = p.f("radius", 4f);
        List<LivingEntity> hit = areaTargets(c, center, p);
        if ("explode".equals(cmd)) {
            ctx.fx(CsFx.EXPLODE).at(center).size(r).life(30).spawn();
            ctx.sound("impact", center.add(0, 1, 0), 1.6f, 0.9f);
            for (LivingEntity t : hit) {
                ctx.hit(t, p.f("damage", 24f));
                Vec3 out = t.position().subtract(center);
                out = (out.lengthSqr() < 1e-3 ? Fx.flat(ctx.look()) : Fx.flat(out).normalize()).add(0, 0.45, 0);
                Fx.knock(t, out, p.f("knockback", 1.1f));
            }
        } else {
            ctx.fx(CsFx.CRUSH).at(center).size(r).life(24).spawn();
            ctx.sound("impact", center.add(0, 0.5, 0), 1.2f, 0.8f);
            int amp = Math.max(0, p.i("slowness", 2) - 1);
            for (LivingEntity t : hit) {
                ctx.hit(t, p.f("damage", 12f));
                Fx.effect(t, MobEffects.MOVEMENT_SLOWDOWN, p.i("slowness_t", 60), amp);
                t.setDeltaMovement(t.getDeltaMovement().multiply(0.2, 0, 0.2).add(0, -0.9, 0));
                t.hurtMarked = true;
            }
        }
    }
}
