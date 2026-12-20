#!/usr/bin/env python3
"""M5 (m5-c) sounds: Blood Manipulation, Disaster Flames, Idle Transfiguration and their two domains, synthesized from
scratch (numpy) and encoded to OGG with ffmpeg. Writes assets/jjkcraft/sounds/<move>/<layer>.ogg and domain/*.ogg and
merges the events (plus empty voice slots) into sounds.json (tools/sound/gen.py rewrites sounds.json: run this after it).
Usage: python3 tools/sound/gen_m5c.py <assets/jjkcraft dir>"""
import json, os, subprocess, sys, tempfile, wave
import numpy as np

SR = 44100
OUT = sys.argv[1] if len(sys.argv) > 1 else 'src/main/resources/assets/jjkcraft'
rng = np.random.default_rng(5205)

def N(sec): return int(round(SR * sec))
def t(sec): return np.arange(N(sec)) / SR
def env(n, a, d, curve=4.0):
    x = np.arange(n) / SR
    return np.minimum(1, x / max(a, 1e-4)) * np.exp(-curve * np.maximum(0, x - a) / max(d, 1e-4))
def lp(x, fc):
    n = len(x); X = np.fft.rfft(x, n * 2); f = np.fft.rfftfreq(n * 2, 1 / SR)
    return np.fft.irfft(X / (1 + (f / fc) ** 2), n * 2)[:n]
def hp(x, fc): return x - lp(x, fc)
def bp(x, lo, hi): return hp(lp(x, hi), lo)
def noise(sec): return rng.standard_normal(N(sec))
def sat(x, k): return np.tanh(x * k) / np.tanh(k)
def norm(x, peak=0.85): m = np.max(np.abs(x)) or 1; return x / m * peak
def osc(freq, sec, kind='sin'):
    f = np.full(N(sec), freq) if np.isscalar(freq) else freq
    ph = 2 * np.pi * np.cumsum(f) / SR
    if kind == 'saw': return 2 * ((ph / (2 * np.pi)) % 1) - 1
    return np.sin(ph)
def glide(a, b, sec, curve=1.0): return a + (b - a) * (np.linspace(0, 1, N(sec)) ** curve)
def fit(x, n): return x[:n] if len(x) >= n else np.concatenate([x, np.zeros(n - len(x))])
def at(sec, x, total):
    y = np.zeros(N(total)); i = N(sec); y[i:i + len(x)] += x[:max(0, len(y) - i)]; return y
def thump(f0, dec, sec=None):
    sec = sec or dec * 3; return osc(glide(f0 * 2, f0, sec, 0.3), sec) * env(N(sec), 0.002, dec, 3)
def burst(sec, lo, hi, a=0.002, d=0.1): return bp(noise(sec), lo, hi) * env(N(sec), a, d, 3)
def wet(sec, rate, f0=300, f1=1400):
    """Liquid: short resonant blips at random times (bubbles, squelch)."""
    y = np.zeros(N(sec))
    for _ in range(int(sec * rate)):
        s = rng.uniform(0, sec); d = rng.uniform(0.015, 0.05); f = rng.uniform(f0, f1)
        b = osc(glide(f, f * rng.uniform(1.3, 2.2), d), d) * env(N(d), 0.002, d * 0.5, 3) * rng.uniform(0.3, 1)
        y += at(s, b, sec)
    return y
def crackle(sec, density, hi=7000):
    y = np.zeros(N(sec)); idx = rng.integers(0, N(sec), int(sec * density))
    y[idx] = rng.uniform(-1, 1, len(idx)); return hp(lp(y, hi), 900)
def roar(sec, lo=120, hi=1800, wob=3.0):
    x = bp(noise(sec), lo, hi); m = 0.75 + 0.25 * np.sin(2 * np.pi * wob * t(sec) + rng.uniform(0, 6)); return x * m
def rumble(sec, f=45): return lp(noise(sec), f * 3) * 3 + osc(f, sec) * 0.4
def heartbeat(sec, bpm=110, k=1.0):
    y = np.zeros(N(sec)); p = 60 / bpm
    for i in range(int(sec / p) + 1):
        y += at(i * p, thump(55, 0.06) * k, sec) + at(i * p + 0.16, thump(48, 0.05) * 0.7 * k, sec)
    return y
def shimmer(sec, f=880):
    return sum(osc(f * r, sec) * a for r, a in ((1, 1), (1.5, .5), (2.01, .35), (3.02, .2))) * env(N(sec), 0.01, sec * 0.5, 2)
def loopify(x, xf=0.25):
    n = N(xf); a = x[:n]; b = x[-n:]; w = np.linspace(0, 1, n); x = x[n:].copy(); x[-n:] = b * (1 - w) + a * w; return x
def fade(x, sec=0.05):
    n = min(len(x), N(sec)); x = x.copy(); x[-n:] *= np.linspace(1, 0, n); return x

S = {}
# ---------------------------------------------------------------- Blood Manipulation
n = 0.7; x = wet(n, 40, 120, 600) * env(N(n), 0.25, 0.4, 1) + lp(noise(n), 300) * glide(0.2, 1, n) * 1.5 + osc(glide(300, 900, n, 2), n) * 0.12 * glide(0, 1, n, 2)
S['piercing_blood/cast'] = norm(fade(x), 0.7)
n = 0.6; x = hp(noise(n), 2500) * env(N(n), 0.003, 0.18, 3) * 1.4 + at(0, thump(90, 0.05), n) * 1.2 + bp(noise(n), 600, 3000) * env(N(n), 0.002, 0.3, 4) + wet(n, 30, 500, 2000) * 0.4 * env(N(n), 0.05, 0.3)
S['piercing_blood/travel'] = norm(sat(x, 1.5), 0.85)
n = 0.45; x = thump(70, 0.08) [:N(n)] if False else fit(thump(70, 0.08), N(n)) * 1.4 + burst(n, 200, 2400, d=0.12) + wet(n, 60, 200, 900) * env(N(n), 0.01, 0.2)
S['piercing_blood/impact'] = norm(x, 0.85)
n = 0.5; x = bp(noise(n), 300, 2500) * env(N(n), 0.12, 0.25, 2) + wet(n, 30, 300, 1200) * 0.6
S['slicing_exorcism/cast'] = norm(x, 0.65)
n = 0.8; x = bp(noise(n), 500, 4000) * (0.55 + 0.45 * np.sin(2 * np.pi * 24 * t(n))) * env(N(n), 0.02, 0.6, 1.5) + osc(glide(320, 260, n), n) * 0.15 * (0.5 + 0.5 * np.sin(2 * np.pi * 24 * t(n)))
S['slicing_exorcism/travel'] = norm(x, 0.7)
n = 0.4; x = hp(noise(n), 1800) * env(N(n), 0.002, 0.08, 3) * 1.2 + wet(n, 70, 300, 1500) * env(N(n), 0.005, 0.15) + fit(thump(110, 0.04), N(n))
S['slicing_exorcism/impact'] = norm(x, 0.8)
n = 0.9; x = heartbeat(n, 100, 1.3) + lp(noise(n), 500) * env(N(n), 0.3, 0.5, 1) * 0.5
S['flowing_red_scale/cast'] = norm(x, 0.85)
n = 1.2; x = heartbeat(n, 150) + bp(noise(n), 150, 900) * glide(0.3, 1, n) * 0.6 + wet(n, 12, 150, 500) * 0.3
S['flowing_red_scale/travel'] = norm(fade(x, 0.3), 0.8)
n = 0.7; x = lp(noise(n), 700) * env(N(n), 0.05, 0.5, 2) + fit(thump(50, 0.1), N(n)) * 0.8
S['flowing_red_scale/impact'] = norm(x, 0.6)
n = 0.8; x = wet(n, 50, 150, 700) * env(N(n), 0.2, 0.5, 1) + lp(noise(n), 400) * env(N(n), 0.3, 0.5, 1)
S['supernova/cast'] = norm(x, 0.7)
n = 1.3; x = bp(noise(n), 200, 1600) * (0.5 + 0.5 * np.sin(2 * np.pi * 3.2 * t(n))) * env(N(n), 0.2, 1.0, 1) + osc(glide(140, 220, n), n) * 0.18
S['supernova/travel'] = norm(fade(x, 0.2), 0.65)
n = 1.0; x = fit(thump(45, 0.18), N(n)) * 1.6 + burst(n, 100, 3500, d=0.25) * 1.2 + wet(n, 120, 200, 2000) * env(N(n), 0.01, 0.4) + hp(noise(n), 3000) * env(N(n), 0.002, 0.05) * 0.8
S['supernova/impact'] = norm(sat(x, 1.4), 0.88)
# ---------------------------------------------------------------- Disaster Flames
n = 0.5; x = crackle(n, 900) * env(N(n), 0.03, 0.35, 1.5) + roar(n, 300, 2200) * env(N(n), 0.08, 0.3, 2) * 0.6
S['ember_insects/cast'] = norm(x, 0.7)
n = 1.2; x = sum(osc(180 + 40 * k + 15 * np.sin(2 * np.pi * (6 + k) * t(n)), n) for k in range(5)) * 0.15 * (0.5 + 0.5 * np.sin(2 * np.pi * 34 * t(n)))
x = lp(x, 3000) + crackle(n, 500) * 0.7 + roar(n, 400, 2000) * 0.25
S['ember_insects/travel'] = norm(fade(x, 0.3), 0.65)
n = 0.5; x = fit(thump(80, 0.05), N(n)) + burst(n, 250, 3500, d=0.12) * 1.2 + crackle(n, 1200) * env(N(n), 0.01, 0.3)
S['ember_insects/impact'] = norm(x, 0.8)
n = 0.9; x = rumble(n, 40) * env(N(n), 0.2, 0.6, 1) + crackle(n, 300) * 0.4
S['volcano/cast'] = norm(x, 0.75)
n = 1.2; x = rumble(n, 35) * glide(0.3, 1.2, n) + crackle(n, 200, 4000) * glide(0.2, 1, n) + sum(at(s, burst(0.15, 200, 1500, d=0.05), n) for s in (0.2, 0.55, 0.8, 1.0)) * 0.8
S['volcano/travel'] = norm(x, 0.8)
n = 1.6; x = fit(thump(38, 0.25), N(n)) * 1.6 + roar(n, 90, 1600, 5) * env(N(n), 0.01, 0.9, 1.5) * 1.3 + crackle(n, 600) * env(N(n), 0.05, 1.0) + wet(n, 30, 80, 300) * 0.5 * env(N(n), 0.2, 1.0)
S['volcano/impact'] = norm(sat(x, 1.6), 0.9)
n = 0.6; x = lp(noise(n), 900) * glide(0.2, 1, n, 2) * 0.6 + at(0.35, roar(0.25, 200, 2500) * env(N(0.25), 0.01, 0.2), n) * 1.2
S['flame_breath/cast'] = norm(x, 0.75)
n = 0.6; x = roar(n, 160, 2400, 7) + crackle(n, 700) * 0.5; S['flame_breath/travel'] = norm(fade(x, 0.15), 0.7)
n = 0.4; x = hp(noise(n), 2500) * env(N(n), 0.01, 0.2, 2) * 0.7 + crackle(n, 1500) * env(N(n), 0.01, 0.25)
S['flame_breath/impact'] = norm(x, 0.55)
n = 2.0; x = osc(glide(40, 70, n, 1.5), n) * 0.6 + rumble(n, 30) * glide(0.2, 1, n) + roar(n, 80, 900, 2) * glide(0, 0.8, n, 2)
S['maximum_meteor/cast'] = norm(fade(x, 0.3), 0.8)
n = 2.0; x = roar(n, 60, 1400, 4) * glide(0.3, 1.4, n, 1.5) + osc(glide(220, 60, n), n) * 0.25 * glide(0.2, 1, n) + crackle(n, 400) * 0.5
S['maximum_meteor/travel'] = norm(x, 0.85)
n = 3.0; x = fit(thump(30, 0.5), N(n)) * 2.2 + burst(n, 40, 2500, d=0.7) * 1.6 + rumble(n, 28) * env(N(n), 0.05, 1.6, 1.5) * 1.5 + crackle(n, 300) * env(N(n), 0.3, 2.0, 1)
S['maximum_meteor/impact'] = norm(sat(x, 2.0), 0.92)
# ---------------------------------------------------------------- Idle Transfiguration
n = 0.4; x = bp(noise(n), 300, 1800) * env(N(n), 0.12, 0.15, 3) * 0.8; S['soul_touch/cast'] = norm(x, 0.55)
n = 0.35; x = bp(noise(n), 500, 3000) * env(N(n), 0.05, 0.12, 3); S['soul_touch/travel'] = norm(x, 0.5)
n = 0.9; x = fit(thump(60, 0.08), N(n)) * 1.2 + shimmer(n, 620) * 0.5 + osc(glide(420, 300, n), n) * env(N(n), 0.005, 0.4, 2) * 0.5
S['soul_touch/impact'] = norm(x, 0.85)
n = 0.6; x = wet(n, 50, 100, 500) * env(N(n), 0.1, 0.4, 1.5) + lp(noise(n), 300) * env(N(n), 0.1, 0.4) * 0.8
S['transfigured_humans/cast'] = norm(x, 0.65)
n = 0.8; x = sum(osc(glide(80 + 40 * k, 50 + 60 * k, n), n) for k in range(3)) * 0.2 * env(N(n), 0.1, 0.6, 1) + wet(n, 40, 80, 400) + crackle(n, 80, 2500) * 0.8
S['transfigured_humans/travel'] = norm(x, 0.75)
n = 0.6; x = fit(thump(70, 0.06), N(n)) + wet(n, 90, 120, 700) * env(N(n), 0.005, 0.25) + crackle(n, 200, 3000) * env(N(n), 0.005, 0.1) * 1.5
S['transfigured_humans/impact'] = norm(x, 0.8)
n = 0.5; x = wet(n, 60, 100, 600) * env(N(n), 0.05, 0.3); S['polymorphic_soul_isomer/cast'] = norm(x, 0.6)
n = 0.9; x = bp(noise(n), 150, 900) * (0.5 + 0.5 * np.sin(2 * np.pi * 7 * t(n))) * env(N(n), 0.05, 0.7, 1) + wet(n, 25, 100, 500) * 0.6
S['polymorphic_soul_isomer/travel'] = norm(x, 0.65)
n = 0.6; x = fit(thump(55, 0.08), N(n)) * 1.2 + wet(n, 120, 100, 900) * env(N(n), 0.005, 0.3) + shimmer(n, 520) * 0.25
S['polymorphic_soul_isomer/impact'] = norm(x, 0.85)
n = 0.4; x = wet(n, 50, 150, 700) * env(N(n), 0.05, 0.25); S['body_repel/cast'] = norm(x, 0.55)
n = 0.5; x = sum(osc(glide(120, 60, n), n) * env(N(n), 0.02, 0.3) for _ in range(1)) * 0.4 + wet(n, 40, 100, 400); S['body_repel/travel'] = norm(x, 0.6)
n = 0.5; x = crackle(n, 300, 3500) * env(N(n), 0.003, 0.08) * 2 + wet(n, 50, 150, 600) * env(N(n), 0.01, 0.2) + fit(thump(90, 0.04), N(n))
S['body_repel/impact'] = norm(x, 0.75)
n = 1.4; x = osc(glide(70, 40, n), n, 'saw') * 0.15 + lp(noise(n), 250) * env(N(n), 0.3, 0.9, 1) * 1.2 + wet(n, 40, 60, 300) * 0.7
S['instant_spirit_body/cast'] = norm(lp(x, 2500), 0.75)
n = 1.2; x = wet(n, 80, 60, 400) + crackle(n, 120, 2500) + lp(noise(n), 400) * 0.5; S['instant_spirit_body/travel'] = norm(fade(x, 0.2), 0.7)
n = 1.2; x = fit(thump(42, 0.2), N(n)) * 1.5 + shimmer(n, 440) * 0.4 + crackle(n, 200, 3000) * env(N(n), 0.01, 0.2)
S['instant_spirit_body/impact'] = norm(x, 0.88)
# ---------------------------------------------------------------- domains
n = 2.2; x = rumble(n, 32) * glide(0.3, 1.2, n) + osc(glide(55, 82, n), n, 'saw') * 0.08 + crackle(n, 300) * glide(0.1, 1, n)
S['domain/cim_cast'] = norm(lp(x, 3000), 0.8)
n = 2.0; x = roar(n, 60, 1500, 3) * env(N(n), 0.3, 1.4, 1.2) * 1.4 + fit(thump(34, 0.4), N(n)) * 1.4 + crackle(n, 500) * 0.6
S['domain/cim_swell'] = norm(sat(x, 1.4), 0.88)
n = 4.25; x = rumble(n, 30) * 0.8 + roar(n, 70, 900, 0.7) * 0.5 + wet(n, 12, 50, 220) * 0.8 + crackle(n, 150) * 0.4
S['domain/cim_ambience'] = norm(loopify(lp(x, 2500)), 0.6)
n = 0.6; x = roar(0.6, 100, 1600) * env(N(n), 0.04, 0.3, 2) + fit(thump(48, 0.08), N(n)); S['domain/cim_pulse'] = norm(x, 0.7)
n = 2.2; x = osc(glide(65, 98, n), n) * 0.3 + bp(noise(n), 200, 1200) * (0.5 + 0.5 * np.sin(2 * np.pi * 0.7 * t(n))) * 0.4 + wet(n, 30, 80, 300) * 0.6
S['domain/sep_cast'] = norm(fade(x, 0.3), 0.75)
n = 2.0; x = sum(osc(f, n) * 0.2 for f in (73.4, 110, 138.6, 164.8)) * env(N(n), 0.4, 1.2, 1) + crackle(n, 250, 2500) * glide(1, 0.2, n) + fit(thump(40, 0.35), N(n)) * 1.2
S['domain/sep_swell'] = norm(x, 0.85)
n = 4.25; br = 0.5 + 0.5 * np.sin(2 * np.pi * 0.35 * t(n)); x = lp(noise(n), 350) * br * 1.5 + wet(n, 8, 60, 200) * 0.6 + osc(55, n) * 0.15
S['domain/sep_ambience'] = norm(loopify(x), 0.55)
n = 0.8; x = fit(thump(58, 0.07), N(n)) + shimmer(n, 700) * 0.4; S['domain/sep_pulse'] = norm(x, 0.7)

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
for mv in sorted({k.split('/')[0] for k in S if not k.startswith('domain/')}):
    sj[f'voice.{mv}'] = {'sounds': []}
for d in ('domain_coffin_of_the_iron_mountain', 'domain_self_embodiment_of_perfection'):
    sj[f'voice.{d}'] = {'sounds': []}
json.dump(sj, open(sjp, 'w'), indent=2)
print('m5-c sounds:', len(S))
