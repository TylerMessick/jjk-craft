package com.tylermessick.jjkcraft.data;

import com.google.gson.JsonElement;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.util.ExtraCodecs;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/** data/jjkcraft/jjkcraft/domain/<id>.json (Build spec section 4). */
public record DomainDef(String id, String technique, String type, float ce, int baseRefinement, BarrierHp barrierHp,
                        String interior, SureHit sureHit, List<String> rules, Optional<String> cinematic, String handSign) {

    public record BarrierHp(float inside, float outside) {
        public static final Codec<BarrierHp> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.FLOAT.fieldOf("inside").forGetter(BarrierHp::inside),
                Codec.FLOAT.fieldOf("outside").forGetter(BarrierHp::outside)
        ).apply(i, BarrierHp::new));
    }

    public record SureHit(String executor, int intervalT, Map<String, JsonElement> params) {
        public static final Codec<SureHit> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("executor").forGetter(SureHit::executor),
                Codec.INT.fieldOf("interval_t").forGetter(SureHit::intervalT),
                Codec.unboundedMap(Codec.STRING, ExtraCodecs.JSON).optionalFieldOf("params", Map.of()).forGetter(SureHit::params)
        ).apply(i, SureHit::new));
    }

    public static final Codec<DomainDef> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("id").forGetter(DomainDef::id),
            Codec.STRING.fieldOf("technique").forGetter(DomainDef::technique),
            Codec.STRING.fieldOf("type").forGetter(DomainDef::type),
            Codec.FLOAT.fieldOf("ce").forGetter(DomainDef::ce),
            Codec.INT.fieldOf("base_refinement").forGetter(DomainDef::baseRefinement),
            BarrierHp.CODEC.fieldOf("barrier_hp").forGetter(DomainDef::barrierHp),
            Codec.STRING.fieldOf("interior").forGetter(DomainDef::interior),
            SureHit.CODEC.fieldOf("sure_hit").forGetter(DomainDef::sureHit),
            Codec.STRING.listOf().optionalFieldOf("rules", List.of()).forGetter(DomainDef::rules),
            Codec.STRING.optionalFieldOf("cinematic").forGetter(DomainDef::cinematic),
            Codec.STRING.fieldOf("hand_sign").forGetter(DomainDef::handSign)
    ).apply(i, DomainDef::new));
}
