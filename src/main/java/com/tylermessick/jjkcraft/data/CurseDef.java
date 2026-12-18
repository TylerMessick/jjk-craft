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

    /**
     * One attack. Optional {@code contact_t} is the tick of the anim where the hit lands (default 8) and
     * {@code recovery_t} the ticks after contact before the curse moves again (default 8): set both to match the clip.
     */
    public record Attack(String id, float damage, float reach, int cooldownT, String anim, int contactT, int recoveryT) {
        public static final int DEFAULT_CONTACT_T = 8, DEFAULT_RECOVERY_T = 8;

        public Attack(String id, float damage, float reach, int cooldownT, String anim) {
            this(id, damage, reach, cooldownT, anim, DEFAULT_CONTACT_T, DEFAULT_RECOVERY_T);
        }

        public static final Codec<Attack> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("id").forGetter(Attack::id),
                Codec.FLOAT.fieldOf("damage").forGetter(Attack::damage),
                Codec.FLOAT.fieldOf("reach").forGetter(Attack::reach),
                Codec.INT.fieldOf("cooldown_t").forGetter(Attack::cooldownT),
                Codec.STRING.fieldOf("anim").forGetter(Attack::anim),
                Codec.INT.optionalFieldOf("contact_t", DEFAULT_CONTACT_T).forGetter(Attack::contactT),
                Codec.INT.optionalFieldOf("recovery_t", DEFAULT_RECOVERY_T).forGetter(Attack::recoveryT)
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
