#!/usr/bin/env python3
"""Shrine art (M5, our own): the five technique-bar icons (16x16 pixel art in Shrine's palette: blood #8B0000, near-black
#1A0000, bone #E8DCC4, accent #FF2A3D) and the three title cards (Fuga, World-Cutting Slash, Domain Expansion:
Malevolent Shrine) in the M2/M3 dry-brush style: glyph outlines from IPA Gothic (IPA Font License), light brush strokes
in a thick dark outline over a dry swipe in the technique colour.
Usage: python3 tools/art/gen_shrine.py [assets/jjkcraft dir]"""
import math, os, random, sys
from PIL import Image, ImageDraw, ImageFilter, ImageFont

ROOT = sys.argv[1] if len(sys.argv) > 1 else os.path.join(os.path.dirname(__file__), '..', '..', 'src', 'main', 'resources', 'assets', 'jjkcraft')
FONT = '/usr/share/fonts/opentype/ipafont-gothic/ipag.ttf'
N = 16


def hx(s, a=255):
    s = s.lstrip('#'); return (int(s[0:2], 16), int(s[2:4], 16), int(s[4:6], 16), a)


BLOOD, DARK, BONE, ACC = hx('#8B0000'), hx('#1A0000'), hx('#E8DCC4'), hx('#FF2A3D')
HOT, FIRE, EMBER, OUT = hx('#FFF2E0'), hx('#FF6A1A'), hx('#C21A10'), hx('#05060A')
CLEAR = (0, 0, 0, 0)


class Icon:
    def __init__(self):
        self.im = Image.new('RGBA', (N, N), CLEAR)
        self.px = self.im.load()

    def put(self, x, y, c):
        x, y = int(round(x)), int(round(y))
        if 0 <= x < N and 0 <= y < N: self.px[x, y] = c

    def line(self, x0, y0, x1, y1, c, w=1):
        n = int(max(abs(x1 - x0), abs(y1 - y0)) * 2) + 1
        for i in range(n + 1):
            t = i / n; x = x0 + (x1 - x0) * t; y = y0 + (y1 - y0) * t
            for dx in range(w):
                self.put(x + dx * 0.5, y - dx * 0.5, c)

    def outline(self):
        src = self.im.copy(); sp = src.load()
        for y in range(N):
            for x in range(N):
                if sp[x, y][3]: continue
                if any(0 <= x + dx < N and 0 <= y + dy < N and sp[x + dx, y + dy][3] for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1))):
                    self.px[x, y] = OUT
        return self.im


def dismantle():
    c = Icon()
    c.line(2, 13, 13, 2, BLOOD, 2)        # the cut's red edge
    c.line(2.5, 13, 13.5, 2, BONE)        # the 1-frame white line
    c.put(8, 7, HOT); c.put(7, 8, HOT)
    c.line(9, 12, 12, 9, DARK)            # the groove it left
    return c.outline()


def cleave():
    c = Icon()
    palm = ['....bbb.b.', '..b.bbb.bb', '.bb.bbbbbb', '.bbbbbbbbb', '.bbbbbbbb.', '..bbbbbbb.', '..bbbbbb..', '...bbbbb..', '...bbbb...']
    for y, row in enumerate(palm):
        for x, ch in enumerate(row):
            if ch == 'b': c.put(x + 3, y + 4, BONE if (x + y) % 5 else hx('#C9BCA4'))
    c.line(2, 3, 13, 14, ACC); c.line(13, 3, 3, 13, BLOOD); c.line(8, 2, 8, 14, ACC)
    return c.outline()


def dismantle_web():
    c = Icon()
    for y in range(2, 14):
        for x in range(2, 14):
            a, b = (x + y) % 4 == 0, (x - y) % 4 == 0
            if a and b: c.put(x, y, BONE)
            elif a or b: c.put(x, y, ACC if (x + y) % 8 < 4 else BLOOD)
    return c.outline()


def fuga():
    c = Icon()
    c.line(2, 13, 11, 4, EMBER, 2)        # shaft
    c.line(2.5, 13, 11.5, 4, FIRE)
    for (x, y) in ((11, 2), (12, 3), (13, 4), (12, 4), (11, 3), (13, 2), (12, 2)):  # head
        c.put(x, y, HOT)
    for i, (x, y) in enumerate(((3, 10), (2, 9), (5, 12), (4, 13), (6, 9), (7, 8), (4, 8))):  # flame tongues off the tail
        c.put(x, y, FIRE if i % 2 else ACC)
    c.put(9, 6, HOT)
    return c.outline()


def world_cutting_slash():
    c = Icon()
    for y in range(2, 14):
        for x in range(2, 14):
            d = (x - 2) * 0.75 + (y - 13)       # signed distance to the cut line (rising left to right)
            if abs(d) < 0.8: c.put(x, y, OUT)
            elif -1.6 < d <= -0.8: c.put(x, y, BONE)
            elif 0.8 <= d < 1.6: c.put(x, y, ACC)
            else: c.put(x + (1 if d < 0 else 0), y + (-1 if d < 0 else 0), BLOOD if (x + y) % 3 else hx('#6E0000'))
    return c.outline()


ICONS = {'dismantle': dismantle, 'cleave': cleave, 'dismantle_web': dismantle_web, 'fuga': fuga, 'world_cutting_slash': world_cutting_slash}

# ---------------------------------------------------------------- title cards


def noise1(x, s): return (math.sin(x * 1.7 + s) * .5 + math.sin(x * 3.1 + s * 1.3) * .3 + math.sin(x * 5.9 + s * .7) * .2) * .5 + .5


def brush(mask, rnd, gap=0.2):
    w, h = mask.size
    soft = mask.filter(ImageFilter.MaxFilter(5)).filter(ImageFilter.GaussianBlur(2.2))
    soft = soft.transform(soft.size, Image.AFFINE, (1, -0.14, 34, 0.015, 1, -6), resample=Image.BICUBIC)
    px = soft.load(); ink = Image.new('L', (w, h), 0); ip = ink.load()
    for y in range(h):
        for x in range(w):
            v = px[x, y]
            if v < 40: continue
            n = noise1(x * 0.03 + y * 0.014, y * 0.021) - 0.5
            on = v > 118 + 44 * n
            if on and v < 160 and math.sin(y * 1.5 + math.sin(x * 0.03) * 2.5) > 0.72 and rnd.random() < gap:
                on = False
            ip[x, y] = 255 if on else 0
    return ink.filter(ImageFilter.GaussianBlur(1.0)).point(lambda v: 255 if v > 110 else 0)


def swipe_mask(w, h, rnd, y0, y1, thick):
    m = Image.new('L', (w, h), 0); sp = m.load()
    for x in range(40, w - 40):
        t = (x - 40) / (w - 80)
        cy = y0 + (y1 - y0) * t + 10 * math.sin(t * 5.0)
        half = thick * (math.sin(math.pi * min(1, t * 1.15)) ** 0.55) * (0.75 + 0.25 * noise1(t * 9, 1.3))
        for y in range(int(cy - half), int(cy + half) + 1):
            if 0 <= y < h:
                e = abs(y - cy) / max(half, 1)
                if e < 0.9 - 0.3 * noise1(x * 0.06, y * 0.05) or (e < 1 and rnd.random() < 0.2):
                    if not (math.sin(y * 1.1 + x * 0.012) > 0.78 and rnd.random() < 0.7 * t):
                        sp[x, y] = 255
    return m.filter(ImageFilter.GaussianBlur(1.4))


def compose(mask, sw, swipe_rgb, glow_rgb, fleck_rgb, rnd, w, h):
    ink = brush(mask, rnd)
    img = Image.new('RGBA', (w, h), (0, 0, 0, 0))
    img.paste(Image.new('RGBA', (w, h), swipe_rgb + (255,)), (0, 0), sw.point(lambda v: int(v * 0.8)))
    glow = ink.filter(ImageFilter.MaxFilter(17)).filter(ImageFilter.GaussianBlur(5))
    img.paste(Image.new('RGBA', (w, h), glow_rgb + (255,)), (0, 0), glow.point(lambda v: int(v * 0.5)))
    rim = ink.filter(ImageFilter.MaxFilter(9)).filter(ImageFilter.GaussianBlur(1.0))
    img.paste(Image.new('RGBA', (w, h), (6, 6, 12, 255)), (0, 0), rim.point(lambda v: 255 if v > 60 else int(v * 4)))
    img.paste(Image.new('RGBA', (w, h), (244, 240, 232, 255)), (0, 0), ink)
    sd = ImageDraw.Draw(img)
    for _ in range(22):
        cx, cy, r = rnd.randint(int(w * 0.45), w - 30), rnd.randint(int(h * 0.45), h - 20), rnd.choice([2, 3, 3, 4, 6])
        sd.ellipse((cx - r, cy - r, cx + r, cy + r), fill=fleck_rgb + (255,))
    return img


def small_card(out, text, swipe_rgb, glow_rgb, fleck_rgb, seed):
    """One line, drawn small low in the frame (like Hollow Purple's): 768x384 source, saved 384x192 with blur."""
    w, h = 768, 384
    rnd = random.Random(seed)
    mask = Image.new('L', (w, h), 0); d = ImageDraw.Draw(mask)
    size = 220
    while True:
        f = ImageFont.truetype(FONT, size); bb = d.textbbox((0, 0), text, font=f)
        if bb[2] - bb[0] <= w - 80 or size < 70: break
        size -= 8
    d.text(((w - (bb[2] - bb[0])) // 2 - bb[0] + 10, (h - (bb[3] - bb[1])) // 2 - bb[1]), text, font=f, fill=255)
    sw = swipe_mask(w, h, rnd, h * 0.72, h * 0.42, 70)
    compose(mask, sw, swipe_rgb, glow_rgb, fleck_rgb, rnd, w, h).resize((384, 192), Image.LANCZOS).save(out)
    with open(out + '.mcmeta', 'w') as fh: fh.write('{"texture": {"blur": true}}\n')


def domain_card(out, name, swipe_rgb, glow_rgb, fleck_rgb, seed):
    w, h = 1024, 512
    rnd = random.Random(seed)
    mask = Image.new('L', (w, h), 0); d = ImageDraw.Draw(mask)
    d.text((70, 34), '領域展開', font=ImageFont.truetype(FONT, 92), fill=255)
    text = '「' + name + '」'
    size = 190
    while True:
        big = ImageFont.truetype(FONT, size); bb = d.textbbox((0, 0), text, font=big)
        if bb[2] - bb[0] <= w - 90 or size < 90: break
        size -= 6
    d.text(((w - (bb[2] - bb[0])) // 2 - bb[0] + 10, 150 + (h - 190 - (bb[3] - bb[1])) // 2 - bb[1]), text, font=big, fill=255)
    sw = swipe_mask(w, h, rnd, h * 0.74, h * 0.50, 92)
    compose(mask, sw, swipe_rgb, glow_rgb, fleck_rgb, rnd, w, h).resize((768, 384), Image.LANCZOS).save(out)
    with open(out + '.mcmeta', 'w') as fh: fh.write('{"texture": {"blur": true}}\n')


def main():
    d = os.path.join(ROOT, 'textures', 'gui', 'move'); os.makedirs(d, exist_ok=True)
    sheet = Image.new('RGBA', (len(ICONS) * 168 + 8, 176), (24, 26, 36, 255))
    for i, (name, fn) in enumerate(ICONS.items()):
        im = fn(); im.save(os.path.join(d, name + '.png'))
        slot = Image.new('RGBA', (160, 160), (14, 16, 24, 230)); slot.alpha_composite(im.resize((160, 160), Image.NEAREST))
        sheet.alpha_composite(slot, (8 + i * 168, 8))
    if os.environ.get('ICON_SHEET'): sheet.save(os.environ['ICON_SHEET'])
    t = os.path.join(ROOT, 'textures', 'title')
    small_card(os.path.join(t, 'fuga.png'), '「開」', (194, 38, 16), (255, 140, 60), (255, 106, 26), 61)
    small_card(os.path.join(t, 'world_cutting_slash.png'), '世界を断つ斬撃', (139, 0, 0), (255, 42, 61), (232, 220, 196), 73)
    domain_card(os.path.join(t, 'domain_malevolent_shrine.png'), '伏魔御厨子', (139, 0, 0), (255, 42, 61), (139, 0, 0), 89)
    print('shrine icons:', len(ICONS), 'and 3 title cards')


main()
