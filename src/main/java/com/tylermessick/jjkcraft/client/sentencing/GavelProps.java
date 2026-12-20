package com.tylermessick.jjkcraft.client.sentencing;

import com.mojang.blaze3d.vertex.PoseStack;
import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.client.spell.FxCanvas;
import com.tylermessick.jjkcraft.client.spell.Pal;
import com.tylermessick.jjkcraft.client.strawdoll.Painter;
import com.tylermessick.jjkcraft.entity.SpellFx;
import com.tylermessick.jjkcraft.move.sentencing.SentencingMoves;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import yesman.epicfight.api.utils.math.MathUtils;
import yesman.epicfight.api.utils.math.OpenMatrix4f;
import yesman.epicfight.client.events.engine.RenderEngine;
import yesman.epicfight.client.renderer.patched.item.RenderItemBase;
import yesman.epicfight.client.renderer.patched.layer.PatchedLayer;
import yesman.epicfight.model.armature.HumanoidArmature;
import yesman.epicfight.world.capabilities.entitypatch.LivingEntityPatch;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Deadly Sentencing's hand props, drawn as an Epic Fight layer on the player so they ride the animated arm: the gavel
 * (Gavel Strike, Judgeman), the gavel growing to 5 blocks for Gavel Grow, and the Executioner's Sword while it is
 * drawn. Which prop and from when comes from the caster's ds_prop shape (style bits, size = the grown length).
 */
public final class GavelProps extends PatchedLayer<LivingEntity, LivingEntityPatch<LivingEntity>, EntityModel<LivingEntity>,
        RenderLayer<LivingEntity, EntityModel<LivingEntity>>> {
    private static final Set<String> FAILED = new HashSet<>();
    /** Model length of the gavel in hand (blocks): 16 model units at the handheld scale 0.85. */
    static final float GAVEL_LEN = 0.85f;
    /** Frames the props were drawn (smoke diagnostics). */
    public static volatile int frames;

    @Override
    protected void renderLayer(LivingEntityPatch<LivingEntity> patch, LivingEntity entity, RenderLayer<LivingEntity, EntityModel<LivingEntity>> layer,
                               PoseStack pose, MultiBufferSource buffers, int light, OpenMatrix4f[] poses, float bob, float yaw, float pitch,
                               float partial) {
        try {
            draw(patch, entity, pose, buffers, light, poses, partial);
        } catch (Throwable t) {
            if (FAILED.add(t.getClass().getName())) JjkCraft.LOG.error("deadly sentencing props failed to draw", t);
        }
    }

    static SpellFx findProp(LivingEntity e) {
        List<SpellFx> l = e.level().getEntitiesOfClass(SpellFx.class, e.getBoundingBox().inflate(1.0),
                f -> f.followId() == e.getId() && SentencingMoves.FX_PROP.equals(f.kind()));
        SpellFx best = null;
        for (SpellFx f : l) if (best == null || f.tickCount < best.tickCount) best = f;
        return best;
    }

    /** True while a prop takes the right hand (the held item is not drawn then). */
    public static boolean hidesHeldItems(LivingEntity e) {
        try {
            return e != null && e.level() != null && findProp(e) != null;
        } catch (Throwable t) {
            return false;
        }
    }

    /** Gavel Grow's scale over the cast clip (18 ticks: grows through the antic, held through the sweep, back by 16). */
    static float growScale(float age, float target) {
        float up = Mth.clamp(age / 6f, 0f, 1f), down = Mth.clamp((age - 11f) / 5f, 0f, 1f);
        float k = SentencingKinds.ease(up) * (1 - down * down);
        return 1f + (target - 1f) * k;
    }

    private void draw(LivingEntityPatch<LivingEntity> patch, LivingEntity e, PoseStack pose, MultiBufferSource buffers, int light,
                      OpenMatrix4f[] poses, float partial) {
        SpellFx prop = findProp(e);
        if (prop == null || !(patch.getArmature() instanceof HumanoidArmature)) return;
        int style = prop.style();
        float age = prop.tickCount + partial;
        boolean sword = (style & SentencingMoves.PROP_SWORD) != 0;
        boolean grow = (style & SentencingMoves.PROP_GROW) != 0;
        float scale = 1f;
        if (grow) scale = growScale(age, Math.max(1f, prop.size() / GAVEL_LEN));
        if (sword) {
            float in = Mth.clamp(age / 6f, 0f, 1f);
            float put = prop.len() > 0 ? Mth.clamp((age - prop.len()) / 14f, 0f, 1f) : 0f;
            scale = Math.max(0.01f, SentencingKinds.ease(in) * (1 - put));
        }
        ItemStack stack = new ItemStack(sword ? SentencingMoves.SWORD.get() : SentencingMoves.GAVEL.get());
        RenderItemBase rib = RenderEngine.getInstance().getItemRenderer(stack);
        OpenMatrix4f corr = rib.getCorrectionMatrix(patch, InteractionHand.MAIN_HAND, poses);
        pose.pushPose();
        MathUtils.mulStack(pose, corr);
        pose.scale(scale, scale, scale);
        Matrix4f grip = new Matrix4f(pose.last().pose());
        Minecraft.getInstance().getEntityRenderDispatcher().getItemInHandRenderer()
                .renderItem(e, stack, ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, false, pose, buffers, light);
        pose.popPose();
        frames++;

        // the cursed energy on the prop: in the gavel's head (or along the sword's edge), in the item model's frame
        Matrix4f m = new Matrix4f(grip).translate(0, (sword ? 6f : 4f) / 16f, 0.5f / 16f)
                .rotate(new Quaternionf().rotationXYZ(0, -90 * Mth.DEG_TO_RAD, 55 * Mth.DEG_TO_RAD))
                .scale(0.85f).translate(-0.5f, -0.5f, -0.5f);
        Pal pal = Pal.of(SentencingMoves.TECHNIQUE);
        Painter p = new Painter(new Matrix4f(), buffers, Vec3.ZERO, light);
        if (sword) {
            float a = 0.35f * scale;
            Vec3 lo = point(m, 0, 4f), hi = point(m, 0, 20f);
            p.ribbon(FxCanvas.Layer.GLOW, lo, hi, 0.16 * scale, 0.08 * scale, FxCanvas.argb(a, pal.mid()), FxCanvas.argb(a * 0.6f, pal.light()));
            return;
        }
        Vec3 head = point(m, 0, 4.2f);
        int contact = (style & SentencingMoves.PROP_CALL) != 0 ? 12 : grow ? 9 : 7;
        float charge = Mth.clamp((age - 1f) / (contact - 1f), 0f, 1f), after = Mth.clamp((age - contact) / 6f, 0f, 1f);
        float k = age < contact ? charge * 0.55f : (1f - after);
        if (k > 0.02f) {
            double r = (0.25 + 0.3 * k) * (grow ? scale * 0.6 : 1);
            p.glow(head, r, FxCanvas.argb(0.3f * k, pal.light()));
            p.star(FxCanvas.Layer.HOT, head, r * 0.8, 0.03, age * 6, FxCanvas.argb(0.7f * k, pal.light()));
        }
    }

    /** A point of the item model (upright coordinates, x/y in model units from the centre) turned -45 degrees. */
    static Vec3 point(Matrix4f m, float hx, float hy) {
        double c = Math.cos(Math.toRadians(-45)), s = Math.sin(Math.toRadians(-45));
        Vector3f v = m.transformPosition(new Vector3f((float) (8 + hx * c - hy * s) / 16f, (float) (8 + hx * s + hy * c) / 16f, 0.5f));
        return new Vec3(v.x(), v.y(), v.z());
    }
}
