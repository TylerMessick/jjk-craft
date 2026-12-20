#!/usr/bin/env python3
"""Deadly Sentencing title cards (m5-e), our own brush restyle of a system font like the other cards:
  textures/title/domain_deadly_sentencing.png  領域展開「誅伏賜死」 (the domain card of tools/preview/m3/gen_titles.py, brass swipe)
  textures/title/ds_verdict_death_penalty.png  有罪「死刑」 (red swipe)
  textures/title/ds_verdict_confiscation.png   有罪「没収」 (indigo swipe)
  textures/title/ds_verdict_not_guilty.png     無罪 (parchment swipe)"""
import importlib.util, os

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, '..', '..', 'src', 'main', 'resources', 'assets', 'jjkcraft', 'textures', 'title')

# the domain card's functions, without running gen_titles' own two cards
src = open(os.path.join(HERE, '..', 'preview', 'm3', 'gen_titles.py'), encoding='utf-8').read()
src = src.split("\nT = os.path.join(ROOT, 'textures', 'title')")[0]
g = {'__file__': os.path.join(HERE, '..', 'preview', 'm3', 'gen_titles.py'), '__name__': 'gen_titles'}
exec(compile(src, 'gen_titles', 'exec'), g)
g['card'](os.path.join(OUT, 'domain_deadly_sentencing.png'), '誅伏賜死', (138, 114, 56), (232, 217, 168), (58, 52, 128), 61)

spec = importlib.util.spec_from_file_location('gen_straw_doll', os.path.join(HERE, 'gen_straw_doll.py'))
sd = importlib.util.module_from_spec(spec); spec.loader.exec_module(sd)
real = sd.ImageFont
class Small:
    @staticmethod
    def truetype(f, size): return real.truetype(f, Small.px)
    px = 136
sd.ImageFont = Small
sd.brush_title('有罪「死刑」', os.path.join(OUT, 'ds_verdict_death_penalty.png'), (168, 26, 36), (232, 217, 168), w=1024, h=512, seed=71)
sd.brush_title('有罪「没収」', os.path.join(OUT, 'ds_verdict_confiscation.png'), (58, 52, 128), (232, 217, 168), w=1024, h=512, seed=72)
Small.px = 230
sd.brush_title('無罪', os.path.join(OUT, 'ds_verdict_not_guilty.png'), (138, 114, 56), (232, 217, 168), w=1024, h=512, seed=73)
sd.ImageFont = real
print('wrote Deadly Sentencing title cards')
