package com.tylermessick.jjkcraft.client.input;

import com.mojang.blaze3d.platform.InputConstants;
import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.client.cinematic.CinematicDirector;
import com.tylermessick.jjkcraft.core.ModAttachments;
import com.tylermessick.jjkcraft.net.C2SAttackStamp;
import com.tylermessick.jjkcraft.net.C2SToggleState;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/** Default keys (Design tab): hold Left Alt = CE Reinforcement. Attack presses are stamped for Black Flash timing. */
public final class Keys {
    private Keys() {}

    public static final String CATEGORY = "key.categories.jjkcraft";
    public static final KeyMapping REINFORCE = new KeyMapping("key.jjkcraft.reinforce", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_LEFT_ALT, CATEGORY);
    /** M3 keys. Each owner reads isDown() in its own client tick handler and sends C2S_ToggleState. */
    public static final KeyMapping DOMAIN = new KeyMapping("key.jjkcraft.domain", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_G, CATEGORY);
    public static final KeyMapping SIMPLE_DOMAIN = new KeyMapping("key.jjkcraft.simple_domain", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_N, CATEGORY);
    public static final KeyMapping RCT = new KeyMapping("key.jjkcraft.rct", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_H, CATEGORY);

    private static boolean sentReinforce;
    /** Set by the smoke scene to hold reinforcement without a real key. */
    public static boolean forceReinforce;

    @EventBusSubscriber(modid = JjkCraft.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    static final class ModBus {
        @SubscribeEvent
        static void onKeys(RegisterKeyMappingsEvent e) {
            e.register(REINFORCE);
            e.register(DOMAIN);
            e.register(SIMPLE_DOMAIN);
            e.register(RCT);
        }
    }

    @EventBusSubscriber(modid = JjkCraft.MOD_ID, value = Dist.CLIENT)
    static final class GameBus {
        @SubscribeEvent
        static void onTick(ClientTickEvent.Post e) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null || mc.getConnection() == null) {
                sentReinforce = false;
                return;
            }
            boolean want = (REINFORCE.isDown() || forceReinforce) && mc.screen == null && !CinematicDirector.locked()
                    && mc.player.getData(ModAttachments.SORCERER).origin.hasCe();
            if (want != sentReinforce) {
                sentReinforce = want;
                PacketDistributor.sendToServer(new C2SToggleState(C2SToggleState.REINFORCE, want));
            }
        }

        @SubscribeEvent
        static void onMouse(InputEvent.MouseButton.Pre e) {
            Minecraft mc = Minecraft.getInstance();
            if (e.getAction() != GLFW.GLFW_PRESS || mc.player == null || mc.screen != null) return;
            if (mc.options.keyAttack.matchesMouse(e.getButton())) stampAttack();
        }

        @SubscribeEvent
        static void onKey(InputEvent.Key e) {
            Minecraft mc = Minecraft.getInstance();
            if (e.getAction() != GLFW.GLFW_PRESS || mc.player == null || mc.screen != null) return;
            if (mc.options.keyAttack.matches(e.getKey(), e.getScanCode())) stampAttack();
        }
    }

    /** Estimate of the server's game time right now: the client clock plus one-way latency. */
    public static long serverTickEstimate() {
        Minecraft mc = Minecraft.getInstance();
        long t = mc.level == null ? 0 : mc.level.getGameTime();
        if (mc.getConnection() != null && mc.player != null) {
            PlayerInfo info = mc.getConnection().getPlayerInfo(mc.player.getUUID());
            if (info != null) t += Math.round(info.getLatency() / 2.0 / 50.0);
        }
        return t;
    }

    public static void stampAttack() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !mc.player.getData(ModAttachments.SORCERER).reinforcing) return;
        PacketDistributor.sendToServer(new C2SAttackStamp(serverTickEstimate()));
    }
}
