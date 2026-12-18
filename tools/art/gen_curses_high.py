#!/usr/bin/env python3
"""Grade 2, Grade 1 and Special curses of Jujutsu Craft (not the Finger Bearer): GeckoLib geo, animations and
pixel-art textures with an emissive _glowmask, all generated here from procedural cubes (nothing traced or copied).

Writes geo/entity/curse/<id>.geo.json, animations/entity/curse/<id>.animation.json,
textures/entity/curse/<id>.png + <id>_glowmask.png, and HighClips.java (contact ticks of every attack clip).
Budgets (Design tab): Grade 2 = small curses (64x64, <= 40 cubes); Grade 1 and Special = large (128x128, <= 120).

Usage: python3 tools/art/gen_curses_high.py   (ONLY=id,id to write a subset; HighClips.java is only written for a full run)"""
import os, sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import ch_kit
import ch_g2

GROUPS = [(ch_g2.CURSES, 40, 64)]
try:
    import ch_g1
    GROUPS.append((ch_g1.CURSES, 120, 128))
except ImportError:
    pass
try:
    import ch_sp
    GROUPS.append((ch_sp.CURSES, 120, 128))
except ImportError:
    pass


def main():
    only = os.environ.get('ONLY')
    for curses, budget, tex in GROUPS:
        for cid, fn in curses.items():
            if only and cid not in only.split(','):
                continue
            m, shade, anims = fn()
            assert m.tw == tex and m.th == tex, f'{cid}: sheet {m.tw}x{m.th}, budget says {tex}'
            n = ch_kit.write_curse(m, shade, anims)
            assert n <= budget, f'{cid}: {n} cubes over the budget of {budget}'
    if not only:
        ch_kit.write_java()


if __name__ == '__main__':
    main()
