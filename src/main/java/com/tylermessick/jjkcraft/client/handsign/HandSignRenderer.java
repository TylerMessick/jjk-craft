package com.tylermessick.jjkcraft.client.handsign;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.tylermessick.jjkcraft.JjkCraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoObjectRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;
import software.bernie.geckolib.util.Color;

/**
 * Renders the Hand Sign Layer model (assets geo/hand_sign.geo.json: two hands, 10 finger bones each, model faces -Z,
 * wrists at y=0) at the caller's pose origin, with no item-style offset, translucent so it can fade out.
 */
public final class HandSignRenderer extends GeoObjectRenderer<HandSignAnimatable> {
    static final ResourceLocation MODEL = JjkCraft.id("geo/hand_sign.geo.json");
    static final ResourceLocation ANIMS = JjkCraft.id("animations/hand_sign.animation.json");
    static final ResourceLocation TEXTURE = JjkCraft.id("textures/misc/hand_sign.png");

    HandSignRenderer() {
        super(new GeoModel<>() {
            @Override
            public ResourceLocation getModelResource(HandSignAnimatable a) { return MODEL; }

            @Override
            public ResourceLocation getTextureResource(HandSignAnimatable a) { return TEXTURE; }

            @Override
            public ResourceLocation getAnimationResource(HandSignAnimatable a) { return ANIMS; }
        });
        addRenderLayer(new AutoGlowingGeoLayer<>(this));
    }

    @Override
    public void preRender(PoseStack poseStack, HandSignAnimatable animatable, BakedGeoModel model, MultiBufferSource bufferSource,
                          VertexConsumer buffer, boolean isReRender, float partialTick, int packedLight, int packedOverlay, int colour) {
        this.objectRenderTranslations = new org.joml.Matrix4f(poseStack.last().pose());
        scaleModelForRender(this.scaleWidth, this.scaleHeight, poseStack, animatable, model, isReRender, partialTick, packedLight, packedOverlay);
    }

    @Override
    public RenderType getRenderType(HandSignAnimatable animatable, ResourceLocation texture, MultiBufferSource bufferSource, float partialTick) {
        return RenderType.entityTranslucent(texture);
    }

    @Override
    public Color getRenderColor(HandSignAnimatable animatable, float partialTick, int packedLight) {
        return Color.ofRGBA(1f, 1f, 1f, Math.max(0f, Math.min(1f, animatable.alpha)));
    }
}
