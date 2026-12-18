#!/usr/bin/env python3
"""Ten Shadows shikigami for Jujutsu Craft: GeckoLib geo + animation + pixel-art textures, all generated here.

Every model, texture and animation is drawn new by this script (procedural cubes, painted per texel from 3D
position with hand-placed markings); nothing is traced or copied from any official art.

Writes (relative to src/main/resources/assets/jjkcraft):
  geo/entity/<id>.geo.json            bedrock geometry 1.12.0, box UV, 16 texels per block, root bone "root"
  animations/entity/<id>.animation.json
  textures/entity/<tex>.png + <tex>_glowmask.png

Conventions (bedrock / Blockbench space, which is what GeckoLib reads):
  units are pixels (1/16 block), ground is y = 0, the model faces -z (GeckoLib turns it to the entity's yaw),
  +x is the creature's left side. Rotations in degrees; +x pitches the front down, +z rolls the top toward +x.

Usage: python3 tools/art/gen_shikigami.py [assets_dir]
"""
import json, math, os, sys

from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
ASSETS = sys.argv[1] if len(sys.argv) > 1 else os.path.join(HERE, '..', '..', 'src', 'main', 'resources', 'assets', 'jjkcraft')


def out(*p):
    f = os.path.join(ASSETS, *p)
    os.makedirs(os.path.dirname(f), exist_ok=True)
    return f


# ====================================================================== colour + noise helpers
def hexc(h, a=255):
    h = h.lstrip('#')
    return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16), a)


def mix(a, b, t):
    t = max(0.0, min(1.0, t))
    return tuple(int(round(a[i] + (b[i] - a[i]) * t)) for i in range(4))


def clamp(v, a=0.0, b=1.0):
    return a if v < a else b if v > b else v


def hash3(ix, iy, iz, seed=0):
    n = (ix * 374761393 + iy * 668265263 + iz * 2147483647 + seed * 1442695041) & 0xFFFFFFFF
    n = ((n ^ (n >> 13)) * 1274126177) & 0xFFFFFFFF
    return ((n ^ (n >> 16)) & 0xFFFF) / 65535.0


def vnoise(x, y, z, seed=0):
    ix, iy, iz = math.floor(x), math.floor(y), math.floor(z)
    fx, fy, fz = x - ix, y - iy, z - iz
    sx, sy, sz = fx * fx * (3 - 2 * fx), fy * fy * (3 - 2 * fy), fz * fz * (3 - 2 * fz)
    def c(a, b, d): return hash3(ix + a, iy + b, iz + d, seed)
    x00 = c(0, 0, 0) + (c(1, 0, 0) - c(0, 0, 0)) * sx
    x10 = c(0, 1, 0) + (c(1, 1, 0) - c(0, 1, 0)) * sx
    x01 = c(0, 0, 1) + (c(1, 0, 1) - c(0, 0, 1)) * sx
    x11 = c(0, 1, 1) + (c(1, 1, 1) - c(0, 1, 1)) * sx
    y0 = x00 + (x10 - x00) * sy
    y1 = x01 + (x11 - x01) * sy
    return y0 + (y1 - y0) * sz


def strokes(P, along, seed, scale=1.0):
    """Anisotropic noise: long brush strokes running along axis `along` (0 x, 1 y, 2 z)."""
    q = [P[0] / (1.6 * scale), P[1] / (1.6 * scale), P[2] / (1.6 * scale)]
    q[along] /= 4.0
    return vnoise(q[0], q[1], q[2], seed) * 0.65 + vnoise(q[0] * 2.1, q[1] * 2.1, q[2] * 2.1, seed + 7) * 0.35


BAYER = [[0, 8, 2, 10], [12, 4, 14, 6], [3, 11, 1, 9], [15, 7, 13, 5]]


def ramp(colors, v, i=0, j=0, dither=0.0):
    """Pick from a colour ramp by value 0..1, with optional light ordered dither between bands."""
    n = len(colors)
    f = clamp(v) * (n - 1)
    if dither:
        f += (BAYER[j & 3][i & 3] / 16.0 - 0.47) * dither
    k = int(round(clamp(f, 0, n - 1)))
    return colors[k]


# ====================================================================== model
FACES = ('right', 'front', 'left', 'back', 'top', 'bottom')


class Cube:
    def __init__(self, bone, origin, size, mat, inflate=0.0, mirror=False, rot=None, pivot=None, share=None, tag=None):
        self.bone, self.origin, self.size, self.mat = bone, [float(v) for v in origin], [float(v) for v in size], mat
        self.inflate, self.mirror, self.rot, self.pivot, self.share, self.tag = inflate, mirror, rot, pivot, share, tag
        self.uv = None

    def uvsize(self):
        w, h, d = (int(math.floor(v)) for v in self.size)
        return 2 * (d + w), d + h

    def face_regions(self):
        """Box UV regions exactly as GeckoLib's BakedModelFactory reads them, plus texel -> 3D mapping.
        Yields (face, u0, v0, fw, fh, fn(i, j) -> (x, y, z) at the texel centre on the cube surface)."""
        u, v = self.uv
        w, h, d = (int(math.floor(s)) for s in self.size)
        ox, oy, oz = self.origin
        sx, sy, sz = self.size
        x1, y1, z1 = ox + sx, oy + sy, oz + sz
        # columns/rows are scaled to the true size so fractional cubes still map sensibly
        fx, fy, fz = (sx / w if w else 0), (sy / h if h else 0), (sz / d if d else 0)
        yield 'right', u, v + d, d, h, lambda i, j: (ox, y1 - (j + .5) * fy, z1 - (i + .5) * fz)
        yield 'front', u + d, v + d, w, h, lambda i, j: (ox + (i + .5) * fx, y1 - (j + .5) * fy, oz)
        yield 'left', u + d + w, v + d, d, h, lambda i, j: (x1, y1 - (j + .5) * fy, oz + (i + .5) * fz)
        yield 'back', u + 2 * d + w, v + d, w, h, lambda i, j: (x1 - (i + .5) * fx, y1 - (j + .5) * fy, z1)
        yield 'top', u + d, v, w, d, lambda i, j: (ox + (i + .5) * fx, y1, z1 - (j + .5) * fz)
        yield 'bottom', u + d + w, v, w, d, lambda i, j: (ox + (i + .5) * fx, oy, z1 - (j + .5) * fz)


class Bone:
    def __init__(self, name, parent, pivot, rot=None):
        self.name, self.parent, self.pivot, self.rot, self.cubes = name, parent, [float(v) for v in pivot], rot, []


class Model:
    def __init__(self, mid, tw, th):
        self.id, self.tw, self.th = mid, tw, th
        self.bones, self.by_name = [], {}
        self.bone('root', None, (0, 0, 0))

    def bone(self, name, parent, pivot, rot=None):
        assert name not in self.by_name, name
        b = Bone(name, parent, pivot, rot)
        self.bones.append(b)
        self.by_name[name] = b
        return b

    def box(self, bone, origin, size, mat, **kw):
        c = Cube(bone, origin, size, mat, **kw)
        self.by_name[bone].cubes.append(c)
        return c

    def cubes(self):
        return [c for b in self.bones for c in b.cubes]

    def pack(self):
        """Skyline bottom-left packing of the box-UV crosses; tries a few orderings and keeps the first fit."""
        todo = [c for c in self.cubes() if c.share is None]
        orders = [lambda c: (-c.uvsize()[1], -c.uvsize()[0]), lambda c: (-c.uvsize()[0], -c.uvsize()[1]),
                  lambda c: -c.uvsize()[0] * c.uvsize()[1], lambda c: (-max(c.uvsize()), -min(c.uvsize()))]
        best_fail = None
        for key in orders:
            res = self._skyline(sorted(todo, key=key))
            if res:
                break
            best_fail = True
        else:
            used = sum(cc.uvsize()[0] * cc.uvsize()[1] for cc in todo)
            raise SystemExit(f'{self.id}: UV does not fit {self.tw}x{self.th}; total area {used}')
        for c in self.cubes():
            if c.share is not None:
                c.uv = c.share.uv

    def _skyline(self, todo):
        sky = [0] * self.tw
        place = {}
        for c in todo:
            w, h = c.uvsize()
            best = None
            for x in range(0, self.tw - w + 1):
                y = max(sky[x:x + w]) if w else 0
                waste = sum(y - sky[k] for k in range(x, x + w))
                if best is None or (y + h, waste) < (best[1] + h, best[2]):
                    best = (x, y, waste)
            if best is None or best[1] + h > self.th:
                return False
            x, y, _ = best
            place[id(c)] = (x, y)
            for k in range(x, x + w):
                sky[k] = y + h
        for c in todo:
            c.uv = place[id(c)]
        self.uv_height = max(sky)
        return True

    def paint(self, shader):
        tex = Image.new('RGBA', (self.tw, self.th), (0, 0, 0, 0))
        glow = Image.new('RGBA', (self.tw, self.th), (0, 0, 0, 0))
        tp, gp = tex.load(), glow.load()
        for c in self.cubes():
            if c.share is not None:
                continue
            for face, u0, v0, fw, fh, fn in c.face_regions():
                for j in range(fh):
                    for i in range(fw):
                        P = fn(i, j)
                        ctx = Ctx(c, face, P, i, j, fw, fh)
                        col, g = shader(ctx)
                        tp[u0 + i, v0 + j] = col
                        if g:
                            gp[u0 + i, v0 + j] = g
        return tex, glow

    def geo_json(self):
        xs, ys, zs = [], [], []
        for c in self.cubes():
            xs += [c.origin[0], c.origin[0] + c.size[0]]
            ys += [c.origin[1], c.origin[1] + c.size[1]]
            zs += [c.origin[2], c.origin[2] + c.size[2]]
        vbw = math.ceil(max(max(abs(v) for v in xs), max(abs(v) for v in zs)) * 2 / 16 + 2)
        vbh = math.ceil(max(ys) / 16 + 2)
        bones = []
        for b in self.bones:
            bj = {'name': b.name}
            if b.parent:
                bj['parent'] = b.parent
            bj['pivot'] = [r(v) for v in b.pivot]
            if b.rot:
                bj['rotation'] = [r(v) for v in b.rot]
            if b.cubes:
                cl = []
                for c in b.cubes:
                    cj = {'origin': [r(v) for v in c.origin], 'size': [r(v) for v in c.size], 'uv': list(c.uv)}
                    if c.inflate:
                        cj['inflate'] = r(c.inflate)
                    if c.mirror:
                        cj['mirror'] = True
                    if c.rot:
                        cj['pivot'] = [r(v) for v in c.pivot]
                        cj['rotation'] = [r(v) for v in c.rot]
                    cl.append(cj)
                bj['cubes'] = cl
            bones.append(bj)
        return {'format_version': '1.12.0', 'minecraft:geometry': [{
            'description': {'identifier': 'geometry.' + self.id, 'texture_width': self.tw, 'texture_height': self.th,
                            'visible_bounds_width': vbw, 'visible_bounds_height': vbh, 'visible_bounds_offset': [0, vbh / 2, 0]},
            'bones': bones}]}


def r(v):
    v = round(v, 4)
    return int(v) if v == int(v) else v


class Ctx:
    """What a shader sees for one texel: cube, face, rest-pose 3D point (px), texel coords on the face."""
    __slots__ = ('cube', 'mat', 'face', 'P', 'i', 'j', 'fw', 'fh', 'x', 'y', 'z')

    def __init__(self, cube, face, P, i, j, fw, fh):
        self.cube, self.mat, self.face, self.P, self.i, self.j, self.fw, self.fh = cube, cube.mat, face, P, i, j, fw, fh
        self.x, self.y, self.z = P

    @property
    def side(self):
        return self.face in ('right', 'front', 'left', 'back')

    def top_edge(self, n=1):
        return self.side and self.j < n

    def bottom_edge(self, n=1):
        return self.side and self.j >= self.fh - n

    def rim(self, n=1):
        return self.i < n or self.j < n or self.i >= self.fw - n or self.j >= self.fh - n

    def v(self):
        """0 at the bottom of the cube, 1 at the top (for side faces)."""
        oy, sy = self.cube.origin[1], self.cube.size[1]
        return (self.y - oy) / sy if sy else 0.5


# ====================================================================== animation
def ease(kind, x):
    x = clamp(x)
    if kind == 'lin':
        return x
    if kind == 'in':
        return x * x * x
    if kind == 'out':
        return 1 - (1 - x) ** 3
    if kind == 'io':
        return x * x * (3 - 2 * x)
    if kind == 'sine':
        return 0.5 - 0.5 * math.cos(math.pi * x)
    if kind == 'back':  # overshoot then settle
        c1 = 1.70158 * 1.2
        c3 = c1 + 1
        return 1 + c3 * (x - 1) ** 3 + c1 * (x - 1) ** 2
    if kind == 'in2':
        return x * x
    if kind == 'out2':
        return 1 - (1 - x) ** 2
    raise ValueError(kind)


def track(t, keys):
    """keys: [(t, value), (t, value, ease), ...]; ease names the curve INTO that key. value: number or tuple."""
    if t <= keys[0][0]:
        return keys[0][1]
    for a, b in zip(keys, keys[1:]):
        if t <= b[0]:
            f = ease(b[2] if len(b) > 2 else 'io', (t - a[0]) / (b[0] - a[0]))
            if isinstance(a[1], tuple):
                return tuple(av + (bv - av) * f for av, bv in zip(a[1], b[1]))
            return a[1] + (b[1] - a[1]) * f
    return keys[-1][1]


def S(t, period, phase=0.0):
    return math.sin(2 * math.pi * (t / period + phase))


def C(t, period, phase=0.0):
    return math.cos(2 * math.pi * (t / period + phase))


def decay(t, t0, rate):
    return math.exp(-max(0.0, t - t0) * rate) if t >= t0 else 0.0


class Pose:
    def __init__(self):
        self.d = {}

    def _add(self, bone, ch, v, base):
        cur = self.d.setdefault(bone, {}).get(ch, base)
        if ch == 'scale':
            self.d[bone][ch] = tuple(c * x for c, x in zip(cur, v))
        else:
            self.d[bone][ch] = tuple(c + x for c, x in zip(cur, v))

    def rot(self, bone, x=0, y=0, z=0):
        self._add(bone, 'rotation', (x, y, z), (0, 0, 0))
        return self

    def pos(self, bone, x=0, y=0, z=0):
        self._add(bone, 'position', (x, y, z), (0, 0, 0))
        return self

    def scl(self, bone, x=1, y=1, z=1):
        self._add(bone, 'scale', (x, y, z), (1, 1, 1))
        return self


def bake_anim(fn, length, loop, bones, step=0.05, tol_rot=0.12, tol_pos=0.015):
    times = [round(k * step, 4) for k in range(int(round(length / step)) + 1)]
    if times[-1] < length:
        times.append(length)
    samples = [fn(t).d for t in times]
    out_b = {}
    for b in bones:
        chans = {}
        for ch, base, tol in (('rotation', (0, 0, 0), tol_rot), ('position', (0, 0, 0), tol_pos), ('scale', (1, 1, 1), 0.002)):
            vals = [s.get(b, {}).get(ch, base) for s in samples]
            if all(max(abs(a - c) for a, c in zip(v, base)) < 1e-6 for v in vals):
                continue
            keep = simplify(times, vals, tol)
            chans[ch] = {fmt_t(times[k]): [r(round(x, 3)) for x in vals[k]] for k in keep}
        if chans:
            out_b[b] = chans
    return {'loop': True if loop else 'hold_on_last_frame', 'animation_length': length, 'bones': out_b}


def fmt_t(t):
    s = ('%.4f' % t).rstrip('0')
    return s + '0' if s.endswith('.') else s


def simplify(times, vals, tol):
    """Greedy key reduction: keep the fewest keys whose linear interpolation stays within tol of every sample."""
    n = len(times)
    keep = [0]
    a = 0
    while a < n - 1:
        b = a + 1
        while b + 1 < n:
            ok = True
            for k in range(a + 1, b + 2):
                f = (times[k] - times[a]) / (times[b + 1] - times[a])
                for dim in range(3):
                    if abs(vals[a][dim] + (vals[b + 1][dim] - vals[a][dim]) * f - vals[k][dim]) > tol:
                        ok = False
                        break
                if not ok:
                    break
            if not ok:
                break
            b += 1
        keep.append(b)
        a = b
    return keep


def write_entity(model, textures, anims):
    model.pack()
    with open(out('geo', 'entity', model.id + '.geo.json'), 'w') as f:
        json.dump(model.geo_json(), f, indent=1)
    for name, shader in textures:
        tex, glow = model.paint(shader)
        tex.save(out('textures', 'entity', name + '.png'))
        glow.save(out('textures', 'entity', name + '_glowmask.png'))
    names = [b.name for b in model.bones]
    data = {'format_version': '1.8.0', 'animations': {}}
    for an, (fn, length, loop) in anims.items():
        data['animations'][an] = bake_anim(fn, length, loop, names)
    with open(out('animations', 'entity', model.id + '.animation.json'), 'w') as f:
        json.dump(data, f, indent=1)
    ncubes = len(model.cubes())
    print(f'{model.id}: {ncubes} cubes, {len(model.bones)} bones, uv used {model.tw}x{model.uv_height} of {model.tw}x{model.th}, '
          f'anims {list(anims)}')
    return model


# ====================================================================== palette
DARK, MID, LIGHT, ACCENT = hexc('#0B0B12'), hexc('#2A2140'), hexc('#D9D4F0'), hexc('#5E3FA8')
INK = [hexc('#050509'), hexc('#0B0B12'), hexc('#141224'), hexc('#1E1932'), hexc('#2A2140')]
INK_RIM = hexc('#5E3FA8')
INK_HI = hexc('#8C72D8')
SNOW = [hexc('#7E73B0'), hexc('#A59BCD'), hexc('#C6BFE3'), hexc('#D9D4F0'), hexc('#EEEBFA'), hexc('#FBFAFF')]
BONE = [hexc('#8F86A8'), hexc('#BDB5D2'), hexc('#E3DEF0'), hexc('#F7F5FC')]
EYE_W = hexc('#F2EEFF')
EYE_V = hexc('#B49BFF')
GLOW_V = hexc('#8F6BFF')
GLOW_L = hexc('#E6DEFF')
CLEAR = (0, 0, 0, 0)


# ====================================================================== Divine Dogs
def build_dog(mid, k=1.0, totality=False):
    """Long-legged shadow wolf. k scales every measurement (Totality is k=1.6 with a heavier build).

    40 cubes for the dogs (small-shikigami budget): the silhouette comes from angled cubes rather than many boxes:
    a muzzle pitched down with its nose and fangs, a brow ridge, cheek tufts flaring back, a ruff with a pointed bib
    and side tufts swept back, a deep keeled chest over a tucked waist, forelegs with a wrist and a forward paw, hind
    legs in a dog's zigzag (thigh forward, hock back, pastern forward) and a brush tail. Totality (large budget, 120)
    adds a spined crest, collar, shoulder spikes, longer fangs and claws."""
    def q(v):
        return round(v * k * 2) / 2  # half-pixel grid for positions
    def n(v, lo=1):
        return max(lo, int(round(v * k)))  # whole-pixel sizes keep box UV at 16 texels per block
    # Totality at 1.6x cannot fit 16 texels/block into 128x128, so it uses the boss-size 256x128 sheet
    m = Model(mid, 256 if totality else 128, 128)
    hv = 1 if totality else 0  # extra bulk
    left = {}

    def sbox(sd, key, bone, origin, size, mat, **kw):
        # Totality: the right side reuses the left's texels, mirrored (GeckoLib cube mirror), so limbs and tufts are
        # symmetric; the body coat still splits down the spine.
        if totality and sd < 0 and key in left:
            return m.box(bone, origin, size, mat, share=left[key], mirror=True, **kw)
        c = m.box(bone, origin, size, mat, **kw)
        if sd > 0:
            left[key] = c
        return c

    # ---- body: deep keeled chest, tucked waist, hips; a crest of fur along the spine
    m.bone('body', 'root', (0, q(19), q(2)))
    m.box('body', (-q(5.5) - hv, q(12), q(-12)), (n(11) + 2 * hv, n(12) + hv, n(12)), 'fur')          # chest
    m.box('body', (-q(4), q(15.5), q(0)), (n(8), n(8), n(9)), 'fur')                                 # waist
    m.box('body', (-q(5) - hv, q(15), q(8)), (n(10) + 2 * hv, n(9) + hv, n(8)), 'fur')               # hips
    if not totality:
        m.box('body', (-q(1), q(23.5), q(-3)), (n(2), n(2), n(17)), 'tuft')                          # spine crest

    # ---- mane: ruff, withers hump, pointed bib, side tufts swept back and flaring
    m.bone('mane', 'body', (0, q(22), q(-8)))
    m.box('mane', (-q(7.5) - hv, q(13), q(-14)), (n(15) + 2 * hv, n(13) + hv, n(9)), 'mane')         # ruff
    m.box('mane', (-q(5.5) - hv, q(25), q(-12)), (n(11) + 2 * hv, n(3) + hv, n(9)), 'mane')          # withers hump
    for s in (1, -1):
        x0 = q(0.5) if s > 0 else -q(0.5) - n(3)
        sbox(s, 'bib', 'mane', (x0, q(6.5), q(-14.5)), (n(3), n(8), n(4)), 'fringe',
             rot=(-8, 0, s * 16), pivot=(s * q(2.5), q(14), q(-12.5)))                                 # bib point
        x1 = q(7) if s > 0 else -q(7) - n(2)
        for key, z0, h in (('stuft1', -13, 8), ('stuft2', -9, 7)):                                    # ruff spikes
            sbox(s, key, 'mane', (x1 + s * hv, q(19 - h), q(z0)), (n(2), n(h), n(3)), 'fringe',
                 rot=(28, 0, -s * 14), pivot=(s * q(8), q(19), q(z0 + 1.5)))

    # ---- neck and head: skull, brow ridge, muzzle pitched down with nose and fangs, cheek tufts
    m.bone('neck', 'body', (0, q(24), q(-11)))
    m.box('neck', (-q(3.5), q(22), q(-19)), (n(7), n(11), n(8)), 'fur')

    m.bone('head', 'neck', (0, q(31), q(-18)))
    m.box('head', (-q(4.5), q(29), q(-23)), (n(9), n(7), n(8)), 'skull')
    m.box('head', (-q(4), q(35), q(-24)), (n(8), n(2), n(3)), 'brow')
    mz = dict(rot=(7, 0, 0), pivot=(0, q(31), q(-23)))
    m.box('head', (-q(2.5), q(29.5), q(-31)), (n(5), n(4), n(8)), 'muzzle', **mz)
    m.box('head', (-q(1.5), q(32.5), q(-32)), (n(3), n(2), n(2)), 'nose', **mz)
    for s in (1, -1):
        sbox(s, 'fang', 'head', (s * q(1.5) - n(1) / 2, q(28), q(-30)), (n(1), n(2), n(1)), 'tooth', **mz)
        x0 = q(3.5) if s > 0 else -q(3.5) - n(2)
        sbox(s, 'cheek', 'head', (x0, q(27), q(-21)), (n(2), n(3), n(7)), 'cheek',
             rot=(-14, -s * 30, 0), pivot=(s * q(4.5), q(28.5), q(-21)))                              # cheek tuft
    m.bone('jaw', 'head', (0, q(29), q(-23)))
    m.box('jaw', (-q(2), q(27), q(-29.5)), (n(4), n(2), n(7)), 'jaw', rot=(6, 0, 0), pivot=(0, q(29), q(-23)))
    for s, nm in ((1, 'ear_l'), (-1, 'ear_r')):
        m.bone(nm, 'head', (s * q(2.75), q(36), q(-18)), rot=(-6, 0, s * 10))
        sbox(s, 'ear', nm, (s * q(2.75) - n(3) / 2, q(35.5), q(-19.5)), (n(3), n(7), n(2)), 'ear',
             rot=(-8, 0, 0), pivot=(s * q(2.75), q(36), q(-18.5)))

    # ---- legs: upper bone at shoulder/hip, lower bone at elbow/stifle
    for s, side in ((1, 'l'), (-1, 'r')):
        fl, fll = 'leg_f' + side, 'leg_f' + side + '_lower'
        cx = s * q(4)
        m.bone(fl, 'body', (cx, q(21), q(-7)))
        sbox(s, 'leg1', fl, (cx - (n(4) + hv) / 2, q(10.5), q(-9.5)), (n(4) + hv, n(12), n(5) + hv), 'leg')
        m.bone(fll, fl, (cx, q(11), q(-7)))
        sbox(s, 'leg2', fll, (cx - (n(3) + hv) / 2, q(2.5), q(-8.5)), (n(3) + hv, n(9), n(3) + hv), 'shin')
        sbox(s, 'leg3', fll, (cx - (n(4) + hv) / 2, 0, q(-11)), (n(4) + hv, n(3), n(6)), 'paw')
        bl, bll = 'leg_b' + side, 'leg_b' + side + '_lower'
        m.bone(bl, 'body', (cx, q(21), q(11)))
        sbox(s, 'leg4', bl, (cx - (n(5) + hv) / 2, q(10.5), q(8)), (n(5) + hv, n(13), n(7)), 'thigh',
             rot=(-10, 0, 0), pivot=(cx, q(21), q(11)))
        m.bone(bll, bl, (cx, q(12), q(12)))
        sbox(s, 'leg5', bll, (cx - (n(3) + hv) / 2, q(5), q(12)), (n(3) + hv, n(8), n(3) + hv), 'shin',
             rot=(22, 0, 0), pivot=(cx, q(12.5), q(13.5)))
        sbox(s, 'leg6', bll, (cx - (n(3) + hv) / 2, q(1.5), q(12.5)), (n(3) + hv, n(5), n(3)), 'shin',
             rot=(-6, 0, 0), pivot=(cx, q(6.5), q(14)))
        sbox(s, 'leg7', bll, (cx - (n(4) + hv) / 2, 0, q(10)), (n(4) + hv, n(2), n(5)), 'paw')

    # ---- tail: a slim base and a full brush
    m.bone('tail', 'body', (0, q(23), q(16)), rot=(22, 0, 0))
    m.box('tail', (-q(1.5), q(21.5), q(15)), (n(3), n(3), n(8)), 'tail')
    m.bone('tail_tip', 'tail', (0, q(23), q(22.5)), rot=(-30, 0, 0))
    tb = 4.5 if totality else 4
    m.box('tail_tip', (-q(tb / 2) - hv / 2, q(23 - tb / 2), q(22)), (n(tb) + hv, n(tb) + hv, n(9)), 'tail')

    if totality:
        # crest of ink spines down the neck and back, a heavy back collar, spikes at the shoulders, long fangs, claws
        for x, z, h in ((-4, -10, 4), (0, -8, 5), (4, -10, 4)):                                           # crown
            m.box('mane', (q(x) - n(2.5) / 2, q(28), q(z)), (n(2.5), n(h), n(3)), 'spike', rot=(-18, 0, -x * 3), pivot=(q(x), q(28), q(z + 1.5)))
        for z, h in ((-1, 3), (4, 3.5), (9, 3), (13, 2.5)):                                               # spine
            m.box('body', (-q(1), q(25), q(z)), (n(2), n(h), n(2.5)), 'spike', rot=(-24, 0, 0), pivot=(0, q(25), q(z + 1.25)))
        m.box('mane', (-q(9) - hv, q(12), q(-7)), (n(18) + 2 * hv, n(12), n(5)), 'mane')               # back collar
        for s, xs in ((1, 1), (-1, -1)):                                                                  # mane spikes
            for k2, (yy, zz, ang) in enumerate(((26, -6, 30), (22, -5, 48), (17, -6, 62))):
                x0 = q(7.5) if s > 0 else -q(7.5) - n(2.5)
                sbox(s, 'mspike%d' % k2, 'mane', (x0 + s * hv, q(yy), q(zz)), (n(2.5), n(5), n(2.5)), 'spike',
                     rot=(-28, 0, -s * ang), pivot=(s * q(8.5), q(yy), q(zz + 1.25)))
        for s in (1, -1):
            x0 = q(8.5) if s > 0 else -q(8.5) - n(3)
            sbox(s, 'sspike', 'mane', (x0 + s * hv, q(20), q(-6)), (n(3), n(5), n(3)), 'spike', rot=(-20, 0, -s * 20), pivot=(s * q(10), q(20), q(-4.5)))
            sbox(s, 'fang2', 'head', (s * q(2) - n(1) / 2, q(26.5), q(-29)), (n(1), n(3), n(1)), 'tooth', **mz)
            for leg, zf in (('leg_f' + ('l' if s > 0 else 'r') + '_lower', -11), ('leg_b' + ('l' if s > 0 else 'r') + '_lower', 10)):
                cx = s * q(4)
                for dx in (-1, 1):
                    sbox(s, 'claw%d%d' % (zf, dx), leg, (cx + dx * q(1.1) - n(1) / 2, 0, q(zf) - n(1)), (n(1), n(1), n(1.5)), 'claw')
    return m


def fur_value(c, k=1.0, seed=11, along=2, amp=0.13):
    """Shared block-shading for fur: top faces lit, sides graded top->bottom per cube, soft brush strokes."""
    f = c.face
    base = {'top': 0.78, 'bottom': 0.12, 'front': 0.5, 'back': 0.46, 'left': 0.54, 'right': 0.54}[f]
    if c.side:
        base += (c.v() - 0.5) * 0.28
    st = strokes((c.x / k, c.y / k, c.z / k), along, seed, 1.3)
    return base + (st - 0.5) * amp * 2


def dog_shader(white, totality=False, k=1.0):
    """Ink-and-snow fur. white=True: snow body with ink markings; False: ink body with pale markings.
    Totality: the coat splits down the spine, creature's right side snow and left side ink."""
    def coat_white(c):
        if totality:
            if abs(c.x) < 0.01:
                return c.face == 'right'
            return c.x < 0
        return white

    def marking(c):
        x, y, z = c.x / k, c.y / k, c.z / k
        mat, f = c.mat, c.face
        ax = abs(x)
        if mat == 'brow' and f in ('front', 'top') and abs(ax - (37.2 - y) * 1.6) < 1.1 and ax < 3.2:
            return True                                                                   # brow chevron
        if mat == 'skull':
            if f == 'top' and ax < 1.0 and z < -17.5:                                     # crown stroke
                return True
            if f in ('left', 'right') and z < -20 and 30 < y < 35 and abs((y - 30.5) - (z + 23.5) * 1.6) < 1.0:
                return True                                                               # tear stripe
        if mat == 'muzzle' and f == 'top' and ax < 1.0:
            return True
        if mat == 'paw' or (mat == 'ear' and y > 39.5 - (0.6 if f == 'front' else 0)):
            return True
        if mat == 'shin' and y < 4.5 + 2.0 * vnoise(x * .9, 0, z * .9, 9):
            return True
        if mat == 'tail' and z > 28.5 + 1.5 * vnoise(x, y, 0, 4):
            return True
        if mat == 'mane' and f == 'front' and y < 27:                                      # collar crescent
            d = math.hypot(x, (y - 26.5) * 1.15)
            if 5.0 < d < 6.8:
                return True
        if mat == 'thigh' and f in ('left', 'right'):                                       # hip crescent
            d = math.hypot(z - 12.5, y - 17.5)
            if 3.2 < d < 4.5 and z < 13.5:
                return True
        if mat == 'leg' and f in ('left', 'right') and 18 < y < 20.5 and abs(z + 7 - (y - 19) * 0.8) < 1.2:
            return True                                                                   # shoulder slash
        return False

    def shade(c):
        mat, f = c.mat, c.face
        wc = coat_white(c)
        if mat == 'nose':
            return (INK[1] if not (f == 'top' and c.i == 1) else INK[4]), None
        if mat == 'spike':  # Totality's ink crest: dark spines with a violet edge that glows faintly
            if f == 'top' or c.j == 0:
                return INK_HI, (180, 150, 255, 150)
            return ramp(INK, 0.35 + 0.4 * c.v(), c.i, c.j), None
        if mat == 'tooth':
            return (BONE[2] if f != 'bottom' else BONE[1]), None
        if mat == 'claw':
            return (BONE[1] if f in ('top', 'front') else BONE[0]), None
        if mat == 'jaw' and f == 'top':
            return hexc('#3A1830'), None
        if mat == 'skull':
            x, y = c.x / k, c.y / k
            ax = abs(x)
            if f == 'front' and 33.3 < y < 35.0 and 1.4 < ax < 4.1 and (y - 33.3) < (ax - 1.4) * 0.8 + 0.9:
                core = 2.3 < ax < 3.6 and y < 34.4
                return (EYE_W if core else EYE_V), (GLOW_L if core else GLOW_V)
            if f in ('left', 'right') and 33.3 < y < 34.6 and c.z / k < -22.0:
                return EYE_V, GLOW_V
        if mat == 'ear' and f == 'front' and not c.rim():
            return (hexc('#4A3584') if not wc else hexc('#9A86D6')), None                     # inner ear
        along = 1 if mat in ('leg', 'shin', 'ear', 'fringe', 'spike', 'thigh') else 2
        v = fur_value(c, k, 11, along)
        # cel edges: every cube reads as a crisp shape up close (darker side edges and underside line, lit top edge)
        if c.side:
            if c.j >= c.fh - 1:
                v -= 0.16
            elif c.i == 0 or c.i == c.fw - 1:
                v -= 0.08
            elif c.j == 0 and f != 'bottom':
                v += 0.07
        if mat in ('mane', 'fringe', 'spike', 'cheek'):
            v += 0.05 + (vnoise(c.x / k * 0.8, c.y / k * 0.45, c.z / k * 0.8, 21) - 0.5) * 0.3
        mk = marking(c)
        tip = mat in ('fringe', 'cheek', 'tuft') and c.side and c.j >= c.fh - 1
        if wc:
            v += -0.04 if mat in ('fringe', 'cheek', 'tuft') else 0.1      # snow coat: brighter body, tufts blend in
            if tip and not mk:
                return SNOW[1], None
            if mk:
                return ramp(INK[1:], 0.25 + (v - 0.5) * 0.6, c.i, c.j, 0.4), None
            return ramp(SNOW, v, c.i, c.j, 0.45), None
        if mk:
            g = (220, 210, 255, 110) if mat not in ('fringe', 'cheek', 'shin', 'paw') else None
            return ramp(SNOW[2:], 0.45 + (v - 0.5) * 0.7, c.i, c.j, 0.4), g
        col = ramp(INK, v, c.i, c.j, 0.45)
        if tip:
            col = INK_RIM if (c.i + int(c.y)) % 2 else INK[4]
        elif c.top_edge() and f != 'top' and v > 0.55 and mat not in ('paw', 'nose'):
            col = INK_RIM if (c.i % 3) else INK[4]
        return col, None
    return shade


LEGS4 = ('leg_fl', 'leg_fr', 'leg_bl', 'leg_br')


def dog_anims(k=1.0, heavy=False):
    ts = 1.18 if heavy else 1.0       # Totality moves heavier and a touch slower
    depth = -44 * k                    # summon start / dispel end: fully under the floor
    A = {}

    def breathe(p, t, amp=1.0):
        p.scl('body', 1, 1 + 0.012 * amp * S(t, 3.0 * ts), 1)
        p.rot('mane', -1.2 * amp * S(t, 3.0 * ts, 0.1))

    def idle(t):
        p = Pose()
        L = 3.0 * ts
        breathe(p, t)
        p.pos('body', 0, 0.25 * k * S(t, L), 0)
        p.rot('neck', -2 + 2.0 * S(t, L, 0.15), 6 * S(t, L * 2, 0.0) * 0.6)
        p.rot('head', 2 * S(t, L, 0.3), 5 * S(t, L, 0.05), 2 * S(t, L, 0.3))
        tw = math.exp(-((t - 1.9 * ts) / 0.07) ** 2)   # one ear twitch per loop
        p.rot('ear_l', -14 * tw, 0, 6 * tw)
        p.rot('ear_r', -3 * S(t, L, 0.4))
        p.rot('jaw', 2.5 + 2.5 * S(t, L, 0.2))           # slow panting
        p.rot('tail', 4 * S(t, L, 0.2), 9 * S(t, L / 2))
        p.rot('tail_tip', 0, 10 * S(t, L / 2, -0.12))
        for lg in LEGS4:
            p.rot(lg, 0.8 * S(t, L, 0.25))
            p.rot(lg + '_lower', -0.8 * S(t, L, 0.25))
        return p
    A['idle'] = (idle, round(3.0 * ts, 2), True)

    def gait(t, L, swing, lift, bob, phases, spine=0.0, head_bob=2.0):
        p = Pose()
        for lg, ph in phases.items():
            a = S(t, L, ph)                         # +1 = leg fully back
            up = max(0.0, -C(t, L, ph))             # lifting while it swings forward
            p.rot(lg, swing * a)
            front = 'f' in lg[4]
            p.rot(lg + '_lower', (1 if front else -1) * lift * up)
        p.pos('body', 0, bob * k * (abs(C(t, L, 0.25)) - 0.5), 0)
        p.rot('body', spine * S(t, L, 0.0), 0, 1.2 * S(t, L, 0))
        p.rot('neck', head_bob * S(t, L / 2, 0.1))
        p.rot('head', -head_bob * 0.6 * S(t, L / 2, 0.15))
        p.rot('mane', 2.5 * S(t, L / 2, 0.3))
        p.rot('tail', 6 * S(t, L / 2, 0.4), 10 * S(t, L, 0.3))
        p.rot('tail_tip', 4 * S(t, L / 2, 0.5), 12 * S(t, L, 0.2))
        return p

    LW = round(1.0 * ts, 2)
    A['walk'] = (lambda t: gait(t, LW, 24, 34, 1.2, {'leg_fl': 0.0, 'leg_br': 0.04, 'leg_fr': 0.5, 'leg_bl': 0.54},
                               spine=0.0, head_bob=2.5).rot('ear_l', -6).rot('ear_r', -6), LW, True)

    LR = round(0.5 * ts, 2)

    def run(t):
        # rotary gallop: front pair and hind pair almost together, spine flexes with them
        p = gait(t, LR, 42, 60, 3.2, {'leg_fl': 0.0, 'leg_fr': 0.07, 'leg_bl': 0.5, 'leg_br': 0.57}, spine=7.0, head_bob=4.0)
        p.rot('ear_l', -22, 0, -6).rot('ear_r', -22, 0, 6)
        p.rot('neck', 10)
        p.rot('head', -8)
        p.rot('tail', -18)
        p.pos('root', 0, 1.2 * k * max(0.0, S(t, LR, 0.15)), 0)
        p.rot('jaw', 8)
        return p
    A['run'] = (run, LR, True)

    def bite(t):
        p = Pose()
        t = t / ts
        # antic 0-0.18 rear back, lunge to contact 0.30, snap, shake, settle by 0.85
        lunge = track(t, [(0, 0), (0.18, -0.35, 'io'), (0.30, 1.0, 'out'), (0.42, 0.85, 'io'), (0.85, 0, 'io')])
        p.pos('body', 0, -0.5 * k * max(0, -lunge * 3) + 0.8 * k * max(0.0, lunge), -6 * k * lunge)
        p.rot('body', 4 * lunge)
        p.rot('neck', track(t, [(0, 0), (0.18, -16, 'io'), (0.30, 14, 'out'), (0.45, 10), (0.85, 0, 'io')]))
        p.rot('head', track(t, [(0, 0), (0.18, -10, 'io'), (0.30, 6, 'out'), (0.85, 0, 'io')]),
              0, 9 * decay(t, 0.32, 9) * S(t, 0.1))
        p.rot('jaw', track(t, [(0, 0), (0.16, 18, 'out'), (0.27, 34, 'io'), (0.31, -2, 'in'), (0.5, 0), (0.85, 0)]))
        p.rot('ear_l', track(t, [(0, 0), (0.2, -28, 'io'), (0.6, -20), (0.85, 0, 'io')]))
        p.rot('ear_r', track(t, [(0, 0), (0.2, -28, 'io'), (0.6, -20), (0.85, 0, 'io')]))
        p.rot('mane', track(t, [(0, 0), (0.2, -6), (0.33, 8, 'out'), (0.55, -3), (0.85, 0)]))
        for lg, sg in (('leg_fl', 1), ('leg_fr', 1), ('leg_bl', -1), ('leg_br', -1)):
            p.rot(lg, -18 * max(0.0, lunge) * (1 if sg > 0 else -0.6) + 6 * min(0.0, lunge))
        p.rot('tail', track(t, [(0, 0), (0.2, 14), (0.35, -10, 'out'), (0.85, 0)]))
        return p
    A['bite'] = (bite, round(0.9 * ts, 2), False)

    def summon(t):
        p = Pose()
        t = t / ts
        rise = track(t, [(0, 0), (0.75, 1.0, 'out')])
        p.pos('root', 0, depth * (1 - rise), 0)
        land = track(t, [(0, 0), (0.62, 0), (0.78, 1, 'io'), (0.92, 0, 'io')])  # squash as the paws settle
        p.pos('body', 0, -1.6 * k * land, 0)
        # head first out of the shadow: pitched up while rising
        p.rot('body', track(t, [(0, -14), (0.55, -10), (0.8, 2, 'io'), (1.0, 0, 'io')]))
        p.rot('neck', track(t, [(0, -26), (0.6, -18), (0.85, 4, 'io'), (1.05, 0, 'io')]))
        for lg in ('leg_fl', 'leg_fr'):
            p.rot(lg, track(t, [(0, -40), (0.6, -25), (0.8, 0, 'out')]))
            p.rot(lg + '_lower', track(t, [(0, 60), (0.6, 40), (0.8, 0, 'out')]))
        for lg in ('leg_bl', 'leg_br'):
            p.rot(lg, track(t, [(0, 30), (0.65, 20), (0.82, 0, 'out')]))
        # shake-off from the head back to the tail
        sh = lambda d, a: a * math.sin(2 * math.pi * 6.5 * (t - 1.0 - d)) * (decay(t, 1.0 + d, 4.5) if t > 1.0 + d else 0)
        p.rot('neck', 0, sh(0, 26), sh(0, 12))
        p.rot('head', 0, sh(0.03, 22), sh(0.03, 16))
        p.rot('body', 0, 0, sh(0.07, 6))
        p.rot('mane', 0, sh(0.09, 10), sh(0.09, 14))
        p.rot('tail', 0, sh(0.14, 24))
        p.rot('tail_tip', 0, sh(0.18, 28))
        p.rot('ear_l', -20 * land, 0, sh(0.05, 28))
        p.rot('ear_r', -20 * land, 0, sh(0.05, -28))
        p.rot('jaw', track(t, [(0, 0), (0.9, 0), (1.15, 10, 'io'), (1.6, 0, 'io')]))
        return p
    A['summon'] = (summon, round(1.85 * ts, 2), False)

    def dispel(t):
        p = Pose()
        t = t / ts
        crouch = track(t, [(0, 0), (0.25, 1, 'io')])
        sink = track(t, [(0, 0), (0.2, 0), (1.05, 1, 'in2')])
        p.pos('root', 0, depth * sink, 0)
        p.pos('body', 0, -2.5 * k * crouch, 0)
        p.rot('neck', 18 * crouch + 8 * sink)
        p.rot('head', 8 * crouch)
        p.rot('ear_l', -34 * crouch, 0, -8 * crouch).rot('ear_r', -34 * crouch, 0, 8 * crouch)
        p.rot('tail', -30 * crouch)
        p.rot('mane', 6 * sink)
        for lg in ('leg_fl', 'leg_fr'):
            p.rot(lg, -14 * crouch).rot(lg + '_lower', 22 * crouch)
        for lg in ('leg_bl', 'leg_br'):
            p.rot(lg, 16 * crouch).rot(lg + '_lower', -20 * crouch)
        return p
    A['dispel'] = (dispel, round(1.1 * ts, 2), False)
    return A



# ====================================================================== Nue
def build_nue():
    """Big masked owl-like bird. Rest pose: wings spread level, body upright, talons at y = 0."""
    m = Model('nue', 128, 128)
    m.bone('body', 'root', (0, 20, 0))
    m.box('body', (-7, 12, -8), (14, 16, 16), 'feather')                 # torso
    m.box('body', (-5.5, 10, -6), (11, 3, 11), 'down')                   # belly
    m.box('body', (-6, 14, -9), (12, 12, 1), 'breast')                   # breast shield
    m.box('body', (-3, 27, -6), (6, 3, 10), 'feather')                   # neck ruff
    m.bone('tail', 'body', (0, 14, 7), rot=(-22, 0, 0))
    m.box('tail', (-6, 13, 7), (12, 2, 10), 'tail')
    m.box('tail', (-4, 13.5, 16), (8, 1, 6), 'tailtip')
    m.box('tail', (-1.5, 13.5, 21), (3, 1, 4), 'tailtip')
    m.bone('head', 'body', (0, 28, -2))
    m.box('head', (-6, 27, -9), (12, 11, 11), 'feather')
    m.box('head', (-7, 26, -10.5), (14, 12, 2), 'mask')                  # face plate
    m.box('head', (-1, 28, -12.5), (2, 4, 2), 'beak')
    m.box('head', (-1, 27, -12), (2, 1, 1), 'beak')
    for sd, nm in ((1, 'horn_l'), (-1, 'horn_r')):
        m.bone(nm, 'head', (sd * 4.5, 37, -4), rot=(-15, 0, sd * 22))
        m.box(nm, (sd * 4.5 - 1.5, 37, -5.5), (3, 5, 3), 'feather')
        m.box(nm, (sd * 4.5 - 1, 42, -5), (2, 3, 2), 'horntip')
    for sd, sfx in ((1, 'l'), (-1, 'r')):
        w, wt = 'wing_' + sfx, 'wing_' + sfx + '_tip'
        def X(x0, wdt):  # mirror an x-range for the right side
            return x0 if sd > 0 else -(x0 + wdt)
        m.bone(w, 'body', (sd * 7, 25, -2))
        m.box(w, (X(6, 15), 23, -6), (15, 3, 12), 'wing')                 # arm
        m.box(w, (X(7, 13), 25.5, -6), (13, 1, 5), 'covert')             # coverts
        m.box(w, (X(8, 13), 23.5, 5), (13, 1, 6), 'secondary')           # trailing secondaries
        m.bone(wt, w, (sd * 21, 24.5, -2))
        m.box(wt, (X(21, 12), 23.5, -6), (12, 2, 10), 'wing')            # hand
        for k0, (x0, z0, L) in enumerate(((33, -5.5, 10), (32, -2.5, 11), (30, 0.5, 11), (27, 3.5, 10), (23, 5, 8))):
            m.box(wt, (X(x0, L), 24, z0), (L, 1, 3), 'primary')
        lg, ft = 'leg_' + sfx, 'foot_' + sfx
        m.bone(lg, 'body', (sd * 3.5, 12, 0))
        m.box(lg, (X(1.5, 4), 6, -2), (4, 6, 4), 'down')
        m.box(lg, (X(2, 3), 2, -1.5), (3, 5, 3), 'shank')
        m.bone(ft, lg, (sd * 3.5, 2, 0))
        for dx in (-1.5, 0, 1.5):
            m.box(ft, (sd * 3.5 + dx - 0.5, 0, -4.5 if dx == 0 else -3.5), (1, 2, 4.5 if dx == 0 else 3.5), 'toe')
        m.box(ft, (sd * 3.5 - 0.5, 0, 0.5), (1, 2, 2.5), 'toe')
    return m


def nue_shader():
    FEATH = INK
    def shade(c):
        mat, f, x, y, z = c.mat, c.face, c.x, c.y, c.z
        ax = abs(x)
        if mat == 'mask':
            # plate outline: cut lower corners diagonally and a notch at the crown so it reads as a mask
            if (y < 31 and ax > 7 - (31 - y) * 0.9) or (y > 37 and ax < 1.2):
                return CLEAR, None
            if f == 'front':
                # eye holes: angular slits that glow; lightning lines run down the plate
                ey = 33.5 <= y <= 35.5 and 1.5 < ax < 5.5 and (y - 33.5) <= (ax - 1.5) * 0.7 + 0.6
                if ey:
                    core = 2.6 < ax < 4.6 and y < 35
                    return (EYE_W if core else EYE_V), (GLOW_L if core else GLOW_V)
                bolt_x = 3.2 + (0.9 if int(y) % 4 < 2 else -0.9)
                if y < 33 and abs(ax - bolt_x) < 0.55:
                    return ACCENT, (150, 110, 255, 200)
                if y > 36.5 and ax < 4 - (y - 36.5) * 1.2:
                    return INK[2], None                                     # brow notch
                if c.rim() or (y < 31.6 and ax > 6.2 - (31 - y) * 0.9):
                    return BONE[1], None
                if ax < 0.6 and y > 32:
                    return BONE[1], None                                    # centre ridge
                v = 0.62 + 0.18 * (y - 26) / 12 + (vnoise(x * .5, y * .5, 0, 31) - .5) * .25
                return ramp(BONE, v, c.i, c.j, 0.4), None
            if f == 'back':
                return INK[1], None
            return BONE[1] if f != 'top' else BONE[2], None
        if mat == 'beak':
            return ramp(BONE[:3], 0.3 + 0.3 * (y - 27) / 5 + (0.2 if f == 'top' else 0), c.i, c.j), None
        if mat == 'toe':
            if (z < -3.5 and c.cube.size[2] > 3) or (z > 2.5):
                return (BONE[2] if f in ('top', 'front') else BONE[1]), None          # talon
            return INK[3] if f == 'top' else INK[2], None
        if mat == 'shank':
            return ramp(INK, 0.4 + (0.3 if f == 'top' else 0) + (0.15 if (c.j % 2 == 0) else 0), c.i, c.j), None
        if mat == 'horntip':
            return INK_HI if f == 'top' or c.j == 0 else INK_RIM, (170, 140, 255, 140)
        if mat in ('primary', 'secondary', 'tailtip'):
            # long flight feathers: dark vane, pale-violet shaft, edge band near the tip
            L = c.cube.size[0] if mat != 'tailtip' else c.cube.size[2]
            u = ((ax - c.cube.origin[0] if x > 0 else -(c.cube.origin[0] + c.cube.size[0]) - x) / L) if mat != 'tailtip' else (z - c.cube.origin[2]) / L
            if mat == 'secondary':
                u = (z - 5) / 6
            if f in ('top', 'bottom'):
                if (mat != 'secondary' and c.j == c.fh // 2 and u < 0.85) or (mat == 'secondary' and c.i % 3 == 1 and u < .8):
                    return ramp(INK, 0.95 if f == 'top' else 0.6, c.i, c.j), None
                if 0.78 < u < 0.9:
                    return (ACCENT if f == 'top' else INK[4]), ((120, 90, 230, 120) if f == 'top' else None)
                if u >= 0.9:
                    return LIGHT if f == 'top' else SNOW[1], ((200, 190, 255, 90) if f == 'top' else None)
                return ramp(INK, (0.45 if f == 'top' else 0.2) + 0.3 * u, c.i, c.j, 0.5), None
            return INK[4] if f != 'bottom' else INK[1], None
        if mat == 'covert':
            if f == 'top':
                sc = (c.i + (c.j % 2) * 2) % 4 == 0 or c.j == c.fh - 1
                return (INK_RIM if sc and c.j == c.fh - 1 else INK[4] if sc else ramp(INK, 0.55, c.i, c.j)), None
            return INK[3], None
        if mat == 'wing':
            if f == 'top':
                # scalloped feather rows along the wing
                row = int((z + 6) // 3)
                sc = ((ax + row * 1.5) % 3) < 1 and (z + 6) % 3 > 1.9
                band = abs(z - 2.0) < 0.6 if ax > 20 else False
                if band:
                    return ACCENT, (120, 90, 230, 110)
                return (INK[4] if sc else ramp(INK, 0.55 + (vnoise(x * .3, 0, z * .3, 5) - .5) * .3, c.i, c.j, .4)), None
            if f == 'bottom':
                return ramp(INK, 0.25, c.i, c.j), None
            return (INK_RIM if c.top_edge() else INK[2]), None
        if mat in ('down', 'breast'):
            # breast and leg down: pale-tipped scallop chevrons on ink
            if f in ('front', 'left', 'right', 'back') or mat == 'down':
                row, colx = int(y // 3), int(math.floor(x + 20))
                cx, cy = (colx + (row % 2) * 2) % 4, int(math.floor(y)) % 3
                chev = (cy == 2 and cx in (0, 3)) or (cy == 1 and cx in (1, 2))
                if mat == 'breast' and f == 'front':
                    if chev:
                        return (SNOW[1] if y > 21 else SNOW[0]), None
                    return ramp(INK, 0.35 + 0.25 * (y - 14) / 12, c.i, c.j, .4), None
                if chev and f != 'bottom':
                    return INK_RIM, None
            return ramp(INK, fur_value(c, 1, 41, 1, 0.1), c.i, c.j, .4), None
        if mat == 'tail':
            if f == 'top':
                if c.i % 3 == 1:
                    return INK[4], None
                return ramp(INK, 0.5 + 0.3 * (z - 7) / 10, c.i, c.j), None
            return INK[2], None
        # generic feather: ink with violet rim on top edges and soft scallops
        v = fur_value(c, 1.0, 13, 1, 0.1)
        col = ramp(INK, v, c.i, c.j, .45)
        if f in ('left', 'right', 'back') and (int(y) % 3 == 0) and ((c.i + int(y // 3)) % 3 == 0):
            col = INK[4]
        if c.top_edge() and f != 'top':
            col = INK_RIM if c.i % 2 else INK[4]
        return col, None
    return shade


def nue_anims():
    A = {}
    WINGS = (('wing_l', 'wing_l_tip', -1), ('wing_r', 'wing_r_tip', 1))  # sign: rz that raises that wing

    def beat(p, t, L, amp, bias=0.0, tip_lag=0.12, tip_amp=0.6):
        for w, wt, sg in WINGS:
            a = S(t, L)                     # +1 = top of the stroke
            p.rot(w, 0, 0, sg * (amp * a + bias))
            p.rot(wt, 0, 0, sg * amp * tip_amp * S(t, L, -tip_lag))
            p.rot(w, 0, sg * -6 * C(t, L), 0)  # sweep forward on the downstroke

    def idle(t):
        L = 0.9
        p = Pose()
        beat(p, t, L, 34, 8)
        p.pos('root', 0, -1.6 * S(t, L, 0.25), 0)    # lift on each downstroke
        p.rot('body', 4 + 2 * S(t, L, 0.3))
        p.rot('head', -4 - 2 * S(t, L, 0.35), 8 * S(t, 3 * L, 0.1))
        p.rot('tail', 6 * S(t, L, 0.4))
        for lg, ft in (('leg_l', 'foot_l'), ('leg_r', 'foot_r')):
            p.rot(lg, 18 + 4 * S(t, L, 0.45)).rot(ft, 30)
        p.rot('horn_l', 6 * S(t, L, 0.5)).rot('horn_r', 6 * S(t, L, 0.5))
        return p
    A['idle'] = (idle, 1.8, True)

    def fly(t):
        L = 0.8
        p = Pose()
        beat(p, t, L, 40, 4, 0.14, 0.7)
        p.rot('body', 62 + 3 * S(t, L, 0.3))
        p.rot('head', -52 - 2 * S(t, L, 0.3))
        p.pos('root', 0, 10 - 1.2 * S(t, L, 0.25), 0)
        p.rot('tail', 18 + 6 * S(t, L, 0.45))
        for lg, ft in (('leg_l', 'foot_l'), ('leg_r', 'foot_r')):
            p.rot(lg, 60).rot(ft, 55)
        p.rot('horn_l', -10 + 4 * S(t, L, .5)).rot('horn_r', -10 + 4 * S(t, L, .5))
        return p
    A['fly'] = (fly, 1.6, True)

    def carry(t):
        # strong fast beats, body upright, talons hanging down and clenched
        L = 0.5
        p = Pose()
        beat(p, t, L, 50, 10, 0.1, 0.75)
        p.rot('body', 10 + 4 * S(t, L, 0.3))
        p.rot('head', -8 - 3 * S(t, L, 0.3))
        p.pos('root', 0, -2.4 * S(t, L, 0.25), 0)
        p.rot('tail', -6 + 10 * S(t, L, 0.4))
        for lg, ft in (('leg_l', 'foot_l'), ('leg_r', 'foot_r')):
            p.rot(lg, -10 + 3 * S(t, L, 0.45)).rot(ft, -25 + 4 * S(t, L, 0.5))
        return p
    A['carry'] = (carry, 1.0, True)

    def fold(p, f):
        """Tuck both wings back along the body (f = 0 spread .. 1 tucked)."""
        for w, wt, sg in WINGS:
            # roll the chord vertical first (x is applied first in GeckoLib's ZYX order), then sweep back
            p.rot(w, -80 * f, sg * 80 * f, 0)
            p.rot(wt, 0, sg * 160 * f, 0)

    def dive(t):
        p = Pose()
        # antic: big upstroke, then tuck and drop head-first; held tucked at the end
        up = track(t, [(0, 0), (0.18, 1, 'out'), (0.32, 0, 'io')])
        f = track(t, [(0, 0), (0.18, 0), (0.42, 1, 'out')])
        for w, wt, sg in WINGS:
            p.rot(w, 0, 0, sg * 55 * up)
            p.rot(wt, 0, 0, sg * 25 * up)
        fold(p, f)
        p.rot('body', track(t, [(0, 4), (0.18, -10, 'out'), (0.5, 108, 'io'), (0.8, 102)]))
        p.rot('head', track(t, [(0, 0), (0.18, -8), (0.5, -28, 'io'), (0.8, -24)]))
        p.pos('root', 0, track(t, [(0, 0), (0.18, 4, 'out'), (0.8, -6, 'in2')]), 0)
        p.rot('tail', track(t, [(0, 0), (0.3, 20), (0.6, 10)]))
        for lg, ft in (('leg_l', 'foot_l'), ('leg_r', 'foot_r')):
            p.rot(lg, track(t, [(0, 15), (0.45, 75)])).rot(ft, track(t, [(0, 30), (0.45, 60)]))
        p.rot('horn_l', track(t, [(0, 0), (0.5, -30)])).rot('horn_r', track(t, [(0, 0), (0.5, -30)]))
        return p
    A['dive'] = (dive, 0.8, False)

    def summon(t):
        p = Pose()
        rise = track(t, [(0, 0), (0.7, 1, 'out')])
        p.pos('root', 0, -46 * (1 - rise), 0)
        f = track(t, [(0, 1), (0.55, 1), (0.95, -0.15, 'out'), (1.2, 0, 'io')])
        fold(p, max(f, 0))
        for w, wt, sg in WINGS:
            spread = max(0.0, -f) / 0.15
            p.rot(w, 0, 0, sg * 30 * spread)
        # first full beat, then shake the shadow off (head + horns + tail)
        b = track(t, [(0, 0), (0.95, 0), (1.15, 1, 'out'), (1.4, -0.6, 'io'), (1.65, 0, 'io')])
        for w, wt, sg in WINGS:
            p.rot(w, 0, 0, sg * 38 * b).rot(wt, 0, 0, sg * 18 * b)
        p.rot('body', track(t, [(0, -18), (0.6, -10), (1.0, 6, 'io'), (1.4, 0, 'io')]))
        sh = 1.0 if t > 1.25 else 0.0
        wob = math.sin(2 * math.pi * 7 * (t - 1.25)) * decay(t, 1.25, 5) * sh
        p.rot('head', track(t, [(0, -20), (0.7, -10), (1.1, 6, 'io'), (1.4, 0, 'io')]), 22 * wob, 12 * wob)
        p.rot('horn_l', 0, 0, 18 * wob).rot('horn_r', 0, 0, 18 * wob)
        p.rot('tail', 0, 14 * math.sin(2 * math.pi * 7 * (t - 1.32)) * decay(t, 1.32, 5) * (1 if t > 1.32 else 0))
        for lg, ft in (('leg_l', 'foot_l'), ('leg_r', 'foot_r')):
            p.rot(ft, track(t, [(0, 40), (0.9, 30), (1.3, 0, 'io')]))
        return p
    A['summon'] = (summon, 1.9, False)

    def dispel(t):
        p = Pose()
        f = track(t, [(0, 0), (0.35, 1, 'io')])
        fold(p, f)
        p.rot('body', track(t, [(0, 0), (0.35, -8, 'io')]))
        p.rot('head', track(t, [(0, 0), (0.35, 14, 'io')]))
        p.pos('root', 0, track(t, [(0, 0), (0.25, 2, 'out'), (1.15, -48, 'in2')]), 0)
        p.rot('horn_l', track(t, [(0, 0), (0.4, -28)])).rot('horn_r', track(t, [(0, 0), (0.4, -28)]))
        return p
    A['dispel'] = (dispel, 1.15, False)
    return A


# ====================================================================== Toad
TONGUE_SEGS = 8          # tongue_1..8, each stretches 2 px -> 16 px, so the full reach is 8 blocks
TONGUE_REACH = 16 * TONGUE_SEGS


def build_toad():
    """Squat shadow toad: broad flat head with a heavy jaw, humped back, bulging hind thighs."""
    m = Model('toad', 128, 128)
    m.bone('body', 'root', (0, 8, 3))
    m.box('body', (-11, 2, -8), (22, 12, 19), 'skin')                    # trunk
    m.box('body', (-9, 13, -6), (18, 4, 16), 'skin')                     # back
    m.box('body', (-6, 16.5, -3), (12, 2, 10), 'skin')                   # hump
    m.box('body', (-9, 3, 10), (18, 9, 5), 'skin')                       # rump
    m.box('body', (-10, 1, -6), (20, 2, 16), 'belly')                    # belly
    for x, z in ((-5, 0), (3, 3), (-1, 6), (5, -2), (-7, 5)):            # back warts
        m.box('body', (x, 18 if abs(x) < 6 and -3 <= z < 7 else 16.5, z), (2, 1, 2), 'wart')
    m.bone('head', 'body', (0, 10, -6))
    m.box('head', (-11.5, 8, -17), (23, 6, 11), 'skin')                  # broad flat head
    m.box('head', (-9.5, 8, -20), (19, 5, 3), 'skin')                    # snout
    m.box('head', (-8, 12.5, -15), (16, 2, 9), 'skin')                   # brow plate
    for sd in (1, -1):
        m.box('head', (sd * 7.5 - 2.5, 13, -15), (5, 4, 5), 'eye')        # eye bulges
        m.box('head', (sd * 7.5 - 3, 16.5, -14.5), (6, 1, 3), 'brow')
    m.box('head', (-3, 12.5, -20), (6, 1, 2), 'nostril')
    m.bone('jaw', 'head', (0, 8, -7))
    m.box('jaw', (-11, 4, -20.5), (22, 4, 14), 'jaw')                    # heavy jaw
    m.box('jaw', (-8, 2.5, -16), (16, 2, 9), 'belly')                    # throat sac
    m.bone('tongue', 'head', (0, 8, -15))
    first = None
    for k in range(1, TONGUE_SEGS + 1):
        m.bone('tongue_%d' % k, 'tongue', (0, 8, -15))
        c = m.box('tongue_%d' % k, (-2, 7, -17), (4, 2, 2), 'tongue', share=first)
        first = first or c
    m.bone('tongue_tip', 'tongue', (0, 8, -16))
    m.box('tongue_tip', (-3, 6.5, -19), (6, 3, 3), 'tonguetip')
    for sd, sfx in ((1, 'l'), (-1, 'r')):
        fl = 'leg_f' + sfx
        m.bone(fl, 'body', (sd * 9, 7, -6), rot=(0, 0, sd * -14))
        m.box(fl, (sd * 10 - 2, 1, -9), (4, 7, 4), 'skin')
        m.box(fl, (sd * 11 - 3.5, 0, -13), (7, 1, 6), 'hand')
        bl, ft = 'leg_b' + sfx, 'leg_b' + sfx + '_foot'
        m.bone(bl, 'body', (sd * 11, 9, 8))
        m.box(bl, (sd * 12.5 - 3.5, 2, 0), (7, 10, 13), 'thigh')
        m.bone(ft, bl, (sd * 13, 2, 2))
        m.box(ft, (sd * 14 - 2.5, 1, -4), (5, 2, 7), 'skin')
        m.box(ft, (sd * 14.5 - 4, 0, -9), (8, 1, 6), 'hand')
    return m


def toad_shader():
    def shade(c):
        mat, f, x, y, z = c.mat, c.face, c.x, c.y, c.z
        ax = abs(x)
        if mat == 'eye':
            # glowing slit pupil on a pale eyeball, facing forward and out
            if f in ('front', 'left', 'right', 'top'):
                cx = 7.5 if x > 0 else -7.5
                if f == 'top':
                    return ramp(INK, 0.6, c.i, c.j), None
                if 14 <= y < 16.5:
                    lx = (x - cx) if f == 'front' else (z + 12.5)
                    if abs(lx) < 0.6:
                        return INK[0], None
                    if abs(lx) < 2.2:
                        return (EYE_W if y >= 15 else EYE_V), (GLOW_L if y >= 15 else GLOW_V)
                return ramp(INK, 0.45, c.i, c.j), None
            return INK[2], None
        if mat == 'brow':
            return (INK_RIM if f == 'top' else INK[3]), None
        if mat == 'nostril':
            return (INK[0] if f == 'top' and c.i in (1, 4) else INK[3]), None
        if mat == 'tongue':
            v = 0.5 + (0.3 if f == 'top' else -0.1 if f == 'bottom' else 0)
            return ramp([hexc('#3B1438'), hexc('#5E2152'), hexc('#8A3A78'), hexc('#B060A0')], v, c.i, c.j), None
        if mat == 'tonguetip':
            v = 0.6 + (0.25 if f == 'top' else -0.2 if f == 'bottom' else 0)
            return ramp([hexc('#3B1438'), hexc('#5E2152'), hexc('#8A3A78'), hexc('#B060A0'), hexc('#D58CC4')], v, c.i, c.j), \
                ((200, 120, 220, 90) if f == 'top' else None)
        if mat == 'jaw' and f == 'top':
            if ax < 9.5 and z < -8.5:
                return (hexc('#5E2152') if c.rim() else hexc('#3B1438')), None   # mouth floor
        if mat == 'skin' and f == 'bottom' and c.cube.bone == 'head':
            if ax < 9.5 and z < -7.5:
                return hexc('#3B1438'), None                                  # mouth roof
        if mat == 'wart':
            return (SNOW[1] if f == 'top' else INK_RIM), ((200, 190, 255, 120) if f == 'top' else None)
        if mat == 'hand':
            # webbed fingers: pale tips
            if f == 'top' and c.j < 2 and c.i % 2 == 0:
                return SNOW[1], None
            return ramp(INK, 0.5 if f == 'top' else 0.25, c.i, c.j), None
        if mat == 'belly' or (mat == 'jaw' and f in ('bottom',)):
            v = 0.55 + (vnoise(x * .35, y * .35, z * .35, 51) - .5) * .4 + (-.25 if f == 'bottom' else 0)
            return ramp(SNOW[:4], v, c.i, c.j, .5), None
        # warty ink skin with pale brushed ring markings across the back
        v = fur_value(c, 1.0, 61, 2, 0.1)
        wart = hash3(int(math.floor(x * 1.0)), int(math.floor(y)), int(math.floor(z)), 77) > 0.9
        ring = False
        if mat in ('skin', 'thigh') and f in ('top', 'left', 'right') and c.cube.bone in ('body', 'leg_bl', 'leg_br'):
            for z0 in (-1.0, 7.0):
                if abs(z - z0 - 1.2 * math.sin(x * 0.45)) < 0.6 and (f != 'left' and f != 'right' or y > 8):
                    ring = True
        if mat == 'thigh' and f in ('left', 'right'):
            d = math.hypot(z - 8, y - 7)
            ring = ring or (2.5 < d < 3.6 and y > 6)
        if mat == 'skin' and c.cube.bone == 'head' and f == 'top' and c.cube.size[1] == 2 and abs(ax - 3.5 + (z + 11) * 0.3) < 0.6:
            ring = True
        if mat == 'jaw' and f in ('front', 'left', 'right') and c.j == 0:
            return INK_RIM, None                                            # lip line
        if ring:
            return ramp(SNOW[:3], 0.45 + (v - .5) * .5, c.i, c.j), (200, 190, 255, 90)
        col = ramp(INK, v, c.i, c.j, .45)
        if wart and f != 'bottom':
            col = INK[4] if f != 'top' else INK_RIM
        if c.top_edge() and f != 'top' and v > 0.5:
            col = INK_RIM if c.i % 3 else INK[4]
        return col, None
    return shade


def toad_anims():
    A = {}
    SEG = ['tongue_%d' % k for k in range(1, TONGUE_SEGS + 1)]

    def tongue_out(p, f):
        f = max(0.0, f)
        for k, b in enumerate(SEG):
            p.pos(b, 0, 0, -16 * k * f)
            p.scl(b, 1, 1, 1 + 7 * f)
        p.pos('tongue_tip', 0, 0, -TONGUE_REACH * f)
        p.scl('tongue_tip', 1 + 0.15 * f, 1 + 0.15 * f, 1)

    def idle(t):
        p = Pose()
        L = 2.4
        th = 0.5 + 0.5 * S(t, L / 3)                 # throat pulses three times per loop
        p.scl('jaw', 1, 1 + 0.03 * th, 1)
        p.pos('jaw', 0, -0.25 * th, 0)
        p.scl('body', 1 + 0.012 * S(t, L), 1 + 0.02 * S(t, L), 1)
        p.rot('head', -1.5 * S(t, L, 0.1), 3 * S(t, L * 2))
        return p
    A['idle'] = (idle, 4.8, True)

    def hop(t):
        p = Pose()
        L = 1.0
        ph = (t % L) / L
        # 0-.2 crouch, .2-.35 launch, .35-.7 air, .7-.85 land + squash, .85-1 settle
        crouch = track(ph, [(0, 0), (0.2, 1, 'io'), (0.32, -0.6, 'out'), (0.7, -0.2), (0.78, 0.8, 'out'), (1.0, 0, 'io')])
        air = track(ph, [(0, 0), (0.25, 0), (0.52, 1, 'out'), (0.76, 0, 'in2'), (1.0, 0)])
        p.pos('root', 0, 9 * air, 0)
        p.pos('body', 0, -1.6 * max(0, crouch), 0)
        p.rot('body', track(ph, [(0, 0), (0.2, 4), (0.35, -18, 'out'), (0.62, 6, 'io'), (0.78, 4), (1.0, 0, 'io')]))
        p.rot('head', track(ph, [(0, 0), (0.35, 8, 'out'), (0.7, -6, 'io'), (1.0, 0, 'io')]))
        for sd, sfx in ((1, 'l'), (-1, 'r')):
            ext = track(ph, [(0, 0), (0.2, -0.3), (0.34, 1, 'out'), (0.62, 0.2, 'io'), (0.8, 0, 'io')])
            p.rot('leg_b' + sfx, 55 * ext)
            p.rot('leg_b' + sfx + '_foot', 40 * ext)
            p.pos('leg_b' + sfx, 0, -1.5 * ext, 1.5 * ext)
            reach = track(ph, [(0, 0), (0.35, 0.3), (0.62, -1, 'io'), (0.78, 0.2, 'out'), (1.0, 0, 'io')])
            p.rot('leg_f' + sfx, 40 * reach)
        p.scl('jaw', 1, 1 + 0.06 * max(0, crouch), 1)
        return p
    A['walk'] = (hop, 1.0, True)

    def tongue(t):
        p = Pose()
        # antic .0-.2 (head rears, jaw cracks) | shoot .2-.5 (6 t) | hold .5-.8 | reel .8-1.2 (8 t) | settle -1.45
        f = track(t, [(0, 0), (0.2, -0.02), (0.5, 1.0, 'out'), (0.8, 1.0), (1.2, 0.0, 'in2')])
        p.rot('head', track(t, [(0, 0), (0.2, -12, 'io'), (0.34, 4, 'out'), (0.8, 2), (1.2, -6, 'io'), (1.45, 0, 'io')]))
        p.rot('jaw', track(t, [(0, 0), (0.2, 14, 'io'), (0.3, 30, 'out'), (0.85, 30), (1.15, 16), (1.3, -2, 'io'), (1.45, 0)]))
        p.rot('body', track(t, [(0, 0), (0.2, -4, 'io'), (0.36, 6, 'out'), (0.8, 4), (1.15, -5, 'io'), (1.45, 0, 'io')]))
        p.pos('body', 0, track(t, [(0, 0), (0.2, -1.2, 'io'), (0.4, 0.5, 'out'), (1.45, 0, 'io')]), 0)
        tongue_out(p, f)
        # wobble along the tongue while it hangs out
        wob = decay(t, 0.5, 6) * (1 if t > 0.5 else 0)
        p.rot('tongue', 2 * wob * S(t, 0.16), 3 * wob * S(t, 0.2))
        for sd, sfx in ((1, 'l'), (-1, 'r')):
            p.rot('leg_f' + sfx, track(t, [(0, 0), (0.2, 8), (0.4, -10, 'out'), (1.2, -6), (1.45, 0, 'io')]))
        return p
    A['tongue'] = (tongue, 1.45, False)

    def summon(t):
        p = Pose()
        rise = track(t, [(0, 0), (0.75, 1, 'out')])
        p.pos('root', 0, -30 * (1 - rise), 0)
        p.rot('body', track(t, [(0, -16), (0.6, -8), (0.85, 3, 'io'), (1.05, 0, 'io')]))
        sq = track(t, [(0, 0), (0.7, 0), (0.82, 1, 'io'), (1.0, -0.3, 'io'), (1.15, 0, 'io')])
        p.scl('body', 1 + 0.06 * sq, 1 - 0.1 * sq, 1 + 0.04 * sq)
        wob = math.sin(2 * math.pi * 6 * (t - 1.05)) * decay(t, 1.05, 5) * (1 if t > 1.05 else 0)
        p.rot('head', 0, 10 * wob, 8 * wob)
        p.rot('body', 0, 0, 3 * wob)
        p.rot('jaw', track(t, [(0, 0), (1.05, 0), (1.25, 18, 'out'), (1.6, 0, 'io')]))  # a croak to finish
        p.scl('jaw', 1, track(t, [(0, 1), (1.1, 1), (1.3, 1.25, 'out'), (1.6, 1, 'io')]), 1)
        return p
    A['summon'] = (summon, 1.7, False)

    def dispel(t):
        p = Pose()
        sq = track(t, [(0, 0), (0.25, 1, 'io')])
        p.scl('body', 1 + 0.05 * sq, 1 - 0.08 * sq, 1)
        p.rot('head', 10 * sq)
        p.pos('root', 0, track(t, [(0, 0), (0.2, 0), (1.0, -32, 'in2')]), 0)
        return p
    A['dispel'] = (dispel, 1.0, False)
    return A


# ====================================================================== Max Elephant
def build_elephant():
    """Huge shadow elephant, about 3 blocks tall. 256x128 sheet (boss size) to keep 16 texels per block."""
    m = Model('max_elephant', 256, 128)
    m.bone('body', 'root', (0, 26, 12))   # pivot at the hind hips so rearing and bracing tip about the back legs
    m.box('body', (-13, 19, -16), (26, 24, 33), 'hide')                  # barrel
    m.box('body', (-11, 42, -15), (22, 4, 16), 'hide')                   # shoulder hump
    m.box('body', (-11, 16, -11), (22, 3, 24), 'belly')                  # belly
    m.box('body', (-11, 21, 16), (22, 19, 4), 'hide')                    # rump
    m.bone('head', 'body', (0, 40, -15))
    m.box('head', (-9, 27, -28), (18, 20, 13), 'hide')                   # skull
    m.box('head', (-7, 46, -26), (14, 4, 10), 'hide')                    # dome
    m.box('head', (-5, 37, -28.6), (10, 9, 1), 'crest')                  # headpiece
    m.box('head', (-6, 24, -24), (12, 3, 8), 'hide')                     # lower lip
    for sd, nm in ((1, 'ear_l'), (-1, 'ear_r')):
        m.bone(nm, 'head', (sd * 9, 44, -19), rot=(0, sd * -28, 0))
        x0 = 9 if sd > 0 else -11
        m.box(nm, (x0, 25, -22), (2, 20, 16), 'ear')
        tk = 'tusk_' + nm[-1]
        m.bone(tk, 'head', (sd * 5, 28, -26), rot=(38, 0, sd * -6))
        m.box(tk, (sd * 5 - 1.5, 26.5, -33), (3, 3, 8), 'tusk')
        m.bone(tk + '_tip', tk, (sd * 5, 28, -33), rot=(-55, 0, 0))
        m.box(tk + '_tip', (sd * 5 - 1, 27, -39), (2, 2, 7), 'tusk')
    m.bone('trunk_1', 'head', (0, 33, -27))
    m.box('trunk_1', (-4, 22, -31), (8, 12, 6), 'trunk')
    m.bone('trunk_2', 'trunk_1', (0, 22, -28))
    m.box('trunk_2', (-3.5, 13, -30.5), (7, 10, 5), 'trunk')
    m.bone('trunk_3', 'trunk_2', (0, 13, -28))
    m.box('trunk_3', (-3, 6, -30), (6, 8, 4), 'trunk')
    m.bone('trunk_4', 'trunk_3', (0, 6, -28), rot=(-28, 0, 0))
    m.box('trunk_4', (-2.5, 1, -29.5), (5, 6, 4), 'trunk')
    m.box('trunk_4', (-3, 0, -30), (6, 1, 5), 'trunktip')
    first = {}
    for sd, sfx in ((1, 'l'), (-1, 'r')):
        for fb, z0 in (('f', -12), ('b', 12)):
            lg = 'leg_' + fb + sfx
            m.bone(lg, 'body', (sd * 8, 26, z0))
            key = fb
            # right legs reuse the left legs' texels, mirrored, to fit the sheet
            c1 = m.box(lg, (sd * 8 - 5, 4, z0 - 5), (10, 22, 10), 'leg', share=first.get(key + '1'), mirror=sd < 0)
            c2 = m.box(lg, (sd * 8 - 5.5, 0, z0 - 5.5), (11, 4, 11), 'foot', share=first.get(key + '2'), mirror=sd < 0)
            first.setdefault(key + '1', c1)
            first.setdefault(key + '2', c2)
    m.bone('tail', 'body', (0, 38, 19), rot=(18, 0, 0))
    m.box('tail', (-1, 26, 19), (2, 12, 2), 'tail')
    m.box('tail', (-1.5, 22, 18.5), (3, 4, 3), 'tailtip')
    return m


def elephant_shader():
    def shade(c):
        mat, f, x, y, z = c.mat, c.face, c.x, c.y, c.z
        ax = abs(x)
        if mat == 'crest':
            if f != 'front':
                return INK_RIM, None
            # an original diamond seal: pale frame, glowing violet core and a vertical stroke
            u, w = x, y - 41.5
            d = abs(u) * 1.0 + abs(w) * 1.1
            if d < 1.6:
                return EYE_W, GLOW_L
            if d < 2.6:
                return EYE_V, GLOW_V
            if 3.4 < d < 4.6:
                return LIGHT, (200, 190, 255, 120)
            if abs(u) < 0.5:
                return SNOW[1], (200, 190, 255, 80)
            return INK[1], None
        if mat == 'hide' and c.cube.bone == 'head' and f == 'front' and c.cube.size[1] == 20:
            # small glowing eyes set wide, with a pale brush ring below each
            if 35 <= y < 37 and 6 <= ax < 8.5:
                core = 6.6 <= ax < 8
                return (EYE_W if core else EYE_V), (GLOW_L if core else GLOW_V)
            if 33.5 <= y < 34.5 and 5.5 <= ax < 8.5:
                return SNOW[1], None
        if mat == 'hide' and c.cube.bone == 'head' and f in ('left', 'right') and c.cube.size[1] == 20:
            if 35 <= y < 37 and z < -26.6:
                return EYE_V, GLOW_V
        if mat == 'tusk':
            v = 0.45 + (0.35 if f == 'top' else -0.2 if f == 'bottom' else 0) + 0.1 * (c.i % 2)
            return ramp(BONE, v, c.i, c.j), None
        if mat == 'foot':
            if f in ('front', 'left', 'right', 'back') and c.j >= 1 and c.i % 4 in (1, 2):
                return (BONE[2] if c.j == 1 else BONE[1]), None                     # toenails
            if f == 'bottom':
                return INK[0], None
            return ramp(INK, 0.4 + (0.3 if f == 'top' else 0), c.i, c.j), None
        if mat == 'trunktip':
            return (SNOW[2] if f != 'bottom' else INK[0]), ((200, 190, 255, 100) if f != 'bottom' else None)
        if mat == 'tailtip':
            return ramp(INK, 0.2 + 0.2 * (c.i % 2), c.i, c.j), None
        if mat == 'ear':
            # inner ear: violet veins on ink; outer: hide with a pale brushed rim
            inner = (f == 'left' and x < 0) or (f == 'right' and x > 0) or f == 'front'
            if c.rim() and f in ('left', 'right'):
                return SNOW[1], None
            if inner and f in ('left', 'right'):
                vz = math.sin((y - 25) * 0.55 + (z + 22) * 0.25)
                if abs(vz) < 0.22:
                    return ACCENT, (130, 100, 240, 90)
                return ramp(INK, 0.3 + (y - 25) / 40, c.i, c.j, .4), None
        if mat == 'trunk':
            # wrinkle rings: pale every 3 px, accent on the top face
            if c.side and int(math.floor(y)) % 3 == 0:
                return (INK[4] if f != 'back' else INK[3]), None
        v = fur_value(c, 1.0, 81, 0 if mat == 'leg' else 2, 0.09)
        if mat == 'belly':
            v -= 0.15
        # pale brush bands: two around each leg, a saddle stripe over the back
        band = False
        if mat == 'leg' and c.side and (abs(y - 9) < 0.6 or abs(y - 12) < 0.6):
            band = True
        if mat == 'hide' and c.cube.bone == 'body' and c.cube.size[2] == 33:
            if f == 'top' and abs(z - 2 - 2 * math.sin(x * 0.3)) < 0.7:
                band = True
            if f in ('left', 'right') and abs(z - 2 - (43 - y) * 0.25) < 0.7 and y > 31:
                band = True
        if band:
            return ramp(SNOW[:3], 0.4 + (v - .5), c.i, c.j), (200, 190, 255, 90)
        col = ramp(INK, v, c.i, c.j, .45)
        if c.top_edge() and f != 'top' and v > 0.5:
            col = INK_RIM if c.i % 3 else INK[4]
        return col, None
    return shade


def elephant_anims():
    A = {}
    TR = ('trunk_1', 'trunk_2', 'trunk_3', 'trunk_4')

    def idle(t):
        L = 4.0
        p = Pose()
        p.scl('body', 1, 1 + 0.008 * S(t, L), 1 + 0.006 * S(t, L))
        p.rot('head', 1.5 * S(t, L, 0.1), 2 * S(t, L / 2, 0.05))
        flap = S(t, L / 2)
        p.rot('ear_l', 0, -10 * max(0, flap) - 2, 0).rot('ear_r', 0, 10 * max(0, flap) + 2, 0)
        for k, b in enumerate(TR):
            p.rot(b, 4 * S(t, L, 0.1 + 0.08 * k), 5 * S(t, L, 0.05 * k), 3 * S(t, L / 2, 0.07 * k))
        p.rot('tail', 0, 0, 10 * S(t, L / 2))
        return p
    A['idle'] = (idle, 4.0, True)

    def walk(t):
        L = 1.6
        p = Pose()
        # lateral 4-beat walk: bl, fl, br, fr
        for lg, ph in (('leg_bl', 0.0), ('leg_fl', 0.25), ('leg_br', 0.5), ('leg_fr', 0.75)):
            p.rot(lg, 14 * S(t, L, ph))
            p.pos(lg, 0, 1.2 * max(0.0, -C(t, L, ph)), 0)
        p.pos('body', 0, 0.6 * S(t, L / 2, 0.1), 0)
        p.rot('body', 0, 1.5 * S(t, L), 1.2 * S(t, L, 0.1))
        p.rot('head', 2 * S(t, L / 2, 0.2), -2 * S(t, L))
        for k, b in enumerate(TR):
            p.rot(b, 5 * S(t, L / 2, 0.25 + 0.06 * k), 6 * S(t, L, 0.1 + 0.08 * k))
        p.rot('ear_l', 0, -5 * S(t, L / 2, 0.3)).rot('ear_r', 0, 5 * S(t, L / 2, 0.3))
        p.rot('tail', 0, 0, 12 * S(t, L, 0.3))
        return p
    A['walk'] = (walk, 1.6, True)

    def spray(t):
        p = Pose()
        # antic: head dips and the trunk coils (0-.35); rise: trunk sweeps up and forward, body leans back
        # to brace (.35-.8); hold while the flood pours (the hold is the last frame)
        up = track(t, [(0, 0), (0.35, -0.25, 'io'), (0.8, 1, 'out'), (1.1, 0.96, 'io')])
        p.rot('body', -6 * max(0, up) + 3 * min(0, up))
        p.rot('head', -22 * up)
        for k, (b, a) in enumerate(zip(TR, (-50, -38, -28, -20))):
            p.rot(b, a * up)
        p.rot('trunk_4', 0, 0, 0)
        p.rot('ear_l', 0, -26 * max(0, up), -6 * max(0, up)).rot('ear_r', 0, 26 * max(0, up), 6 * max(0, up))
        for lg in ('leg_fl', 'leg_fr'):
            p.rot(lg, -2 * max(0, up))
        for lg in ('leg_bl', 'leg_br'):
            p.rot(lg, 6 * max(0, up) - 3 * min(0, up))
        # recoil tremor while it holds the spray
        trem = 0.6 * S(t, 0.12) * (1 if t > 0.8 else 0)
        p.rot('head', trem, 0, 0.5 * trem)
        return p
    A['spray'] = (spray, 1.4, False)

    def stomp(t):
        p = Pose()
        # rear onto the hind legs (.0-.45), hang (.45-.55), slam (.62 contact), shudder and settle (-1.3)
        rear = track(t, [(0, 0), (0.12, -0.1, 'io'), (0.45, 1, 'out'), (0.55, 1.03), (0.64, -0.08, 'in'), (0.8, 0.04, 'out'), (1.3, 0, 'io')])
        p.rot('body', -24 * rear)
        for lg in ('leg_bl', 'leg_br'):
            p.rot(lg, 24 * rear)                           # counter-rotate: hind legs stay planted
        for lg, ph in (('leg_fl', 0.0), ('leg_fr', 0.05)):
            p.rot(lg, track(t, [(0, 0), (0.45, -10 + ph * 40, 'io'), (0.64, 22, 'in'), (0.8, 18), (1.3, 0, 'io')]))
        p.rot('head', track(t, [(0, 0), (0.45, -14, 'io'), (0.64, 12, 'in'), (0.85, 4, 'io'), (1.3, 0, 'io')]))
        for k, b in enumerate(TR):
            p.rot(b, track(t, [(0, 0), (0.45, -26 + 4 * k, 'io'), (0.66, 24 - 4 * k, 'in'), (0.9, -6, 'io'), (1.3, 0, 'io')]))
        shud = math.sin(2 * math.pi * 9 * (t - 0.64)) * decay(t, 0.64, 7) * (1 if t > 0.64 else 0)
        p.rot('ear_l', 0, -24 * max(0, rear) + 10 * shud).rot('ear_r', 0, 24 * max(0, rear) - 10 * shud)
        p.pos('body', 0, -1.2 * shud, 0)
        p.rot('tail', track(t, [(0, 0), (0.45, 25), (0.7, -10), (1.3, 0)]))
        return p
    A['stomp'] = (stomp, 1.3, False)

    def summon(t):
        p = Pose()
        rise = track(t, [(0, 0), (1.0, 1, 'out')])
        p.pos('root', 0, -54 * (1 - rise), 0)
        lean = track(t, [(0, -10), (0.8, -6), (1.1, 2, 'io'), (1.3, 0, 'io')])
        p.rot('body', lean)
        for lg in ('leg_bl', 'leg_br'):
            p.rot(lg, -lean)
        tr = track(t, [(0, 0), (0.9, 0.2), (1.2, 1, 'out'), (1.6, 1), (1.95, 0, 'io')])   # trumpet
        p.rot('head', -16 * tr)
        for b, a in zip(TR, (-30, -30, -26, -20)):
            p.rot(b, a * tr)
        wob = math.sin(2 * math.pi * 5 * (t - 1.2)) * decay(t, 1.2, 3.5) * (1 if t > 1.2 else 0)
        p.rot('ear_l', 0, -20 * tr + 14 * wob).rot('ear_r', 0, 20 * tr - 14 * wob)
        p.rot('head', 0, 0, 4 * wob)
        p.rot('body', 0, 0, 1.5 * wob)
        return p
    A['summon'] = (summon, 2.0, False)

    def dispel(t):
        p = Pose()
        d = track(t, [(0, 0), (0.3, 1, 'io')])
        p.rot('head', 12 * d)
        for k, b in enumerate(TR):
            p.rot(b, 6 * d)
        p.rot('ear_l', 0, 6 * d).rot('ear_r', 0, -6 * d)
        p.pos('root', 0, track(t, [(0, 0), (0.25, 0), (1.3, -56, 'in2')]), 0)
        return p
    A['dispel'] = (dispel, 1.3, False)
    return A


# ====================================================================== Shadow rabbit (Rabbit Escape)
def build_rabbit():
    m = Model('shadow_rabbit', 64, 64)
    m.bone('body', 'root', (0, 3, 0))
    m.box('body', (-2.5, 1, -3), (5, 4, 6), 'fur')
    m.box('body', (-3, 1, 0.5), (6, 5, 4), 'fur')                        # haunches
    m.bone('head', 'body', (0, 5, -2.5))
    m.box('head', (-2, 4, -6), (4, 4, 4), 'head')
    m.box('head', (-1, 4, -6.5), (2, 2, 1), 'muzzle')
    for sd, nm in ((1, 'ear_l'), (-1, 'ear_r')):
        m.bone(nm, 'head', (sd * 1, 8, -3.5), rot=(-10, 0, sd * 8))
        m.box(nm, (sd * 1 - 1, 8, -4), (2, 5, 1), 'ear')
    for sd, sfx in ((1, 'l'), (-1, 'r')):
        m.bone('leg_f' + sfx, 'body', (sd * 1.5, 2, -2))
        m.box('leg_f' + sfx, (sd * 1.5 - 0.5, 0, -2.5), (1, 2, 1), 'fur')
        m.box('leg_f' + sfx, (sd * 1.5 - 1, 0, -3.5), (2, 1, 1), 'paw')
        m.bone('leg_b' + sfx, 'body', (sd * 2.5, 3, 2))
        m.box('leg_b' + sfx, (sd * 2.5 - 1, 0, -1), (2, 1, 5), 'paw')
    m.bone('tail', 'body', (0, 4, 4.5))
    m.box('tail', (-1, 3, 4.5), (2, 2, 2), 'tail')
    return m


def rabbit_shader():
    def shade(c):
        mat, f, x, y, z = c.mat, c.face, c.x, c.y, c.z
        if mat == 'head' and f == 'front':
            if 6 <= y < 7 and 0.9 < abs(x) < 2:
                return EYE_V, GLOW_V
        if mat == 'head' and f in ('left', 'right') and 6 <= y < 7 and z < -4.5:
            return EYE_W, GLOW_L
        if mat == 'head' and f == 'top' and abs(x) < 0.6 and z < -4:
            return INK[2], None                                               # ink forehead dash
        if mat == 'muzzle':
            if f == 'front' and y >= 5 and abs(x) < 0.6:
                return hexc('#9A7FC8'), None
            return SNOW[3] if f != 'bottom' else SNOW[1], None
        if mat == 'ear':
            if y >= 12:
                return INK[2] if f != 'top' else INK[3], None                   # ink-dipped tips
            if f == 'front' and not c.rim():
                return hexc('#B9A6E6'), None
        if mat == 'paw' and f == 'top' and c.j == c.fh - 1 and c.cube.size[2] > 1:
            return SNOW[2], None
        if mat == 'tail':
            return ramp(SNOW, 0.85 if f != 'bottom' else 0.5, c.i, c.j), None
        v = fur_value(c, 0.5, 91, 2, 0.1) + 0.12
        return ramp(SNOW, v, c.i, c.j, .5), None
    return shade


def rabbit_anims():
    A = {}

    def idle(t):
        p = Pose()
        L = 2.0
        tw = math.exp(-((t % 0.5 - 0.1) / 0.03) ** 2) * (1 if t < 1.0 else 0)   # nose twitch bursts
        p.rot('head', -2 * tw + 2 * S(t, L, 0.2), 6 * S(t, L, 0.05))
        p.scl('body', 1, 1 + 0.02 * S(t, 0.5), 1)
        e = math.exp(-((t - 1.4) / 0.06) ** 2)
        p.rot('ear_l', -18 * e).rot('ear_r', 4 * S(t, L, 0.3))
        return p
    A['idle'] = (idle, 2.0, True)

    def hop(t):
        p = Pose()
        L = 0.5
        ph = (t % L) / L
        air = track(ph, [(0, 0), (0.15, 0), (0.45, 1, 'out'), (0.75, 0, 'in2'), (1.0, 0)])
        sq = track(ph, [(0, 0.3), (0.15, 0.6, 'io'), (0.25, -0.5, 'out'), (0.7, 0), (0.8, 0.7, 'out'), (1.0, 0.3, 'io')])
        p.pos('root', 0, 4 * air, 0)
        p.scl('body', 1, 1 - 0.08 * sq, 1 + 0.06 * sq)
        p.rot('body', track(ph, [(0, 0), (0.25, -16, 'out'), (0.55, 8, 'io'), (0.8, 4), (1.0, 0, 'io')]))
        ext = track(ph, [(0, 0), (0.15, -0.2), (0.28, 1, 'out'), (0.6, 0.1, 'io'), (1.0, 0)])
        for sfx in ('l', 'r'):
            p.rot('leg_b' + sfx, 50 * ext)
            p.rot('leg_f' + sfx, track(ph, [(0, 0), (0.3, 30), (0.6, -40, 'io'), (0.8, 0, 'out'), (1.0, 0)]))
        p.rot('ear_l', track(ph, [(0, 0), (0.3, 24, 'out'), (0.75, -10, 'io'), (1.0, 0)]))
        p.rot('ear_r', track(ph, [(0, 0), (0.33, 24, 'out'), (0.78, -10, 'io'), (1.0, 0)]))
        p.rot('tail', 20 * air)
        return p
    A['hop'] = (hop, 0.5, True)

    def summon(t):
        p = Pose()
        rise = track(t, [(0, 0), (0.45, 1, 'out')])
        p.pos('root', 0, -16 * (1 - rise), 0)
        p.rot('body', track(t, [(0, -25), (0.4, -10), (0.55, 0, 'io')]))
        wob = math.sin(2 * math.pi * 10 * (t - 0.5)) * decay(t, 0.5, 7) * (1 if t > 0.5 else 0)
        p.rot('head', 0, 18 * wob, 14 * wob)
        p.rot('body', 0, 0, 8 * wob)
        p.rot('ear_l', 0, 0, 30 * wob).rot('ear_r', 0, 0, 30 * wob)
        return p
    A['summon'] = (summon, 0.95, False)

    def dispel(t):
        p = Pose()
        p.rot('ear_l', track(t, [(0, 0), (0.2, 40, 'io')])).rot('ear_r', track(t, [(0, 0), (0.2, 40, 'io')]))
        p.scl('body', 1, track(t, [(0, 1), (0.2, 0.85, 'io')]), 1)
        p.pos('root', 0, track(t, [(0, 0), (0.15, 0), (0.6, -16, 'in2')]), 0)
        return p
    A['dispel'] = (dispel, 0.6, False)
    return A

def main():
    only = os.environ.get('ONLY')
    jobs = {
        'divine_dog': lambda: write_entity(build_dog('divine_dog'),
                                           [('divine_dog_white', dog_shader(True)), ('divine_dog_black', dog_shader(False))],
                                           dog_anims()),
        'divine_dog_totality': lambda: write_entity(build_dog('divine_dog_totality', 1.6, True),
                                                    [('divine_dog_totality', dog_shader(False, True, 1.6))],
                                                    dog_anims(1.6, True)),
        'toad': lambda: write_entity(build_toad(), [('toad', toad_shader())], toad_anims()),
        'max_elephant': lambda: write_entity(build_elephant(), [('max_elephant', elephant_shader())], elephant_anims()),
        'shadow_rabbit': lambda: write_entity(build_rabbit(), [('shadow_rabbit', rabbit_shader())], rabbit_anims()),
        'nue': lambda: write_entity(build_nue(), [('nue', nue_shader())], nue_anims()),
    }
    for name, job in jobs.items():
        if not only or name in only.split(','):
            job()


if __name__ == '__main__':
    main()
