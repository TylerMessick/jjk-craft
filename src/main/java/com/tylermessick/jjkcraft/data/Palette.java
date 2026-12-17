package com.tylermessick.jjkcraft.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/** Technique palette {dark, mid, light, accent} as #RRGGBB strings (Pal.of(technique) in the Build spec). */
public record Palette(String dark, String mid, String light, String accent) {
    public static final Codec<Palette> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("dark").forGetter(Palette::dark),
            Codec.STRING.fieldOf("mid").forGetter(Palette::mid),
            Codec.STRING.fieldOf("light").forGetter(Palette::light),
            Codec.STRING.fieldOf("accent").forGetter(Palette::accent)
    ).apply(i, Palette::new));

    public int darkRgb() { return rgb(dark); }
    public int midRgb() { return rgb(mid); }
    public int lightRgb() { return rgb(light); }
    public int accentRgb() { return rgb(accent); }

    public static int rgb(String hex) {
        String h = hex.startsWith("#") ? hex.substring(1) : hex;
        try {
            return Integer.parseInt(h, 16) & 0xFFFFFF;
        } catch (NumberFormatException e) {
            return 0xFF00FF;
        }
    }
}
