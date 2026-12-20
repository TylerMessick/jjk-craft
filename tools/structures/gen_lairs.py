#!/usr/bin/env python3
"""The four M6 boss lairs, built block by block here (original builds), plus their worldgen JSON:

  rootmaw_grove        forests: a clearing ringed by giant twisted root-trees, a pale flower carpet, a moss floor
  tidewyrm_reef        oceans: a broken prismarine tide-shrine ring standing on pillars out of the sea
  cindercrown_caldera  badlands: a small volcano of basalt and blackstone, a crater arena with a magma rim
  patchwork_sewer      village biomes: a manhole and shaft down to a vaulted sewer chamber with a channel

Each is a single-piece jigsaw start (like the Detention Center). BossLairs.java spawns the boss once per lair at the
template's centre, FLOOR blocks above its minimum (keep the two in step: FLOOR below is printed for BossLairs).
Usage: python3 tools/structures/gen_lairs.py"""
import json, math, os, random, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from nbtw import Grid

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..', 'src', 'main', 'resources', 'data', 'jjkcraft')


def h(x, y, z, s=0):
    v = (x * 73856093) ^ (y * 19349663) ^ (z * 83492791) ^ (s * 2654435761)
    v ^= v >> 13; v = (v * 0x5bd1e995) & 0xffffffff
    return ((v ^ (v >> 15)) & 0xffff) / 65535.0


def write_json(rel, obj):
    p = os.path.join(ROOT, rel)
    os.makedirs(os.path.dirname(p), exist_ok=True)
    with open(p, 'w') as f:
        json.dump(obj, f, indent=2)


# ---------------------------------------------------------------------------------------------- Rootmaw grove
def grove():
    g = Grid(); R = 20; C = R; rr = random.Random(41)
    for x in range(2 * R + 1):
        for z in range(2 * R + 1):
            d = math.hypot(x - C, z - C)
            if d > R + 0.5: continue
            g.set(x, 0, z, 'dirt'); g.set(x, 1, z, 'rooted_dirt' if h(x, 1, z) < 0.3 else 'dirt')
            top = 'moss_block' if h(x, 2, z, 1) < 0.55 else ('podzol' if h(x, 2, z, 2) < 0.6 else 'rooted_dirt')
            g.set(x, 2, z, top)
            if d < 9 and h(x, 3, z, 3) < 0.55:          # the pale flower carpet in the arena
                g.set(x, 3, z, rr.choice(['azure_bluet', 'oxeye_daisy', 'lily_of_the_valley', 'white_tulip']))
            elif d >= 9 and top == 'moss_block' and h(x, 3, z, 4) < 0.25:
                g.set(x, 3, z, 'moss_carpet')
    # twisted root-trees round the ring, leaning inward, with arching surface roots
    for k in range(9):
        a = k * 2 * math.pi / 9 + 0.2
        tx, tz = int(C + math.sin(a) * (R - 3)), int(C + math.cos(a) * (R - 3))
        hgt = 11 + (k * 5) % 6
        for y in range(3, 3 + hgt):
            lean = (y - 3) / hgt
            x0 = int(round(tx - math.sin(a) * lean * 3 + math.sin(y * 0.7 + k) * 0.6))
            z0 = int(round(tz - math.cos(a) * lean * 3 + math.cos(y * 0.6 + k) * 0.6))
            for dx in (0, 1):
                for dz in (0, 1):
                    if y > 3 + hgt * 0.7 and (dx + dz) == 2: continue
                    g.set(x0 + dx, y, z0 + dz, 'dark_oak_log' if h(x0 + dx, y, z0 + dz, 5) > 0.2 else 'mangrove_log', axis='y')
            if y == 3 + hgt - 1:                           # crown: a lumpy canopy with hanging roots
                for dx in range(-4, 6):
                    for dy in range(-1, 3):
                        for dz in range(-4, 6):
                            if (dx - 0.5) ** 2 / 20 + dy * dy / 3.5 + (dz - 0.5) ** 2 / 20 < 1 - h(dx, dy, dz, k) * 0.3:
                                p = (x0 + dx, y + dy, z0 + dz)
                                if g.get(*p) is None: g.set(*p, 'dark_oak_leaves' if h(*p, 6) > 0.25 else 'azalea_leaves', persistent='true', distance=1)
                for _ in range(6):
                    px, pz = x0 + rr.randint(-3, 4), z0 + rr.randint(-3, 4)
                    for dy in range(1, rr.randint(2, 5)):
                        if g.get(px, y - dy, pz) is None: g.set(px, y - dy, pz, 'hanging_roots')
        for s in range(3):                                 # surface roots arching toward the arena
            b = a + (s - 1) * 0.5
            for i in range(1, 7):
                x = int(round(tx - math.sin(b) * i)); z = int(round(tz - math.cos(b) * i))
                y = 3 + (1 if 2 <= i <= 4 else 0)
                if math.hypot(x - C, z - C) > 9: g.set(x, y, z, 'mangrove_roots', waterlogged='false')
    return g, 3


# ---------------------------------------------------------------------------------------------- Tidewyrm reef
def reef():
    g = Grid(); R = 15; C = R; F = 12
    for x in range(2 * R + 1):
        for z in range(2 * R + 1):
            d = math.hypot(x - C, z - C)
            if d > R + 0.4: continue
            if d > R - 1.2 and h(x, F, z, 7) < 0.3: continue        # a broken edge
            ring = int(d) % 4 == 0
            g.set(x, F, z, 'dark_prismarine' if ring else ('prismarine_bricks' if h(x, F, z) > 0.25 else 'prismarine'))
            if d < 2.5: g.set(x, F, z, 'sea_lantern')
            if 3 < d < 12 and h(x, F + 1, z, 8) < 0.04: g.set(x, F + 1, z, 'tube_coral_block' if h(x, 1, z) > 0.5 else 'brain_coral_block')
    # pillars under the platform down into the sea, and a ring of standing pillars with broken arches on top
    for k in range(10):
        a = k * 2 * math.pi / 10
        px, pz = int(round(C + math.sin(a) * (R - 2))), int(round(C + math.cos(a) * (R - 2)))
        for y in range(0, F):
            g.set(px, y, pz, 'prismarine_bricks' if y % 4 else 'dark_prismarine')
        top = F + 1 + (6 if k % 3 else 3)
        for y in range(F + 1, top):
            g.set(px, y, pz, 'prismarine_bricks' if (y + k) % 5 else 'sea_lantern')
        g.set(px, top, pz, 'prismarine_brick_slab', type='bottom')
        if k % 2 == 0:                                  # an arch to the next pillar (some fallen)
            b = (k + 1) * 2 * math.pi / 10
            qx, qz = C + math.sin(b) * (R - 2), C + math.cos(b) * (R - 2)
            for i in range(1, 6):
                u = i / 6
                x = int(round(px + (qx - px) * u)); z = int(round(pz + (qz - pz) * u))
                y = top - 1 + int(round(math.sin(u * math.pi) * 2))
                if not (k == 4 and i > 2): g.set(x, y, z, 'dark_prismarine')
    for x in range(C - 1, C + 2):
        for z in range(C - 1, C + 2):
            for y in range(0, F): g.set(x, y, z, 'dark_prismarine')
    return g, F + 1


# ---------------------------------------------------------------------------------------------- Cindercrown caldera
def caldera():
    g = Grid(); R = 22; C = R; H = 11; CR = 9
    for x in range(2 * R + 1):
        for z in range(2 * R + 1):
            d = math.hypot(x - C, z - C)
            if d > R: continue
            if d <= CR:
                top = H
            else:
                top = int(H + 3 - (d - CR) * (H + 3) / (R - CR) + (h(x, 0, z, 9) - 0.5) * 1.6)
                top = max(0, top)
            for y in range(0, top + 1):
                if d <= CR and y == top:
                    b = 'magma_block' if h(x, y, z, 10) < 0.12 else ('blackstone' if h(x, y, z, 11) > 0.45 else 'basalt')
                    g.set(x, y, z, b, **({'axis': 'y'} if b == 'basalt' else {}))
                elif y >= top - 1:
                    b = 'basalt' if h(x, y, z, 12) > 0.4 else ('blackstone' if h(x, y, z, 13) > 0.3 else 'magma_block')
                    g.set(x, y, z, b, **({'axis': 'y'} if b == 'basalt' else {}))
                else:
                    g.set(x, y, z, 'blackstone' if h(x, y, z, 14) > 0.5 else 'smooth_basalt')
            # the rim: a jagged lip round the crater, glowing seams
            if CR < d <= CR + 2.2:
                lip = H + 1 + int(h(x, 1, z, 15) * 3)
                for y in range(H + 1, lip + 1):
                    g.set(x, y, z, 'magma_block' if h(x, y, z, 16) < 0.2 else 'basalt', **({} if h(x, y, z, 16) < 0.2 else {'axis': 'y'}))
    # a stair ramp cut up the south flank into the crater
    for i in range(0, H + 3):
        z = 2 * R - 2 - i
        for x in range(C - 1, C + 2):
            for y in range(i + 1, H + 6): g.set(x, y, z, 'cave_air')
            g.set(x, i, z, 'polished_blackstone_bricks')
    for z in range(C + CR - 1, C + CR + 4):
        for x in range(C - 1, C + 2):
            for y in range(H + 1, H + 6): g.set(x, y, z, 'cave_air')
    # two lava pockets set into the rim, behind a blackstone kerb
    for (lx, lz) in ((C - 7, C - 5), (C + 6, C - 6)):
        g.set(lx, H, lz, 'lava'); g.set(lx + 1, H, lz, 'lava')
    return g, H + 1


# ---------------------------------------------------------------------------------------------- Patchwork sewer
def sewer():
    g = Grid(); W, L, D = 21, 31, 14   # chamber x 0..20, z 0..30; the street is D above the chamber floor
    cx = W // 2
    for x in range(-1, W + 1):
        for z in range(-1, L + 1):
            for y in range(-1, 9):
                wall = x in (-1, W) or z in (-1, L) or y in (-1, 8)
                vault = y >= 6 and min(x, W - 1 - x) < (y - 5)     # chamfered vault corners
                if wall or vault:
                    g.set(x, y, z, 'mossy_stone_bricks' if h(x, y, z, 17) < 0.3 else ('cracked_stone_bricks' if h(x, y, z, 18) < 0.2 else 'stone_bricks'))
                else:
                    g.set(x, y, z, 'cave_air')
    for x in range(W):
        for z in range(L):
            ch = abs(x - cx) <= 1
            g.set(x, 0, z, 'water' if ch else ('stone_bricks' if h(x, 0, z, 19) > 0.2 else 'mossy_stone_bricks'))
            if ch: g.set(x, -1, z, 'mud_bricks')
    # a wide arena platform over the channel in the middle, ribs along the vault, pipes and grates
    for x in range(cx - 1, cx + 2):
        for z in range(10, 21): g.set(x, 0, z, 'stone_bricks')
    for z in range(2, L, 6):
        for x in range(W):
            g.set(x, 7, z, 'polished_andesite')
        g.set(0, 3, z, 'iron_bars', north='true', south='true'); g.set(W - 1, 3, z, 'iron_bars', north='true', south='true')
        g.set(2, 6, z, 'lantern', hanging='true'); g.set(W - 3, 6, z, 'lantern', hanging='true')
    for y in range(1, 6):
        g.set(1, y, 4, 'copper_grate'); g.set(W - 2, y, 25, 'copper_grate')
    for z in range(0, L, 1):
        if h(0, 1, z, 20) < 0.08: g.set(2, 1, z, 'cobweb')
    # the shaft up to the street: ladder on the north wall of a 3x3 shaft, an iron trapdoor manhole in a cobble ring
    sx, sz = cx, 1
    for y in range(8, D + 1):
        for x in range(sx - 2, sx + 3):
            for z in range(sz - 2, sz + 3):
                edge = x in (sx - 2, sx + 2) or z in (sz - 2, sz + 2)
                g.set(x, y, z, ('cobblestone' if y == D else 'stone_bricks') if edge else 'cave_air')
    for y in range(1, D):
        g.set(sx, y, sz - 1 if y >= 8 else 0, 'ladder', facing='south')
    for y in range(1, 8): g.set(sx, y, 0, 'ladder', facing='south')
    g.set(sx, D, sz, 'iron_trapdoor', facing='south', half='top', open='false')
    g.set(sx - 1, D, sz, 'cave_air'); g.set(sx + 1, D, sz, 'cave_air')
    g.set(sx - 1, D, sz, 'iron_trapdoor', facing='south', half='top', open='false')
    g.set(sx + 1, D, sz, 'iron_trapdoor', facing='south', half='top', open='false')
    return g, 1


LAIRS = {
    # id: (builder, biomes, start_height, terrain_adaptation, spacing, separation, salt)
    'rootmaw_grove': (grove, ['minecraft:forest', 'minecraft:dark_forest', 'minecraft:birch_forest', 'minecraft:old_growth_birch_forest',
                              'minecraft:flower_forest', 'minecraft:taiga', 'minecraft:old_growth_spruce_taiga'], 0, 'beard_thin', 64, 28, 20261220),
    'tidewyrm_reef': (reef, ['minecraft:deep_ocean', 'minecraft:deep_lukewarm_ocean', 'minecraft:deep_cold_ocean', 'minecraft:ocean',
                             'minecraft:lukewarm_ocean', 'minecraft:warm_ocean'], -12, 'none', 64, 28, 20261221),
    'cindercrown_caldera': (caldera, ['minecraft:badlands', 'minecraft:eroded_badlands', 'minecraft:wooded_badlands'], 0, 'beard_thin', 48, 20, 20261222),
    'patchwork_sewer': (sewer, ['minecraft:plains', 'minecraft:savanna', 'minecraft:desert', 'minecraft:snowy_plains', 'minecraft:taiga',
                                'minecraft:meadow', 'minecraft:sunflower_plains'], -16, 'none', 56, 24, 20261223),
}


def main():
    for lid, (fn, biomes, sh, ta, sp, sep, salt) in LAIRS.items():
        g, floor = fn()
        keys = list(g.b)
        mn = tuple(min(k[i] for k in keys) for i in range(3)); mx = tuple(max(k[i] for k in keys) for i in range(3))
        os.makedirs(os.path.join(ROOT, 'structure', 'lair'), exist_ok=True)
        res = g.export(os.path.join(ROOT, 'structure', 'lair', lid + '.nbt'), box=(mn, mx))
        print(f'{lid}: {len(keys)} blocks, size {[mx[i] - mn[i] + 1 for i in range(3)]}, FLOOR {floor - mn[1]}')
        write_json(f'worldgen/structure/{lid}.json', {
            'type': 'minecraft:jigsaw', 'biomes': f'#jjkcraft:has_structure/{lid}', 'step': 'surface_structures',
            'spawn_overrides': {}, 'terrain_adaptation': ta, 'start_pool': f'jjkcraft:lair/{lid}', 'size': 1,
            'start_height': {'absolute': sh}, 'project_start_to_heightmap': 'WORLD_SURFACE_WG',
            'max_distance_from_center': 80, 'use_expansion_hack': False})
        write_json(f'worldgen/structure_set/{lid}.json', {
            'structures': [{'structure': f'jjkcraft:{lid}', 'weight': 1}],
            'placement': {'type': 'minecraft:random_spread', 'spacing': sp, 'separation': sep, 'salt': salt}})
        write_json(f'worldgen/template_pool/lair/{lid}.json', {'fallback': 'minecraft:empty', 'elements': [{'weight': 1, 'element': {
            'element_type': 'minecraft:single_pool_element', 'location': f'jjkcraft:lair/{lid}', 'projection': 'rigid',
            'processors': 'minecraft:empty'}}]})
        write_json(f'tags/worldgen/biome/has_structure/{lid}.json', {'values': biomes})


if __name__ == '__main__':
    main()
