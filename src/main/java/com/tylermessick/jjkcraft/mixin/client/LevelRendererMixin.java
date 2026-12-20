package com.tylermessick.jjkcraft.mixin.client;

import com.tylermessick.jjkcraft.client.domain.VoidInterior;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Unlimited Void: inside the void the level's blocks are not drawn (the floor is the mirror, the sky the void). */
@Mixin(LevelRenderer.class)
public abstract class LevelRendererMixin {
    @Inject(method = "renderSectionLayer(Lnet/minecraft/client/renderer/RenderType;DDDLorg/joml/Matrix4f;Lorg/joml/Matrix4f;)V",
            at = @At("HEAD"), cancellable = true)
    private void jjkcraft$voidHidesBlocks(RenderType type, double x, double y, double z, Matrix4f frustum, Matrix4f proj, CallbackInfo ci) {
        if (VoidInterior.hideTerrain() || com.tylermessick.jjkcraft.client.sentencing.Courtroom.hideTerrain()) ci.cancel();
    }

    @Inject(method = "renderClouds(Lcom/mojang/blaze3d/vertex/PoseStack;Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;FDDD)V",
            at = @At("HEAD"), cancellable = true)
    private void jjkcraft$voidHasNoClouds(com.mojang.blaze3d.vertex.PoseStack pose, Matrix4f frustum, Matrix4f proj, float partial,
                                          double x, double y, double z, CallbackInfo ci) {
        if (VoidInterior.hideTerrain() || com.tylermessick.jjkcraft.client.sentencing.Courtroom.hideTerrain()) ci.cancel();
    }
}
