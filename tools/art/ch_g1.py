"""Grade 1 curses (large budget: 128x128 sheet, at most 120 cubes). Original designs drawn from each name.

prism_serpent   a long flying serpent in overlapping armoured scales that throw prismatic light along their seams
tunnel_maw      a tunnel mouth that walks: tiled arch, rings of teeth going down into the dark, rails for a tongue
hanging_shrine  a wayside shrine hanging from ropes that go up into nothing, one huge eye behind its doors, noose limbs
crowd_of_hands  a heaving mound that is all arms, every size, faces pressing out through the skin between them
kiln_father     a towering brick kiln on legs, furnace door for a belly, chimney head, clay-caked hands
orchard_widow   a veiled tree-widow in a dress of bark, branch arms hung with fruit that have faces
"""
import colorsys, math
from ch_kit import (Model, Pose, track, S, C, decay, H, ramp_of, ramp, surface, lit, mottle, vein, glow, mix, vnoise,
                    hash3, CLEAR, mx, biped_walk, clamp, sbox)
from ch_g2 import basic


def hsv(h, s, v, a=255):
    r_, g_, b_ = colorsys.hsv_to_rgb(h % 1.0, s, v)
    return (int(r_ * 255), int(g_ * 255), int(b_ * 255), a)


# ====================================================================================================== Prism Serpent
NSEG = 9
SEG_W = [9, 9, 8, 8, 7, 6, 5, 4, 3]
SEG_L = 7


def prism_serpent():
    m = Model('prism_serpent', 128, 128)
    m.bone('body', 'root', (0, 18, -20))
    m.bone('head', 'body', (0, 18, -20))
    m.box('head', (-5, 14, -32), (10, 9, 12), 'scale', tag='skull')
    m.box('head', (-4, 14.5, -38), (8, 5, 6), 'scale', tag='snout')
    m.box('head', (-5.5, 21, -31), (11, 2, 8), 'crest')                          # armoured brow
    m.bone('jaw', 'head', (0, 15, -22))
    m.box('jaw', (-4, 11, -37), (8, 3, 15), 'belly', tag='jaw')
    L = {}
    for sd, s in ((1, 'l'), (-1, 'r')):
        m.bone('horn_' + s, 'head', (sd * 3.5, 22, -24), rot=(-30, sd * 15, 0))
        sbox(m, sd, 'hn', L, 'horn_' + s, (mx(sd, 2.5, 2), 22, -24), (2, 2, 10), 'horn')
        sbox(m, sd, 'ht', L, 'horn_' + s, (mx(sd, 2.75, 1.5), 22.25, -14), (1.5, 1.5, 6), 'horn')
        m.bone('barbel_' + s, 'head', (sd * 4, 15, -36), rot=(20, 0, sd * 20))
        sbox(m, sd, 'bb', L, 'barbel_' + s, (mx(sd, 3.5, 1), 6, -36.5), (1, 9, 1), 'barbel')
    prev = 'head'
    z = -20
    for k in range(NSEG):
        w = SEG_W[k]
        b = f'seg{k}'
        m.bone(b, prev, (0, 18, z))
        y0 = 18 - w / 2
        m.box(b, (-w / 2, y0, z), (w, w, SEG_L + 1), 'scale', tag='seg')
        if w >= 5:
            m.box(b, (-0.5, y0 + w, z + 1), (1, 3 if w > 6 else 2, 5), 'fin')                # dorsal blade
            for sd in (1, -1):
                m.box(b, (mx(sd, w / 2 - 0.5, 1.5), y0 + 1, z + 1), (1.5, w - 2, 5), 'plate',   # side armour
                      rot=(0, 0, sd * -10), pivot=(sd * w / 2, y0 + w / 2, z + 3))
        prev = b
        z += SEG_L
    m.bone('tail', prev, (0, 18, z))
    m.box('tail', (-0.5, 13, z), (1, 10, 8), 'fin', tag='tailfin')

    def feat(c):
        hue = 0.55 + c.z * 0.006 + c.y * 0.004
        if c.mat == 'scale':
            if c.cube.tag in ('skull', 'snout') and c.face in ('front', 'left', 'right'):
                # eyes: a slanted bright slit each side of the skull, right under the brow
                if c.face != 'front' and 18 < c.y < 20.5 and -30 < c.z < -26 and (c.z + 30) * 0.5 + 18 < c.y + 0.6:
                    return H('#fff8e0'), (255, 245, 210, 255)
                if c.cube.tag == 'snout' and c.face == 'front' and 16.5 < c.y < 17.6 and abs(c.x) > 1.6:
                    return H('#20151a'), None                                   # nostrils
            # overlapping scales: rows of scallops; each scale's lower lip catches prismatic light
            row = (c.y if c.face in ('front', 'back', 'left', 'right') else c.x) * 0.7
            col = c.z if c.face != 'front' else c.x
            sc = ((col + (math.floor(row) % 2) * 1.5) % 3) / 3
            lip = (row % 1) > 0.8 and 0.25 < sc < 0.75
            v = lit(c) + mottle(c, 81, 2.2, 0.12) - 0.25
            if lip and c.face != 'bottom' and hash3(int(col * 2), int(row), int(c.z), 5) > 0.35:
                return hsv(hue, 0.45, 0.45 + 0.2 * (c.face == 'top')), (*hsv(hue, 0.6, 1.0)[:3], 55)
            base = mix(H('#07080d'), H('#2c3042'), clamp(v))
            return mix(base, hsv(hue, 0.4, 0.45), 0.18), None
        if c.mat == 'plate':
            edge = c.j == 0 or c.i == 0
            if edge:
                return hsv(hue + 0.08, 0.5, 0.75), (*hsv(hue + 0.08, 0.7, 1.0)[:3], 140)
            return mix(H('#0b0c12'), hsv(hue, 0.4, 0.45), 0.25 + 0.2 * lit(c)), None
        if c.mat == 'fin' or c.mat == 'crest':
            # translucent prism blades: bands of the spectrum along the blade, glowing at the edge
            t = (c.y - c.cube.origin[1]) / max(1, c.cube.size[1])
            hh = hue + t * 0.25
            edge = t > 0.75 or c.i == 0
            return hsv(hh, 0.45, 0.25 + 0.35 * t), ((*hsv(hh, 0.7, 1.0)[:3], 170) if edge else (*hsv(hh, 0.6, 0.8)[:3], 40))
        if c.mat == 'belly':
            if c.cube.tag == 'jaw' and c.face in ('top', 'left', 'right') and (c.face == 'top' or c.y > 13.2) and c.z < -24:
                tooth = int(c.z * 1.0) % 2 == 0 if c.face != 'top' else (abs(c.x) > 3 and int(c.z) % 2 == 0)
                if tooth:
                    return H('#f2efe6'), (255, 255, 240, 80)
                if c.face == 'top':
                    return H('#3a0f1a'), (255, 90, 150, 90)
            band = int(c.z) % 2 == 0
            return ramp(ramp_of('#4a4258', '#7a7090', '#a79cbc', '#cfc6dd'), lit(c) + (0.15 if band else -0.05), c.i, c.j, .3), None
        if c.mat == 'horn':
            t = (c.z - c.cube.origin[2]) / c.cube.size[2]
            return ramp(ramp_of('#1a1822', '#4c465c', '#8a83a0', '#d6d0ea'), 0.2 + 0.7 * t, c.i, c.j), ((220, 210, 255, 120) if t > 0.7 else None)
        if c.mat == 'barbel':
            return hsv(hue + 0.3 * (c.y - 6) / 9, 0.5, 0.7), (*hsv(hue, 0.8, 1)[:3], 140)
        return None
    shade = basic({'_': (ramp_of('#0c0d14', '#3a3f55'), 1, 0.1)}, feat)

    A = {}

    def wave(p, t, L, amp_y, amp_p, phase_step=0.11, head_k=0.5):
        p.rot('head', amp_p * head_k * S(t, L, 0.25), amp_y * head_k * S(t, L), 0)
        for k in range(NSEG):
            p.rot(f'seg{k}', amp_p * S(t, L, 0.25 - (k + 1) * phase_step), amp_y * S(t, L, -(k + 1) * phase_step), 0)
        p.rot('tail', 0, amp_y * 1.4 * S(t, L, -(NSEG + 1) * phase_step), 0)

    def idle(t):
        p = Pose()
        wave(p, t, 3.0, 14, 6)
        p.pos('body', 0, 2 * S(t, 3.0, 0.2), 0)
        p.rot('jaw', 4 + 4 * max(0, S(t, 1.5)))
        p.rot('barbel_l', 10 * S(t, 1.5)).rot('barbel_r', 10 * S(t, 1.5, 0.3))
        return p
    A['idle'] = (idle, 3.0, True)

    def fly(t):
        p = Pose()
        wave(p, t, 1.5, 20, 5)
        p.rot('body', -4).rot('barbel_l', 35).rot('barbel_r', 35)
        return p
    A['walk'] = (fly, 1.5, True)
    A['run'] = (lambda t: fly(t * 2), 0.75, True)

    def spawn(t):
        p = Pose()
        u = track(t, [(0, 0), (0.9, 1, 'out')])
        for k in range(NSEG):
            p.rot(f'seg{k}', 0, 40 * (1 - u), 0)                                 # uncoils from a knot
        p.pos('body', 0, -12 * (1 - u), 0)
        p.rot('head', -40 * (1 - u))
        return p
    A['spawn'] = (spawn, 1.0, False)

    def ram(t):
        # coils back into a tight S (antic), then the body snaps straight behind the head: contact 0.55 s
        p = Pose()
        coil = track(t, [(0, 0), (0.4, 1, 'out'), (0.55, 0, 'in'), (1.2, 0)])
        for k in range(NSEG):
            p.rot(f'seg{k}', 0, coil * (38 if k % 2 == 0 else -38), 0)
        p.pos('body', 0, 0, track(t, [(0, 0), (0.4, 10, 'out'), (0.55, -14, 'in'), (0.8, -10), (1.2, 0, 'io')]))
        p.rot('head', track(t, [(0, 0), (0.4, -20), (0.55, 12, 'in'), (1.2, 0)]))
        p.rot('jaw', track(t, [(0, 0), (0.4, 40), (0.55, 25), (0.7, 0, 'in'), (1.2, 0)]))
        p.rot('horn_l', track(t, [(0, 0), (0.55, -15, 'in'), (1.2, 0)])).rot('horn_r', track(t, [(0, 0), (0.55, -15, 'in'), (1.2, 0)]))
        return p
    A['attack_ram'] = (ram, 1.2, False, 0.55)

    def shards(t):
        # rears into an arch; the side plates flare and loose shards on 0.5 s
        p = Pose()
        u = track(t, [(0, 0), (0.35, 1, 'out'), (0.5, 1.2, 'in'), (1.1, 0, 'io')])
        p.rot('head', -30 * u).rot('seg0', -20 * u).rot('seg1', -10 * u).rot('seg2', 10 * u).rot('seg3', 15 * u)
        p.rot('jaw', 35 * u)
        return p
    A['attack_shards'] = (shards, 1.1, False, 0.5)

    def death(t):
        p = Pose()
        u = track(t, [(0, 0), (1.0, 1, 'in2')])
        p.pos('body', 0, -14 * u, 0).rot('body', 0, 0, 70 * u)
        for k in range(NSEG):
            p.rot(f'seg{k}', 0, 30 * u, 0)
        p.rot('jaw', 40 * u)
        return p
    A['death'] = (death, 1.0, False)
    return m, shade, A


# ====================================================================================================== Tunnel Maw
TILE = ramp_of('#28302a', '#4a564b', '#7c8a78', '#aab4a2', '#cfd6c6')
GRIME = H('#1d1f15')
FLESH_TM = ramp_of('#1c0e10', '#3a1a1e', '#5c2a2e', '#83434a')


def tunnel_maw():
    m = Model('tunnel_maw', 128, 128)
    m.bone('body', 'root', (0, 6, 0))
    m.bone('arch', 'body', (0, 22, -8))
    L = {}
    for sd in (1, -1):
        sbox(m, sd, 'wall', L, 'arch', (mx(sd, 10, 5), 6, -12), (5, 24, 10), 'tile', tag='wall')
        sbox(m, sd, 'corner', L, 'arch', (mx(sd, 6, 6), 28, -12), (6, 6, 10), 'tile', rot=(0, 0, sd * -45), pivot=(sd * 9, 31, -7))
    m.box('arch', (-8, 32, -12), (16, 6, 10), 'tile', tag='crown')
    m.box('arch', (-11, 5, -12.5), (22, 2, 11), 'tile', tag='sill')
    m.bone('jaw', 'body', (0, 7, -3))
    m.box('jaw', (-10, 5, -12), (20, 2, 12), 'flesh')                            # floor of the mouth
    for sd in (1, -1):
        sbox(m, sd, 'rail', L, 'jaw', (mx(sd, 2.5, 1), 7, -14), (1, 1, 14), 'rail')     # rails running down its throat
    for k in range(4):
        m.box('jaw', (-4.5, 6.6, -12 + k * 3.2), (9, 0.6, 1), 'sleeper')
    # rings of teeth going back into the dark
    for ring, (hw, top, z) in enumerate(((8, 30, -9), (6, 26, -4))):
        b = f'ring{ring}'
        m.bone(b, 'body', (0, 18, z))
        m.box(b, (-hw, top - 3, z), (hw * 2, 3, 2), 'teeth', tag='top')
        for sd in (1, -1):
            sbox(m, sd, f'rt{ring}', L, b, (mx(sd, hw - 3, 3), 8, z), (3, top - 11, 2), 'teeth', tag='side')
    m.box('body', (-7, 7, 2), (14, 21, 1), 'throat', tag='throat')
    # hump of the body behind the arch, signal lamps for eyes on the crown
    m.box('body', (-11, 7, -2), (22, 22, 16), 'tile', tag='hump')
    m.box('body', (-8, 26, 0), (16, 8, 12), 'tile', tag='hump')
    for sd, s in ((1, 'l'), (-1, 'r')):
        m.bone('lamp_' + s, 'arch', (sd * 5, 38, -8))
        sbox(m, sd, 'lp', L, 'lamp_' + s, (mx(sd, 3.5, 3), 38, -10), (3, 4, 3), 'lamp', tag=s)
        sbox(m, sd, 'lh', L, 'lamp_' + s, (mx(sd, 3, 4), 42, -10.5), (4, 1, 4), 'iron')
    for k, (x, z) in enumerate(((-9, -9), (9, -9), (-11, 3), (11, 3), (-9, 12), (9, 12))):
        b = f'leg{k}'
        sd = 1 if x > 0 else -1
        m.bone(b, 'body', (x, 8, z))
        sbox(m, sd, f'lg{k // 2}', L, b, (x - 2, 0, z - 2), (4, 8, 4), 'flesh')
        sbox(m, sd, f'lc{k // 2}', L, b, (x - 2.5, 0, z - 3.5), (5, 2, 2), 'teeth', tag='claw')

    def feat(c):
        if c.mat == 'tile':
            if c.cube.tag == 'hump' and c.face in ('back', 'top', 'left', 'right') and vnoise(c.x / 4, c.y / 4, c.z / 4, 91) > 0.6:
                return ramp(FLESH_TM, lit(c), c.i, c.j, .3), None               # flesh showing where tiles fell away
            # subway tiles: 2x1 bricks with dark grout and grime gathering low; a stripe band at mid height
            u = c.x if c.face in ('front', 'back', 'top', 'bottom') else c.z
            row = math.floor(c.y if c.side else c.z)
            grout = (c.y % 1 < 0.01) or ((u + (row % 2)) % 2 < 0.5)
            if c.side and 20 <= c.y < 21:
                return H('#6b1c1c'), None
            if grout:
                return GRIME, None
            dirt = clamp((12 - c.y) / 10) * 0.5 + max(0, vnoise(c.x / 3, c.y / 3, c.z / 3, 92) - 0.55)
            return mix(ramp(TILE, lit(c) + mottle(c, 93, 2, 0.1), c.i, c.j, .3), GRIME, dirt), None
        if c.mat == 'teeth':
            if c.cube.tag == 'claw':
                return ramp(ramp_of('#3b3428', '#8c8068', '#d9cfb6'), lit(c), c.i, c.j), None
            # long yellowed fangs: alternate long and short, gaps dark
            u = c.x if c.cube.tag == 'top' else c.y
            tooth = (math.floor(u) % 2 == 0)
            if not tooth and c.face in ('back', 'front'):
                return H('#120708'), None
            return ramp(ramp_of('#5a503c', '#a39878', '#e6dcc0', '#fbf6e6'), lit(c) + 0.15, c.i, c.j), ((255, 240, 210, 60) if c.face == 'back' else None)
        if c.mat == 'throat':
            d = math.hypot(c.x / 7, (c.y - 17) / 10)
            return mix(H('#3a0710'), H('#050203'), clamp(d)), ((230, 40, 50, int(220 * (1 - clamp(d)))) if d < 0.8 else None)
        if c.mat == 'rail':
            return ramp(ramp_of('#2b2d31', '#62666d', '#b9bdc4'), lit(c) + 0.2, c.i, c.j), ((200, 210, 255, 60) if c.face == 'top' else None)
        if c.mat == 'sleeper':
            return ramp(ramp_of('#1e140c', '#3b2a1b'), lit(c), c.i, c.j), None
        if c.mat == 'lamp':
            red = c.cube.tag == 'l'
            if c.face == 'front' and 1 <= c.i <= 1 and 39 < c.y < 41.5 or (c.face == 'front' and 0.5 < (c.y - 38) < 3.5):
                return (H('#ffb0a0') if red else H('#b8ffc6')), ((255, 60, 50, 255) if red else (60, 255, 110, 255))
            return ramp(ramp_of('#0d0e10', '#25272b'), lit(c), c.i, c.j), None
        return None
    shade = basic({'flesh': (FLESH_TM, 94, 0.25), 'iron': (ramp_of('#0d0e10', '#25272b', '#3e4146'), 95, 0.2), '_': (TILE, 9, 0.2)}, feat)

    A = {}
    LEGS = [f'leg{k}' for k in range(6)]

    def idle(t):
        p = Pose()
        br = S(t, 3.6)
        p.scl('arch', 1 + 0.03 * br, 1 + 0.02 * br, 1).rot('jaw', 3 + 3 * br)
        p.scl('ring0', 1 + 0.05 * S(t, 1.8), 1, 1).scl('ring1', 1 + 0.05 * S(t, 1.8, 0.3), 1, 1)
        p.rot('lamp_l', 0, 0, 4 * S(t, 7.2)).rot('lamp_r', 0, 0, -4 * S(t, 7.2, 0.2))
        return p
    A['idle'] = (idle, 7.2, True)

    def walk(t):
        p = Pose()
        L = 0.45
        for k, b in enumerate(LEGS):
            ph = (0.5 if (k % 2) else 0) + (k // 2) * 0.15
            p.rot(b, -28 * S(t, L, ph)).pos(b, 0, 1.5 * max(0, C(t, L, ph)), 0)
        p.pos('body', 0, 0.8 * abs(S(t, L)), 0).rot('body', 0, 0, 2 * S(t, L))
        return p
    A['walk'] = (walk, 0.45, True)
    A['run'] = (lambda t: walk(t * 1.8), 0.25, True)

    def spawn(t):
        p = Pose()
        u = track(t, [(0, 0), (0.85, 1, 'out')])
        p.pos('body', 0, -30 * (1 - u), 0)
        return p
    A['spawn'] = (spawn, 1.0, False)

    def inhale(t):
        # the arch stretches wide, the tooth rings open outward, jaw drops: suction from 0.3 s
        p = Pose()
        u = track(t, [(0, 0), (0.3, 1, 'out'), (2.7, 1), (3.0, 0, 'io')])
        p.scl('arch', 1 + 0.18 * u, 1 + 0.12 * u, 1).rot('jaw', 14 * u)
        p.scl('ring0', 1 + 0.25 * u + 0.04 * S(t, 0.3) * u, 1 + 0.1 * u, 1).scl('ring1', 1 + 0.2 * u + 0.04 * S(t, 0.3, 0.5) * u, 1 + 0.1 * u, 1)
        p.rot('body', -6 * u)
        return p
    A['inhale'] = (inhale, 3.0, False, 0.3)

    def swallow(t):
        p = Pose()
        p.rot('jaw', track(t, [(0, 14), (0.25, 22), (0.35, -4, 'in'), (0.8, 0, 'io')]))
        p.scl('arch', track(t, [(0, 1.2), (0.25, 1.25), (0.35, 0.85, 'in'), (0.8, 1, 'io')]), 1, 1)
        p.scl('ring0', track(t, [(0, 1.2), (0.35, 0.5, 'in'), (0.8, 1)]), 1, 1)
        p.pos('body', 0, track(t, [(0, 0), (0.35, -2, 'in'), (0.8, 0)]), 0)
        return p
    A['swallow'] = (swallow, 0.8, False, 0.35)

    def burrow(t):
        p = Pose()
        u = track(t, [(0, 0), (0.2, -0.1, 'out'), (1.0, 1, 'in2')])
        p.pos('body', 0, -44 * u, 0).rot('body', 20 * u)
        return p
    A['burrow'] = (burrow, 1.0, False, 1.0)

    def emerge(t):
        p = Pose()
        u = track(t, [(0, 0), (0.4, 1.1, 'out'), (0.8, 1, 'io')])
        p.pos('body', 0, -44 * (1 - u), 0).rot('body', -25 * (1 - u)).rot('jaw', 20 * (1 - abs(u - 1) * 4) if u > 0.75 else 0)
        return p
    A['emerge'] = (emerge, 0.8, False, 0.4)

    def death(t):
        p = Pose()
        u = track(t, [(0, 0), (1.0, 1, 'in2')])
        p.pos('body', 0, -8 * u, 0).rot('arch', 25 * u).rot('jaw', 20 * u)
        for b in LEGS:
            p.rot(b, 0, 0, 30 * u)
        return p
    A['death'] = (death, 1.0, False)
    return m, shade, A


# ====================================================================================================== Hanging Shrine
WOOD_HS = ramp_of('#1a0f0b', '#341e15', '#55311f', '#7a4a2c')
ROOF = ramp_of('#0f0f12', '#1f2026', '#33353d', '#4d505a')
ROPE = ramp_of('#3b2f1c', '#6d5a36', '#a38c5c', '#d0bb86')
PAPER = H('#efe9da')
EYE_G = (255, 210, 120, 255)


def hanging_shrine():
    m = Model('hanging_shrine', 128, 128)
    m.bone('body', 'root', (0, 60, 0))                                             # it swings from this point high above
    m.bone('shrine', 'body', (0, 60, 0))
    m.box('shrine', (-7, 20, -6), (14, 12, 12), 'wood', tag='box')
    m.box('shrine', (-8, 18, -7), (16, 2, 14), 'wood', tag='floor')
    L = {}
    for sd in (1, -1):
        sbox(m, sd, 'roof', L, 'shrine', (mx(sd, -1, 11), 35, -8.5), (11, 2, 17), 'roof', rot=(0, 0, sd * 30), pivot=(0, 37, 0))
        sbox(m, sd, 'post', L, 'shrine', (mx(sd, 5.5, 2), 20, -7.5), (2, 12, 2), 'wood', tag='post')
    m.box('shrine', (-1.5, 36, -9), (3, 2, 18), 'wood', tag='ridge')
    m.box('shrine', (-7, 31, -8), (14, 2, 2), 'wood', tag='lintel')
    m.box('shrine', (-8, 29, -8.5), (16, 1.5, 1.5), 'rope', tag='shimenawa')
    for k, x in enumerate((-6.5, -5, 5, 6.5)):
        m.box('shrine', (x - 0.75, 23, -8.6), (1.5, 6, 1), 'paper', tag='shide', rot=(0, 0, 6 if k % 2 else -6), pivot=(x, 29, -8))
    m.bone('eye', 'shrine', (0, 26, -6))
    m.box('eye', (-4.5, 20.5, -7.4), (9, 9, 1), 'eye', tag='eyeball')
    m.bone('pupil', 'eye', (0, 25.5, -6.6))
    m.box('pupil', (-1.5, 23.5, -8.0), (3, 4, 1), 'pupil')
    for k, x in enumerate((-4, 0, 4)):                                             # ropes going up into nothing
        m.box('shrine', (x - 0.5, 38, -0.5 + (k - 1) * 2), (1, 24, 1), 'rope', tag='up')
    m.bone('bell', 'shrine', (0, 18, 0))
    m.box('bell', (-0.5, 15, -0.5), (1, 3, 1), 'rope')
    m.box('bell', (-2.5, 10, -2.5), (5, 5, 5), 'bell')
    for k, (x, z) in enumerate(((-5, -4), (5, -4), (-5, 4), (5, 4))):
        sd = 1 if x > 0 else -1
        a, b = f'rope{k}a', f'rope{k}b'
        m.bone(a, 'shrine', (x, 18, z), rot=(10 if z < 0 else -10, 0, sd * -8))
        sbox(m, sd, 'ra', L, a, (x - 0.75, 9, z - 0.75), (1.5, 9, 1.5), 'rope')
        m.bone(b, a, (x, 9, z), rot=(8, 0, 0))
        sbox(m, sd, 'rb', L, b, (x - 0.75, 1, z - 0.75), (1.5, 8, 1.5), 'rope')
        sbox(m, sd, 'rn', L, b, (x - 2, -3, z - 0.5), (4, 4, 1), 'rope', tag='noose')

    def feat(c):
        if c.cube.tag == 'eyeball':
            if c.face != 'front':
                return H('#2a0a0a'), None
            d = math.hypot(c.x / 4.5, (c.y - 25) / 4.5)
            if d > 1:
                return H('#160806'), None
            if d > 0.85:
                return H('#5a1a1a'), (180, 40, 30, 120)                       # bloodshot rim
            vein_ = abs(math.sin(math.atan2(c.y - 25, c.x) * 5)) < 0.15 and d > 0.5
            return (H('#e09080') if vein_ else H('#f3e6cf')), ((255, 200, 160, 120) if not vein_ else (255, 80, 60, 140))
        if c.mat == 'pupil':
            if c.face == 'front':
                if abs(c.x) < 0.6 and 23.8 < c.y < 27.2:
                    return H('#050303'), None
                return H('#ffbe3a'), EYE_G                                     # amber iris around a slit
            return H('#3a1a08'), None
        if c.mat == 'roof':
            if c.face == 'top' and c.j % 2 == 0:
                return ramp(ROOF, 0.2, c.i, c.j), None                          # tile ridges
            if c.face in ('front', 'back') and vnoise(c.x, c.y, c.z, 101) > 0.7:
                return H('#3a5a3a'), None
            return ramp(ROOF, lit(c) + mottle(c, 102, 2, 0.15), c.i, c.j, .3), None
        if c.mat == 'rope':
            tw = (c.i + c.j + (c.y * 1.5 if c.side else 0)) % 3 < 1
            v = (0.35 if tw else 0.65) + (0.1 if c.face == 'top' else 0)
            if c.cube.tag == 'noose' and c.face in ('front', 'back') and 1 <= c.i <= 2 and 1 <= c.j <= 2:
                return CLEAR, None                                              # the loop of the noose
            return ramp(ROPE, v, c.i, c.j), None
        if c.mat == 'paper':
            # zigzag paper streamers with an ink seal that glows faintly
            if c.face in ('front', 'back') and (c.i + c.j) % 4 == 0:
                return H('#9a1414'), (255, 80, 60, 150)
            return PAPER if c.side else H('#cfc8b6'), None
        if c.mat == 'bell':
            v = lit(c) + 0.1 * math.sin(c.y * 2)
            return ramp(ramp_of('#1c1308', '#4a3416', '#8a6a2a', '#c9a24a'), v, c.i, c.j), ((255, 200, 90, 80) if c.face == 'bottom' else None)
        if c.mat == 'wood' and c.cube.tag == 'box' and c.face in ('left', 'right', 'back'):
            # carved panel with a talisman pasted on each side
            if 23 < c.y < 29 and abs((c.z if c.face != 'back' else c.x)) < 1.5:
                return (PAPER if abs((c.z if c.face != 'back' else c.x)) > 0.6 or int(c.y) % 2 else H('#9a1414')), \
                    ((255, 90, 70, 140) if int(c.y) % 2 == 0 else None)
        return None
    shade = basic({'wood': (WOOD_HS, 103, 0.25), '_': (WOOD_HS, 10, 0.2)}, feat)

    A = {}
    ROPES = [(f'rope{k}a', f'rope{k}b') for k in range(4)]

    def idle(t):
        p = Pose()
        p.rot('shrine', 3 * S(t, 4.0, 0.25), 0, 4 * S(t, 4.0))                    # pendulum from the hanging point
        for k, (a, b) in enumerate(ROPES):
            p.rot(a, 6 * S(t, 2.0, k * 0.25), 0, 5 * S(t, 4.0, k * 0.2)).rot(b, 10 * S(t, 2.0, k * 0.25 + 0.15))
        p.rot('bell', 6 * S(t, 4.0, 0.1), 0, 8 * S(t, 4.0, 0.35))
        p.pos('pupil', 1.2 * S(t, 8.0), 0.6 * S(t, 5.3), 0)                       # the eye roams
        return p
    A['idle'] = (idle, 8.0, True)

    def fly(t):
        p = idle(t)
        p.rot('shrine', 10)
        for a, b in ROPES:
            p.rot(a, 20).rot(b, 15)
        return p
    A['walk'] = (fly, 8.0, True)
    A['run'] = (lambda t: fly(t * 2), 4.0, True)

    def spawn(t):
        p = Pose()
        u = track(t, [(0, 0), (0.6, 1.05, 'in2'), (1.0, 1, 'io')])
        p.pos('body', 0, 40 * (1 - u), 0)
        return p
    A['spawn'] = (spawn, 1.0, False)

    def noose(t):
        # one rope limb whips out at the prey and cinches: contact 0.5 s
        p = Pose()
        p.rot('rope0a', track(t, [(0, 0), (0.3, 50, 'out'), (0.5, -95, 'in'), (0.9, -90), (1.3, 0, 'io')]))
        p.rot('rope0b', track(t, [(0, 0), (0.3, 40), (0.5, -10, 'in'), (0.9, 20), (1.3, 0)]))
        p.rot('shrine', track(t, [(0, 0), (0.3, -8), (0.5, 12, 'in'), (1.3, 0)]))
        p.pos('pupil', 0, track(t, [(0, 0), (0.5, -1.2), (1.3, 0)]), 0)
        return p
    A['attack_noose'] = (noose, 1.3, False, 0.5)

    def toll(t):
        # the bell swings once, the shrine jerks down on its ropes and the toll rings out: contact 0.55 s
        p = Pose()
        p.rot('bell', track(t, [(0, 0), (0.35, -60, 'out'), (0.55, 70, 'in'), (0.9, -30), (1.4, 0, 'io')]))
        p.pos('shrine', 0, track(t, [(0, 0), (0.35, 3, 'out'), (0.55, -6, 'in'), (0.8, -4), (1.4, 0, 'io')]), 0)
        return p
    A['toll'] = (toll, 1.4, False, 0.55)

    def death(t):
        # the ropes give: the shrine drops and tips, limbs flailing
        p = Pose()
        u = track(t, [(0, 0), (1.0, 1, 'in2')])
        p.pos('shrine', 0, -20 * u, 0).rot('shrine', 0, 0, 40 * u)
        for a, b in ROPES:
            p.rot(a, 0, 0, 40 * u).rot(b, 30 * u)
        return p
    A['death'] = (death, 1.0, False)
    return m, shade, A


# ====================================================================================================== Crowd of Hands
FLESH_CH = ramp_of('#2c1b1a', '#523330', '#7c5149', '#a6776a', '#cfa392')
NAIL = ramp_of('#5f5148', '#b2a597', '#ece2d6')
ARMS_TOP = [(-6, 20, -4, 1.0, -30, -35), (5, 21, -5, 1.2, -45, 30), (-3, 22, 4, 0.8, 30, -20), (6, 19, 3, 0.9, 25, 40),
            (-8, 14, -7, 0.6, -60, -50), (8, 15, -6, 0.6, -55, 55), (0, 23, 0, 0.7, -10, 5), (-8, 16, 6, 0.6, 50, -45)]
LEGS_CH = [(-9, -6), (9, -6), (-9, 7), (9, 7)]


def crowd_of_hands():
    m = Model('crowd_of_hands', 128, 128)
    m.bone('body', 'root', (0, 10, 0))
    m.box('body', (-9, 6, -8), (18, 13, 16), 'flesh', tag='mound')
    m.box('body', (-7, 17, -6), (14, 6, 12), 'flesh', tag='mound')
    m.box('body', (-4, 21, -3), (8, 3, 7), 'flesh', tag='mound')
    for k, (x, y, z, sx, sy, sz) in enumerate(((-9.5, 10, -3, 2, 5, 3), (8, 11, 2, 2, 4, 3), (-2, 13, -8.5, 3, 3, 1), (3, 9, -8.5, 2, 4, 1), (-6, 15, 6.5, 3, 3, 2))):
        m.box('body', (x, y, z), (sx, sy, sz), 'hand', tag='bud')                 # small hands budding from the skin
    L = {}

    def arm(name, parent, base, scale, rx, rz, sd, key):
        x, y, z = base
        a, f, h = name + '_a', name + '_f', name + '_h'
        s = scale
        m.bone(a, parent, (x, y, z), rot=(rx, 0, rz))
        sbox(m, sd, key + 'a', L, a, (x - 1.5 * s, y, z - 1.5 * s), (round(3 * s), round(9 * s), round(3 * s)), 'flesh')
        m.bone(f, a, (x, y + 9 * s, z), rot=(-25, 0, 0))
        sbox(m, sd, key + 'f', L, f, (x - 1.25 * s, y + 9 * s, z - 1.25 * s), (round(2.5 * s), round(9 * s), round(2.5 * s)), 'flesh')
        m.bone(h, f, (x, y + 18 * s, z))
        sbox(m, sd, key + 'h', L, h, (x - 2 * s, y + 18 * s, z - 1 * s), (round(4 * s), round(3 * s), round(2 * s)), 'hand', tag='palm')
        for k in range(3):
            sbox(m, sd, key + f'g{k}', L, h, (x - 2 * s + k * 1.5 * s, y + 21 * s, z - 0.5 * s), (1, round(3 * s), 1), 'hand', tag='finger')
    for k, (x, y, z, s, rx, rz) in enumerate(ARMS_TOP):
        arm(f'top{k}', 'body', (x, y, z), s, rx, rz, 1 if k % 2 == 0 else -1, f't{k}')
    for k, (x, z) in enumerate(LEGS_CH):
        sd = 1 if x > 0 else -1
        a, h = f'leg{k}', f'leg{k}_h'
        m.bone(a, 'body', (x, 12, z), rot=(0, 0, sd * -35))
        sbox(m, sd, 'lga' + str(k // 2), L, a, (x - 2, 3, z - 2), (4, 10, 4), 'flesh')
        m.bone(h, a, (x, 3, z))
        sbox(m, sd, 'lgh' + str(k // 2), L, h, (x - 2.5, 0, z - 3), (5, 3, 6), 'hand', tag='foot')

    def feat(c):
        if c.cube.tag == 'mound' and c.face != 'bottom':
            # faces pressing out from inside the skin: shallow sockets and gaping mouths in a few patches
            for (fx, fy, fz) in ((-3.5, 12, -8), (4.5, 14, -8), (9, 12, 0), (-9, 13, 2), (0, 13, 8), (-3, 20, -6)):
                d = math.hypot(c.x - fx, c.y - fy) if c.face in ('front', 'back') else math.hypot(c.z - fz, c.y - fy)
                if (c.face in ('front', 'back') and abs(c.z - fz) < 1.5) or (c.face in ('left', 'right') and abs(c.x - fx) < 1.5):
                    if d < 4.2:
                        ex = (c.x - fx) if c.face in ('front', 'back') else (c.z - fz)
                        dy = c.y - fy
                        if 0.8 < dy < 2.2 and 0.8 < abs(ex) < 2.6:
                            pup = abs(abs(ex) - 1.7) < 0.5 and 1.2 < dy < 1.9
                            return (H('#ffd2b0'), (255, 170, 120, 230)) if pup else (H('#0c0505'), None)
                        if -2.6 < dy < -0.4 and abs(ex) < 1.3 + 0.2 * dy:
                            return H('#120404'), None
                        return ramp(FLESH_CH, lit(c) + 0.2 - d * 0.06, c.i, c.j), None
        if c.mat == 'hand':
            tip = c.cube.tag == 'finger' and (c.y - c.cube.origin[1]) > c.cube.size[1] - 1.2
            if tip or (c.cube.tag in ('foot', 'bud') and c.face == 'front' and c.j < 2):
                return ramp(NAIL, lit(c), c.i, c.j), None
            if c.side and c.cube.tag in ('palm', 'foot') and c.face in ('front', 'back') and c.i % 2 == 1:
                return ramp(FLESH_CH, lit(c) - 0.3, c.i, c.j), None             # knuckle creases
        return None
    shade = basic({'flesh': (FLESH_CH, 111, 0.25), 'hand': (FLESH_CH, 112, 0.2), '_': (FLESH_CH, 11, 0.2)}, feat,
                  (('mound',), 113, H('#ff9a6a'), (255, 120, 80, 150)))

    A = {}
    TOPS = [f'top{k}' for k in range(len(ARMS_TOP))]

    def grasp(p, t, L, amp):
        for k, a in enumerate(TOPS):
            o = max(0, S(t, L, k * 0.23))
            p.rot(a + '_a', 10 * S(t, L * 2, k * 0.31)).rot(a + '_f', -amp * o).rot(a + '_h', 30 * o)

    def idle(t):
        p = Pose()
        grasp(p, t, 2.0, 20)
        p.scl('body', 1 + 0.03 * S(t, 2.0), 1 - 0.02 * S(t, 2.0), 1 + 0.03 * S(t, 2.0))
        return p
    A['idle'] = (idle, 4.0, True)

    def walk(t):
        p = Pose()
        L = 0.35
        for k in range(4):
            ph = 0.5 * ((k + k // 2) % 2)
            p.rot(f'leg{k}', -30 * S(t, L, ph), 0, 0).rot(f'leg{k}_h', 30 * max(0, S(t, L, ph + 0.25)))
        grasp(p, t, 0.7, 30)
        p.pos('body', 0, 1.2 * abs(S(t, L)), 0).rot('body', 0, 0, 3 * S(t, L))
        return p
    A['walk'] = (walk, 0.7, True)
    A['run'] = (lambda t: walk(t * 1.6), 0.4375, True)

    def spawn(t):
        p = Pose()
        u = track(t, [(0, 0), (0.85, 1, 'out')])
        p.pos('body', 0, -22 * (1 - u), 0)
        for a in TOPS:
            p.rot(a + '_a', -60 * (1 - u)).rot(a + '_f', -50 * (1 - u))
        return p
    A['spawn'] = (spawn, 1.0, False)

    def slam(t):
        # every top arm rises then slams down into the ground ahead: contact 0.5 s (hands erupt along the ground)
        p = Pose()
        u = track(t, [(0, 0), (0.35, -1, 'out'), (0.5, 1, 'in'), (0.9, 1), (1.3, 0, 'io')])
        for k, a in enumerate(TOPS):
            p.rot(a + '_a', -70 * u - 10 * k * max(0, u), 0, 0).rot(a + '_f', -30 * max(0, u)).rot(a + '_h', 40 * max(0, -u))
        p.rot('body', 12 * max(0, u))
        return p
    A['attack_grasp'] = (slam, 1.3, False, 0.5)

    def leap(t):
        # gathers on its leg-hands, launches, lands as one mass: contact on landing at 0.75 s
        p = Pose()
        y = track(t, [(0, 0), (0.3, -4, 'out'), (0.5, 22, 'out'), (0.75, 0, 'in2'), (0.85, -3), (1.2, 0, 'io')])
        p.pos('body', 0, y, 0)
        sp = track(t, [(0, 0), (0.3, 1), (0.5, -1), (0.75, 1, 'in'), (1.2, 0)])
        for k in range(4):
            p.rot(f'leg{k}', 0, 0, (1 if LEGS_CH[k][0] > 0 else -1) * -20 * sp)
        for a in TOPS:
            p.rot(a + '_a', -40 * max(0, -sp))
        return p
    A['attack_leap'] = (leap, 1.2, False, 0.75)

    def throw(t):
        # two arms catch the prey and hurl it overhead: contact 0.6 s
        p = Pose()
        for a in TOPS[:2]:
            p.rot(a + '_a', track(t, [(0, 0), (0.3, -80, 'out'), (0.6, 60, 'in'), (1.2, 0, 'io')]))
            p.rot(a + '_h', track(t, [(0, 0), (0.3, -40), (0.45, 40), (1.2, 0)]))
        p.rot('body', track(t, [(0, 0), (0.3, 15), (0.6, -20, 'in'), (1.2, 0)]))
        return p
    A['attack_throw'] = (throw, 1.2, False, 0.6)

    def death(t):
        p = Pose()
        u = track(t, [(0, 0), (1.0, 1, 'in2')])
        p.pos('body', 0, -6 * u, 0).scl('body', 1 + 0.2 * u, 1 - 0.4 * u, 1 + 0.2 * u)
        for a in TOPS:
            p.rot(a + '_a', 70 * u)
        return p
    A['death'] = (death, 1.0, False)
    return m, shade, A


# ====================================================================================================== Kiln Father
BRICK = ramp_of('#1f0d08', '#3f1a10', '#652b19', '#8a3f25', '#ad5a36')
CLAY = ramp_of('#3a2a1e', '#5e4430', '#876348', '#ad8762', '#cfae86')
SOOT = ramp_of('#08080a', '#141417', '#222227')
FIRE = [H('#3a0800'), H('#8a2000'), H('#e05a10'), H('#ffb040'), H('#fff0b0')]


def kiln_father():
    m = Model('kiln_father', 128, 128)
    m.bone('body', 'root', (0, 18, 0))
    m.box('body', (-6, 15, -5), (12, 5, 10), 'brick')                            # hips
    m.bone('chest', 'body', (0, 20, 0), rot=(6, 0, 0))
    m.box('chest', (-8, 20, -7), (16, 16, 14), 'brick', tag='kiln')              # kiln belly
    m.box('chest', (-7, 36, -6), (14, 4, 12), 'brick', tag='dome')               # domed shoulders
    m.box('chest', (-5, 40, -4.5), (10, 2, 9), 'brick', tag='dome')
    m.box('chest', (-4, 22, -7.6), (8, 10, 1), 'fire', tag='mouth')              # the glowing furnace mouth
    m.bone('door', 'chest', (-4, 27, -8))
    m.box('door', (-4, 22.5, -8.6), (8, 9, 1), 'iron', tag='door')
    L = {}
    for sd in (1, -1):
        sbox(m, sd, 'pipe', L, 'chest', (mx(sd, 3, 2), 36, 5), (2, 14, 2), 'iron', tag='pipe')     # flue pipes on its back
        sbox(m, sd, 'cap', L, 'chest', (mx(sd, 2.5, 3), 50, 4.5), (3, 1, 3), 'iron')
    m.bone('head', 'chest', (0, 42, 0))
    m.box('head', (-3, 42, -3), (6, 9, 6), 'brick', tag='chimney')
    m.box('head', (-4, 51, -4), (8, 2, 8), 'soot')
    for sd, s in ((1, 'l'), (-1, 'r')):
        m.bone('arm_' + s, 'chest', (sd * 9, 35, 0), rot=(0, 0, -sd * 10))
        sbox(m, sd, 'au', L, 'arm_' + s, (mx(sd, 8, 5), 24, -2.5), (5, 12, 5), 'brick')
        m.bone('fore_' + s, 'arm_' + s, (sd * 10.5, 24.5, 0), rot=(-15, 0, 0))
        sbox(m, sd, 'af', L, 'fore_' + s, (mx(sd, 8.25, 4.5), 14, -2.25), (4.5, 11, 4.5), 'clay')
        sbox(m, sd, 'ah', L, 'fore_' + s, (mx(sd, 7.5, 6), 8, -3), (6, 6, 6), 'clay', tag='hand')
        sbox(m, sd, 'ad', L, 'fore_' + s, (mx(sd, 8.5, 1), 5, -2), (1, 3, 1), 'clay', tag='drip')
        m.bone('leg_' + s, 'body', (sd * 3.5, 16, 0))
        sbox(m, sd, 'lu', L, 'leg_' + s, (mx(sd, 1, 5.5), 8, -2.75), (5.5, 9, 5.5), 'brick')
        m.bone('shin_' + s, 'leg_' + s, (sd * 3.75, 8.5, 0))
        sbox(m, sd, 'ls', L, 'shin_' + s, (mx(sd, 1.25, 5), 2, -2.5), (5, 7, 5), 'brick')
        sbox(m, sd, 'lf', L, 'shin_' + s, (mx(sd, 0.75, 6), 0, -4.5), (6, 3, 8), 'clay', tag='foot')

    def feat(c):
        if c.mat == 'brick':
            if c.cube.tag == 'chimney' and c.face == 'front' and 46 < c.y < 48 and 0.4 < abs(c.x) < 2.2:
                return FIRE[4], (255, 200, 90, 255)                              # ember eyes in the chimney
            if c.cube.tag == 'chimney' and c.face == 'front' and 44 < c.y < 45 and abs(c.x) < 1.6:
                return FIRE[2], (255, 120, 30, 200)                              # a glowing crack of a mouth
            # running-bond bricks; heat cracks glow near the furnace and the joints
            u = c.x if c.face in ('front', 'back', 'top', 'bottom') else c.z
            row = math.floor((c.y if c.side else c.z) / 1.5)
            mortar = (c.y if c.side else c.z) % 1.5 < 0.5 or (u + 3 * (row % 2) + 20) % 4 < 0.6
            hot = c.cube.tag == 'kiln' and vein(c, 121, 0.03, 2.5) and vnoise(c.x / 4, c.y / 4, c.z / 4, 122) > 0.45
            if hot:
                return FIRE[3], (255, 140, 40, 220)
            if mortar:
                return ramp(SOOT, 0.6, c.i, c.j), None
            soot = clamp((c.y - 36) / 10) * 0.6 if c.cube.tag in ('dome', 'chimney') else 0
            return mix(ramp(BRICK, lit(c) + mottle(c, 123, 2, 0.22), c.i, c.j, .35), SOOT[0], soot), None
        if c.mat == 'fire':
            d = math.hypot(c.x / 4, (c.y - 25) / 5)
            col = FIRE[min(4, max(0, int(4.5 - d * 3.5 + vnoise(c.x, c.y * 0.5, 0, 124) * 1.2)))]
            return col, (col[0], col[1], col[2], 255)
        if c.mat == 'iron':
            if c.cube.tag == 'door' and c.face == 'front' and c.j % 3 == 1 and 1 <= c.i <= 6:
                return FIRE[3], (255, 150, 50, 230)                              # light through the door's vents
            return ramp(ramp_of('#0b0b0d', '#1d1d22', '#34343b', '#55555e'), lit(c) + mottle(c, 125, 1.5, 0.1), c.i, c.j), None
        if c.mat == 'clay':
            # wet clay slip running down, hand-smoothed, with finger-drag streaks
            st = strokes_y(c)
            return ramp(CLAY, lit(c) + (st - 0.5) * 0.5, c.i, c.j, .35), None
        return None
    shade = basic({'soot': (SOOT, 126, 0.2), '_': (BRICK, 12, 0.2)}, feat)

    A = {}

    def idle(t):
        p = Pose()
        br = S(t, 3.0)
        p.rot('chest', 2 * br).pos('chest', 0, 0.4 * br, 0)
        p.rot('arm_l', -4 * br).rot('arm_r', -4 * br).rot('door', 0, -3 * max(0, S(t, 1.5)), 0)
        p.rot('head', 0, 6 * S(t, 6.0), 0)
        return p
    A['idle'] = (idle, 6.0, True)

    def walk(t):
        p = biped_walk(Pose(), t, 0.6, 20, 26, 14, 1.6, sway=4)
        p.rot('chest', 0, 0, 3 * S(t, 0.6))
        return p
    A['walk'] = (walk, 0.6, True)

    def run(t):
        p = biped_walk(Pose(), t, 0.55, 30, 40, 26, 2.4, sway=6)
        p.rot('chest', 14)
        return p
    A['run'] = (run, 0.55, True)

    def spawn(t):
        p = Pose()
        u = track(t, [(0, 0), (0.9, 1, 'out')])
        p.pos('body', 0, -14 * (1 - u), 0).rot('chest', 35 * (1 - u))
        p.rot('leg_l', -70 * (1 - u)).rot('shin_l', 90 * (1 - u)).rot('leg_r', -40 * (1 - u)).rot('shin_r', 80 * (1 - u))
        return p
    A['spawn'] = (spawn, 1.0, False)

    def throw(t):
        # scoops clay from its own belly and lobs it overarm: release (contact) at 0.55 s
        p = Pose()
        p.rot('arm_r', track(t, [(0, 0), (0.2, -40), (0.4, 170, 'out'), (0.55, -60, 'in'), (0.8, -40), (1.2, 0, 'io')]))
        p.rot('fore_r', track(t, [(0, 0), (0.2, -40), (0.4, -50), (0.55, 0, 'in'), (1.2, 0)]))
        p.rot('chest', track(t, [(0, 0), (0.4, -12, 'out'), (0.55, 16, 'in'), (1.2, 0)]), track(t, [(0, 0), (0.4, -25), (0.55, 20, 'in'), (1.2, 0)]))
        p.rot('arm_l', track(t, [(0, 0), (0.4, -30), (0.55, 20), (1.2, 0)]))
        return p
    A['attack_throw'] = (throw, 1.2, False, 0.55)

    def breath(t):
        # braces, the furnace door swings open and heat pours out: contact 0.5 s, held to 1.5 s
        p = Pose()
        u = track(t, [(0, 0), (0.4, 1, 'out'), (1.5, 1), (1.9, 0, 'io')])
        p.rot('door', 0, -110 * u, 0)
        p.rot('chest', -10 * u).rot('head', -15 * u)
        p.rot('arm_l', 0, 0, -40 * u).rot('arm_r', 0, 0, 40 * u)
        p.rot('leg_l', -15 * u).rot('shin_l', 20 * u).rot('leg_r', 10 * u)
        return p
    A['attack_breath'] = (breath, 1.9, False, 0.5)

    def slam(t):
        # both clay fists raised overhead and brought down: contact 0.6 s
        p = Pose()
        for s in ('l', 'r'):
            p.rot('arm_' + s, track(t, [(0, 0), (0.4, 175, 'out'), (0.6, -20, 'in'), (0.9, -15), (1.3, 0, 'io')]))
            p.rot('fore_' + s, track(t, [(0, 0), (0.4, -30), (0.6, 0, 'in'), (1.3, 0)]))
        p.rot('chest', track(t, [(0, 0), (0.4, -14, 'out'), (0.6, 28, 'in'), (0.9, 24), (1.3, 0, 'io')]))
        p.pos('body', 0, track(t, [(0, 0), (0.4, 1), (0.6, -3, 'in'), (1.3, 0)]), 0)
        return p
    A['attack_slam'] = (slam, 1.3, False, 0.6)

    def death(t):
        p = Pose()
        u = track(t, [(0, 0), (1.0, 1, 'in2')])
        p.pos('body', 0, -10 * u, 0).rot('chest', 25 * u).rot('head', 30 * u, 0, 20 * u)
        p.rot('leg_l', -50 * u).rot('shin_l', 90 * u).rot('leg_r', -45 * u).rot('shin_r', 85 * u)
        p.rot('door', 0, -60 * u, 0).rot('arm_l', -30 * u).rot('arm_r', -20 * u)
        return p
    A['death'] = (death, 1.0, False)
    return m, shade, A


def strokes_y(c):
    return vnoise(c.x * 0.9, c.y / 4, c.z * 0.9, 127) * 0.7 + vnoise(c.x * 2, c.y / 2, c.z * 2, 128) * 0.3


# ====================================================================================================== Orchard Widow
BARK = ramp_of('#120c08', '#24180f', '#3a2819', '#523a25', '#6e5235')
LACE = H('#c9c2d6')
FRUIT = ramp_of('#2b0c12', '#5a1a22', '#8a2f33', '#b5523f')
SAP_G = (255, 190, 90, 240)
FRUITS = [(-6.5, 10, -1.5, 'fore_r'), (-3.2, 14, 1, 'fore_r'), (6.5, 11, 0, 'fore_l'), (3.2, 15, -1.5, 'fore_l'), (-4.5, 46, 1.5, 'head'), (4.5, 47, 0.5, 'head')]


def orchard_widow():
    m = Model('orchard_widow', 128, 128)
    m.bone('body', 'root', (0, 20, 0))
    L = {}
    for k, (x, z, rx, rz) in enumerate(((-4, -4, -20, 30), (4, -4, -20, -30), (-4, 4, 20, 25), (4, 4, 20, -25))):
        b = f'root{k}'
        m.bone(b, 'body', (x * 0.5, 6, z * 0.5), rot=(rx, 0, rz))
        sbox(m, 1 if x > 0 else -1, f'rt{k // 2}', L, b, (x * 0.5 - 1.5, -2, z * 0.5 - 1.5), (3, 9, 3), 'bark', tag='root')
    m.box('body', (-6, 4, -5), (12, 8, 10), 'bark', tag='hem')                   # flared hem of bark
    m.box('body', (-5, 11, -4), (10, 11, 8), 'bark', tag='dress')
    m.bone('chest', 'body', (0, 22, 0), rot=(4, 0, 0))
    m.box('chest', (-4, 22, -3), (8, 11, 6), 'bark', tag='bodice')
    m.box('chest', (-5, 31, -3.5), (10, 3, 7), 'bark')                           # shoulders
    m.bone('head', 'chest', (0, 34, 0))
    m.box('head', (-3, 34, -3), (6, 8, 6), 'knot', tag='face')
    m.box('head', (-4.5, 30, -4.2), (9, 13, 1), 'lace', tag='veil')               # the mourning veil
    m.box('head', (-4, 42, -4), (8, 1, 8), 'lace', tag='veilcap')
    m.box('head', (-4.5, 31, 3.2), (9, 11, 1), 'lace', tag='veilback')
    for k, (x, rz, ln) in enumerate(((-2.5, 30, 10), (0, 0, 12), (2.5, -35, 9))):
        m.box('head', (x - 0.75, 41, -0.75), (1.5, ln, 1.5), 'bark', tag='crown', rot=(0, 0, rz), pivot=(x, 41, 0))
    for sd, s in ((1, 'l'), (-1, 'r')):
        m.bone('arm_' + s, 'chest', (sd * 5, 32, 0), rot=(-10, 0, -sd * 70))
        sbox(m, sd, 'au', L, 'arm_' + s, (mx(sd, 4, 2), 20, -1), (2, 12, 2), 'bark')
        m.bone('fore_' + s, 'arm_' + s, (sd * 5, 20.5, 0), rot=(0, 0, -sd * 50))
        sbox(m, sd, 'af', L, 'fore_' + s, (mx(sd, 4.25, 1.5), 7, -0.75), (1.5, 14, 1.5), 'bark')
        for k, (dx, rz) in enumerate(((-1, 25), (0.5, 0), (1.5, -25))):
            sbox(m, sd, f'tw{k}', L, 'fore_' + s, (sd * (5 + dx) - 0.5, 1, -0.5), (1, 6, 1), 'bark', tag='twig', rot=(0, 0, rz), pivot=(sd * (5 + dx), 7, 0))
    for k, (x, y, z, bone) in enumerate(FRUITS):
        fb = f'fruit{k}'
        m.bone(fb, bone if bone != 'head' else 'head', (x, y + 3, z))
        sd = 1 if x > 0 else -1
        sbox(m, sd, f'fr{k % 2}', L, fb, (x - 1.5, y - 3, z - 1.5), (3, 3, 3), 'fruit', tag='fruit')
        sbox(m, sd, f'fs{k % 2}', L, fb, (x - 0.25, y, z - 0.25), (1, 3, 1), 'bark')
    # put the arm fruit at the hands: positions are given in world space for the arms' rest pose

    def feat(c):
        if c.mat == 'lace':
            # black mourning lace: open mesh with a scalloped hem; two sap-gold eye-glints show through it
            if c.face in ('front', 'back'):
                if 38 < c.y < 39.5 and 0.6 < abs(c.x) < 2.0:
                    return H('#ffd080'), SAP_G
                hole = (c.i % 2 == 1 and c.j % 2 == 1) or (c.y < 31.5 and (c.i % 3 == 1))
                if hole:
                    return CLEAR, None
            return ramp(ramp_of('#050407', '#121016', '#221e28'), lit(c), c.i, c.j), None
        if c.mat == 'knot':
            if c.face == 'front':
                d = math.hypot(c.x, c.y - 36.5)
                if d < 1.2:
                    return H('#1a0c06'), (200, 110, 40, 140)                     # a hollow knot for a mouth
            return ramp(BARK, lit(c) + 0.15 + mottle(c, 131, 1.2, 0.15), c.i, c.j), None
        if c.mat == 'fruit':
            if c.face in ('front', 'left', 'right', 'back'):
                # each rotten fruit has a tiny sunken face: two pits and a mouth, sap glowing in them
                if c.j == 1 and c.i in (0, 2):
                    return H('#1a0508'), (255, 140, 70, 200)
                if c.j == 2 and c.i == 1:
                    return H('#0f0304'), (255, 90, 50, 160)
            if vnoise(c.x, c.y, c.z, 132) > 0.65:
                return H('#3b3a1a'), None                                       # mould
            return ramp(FRUIT, lit(c), c.i, c.j, .3), None
        if c.mat == 'bark':
            # vertical fissured bark: dark grooves along y, lichen dots, sap seeping in a few cracks
            u = c.x if c.face in ('front', 'back') else c.z
            groove = c.side and (abs(math.sin(u * 1.7 + vnoise(0, c.y / 5, u, 133) * 3)) < 0.2)
            if groove and c.cube.tag in ('dress', 'hem', 'bodice') and vnoise(c.x / 3, c.y / 6, c.z / 3, 134) > 0.62:
                return H('#e09a3a'), SAP_G
            if groove:
                return BARK[0], None
            if vnoise(c.x / 1.5, c.y / 1.5, c.z / 1.5, 135) > 0.78:
                return H('#4f5a3a'), None
        return None
    shade = basic({'bark': (BARK, 136, 0.25), '_': (BARK, 13, 0.2)}, feat)

    A = {}

    def idle(t):
        p = Pose()
        p.rot('body', 0, 0, 2 * S(t, 5.0)).rot('chest', 2 * S(t, 5.0, 0.2), 0, 2 * S(t, 5.0, 0.3))
        p.rot('head', 6 + 3 * S(t, 5.0, 0.4))
        for s, ph in (('l', 0), ('r', 0.4)):
            p.rot('arm_' + s, 5 * S(t, 2.5, ph)).rot('fore_' + s, 6 * S(t, 2.5, ph + 0.2))
        for k in range(len(FRUITS)):
            p.rot(f'fruit{k}', 10 * S(t, 2.5, k * 0.2), 0, 10 * S(t, 5.0, k * 0.3))
        return p
    A['idle'] = (idle, 5.0, True)

    def walk(t):
        # glides: the roots reach forward, grip and drag the hem after them
        p = Pose()
        L = 2.0
        for k in range(4):
            p.rot(f'root{k}', -25 * S(t, L, 0.5 * (k % 2) + 0.25 * (k // 2)))
        p.pos('body', 0, 0.5 * abs(S(t, L)), 0).rot('body', 3, 0, 3 * S(t, L))
        for s, ph in (('l', 0), ('r', 0.5)):
            p.rot('arm_' + s, 8 * S(t, L, ph))
        return p
    A['walk'] = (walk, 2.0, True)
    A['run'] = (lambda t: walk(t * 2), 1.0, True)

    def spawn(t):
        p = Pose()
        u = track(t, [(0, 0), (0.9, 1, 'out')])
        p.scl('body', 0.4 + 0.6 * u, 0.05 + 0.95 * u, 0.4 + 0.6 * u)
        p.rot('arm_l', 0, 0, 40 * (1 - u)).rot('arm_r', 0, 0, -40 * (1 - u))
        return p
    A['spawn'] = (spawn, 1.0, False)

    def shake(t):
        # thrashes both branch-arms over the prey so the fruit fall: contact 0.5 s
        p = Pose()
        u = track(t, [(0, 0), (0.25, 1, 'out'), (0.8, 1), (1.1, 0)])
        for s, sd in (('l', 1), ('r', -1)):
            p.rot('arm_' + s, -110 * u + 15 * S(t, 0.2) * u, 0, sd * -20 * u).rot('fore_' + s, 20 * S(t, 0.2, 0.25) * u)
        for k in range(len(FRUITS)):
            p.rot(f'fruit{k}', 30 * S(t, 0.2, k * 0.3) * u)
        return p
    A['attack_fruit'] = (shake, 1.1, False, 0.5)

    def roots(t):
        # stamps down with its roots: they bore into the earth and erupt under the prey: contact 0.45 s
        p = Pose()
        u = track(t, [(0, 0), (0.3, -1, 'out'), (0.45, 1, 'in'), (0.9, 0, 'io')])
        p.pos('body', 0, 2 * max(0, -u) - 2 * max(0, u), 0)
        for k in range(4):
            p.rot(f'root{k}', 30 * max(0, u))
        p.rot('chest', 10 * max(0, u))
        return p
    A['attack_roots'] = (roots, 0.9, False, 0.45)

    def grieve(t):
        # covers its veiled face with both branch hands and keens: the spores rise at 0.4 s
        p = Pose()
        u = track(t, [(0, 0), (0.4, 1, 'out'), (1.6, 1), (2.0, 0, 'io')])
        sob = max(0, S(t, 0.4)) * u
        for s, sd in (('l', 1), ('r', -1)):
            p.rot('arm_' + s, -120 * u, 0, sd * 60 * u).rot('fore_' + s, 0, 0, sd * 40 * u)
        p.rot('head', 25 * u + 6 * sob).rot('chest', 10 * u + 4 * sob)
        return p
    A['grieve'] = (grieve, 2.0, False, 0.4)

    def death(t):
        p = Pose()
        u = track(t, [(0, 0), (1.0, 1, 'in2')])
        p.rot('body', -70 * u).pos('body', 0, -4 * u, 6 * u)
        p.rot('arm_l', 0, 0, 30 * u).rot('arm_r', 0, 0, -40 * u)
        return p
    A['death'] = (death, 1.0, False)
    return m, shade, A


CURSES = {'prism_serpent': prism_serpent, 'tunnel_maw': tunnel_maw, 'hanging_shrine': hanging_shrine,
          'crowd_of_hands': crowd_of_hands, 'kiln_father': kiln_father, 'orchard_widow': orchard_widow}
