#!/usr/bin/env python3
"""M5-b move sounds (Cursed Speech, Ratio, Boogie Woogie, Cursed Spirit Manipulation), synthesized from scratch
(numpy) and encoded to OGG with ffmpeg. Writes assets/jjkcraft/sounds/<move>/{cast,travel,impact}.ogg plus
cursed_speech/cough.ogg and merges their events and the empty voice slots into sounds.json (run after gen.py).
Usage: python3 tools/sound/gen_m5b.py <assets/jjkcraft dir>"""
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

def N(sec): return int(round(SR * sec))
def voice(sec, f0, f1, formants, breath=0.3, trem=6.0):
    """A wordless cursed voice: a buzzing source through vowel formants, with a breathy layer and tremolo."""
    f = glide(f0, f1, sec, 0.7)
    src = osc(f, sec, 'saw') * 0.7 + osc(f * 2.01, sec, 'saw') * 0.2
    y = sum(bp(src, lo, hi) * g for lo, hi, g in formants) + bp(noise(sec), 400, 5000) * breath
    y *= 0.75 + 0.25 * np.sin(2 * np.pi * trem * t(sec))
    return sat(y * 1.8, 1.6) * env(N(sec), 0.015, sec * 0.45, 2.5)
def echo(x, delay=0.09, fb=0.45, taps=4):
    y = x.copy(); d = N(delay)
    for k in range(1, taps + 1):
        y = y + np.concatenate([np.zeros(d * k), x])[:len(y)] * fb ** k
    return y
def click(sec=0.05, f=2400):
    return bp(noise(sec), f * 0.6, f * 1.6) * env(N(sec), 0.0005, 0.012, 6)
def whoosh(sec, lo=300, hi=3000, peak=0.5):
    n = N(sec); e = np.minimum(1, np.linspace(0, 1, n) / peak) * np.exp(-np.maximum(0, np.linspace(0, 1, n) - peak) * 6)
    return bp(noise(sec), lo, hi) * e
def boom(sec, f0=60, rough=1.0):
    n = N(sec)
    return thump(f0, sec, 0.45) * 1.4 + lp(noise(sec), 220) * env(n, 0.004, sec * 0.5, 3) * 2.2 * rough + bp(noise(sec), 900, 5000) * env(n, 0.001, 0.06, 5) * 0.6
def crunch(sec, density=180):
    n = N(sec); y = np.zeros(n)
    for i in np.nonzero(rng.random(n) < density / SR * np.exp(-np.linspace(0, 4, n)))[0]:
        L = N(0.004 + rng.random() * 0.02); seg = rng.standard_normal(L) * np.exp(-np.arange(L) / (L / 3))
        y[i:i + L] += seg[:max(0, min(L, n - i))] * (0.4 + rng.random())
    return bp(y, 300, 6000)

S = {}
A_VOW = ((300, 900, 1.0), (1000, 1600, 0.6), (2400, 3200, 0.25))   # "a"
O_VOW = ((250, 700, 1.0), (700, 1100, 0.6), (2200, 2800, 0.15))   # "o"
U_VOW = ((200, 500, 1.0), (600, 900, 0.4), (2100, 2500, 0.1))     # "u"
E_VOW = ((300, 700, 0.9), (1600, 2400, 0.7), (2600, 3300, 0.3))   # "e"
seal = lambda: fit(click(0.04, 3200), N(0.05)) * 0.8 + click(0.05, 1500) * 0.5
inhale = lambda sec=0.35: bp(noise(sec), 800, 4500) * env(N(sec), sec * 0.7, sec * 0.25, 2) * 0.6

# ---- Cursed Speech: every cast is a breath behind the seal and the seal's click; travel is the word; impact the effect
for mv, vow, f0, f1, sec in [('dont_move', U_VOW, 120, 95, 0.7), ('blast_away', A_VOW, 140, 110, 0.6),
                              ('get_crushed', O_VOW, 100, 70, 0.8), ('sleep', U_VOW, 115, 90, 1.0), ('explode', A_VOW, 95, 65, 1.0)]:
    S[f'{mv}/cast'] = norm(fit(inhale(), N(0.45)) + at(0.33, seal(), 0.45), 0.6)
    S[f'{mv}/travel'] = norm(echo(voice(sec, f0, f1, vow, 0.5 if mv == 'sleep' else 0.25, 4 if mv == 'sleep' else 7)), 0.85)
x = fit(thump(150, 0.3, 0.6), N(0.5)) + at(0.02, bell(620, 0.45, decay=0.25) * 0.4, 0.5) + bp(noise(0.5), 300, 1500) * env(N(0.5), 0.01, 0.2, 3) * 0.4
S['dont_move/impact'] = norm(sat(x, 1.4), 0.8)
x = fit(boom(0.5, 90, 0.5), N(0.6)) + whoosh(0.6, 200, 2500, 0.15) * 0.8
S['blast_away/impact'] = norm(sat(x, 1.3), 0.85)
x = fit(boom(0.9, 55, 1.0), N(1.0)) + at(0.03, crunch(0.9, 260), 1.0) * 0.8
S['get_crushed/impact'] = norm(sat(x, 1.5), 0.85)
x = fit(osc(glide(220, 160, 0.9), 0.9) * env(N(0.9), 0.05, 0.6, 2) * 0.5, N(1.0)) + bp(noise(1.0), 300, 1200) * env(N(1.0), 0.2, 0.6, 2) * 0.2
S['sleep/impact'] = norm(x, 0.55)
x = fit(boom(1.8, 45, 1.4), N(2.0)) + at(0.0, crunch(1.6, 300), 2.0) * 0.6 + at(0.0, bell(180, 1.6, decay=1.0) * 0.25, 2.0)
S['explode/impact'] = norm(sat(x, 1.7), 0.9)
x = np.zeros(N(1.6))
for k, s0 in enumerate((0.0, 0.35, 0.7)):
    c = (bp(noise(0.28), 250, 2400) * env(N(0.28), 0.01, 0.12, 3) + wet(0.28, 60) * 0.5) * (1 - 0.2 * k)
    x += at(s0, c, 1.6)
S['cursed_speech/cough'] = norm(sat(x, 1.3), 0.7)

# ---- Ratio: measured, clean: ticks, a struck line, the cleaver
S['ratio_mark/cast'] = norm(sum(at(0.02 * i, click(0.03, 3000 + 300 * i) * (0.4 + 0.06 * i), 0.4) for i in range(10)), 0.6)
S['ratio_mark/travel'] = norm(whoosh(0.3, 1500, 6000, 0.3) * 0.5, 0.3)
x = fit(bell(1240, 0.8, decay=0.5) * 0.6, N(0.8)) + whoosh(0.8, 2000, 8000, 0.04) * 0.8 + fit(thump(200, 0.2, 0.5) * 0.6, N(0.8))
S['ratio_mark/impact'] = norm(sat(x, 1.4), 0.85)
x = bp(noise(0.5), 1200, 7000) * env(N(0.5), 0.01, 0.12, 3) * (np.random.default_rng(3).random(N(0.5)) > 0.4) + whoosh(0.5, 500, 3000, 0.4) * 0.6
S['overtime/cast'] = norm(x, 0.6)
S['overtime/travel'] = norm(lp(noise(1.0), 300) * 0.3 + osc(80, 1.0) * 0.2, 0.25)
x = fit(osc(glide(110, 220, 0.8, 0.5), 0.8) * env(N(0.8), 0.05, 0.4, 2) * 0.6, N(0.9)) + bp(noise(0.9), 200, 1200) * env(N(0.9), 0.02, 0.4, 3) * 0.4
S['overtime/impact'] = norm(sat(x, 1.6), 0.7)
S['collapse/cast'] = norm(fit(whoosh(0.5, 200, 2000, 0.7), N(0.6)) + at(0.35, click(0.05, 1800), 0.6), 0.6)
S['collapse/travel'] = norm(crunch(2.0, 120) * env(N(2.0), 0.02, 1.4, 2) + lp(noise(2.0), 150) * env(N(2.0), 0.05, 1.2, 2) * 1.2, 0.7)
x = fit(boom(1.4, 50, 1.2), N(1.5)) + crunch(1.5, 400) * 1.2 + fit(bell(900, 0.4, decay=0.2) * 0.3, N(1.5))
S['collapse/impact'] = norm(sat(x, 1.7), 0.9)
S['cleaver_rush/cast'] = norm(whoosh(0.35, 400, 4000, 0.5), 0.55)
x = whoosh(0.3, 600, 6000, 0.35) + at(0.1, fit(thump(160, 0.15, 0.6), N(0.2)) * 0.8, 0.3)
S['cleaver_rush/travel'] = norm(sat(x, 1.2), 0.8)
x = fit(boom(0.8, 75, 0.6), N(0.9)) + whoosh(0.9, 1500, 8000, 0.05) * 0.8 + fit(bell(880, 0.6, decay=0.35) * 0.35, N(0.9))
S['cleaver_rush/impact'] = norm(sat(x, 1.6), 0.9)

# ---- Boogie Woogie: the clap (a hard, roomy palm smack), the swap (a hollow displaced-air pop)
def clap():
    n = N(0.45)
    x = bp(noise(0.45), 700, 5000) * env(n, 0.0004, 0.02, 6) * 1.4 + bp(noise(0.45), 1200, 3500) * env(n, 0.003, 0.09, 4) * 0.5
    return echo(x, 0.06, 0.35, 3)
def pop():
    n = N(0.4)
    return osc(glide(520, 120, 0.4, 0.4), 0.4) * env(n, 0.001, 0.08, 5) * 0.8 + whoosh(0.4, 300, 3000, 0.08) * 0.7
for mv in ('swap_self', 'swap_pair', 'fake_clap', 'brother_rush'):
    S[f'{mv}/cast'] = norm(clap(), 0.9)
    S[f'{mv}/travel'] = norm(whoosh(0.3, 400, 3500, 0.2), 0.5)
    S[f'{mv}/impact'] = norm(pop(), 0.75)
x = fit(boom(0.5, 80, 0.4), N(0.5)) + bp(noise(0.5), 1000, 4000) * env(N(0.5), 0.001, 0.03, 5) * 0.6
S['brother_rush/travel'] = norm(sat(x, 1.5), 0.85)
S['fake_clap/impact'] = norm(whoosh(0.3, 600, 3000, 0.1) * 0.4, 0.35)

# ---- Cursed Spirit Manipulation: wet, hungry, deep
S['absorb/cast'] = norm(whoosh(0.6, 150, 1500, 0.8) * 0.8 + lp(noise(0.6), 200) * env(N(0.6), 0.3, 0.3, 2), 0.6)
S['absorb/travel'] = norm(wet(0.6, 50) + growl(0.6, 160, 90, 0.5) * 0.4, 0.7)
x = fit(thump(90, 0.4, 0.5), N(0.5)) + wet(0.5, 20) * 0.5 + fit(osc(glide(300, 90, 0.25), 0.25) * env(N(0.25), 0.005, 0.1, 4) * 0.5, N(0.5))
S['absorb/impact'] = norm(sat(x, 1.4), 0.8)
S['release/cast'] = norm(bp(noise(0.6), 200, 2500) * env(N(0.6), 0.02, 0.4, 2) + crunch(0.6, 80) * 0.5, 0.6)
S['release/travel'] = norm(growl(1.0, 90, 60, 0.8), 0.6)
S['release/impact'] = norm(fit(thump(60, 0.6, 0.5) * 1.2, N(0.8)) + growl(0.8, 140, 70, 0.9) * 0.6, 0.85)
S['roster_swap/cast'] = norm(click(0.05, 1800) * 0.6 + fit(wet(0.15, 30) * 0.3, N(0.05)), 0.4)
S['roster_swap/travel'] = norm(whoosh(0.2, 400, 2000, 0.3) * 0.3, 0.2)
S['roster_swap/impact'] = norm(fit(thump(140, 0.15, 0.6) * 0.5, N(0.2)), 0.35)
S['prism_serpent/cast'] = norm(fit(growl(1.2, 220, 90, 1.0, ((300, 900), (900, 2200), (2500, 4200))), N(1.3)) + whoosh(1.3, 200, 3000, 0.4), 0.85)
S['prism_serpent/travel'] = norm(bp(noise(1.0), 300, 2500) * (0.6 + 0.4 * np.sin(2 * np.pi * 3 * t(1.0))) + lp(noise(1.0), 120) * 0.8, 0.6)
S['prism_serpent/impact'] = norm(sat(fit(boom(1.0, 55, 1.2), N(1.1)) + crunch(1.1, 300), 1.6), 0.9)
x = np.zeros(N(2.4))
for k in range(5):
    x += at(0.3 * k, growl(1.6, 70 + 25 * k, 120 + 30 * k, 0.6) * (0.5 + 0.1 * k), 2.4)
x += whoosh(2.4, 120, 1600, 0.85) * 1.2
S['uzumaki/cast'] = norm(sat(x, 1.3), 0.8)
S['uzumaki/travel'] = norm(bp(noise(1.6), 100, 1200) * env(N(1.6), 0.02, 1.0, 2) * (0.7 + 0.3 * np.sin(2 * np.pi * 9 * t(1.6))) + growl(1.6, 80, 50, 1.0) * 0.6, 0.8)
S['uzumaki/impact'] = norm(sat(fit(boom(2.2, 38, 1.6), N(2.4)) + at(0, crunch(2.0, 260), 2.4) * 0.5 + at(0.02, growl(1.8, 120, 50, 1.0) * 0.5, 2.4), 1.8), 0.92)

MOVES = ['dont_move', 'blast_away', 'get_crushed', 'sleep', 'explode', 'ratio_mark', 'overtime', 'collapse', 'cleaver_rush',
         'swap_self', 'swap_pair', 'fake_clap', 'brother_rush', 'absorb', 'release', 'roster_swap', 'prism_serpent', 'uzumaki']
assert all(f'{m}/{l}' in S for m in MOVES for l in ('cast', 'travel', 'impact'))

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
for m in MOVES:
    sj[f'voice.{m}'] = {'sounds': []}
json.dump(sj, open(sjp, 'w'), indent=2)
print('m5-b sounds:', len(S))
