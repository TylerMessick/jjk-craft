#!/usr/bin/env python3
"""Original sound design for Jujutsu Craft, synthesized from scratch (numpy) and encoded to OGG Vorbis with ffmpeg.
Writes assets/jjkcraft/sounds/<group>/<name>.ogg and assets/jjkcraft/sounds.json.
Usage: python3 tools/sound/gen.py <assets/jjkcraft dir>"""
import json, os, subprocess, sys, tempfile, wave
import numpy as np

SR = 44100
OUT = sys.argv[1]
rng = np.random.default_rng(20261217)

def t(sec): return np.arange(int(SR * sec)) / SR
def env(n, a, d, curve=4.0):
    x = np.arange(n) / SR
    e = np.minimum(1, x / max(a, 1e-4)) * np.exp(-curve * np.maximum(0, x - a) / max(d, 1e-4))
    return e
def onepole_lp(x, fc):
    a = np.exp(-2 * np.pi * fc / SR); y = np.zeros_like(x); s = 0.0
    for i in range(len(x)): s = (1 - a) * x[i] + a * s; y[i] = s
    return y
def lp(x, fc): return onepole_lp(onepole_lp(x, fc), fc)
def hp(x, fc): return x - lp(x, fc)
def bp(x, lo, hi): return hp(lp(x, hi), lo)
def sweep_bp(x, f0, f1):
    # time-varying lowpass then highpass approximated in blocks
    out = np.zeros_like(x); n = len(x); blk = 512
    for i in range(0, n, blk):
        f = f0 + (f1 - f0) * (i / n)
        seg = x[max(0, i - 2048):i + blk]
        y = bp(seg, f * 0.5, f * 1.6)
        out[i:i + blk] = y[-len(x[i:i + blk]):]
    return out
def sine(f, sec, ph=0): return np.sin(2 * np.pi * np.cumsum(np.full(int(SR * sec), f) if np.isscalar(f) else f) / SR + ph)
def noise(sec): return rng.standard_normal(int(SR * sec))
def sat(x, k): return np.tanh(x * k) / np.tanh(k)
def norm(x, peak=0.9): m = np.max(np.abs(x)) or 1; return x / m * peak
def pad(x, sec): return np.concatenate([x, np.zeros(int(SR * sec))])

def crackle(sec, density, decay=0.004, hi=6000):
    n = int(SR * sec); y = np.zeros(n)
    hits = rng.random(n) < density / SR
    idx = np.nonzero(hits)[0]
    for i in idx:
        L = int(SR * decay * (0.5 + rng.random()))
        seg = rng.standard_normal(L) * np.exp(-np.arange(L) / (L / 4)) * (0.3 + rng.random())
        y[i:i + L] += seg[:max(0, min(L, n - i))]
    return hp(y, 900)

S = {}
# CE Reinforcement on: a cold ignition, filtered noise sweeping up over a sub thump, a breathy blue hiss tail
n = noise(0.7)
x = sweep_bp(n, 300, 3200) * env(len(n), 0.08, 0.35, 3) * 0.8
x += sine(np.linspace(70, 45, len(n)), 0.7) * env(len(n), 0.01, 0.18, 5) * 0.9
x += crackle(0.7, 60) * env(len(n), 0.05, 0.4, 3) * 0.5
S['reinforce/on'] = norm(sat(x, 1.5))
# aura loop: low hum with slow flame flutter and sparse crackle (seamless 2 s)
L = 2.0; tt = t(L)
hum = np.sin(2 * np.pi * 55 * tt) * 0.5 + np.sin(2 * np.pi * 110 * tt + 0.3) * 0.2
flutter = bp(noise(L), 200, 900) * (0.6 + 0.4 * np.sin(2 * np.pi * 3 * tt))
x = hum * 0.5 + flutter * 0.5 + crackle(L, 18) * 0.35
fade = int(SR * 0.05); x[:fade] *= np.linspace(0, 1, fade); x[-fade:] *= np.linspace(1, 0, fade)
S['reinforce/loop'] = norm(x, 0.5)
# reinforced hit: body thud, cloth slap, blue energy snap
n = noise(0.45)
x = sine(np.linspace(110, 40, len(n)), 0.45) * env(len(n), 0.002, 0.09, 4) * 1.2
x += lp(n, 1800) * env(len(n), 0.001, 0.05, 6) * 0.9
x += bp(n, 2500, 7000) * env(len(n), 0.0, 0.02, 8) * 0.6 + crackle(0.45, 140) * env(len(n), 0, 0.15, 4) * 0.5
S['reinforce/hit'] = norm(sat(x, 2.2))
# Black Flash crack: a hard electric snap, silence before it is in the cinematic
n = noise(0.6)
x = hp(n, 1500) * env(len(n), 0.0005, 0.03, 10) * 1.4
x += sine(np.linspace(2400, 300, len(n)), 0.6) * env(len(n), 0.0, 0.05, 8) * 0.5
x += crackle(0.6, 900, 0.002) * env(len(n), 0, 0.25, 3)
S['black_flash/crack'] = norm(sat(x, 3.0))
# Black Flash thunder: distorted thunderclap with a long rolling sub tail
n = noise(1.9)
boom = lp(n, 300) * env(len(n), 0.004, 0.9, 2.2)
clap = bp(n, 300, 4000) * env(len(n), 0.001, 0.12, 6)
roll = lp(noise(1.9), 120) * (0.5 + 0.5 * np.sin(2 * np.pi * 7 * t(1.9))) * env(len(n), 0.05, 1.2, 1.8)
sub = sine(np.linspace(60, 28, len(n)), 1.9) * env(len(n), 0.003, 0.7, 2.5)
x = boom * 1.5 + clap * 1.2 + roll * 0.8 + sub * 1.0
S['black_flash/thunder'] = norm(sat(x, 2.6))
# Black Flash tail: sparks sizzling out
n = noise(0.9)
x = crackle(0.9, 400, 0.003) * env(len(n), 0, 0.5, 2.5) + bp(n, 3000, 9000) * env(len(n), 0, 0.3, 3) * 0.3
S['black_flash/tail'] = norm(x, 0.7)
# The Zone: one deep heartbeat and a rising inner tone
tt = t(1.3)
beat = sine(np.linspace(60, 38, len(tt)), 1.3) * (env(len(tt), 0.005, 0.12, 5) + np.roll(env(len(tt), 0.005, 0.15, 5), int(SR * 0.28)) * 0.8)
rise = np.sin(2 * np.pi * np.cumsum(np.linspace(220, 660, len(tt))) / SR) * env(len(tt), 0.4, 0.5, 2) * 0.25
x = beat * 1.2 + rise + crackle(1.3, 40) * 0.2
S['zone/enter'] = norm(sat(x, 1.6))
# dummy hit: straw and wood thwack
n = noise(0.3)
x = bp(n, 400, 2500) * env(len(n), 0.001, 0.04, 7) + sine(np.linspace(180, 90, len(n)), 0.3) * env(len(n), 0.001, 0.06, 6) * 0.8
x += bp(noise(0.3), 1500, 5000) * env(len(n), 0.01, 0.1, 5) * 0.3
S['dummy/hit'] = norm(sat(x, 1.8), 0.8)

os.makedirs(os.path.join(OUT, 'sounds'), exist_ok=True)
for name, x in S.items():
    x = pad(x, 0.02)
    dst = os.path.join(OUT, 'sounds', name + '.ogg')
    os.makedirs(os.path.dirname(dst), exist_ok=True)
    with tempfile.NamedTemporaryFile(suffix='.wav', delete=False) as f:
        w = wave.open(f.name, 'wb'); w.setnchannels(1); w.setsampwidth(2); w.setframerate(SR)
        w.writeframes((np.clip(x, -1, 1) * 32767).astype('<i2').tobytes()); w.close()
        subprocess.run(['ffmpeg', '-y', '-loglevel', 'error', '-i', f.name, '-c:a', 'libvorbis', '-q:a', '5', dst], check=True)
        os.unlink(f.name)

events = {
    'reinforce.on': ['reinforce/on'], 'reinforce.loop': ['reinforce/loop'], 'reinforce.hit': ['reinforce/hit'],
    'black_flash.crack': ['black_flash/crack'], 'black_flash.thunder': ['black_flash/thunder'],
    'black_flash.tail': ['black_flash/tail'], 'zone.enter': ['zone/enter'], 'dummy.hit': ['dummy/hit'],
}
sj = {k: {'subtitle': f'subtitles.jjkcraft.{k}', 'sounds': [f'jjkcraft:{v}' for v in vs]} for k, vs in events.items()}
# voice-line slots ship empty so players can drop in their own resource pack (Design tab, Audio)
for v in ['voice.ce_reinforcement']:
    sj[v] = {'sounds': []}
json.dump(sj, open(os.path.join(OUT, 'sounds.json'), 'w'), indent=2)
print('sounds:', ', '.join(S))
