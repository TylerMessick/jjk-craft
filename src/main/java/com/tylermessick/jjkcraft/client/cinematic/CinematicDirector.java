package com.tylermessick.jjkcraft.client.cinematic;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.tylermessick.jjkcraft.cinematic.CinematicData;
import com.tylermessick.jjkcraft.client.fx.Shake;
import com.tylermessick.jjkcraft.config.JjkConfig;
import com.tylermessick.jjkcraft.net.S2CCinematicEnd;
import com.tylermessick.jjkcraft.net.S2CCinematicStart;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Client Cinematic Director: plays a cinematic timeline relative to the caster's position and facing.
 * Participants get the camera takeover (unless cinematic_mode=off); bystanders within range get the title, post and
 * sound only. On release the camera blends back to the player's view over 4 frames.
 */
public final class CinematicDirector {
    private CinematicDirector() {}

    static CinematicData data;
    static Entity caster;
    static final List<Entity> participants = new ArrayList<>();
    /** Ids of the caster and participants, to find them again after a dimension change (domain teleport). */
    static int casterId = -1;
    static final List<Integer> participantIds = new ArrayList<>();
    static boolean shortMode, takeover;
    static long startTick;
    static float startPartial;
    static final Set<Integer> firedSounds = new HashSet<>();
    static final Set<Integer> firedShakes = new HashSet<>();
    static int blendFrames;
    static Vec3 lastCamPos;
    static float lastYaw, lastPitch, lastRoll, lastFov = 70;
    // frozen frame of reference: caster position and facing at start
    static Vec3 origin = Vec3.ZERO;
    static float originYaw;
    // camera keys marked "clear": one turn about the anchor (degrees) and scale of their offsets, chosen once per
    // cinematic so every such key sees its anchor without a block in between
    static Double clearYaw;
    static float clearScale = 1f;
    /** The last choice, for the smoke log. */
    public static volatile String lastClear = "";

    public static void start(S2CCinematicStart p) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        CinematicData d = CinematicData.get(p.id()).orElse(null);
        Entity c = mc.level.getEntity(p.caster());
        if (d == null || c == null) return;
        data = d;
        caster = c;
        participants.clear();
        casterId = p.caster();
        participantIds.clear();
        participantIds.addAll(p.participants());
        for (int id : p.participants()) {
            Entity e = mc.level.getEntity(id);
            if (e != null) participants.add(e);
        }
        shortMode = p.mode() == 1;
        String mode = JjkConfig.CLIENT_SPEC.isLoaded() ? JjkConfig.CINEMATIC_MODE.get() : "full";
        if ("short".equals(mode)) shortMode = true;
        takeover = !"off".equals(mode) && participants.contains(mc.player);
        startTick = mc.level.getGameTime();
        startPartial = mc.getTimer().getGameTimeDeltaPartialTick(true);
        firedSounds.clear();
        firedShakes.clear();
        origin = c.position();
        originYaw = c.getYRot();
        clearYaw = null;
        clearScale = 1f;
        blendFrames = 0;
        PostFx.reset();
    }

    public static void end(S2CCinematicEnd p) {
        if (data != null && data.id().equals(p.id())) stop();
    }

    static void stop() {
        if (takeover) blendFrames = 4;
        data = null;
        caster = null;
        casterId = -1;
        participants.clear();
        participantIds.clear();
        takeover = false;
        PostFx.reset();
    }

    public static boolean active() {
        return data != null;
    }

    /** Entity id of the running cinematic's caster, or -1. */
    public static int casterId() {
        return data == null ? -1 : casterId;
    }

    /** The running cinematic's caster as this client sees it now (null when none or not loaded). */
    public static Entity caster() {
        refresh();
        return data == null ? null : caster;
    }

    public static boolean shortMode() {
        return shortMode;
    }

    /**
     * After a dimension change (a domain moves everyone into its instance mid-cinematic) the entities held are gone:
     * look the caster and participants up again by id in the current level so the camera follows them there.
     */
    static void refresh() {
        Minecraft mc = Minecraft.getInstance();
        if (data == null || mc.level == null) return;
        if (caster == null || caster.isRemoved() || caster.level() != mc.level) {
            Entity c = mc.level.getEntity(casterId);
            if (c != null) caster = c;
        }
        boolean stale = false;
        for (Entity e : participants) if (e.isRemoved() || e.level() != mc.level) stale = true;
        if (stale || participants.size() < participantIds.size()) {
            List<Entity> now = new ArrayList<>();
            for (int id : participantIds) {
                Entity e = mc.level.getEntity(id);
                if (e != null) now.add(e);
            }
            if (!now.isEmpty()) {
                participants.clear();
                participants.addAll(now);
            }
        }
    }

    /** True while the local player is a participant whose input is locked. */
    public static boolean locked() {
        return data != null && takeover;
    }

    public static boolean cameraActive() {
        return locked() || blendFrames > 0;
    }

    /** Seconds into the full timeline. */
    public static float time(float partial) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || data == null) return 0;
        float elapsed = (mc.level.getGameTime() - startTick) + partial - startPartial;
        return data.offset(shortMode) + elapsed / 20f;
    }

    public static CinematicData data() {
        return data;
    }

    /** Called every client tick: timed sounds, shake, end-of-range fallback. */
    public static void tick() {
        if (data == null) return;
        refresh();
        float t = time(0);
        float end = shortMode ? data.shortEnd() : data.length();
        if (t > end + 0.5f) {
            stop();
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        for (int i = 0; i < data.sound().size(); i++) {
            JsonObject s = data.sound().get(i);
            float st = s.get("t").getAsFloat();
            if (st <= t && !firedSounds.contains(i) && st >= data.offset(shortMode)) {
                firedSounds.add(i);
                SoundEvent ev = BuiltInRegistries.SOUND_EVENT.get(ResourceLocation.parse(s.get("event").getAsString()));
                if (ev != null) mc.getSoundManager().play(SimpleSoundInstance.forUI(ev, 1f, 1f));
            }
        }
        for (int i = 0; i < data.shake().size(); i++) {
            JsonObject s = data.shake().get(i);
            float st = s.get("t").getAsFloat();
            if (st <= t && !firedShakes.contains(i) && st >= data.offset(shortMode)) {
                firedShakes.add(i);
                Shake.add(s.get("trauma").getAsFloat(), s.has("decay") ? s.get("decay").getAsFloat() : 1.5f);
            }
        }
    }

    // ------------------------------------------------------------------ camera

    /** The camera for this frame: {x, y, z, yaw, pitch, roll, fov}, or null when the player view applies. */
    public static double[] camera(float partial, Vec3 playerEye, float playerYaw, float playerPitch, float playerFov) {
        float[] sh = Shake.sample(Minecraft.getInstance().level == null ? 0 : Minecraft.getInstance().level.getGameTime() + partial);
        if (locked()) {
            refresh();
            double[] cam = evalCamera(time(partial), partial);
            if (cam == null) return null;
            lastCamPos = new Vec3(cam[0], cam[1], cam[2]);
            lastYaw = (float) cam[3];
            lastPitch = (float) cam[4];
            lastRoll = (float) cam[5];
            lastFov = (float) cam[6];
            cam[3] += sh[0];
            cam[4] += sh[1];
            cam[5] += sh[2];
            return cam;
        }
        if (blendFrames > 0 && lastCamPos != null) {
            float f = 1f - blendFrames / 5f;
            blendFrames--;
            Vec3 pos = lastCamPos.lerp(playerEye, f);
            return new double[]{pos.x, pos.y, pos.z, Mth.rotLerp(f, lastYaw, playerYaw), Mth.lerp(f, lastPitch, playerPitch),
                    Mth.lerp(f, lastRoll, 0), Mth.lerp(f, lastFov, playerFov)};
        }
        return null;
    }

    private static Vec3 anchor(String name, float partial) {
        if (caster == null) return origin;
        Entity target = participants.size() > 1 ? participants.get(1) : null;
        Vec3 cp = caster.getPosition(partial);
        return switch (name) {
            case "target" -> target == null ? cp.add(0, 1.2, 0) : target.getPosition(partial).add(0, target.getBbHeight() * 0.6, 0);
            case "mid" -> target == null ? cp.add(0, 1.2, 0) : cp.add(target.getPosition(partial)).scale(0.5).add(0, 1.1, 0);
            case "bone:left_hand" -> local(new Vec3(0.35, 1.25, 0.35)).add(cp);
            case "bone:right_hand" -> local(new Vec3(-0.35, 1.25, 0.35)).add(cp);
            case "bone:hands_mid" -> local(new Vec3(0, 1.3, 0.45)).add(cp);
            case "head" -> cp.add(0, caster.getEyeHeight(), 0);
            default -> cp.add(0, 1.2, 0);
        };
    }

    /** Caster-relative frame: +x right, +y up, +z forward (caster facing at trigger). */
    private static Vec3 local(Vec3 v) {
        double yaw = Math.toRadians(originYaw);
        double fx = -Math.sin(yaw), fz = Math.cos(yaw);   // forward
        double rx = -fz, rz = fx;                          // right
        return new Vec3(rx * v.x + fx * v.z, v.y, rz * v.x + fz * v.z);
    }

    private static Vec3 vec(JsonElement e) {
        JsonArray a = e.getAsJsonArray();
        return new Vec3(a.get(0).getAsDouble(), a.get(1).getAsDouble(), a.get(2).getAsDouble());
    }

    private static Vec3 pos(JsonObject k, float partial, float tSince) {
        String base = k.has("anchor") ? k.get("anchor").getAsString() : "caster";
        Vec3 b = base.equals("caster") && caster != null ? caster.getPosition(partial) : anchor(base, partial);
        if (k.has("orbit")) {
            JsonObject o = k.getAsJsonObject("orbit");
            double deg = o.get("deg").getAsDouble(), radius = o.get("radius").getAsDouble();
            double ang = Math.toRadians(o.has("from") ? o.get("from").getAsDouble() : 0) + Math.toRadians(deg) * Math.min(1, tSince / Math.max(0.01, o.has("over") ? o.get("over").getAsDouble() : 0.6));
            Vec3 c = anchor(o.has("around") ? o.get("around").getAsString() : "head", partial);
            return c.add(local(new Vec3(Math.sin(ang) * radius, 0.1, Math.cos(ang) * radius)));
        }
        Vec3 off = local(vec(k.get("pos")));
        if (k.has("clear") && k.get("clear").getAsBoolean() && !base.equals("caster")) {
            if (clearYaw == null) chooseClear(partial);
            off = rotY(off, clearYaw).scale(clearScale);
        }
        return b.add(off);
    }

    private static Vec3 rotY(Vec3 v, double deg) {
        double r = Math.toRadians(deg), c = Math.cos(r), sn = Math.sin(r);
        return new Vec3(v.x * c - v.z * sn, v.y, v.x * sn + v.z * c);
    }

    /**
     * Picks the turn about the anchor and the pull-in for the keys marked "clear": the first of a few candidates
     * (as authored, then swung to either side, then pulled closer) from which every such key's camera sees its anchor
     * with nothing solid in between or around the lens. Falls back to the authored spot.
     */
    private static void chooseClear(float partial) {
        clearYaw = 0.0;
        clearScale = 1f;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || data == null) return;
        List<JsonObject> keys = new ArrayList<>();
        for (JsonObject k : data.camera()) if (k.has("clear") && k.get("clear").getAsBoolean() && k.has("pos")) keys.add(k);
        double[] yaws = {0, 35, -35, 70, -70, 110, -110, 150, -150, 180};
        float[] scales = {1f, 0.8f, 0.6f, 0.45f};
        for (float sc : scales) {
            for (double y : yaws) {
                boolean ok = true;
                for (JsonObject k : keys) {
                    String base = k.has("anchor") ? k.get("anchor").getAsString() : "caster";
                    Vec3 a = anchor(base, partial);
                    if (!clearView(mc.level, a, a.add(rotY(local(vec(k.get("pos"))), y).scale(sc)))) {
                        ok = false;
                        break;
                    }
                }
                if (ok) {
                    clearYaw = y;
                    clearScale = sc;
                    lastClear = data.id() + " turn " + (int) y + " scale " + sc;
                    return;
                }
            }
        }
        lastClear = data.id() + " no clear spot";
    }

    private static boolean clearView(net.minecraft.world.level.Level level, Vec3 from, Vec3 cam) {
        Vec3 d = cam.subtract(from);
        double len = d.length();
        if (len < 1e-3) return true;
        Vec3 past = from.add(d.scale((len + 0.4) / len));
        var hit = level.clip(new net.minecraft.world.level.ClipContext(from, past, net.minecraft.world.level.ClipContext.Block.VISUAL,
                net.minecraft.world.level.ClipContext.Fluid.NONE, net.minecraft.world.phys.shapes.CollisionContext.empty()));
        if (hit.getType() != net.minecraft.world.phys.HitResult.Type.MISS) return false;
        return level.noBlockCollision(null, new net.minecraft.world.phys.AABB(cam, cam).inflate(0.25));
    }

    private static Vec3 look(JsonObject k, float partial) {
        JsonElement l = k.get("look");
        if (l == null) return anchor("target", partial);
        if (l.isJsonPrimitive()) return anchor(l.getAsString(), partial);
        return (caster == null ? origin : caster.getPosition(partial)).add(local(vec(l)));
    }

    private static double[] evalCamera(float t, float partial) {
        List<JsonObject> keys = data.camera();
        if (keys.isEmpty()) return null;
        int i = 0;
        while (i + 1 < keys.size() && keys.get(i + 1).get("t").getAsFloat() <= t) i++;
        JsonObject k0 = keys.get(i);
        float t0 = k0.get("t").getAsFloat();
        Vec3 p = pos(k0, partial, t - t0);
        Vec3 l = look(k0, partial);
        float fov = k0.has("fov") ? k0.get("fov").getAsFloat() : 70;
        if (i + 1 < keys.size()) {
            JsonObject k1 = keys.get(i + 1);
            String ease = k1.has("ease") ? k1.get("ease").getAsString() : "linear";
            if (!ease.equals("snap")) {
                float t1 = k1.get("t").getAsFloat();
                float f = Mth.clamp((t - t0) / Math.max(0.001f, t1 - t0), 0, 1);
                if (ease.equals("in_out")) f = f * f * (3 - 2 * f);
                p = p.lerp(pos(k1, partial, 0), f);
                l = l.lerp(look(k1, partial), f);
                if (k1.has("fov")) fov = Mth.lerp(f, fov, k1.get("fov").getAsFloat());
            }
        }
        Vec3 d = l.subtract(p);
        double yaw = Math.toDegrees(Math.atan2(-d.x, d.z));
        double pitch = Math.toDegrees(-Math.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z)));
        double roll = k0.has("roll") ? k0.get("roll").getAsDouble() : 0;
        return new double[]{p.x, p.y, p.z, yaw, pitch, roll, fov};
    }

    public static void reset() {
        stop();
        blendFrames = 0;
    }
}
