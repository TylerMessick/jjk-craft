#!/usr/bin/env python3
"""Shrine sounds (M5): Dismantle, Cleave, Dismantle Web, Fuga, World-Cutting Slash, Malevolent Shrine, finger unlock and
Takeover. Original sound design synthesized from scratch (numpy, FFT filters) and encoded to OGG Vorbis with ffmpeg.
Merges its events into assets/jjkcraft/sounds.json without touching anything else there, plus empty voice slots.
Usage: python3 tools/sound/gen_shrine.py [assets/jjkcraft dir]"""
import json, os, subprocess, sys, tempfile, wave
import numpy as np

SR = 44100
OUT = sys.argv[1] if len(sys.argv) > 1 else os.path.join(os.path.dirname(__file__), '..', '..', 'src', 'main', 'resources', 'assets', 'jjkcraft')
rng = np.random.default_rng(20261218)


def n_(sec): return int(SR * sec)
def env(n, a, d, curve=4.0):
    x = np.arange(n) / SR
    return np.minimum(1, x / max(a, 1e-4)) * np.exp(-curve * np.maximum(0, x - a) / max(d, 1e-4))
def filt(x, lo=None, hi=None, order=2):
    X = np.fft.rfft(x); f = np.fft.rfftfreq(len(x), 1 / SR)
    H = np.ones_like(f)
    if hi: H *= 1 / np.sqrt(1 + (f / hi) ** (2 * order))
    if lo: H *= 1 / np.sqrt(1 + (lo / np.maximum(f, 1e-3)) ** (2 * order))
    return np.fft.irfft(X * H, len(x))
def lp(x, fc): return filt(x, hi=fc)
def hp(x, fc): return filt(x, lo=fc)
def bp(x, lo, hi): return filt(x, lo=lo, hi=hi)
def noise(sec): return rng.standard_normal(n_(sec))
def tone(freqs, sec):
    f = np.full(n_(sec), freqs) if np.isscalar(freqs) else freqs
    return np.sin(2 * np.pi * np.cumsum(f) / SR)
def glide(f0, f1, sec, curve=1.0):
    s = np.linspace(0, 1, n_(sec)) ** curve; return f0 * (f1 / f0) ** s
def sat(x, k): return np.tanh(x * k) / np.tanh(k)
def norm(x, peak=0.85): m = np.max(np.abs(x)) or 1; return x / m * peak
def fade(x, sec):
    n = min(len(x), n_(sec)); x = x.copy(); x[-n:] *= np.linspace(1, 0, n) ** 2; return x
def at(buf, t, x, gain=1.0):
    i = n_(t); m = min(len(buf) - i, len(x))
    if m > 0: buf[i:i + m] += x[:m] * gain
    return buf
def swish(sec, f0, f1, a=0.01, curve=3.0):
    """A blade through air: band noise sweeping f0 -> f1."""
    n = n_(sec); w = noise(sec); y = np.zeros(n); seg = 1024
    for i in range(0, n, seg):
        t = i / n; f = f0 * (f1 / f0) ** t
        y[i:i + seg] = bp(w[i:i + seg * 2], f * 0.6, f * 1.6)[:len(y[i:i + seg])]
    return y * env(n, a, sec * 0.5, curve)
def slice_(sec=0.35, bright=1.0):
    """A clean cut: a hard high transient, a thin metallic ring and a short tear."""
    n = n_(sec); x = hp(noise(sec), 3500) * env(n, 0.0008, 0.018, 6) * 1.2 * bright
    for f, g in ((5200, 0.25), (7300, 0.16), (3100, 0.12)):
        x += tone(f * rng.uniform(0.98, 1.02), sec) * env(n, 0.0005, 0.09, 5) * g * bright
    x += bp(noise(sec), 900, 4000) * env(n, 0.004, 0.06, 5) * 0.6
    return x
def thud(sec, f0=70, f1=40, g=1.0):
    n = n_(sec); return (tone(glide(f0, f1, sec), sec) * env(n, 0.002, sec * 0.35, 4) + lp(noise(sec), 300) * env(n, 0.001, 0.05, 6) * 0.6) * g
def crackle(sec, rate, hi=7000):
    n = n_(sec); y = np.zeros(n)
    for _ in range(int(rate * sec)):
        i = rng.integers(0, n - 400); m = rng.integers(60, 400)
        y[i:i + m] += hp(rng.standard_normal(m), 1200) * np.exp(-np.arange(m) / rng.uniform(20, 90)) * rng.uniform(0.2, 1)
    return lp(y, hi)
def roar(sec, lo=150, hi=1400):
    return bp(noise(sec), lo, hi) * (0.7 + 0.3 * np.sin(np.arange(n_(sec)) / SR * 2 * np.pi * 7))

S = {}
# ---------------------------------------------------------------- Dismantle
S['shrine/dismantle_cast'] = norm(fade(swish(0.22, 2500, 7000, 0.004), 0.05), 0.55)
x = swish(0.18, 6000, 9000, 0.002, 5) * 0.8 + slice_(0.18, 0.5) * 0.4
S['shrine/dismantle_travel'] = norm(fade(x, 0.04), 0.7)
x = slice_(0.4) + thud(0.4, 160, 90, 0.35)
S['shrine/dismantle_impact'] = norm(fade(sat(x, 1.6), 0.08), 0.82)
# ---------------------------------------------------------------- Cleave
S['shrine/cleave_cast'] = norm(fade(swish(0.3, 500, 1800, 0.05, 3), 0.08), 0.6)
S['shrine/cleave_travel'] = norm(fade(swish(0.25, 900, 2600, 0.01, 4), 0.06), 0.55)
x = np.zeros(n_(0.7))
for k in range(5):
    at(x, 0.012 + k * 0.045, slice_(0.3, 1.0 - 0.1 * k), 1.0 - 0.12 * k)
at(x, 0.0, thud(0.6, 95, 45, 1.3))
at(x, 0.02, lp(noise(0.5), 700) * env(n_(0.5), 0.003, 0.12, 5), 0.8)
S['shrine/cleave_impact'] = norm(fade(sat(x, 1.8), 0.15), 0.86)
# ---------------------------------------------------------------- Dismantle Web
x = np.zeros(n_(0.4)); at(x, 0, swish(0.25, 2000, 6000, 0.005)); at(x, 0.06, swish(0.25, 2400, 7000, 0.005), 0.8)
S['shrine/web_cast'] = norm(fade(x, 0.06), 0.6)
x = swish(0.5, 3000, 5000, 0.04, 2) * (0.6 + 0.4 * np.sin(np.arange(n_(0.5)) / SR * 2 * np.pi * 38))
S['shrine/web_travel'] = norm(fade(x, 0.1), 0.55)
x = np.zeros(n_(0.45))
for k in range(9):
    at(x, k * 0.022 + rng.uniform(0, 0.006), slice_(0.2, rng.uniform(0.6, 1.0)), rng.uniform(0.5, 0.9))
at(x, 0, thud(0.3, 120, 70, 0.4))
S['shrine/web_impact'] = norm(fade(sat(x, 1.5), 0.08), 0.8)
# ---------------------------------------------------------------- Fuga
n = n_(1.4); x = roar(1.4, 200, 2500) * env(n, 0.25, 0.9, 2) * 0.7 + crackle(1.4, 90) * env(n, 0.3, 0.9, 2) * 0.6
x += tone(glide(60, 110, 1.4), 1.4) * env(n, 0.5, 0.6, 3) * 0.5
S['shrine/fuga_cast'] = norm(fade(sat(x, 1.5), 0.2), 0.75)
n = n_(0.6); x = slice_(0.6, 0.6) * 0.6 + roar(0.6, 300, 4000) * env(n, 0.005, 0.35, 3) + thud(0.6, 140, 70, 0.6)
S['shrine/fuga_travel'] = norm(fade(sat(x, 1.8), 0.1), 0.8)
n = n_(3.0); x = thud(3.0, 55, 26, 1.6) + lp(noise(3.0), 220) * env(n, 0.01, 1.2, 2.5) * 1.3
x += roar(3.0, 100, 1800) * env(n, 0.03, 1.6, 2) * 0.8 + crackle(3.0, 260) * env(n, 0.05, 2.2, 1.8) * 0.7
S['shrine/fuga_impact'] = norm(fade(sat(x, 2.2), 0.6), 0.9)
# ---------------------------------------------------------------- World-Cutting Slash
n = n_(1.8); x = tone(glide(36, 52, 1.8), 1.8) * env(n, 0.8, 0.8, 2) * 0.9 + bp(noise(1.8), 200, 900) * env(n, 1.0, 0.6, 2) * 0.3
x += tone(glide(72, 104, 1.8), 1.8) * env(n, 1.0, 0.6, 2) * 0.25
S['shrine/world_cast'] = norm(fade(sat(x, 1.4), 0.3), 0.7)
S['shrine/world_travel'] = norm(fade(swish(0.5, 8000, 1500, 0.002, 2), 0.1), 0.6)
n = n_(3.2); x = np.zeros(n)
at(x, 0, hp(noise(0.08), 2000) * env(n_(0.08), 0.0003, 0.02, 6), 1.6)          # the split itself: one dry crack
for f, g in ((2900, 0.3), (4400, 0.22), (6100, 0.15), (1700, 0.2)):            # space ringing after it
    at(x, 0, tone(f, 3.2) * env(n, 0.001, 1.2, 2.2), g)
at(x, 0, tone(glide(48, 22, 3.2, 0.6), 3.2) * env(n, 0.002, 1.4, 2.0), 1.4)    # the sub drop
at(x, 0.05, swish(1.5, 9000, 600, 0.01, 1.5), 0.5)
S['shrine/world_impact'] = norm(fade(sat(x, 1.6), 0.8), 0.9)
# ---------------------------------------------------------------- Malevolent Shrine
n = n_(0.9); x = crackle(0.9, 40, 3000) * 1.2 + tone(glide(140, 90, 0.9), 0.9) * env(n, 0.2, 0.5, 3) * 0.3
S['shrine/domain_creak'] = norm(fade(x, 0.2), 0.7)
n = n_(1.6); x = lp(noise(1.6), 160) * env(n, 0.4, 0.9, 2) * 1.2 + tone(glide(32, 28, 1.6), 1.6) * env(n, 0.3, 1.0, 2)
S['shrine/domain_rumble'] = norm(fade(sat(x, 1.5), 0.3), 0.85)
n = n_(1.5); x = bp(noise(1.5), 80, 600) * env(n, 0.5, 0.7, 2) * 0.8
for f in (62, 93, 124): x += tone(glide(f, f * 0.94, 1.5), 1.5) * env(n, 0.6, 0.7, 2.5) * 0.35
S['shrine/domain_gate'] = norm(fade(sat(x, 1.7), 0.3), 0.8)
n = n_(2.4); x = np.zeros(n)
for f in (110, 131, 165, 220, 262):
    x += tone(f * (1 + 0.003 * np.sin(np.arange(n) / SR * 2 * np.pi * rng.uniform(4, 6))), 2.4) * env(n, 0.6, 1.4, 2) * 0.2
x += bp(noise(2.4), 300, 2000) * env(n, 0.8, 1.2, 2) * 0.15
S['shrine/domain_choir'] = norm(fade(x, 0.5), 0.7)
n = n_(1.2); x = np.zeros(n)
for k in range(26):
    at(x, k * 0.04 + rng.uniform(0, 0.02), slice_(0.25, rng.uniform(0.4, 1.0)), rng.uniform(0.3, 0.8) * (1 - k / 40))
S['shrine/domain_storm'] = norm(fade(x, 0.25), 0.8)
x = slice_(0.3, 0.8) + swish(0.3, 5000, 2500, 0.002, 4) * 0.5
S['shrine/domain_slash'] = norm(fade(x, 0.06), 0.6)
# ---------------------------------------------------------------- fingers, Takeover
n = n_(1.2); x = tone(glide(55, 40, 1.2), 1.2) * env(n, 0.02, 0.6, 3) + crackle(1.2, 30, 2500) * 0.6
x += tone(glide(220, 160, 1.2), 1.2) * env(n, 0.05, 0.5, 3) * 0.2
S['shrine/unlock'] = norm(fade(sat(x, 1.6), 0.25), 0.8)
n = n_(2.0); x = tone(glide(40, 70, 2.0, 0.5), 2.0) * env(n, 0.05, 1.2, 2) * 1.0 + lp(noise(2.0), 400) * env(n, 0.03, 1.0, 2) * 0.7
x += slice_(2.0, 0.5) * 0.4
S['shrine/takeover'] = norm(fade(sat(x, 2.0), 0.4), 0.85)


def decoded(f): return subprocess.run(['ffmpeg', '-loglevel', 'error', '-i', f, '-f', 's16le', '-'], capture_output=True, check=True).stdout
for name, x in S.items():
    x = np.concatenate([x, np.zeros(n_(0.02))])
    dst = os.path.join(OUT, 'sounds', name + '.ogg'); os.makedirs(os.path.dirname(dst), exist_ok=True)
    with tempfile.TemporaryDirectory() as td:
        wav, ogg = os.path.join(td, 'a.wav'), os.path.join(td, 'a.ogg')
        def write(x):
            w = wave.open(wav, 'wb'); w.setnchannels(1); w.setsampwidth(2); w.setframerate(SR)
            w.writeframes((np.clip(x, -1, 1) * 32767).astype('<i2').tobytes()); w.close()
            subprocess.run(['ffmpeg', '-y', '-loglevel', 'error', '-i', wav, '-c:a', 'libvorbis', '-q:a', '4', '-fflags', '+bitexact', ogg], check=True)
        write(x)
        for _ in range(4):
            pk = np.max(np.abs(np.frombuffer(decoded(ogg), '<i2'))) / 32767
            if pk < 0.97: break
            x = x * 0.93 / pk; write(x)
        os.replace(ogg, dst)

EVENTS = {
    'dismantle.cast': 'shrine/dismantle_cast', 'dismantle.travel': 'shrine/dismantle_travel', 'dismantle.impact': 'shrine/dismantle_impact',
    'cleave.cast': 'shrine/cleave_cast', 'cleave.travel': 'shrine/cleave_travel', 'cleave.impact': 'shrine/cleave_impact',
    'dismantle_web.cast': 'shrine/web_cast', 'dismantle_web.travel': 'shrine/web_travel', 'dismantle_web.impact': 'shrine/web_impact',
    'fuga.cast': 'shrine/fuga_cast', 'fuga.travel': 'shrine/fuga_travel', 'fuga.impact': 'shrine/fuga_impact',
    'world_cutting_slash.cast': 'shrine/world_cast', 'world_cutting_slash.travel': 'shrine/world_travel',
    'world_cutting_slash.impact': 'shrine/world_impact',
    'malevolent_shrine.creak': 'shrine/domain_creak', 'malevolent_shrine.rumble': 'shrine/domain_rumble',
    'malevolent_shrine.gate': 'shrine/domain_gate', 'malevolent_shrine.choir': 'shrine/domain_choir',
    'malevolent_shrine.storm': 'shrine/domain_storm', 'malevolent_shrine.slash': 'shrine/domain_slash',
    'shrine.unlock': 'shrine/unlock', 'shrine.takeover': 'shrine/takeover',
}
path = os.path.join(OUT, 'sounds.json')
sj = json.load(open(path))
for k, v in EVENTS.items():
    sj[k] = {'subtitle': f'subtitles.jjkcraft.{k}', 'sounds': [f'jjkcraft:{v}']}
for v in ('dismantle', 'cleave', 'dismantle_web', 'fuga', 'world_cutting_slash', 'domain_malevolent_shrine'):
    sj['voice.' + v] = {'sounds': []}
json.dump(sj, open(path, 'w'), indent=2)
print('shrine sounds:', len(S))
