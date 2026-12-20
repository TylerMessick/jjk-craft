#!/usr/bin/env python3
"""m5-e sounds (all original, procedural): Deadly Sentencing moves and domain/trial, binding vows, cursed tools, the
Cursed Forge. Merged into sounds.json without regenerating anything else.
Usage: python3 tools/sound/gen_m5e.py [assets dir]   (default src/main/resources/assets/jjkcraft)"""
import json, os, subprocess, sys, tempfile, wave
import numpy as np

SR = 44100
OUT = sys.argv[1] if len(sys.argv) > 1 else os.path.join(os.path.dirname(__file__), '..', '..', 'src', 'main', 'resources', 'assets', 'jjkcraft')
rng = np.random.default_rng(5150)

def t(sec): return np.arange(int(round(SR * sec))) / SR
def N(sec): return int(round(SR * sec))
def env(n, a, d, curve=4.0):
    x = np.arange(n) / SR
    e = np.minimum(1, x / max(a, 1e-4)) * np.exp(-np.maximum(0, x - a) / max(d, 1e-4) * (curve / 4))
    return e
def lp(x, fc):
    a = np.exp(-2 * np.pi * fc / SR); y = np.zeros_like(x); s = 0.0
    for i in range(len(x)): s = (1 - a) * x[i] + a * s; y[i] = s
    return y
def hp(x, fc): return x - lp(x, fc)
def bp(x, lo, hi): return hp(lp(x, hi), lo)
def noise(sec): return rng.standard_normal(N(sec))
def sat(x, k): return np.tanh(x * k) / np.tanh(k)
def norm(x, peak=0.85): m = np.max(np.abs(x)) or 1; return x / m * peak
def osc(freq, sec):
    f = np.broadcast_to(np.asarray(freq, dtype=float), (N(sec),)); ph = np.cumsum(f) / SR * 2 * np.pi; return np.sin(ph)
def glide(a, b, sec, curve=1.0): return a + (b - a) * (np.linspace(0, 1, N(sec)) ** curve)
def fit(x, n): return x[:n] if len(x) >= n else np.concatenate([x, np.zeros(n - len(x))])
def at(sec, x, total):
    y = np.zeros(N(total)); i = N(sec); seg = x[:max(0, len(y) - i)]; y[i:i + len(seg)] += seg; return y
def bell(f0, sec, partials=((1, 1), (2.0, .6), (2.76, .45), (5.4, .25), (8.9, .12)), decay=1.0):
    y = np.zeros(N(sec))
    for r, a in partials: y += a * np.sin(2 * np.pi * f0 * r * t(sec)) * np.exp(-t(sec) * (1.5 + r) / decay)
    return y
def thump(f0, sec, drop=0.5): return osc(glide(f0, f0 * drop, sec, 0.5), sec) * env(N(sec), .002, sec * 0.3)
def knock(sec=0.5, f0=180, wood=True):
    """A gavel on a sound block: a hard wooden click, a short body resonance, a room tail."""
    n = N(sec)
    click = bp(noise(sec), 1800, 7000) * env(n, .0005, .006, 4) * 1.4
    body = (np.sin(2 * np.pi * f0 * t(sec)) + 0.5 * np.sin(2 * np.pi * f0 * 2.37 * t(sec)) + 0.3 * np.sin(2 * np.pi * f0 * 3.9 * t(sec))) * env(n, .001, .06, 4)
    tail = bp(noise(sec), 300, 2500) * env(n, .005, .18, 2) * 0.15
    return click + body * (0.9 if wood else 0.5) + tail
def whoosh(sec, lo=200, hi=2500, peak=0.5):
    n = N(sec); x = bp(noise(sec), lo, hi); e = np.sin(np.pi * np.clip(np.linspace(0, 1, n) / peak, 0, 1) * 0.5) ** 2
    e = np.where(np.linspace(0, 1, n) < peak, e, np.exp(-(np.linspace(0, 1, n) - peak) * 8)); return x * e
def choir(sec, f0, voices=5, vib=5.0):
    y = np.zeros(N(sec))
    for k in range(voices):
        d = 1 + (k - voices / 2) * 0.006
        y += osc(f0 * d * (1 + 0.004 * np.sin(2 * np.pi * vib * t(sec) + k)), sec) + 0.4 * osc(f0 * 2 * d, sec) + 0.2 * osc(f0 * 3 * d, sec)
    return lp(y / voices, 2400)
def chain_rattle(sec, density=40):
    n = N(sec); y = np.zeros(n)
    for i in sorted(rng.integers(0, n, int(density * sec))):
        L = N(0.012); seg = bp(rng.standard_normal(L), 2500, 9000) * np.exp(-np.arange(L) / (L / 5))
        y[i:i + L] += seg[:max(0, min(L, n - i))] * rng.uniform(0.3, 1)
    return y
def crackle(sec, density=200):
    n = N(sec); y = np.zeros(n); idx = rng.integers(0, n, int(density * sec)); y[idx] = rng.uniform(-1, 1, len(idx)); return bp(y, 1500, 9000)

S = {}
# ---------------------------------------------------------------- Deadly Sentencing moves
x = whoosh(.35, 150, 1200, .7) * 0.6 + fit(bp(noise(.35), 2000, 6000) * env(N(.35), .2, .05) * 0.2, N(.35))
S['gavel_strike/cast'] = norm(x, 0.55)
S['gavel_strike/travel'] = norm(whoosh(.3, 250, 2200, .4), 0.6)
x = at(0, knock(.7, 150) * 1.2, .9) + at(0, thump(70, .5, .5) * 0.9, .9) + at(0.01, bell(330, .8, ((1, .5), (2.7, .3), (5.1, .15)), .25) * 0.25, .9)
S['gavel_strike/impact'] = norm(sat(x, 1.5), 0.85)
x = at(0, whoosh(.6, 90, 700, .8) * 0.7, .9) + at(0, osc(glide(60, 120, .9), .9) * env(N(.9), .4, .4) * 0.4, .9) + crackle(.9, 60) * 0.15
S['gavel_grow/cast'] = norm(x, 0.6)
S['gavel_grow/travel'] = norm(whoosh(.55, 80, 1400, .45) * 1.0 + whoosh(.55, 1500, 5000, .5) * 0.25, 0.75)
x = at(0, knock(1.2, 95) * 1.4, 1.4) + at(0, thump(48, 1.0, .5) * 1.4, 1.4) + at(0, lp(noise(1.4), 220) * env(N(1.4), .003, .5, 3) * 1.2, 1.4)
S['gavel_grow/impact'] = norm(sat(x, 1.6), 0.9)
x = at(0, knock(.6, 200) * 0.7, 1.4) + at(0.35, choir(1.0, 147) * env(N(1.0), .3, .5) * 0.6, 1.4) + at(0.2, bp(noise(1.1), 400, 3000) * env(N(1.1), .4, .3) * 0.3, 1.4)
S['judgeman/cast'] = norm(x, 0.7)
S['judgeman/travel'] = norm(bp(noise(.8), 300, 2500) * env(N(.8), .3, .3) * (0.6 + 0.4 * np.sin(2 * np.pi * 9 * t(.8))), 0.45)
x = at(0, thump(55, 1.2, .7) * 1.0, 1.6) + at(0, choir(1.6, 110, 6) * env(N(1.6), .25, .8) * 0.8, 1.6) + at(0, bell(220, 1.6, decay=1.0) * 0.3, 1.6)
S['judgeman/impact'] = norm(sat(x, 1.3), 0.8)
x = at(0, bp(noise(1.0), 3000, 9000) * env(N(1.0), .05, .4) * glide(0.2, 1, 1.0) * 0.6, 1.0) + at(0.1, bell(523, .9, ((1, 1), (2.4, .6), (4.1, .3)), .5) * 0.5, 1.0)
S['executioners_sword/cast'] = norm(x, 0.65)
S['executioners_sword/travel'] = norm(whoosh(.4, 600, 7000, .35) * 1.0, 0.7)
x = at(0, bp(noise(.9), 1500, 9000) * env(N(.9), .001, .08) * 1.5, .9) + at(0, thump(80, .6, .4) * 0.8, .9) + at(0.005, bell(392, .9, decay=.4) * 0.4, .9)
S['executioners_sword/impact'] = norm(sat(x, 1.6), 0.85)
n = 2.2
x = at(0, bp(noise(.3), 2000, 9000) * env(N(.3), .0005, .05) * 2, n) + at(0, thump(40, 1.8, .4) * 1.6, n) + at(0, choir(n, 73, 6) * env(N(n), .05, 1.2) * 0.9, n)
x += at(0.02, bell(196, 2.0, ((1, 1), (1.5, .6), (2.0, .5), (3.0, .3)), 1.6) * 0.5, n)
S['executioners_sword/execute'] = norm(sat(x, 1.4), 0.9)
# ---------------------------------------------------------------- domain and trial
n = 2.6
x = at(0, knock(.8, 120) * 1.3, n) + at(0.45, knock(.8, 120) * 1.1, n) + at(0.6, choir(2.0, 98, 7) * env(N(2.0), .8, 1.0) * 0.8, n)
x += at(0.6, bp(noise(2.0), 150, 1500) * env(N(2.0), 1.2, .6) * 0.4, n)
S['domain/ds_cast'] = norm(sat(x, 1.3), 0.85)
n = 2.0
x = choir(n, 131, 8) * env(N(n), .3, 1.0) + choir(n, 196, 6) * env(N(n), .5, .9) * 0.6 + at(0, thump(45, 1.5, .6), n) * 0.8
S['domain/ds_swell'] = norm(sat(x, 1.2), 0.8)
n = 6.0
x = lp(noise(n), 260) * 0.5 + choir(n, 65, 4, 0.3) * 0.25 + 0.05 * np.sin(2 * np.pi * 0.25 * t(n)) * choir(n, 98, 3, 0.2)
fade = np.minimum(1, np.minimum(t(n), n - t(n)) / 0.5)
S['domain/ds_ambience'] = norm(x * fade, 0.4)
x = at(0, knock(.6, 160) * 0.8, 1.6) + at(0.3, bp(noise(1.2), 1800, 6000) * env(N(1.2), .15, .5) * (0.5 + 0.5 * (rng.random(N(1.2)) > 0.7)) * 0.4, 1.6)
x += at(0.1, choir(1.4, 165, 4) * env(N(1.4), .2, .6) * 0.3, 1.6)
S['domain/ds_charge'] = norm(x, 0.65)
n = 1.2
x = at(0, knock(1.0, 110) * 1.6, n) + at(0, thump(55, .8, .5) * 1.2, n) + at(0, lp(noise(n), 400) * env(N(n), .002, .3) * 0.8, n)
S['domain/ds_gavel'] = norm(sat(x, 1.6), 0.95)
n = 2.0
x = at(0, choir(n, 87, 7) * env(N(n), .05, 1.0) * 1.0, n) + at(0, bell(174, n, ((1, 1), (1.19, .7), (2.0, .5), (2.9, .3)), 1.4) * 0.5, n) + at(0, thump(40, 1.2, .5) * 1.0, n)
S['domain/ds_guilty'] = norm(sat(x, 1.3), 0.85)
x = at(0, choir(n, 220, 6) * env(N(n), .2, 1.0) * 0.8, n) + at(0, bell(440, n, decay=1.6) * 0.4, n) + at(0.3, bell(660, 1.6, decay=1.2) * 0.25, n)
S['domain/ds_not_guilty'] = norm(x, 0.7)
n = 1.6
x = at(0, osc(glide(600, 90, n, 0.5), n) * env(N(n), .05, .8) * 0.5, n) + at(0, bp(noise(n), 200, 3000) * env(N(n), .2, .5) * glide(1, 0.2, n) * 0.5, n)
x += at(1.1, thump(70, .4, .5) * 0.8, n)
S['domain/ds_confiscate'] = norm(sat(x, 1.3), 0.8)
# ---------------------------------------------------------------- vows
n = 1.6
x = at(0, bell(294, n, ((1, 1), (2.0, .5), (3.0, .3)), 1.4) * 0.6, n) + at(0.15, bell(392, 1.4, ((1, 1), (2.0, .4)), 1.2) * 0.4, n) + at(0, bp(noise(n), 500, 2500) * env(N(n), .3, .4) * 0.2, n)
S['vow/bind'] = norm(x, 0.7)
n = 1.8
x = at(0, bp(noise(.4), 2000, 9000) * env(N(.4), .001, .06) * 1.6, n) + at(0, osc(glide(330, 70, n, 0.6), n) * env(N(n), .01, .7) * 0.7, n)
x += at(0.05, thump(50, 1.0, .4) * 1.1, n) + crackle(n, 80) * env(N(n), .01, .4) * 0.4
S['vow/break'] = norm(sat(x, 1.5), 0.85)
# ---------------------------------------------------------------- cursed tools
n = 1.6
x = at(0, lp(noise(n), 600) * env(N(n), .05, .6) * 1.0, n) + at(0, crackle(n, 300) * env(N(n), .05, .6) * 0.6, n) + at(0.25, bell(130, 1.3, ((1, 1), (2.7, .5), (5.4, .3)), .9) * 0.6, n)
x += at(0.25, bp(noise(1.2), 2000, 7000) * env(N(1.2), .001, .15) * 0.8, n)
S['tool/forge'] = norm(sat(x, 1.4), 0.85)
n = 2.4
x = at(0, bp(noise(.25), 1500, 10000) * env(N(.25), .0005, .04) * 3, n) + at(0, crackle(.5, 1500) * 1.5, n) + at(0.02, lp(noise(n), 250) * env(N(n), .01, .9, 2) * 2.5, n)
x += at(0.06, osc(glide(70, 35, 2.2, .5), 2.2) * env(N(2.2), .02, .8) * 1.2, n)
S['tool/kamutoke'] = norm(sat(x, 1.7), 0.95)
S['tool/chain'] = norm(chain_rattle(.7, 90) * env(N(.7), .01, .3) + whoosh(.7, 800, 5000, .3) * 0.5, 0.7)
x = bp(noise(.8), 200, 1600) * env(N(.8), .05, .25) * (0.7 + 0.3 * np.sin(2 * np.pi * 14 * t(.8))) + at(0.25, knock(.5, 90, True) * 0.4, .8)
S['tool/black_rope'] = norm(x, 0.7)
n = 1.0
x = at(0, osc(glide(900, 120, n, 0.4), n) * env(N(n), .002, .3) * 0.6, n) + at(0, bp(noise(n), 3000, 9000) * env(N(n), .001, .1) * 0.7, n) + at(0.05, thump(90, .5, .4), n)
S['tool/spear_nullify'] = norm(sat(x, 1.4), 0.8)
x = at(0, bp(noise(.6), 3000, 10000) * env(N(.6), .001, .07) * 1.2, .6) + at(0, osc(glide(1400, 300, .6), .6) * env(N(.6), .002, .15) * 0.5, .6)
x += at(0.02, choir(.5, 220, 3) * env(N(.5), .01, .2) * 0.2, .6)
S['tool/soul_cut'] = norm(x, 0.75)
n = 1.0
x = at(0, bp(noise(n), 200, 3000) * env(N(n), .01, .3) * 1.0, n) + at(0, osc(glide(120, 60, n), n) * env(N(n), .01, .35) * 0.8, n) + at(0, crackle(n, 400) * env(N(n), .01, .3) * 0.5, n)
S['tool/dragon_bone_jet'] = norm(sat(x, 1.5), 0.85)
x = at(0, knock(.3, 600, True) * 0.8, .45) + at(0.07, knock(.3, 700, True) * 0.6, .45) + at(0.14, bell(880, .3, decay=.3) * 0.3, .45)
S['tool/nunchaku_stack'] = norm(x, 0.7)
n = 1.4
x = at(0, chain_rattle(.6, 30) * 0.4, n) + at(0, osc(glide(80, 160, n), n) * env(N(n), .3, .8) * 0.5, n) + at(0, bp(noise(n), 100, 900) * env(N(n), .3, .7) * 0.6, n)
S['tool/prison_realm_open'] = norm(x, 0.75)
n = 2.0
x = at(0, thump(45, 1.4, .5) * 1.3, n) + at(0, lp(noise(n), 300) * env(N(n), .005, .5) * 1.5, n) + at(0.02, bell(98, 1.9, ((1, 1), (1.41, .7), (2.1, .5)), 1.5) * 0.6, n)
x += at(0, chain_rattle(.5, 120) * 0.5, n)
S['tool/prison_realm_seal'] = norm(sat(x, 1.5), 0.9)
x = bp(noise(.7), 600, 4000) * env(N(.7), .05, .25) * (0.4 + 0.6 * (rng.random(N(.7)) > 0.85))
S['tool/basket_weave'] = norm(x, 0.5)

def decoded(f): return subprocess.run(['ffmpeg', '-loglevel', 'error', '-i', f, '-f', 's16le', '-'], capture_output=True, check=True).stdout
for name, x in S.items():
    x = np.concatenate([x * 0.92, np.zeros(N(0.02))])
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
for mid in ('gavel_strike', 'gavel_grow', 'judgeman', 'executioners_sword', 'domain_deadly_sentencing'):
    sj.setdefault(f'voice.{mid}', {'sounds': []})
json.dump(sj, open(sjp, 'w'), indent=2)
print('m5-e sounds:', len(S))
