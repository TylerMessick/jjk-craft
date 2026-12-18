package com.tylermessick.jjkcraft.client.spell.blood;

import com.mojang.blaze3d.systems.RenderSystem;
import com.tylermessick.jjkcraft.client.fx.ClientFx;
import com.tylermessick.jjkcraft.client.fx.FxRenderTypes;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

import java.util.function.Consumer;

/**
 * Draws Vol shapes straight into the world from a RenderLevelStageEvent (domain interiors), around {@code origin}:
 * the fx render types (GLOW, INK, HOT) through the shared fx buffer, flushed at once.
 */
public final class WorldPaint {
    private WorldPaint() {}

    public static void draw(RenderLevelStageEvent e, Vec3 origin, Consumer<Vol.Q> body) {
        Vec3 cam = e.getCamera().getPosition();
        Matrix4f m = new Matrix4f();
        // the level's model-view is identity at some stages (the view sits in the event's matrix): bake it in then
        if (new Matrix4f(RenderSystem.getModelViewMatrix()).equals(new Matrix4f(), 1e-5f)) m.mul(e.getModelViewMatrix());
        m.translate((float) (origin.x - cam.x), (float) (origin.y - cam.y), (float) (origin.z - cam.z));
        MultiBufferSource.BufferSource buf = ClientFx.own();
        body.accept(Vol.world(m, buf, cam.subtract(origin)));
        buf.endBatch(FxRenderTypes.GLOW);
        buf.endBatch(FxRenderTypes.INK);
        buf.endBatch(FxRenderTypes.HOT);
    }
}
