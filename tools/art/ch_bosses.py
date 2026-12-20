"""M6 disaster-curse bosses (original designs, procedural cubes): Rootmaw, Tidewyrm, Cindercrown, Patchwork.
Built with ch_kit (gen_curses_high.py conventions: pixels, ground y = 0, faces -z, +x is the creature's left).
Clip timings follow the server's state machine (DisasterBoss: wind-up ticks + the act tick of the hit), so each
attack clip lands on the tick the server deals the damage."""
import math
from ch_kit import (Model, Pose, track, S, C, decay, H, ramp_of, ramp, surface, lit, mottle, vein, glow, mix, vnoise,
                    hash3, CLEAR, mx, biped_walk, clamp, sbox)
from ch_g2 import basic


def k(t, *keys):
    return track(t, list(keys))


def common_death(p, t, body='body', fall=80, drop=-6):
    u = track(t, [(0, 0), (0.5, 0.25, 'out'), (1.4, 1, 'in2')])
    p.rot(body, fall * u * 0.6, 0, 18 * u).pos(body, 0, drop * u, 0)
    return u


# ====================================================================================================== Rootmaw
BARK = ramp_of('#120b06', '#2a1b10', '#45301d', '#624529', '#836039')
ROOTS = ramp_of('#0e0905', '#21160c', '#3a2816', '#55391f')
MOSS = ramp_of('#0d140a', '#1d2c14', '#31471f', '#4b632c')
PETAL = ramp_of('#5a2a44', '#a45a82', '#d996b8', '#f3cfe0')
SAP = (255, 214, 110, 235)


def rootmaw():
    m = Model('rootmaw', 256, 128)
    L = {}
    m.bone('body', 'root', (0, 40, 0))
    m.box('body', (-10, 36, -6), (20, 10, 12), 'roots', tag='braid')
    for sd, s in ((1, 'l'), (-1, 'r')):
        m.bone(f'leg_{s}', 'body', (sd * 6.5, 38, 0))
        sbox(m, sd, 'thigh', L, f'leg_{s}', (mx(sd, 2, 10), 20, -5), (10, 19, 10), 'bark', tag='limb')
        m.bone(f'shin_{s}', f'leg_{s}', (sd * 7, 20, 0))
        sbox(m, sd, 'shin', L, f'shin_{s}', (mx(sd, 2.5, 9), 3, -4.5), (9, 18, 9), 'bark', tag='limb')
        sbox(m, sd, 'foot', L, f'shin_{s}', (mx(sd, 1, 12), 0, -8), (12, 4, 14), 'roots', tag='foot')
        for j, zx in enumerate((-9, -6)):
            sbox(m, sd, f'toe{j}', L, f'shin_{s}', (mx(sd, 2 + j * 5, 2.5), 0, zx - 3), (2.5, 2, 4), 'roots')
    m.bone('chest', 'body', (0, 44, 0))
    m.box('chest', (-9, 44, -6), (18, 6, 12), 'roots', tag='braid')                  # waist of braided roots
    m.box('chest', (-13, 50, -8), (26, 20, 16), 'bark', tag='trunk')                 # the trunk
    m.box('chest', (-4, 52, -9), (8, 12, 1), 'sap', tag='maw')                        # a sap-lit hollow under the chest plate
    for kk, (b, o, sz) in enumerate((('plate0', (-10, 53, -10.5), (20, 16, 3)), ('plate1', (-11, 52, 7.5), (22, 18, 3)),
                                      ('plate2', (11, 64, -7), (9, 8, 14)), ('plate3', (-20, 64, -7), (9, 8, 14)))):
        m.bone(b, 'chest', (o[0] + sz[0] / 2, o[1] + sz[1] / 2, o[2] + sz[2] / 2))
        m.box(b, o, sz, 'bark', tag='plate')
    for sd in (1, -1):                                                                # flower buds on the pauldrons
        for j in range(3):
            m.box('chest', (mx(sd, 13 + j * 2.5, 2), 72, -4 + j * 3), (2, 2, 2), 'petal', tag='bud')
    m.bone('head', 'chest', (0, 70, -1))
    m.box('head', (-7, 70, -8), (14, 13, 13), 'bark', tag='knot')
    m.bone('jaw', 'head', (0, 73, -2))
    m.box('jaw', (-6.5, 68, -9), (13, 5, 10), 'bark', tag='jaw')
    for j in range(5):
        m.box('jaw', (-5.5 + j * 2.5, 72.5, -9.2), (1.5, 2.5, 1.5), 'tooth')
    for j in range(4):
        m.box('head', (-4.5 + j * 2.8, 70, -8.8), (1.5, 2.2, 1.5), 'tooth')
    for sd, s in ((1, 'l'), (-1, 'r')):                                               # branch antlers with blossoms
        prev = 'head'
        for j in range(3):
            b = f'antler_{s}{j}'
            m.bone(b, prev, (sd * (5 + j * 7), 82 + j * 9, -1), rot=(-10, 0, -sd * (50 - j * 18)))
            sbox(m, sd, f'ant{j}', L, b, (mx(sd, 5 + j * 7 - 0.5, 3.5 - j * 0.5), 82 + j * 9, -2), (3.5 - j * 0.5, 11, 3.5 - j * 0.5), 'roots')
            sbox(m, sd, f'tw{j}', L, b, (mx(sd, 5 + j * 7 + 2, 1.5), 87 + j * 9, -1.5), (6, 1.5, 1.5), 'roots')
            sbox(m, sd, f'bl{j}', L, b, (mx(sd, 5 + j * 7 + 0.5, 4), 91 + j * 9, -3), (4, 4, 4), 'petal', tag='bud')
            prev = b
        m.bone(f'arm_{s}', 'chest', (sd * 15, 66, 0))
        sbox(m, sd, 'upper', L, f'arm_{s}', (mx(sd, 12, 8), 46, -4), (8, 20, 8), 'bark', tag='limb')
        m.bone(f'fore_{s}', f'arm_{s}', (sd * 16, 47, 0))
        sbox(m, sd, 'fore', L, f'fore_{s}', (mx(sd, 11.5, 9), 22, -4.5), (9, 25, 9), 'bark', tag='limb')
        for j in range(4):
            sbox(m, sd, f'claw{j}', L, f'fore_{s}', (mx(sd, 11.5 + j * 2.4, 2), 8 - (j % 2) * 2, -3.5 + (j % 2) * 4), (2, 14 + (j % 2) * 2, 2), 'roots', tag='claw')

    def feat(c):
        t = c.cube.tag
        if t == 'maw':
            return (H('#ffd36e'), SAP) if vein(c, 31, 0.08, 1.5) or c.face == 'front' and vnoise(c.x, c.y, 0, 32) > 0.45 else (H('#3a2210'), (255, 170, 60, 140))
        if t == 'knot' and c.face == 'front':
            # a hollow knot: dark ring of grain round two deep sap-lit eye pits
            for ex in (-3.2, 3.2):
                d = math.hypot(c.x - ex, c.y - 78.5)
                if d < 1.2: return H('#fff0b0'), (255, 225, 130, 255)
                if d < 2.0: return H('#0a0503'), None
            r = math.hypot(c.x * 0.9, (c.y - 76) * 1.1)
            return ramp(BARK, 0.25 + 0.25 * math.sin(r * 2.2), c.i, c.j, .3), None
        if t == 'plate':
            if c.rim(1): return ramp(BARK, lit(c) + 0.15, c.i, c.j, .3), None
            g = math.sin(c.y * 1.4 + vnoise(c.x / 3, c.y / 3, c.z / 3, 33) * 5)        # vertical grain
            if c.side and abs(vnoise(c.x / 2.5, c.y / 9.0, c.z / 2.5, 34) - 0.5) < 0.02: return H('#e8c060'), (255, 205, 100, 150)
            return ramp(BARK, lit(c) + 0.12 * g + mottle(c, 35, 1.6, 0.14), c.i, c.j, .3), None
        if c.mat == 'petal':
            return ramp(PETAL, lit(c) + 0.2, c.i, c.j, .3), ((255, 200, 230, 120) if c.face == 'top' else None)
        if c.mat == 'tooth':
            return ramp(ramp_of('#4a3b22', '#a08a5a', '#d8c69a'), lit(c) + 0.2, c.i, c.j), None
        if c.mat == 'sap':
            return H('#ffcf6a'), SAP
        if t in ('trunk', 'limb', 'knot', 'jaw') and c.face != 'bottom':
            if c.side and abs(vnoise(c.x / 3.0, c.y / 14.0, c.z / 3.0, 36) - 0.5) < 0.022 and vnoise(c.x / 6, c.y / 6, c.z / 6, 37) > 0.42:
                return H('#f0c45a'), (255, 200, 90, 170)
            if c.face == 'top' and vnoise(c.x / 2, 0, c.z / 2, 38) > 0.55:
                return surface(c, MOSS, 39, 0.25), None
            g = math.sin(c.x * 0.9 + c.z * 0.9 + vnoise(c.x / 4, c.y / 4, c.z / 4, 40) * 6)
            return ramp(BARK, lit(c) + 0.1 * g + mottle(c, 41, 2, 0.15), c.i, c.j, .35), None
        return None
    shade = basic({'roots': (ROOTS, 42, 0.25), 'bark': (BARK, 43, 0.22), '_': (BARK, 44, 0.2)}, feat)

    A = {}
    ANT = [f'antler_{s}{j}' for s in 'lr' for j in range(3)]

    def idle(t):
        p = Pose()
        p.rot('chest', 12 + 2 * S(t, 4), 0, 1.5 * S(t, 8)).pos('chest', 0, 0.5 * S(t, 4), 0).rot('head', -10)
        p.rot('head', 3 * S(t, 4, 0.2), 6 * S(t, 8, 0.1), 0).rot('jaw', 4 + 3 * max(0, S(t, 4, 0.4)))
        for s, sd in (('l', 1), ('r', -1)):
            p.rot(f'arm_{s}', 3 * S(t, 4, 0.3), 0, sd * (6 + 2 * S(t, 4)))
            p.rot(f'fore_{s}', -10 + 3 * S(t, 4, 0.35))
        for j, b in enumerate(ANT):
            p.rot(b, 2 * S(t, 2, j * 0.13), 0, 0)
        return p
    A['idle'] = (idle, 8.0, True)

    def walk(t, L=2.4):
        p = idle(t)
        biped_walk(p, t, L, swing=20, knee=28, arm=14, bob=1.4, sway=4)
        p.rot('body', 0, 0, 3 * S(t, L))
        return p
    A['walk'] = (walk, 4.8, True)
    A['run'] = (lambda t: walk(t, 1.4), 2.8, True)

    def spawn(t):
        # it tears itself up out of the ground: sunk to the chest, roots heave, it straightens and roars (jaw wide)
        p = Pose()
        u = k(t, (0, 0), (1.2, 0.6, 'out'), (1.6, 1, 'out'))
        p.pos('body', 0, -34 * (1 - u), 0).rot('chest', 30 * (1 - u))
        p.rot('jaw', k(t, (0, 0), (1.5, 0), (1.7, 28, 'out'), (2.0, 10)))
        p.rot('arm_l', -40 * (1 - u), 0, 20 * (1 - u)).rot('arm_r', -40 * (1 - u), 0, -20 * (1 - u))
        return p
    A['spawn'] = (spawn, 2.0, False)

    def sweep(t):
        # Branch Sweep: right arm winds across the body and sweeps out wide: contact 0.6 s (wind 10 + 2)
        p = idle(t)
        a = k(t, (0, 0), (0.45, 1, 'out'), (0.6, -1, 'in'), (1.1, 0, 'io'))
        p.rot('chest', 0, 35 * a, 0).rot('arm_r', -60 * abs(a), 50 * a, -30 * max(0, a) + 40 * max(0, -a))
        p.rot('fore_r', -20 * abs(a))
        return p
    A['attack_sweep'] = (sweep, 1.1, False, 0.6)

    def roots(t):
        # Root Eruption: both fists raised, driven into the ground at 0.9 s (wind 18), held as the roots run out
        p = idle(t)
        a = k(t, (0, 0), (0.7, 1, 'out'), (0.9, -1, 'in'), (1.9, -0.8), (2.2, 0, 'io'))
        for s in 'lr':
            p.rot(f'arm_{s}', -150 * max(0, a) + 60 * max(0, -a), 0, 0).rot(f'fore_{s}', -30 * max(0, a))
        p.rot('chest', -15 * max(0, a) + 35 * max(0, -a)).pos('body', 0, -6 * max(0, -a), 0)
        p.rot('jaw', 25 * max(0, -a))
        return p
    A['attack_roots'] = (roots, 2.2, False, 0.9)

    def seeds(t):
        # Seed Volley: shoulders hunch, the buds swell, it rears and flings them: contact 0.7 s
        p = idle(t)
        a = k(t, (0, 0), (0.5, 1, 'out'), (0.7, -0.6, 'in'), (1.2, 0, 'io'))
        p.rot('chest', 20 * max(0, a) - 25 * max(0, -a)).rot('head', -20 * max(0, -a))
        for s, sd in (('l', 1), ('r', -1)):
            p.rot(f'arm_{s}', 20 * max(0, a) - 70 * max(0, -a), 0, sd * 30 * max(0, -a))
        return p
    A['attack_seeds'] = (seeds, 1.2, False, 0.7)

    def bloom(t):
        # Flower Field: arms spread low, palms to the earth, antlers burst into flower: contact 1.2 s
        p = idle(t)
        a = k(t, (0, 0), (0.9, 1, 'out'), (1.2, 1.2, 'in'), (1.8, 0, 'io'))
        for s, sd in (('l', 1), ('r', -1)):
            p.rot(f'arm_{s}', -30 * a, 0, sd * 55 * a).rot(f'fore_{s}', -20 * a)
        for b in ANT:
            p.scl(b, 1 + 0.25 * max(0, a - 1) * 5, 1 + 0.25 * max(0, a - 1) * 5, 1 + 0.25 * max(0, a - 1) * 5)
        p.rot('head', -25 * a).rot('jaw', 20 * a)
        return p
    A['attack_bloom'] = (bloom, 1.8, False, 1.2)

    def cage(t):
        # Root Cage: it grips the air with both hands and clenches them shut: roots rise at 1.2 s, close at 1.9 s
        p = idle(t)
        a = k(t, (0, 0), (1.0, 1, 'out'), (1.2, 1.1), (1.8, 1.1), (1.9, -0.5, 'in'), (2.5, 0, 'io'))
        for s, sd in (('l', 1), ('r', -1)):
            p.rot(f'arm_{s}', -90 * max(0, a), -sd * 30 * max(0, -a) * 2, sd * 40 * max(0, a)).rot(f'fore_{s}', -40 * abs(a))
        p.rot('chest', -10 * max(0, a) + 20 * max(0, -a))
        return p
    A['attack_cage'] = (cage, 2.5, False, 1.9)

    def phase(t, big):
        # the bark bursts (p2) / it splits itself wider and roars into the canopy (p3): burst at 1.5 s
        p = Pose()
        a = k(t, (0, 0), (1.2, 1, 'out'), (1.5, -1, 'in'), (2.6, -0.4, 'io'))
        p.rot('chest', 25 * max(0, a) - 20 * max(0, -a)).pos('body', 0, -4 * max(0, a), 0)
        for s, sd in (('l', 1), ('r', -1)):
            p.rot(f'arm_{s}', 30 * max(0, a) - 120 * max(0, -a), 0, sd * (20 * max(0, a) + 50 * max(0, -a)))
        p.rot('head', -35 * max(0, -a)).rot('jaw', 35 * max(0, -a))
        if big:
            for b in ANT: p.scl(b, 1 + 0.3 * max(0, -a), 1 + 0.3 * max(0, -a), 1 + 0.3 * max(0, -a))
        return p
    A['phase2'] = (lambda t: phase(t, False), 2.6, False, 1.5)
    A['phase3'] = (lambda t: phase(t, True), 2.6, False, 1.5)

    def death(t):
        p = Pose()
        u = common_death(p, t)
        p.rot('head', 30 * u).rot('jaw', 25 * u).rot('arm_l', -20 * u, 0, 30 * u).rot('arm_r', -10 * u, 0, -40 * u)
        p.rot('leg_l', -30 * u).rot('shin_l', 60 * u).rot('leg_r', -10 * u).rot('shin_r', 40 * u)
        return p
    A['death'] = (death, 2.0, False)
    for kk in range(4):
        A[f'plate{kk}_gone'] = ((lambda b: lambda t: Pose().scl(b, 0.001, 0.001, 0.001))(f'plate{kk}'), 1.0, True)
    return m, shade, A


# ====================================================================================================== Tidewyrm
SHELL = ramp_of('#08161a', '#10303a', '#1b4b55', '#2c6870', '#4a8a8c')
FLESH = ramp_of('#1a0e14', '#33202a', '#55384a', '#7a5468', '#a07a8c')
CORAL = ramp_of('#4a1810', '#8a3424', '#c45a3e', '#e8866a')
FIN = ramp_of('#0a2a30', '#1c5560', '#3c8a90', '#7cc4c0')
CYAN = (140, 255, 240, 240)


def tidewyrm():
    m = Model('tidewyrm', 256, 128)
    L = {}
    m.bone('body', 'root', (0, 30, 0))
    m.box('body', (-12, 18, -13), (24, 7, 26), 'flesh', tag='belly')
    m.box('body', (-15, 24, -16), (30, 16, 32), 'shell', tag='shell')
    m.box('body', (-11, 40, -12), (22, 6, 24), 'shell', tag='shell')
    for j, (x, z, s) in enumerate(((-8, -6, 5), (5, 2, 6), (-3, 8, 4), (9, -9, 4), (-12, 6, 3))):
        m.box('body', (x, 44 if abs(x) < 10 else 39, z), (s, s - 1, s), 'coral', tag='coral')
    for j, (sx, sz) in enumerate(((1, -1), (-1, -1), (1, 1), (-1, 1))):
        b = f'leg{j}'
        m.bone(b, 'body', (sx * 13, 24, sz * 10), rot=(sz * 10, 0, -sx * 35))
        m.box(b, (sx * 13 + (0 if sx > 0 else -14), 24, sz * 10 - 2), (14, 4, 4), 'shell', tag='legshell')
        m.bone(b + 'b', b, (sx * 27, 26, sz * 10), rot=(0, 0, sx * 60))
        m.box(b + 'b', (sx * 27 - 1.5, 2, sz * 10 - 1.5), (3, 24, 3), 'shell', tag='legshell')
    prev, z, y = 'body', -14, 36
    for j in range(4):
        b = f'neck{j}'
        m.bone(b, prev, (0, y, z), rot=(-35 if j == 0 else 8, 0, 0))
        m.box(b, (-4 + j * 0.4, y - 4 + j * 0.4, z - 9), (8 - j * 0.8, 8 - j * 0.8, 9), 'flesh', tag='neck')
        prev, z = b, z - 9
    m.bone('head', prev, (0, y, z))
    m.box('head', (-5, y - 4, z - 12), (10, 9, 12), 'shell', tag='headshell')
    m.box('head', (-2, y - 3, z - 16), (4, 4, 4), 'shell', tag='beak')
    m.bone('jaw', 'head', (0, y - 4, z - 2))
    m.box('jaw', (-4, y - 7, z - 13), (8, 3, 11), 'flesh', tag='jaw')
    m.bone('lure0', 'head', (0, y + 5, z - 6), rot=(-40, 0, 0))
    m.box('lure0', (-0.75, y + 5, z - 6.75), (1.5, 9, 1.5), 'flesh')
    m.bone('lure1', 'lure0', (0, y + 14, z - 6), rot=(70, 0, 0))
    m.box('lure1', (-0.75, y + 14, z - 6.75), (1.5, 7, 1.5), 'flesh')
    m.box('lure1', (-2, y + 20, z - 8), (4, 4, 4), 'lantern', tag='lantern')
    for sd, s in ((1, 'l'), (-1, 'r')):
        m.bone(f'arm_{s}', 'body', (sd * 14, 34, -12), rot=(-45, 0, -sd * 25))
        sbox(m, sd, 'au', L, f'arm_{s}', (mx(sd, 12, 5), 20, -14.5), (5, 15, 5), 'flesh', tag='arm')
        m.bone(f'fin_{s}', f'arm_{s}', (sd * 14.5, 21, -12))
        sbox(m, sd, 'fn', L, f'fin_{s}', (mx(sd, 13.5, 2), 2, -18), (2, 20, 11), 'fin', tag='fin')

    def feat(c):
        t = c.cube.tag
        if t == 'neck' and c.face in ('left', 'right', 'front', 'top') and hash3(int(c.x * 2), int(c.y * 2), int(c.z * 2), 51) > 0.93:
            return H('#dffcff'), CYAN                                                     # small eyes along the neck
        if t == 'headshell' and c.face == 'front':
            for ex in (-2.8, 2.8):
                if math.hypot(c.x - ex, c.y - 34.5) < 1.1: return H('#e8ffff'), (180, 255, 250, 255)
        if t == 'lantern':
            return H('#d8fff8'), (170, 255, 245, 255)
        if t == 'shell':
            ring = math.sin(math.hypot(c.x, c.z) * 0.9 + c.y * 0.4)
            if c.face == 'top' and vnoise(c.x / 3, 0, c.z / 3, 52) > 0.66: return surface(c, CORAL, 53, 0.2), None
            if c.side and c.j == c.fh - 3 and c.i % 4 == 1: return H('#bffaf2'), (120, 255, 235, 200)     # photophores along the rim
            return ramp(SHELL, lit(c) + 0.12 * ring + mottle(c, 55, 2, 0.15), c.i, c.j, .35), None
        if c.mat == 'coral':
            return surface(c, CORAL, 56, 0.3, bias=0.1), ((255, 140, 110, 90) if c.face == 'top' and vnoise(c.x, c.y, c.z, 57) > 0.6 else None)
        if c.mat == 'fin':
            rib = int(c.z * 1.2) % 3 == 0
            return ramp(FIN, lit(c) + (0.25 if rib else 0) + 0.1 * (c.y / 22), c.i, c.j, .3), ((120, 255, 235, 110) if rib and c.side else None)
        if t == 'jaw' and c.face == 'top':
            return (H('#e8e0c8'), None) if int(c.x * 2) % 2 == 0 else (H('#1a0610'), None)
        return None
    shade = basic({'flesh': (FLESH, 58, 0.22), 'shell': (SHELL, 59, 0.22), '_': (SHELL, 60, 0.2)}, feat)

    A = {}
    NECK = [f'neck{j}' for j in range(4)]

    def idle(t):
        p = Pose()
        p.pos('body', 0, 0.6 * S(t, 3), 0)
        for j, b in enumerate(NECK):
            p.rot(b, 3 * S(t, 3, j * 0.12), 5 * S(t, 6, j * 0.1), 0)
        p.rot('jaw', 6 + 4 * max(0, S(t, 3, 0.3))).rot('lure0', 6 * S(t, 2), 0, 4 * S(t, 3)).rot('lure1', 8 * S(t, 2, 0.2))
        for s, sd in (('l', 1), ('r', -1)):
            p.rot(f'arm_{s}', 4 * S(t, 3, 0.2), 0, sd * 4 * S(t, 3)).rot(f'fin_{s}', 0, sd * 6 * S(t, 1.5), 0)
        return p
    A['idle'] = (idle, 6.0, True)

    def walk(t, L=1.6):
        p = idle(t)
        for j in range(4):
            ph = 0.5 * ((j + (j >> 1)) % 2)
            p.rot(f'leg{j}', 0, 18 * S(t, L, ph), 12 * max(0, C(t, L, ph)) * (1 if j % 2 == 0 else -1))
        p.rot('body', 0, 3 * S(t, L), 2 * S(t, L / 2))
        return p
    A['walk'] = (walk, 3.2, True)
    A['run'] = (lambda t: walk(t, 0.9), 1.8, True)

    def spawn(t):
        p = Pose()
        u = k(t, (0, 0), (1.3, 1, 'out'))
        p.pos('body', 0, -26 * (1 - u), 0).rot('neck0', 40 * (1 - u))
        p.rot('jaw', k(t, (0, 0), (1.4, 0), (1.6, 30, 'out'), (2.0, 8)))
        return p
    A['spawn'] = (spawn, 2.0, False)

    def fin(t):
        # Fin Slash: right fin raised high and cut down across: contact 0.55 s
        p = idle(t)
        a = k(t, (0, 0), (0.4, 1, 'out'), (0.55, -1, 'in'), (1.0, 0, 'io'))
        p.rot('arm_r', -100 * max(0, a) + 40 * max(0, -a), 30 * a, -30 * max(0, a)).rot('body', 0, 15 * a, 0)
        return p
    A['attack_fin'] = (fin, 1.0, False, 0.55)

    def surge(t):
        # Tide Surge: rears its neck back, both fins up, slams them down to send the wave: contact 0.8 s
        p = idle(t)
        a = k(t, (0, 0), (0.6, 1, 'out'), (0.8, -1, 'in'), (1.5, 0, 'io'))
        p.rot('neck0', 30 * max(0, a) - 20 * max(0, -a)).rot('jaw', 30 * max(0, a))
        for s in 'lr': p.rot(f'arm_{s}', -110 * max(0, a) + 30 * max(0, -a))
        p.pos('body', 0, 3 * max(0, a) - 4 * max(0, -a), 0)
        return p
    A['attack_surge'] = (surge, 1.5, False, 0.8)

    def swarm(t):
        # Fish Swarm: the neck snaps forward and the jaw gapes, loosing the school: contact 0.7 s
        p = idle(t)
        a = k(t, (0, 0), (0.5, 1, 'out'), (0.7, -1, 'in'), (1.4, 0, 'io'))
        for j, b in enumerate(NECK): p.rot(b, 12 * max(0, a) - 10 * max(0, -a))
        p.rot('jaw', 45 * max(0, -a) + 10 * max(0, a))
        return p
    A['attack_swarm'] = (swarm, 1.4, False, 0.7)

    def whirl(t):
        # Whirlpool: fins sweep round in circles, the shell turns: contact 1.0 s, churns after
        p = idle(t)
        a = k(t, (0, 0), (1.0, 1, 'out'), (3.0, 1), (3.4, 0))
        p.rot('body', 0, 25 * a * S(t, 1.0), 0)
        for s, sd in (('l', 1), ('r', -1)):
            p.rot(f'arm_{s}', -60 * a, sd * 40 * a * S(t, 1.0, 0.25 * sd), sd * 30 * a)
        return p
    A['attack_whirl'] = (whirl, 3.4, False, 1.0)

    def phase(t, big):
        p = Pose()
        a = k(t, (0, 0), (1.2, 1, 'out'), (1.5, -1, 'in'), (2.6, -0.3, 'io'))
        for b in NECK: p.rot(b, 10 * max(0, a) - 14 * max(0, -a))
        p.rot('jaw', 50 * max(0, -a)).pos('body', 0, -3 * max(0, a) + 3 * max(0, -a), 0)
        for s, sd in (('l', 1), ('r', -1)): p.rot(f'arm_{s}', -140 * max(0, -a), 0, sd * 30 * max(0, -a))
        if big: p.scl('lure1', 1 + 0.6 * max(0, -a), 1 + 0.6 * max(0, -a), 1 + 0.6 * max(0, -a))
        return p
    A['phase2'] = (lambda t: phase(t, False), 2.6, False, 1.5)
    A['phase3'] = (lambda t: phase(t, True), 2.6, False, 1.5)

    def death(t):
        p = Pose()
        u = track(t, [(0, 0), (1.4, 1, 'in2')])
        p.pos('body', 0, -10 * u, 0).rot('body', 0, 0, 12 * u)
        for b in NECK: p.rot(b, 22 * u)
        p.rot('jaw', 35 * u)
        for j in range(4): p.rot(f'leg{j}', 0, 0, (1 if j % 2 == 0 else -1) * -30 * u)
        return p
    A['death'] = (death, 2.0, False)
    return m, shade, A


# ====================================================================================================== Cindercrown
OBS = ramp_of('#050407', '#0e0b12', '#1a1520', '#2a2232', '#3e3448')
ASH = ramp_of('#0c0a0a', '#1e1a18', '#332c28', '#4c423b')
MAGMA = (255, 150, 50, 245)


def cindercrown():
    m = Model('cindercrown', 128, 128)
    L = {}
    m.bone('body', 'root', (0, 30, 0))
    m.box('body', (-9, 0, -7), (18, 8, 14), 'ash', tag='hem')
    m.box('body', (-7.5, 8, -6), (15, 11, 12), 'ash', tag='hem')
    m.box('body', (-6, 19, -4.5), (12, 11, 9), 'obs', tag='plate')
    m.bone('chest', 'body', (0, 30, 0))
    m.box('chest', (-7, 30, -4.5), (14, 18, 9), 'obs', tag='plate')
    m.box('chest', (-9.5, 44, -5), (19, 4, 10), 'obs', tag='plate')
    m.box('chest', (-3, 34, -5.2), (6, 9, 1), 'core', tag='core')
    m.bone('head', 'chest', (0, 48, 0))
    m.box('head', (-1.5, 48, -1.5), (3, 2, 3), 'obs')
    m.box('head', (-4, 50, -4), (8, 10, 8), 'obs', tag='face')
    m.bone('crown', 'head', (0, 63, 0))
    m.box('crown', (-5, 62, -5), (10, 2, 10), 'magma', tag='ring')
    for j in range(5):
        a = j * 72
        b = f'horn{j}'
        ar = math.radians(a)
        m.bone(b, 'crown', (math.sin(ar) * 4, 64, -math.cos(ar) * 4), rot=(25 * math.cos(ar), 0, -25 * math.sin(ar)))
        m.box(b, (math.sin(ar) * 4 - 1, 64, -math.cos(ar) * 4 - 1), (2, 9 if j else 11, 2), 'magma', tag='horn')
    for sd, s in ((1, 'l'), (-1, 'r')):
        m.bone(f'arm_{s}', 'chest', (sd * 9.5, 46, 0))
        sbox(m, sd, 'au', L, f'arm_{s}', (mx(sd, 8, 4), 32, -2), (4, 14, 4), 'obs', tag='plate')
        m.bone(f'fore_{s}', f'arm_{s}', (sd * 10, 33, 0))
        sbox(m, sd, 'af', L, f'fore_{s}', (mx(sd, 8.25, 3.5), 19, -1.75), (3.5, 14, 3.5), 'obs', tag='plate')
        sbox(m, sd, 'hand', L, f'fore_{s}', (mx(sd, 7.5, 5), 13, -2.5), (5, 6, 5), 'magma', tag='hand')

    def feat(c):
        t = c.cube.tag
        if t in ('core', 'ring', 'horn', 'hand'):
            n = vnoise(c.x / 1.5, c.y / 2.5, c.z / 1.5, 61)
            crack = abs(n - 0.5) < 0.09 or t == 'core' or (t == 'horn' and c.v() > 0.8)
            hot = 0.7 if crack else 0.2
            col = mix(H('#ff6a10'), H('#ffc060'), n) if crack else ramp(ramp_of('#120806', '#2a120a', '#4a1e10'), lit(c) + 0.2, c.i, c.j)
            if hot > 0.45 or t == 'core':
                return col, (255, int(120 + 100 * hot), 40, 245)
            return col, None
        if t == 'face':
            # faceless and glassy: one long molten seam where a mouth would be
            if c.face == 'front' and abs(c.x) < 2.6 and abs(c.y - 53) < 0.5: return H('#ffb04a'), MAGMA
            return ramp(OBS, lit(c) + 0.25 + 0.2 * (c.face == 'front') * (1 - abs(c.x) / 4), c.i, c.j, .2), None
        if t == 'plate':
            if c.side and abs(vnoise(c.x / 2.5, c.y / 8.0, c.z / 2.5, 62) - 0.5) < 0.025: return H('#ff8a2a'), MAGMA
            if c.side and c.bottom_edge(1) and c.i % 3 != 0: return H('#c84a10'), (255, 110, 30, 150)
            return ramp(OBS, lit(c) + mottle(c, 63, 1.8, 0.12), c.i, c.j, .3), None
        if t == 'hem':
            fl = c.y < 3 + 4 * vnoise(c.x / 2, 0, c.z / 2, 64)
            if fl and c.side: return mix(H('#c83a08'), H('#ff9a30'), vnoise(c.x, c.y, c.z, 65)), (255, 120, 40, 200)
            return surface(c, ASH, 66, 0.3), None
        return None
    shade = basic({'obs': (OBS, 67, 0.2), 'ash': (ASH, 68, 0.25), '_': (OBS, 69, 0.2)}, feat)

    A = {}
    HORNS = [f'horn{j}' for j in range(5)]

    def idle(t):
        p = Pose()
        p.pos('body', 0, 0.6 * S(t, 4), 0).rot('body', 0, 4 * S(t, 8), 0)
        p.pos('crown', 0, 1.0 + 0.8 * S(t, 2), 0).rot('crown', 0, t * 30, 0)
        p.rot('head', 2 * S(t, 4, 0.2), 6 * S(t, 8, 0.4), 0)
        for s, sd in (('l', 1), ('r', -1)):
            p.rot(f'arm_{s}', 4 * S(t, 4, 0.3), 0, sd * (8 + 2 * S(t, 4))).rot(f'fore_{s}', -15 + 4 * S(t, 4, 0.35))
        return p
    A['idle'] = (idle, 12.0, True)

    def walk(t, L=2.0):
        p = idle(t)
        p.rot('body', 6, 6 * S(t, L), 3 * S(t, L / 2)).pos('body', 0, 0.8 * abs(S(t, L)), 0)
        for s, sd in (('l', 1), ('r', -1)): p.rot(f'arm_{s}', 12 * S(t, L, 0.5 * (sd > 0)))
        return p
    A['walk'] = (walk, 4.0, True)
    A['run'] = (lambda t: walk(t, 1.2), 2.4, True)

    def spawn(t):
        p = Pose()
        u = k(t, (0, 0), (1.4, 1, 'out'))
        p.scl('body', 1, 0.2 + 0.8 * u, 1).pos('crown', 0, 10 * (1 - u), 0)
        for b in HORNS: p.scl(b, 1, u, 1)
        return p
    A['spawn'] = (spawn, 2.0, False)

    def palm(t):
        # Magma Palm: the right hand draws back and thrusts open-palmed: contact 0.6 s
        p = idle(t)
        a = k(t, (0, 0), (0.45, 1, 'out'), (0.6, -1, 'in'), (1.1, 0, 'io'))
        p.rot('arm_r', -40 * max(0, a) - 85 * max(0, -a), -20 * max(0, a), 0).rot('fore_r', -60 * max(0, a) + 10 * max(0, -a))
        p.rot('chest', 0, -20 * max(0, a) + 25 * max(0, -a), 0)
        return p
    A['attack_palm'] = (palm, 1.1, False, 0.6)

    def cast(t):
        # Ember Insects / cast: left hand raised, fingers spread, a flick forward: contact 0.7 s
        p = idle(t)
        a = k(t, (0, 0), (0.5, 1, 'out'), (0.7, -1, 'in'), (1.2, 0, 'io'))
        p.rot('arm_l', -120 * max(0, a) - 70 * max(0, -a), 0, 10 * max(0, a)).rot('fore_l', -30 * max(0, a))
        return p
    A['attack_cast'] = (cast, 1.2, False, 0.7)

    def volcano(t):
        # Volcano: both hands rise palms-up, then thrust down at the ground: contact 0.6 s
        p = idle(t)
        a = k(t, (0, 0), (0.45, 1, 'out'), (0.6, -1, 'in'), (1.6, -0.6), (2.0, 0, 'io'))
        for s, sd in (('l', 1), ('r', -1)):
            p.rot(f'arm_{s}', -90 * max(0, a) + 20 * max(0, -a), 0, sd * 20 * max(0, a)).rot(f'fore_{s}', -50 * max(0, a))
        p.rot('chest', 15 * max(0, -a))
        return p
    A['attack_volcano'] = (volcano, 2.0, False, 0.6)

    def flare(t):
        # Crown Flare: the horns blaze and stretch, it throws its arms out: contact 0.9 s
        p = idle(t)
        a = k(t, (0, 0), (0.7, 1, 'out'), (0.9, 1.4, 'in'), (1.5, 0, 'io'))
        for b in HORNS: p.scl(b, 1, 1 + 0.5 * a, 1)
        for s, sd in (('l', 1), ('r', -1)): p.rot(f'arm_{s}', -20 * a, 0, sd * 60 * max(0, a - 0.8) * 2)
        p.rot('head', -20 * a)
        return p
    A['attack_flare'] = (flare, 1.5, False, 0.9)

    def meteor(t):
        # Maximum: Meteor: both arms raised to the sky and held, the crown climbing: contact 1.5 s
        p = idle(t)
        a = k(t, (0, 0), (1.2, 1, 'out'), (4.0, 1), (4.6, 0))
        for s, sd in (('l', 1), ('r', -1)): p.rot(f'arm_{s}', -165 * a, 0, sd * 15 * a)
        p.rot('head', -30 * a).pos('crown', 0, 4 * a, 0)
        return p
    A['attack_meteor'] = (meteor, 4.6, False, 1.5)

    def phase(t, big):
        p = Pose()
        a = k(t, (0, 0), (1.2, 1, 'out'), (1.5, -1, 'in'), (2.6, -0.3, 'io'))
        p.rot('chest', 20 * max(0, a) - 15 * max(0, -a))
        for s, sd in (('l', 1), ('r', -1)): p.rot(f'arm_{s}', 30 * max(0, a) - 100 * max(0, -a), 0, sd * 50 * max(0, -a))
        for b in HORNS: p.scl(b, 1, 1 + (0.6 if big else 0.35) * max(0, -a), 1)
        p.pos('crown', 0, 5 * max(0, -a), 0)
        return p
    A['phase2'] = (lambda t: phase(t, False), 2.6, False, 1.5)
    A['phase3'] = (lambda t: phase(t, True), 2.6, False, 1.5)

    def death(t):
        p = Pose()
        u = track(t, [(0, 0), (1.5, 1, 'in2')])
        p.scl('body', 1, 1 - 0.5 * u, 1).rot('chest', 30 * u).pos('crown', 0, -14 * u, 0)
        p.rot('arm_l', 0, 0, 40 * u).rot('arm_r', 0, 0, -40 * u)
        return p
    A['death'] = (death, 2.0, False)
    return m, shade, A


# ====================================================================================================== Patchwork
SKINS = [ramp_of('#2c2420', '#4e3e36', '#7a6252', '#a48a76', '#ccb4a0'), ramp_of('#1e2228', '#363e48', '#566270', '#7c8a98', '#a8b4c0'),
         ramp_of('#2a1c1c', '#4c3030', '#704848', '#966462', '#b88884')]
CLOTH = ramp_of('#08080a', '#121218', '#1e1e28', '#2c2c3a')
STITCH = (90, 240, 255, 240)


def patchwork():
    m = Model('patchwork', 128, 64)
    L = {}
    m.bone('body', 'root', (0, 24, 0))
    m.box('body', (-4.5, 23, -2.5), (9, 6, 5), 'skin', tag='patch')
    for sd, s in ((1, 'l'), (-1, 'r')):
        m.bone(f'leg_{s}', 'body', (sd * 2.4, 24, 0))
        sbox(m, sd, 'th', L, f'leg_{s}', (mx(sd, 0.6, 3.6), 12, -1.8), (3.6, 12, 3.6), 'skin', tag='patch')
        m.bone(f'shin_{s}', f'leg_{s}', (sd * 2.4, 12, 0))
        sbox(m, sd, 'sh', L, f'shin_{s}', (mx(sd, 0.8, 3.2), 1.5, -1.6), (3.2, 10.5, 3.2), 'skin', tag='patch')
        sbox(m, sd, 'ft', L, f'shin_{s}', (mx(sd, 0.6, 3.6), 0, -3.8), (3.6, 1.5, 5.4), 'cloth')
    m.bone('chest', 'body', (0, 29, 0))
    m.box('chest', (-5, 29, -3), (10, 14, 6), 'skin', tag='patch')
    m.bone('mantle', 'chest', (0, 43, 2))
    m.box('mantle', (-6.5, 30, 2.2), (13, 13, 2), 'cloth', tag='mantle')
    m.box('mantle', (-7.5, 14, 3.2), (15, 16, 1.5), 'cloth', tag='hem')
    m.box('mantle', (-6.5, 41, -3.5), (13, 3, 6), 'cloth', tag='mantle')
    m.bone('spikes', 'chest', (0, 38, 0))
    for j in range(8):
        a = math.radians(j * 45)
        m.box('spikes', (math.sin(a) * 5 - 0.6, 34 + (j % 3) * 3, math.cos(a) * 3.5 - 0.6), (1.2, 1.2, 7), 'bone', tag='spike',
              rot=(0, j * 45, 0), pivot=(math.sin(a) * 5, 34 + (j % 3) * 3, math.cos(a) * 3.5))
    m.bone('head', 'chest', (0, 44, 0))
    m.box('head', (-1.2, 43, -1.2), (2.4, 2, 2.4), 'skin', tag='patch')
    m.box('head', (-3.5, 45, -3.5), (7, 9, 7), 'skin', tag='face')
    m.box('head', (-3.8, 52, -3.8), (7.6, 2.5, 7.6), 'hair', tag='hair')
    for sd, s in ((1, 'l'), (-1, 'r')):
        m.bone(f'arm_{s}', 'chest', (sd * 6.5, 42, 0))
        sbox(m, sd, 'au', L, f'arm_{s}', (mx(sd, 5, 3), 28, -1.5), (3, 15, 3), 'skin', tag='patch')
        m.bone(f'fore_{s}', f'arm_{s}', (sd * 6.5, 28.5, 0))
        sbox(m, sd, 'af', L, f'fore_{s}', (mx(sd, 5.1, 2.8), 14, -1.4), (2.8, 15, 2.8), 'skin', tag='patch')
        sbox(m, sd, 'hd', L, f'fore_{s}', (mx(sd, 5, 3), 11, -1.5), (3, 3.5, 3), 'skin', tag='patch')
        for j in range(3):
            sbox(m, sd, f'nd{j}', L, f'fore_{s}', (mx(sd, 5.2 + j * 0.9, 0.6), 6, -1.0 + j * 0.8), (0.6, 5, 0.6), 'bone', tag='needle')
    m.bone('blade', 'fore_r', (-6.5, 14, 0))
    m.box('blade', (-7.5, -10, -0.5), (2, 24, 1), 'bone', tag='blade')

    def feat(c):
        t = c.cube.tag
        if t in ('patch', 'face'):
            # Voronoi-ish patches of three skin tones; their borders are stitched seams that glow cyan
            cell = (int(math.floor(c.x / 4.5 + 0.4 * math.sin(c.y * 0.4))), int(math.floor(c.y / 5.0 + 0.3 * math.sin(c.x * 0.7))), int(math.floor(c.z / 4.5)))
            tone = SKINS[int(hash3(*cell, 71) * 3) % 3]
            fx_, fy_ = (c.x / 4.5 + 0.4 * math.sin(c.y * 0.4)) % 1, (c.y / 5.0 + 0.3 * math.sin(c.x * 0.7)) % 1
            seam = min(fy_, 1 - fy_) < 0.06 or (c.face in ('front', 'back') and min(fx_, 1 - fx_) < 0.05)
            if t == 'face' and c.face == 'front':
                if abs(c.x) < 0.35: return H('#a8f6ff'), STITCH                                # the seam down the face
                for ex, col in ((-1.6, (255, 230, 120, 255)), (1.6, (150, 255, 255, 255))):    # mismatched eyes
                    if math.hypot(c.x - ex, c.y - 50.5) < 0.75: return H('#fff6d8') if ex < 0 else H('#e0ffff'), col
                if abs(c.y - 47.6) < 0.35 and abs(c.x) < 2.2: return H('#1a0a0c'), None          # a thin wide mouth
                tone = SKINS[0] if c.x < 0 else SKINS[1]
                return ramp(tone, lit(c) + 0.15, c.i, c.j, .3), None
            if seam and c.side and (c.i + c.j) % 2 == 0: return H('#9af2ff'), STITCH
            return ramp(tone, lit(c) + mottle(c, 72, 1.5, 0.12), c.i, c.j, .3), None
        if t == 'hem':
            if c.side and c.y < 14 + 5 * hash3(int(c.x), 0, 0, 77): return CLEAR, None                  # tattered hem
            if c.side and c.i % 5 == 0 and c.j % 2 == 0: return H('#7ae8f8'), (80, 230, 250, 170)
            return surface(c, CLOTH, 78, 0.2), None
        if t == 'mantle':
            if int(c.y * 1.3) % 5 == 0 and c.side and int(c.x * 2) % 2 == 0: return H('#7ae8f8'), (80, 230, 250, 170)
            return surface(c, CLOTH, 73, 0.2), None
        if t == 'hair':
            return ramp(ramp_of('#0c1418', '#1c3038', '#2e5058', '#4a7880'), lit(c) + 0.1 * math.sin(c.x * 3), c.i, c.j), None
        if c.mat == 'bone':
            return ramp(ramp_of('#4a463c', '#8a8474', '#cfc8b4', '#ece6d6'), lit(c) + 0.2, c.i, c.j), ((150, 240, 255, 90) if t == 'blade' and c.side else None)
        return None
    shade = basic({'cloth': (CLOTH, 74, 0.2), 'skin': (SKINS[0], 75, 0.2), '_': (CLOTH, 76, 0.2)}, feat)

    A = {}

    def base(t):
        p = Pose()
        p.scl('blade', 0.001, 0.001, 0.001).scl('spikes', 0.001, 0.001, 0.001)
        return p

    def idle(t):
        p = base(t)
        p.rot('chest', 3 + 2 * S(t, 4), 0, 2 * S(t, 8)).rot('head', 8 * S(t, 8, 0.3), 12 * S(t, 6), 6 * S(t, 5))
        for s, sd in (('l', 1), ('r', -1)):
            p.rot(f'arm_{s}', 4 * S(t, 4, 0.2 * sd), 0, sd * (4 + 2 * S(t, 4))).rot(f'fore_{s}', -8 + 4 * S(t, 4, 0.3))
        p.rot('mantle', 8 + 3 * S(t, 4, 0.1))
        return p
    A['idle'] = (idle, 8.0, True)

    def walk(t, L=1.4):
        p = idle(t)
        biped_walk(p, t, L, swing=26, knee=34, arm=10, bob=0.6, sway=6)
        p.rot('head', 0, 10 * S(t, L * 2), 8 * S(t, L))                                   # an unsettling loll
        return p
    A['walk'] = (walk, 2.8, True)
    A['run'] = (lambda t: walk(t, 0.8), 1.6, True)

    def spawn(t):
        # it unfolds out of a heap of stitched cloth: crouched flat, rises, the head snaps upright last
        p = base(t)
        u = k(t, (0, 0), (1.2, 1, 'out'))
        p.pos('body', 0, -14 * (1 - u), 0).rot('chest', 70 * (1 - u)).rot('head', k(t, (0, 60), (1.3, 60), (1.6, 0, 'back')))
        return p
    A['spawn'] = (spawn, 2.0, False)

    def lash(t):
        # Stitch Lash: the right forearm splits into a long bone blade and whips across: contact 0.6 s
        p = idle(t)
        g = k(t, (0, 0.001), (0.2, 1, 'out'), (0.9, 1), (1.1, 0.001))
        p.d['blade']['scale'] = (g, g, g)
        a = k(t, (0, 0), (0.45, 1, 'out'), (0.6, -1, 'in'), (1.1, 0, 'io'))
        p.rot('arm_r', -80 * abs(a), 60 * a, -20 * max(0, a)).rot('chest', 0, 25 * a, 0)
        return p
    A['attack_lash'] = (lash, 1.1, False, 0.6)

    def touch(t):
        # Soul Touch: a quick step and an open palm laid on the target: contact 0.4 s
        p = idle(t)
        a = k(t, (0, 0), (0.3, 1, 'out'), (0.4, 1.2, 'in'), (0.9, 0, 'io'))
        p.rot('arm_r', -85 * a, -10 * a, 0).rot('fore_r', 0).rot('chest', 10 * a).pos('body', 0, 0, -2 * a)
        return p
    A['attack_touch'] = (touch, 0.9, False, 0.4)

    def horde(t):
        # Transfigured Horde: both hands spread low, fingers crooked, pulling the bodies up: contact 1.0 s
        p = idle(t)
        a = k(t, (0, 0), (0.8, 1, 'out'), (1.0, 1.3, 'in'), (1.5, 0, 'io'))
        for s, sd in (('l', 1), ('r', -1)): p.rot(f'arm_{s}', -50 * a, 0, sd * 45 * a).rot(f'fore_{s}', -50 * max(0, a - 1) * 3)
        p.rot('head', -15 * a)
        return p
    A['attack_horde'] = (horde, 1.5, False, 1.0)

    def spikes(t):
        # Spike Shell: it curls in, then bone spikes burst out of its back and shoulders: contact 0.7 s
        p = idle(t)
        g = k(t, (0, 0.001), (0.6, 0.001), (0.7, 1, 'back'), (1.2, 1), (1.4, 0.001))
        p.d['spikes']['scale'] = (g, g, g)
        a = k(t, (0, 0), (0.6, 1, 'out'), (0.7, -0.5, 'in'), (1.4, 0, 'io'))
        p.rot('chest', 30 * max(0, a) - 10 * max(0, -a))
        for s, sd in (('l', 1), ('r', -1)): p.rot(f'arm_{s}', -30 * max(0, a), 0, -sd * 20 * max(0, a) + sd * 50 * max(0, -a))
        return p
    A['attack_spikes'] = (spikes, 1.4, False, 0.7)

    def spirit(t):
        # Instant Spirit Body: it folds in on itself and straightens taller: contact 0.8 s
        p = base(t)
        a = k(t, (0, 0), (0.6, 1, 'out'), (0.8, -0.3, 'in'), (1.2, 0, 'io'))
        p.scl('chest', 1 - 0.2 * max(0, a), 1 - 0.3 * max(0, a) + 0.15 * max(0, -a), 1).rot('head', 40 * max(0, a))
        for s, sd in (('l', 1), ('r', -1)): p.rot(f'arm_{s}', -40 * max(0, a), 0, -sd * 30 * max(0, a))
        return p
    A['attack_spirit'] = (spirit, 1.2, False, 0.8)

    def phase(t, big):
        p = base(t)
        a = k(t, (0, 0), (1.2, 1, 'out'), (1.5, -1, 'in'), (2.6, -0.3, 'io'))
        p.rot('chest', 35 * max(0, a) - 15 * max(0, -a)).rot('head', 30 * max(0, a) - 25 * max(0, -a), 0, 15 * max(0, a))
        for s, sd in (('l', 1), ('r', -1)): p.rot(f'arm_{s}', -20 * max(0, a) - 110 * max(0, -a), 0, sd * 50 * max(0, -a))
        if big:
            g = max(0.001, max(0, -a))
            p.d['spikes']['scale'] = (g, g, g)
        return p
    A['phase2'] = (lambda t: phase(t, False), 2.6, False, 1.5)
    A['phase3'] = (lambda t: phase(t, True), 2.6, False, 1.5)

    def death(t):
        p = base(t)
        u = common_death(p, t, fall=85, drop=-4)
        p.rot('head', 40 * u, 0, 20 * u).rot('leg_l', -40 * u).rot('shin_l', 70 * u).rot('arm_l', 0, 0, 50 * u)
        return p
    A['death'] = (death, 2.0, False)
    return m, shade, A


BOSSES = {'rootmaw': rootmaw, 'tidewyrm': tidewyrm, 'cindercrown': cindercrown, 'patchwork': patchwork}
