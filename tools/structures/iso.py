"""Quick isometric preview of a structure grid (PIL), for checking builds by eye. iso.render(grid, path, yaw_quadrant)."""
from PIL import Image, ImageDraw
COL = {}
def col(name):
    n = name.split(':')[1]
    for k, c in [('water', (60, 90, 170)), ('leaves', (220, 140, 180)), ('spruce_leaves', (40, 80, 50)), ('grass', (90, 140, 60)),
                 ('short_grass', (90, 150, 60)), ('gravel', (130, 125, 120)), ('andesite', (140, 140, 140)), ('white_terracotta', (215, 200, 185)),
                 ('calcite', (225, 225, 220)), ('dark_oak', (70, 48, 30)), ('deepslate_tile', (50, 50, 55)), ('deepslate', (60, 60, 65)),
                 ('stone_brick', (125, 125, 125)), ('mossy', (100, 120, 90)), ('sandstone', (215, 200, 150)), ('sand', (220, 205, 160)),
                 ('spruce', (110, 80, 50)), ('bamboo', (200, 180, 90)), ('cherry_log', (90, 50, 60)), ('spruce_log', (60, 45, 30)),
                 ('red', (160, 40, 40)), ('lantern', (250, 200, 90)), ('glass', (200, 220, 230)), ('mud', (140, 100, 80)), ('brick', (150, 70, 60)),
                 ('cobbled', (80, 80, 85)), ('coarse', (110, 80, 55)), ('hay', (200, 170, 60)), ('blackstone', (40, 35, 40)), ('concrete', (160, 160, 160)),
                 ('petals', (240, 170, 200)), ('lily', (40, 120, 40)), ('clay', (150, 155, 170)), ('stone', (128, 128, 128)), ('campfire', (240, 140, 40)),
                 ('fence', (110, 80, 50)), ('door', (110, 80, 50)), ('bed', (170, 40, 40)), ('barrel', (120, 85, 50)), ('trapdoor', (70, 48, 30)),
                 ('mission_board', (160, 110, 60)), ('gate', (20, 5, 10)), ('nether_wart', (120, 20, 20)), ('bone', (220, 210, 190)), ('iron', (180, 180, 180)),
                 ('terracotta', (150, 100, 80)), ('chain', (60, 60, 60)), ('candle', (200, 60, 60)), ('wool', (120, 30, 30)), ('carpet', (150, 150, 150)), ('tuff', (110, 110, 100))]:
        if k in n: return c
    return (255, 0, 255)

def render(grid, path, quad=0, scale=4, box=None):
    pts = []
    for (x, y, z), (name, props, nbt) in grid.b.items():
        if box and not all(box[0][i] <= (x, y, z)[i] <= box[1][i] for i in range(3)): continue
        if name.endswith('air'): continue
        if quad == 1: x, z = -z, x
        elif quad == 2: x, z = -x, -z
        elif quad == 3: x, z = z, -x
        pts.append((x, y, z, col(name)))
    if not pts: return
    def proj(x, y, z): return ((x - z) * scale * 0.866, (x + z) * scale * 0.5 - y * scale)
    xs = [proj(p[0], p[1], p[2]) for p in pts]
    minx = min(a for a, b in xs) - scale * 2; maxx = max(a for a, b in xs) + scale * 2
    miny = min(b for a, b in xs) - scale * 2; maxy = max(b for a, b in xs) + scale * 2
    im = Image.new('RGB', (int(maxx - minx), int(maxy - miny)), (30, 32, 40))
    d = ImageDraw.Draw(im)
    pts.sort(key=lambda p: (p[0] + p[2], p[1]))
    for x, y, z, c in pts:
        def P(a, b, cc): u, v = proj(a, b, cc); return (u - minx, v - miny)
        top = [P(x, y + 1, z), P(x + 1, y + 1, z), P(x + 1, y + 1, z + 1), P(x, y + 1, z + 1)]
        left = [P(x, y + 1, z + 1), P(x + 1, y + 1, z + 1), P(x + 1, y, z + 1), P(x, y, z + 1)]
        right = [P(x + 1, y + 1, z), P(x + 1, y + 1, z + 1), P(x + 1, y, z + 1), P(x + 1, y, z)]
        d.polygon(top, fill=c)
        d.polygon(left, fill=tuple(int(v * 0.72) for v in c))
        d.polygon(right, fill=tuple(int(v * 0.55) for v in c))
    im.save(path)
