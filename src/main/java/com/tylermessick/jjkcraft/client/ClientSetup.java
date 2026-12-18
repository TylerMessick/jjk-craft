package com.tylermessick.jjkcraft.client;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.client.hud.CeBar;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

@EventBusSubscriber(modid = JjkCraft.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ClientSetup {
    private ClientSetup() {}

    @SubscribeEvent
    static void onRenderers(net.neoforged.neoforge.client.event.EntityRenderersEvent.RegisterRenderers e) {
        e.registerEntityRenderer(com.tylermessick.jjkcraft.registry.ModRegistries.TRAINING_DUMMY.get(),
                ctx -> new software.bernie.geckolib.renderer.GeoEntityRenderer<>(ctx,
                        new software.bernie.geckolib.model.DefaultedEntityGeoModel<>(JjkCraft.id("training_dummy"))));
        e.registerEntityRenderer(com.tylermessick.jjkcraft.registry.ModRegistries.DOMAIN_BARRIER.get(),
                com.tylermessick.jjkcraft.client.domain.BarrierRenderer::new);
        e.registerEntityRenderer(com.tylermessick.jjkcraft.registry.ModRegistries.SPELL_FX.get(),
                com.tylermessick.jjkcraft.client.spell.SpellFxRenderer::new);
    }

    @SubscribeEvent
    static void onGuiLayers(RegisterGuiLayersEvent e) {
        e.registerAbove(VanillaGuiLayers.FOOD_LEVEL, JjkCraft.id("ce_bar"), new CeBar());
        e.registerAbove(JjkCraft.id("ce_bar"), JjkCraft.id("state_icons"), new com.tylermessick.jjkcraft.client.hud.ZoneIcon());
        e.registerAbove(VanillaGuiLayers.HOTBAR, JjkCraft.id("technique_bar"), new com.tylermessick.jjkcraft.client.hud.TechniqueBar());
        e.registerAboveAll(JjkCraft.id("cinematic"), new com.tylermessick.jjkcraft.client.cinematic.CinematicOverlay());
    }
}
