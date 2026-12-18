package com.tylermessick.jjkcraft.client.strawdoll;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.client.cinematic.CinematicDirector;
import com.tylermessick.jjkcraft.config.JjkConfig;
import com.tylermessick.jjkcraft.entity.SpellFx;
import com.tylermessick.jjkcraft.move.strawdoll.SdFx;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.NeoForge;
import yesman.epicfight.api.client.event.EpicFightClientEventHooks;
import yesman.epicfight.client.renderer.patched.entity.PatchedEntityRenderer;
import yesman.epicfight.client.renderer.patched.entity.PatchedLivingEntityRenderer;

import java.util.HashSet;
import java.util.Set;

/**
 * Straw Doll client wiring (called from the mod constructor on the client only): the hand-prop layer on Epic Fight's
 * player renderer, and the camera kick of the heavy hits (Hammer Slam, Hairpin bursts, the Resonance nail of light),
 * felt within a few blocks and scaled by the screen shake setting. Cinematics keep their own shake track.
 */
public final class StrawDollClient {
    private StrawDollClient() {}

    private static final Set<Integer> SEEN = new HashSet<>();
    private static float trauma;
    private static long last = System.nanoTime();

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void init(IEventBus modBus) {
        EpicFightClientEventHooks.Registry.MODIFY_PATCHED_ENTITY.registerEvent(event -> {
            try {
                PatchedEntityRenderer r = event.get(EntityType.PLAYER);
                if (r instanceof PatchedLivingEntityRenderer plr) plr.addCustomLayer((StrawDollProps) new StrawDollProps());
            } catch (Throwable t) {
                JjkCraft.LOG.error("could not add the Straw Doll prop layer to Epic Fight's player renderer", t);
            }
        });
        StrawDollFirstPerson.init();
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, e -> tick());
        NeoForge.EVENT_BUS.addListener(ViewportEvent.ComputeCameraAngles.class, StrawDollClient::camera);
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            SEEN.clear();
            return;
        }
        LivingEntity me = mc.player;
        for (SpellFx fx : mc.level.getEntitiesOfClass(SpellFx.class, me.getBoundingBox().inflate(24))) {
            if (!SEEN.add(fx.getId())) continue;
            float amount = switch (fx.kind()) {
                case SdFx.SLAM -> 0.5f;
                case SdFx.HAIRPIN -> 0.22f;
                case SdFx.LIGHT_NAIL -> 0.35f;
                default -> 0f;
            };
            if (amount <= 0 || CinematicDirector.cameraActive()) continue;
            float near = 1f - Mth.clamp((float) fx.distanceTo(me) / 24f, 0f, 1f);
            trauma = Math.min(1f, trauma + amount * near);
        }
        if (mc.level.getGameTime() % 40 == 0) {
            SEEN.removeIf(id -> mc.level.getEntity(id) == null);
            StrawDollProps.prune(mc.level);
        }
    }

    private static void camera(ViewportEvent.ComputeCameraAngles e) {
        long n = System.nanoTime();
        float dt = Math.min(0.1f, (n - last) / 1e9f);
        last = n;
        if (trauma <= 0) return;
        trauma = Math.max(0f, trauma - 2.2f * dt);
        if (CinematicDirector.cameraActive()) return;
        float scale = JjkConfig.CLIENT_SPEC.isLoaded() ? JjkConfig.SCREEN_SHAKE_SCALE.get().floatValue() : 1f;
        float s = trauma * trauma * scale;
        float time = (float) (e.getPartialTick() + (Minecraft.getInstance().level == null ? 0 : Minecraft.getInstance().level.getGameTime()));
        e.setYaw(e.getYaw() + 3.5f * s * Mth.sin(time * 2.1f));
        e.setPitch(e.getPitch() + 3.0f * s * Mth.sin(time * 2.9f + 1.3f));
        e.setRoll(e.getRoll() + 2.5f * s * Mth.sin(time * 3.7f + 2.1f));
    }
}
