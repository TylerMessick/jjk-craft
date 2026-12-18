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


# ======================================================================== technique moves (M2+)
# Each move has three layers: <move>/cast, <move>/travel (a seamless loop) and <move>/impact, plus an empty voice slot.
# Every move reseeds its own generator, so adding or reordering moves never changes another move's sound,
# and the M1 sounds above keep their original random stream.
import zlib
MOVES = {}
def moveseed(name):
    global rng
    rng = np.random.default_rng(zlib.crc32(name.encode()))
def penv(sec, pts):
    """Piecewise-linear envelope over (time, value) points."""
    return np.interp(t(sec), [p[0] for p in pts], [p[1] for p in pts])
def expsweep(f0, f1, sec, k=1.0):
    u = t(sec) / sec
    return f0 * (f1 / f0) ** (u ** k)
def osc(f, ph=0.0): return np.sin(2 * np.pi * np.cumsum(f) / SR + ph)
def harm(f, nh=12, tilt=1.0, formants=None, top=7000):
    """Additive harmonic tone on a frequency track f; optional formant weighting [(center, width, gain)]."""
    phi = 2 * np.pi * np.cumsum(f) / SR; y = np.zeros(len(f))
    for k in range(1, nh + 1):
        fk = k * f; w = 1.0 / k ** tilt
        if formants is not None: w = w * (0.08 + sum(g * np.exp(-((fk - c) / bw) ** 2) for c, bw, g in formants))
        y += np.sin(k * phi) * w * (fk < top)
    return y
def loopify(x, sec, xf=0.15):
    """Cut a seamless loop of `sec` seconds out of a longer render: the tail crossfades into the head."""
    n = int(SR * sec); m = int(SR * xf)
    out = x[:n].copy(); fi = np.sin(np.linspace(0, np.pi / 2, m)) ** 2
    out[:m] = x[:m] * fi + x[n:n + m] * (1 - fi)
    return out
def tame(x, fc=8500): return lp(x, fc)  # rolls off piercing highs
def place(dst, src, at):
    i = int(SR * at); j = min(len(dst), i + len(src))
    if i < len(dst): dst[i:j] += src[:j - i]
    return dst
def bubbles(sec, rate, f0=180, f1=900, dur=0.035, rise=1.7):
    """Liquid blips: short sines gliding up in pitch, random times and sizes."""
    y = np.zeros(int(SR * sec)); n = int(rate * sec)
    for _ in range(n):
        f = f0 * (f1 / f0) ** rng.random(); d = dur * (0.5 + rng.random())
        L = int(SR * d); x = np.arange(L) / SR
        b = np.sin(2 * np.pi * np.cumsum(f * rise ** (x / d)) / SR) * np.exp(-x / (d / 3)) * (0.3 + 0.7 * rng.random())
        place(y, b, rng.random() * (sec - d))
    return y
def ticks(sec, rate, dur=0.004, lo=500, hi=3200):
    y = np.zeros(int(SR * sec)); n = int(rate * sec)
    for _ in range(n):
        L = int(SR * dur * (0.6 + rng.random()))
        b = rng.standard_normal(L) * np.exp(-np.arange(L) / (L / 4)) * (0.2 + 0.8 * rng.random())
        place(y, b, rng.random() * (sec - dur * 2))
    return bp(y, lo, hi)
def ring(f0, sec, ratios=(1, 2.32, 3.86, 5.2), decays=(1.0, 0.6, 0.35, 0.2), amps=(1, 0.6, 0.4, 0.25), detune=0.0):
    """Inharmonic metal ring; detune adds a beating twin to each partial."""
    x = t(sec); y = np.zeros(len(x))
    for r, d, a in zip(ratios, decays, amps):
        f = f0 * r
        if f > 7500: continue
        y += a * np.sin(2 * np.pi * f * x) * np.exp(-x / d)
        if detune: y += a * 0.6 * np.sin(2 * np.pi * f * (1 + detune) * x + 1.3) * np.exp(-x / d)
    return y
def thump(sec, f0=90, f1=35, decay=0.12, att=0.002):
    return sine(expsweep(f0, f1, sec, 0.5), sec) * env(int(SR * sec), att, decay, 4)
def burst(sec, decay, lo=None, hi=None, att=0.001, curve=5):
    n = noise(sec)
    if lo and hi: n = bp(n, lo, hi)
    elif hi: n = lp(n, hi)
    elif lo: n = hp(n, lo)
    return n * env(len(n), att, decay, curve)
def jitter(sec, rate=30, depth=0.8):
    """Rough random amplitude wobble (growl/tear texture)."""
    m = lp(noise(sec), rate); m = m / (np.max(np.abs(m)) or 1)
    return 1 - depth + depth * np.abs(m) * 1.6
def fadeout(x, sec):
    m = int(SR * sec); x = x.copy(); x[-m:] *= np.linspace(1, 0, m) ** 2; return x
def ink_rise(sec, depth=1.0):
    """Ten Shadows: inky liquid shadow welling up out of the ground."""
    sw = penv(sec, [(0, 0), (sec * 0.7, 1), (sec, 0.6)])
    body = lp(noise(sec), 500) * sw * 0.9 + bp(noise(sec), 120, 380) * sw * 0.6
    gl = sine(expsweep(60 * depth, 150 * depth, sec), sec) * sw * 0.35
    return body + gl + bubbles(sec, 22, 90, 420, 0.05) * sw * 0.8
def growl(sec, f=72, rough=1.0):
    ff = f * (1 + 0.04 * lp(noise(sec), 6) / 0.05)
    g = harm(ff, 30, 0.6, [(420, 160, 1.0), (950, 260, 0.6), (2300, 500, 0.2)])
    return g * jitter(sec, 28, 0.7 * rough)
def wingbeat():
    """One heavy wing stroke: a cloth-like whump and an air push."""
    x = lp(noise(0.32), 700) * penv(0.32, [(0, 0), (0.06, 1), (0.32, 0)]) * 1.2
    return x + thump(0.32, 75, 40, 0.08, 0.02) * 0.7 + bp(noise(0.32), 500, 2500) * penv(0.32, [(0, 0), (0.1, 0.3), (0.3, 0)])
def thunder(sec, crack=1.0):
    n = noise(sec)
    boom = lp(n, 280) * env(len(n), 0.006, sec * 0.45, 2.2)
    clap = bp(noise(sec), 300, 3500) * env(len(n), 0.001, 0.1, 6) * crack
    roll = lp(noise(sec), 110) * (0.55 + 0.45 * np.sin(2 * np.pi * 6 * t(sec))) * env(len(n), 0.08, sec * 0.6, 1.8)
    return boom * 1.4 + clap + roll * 0.9 + sine(expsweep(55, 26, sec), sec) * env(len(n), 0.004, sec * 0.35, 2.5)
def choir(sec, roots, rise=1.5, vowel_shift=True, vib=5.0):
    """Original wordless 'choir' made of formant-weighted harmonic voices rising in pitch."""
    y = np.zeros(int(SR * sec))
    for i, r in enumerate(roots):
        f = expsweep(r, r * rise, sec, 1.3) * (1 + 0.006 * np.sin(2 * np.pi * (vib + 0.37 * i) * t(sec) + i))
        for det in (-0.004, 0.0035):
            fm = [(700, 180, 1.0), (1150, 220, 0.55), (2600, 380, 0.25)]
            y += harm(f * (1 + det), 18, 1.1, fm)
    return y / len(roots)

M = {}
# --------------------------------------------------------------- Limitless
moveseed('infinity')
x = sine(41 + 0.0 * t(1.8), 1.8) * 0.7 + sine(41.7 + 0 * t(1.8), 1.8) * 0.5 + sine(82 + 0 * t(1.8), 1.8) * 0.3
x = x * penv(1.8, [(0, 0), (0.45, 1), (1.3, 0.85), (1.8, 0)])
x += sweep_bp(noise(1.8), 2600, 350) * penv(1.8, [(0, 0), (0.9, 0.5), (1.4, 0.15), (1.8, 0)]) * 0.6
x += (sine(660 + 0 * t(1.8), 1.8) + sine(663.5 + 0 * t(1.8), 1.8) * 0.8 + sine(990 + 0 * t(1.8), 1.8) * 0.3) * penv(1.8, [(0, 0), (0.6, 0.12), (1.8, 0)])
M['infinity/cast'] = norm(tame(sat(x, 1.3)), 0.85)
L = 2.0; x = t(L + 0.2)
h = np.sin(2 * np.pi * 40 * x) * 0.6 + np.sin(2 * np.pi * 80.5 * x) * 0.3 + np.sin(2 * np.pi * 120 * x) * 0.12
air = bp(noise(L + 0.2), 300, 900) * (0.6 + 0.4 * np.sin(2 * np.pi * 1.0 * x)) * 0.35
M['infinity/travel'] = norm(loopify(tame(h + air), L), 0.55)
x = thump(1.4, 95, 32, 0.14) * 1.2 + lp(noise(1.4), 600) * env(int(SR * 1.4), 0.002, 0.08, 5) * 0.8
x += sine(expsweep(440, 95, 1.4, 0.6), 1.4) * penv(1.4, [(0, 0), (0.02, 0.5), (1.4, 0)]) * 0.45
x += sine(expsweep(447, 97, 1.4, 0.6), 1.4) * penv(1.4, [(0, 0), (0.02, 0.3), (1.4, 0)]) * 0.45
M['infinity/impact'] = norm(tame(sat(x, 1.6)), 0.85)

moveseed('blue')
sw = penv(1.4, [(0, 0), (1.2, 1), (1.3, 0.2), (1.4, 0)])
x = sweep_bp(noise(1.4), 3000, 260) * sw ** 2 * 1.1 + sine(expsweep(48, 95, 1.4), 1.4) * sw * 0.7
x = place(x, burst(0.1, 0.02, hi=2000) * 0.6, 1.24)
M['blue/cast'] = norm(tame(sat(x, 1.4)), 0.85)
L = 1.5; x = t(L + 0.2)
vort = bp(noise(L + 0.2), 220, 1300) * (0.55 + 0.45 * np.sin(2 * np.pi * 6 * x)) * 0.7
drone = np.sin(2 * np.pi * 60 * x) * 0.5 + np.sin(2 * np.pi * 120 * x + 0.4) * 0.15
whis = np.sin(2 * np.pi * 300 * x + 2.5 * np.sin(2 * np.pi * 6 * x)) * 0.06
M['blue/travel'] = norm(loopify(tame(vort + drone + whis), L), 0.55)
n = int(SR * 2.0); x = np.zeros(n)
x = place(x, lp(noise(0.35), 1500) * penv(0.35, [(0, 0), (0.33, 1), (0.35, 0)]) ** 2, 0.0)
x = place(x, thump(1.6, 75, 28, 0.25) * 1.4 + lp(noise(1.6), 300) * env(int(SR * 1.6), 0.003, 0.45, 2.5), 0.35)
x = place(x, crackle(1.4, 260) * env(int(SR * 1.4), 0.0, 0.5, 3) * 0.5, 0.37)
M['blue/impact'] = norm(tame(fadeout(sat(x, 2.0), 0.3)), 0.9)

moveseed('red')
x = harm(expsweep(110, 420, 1.2, 1.4), 14, 1.0) * penv(1.2, [(0, 0), (1.05, 1), (1.2, 0.6)])
x = sat(x * 1.5, 2.0) * 0.6 + crackle(1.2, 30) * penv(1.2, [(0, 0), (1.2, 1)]) * 0.6
x += lp(noise(1.2), 900) * penv(1.2, [(0, 0), (1.1, 0.5), (1.2, 0.2)])
M['red/cast'] = norm(tame(x), 0.85)
L = 1.5; x = t(L + 0.2)
roar = lp(noise(L + 0.2), 2400) * jitter(L + 0.2, 18, 0.5) * 0.8
low = sat(np.sin(2 * np.pi * 70 * x) + 0.5 * np.sin(2 * np.pi * 140 * x), 2.0) * 0.5
M['red/travel'] = norm(loopify(tame(roar + low), L), 0.6)
n = int(SR * 2.2); x = np.zeros(n)
x += burst(2.2, 0.15, 200, 5000) * 1.5
x += thump(2.2, 85, 24, 0.5, 0.001) * 1.6
x += lp(noise(2.2), 420) * env(n, 0.002, 0.8, 2.4) * 1.4
x += crackle(2.2, 500, 0.003) * env(n, 0.0, 0.7, 2.5) * 0.7
M['red/impact'] = norm(tame(fadeout(sat(x, 3.0), 0.4), 6500), 0.85)

moveseed('maximum_blue')
sw = penv(2.3, [(0, 0), (2.0, 1), (2.2, 0.3), (2.3, 0)])
x = sweep_bp(noise(2.3), 2200, 140) * sw ** 2 * 1.2 + sine(expsweep(24, 58, 2.3), 2.3) * sw * 1.0
x += lp(harm(expsweep(42, 60, 2.3), 10, 0.8), 320) * sw * 0.8
M['maximum_blue/cast'] = norm(tame(sat(x, 1.6)), 0.88)
L = 2.0; x = t(L + 0.2)
lo_ = bp(noise(L + 0.2), 60, 400) * (0.6 + 0.4 * np.sin(2 * np.pi * 2 * x)) * 0.9
sub = np.sin(2 * np.pi * 30 * x) * 0.6 + np.sin(2 * np.pi * 60.5 * x) * 0.2
wind = bp(noise(L + 0.2), 500, 2000) * (0.5 + 0.5 * np.sin(2 * np.pi * 3 * x + 1)) * 0.3
M['maximum_blue/travel'] = norm(loopify(tame(lo_ + sub + wind), L), 0.6)
n = int(SR * 2.4); x = np.zeros(n)
x = place(x, lp(noise(0.25), 1000) * penv(0.25, [(0, 0), (0.24, 1), (0.25, 0)]) ** 2, 0.0)
x = place(x, thump(2.1, 65, 20, 0.45) * 1.8 + lp(noise(2.1), 150) * env(int(SR * 2.1), 0.004, 1.0, 2.0) * 1.5, 0.25)
for k in range(6): x = place(x, burst(0.12, 0.03, 250, 1800) * (0.6 - 0.07 * k), 0.27 + 0.11 * k + 0.03 * rng.random())
x = place(x, crackle(1.8, 220) * env(int(SR * 1.8), 0, 0.7, 2.5) * 0.4, 0.3)
M['maximum_blue/impact'] = norm(tame(fadeout(sat(x, 2.4), 0.4)), 0.85)

moveseed('hollow_purple')
c = choir(2.4, [110, 165, 220, 277], 1.6) * penv(2.4, [(0, 0), (1.8, 1), (2.25, 1.1), (2.4, 0.2)])
wn = bp(noise(2.4), 600, 5000) * penv(2.4, [(0, 0), (2.2, 0.35), (2.4, 0)])
sub = sine(expsweep(35, 60, 2.4), 2.4) * penv(2.4, [(0, 0), (2.2, 0.8), (2.4, 0.1)])
M['hollow_purple/cast'] = norm(tame(sat(c * 1.2 + wn + sub, 1.4)), 0.88)
L = 2.0; x = t(L + 0.2)
tear = lp(noise(L + 0.2), 3000) * jitter(L + 0.2, 45, 0.9) * 0.7
cl = sum(np.sin(2 * np.pi * f * x) for f in (55, 58.5, 61.5)); cl = sat(cl, 1.5) * 0.4
pad_ = sum(np.sin(2 * np.pi * f * x) * a for f, a in ((220, 0.15), (330, 0.1), (440.5, 0.07)))
M['hollow_purple/travel'] = norm(loopify(tame(tear + cl + pad_), L), 0.6)
n = int(SR * 2.45); x = np.zeros(n)
x += hp(noise(2.45), 500) * jitter(2.45, 60, 1.0) * env(n, 0.001, 0.25, 4) * 1.2
x += thump(2.45, 72, 18, 0.6, 0.002) * 1.8
x += lp(noise(2.45), 500) * env(n, 0.003, 1.2, 2.0) * 1.3
x += lp(noise(2.45), 90) * env(n, 0.1, 1.6, 1.6) * 1.2
x += choir(2.45, [220, 330], 0.7, vib=4.0) * env(n, 0.05, 1.3, 2.0) * 0.25
M['hollow_purple/impact'] = norm(tame(fadeout(sat(x, 2.8), 0.6)), 0.85)

# --------------------------------------------------------------- Ten Shadows
moveseed('divine_dogs')
x = ink_rise(1.8)
g = growl(1.3, 70) * penv(1.3, [(0, 0), (0.3, 1), (1.0, 0.9), (1.3, 0)]) * 0.5
M['divine_dogs/cast'] = norm(tame(place(x, g, 0.5)), 0.85)
L = 1.5; x = np.zeros(int(SR * (L + 0.2)))
for k in range(4):
    for off in (0.0, 0.09):  # gallop: two paws per beat
        x = place(x, lp(noise(0.08), 900) * env(int(SR * 0.08), 0.002, 0.02, 6) * 0.9 + thump(0.08, 110, 60, 0.02) * 0.6, k * 0.375 + off)
x += growl(L + 0.2, 64, 0.6) * 0.12 + lp(noise(L + 0.2), 400) * 0.08
M['divine_dogs/travel'] = norm(loopify(tame(x), L), 0.6)
n = int(SR * 1.0); x = np.zeros(n)
x = place(x, burst(0.05, 0.006, hi=3500) * 1.3 + thump(0.05, 220, 120, 0.01) * 0.8, 0.0)
x = place(x, bp(noise(0.3), 500, 2500) * jitter(0.3, 70, 1.0) * penv(0.3, [(0, 0), (0.03, 1), (0.3, 0)]) * 0.8, 0.04)
x = place(x, growl(0.7, 80) * penv(0.7, [(0, 0), (0.08, 1), (0.7, 0)]) * 0.5, 0.15)
M['divine_dogs/impact'] = norm(tame(sat(x, 1.8)), 0.88)

moveseed('nue')
x = ink_rise(1.8) * 0.8
for at in (0.6, 1.05, 1.4): x = place(x, wingbeat(), at)
x += crackle(1.8, 25) * penv(1.8, [(0, 0), (1.8, 0.6)]) * 0.4
M['nue/cast'] = norm(tame(x), 0.85)
L = 1.6; x = np.zeros(int(SR * (L + 0.4)))
for k in range(5): x = place(x, wingbeat() * 0.9, k * 0.4)
x += crackle(L + 0.4, 15) * 0.25 + bp(noise(L + 0.4), 400, 1600) * 0.08
M['nue/travel'] = norm(loopify(tame(x), L), 0.6)
n = int(SR * 2.3); x = np.zeros(n)
x += hp(noise(2.3), 1200) * env(n, 0.0005, 0.03, 10) * 1.2 + crackle(2.3, 700, 0.002) * env(n, 0, 0.2, 3) * 0.8
x = x + place(np.zeros(n), thunder(2.2), 0.04)
M['nue/impact'] = norm(tame(fadeout(sat(x, 2.4), 0.4)), 0.85)

moveseed('toad')
x = ink_rise(1.4) * 0.8
def croak(sec=0.32, f=26, res=(240, 620)):
    y = np.zeros(int(SR * sec)); L = int(SR * 0.03); xx = np.arange(L) / SR
    pulse = sum(np.sin(2 * np.pi * r * xx) * a for r, a in zip(res, (1, 0.5))) * np.exp(-xx / 0.008)
    for k in range(int(sec * f)): place(y, pulse * (0.6 + 0.4 * rng.random()), k / f)
    return y * penv(sec, [(0, 0), (0.04, 1), (sec, 0.3)])
x = place(x, croak() * 0.9, 0.7); x = place(x, croak(0.28, 24) * 0.8, 1.05)
M['toad/cast'] = norm(tame(x), 0.85)
L = 1.0; x = t(L + 0.2)
lash = bp(noise(L + 0.2), 300, 1800) * (0.5 + 0.5 * np.sin(2 * np.pi * 2 * x)) ** 2 * 0.7
lash += bubbles(L + 0.2, 10, 200, 700, 0.03) * 0.4
M['toad/travel'] = norm(loopify(tame(lash), L), 0.55)
n = int(SR * 0.9); x = np.zeros(n)
x += lp(noise(0.9), 2000) * env(n, 0.001, 0.03, 6) * 1.2 + thump(0.9, 130, 60, 0.05) * 0.8
x = place(x, sine(expsweep(320, 170, 0.5), 0.5) * jitter(0.5, 40, 0.8) * penv(0.5, [(0, 0), (0.05, 0.5), (0.5, 0)]), 0.08)
x = place(x, bubbles(0.6, 25, 250, 900, 0.025) * penv(0.6, [(0, 1), (0.6, 0)]) * 0.6, 0.06)
M['toad/impact'] = norm(tame(sat(x, 1.6)), 0.88)

moveseed('max_elephant')
x = ink_rise(2.0, 0.8) * 1.0
horn = harm(expsweep(68, 88, 1.2, 0.8), 26, 0.9, [(520, 180, 1.0), (1250, 300, 0.7), (2500, 500, 0.25)])
horn *= penv(1.2, [(0, 0), (0.4, 0.8), (1.0, 1), (1.2, 0)]) * (1 + 0.05 * np.sin(2 * np.pi * 5.5 * t(1.2)))
M['max_elephant/cast'] = norm(tame(place(x, sat(horn, 1.6) * 0.45, 0.75)), 0.88)
L = 2.0; x = t(L + 0.2)
flood = lp(noise(L + 0.2), 1200) * (0.75 + 0.25 * np.sin(2 * np.pi * 1.5 * x)) + bp(noise(L + 0.2), 1000, 4000) * 0.25
flood += bubbles(L + 0.2, 45, 120, 600, 0.05) * 0.5 + lp(noise(L + 0.2), 90) * 0.8
M['max_elephant/travel'] = norm(loopify(tame(flood), L), 0.6)
n = int(SR * 2.4); x = np.zeros(n)
x += lp(noise(2.4), 400) * env(n, 0.004, 0.5, 2.5) * 1.5 + thump(2.4, 70, 25, 0.35) * 1.4
x += bp(noise(2.4), 800, 5000) * env(n, 0.01, 0.6, 2.5) * 0.9
x += bubbles(2.4, 60, 150, 800, 0.05) * env(n, 0.2, 1.2, 2.0) * 0.7
x += lp(noise(2.4), 1500) * env(n, 0.2, 1.0, 2.0) * 0.4
M['max_elephant/impact'] = norm(tame(fadeout(sat(x, 2.0), 0.5)), 0.85)

moveseed('rabbit_escape')
x = ink_rise(1.2) * 0.6
x = place(x, bubbles(0.9, 45, 500, 1500, 0.015, 2.2) * penv(0.9, [(0, 0.3), (0.2, 1), (0.9, 0.3)]) * 0.9, 0.3)
M['rabbit_escape/cast'] = norm(tame(x), 0.85)
L = 1.5; x = ticks(L + 0.2, 75, 0.004, 400, 3000) * 1.0 + bp(noise(L + 0.2), 800, 3000) * 0.05
x += ticks(L + 0.2, 40, 0.006, 150, 900) * 0.6
M['rabbit_escape/travel'] = norm(loopify(tame(x), L), 0.55)
n = int(SR * 0.9); x = lp(noise(0.9), 1500) * env(n, 0.005, 0.12, 4) * 0.9
x += ticks(0.9, 90, 0.004, 400, 3000) * penv(0.9, [(0, 1), (0.9, 0)]) ** 2 * 1.0
M['rabbit_escape/impact'] = norm(tame(x), 0.85)

moveseed('shadow_travel')
x = sine(expsweep(230, 65, 1.0, 0.7), 1.0) * penv(1.0, [(0, 0), (0.05, 1), (1.0, 0)]) * 0.8
x = pad(x, 0.3) + lp(noise(1.3), 450) * penv(1.3, [(0, 0), (0.3, 0.8), (1.3, 0)]) * 0.7 + bubbles(1.3, 20, 80, 300, 0.06) * penv(1.3, [(0, 0.5), (0.5, 1), (1.3, 0)]) * 0.6
M['shadow_travel/cast'] = norm(tame(x), 0.85)
L = 2.0; x = t(L + 0.2)
flow = lp(noise(L + 0.2), 400) * (0.7 + 0.3 * np.sin(2 * np.pi * 0.5 * x)) + lp(bubbles(L + 0.2, 8, 80, 260, 0.08), 600) * 0.6
M['shadow_travel/travel'] = norm(loopify(tame(flow), L), 0.5)
n = int(SR * 1.1); x = sine(expsweep(70, 260, 0.45, 1.5), 0.45) * penv(0.45, [(0, 0), (0.3, 1), (0.45, 0)]) * 0.8
x = pad(x, 0.65) + place(np.zeros(n), bp(noise(0.6), 300, 2500) * env(int(SR * 0.6), 0.005, 0.15, 4) * 0.7 + bubbles(0.6, 30, 200, 900, 0.03) * 0.5, 0.4)
M['shadow_travel/impact'] = norm(tame(x), 0.85)

# --------------------------------------------------------------- Straw Doll
def flick(f0):
    """A nail flicked off the fingers: tiny click and a short bright ring, kept out of the piercing range."""
    return burst(0.15, 0.002, 800, 4000) * 0.6 + ring(f0, 0.15, (1, 1.83, 2.94), (0.05, 0.03, 0.02), (1, 0.5, 0.25))
moveseed('nail_volley')
n = int(SR * 0.9); x = np.zeros(n)
for k, at in enumerate((0.0, 0.07, 0.15, 0.22, 0.31)): x = place(x, flick(1150 + 90 * k + 60 * rng.random()) * (1 - 0.08 * k), at)
x += sweep_bp(noise(0.9), 600, 2400) * penv(0.9, [(0, 0), (0.2, 0.35), (0.6, 0)])
M['nail_volley/cast'] = norm(tame(x), 0.8)
L = 1.0; x = t(L + 0.2)
whirr = bp(noise(L + 0.2), 1800, 3800) * (0.5 + 0.5 * np.sin(2 * np.pi * 8 * x)) * 0.35
whirr += np.sin(2 * np.pi * 1500 * x + 3 * np.sin(2 * np.pi * 8 * x)) * 0.05 + bp(noise(L + 0.2), 300, 1000) * 0.15
M['nail_volley/travel'] = norm(loopify(tame(whirr, 6000), L), 0.45)
n = int(SR * 0.9); x = np.zeros(n)
for k, at in enumerate((0.0, 0.06, 0.13, 0.2)):
    th = lp(noise(0.12), 1500) * env(int(SR * 0.12), 0.001, 0.02, 6) + thump(0.12, 230, 120, 0.025) * 0.8
    x = place(x, th + ring(900 + 70 * k, 0.12, (1, 2.1), (0.02, 0.01), (0.3, 0.1)), at)
M['nail_volley/impact'] = norm(tame(sat(x, 1.8)), 0.85)

moveseed('hairpin')
n = int(SR * 0.9); x = burst(0.9, 0.004, 600, 3500) * 1.2
x += sine(expsweep(300, 900, 0.9, 0.8), 0.9) * penv(0.9, [(0, 0), (0.1, 0.2), (0.8, 0.3), (0.9, 0)]) * 0.5
x += lp(crackle(0.9, 80), 5000) * penv(0.9, [(0, 0), (0.9, 1)]) * 0.6
M['hairpin/cast'] = norm(tame(x, 7000), 0.8)
L = 1.0; x = t(L + 0.2)
fizz = lp(crackle(L + 0.2, 160, 0.003), 5000) * 0.8 + np.sin(2 * np.pi * 110 * x) * 0.2 + bp(noise(L + 0.2), 2000, 5000) * 0.05
M['hairpin/travel'] = norm(loopify(tame(fizz), L), 0.5)
n = int(SR * 1.4); x = np.zeros(n)
for k, at in enumerate((0.0, 0.11, 0.19, 0.34, 0.43)):
    pop = burst(0.25, 0.025, 300, 3000) * 1.2 + thump(0.25, 140, 45, 0.05) * 1.1
    x = place(x, pop * (1 - 0.1 * k), at + 0.02 * rng.random())
x += crackle(1.4, 120) * env(n, 0, 0.6, 3) * 0.4
M['hairpin/impact'] = norm(tame(fadeout(sat(x, 2.5), 0.3)), 0.85)

moveseed('resonance')
n = int(SR * 2.3); x = burst(2.3, 0.01, 400, 5000) * 0.9
x += ring(520, 2.3, (1, 2.11, 3.32, 4.63), (1.6, 0.9, 0.5, 0.3), (1, 0.55, 0.35, 0.2), detune=0.004) * 0.8
x += thump(2.3, 60, 32, 0.4, 0.003) * 1.4 + lp(noise(2.3), 200) * env(n, 0.01, 0.6, 2.5) * 0.6
x += sat(np.sin(2 * np.pi * 46 * t(2.3)), 2.0) * penv(2.3, [(0, 0), (0.3, 0.3), (2.0, 0.2), (2.3, 0)])
M['resonance/cast'] = norm(tame(fadeout(x, 0.3)), 0.88)
L = 1.5; x = t(L + 0.2)
hum = sum(a * np.sin(2 * np.pi * f * x) for f, a in ((520, 0.3), (522, 0.25), (1097.3, 0.12), (1100, 0.1), (46, 0.5)))
hum *= 0.8 + 0.2 * np.sin(2 * np.pi * (2 / L) * x)
M['resonance/travel'] = norm(loopify(tame(hum), L), 0.5)
n = int(SR * 1.8); x = thump(1.8, 70, 28, 0.35, 0.002) * 1.6 + lp(noise(1.8), 300) * env(n, 0.003, 0.4, 3) * 1.0
x += sat(ring(480, 1.8, (1, 2.11, 3.32), (0.8, 0.4, 0.25), (1, 0.6, 0.3), detune=0.01) * 2.5, 2.5) * 0.4
x += lp(noise(1.8), 100) * env(n, 0.05, 0.9, 2) * 0.8
M['resonance/impact'] = norm(tame(fadeout(sat(x, 1.8), 0.4)), 0.85)

moveseed('hammer_slam')
x = sweep_bp(noise(0.8), 300, 1300) * penv(0.8, [(0, 0), (0.55, 1), (0.8, 0)]) ** 1.5 + thump(0.8, 60, 40, 0.3, 0.3) * 0.3
M['hammer_slam/cast'] = norm(tame(x), 0.75)
L = 1.0; x = t(L + 0.2)
sw_ = bp(noise(L + 0.2), 250, 1400) * (np.maximum(0, np.sin(2 * np.pi * 1.0 * x)) ** 3) + lp(noise(L + 0.2), 300) * 0.1
M['hammer_slam/travel'] = norm(loopify(tame(sw_), L), 0.55)
n = int(SR * 1.5); x = thump(1.5, 110, 38, 0.13, 0.001) * 1.5 + lp(noise(1.5), 1800) * env(n, 0.001, 0.05, 6) * 1.1
x += ring(380, 1.5, (1, 2.4, 3.9), (0.25, 0.12, 0.07), (0.6, 0.3, 0.15)) + crackle(1.5, 160) * env(n, 0, 0.25, 4) * 0.5
x += place(np.zeros(n), sum(burst(0.1, 0.02, 300, 2000) * 0.4 for _ in range(1)), 0.05) + lp(noise(1.5), 160) * env(n, 0.01, 0.5, 2.5) * 0.6
M['hammer_slam/impact'] = norm(tame(fadeout(sat(x, 2.2), 0.3)), 0.85)

# --------------------------------------------------------------- Domains (M3 domain content): Unlimited Void, Chimera Shadow Garden, barrier
moveseed('domain_unlimited_void')
# cast: a slow breath in, held, out, then silence with the faintest sub beginning to rise under it
n = int(SR * 1.7); x = np.zeros(n)
inhale = bp(noise(0.55), 500, 2600) * penv(0.55, [(0, 0), (0.4, 0.5), (0.55, 0)])
exhale = bp(noise(0.5), 300, 1800) * penv(0.5, [(0, 0), (0.05, 0.4), (0.5, 0)])
x = place(x, inhale, 0.0); x = place(x, exhale, 0.62)
x += sine(expsweep(28, 40, 1.7), 1.7) * penv(1.7, [(0, 0), (1.2, 0), (1.7, 0.35)])
M['domain/uv_cast'] = norm(tame(x, 6000), 0.55)
# swell: the barrier closes and the void opens; a sub pressure wave blooming into an airy original choir pad
L = 2.6; n = int(SR * L)
sub = sine(expsweep(32, 55, L, 0.6), L) * penv(L, [(0, 0), (0.25, 1), (1.6, 0.6), (L, 0)])
pad_ = choir(L, (110, 164.8, 220, 277.2), rise=1.06) * penv(L, [(0, 0), (0.5, 0.2), (1.2, 0.8), (L, 0)])
air = bp(noise(L), 2500, 7000) * penv(L, [(0, 0), (0.6, 0.15), (L, 0)])
M['domain/uv_swell'] = norm(tame(fadeout(sub * 0.9 + pad_ * 0.5 + air * 0.4, 0.5), 7000), 0.85)
# chime: a glassy inharmonic bell with a shimmer of high partials, as the eyes open
n = int(SR * 1.8)
x = ring(1318, 1.8, (1, 2.76, 5.4, 8.9), (1.4, 0.8, 0.4, 0.2), (1, 0.45, 0.25, 0.12), detune=0.002)
x += ring(1975, 1.8, (1, 2.1), (1.0, 0.5), (0.3, 0.15)) * 0.6
x += bp(noise(1.8), 5000, 8000) * env(n, 0.002, 0.4, 3) * 0.08
M['domain/uv_chime'] = norm(tame(x, 8000), 0.6)
# ambience: the void's pad, slow and wide: a drone, a breathing choir and distant shimmer (seamless 6 s)
L = 6.0; tt = t(L + 0.6)
drone = sum(a * np.sin(2 * np.pi * f * tt + ph) for f, a, ph in ((55, 0.5, 0), (82.4, 0.3, 1.1), (110.3, 0.2, 2.0)))
voices = choir(L + 0.6, (220, 277.2, 329.6, 440), rise=1.0, vib=3.0) * (0.6 + 0.4 * np.sin(2 * np.pi * tt / (L / 2)))
shimmer = bp(noise(L + 0.6), 4000, 7500) * (0.5 + 0.5 * np.sin(2 * np.pi * tt / L * 3)) * 0.1
M['domain/uv_ambience'] = norm(loopify(tame(drone * 0.5 + voices * 0.35 + shimmer, 6500), L), 0.45)
# sure-hit pulse: a rush of information pouring in: rising streaming noise, digital ticks, a high glint
L = 1.0; n = int(SR * L)
rush = sweep_bp(noise(L), 400, 4500) * penv(L, [(0, 0), (0.55, 1), (0.8, 0.4), (L, 0)])
x = rush * 0.8 + ticks(L, 260, 0.003, 1500, 6000) * penv(L, [(0, 0.2), (0.6, 1), (L, 0)]) * 0.6
x += ring(2637, L, (1, 2.2), (0.3, 0.2), (0.3, 0.15)) * penv(L, [(0, 0), (0.5, 0), (0.55, 1), (L, 1)])
M['domain/uv_pulse'] = norm(tame(fadeout(x, 0.2), 8000), 0.7)

moveseed('domain_chimera_shadow_garden')
# cast: shadow welling up under the hands, a low growl of the shikigami beneath
L = 1.5
x = ink_rise(L, 0.9) + growl(L, 52, 0.6) * penv(L, [(0, 0), (0.8, 0.25), (L, 0)]) * 0.5
M['domain/csg_cast'] = norm(tame(fadeout(x, 0.25), 5000), 0.75)
# swell: the ink floods outward over the ground; a dark low choir under it and drips falling into it
L = 2.2; n = int(SR * L)
flood = lp(noise(L), 700) * penv(L, [(0, 0), (0.3, 1), (1.4, 0.5), (L, 0)]) + bp(noise(L), 120, 400) * penv(L, [(0, 0), (0.4, 0.8), (L, 0)])
dark = choir(L, (65.4, 98, 130.8), rise=0.97, vib=2.5) * penv(L, [(0, 0), (0.5, 0.6), (L, 0)])
drips = bubbles(L, 18, 200, 900, 0.04) * penv(L, [(0, 0), (0.6, 1), (L, 0.5)])
M['domain/csg_swell'] = norm(tame(fadeout(flood * 0.8 + dark * 0.5 + drips * 0.6, 0.4), 5000), 0.8)
# ambience: slow drips, a low liquid hum and the odd ripple (seamless 5 s)
L = 5.0; tt = t(L + 0.6)
hum = (np.sin(2 * np.pi * 46 * tt) * 0.4 + lp(noise(L + 0.6), 180) * 0.5) * (0.7 + 0.3 * np.sin(2 * np.pi * tt / L))
drips = bubbles(L + 0.6, 3.5, 250, 1100, 0.05) * 0.8
M['domain/csg_ambience'] = norm(loopify(tame(hum + drips, 4500), L), 0.4)
# pulse: one slow swell of the ink floor
L = 0.9
x = lp(noise(L), 400) * penv(L, [(0, 0), (0.35, 1), (L, 0)]) + sine(expsweep(70, 50, L), L) * penv(L, [(0, 0), (0.3, 0.4), (L, 0)])
M['domain/csg_pulse'] = norm(tame(x, 3000), 0.5)

moveseed('domain_barrier')
# crack: a hard glassy snap with a short ring
L = 0.7; n = int(SR * L)
x = burst(L, 0.02, 1500, 7000) * 1.2 + crackle(L, 500, 0.002) * env(n, 0, 0.2, 4) * 0.8
x += ring(1700, L, (1, 2.4, 4.1), (0.25, 0.15, 0.08), (0.5, 0.3, 0.2)) + thump(L, 120, 60, 0.06) * 0.5
M['domain/barrier_crack'] = norm(tame(sat(x, 1.8), 8000), 0.8)
# shatter: the shell breaks everywhere: a burst, a shower of glassy shards falling, ink spraying, a rumble under it
L = 2.4; n = int(SR * L); x = np.zeros(n)
x += burst(L, 0.08, 400, 7000) * 1.3 + thump(L, 90, 30, 0.35, 0.002) * 1.3
for k in range(26):
    at = 0.03 + rng.random() * 1.4
    x = place(x, ring(1200 + rng.random() * 2600, 0.5, (1, 2.3), (0.15, 0.08), (0.4, 0.2)) * (0.5 + rng.random() * 0.5), at)
x += lp(noise(L), 160) * env(n, 0.02, 0.9, 2) * 0.8 + bubbles(L, 26, 150, 700, 0.04) * penv(L, [(0, 0), (0.2, 1), (L, 0)]) * 0.5
M['domain/barrier_shatter'] = norm(tame(fadeout(sat(x, 1.6), 0.5), 8000), 0.88)

S.update(M)

# ======================================================================== M3 counters (any technique)
# Simple Domain: a crisp "draw" of a barrier (a clean blade-like shimmer over a soft low hum), a calm loop, a short
# fold-in, and the reflex: a fast steel-like cut with a glassy ring. Amplification: dark, close, muffled (the film):
# a low inhale-like swell, a near-silent pressure loop, a release, and the nullify (something snuffed out against it).
# RCT: warm and bright without being shrill: a rising warm chord, a breathing shimmer loop, a soft end, the cleanse
# sweep, the reset (a clear bell lift) and the fatigue lock (a dull burnt crackle and a dropping tone).
C = {}
moveseed('simple_domain')
n = int(SR * 0.9)
x = sweep_bp(noise(0.9), 900, 5200) * penv(0.9, [(0, 0), (0.05, 1), (0.25, 0.35), (0.9, 0)]) * 0.55
x += ring(1180, 0.9, (1, 2.01, 2.99), (0.5, 0.3, 0.18), (0.5, 0.25, 0.12)) * 0.35
x += sine(expsweep(90, 60, 0.9), 0.9) * penv(0.9, [(0, 0), (0.08, 1), (0.9, 0)]) * 0.6
C['simple_domain/on'] = norm(tame(fadeout(x, 0.2)), 0.8)
L = 2.0; tt = t(L + 0.3)
hum = np.sin(2 * np.pi * 82 * tt) * 0.4 + np.sin(2 * np.pi * 164 * tt + 0.7) * 0.15
air = bp(noise(L + 0.3), 1800, 5200) * (0.5 + 0.5 * np.sin(2 * np.pi * 0.5 * tt)) * 0.18
C['simple_domain/loop'] = norm(loopify(tame(hum + air), L), 0.45)
x = sweep_bp(noise(0.45), 4200, 700) * penv(0.45, [(0, 0), (0.03, 1), (0.45, 0)]) * 0.6
x += sine(expsweep(120, 55, 0.45), 0.45) * penv(0.45, [(0, 0.6), (0.45, 0)]) * 0.6
C['simple_domain/off'] = norm(tame(x), 0.7)
x = burst(0.5, 0.025, 2500, 9000, 0.0005, 7) * 1.2
x += sweep_bp(noise(0.5), 6000, 1500) * penv(0.5, [(0, 1), (0.08, 0.3), (0.5, 0)]) * 0.5
x += ring(2240, 0.5, (1, 1.51, 2.37), (0.18, 0.1, 0.06), (0.6, 0.3, 0.2), 0.003) * 0.45
x += thump(0.5, 140, 60, 0.05) * 0.5
C['simple_domain/react'] = norm(tame(sat(x, 1.6), 9000), 0.85)

moveseed('domain_amplification')
x = lp(noise(1.0), 380) * penv(1.0, [(0, 0), (0.55, 1), (0.75, 0.6), (1.0, 0)]) * 1.0
x += sine(expsweep(48, 70, 1.0), 1.0) * penv(1.0, [(0, 0), (0.6, 1), (1.0, 0)]) * 0.7
x += bp(noise(1.0), 120, 600) * penv(1.0, [(0, 0), (0.7, 0.5), (1.0, 0)]) * 0.4
C['domain_amplification/on'] = norm(tame(fadeout(x, 0.15), 3000), 0.8)
L = 2.0; tt = t(L + 0.3)
press = lp(noise(L + 0.3), 160) * (0.7 + 0.3 * np.sin(2 * np.pi * 0.5 * tt)) + np.sin(2 * np.pi * 41 * tt) * 0.25
C['domain_amplification/loop'] = norm(loopify(press, L), 0.42)
x = lp(noise(0.5), 600) * penv(0.5, [(0, 0.8), (0.05, 1), (0.5, 0)]) + sine(expsweep(70, 40, 0.5), 0.5) * penv(0.5, [(0, 0.7), (0.5, 0)]) * 0.5
C['domain_amplification/off'] = norm(tame(x, 3000), 0.7)
x = lp(noise(0.55), 900) * env(int(SR * 0.55), 0.001, 0.06, 5) * 1.2
x += sweep_bp(noise(0.55), 2600, 300) * penv(0.55, [(0, 1), (0.25, 0.3), (0.55, 0)]) * 0.6
x += thump(0.55, 80, 36, 0.09) * 0.9
x += crackle(0.55, 120) * env(int(SR * 0.55), 0, 0.12, 4) * 0.25
C['domain_amplification/nullify'] = norm(tame(sat(x, 1.8), 4500), 0.85)

moveseed('rct_heal')
def warm_chord(sec, roots, rise=1.08):
    y = np.zeros(int(SR * sec))
    for i, r in enumerate(roots):
        f = expsweep(r, r * rise, sec, 1.2) * (1 + 0.004 * np.sin(2 * np.pi * (4.2 + 0.3 * i) * t(sec)))
        y += harm(f, 8, 1.5, [(900, 300, 1.0), (1900, 500, 0.4)])
    return y
x = warm_chord(1.1, [220, 277.2, 329.6]) * penv(1.1, [(0, 0), (0.35, 1), (1.1, 0)])
x += bp(noise(1.1), 2500, 6500) * penv(1.1, [(0, 0), (0.4, 0.25), (1.1, 0)]) * 0.5
C['rct_heal/on'] = norm(tame(x, 7000), 0.75)
L = 2.0; tt = t(L + 0.3)
sh = warm_chord(L + 0.3, [220, 329.6], 1.0) * (0.75 + 0.25 * np.sin(2 * np.pi * 0.5 * tt))
sh += bp(noise(L + 0.3), 3000, 7000) * (0.5 + 0.5 * np.sin(2 * np.pi * 1.0 * tt)) * 0.25
C['rct_heal/loop'] = norm(loopify(tame(sh, 7000), L), 0.4)
x = warm_chord(0.7, [329.6, 220], 0.94) * penv(0.7, [(0, 0.8), (0.7, 0)])
C['rct_heal/off'] = norm(tame(x, 6000), 0.6)
x = sweep_bp(noise(0.8), 500, 5000) * penv(0.8, [(0, 0), (0.45, 1), (0.8, 0)]) * 0.7
x += warm_chord(0.8, [261.6, 392, 523.2], 1.12) * penv(0.8, [(0, 0), (0.5, 1), (0.8, 0)]) * 0.6
x += ticks(0.8, 40, 0.004, 1500, 6000) * penv(0.8, [(0, 0), (0.5, 0.6), (0.8, 0)])
C['rct_heal/cleanse'] = norm(tame(x, 7500), 0.8)
x = ring(880, 1.4, (1, 2.0, 3.0, 4.2), (0.9, 0.5, 0.3, 0.15), (0.7, 0.35, 0.2, 0.1)) * 0.6
x += warm_chord(1.4, [440, 554.4, 659.2], 1.05) * penv(1.4, [(0, 0), (0.2, 1), (1.4, 0)]) * 0.5
C['rct_heal/reset'] = norm(tame(x, 7500), 0.75)
x = crackle(1.0, 220, 0.006) * penv(1.0, [(0, 1), (1.0, 0)]) * 0.6
x += lp(noise(1.0), 500) * penv(1.0, [(0, 0.9), (1.0, 0)]) * 0.5
x += harm(expsweep(330, 150, 1.0, 0.7), 6, 1.2) * penv(1.0, [(0, 0.8), (1.0, 0)]) * 0.4
C['rct_heal/lock'] = norm(tame(sat(x, 1.4), 5000), 0.75)
S.update(C)
# M4 curses, Grades 4 and 3 (tools/sound/curses_low.py): ambient / attack / hurt / death and signature extras
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import curses_low
CL = curses_low.build(globals())
S.update(CL)

os.makedirs(os.path.join(OUT, 'sounds'), exist_ok=True)
def decoded(f): return subprocess.run(['ffmpeg', '-loglevel', 'error', '-i', f, '-f', 's16le', '-'], capture_output=True, check=True).stdout
for name, x in S.items():
    x = x if name in M and (name.endswith('/travel') or name.endswith('_ambience')) else pad(x, 0.02)  # loops stay seamless, one-shots get a short tail
    dst = os.path.join(OUT, 'sounds', name + '.ogg')
    os.makedirs(os.path.dirname(dst), exist_ok=True)
    with tempfile.TemporaryDirectory() as td:
        wav, ogg = os.path.join(td, 'a.wav'), os.path.join(td, 'a.ogg')
        w = wave.open(wav, 'wb'); w.setnchannels(1); w.setsampwidth(2); w.setframerate(SR)
        w.writeframes((np.clip(x, -1, 1) * 32767).astype('<i2').tobytes()); w.close()
        enc = lambda: subprocess.run(['ffmpeg', '-y', '-loglevel', 'error', '-i', wav, '-c:a', 'libvorbis', '-q:a', '5', '-fflags', '+bitexact', ogg], check=True)
        enc()
        if name in M:  # lossy encoding can overshoot full scale on dense hits: pull the level down until it doesn't
            for _ in range(4):
                pk = np.max(np.abs(np.frombuffer(decoded(ogg), '<i2'))) / 32767
                if pk < 0.97: break
                x = x * 0.93 / pk
                w = wave.open(wav, 'wb'); w.setnchannels(1); w.setsampwidth(2); w.setframerate(SR)
                w.writeframes((np.clip(x, -1, 1) * 32767).astype('<i2').tobytes()); w.close(); enc()
        # Vorbis streams get a fresh serial number per encode; keep an existing file whose audio is unchanged
        # so a re-run leaves already generated sounds byte for byte as they were.
        if not (os.path.exists(dst) and decoded(dst) == decoded(ogg)):
            os.replace(ogg, dst)

events = {
    'reinforce.on': ['reinforce/on'], 'reinforce.loop': ['reinforce/loop'], 'reinforce.hit': ['reinforce/hit'],
    'black_flash.crack': ['black_flash/crack'], 'black_flash.thunder': ['black_flash/thunder'],
    'black_flash.tail': ['black_flash/tail'], 'zone.enter': ['zone/enter'], 'dummy.hit': ['dummy/hit'],
}
sj = {k: {'subtitle': f'subtitles.jjkcraft.{k}', 'sounds': [f'jjkcraft:{v}' for v in vs]} for k, vs in events.items()}
# voice-line slots ship empty so players can drop in their own resource pack (Design tab, Audio)
for v in ['voice.ce_reinforcement']:
    sj[v] = {'sounds': []}
# technique moves: three layers each, then their (empty) voice slots
MOVE_IDS = ['infinity', 'blue', 'red', 'maximum_blue', 'hollow_purple', 'divine_dogs', 'nue', 'toad', 'max_elephant',
            'rabbit_escape', 'shadow_travel', 'nail_volley', 'hairpin', 'resonance', 'hammer_slam']
for mv in MOVE_IDS:
    for layer in ('cast', 'travel', 'impact'):
        k = f'{mv}.{layer}'; sj[k] = {'subtitle': f'subtitles.jjkcraft.{k}', 'sounds': [f'jjkcraft:{mv}/{layer}']}
for mv in MOVE_IDS:
    sj[f'voice.{mv}'] = {'sounds': []}
# M3 counters: on / loop / off and their own reaction layers, plus empty voice slots
for name in C:
    mv, layer = name.split('/')
    k = f'{mv}.{layer}'; sj[k] = {'subtitle': f'subtitles.jjkcraft.{k}', 'sounds': [f'jjkcraft:{name}']}
for mv in ('simple_domain', 'domain_amplification', 'rct_heal'):
    sj[f'voice.{mv}'] = {'sounds': []}
assert all(f'{mv}/{l}' in S for mv in MOVE_IDS for l in ('cast', 'travel', 'impact'))
# domains (M3 domain content): expansion casts and swells, interior ambience loops, sure-hit pulses, the barrier; empty voice slots
for k in ['uv_cast', 'uv_swell', 'uv_chime', 'uv_ambience', 'uv_pulse', 'csg_cast', 'csg_swell', 'csg_ambience', 'csg_pulse',
          'barrier_crack', 'barrier_shatter']:
    sj[f'domain.{k}'] = {'subtitle': f'subtitles.jjkcraft.domain.{k}', 'sounds': [f'jjkcraft:domain/{k}']}
for v in ['domain_unlimited_void', 'domain_chimera_shadow_garden']:
    sj[f'voice.{v}'] = {'sounds': []}
for name in CL:  # curse/<id>/<layer> -> event curse.<id>.<layer>
    k = name.replace('/', '.'); sj[k] = {'subtitle': f'subtitles.jjkcraft.{k}', 'sounds': [f'jjkcraft:{name}']}
json.dump(sj, open(os.path.join(OUT, 'sounds.json'), 'w'), indent=2)
print('sounds:', ', '.join(S))
