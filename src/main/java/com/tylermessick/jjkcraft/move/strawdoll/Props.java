package com.tylermessick.jjkcraft.move.strawdoll;

import com.tylermessick.jjkcraft.anim.JjkAnimations;
import com.tylermessick.jjkcraft.entity.SpellFx;
import com.tylermessick.jjkcraft.move.Ctx;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** Shared bits of the four Straw Doll executors: hand props, the caster's aim frame, refusal messages. */
final class Props {
    private Props() {}

    /**
     * Tells every client which props to put in the caster's hands for this cast (hammer, nails, doll, snap) and from
     * which tick: a shape that follows the caster for {@code extra} ticks past the cast clip.
     */
    static SpellFx spawn(Ctx ctx, int style, int extra) {
        JjkAnimations.Clip clip = ctx.clip();
        int life = (clip == null ? 12 : clip.lengthTicks()) + extra;
        return ctx.fx(SdFx.PROP).follow(ctx.caster()).style(style).life(life).spawn();
    }

    /** The caster's right-hand vector for a look direction (facing +Z, right is -X). */
    static Vec3 right(Vec3 look) {
        Vec3 r = look.cross(new Vec3(0, 1, 0));
        return r.lengthSqr() < 1e-6 ? new Vec3(-1, 0, 0) : r.normalize();
    }

    /** Where the hammer meets the tossed nails: in front of the face, a little to the right and down. */
    static Vec3 strikePoint(LivingEntity c, Vec3 look, Ctx ctx) {
        Vec3 r = right(look);
        Vec3 up = r.cross(look).normalize();
        return c.getEyePosition()
                .add(look.scale(ctx.params().f("strike_forward", 0.85f)))
                .add(r.scale(ctx.params().f("strike_right", 0.22f)))
                .add(up.scale(-ctx.params().f("strike_down", 0.2f)));
    }

    /** An action-bar line to the caster explaining a refusal (the slot also fizzles red). */
    static void tell(ServerPlayer p, String key) {
        p.displayClientMessage(Component.translatable(key), true);
    }
}
