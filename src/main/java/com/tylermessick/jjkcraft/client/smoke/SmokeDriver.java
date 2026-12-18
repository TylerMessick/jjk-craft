package com.tylermessick.jjkcraft.client.smoke;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.data.JjkRegistries;
import com.tylermessick.jjkcraft.data.MoveDef;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.AccessibilityOnboardingScreen;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * CI smoke scene (-Djjkcraft.smoke=true): creates a fresh flat test world, runs a scripted scene of commands with a
 * screenshot per step, checks every registered move was cast, writes smoke.log and quits.
 * WorldTests.noExperimentalPrompt passes when this reaches "SMOKE OK" (no blocking screen on world creation).
 */
@EventBusSubscriber(modid = JjkCraft.MOD_ID, value = Dist.CLIENT)
public final class SmokeDriver {
    private SmokeDriver() {}

    private static final boolean ENABLED = Boolean.getBoolean("jjkcraft.smoke");
    private static final String WORLD = "jjk_smoke";

    private record Step(int delay, Runnable action) {}

    private static boolean started;
    private static int inWorldTicks = -1;
    private static int waitLeft;
    private static final Deque<Step> STEPS = new ArrayDeque<>();
    private static final Set<String> CAST = new HashSet<>();
    private static int titleTicks;

    @SubscribeEvent
    static void onTick(ClientTickEvent.Post e) {
        if (!ENABLED) return;
        Minecraft mc = Minecraft.getInstance();
        if (!started) {
            if (mc.screen instanceof AccessibilityOnboardingScreen) {
                mc.setScreen(new TitleScreen());
                return;
            }
            if (mc.screen instanceof TitleScreen && ++titleTicks > 20) {
                started = true;
                log("SMOKE begin");
                createWorld(mc);
            }
            return;
        }
        if (mc.level == null || mc.player == null || mc.screen != null) return;
        if (inWorldTicks < 0) {
            inWorldTicks = 0;
            log("SMOKE in world");
            mc.options.chatVisibility().set(net.minecraft.world.entity.player.ChatVisiblity.HIDDEN);
            buildScene(mc);
        }
        inWorldTicks++;
        if (waitLeft > 0) {
            waitLeft--;
            return;
        }
        Step s = STEPS.poll();
        if (s == null) return;
        try {
            s.action().run();
        } catch (Throwable t) {
            log("SMOKE FAIL step threw " + t);
            JjkCraft.LOG.error("smoke step failed", t);
        }
        waitLeft = s.delay();
    }

    private static void createWorld(Minecraft mc) {
        LevelSettings settings = new LevelSettings(WORLD, GameType.SURVIVAL, false, Difficulty.PEACEFUL, true,
                new GameRules(), WorldDataConfiguration.DEFAULT);
        WorldOptions options = new WorldOptions(20261217L, false, false);
        mc.createWorldOpenFlows().createFreshLevel(WORLD, settings, options,
                registries -> registries.lookupOrThrow(Registries.WORLD_PRESET).getOrThrow(WorldPresets.FLAT).value().createWorldDimensions(),
                new TitleScreen());
    }

    private static void cmd(String c) {
        Minecraft mc = Minecraft.getInstance();
        mc.player.connection.sendCommand(c);
    }

    private static void shot(String name) {
        Minecraft mc = Minecraft.getInstance();
        mc.gui.getChat().clearMessages(false);
        Screenshot.grab(mc.gameDirectory, "smoke_" + name + ".png", mc.getMainRenderTarget(), m -> {});
        log("SMOKE shot " + name);
    }

    private static void add(int wait, Runnable r) {
        STEPS.add(new Step(wait, r));
    }

    private static void buildScene(Minecraft mc) {
        add(60, () -> {
            cmd("gamerule doDaylightCycle false");
            cmd("time set 13000");
            cmd("weather clear");
            cmd("tp @s 0 -60 0 135 8");
        });
        add(20, () -> shot("00_before_awakening"));
        add(30, () -> cmd("jjk awaken"));
        add(40, () -> shot("01_awakened"));
        add(10, () -> { cmd("title @s clear"); cmd("jjk info"); });
        add(10, () -> { cmd("jjk technique jjkcraft:limitless"); cmd("jjk debug grade 0"); cmd("jjk debug ce 100"); });
        add(8, () -> shot("02_full_grade4"));
        add(8, () -> cmd("jjk debug ce 55"));
        add(8, () -> shot("03_half"));
        add(8, () -> cmd("jjk debug ce 12"));
        add(4, () -> shot("04_low_flicker_a"));
        add(4, () -> shot("05_low_flicker_b"));
        add(8, () -> { cmd("jjk debug grade 5"); cmd("jjk debug ce 100"); });
        add(8, () -> shot("06_full_special"));
        add(8, () -> { cmd("jjk debug ce 30"); cmd("jjk debug combat"); });
        add(40, () -> shot("07_regen_in_combat"));
        add(8, () -> { cmd("jjk debug origin heavenly_restriction"); });
        add(8, () -> shot("08_heavenly_restriction_no_bar"));
        add(8, () -> verifyMoves(mc));
        add(5, () -> {
            log("SMOKE OK");
            mc.stop();
        });
    }

    /** CI rule: every move in the registry must be cast in the scene. Moves arrive in M2; until then the list is empty. */
    private static void verifyMoves(Minecraft mc) {
        List<MoveDef> moves = JjkRegistries.moves(mc.level.registryAccess());
        int missing = 0;
        for (MoveDef m : moves) {
            if (!CAST.contains(m.id())) {
                missing++;
                log("SMOKE FAIL move not in scene: " + m.id());
            }
        }
        log("SMOKE moves registered=" + moves.size() + " cast=" + CAST.size() + " missing=" + missing);
    }

    private static void log(String s) {
        JjkCraft.LOG.info(s);
        try {
            Path p = Minecraft.getInstance().gameDirectory.toPath().resolve("smoke.log");
            Files.writeString(p, s + "\n", StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException ignored) {
        }
    }
}
