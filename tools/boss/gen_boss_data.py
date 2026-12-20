#!/usr/bin/env python3
"""M6 disaster bosses: curse data (data/jjkcraft/jjkcraft/curse/<id>.json), the Horizon of the Captivating Skandha
domain (+ its expansion cinematic), the phase-change cinematics boss_<id>_p2/p3 and the boss lang keys.
Stats from Build spec section 6 (Bosses). Usage: python3 tools/boss/gen_boss_data.py"""
import json, os

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..', 'src', 'main', 'resources')
DATA = os.path.join(ROOT, 'data', 'jjkcraft', 'jjkcraft')
CINE = os.path.join(ROOT, 'assets', 'jjkcraft', 'cinematics')
LANG = os.path.join(ROOT, 'assets', 'jjkcraft', 'lang', 'en_us.json')

BOSSES = {
    'rootmaw': dict(name='Rootmaw', hp=600, armor=14, speed=0.24, drops=[],
                    phases=('Rootmaw', 'Rootmaw: Bloom', 'Rootmaw: Overgrowth'),
                    keep=['#3B2A1A', '#E3C45A', '#E9A6C4'],
                    attacks=[('branch_sweep', 12, 4.8, 30, 'attack_sweep'), ('root_eruption', 14, 20, 90, 'attack_roots'),
                             ('seed_volley', 6, 20, 120, 'attack_seeds'), ('flower_field', 1, 16, 300, 'attack_bloom'),
                             ('root_cage', 20, 14, 200, 'attack_cage')]),
    'tidewyrm': dict(name='Tidewyrm', hp=700, armor=10, speed=0.25, drops=[],
                     phases=('Tidewyrm', 'Tidewyrm: Undertow', 'Tidewyrm: Horizon'),
                     keep=['#0E4A55', '#7FE3E0', '#E07A5F'],
                     attacks=[('fin_slash', 11, 4.6, 28, 'attack_fin'), ('tide_surge', 12, 18, 100, 'attack_surge'),
                              ('fish_swarm', 3, 26, 140, 'attack_swarm'), ('whirlpool', 12, 14, 220, 'attack_whirl')]),
    'cindercrown': dict(name='Cindercrown', hp=650, armor=8, speed=0.25, drops=[],
                        phases=('Cindercrown', 'Cindercrown: Eruption', 'Cindercrown: Iron Mountain'),
                        keep=['#FF6A1A', '#FFC23A', '#2A1410'],
                        attacks=[('magma_palm', 12, 4.2, 30, 'attack_palm'), ('ember_insects', 5, 24, 110, 'attack_cast'),
                                 ('volcano', 20, 18, 140, 'attack_volcano'), ('crown_flare', 14, 7, 160, 'attack_flare'),
                                 ('maximum_meteor', 45, 30, 420, 'attack_meteor')]),
    'patchwork': dict(name='Patchwork', hp=600, armor=6, speed=0.28, drops=[],
                      phases=('Patchwork', 'Patchwork: Reshaped', 'Patchwork: Perfection'),
                      keep=['#3FD6E0', '#8A6A5A', '#C9B7A6'],
                      attacks=[('stitch_lash', 11, 7.5, 34, 'attack_lash'), ('soul_touch', 10, 3.4, 80, 'attack_touch'),
                               ('transfigured_horde', 0, 30, 260, 'attack_horde'), ('spike_shell', 14, 5, 140, 'attack_spikes'),
                               ('instant_spirit_body', 0, 30, 2400, 'attack_spirit')]),
}
MOVE_NAMES = {'branch_sweep': 'Branch Sweep', 'root_eruption': 'Root Eruption', 'seed_volley': 'Seed Volley',
              'flower_field': 'Flower Field', 'root_cage': 'Root Cage', 'fin_slash': 'Fin Slash', 'tide_surge': 'Tide Surge',
              'fish_swarm': 'Fish Swarm', 'whirlpool': 'Whirlpool', 'magma_palm': 'Magma Palm', 'ember_insects': 'Ember Insects',
              'volcano': 'Volcano', 'crown_flare': 'Crown Flare', 'maximum_meteor': 'Maximum: Meteor', 'stitch_lash': 'Stitch Lash',
              'soul_touch': 'Soul Touch', 'transfigured_horde': 'Transfigured Horde', 'spike_shell': 'Spike Shell',
              'instant_spirit_body': 'Instant Spirit Body of Distorted Killing'}
SOUNDS = {'roar': 'roars', 'swing': 'swings', 'slam': 'strikes', 'phase': 'changes', 'death': 'dies', 'telegraph': 'winds up',
          'root_burst': 'Roots burst', 'bark_crack': 'Bark cracks', 'bark_block': 'Bark turns a blow', 'bloom': 'Flowers bloom',
          'wave': 'A wave crashes', 'swarm': 'Fish swarm', 'bite': 'Shikigami bites', 'whirl': 'Whirlpool churns',
          'palm': 'Magma palm', 'crown_flare': 'Crown flares', 'stitch': 'Stitches tear', 'spike': 'Spikes burst', 'horde': 'Bodies climb out'}


def dump(path, obj):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'w') as f:
        json.dump(obj, f, indent=2)
        f.write('\n')


def cine(cid, length, cams, keep, sound, shakes, impact):
    return {'id': cid, 'length': length, 'short': [0.0, length], 'marks': {'impact': impact, 'release': length},
            'camera': [dict(t=t, anchor='caster', pos=list(p), look=list(l), fov=f, ease=e, clear=True) for t, p, l, f, e in cams],
            'post': [{'t': 0.0, 'letterbox': 0.12, 'saturation': 0.4, 'keep_hues': keep, 'vignette': 0.5},
                     {'t': impact - 0.1, 'chromatic': 0.2},
                     {'t': impact, 'chromatic': 0.55, 'radial_blur': 0.3, 'saturation': 0.3},
                     {'t': impact + 0.25, 'chromatic': 0.12, 'radial_blur': 0.05},
                     {'t': length - 0.2, 'letterbox': 0, 'saturation': 1, 'keep_hues': [], 'chromatic': 0, 'radial_blur': 0, 'vignette': 0}],
            'vfx': [], 'sound': [{'t': 0.0, 'event': sound}],
            'shake': [{'t': impact - 0.6, 'trauma': 0.2, 'decay': 2.0}, {'t': impact, 'trauma': 0.6, 'decay': 1.5}] if shakes else []}


def main():
    lang = json.load(open(LANG))
    for bid, b in BOSSES.items():
        dump(os.path.join(DATA, 'curse', bid + '.json'), {
            'id': bid, 'grade': 5, 'hp': b['hp'], 'armor': b['armor'], 'speed': b['speed'], 'group': [1, 1],
            'spawn': {'ne_min': 1000, 'ne_max': 1000, 'weight': 0, 'light_max': 0, 'biomes': 'none'},
            'ai': 'disaster_boss',
            'attacks': [{'id': a, 'damage': d, 'reach': r, 'cooldown_t': c, 'anim': an} for a, d, r, c, an in b['attacks']],
            'drops': [], 'model': 'jjkcraft:' + bid})
        lang['entity.jjkcraft.' + bid] = b['name']
        for n, nm in enumerate(b['phases'], 1):
            lang[f'jjkcraft.boss.{bid}_p{n}'] = nm
        for s in ['roar', 'swing', 'slam', 'phase', 'death', 'telegraph'] + {'rootmaw': ['root_burst', 'bark_crack', 'bark_block', 'bloom'],
                'tidewyrm': ['wave', 'swarm', 'bite', 'whirl'], 'cindercrown': ['palm', 'crown_flare'], 'patchwork': ['stitch', 'spike', 'horde']}[bid]:
            v = SOUNDS[s]
            lang[f'subtitles.jjkcraft.{bid}.{s}'] = (b['name'] + ' ' + v) if v[0].islower() else v
        # phase cinematics: p2 a close push-in as the body changes, p3 a low hero angle with the bigger burst
        H = {'rootmaw': 5.2, 'tidewyrm': 4.2, 'cindercrown': 4.0, 'patchwork': 2.9}[bid]
        s = H / 4.0
        for n in (2, 3):
            if n == 2:
                cams = [(0.0, (2.4 * s, 1.0 * s, 6.0 * s), (0, H * 0.55, 0), 50, 'snap'), (0.9, (1.2 * s, H * 0.55, 4.2 * s), (0, H * 0.6, 0.4), 40, 'in_out'),
                        (1.5, (-1.6 * s, 0.5, 5.0 * s), (0, H * 0.7, 0), 46, 'snap'), (2.6, (-2.2 * s, 0.7, 6.2 * s), (0, H * 0.6, 0), 56, 'linear')]
            else:
                cams = [(0.0, (-2.8 * s, 0.4, 5.0 * s), (0, H * 0.8, 0), 44, 'snap'), (1.0, (-1.4 * s, 0.35, 3.8 * s), (0, H * 0.85, 0), 38, 'in_out'),
                        (1.6, (0.0, H * 0.4, 7.5 * s), (0, H * 0.55, 0), 58, 'snap'), (2.6, (1.2 * s, H * 0.5, 8.5 * s), (0, H * 0.5, 0), 62, 'linear')]
            dump(os.path.join(CINE, f'boss_{bid}_p{n}.json'), cine(f'boss_{bid}_p{n}', 2.6, cams, b['keep'], f'jjkcraft:{bid}.phase', True, 1.5))
    for m, nm in MOVE_NAMES.items():
        lang['jjkcraft.boss.move.' + m] = nm
    lang['jjkcraft.boss.warn'] = '\u26a0 %s \u26a0'
    lang['domain.jjkcraft.horizon_of_the_captivating_skandha'] = 'Horizon of the Captivating Skandha'
    lang['item.jjkcraft.reroll_token'] = 'Reroll Token'
    lang['item.jjkcraft.reroll_token.of'] = 'Reroll Token (%s)'
    lang['item.jjkcraft.reroll_token.desc'] = 'Use to replace your cursed technique with this one.'
    lang['jjkcraft.reroll.same'] = 'You already hold this technique.'
    lang['jjkcraft.reroll.done'] = 'Your cursed technique is now %s.'
    json.dump(lang, open(LANG, 'w'), indent=2, ensure_ascii=False)
    open(LANG, 'a').write('\n')
    # the boss-only domain
    dump(os.path.join(DATA, 'domain', 'horizon_of_the_captivating_skandha.json'), {
        'id': 'horizon_of_the_captivating_skandha', 'technique': 'boss', 'type': 'closed', 'ce': 400, 'base_refinement': 9,
        'barrier_hp': {'inside': 320, 'outside': 110}, 'interior': 'jjkcraft:beach',
        'sure_hit': {'executor': 'skandha_bite', 'interval_t': 20, 'params': {'damage': 4}}, 'rules': [],
        'cinematic': 'jjkcraft:domain_horizon_of_the_captivating_skandha', 'hand_sign': 'none'})
    cams = [(0.0, (0.0, 2.6, 6.5), (0, 2.6, 0), 46, 'snap'), (0.6, (0.0, 3.2, 4.2), (0, 3.0, 0), 38, 'in_out'),
            (1.2, (3.5, 1.2, 7.0), (0, 2.0, 0), 52, 'snap'), (2.2, (0.0, 1.0, 12.0), (0, 2.4, 0), 70, 'in_out'), (3.6, (0.0, 1.4, 14.0), (0, 2.6, 0), 74, 'linear')]
    c = cine('domain_horizon_of_the_captivating_skandha', 3.6, cams, ['#7FE3E0', '#F2D49B', '#0E4A55'], 'jjkcraft:tidewyrm.wave', True, 1.2)
    c['short'] = [1.0, 2.4]
    c['post'][-1]['t'] = 3.4
    dump(os.path.join(CINE, 'domain_horizon_of_the_captivating_skandha.json'), c)


if __name__ == '__main__':
    main()
