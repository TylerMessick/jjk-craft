package com.tylermessick.jjkcraft.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.List;

/** data/jjkcraft/jjkcraft/curse/<id>.json (Build spec section 4). */
public record CurseDef(String id, int grade, float hp, float armor, float speed, List<Integer> group, Spawn spawn,
                       String ai, List<Attack> attacks, List<Drop> drops, String model) {

    public record Spawn(int neMin, int neMax, int weight, int lightMax, String biomes) {
        public static final Codec<Spawn> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("ne_min").forGetter(Spawn::neMin),
                Codec.INT.fieldOf("ne_max").forGetter(Spawn::neMax),
                Codec.INT.fieldOf("weight").forGetter(Spawn::weight),
                Codec.INT.fieldOf("light_max").forGetter(Spawn::lightMax),
                Codec.STRING.fieldOf("biomes").forGetter(Spawn::biomes)
        ).apply(i, Spawn::new));
    }

    public record Attack(String id, float damage, float reach, int cooldownT, String anim) {
        public static final Codec<Attack> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("id").forGetter(Attack::id),
                Codec.FLOAT.fieldOf("damage").forGetter(Attack::damage),
                Codec.FLOAT.fieldOf("reach").forGetter(Attack::reach),
                Codec.INT.fieldOf("cooldown_t").forGetter(Attack::cooldownT),
                Codec.STRING.fieldOf("anim").forGetter(Attack::anim)
        ).apply(i, Attack::new));
    }

    public record Drop(String item, float chance) {
        public static final Codec<Drop> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("item").forGetter(Drop::item),
                Codec.FLOAT.fieldOf("chance").forGetter(Drop::chance)
        ).apply(i, Drop::new));
    }

    public static final Codec<CurseDef> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("id").forGetter(CurseDef::id),
            Codec.INT.fieldOf("grade").forGetter(CurseDef::grade),
            Codec.FLOAT.fieldOf("hp").forGetter(CurseDef::hp),
            Codec.FLOAT.fieldOf("armor").forGetter(CurseDef::armor),
            Codec.FLOAT.fieldOf("speed").forGetter(CurseDef::speed),
            Codec.INT.listOf().fieldOf("group").forGetter(CurseDef::group),
            Spawn.CODEC.fieldOf("spawn").forGetter(CurseDef::spawn),
            Codec.STRING.fieldOf("ai").forGetter(CurseDef::ai),
            Attack.CODEC.listOf().fieldOf("attacks").forGetter(CurseDef::attacks),
            Drop.CODEC.listOf().optionalFieldOf("drops", List.of()).forGetter(CurseDef::drops),
            Codec.STRING.fieldOf("model").forGetter(CurseDef::model)
    ).apply(i, CurseDef::new));
}
