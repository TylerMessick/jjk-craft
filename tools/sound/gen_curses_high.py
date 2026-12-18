#!/usr/bin/env python3
"""Sounds of the Grade 2, Grade 1 and Special curses, synthesized from scratch (numpy) and encoded to OGG Vorbis.

Every curse has a "voice" (a base pitch, a roughness and a timbre) so its sounds belong together: spawn, death,
impact, one sound per attack, and the special keys its behaviour plays (a train horn, a bell toll, a choir...).
Writes assets/jjkcraft/sounds/curse/<id>/<key>.ogg, adds "curse.<id>.<key>" events to sounds.json (replacing only
its own keys) and subtitles to en_us.json.

Usage: python3 tools/sound/gen_curses_high.py <assets/jjkcraft dir>"""
import json, os, subprocess, sys, tempfile, wave, zlib
import numpy as np

SR = 44100
OUT = sys.argv[1] if len(sys.argv) > 1 else os.path.join(os.path.dirname(__file__), '..', '..', 'src', 'main', 'resources', 'assets', 'jjkcraft')


def T(sec): return np.arange(int(SR * sec)) / SR
def onepole(x, fc):
    a = np.exp(-2 * np.pi * fc / SR); y = np.empty_like(x); s = 0.0
    for i in range(len(x)): s = (1 - a) * x[i] + a * s; y[i] = s
    return y
def lp(x, fc): return onepole(onepole(x, fc), fc)
def hp(x, fc): return x - lp(x, fc)
def bp(x, lo, hi): return hp(lp(x, hi), lo)
def penv(sec, pts):
    t = T(sec); return np.interp(t, [p[0] for p in pts], [p[1] for p in pts])
def osc(freq): return np.sin(2 * np.pi * np.cumsum(freq) / SR)
def sweep(f0, f1, sec): return np.geomspace(f0, f1, int(SR * sec))
def harm(freq, n=8, tilt=1.2):
    out = np.zeros_like(freq)
    for k in range(1, n + 1):
        f = freq * k
        out += np.where(f < 9000, np.sin(2 * np.pi * np.cumsum(f) / SR) / k ** tilt, 0)
    return out
def sat(x, k): return np.tanh(x * k) / np.tanh(k)
def norm(x, pk=0.85): m = np.max(np.abs(x)) or 1; return x / m * pk
def fit(x, n): return x[:n] if len(x) >= n else np.concatenate([x, np.zeros(n - len(x))])
def mix(*xs):
    n = max(len(x) for x in xs); return sum(fit(x, n) for x in xs)


class Voice:
    def __init__(self, name, f0, rough, bright, seed):
        self.name, self.f0, self.rough, self.bright = name, f0, rough, bright
        self.rng = np.random.default_rng(zlib.crc32(name.encode()) + seed)

    def noise(self, sec): return self.rng.standard_normal(int(SR * sec))

    def growl(self, sec, f0, f1, amp=1.0):
        f = sweep(f0, f1, sec) * (1 + 0.04 * self.rough * self.noise(sec).cumsum() / np.sqrt(SR * sec + 1))
        v = harm(f, 10, 1.0 + 0.4 / max(0.2, self.bright))
        v *= 1 + 0.6 * self.rough * lp(self.noise(sec), 40)
        v = sat(v * (1 + 2 * self.rough), 1.5)
        return lp(v, 1500 + 3500 * self.bright) * amp

    def whoosh(self, sec, lo=300, hi=3000):
        n = self.noise(sec)
        return bp(n, lo, hi) * penv(sec, [(0, 0), (sec * 0.6, 1), (sec, 0)])

    def thump(self, sec=0.35, f0=110, f1=40):
        return osc(sweep(f0, f1, sec)) * np.exp(-T(sec) * 10) + lp(self.noise(sec), 900) * np.exp(-T(sec) * 25) * 0.6

    def crumble(self, sec):
        n = self.noise(sec) * (self.rng.random(int(SR * sec)) < 0.004)
        return lp(np.convolve(n, np.exp(-np.arange(400) / 60))[:int(SR * sec)], 2500) * penv(sec, [(0, 1), (sec, 0)])


def spawn(v):
    s = 1.4
    x = v.growl(s, v.f0 * 0.5, v.f0 * 0.9, 0.8) * penv(s, [(0, 0), (0.9, 1), (s, 0)])
    x += bp(v.noise(s), 400, 2400) * penv(s, [(0, 0), (0.6, 0.5), (s, 0)]) * 0.4
    return x


def death(v):
    s = 1.3
    x = v.growl(s, v.f0 * 1.3, v.f0 * 0.35, 1.0) * penv(s, [(0, 1), (0.2, 0.9), (s, 0)])
    x += v.crumble(s) * 1.5
    return x


def impact(v):
    return v.thump(0.4, 130 * v.bright + 60, 40) + bp(v.noise(0.4), 800, 4000) * np.exp(-T(0.4) * 30) * 0.5


def melee(v, pitch=1.0):
    s = 0.6
    x = v.whoosh(s, 250, 2500) * 0.8
    x += v.growl(s, v.f0 * 1.2 * pitch, v.f0 * 0.9 * pitch, 0.7) * penv(s, [(0, 0), (0.25, 1), (s, 0)])
    return x


def cast(v, hi=4000):
    s = 0.7
    x = v.whoosh(s, 600, hi)
    x += harm(sweep(v.f0 * 3, v.f0 * 5, s), 5) * penv(s, [(0, 0), (0.3, 0.5), (s, 0)]) * 0.4
    return x


def channel(v, sec=2.4, rise=1.3):
    f = sweep(v.f0, v.f0 * rise, sec)
    x = harm(f, 8) * 0.5 + harm(f * 1.5 * (1 + 0.004 * np.sin(2 * np.pi * 5 * T(sec))), 6) * 0.3
    x *= penv(sec, [(0, 0), (0.4, 1), (sec - 0.4, 1), (sec, 0)])
    x += bp(v.noise(sec), 200, 1200) * 0.15
    return lp(x, 2500 + 2000 * v.bright)


def scream(v, sec=1.2):
    f = sweep(v.f0 * 4, v.f0 * 2.5, sec) * (1 + 0.02 * np.sin(2 * np.pi * 7 * T(sec)))
    x = sat(harm(f, 12, 0.9), 2.5) * penv(sec, [(0, 0), (0.08, 1), (sec, 0)])
    return lp(x, 5000) + bp(v.noise(sec), 1500, 6000) * 0.3 * penv(sec, [(0, 0), (0.1, 1), (sec, 0)])


def choir(v, sec=3.0):
    t = T(sec)
    x = np.zeros_like(t)
    for k, r in enumerate((1, 1.19, 1.5, 2.0, 2.38)):
        f = v.f0 * 2 * r * (1 + 0.006 * np.sin(2 * np.pi * (4.5 + k * 0.7) * t + k))
        x += harm(f, 4, 1.6) * (0.6 if k else 1)
    x = bp(x, 300, 3000) * penv(sec, [(0, 0), (0.5, 1), (sec - 0.5, 1), (sec, 0)])
    return x


def horn(v, sec=1.6):
    t = T(sec)
    x = sum(harm(np.full_like(t, f), 8, 1.0) for f in (196, 247, 294)) * penv(sec, [(0, 0), (0.05, 1), (sec - 0.3, 1), (sec, 0)])
    return sat(lp(x, 2200), 1.4)


def train(v, sec=2.6):
    t = T(sec)
    x = lp(v.noise(sec), 200) * 1.5
    clack = np.zeros_like(t)
    for c in np.arange(0, sec, 0.18):
        i = int(c * SR)
        clack[i:i + 600] += np.exp(-np.arange(min(600, len(t) - i)) / 80)[:len(clack[i:i + 600])]
    x += bp(v.noise(sec), 1000, 4000) * lp(clack, 3000) * 2
    x += harm(np.full_like(t, 233), 6) * 0.3 * penv(sec, [(0, 0), (0.2, 1), (1.2, 1), (1.6, 0), (sec, 0)])
    return x * penv(sec, [(0, 0), (sec * 0.45, 1), (sec, 0)])


def bell(v, sec=2.4):
    t = T(sec)
    x = np.zeros_like(t)
    for r, d, a in ((1, 1.2, 1), (2.4, 0.9, 0.6), (3.9, 0.6, 0.4), (5.3, 0.4, 0.3)):
        x += np.sin(2 * np.pi * 180 * r * t) * np.exp(-t / d) * a
    return mix(x, v.thump(0.3, 80, 40) * 0.6)


def fire(v, sec=1.6):
    x = lp(v.noise(sec), 900) * (1 + 0.8 * lp(v.noise(sec), 6)) + bp(v.noise(sec), 2000, 6000) * 0.2
    x = x * penv(sec, [(0, 0), (0.2, 1), (sec - 0.3, 1), (sec, 0)])
    return x + (v.noise(sec) * (v.rng.random(int(SR * sec)) < 0.002)) * 0.6


def water(v, sec=2.0):
    t = T(sec)
    x = np.zeros_like(t)
    for c in v.rng.random(40) * sec:
        i = int(c * SR); n = min(2000, len(t) - i)
        f = 300 + v.rng.random() * 900
        x[i:i + n] += np.sin(2 * np.pi * np.cumsum(np.linspace(f, f * 1.8, n)) / SR) * np.exp(-np.arange(n) / 300)
    return x * 0.6 + lp(v.noise(sec), 500) * 0.3 * penv(sec, [(0, 0), (0.3, 1), (sec, 0)])


def wind_in(v, sec=2.6):
    f0 = np.geomspace(300, 1600, int(SR * sec))
    out = np.zeros(int(SR * sec)); n = v.noise(sec)
    for i in range(0, len(out), 2048):
        seg = n[max(0, i - 4096):i + 2048]
        y = bp(seg, f0[min(i, len(f0) - 1)] * 0.6, f0[min(i, len(f0) - 1)] * 1.6)
        out[i:i + 2048] = y[-len(out[i:i + 2048]):]
    return out * penv(sec, [(0, 0), (0.3, 1), (sec - 0.2, 1), (sec, 0)])


def tick(v, sec=0.5):
    t = T(sec)
    x = np.zeros_like(t)
    for c in np.arange(0, sec, 0.06):
        i = int(c * SR)
        m = min(300, len(t) - i)
        x[i:i + m] += (bp(v.noise(300 / SR), 2000, 7000) * np.exp(-np.arange(300) / 40))[:m]
    return x


def snip(v):
    s = 0.35
    x = bp(v.noise(s), 3000, 8000) * (np.exp(-T(s) * 40) + np.exp(-np.maximum(0, T(s) - 0.12) * 40) * (T(s) > 0.12))
    return x + np.sin(2 * np.pi * 2600 * T(s)) * np.exp(-T(s) * 30) * 0.3


def burst(v):
    s = 1.6
    return v.thump(s, 90, 30) * 1.2 + bp(v.noise(s), 300, 3000) * np.exp(-T(s) * 3) * 0.6 + v.growl(s, v.f0 * 2, v.f0 * 0.6, 0.5) * penv(s, [(0, 1), (s, 0)])


def phase(v):
    s = 1.6
    return mix(channel(v, s, 2.0), scream(v, s) * 0.5)


# ---------------------------------------------------------------------------------------------- the roster
V = {  # id: (f0, rough, bright)
    'smile_curse': (140, 0.3, 1.2), 'bridge_weeper': (180, 0.4, 0.8), 'rail_centipede': (70, 0.8, 0.6),
    'well_mouth': (55, 0.7, 0.4), 'doll_choir': (260, 0.2, 1.4), 'fog_tailor': (120, 0.3, 1.0),
    'prism_serpent': (90, 0.5, 1.3), 'tunnel_maw': (45, 0.9, 0.4), 'hanging_shrine': (110, 0.3, 0.9),
    'crowd_of_hands': (80, 0.9, 0.7), 'kiln_father': (50, 0.8, 0.5), 'orchard_widow': (160, 0.4, 0.9),
    'grave_bloom': (75, 0.6, 0.8), 'night_parade_herald': (100, 0.4, 1.0), 'shibuya_conductor': (95, 0.5, 1.1),
    'veil_keeper': (85, 0.4, 0.8), 'wanderer_of_ruin': (60, 0.7, 0.6),
}
MELEE = ('bite', 'reach', 'snatch', 'shears', 'whip', 'pole', 'punch', 'staff', 'slam', 'unveil', 'drag', 'shriek', 'rush')
CASTS = ('needles', 'shards', 'petals', 'fruit', 'roots', 'grasp', 'collapse', 'noose', 'ram', 'leap', 'topple', 'harvest', 'swallow', 'emerge', 'burrow', 'drum')
RECIPES = {
    ('bridge_weeper', 'weep'): lambda v: water(v, 2.2) + channel(v, 2.2, 0.8) * 0.4,
    ('bridge_weeper', 'wail'): lambda v: scream(v, 1.3),
    ('doll_choir', 'sing'): lambda v: choir(v, 3.0),
    ('doll_choir', 'break'): lambda v: mix(scream(v, 0.5), v.crumble(0.5)),
    ('doll_choir', 'shriek'): lambda v: scream(v, 0.8),
    ('rail_centipede', 'horn'): lambda v: horn(v, 1.5),
    ('rail_centipede', 'charge'): lambda v: horn(v, 1.0) * 0.6 + v.whoosh(1.0, 100, 800),
    ('rail_centipede', 'derail'): lambda v: mix(v.thump(0.9, 90, 30) * 1.5, v.crumble(1.2) * 2) + bp(v.noise(1.2), 2000, 7000) * np.exp(-T(1.2) * 4) * 0.4,
    ('well_mouth', 'pull'): lambda v: water(v, 2.6) * 0.5 + wind_in(v, 2.6) * 0.6 + channel(v, 2.6, 0.7) * 0.4,
    ('fog_tailor', 'fog'): lambda v: wind_in(v, 2.0) * 0.5 + channel(v, 2.0, 1.0) * 0.4,
    ('fog_tailor', 'snip_big'): snip,
    ('fog_tailor', 'stitch'): lambda v: mix(snip(v) * 0.6, tick(v, 0.3)),
    ('fog_tailor', 'blink'): lambda v: v.whoosh(0.4, 1500, 6000),
    ('smile_curse', 'teleport'): lambda v: v.whoosh(0.35, 2000, 7000) + harm(sweep(900, 1400, 0.35), 4) * np.exp(-T(0.35) * 8) * 0.3,
    ('prism_serpent', 'deflect'): lambda v: sum(np.sin(2 * np.pi * f * T(0.6)) * np.exp(-T(0.6) * 6) for f in (1800, 2650, 3900)) * 0.5,
    ('tunnel_maw', 'inhale'): lambda v: wind_in(v, 3.0),
    ('tunnel_maw', 'spit'): lambda v: v.thump(0.5, 70, 35) + v.whoosh(0.5, 200, 2000),
    ('hanging_shrine', 'toll'): bell,
    ('kiln_father', 'breath'): lambda v: fire(v, 1.8) + v.growl(1.8, 45, 60, 0.5),
    ('kiln_father', 'throw'): lambda v: v.whoosh(0.7, 200, 1500) + v.growl(0.7, 50, 70, 0.4),
    ('orchard_widow', 'grieve'): lambda v: scream(v, 2.0) * 0.4 + channel(v, 2.0, 0.85) * 0.5,
    ('grave_bloom', 'spores'): lambda v: wind_in(v, 1.6) * 0.4 + channel(v, 1.6, 0.9) * 0.4,
    ('night_parade_herald', 'gaze'): lambda v: fire(v, 1.4) * 0.6 + channel(v, 1.4, 1.2) * 0.4,
    ('night_parade_herald', 'procession'): lambda v: bell(v, 1.8) * 0.5 + tick(v, 1.8) * 0.4 + choir(v, 1.8) * 0.4,
    ('night_parade_herald', 'drum'): lambda v: v.thump(0.8, 70, 35) * 1.6,
    ('shibuya_conductor', 'last_train'): lambda v: mix(horn(v, 1.2) * 0.4, snip(v) * 0.3, tick(v, 1.2) * 0.4),
    ('shibuya_conductor', 'train'): train,
    ('shibuya_conductor', 'rush'): lambda v: tick(v, 0.4) + v.whoosh(0.4, 1000, 6000),
    ('veil_keeper', 'drape'): lambda v: v.whoosh(1.6, 80, 600) * 1.2 + channel(v, 1.6, 0.8) * 0.4,
    ('veil_keeper', 'gaze'): lambda v: channel(v, 1.4, 1.4) * 0.6 + bp(v.noise(1.4), 3000, 7000) * 0.1,
}
SPECIAL = ('grave_bloom', 'night_parade_herald', 'shibuya_conductor', 'veil_keeper', 'wanderer_of_ruin')
EXTRA = {'smile_curse': ['teleport'], 'rail_centipede': ['horn', 'derail'], 'doll_choir': ['break'],
         'fog_tailor': ['snip_big', 'stitch', 'blink'], 'prism_serpent': ['deflect'], 'tunnel_maw': ['spit'],
         'shibuya_conductor': ['train']}
SUB = {'spawn': 'appears', 'death': 'is exorcised', 'impact': 'strikes', 'phase': 'turns', 'burst': 'erupts'}


def keys_for(cid):
    data = json.load(open(os.path.join(OUT, '..', '..', 'data', 'jjkcraft', 'jjkcraft', 'curse', cid + '.json')))
    ks = ['spawn', 'death', 'impact'] + [a['id'] for a in data['attacks']] + EXTRA.get(cid, [])
    if cid in SPECIAL:
        ks += ['phase', 'burst']
    return ks


def make(cid, key):
    v = Voice(cid, *V[cid], seed=zlib.crc32(key.encode()) & 0xFFFF)
    if (cid, key) in RECIPES:
        return RECIPES[(cid, key)](v)
    if key == 'spawn': return spawn(v)
    if key == 'death': return death(v)
    if key == 'impact': return impact(v)
    if key == 'phase': return phase(v)
    if key == 'burst': return burst(v)
    if key in MELEE: return melee(v)
    if key in CASTS: return mix(cast(v), impact(v) * 0.3)
    return channel(v, 2.0)


def decoded(f): return subprocess.run(['ffmpeg', '-loglevel', 'error', '-i', f, '-f', 's16le', '-'], capture_output=True, check=True).stdout


def write(name, x):
    x = norm(lp(x, 9000), 0.8)
    x = np.concatenate([x, np.zeros(int(SR * 0.02))])
    dst = os.path.join(OUT, 'sounds', name + '.ogg')
    os.makedirs(os.path.dirname(dst), exist_ok=True)
    with tempfile.TemporaryDirectory() as td:
        wav, ogg = os.path.join(td, 'a.wav'), os.path.join(td, 'a.ogg')
        w = wave.open(wav, 'wb'); w.setnchannels(1); w.setsampwidth(2); w.setframerate(SR)
        w.writeframes((np.clip(x, -1, 1) * 32767).astype('<i2').tobytes()); w.close()
        subprocess.run(['ffmpeg', '-y', '-loglevel', 'error', '-i', wav, '-c:a', 'libvorbis', '-q:a', '3', '-fflags', '+bitexact', ogg], check=True)
        if not (os.path.exists(dst) and decoded(dst) == decoded(ogg)):
            os.replace(ogg, dst)


def main():
    sj_p, lang_p = os.path.join(OUT, 'sounds.json'), os.path.join(OUT, 'lang', 'en_us.json')
    sj = json.load(open(sj_p))
    lang = json.load(open(lang_p))
    names = {k.split('.')[-1]: v for k, v in lang.items() if k.startswith('entity.jjkcraft.')}
    n = 0
    for cid in V:
        for key in keys_for(cid):
            write(f'curse/{cid}/{key}', make(cid, key))
            ev = f'curse.{cid}.{key}'
            sj[ev] = {'subtitle': f'subtitles.jjkcraft.{ev}', 'sounds': [f'jjkcraft:curse/{cid}/{key}']}
            what = SUB.get(key, key.replace('_', ' '))
            lang[f'subtitles.jjkcraft.{ev}'] = f'{names.get(cid, cid)} {what}' if key in SUB else f'{names.get(cid, cid)}: {what}'
            n += 1
    json.dump(sj, open(sj_p, 'w'), indent=2)
    with open(lang_p, 'w') as f:
        json.dump(lang, f, indent=2, ensure_ascii=False)
        f.write('\n')
    print('curse sounds:', n)


if __name__ == '__main__':
    main()
