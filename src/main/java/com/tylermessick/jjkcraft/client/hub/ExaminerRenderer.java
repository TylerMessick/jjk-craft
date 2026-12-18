package com.tylermessick.jjkcraft.client.hub;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.hub.ExaminerEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/** The examiner: GeckoLib model geo/entity/examiner.geo.json with its glowing veil sigil (_glowmask). */
public class ExaminerRenderer extends GeoEntityRenderer<ExaminerEntity> {
    public ExaminerRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new DefaultedEntityGeoModel<ExaminerEntity>(JjkCraft.id("examiner"), true));
        addRenderLayer(new AutoGlowingGeoLayer<>(this));
        shadowRadius = 0.45f;
    }
}
