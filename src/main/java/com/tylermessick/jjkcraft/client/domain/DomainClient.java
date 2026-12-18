package com.tylermessick.jjkcraft.client.domain;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.client.cinematic.CinematicDirector;
import com.tylermessick.jjkcraft.client.handsign.HandSigns;
import com.tylermessick.jjkcraft.client.input.Keys;
import com.tylermessick.jjkcraft.core.ModAttachments;
import com.tylermessick.jjkcraft.data.JjkRegistries;
import com.tylermessick.jjkcraft.domain.DomainManager;
import com.tylermessick.jjkcraft.entity.domain.BarrierEntity;
import com.tylermessick.jjkcraft.net.C2SBarrierHit;
import com.tylermessick.jjkcraft.net.C2SClashPress;
import com.tylermessick.jjkcraft.net.C2SToggleState;
import com.tylermessick.jjkcraft.net.S2CDomainCast;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/**
 * Client side of the domain core: the hold-G handler (C2S_ToggleState DOMAIN down/up, or C2S_ClashPress stamped
 * with Keys.serverTickEstimate during a clash), melee on a barrier shell (C2S_BarrierHit), the domain's hand sign on
 * S2C_DomainCast, and the DomainGem and ClashBar HUD layers.
 */
@EventBusSubscriber(modid = JjkCraft.MOD_ID, value = Dist.CLIENT)
public final class DomainClient {
    private DomainClient() {}

    /** Smoke scene: hold the domain key without a real key. */
    public static boolean forceHold;
    /** Smoke scene: press on every beat of a clash (offset in ticks from the beat; 0 = dead on). */
    public static boolean autoClash;
    public static int autoClashOffset;
    /** Smoke and two-client harness: presses sent and barrier hits sent. */
    public static int clashPresses, barrierHits;

    private static boolean sentDown;
    private static long lastAutoBeat = -1;

    @EventBusSubscriber(modid = JjkCraft.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    static final class ModBus {
        @SubscribeEvent
        static void layers(RegisterGuiLayersEvent e) {
            e.registerAbove(VanillaGuiLayers.HOTBAR, JjkCraft.id("domain_gem"), new com.tylermessick.jjkcraft.client.hud.DomainGem());
            e.registerAbove(VanillaGuiLayers.CROSSHAIR, JjkCraft.id("clash_bar"), new com.tylermessick.jjkcraft.client.hud.ClashBar());
        }
    }

    @SubscribeEvent
    static void onTick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.getConnection() == null) {
            sentDown = false;
            return;
        }
        boolean want = (Keys.DOMAIN.isDown() || forceHold) && mc.screen == null && !CinematicDirector.locked()
                && mc.player.getData(ModAttachments.SORCERER).origin.hasCe();
        if (ClientClash.running() && ClientClash.mySide() != ClientClash.NONE) {
            // during a clash the key is the beat button: presses go through onKey (or the smoke's auto press)
            if (want && !sentDown) {
                sentDown = true;
                if (forceHold) pressClash();
            } else if (!want) sentDown = false;
            autoPress();
            return;
        }
        if (want != sentDown) {
            sentDown = want;
            PacketDistributor.sendToServer(new C2SToggleState(C2SToggleState.DOMAIN, want));
        }
    }

    private static void autoPress() {
        if (!autoClash || ClientClash.state() == null) return;
        var s = ClientClash.state();
        long est = Keys.serverTickEstimate();
        long t = est - s.startTick() - autoClashOffset;
        if (t > 0 && t % s.beatT() == 0 && t / s.beatT() <= s.beats() && t != lastAutoBeat) {
            lastAutoBeat = t;
            pressClash();
        }
    }

    @SubscribeEvent
    static void onKey(InputEvent.Key e) {
        Minecraft mc = Minecraft.getInstance();
        if (e.getAction() != GLFW.GLFW_PRESS || mc.player == null || mc.screen != null) return;
        if (Keys.DOMAIN.matches(e.getKey(), e.getScanCode()) && ClientClash.running() && ClientClash.mySide() != ClientClash.NONE) pressClash();
    }

    /** A clash beat press, stamped with the client's estimate of server time. */
    public static void pressClash() {
        clashPresses++;
        PacketDistributor.sendToServer(new C2SClashPress(Keys.serverTickEstimate()));
    }

    @SubscribeEvent
    static void onMouse(InputEvent.MouseButton.Pre e) {
        Minecraft mc = Minecraft.getInstance();
        if (e.getAction() != GLFW.GLFW_PRESS || mc.player == null || mc.screen != null) return;
        if (mc.options.keyAttack.matchesMouse(e.getButton())) swingAtBarrier();
    }

    /** If the crosshair meets a barrier shell within reach before anything else, tell the server. */
    public static boolean swingAtBarrier() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return false;
        Vec3 eye = mc.player.getEyePosition();
        Vec3 look = mc.player.getLookAngle();
        double reach = mc.player.entityInteractionRange();
        double limit = reach;
        HitResult hr = mc.hitResult;
        if (hr != null && hr.getType() != HitResult.Type.MISS) limit = Math.min(limit, hr.getLocation().distanceTo(eye));
        BarrierEntity best = null;
        double bestT = Double.MAX_VALUE;
        for (Entity en : mc.level.entitiesForRendering()) {
            if (!(en instanceof BarrierEntity b)) continue;
            double inside = eye.distanceTo(b.position()) - b.radius();
            if (b.inner() ? inside > 0 : inside < 0) continue; // wrong side of this shell
            double t = DomainManager.raySphere(eye, look, b.position(), b.radius());
            if (t >= 0 && t <= limit + 0.25 && t < bestT) {
                bestT = t;
                best = b;
            }
        }
        if (best == null) return false;
        barrierHits++;
        PacketDistributor.sendToServer(new C2SBarrierHit(best.getId()));
        return true;
    }

    /** S2C_DomainCast: the domain's own hand sign on the caster, for every client that sees them. */
    public static void onCast(S2CDomainCast p) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        JjkRegistries.domain(mc.level.registryAccess(), p.domainId().contains(":") ? net.minecraft.resources.ResourceLocation.parse(p.domainId()) : JjkCraft.id(p.domainId()))
                .ifPresent(def -> HandSigns.start(p.caster(), def.handSign(), p.seed()));
    }

    @SubscribeEvent
    static void onLogout(ClientPlayerNetworkEvent.LoggingOut e) {
        ClientClash.clear();
        ClientDomainState.clear();
        sentDown = false;
        forceHold = false;
        autoClash = false;
    }
}
