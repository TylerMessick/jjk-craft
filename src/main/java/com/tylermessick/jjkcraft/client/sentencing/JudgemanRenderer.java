package com.tylermessick.jjkcraft.client.sentencing;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.sentencing.Judgeman;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/**
 * Judgeman: geo/entity/judgeman.geo.json with its glowing seam, scales and frayed hem (_glowmask). Seated as the judge of
 * the courtroom it looms over the bench at {@link #JUDGE_SCALE} times its size, so the court reads from its back wall.
 */
public class JudgemanRenderer extends GeoEntityRenderer<Judgeman> {
    public JudgemanRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new DefaultedEntityGeoModel<Judgeman>(JjkCraft.id("judgeman"), true));
        addRenderLayer(new AutoGlowingGeoLayer<>(this));
        shadowRadius = 0.5f;
    }

    public static final float JUDGE_SCALE = 2.1f;

    @Override
    public void render(Judgeman e, float yaw, float partial, com.mojang.blaze3d.vertex.PoseStack ps, net.minecraft.client.renderer.MultiBufferSource buf, int light) {
        if (e.mode() != Judgeman.JUDGE) {
            super.render(e, yaw, partial, ps, buf, light);
            return;
        }
        ps.pushPose();
        ps.scale(JUDGE_SCALE, JUDGE_SCALE, JUDGE_SCALE);
        super.render(e, yaw, partial, ps, buf, light);
        ps.popPose();
    }
}
