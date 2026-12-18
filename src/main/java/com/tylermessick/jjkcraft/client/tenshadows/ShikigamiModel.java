package com.tylermessick.jjkcraft.client.tenshadows;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.entity.tenshadows.DivineDog;
import com.tylermessick.jjkcraft.entity.tenshadows.Shikigami;
import com.tylermessick.jjkcraft.entity.tenshadows.Toad;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.model.GeoModel;

/**
 * GeckoLib model for every shikigami: geo/animation/texture by id (Divine Dogs pick the white or black skin, Totality
 * its own model). The Toad's tongue chain is driven here: tongue_1..8 are stretched to the real distance to what it
 * holds and the whole tongue is aimed at it in world space (the clip's body and head pitch taken off), with a slight
 * sag while it flies out.
 */
public class ShikigamiModel<T extends Shikigami> extends GeoModel<T> {
    private final String id;

    public ShikigamiModel(String id) {
        this.id = id;
    }

    private String geoId(T e) {
        if (e instanceof DivineDog d && d.totality()) return "divine_dog_totality";
        return id;
    }

    @Override
    public ResourceLocation getModelResource(T e) {
        return JjkCraft.id("geo/entity/" + geoId(e) + ".geo.json");
    }

    @Override
    public ResourceLocation getAnimationResource(T e) {
        return JjkCraft.id("animations/entity/" + geoId(e) + ".animation.json");
    }

    @Override
    public ResourceLocation getTextureResource(T e) {
        if (e instanceof DivineDog d) {
            return JjkCraft.id("textures/entity/" + switch (d.variant()) {
                case DivineDog.BLACK -> "divine_dog_black";
                case DivineDog.TOTALITY -> "divine_dog_totality";
                default -> "divine_dog_white";
            } + ".png");
        }
        return JjkCraft.id("textures/entity/" + id + ".png");
    }

    @Override
    public void setCustomAnimations(T e, long instanceId, AnimationState<T> state) {
        super.setCustomAnimations(e, instanceId, state);
        if (e instanceof Toad toad) tongue(toad, state.getPartialTick());
    }

    private void tongue(Toad t, float partial) {
        float ext = Mth.lerp(partial, t.clientExtO, t.clientExt);
        boolean lashing = t.actionId() == Toad.TONGUE;
        if (!lashing && ext <= 0.001f) return;
        GeoBone tongue = getAnimationProcessor().getBone("tongue");
        if (tongue == null) return;
        float yawDeg = Mth.lerp(partial, t.yBodyRotO, t.yBodyRot);
        Vec3 pos = t.getPosition(partial);
        double y = Math.toRadians(yawDeg);
        Vec3 f = new Vec3(-Math.sin(y), 0, Math.cos(y)), left = new Vec3(Math.cos(y), 0, Math.sin(y));
        Vec3 mouth = pos.add(f.scale(15 / 16.0)).add(0, 8 / 16.0, 0);
        Vec3 end = t.tongueEnd();
        Entity held = t.tongueTarget() >= 0 ? t.level().getEntity(t.tongueTarget()) : null;
        if (held != null) end = held.getPosition(partial).add(0, held.getBbHeight() * 0.55, 0);
        Vec3 d = end.subtract(mouth);
        double fw = d.dot(f), lw = d.dot(left);
        float len = (float) d.length() * ext;
        float rotY = (float) Math.atan2(lw, fw), rotX = (float) Math.atan2(d.y, Math.sqrt(fw * fw + lw * lw));
        // the tongue hangs off head <- body: aim it in world space by taking off their pitch
        GeoBone head = getAnimationProcessor().getBone("head"), body = getAnimationProcessor().getBone("body");
        float parent = (head != null ? head.getRotX() : 0) + (body != null ? body.getRotX() : 0);
        tongue.setRotX(rotX - parent);
        tongue.setRotY(rotY);
        tongue.setRotZ(0);
        GeoBone jaw = getAnimationProcessor().getBone("jaw");
        if (jaw != null && ext > 0.001f) jaw.setRotX((float) Math.toRadians(-30));
        float sag = Math.min(6f, len * 0.9f) * (1 - ext * 0.6f);
        for (int k = 1; k <= 8; k++) {
            GeoBone b = getAnimationProcessor().getBone("tongue_" + k);
            if (b == null) continue;
            b.setPosX(0);
            b.setPosY((float) (-sag * Math.sin(Math.PI * (k - 1) / 8)));
            b.setPosZ(-2 * len * (k - 1));
            b.setScaleX(1);
            b.setScaleY(1);
            b.setScaleZ(ext > 0.001f ? Math.max(0.001f, len) : 0.001f);
        }
        GeoBone tip = getAnimationProcessor().getBone("tongue_tip");
        if (tip != null) {
            tip.setPosX(0);
            tip.setPosY(0);
            tip.setPosZ(-16 * len);
            tip.setScaleX(1.15f);
            tip.setScaleY(1.15f);
            tip.setScaleZ(1);
        }
    }
}
