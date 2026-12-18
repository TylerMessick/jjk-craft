#!/usr/bin/env python3
"""Straw Doll technique art, drawn here as original pixel art (no copied art), reproducible from this file.

Writes into src/main/resources/assets/jjkcraft:
  textures/item/straw_doll_hammer.png  32x32  claw hammer: ash handle, leather grip, forged iron head (hero prop, 3D in hand)
  textures/item/straw_doll.png         32x32  the straw doll (wara ningyo): bundled straw, dark red cord ties
  textures/item/remnant.png            16x16  a torn scrap of the target: cloth, a dried blood blot, loose threads
  models/item/straw_doll_hammer.json   3D Blockbench-style model in the vanilla handheld layout (handle bottom-left,
                                       head top-right), so Epic Fight holds it exactly like a vanilla tool
  models/item/straw_doll.json          3D doll, upright, front facing +Z
  models/item/remnant.json             flat sprite
  textures/title/resonance.png         brush-stroked 共鳴 title card for the Resonance cinematic (glyph outlines from
                                       IPA Gothic, IPA Font License, restyled as dry brush over a straw-gold swipe;
                                       same method as tools/art/gen_textures.py's 黒閃)
Usage: python3 tools/art/gen_straw_doll.py [--preview out.png]
Palette follows data/jjkcraft/jjkcraft/technique/straw_doll.json (dark #2A1A0E, mid #B07A3A, light #F0D9A0,
accent #C8C8D0 nail steel) plus wood, iron and cord tones derived from it.
"""
import json, math, os, random, sys
from PIL import Image, ImageDraw, ImageFilter, ImageFont

ROOT = 'src/main/resources/assets/jjkcraft'
PREVIEW = None
args = sys.argv[1:]
if '--preview' in args:
    i = args.index('--preview'); PREVIEW = args[i + 1]; del args[i:i + 2]


def hx(s, a=255):
    s = s.lstrip('#'); return (int(s[0:2], 16), int(s[2:4], 16), int(s[4:6], 16), a)


def mix(a, b, t):
    return tuple(int(round(a[i] + (b[i] - a[i]) * t)) for i in range(4))


def shade(c, k):
    return (max(0, min(255, int(c[0] * k))), max(0, min(255, int(c[1] * k))), max(0, min(255, int(c[2] * k))), c[3])


# ---------------------------------------------------------------- palette
P = dict(
    straw_d=hx('#6E4A1C'), straw_m=hx('#B07A3A'), straw=hx('#D3A15A'), straw_l=hx('#F0D9A0'), straw_hi=hx('#FFF1C8'),
    cord_d=hx('#4A0E14'), cord=hx('#8E1C26'), cord_l=hx('#C0404A'),
    wood_d=hx('#4A2E14'), wood=hx('#7A4E26'), wood_m=hx('#946234'), wood_l=hx('#B98A52'),
    leather_d=hx('#24160C'), leather=hx('#3E2614'), leather_l=hx('#5E3C22'),
    iron_d=hx('#3A3A44'), iron=hx('#6E6E7C'), iron_m=hx('#9A9AA8'), iron_l=hx('#C8C8D0'), iron_hi=hx('#EEEEF4'),
    cloth_d=hx('#5C5650'), cloth=hx('#8E877C'), cloth_l=hx('#B9B2A4'), cloth_hi=hx('#D8D2C4'),
    blood_d=hx('#3A0A0E'), blood=hx('#6A1418'), blood_l=hx('#8E2A2A'),
    hair=hx('#2A2018'), glow=hx('#FFE9B0'), outline=hx('#140C06'),
)
CLEAR = (0, 0, 0, 0)


class Img:
    def __init__(self, w, h):
        self.w, self.h = w, h
        self.px = [[CLEAR] * w for _ in range(h)]

    def put(self, x, y, c):
        x, y = int(x), int(y)
        if 0 <= x < self.w and 0 <= y < self.h and c is not None:
            self.px[y][x] = c

    def get(self, x, y):
        return self.px[y][x] if 0 <= x < self.w and 0 <= y < self.h else CLEAR

    def rect(self, x0, y0, x1, y1, fn):
        """fills [x0,x1) x [y0,y1); fn(x, y, u, v) with u, v in 0..1 across the rect"""
        for y in range(y0, y1):
            for x in range(x0, x1):
                u = (x - x0 + 0.5) / (x1 - x0)
                v = (y - y0 + 0.5) / (y1 - y0)
                self.put(x, y, fn(x, y, u, v))

    def save(self, path):
        im = Image.new('RGBA', (self.w, self.h))
        im.putdata([c for row in self.px for c in row])
        os.makedirs(os.path.dirname(path), exist_ok=True)
        im.save(path)
        return im


def rnd(seed):
    return random.Random(seed)


# ================================================================ hammer texture (32x32)
# UV regions in model units (0..16 = 32 px, 2 px per unit):
#   wood side      [0, 0, 2, 13]   -> px  0..4,   0..26
#   leather side   [2.5, 0, 4.5, 6] -> px 5..9,   0..12
#   head side      [5, 0, 13, 3]   -> px 10..26,  0..6
#   head top       [5, 3.5, 13, 6] -> px 10..26,  7..12
#   face cap       [13.5, 0, 16, 3]-> px 27..32,  0..6
#   claw           [5, 6.5, 9, 8]  -> px 10..18, 13..16
#   collar/pommel  [9.5, 6.5, 12, 8] -> px 19..24, 13..16
#   wood end       [2.5, 6.5, 4, 8] -> px 5..8, 13..16
#   leather end    [12.5, 6.5, 14, 8] -> px 25..28, 13..16
HAM_UV = dict(wood=[0, 0, 2, 13], leather=[2.5, 0, 4.5, 6], side=[5, 0, 13, 3], top=[5, 3.5, 13, 6],
              face=[13.5, 0, 16, 3], claw=[5, 6.5, 9, 8], collar=[9.5, 6.5, 12, 8], wood_end=[2.5, 6.5, 4, 8],
              leather_end=[12.5, 6.5, 14, 8])


def hammer_texture():
    im = Img(32, 32)
    r = rnd(11)
    # ash wood: lengthwise grain, lighter centre band, darker edges
    grain = [r.random() for _ in range(32)]

    def wood(x, y, u, v):
        edge = abs(u - 0.5) * 2
        c = mix(P['wood_l'], P['wood'], min(1, edge * 1.1))
        if (x * 7 + int(y / 3 + grain[y % 32] * 2)) % 4 == 0:
            c = mix(c, P['wood_d'], 0.45)
        if (y + x) % 11 == 0 and 0.2 < u < 0.8:
            c = mix(c, P['wood_m'], 0.6)
        if edge > 0.8:
            c = mix(c, P['wood_d'], 0.5)
        return c
    im.rect(0, 0, 4, 26, wood)

    # leather grip: diagonal wraps with a dark gap between turns
    def leather(x, y, u, v):
        band = (y * 2 + x) % 5
        c = P['leather_l'] if band in (0, 1) else P['leather'] if band in (2, 3) else P['leather_d']
        if abs(u - 0.5) > 0.4:
            c = shade(c, 0.75)
        return c
    im.rect(5, 0, 9, 12, leather)

    # forged iron head side: lit from the top, a bright bevel along the top edge, dark bottom edge, hammer peen marks
    def iron_side(x, y, u, v):
        c = mix(P['iron_l'], P['iron'], v)
        if y == 0:
            c = P['iron_hi']
        if y == 5:
            c = P['iron_d']
        if (x * 13 + y * 7) % 17 == 0 and 0 < y < 5:
            c = mix(c, P['iron_d'], 0.35)
        if u < 0.08 or u > 0.92:
            c = shade(c, 0.85)
        return c
    im.rect(10, 0, 26, 6, iron_side)

    def iron_top(x, y, u, v):
        c = mix(P['iron_m'], P['iron_l'], 1 - abs(v - 0.5) * 2)
        if (x + y * 3) % 9 == 0:
            c = mix(c, P['iron'], 0.5)
        if v < 0.15 or v > 0.85:
            c = mix(c, P['iron'], 0.6)
        return c
    im.rect(10, 7, 26, 12, iron_top)

    # striking face: polished, a bright ring and a darker worn centre
    def face(x, y, u, v):
        d = math.hypot(u - 0.5, v - 0.5)
        c = P['iron_l'] if d < 0.32 else P['iron_m']
        if 0.24 < d < 0.32:
            c = P['iron_hi']
        if d < 0.12:
            c = mix(P['iron_l'], P['iron_m'], 0.5)
        if d > 0.46:
            c = P['iron']
        return c
    im.rect(27, 0, 32, 6, face)

    def claw(x, y, u, v):
        c = mix(P['iron_m'], P['iron_d'], v)
        if y == 13:
            c = P['iron_l']
        return c
    im.rect(10, 13, 18, 16, claw)

    def collar(x, y, u, v):
        return P['iron_l'] if y == 13 else P['iron'] if y == 14 else P['iron_d']
    im.rect(19, 13, 24, 16, collar)

    def wood_end(x, y, u, v):
        d = math.hypot(u - 0.5, v - 0.5)
        return P['wood_l'] if d < 0.22 else P['wood_m'] if d < 0.4 else P['wood_d']
    im.rect(5, 13, 8, 16, wood_end)
    im.rect(25, 13, 28, 16, lambda x, y, u, v: P['leather_d'] if (x + y) % 2 else P['leather'])
    return im


def box(frm, to, faces, rot=None, name=None):
    e = {'from': [round(v, 4) for v in frm], 'to': [round(v, 4) for v in to], 'faces': faces}
    if name:
        e['name'] = name
    if rot:
        e['rotation'] = rot
    return e


def faces_all(tex, side, top=None, bottom=None):
    top = top or side
    bottom = bottom or top
    return {'north': {'uv': side, 'texture': tex}, 'south': {'uv': side, 'texture': tex},
            'east': {'uv': side, 'texture': tex}, 'west': {'uv': side, 'texture': tex},
            'up': {'uv': top, 'texture': tex}, 'down': {'uv': bottom, 'texture': tex}}


HANDHELD_DISPLAY = {
    'thirdperson_righthand': {'rotation': [0, -90, 55], 'translation': [0, 4.0, 0.5], 'scale': [0.85, 0.85, 0.85]},
    'thirdperson_lefthand': {'rotation': [0, 90, -55], 'translation': [0, 4.0, 0.5], 'scale': [0.85, 0.85, 0.85]},
    'firstperson_righthand': {'rotation': [0, -90, 25], 'translation': [1.13, 3.2, 1.13], 'scale': [0.68, 0.68, 0.68]},
    'firstperson_lefthand': {'rotation': [0, 90, -25], 'translation': [1.13, 3.2, 1.13], 'scale': [0.68, 0.68, 0.68]},
    'ground': {'rotation': [0, 0, 0], 'translation': [0, 2, 0], 'scale': [0.5, 0.5, 0.5]},
    'head': {'rotation': [0, 180, 0], 'translation': [0, 13, 7], 'scale': [1, 1, 1]},
    'fixed': {'rotation': [0, 180, 0], 'translation': [0, 0, 0], 'scale': [1, 1, 1]},
    'gui': {'rotation': [0, 0, 0], 'translation': [0, 0, 0], 'scale': [1, 1, 1]},
}

# The hammer is modelled upright (handle along +Y through x=z=8) and every element is turned -45 degrees about Z
# around the model centre, which lays it along the handheld diagonal: pommel bottom-left, head top-right.
# Keep in sync with HammerGeo in client/strawdoll/StrawDollProps.java (head centre for the cursed-energy glow).
HAMMER_ROT = {'origin': [8, 8, 8], 'axis': 'z', 'angle': -45, 'rescale': False}


def hammer_model():
    t = '#0'
    U = HAM_UV
    els = [
        box([7.0, -1.6, 7.0], [9.0, -0.6, 9.0], faces_all(t, U['collar']), HAMMER_ROT, 'pommel'),
        box([7.3, -0.6, 7.3], [8.7, 10.4, 8.7], faces_all(t, U['wood'], U['wood_end']), HAMMER_ROT, 'handle'),
        box([7.1, 0.0, 7.1], [8.9, 5.2, 8.9], faces_all(t, U['leather'], U['leather_end']), HAMMER_ROT, 'grip'),
        box([7.0, 10.0, 7.0], [9.0, 11.2, 9.0], faces_all(t, U['collar']), HAMMER_ROT, 'collar'),
        box([4.4, 11.0, 6.8], [12.0, 14.0, 9.2],
            {'north': {'uv': U['side'], 'texture': t}, 'south': {'uv': U['side'], 'texture': t},
             'up': {'uv': U['top'], 'texture': t}, 'down': {'uv': U['top'], 'texture': t},
             'east': {'uv': U['collar'], 'texture': t}, 'west': {'uv': U['face'], 'texture': t}}, HAMMER_ROT, 'head'),
        box([3.2, 10.7, 6.4], [4.4, 14.3, 9.6], faces_all(t, U['face']), HAMMER_ROT, 'face'),
        box([12.0, 12.2, 6.9], [13.6, 13.8, 7.8], faces_all(t, U['claw']), HAMMER_ROT, 'claw_a'),
        box([12.0, 12.2, 8.2], [13.6, 13.8, 9.1], faces_all(t, U['claw']), HAMMER_ROT, 'claw_b'),
        box([13.2, 10.6, 6.9], [14.2, 12.4, 7.8], faces_all(t, U['claw']), HAMMER_ROT, 'claw_a_tip'),
        box([13.2, 10.6, 8.2], [14.2, 12.4, 9.1], faces_all(t, U['claw']), HAMMER_ROT, 'claw_b_tip'),
    ]
    return {'credit': 'Jujutsu Craft, tools/art/gen_straw_doll.py', 'texture_size': [32, 32], 'gui_light': 'front',
            'textures': {'0': 'jjkcraft:item/straw_doll_hammer', 'particle': 'jjkcraft:item/straw_doll_hammer'},
            'elements': els, 'display': HANDHELD_DISPLAY}


# ================================================================ straw doll texture (32x32)
DOLL_UV = dict(straw_v=[0, 0, 6, 8], straw_h=[0, 8.5, 8, 10.5], head=[6.5, 0, 11, 5], head_top=[6.5, 5.5, 9, 8],
               cord=[11.5, 0, 16, 1.5], cord_end=[11.5, 2, 13, 3.5], tuft=[9.5, 5.5, 12, 8], straw_end=[13.5, 2, 16, 4.5])


def doll_texture():
    im = Img(32, 32)
    r = rnd(23)
    tones = [P['straw_m'], P['straw'], P['straw_l'], P['straw'], P['straw_m'], P['straw_d']]
    col = [r.choice(tones) for _ in range(32)]

    def straw_v(x, y, u, v):  # vertical strands
        c = col[x % 32]
        if (y + x * 5) % 7 == 0:
            c = mix(c, P['straw_d'], 0.4)
        if (y * 3 + x) % 13 == 0:
            c = P['straw_hi'] if c != P['straw_d'] else P['straw']
        return c
    im.rect(0, 0, 12, 16, straw_v)

    def straw_h(x, y, u, v):  # horizontal strands (arms)
        c = col[(y * 3 + 5) % 32]
        if (x + y * 5) % 7 == 0:
            c = mix(c, P['straw_d'], 0.4)
        if (x * 3 + y) % 11 == 0:
            c = P['straw_hi']
        return c
    im.rect(0, 17, 16, 21, straw_h)

    def head(x, y, u, v):  # bundled straw folded over: strands converge to the top
        cx = (u - 0.5) * (1.4 - v * 0.6)
        k = int((cx + 1) * 9) % 6
        c = tones[k]
        if v < 0.15:
            c = mix(c, P['straw_l'], 0.5)
        if abs(u - 0.5) > 0.42:
            c = shade(c, 0.8)
        return c
    im.rect(13, 0, 22, 10, head)
    im.rect(13, 11, 18, 16, lambda x, y, u, v: tones[(x + y * 2) % 6])

    def tuft(x, y, u, v):  # cut straw ends: dots of hollow stalks
        return P['straw_d'] if (x + y) % 2 else P['straw_l']
    im.rect(19, 11, 24, 16, tuft)
    im.rect(27, 4, 32, 9, tuft)

    def cord(x, y, u, v):  # twisted red cord
        return [P['cord_l'], P['cord'], P['cord_d']][(x + y) % 3]
    im.rect(23, 0, 32, 3, cord)
    im.rect(23, 4, 26, 7, lambda x, y, u, v: P['cord'])
    return im


DOLL_DISPLAY = {
    'thirdperson_righthand': {'rotation': [0, 0, 0], 'translation': [0, 2.5, 1.5], 'scale': [0.5, 0.5, 0.5]},
    'thirdperson_lefthand': {'rotation': [0, 0, 0], 'translation': [0, 2.5, 1.5], 'scale': [0.5, 0.5, 0.5]},
    'firstperson_righthand': {'rotation': [0, -20, 0], 'translation': [1.5, 3, 0], 'scale': [0.6, 0.6, 0.6]},
    'firstperson_lefthand': {'rotation': [0, 20, 0], 'translation': [1.5, 3, 0], 'scale': [0.6, 0.6, 0.6]},
    'ground': {'rotation': [0, 0, 0], 'translation': [0, 2, 0], 'scale': [0.5, 0.5, 0.5]},
    'gui': {'rotation': [15, 200, 0], 'translation': [0, 0, 0], 'scale': [0.9, 0.9, 0.9]},
    'head': {'rotation': [0, 180, 0], 'translation': [0, 13, 7], 'scale': [1, 1, 1]},
    'fixed': {'rotation': [0, 180, 0], 'translation': [0, 0, 0], 'scale': [1, 1, 1]},
}


def doll_model():
    t = '#0'
    U = DOLL_UV
    straw = faces_all(t, U['straw_v'], U['tuft'])
    arms = {'north': {'uv': U['straw_h'], 'texture': t}, 'south': {'uv': U['straw_h'], 'texture': t},
            'up': {'uv': U['straw_h'], 'texture': t}, 'down': {'uv': U['straw_h'], 'texture': t},
            'east': {'uv': U['straw_end'], 'texture': t}, 'west': {'uv': U['straw_end'], 'texture': t}}
    cord = faces_all(t, U['cord'], U['cord_end'])
    head = faces_all(t, U['head'], U['head_top'], U['tuft'])
    els = [
        # same boxes as the held doll (StrawDollProps.doll): cords wrapped 0.4 px proud of the straw
        box([6.0, 0.0, 7.1], [7.8, 6.4, 8.9], straw, name='leg_r'),
        box([8.2, 0.0, 7.1], [10.0, 6.4, 8.9], straw, name='leg_l'),
        box([5.6, 1.1, 6.7], [8.2, 2.1, 9.3], cord, name='ankle_r'),
        box([7.8, 1.1, 6.7], [10.4, 2.1, 9.3], cord, name='ankle_l'),
        box([5.6, 6.0, 6.7], [10.4, 11.2, 9.3], straw, name='body'),
        box([5.2, 6.5, 6.3], [10.8, 7.7, 9.7], cord, name='waist_cord'),
        box([6.8, 11.0, 7.2], [9.2, 12.0, 8.8], straw, name='neck'),
        box([1.6, 9.0, 7.2], [14.4, 10.6, 8.8], arms, name='arms'),
        box([2.4, 8.6, 6.8], [3.7, 11.0, 9.2], cord, name='wrist_r'),
        box([12.3, 8.6, 6.8], [13.6, 11.0, 9.2], cord, name='wrist_l'),
        box([6.4, 11.1, 6.8], [9.6, 12.0, 9.2], cord, name='neck_cord'),
        box([5.7, 11.8, 6.7], [10.3, 15.4, 9.3], head, name='head'),
        box([7.0, 15.4, 7.5], [9.0, 16.6, 8.5], faces_all(t, U['tuft']), name='topknot'),
        box([6.7, 15.5, 7.2], [9.3, 16.1, 8.8], cord, name='topknot_cord'),
    ]
    return {'credit': 'Jujutsu Craft, tools/art/gen_straw_doll.py', 'texture_size': [32, 32], 'gui_light': 'front',
            'textures': {'0': 'jjkcraft:item/straw_doll', 'particle': 'jjkcraft:item/straw_doll'},
            'elements': els, 'display': DOLL_DISPLAY}


# ================================================================ remnant (16x16)
def remnant_texture():
    """A strip of the target's clothing torn off on a diagonal: hemmed along one edge, ragged at both torn ends with
    loose threads, a dried blood blot soaked into the weave."""
    im = Img(16, 16)
    tear_lo = {-5: 4, -4: 3, -3: 2.5, -2: 3.5, -1: 3, 0: 4, 1: 3.5, 2: 4.5, 3: 4, 4: 5, 5: 5.5}   # ragged lower-left end
    tear_hi = {-5: 11.5, -4: 12.5, -3: 13, -2: 12, -1: 12.5, 0: 13.5, 1: 12.5, 2: 11.5, 3: 12, 4: 11, 5: 10.5}
    cloth = {}
    for y in range(16):
        for x in range(16):
            yy = 15 - y
            s = (x + yy) / 2.0        # along the strip (lower left -> upper right)
            t = x - yy                # across the strip
            ti = int(round(t / 1.0))
            if -5 <= ti <= 5 and tear_lo[ti] <= s <= tear_hi[ti]:
                cloth[(x, y)] = (s, ti)
    for (x, y), (s, ti) in cloth.items():
        c = P['cloth_l'] if (x + y) % 2 == 0 else P['cloth']
        if ti >= 3:
            c = shade(c, 0.85)            # far edge in shade
        if ti in (-3, -2):
            c = P['cloth_hi'] if (x + y) % 2 == 0 else P['cloth_l']
        if ti <= -4:                      # hem: a darker folded edge with a running stitch
            c = P['cloth_d'] if int(s * 2) % 2 == 0 else P['cloth']
        d = math.hypot(s - 8.4, (ti - 0.8) * 0.55)
        if d < 2.7:
            c = P['blood_d'] if d < 0.9 else P['blood'] if d < 1.8 else mix(c, P['blood_l'], 0.75)
        im.put(x, y, c)
    for (x, y) in list(cloth):
        for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            q = (x + dx, y + dy)
            if q not in cloth and 0 <= q[0] < 16 and 0 <= q[1] < 16 and im.get(*q)[3] == 0:
                im.put(q[0], q[1], P['outline'])
    # loose threads trailing from both torn ends
    for x, y in ((1, 14), (0, 15), (2, 15), (14, 1), (15, 0), (13, 0)):
        if im.get(x, y)[3] == 0:
            im.put(x, y, P['cloth_d'])
    return im



# ================================================================ title card 共鳴 (256x128)
def noise1(x, s):
    return (math.sin(x * 1.7 + s) * .5 + math.sin(x * 3.1 + s * 1.3) * .3 + math.sin(x * 5.9 + s * .7) * .2) * .5 + .5


def brush_title(text, out, swipe_rgb, rim_rgb, w=512, h=256, seed=11):
    r = random.Random(seed)
    font = None
    for f in ['/usr/share/fonts/opentype/ipafont-gothic/ipag.ttf', '/usr/share/fonts/truetype/fonts-japanese-gothic.ttf']:
        if os.path.exists(f):
            font = ImageFont.truetype(f, 190)
            break
    if font is None:
        print('no Japanese font found; title card not written')
        return None
    mask = Image.new('L', (w, h), 0)
    d = ImageDraw.Draw(mask)
    bb = d.textbbox((0, 0), text, font=font)
    tx, ty = (w - (bb[2] - bb[0])) // 2 - bb[0], (h - (bb[3] - bb[1])) // 2 - bb[1]
    d.text((tx, ty), text, font=font, fill=255)
    soft = mask.filter(ImageFilter.MaxFilter(11)).filter(ImageFilter.GaussianBlur(3.5))
    soft = soft.transform(soft.size, Image.AFFINE, (1, -0.2, 30, 0.03, 1, -6), resample=Image.BICUBIC)
    px = soft.load()
    ink = Image.new('L', (w, h), 0)
    ip = ink.load()
    for y in range(h):
        for x in range(w):
            v = px[x, y]
            if v < 40:
                continue
            n = noise1(x * 0.045 + y * 0.02, y * 0.031) - 0.5
            on = v > 118 + 70 * n
            if on and v < 235 and math.sin(y * 2.3 + math.sin(x * 0.05) * 2.5) > 0.55 and r.random() < 0.35 + 0.5 * (x / w):
                on = False
            ip[x, y] = 255 if on else 0
    ink = ink.filter(ImageFilter.GaussianBlur(0.7)).point(lambda v: 255 if v > 110 else 0)
    # a straw-gold swipe behind the ink, struck like a nail's line: long, straight, tapering to a point
    swipe = Image.new('L', (w, h), 0)
    sp = swipe.load()
    for x in range(30, w - 20):
        t = (x - 30) / (w - 50)
        cy = h * 0.6 - t * h * 0.14
        half = 30 * (1 - t) ** 0.7 * min(1, t * 8)
        for y in range(int(cy - half), int(cy + half) + 1):
            if 0 <= y < h:
                e = abs(y - cy) / max(half, 1)
                if e < 0.9 - 0.25 * noise1(x * 0.11, y * 0.07) or (e < 1 and r.random() < 0.25):
                    if not (math.sin(y * 1.7 + x * 0.02) > 0.82 and r.random() < 0.6 * t):
                        sp[x, y] = 255
    swipe = swipe.filter(ImageFilter.GaussianBlur(0.8))
    img = Image.new('RGBA', (w, h), (0, 0, 0, 0))
    img.paste(Image.new('RGBA', (w, h), swipe_rgb + (255,)), (0, 0), swipe.point(lambda v: int(v * 0.85)))
    rim = ink.filter(ImageFilter.MaxFilter(5)).filter(ImageFilter.GaussianBlur(1.2))
    img.paste(Image.new('RGBA', (w, h), rim_rgb + (255,)), (0, 0), rim.point(lambda v: int(v * 0.9)))
    img.paste(Image.new('RGBA', (w, h), (20, 12, 6, 255)), (0, 0), ink)
    sd = ImageDraw.Draw(img)
    for _ in range(14):
        cx, cy, rr = r.randint(int(w * 0.55), w - 20), r.randint(20, h - 20), r.choice([1, 2, 2, 3])
        sd.ellipse((cx - rr, cy - rr, cx + rr, cy + rr), fill=(20, 12, 6, 255))
    img = img.resize((w // 2, h // 2), Image.LANCZOS)
    os.makedirs(os.path.dirname(out), exist_ok=True)
    img.save(out)
    return img


# ================================================================ write
def write_json(rel, obj):
    p = os.path.join(ROOT, rel)
    os.makedirs(os.path.dirname(p), exist_ok=True)
    with open(p, 'w') as f:
        json.dump(obj, f, indent=2)
        f.write('\n')


def main():
    ims = {
        'textures/item/straw_doll_hammer.png': hammer_texture(),
        'textures/item/straw_doll.png': doll_texture(),
        'textures/item/remnant.png': remnant_texture(),
    }
    saved = {k: v.save(os.path.join(ROOT, k)) for k, v in ims.items()}
    write_json('models/item/straw_doll_hammer.json', hammer_model())
    write_json('models/item/straw_doll.json', doll_model())
    brush_title('共鳴', os.path.join(ROOT, 'textures/title/resonance.png'), (176, 122, 58), (240, 217, 160))
    write_json('models/item/remnant.json', {'parent': 'minecraft:item/generated', 'textures': {'layer0': 'jjkcraft:item/remnant'}})
    if PREVIEW:
        scale = 8
        sheet = Image.new('RGBA', (32 * scale * 3 + 40, 32 * scale + 20), (24, 24, 28, 255))
        x = 10
        for k, im in saved.items():
            big = im.resize((im.width * scale * (32 // im.width), im.height * scale * (32 // im.height)), Image.NEAREST)
            sheet.paste(big, (x, 10), big)
            x += 32 * scale + 10
        sheet.save(PREVIEW)
    print('straw doll art written')


if __name__ == '__main__':
    main()
