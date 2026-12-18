#!/usr/bin/env python3
"""Copies the best in-game shot(s) per M2 move from a smoke-log checkout into tools/preview/m2/ (JPEG q85, max 1280
wide) with the 16x16 move icons, records the picks in tools/preview/m2/shots.json and rewrites the gallery blocks
between the <!--GALLERY:<technique>--> markers in tools/preview/m2.html (the page itself is static).

  git archive origin/smoke-log screenshots | tar -x -C /tmp/sl   (or any smoke-log-<branch>)
  python3 -I tools/preview/gen_m2_gallery.py /tmp/sl/screenshots <source label>
"""
import html, json, os, re, shutil, sys
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
ICONS = os.path.join(HERE, '..', '..', 'src', 'main', 'resources', 'assets', 'jjkcraft', 'textures', 'gui', 'move')
OUT = os.path.join(HERE, 'm2')
PAGE = os.path.join(HERE, 'm2.html')

# (technique, move id, move name, [(shot id, caption)])
PICKS = [
    ('limitless', 'infinity', 'Infinity', [('41_infinity_arrows_hang', 'Arrows hang a block out, then drop')]),
    ('limitless', 'blue', 'Blue', [('42_blue_tap_blink_slope', 'Tap: the blink at an angle up the slope'),
                                   ('43b_blue_hold_debris', 'Hold: loose ground and mobs dragged into the point')]),
    ('limitless', 'red', 'Red', [('44c_red_fire', 'The lance leaves the hand'),
                                 ('45_red_angled_slope', 'Cast at an angle into the slope')]),
    ('limitless', 'maximum_blue', 'Maximum Blue', [('46c_maximum_blue_column_angle', 'The funnel lifts mobs and blocks 4 high')]),
    ('limitless', 'hollow_purple', 'Hollow Purple', [('47d_purple_fusion', 'Cinematic: Blue and Red fuse'),
                                                     ('47g_purple_tearing', 'The mass tears through the wall'),
                                                     ('47k_purple_aftermath_front', 'The tunnel it leaves')]),
    ('ten_shadows', 'divine_dogs', 'Divine Dogs', [('52d_dogs_flank', 'White left, black right: the flank'),
                                                   ('53c_totality_out', 'Hold with one dog destroyed: Totality')]),
    ('ten_shadows', 'nue', 'Nue', [('54e_nue_strike', 'Tap: the lightning dive'),
                                   ('55c_nue_carry_flight', 'Hold: carried in flight')]),
    ('ten_shadows', 'toad', 'Toad', [('56c_toad_reel', 'The tongue reels a husk in')]),
    ('ten_shadows', 'max_elephant', 'Max Elephant', [('57f_flood_wave', 'The flood runs out ahead'),
                                                     ('58b_flood_slope', 'On the slope: the wave climbs the steps')]),
    ('ten_shadows', 'rabbit_escape', 'Rabbit Escape', [('59c_rabbits_decoys', 'Thirty rabbits pull the husks off you')]),
    ('ten_shadows', 'shadow_travel', 'Shadow Travel', [('5b_st_sinking', 'Sinking into your own shadow at night'),
                                                       ('5f_st_fp_vignette', 'Under: the first-person ink view')]),
    ('straw_doll', 'nail_volley', 'Nail Volley', [('61a_volley_strike_angled', 'The hammer meets the tossed nails'),
                                                  ('62a_volley_into_dummy', 'A hit takes a Remnant')]),
    ('straw_doll', 'hairpin', 'Hairpin', [('63c_hairpin_burst', 'Every embedded nail bursts')]),
    ('straw_doll', 'resonance', 'Resonance', [('64e_resonance_cut_target', 'Cinematic: the nail goes into the doll'),
                                              ('64f_resonance_light_nail', 'Cut to the target: a nail of light')]),
    ('straw_doll', 'hammer_slam', 'Hammer Slam', [('65c_hammer_impact_angled', 'Impact, cast at an angle'),
                                                  ('65e_hammer_airborne_angled', 'Launched 4 blocks up')]),
]


def main(shots, source):
    os.makedirs(os.path.join(OUT, 'icon'), exist_ok=True)
    keep, missing, blocks = set(), [], {}
    for tech, mid, name, picks in PICKS:
        figs = []
        shutil.copyfile(os.path.join(ICONS, mid + '.png'), os.path.join(OUT, 'icon', mid + '.png'))
        for sid, cap in picks:
            src = os.path.join(shots, 'smoke_%s.png' % sid)
            dst = '%s.jpg' % sid
            if not os.path.exists(src):
                missing.append(sid)
                continue
            im = Image.open(src).convert('RGB')
            if im.width > 1280:
                im = im.resize((1280, round(im.height * 1280 / im.width)), Image.LANCZOS)
            im.save(os.path.join(OUT, dst), 'JPEG', quality=85, optimize=True, progressive=True)
            keep.add(dst)
            figs.append("<figure><img src='m2/%s' width='%d' height='%d' loading='lazy' alt='%s'><figcaption>%s</figcaption></figure>"
                        % (dst, im.width, im.height, html.escape(name + ': ' + cap, quote=True), html.escape(cap)))
        blocks.setdefault(tech, []).append(
            "<section class='mv' id='g-%s'><h4><img class='ic' src='m2/icon/%s.png' width='24' height='24' alt=''>%s</h4><div class='shots'>%s</div></section>"
            % (mid, mid, html.escape(name), ''.join(figs)))
    for f in os.listdir(OUT):
        if f.endswith('.jpg') and f not in keep: os.remove(os.path.join(OUT, f))
    json.dump({'source': source, 'picks': [[t, m, [s for s, _ in p]] for t, m, _, p in PICKS]},
              open(os.path.join(OUT, 'shots.json'), 'w'), indent=1)
    page = open(PAGE, encoding='utf-8').read()
    for tech, b in blocks.items():
        page = re.sub(r'(<!--GALLERY:%s-->)[\s\S]*?(<!--/GALLERY:%s-->)' % (tech, tech),
                      lambda m: m.group(1) + '\n' + '\n'.join(b) + '\n' + m.group(2), page)
    page = re.sub(r'(<span id="src">)[^<]*(</span>)', lambda m: m.group(1) + html.escape(source) + m.group(2), page)
    open(PAGE, 'w', encoding='utf-8').write(page)
    size = sum(os.path.getsize(os.path.join(OUT, f)) for f in keep)
    print('gallery: %d shots, %.1f MB%s' % (len(keep), size / 1e6, ('; missing: ' + ', '.join(missing)) if missing else ''))
    return not missing


if __name__ == '__main__':
    sys.exit(0 if main(sys.argv[1], sys.argv[2] if len(sys.argv) > 2 else '') else 1)
