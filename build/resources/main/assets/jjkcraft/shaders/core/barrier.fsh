#version 150

in vec3 obj;
in vec3 viewPos;
in vec3 viewN;
uniform float Time;
uniform float Close;
uniform float Crack;
uniform float Shatter;
uniform float Inner;
uniform float Alpha;
uniform vec3 Tint;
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

// distance to the nearest edge of a Voronoi tiling over (around, up) on the shell, and the hash of the cell
vec2 cells(vec2 p) {
    vec2 i = floor(p); vec2 f = fract(p);
    float d1 = 8.0; float d2 = 8.0; float id = 0.0;
    for (int y = -1; y <= 1; y++) for (int x = -1; x <= 1; x++) {
        vec2 g = vec2(float(x), float(y));
        vec2 o = vec2(h12(i + g), h12(i + g + 17.3));
        float dd = length(g + o - f);
        if (dd < d1) { d2 = d1; d1 = dd; id = h12(i + g + 5.1); } else if (dd < d2) { d2 = dd; }
    }
    return vec2(d2 - d1, id);
}
void main() {
    float y = obj.y;
    float around = atan(obj.z, obj.x);
    float n1 = vnoise(vec3(obj.xz * 5.0, Time * 0.35));
    float drip = pow(vnoise(vec3(around * 5.0, 0.0, Time * 0.1)), 3.0) * 0.22;
    float front = -0.12 + Close * 1.2 + (n1 - 0.5) * 0.09 + drip;
    if (y > front) discard;
    vec2 cp = vec2(around * 4.5, y * 7.0 + 3.0);
    cp += (vec2(vnoise(obj * 9.0), vnoise(obj * 9.0 + 4.1)) - 0.5) * 0.5;
    vec2 cv = cells(cp);
    float near = min(min(length(obj - normalize(vec3(0.55, 0.45, 0.7))), length(obj - normalize(vec3(-0.7, 0.35, 0.3)))),
                     length(obj - normalize(vec3(0.1, 0.8, -0.6))));
    float local = Crack * 2.2 - near * 1.3;
    if (cv.y < Shatter) discard;
    vec3 V = normalize(-viewPos);
    vec3 N = normalize(viewN);
    if (Inner > 0.5) N = -N;
    float fr = 1.0 - abs(dot(N, V));
    float swirl = fbm(obj * 3.2 + vec3(0.0, -Time * 0.16, Time * 0.03));
    vec3 col = vec3(0.01, 0.01, 0.016) + Tint * 0.12 * smoothstep(0.5, 0.88, swirl) + Tint * pow(fr, 3.0) * 0.5;
    float flow = pow(0.5 + 0.5 * sin(around * 38.0 + fbm(obj * 4.0 + vec3(0.0, Time * 0.2, 0.0)) * 9.0), 10.0);
    flow *= smoothstep(0.5, 0.85, vnoise(vec3(around * 7.0, y * 4.0 - Time * 0.5, 1.7)));
    col += vec3(0.55, 0.6, 0.78) * flow * (0.05 + 0.16 * fr);
    float nearFront = smoothstep(front - 0.1, front, y) * step(Close, 0.999);
    col += Tint * nearFront * 0.7;
    float crack = smoothstep(0.05, 0.0, cv.x) * step(cv.y, local);
    float glowC = smoothstep(0.18, 0.0, cv.x) * step(cv.y, local) * 0.3;
    col = mix(col, vec3(0.86, 0.95, 1.0), crack * 0.9);
    col += Tint * glowC;
    float a = mix(0.9, 0.99, fr);
    if (Inner > 0.5) a = 0.15 + 0.3 * pow(fr, 2.0) + crack * 0.6;
    a = max(a, crack);
    FRAG = vec4(col, a * Alpha);
}
