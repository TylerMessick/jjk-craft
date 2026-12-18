"""Grade 2 curses (small budget: 64x64 sheet, at most 40 cubes). Original designs drawn from each name.

smile_curse     too-tall, too-thin figure whose whole face is one carved grin; arms hang past its knees
bridge_weeper   hunched drowned thing under a veil of wet hair, tears running glowing down the strands
rail_centipede  a train of rusted carriage segments on rail-spike legs, one headlamp eye
well_mouth      an old stone well whose shaft is a throat ringed with teeth; pale arms hook over the rim
doll_choir      porcelain dolls sewn into one patchwork body, every head singing
fog_tailor      a stilt-legged tailor with a pincushion head, scissor-blade hands and a coat of stitched panels
"""
import math
from ch_kit import (Model, Pose, track, S, C, decay, H, ramp_of, ramp, surface, lit, mottle, vein, glow, mix, vnoise,
                    hash3, CLEAR, mx, biped_walk, clamp, sbox)


def basic(mats, feat=None, veins=None):
    """Shader from a material table {mat: (ramp, seed, amp)}; feat(c) may return (col, glow) first.
    veins: (mats, seed, colour, glow_rgba): thin glowing cursed-energy veins over those materials."""
    def shade(c):
        if feat:
            res = feat(c)
            if res is not None:
                return res
        rm, seed, amp = mats.get(c.mat, mats['_'])
        if veins and c.mat in veins[0] and c.face != 'bottom' and vein(c, veins[1], 0.022) and vnoise(c.x / 6, c.y / 6, c.z / 6, veins[1] + 9) > 0.6:
            return veins[2], veins[3]
        return surface(c, rm, seed, amp), None
    return shade


# ====================================================================================================== Smile Curse
SKIN_SM = ramp_of('#25212b', '#423b4a', '#6c6477', '#9d94a6', '#cbc3cf')
CLOTH_SM = ramp_of('#09080b', '#141118', '#221d27', '#332b38')
TEETH = H('#f1e7c4')
GRIN_G = (255, 236, 170, 235)
MAW = H('#16050a')


def smile_curse():
    m = Model('smile_curse', 64, 64)
    m.bone('body', 'root', (0, 21, 0))
    m.box('body', (-3, 18, -2), (6, 4, 4), 'cloth')                               # pelvis wrap
    m.bone('chest', 'body', (0, 22, 0), rot=(14, 0, -4))
    m.box('chest', (-4, 22, -2.5), (8, 10, 5), 'skin')                           # ribbed torso
    m.box('chest', (-1, 29, 1.5), (2, 3, 2), 'skin')                             # spine knob
    m.box('chest', (-1, 25, 2), (2, 3, 2), 'skin')
    m.bone('neck', 'chest', (0, 31, 0), rot=(12, 0, 0))
    m.box('neck', (-1, 31, -1.5), (2, 4, 3), 'skin')
    m.bone('head', 'neck', (0, 34, -1), rot=(-6, 0, 16))
    m.box('head', (-4.5, 36, -6), (9, 7, 8), 'face', tag='head')                 # cranium + upper face
    m.bone('jaw', 'head', (0, 36, 1))
    m.box('jaw', (-4, 33, -5.5), (8, 3, 7), 'jaw', tag='jaw')                    # lower half of the grin
    for sd, s in ((1, 'l'), (-1, 'r')):
        m.bone('arm_' + s, 'chest', (sd * 4.5, 30.5, 0), rot=(0, 0, -sd * 6))
        m.box('arm_' + s, (mx(sd, 4, 2), 19, -1), (2, 12, 2), 'skin')
        m.bone('fore_' + s, 'arm_' + s, (sd * 5, 19.5, 0), rot=(-10, 0, 0))
        m.box('fore_' + s, (mx(sd, 4.25, 1.5), 7, -0.75), (1.5, 13, 1.5), 'skin')
        m.bone('hand_' + s, 'fore_' + s, (sd * 5, 7, 0))
        m.box('hand_' + s, (mx(sd, 3.5, 3), 5, -1.5), (3, 3, 3), 'skin')
        for k, dz in enumerate((-1.5, 0, 1.5)):
            m.box('hand_' + s, (mx(sd, 4.5 + (0.6 if k == 1 else 0), 1), -1 + (0 if k == 1 else 1), dz - 0.5), (1, 6 if k == 1 else 5, 1), 'claw')
        m.bone('leg_' + s, 'body', (sd * 1.8, 19, 0))
        m.box('leg_' + s, (mx(sd, 0.6, 2.5), 9, -1.25), (2.5, 10, 2.5), 'skin')
        m.bone('shin_' + s, 'leg_' + s, (sd * 1.8, 9.5, 0))
        m.box('shin_' + s, (mx(sd, 0.8, 2), 1, -1), (2, 9, 2), 'skin')
        m.box('shin_' + s, (mx(sd, 0.5, 3), 0, -3), (3, 1.5, 4), 'skin')       # long flat foot
    for k, (x, ln) in enumerate(((-2.5, 7), (0.2, 9), (2, 6))):                  # tattered wrap strips
        m.box('body', (x, 18 - ln, -2.2 + k * 0.3), (1.5, ln, 1), 'cloth', rot=(6 - k * 5, 0, (k - 1) * 6), pivot=(x, 18, -2))

    def feat(c):
        if c.cube.tag == 'head' and c.face == 'front':
            ax = abs(c.x)
            # pinprick eyes high on the brow, a corner grin starting at the bottom edge and curling up the cheeks
            if 39.2 < c.y < 40.4 and 1.6 < ax < 2.6:
                return H('#fff4d6'), GRIN_G
            up = 36 + max(0.0, ax - 1.5) * 0.55
            if c.y < up + 0.9 and ax < 4.4:
                if c.y < up:
                    tooth = int(math.floor(c.x + 10)) % 2 == 0
                    return (TEETH if tooth else MAW), (GRIN_G if tooth else (150, 30, 40, 120))
                return H('#2b2130'), None                                       # lip line
            v = lit(c) + mottle(c, 41, 2.0, 0.18) - (0.15 if c.y > 41.5 else 0)
            return ramp(SKIN_SM, v, c.i, c.j, .4), None
        if c.cube.tag == 'jaw' and c.face in ('front', 'left', 'right'):
            ax = abs(c.x) if c.face == 'front' else 4
            if c.face == 'front' or c.z < -2.5:
                top = 35.2 - (0.6 if ax > 3 else 0)
                if c.y > top:
                    tooth = int(math.floor((c.x if c.face == 'front' else c.z) + 10)) % 2 == 1
                    return (TEETH if tooth else MAW), (GRIN_G if tooth else (150, 30, 40, 120))
        if c.mat == 'claw':
            v = 0.3 + 0.5 * (c.y + 1) / 6
            return ramp(ramp_of('#1b1620', '#3a3240', '#8a7f8f', '#d8cdd8'), v, c.i, c.j, .3), None
        if c.mat == 'skin' and c.face == 'front' and c.cube.bone == 'chest' and c.y < 31 and int(c.y) % 2 == 0 and abs(c.x) > 0.8:
            return ramp(SKIN_SM, lit(c) - 0.35, c.i, c.j), None                  # rib shadows
        return None
    shade = basic({'skin': (SKIN_SM, 7, 0.22), 'face': (SKIN_SM, 8, 0.18), 'jaw': (SKIN_SM, 9, 0.18), 'cloth': (CLOTH_SM, 3, 0.3),
                   '_': (SKIN_SM, 1, 0.2)}, feat, (('skin',), 17, H('#6b5a90'), (190, 150, 255, 150)))

    A = {}

    def stance(p):
        p.rot('arm_l', 0, 0, 0).rot('arm_r', 0, 0, 0)
        return p

    def idle(t):
        p = stance(Pose())
        p.rot('chest', 2 * S(t, 3.2), 0, 2 * S(t, 6.4))
        p.rot('head', 3 * S(t, 3.2, 0.2), 0, 6 * S(t, 6.4, 0.3) + (8 if (t % 3.2) > 2.9 else 0))   # a tic
        p.rot('arm_l', 4 * S(t, 3.2, 0.1)).rot('arm_r', 4 * S(t, 3.2, 0.6))
        p.rot('jaw', 3 + 3 * max(0, S(t, 1.6)))
        return p
    A['idle'] = (idle, 6.4, True)

    def walk(t):
        p = biped_walk(Pose(), t, 0.55, 22, 34, 10, 0.9, shins=('shin_l', 'shin_r'), arms=('arm_l', 'arm_r'))
        p.rot('head', 0, 0, 4 * S(t, 0.55))
        return p
    A['walk'] = (walk, 0.55, True)

    def run(t):
        p = biped_walk(Pose(), t, 0.5, 34, 50, 6, 1.4)
        p.rot('chest', 16).rot('head', -14)
        p.rot('arm_l', 25).rot('arm_r', 25)                                      # arms trail back
        p.rot('jaw', 14)
        return p
    A['run'] = (run, 0.5, True)

    def spawn(t):
        p = Pose()
        u = track(t, [(0, 0), (0.7, 1, 'out')])
        p.pos('body', 0, -18 * (1 - u), 0)
        p.rot('chest', 50 * (1 - u)).rot('head', -30 * (1 - u), 0, 30 * (1 - u))
        p.rot('arm_l', -60 * (1 - u)).rot('arm_r', -60 * (1 - u))
        return p
    A['spawn'] = (spawn, 1.0, False)

    def bite(t):
        # antic: rear back, jaw unhinges; contact at 0.45 s: the head darts forward and the grin snaps shut
        p = Pose()
        p.rot('chest', track(t, [(0, 0), (0.3, -14, 'out'), (0.45, 34, 'in'), (0.8, 10, 'io'), (1.0, 0)]))
        p.rot('head', track(t, [(0, 0), (0.3, 10), (0.45, -16, 'in'), (1.0, 0)]))
        p.rot('jaw', track(t, [(0, 0), (0.3, 55, 'out'), (0.45, 0, 'in'), (0.6, 8), (1.0, 2)]))
        for s in ('l', 'r'):
            p.rot('arm_' + s, track(t, [(0, 0), (0.3, -30), (0.45, -70, 'in'), (1.0, 0)]))
        return p
    A['attack_bite'] = (bite, 1.0, False, 0.45)

    def reach(t):
        # the right arm unfolds to full length in a low sweep; contact at 0.5 s
        p = Pose()
        p.rot('arm_r', track(t, [(0, 0), (0.3, 30, 'out'), (0.5, -95, 'in'), (0.75, -80), (1.1, 0, 'io')]),
              track(t, [(0, 0), (0.3, 30), (0.5, -25, 'in'), (1.1, 0)]), 0)
        p.rot('fore_r', track(t, [(0, 0), (0.3, -60), (0.5, 0, 'in'), (1.1, 0)]))
        p.rot('chest', track(t, [(0, 0), (0.3, -6), (0.5, 22, 'in'), (1.1, 0)]), track(t, [(0, 0), (0.3, -20), (0.5, 20, 'in'), (1.1, 0)]))
        p.rot('jaw', track(t, [(0, 0), (0.5, 20), (1.1, 0)]))
        return p
    A['attack_reach'] = (reach, 1.1, False, 0.5)

    def appear(t):
        # arrives folded in a crouch behind its prey and unfolds upward, grin first
        p = Pose()
        u = track(t, [(0, 0), (0.6, 1, 'out')])
        p.pos('body', 0, -9 * (1 - u), 0)
        p.rot('chest', 60 * (1 - u)).rot('head', -50 * (1 - u), 0, -20 * (1 - u))
        p.rot('jaw', track(t, [(0, 30), (0.6, 10)]))
        p.rot('leg_l', -60 * (1 - u)).rot('leg_r', -60 * (1 - u)).rot('shin_l', 100 * (1 - u)).rot('shin_r', 100 * (1 - u))
        return p
    A['appear'] = (appear, 0.6, False)

    def stare(t):
        # held still while watched: only the head creaks a few degrees further over, jaw widening
        p = Pose()
        p.rot('head', 0, 0, track(t, [(0, 0), (1.5, 16, 'io')]))
        p.rot('jaw', track(t, [(0, 4), (1.5, 18, 'io')]))
        return p
    A['stare'] = (stare, 1.5, False)

    def death(t):
        p = Pose()
        u = track(t, [(0, 0), (0.9, 1, 'in2')])
        p.rot('body', -80 * u)
        p.pos('body', 0, -6 * u, 4 * u)
        p.rot('head', 0, 0, 40 * u).rot('jaw', 60 * u)
        p.rot('arm_l', -40 * u).rot('arm_r', -70 * u)
        return p
    A['death'] = (death, 1.0, False)
    return m, shade, A


# ====================================================================================================== Bridge Weeper
SKIN_BW = ramp_of('#1d2a33', '#2f4552', '#4c6b78', '#7895a0', '#a9c3c9')
HAIR_BW = ramp_of('#050807', '#0b1311', '#142420', '#1f3530')
ROBE_BW = ramp_of('#0b1014', '#16202a', '#24333f', '#364a58')
TEAR_C, TEAR_G = H('#6fd8ea'), (120, 225, 255, 190)


def bridge_weeper():
    m = Model('bridge_weeper', 64, 64)
    m.bone('body', 'root', (0, 14, 0))
    m.box('body', (-4.5, 0, -3.5), (9, 14, 7), 'robe')                              # sodden robe (it drifts, no feet)
    m.bone('chest', 'body', (0, 14, 1), rot=(32, 0, 0))
    m.box('chest', (-5, 14, -3), (10, 11, 7), 'skin')                            # bloated hunched torso
    m.box('chest', (-4.5, 18, 3.5), (9, 7, 2), 'skin')                           # hump
    m.box('chest', (-1, 22, -4.5), (2, 3, 2), 'rope')                            # noose knot at the throat
    m.box('chest', (-0.5, 9, -4.5), (1, 13, 1), 'rope')                          # its broken rope
    m.box('chest', (-2.5, 6, -5), (5, 3, 1.5), 'plank')                          # a splintered bridge plank tied on
    m.bone('head', 'chest', (0, 25, -1), rot=(-20, 0, 0))
    m.box('head', (-3.5, 24, -6.5), (7, 7, 7), 'skin')
    m.bone('hair', 'head', (0, 32, -7))
    for k, (x, ln, rz) in enumerate(((-4.5, 13, 4), (-2.3, 17, 1), (-0.1, 16, -1), (2.1, 12, -4))):   # wet strands over the face
        m.box('hair', (x, 32 - ln, -8 + (k % 2) * 0.4), (2.4, ln, 1), 'hair', tag='veil', rot=(-4, 0, rz), pivot=(x + 1.2, 32, -7.5))
    m.box('hair', (-4.5, 31, -7.5), (9, 2, 8), 'hair')
    L = {}
    for sd, s in ((1, 'l'), (-1, 'r')):
        sbox(m, sd, 'hs', L, 'hair', (mx(sd, 4, 1), 18, -7.5), (1, 14, 5), 'hair')
        m.bone('arm_' + s, 'chest', (sd * 5.5, 23, -1), rot=(-25, 0, -sd * 12))
        sbox(m, sd, 'a', L, 'arm_' + s, (mx(sd, 4.5, 2.5), 12, -2.25), (2.5, 11, 2.5), 'skin')
        m.bone('fore_' + s, 'arm_' + s, (sd * 5.75, 12.5, -1), rot=(-15, 0, 0))
        sbox(m, sd, 'f', L, 'fore_' + s, (mx(sd, 4.75, 2), 1, -2), (2, 12, 2), 'skin')
        sbox(m, sd, 'h', L, 'fore_' + s, (mx(sd, 4.25, 3), -3, -2.5), (3, 4, 3), 'skin', tag='hand')
        m.box('fore_' + s, (mx(sd, 4.5, 1), -6, -2.5), (1, 3, 1), 'nail')
        m.box('fore_' + s, (mx(sd, 6, 1), -5, -1), (1, 2, 1), 'nail')
    for k, x in enumerate((-4, -1, 2.5)):                                          # dripping weed strands from the hem
        m.box('body', (x, -0.01, -4.8 + k), (1, 4, 1), 'hair', rot=(0, 0, 0), pivot=(x, 3, -4))

    def feat(c):
        if c.mat == 'hair':
            # tears: three glowing streams running down the veil from the hidden eyes, broken into drops
            if c.cube.tag == 'veil' and c.face == 'front':
                ox = c.cube.origin[0]
                if ox in (-2.3, -0.1) and c.i == (1 if ox < -1 else 0) and c.y < 29 and int(c.y) % 6 != 2:
                    return TEAR_C, TEAR_G                                       # a tear track down the strand
                if 28.6 < c.y < 29.8 and c.i == (1 if ox < -1 else 0) and ox in (-2.3, -0.1):
                    return H('#e9fdff'), (200, 250, 255, 255)                   # an eye-glint between the strands
            st = vnoise(c.x * 1.6, c.y / 5, c.z * 1.6, 5)
            return ramp(HAIR_BW, lit(c, 0.1) * 0.7 + (st - 0.5) * 0.7, c.i, c.j, .3), None
        if c.mat == 'rope':
            return ramp(ramp_of('#2b2216', '#4a3a24', '#6f5a38'), 0.4 + (0.3 if (c.i + c.j) % 2 else 0), c.i, c.j), None
        if c.mat == 'plank':
            return ramp(ramp_of('#1e1710', '#3a2c1e', '#59452e'), lit(c) + (0.2 if c.j % 2 else -0.1), c.i, c.j), None
        if c.mat == 'nail':
            return H('#cfd9cf'), None
        if c.mat == 'robe' and c.side and c.cube.tag != 'hem' and abs(c.x % 3) < 0.5 and c.face in ('front', 'back'):
            return ramp(ROBE_BW, 0.05, c.i, c.j), None                          # deep wet folds
        if c.mat == 'robe' and c.face != 'top' and vnoise(c.x / 2, c.y / 2, c.z / 2, 77) > 0.68:
            return H('#20372d'), None                                           # river weed
        return None
    shade = basic({'skin': (SKIN_BW, 21, 0.25), 'robe': (ROBE_BW, 22, 0.25), '_': (SKIN_BW, 2, 0.2)}, feat,
                  (('skin',), 23, H('#4fd6e8'), (110, 230, 255, 150)))

    A = {}

    def idle(t):
        p = Pose()
        sob = max(0, S(t, 2.4)) ** 3
        p.rot('chest', 4 * sob, 0, 2 * S(t, 4.8)).pos('chest', 0, 0.8 * sob, 0)
        p.rot('head', 6 * sob).rot('hair', -2 * S(t, 2.4, 0.2))
        for s, ph in (('l', 0), ('r', 0.3)):
            p.rot('arm_' + s, 4 * S(t, 4.8, ph)).rot('fore_' + s, 6 * S(t, 2.4, ph))
        p.pos('body', 0, 0.5 * S(t, 4.8), 0)
        return p
    A['idle'] = (idle, 4.8, True)

    def walk(t):
        # drifts like something carried by a current: a slow surge forward and back, arms dragging behind
        p = Pose()
        p.pos('body', 0, 0.6 * abs(S(t, 2.0)), 0).rot('body', 4 * S(t, 2.0, 0.25), 6 * S(t, 4.0), 0)
        for s, ph in (('l', 0), ('r', 0.5)):
            p.rot('arm_' + s, 18 + 6 * S(t, 2.0, ph)).rot('fore_' + s, 10)
        p.rot('hair', 4 + 3 * S(t, 2.0, 0.3))
        return p
    A['walk'] = (walk, 4.0, True)

    def run(t):
        p = Pose()
        p.rot('body', 14 + 3 * S(t, 0.8)).pos('body', 0, 0.8 * abs(S(t, 0.8)), 0)
        p.rot('chest', 18)
        for s, ph in (('l', 0), ('r', 0.5)):
            p.rot('arm_' + s, -40 + 30 * S(t, 0.8, ph)).rot('fore_' + s, -20)
        p.rot('hair', 14)
        return p
    A['run'] = (run, 0.8, True)

    def spawn(t):
        p = Pose()
        u = track(t, [(0, 0), (0.85, 1, 'out')])
        p.pos('body', 0, -16 * (1 - u), 0).rot('chest', 40 * (1 - u))
        p.rot('arm_l', -90 * (1 - u)).rot('arm_r', -90 * (1 - u))                # hauls itself up over an edge
        return p
    A['spawn'] = (spawn, 1.0, False)

    def drag(t):
        # both arms lunge out low and haul back: contact at 0.6 s on the grab
        p = Pose()
        reach = track(t, [(0, 0), (0.35, -0.3), (0.6, 1, 'in'), (0.85, 1), (1.3, 0, 'io')])
        for s in ('l', 'r'):
            p.rot('arm_' + s, -85 * reach, 0, 0).rot('fore_' + s, -10 * reach)
        p.rot('chest', 18 * reach)
        p.pos('body', 0, 0, -4 * max(0, reach))
        return p
    A['attack_drag'] = (drag, 1.3, False, 0.6)

    def wail(t):
        # head thrown back, hair parting; contact at 0.5 s when the scream breaks
        p = Pose()
        p.rot('head', track(t, [(0, 0), (0.35, 20), (0.5, -45, 'in'), (1.1, -40), (1.5, 0, 'io')]))
        p.rot('hair', track(t, [(0, 0), (0.5, -35, 'in'), (1.1, -30), (1.5, 0)]))
        p.rot('chest', track(t, [(0, 0), (0.35, 10), (0.5, -20, 'in'), (1.5, 0)]))
        for s, sd in (('l', 1), ('r', -1)):
            p.rot('arm_' + s, track(t, [(0, 0), (0.5, -30), (1.5, 0)]), 0, -sd * track(t, [(0, 0), (0.5, 40, 'in'), (1.5, 0)]))
        return p
    A['attack_wail'] = (wail, 1.5, False, 0.5)

    def weep(t):
        # buries its face in its hands and sobs: the flood spreads at 0.7 s
        p = Pose()
        u = track(t, [(0, 0), (0.4, 1, 'out'), (1.6, 1), (2.0, 0, 'io')])
        sob = max(0, S(t, 0.5)) * u
        p.rot('chest', 14 * u + 5 * sob).rot('head', 20 * u)
        for s, sd in (('l', 1), ('r', -1)):
            p.rot('arm_' + s, -70 * u, 0, sd * 10 * u).rot('fore_' + s, -60 * u)
        return p
    A['weep'] = (weep, 2.0, False, 0.7)

    def death(t):
        p = Pose()
        u = track(t, [(0, 0), (1.0, 1, 'in2')])
        p.pos('body', 0, -12 * u, 0).rot('chest', 30 * u).rot('head', 30 * u)
        p.rot('arm_l', -40 * u).rot('arm_r', -40 * u)
        return p
    A['death'] = (death, 1.0, False)
    return m, shade, A


# ====================================================================================================== Rail Centipede
RUST = ramp_of('#1c0f0b', '#3a1d13', '#5e2f1b', '#87472a', '#b0693f')
IRON = ramp_of('#0d0e11', '#1c1e23', '#2f3238', '#474b52')
LAMP_C, LAMP_G = H('#ffe7a3'), (255, 210, 110, 255)
WIN_G = (230, 220, 120, 200)
SEGS = 5


def rail_centipede():
    m = Model('rail_centipede', 64, 64)
    m.bone('body', 'root', (0, 8, -14))
    m.bone('head', 'body', (0, 8, -14))
    m.box('head', (-4.5, 3, -24), (9, 9, 10), 'iron', tag='headcar')             # the lead car / skull
    m.box('head', (-2, 6, -25.5), (4, 4, 2), 'lamp')                             # single headlamp eye
    m.box('head', (-4, 11, -22), (8, 2, 7), 'rust')                              # brow plate
    m.bone('jaw', 'head', (0, 4, -20))
    m.box('jaw', (-4, 1, -25), (8, 3, 6), 'wheel', tag='jaw')                    # grinding wheel jaw
    m.box('jaw', (-3.5, 0, -26), (7, 2, 2), 'wheel', tag='cow')                  # cowcatcher teeth
    prev = 'head'
    L = {}

    def shared(key, bone, origin, size, mat, sd=1, **kw):
        if key in L:
            return m.box(bone, origin, size, mat, share=L[key], mirror=sd < 0, **kw)
        L[key] = m.box(bone, origin, size, mat, **kw)
        return L[key]
    for k in range(SEGS):
        z0 = -14 + k * 9
        b = f'seg{k}'
        m.bone(b, prev, (0, 8, z0))
        sz = 8 - (1 if k >= 3 else 0)
        shared(f'car{sz}', b, (-sz / 2, 3.5, z0), (sz, 7, 8), 'rust', tag='car')
        shared(f'roof{sz}', b, (-sz / 2 - 0.5, 10, z0 + 0.5), (sz + 1, 1.5, 7), 'iron')        # roof plate
        for sd, s in ((1, 'l'), (-1, 'r')):
            lb = f'leg{k}_{s}'
            m.bone(lb, b, (sd * sz / 2, 5, z0 + 4), rot=(0, 0, sd * -30))
            shared('legh', lb, (mx(sd, sz / 2, 6), 4.5, z0 + 3.5), (6, 1, 1), 'iron', sd)       # rail-spike leg reaching out...
            shared('legv', lb, (mx(sd, sz / 2 + 5, 1), -2, z0 + 3.5), (1, 7, 1), 'spike', sd)   # ...and stabbing down
        prev = b
    m.box(prev, (-1, 5, -14 + SEGS * 9), (2, 2, 4), 'iron')                      # coupling tail

    def feat(c):
        if c.mat == 'lamp':
            if c.face == 'front':
                ring = abs(c.x) > 1.3 or c.y < 6.6 or c.y > 9.4
                return (H('#b07a2a') if ring else LAMP_C), (None if ring else LAMP_G)
            return ramp(IRON, lit(c), c.i, c.j), None
        if c.cube.tag == 'headcar' and c.face == 'front':
            # a grille of a face around the lamp: vertical slats with dim amber behind
            if c.y < 6 and int(c.x + 10) % 2 == 0:
                return H('#3d1a0c'), (255, 140, 60, 120)
        if c.mat == 'wheel':
            if c.face in ('left', 'right', 'front'):
                d = math.hypot(c.z + 22.5 if c.face != 'front' else 0, c.y - 2.5)
                if c.cube.tag == 'cow' or c.face == 'front':
                    return (H('#d9d2c4') if c.i % 2 == 0 else H('#2c1d17')), ((255, 160, 90, 110) if c.i % 2 else None)
                return (H('#c9b9a0') if d < 1 else ramp(IRON, 0.6 if int(d * 2) % 2 else 0.3, c.i, c.j)), None
            return ramp(IRON, lit(c), c.i, c.j), None
        if c.mat == 'spike':
            return ramp(ramp_of('#2a2c30', '#5a5e66', '#a0a5ad'), 0.2 + 0.7 * (c.y + 2) / 7, c.i, c.j), None
        if c.cube.tag == 'car' and c.face in ('left', 'right'):
            # a row of lit carriage windows, one of them showing a face pressed to the glass
            u = (c.z - c.cube.origin[2])
            if 6.5 < c.y < 9 and 1 < u < 7 and int(u) % 3 != 0:
                face = (int(u) == 4 and hash3(int(c.cube.origin[2]), int(c.x > 0), 3) > 0.5)
                return (H('#f1f0c4') if not face else H('#7d1f22')), WIN_G
            if c.y < 4.6:
                return ramp(IRON, 0.25, c.i, c.j), None
        return None
    shade = basic({'rust': (RUST, 31, 0.3), 'iron': (IRON, 32, 0.25), '_': (RUST, 3, 0.2)}, feat,
                  (('rust',), 33, H('#ffb35c'), (255, 170, 80, 140)))

    A = {}
    LEGS = [(f'leg{k}_{s}', k, sd) for k in range(SEGS) for s, sd in (('l', 1), ('r', -1))]

    def legs(p, t, L, amp, lift):
        for b, k, sd in LEGS:
            ph = k * 0.18 + (0.5 if sd < 0 else 0)
            p.rot(b, 0, amp * S(t, L, ph), sd * -lift * max(0, C(t, L, ph)))

    def undulate(p, t, L, amp, wave=0.16):
        for k in range(SEGS):
            p.rot(f'seg{k}', 0, amp * S(t, L, -k * wave), 0)

    def idle(t):
        p = Pose()
        legs(p, t, 2.4, 4, 4)
        undulate(p, t, 4.8, 4)
        p.rot('jaw', 6 + 6 * max(0, S(t, 1.2)))
        p.rot('head', 3 * S(t, 4.8, 0.3))
        return p
    A['idle'] = (idle, 4.8, True)

    def walk(t):
        p = Pose()
        legs(p, t, 0.3, 18, 18)
        undulate(p, t, 1.2, 8)
        p.pos('body', 0, 0.4 * S(t, 0.3), 0)
        return p
    A['walk'] = (walk, 1.2, True)

    def run(t):
        # the charge: head down, legs a blur, the train straightened behind it
        p = Pose()
        legs(p, t, 0.125, 26, 22)
        undulate(p, t, 0.5, 2)
        p.rot('head', 8).rot('jaw', 25)
        p.pos('body', 0, 0.6 * S(t, 0.125), 0)
        return p
    A['run'] = (run, 0.5, True)

    def spawn(t):
        p = Pose()
        u = track(t, [(0, 0), (0.8, 1, 'out')])
        p.pos('body', 0, -10 * (1 - u), 0).rot('head', -30 * (1 - u))
        legs(p, t, 0.4, 20 * (1 - u), 16 * (1 - u))
        return p
    A['spawn'] = (spawn, 1.0, False)

    def rear(t):
        # telegraph before the charge: the front cars rear up, lamp swinging onto the target, then crash down
        p = Pose()
        u = track(t, [(0, 0), (0.6, 1, 'out'), (1.0, 1), (1.2, 0, 'in')])
        p.rot('head', -35 * u).rot('seg0', 28 * u).rot('seg1', 7 * u)
        p.rot('jaw', 30 * u)
        legs(p, t, 0.3, 14 * u, 25 * u)
        return p
    A['rear'] = (rear, 1.2, False, 1.15)

    def bite(t):
        p = Pose()
        p.rot('head', track(t, [(0, 0), (0.3, -30, 'out'), (0.45, 18, 'in'), (0.9, 0, 'io')]))
        p.rot('jaw', track(t, [(0, 0), (0.3, 45, 'out'), (0.45, 0, 'in'), (0.9, 6)]))
        p.rot('seg0', track(t, [(0, 0), (0.3, 30), (0.45, -18, 'in'), (0.9, 0)]))
        return p
    A['attack_bite'] = (bite, 0.9, False, 0.45)

    def derail(t):
        # crashed into terrain: the front cars buckle sideways, the tail whips, then it lies twitching (stunned)
        p = Pose()
        u = track(t, [(0, 0), (0.25, 1, 'out')])
        for k in range(SEGS):
            p.rot(f'seg{k}', 0, (24 if k % 2 == 0 else -28) * u * (1 + 0.6 * decay(t, 0.25, 3) * S(t, 0.2, k * 0.2)), 12 * u if k < 2 else 0)
        p.rot('head', 25 * u, -20 * u, 30 * u)
        p.pos('body', 0, -2 * u, 0)
        for b, k, sd in LEGS:
            p.rot(b, 0, 0, sd * 20 * u * S(t, 0.15, k * 0.3))
        return p
    A['derail'] = (derail, 3.0, False)

    def death(t):
        p = Pose()
        u = track(t, [(0, 0), (1.0, 1, 'in2')])
        p.rot('body', 0, 0, 90 * u).pos('body', 0, -3 * u, 0)
        for k in range(SEGS):
            p.rot(f'seg{k}', 0, 10 * u * (1 if k % 2 else -1), 0)
        return p
    A['death'] = (death, 1.0, False)
    return m, shade, A


# ====================================================================================================== Well Mouth
STONE = ramp_of('#16171a', '#2a2b2f', '#43454a', '#62646a', '#878990')
MOSS = H('#2c3d24')
ARM_WM = ramp_of('#3a3430', '#5e5550', '#8b807a', '#b8aca3', '#ddd2c8')
WOOD = ramp_of('#1b130c', '#33241a', '#4f3a28', '#6c533b')
THROAT_G = (190, 30, 40, 220)


def well_mouth():
    m = Model('well_mouth', 64, 64)
    m.bone('body', 'root', (0, 0, 0))
    m.bone('well', 'body', (0, 0, 0))
    L = {}
    for k, (x, z, w, d) in enumerate(((-6, -6, 12, 2), (-6, 4, 12, 2), (-6, -4, 2, 8), (4, -4, 2, 8))):    # four stone walls
        key = 'wf' if k < 2 else 'ws'
        if key in L:
            m.box('well', (x, 1, z), (w, 10, d), 'stone', share=L[key], mirror=True)
        else:
            L[key] = m.box('well', (x, 1, z), (w, 10, d), 'stone')
    m.box('well', (-6.5, 10, -6.5), (13, 2, 13), 'rim', tag='rim')               # rim cap (hole is painted dark)
    m.box('well', (-4, 1.2, -4), (8, 1, 8), 'throat', tag='throat')               # the throat far down
    for k, (x, z, w, d, rx, rz) in enumerate(((-3.5, -4, 7, 1, 30, 0), (-3.5, 3, 7, 1, -30, 0), (-4, -3.5, 1, 7, 0, -30), (3, -3.5, 1, 7, 0, 30))):
        key = 'tf' if k < 2 else 'ts'
        kw = dict(share=L[key], mirror=True) if key in L else {}
        c = m.box('well', (x, 7, z), (w, 4, d), 'teeth', rot=(rx, 0, rz), pivot=(x + w / 2, 10, z + d / 2), **kw)
        L.setdefault(key, c)
    m.bone('jawring', 'well', (0, 11, 0))
    m.box('jawring', (-4.5, 11.5, -4.5), (9, 1, 1), 'teeth', tag='lip')
    m.box('jawring', (-4.5, 11.5, 3.5), (9, 1, 1), 'teeth', tag='lip')
    # tongue: three segments rising out of the shaft
    m.bone('tongue0', 'well', (0, 9, 0))
    m.box('tongue0', (-1.5, 9, -1.5), (3, 5, 3), 'tongue')
    m.bone('tongue1', 'tongue0', (0, 14, 0))
    m.box('tongue1', (-1, 14, -1), (2, 5, 2), 'tongue')
    m.bone('tongue2', 'tongue1', (0, 19, 0))
    m.box('tongue2', (-0.5, 19, -0.5), (1, 4, 1), 'tongue')
    # a crooked roof frame with a frayed rope and a rotten bucket
    m.box('well', (-6, 12, 0), (1, 13, 1), 'wood', rot=(0, 0, -6), pivot=(-5.5, 12, 0.5))
    m.box('well', (5, 12, 0), (1, 13, 1), 'wood', rot=(0, 0, 4), pivot=(5.5, 12, 0.5))
    m.box('well', (-7, 24, -0.5), (14, 2, 2), 'wood', rot=(0, 0, -5), pivot=(0, 25, 0.5))
    m.bone('bucket', 'well', (2, 24, 0.5))
    m.box('bucket', (1.5, 17, 0), (1, 7, 1), 'rope')
    m.box('bucket', (0.5, 14.5, -1), (3, 3, 3), 'wood', tag='bucket')
    for sd, s in ((1, 'l'), (-1, 'r')):
        # pale arms hooked over the rim from inside, elbows high, fingers splayed down the outer wall
        m.bone('arm_' + s, 'well', (sd * 3, 11, -4), rot=(0, sd * -20, 0))
        sbox(m, sd, 'a', L, 'arm_' + s, (mx(sd, 2, 2), 11, -9), (2, 2, 6), 'arm', rot=(-25, 0, 0), pivot=(sd * 3, 11, -4))
        m.bone('fore_' + s, 'arm_' + s, (sd * 3, 13, -8.5))
        sbox(m, sd, 'f', L, 'fore_' + s, (mx(sd, 2.25, 1.5), 5, -9.25), (1.5, 8, 1.5), 'arm')
        sbox(m, sd, 'h', L, 'fore_' + s, (mx(sd, 1.5, 3), 1.5, -9.75), (3, 4, 1), 'arm', tag='hand')
        # stubby finger-feet it creeps on
        m.bone('foot_' + s, 'well', (sd * 6, 2, 0))
        sbox(m, sd, 'p', L, 'foot_' + s, (mx(sd, 6, 2), 0, -5), (2, 2, 3), 'arm')
        sbox(m, sd, 'q', L, 'foot_' + s, (mx(sd, 6, 2), 0, 2), (2, 2, 3), 'arm')

    def feat(c):
        if c.cube.tag == 'rim' and c.face == 'top':
            if abs(c.x) < 4 and abs(c.z) < 4:
                # looking down the shaft: dark throat with a ring of small glowing eyes on the inner wall
                d = max(abs(c.x), abs(c.z))
                ang = math.atan2(c.z, c.x)
                if 2.8 < d < 3.9 and int((ang + 3.2) * 2.2) % 3 == 0:
                    return H('#ffd7d0'), (255, 120, 110, 220)
                return mix(H('#0a0305'), H('#2a0d10'), (d / 4) ** 2), (THROAT_G if d < 1.5 else None)
        if c.cube.tag == 'throat':
            return H('#3a0a10'), THROAT_G
        if c.mat == 'stone' or c.mat == 'rim':
            # irregular block courses with mossy mortar
            course = int(c.y // 3) if c.side else 0
            off = 2 if course % 2 else 0
            mortar = c.side and (abs(c.y % 3) < 0.6 or int((c.x if c.face in ('front', 'back') else c.z) + off + 20) % 5 == 0)
            if mortar:
                return (MOSS if vnoise(c.x / 3, c.y / 3, c.z / 3, 51) > 0.5 else H('#0f1012')), None
            return surface(c, STONE, 52, 0.3), None
        if c.mat == 'teeth':
            v = 0.4 + 0.5 * (c.y - 7) / 4
            return ramp(ramp_of('#4a4033', '#9c8f78', '#e5dbc3'), v, c.i, c.j, .3), ((255, 230, 200, 60) if v > 0.75 else None)
        if c.mat == 'tongue':
            return ramp(ramp_of('#3b0d16', '#6e1d2a', '#a33a48', '#d26a76'), lit(c) + mottle(c, 53, 1.2, 0.2), c.i, c.j, .3), \
                ((220, 70, 90, 120) if c.face == 'top' else None)
        if c.mat == 'rope':
            return ramp(ramp_of('#2b2216', '#55432a'), (c.i + c.j) % 2, c.i, c.j), None
        if c.mat == 'arm' and c.cube.tag == 'hand' and c.face == 'front' and c.y < 4.8 and c.i % 2 == 0:
            return H('#1a1412'), None                                            # finger gaps
        return None
    shade = basic({'arm': (ARM_WM, 55, 0.22), 'wood': (WOOD, 56, 0.3), '_': (STONE, 4, 0.2)}, feat,
                  (('arm',), 57, H('#c24a5a'), (255, 90, 110, 130)))

    A = {}

    def idle(t):
        p = Pose()
        for s, ph in (('l', 0), ('r', 0.37)):
            tap = max(0, S(t, 1.6, ph)) ** 4
            p.rot('fore_' + s, -12 * tap)
        p.rot('tongue0', 8 * S(t, 3.2), 0, 6 * S(t, 2.4)).rot('tongue1', 14 * S(t, 3.2, 0.15)).rot('tongue2', 20 * S(t, 3.2, 0.3))
        p.rot('bucket', 0, 0, 6 * S(t, 3.2))
        p.scl('jawring', 1 + 0.04 * S(t, 1.6), 1, 1 + 0.04 * S(t, 1.6))
        return p
    A['idle'] = (idle, 6.4, True)

    def walk(t):
        # the whole well lurches: rocks onto one side, finger-feet drag it a step, settles
        p = Pose()
        L = 1.4
        p.rot('well', 0, 0, 5 * S(t, L)).pos('well', 0, 0.8 * max(0, S(t, L / 2)), 0)
        for s, ph in (('l', 0), ('r', 0.5)):
            p.rot('foot_' + s, -25 * max(0, S(t, L, ph)))
            p.rot('fore_' + s, 10 * S(t, L, ph))
        p.rot('tongue0', 10 * S(t, L, 0.2))
        return p
    A['walk'] = (walk, 1.4, True)
    A['run'] = (lambda t: walk(t * 1.6), 0.875, True)

    def spawn(t):
        p = Pose()
        u = track(t, [(0, 0), (0.8, 1, 'out')])
        p.pos('body', 0, -13 * (1 - u), 0)
        p.rot('arm_l', -50 * (1 - u)).rot('arm_r', -50 * (1 - u))
        return p
    A['spawn'] = (spawn, 1.0, False)

    def snatch(t):
        # one arm shoots out over the rim and claws down; contact 0.5 s
        p = Pose()
        p.rot('arm_r', track(t, [(0, 0), (0.3, 35, 'out'), (0.5, -55, 'in'), (0.9, -30), (1.1, 0)]))
        p.rot('fore_r', track(t, [(0, 0), (0.3, -40), (0.5, 50, 'in'), (1.1, 0)]))
        p.rot('well', track(t, [(0, 0), (0.5, 8, 'in'), (1.1, 0)]))
        return p
    A['attack_snatch'] = (snatch, 1.1, False, 0.5)

    def pull(t):
        # channel: the tongue lolls toward the prey and both hands beckon in turn; the pull starts at 0.3 s
        p = Pose()
        u = track(t, [(0, 0), (0.3, 1, 'out'), (2.7, 1), (3.0, 0)])
        p.rot('tongue0', -50 * u).rot('tongue1', -30 * u + 10 * S(t, 0.5) * u).rot('tongue2', -20 * u + 16 * S(t, 0.5, 0.2) * u)
        for s, ph in (('l', 0), ('r', 0.5)):
            p.rot('arm_' + s, -20 * u + 25 * S(t, 0.8, ph) * u).rot('fore_' + s, 30 * max(0, S(t, 0.8, ph)) * u)
        p.scl('jawring', 1 + 0.25 * u, 1, 1 + 0.25 * u)
        return p
    A['pull'] = (pull, 3.0, False, 0.3)

    def swallow(t):
        # the rim clamps: the lip ring slams in and the well bucks; contact 0.4 s
        p = Pose()
        p.scl('jawring', track(t, [(0, 1.3), (0.25, 1.4), (0.4, 0.4, 'in'), (0.9, 1, 'io')]), 1, track(t, [(0, 1.3), (0.25, 1.4), (0.4, 0.4, 'in'), (0.9, 1, 'io')]))
        p.pos('well', 0, track(t, [(0, 0), (0.25, 2), (0.4, -1.5, 'in'), (0.9, 0)]), 0)
        p.rot('tongue0', track(t, [(0, -40), (0.4, 0, 'in')]))
        return p
    A['swallow'] = (swallow, 0.9, False, 0.4)

    def death(t):
        p = Pose()
        u = track(t, [(0, 0), (1.0, 1, 'in2')])
        p.pos('body', 0, -9 * u, 0).rot('well', 0, 0, 14 * u)
        p.rot('arm_l', 40 * u).rot('arm_r', 50 * u).rot('tongue0', 70 * u)
        return p
    A['death'] = (death, 1.0, False)
    return m, shade, A


# ====================================================================================================== Doll Choir
PORC = ramp_of('#3a3234', '#6e625c', '#a39484', '#c9bba5', '#ddd2bd')
PATCH = [ramp_of('#1b1018', '#3a2132', '#5d3550'), ramp_of('#141a20', '#273746', '#3f566b'), ramp_of('#1f1a10', '#3e3420', '#625233')]
EYE_DC, EYE_DG = H('#d9f2ff'), (170, 225, 255, 240)
SING_G = (255, 150, 190, 200)
HEADS = [(-6.5, 11, -3, 5, -18), (5, 12, -2, 5, 20), (-4.5, 13, 4, 4, -40), (4.5, 14, 4, 4, 35), (0, 17, 4, 4, 5), (-1.5, 4, -8, 4, 0)]


def doll_choir():
    m = Model('doll_choir', 64, 64)
    m.bone('body', 'root', (0, 6, 0))
    m.box('body', (-6, 4, -6), (12, 9, 12), 'patch')                             # the sewn-together bundle
    m.box('body', (-6.5, 3.5, -6.5), (13, 2, 13), 'lace')                        # a lace frill around its waist
    m.bone('head', 'body', (0, 13, -2))
    m.box('head', (-4, 13, -6), (8, 8, 8), 'porc', tag='face')                   # the lead singer
    m.box('head', (-4.5, 19.5, -6.5), (9, 2, 9), 'patch')                        # bonnet
    L = {}

    def sh(key, *a, **kw):
        if key in L:
            return m.box(*a, share=L[key], **kw)
        L[key] = m.box(*a, **kw)
        return L[key]
    for k, (x, y, z, s, ry) in enumerate(HEADS):
        b = f'h{k}'
        m.bone(b, 'body', (x, y, z))
        sh(f'head{s}', b, (x - s / 2, y, z - s / 2), (s, s, s), 'porc', tag='face', rot=(0, ry, 0), pivot=(x, y, z))
    for k, (x, z, ln) in enumerate(((-6.5, -2, 5), (6.5, -1, 5), (-5, 5, 4), (5.5, 4, 4))):
        b = f'arm{k}'
        m.bone(b, 'body', (x, 10, z), rot=(-30, 0, 30 if x > 0 else -30))
        sh(f'arm{ln}', b, (x - 0.5, 10 - ln, z - 0.5), (1, ln, 1), 'porc')
    for k, (x, z) in enumerate(((-4, -4), (4, -4), (-5, 1), (5, 1), (-3, 5), (3, 5))):
        b = f'leg{k}'
        m.bone(b, 'body', (x, 4.5, z))
        sh('leg', b, (x - 0.75, 0, z - 0.75), (1.5, 5, 1.5), 'porc')

    def feat(c):
        if c.cube.tag == 'face':
            # the face side of each head is whichever face the cube's yaw turns forward: paint every side face
            # as a face so a turned head still reads; crack lines across porcelain
            if c.side:
                ox, oy, oz = c.cube.origin
                sx, sy, sz = c.cube.size
                u = ((c.x - ox) / sx if c.face in ('front', 'back') else (c.z - oz) / sz)
                v = (c.y - oy) / sy
                if c.face in ('back', 'left'):
                    u = 1 - u
                big = sx >= 7
                if c.face == 'front' or (not big and c.face in ('left', 'right')):
                    ey = 0.5 < v < 0.75
                    for ec in (0.3, 0.7):
                        if ey and abs(u - ec) < 0.14:
                            pupil = abs(u - ec) < 0.07 and 0.56 < v < 0.68
                            return (EYE_DC, EYE_DG) if pupil else (H('#07050a'), None)   # hollow sockets, one cold pupil
                        if 0.38 < v < 0.5 and abs(u - ec) < 0.05:
                            return H('#241a1e'), None                           # a dried tear-run under each eye
                    if 0.12 < v < 0.34 and 0.36 < u < 0.64:                    # an open singing mouth
                        return (H('#2a0b16'), SING_G) if 0.16 < v < 0.3 and 0.4 < u < 0.6 else (H('#5a2a33'), None)
                crack = abs(u - 0.3 - 0.25 * v) < 0.06 and v > 0.4 and hash3(int(oy), int(ox), 1) > 0.4
                if crack:
                    return H('#2d2227'), (120, 200, 255, 90)
            return ramp(PORC, lit(c) + mottle(c, 61, 1.5, 0.12), c.i, c.j, .35), None
        if c.mat == 'patch':
            # patchwork panels with glowing stitch seams
            pi = (int((c.x + 20) // 4) + int((c.y + 20) // 4) * 3 + int((c.z + 20) // 4) * 5) % 3
            seam = (abs((c.x + 20) % 4) < 0.5 or abs((c.y + 20) % 4) < 0.5 or abs((c.z + 20) % 4) < 0.5) and c.side
            if seam and (c.i + c.j) % 2 == 0 and c.face != 'top':
                return H('#e8c9d8'), (255, 170, 210, 170)
            return ramp(PATCH[pi], lit(c) + mottle(c, 62, 2, 0.2), c.i, c.j, .4), None
        if c.mat == 'lace':
            hole = (c.i + 2 * c.j) % 3 == 0
            return (CLEAR if hole and c.face != 'top' else H('#d8cfc6') if (c.i % 2) else H('#a99f98')), None
        return None
    shade = basic({'porc': (PORC, 63, 0.14), '_': (PORC, 5, 0.1)}, feat)

    A = {}

    def idle(t):
        p = Pose()
        for k in range(len(HEADS)):
            # each head drifts to a slightly different tilt and snaps back, never in time with the others
            p.rot(f'h{k}', 6 * S(t, 3.2, k * 0.17), 0, 10 * S(t, 6.4, k * 0.23))
        p.rot('head', 4 * S(t, 6.4), 0, 8 * S(t, 3.2, 0.4))
        for k in range(4):
            p.rot(f'arm{k}', 10 * S(t, 1.6, k * 0.25))
        return p
    A['idle'] = (idle, 6.4, True)

    def walk(t):
        p = Pose()
        L = 0.25
        for k in range(6):
            ph = 0.5 * (k % 2) + 0.1 * (k // 2)
            p.rot(f'leg{k}', -30 * S(t, L, ph))
        p.pos('body', 0, 0.6 * abs(S(t, L)), 0).rot('body', 0, 0, 3 * S(t, L))
        for k in range(len(HEADS)):
            p.rot(f'h{k}', 0, 0, 6 * S(t, L, k * 0.2))
        return p
    A['walk'] = (walk, 0.5, True)
    A['run'] = (lambda t: walk(t * 2), 0.25, True)

    def spawn(t):
        p = Pose()
        u = track(t, [(0, 0), (0.8, 1, 'out')])
        p.scl('body', 0.2 + 0.8 * u, 0.2 + 0.8 * u, 0.2 + 0.8 * u)
        for k in range(len(HEADS)):
            p.rot(f'h{k}', 0, 180 * (1 - u) * (1 if k % 2 else -1), 0)
        return p
    A['spawn'] = (spawn, 1.0, False)

    def sing(t):
        # 3 s chorus: heads tip back to sing in a rolling round, the lead head sways; the song roots at 0.4 s
        p = Pose()
        u = track(t, [(0, 0), (0.4, 1, 'out'), (2.6, 1), (3.0, 0)])
        for k in range(len(HEADS)):
            p.rot(f'h{k}', (-25 + 12 * S(t, 0.75, k * 0.16)) * u, 0, 8 * S(t, 1.5, k * 0.2) * u)
        p.rot('head', -30 * u + 6 * S(t, 0.75) * u, 0, 10 * S(t, 1.5) * u)
        p.scl('body', 1 + 0.06 * S(t, 0.375) * u, 1 - 0.04 * S(t, 0.375) * u, 1 + 0.06 * S(t, 0.375) * u)
        for k in range(4):
            p.rot(f'arm{k}', -60 * u + 10 * S(t, 0.75, k * 0.25) * u)
        return p
    A['sing'] = (sing, 3.0, False, 0.4)

    def shriek(t):
        # every head snaps round at the prey at once; contact 0.35 s
        p = Pose()
        u = track(t, [(0, 0), (0.25, -0.4, 'out'), (0.35, 1, 'in'), (0.8, 1), (1.0, 0)])
        for k in range(len(HEADS)):
            p.rot(f'h{k}', 20 * u, 0, 0)
        p.rot('head', 25 * u)
        p.pos('body', 0, 0, -2 * u)
        return p
    A['attack_shriek'] = (shriek, 1.0, False, 0.35)

    def death(t):
        p = Pose()
        u = track(t, [(0, 0), (1.0, 1, 'in2')])
        p.pos('body', 0, -4 * u, 0)
        for k, (x, y, z, s, ry) in enumerate(HEADS):
            p.pos(f'h{k}', (3 if x > 0 else -3) * u, -y * 0.6 * u, (2 if z > 0 else -2) * u).rot(f'h{k}', 70 * u * (1 if k % 2 else -1), 0, 50 * u)
        p.rot('head', 40 * u).pos('head', 0, -8 * u, -3 * u)
        return p
    A['death'] = (death, 1.0, False)
    return m, shade, A


# ====================================================================================================== Fog Tailor
COAT = [ramp_of('#16121a', '#2a2231', '#433649'), ramp_of('#1a1512', '#33291f', '#4e3f2e'), ramp_of('#121518', '#232a31', '#38434d')]
SKIN_FT = ramp_of('#2b2823', '#4c463d', '#706757', '#9a8f7c')
STITCH_C, STITCH_G = H('#e6f3ff'), (180, 220, 255, 200)
PIN_G = (230, 240, 255, 255)
STEEL = ramp_of('#202328', '#4a5058', '#8f98a3', '#d3dae2')


def fog_tailor():
    m = Model('fog_tailor', 64, 64)
    m.bone('body', 'root', (0, 22, 0))
    m.box('body', (-3, 20, -2), (6, 4, 4), 'coat')                               # hips
    m.box('body', (-3.5, 9, -2.5), (7, 11, 1), 'coat', tag='tail')               # coat front panel (split)
    m.box('body', (-3.5, 8, 1.5), (7, 12, 1), 'coat', tag='tail')                # coat back tail
    m.bone('chest', 'body', (0, 24, 0), rot=(8, 0, 0))
    m.box('chest', (-4, 24, -2.5), (8, 10, 5), 'coat')
    m.box('chest', (-4.5, 32, -3), (9, 2, 6), 'tape')                            # a measuring-tape collar
    m.box('chest', (2, 22, -3.2), (1, 10, 1), 'tape')                            # the tape's hanging tail
    m.bone('head', 'chest', (0, 34, 0), rot=(0, 0, -8))
    m.box('head', (-3.5, 34, -3.5), (7, 7, 7), 'cushion', tag='head')            # pincushion head
    for k, (x, y, z, rx, rz) in enumerate(((-2, 40, -1, -20, 25), (1.5, 40.5, 0.5, 10, -20), (0, 39.5, -3.5, -60, 0), (3, 37, -1, 0, -70))):
        m.box('head', (x - 0.5, y, z - 0.5), (1, 5, 1), 'pin', rot=(rx, 0, rz), pivot=(x, y, z))
    for sd, s in ((1, 'l'), (-1, 'r')):
        m.bone('arm_' + s, 'chest', (sd * 4.5, 32.5, 0), rot=(0, 0, -sd * 8))
        m.box('arm_' + s, (mx(sd, 4, 2), 22, -1), (2, 11, 2), 'coat')
        m.bone('fore_' + s, 'arm_' + s, (sd * 5, 22.5, 0), rot=(-20, 0, 0))
        m.box('fore_' + s, (mx(sd, 4.25, 1.5), 13, -0.75), (1.5, 10, 1.5), 'skin')
        m.bone('blade_a_' + s, 'fore_' + s, (sd * 5, 13.5, 0), rot=(0, 0, sd * 8))
        m.box('blade_a_' + s, (mx(sd, 4.5, 1), 4, -1), (1, 10, 1), 'blade')
        m.bone('blade_b_' + s, 'fore_' + s, (sd * 5, 13.5, 0), rot=(0, 0, -sd * 8))
        m.box('blade_b_' + s, (mx(sd, 5, 1), 4, -0.5), (1, 10, 1), 'blade')
        m.bone('leg_' + s, 'body', (sd * 1.8, 20.5, 0))
        m.box('leg_' + s, (mx(sd, 1, 1.5), 10, -0.75), (1.5, 11, 1.5), 'skin')
        m.bone('shin_' + s, 'leg_' + s, (sd * 1.8, 10.5, 0))
        m.box('shin_' + s, (mx(sd, 1.1, 1.3), 1, -0.65), (1.3, 10, 1.3), 'skin')
        m.box('shin_' + s, (mx(sd, 0.8, 2), 0, -2.5), (2, 1.5, 3.5), 'coat', tag='shoe')

    def feat(c):
        if c.mat == 'coat':
            # stitched panels: each panel a different cloth, seams of glowing thread in a running stitch
            pid = (int((c.x + 20) // 3.5) + 2 * int((c.y + 20) // 5)) % 3
            seam_x = abs((c.x + 20) % 3.5) < 0.5 and c.face in ('front', 'back')
            seam_y = abs((c.y + 20) % 5) < 0.5 and c.side
            if (seam_x or seam_y) and (c.i + c.j) % 3 == 0:
                return STITCH_C, STITCH_G
            return ramp(COAT[pid], lit(c) + mottle(c, 71, 1.6, 0.18), c.i, c.j, .4), None
        if c.mat == 'cushion':
            # red velvet pincushion, a single bone button for an eye and rows of glowing pin heads
            if c.face == 'front' and 37.5 < c.y < 39 and 0.5 < c.x < 2:
                return H('#f2ead8'), (255, 250, 230, 255)
            if (int(c.x * 1.3 + c.y * 0.7 + c.z) % 4 == 0) and c.face != 'bottom' and hash3(int(c.x * 3), int(c.y * 3), int(c.z * 3), 7) > 0.55:
                return H('#f4f8ff'), PIN_G
            seg = abs(c.x) < 0.4 or abs(c.z) < 0.4
            return ramp(ramp_of('#2a070c', '#4f0f18', '#7a1c27', '#9e2f39'), lit(c) - (0.25 if seg else 0) + mottle(c, 72, 1.2, 0.15), c.i, c.j, .3), None
        if c.mat == 'pin':
            if c.y + (0 if c.face != 'top' else 9) > c.cube.origin[1] + 4 or c.face == 'top':
                return H('#ffffff'), PIN_G
            return ramp(STEEL, 0.7, c.i, c.j), None
        if c.mat == 'tape':
            if c.face != 'bottom' and (c.i % 2 == 0):
                return H('#2a2416'), None                                       # tick marks
            return ramp(ramp_of('#8a7a3a', '#c8b35c', '#e8d684'), lit(c), c.i, c.j), None
        if c.mat == 'blade':
            edge = c.face in ('front', 'left') if c.x > 0 else c.face in ('front', 'right')
            return ramp(STEEL, lit(c) + (0.3 if edge else 0), c.i, c.j), ((200, 220, 255, 110) if edge else None)
        return None
    shade = basic({'skin': (SKIN_FT, 73, 0.2), '_': (SKIN_FT, 6, 0.2)}, feat)

    A = {}

    def snip(p, t, L, amp, s):
        o = max(0, S(t, L)) * amp
        p.rot('blade_a_' + s, 0, 0, o if s == 'l' else -o).rot('blade_b_' + s, 0, 0, -o if s == 'l' else o)

    def idle(t):
        p = Pose()
        snip(p, t, 1.2, 14, 'l')
        snip(p, (t + 0.4), 1.2, 14, 'r')
        p.rot('chest', 2 * S(t, 4.8)).rot('head', 0, 8 * S(t, 4.8, 0.2), 4 * S(t, 2.4))
        p.rot('arm_l', -10 + 4 * S(t, 2.4)).rot('arm_r', -10 + 4 * S(t, 2.4, 0.5))
        return p
    A['idle'] = (idle, 4.8, True)

    def walk(t):
        p = biped_walk(Pose(), t, 0.65, 26, 36, 0, 1.0, arms=(None, None))
        p.rot('arm_l', -20).rot('arm_r', -20)
        snip(p, t, 0.65, 10, 'l')
        p.rot('body', 0, 0, 0)
        return p
    A['walk'] = (walk, 0.65, True)

    def run(t):
        p = biped_walk(Pose(), t, 0.55, 34, 50, 0, 1.4, arms=(None, None))
        p.rot('chest', 18).rot('arm_l', 35).rot('arm_r', 35)
        return p
    A['run'] = (run, 0.55, True)

    def spawn(t):
        p = Pose()
        u = track(t, [(0, 0), (0.9, 1, 'out')])
        p.scl('body', 1, 0.3 + 0.7 * u, 1).rot('chest', 40 * (1 - u))
        return p
    A['spawn'] = (spawn, 1.0, False)

    def needles(t):
        # both forearms whip forward and fling pins from between the blades: contact 0.45 s
        p = Pose()
        for s in ('l', 'r'):
            p.rot('arm_' + s, track(t, [(0, 0), (0.3, -150, 'out'), (0.45, -60, 'in'), (0.6, -40), (1.0, 0)]))
            p.rot('fore_' + s, track(t, [(0, 0), (0.3, -30), (0.45, 10, 'in'), (1.0, 0)]))
        p.rot('chest', track(t, [(0, 0), (0.3, -12), (0.45, 18, 'in'), (1.0, 0)]))
        return p
    A['attack_needles'] = (needles, 1.0, False, 0.45)

    def shears(t):
        # crosses both blade-hands and snips them shut at neck height: contact 0.4 s
        p = Pose()
        for s, sd in (('l', 1), ('r', -1)):
            p.rot('arm_' + s, track(t, [(0, 0), (0.25, -80, 'out'), (0.4, -90, 'in'), (0.9, 0)]), 0,
                  -sd * track(t, [(0, 0), (0.25, 50, 'out'), (0.4, -25, 'in'), (0.9, 0)]))
            o = track(t, [(0, 0), (0.25, 35, 'out'), (0.4, 0, 'in'), (0.9, 0)])
            p.rot('blade_a_' + s, 0, 0, sd * o).rot('blade_b_' + s, 0, 0, -sd * o)
        p.rot('chest', track(t, [(0, 0), (0.4, 14, 'in'), (0.9, 0)]))
        return p
    A['attack_shears'] = (shears, 0.9, False, 0.4)

    def fog(t):
        # spreads its arms wide and the coat tails lift: the fog rolls out at 0.6 s
        p = Pose()
        u = track(t, [(0, 0), (0.6, 1, 'out'), (1.2, 1), (1.6, 0)])
        p.rot('arm_l', -20 * u, 0, -70 * u).rot('arm_r', -20 * u, 0, 70 * u)
        p.rot('head', -20 * u).rot('chest', -8 * u)
        return p
    A['fog'] = (fog, 1.6, False, 0.6)

    def death(t):
        p = Pose()
        u = track(t, [(0, 0), (1.0, 1, 'in2')])
        p.rot('body', 0, 0, 85 * u).pos('body', 0, -16 * u, 0)
        p.rot('leg_l', -30 * u).rot('shin_l', 60 * u)
        return p
    A['death'] = (death, 1.0, False)
    return m, shade, A


CURSES = {'smile_curse': smile_curse, 'bridge_weeper': bridge_weeper, 'rail_centipede': rail_centipede,
          'well_mouth': well_mouth, 'doll_choir': doll_choir, 'fog_tailor': fog_tailor}
