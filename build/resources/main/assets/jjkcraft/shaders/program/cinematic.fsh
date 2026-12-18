#version 150

// Jujutsu Craft cinematic grade: one-hue keep over desaturation, radial blur, chromatic split,
// inverted impact frame with black outlines, vignette and white flash.
uniform sampler2D DiffuseSampler;

in vec2 texCoord;
in vec2 oneTexel;

uniform vec2 InSize;
uniform float Saturation;
uniform float KeepAmount;
uniform float KeepR;
uniform float KeepG;
uniform float KeepB;
uniform float Invert;
uniform float Chromatic;
uniform float RadialBlur;
uniform float Vignette;
uniform float Flash;

out vec4 fragColor;

const vec3 LUMA = vec3(0.299, 0.587, 0.114);

vec3 split(vec2 uv) {
    vec2 dir = uv - 0.5;
    vec2 off = dir * oneTexel * Chromatic * 18.0;
    return vec3(texture(DiffuseSampler, uv + off).r, texture(DiffuseSampler, uv).g, texture(DiffuseSampler, uv - off).b);
}

void main() {
    vec2 uv = texCoord;
    vec2 c = uv - 0.5;
    vec3 col = vec3(0.0);
    float wsum = 0.0;
    for (int i = 0; i < 10; i++) {
        float k = 1.0 - RadialBlur * 0.012 * float(i);
        float w = 1.0 - float(i) / 10.0;
        col += split(0.5 + c * k) * w;
        wsum += w;
    }
    col /= wsum;

    // desaturate everything except the kept hue
    float lum = dot(col, LUMA);
    vec3 keep = vec3(KeepR, KeepG, KeepB);
    vec3 chroma = col - vec3(lum);
    vec3 keepChroma = keep - vec3(dot(keep, LUMA));
    float sim = dot(normalize(chroma + 1e-4), normalize(keepChroma + 1e-4));
    float kept = KeepAmount * smoothstep(0.75, 0.95, sim) * smoothstep(0.04, 0.15, length(chroma));
    float sat = mix(Saturation, 1.0, kept);
    col = mix(vec3(lum), col, sat);

    if (Invert > 0.5) {
        // impact frame: invert and ink every edge in black
        float tl = dot(texture(DiffuseSampler, uv + vec2(-1.0, -1.0) * oneTexel).rgb, LUMA);
        float t  = dot(texture(DiffuseSampler, uv + vec2( 0.0, -1.0) * oneTexel).rgb, LUMA);
        float tr = dot(texture(DiffuseSampler, uv + vec2( 1.0, -1.0) * oneTexel).rgb, LUMA);
        float l  = dot(texture(DiffuseSampler, uv + vec2(-1.0,  0.0) * oneTexel).rgb, LUMA);
        float r  = dot(texture(DiffuseSampler, uv + vec2( 1.0,  0.0) * oneTexel).rgb, LUMA);
        float bl = dot(texture(DiffuseSampler, uv + vec2(-1.0,  1.0) * oneTexel).rgb, LUMA);
        float b  = dot(texture(DiffuseSampler, uv + vec2( 0.0,  1.0) * oneTexel).rgb, LUMA);
        float br = dot(texture(DiffuseSampler, uv + vec2( 1.0,  1.0) * oneTexel).rgb, LUMA);
        float gx = -tl - 2.0 * l - bl + tr + 2.0 * r + br;
        float gy = -tl - 2.0 * t - tr + bl + 2.0 * b + br;
        float edge = sqrt(gx * gx + gy * gy);
        col = vec3(1.0) - col;
        col = mix(col, vec3(0.0), smoothstep(0.12, 0.35, edge));
    }

    float v = smoothstep(0.35, 0.95, length(c) * 1.25);
    col *= 1.0 - Vignette * v;
    col = mix(col, vec3(1.0), Flash);
    fragColor = vec4(col, 1.0);
}
