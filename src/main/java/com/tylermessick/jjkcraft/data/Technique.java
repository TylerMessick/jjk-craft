package com.tylermessick.jjkcraft.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/** data/jjkcraft/jjkcraft/technique/<id>.json (Build spec section 4). Slot keys: z x c v b, plus <key>_hold variants. */
public record Technique(String id, String rarity, int rollWeight, Palette palette, Map<String, String> slots,
                        Optional<String> domain, List<String> passives, int simpleDomainGrade) {
    public static final Codec<Technique> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("id").forGetter(Technique::id),
            Codec.STRING.fieldOf("rarity").forGetter(Technique::rarity),
            Codec.INT.fieldOf("roll_weight").forGetter(Technique::rollWeight),
            Palette.CODEC.fieldOf("palette").forGetter(Technique::palette),
            Codec.unboundedMap(Codec.STRING, Codec.STRING).fieldOf("slots").forGetter(Technique::slots),
            Codec.STRING.optionalFieldOf("domain").forGetter(Technique::domain),
            Codec.STRING.listOf().optionalFieldOf("passives", List.of()).forGetter(Technique::passives),
            Codec.INT.optionalFieldOf("simple_domain_grade", 1).forGetter(Technique::simpleDomainGrade)
    ).apply(i, Technique::new));

    public String langKey() {
        return "technique.jjkcraft." + id;
    }
}
