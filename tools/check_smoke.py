#!/usr/bin/env python3
"""CI gate for the client smoke scene (Build spec section 2):
- WorldTests.noExperimentalPrompt: the client must get past world creation ("Loaded advancements") and reach SMOKE OK.
- every registered move cast in the scene (the driver logs SMOKE FAIL for any it missed),
- no SMOKE FAIL line, no crash report,
- no exception thrown through jjkcraft code and no ERROR logged by a jjkcraft logger in the client log.
smoke-check.txt also gets a per-section summary (M0-M1, Limitless, Ten Shadows, Straw Doll: shots, casts ok, moves
cast of the technique's moves, fails); it only reports, every failure condition above stays as it is."""
import glob, json, os, re, sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import smoke_sections as ss

run = sys.argv[1]
problems = []
smoke = os.path.join(run, 'smoke.log')
latest = os.path.join(run, 'logs', 'latest.log')
text = open(smoke, encoding='utf-8', errors='replace').read() if os.path.exists(smoke) else ''
log = open(latest, encoding='utf-8', errors='replace').read() if os.path.exists(latest) else ''
if 'Loaded advancements' not in log and 'SMOKE in world' not in text:
    problems.append('WorldTests.noExperimentalPrompt: client never got into the world (blocking screen?)')
if 'SMOKE OK' not in text:
    problems.append('smoke scene did not finish (no SMOKE OK)')
for line in text.splitlines():
    if 'SMOKE FAIL' in line:
        problems.append(line.strip())
# exceptions with a jjkcraft frame, and ERROR lines from our own loggers
lines = log.splitlines()
seen_traces = set()
for i, line in enumerate(lines):
    if re.search(r'/ERROR\] \[com\.tylermessick\.jjkcraft', line):
        problems.append('jjkcraft error: ' + line.strip()[:240])
    if line.lstrip().startswith('at com.tylermessick.jjkcraft.'):
        j = i
        while j > 0 and (lines[j].startswith('\t') or lines[j].lstrip().startswith(('at ', '...', 'Caused by', 'Suppressed'))):
            j -= 1
        if j not in seen_traces:
            seen_traces.add(j)
            problems.append('exception through jjkcraft code: ' + lines[j].strip()[:200] + ' / ' + line.strip()[:160])
if os.path.isdir(os.path.join(run, 'crash-reports')) and os.listdir(os.path.join(run, 'crash-reports')):
    problems.append('crash report written')
shots = os.listdir(os.path.join(run, 'screenshots')) if os.path.isdir(os.path.join(run, 'screenshots')) else []


def section_summary():
    """Per-section lines: a SMOKE line belongs to the section of the last shot or technique cast before it."""
    moves = {}  # move id -> technique, from the data files
    data = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'src', 'main', 'resources', 'data', 'jjkcraft',
                        'jjkcraft', 'move')
    for f in glob.glob(os.path.join(data, '*.json')):
        try:
            d = json.load(open(f, encoding='utf-8'))
            moves[d['id']] = d.get('technique')
        except (OSError, ValueError, KeyError):
            pass
    keys = [s[0] for s in ss.SECTIONS] + [ss.OTHER[0]]
    stat = {k: {'shots': 0, 'ok': {}, 'fails': []} for k in keys}
    for f in shots:
        if f.lower().endswith('.png'):
            stat[ss.section_of_shot(f)[0]]['shots'] += 1
    cur = ss.SECTIONS[0][0]
    for line in text.splitlines():
        m = re.search(r'SMOKE shot (\S+)', line)
        if m:
            cur = ss.section_of_shot(m.group(1))[0]
            continue
        m = re.search(r'SMOKE cast \w+.*\((\w+)\)', line)
        if m and ss.section_of_technique(m.group(1)):
            cur = ss.section_of_technique(m.group(1))[0]
        m = re.search(r'SMOKE cast ok (\w+)', line)
        if m:
            sec = ss.section_of_technique(moves.get(m.group(1)))
            k = sec[0] if sec else cur
            stat[k]['ok'][m.group(1)] = stat[k]['ok'].get(m.group(1), 0) + 1
            cur = k
        if 'SMOKE FAIL' in line:
            stat[cur]['fails'].append(line.strip())
    out = ['sections:']
    for key, label, _, tech in ss.SECTIONS + [ss.OTHER]:
        st = stat[key]
        if key == ss.OTHER[0] and not (st['shots'] or st['ok'] or st['fails']):
            continue
        casts = sum(st['ok'].values())
        line = '  %-12s shots %3d  casts ok %3d' % (label, st['shots'], casts)
        if tech:
            own = sorted(m for m, t in moves.items() if t == tech)
            missing = [m for m in own if m not in st['ok']]
            line += '  moves %d/%d' % (len(own) - len(missing), len(own))
            if missing:
                line += ' (not cast: %s)' % ', '.join(missing)
        line += '  fails %d' % len(st['fails'])
        out.append(line)
        if st['ok']:
            out.append('      ' + ', '.join('%s x%d' % (m, n) for m, n in sorted(st['ok'].items())))
        for f in st['fails']:
            out.append('      ' + f)
    return out


try:
    sections = section_summary()
except Exception as e:  # the summary must never hide the gate's own result
    sections = ['sections: summary failed (%s)' % e]
report = ['screenshots: %d' % len(shots)] + sections + (['PROBLEMS:'] + problems if problems else ['smoke OK'])
open(os.path.join(run, 'smoke-check.txt'), 'w').write('\n'.join(report) + '\n')
print('\n'.join(report))
sys.exit(1 if problems else 0)
