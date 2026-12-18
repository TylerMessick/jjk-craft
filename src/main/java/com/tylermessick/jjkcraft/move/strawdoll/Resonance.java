package com.tylermessick.jjkcraft.move.strawdoll;

import com.tylermessick.jjkcraft.data.MoveDef;
import com.tylermessick.jjkcraft.move.CastPipeline;
import com.tylermessick.jjkcraft.move.Ctx;
import com.tylermessick.jjkcraft.move.Fx;
import com.tylermessick.jjkcraft.move.MoveExecutor;
import com.tylermessick.jjkcraft.move.Params;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Resonance (executor "remote_curse"): the doll comes up in the left hand, a nail on its back, and the hammer drives
 * the nail home; the curse resonates through the Remnant to its owner, anywhere within {@code range}, through walls,
 * and a nail of light bursts from its chest: {@code damage} soul damage at the cinematic's impact mark, one Remnant
 * spent. Without a reachable Remnant the cast is refused before anything is spent.
 */
final class Resonance implements MoveExecutor {
    private @Nullable LivingEntity target;
    private boolean props;

    @Override
    public CastPipeline.Reject precheck(ServerPlayer caster, MoveDef move) {
        Params p = new Params(move);
        target = Remnants.reachable(caster, p.f("range"));
        if (target != null) return CastPipeline.Reject.NONE;
        Props.tell(caster, Remnants.carriesAny(caster) ? "jjkcraft.straw_doll.remnant_out_of_reach" : "jjkcraft.straw_doll.no_remnant");
        return CastPipeline.Reject.NEEDS;
    }

    /** Called when the cast goes active, before the cinematic locks the participants. */
    @Override
    public List<Entity> previewTargets(Ctx ctx) {
        props(ctx);
        LivingEntity t = resolve(ctx);
        return t == null ? List.of() : List.of(t);
    }

    private void props(Ctx ctx) {
        if (props) return;
        props = true;
        Props.spawn(ctx, SdFx.PROP_HAMMER | SdFx.PROP_DOLL | SdFx.MOVE_RESONANCE, ctx.params().i("prop_hold_t", 26));
        // the hammer meets the nail on the clip's contact frame
        ctx.schedule(Math.max(0, ctx.contactTick() - ctx.castTicks()), () -> ctx.sound("travel"));
    }

    @Nullable
    private LivingEntity resolve(Ctx ctx) {
        if (target != null && target.isAlive() && target.level() == ctx.level()
                && target.distanceToSqr(ctx.caster()) <= ctx.f("range") * ctx.f("range")) return target;
        target = ctx.player() == null ? null : Remnants.reachable(ctx.player(), ctx.f("range"));
        return target;
    }

    /** The impact mark: the nail of light, the damage, the Remnant spent. */
    @Override
    public void start(Ctx ctx) {
        props(ctx);
        LivingEntity t = resolve(ctx);
        if (t == null) return;
        Vec3 toCaster = Fx.flat(ctx.caster().position().subtract(t.position()));
        if (ctx.caster().position().distanceToSqr(t.position()) < 1e-4) toCaster = Fx.flat(ctx.look()).scale(-1);
        ctx.fx(SdFx.LIGHT_NAIL).follow(t).dir(toCaster).size(ctx.params().f("burst_size", 0.8f) * Math.max(1f, t.getBbHeight() / 1.8f))
                .len(t.getBbHeight()).life(ctx.params().i("burst_t", 26)).spawn();
        ctx.hit(t, ctx.f("damage"));
        Fx.knock(t, toCaster.scale(-1), ctx.params().f("push", 0.25f));
        if (ctx.player() != null && ctx.params().b("consume", true)) Remnants.consume(ctx.player(), t.getUUID());
        ctx.sound("impact", t.position().add(0, t.getBbHeight() * 0.6, 0), 1.2f, 1f);
    }

    @Override
    public boolean tick(Ctx ctx) {
        return false;
    }
}
