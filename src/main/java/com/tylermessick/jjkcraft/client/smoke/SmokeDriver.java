package com.tylermessick.jjkcraft.client.smoke;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.data.JjkRegistries;
import com.tylermessick.jjkcraft.data.MoveDef;
import net.minecraft.client.CameraType;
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

    static void cmd(String c) {
        Minecraft mc = Minecraft.getInstance();
        mc.player.connection.sendCommand(c);
    }

    static void shot(String name) {
        Minecraft mc = Minecraft.getInstance();
        mc.gui.getChat().clearMessages(false);
        Screenshot.grab(mc.gameDirectory, "smoke_" + name + ".png", mc.getMainRenderTarget(), m -> {});
        log("SMOKE shot " + name);
    }

    static void add(int wait, Runnable r) {
        STEPS.add(new Step(wait, r));
    }

    /** Checks {@code cond} once a tick for up to {@code max} ticks: runs {@code act} the tick it holds and the scene goes
     *  straight on, or {@code onTimeout} after the last check. */
    static void await(java.util.function.BooleanSupplier cond, int max, Runnable act, Runnable onTimeout) {
        int[] left = {max};
        Runnable[] self = new Runnable[1];
        self[0] = () -> {
            if (cond.getAsBoolean()) {
                act.run();
                return;
            }
            if (--left[0] <= 0) {
                onTimeout.run();
                return;
            }
            STEPS.addFirst(new Step(0, self[0]));
        };
        add(0, self[0]);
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
        // ---- M1 combat core: reinforcement aura, Black Flash cinematic, The Zone, dummy readout
        add(10, () -> {
            cmd("jjk reset");
            cmd("jjk technique jjkcraft:limitless");
            cmd("jjk debug grade 5");
            cmd("jjk debug ce 100");
            cmd("tp @s 0 -60 0 -90 4");
            cmd("summon jjkcraft:training_dummy 2.6 -60 0 {Rotation:[90.0f,0.0f]}");
        });
        add(30, () -> {
            com.tylermessick.jjkcraft.client.input.Keys.forceReinforce = true;
            CAST.add("ce_reinforcement");
        });
        add(10, () -> mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT));
        add(6, () -> shot("10_reinforced_aura_front"));
        add(2, () -> turn(mc, 55));
        add(4, () -> shot("11_reinforced_aura_front_b"));
        add(2, () -> turn(mc, -55));
        add(6, () -> mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON));
        add(8, () -> shot("12_reinforced_first_person"));
        add(2, () -> attackDummy(mc));
        add(2, () -> com.tylermessick.jjkcraft.client.input.Keys.stampAttack());
        // the cinematic starts when the server's answer arrives: judge it again 2 ticks later before failing
        boolean[] bfSeen = new boolean[1];
        add(1, () -> {
            bfSeen[0] = com.tylermessick.jjkcraft.client.cinematic.CinematicDirector.active();
            if (bfSeen[0]) log("SMOKE black flash cinematic playing");
            shot("13_black_flash_t1");
        });
        add(2, () -> {
            if (!bfSeen[0]) {
                boolean late = com.tylermessick.jjkcraft.client.cinematic.CinematicDirector.active();
                log(late ? "SMOKE black flash cinematic playing (late start)" : "SMOKE FAIL black flash did not trigger");
            }
            shot("14_black_flash_t3");
        });
        add(3, () -> shot("15_black_flash_t6"));
        add(4, () -> shot("16_black_flash_t10"));
        add(20, () -> shot("17_after_black_flash_zone"));
        add(30, () -> attackDummy(mc));
        add(12, () -> com.tylermessick.jjkcraft.client.input.Keys.stampAttack());
        add(6, () -> shot("18_late_readout"));
        add(10, () -> {
            com.tylermessick.jjkcraft.client.input.Keys.forceReinforce = false;
            mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
        });
        add(10, () -> shot("19_zone_crackle_third_person"));
        add(4, () -> mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON));
        m2Scene(mc);
        add(8, () -> verifyMoves(mc));
        add(5, () -> {
            log("SMOKE OK");
            mc.stop();
        });
    }

    // ---------------------------------------------------------------- M2: cast pipeline, technique bar, hand signs

    static final CameraType FP = CameraType.FIRST_PERSON, BACK = CameraType.THIRD_PERSON_BACK, FRONT = CameraType.THIRD_PERSON_FRONT;

    private static void m2Scene(Minecraft mc) {
        add(10, () -> {
            cmd("jjk reset");
            cmd("jjk technique jjkcraft:limitless");
            cmd("jjk debug grade 5");
            cmd("jjk debug ce 100");
            // a stepped slope ahead (+X) for the angled casts, a dummy on the flat in front of it
            for (int i = 0; i < 5; i++) cmd("fill " + (27 + i) + " -60 -8 " + (27 + i) + " " + (-60 + i) + " 12 minecraft:stone_bricks");
            cmd("summon jjkcraft:training_dummy 24 -60 1 {Rotation:[90.0f,0.0f]}");
            cmd("tp @s 20 -60 0 -90 0");
            mc.options.setCameraType(FP);
        });
        SmokeLimitless.scene(mc);
        SmokeTenShadows.scene(mc);
        SmokeStrawDoll.scene(mc);
        SmokeCounters.scene(mc);
        SmokeDomains.scene(mc);
        SmokeDomainContent.scene(mc);
        SmokeShrine.scene(mc);
        SmokeTechB.scene(mc);
        SmokeTechC.scene(mc);
        SmokeTechE.scene(mc);
        SmokeBosses.scene(mc);
        SmokeCursesLow.scene(mc);
        SmokeCursesHigh.scene(mc);
        SmokeProgression.scene(mc);
        SmokeHub.scene(mc);
        SmokeWorld.scene(mc);
        add(10, () -> {
            mc.options.setCameraType(FP);
            cmd("tp @s 20 -60 0 -90 0");
            cmd("jjk technique jjkcraft:limitless");
            cmd("jjk debug grade 0");
            cmd("jjk debug ce 100");
        });
        add(10, () -> shot("65_techbar_locked_grade4"));
        add(6, () -> { cmd("jjk debug grade 5"); cmd("jjk debug burnout 600"); });
        add(10, () -> shot("66_techbar_burnout"));
        add(4, () -> cmd("jjk debug burnout 0"));
    }

    /** Holds a technique key for {@code hold} ticks (a tap is 2), screenshots {@code shotAt} ticks after the press, 36 ticks in all. */
    static void cast(Minecraft mc, String name, String slot, int hold, String expect, CameraType cam, int shotAt) {
        int[] before = new int[1];
        add(2, () -> mc.options.setCameraType(cam));
        add(Math.min(hold, shotAt), () -> {
            before[0] = com.tylermessick.jjkcraft.client.cast.CastClient.startedCount;
            com.tylermessick.jjkcraft.client.cast.CastKeys.force(slot, true);
            log("SMOKE cast " + slot + " hold " + hold + "t" + (expect == null ? "" : " -> " + expect));
        });
        if (hold <= shotAt) {
            add(shotAt - hold, () -> com.tylermessick.jjkcraft.client.cast.CastKeys.force(slot, false));
            add(36 - shotAt, () -> { shot(name); checkCast(expect, before[0]); });
        } else {
            add(hold - shotAt, () -> shot(name));
            add(36 - hold, () -> { com.tylermessick.jjkcraft.client.cast.CastKeys.force(slot, false); checkCast(expect, before[0]); });
        }
    }

    static void checkCast(String expect, int before) {
        if (expect == null) return;
        String last = com.tylermessick.jjkcraft.client.cast.CastClient.lastStarted;
        if (com.tylermessick.jjkcraft.client.cast.CastClient.startedCount <= before || !expect.equals(last)) {
            log("SMOKE FAIL expected a cast of " + expect + ", last started " + last + ", refusals " + com.tylermessick.jjkcraft.client.cast.CastClient.REJECTED);
        } else {
            log("SMOKE cast ok " + expect);
        }
    }

    /** Taps a slot that must be refused (e.g. on cooldown) and screenshots the fizzle. */
    static void rejected(Minecraft mc, String name, String slot, String reason) {
        int[] before = new int[1];
        add(2, () -> {
            before[0] = com.tylermessick.jjkcraft.client.cast.CastClient.REJECTED.size();
            com.tylermessick.jjkcraft.client.cast.CastKeys.force(slot, true);
        });
        add(2, () -> com.tylermessick.jjkcraft.client.cast.CastKeys.force(slot, false));
        add(20, () -> {
            shot(name);
            var rej = com.tylermessick.jjkcraft.client.cast.CastClient.REJECTED;
            if (rej.size() <= before[0] || !rej.get(rej.size() - 1).endsWith(reason)) log("SMOKE FAIL expected a " + reason + " refusal, got " + rej);
            else log("SMOKE refused ok " + rej.get(rej.size() - 1));
        });
    }

    private static void attackDummy(Minecraft mc) {
        var dummies = mc.level.getEntitiesOfClass(com.tylermessick.jjkcraft.entity.TrainingDummy.class, mc.player.getBoundingBox().inflate(8));
        if (dummies.isEmpty()) {
            log("SMOKE FAIL no training dummy to hit");
            return;
        }
        mc.gameMode.attack(mc.player, dummies.get(0));
        mc.player.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
        log("SMOKE attack dummy");
    }

    /** CI rule: every move in the registry must be cast in the scene. Moves arrive in M2; until then the list is empty. */
    private static void verifyMoves(Minecraft mc) {
        CAST.addAll(com.tylermessick.jjkcraft.client.cast.CastClient.STARTED);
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

    static void log(String s) {
        JjkCraft.LOG.info(s);
        try {
            Path p = Minecraft.getInstance().gameDirectory.toPath().resolve("smoke.log");
            Files.writeString(p, s + "\n", StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException ignored) {
        }
    }

    /** Turn the player in place (head and body) so the aura is seen at an angle. */
    static void turn(Minecraft mc, float deg) {
        if (mc.player == null) return;
        float y = mc.player.getYRot() + deg;
        mc.player.setYRot(y);
        mc.player.yRotO = y;
        mc.player.yBodyRot = y;
        mc.player.yBodyRotO = y;
        mc.player.yHeadRot = y;
        mc.player.yHeadRotO = y;
    }
}
