package com.tylermessick.jjkcraft.hub;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.core.GameData;
import com.tylermessick.jjkcraft.core.ModAttachments;
import com.tylermessick.jjkcraft.core.SorcererData;
import com.tylermessick.jjkcraft.entity.curse.CurseEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.util.Random;

/**
 * The Jujutsu High mission board (Design tab: three missions refresh each in-game day; rewards Sorcerer XP and yen).
 * Kinds: exorcise N curses of a grade in a named area, clear an area's Negative Energy below a threshold, bring Cursed
 * Cores. Offers are rolled per player per day from the day and the player's UUID, sized by grade (missions.json).
 */
@EventBusSubscriber(modid = JjkCraft.MOD_ID)
public final class Missions {
    private Missions() {}

    /** Negative Energy reader, set by the world system (NegativeEnergy). Null: cleanse missions are not offered. */
    public interface NeView {
        int value(ServerLevel level, BlockPos pos);
    }

    public static volatile NeView NE = com.tylermessick.jjkcraft.world.NegativeEnergy::value;

    /** Curse grade indices that have curses (Grade 4, 3, 2, 1, Special; nothing is Semi-1). */
    static final int[] CURSE_GRADES = {0, 1, 2, 4, 5};

    static final String[] DIRS = {"s", "sw", "w", "nw", "n", "ne", "e", "se"};

    public static long day(ServerLevel level) {
        return level.getServer().overworld().getDayTime() / 24000L;
    }

    /** Rolls today's offers if the day changed (the taken mission carries over until it is turned in or abandoned). */
    public static void refresh(ServerPlayer p) {
        HubData h = p.getData(HubReg.HUB);
        long day = day(p.serverLevel());
        if (h.offerDay == day && !h.offers.isEmpty()) return;
        Mission keep = h.activeMission();
        int keepProgress = h.progress;
        h.offers.clear();
        h.offers.addAll(roll(p, day));
        h.offerDay = day;
        h.doneMask = 0;
        h.active = -1;
        h.progress = 0;
        if (keep != null) {
            h.offers.set(0, keep);
            h.active = 0;
            h.progress = keepProgress;
        }
    }

    static java.util.List<Mission> roll(ServerPlayer p, long day) {
        SorcererData d = p.getData(ModAttachments.SORCERER);
        HubTables.Missions t = HubTables.missions();
        Random r = new Random(day * 0x9E3779B97F4A7C15L ^ p.getUUID().getLeastSignificantBits() ^ p.server.overworld().getSeed());
        java.util.List<Mission> out = new java.util.ArrayList<>();
        BlockPos from = HubSite.get(p.server).placed() ? HubSite.get(p.server).board() : p.blockPosition();
        for (int i = 0; i < t.perDay(); i++) {
            int g = Math.max(0, Math.min(5, d.gradeIndex));
            int c = curseGradeNear(g, r);
            String kind = i == 0 ? "exorcise" : i == 1 ? (NE != null ? "cleanse" : "exorcise") : (coreItem(c) != null ? "deliver" : "exorcise");
            BlockPos center = areaPoint(p.serverLevel(), from, r, t);
            String area = areaName(p.serverLevel(), from, center);
            switch (kind) {
                case "cleanse" -> out.add(new Mission("cleanse", c, t.cleanseBelow(), center, t.areaRadius(), area, "",
                        t.cleanseXp()[g], t.yen()[g]));
                case "deliver" -> {
                    int n = 1 + r.nextInt(2);
                    out.add(new Mission("deliver", c, n, from, 0, "", coreItem(c).toString(), t.deliverXp()[c] * n, t.yen()[c] * n));
                }
                default -> {
                    int n = t.exorciseCount()[c] + r.nextInt(2);
                    out.add(new Mission("exorcise", c, n, center, t.areaRadius(), area, "", t.exorciseXp()[c] * n / t.exorciseCount()[c],
                            t.yen()[c]));
                }
            }
        }
        return out;
    }

    static int curseGradeNear(int g, Random r) {
        int best = 0;
        for (int c : CURSE_GRADES) if (c <= g) best = c;
        if (r.nextFloat() < 0.35f) {
            for (int k = CURSE_GRADES.length - 1; k > 0; k--) if (CURSE_GRADES[k] == best) return CURSE_GRADES[k - 1];
        }
        return best;
    }

    /** The Cursed Core item of a curse grade (the world system's cursed_core_g4 .. _special), or null if none is registered. */
    public static ResourceLocation coreItem(int grade) {
        String suffix = switch (grade) {
            case 0 -> "g4";
            case 1 -> "g3";
            case 2 -> "g2";
            case 4 -> "g1";
            case 5 -> "special";
            default -> "";
        };
        ResourceLocation id = JjkCraft.id("cursed_core_" + suffix);
        return !suffix.isEmpty() && BuiltInRegistries.ITEM.containsKey(id) ? id : null;
    }

    static BlockPos areaPoint(ServerLevel level, BlockPos from, Random r, HubTables.Missions t) {
        double a = r.nextDouble() * Math.PI * 2;
        int dist = t.areaMin() + r.nextInt(Math.max(1, t.areaMax() - t.areaMin()));
        int x = from.getX() + (int) Math.round(Math.sin(a) * dist), z = from.getZ() + (int) Math.round(Math.cos(a) * dist);
        int y = level.getChunkSource().getGenerator().getBaseHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG, level, level.getChunkSource().randomState());
        return new BlockPos(x, y, z);
    }

    /** "biome id|distance|direction": the client renders it as e.g. "Plains, 320 m northeast". */
    static String areaName(ServerLevel level, BlockPos from, BlockPos at) {
        String biome = level.getBiome(at).unwrapKey().map(k -> k.location().toString()).orElse("minecraft:plains");
        double dx = at.getX() - from.getX(), dz = at.getZ() - from.getZ();
        int dist = (int) Math.round(Math.sqrt(dx * dx + dz * dz) / 10.0) * 10;
        double ang = Math.toDegrees(Math.atan2(-dx, dz)); // 0 = south, 90 = west, matching DIRS order
        int k = Math.floorMod((int) Math.round(ang / 45.0), 8);
        return biome + "|" + dist + "|" + DIRS[k];
    }

    // ---------------------------------------------------------------- board actions

    public static void open(ServerPlayer p) {
        refresh(p);
        p.level().playSound(null, p.blockPosition(), HubReg.BOARD_OPEN.get(), SoundSource.BLOCKS, 0.8f, 1f);
        HubNet.openBoard(p);
    }

    public static void onAction(ServerPlayer p, int action, int index) {
        HubData h = p.getData(HubReg.HUB);
        refresh(p);
        switch (action) {
            case HubNet.C2SBoardAction.TAKE -> take(p, index);
            case HubNet.C2SBoardAction.ABANDON -> {
                Mission m = h.activeMission();
                if (m != null && "exorcise".equals(m.type())) sighting(p, m, false);
                h.active = -1;
                h.progress = 0;
            }
            case HubNet.C2SBoardAction.TURN_IN -> turnIn(p);
            default -> {}
        }
        HubNet.openBoard(p);
    }

    public static boolean take(ServerPlayer p, int index) {
        HubData h = p.getData(HubReg.HUB);
        if (index < 0 || index >= h.offers.size() || (h.doneMask & (1 << index)) != 0 || h.active >= 0) return false;
        h.active = index;
        h.progress = 0;
        Mission m = h.activeMission();
        if (m != null && "deliver".equals(m.type())) h.progress = countItem(p, m.item());
        if (m != null && "exorcise".equals(m.type())) sighting(p, m, true);
        return true;
    }

    /**
     * A curse sighting: an exorcise mission's area carries Negative Energy in its grade's band while the mission is
     * open, so curses of that grade really spawn there in the dark. Without
     * it, missions above Grade 4 would send players to fields where only Grade 4 curses can appear.
     */
    static void sighting(ServerPlayer p, Mission m, boolean on) {
        net.minecraft.server.level.ServerLevel ow = p.server.overworld();
        if (!on) {
            com.tylermessick.jjkcraft.world.NegativeEnergy.removeSource(ow, m.center());
            return;
        }
        int tier = com.tylermessick.jjkcraft.entity.curse.CurseGrades.tier(m.grade());
        if (tier == 0) return;   // Grade 4 curses spawn anywhere after dark
        // just inside the band by day; night's +15 keeps Grades 3 and 2 in band and lets a Grade 1 area draw the day's
        // one Special-grade wanderer (otherwise the spawner keeps it at Grade 1)
        int amount = com.tylermessick.jjkcraft.entity.curse.CurseGrades.BAND_MAX[tier - 1] + 2;
        com.tylermessick.jjkcraft.world.NegativeEnergy.addSource(ow, m.center(), Math.max(16, m.radius()), amount);
    }

    public static boolean turnIn(ServerPlayer p) {
        HubData h = p.getData(HubReg.HUB);
        Mission m = h.activeMission();
        if (m == null) return false;
        if ("deliver".equals(m.type())) {
            h.progress = countItem(p, m.item());
            if (h.progress < m.count()) return false;
            removeItem(p, m.item(), m.count());
        } else if (h.progress < m.count()) {
            return false;
        }
        if ("exorcise".equals(m.type())) sighting(p, m, false);
        h.doneMask |= 1 << h.active;
        h.active = -1;
        h.progress = 0;
        h.missionsDone++;
        h.yen += m.yen();
        Progression.addXp(p, m.xp());
        p.level().playSound(null, p.blockPosition(), HubReg.MISSION_DONE.get(), SoundSource.PLAYERS, 1f, 1f);
        p.displayClientMessage(Component.translatable("jjkcraft.hub.mission_reward", m.xp(), m.yen()), false);
        HubNet.syncHud(p);
        return true;
    }

    static int countItem(ServerPlayer p, String item) {
        Item it = BuiltInRegistries.ITEM.get(ResourceLocation.parse(item));
        int n = 0;
        for (ItemStack s : p.getInventory().items) if (s.is(it)) n += s.getCount();
        return n;
    }

    static void removeItem(ServerPlayer p, String item, int count) {
        Item it = BuiltInRegistries.ITEM.get(ResourceLocation.parse(item));
        for (ItemStack s : p.getInventory().items) {
            if (count <= 0) break;
            if (!s.is(it)) continue;
            int k = Math.min(count, s.getCount());
            s.shrink(k);
            count -= k;
        }
    }

    // ---------------------------------------------------------------- progress

    /** The world system's exorcism event carries the credited player (killer, or a shikigami's owner). */
    @SubscribeEvent
    static void onExorcised(com.tylermessick.jjkcraft.world.CurseExorcisedEvent e) {
        if (e.player() != null) exorcised(e.player(), e.curse());
    }

    /** Counts an exorcism toward the player's exorcise mission. Public so the world system can credit kills it makes. */
    public static void exorcised(ServerPlayer p, CurseEntity c) {
        HubData h = p.getData(HubReg.HUB);
        Mission m = h.activeMission();
        if (m == null || !"exorcise".equals(m.type()) || h.progress >= m.count()) return;
        if (c.grade() != m.grade() || !m.inArea(c.blockPosition())) return;
        h.progress++;
        if (h.progress >= m.count()) {
            p.displayClientMessage(Component.translatable("jjkcraft.hub.mission_complete"), true);
            p.level().playSound(null, p.blockPosition(), HubReg.MISSION_DONE.get(), SoundSource.PLAYERS, 0.6f, 1.3f);
        }
        HubNet.syncHud(p);
    }

    @SubscribeEvent
    static void onTick(PlayerTickEvent.Post e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || p.tickCount % 100 != 13) return;
        HubData h = p.getData(HubReg.HUB);
        Mission m = h.activeMission();
        if (m == null) return;
        if ("cleanse".equals(m.type()) && NE != null && h.progress < 1 && p.blockPosition().closerThan(m.center(), m.radius())) {
            if (NE.value(p.serverLevel(), m.center()) < m.count()) {
                h.progress = m.count();
                p.displayClientMessage(Component.translatable("jjkcraft.hub.mission_complete"), true);
                HubNet.syncHud(p);
            }
        } else if ("deliver".equals(m.type())) {
            int n = countItem(p, m.item());
            if (n != h.progress) {
                h.progress = n;
                HubNet.syncHud(p);
            }
        }
    }

    @SubscribeEvent
    static void onLogin(PlayerEvent.PlayerLoggedInEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) HubNet.syncHud(p);
    }
}
