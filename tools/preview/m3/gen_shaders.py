#!/usr/bin/env python3
"""Domain shaders, written once here and emitted twice: as Minecraft core shaders (GLSL 150, assets/jjkcraft/shaders/core)
and as a WebGL 1 script for the three.js preview (embedded in tools/preview/m3.html), so the preview shows the same sky, ink,
barrier and overload screen as the game. Shared code sticks to what both dialects allow (float maths, constant loops).
Usage: python3 tools/preview/m3/gen_shaders.py"""
import json, os

HERE = os.path.dirname(__file__)
CORE = os.path.join(HERE, '..', '..', '..', 'src', 'main', 'resources', 'assets', 'jjkcraft', 'shaders', 'core')

LIB = r'''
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
'''

SPACE = r'''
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
'''

def core(name, vsh, fsh, attrs, uniforms):
    """uniforms: list of (name, type, values)."""
    u = [{"name": n, "type": t, "count": len(v), "values": v} for n, t, v in uniforms]
    j = {"vertex": f"jjkcraft:{name}", "fragment": f"jjkcraft:{name}", "samplers": [], "uniforms": u}
    if attrs: j["attributes"] = attrs
    open(os.path.join(CORE, name + '.json'), 'w').write(json.dumps(j, indent=2) + '\n')
    open(os.path.join(CORE, name + '.vsh'), 'w').write('#version 150\n\n' + vsh.strip() + '\n')
    open(os.path.join(CORE, name + '.fsh'), 'w').write('#version 150\n\n' + fsh.strip() + '\n')

MAT = [("ModelViewMat", "matrix4x4", [1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1]),
       ("ProjMat", "matrix4x4", [1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1])]

# ------------------------------------------------------------------ void_sky
SKY_MAIN = r'''
void main() {
    vec3 d = normalize(dir);
    vec3 col = voidSky(d, Time, Rim) * Fade;
    FRAG = vec4(col, 1.0);
}
'''
# ------------------------------------------------------------------ ink_floor
INK_MAIN = r'''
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
'''
# ------------------------------------------------------------------ barrier
BARRIER_MAIN = r'''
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
'''
# ------------------------------------------------------------------ info_flood (screen)
FLOOD_MAIN = r'''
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
'''

def mc_frag(decls, body):
    return decls + '\nout vec4 fragColor;\n#define FRAG fragColor\n' + LIB + body

# void_sky
core('void_sky', r'''
in vec3 Position;
uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
out vec3 dir;
void main() { dir = Position; gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0); }
''', mc_frag('in vec3 dir;\nuniform float Time;\nuniform float Fade;\nuniform float Rim;', SPACE + SKY_MAIN),
     ["Position"], MAT + [("Time", "float", [0.0]), ("Fade", "float", [1.0]), ("Rim", "float", [1.0])])
# ink_floor: Color.r = 1 on risers
core('ink_floor', r'''
in vec3 Position;
in vec4 Color;
uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform vec3 Origin;
out vec3 rel;
out float side;
void main() { rel = Position - Origin; side = Color.r; gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0); }
''', mc_frag('in vec3 rel;\nin float side;\nuniform float Time;\nuniform float Spread;\nuniform float Radius;\nuniform float Alpha;\nuniform vec3 CamRel;', INK_MAIN),
     ["Position", "Color"], MAT + [("Time", "float", [0.0]), ("Spread", "float", [0.0]), ("Radius", "float", [16.0]),
                                  ("Alpha", "float", [1.0]), ("CamRel", "float", [0.0, 2.0, 0.0]), ("Origin", "float", [0.0, 0.0, 0.0])])
# barrier: unit sphere in object space, scaled by the model-view
core('barrier', r'''
in vec3 Position;
uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
out vec3 obj;
out vec3 viewPos;
out vec3 viewN;
void main() {
    vec4 vp = ModelViewMat * vec4(Position, 1.0);
    obj = Position; viewPos = vp.xyz; viewN = mat3(ModelViewMat) * Position;
    gl_Position = ProjMat * vp;
}
''', mc_frag('in vec3 obj;\nin vec3 viewPos;\nin vec3 viewN;\nuniform float Time;\nuniform float Close;\nuniform float Crack;\nuniform float Shatter;\nuniform float Inner;\nuniform float Alpha;\nuniform vec3 Tint;', BARRIER_MAIN),
     ["Position"], MAT + [("Time", "float", [0.0]), ("Close", "float", [1.0]), ("Crack", "float", [0.0]), ("Shatter", "float", [0.0]),
                          ("Inner", "float", [0.0]), ("Alpha", "float", [1.0]), ("Tint", "float", [0.18, 0.42, 1.0])])
# info_flood: a full-screen quad given in clip space
core('info_flood', r'''
in vec3 Position;
uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
out vec2 scr;
void main() { scr = Position.xy * 0.5 + 0.5; gl_Position = ProjMat * ModelViewMat * vec4(Position.xy, 0.0, 1.0); }
''', mc_frag('in vec2 scr;\nuniform float Time;\nuniform float Strength;\nuniform float Reduced;\nuniform float Aspect;', FLOOD_MAIN),
     ["Position"], MAT + [("Time", "float", [0.0]), ("Strength", "float", [1.0]), ("Reduced", "float", [0.0]), ("Aspect", "float", [1.777])])

# ------------------------------------------------------------------ the preview copy (WebGL 1)
def web(decls, body):
    return 'precision highp float;\n' + decls.replace('in ', 'varying ') + '\n#define FRAG gl_FragColor\n' + LIB + body
js = {
    'sky': web('in vec3 dir;\nuniform float Time;\nuniform float Fade;\nuniform float Rim;', SPACE + SKY_MAIN),
    'ink': web('in vec3 rel;\nin float side;\nuniform float Time;\nuniform float Spread;\nuniform float Radius;\nuniform float Alpha;\nuniform vec3 CamRel;', INK_MAIN),
    'barrier': web('in vec3 obj;\nin vec3 viewPos;\nin vec3 viewN;\nuniform float Time;\nuniform float Close;\nuniform float Crack;\nuniform float Shatter;\nuniform float Inner;\nuniform float Alpha;\nuniform vec3 Tint;', BARRIER_MAIN),
    'flood': web('in vec2 scr;\nuniform float Time;\nuniform float Strength;\nuniform float Reduced;\nuniform float Aspect;', FLOOD_MAIN),
}
print('wrote core shaders void_sky, ink_floor, barrier, info_flood')

# ------------------------------------------------------------------ embed into the preview page (between /*<gen>*/ markers)
page = os.path.join(HERE, '..', 'm3.html')
if os.path.exists(page):
    cin = os.path.join(HERE, '..', '..', '..', 'src', 'main', 'resources', 'assets', 'jjkcraft', 'cinematics')
    cj = {n: json.load(open(os.path.join(cin, n + '.json'))) for n in ('domain_unlimited_void', 'domain_chimera_shadow_garden')}
    gen = ('/*<gen>*/\n// generated by m3/gen_shaders.py: the game\'s shaders (WebGL 1 copies) and the cinematic files\nwindow.DOMAIN_FS = '
           + json.dumps(js) + ';\nwindow.CINE_JSON = ' + json.dumps(cj) + ';\n/*</gen>*/')
    s = open(page).read()
    a, b = s.index('/*<gen>*/'), s.index('/*</gen>*/') + len('/*</gen>*/')
    open(page, 'w').write(s[:a] + gen + s[b:])
    import shutil
    tdir = os.path.join(HERE, '..', '..', '..', 'src', 'main', 'resources', 'assets', 'jjkcraft', 'textures', 'title')
    for n in ('domain_unlimited_void', 'domain_chimera_shadow_garden'):
        shutil.copy(os.path.join(tdir, n + '.png'), os.path.join(HERE, n + '.png'))
    print('embedded shaders and cinematics into m3.html')
