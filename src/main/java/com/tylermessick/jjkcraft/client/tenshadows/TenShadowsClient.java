package com.tylermessick.jjkcraft.client.tenshadows;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.entity.SpellFx;
import com.tylermessick.jjkcraft.entity.tenshadows.TsEntities;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RenderLivingEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

import java.util.HashSet;
import java.util.Set;

/**
 * Ten Shadows on the client: shikigami renderers, and Shadow Travel's look. A player is under the floor while a
 * "st_pool" shape follows them and the sink clip has played out (12 t): they are not drawn at all (body, held items,
 * name, blob shadow), only the pool slides along; your own view gets an ink vignette with a violet edge.
 */
public final class TenShadowsClient {
    private TenShadowsClient() {}

    /** Matches ShadowTravelExec.SINK_T. */
    static final int SINK_T = 12;
    static final Set<Integer> SUBMERGED = new HashSet<>();

    public static boolean submerged(Entity e) {
        return e != null && SUBMERGED.contains(e.getId());
    }

    @EventBusSubscriber(modid = JjkCraft.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class Mod {
        @SubscribeEvent
        static void renderers(EntityRenderersEvent.RegisterRenderers e) {
            e.registerEntityRenderer(TsEntities.DIVINE_DOG.get(), c -> new ShikigamiRenderer<>(c, "divine_dog", 0.45f));
            e.registerEntityRenderer(TsEntities.DIVINE_DOG_TOTALITY.get(), c -> new ShikigamiRenderer<>(c, "divine_dog_totality", 0.7f));
            e.registerEntityRenderer(TsEntities.NUE.get(), c -> new ShikigamiRenderer<>(c, "nue", 0.5f));
            e.registerEntityRenderer(TsEntities.TOAD.get(), c -> new ShikigamiRenderer<>(c, "toad", 0.8f));
            e.registerEntityRenderer(TsEntities.MAX_ELEPHANT.get(), c -> new ShikigamiRenderer<>(c, "max_elephant", 1.0f));
            e.registerEntityRenderer(TsEntities.SHADOW_RABBIT.get(), c -> new ShikigamiRenderer<>(c, "shadow_rabbit", 0.2f));
        }

        @SubscribeEvent
        static void layers(RegisterGuiLayersEvent e) {
            e.registerBelow(VanillaGuiLayers.CROSSHAIR, JjkCraft.id("shadow_travel"), TenShadowsClient::vignette);
        }
    }

    @EventBusSubscriber(modid = JjkCraft.MOD_ID, value = Dist.CLIENT)
    public static final class Game {
        @SubscribeEvent
        static void tick(ClientTickEvent.Post e) {
            Minecraft mc = Minecraft.getInstance();
            SUBMERGED.clear();
            if (mc.level == null) return;
            for (Entity x : mc.level.entitiesForRendering()) {
                if (x instanceof SpellFx fx && "st_pool".equals(fx.kind()) && fx.tickCount >= SINK_T && fx.followId() >= 0) SUBMERGED.add(fx.followId());
            }
        }

        @SubscribeEvent(priority = EventPriority.HIGHEST)
        static void hide(RenderLivingEvent.Pre<?, ?> e) {
            if (e.getEntity() instanceof Player p && submerged(p)) e.setCanceled(true);
        }
    }

    static final net.minecraft.resources.ResourceLocation VIGNETTE = JjkCraft.id("textures/fx/tenshadows/shadow_vignette.png");

    /** Your own view while under: ink creeping in from the edges in liquid fingers, a thin violet line where it ends
     *  (texture drawn by tools/preview/m2-ten-shadows/gen_vignette.py). It breathes slightly so it reads as liquid. */
    static void vignette(GuiGraphics g, DeltaTracker dt) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !submerged(mc.player) || !mc.options.getCameraType().isFirstPerson()) return;
        int w = g.guiWidth(), h = g.guiHeight();
        float t = (mc.player.tickCount + dt.getGameTimeDeltaPartialTick(true)) / 20f;
        int grow = (int) (Math.min(w, h) * (0.015f + 0.012f * (float) Math.sin(t * 1.7f)));
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        com.mojang.blaze3d.systems.RenderSystem.defaultBlendFunc();
        g.blit(VIGNETTE, -grow, -grow, w + 2 * grow, h + 2 * grow, 0, 0, 256, 256, 256, 256);
        com.mojang.blaze3d.systems.RenderSystem.disableBlend();
    }
}
