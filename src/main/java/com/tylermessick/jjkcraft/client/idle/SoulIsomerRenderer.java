package com.tylermessick.jjkcraft.client.idle;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.entity.idle.SoulIsomer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/** The Soul Isomer in flight, turned along its heading (yaw then pitch) and pulsing a little as it flies. */
public class SoulIsomerRenderer extends GeoEntityRenderer<SoulIsomer> {
    public SoulIsomerRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new DefaultedEntityGeoModel<>(JjkCraft.id("soul_isomer")));
        addRenderLayer(new AutoGlowingGeoLayer<>(this));
        this.shadowRadius = 0.3f;
    }

    @Override
    protected void applyRotations(SoulIsomer e, PoseStack pose, float age, float yaw, float partial, float nativeScale) {
        float y = Mth.rotLerp(partial, e.yRotO, e.getYRot());
        float p = Mth.lerp(partial, e.xRotO, e.getXRot());
        pose.translate(0, 0.5, 0);
        pose.mulPose(Axis.YP.rotationDegrees(180f - y));
        pose.mulPose(Axis.XP.rotationDegrees(-p));
        pose.translate(0, -0.5, 0);
    }

    @Override
    public ResourceLocation getTextureLocation(SoulIsomer e) {
        return JjkCraft.id("textures/entity/soul_isomer.png");
    }
}
