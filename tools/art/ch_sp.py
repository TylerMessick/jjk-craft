"""Special-grade wanderers (large budget: 128x128 sheet, at most 120 cubes). Original designs drawn from each name.

grave_bloom          a corpse flower blooming out of a grave mound: tombstone petals, an eyed and toothed heart, vine arms
night_parade_herald  the tall lantern-headed leader of a procession of the dead: robe of tiny masks, a banner pole of bells
shibuya_conductor    a station conductor whose face is a clock: long coat, signal lantern, a ticket-punch claw
veil_keeper          a robed keeper holding up a heavy curtain covered in eyes; small hands crawl under its hem
wanderer_of_ruin     a hunched pilgrim carrying a whole ruined house on its back, a ringed staff, a cracked stone mask

Each has a "phase" clip (the turn at half health) and a phase-two attack; the server switches the moveset."""
import math
from ch_kit import (Model, Pose, track, S, C, decay, H, ramp_of, ramp, surface, lit, mottle, vein, glow, mix, vnoise,
                    hash3, CLEAR, mx, biped_walk, clamp, sbox)
from ch_g2 import basic

GHOST_G = (150, 255, 190, 220)


# ====================================================================================================== Grave Bloom
DIRT = ramp_of('#120d09', '#241a12', '#38291c', '#4c3a28')
GRAVE = ramp_of('#1d1e22', '#393b41', '#5a5d64', '#80838a', '#a6a9ae')
STEM = ramp_of('#0d140c', '#1c2a18', '#2f4326', '#466338')
BLOOM = ramp_of('#12040b', '#2a0a1a', '#45102c', '#641a40', '#86305a')
PETALS = 6


def grave_bloom():
    m = Model('grave_bloom', 128, 128)
    m.bone('body', 'root', (0, 0, 0))
    m.box('body', (-12, 0, -10), (24, 6, 20), 'dirt', tag='mound')
    m.box('body', (-9, 6, -7), (18, 3, 14), 'dirt', tag='mound')
    for k, (x, z, rz) in enumerate(((-8, -8, 20), (7, -6, -25), (9, 5, -10), (-6, 7, 15))):
        m.box('body', (x - 1, 5, z - 1), (2, 5, 2), 'bonehand', rot=(0, 0, rz), pivot=(x, 5, z))   # the buried reaching out
    for k, (x, z) in enumerate(((-10, -2), (10, 0), (-3, -9), (4, 8), (-7, 6), (6, -8))):
        m.box('body', (x - 1, 6, z - 1), (2, 2, 2), 'flower')
    L = {}
    for k, ang in enumerate((45, 135, 225, 315)):
        b = f'root{k}'
        a = math.radians(ang)
        m.bone(b, 'body', (math.sin(a) * 9, 2, math.cos(a) * 8), rot=(0, ang, 0))
        sbox(m, 1, f'rt{k % 2}', L, b, (math.sin(a) * 9 - 1.5, 0, math.cos(a) * 8 - 1.5), (3, 3, 12), 'stem', tag='root')
    m.bone('stem', 'body', (0, 8, 0))
    m.box('stem', (-2.5, 8, -2.5), (5, 22, 5), 'stem', tag='stem')
    for k, (y, rz) in enumerate(((13, 40), (19, -40), (25, 35))):
        m.box('stem', (-0.5 + (2.5 if rz > 0 else -2.5), y, -0.5), (1, 3, 1), 'thorn', rot=(0, 0, rz), pivot=(0, y, 0))
    m.bone('bloom', 'stem', (0, 31, 0))
    m.box('bloom', (-5, 29, -5), (10, 9, 10), 'bloom', tag='heart')
    m.box('bloom', (-4, 30, -5.6), (8, 7, 1), 'bloom', tag='face')
    for k in range(PETALS):
        ang = k * 360 / PETALS + 30
        b = f'petal{k}'
        m.bone(b, 'bloom', (0, 33, 0), rot=(-22, ang, 0))
        sbox(m, 1, 'pt', L, b, (-3, 32, -16), (6, 2, 12), 'grave', tag='petal')
    for sd, s in ((1, 'l'), (-1, 'r')):
        prev = 'stem'
        for k in range(3):
            b = f'vine_{s}{k}'
            y = 24 - k * 9
            m.bone(b, prev, (sd * (2.5 + k * 0.5), 24 if k == 0 else y + 9, 0), rot=((-10, 0, -sd * 70) if k == 0 else (0, 0, -sd * 15)))
            sbox(m, sd, f'v{k}', L, b, (mx(sd, 1.5 + k * 0.5, 2), y, -1), (2, 9, 2), 'stem', tag='vine')
            prev = b
        sbox(m, sd, 'vt', L, prev, (mx(sd, 3, 1), 3, -1.5), (1, 4, 3), 'thorn', tag='hook')

    def feat(c):
        if c.cube.tag == 'petal':
            # each petal is a weathered tombstone lying open: rounded end, a carved border and incised marks that glow
            ox, oy, oz = c.cube.origin
            u = (c.x - ox) / 6
            w = (c.z - oz) / 12                                                   # 0 = tip, 1 = root
            if c.face in ('top', 'bottom') and w < 0.18 and (u < 0.18 or u > 0.82):
                return CLEAR, None
            if c.face == 'top':
                border = u < 0.12 or u > 0.88 or w < 0.08
                if border:
                    return ramp(GRAVE, 0.75, c.i, c.j), None
                inc = (0.3 < u < 0.7 and int(w * 12) % 3 == 1 and hash3(int(u * 6), int(w * 12), 1, 3) > 0.35) or (abs(u - 0.5) < 0.09 and 0.2 < w < 0.75)
                if inc:
                    return H('#0e1a12'), GHOST_G
                if vnoise(c.x, c.y, c.z, 141) > 0.7:
                    return H('#3d5232'), None                                    # moss
            return ramp(GRAVE, lit(c) + mottle(c, 142, 1.6, 0.18), c.i, c.j, .35), None
        if c.cube.tag == 'face':
            if c.face == 'front':
                # the heart's face: a ring of teeth round a throat, three eyes above it
                d = math.hypot(c.x, (c.y - 32.5) * 1.2)
                for ex in (-2.5, 0, 2.5):
                    if math.hypot(c.x - ex, c.y - 35.5) < 0.8:
                        return H('#e8fff0'), (180, 255, 210, 255)
                if d < 1.4:
                    return H('#0a0306'), (120, 255, 170, 160)
                if d < 2.6:
                    return (H('#efe8d8') if int(math.degrees(math.atan2(c.y - 32.5, c.x)) // 30) % 2 == 0 else H('#2a0a14')), None
            return ramp(BLOOM, lit(c) + 0.1, c.i, c.j), None
        if c.mat == 'bloom':
            vn = vein(c, 143, 0.025, 2.0) and c.face != 'bottom'
            return (H('#d86aa0'), (255, 120, 190, 140)) if vn else (ramp(BLOOM, lit(c) + mottle(c, 144, 1.5, 0.2), c.i, c.j, .3), None)
        if c.mat == 'dirt':
            if c.face == 'top' and vnoise(c.x / 2, 0, c.z / 2, 145) > 0.62:
                return H('#2a3a1c'), None
            return surface(c, DIRT, 146, 0.3), None
        if c.mat == 'bonehand':
            return ramp(ramp_of('#4a453c', '#8a8273', '#c9c1ae'), lit(c) + (0.2 if c.y > 8 else 0), c.i, c.j), None
        if c.mat == 'flower':
            return (H('#a9ffd0'), GHOST_G) if c.face == 'top' else (H('#2a4a30'), None)
        if c.mat == 'thorn':
            return ramp(ramp_of('#1a1410', '#4a3a2c', '#9a8a70'), lit(c) + 0.2, c.i, c.j), None
        if c.mat == 'stem' and c.side and vein(c, 147, 0.02, 2.5) and vnoise(c.x / 4, c.y / 4, c.z / 4, 149) > 0.55:
            return H('#7cff9a'), (110, 255, 150, 150)
        return None
    shade = basic({'stem': (STEM, 148, 0.25), '_': (DIRT, 14, 0.2)}, feat)

    A = {}
    VINES = [(f'vine_{s}{k}', s, k) for s in ('l', 'r') for k in range(3)]

    def petals(p, open_, wob=0.0, t=0.0):
        for k in range(PETALS):
            p.rot(f'petal{k}', -25 * open_ + wob * S(t, 2.0, k / PETALS))

    def idle(t):
        p = Pose()
        petals(p, 0.15 * (1 + S(t, 4.0)), 4, t)
        p.rot('stem', 3 * S(t, 4.0, 0.2), 0, 4 * S(t, 8.0))
        p.rot('bloom', 4 * S(t, 4.0, 0.3), 8 * S(t, 8.0, 0.1), 0)
        for b, s, k in VINES:
            p.rot(b, 6 * S(t, 2.0, k * 0.15 + (0.5 if s == 'r' else 0)), 0, (1 if s == 'l' else -1) * 6 * S(t, 4.0, k * 0.2))
        return p
    A['idle'] = (idle, 8.0, True)

    def walk(t):
        # drags its mound along on the roots: two roots reach and claw, the mound slides after them
        p = idle(t)
        L = 2.0
        for k in range(4):
            p.rot(f'root{k}', -18 * max(0, S(t, L, 0.5 * (k % 2))), 0, 0)
        p.pos('body', 0, 0.8 * abs(S(t, L)), 0).rot('body', 2 * S(t, L, 0.25), 0, 2 * S(t, L))
        return p
    A['walk'] = (walk, 8.0, True)
    A['run'] = (lambda t: walk(t * 2), 4.0, True)

    def spawn(t):
        p = Pose()
        u = track(t, [(0, 0), (0.9, 1, 'out')])
        p.scl('stem', 1, 0.1 + 0.9 * u, 1)
        petals(p, -1.2 * (1 - u))
        p.pos('body', 0, -4 * (1 - u), 0)
        return p
    A['spawn'] = (spawn, 1.0, False)

    def whip(t):
        # the left vine coils back and lashes across: contact 0.45 s
        p = Pose()
        p.rot('vine_l0', track(t, [(0, 0), (0.3, 30, 'out'), (0.45, -60, 'in'), (0.9, 0, 'io')]),
              track(t, [(0, 0), (0.3, 60, 'out'), (0.45, -70, 'in'), (0.9, 0, 'io')]), 0)
        p.rot('vine_l1', 0, 0, track(t, [(0, 0), (0.3, 40), (0.45, -20, 'in'), (0.9, 0)]))
        p.rot('vine_l2', 0, 0, track(t, [(0, 0), (0.3, 50), (0.45, -30, 'in'), (0.9, 0)]))
        p.rot('stem', 0, track(t, [(0, 0), (0.3, 15), (0.45, -15, 'in'), (0.9, 0)]), 0)
        return p
    A['attack_whip'] = (whip, 0.9, False, 0.45)

    def launch(t):
        # the tombstone petals fold shut, then spring wide and loose: contact 0.55 s
        p = Pose()
        petals(p, track(t, [(0, 0), (0.35, -0.8, 'out'), (0.55, 1.6, 'in'), (0.8, 1.4), (1.3, 0.2, 'io')]))
        p.rot('bloom', track(t, [(0, 0), (0.35, 10), (0.55, -18, 'in'), (1.3, 0)]))
        return p
    A['attack_petals'] = (launch, 1.3, False, 0.55)

    def spores(t):
        # the heart swells and pulses out a cloud of pale spores: contact 0.5 s
        p = Pose()
        sw = track(t, [(0, 0), (0.4, 1, 'out'), (0.5, -0.3, 'in'), (1.0, 0, 'io')])
        p.scl('bloom', 1 + 0.2 * sw, 1 + 0.2 * sw, 1 + 0.2 * sw)
        petals(p, 0.6 * max(0, sw))
        return p
    A['attack_spores'] = (spores, 1.0, False, 0.5)

    def phase(t):
        # half health: the bloom tears fully open, stem straining upward, roots rip free of the mound: burst at 0.8 s
        p = Pose()
        u = track(t, [(0, 0), (0.6, -0.4, 'out'), (0.8, 1.2, 'in'), (1.6, 1, 'io')])
        petals(p, 1.0 * u + 0.15 * S(t, 0.2) * decay(t, 0.8, 3))
        p.scl('stem', 1, 1 + 0.2 * max(0, u), 1).rot('bloom', -25 * max(0, u))
        for k in range(4):
            p.rot(f'root{k}', -30 * max(0, u))
        for b, s, k in VINES:
            p.rot(b, -40 * max(0, u) if k == 0 else 0)
        return p
    A['phase'] = (phase, 1.6, False, 0.8)

    def harvest(t):
        # phase two: both vines whirl round the stem in one reaping sweep: contact 0.6 s
        p = Pose()
        p.rot('stem', 0, track(t, [(0, 0), (0.35, -50, 'out'), (0.6, 200, 'in'), (0.9, 360, 'out'), (1.3, 360)]), 0)
        for b, s, k in VINES:
            if k == 0:
                p.rot(b, 0, 0, (1 if s == 'l' else -1) * track(t, [(0, 0), (0.35, -20), (0.6, -40, 'in'), (1.3, 0)]))
        return p
    A['attack_harvest'] = (harvest, 1.3, False, 0.6)

    def death(t):
        p = Pose()
        u = track(t, [(0, 0), (1.0, 1, 'in2')])
        p.rot('stem', 70 * u).scl('stem', 1, 1 - 0.2 * u, 1)
        petals(p, -1.4 * u)
        return p
    A['death'] = (death, 1.0, False)
    return m, shade, A


# ====================================================================================================== Night Parade Herald
ROBE_NH = ramp_of('#07060a', '#110f18', '#1d1a29', '#2c283c')
LANTERN = [H('#3a1c08'), H('#9a4a14'), H('#e08a2a'), H('#ffc86a'), H('#fff0c8')]


def night_parade_herald():
    m = Model('night_parade_herald', 128, 128)
    m.bone('body', 'root', (0, 26, 0))
    m.box('body', (-7, 6, -6), (14, 10, 12), 'robe', tag='masks')                # robe tiers, widening to the hem
    m.box('body', (-6, 15, -5), (12, 11, 10), 'robe', tag='masks')
    m.bone('chest', 'body', (0, 26, 0))
    m.box('chest', (-5, 26, -4), (10, 12, 8), 'robe', tag='masks')
    m.box('chest', (-7, 36, -4.5), (14, 3, 9), 'robe')                           # stiff shoulders
    m.box('chest', (-1.5, 33, -4.6), (3, 6, 1), 'cord')                          # a knotted cord down the front
    prev = 'chest'
    for k in range(3):
        b = f'neck{k}'
        m.bone(b, prev, (0, 39 + k * 5, 0), rot=(8 if k == 0 else -6, 0, 0))
        m.box(b, (-1, 39 + k * 5, -1), (2, 5, 2), 'neck')
        prev = b
    m.bone('lantern', prev, (0, 54, 0))
    m.box('lantern', (-4.5, 54, -4.5), (9, 11, 9), 'lantern', tag='lantern')
    m.box('lantern', (-3.5, 65, -3.5), (7, 1.5, 7), 'cap')
    m.box('lantern', (-3.5, 53, -3.5), (7, 1.5, 7), 'cap')
    m.box('lantern', (-0.5, 66.5, -0.5), (1, 3, 1), 'cap')
    L = {}
    for sd, s in ((1, 'l'), (-1, 'r')):
        m.bone('arm_' + s, 'chest', (sd * 6.5, 37, 0), rot=(0, 0, -sd * 6))
        sbox(m, sd, 'au', L, 'arm_' + s, (mx(sd, 5.5, 3), 27, -1.5), (3, 10, 3), 'robe', tag='sleeve')
        m.bone('fore_' + s, 'arm_' + s, (sd * 7, 27.5, 0), rot=(-50, 0, 0))
        sbox(m, sd, 'af', L, 'fore_' + s, (mx(sd, 5.5, 3), 18, -1.5), (3, 10, 3), 'robe', tag='sleeve')
        sbox(m, sd, 'ah', L, 'fore_' + s, (mx(sd, 6, 2), 15, -1), (2, 3, 2), 'neck', tag='hand')
        m.bone('leg_' + s, 'body', (sd * 2.5, 8, 0))
        sbox(m, sd, 'lg', L, 'leg_' + s, (mx(sd, 1.5, 2), 3, -1), (2, 6, 2), 'neck')
        sbox(m, sd, 'gt', L, 'leg_' + s, (mx(sd, 1, 3), 0, -3.5), (3, 3, 7), 'geta')    # tall wooden clogs
    # the banner pole in the right hand: bells on a crossbar, a long banner hanging from it
    m.bone('pole', 'fore_r', (-7, 16, 0))
    m.box('pole', (-7.5, -6, -0.5), (1, 50, 1), 'pole')
    m.box('pole', (-14, 40, -0.5), (14, 1, 1), 'pole')
    m.bone('banner', 'pole', (-7, 40, 0))
    m.box('banner', (-13.5, 20, -0.25), (6, 20, 1), 'banner', tag='banner')
    for k, x in enumerate((-13.5, -11, -8.5)):
        m.box('pole', (x - 0.75, 37, -0.75), (1.5, 2, 1.5), 'bell')
    m.bone('drum', 'fore_l', (7, 16, -2))
    m.box('drum', (5, 13, -4.5), (5, 5, 3), 'drum')

    def feat(c):
        if c.cube.tag == 'lantern':
            # paper lantern head: ribbed bands, a face burnt through the paper (two slant eyes, a wide grin)
            if c.side and (int(c.y) % 2 == 0) and c.j % 2 == 0:
                rib = True
            else:
                rib = False
            if c.face == 'front':
                ax = abs(c.x)
                if 60 < c.y < 62 and 0.8 < ax < 3.2 and (c.y - 60) < (ax - 0.8) * 0.9 + 0.5:
                    return H('#1a0602'), (255, 240, 170, 255)
                if 56.5 < c.y < 58.5 and ax < 3.6 - (c.y - 56.5) * 0.6 and ax > 0:
                    return H('#1a0602'), (255, 220, 130, 255)
            if rib:
                return LANTERN[1], (230, 120, 40, 120)
            v = 0.5 + 0.35 * (1 - abs(c.y - 59.5) / 6) + mottle(c, 151, 1.5, 0.1)
            col = ramp(LANTERN, v, c.i, c.j, .3)
            return col, (col[0], col[1], col[2], 150)
        if c.cube.tag == 'masks' and c.side:
            # the robe is sewn from small masks: pale ovals, each with two eye holes and a faint glow behind
            u = c.x if c.face in ('front', 'back') else c.z
            cx, cy = (u + 40) % 4, (c.y + 40 + (2 if int((u + 40) // 4) % 2 else 0)) % 5
            if 0.5 < cx < 3.5 and 0.5 < cy < 4.5:
                if 2.6 < cy < 3.6 and (0.9 < cx < 1.7 or 2.3 < cx < 3.1):
                    return H('#050407'), (190, 160, 255, 160)
                tone = hash3(int((u + 40) // 4), int((c.y + 40) // 5), 3, 152)
                return ramp(ramp_of('#4a4458', '#8b84a0', '#c9c2da'), 0.4 + 0.5 * tone, c.i, c.j), None
            return ramp(ROBE_NH, lit(c), c.i, c.j), None
        if c.mat == 'banner':
            # a long banner with a column of brush-mark glyph shapes (not letters) glowing ember red
            if c.face in ('front', 'back') and abs(c.x + 10.5) < 1.2 and int(c.y) % 4 != 0 and hash3(int(c.y), 1, 2, 153) > 0.3:
                return H('#3a0505'), (255, 80, 50, 200)
            return ramp(ramp_of('#cbbfa4', '#e6dcc2', '#f4ecd8'), lit(c), c.i, c.j), None
        if c.mat == 'bell':
            return ramp(ramp_of('#3a2a0a', '#8a6a1a', '#d8b040'), lit(c) + 0.2, c.i, c.j), (255, 210, 90, 90)
        if c.mat == 'geta':
            if c.face in ('left', 'right') and c.y < 2 and 1 < c.z - c.cube.origin[2] < 6:
                return CLEAR, None
            return ramp(ramp_of('#1a120a', '#3a2814', '#5a4024'), lit(c), c.i, c.j), None
        if c.mat == 'drum':
            if c.face in ('front', 'back'):
                d = math.hypot(c.x - 7.5, c.y - 15.5)
                return (H('#d9cdb0') if d < 2 else H('#7a1212')), ((255, 200, 140, 90) if d < 1 else None)
            return ramp(ramp_of('#3a0a0a', '#7a1414', '#a82222'), lit(c), c.i, c.j), None
        if c.mat == 'cord':
            return (H('#c23030') if (c.j % 2) else H('#6a1414')), None
        return None
    shade = basic({'robe': (ROBE_NH, 154, 0.2), 'neck': (ramp_of('#1a1620', '#2e2838', '#463e52'), 155, 0.15),
                   'cap': (ramp_of('#0a0806', '#1c1610', '#2e241a'), 156, 0.15), 'pole': (ramp_of('#1a120a', '#3a2814', '#5a4024'), 157, 0.15),
                   '_': (ROBE_NH, 15, 0.2)}, feat)

    A = {}

    def idle(t):
        p = Pose()
        p.rot('lantern', 4 * S(t, 4.0), 0, 6 * S(t, 8.0)).rot('neck2', 3 * S(t, 4.0, 0.2)).rot('neck1', 2 * S(t, 4.0, 0.4))
        p.rot('banner', 5 * S(t, 2.0)).rot('pole', 0, 0, 2 * S(t, 4.0))
        p.pos('body', 0, 0.4 * S(t, 4.0), 0)
        return p
    A['idle'] = (idle, 8.0, True)

    def walk(t):
        # a slow processional step: each foot lifts high on its clog and sets down with a pause
        p = biped_walk(Pose(), t, 0.45, 28, 40, 0, 0.6, legs=('leg_l', 'leg_r'), shins=(None, None), arms=(None, None))
        p.rot('lantern', 4 * S(t, 0.9, 0.1)).rot('banner', 8 * S(t, 0.9, 0.3)).rot('pole', 4 * S(t, 0.9))
        return p
    A['walk'] = (walk, 0.9, True)

    def run(t):
        p = biped_walk(Pose(), t, 0.4, 40, 50, 0, 1.2, legs=('leg_l', 'leg_r'), shins=(None, None), arms=(None, None))
        p.rot('chest', 14).rot('neck0', 20).rot('lantern', -20).rot('banner', 25)
        return p
    A['run'] = (run, 0.4, True)

    def spawn(t):
        p = Pose()
        u = track(t, [(0, 0), (0.9, 1, 'out')])
        p.scl('body', 1, 0.2 + 0.8 * u, 1).rot('lantern', 30 * (1 - u))
        return p
    A['spawn'] = (spawn, 1.0, False)

    def thrust(t):
        # drives the banner pole forward like a spear: contact 0.45 s
        p = Pose()
        p.rot('arm_r', track(t, [(0, 0), (0.3, 20, 'out'), (0.45, -70, 'in'), (0.8, -60), (1.1, 0, 'io')]))
        p.rot('fore_r', track(t, [(0, 0), (0.3, -20), (0.45, 50, 'in'), (1.1, 0)]))
        p.rot('chest', track(t, [(0, 0), (0.3, -8), (0.45, 14, 'in'), (1.1, 0)]))
        return p
    A['attack_pole'] = (thrust, 1.1, False, 0.45)

    def gaze(t):
        # the lantern head lowers on its long neck to stare: the light lances out at 0.6 s
        p = Pose()
        u = track(t, [(0, 0), (0.5, 1, 'out'), (1.4, 1), (1.8, 0, 'io')])
        p.rot('neck0', 25 * u).rot('neck1', 20 * u).rot('neck2', 15 * u).rot('lantern', -30 * u)
        p.scl('lantern', 1 + 0.08 * u * (1 + S(t, 0.2)), 1, 1 + 0.08 * u * (1 + S(t, 0.2)))
        return p
    A['attack_gaze'] = (gaze, 1.8, False, 0.6)

    def procession(t):
        # raises the banner high and rings the bells: the phantom procession marches at 0.7 s
        p = Pose()
        u = track(t, [(0, 0), (0.6, 1, 'out'), (1.4, 1), (1.8, 0, 'io')])
        p.rot('arm_r', -150 * u).rot('fore_r', 40 * u)
        p.rot('pole', 0, 0, 8 * S(t, 0.25) * u).rot('banner', 20 * S(t, 0.5) * u)
        p.rot('lantern', -15 * u)
        return p
    A['attack_procession'] = (procession, 1.8, False, 0.7)

    def phase(t):
        # beats the drum three times; the procession behind it folds into its body: burst at 0.7 s
        p = Pose()
        hits = [0.2, 0.45, 0.7]
        h = sum(math.exp(-max(0, t - x) * 18) * (1 if t >= x else 0) for x in hits)
        p.rot('arm_l', -60 - 10 * h).rot('fore_l', -40 + 30 * h)
        p.rot('lantern', -20 * min(1, t / 0.7)).scl('lantern', 1 + 0.15 * h, 1 + 0.15 * h, 1 + 0.15 * h)
        p.rot('chest', -10 * min(1, t / 0.7))
        return p
    A['phase'] = (phase, 1.4, False, 0.7)

    def drum(t):
        # phase two: a stamping drum beat, each stamp a shockwave: contact 0.5 s
        p = Pose()
        p.rot('leg_r', track(t, [(0, 0), (0.35, -50, 'out'), (0.5, 0, 'in'), (0.9, 0)]))
        p.rot('arm_l', track(t, [(0, 0), (0.35, -90), (0.5, -50, 'in'), (0.9, 0)])).rot('fore_l', track(t, [(0, 0), (0.35, -60), (0.5, 0, 'in'), (0.9, 0)]))
        p.pos('body', 0, track(t, [(0, 0), (0.35, 2), (0.5, -2, 'in'), (0.9, 0)]), 0)
        return p
    A['attack_drum'] = (drum, 0.9, False, 0.5)

    def death(t):
        p = Pose()
        u = track(t, [(0, 0), (1.0, 1, 'in2')])
        p.scl('body', 1, 1 - 0.7 * u, 1).rot('neck0', 50 * u).rot('lantern', 40 * u)
        return p
    A['death'] = (death, 1.0, False)
    return m, shade, A


# ====================================================================================================== Shibuya Conductor
COAT_SC = ramp_of('#06070c', '#0e1220', '#1a2036', '#283152')
BRASS = ramp_of('#3a2a0a', '#7a5a1a', '#c09030', '#f0d070')


def shibuya_conductor():
    m = Model('shibuya_conductor', 128, 128)
    m.bone('body', 'root', (0, 24, 0))
    m.box('body', (-4, 22, -2.5), (8, 4, 5), 'coat')
    m.box('body', (-4.5, 7, -2.8), (4, 15, 1), 'coat', tag='tail')                # coat tails split at the front
    m.box('body', (0.5, 7, -2.8), (4, 15, 1), 'coat', tag='tail')
    m.box('body', (-4.5, 6, 1.8), (9, 16, 1), 'coat', tag='tail')
    m.bone('chest', 'body', (0, 26, 0), rot=(4, 0, 0))
    m.box('chest', (-4.5, 26, -3), (9, 12, 6), 'coat', tag='coat')
    L = {}
    for sd in (1, -1):
        sbox(m, sd, 'ep', L, 'chest', (mx(sd, 4, 3), 37, -3), (3, 1.5, 6), 'brass', tag='epaulette')
    m.box('chest', (-1, 38, -1), (2, 3, 2), 'skin')
    m.bone('head', 'chest', (0, 41, 0))
    m.box('head', (-4.5, 40, -2), (9, 9, 5), 'clock', tag='dial')                # a station clock for a face
    m.box('head', (-5, 48.5, -3.5), (10, 2, 7), 'coat', tag='cap')
    m.box('head', (-5, 48, -6), (10, 1, 3), 'coat', tag='brim')
    m.box('head', (-3.5, 50, -2.5), (7, 2, 5), 'coat', tag='cap')
    m.bone('hand_h', 'head', (0, 44.5, -2.2))
    m.box('hand_h', (-0.5, 44.5, -2.6), (1, 3, 0.5), 'clockhand')
    m.bone('hand_m', 'head', (0, 44.5, -2.4))
    m.box('hand_m', (-0.5, 44.5, -2.9), (1, 4, 0.5), 'clockhand')
    for sd, s in ((1, 'l'), (-1, 'r')):
        m.bone('arm_' + s, 'chest', (sd * 5, 37, 0), rot=(0, 0, -sd * 5))
        sbox(m, sd, 'au', L, 'arm_' + s, (mx(sd, 4.5, 2.5), 27, -1.25), (2.5, 10, 2.5), 'coat')
        m.bone('fore_' + s, 'arm_' + s, (sd * 5.75, 27.5, 0), rot=(-20, 0, 0))
        sbox(m, sd, 'af', L, 'fore_' + s, (mx(sd, 4.5, 2.5), 18, -1.25), (2.5, 10, 2.5), 'coat', tag='cuff')
        m.bone('leg_' + s, 'body', (sd * 2, 23, 0))
        sbox(m, sd, 'lu', L, 'leg_' + s, (mx(sd, 0.75, 2.5), 12, -1.25), (2.5, 11, 2.5), 'coat')
        m.bone('shin_' + s, 'leg_' + s, (sd * 2, 12.5, 0))
        sbox(m, sd, 'ls', L, 'shin_' + s, (mx(sd, 0.9, 2.2), 2, -1.1), (2.2, 11, 2.2), 'coat')
        sbox(m, sd, 'lf', L, 'shin_' + s, (mx(sd, 0.5, 3), 0, -3.5), (3, 2, 5), 'shoe')
    # right hand: a ticket-punch claw; left hand: a signal lantern on a short chain
    for k, dz in enumerate((-1, 0.5)):
        m.box('fore_r', (-6.5 + k * 1.5, 13, dz - 0.5), (1, 5, 1), 'brass', tag='claw', rot=(0, 0, 10 - 20 * k), pivot=(-5.75, 18, dz))
    m.box('fore_r', (-6.75, 16, -1.5), (2, 2, 3), 'brass')
    m.bone('lamp', 'fore_l', (5.75, 18, 0))
    m.box('lamp', (5.25, 14, -0.5), (1, 4, 1), 'chain')
    m.box('lamp', (4, 9, -1.75), (3.5, 5, 3.5), 'lamp')

    def feat(c):
        if c.cube.tag == 'dial':
            if c.face == 'front':
                d = math.hypot(c.x, c.y - 44.5)
                ang = math.degrees(math.atan2(c.y - 44.5, c.x)) % 30
                if d > 4.3:
                    return ramp(BRASS, 0.5, c.i, c.j), None
                if d > 3.4 and (ang < 6 or ang > 24):
                    return H('#0b0b0f'), (230, 245, 255, 200)                      # hour ticks
                if d < 0.6:
                    return H('#1a1a22'), None
                return H('#dfe6ee'), (200, 225, 255, 170)                          # back-lit glass
            return ramp(BRASS, lit(c), c.i, c.j), None
        if c.mat == 'clockhand':
            return H('#0a0a0e'), None
        if c.cube.tag in ('coat', 'tail') and c.face == 'front' and abs(c.x) < 0.6 and int(c.y) % 3 == 0:
            return ramp(BRASS, 0.8, c.i, c.j), (255, 220, 120, 160)                  # brass buttons
        if c.cube.tag == 'cuff' and c.y < 20:
            return ramp(BRASS, lit(c), c.i, c.j), None
        if c.cube.tag == 'cap' and c.face == 'front' and 49 < c.y < 50.5 and abs(c.x) < 1:
            return H('#ffe28a'), (255, 220, 120, 230)                                 # cap badge (a plain wheel)
        if c.mat == 'lamp':
            if c.face != 'top' and c.face != 'bottom' and 9.8 < c.y < 13.2:
                return H('#ffb4b4'), (255, 70, 60, 255)                               # red signal glass
            return ramp(ramp_of('#0b0b0f', '#202028', '#3a3a48'), lit(c), c.i, c.j), None
        if c.mat == 'chain':
            return (H('#7a7a84') if c.j % 2 else H('#2a2a30')), None
        if c.mat == 'coat' and c.side and vein(c, 161, 0.025, 2.5) and vnoise(c.x / 5, c.y / 5, c.z / 5, 162) > 0.58:
            return H('#8fb4ff'), (140, 180, 255, 150)                                 # cursed-energy seams
        return None
    shade = basic({'coat': (COAT_SC, 163, 0.18), 'brass': (BRASS, 164, 0.15), 'skin': (ramp_of('#2a2430', '#4a4252'), 165, 0.1),
                   'shoe': (ramp_of('#050506', '#111114', '#1e1e22'), 166, 0.1), '_': (COAT_SC, 16, 0.2)}, feat)

    A = {}

    def face(t):
        # the clock runs: the minute hand sweeps a full turn every 6 s, the hour hand every 72 s (in steps)
        p = Pose()
        p.rot('hand_m', 0, 0, -360 * (t / 6.0))
        p.rot('hand_h', 0, 0, -30 * math.floor(t / 1.5) * 0.25 - 60)
        return p
    A['face'] = (face, 6.0, True)

    def idle(t):
        p = Pose()
        p.rot('chest', 1.5 * S(t, 4.0)).rot('head', 0, 0, 4 * S(t, 8.0))
        p.rot('lamp', 6 * S(t, 2.0), 0, 6 * S(t, 4.0, 0.25))
        p.rot('arm_r', -10 + 3 * S(t, 4.0))
        return p
    A['idle'] = (idle, 8.0, True)

    def walk(t):
        p = biped_walk(Pose(), t, 0.55, 22, 32, 0, 0.9, arms=('arm_l', None))
        p.rot('arm_r', -12).rot('lamp', 14 * S(t, 0.55))
        return p
    A['walk'] = (walk, 0.55, True)

    def run(t):
        p = biped_walk(Pose(), t, 0.5, 34, 55, 25, 1.6)
        p.rot('chest', 16).rot('lamp', 30)
        return p
    A['run'] = (run, 0.5, True)

    def spawn(t):
        p = Pose()
        u = track(t, [(0, 0), (0.9, 1, 'out')])
        p.scl('body', 0.6 + 0.4 * u, 0.6 + 0.4 * u, 0.6 + 0.4 * u).rot('head', -40 * (1 - u))
        return p
    A['spawn'] = (spawn, 1.0, False)

    def punch(t):
        # a quick jab of the punch claw: contact 0.4 s
        p = Pose()
        p.rot('arm_r', track(t, [(0, 0), (0.25, 15, 'out'), (0.4, -85, 'in'), (0.7, -70), (1.0, 0, 'io')]))
        p.rot('fore_r', track(t, [(0, 0), (0.25, -60), (0.4, 0, 'in'), (1.0, 0)]))
        p.rot('chest', 0, track(t, [(0, 0), (0.25, 15), (0.4, -20, 'in'), (1.0, 0)]), 0)
        return p
    A['attack_punch'] = (punch, 1.0, False, 0.4)

    def last_train(t):
        # swings the red lamp overhead to flag the line through: the train comes at 0.7 s
        p = Pose()
        u = track(t, [(0, 0), (0.5, 1, 'out'), (1.5, 1), (1.9, 0, 'io')])
        p.rot('arm_l', -165 * u, 0, -10 * u).rot('lamp', 40 * S(t, 0.5) * u)
        p.rot('arm_r', 20 * u).rot('head', -12 * u)
        return p
    A['attack_last_train'] = (last_train, 1.9, False, 0.7)

    def phase(t):
        # the clock face spins wildly, its head jerks: time breaks at 0.75 s
        p = Pose()
        p.rot('hand_m', 0, 0, -1440 * ease_in(t / 1.5)).rot('hand_h', 0, 0, -720 * ease_in(t / 1.5))
        p.rot('head', 0, 0, 25 * S(t, 0.15) * min(1, t / 0.75))
        p.rot('chest', track(t, [(0, 0), (0.75, -15, 'in'), (1.5, 0, 'io')]))
        p.rot('arm_l', 0, 0, track(t, [(0, 0), (0.75, -60, 'in'), (1.5, 0)])).rot('arm_r', 0, 0, track(t, [(0, 0), (0.75, 60, 'in'), (1.5, 0)]))
        return p
    A['phase'] = (phase, 1.5, False, 0.75)

    def rush(t):
        # phase two: leans into a blur of a dash and rakes with the claw at the end: contact 0.3 s
        p = Pose()
        p.rot('chest', track(t, [(0, 0), (0.15, 30, 'out'), (0.3, 20), (0.7, 0, 'io')]))
        p.rot('arm_r', track(t, [(0, 0), (0.15, 40), (0.3, -100, 'in'), (0.7, 0, 'io')]))
        p.rot('leg_l', track(t, [(0, 0), (0.15, -40), (0.3, 20), (0.7, 0)])).rot('leg_r', track(t, [(0, 0), (0.15, 30), (0.3, -20), (0.7, 0)]))
        return p
    A['attack_rush'] = (rush, 0.7, False, 0.3)

    def death(t):
        p = Pose()
        u = track(t, [(0, 0), (1.0, 1, 'in2')])
        p.rot('body', 0, 0, -80 * u).pos('body', 0, -18 * u, 0).rot('head', 0, 0, -30 * u)
        p.rot('hand_m', 0, 0, -90 * u)
        return p
    A['death'] = (death, 1.0, False)
    return m, shade, A


def ease_in(x):
    x = clamp(x)
    return x * x


# ====================================================================================================== Veil Keeper
ROBE_VK = ramp_of('#08070a', '#121016', '#1e1a24', '#2b2534')
VEIL = ramp_of('#0c0a10', '#18141e', '#261f2e', '#352b40')
EYE_VK = (255, 230, 150, 240)


def veil_keeper():
    m = Model('veil_keeper', 128, 128)
    m.bone('body', 'root', (0, 20, 0))
    m.box('body', (-7, 0, -6), (14, 12, 12), 'robe')
    m.box('body', (-6, 12, -5), (12, 10, 10), 'robe')
    L = {}
    for k, (x, z, ry) in enumerate(((-5, -6.5, 20), (-1, -7, -10), (3, -6.8, 15), (6, -4, 60), (-6.5, -3, -60), (0, 6.5, 180))):
        sd = 1 if x > 0 else -1
        sbox(m, 1, 'hh', L, 'body', (x - 1, 0, z - 1.5), (2, 1.5, 3), 'hand', tag='hemhand', rot=(0, ry, 0), pivot=(x, 0, z))  # small hands crawling
    m.bone('chest', 'body', (0, 22, 0))
    m.box('chest', (-5, 22, -4), (10, 11, 8), 'robe')
    m.bone('head', 'chest', (0, 33, 0))
    m.box('head', (-4, 33, -4), (8, 9, 8), 'robe', tag='hood')
    m.box('head', (-3, 34, -4.4), (6, 6, 1), 'robe', tag='hoodface')
    for sd, s in ((1, 'l'), (-1, 'r')):
        # both arms held up, gripping the curtain rod overhead
        m.bone('arm_' + s, 'chest', (sd * 5.5, 32, 0), rot=(-148, 0, -sd * 12))
        sbox(m, sd, 'au', L, 'arm_' + s, (mx(sd, 4.5, 2.5), 21, -1.25), (2.5, 11, 2.5), 'robe')
        sbox(m, sd, 'ah', L, 'arm_' + s, (mx(sd, 4.25, 3), 18, -1.5), (3, 3, 3), 'hand')
    m.bone('rod', 'chest', (0, 45.5, -8))
    m.box('rod', (-12, 45, -8.75), (24, 1.5, 1.5), 'rod')
    for sd in (1, -1):
        sbox(m, sd, 'fin', L, 'rod', (mx(sd, 12, 2), 44.5, -9.25), (2, 2.5, 2.5), 'brass')
    for k, x in enumerate((-11, -3.75, 3.5)):
        b = f'veil{k}'
        m.bone(b, 'rod', (x + 3.75, 45, -8))
        sbox(m, 1, f'vl{k % 2}', L, b, (x, 3, -8.5), (7.5, 42, 1), 'veil', tag='veil')
        sbox(m, 1, f'vh{k % 2}', L, b, (x, 2, -9), (7.5, 1, 2), 'brass', tag='hem')     # weighted hem

    def feat(c):
        if c.cube.tag == 'veil':
            # a heavy funeral curtain sewn with eyes: almond eyes in staggered rows, gold thread, all watching
            if c.face in ('front', 'back'):
                u = (c.x + 40) % 7.5
                row = int((c.y - 3) // 7)
                cy = (c.y - 3) % 7
                ox = 3.75 + (1.5 if row % 2 else -1.5)
                dx, dy = u - ox, cy - 3.5
                if abs(dy) < 1.4 - abs(dx) * 0.4 and abs(dx) < 2.6:
                    if abs(dx) < 0.6 and abs(dy) < 0.9:
                        return H('#0a0505'), None                                   # slit pupil
                    return H('#f0d890'), EYE_VK
                if abs(abs(dy) - (1.6 - abs(dx) * 0.4)) < 0.35 and abs(dx) < 2.8:
                    return H('#6a5420'), (220, 180, 90, 90)                         # gold-thread lids
                fold = abs(math.sin((c.x + 40) * 0.85)) < 0.25
                return ramp(VEIL, 0.45 + (0.3 if fold else 0) - (c.y < 10) * 0.2, c.i, c.j, .3), None
            return ramp(VEIL, 0.3, c.i, c.j), None
        if c.cube.tag == 'hoodface':
            if c.face == 'front' and 36.5 < c.y < 37.4 and abs(c.x) < 2:
                return H('#fff0c0'), (255, 235, 170, 255)                           # one slit of light in the hood
            return H('#020203'), None
        if c.mat == 'hand':
            return ramp(ramp_of('#3a2e2a', '#6e5a52', '#a68c80'), lit(c), c.i, c.j), None
        if c.mat == 'rod':
            return ramp(ramp_of('#1a120a', '#3a2814', '#5a4024'), lit(c), c.i, c.j), None
        if c.mat == 'robe' and c.side and vein(c, 171, 0.025, 3) and vnoise(c.x / 5, c.y / 5, c.z / 5, 172) > 0.6:
            return H('#e8c070'), (255, 210, 120, 120)
        return None
    shade = basic({'robe': (ROBE_VK, 173, 0.18), 'brass': (BRASS, 174, 0.15), '_': (ROBE_VK, 17, 0.2)}, feat)

    A = {}
    VEILS = ['veil0', 'veil1', 'veil2']

    def sway(p, t, L, amp):
        for k, v in enumerate(VEILS):
            p.rot(v, amp * S(t, L, k * 0.2), 0, amp * 0.4 * S(t, L * 2, k * 0.3))

    def idle(t):
        p = Pose()
        sway(p, t, 4.0, 4)
        p.rot('rod', 0, 0, 2 * S(t, 8.0)).pos('body', 0, 0.4 * S(t, 4.0), 0)
        return p
    A['idle'] = (idle, 8.0, True)

    def walk(t):
        p = Pose()
        sway(p, t, 2.0, 10)
        for k, v in enumerate(VEILS):
            p.rot(v, 12)
        p.pos('body', 0, 0.6 * abs(S(t, 2.0)), 0)
        return p
    A['walk'] = (walk, 4.0, True)
    A['run'] = (lambda t: walk(t * 2), 2.0, True)

    def spawn(t):
        p = Pose()
        u = track(t, [(0, 0), (0.9, 1, 'out')])
        for v in VEILS:
            p.scl(v, 1, 0.1 + 0.9 * u, 1)                                           # the curtain unrolls
        p.pos('body', 0, -10 * (1 - u), 0)
        return p
    A['spawn'] = (spawn, 1.0, False)

    def drape(t):
        # heaves the curtain forward and up over the prey: the veil falls at 0.6 s
        p = Pose()
        u = track(t, [(0, 0), (0.35, -0.4, 'out'), (0.6, 1, 'in'), (1.2, 1), (1.6, 0, 'io')])
        for v in VEILS:
            p.rot(v, -80 * max(0, u) + 20 * max(0, -u))
        p.rot('rod', -20 * max(0, u)).rot('chest', 12 * max(0, u))
        return p
    A['attack_drape'] = (drape, 1.6, False, 0.6)

    def unveil(t):
        # swings the rod sideways so the weighted hem lashes round: contact 0.45 s
        p = Pose()
        p.rot('rod', 0, track(t, [(0, 0), (0.3, 35, 'out'), (0.45, -60, 'in'), (1.0, 0, 'io')]), 0)
        for k, v in enumerate(VEILS):
            p.rot(v, 0, 0, track(t, [(0, 0), (0.3, -20), (0.45, 45, 'in'), (0.7, 30), (1.0, 0)]))
        p.rot('chest', 0, track(t, [(0, 0), (0.3, 20), (0.45, -25, 'in'), (1.0, 0)]), 0)
        return p
    A['attack_unveil'] = (unveil, 1.0, False, 0.45)

    def phase(t):
        # the curtain splits open down the middle: what it kept hidden looks out; burst at 0.75 s
        p = Pose()
        u = track(t, [(0, 0), (0.75, 1, 'in'), (1.5, 1)])
        p.rot('veil0', 0, -50 * u, -15 * u).rot('veil2', 0, 50 * u, 15 * u).rot('veil1', -20 * u)
        p.rot('head', -15 * u).scl('head', 1 + 0.1 * u, 1 + 0.1 * u, 1 + 0.1 * u)
        return p
    A['phase'] = (phase, 1.5, False, 0.75)

    def gaze(t):
        # phase two: the panels sweep open in turn so every eye faces the prey: contact 0.5 s
        p = Pose()
        u = track(t, [(0, 0), (0.5, 1, 'out'), (1.2, 1), (1.5, 0, 'io')])
        p.rot('veil0', 0, -35 * u, 0).rot('veil2', 0, 35 * u, 0).rot('veil1', -35 * u)
        p.rot('rod', -10 * u)
        return p
    A['attack_gaze'] = (gaze, 1.5, False, 0.5)

    def death(t):
        p = Pose()
        u = track(t, [(0, 0), (1.0, 1, 'in2')])
        p.pos('rod', 0, -30 * u, 0).rot('rod', 0, 0, 25 * u)
        p.scl('body', 1, 1 - 0.6 * u, 1)
        for v in VEILS:
            p.rot(v, 40 * u)
        return p
    A['death'] = (death, 1.0, False)
    return m, shade, A


# ====================================================================================================== Wanderer of Ruin
ROBE_WR = ramp_of('#100e0c', '#221e19', '#38312a', '#4e463c')
STONE_WR = ramp_of('#1c1b1a', '#3a3836', '#5c5955', '#86827c', '#aaa59e')
RUIN_WOOD = ramp_of('#120c08', '#2a1c12', '#44301e', '#5e452c')
CRACK_G = (255, 120, 50, 230)


def wanderer_of_ruin():
    m = Model('wanderer_of_ruin', 128, 128)
    m.bone('body', 'root', (0, 18, 0))
    m.box('body', (-5, 8, -4), (10, 10, 8), 'robe')
    m.bone('chest', 'body', (0, 18, 2), rot=(38, 0, 0))
    m.box('chest', (-6, 18, -4), (12, 12, 9), 'robe')
    m.box('chest', (-6.5, 26, -4.5), (13, 3, 10), 'rope', tag='strap')         # the pack straps over its shoulders
    m.bone('head', 'chest', (0, 30, -2), rot=(-38, 0, 0))
    m.box('head', (-3.5, 27, -8), (7, 8, 6), 'mask', tag='mask')
    m.box('head', (-6.5, 34, -9), (13, 1, 12), 'straw', tag='brim')            # a wide pilgrim hat
    m.box('head', (-3.5, 35, -6), (7, 3, 7), 'straw')
    L = {}
    for sd, s in ((1, 'l'), (-1, 'r')):
        m.bone('arm_' + s, 'chest', (sd * 6.5, 28, -1), rot=(-30, 0, -sd * 8))
        sbox(m, sd, 'au', L, 'arm_' + s, (mx(sd, 5.5, 3), 18, -2.5), (3, 10, 3), 'robe')
        m.bone('fore_' + s, 'arm_' + s, (sd * 7, 18.5, -1), rot=(-30, 0, 0))
        sbox(m, sd, 'af', L, 'fore_' + s, (mx(sd, 5.75, 2.5), 9, -2.25), (2.5, 10, 2.5), 'wrap')
        sbox(m, sd, 'ah', L, 'fore_' + s, (mx(sd, 5.5, 3), 6, -2.5), (3, 3, 3), 'wrap')
        m.bone('leg_' + s, 'body', (sd * 2.5, 9, 0))
        sbox(m, sd, 'lu', L, 'leg_' + s, (mx(sd, 1, 3), 4, -1.5), (3, 6, 3), 'robe')
        m.bone('shin_' + s, 'leg_' + s, (sd * 2.5, 4.5, 0))
        sbox(m, sd, 'ls', L, 'shin_' + s, (mx(sd, 1.25, 2.5), 1, -1.25), (2.5, 4, 2.5), 'wrap')
        sbox(m, sd, 'lf', L, 'shin_' + s, (mx(sd, 1, 3), 0, -3.5), (3, 1.5, 5), 'straw')
    # the staff in the right hand, rings at its head
    m.bone('staff', 'fore_r', (-7, 7.5, -1))
    m.box('staff', (-7.5, -12, -1.5), (1, 46, 1), 'staffwood')
    for k, y in enumerate((30, 32.5)):
        m.box('staff', (-9, y, -2), (4, 1, 2), 'ring', rot=(0, 0, 0), pivot=(-7, y, -1))
    m.box('staff', (-8, 33, -2), (2, 2, 2), 'ring')
    # the ruin on its back: two broken walls, a slumped roof, beams, a door with light inside, rubble
    m.bone('ruin', 'chest', (0, 26, 6))
    m.box('ruin', (-8, 20, 5), (16, 14, 2), 'plaster', tag='wallback')
    m.box('ruin', (-8, 20, 7), (2, 12, 9), 'plaster', tag='wallside')
    m.box('ruin', (6, 20, 7), (2, 9, 7), 'plaster', tag='wallside')
    m.box('ruin', (-7, 18.5, 6), (14, 2, 11), 'ruinwood')                        # floor boards
    m.box('ruin', (-9, 33, 4), (12, 2, 14), 'roof', rot=(0, 0, 22), pivot=(-9, 33, 11))
    m.box('ruin', (2, 30, 5), (9, 2, 12), 'roof', rot=(0, 0, -35), pivot=(2, 32, 11))
    for k, (x, y, z, rx, ry) in enumerate(((-5, 34, 10, 20, 30), (4, 31, 13, -30, -20), (0, 26, 15, 70, 10))):
        m.box('ruin', (x - 0.5, y, z - 6), (1, 1, 12), 'ruinwood', rot=(rx, ry, 0), pivot=(x, y, z))
    m.box('ruin', (-3, 21, 4.6), (4, 7, 1), 'door', tag='door')
    for k, (x, z) in enumerate(((-4, 12), (2, 9), (5, 14))):
        m.box('ruin', (x - 1, 20.5, z - 1), (2, 2, 2), 'plaster', tag='rubble')

    def feat(c):
        if c.cube.tag == 'mask':
            if c.face == 'front':
                # a blank stone mask cracked across, fire showing through the cracks; two narrow eye cuts
                if 31 < c.y < 32 and 0.7 < abs(c.x) < 2.4:
                    return H('#1a0602'), (255, 160, 70, 255)
                crk = abs(c.x - 0.8 * (c.y - 30) + 1) < 0.35 and c.y < 34 or (abs(c.y - 29.3 - 0.4 * c.x) < 0.3 and c.x > -0.5)
                if crk:
                    return H('#ff9a3a'), CRACK_G
            return ramp(STONE_WR, lit(c) + 0.2 + mottle(c, 181, 1.5, 0.1), c.i, c.j, .3), None
        if c.mat == 'straw':
            return ramp(ramp_of('#3a2c14', '#6a5226', '#94773e', '#b89a5a'), lit(c) + (0.15 if (c.i + 2 * c.j) % 3 == 0 else 0), c.i, c.j), None
        if c.mat == 'plaster':
            # cracked plaster over lath, burnt black at the edges, cracks glowing like coals
            if vein(c, 182, 0.03, 2.2) and vnoise(c.x / 4, c.y / 4, c.z / 4, 183) > 0.5:
                return H('#ff8a30'), CRACK_G
            burn = clamp(1.2 - abs(vnoise(c.x / 3, c.y / 3, c.z / 3, 184) - 0.5) * 4)
            return mix(ramp(ramp_of('#4a463e', '#7a7468', '#a49c8c', '#c6bfae'), lit(c) + mottle(c, 185, 1.6, 0.15), c.i, c.j, .3), H('#141210'), burn * 0.6), None
        if c.mat == 'roof':
            if c.face == 'top' and c.i % 2 == 0:
                return ramp(ramp_of('#0c0c0e', '#1c1c20'), 0.5, c.i, c.j), None
            return ramp(ramp_of('#141418', '#26262c', '#3a3a42'), lit(c), c.i, c.j), None
        if c.mat == 'door':
            if c.face == 'back':
                return H('#ffcf7a'), (255, 190, 100, 230)                           # warm light inside the ruin: someone's home
            return ramp(RUIN_WOOD, lit(c), c.i, c.j), None
        if c.mat == 'ring':
            return ramp(ramp_of('#3a2a0a', '#8a6a1a', '#d8b040'), lit(c) + 0.2, c.i, c.j), (255, 200, 80, 90)
        if c.mat == 'rope':
            return ramp(ramp_of('#2b2216', '#55432a', '#7a6640'), (c.i + c.j) % 2 * 0.5 + 0.2, c.i, c.j), None
        return None
    shade = basic({'robe': (ROBE_WR, 186, 0.2), 'wrap': (ramp_of('#2a241c', '#4a4032', '#6e604a', '#8e7e62'), 187, 0.2),
                   'staffwood': (RUIN_WOOD, 188, 0.15), 'ruinwood': (RUIN_WOOD, 189, 0.2), '_': (ROBE_WR, 18, 0.2)}, feat)

    A = {}

    def idle(t):
        p = Pose()
        br = S(t, 4.0)
        p.rot('chest', 2 * br).pos('chest', 0, 0.5 * br, 0)
        p.rot('ruin', 2 * S(t, 4.0, 0.15), 0, 2 * S(t, 8.0))
        p.rot('head', -1.5 * br, 4 * S(t, 8.0, 0.3), 0)
        return p
    A['idle'] = (idle, 8.0, True)

    def walk(t):
        # a heavy plod: the staff plants with the right foot, the ruin sways a beat behind
        p = biped_walk(Pose(), t, 0.45, 26, 34, 8, 1.2, sway=4)
        p.rot('fore_r', 0).rot('staff', -10 * S(t, 0.45))
        p.rot('ruin', 3 * S(t, 0.45, 0.15), 0, 4 * S(t, 0.9, 0.3))
        return p
    A['walk'] = (walk, 0.9, True)

    def run(t):
        p = biped_walk(Pose(), t, 0.4, 36, 45, 20, 2.0, sway=6)
        p.rot('chest', 10).rot('ruin', 6 * S(t, 0.4, 0.2), 0, 6 * S(t, 0.8, 0.35))
        return p
    A['run'] = (run, 0.8, True)

    def spawn(t):
        p = Pose()
        u = track(t, [(0, 0), (0.9, 1, 'out')])
        p.pos('body', 0, -10 * (1 - u), 0).rot('chest', 30 * (1 - u))
        p.rot('leg_l', -60 * (1 - u)).rot('shin_l', 90 * (1 - u)).rot('leg_r', -60 * (1 - u)).rot('shin_r', 90 * (1 - u))
        return p
    A['spawn'] = (spawn, 1.0, False)

    def staff(t):
        # a sweeping blow with the ringed staff: contact 0.45 s
        p = Pose()
        p.rot('arm_r', track(t, [(0, 0), (0.3, -60, 'out'), (0.45, -20, 'in'), (1.0, 0, 'io')]),
              track(t, [(0, 0), (0.3, 50, 'out'), (0.45, -40, 'in'), (1.0, 0, 'io')]), 0)
        p.rot('staff', track(t, [(0, 0), (0.3, -40), (0.45, -80, 'in'), (1.0, 0)]))
        p.rot('chest', 0, track(t, [(0, 0), (0.3, 20), (0.45, -20, 'in'), (1.0, 0)]), 0)
        return p
    A['attack_staff'] = (staff, 1.0, False, 0.45)

    def collapse(t):
        # lifts the staff high and drives it into the ground: rubble falls from nowhere at 0.6 s
        p = Pose()
        p.rot('arm_r', track(t, [(0, 0), (0.4, -150, 'out'), (0.6, -40, 'in'), (1.0, -35), (1.4, 0, 'io')]))
        p.rot('staff', track(t, [(0, 0), (0.4, 20), (0.6, 0, 'in'), (1.4, 0)]))
        p.rot('chest', track(t, [(0, 0), (0.4, -14), (0.6, 10, 'in'), (1.4, 0)]))
        p.pos('body', 0, track(t, [(0, 0), (0.4, 1), (0.6, -2, 'in'), (1.4, 0)]), 0)
        p.rot('ruin', track(t, [(0, 0), (0.6, 6, 'in'), (0.8, -4), (1.4, 0)]))
        return p
    A['attack_collapse'] = (collapse, 1.4, False, 0.6)

    def phase(t):
        # straightens up under the load for the first time, the ruin's cracks flaring: burst at 0.8 s
        p = Pose()
        u = track(t, [(0, 0), (0.6, -0.2, 'out'), (0.8, 1, 'in'), (1.6, 1)])
        p.rot('chest', -30 * max(0, u) + 6 * max(0, -u)).rot('head', 25 * max(0, u))
        p.rot('ruin', -10 * max(0, u) + 4 * S(t, 0.15) * decay(t, 0.8, 4))
        p.rot('arm_l', 0, 0, -50 * max(0, u)).rot('arm_r', 0, 0, 30 * max(0, u))
        return p
    A['phase'] = (phase, 1.6, False, 0.8)

    def topple(t):
        # phase two: leaps and comes down with its whole weight and the ruin: contact on landing 0.8 s
        p = Pose()
        y = track(t, [(0, 0), (0.3, -3, 'out'), (0.55, 18, 'out'), (0.8, 0, 'in2'), (0.9, -3), (1.4, 0, 'io')])
        p.pos('body', 0, y, 0)
        p.rot('chest', track(t, [(0, 0), (0.3, 20), (0.55, -10), (0.8, 30, 'in'), (1.4, 0, 'io')]))
        for s in ('l', 'r'):
            p.rot('leg_' + s, track(t, [(0, 0), (0.3, -40), (0.55, 10), (0.8, -30), (1.4, 0)])).rot('shin_' + s, track(t, [(0, 0), (0.3, 60), (0.55, 0), (0.8, 50), (1.4, 0)]))
        p.rot('ruin', track(t, [(0, 0), (0.55, -10), (0.8, 12, 'in'), (1.4, 0)]))
        return p
    A['attack_topple'] = (topple, 1.4, False, 0.8)

    def death(t):
        p = Pose()
        u = track(t, [(0, 0), (1.0, 1, 'in2')])
        p.pos('body', 0, -10 * u, 0).rot('chest', 30 * u).rot('ruin', 25 * u, 0, 20 * u)
        p.rot('leg_l', -50 * u).rot('shin_l', 90 * u).rot('leg_r', -40 * u).rot('shin_r', 80 * u)
        return p
    A['death'] = (death, 1.0, False)
    return m, shade, A


CURSES = {'grave_bloom': grave_bloom, 'night_parade_herald': night_parade_herald, 'shibuya_conductor': shibuya_conductor,
          'veil_keeper': veil_keeper, 'wanderer_of_ruin': wanderer_of_ruin}
