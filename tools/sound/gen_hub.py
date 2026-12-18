#!/usr/bin/env python3
"""Hub and Finger Bearer sounds for Jujutsu Craft M4, synthesized from scratch (numpy) and encoded to OGG with ffmpeg.
Writes assets/jjkcraft/sounds/hub/*.ogg and sounds/finger_bearer/*.ogg and merges their events into sounds.json
(tools/sound/gen.py rewrites sounds.json: run this after it).
Usage: python3 tools/sound/gen_hub.py <assets/jjkcraft dir>"""
import json, os, subprocess, sys, tempfile, wave
import numpy as np

SR = 44100
OUT = sys.argv[1]
rng = np.random.default_rng(20261218)

def t(sec): return np.arange(int(round(SR * sec))) / SR
def env(n, a, d, curve=4.0):
    x = np.arange(n) / SR
    return np.minimum(1, x / max(a, 1e-4)) * np.exp(-curve * np.maximum(0, x - a) / max(d, 1e-4))
def lp(x, fc):
    """Two-pole low-pass response applied in the frequency domain (zero-phase)."""
    n = len(x); X = np.fft.rfft(x, n * 2); f = np.fft.rfftfreq(n * 2, 1 / SR)
    return np.fft.irfft(X / (1 + (f / fc) ** 2), n * 2)[:n]
def hp(x, fc): return x - lp(x, fc)
def bp(x, lo, hi): return hp(lp(x, hi), lo)
def noise(sec): return rng.standard_normal(int(round(SR * sec)))
def sat(x, k): return np.tanh(x * k) / np.tanh(k)
def norm(x, peak=0.85): m = np.max(np.abs(x)) or 1; return x / m * peak
def osc(freq, sec, kind='sin'):
    f = np.full(int(round(SR * sec)), freq) if np.isscalar(freq) else freq
    ph = 2 * np.pi * np.cumsum(f) / SR
    if kind == 'saw': return 2 * ((ph / (2 * np.pi)) % 1) - 1
    if kind == 'sq': return np.sign(np.sin(ph))
    return np.sin(ph)
def glide(a, b, sec, curve=1.0): return a + (b - a) * (np.linspace(0, 1, int(round(SR * sec))) ** curve)
def fit(x, n): return x[:n] if len(x) >= n else np.concatenate([x, np.zeros(n - len(x))])
def at(sec, x, total):
    y = np.zeros(int(round(SR * total))); i = int(round(SR * sec)); y[i:i + len(x)] += x[:max(0, len(y) - i)]; return y

def bell(f0, sec, partials=((1, 1), (2.0, .6), (2.76, .45), (5.4, .25), (8.9, .12)), decay=1.0):
    n = int(round(SR * sec)); x = np.zeros(n)
    for k, (r, a) in enumerate(partials):
        x += a * osc(f0 * r, sec) * env(n, 0.002, decay / (1 + k * 0.6), 3)
    return x
def thump(f0, sec, drop=0.5):
    return osc(glide(f0, f0 * drop, sec, 0.5), sec) * env(int(round(SR * sec)), 0.002, sec * 0.5, 5)
def growl(sec, f0, f1, rough=0.6, formants=((400, 900), (900, 1800))):
    f = glide(f0, f1, sec)
    f = f * (1 + 0.04 * np.sin(2 * np.pi * 7 * t(sec))) * (1 + rough * 0.06 * rng.standard_normal(len(f)).cumsum() / 300)
    src = osc(f, sec, 'saw') + 0.5 * osc(f * 0.5, sec, 'sq') * rough
    y = sum(bp(src, lo, hi) for lo, hi in formants) + bp(noise(sec), 300, 2500) * rough * 0.4
    return sat(y * 2, 2.5)
def wet(sec, density=40):
    n = int(round(SR * sec)); y = np.zeros(n)
    for i in np.nonzero(rng.random(n) < density / SR)[0]:
        L = int(SR * (0.01 + rng.random() * 0.03)); f = 300 + rng.random() * 900
        seg = osc(glide(f, f * 0.5, L / SR), L / SR) * np.exp(-np.arange(L) / (L / 3))
        y[i:i + L] += seg[:max(0, min(L, n - i))] * (0.3 + rng.random())
    return y
def clicks(sec, density, hi=3000):
    n = int(round(SR * sec)); y = np.zeros(n)
    for i in np.nonzero(rng.random(n) < density / SR)[0]:
        L = int(round(SR * 0.006)); seg = rng.standard_normal(L) * np.exp(-np.arange(L) / (L / 4))
        y[i:i + L] += seg[:max(0, min(L, n - i))]
    return bp(y, 600, hi)

S = {}
# ---- Jujutsu High
x = bp(noise(0.5), 1500, 7000) * env(int(round(SR * .5)), .01, .18, 3) * 0.5 + fit(thump(160, .3, .7), int(round(SR * .5))) * 0.3
x += fit(bp(noise(.35), 200, 900) * env(int(round(SR * .35)), .05, .2, 3) * 0.4, int(round(SR * .5)))
S['hub/board_open'] = norm(x, 0.6)
S['hub/mission_done'] = norm(bell(523, 2.2, decay=1.4) * 0.8 + fit(bell(784, 1.4, decay=0.8) * 0.3, int(round(SR * 2.2))), 0.7)
x = at(0, thump(70, .7, .6) * 1.2, 3.2) + at(0.02, bell(196, 3.1, decay=2.4), 3.2) + at(0.02, bell(294, 2.5, decay=1.6) * 0.5, 3.2)
x += at(0.5, thump(80, .5, .6) * 0.8, 3.2)
S['hub/promoted'] = norm(sat(x, 1.2), 0.85)
x = at(0, thump(65, .6, .6), 2.4) + at(0.28, thump(60, .7, .55) * 1.2, 2.4) + at(0.3, bell(110, 2.1, ((1, 1), (1.48, .5), (2.1, .4), (3.3, .2)), 2.2) * 0.6, 2.4)
S['hub/exam_begin'] = norm(sat(x, 1.3), 0.85)
x = fit(thump(120, .25, .5), int(round(SR * .4))) + bp(noise(.4), 500, 4000) * env(int(round(SR * .4)), .005, .08, 4) * 0.7
x += bp(noise(.4), 2000, 8000) * env(int(round(SR * .4)), .03, .2, 3) * glide(0, 1, .4) * 0.3
S['hub/examiner_strike'] = norm(sat(x, 1.6), 0.8)
x = fit(thump(55, 1.0, .5) * 1.4, int(round(SR * 1.2))) + lp(noise(1.2), 180) * env(int(round(SR * 1.2)), .01, .8, 3) * 2 + bp(noise(1.2), 800, 4000) * env(int(round(SR * 1.2)), .002, .1, 5) * 0.4
S['hub/examiner_stomp'] = norm(sat(x, 1.5), 0.85)
x = bp(noise(.6), 2500, 9000) * env(int(round(SR * .6)), .08, .3, 2) * (0.6 + 0.4 * np.sin(2 * np.pi * 26 * t(.6)))
S['hub/talisman'] = norm(x, 0.55)
n = 1.8
x = growl(n, 55, 38, 0.9, ((60, 300), (300, 700))) * env(int(round(SR * n)), .5, 1.0, 2) * 0.7
rev = bp(noise(n), 200, 3000) * np.linspace(0, 1, int(round(SR * n))) ** 3; rev *= (np.linspace(0, 1, int(round(SR * n))) < 0.82)
x += rev * 0.6 + at(1.45, thump(50, .35, .6), n) + clicks(n, 30, 1500) * 0.2
S['hub/room_shift'] = norm(sat(x, 1.3), 0.8)
x = bp(noise(1.2), 120, 1200) * env(int(round(SR * 1.2)), .2, .6, 2) + osc(glide(70, 40, 1.2), 1.2) * env(int(round(SR * 1.2)), .1, .7, 2) * 0.8 + wet(1.2, 25) * 0.3
S['hub/detention_gate'] = norm(sat(x, 1.4), 0.75)
x = bp(noise(.5), 1200, 7000) * env(int(round(SR * .5)), .002, .25, 2) * (0.5 + 0.5 * (rng.random(int(round(SR * .5))) > 0.6))
x = fit(x, int(round(SR * 2.0))) + at(0.25, bell(233, 1.7, ((1, 1), (1.19, .7), (2.6, .3)), 1.3) * 0.5, 2.0)
S['hub/vault_open'] = norm(x, 0.75)
x = clicks(.6, 120, 5000) * env(int(round(SR * .6)), .01, .4, 3) + wet(.6, 30) * 0.8 + lp(noise(.6), 300) * env(int(round(SR * .6)), .05, .3, 3)
S['hub/finger_eat'] = norm(sat(x, 1.5), 0.75)
# ---- Finger Bearer
n = 1.8
x = growl(n, 95, 70, 0.9) * env(int(round(SR * n)), .15, 1.1, 2) + growl(n, 140, 95, 0.6, ((700, 1500), (1500, 3200))) * env(int(round(SR * n)), .25, .9, 2) * 0.5
x += lp(noise(n), 160) * env(int(round(SR * n)), .1, 1.2, 2) * 1.5
S['finger_bearer/roar'] = norm(sat(x, 1.4), 0.9)
x = bp(noise(.5), 1500, 7000) * env(int(round(SR * .5)), .02, .12, 3) * glide(0.3, 1, .5) + wet(.5, 40) * 0.4 + fit(thump(140, .2, .5), int(round(SR * .5))) * 0.5
S['finger_bearer/claw'] = norm(sat(x, 1.5), 0.8)
x = growl(.8, 160, 110, 0.8) * env(int(round(SR * .8)), .05, .4, 3) * 0.8 + bp(noise(.8), 400, 3000) * env(int(round(SR * .8)), .15, .4, 2) * glide(0, 1, .8) * 0.8
S['finger_bearer/pounce'] = norm(sat(x, 1.4), 0.85)
x = fit(thump(48, 1.2, .5) * 1.6, int(round(SR * 1.4))) + lp(noise(1.4), 220) * env(int(round(SR * 1.4)), .005, .9, 3) * 2.2
x += clicks(1.4, 300, 4000) * env(int(round(SR * 1.4)), .002, .25, 4) * 1.0 + wet(1.4, 30) * env(int(round(SR * 1.4)), .01, .5, 3) * 0.5
S['finger_bearer/slam'] = norm(sat(x, 1.6), 0.9)
x = bp(noise(.7), 600, 5000) * env(int(round(SR * .7)), .005, .2, 3) + wet(.7, 90) * env(int(round(SR * .7)), .01, .5, 3) * 1.2 + fit(thump(90, .3, .5), int(round(SR * .7))) * 0.6
S['finger_bearer/sever'] = norm(sat(x, 1.6), 0.85)
x = wet(1.6, 50) * env(int(round(SR * 1.6)), .3, 1.0, 2) + clicks(1.6, 60, 2500) * 0.5 + growl(1.6, 50, 80, 0.5, ((80, 400),)) * env(int(round(SR * 1.6)), .4, .9, 2) * 0.5
S['finger_bearer/regrow'] = norm(sat(x, 1.3), 0.75)
x = growl(.9, 120, 80, 1.0, ((300, 800),)) * env(int(round(SR * .9)), .02, .35, 3) + wet(.9, 70) * 0.8 + at(0.35, bp(noise(.4), 300, 2500) * env(int(round(SR * .4)), .005, .2, 3), .9)
S['finger_bearer/spit'] = norm(sat(x, 1.5), 0.85)
n = 2.6
x = bp(noise(n), 300, 4000) * env(int(round(SR * n)), .6, .8, 2) * 0.6 + wet(n, 60) * env(int(round(SR * n)), .4, 1.4, 2)
x += growl(n, 45, 160, 1.0, ((200, 700), (700, 2000))) * env(int(round(SR * n)), 1.2, 1.2, 2) * 0.9
S['finger_bearer/mouth'] = norm(sat(x, 1.4), 0.9)
n = 2.6
x = growl(n, 210, 60, 0.9, ((500, 1200), (1200, 3000))) * env(int(round(SR * n)), .05, 1.6, 2) + wet(n, 40) * env(int(round(SR * n)), .8, 1.4, 2) * 0.8
x += at(1.1, thump(55, .8, .5) * 1.2, n)
S['finger_bearer/death'] = norm(sat(x, 1.4), 0.85)
x = clicks(1.0, 60, 4000) * (0.5 + 0.5 * np.sin(2 * np.pi * 3 * t(1.0)) ** 2) + wet(1.0, 8) * 0.3
S['finger_bearer/skitter'] = norm(x, 0.6)

for k in S:
    if k.startswith('finger_bearer'): S[k] = S[k] * 0.85   # headroom: Vorbis overshoots on dense growls

def decoded(f): return subprocess.run(['ffmpeg', '-loglevel', 'error', '-i', f, '-f', 's16le', '-'], capture_output=True, check=True).stdout
for name, x in S.items():
    x = np.concatenate([x, np.zeros(int(round(SR * 0.02)))])
    dst = os.path.join(OUT, 'sounds', name + '.ogg')
    os.makedirs(os.path.dirname(dst), exist_ok=True)
    with tempfile.TemporaryDirectory() as td:
        wav, ogg = os.path.join(td, 'a.wav'), os.path.join(td, 'a.ogg')
        w = wave.open(wav, 'wb'); w.setnchannels(1); w.setsampwidth(2); w.setframerate(SR)
        w.writeframes((np.clip(x, -1, 1) * 32767).astype('<i2').tobytes()); w.close()
        subprocess.run(['ffmpeg', '-y', '-loglevel', 'error', '-i', wav, '-c:a', 'libvorbis', '-q:a', '4', '-fflags', '+bitexact', ogg], check=True)
        if not (os.path.exists(dst) and decoded(dst) == decoded(ogg)): os.replace(ogg, dst)

sjp = os.path.join(OUT, 'sounds.json')
sj = json.load(open(sjp))
for name in S:
    grp, nm = name.split('/')
    k = f'{grp}.{nm}'
    sj[k] = {'subtitle': f'subtitles.jjkcraft.{k}', 'sounds': [f'jjkcraft:{name}']}
json.dump(sj, open(sjp, 'w'), indent=2)
print('hub sounds:', ', '.join(S))
