package com.tylermessick.jjkcraft.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.tylermessick.jjkcraft.client.strawdoll.StrawDollProps;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import yesman.epicfight.api.utils.math.OpenMatrix4f;
import yesman.epicfight.client.renderer.patched.layer.PatchedItemInHandLayer;
import yesman.epicfight.world.capabilities.entitypatch.LivingEntityPatch;

/**
 * Straw Doll: while a cast shows its hand props (hammer, nails, doll) the items actually held are not drawn, so a held
 * sword or block never overlaps the hammer. Epic Fight draws held items through this layer for every patched
 * living entity. (First person in the vanilla hand pass is handled by StrawDollFirstPerson.)
 */
@Mixin(value = PatchedItemInHandLayer.class, remap = false)
public abstract class PatchedItemInHandLayerMixin {
    @SuppressWarnings("rawtypes")
    @Inject(method = "renderLayer", at = @At("HEAD"), cancellable = true, remap = false)
    private void jjkcraft$hideDuringStrawDoll(LivingEntityPatch patch, LivingEntity entity, RenderLayer layer, PoseStack pose,
                                              MultiBufferSource buffers, int light, OpenMatrix4f[] poses, float bob, float yaw,
                                              float pitch, float partial, CallbackInfo ci) {
        if (StrawDollProps.hidesHeldItems(entity) || com.tylermessick.jjkcraft.client.sentencing.GavelProps.hidesHeldItems(entity)) ci.cancel();
    }
}
