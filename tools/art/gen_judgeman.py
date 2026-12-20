#!/usr/bin/env python3
"""Judgeman, Deadly Sentencing's shikigami: an original design (no character's likeness). A tall faceless arbiter that
floats: layered near-black violet robes trimmed in indigo, a parchment stole hanging from the shoulders, a brass
balance scale on the chest, wide sleeves with pale bone gloves, and in place of a face a tall brass mask split by one
lit vertical seam under a brass crown band and fin. Below the waist the robe tapers and frays into hanging strips.
The gavel is part of the right hand.

Writes geo/entity/judgeman.geo.json, animations/entity/judgeman.animation.json, textures/entity/judgeman.png
(+_glowmask). Animations: float, seated, read, slam (gavel down at 0.5 s), rise (0.8 s), vanish (0.7 s).
Palette from technique/deadly_sentencing.json: dark #15121A, mid #6E5A2E, light #E8D9A8, accent #3A3480.
Usage: python3 tools/art/gen_judgeman.py"""
import math, os, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import gen_shikigami as G
from gen_shikigami import Model, Pose, S, C, hexc, mix, ramp, vnoise, track

MID = 'judgeman'
ROBE = [hexc('#0C0A12'), hexc('#15121A'), hexc('#1F1A28'), hexc('#2B2438'), hexc('#3A3150'), hexc('#4A3F64')]
TRIM = [hexc('#1C1A4A'), hexc('#2A2766'), hexc('#3A3480'), hexc('#4E48A0')]
BRASS = [hexc('#3A2C12'), hexc('#5A4620'), hexc('#6E5A2E'), hexc('#917A40'), hexc('#B89C58'), hexc('#D8C080')]
PARCH = [hexc('#A8966A'), hexc('#C4B184'), hexc('#D8C79A'), hexc('#E8D9A8'), hexc('#F4EBC8')]
BONE = [hexc('#9C9484'), hexc('#BDB4A2'), hexc('#D8D0BE'), hexc('#ECE6D8')]
WOOD = [hexc('#2A1A10'), hexc('#3E2818'), hexc('#553822'), hexc('#6E4A2E')]
SEAM = hexc('#FFE9A8')


def build():
    m = Model(MID, 128, 128)
    # lower robe: tapering layers, no legs; the hem frays into strips
    m.bone('body', 'root', (0, 20, 0))
    m.box('body', (-5.0, 15.5, -4.0), (10, 6, 8), 'robe')
    m.box('body', (-6.0, 9.5, -4.6), (12, 6, 9.2), 'robe')
    m.box('body', (-7.6, 4.5, -5.6), (15.2, 5, 11.2), 'robe_hem')
    m.box('body', (-5.2, 15.5, -4.3), (10.4, 1.2, 0.4), 'trim')         # sash front
    m.box('body', (-1.2, 4.5, -5.3), (2.4, 11, 0.4), 'trim')            # front panel
    for k, (x, z, h) in enumerate(((-6.0, -4.4, 3.5), (-3.4, -4.6, 4.5), (0.4, -4.7, 3.0), (3.2, -4.5, 4.0), (5.0, -3.8, 2.5),
                                   (5.6, 0.0, 3.5), (4.0, 3.6, 4.0), (0.6, 4.2, 3.0), (-3.0, 3.8, 4.5), (-5.8, 0.6, 3.0))):
        m.bone(f'fray_{k}', 'body', (x + 0.6, 4.5, z + 0.3))
        m.box(f'fray_{k}', (x, 4.5 - h, z), (1.4, h, 0.8 if abs(z) > 2 else 1.4), 'fray')
    # upper body
    m.bone('torso', 'body', (0, 21.5, 0))
    m.box('torso', (-5.0, 21.5, -3.2), (10, 12, 6.4), 'robe')
    m.box('torso', (-5.4, 30.5, -3.6), (10.8, 3.5, 7.2), 'robe')                 # shoulder mantle
    m.box('torso', (-5.6, 30.0, -3.8), (11.2, 0.8, 7.6), 'trim')
    m.box('torso', (-3.6, 14.0, -3.75), (2.4, 19.5, 0.5), 'stole')               # parchment stole, two bands
    m.box('torso', (1.2, 14.0, -3.75), (2.4, 19.5, 0.5), 'stole')
    m.box('torso', (-3.6, 31.0, -3.75), (7.2, 2.5, 7.5), 'stole', inflate=0.05)  # stole over the shoulders
    m.box('torso', (-1.9, 26.0, -3.95), (3.8, 3.8, 0.4), 'scales')              # the balance on the chest
    m.box('torso', (-3.2, 33.5, -3.0), (6.4, 1.6, 6.0), 'brass')                # collar
    # head: hood behind a tall brass mask, crown band, fin
    m.bone('head', 'torso', (0, 35, 0))
    m.box('head', (-3.9, 34.5, -1.4), (7.8, 9.0, 5.4), 'robe')                  # hood
    m.box('head', (-3.0, 35.0, -3.3), (6.0, 9.0, 5.8), 'mask')
    m.box('head', (-0.45, 36.0, -3.55), (0.9, 7.0, 0.3), 'seam')
    m.box('head', (-3.5, 42.6, -3.6), (7.0, 1.3, 6.6), 'brass_dark')
    m.box('head', (-0.6, 43.9, -3.0), (1.2, 3.2, 5.0), 'brass')
    # arms: wide sleeves, bone gloves; the gavel in the right hand
    for sd, ar, fr in ((1, 'arm_l', 'fore_l'), (-1, 'arm_r', 'fore_r')):
        m.bone(ar, 'torso', (sd * 6.2, 32.2, 0))
        m.box(ar, (sd * 6.2 - 2.2, 24.0, -2.2), (4.4, 9.0, 4.4), 'robe')
        m.bone(fr, ar, (sd * 6.2, 24.5, 0))
        m.box(fr, (sd * 6.2 - 2.8, 15.5, -2.8), (5.6, 9.5, 5.6), 'sleeve')
        m.box(fr, (sd * 6.2 - 2.9, 15.2, -2.9), (5.8, 1.0, 5.8), 'trim')
        m.box(fr, (sd * 6.2 - 1.2, 12.8, -1.3), (2.4, 2.8, 2.6), 'glove')
    m.bone('gavel', 'fore_r', (-6.2, 14.0, 0))
    m.box('gavel', (-6.8, 13.4, -10.5), (1.2, 1.2, 10.0), 'wood')                # handle, forward
    m.box('gavel', (-8.9, 11.6, -13.2), (5.4, 4.8, 3.6), 'brass_head')           # head across the handle end
    m.box('gavel', (-9.3, 12.0, -12.8), (0.6, 4.0, 2.8), 'brass_dark')
    m.box('gavel', (-3.7, 12.0, -12.8), (0.6, 4.0, 2.8), 'brass_dark')
    return m


def shader():
    def shade(c):
        mat, f = c.mat, c.face
        light = {'top': 0.22, 'bottom': -0.3, 'front': 0.06, 'back': -0.12, 'left': -0.03, 'right': -0.06}[f]
        n = (vnoise(c.x * .45, c.y * .45, c.z * .45, 7) - .5) * .28
        if mat in ('robe', 'robe_hem'):
            v = 0.5 + light + n
            if f == 'front' and c.cube.bone in ('body', 'torso') and abs((c.i + 0.5) - c.fw / 2) > c.fw / 2 - 1.2:
                return ramp(TRIM, 0.55 + light, c.i, c.j), None                        # indigo edging down the front
            folds = c.side and (c.i % 3 == 0)
            if folds: v -= 0.16
            if mat == 'robe_hem' and c.bottom_edge(1): return ramp(TRIM, 0.5 + light, c.i, c.j), None
            if c.cube.bone == 'head' and f == 'front': v -= 0.2
            return ramp(ROBE, v, c.i, c.j, .5), None
        if mat == 'fray':
            v = 0.4 + light + n - 0.25 * c.j / max(1, c.fh)
            if c.bottom_edge(1): return ramp(TRIM, 0.35, c.i, c.j), (70, 64, 160, 255)   # cursed-energy ends
            return ramp(ROBE, v, c.i, c.j, .5), None
        if mat == 'sleeve':
            v = 0.45 + light + n - (0.15 if c.side and c.i % 4 == 1 else 0)
            return ramp(ROBE, v, c.i, c.j, .5), None
        if mat == 'trim':
            v = 0.55 + light + n
            if c.side and (c.i + c.j) % 4 == 0: return ramp(BRASS, 0.7 + light, c.i, c.j), None   # stitched brass thread
            return ramp(TRIM, v, c.i, c.j, .4), None
        if mat == 'stole':
            v = 0.6 + light + n
            if f == 'front' and c.j % 4 == 1 and 0 < c.i < c.fw - 1: return ramp(BRASS, 0.35, c.i, c.j), None   # ruled lines
            if c.side and (c.i == 0 or c.i == c.fw - 1): v -= 0.18
            return ramp(PARCH, v, c.i, c.j, .4), None
        if mat == 'scales':
            if f == 'front':
                art = ['....', 'BBBB', '.BB.', 'B..B']
                ch = art[min(3, c.j)][min(3, c.i)]
                return (ramp(BRASS, 0.85, c.i, c.j), (216, 190, 120, 255)) if ch == 'B' else (ramp(TRIM, 0.3, c.i, c.j), None)
            return ramp(BRASS, 0.5 + light, c.i, c.j), None
        if mat == 'seam':
            return SEAM, (255, 236, 170, 255)
        if mat == 'mask':
            v = 0.55 + light + n * 0.7
            if f == 'front':
                u = (c.i + 0.5) / c.fw
                v += 0.25 * (0.5 - abs(u - 0.5))                     # a soft ridge down the middle
                if c.j in (2, 6): return ramp(BRASS, v - 0.35, c.i, c.j), None   # engraved bands
            return ramp(BRASS, v, c.i, c.j, .4), None
        if mat in ('brass', 'brass_head'):
            v = 0.62 + light + n
            if c.rim(1): v -= 0.15
            return ramp(BRASS, v, c.i, c.j, .4), None
        if mat == 'brass_dark':
            return ramp(BRASS, 0.35 + light + n, c.i, c.j, .4), None
        if mat == 'glove':
            return ramp(BONE, 0.55 + light + n, c.i, c.j, .4), None
        if mat == 'wood':
            return ramp(WOOD, 0.5 + light + (0.12 if c.i % 2 else 0) + n, c.i, c.j, .4), None
        return ramp(ROBE, 0.5 + light, c.i, c.j), None
    return shade


def anims():
    A = {}

    def hover(p, t, L=3.2, k=1.0):
        p.pos('body', 0, k * 0.9 * S(t, L), 0)
        p.rot('torso', 1.2 * k * S(t, L, 0.25))
        p.rot('head', -1.5 * k * S(t, L, 0.4), 3 * k * S(t, L * 2, 0.1), 0)
        for i in range(10):
            p.rot(f'fray_{i}', 8 * S(t, 1.6 + 0.13 * i, i * 0.17), 0, 4 * C(t, 2.1 + 0.11 * i, i * 0.3))
        p.rot('arm_l', -8 + 3 * S(t, L, 0.2), 0, -6); p.rot('fore_l', -30)
        p.rot('arm_r', -14 + 2 * S(t, L, 0.25), 0, 6); p.rot('fore_r', -38)

    def float_(t):
        p = Pose(); hover(p, t); return p
    A['float'] = (float_, 6.4, True)

    def seat_pose(p, t):
        # (Pose.rot adds up: everything below is a change on top of the hover)
        hover(p, t, 4.0, 0.4)
        p.rot('torso', 8); p.rot('head', 6)   # torso/head: + bows forward; arms: - raises forward
        p.rot('arm_l', -42, 0, 2); p.rot('fore_l', 4)
        p.rot('arm_r', -40, 0, -2); p.rot('fore_r', 10)

    def seated(t):
        p = Pose(); seat_pose(p, t); return p
    A['seated'] = (seated, 8.0, True)

    def read(t):
        # the left hand rises palm up and the head bows over it: the charge is read
        p = Pose(); seat_pose(p, t)
        k = track(t, [(0, 0), (0.5, 1, 'out'), (1.8, 1), (2.2, 0, 'io')])
        p.rot('arm_l', -22 * k, 0, -6 * k); p.rot('fore_l', -38 * k)
        p.rot('head', 14 * k, -10 * k, 0); p.rot('torso', 4 * k)
        return p
    A['read'] = (read, 2.2, False)

    def slam(t):
        # the gavel goes up (0.0-0.38 s), comes down hard at 0.5 s, the robe shudders
        p = Pose(); seat_pose(p, t)
        up = track(t, [(0, 0), (0.38, 1, 'out'), (0.46, 1), (0.5, -1, 'in'), (0.8, -0.85), (1.4, 0, 'io')])
        u, d = max(up, 0), max(-up, 0)
        # raised: the arm straight up, the gavel cocked back; struck: the arm forward and down, the wrist snaps the
        # head onto the bench
        p.rot('arm_r', -98 * u + 22 * d, 0, 6 * u); p.rot('fore_r', 20 * u + 10 * d)
        p.rot('gavel', -25 * u + 62 * d)
        p.rot('torso', -8 * u + 14 * d); p.rot('head', -6 * u + 12 * d)
        sh = track(t, [(0.5, 0), (0.52, 1), (0.9, 0)])
        p.pos('body', 0, -0.8 * sh, 0)
        return p
    A['slam'] = (slam, 1.4, False)

    def rise(t):
        p = Pose(); hover(p, t)
        k = track(t, [(0, 0), (0.8, 1, 'out')])
        p.pos('body', 0, -34 * (1 - k), 0)
        p.scl('body', 0.6 + 0.4 * k, 0.4 + 0.6 * k, 0.6 + 0.4 * k)
        p.rot('arm_l', -8 - 40 * (1 - k), 0, -30 * (1 - k)); p.rot('arm_r', -14 - 40 * (1 - k), 0, 30 * (1 - k))
        return p
    A['rise'] = (rise, 0.8, False)

    def vanish(t):
        p = Pose(); hover(p, t)
        k = track(t, [(0, 0), (0.7, 1, 'in')])
        p.pos('body', 0, -30 * k, 0)
        p.scl('body', 1 - 0.5 * k, 1 - 0.9 * k, 1 - 0.5 * k)
        return p
    A['vanish'] = (vanish, 0.7, False)
    return A


def main():
    m = build()
    G.write_entity(m, [(MID, shader())], anims())


if __name__ == '__main__':
    main()
