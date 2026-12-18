package com.tylermessick.jjkcraft.client.tenshadows;

import com.tylermessick.jjkcraft.entity.tenshadows.Shikigami;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/**
 * Shikigami renderer: GeckoLib model with the _glowmask layer full-bright (eyes, markings). A dying shikigami does not
 * tip over: it plays "dispel" and sinks into its shadow. The vanilla blob shadow stays small, the ink pool does the rest.
 */
public class ShikigamiRenderer<T extends Shikigami> extends GeoEntityRenderer<T> {
    public ShikigamiRenderer(EntityRendererProvider.Context ctx, String id, float shadow) {
        super(ctx, new ShikigamiModel<>(id));
        addRenderLayer(new AutoGlowingGeoLayer<>(this));
        this.shadowRadius = shadow;
    }

    @Override
    protected float getDeathMaxRotation(T e) {
        return 0;
    }
}
