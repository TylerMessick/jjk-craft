#!/usr/bin/env python3
"""CI gate for the client smoke scene (Build spec section 2):
- WorldTests.noExperimentalPrompt: the client must get past world creation ("Loaded advancements") and reach SMOKE OK.
- every registered move cast in the scene (the driver logs SMOKE FAIL for any it missed),
- no SMOKE FAIL line, no crash report."""
import os, sys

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
if os.path.isdir(os.path.join(run, 'crash-reports')) and os.listdir(os.path.join(run, 'crash-reports')):
    problems.append('crash report written')
shots = os.listdir(os.path.join(run, 'screenshots')) if os.path.isdir(os.path.join(run, 'screenshots')) else []
report = ['screenshots: %d' % len(shots)] + (['PROBLEMS:'] + problems if problems else ['smoke OK'])
open(os.path.join(run, 'smoke-check.txt'), 'w').write('\n'.join(report) + '\n')
print('\n'.join(report))
sys.exit(1 if problems else 0)
