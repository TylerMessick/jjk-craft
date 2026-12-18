#!/usr/bin/env python3
"""M5-b art, drawn here as original pixel art and brush cards (no copied art):
  textures/gui/move/<id>.png   16x16 technique-bar icons for the 18 Cursed Speech, Ratio, Boogie Woogie and Cursed
                               Spirit Manipulation moves, in each technique's palette (technique JSONs)
  textures/title/<id>.png      brush title cards for the Explode, Collapse and Uzumaki cinematics
  textures/item/throat_syrup.png + models/item/throat_syrup.json
Usage: python3 tools/art/gen_m5b_art.py [assets/jjkcraft dir] [--preview out.png]"""
import importlib.util, json, math, os, sys
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
args = sys.argv[1:]
PREVIEW = None
if '--preview' in args:
    i = args.index('--preview'); PREVIEW = args[i + 1]; del args[i:i + 2]
OUT = args[0] if args else os.path.join(HERE, '..', '..', 'src/main/resources/assets/jjkcraft')

def load(name):
    # gen_move_icons runs its own main on import: point it at a scratch folder so only this script writes here
    import tempfile
    spec = importlib.util.spec_from_file_location(name, os.path.join(HERE, name + '.py'))
    saved = sys.argv; sys.argv = [name, tempfile.mkdtemp(prefix='m5b_icons_')]
    m = importlib.util.module_from_spec(spec); spec.loader.exec_module(m)
    sys.argv = saved
    return m

mi = load('gen_move_icons')
sd = load('gen_straw_doll')
Canvas, hx, mix, N = mi.Canvas, mi.hx, mi.mix, mi.N

CS = dict(ink=hx('#101820'), teal=hx('#2F6F6A'), pale=hx('#BDEBE4'), gold=hx('#E0C060'), mid=hx('#5FA79C'), red=hx('#D8402E'))
RA = dict(soot=hx('#1E1B16'), gold=hx('#C9A227'), pale=hx('#F5E6B0'), red=hx('#E04A2A'), steel=hx('#B8B4AC'), steeld=hx('#5C5850'), cloth=hx('#E8E0C8'))
BW = dict(ink=hx('#1B1B24'), blue=hx('#3FB0D8'), pale=hx('#D6F4FF'), gold=hx('#FFC24A'), skin=hx('#C99A78'), skind=hx('#8A6248'))
SM = dict(ink=hx('#0E0A14'), violet=hx('#4B2A63'), lilac=hx('#B89BD9'), green=hx('#3FD18A'), deep=hx('#2A1838'), white=hx('#E8DDF5'))
ICONS = {}
def icon(fn): ICONS[fn.__name__] = fn; return fn

def seal(c, cx, cy, P, open_=0.0):
    """The Cursed Speech mouth seal: an eye ring and two fang hooks."""
    for a in range(0, 360, 20):
        r = 2.6
        c.put(cx + r * math.cos(math.radians(a)), cy + r * math.sin(math.radians(a)) * 0.8, P['gold'])
    c.put(cx, cy, P['gold']); c.put(cx, cy - 1, P['gold']); c.put(cx, cy + 1, P['pale'])
    for s in (-1, 1):
        for i in range(4):
            c.put(cx + s * (2 + open_ + i * 0.4), cy + 2 + i, P['gold'] if i < 2 else P['mid'])

def wave(c, ox, oy, P, n=3, spread=4, step=3):
    for k in range(n):
        r = 3 + k * step
        for a in range(-40, 41, 8):
            x = ox + r * math.cos(math.radians(a)); y = oy + r * math.sin(math.radians(a)) * spread / 4
            c.put(x, y, P['pale'] if k == 0 else P['teal'] if k == n - 1 else P['mid'])

@icon
def dont_move():
    c = Canvas(); P = CS
    seal(c, 4, 6, P)
    wave(c, 6, 7, P, 2, 4, 3)
    for y in (4, 7, 10):  # three clamp bands on a body
        c.line(10, y, 14, y, P['gold'])
    c.line(12, 3, 12, 12, P['pale']); c.line(10, 13, 14, 13, P['teal'])
    c.outline(); return c

@icon
def blast_away():
    c = Canvas(); P = CS
    seal(c, 3, 7, P, 0.6)
    wave(c, 5, 8, P, 3, 5, 3)
    for i in range(3): c.line(10 + i, 4 + i * 3, 15, 4 + i * 3, P['gold'])
    c.outline(); return c

@icon
def get_crushed():
    c = Canvas(); P = CS
    for x in range(2, 14):  # the falling weight: a concave lid
        y = 3 + int(1.5 * math.cos((x - 8) / 6 * math.pi / 2) * 1.2)
        c.put(x, y, P['pale']); c.put(x, y + 1, P['teal'])
    for x in (5, 8, 11): c.line(x, 6, x, 9, P['mid'])
    c.line(1, 12, 15, 12, P['ink']); c.line(1, 13, 15, 13, P['teal'])
    for dx in (-4, -2, 0, 2, 4): c.line(8, 12, 8 + dx, 14 + abs(dx) // 3, P['gold'])
    c.outline(); return c

@icon
def sleep():
    c = Canvas(); P = CS
    for x in range(3, 12):  # a closed eye
        y = 9 + int(round(2 * math.sin((x - 3) / 8 * math.pi)))
        c.put(x, y, P['pale'])
    for x in (4, 7, 10): c.line(x, 10 + (1 if x == 7 else 0), x, 12, P['teal'])
    for i, (x, y) in enumerate([(11, 5), (13, 3), (14, 1)]):  # rising curls
        c.put(x, y, P['gold']); c.put(x + 1, y, P['gold']); c.put(x, y + 1, P['mid'])
    c.outline(); return c

@icon
def explode():
    c = Canvas(); P = CS
    c.sphere(8, 8, 3.2, [P['teal'], P['mid'], P['pale'], P['gold']])
    for a in range(0, 360, 30):
        r0, r1 = 4.2, 7.2 if a % 60 == 0 else 6.0
        c.line(8 + r0 * math.cos(math.radians(a)), 8 + r0 * math.sin(math.radians(a)), 8 + r1 * math.cos(math.radians(a)), 8 + r1 * math.sin(math.radians(a)),
               P['gold'] if a % 60 == 0 else P['teal'])
    c.outline(); return c

@icon
def ratio_mark():
    c = Canvas(); P = RA
    c.line(4, 1, 4, 14, P['gold'])
    for i in range(1, 10):
        y = 14 - round(i * 13 / 10)
        c.line(5, y, 6 if i != 7 else 13, y, P['red'] if i == 7 else P['pale'])
    c.line(8, 2, 8, 13, P['steeld']); c.line(9, 2, 9, 13, P['steel'])  # the body measured
    c.put(11, 4, P['pale']); c.put(12, 4, P['red'])
    c.outline(); return c

@icon
def overtime():
    c = Canvas(); P = RA
    c.sphere(7, 7, 5.5, [P['soot'], P['gold'], P['gold'], P['pale']])
    c.disk(7, 7, 4.2, P['soot'])
    for h in range(12):
        a = math.radians(h * 30)
        c.put(7 + 3.6 * math.cos(a), 7 + 3.6 * math.sin(a), P['gold'] if h % 3 else P['pale'])
    c.line(7, 7, 7, 4, P['pale']); c.line(7, 7, 4, 9, P['red'])  # 18:00 after hours
    c.line(12, 10, 14, 15, P['red']); c.line(13, 10, 15, 14, P['red'])  # the loosened tie
    c.outline(); return c

@icon
def collapse():
    c = Canvas(); P = RA
    for y in range(2, 15):
        for x in range(2, 15):
            brick = ((y // 3) % 2 * 2 + x) % 4 == 0 or y % 3 == 0
            c.put(x, y, P['steeld'] if brick else P['steel'])
    for (x0, y0, x1, y1) in [(9, 9, 3, 4), (9, 9, 14, 3), (9, 9, 13, 14), (9, 9, 4, 13), (9, 9, 9, 2)]:
        c.line(x0, y0, x1, y1, P['gold'])
    c.line(2, 6, 14, 6, P['red'])
    c.put(9, 9, P['pale'])
    c.outline(); return c

@icon
def cleaver_rush():
    c = Canvas(); P = RA
    for y in range(N):  # a blunt blade wrapped in cloth, swung on a diagonal
        for x in range(N):
            u = (x - 3 + y - 12) / math.sqrt(2); v = (x - 3 - (y - 12)) / math.sqrt(2)
            if 2 <= v <= 12 and -2.2 <= u <= 1.6: c.put(x, y, P['cloth'] if int(v) % 3 else P['steel'])
            elif 0 <= v < 2 and -0.8 <= u <= 0.4: c.put(x, y, P['soot'])
    for i in range(3): c.line(1 + i * 2, 4 - i, 5 + i * 2, 1 - i, P['gold'])
    c.line(10, 14, 15, 9, P['red'])
    c.outline(); return c

def figure(c, x, y, col, dark):
    c.disk(x, y, 1.4, col)
    c.line(x, y + 1, x, y + 5, col); c.line(x - 2, y + 3, x + 2, y + 3, dark); c.line(x, y + 5, x - 1, y + 7, dark); c.line(x, y + 5, x + 1, y + 7, dark)

@icon
def swap_self():
    c = Canvas(); P = BW
    figure(c, 3, 4, P['pale'], P['blue']); figure(c, 12, 4, P['gold'], P['blue'])
    for i in range(7):  # crossing arcs
        t = i / 6
        c.put(4 + 7 * t, 2 - math.sin(t * math.pi) * 1.5 + 0.5, P['blue'])
        c.put(4 + 7 * t, 13 + math.sin(t * math.pi) * 1.5, P['gold'])
    c.put(11, 2, P['pale']); c.put(4, 14, P['pale'])
    c.outline(); return c

@icon
def swap_pair():
    c = Canvas(); P = BW
    c.sphere(4, 8, 2.6, [P['ink'], P['blue'], P['pale']]); c.sphere(12, 8, 2.6, [P['ink'], P['gold'], P['pale']])
    for i in range(9):
        t = i / 8
        c.put(4 + 8 * t, 4 - math.sin(t * math.pi) * 2, P['pale']); c.put(4 + 8 * t, 12 + math.sin(t * math.pi) * 2, P['pale'])
    c.put(3, 3, P['gold']); c.put(13, 13, P['gold'])
    c.outline(); return c

def palms(c, P, gap=0):
    for s in (-1, 1):
        x0 = 8 + s * (1 + gap)
        for y in range(4, 13):
            w = 3 if 6 <= y <= 11 else 2
            for k in range(w): c.put(x0 + s * k, y, P['skin'] if k < w - 1 else P['skind'])

@icon
def fake_clap():
    c = Canvas(); P = BW
    palms(c, P, 1)
    for y in (3, 8, 13):
        c.put(2, y, P['blue']); c.put(14, y, P['blue'])
    for y in range(2, 15, 2): c.put(8, y, P['pale'])  # a dashed line where a swap would be
    c.outline(); return c

@icon
def brother_rush():
    c = Canvas(); P = BW
    palms(c, P, 0)
    for a in (-60, -30, 0, 30, 60):
        for s in (-1, 1):
            r0, r1 = 5, 7
            c.line(8 + s * r0 * math.cos(math.radians(a)), 8 + r0 * math.sin(math.radians(a)), 8 + s * r1 * math.cos(math.radians(a)), 8 + r1 * math.sin(math.radians(a)), P['gold'] if a == 0 else P['blue'])
    c.put(8, 2, P['pale']); c.put(8, 14, P['pale'])
    c.outline(); return c

def ball(c, x, y, r, P, vein=None):
    c.sphere(x, y, r, [P['ink'], P['violet'], P['violet'], P['lilac']])
    if vein: c.put(x - 0.5, y + 0.5, vein); c.put(x + 0.5, y - 0.5, vein)

@icon
def absorb():
    c = Canvas(); P = SM
    for k in range(3):
        for a in range(0, 300, 18):
            r = 7 - k * 2 - a / 300 * 1.8
            c.put(8 + r * math.cos(math.radians(a + k * 120)), 8 + r * math.sin(math.radians(a + k * 120)), P['green'] if k == 0 else P['lilac'])
    ball(c, 8, 8, 2.6, P, P['green'])
    c.outline(); return c

@icon
def release():
    c = Canvas(); P = SM
    for x in range(2, 15): c.put(x, 14, P['deep'])
    for dx in (-5, -3, 3, 5): c.line(8, 14, 8 + dx, 15, P['green'])
    for k in range(2):
        for y in range(4, 14):
            t = (14 - y) / 10
            c.put(8 + math.sin(t * 6 + k * math.pi) * (3 - 1.5 * t), y, P['lilac'] if k else P['violet'])
    ball(c, 8, 4, 2.6, P, P['green'])
    c.outline(); return c

@icon
def roster_swap():
    c = Canvas(); P = SM
    for i, (x, y) in enumerate([(4, 4), (12, 4), (12, 12), (4, 12)]):
        ball(c, x, y, 2.0 if i else 2.6, P, P['green'] if i == 0 else None)
    for (x0, y0, x1, y1) in [(7, 3, 9, 3), (13, 7, 13, 9), (9, 13, 7, 13), (3, 9, 3, 7)]:
        c.line(x0, y0, x1, y1, P['lilac'])
    c.outline(); return c

@icon
def prism_serpent():
    c = Canvas(); P = SM
    pts = [(2 + i * 0.75, 8 + 4 * math.sin(i * 0.55)) for i in range(16)]
    cols = [P['green'], P['lilac'], P['white'], P['violet']]
    for i, (x, y) in enumerate(pts):
        w = 1.6 - i * 0.06
        c.disk(x, y, w, cols[(i // 2) % 4])
    c.put(pts[-1][0] + 1, pts[-1][1] - 1, P['green'])
    c.outline(); return c

@icon
def uzumaki():
    c = Canvas(); P = SM
    for k in range(3):
        for i in range(40):
            a = i * 0.32 + k * 2.09
            r = 0.6 + i * 0.17
            c.put(8 + r * math.cos(a), 8 + r * math.sin(a), [P['green'], P['lilac'], P['white']][k] if i > 6 else P['lilac'])
    ball(c, 8, 8, 1.8, P)
    c.outline(); return c

# ---------------------------------------------------------------- Throat Syrup (16x16)
def syrup():
    c = Canvas(); P = CS
    rows = ['......##........', '......##........', '.....####.......', '......##........', '.....####.......',
            '....######......', '...########.....', '..##########....', '..##########....', '..##########....',
            '..##########....', '..##########....', '...########.....', '....######......', '................', '................']
    for y, row in enumerate(rows):
        for x, ch in enumerate(row):
            if ch != '#': continue
            if y <= 4: col = hx('#8A6A3A') if y != 2 else hx('#B08A4A')
            elif y <= 6: col = hx('#C8E8E2')
            else: col = mix(hx('#C07A20'), hx('#E8B048'), (x - 2) / 10) if not (x == 3 and 7 < y < 12) else hx('#F8E0A0')
            c.put(x, y, col)
    for x in range(4, 9): c.put(x, 9, P['teal'])  # the seal label
    c.put(6, 8, P['gold']); c.put(6, 10, P['gold'])
    c.outline()
    return c

def main():
    d = os.path.join(OUT, 'textures', 'gui', 'move'); os.makedirs(d, exist_ok=True)
    ims = []
    for name, fn in ICONS.items():
        im = fn().image(); im.save(os.path.join(d, name + '.png')); ims.append((name, im))
    item = os.path.join(OUT, 'textures', 'item'); os.makedirs(item, exist_ok=True)
    syrup().image().save(os.path.join(item, 'throat_syrup.png'))
    md = os.path.join(OUT, 'models', 'item'); os.makedirs(md, exist_ok=True)
    json.dump({'parent': 'minecraft:item/generated', 'textures': {'layer0': 'jjkcraft:item/throat_syrup'}}, open(os.path.join(md, 'throat_syrup.json'), 'w'), indent=2)
    # brush title cards (our own glyph restyle of a system font, as the other cards)
    sd.brush_title('爆ぜろ', os.path.join(OUT, 'textures/title/explode.png'), (47, 111, 106), (224, 192, 96), seed=31)
    # four glyphs: the same brush at a smaller size so the card fits (brush_title's font size is fixed at 190)
    real = sd.ImageFont
    class Small:
        @staticmethod
        def truetype(f, size): return real.truetype(f, 112)
    sd.ImageFont = Small
    sd.brush_title('瓦落瓦落', os.path.join(OUT, 'textures/title/collapse.png'), (201, 162, 39), (224, 74, 42), seed=32)
    sd.ImageFont = real
    sd.brush_title('渦', os.path.join(OUT, 'textures/title/uzumaki.png'), (75, 42, 99), (63, 209, 138), seed=33)
    if PREVIEW:
        S = 8
        sheet = Image.new('RGBA', (len(ims) * (N * S + 6) + 6, N * S + 12), (24, 26, 36, 255))
        for i, (name, im) in enumerate(ims):
            slot = Image.new('RGBA', (N * S, N * S), (14, 16, 24, 255)); slot.alpha_composite(im.resize((N * S, N * S), Image.NEAREST))
            sheet.alpha_composite(slot, (6 + i * (N * S + 6), 6))
        sheet.save(PREVIEW)
    print('m5-b icons:', len(ims))

if __name__ == '__main__':
    main()
