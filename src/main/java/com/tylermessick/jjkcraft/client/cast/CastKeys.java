package com.tylermessick.jjkcraft.client.cast;

import com.mojang.blaze3d.platform.InputConstants;
import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.client.cinematic.CinematicDirector;
import com.tylermessick.jjkcraft.config.JjkConfig;
import com.tylermessick.jjkcraft.core.ModAttachments;
import com.tylermessick.jjkcraft.core.SorcererData;
import com.tylermessick.jjkcraft.data.MoveDef;
import com.tylermessick.jjkcraft.move.Moves;
import com.tylermessick.jjkcraft.net.C2SCastRequest;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Technique keys Z X C V B (rebindable, category "Jujutsu Craft"). A key whose slot has a hold variant (Blue hold,
 * V_hold Rabbit Escape, ...) waits: released before hold_threshold_t ticks (client config, default 6) it sends a tap,
 * held that long it sends a hold. Every other slot sends its press at once (charge moves like Red then charge until
 * released). The release is always sent so charges fire and holds end.
 */
public final class CastKeys {
    private CastKeys() {}

    public static final Map<String, KeyMapping> KEYS = new LinkedHashMap<>();

    static {
        int[] codes = {GLFW.GLFW_KEY_Z, GLFW.GLFW_KEY_X, GLFW.GLFW_KEY_C, GLFW.GLFW_KEY_V, GLFW.GLFW_KEY_B};
        for (int i = 0; i < Moves.SLOTS.size(); i++) {
            String s = Moves.SLOTS.get(i);
            KEYS.put(s, new KeyMapping("key.jjkcraft.slot_" + s, KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, codes[i],
                    "key.categories.jjkcraft"));
        }
    }

    private static final class SlotInput {
        boolean down;
        int held;
        boolean sent;
    }

    private static final Map<String, SlotInput> INPUT = new LinkedHashMap<>();
    /** Slots the smoke scene holds down without a real key. */
    private static final Set<String> FORCED = new HashSet<>();

    /** Smoke/test hook: hold or let go of a slot key as if it were pressed. */
    public static void force(String slot, boolean down) {
        if (down) FORCED.add(slot);
        else FORCED.remove(slot);
    }

    @EventBusSubscriber(modid = JjkCraft.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    static final class ModBus {
        @SubscribeEvent
        static void onKeys(RegisterKeyMappingsEvent e) {
            KEYS.values().forEach(e::register);
        }
    }

    @EventBusSubscriber(modid = JjkCraft.MOD_ID, value = Dist.CLIENT)
    static final class GameBus {
        @SubscribeEvent
        static void onTick(ClientTickEvent.Post e) {
            Minecraft mc = Minecraft.getInstance();
            LocalPlayer pl = mc.player;
            if (pl == null || mc.getConnection() == null) {
                INPUT.clear();
                return;
            }
            boolean usable = mc.screen == null && !CinematicDirector.locked() && pl.getData(ModAttachments.SORCERER).technique != null;
            for (String slot : Moves.SLOTS) {
                SlotInput in = INPUT.computeIfAbsent(slot, k -> new SlotInput());
                boolean down = usable && (KEYS.get(slot).isDown() || FORCED.contains(slot));
                if (down && !in.down) {
                    in.down = true;
                    in.held = 0;
                    in.sent = false;
                    if (!waitsForHold(pl, slot)) {
                        send(pl, slot, C2SCastRequest.PRESS, false);
                        in.sent = true;
                    }
                } else if (down) {
                    in.held++;
                    if (!in.sent && in.held >= JjkConfig.holdThreshold()) {
                        send(pl, slot, C2SCastRequest.PRESS, true);
                        in.sent = true;
                    }
                } else if (in.down) {
                    in.down = false;
                    if (!in.sent) send(pl, slot, C2SCastRequest.PRESS, false);
                    send(pl, slot, C2SCastRequest.RELEASE, false);
                }
            }
        }
    }

    /** True if this slot has a usable hold variant, so a press must wait to see whether it is a tap or a hold. */
    static boolean waitsForHold(LocalPlayer pl, String slot) {
        SorcererData d = pl.getData(ModAttachments.SORCERER);
        var access = pl.level().registryAccess();
        Optional<MoveDef> base = Moves.inSlot(access, d, slot, false);
        if (base.isPresent() && base.get().tapOrHold()) return Moves.unlocked(d, base.get());
        Optional<MoveDef> hold = Moves.holdVariant(access, d, slot);
        return hold.isPresent() && Moves.unlocked(d, hold.get());
    }

    static void send(LocalPlayer pl, String slot, int phase, boolean hold) {
        Vec3 look = pl.getViewVector(1f);
        int target = phase == C2SCastRequest.PRESS ? pickTarget(pl, look, 48) : -1;
        PacketDistributor.sendToServer(new C2SCastRequest(slot, phase, hold, (float) look.x, (float) look.y, (float) look.z, target));
    }

    /** The living entity on the crosshair ray within {@code range} blocks (blocks stop the ray), or -1. */
    static int pickTarget(LocalPlayer pl, Vec3 look, double range) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.crosshairPickEntity instanceof LivingEntity le && le.isAlive()) return le.getId();
        Vec3 from = pl.getEyePosition();
        Vec3 to = from.add(look.scale(range));
        HitResult block = pl.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, pl));
        if (block.getType() != HitResult.Type.MISS) to = block.getLocation();
        AABB box = pl.getBoundingBox().expandTowards(look.scale(range)).inflate(1);
        EntityHitResult hit = ProjectileUtil.getEntityHitResult(pl, from, to, box,
                (Entity x) -> x instanceof LivingEntity && x.isAlive() && !x.isSpectator() && x != pl, range * range);
        return hit != null ? hit.getEntity().getId() : -1;
    }
}
