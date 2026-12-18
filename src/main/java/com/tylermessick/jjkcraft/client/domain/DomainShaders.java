package com.tylermessick.jjkcraft.client.domain;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.tylermessick.jjkcraft.JjkCraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import org.jetbrains.annotations.Nullable;

/**
 * The domain core shaders (assets/jjkcraft/shaders/core, generated with their preview copies by
 * tools/preview/m3/gen_shaders.py): the Unlimited Void sky and its mirror, the Chimera Shadow Garden ink floor, the
 * barrier shell, and the information-overload screen. A shader that fails to load stays null and its effect is skipped.
 */
@EventBusSubscriber(modid = JjkCraft.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class DomainShaders {
    private DomainShaders() {}

    @Nullable static ShaderInstance voidSky, inkFloor, barrier, infoFlood;

    @SubscribeEvent
    static void register(RegisterShadersEvent e) {
        try {
            e.registerShader(new ShaderInstance(e.getResourceProvider(), JjkCraft.id("void_sky"), DefaultVertexFormat.POSITION), s -> voidSky = s);
            e.registerShader(new ShaderInstance(e.getResourceProvider(), JjkCraft.id("ink_floor"), DefaultVertexFormat.POSITION_COLOR), s -> inkFloor = s);
            e.registerShader(new ShaderInstance(e.getResourceProvider(), JjkCraft.id("barrier"), DefaultVertexFormat.POSITION), s -> barrier = s);
            e.registerShader(new ShaderInstance(e.getResourceProvider(), JjkCraft.id("info_flood"), DefaultVertexFormat.POSITION), s -> infoFlood = s);
        } catch (Exception ex) {
            JjkCraft.LOG.error("Domain shaders failed to load", ex);
        }
    }
}
