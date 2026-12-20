package com.tylermessick.jjkcraft.client.sentencing;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.sentencing.Judgeman;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/** Judgeman: geo/entity/judgeman.geo.json with its glowing seam, scales and frayed hem (_glowmask). */
public class JudgemanRenderer extends GeoEntityRenderer<Judgeman> {
    public JudgemanRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new DefaultedEntityGeoModel<Judgeman>(JjkCraft.id("judgeman"), true));
        addRenderLayer(new AutoGlowingGeoLayer<>(this));
        shadowRadius = 0.5f;
    }
}
