package com.tylermessick.jjkcraft.client.idle;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.entity.idle.TransfiguredHuman;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/** The Transfigured Human: one grotesque model, its skin from what it was (villager, zombie, skeleton). */
public class TransfiguredHumanRenderer extends GeoEntityRenderer<TransfiguredHuman> {
    static final String[] SKINS = {"transfigured_human_villager", "transfigured_human_zombie", "transfigured_human_skeleton"};

    public TransfiguredHumanRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new GeoModel<>() {
            @Override
            public ResourceLocation getModelResource(TransfiguredHuman e) {
                return JjkCraft.id("geo/entity/transfigured_human.geo.json");
            }

            @Override
            public ResourceLocation getTextureResource(TransfiguredHuman e) {
                int v = Math.max(0, Math.min(SKINS.length - 1, e.variant()));
                return JjkCraft.id("textures/entity/" + SKINS[v] + ".png");
            }

            @Override
            public ResourceLocation getAnimationResource(TransfiguredHuman e) {
                return JjkCraft.id("animations/entity/transfigured_human.animation.json");
            }
        });
        addRenderLayer(new AutoGlowingGeoLayer<>(this));
        this.shadowRadius = 0.45f;
    }

    @Override
    protected float getDeathMaxRotation(TransfiguredHuman e) {
        return 0;
    }
}
