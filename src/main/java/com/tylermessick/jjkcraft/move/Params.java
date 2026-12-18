package com.tylermessick.jjkcraft.move;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.data.MoveDef;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Typed read access to a move's {@code params} block. Every tunable number of a move lives there (Build spec section 0),
 * so executors read them through this class instead of holding constants. A missing or mistyped required param logs
 * one error per move and key and returns 0 / false / "", so a data mistake never crashes a cast.
 */
public final class Params {
    private static final Set<String> WARNED = new HashSet<>();
    private final MoveDef move;
    private final Map<String, JsonElement> map;

    public Params(MoveDef move) {
        this.move = move;
        this.map = move.params();
    }

    public boolean has(String key) {
        return map.containsKey(key);
    }

    /** Required float. */
    public float f(String key) {
        JsonElement e = map.get(key);
        if (e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isNumber()) return e.getAsFloat();
        warn(key, "number");
        return 0f;
    }

    /** Optional float. */
    public float f(String key, float fallback) {
        JsonElement e = map.get(key);
        return e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isNumber() ? e.getAsFloat() : fallback;
    }

    /** Required int (ticks, counts). */
    public int i(String key) {
        return Math.round(f(key));
    }

    public int i(String key, int fallback) {
        return Math.round(f(key, fallback));
    }

    /** Required boolean. */
    public boolean b(String key) {
        JsonElement e = map.get(key);
        if (e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isBoolean()) return e.getAsBoolean();
        warn(key, "boolean");
        return false;
    }

    public boolean b(String key, boolean fallback) {
        JsonElement e = map.get(key);
        return e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isBoolean() ? e.getAsBoolean() : fallback;
    }

    /** Required string. */
    public String s(String key) {
        JsonElement e = map.get(key);
        if (e != null && e.isJsonPrimitive()) return e.getAsString();
        warn(key, "string");
        return "";
    }

    public String s(String key, String fallback) {
        JsonElement e = map.get(key);
        return e != null && e.isJsonPrimitive() ? e.getAsString() : fallback;
    }

    /** A string list; a single string reads as a one-element list. Missing gives an empty list. */
    public List<String> list(String key) {
        JsonElement e = map.get(key);
        List<String> out = new ArrayList<>();
        if (e == null) return out;
        if (e.isJsonArray()) {
            for (JsonElement x : (JsonArray) e) if (x.isJsonPrimitive()) out.add(x.getAsString());
        } else if (e.isJsonPrimitive()) {
            out.add(e.getAsString());
        }
        return out;
    }

    /** The raw element, for executors with structured params. */
    public JsonElement raw(String key) {
        return map.get(key);
    }

    private void warn(String key, String type) {
        if (WARNED.add(move.id() + "/" + key)) {
            JjkCraft.LOG.error("move {}: param '{}' missing or not a {} (check data/jjkcraft/jjkcraft/move/{}.json)", move.id(), key, type, move.id());
        }
    }
}
