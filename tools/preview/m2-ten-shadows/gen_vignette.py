#!/usr/bin/env python3
"""Shadow Travel's first-person ink vignette (textures/fx/tenshadows/shadow_vignette.png): ink creeping in from the
screen edges in uneven, liquid fingers, with a thin violet glow where it ends. Drawn new, procedural."""
import math, os, sys
from PIL import Image
OUT = sys.argv[1]
W = H = 256
def h(i, j):
    n = (i * 374761393 + j * 668265263) & 0xFFFFFFFF
    n = ((n ^ (n >> 13)) * 1274126177) & 0xFFFFFFFF
    return ((n ^ (n >> 16)) & 0xFFFF) / 65535.0
img = Image.new('RGBA', (W, H))
px = img.load()
ph = [h(k, 7) * 6.283 for k in range(8)]
for y in range(H):
    for x in range(W):
        u, v = (x + 0.5) / W * 2 - 1, (y + 0.5) / H * 2 - 1
        r = math.sqrt((u * u) ** 2 + (v * v) ** 2) ** 0.5  # squircle distance, follows the screen's corners
        a = math.atan2(v, u)
        edge = 0.78 + 0.05 * math.sin(5 * a + ph[0]) + 0.035 * math.sin(11 * a + ph[1]) + 0.02 * math.sin(23 * a + ph[2])
        # fingers of ink reaching in
        for k in range(6):
            c = ph[3] + k * 1.047 + 0.3 * h(k, 3)
            d = abs((a - c + math.pi) % (2 * math.pi) - math.pi)
            edge -= 0.09 * h(k, 9) * math.exp(-(d / 0.07) ** 2)
        t = (r - edge) / 0.16
        ink = max(0.0, min(1.0, t))
        ink = ink * ink * (3 - 2 * ink)
        glow = math.exp(-((r - edge + 0.01) / 0.018) ** 2) * 0.55
        al = max(ink * 0.92, glow * (1 - ink))
        col = (7, 6, 11) if ink > glow else (94, 63, 168)
        if 0 < ink < 1 and glow > ink:
            m = ink / max(1e-3, glow + ink)
            col = tuple(int(col[i] * (1 - m) + (7, 6, 11)[i] * m) for i in range(3))
        px[x, y] = col + (int(al * 255),)
img.save(OUT)
print('wrote', OUT)
