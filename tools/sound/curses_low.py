"""Grade 4 and Grade 3 curse sounds (m4-curses-low), synthesized with tools/sound/gen.py's helpers.

gen.py calls build(globals()) after its own sounds and gets {'curse/<id>/<layer>': samples}. Layers per curse:
ambient, attack, hurt, death, plus a curse's signature extra (Jar Head shatter, Drain Eye glare, Roppongi Lump split,
Bus Stop Mother wail, Mirror Twin reflect, School Bell toll). Every curse reseeds its own generator (moveseed), so
adding or changing one never changes another. Original sound design: no samples, nothing taken from the show."""
import numpy as np

CURSES = ['fly_head', 'crawling_mouth', 'grass_lurker', 'jar_head', 'lamp_moth', 'drain_eye', 'roppongi_lump',
          'hospital_hand', 'stair_crawler', 'bus_stop_mother', 'mirror_twin', 'school_bell']
EXTRA = {'jar_head': ['shatter'], 'drain_eye': ['glare'], 'roppongi_lump': ['split'], 'bus_stop_mother': ['wail'],
         'mirror_twin': ['reflect'], 'school_bell': ['toll']}


def layers(cid):
    return ['ambient', 'attack', 'hurt', 'death'] + EXTRA.get(cid, [])


def build(h):
    g = h  # gen.py's namespace: helpers and its live rng
    t, env, lp, hp, bp, sine, noise, sat, norm = g['t'], g['env'], g['lp'], g['hp'], g['bp'], g['sine'], g['noise'], g['sat'], g['norm']
    penv, expsweep, osc, harm, tame, place, bubbles, ticks = g['penv'], g['expsweep'], g['osc'], g['harm'], g['tame'], g['place'], g['bubbles'], g['ticks']
    ring, thump, burst, jitter, fadeout, growl, wingbeat, crackle = g['ring'], g['thump'], g['burst'], g['jitter'], g['fadeout'], g['growl'], g['wingbeat'], g['crackle']
    SR = g['SR']
    out = {}

    def mx(*xs):
        """Sum of signals of different lengths (padded with silence)."""
        y = np.zeros(max(len(x) for x in xs))
        for x in xs:
            y[:len(x)] += x
        return y

    def seed(cid):
        g['moveseed']('curse_' + cid)

    def put(cid, layer, x, peak=0.8, fc=8000):
        out[f'curse/{cid}/{layer}'] = norm(tame(x, fc), peak)

    def buzz(sec, f=190, depth=0.35, rough=0.5):
        ff = f * (1 + 0.03 * np.sin(2 * np.pi * 7 * t(sec))) * (1 + 0.02 * lp(noise(sec), 12) / 0.05)
        b = harm(ff, 18, 0.7, [(600, 250, 1.0), (1800, 500, 0.5)])
        am = 1 - depth + depth * (0.5 + 0.5 * np.sin(2 * np.pi * 23 * t(sec)))
        return b * am * jitter(sec, 40, rough)

    def squelch(sec=0.3, f0=300, f1=90):
        return lp(noise(sec), 900) * penv(sec, [(0, 0), (0.03, 1), (sec, 0)]) + bubbles(sec, 30, f0 * 0.6, f0 * 2.4, 0.03) * 0.6 \
            + sine(expsweep(f0, f1, sec), sec) * penv(sec, [(0, 0.6), (sec, 0)]) * 0.4

    def voice(sec, f0, f1, formants, rough=0.6, nh=24):
        ff = expsweep(f0, f1, sec) * (1 + 0.012 * np.sin(2 * np.pi * 5.5 * t(sec)))
        return harm(ff, nh, 0.8, formants) * jitter(sec, 30, rough)

    VOW_A = [(750, 200, 1.0), (1200, 260, 0.6), (2600, 400, 0.2)]
    VOW_O = [(450, 160, 1.0), (850, 220, 0.6), (2500, 400, 0.15)]
    VOW_E = [(400, 140, 1.0), (2100, 300, 0.6), (2900, 400, 0.3)]

    # ---------------------------------------------------------------- Fly Head: a head that buzzes
    seed('fly_head')
    put('fly_head', 'ambient', buzz(1.4) * penv(1.4, [(0, 0), (0.2, 1), (1.1, 0.8), (1.4, 0)]), 0.5)
    x = buzz(0.45, 260, 0.2) * penv(0.45, [(0, 0.3), (0.15, 1), (0.45, 0)])
    x = place(x, burst(0.08, 0.02, 1500, 6000) * 1.4, 0.24)
    put('fly_head', 'attack', x, 0.7)
    put('fly_head', 'hurt', buzz(0.4, 340, 0.5, 0.9) * penv(0.4, [(0, 1), (0.4, 0)]) + squelch(0.4) * 0.6, 0.75)
    x = buzz(0.9, 1, 0) * 0
    x += harm(expsweep(330, 70, 0.9, 0.6), 18, 0.7, [(600, 250, 1.0)]) * penv(0.9, [(0, 1), (0.7, 0.5), (0.9, 0)]) * 0.7
    x = place(x, squelch(0.3, 200, 60) * 1.2, 0.6)
    put('fly_head', 'death', x, 0.8)

    # ---------------------------------------------------------------- Crawling Mouth: lips, teeth, wet hands
    seed('crawling_mouth')
    sm = np.zeros(int(SR * 1.6))
    for at in (0.1, 0.55, 0.7, 1.2):
        place(sm, mx(burst(0.05, 0.012, 400, 3000) * 0.8, bubbles(0.12, 40, 200, 700, 0.02) * 0.5), at)
    sm += lp(noise(1.6), 160) * penv(1.6, [(0, 0), (0.6, 0.6), (1.6, 0)]) * 0.5
    put('crawling_mouth', 'ambient', sm, 0.45)
    x = bp(noise(0.5), 300, 2000) * penv(0.5, [(0, 0), (0.35, 0.8), (0.45, 0)]) * 0.7    # lunge
    x = place(x, mx(burst(0.06, 0.008, 1800, 7000) * 1.6, thump(0.12, 160, 60, 0.04) * 0.8), 0.42)  # teeth snap
    put('crawling_mouth', 'attack', x, 0.85)
    put('crawling_mouth', 'hurt', voice(0.35, 420, 260, VOW_E, 0.9) * penv(0.35, [(0, 1), (0.35, 0)]) * 0.6 + squelch(0.35) * 0.7, 0.7)
    x = voice(1.0, 300, 90, VOW_O, 0.8) * penv(1.0, [(0, 0.8), (1.0, 0)]) * 0.5 + bubbles(1.0, 30, 80, 400, 0.06) * penv(1.0, [(0, 1), (1.0, 0)])
    put('crawling_mouth', 'death', x, 0.75)

    # ---------------------------------------------------------------- Grass Lurker: rustle, creaking knees
    seed('grass_lurker')
    def rustle(sec, dens=14):
        y = np.zeros(int(SR * sec))
        for _ in range(int(dens * sec)):
            d = 0.05 + 0.1 * g['rng'].random()
            place(y, bp(noise(d), 1500, 6500) * penv(d, [(0, 0), (d * 0.3, 1), (d, 0)]) * (0.3 + 0.7 * g['rng'].random()), g['rng'].random() * (sec - d))
        return y
    creak = harm(expsweep(110, 140, 0.5), 20, 0.5, [(900, 300, 1.0)]) * jitter(0.5, 60, 0.9) * penv(0.5, [(0, 0), (0.1, 1), (0.5, 0)])
    x = rustle(1.6)
    place(x, creak * 0.5, 0.9)
    put('grass_lurker', 'ambient', x, 0.45)
    x = rustle(0.9, 30) * penv(0.9, [(0, 0.3), (0.5, 1), (0.9, 0.2)])
    place(x, thump(0.4, 120, 40, 0.15) * 1.2 + crackle(0.4, 400, 0.004) * 0.8, 0.52)   # roots burst
    put('grass_lurker', 'attack', x, 0.85)
    put('grass_lurker', 'hurt', rustle(0.4, 50) + bp(noise(0.4), 2000, 6000) * penv(0.4, [(0, 1), (0.4, 0)]) * 0.5, 0.7)
    x = mx(rustle(1.2, 40) * penv(1.2, [(0, 1), (1.2, 0)]), creak * 0.8)
    put('grass_lurker', 'death', x, 0.75)

    # ---------------------------------------------------------------- Jar Head: knocking in clay, brine
    seed('jar_head')
    def tonk(f=300):
        return mx(ring(f, 0.5, (1, 1.48, 2.7), (0.08, 0.05, 0.03), (1, 0.5, 0.3)), burst(0.03, 0.006, 600, 3000) * 0.4)
    x = np.zeros(int(SR * 1.8))
    for at, f in ((0.1, 290), (0.35, 300), (1.1, 280)):
        place(x, tonk(f), at)
    x += bubbles(1.8, 10, 120, 400, 0.08) * 0.5
    put('jar_head', 'ambient', x, 0.5)
    put('jar_head', 'attack', mx(tonk(230) * 1.2, thump(0.3, 110, 50, 0.08)), 0.85)
    put('jar_head', 'hurt', mx(tonk(330), crackle(0.3, 300, 0.003) * 0.6), 0.75)
    sh = mx(crackle(0.8, 1500, 0.003) * penv(0.8, [(0, 1), (0.8, 0)]), ring(1800, 0.6, (1, 1.7, 2.9), (0.15, 0.1, 0.05)) * 0.3,
            thump(0.4, 200, 70, 0.06))
    put('jar_head', 'shatter', mx(sh, bubbles(0.8, 40, 100, 500, 0.06) * 0.6), 0.85)
    put('jar_head', 'death', mx(voice(0.9, 160, 70, VOW_O, 0.7) * penv(0.9, [(0, 0.8), (0.9, 0)]) * 0.5, sh * 0.6), 0.8)

    # ---------------------------------------------------------------- Lamp Moth: wings, paper, flame
    seed('lamp_moth')
    def flutter(sec, rate=11):
        y = np.zeros(int(SR * sec))
        for k in range(int(rate * sec)):
            place(y, lp(noise(0.05), 900) * penv(0.05, [(0, 0), (0.01, 1), (0.05, 0)]) * (0.6 + 0.4 * g['rng'].random()), k / rate)
        return y
    paper = bp(noise(1.2), 2500, 7000) * jitter(1.2, 80, 0.95) * 0.15
    flame = lp(noise(1.2), 300) * (0.7 + 0.3 * np.sin(2 * np.pi * 3 * t(1.2))) * 0.4
    put('lamp_moth', 'ambient', flutter(1.2) + paper + flame, 0.4)
    x = wingbeat() * 1.3
    x = np.concatenate([x, np.zeros(int(SR * 0.5))]) + bp(noise(0.82), 3000, 8000) * penv(0.82, [(0, 0), (0.3, 0.6), (0.82, 0)]) * 0.5
    put('lamp_moth', 'attack', x, 0.75)
    put('lamp_moth', 'hurt', bp(noise(0.3), 2000, 7000) * penv(0.3, [(0, 1), (0.3, 0)]) + flutter(0.3, 30) * 0.6, 0.7)
    put('lamp_moth', 'death', lp(noise(1.0), 400) * penv(1.0, [(0, 1), (1.0, 0)]) * 0.8 + flutter(1.0, 18) * penv(1.0, [(0, 1), (1.0, 0)]), 0.7)

    # ---------------------------------------------------------------- Drain Eye: drips in a pipe, a stare that hums
    seed('drain_eye')
    x = np.zeros(int(SR * 2.0))
    for at in (0.2, 0.9, 1.3):
        place(x, bubbles(0.15, 14, 600, 1400, 0.03, 2.2), at)
    x += lp(noise(2.0), 120) * 0.4 + bp(noise(2.0), 200, 500) * 0.15
    put('drain_eye', 'ambient', x, 0.45)
    wh = bp(noise(0.5), 1500, 7000) * penv(0.5, [(0, 0), (0.33, 1), (0.36, 0.2), (0.5, 0)]) * 0.6
    wh = place(wh, burst(0.04, 0.006, 2500, 8000) * 1.8, 0.34)
    put('drain_eye', 'attack', wh, 0.85)
    gl = harm(expsweep(90, 360, 1.2, 1.6), 20, 0.9, [(800, 400, 1.0), (2000, 600, 0.4)]) * penv(1.2, [(0, 0), (1.0, 1), (1.2, 0)])
    gl = place(gl, ring(520, 0.5, (1, 2.4, 3.9), (0.3, 0.2, 0.1)) * 0.6, 1.0)
    put('drain_eye', 'glare', gl, 0.8)
    put('drain_eye', 'hurt', squelch(0.35, 500, 150), 0.7)
    put('drain_eye', 'death', bubbles(1.2, 50, 60, 300, 0.08) * penv(1.2, [(0, 1), (1.2, 0)]) + lp(noise(1.2), 200) * penv(1.2, [(0, 1), (1.2, 0)]) * 0.6, 0.75)

    # ---------------------------------------------------------------- Roppongi Lump: a crowd in one body
    seed('roppongi_lump')
    mur = sum(voice(2.0, f, f * 0.95, fm, 0.9) * (0.5 + 0.5 * np.sin(2 * np.pi * (0.7 + 0.3 * i) * t(2.0) + i))
              for i, (f, fm) in enumerate(((110, VOW_A), (135, VOW_O), (160, VOW_E), (98, VOW_O))))
    put('roppongi_lump', 'ambient', mur * penv(2.0, [(0, 0), (0.3, 1), (1.7, 1), (2.0, 0)]), 0.45, 5000)
    x = voice(0.7, 140, 90, VOW_A, 0.9) * penv(0.7, [(0, 0), (0.6, 0.7), (0.7, 0)]) * 0.5
    x = np.concatenate([x, np.zeros(int(SR * 0.8))])
    place(x, thump(0.7, 80, 30, 0.25) * 1.6 + lp(noise(0.7), 600) * env(int(SR * 0.7), 0.002, 0.2, 4), 0.7)
    put('roppongi_lump', 'attack', x, 0.9)
    put('roppongi_lump', 'hurt', voice(0.4, 180, 120, VOW_A, 1.0) * penv(0.4, [(0, 1), (0.4, 0)]) + squelch(0.4, 200, 60) * 0.6, 0.75)
    tear = lp(noise(0.9), 1400) * jitter(0.9, 90, 1.0) * penv(0.9, [(0, 0), (0.5, 1), (0.9, 0)])
    put('roppongi_lump', 'split', tear + squelch(0.9, 160, 50) * 0.8, 0.85)
    put('roppongi_lump', 'death', mur[:int(SR * 1.6)] * penv(1.6, [(0, 1), (1.6, 0)]) * 0.6 + squelch(1.6, 120, 40) * 0.8, 0.8)

    # ---------------------------------------------------------------- Hospital Hand: a ward at night
    seed('hospital_hand')
    x = lp(noise(2.0), 500) * jitter(2.0, 20, 0.9) * penv(2.0, [(0, 0), (0.6, 0.7), (1.4, 0.7), (2.0, 0)]) * 0.5   # drag
    for at in (0.3, 1.3):
        place(x, sine(1000, 0.09) * penv(0.09, [(0, 0), (0.005, 1), (0.08, 1), (0.09, 0)]) * 0.25, at)  # monitor beep
    put('hospital_hand', 'ambient', x, 0.4)
    st = crackle(0.8, 600, 0.004) * penv(0.8, [(0, 0.2), (0.6, 1), (0.8, 0)]) + lp(noise(0.8), 900) * penv(0.8, [(0, 0), (0.6, 0.6), (0.8, 0)])
    put('hospital_hand', 'attack', st, 0.8)
    put('hospital_hand', 'hurt', voice(0.5, 150, 110, VOW_O, 1.0) * penv(0.5, [(0, 1), (0.5, 0)]), 0.7)
    x = voice(0.8, 130, 80, VOW_A, 1.0) * penv(0.8, [(0, 1), (0.8, 0)]) * 0.6
    x = np.concatenate([x, sine(1000, 1.6) * penv(1.6, [(0, 0), (0.01, 0.3), (1.4, 0.3), (1.6, 0)])])     # flatline
    put('hospital_hand', 'death', x, 0.7)

    # ---------------------------------------------------------------- Stair Crawler: skitter, joints, a shriek
    seed('stair_crawler')
    put('stair_crawler', 'ambient', ticks(1.4, 45, 0.006, 600, 4000) * penv(1.4, [(0, 0.2), (0.4, 1), (0.9, 1), (1.4, 0.1)]) + crackle(1.4, 30) * 0.3, 0.5)
    shriek = voice(0.6, 700, 950, VOW_E, 1.0, 14) * penv(0.6, [(0, 0), (0.1, 1), (0.6, 0)]) + bp(noise(0.6), 2500, 7000) * penv(0.6, [(0, 0), (0.1, 0.5), (0.6, 0)])
    put('stair_crawler', 'attack', shriek, 0.8, 7000)
    put('stair_crawler', 'hurt', crackle(0.3, 900, 0.004) + voice(0.3, 600, 400, VOW_E, 1.0, 14) * penv(0.3, [(0, 0.6), (0.3, 0)]), 0.7)
    put('stair_crawler', 'death', crackle(1.0, 500, 0.006) * penv(1.0, [(0, 1), (1.0, 0)]) + thump(1.0, 100, 40, 0.2) * 0.7, 0.75)

    # ---------------------------------------------------------------- Bus Stop Mother: a lullaby, rain, a wail
    seed('bus_stop_mother')
    hum = np.zeros(int(SR * 2.4))
    for at, f in ((0.0, 262), (0.6, 247), (1.2, 220), (1.8, 247)):
        place(hum, voice(0.6, f, f, [(300, 120, 1.0), (900, 200, 0.2)], 0.2, 10) * penv(0.6, [(0, 0), (0.1, 1), (0.5, 0.8), (0.6, 0)]), at)
    put('bus_stop_mother', 'ambient', hum * 0.5 + bp(noise(2.4), 2500, 8000) * 0.05, 0.35)
    put('bus_stop_mother', 'attack', lp(noise(0.8), 600) * penv(0.8, [(0, 0), (0.6, 1), (0.8, 0)]) + crackle(0.8, 200) * penv(0.8, [(0, 0), (0.65, 1), (0.8, 0)]) * 0.8, 0.8)
    w = sum(voice(1.8, f, f * 1.25, VOW_A, 0.5, 16) * (1 + 0.3 * np.sin(2 * np.pi * 6 * t(1.8))) for f in (420, 445))
    put('bus_stop_mother', 'wail', w * penv(1.8, [(0, 0), (0.15, 1), (1.4, 0.9), (1.8, 0)]), 0.85, 6500)
    put('bus_stop_mother', 'hurt', lp(noise(0.3), 500) * penv(0.3, [(0, 1), (0.3, 0)]) + voice(0.3, 260, 230, VOW_O, 0.4, 10) * 0.4, 0.6)
    put('bus_stop_mother', 'death', voice(1.6, 240, 120, VOW_A, 0.3, 12) * penv(1.6, [(0, 0), (0.2, 0.8), (1.6, 0)]) + lp(noise(1.6), 300) * 0.3, 0.7)

    # ---------------------------------------------------------------- Mirror Twin: glass
    seed('mirror_twin')
    sh = sum(ring(f, 1.6, (1, 2.76, 5.4), (0.6, 0.3, 0.15), (1, 0.4, 0.2), 0.002) * (0.4 + 0.6 * np.sin(2 * np.pi * 0.5 * t(1.6) + i) ** 2)
             for i, f in enumerate((1320, 1760, 2093)))
    put('mirror_twin', 'ambient', sh * 0.6, 0.35)
    sl = hp(noise(0.5), 3000) * penv(0.5, [(0, 0), (0.38, 1), (0.42, 0.3), (0.5, 0)]) + ring(2400, 0.5, (1, 1.9, 3.1), (0.2, 0.1, 0.05)) * penv(0.5, [(0, 0), (0.4, 0), (0.42, 1), (0.5, 1)])
    put('mirror_twin', 'attack', sl, 0.8)
    put('mirror_twin', 'reflect', mx(ring(1975, 1.0, (1, 2.0, 3.0, 4.1), (0.5, 0.3, 0.2, 0.1)), burst(0.05, 0.01, 3000, 8000) * 0.6), 0.75)
    put('mirror_twin', 'hurt', crackle(0.35, 1200, 0.002) + ring(2600, 0.35, (1, 1.6), (0.1, 0.05)) * 0.5, 0.7)
    put('mirror_twin', 'death', crackle(1.2, 2200, 0.003) * penv(1.2, [(0, 1), (1.2, 0)]) + sh[:int(SR * 1.2)] * penv(1.2, [(0, 1), (1.2, 0)]) * 0.5, 0.8)

    # ---------------------------------------------------------------- School Bell: bronze
    seed('school_bell')
    bell = lambda f, sec, k=1.0: ring(f, sec, (0.5, 1, 1.19, 1.5, 2.0, 2.52), tuple(d * k for d in (2.5, 1.6, 1.2, 0.9, 0.6, 0.4)),
                                       (0.5, 1, 0.6, 0.45, 0.35, 0.2), 0.003)
    put('school_bell', 'ambient', bell(392, 1.6, 0.4) * 0.3 + ticks(1.6, 10, 0.01, 300, 2000) * 0.4, 0.3)
    put('school_bell', 'attack', mx(ring(700, 0.5, (1, 1.6, 2.4), (0.1, 0.06, 0.04)), thump(0.3, 140, 60, 0.06)), 0.8)
    toll = mx(bell(196, 4.0), thump(0.6, 70, 35, 0.2) * 0.8, burst(0.1, 0.02, 800, 4000) * 0.4)
    put('school_bell', 'toll', fadeout(toll, 1.0), 0.95, 7000)
    put('school_bell', 'hurt', mx(ring(523, 0.6, (1, 1.19, 2.0), (0.25, 0.2, 0.1)) * 0.7, burst(0.04, 0.01, 1000, 5000) * 0.5), 0.75)
    put('school_bell', 'death', fadeout(mx(bell(147, 2.5, 0.35) * jitter(2.5, 40, 0.5), thump(0.8, 60, 30, 0.3)), 0.8), 0.85)
    for cid in CURSES:
        for layer in layers(cid):
            assert f'curse/{cid}/{layer}' in out, (cid, layer)
    return out
