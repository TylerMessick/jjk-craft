#!/usr/bin/env python3
"""M6 disaster-boss sounds (Rootmaw, Tidewyrm, Cindercrown, Patchwork), synthesized from scratch with the same numpy
toolkit as gen_hub.py and encoded to OGG. Writes sounds/<boss>/<name>.ogg and merges the events into sounds.json.
Usage: python3 tools/sound/gen_bosses.py <assets/jjkcraft dir>"""
import json, os, subprocess, sys, tempfile, wave
import numpy as np

HERE = os.path.dirname(os.path.abspath(__file__))
src = open(os.path.join(HERE, 'gen_hub.py')).read()
exec(src[src.index('SR = 44100'):src.index('S = {}')])   # the synthesis helpers only
rng = np.random.default_rng(20261220)
N = lambda s: int(round(SR * s))
S = {}

def creak(sec, f0=60, rate=14):
    """Wood under strain: a stick-slip pulse train through body resonances."""
    n = N(sec); y = np.zeros(n); i = 0
    while i < n:
        L = N(0.004); y[i:i + L] += rng.standard_normal(min(L, n - i)) * (0.5 + rng.random())
        i += max(1, int(SR / (rate * (0.7 + rng.random() * 0.6))))
    return bp(y, f0 * 2, 1800) + bp(y, 300, 700) * 0.6

def splash(sec, lo=300, hi=6000):
    return bp(noise(sec), lo, hi) * env(N(sec), 0.01, sec * 0.35, 3) + wet(sec, 60) * 0.5

def hiss(sec, lo=2000, hi=9000):
    return bp(noise(sec), lo, hi)

# ---- per boss: (roar base Hz, formants, texture fn for impacts)
B = {
    'rootmaw': dict(f=(70, 48), form=((80, 400), (400, 900)), tex=lambda s: creak(s, 50, 30) * 0.8),
    'tidewyrm': dict(f=(110, 70), form=((200, 700), (900, 2200)), tex=lambda s: splash(s) * 0.9),
    'cindercrown': dict(f=(90, 60), form=((150, 600), (700, 1800)), tex=lambda s: lp(noise(s), 500) * 1.4 + clicks(s, 200, 5000) * 0.4),
    'patchwork': dict(f=(180, 120), form=((500, 1300), (1400, 3200)), tex=lambda s: wet(s, 80) * 0.9 + hiss(s, 3000, 8000) * 0.2),
}
for b, p in B.items():
    f0, f1 = p['f']; tex = p['tex']
    n = 2.0
    x = growl(n, f0, f1, 0.9, p['form']) * env(N(n), .2, 1.2, 2) + growl(n, f0 * 1.5, f1 * 1.4, .6, p['form'][1:]) * env(N(n), .3, 1.0, 2) * .4
    x += fit(tex(n), N(n)) * env(N(n), .1, 1.0, 2) * 0.5
    S[f'{b}/roar'] = norm(sat(x, 1.4), 0.85)
    x = bp(noise(.5), 600, 6000) * env(N(.5), .03, .12, 3) * glide(.2, 1, .5) + fit(tex(.5), N(.5)) * env(N(.5), .02, .2, 3) * .5
    S[f'{b}/swing'] = norm(sat(x, 1.5), 0.75)
    x = fit(thump(f0 * 0.7, 1.1, .5) * 1.5, N(1.2)) + lp(noise(1.2), 240) * env(N(1.2), .005, .6, 3) * 2 + fit(tex(1.2), N(1.2)) * env(N(1.2), .005, .4, 3)
    S[f'{b}/slam'] = norm(sat(x, 1.6), 0.85)
    n = 2.6
    x = growl(n, f1 * 0.8, f0 * 1.6, 1.0, p['form']) * env(N(n), 1.1, 1.2, 2) + fit(tex(n), N(n)) * env(N(n), .6, 1.4, 2) * .8
    x += at(1.45, thump(f0 * 0.6, .9, .5) * 1.4, n) + at(1.45, bp(noise(1.0), 200, 5000) * env(N(1.0), .005, .4, 3) * .8, n)
    S[f'{b}/phase'] = norm(sat(x, 1.4), 0.85)
    n = 2.8
    x = growl(n, f0 * 2.2, f1 * 0.7, 0.9, p['form']) * env(N(n), .05, 1.7, 2) + fit(tex(n), N(n)) * env(N(n), .8, 1.6, 2) * .7 + at(1.2, thump(f0 * 0.6, .9, .5) * 1.2, n)
    S[f'{b}/death'] = norm(sat(x, 1.4), 0.85)
    x = bp(noise(1.0), 300, 3000) * glide(0, 1, 1.0, 2) * (0.6 + 0.4 * np.sin(2 * np.pi * glide(4, 14, 1.0) * t(1.0))) + osc(glide(f0 * 2, f0 * 3, 1.0), 1.0) * glide(0, .5, 1.0, 2)
    S[f'{b}/telegraph'] = norm(sat(x, 1.3), 0.6)

# ---- own sounds
x = fit(thump(60, .8, .5) * 1.3, N(1.0)) + creak(1.0, 45, 60) * env(N(1.0), .01, .5, 3) * 1.4 + lp(noise(1.0), 300) * env(N(1.0), .01, .4, 3)
S['rootmaw/root_burst'] = norm(sat(x, 1.6), 0.85)
x = creak(.7, 70, 90) * env(N(.7), .002, .25, 3) * 1.6 + bp(noise(.7), 1500, 7000) * env(N(.7), .002, .1, 4) + fit(thump(110, .3, .6), N(.7)) * .6
S['rootmaw/bark_crack'] = norm(sat(x, 1.7), 0.85)
x = fit(thump(150, .25, .7), N(.35)) + creak(.35, 90, 40) * env(N(.35), .002, .12, 4) * .8
S['rootmaw/bark_block'] = norm(sat(x, 1.4), 0.6)
n = 2.0
x = sum(fit(bell(f, 1.6, ((1, 1), (2.4, .3)), 0.8), N(n)) * 0.3 for f in (880, 1175, 1320)) * glide(1, .3, n) + hiss(n, 4000, 9000) * env(N(n), .4, 1.0, 2) * .3
x += bp(noise(n), 200, 900) * env(N(n), .3, 1.0, 2) * .5
S['rootmaw/bloom'] = norm(x, 0.7)
n = 1.6
x = bp(noise(n), 150, 4000) * env(N(n), .3, .9, 2) * 1.3 + lp(noise(n), 200) * env(N(n), .2, .8, 2) * 1.5 + wet(n, 50) * env(N(n), .4, .8, 2) * .6
S['tidewyrm/wave'] = norm(sat(x, 1.3), 0.85)
x = sum(wet(1.4, 30) * (0.5 + 0.5 * np.sin(2 * np.pi * (3 + k) * t(1.4) + k)) for k in range(3)) + bp(noise(1.4), 800, 3000) * .2
S['tidewyrm/swarm'] = norm(x, 0.7)
x = clicks(.3, 400, 6000) * env(N(.3), .002, .06, 4) * 1.5 + wet(.3, 120) * env(N(.3), .005, .1, 3) + fit(thump(200, .1, .6), N(.3)) * .4
S['tidewyrm/bite'] = norm(sat(x, 1.5), 0.7)
n = 2.5
x = bp(noise(n), 100, 1200) * (0.6 + 0.4 * np.sin(2 * np.pi * glide(1, 4, n) * t(n))) * env(N(n), .5, 1.5, 2) * 1.4 + wet(n, 40) * .4
S['tidewyrm/whirl'] = norm(sat(x, 1.3), 0.8)
x = fit(thump(90, .4, .5), N(.6)) + lp(noise(.6), 900) * env(N(.6), .005, .3, 3) * 1.4 + hiss(.6, 2000, 6000) * env(N(.6), .05, .3, 2) * .5
S['cindercrown/palm'] = norm(sat(x, 1.6), 0.8)
n = 1.8
x = lp(noise(n), 700) * env(N(n), .4, .9, 2) * 1.6 + osc(glide(70, 140, n), n) * env(N(n), .5, .8, 2) * .7 + clicks(n, 150, 4000) * env(N(n), .3, 1.0, 2) * .4
S['cindercrown/crown_flare'] = norm(sat(x, 1.5), 0.85)
x = wet(1.0, 70) * env(N(1.0), .02, .5, 3) + bp(noise(1.0), 2000, 7000) * env(N(1.0), .005, .2, 3) * (rng.random(N(1.0)) > 0.7) * .8
S['patchwork/stitch'] = norm(sat(x, 1.4), 0.75)
x = clicks(.7, 300, 5000) * env(N(.7), .002, .2, 3) * 1.5 + fit(thump(120, .3, .5), N(.7)) + wet(.7, 60) * env(N(.7), .005, .3, 3) * .7
S['patchwork/spike'] = norm(sat(x, 1.6), 0.85)
n = 2.2
x = wet(n, 50) * env(N(n), .5, 1.2, 2) + growl(n, 90, 140, 0.8, ((300, 900),)) * env(N(n), .6, 1.0, 2) * .5 + clicks(n, 40, 2500) * .4
S['patchwork/horde'] = norm(sat(x, 1.3), 0.8)
for k in S: S[k] = S[k] * 0.85

def decoded(f): return subprocess.run(['ffmpeg', '-loglevel', 'error', '-i', f, '-f', 's16le', '-'], capture_output=True, check=True).stdout
OUT = sys.argv[1]
for name, x in S.items():
    x = np.concatenate([x, np.zeros(N(0.02))])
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
    sj[f'{grp}.{nm}'] = {'subtitle': f'subtitles.jjkcraft.{grp}.{nm}', 'sounds': [f'jjkcraft:{name}']}
json.dump(sj, open(sjp, 'w'), indent=2)
print('boss sounds:', len(S))
