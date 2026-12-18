package com.tylermessick.jjkcraft.client.twoclient;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.client.ClientNet;
import com.tylermessick.jjkcraft.net.S2CFxSpawn;
import com.tylermessick.jjkcraft.net.TrackedState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.AccessibilityOnboardingScreen;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientChatReceivedEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * CI two-client harness, client side (-Djjkcraft.twoclient=A or B; tools/twoclient/README.md). The client joins the
 * dedicated server at -Djjkcraft.twoclient.server (default 127.0.0.1:25565), then plays every scenario in
 * {@link TwoClientScenarios#ALL}. Client A leads: once both players are in, it announces each scenario's start tick on
 * the server's game clock in chat ("TWOCLIENT start i name tick"); both clients then run their steps at the same server
 * ticks. Everything goes to twoclient.log in the game directory: "TWOCLIENT ..." progress, "SYNC key=value" lines that
 * must match between the clients, "EXPECT key=value" lines the scenario requires. Screenshots: screenshots/name.png.
 */
@EventBusSubscriber(modid = JjkCraft.MOD_ID, value = Dist.CLIENT)
public final class TwoClient {
    private TwoClient() {}

    public enum Role { A, B }

    private static final String ROLE = System.getProperty("jjkcraft.twoclient", "");
    private static final boolean ENABLED = ROLE.equals("A") || ROLE.equals("B");
    private static final String SERVER = System.getProperty("jjkcraft.twoclient.server", "127.0.0.1:25565");
    private static final List<String> ONLY = Arrays.stream(System.getProperty("jjkcraft.twoclient.only", "").split(","))
            .map(String::trim).filter(s -> !s.isEmpty()).toList();
    /** Client ticks to wait for the other player or a start announcement before giving up. */
    private static final int PATIENCE = 20 * 240;
    private static final int LEAD_T = 40;

    private enum Phase { TITLE, CONNECTING, WAITING, RUNNING, FINISHING, DONE }

    private static Phase phase = Phase.TITLE;
    private static int titleTicks, retryIn, tries, waited, bothSeenFor;
    private static boolean joinedLogged;
    private static List<TwoClientScenario> scenarios;
    private static int nextIndex;
    private static long announcedFor = -1;
    // the running scenario
    private static Script script;
    private static List<Script.Step> pending = List.of();
    private static int pendingAt;
    private static long t0, finishAt = -1;
    private static final List<Consumer<S2CFxSpawn>> FX = new ArrayList<>();

    /** True when this client is one of the two harness clients. */
    public static boolean active() {
        return ENABLED;
    }

    public static Role role() {
        return ROLE.equals("B") ? Role.B : Role.A;
    }

    /** The other harness player's name as this client knows it (smokeA / smokeB unless overridden). */
    public static String other() {
        return System.getProperty("jjkcraft.twoclient.other", role() == Role.A ? "smokeB" : "smokeA");
    }

    /** Ticks since the running scenario started, on the server's clock (negative before it starts). */
    public static long tick() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level == null ? -1 : mc.level.getGameTime() - t0;
    }

    // ---------------------------------------------------------------- driver

    @SubscribeEvent
    static void onTick(ClientTickEvent.Post e) {
        if (!ENABLED) return;
        Minecraft mc = Minecraft.getInstance();
        switch (phase) {
            case TITLE -> {
                if (mc.screen instanceof AccessibilityOnboardingScreen) {
                    mc.setScreen(new TitleScreen());
                    return;
                }
                if (mc.screen instanceof TitleScreen && ++titleTicks > 20) {
                    log("TWOCLIENT begin role " + ROLE + " user " + mc.getUser().getName() + " server " + SERVER);
                    connect(mc);
                }
            }
            case CONNECTING -> {
                if (mc.level != null && mc.player != null) {
                    phase = Phase.WAITING;
                    waited = 0;
                    return;
                }
                if (mc.screen instanceof DisconnectedScreen || mc.screen instanceof TitleScreen) {
                    if (retryIn == 0) {
                        retryIn = 60;
                        log("TWOCLIENT not connected yet (try " + tries + ")");
                    } else if (--retryIn == 0) {
                        if (tries >= 15) fail("could not join " + SERVER + " after " + tries + " tries");
                        else connect(mc);
                    }
                }
            }
            case WAITING, RUNNING, FINISHING -> {
                // keep the chat empty so command feedback never covers a screenshot (announcements are read on arrival)
                if (mc.level != null) mc.gui.getChat().clearMessages(false);
                inWorld(mc);
            }
            default -> {}
        }
    }

    private static void connect(Minecraft mc) {
        tries++;
        phase = Phase.CONNECTING;
        retryIn = 0;
        ServerAddress addr = ServerAddress.parseString(SERVER);
        ConnectScreen.startConnecting(new TitleScreen(), mc, addr, new ServerData("twoclient", SERVER, ServerData.Type.OTHER), false, null);
    }

    private static void inWorld(Minecraft mc) {
        if (mc.level == null || mc.player == null) {
            if (phase != Phase.DONE && mc.screen instanceof DisconnectedScreen) fail("disconnected from the server");
            return;
        }
        if (!joinedLogged) {
            joinedLogged = true;
            log("TWOCLIENT joined as " + mc.player.getGameProfile().getName() + " at tick " + mc.level.getGameTime());
        }
        long now = mc.level.getGameTime();
        if (phase == Phase.FINISHING) {
            if (now >= finishAt) {
                phase = Phase.DONE;
                log("TWOCLIENT done");
                mc.stop();
            }
            return;
        }
        if (phase == Phase.WAITING) {
            if (++waited > PATIENCE) {
                fail(role() == Role.A ? "the other player never came (or a start was never answered)" : "no start announcement from client A");
                return;
            }
            if (role() == Role.A && announcedFor != nextIndex) {
                boolean both = mc.level.players().stream().anyMatch(p -> p.getGameProfile().getName().equals(other()));
                bothSeenFor = both ? bothSeenFor + 1 : 0;
                // let the other client finish loading before the first start
                if (bothSeenFor > (nextIndex == 0 ? 100 : 0)) announce(now);
            }
            return;
        }
        // RUNNING
        while (pendingAt < pending.size() && t0 + pending.get(pendingAt).tick() <= now) {
            Script.Step st = pending.get(pendingAt++);
            try {
                st.action().run();
            } catch (Throwable t) {
                log("TWOCLIENT FAIL " + script.scenario() + " step at " + st.tick() + " threw " + t);
                JjkCraft.LOG.error("twoclient step failed", t);
            }
        }
        if (pendingAt >= pending.size() && now >= t0 + script.length) {
            log("TWOCLIENT scenario " + script.scenario() + " done");
            FX.clear();
            script = null;
            nextIndex++;
            phase = Phase.WAITING;
            waited = 0;
        }
    }

    private static List<TwoClientScenario> scenarios() {
        if (scenarios == null) scenarios = ONLY.isEmpty() ? TwoClientScenarios.ALL
                : TwoClientScenarios.ALL.stream().filter(s -> ONLY.contains(s.name())).toList();
        return scenarios;
    }

    private static void announce(long now) {
        announcedFor = nextIndex;
        long at = now + LEAD_T;
        if (nextIndex >= scenarios().size()) cmd("tellraw @a \"TWOCLIENT finish " + at + "\"");
        else cmd("tellraw @a \"TWOCLIENT start " + nextIndex + " " + scenarios().get(nextIndex).name() + " " + at + "\"");
    }

    @SubscribeEvent
    static void onChat(ClientChatReceivedEvent.System e) {
        if (!ENABLED) return;
        String m = e.getMessage().getString().trim();
        if (!m.startsWith("TWOCLIENT ")) return;
        String[] w = m.split(" ");
        try {
            if (w[1].equals("finish") && w.length >= 3) {
                finishAt = Long.parseLong(w[2]);
                phase = Phase.FINISHING;
                log("TWOCLIENT finishing at " + finishAt);
            } else if (w[1].equals("start") && w.length >= 5) {
                int i = Integer.parseInt(w[2]);
                TwoClientScenario sc = scenarios().stream().filter(s -> s.name().equals(w[3])).findFirst().orElse(null);
                if (sc == null) {
                    fail("asked to start unknown scenario " + w[3]);
                    return;
                }
                nextIndex = i;
                t0 = Long.parseLong(w[4]);
                FX.clear();
                script = new Script(sc.name());
                sc.script(script, role());
                pending = script.sorted();
                pendingAt = 0;
                phase = Phase.RUNNING;
                log("TWOCLIENT scenario " + sc.name() + " starts at " + t0);
            }
        } catch (RuntimeException ex) {
            log("TWOCLIENT FAIL bad announcement '" + m + "': " + ex);
        }
    }

    /** Called by ClientNet for every S2CFxSpawn, so scenarios can log what both clients were sent. */
    public static void onFx(S2CFxSpawn p) {
        if (!ENABLED || FX.isEmpty()) return;
        for (Consumer<S2CFxSpawn> c : List.copyOf(FX)) c.accept(p);
    }

    // ---------------------------------------------------------------- helpers for scenarios

    /** Listens to S2CFxSpawn packets until the running scenario ends. */
    public static void onFx(Consumer<S2CFxSpawn> c) {
        FX.add(c);
    }

    public static void cmd(String c) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) mc.player.connection.sendCommand(c);
    }

    /** Screenshot screenshots/{scenario}_{name}.png; the CI montage pairs A's and B's shots by name. */
    public static void shot(String name) {
        Minecraft mc = Minecraft.getInstance();
        String n = (script == null ? "x" : script.scenario()) + "_" + name;
        mc.gui.getChat().clearMessages(false);
        Screenshot.grab(mc.gameDirectory, n + ".png", mc.getMainRenderTarget(), m -> {});
        log("TWOCLIENT shot " + n);
    }

    /** Logs a value both clients must agree on. Keys: letters, digits, '.', '_', '-'; values: one line. */
    public static void sync(String key, String value) {
        log("SYNC " + key + "=" + value.replace('\n', ' '));
    }

    /** Logs the value a SYNC key must have. */
    public static void expect(String key, String value) {
        log("EXPECT " + key + "=" + value.replace('\n', ' '));
    }

    /** A player this client can see, by name, or null. */
    public static Player player(String name) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return null;
        return mc.level.players().stream().filter(p -> p.getGameProfile().getName().equals(name)).findFirst().orElse(null);
    }

    /** The TrackedState flags (Zone, Infinity, reinforcement) this client last received for a player; 0 if none yet. */
    public static int flags(String name) {
        Player p = player(name);
        if (p == null) return -1;
        TrackedState ts = ClientNet.tracked(p.getId());
        return ts == null ? 0 : ts.flags();
    }

    public static void fail(String why) {
        log("TWOCLIENT FAIL " + why);
        phase = Phase.DONE;
        Minecraft.getInstance().stop();
    }

    public static void log(String s) {
        JjkCraft.LOG.info(s);
        try {
            Path p = Minecraft.getInstance().gameDirectory.toPath().resolve("twoclient.log");
            Files.writeString(p, s + "\n", StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException ignored) {
        }
    }

    static String fmt(float v) {
        return String.format(Locale.ROOT, "%.1f", v);
    }
}
