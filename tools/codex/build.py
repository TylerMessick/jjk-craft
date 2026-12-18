#!/usr/bin/env python3
"""Builds tools/codex/out/index.html, the Jujutsu Craft codex, from the mod's data JSON, lang file and the
canonical move table (tools/spec/moves.csv). Run `python3 tools/codex/build.py --check` to verify only."""
import csv, html, json, os, sys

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
md = os.path.join(DATA, 'move')
for n in os.listdir(md):
    if n.endswith('.json'): built.add(n[:-5])

problems = []
for tid in techs:
    if f'technique.jjkcraft.{tid}' not in LANG: problems.append(f'lang missing for {tid}')
    for slot, mid in techs[tid]['slots'].items():
        if mid not in moves: problems.append(f'{tid}.{slot} -> {mid} not in moves.csv')
if '--check' in sys.argv:
    print('codex check:', 'OK' if not problems else problems)
    sys.exit(1 if problems else 0)

def mname(mid):
    return LANG.get(f'move.jjkcraft.{mid}', mid.replace('_', ' ').title())

def unlock(u):
    if u.startswith('f'): return f'{u[1:]} finger' + ('' if u == 'f1' else 's')
    return LANG.get(f'grade.jjkcraft.{u}', u)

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
        m = moves.get(mid, {})
        status = 'in game' if mid in built else f"planned {SHIPPED['technique_milestone'].get(tid, '')}"
        key = slot.replace('_hold', ' (hold)').upper()
        mrows.append(f"<tr><td>{e(key)}</td><td>{e(mname(mid))}</td><td>{e(m.get('ce', ''))}</td><td>{e(str(round(int(m['cd_t']) / 20, 1)) + ' s' if m.get('cd_t', '').isdigit() and int(m['cd_t']) else '-')}</td>"
                     f"<td>{e(m.get('damage', ''))}</td><td>{e(unlock(m.get('unlock', '0')))}</td><td class='st'>{e(status)}</td></tr>")
    dom = t.get('domain')
    dom_html = f"<p class='dom'>Domain: <b>{e(LANG.get('domain.jjkcraft.' + dom, dom))}</b></p>" if dom else "<p class='dom'>No domain</p>"
    sw = ''.join(f"<span style='background:{e(p[k])}' title='{k} {e(p[k])}'></span>" for k in ('dark', 'mid', 'light', 'accent'))
    cards.append(f"""<article class='tech' id='{e(tid)}' style='--d:{e(p['dark'])};--m:{e(p['mid'])};--l:{e(p['light'])};--a:{e(p['accent'])}'>
<header><h3>{e(LANG.get('technique.jjkcraft.' + tid, tid))}</h3><div class='sw'>{sw}</div></header>
<p class='odds'>{e(t['rarity'].title())} · {e(odds)}</p>{dom_html}
<div class='scroll'><table><thead><tr><th>Key</th><th>Move</th><th>CE</th><th>Cooldown</th><th>Damage</th><th>Unlock</th><th>Status</th></tr></thead><tbody>{''.join(mrows)}</tbody></table></div></article>""")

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
.st{{color:var(--dim)}}.scroll{{overflow-x:auto}}
ol{{list-style:none;padding:0;display:grid;gap:8px}}li{{background:var(--panel);border-radius:10px;padding:10px 14px;display:flex;gap:12px;flex-wrap:wrap}}li span{{color:var(--dim)}}li.done{{border-left:4px solid #3a5bff}}
nav{{display:flex;gap:16px;flex-wrap:wrap;margin-top:14px}}nav a{{color:var(--ink)}}
</style></head><body>
<div class="top"><div class="w"><h1>Jujutsu Craft codex</h1><p>Every innate technique, what each key does, what it costs and when you unlock it. Built from the mod's own data files, version {e(SHIPPED['version'])}.</p>
<nav><a href="#techniques">Techniques</a><a href="#combat">Combat</a><a href="#grades">Grades</a><a href="#milestones">Milestones</a></nav></div></div>
<main class="w">
<h2 id="techniques">Innate techniques</h2>
<p>Awakening rolls your origin first: Sorcerer {origins['sorcerer'] * 100:.0f}%, Heavenly Restriction {origins['heavenly_restriction'] * 100:.0f}%, Vessel {origins['vessel'] * 100:.0f}%. Sorcerers then roll a technique by weight; with unique techniques on, a held technique is skipped. Moves list damage in HP before Output.</p>
<div class="grid">{''.join(cards)}</div>
{combat}
<h2 id="grades">Grades</h2><div class="scroll"><table><thead><tr><th>Grade</th><th>Max CE</th><th>Output</th><th>Control</th><th>Regen</th><th>Bonus HP</th><th>Exam</th></tr></thead><tbody>{grade_rows}</tbody></table></div>
<p>Heavenly Restriction: no cursed energy, +{origins['hr_damage'] * 100:.0f}% damage, +{origins['hr_speed'] * 100:.0f}% speed, +{origins['hr_armor']:g} armor, immune to sure-hit.</p>
<h2 id="milestones">Milestones</h2><ol>{miles}</ol>
</main></body></html>"""
os.makedirs(os.path.join(HERE, 'out'), exist_ok=True)
open(os.path.join(HERE, 'out', 'index.html'), 'w', encoding='utf-8').write(page)
print('codex written', len(page), 'bytes;', 'problems:', problems or 'none')
