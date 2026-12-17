package com.tylermessick.jjkcraft.data;

import com.google.gson.JsonElement;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.util.ExtraCodecs;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/** data/jjkcraft/jjkcraft/move/<id>.json (Build spec section 4). */
public record MoveDef(String id, String technique, String slot, Unlock unlock, String input, int chargeT,
                      Cost cost, int cooldownT, String executor, Map<String, JsonElement> params, List<String> tags,
                      Anim anim, Optional<String> cinematic, String vfx, Sounds sounds, Pvp pvp) {

    public record Unlock(int grade, int fingers) {
        public static final Codec<Unlock> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.optionalFieldOf("grade", 0).forGetter(Unlock::grade),
                Codec.INT.optionalFieldOf("fingers", 0).forGetter(Unlock::fingers)
        ).apply(i, Unlock::new));
    }

    /** ce (one-off), ce_per_s (toggles/holds), hp_cost (Blood Manipulation). Flat fields in the JSON. */
    public record Cost(float ce, float cePerS, float hpCost) {
        public static final MapCodec<Cost> MAP_CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                Codec.FLOAT.optionalFieldOf("ce", 0f).forGetter(Cost::ce),
                Codec.FLOAT.optionalFieldOf("ce_per_s", 0f).forGetter(Cost::cePerS),
                Codec.FLOAT.optionalFieldOf("hp_cost", 0f).forGetter(Cost::hpCost)
        ).apply(i, Cost::new));
    }

    public record Anim(String cast, Optional<String> handSign) {
        public static final Codec<Anim> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("cast").forGetter(Anim::cast),
                Codec.STRING.optionalFieldOf("hand_sign").forGetter(Anim::handSign)
        ).apply(i, Anim::new));
    }

    public record Sounds(String cast, String travel, String impact, String voice) {
        public static final Codec<Sounds> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("cast").forGetter(Sounds::cast),
                Codec.STRING.fieldOf("travel").forGetter(Sounds::travel),
                Codec.STRING.fieldOf("impact").forGetter(Sounds::impact),
                Codec.STRING.fieldOf("voice").forGetter(Sounds::voice)
        ).apply(i, Sounds::new));
    }

    public record Pvp(float damageMult) {
        public static final Codec<Pvp> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.FLOAT.optionalFieldOf("damage_mult", 0.6f).forGetter(Pvp::damageMult)
        ).apply(i, Pvp::new));
        static final Pvp DEFAULT = new Pvp(0.6f);
    }

    public static final Codec<MoveDef> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("id").forGetter(MoveDef::id),
            Codec.STRING.fieldOf("technique").forGetter(MoveDef::technique),
            Codec.STRING.fieldOf("slot").forGetter(MoveDef::slot),
            Unlock.CODEC.fieldOf("unlock").forGetter(MoveDef::unlock),
            Codec.STRING.fieldOf("input").forGetter(MoveDef::input),
            Codec.INT.optionalFieldOf("charge_t", 0).forGetter(MoveDef::chargeT),
            Cost.MAP_CODEC.forGetter(MoveDef::cost),
            Codec.INT.fieldOf("cooldown_t").forGetter(MoveDef::cooldownT),
            Codec.STRING.fieldOf("executor").forGetter(MoveDef::executor),
            Codec.unboundedMap(Codec.STRING, ExtraCodecs.JSON).optionalFieldOf("params", Map.of()).forGetter(MoveDef::params),
            Codec.STRING.listOf().optionalFieldOf("tags", List.of()).forGetter(MoveDef::tags),
            Anim.CODEC.fieldOf("anim").forGetter(MoveDef::anim),
            Codec.STRING.optionalFieldOf("cinematic").forGetter(MoveDef::cinematic),
            Codec.STRING.fieldOf("vfx").forGetter(MoveDef::vfx),
            Sounds.CODEC.fieldOf("sounds").forGetter(MoveDef::sounds),
            Pvp.CODEC.optionalFieldOf("pvp", Pvp.DEFAULT).forGetter(MoveDef::pvp)
    ).apply(i, MoveDef::new));
}
