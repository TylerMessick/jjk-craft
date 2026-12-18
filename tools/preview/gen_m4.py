"""Build the M4 preview page: a 3D bestiary of every curse (the mod's own geo, animations and textures),
the climb from awakening to Special, and in-game shots from the CI smoke run. Usage: gen_m4.py OUTDIR SMOKEDIR"""
import json, os, re, shutil, sys, html
ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
OUT, SMOKE = sys.argv[1], sys.argv[2]
RES = os.path.join(ROOT, 'src/main/resources')
A = os.path.join(RES, 'assets/jjkcraft')
LANG = json.load(open(os.path.join(A, 'lang/en_us.json'), encoding='utf-8'))
DATA = os.path.join(RES, 'data/jjkcraft/jjkcraft/curse')
src = open(os.path.join(ROOT, 'src/main/java/com/tylermessick/jjkcraft/entity/curse/CurseEntities.java')).read()
SIZE = {m[0]: (float(m[1]), float(m[2])) for m in re.findall(r'curse\("(\w+)",\s*([\d.]+)f,\s*([\d.]+)f\)', src)}
GN = ['Grade 4', 'Grade 3', 'Grade 2', 'Semi-Grade 1', 'Grade 1', 'Special Grade']
md = os.path.join(OUT, 'm4'); os.makedirs(md, exist_ok=True); os.makedirs(os.path.join(md, 'shots'), exist_ok=True)
sets = []
for n in sorted(os.listdir(DATA)):
    try: c = json.load(open(os.path.join(DATA, n), encoding="utf-8"))
    except Exception: print("skip", n); continue
    cid = c["id"]
    geo = os.path.join(A, 'geo/entity/curse', cid + '.geo.json')
    if not os.path.exists(geo): continue
    shutil.copy(geo, md); shutil.copy(os.path.join(A, 'animations/entity/curse', cid + '.animation.json'), md)
    for s in ('', '_glowmask'):
        p = os.path.join(A, 'textures/entity/curse', cid + s + '.png')
        if os.path.exists(p): shutil.copy(p, md)
    w, h = SIZE.get(cid, (1, 2))
    sets.append({'id': cid, 'name': LANG.get('entity.jjkcraft.' + cid, cid), 'g': c['grade'], 'h': max(h, 1.0), 'w': w, 'hp': c['hp'],
                 'atk': [a['id'].replace('_', ' ') for a in c['attacks']], 'glow': os.path.exists(os.path.join(A, 'textures/entity/curse', cid + '_glowmask.png'))})
# examiner + finger bearer come from the hub preview's folder
hub = os.path.join(ROOT, 'tools/preview/m4-hub')
for f in os.listdir(hub):
    if f.startswith(('examiner', 'finger_bearer')): shutil.copy(os.path.join(hub, f), md)
sets = [s for s in sets if s['id'] != 'finger_bearer']
sets.sort(key=lambda s: (s['g'], s['hp']))
sets.append({'id': 'finger_bearer', 'name': 'Finger Bearer', 'g': 5, 'h': 3.4, 'hp': 0, 'atk': ['Detention Center boss'], 'glow': True, 'base': {'mouth': 'mouth_shut'}})
sets.append({'id': 'examiner', 'name': 'Examiner', 'g': -1, 'h': 2.0, 'hp': 0, 'atk': ['runs the promotion exams'], 'glow': True})
# smoke shots
SH = os.path.join(SMOKE, 'screenshots')
pick = ['pg_01_non_sorcerer_sees_shimmer', 'pg_02_awakening', 'pg_04_exorcising', 'pg_05_promoted_grade3']
shots = {}
for f in sorted(os.listdir(SH)):
    stem = f[len('smoke_'):-4]
    if stem in pick or stem.startswith(('8h_', 'cl_')):
        shots[stem] = f
used = []
def shot(stem, cap):
    f = shots.get(stem) or next((v for k, v in shots.items() if k.startswith(stem)), None)
    if not f: return ''
    os.system(f"convert '{os.path.join(SH, f)}' -resize 960x -quality 80 '{os.path.join(md, 'shots', f[:-4] + '.jpg')}'")
    used.append(f)
    return f"<figure><img src='m4/shots/{f[:-4]}.jpg' alt='{html.escape(cap)}' loading='lazy' width='960' height='540'><figcaption>{html.escape(cap)}</figcaption></figure>"
prog = ''.join(shot(s, c) for s, c in [
    ('pg_01', 'Before awakening: a curse is only a shimmer in the air.'),
    ('pg_02', 'Kill a Grade 4 curse at night and you awaken. The technique is rolled at random.'),
    ('pg_04', 'Exorcised curses come apart in ash and drop cursed cores.'),
    ('pg_05', 'Exorcism XP alone promotes Grade 4 to Grade 3. The grade sits on the bar.')])
gallery = []
for s in sets:
    if s['g'] < 0 or s['id'] == 'finger_bearer': continue
    rx = re.compile((r'cl_\d+c_' if s['g'] <= 1 else r'8h_\d+_') + s['id'] + (r'_' if s['g'] <= 1 else r'_ca_'))
    k = next((k for k in sorted(shots) if rx.match(k)), None)
    if s['id'] in ('drain_eye', 'hospital_hand', 'stair_crawler'): k = next((k for k in sorted(shots) if re.match(r'cl_\d+a_' + s['id'], k)), k)
    if k: gallery.append(shot(k, f"{s['name']} ({GN[s['g']]}), {k.split(s['id'] + '_')[-1].replace('_', ' ')}"))
climb = [('Awakened, Grade 4', 'Grade 3', 3, 18, 3, 0), ('Grade 3', 'Grade 2', 9, 22, 7, 1), ('Grade 2', 'Semi-Grade 1', 15, 19, 6, 1),
         ('Semi-Grade 1', 'Grade 1', 29, 41, 14, 1), ('Grade 1', 'Special Grade', 37, 17, 8, 1)]
rows = ''.join(f"<tr><td>{a}</td><td>{z}</td><td>{d}</td><td>{c}</td><td>{m}</td><td>{x}</td></tr>" for a, z, d, c, m, x in climb)
tpl = open(os.path.join(os.path.dirname(os.path.abspath(__file__)), 'm4.template.html'), encoding='utf-8').read()
out = (tpl.replace('/*SETS*/', json.dumps([{k: v for k, v in s.items()} for s in sets]))
       .replace('<!--PROG-->', prog).replace('<!--GALLERY-->', ''.join(gallery)).replace('<!--CLIMB-->', rows))
open(os.path.join(OUT, 'index.html'), 'w', encoding='utf-8').write(out)
print(len(sets), 'models', len(used), 'shots')
