#!/usr/bin/env python3
"""m5-e art, all original and procedural: the Deadly Sentencing move icons, the gavel and Executioner's Sword hand props,
the 13 cursed tools (3D item models + textures), the Cursed Spectacles armor layer, the Cursed Forge block.
Each 3D item is boxes over a 32x32 texture of 8x8 material tiles (shaded, grained, worn per material).
Long weapons are modelled upright along +Y and turned -45 degrees about Z, which lays them on the handheld diagonal.
Usage: python3 tools/art/gen_m5e.py [assets dir] [preview png]"""
import json, math, os, random, sys
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
ASSETS = sys.argv[1] if len(sys.argv) > 1 else os.path.join(HERE, '..', '..', 'src', 'main', 'resources', 'assets', 'jjkcraft')
PREVIEW = sys.argv[2] if len(sys.argv) > 2 else None
CLEAR = (0, 0, 0, 0)


def hx(s, a=255):
    s = s.lstrip('#'); return (int(s[0:2], 16), int(s[2:4], 16), int(s[4:6], 16), a)


def mix(a, b, t):
    t = max(0.0, min(1.0, t)); return tuple(int(round(a[i] + (b[i] - a[i]) * t)) for i in range(4))


def shade(c, k):
    return (max(0, min(255, int(c[0] * k))), max(0, min(255, int(c[1] * k))), max(0, min(255, int(c[2] * k))), c[3])


def out(*p):
    f = os.path.join(ASSETS, *p); os.makedirs(os.path.dirname(f), exist_ok=True); return f


# ------------------------------------------------------------------------------------------------ palettes
DS = dict(dark=hx('#15121A'), mid=hx('#6E5A2E'), light=hx('#E8D9A8'), accent=hx('#3A3480'))
MAT = {   # base, light, dark, kind
    'wood': (hx('#553822'), hx('#7A5634'), hx('#2E1C10'), 'grain'),
    'lacquer': (hx('#7A1420'), hx('#B02A34'), hx('#3E0A10'), 'gloss'),
    'brass': (hx('#8A7238'), hx('#D8C080'), hx('#3E3014'), 'metal'),
    'gold': (hx('#B08A30'), hx('#F2D88A'), hx('#5A4214'), 'metal'),
    'steel': (hx('#7C808C'), hx('#D4D8E2'), hx('#353842'), 'metal'),
    'dsteel': (hx('#2A2A34'), hx('#6A6C7C'), hx('#0E0E14'), 'metal'),
    'cursed': (hx('#2B2140'), hx('#7A5FC0'), hx('#0E0A18'), 'veins'),
    'bone': (hx('#CFC6B0'), hx('#F2ECDC'), hx('#8A8270'), 'bone'),
    'wrap': (hx('#2A2766'), hx('#4E48A0'), hx('#120F30'), 'weave'),
    'leather': (hx('#4A2C1C'), hx('#6E4630'), hx('#22140C'), 'grain'),
    'cloth': (hx('#1F1A28'), hx('#3A3150'), hx('#0C0A12'), 'weave'),
    'rope': (hx('#141218'), hx('#3C3646'), hx('#050407'), 'twist'),
    'wicker': (hx('#B08A50'), hx('#E0C080'), hx('#6A4E28'), 'basket'),
    'flesh': (hx('#5E4A6A'), hx('#9A80A8'), hx('#2C2034'), 'flesh'),
    'eye': (hx('#E8E0C8'), hx('#FFFFFF'), hx('#A09880'), 'eye'),
    'glow_blue': (hx('#9AD8FF'), hx('#F0FBFF'), hx('#3A80C0'), 'flat'),
    'glow_violet': (hx('#9A70FF'), hx('#E4D8FF'), hx('#4A2E9A'), 'flat'),
    'glow_gold': (hx('#F0D078'), hx('#FFF4C8'), hx('#A07C28'), 'flat'),
    'soul': (hx('#B8D4E8'), hx('#F4FAFF'), hx('#5A7890'), 'metal'),
    'glass': (hx('#3A2A5A', 220), hx('#8A70C8', 220), hx('#1A1030', 220), 'flat'),
    'prison': (hx('#3E3A34'), hx('#8A8478'), hx('#1A1814'), 'panel'),
}


def tile(kind_key, seed):
    base, lit, drk, kind = MAT[kind_key]
    rnd = random.Random(seed)
    px = [[CLEAR] * 8 for _ in range(8)]
    for y in range(8):
        for x in range(8):
            v = 0.5 + (3.5 - y) * 0.04 + (rnd.random() - 0.5) * 0.12
            c = mix(drk, lit, v) if v < 0.5 else mix(base, lit, (v - 0.5) * 2)
            if kind == 'grain':
                c = mix(c, drk, 0.35 if (x + (y // 3)) % 3 == 0 else 0)
            elif kind == 'metal':
                d = (x + y) % 8
                c = mix(c, lit, 0.55 if d in (2, 3) else 0.0)
                if x == 0 or y == 7: c = mix(c, drk, 0.4)
            elif kind == 'gloss':
                if (x + y) % 7 == 1: c = mix(c, lit, 0.6)
            elif kind == 'veins':
                if (x * 3 + y * 5) % 7 == 0 or (x == y and x % 2 == 0): c = mix(c, lit, 0.7)
            elif kind == 'bone':
                if rnd.random() < 0.12: c = mix(c, drk, 0.4)
            elif kind == 'weave':
                c = mix(c, lit if (x // 2 + y // 2) % 2 == 0 else drk, 0.35)
            elif kind == 'twist':
                c = mix(c, lit if (x + y) % 4 == 0 else drk, 0.4)
            elif kind == 'basket':
                over = ((x // 2) + (y // 2)) % 2 == 0
                c = mix(base, lit if over else drk, 0.45 if (x % 2 == 0) == over else 0.15)
            elif kind == 'flesh':
                if (x - 3.5) ** 2 + (y - 3.5) ** 2 < 2 and rnd.random() < 0.5: c = mix(c, lit, 0.4)
                if y % 3 == 0: c = mix(c, drk, 0.25)
            elif kind == 'panel':
                if x == 0 or y == 0: c = mix(c, drk, 0.6)
                if x == 7 or y == 7: c = mix(c, lit, 0.3)
            elif kind == 'eye':
                d = (x - 3.5) ** 2 + (y - 3.5) ** 2
                c = hx('#1A0E24') if d < 1.6 else hx('#9A2A3A') if d < 4.2 else c
            elif kind == 'flat':
                c = mix(base, lit, 0.5 - ((x - 3.5) ** 2 + (y - 3.5) ** 2) * 0.03)
            px[y][x] = c
    return px


class Atlas:
    """32x32 texture of 8x8 material tiles; uv(name) is the tile's 0..16 uv box."""

    def __init__(self, mats, seed=1):
        self.im = Image.new('RGBA', (32, 32), CLEAR)
        self.slots = {}
        for i, m in enumerate(mats):
            tx, ty = (i % 4) * 8, (i // 4) * 8
            t = tile(m, seed * 31 + i)
            for y in range(8):
                for x in range(8): self.im.putpixel((tx + x, ty + y), t[y][x])
            self.slots[m] = (tx / 2, ty / 2, tx / 2 + 4, ty / 2 + 4)

    def uv(self, m):
        return list(self.slots[m])


ROT = {'origin': [8, 8, 8], 'axis': 'z', 'angle': -45, 'rescale': False}


def box(atlas, frm, to, mat, rot=ROT, faces=None, name=None):
    uv = atlas.uv(mat)
    e = {'from': [round(v, 3) for v in frm], 'to': [round(v, 3) for v in to],
         'faces': {f: {'uv': uv, 'texture': '#0'} for f in (faces or ('north', 'south', 'east', 'west', 'up', 'down'))}}
    if rot: e['rotation'] = rot
    if name: e['name'] = name
    return e


def handheld(scale=0.85, fp=0.68, up=4.0, gui=1.0, gui_rot=(0, 0, 0)):
    return {
        'thirdperson_righthand': {'rotation': [0, -90, 55], 'translation': [0, up, 0.5], 'scale': [scale] * 3},
        'thirdperson_lefthand': {'rotation': [0, 90, -55], 'translation': [0, up, 0.5], 'scale': [scale] * 3},
        'firstperson_righthand': {'rotation': [0, -90, 25], 'translation': [1.13, 3.2, 1.13], 'scale': [fp] * 3},
        'firstperson_lefthand': {'rotation': [0, 90, -25], 'translation': [1.13, 3.2, 1.13], 'scale': [fp] * 3},
        'ground': {'rotation': [0, 0, 0], 'translation': [0, 2, 0], 'scale': [0.5] * 3},
        'head': {'rotation': [0, 180, 0], 'translation': [0, 13, 7], 'scale': [1, 1, 1]},
        'fixed': {'rotation': [0, 180, 0], 'translation': [0, 0, 0], 'scale': [gui] * 3},
        'gui': {'rotation': list(gui_rot), 'translation': [0, 0, 0], 'scale': [gui] * 3},
    }


def held_object(scale=0.6, gui=0.75):
    return {
        'thirdperson_righthand': {'rotation': [10, -30, 0], 'translation': [0, 2.5, 1.5], 'scale': [scale] * 3},
        'thirdperson_lefthand': {'rotation': [10, 30, 0], 'translation': [0, 2.5, 1.5], 'scale': [scale] * 3},
        'firstperson_righthand': {'rotation': [0, -20, 0], 'translation': [1.5, 2, 0], 'scale': [scale * 0.8] * 3},
        'firstperson_lefthand': {'rotation': [0, 20, 0], 'translation': [1.5, 2, 0], 'scale': [scale * 0.8] * 3},
        'ground': {'rotation': [0, 0, 0], 'translation': [0, 2, 0], 'scale': [0.4] * 3},
        'head': {'rotation': [0, 180, 0], 'translation': [0, 13, 7], 'scale': [1, 1, 1]},
        'fixed': {'rotation': [0, 180, 0], 'translation': [0, 0, 0], 'scale': [gui] * 3},
        'gui': {'rotation': [30, 225, 0], 'translation': [0, 0, 0], 'scale': [gui] * 3},
    }


ITEMS = {}


def item(name, mats, seed, build, display):
    a = Atlas(mats, seed)
    els = build(a)
    a.im.save(out('textures', 'item', name + '.png'))
    model = {'credit': 'Jujutsu Craft, tools/art/gen_m5e.py', 'texture_size': [32, 32], 'gui_light': 'front',
             'textures': {'0': f'jjkcraft:item/{name}', 'particle': f'jjkcraft:item/{name}'}, 'elements': els, 'display': display}
    with open(out('models', 'item', name + '.json'), 'w') as f: json.dump(model, f, indent=1)
    ITEMS[name] = (a.im, els)


def cx(w, z=8.0):
    return 8 - w / 2, 8 + w / 2


# ------------------------------------------------------------------------------------------------ props
def gavel(a):
    return [box(a, [7.3, -1.0, 7.3], [8.7, 10.0, 8.7], 'wood', name='handle'),
            box(a, [7.0, -1.8, 7.0], [9.0, -0.6, 9.0], 'brass', name='pommel'),
            box(a, [7.0, 4.0, 7.0], [9.0, 5.0, 9.0], 'wrap', name='band'),
            box(a, [4.0, 10.0, 6.4], [12.0, 14.4, 9.6], 'brass', name='head'),
            box(a, [3.4, 10.4, 6.0], [4.4, 14.0, 10.0], 'wrap', name='face_l'),
            box(a, [11.6, 10.4, 6.0], [12.6, 14.0, 10.0], 'wrap', name='face_r'),
            box(a, [7.6, 14.4, 7.6], [8.4, 15.0, 8.4], 'glow_gold', name='seal')]


def exec_sword(a):
    return [box(a, [7.2, -7.0, 7.4], [8.8, 0.0, 8.6], 'wrap', name='grip'),
            box(a, [7.0, -8.2, 7.2], [9.0, -7.0, 8.8], 'brass', name='pommel'),
            box(a, [3.6, 0.0, 6.8], [12.4, 1.6, 9.2], 'brass', name='guard'),
            box(a, [3.0, -0.4, 7.0], [4.0, 2.0, 9.0], 'dsteel', name='guard_l'),
            box(a, [12.0, -0.4, 7.0], [13.0, 2.0, 9.0], 'dsteel', name='guard_r'),
            box(a, [6.4, 1.6, 7.6], [9.6, 27.0, 8.4], 'dsteel', name='blade'),
            box(a, [6.0, 1.6, 7.7], [6.4, 27.0, 8.3], 'glow_gold', name='edge_l'),
            box(a, [9.6, 1.6, 7.7], [10.0, 27.0, 8.3], 'glow_gold', name='edge_r'),
            box(a, [7.0, 27.0, 7.7], [9.0, 29.4, 8.3], 'dsteel', name='tip'),
            box(a, [7.6, 3.0, 7.5], [8.4, 22.0, 8.5], 'glow_violet', name='fuller')]


# ------------------------------------------------------------------------------------------------ cursed tools
def slaughter(a):
    return [box(a, [7.3, -5.0, 7.3], [8.7, 0.6, 8.7], 'bone', name='grip'),
            box(a, [7.0, -6.0, 7.0], [9.0, -5.0, 9.0], 'dsteel', name='pommel'),
            box(a, [5.4, 0.6, 6.8], [10.6, 2.0, 9.2], 'cursed', name='guard'),
            box(a, [6.5, 2.0, 7.55], [9.9, 15.0, 8.45], 'steel', name='blade'),
            box(a, [9.9, 4.0, 7.65], [10.5, 13.0, 8.35], 'cursed', name='spine_veins'),
            box(a, [6.9, 15.0, 7.6], [9.5, 17.0, 8.4], 'steel', name='tip'),
            box(a, [7.4, 1.0, 6.6], [8.6, 1.8, 7.0], 'eye', name='eye')]


def nunchaku(a):
    r2 = {'origin': [8, 8, 8], 'axis': 'z', 'angle': 22.5, 'rescale': False}
    els = [box(a, [7.1, -6.0, 7.1], [8.9, 6.0, 8.9], 'cursed', name='rod_a'),
           box(a, [6.9, 5.6, 6.9], [9.1, 6.6, 9.1], 'steel', name='cap_a')]
    for i in range(3): els.append(box(a, [7.6, 6.6 + i * 1.4, 7.6], [8.4, 7.6 + i * 1.4, 8.4], 'steel', name=f'link_{i}'))
    els.append(box(a, [7.1, 10.8, 7.1], [8.9, 22.0, 8.9], 'cursed', rot=r2, name='rod_b'))
    els.append(box(a, [6.9, 10.4, 6.9], [9.1, 11.4, 9.1], 'steel', rot=r2, name='cap_b'))
    for k in range(3): els.append(box(a, [7.4, 13 + k * 3, 6.8], [8.6, 14 + k * 3, 7.2], 'glow_violet', rot=r2, name=f'rune_{k}'))
    return els


def dragon(a):
    els = [box(a, [7.2, -10.0, 7.2], [8.8, -1.0, 8.8], 'leather', name='grip'),
           box(a, [6.8, -11.2, 6.8], [9.2, -10.0, 9.2], 'bone', name='pommel'),
           box(a, [4.0, -1.0, 6.6], [12.0, 1.4, 9.4], 'bone', name='guard'),
           box(a, [5.0, 1.4, 7.3], [11.6, 26.0, 8.7], 'bone', name='blade'),
           box(a, [11.6, 1.4, 7.5], [12.4, 24.0, 8.5], 'steel', name='edge'),
           box(a, [6.0, 26.0, 7.4], [11.0, 29.0, 8.6], 'bone', name='tip')]
    for k in range(5):  # jet vents along the spine (dark slots glowing blue when it releases)
        els.append(box(a, [4.4, 4 + k * 4.4, 7.6], [5.2, 6.2 + k * 4.4, 8.4], 'glow_blue', name=f'vent_{k}'))
    return els


def kamutoke(a):
    els = [box(a, [7.3, -6.0, 7.3], [8.7, 12.0, 8.7], 'dsteel', name='shaft'),
           box(a, [7.0, -2.0, 7.0], [9.0, 4.0, 9.0], 'wrap', name='grip'),
           box(a, [6.6, 12.0, 6.6], [9.4, 13.6, 9.4], 'gold', name='collar'),
           box(a, [7.2, 13.6, 7.2], [8.8, 15.4, 8.8], 'glow_blue', name='gem')]
    for sx, name in ((-1, 'prong_l'), (1, 'prong_r')):
        els.append(box(a, [8 + sx * 2.0 - 0.5, 13.0, 7.5], [8 + sx * 2.0 + 0.5, 19.0, 8.5], 'gold', name=name))
        els.append(box(a, [8 + sx * 2.4 - 0.4, 19.0, 7.6], [8 + sx * 2.4 + 0.4, 20.4, 8.4], 'glow_blue', name=name + '_tip'))
    els.append(box(a, [7.6, 15.4, 7.6], [8.4, 21.0, 8.4], 'gold', name='prong_c'))
    return els


def katana(a):
    els = [box(a, [7.3, -10.0, 7.3], [8.7, 0.0, 8.7], 'wrap', name='tsuka'),
           box(a, [7.1, -10.8, 7.1], [8.9, -10.0, 8.9], 'gold', name='kashira'),
           box(a, [5.6, 0.0, 6.0], [10.4, 0.8, 10.0], 'dsteel', name='tsuba'),
           box(a, [7.1, 0.8, 7.3], [8.9, 1.8, 8.7], 'gold', name='habaki'),
           box(a, [7.3, 1.8, 7.6], [8.9, 27.0, 8.4], 'soul', name='blade'),
           box(a, [7.0, 1.8, 7.7], [7.3, 26.0, 8.3], 'glow_blue', name='edge'),
           box(a, [7.5, 27.0, 7.65], [8.7, 29.0, 8.35], 'soul', name='kissaki')]
    for k in range(4): els.append(box(a, [7.2, -9 + k * 2.5, 7.2], [8.8, -8.4 + k * 2.5, 8.8], 'dsteel', name=f'ito_{k}'))
    return els


def spear(a):
    return [box(a, [7.35, -12.0, 7.35], [8.65, 10.0, 8.65], 'lacquer', name='shaft'),
            box(a, [7.1, -13.0, 7.1], [8.9, -12.0, 8.9], 'gold', name='butt'),
            box(a, [7.0, 10.0, 7.0], [9.0, 11.6, 9.0], 'gold', name='socket'),
            box(a, [7.3, 11.6, 7.6], [8.7, 22.0, 8.4], 'soul', name='blade'),
            box(a, [7.6, 22.0, 7.7], [8.4, 24.0, 8.3], 'soul', name='point'),
            box(a, [5.2, 11.6, 7.65], [7.3, 12.6, 8.35], 'soul', name='hook_l'),
            box(a, [4.6, 12.6, 7.7], [5.6, 15.4, 8.3], 'soul', name='barb_l'),
            box(a, [8.7, 11.6, 7.65], [10.8, 12.6, 8.35], 'soul', name='hook_r'),
            box(a, [10.4, 12.6, 7.7], [11.4, 15.4, 8.3], 'soul', name='barb_r'),
            box(a, [7.8, 13.0, 7.5], [8.2, 20.0, 8.5], 'glow_violet', name='inverse')]


def chain(a):
    els = []
    pts = [(8 + 5.5 * math.cos(t), 8 + 5.5 * math.sin(t)) for t in [i * math.pi * 2 / 12 for i in range(12)]]
    for i, (x, y) in enumerate(pts):
        mat = 'steel' if i % 2 == 0 else 'dsteel'
        els.append(box(a, [x - 0.9, y - 0.9, 7.2 + (i % 2) * 0.4], [x + 0.9, y + 0.9, 8.4 + (i % 2) * 0.4], mat, rot=None, name=f'link_{i}'))
    els.append(box(a, [12.6, 1.0, 7.4], [14.2, 4.0, 8.6], 'gold', rot=None, name='hook'))
    els.append(box(a, [13.6, 0.0, 7.5], [15.0, 1.4, 8.5], 'gold', rot=None, name='hook_tip'))
    els.append(box(a, [6.6, 6.6, 7.0], [9.4, 9.4, 9.0], 'cursed', rot=None, name='core'))
    return els


def cloud(a):
    els = []
    for k in range(3):
        y0 = -10 + k * 11
        els.append(box(a, [7.25, y0, 7.25], [8.75, y0 + 9.6, 8.75], 'lacquer', name=f'seg_{k}'))
        els.append(box(a, [7.0, y0 - 0.4, 7.0], [9.0, y0 + 0.8, 9.0], 'gold', name=f'cap_lo_{k}'))
        els.append(box(a, [7.0, y0 + 8.8, 7.0], [9.0, y0 + 10.0, 9.0], 'gold', name=f'cap_hi_{k}'))
        if k < 2: els.append(box(a, [7.6, y0 + 10.0, 7.6], [8.4, y0 + 11.0, 8.4], 'steel', name=f'link_{k}'))
    return els


def rope(a):
    els = []
    for k in range(4):
        r = 4.5 - k * 0.6
        for i in range(8):
            t = i * math.pi / 4
            x, y = 8 + r * math.cos(t), 6 + k * 1.6 + r * 0.35 * math.sin(t)
            els.append(box(a, [x - 1.0, y - 0.6, 8 + r * math.sin(t) * 0.0 - 1.0], [x + 1.0, y + 0.6, 9.0], 'rope', rot=None, name=f'coil_{k}_{i}'))
    els.append(box(a, [11.6, 10.0, 7.4], [12.6, 14.0, 8.6], 'rope', rot=None, name='end'))
    els.append(box(a, [11.4, 14.0, 7.2], [12.8, 15.0, 8.8], 'glow_violet', rot=None, name='end_frays'))
    return els


def inventory(a):
    els = []
    for i in range(10):  # a worm curled twice round: segments shrinking toward the tail
        t = i * 0.72
        r = 5.2 - i * 0.18
        x, z = 8 + r * math.cos(t), 8 + r * math.sin(t)
        s = 2.6 - i * 0.12
        els.append(box(a, [x - s / 2, 3.0 + i * 0.5, z - s / 2], [x + s / 2, 3.0 + i * 0.5 + s, z + s / 2], 'flesh', rot=None, name=f'seg_{i}'))
    els.append(box(a, [12.0, 2.6, 6.6], [15.0, 6.0, 9.6], 'flesh', rot=None, name='head'))
    els.append(box(a, [14.6, 3.6, 7.2], [15.2, 5.2, 8.8], 'eye', rot=None, name='eye'))
    els.append(box(a, [12.2, 2.4, 7.0], [15.0, 3.0, 9.2], 'cursed', rot=None, name='mouth'))
    return els


def basket(a):
    return [box(a, [3.0, 0.0, 3.0], [13.0, 9.0, 13.0], 'wicker', rot=None, name='body'),
            box(a, [2.6, 8.4, 2.6], [13.4, 9.6, 13.4], 'wicker', rot=None, name='rim'),
            box(a, [7.2, 9.6, 3.2], [8.8, 15.0, 4.4], 'wicker', rot=None, name='handle_a'),
            box(a, [7.2, 9.6, 11.6], [8.8, 15.0, 12.8], 'wicker', rot=None, name='handle_b'),
            box(a, [7.2, 14.0, 4.4], [8.8, 15.0, 11.6], 'wicker', rot=None, name='handle_top'),
            box(a, [3.4, 0.4, 3.4], [12.6, 8.6, 12.6], 'cloth', rot=None, faces=('up',), name='inside')]


def prison(a):
    els = [box(a, [3.0, 3.0, 3.0], [13.0, 13.0, 13.0], 'prison', rot=None, name='cube')]
    for f, (x0, y0, z0, x1, y1, z1) in {'n': (6.5, 7.5, 2.6, 9.5, 8.5, 3.0), 's': (6.5, 7.5, 13.0, 9.5, 8.5, 13.4),
                                         'e': (13.0, 7.5, 6.5, 13.4, 8.5, 9.5), 'w': (2.6, 7.5, 6.5, 3.0, 8.5, 9.5),
                                         'u': (6.5, 13.0, 7.5, 9.5, 13.4, 8.5)}.items():
        els.append(box(a, [x0, y0, z0], [x1, y1, z1], 'eye', rot=None, name='eye_' + f))
    for k, (x, y) in enumerate(((3.0, 3.0), (12.0, 3.0), (3.0, 12.0), (12.0, 12.0))):
        els.append(box(a, [x - 0.2, y - 0.2, 2.8], [x + 1.2, y + 1.2, 13.2], 'bone', rot=None, name=f'edge_{k}'))
    return els


def spectacles_sprite():
    im = Image.new('RGBA', (16, 16), CLEAR)
    frame, lens, glint = hx('#1A1620'), hx('#5A3E9A', 210), hx('#D8C8FF')
    for cx_, cy in ((4.5, 8.5), (11.5, 8.5)):
        for y in range(16):
            for x in range(16):
                d = math.hypot(x + 0.5 - cx_, y + 0.5 - cy)
                if d < 2.6: im.putpixel((x, y), lens)
                elif d < 3.5: im.putpixel((x, y), frame)
        im.putpixel((int(cx_ - 1), int(cy - 1.5)), glint)
    for x in range(7, 9): im.putpixel((x, 8), frame)
    for x in (0, 1): im.putpixel((x, 7), frame)
    for x in (14, 15): im.putpixel((x, 7), frame)
    return im


def spectacles_layer():
    im = Image.new('RGBA', (64, 32), CLEAR)
    frame, lens = hx('#1A1620'), hx('#5A3E9A', 200)
    # head front face is u 8..16, v 8..16; the glasses sit on the eye row (v 12..13), arms run back along the sides
    for x in range(8, 16): im.putpixel((x, 12), frame)
    for x in (9, 10, 13, 14): im.putpixel((x, 13), lens)
    for x in (8, 11, 12, 15): im.putpixel((x, 13), frame)
    for x in range(9, 11): im.putpixel((x, 14), frame)
    for x in range(13, 15): im.putpixel((x, 14), frame)
    for x in range(0, 8): im.putpixel((x, 12), frame)     # right side arm
    for x in range(16, 24): im.putpixel((x, 12), frame)   # left side arm
    return im


# ------------------------------------------------------------------------------------------------ forge block
def forge_textures():
    rnd = random.Random(9)
    soot = [hx('#141218'), hx('#1E1B24'), hx('#2A2631'), hx('#37323F')]
    def stone(seed, mouth=False, top=False):
        im = Image.new('RGBA', (16, 16))
        r = random.Random(seed)
        for y in range(16):
            for x in range(16):
                brick = (y // 4 + (x // 8 if (y // 4) % 2 else (x + 4) // 8)) % 2
                c = soot[min(3, int(1 + r.random() * 2))]
                if y % 4 == 3 or (x + (4 if (y // 4) % 2 else 0)) % 8 == 0: c = soot[0]
                if top:
                    c = mix(hx('#3A3A46'), hx('#5A5C6A'), r.random() * 0.4) if 2 <= x <= 13 and 3 <= y <= 12 else c
                im.putpixel((x, y), c)
        if mouth:
            for y in range(6, 15):
                for x in range(3, 13):
                    arch = (x - 7.5) ** 2 / 25 + (y - 14) ** 2 / 64 <= 1
                    if arch:
                        k = (y - 6) / 9
                        c = mix(hx('#E4D8FF'), hx('#6A40D8'), 0.3 + 0.5 * abs(x - 7.5) / 5)
                        c = mix(c, hx('#1A0E30'), max(0, 0.5 - k))
                        im.putpixel((x, y), c)
            for x in range(2, 14): im.putpixel((x, 5), hx('#6E5A2E'))
        return im
    stone(1).save(out('textures', 'block', 'cursed_forge_side.png'))
    stone(2, mouth=True).save(out('textures', 'block', 'cursed_forge_front.png'))
    stone(3, top=True).save(out('textures', 'block', 'cursed_forge_top.png'))
    an = Image.new('RGBA', (16, 16))
    for y in range(16):
        for x in range(16):
            an.putpixel((x, y), mix(hx('#2E2F38'), hx('#6A6C7C'), 0.25 + 0.4 * ((x + y) % 7 == 2) + rnd.random() * 0.1))
    an.save(out('textures', 'block', 'cursed_forge_anvil.png'))
    model = {'parent': 'minecraft:block/block', 'textures': {'particle': 'jjkcraft:block/cursed_forge_side', 'side': 'jjkcraft:block/cursed_forge_side',
             'front': 'jjkcraft:block/cursed_forge_front', 'top': 'jjkcraft:block/cursed_forge_top', 'anvil': 'jjkcraft:block/cursed_forge_anvil'},
             'elements': [
                 {'from': [0, 0, 0], 'to': [16, 11, 16], 'faces': {'north': {'uv': [0, 5, 16, 16], 'texture': '#front'},
                  'south': {'uv': [0, 5, 16, 16], 'texture': '#side'}, 'east': {'uv': [0, 5, 16, 16], 'texture': '#side'},
                  'west': {'uv': [0, 5, 16, 16], 'texture': '#side'}, 'up': {'uv': [0, 0, 16, 16], 'texture': '#top'},
                  'down': {'uv': [0, 0, 16, 16], 'texture': '#side'}}},
                 {'from': [4, 11, 5], 'to': [12, 13, 11], 'faces': {f: {'uv': [4, 4, 12, 10], 'texture': '#anvil'} for f in ('north', 'south', 'east', 'west', 'up', 'down')}},
                 {'from': [2, 13, 4], 'to': [14, 15.5, 12], 'faces': {f: {'uv': [2, 4, 14, 12], 'texture': '#anvil'} for f in ('north', 'south', 'east', 'west', 'up', 'down')}},
                 {'from': [14, 13.5, 6.5], 'to': [16, 15, 9.5], 'faces': {f: {'uv': [0, 0, 2, 3], 'texture': '#anvil'} for f in ('north', 'south', 'east', 'west', 'up', 'down')}},
             ]}
    with open(out('models', 'block', 'cursed_forge.json'), 'w') as f: json.dump(model, f, indent=1)
    with open(out('models', 'item', 'cursed_forge.json'), 'w') as f: json.dump({'parent': 'jjkcraft:block/cursed_forge'}, f, indent=1)
    bs = {'variants': {f'facing={d}': {'model': 'jjkcraft:block/cursed_forge', **({'y': y} if y else {})}
                       for d, y in (('north', 0), ('east', 90), ('south', 180), ('west', 270))}}
    with open(out('blockstates', 'cursed_forge.json'), 'w') as f: json.dump(bs, f, indent=1)


# ------------------------------------------------------------------------------------------------ move icons (16x16)
def icon_canvas():
    return [[CLEAR] * 16 for _ in range(16)]


def put(c, x, y, col):
    x, y = int(x), int(y)
    if 0 <= x < 16 and 0 <= y < 16 and col is not None:
        c[y][x] = col if col[3] >= 255 or c[y][x][3] == 0 else mix(c[y][x], (col[0], col[1], col[2], 255), col[3] / 255)


def outline(c, col=hx('#05060A')):
    add = []
    for y in range(16):
        for x in range(16):
            if c[y][x][3] > 0: continue
            if any(0 <= x + dx < 16 and 0 <= y + dy < 16 and c[y + dy][x + dx][3] > 160 for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1))): add.append((x, y))
    for x, y in add: c[y][x] = col


def grid(c, rows, cols, ox=0, oy=0):
    for y, row in enumerate(rows):
        for x, ch in enumerate(row):
            if ch in cols: put(c, ox + x, oy + y, cols[ch])


def save_icon(c, name):
    im = Image.new('RGBA', (16, 16))
    for y in range(16):
        for x in range(16): im.putpixel((x, y), c[y][x])
    im.save(out('textures', 'gui', 'move', name + '.png'))
    return im


GOLD, BR, BRD, PAR, IND, INK, GL = hx('#D8C080'), hx('#8A7238'), hx('#4A3A18'), hx('#E8D9A8'), hx('#4E48A0'), hx('#15121A'), hx('#FFF0B8')


def icon_gavel_strike():
    c = icon_canvas()
    grid(c, ['....HHHHH.......', '...HHHHHHH......', '...HHHHHHH......', '....HHHHH.......', '......W.........', '.......W........',
             '........W.......', '.........W......', '..........W.....', '...........W....'], {'H': BR, 'W': hx('#6E4A2E')}, 1, 0)
    for x in range(4, 8): put(c, x, 1, GOLD)
    # the impact seal below: a stamped bar with rays
    for x in range(3, 14): put(c, x, 13, GOLD)
    for x in range(5, 12): put(c, x, 14, BR)
    for k, (dx, dy) in enumerate(((-1, -1), (1, -1), (-2, 0), (2, 0))): put(c, 8 + dx * 3, 12 + dy, GL)
    outline(c)
    return c


def icon_gavel_grow():
    c = icon_canvas()
    for y in range(2, 9):
        for x in range(1, 10): put(c, x, y, BR if 3 <= y <= 7 else BRD)
    for y in range(3, 8): put(c, 1, y, IND); put(c, 9, y, IND)
    for i in range(6): put(c, 9 + i, 9 + i // 2 + i % 2, hx('#6E4A2E'))
    for k in range(7):  # the sweep arc
        a = math.radians(200 + k * 20)
        put(c, 8 + 7 * math.cos(a), 9 - 7 * math.sin(a) * 0.6, mix(PAR, CLEAR, 0.3))
    for x in range(3, 8): put(c, x, 3, GOLD)
    outline(c)
    return c


def icon_judgeman():
    c = icon_canvas()
    grid(c, ['......MMM.......', '.....MMMMM......', '.....MMSMM......', '.....MMSMM......', '.....MMSMM......', '....RRRRRRR.....',
             '...RRRRSRRRR....', '...RRPRRRPRR....', '..RRRPRRRPRRR...', '..RRRPRRRPRRR...', '..RRRPRRRPRRR...', '...RRRRRRRRR....',
             '...R.R.R.R.R....'], {'M': BR, 'S': GL, 'R': hx('#2B2438'), 'P': PAR}, 1, 1)
    for x in range(6, 9): put(c, x, 1, GOLD)
    outline(c)
    return c


def icon_executioners_sword():
    c = icon_canvas()
    for i in range(10):
        put(c, 4 + i, 11 - i, hx('#3A3A48')); put(c, 5 + i, 11 - i, hx('#6A6C7C')); put(c, 4 + i, 10 - i, GOLD if i % 3 == 0 else hx('#2A2A34'))
    for i in range(4): put(c, 1 + i, 14 - i, IND)
    for d in range(-2, 3): put(c, 5 + d, 12 + d, BR)
    put(c, 14, 1, GL)
    outline(c)
    return c


def main():
    item('judgeman_gavel', ['wood', 'brass', 'wrap', 'glow_gold'], 11, gavel, handheld())
    item('executioners_sword', ['dsteel', 'brass', 'wrap', 'glow_gold', 'glow_violet'], 12, exec_sword, handheld(0.85, 0.6, 6.0, 0.55))
    item('slaughter_demon', ['bone', 'dsteel', 'cursed', 'steel', 'eye'], 21, slaughter, handheld(0.85, 0.68, 4.0, 0.8))
    item('cursed_nunchaku', ['cursed', 'steel', 'glow_violet'], 22, nunchaku, handheld(0.8, 0.6, 3.0, 0.65))
    item('dragon_bone', ['leather', 'bone', 'steel', 'glow_blue'], 23, dragon, handheld(1.0, 0.6, 7.0, 0.5))
    item('kamutoke', ['dsteel', 'wrap', 'gold', 'glow_blue'], 24, kamutoke, handheld(0.85, 0.6, 4.0, 0.7))
    item('split_soul_katana', ['wrap', 'gold', 'dsteel', 'soul', 'glow_blue'], 25, katana, handheld(0.9, 0.6, 7.0, 0.5))
    item('inverted_spear_of_heaven', ['lacquer', 'gold', 'soul', 'glow_violet'], 26, spear, handheld(0.9, 0.6, 6.0, 0.5))
    item('chain_of_a_thousand_miles', ['steel', 'dsteel', 'gold', 'cursed'], 27, chain, held_object(0.6, 0.9))
    item('playful_cloud', ['lacquer', 'gold', 'steel'], 28, cloud, handheld(0.9, 0.6, 7.0, 0.5))
    item('black_rope', ['rope', 'glow_violet'], 29, rope, held_object(0.6, 0.9))
    item('inventory_curse', ['flesh', 'eye', 'cursed'], 30, inventory, held_object(0.6, 0.9))
    item('hollow_wicker_basket', ['wicker', 'cloth'], 31, basket, held_object(0.7, 0.85))
    item('prison_realm', ['prison', 'eye', 'bone'], 32, prison, held_object(0.5, 0.85))
    spectacles_sprite().save(out('textures', 'item', 'cursed_spectacles.png'))
    with open(out('models', 'item', 'cursed_spectacles.json'), 'w') as f:
        json.dump({'parent': 'minecraft:item/generated', 'textures': {'layer0': 'jjkcraft:item/cursed_spectacles'}}, f, indent=1)
    spectacles_layer().save(out('textures', 'models', 'armor', 'cursed_spectacles_layer_1.png'))
    Image.new('RGBA', (64, 32), CLEAR).save(out('textures', 'models', 'armor', 'cursed_spectacles_layer_2.png'))
    forge_textures()
    icons = [(n, save_icon(f(), n)) for n, f in (('gavel_strike', icon_gavel_strike), ('gavel_grow', icon_gavel_grow),
                                                  ('judgeman', icon_judgeman), ('executioners_sword', icon_executioners_sword))]
    if PREVIEW:
        S = 8
        sheet = Image.new('RGBA', (len(ITEMS) * 72 + 8, 160), (24, 26, 36, 255))
        for i, (n, (im, _)) in enumerate(ITEMS.items()): sheet.alpha_composite(im.resize((64, 64), Image.NEAREST), (8 + i * 72, 8))
        for i, (n, im) in enumerate(icons): sheet.alpha_composite(im.resize((64, 64), Image.NEAREST), (8 + i * 72, 88))
        sheet.save(PREVIEW)
    print('m5-e art: items', len(ITEMS), 'icons', len(icons))


main()
