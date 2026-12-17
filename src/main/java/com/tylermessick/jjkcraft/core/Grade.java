package com.tylermessick.jjkcraft.core;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/** One row of data/jjkcraft/jjkcraft/grades.json. */
public record Grade(String id, float maxCe, float output, float control, float regen, float bonusHp, long xpNext, String exam) {
    public static final Codec<Grade> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("id").forGetter(Grade::id),
            Codec.FLOAT.fieldOf("max_ce").forGetter(Grade::maxCe),
            Codec.FLOAT.fieldOf("output").forGetter(Grade::output),
            Codec.FLOAT.fieldOf("control").forGetter(Grade::control),
            Codec.FLOAT.fieldOf("regen").forGetter(Grade::regen),
            Codec.FLOAT.fieldOf("bonus_hp").forGetter(Grade::bonusHp),
            Codec.LONG.fieldOf("xp_next").forGetter(Grade::xpNext),
            Codec.STRING.fieldOf("exam").forGetter(Grade::exam)
    ).apply(i, Grade::new));

    static final Grade EMPTY = new Grade("missing", 0, 1, 0, 0, 0, 0, "none");
}
