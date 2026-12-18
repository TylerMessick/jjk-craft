package com.tylermessick.jjkcraft.hub;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.tylermessick.jjkcraft.JjkCraft;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.AddReloadListenerEvent;

import java.io.Reader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Hub tuning tables from the datapack: data/jjkcraft/jjkcraft/exams.json (one examiner fight per exam id),
 * missions.json (rewards and sizes by grade) and finger_ledger.json (which source owns which of the 20 fingers).
 * Server-side; the board screen gets resolved values in its payload.
 */
@EventBusSubscriber(modid = JjkCraft.MOD_ID)
public final class HubTables {
    private HubTables() {}

    /** One promotion exam: the examiner's stats and the techniques it uses (strike, dash, talisman, stomp, flash). */
    public record Exam(String id, float hp, float damage, float speed, float armor, List<String> moves, int timeT,
                       float yieldFrac, int moveCdT) {}

    public record Missions(int perDay, int areaMin, int areaMax, int areaRadius, int[] exorciseCount, long[] exorciseXp,
                           long[] cleanseXp, int cleanseBelow, long[] deliverXp, long[] yen) {}

    public record LedgerRow(String source, int count) {}

    private static volatile Map<String, Exam> exams = Map.of();
    private static volatile Missions missions = new Missions(3, 160, 480, 64, new int[]{3, 3, 2, 2, 1, 1},
            new long[]{120, 300, 600, 1000, 1600, 2500}, new long[]{200, 400, 800, 1200, 1800, 2600}, 30,
            new long[]{150, 350, 700, 1100, 1700, 2600}, new long[]{500, 1000, 2000, 3500, 5000, 8000});
    /** Same as finger_ledger.json, so a client without the datapack still names each finger's source. */
    private static volatile List<LedgerRow> ledger = List.of(new LedgerRow("finger_bearer", 3), new LedgerRow("rootmaw", 1),
            new LedgerRow("tidewyrm", 2), new LedgerRow("cindercrown", 1), new LedgerRow("patchwork", 1),
            new LedgerRow("detention_vault", 3), new LedgerRow("shibuya", 4), new LedgerRow("night_parade", 2),
            new LedgerRow("culling_game", 1), new LedgerRow("special_wanderer", 2));

    public static Exam exam(String id) {
        return exams.get(id);
    }

    public static Map<String, Exam> exams() {
        return exams;
    }

    public static Missions missions() {
        return missions;
    }

    public static List<LedgerRow> ledger() {
        return ledger;
    }

    /** Finger indices (0..19) that belong to {@code source}, in ledger order. */
    public static List<Integer> fingersOf(String source) {
        List<Integer> out = new ArrayList<>();
        int i = 0;
        for (LedgerRow r : ledger) {
            for (int k = 0; k < r.count(); k++, i++) if (r.source().equals(source)) out.add(i);
        }
        return out;
    }

    /** The ledger source of finger {@code index}, or "unknown". */
    public static String sourceOf(int index) {
        int i = 0;
        for (LedgerRow r : ledger) {
            if (index < i + r.count()) return r.source();
            i += r.count();
        }
        return "unknown";
    }

    public static boolean loaded() {
        return !exams.isEmpty();
    }

    @SubscribeEvent
    static void onReload(AddReloadListenerEvent e) {
        e.addListener(new SimplePreparableReloadListener<JsonObject[]>() {
            @Override
            protected JsonObject[] prepare(ResourceManager rm, ProfilerFiller p) {
                return new JsonObject[]{read(rm, "exams"), read(rm, "missions"), read(rm, "finger_ledger")};
            }

            @Override
            protected void apply(JsonObject[] o, ResourceManager rm, ProfilerFiller p) {
                try {
                    if (o[0] != null) {
                        Map<String, Exam> m = new HashMap<>();
                        for (JsonElement el : o[0].getAsJsonArray("exams")) {
                            JsonObject x = el.getAsJsonObject();
                            List<String> moves = new ArrayList<>();
                            for (JsonElement mv : x.getAsJsonArray("moves")) moves.add(mv.getAsString());
                            Exam ex = new Exam(x.get("id").getAsString(), x.get("hp").getAsFloat(), x.get("damage").getAsFloat(),
                                    x.get("speed").getAsFloat(), x.get("armor").getAsFloat(), moves, x.get("time_t").getAsInt(),
                                    x.get("yield_frac").getAsFloat(), x.get("move_cd_t").getAsInt());
                            m.put(ex.id(), ex);
                        }
                        exams = Map.copyOf(m);
                    }
                    if (o[1] != null) {
                        JsonObject x = o[1];
                        missions = new Missions(x.get("per_day").getAsInt(), x.get("area_min").getAsInt(), x.get("area_max").getAsInt(),
                                x.get("area_radius").getAsInt(), ints(x.getAsJsonArray("exorcise_count")), longs(x.getAsJsonArray("exorcise_xp")),
                                longs(x.getAsJsonArray("cleanse_xp")), x.get("cleanse_below").getAsInt(), longs(x.getAsJsonArray("deliver_xp")),
                                longs(x.getAsJsonArray("yen")));
                    }
                    if (o[2] != null) {
                        List<LedgerRow> l = new ArrayList<>();
                        for (JsonElement el : o[2].getAsJsonArray("sources")) {
                            JsonObject x = el.getAsJsonObject();
                            l.add(new LedgerRow(x.get("source").getAsString(), x.get("count").getAsInt()));
                        }
                        ledger = List.copyOf(l);
                    }
                } catch (Exception ex) {
                    JjkCraft.LOG.error("Bad hub table", ex);
                }
            }
        });
    }

    private static JsonObject read(ResourceManager rm, String name) {
        var res = rm.getResource(JjkCraft.id("jjkcraft/" + name + ".json"));
        if (res.isEmpty()) {
            JjkCraft.LOG.error("Missing data/jjkcraft/jjkcraft/{}.json", name);
            return null;
        }
        try (Reader r = res.get().openAsReader()) {
            return JsonParser.parseReader(r).getAsJsonObject();
        } catch (Exception ex) {
            JjkCraft.LOG.error("Bad data/jjkcraft/jjkcraft/{}.json", name, ex);
            return null;
        }
    }

    private static int[] ints(JsonArray a) {
        int[] o = new int[a.size()];
        for (int i = 0; i < o.length; i++) o[i] = a.get(i).getAsInt();
        return o;
    }

    private static long[] longs(JsonArray a) {
        long[] o = new long[a.size()];
        for (int i = 0; i < o.length; i++) o[i] = a.get(i).getAsLong();
        return o;
    }
}
