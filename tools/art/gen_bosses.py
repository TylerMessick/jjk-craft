#!/usr/bin/env python3
"""M6 disaster bosses: GeckoLib geo, animations, textures + _glowmask (tools/art/ch_bosses.py).
Usage: python3 tools/art/gen_bosses.py   (ONLY=id,id for a subset)"""
import os, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import ch_kit
import ch_bosses

for bid, fn in ch_bosses.BOSSES.items():
    if os.environ.get('ONLY') and bid not in os.environ['ONLY'].split(','):
        continue
    m, shade, anims = fn()
    n = ch_kit.write_curse(m, shade, anims)
    assert n <= 160, f'{bid}: {n} cubes'
