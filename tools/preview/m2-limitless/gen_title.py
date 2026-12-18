#!/usr/bin/env python3
"""Hollow Purple title card: 虚式「茈」 in light brush strokes with a dark outline and a violet swipe (our own art, glyph outlines from IPA Gothic,
the same brush restyle as the Black Flash card). The card is drawn small (96 GUI units wide), so the strokes stay open (light dilation,
no dry-brush gaps inside the glyphs, a thin rim) and the file is 384x192 with linear filtering (.mcmeta blur) so it scales down cleanly.
Writes assets/jjkcraft/textures/title/hollow_purple.png (2:1)."""
import math, os, random
from PIL import Image, ImageDraw, ImageFilter, ImageFont

ROOT = os.path.join(os.path.dirname(__file__), '..', '..', '..', 'src', 'main', 'resources', 'assets', 'jjkcraft')
FONT = '/usr/share/fonts/opentype/ipafont-gothic/ipag.ttf'

def noise1(x, s): return (math.sin(x * 1.7 + s) * .5 + math.sin(x * 3.1 + s * 1.3) * .3 + math.sin(x * 5.9 + s * .7) * .2) * .5 + .5

def card(out, w=1024, h=512, seed=11):
    rnd = random.Random(seed)
    mask = Image.new('L', (w, h), 0)
    d = ImageDraw.Draw(mask)
    small, big = ImageFont.truetype(FONT, 150), ImageFont.truetype(FONT, 300)
    # 虚式 stacked small at the left, 「茈」 large to the right
    d.text((60, 52), '虚', font=small, fill=255)
    d.text((60, 282), '式', font=small, fill=255)
    bb = d.textbbox((0, 0), '「茈」', font=big)
    d.text((w - (bb[2] - bb[0]) - 40 - bb[0], (h - (bb[3] - bb[1])) // 2 - bb[1]), '「茈」', font=big, fill=255)
    soft = mask.filter(ImageFilter.MaxFilter(5)).filter(ImageFilter.GaussianBlur(2.0))
    soft = soft.transform(soft.size, Image.AFFINE, (1, -0.16, 40, 0.02, 1, -4), resample=Image.BICUBIC)
    px = soft.load()
    ink = Image.new('L', (w, h), 0); ip = ink.load()
    for y in range(h):
        for x in range(w):
            v = px[x, y]
            if v < 40: continue
            n = noise1(x * 0.03 + y * 0.014, y * 0.021) - 0.5
            on = v > 118 + 40 * n
            if on and v < 150 and math.sin(y * 1.6 + math.sin(x * 0.035) * 2.5) > 0.7 and rnd.random() < 0.2:
                on = False
            ip[x, y] = 255 if on else 0
    ink = ink.filter(ImageFilter.GaussianBlur(1.0)).point(lambda v: 255 if v > 110 else 0)
    # violet swipe: a tapered diagonal stroke behind the big glyph, dry at its tail
    swipe = Image.new('L', (w, h), 0); sp = swipe.load()
    for x in range(250, w - 30):
        t = (x - 250) / (w - 280)
        cy = h * 0.66 - t * h * 0.22
        half = 70 * math.sin(math.pi * min(1, t * 1.1)) ** 0.6
        for y in range(int(cy - half), int(cy + half) + 1):
            if 0 <= y < h:
                e = abs(y - cy) / max(half, 1)
                if e < 0.92 - 0.25 * noise1(x * 0.07, y * 0.05) or (e < 1 and rnd.random() < 0.25):
                    if not (math.sin(y * 1.2 + x * 0.015) > 0.8 and rnd.random() < 0.6 * t):
                        sp[x, y] = 255
    swipe = swipe.filter(ImageFilter.GaussianBlur(1.2))
    img = Image.new('RGBA', (w, h), (0, 0, 0, 0))
    img.paste(Image.new('RGBA', (w, h), (112, 40, 214, 255)), (0, 0), swipe.point(lambda v: int(v * 0.85)))
    # light brush strokes inside a thick dark outline, so the title reads over the purple mass and over dark scenes
    glow = ink.filter(ImageFilter.MaxFilter(15)).filter(ImageFilter.GaussianBlur(4))
    img.paste(Image.new('RGBA', (w, h), (150, 90, 255, 255)), (0, 0), glow.point(lambda v: int(v * 0.55)))
    rim = ink.filter(ImageFilter.MaxFilter(9)).filter(ImageFilter.GaussianBlur(1.0))
    img.paste(Image.new('RGBA', (w, h), (10, 4, 20, 255)), (0, 0), rim.point(lambda v: 255 if v > 60 else int(v * 4)))
    img.paste(Image.new('RGBA', (w, h), (240, 234, 255, 255)), (0, 0), ink)
    sd = ImageDraw.Draw(img)
    for _ in range(22):
        cx, cy, r = rnd.randint(int(w * 0.5), w - 30), rnd.randint(30, h - 30), rnd.choice([2, 3, 4, 5])
        sd.ellipse((cx - r, cy - r, cx + r, cy + r), fill=(150, 90, 255, 255))
    img.resize((384, 192), Image.LANCZOS).save(out)
    with open(out + '.mcmeta', 'w') as fh:
        fh.write('{"texture": {"blur": true}}\n')

card(os.path.join(ROOT, 'textures', 'title', 'hollow_purple.png'))
print('wrote hollow_purple.png')
