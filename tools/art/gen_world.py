#!/usr/bin/env python3
"""M4 world art, drawn here:
- textures/entity/curse/shimmer.png  64x64 pale broken haze, what a non-sorcerer sees of a curse (drawn translucent
  over the curse's own model UVs, so any model reads as a rippling smudge of air, never as its real texture)
- textures/item/cursed_core_*.png    Cursed Core item icons (16x16): a lump of congealed cursed energy around a dark heart, one per curse
tier. Higher tiers are larger, more jagged, with brighter veins; Grade 2 and up show a slit eye in the heart, the
Special core is black with crimson-gold veins and two horn-like spurs.
Usage: python3 tools/art/gen_world.py <assets/jjkcraft dir> [preview.png]"""
import math, os, random, sys
from PIL import Image

OUT = sys.argv[1]
def hexc(h): h = h.lstrip('#'); return tuple(int(h[i:i + 2], 16) for i in (0, 2, 4))
def mix(a, b, t): return tuple(int(a[i] + (b[i] - a[i]) * t) for i in range(3))

TIERS = [  # id, radius, spikes, jag, body dark, body light, vein, vein hot, eye
    ('cursed_core_g4', 4.6, 5, 0.10, '#1c1726', '#5a4d6b', '#8a6fb0', '#c9b6ea', False),
    ('cursed_core_g3', 5.2, 6, 0.14, '#121a2e', '#3c5683', '#4f86d6', '#b8d6ff', False),
    ('cursed_core_g2', 5.7, 7, 0.17, '#0d1f1d', '#2f6a5f', '#3fc49c', '#c8ffe9', True),
    ('cursed_core_g1', 6.1, 8, 0.22, '#240b10', '#6e1c27', '#e0384f', '#ffc2b0', True),
    ('cursed_core_special', 6.4, 9, 0.24, '#060507', '#2a2128', '#ff2a3d', '#ffd36b', True),
]

def icon(spec, seed):
    name, R, spikes, jag, dark, light, vein, hot, eye = spec
    dark, light, vein, hot = hexc(dark), hexc(light), hexc(vein), hexc(hot)
    rnd = random.Random(seed)
    phase = [rnd.random() * 6.28 for _ in range(3)]
    cx, cy = 7.5, 8.2
    def radius(a):
        r = R * (1 + jag * math.sin(a * spikes + phase[0]) + jag * 0.5 * math.sin(a * (spikes * 2 + 1) + phase[1]))
        if name == 'cursed_core_special':  # two spurs up-left and up-right
            for s in (-2.2, -0.95):
                d = math.atan2(math.sin(a - s), math.cos(a - s))
                r += 2.6 * max(0, 1 - abs(d) / 0.28)
        return r
    img = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    inside = [[False] * 16 for _ in range(16)]
    for y in range(16):
        for x in range(16):
            dx, dy = x + 0.5 - cx - 0.5, y + 0.5 - cy - 0.5
            a = math.atan2(dy, dx)
            if math.hypot(dx, dy * 1.08) <= radius(a): inside[y][x] = True
    # shading: lit from the top left, a dark heart in the middle
    for y in range(16):
        for x in range(16):
            if not inside[y][x]: continue
            dx, dy = x - cx, y - cy
            d = math.hypot(dx, dy) / R
            lit = max(0.0, min(1.0, 0.55 - (dx + dy) / (R * 2.4)))
            c = mix(dark, light, lit * (0.35 + 0.65 * min(1, d)))
            img.putpixel((x, y), c + (255,))
    # veins: walks from the heart outwards, hot near the heart
    for k in range(3 + spikes // 3):
        a = phase[2] + k * 2.399 + rnd.uniform(-0.3, 0.3)
        px, py = cx, cy
        for step in range(12):
            a += rnd.uniform(-0.55, 0.55)
            px += math.cos(a) * 0.8; py += math.sin(a) * 0.8
            ix, iy = int(round(px)), int(round(py))
            if not (0 <= ix < 16 and 0 <= iy < 16) or not inside[iy][ix]: break
            t = step / 11
            img.putpixel((ix, iy), mix(hot, vein, min(1, t * 1.4)) + (255,))
    # heart: a slit eye (Grade 2 up) or a dark pit
    hx, hy = int(round(cx)), int(round(cy))
    if eye:
        for ox in (-1, 0, 1):
            img.putpixel((hx + ox, hy), hot + (255,))
        img.putpixel((hx, hy), (10, 4, 6, 255))
        img.putpixel((hx, hy - 1), mix(dark, vein, 0.4) + (255,))
        img.putpixel((hx, hy + 1), mix(dark, vein, 0.4) + (255,))
    else:
        img.putpixel((hx, hy), mix(dark, hot, 0.25) + (255,))
    # one bright glint top left
    for y in range(16):
        for x in range(16):
            if inside[y][x] and (x == 0 or not inside[y][x - 1]) and (y == 0 or not inside[y - 1][x]):
                if x < cx and y < cy - 1:
                    img.putpixel((x + 1, y + 1), mix(light, (255, 255, 255), 0.55) + (255,)); break
        else: continue
        break
    # 1 px dark outline
    out = img.copy()
    for y in range(16):
        for x in range(16):
            if inside[y][x]: continue
            if any(0 <= x + ox < 16 and 0 <= y + oy < 16 and inside[y + oy][x + ox] for ox, oy in ((1, 0), (-1, 0), (0, 1), (0, -1))):
                out.putpixel((x, y), mix(dark, (0, 0, 0), 0.5) + (255,))
    return out

os.makedirs(os.path.join(OUT, 'textures', 'item'), exist_ok=True)
os.makedirs(os.path.join(OUT, 'models', 'item'), exist_ok=True)
icons = []
for i, spec in enumerate(TIERS):
    im = icon(spec, 1301 + i * 17)
    im.save(os.path.join(OUT, 'textures', 'item', spec[0] + '.png'))
    with open(os.path.join(OUT, 'models', 'item', spec[0] + '.json'), 'w') as f:
        f.write('{\n  "parent": "minecraft:item/generated",\n  "textures": {\n    "layer0": "jjkcraft:item/%s"\n  }\n}\n' % spec[0])
    icons.append(im)
if len(sys.argv) > 2:
    sheet = Image.new('RGBA', (16 * 5 + 24, 20), (40, 40, 48, 255))
    for i, im in enumerate(icons): sheet.alpha_composite(im, (4 + i * 20, 2))
    sheet.resize((sheet.width * 8, sheet.height * 8), Image.NEAREST).save(sys.argv[2])

# ------------------------------------------------------------------ heat shimmer haze
def shimmer():
    rnd = random.Random(77)
    waves = [(rnd.uniform(0.15, 0.5), rnd.uniform(0.15, 0.5), rnd.uniform(0, 6.28)) for _ in range(5)]
    im = Image.new('RGBA', (64, 64), (0, 0, 0, 0))
    for y in range(64):
        for x in range(64):
            v = sum(math.sin(x * a + y * b + p) for a, b, p in waves) / len(waves)
            streak = 0.5 + 0.5 * math.sin(y * 0.9 + 1.7 * math.sin(x * 0.21))  # horizontal heat bands
            k = max(0.0, min(1.0, (v * 0.5 + 0.5) * 1.3 - 0.25)) * (0.45 + 0.55 * streak)
            if k < 0.12: continue
            im.putpixel((x, y), (int(220 + 35 * k), int(228 + 27 * k), 255, int(255 * min(1, k * 1.15))))
    return im
os.makedirs(os.path.join(OUT, 'textures', 'entity', 'curse'), exist_ok=True)
shimmer().save(os.path.join(OUT, 'textures', 'entity', 'curse', 'shimmer.png'))
