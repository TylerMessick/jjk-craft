#version 150

in vec3 rel;
in float side;
uniform float Time;
uniform float Spread;
uniform float Radius;
uniform float Alpha;
uniform vec3 CamRel;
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

float hgt(vec2 p, float t) {
    float r1 = length(p - vec2(1.3, -0.7)), r2 = length(p + vec2(2.1, 1.6)), r3 = length(p - vec2(-0.4, 3.1));
    return 0.5 * sin(r1 * 2.3 - t * 2.6) / (1.0 + 0.18 * r1) + 0.35 * sin(r2 * 3.1 - t * 3.2) / (1.0 + 0.22 * r2)
         + 0.3 * sin(r3 * 1.7 - t * 1.9) / (1.0 + 0.15 * r3) + 0.6 * vnoise(vec3(p * 0.9, t * 0.35));
}
void main() {
    float d = length(rel.xz);
    float ang = atan(rel.z, rel.x);
    float edgeN = vnoise(vec3(rel.xz * 0.42, Time * 0.25)) * 2.0 + vnoise(vec3(rel.xz * 1.6, 3.0)) * 0.7;
    float fingers = pow(0.5 + 0.5 * sin(ang * 9.0 + vnoise(vec3(ang * 2.5, 1.0, 0.0)) * 5.0), 6.0) * 1.6;
    float front = Spread + edgeN - 1.3 + fingers * smoothstep(0.0, 3.0, Spread);
    if (d > front || d > Radius + 1.0) discard;
    float edge = smoothstep(front, front - 0.3, d);
    float t = Time;
    float e = 0.12;
    float h0 = hgt(rel.xz, t);
    vec3 n = normalize(vec3(-(hgt(rel.xz + vec2(e, 0.0), t) - h0) / e * 0.32, 1.0, -(hgt(rel.xz + vec2(0.0, e), t) - h0) / e * 0.32));
    vec3 v = normalize(rel - CamRel);
    vec3 r = reflect(v, n);
    float fr = 0.07 + 0.93 * pow(1.0 - max(dot(-v, n), 0.0), 4.0);
    vec3 env = mix(vec3(0.03, 0.025, 0.06), vec3(0.42, 0.38, 0.66), smoothstep(0.0, 0.9, r.y));
    vec3 ink = vec3(0.01, 0.008, 0.018);
    // depth: slow violet swirls under the surface
    ink += vec3(0.09, 0.05, 0.17) * smoothstep(0.45, 0.8, fbm(vec3(rel.xz * 0.35, t * 0.08)));
    vec3 col = mix(ink, env, clamp(fr * 1.6, 0.0, 0.85));
    // glints running along the ripple crests
    vec3 L = normalize(vec3(-v.x, 0.6, -v.z));
    col += vec3(0.82, 0.78, 1.0) * pow(max(dot(r, L), 0.0), 28.0) * 0.55;
    col += vec3(0.9, 0.88, 1.0) * pow(max(dot(r, normalize(vec3(0.35, 0.8, 0.45))), 0.0), 120.0) * 0.8;
    // a violet sheen where the shadow is still flowing out, at the edge of the spread
    col += vec3(0.37, 0.25, 0.66) * (1.0 - smoothstep(front - 0.05, front - 0.9, d)) * 0.5;
    float a = mix(0.55, 0.96, edge);
    if (side > 0.5) {
        // risers: ink pouring over the step, streaks running down
        float s = pow(fract(rel.y * 0.9 + Time * 0.7 + h12(floor(rel.xz * 3.0)) * 3.0), 6.0);
        col = ink + vec3(0.25, 0.2, 0.45) * s * 0.6;
        a = 0.9 * edge;
    }
    FRAG = vec4(col, a * Alpha);
}
