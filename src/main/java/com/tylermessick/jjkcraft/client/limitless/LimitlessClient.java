package com.tylermessick.jjkcraft.client.limitless;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.client.fx.Shake;
import com.tylermessick.jjkcraft.client.handsign.HandSigns;
import com.tylermessick.jjkcraft.client.spell.limitless.DebrisPath;
import com.tylermessick.jjkcraft.config.JjkConfig;
import com.tylermessick.jjkcraft.entity.SpellFx;
import com.tylermessick.jjkcraft.move.Moves;
import com.tylermessick.jjkcraft.move.Params;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.HashSet;
import java.util.Set;

/**
 * Limitless client extras the SpellFx draw functions cannot do on their own:
 * <ul>
 * <li>real block models for "lm_debris" (lifted by Blue, torn out by Red and Hollow Purple), drawn after entities;</li>
 * <li>Hollow Purple's crossed-fingers hand sign started when the clip's hands meet (move param hand_sign_t), not at
 *     cast start, since the clip spreads the arms first;</li>
 * <li>Red's impact frame (one inversion held about two game ticks, then a crimson tint; Reduced Flashing keeps only a
 *     soft tint) and a camera shake for anyone near the shot.</li>
 * </ul>
 */
@EventBusSubscriber(modid = JjkCraft.MOD_ID, value = Dist.CLIENT)
public final class LimitlessClient {
    private LimitlessClient() {}

    private static final Set<Integer> SEEN = new HashSet<>();
    private static long impactAtMs = -1;
    /** Red's impact frame: one held inversion (a single flash, about two game ticks), then a crimson tint fading out. */
    private static final long INVERT_MS = 100, TINT_MS = 280;
    private static float impactStrength;

    // ---------------------------------------------------------------- ticking: hand sign, impact frame, shake

    @SubscribeEvent
    static void onTick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        Vec3 cam = mc.gameRenderer.getMainCamera().getPosition();
        for (Entity en : mc.level.entitiesForRendering()) {
            if (!(en instanceof SpellFx fx)) continue;
            switch (fx.kind()) {
                case "purple_charge" -> {
                    int at = signTick();
                    if (fx.tickCount >= at && SEEN.add(fx.getId())) {
                        HandSigns.start(fx.ownerId(), signClip(), fx.getId());
                    }
                }
                case "red_beam" -> {
                    if (fx.tickCount <= 2 && SEEN.add(fx.getId())) {
                        double d = Math.min(fx.position().distanceTo(cam), fx.position().add(fx.aimDir().scale(fx.len())).distanceTo(cam));
                        if (d < 28) {
                            float k = (float) (1 - d / 28);
                            Shake.add(0.45f * k + 0.1f);
                            impactAtMs = net.minecraft.Util.getMillis();
                            impactStrength = k;
                        }
                    }
                }
                case "maximum_blue" -> {
                    if (fx.tickCount <= 2 && SEEN.add(fx.getId()) && fx.position().distanceTo(cam) < 24) Shake.add(0.25f);
                }
                default -> {}
            }
        }
        if (SEEN.size() > 512) SEEN.clear();
    }

    private static int signTick() {
        Minecraft mc = Minecraft.getInstance();
        return Moves.get(mc.level.registryAccess(), "hollow_purple").map(m -> new Params(m).i("hand_sign_t", 25)).orElse(25);
    }

    private static String signClip() {
        Minecraft mc = Minecraft.getInstance();
        return Moves.get(mc.level.registryAccess(), "hollow_purple").map(m -> new Params(m).s("hand_sign", "cross_fingers")).orElse("cross_fingers");
    }

    // ---------------------------------------------------------------- debris blocks

    @SubscribeEvent
    static void onRenderStage(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        float partial = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 cam = e.getCamera().getPosition();
        PoseStack pose = e.getPoseStack();
        MultiBufferSource.BufferSource buf = mc.renderBuffers().bufferSource();
        boolean any = false;
        pose.pushPose();
        // the level's own model-view (camera rotation) may already be applied on the render system's stack here;
        // only add it when it is not, so blocks never get the camera turn twice
        if (new Matrix4f(RenderSystem.getModelViewMatrix()).equals(new Matrix4f(), 1e-5f)) pose.mulPose(e.getModelViewMatrix());
        for (Entity en : mc.level.entitiesForRendering()) {
            if (!(en instanceof SpellFx fx) || !"lm_debris".equals(fx.kind())) continue;
            BlockState state = Block.stateById(fx.style());
            if (state.isAir() || state.getRenderShape() != RenderShape.MODEL) continue;
            float age = fx.tickCount + partial;
            Vec3 spawn = fx.getPosition(partial);
            Vec3 p = spawn.add(DebrisPath.offset(fx, spawn, age));
            float s = DebrisPath.scale(fx, age);
            if (s <= 0.01f || p.distanceToSqr(cam) > 64 * 64) continue;
            Vec3 ax = DebrisPath.spinAxis(fx);
            pose.pushPose();
            pose.translate(p.x - cam.x, p.y - cam.y, p.z - cam.z);
            pose.mulPose(Axis.of(new Vector3f((float) ax.x, (float) ax.y, (float) ax.z)).rotationDegrees(DebrisPath.spinDeg(fx, age)));
            pose.scale(s, s, s);
            pose.translate(-0.5, -0.5, -0.5);
            int light = LevelRenderer.getLightColor(mc.level, BlockPos.containing(p));
            int block = Math.max(LightTexture.block(light), 9), sky = LightTexture.sky(light);
            try {
                mc.getBlockRenderer().renderSingleBlock(state, pose, buf, LightTexture.pack(block, sky), OverlayTexture.NO_OVERLAY);
                any = true;
            } catch (Throwable t) {
                // a block model that cannot draw loose is skipped
            }
            pose.popPose();
        }
        pose.popPose();
        if (any) buf.endBatch();
    }

    // ---------------------------------------------------------------- Red's impact frame

    @SubscribeEvent
    static void onGui(RenderGuiEvent.Pre e) {
        if (impactAtMs < 0) return;
        long dt = net.minecraft.Util.getMillis() - impactAtMs;
        if (dt > INVERT_MS + TINT_MS) {
            impactAtMs = -1;
            return;
        }
        boolean reduced = JjkConfig.CLIENT_SPEC.isLoaded() && JjkConfig.REDUCED_FLASHING.get();
        var g = e.getGuiGraphics();
        int w = g.guiWidth(), h = g.guiHeight();
        Matrix4f m = g.pose().last().pose();
        RenderSystem.enableBlend();
        RenderSystem.disableDepthTest();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        if (!reduced && dt < INVERT_MS && impactStrength > 0.15f) {
            // the impact frame: everything inverted, held for about two game ticks
            RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.ONE_MINUS_DST_COLOR, GlStateManager.DestFactor.ZERO,
                    GlStateManager.SourceFactor.ZERO, GlStateManager.DestFactor.ONE);
            quad(m, w, h, 1f, 1f, 1f, 1f);
        } else {
            float a = (1 - Math.max(0, dt - INVERT_MS) / (float) TINT_MS) * (reduced ? 0.12f : 0.3f) * Math.min(1, impactStrength + 0.3f);
            RenderSystem.defaultBlendFunc();
            quad(m, w, h, 1f, 0.18f, 0.25f, Math.max(0, a));
        }
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableDepthTest();
        RenderSystem.disableBlend();
    }

    private static void quad(Matrix4f m, int w, int h, float r, float gr, float b, float a) {
        BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        bb.addVertex(m, 0, h, 0).setColor(r, gr, b, a);
        bb.addVertex(m, w, h, 0).setColor(r, gr, b, a);
        bb.addVertex(m, w, 0, 0).setColor(r, gr, b, a);
        bb.addVertex(m, 0, 0, 0).setColor(r, gr, b, a);
        BufferUploader.drawWithShader(bb.buildOrThrow());
    }

    @SubscribeEvent
    static void onLogout(ClientPlayerNetworkEvent.LoggingOut e) {
        SEEN.clear();
        impactAtMs = -1;
    }
}
