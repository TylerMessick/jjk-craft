package com.tylermessick.jjkcraft.client.spell;

import com.mojang.blaze3d.vertex.PoseStack;
import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.entity.SpellFx;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.Set;

/**
 * Renders every SpellFx by dispatching on its kind to the draw function registered in {@link SpellKinds}.
 * A follow shape is drawn on its entity's interpolated position. Never frustum-culled by its tiny box (beams reach far);
 * the entity's own render distance (size and len based) limits it. A draw function that throws is logged once and
 * skipped for that frame, never crashing the client.
 */
public final class SpellFxRenderer extends EntityRenderer<SpellFx> {
    private static final Set<String> FAILED = new HashSet<>();

    public SpellFxRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        this.shadowRadius = 0;
    }

    @Override
    public boolean shouldRender(SpellFx fx, Frustum frustum, double x, double y, double z) {
        return fx.shouldRenderAtSqrDistance(fx.distanceToSqr(x, y, z));
    }

    @Override
    public void render(SpellFx fx, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        Minecraft mc = Minecraft.getInstance();
        Vec3 world = fx.getPosition(partial);
        pose.pushPose();
        Entity f = fx.follow();
        if (f != null) {
            Vec3 fp = f.getPosition(partial);
            pose.translate(fp.x - world.x, fp.y - world.y, fp.z - world.z);
            world = fp;
        }
        try {
            FxCanvas c = new FxCanvas(fx, pose, buffers, partial, mc.gameRenderer.getMainCamera(), world, light);
            SpellKinds.get(fx.kind()).draw(fx, c);
        } catch (Throwable t) {
            if (FAILED.add(fx.kind())) JjkCraft.LOG.error("SpellFx kind '{}' failed to draw", fx.kind(), t);
        }
        pose.popPose();
    }

    @Override
    public ResourceLocation getTextureLocation(SpellFx fx) {
        return TextureAtlas.LOCATION_BLOCKS;
    }
}
