package com.tylermessick.jjkcraft.mixin.client;

import com.tylermessick.jjkcraft.client.ClientEvents;
import com.tylermessick.jjkcraft.client.cinematic.CinematicDirector;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Hands the camera to the Cinematic Director while a cinematic plays (and for the 4-frame blend back). */
@Mixin(Camera.class)
public abstract class CameraMixin {
    @Shadow private boolean detached;

    @Shadow protected abstract void setPosition(Vec3 pos);

    @Shadow protected abstract void setRotation(float yaw, float pitch, float roll);

    @Shadow public abstract float getYRot();

    @Shadow public abstract float getXRot();

    @Shadow public abstract Vec3 getPosition();

    @Inject(method = "setup", at = @At("TAIL"))
    private void jjkcraft$cinematic(BlockGetter level, Entity entity, boolean detached, boolean mirror, float partial, CallbackInfo ci) {
        if (!CinematicDirector.cameraActive()) {
            ClientEvents.CinematicCamera.fov = -1;
            return;
        }
        float fov = Minecraft.getInstance().options.fov().get();
        double[] cam = CinematicDirector.camera(partial, getPosition(), getYRot(), getXRot(), fov);
        if (cam == null) return;
        setPosition(new Vec3(cam[0], cam[1], cam[2]));
        setRotation((float) cam[3], (float) cam[4], (float) cam[5]);
        ClientEvents.CinematicCamera.fov = (float) cam[6];
        if (CinematicDirector.locked()) this.detached = true;
    }
}
