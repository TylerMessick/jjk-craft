package com.tylermessick.jjkcraft.client.smoke;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.client.cinematic.CinematicDirector;
import com.tylermessick.jjkcraft.client.hub.HubClient;
import com.tylermessick.jjkcraft.client.hub.MissionBoardScreen;
import com.tylermessick.jjkcraft.core.ModAttachments;
import com.tylermessick.jjkcraft.entity.curse.CurseEntity;
import com.tylermessick.jjkcraft.entity.curse.FingerBearer;
import com.tylermessick.jjkcraft.hub.CursedFingerItem;
import com.tylermessick.jjkcraft.hub.ExaminerEntity;
import com.tylermessick.jjkcraft.hub.HubNet;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.item.ItemEntity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;

import static com.tylermessick.jjkcraft.client.smoke.SmokeDriver.add;
import static com.tylermessick.jjkcraft.client.smoke.SmokeDriver.cmd;
import static com.tylermessick.jjkcraft.client.smoke.SmokeDriver.log;
import static com.tylermessick.jjkcraft.client.smoke.SmokeDriver.shot;

/**
 * Hub section (m4-hub): Tokyo Jujutsu High from the gate and from above, the mission board (block and screen), taking and
 * completing a mission, a promotion exam won against the examiner, the Detention Center outside and two shifted rooms of
 * its pocket interior, and the Finger Bearer fight through Phase 2 to its death and drop. Shots are numbered 8x.
 * The driver pauses while a screen is open, so the board screen is worked from this class's own tick listener.
 */
@EventBusSubscriber(modid = JjkCraft.MOD_ID, value = Dist.CLIENT)
final class SmokeHub {
    private SmokeHub() {}

    static final CameraType FP = CameraType.FIRST_PERSON, BACK = CameraType.THIRD_PERSON_BACK, FRONT = CameraType.THIRD_PERSON_FRONT;

    /** Board-screen script: each entry runs after its delay while the board screen is open. */
    private record UiStep(int delay, Runnable r) {}
    private static final Deque<UiStep> UI = new ArrayDeque<>();
    private static int uiWait;

    @SubscribeEvent
    static void onTick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        if (UI.isEmpty() || !(mc.screen instanceof MissionBoardScreen)) return;
        if (uiWait > 0) { uiWait--; return; }
        UiStep s = UI.poll();
        try {
            s.r().run();
        } catch (Throwable t) {
            log("SMOKE FAIL hub ui step threw " + t);
        }
        uiWait = s.delay();
    }

    private static void ui(int delay, Runnable r) {
        UI.add(new UiStep(delay, r));
    }

    private static int grade(Minecraft mc) {
        return mc.player.getData(ModAttachments.SORCERER).gradeIndex;
    }

    static void scene(Minecraft mc) {
        // ------------------------------------------------------------ setup: a Grade 3 sorcerer at midday, hard to hurt
        add(10, () -> {
            cmd("jjk domain endall");
            cmd("jjk reset");
            cmd("jjk technique jjkcraft:limitless");
            cmd("jjk debug grade 1");
            cmd("jjk debug ce 100");
            cmd("time set 6000");
            cmd("difficulty normal");
            cmd("effect give @s minecraft:resistance infinite 4 true");
            cmd("effect give @s minecraft:regeneration infinite 2 true");
            cmd("effect give @s minecraft:saturation infinite 0 true");
            cmd("jjk hub ledger reset");
            mc.options.setCameraType(FP);
        });
        // ------------------------------------------------------------ Tokyo Jujutsu High: from the gate, from above
        add(80, () -> cmd("jjk hub tp gate_view"));
        add(4, () -> cmd("tp @s ~ ~ ~8 180 -4"));
        add(60, () -> shot("80a_hub_gate"));
        add(6, () -> cmd("tp @s ~ ~34 ~26 180 30"));
        add(70, () -> shot("80b_hub_above"));
        add(4, () -> cmd("tp @s ~-70 ~6 ~-44 -118 27"));
        add(60, () -> shot("80c_hub_above_west"));
        add(4, () -> { cmd("jjk hub tp training"); cmd("tp @s ~ ~ ~ 0 8"); });
        add(20, () -> cmd("jjk hub restock"));   // earlier sections /kill every training dummy that is loaded
        add(50, () -> shot("80d_hub_training_ground"));
        add(4, () -> { cmd("jjk hub tp dorm_bed"); cmd("tp @s ~2 ~ ~ 90 15"); });
        add(40, () -> shot("80e_hub_dorm_room"));
        add(4, () -> { cmd("jjk hub tp forge"); cmd("tp @s ~-4 ~ ~ -90 10"); });
        add(40, () -> shot("80f_hub_forge_room"));
        // ------------------------------------------------------------ the board: block, screen, take, complete
        add(4, () -> { cmd("jjk hub tp board"); cmd("tp @s ~ ~ ~1.5 180 12"); });
        add(40, () -> shot("81a_hub_board_block"));
        add(2, () -> {
            int opened = HubClient.opened;
            // ui(n, r) runs r and then waits n ticks
            ui(12, () -> {});
            ui(2, () -> shot("81b_hub_board_screen"));
            ui(12, () -> PacketDistributor.sendToServer(new HubNet.C2SBoardAction(HubNet.C2SBoardAction.TAKE, 0)));
            ui(2, () -> {
                shot("81c_hub_board_taken");
                var s = HubClient.state;
                log(s != null && s.active() == 0 ? "SMOKE hub mission taken: " + s.offers().get(0).type() : "SMOKE FAIL hub mission not taken");
            });
            ui(2, () -> mc.setScreen(null));
            cmd("jjk hub board");
            if (opened < 0) log("SMOKE FAIL unreachable");
        });
        add(10, () -> {
            if (HubClient.opened == 0) log("SMOKE FAIL hub board screen never opened");
            mc.options.setCameraType(FP);
            cmd("tp @s ~ ~ ~3 0 -10");
        });
        add(10, () -> shot("81d_hub_mission_tracker"));
        add(4, () -> cmd("jjk hub mission progress 9"));
        add(10, () -> {
            long before = mc.player.getData(ModAttachments.SORCERER).xp;
            ui(12, () -> {});
            ui(2, () -> shot("81e_hub_board_complete"));
            ui(14, () -> PacketDistributor.sendToServer(new HubNet.C2SBoardAction(HubNet.C2SBoardAction.TURN_IN, 0)));
            ui(2, () -> {
                shot("81f_hub_board_turned_in");
                var s = HubClient.state;
                boolean done = s != null && (s.doneMask() & 1) != 0 && s.active() < 0;
                log(done ? "SMOKE hub mission completed, XP " + before + " -> " + s.xp() : "SMOKE FAIL hub mission not completed");
            });
            ui(2, () -> mc.setScreen(null));
            cmd("jjk hub board");
        });
        // ------------------------------------------------------------ promotion exam: Grade 3 -> Grade 2 against the examiner
        add(20, () -> {
            cmd("jjk debug grade 1");
            cmd("jjk hub xp 3000");
            cmd("give @s minecraft:iron_sword");
            cmd("jjk hub tp arena_start");
        });
        double[] ac = new double[3];   // arena centre: 7 north of arena_start (the campus is never rotated)
        add(30, () -> {
            ac[0] = mc.player.getX();
            ac[1] = Math.floor(mc.player.getY());
            ac[2] = mc.player.getZ() - 7;
            cmd("jjk hub exam");
            mc.options.setCameraType(FP);
        });
        add(14, () -> shot("82a_hub_exam_bow"));
        add(26, () -> shot("82b_hub_exam_engage"));
        for (int k = 0; k < 4; k++) {
            add(14, () -> attackExaminer(mc));
        }
        add(6, () -> shot("82c_hub_exam_fight"));
        add(16, () -> attackExaminer(mc));
        // a side view from a stand on the arena's east wall, the examinee pulled back to the middle
        add(6, () -> {
            cmd(String.format(java.util.Locale.ROOT, "tp @s %.2f %.2f %.2f 180 0", ac[0], ac[1], ac[2] + 2));
            cmd(String.format(java.util.Locale.ROOT, "tp @e[type=jjkcraft:examiner,limit=1,sort=nearest] %.2f %.2f %.2f 0 0", ac[0], ac[1], ac[2] - 2));
            lairCam(mc, ac, 8.5, 3.2, 0.5, 0, 1.2, 0);
        });
        add(2, () -> pickCam(mc, ac, 8.5, 3.2, 0.5));
        add(4, () -> attackExaminer(mc));
        add(8, () -> shot("82d_hub_exam_fight_side"));
        add(14, () -> cmd("damage @e[type=jjkcraft:examiner,limit=1,sort=nearest] 400 minecraft:player_attack by @s"));
        add(20, () -> shot("82e_hub_exam_yield"));
        add(4, () -> {
            mc.setCameraEntity(mc.player);
            cmd("kill @e[type=minecraft:armor_stand,tag=jjk_cam]");
            mc.options.setCameraType(FP);
            faceExaminer(mc);
        });
        add(10, () -> {
            shot("82f_hub_promoted");
            int g = grade(mc);
            log(g == 2 ? "SMOKE hub exam won: promoted to Grade 2" : "SMOKE FAIL hub exam did not promote (grade index " + g + ")");
        });
        // ------------------------------------------------------------ the Detention Center: outside, then the shifting interior
        // (add(n, r) runs r and then waits n ticks: every check sits in the step after the wait it needs)
        add(60, () -> {
            cmd("clear @s");
            cmd("time set 12600");
            cmd("tp @s -220 -52 64 180 12");   // load the site first: /place template needs it loaded
            mc.options.setCameraType(FP);
        });
        add(70, () -> cmd("place template jjkcraft:detention/exterior -237 -60 20"));
        add(4, () -> shot("83a_hub_detention_outside"));
        add(30, () -> cmd("tp @s -220.5 -59 43.5 180 0"));
        add(4, () -> shot("83b_hub_detention_veil"));
        // walk into the veil: the real crossing
        add(50, () -> cmd("tp @s -220.5 -59 39.5 180 0"));
        add(14, () -> {
            log(mc.level.dimension().location().getPath().equals("detention") ? "SMOKE hub entered the Detention Center" : "SMOKE FAIL hub veil did not cross");
            cmd("tp @s ~ ~ ~ 180 4");
        });
        add(4, () -> shot("83c_hub_detention_hall"));
        // stand at the hall's north doorway and look into the room beyond, shift, look again
        add(4, () -> cmd("jjk hub detention look 4"));
        add(20, () -> cmd("tp @s ~ ~ ~-6 180 4"));
        add(4, () -> shot("83d_hub_room_before_shift"));
        add(16, () -> cmd("jjk hub detention shift"));
        add(4, () -> shot("83e_hub_room_after_shift"));
        add(16, () -> cmd("jjk hub detention shift"));
        add(4, () -> shot("83f_hub_room_after_shift_2"));
        add(20, () -> { cmd("jjk hub detention look vault"); cmd("tp @s ~3 ~ ~3 135 25"); });
        add(4, () -> shot("83g_hub_vault_room"));
        // ------------------------------------------------------------ the Finger Bearer: wake, climb and pounce, Phase 2, death and drop
        // a fixed camera on the lair's west side watches the player (7 south of the centre) and what comes at them
        double[] lc = new double[3];
        add(40, () -> {
            cmd("jjk hub detention look lair");
            cmd("tp @s ~2 ~ ~7 180 6");
            cmd("effect give @s minecraft:resistance 200 3 true");
            cmd("effect give @s minecraft:regeneration 200 2 true");
        });
        add(3, () -> {
            var b = bearer(mc);
            log(b != null ? "SMOKE hub finger bearer awake" : "SMOKE FAIL hub finger bearer did not wake");
            // the lair's centre from the room grid (cells 256 apart on x, rooms 20 apart, floor y 64), wherever it pounced us
            int x = mc.player.getBlockX(), z = mc.player.getBlockZ(), cell = Math.floorDiv(x, 256) * 256;
            lc[0] = cell + Math.floorDiv(x - cell, 20) * 20 + 10.5;
            lc[1] = 64;
            lc[2] = Math.floorDiv(z, 20) * 20 + 10.5;
            lairCam(mc, lc, -7.5, 3.8, 1, 0.5, 1.0, 5);
        });
        add(2, () -> pickCam(mc, lc, -7.5, 3.8, 1));
        add(30, () -> shot("84a_hub_bearer_awake"));
        add(30, () -> shot("84b_hub_bearer_t30"));
        add(30, () -> shot("84c_hub_bearer_t60"));
        add(30, () -> shot("84d_hub_bearer_t90"));
        add(4, () -> shot("84e_hub_bearer_t120"));
        add(8, () -> cmd("jjk hub bearer sever 0"));
        add(4, () -> shot("84f_hub_bearer_limb_torn"));
        // Phase 2 from the middle of the room (it turns to its most open side, so the cinematic camera has room)
        add(2, () -> cmd(String.format(java.util.Locale.ROOT, "tp @e[type=jjkcraft:finger_bearer] %.2f %.2f %.2f", lc[0], lc[1], lc[2])));
        add(12, () -> cmd("jjk hub bearer hp 49"));
        boolean[] cine = new boolean[1];
        add(16, () -> { cine[0] = CinematicDirector.active(); shot("84g_hub_bearer_p2_cine_a"); });
        add(16, () -> shot("84h_hub_bearer_p2_cine_b"));
        add(14, () -> {
            shot("84i_hub_bearer_p2_cine_c");
            var b = bearer(mc);
            log(cine[0] && b != null && b.phase() == 2 ? "SMOKE hub finger bearer phase 2 with cinematic" : "SMOKE FAIL hub phase 2 (cinematic " + cine[0] + ")");
        });
        // step back so the second mouth has a reason to spit
        add(30, () -> cmd(String.format(java.util.Locale.ROOT, "tp @s %.2f %.2f %.2f 180 6", lc[0] + 2, lc[1], lc[2] + 8)));
        add(50, () -> shot("84j_hub_bearer_p2_mouth"));
        add(40, () -> {
            shot("84k_hub_bearer_p2_spit");
            List<CurseEntity> spat = mc.level.getEntitiesOfClass(CurseEntity.class, mc.player.getBoundingBox().inflate(40), c -> !(c instanceof FingerBearer));
            log(!spat.isEmpty() ? "SMOKE hub spat curses " + spat.size() : "SMOKE FAIL hub the second mouth spat nothing");
        });
        add(4, () -> shot("84l_hub_bearer_p2_later"));
        add(20, () -> cmd("kill @e[type=jjkcraft:finger_bearer]"));
        add(45, () -> shot("84m_hub_bearer_death"));
        add(4, () -> {
            shot("84n_hub_bearer_drop");
            List<ItemEntity> items = mc.level.getEntitiesOfClass(ItemEntity.class, mc.player.getBoundingBox().inflate(30),
                    i -> i.getItem().getItem() instanceof CursedFingerItem);
            boolean picked = mc.player.getInventory().items.stream().anyMatch(i -> i.getItem() instanceof CursedFingerItem);
            log(!items.isEmpty() || picked ? "SMOKE hub finger dropped" + (picked ? " (picked up)" : "") : "SMOKE FAIL hub no finger dropped");
        });
        // ------------------------------------------------------------ back to the overworld for the next section
        add(10, () -> {
            mc.setCameraEntity(mc.player);
            cmd("kill @e[type=minecraft:armor_stand,tag=jjk_cam]");
            cmd("kill @e[type=item]");
            for (int f = 1; f <= 3; f++) cmd("clear @s jjkcraft:cursed_finger_0" + f);
            for (String id : new String[]{"roppongi_lump", "hospital_hand", "stair_crawler", "bus_stop_mother", "mirror_twin", "school_bell"})
                cmd("kill @e[type=jjkcraft:" + id + "]");
            cmd("execute in minecraft:overworld run tp @s 20 -60 0 -90 0");
            cmd("effect clear @s");
            cmd("difficulty peaceful");
            cmd("time set 13000");
            mc.options.setCameraType(FP);
        });
        add(30, () -> {});
    }

    /** Summons the invisible camera stand at lair centre + (dx, dy, dz), facing centre + (lx, ly, lz). */
    private static final float[] CAM_ROT = new float[2];

    private static void lairCam(Minecraft mc, double[] c, double dx, double dy, double dz, double lx, double ly, double lz) {
        double ax = lx - dx, ay = ly - dy, az = lz - dz;
        float yaw = (float) Math.toDegrees(Math.atan2(-ax, az));
        float pitch = (float) -Math.toDegrees(Math.atan2(ay, Math.hypot(ax, az)));
        CAM_ROT[0] = yaw;
        CAM_ROT[1] = pitch;
        cmd(String.format(java.util.Locale.ROOT,
                "summon minecraft:armor_stand %.3f %.3f %.3f {Invisible:1b,Marker:1b,NoGravity:1b,Tags:[\"jjk_cam\"],Rotation:[%.2ff,%.2ff]}",
                c[0] + dx, c[1] + dy, c[2] + dz, yaw, pitch));
    }

    private static void pickCam(Minecraft mc, double[] c, double dx, double dy, double dz) {
        double x = c[0] + dx, y = c[1] + dy, z = c[2] + dz;
        var l = mc.level.getEntitiesOfClass(net.minecraft.world.entity.decoration.ArmorStand.class,
                new net.minecraft.world.phys.AABB(x - 1, y - 1, z - 1, x + 1, y + 1, z + 1));
        if (l.isEmpty()) {
            log("SMOKE FAIL hub lair camera stand not found");
            return;
        }
        var st = l.get(0);
        st.setYRot(CAM_ROT[0]);
        st.yRotO = CAM_ROT[0];
        st.setXRot(CAM_ROT[1]);
        st.xRotO = CAM_ROT[1];
        mc.options.setCameraType(FP);
        mc.setCameraEntity(st);
    }

    private static FingerBearer bearer(Minecraft mc) {
        for (FingerBearer b : mc.level.getEntitiesOfClass(FingerBearer.class, mc.player.getBoundingBox().inflate(48))) return b;
        return null;
    }

    private static void faceExaminer(Minecraft mc) {
        var list = mc.level.getEntitiesOfClass(ExaminerEntity.class, mc.player.getBoundingBox().inflate(24));
        if (!list.isEmpty()) mc.player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, list.get(0).getEyePosition());
    }

    private static void attackExaminer(Minecraft mc) {
        var list = mc.level.getEntitiesOfClass(ExaminerEntity.class, mc.player.getBoundingBox().inflate(6));
        if (list.isEmpty()) return;
        ExaminerEntity ex = list.get(0);
        mc.player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, ex.getEyePosition());
        mc.gameMode.attack(mc.player, ex);
        mc.player.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
    }
}
