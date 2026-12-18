package com.tylermessick.jjkcraft.client.curse;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.entity.curse.CurseEntities;
import com.tylermessick.jjkcraft.entity.curse.CurseEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/**
 * GeckoLib renderer for every curse: geo/entity/curse/<id>.geo.json, animations/entity/curse/<id>.animation.json,
 * textures/entity/curse/<id>.png with its _glowmask (Design tab: every curse has an emissive layer). A curse whose
 * model is not drawn yet falls back to curse/placeholder so the game never crashes on a missing file.
 */
public class CurseRenderer extends GeoEntityRenderer<CurseEntity> {
    public CurseRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new Model());
        addRenderLayer(new AutoGlowingGeoLayer<>(this));
        this.shadowRadius = 0.5f;
    }

    static final class Model extends GeoModel<CurseEntity> {
        private static String id(CurseEntity e) {
            String id = e.curseId();
            var rm = Minecraft.getInstance().getResourceManager();
            return rm.getResource(JjkCraft.id("geo/entity/curse/" + id + ".geo.json")).isPresent() ? id : "placeholder";
        }

        @Override
        public ResourceLocation getModelResource(CurseEntity e) {
            return JjkCraft.id("geo/entity/curse/" + id(e) + ".geo.json");
        }

        @Override
        public ResourceLocation getAnimationResource(CurseEntity e) {
            return JjkCraft.id("animations/entity/curse/" + id(e) + ".animation.json");
        }

        @Override
        public ResourceLocation getTextureResource(CurseEntity e) {
            return JjkCraft.id("textures/entity/curse/" + id(e) + ".png");
        }
    }

    @EventBusSubscriber(modid = JjkCraft.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    static final class Reg {
        @SubscribeEvent
        static void onRenderers(EntityRenderersEvent.RegisterRenderers e) {
            CurseEntities.TYPES.values().forEach(t -> e.registerEntityRenderer(t.get(), CurseRenderer::new));
        }
    }
}
