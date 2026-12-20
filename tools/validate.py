#!/usr/bin/env python3
"""Build spec section 4: schema checks for every data file. Fails on unknown fields, missing required fields,
wrong types, id/filename mismatches, broken cross-references and missing lang keys."""
import json, os, re, sys

ROOT = os.path.join(os.path.dirname(__file__), '..', 'src', 'main', 'resources')
DATA = os.path.join(ROOT, 'data', 'jjkcraft', 'jjkcraft')
LANG = os.path.join(ROOT, 'assets', 'jjkcraft', 'lang', 'en_us.json')
errors = []

def err(path, msg):
    errors.append(f'{os.path.relpath(path, ROOT)}: {msg}')

NUM = (int, float)
HEX = re.compile(r'^#[0-9A-Fa-f]{6}$')
RL = re.compile(r'^[a-z0-9_.-]+:[a-z0-9_./-]+$')

# field -> (required, type or validator)
def obj(fields):
    return ('obj', fields)

PALETTE = obj({'dark': (True, 'hex'), 'mid': (True, 'hex'), 'light': (True, 'hex'), 'accent': (True, 'hex')})
SCHEMAS = {
    'technique': {
        'id': (True, str), 'rarity': (True, ('common', 'rare', 'legendary', 'vessel')), 'roll_weight': (True, int),
        'palette': (True, PALETTE), 'slots': (True, 'slots'), 'domain': (False, str), 'passives': (False, list),
        'simple_domain_grade': (False, int),
    },
    'move': {
        'id': (True, str), 'technique': (True, str), 'slot': (True, ('z', 'x', 'c', 'v', 'b', 'alt', 'n', 'h', 'g')),
        'unlock': (True, obj({'grade': (False, int), 'fingers': (False, int)})),
        'input': (True, ('tap', 'hold', 'toggle', 'charge', 'tap|hold')), 'charge_t': (False, int),
        'ce': (False, NUM), 'ce_per_s': (False, NUM), 'hp_cost': (False, NUM), 'cooldown_t': (True, int),
        'executor': (True, str), 'params': (False, dict), 'tags': (False, list),
        'anim': (True, obj({'cast': (True, 'rl'), 'hold': (False, 'rl'), 'hand_sign': (False, str)})), 'cinematic': (False, 'rl'),
        'vfx': (True, str),
        'sounds': (True, obj({'cast': (True, 'rl'), 'travel': (True, 'rl'), 'impact': (True, 'rl'), 'voice': (True, 'rl')})),
        'pvp': (False, obj({'damage_mult': (False, NUM)})),
    },
    'domain': {
        'id': (True, str), 'technique': (True, str), 'type': (True, ('closed', 'open', 'incomplete')), 'ce': (True, NUM),
        'base_refinement': (True, int), 'barrier_hp': (True, obj({'inside': (True, NUM), 'outside': (True, NUM)})),
        'interior': (True, 'rl'),
        'sure_hit': (True, obj({'executor': (True, str), 'interval_t': (True, int), 'params': (False, dict)})),
        'rules': (False, list), 'cinematic': (False, 'rl'), 'hand_sign': (True, str),
    },
    'curse': {
        'id': (True, str), 'grade': (True, int), 'hp': (True, NUM), 'armor': (True, NUM), 'speed': (True, NUM),
        'group': (True, list),
        'spawn': (True, obj({'ne_min': (True, int), 'ne_max': (True, int), 'weight': (True, int), 'light_max': (True, int), 'biomes': (True, str)})),
        'ai': (True, str), 'attacks': (True, list), 'drops': (False, list), 'model': (True, 'rl'),
    },
    'tool': {
        'id': (True, str), 'grade': (True, int), 'weapon': (True, str), 'damage': (True, NUM), 'speed': (True, NUM),
        'effects': (False, list), 'unique': (False, bool), 'source': (True, str),
    },
}
LANG_KEYS = {'technique': ['technique.jjkcraft.{}'], 'move': ['move.jjkcraft.{}', 'move.jjkcraft.{}.desc'],
             'domain': ['domain.jjkcraft.{}'], 'curse': ['entity.jjkcraft.{}'], 'tool': ['item.jjkcraft.{}']}

def check(path, value, spec, where):
    req_type = spec
    if isinstance(req_type, tuple) and req_type and req_type[0] == 'obj':
        if not isinstance(value, dict):
            err(path, f'{where} must be an object'); return
        check_fields(path, value, req_type[1], where + '.')
        return
    if req_type == 'hex':
        if not (isinstance(value, str) and HEX.match(value)): err(path, f'{where} must be #RRGGBB, got {value!r}')
    elif req_type == 'rl':
        if not (isinstance(value, str) and RL.match(value)): err(path, f'{where} must be a namespaced id, got {value!r}')
    elif req_type == 'slots':
        ok_keys = {'z', 'x', 'c', 'v', 'b'} | {k + '_hold' for k in 'zxcvb'}
        if not isinstance(value, dict): err(path, f'{where} must be an object'); return
        for k, v in value.items():
            if k not in ok_keys: err(path, f'{where} has unknown slot {k!r}')
            if not isinstance(v, str): err(path, f'{where}.{k} must be a move id')
    elif isinstance(req_type, tuple) and all(isinstance(x, str) for x in req_type):
        if value not in req_type: err(path, f'{where} must be one of {req_type}, got {value!r}')
    elif req_type is NUM:
        if isinstance(value, bool) or not isinstance(value, NUM): err(path, f'{where} must be a number')
    elif req_type is int:
        if isinstance(value, bool) or not isinstance(value, int): err(path, f'{where} must be an integer')
    else:
        if not isinstance(value, req_type): err(path, f'{where} must be {req_type.__name__}')

def check_fields(path, data, fields, prefix=''):
    for k in data:
        if k not in fields: err(path, f'unknown field {prefix}{k}')
    for k, (required, t) in fields.items():
        if k not in data:
            if required: err(path, f'missing required field {prefix}{k}')
            continue
        check(path, data[k], t, prefix + k)

def load(path):
    try:
        with open(path, encoding='utf-8') as f:
            return json.load(f)
    except Exception as e:
        err(path, f'invalid JSON: {e}'); return None

lang = load(LANG) or {}
content = {}
for kind, fields in SCHEMAS.items():
    d = os.path.join(DATA, kind)
    content[kind] = {}
    if not os.path.isdir(d):
        continue
    for name in sorted(os.listdir(d)):
        if not name.endswith('.json'):
            continue
        p = os.path.join(d, name)
        data = load(p)
        if data is None: continue
        if not isinstance(data, dict): err(p, 'top level must be an object'); continue
        check_fields(p, data, fields)
        if data.get('id') != name[:-5]: err(p, f'id {data.get("id")!r} does not match file name')
        content[kind][name[:-5]] = (p, data)
        for k in LANG_KEYS[kind]:
            key = k.format(name[:-5])
            if key not in lang: err(LANG, f'missing lang key {key}')

# cross references
techs = content['technique']
for mid, (p, m) in content['move'].items():
    if m.get('technique') not in techs and m.get('technique') != 'any': err(p, f'technique {m.get("technique")!r} does not exist')
for did, (p, dd) in content['domain'].items():
    if dd.get('technique') not in techs and dd.get('technique') != 'boss': err(p, f'technique {dd.get("technique")!r} does not exist')  # 'boss': a boss-only domain (M6 Tidewyrm)
for tid, (p, t) in techs.items():
    dom = t.get('domain')
    if dom and f'domain.jjkcraft.{dom}' not in lang: err(LANG, f'missing lang key domain.jjkcraft.{dom}')
    for slot, move in (t.get('slots') or {}).items():
        if move in content['move'] and content['move'][move][1].get('technique') != tid:
            err(t and p, f'slot {slot} points at {move}, which belongs to another technique')

# technique moves: cast clips exist (tools/anim/manifest.json), hand signs exist (hand_sign.animation.json),
# the technique's slot table points back at the move, and the HUD icon exists (textures/gui/move/<id>.png)
MANIFEST = os.path.join(os.path.dirname(__file__), 'anim', 'manifest.json')
clips = load(MANIFEST) or {}
signs = (load(os.path.join(ROOT, 'assets', 'jjkcraft', 'animations', 'hand_sign.animation.json')) or {}).get('animations', {})
for mid, (p, m) in content['move'].items():
    tech = m.get('technique')
    if tech == 'any':
        continue
    anim = m.get('anim') or {}
    for k in ('cast', 'hold'):
        v = anim.get(k)
        if isinstance(v, str) and ':' in v and v.split(':', 1)[1] not in clips:
            err(p, f'anim.{k} {v} is not a clip in tools/anim/manifest.json')
    if 'hand_sign' in anim and anim['hand_sign'] not in signs:
        err(p, f'anim.hand_sign {anim["hand_sign"]!r} is not a clip in hand_sign.animation.json')
    if m.get('input') == 'charge' and not m.get('charge_t'):
        err(p, 'charge moves need charge_t > 0')
    if m.get('input') == 'toggle' and 'ce_per_s' not in m:
        err(p, 'toggle moves need ce_per_s')
    if tech in techs:
        slots = techs[tech][1].get('slots') or {}
        if mid not in slots.values():
            err(p, f'technique {tech} has no slot for this move')
        elif not any(k.split('_')[0] == m.get('slot') for k, v in slots.items() if v == mid):
            err(p, f'slot {m.get("slot")!r} does not match the technique slot table')
    if not os.path.exists(os.path.join(ROOT, 'assets', 'jjkcraft', 'textures', 'gui', 'move', mid + '.png')):
        err(p, f'missing HUD icon textures/gui/move/{mid}.png')

# every sound a move names must exist in sounds.json
SOUNDS = os.path.join(ROOT, 'assets', 'jjkcraft', 'sounds.json')
sounds = load(SOUNDS) or {}
for mid, (p, m) in content['move'].items():
    for layer, sid in (m.get('sounds') or {}).items():
        if isinstance(sid, str) and sid.startswith('jjkcraft:') and sid[9:] not in sounds:
            err(p, f'sound {sid} ({layer}) missing from sounds.json')
for k, v in sounds.items():
    for f in v.get('sounds', []):
        name = f if isinstance(f, str) else f.get('name')
        ns, path = name.split(':', 1)
        if ns == 'jjkcraft' and not os.path.exists(os.path.join(ROOT, 'assets', 'jjkcraft', 'sounds', path + '.ogg')):
            err(SOUNDS, f'{k}: missing file sounds/{path}.ogg')

# single-file tables
grades = load(os.path.join(DATA, 'grades.json'))
if grades is not None:
    g = grades.get('grades') if isinstance(grades, dict) else None
    if not isinstance(g, list) or len(g) != 6:
        err(os.path.join(DATA, 'grades.json'), 'must hold exactly 6 grades')
    else:
        gf = {'id': (True, str), 'max_ce': (True, NUM), 'output': (True, NUM), 'control': (True, NUM), 'regen': (True, NUM),
              'bonus_hp': (True, NUM), 'xp_next': (True, int), 'exam': (True, str)}
        for i, row in enumerate(g):
            check_fields(os.path.join(DATA, 'grades.json'), row, gf, f'grades[{i}].')
        for i in range(6):
            if f'grade.jjkcraft.{i}' not in lang: err(LANG, f'missing lang key grade.jjkcraft.{i}')
origins = load(os.path.join(DATA, 'origins.json'))
if origins is not None:
    check_fields(os.path.join(DATA, 'origins.json'), origins,
                 {k: (True, NUM) for k in ('sorcerer', 'heavenly_restriction', 'vessel', 'hr_damage', 'hr_speed', 'hr_armor')})

# M4 hub tables: exams.json (an exam for every grade row that names one), missions.json, finger_ledger.json (20 fingers),
# hub_site.json (every piece's template exists)
exams = load(os.path.join(DATA, 'exams.json'))
if exams is not None:
    ef = {'id': (True, str), 'hp': (True, NUM), 'damage': (True, NUM), 'speed': (True, NUM), 'armor': (True, NUM), 'moves': (True, list),
          'time_t': (True, int), 'yield_frac': (True, NUM), 'move_cd_t': (True, int)}
    ids = set()
    for i, row in enumerate(exams.get('exams', [])):
        check_fields(os.path.join(DATA, 'exams.json'), row, ef, f'exams[{i}].')
        ids.add(row.get('id'))
        for mv in row.get('moves', []):
            if mv not in ('strike', 'dash', 'talisman', 'stomp', 'flash'): err(os.path.join(DATA, 'exams.json'), f'unknown examiner move {mv!r}')
    if grades is not None and isinstance(grades.get('grades'), list):
        for row in grades['grades']:
            if row.get('exam', 'none') != 'none' and row['exam'] not in ids: err(os.path.join(DATA, 'exams.json'), f'no exam {row["exam"]!r}')
missions = load(os.path.join(DATA, 'missions.json'))
if missions is not None:
    check_fields(os.path.join(DATA, 'missions.json'), missions, {k: (True, int) for k in ('per_day', 'area_min', 'area_max', 'area_radius', 'cleanse_below')}
                 | {k: (True, list) for k in ('exorcise_count', 'exorcise_xp', 'cleanse_xp', 'deliver_xp', 'yen')})
    for k in ('exorcise_count', 'exorcise_xp', 'cleanse_xp', 'deliver_xp', 'yen'):
        if len(missions.get(k, [])) != 6: err(os.path.join(DATA, 'missions.json'), f'{k} needs one value per grade (6)')
ledger = load(os.path.join(DATA, 'finger_ledger.json'))
if ledger is not None:
    total = sum(r.get('count', 0) for r in ledger.get('sources', []))
    if total != 20: err(os.path.join(DATA, 'finger_ledger.json'), f'sources must add up to 20 fingers, got {total}')
    for r in ledger.get('sources', []):
        if f'jjkcraft.ledger.{r.get("source")}' not in lang: err(LANG, f'missing lang key jjkcraft.ledger.{r.get("source")}')
site = load(os.path.join(DATA, 'hub_site.json'))
if site is not None:
    for pc in site.get('pieces', []):
        if not os.path.exists(os.path.join(ROOT, 'data', 'jjkcraft', 'structure', 'hub', pc['template'] + '.nbt')):
            err(os.path.join(DATA, 'hub_site.json'), f'missing template structure/hub/{pc["template"]}.nbt')

# rolled weights must match the spec (section 3)
SPEC_WEIGHTS = {**{k: 14 for k in ('straw_doll', 'ratio', 'blood_manipulation', 'boogie_woogie')},
                **{k: 6 for k in ('ten_shadows', 'cursed_speech', 'disaster_flames', 'cursed_spirit_manipulation', 'deadly_sentencing', 'idle_transfiguration')},
                'limitless': 2, 'shrine': 0}
for tid, w in SPEC_WEIGHTS.items():
    if tid not in techs: err(DATA, f'technique {tid} missing')
    elif techs[tid][1].get('roll_weight') != w: err(techs[tid][0], f'roll_weight must be {w}')

counts = {k: len(v) for k, v in content.items()}
if errors:
    print(f'validate.py: {len(errors)} problem(s)')
    for e in errors: print('  ' + e)
    sys.exit(1)
print('validate.py OK', counts)
