#!/usr/bin/env python3
"""16x16 technique-bar icons for the M2 moves, drawn here as original pixel art (no copied art).
Each icon is built from simple shapes plus hand-placed pixel grids, coloured from its technique's palette
(data/jjkcraft/jjkcraft/technique/<id>.json), with a 1 px dark outline so it reads on the slot frame.
Usage: python3 tools/art/gen_move_icons.py [assets/jjkcraft dir] [--preview out.png]
"""
import math, os, sys
from PIL import Image

OUT = 'src/main/resources/assets/jjkcraft'
PREVIEW = None
args = sys.argv[1:]
if '--preview' in args:
    i = args.index('--preview'); PREVIEW = args[i + 1]; del args[i:i + 2]
if args: OUT = args[0]
N = 16

def hx(s, a=255):
    s = s.lstrip('#'); return (int(s[0:2], 16), int(s[2:4], 16), int(s[4:6], 16), a)

def mix(a, b, t):
    return tuple(int(round(a[i] + (b[i] - a[i]) * t)) for i in range(4))

# technique palettes (kept in sync with the technique JSON by hand; extra tones are tints of them)
LIM = dict(dark=hx('#0B1E5C'), mid=hx('#2E6BFF'), light=hx('#A8E6FF'), accent=hx('#8A3BFF'),
           red=hx('#FF2E3F'), redd=hx('#7A0A18'), redl=hx('#FF9AA6'), white=hx('#EAF8FF'),
           pd=hx('#2A0B5E'), pl=hx('#C9A6FF'))
TEN = dict(ink=hx('#0B0B12'), dark=hx('#2A2140'), light=hx('#D9D4F0'), accent=hx('#5E3FA8'),
           rim=hx('#7D5FD0'), deep=hx('#17121F'), water=hx('#A9A0E8'), tongue=hx('#B0609A'))
STR = dict(dark=hx('#2A1A0E'), mid=hx('#B07A3A'), light=hx('#F0D9A0'), steel=hx('#C8C8D0'),
           steeld=hx('#6E6E7C'), wood=hx('#6B4420'), glow=hx('#FFE9B0'), red=hx('#C0303A'))
OUTLINE = hx('#05060A')
CLEAR = (0, 0, 0, 0)


class Canvas:
    def __init__(self):
        self.px = [[CLEAR] * N for _ in range(N)]

    def put(self, x, y, c):
        x, y = int(x), int(y)
        if 0 <= x < N and 0 <= y < N and c is not None:
            if c[3] >= 255 or self.px[y][x][3] == 0:
                self.px[y][x] = c
            else:  # alpha over
                self.px[y][x] = mix(self.px[y][x], (c[0], c[1], c[2], 255), c[3] / 255)

    def get(self, x, y):
        return self.px[y][x] if 0 <= x < N and 0 <= y < N else CLEAR

    def disk(self, cx, cy, r, c):
        for y in range(N):
            for x in range(N):
                if (x + 0.5 - cx) ** 2 + (y + 0.5 - cy) ** 2 <= r * r:
                    self.put(x, y, c)

    def sphere(self, cx, cy, r, ramp, light=(-0.55, -0.6)):
        """Shaded ball: ramp is dark..light; lit from the upper left."""
        lx, ly = light
        for y in range(N):
            for x in range(N):
                dx, dy = (x + 0.5 - cx) / r, (y + 0.5 - cy) / r
                d2 = dx * dx + dy * dy
                if d2 > 1: continue
                dz = math.sqrt(1 - d2)
                lum = max(0.0, -(dx * lx + dy * ly) * 0.75 + dz * 0.55)
                k = min(len(ramp) - 1, int(lum * len(ramp)))
                if d2 > 0.78: k = max(0, k - 1)  # darker rim band
                self.put(x, y, ramp[k])

    def line(self, x0, y0, x1, y1, c):
        steps = int(max(abs(x1 - x0), abs(y1 - y0)) * 2) + 1
        for i in range(steps + 1):
            t = i / steps
            self.put(round(x0 + (x1 - x0) * t - 0.5 + 0.5), round(y0 + (y1 - y0) * t - 0.5 + 0.5), c)

    def grid(self, rows, colors, ox=0, oy=0):
        for y, row in enumerate(rows):
            for x, ch in enumerate(row):
                if ch in colors: self.put(ox + x, oy + y, colors[ch])

    def outline(self, c=OUTLINE, diag=False):
        add = []
        for y in range(N):
            for x in range(N):
                if self.px[y][x][3] > 0: continue
                nb = [(1, 0), (-1, 0), (0, 1), (0, -1)] + ([(1, 1), (-1, -1), (1, -1), (-1, 1)] if diag else [])
                if any(self.get(x + dx, y + dy)[3] > 160 for dx, dy in nb): add.append((x, y))
        for x, y in add: self.px[y][x] = c

    def image(self):
        im = Image.new('RGBA', (N, N))
        for y in range(N):
            for x in range(N): im.putpixel((x, y), self.px[y][x])
        return im


ICONS = {}
def icon(fn):
    ICONS[fn.__name__] = fn; return fn

# ------------------------------------------------------------------ Limitless
@icon
def infinity():
    c = Canvas(); P = LIM
    # six faint barrier points around the sign
    for k in range(6):
        t = k * math.pi / 3 + math.pi / 6
        c.put(7.5 + 7.2 * math.cos(t), 7.5 + 7.2 * math.sin(t), P['mid'])
    pts = []
    for i in range(600):
        t = i / 600 * 2 * math.pi
        d = 1 + math.sin(t) ** 2
        pts.append((8.0 + 7.0 * math.cos(t) / d, 8.0 + 7.6 * math.sin(t) * math.cos(t) / d))
    for x, y in pts: c.disk(x, y, 1.05, P['mid'])
    for x, y in pts: c.disk(x, y, 0.5, P['light'])
    c.put(7, 7, P['white']); c.put(8, 8, P['white']); c.put(8, 7, P['light']); c.put(7, 8, P['light'])
    c.outline()
    return c

@icon
def blue():
    c = Canvas(); P = LIM
    for arm in range(3):
        for i in range(30):
            th = i / 30 * 2.6
            r = 7.6 - th * 1.15
            a = arm * 2.0944 + th * 1.25
            col = P['light'] if i < 10 else P['mid']
            c.put(7.5 + r * math.cos(a), 7.5 + r * math.sin(a), col)
    c.sphere(7.5, 7.5, 3.9, [P['dark'], P['mid'], P['mid'], P['light'], P['white']])
    c.outline()
    return c

@icon
def red():
    c = Canvas(); P = LIM
    for k in range(8):
        a = k * math.pi / 4 + math.pi / 8
        for r in (5.6, 6.4, 7.2):
            col = P['redl'] if r < 6 else P['red']
            c.put(7.5 + r * math.cos(a), 7.5 + r * math.sin(a), col)
    c.sphere(7.5, 7.5, 4.6, [P['redd'], P['red'], P['red'], P['redl'], P['redl']])
    c.put(5, 5, (255, 225, 228, 255))
    c.outline()
    return c

@icon
def maximum_blue():
    c = Canvas(); P = LIM
    # cracked ground slab
    c.grid(['################',
            '###.#####..#####',
            '##...##.....####'], {'#': P['dark']}, 0, 13)
    for x in range(16): c.put(x, 13, mix(P['dark'], P['mid'], 0.45))
    # rubble torn up off the ground and lifted toward the orb
    for x, y in ((0, 9), (14, 8), (2, 3), (13, 2)):
        c.grid(['ab', 'bb'], {'a': mix(P['dark'], P['light'], 0.45), 'b': mix(P['dark'], P['mid'], 0.5)}, x, y)
    for x0, y0 in ((3, 12), (12, 12)):
        c.line(x0, y0, 7.5 + (x0 - 7.5) * 0.5, 9, P['mid'])
    c.sphere(7.5, 6.5, 4.8, [P['dark'], P['mid'], P['mid'], P['light'], P['white']])
    c.outline()
    return c

@icon
def hollow_purple():
    c = Canvas(); P = LIM
    # blue and red merging trails
    for i in range(6):
        c.put(1 + i * 0.5, 13 - i, P['mid'] if i < 4 else P['light'])
        c.put(14 - i * 0.5, 13 - i, P['red'] if i < 4 else P['redl'])
    c.sphere(7.5, 7.0, 5.6, [P['pd'], P['accent'], P['accent'], P['pl'], P['pl']])
    # white noise inside the mass
    rng = [(6, 4), (9, 5), (4, 7), (8, 8), (10, 9), (6, 10), (11, 6), (7, 6), (5, 9)]
    for x, y in rng: c.put(x, y, P['white'])
    c.outline()
    return c

# ------------------------------------------------------------------ Ten Shadows
def ink_creature(c, rows, P, extra=None):
    cols = {'#': P['dark'], 'r': P['rim'], 'e': P['light'], 'm': P['accent'], 'k': P['ink'], 'w': P['water'], 't': P['tongue']}
    if extra: cols.update(extra)
    c.grid(rows, cols)
    # light rim on the upper-left edges of the body so ink reads on a dark slot
    body = {P['dark']}
    for y in range(N):
        for x in range(N):
            if c.get(x, y) in body and (c.get(x - 1, y)[3] == 0 or c.get(x, y - 1)[3] == 0):
                c.put(x, y, P['accent'])
    c.outline(OUTLINE)

@icon
def divine_dogs():
    c = Canvas(); P = TEN
    # a shadow wolf's head in profile, snout to the left, ears pricked
    ink_creature(c, [
        '................',
        '..........#..#..',
        '.........##.##..',
        '.........#m##m#.',
        '........#######.',
        '.......##e######',
        '.....###########',
        '...#############',
        '.k######m#######',
        '..##mmmm..######',
        '...#.#.#..######',
        '..........######',
        '.........#######',
        '........########',
        '.......#########',
        '................'], P)
    c.put(9, 5, P['light']); c.put(10, 5, P['ink'])
    return c

@icon
def nue():
    c = Canvas(); P = TEN
    ink_creature(c, [
        '................',
        '......#..#......',
        '......####......',
        '#....#e##e#....#',
        '##...#####m...##',
        '###..##mm##..###',
        '####.######.####',
        '################',
        '.######mm######.',
        '..####.##.####..',
        '...##..##..##...',
        '.......##.......',
        '......#..#......',
        '................',
        '................',
        '................'], P)
    # lightning under the talons
    for x, y in ((7, 12), (8, 13), (7, 14), (8, 15)):
        c.put(x, y, P['light'])
    c.put(6, 13, P['rim']); c.put(9, 14, P['rim'])
    return c

@icon
def toad():
    c = Canvas(); P = TEN
    ink_creature(c, [
        '................',
        '................',
        '..####....####..',
        '.#eeee#..#eeee#.',
        '.#eekk#..#ekke#.',
        '.##############.',
        '################',
        '################',
        '#mmmmmmmmmmmmmm#',
        '.######tt######.',
        '..#####tt#####..',
        '.##.##.tt.##.##.',
        '##..#..tt..#..##',
        '.......tt.......',
        '......tttt......',
        '......tttt......'], P)
    return c

@icon
def max_elephant():
    c = Canvas(); P = TEN
    ink_creature(c, [
        '................',
        '....########....',
        '.##.########.##.',
        '###m########m###',
        '####e######e####',
        '####k######k####',
        '.###########m##.',
        '..###########...',
        '.....######.....',
        '......####......',
        '......###.......',
        '......###.......',
        '.......###......',
        '........##......',
        '................',
        '................'], P)
    # water jetting out of the trunk
    for x, y in ((10, 12), (11, 11), (12, 11), (13, 12), (14, 13), (12, 14), (14, 15), (10, 14), (11, 15), (15, 11)):
        c.put(x, y, P['water'])
    c.put(13, 11, P['light'])
    return c

@icon
def rabbit_escape():
    c = Canvas(); P = TEN
    big = ['..#..#....',
           '.##.##....',
           '.##.##....',
           '.##.##....',
           '.######...',
           '.###e##...',
           '.######k..',
           '..####....',
           '.######...',
           '########..',
           '########..',
           '.##..##...']
    small = ['#.#..',
             '#.#..',
             '####.',
             '#e##k',
             '####.',
             '#####',
             '.#.#.']
    cols = {'#': P['dark'], 'e': P['light'], 'k': P['light']}
    c.grid(big, cols, 1, 3)
    c.grid(small, cols, 10, 8)
    for y in range(N):
        for x in range(N):
            if c.get(x, y) == P['dark'] and (c.get(x - 1, y)[3] == 0 or c.get(x, y - 1)[3] == 0):
                c.put(x, y, P['rim'])
    c.outline()
    for x, y in ((14, 3), (15, 3), (12, 5), (13, 5), (0, 1)):
        c.put(x, y, P['accent'])
    return c

@icon
def shadow_travel():
    c = Canvas(); P = TEN
    # a figure sinking into its own shadow: head and shoulders above the pool
    c.grid(['....###....',
            '...#####...',
            '...##e##...',
            '....###....',
            '..#######..',
            '.#########.',
            '###########'], {'#': P['dark'], 'e': P['light']}, 2, 2)
    for y in range(N):
        for x in range(N):
            if c.get(x, y) == P['dark'] and (c.get(x - 1, y)[3] == 0 or c.get(x, y - 1)[3] == 0 or c.get(x + 1, y)[3] == 0):
                c.put(x, y, P['rim'])
    # the pool swallows the body
    for y in range(N):
        for x in range(N):
            dx, dy = (x + 0.5 - 8) / 7.8, (y + 0.5 - 11.5) / 3.6
            d = dx * dx + dy * dy
            if d <= 1: c.put(x, y, P['ink'] if d < 0.6 else P['deep'])
            if 0.78 < d <= 1 and y >= 10: c.put(x, y, P['accent'])
    for x in (3, 4, 11, 12): c.put(x, 13, P['rim'])
    for x in (6, 7, 8, 9): c.put(x, 12, P['accent'])
    c.outline()
    return c

# ------------------------------------------------------------------ Straw Doll
def nail(c, x, y, P, length=6):
    """A nail flying up-right: head at (x, y), tip toward +x -y."""
    c.put(x - 1, y - 1, P['steeld']); c.put(x + 1, y + 1, P['steeld']); c.put(x, y, P['steel'])
    for i in range(1, length):
        c.put(x + i, y - i, P['steel'] if i < length - 1 else P['glow'])
    c.put(x + 1, y, P['steeld'])

@icon
def nail_volley():
    c = Canvas(); P = STR
    for x, y in ((2, 7), (5, 12), (7, 9)):
        for k in range(1, 3):
            c.put(x - k - 1, y + k - 1, mix(P['light'], CLEAR, 0.25 * k))
        nail(c, x, y, P, 7)
    c.outline()
    return c

@icon
def hairpin():
    c = Canvas(); P = STR
    # burst
    for k in range(8):
        a = k * math.pi / 4
        rr = 7.4 if k % 2 == 0 else 5.6
        c.line(8 + 2.2 * math.cos(a), 7 + 2.2 * math.sin(a), 8 + rr * math.cos(a), 7 + rr * math.sin(a), P['mid'])
    c.disk(8, 7, 3.4, P['light'])
    c.disk(8, 7, 1.9, P['glow'])
    # the nail driven into a block below
    c.grid(['################', '#####.##########', '################'],
           {'#': P['wood']}, 0, 13)
    for y in range(6, 14):
        c.put(8, y, P['steel'] if y < 13 else P['steeld'])
    c.grid(['###'], {'#': P['steel']}, 7, 6)
    c.outline()
    return c

@icon
def resonance():
    c = Canvas(); P = STR
    # glow ring around the struck heart
    for a in range(0, 360, 10):
        t = math.radians(a)
        c.put(8 + 6.6 * math.cos(t), 8 + 6.6 * math.sin(t), mix(P['light'], CLEAR, 0.35))
    c.grid(['......###.......',
            '.....#####......',
            '.....#####......',
            '......###.......',
            '..###########...',
            '..###########...',
            '......###.......',
            '......###.......',
            '.....#####......',
            '.....##.##......',
            '....##...##.....',
            '....#.....#.....'], {'#': P['mid']}, 0, 2)
    # straw texture
    for x, y in ((6, 3), (8, 4), (4, 6), (10, 7), (7, 10), (5, 12)):
        c.put(x, y, P['light'])
    c.put(7, 8, P['glow']); c.put(8, 8, P['glow']); c.put(7, 9, P['glow'])
    # the nail through the chest
    for i in range(6):
        c.put(12 - i, 4 + i, P['steel'])
    c.put(12, 3, P['steeld']); c.put(13, 4, P['steeld'])
    c.put(13, 3, P['steel'])
    c.outline()
    return c

@icon
def hammer_slam():
    c = Canvas(); P = STR
    # handle from the upper left down to the head
    for i in range(8):
        c.put(1 + i, 1 + i, P['wood']); c.put(2 + i, 1 + i, P['mid'])
    # head: a block across the handle, striking face toward the lower right
    for y in range(N):
        for x in range(N):
            u = ((x + 0.5 - 10) + (y + 0.5 - 10)) / math.sqrt(2)   # along the handle
            v = ((x + 0.5 - 10) - (y + 0.5 - 10)) / math.sqrt(2)   # across it
            if -1.6 <= u <= 1.8 and abs(v) <= 3.6:
                col = P['steel'] if u > 0.6 else P['steeld']
                if u > 1.0: col = P['glow'] if abs(v) < 2.6 else P['steel']
                c.put(x, y, col)
    # impact sparks off the face
    for x, y in ((14, 14), (15, 15), (15, 12), (12, 15), (13, 11), (11, 13)):
        c.put(x, y, P['light'])
    c.outline()
    return c


# ------------------------------------------------------------------ M3 counters (any technique)
SDP = dict(deep=hx('#103A86'), mid=hx('#3E8FFF'), light=hx('#C4F0FF'), ink=hx('#040A1C'), white=hx('#EAFBFF'))
AMPP = dict(ink=hx('#07040F'), deep=hx('#1B0E38'), haze=hx('#2C1766'), rim=hx('#8466F0'), pale=hx('#C8B8FF'))
GOLDP = dict(deep=hx('#8A5A16'), mid=hx('#C4862A'), gold=hx('#FFC35A'), light=hx('#FFEBC0'), white=hx('#FFF8E8'))

@icon
def simple_domain():
    """The field seen at a low angle: a deep pool inside a crisp bright edge, light rising off the edge, the stance at its centre."""
    c = Canvas(); P = SDP
    cx, cy, rx, ry = 7.5, 11.0, 7.2, 3.3
    for y in range(N):
        for x in range(N):
            dx, dy = (x + 0.5 - cx) / rx, (y + 0.5 - cy) / ry
            d = math.sqrt(dx * dx + dy * dy)
            if d <= 1.0:
                c.put(x, y, P['deep'] if d < 0.6 else P['mid'])
    for i in range(240):
        t = i / 240 * 2 * math.pi
        c.put(cx + rx * math.cos(t) - 0.5, cy + ry * math.sin(t) - 0.5, P['light'])
    # streams rising off the back half of the edge
    for k, (ang, h) in enumerate([(200, 4), (235, 6), (270, 7), (305, 6), (340, 4), (160, 3), (20, 3)]):
        t = math.radians(ang)
        x0, y0 = cx + rx * math.cos(t) - 0.5, cy + ry * math.sin(t) - 0.5
        for j in range(1, h + 1):
            c.put(x0 + (0.3 if k % 2 else -0.3) * j / h, y0 - j, P['light'] if j < h * 0.5 else P['mid'])
    # the figure: a small dark stance in the middle
    c.grid(['.o.', 'ooo', '.o.', 'o.o'], {'o': P['ink']}, 6, 7)
    c.outline()
    return c

@icon
def domain_amplification():
    """A body coated in a dark film: near-black silhouette, cold violet rim, a pale glint where a technique breaks on it."""
    c = Canvas(); P = AMPP
    body = ['......oo......',
            '.....oooo.....',
            '.....oooo.....',
            '......oo......',
            '...oooooooo...',
            '..oooooooooo..',
            '..oo.oooo.oo..',
            '..oo.oooo.oo..',
            '..oo.oooo.oo..',
            '.....oooo.....',
            '.....oo.oo....',
            '.....oo..oo...',
            '....oo....oo..',
            '....o......o..']
    c.grid(body, {'o': P['ink']}, 1, 1)
    c.outline(P['rim'])
    # a glint and ripple on the right shoulder: something touched it and came apart
    for (x, y) in [(13, 5), (14, 4), (14, 6), (15, 5)]:
        c.put(x, y, P['pale'])
    c.put(12, 3, P['rim']); c.put(12, 7, P['rim'])
    return c

@icon
def rct_heal():
    """Positive energy: a warm four-point light over a closing seam."""
    c = Canvas(); P = GOLDP
    cx, cy = 7.5, 7.5
    for y in range(N):
        for x in range(N):
            dx, dy = abs(x + 0.5 - cx), abs(y + 0.5 - cy)
            star = (dx * 0.42 + dy) if dx < dy else (dy * 0.42 + dx)
            if star < 2.2: c.put(x, y, P['white'])
            elif star < 4.0: c.put(x, y, P['light'])
            elif star < 6.2: c.put(x, y, P['gold'])
            elif dx + dy < 7.5 and star < 7.2: c.put(x, y, P['mid'])
    # the seam closing across it
    for i in range(6):
        c.put(3 + i, 11 - i, P['deep'])
    c.outline()
    return c


STATE = 9

def state_icons(d):
    """9x9 HUD state icons (Simple Domain on, Amplification on, RCT, RCT locked)."""
    os.makedirs(d, exist_ok=True)
    def img(rows, pal):
        im = Image.new('RGBA', (STATE, STATE), (0, 0, 0, 0))
        for y, row in enumerate(rows):
            for x, ch in enumerate(row):
                if ch in pal: im.putpixel((x, y), pal[ch])
        return im
    sd = ['.........', '...lll...', '..l...l..', '.l..o..l.', 'l...o...l', 'lmmoommml', '.lmmmmml.', '..lllll..', '.........']
    img(sd, {'l': SDP['light'], 'm': SDP['mid'], 'o': SDP['ink']}).save(os.path.join(d, 'simple_domain.png'))
    amp = ['...rrr...', '..rkkkr..', '...rkr...', '.rrkkkrr.', 'rkkkkkkkr', 'rkrkkkrkr', '..rkkkr..', '..rk.kr..', '..rr.rr..']
    img(amp, {'k': AMPP['ink'], 'r': AMPP['rim']}).save(os.path.join(d, 'amplification.png'))
    rct = ['....g....', '....l....', '...glg...', 'gllwwwllg', '...glg...', '....l....', '....g....', '.........', '.........']
    rct = ['.........', '....g....', '...glg...', '..glwlg..', '.glwwwlg.', '..glwlg..', '...glg...', '....g....', '.........']
    img(rct, {'g': GOLDP['mid'], 'l': GOLDP['gold'], 'w': GOLDP['light']}).save(os.path.join(d, 'rct.png'))
    lock = ['r.......r', '.r..g..r.', '..rglgr..', '..gr.rg..', '.gl.r.lg.', '..gr.rg..', '..rglgr..', '.r..g..r.', 'r.......r']
    img(lock, {'g': GOLDP['deep'], 'l': GOLDP['mid'], 'r': hx('#E0482A')}).save(os.path.join(d, 'rct_locked.png'))
    print('state icons: 4')


def main():
    d = os.path.join(OUT, 'textures', 'gui', 'move')
    os.makedirs(d, exist_ok=True)
    ims = []
    for name, fn in ICONS.items():
        im = fn().image()
        im.save(os.path.join(d, name + '.png'))
        ims.append((name, im))
    if PREVIEW:
        S = 10
        sheet = Image.new('RGBA', (len(ims) * (N * S + 8) + 8, N * S * 2 + 24), (24, 26, 36, 255))
        for i, (name, im) in enumerate(ims):
            big = im.resize((N * S, N * S), Image.NEAREST)
            slot = Image.new('RGBA', (N * S, N * S), (14, 16, 24, 230))
            slot.alpha_composite(big)
            sheet.alpha_composite(slot, (8 + i * (N * S + 8), 8))
            small = Image.new('RGBA', (20, 20), (14, 16, 24, 230)); small.alpha_composite(im, (2, 2))
            sheet.alpha_composite(small.resize((60, 60), Image.NEAREST), (8 + i * (N * S + 8), N * S + 16))
        sheet.save(PREVIEW)
    print('icons:', len(ims))
    state_icons(os.path.join(OUT, 'textures', 'gui', 'state'))

main()
