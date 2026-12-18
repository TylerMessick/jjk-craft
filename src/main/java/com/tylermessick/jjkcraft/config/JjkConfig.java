package com.tylermessick.jjkcraft.config;

import net.neoforged.neoforge.common.ModConfigSpec;

import java.util.List;

/** Server (jjkcraft-server.toml, synced) and client (jjkcraft-client.toml) config, keys exactly as the Build spec lists them. */
public final class JjkConfig {
    private JjkConfig() {}

    public static final ModConfigSpec SERVER_SPEC;
    public static final ModConfigSpec CLIENT_SPEC;

    // server
    public static ModConfigSpec.ConfigValue<String> TECHNIQUE_ASSIGNMENT;
    public static ModConfigSpec.BooleanValue UNIQUE_TECHNIQUES;
    public static ModConfigSpec.BooleanValue CANON_PERMADEATH;
    public static ModConfigSpec.BooleanValue CURSES_REPLACE_HOSTILES;
    public static ModConfigSpec.ConfigValue<String> TECHNIQUE_BLOCK_DAMAGE;
    public static ModConfigSpec.ConfigValue<String> DOMAIN_BLOCK_DAMAGE;
    public static ModConfigSpec.IntValue MAX_DOMAIN_OCCUPANTS;
    public static ModConfigSpec.ConfigValue<String> CINEMATIC_MAX_MODE;
    public static ModConfigSpec.DoubleValue PVP_TECHNIQUE_MULT;
    public static ModConfigSpec.DoubleValue PVP_SHRINE_MULT;
    public static ModConfigSpec.BooleanValue FINGER_DUPLICATES;
    public static ModConfigSpec.BooleanValue NIGHT_PARADE_ENABLED;
    public static ModConfigSpec.DoubleValue CULLING_GAME_VOTE_THRESHOLD;

    // client
    public static ModConfigSpec.ConfigValue<String> CINEMATIC_MODE;
    public static ModConfigSpec.BooleanValue REDUCED_FLASHING;
    public static ModConfigSpec.BooleanValue MOVE_CALLOUTS;
    public static ModConfigSpec.BooleanValue KANJI_TITLES;
    public static ModConfigSpec.DoubleValue SCREEN_SHAKE_SCALE;
    public static ModConfigSpec.DoubleValue HUD_SCALE;
    public static ModConfigSpec.BooleanValue CE_COLORBLIND_PALETTE;
    public static ModConfigSpec.IntValue HOLD_THRESHOLD_T;

    private static final List<String> OFF_TEMP_PERM = java.util.Arrays.asList("off", "temporary", "permanent");
    private static final List<String> CINE = java.util.Arrays.asList("full", "short", "off");

    static {
        ModConfigSpec.Builder s = new ModConfigSpec.Builder();
        TECHNIQUE_ASSIGNMENT = s.comment("How Awakening assigns an innate technique: random (weighted roll) or admin (set with /jjk technique).")
                .defineInList("technique_assignment", "random", java.util.Arrays.asList("random", "admin"));
        UNIQUE_TECHNIQUES = s.comment("One holder per technique per server; rolls skip taken techniques.").define("unique_techniques", true);
        CANON_PERMADEATH = s.comment("Ten Shadows shikigami are gone forever when destroyed.").define("canon_permadeath", false);
        CURSES_REPLACE_HOSTILES = s.define("curses_replace_hostiles", false);
        TECHNIQUE_BLOCK_DAMAGE = s.defineInList("technique_block_damage", "temporary", OFF_TEMP_PERM);
        DOMAIN_BLOCK_DAMAGE = s.defineInList("domain_block_damage", "temporary", OFF_TEMP_PERM);
        MAX_DOMAIN_OCCUPANTS = s.defineInRange("max_domain_occupants", 16, 1, 64);
        CINEMATIC_MAX_MODE = s.comment("Server cap on cinematics: full | short | off").defineInList("cinematic_max_mode", "full", CINE);
        PVP_TECHNIQUE_MULT = s.defineInRange("pvp_technique_mult", 0.6, 0.0, 2.0);
        PVP_SHRINE_MULT = s.defineInRange("pvp_shrine_mult", 0.5, 0.0, 2.0);
        FINGER_DUPLICATES = s.define("finger_duplicates", false);
        NIGHT_PARADE_ENABLED = s.define("night_parade_enabled", true);
        CULLING_GAME_VOTE_THRESHOLD = s.defineInRange("culling_game_vote_threshold", 0.5, 0.0, 1.0);
        SERVER_SPEC = s.build();

        ModConfigSpec.Builder c = new ModConfigSpec.Builder();
        CINEMATIC_MODE = c.defineInList("cinematic_mode", "full", CINE);
        REDUCED_FLASHING = c.comment("Removes invert and white frames, halves chromatic split.").define("reduced_flashing", false);
        MOVE_CALLOUTS = c.define("move_callouts", true);
        KANJI_TITLES = c.define("kanji_titles", true);
        SCREEN_SHAKE_SCALE = c.defineInRange("screen_shake_scale", 1.0, 0.0, 1.5);
        HUD_SCALE = c.defineInRange("hud_scale", 1.0, 0.5, 2.0);
        CE_COLORBLIND_PALETTE = c.comment("Yellow-black CE bar instead of blue-black.").define("ce_colorblind_palette", false);
        HOLD_THRESHOLD_T = c.comment("Ticks a technique key must be held to count as a hold (Blue hold, Rabbit Escape, ...) instead of a tap.")
                .defineInRange("hold_threshold_t", 6, 2, 20);
        CLIENT_SPEC = c.build();
    }

    public static boolean uniqueTechniques() {
        return SERVER_SPEC.isLoaded() ? UNIQUE_TECHNIQUES.get() : true;
    }

    public static int holdThreshold() {
        return CLIENT_SPEC.isLoaded() ? HOLD_THRESHOLD_T.get() : 6;
    }

    public static String techniqueAssignment() {
        return SERVER_SPEC.isLoaded() ? TECHNIQUE_ASSIGNMENT.get() : "random";
    }
}
