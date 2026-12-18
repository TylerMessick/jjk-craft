#!/usr/bin/env python3
"""Structure templates for Jujutsu Craft M4, built block by block here (no copied builds):

  data/jjkcraft/structure/hub/<piece>.nbt   Tokyo Jujutsu High, one template per piece, cut from one campus grid
  data/jjkcraft/jjkcraft/hub_site.json      piece offsets + markers (HubSite places the pieces on a levelled site)
  data/jjkcraft/structure/detention/exterior.nbt   the Detention Center's outside (single-piece jigsaw start)

Campus grid: x east, z south, walking level y = 0 (the ground's top block is y = -1). The gate is on the south side.
Usage: python3 tools/structures/gen_structures.py
"""
import json, math, os, random, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from nbtw import Grid

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..', 'src', 'main', 'resources', 'data', 'jjkcraft')
SX, SZ, D = 104, 100, 3          # site size and foundation depth (template rows below ground)
R = random.Random(20261218)

g = Grid()

# ------------------------------------------------------------------ helpers
OPP = {'north': 'south', 'south': 'north', 'east': 'west', 'west': 'east'}

def hrand(x, y, z, s=0):
    h = (x * 73856093) ^ (y * 19349663) ^ (z * 83492791) ^ (s * 2654435761)
    h ^= h >> 13; h = (h * 0x5bd1e995) & 0xffffffff
    return ((h ^ (h >> 15)) & 0xffff) / 65535.0

def leaves(x, y, z, name='cherry_leaves'):
    if g.get(x, y, z) is None: g.set(x, y, z, name, persistent='true', distance=1)

def cherry(x, z, h=5, r=3, seed=0):
    rr = random.Random(seed)
    for y in range(0, h): g.set(x, y, z, 'cherry_log', axis='y')
    # two branches then a lumpy canopy
    for dx, dz in ((1, 0), (-1, 1)):
        g.set(x + dx, h - 1, z + dz, 'cherry_log', axis='x' if dx else 'z')
    cy = h + 1
    for dx in range(-r - 1, r + 2):
        for dy in range(-2, 3):
            for dz in range(-r - 1, r + 2):
                d = (dx * dx) / (r + 0.5) ** 2 + (dy * dy) / 2.2 ** 2 + (dz * dz) / (r + 0.5) ** 2
                if d < 1.0 - rr.random() * 0.25:
                    leaves(x + dx, cy + dy, z + dz)
                    if dy == -2 and rr.random() < 0.25: g.set(x + dx, cy - 3, z + dz, 'pink_petals', flower_amount=rr.randint(1, 4), facing='north') if g.get(x + dx, cy - 3, z + dz) is None and cy - 3 == 0 else None
    for k in range(10):
        px, pz = x + rr.randint(-r - 1, r + 1), z + rr.randint(-r - 1, r + 1)
        if g.get(px, 0, pz) is None: g.set(px, 0, pz, 'pink_petals', flower_amount=rr.randint(1, 4), facing=rr.choice(['north', 'east', 'south', 'west']))

def pine(x, z, h=9, seed=0):
    rr = random.Random(seed)
    for y in range(h): g.set(x, y, z, 'spruce_log', axis='y')
    for y in range(3, h + 1):
        r = max(0, int((h + 1 - y) * 0.45 + (0.6 if y % 2 else 0)))
        for dx in range(-r, r + 1):
            for dz in range(-r, r + 1):
                if dx * dx + dz * dz <= r * r + 0.5 and rr.random() > 0.08: leaves(x + dx, y, z + dz, 'spruce_leaves')
    leaves(x, h + 1, z, 'spruce_leaves')

def lantern_post(x, z):
    """A stone lantern (toro): wall post, fire box with a lantern, slab cap."""
    g.set(x, 0, z, 'stone_bricks')
    g.set(x, 1, z, 'stone_brick_wall', up='true')
    g.set(x, 2, z, 'lantern', hanging='false')
    g.set(x, 3, z, 'stone_brick_slab', type='bottom')

def roof_gable(x0, x1, z0, z1, base, along='x', block='deepslate_tile', ridge_extra=True):
    """A Japanese-style gable over [x0..x1] x [z0..z1] (eaves included), ridge along `along`. The profile is flat at the
    eaves and steeper toward the ridge. Fills under the slopes down to `base` so the gable ends close."""
    if along == 'x':
        n = z1 - z0 + 1; lo, hi = z0, z1
    else:
        n = x1 - x0 + 1; lo, hi = x0, x1
    half = (n - 1) // 2
    prof = []
    for k in range(half + 1):
        prof.append(0 if k < 2 else (1 if k < 3 else k - 2))
    top = 0
    for k in range(half + 1):
        h = prof[k]
        top = max(top, h)
        for side in (0, 1):
            c = lo + k if side == 0 else hi - k
            facing = ('south' if side == 0 else 'north') if along == 'x' else ('east' if side == 0 else 'west')
            rng = range(x0, x1 + 1) if along == 'x' else range(z0, z1 + 1)
            for a in rng:
                x, z = (a, c) if along == 'x' else (c, a)
                g.set(x, base + h, z, block + '_stairs', facing=facing, half='bottom', shape='straight')
                # underside: dark planks fill to the wall top (closed attic), but only inside the eaves
                inner = (k >= 2) and ((along == 'x' and x0 + 2 <= x <= x1 - 2) or (along == 'z' and z0 + 2 <= z <= z1 - 2))
                if inner:
                    for y in range(base, base + h):
                        if g.get(x, y, z) is None: g.set(x, y, z, 'dark_oak_planks')
    # ridge
    mid = lo + half
    rng = range(x0, x1 + 1) if along == 'x' else range(z0, z1 + 1)
    for a in rng:
        x, z = (a, mid) if along == 'x' else (mid, a)
        g.set(x, base + top, z, block + 's')
        if (n % 2) == 0:
            x2, z2 = (a, mid + 1) if along == 'x' else (mid + 1, a)
            g.set(x2, base + top, z2, block + 's')
        if ridge_extra: g.set(x, base + top + 1, z, block + '_slab', type='bottom')
    # ridge-end ornaments
    for a in (rng[0], rng[-1]):
        x, z = (a, mid) if along == 'x' else (mid, a)
        g.set(x, base + top + 1, z, 'chiseled_polished_blackstone')
        g.set(x, base + top + 2, z, 'polished_blackstone_slab', type='bottom')
    return base + top

def timber_wall(x0, z0, x1, z1, y0, y1, windows=True, door=None):
    """A straight wall from (x0,z0) to (x1,z1): dark posts every 4, dark plank skirting, white plaster, a stripped beam on top.
    door = (a0, a1, height) along the wall's run."""
    xs = range(min(x0, x1), max(x0, x1) + 1); zs = range(min(z0, z1), max(z0, z1) + 1)
    run = list((x, z) for x in xs for z in zs)
    for i, (x, z) in enumerate(run):
        a = x if x0 != x1 else z
        post = i % 4 == 0 or i == len(run) - 1
        for y in range(y0, y1 + 1):
            if door and door[0] <= a <= door[1] and y < y0 + door[2]:
                g.clear(x, y, z); continue
            if post: g.set(x, y, z, 'dark_oak_log', axis='y')
            elif y == y0: g.set(x, y, z, 'dark_oak_planks')
            elif y == y1: g.set(x, y, z, 'stripped_dark_oak_log', axis='x' if x0 != x1 else 'z')
            elif windows and y == y0 + 2 and (i % 4) in (1, 2, 3) and (i // 4) % 2 == 1:
                g.set(x, y, z, 'white_stained_glass_pane', **({'east': 'true', 'west': 'true'} if x0 != x1 else {'north': 'true', 'south': 'true'}))
            else: g.set(x, y, z, 'white_terracotta' if hrand(x, y, z) > 0.12 else 'calcite')

# ------------------------------------------------------------------ grounds
for x in range(SX):
    for z in range(SZ):
        g.set(x, -1, z, 'grass_block', snowy='false')
        if hrand(x, 0, z, 1) < 0.05: g.set(x, 0, z, 'short_grass')

# perimeter wall (earthen tsuiji wall): stone footing, white plaster, dark tile cap, posts every 8; gate gap x 47..57
GATE0, GATE1 = 47, 57
def perim(x, z):
    if z == SZ - 1 and GATE0 <= x <= GATE1: return
    post = ((x if z in (0, SZ - 1) else z) % 8) == 0
    g.set(x, 0, z, 'cobbled_deepslate' if hrand(x, 0, z, 2) > 0.2 else 'mossy_cobblestone')
    for y in (1, 2): g.set(x, y, z, 'stripped_dark_oak_log' if post else ('white_terracotta' if hrand(x, y, z, 3) > 0.15 else 'calcite'), **({'axis': 'y'} if post else {}))
    g.set(x, 3, z, 'deepslate_tile_slab', type='bottom')
for x in range(SX):
    perim(x, 0); perim(x, SZ - 1)
for z in range(SZ):
    perim(0, z); perim(SX - 1, z)

# paths
AX = 52
for z in range(33, SZ):
    for x in range(AX - 2, AX + 3):
        edge = abs(x - AX) == 2
        g.set(x, -1, z, 'gravel' if edge else ('polished_andesite' if hrand(x, 0, z, 4) > 0.22 else 'andesite'))
        if g.get(x, 0, z) == 'minecraft:short_grass': g.clear(x, 0, z)
for x in range(8, 97):
    for z in range(44, 47):
        if g.get(x, -1, z) in ('minecraft:polished_andesite', 'minecraft:andesite'): continue
        g.set(x, -1, z, 'gravel' if (x + z) % 5 else 'cobblestone')
        if g.get(x, 0, z) == 'minecraft:short_grass': g.clear(x, 0, z)
# raked gravel court in front of the hall with a few mossy stones
for x in range(38, 67):
    for z in range(33, 42):
        if abs(x - AX) <= 2: continue
        g.set(x, -1, z, 'gravel' if (z % 2 == 0 or hrand(x, 1, z) > 0.3) else 'light_gray_concrete_powder')
        g.clear(x, 0, z)
for (x, z) in ((42, 36), (61, 38), (64, 34)):
    g.set(x, 0, z, 'mossy_cobblestone'); g.set(x + 1, 0, z, 'mossy_stone_brick_slab', type='bottom')
for z in range(50, 96, 10):
    lantern_post(AX - 4, z); lantern_post(AX + 4, z)

# pond with lilies east of the main path
for x in range(60, 77):
    for z in range(50, 66):
        e = ((x - 68) / 7.5) ** 2 + ((z - 58) / 6.5) ** 2
        if e < 1:
            deep = e < 0.45
            g.set(x, -1, z, 'water', level=0); g.set(x, -2, z, 'water' if deep else 'clay', **({'level': 0} if deep else {}))
            if deep: g.set(x, -3, z, 'clay')
            g.clear(x, 0, z)
            if hrand(x, 2, z) < 0.08: g.set(x, 0, z, 'lily_pad')
        elif e < 1.35:
            g.set(x, -1, z, 'mossy_cobblestone' if hrand(x, 3, z) > 0.5 else 'gravel'); g.clear(x, 0, z)

# trees
for i, (x, z) in enumerate([(32, 46), (44, 52), (60, 47), (78, 60), (58, 70), (74, 74), (10, 44), (96, 58), (40, 96), (66, 96)]):
    cherry(x, z, h=4 + i % 2, r=3, seed=i)
for i, (x, z) in enumerate([(34, 5), (70, 4), (99, 8), (4, 5), (99, 92), (4, 95)]):
    pine(x, z, h=9 + i % 3, seed=100 + i)

# ------------------------------------------------------------------ gate (south)
def gate():
    zc = SZ - 1
    for x in (GATE0 + 1, GATE1 - 1):
        for z in (zc - 1, zc + 1):
            for y in range(0, 6): g.set(x, y, z, 'dark_oak_log', axis='y')
            g.set(x, -1, z, 'polished_andesite')
    for x in range(GATE0, GATE1 + 1):
        for z in (zc - 1, zc + 1):
            g.set(x, 6, z, 'stripped_dark_oak_log', axis='x')
        g.set(x, 5, zc, 'dark_oak_slab', type='top')
    for z in range(zc - 1, zc + 2):
        for x in (GATE0 + 1, GATE1 - 1): g.set(x, 6, z, 'stripped_dark_oak_log', axis='z')
    roof_gable(GATE0 - 1, GATE1 + 1, zc - 3, zc + 3, 7, along='x')
    # heavy doors stood open against the inner posts (trapdoors as panels)
    for y in range(0, 5):
        for dz in (0,):
            g.set(GATE0 + 2, y, zc - 2, 'dark_oak_trapdoor', facing='south', half='bottom', open='true')
            g.set(GATE1 - 2, y, zc - 2, 'dark_oak_trapdoor', facing='south', half='bottom', open='true')
    for x in range(GATE0, GATE1 + 1):
        for z in range(zc - 2, zc + 4):
            if g.get(x, -1, z) in (None, 'minecraft:grass_block'): g.set(x, -1, z, 'polished_andesite' if (x + z) % 3 else 'andesite')
    g.set(GATE0 - 1, 0, zc + 2, 'stone_bricks'); g.set(GATE0 - 1, 1, zc + 2, 'lantern')
    g.set(GATE1 + 1, 0, zc + 2, 'stone_bricks'); g.set(GATE1 + 1, 1, zc + 2, 'lantern')
gate()

# ------------------------------------------------------------------ main hall (north)
HX0, HX1, HZ0, HZ1 = 36, 68, 8, 32
def hall():
    # stone platform, walking level y = 1 on the platform, floor of the hall y = 2
    for x in range(38, 67):
        for z in range(10, 31):
            g.set(x, -1, z, 'stone_bricks'); g.set(x, 0, z, 'stone_bricks' if hrand(x, 0, z, 5) > 0.15 else 'mossy_stone_bricks')
    for x in range(39, 66):
        for z in range(11, 30):
            g.set(x, 1, z, 'dark_oak_planks')   # veranda ring and subfloor
    for x in range(41, 64):
        for z in range(13, 28):
            g.set(x, 1, z, 'bamboo_mosaic' if (x + z) % 6 else 'spruce_planks')
    # walls: x 40..64, z 12..28, y 2..7; doorway in the front (south) wall
    timber_wall(40, 12, 64, 12, 2, 7)
    timber_wall(40, 28, 64, 28, 2, 7, door=(49, 55, 4))
    timber_wall(40, 12, 40, 28, 2, 7)
    timber_wall(64, 12, 64, 28, 2, 7)
    # veranda railings and posts carrying the eaves
    for x in range(39, 66, 4):
        for z in (11, 29):
            for y in range(2, 8): g.set(x, y, z, 'dark_oak_log', axis='y')
    for z in range(11, 30, 4):
        for x in (39, 65):
            for y in range(2, 8): g.set(x, y, z, 'dark_oak_log', axis='y')
    for x in range(39, 66):
        for z in (11, 29):
            if g.get(x, 2, z) is None and not (z == 29 and 49 <= x <= 55): g.set(x, 2, z, 'dark_oak_fence', **({'east': 'true', 'west': 'true'}))
            g.set(x, 7, z, 'stripped_dark_oak_log', axis='x')
    for z in range(11, 30):
        for x in (39, 65):
            if g.get(x, 2, z) is None: g.set(x, 2, z, 'dark_oak_fence', north='true', south='true')
            g.set(x, 7, z, 'stripped_dark_oak_log', axis='z')
    # two-tier roof: a wide lower skirt (hip) and the main gable over it
    for x in range(37, 68):
        for z in range(9, 32):
            edge = min(x - 37, 67 - x, z - 9, 31 - z)
            if edge == 0: g.set(x, 8, z, 'deepslate_tile_slab', type='bottom')
            elif edge == 1: g.set(x, 8, z, 'deepslate_tile_stairs', facing=('south' if z - 9 == 1 else 'north' if 31 - z == 1 else 'east' if x - 37 == 1 else 'west'), half='bottom', shape='straight')
            else: g.set(x, 8, z, 'dark_oak_planks')
    top = roof_gable(39, 65, 11, 29, 9, along='x')
    # gable-end triangles: plaster with a dark frame
    for x in (40, 64):
        for z in range(13, 28):
            for y in range(9, top):
                if g.get(x, y, z) in (None, 'minecraft:dark_oak_planks'):
                    g.set(x, y, z, 'white_terracotta' if (z - 12) % 5 else 'dark_oak_log', **({'axis': 'y'} if (z - 12) % 5 == 0 else {}))
    # front steps
    for x in range(49, 56):
        g.set(x, 0, 31, 'stone_brick_stairs', facing='north', half='bottom', shape='straight')
        g.set(x, 1, 30, 'stone_brick_stairs', facing='north', half='bottom', shape='straight')
        g.set(x, 2, 29, 'dark_oak_stairs', facing='north', half='bottom', shape='straight')
    # interior: altar, lamps, pillars, hanging scrolls (banners would be text-less cloth: use dark wool strips)
    for x in range(48, 57):
        g.set(x, 2, 13, 'dark_oak_planks'); g.set(x, 3, 13, 'dark_oak_slab', type='bottom')
    g.set(50, 4, 13, 'candle', candles=3, lit='true'); g.set(54, 4, 13, 'candle', candles=3, lit='true')
    g.set(52, 3, 14, 'dark_oak_stairs', facing='south', half='bottom', shape='straight')
    for x in (46, 58):
        g.set(x, 4, 13, 'red_wool'); g.set(x, 5, 13, 'red_wool'); g.set(x, 6, 13, 'black_wool')
    for (x, z) in ((46, 18), (58, 18), (46, 24), (58, 24)):
        for y in range(2, 8): g.set(x, y, z, 'dark_oak_log', axis='y')
    for (x, z) in ((52, 17), (52, 23), (44, 21), (60, 21)):
        g.set(x, 7, z, 'chain', axis='y'); g.set(x, 6, z, 'lantern', hanging='true')
    for x in range(41, 64):
        for z in range(13, 28):
            g.set(x, 7, z, 'dark_oak_planks') if g.get(x, 7, z) is None else None
hall()

# mission board at the foot of the steps
BOARD = (52, 0, 35)
g.set(*BOARD, 'jjkcraft:mission_board', facing='south')
for x in (50, 54):
    g.set(x, 0, 36, 'stone_bricks'); g.set(x, 1, 36, 'lantern')

# ------------------------------------------------------------------ exam arena (north-west)
AC = (18, 22)
def arena():
    cx, cz = AC
    for x in range(cx - 17, cx + 18):
        for z in range(cz - 17, cz + 18):
            d = math.hypot(x - cx, z - cz)
            ang = math.atan2(z - cz, x - cx)
            gap = z > cz and abs(x - cx) <= 2   # south entrance
            if d <= 11.5:
                g.set(x, -1, z, 'smooth_sandstone' if int(d) % 4 else 'sandstone'); g.clear(x, 0, z)
                if int(d * 2) % 7 == 3: g.set(x, -1, z, 'cut_sandstone')
            elif d <= 13.2:
                if gap and d > 11.5:
                    g.set(x, -1, z, 'polished_andesite'); continue
                for y in range(0, 3): g.set(x, y, z, 'stone_bricks' if hrand(x, y, z, 6) > 0.18 else 'cracked_stone_bricks')
                g.set(x, 3, z, 'polished_andesite_slab', type='bottom')
            elif d <= 16.4:
                if gap: g.set(x, -1, z, 'polished_andesite'); continue
                tier = int(d - 13.2)
                out = 'east' if abs(math.cos(ang)) > abs(math.sin(ang)) and math.cos(ang) > 0 else 'west' if abs(math.cos(ang)) > abs(math.sin(ang)) else 'south' if math.sin(ang) > 0 else 'north'
                for y in range(0, tier): g.set(x, y, z, 'stone_bricks')
                g.set(x, tier, z, 'stone_brick_stairs', facing=out, half='bottom', shape='straight')
    # braziers on the wall at the four quarters (fire on stone)
    for a in (45, 135, 225, 315):
        x, z = int(round(cx + 12.3 * math.cos(math.radians(a)))), int(round(cz + 12.3 * math.sin(math.radians(a))))
        g.set(x, 3, z, 'polished_andesite'); g.set(x, 4, z, 'campfire', lit='true', facing='north', signal_fire='false')
    # examiner's dais and canopy on the north side
    for x in range(cx - 3, cx + 4):
        for z in range(cz - 11, cz - 8):
            g.set(x, -1, z, 'polished_andesite')
    for (x, z) in ((cx - 3, cz - 11), (cx + 3, cz - 11)):
        for y in range(0, 4): g.set(x, y, z, 'dark_oak_fence')
    for x in range(cx - 4, cx + 5):
        g.set(x, 4, cz - 11, 'dark_oak_slab', type='bottom'); g.set(x, 4, cz - 10, 'dark_oak_slab', type='bottom')
    # gate frame at the entrance (vermilion posts, black lintel)
    for x in (cx - 3, cx + 3):
        for y in range(0, 5): g.set(x, y, cz + 13, 'red_terracotta')
    for x in range(cx - 4, cx + 5):
        g.set(x, 5, cz + 13, 'polished_blackstone'); g.set(x, 4, cz + 13, 'red_terracotta') if abs(x - cx) == 3 else None
    for x in range(cx - 2, cx + 3): g.set(x, 4, cz + 13, 'red_nether_brick_slab', type='top')
arena()

# ------------------------------------------------------------------ dorms (east)
def dorms():
    x0, x1, z0, z1 = 81, 97, 15, 51
    for x in range(x0 - 1, x1 + 2):
        for z in range(z0 - 1, z1 + 2):
            g.set(x, -1, z, 'stone_bricks'); g.set(x, 0, z, 'stone_bricks' if hrand(x, 9, z) > 0.12 else 'mossy_stone_bricks')
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            g.set(x, 1, z, 'spruce_planks'); g.set(x, 6, z, 'spruce_planks')
    for lvl in (2, 7):
        y1 = lvl + 3
        timber_wall(x0, z0, x1, z0, lvl, y1)
        timber_wall(x0, z1, x1, z1, lvl, y1, door=(88, 90, 3) if lvl == 2 else None)
        timber_wall(x0, z0, x0, z1, lvl, y1, door=(32, 34, 3) if lvl == 2 else None)
        timber_wall(x1, z0, x1, z1, lvl, y1)
        # rooms off a central corridor (x 88..90), room walls every 6
        for z in range(z0 + 6, z1, 6):
            for x in list(range(x0 + 1, 88)) + list(range(91, x1)):
                for y in range(lvl, y1): g.set(x, y, z, 'white_terracotta' if y > lvl else 'spruce_planks')
        for x in (87, 91):
            for z in range(z0 + 1, z1):
                for y in range(lvl, y1): g.set(x, y, z, 'white_terracotta' if y > lvl else 'spruce_planks')
        for zr in range(z0, z1 - 1, 6):
            zm = zr + 3
            for x in (87, 91):
                g.clear(x, lvl, zm); g.clear(x, lvl + 1, zm)
                g.set(x, lvl, zm, 'spruce_door', facing='east' if x == 91 else 'west', half='lower', hinge='left', open='false', powered='false')
                g.set(x, lvl + 1, zm, 'spruce_door', facing='east' if x == 91 else 'west', half='upper', hinge='left', open='false', powered='false')
            for (bx, head) in ((x0 + 1, 'west'), (x1 - 2, 'east')):
                hx = bx if head == 'west' else bx + 1
                fx = bx + 1 if head == 'west' else bx
                g.set(fx, lvl, zm - 1, 'red_bed', facing=head, part='foot', occupied='false')
                g.set(hx, lvl, zm - 1, 'red_bed', facing=head, part='head', occupied='false')
                g.set(bx if head == 'west' else bx + 1, lvl, zm + 1, 'barrel', facing='up', open='false')
                g.set(bx + (2 if head == 'west' else -1), lvl, zm + 1, 'light_gray_carpet')
            g.set(84, y1 - 1, zm, 'lantern', hanging='true'); g.set(94, y1 - 1, zm, 'lantern', hanging='true')
        for z in range(z0 + 3, z1, 6): g.set(89, y1 - 1, z, 'lantern', hanging='true')
    # stair to the upper floor at the north end of the corridor
    for k in range(5):
        g.set(89, 2 + k, z0 + 6 + k, 'spruce_stairs', facing='south', half='bottom', shape='straight')
        g.clear(89, 6, z0 + 6 + k) if k < 4 else None
        for y in range(2 + k + 1, 6): g.clear(89, y, z0 + 6 + k)
    g.set(88, 2, z1 + 1, 'stone_brick_stairs', facing='north', half='bottom', shape='straight')
    for x in (88, 89, 90): g.set(x, 1, z1 + 1, 'stone_brick_stairs', facing='north', half='bottom', shape='straight'); g.clear(x, 2, z1 + 1)
    for z in (32, 33, 34): g.set(x0 - 1, 1, z, 'stone_brick_stairs', facing='east', half='bottom', shape='straight')
    roof_gable(x0 - 2, x1 + 2, z0 - 2, z1 + 2, 12, along='z')
dorms()
DORM_BED = (83, 2, 47)   # stand beside the south-west ground-floor bed

# ------------------------------------------------------------------ training ground (south-west)
DUMMIES = []

def training():
    for x in range(8, 39):
        for z in range(54, 89):
            if 44 <= z <= 46: continue
            g.set(x, -1, z, 'coarse_dirt' if hrand(x, 7, z) > 0.35 else ('gravel' if hrand(x, 8, z) > 0.5 else 'packed_mud'))
            g.clear(x, 0, z)
    for x in range(7, 40):
        for z in (53, 89):
            if not (20 <= x <= 25 and z == 53): g.set(x, 0, z, 'spruce_fence', east='true', west='true')
    for z in range(53, 90):
        for x in (7, 39):
            if not (z in (70, 71, 72) and x == 39): g.set(x, 0, z, 'spruce_fence', north='true', south='true')
    # striking posts (makiwara)
    for x in range(11, 37, 5):
        g.set(x, 0, 84, 'stripped_oak_log', axis='y'); g.set(x, 1, 84, 'stripped_oak_log', axis='y'); g.set(x, 2, 84, 'hay_block', axis='y')
    # target boards
    for x in (12, 20, 28):
        g.set(x, 0, 57, 'spruce_fence'); g.set(x, 1, 57, 'target')
    # benches
    for x in range(30, 37):
        g.set(x, 0, 56, 'spruce_stairs', facing='north', half='bottom', shape='straight')
    for (x, z) in ((8, 54), (38, 54), (8, 88), (38, 88)):
        g.set(x, 1, z, 'lantern')
    # dummies: two rows facing the yard (entities; damage and Black Flash timing readouts)
    for i, x in enumerate(range(12, 36, 5)):
        for z, yaw in ((66, 0.0), (76, 180.0)):
            g.entity(x + 0.5, 0, z + 0.5, {'id': 'jjkcraft:training_dummy', 'Rotation': [yaw, 0.0], 'PersistenceRequired': True})
            DUMMIES.append([x, 0, z, int(yaw)])
training()

# ------------------------------------------------------------------ forge room (south-east): the room only, the Cursed Forge is M5
def forge():
    x0, x1, z0, z1 = 78, 92, 64, 76
    for x in range(x0 - 1, x1 + 2):
        for z in range(z0 - 1, z1 + 2):
            g.set(x, -1, z, 'polished_deepslate' if (x + z) % 2 else 'deepslate_tiles')
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            wall = x in (x0, x1) or z in (z0, z1)
            for y in range(0, 6):
                if wall:
                    corner = x in (x0, x1) and z in (z0, z1)
                    g.set(x, y, z, 'dark_oak_log' if corner else ('mud_bricks' if y < 3 or hrand(x, y, z) > 0.3 else 'packed_mud'), **({'axis': 'y'} if corner else {}))
    for z in range(69, 72):
        for y in range(0, 3): g.clear(x0, y, z)
    for z in (68, 72):
        g.set(x0 - 1, 0, z, 'stone_bricks'); g.set(x0 - 1, 1, z, 'lantern')
    for x in range(x0 + 2, x1 - 1, 3):
        g.set(x, 3, z0, 'iron_bars', east='true', west='true'); g.set(x, 3, z1, 'iron_bars', east='true', west='true')
    # the hearth alcove and chimney on the east wall: brick, an iron grate floor, empty (the forge goes here in M5)
    for z in range(68, 73):
        for y in range(0, 5):
            g.set(x1 - 1, y, z, 'bricks' if not (69 <= z <= 71 and y <= 2) else ('iron_trapdoor' if y == 0 else None) or 'bricks')
        for y in range(1, 3):
            if 69 <= z <= 71: g.clear(x1 - 1, y, z)
    for z in range(69, 72): g.set(x1 - 1, 0, z, 'iron_trapdoor', facing='north', half='bottom', open='false')
    for x in range(x1 - 2, x1 + 1):
        for z in range(68, 73):
            for y in range(6, 13):
                edge = x in (x1 - 2, x1) or z in (68, 72)
                if edge: g.set(x, y, z, 'bricks')
    g.set(x1 - 1, 12, 70, 'campfire', lit='false', facing='north', signal_fire='false')
    for (x, z) in ((x0 + 2, z0 + 2), (x0 + 2, z1 - 2)):
        g.set(x, 0, z, 'barrel', facing='up', open='false')
    g.set(x0 + 3, 0, z0 + 2, 'chain', axis='y')
    for x in range(x0 + 1, x1):
        for z in range(z0 + 1, z1):
            g.set(x, 5, z, 'dark_oak_planks') if g.get(x, 5, z) is None else None
    g.set(85, 4, 70, 'lantern', hanging='true')
    roof_gable(x0 - 1, x1 + 1, z0 - 1, z1 + 1, 6, along='x')
forge()

# ------------------------------------------------------------------ export the campus in pieces
PIECES = {
    'gate': ((GATE0 - 2, -1, SZ - 5), (GATE1 + 2, 20, SZ + 4)),
    'main_hall': ((HX0, -1, HZ0), (HX1, 24, HZ1)),
    'exam_arena': ((AC[0] - 17, -1, AC[1] - 17), (AC[0] + 17, 12, AC[1] + 17)),
    'dorms': ((78, -1, 11), (100, 24, 55)),
    'training_ground': ((7, -1, 53), (39, 12, 89)),
    'forge_room': ((75, -1, 61), (95, 20, 79)),
}
def in_box(k, b): return all(b[0][i] <= k[i] <= b[1][i] for i in range(3))
# pieces must not overlap: a block belongs to the first piece whose box holds it; grounds take the rest
order = list(PIECES)
def owner(k):
    for n in order:
        if in_box(k, PIECES[n]): return n
    return 'grounds'
os.makedirs(os.path.join(ROOT, 'structure', 'hub'), exist_ok=True)
pieces = []
ymin = min(k[1] for k in g.b)
assert ymin >= -D, ymin
for name in ['grounds'] + order:
    if name == 'grounds':
        mn, size, n = g.export(os.path.join(ROOT, 'structure', 'hub', 'grounds.nbt'), None, lambda x, y, z: owner((x, y, z)) == 'grounds', entities=False)
    else:
        b = PIECES[name]
        mn, size, n = g.export(os.path.join(ROOT, 'structure', 'hub', name + '.nbt'), b, lambda x, y, z, nm=name: owner((x, y, z)) == nm)
    pieces.append({'template': name, 'offset': [mn[0], mn[1] + D, mn[2]]})
    print(f'hub/{name}: {n} blocks, size {size}, offset {pieces[-1]["offset"]}')
# entities only belong to the training ground box: export put them in by box; grounds (box None) must not repeat them
layout = {
    'size_x': SX, 'size_z': SZ, 'foundation': D, 'pieces': pieces, 'dummies': DUMMIES,
    'markers': {
        'board': [BOARD[0], 0, BOARD[2] + 1], 'gate_view': [AX, 0, SZ - 3], 'arena_center': [AC[0], 0, AC[1]],
        'examiner': [AC[0], 0, AC[1] - 8], 'arena_start': [AC[0], 0, AC[1] + 7], 'arena_exit': [AC[0], 0, AC[1] + 16],
        'dorm_bed': list(DORM_BED), 'forge': [88, 0, 70], 'training': [24, 0, 71], 'hall': [AX, 2, 20],
    },
}
with open(os.path.join(ROOT, 'jjkcraft', 'hub_site.json'), 'w') as f:
    json.dump(layout, f, indent=1)

# ====================================================================== Detention Center exterior
def detention():
    d = Grid()
    W, L = 34, 30          # x 0..33, z 0..29; entrance on the south (z = 29)
    rr = random.Random(77)
    def crack(x, y, z, a, b, p=0.2): return b if hrand(x, y, z, 11) < p else a
    for x in range(W):
        for z in range(L):
            d.set(x, 0, z, crack(x, 0, z, 'gray_concrete', 'cracked_deepslate_tiles', 0.18) if hrand(x, 1, z, 12) > 0.08 else 'gravel')
            if hrand(x, 2, z, 13) < 0.05: d.set(x, 1, z, 'dead_bush' if hrand(x, 3, z) > 0.5 else 'short_grass')
    # outer wall with a barred top and a gap at the gate
    for x in range(W):
        for z in range(L):
            edge = x in (0, W - 1) or z in (0, L - 1)
            if not edge or (z == L - 1 and 14 <= x <= 19): continue
            for y in range(1, 5): d.set(x, y, z, crack(x, y, z, 'light_gray_concrete', 'tuff', 0.15))
            d.set(x, 5, z, 'iron_bars', **({'east': 'true', 'west': 'true'} if z in (0, L - 1) else {'north': 'true', 'south': 'true'}))
            if hrand(x, 4, z, 14) < 0.12: d.clear(x, 5, z)
    # sagging gate posts and a fallen barrier
    for x in (13, 20):
        for y in range(1, 6): d.set(x, y, L - 1, 'polished_andesite')
        d.set(x, 6, L - 1, 'redstone_lamp', lit='false')
    for x in range(15, 19): d.set(x, 1, L - 3 + (x % 2), 'iron_bars', east='true', west='true')
    # main block: x 6..27, z 4..19, three floors (y 1..12), a flat roof with parapet
    X0, X1, Z0, Z1, TOP = 6, 27, 4, 19, 12
    for x in range(X0, X1 + 1):
        for z in range(Z0, Z1 + 1):
            wall = x in (X0, X1) or z in (Z0, Z1)
            for y in range(1, TOP + 1):
                if wall:
                    band = y in (4, 8)
                    s = 'gray_concrete' if band else crack(x, y, z, 'light_gray_concrete', 'cyan_terracotta' if y < 2 else 'tuff', 0.12)
                    a = x if z in (Z0, Z1) else z
                    if not band and y % 4 in (2, 3) and a % 3 == 1 and 0 < a - (X0 if z in (Z0, Z1) else Z0) < (X1 - X0 if z in (Z0, Z1) else Z1 - Z0):
                        s = 'iron_bars'
                    if s == 'iron_bars':
                        d.set(x, y, z, s, **({'east': 'true', 'west': 'true'} if z in (Z0, Z1) else {'north': 'true', 'south': 'true'}))
                    else:
                        d.set(x, y, z, s)
                elif y in (4, 8, TOP):
                    d.set(x, y, z, 'gray_concrete')
                else:
                    d.set(x, y, z, 'black_concrete') if y == 1 else None
            if wall: d.set(x, TOP + 1, z, 'smooth_stone_slab', type='bottom')
    # stains and vines on the front
    for x in range(X0, X1 + 1):
        for y in range(2, TOP):
            if hrand(x, y, 5, 15) < 0.07: d.set(x, y, Z1 + 1, 'vine', north='true') if d.get(x, y, Z1 + 1) is None else None
    # the entrance: a recess with a blackstone frame and the veil filling the doorway (3 wide, 4 high)
    for x in range(14, 20):
        for y in range(1, 7):
            d.set(x, y, Z1, 'polished_blackstone_bricks' if x in (14, 19) or y == 6 else 'air')
        for y in range(1, 6): d.set(x, y, Z1 + 1, 'air') if 15 <= x <= 18 else None
    for x in range(15, 19):
        for y in range(1, 6): d.set(x, y, Z1, 'jjkcraft:detention_gate')
    for x in range(13, 21): d.set(x, 7, Z1, 'black_concrete'); d.set(x, 7, Z1 + 1, 'polished_blackstone_slab', type='top')
    d.set(16, 8, Z1, 'chiseled_polished_blackstone'); d.set(17, 8, Z1, 'chiseled_polished_blackstone')
    for x in (13, 20): d.set(x, 4, Z1 + 1, 'soul_lantern', hanging='false') if d.get(x, 3, Z1 + 1) else None
    for x in (13, 20):
        d.set(x, 1, Z1 + 1, 'polished_blackstone_wall', up='true'); d.set(x, 2, Z1 + 1, 'polished_blackstone_wall', up='true'); d.set(x, 3, Z1 + 1, 'soul_lantern', hanging='false')
    # steps up to the veil
    for x in range(14, 20): d.set(x, 0, Z1 + 1, 'polished_blackstone'); d.set(x, 0, Z1 + 2, 'polished_blackstone_slab', type='bottom')
    # rooftop: water tank on legs and a dead aerial
    for (x, z) in ((20, 8), (23, 8), (20, 11), (23, 11)):
        for y in range(TOP + 1, TOP + 4): d.set(x, y, z, 'iron_bars')
    for x in range(19, 25):
        for z in range(7, 13):
            for y in range(TOP + 4, TOP + 7): d.set(x, y, z, 'cyan_terracotta' if y < TOP + 6 else 'smooth_stone_slab', **({'type': 'bottom'} if y == TOP + 6 else {}))
    for y in range(TOP + 1, TOP + 6): d.set(10, y, 7, 'lightning_rod', facing='up')
    # guard tower in the north-west corner
    for x in range(0, 5):
        for z in range(0, 5):
            ring = x in (0, 4) or z in (0, 4)
            for y in range(1, 11):
                if ring and y < 8: d.set(x, y, z, crack(x, y, z, 'light_gray_concrete', 'tuff', 0.2))
                elif ring and y in (8, 9): d.set(x, y, z, 'iron_bars', **({'east': 'true', 'west': 'true'} if z in (0, 4) else {'north': 'true', 'south': 'true'})) if not (x in (0, 4) and z in (0, 4)) else d.set(x, y, z, 'polished_andesite')
            d.set(x, 7, z, 'gray_concrete') if not ring else None
            d.set(x, 10, z, 'gray_concrete')
    d.set(2, 9, 2, 'lantern', hanging='true')
    # rubble, a dead tree, a bent fence line
    for k in range(18):
        x, z = rr.randint(2, W - 3), rr.randint(20, L - 3)
        if d.get(x, 1, z) is None:
            b = rr.choice(['cobblestone', 'gravel', 'cobblestone_slab', 'andesite_slab'])
            d.set(x, 1, z, b, **({'type': 'bottom'} if 'slab' in b else {}))
    for y in range(1, 6): d.set(29, y, 23, 'dark_oak_log', axis='y')
    d.set(30, 5, 23, 'dark_oak_log', axis='x'); d.set(28, 4, 23, 'dark_oak_fence'); d.set(31, 5, 23, 'dark_oak_fence')
    for x in range(3, 11): d.set(x, 1, 24, 'iron_bars', east='true', west='true') if x % 4 else None
    os.makedirs(os.path.join(ROOT, 'structure', 'detention'), exist_ok=True)
    mn, size, n = d.export(os.path.join(ROOT, 'structure', 'detention', 'exterior.nbt'))
    print(f'detention/exterior: {n} blocks, size {size}')
    return d

DET = detention()
