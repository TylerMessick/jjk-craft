#!/usr/bin/env python3
"""Epic Fight biped animation generator for Jujutsu Craft.

Writes src/main/resources/assets/jjkcraft/animmodels/animations/biped/<clip>.json in Epic Fight's "attributes"
format (the format of Epic Fight's own emotes), plus the client layer sub-file biped/data/<clip>.json.

  python3 tools/anim/ef_anim.py               # regenerate every clip in tools/anim/clips.py
  python3 tools/anim/ef_anim.py red_charge    # only some clips
  python3 tools/anim/ef_anim.py --check-armature [jar]   # compare the embedded biped with Epic Fight's jar
  python3 tools/anim/ef_anim.py --validate [jar]         # structural diff of the outputs vs an Epic Fight clip

How Epic Fight reads these files (JsonAssetLoader.getTransformSheet, ATTRIBUTES branch, 21.17.3.1):
  every joint entry has "time" (seconds) and "transform" [{loc, rot, sca}]; rot is a quaternion [w, x, y, z]
  (Blender order) and the whole transform is a delta on top of the joint's bind-local transform, i.e. the
  Blender pose-bone basis: world_j = world_parent * bindLocal_j * T(loc) * R(rot) * S(sca).
  Keyframes are interpolated linearly (lerp loc/sca, slerp rot), so this tool bakes eased curves at 60 fps
  and then drops keys that linear interpolation already reproduces.

Specs are readable keyframes (see clips.py): spine angles in degrees, IK hand/foot targets in metres, at tick
times (20 ticks = 1 s). Frame: X = character's right, Y = forward (facing), Z = up.
"""
import json, math, os, sys, zipfile, glob

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
from efmath import *  # noqa: E402,F401,F403

REPO = os.path.abspath(os.path.join(HERE, '..', '..'))
OUT_DIR = os.path.join(REPO, 'src/main/resources/assets/jjkcraft/animmodels/animations/biped')
FPS = 60
TICK = 1.0 / 20.0

ARM = Armature()
UPPER = 0.3                      # Arm_* -> Hand_* (shoulder pivot to elbow pivot)
FORE = 0.272858                  # Hand_* -> Tool_* (elbow pivot to the grip point in the fist)
THIGH = 0.37472                  # Thigh_* -> Leg_*
SHIN = 0.386                     # Leg_* -> sole of the foot
CHEST0 = ARM.bind['Chest'].t     # chest joint at bind (0, 0.001, 1.114)
ROOT0 = ARM.bind['Root'].t

# ---------------------------------------------------------------- rest pose (Epic Fight idle-like)
REST = {
    'root': {'off': [0.0, 0.0, 0.0], 'yaw': 0.0, 'lean': 0.0, 'side': 0.0},
    'torso': {'yaw': 0.0, 'lean': 0.0, 'side': 0.0},
    'chest': {'yaw': 0.0, 'lean': 0.0, 'side': 0.0},
    'head': {'yaw': 0.0, 'lean': 0.0, 'side': 0.0},
    'arm_r': {'hand': ('chest', (0.40, -0.02, -0.285)), 'pole': [0.25, -1.0, 0.0], 'roll': 0.0, 'stretch': 1.0},
    'arm_l': {'hand': ('chest', (-0.40, -0.02, -0.285)), 'pole': [-0.25, -1.0, 0.0], 'roll': 0.0, 'stretch': 1.0},
    'leg_r': {'foot': [0.125, 0.0, 0.0], 'pole': [0.0, 1.0, 0.0]},
    'leg_l': {'foot': [-0.125, 0.0, 0.0], 'pole': [0.0, 1.0, 0.0]},
    'shake': {'amp': 0.0},
}

# ---------------------------------------------------------------- easing
def ease(name, f):
    f = max(0.0, min(1.0, f))
    if name == 'lin': return f
    if name == 'in': return f * f
    if name == 'in3': return f * f * f
    if name == 'out': return 1 - (1 - f) ** 2
    if name == 'out3': return 1 - (1 - f) ** 3
    if name == 'snap': return 1 - (1 - f) ** 3.5         # anime contact: most of the motion in the first frames
    if name == 'inout': return f * f * (3 - 2 * f)
    if name == 'back':                                  # ease-out with ~8% overshoot, settles on the key
        c1 = 1.4; c3 = c1 + 1
        return 1 + c3 * (f - 1) ** 3 + c1 * (f - 1) ** 2
    if name == 'hold': return 0.0
    raise ValueError('unknown ease ' + name)

# ---------------------------------------------------------------- spec helpers used by clips.py
class K:
    """A key: tick time, easing of the segment INTO this key, and any pose groups to change."""
    def __init__(self, tick, ease='inout', **groups):
        self.tick, self.ease, self.groups = float(tick), ease, groups

def S(yaw=None, lean=None, side=None):
    """Spine/head angles in degrees. yaw + turns to the right, lean + bends forward, side + bends to the right."""
    return {k: v for k, v in (('yaw', yaw), ('lean', lean), ('side', side)) if v is not None}

def R(off=None, yaw=None, lean=None, side=None):
    d = S(yaw, lean, side)
    if off is not None: d['off'] = list(off)
    return d

def A(hand=None, pole=None, roll=None, stretch=None, frame=None):
    """Arm: IK target for the fist (metres), direction the elbow points, forearm roll (deg), forearm stretch
    (smear scale along the forearm). frame: 'chest' rides the chest, 'body' ignores the spine, 'reach' is
    relative to this arm's shoulder pivot with body axes ((0, 0.57, 0) = arm straight forward). Without a frame
    the clip's default for that arm is used ('chest' unless the clip sets frames={'r': ..., 'l': ...}).
    hand may be ('on_r', frac, (dx,dy,dz)) = a point frac of the way from the right elbow to the right fist
    plus an offset in body axes (the left hand gripping the right arm)."""
    d = {}
    if hand is not None:
        d['hand'] = ('on_r', hand[1], tuple(hand[2])) if isinstance(hand[0], str) else (frame, tuple(hand))
    if pole is not None: d['pole'] = list(pole)
    if roll is not None: d['roll'] = roll
    if stretch is not None: d['stretch'] = stretch
    return d

def L(foot=None, pole=None):
    d = {}
    if foot is not None: d['foot'] = list(foot)
    if pole is not None: d['pole'] = list(pole)
    return d

# ---------------------------------------------------------------- pose solving
def spine_rot(p):
    return m3mul(m3mul(rz(-p['yaw']), rx(-p['lean'])), ry(p['side']))

class Solver:
    def __init__(self, clip):
        self.warn = {}
        self.shoulder = {}

    def solve(self, P):
        """P: fully resolved pose params at one instant -> {joint: (loc, quat, sca)}, world transforms."""
        A_ = ARM
        world, out = {}, {}

        def set_rot(j, R_world, loc=(0.0, 0.0, 0.0), sca=(1.0, 1.0, 1.0)):
            par = world[A_.parent[j]] if A_.parent[j] else Xf()
            base = par * A_.local[j]
            Br = m3mul(m3T(base.r), R_world)
            world[j] = base * Xf(Br, list(loc))
            out[j] = (list(loc), quat_from_m3(Br), list(sca))

        def keep(j, loc=(0.0, 0.0, 0.0)):
            par = world[A_.parent[j]]
            world[j] = par * A_.local[j] * Xf(None, list(loc))
            out[j] = (list(loc), [1.0, 0.0, 0.0, 0.0], [1.0, 1.0, 1.0])

        def chain_rot(j, D):  # rotation D relative to the parent, in character-frame axes
            p = A_.parent[j]
            C_par = m3mul(world[p].r, m3T(A_.bind[p].r)) if p else I3
            return m3mul(m3mul(C_par, D), A_.bind[j].r)

        # Root: rotation about the hip pivot + offset (only the vertical part survives in an ActionAnimation)
        rp = P['root']
        Croot = spine_rot(rp)
        b0 = A_.bind['Root']
        Br = m3mul(m3mul(m3T(b0.r), Croot), b0.r)
        loc = m3v(m3T(b0.r), rp['off'])
        world['Root'] = Xf(m3mul(b0.r, Br), add(b0.t, rp['off']))
        out['Root'] = (loc, quat_from_m3(Br), [1.0, 1.0, 1.0])

        # Spine
        set_rot('Torso', chain_rot('Torso', spine_rot(P['torso'])))
        set_rot('Chest', chain_rot('Chest', spine_rot(P['chest'])))
        set_rot('Head', chain_rot('Head', spine_rot(P['head'])))

        # Frames for IK targets
        Croot_w = m3mul(world['Root'].r, m3T(b0.r))
        body = Xf(Croot_w, add(world['Root'].t, m3v(Croot_w, sub(CHEST0, ROOT0))))
        Cchest = m3mul(world['Chest'].r, m3T(A_.bind['Chest'].r))
        chest = Xf(Cchest, world['Chest'].t)
        ground = Xf()
        frames = {'chest': chest, 'body': body}
        self._frames = frames

        # Arms (right first so the left hand can grip the right forearm)
        self.arm_pts = {}
        for side in ('r', 'l'):
            S_ = side.upper()
            ap = P['arm_' + side]
            keep('Shoulder_' + S_)
            sh = world['Shoulder_' + S_]
            Spos = (sh * A_.local['Arm_' + S_]).t
            self.shoulder[side] = Spos
            T = ap['_target'] if ap['_target'] is not None else self.target_world(REST['arm_' + side]['hand'], side)
            v = norm(m3v(body.r, ap['pole']))
            E, T = self.two_bone(Spos, T, v, UPPER, FORE, 'arm_' + side)
            Y = norm(sub(E, Spos)); f = norm(sub(T, E))
            Zc = sub(f, mul(Y, dot(f, Y)))
            if length(Zc) < 1e-4: Zc = mul(sub(v, mul(Y, dot(v, Y))), -1.0)
            Z = norm(Zc); X = cross(Y, Z)
            set_rot('Arm_' + S_, cols(X, Y, Z))
            # elbow hinge about Hand_* local X (+ = flex, forearm toward the arm's local Z)
            fl = m3v(m3T(world['Arm_' + S_].r), f)
            g = m3v(m3T(A_.local['Hand_' + S_].r), fl)
            theta = math.degrees(math.atan2(g[2], g[1]))
            base = world['Arm_' + S_] * A_.local['Hand_' + S_]
            Bh = m3mul(rx(theta), ry(ap['roll']))
            world['Hand_' + S_] = base * Xf(Bh)
            out['Hand_' + S_] = ([0.0, 0.0, 0.0], quat_from_m3(Bh), [1.0, ap['stretch'], 1.0])
            keep('Tool_' + S_)
            keep('Elbow_' + S_, (0.0, 0.0, -0.145 * max(0.0, theta) / 89.0))
            self.arm_pts[side] = (Spos, E, world['Tool_' + S_].t)

        # Legs (two-bone IK to the sole, knee hinge about Leg_* local X, - = flex)
        for side in ('r', 'l'):
            S_ = side.upper()
            lp = P['leg_' + side]
            Hp = (world['Root'] * A_.local['Thigh_' + S_]).t
            T = list(lp['foot'])
            v = norm(lp['pole'])
            K_, T = self.two_bone(Hp, T, v, THIGH, SHIN, 'leg_' + side)
            Y = norm(sub(K_, Hp)); f = norm(sub(T, K_))
            Zc = mul(sub(f, mul(Y, dot(f, Y))), -1.0)
            if length(Zc) < 1e-4: Zc = sub(v, mul(Y, dot(v, Y)))
            Z = norm(Zc); X = cross(Y, Z)
            set_rot('Thigh_' + S_, cols(X, Y, Z))
            fl = m3v(m3T(world['Thigh_' + S_].r), f)
            g = m3v(m3T(A_.local['Leg_' + S_].r), fl)
            theta = math.degrees(math.atan2(g[2], g[1]))
            base = world['Thigh_' + S_] * A_.local['Leg_' + S_]
            world['Leg_' + S_] = base * Xf(rx(theta))
            out['Leg_' + S_] = ([0.0, 0.0, 0.0], quat_from_m3(rx(theta)), [1.0, 1.0, 1.0])
            keep('Knee_' + S_, (0.0, 0.0, -0.0011 * max(0.0, -theta)))
        return out, world

    def target_world(self, tgt, side):
        kind = tgt[0]
        if kind == 'on_r':
            _, frac, off = tgt
            S_, E, T = self.arm_pts['r']
            p = add(E, mul(sub(T, E), frac))
            return add(p, m3v(self._frames['body'].r, list(off)))
        if kind == 'reach':
            return add(self.shoulder[side], m3v(self._frames['body'].r, list(tgt[1])))
        return self._frames[kind].apply(list(tgt[1]))

    def two_bone(self, S_, T, pole, a, b, tag):
        d_vec = sub(T, S_); d = length(d_vec)
        lo, hi = abs(a - b) + 1e-3, (a + b) * 0.9995
        if d > hi + 0.01 or d < lo:  # report the worst miss per limb
            miss = d - hi if d > hi else lo - d
            if miss > self.warn.get(tag, 0.0): self.warn[tag] = miss
        dc = max(lo, min(hi, d))
        u = norm(d_vec)
        T = add(S_, mul(u, dc))
        x = (a * a - b * b + dc * dc) / (2 * dc)
        h = math.sqrt(max(0.0, a * a - x * x))
        vp = sub(pole, mul(u, dot(pole, u)))
        if length(vp) < 1e-6: vp = [0.0, -1.0, 0.0] if abs(u[1]) < 0.9 else [0.0, 0.0, -1.0]
        vp = norm(vp)
        return add(add(S_, mul(u, x)), mul(vp, h)), T

# ---------------------------------------------------------------- key resolution + interpolation
def resolve_keys(clip):
    keys = sorted(clip['keys'], key=lambda k: k.tick)
    out, cur = [], json.loads(json.dumps(REST))
    for k in keys:
        nxt = {g: dict(v) for g, v in cur.items()}
        for g, v in k.groups.items():
            if g not in nxt: raise KeyError('%s: unknown group %s' % (clip['name'], g))
            v = dict(v)
            if g.startswith('arm_') and 'hand' in v and v['hand'][0] is None:
                v['hand'] = (clip.get('frames', {}).get(g[-1], 'chest'), v['hand'][1])
            nxt[g].update(v)
        out.append((k.tick, k.ease, nxt))
        cur = nxt
    return out

def sample_params(clip, solver, rkeys, tick):
    if tick <= rkeys[0][0]: a = b = rkeys[0]; f = 0.0
    elif tick >= rkeys[-1][0]: a = b = rkeys[-1]; f = 0.0
    else:
        i = 0
        while rkeys[i + 1][0] < tick: i += 1
        a, b = rkeys[i], rkeys[i + 1]
        f = ease(b[1], (tick - a[0]) / (b[0] - a[0]))
    pa, pb = a[2], b[2]
    P = {}
    for g in ('root', 'torso', 'chest', 'head', 'shake'):
        P[g] = {}
        for k in pa[g]:
            if k == 'off': P[g][k] = lerp(pa[g][k], pb[g][k], f)
            else: P[g][k] = pa[g][k] + (pb[g][k] - pa[g][k]) * f
    for g in ('leg_r', 'leg_l'):
        P[g] = {'foot': lerp(pa[g]['foot'], pb[g]['foot'], f), 'pole': slerp_dir(pa[g]['pole'], pb[g]['pole'], f)}
    for g in ('arm_r', 'arm_l'):
        P[g] = {'pole': slerp_dir(pa[g]['pole'], pb[g]['pole'], f),
                'roll': pa[g]['roll'] + (pb[g]['roll'] - pa[g]['roll']) * f,
                'stretch': pa[g]['stretch'] + (pb[g]['stretch'] - pa[g]['stretch']) * f,
                '_ha': pa[g]['hand'], '_hb': pb[g]['hand'], '_f': f}
    # procedural tremble (charging): deterministic sines, scaled by the interpolated amplitude
    amp = P['shake']['amp']
    if amp > 0:
        t = tick * TICK
        for gi, g in enumerate(('chest', 'head')):
            P[g]['yaw'] += amp * 1.2 * math.sin(t * 71.0 + gi)
            P[g]['lean'] += amp * 0.8 * math.sin(t * 89.0 + 1.7 + gi)
        P['_shake_pos'] = [0.004 * amp * math.sin(t * 97.0), 0.004 * amp * math.sin(t * 83.0 + 2.1),
                           0.004 * amp * math.sin(t * 109.0 + 0.6)]
    return P

def evaluate(clip, solver, rkeys, tick):
    P = sample_params(clip, solver, rkeys, tick)
    shake = P.pop('_shake_pos', None)
    def interp_target(side):
        ap = P['arm_' + side]
        sh, Rb = solver.shoulder[side], solver._frames['body'].r
        pts = [m3v(m3T(Rb), sub(solver.target_world(h, side), sh)) for h in (ap['_ha'], ap['_hb'])]
        dirv = slerp_dir(pts[0], pts[1], ap['_f'])
        ln = length(pts[0]) + (length(pts[1]) - length(pts[0])) * ap['_f']
        p = mul(dirv, ln)
        if shake and side == 'r': p = add(p, shake)
        return add(sh, m3v(Rb, p))

    # pass 1 (provisional arms) gives frames + shoulder pivots; pass 2 places the right fist; pass 3 the left
    # (the left may grip the right forearm)
    P['arm_r']['_target'] = None; P['arm_l']['_target'] = None
    solver.solve(P)
    P['arm_r']['_target'] = interp_target('r')
    solver.solve(P)
    P['arm_l']['_target'] = interp_target('l')
    return solver.solve(P)

# ---------------------------------------------------------------- baking + pruning
def bake(clip):
    solver = Solver(clip)
    rkeys = resolve_keys(clip)
    length_t = clip['length']
    nframes = int(round(length_t * TICK * FPS))
    samples = []
    for fi in range(nframes + 1):
        tick = fi / FPS / TICK
        out, _ = evaluate(clip, solver, rkeys, tick)
        samples.append((fi / FPS, out))
    for tag, miss in sorted(solver.warn.items()):
        print('  note %s: %s target out of reach by up to %.3f m (limb straightened toward it)' % (clip['name'], tag, miss))
    return samples

def _interp(a, b, f):
    return (lerp(a[0], b[0], f), quat_slerp(a[1], b[1], f), lerp(a[2], b[2], f))

def _close(a, b, eps_loc=2e-4, eps_deg=0.08):
    return (max(abs(a[0][i] - b[0][i]) for i in range(3)) < eps_loc and quat_angle_deg(a[1], b[1]) < eps_deg
            and max(abs(a[2][i] - b[2][i]) for i in range(3)) < eps_loc)

def prune(times, vals):
    keep = [0]
    i = 0
    n = len(times)
    while i < n - 1:
        j = i + 1
        while j + 1 < n:
            ok = True
            for m in range(i + 1, j + 2):
                if m == j + 1: break
                f = (times[m] - times[i]) / (times[j + 1] - times[i])
                if not _close(_interp(vals[i], vals[j + 1], f), vals[m]):
                    ok = False; break
            if not ok: break
            j += 1
        keep.append(j)
        i = j
    return keep

def to_ef_json(samples):
    anim = []
    times = [round(t, 4) for t, _ in samples]
    for jn in JOINT_ORDER:
        vals = []
        prev = None
        for _, out in samples:
            loc, q, sca = out[jn]
            if prev is not None and sum(prev[i] * q[i] for i in range(4)) < 0: q = [-c for c in q]
            vals.append((loc, q, sca)); prev = q
        idx = prune(times, vals)
        anim.append({'name': jn, 'time': [times[i] for i in idx],
                     'transform': [{'loc': [r6(c) for c in vals[i][0]], 'rot': [r6(c) for c in vals[i][1]],
                                    'sca': [r6(c) for c in vals[i][2]]} for i in idx]})
    return {'format': 'attributes', 'animation': anim}

def r6(x):
    v = round(x, 6)
    return 0.0 if v == 0 else v

def dump_ef(d):
    """Same layout as Epic Fight's own attribute clips (4-space indent, numeric arrays on one line)."""
    L_ = ['{', '    "format": "attributes",', '    "animation": [']
    for ji, j in enumerate(d['animation']):
        L_ += ['        {', '            "name": "%s",' % j['name'],
               '            "time": [%s],' % ', '.join(repr(t) for t in j['time']), '            "transform": [']
        for ti, tr in enumerate(j['transform']):
            L_ += ['                {',
                   '                    "loc": [%s],' % ', '.join(repr(c) for c in tr['loc']),
                   '                    "rot": [%s],' % ', '.join(repr(c) for c in tr['rot']),
                   '                    "sca": [%s]' % ', '.join(repr(c) for c in tr['sca']),
                   '                }' + (',' if ti < len(j['transform']) - 1 else '')]
        L_ += ['            ]', '        }' + (',' if ji < len(d['animation']) - 1 else '')]
    L_ += ['    ]', '}']
    return '\n'.join(L_) + '\n'

LAYER_FILES = {
    # upper body over whatever the legs are doing (walk/run/idle keep playing); same mask Epic Fight uses
    'upper': {'layer': 'COMPOSITE_LAYER', 'priority': 'HIGHEST',
              'masks': [{'livingmotion': 'ALL', 'type': 'upper_joints'}]},
    # whole body, like Epic Fight's emotes and skills
    'full': {'layer': 'BASE_LAYER', 'priority': 'HIGHEST'},
    # whole body over a living motion that keeps replacing the base layer (riding): Epic Fight's 'none' mask lists
    # every joint, and a listed joint is one the clip drives (JointMaskEntry.isMasked = not listed)
    'hang': {'layer': 'COMPOSITE_LAYER', 'priority': 'HIGHEST',
             'masks': [{'livingmotion': 'ALL', 'type': 'none'}]},
}

def write_clip(clip):
    samples = bake(clip)
    d = to_ef_json(samples)
    os.makedirs(os.path.join(OUT_DIR, 'data'), exist_ok=True)
    p = os.path.join(OUT_DIR, clip['name'] + '.json')
    with open(p, 'w') as fh: fh.write(dump_ef(d))
    with open(os.path.join(OUT_DIR, 'data', clip['name'] + '.json'), 'w') as fh:
        json.dump(LAYER_FILES[clip['layer']], fh, indent=4); fh.write('\n')
    nkeys = sum(len(j['time']) for j in d['animation'])
    print('wrote %-18s %5.2fs  %4d keys  %s' % (clip['name'], clip['length'] * TICK, nkeys, os.path.relpath(p, REPO)))
    return d

def check_armature(jar=None):
    jar = jar or (sorted(glob.glob('/tmp/jjk-classpath/jars/epic-fight-*.jar')) or [None])[0]
    if not jar: print('no Epic Fight jar found'); return 1
    with zipfile.ZipFile(jar) as z:
        d = json.loads(z.read('assets/epicfight/animmodels/entity/biped.json'))
    found = {}
    def walk(n, p):
        found[n['name']] = (p, n['transform'])
        for c in n['children']: walk(c, n['name'])
    walk(d['armature']['hierarchy'][0], None)
    bad = 0
    for name, parent, m in BIPED:
        p, t = found[name]
        if p != parent or max(abs(a - b) for a, b in zip(m, t)) > 1e-5: print('MISMATCH', name); bad += 1
    if d['armature']['joints'] != JOINT_ORDER: print('MISMATCH joint order'); bad += 1
    print('armature matches %s' % os.path.basename(jar) if not bad else '%d mismatches' % bad)
    return 1 if bad else 0

def validate(jar=None):
    """Structural diff of every generated clip against an Epic Fight attributes-format clip from the jar."""
    jar = jar or (sorted(glob.glob('/tmp/jjk-classpath/jars/epic-fight-*.jar')) or [None])[0]
    ref = None
    if jar:
        with zipfile.ZipFile(jar) as z:
            ref = json.loads(z.read('assets/epicfight/animmodels/animations/biped/emote/wave_hand.json'))
    def shape(d):
        return (sorted(d.keys()), d['format'], [j['name'] for j in d['animation']],
                [sorted(j.keys()) for j in d['animation']],
                sorted({tuple(sorted(t.keys())) for j in d['animation'] for t in j['transform']}))
    bad = 0
    for p in sorted(glob.glob(os.path.join(OUT_DIR, '*.json'))):
        d = json.load(open(p)); n = os.path.basename(p)
        errs = []
        if ref is not None and shape(d) != shape(ref): errs.append('structure differs from Epic Fight wave_hand.json')
        end = max(j['time'][-1] for j in d['animation'])
        for j in d['animation']:
            t = j['time']
            if len(t) != len(j['transform']): errs.append(j['name'] + ': time/transform length')
            if t[0] != 0.0 or any(b <= a for a, b in zip(t, t[1:])): errs.append(j['name'] + ': times not increasing from 0')
            if abs(t[-1] - end) > 1e-9: errs.append(j['name'] + ': ends early')
            for tr in j['transform']:
                if len(tr['loc']) != 3 or len(tr['rot']) != 4 or len(tr['sca']) != 3: errs.append(j['name'] + ': arity')
                if abs(sum(c * c for c in tr['rot']) - 1) > 1e-4: errs.append(j['name'] + ': quaternion not unit')
        if not os.path.exists(os.path.join(OUT_DIR, 'data', n)): errs.append('missing data/ sub-file')
        print('%-24s %s' % (n, 'ok' if not errs else '; '.join(sorted(set(errs)))))
        bad += bool(errs)
    return 1 if bad else 0

def main(argv):
    if argv and argv[0] == '--validate':
        return validate(argv[1] if len(argv) > 1 else None)
    if argv and argv[0] == '--check-armature':
        return check_armature(argv[1] if len(argv) > 1 else None)
    from clips import CLIPS
    names = argv or list(CLIPS)
    manifest = {}
    for n in names:
        c = dict(CLIPS[n]); c['name'] = n
        write_clip(c)
    for n, c in CLIPS.items():
        manifest[n] = {'length_ticks': c['length'], 'layer': c['layer'], 'phases': c.get('phases', {}),
                       'loop': c.get('loop', False)}
    with open(os.path.join(HERE, 'manifest.json'), 'w') as fh: json.dump(manifest, fh, indent=2); fh.write('\n')
    return 0

if __name__ == '__main__':
    sys.exit(main(sys.argv[1:]))
