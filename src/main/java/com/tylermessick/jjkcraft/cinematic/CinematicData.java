package com.tylermessick.jjkcraft.cinematic;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.tylermessick.jjkcraft.JjkCraft;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * A cinematic timeline (assets/jjkcraft/cinematics/<id>.json, times in seconds). Read from the mod jar on both sides:
 * the server needs length, short range and marks; the client plays every track.
 */
public record CinematicData(String id, float length, float shortStart, float shortEnd, float impact, float release,
                            List<JsonObject> camera, List<JsonObject> post, Optional<JsonObject> title,
                            List<JsonObject> vfx, List<JsonObject> sound, List<JsonObject> shake) {

    private static final Map<String, Optional<CinematicData>> CACHE = new ConcurrentHashMap<>();

    public static Optional<CinematicData> get(String id) {
        String path = id.contains(":") ? id.substring(id.indexOf(':') + 1) : id;
        return CACHE.computeIfAbsent(path, CinematicData::load);
    }

    /** True if the cinematic file exists in the jar (no logging; for callers that can play without it). */
    public static boolean exists(String id) {
        String path = id.contains(":") ? id.substring(id.indexOf(':') + 1) : id;
        return CinematicData.class.getResource("/assets/" + JjkCraft.MOD_ID + "/cinematics/" + path + ".json") != null;
    }

    /** Ticks from the start of the played range to its end. */
    public int ticks(boolean shortMode) {
        float s = shortMode ? shortEnd - shortStart : length;
        return Math.max(1, Math.round(s * 20f));
    }

    /** Tick (relative to start of the played range) at which queued damage lands. */
    public int impactTick(boolean shortMode) {
        float t = shortMode ? Math.max(0f, Math.min(impact, shortEnd) - shortStart) : impact;
        return Math.max(0, Math.round(t * 20f));
    }

    /** Seconds into the full timeline where the played range starts. */
    public float offset(boolean shortMode) {
        return shortMode ? shortStart : 0f;
    }

    private static Optional<CinematicData> load(String path) {
        String res = "/assets/" + JjkCraft.MOD_ID + "/cinematics/" + path + ".json";
        try (InputStream in = CinematicData.class.getResourceAsStream(res)) {
            if (in == null) {
                JjkCraft.LOG.error("Missing cinematic {}", res);
                return Optional.empty();
            }
            JsonObject o = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            float length = o.get("length").getAsFloat();
            JsonArray sh = o.getAsJsonArray("short");
            JsonObject marks = o.getAsJsonObject("marks");
            return Optional.of(new CinematicData(o.get("id").getAsString(), length,
                    sh.get(0).getAsFloat(), sh.get(1).getAsFloat(),
                    marks.get("impact").getAsFloat(), marks.has("release") ? marks.get("release").getAsFloat() : length,
                    objs(o, "camera"), objs(o, "post"),
                    o.has("title") ? Optional.of(o.getAsJsonObject("title")) : Optional.empty(),
                    objs(o, "vfx"), objs(o, "sound"), objs(o, "shake")));
        } catch (Exception e) {
            JjkCraft.LOG.error("Bad cinematic {}", res, e);
            return Optional.empty();
        }
    }

    private static List<JsonObject> objs(JsonObject o, String key) {
        List<JsonObject> out = new ArrayList<>();
        if (o.has(key)) for (JsonElement e : o.getAsJsonArray(key)) out.add(e.getAsJsonObject());
        return out;
    }
}
