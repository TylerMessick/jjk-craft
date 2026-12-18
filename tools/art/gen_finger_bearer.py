#!/usr/bin/env python3
"""The Finger Bearer (Special grade boss, Detention Center): an original curse, GeckoLib geo + animations + texture and
glowmask, drawn here from cubes and painted per texel. Grotesque and asymmetric: a hunched grey-violet body sprouting
jointed fingers from its spine, four arms of different sizes (one huge knuckle-walking right arm, a lean left arm, a
stunted under-arm and a long arm growing out of its back over its head), a skull split by a vertical mouth, a cluster of
small eyes on one side and one bulging eye on the other, and a hidden second mouth across the chest (Phase 2).

Writes geo/entity/curse/finger_bearer.geo.json, animations/entity/curse/finger_bearer.animation.json,
textures/entity/curse/finger_bearer.png + _glowmask.png. Units: px, ground y = 0, faces -z, +x = its left.
Usage: python3 tools/art/gen_finger_bearer.py"""
import math, os, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import gen_shikigami as G
from gen_shikigami import Model, Pose, S, C, hexc, mix, ramp, clamp, vnoise, hash3, track, decay

MID = 'curse/finger_bearer'
LIMBS = ['arm_r', 'arm_l', 'arm_s', 'arm_b']   # limb 0..3 as FingerBearer.sever(k) names them
SPINES = ['sp%d' % k for k in range(1, 6)]


def build():
    m = Model(MID, 256, 128)
    # ---- legs: short, thick, digitigrade, clawed
    for sd, sx in ((1, 'l'), (-1, 'r')):
        th, sh, ft = 'thigh_' + sx, 'shin_' + sx, 'foot_' + sx
        m.bone(th, 'root', (sd * 6.5, 18, 3))
        m.box(th, (sd * 6.5 - 3.5, 9, -1), (7, 11, 8), 'flesh')
        m.box(th, (sd * 6.5 - (2 if sd > 0 else 3), 15, 5), (5, 5, 3), 'tumor' if sd < 0 else 'flesh')
        m.bone(sh, th, (sd * 6.5, 10, 5))
        m.box(sh, (sd * 6.5 - 2.5, 2, 3), (5, 9, 5), 'flesh')
        m.bone(ft, sh, (sd * 6.5, 2, 4))
        m.box(ft, (sd * 6.5 - 3, 0, -3), (6, 2.5, 8), 'flesh_d')
        for k in range(3):
            m.box(ft, (sd * 6.5 - 2.6 + k * 2, 0, -5), (1.2, 1.5, 2.5), 'nail')
    # ---- body: pelvis and belly, chest hunched forward (rest pitch on the chest bone)
    m.bone('body', 'root', (0, 18, 2))
    m.box('body', (-8, 14, -3), (16, 9, 11), 'flesh')
    m.box('body', (-9, 21, -6), (18, 10, 14), 'flesh')
    m.box('body', (-6.5, 18, -7), (13, 9, 2), 'flesh_d')                  # sagging gut fold
    m.box('body', (4, 24, 7), (5, 5, 3), 'tumor')
    m.bone('chest', 'body', (0, 30, 2), rot=(32, 4, 0))
    m.box('chest', (-11, 30, -8), (22, 13, 16), 'flesh')                   # rib cage
    m.box('chest', (-12, 40, -6), (24, 5, 14), 'flesh')                    # shoulders
    m.box('chest', (-16, 37, -5), (7, 9, 11), 'flesh')                     # the swollen right shoulder hump
    m.box('chest', (-15, 45, -3), (5, 3, 7), 'tumor')
    for k in range(4):                                                     # ribs pressing through the left side
        m.box('chest', (10.6, 32 + k * 2.6, -6 + k * 0.6), (1.2, 1.2, 12 - k), 'bone')
    for k in range(3):
        m.box('chest', (-11.8, 32 + k * 3, -6), (1.2, 1.2, 10), 'bone')
    m.box('chest', (-1.5, 43, 6), (3, 3, 3), 'bone')                       # vertebra knots
    m.box('chest', (-1.5, 38, 7.5), (3, 3, 2), 'bone')
    m.box('chest', (-1.5, 33, 7.5), (3, 3, 2), 'bone')
    # ---- the second mouth (Phase 2): two lip plates with teeth and a glowing maw, hidden by scale 0 until then
    m.bone('mouth2', 'chest', (0, 35.5, -8.5))
    m.box('mouth2', (-6, 33.5, -9.2), (12, 4.5, 1), 'maw')
    m.bone('mouth2_top', 'mouth2', (0, 36, -8.5))
    m.box('mouth2_top', (-7.5, 36, -10.5), (15, 3, 2.5), 'lip')
    for k in range(7):
        m.box('mouth2_top', (-6.6 + k * 1.95, 34.2 + (k % 2) * 0.6, -10.2), (1.1, 1.8 - (k % 2) * 0.6, 1.1), 'tooth')
    m.bone('mouth2_bot', 'mouth2', (0, 35, -8.5))
    m.box('mouth2_bot', (-7, 31.5, -10.5), (14, 3, 2.5), 'lip')
    for k in range(6):
        m.box('mouth2_bot', (-5.8 + k * 2.1, 34.5, -10.2), (1.1, 1.6, 1.1), 'tooth')
    # ---- spine fingers: five jointed fingers grow out of the back, curling
    spines = [((-4, 44, 4), (-30, 0, 14), 1.0), ((3, 44, 5), (-38, 0, -18), 1.1), ((-1, 40, 7.5), (-55, 0, 6), 0.9),
              ((5, 37, 7), (-62, 0, -30), 0.8), ((-6, 35, 7), (-60, 0, 34), 0.75)]
    for k, ((x, y, z), rot, s) in enumerate(spines, 1):
        b, b2 = 'sp%d' % k, 'sp%d_tip' % k
        m.bone(b, 'chest', (x, y, z), rot=rot)
        m.box(b, (x - 1, y, z - 1), (2, 7 * s, 2), 'flesh')
        m.box(b, (x - 1.3, y + 6.5 * s, z - 1.3), (2.6, 1.6, 2.6), 'flesh_d')  # knuckle
        m.bone(b2, b, (x, y + 7.5 * s, z), rot=(-35, 0, 0))
        m.box(b2, (x - 0.8, y + 7.5 * s, z - 0.8), (1.6, 6 * s, 1.6), 'flesh')
        m.box(b2, (x - 0.9, y + 13.2 * s, z - 0.9), (1.8, 1.8, 1.8), 'nail')
    # ---- head: hangs forward and off-centre; a skull split top to bottom by a vertical mouth
    m.bone('head', 'chest', (1, 44, -7), rot=(-20, -6, 4))
    m.box('head', (-5.5, 40, -20), (11, 13, 12), 'flesh')                 # skull
    m.box('head', (1, 48.5, -21.5), (6, 5, 7), 'flesh')                   # brow lump (left)
    m.box('head', (-7.5, 41, -18), (3, 7, 8), 'tumor')                    # cheek growth (right)
    m.box('head', (-3, 52.5, -17), (7, 2.5, 8), 'flesh_d')                # scalp ridge
    m.box('head', (-2, 38, -15), (4, 3, 5), 'flesh_d')                    # chin knot
    m.box('head', (-0.9, 41, -21), (1.8, 10, 1), 'maw')                   # the split, glowing
    # eyes: one bulging eye on the left brow, five small ones clustered on the right
    m.box('head', (2.6, 48.8, -22.2), (3.4, 3.4, 1.4), 'eye')
    for (ex, ey) in ((-4.6, 49.5), (-3.2, 47.2), (-5.2, 46.4), (-3.6, 51.3), (-5.6, 43.8)):
        m.box('head', (ex, ey, -20.6), (1.1, 1.1, 0.8), 'eye')
    # the two halves of the face open sideways along the vertical split
    for sd, nm in ((1, 'jaw_l'), (-1, 'jaw_r')):
        m.bone(nm, 'head', (sd * 1.0, 46, -19))
        m.box(nm, (sd * 0.6 - (0 if sd > 0 else 4.2), 39.5, -22.5), (4.2, 9, 2.5), 'flesh')
        for k in range(5):
            m.box(nm, (sd * 0.6 - (0 if sd > 0 else 1.0) + (-0.2 if sd > 0 else 0.2), 40 + k * 1.8, -22.8), (1.0, 1.0, 1.4), 'tooth')
    # two finger-horns out of the crown
    for sd, nm, rot in ((1, 'horn_l', (-25, 0, -28)), (-1, 'horn_r', (-10, 0, 40))):
        m.bone(nm, 'head', (sd * 3, 52, -14), rot=rot)
        m.box(nm, (sd * 3 - 0.9, 52, -14.9), (1.8, 6, 1.8), 'flesh')
        m.box(nm, (sd * 3 - 0.7, 57.5, -14.7), (1.4, 4, 1.4), 'flesh_d')
        m.box(nm, (sd * 3 - 0.8, 61, -14.8), (1.6, 1.4, 1.6), 'nail')
    # ---- limb 0: the huge right arm, knuckle-walking
    m.bone('arm_r', 'chest', (-13, 41, -1), rot=(-24, 0, 8))
    m.box('arm_r', (-18, 27, -4.5), (7, 15, 7), 'flesh')
    m.box('arm_r', (-19, 35, -3), (2, 5, 4), 'tumor')
    m.bone('fore_r', 'arm_r', (-14.5, 28, -1), rot=(-30, 0, 0))
    m.box('fore_r', (-18.5, 11, -5), (8, 18, 8), 'flesh')
    m.box('fore_r', (-18, 18, 2.8), (7, 6, 1), 'flesh_d')
    m.bone('hand_r', 'fore_r', (-14.5, 11, -1), rot=(34, 0, 0))
    m.box('hand_r', (-19, 5, -7), (9, 6, 9), 'flesh')
    for k in range(4):
        fb = 'fr%d' % k
        x = -18.6 + k * 2.2
        m.bone(fb, 'hand_r', (x + 0.8, 5.5, -6), rot=(18 + k * 4, 0, 0))
        m.box(fb, (x, -2, -6.8), (1.7, 8, 1.7), 'flesh')
        m.box(fb, (x - 0.1, -0.5, -7.0), (1.9, 1.5, 1.9), 'flesh_d')
        m.box(fb, (x + 0.1, -4, -6.6), (1.5, 2.2, 1.5), 'nail')
    m.box('hand_r', (-11, 6, -5.5), (2, 5, 2), 'flesh')                    # thumb
    # ---- limb 1: the lean left arm
    m.bone('arm_l', 'chest', (11.5, 41, -2), rot=(-10, 0, -10))
    m.box('arm_l', (10, 29, -4.5), (5, 13, 5), 'flesh')
    m.bone('fore_l', 'arm_l', (12.5, 29.5, -2), rot=(-38, 0, 0))
    m.box('fore_l', (10.25, 16, -4.25), (4.5, 14, 4.5), 'flesh')
    m.bone('hand_l', 'fore_l', (12.5, 16, -2))
    m.box('hand_l', (10, 12, -5), (5, 4.5, 6), 'flesh')
    for k in range(4):
        m.box('hand_l', (10.1 + k * 1.3, 4, -4.8 + (k % 2) * 0.5), (1.1, 8.5 - k * 0.6, 1.1), 'flesh')
        m.box('hand_l', (10.1 + k * 1.3, 2.4 + k * 0.6, -4.8 + (k % 2) * 0.5), (1.1, 1.8, 1.1), 'nail')
    # ---- limb 2: the stunted under-arm on the left, folded against the belly
    m.bone('arm_s', 'chest', (8, 33, -6), rot=(-50, 20, 10))
    m.box('arm_s', (6.5, 25, -7.5), (3, 9, 3), 'flesh')
    m.box('arm_s', (6, 22, -8), (4, 3.5, 4), 'flesh_d')
    for k in range(3):
        m.box('arm_s', (6.2 + k * 1.2, 18.5, -7.6), (0.9, 4, 0.9), 'flesh')
        m.box('arm_s', (6.2 + k * 1.2, 17.3, -7.6), (0.9, 1.4, 0.9), 'nail')
    # ---- limb 3: the long back arm rising over the head, claw hanging in front of the face
    m.bone('arm_b', 'chest', (2, 44, 4), rot=(-20, 0, -12))
    m.box('arm_b', (0.6, 44, 2.6), (2.8, 15, 2.8), 'flesh')
    m.box('arm_b', (0.3, 57.5, 2.3), (3.4, 2.4, 3.4), 'flesh_d')
    m.bone('fore_b', 'arm_b', (2, 58.5, 4), rot=(112, 0, 0))
    m.box('fore_b', (0.8, 58.5, 2.8), (2.4, 15, 2.4), 'flesh')
    m.bone('claw_b', 'fore_b', (2, 73, 4), rot=(40, 0, 0))
    m.box('claw_b', (0.2, 73, 2.6), (3.6, 3, 3), 'flesh')
    for k in range(3):
        m.box('claw_b', (0.3 + k * 1.2, 75.5, 3.3 - k * 0.3), (1, 7, 1), 'flesh')
        m.box('claw_b', (0.3 + k * 1.2, 82, 3.3 - k * 0.3), (1, 2.2, 1), 'nail')
    return m


# ============================================================================================ texture
FLESH = [hexc('#1D141A'), hexc('#33252E'), hexc('#4C3846'), hexc('#6A5562'), hexc('#8C7684'), hexc('#AD98A3')]
DARK = [hexc('#120B10'), hexc('#22161E'), hexc('#33232C')]
BONE = [hexc('#8C8068'), hexc('#B5A788'), hexc('#D8CCB0'), hexc('#EDE4CC')]
TUMOR = [hexc('#3A1E2A'), hexc('#5C2C3E'), hexc('#7E3E54'), hexc('#A35A70')]
NAIL = [hexc('#0A0708'), hexc('#1A1416'), hexc('#2E2428')]
LIP = [hexc('#2A0E16'), hexc('#4A1A26'), hexc('#6E2A3A')]
EYE_G = (240, 228, 120, 255)
MAW_G = (196, 40, 58, 255)
VEIN_G = (140, 22, 40, 110)


def shader():
    def shade(c):
        mat, f, x, y, z = c.mat, c.face, c.x, c.y, c.z
        light = {'top': 0.18, 'bottom': -0.3, 'front': 0.02, 'back': -0.08, 'left': -0.02, 'right': -0.05}[f]
        if mat == 'eye':
            if f == 'front':
                cx, cy = c.fw / 2, c.fh / 2
                d = math.hypot(c.i + 0.5 - cx, c.j + 0.5 - cy) / max(1, cx)
                if c.fw >= 3 and d < 0.38: return hexc('#120808'), (60, 10, 10, 255)      # pupil
                return mix(hexc('#E8E070'), hexc('#B8A040'), d), EYE_G
            return FLESH[1], None
        if mat == 'maw':
            v = vnoise(x * .8, y * .8, z * .8, 5)
            return mix(hexc('#3A0610'), hexc('#B0203A'), v), (MAW_G if f in ('front', 'top', 'bottom') else None)
        if mat == 'tooth':
            v = 0.55 + light + (vnoise(x, y, z, 6) - .5) * .4
            return ramp(BONE, v, c.i, c.j, .4), None
        if mat == 'nail':
            return ramp(NAIL, 0.5 + light * 2, c.i, c.j), None
        if mat == 'bone':
            v = 0.45 + light + (vnoise(x * .6, y * .6, z * .6, 7) - .5) * .5
            return ramp(BONE, v, c.i, c.j, .4), None
        if mat == 'lip':
            v = 0.5 + light + (vnoise(x, y, z, 8) - .5) * .5
            return ramp(LIP, v, c.i, c.j, .4), (None if f != 'front' or c.j < c.fh - 1 else (120, 20, 30, 120))
        # flesh: mottled grey-violet, darker in creases and toward the bottom of each cube, crimson veins that glow
        v = 0.5 + light + (vnoise(x * .16, y * .16, z * .16, 11) - .5) * .5 + (vnoise(x * .9, y * .9, z * .9, 12) - .5) * .12
        if c.side: v += (c.v() - 0.5) * 0.25
        pal = FLESH
        if mat == 'flesh_d': pal = DARK + FLESH[:2]; v -= 0.1
        if mat == 'tumor': pal = TUMOR
        col = ramp(pal, v, c.i, c.j, .5)
        n = vnoise(x * .22 + 3, y * .22, z * .22, 21)
        vein = abs(n - 0.5) < 0.022 and mat in ('flesh', 'tumor') and f != 'bottom'
        if vein:
            glow = hash3(int(x), int(y), int(z), 9) > 0.45
            return mix(col, hexc('#6E1424'), 0.75), (VEIN_G if glow else None)
        # pores and scabs
        if hash3(int(x * 2), int(y * 2), int(z * 2), 31) > 0.98: col = mix(col, DARK[0], 0.5)
        if c.side and c.bottom_edge() and mat != 'tumor': col = mix(col, DARK[0], 0.5)
        return col, None
    return shade


# ============================================================================================ animation
def anims():
    A = {}
    ALL_ARMS = ['arm_r', 'fore_r', 'hand_r', 'arm_l', 'fore_l', 'hand_l', 'arm_s', 'arm_b', 'fore_b', 'claw_b']

    def breathe(p, t, L=2.4, amp=1.0):
        p.scl('chest', 1 + 0.015 * amp * S(t, L), 1 + 0.02 * amp * S(t, L), 1 + 0.015 * amp * S(t, L))
        p.rot('chest', 1.5 * amp * S(t, L, 0.1))

    def spines(p, t, amp=1.0, L=1.6):
        for k, b in enumerate(SPINES):
            p.rot(b, 6 * amp * S(t, L, k * 0.17), 0, 4 * amp * C(t, L * 1.3, k * 0.23))
            p.rot(b + '_tip', -10 * amp * S(t, L, k * 0.17 + 0.2))

    def tics(p, t, L):
        # sudden head jerks: a curse's tic
        for t0, ax in ((0.35, 1), (1.45, -1)):
            k = math.exp(-((t % L - t0) / 0.05) ** 2)
            p.rot('head', -8 * k, 14 * ax * k, 10 * ax * k)

    def idle(t):
        p = Pose(); L = 2.4
        breathe(p, t, L)
        spines(p, t, 0.8)
        tics(p, t, L)
        p.rot('arm_r', 2 * S(t, L, 0.2)); p.rot('fore_r', -2 * S(t, L, 0.3))
        p.rot('arm_l', 3 * S(t, L, 0.5), 0, 2 * S(t, L, 0.1))
        p.rot('arm_s', 8 * S(t, L / 3, 0.0), 0, 6 * S(t, L / 2, 0.3))          # the stunted arm twitches
        p.rot('arm_b', 4 * S(t, L, 0.4), 0, 3 * C(t, L, 0.2)); p.rot('fore_b', 6 * S(t, L, 0.55)); p.rot('claw_b', 10 * S(t, L / 2, 0.1))
        p.rot('jaw_l', 0, -3 - 3 * S(t, L, 0.3)); p.rot('jaw_r', 0, 3 + 3 * S(t, L, 0.3))
        return p
    A['idle'] = (idle, 2.4, True)

    def walk(t, L=1.2, run=False):
        p = Pose()
        amp = 1.5 if run else 1.0
        spines(p, t, 0.6 * amp, L)
        for sd, sx, ph in ((1, 'l', 0.0), (-1, 'r', 0.5)):
            a = S(t, L, ph); up = max(0.0, -C(t, L, ph))
            p.rot('thigh_' + sx, 22 * amp * a)
            p.rot('shin_' + sx, -18 * amp * up)
            p.rot('foot_' + sx, -10 * amp * a)
        # the big arm swings forward and plants its knuckles opposite the right leg; the left arm counter-swings
        a = S(t, L, 0.5); up = max(0.0, -C(t, L, 0.5))
        p.rot('arm_r', -26 * amp * a, 0, 4 * up)
        p.rot('fore_r', 10 * amp * up)
        p.rot('hand_r', -14 * amp * up)
        p.rot('arm_l', 14 * amp * S(t, L, 0.0))
        p.rot('arm_s', 6 * S(t, L / 2))
        p.rot('arm_b', 5 * S(t, L / 2, 0.2)); p.rot('fore_b', 8 * S(t, L / 2, 0.35))
        p.pos('body', 0, -0.8 * amp * abs(C(t, L, 0)), 0)
        p.rot('body', 3 * amp * S(t, L / 2, 0.2), 4 * S(t, L, 0), 4 * amp * S(t, L, 0.0))
        p.rot('chest', 4 * amp * S(t, L / 2, 0.35), 0, -3 * S(t, L, 0.1))
        p.rot('head', -4 * S(t, L / 2, 0.45), -4 * S(t, L, 0.1))
        if run: p.rot('chest', 10)
        return p
    A['walk'] = (lambda t: walk(t), 1.2, True)
    A['run'] = (lambda t: walk(t, 0.6, True), 0.6, True)

    def spawn(t):
        p = Pose()
        u = G.ease('out', t / 1.2)
        p.pos('body', 0, -8 * (1 - u), 0)
        p.rot('chest', 40 * (1 - u)); p.rot('head', 30 * (1 - u), 0, -30 * (1 - u))
        for b in ('arm_r', 'arm_l', 'arm_b'):
            p.rot(b, 50 * (1 - u))
        p.rot('thigh_l', -50 * (1 - u)); p.rot('thigh_r', -50 * (1 - u)); p.rot('shin_l', 70 * (1 - u)); p.rot('shin_r', 70 * (1 - u))
        spines(p, t, 2 * (1 - u) + 0.5)
        return p
    A['spawn'] = (spawn, 1.2, False)

    # claw: wind back (0-0.25), rake across with contact at 0.35 s (tick 7), recover to 0.8
    def claw(t, right=True):
        p = Pose()
        k1 = track(t, [(0, 0), (0.25, 1, 'out'), (0.35, -0.2, 'in'), (0.55, -1, 'out'), (0.8, 0, 'io')])
        if right:
            p.rot('arm_r', -60 * max(0, k1) + 10 * min(0, k1), -30 * k1, 25 * k1)
            p.rot('fore_r', -30 * max(0, k1) + 20 * min(0, k1))
            p.rot('hand_r', 20 * k1)
            p.rot('chest', 0, -18 * k1, 6 * k1)
        else:
            p.rot('arm_l', -70 * max(0, k1), 30 * k1, -25 * k1)
            p.rot('fore_l', -35 * max(0, k1))
            p.rot('chest', 0, 18 * k1, -6 * k1)
        p.rot('head', 0, 10 * k1 * (1 if right else -1))
        p.rot('jaw_l', 0, -14 * abs(k1)); p.rot('jaw_r', 0, 14 * abs(k1))
        spines(p, t, 1.2)
        return p
    A['claw'] = (lambda t: claw(t, True), 0.8, False)
    A['claw_b'] = (lambda t: claw(t, False), 0.8, False)

    def crouch(p, k):
        p.pos('body', 0, -6 * k, 0)
        p.rot('thigh_l', -40 * k); p.rot('thigh_r', -40 * k); p.rot('shin_l', 55 * k); p.rot('shin_r', 55 * k)
        p.rot('foot_l', -15 * k); p.rot('foot_r', -15 * k)
        p.rot('chest', 18 * k)

    def wind(t):
        p = Pose(); k = G.ease('out', t / 0.5)
        crouch(p, k)
        p.rot('arm_r', 30 * k, 0, 20 * k); p.rot('arm_l', 30 * k, 0, -20 * k); p.rot('arm_b', -30 * k)
        p.rot('head', -22 * k); p.rot('jaw_l', 0, -18 * k); p.rot('jaw_r', 0, 18 * k)
        spines(p, t, 2.0, 0.4)
        return p
    A['pounce_wind'] = (wind, 0.6, False)

    def leap_pose(p, t, k=1.0):
        p.rot('chest', -10 * k); p.rot('head', -15 * k)
        p.rot('arm_r', -110 * k, 0, 25 * k); p.rot('fore_r', 20 * k)
        p.rot('arm_l', -110 * k, 0, -25 * k); p.rot('fore_l', 20 * k)
        p.rot('arm_s', -60 * k); p.rot('arm_b', -40 * k); p.rot('fore_b', -30 * k)
        p.rot('thigh_l', 35 * k); p.rot('thigh_r', 35 * k); p.rot('shin_l', -30 * k); p.rot('shin_r', -30 * k)
        p.rot('jaw_l', 0, -22 * k); p.rot('jaw_r', 0, 22 * k)
        spines(p, t, 1.5, 0.5)

    def pounce(t):
        p = Pose(); leap_pose(p, t, G.ease('out', t / 0.2)); return p
    A['pounce'] = (pounce, 0.3, False)
    A['airborne'] = (lambda t: (lambda p: (leap_pose(p, t), p.rot('body', 3 * S(t, 0.5)), p)[2])(Pose()), 1.0, True)

    def slam(t):
        p = Pose()
        k = track(t, [(0, 1), (0.08, 1.15, 'out'), (0.7, 0, 'io')])
        crouch(p, k)
        p.rot('arm_r', -20 * k, 0, 30 * k); p.rot('arm_l', -20 * k, 0, -30 * k)
        p.rot('hand_r', 30 * k)
        p.rot('head', 15 * k)
        spines(p, t, 2.0 * k, 0.3)
        return p
    A['slam'] = (slam, 0.7, False)

    # climbing: upright against the wall it faces, leaning in, limbs reaching up the wall in turn
    def climb_pose(p, t, L=0.8, moving=True):
        p.pos('root', 0, 0, -5)
        p.rot('body', 22)
        p.rot('chest', -30)                     # straighten the hunch so the back runs up the wall
        a = S(t, L) if moving else 0
        p.rot('arm_r', -150 + 25 * a, 0, 10); p.rot('fore_r', 40 - 20 * a); p.rot('hand_r', -40)
        p.rot('arm_l', -150 - 25 * a, 0, -10); p.rot('fore_l', 35 + 20 * a)
        p.rot('arm_s', -80 + 20 * a)
        p.rot('thigh_l', -60 + 20 * a); p.rot('thigh_r', -60 - 20 * a); p.rot('shin_l', 40); p.rot('shin_r', 40)
        spines(p, t, 1.2, L)

    def climb(t):
        p = Pose(); climb_pose(p, t); p.rot('head', -30 + 5 * S(t, 0.4)); return p
    A['climb'] = (climb, 0.8, True)

    def cling(t):
        p = Pose(); climb_pose(p, t, moving=False)
        # the head wrenches round to look back over its shoulder; the face splits open
        p.rot('head', -25 + 4 * S(t, 0.9), 150 + 6 * S(t, 1.3), 8 * S(t, 0.7))
        p.rot('jaw_l', 0, -20 - 8 * S(t, 0.45)); p.rot('jaw_r', 0, 20 + 8 * S(t, 0.45))
        p.rot('arm_b', 40 + 10 * S(t, 0.9)); p.rot('fore_b', -40)
        return p
    A['cling'] = (cling, 1.8, True)

    def hiss(t):
        p = Pose(); k = track(t, [(0, 0), (0.15, 1, 'out'), (0.6, 1), (0.8, 0, 'io')])
        p.rot('jaw_l', 0, -25 * k); p.rot('jaw_r', 0, 25 * k); p.rot('head', -10 * k)
        spines(p, t, 2.5 * k, 0.25)
        return p
    A['cling_hiss'] = (hiss, 0.8, False)

    # phase 2: rears up and claws at its own chest while the second mouth tears open, then roars hunched forward
    def phase2(t):
        p = Pose()
        rear = track(t, [(0, 0), (0.4, 1, 'out'), (1.5, 1.1), (1.75, -0.6, 'in'), (2.3, -0.4), (2.5, 0, 'io')])
        shake = math.exp(-((t - 1.1) / 0.5) ** 2)
        p.rot('body', -12 * max(rear, 0)); p.rot('chest', -30 * max(rear, 0) + 22 * min(rear, 0) + 4 * shake * S(t, 0.08))
        p.rot('head', -35 * max(rear, 0) + 20 * min(rear, 0), 6 * shake * S(t, 0.11), 10 * shake * S(t, 0.07))
        p.rot('arm_r', -60 * max(rear, 0), 0, 55 * max(rear, 0)); p.rot('fore_r', -60 * max(rear, 0))
        p.rot('arm_l', -60 * max(rear, 0), 0, -55 * max(rear, 0)); p.rot('fore_l', -60 * max(rear, 0))
        # the small arm claws at the chest; the back arm whips about
        p.rot('arm_s', -40 * max(rear, 0) + 20 * shake * S(t, 0.1))
        p.rot('arm_b', -50 * max(rear, 0) + 15 * shake * S(t, 0.13)); p.rot('fore_b', -40 * max(rear, 0))
        jaw = max(0, -rear) * 1.5 + 0.3 * max(rear, 0)
        p.rot('jaw_l', 0, -26 * jaw); p.rot('jaw_r', 0, 26 * jaw)
        spines(p, t, 1 + 2.5 * shake, 0.3)
        return p
    A['phase2'] = (phase2, 2.5, False)

    def spit(t):
        p = Pose()
        k = track(t, [(0, 0), (0.45, -0.6, 'out'), (0.6, 1, 'in'), (0.8, 0.8), (1.2, 0, 'io')])
        p.rot('chest', 18 * k); p.rot('head', -20 * max(k, 0))
        p.rot('arm_r', 20 * max(k, 0), 0, 20 * max(k, 0)); p.rot('arm_l', 20 * max(k, 0), 0, -20 * max(k, 0))
        p.rot('mouth2_top', -30 * max(k, 0)); p.rot('mouth2_bot', 25 * max(k, 0))
        spines(p, t, 1.5)
        return p
    A['spit'] = (spit, 1.2, False)

    def death(t):
        p = Pose()
        k = track(t, [(0, 0), (0.3, -0.3, 'out'), (1.1, 1, 'in'), (1.25, 0.94, 'out'), (2.5, 1)])
        p.pos('body', 0, -11 * max(k, 0), 0)
        p.rot('body', 28 * max(k, 0), 0, 12 * max(k, 0))
        p.rot('chest', 28 * max(k, 0) - 10 * min(k, 0)); p.rot('head', 30 * max(k, 0), -25 * max(k, 0), 40 * max(k, 0))
        p.rot('thigh_l', -70 * max(k, 0)); p.rot('thigh_r', -60 * max(k, 0)); p.rot('shin_l', 90 * max(k, 0)); p.rot('shin_r', 80 * max(k, 0))
        p.rot('arm_r', -40 * max(k, 0), 0, 50 * max(k, 0)); p.rot('arm_l', -50 * max(k, 0), 0, -60 * max(k, 0))
        p.rot('arm_b', 60 * max(k, 0), 0, -40 * max(k, 0)); p.rot('fore_b', -60 * max(k, 0))
        p.rot('jaw_l', 0, -30 * max(k, 0)); p.rot('jaw_r', 0, 30 * max(k, 0))
        for i, b in enumerate(SPINES):          # the back fingers curl up as it dies
            p.rot(b, 30 * max(k, 0)); p.rot(b + '_tip', -70 * max(k, 0) * (0.7 + 0.1 * i))
        return p
    A['death'] = (death, 2.5, False)

    # second mouth: hidden (scale 0) until Phase 2, then grows open and breathes
    A['mouth_shut'] = (lambda t: Pose().scl('mouth2', 0.001, 0.001, 0.001), 1.0, True)

    def mouth_open(t):
        p = Pose()
        s = track(t, [(0, 0.001), (0.15, 0.2, 'out'), (0.6, 1.2, 'out'), (0.9, 1.0, 'io'), (1.2, 1.0)])
        p.scl('mouth2', s, s, s)
        o = track(t, [(0, 0), (0.6, 1, 'out'), (1.2, 0.5, 'io')])
        p.rot('mouth2_top', -25 * o); p.rot('mouth2_bot', 20 * o)
        return p
    A['mouth_open'] = (mouth_open, 1.2, False)

    def mouth_loop(t):
        p = Pose(); L = 1.6
        o = 0.5 + 0.5 * S(t, L)
        p.rot('mouth2_top', -12 * o - 4); p.rot('mouth2_bot', 10 * o + 3)
        p.scl('mouth2', 1 + 0.04 * S(t, L, 0.25), 1 + 0.06 * S(t, L, 0.25), 1)
        return p
    A['mouth_loop'] = (mouth_loop, 1.6, True)

    # limbs: torn off (scale 0) and regrown (writhing out of the stump)
    for k, b in enumerate(LIMBS):
        A['limb%d_gone' % k] = ((lambda bb: lambda t: Pose().scl(bb, 0.001, 0.001, 0.001))(b), 1.0, True)

        def regrow(t, bb=b):
            p = Pose()
            s = track(t, [(0, 0.001), (0.3, 0.25, 'out'), (1.0, 1.12, 'out'), (1.5, 1.0, 'io')])
            p.scl(bb, s, s, s)
            w = decay(t, 0.2, 2.2)
            p.rot(bb, 25 * w * S(t, 0.3), 15 * w * C(t, 0.37), 20 * w * S(t, 0.23))
            return p
        A['limb%d_regrow' % k] = (regrow, 1.5, False)

    def face(t):
        p = Pose(); L = 3.0
        blink = math.exp(-((t - 2.2) / 0.06) ** 2)
        p.rot('jaw_l', 0, -2 * S(t, L / 2)); p.rot('jaw_r', 0, 2 * S(t, L / 2, 0.1))
        p.rot('horn_l', 3 * S(t, L, 0.2)); p.rot('horn_r', -3 * S(t, L, 0.4))
        return p
    A['face'] = (face, 3.0, True)
    return A


def main():
    m = build()
    print('cubes', len(m.cubes()))
    assert len(m.cubes()) <= 250, 'cube budget (boss 250)'
    G.write_entity(m, [(MID, shader())], anims())


if __name__ == '__main__':
    main()
