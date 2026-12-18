#!/usr/bin/env python3
"""Grade 4 and Grade 3 curses for Jujutsu Craft: GeckoLib geo + animations + pixel-art textures with glowmasks.

Twelve original curses, each grown out of a fear: Fly Head (flies on rot), Crawling Mouth (something in the grass at
your ankles), Grass Lurker (the field at night), Jar Head (what is kept in the cellar), Lamp Moth (the streetlight),
Drain Eye (being watched from the gutter), Roppongi Lump (crowds), Hospital Hand (the ward at night), Stair Crawler
(something on the stairs), Bus Stop Mother (the figure who is still there when you look back), Mirror Twin (your own
reflection) and School Bell (the bell you dread). Every model, texture and animation is drawn new by this script
(procedural cubes painted per texel from 3D position); none copies any creature from the show or anywhere else.

Writes (relative to src/main/resources/assets/jjkcraft):
  geo/entity/curse/<id>.geo.json, animations/entity/curse/<id>.animation.json,
  textures/entity/curse/<id>.png + <id>_glowmask.png
Budgets (Design tab): Grade 4 = small curse, 64x64 texture, at most 40 cubes; Grade 3 = large, 128x128, at most 120.
Clips per curse: spawn, idle, walk, run, each attack, death (held), face (loop) and any special states the behaviour
plays on the action controller (hide, climb, submerge...). Contact frames sit at the tick the behaviour deals damage
(CursesLow.java names them per attack). Conventions as tools/art/gen_shikigami.py: pixels, ground y = 0, faces -z,
+x is the creature's left.

Usage: python3 tools/art/gen_curses_low.py [assets_dir]      (ONLY=fly_head,... to build some)
"""
import json, math, os, sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import gen_shikigami as G  # noqa: E402  (shared model, packing, painting and animation baking)
from gen_shikigami import Model, Pose, track, S, C, decay, hexc, mix, ramp, vnoise, hash3, clamp  # noqa: E402

ASSETS = G.ASSETS


def out(*p):
    f = os.path.join(ASSETS, *p)
    os.makedirs(os.path.dirname(f), exist_ok=True)
    return f


def write_curse(model, shader, anims, budget):
    n = len(model.cubes())
    assert n <= budget, f'{model.id}: {n} cubes over the budget of {budget}'
    for need in ('spawn', 'idle', 'walk', 'run', 'death', 'face'):
        assert need in anims, f'{model.id}: missing clip {need}'
    model.pack()
    with open(out('geo', 'entity', 'curse', model.id + '.geo.json'), 'w') as f:
        json.dump(model.geo_json(), f, indent=1)
    tex, glow = model.paint(shader)
    tex.save(out('textures', 'entity', 'curse', model.id + '.png'))
    glow.save(out('textures', 'entity', 'curse', model.id + '_glowmask.png'))
    names = [b.name for b in model.bones]
    data = {'format_version': '1.8.0', 'animations': {}}
    for an, spec in anims.items():
        fn, length, loop = spec[:3]
        step = spec[3] if len(spec) > 3 else 0.05
        data['animations'][an] = G.bake_anim(fn, length, loop, names, step=step)
    with open(out('animations', 'entity', 'curse', model.id + '.animation.json'), 'w') as f:
        json.dump(data, f, indent=1)
    print(f'{model.id}: {n} cubes, {len(model.bones)} bones, uv {model.tw}x{model.uv_height}/{model.th}, clips {list(anims)}')


# ====================================================================== shading helpers
LIGHT = {'top': 0.16, 'bottom': -0.3, 'front': 0.0, 'back': -0.07, 'left': -0.03, 'right': -0.03}


def vn(c, seed, sc=0.3):
    x, y, z = c.P
    return vnoise(x * sc, y * sc, z * sc, seed) * 0.65 + vnoise(x * sc * 2.3 + 5, y * sc * 2.3, z * sc * 2.3, seed + 1) * 0.35


def ridge(c, seed, sc=0.25):
    x, y, z = c.P
    return abs(vnoise(x * sc, y * sc, z * sc, seed) - 0.5)


def val(c, seed, sc=0.3, amp=0.55, base=0.52, grad=0.28):
    v = base + LIGHT[c.face] + (vn(c, seed, sc) - 0.5) * amp
    if c.side:
        v += (c.v() - 0.5) * grad
    return v


def skin(c, pal, seed, sc=0.3, amp=0.55, base=0.52, dither=0.45, grad=0.28):
    return ramp(pal, val(c, seed, sc, amp, base, grad), c.i, c.j, dither)


def fc(c):
    """Texel position on its face, -1..1 across (u, left to right as seen) and down (v)."""
    return (c.i + 0.5) / c.fw * 2 - 1, (c.j + 0.5) / c.fh * 2 - 1


def glow(col, a):
    return (col[0], col[1], col[2], a)


def eye(c, iris, lid, pupil='round', face='front', sclera=None, a=235, ring=None):
    """An eye painted on one face of its cube: dark pupil, glowing iris, optional pale sclera; other faces are lid."""
    if c.face != face:
        return lid, None
    u, v = fc(c)
    if c.fw * c.fh <= 2:
        return iris, glow(iris, a)
    r = math.hypot(u, v)
    if pupil == 'slit' and abs(u) < 0.34 and abs(v) < 0.8 and c.fw >= 3:
        return hexc('#07040a'), None
    if pupil == 'round' and r < 0.38 and c.fw >= 3:
        return hexc('#07040a'), glow(iris, 60)
    if pupil == 'dot' and c.fw >= 3 and c.i == c.fw // 2 and c.j == c.fh // 2:
        return hexc('#07040a'), None
    if sclera is not None and r > 0.86:
        return sclera, glow(sclera, 70)
    col = ring if ring is not None and r > 0.6 else iris
    return col, glow(col, a)


def mouth(c, lip, gum, tooth, throat_glow, face='front', rows=1):
    """A lipped mouth on one face: lip rim, dark gullet glowing faintly, a row of teeth along the top (and bottom)."""
    if c.face != face:
        return lip, None
    if c.rim() and (c.j == 0 or c.j == c.fh - 1 or c.i == 0 or c.i == c.fw - 1):
        return lip, None
    jj = c.j - 1
    if (jj == 0 or (rows == 2 and c.j == c.fh - 2)) and (c.i % 2 == 1 or c.fw <= 3):
        return tooth, glow(tooth, 90)
    return gum, glow(throat_glow, 110)


def veinmask(c, seed, sc=0.22, w=0.03):
    return ridge(c, seed, sc) < w


CE = [hexc('#1B1F3B'), hexc('#3A5BFF'), hexc('#9DB4FF')]  # base cursed energy (Design tab palettes)
BLACK = hexc('#07040a')
CLEAR = (0, 0, 0, 0)


# ====================================================================== 1. Fly Head (Grade 4)
# A bloated, stubbled human head that hums along on fly wings with a cluster of compound eyes and fingers for legs.
FY = 5  # hover offset: the head hangs in the middle of its 0.6-block box


def build_fly_head():
    m = Model('fly_head', 64, 64)
    m.bone('body', 'root', (0, FY + 5, 0))
    m.box('body', (-4, FY + 1, -4), (8, 7, 8), 'skin')                    # head
    m.box('body', (0.5, FY + 7, -3), (4, 3, 5), 'skin')                    # swollen crown, creature's left
    m.box('body', (-5, FY + 2, -2.5), (2, 4, 4), 'skin')                   # right cheek tumour
    m.box('body', (-3, FY + 3, 3.5), (5, 4, 2), 'skin')                    # back of the skull
    m.box('body', (-1.5, FY + 3.5, -5.5), (2, 2, 1.5), 'skin')              # crooked nose
    m.box('body', (-4.2, FY + 7, -4.4), (5, 1, 1), 'skin')                 # heavy brow over the right eye
    m.box('body', (3.6, FY + 3, -0.5), (1, 3, 2), 'ear')                   # one ear, left
    m.box('body', (0.5, FY + 4, -5), (3, 3, 1), 'ceye', tag={'big': 1})   # big compound eye (left)
    m.box('body', (-3, FY + 5, -4.6), (2, 2, 1), 'ceye')                   # small one (right)
    m.box('body', (-1, FY + 7, -4.5), (1, 1, 1), 'ceye')                   # third, on the brow
    m.box('body', (4.4, FY + 8, -1.5), (1, 2, 2), 'ceye', tag={'face': 'left'})
    m.box('body', (-3, FY + 1.5, -4.6), (6, 2, 1), 'mouth')                # lipless mouth with teeth
    m.bone('jaw', 'body', (0, FY + 2, -3))
    m.box('jaw', (-3, FY + 0, -5), (6, 2, 3), 'lip')                       # hanging lower lip
    m.bone('prob', 'jaw', (0, FY + 1, -4.5))
    m.box('prob', (-0.5, FY - 3, -5), (1, 4, 1), 'prob')                   # proboscis tongue
    m.box('prob', (-1, FY - 4, -5.5), (2, 1, 2), 'probtip')
    for nm, piv, org, size, rot in (('wing_l', (2, FY + 8, 1), (2, FY + 8, -0.5), (10, 0, 6), (0, -30, 24)),
                                    ('wing_r', (-2, FY + 8, 1), (-10, FY + 8, 0), (8, 0, 5), (0, 34, -20))):
        m.bone(nm, 'body', piv, rot=rot)
        m.box(nm, org, size, 'wing', tag={'side': 1 if nm == 'wing_l' else -1})
    for k, (x, z, ln) in enumerate(((-2, -1, 5), (1.5, 0.5, 4), (0, 2.5, 6))):
        b = 'leg_%d' % (k + 1)
        m.bone(b, 'body', (x, FY + 1.5, z))
        m.box(b, (x - 0.5, FY + 1.5 - ln, z - 0.5), (1, ln, 1), 'finger')
        m.box(b, (x - 0.5, FY + 0.5 - ln, z - 1.2), (1, 1, 1.5), 'nail')
    return m


def fly_head_shader():
    SK = [hexc('#2a2420'), hexc('#4a4038'), hexc('#6e6250'), hexc('#8e8468'), hexc('#aaa280'), hexc('#c4bc98')]
    BR = [hexc('#2a1a2c'), hexc('#45284a'), hexc('#5e3a5c')]
    RED = hexc('#ff6a2a')

    def shade(c):
        mat, f = c.mat, c.face
        if mat == 'ceye':
            face = (c.cube.tag or {}).get('face', 'front')
            if f != face:
                return ramp(SK, 0.35, c.i, c.j), None
            # faceted compound eye: a hex-ish checker of lit and dim facets
            facet = (c.i + (c.j % 2)) % 2 == 0
            col = hexc('#ffb04a') if facet else RED
            if c.fw >= 3 and c.i == 1 and c.j == 1:
                col = hexc('#ffe7a8')
            return col, glow(col, 240 if facet else 200)
        if mat == 'mouth':
            if f != 'front':
                return ramp(SK, 0.3, c.i, c.j), None
            if c.j == 0 and c.i % 2 == 0:
                return hexc('#d8cdb0'), glow(hexc('#d8cdb0'), 60)
            return hexc('#1a0c10'), glow(hexc('#a0203a'), 120)
        if mat == 'lip':
            if f == 'top' and 0 < c.i < c.fw - 1 and c.j > 0:
                return hexc('#4a1622'), glow(hexc('#a0203a'), 70)
            return skin(c, [hexc('#3a1b22'), hexc('#5a2a30'), hexc('#7a3f40'), hexc('#94574f')], 7), None
        if mat in ('prob', 'probtip'):
            v = 0.55 + LIGHT[f]
            col = ramp([hexc('#2a0e18'), hexc('#5c1d30'), hexc('#8c3a4a'), hexc('#b8606a')], v, c.i, c.j)
            return col, (glow(hexc('#ff6a6a'), 90) if mat == 'probtip' else None)
        if mat == 'wing':
            # veined membrane, torn at the trailing edge; veins carry a faint cursed-energy glow
            u = (c.i + 0.5) / c.fw
            w = (c.j + 0.5) / c.fh
            side = c.cube.tag['side']
            x, y, z = c.P
            tear = hash3(int(x * 1.3), int(z * 1.3), 3, 41) > 0.72 and w > 0.55
            if tear or (w > 0.9 and c.i % 3 == 0):
                return CLEAR, None
            vein = c.i % 3 == 0 or c.j == 0 or abs(w - u * 0.7) < 0.08
            if vein:
                return hexc('#1e1a22'), (glow(CE[1], 40) if abs(w - u * 0.7) < 0.08 else None)
            return mix(hexc('#56545c'), hexc('#8e8a98'), vn(c, 9, 0.5) * (1 - w * 0.5)), None
        if mat == 'finger':
            return skin(c, SK[1:], 5, 0.5, 0.3, 0.6), None
        if mat == 'nail':
            return ramp([hexc('#6e6150'), hexc('#a8987a'), hexc('#cfc1a0')], 0.5 + LIGHT[f], c.i, c.j), None
        # skin: stubbled, bruised, with faint violet cursed-energy veins
        x, y, z = c.P
        col = skin(c, SK, 3)
        if vn(c, 21, 0.2) > 0.66 and f != 'bottom':
            col = ramp(BR, val(c, 4), c.i, c.j, 0.4)
        if f in ('top', 'back') and hash3(int(x * 2), int(y * 2), int(z * 2), 8) > 0.93:
            col = SK[1]  # stubble
        if mat == 'ear' and f == 'left' and 0 < c.i < c.fw - 1 and 0 < c.j < c.fh - 1:
            col = hexc('#3a1a1e')
        if veinmask(c, 30, 0.3, 0.025) and f != 'bottom':
            return mix(col, CE[1], 0.35), glow(CE[1], 80)
        return col, None
    return shade


def fly_head_anims():
    A = {}
    # wings buzz: alternate keys every 0.025 s (the clip is baked at 40 keys a second)
    def buzz(p, t, amp=1.0):
        ph = 1 if int(round(t / 0.025)) % 2 == 0 else -1
        p.rot('wing_l', 0, 0, 34 * ph * amp)
        p.rot('wing_r', 0, 0, -34 * ph * amp)

    def legs(p, t, k=1.0):
        for i in range(3):
            p.rot('leg_%d' % (i + 1), 12 * k * S(t, 1.1, i * 0.3), 0, 10 * k * S(t, 1.4, i * 0.21))

    def idle(t):
        p = Pose()
        buzz(p, t)
        p.pos('body', 0, 1.2 * S(t, 1.6), 0)
        p.rot('body', 4 * S(t, 1.6, 0.2), 6 * S(t, 3.2), 3 * S(t, 2.4))
        p.rot('jaw', 6 + 6 * S(t, 0.8))
        p.rot('prob', 8 * S(t, 1.2))
        legs(p, t)
        return p
    A['idle'] = (idle, 3.2, True, 0.025)

    def fly(t, fast):
        p = Pose()
        buzz(p, t, 1.15 if fast else 1.0)
        p.rot('body', 14 if fast else 8, 0, 4 * S(t, 0.8))
        p.pos('body', 0, 0.8 * S(t, 0.4), 0)
        legs(p, t, 1.6)
        for i in range(3):
            p.rot('leg_%d' % (i + 1), 25 if fast else 15)
        p.rot('jaw', 4)
        return p
    A['walk'] = (lambda t: fly(t, False), 0.8, True, 0.025)
    A['run'] = (lambda t: fly(t, True), 0.8, True, 0.025)

    def nip(t):
        # antic 0-.2 (rears back, jaw opens) | dart + bite .2-.3, contact at 0.25 s (5 t) | recoil -.55
        p = Pose()
        buzz(p, t)
        p.pos('body', 0, track(t, [(0, 0), (0.2, 1.5, 'io'), (0.28, -0.5, 'out'), (0.55, 0, 'io')]),
              track(t, [(0, 0), (0.2, 3, 'io'), (0.26, -6, 'out'), (0.4, -3), (0.55, 0, 'io')]))
        p.rot('body', track(t, [(0, 0), (0.2, -18, 'io'), (0.26, 22, 'out'), (0.55, 0, 'io')]))
        p.rot('jaw', track(t, [(0, 0), (0.18, 40, 'io'), (0.25, 0, 'in2'), (0.4, 10), (0.55, 0)]))
        p.rot('prob', track(t, [(0, 0), (0.2, -10), (0.25, -70, 'out'), (0.4, -30), (0.55, 0, 'io')]))
        return p
    A['attack_nip'] = (nip, 0.55, False, 0.025)

    def spawn(t):
        p = Pose()
        buzz(p, t, track(t, [(0, 0), (0.4, 1)]))
        k = track(t, [(0, 0), (0.6, 1, 'back')])
        p.scl('body', k, k, k)
        p.rot('body', 0, 360 * (1 - k))
        p.pos('body', 0, -4 * (1 - k), 0)
        return p
    A['spawn'] = (spawn, 1.0, False, 0.025)

    def death(t):
        # wings seize, it drops spinning and bursts flat on the ground
        p = Pose()
        sp = track(t, [(0, 0), (0.25, 1, 'in2')])
        p.rot('wing_l', 0, 0, -60 * sp)
        p.rot('wing_r', 0, 0, 60 * sp)
        p.pos('body', 0, track(t, [(0, 0), (0.1, 1), (0.5, -FY - 1, 'in2')]), 0)
        p.rot('body', track(t, [(0, 0), (0.5, 120, 'in2'), (0.6, 90, 'out')]), track(t, [(0, 0), (0.5, 200, 'in2')]))
        sq = track(t, [(0, 0), (0.5, 0), (0.6, 1, 'out'), (1.2, 1)])
        p.scl('body', 1 + 0.25 * sq, 1 - 0.45 * sq, 1 + 0.25 * sq)
        p.rot('jaw', 50 * sq)
        for i in range(3):
            p.rot('leg_%d' % (i + 1), 60 * sp, 0, (i - 1) * 40 * sp)
        return p
    A['death'] = (death, 1.2, False, 0.025)

    def face(t):
        p = Pose()
        p.rot('jaw', 10 * max(0, S(t, 2.0)) ** 3)
        p.rot('prob', 0, 0, 12 * S(t, 0.7))
        return p
    A['face'] = (face, 2.0, True)
    return A


# ====================================================================== 2. Crawling Mouth (Grade 4)
# A low slab of flesh that is mostly lips and teeth, scuttling on six small human hands; a cluster of eyes on its back.
def build_crawling_mouth():
    m = Model('crawling_mouth', 64, 64)
    m.bone('body', 'root', (0, 4, 2))
    m.box('body', (-7, 2, -3), (14, 5, 12), 'flesh')                       # slab
    m.box('body', (-5, 6.5, 0), (9, 2, 8), 'flesh')                        # hump, off centre
    m.box('body', (-6, 2.5, 8.5), (11, 3, 3), 'flesh')                     # rump
    m.box('body', (1, 8, 2), (3, 2, 3), 'eyeb', tag={'face': 'top', 'size': 3})   # big back eye
    m.box('body', (-3.5, 8, 5), (2, 1, 2), 'eyeb', tag={'face': 'top'})
    m.box('body', (-5, 7, 1), (1, 1, 1), 'eyeb', tag={'face': 'top'})
    m.bone('lip_u', 'body', (0, 5, -3))
    m.box('lip_u', (-7.5, 4, -9), (15, 3, 6), 'lipu')                      # upper lip / snout
    m.box('lip_u', (-6, 3, -8.5), (12, 1, 5), 'teeth', tag={'row': 'top'})
    m.bone('jaw', 'body', (0, 3, -3))
    m.box('jaw', (-7, 0.5, -9.5), (14, 2.5, 7), 'lipl')                    # lower lip / jaw
    m.box('jaw', (-6, 3, -9), (12, 1, 5), 'teeth', tag={'row': 'bottom'})
    m.bone('tongue', 'jaw', (0, 2.5, -4))
    m.box('tongue', (-2, 2, -8), (4, 1, 6), 'tongue')
    hands = (('arm_lf', 1, -2), ('arm_lm', 1, 3), ('arm_lb', 1, 8), ('arm_rf', -1, -2), ('arm_rm', -1, 3), ('arm_rb', -1, 8))
    first = {}
    for nm, sd, z in hands:
        m.bone(nm, 'body', (sd * 7, 4, z), rot=(0, 0, sd * -35))
        key = nm[-1]
        m.box(nm, (sd * 7 - 1 if sd > 0 else sd * 7 - 4, 3, z - 0.75), (5, 1.5, 1.5), 'arm',
              share=first.get('a' + key) if sd < 0 else None, mirror=sd < 0)
        hand = nm + '_hand'
        m.bone(hand, nm, (sd * 11.5, 3.75, z))
        c = m.box(hand, (sd * 11.5 - 1.5, 0, z - 1.5), (3, 4, 3), 'hand',
                  share=first.get('h' + key) if sd < 0 else None, mirror=sd < 0)
        if sd > 0:
            first['a' + key] = m.by_name[nm].cubes[0]
            first['h' + key] = c
    return m


def crawling_mouth_shader():
    FL = [hexc('#2a1416'), hexc('#4a2226'), hexc('#6c3634'), hexc('#8e4e46'), hexc('#ad6a5c'), hexc('#c78a76')]
    LIP = [hexc('#3a0d18'), hexc('#5e1626'), hexc('#842638'), hexc('#a83c4c'), hexc('#c55e68')]
    HAND = [hexc('#5a4740'), hexc('#7c645a'), hexc('#9c8373'), hexc('#b9a08d'), hexc('#d2bba5')]
    TOOTH = [hexc('#8a8068'), hexc('#c8bc9c'), hexc('#ece2c6')]
    GOLD = hexc('#e8ff5a')

    def shade(c):
        mat, f = c.mat, c.face
        if mat == 'eyeb':
            t = c.cube.tag or {}
            return eye(c, GOLD, ramp(FL, 0.4, c.i, c.j), 'slit' if t.get('size') else 'dot', t.get('face', 'front'),
                       sclera=hexc('#d9d2b0'))
        if mat == 'teeth':
            row = c.cube.tag['row']
            outer = (f == 'front') or (f == 'top' and row == 'bottom' and c.j >= c.fh - 2) or (f == 'bottom' and row == 'top')
            if f in ('front', 'left', 'right') or outer:
                if c.i % 2 == 1 and f == 'front':
                    return hexc('#1a0a0e'), glow(hexc('#ff4a5a'), 90)
                return ramp(TOOTH, 0.6 + LIGHT[f] - (0.2 if c.j else 0), c.i, c.j), glow(TOOTH[2], 40)
            return hexc('#1a0a0e'), glow(hexc('#ff4a5a'), 100)
        if mat in ('lipu', 'lipl'):
            inner = (mat == 'lipu' and f == 'bottom') or (mat == 'lipl' and f == 'top')
            if inner and 0 < c.i < c.fw - 1:
                return hexc('#2a0a12'), glow(hexc('#ff3a4a'), 110)
            col = skin(c, LIP, 12, 0.35, 0.5)
            if c.side and ((mat == 'lipu' and c.j == c.fh - 1) or (mat == 'lipl' and c.j == 0)):
                return LIP[4], glow(hexc('#ff3a4a'), 150)   # the seam of the lips, lit from the gullet
            return col, None
        if mat == 'tongue':
            return ramp([hexc('#5a1a34'), hexc('#8a2e52'), hexc('#b54a72')], 0.55 + LIGHT[f], c.i, c.j), glow(hexc('#ff5a8a'), 60)
        if mat == 'hand':
            # human hands, knuckles up; pale nails along the front of the fingers
            if f == 'front' and c.j >= c.fh - 1 and c.i % 1 == 0:
                return hexc('#e2d6c0'), None
            if f == 'top' and c.j < 2 and c.i % 2 == 1:
                return HAND[0], None
            return skin(c, HAND, 33, 0.4, 0.35), None
        if mat == 'arm':
            return skin(c, HAND[:4], 34, 0.4, 0.4, 0.45), None
        col = skin(c, FL, 11)
        if f in ('top', 'left', 'right', 'back') and vn(c, 40, 0.35) > 0.7:
            col = mix(col, hexc('#c9a07a'), 0.4)  # boils
        if veinmask(c, 44, 0.26, 0.022) and f != 'bottom':
            return mix(col, hexc('#3A5BFF'), 0.3), glow(hexc('#7d93ff'), 85)
        return col, None
    return shade


def crawling_mouth_anims():
    A = {}
    LEGS = ['arm_lf', 'arm_rm', 'arm_lb', 'arm_rf', 'arm_lm', 'arm_rb']  # two tripods, like an insect

    def scuttle(p, t, L, amp):
        for k, nm in enumerate(LEGS):
            ph = ((t / L) + (0.5 if k >= 3 else 0)) % 1.0
            sd = 1 if nm[4] == 'l' else -1
            # plant (0-.5): hand stays, arm sweeps back; lift (.5-1): hand rises and reaches forward
            sweep = (0.5 - ph) * 2 if ph < 0.5 else (ph - 0.75) * 4
            lift = 0 if ph < 0.5 else math.sin((ph - 0.5) * 2 * math.pi)
            p.rot(nm, 0, sd * -32 * sweep * amp, -sd * 22 * lift * amp)
            p.rot(nm + '_hand', 0, 0, sd * 22 * lift * amp)

    def idle(t):
        p = Pose()
        br = S(t, 2.4)
        p.scl('body', 1 + 0.03 * br, 1 + 0.05 * br, 1)
        p.rot('jaw', 6 + 4 * S(t, 2.4, 0.2))
        p.rot('lip_u', -3 - 3 * S(t, 2.4, 0.2))
        p.pos('tongue', 0, 0, 0.6 * S(t, 1.2))
        for k, nm in enumerate(LEGS):
            p.rot(nm + '_hand', 0, 0, 6 * S(t, 1.2, k * 0.17) * (1 if nm[4] == 'l' else -1))
        return p
    A['idle'] = (idle, 2.4, True)

    def walk(t):
        p = Pose()
        scuttle(p, t, 0.6, 1.0)
        p.pos('body', 0, 0.4 * abs(S(t, 0.6)), 0)
        p.rot('body', 0, 3 * S(t, 0.6))
        p.rot('jaw', 8)
        return p
    A['walk'] = (walk, 0.6, True)

    def run(t):
        p = Pose()
        scuttle(p, t, 0.35, 1.25)
        p.pos('body', 0, 0.7 * abs(S(t, 0.35)), 0)
        p.rot('body', -4, 5 * S(t, 0.35))
        p.rot('jaw', 22)
        p.rot('lip_u', -10)
        return p
    A['run'] = (run, 0.35, True)

    def lunge(t):
        # antic 0-.3 (rears, gape) | spring .3-.45 (root motion is the behaviour's leap) | jaws slam shut at 0.45 s (9 t)
        # | hold the ankle .45-1.0 (the root, 1 s) chewing | let go -1.3
        p = Pose()
        p.rot('body', track(t, [(0, 0), (0.3, -16, 'io'), (0.42, 8, 'out'), (1.0, 4), (1.3, 0, 'io')]))
        p.pos('body', 0, track(t, [(0, 0), (0.3, -1, 'io'), (0.4, 2, 'out'), (0.5, 0, 'in2'), (1.3, 0)]),
              track(t, [(0, 0), (0.3, 2), (0.42, -6, 'out'), (1.0, -5), (1.3, 0, 'io')]))
        gape = track(t, [(0, 0), (0.3, 1, 'io'), (0.4, 1), (0.45, 0, 'in2'), (0.55, 0.15), (0.65, 0), (0.75, 0.15), (0.85, 0), (1.0, 0.1), (1.3, 0.1)])
        p.rot('jaw', 50 * gape)
        p.rot('lip_u', -30 * gape)
        for k, nm in enumerate(LEGS):
            sd = 1 if nm[4] == 'l' else -1
            p.rot(nm, 0, sd * track(t, [(0, 0), (0.3, 20), (0.42, -30, 'out'), (1.0, -20), (1.3, 0, 'io')]), 0)
        return p
    A['attack_lunge'] = (lunge, 1.3, False)

    def hide(t):
        # flattened in the grass: lips sealed, hands drawn in, only the back breathes
        p = Pose()
        p.pos('body', 0, -2.2, 0)
        p.scl('body', 1.06, 0.7 + 0.03 * S(t, 3.0), 1.04)
        p.rot('jaw', -2)
        for nm in LEGS:
            sd = 1 if nm[4] == 'l' else -1
            p.rot(nm, 0, 0, sd * 30)
            p.rot(nm + '_hand', 0, 0, -sd * 40)
        return p
    A['hide'] = (hide, 3.0, True)

    def spawn(t):
        p = Pose()
        k = track(t, [(0, 0), (0.7, 1, 'out')])
        p.pos('root', 0, -8 * (1 - k), 0)
        p.rot('jaw', track(t, [(0, 0), (0.6, 0), (0.8, 40, 'out'), (1.0, 6, 'io')]))
        p.rot('lip_u', track(t, [(0, 0), (0.6, 0), (0.8, -20, 'out'), (1.0, -3, 'io')]))
        return p
    A['spawn'] = (spawn, 1.0, False)

    def death(t):
        p = Pose()
        p.rot('jaw', track(t, [(0, 0), (0.2, 60, 'out'), (0.9, 70)]))
        p.rot('lip_u', track(t, [(0, 0), (0.2, -35, 'out'), (0.9, -40)]))
        p.rot('body', 0, 0, track(t, [(0, 0), (0.3, 20, 'out'), (0.7, 175, 'in2'), (0.8, 170, 'out')]))
        p.pos('body', 0, track(t, [(0, 0), (0.3, 3, 'out'), (0.7, 6, 'in2')]), 0)
        for k, nm in enumerate(LEGS):
            sd = 1 if nm[4] == 'l' else -1
            tw = decay(t, 0.75, 4) * S(t, 0.12, k * 0.3)
            p.rot(nm, 0, 0, sd * (-40 * track(t, [(0, 0), (0.7, 1)]) + 25 * tw))
            p.rot(nm + '_hand', 0, 0, sd * 50 * track(t, [(0, 0), (0.7, 1)]))
        return p
    A['death'] = (death, 1.6, False)

    def face(t):
        p = Pose()
        p.pos('tongue', 0, 0.3 * S(t, 0.9), 0.4 * S(t, 1.8))
        return p
    A['face'] = (face, 1.8, True)
    return A


# ====================================================================== 3. Grass Lurker (Grade 4)
# A mat of wet field grass on four long insect knees; its long neck ends in a knot of eyes, its mouth is underneath.
def build_grass_lurker():
    m = Model('grass_lurker', 64, 64)
    m.bone('body', 'root', (0, 9, 1))
    m.box('body', (-5, 6, -5), (10, 5, 12), 'grass')                       # matted body
    m.box('body', (-4, 10.5, -3), (7, 2, 8), 'grass')                      # back
    for k, (x, z, h, rx, rz) in enumerate(((-3, -2, 5, -20, 15), (1, 0, 6, 10, -18), (-1, 4, 4, 25, 8), (3, 3, 5, -12, -30),
                                            (-4, 2, 4, 15, 35))):
        m.box('body', (x, 12, z), (1, h, 1), 'blade', rot=(rx, 0, rz), pivot=(x + 0.5, 12, z + 0.5))
    m.box('body', (-2, 5.5, -2), (4, 1, 6), 'maw')                         # mouth underneath
    for sd in (1, -1):                                                     # wet fringe hanging off the flanks
        m.box('body', (sd * 5.5 - 0.5, 3, -4), (1, 6, 11), 'blade', rot=(0, 0, sd * -12), pivot=(sd * 5, 9, 0))
    m.box('body', (-4, 3, 6.5), (8, 6, 1), 'blade', rot=(14, 0, 0), pivot=(0, 9, 7))
    m.bone('neck', 'body', (0, 10, -4), rot=(-30, 0, 0))
    m.box('neck', (-1, 9, -12), (2, 2, 9), 'grass')
    m.bone('head', 'neck', (0, 10, -12))
    m.box('head', (-2.5, 8, -16), (5, 4, 4), 'grass')
    m.box('head', (-2, 9.5, -16.6), (2, 2, 1), 'eye', tag={'s': 2})
    m.box('head', (0.5, 8.5, -16.4), (1, 1, 1), 'eye')
    m.box('head', (1, 10.5, -16.5), (1, 1, 1), 'eye')
    m.box('head', (-2.8, 10.5, -15), (1, 1, 1), 'eye', tag={'face': 'right'})
    for nm, sd, z, ang in (('leg_lf', 1, -3, -30), ('leg_rf', -1, -3, -30), ('leg_lb', 1, 5, 30), ('leg_rb', -1, 5, 30)):
        m.bone(nm, 'body', (sd * 4.5, 9, z), rot=(0, ang * sd, sd * -40))
        m.box(nm, (sd * 4.5 - 1 if sd > 0 else sd * 4.5 - 10, 8.5, z - 0.5), (11, 1.5, 1.5), 'leg', mirror=sd < 0)
        low = nm + '_low'
        m.bone(low, nm, (sd * 14.5, 9.25, z), rot=(0, 0, sd * 30))
        m.box(low, (sd * 14.5 - 0.75, 9.25 - 12, z - 0.75), (1.5, 12, 1.5), 'shin')
    return m


def grass_lurker_shader():
    GR = [hexc('#0f1a10'), hexc('#1c2e18'), hexc('#2e4422'), hexc('#45602e'), hexc('#5f7a3a'), hexc('#7d9248')]
    STRAW = [hexc('#3a3420'), hexc('#5e5432'), hexc('#857648')]
    YEL = hexc('#d8ff3a')

    def shade(c):
        mat, f = c.mat, c.face
        if mat == 'eye':
            t = c.cube.tag or {}
            return eye(c, YEL, GR[1], 'dot', t.get('face', 'front'))
        if mat == 'maw':
            if f == 'bottom':
                u, v = fc(c)
                if abs(u) < 0.4:
                    return hexc('#120608'), glow(hexc('#ff5030'), 150)
                return hexc('#d0c090') if c.j % 2 else GR[0], None
            return GR[1], None
        if mat in ('grass', 'blade'):
            # long blades running down the body: vertical strokes, darker roots, a few dry straw stalks
            x, y, z = c.P
            st = G.strokes(c.P, 1 if c.side else 2, 50, 0.6)
            v = 0.5 + LIGHT[f] + (st - 0.5) * 0.9 + ((c.v() - 0.5) * 0.4 if c.side else 0)
            col = ramp(GR, v, c.i, c.j, 0.5)
            if hash3(int(x * 1.5), 0, int(z * 1.5), 61) > 0.85 and f != 'bottom':
                col = ramp(STRAW, v, c.i, c.j)
            if mat == 'grass' and f != 'bottom' and hash3(int(x * 3), int(y * 3), int(z * 3), 63) > 0.975:
                return hexc('#d8ff3a'), glow(YEL, 150)   # dew of cursed energy caught in the blades
            return col, None
        if mat == 'leg':
            return skin(c, [hexc('#1a1410'), hexc('#2e241a'), hexc('#463626'), hexc('#5e4a34')], 70, 0.5, 0.4), None
        if mat == 'shin':
            col = skin(c, [hexc('#1a1410'), hexc('#2e241a'), hexc('#463626'), hexc('#5e4a34')], 71, 0.5, 0.4)
            if c.side and c.v() < 0.12:
                return hexc('#0a0806'), None
            return col, None
        return GR[2], None
    return shade


def grass_lurker_anims():
    A = {}
    LEGS = ['leg_lf', 'leg_rb', 'leg_rf', 'leg_lb']

    def gait(p, t, L, amp):
        for k, nm in enumerate(LEGS):
            ph = ((t / L) + (0.5 if k >= 2 else 0)) % 1.0
            sd = 1 if nm[4] == 'l' else -1
            front = nm.endswith('f')
            sweep = (0.5 - ph) * 2 if ph < 0.5 else (ph - 0.75) * 4
            lift = 0 if ph < 0.5 else math.sin((ph - 0.5) * 2 * math.pi)
            p.rot(nm, 0, -sd * 26 * sweep * amp * (1 if front else 1), -sd * 18 * lift * amp)
            p.rot(nm + '_low', 0, 0, sd * 12 * lift * amp)

    def idle(t):
        p = Pose()
        p.pos('body', 0, 0.4 * S(t, 3.0), 0)
        p.rot('neck', 6 * S(t, 6.0), 18 * S(t, 6.0, 0.1))
        p.rot('head', 8 * S(t, 3.0, 0.3), -10 * S(t, 6.0, 0.2), 6 * S(t, 2.0))
        return p
    A['idle'] = (idle, 6.0, True)

    def walk(t):
        p = Pose()
        gait(p, t, 1.0, 1.0)
        p.pos('body', 0, 0.3 * abs(S(t, 1.0)), 0)
        p.rot('neck', 4 * S(t, 0.5), 6 * S(t, 1.0))
        p.rot('head', -4 * S(t, 0.5))
        return p
    A['walk'] = (walk, 1.0, True)

    def run(t):
        p = Pose()
        gait(p, t, 0.5, 1.3)
        p.rot('body', 8)
        p.pos('body', 0, 0.6 * abs(S(t, 0.5)), 0)
        p.rot('neck', 20)
        return p
    A['run'] = (run, 0.5, True)

    def snare(t):
        # antic 0-.45: rears onto the hind legs, neck high | slam .45-.55: front legs drive into the ground, roots burst
        # at 0.55 s (11 t) | hold -0.9 | recover -1.3
        p = Pose()
        rear = track(t, [(0, 0), (0.45, 1, 'io'), (0.55, -0.3, 'in'), (0.9, -0.2), (1.3, 0, 'io')])
        p.rot('body', -22 * rear)
        p.pos('body', 0, 3 * max(0, rear), 0)
        p.rot('neck', -30 * max(0, rear) + 15 * max(0, -rear))
        for nm, sd in (('leg_lf', 1), ('leg_rf', -1)):
            p.rot(nm, 0, 0, sd * track(t, [(0, 0), (0.45, -40, 'io'), (0.55, 18, 'in'), (0.9, 18), (1.3, 0, 'io')]))
            p.rot(nm + '_low', 0, 0, sd * track(t, [(0, 0), (0.45, 30, 'io'), (0.55, -10, 'in'), (1.3, 0, 'io')]))
        return p
    A['attack_snare'] = (snare, 1.3, False)

    def rake(t):
        # one foreleg rakes across: antic 0-.25 | swipe .25-.35, contact at 0.35 s (7 t) | follow through -0.7
        p = Pose()
        p.rot('leg_lf', 0, track(t, [(0, 0), (0.25, 50, 'io'), (0.35, -60, 'out'), (0.7, 0, 'io')]),
              track(t, [(0, 0), (0.25, -45, 'io'), (0.35, 10, 'out'), (0.7, 0, 'io')]))
        p.rot('body', 0, track(t, [(0, 0), (0.25, 15, 'io'), (0.35, -12, 'out'), (0.7, 0, 'io')]))
        p.rot('neck', track(t, [(0, 0), (0.25, -10), (0.4, 15, 'out'), (0.7, 0, 'io')]))
        return p
    A['attack_rake'] = (rake, 0.7, False)

    def spawn(t):
        p = Pose()
        k = track(t, [(0, 0), (0.8, 1, 'out')])
        p.pos('root', 0, -12 * (1 - k), 0)
        p.rot('neck', 40 * (1 - k))
        return p
    A['spawn'] = (spawn, 1.0, False)

    def death(t):
        p = Pose()
        fold = track(t, [(0, 0), (0.6, 1, 'in2')])
        for nm in LEGS:
            sd = 1 if nm[4] == 'l' else -1
            p.rot(nm, 0, 0, sd * 35 * fold)
            p.rot(nm + '_low', 0, 0, -sd * 60 * fold)
        p.pos('body', 0, -6 * fold, 0)
        p.rot('neck', track(t, [(0, 0), (0.3, -20, 'out'), (0.9, 45, 'in2'), (1.0, 40, 'out')]))
        p.rot('head', track(t, [(0, 0), (0.9, 30, 'in2')]))
        return p
    A['death'] = (death, 1.2, False)

    def face(t):
        p = Pose()
        p.rot('head', 0, 0, 10 * S(t, 2.6) * max(0, S(t, 5.2)))
        return p
    A['face'] = (face, 5.2, True)
    return A


# ====================================================================== 4. Jar Head (Grade 4)
# A starved, backward-kneed body wearing a cracked pickling jar for a head; one eye presses at the crack, brine weeps.
def build_jar_head():
    m = Model('jar_head', 64, 64)
    m.bone('hips', 'root', (0, 12, 0))
    m.box('hips', (-2.5, 10, -1.5), (5, 3, 3), 'skin')
    for nm, sd in (('leg_l', 1), ('leg_r', -1)):
        m.bone(nm, 'hips', (sd * 1.5, 11, 0))
        m.box(nm, (sd * 1.5 - 1, 5, -3), (2, 7, 2), 'skin', rot=(-30, 0, 0), pivot=(sd * 1.5, 11, 0))
        low = nm + '_low'
        m.bone(low, nm, (sd * 1.5, 5.5, -3))
        m.box(low, (sd * 1.5 - 0.75, 0.5, -2.5), (1.5, 6, 1.5), 'skin', rot=(25, 0, 0), pivot=(sd * 1.5, 5.5, -3))
        m.box(low, (sd * 1.5 - 1, 0, -4.5), (2, 1, 4), 'foot')
    m.bone('torso', 'hips', (0, 13, 0), rot=(18, 0, 0))
    m.box('torso', (-3, 12.5, -2), (6, 6, 3.5), 'skin')                    # ribcage
    m.box('torso', (-1, 13, 1.5), (2, 5, 1), 'spine')
    for nm, sd in (('arm_l', 1), ('arm_r', -1)):
        m.bone(nm, 'torso', (sd * 3.5, 17.5, -0.5), rot=(10, 0, sd * -8))
        m.box(nm, (sd * 3.5 - 0.75, 9.5, -1.25), (1.5, 8, 1.5), 'skin')
        low = nm + '_low'
        m.bone(low, nm, (sd * 3.5, 10, -0.5), rot=(-15, 0, 0))
        m.box(low, (sd * 3.5 - 0.75, 3, -1.25), (1.5, 7, 1.5), 'skin')
        m.box(low, (sd * 3.5 - 1, 0, -1.5), (2, 3, 2), 'hand')
    m.bone('jar', 'torso', (0, 18, -0.5))
    m.box('jar', (-1.5, 17.5, -2), (3, 2, 3), 'skin')                      # neck stump
    m.box('jar', (-3.5, 19, -4), (7, 7, 7), 'clay')                        # jar body
    m.box('jar', (-4, 20.5, -4.5), (8, 4, 8), 'clay')                      # its belly, rounder
    m.box('jar', (-2.5, 26, -3), (5, 1, 5), 'clay', tag={'rim': 1})        # shoulder
    m.box('jar', (-2, 27, -2.5), (4, 2, 4), 'clay', tag={'rim': 2})        # mouth rim
    m.box('jar', (-2.5, 29, -3), (5, 1, 5), 'lid')                         # cloth lid, tied
    m.box('jar', (-2, 21.5, -5), (3, 3, 1), 'eye')                         # eye at the crack
    m.box('jar', (3, 22, -4.8), (1, 3, 1), 'brine')                        # weeping brine
    m.box('jar', (-3.7, 19, -4.8), (1, 4, 1), 'brine')
    return m


def jar_head_shader():
    CL = [hexc('#2a1a12'), hexc('#4e3020'), hexc('#7a4a2e'), hexc('#9a6440'), hexc('#b47c52'), hexc('#c99a6c')]
    SK = [hexc('#1e1a1c'), hexc('#36302f'), hexc('#504743'), hexc('#6b5f56'), hexc('#857668')]
    TEAL = hexc('#5affd0')

    def shade(c):
        mat, f = c.mat, c.face
        x, y, z = c.P
        if mat == 'eye':
            return eye(c, TEAL, BLACK, 'dot', sclera=hexc('#e8e0c8'))
        if mat == 'brine':
            if c.side:
                return hexc('#1a3a34'), glow(TEAL, 110 + 60 * (c.j % 2))
            return hexc('#0e2420'), None
        if mat == 'lid':
            # cloth tied over the mouth with a cord: pale stained cloth, a dark cord line
            if c.side and c.j == 0:
                return hexc('#2a1a10'), None
            return ramp([hexc('#4a4438'), hexc('#6e6656'), hexc('#8e8670'), hexc('#aaa288')], 0.5 + LIGHT[f] + (vn(c, 81, 0.6) - 0.5) * 0.5, c.i, c.j, 0.5), None
        if mat == 'clay':
            # glazed clay with a dark drip glaze over the shoulder, crack lines that glow with what's inside,
            # paper seals pasted on the front
            col = skin(c, CL, 80, 0.25, 0.35, 0.5)
            if (c.cube.tag or {}).get('rim'):
                col = skin(c, [hexc('#1a1410'), hexc('#2e2418'), hexc('#4a3a26'), hexc('#605032')], 83, 0.4, 0.4)
            elif c.side and c.v() > 0.62 + 0.12 * vnoise(x * 0.8, 0, z * 0.8, 84):
                col = ramp([hexc('#14100c'), hexc('#28201a'), hexc('#3e3228')], 0.5 + LIGHT[f], c.i, c.j)
            crack = (f == 'front' and abs((x + 0.5) * 0.9 + (y - 22.5) * 0.35) < 0.45 and 20 < y < 26) or \
                    (f in ('left', 'front') and abs(z + 1.5 + (y - 22) * 0.8) < 0.5 and x > 3) or \
                    (f == 'right' and abs(z - 0.5 - (y - 21) * 0.6) < 0.45 and y < 25)
            if crack:
                return hexc('#0a1a16'), glow(TEAL, 200)
            if f == 'front' and 0.5 < x < 3 and 20 < y < 25.5 and not (c.i % 4 == 0):
                # a talisman strip: pale paper with dark brush marks (no real script)
                if hash3(c.i, c.j, 0, 85) > 0.6 and 21 < y < 25:
                    return hexc('#3a1010'), None
                return hexc('#d8cdb0'), None
            return col, None
        if mat == 'spine':
            return ramp(SK, 0.75 if c.j % 2 == 0 else 0.3, c.i, c.j), None
        if mat in ('hand', 'foot'):
            if c.face == 'front' and c.j >= c.fh - 1:
                return hexc('#c8b898'), None
            return skin(c, SK, 86, 0.5), None
        col = skin(c, SK, 87, 0.4, 0.5)
        if mat == 'skin' and c.cube.bone == 'torso' and c.side and c.j % 2 == 0 and f in ('front', 'left', 'right'):
            col = mix(col, SK[4], 0.35)   # ribs showing through
        if veinmask(c, 88, 0.22, 0.012) and f != 'bottom':
            return mix(col, TEAL, 0.25), glow(TEAL, 70)
        return col, None
    return shade


def jar_head_anims():
    A = {}

    def biped(p, t, L, amp, lean=0):
        ph = t / L
        for nm, off in (('leg_l', 0), ('leg_r', 0.5)):
            s = S(ph, 1, off)
            p.rot(nm, -28 * s * amp)
            p.rot(nm + '_low', 18 * max(0, -S(ph, 1, off + 0.1)) * amp)
        for nm, off in (('arm_l', 0.5), ('arm_r', 0)):
            p.rot(nm, -14 * S(ph, 1, off) * amp, 0, 0)
            p.rot(nm + '_low', -8 - 6 * S(ph, 1, off + 0.2) * amp)
        p.pos('hips', 0, -0.6 * abs(S(ph, 0.5)) * amp, 0)
        p.rot('torso', lean + 3 * S(ph, 0.5))
        p.rot('jar', 0, 6 * S(ph, 1), 5 * S(ph, 1, 0.25))

    def idle(t):
        p = Pose()
        p.rot('torso', 2 * S(t, 3.0))
        p.rot('jar', 3 * S(t, 3.0, 0.2), 0, 8 * S(t, 6.0) + 4)
        p.rot('arm_l', 4 * S(t, 3.0, 0.4), 0, 3 * S(t, 3.0))
        p.rot('arm_r', 4 * S(t, 3.0, 0.1), 0, -3 * S(t, 3.0))
        p.pos('hips', 0, -0.3 * S(t, 3.0), 0)
        return p
    A['idle'] = (idle, 6.0, True)
    A['walk'] = (lambda t: (lambda p: (biped(p, t, 1.1, 1.0), p)[1])(Pose()), 1.1, True)
    A['run'] = (lambda t: (lambda p: (biped(p, t, 0.6, 1.5, 14), p)[1])(Pose()), 0.6, True)

    def headbutt(t):
        # antic 0-.35 (jar draws back, body coils) | butt .35-.45, contact at 0.45 s (9 t) | recoil wobble -0.9
        p = Pose()
        p.rot('torso', track(t, [(0, 0), (0.35, -22, 'io'), (0.45, 38, 'in'), (0.6, 30), (0.9, 0, 'io')]))
        p.rot('jar', track(t, [(0, 0), (0.35, -15, 'io'), (0.45, 20, 'in'), (0.9, 0, 'io')]), 0,
              8 * decay(t, 0.45, 6) * S(t, 0.12))
        p.pos('hips', 0, 0, track(t, [(0, 0), (0.35, 1.5, 'io'), (0.45, -3, 'in'), (0.9, 0, 'io')]))
        for nm, sd in (('arm_l', 1), ('arm_r', -1)):
            p.rot(nm, track(t, [(0, 0), (0.35, 30, 'io'), (0.45, -40, 'in'), (0.9, 0, 'io')]), 0, sd * 10)
        return p
    A['attack_headbutt'] = (headbutt, 0.9, False)

    def spill(t):
        # antic 0-.4: hands grip the jar and tip it | pour .4-1.1: brine pours forward (cone from 0.5 s, 10 t) | right it
        p = Pose()
        tip = track(t, [(0, 0), (0.4, 0.3, 'io'), (0.55, 1, 'out'), (1.1, 1), (1.45, 0, 'io')])
        p.rot('jar', 70 * tip, 0, 6 * S(t, 0.2) * tip)
        p.rot('torso', 20 * tip)
        for nm, sd in (('arm_l', 1), ('arm_r', -1)):
            p.rot(nm, track(t, [(0, 0), (0.4, -150, 'io'), (1.1, -150), (1.45, 0, 'io')]), 0, sd * -20 * min(1, t / 0.4))
            p.rot(nm + '_low', track(t, [(0, 0), (0.4, -40, 'io'), (1.1, -40), (1.45, 0, 'io')]))
        return p
    A['attack_spill'] = (spill, 1.45, False)

    def shatter(t):
        # the jar cracks open at half health: a hard jolt, the jar jerks and the body staggers
        p = Pose()
        p.rot('jar', track(t, [(0, 0), (0.08, -25, 'out'), (0.3, 10, 'io'), (0.6, 0, 'io')]), 0,
              track(t, [(0, 0), (0.08, 20, 'out'), (0.6, 0, 'io')]))
        p.rot('torso', track(t, [(0, 0), (0.1, -20, 'out'), (0.6, 0, 'io')]))
        p.pos('hips', 0, 0, track(t, [(0, 0), (0.1, 2, 'out'), (0.6, 0, 'io')]))
        return p
    A['shatter'] = (shatter, 0.6, False)

    def spawn(t):
        p = Pose()
        k = track(t, [(0, 0), (1.0, 1, 'out')])
        p.rot('torso', 80 * (1 - k))
        p.pos('hips', 0, -6 * (1 - k), 0)
        p.rot('jar', 0, 0, 30 * (1 - k))
        return p
    A['spawn'] = (spawn, 1.2, False)

    def death(t):
        p = Pose()
        p.rot('leg_l', track(t, [(0, 0), (0.4, -60, 'in2')]))
        p.rot('leg_r', track(t, [(0, 0), (0.4, -50, 'in2')]))
        p.rot('leg_l_low', track(t, [(0, 0), (0.4, 120, 'in2')]))
        p.rot('leg_r_low', track(t, [(0, 0), (0.4, 110, 'in2')]))
        p.pos('hips', 0, track(t, [(0, 0), (0.4, -7, 'in2')]), 0)
        p.rot('torso', track(t, [(0, 0), (0.4, 20), (0.8, 80, 'in2')]))
        p.rot('jar', track(t, [(0, 0), (0.8, 30, 'in2'), (0.9, 20, 'out')]), 0, track(t, [(0, 0), (0.8, 40, 'in2')]))
        return p
    A['death'] = (death, 1.2, False)

    def face(t):
        p = Pose()
        p.pos('jar', 0, 0.2 * max(0, S(t, 2.0)) ** 4, 0)  # something knocks inside
        p.rot('jar', 0, 0, 2 * decay(t % 2.0, 0.5, 8) * S(t, 0.1))
        return p
    A['face'] = (face, 2.0, True)
    return A


# ====================================================================== 5. Lamp Moth (Grade 4)
# A moth whose abdomen is a glowing paper lantern; eye spots on its wings and a human mouth under its fur collar.
MY = 7


def build_lamp_moth():
    m = Model('lamp_moth', 64, 64)
    m.bone('body', 'root', (0, MY + 5, 0))
    m.box('body', (-2, MY + 3, -3), (4, 4, 5), 'fur')                      # thorax
    m.box('body', (-2.5, MY + 5.5, -2), (5, 2, 3), 'fur')                  # fur collar
    m.bone('head', 'body', (0, MY + 5, -3))
    m.box('head', (-1.5, MY + 3, -6), (3, 3, 3), 'fur')
    m.box('head', (-1, MY + 3, -6.4), (2, 1, 1), 'mouthm')                 # a small human mouth
    m.box('head', (-1.5, MY + 5, -6.3), (1, 1, 1), 'eye')
    m.box('head', (0.5, MY + 4.5, -6.3), (1, 1, 1), 'eye')
    for nm, sd in (('ant_l', 1), ('ant_r', -1)):
        m.bone(nm, 'head', (sd * 0.8, MY + 6, -5), rot=(-35, 0, sd * -25))
        m.box(nm, (sd * 0.8 - 1.5, MY + 6, -6), (3, 0, 6), 'antenna')
    m.bone('lantern', 'body', (0, MY + 4, 2))
    m.box('lantern', (-3, MY - 3, 1), (6, 7, 6), 'lantern')
    m.box('lantern', (-2, MY + 4, 2), (4, 1, 4), 'cap')
    m.box('lantern', (-2, MY - 4, 2), (4, 1, 4), 'cap')
    for nm, sd, org, size, rot in (('wing_lf', 1, (2, MY + 6, -3), (12, 0, 8), (0, -10, 15)),
                                   ('wing_rf', -1, (-14, MY + 6, -3), (12, 0, 8), (0, 10, -15)),
                                   ('wing_lb', 1, (2, MY + 5.5, 0), (8, 0, 7), (0, 25, 8)),
                                   ('wing_rb', -1, (-10, MY + 5.5, 0), (8, 0, 7), (0, -25, -8))):
        piv = (sd * 2, MY + 6, org[2] + 1)
        m.bone(nm, 'body', piv, rot=rot)
        m.box(nm, org, size, 'wing', tag={'sd': sd, 'fore': nm.endswith('f')})
    for k, z in enumerate((-2.5, 0)):
        for sd in (1, -1):
            nm = 'legs_%d_%s' % (k, 'l' if sd > 0 else 'r')
            m.bone(nm, 'body', (sd * 1.5, MY + 3.5, z), rot=(0, 0, sd * 30))
            m.box(nm, (sd * 1.5 - 0.5, MY - 1.5, z - 0.5), (1, 5, 1), 'leg')
    return m


def lamp_moth_shader():
    FUR = [hexc('#1a1612'), hexc('#2e2820'), hexc('#4a4032'), hexc('#6a5c48'), hexc('#8a7a60'), hexc('#a8987a')]
    WING = [hexc('#1c1a1e'), hexc('#2e2a2e'), hexc('#48424a'), hexc('#625a60'), hexc('#7e766e')]
    AMB = hexc('#ffb040')

    def shade(c):
        mat, f = c.mat, c.face
        x, y, z = c.P
        if mat == 'eye':
            return hexc('#ff4a2a'), glow(hexc('#ff4a2a'), 230)
        if mat == 'mouthm':
            if f == 'front':
                return (hexc('#e8dcc0') if c.i == 0 else hexc('#c84a4a')), glow(hexc('#ff6a5a'), 120)
            return FUR[2], None
        if mat == 'antenna':
            u, v = fc(c)
            if abs(u) < 0.25 or (abs(u) < 0.9 and c.j % 2 == 0):
                return ramp(FUR, 0.6 + 0.3 * (1 - abs(u)), c.i, c.j), None
            return CLEAR, None
        if mat == 'lantern':
            # oiled paper over bamboo ribs, lit from inside; a dark stain like a face pressed on one side
            if c.side and (c.j % 3 == 0):
                return hexc('#3a2410'), glow(hexc('#ff8a20'), 60)      # ribs
            if f in ('top', 'bottom'):
                return hexc('#3a2410'), None
            u, v = fc(c)
            stain = f == 'front' and math.hypot(u * 1.1, v + 0.1) < 0.55 and not (abs(u) > 0.25 and -0.3 < v < 0)
            if stain:
                return hexc('#7a3a10'), glow(hexc('#c04a10'), 150)
            k = 0.5 + 0.4 * (1 - abs(u)) + (vn(c, 91, 0.8) - 0.5) * 0.3
            col = mix(hexc('#d07028'), hexc('#ffd080'), k)
            return col, glow(mix(AMB, hexc('#ffe0a0'), k - 0.3), 230)
        if mat == 'cap':
            return ramp([hexc('#140c08'), hexc('#2a1a10'), hexc('#4a3018')], 0.5 + LIGHT[f], c.i, c.j), None
        if mat == 'wing':
            # dusky wings with a pale ragged margin and a staring eye spot on each fore wing
            sd, fore = c.cube.tag['sd'], c.cube.tag['fore']
            u = (c.i + 0.5) / c.fw
            w = (c.j + 0.5) / c.fh
            if sd < 0:
                u = 1 - u
            if (u > 0.92 and hash3(c.j, 0, 0, 92 + sd) > 0.4) or (w > 0.9 and hash3(c.i, 1, 0, 93 + sd) > 0.5):
                return CLEAR, None
            if fore:
                ex, ey = 0.62, 0.45
                r = math.hypot((u - ex) * c.fw, (w - ey) * c.fh)
                if r < 1.0:
                    return BLACK, glow(hexc('#ff4a2a'), 120)
                if r < 2.2:
                    return hexc('#e8d090'), glow(AMB, 200)
                if r < 3.0:
                    return hexc('#1a1410'), None
            band = abs(w - 0.3 - u * 0.25) < 0.08
            v = 0.45 + (vn(c, 94, 0.5) - 0.5) * 0.5 + (0.25 if band else 0) - 0.25 * u
            col = ramp(WING, v, c.i, c.j, 0.5)
            if c.i % 4 == 0 and w < 0.85:
                col = WING[0]
            return col, None
        if mat == 'leg':
            return ramp(FUR[:4], 0.5 + LIGHT[f], c.i, c.j), None
        col = skin(c, FUR, 95, 0.6, 0.7)
        return col, None
    return shade


def lamp_moth_anims():
    A = {}

    def flap(p, t, L, amp, open_=0):
        a = S(t, L)
        for nm, sd in (('wing_lf', 1), ('wing_rf', -1)):
            p.rot(nm, 0, 0, sd * (open_ + 45 * a * amp))
        for nm, sd in (('wing_lb', 1), ('wing_rb', -1)):
            p.rot(nm, 0, 0, sd * (open_ + 35 * S(t, L, -0.06) * amp))
        p.pos('body', 0, -1.4 * a * amp, 0)

    def idle(t):
        p = Pose()
        flap(p, t, 0.5, 1.0)
        p.rot('lantern', 6 * S(t, 2.0), 0, 5 * S(t, 2.0, 0.25))
        p.rot('ant_l', 8 * S(t, 1.0), 0, 0)
        p.rot('ant_r', 8 * S(t, 1.0, 0.3), 0, 0)
        for k in range(2):
            for s in 'lr':
                p.rot('legs_%d_%s' % (k, s), 10 * S(t, 1.0, k * 0.3))
        return p
    A['idle'] = (idle, 2.0, True)

    def fly(t, fast):
        p = Pose()
        flap(p, t, 0.35 if fast else 0.45, 1.1 if fast else 1.0)
        p.rot('body', 16 if fast else 10)
        p.rot('lantern', -12 if fast else -6)
        return p
    A['walk'] = (lambda t: fly(t, False), 0.9, True)
    A['run'] = (lambda t: fly(t, True), 0.7, True)

    def dust(t):
        # antic 0-.35: wings fold up high, the lantern flares | beat .35-.5: one great downbeat throws scale dust, contact
        # at 0.5 s (10 t) | glide -1.0
        p = Pose()
        up = track(t, [(0, 0), (0.35, 1, 'io'), (0.5, -1, 'in'), (0.7, -0.6), (1.0, 0, 'io')])
        for nm, sd in (('wing_lf', 1), ('wing_rf', -1), ('wing_lb', 1), ('wing_rb', -1)):
            p.rot(nm, 0, 0, sd * 70 * up)
        p.rot('body', track(t, [(0, 0), (0.35, -20, 'io'), (0.5, 25, 'in'), (1.0, 0, 'io')]))
        p.pos('body', 0, track(t, [(0, 0), (0.35, 2, 'io'), (0.5, -2, 'in'), (1.0, 0, 'io')]), 0)
        k = 1 + 0.15 * max(0.0, track(t, [(0, 0), (0.35, 1, 'io'), (0.5, 0, 'in')]))
        p.scl('lantern', k, k, k)
        return p
    A['attack_dust'] = (dust, 1.0, False)

    def spawn(t):
        p = Pose()
        k = track(t, [(0, 0), (0.8, 1, 'out')])
        p.scl('body', k, k, k)
        flap(p, t, 0.25, k)
        return p
    A['spawn'] = (spawn, 1.0, False)

    def death(t):
        p = Pose()
        fall = track(t, [(0, 0), (0.6, 1, 'in2')])
        p.pos('body', 0, -(MY + 3) * fall, 0)
        p.rot('body', 0, 0, track(t, [(0, 0), (0.6, 85, 'in2'), (0.7, 75, 'out')]))
        for nm, sd in (('wing_lf', 1), ('wing_rf', -1), ('wing_lb', 1), ('wing_rb', -1)):
            p.rot(nm, 0, 0, sd * track(t, [(0, 0), (0.3, 60, 'out'), (0.65, -10, 'in2')]))
        p.rot('lantern', track(t, [(0, 0), (0.6, 40, 'in2')]))
        return p
    A['death'] = (death, 1.2, False)

    def face(t):
        p = Pose()
        k = 1 + 0.06 * max(0, S(t, 1.5)) ** 2
        p.scl('lantern', k, k, k)  # the lantern breathes
        return p
    A['face'] = (face, 1.5, True)
    return A


# ====================================================================== 6. Drain Eye (Grade 4)
# A storm-drain grate leaking wet black hair, and out of it, on a stalk of hair, one huge bloodshot eye.
def build_drain_eye():
    m = Model('drain_eye', 64, 64)
    m.box('root', (-6, 0, -6), (12, 1, 12), 'grate')
    m.box('root', (-4, 1, -4), (8, 1, 8), 'puddle')
    m.bone('stalk', 'root', (0, 1, 0))
    m.box('stalk', (-2, 1, -2), (4, 5, 4), 'hair')
    m.bone('stalk2', 'stalk', (0, 6, 0), rot=(-12, 0, 6))
    m.box('stalk2', (-1.5, 6, -1.5), (3, 4, 3), 'hair')
    m.bone('eye', 'stalk2', (0, 12, -0.5))
    m.box('eye', (-3.5, 9.5, -4), (7, 7, 7), 'ball')
    m.box('eye', (-3.7, 13, -3.5), (2, 4, 6), 'hair', tag={'drape': 1})    # hair hanging over the eye
    m.box('eye', (1.6, 14.5, -3), (2, 2, 4), 'hair', tag={'drape': 1})
    m.bone('whip', 'stalk', (2, 4, 0), rot=(0, 0, -60))
    m.box('whip', (1.5, 4, -0.5), (1, 1, 10), 'hair', rot=(0, 90, 0), pivot=(2, 4, 0))
    m.bone('whip_tip', 'whip', (12, 4, 0))
    m.box('whip_tip', (11.5, 3.5, -0.5), (6, 1, 1), 'hair')
    for k, (x, z, a) in enumerate(((-5, 3, 20), (4, -5, -30), (5, 4, 60))):
        m.box('root', (x, 1, z), (3, 0.5, 1), 'hair', rot=(0, a, 0), pivot=(x + 1.5, 1, z + 0.5))
    return m


def drain_eye_shader():
    HAIR = [hexc('#050406'), hexc('#0c0a10'), hexc('#16131c'), hexc('#221e2a'), hexc('#34303c')]
    IRON = [hexc('#141416'), hexc('#24242a'), hexc('#363640'), hexc('#4a4a54')]
    YEL = hexc('#ffd23a')

    def shade(c):
        mat, f = c.mat, c.face
        x, y, z = c.P
        if mat == 'ball':
            # front: iris; elsewhere bloodshot sclera, darkening to the back
            if f == 'front':
                u, v = fc(c)
                r = math.hypot(u, v)
                if abs(u) < 0.3 and abs(v) < 0.3:
                    return BLACK, None
                if r < 0.78:
                    k = (r - 0.3) / 0.45
                    col = mix(hexc('#fff07a'), hexc('#d07a10'), k)
                    if (c.i * 7 + c.j * 3) % 5 == 0:
                        col = mix(col, hexc('#8a3a08'), 0.5)
                    return col, glow(YEL, 240)
                if r < 0.9:
                    return hexc('#3a1a10'), glow(hexc('#ff8a30'), 90)
            back = 0.5 + (z + 4) / 7 * -0.4 + LIGHT[f]
            col = ramp([hexc('#6a5850'), hexc('#a89a88'), hexc('#d4c8b4'), hexc('#ece4d2')], back + 0.2, c.i, c.j, 0.4)
            if f != 'back' and (veinmask(c, 101, 0.45, 0.018) or veinmask(c, 102, 0.6, 0.012)):
                return hexc('#b02020'), glow(hexc('#ff3030'), 110)
            return col, None
        if mat == 'hair':
            st = G.strokes(c.P, 1, 103, 0.5)
            col = ramp(HAIR, 0.45 + LIGHT[f] + (st - 0.5) * 1.1, c.i, c.j, 0.4)
            if (c.cube.tag or {}).get('drape') and c.side and c.j == c.fh - 1 and c.i % 2 == 0:
                return hexc('#2a6a7a'), glow(hexc('#5ad0ff'), 130)          # water beading at the tips
            if st > 0.72 and f != 'bottom':
                return hexc('#3a4a5a'), None                              # wet sheen
            return col, None
        if mat == 'grate':
            if f == 'top':
                bar = c.i % 3 == 0 or c.j in (0, c.fh - 1)
                if not bar:
                    return hexc('#030406'), glow(hexc('#3A5BFF'), 70 + int(60 * vn(c, 104, 0.6)))
            col = ramp(IRON, 0.5 + LIGHT[f] + (vn(c, 105, 0.5) - 0.5) * 0.6, c.i, c.j, 0.4)
            if vn(c, 106, 0.4) > 0.68:
                col = mix(col, hexc('#6a3a1a'), 0.5)   # rust
            return col, None
        if mat == 'puddle':
            if f == 'top':
                return hexc('#0a1418'), glow(hexc('#5ad0ff'), 40 if (c.i + c.j) % 5 else 120)
            return hexc('#0a1418'), None
        return HAIR[2], None
    return shade


def drain_eye_anims():
    A = {}

    def idle(t):
        p = Pose()
        p.rot('stalk', 4 * S(t, 4.0), 0, 5 * S(t, 4.0, 0.25))
        p.rot('stalk2', 6 * S(t, 4.0, 0.15), 0, 4 * S(t, 2.0))
        p.rot('eye', -6 * S(t, 4.0, 0.3), 25 * S(t, 8.0), 0)          # looking around
        p.rot('whip', 0, 15 * S(t, 2.0), 10 * S(t, 4.0))
        p.rot('whip_tip', 0, 25 * S(t, 2.0, 0.2), 0)
        return p
    A['idle'] = (idle, 8.0, True)

    def slide(t, k):
        p = idle(t * 2)
        p.rot('stalk', -10 * k)
        p.pos('stalk', 0, -0.5 * abs(S(t, 1.0)), 0)
        return p
    A['walk'] = (lambda t: slide(t, 1), 2.0, True)
    A['run'] = (lambda t: slide(t, 1.5), 2.0, True)

    def glare(t):
        # charge 0-1.0: the stalk draws back and the eye fixes, trembling | the stare lands at 1.0 s (20 t) | -1.5
        p = Pose()
        ch = track(t, [(0, 0), (0.3, 1, 'io'), (1.0, 1), (1.05, -0.5, 'out'), (1.5, 0, 'io')])
        p.rot('stalk', -12 * ch)
        p.rot('stalk2', -10 * ch)
        p.rot('eye', 15 * ch)
        tr = 1 if 0.3 < t < 1.0 else 0
        p.rot('eye', 0, 2.5 * tr * S(t, 0.1), 2 * tr * S(t, 0.08))
        k = 1 + 0.12 * max(0, ch)
        p.scl('eye', k, k, k)
        return p
    A['attack_glare'] = (glare, 1.5, False)

    def whip(t):
        # the hair lash: wind 0-.25 | crack .25-.35, contact at 0.35 s (7 t) | recoil -0.8
        p = Pose()
        p.rot('whip', 0, track(t, [(0, 0), (0.25, 80, 'io'), (0.35, -110, 'in'), (0.8, 0, 'io')]),
              track(t, [(0, 0), (0.25, 30, 'io'), (0.35, 0, 'in'), (0.8, 0, 'io')]))
        p.rot('whip_tip', 0, track(t, [(0, 0), (0.25, 40, 'io'), (0.38, -70, 'out'), (0.8, 0, 'io')]), 0)
        p.rot('stalk', 0, track(t, [(0, 0), (0.25, 15), (0.35, -15, 'in'), (0.8, 0, 'io')]), 0)
        return p
    A['attack_whip'] = (whip, 0.8, False)

    def submerge(t):
        # sinks back through the grate when hurt (loop: stays under until cleared)
        p = Pose()
        k = track(t, [(0, 0), (0.3, 1, 'in2'), (2.0, 1)])
        p.pos('stalk', 0, -14 * k, 0)
        p.scl('stalk', 1, 1 - 0.6 * k, 1)
        p.scl('eye', 1 - 0.4 * k, 1 - 0.4 * k, 1 - 0.4 * k)
        return p
    A['submerge'] = (submerge, 2.0, False)

    def spawn(t):
        p = Pose()
        k = track(t, [(0, 0), (0.3, 0), (1.0, 1, 'out')])
        p.pos('stalk', 0, -14 * (1 - k), 0)
        p.scl('stalk', 1, 0.4 + 0.6 * k, 1)
        p.rot('eye', 0, track(t, [(0, 0), (1.0, 0), (1.2, 30, 'io'), (1.4, -20, 'io'), (1.5, 0)]), 0)
        return p
    A['spawn'] = (spawn, 1.5, False)

    def death(t):
        p = Pose()
        p.rot('stalk', track(t, [(0, 0), (0.3, -15, 'out'), (0.9, 70, 'in2')]))
        p.rot('stalk2', track(t, [(0, 0), (0.9, 40, 'in2')]))
        p.scl('eye', *(1,) * 3)
        sh = track(t, [(0, 0), (0.9, 0), (1.3, 1, 'io')])
        p.scl('eye', 1 + 0.1 * sh, 1 - 0.5 * sh, 1 + 0.1 * sh)
        p.rot('whip', 0, 0, track(t, [(0, 0), (0.9, -20, 'in2')]))
        return p
    A['death'] = (death, 1.4, False)

    def face(t):
        p = Pose()
        # a twitch every two seconds: the eye darts
        d = track(t % 2.0, [(0, 0), (1.5, 0), (1.56, 1, 'out'), (1.9, 1), (2.0, 0, 'io')])
        p.rot('eye', 0, 20 * d * (1 if (t // 2) % 2 == 0 else -1), 0)
        return p
    A['face'] = (face, 4.0, True)
    return A


# ====================================================================== 7. Roppongi Lump (Grade 3)
# A heap of night-crowd flesh: lumps on lumps, mouths everywhere, one withered arm and one huge knuckle-walking fist;
# neon-pink veins of cursed energy like a district's signs seen through skin.
def build_roppongi_lump():
    m = Model('roppongi_lump', 128, 128)
    m.bone('body', 'root', (0, 8, 0))
    m.box('body', (-11, 5, -9), (22, 16, 18), 'flesh')                     # main mass
    m.box('body', (-7, 20.5, -6), (13, 6, 12), 'flesh')                    # upper lump
    m.box('body', (1, 25.5, -7), (7, 5, 7), 'flesh')                       # head lump, front left
    m.box('body', (-9, 8, 8.5), (14, 10, 4), 'flesh')                      # back lump
    m.box('body', (10.5, 7, -4), (3, 9, 9), 'flesh')                       # left flank lump
    m.box('body', (-12.5, 14, 1), (2, 6, 6), 'flesh')                      # right shoulder lump
    m.box('body', (-6, 4, -10), (9, 4, 3), 'flesh')                        # belly fold
    # mouths (teeth, glowing gullets) and eyes scattered over the faces
    m.box('body', (-8, 10, -9.6), (10, 4, 1), 'mouth', tag={'face': 'front'})
    m.box('body', (-11.6, 8, -5), (1, 3, 6), 'mouth', tag={'face': 'right'})
    m.box('body', (-4, 26.6, -3), (6, 1, 3), 'mouth', tag={'face': 'top'})
    m.box('body', (11.1, 12, -2), (3, 2, 1), 'mouth', tag={'face': 'front'})
    m.box('body', (-3, 12, 12.6), (6, 3, 1), 'mouth', tag={'face': 'back'})
    m.box('body', (2, 27, -7.6), (2, 2, 1), 'eye', tag={'s': 2})
    m.box('body', (5.5, 26.5, -7.4), (1, 1, 1), 'eye')
    m.box('body', (-6, 16, -9.6), (3, 3, 1), 'eye', tag={'s': 3})
    m.box('body', (4, 15, -9.4), (2, 2, 1), 'eye', tag={'s': 2})
    m.box('body', (-10, 18, -9.4), (1, 1, 1), 'eye')
    m.box('body', (13.6, 10, -2.5), (1, 2, 2), 'eye', tag={'face': 'left', 's': 2})
    m.box('body', (-5, 22, -6.4), (1, 1, 1), 'eye')
    # stumps
    for nm, sd, z in (('leg_l', 1, -1), ('leg_r', -1, 1)):
        m.bone(nm, 'body', (sd * 5, 6, z))
        m.box(nm, (sd * 5 - 3.5, 0, z - 3.5), (7, 7, 7), 'flesh')
        m.box(nm, (sd * 5 - 3.5, 0, z - 4.5), (7, 1, 2), 'toes')
    # the huge right arm (creature's right, -x): shoulder, forearm, fist that knuckle-walks
    m.bone('arm', 'body', (-12, 20, -2), rot=(-10, 0, 12))
    m.box('arm', (-16, 11, -5), (6, 11, 6), 'flesh')
    m.bone('arm_low', 'arm', (-13, 12, -2), rot=(-20, 0, -8))
    m.box('arm_low', (-16.5, 3, -5.5), (7, 10, 7), 'flesh')
    m.box('arm_low', (-17.5, -1, -7.5), (9, 6, 9), 'fist')
    # the withered left arm
    m.bone('arm_small', 'body', (11, 17, -5), rot=(30, 0, -20))
    m.box('arm_small', (10, 11, -6), (2, 6, 2), 'skin')
    m.box('arm_small', (9.5, 9, -7), (3, 2, 3), 'hand')
    return m


def roppongi_lump_shader():
    FL = [hexc('#2a1a20'), hexc('#4a2c34'), hexc('#6e4448'), hexc('#91605e'), hexc('#ae7e78'), hexc('#c8a096'), hexc('#dcbcb0')]
    BR = [hexc('#2a1836'), hexc('#46285a'), hexc('#644078')]
    NEON = hexc('#ff4ad8')
    TOOTH = [hexc('#8a8068'), hexc('#c8bc9c'), hexc('#ece2c6')]

    def shade(c):
        mat, f = c.mat, c.face
        t = c.cube.tag or {}
        if mat == 'eye':
            lid = ramp(FL, 0.35, c.i, c.j)
            return eye(c, hexc('#bfff4a'), lid, 'round' if t.get('s', 1) >= 3 else 'dot', t.get('face', 'front'), sclera=hexc('#e8e0cc'))
        if mat == 'mouth':
            face = t.get('face', 'front')
            if f != face:
                return ramp(FL, 0.4, c.i, c.j), None
            fw, fh = c.fw, c.fh
            if c.j == 0 or c.j == fh - 1:
                return (ramp(TOOTH, 0.7, c.i, c.j), glow(TOOTH[2], 50)) if c.i % 2 == 1 and 0 < c.i < fw - 1 else (hexc('#6a1a2a'), None)
            if c.i == 0 or c.i == fw - 1:
                return hexc('#6a1a2a'), None
            return hexc('#1a060c'), glow(hexc('#ff5040'), 150)
        if mat == 'toes' or mat == 'hand':
            if f == 'front' and c.i % 2 == 0:
                return hexc('#d8c8b0'), None
            return skin(c, FL, 110, 0.5, 0.4, 0.45), None
        if mat == 'fist':
            col = skin(c, FL, 111, 0.35, 0.45, 0.5)
            if f == 'front' and c.j < 3 and c.i % 2 == 0:
                col = FL[6]   # knuckles
            if f == 'bottom':
                col = ramp(FL, 0.2, c.i, c.j)
            return col, None
        col = skin(c, FL, 112, 0.22, 0.5, 0.5)
        if vn(c, 113, 0.18) > 0.64 and f != 'bottom':
            col = ramp(BR, val(c, 114), c.i, c.j, 0.4)
        # folds: dark creases where lumps meet
        if c.side and c.j == c.fh - 1:
            col = FL[0]
        if f != 'bottom' and veinmask(c, 115, 0.13, 0.011):
            return mix(col, NEON, 0.55), glow(NEON, 150)
        return col, None
    return shade


def roppongi_lump_anims():
    A = {}

    def idle(t):
        p = Pose()
        br = S(t, 3.0)
        p.scl('body', 1 + 0.02 * br, 1 + 0.035 * br, 1 + 0.02 * br)
        p.rot('arm', 3 * S(t, 3.0, 0.3), 0, 2 * S(t, 3.0))
        p.rot('arm_small', 10 * S(t, 1.5), 0, 8 * S(t, 0.75))
        p.rot('body', 0, 0, 1.5 * S(t, 6.0))
        return p
    A['idle'] = (idle, 6.0, True)

    def shamble(t, L, amp):
        p = Pose()
        ph = t / L
        # stump left, stump right; the fist plants between them and the mass heaves over it
        p.pos('leg_l', 0, 2 * max(0, S(ph, 1)) * amp, -2.5 * C(ph, 1) * amp)
        p.pos('leg_r', 0, 2 * max(0, -S(ph, 1)) * amp, 2.5 * C(ph, 1) * amp)
        p.rot('body', 3 * amp + 2 * S(ph, 0.5) * amp, 0, 4 * S(ph, 1) * amp)
        p.pos('body', 0, -0.8 * abs(S(ph, 1)) * amp, 0)
        p.rot('arm', -18 * S(ph, 1, 0.25) * amp)
        p.rot('arm_low', 10 * S(ph, 1, 0.25) * amp)
        p.rot('arm_small', 12 * S(ph, 2))
        return p
    A['walk'] = (lambda t: shamble(t, 1.6, 1.0), 1.6, True)
    A['run'] = (lambda t: shamble(t, 1.0, 1.4), 1.0, True)

    def slam(t):
        # antic 0-.55: the fist rises over the mass | slam .55-.7, contact at 0.7 s (14 t) | ground-press -1.0 | -1.5
        p = Pose()
        up = track(t, [(0, 0), (0.55, 1, 'io'), (0.7, -0.35, 'in'), (1.0, -0.3), (1.5, 0, 'io')])
        p.rot('arm', -150 * max(0, up) + 40 * max(0, -up), 0, -20 * max(0, up))
        p.rot('arm_low', -40 * max(0, up))
        p.rot('body', track(t, [(0, 0), (0.55, -10, 'io'), (0.7, 16, 'in'), (1.0, 14), (1.5, 0, 'io')]))
        sq = track(t, [(0, 0), (0.68, 0), (0.75, 1, 'out'), (1.1, 0, 'io')])
        p.scl('body', 1 + 0.06 * sq, 1 - 0.08 * sq, 1 + 0.06 * sq)
        return p
    A['attack_slam'] = (slam, 1.5, False)

    def split(t):
        # at half health the mass tears in two: it swells, shudders and rips
        p = Pose()
        sw = track(t, [(0, 0), (0.5, 1, 'io'), (0.7, 1), (0.8, 0, 'out')])
        p.scl('body', 1 + 0.18 * sw, 1 - 0.05 * sw, 1 + 0.1 * sw)
        p.rot('body', 0, 0, 6 * sw * S(t, 0.1))
        p.rot('arm', 0, 0, 30 * sw)
        return p
    A['split'] = (split, 0.9, False)

    def spawn(t):
        p = Pose()
        k = track(t, [(0, 0), (1.2, 1, 'out')])
        p.pos('root', 0, -20 * (1 - k), 0)
        p.scl('body', 1.1 - 0.1 * k, 0.6 + 0.4 * k, 1.1 - 0.1 * k)
        return p
    A['spawn'] = (spawn, 1.4, False)

    def death(t):
        p = Pose()
        melt = track(t, [(0, 0), (0.2, -0.1, 'out'), (1.4, 1, 'in2')])
        p.scl('body', 1 + 0.35 * melt, 1 - 0.65 * melt, 1 + 0.3 * melt)
        p.rot('arm', track(t, [(0, 0), (0.3, -40, 'out'), (1.2, 30, 'in2')]), 0, track(t, [(0, 0), (1.2, -50, 'in2')]))
        p.rot('arm_small', 0, 0, 20 * decay(t, 0.3, 3) * S(t, 0.15))
        return p
    A['death'] = (death, 1.6, False)

    def face(t):
        p = Pose()
        # the mouths chew out of step with each other: a tremor in the mass
        p.rot('body', 0, 0.8 * S(t, 0.4), 0)
        return p
    A['face'] = (face, 0.8, True)
    return A


# ====================================================================== 8. Hospital Hand (Grade 3)
# A tall, starved patient in a stained gown, head hanging on a long neck, eyes stitched shut, with arms that drag on
# the floor and can lengthen through a wall.
REACH_SEGS = 4
REACH_LEN = 12  # px per telescoping segment


def build_hospital_hand():
    m = Model('hospital_hand', 128, 128)
    m.bone('hips', 'root', (0, 20, 1))
    m.box('hips', (-3.5, 18, -1), (7, 4, 4), 'gown')
    for nm, sd in (('leg_l', 1), ('leg_r', -1)):
        m.bone(nm, 'hips', (sd * 2, 19, 1))
        m.box(nm, (sd * 2 - 1, 9, 0), (2, 11, 2), 'skin')
        low = nm + '_low'
        m.bone(low, nm, (sd * 2, 9.5, 1))
        m.box(low, (sd * 2 - 1, 1, 0.2), (2, 9, 2), 'skin')
        m.box(low, (sd * 2 - 1.5, 0, -2.5), (3, 1, 4), 'foot')
    m.bone('torso', 'hips', (0, 21, 1), rot=(32, 0, 0))
    m.box('torso', (-4, 21, -1), (8, 11, 4), 'gown')                       # gown over a ribcage
    m.box('torso', (-4.5, 15, -1.5), (9, 6, 5), 'gown', tag={'hem': 1})     # gown hem
    m.box('torso', (-1, 23, 3), (2, 9, 1), 'spine')
    m.box('torso', (-5, 30, -1), (10, 2, 4), 'skin')                       # bony shoulders
    m.bone('neck', 'torso', (0, 31, 0.5), rot=(-10, 0, 0))
    m.box('neck', (-1, 31, -0.5), (2, 8, 2), 'skin', rot=(55, 0, 0), pivot=(0, 31, 0.5))
    m.bone('head', 'neck', (0, 35.5, -6))
    m.box('head', (-3, 30.5, -9), (6, 7, 6), 'face')
    m.box('head', (-3.5, 34, -6), (7, 4, 4), 'hair')
    m.box('head', (-2, 28, -8.5), (4, 3, 1), 'hair', tag={'strand': 1})
    for nm, sd in (('arm_l', 1), ('arm_r', -1)):
        m.bone(nm, 'torso', (sd * 5, 31, 1), rot=(-8, 0, sd * 22))
        m.box(nm, (sd * 5 - 1, 18, 0), (2, 13, 2), 'skin')
        low = nm + '_low'
        m.bone(low, nm, (sd * 5, 18.5, 1), rot=(-20, 0, sd * -14))
        m.box(low, (sd * 5 - 1, 6, 0), (2, 13, 2), 'skin')
        reach = nm + '_reach'
        m.bone(reach, low, (sd * 5, 6.5, 1))
        first = None
        for k in range(1, REACH_SEGS + 1):
            seg = '%s_r%d' % (nm, k)
            m.bone(seg, reach, (sd * 5, 6.5, 1))
            c = m.box(seg, (sd * 5 - 0.75, 6.5, 0.25), (1.5, REACH_LEN, 1.5), 'tube',
                      share=first)  # hidden inside the forearm until it extends
            first = first or c
        hand = nm + '_hand'
        m.bone(hand, low, (sd * 5, 6.5, 1))
        m.box(hand, (sd * 5 - 2.5, 1.5, -1.5), (5, 5, 5), 'hand')
        for k, dx in enumerate((-2, -0.5, 1, 2.5)):
            m.box(hand, (sd * 5 + dx - 0.5, 0, -1.5 + (k % 2) * 0.5), (1, 2, 1), 'finger', rot=(-55, 0, sd * (k - 1.5) * 8),
                  pivot=(sd * 5 + dx, 1.5, -1))
    return m


def hospital_hand_shader():
    SK = [hexc('#2a3036'), hexc('#46505a'), hexc('#66727c'), hexc('#8a969e'), hexc('#aab4b8'), hexc('#c6cecf')]
    GOWN = [hexc('#2a3a40'), hexc('#3e5660'), hexc('#5a7a80'), hexc('#7a9a9c'), hexc('#9ab8b4')]
    STAIN = [hexc('#3a2a1a'), hexc('#5a3e24')]
    IV = hexc('#7af0ff')

    def shade(c):
        mat, f = c.mat, c.face
        x, y, z = c.P
        if mat == 'face':
            if f == 'front':
                u, v = fc(c)
                # eyes stitched shut: a dark seam with cross stitches; a gaping round mouth that glows
                if c.j in (2,) and c.i in (0, 1, 4, 5):
                    return hexc('#1a1a1e'), glow(IV, 120)
                if c.j in (1, 3) and c.i in (1, 4):
                    return hexc('#2a1a1a'), glow(IV, 170)
                if c.j >= 4 and 1 <= c.i <= 4 and not (c.j == 6 and c.i in (1, 4)):
                    return hexc('#080608'), glow(IV, 90 if c.j == 5 else 40)
            return skin(c, SK, 120, 0.5, 0.35, 0.6), None
        if mat == 'hair':
            if (c.cube.tag or {}).get('strand') and c.i % 2 == 1:
                return CLEAR, None
            return ramp([hexc('#0a0a0c'), hexc('#18181c'), hexc('#26262c')], 0.5 + LIGHT[f] + (G.strokes(c.P, 1, 121, 0.5) - 0.5), c.i, c.j), None
        if mat == 'gown':
            # thin hospital gown: pale teal print of tiny diamonds, brown stains blooming from the hem
            col = ramp(GOWN, 0.55 + LIGHT[f] + (vn(c, 122, 0.3) - 0.5) * 0.4 + ((c.v() - 0.5) * 0.3 if c.side else 0), c.i, c.j, 0.4)
            if c.side and (c.i + c.j * 3) % 6 == 0:
                col = mix(col, GOWN[4], 0.5)
            if vn(c, 123, 0.25) > 0.6 + (y - 15) * 0.012:
                col = ramp(STAIN, 0.5 + LIGHT[f], c.i, c.j)
            if (c.cube.tag or {}).get('hem') and c.side and c.j == c.fh - 1 and c.i % 2 == 0:
                return CLEAR, None   # ragged hem
            return col, None
        if mat == 'spine':
            return ramp(SK, 0.8 if c.j % 2 == 0 else 0.35, c.i, c.j), None
        if mat == 'tube':
            # the lengthening arm: stretched grey skin with a glowing vein running down it, like an IV line
            if c.side and c.i == 0:
                return hexc('#3a6a74'), glow(IV, 160)
            return skin(c, SK[:4], 124, 0.5, 0.3, 0.45), None
        if mat in ('hand', 'finger', 'foot'):
            col = skin(c, SK, 125, 0.5, 0.35, 0.5)
            if mat == 'finger' and c.side and c.j >= c.fh - 1:
                col = hexc('#3a2a24')   # broken nails
            return col, None
        col = skin(c, SK, 126, 0.4, 0.45)
        if f != 'bottom' and veinmask(c, 127, 0.3, 0.022):
            return mix(col, IV, 0.4), glow(IV, 160)
        return col, None
    return shade


def hospital_hand_anims():
    A = {}
    ARMS = ('arm_l', 'arm_r')

    def reach(p, nm, k, aim=-122):
        """Lengthen one arm by k (0..1): the arm swings level, the reach segments slide out, the hand rides the tip."""
        p.rot(nm, aim * min(1.0, k * 3), 0, (-14 if nm.endswith('_l') else 14) * min(1.0, k * 3))
        p.rot(nm + '_low', 20 * min(1.0, k * 3), 0, (14 if nm.endswith('_l') else -14) * min(1.0, k * 3))
        n = REACH_SEGS
        for i in range(1, n + 1):
            p.pos('%s_r%d' % (nm, i), 0, -REACH_LEN * i * k, 0)
        p.pos(nm + '_hand', 0, -REACH_LEN * n * k, 0)

    def idle(t):
        p = Pose()
        p.rot('torso', 2 * S(t, 4.0))
        p.rot('neck', 4 * S(t, 4.0, 0.2))
        p.rot('head', 0, 6 * S(t, 8.0), 5 * S(t, 4.0, 0.4))
        for nm, ph in (('arm_l', 0), ('arm_r', 0.5)):
            p.rot(nm, 3 * S(t, 4.0, ph), 0, 2 * S(t, 4.0, ph + 0.25))
            for k in range(3):
                pass
        return p
    A['idle'] = (idle, 8.0, True)

    def walk(t, L, amp):
        p = Pose()
        ph = t / L
        for nm, off in (('leg_l', 0), ('leg_r', 0.5)):
            p.rot(nm, -24 * S(ph, 1, off) * amp)
            p.rot(nm + '_low', 22 * max(0, -S(ph, 1, off + 0.12)) * amp)
        # arms drag behind, knuckles scraping: a lagging sway
        for nm, off in (('arm_l', 0.6), ('arm_r', 0.1)):
            p.rot(nm, 10 + 8 * S(ph, 1, off) * amp, 0, 0)
            p.rot(nm + '_hand', -20 + 10 * S(ph, 1, off + 0.2))
        p.pos('hips', 0, -0.7 * abs(S(ph, 0.5)) * amp, 0)
        p.rot('torso', 4 * amp + 3 * S(ph, 0.5))
        p.rot('head', 0, 0, 8 * S(ph, 1))
        return p
    A['walk'] = (lambda t: walk(t, 1.4, 1.0), 1.4, True)
    A['run'] = (lambda t: walk(t, 0.8, 1.4), 0.8, True)

    def grab(t):
        # antic 0-.5: both arms draw back, the head lifts | thrust .5-.7: the arms shoot out through anything in the way,
        # the hands close at 0.7 s (14 t) | drag back .7-1.3 | -1.6
        p = Pose()
        k = track(t, [(0, 0), (0.5, -0.05, 'io'), (0.7, 1, 'out'), (1.0, 0.9), (1.3, 0.1, 'in2'), (1.6, 0, 'io')])
        for nm in ARMS:
            reach(p, nm, max(0.0, k))
            p.rot(nm, track(t, [(0, 0), (0.5, 30, 'io'), (0.6, 0)]))
            p.rot(nm + '_hand', track(t, [(0, 0), (0.6, -40), (0.7, 30, 'out'), (1.3, 30), (1.6, 0, 'io')]))
        p.rot('torso', track(t, [(0, 0), (0.5, -15, 'io'), (0.7, 12, 'out'), (1.3, 6), (1.6, 0, 'io')]))
        p.rot('head', track(t, [(0, 0), (0.5, -35, 'io'), (0.8, -10), (1.6, 0, 'io')]))
        return p
    A['attack_grab'] = (grab, 1.6, False)

    def claw(t):
        # close range: one arm sweeps across, contact at 0.4 s (8 t)
        p = Pose()
        p.rot('arm_r', track(t, [(0, 0), (0.25, -120, 'io'), (0.4, -40, 'in'), (0.8, 0, 'io')]), 0,
              track(t, [(0, 0), (0.25, -30, 'io'), (0.4, 30, 'in'), (0.8, 0, 'io')]))
        p.rot('torso', 0, track(t, [(0, 0), (0.25, 15, 'io'), (0.4, -15, 'in'), (0.8, 0, 'io')]), 0)
        return p
    A['attack_claw'] = (claw, 0.8, False)

    def spawn(t):
        p = Pose()
        k = track(t, [(0, 0), (1.4, 1, 'out')])
        p.rot('torso', 70 * (1 - k))
        p.pos('hips', 0, -10 * (1 - k), 0)
        p.rot('neck', 40 * (1 - k))
        for nm in ARMS:
            p.rot(nm, -60 * (1 - k))
        return p
    A['spawn'] = (spawn, 1.5, False)

    def death(t):
        p = Pose()
        fall = track(t, [(0, 0), (0.6, 1, 'in2')])
        p.rot('leg_l', -70 * fall)
        p.rot('leg_r', -60 * fall)
        p.rot('leg_l_low', 110 * fall)
        p.rot('leg_r_low', 100 * fall)
        p.pos('hips', 0, -14 * fall, 0)
        p.rot('torso', track(t, [(0, 0), (0.6, 40), (1.1, 95, 'in2'), (1.2, 88, 'out')]))
        p.rot('head', track(t, [(0, 0), (1.1, 40, 'in2')]))
        for nm, sd in (('arm_l', 1), ('arm_r', -1)):
            p.rot(nm, track(t, [(0, 0), (1.1, -100, 'in2')]), 0, sd * track(t, [(0, 0), (1.1, -30, 'in2')]))
        return p
    A['death'] = (death, 1.4, False)

    def face(t):
        p = Pose()
        # fingers twitch one after another
        p.rot('arm_l_hand', 8 * max(0, S(t, 1.6)) ** 6)
        p.rot('arm_r_hand', 8 * max(0, S(t, 1.6, 0.5)) ** 6)
        return p
    A['face'] = (face, 1.6, True)
    return A


# ====================================================================== 9. Stair Crawler (Grade 3)
# A body bent backwards on all fours with a second pair of arms, its head hanging upside down with its hair on the
# floor; it runs up walls and drops on what's below.
def build_stair_crawler():
    m = Model('stair_crawler', 128, 128)
    m.bone('body', 'root', (0, 8, 0))
    m.box('body', (-4, 6, -6), (8, 4, 13), 'skin')                        # torso, belly up
    m.box('body', (-3.5, 9.5, -5), (7, 1, 6), 'ribs')                     # ribcage showing on the belly
    m.box('body', (-4.5, 5.5, 5), (9, 4, 4), 'skin')                      # hips
    m.bone('neck', 'body', (0, 8, -6))
    m.box('neck', (-1, 6.5, -10), (2, 2, 5), 'skin', rot=(-30, 0, 0), pivot=(0, 8, -6))
    m.bone('head', 'neck', (0, 6, -10))
    m.box('head', (-3, 1.5, -15), (6, 7, 6), 'face')                      # upside-down face, looks forward
    m.box('head', (-3.5, 0, -15.5), (7, 2, 7), 'hair')                    # crown of hair on the floor
    m.box('head', (-3, 0, -9.5), (6, 6, 1), 'hair', tag={'strand': 1})
    limbs = (('arm_l', 1, -4.5, 'f'), ('arm_r', -1, -4.5, 'f'), ('leg_l', 1, 6, 'b'), ('leg_r', -1, 6, 'b'),
             ('xarm_l', 1, 0.5, 'x'), ('xarm_r', -1, 0.5, 'x'))
    for nm, sd, z, kind in limbs:
        # upper limb rises up and out from the torso to a high elbow; the forearm comes down and out to the floor
        up_rot = {'f': (20, 0, sd * 45), 'b': (-20, 0, sd * 45), 'x': (5, 0, sd * 30)}[kind]
        y0 = 8
        m.bone(nm, 'body', (sd * 4, y0, z), rot=up_rot)
        ln = 9 if kind != 'x' else 7
        m.box(nm, (sd * 4 - 1, y0, z - 1), (2, ln, 2), 'skin')
        low = nm + '_low'
        lo = 15 if kind != 'x' else 8
        m.bone(low, nm, (sd * 4, y0 + ln, z), rot=(0, 0, sd * (115 if kind != 'x' else 70)))
        m.box(low, (sd * 4 - 0.75, y0 + ln, z - 0.75), (1.5, lo, 1.5), 'skin')
        m.box(low, (sd * 4 - 1.5, y0 + ln + lo, z - 1.5), (3, 2, 3), 'hand')
    return m


def stair_crawler_shader():
    SK = [hexc('#201c22'), hexc('#38323a'), hexc('#544a52'), hexc('#70646a'), hexc('#8c7e82'), hexc('#a8989a')]
    BR = [hexc('#2a1a30'), hexc('#3e2648'), hexc('#58386a')]
    RED = hexc('#ff3a3a')

    def shade(c):
        mat, f = c.mat, c.face
        if mat == 'face':
            if f == 'front':
                # upside down: mouth at the top (a long grin with teeth), eyes below it, then the brow
                if c.j in (1, 2) and 0 <= c.i <= 5:
                    if c.j == 1 and c.i % 2 == 0 or c.j == 2 and c.i % 2 == 1:
                        return hexc('#e0d8c0'), glow(hexc('#ffe0c0'), 60)
                    return hexc('#120408'), glow(RED, 160)
                if c.j == 4 and c.i in (1, 4):
                    return hexc('#ffffff'), glow(hexc('#ff4040'), 240)
                if c.j == 4 and c.i in (0, 2, 3, 5):
                    return hexc('#0e0a0c'), None
            return skin(c, SK, 130, 0.5, 0.4), None
        if mat == 'hair':
            if (c.cube.tag or {}).get('strand') and (c.i + c.j) % 3 == 0:
                return CLEAR, None
            return ramp([hexc('#060508'), hexc('#100e14'), hexc('#1c1a22')], 0.5 + LIGHT[f] + (G.strokes(c.P, 1, 131, 0.5) - 0.5), c.i, c.j), None
        if mat == 'ribs':
            if f == 'top':
                return (SK[5] if c.j % 2 == 0 else SK[1]), None
            return SK[2], None
        if mat == 'hand':
            if f == 'front' or (f == 'top' and c.j < 1):
                return hexc('#d8cbb8') if c.i % 2 == 0 else SK[3], None
            return skin(c, SK, 132, 0.5, 0.35), None
        col = skin(c, SK, 133, 0.35, 0.5)
        if vn(c, 134, 0.25) > 0.66:
            col = ramp(BR, val(c, 135), c.i, c.j)
        if f != 'bottom' and veinmask(c, 136, 0.28, 0.02):
            return mix(col, RED, 0.35), glow(RED, 110)
        return col, None
    return shade


def stair_crawler_anims():
    A = {}
    LIMBS = [('arm_l', 0.0), ('leg_r', 0.0), ('arm_r', 0.5), ('leg_l', 0.5), ('xarm_l', 0.25), ('xarm_r', 0.75)]

    def gait(p, t, L, amp):
        for nm, off in LIMBS:
            ph = (t / L + off) % 1.0
            sd = 1 if nm.endswith('_l') else -1
            sweep = (0.5 - ph) * 2 if ph < 0.5 else (ph - 0.75) * 4
            lift = 0 if ph < 0.5 else math.sin((ph - 0.5) * 2 * math.pi)
            p.rot(nm, 28 * sweep * amp, 0, sd * 16 * lift * amp)
            p.rot(nm + '_low', 0, 0, -sd * 18 * lift * amp)

    def idle(t):
        p = Pose()
        p.pos('body', 0, 0.4 * S(t, 2.0), 0)
        p.rot('neck', 4 * S(t, 4.0))
        p.rot('head', 0, 14 * S(t, 8.0), 10 * S(t, 4.0, 0.3))   # the head turns too far, slowly
        p.rot('xarm_l', 0, 10 * S(t, 2.0), 8 * S(t, 1.0))
        p.rot('xarm_r', 0, -10 * S(t, 2.0, 0.3), -8 * S(t, 1.0, 0.4))
        return p
    A['idle'] = (idle, 8.0, True)

    def walk(t):
        p = Pose()
        gait(p, t, 0.7, 1.0)
        p.pos('body', 0, 0.4 * abs(S(t, 0.35)), 0)
        p.rot('head', 0, 0, 6 * S(t, 0.7))
        return p
    A['walk'] = (walk, 0.7, True)

    def run(t):
        p = Pose()
        gait(p, t, 0.4, 1.3)
        p.pos('body', 0, 0.8 * abs(S(t, 0.2)), 0)
        p.rot('body', -5)
        p.rot('head', 0, 0, 10 * S(t, 0.4))
        return p
    A['run'] = (run, 0.4, True)

    def climb(t):
        # on a wall: the whole body pitched up against it, limbs splayed, scuttling (loop on the action controller)
        p = Pose()
        p.rot('root', -88)
        p.pos('root', 0, 6, 3)
        gait(p, t, 0.5, 1.1)
        p.rot('neck', -40)
        p.rot('head', 30)
        return p
    A['climb'] = (climb, 0.5, True)

    def pounce(t):
        # from above: it lets go, curls, and lands on the target, contact at 0.45 s (9 t) | -0.9
        p = Pose()
        curl = track(t, [(0, 0), (0.25, 1, 'io'), (0.45, -0.4, 'in'), (0.9, 0, 'io')])
        for nm, off in LIMBS:
            sd = 1 if nm.endswith('_l') else -1
            p.rot(nm, 0, 0, -sd * 40 * curl)
            p.rot(nm + '_low', 0, 0, sd * 30 * curl)
        p.pos('body', 0, track(t, [(0, 0), (0.25, 3, 'io'), (0.45, -3, 'in'), (0.9, 0, 'io')]), 0)
        p.rot('head', track(t, [(0, 0), (0.25, -30, 'io'), (0.45, 20, 'in'), (0.9, 0, 'io')]))
        return p
    A['attack_pounce'] = (pounce, 0.9, False)

    def scratch(t):
        # the extra arms rake the target, contact at 0.35 s (7 t) and 0.5 s
        p = Pose()
        for nm, sd, t0 in (('xarm_l', 1, 0.35), ('xarm_r', -1, 0.5)):
            p.rot(nm, track(t, [(0, 0), (t0 - 0.2, -50, 'io'), (t0, 40, 'in'), (t0 + 0.3, 0, 'io')]), 0,
                  sd * track(t, [(0, 0), (t0 - 0.2, 30, 'io'), (t0, -10, 'in'), (t0 + 0.3, 0, 'io')]))
        p.rot('body', 0, 0, track(t, [(0, 0), (0.3, 6, 'io'), (0.5, -6, 'io'), (0.8, 0, 'io')]))
        return p
    A['attack_scratch'] = (scratch, 0.85, False)

    def spawn(t):
        p = Pose()
        # unfolds: limbs crack outward one by one
        for i, (nm, off) in enumerate(LIMBS):
            k = track(t, [(0, 0), (0.15 * i, 0), (0.15 * i + 0.3, 1, 'back')])
            sd = 1 if nm.endswith('_l') else -1
            p.rot(nm, 0, 0, -sd * 70 * (1 - k))
        p.pos('body', 0, track(t, [(0, -8), (0.6, -8), (1.2, 0, 'out')]), 0)
        return p
    A['spawn'] = (spawn, 1.3, False)

    def death(t):
        p = Pose()
        col = track(t, [(0, 0), (0.6, 1, 'in2')])
        for nm, off in LIMBS:
            sd = 1 if nm.endswith('_l') else -1
            p.rot(nm, 0, 0, sd * 35 * col)
            p.rot(nm + '_low', 0, 0, -sd * 40 * col + 25 * decay(t, 0.6, 4) * S(t, 0.1, off))
        p.pos('body', 0, -9 * col, 0)
        p.rot('head', 0, track(t, [(0, 0), (1.0, 120, 'io')]), 0)
        return p
    A['death'] = (death, 1.3, False)

    def face(t):
        p = Pose()
        p.rot('head', 0, 0, 25 * track(t % 3.0, [(0, 0), (2.4, 0), (2.45, 1, 'out'), (2.9, 1), (3.0, 0, 'io')]))
        return p
    A['face'] = (face, 3.0, True)
    return A


# ====================================================================== 10. Bus Stop Mother (Grade 3)
# A very tall woman-shape in a long coat, neck bent too far, hair over her face, cradling a bundle with a mouth.
# She does not walk: she is simply closer every time you look back.
def build_bus_stop_mother():
    m = Model('bus_stop_mother', 128, 128)
    m.bone('skirt', 'root', (0, 22, 0))
    m.box('skirt', (-5, 0, -4), (10, 8, 8), 'coat', tag={'hem': 1})
    m.box('skirt', (-4.5, 8, -3.5), (9, 8, 7), 'coat')
    m.box('skirt', (-4, 16, -3), (8, 6, 6), 'coat')
    m.bone('torso', 'skirt', (0, 22, 0), rot=(8, 0, 0))
    m.box('torso', (-3.5, 22, -2.5), (7, 8, 5), 'coat')
    m.box('torso', (-4, 28, -3), (8, 2, 6), 'coat', tag={'collar': 1})
    m.bone('neck', 'torso', (0, 30, -0.5), rot=(28, 0, 0))
    m.box('neck', (-1, 29.5, -1.5), (2, 10, 2), 'skin')
    m.bone('head', 'neck', (0, 39, -0.5), rot=(-6, 0, 0))
    m.box('head', (-3, 38, -4), (6, 7, 6), 'face')
    m.box('head', (-3.5, 37, -4.6), (7, 9, 1), 'hair', tag={'veil': 1})   # hair hanging over the face
    m.box('head', (-3.6, 33, -4), (1, 12, 7), 'hair')
    m.box('head', (2.6, 33, -4), (1, 12, 7), 'hair')
    m.box('head', (-3.5, 37, 1.6), (7, 8, 1), 'hair')
    m.box('head', (-3, 32, -4.5), (6, 5, 1), 'hair', tag={'veil': 2})     # long ends falling to the chest
    for nm, sd in (('arm_l', 1), ('arm_r', -1)):
        m.bone(nm, 'torso', (sd * 4, 29, -0.5), rot=(-35, 0, sd * -10))
        m.box(nm, (sd * 4 - 1, 21, -1.5), (2, 9, 2), 'coat')
        low = nm + '_low'
        m.bone(low, nm, (sd * 4, 21.5, -0.5), rot=(-75, sd * 30, 0))
        m.box(low, (sd * 4 - 0.75, 13, -1.25), (1.5, 9, 1.5), 'skin')
        m.box(low, (sd * 4 - 1, 10, -1.5), (2, 3, 2), 'hand')
    m.bone('bundle', 'torso', (0, 24, -5))
    m.box('bundle', (-3, 21, -8), (6, 5, 5), 'bundle')
    m.box('bundle', (-2, 25.5, -7.5), (4, 2, 3), 'bundle', tag={'top': 1})
    m.box('bundle', (-1.5, 23, -8.6), (3, 2, 1), 'bmouth')
    m.box('bundle', (2, 22, -8.4), (1, 1, 1), 'tiny')
    return m


def bus_stop_mother_shader():
    COAT = [hexc('#0c0c10'), hexc('#16161c'), hexc('#22222a'), hexc('#30303a'), hexc('#42424e')]
    SK = [hexc('#3a3634'), hexc('#5a5450'), hexc('#7a726c'), hexc('#9a928a'), hexc('#bab2a8')]
    HAIR = [hexc('#020203'), hexc('#08080b'), hexc('#121216'), hexc('#1c1c22')]
    CLOTH = [hexc('#5a5048'), hexc('#7a6e62'), hexc('#9a8e7e'), hexc('#b4a894')]
    RED = hexc('#ff2a3a')

    def shade(c):
        mat, f = c.mat, c.face
        t = c.cube.tag or {}
        if mat == 'hair':
            st = G.strokes(c.P, 1, 140, 0.4)
            if t.get('veil') == 1 and f == 'front' and c.i == 4 and c.j == 3:
                return hexc('#ffffff'), glow(hexc('#ffe8a0'), 250)    # one eye between the strands
            if t.get('veil') == 1 and f == 'front' and c.i == 4 and c.j in (2, 4):
                return hexc('#2a2a2a'), None
            if t.get('veil') == 2 and c.side and c.j >= c.fh - 2 and c.i % 2 == 0:
                return CLEAR, None
            return ramp(HAIR, 0.45 + LIGHT[f] + (st - 0.5), c.i, c.j, 0.4), None
        if mat == 'face':
            return skin(c, SK, 141, 0.5, 0.3, 0.4), None
        if mat == 'coat':
            col = ramp(COAT, 0.5 + LIGHT[f] + (G.strokes(c.P, 1, 142, 0.8) - 0.5) * 0.6 + ((c.v() - 0.5) * 0.3 if c.side else 0), c.i, c.j, 0.45)
            if f == 'front' and abs(c.x) < 0.6 and c.cube.bone in ('skirt', 'torso'):
                col = COAT[0]            # the coat's front seam
                if (int(c.y) % 5) == 2:
                    col = hexc('#6a6058')  # buttons
            if t.get('hem') and c.side and c.j == c.fh - 1:
                return (CLEAR if c.i % 3 == 0 else COAT[0]), None
            if t.get('collar') and f == 'top':
                col = COAT[3]
            if vn(c, 143, 0.4) > 0.7 and c.side:
                col = mix(col, hexc('#2a3a4a'), 0.5)  # rain-dark patches
            return col, None
        if mat == 'bundle':
            # a wrapped blanket: folds in pale stained cloth
            fold = (int(c.x * 1.2 + c.y * 0.8) % 3 == 0)
            return ramp(CLOTH, 0.5 + LIGHT[f] + (-0.25 if fold else 0) + (vn(c, 144, 0.6) - 0.5) * 0.3, c.i, c.j, 0.4), None
        if mat == 'bmouth':
            if f == 'front':
                if c.j == 0 and c.i % 2 == 0:
                    return hexc('#e8e0cc'), glow(hexc('#ffe8e0'), 80)
                return hexc('#16040a'), glow(RED, 200)
            return CLOTH[0], None
        if mat == 'tiny':
            return hexc('#c8a898'), None
        if mat == 'hand':
            if f in ('front', 'bottom'):
                return SK[4] if c.i % 2 == 0 else SK[2], None
            return skin(c, SK, 145, 0.5, 0.35), None
        return skin(c, SK, 146, 0.4, 0.4), None
    return shade


def bus_stop_mother_anims():
    A = {}

    def idle(t):
        # utterly still but for the bundle stirring and a slow sway of the hair
        p = Pose()
        p.rot('bundle', 0, 0, 3 * S(t, 2.0))
        p.scl('bundle', 1 + 0.03 * S(t, 1.0), 1, 1)
        p.rot('head', 0, 0, 1.5 * S(t, 8.0))
        return p
    A['idle'] = (idle, 8.0, True)

    def glide(t, L, amp):
        # no legs to see: the coat sways as she glides, upper body perfectly level
        p = Pose()
        p.rot('skirt', 3 * S(t, L) * amp, 0, 2 * S(t, L, 0.25) * amp)
        p.rot('torso', -3 * S(t, L) * amp)
        p.pos('skirt', 0, 0.3 * S(t, L / 2) * amp, 0)
        return p
    A['walk'] = (lambda t: glide(t, 2.0, 1.0), 2.0, True)
    A['run'] = (lambda t: glide(t, 0.8, 1.6), 0.8, True)

    def embrace(t):
        # the arms open wide off the bundle (antic 0-.5), close around the target at 0.65 s (13 t), squeeze -1.2
        p = Pose()
        o = track(t, [(0, 0), (0.5, 1, 'io'), (0.65, -0.2, 'in'), (1.2, -0.2), (1.6, 0, 'io')])
        for nm, sd in (('arm_l', 1), ('arm_r', -1)):
            p.rot(nm, -60 * max(0, o) + 20 * max(0, -o), 0, sd * (-60 * max(0, o) + 15 * max(0, -o)))
            p.rot(nm + '_low', 60 * max(0, o))
        p.rot('torso', track(t, [(0, 0), (0.5, -8, 'io'), (0.65, 18, 'in'), (1.2, 16), (1.6, 0, 'io')]))
        p.pos('bundle', 0, 0, track(t, [(0, 0), (0.5, 2), (1.6, 0, 'io')]))
        return p
    A['attack_embrace'] = (embrace, 1.6, False)

    def wail(t):
        # the head snaps up, hair parting; the bundle's mouth opens wide and screams (from 0.6 s, 12 t, to 1.6 s)
        p = Pose()
        up = track(t, [(0, 0), (0.5, 1, 'out'), (1.6, 1), (2.0, 0, 'io')])
        p.rot('neck', -40 * up)
        p.rot('head', -55 * up, 0, 6 * up * S(t, 0.15))
        sc = 1 + 0.25 * track(t, [(0, 0), (0.55, 0), (0.65, 1, 'out'), (1.6, 1), (1.9, 0, 'io')])
        p.scl('bundle', sc, sc, sc)
        p.rot('bundle', track(t, [(0, 0), (0.6, -25, 'out'), (1.6, -25), (2.0, 0, 'io')]))
        return p
    A['attack_wail'] = (wail, 2.0, False)

    def freeze(t):
        # caught being looked at: stops dead, the head snaps a little toward the watcher (held while watched)
        p = Pose()
        p.rot('head', track(t, [(0, 0), (0.08, -12, 'out'), (0.4, -8, 'io')]), 0, track(t, [(0, 0), (0.08, 8, 'out')]))
        return p
    A['freeze'] = (freeze, 0.4, False)

    def spawn(t):
        p = Pose()
        k = track(t, [(0, 0), (1.6, 1, 'io')])
        p.scl('root', 1, 0.2 + 0.8 * k, 1)
        p.rot('neck', 60 * (1 - k))
        return p
    A['spawn'] = (spawn, 1.8, False)

    def death(t):
        # folds at the waist, the coat collapses empty; the bundle rolls out
        p = Pose()
        c = track(t, [(0, 0), (0.8, 1, 'in2')])
        p.rot('torso', 70 * c)
        p.scl('skirt', 1 + 0.15 * c, 1 - 0.75 * c, 1 + 0.15 * c)
        p.rot('neck', 30 * c)
        p.pos('bundle', 0, track(t, [(0, 0), (0.8, -6, 'in2'), (1.2, -14, 'in2')]), track(t, [(0, 0), (1.2, -6)]))
        p.rot('bundle', track(t, [(0, 0), (1.2, 90, 'in2')]))
        return p
    A['death'] = (death, 1.5, False)

    def face(t):
        p = Pose()
        k = 1 + 0.08 * max(0, S(t, 3.0)) ** 8
        p.scl('bundle', k, k, k)
        return p
    A['face'] = (face, 3.0, True)
    return A


# ====================================================================== 11. Mirror Twin (Grade 3)
# A mannequin of silvered glass with a cracked mirror for a face and shards growing out of its shoulders; it fights
# with your own last swing.
def build_mirror_twin():
    m = Model('mirror_twin', 128, 128)
    m.bone('hips', 'root', (0, 13, 0))
    m.box('hips', (-3.5, 11.5, -1.5), (7, 3, 3), 'glass')
    for nm, sd in (('leg_l', 1), ('leg_r', -1)):
        m.bone(nm, 'hips', (sd * 1.75, 12, 0))
        m.box(nm, (sd * 1.75 - 1.25, 6, -1.25), (2.5, 6.5, 2.5), 'glass')
        low = nm + '_low'
        m.bone(low, nm, (sd * 1.75, 6.5, 0))
        m.box(low, (sd * 1.75 - 1, 0, -1), (2, 6.5, 2), 'glass')
        m.box(low, (sd * 1.75 - 1, 5.5, -1.5), (2, 1, 3), 'joint')
    m.bone('torso', 'hips', (0, 14, 0))
    m.box('torso', (-3.5, 14, -1.75), (7, 9, 3.5), 'glass')
    m.box('torso', (-3, 13.5, -1.5), (6, 1, 3), 'joint')
    m.box('torso', (2, 21.5, -0.5), (2, 6, 1), 'shard', rot=(0, 0, -25), pivot=(3, 22, 0))
    m.box('torso', (1, 20, 1.5), (1, 5, 2), 'shard', rot=(30, 0, -10), pivot=(1.5, 20, 2))
    m.box('torso', (-3, 18, 1.5), (1, 4, 1), 'shard', rot=(40, 0, 15), pivot=(-2.5, 18, 2))
    m.bone('head', 'torso', (0, 23, 0))
    m.box('head', (-3, 23.5, -3), (6, 7, 6), 'glass', tag={'head': 1})
    m.box('head', (-2.5, 24, -3.6), (5, 6, 1), 'mirror')
    m.box('head', (-0.5, 23, -0.5), (1, 1, 1), 'joint')
    for nm, sd in (('arm_l', 1), ('arm_r', -1)):
        m.bone(nm, 'torso', (sd * 4.5, 22, 0))
        m.box(nm, (sd * 4.5 - 1, 15.5, -1), (2, 7, 2), 'glass')
        low = nm + '_low'
        m.bone(low, nm, (sd * 4.5, 16, 0))
        m.box(low, (sd * 4.5 - 1, 9.5, -1), (2, 6.5, 2), 'glass')
        m.box(low, (sd * 4.5 - 1, 15, -1.5), (2, 1, 3), 'joint')
        m.box(low, (sd * 4.5 - 1, 7, -1), (2, 2.5, 2), 'glass', tag={'hand': 1})
    m.box('arm_r_low', (-5, -1, -1.5), (1, 8, 3), 'shard', tag={'blade': 1})  # a blade of mirror held point down
    return m


def mirror_twin_shader():
    SIL = [hexc('#1a1e26'), hexc('#30363f'), hexc('#4c5662'), hexc('#6e7a86'), hexc('#98a4ae'), hexc('#c4ccd4'), hexc('#eef2f6')]
    CY = hexc('#9af4ff')

    def crack(c, seed, w=0.035):
        return ridge(c, seed, 0.3) < w

    def shade(c):
        mat, f = c.mat, c.face
        x, y, z = c.P
        if mat == 'mirror':
            if f != 'front':
                return SIL[1], None
            # a mirror reflecting a dark sky over a pale horizon, split by a starburst crack from a point off centre
            u, v = fc(c)
            col = mix(hexc('#2a3448'), hexc('#c8d4e0'), clamp(0.2 + v * 0.6 + 0.2))
            if c.rim():
                return SIL[0], None
            # the crack: a strike point up and left of centre with three rays
            if (c.i, c.j) in ((1, 1), (2, 2), (3, 2), (2, 3), (2, 4), (3, 1)):
                return hexc('#ffffff'), glow(CY, 230)
            return col, glow(hexc('#a0b8d0'), 70)
        if mat == 'shard':
            u, v = fc(c)
            if (c.cube.tag or {}).get('blade') and f in ('right', 'left'):
                return mix(hexc('#dfe8f0'), hexc('#5a6a7a'), (v + 1) / 2), glow(CY, 90 if c.i == 1 else 40)
            return mix(SIL[6], SIL[3], (v + 1) / 2), glow(CY, 110)
        if mat == 'joint':
            return ramp([hexc('#0a0a0e'), hexc('#16161c'), hexc('#24242c')], 0.5 + LIGHT[f], c.i, c.j), None
        # silvered glass: banded reflections running down the body (environment-like), crack lines that glow cyan
        band = math.sin(y * 0.22 + x * 0.15 + (0.9 if f in ('left', 'right') else 0)) * 0.5 + 0.5
        v = 0.3 + band * 0.45 + LIGHT[f] * 1.2 + (0.15 if f == 'top' else 0) + (vn(c, 151, 0.2) - 0.5) * 0.15
        col = ramp(SIL, v, c.i, c.j, 0.25)
        if (c.cube.tag or {}).get('hand') and f == 'front' and c.j >= c.fh - 1:
            col = SIL[1]
        if f != 'bottom' and crack(c, 150, 0.016):
            return hexc('#dffaff'), glow(CY, 170)
        return col, None
    return shade


def mirror_twin_anims():
    A = {}

    def stance(p, t):
        p.rot('arm_r', -10, 0, 8)
        p.rot('arm_r_low', -30)
        p.rot('arm_l', 5, 0, -6)

    def idle(t):
        p = Pose()
        stance(p, t)
        # it stands like you do: a slight weight shift, then the head tilts as if studying you
        p.rot('hips', 0, 0, 2 * S(t, 4.0))
        p.rot('torso', 0, 0, -2 * S(t, 4.0))
        p.rot('head', 0, 4 * S(t, 8.0), 10 * max(0, S(t, 8.0, 0.25)) ** 3)
        return p
    A['idle'] = (idle, 8.0, True)

    def walk(t, L, amp):
        p = Pose()
        stance(p, t)
        ph = t / L
        for nm, off in (('leg_l', 0), ('leg_r', 0.5)):
            p.rot(nm, -30 * S(ph, 1, off) * amp)
            p.rot(nm + '_low', 25 * max(0, -S(ph, 1, off + 0.1)) * amp)
        p.rot('arm_l', 22 * S(ph, 1) * amp)
        p.rot('arm_r', -18 * S(ph, 1) * amp)
        p.pos('hips', 0, -0.5 * abs(S(ph, 0.5)) * amp, 0)
        p.rot('torso', 4 * amp)
        return p
    A['walk'] = (lambda t: walk(t, 1.0, 1.0), 1.0, True)
    A['run'] = (lambda t: walk(t, 0.6, 1.4), 0.6, True)

    def mirror(t):
        # your swing, mirrored: wind-up 0-.3 over the left shoulder, cut .3-.42 across, contact at 0.4 s (8 t), -0.85
        p = Pose()
        p.rot('arm_r', track(t, [(0, -10), (0.3, -150, 'io'), (0.42, -20, 'in'), (0.85, -10, 'io')]), 0,
              track(t, [(0, 8), (0.3, 40, 'io'), (0.42, -20, 'in'), (0.85, 8, 'io')]))
        p.rot('arm_r_low', track(t, [(0, -30), (0.3, -40), (0.42, 0, 'in'), (0.85, -30, 'io')]))
        p.rot('torso', 0, track(t, [(0, 0), (0.3, -35, 'io'), (0.42, 30, 'in'), (0.85, 0, 'io')]), 0)
        p.rot('hips', 0, track(t, [(0, 0), (0.3, -10, 'io'), (0.42, 10, 'in'), (0.85, 0, 'io')]), 0)
        p.rot('leg_l', track(t, [(0, 0), (0.3, 10), (0.42, -25, 'in'), (0.85, 0, 'io')]))
        return p
    A['attack_mirror'] = (mirror, 0.85, False)

    def reflect(t):
        # the counter: arms cross, the face plate flashes as the blow comes back
        p = Pose()
        g = track(t, [(0, 0), (0.1, 1, 'out'), (0.4, 1), (0.6, 0, 'io')])
        p.rot('arm_l', -80 * g, 0, -30 * g)
        p.rot('arm_r', -80 * g, 0, 30 * g)
        p.rot('arm_l_low', -40 * g)
        p.rot('arm_r_low', -40 * g)
        p.pos('hips', 0, 0, 1.5 * g)
        return p
    A['reflect'] = (reflect, 0.6, False)

    def spawn(t):
        # steps out of a surface: it starts flat, edge-on, and turns to face you
        p = Pose()
        k = track(t, [(0, 0), (1.0, 1, 'out')])
        p.scl('root', 1, 1, 0.05 + 0.95 * k)
        p.rot('root', 0, 90 * (1 - k), 0)
        return p
    A['spawn'] = (spawn, 1.2, False)

    def death(t):
        p = Pose()
        p.rot('leg_l', track(t, [(0, 0), (0.4, -80, 'in2')]))
        p.rot('leg_l_low', track(t, [(0, 0), (0.4, 100, 'in2')]))
        p.rot('leg_r', track(t, [(0, 0), (0.4, -10)]))
        p.pos('hips', 0, track(t, [(0, 0), (0.4, -6, 'in2'), (0.9, -11, 'in2')]), 0)
        p.rot('torso', track(t, [(0, 0), (0.4, 15), (0.9, 85, 'in2'), (1.0, 80, 'out')]))
        p.rot('head', track(t, [(0, 0), (0.9, 30, 'in2')]), 0, track(t, [(0, 0), (0.9, 25)]))
        sh = track(t, [(0, 0), (0.9, 0), (1.1, 1, 'out')])
        p.scl('head', 1 + 0.1 * sh, 1 - 0.3 * sh, 1 + 0.1 * sh)
        return p
    A['death'] = (death, 1.3, False)

    def face(t):
        p = Pose()
        p.rot('head', 0, 0, 3 * S(t, 0.25) * max(0, S(t, 5.0)) ** 12)   # a glitch shiver every few seconds
        return p
    A['face'] = (face, 5.0, True)
    return A


# ====================================================================== 12. School Bell (Grade 3)
# An old bronze school bell walking on four children's arms; its clapper is a head on a rope, and its toll stuns.
def build_school_bell():
    m = Model('school_bell', 128, 128)
    m.bone('bell', 'root', (0, 25, 0))
    m.box('bell', (-1.5, 25, -0.5), (3, 2, 1), 'crown')
    m.box('bell', (-4, 21, -4), (8, 4, 8), 'bronze')
    m.box('bell', (-5.5, 16, -5.5), (11, 5, 11), 'bronze')
    m.box('bell', (-5, 20, -5), (10, 2, 10), 'bronze')
    m.box('bell', (-6.5, 11, -6.5), (13, 5, 13), 'bronze', tag={'band': 1})
    m.box('bell', (-7.5, 8, -7.5), (15, 3, 15), 'bronze', tag={'lip': 1})
    m.box('bell', (-6, 8.5, -6), (12, 1, 12), 'inside')
    m.bone('clapper', 'bell', (0, 20, 0))
    m.box('clapper', (-0.5, 8, -0.5), (1, 12, 1), 'rope')
    m.box('clapper', (-2.5, 2, -2.5), (5, 6, 5), 'head')
    m.box('clapper', (-2.6, 5, -2.6), (5.2, 4, 5.2), 'hair')
    limbs = (('leg_lf', 1, -1), ('leg_rf', -1, -1), ('leg_lb', 1, 1), ('leg_rb', -1, 1))
    for nm, sx, sz in limbs:
        px, pz = sx * 5.5, sz * 5.5
        yaw = math.degrees(math.atan2(sx, -sz)) if False else 0
        m.bone(nm, 'bell', (px, 9.5, pz), rot=(sz * 35, 0, sx * -35))
        m.box(nm, (px - 0.75, 1, pz - 0.75), (1.5, 9, 1.5), 'skin')
        low = nm + '_low'
        m.bone(low, nm, (px, 1.5, pz), rot=(sz * -55, 0, sx * 55))
        m.box(low, (px - 0.75, -6.5, pz - 0.75), (1.5, 8, 1.5), 'skin')
        m.box(low, (px - 1.5, -8, pz - 1.5), (3, 2, 3), 'hand')
    return m


def school_bell_shader():
    BZ = [hexc('#1e1408'), hexc('#3a2610'), hexc('#5e3e18'), hexc('#86602a'), hexc('#a8823c'), hexc('#c8a458'), hexc('#e2c882')]
    VERD = [hexc('#1e3a32'), hexc('#2e5a4a'), hexc('#4a8068'), hexc('#6aa486')]
    SK = [hexc('#3a302a'), hexc('#5a4c42'), hexc('#7e6c5e'), hexc('#a08c7a'), hexc('#c0ac98')]
    GOLD = hexc('#ffd84a')

    def shade(c):
        mat, f = c.mat, c.face
        x, y, z = c.P
        t = c.cube.tag or {}
        if mat in ('bronze', 'crown'):
            v = 0.5 + LIGHT[f] + (vn(c, 160, 0.3) - 0.5) * 0.4 + ((c.v() - 0.5) * 0.4 if c.side else 0)
            # a bright polished streak down the front-left like a highlight
            if c.side and abs(math.atan2(x, -z) - 0.5) < 0.18:
                v += 0.3
            col = ramp(BZ, v, c.i, c.j, 0.4)
            # verdigris pooling under the lips and in streaks running down
            streak = c.side and (vn(c, 161, 0.45) > 0.62 or (hash3(int(x * 2 + z * 2), 0, 0, 162) > 0.82 and c.v() > 0.3))
            if streak or (f == 'top' and vn(c, 163, 0.5) > 0.55):
                col = ramp(VERD, v - 0.1, c.i, c.j, 0.4)
            if t.get('band') and c.side and 1 <= c.j <= 3:
                # a band of cursed marks cut into the metal (abstract strokes, no real script), glowing
                k = (c.i * 5 + c.j * 3) % 7
                if c.j == 2 and k in (0, 1, 4) or c.j in (1, 3) and k in (2, 5):
                    return hexc('#2a1a08'), glow(GOLD, 200)
                return ramp(BZ, 0.3, c.i, c.j), None
            if t.get('lip') and f == 'bottom':
                return BZ[0], None
            return col, None
        if mat == 'inside':
            return hexc('#0a0604'), glow(hexc('#ff7a20'), 50)
        if mat == 'rope':
            return ramp([hexc('#2a2014'), hexc('#4a3a24'), hexc('#6a5634')], 0.5 + (0.3 if (c.j + c.i) % 2 else -0.2), c.i, c.j), None
        if mat == 'head':
            if f == 'front':
                # a child's face, eyes too wide: two glowing eyes, a small black mouth
                if c.j == 2 and c.i in (1, 3):
                    return hexc('#fff4c0'), glow(GOLD, 250)
                if c.j == 4 and c.i == 2:
                    return hexc('#100406'), glow(hexc('#ff4a2a'), 120)
            return skin(c, SK, 164, 0.5, 0.35, 0.55), None
        if mat == 'hair':
            if f == 'front' and c.j >= 1:
                return CLEAR, None
            if f == 'bottom':
                return CLEAR, None
            if c.side and c.j >= c.fh - 1 and c.i % 2 == 0:
                return CLEAR, None
            return ramp([hexc('#0a0806'), hexc('#1a140e'), hexc('#2a2016')], 0.5 + LIGHT[f], c.i, c.j), None
        if mat == 'hand':
            if f in ('front', 'bottom'):
                return SK[4] if c.i % 2 == 0 else SK[2], None
            return skin(c, SK, 165, 0.5, 0.35, 0.55), None
        col = skin(c, SK, 166, 0.4, 0.4)
        return col, None
    return shade


def school_bell_anims():
    A = {}
    LEGS = [('leg_lf', 0.0), ('leg_rb', 0.0), ('leg_rf', 0.5), ('leg_lb', 0.5)]

    def gait(p, t, L, amp):
        for nm, off in LEGS:
            ph = (t / L + off) % 1.0
            sx = 1 if nm[4] == 'l' else -1
            sweep = (0.5 - ph) * 2 if ph < 0.5 else (ph - 0.75) * 4
            lift = 0 if ph < 0.5 else math.sin((ph - 0.5) * 2 * math.pi)
            p.rot(nm, -30 * sweep * amp, 0, -sx * 14 * lift * amp)
            p.rot(nm + '_low', 20 * lift * amp)

    def idle(t):
        p = Pose()
        p.rot('bell', 1.5 * S(t, 4.0), 0, 2 * S(t, 4.0, 0.25))
        p.rot('clapper', -2 * S(t, 4.0, 0.1), 0, -4 * S(t, 4.0, 0.35))   # the head hangs, swinging a little late
        p.pos('bell', 0, -0.3 * S(t, 2.0), 0)
        return p
    A['idle'] = (idle, 4.0, True)

    def walk(t):
        p = Pose()
        gait(p, t, 1.0, 1.0)
        p.rot('bell', 3 * S(t, 0.5), 0, 4 * S(t, 1.0))
        p.rot('clapper', -4 * S(t, 0.5, 0.15), 0, -8 * S(t, 1.0, 0.15))
        return p
    A['walk'] = (walk, 1.0, True)

    def run(t):
        p = Pose()
        gait(p, t, 0.6, 1.3)
        p.rot('bell', 8 + 4 * S(t, 0.3), 0, 6 * S(t, 0.6))
        p.rot('clapper', -10, 0, -12 * S(t, 0.6, 0.15))
        return p
    A['run'] = (run, 0.6, True)

    def toll(t):
        # antic 0-.9: legs brace, the bell heaves back | swing .9-1.0: the clapper head strikes the lip at 1.0 s (20 t):
        # the toll (stun) | rings on, two smaller swings with the clapper striking each side | settle -2.2
        p = Pose()
        sw = track(t, [(0, 0), (0.9, -28, 'io'), (1.0, 24, 'in'), (1.35, -14, 'io'), (1.7, 9, 'io'), (2.0, -3, 'io'), (2.2, 0, 'io')])
        p.rot('bell', 0, 0, sw)
        p.rot('clapper', 0, 0, -sw * 1.6)
        p.pos('bell', 0, track(t, [(0, 0), (0.9, -1.5, 'io'), (1.0, 0.5, 'out'), (2.2, 0, 'io')]), 0)
        for nm, off in LEGS:
            sx = 1 if nm[4] == 'l' else -1
            p.rot(nm, 0, 0, -sx * track(t, [(0, 0), (0.9, 15, 'io'), (1.0, -10, 'out'), (2.2, 0, 'io')]))
        return p
    A['attack_toll'] = (toll, 2.2, False)

    def bite(t):
        # the clapper head lunges out from under the rim and bites, contact at 0.4 s (8 t) | -0.9
        p = Pose()
        p.rot('clapper', track(t, [(0, 0), (0.25, 20, 'io'), (0.4, -55, 'in'), (0.6, -45), (0.9, 0, 'io')]))
        p.rot('bell', track(t, [(0, 0), (0.25, -6, 'io'), (0.4, 10, 'in'), (0.9, 0, 'io')]))
        return p
    A['attack_bite'] = (bite, 0.9, False)

    def spawn(t):
        p = Pose()
        k = track(t, [(0, 0), (0.6, 1, 'in2')])
        p.pos('bell', 0, 30 * (1 - k), 0)                               # drops into place
        sq = track(t, [(0, 0), (0.6, 0), (0.7, 1, 'out'), (1.0, 0, 'io')])
        p.scl('bell', 1 + 0.06 * sq, 1 - 0.1 * sq, 1 + 0.06 * sq)
        p.rot('clapper', 0, 0, 20 * decay(t, 0.6, 4) * S(t, 0.3))
        return p
    A['spawn'] = (spawn, 1.4, False)

    def death(t):
        p = Pose()
        fold = track(t, [(0, 0), (0.5, 1, 'in2')])
        for nm, off in LEGS:
            sx = 1 if nm[4] == 'l' else -1
            p.rot(nm, 0, 0, sx * 40 * fold)
            p.rot(nm + '_low', -50 * fold)
        p.pos('bell', 0, -8 * fold, 0)
        p.rot('bell', 0, 0, track(t, [(0, 0), (0.5, 0), (1.0, 70, 'in2'), (1.15, 62, 'out'), (1.3, 66, 'io')]))
        p.rot('clapper', 0, 0, track(t, [(0, 0), (1.0, -50, 'in2')]))
        return p
    A['death'] = (death, 1.4, False)

    def face(t):
        p = Pose()
        p.rot('clapper', 0, 10 * S(t, 6.0), 0)  # the head turns to look about
        return p
    A['face'] = (face, 6.0, True)
    return A


# ====================================================================== main
SMALL, LARGE = 40, 120
JOBS = {
    'fly_head': lambda: write_curse(build_fly_head(), fly_head_shader(), fly_head_anims(), SMALL),
    'crawling_mouth': lambda: write_curse(build_crawling_mouth(), crawling_mouth_shader(), crawling_mouth_anims(), SMALL),
    'grass_lurker': lambda: write_curse(build_grass_lurker(), grass_lurker_shader(), grass_lurker_anims(), SMALL),
    'jar_head': lambda: write_curse(build_jar_head(), jar_head_shader(), jar_head_anims(), SMALL),
    'lamp_moth': lambda: write_curse(build_lamp_moth(), lamp_moth_shader(), lamp_moth_anims(), SMALL),
    'drain_eye': lambda: write_curse(build_drain_eye(), drain_eye_shader(), drain_eye_anims(), SMALL),
    'roppongi_lump': lambda: write_curse(build_roppongi_lump(), roppongi_lump_shader(), roppongi_lump_anims(), LARGE),
    'hospital_hand': lambda: write_curse(build_hospital_hand(), hospital_hand_shader(), hospital_hand_anims(), LARGE),
    'stair_crawler': lambda: write_curse(build_stair_crawler(), stair_crawler_shader(), stair_crawler_anims(), LARGE),
    'bus_stop_mother': lambda: write_curse(build_bus_stop_mother(), bus_stop_mother_shader(), bus_stop_mother_anims(), LARGE),
    'mirror_twin': lambda: write_curse(build_mirror_twin(), mirror_twin_shader(), mirror_twin_anims(), LARGE),
    'school_bell': lambda: write_curse(build_school_bell(), school_bell_shader(), school_bell_anims(), LARGE),
}


def main():
    only = os.environ.get('ONLY')
    for name, job in JOBS.items():
        if not only or name in only.split(','):
            job()


if __name__ == '__main__':
    main()
