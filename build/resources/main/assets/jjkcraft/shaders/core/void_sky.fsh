#version 150

in vec3 dir;
uniform float Time;
uniform float Fade;
uniform float Rim;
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

// one layer of stars: one star at most per cell of a 3D grid laid over the direction, small next to the cell
vec3 starLayer(vec3 d, float scale, float density, float t, float sharp, float gain) {
    vec3 p = d * scale; vec3 c = floor(p); float h = h13(c);
    if (h > density) return vec3(0.0);
    vec3 sd = normalize((c + 0.2 + 0.6 * h33(c + 7.0)) / scale);
    float r = length(cross(d, sd)) * scale;
    float b = exp(-r * r * sharp);
    float tw = 0.65 + 0.35 * sin(t * (1.3 + h * 5.0) + h * 40.0);
    vec3 tint = mix(vec3(0.72, 0.86, 1.0), vec3(1.0, 0.93, 0.85), fract(h * 13.0));
    return tint * b * tw * (0.35 + fract(h * 71.0)) * gain;
}
// a spiral galaxy seen at a slant, turning slowly about its own axis
vec3 galaxy(vec3 d, vec3 c, vec3 up, float size, float tilt, float spin, float arms, vec3 colA, vec3 colB) {
    float cd = dot(d, c);
    if (cd < 0.2) return vec3(0.0);
    vec3 u = normalize(cross(c, up)); vec3 w = cross(u, c);
    vec2 q = vec2(dot(d, u), dot(d, w)) / size;
    q.y /= tilt;
    float r = length(q);
    if (r > 1.8) return vec3(0.0);
    float a = atan(q.y, q.x);
    float sp = a * arms - log(r + 0.03) * 3.4 + spin;
    float armv = pow(0.5 + 0.5 * cos(sp), 3.0);
    float dust = vnoise(vec3(q * 7.0, spin * 0.1));
    float disk = exp(-r * 2.4);
    float core = exp(-r * r * 30.0);
    return colA * disk * (0.18 + 1.2 * armv) * (0.55 + 0.7 * dust) + colB * core * 1.6;
}
// the void above: near-black blue with a slow nebula, three layers of stars and slowly turning galaxies
vec3 space(vec3 d, float t) {
    vec3 col = mix(vec3(0.004, 0.006, 0.02), vec3(0.015, 0.03, 0.09), pow(1.0 - abs(d.y), 3.0));
    float n = fbm(d * 2.1 + vec3(0.0, t * 0.012, t * 0.007));
    float m = fbm(d * 4.6 - vec3(t * 0.009, 0.0, 0.0) + n * 1.6);
    vec3 neb = mix(vec3(0.02, 0.05, 0.17), vec3(0.09, 0.22, 0.6), smoothstep(0.45, 0.78, n));
    neb += vec3(0.32, 0.16, 0.6) * smoothstep(0.55, 0.85, m) * 0.45;
    col += neb * smoothstep(0.38, 0.8, n) * 0.55;
    col += starLayer(d, 38.0, 0.16, t, 26.0, 1.5);
    col += starLayer(d, 85.0, 0.26, t * 1.3, 18.0, 0.9);
    col += starLayer(d, 190.0, 0.32, t * 0.7, 9.0, 0.45);
    float s = t * 0.045;
    col += galaxy(d, normalize(vec3(0.55, 0.42, -0.72)), vec3(0.0, 1.0, 0.0), 0.33, 0.42, s, 2.0, vec3(0.42, 0.66, 1.0), vec3(1.0, 0.97, 0.92));
    col += galaxy(d, normalize(vec3(-0.8, 0.25, 0.3)), vec3(0.3, 1.0, 0.0), 0.17, 0.75, -s * 1.4, 2.0, vec3(0.6, 0.5, 1.0), vec3(0.95, 0.9, 1.0));
    col += galaxy(d, normalize(vec3(0.1, 0.85, 0.5)), vec3(1.0, 0.0, 0.0), 0.22, 0.9, s * 0.8, 3.0, vec3(0.35, 0.75, 1.0), vec3(0.9, 1.0, 1.0)) * 0.8;
    col += galaxy(d, normalize(vec3(0.3, 0.12, 0.95)), vec3(0.0, 1.0, 0.2), 0.10, 0.35, s * 2.0, 2.0, vec3(0.66, 0.8, 1.0), vec3(1.0, 1.0, 1.0));
    col += galaxy(d, normalize(vec3(-0.35, 0.55, -0.75)), vec3(0.0, 1.0, 0.0), 0.12, 0.6, -s * 1.7, 2.0, vec3(0.5, 0.6, 1.0), vec3(1.0, 0.95, 1.0)) * 0.9;
    return col;
}
// the sky with its mirror: below the horizon the void reflected in a still floor, a white rim where they meet
vec3 voidSky(vec3 d, float t, float rim) {
    vec3 col;
    if (d.y >= 0.0) col = space(d, t);
    else col = space(vec3(d.x, -d.y, d.z), t) * 0.62 + vec3(0.006, 0.012, 0.035);
    float ay = abs(d.y);
    col += vec3(0.86, 0.94, 1.0) * (exp(-ay * 70.0) * 0.7 + exp(-ay * 10.0) * 0.16) * rim;
    return col;
}

void main() {
    vec3 d = normalize(dir);
    vec3 col = voidSky(d, Time, Rim) * Fade;
    FRAG = vec4(col, 1.0);
}
