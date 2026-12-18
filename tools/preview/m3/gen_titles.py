#!/usr/bin/env python3
"""Domain Expansion title cards (our own art): 領域展開 in a small line over the domain's name in 「」, light brush strokes in a
thick dark outline with a dry-brush swipe in the technique colour behind. Glyph outlines from IPA Gothic (IPA Font License),
restyled like the Black Flash and Hollow Purple cards. The cards are drawn large (192 GUI units wide) over the black frames,
so the file is 768x384 with linear filtering (.mcmeta blur).
Writes assets/jjkcraft/textures/title/domain_unlimited_void.png and domain_chimera_shadow_garden.png (2:1)."""
import math, os, random
from PIL import Image, ImageDraw, ImageFilter, ImageFont

ROOT = os.path.join(os.path.dirname(__file__), '..', '..', '..', 'src', 'main', 'resources', 'assets', 'jjkcraft')
FONT = '/usr/share/fonts/opentype/ipafont-gothic/ipag.ttf'

def noise1(x, s): return (math.sin(x * 1.7 + s) * .5 + math.sin(x * 3.1 + s * 1.3) * .3 + math.sin(x * 5.9 + s * .7) * .2) * .5 + .5

def brush(mask, rnd, gap=0.2):
    """Glyph mask -> dry-brush ink: soft dilation, a slight italic shear, ragged edges and a few dry streaks."""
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
    """A tapered horizontal brush swipe from left to right, rising from y0 to y1, dry and broken at its tail."""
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

def card(out, name, swipe_rgb, glow_rgb, fleck_rgb, seed):
    w, h = 1024, 512
    rnd = random.Random(seed)
    mask = Image.new('L', (w, h), 0); d = ImageDraw.Draw(mask)
    top = ImageFont.truetype(FONT, 92)
    d.text((70, 34), '領域展開', font=top, fill=255)
    text = '「' + name + '」'
    size = 190
    while True:
        big = ImageFont.truetype(FONT, size)
        bb = d.textbbox((0, 0), text, font=big)
        if bb[2] - bb[0] <= w - 90 or size < 90: break
        size -= 6
    x = (w - (bb[2] - bb[0])) // 2 - bb[0] + 10
    y = 150 + (h - 190 - (bb[3] - bb[1])) // 2 - bb[1]
    d.text((x, y), text, font=big, fill=255)
    ink = brush(mask, rnd)
    sw = swipe_mask(w, h, rnd, h * 0.74, h * 0.50, 92)
    img = Image.new('RGBA', (w, h), (0, 0, 0, 0))
    img.paste(Image.new('RGBA', (w, h), swipe_rgb + (255,)), (0, 0), sw.point(lambda v: int(v * 0.8)))
    glow = ink.filter(ImageFilter.MaxFilter(17)).filter(ImageFilter.GaussianBlur(5))
    img.paste(Image.new('RGBA', (w, h), glow_rgb + (255,)), (0, 0), glow.point(lambda v: int(v * 0.5)))
    rim = ink.filter(ImageFilter.MaxFilter(9)).filter(ImageFilter.GaussianBlur(1.0))
    img.paste(Image.new('RGBA', (w, h), (6, 6, 12, 255)), (0, 0), rim.point(lambda v: 255 if v > 60 else int(v * 4)))
    img.paste(Image.new('RGBA', (w, h), (244, 244, 250, 255)), (0, 0), ink)
    sd = ImageDraw.Draw(img)
    for _ in range(26):
        cx, cy, r = rnd.randint(int(w * 0.45), w - 30), rnd.randint(int(h * 0.45), h - 20), rnd.choice([2, 3, 3, 4, 6])
        sd.ellipse((cx - r, cy - r, cx + r, cy + r), fill=fleck_rgb + (255,))
    img.resize((768, 384), Image.LANCZOS).save(out)
    with open(out + '.mcmeta', 'w') as fh:
        fh.write('{"texture": {"blur": true}}\n')

T = os.path.join(ROOT, 'textures', 'title')
card(os.path.join(T, 'domain_unlimited_void.png'), '無量空処', (46, 107, 255), (168, 230, 255), (168, 230, 255), 31)
card(os.path.join(T, 'domain_chimera_shadow_garden.png'), '嵌合暗翳庭', (94, 63, 168), (217, 212, 240), (94, 63, 168), 47)
print('wrote domain title cards')
