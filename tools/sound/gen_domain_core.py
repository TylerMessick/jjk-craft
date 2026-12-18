#!/usr/bin/env python3
"""Domain core sounds (M3): the expansion cast, barrier close/hit/break, collapse and the clash beat layers.
Original sound design synthesized from scratch (numpy) and encoded to OGG Vorbis with ffmpeg. Merges its events into
assets/jjkcraft/sounds.json without touching anything else there (gen.py rewrites the whole file; re-run this after it).
Usage: python3 tools/sound/gen_domain_core.py <assets/jjkcraft dir>"""
import json, os, subprocess, sys, tempfile, wave
import numpy as np

SR = 44100
OUT = sys.argv[1]
rng = np.random.default_rng(20261218)

def env(n, a, d, curve=4.0):
    x = np.arange(n) / SR
    return np.minimum(1, x / max(a, 1e-4)) * np.exp(-curve * np.maximum(0, x - a) / max(d, 1e-4))
def lp(x, fc):
    a = np.exp(-2 * np.pi * fc / SR)
    for _ in range(2):
        y = np.empty_like(x); s = 0.0
        for i, v in enumerate(x): s = (1 - a) * v + a * s; y[i] = s
        x = y
    return x
def hp(x, fc): return x - lp(x, fc)
def bp(x, lo, hi): return hp(lp(x, hi), lo)
def noise(sec): return rng.standard_normal(int(SR * sec))
def tone(freqs, sec):
    f = np.full(int(SR * sec), freqs) if np.isscalar(freqs) else freqs
    return np.sin(2 * np.pi * np.cumsum(f) / SR)
def sat(x, k): return np.tanh(x * k) / np.tanh(k)
def norm(x, peak=0.85): m = np.max(np.abs(x)) or 1; return x / m * peak
def fade(x, sec):
    n = min(len(x), int(SR * sec)); x = x.copy(); x[-n:] *= np.linspace(1, 0, n) ** 2; return x
def glide(f0, f1, sec, curve=1.0):
    n = int(SR * sec); s = np.linspace(0, 1, n) ** curve; return f0 * (f1 / f0) ** s
def cracks(sec, count, spread, hi=7000):
    n = int(SR * sec); y = np.zeros(n)
    for i in range(count):
        at = int(min(n - 1, abs(rng.normal(0, spread)) * SR))
        m = min(n - at, int(SR * rng.uniform(0.004, 0.02)))
        y[at:at + m] += hp(rng.standard_normal(m), 1500)[:m] * np.exp(-np.arange(m) / (SR * 0.003)) * rng.uniform(0.3, 1)
    return lp(y, hi)

S = {}
# cast: a held breath, then a low ink swell that rises into the barrier
n = int(SR * 1.3); x = bp(noise(1.3), 300, 1400) * env(n, 0.5, 0.6, 3) * 0.35
x += tone(glide(42, 64, 1.3), 1.3) * env(n, 0.35, 0.9, 2.5) * 0.8 + tone(glide(84, 128, 1.3), 1.3) * env(n, 0.4, 0.7, 3) * 0.25
x += lp(noise(1.3), 220) * env(n, 0.6, 0.5, 3) * 0.6
S['domain/cast'] = norm(fade(sat(x, 1.6), 0.2), 0.8)
# barrier close: a thick liquid rush climbing for one second, ending in a seal
n = int(SR * 1.4); rush = np.zeros(n); w = noise(1.4)
for i in range(0, n, 1024):
    f = 180 + 1400 * (i / n) ** 1.5; seg = w[max(0, i - 4096):i + 1024]; y = bp(seg, f * 0.5, f * 1.5); rush[i:i + 1024] = y[-len(rush[i:i + 1024]):]
x = rush * env(n, 0.9, 0.4, 4) * 1.2 + tone(glide(38, 55, 1.4), 1.4) * env(n, 0.8, 0.5, 3) * 0.7
seal_at = int(SR * 1.0); m = n - seal_at
x[seal_at:] += (tone(46, m / SR) * 0.9 + lp(noise(m / SR), 500) * 0.6) * np.exp(-np.arange(m) / (SR * 0.12))
S['domain/barrier_close'] = norm(fade(sat(x, 1.8), 0.15), 0.82)
# barrier hit: a dull heavy knock on a thick shell, with a short glassy ink crack
n = int(SR * 0.6); x = tone(glide(95, 55, 0.6), 0.6) * env(n, 0.002, 0.12, 5) * 1.0
x += lp(noise(0.6), 900) * env(n, 0.001, 0.05, 6) * 0.8 + cracks(0.6, 14, 0.05) * 0.7
x += (tone(1650, 0.6) * 0.2 + tone(2470, 0.6) * 0.12) * env(n, 0.001, 0.08, 5)
S['domain/barrier_hit'] = norm(fade(sat(x, 2.0), 0.1), 0.8)
# barrier break: the shell splits (a crack run), then shatters (dense glassy debris) over a low boom
n = int(SR * 2.0); x = cracks(2.0, 60, 0.18) * 1.1 + cracks(2.0, 200, 0.5, 9000) * env(n, 0.15, 0.6, 3) * 0.6
x += tone(glide(70, 30, 2.0, 0.6), 2.0) * env(n, 0.12, 0.9, 2.5) * 1.1 + lp(noise(2.0), 260) * env(n, 0.13, 0.7, 2.5) * 0.9
for f, a in ((1320, 0.16), (1980, 0.11), (2890, 0.08), (3710, 0.05)):
    x += tone(f * rng.uniform(0.98, 1.02), 2.0) * env(n, 0.16, 0.5, 4) * a
S['domain/barrier_break'] = norm(fade(sat(x, 1.8), 0.4), 0.85)
# collapse: the space empties: a reversed swell and a falling hollow tone
n = int(SR * 1.3); sw = bp(noise(1.3), 250, 2200) * env(n, 0.001, 0.6, 3)
x = sw[::-1] * 0.6 + tone(glide(120, 45, 1.3), 1.3) * env(n, 0.25, 0.8, 3) * 0.7 + lp(noise(1.3), 180) * env(n, 0.8, 0.4, 4) * 0.7
S['domain/collapse'] = norm(fade(sat(x, 1.5), 0.25), 0.78)
# clash beat: a deep double pulse, like two barriers pressing together
n = int(SR * 0.32); x = tone(glide(62, 48, 0.32), 0.32) * env(n, 0.004, 0.09, 5) + lp(noise(0.32), 300) * env(n, 0.002, 0.04, 6) * 0.5
x[int(SR * 0.09):] += (tone(glide(70, 52, 0.23), 0.23) * env(n - int(SR * 0.09), 0.003, 0.07, 5) * 0.6)[:n - int(SR * 0.09)]
S['domain/clash_beat'] = norm(fade(x, 0.05), 0.7)
# clash clean: a bright crack and a grinding push
n = int(SR * 0.5); x = cracks(0.5, 18, 0.03, 9000) * 1.2 + bp(noise(0.5), 700, 3000) * env(n, 0.005, 0.18, 4) * 0.5
x += tone(glide(180, 120, 0.5), 0.5) * env(n, 0.002, 0.12, 5) * 0.6
S['domain/clash_clean'] = norm(fade(sat(x, 2.2), 0.08), 0.8)
# clash miss: a muffled scrape
n = int(SR * 0.35); x = lp(noise(0.35), 600) * env(n, 0.01, 0.12, 4) + tone(glide(90, 70, 0.35), 0.35) * env(n, 0.003, 0.08, 5) * 0.4
S['domain/clash_miss'] = norm(fade(x, 0.06), 0.55)
# clash end: the grinding seam gives way: a long scrape into a boom
n = int(SR * 1.6); x = bp(noise(1.6), 400, 2600) * env(n, 0.3, 0.3, 5) * 0.8 + cracks(1.6, 70, 0.35) * 0.8
x += tone(glide(85, 34, 1.6, 0.7), 1.6) * env(n, 0.32, 0.8, 2.5) * 1.1 + lp(noise(1.6), 220) * env(n, 0.33, 0.6, 3) * 0.8
S['domain/clash_end'] = norm(fade(sat(x, 1.8), 0.3), 0.85)

def decoded(f): return subprocess.run(['ffmpeg', '-loglevel', 'error', '-i', f, '-f', 's16le', '-'], capture_output=True, check=True).stdout
for name, x in S.items():
    x = np.concatenate([x, np.zeros(int(SR * 0.02))])
    dst = os.path.join(OUT, 'sounds', name + '.ogg'); os.makedirs(os.path.dirname(dst), exist_ok=True)
    with tempfile.TemporaryDirectory() as td:
        wav, ogg = os.path.join(td, 'a.wav'), os.path.join(td, 'a.ogg')
        def write(x):
            w = wave.open(wav, 'wb'); w.setnchannels(1); w.setsampwidth(2); w.setframerate(SR)
            w.writeframes((np.clip(x, -1, 1) * 32767).astype('<i2').tobytes()); w.close()
            subprocess.run(['ffmpeg', '-y', '-loglevel', 'error', '-i', wav, '-c:a', 'libvorbis', '-q:a', '5', '-fflags', '+bitexact', ogg], check=True)
        write(x)
        for _ in range(4):
            pk = np.max(np.abs(np.frombuffer(decoded(ogg), '<i2'))) / 32767
            if pk < 0.97: break
            x = x * 0.93 / pk; write(x)
        if not (os.path.exists(dst) and decoded(dst) == decoded(ogg)):
            os.replace(ogg, dst)

EVENTS = {'domain.cast': 'domain/cast', 'domain.barrier_close': 'domain/barrier_close', 'domain.barrier_hit': 'domain/barrier_hit',
          'domain.barrier_break': 'domain/barrier_break', 'domain.collapse': 'domain/collapse', 'clash.beat': 'domain/clash_beat',
          'clash.clean': 'domain/clash_clean', 'clash.miss': 'domain/clash_miss', 'clash.end': 'domain/clash_end'}
path = os.path.join(OUT, 'sounds.json')
sj = json.load(open(path))
for k, v in EVENTS.items():
    sj[k] = {'subtitle': f'subtitles.jjkcraft.{k}', 'sounds': [f'jjkcraft:{v}']}
sj['voice.domain_expansion'] = {'sounds': []}
json.dump(sj, open(path, 'w'), indent=2)
print('domain core sounds:', ', '.join(S))
