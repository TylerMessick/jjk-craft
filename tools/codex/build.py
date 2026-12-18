#!/usr/bin/env python3
"""Builds tools/codex/out/index.html, the Jujutsu Craft codex, from the mod's data JSON, lang file and the
canonical move table (tools/spec/moves.csv). Run `python3 tools/codex/build.py --check` to verify only."""
import base64, csv, html, json, os, sys

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.normpath(os.path.join(HERE, '..', '..'))
DATA = os.path.join(ROOT, 'src/main/resources/data/jjkcraft/jjkcraft')
LANG = json.load(open(os.path.join(ROOT, 'src/main/resources/assets/jjkcraft/lang/en_us.json'), encoding='utf-8'))
SHIPPED = json.load(open(os.path.join(HERE, 'shipped.json'), encoding='utf-8'))
e = html.escape

techs = {}
for n in sorted(os.listdir(os.path.join(DATA, 'technique'))):
    if n.endswith('.json'):
        t = json.load(open(os.path.join(DATA, 'technique', n), encoding='utf-8'))
        techs[t['id']] = t
grades = json.load(open(os.path.join(DATA, 'grades.json')))['grades']
origins = json.load(open(os.path.join(DATA, 'origins.json')))
moves = {}
with open(os.path.join(ROOT, 'tools/spec/moves.csv'), encoding='utf-8') as f:
    for r in csv.DictReader(f):
        moves[r['id']] = r
built = set()
mdata = {}  # move id -> the move's own data file (the in-game numbers)
md = os.path.join(DATA, 'move')
for n in os.listdir(md):
    if n.endswith('.json'):
        built.add(n[:-5])
        mdata[n[:-5]] = json.load(open(os.path.join(md, n), encoding='utf-8'))
ICONS = os.path.join(ROOT, 'src/main/resources/assets/jjkcraft/textures/gui/move')


def icon_uri(mid):
    f = os.path.join(ICONS, mid + '.png')
    if not os.path.exists(f): return None
    return 'data:image/png;base64,' + base64.b64encode(open(f, 'rb').read()).decode('ascii')

problems = []
for tid in techs:
    if f'technique.jjkcraft.{tid}' not in LANG: problems.append(f'lang missing for {tid}')
    for slot, mid in techs[tid]['slots'].items():
        if mid not in moves: problems.append(f'{tid}.{slot} -> {mid} not in moves.csv')
        if mid in built:
            for k in (f'move.jjkcraft.{mid}', f'move.jjkcraft.{mid}.desc'):
                if k not in LANG: problems.append(f'lang missing: {k}')
            if not icon_uri(mid): problems.append(f'icon missing: textures/gui/move/{mid}.png')
if '--check' in sys.argv:
    print('codex check:', 'OK' if not problems else problems)
    sys.exit(1 if problems else 0)

def mname(mid):
    return LANG.get(f'move.jjkcraft.{mid}', mid.replace('_', ' ').title())

def unlock(u):
    if u.startswith('f'): return f'{u[1:]} finger' + ('' if u == 'f1' else 's')
    return LANG.get(f'grade.jjkcraft.{u}', u)


def unlock_data(u):
    """The data file's unlock {grade, fingers}."""
    if u.get('fingers'): return unlock(f"f{u['fingers']}")
    return unlock(str(u.get('grade', 0)))


def secs(t):
    t = int(t)
    if not t: return '-'
    v = t / 20
    return (f'{v:g} s' if v < 60 else f'{v / 60:g} min')


def move_row(tid, slot, mid):
    """Table rows for one slot: the in-game numbers from the move's data file when it is built, else moves.csv."""
    m = moves.get(mid, {})
    key = slot[0].upper() + (' (hold)' if slot.endswith('_hold') else '')
    dmg = m.get('damage', '')
    dmg = '-' if dmg in ('0', '') else dmg
    d = mdata.get(mid)
    if d:
        ce = f"{d['ce_per_s']:g}/s" if 'ce_per_s' in d else f"{d['ce']:g}"
        inp = {'tap|hold': 'tap or hold', 'hold': 'hold', 'toggle': 'toggle', 'charge': 'charge'}.get(d.get('input'), '')
        ic = icon_uri(mid)
        img = f"<img class='ic' src='{ic}' width='32' height='32' alt=''>" if ic else ''
        return (f"<tr class='live'><td class='icc'>{img}</td><td>{e(key)}{('<small>' + e(inp) + '</small>') if inp else ''}</td><td><b>{e(mname(mid))}</b></td>"
                f"<td>{e(ce)}</td><td>{e(secs(d['cooldown_t']))}</td><td>{e(dmg)}</td><td>{e(unlock_data(d['unlock']))}</td>"
                f"<td class='st on'>in game</td></tr>"
                f"<tr class='desc'><td></td><td colspan='7'>{e(LANG.get(f'move.jjkcraft.{mid}.desc', ''))}</td></tr>")
    status = f"planned {SHIPPED['technique_milestone'].get(tid, '')}"
    if mid == 'mahoraga': status = 'planned M6'
    return (f"<tr><td class='icc'></td><td>{e(key)}</td><td>{e(mname(mid))}</td><td>{e(m.get('ce', ''))}</td><td>{e(secs(m['cd_t']) if m.get('cd_t', '').isdigit() else '-')}</td>"
            f"<td>{e(dmg)}</td><td>{e(unlock(m.get('unlock', '0')))}</td><td class='st'>{e(status)}</td></tr>")


# Ten Shadows shikigami, from the summoning moves' data files; the line on each is what it does in a fight
SHIKI_NOTES = {
    'divine_dog_white': 'Runs to your target\'s left, lunges and bites.',
    'divine_dog_black': 'Runs to your target\'s right, lunges and bites.',
    'divine_dog_totality': 'Hold Z with one dog destroyed: the survivor takes on its partner\'s power.',
    'nue': 'Dives in lightning and stuns; dives again every few seconds. Hold X to ride it.',
    'toad': 'Tongue pulls a target to you, or binds it in place when you sneak.',
    'max_elephant': 'Stamps, then floods the ground ahead with a wave that climbs steps.',
    'shadow_rabbit': 'Thirty of them; hostile mobs chasing you go after the rabbits instead.',
}


def shikigami_rows():
    rows = []
    t = techs.get('ten_shadows')
    if not t: return ''
    for slot in ['z', 'x', 'c', 'v', 'v_hold', 'b', 'b_hold']:
        mid = t['slots'].get(slot)
        d = mdata.get(mid)
        key = slot[0].upper() + (' (hold)' if slot.endswith('_hold') else '')
        if not d:
            if mid == 'mahoraga':
                rows.append(f"<tr><td>{e(mname(mid))}</td><td>{e(key)}</td><td>-</td><td>-</td><td class='st'>planned M6 (boss fight first)</td></tr>")
            continue
        p = d['params']
        ent = p.get('entity', '').split(':')[-1]
        if not ent: continue
        dur = secs(p['dur_t']) if p.get('dur_t') else '-'
        if mid == 'divine_dogs':
            for sub in ('divine_dog_white', 'divine_dog_black'):
                rows.append(f"<tr><td>{e(LANG.get('entity.jjkcraft.' + sub, sub))}</td><td>{e(key)}</td><td>{p.get('hp', '-')}</td><td>{p.get('bite_damage', '-')}</td><td>{e(SHIKI_NOTES[sub])} Lasts {e(dur)}.</td></tr>")
            tot = p.get('totality_entity', '').split(':')[-1]
            if tot:
                rows.append(f"<tr><td>{e(LANG.get('entity.jjkcraft.' + tot, tot))}</td><td>Z (hold)</td><td>{p.get('totality_hp', '-')}</td><td>{p.get('totality_bite', '-')}</td><td>{e(SHIKI_NOTES.get(tot, ''))}</td></tr>")
            continue
        dmg = p.get('dive_damage', p.get('damage', '-'))
        hp = p.get('hp', 1 if ent == 'shadow_rabbit' else '-')
        count = f" x{p['count']}" if p.get('count', 1) > 1 else ''
        rows.append(f"<tr><td>{e(LANG.get('entity.jjkcraft.' + ent, ent))}{e(count)}</td><td>{e(key)}</td><td>{hp}</td><td>{dmg}</td><td>{e(SHIKI_NOTES.get(ent, ''))}{(' Lasts ' + e(dur) + '.') if dur != '-' else ''}</td></tr>")
    return ''.join(rows)

total = sum(t['roll_weight'] for t in techs.values())
rows = []
order = sorted(techs.values(), key=lambda t: (-t['roll_weight'] if t['roll_weight'] else 1, t['id']))
order = sorted(techs.values(), key=lambda t: ({'legendary': 0, 'rare': 1, 'common': 2, 'vessel': 3}[t['rarity']], t['id']))
cards = []
for t in order:
    tid = t['id']; p = t['palette']
    if t['rarity'] == 'vessel':
        odds = f"Vessel only ({origins['vessel'] * 100:.0f}% of awakenings)"
    else:
        odds = f"{origins['sorcerer'] * t['roll_weight'] / total * 100:.1f}% of awakenings"
    mrows = []
    for slot in ['z', 'x', 'c', 'v', 'v_hold', 'b', 'b_hold']:
        mid = t['slots'].get(slot)
        if not mid: continue
        mrows.append(move_row(tid, slot, mid))
    live = any(mid in built for mid in t['slots'].values())
    shiki = ''
    if tid == 'ten_shadows':
        shiki = (f"<h4>Shikigami</h4><div class='scroll'><table class='shiki'><thead><tr><th>Shikigami</th><th>Key</th><th>HP</th><th>Hit</th><th>In a fight</th></tr></thead>"
                 f"<tbody>{shikigami_rows()}</tbody></table></div><p class='note'>A shikigami destroyed in a fight is gone for one in-game day. They are allied to you and to each other.</p>")
    dom = t.get('domain')
    dom_html = f"<p class='dom'>Domain: <b>{e(LANG.get('domain.jjkcraft.' + dom, dom))}</b></p>" if dom else "<p class='dom'>No domain</p>"
    sw = ''.join(f"<span style='background:{e(p[k])}' title='{k} {e(p[k])}'></span>" for k in ('dark', 'mid', 'light', 'accent'))
    cards.append(f"""<article class='tech{' live' if live else ''}' id='{e(tid)}' style='--d:{e(p['dark'])};--m:{e(p['mid'])};--l:{e(p['light'])};--a:{e(p['accent'])}'>
<header><h3>{e(LANG.get('technique.jjkcraft.' + tid, tid))}</h3><div class='sw'>{sw}</div></header>
<p class='odds'>{e(t['rarity'].title())} · {e(odds)}</p>{dom_html}
<div class='scroll'><table><thead><tr><th></th><th>Key</th><th>Move</th><th>CE</th><th>Cooldown</th><th>Damage</th><th>Unlock</th><th>Status</th></tr></thead><tbody>{''.join(mrows)}</tbody></table></div>{shiki}</article>""")

grade_rows = ''.join(f"<tr><td>{e(LANG.get(f'grade.jjkcraft.{i}', g['id']))}</td><td>{g['max_ce']:g}</td><td>{g['output']:.2f}x</td><td>{g['control'] * 100:.0f}%</td><td>{g['regen']:g}/s</td><td>+{g['bonus_hp']:g}</td><td>{e(g['exam'] if g['exam'] != 'none' else '-')}</td></tr>" for i, g in enumerate(grades))
REINF = json.load(open(os.path.join(ROOT, 'src/main/resources/data/jjkcraft/jjkcraft/move/ce_reinforcement.json')))
bf_rows = ''.join(f"<tr><td>{e(LANG.get(f'grade.jjkcraft.{i}', g['id']))}</td><td>{2 + round(g['control'] / 0.225)} t</td><td>{3 + round(g['control'] / 0.225)} t</td></tr>" for i, g in enumerate(grades))
combat = f"""<h2 id="combat">Combat core</h2>
<div class="grid"><article class="tech" style="--d:#05061A;--m:#3A5BFF;--l:#9DB4FF;--a:#DCE6FF"><header><h3>{e(LANG.get('move.jjkcraft.ce_reinforcement', 'Cursed Energy Reinforcement'))}</h3></header>
<p>Hold Left Alt. Costs {REINF['ce_per_s']:g} CE per second: +{REINF['params']['melee'] * 100:.0f}% melee damage, +{REINF['params']['armor']:g} armor, {REINF['params']['kbres'] * 100:.0f}% knockback resistance, and a cursed energy aura you can see from outside. Required for Black Flash.</p></article>
<article class="tech" style="--d:#1a0000;--m:#FF1E1E;--l:#ff8a8a;--a:#000"><header><h3>Black Flash</h3></header>
<p>While reinforced, hit something, then attack again within the window after contact. The hit deals {2.5:g}x damage, plays a short cinematic (black lightning, inverted impact frame, 黒閃), gives {250} XP and puts you in The Zone. Ping is compensated.</p>
<div class="scroll"><table><thead><tr><th>Grade</th><th>Window</th><th>In the Zone</th></tr></thead><tbody>{bf_rows}</tbody></table></div></article>
<article class="tech" style="--d:#1b0710;--m:#c21f3a;--l:#ff6f86;--a:#fff"><header><h3>The Zone</h3></header>
<p>Each Black Flash adds 30 s, up to 90 s. In the Zone your output is x1.25, CE regen keeps running in combat and the Black Flash window is one tick wider. Red static crackles around you.</p></article>
<article class="tech" style="--d:#2a1a0c;--m:#a8763e;--l:#e7c48a;--a:#fff"><header><h3>Training Dummy</h3></header>
<p>Place it from the Jujutsu Craft tab. It never dies, shows the damage of every hit, marks Black Flashes, and tells you how many ticks late a missed one was. Sneak and use it to pick it up.</p></article></div>"""
# ---- Domains (M3): every domain file, then the universal domain-era skills from their move files and lang
doms = []
for n in sorted(os.listdir(os.path.join(DATA, 'domain'))):
    if n.endswith('.json'):
        doms.append(json.load(open(os.path.join(DATA, 'domain', n), encoding='utf-8')))
SURE = {'freeze_info': 'Information overload: players are frozen 4 s, then free 1 s, again and again; mobs stay frozen. The caster takes no damage from anyone it froze.',
        'free_summons': 'No sure-hit. The floor turns to shadow: shikigami summon free and come doubled, and Shadow Travel reaches anywhere in range.'}
dom_cards = []
for d in doms:
    t = techs.get(d['technique'], {})
    p = t.get('palette', {'dark': '#05061A', 'mid': '#3A5BFF', 'light': '#9DB4FF', 'accent': '#DCE6FF'})
    kind = {'closed': 'Closed: a barrier and its own space', 'open': 'Open: no barrier', 'incomplete': 'Incomplete: no barrier, spreads over the ground'}[d['type']]
    bar = f"<tr><td>Barrier</td><td>{d['barrier_hp']['inside']:g} HP from inside, {d['barrier_hp']['outside']:g} from outside</td></tr>" if d['type'] == 'closed' else ''
    dom_cards.append(f"""<article class='tech' style='--d:{e(p['dark'])};--m:{e(p['mid'])};--l:{e(p['light'])};--a:{e(p['accent'])}'>
<header><h3>{e(LANG.get('domain.jjkcraft.' + d['id'], d['id']))}</h3></header>
<p class='odds'>{e(LANG.get('technique.jjkcraft.' + d['technique'], d['technique']))} · {e(kind)}</p>
<p>{e(SURE.get(d['sure_hit']['executor'], d['sure_hit']['executor']))}</p>
<div class='scroll'><table><tbody><tr><td>Cost</td><td>{d['ce']:g} CE</td></tr><tr><td>Refinement</td><td>{d['base_refinement']} + grade bonus + mastery</td></tr>{bar}</tbody></table></div></article>""")
skill_cards = []
for mid, col in (('domain_expansion', ('#05061A', '#7a5cff', '#c9bcff', '#fff')), ('simple_domain', ('#06121f', '#5fb7ff', '#cfe9ff', '#fff')),
                 ('domain_amplification', ('#0d0820', '#5b3fa8', '#c5b6f0', '#fff')), ('rct_heal', ('#1f1406', '#ffc35a', '#ffebc0', '#fff'))):
    if mid not in mdata: continue
    skill_cards.append(f"""<article class='tech' style='--d:{col[0]};--m:{col[1]};--l:{col[2]};--a:{col[3]}'><header><h3>{e(mname(mid))}</h3></header>
<p>{e(LANG.get('move.jjkcraft.' + mid + '.desc', ''))}</p></article>""")
domains = f"""<h2 id="domains">Domains</h2>
<p>Hold G to expand your technique's domain (Grade 1 and up, with the domain's CE and no burnout). Everyone in range is pulled inside; the sure-hit lands every second on anyone without a counter. It lasts 20 s plus 1 s per 50 CE left after the cast, and when it ends everyone returns to where they stood and your technique burns out (45 s, 20 s at Special). Cast within 6 s of another domain in range and the two clash: tap G on each beat, every clean beat pushes the bar by your Refinement, first to the edge wins and the loser burns out.</p>
<div class="grid">{''.join(dom_cards)}</div>
<h4>Counters and healing</h4>
<div class="grid">{''.join(skill_cards)}</div>"""
# ---- Curses and Negative Energy (M4 world): the bands and rewards are the mod's own numbers (NegativeEnergy, CurseGrades, CeMath)
curse_n = len([n for n in os.listdir(os.path.join(DATA, 'curse')) if n.endswith('.json')]) if os.path.isdir(os.path.join(DATA, 'curse')) else 0
band_rows = ''.join(f"<tr><td>{a}</td><td>{e(b)}</td><td>{x}</td><td>{e(c)}</td></tr>" for a, b, x, c in (
    ('0 to 30', 'Grade 4', 25, 'Cursed Core: Grade 4'), ('31 to 55', 'Grade 3', 80, 'Cursed Core: Grade 3'),
    ('56 to 75', 'Grade 2', 250, 'Cursed Core: Grade 2'), ('76 to 90', 'Grade 1', 2000, 'Cursed Core: Grade 1'),
    ('91 and up', 'one Special-grade wanderer a day (else Grade 1)', 6000, 'Cursed Core: Special Grade')))
GNAME = ['Grade 4', 'Grade 3', 'Grade 2', 'Semi-Grade 1', 'Grade 1', 'Special Grade']
roster = []
if os.path.isdir(os.path.join(DATA, 'curse')):
    for n in sorted(os.listdir(os.path.join(DATA, 'curse'))):
        if n.endswith('.json'):
            roster.append(json.load(open(os.path.join(DATA, 'curse', n), encoding='utf-8')))
roster.sort(key=lambda c: (c['grade'], c['hp']))
roster_rows = ''.join(f"<tr><td>{e(LANG.get('entity.jjkcraft.' + c['id'], c['id']))}</td><td>{e(GNAME[c['grade']])}</td><td>{c['hp']:g}</td><td>{len(c['attacks'])}</td></tr>" for c in roster)
curses = f"""<h2 id="curses">Curses and Negative Energy</h2>
<p>Curses grow where people are afraid. Every chunk holds a Negative Energy value from 0 to 100: +1 per villager, +10 per player or villager death (fading over three days), +15 at night and +40 near cursed structures. Exorcising a curse lowers its chunk's value (more for higher grades, fading back over three days), so clearing a village really makes it safer. Press F3 to see the value under you.</p>
<p>Curses spawn at night and in dark places, 22 to 46 blocks from you, at most 8 near each player. The chunk's value picks their grade. Vanilla mobs stay unless the server sets curses_replace_hostiles.</p>
<p>Until you awaken, curses are only a faint heat shimmer and their hits are fear damage that armor does not stop. Killing a Grade 4 curse with anything awakens you. Every exorcism pays Sorcerer XP by grade; reaching 1,000 XP at Grade 4 promotes you to Grade 3, and higher grades need an exam.</p>
<div class="scroll"><table><thead><tr><th>Negative Energy</th><th>Spawns</th><th>XP per exorcism</th><th>Drop</th></tr></thead><tbody>{band_rows}</tbody></table></div>
<h4>Roster</h4><div class="scroll"><table><thead><tr><th>Curse</th><th>Grade</th><th>HP</th><th>Attacks</th></tr></thead><tbody>{roster_rows}</tbody></table></div>
<h4>How to climb</h4>
<ol class="climb"><li><b>Awaken.</b><span>Kill a Grade 4 curse at night: you get your origin and a technique you can play now.</span></li>
<li><b>Grade 4 to Grade 3.</b><span>Exorcise curses; at 1,000 XP you are promoted on the spot.</span></li>
<li><b>Tokyo Jujutsu High.</b><span>It stands 200 to 320 blocks from spawn. Its board offers three missions a day sized to your grade. Taking an exorcise mission draws curses of that grade to its area until you finish it, so it is where stronger curses are.</span></li>
<li><b>Exams.</b><span>From Grade 3 up, enough XP opens the next grade's exam at the arena: beat the examiner to be promoted. Losing costs nothing but the try.</span></li>
<li><b>Unlocks.</b><span>Moves open by grade (the Unlock column above): Simple Domain at Grade 3, Reverse Cursed Technique at Semi-Grade 1, Domain Expansion and Domain Amplification at Grade 1.</span></li></ol>
<p class="note">{curse_n} curses. The game's own test plays this climb from a new player to Special grade in about 38 in-game days of missions.</p>"""
miles = ''.join(f"<li class='{'done' if m['done'] else ''}'><b>{e(m['id'])}</b> {e(m['name'])}<span>{e(m['note'])}</span></li>" for m in SHIPPED['milestones'])

page = f"""<!DOCTYPE html>
<html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>Jujutsu Craft codex</title>
<meta name="claude:search" content="Codex for the Jujutsu Craft Minecraft mod: every innate technique with its colors, moves, costs, cooldowns and unlocks, the six sorcerer grades, Awakening odds and the build milestones. Dark, ink-toned reference page like an anime wiki or game manual.">
<link href="https://fonts.googleapis.com/css2?family=Shippori+Mincho:wght@700&family=Inter:wght@400;600&display=swap" rel="stylesheet">
<style>
:root{{color-scheme:dark;--bg:#07081a;--panel:#10132e;--ink:#e6ebff;--dim:#9aa4d6;--line:#222861}}
*{{box-sizing:border-box;min-width:0}}body{{margin:0;background:var(--bg);color:var(--ink);font:16px/1.55 Inter,system-ui,sans-serif;overflow-x:clip}}
.top{{background:linear-gradient(160deg,#1b1f3b,#07081a 70%);padding:36px 20px 26px}}.w{{max-width:1240px;margin:auto}}
h1{{font:700 clamp(34px,6vw,52px)/1.05 "Shippori Mincho",serif;margin:0 0 10px}}h2{{font:700 28px/1.1 "Shippori Mincho",serif;margin:34px 0 14px}}
h3{{font:700 24px/1.1 "Shippori Mincho",serif;margin:0}}p{{color:var(--dim);max-width:70ch;margin:0 0 10px}}
main{{padding:0 20px 60px}}.grid{{display:grid;grid-template-columns:repeat(auto-fit,minmax(min(100%,520px),1fr));gap:18px}}
.tech{{background:linear-gradient(135deg,color-mix(in srgb,var(--d) 70%,#07081a),var(--panel) 60%);border-radius:14px;padding:18px;border-top:3px solid var(--m)}}
.tech header{{display:flex;justify-content:space-between;align-items:center;gap:10px;margin-bottom:6px}}
.sw{{display:flex;gap:4px}}.sw span{{width:18px;height:18px;border-radius:4px;border:1px solid #fff2}}
.odds{{color:var(--l);margin:0}}.dom{{margin:2px 0 10px}}
table{{border-collapse:collapse;width:100%;font-size:14px}}td,th{{padding:6px 8px;text-align:start;border-bottom:1px solid var(--line);white-space:nowrap}}th{{color:var(--dim);font-weight:600}}
.st{{color:var(--dim)}}.st.on{{color:var(--l);font-weight:600}}.scroll{{overflow-x:auto}}
.ic{{image-rendering:pixelated;image-rendering:crisp-edges;display:block;border-radius:5px;background:#0006;box-shadow:0 0 0 1px var(--m)}}.icc{{width:40px;padding-inline-end:0}}
td small{{display:block;color:var(--dim);font-size:11px}}tr.live td{{border-bottom:0;padding-bottom:2px}}tr.desc td{{white-space:normal;color:var(--dim);font-size:13px;padding-top:0;max-width:60ch}}
h4{{font:700 18px/1.2 "Shippori Mincho",serif;margin:18px 0 6px;color:var(--l)}}.shiki td:last-child{{white-space:normal;color:var(--dim);font-size:13px}}.note{{font-size:13px;margin-top:8px}}
.tech.live{{grid-column:1/-1}}
ol{{list-style:none;padding:0;display:grid;gap:8px}}li{{background:var(--panel);border-radius:10px;padding:10px 14px;display:flex;gap:12px;flex-wrap:wrap}}li span{{color:var(--dim)}}li.done{{border-left:4px solid #3a5bff}}
nav{{display:flex;gap:16px;flex-wrap:wrap;margin-top:14px}}nav a{{color:var(--ink)}}
</style></head><body>
<div class="top"><div class="w"><h1>Jujutsu Craft codex</h1><p>Every innate technique, what each key does, what it costs and when you unlock it. Built from the mod's own data files, version {e(SHIPPED['version'])}.</p>
<nav><a href="#techniques">Techniques</a><a href="#combat">Combat</a><a href="#domains">Domains</a><a href="#curses">Curses</a><a href="#grades">Grades</a><a href="#milestones">Milestones</a></nav></div></div>
<main class="w">
<h2 id="techniques">Innate techniques</h2>
<p>Awakening rolls your origin first: Sorcerer {origins['sorcerer'] * 100:.0f}%, Heavenly Restriction {origins['heavenly_restriction'] * 100:.0f}%, Vessel {origins['vessel'] * 100:.0f}%. Sorcerers then roll a technique by weight; with unique techniques on, a held technique is skipped. Moves list damage in HP before Output.</p>
<div class="grid">{''.join(cards)}</div>
{combat}
{domains}
{curses}
<h2 id="grades">Grades</h2><div class="scroll"><table><thead><tr><th>Grade</th><th>Max CE</th><th>Output</th><th>Control</th><th>Regen</th><th>Bonus HP</th><th>Exam</th></tr></thead><tbody>{grade_rows}</tbody></table></div>
<p>Heavenly Restriction: no cursed energy, +{origins['hr_damage'] * 100:.0f}% damage, +{origins['hr_speed'] * 100:.0f}% speed, +{origins['hr_armor']:g} armor, immune to sure-hit.</p>
<h2 id="milestones">Milestones</h2><ol>{miles}</ol>
</main></body></html>"""
os.makedirs(os.path.join(HERE, 'out'), exist_ok=True)
open(os.path.join(HERE, 'out', 'index.html'), 'w', encoding='utf-8').write(page)
print('codex written', len(page), 'bytes;', 'problems:', problems or 'none')
