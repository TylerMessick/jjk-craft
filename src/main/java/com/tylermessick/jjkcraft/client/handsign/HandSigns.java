package com.tylermessick.jjkcraft.client.handsign;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.tylermessick.jjkcraft.JjkCraft;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import software.bernie.geckolib.animation.Animation;
import software.bernie.geckolib.cache.GeckoLibCache;
import software.bernie.geckolib.loading.object.BakedAnimations;

import java.util.HashMap;
import java.util.Map;

/**
 * The Hand Sign Layer (Design tab, Animation spec): when a cast with a hand_sign starts, that caster's sign plays for
 * the clip's frames, holds a moment, then fades out. First person: drawn in front of the camera in place of the
 * vanilla arms (RenderHandEvent). Third person, for every player (and yourself with a detached camera): drawn in front
 * of the caster's chest, turned with the body. The model faces -Z like an entity model, so third person uses the same
 * 180 - bodyYaw turn as GeckoLib's entity renderer and first person needs none.
 */
@EventBusSubscriber(modid = JjkCraft.MOD_ID, value = Dist.CLIENT)
public final class HandSigns {
    private HandSigns() {}

    /** Ticks a sign holds its last frame before fading, and the fade length. */
    public static final int HOLD_T = 8, FADE_T = 6;
    /** First person: wrist position in camera space (blocks) and scale (model pixels are 1/16 block at scale 1). */
    static final float FP_Y = -0.40f, FP_Z = -0.70f, FP_SCALE = 0.60f;
    /** First person: extra lift for signs held with the fingers pointing ahead (toad), which would otherwise lie along
     *  the bottom edge of the screen while the upright signs stand in the lower middle. */
    static final Map<String, Float> FP_LIFT = Map.of("toad", 0.13f);
    /** Third person: wrist height above the feet, distance in front of the chest, scale. */
    static final float TP_Y = 1.02f, TP_FWD = 0.36f, TP_SCALE = 0.85f, TP_CROUCH = 0.22f;

    private record Active(HandSignAnimatable anim, long start, int length) {}

    private static final Map<Integer, Active> ACTIVE = new HashMap<>();
    private static HandSignRenderer renderer;

    private static HandSignRenderer renderer() {
        if (renderer == null) renderer = new HandSignRenderer();
        return renderer;
    }

    static long now() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level == null ? 0 : mc.level.getGameTime();
    }

    /** Starts {@code clip} for the caster (replacing any sign it was making). */
    public static void start(int casterId, String clip, int seed) {
        int len = 12;
        BakedAnimations anims = GeckoLibCache.getBakedAnimations().get(HandSignRenderer.ANIMS);
        if (anims != null) {
            Animation a = anims.getAnimation(clip);
            if (a == null) {
                JjkCraft.LOG.warn("hand sign clip '{}' not found", clip);
                return;
            }
            len = Math.max(4, (int) Math.ceil(a.length()));
        }
        ACTIVE.put(casterId, new Active(new HandSignAnimatable(clip), now(), len));
    }

    public static void stop(int casterId) {
        ACTIVE.remove(casterId);
    }

    public static void clear() {
        ACTIVE.clear();
    }

    /** True while {@code entityId} is showing a sign (any alpha). */
    public static boolean showing(int entityId) {
        return alpha(entityId, 0) > 0;
    }

    /** Current opacity of the caster's sign: 1 through the clip and hold, then fading to 0. */
    public static float alpha(int entityId, float partial) {
        Active a = ACTIVE.get(entityId);
        if (a == null) return 0f;
        float t = now() - a.start + partial;
        float end = a.length + HOLD_T;
        if (t < end) return 1f;
        float f = 1f - (t - end) / FADE_T;
        if (f <= 0) {
            ACTIVE.remove(entityId);
            return 0f;
        }
        return f;
    }

    // ---------------------------------------------------------------- first person

    // Epic Fight's first-person model cancels the vanilla hand pass, so listen to cancelled events as well
    @SubscribeEvent(priority = net.neoforged.bus.api.EventPriority.LOWEST, receiveCanceled = true)
    static void onRenderHand(RenderHandEvent e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        int id = mc.player.getId();
        float a = alpha(id, e.getPartialTick());
        if (a <= 0) return;
        if (e.getHand() == InteractionHand.MAIN_HAND) {
            Active act = ACTIVE.get(id);
            if (act == null) return;
            act.anim.alpha = a;
            PoseStack ps = e.getPoseStack();
            ps.pushPose();
            ps.translate(0, FP_Y + FP_LIFT.getOrDefault(act.anim.clip, 0f) - (1 - a) * 0.12f, FP_Z);
            ps.scale(FP_SCALE, FP_SCALE, FP_SCALE);
            renderer().render(ps, act.anim, e.getMultiBufferSource(), null, null, e.getPackedLight(), e.getPartialTick());
            ps.popPose();
        }
        // the sign replaces the vanilla arms for its frames; they come back as it fades
        if (a > 0.5f) e.setCanceled(true);
    }

    // ---------------------------------------------------------------- third person (all players)

    /** Called from the world render pass with a camera-relative pose (see ClientEvents). */
    public static void renderWorld(PoseStack pose, Camera cam, float partial) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || ACTIVE.isEmpty()) return;
        MultiBufferSource.BufferSource buf = mc.renderBuffers().bufferSource();
        Vec3 camPos = cam.getPosition();
        boolean any = false;
        for (Map.Entry<Integer, Active> en : Map.copyOf(ACTIVE).entrySet()) {
            Entity ent = mc.level.getEntity(en.getKey());
            if (!(ent instanceof LivingEntity le) || ent.isInvisible()) continue;
            if (ent == mc.player && !cam.isDetached()) continue; // first person draws its own
            float a = alpha(en.getKey(), partial);
            if (a <= 0) continue;
            Active act = en.getValue();
            act.anim.alpha = a;
            Vec3 p = ent.getPosition(partial).subtract(camPos);
            float bodyYaw = Mth.rotLerp(partial, le.yBodyRotO, le.yBodyRot);
            pose.pushPose();
            pose.translate(p.x, p.y, p.z);
            pose.mulPose(Axis.YP.rotationDegrees(180f - bodyYaw));
            float y = TP_Y * le.getScale() - (le.isCrouching() ? TP_CROUCH : 0);
            pose.translate(0, y, -TP_FWD * le.getScale());
            float s = TP_SCALE * le.getScale();
            pose.scale(s, s, s);
            int light = LevelRenderer.getLightColor(mc.level, BlockPos.containing(ent.getX(), ent.getY() + y, ent.getZ()));
            renderer().render(pose, act.anim, buf, null, null, light, partial);
            pose.popPose();
            any = true;
        }
        if (any) buf.endBatch();
    }
}
