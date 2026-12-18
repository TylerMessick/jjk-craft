package com.tylermessick.jjkcraft.mixin.client;

import com.tylermessick.jjkcraft.client.cinematic.CinematicDirector;
import com.tylermessick.jjkcraft.client.domain.ClientDomainState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Entering or leaving a domain instance is a dimension change, and vanilla covers it with the "Loading terrain" screen,
 * which would cut into the expansion cinematic and the collapse. While a domain transition is under way the screen
 * draws nothing, so the cinematic and the world carry on under it; it still closes itself as usual.
 */
@Mixin(ReceivingLevelScreen.class)
public abstract class ReceivingLevelScreenMixin {
    private static final ResourceLocation DOMAIN_DIM = ResourceLocation.fromNamespaceAndPath("jjkcraft", "domain");

    private static boolean jjkcraft$domainTransition() {
        Minecraft mc = Minecraft.getInstance();
        if (CinematicDirector.locked() || ClientDomainState.active()) return true;
        if (mc.level == null) return false;
        if (mc.level.dimension().location().equals(DOMAIN_DIM)) return true;
        // just returned from a domain: the NONE state arrived a moment before the level changed
        return ClientDomainState.phaseSince > 0 && Math.abs(mc.level.getGameTime() - ClientDomainState.phaseSince) < 100;
    }

    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void jjkcraft$render(GuiGraphics g, int mx, int my, float partial, CallbackInfo ci) {
        if (jjkcraft$domainTransition()) ci.cancel();
    }

    @Inject(method = "renderBackground", at = @At("HEAD"), cancellable = true)
    private void jjkcraft$background(GuiGraphics g, int mx, int my, float partial, CallbackInfo ci) {
        if (jjkcraft$domainTransition()) ci.cancel();
    }
}
