package com.tylermessick.jjkcraft.client.curse;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.entity.curse.CurseEntities;
import com.tylermessick.jjkcraft.entity.curse.CurseEntity;
import com.tylermessick.jjkcraft.world.CurseVisibility;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;
import software.bernie.geckolib.util.Color;

/**
 * GeckoLib renderer for every curse: geo/entity/curse/<id>.geo.json, animations/entity/curse/<id>.animation.json,
 * textures/entity/curse/<id>.png with its _glowmask (Design tab: every curse has an emissive layer). A curse whose
 * model is not drawn yet falls back to curse/placeholder so the game never crashes on a missing file.
 * <p>
 * Seen by a non-sorcerer ({@link CurseVisibility#seesCurses} false for the local player) a curse is only a faint heat
 * shimmer: its silhouette drawn with a pale broken haze texture at low alpha, rippling in bands (every vertex is pushed
 * sideways by a travelling wave, so straight edges wobble like air over a road), with no glow layer, no shadow and no
 * name. Otherwise it draws normally, with a 3-tick white hit flash before vanilla's red, and the death clip plays
 * upright (no vanilla tip-over) until the body dissolves.
 */
public class CurseRenderer extends GeoEntityRenderer<CurseEntity> {
    private static final ResourceLocation SHIMMER = JjkCraft.id("textures/entity/curse/shimmer.png");
    private static final float SHADOW = 0.5f;
    private boolean shimmer;
    private float shimmerAlpha;

    public CurseRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new Model());
        addRenderLayer(new AutoGlowingGeoLayer<>(this));
        this.shadowRadius = SHADOW;
    }

    /** True when the local player cannot see curses. */
    public static boolean shimmerView() {
        var p = Minecraft.getInstance().player;
        return p != null && !CurseVisibility.seesCurses(p);
    }

    @Override
    public void render(CurseEntity e, float yaw, float pt, PoseStack ps, MultiBufferSource buf, int light) {
        shimmer = shimmerView();
        this.shadowRadius = shimmer ? 0 : Math.max(SHADOW, e.getBbWidth() * 0.55f);
        if (!shimmer) {
            super.render(e, yaw, pt, ps, buf, light);
            return;
        }
        float t = e.tickCount + pt + e.getId() * 13.7f;
        shimmerAlpha = 0.16f + 0.05f * Mth.sin(t * 0.21f);
        if (e.isDeadOrDying()) shimmerAlpha *= Math.max(0, 1 - e.deathTime / (float) e.deathHoldTicks());
        try {
            super.render(e, yaw, pt, ps, type -> new Haze(buf.getBuffer(type), t), light);
        } finally {
            shimmer = false;
        }
    }

    @Override
    public RenderType getRenderType(CurseEntity e, ResourceLocation texture, MultiBufferSource buf, float pt) {
        // outline false: an outline pass (Epic Fight highlights its target with the glowing outline) must not give the unseen curse away
        return shimmer ? RenderType.entityTranslucentEmissive(SHIMMER, false) : super.getRenderType(e, texture, buf, pt);
    }

    @Override
    public Color getRenderColor(CurseEntity e, float pt, int light) {
        return shimmer ? Color.ofRGBA(0.80f, 0.86f, 0.95f, shimmerAlpha) : super.getRenderColor(e, pt, light);
    }

    @Override
    public void applyRenderLayers(PoseStack ps, CurseEntity e, BakedGeoModel model, RenderType type, MultiBufferSource buf,
                                  VertexConsumer vc, float pt, int light, int overlay) {
        if (!shimmer) super.applyRenderLayers(ps, e, model, type, buf, vc, pt, light, overlay);
    }

    @Override
    public java.util.List<software.bernie.geckolib.renderer.layer.GeoRenderLayer<CurseEntity>> getRenderLayers() {
        return shimmer ? java.util.List.of() : super.getRenderLayers();
    }

    @Override
    public boolean shouldShowName(CurseEntity e) {
        return !shimmerView() && super.shouldShowName(e);
    }

    @Override
    public int getPackedOverlay(CurseEntity e, float u, float pt) {
        if (shimmer) return OverlayTexture.NO_OVERLAY;
        // a white flash for the first 3 ticks of a hit, then vanilla's red
        if (e.hurtTime > e.hurtDuration - 3 && e.hurtTime > 0 && !e.isDeadOrDying())
            return OverlayTexture.pack(OverlayTexture.u(1f), OverlayTexture.v(false));
        return super.getPackedOverlay(e, u, pt);
    }

    @Override
    protected float getDeathMaxRotation(CurseEntity e) {
        return 0f;
    }

    /** Pushes each vertex sideways by a travelling wave in view space and breaks the alpha into rising bands. */
    static final class Haze implements VertexConsumer {
        private final VertexConsumer d;
        private final float t;

        Haze(VertexConsumer d, float t) {
            this.d = d;
            this.t = t;
        }

        private float dx(float x, float y) {
            return 0.045f * Mth.sin(y * 7.5f - t * 0.55f) + 0.02f * Mth.sin(y * 17f + x * 3f - t * 0.9f);
        }

        private float dy(float x, float y) {
            return 0.02f * Mth.sin(x * 9f + t * 0.4f);
        }

        @Override
        public void addVertex(float x, float y, float z, int color, float u, float v, int overlay, int light, float nx, float ny, float nz) {
            float band = 0.55f + 0.45f * Mth.sin(y * 5f - t * 0.35f);
            int a = Mth.clamp((int) ((color >>> 24) * band), 0, 255);
            d.addVertex(x + dx(x, y), y + dy(x, y), z, (a << 24) | (color & 0xFFFFFF), u, v, overlay, light, nx, ny, nz);
        }

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            d.addVertex(x + dx(x, y), y + dy(x, y), z);
            return this;
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int a) {
            d.setColor(r, g, b, a);
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            d.setUv(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            d.setUv1(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            d.setUv2(u, v);
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            d.setNormal(x, y, z);
            return this;
        }
    }

    static final class Model extends GeoModel<CurseEntity> {
        /** Curse id -> the model id drawn (itself, or "placeholder" until its model exists); looked up once per id. */
        private static final java.util.Map<String, String> RESOLVED = new java.util.concurrent.ConcurrentHashMap<>();

        private static String id(CurseEntity e) {
            return RESOLVED.computeIfAbsent(e.curseId(), id -> Minecraft.getInstance().getResourceManager()
                    .getResource(JjkCraft.id("geo/entity/curse/" + id + ".geo.json")).isPresent() ? id : "placeholder");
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
