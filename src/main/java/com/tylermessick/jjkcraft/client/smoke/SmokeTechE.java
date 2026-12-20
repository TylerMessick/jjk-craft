package com.tylermessick.jjkcraft.client.smoke;

import com.tylermessick.jjkcraft.client.cinematic.CinematicDirector;
import com.tylermessick.jjkcraft.client.domain.ClientDomainState;
import com.tylermessick.jjkcraft.client.domain.Interiors;
import com.tylermessick.jjkcraft.client.sentencing.Courtroom;
import com.tylermessick.jjkcraft.client.sentencing.TrialClient;
import com.tylermessick.jjkcraft.client.vow.VowClient;
import com.tylermessick.jjkcraft.entity.SpellFx;
import com.tylermessick.jjkcraft.move.limitless.InfinitySystem;
import com.tylermessick.jjkcraft.sentencing.ActionLog;
import com.tylermessick.jjkcraft.sentencing.Judgeman;
import com.tylermessick.jjkcraft.sentencing.Trial;
import com.tylermessick.jjkcraft.tool.CursedTools;
import com.tylermessick.jjkcraft.tool.ToolAbilities;
import com.tylermessick.jjkcraft.tool.forge.ForgeMenu;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

import static com.tylermessick.jjkcraft.client.smoke.SmokeDriver.*;

/**
 * M5 smoke section: Deadly Sentencing and its domain, binding vows, cursed tools, the Cursed Forge (owner m5-e). Shots
 * ds_NN_*, vt_NN_*. Its own site at (100, -60, -100): a grass court with a stepped slope for the angled cast and 400 HP
 * husks that cannot walk as targets. Every Deadly Sentencing move is cast; the sword only after a real trial ends in
 * Death Penalty: the courtroom is expanded for real, Judgeman reads the charge from the husk's action log, the
 * prosecutor presents the record, the verdict cinematic plays, then the sword executes the convicted. Then the vows
 * (the page, binding, the HUD, a break by casting in daylight and the lock), five cursed tools in use (Inverted Spear
 * through Infinity, Playful Cloud, Split Soul Katana, Kamutoke, Prison Realm) and the Cursed Forge's screen.
 */
final class SmokeTechE {
    private SmokeTechE() {}

    static final double X0 = 100, Y0 = -60, Z0 = -100;
    static final CameraType BACK = CameraType.THIRD_PERSON_BACK, FRONT = CameraType.THIRD_PERSON_FRONT, FP = CameraType.FIRST_PERSON;
    static final String TAG = "jjk_ds";

    static String at(double dx, double dy, double dz) {
        return String.format(Locale.ROOT, "%.2f %.2f %.2f", X0 + dx, Y0 + dy, Z0 + dz);
    }

    /** The caster at site offset (dx, dy, dz) looking at site offset (tx, ty, tz). */
    static Runnable stand(double dx, double dy, double dz, double tx, double ty, double tz) {
        return () -> SmokeTechB.stand(X0 + dx, Y0 + dy, Z0 + dz, X0 + tx, Y0 + ty, Z0 + tz);
    }

    static String huskNbt(float yaw, String extraTag) {
        return String.format(Locale.ROOT,
                "{PersistenceRequired:1b,Rotation:[%.1ff,0f],Tags:[\"%s\"%s],attributes:[{id:\"minecraft:generic.max_health\",base:400},{id:\"minecraft:generic.movement_speed\",base:0.0}],Health:400f}",
                yaw, TAG, extraTag == null ? "" : ",\"" + extraTag + "\"");
    }

    static void husk(double dx, double dz, float yaw, String extraTag) {
        cmd("summon minecraft:husk " + at(dx, 0, dz) + " " + huskNbt(yaw, extraTag));
    }

    static void clear() {
        cmd("tp @e[tag=" + TAG + "] " + at(0, -140, 0));
        cmd("kill @e[tag=" + TAG + "]");
        cmd("kill @e[type=jjkcraft:judgeman]");
    }

    static void refill() {
        cmd("jjk debug cooldowns");
        cmd("jjk debug ce 100");
        cmd("effect give @s minecraft:instant_health 1 4 true");
    }

    static long kinds(String kind) {
        return SmokeTenShadows.all(SpellFx.class).stream().filter(f -> kind.equals(f.kind())).count();
    }

    static BooleanSupplier has(String kind) {
        return () -> kinds(kind) > 0;
    }

    /** Runs {@code fn} on the server with every living tagged {@code tag} near the site. */
    static void withTagged(Minecraft mc, String tag, Consumer<List<LivingEntity>> fn) {
        SmokeTechB.srv(mc, p -> fn.accept(p.serverLevel().getEntitiesOfClass(LivingEntity.class,
                p.getBoundingBox().inflate(60), e -> e.getTags().contains(tag))));
    }

    /** Logs the health of every living tagged {@code tag} (server side), with a label. */
    static void healths(Minecraft mc, String tag, String label) {
        withTagged(mc, tag, l -> {
            StringBuilder b = new StringBuilder("SMOKE ds " + label + ":");
            for (LivingEntity e : l) b.append(String.format(Locale.ROOT, " %s %.0f/%.0f", e.getType().toShortString(), e.getHealth(), e.getMaxHealth()));
            if (l.isEmpty()) b.append(" none");
            log(b.toString());
        });
    }

    /** Waits (up to {@code max} ticks) for {@code cond}, runs {@code act} on the tick it holds; a FAIL if it never does. */
    static void until(BooleanSupplier cond, int max, Runnable act, String fail) {
        await(cond, max, act, () -> log("SMOKE FAIL ds: " + fail));
    }

    /** A cinematic moment: shot on the first tick {@code cond} holds, or at the end of its window with a note. */
    static void moment(BooleanSupplier cond, int max, String name) {
        await(cond, max, () -> shot(name), () -> { log("SMOKE note " + name + ": its moment was not seen, shot at the end of its window"); shot(name); });
    }

    static void attack(Minecraft mc) {
        var hs = mc.level.getEntitiesOfClass(Husk.class, mc.player.getBoundingBox().inflate(5));
        if (hs.isEmpty()) {
            log("SMOKE FAIL ds: no husk in reach to hit");
            return;
        }
        hs.sort((a, b) -> Double.compare(a.distanceToSqr(mc.player), b.distanceToSqr(mc.player)));
        mc.gameMode.attack(mc.player, hs.get(0));
        mc.player.swing(InteractionHand.MAIN_HAND);
    }

    static void hold(String item) {
        cmd("item replace entity @s weapon.mainhand with " + item);
    }

    static void forgeButton(Minecraft mc, int id) {
        if (mc.player.containerMenu instanceof ForgeMenu fm) mc.gameMode.handleInventoryButtonClick(fm.containerId, id);
        else log("SMOKE FAIL vt: the forge menu is not open for button " + id);
    }

    // ---------------------------------------------------------------- screens: the driver pauses while one is open

    /** A sequence run by this section's own tick listener once a screen whose class is named {@code screen} is open. */
    record ScreenSeq(String screen, java.util.ArrayDeque<Object[]> steps, int[] left) {}

    static final java.util.List<ScreenSeq> SCREENS = new java.util.ArrayList<>();
    static boolean screenHook;

    /** Runs {@code steps} (pairs of delay ticks and Runnable) once the named screen is open, then forgets them. */
    static void onScreen(String screen, Object... steps) {
        if (!screenHook) {
            screenHook = true;
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ClientTickEvent.Post e) -> {
                Minecraft m = Minecraft.getInstance();
                for (var it = SCREENS.iterator(); it.hasNext(); ) {
                    ScreenSeq q = it.next();
                    if (m.screen == null || !m.screen.getClass().getSimpleName().equals(q.screen())) continue;
                    if (--q.left()[0] > 0) continue;
                    Object[] st = q.steps().poll();
                    if (st != null) ((Runnable) st[1]).run();
                    Object[] nx = q.steps().peek();
                    if (nx == null) it.remove();
                    else q.left()[0] = (Integer) nx[0];
                }
            });
        }
        java.util.ArrayDeque<Object[]> d = new java.util.ArrayDeque<>();
        for (int i = 0; i + 1 < steps.length; i += 2) d.add(new Object[]{steps[i], steps[i + 1]});
        SCREENS.add(new ScreenSeq(screen, d, new int[]{d.isEmpty() ? 0 : (Integer) d.peek()[0]}));
    }

    static void closeScreen() {
        Minecraft m = Minecraft.getInstance();
        if (m.screen != null) m.screen.onClose();
    }

    static void scene(Minecraft mc) {
        add(1, () -> log("SMOKE section SmokeTechE"));
        SmokeTenShadows.hookHud();
        SmokeTenShadows.TL s = new SmokeTenShadows.TL();
        s.at(0, () -> {
            cmd("jjk domain endall");
            cmd("time set 6000");
            cmd("weather clear");
            cmd("difficulty peaceful");
            cmd("tp @s " + at(0, 0, 0) + " -90 2");
        });
        s.at(10, () -> {
            cmd("fill " + at(-24, 0, -24) + " " + at(30, 14, 24) + " minecraft:air");
            cmd("fill " + at(-24, -1, -24) + " " + at(30, -1, 24) + " minecraft:grass_block");
            // the slope for the angled cast: five steps rising toward -Z
            for (int i = 0; i < 5; i++) cmd("fill " + at(4, 0, -6 - i) + " " + at(10, i, -6 - i) + " minecraft:stone_bricks");
            cmd("difficulty easy");
            SmokeLimitless.cinematics("full");
        });
        s.commit(20);
        moves(mc);
        court(mc);
        vows(mc);
        tools(mc);
        forge(mc);
        add(10, () -> {
            cmd("jjk domain endall");
            clear();
            cmd("jjk vow unlock");
            cmd("tick rate 20");
            SCREENS.clear();
            cmd("jjk reset");
            cmd("time set 13000");
            cmd("difficulty peaceful");
            cmd("clear @s");
            TrialClient.noAutoScreen = false;
            SmokeTenShadows.hudOff = false;
            mc.options.hideGui = false;
            if (mc.screen != null) mc.setScreen(null);
            mc.options.setCameraType(FP);
            log("SMOKE section SmokeTechE done");
        });
    }

    // ================================================================ Deadly Sentencing: the four moves

    static void moves(Minecraft mc) {
        SmokeTenShadows.TL m = new SmokeTenShadows.TL();
        m.at(0, () -> {
            cmd("jjk reset");
            cmd("jjk technique jjkcraft:deadly_sentencing");
            cmd("jjk debug grade 5");
            cmd("jjk debug ce 100");
            cmd("jjk debug burnout 0");
            cmd("jjk debug cooldowns");
            clear();
        });
        m.at(4, () -> husk(3.2, 0, 90, "ds_t"));
        m.at(6, stand(0, 0, 0, 3.2, 1.2, 0));
        m.cam(8, BACK);
        m.shot(16, "ds_00_techbar_gavel");
        // Gavel Strike: up behind the head, straight down on the contact frame
        m.press(20, "z", 2, "gavel_strike", 44);
        m.shot(25, "ds_01_gavel_strike_raised");
        m.when(27, 40, has("ds_impact"), "ds_02_gavel_strike_impact");
        m.at(46, () -> healths(mc, "ds_t", "after gavel strike"));
        // Gavel Grow: three husks in the arc, the gavel swells to five blocks and sweeps
        m.at(50, () -> {
            refill();
            clear();
            husk(3.0, -2.2, 90, "ds_t");
            husk(3.6, 0.3, 90, "ds_t");
            husk(2.8, 2.6, 90, "ds_t");
        });
        m.at(54, stand(0, 0, 0, 3.4, 1.2, 0));
        m.press(60, "x", 2, "gavel_grow", 92);
        m.shot(66, "ds_03_gavel_grow_drawn");
        m.when(68, 86, has("ds_sweep"), "ds_04_gavel_grow_sweep");
        m.at(94, () -> healths(mc, "ds_t", "after gavel grow"));
        // Gavel Strike at an angle, up the slope at a husk two steps up
        m.at(98, () -> {
            refill();
            clear();
            cmd("summon minecraft:husk " + at(7.2, 3, -7.5) + " " + huskNbt(150, "ds_t"));
        });
        m.at(102, () -> SmokeTechB.stand(X0 + 5.0, Y0 + 1, Z0 - 5.5, X0 + 7.2, Y0 + 3.5, Z0 - 7.5));
        m.press(110, "z", 2, "gavel_strike", 134);
        m.cam(112, BACK);
        m.when(117, 130, has("ds_impact"), "ds_05_gavel_strike_angled_slope");
        m.at(136, () -> healths(mc, "ds_t", "after the angled strike"));
        // Judgeman: the gavel struck into the ground, Judgeman rises ahead as the decoy
        m.at(140, () -> { refill(); clear(); });
        m.at(142, stand(0, 0, 0, 6, 1.4, 0));
        m.press(150, "c", 2, "judgeman", 190);
        m.cam(152, FRONT);
        m.shot(158, "ds_06_judgeman_call_gavel");
        m.cam(159, BACK);
        m.when(160, 180, has("ds_judgeman"), "ds_07_judgeman_rising");
        m.at(192, () -> {
            long n = SmokeTenShadows.all(Judgeman.class).size();
            log("SMOKE ds judgeman decoys standing: " + n);
            if (n == 0) log("SMOKE FAIL ds: no Judgeman stood after the call");
        });
        m.at(194, stand(8.0, 0, 3.2, 2.2, 1.8, -1.4));
        m.cam(195, BACK);
        m.shot(200, "ds_08_judgeman_standing_front");
        // the 20 block reads: straight on, and three quarters
        m.view(204, X0 + 22.2, Y0, Z0, X0 + 2.2, Y0 + 2.2, Z0);
        m.shot(210, "ds_09_judgeman_20_blocks");
        m.view(212, X0 + 16.4, Y0, Z0 + 12.4, X0 + 2.2, Y0 + 2.2, Z0);
        m.shot(218, "ds_10_judgeman_20_blocks_angle");
        m.at(220, () -> { mc.options.hideGui = false; mc.options.setCameraType(BACK); });
        m.at(222, stand(0, 0, 0, 6, 1.4, 0));
        m.commit(230);
        // Executioner's Sword without a conviction: refused
        rejected(mc, "ds_11_sword_refused_no_verdict", "v", "NEEDS");
        add(4, SmokeTechE::clear);
    }

    // ================================================================ Deadly Sentencing: the courtroom and a trial

    static boolean phase(int p) {
        var st = TrialClient.state;
        return st != null && st.phase() == p;
    }

    static Vec3 courtAxis() {
        var st = TrialClient.state;
        return st == null ? new Vec3(1, 0, 0) : new Vec3(st.ax(), 0, st.az()).normalize();
    }

    /** The camera player at {@code eye} looking at {@code tgt}, first person with the HUD off. */
    static void look(Minecraft mc, Vec3 eye, Vec3 tgt) {
        double dx = tgt.x - eye.x, dz = tgt.z - eye.z, dy = tgt.y - (eye.y + 1.62);
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
        cmd(String.format(Locale.ROOT, "tp @s %.2f %.2f %.2f %.1f %.1f", eye.x, eye.y, eye.z, yaw, pitch));
        mc.options.setCameraType(FP);
        SmokeTenShadows.hudOff = true;
    }

    static void court(Minecraft mc) {
        // The server runs at 20 tps while this software-GL client ticks slower, so after the expansion every step waits
        // on the trial's own state, not on a tick count.
        SmokeTenShadows.TL c = new SmokeTenShadows.TL();
        c.at(0, () -> {
            refill();
            clear();
            cmd("time set 6000");
            TrialClient.noAutoScreen = true;
        });
        // the defendant: a husk whose record holds three unprovoked villager kills (24 points: Death Penalty on the record)
        c.at(4, () -> husk(6, 1.5, 90, "ds_def"));
        c.at(8, () -> withTagged(mc, "ds_def", l -> {
            for (LivingEntity e : l) for (int i = 0; i < 3; i++) ActionLog.record(e, ActionLog.Kind.VILLAGER_KILL, 1, false, "smoke");
            log("SMOKE ds defendant record written: " + l.size() + " husk(s), " + (l.isEmpty() ? 0 : ActionLog.recent(l.get(0)).size()) + " entries");
        }));
        c.at(10, stand(0, 0, 0, 6, 1.5, 1.5));
        c.cam(12, BACK);
        // this software-GL client stalls for many seconds entering the domain's cell while the server runs on; at 3 tps
        // the court is still in session when the client is back (restored to 20 once the prosecutor has answered)
        c.at(18, () -> cmd("tick rate 3"));
        c.at(20, () -> { cmd("jjk domain cast"); log("SMOKE ds: Deadly Sentencing expanded"); });
        c.commit(21);
        moment(() -> SmokeDomainContent.cineAt(0.3f), 60, "ds_12_domain_gavel_sign");
        moment(() -> SmokeDomainContent.cineAt(0.9f), 60, "ds_13_domain_barrier_closing");
        moment(() -> SmokeDomainContent.cineAt(1.6f), 60, "ds_14_domain_title");
        moment(() -> SmokeDomainContent.cineAt(2.7f), 60, "ds_15_domain_court_reveal");
        // the domain lasts long enough for the whole trial and the sword in this slow client
        add(1, () -> SmokeTechB.srv(mc, p -> {
            var d = com.tylermessick.jjkcraft.domain.DomainManager.ownedBy(p);
            if (d != null) d.setRemaining(2400);
        }));
        until(() -> !CinematicDirector.active() && Courtroom.inside() && TrialClient.state != null, 200, () -> log("SMOKE ds courtroom up: domain "
                + ClientDomainState.domainId + " interior " + (Interiors.in(Courtroom.INTERIOR) ? "on" : "OFF") + ", trial phase " + TrialClient.state.phase()
                + ", charge " + TrialClient.state.charge() + ", defendant " + TrialClient.state.defendantId() + " at "
                + (mc.level.getEntity(TrialClient.state.defendantId()) instanceof LivingEntity dd ? dd.position() : "none") + ", prosecutor at " + mc.player.position()
                + ", centre " + ClientDomainState.center + ", axis " + courtAxis()), "the court and its trial never came up");
        // READ (or the start of ANSWER): Judgeman at the bench, the court panel, both stands
        add(1, () -> {
            if (!phase(Trial.READ)) log("SMOKE note the reading was over before the cinematic ended (phase " + (TrialClient.state == null ? -1 : TrialClient.state.phase()) + ")");
            int frames = Courtroom.frames;
            shot("ds_16_court_judge_reads_charge");
            log("SMOKE ds court frames " + frames);
        });
        add(1, () -> mc.options.setCameraType(FRONT));
        add(2, () -> shot("ds_17_court_stands_front"));
        // ANSWER: the prosecutor's answer screen opens (the driver waits while it is up); present the record
        boolean[] answered = {false};
        add(1, () -> {
            mc.options.setCameraType(BACK);
            onScreen("AnswerScreen", 4, (Runnable) () -> shot("ds_18_court_answer_screen"), 2, (Runnable) () -> {
                TrialClient.answer(0);
                answered[0] = true;
                log("SMOKE ds prosecutor presents the record");
            });
            TrialClient.noAutoScreen = false;
        });
        until(() -> answered[0] || phase(Trial.VERDICT) || phase(Trial.DONE), 400, () -> {
            if (!answered[0]) log("SMOKE FAIL ds: the trial passed its answers before the prosecutor's screen opened");
            cmd("tick rate 20");
        }, "the prosecutor never answered");
        // VERDICT: the gavel, the verdict cinematic, the stamp
        await(() -> CinematicDirector.active() && CinematicDirector.data().id().contains("ds_verdict") || phase(Trial.DONE) && !CinematicDirector.active(), 300,
                () -> log(CinematicDirector.active() ? "SMOKE ds verdict cinematic " + CinematicDirector.data().id() : "SMOKE note the verdict cinematic was over before this client saw it"),
                () -> log("SMOKE FAIL ds: the verdict never came"));
        moment(() -> SmokeDomainContent.cineAt(0.25f), 40, "ds_19_verdict_bench_gavel_up");
        moment(() -> SmokeDomainContent.cineAt(0.55f), 40, "ds_20_verdict_gavel_lands");
        moment(() -> SmokeDomainContent.cineAt(0.95f), 40, "ds_21_verdict_title_death_penalty");
        until(() -> phase(Trial.DONE) && !CinematicDirector.active(), 200, () -> {
            var st = TrialClient.state;
            log("SMOKE ds verdict " + st.verdict() + " (2 = death penalty), score " + st.score() + ", stamp frames " + TrialClient.stampFrames);
            if (st.verdict() != 2) log("SMOKE FAIL ds: a 24 point record presented should be a Death Penalty, got " + st.verdict());
            shot("ds_22_verdict_stamp");
        }, "the verdict never landed");
        add(70, () -> log("SMOKE ds the stamp has faded"));
        // the court from the back wall toward the bench, and from a high corner
        add(2, () -> {
            if (!courtUp()) return;
            Vec3 ctr = ClientDomainState.center, ax = courtAxis();
            double back = Math.max(8, ClientDomainState.radius - 2.5);
            Vec3 eye = ctr.subtract(ax.scale(back));
            Vec3 tgt = ctr.add(ax.scale(Trial.BENCH_AHEAD)).add(0, 2.6, 0);
            log(String.format(Locale.ROOT, "SMOKE ds court view from %.1f blocks (radius %.1f)", eye.distanceTo(tgt), ClientDomainState.radius));
            look(mc, eye, tgt);
        });
        add(6, () -> shot("ds_23_court_back_wall_to_bench"));
        add(2, () -> {
            if (!courtUp()) return;
            Vec3 ctr = ClientDomainState.center, ax = courtAxis();
            Vec3 right = new Vec3(-ax.z, 0, ax.x);
            double r = Math.max(8, ClientDomainState.radius - 2.5);
            cmd("effect give @s minecraft:slow_falling 4 0 true");
            look(mc, ctr.add(right.scale(r * 0.6)).subtract(ax.scale(r * 0.55)).add(0, 4, 0), ctr.add(ax.scale(2.5)).add(0, 1.4, 0));
        });
        add(6, () -> shot("ds_24_court_high_corner"));
        // Executioner's Sword: drawn in hand, the convicted cut down
        add(2, () -> {
            SmokeTenShadows.hudOff = false;
            mc.options.setCameraType(BACK);
            refill();
            var st0 = TrialClient.state;
            var en = st0 == null ? null : mc.level.getEntity(st0.defendantId());
            if (!(en instanceof LivingEntity h)) {
                log("SMOKE FAIL ds: the convicted is not near the prosecutor");
                return;
            }
            Vec3 ax = courtAxis(), side = new Vec3(-ax.z, 0, ax.x);
            // the prosecutor steps across to the defendant's stand, beside the convicted
            Vec3 st = h.position().add(side.scale(2.2));
            SmokeTechB.stand(st.x, h.getY(), st.z, h.getX(), h.getY() + 1.2, h.getZ());
        });
        SmokeTenShadows.TL w = new SmokeTenShadows.TL();
        w.press(4, "v", 2, "executioners_sword", 40);
        w.shot(9, "ds_25_executioners_sword_drawn");
        w.when(10, 36, has("ds_execute"), "ds_26_executioners_sword_execution");
        w.shot(42, "ds_27_executed_after");
        w.at(44, () -> withTagged(mc, "ds_def", l -> {
            boolean alive = l.stream().anyMatch(LivingEntity::isAlive);
            log("SMOKE ds convicted alive after the sword: " + alive);
            if (alive) log("SMOKE FAIL ds: the Executioner's Sword did not kill the convicted");
        }));
        w.at(48, () -> cmd("jjk domain endall"));
        w.commit(70);
    }

    static boolean courtUp() {
        boolean up = Courtroom.inside() && ClientDomainState.radius > 1;
        if (!up) log("SMOKE FAIL ds: the courtroom was gone before its views");
        return up;
    }

    // ================================================================ Binding vows

    static void vows(Minecraft mc) {
        SmokeTenShadows.TL v = new SmokeTenShadows.TL();
        v.at(0, () -> {
            cmd("jjk domain endall");
            clear();
            refill();
            cmd("time set 14000");
            cmd("jjk debug burnout 0");
            mc.options.setCameraType(BACK);
        });
        v.at(4, stand(0, 0, 0, 6, 1.4, 0));
        v.at(8, () -> {
            onScreen("VowScreen", 8, (Runnable) () -> { log("SMOKE vt vow page open"); shot("vt_00_vow_page"); }, 2, (Runnable) SmokeTechE::closeScreen);
            cmd("jjk vow open");
        });
        v.at(24, () -> { cmd("jjk vow bind time_vow"); cmd("jjk vow bind life_vow"); });
        v.at(30, () -> log("SMOKE vt vows bound, HUD frames " + VowClient.hudFrames));
        v.shot(34, "vt_01_vows_bound_hud");
        v.cam(35, FRONT);
        v.shot(38, "vt_02_vows_bound_front");
        v.cam(39, BACK);
        // a technique at night under the time vow: allowed (and stronger)
        v.at(42, () -> husk(3.2, 0, 90, "ds_t"));
        v.at(44, stand(0, 0, 0, 3.2, 1.2, 0));
        v.press(48, "z", 2, "gavel_strike", 72);
        v.when(55, 68, has("ds_impact"), "vt_03_time_vow_night_strike");
        // daylight: the next cast breaks the vow and locks every technique
        v.at(76, () -> { cmd("jjk debug cooldowns"); cmd("time set 6000"); });
        v.commit(82);
        rejected(mc, "vt_04_vow_broken_daylight", "z", "LOCKED");
        add(4, () -> shot("vt_05_vow_broken_hud"));
        add(4, () -> mc.options.setCameraType(FRONT));
        add(4, () -> shot("vt_06_vow_broken_front"));
        add(2, () -> mc.options.setCameraType(BACK));
        rejected(mc, "vt_07_locked_cast_refused", "x", "LOCKED");
        add(4, () -> {
            cmd("jjk vow drop life_vow");
            cmd("jjk vow unlock");
            clear();
        });
    }

    // ================================================================ Cursed tools

    static void tools(Minecraft mc) {
        SmokeTenShadows.TL t = new SmokeTenShadows.TL();
        t.at(0, () -> {
            cmd("jjk reset");
            cmd("time set 6000");
            cmd("jjk debug grade 5");
            clear();
            mc.options.setCameraType(BACK);
        });
        // Inverted Spear of Heaven against a husk behind Infinity
        t.at(4, () -> husk(2.6, 0, 90, "ds_inf"));
        t.at(6, stand(0, 0, 0, 2.6, 1.2, 1.6));
        t.at(8, () -> hold("jjkcraft:inverted_spear_of_heaven"));
        t.at(10, () -> withTagged(mc, "ds_inf", l -> l.forEach(e -> InfinitySystem.enable(e, 1f, 0.55f, 0.3f, 3f, 100,
                List.of("amplification", "sure_hit", "inverted_spear", "black_flash", "soul")))));
        t.at(14, () -> withTagged(mc, "ds_inf", l -> log("SMOKE vt infinity on the husk: " + l.stream().anyMatch(InfinitySystem::active))));
        t.shot(18, "vt_08_spear_held_infinity_target");
        t.at(20, () -> healths(mc, "ds_inf", "before the spear"));
        t.at(22, () -> attack(mc));
        t.when(23, 34, has("tool_nullify"), "vt_09_spear_through_infinity");
        t.at(36, () -> {
            healths(mc, "ds_inf", "after the spear");
            withTagged(mc, "ds_inf", l -> {
                boolean inf = l.stream().anyMatch(InfinitySystem::active);
                log("SMOKE vt infinity after the spear: " + inf);
                if (inf) log("SMOKE FAIL vt: the Inverted Spear did not nullify Infinity");
            });
        });
        // Playful Cloud: the three-section staff, a blow scaled by the user's own strength
        t.at(40, () -> { clear(); husk(2.6, 0, 90, "ds_t"); });
        t.at(42, () -> hold("jjkcraft:playful_cloud"));
        t.at(44, stand(0, 0, 0, 2.6, 1.2, 1.6));
        t.shot(50, "vt_10_playful_cloud_held");
        t.at(54, () -> attack(mc));
        t.shot(57, "vt_11_playful_cloud_blow");
        t.at(62, () -> healths(mc, "ds_t", "after the cloud"));
        // Split Soul Katana: the soul cut (a fresh husk, the blade fully readied)
        t.at(64, () -> { clear(); husk(2.6, 0, 90, "ds_t"); hold("jjkcraft:split_soul_katana"); });
        t.at(88, () -> attack(mc));
        t.when(89, 100, has("tool_soul_cut"), "vt_12_split_soul_katana_soul_cut");
        t.at(102, () -> healths(mc, "ds_t", "after the katana"));
        // Kamutoke: lightning on the target under the crosshair
        t.at(106, () -> { clear(); husk(8, 0, 90, "ds_t"); });
        t.at(108, () -> hold("jjkcraft:kamutoke"));
        t.at(110, stand(0, 0, 0, 8, 1.0, 0));
        t.at(116, () -> mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND));
        t.when(117, 130, has("tool_lightning"), "vt_13_kamutoke_lightning");
        t.at(134, () -> healths(mc, "ds_t", "after kamutoke"));
        // Prison Realm: opens on a boss-tier target within 4 blocks and seals it after a second
        t.at(138, () -> { clear(); husk(2.8, 0, 90, "ds_t"); });
        t.at(140, () -> hold("jjkcraft:prison_realm"));
        t.at(142, stand(0, 0, 0, 2.8, 1.0, 0));
        t.at(148, () -> mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND));
        t.when(149, 160, has("tool_prison"), "vt_14_prison_realm_opens");
        t.at(176, () -> withTagged(mc, "ds_t", l -> {
            boolean sealed = l.stream().anyMatch(ToolAbilities::sealed);
            log("SMOKE vt prison realm sealed the husk: " + sealed);
            if (!sealed) log("SMOKE FAIL vt: the Prison Realm did not seal the husk");
        }));
        t.shot(178, "vt_15_prison_realm_sealed");
        t.at(180, stand(-2.2, 0, 2.6, 2.8, 1.0, 0));
        t.shot(186, "vt_16_prison_realm_sealed_angle");
        t.at(190, SmokeTechE::clear);
        t.commit(196);
    }

    // ================================================================ The Cursed Forge

    static void forge(Minecraft mc) {
        SmokeTenShadows.TL f = new SmokeTenShadows.TL();
        BlockPos pos = BlockPos.containing(X0 + 2, Y0, Z0);
        f.at(0, () -> {
            cmd("clear @s");
            cmd(String.format(Locale.ROOT, "setblock %d %d %d jjkcraft:cursed_forge", pos.getX(), pos.getY(), pos.getZ()));
            mc.options.setCameraType(BACK);
        });
        f.at(4, stand(-0.5, 0, 0.5, 2.5, 0.6, 0.5));
        f.cam(6, FRONT);
        f.shot(10, "vt_17_cursed_forge_block");
        f.cam(11, FP);
        f.at(14, () -> {
            cmd("item replace entity @s weapon.mainhand with air");
            cmd("give @s jjkcraft:cursed_core_g4 2");
            cmd("give @s minecraft:iron_ingot 3");
            cmd("give @s minecraft:leather 1");
            cmd("give @s jjkcraft:cursed_core_g3 1");
        });
        boolean[] forged = {false};
        f.at(20, () -> {
            onScreen("ForgeScreen",
                    8, (Runnable) () -> { log("SMOKE vt forge screen open"); shot("vt_18_forge_screen_slaughter_demon"); },
                    2, (Runnable) () -> forgeButton(mc, 2),
                    6, (Runnable) () -> shot("vt_19_forge_screen_nunchaku_short"),
                    2, (Runnable) () -> forgeButton(mc, 0),
                    4, (Runnable) () -> forgeButton(mc, ForgeMenu.FORGE),
                    8, (Runnable) () -> {
                        forged[0] = mc.player.getInventory().items.stream().anyMatch(st -> st.getItem() == CursedTools.SLAUGHTER_DEMON.get());
                        log("SMOKE vt forged a slaughter demon: " + forged[0]);
                        shot("vt_20_forge_screen_forged");
                    },
                    2, (Runnable) SmokeTechE::closeScreen);
            mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(pos).add(-0.5, 0, 0), Direction.WEST, pos, false));
        });
        f.at(26, () -> { if (!forged[0]) log("SMOKE FAIL vt: the Cursed Forge did not open or did not forge the Slaughter Demon"); });
        f.at(58, () -> cmd(String.format(Locale.ROOT, "setblock %d %d %d minecraft:air", pos.getX(), pos.getY(), pos.getZ())));
        f.commit(62);
    }
}
