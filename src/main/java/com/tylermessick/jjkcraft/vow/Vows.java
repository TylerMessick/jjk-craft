package com.tylermessick.jjkcraft.vow;

import com.tylermessick.jjkcraft.core.ModAttachments;
import com.tylermessick.jjkcraft.core.SorcererData;
import com.tylermessick.jjkcraft.core.VowInstance;
import com.tylermessick.jjkcraft.data.MoveDef;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The binding vow registry (Build spec section 5, Design tab Binding Vows). Each vow has a condition, a bonus and a
 * break check that {@link VowSystem} runs every 20 ticks. A broken vow (its condition violated, or the vow dropped
 * within one game day of binding it) locks every technique move for 24000 ticks.
 * <ul>
 *   <li>time_vow: no technique 06:00-18:00 game time; Output x1.30 at night. Casting by day breaks it.</li>
 *   <li>life_vow: at 8 HP or less Output x1.50; at full health Output x0.80. Nothing to break but dropping it early.</li>
 *   <li>restricted_range (param: one of your technique moves): that move works only within 8 blocks, its damage x1.40.</li>
 *   <li>tool_vow (param: a cursed tool id, Grade 2): attack with that tool only under 50% HP; its hits deal +25%.</li>
 * </ul>
 */
public final class Vows {
    private Vows() {}

    public static final int MIN_GRADE = 2;            // Sorcerer Profile, Grade 2+
    public static final int LOCK_T = 24000;           // one in-game day
    public static final int EARLY_DROP_T = 24000;     // dropping a vow within one game day breaks it
    public static final int CHECK_EVERY_T = 20;
    public static final double RESTRICT_RANGE = 8.0;

    public interface Def {
        String id();

        /** True when this vow needs a parameter (a move id or a tool id). */
        default boolean needsParam() { return false; }

        /** Output multiplier for one technique hit (1 = none). */
        default float outputMult(Player owner, VowInstance v, @Nullable MoveDef move, @Nullable LivingEntity target) { return 1f; }

        /** True if the owner is violating the vow right now (checked every 20 ticks). */
        default boolean violated(Player owner, VowInstance v) { return false; }
    }

    public static final Map<String, Def> ALL = new LinkedHashMap<>();

    static void add(Def d) {
        ALL.put(d.id(), d);
    }

    /** The day clock vows read (GameTests set their own so they never move the shared test level's time). */
    public static java.util.function.ToLongFunction<Player> DAY_TIME = p -> p.level().getDayTime();

    /** True between 06:00 and 18:00 of the in-game day (day time 0 = 06:00). */
    public static boolean daytime(Player p) {
        long t = Math.floorMod(DAY_TIME.applyAsLong(p), 24000L);
        return t < 12000L;
    }

    static {
        add(new Def() {
            public String id() { return "time_vow"; }

            public float outputMult(Player o, VowInstance v, MoveDef m, LivingEntity t) {
                return daytime(o) ? 1f : 1.30f;
            }

            public boolean violated(Player o, VowInstance v) {
                // a technique still running by day (a toggle kept on through dawn, or the clock moved by command)
                return daytime(o) && VowSystem.techniqueRunning(o);
            }
        });
        add(new Def() {
            public String id() { return "life_vow"; }

            public float outputMult(Player o, VowInstance v, MoveDef m, LivingEntity t) {
                if (o.getHealth() <= 8f) return 1.50f;
                if (o.getHealth() >= o.getMaxHealth()) return 0.80f;
                return 1f;
            }
        });
        add(new Def() {
            public String id() { return "restricted_range"; }

            public boolean needsParam() { return true; }

            public float outputMult(Player o, VowInstance v, MoveDef m, LivingEntity t) {
                if (m == null || !m.id().equals(v.param())) return 1f;
                if (t != null && t.distanceTo(o) > RESTRICT_RANGE) return 0f; // works only within 8 blocks
                return 1.40f;
            }
        });
        add(new Def() {
            public String id() { return "tool_vow"; }

            public boolean needsParam() { return true; }
        });
    }

    @Nullable
    public static Def def(String id) {
        return ALL.get(id);
    }

    public static List<String> ids() {
        return List.copyOf(ALL.keySet());
    }

    @Nullable
    public static VowInstance find(SorcererData d, String id) {
        for (VowInstance v : d.vows) if (v.id().equals(id)) return v;
        return null;
    }

    public static boolean has(Player p, String id) {
        return find(p.getData(ModAttachments.SORCERER), id) != null;
    }

    /** The product of every active vow's Output multiplier for this hit. */
    public static float mult(Player owner, @Nullable MoveDef move, @Nullable LivingEntity target) {
        SorcererData d = owner.getData(ModAttachments.SORCERER);
        if (d.vows.isEmpty()) return 1f;
        float m = 1f;
        for (VowInstance v : d.vows) {
            Def def = def(v.id());
            if (def != null) m *= def.outputMult(owner, v, move, target);
        }
        return m;
    }

    /** tool_vow: the bonus on hits with the vowed tool (+25%). */
    public static final float TOOL_VOW_MULT = 1.25f;

    /** The tool id a tool_vow names, or "" if none. */
    public static String vowedTool(Player p) {
        VowInstance v = find(p.getData(ModAttachments.SORCERER), "tool_vow");
        return v == null ? "" : v.param();
    }

    public static boolean holdsVowedTool(Player p) {
        String id = vowedTool(p);
        if (id.isEmpty()) return false;
        ItemStack s = p.getMainHandItem();
        var key = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(s.getItem());
        return key.getPath().equals(id);
    }
}
