#!/usr/bin/env python3
"""M5 (m5-c) art, drawn here from scratch (no copied art, no likenesses):
- technique-bar icons for Blood Manipulation, Disaster Flames and Idle Transfiguration (16x16, gen_move_icons style),
- the Blood Pack item texture,
- the Transfigured Human (GeckoLib: one grotesque body, three skins from what it was) and the Polymorphic Soul Isomer
  (a fleshy missile of fused bodies), with their clips.
Usage: python3 tools/art/gen_m5c.py   (writes into src/main/resources/assets/jjkcraft)"""
import json, math, os, sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import gen_shikigami as G  # noqa: E402
from gen_shikigami import Model, Pose, track, S, C, hexc, mix, ramp, vnoise, hash3, clamp  # noqa: E402

ASSETS = G.ASSETS
_argv = sys.argv
sys.argv = [sys.argv[0]]
import gen_move_icons as I  # noqa: E402  (Canvas, outline, palettes helpers)
sys.argv = _argv
CLEAR = (0, 0, 0, 0)


def out(*p):
    f = os.path.join(ASSETS, *p)
    os.makedirs(os.path.dirname(f), exist_ok=True)
    return f


# ====================================================================== icons
hx = I.hx
BM = dict(deep=hx('#3A0008'), mid=hx('#7A0010'), hi=hx('#FF2A3D'), pink=hx('#FF6A7A'), spec=hx('#FFD0D6'))
DF = dict(char=hx('#2A1208'), ember=hx('#C22A00'), orange=hx('#FF6A00'), yellow=hx('#FFD23F'), red=hx('#FF3A00'), ash=hx('#3B3B3B'), soot=hx('#1E1A18'))
IT = dict(flesh=hx('#C98E7A'), fd=hx('#8A5246'), fl=hx('#E8B8A8'), stitch=hx('#3B1F1F'), soul=hx('#5BE3D3'), sd=hx('#1E7F7A'),
          bone=hx('#E4D8C0'), boned=hx('#9C8E74'))
ICONS = {}


def icon(fn):
    ICONS[fn.__name__] = fn
    return fn


def blood_ball(c, cx, cy, r):
    c.sphere(cx, cy, r, [BM['deep'], BM['mid'], BM['mid'], BM['hi']])
    c.put(cx - r * 0.35, cy - r * 0.4, BM['spec'])


@icon
def piercing_blood():
    c = I.Canvas()
    for i in range(14):  # the beam, diagonal, dense core
        x, y = 2 + i * 0.95, 13 - i * 0.95
        c.disk(x, y, 1.1, BM['mid'])
    for i in range(14):
        c.put(2 + i * 0.95, 13 - i * 0.95, BM['deep'] if i % 3 else BM['hi'])
    for a in range(10):  # muzzle ring
        t = a / 10 * math.tau
        c.put(4 + 2.4 * math.cos(t) * 0.7 + 2.4 * math.sin(t) * 0.7 * 0.3, 11 + 2.4 * math.sin(t) * 0.7, BM['pink'])
    blood_ball(c, 3.2, 12.6, 2.2)
    c.put(14, 1, BM['spec']); c.put(13, 2, BM['hi'])
    c.outline()
    return c


@icon
def slicing_exorcism():
    c = I.Canvas()
    for (cx, cy, s) in ((5.5, 6, 1), (10.5, 10, -1)):
        for i in range(60):
            t = i / 60 * math.tau
            x, y = cx + 4.2 * math.cos(t), cy + 1.9 * math.sin(t) + s * 0.6 * math.cos(t)
            c.disk(x, y, 0.75, BM['mid'])
        for i in range(60):
            t = i / 60 * math.tau
            c.put(cx + 4.2 * math.cos(t), cy + 1.9 * math.sin(t) + s * 0.6 * math.cos(t) - 0.6, BM['hi'] if i % 7 == 0 else None)
        c.put(cx + 3.2, cy - 1.5, BM['spec'])
    c.outline()
    return c


@icon
def flowing_red_scale():
    c = I.Canvas()
    c.grid(['....oooo....', '...ooooooo..', '...ooooooo..', '....ooooo...', '.....ooo....', '...ooooooo..', '..ooooooooo.',
            '..ooooooooo.', '..ooo.oo.ooo', '..ooo.oo.ooo', '..oo..oo..oo', '..oo..oo..oo'], {'o': BM['mid']}, 2, 2)
    for p in ((5, 9), (6, 10), (6, 11), (10, 9), (9, 10), (9, 11), (7, 4), (8, 5), (4, 12), (11, 12), (5, 8), (10, 8), (7, 7), (8, 8)):
        c.put(p[0], p[1], BM['pink'])
    for p in ((3, 1), (12, 2), (2, 6), (13, 7)):
        c.put(p[0], p[1], BM['mid'])
    c.outline()
    return c


@icon
def supernova():
    c = I.Canvas()
    for k in range(6):
        t = k / 6 * math.tau
        blood_ball(c, 8 + 5.2 * math.cos(t), 8 + 4.2 * math.sin(t), 1.8)
    for k in range(8):
        t = k / 8 * math.tau + 0.3
        c.line(8 + 1.2 * math.cos(t), 8 + 1.2 * math.sin(t), 8 + 2.6 * math.cos(t), 8 + 2.6 * math.sin(t), BM['hi'])
    c.outline()
    return c


@icon
def ember_insects():
    c = I.Canvas()
    for (x, y) in ((4, 4), (11, 5), (6, 11), (12, 12)):
        c.disk(x, y, 1.6, DF['ember'])
        c.disk(x + 0.3, y + 0.3, 0.9, DF['orange'])
        c.put(x - 1, y - 2, DF['yellow']); c.put(x + 1, y - 2, DF['yellow'])
        c.line(x - 2.5, y + 2.5, x - 1, y + 1, DF['red'])
    c.put(8, 8, DF['yellow'])
    c.outline()
    return c


@icon
def volcano():
    c = I.Canvas()
    c.grid(['......yy......', '.....yooy.....', '....oorroo....', '.....cccc.....', '....cccccc....', '...ccocccc....',
            '..ccccccocc...', '.ccccoccccccc.', 'cccccccccoccc.'], {'y': DF['yellow'], 'o': DF['orange'], 'r': DF['red'], 'c': DF['char']}, 1, 5)
    for p in ((7, 1), (5, 2), (10, 2), (8, 3)):
        c.put(p[0], p[1], DF['ash'])
    c.outline()
    return c


@icon
def flame_breath():
    c = I.Canvas()
    for i in range(12):
        r = 0.6 + i * 0.42
        x = 2.5 + i * 1.05
        col = DF['yellow'] if i < 3 else DF['orange'] if i < 7 else DF['red']
        c.disk(x, 8 + math.sin(i * 0.9) * 0.6, r, col)
    for i in range(5):
        c.disk(3 + i * 1.6, 8, 0.5, DF['yellow'])
    c.outline()
    return c


@icon
def maximum_meteor():
    c = I.Canvas()
    for i in range(7):
        c.disk(11.5 - i * 0.9, 4.5 - i * 0.6, 3.2 - i * 0.35, DF['soot'] if i > 3 else DF['red'])
    c.sphere(6, 10, 4.6, [DF['char'], DF['char'], DF['ember'], DF['orange']])
    for p in ((4, 9), (5, 11), (7, 12), (6, 8), (3, 12)):
        c.put(p[0], p[1], DF['yellow'])
    c.outline()
    return c


def hand_icon(c, ox, oy, col, hi):
    c.grid(['.x.x.x.', '.x.x.x.', '.x.x.xx', 'xxxxxxx', 'xxxxxx.', '.xxxxx.', '..xxx..'], {'x': col}, ox, oy)
    c.put(ox + 3, oy + 4, hi)


@icon
def soul_touch():
    c = I.Canvas()
    c.disk(8, 8, 6.5, IT['sd'])
    c.disk(8, 8, 5.2, (0, 0, 0, 0))
    hand_icon(c, 4, 4, IT['flesh'], IT['soul'])
    for a in range(16):
        t = a / 16 * math.tau
        c.put(8 + 6 * math.cos(t), 8 + 6 * math.sin(t), IT['soul'])
    c.outline()
    return c


@icon
def transfigured_humans():
    c = I.Canvas()
    c.grid(['....ff......', '...ffff.....', '...fsff.....', '....ff......', '..ffffff....', '.ffffffff...', 'ff.ffff.f...',
            'f..ffff..f..', 'f..ffff..ff.', 'f..f..f...f.', 'ff.f..f...ff', '...f..f....f'], {'f': IT['flesh'], 's': IT['stitch']}, 2, 2)
    c.line(6, 7, 6, 11, IT['stitch'])
    c.put(5, 4, IT['soul'])
    c.outline()
    return c


@icon
def polymorphic_soul_isomer():
    c = I.Canvas()
    c.sphere(9, 8, 4.2, [IT['fd'], IT['flesh'], IT['flesh'], IT['fl']])
    for k in range(4):
        y = 5 + k * 2.2
        c.line(1, y + 0.5, 5, y, IT['flesh'])
        c.put(1, y + 0.5, IT['fd'])
    c.line(11, 6, 12, 10, IT['stitch'])
    c.put(12, 7, IT['soul']); c.put(8, 9, IT['stitch'])
    c.outline()
    return c


@icon
def body_repel():
    c = I.Canvas()
    c.grid(['...ff....', '...ff....', '..ffff...', '.ffffff..', '.f.ff.f..', '.f.ff.ff.', '...ff..ff', '..f..f..f', '..f..f...'],
           {'f': IT['flesh']}, 1, 4)
    c.line(9, 10, 15, 1, IT['bone'])
    c.line(10, 10, 15, 2, IT['boned'])
    c.outline()
    return c


@icon
def instant_spirit_body():
    c = I.Canvas()
    c.grid(['.b..b..b.', '..bffffb..', '..fffff...', '.fsfffsf..', 'fffffffff.', 'ff.fsf.ff.', 'b..fff..b.', '...f.f....', '..ff.ff...'],
           {'f': IT['fd'], 'b': IT['bone'], 's': IT['soul']}, 3, 3)
    c.line(6, 8, 10, 8, IT['soul'])
    c.outline()
    return c


def write_icons():
    d = out('textures', 'gui', 'move', 'x.png').rsplit('/', 1)[0]
    for name, fn in ICONS.items():
        fn().image().save(os.path.join(d, name + '.png'))
    # Blood Pack item: a soft pouch of blood with a tied neck and a wet highlight
    c = I.Canvas()
    c.grid(['......tt......', '.....tttt.....', '......cc......', '....cmmmmc....', '...cmmmmmmc...', '..cmmmmmmmmc..', '..cmmmmmmhmc..',
            '..cmmmmmmhhc..', '..cmmmmmmmmc..', '..cdmmmmmmdc..', '...cddmmddc...', '....cccccc....'],
           {'t': hx('#C8B89A'), 'c': hx('#E6D8D0'), 'm': BM['mid'], 'd': BM['deep'], 'h': BM['hi']}, 1, 2)
    c.put(9, 7, BM['spec'])
    c.outline()
    c.image().save(out('textures', 'item', 'blood_pack.png'))
    with open(out('models', 'item', 'blood_pack.json'), 'w') as f:
        json.dump({'parent': 'minecraft:item/generated', 'textures': {'layer0': 'jjkcraft:item/blood_pack'}}, f, indent=2)
    print('m5-c icons:', len(ICONS), '+ blood_pack')


# ====================================================================== Transfigured Human
LIGHT = {'top': 0.16, 'bottom': -0.3, 'front': 0.0, 'back': -0.07, 'left': -0.03, 'right': -0.03}


def vn(c, seed, sc=0.3):
    x, y, z = c.P
    return vnoise(x * sc, y * sc, z * sc, seed)


def val(c, seed, amp=0.55, base=0.52, grad=0.28):
    v = base + LIGHT[c.face] + (vn(c, seed) - 0.5) * amp
    if c.side:
        v += (c.v() - 0.5) * grad
    return v


def build_human():
    m = Model('transfigured_human', 64, 64)
    m.bone('body', 'root', (0, 13, 0))
    m.box('body', (-4.5, 13, -2.5), (9, 10, 5), 'torso')
    m.box('body', (-3.5, 13.5, -3.5), (7, 5, 1), 'belly')
    m.box('body', (-3.5, 19, 2.5), (6, 5, 2), 'hump')
    m.box('body', (-5.5, 20, -2), (2, 3, 4), 'skin')                       # swollen right shoulder
    for k, y in enumerate((15.5, 17.5, 19.5)):
        m.box('body', (-0.5, y, 4.4 if y > 18 else 2.4), (1, 1, 1), 'bone')  # spine knuckles
    m.bone('head', 'body', (0, 22.5, -1))
    m.box('head', (-3.5, 21.5, -6), (7, 7, 7), 'head')
    m.box('head', (0.6, 24.5, -6.6), (3, 3, 1), 'eye', tag={'big': 1})     # the one huge eye (creature's left)
    m.box('head', (-2.8, 25.5, -6.3), (1, 1, 1), 'eye')                    # the small one
    m.box('head', (-1.2, 21.6, -6.5), (2, 5, 1), 'mouth')                  # vertical mouth
    m.box('head', (-4.3, 23, -4), (1, 3, 3), 'skin')                       # lump on the right temple
    m.bone('arm_r', 'body', (-5.5, 22, 0))
    m.box('arm_r', (-8, 14, -1.5), (3, 8, 3), 'skin')
    m.bone('fore_r', 'arm_r', (-6.5, 14.5, 0))
    m.box('fore_r', (-8.25, 4.5, -2), (3.5, 10, 3.5), 'skin')
    m.box('fore_r', (-9, 0.5, -3), (5, 4.5, 5), 'fist')                    # the knuckle club
    m.box('fore_r', (-8.5, 1, -3.6), (1, 2, 1), 'nail')
    m.box('fore_r', (-6.5, 1, -3.6), (1, 2, 1), 'nail')
    m.bone('arm_l', 'body', (4.5, 21, 0))
    m.box('arm_l', (4.5, 15, -1.25), (2.5, 6, 2.5), 'skin')
    m.box('arm_l', (4.6, 13, -2), (2.4, 2, 3), 'hand')
    m.box('arm_l', (4.8, 11.5, -2.2), (0.8, 1.6, 0.8), 'finger')
    m.box('arm_l', (6.0, 11.2, -2.2), (0.8, 1.9, 0.8), 'finger')
    m.box('arm_l', (5.4, 11.8, -0.6), (0.8, 1.3, 0.8), 'finger')
    for side, x0 in (('l', 0.5), ('r', -3.7)):
        m.bone('leg_' + side, 'body', (x0 + 1.6, 13, 0))
        m.box('leg_' + side, (x0, 6.5, -1.5), (3.2, 7, 3), 'leg')
        m.bone('shin_' + side, 'leg_' + side, (x0 + 1.6, 6.5, 0))
        m.box('shin_' + side, (x0 + 0.3, 0, -1.2), (2.6, 6.5, 2.6), 'leg')
        m.box('shin_' + side, (x0, 0, -2.6), (3.2, 1.2, 1.6), 'foot')
    return m


def human_shader(kind):
    if kind == 'villager':
        SK = [hexc('#5A3028'), hexc('#7E4A3C'), hexc('#A8705E'), hexc('#C98E7A'), hexc('#DCA690'), hexc('#E8B8A8')]
        CLOTH = [hexc('#3A2618'), hexc('#5A3C24'), hexc('#7A5432')]
    elif kind == 'zombie':
        SK = [hexc('#3A3A2A'), hexc('#566048'), hexc('#7A8260'), hexc('#9E9A78'), hexc('#B8A88A'), hexc('#C9B29A')]
        CLOTH = [hexc('#1E2A3A'), hexc('#2E3E54'), hexc('#40566E')]
    else:
        SK = [hexc('#5A5048'), hexc('#7E7464'), hexc('#A89C88'), hexc('#C8BCA6'), hexc('#DCD2BE'), hexc('#ECE4D4')]
        CLOTH = None
    STITCH = hexc('#3B1F1F')
    SOUL = hexc('#5BE3D3')
    BONE = [hexc('#9C8E74'), hexc('#C8BCA0'), hexc('#E4D8C0')]

    def shade(c):
        mat, f = c.mat, c.face
        x, y, z = c.P
        if mat == 'eye':
            if f != 'front':
                return ramp(SK, val(c, 3), c.i, c.j, 0.4), None
            big = (c.cube.tag or {}).get('big')
            if big:
                u, v = (c.i + 0.5) / c.fw * 2 - 1, (c.j + 0.5) / c.fh * 2 - 1
                if abs(u) < 0.34 and abs(v) < 0.34:
                    return hexc('#0A0606'), (SOUL[0], SOUL[1], SOUL[2], 90)
                if abs(u) + abs(v) < 1.1:
                    return hexc('#7FD8CC'), (SOUL[0], SOUL[1], SOUL[2], 140)
                return hexc('#E8DED0'), None
            return hexc('#0A0606'), (SOUL[0], SOUL[1], SOUL[2], 120)
        if mat == 'mouth':
            if f != 'front':
                return ramp(SK, val(c, 5) - 0.1, c.i, c.j, 0.4), None
            if c.i == 0 or c.i == c.fw - 1:
                return hexc('#E4DCC8'), None   # teeth down both edges of the slit
            return hexc('#2A0A0E'), (hexc('#6E2A2E')[0], hexc('#6E2A2E')[1], hexc('#6E2A2E')[2], 70)
        if mat == 'bone' or mat == 'nail':
            return ramp(BONE, 0.5 + LIGHT[f], c.i, c.j), None
        col = ramp(SK, val(c, 7 if mat != 'fist' else 9), c.i, c.j, 0.45)
        # cloth left over from what it was
        if CLOTH and mat in ('torso', 'leg', 'belly') and (y < 16 or mat == 'leg') and vn(c, 31, 0.5) > 0.35:
            col = ramp(CLOTH, val(c, 13, 0.4), c.i, c.j, 0.4)
        if kind == 'skeleton' and mat == 'torso' and f in ('left', 'right') and int(y) % 2 == 0:
            col = ramp(BONE, 0.6, c.i, c.j)  # ribs showing through
        if kind == 'zombie' and vn(c, 41, 0.4) > 0.68:
            col = mix(col, hexc('#3A4A2E'), 0.5)
        # stitched seams: down the chest, round the neck, across the shoulder, round the long arm
        seam = ((mat == 'torso' and f == 'front' and abs(x) < 0.6) or (mat == 'head' and abs(y - 22) < 0.6 and f != 'top')
                or (mat == 'skin' and c.cube.bone == 'arm_r' and abs(y - 18) < 0.5) or (mat == 'head' and f == 'top' and abs(x + z * 0.5) < 0.6))
        if seam:
            if (c.j + c.i) % 2 == 0:
                return STITCH, (SOUL[0], SOUL[1], SOUL[2], 55)
            return mix(col, STITCH, 0.4), None
        if (mat == 'torso' and f == 'front' and abs(abs(x) - 1.2) < 0.4 and int(y * 2) % 3 == 0):
            return STITCH, None      # stitch crossbars
        if vn(c, 17, 0.6) > 0.72:
            col = mix(col, hexc('#6E2A2E'), 0.35)  # raw patches
        return col, None
    return shade


def human_anims():
    A = {}

    def breathe(p, t, k=1.0):
        p.rot('body', 18 + 2 * k * S(t, 2.4), 0, 2 * S(t, 4.8))
        p.rot('head', -14 + 3 * S(t, 2.4, 0.3), 6 * S(t, 6.1), 8 + 4 * S(t, 3.7))
        p.rot('arm_r', -6 + 3 * S(t, 2.4, 0.5), 0, 4 + 2 * S(t, 3.1))
        p.rot('fore_r', -8)
        p.rot('arm_l', -20 + 4 * S(t, 2.0), 0, -10)
        p.rot('leg_l', -18)
        p.rot('shin_l', 22)
        p.rot('leg_r', -14)
        p.rot('shin_r', 18)

    def idle(t):
        p = Pose()
        breathe(p, t)
        tw = 1 if (t % 2.4) < 0.08 else 0  # a twitch every few seconds
        p.rot('head', -14, 6 * S(t, 6.1), 8 + 14 * tw)
        return p
    A['idle'] = (idle, 4.8, True)

    def gait(t, period, swing, k):
        p = Pose()
        breathe(p, t, 0.5)
        ph = (t / period) * 2 * math.pi
        p.rot('leg_l', -18 + swing * math.sin(ph))
        p.rot('shin_l', 22 + 18 * max(0, -math.sin(ph)))
        p.rot('leg_r', -14 - swing * 0.8 * math.sin(ph))
        p.rot('shin_r', 18 + 14 * max(0, math.sin(ph)))
        p.rot('body', 20 + 4 * k, 6 * math.sin(ph), 5 * math.sin(ph))
        p.pos('body', 0, -0.6 * abs(math.sin(ph)), 0)
        p.rot('arm_r', -10 - 10 * k + 6 * math.sin(ph + 1), 0, 6)   # the long arm drags along
        p.rot('arm_l', -20 - 25 * math.sin(ph), 0, -12)
        return p
    A['walk'] = (lambda t: gait(t, 1.2, 22, 0), 1.2, True)
    A['run'] = (lambda t: gait(t, 0.7, 32, 1), 0.7, True)

    def summon(t):
        # crumpled on the ground, the flesh pulls itself up and the long arm unrolls (0.8 s)
        p = Pose()
        k = track(t, [(0, 0), (0.55, 1, 'io'), (0.8, 1)])
        breathe(p, t, k)
        p.rot('body', 18 + (1 - k) * 60, (1 - k) * 25, (1 - k) * -20)
        p.pos('body', 0, -(1 - k) * 8, 0)
        p.scl('body', 1 + 0.15 * math.sin(t * 18) * (1 - k), 0.6 + 0.4 * k, 1 + 0.15 * math.cos(t * 15) * (1 - k))
        p.rot('arm_r', -6 - (1 - k) * 80, 0, 4 + (1 - k) * 40)
        p.rot('head', -14 - (1 - k) * 40, (1 - k) * 60, 8)
        return p
    A['summon'] = (summon, 0.8, False)

    def attack(t):
        # the long arm goes up and back (0-0.3 s), slams down at 0.4 s (contact tick 8), recovers by 0.8 s
        p = Pose()
        breathe(p, t, 0.3)
        up = track(t, [(0, 0), (0.3, 1, 'io'), (0.4, -0.25, 'in2'), (0.5, -0.3), (0.8, 0, 'io')])
        p.rot('arm_r', -6 - 160 * max(0, up) + 50 * min(0, up) * -1, 0, 4 + 10 * max(0, up))
        p.rot('fore_r', -8 - 30 * max(0, up))
        p.rot('body', 18 - 14 * max(0, up) + 30 * max(0, -up) * 3, 0, 0)
        p.rot('head', -14 + 10 * max(0, up), 0, 8)
        return p
    A['attack'] = (attack, 0.8, False)

    def dispel(t):
        # folds into a ball of flesh and sinks into the pool (0.6 s)
        p = Pose()
        k = track(t, [(0, 0), (0.45, 1, 'io'), (0.6, 1)])
        breathe(p, t, 1 - k)
        p.rot('body', 18 + 70 * k, 30 * k, 0)
        p.pos('body', 0, -9 * k, 0)
        p.scl('body', 1 - 0.55 * k, 1 - 0.65 * k, 1 - 0.55 * k)
        p.rot('arm_r', -6 - 100 * k, 0, 60 * k)
        p.rot('arm_l', -20 - 90 * k, 0, -50 * k)
        return p
    A['dispel'] = (dispel, 0.6, False)
    return A


# ====================================================================== Soul Isomer
def build_isomer():
    m = Model('soul_isomer', 64, 64)
    m.bone('core', 'root', (0, 8, 0))
    m.box('core', (-4.5, 3.5, -4.5), (9, 9, 9), 'mass')
    m.box('core', (-6, 6, -2), (2, 5, 5), 'mass')
    m.box('core', (4, 4.5, -1), (2.5, 4, 4), 'mass')
    m.box('core', (-3, 11.5, -2), (5, 2, 5), 'mass')
    m.box('core', (-3, 5, -5.5), (6, 4, 1), 'mouth')
    m.box('core', (1.5, 9.5, -5.2), (2, 2, 1), 'eye', tag={'big': 1})
    m.box('core', (-3.5, 9, -5), (1, 1, 1), 'eye')
    m.box('core', (4.5, 9, 1), (1, 1, 1), 'eye', tag={'face': 'left'})
    for k, (x, y, ln) in enumerate(((-3, 10, 8), (3, 9, 7), (-2.5, 5, 9), (2.5, 4.5, 7))):
        b = 'limb_%d' % (k + 1)
        m.bone(b, 'core', (x, y, 4.5))
        m.box(b, (x - 1, y - 1, 4.5), (2, 2, ln), 'limb')
        m.box(b, (x - 1.5, y - 1.5, 4.5 + ln), (3, 3, 2), 'hand')
    return m


def isomer_shader():
    SK = [hexc('#4A2620'), hexc('#7E4A3C'), hexc('#A8705E'), hexc('#C98E7A'), hexc('#DCA690'), hexc('#E8B8A8')]
    STITCH = hexc('#3B1F1F')
    SOUL = hexc('#5BE3D3')

    def shade(c):
        mat, f = c.mat, c.face
        x, y, z = c.P
        if mat == 'eye':
            face = (c.cube.tag or {}).get('face', 'front')
            if f != face:
                return ramp(SK, val(c, 3), c.i, c.j, 0.4), None
            if (c.cube.tag or {}).get('big') and (c.i + c.j) % 3 != 0:
                return hexc('#E8DED0'), None
            return hexc('#0A0606'), (SOUL[0], SOUL[1], SOUL[2], 150)
        if mat == 'mouth':
            if f != 'front':
                return ramp(SK, val(c, 5), c.i, c.j, 0.4), None
            if c.j == 0 or c.j == c.fh - 1:
                return (hexc('#E4DCC8') if c.i % 2 == 0 else hexc('#3A0E12')), None
            return hexc('#2A0A0E'), (110, 30, 40, 90)
        col = ramp(SK, val(c, 11 if mat == 'mass' else 13), c.i, c.j, 0.45)
        if mat == 'hand' and c.j == c.fh - 1:
            col = hexc('#D8CCB0')
        if vn(c, 23, 0.5) > 0.66:
            col = mix(col, hexc('#6E2A2E'), 0.4)
        if mat == 'mass' and abs(math.sin(x * 0.9 + y * 0.4) * 2 - z * 0.3) < 0.18:
            return STITCH, (SOUL[0], SOUL[1], SOUL[2], 70)
        return col, None
    return shade


def isomer_anims():
    A = {}

    def fly(t):
        p = Pose()
        p.scl('core', 1 + 0.06 * S(t, 0.5), 1 - 0.05 * S(t, 0.5), 1 + 0.06 * S(t, 0.5, 0.25))
        p.rot('core', 0, 0, 8 * S(t, 0.8))
        for k in range(4):
            p.rot('limb_%d' % (k + 1), 25 * S(t, 0.35, k * 0.27), 20 * S(t, 0.45, k * 0.19), 0)
        return p
    A['fly'] = (fly, 0.8, True)

    def unfold(t):
        p = fly(t)
        k = track(t, [(0, 0.35), (0.3, 1, 'out')])
        p.scl('core', k, k, k)
        return p
    A['unfold'] = (unfold, 0.3, False)
    return A


def write_geo(model, skins, anims, budget):
    n = len(model.cubes())
    assert n <= budget, f'{model.id}: {n} cubes over {budget}'
    model.pack()
    with open(out('geo', 'entity', model.id + '.geo.json'), 'w') as f:
        json.dump(model.geo_json(), f, indent=1)
    for name, shader in skins:
        tex, glow = model.paint(shader)
        tex.save(out('textures', 'entity', name + '.png'))
        glow.save(out('textures', 'entity', name + '_glowmask.png'))
    names = [b.name for b in model.bones]
    data = {'format_version': '1.8.0', 'animations': {an: G.bake_anim(fn, ln, lp, names) for an, (fn, ln, lp) in anims.items()}}
    with open(out('animations', 'entity', model.id + '.animation.json'), 'w') as f:
        json.dump(data, f, indent=1)
    print(f'{model.id}: {n} cubes, {len(model.bones)} bones, clips {list(anims)}')


if __name__ == '__main__':
    write_icons()
    write_geo(build_human(), [('transfigured_human_' + k, human_shader(k)) for k in ('villager', 'zombie', 'skeleton')], human_anims(), 40)
    write_geo(build_isomer(), [('soul_isomer', isomer_shader())], isomer_anims(), 40)
