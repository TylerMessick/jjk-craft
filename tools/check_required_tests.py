#!/usr/bin/env python3
"""Checks that every GameTest in tools/required_tests.txt exists as a @GameTest method, so a required test can never
be renamed or deleted without CI failing. (Whether it passes is the GameTest run's job: any failure fails CI there.)
Usage: python3 tools/check_required_tests.py"""
import os, re, sys

ROOT = os.path.join(os.path.dirname(__file__), '..')
SRC = os.path.join(ROOT, 'src', 'main', 'java')
found = set()
for d, _, files in os.walk(SRC):
    for f in files:
        if not f.endswith('.java'):
            continue
        text = open(os.path.join(d, f), encoding='utf-8').read()
        cls = f[:-5]
        for m in re.finditer(r'@GameTest\b[^\n]*\n(?:\s*@[^\n]*\n)*\s*public\s+static\s+void\s+(\w+)\s*\(\s*GameTestHelper', text):
            found.add(cls + '.' + m.group(1))
missing = []
for line in open(os.path.join(os.path.dirname(__file__), 'required_tests.txt'), encoding='utf-8'):
    line = line.split('#', 1)[0].strip()
    if line and line not in found:
        missing.append(line)
if missing:
    print('required GameTests missing: ' + ', '.join(missing))
    sys.exit(1)
print('required GameTests present: %d of %d GameTests' % (sum(1 for l in open(os.path.join(os.path.dirname(__file__), 'required_tests.txt')) if l.split('#', 1)[0].strip()), len(found)))
