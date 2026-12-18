#!/usr/bin/env python3
"""The Jujutsu High examiner: an original NPC sorcerer (no character's likeness). A tall older proctor in a slate-grey
haori over a dark high-collared uniform and wide hakama, a white paper veil hanging from a headband over the face with a
painted red eye (glowing), a grey topknot, dark red prayer beads, talismans tucked in the sash.

Writes geo/entity/examiner.geo.json, animations/entity/examiner.animation.json, textures/entity/examiner.png (+_glowmask).
Contact frames match ExaminerEntity: strike 5/12/20 t, talisman 9 t, stomp 11 t, dash 4 t.
Usage: python3 tools/art/gen_examiner.py"""
import math, os, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import gen_shikigami as G
from gen_shikigami import Model, Pose, S, C, hexc, mix, ramp, vnoise, hash3, track

MID = 'examiner'


def build():
    m = Model(MID, 128, 128)
    for sd, sx in ((1, 'l'), (-1, 'r')):
        lg = 'leg_' + sx
        m.bone(lg, 'root', (sd * 2.2, 12, 0))
        m.box(lg, (sd * 2.2 - 2.4, 2, -2.6), (4.8, 10.5, 5.2), 'hakama')        # wide hakama leg
        m.box(lg, (sd * 2.2 - 1.6, 0.6, -1.8), (3.2, 1.6, 3.6), 'tabi')
        m.box(lg, (sd * 2.2 - 1.8, 0, -2.4), (3.6, 0.6, 4.4), 'sandal')
    m.bone('body', 'root', (0, 12, 0))
    m.box('body', (-4.3, 11, -2.4), (8.6, 3, 4.8), 'sash')                      # obi sash
    m.box('body', (-4.6, 8, -2.8), (9.2, 3.5, 5.6), 'hakama')                   # hakama top pleats
    m.box('body', (2.4, 11.5, -2.9), (1.2, 4, 0.4), 'talisman')                 # talismans tucked in the sash
    m.box('body', (3.8, 11, -2.7), (1.1, 3.6, 0.4), 'talisman')
    m.bone('torso', 'body', (0, 14, 0))
    m.box('torso', (-4, 14, -2), (8, 10, 4), 'uniform')
    m.box('torso', (-4.4, 13.5, -2.6), (8.8, 10.8, 5.2), 'haori')               # open haori over it
    m.box('torso', (-1.6, 23.5, -2.3), (3.2, 1.6, 4.4), 'uniform')              # high collar
    for k in range(9):                                                         # prayer beads
        a = -0.95 + k * 0.24
        m.box('torso', (math.sin(a) * 3.2 - 0.5, 22.6 - math.cos(a) * 3.6 + 3.2, -2.95), (1, 1, 0.6), 'bead')
    m.bone('head', 'torso', (0, 24, 0))
    m.box('head', (-3.5, 24, -3.5), (7, 7, 7), 'skin')
    m.box('head', (-3.7, 29.2, -3.7), (7.4, 2.2, 7.4), 'hair')
    m.box('head', (-1.4, 31.2, -0.2), (2.8, 2.4, 2.8), 'hair')                 # topknot
    m.box('head', (-3.75, 29.6, -3.75), (7.5, 0.8, 7.5), 'band')               # headband
    m.box('head', (-3.2, 23.8, -4.05), (6.4, 6.2, 0.4), 'veil')               # paper veil over the face
    for sd, ar, fr in ((1, 'arm_l', 'fore_l'), (-1, 'arm_r', 'fore_r')):
        m.bone(ar, 'torso', (sd * 5, 22.5, 0))
        m.box(ar, (sd * 5 - 1.5, 17, -1.5), (3, 6.5, 3), 'uniform')
        m.box(ar, (sd * 5 - 2.4, 15.5, -2.4), (4.8, 8, 4.8), 'haori')           # wide haori sleeve
        m.bone(fr, ar, (sd * 5, 17, 0))
        m.box(fr, (sd * 5 - 1.3, 11.5, -1.3), (2.6, 5.5, 2.6), 'uniform')
        m.box(fr, (sd * 5 - 1.2, 9.8, -1.4), (2.4, 2, 2.8), 'skin')             # hand
    return m


SLATE = [hexc('#22262E'), hexc('#353B46'), hexc('#4A5260'), hexc('#626B7A'), hexc('#7B8494')]
NAVY = [hexc('#0E1018'), hexc('#171B28'), hexc('#222838'), hexc('#2E3548')]
HAKAMA = [hexc('#14131A'), hexc('#1F1D28'), hexc('#2C2936'), hexc('#3A3646')]
SKIN = [hexc('#7A5A46'), hexc('#9A735A'), hexc('#B48A6C'), hexc('#C9A080')]
HAIR = [hexc('#6C6A70'), hexc('#8E8C92'), hexc('#B0AEB4'), hexc('#CFCDD2')]
PAPER = [hexc('#BDB091'), hexc('#D6CAA8'), hexc('#E8DDBD'), hexc('#F2E9CF')]
SIGIL = hexc('#A11E2C')


def shader():
    def shade(c):
        mat, f, x, y, z = c.mat, c.face, c.x, c.y, c.z
        light = {'top': 0.2, 'bottom': -0.3, 'front': 0.05, 'back': -0.1, 'left': -0.02, 'right': -0.05}[f]
        n = (vnoise(x * .5, y * .5, z * .5, 3) - .5) * .3
        if mat == 'veil':
            if f == 'front':
                # a painted eye on paper (pixel art, 6x6): black lids, red iris round a dark pupil, two red drips
                art = ['......', '.KKKK.', 'KRppRK', '.KKKK.', '..R.R.', '..R...']
                ch = art[min(5, c.j)][min(5, c.i)]
                if ch == 'K': return hexc('#1E1414'), None
                if ch == 'R': return SIGIL, (200, 36, 52, 255)
                if ch == 'p': return hexc('#3A0A10'), (90, 10, 20, 255)
            return ramp(PAPER, 0.6 + light + n, c.i, c.j, .4), None
        if mat == 'talisman':
            if f == 'front' and c.i == 1 if c.fw > 1 else False: return SIGIL, None
            return ramp(PAPER, 0.6 + light + n, c.i, c.j), (None)
        if mat == 'bead': return mix(hexc('#5A1418'), hexc('#8A2A2E'), 0.5 + light), None
        if mat == 'band': return mix(hexc('#E8E0CC'), hexc('#B8AE96'), 0.4 - light), None
        if mat == 'skin': return ramp(SKIN, 0.5 + light + n, c.i, c.j, .4), None
        if mat == 'hair': return ramp(HAIR, 0.5 + light + n + (0.1 if (c.i + c.j) % 3 == 0 else 0), c.i, c.j, .4), None
        if mat == 'tabi': return mix(hexc('#E4E0D6'), hexc('#B8B4AA'), 0.3 - light), None
        if mat == 'sandal': return mix(hexc('#B89A5A'), hexc('#6E5A30'), 0.4 - light), None
        if mat == 'sash':
            stripe = c.side and c.j in (1,)
            return (hexc('#6E1820') if stripe else ramp(NAVY, 0.4 + light + n, c.i, c.j)), None
        if mat == 'haori':
            v = 0.5 + light + n
            # a crest-like geometric emblem on the back (original: three nested diamonds)
            if f == 'back' and c.cube.bone == 'torso':
                u, w = abs((c.i + 0.5) / c.fw - 0.5), abs((c.j + 0.5) / c.fh - 0.3)
                if abs(u + w - 0.18) < 0.035 or abs(u + w - 0.09) < 0.03: return hexc('#C8CDD6'), None
            if c.side and c.bottom_edge(): v -= 0.25
            if f == 'front' and c.cube.bone == 'torso' and abs((c.i + 0.5) - c.fw / 2) < 1.6: return ramp(NAVY, 0.5 + light, c.i, c.j), None   # open front
            return ramp(SLATE, v, c.i, c.j, .5), None
        if mat == 'hakama':
            pleat = c.side and c.i % 3 == 0
            return ramp(HAKAMA, 0.45 + light + n - (0.18 if pleat else 0), c.i, c.j, .4), None
        return ramp(NAVY, 0.5 + light + n, c.i, c.j, .4), None
    return shade


def anims():
    A = {}

    def stand(p, t, L=3.0):
        p.scl('torso', 1, 1 + 0.01 * S(t, L), 1)
        p.rot('head', 1.5 * S(t, L, 0.3))

    def idle(t):
        p = Pose(); stand(p, t)
        # hands clasped behind the back
        p.rot('arm_l', 18, 0, -8); p.rot('fore_l', -40, 0, 0)
        p.rot('arm_r', 18, 0, 8); p.rot('fore_r', -40, 0, 0)
        p.rot('head', 0, 6 * S(t, 6.0), 0)
        return p
    A['idle'] = (idle, 6.0, True)

    def guard_pose(p, t, k=1.0):
        p.pos('body', 0, -1.0 * k, 0)
        p.rot('body', 0, 25 * k, 0); p.rot('torso', 6 * k, -10 * k, 0); p.rot('head', -4 * k, -15 * k, 0)
        p.rot('arm_l', -55 * k, -15 * k, -10 * k); p.rot('fore_l', -45 * k)            # lead hand open, forward
        p.rot('arm_r', -20 * k, 20 * k, 20 * k); p.rot('fore_r', -95 * k)                # rear hand at the hip
        p.rot('leg_l', -18 * k, 0, -6 * k); p.rot('leg_r', 14 * k, 0, 6 * k)

    def guard(t):
        p = Pose(); guard_pose(p, t); stand(p, t, 1.6); p.pos('body', 0, -0.3 * S(t, 1.6), 0); return p
    A['guard'] = (guard, 1.6, True)

    def walk(t, L=1.1, run=False):
        p = Pose(); a = 1.4 if run else 1.0
        p.rot('leg_l', 24 * a * S(t, L)); p.rot('leg_r', -24 * a * S(t, L))
        p.rot('arm_l', -14 * a * S(t, L)); p.rot('arm_r', 14 * a * S(t, L))
        p.rot('fore_l', -10 * a); p.rot('fore_r', -10 * a)
        p.pos('body', 0, -0.4 * a * abs(C(t, L)), 0)
        if run: p.rot('torso', 12)
        return p
    A['walk'] = (lambda t: walk(t), 1.1, True)
    A['run'] = (lambda t: walk(t, 0.66, True), 0.66, True)

    def strike(t):
        # three palm strikes: lead palm (contact 0.25 s), rear palm (0.6 s), driving double palm (1.0 s); 1.5 s total
        p = Pose(); guard_pose(p, t)
        a = track(t, [(0, 0), (0.15, -0.4, 'out'), (0.25, 1, 'in'), (0.4, 0.6), (0.5, 0)])
        b = track(t, [(0.35, 0), (0.5, -0.4, 'out'), (0.6, 1, 'in'), (0.75, 0.5), (0.85, 0)])
        c = track(t, [(0.7, 0), (0.88, -0.6, 'out'), (1.0, 1, 'in'), (1.25, 0.8), (1.5, 0, 'io')])
        p.rot('arm_l', -40 * a, 0, 0); p.rot('fore_l', 40 * a)
        p.rot('arm_r', -70 * b, -25 * b, -20 * b); p.rot('fore_r', 90 * b)
        p.rot('body', 0, -20 * a + 25 * b - 25 * c, 0)
        p.rot('arm_l', -50 * c); p.rot('fore_l', 45 * c); p.rot('arm_r', -80 * c, -20 * c, -20 * c); p.rot('fore_r', 90 * c)
        p.pos('body', 0, -1.2 * c, -1.5 * c)
        p.rot('leg_l', -15 * c); p.rot('leg_r', 20 * c)
        return p
    A['strike'] = (strike, 1.5, False)

    def dash(t):
        p = Pose(); k = track(t, [(0, 0), (0.18, 1, 'out'), (0.45, 1), (0.6, 0, 'io')])
        guard_pose(p, t)
        p.pos('body', 0, -2.2 * k, 0); p.rot('torso', 30 * k); p.rot('arm_l', 40 * k); p.rot('arm_r', 50 * k)
        p.rot('leg_l', -40 * k); p.rot('leg_r', 35 * k)
        return p
    A['dash'] = (dash, 0.6, False)

    def talisman(t):
        # right hand draws from the sash, fans three talismans and throws at 0.45 s
        p = Pose(); guard_pose(p, t, 0.6)
        d = track(t, [(0, 0), (0.2, 1, 'out'), (0.32, 1), (0.45, -1, 'in'), (0.7, -0.6), (1.5, 0, 'io')])
        p.rot('arm_r', 40 * max(d, 0) - 110 * max(-d, 0), 0, -20 * max(-d, 0)); p.rot('fore_r', -60 * max(d, 0) + 20 * max(-d, 0))
        p.rot('body', 0, 30 * max(d, 0) - 25 * max(-d, 0), 0)
        p.rot('head', -6 * max(-d, 0))
        return p
    A['talisman'] = (talisman, 1.5, False)

    def stomp(t):
        p = Pose(); guard_pose(p, t, 0.5)
        k = track(t, [(0, 0), (0.4, 1, 'out'), (0.55, -0.3, 'in'), (0.8, -0.3), (1.4, 0, 'io')])
        p.rot('leg_r', -70 * max(k, 0) + 10 * min(k, 0)); p.pos('leg_r', 0, 2 * max(k, 0), 0)
        p.pos('body', 0, 1.2 * max(k, 0) + 3 * min(k, 0), 0)
        p.rot('arm_l', -40 * max(k, 0), 0, -40 * max(k, 0)); p.rot('arm_r', -40 * max(k, 0), 0, 40 * max(k, 0))
        p.rot('torso', 10 * max(-k, 0) * 3)
        return p
    A['stomp'] = (stomp, 1.4, False)

    def flash(t):
        p = Pose(); guard_pose(p, t); k = track(t, [(0, 0), (0.1, 1), (0.3, 0)])
        p.rot('torso', 20 * k); p.pos('body', 0, -1.5 * k, 0); return p
    A['flash'] = (flash, 0.3, False)

    def bow(t):
        p = Pose(); k = track(t, [(0, 0), (0.35, 1, 'out'), (0.8, 1), (1.2, 0, 'io')])
        p.rot('torso', 32 * k); p.rot('head', 12 * k)
        p.rot('arm_l', -6 * k, 0, -4 * k); p.rot('arm_r', -6 * k, 0, 4 * k)
        return p
    A['bow'] = (bow, 1.2, False)

    def yield_(t):
        p = Pose(); k = track(t, [(0, 0), (0.6, 1, 'out'), (1.5, 1)])
        p.pos('body', 0, -4.5 * k, 0)
        p.rot('leg_l', -85 * k); p.rot('leg_r', 0, 0, 0); p.pos('leg_r', 0, 0, 2.5 * k)
        p.rot('torso', 22 * k); p.rot('head', 20 * k)
        p.rot('arm_l', -30 * k, 0, -6 * k); p.rot('fore_l', -40 * k); p.rot('arm_r', -10 * k, 0, 10 * k); p.rot('fore_r', -20 * k)
        return p
    A['yield'] = (yield_, 1.5, False)
    return A


def main():
    m = build()
    G.write_entity(m, [(MID, shader())], anims())


if __name__ == '__main__':
    main()
