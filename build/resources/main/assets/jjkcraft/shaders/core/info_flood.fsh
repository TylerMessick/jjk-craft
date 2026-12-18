#version 150

in vec2 scr;
uniform float Time;
uniform float Strength;
uniform float Reduced;
uniform float Aspect;
out vec4 fragColor;
#define FRAG fragColor

float h11(float p) { p = fract(p * 0.1031); p *= p + 33.33; p *= p + p; return fract(p); }
float h12(vec2 p) { vec3 q = fract(vec3(p.xyx) * 0.1031); q += dot(q, q.yzx + 33.33); return fract((q.x + q.y) * q.z); }
float h13(vec3 p) { p = fract(p * 0.1031); p += dot(p, p.zyx + 31.32); return fract((p.x + p.y) * p.z); }
vec3 h33(vec3 p) { p = fract(p * vec3(0.1031, 0.1030, 0.0973)); p += dot(p, p.yxz + 33.33); return fract((p.xxy + p.yxx) * p.zyx); }
float vnoise(vec3 p) {
    vec3 i = floor(p); vec3 f = fract(p); f = f * f * (3.0 - 2.0 * f);
    return mix(mix(mix(h13(i), h13(i + vec3(1.0, 0.0, 0.0)), f.x), mix(h13(i + vec3(0.0, 1.0, 0.0)), h13(i + vec3(1.0, 1.0, 0.0)), f.x), f.y),
               mix(mix(h13(i + vec3(0.0, 0.0, 1.0)), h13(i + vec3(1.0, 0.0, 1.0)), f.x), mix(h13(i + vec3(0.0, 1.0, 1.0)), h13(i + vec3(1.0, 1.0, 1.0)), f.x), f.y), f.z);
}
float fbm(vec3 p) { float a = 0.5; float s = 0.0; for (int i = 0; i < 4; i++) { s += a * vnoise(p); p = p * 2.03 + vec3(1.7, 9.2, 3.1); a *= 0.5; } return s; }

void main() {
    vec2 uv = scr;
    vec2 p = (uv - 0.5) * vec2(Aspect, 1.0);
    float t = Time * mix(1.0, 0.45, Reduced);
    float r = length(p);
    float a = atan(p.y, p.x) / 6.28318 + 0.5;
    // streaks of light rushing in from the edges toward the centre, in thin angular lanes
    float lanes = 220.0;
    float lane = floor(a * lanes);
    float lh = h11(lane);
    float lf = abs(fract(a * lanes) - 0.5) * 2.0;
    float z = 1.0 - fract(lh * 7.31 + t * (0.6 + lh * 1.6));
    float seg = smoothstep(0.0, 0.05, r - z * 1.1) * smoothstep(0.18 + lh * 0.35, 0.0, r - z * 1.1);
    float streak = seg * (1.0 - smoothstep(0.0, 0.7, lf)) * step(0.35, lh);
    // columns of data scrolling down at their own speeds
    vec2 g = uv * vec2(96.0 * Aspect, 54.0);
    vec2 gi = floor(g); vec2 gf = fract(g);
    float ch = h11(gi.x * 1.37);
    float row = gi.y + floor(t * (8.0 + ch * 26.0));
    float cell = h12(vec2(gi.x, row));
    float bars = step(0.5, h12(vec2(floor(gf.x * 3.0), floor(gf.y * 5.0)) + cell * 31.0));
    float inside = step(0.12, gf.x) * step(gf.x, 0.88) * step(0.1, gf.y) * step(gf.y, 0.9);
    float glyph = step(0.74, cell) * bars * inside * step(0.4, ch);
    // fragments of sights flashing past: blocks of colour that change every few frames
    vec2 bi = floor(uv * vec2(16.0 * Aspect, 9.0));
    float bt = floor(t * mix(9.0, 2.0, Reduced));
    float bh = h12(bi + bt * 13.1);
    vec3 hue = mix(0.5 + 0.5 * cos(6.28318 * (bh * 3.0 + vec3(0.0, 0.33, 0.67))), vec3(0.55, 0.8, 1.0), 0.55);
    float frag = step(0.94, bh) * (1.0 - Reduced * 0.7);
    float centre = exp(-r * 2.6);
    float pulse = 0.5 + 0.5 * sin(t * 6.28318 * 0.5);
    vec3 col = vec3(0.04, 0.1, 0.28) * 0.9;
    col += vec3(0.75, 0.9, 1.0) * streak * 1.3;
    col += vec3(0.45, 0.85, 1.0) * glyph * 0.8;
    col += hue * frag * 0.28;
    col += vec3(0.85, 0.95, 1.0) * centre * (0.35 + 0.15 * pulse);
    col = min(col, vec3(0.9));
    float alpha = 0.42 + 0.3 * streak + 0.25 * glyph + 0.16 * frag + 0.3 * centre;
    alpha = min(alpha, 0.8) * Strength;
    FRAG = vec4(col, alpha);
}
