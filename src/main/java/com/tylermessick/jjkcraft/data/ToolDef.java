package com.tylermessick.jjkcraft.data;

import com.google.gson.JsonElement;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.util.ExtraCodecs;

import java.util.List;
import java.util.Map;

/** data/jjkcraft/jjkcraft/tool/<id>.json (Build spec section 4). */
public record ToolDef(String id, int grade, String weapon, float damage, float speed,
                      List<Map<String, JsonElement>> effects, boolean unique, String source) {
    public static final Codec<ToolDef> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("id").forGetter(ToolDef::id),
            Codec.INT.fieldOf("grade").forGetter(ToolDef::grade),
            Codec.STRING.fieldOf("weapon").forGetter(ToolDef::weapon),
            Codec.FLOAT.fieldOf("damage").forGetter(ToolDef::damage),
            Codec.FLOAT.fieldOf("speed").forGetter(ToolDef::speed),
            Codec.unboundedMap(Codec.STRING, ExtraCodecs.JSON).listOf().optionalFieldOf("effects", List.of()).forGetter(ToolDef::effects),
            Codec.BOOL.optionalFieldOf("unique", false).forGetter(ToolDef::unique),
            Codec.STRING.fieldOf("source").forGetter(ToolDef::source)
    ).apply(i, ToolDef::new));
}
