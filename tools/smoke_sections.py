#!/usr/bin/env python3
"""Smoke-scene sections, shared by tools/check_smoke.py (per-section summary) and the CI montage step.

A screenshot belongs to a section by the first digit of its number prefix (smoke_<NN...>_<name>.png):
0x/1x M0-M1, 4x Limitless, 5x Ten Shadows, 6x Straw Doll, 7x Counters, 9x domain content; anything else is "other".
Shots whose name holds '_dom_' (the domain core's 70-85) go to 'Domain core' whatever their number.
0x/1x M0-M1, 4x Limitless, 5x Ten Shadows, 6x Straw Doll, 9x domain content; anything else is "other".

  python3 tools/smoke_sections.py montage <screenshots dir> <out dir> [title]
writes montage-<section>.jpg per section (ImageMagick montage, JPEG quality 80, 480x270 tiles labelled
with the shot name)."""
import os, re, subprocess, sys

SECTIONS = [  # (key, label, first digits, technique id in the move data)
    ('m0-m1', 'M0-M1', '0123', None),
    ('limitless', 'Limitless', '4', 'limitless'),
    ('ten-shadows', 'Ten Shadows', '5', 'ten_shadows'),
    ('straw-doll', 'Straw Doll', '6', 'straw_doll'),
    ('counters', 'Counters', '7', None),
    ('world', 'World', '8', None),
    ('hub', 'Hub (M4: Jujutsu High, exams, Detention Center, Finger Bearer)', '', None),
    ('domain-content', 'Domain content', '9', None),
    ('domain-core', 'Domain core', '', None),
    ('curses-low', 'Curses G4-G3', '', None),
    ('curses-high', 'Curses G2-Special', '', None),
    ('progression', 'Progression', '', None),
    # M5: one section per technique (shots named <prefix>_NN_<name>), plus vows/tools/forge and fingers/takeover
    ('shrine', 'Shrine', '', 'shrine'),
    ('cursed-speech', 'Cursed Speech', '', 'cursed_speech'),
    ('ratio', 'Ratio', '', 'ratio'),
    ('boogie-woogie', 'Boogie Woogie', '', 'boogie_woogie'),
    ('spirit-manipulation', 'Cursed Spirit Manipulation', '', 'cursed_spirit_manipulation'),
    ('blood', 'Blood Manipulation', '', 'blood_manipulation'),
    ('disaster-flames', 'Disaster Flames', '', 'disaster_flames'),
    ('idle-transfiguration', 'Idle Transfiguration', '', 'idle_transfiguration'),
    ('deadly-sentencing', 'Deadly Sentencing', '', 'deadly_sentencing'),
    ('fingers', 'Fingers, Takeover, King\'s Vessel', '', None),
    ('vows-tools', 'Vows, cursed tools, Cursed Forge', '', None),
    # M6
    ('bosses', 'Disaster bosses (Rootmaw, Tidewyrm, Cindercrown, Patchwork)', '', None),
]
# shot-name prefix -> section key (M5 sections)
PREFIX = {'sr': 'shrine', 'cs': 'cursed-speech', 'ra': 'ratio', 'bw': 'boogie-woogie', 'sm': 'spirit-manipulation',
          'bm': 'blood', 'df': 'disaster-flames', 'it': 'idle-transfiguration', 'ds': 'deadly-sentencing',
          'fg': 'fingers', 'vt': 'vows-tools', 'bo': 'bosses'}
OTHER = ('other', 'Other', '', None)

_NUM = re.compile(r'^(?:smoke_)?(\d)')


def section_of_shot(name):
    """Section tuple for a screenshot file name or a 'SMOKE shot <id>' id."""
    if '_dom_' in os.path.basename(name):
        return next(s for s in SECTIONS if s[0] == 'domain-core')
    if '_hub_' in os.path.basename(name):
        return next(s for s in SECTIONS if s[0] == 'hub')
    if re.match(r'^(?:smoke_)?pg_', os.path.basename(name)):
        return next(s for s in SECTIONS if s[0] == 'progression')
    if re.match(r'^(?:smoke_)?8h_', os.path.basename(name)):
        return next(s for s in SECTIONS if s[0] == 'curses-high')
    if re.match(r'^(?:smoke_)?cl_', os.path.basename(name)):
        return next(s for s in SECTIONS if s[0] == 'curses-low')
    m = re.match(r'^(?:smoke_)?([a-z]{2})_\d', os.path.basename(name))
    if m and m.group(1) in PREFIX:
        return next(s for s in SECTIONS if s[0] == PREFIX[m.group(1)])
    m = _NUM.match(os.path.basename(name))
    if m:
        for s in SECTIONS:
            if s[2] and m.group(1) in s[2]:
                return s
    return OTHER


def section_of_technique(tech):
    for s in SECTIONS:
        if s[3] and s[3] == tech:
            return s
    return None


def group_shots(shot_dir):
    groups = {}
    for f in sorted(os.listdir(shot_dir)):
        if f.lower().endswith('.png'):
            groups.setdefault(section_of_shot(f)[0], []).append(os.path.join(shot_dir, f))
    return groups


def montage(shot_dir, out_dir, title=''):
    os.makedirs(out_dir, exist_ok=True)
    made = []
    for key, files in group_shots(shot_dir).items():
        out = os.path.join(out_dir, 'montage-%s.jpg' % key)
        label = next((s[1] for s in SECTIONS + [OTHER] if s[0] == key), key)
        # -label is a read setting, so it goes before the files
        cmd = ['montage', '-label', '%t', '-pointsize', '13'] + files + ['-tile', '4x', '-geometry', '480x270+2+2',
                                                                          '-title', ('%s %s' % (title, label)).strip(), '-quality', '80', out]
        try:
            subprocess.run(cmd, check=True)
            made.append('%s (%d shots)' % (os.path.basename(out), len(files)))
        except (OSError, subprocess.CalledProcessError) as e:
            print('montage for %s failed: %s' % (key, e), file=sys.stderr)
    print('section montages: ' + (', '.join(made) if made else 'none'))


if __name__ == '__main__':
    if len(sys.argv) >= 4 and sys.argv[1] == 'montage':
        montage(sys.argv[2], sys.argv[3], sys.argv[4] if len(sys.argv) > 4 else '')
    else:
        print(__doc__)
        sys.exit(2)
