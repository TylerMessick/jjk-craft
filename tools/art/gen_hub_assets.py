#!/usr/bin/env python3
"""Hub block/item/GUI art for Jujutsu Craft M4, all drawn here: mission board, Detention Center veil, finger vault,
the 20 Cursed Finger icons and the mission board screen. Writes models, blockstates and textures under assets/jjkcraft.
Usage: python3 tools/art/gen_hub_assets.py"""
import json, math, os, random
from PIL import Image, ImageDraw, ImageFilter

A = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..', 'src', 'main', 'resources', 'assets', 'jjkcraft')

def out(*p):
    f = os.path.join(A, *p); os.makedirs(os.path.dirname(f), exist_ok=True); return f

def jdump(obj, *p):
    with open(out(*p), 'w') as f: json.dump(obj, f, indent=1)

def H(h, a=255):
    h = h.lstrip('#'); return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16), a)

def mix(a, b, t):
    t = max(0, min(1, t)); return tuple(int(round(a[i] + (b[i] - a[i]) * t)) for i in range(len(a)))

def h2(x, y, s=0):
    n = (x * 374761393 + y * 668265263 + s * 1442695041) & 0xffffffff
    n = ((n ^ (n >> 13)) * 1274126177) & 0xffffffff
    return ((n ^ (n >> 16)) & 0xffff) / 65535.0

def vn(x, y, s=0):
    ix, iy = math.floor(x), math.floor(y); fx, fy = x - ix, y - iy
    sx, sy = fx * fx * (3 - 2 * fx), fy * fy * (3 - 2 * fy)
    a, b, c, d = h2(ix, iy, s), h2(ix + 1, iy, s), h2(ix, iy + 1, s), h2(ix + 1, iy + 1, s)
    return (a + (b - a) * sx) + ((c + (d - c) * sx) - (a + (b - a) * sx)) * sy

WOOD_D, WOOD_M, WOOD_L = H('#2E1D14'), H('#4A3020'), H('#6B4A30')
PAPER, PAPER_D, INK, SEAL = H('#E6DAB8'), H('#BFAE86'), H('#3A2A20'), H('#9E1F2B')
TILE, TILE_L = H('#2B2C33'), H('#41434D')

# ===================================================================== mission board block (32x32 texture, 2 px per unit)
def board_tex():
    im = Image.new('RGBA', (32, 32)); p = im.load()
    for x in range(32):
        for y in range(32):
            # 0..15 x 0..15: planks (vertical grain); 16..31 x 0..15: dark post; 0..15 x 16..31: paper; 16..31 x 16..31: roof tile
            if y < 16 and x < 16:
                g = vn(x * 0.4, y * 0.08, 1) * 0.6 + h2(x, y, 2) * 0.4
                c = mix(WOOD_M, WOOD_L, g)
                if x % 5 == 0: c = mix(c, WOOD_D, 0.6)
            elif y < 16:
                g = vn(x * 0.5, y * 0.12, 3); c = mix(WOOD_D, WOOD_M, g * 0.7)
            elif x < 16:
                g = h2(x, y, 4); c = mix(PAPER, PAPER_D, g * 0.35 + (0.4 if x in (0, 15) or y in (16, 31) else 0))
                if 18 <= y <= 29 and 2 <= x <= 13 and y % 3 == 0 and h2(x // 2, y, 5) > 0.25: c = mix(c, INK, 0.75)
                if 26 <= y <= 29 and 10 <= x <= 13: c = SEAL
            else:
                g = h2(x // 2, y // 2, 6); c = mix(TILE, TILE_L, g * 0.6 + (0.35 if (y - 16) % 4 == 0 else 0))
            p[x, y] = c
    im.save(out('textures', 'block', 'mission_board.png'))

def el(fr, to, tex_face, rot=None, faces='nsewud'):
    """A model element with every listed face using the same texture region (uv in 0..16)."""
    names = {'n': 'north', 's': 'south', 'e': 'east', 'w': 'west', 'u': 'up', 'd': 'down'}
    e = {'from': fr, 'to': to, 'faces': {names[f]: {'texture': tex_face[0], 'uv': tex_face[1]} for f in faces}}
    if rot: e['rotation'] = rot
    return e

def board_model():
    plank, post, paper, tile = ('#t', [0, 0, 8, 8]), ('#t', [8, 0, 16, 8]), ('#t', [0, 8, 8, 16]), ('#t', [8, 8, 16, 16])
    els = [
        el([0, 0, 7], [2, 28, 9], post), el([14, 0, 7], [16, 28, 9], post),             # posts
        el([1.5, 8, 7.4], [14.5, 24, 8.6], plank),                                         # board
        el([1, 24, 6.5], [15, 25, 9.5], post),                                            # top beam
        el([1, 7, 6.8], [15, 8, 9.2], post),                                              # bottom rail
        el([2.5, 15.5, 7.1], [7.5, 22.5, 7.4], paper, faces='nsewud'),                     # notices (front = north)
        el([8.5, 14, 7.1], [13.5, 22, 7.4], paper),
        el([4, 9, 7.1], [11, 14.5, 7.4], paper),
        el([-1, 27, 2.5], [17, 28.2, 8.4], tile, rot={'origin': [8, 28, 8], 'axis': 'x', 'angle': -22.5}),
        el([-1, 27, 7.6], [17, 28.2, 13.5], tile, rot={'origin': [8, 28, 8], 'axis': 'x', 'angle': 22.5}),
        el([-1.5, 28.2, 7], [17.5, 29.4, 9], post),                                        # ridge
    ]
    jdump({'parent': 'minecraft:block/block', 'textures': {'t': 'jjkcraft:block/mission_board', 'particle': 'jjkcraft:block/mission_board'},
           'elements': els,
           'display': {'gui': {'rotation': [30, 225, 0], 'translation': [0, -3, 0], 'scale': [0.42, 0.42, 0.42]},
                       'ground': {'scale': [0.25, 0.25, 0.25]}, 'fixed': {'scale': [0.45, 0.45, 0.45], 'translation': [0, -4, 0]},
                       'thirdperson_righthand': {'rotation': [75, 45, 0], 'translation': [0, 2.5, 0], 'scale': [0.3, 0.3, 0.3]},
                       'firstperson_righthand': {'rotation': [0, 45, 0], 'scale': [0.3, 0.3, 0.3]}}},
          'models', 'block', 'mission_board.json')
    jdump({'variants': {f'facing={f}': {'model': 'jjkcraft:block/mission_board', **({'y': r} if r else {})}
                        for f, r in (('north', 0), ('east', 90), ('south', 180), ('west', 270))}}, 'blockstates', 'mission_board.json')
    jdump({'parent': 'jjkcraft:block/mission_board'}, 'models', 'item', 'mission_board.json')

# ===================================================================== detention veil (animated 16x16, 12 frames)
def veil():
    F = 12
    im = Image.new('RGBA', (16, 16 * F)); p = im.load()
    for f in range(F):
        t = f / F * math.pi * 2
        for x in range(16):
            for y in range(16):
                u, v = x / 16, y / 16
                sw = vn(u * 3 + math.cos(t) * 0.6, v * 3 + math.sin(t) * 0.6, 7) * 0.6 + vn(u * 7 - math.sin(t), v * 7 + math.cos(t), 8) * 0.4
                vein = abs(math.sin((u + v * 0.6) * 9 + sw * 6 + t)) < 0.16
                c = mix(H('#05010303'[:7], 235), H('#1C0610', 225), sw)
                if vein: c = mix(c, H('#7A1426', 235), 0.75)
                if sw > 0.72: c = mix(c, H('#3A0A16', 230), 0.6)
                p[x, y + 16 * f] = c
    im.save(out('textures', 'block', 'detention_gate.png'))
    jdump({'animation': {'frametime': 3, 'interpolate': True}}, 'textures', 'block', 'detention_gate.png.mcmeta')
    jdump({'parent': 'minecraft:block/block', 'render_type': 'minecraft:translucent', 'textures': {'v': 'jjkcraft:block/detention_gate', 'particle': 'jjkcraft:block/detention_gate'},
           'elements': [{'from': [0, 0, 6], 'to': [16, 16, 10], 'shade': False,
                         'faces': {d: {'texture': '#v', 'uv': [0, 0, 16, 16]} for d in ('north', 'south')}},
                        {'from': [0, 0, 7.9], 'to': [16, 16, 8.1], 'shade': False,
                         'faces': {d: {'texture': '#v', 'uv': [4, 4, 12, 12]} for d in ('north', 'south')}}]},
          'models', 'block', 'detention_gate.json')
    jdump({'variants': {'': {'model': 'jjkcraft:block/detention_gate'}}}, 'blockstates', 'detention_gate.json')

# ===================================================================== finger vault (32x32)
def vault():
    im = Image.new('RGBA', (32, 32)); p = im.load()
    for x in range(32):
        for y in range(32):
            if x < 16 and y < 16:     # bone plinth
                g = vn(x * 0.5, y * 0.5, 9); c = mix(H('#B8A988'), H('#E3D7BC'), g)
                if h2(x, y, 10) < 0.06: c = mix(c, H('#6E6248'), 0.6)
            elif y < 16:              # reliquary: black lacquer with gold rim
                c = H('#15100F') if not (x in (16, 31) or y in (0, 15)) else H('#8C6A2A')
                if vn(x * 0.8, y * 0.8, 11) > 0.8: c = mix(c, H('#3A1416'), 0.6)
            elif x < 16:              # talisman paper with red sigil
                c = mix(PAPER, PAPER_D, h2(x, y, 12) * 0.3)
                if x in (6, 7, 8, 9) and 18 <= y <= 30 and (y % 4 != 1): c = SEAL
                if y in (19, 25) and 4 <= x <= 11: c = SEAL
            else:                     # the finger inside (seen when open): grey-violet flesh, black nail
                g = vn(x * 0.7, y * 0.7, 13); c = mix(H('#5D4A55'), H('#8A7280'), g)
                if y > 27: c = H('#1A1214')
            p[x, y] = c
    im.save(out('textures', 'block', 'finger_vault.png'))
    bone, box, paper, flesh = ('#t', [0, 0, 8, 8]), ('#t', [8, 0, 16, 8]), ('#t', [0, 8, 8, 16]), ('#t', [8, 8, 16, 16])
    base = [el([2, 0, 2], [14, 4, 14], bone), el([3, 4, 3], [13, 5, 13], box)]
    closed = base + [el([4, 5, 4], [12, 11, 12], box), el([3.5, 11, 3.5], [12.5, 12.5, 12.5], box),
                     el([7, 5, 3.9], [9, 12.6, 4.1], paper), el([7, 5, 11.9], [9, 12.6, 12.1], paper),
                     el([3.9, 5, 7], [4.1, 12.6, 9], paper), el([11.9, 5, 7], [12.1, 12.6, 9], paper),
                     el([7, 12.5, 4], [9, 12.7, 12], paper), el([4, 12.6, 7], [12, 12.8, 9], paper)]
    opened = base + [el([4, 5, 4], [12, 10, 12], box), el([7.2, 9, 7.6], [8.8, 13, 9.2], flesh),
                     el([3, 10, 7], [13, 11.5, 15], box, rot={'origin': [8, 10, 12], 'axis': 'x', 'angle': 22.5}),
                     el([7, 5, 3.9], [9, 9, 4.1], paper), el([11.9, 5, 7], [12.1, 8, 9], paper)]
    for name, els in (('finger_vault', closed), ('finger_vault_open', opened)):
        jdump({'parent': 'minecraft:block/block', 'textures': {'t': 'jjkcraft:block/finger_vault', 'particle': 'jjkcraft:block/finger_vault'},
               'elements': els}, 'models', 'block', name + '.json')
    jdump({'variants': {f'facing={f},open={o}': {'model': 'jjkcraft:block/finger_vault' + ('_open' if o == 'true' else ''), **({'y': r} if r else {})}
                        for f, r in (('north', 0), ('east', 90), ('south', 180), ('west', 270)) for o in ('false', 'true')}},
          'blockstates', 'finger_vault.json')

# ===================================================================== the 20 Cursed Finger icons
def finger(i):
    rr = random.Random(500 + i)
    im = Image.new('RGBA', (16, 16), (0, 0, 0, 0)); p = im.load()
    # a crooked, mummified finger lying corner to corner: three segments with knuckles, a black nail, a talisman wrap
    ang = math.radians(-45 + rr.uniform(-12, 12))
    bend = rr.uniform(-0.35, 0.35)
    L = 12.5 + rr.uniform(-0.8, 0.8)
    base = (2.6 + rr.uniform(-0.4, 0.4), 13.2 + rr.uniform(-0.4, 0.4))
    pts = []
    for k in range(40):
        t = k / 39
        a = ang + bend * t * t * 1.4
        pts.append((base[0] + math.cos(a) * L * t, base[1] + math.sin(a) * L * t))
    skin_d, skin_m, skin_l = H('#2A1C24'), H('#5E4552'), H('#8C7480')
    nail = H('#0F0A0C')
    wrap_t = rr.uniform(0.18, 0.4)
    for y in range(16):
        for x in range(16):
            best, bt, bk = 99, 0, 0
            for k, (px, py) in enumerate(pts):
                d = math.hypot(x + 0.5 - px, y + 0.5 - py)
                if d < best: best, bt, bk = d, k / 39, k
            r = 2.25 - 0.7 * bt + (0.3 if abs(bt - 0.36) < 0.06 or abs(bt - 0.68) < 0.06 else 0)   # knuckles swell
            if best < r + 0.3:
                # which side of the bone line: the top-left side catches the light
                k2 = min(bk + 1, 39)
                tx, ty = pts[k2][0] - pts[max(bk - 1, 0)][0], pts[k2][1] - pts[max(bk - 1, 0)][1]
                side = (x + 0.5 - pts[bk][0]) * ty - (y + 0.5 - pts[bk][1]) * tx
                lit = 0.5 + 0.5 * max(-1, min(1, -side / max(r, 0.5)))
                c = mix(skin_d, skin_l, 0.25 + 0.75 * lit * (1 - best / (r + 0.3)) + 0.2 * lit)
                if abs(bt - 0.36) < 0.025 or abs(bt - 0.68) < 0.025: c = mix(c, skin_d, 0.65)   # knuckle creases
                if h2(x, y, i) < 0.12: c = mix(c, skin_d, 0.45)                    # cracks
                if bt > 0.84: c = mix(nail, H('#4A3A44'), lit * 0.8)                # nail
                if abs(bt - wrap_t) < 0.075: c = mix(PAPER, PAPER_D, 1 - lit) if (x + y + i) % 4 else SEAL   # talisman band
                if best > r - 0.2: c = mix(c, H('#100809'), 0.8)                    # outline
                p[x, y] = c
    im.save(out('textures', 'item', f'cursed_finger_{i + 1:02d}.png'))
    jdump({'parent': 'minecraft:item/generated', 'textures': {'layer0': f'jjkcraft:item/cursed_finger_{i + 1:02d}'}},
          'models', 'item', f'cursed_finger_{i + 1:02d}.json')

# ===================================================================== mission board screen (512x256)
def gui():
    W, Hh = 512, 256
    im = Image.new('RGBA', (W, Hh), (0, 0, 0, 0)); p = im.load()
    PW, PH = 300, 186
    for x in range(PW):
        for y in range(PH):
            frame = x < 8 or x >= PW - 8 or y < 26 or y >= PH - 24
            if frame:
                g = vn(x * 0.05, y * 0.5, 21) * 0.5 + vn(x * 0.3, y * 0.05, 22) * 0.5
                c = mix(WOOD_D, WOOD_M, g)
                if y < 22: c = mix(H('#1E1F25'), H('#33353E'), h2(x // 6, y // 3, 23) * 0.6 + (0.3 if y % 6 == 0 else 0))  # roof tiles
                if y in (22, 23, 24, 25): c = mix(WOOD_D, H('#120B07'), 0.4)
                if (x in (8, PW - 9) or y in (26, PH - 25)) and not y < 26: c = H('#120B07')
            else:
                # cork-and-wood backing
                g = vn(x * 0.25, y * 0.25, 24) * 0.6 + h2(x, y, 25) * 0.4
                c = mix(H('#5A3E28'), H('#7A5638'), g)
                if h2(x, y, 26) > 0.93: c = mix(c, H('#3F2A1B'), 0.55)
                elif h2(x, y, 27) > 0.96: c = mix(c, H('#9A7450'), 0.5)
            p[x, y] = c
    # paper notices 88x118 at (304,0) and (304,120)
    for v0, seed in ((0, 31), (120, 32)):
        rr = random.Random(seed)
        for x in range(88):
            for y in range(118):
                edge = min(x, 87 - x, y, 117 - y)
                torn = edge < 2 and h2(x, y, seed) < 0.55
                if torn: continue
                g = vn(x * 0.12, y * 0.12, seed) * 0.5 + h2(x, y, seed + 1) * 0.15
                c = mix(PAPER, PAPER_D, g + (0.25 if edge < 3 else 0))
                if 3 <= x <= 84 and 113 <= y <= 114: c = mix(c, PAPER_D, 0.6)
                p[304 + x, v0 + y] = c
    # "done" seal stamp 48x48 at (400,0): a ring with a cross-hatched centre, red, a little uneven
    for x in range(48):
        for y in range(48):
            d = math.hypot(x - 23.5, y - 23.5)
            ink = (19 < d < 23) or (d < 15 and ((x + y) % 7 < 2 or (x - y) % 9 < 2)) or (d < 3)
            if ink and h2(x, y, 40) > 0.18: p[400 + x, y] = (158, 31, 43, 200)
    # pin 12x12 at (452,0)
    for x in range(12):
        for y in range(12):
            d = math.hypot(x - 5.5, y - 5.5)
            if d < 4.5: p[452 + x, y] = mix(H('#C23A3A'), H('#5A1010'), d / 4.5 + (0.0 if x + y < 9 else 0.2))
    im.save(out('textures', 'gui', 'mission_board.png'))

board_tex(); board_model(); veil(); vault(); gui()
for i in range(20): finger(i)
# a 2x scale contact sheet of the finger icons for checking by eye
sheet = Image.new('RGBA', (20 * 34, 34), (40, 40, 48, 255))
for i in range(20):
    ic = Image.open(out('textures', 'item', f'cursed_finger_{i + 1:02d}.png')).resize((32, 32), Image.NEAREST)
    sheet.paste(ic, (i * 34 + 1, 1), ic)
sheet.save('/tmp/fingers.png')
print('hub assets written')
