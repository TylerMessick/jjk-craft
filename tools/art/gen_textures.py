#!/usr/bin/env python3
"""Procedural art for M1, all drawn here (no copied art):
- textures/fx/ce_flame.png        8-frame 16x32 blue-black flame flipbook (128x32), dark core, light edge
- textures/title/black_flash.png  brush-stroked 黒閃 title card (glyph outlines from IPA Gothic, restyled as dry brush)
- textures/entity/training_dummy.png (+ _glowmask)  64x64 straw/wood/cloth dummy with a paper talisman
- textures/item/training_dummy.png 16x16 icon
Usage: python3 tools/art/gen_textures.py <assets/jjkcraft dir>"""
import math, os, random, sys
from PIL import Image, ImageDraw, ImageFilter, ImageFont, ImageChops

OUT = sys.argv[1]
def path(*p):
    f = os.path.join(OUT, *p); os.makedirs(os.path.dirname(f), exist_ok=True); return f

def hexc(h, a=255): h = h.lstrip('#'); return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16), a)
def lerp(a, b, t): return tuple(int(a[i] + (b[i] - a[i]) * t) for i in range(len(a)))

# ------------------------------------------------------------------ CE flame flipbook
DARK, CORE, MID, LIGHT, RIM = hexc('#05061A'), hexc('#1B1F3B'), hexc('#3A5BFF'), hexc('#9DB4FF'), hexc('#DCE6FF')
def noise1(x, s): return (math.sin(x * 1.7 + s) * .5 + math.sin(x * 3.1 + s * 1.3) * .3 + math.sin(x * 5.9 + s * .7) * .2) * .5 + .5
fl = Image.new('RGBA', (128, 32), (0, 0, 0, 0))
def pn(x, y, k):
    # periodic noise in y (period 32 px over the 8-frame loop) so the flipbook loops seamlessly
    return (math.sin(x * 0.9 + math.sin(y * math.pi / 16 + k) * 1.4 + k * 2.1) * 0.5
            + math.sin(x * 1.9 - y * math.pi / 8 + k * 0.7) * 0.3 + math.sin(y * math.pi / 4 + x * 0.6 + k) * 0.2) * 0.5 + 0.5
for f in range(8):
    scroll = f * 4  # rises 4 px per frame -> loops after 8 frames
    for y in range(32):
        v = y / 31  # 0 top .. 1 bottom
        prof = (v / 0.75) ** 0.85 if v < 0.75 else math.sqrt(max(0.0, 1 - ((v - 0.75) / 0.25) ** 2))
        for x in range(16):
            u = (x - 7.5) / 8
            sway = 0.22 * math.sin(f / 8 * math.pi * 2 + v * 5) * (1 - v)
            n = pn(x, y + scroll, 1.7)
            width = 0.9 * prof * (0.72 + 0.4 * n)
            d = abs(u - sway) / max(width, 1e-3)
            # split tips: carve a notch near the top so the tongue forks
            if v < 0.45 and abs(u - sway) < 0.12 * (1 - v / 0.45) and pn(x * 2, y + scroll, 4.2) > 0.55: continue
            if d > 1.0: continue
            edge = d
            if edge > 0.84: c = lerp(LIGHT, RIM, (edge - .84) / .16)
            elif edge > 0.52: c = lerp(MID, LIGHT, (edge - .52) / .32)
            else: c = lerp(DARK, MID, (edge / .52) ** 1.4)
            a = 255 * (0.35 + 0.65 * min(1, edge * 1.4)) * min(1, v * 3.5)
            fl.putpixel((f * 16 + x, y), (c[0], c[1], c[2], max(0, min(255, int(a)))))
fl.save(path('textures', 'fx', 'ce_flame.png'))

# ------------------------------------------------------------------ brush title: 黒閃
def brush_title(text, out, w=512, h=256, seed=7):
    rnd = random.Random(seed)
    font = None
    for f in ['/usr/share/fonts/opentype/ipafont-gothic/ipag.ttf', '/usr/share/fonts/truetype/fonts-japanese-gothic.ttf']:
        if os.path.exists(f): font = ImageFont.truetype(f, 190); break
    mask = Image.new('L', (w, h), 0)
    d = ImageDraw.Draw(mask)
    bb = d.textbbox((0, 0), text, font=font)
    tx, ty = (w - (bb[2] - bb[0])) // 2 - bb[0], (h - (bb[3] - bb[1])) // 2 - bb[1]
    d.text((tx, ty), text, font=font, fill=255)
    # brush restyle: swell strokes, slant like a fast hand, wobble the outline with low-frequency noise
    soft = mask.filter(ImageFilter.MaxFilter(11)).filter(ImageFilter.GaussianBlur(3.5))
    soft = soft.transform(soft.size, Image.AFFINE, (1, -0.2, 30, 0.03, 1, -6), resample=Image.BICUBIC)
    px = soft.load()
    ink = Image.new('L', (w, h), 0); ip = ink.load()
    for y in range(h):
        for x in range(w):
            v = px[x, y]
            if v < 40: continue
            n = noise1(x * 0.045 + y * 0.02, y * 0.031) - 0.5
            on = v > 118 + 70 * n
            # dry-brush streaks only in the outer band of each stroke, heavier toward the right (stroke exits)
            if on and v < 235 and math.sin(y * 2.3 + math.sin(x * 0.05) * 2.5) > 0.55 and rnd.random() < 0.35 + 0.5 * (x / w):
                on = False
            ip[x, y] = 255 if on else 0
    ink = ink.filter(ImageFilter.GaussianBlur(0.7)).point(lambda v: 255 if v > 110 else 0)
    # a red brush swipe behind the ink, diagonal and tapered
    swipe = Image.new('L', (w, h), 0); sp = swipe.load()
    for x in range(40, w - 30):
        t = (x - 40) / (w - 70)
        cy = h * 0.62 - t * h * 0.18
        half = 34 * math.sin(math.pi * min(1, t * 1.15)) ** 0.6
        for y in range(int(cy - half), int(cy + half) + 1):
            if 0 <= y < h:
                e = abs(y - cy) / max(half, 1)
                if e < 0.92 - 0.25 * (noise1(x * 0.11, y * 0.07)) or (e < 1 and rnd.random() < 0.25):
                    if not (math.sin(y * 1.7 + x * 0.02) > 0.82 and rnd.random() < 0.6 * t):
                        sp[x, y] = 255
    swipe = swipe.filter(ImageFilter.GaussianBlur(0.8))
    img = Image.new('RGBA', (w, h), (0, 0, 0, 0))
    img.paste(Image.new('RGBA', (w, h), (196, 18, 28, 255)), (0, 0), swipe.point(lambda v: int(v * 0.8)))
    rim = ink.filter(ImageFilter.MaxFilter(5)).filter(ImageFilter.GaussianBlur(1.2))
    img.paste(Image.new('RGBA', (w, h), (255, 46, 46, 255)), (0, 0), rim.point(lambda v: int(v * 0.9)))
    img.paste(Image.new('RGBA', (w, h), (6, 4, 6, 255)), (0, 0), ink)
    # ink splatter off the stroke ends
    sd = ImageDraw.Draw(img)
    for _ in range(18):
        cx, cy, r = rnd.randint(int(w * 0.55), w - 20), rnd.randint(20, h - 20), rnd.choice([1, 2, 2, 3])
        sd.ellipse((cx - r, cy - r, cx + r, cy + r), fill=(6, 4, 6, 255))
    img = img.resize((w // 2, h // 2), Image.LANCZOS)
    img.save(out)
brush_title('黒閃', path('textures', 'title', 'black_flash.png'))

# ------------------------------------------------------------------ training dummy texture 64x64
tex = Image.new('RGBA', (64, 64), (0, 0, 0, 0))
glow = Image.new('RGBA', (64, 64), (0, 0, 0, 0))
rnd = random.Random(3)
def straw(x0, y0, w, h):
    for y in range(y0, y0 + h):
        for x in range(x0, x0 + w):
            base = hexc('#C9A55A') if (x + rnd.randint(0, 1)) % 3 else hexc('#B08A42')
            if rnd.random() < 0.08: base = hexc('#E2C27A')
            if (y - y0) % 5 == 0 and rnd.random() < 0.5: base = hexc('#8F6B2E')
            tex.putpixel((x, y), base)
def wood(x0, y0, w, h):
    for y in range(y0, y0 + h):
        for x in range(x0, x0 + w):
            c = hexc('#6B4A2B') if (x * 7 + y // 3) % 5 else hexc('#5A3D22')
            if rnd.random() < 0.05: c = hexc('#7D5A36')
            tex.putpixel((x, y), c)
def cloth(x0, y0, w, h):
    for y in range(y0, y0 + h):
        for x in range(x0, x0 + w):
            c = hexc('#2B2F4A') if (x + y) % 2 else hexc('#262A42')
            tex.putpixel((x, y), c)
def rope(x0, y0, w, h):
    for y in range(y0, y0 + h):
        for x in range(x0, x0 + w):
            tex.putpixel((x, y), hexc('#D8CBA4') if (x + y) % 3 else hexc('#A99A70'))
# UV layout (matches the geo file): head 0,0 (8x8x8 box -> 32x16); body 0,16 (10x12x6 -> 32x18); arms 32,16 (16x3x3 -> 38x6 strip);
# post 0,40 (2x14x2 -> 8x16); band 32,24 rope; talisman 40,34 (4x6 front)
straw(0, 0, 32, 16)
straw(0, 16, 32, 18)
cloth(0, 22, 32, 6)       # cloth sash across the chest rows of the body box
rope(0, 21, 32, 1); rope(0, 28, 32, 1)
straw(32, 16, 32, 6)      # crossbar arms (13x3x3 box)
rope(32, 24, 24, 2)
wood(0, 40, 8, 16)
wood(16, 40, 32, 9)       # base plank (8x1x8 box)
# face: two crossed-stitch eyes and a target circle on the head front (front face of head box is at u 8..16, v 8..16)
d = ImageDraw.Draw(tex)
for (ex, ey) in [(9, 11), (13, 11)]:
    d.line((ex, ey, ex + 1, ey + 1), fill=hexc('#2A1A0E')); d.line((ex + 1, ey, ex, ey + 1), fill=hexc('#2A1A0E'))
d.line((10, 14, 13, 14), fill=hexc('#2A1A0E'))
# chest target ring on the body front (body box front at u 6..16, v 22..34)
d.ellipse((7, 26, 14, 33), outline=hexc('#8B0000'))
tex.putpixel((10, 29), hexc('#8B0000')); tex.putpixel((11, 29), hexc('#8B0000'))
# paper talisman: off-white paper, ink seal lines, a red stamp (original pattern)
for y in range(34, 46):
    for x in range(40, 46):
        tex.putpixel((x, y), hexc('#EEE6CF') if rnd.random() > 0.06 else hexc('#D8CFB4'))
for y in (36, 39, 42):
    d.line((41, y, 44, y), fill=hexc('#1A1410'))
d.line((42, 35, 42, 44), fill=hexc('#1A1410'))
d.rectangle((41, 43, 44, 45), outline=hexc('#B3122A'))
for (x, y) in [(41, 36), (44, 36), (42, 39), (43, 39), (42, 42), (42, 40), (42, 37)]:
    glow.putpixel((x, y), (120, 160, 255, 200))   # faint cursed ink that glows at night
tex.save(path('textures', 'entity', 'training_dummy.png'))
glow.save(path('textures', 'entity', 'training_dummy_glowmask.png'))

# item icon 16x16
ic = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
d = ImageDraw.Draw(ic)
d.rectangle((7, 10, 8, 15), fill=hexc('#6B4A2B'))
d.rectangle((3, 6, 12, 7), fill=hexc('#C9A55A'))
d.rectangle((5, 6, 10, 11), fill=hexc('#C9A55A')); d.rectangle((5, 8, 10, 9), fill=hexc('#2B2F4A'))
d.ellipse((5, 1, 10, 6), fill=hexc('#D8B66A')); d.point((7, 3), fill=hexc('#2A1A0E')); d.point((9, 3), fill=hexc('#2A1A0E'))
d.rectangle((7, 7, 8, 10), fill=hexc('#EEE6CF')); d.point((7, 8), fill=hexc('#B3122A'))
d.rectangle((4, 15, 11, 15), fill=hexc('#5A3D22'))
ic.save(path('textures', 'item', 'training_dummy.png'))
print('textures written')
