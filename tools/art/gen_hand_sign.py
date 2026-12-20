#!/usr/bin/env python3
"""Hand Sign Layer assets for Jujutsu Craft, all built here (no copied art):
- geo/hand_sign.geo.json                 two hands, 10 finger bones each (2 per finger and thumb)
- textures/misc/hand_sign.png (+ _glowmask) 64x64 skin with subtle shading, nails, dark sleeve cuff
- animations/hand_sign.animation.json    one-shot sign clips at 20 fps, hold on the last frame
Usage: python3 tools/art/gen_hand_sign.py <assets/jjkcraft dir>

Space. Poses are designed in Blockbench/GeckoLib model space ("BB space"): +Y up, the model faces -Z like
an entity model (the audience is at -Z, the wearer stands behind at +Z), +X is the wearer's right. Units are
pixels (1/16 block). Bedrock files store X mirrored, so the writer flips: cube/pivot x -> -x, bone and
keyframe rotations (x, y, z) -> (-x, -y, z), keyframe positions x -> -x. GeckoLib undoes exactly that.

Hand rig. Each hand is modelled in a canonical frame (palm facing -Z, fingers up +Y, wrist at the bone pivot)
and turned into place by the hand bone's rest rotation (palms facing each other). Finger curl is a negative
X rotation in the finger's frame (tip toward the palm), so a positive curl never bends a finger backwards.
"""
import json, math, os, sys
import numpy as np
from PIL import Image

OUT = sys.argv[1] if len(sys.argv) > 1 else 'src/main/resources/assets/jjkcraft'
def path(*p):
    f = os.path.join(OUT, *p); os.makedirs(os.path.dirname(f), exist_ok=True); return f

FPS = 20
D = math.pi / 180

# ------------------------------------------------------------------ canonical right hand (BB space, wrist pivot at origin)
PALM = dict(x0=-2.6, x1=2.6, y0=0.0, y1=4.6, z0=-0.8, z1=0.8)          # 5.2 x 4.6 x 1.6 (about 1.4x a vanilla hand)
CUFF = dict(x0=-3.0, x1=3.0, y0=-2.6, y1=0.4, z0=-1.2, z1=1.2)          # dark sleeve cuff around the wrist
FW1, FW2 = 1.15, 1.05                                                   # finger thickness, base and tip segment
FZ = 0.1                                                                # finger axis sits a hair toward the back of the hand
# name: (center x for the RIGHT hand (thumb side is -x), knuckle y, segment 1 length, segment 2 length)
FINGERS = {
    'index':  (-1.95, 4.5, 2.0, 1.6),
    'middle': (-0.65, 4.6, 2.2, 1.8),
    'ring':   (0.65, 4.5, 2.0, 1.7),
    'pinky':  (1.95, 4.2, 1.5, 1.3),
}
OVERLAP = 0.4                                                           # segments dip into their parent so curls never open a gap
THUMB_PIVOT = (-2.25, 1.0, -0.25)
THUMB_W1, THUMB_W2, THUMB_L1, THUMB_L2 = 1.35, 1.25, 2.1, 1.7
REST_POS = {'r': (3.3, 0.0, 0.0), 'l': (-3.3, 0.0, 0.0)}                # wrist pivots, palms facing each other ~5 px apart

# ------------------------------------------------------------------ small rotation toolkit
def Rx(a): c, s = math.cos(a), math.sin(a); return np.array([[1, 0, 0], [0, c, -s], [0, s, c]])
def Ry(a): c, s = math.cos(a), math.sin(a); return np.array([[c, 0, s], [0, 1, 0], [-s, 0, c]])
def Rz(a): c, s = math.cos(a), math.sin(a); return np.array([[c, -s, 0], [s, c, 0], [0, 0, 1]])
def euler_to_R(e):  # e = (x, y, z) radians, GeckoLib/Blockbench order: R = Rz Ry Rx
    return Rz(e[2]) @ Ry(e[1]) @ Rx(e[0])
def unit(v): v = np.asarray(v, float); return v / np.linalg.norm(v)

def R_to_euler(R, near=(0, 0, 0)):
    """ZYX decomposition picking the equivalent solution (and 2pi wrap) closest to `near`."""
    b = math.asin(max(-1.0, min(1.0, -R[2, 0])))
    if abs(math.cos(b)) > 1e-5:
        a = math.atan2(R[2, 1], R[2, 2]); c = math.atan2(R[1, 0], R[0, 0])
    elif b > 0:  # gimbal (y = +90): only x - z is defined, keep x where it was
        a = near[0]; c = a - math.atan2(R[0, 1], R[1, 1])
    else:        # gimbal (y = -90): only x + z is defined
        a = near[0]; c = math.atan2(-R[0, 1], R[1, 1]) - a
    best = None
    for sol in ((a, b, c), (a + math.pi, math.pi - b, c + math.pi)):
        s = []
        for v, n in zip(sol, near):
            v = v + 2 * math.pi * round((n - v) / (2 * math.pi)); s.append(v)
        d = sum((x - y) ** 2 for x, y in zip(s, near))
        if best is None or d < best[0]: best = (d, s)
    return best[1]

def log_R(R):
    c = max(-1.0, min(1.0, (np.trace(R) - 1) / 2)); th = math.acos(c)
    if th < 1e-8: return np.zeros(3)
    if th > math.pi - 1e-5:  # 180 degrees
        w, V = np.linalg.eigh((R + np.eye(3)) / 2); ax = V[:, np.argmax(w)]; return ax * th
    return th / (2 * math.sin(th)) * np.array([R[2, 1] - R[1, 2], R[0, 2] - R[2, 0], R[1, 0] - R[0, 1]])
def exp_R(w):
    th = np.linalg.norm(w)
    if th < 1e-10: return np.eye(3)
    k = w / th; K = np.array([[0, -k[2], k[1]], [k[2], 0, -k[0]], [-k[1], k[0], 0]])
    return np.eye(3) + math.sin(th) * K + (1 - math.cos(th)) * K @ K
def slerp(A, B, s): return A @ exp_R(s * log_R(A.T @ B))

def frame(fwd, back_hint):
    """Rotation taking canonical +Y to `fwd` and canonical +Z (back of hand / nail side) as close to `back_hint` as possible."""
    y = unit(fwd); z = np.asarray(back_hint, float); z = unit(z - y * np.dot(z, y)); x = np.cross(y, z)
    return np.column_stack([x, y, z])

def hand_R(palm, fingers):
    """Hand orientation from where the palm faces and where the straight fingers point (BB space)."""
    f = unit(fingers); p = np.asarray(palm, float); p = unit(p - f * np.dot(p, f))
    return frame(f, -p)  # canonical palm normal is -Z, so the back of the hand (+Z) is -palm

# ------------------------------------------------------------------ pose model
# A hand pose: wrist position, orientation, finger (curl1, curl2, spread) in degrees, thumb aim.
# spread > 0 moves a fingertip toward the pinky side. Thumb aim is given in the RIGHT hand's canonical frame
# (palm -Z, fingers +Y, thumb side -X) and mirrored for the left hand.
THUMB_REST = dict(dir=(-0.62, 0.74, -0.26), nail=(-0.55, 0.0, 0.85), curl=10)

def hp(pos, palm, fingers, curls=None, thumb=None):
    c = {'index': (12, 10, -2), 'middle': (14, 12, 0), 'ring': (17, 14, 2), 'pinky': (20, 16, 5)}
    if curls: c.update(curls)
    t = dict(THUMB_REST); t.update(thumb or {})
    return {'pos': np.array(pos, float), 'R': hand_R(palm, fingers), 'f': {k: np.array(v, float) for k, v in c.items()}, 't': t}

def mir(v): return (-v[0], v[1], v[2])
def thumb_R(t, side):
    d, n = t['dir'], t['nail']
    if side == 'l': d, n = mir(d), mir(n)
    return frame(d, n)

def blend_hand(A, B, s):
    out = {'pos': A['pos'] + (B['pos'] - A['pos']) * s, 'R': slerp(A['R'], B['R'], s),
           'f': {k: A['f'][k] + (B['f'][k] - A['f'][k]) * s for k in A['f']}}
    out['tR'] = {sd: slerp(A['tR'][sd], B['tR'][sd], s) for sd in ('l', 'r')}
    out['tc'] = A['tc'] + (B['tc'] - A['tc']) * s
    return out
def prep(h):
    h = dict(h); h['tR'] = {sd: thumb_R(h['t'], sd) for sd in ('l', 'r')}; h['tc'] = float(h['t']['curl']); return h
def blend(P, Q, s): return {sd: blend_hand(P[sd], Q[sd], s) for sd in ('l', 'r')}
def blend_fingers_only(P, Q, s):
    """Hands from P, fingers/thumb from a blend (used for finger follow-through)."""
    out = {}
    for sd in ('l', 'r'):
        b = blend_hand(P[sd], Q[sd], s); h = dict(P[sd]); h['f'] = b['f']; h['tR'] = b['tR']; h['tc'] = b['tc']; out[sd] = h
    return out
def pose(l, r): return {'l': prep(l), 'r': prep(r)}

# ------------------------------------------------------------------ the rest pose (in the .geo) and the relaxed start of every clip
REST = pose(hp(REST_POS['l'], (1, 0, 0), (0, 1, 0)), hp(REST_POS['r'], (-1, 0, 0), (0, 1, 0)))
RELAXED = pose(
    hp((-3.4, -1.0, 0.3), (1, -0.1, 0), (0.08, 1, -0.3), {'index': (16, 14, -2), 'middle': (20, 16, 0), 'ring': (24, 18, 2), 'pinky': (28, 20, 4)}),
    hp((3.4, -1.0, 0.3), (-1, -0.1, 0), (-0.08, 1, -0.3), {'index': (16, 14, -2), 'middle': (20, 16, 0), 'ring': (24, 18, 2), 'pinky': (28, 20, 4)}))

# the left hand when a sign only needs the right: lowered by the waist, loose, fingers down and forward
LOW_L = hp((-5.0, -3.2, 0.2), (1, 0.1, -0.2), (0.12, -0.55, -0.83),
           {'index': (14, 14, -2), 'middle': (18, 16, 0), 'ring': (22, 18, 2), 'pinky': (26, 20, 4)},
           {'dir': (-0.45, 0.85, -0.25), 'nail': (-0.5, 0, 0.85), 'curl': 12})
FIST = {'index': (88, 95, 2), 'middle': (90, 98, 0), 'ring': (90, 98, -2), 'pinky': (88, 95, -5)}
CURLED_RP = {'ring': (92, 100, -1), 'pinky': (90, 98, -4)}

SIGNS = {}
# Divine Dogs: right hand is the dog's head in profile, snout to the wearer's left (the audience's right),
# pinky dropped as the open jaw; left hand behind it raises index + middle as the ears.
SIGNS['dog'] = dict(frames=12, target=pose(
    hp((2.6, 1.6, 1.0), (0, 0, -1), (0.05, 1, 0),
       {'index': (6, 4, -9), 'middle': (4, 2, 9), 'ring': (78, 92, -3), 'pinky': (86, 96, -6)},
       {'dir': (0.75, 0.35, -0.55), 'nail': (0.2, 0.0, 1.0), 'curl': 45}),
    hp((4.4, 2.2, -1.1), (0, 0.15, 1), (-1, 0.12, -0.12),
       {'index': (2, 2, 3), 'middle': (2, 2, 1), 'ring': (4, 3, -1), 'pinky': (14, 10, 26)},
       {'dir': (-0.25, 1.0, -0.05), 'nail': (-1, 0, 0.3), 'curl': 0})))
# Nue: palms toward the audience, fingers fanned up and out as wings, thumbs reaching in and hooked together.
SIGNS['bird'] = dict(frames=13, target=pose(
    hp((-3.2, 1.4, -0.65), (0, 0, -1), (-0.6, 0.8, 0),
       {'index': (4, 2, -14), 'middle': (2, 2, -5), 'ring': (4, 2, 6), 'pinky': (6, 4, 16)},
       {'dir': (-0.95, -0.15, -0.2), 'nail': (0, 0.4, 1), 'curl': 25}),
    hp((3.2, 1.4, 0.65), (0, 0, -1), (0.6, 0.8, 0),
       {'index': (4, 2, -14), 'middle': (2, 2, -5), 'ring': (4, 2, 6), 'pinky': (6, 4, 16)},
       {'dir': (-0.95, -0.15, -0.2), 'nail': (0, 0.4, 1), 'curl': 55})))
# Toad: hands stacked like a croaking mouth pointing toward the audience's right; right hand is the top jaw
# with its thumb raised as the eye, left hand the lower jaw, mouth open a little.
SIGNS['toad'] = dict(frames=12, target=pose(
    hp((1.6, 0.6, 0.6), (0, 1, 0), (-0.85, -0.12, -0.5),
       {'index': (10, 22, 1), 'middle': (8, 20, 0), 'ring': (8, 20, -1), 'pinky': (10, 22, -2)},
       {'dir': (-0.3, 0.75, -0.6), 'nail': (-0.3, 0.4, 1), 'curl': 15}),
    hp((2.6, 3.3, 0.6), (0, -1, 0), (-0.85, 0.12, -0.5),
       {'index': (10, 22, 1), 'middle': (8, 20, 0), 'ring': (8, 20, -1), 'pinky': (10, 22, -2)},
       {'dir': (-0.8, 0.2, 0.6), 'nail': (-0.2, 0.1, 1), 'curl': 0})))
# Hollow Purple / Unlimited Void: right hand raised, index and middle crossed, ring and pinky curled under the thumb;
# left hand stays low and loose.
SIGNS['cross_fingers'] = dict(frames=10, target=pose(
    LOW_L,
    hp((2.0, 4.0, -0.6), (-0.25, 0, -1), (-0.12, 1, 0),
       {'index': (14, 6, 20), 'middle': (0, 4, -22), **CURLED_RP},
       {'dir': (0.75, 0.45, -0.75), 'nail': (0.2, 0.5, 1), 'curl': 35})))
# Palms pressed together, fingers up; the right thumb juts out and back like a hitchhiker's, the left lies along the hands.
SIGNS['palms_thumb'] = dict(frames=11, target=pose(
    hp((-0.82, 1.4, 0.4), (1, 0, 0), (0, 0.95, -0.3),
       {'index': (2, 2, -1), 'middle': (2, 2, 0), 'ring': (2, 2, 1), 'pinky': (3, 3, 1)},
       {'dir': (-0.3, 0.95, -0.05), 'nail': (-1, 0, 0.3), 'curl': 8}),
    hp((0.82, 1.4, 0.4), (-1, 0, 0), (0, 0.95, -0.3),
       {'index': (2, 2, -1), 'middle': (2, 2, 0), 'ring': (2, 2, 1), 'pinky': (3, 3, 1)},
       {'dir': (-0.7, 0.4, 0.6), 'nail': (-0.5, 0, 0.8), 'curl': 0})))
# Enmaten: right palm toward the wearer in front, left palm toward the audience behind it, palms pressed;
# the fingers fan up and sit in each other's gaps, interlocked and pointing up, thumbs side by side.
SIGNS['enmaten'] = dict(frames=14, target=pose(
    hp((-0.95, 2.3, 0.82), (0, 0, -1), (0, 1, 0.05),
       {'index': (16, 18, -13), 'middle': (16, 18, -4), 'ring': (16, 18, 5), 'pinky': (18, 20, 14)},
       {'dir': (-0.2, 1.0, -0.1), 'nail': (-1, 0, 0.3), 'curl': 6}),
    hp((0.0, 1.0, -0.82), (0, 0, 1), (0, 1, -0.05),
       {'index': (8, 4, -13), 'middle': (8, 4, -4), 'ring': (8, 4, 5), 'pinky': (10, 6, 14)},
       {'dir': (-0.2, 1.0, -0.1), 'nail': (-1, 0, 0.3), 'curl': 6})))
# Clap: palms meet hard after a wide wind-up.
CLAP = pose(
    hp((-0.82, 2.0, 0.0), (1, 0, 0), (0.0, 1, -0.35),
       {'index': (2, 2, -1), 'middle': (2, 2, 0), 'ring': (2, 2, 1), 'pinky': (3, 3, 1)},
       {'dir': (-0.3, 0.95, -0.05), 'nail': (-1, 0, 0.3), 'curl': 6}),
    hp((0.82, 2.0, 0.0), (-1, 0, 0), (0.0, 1, -0.35),
       {'index': (2, 2, -1), 'middle': (2, 2, 0), 'ring': (2, 2, 1), 'pinky': (3, 3, 1)},
       {'dir': (-0.05, 0.9, 0.4), 'nail': (-1, 0, 0.2), 'curl': 6}))
CLAP_WIND = pose(
    hp((-6.8, 2.6, 1.2), (0.8, 0, -0.6), (-0.2, 1, -0.3), {'index': (6, 4, -3), 'middle': (6, 4, 0), 'ring': (8, 4, 3), 'pinky': (10, 6, 6)}),
    hp((6.8, 2.6, 1.2), (-0.8, 0, -0.6), (0.2, 1, -0.3), {'index': (6, 4, -3), 'middle': (6, 4, 0), 'ring': (8, 4, 3), 'pinky': (10, 6, 6)}))
SIGNS['clap'] = dict(frames=10, target=CLAP, antic=CLAP_WIND, timing=(0, 4, 6, 8, 10))
# Cursed Speech seal: right hand lifted to the mouth, fingertips and thumb gathered and pointing back at it.
SIGNS['seal_mouth'] = dict(frames=11, target=pose(
    LOW_L,
    hp((1.0, 7.0, -2.4), (-0.3, -0.6, -0.75), (-0.25, 0.55, 0.8),
       {'index': (30, 38, 10), 'middle': (32, 38, 2), 'ring': (34, 40, -6), 'pinky': (36, 42, -14)},
       {'dir': (0.55, 0.65, -0.55), 'nail': (-0.4, 0.1, 1), 'curl': 15})))
# Piercing Blood charge: palms apart facing each other, fingers cupped around an unseen ball.
SIGNS['blood_palms'] = dict(frames=12, target=pose(
    hp((-4.3, 1.2, -0.4), (1, 0.1, 0), (0.12, 1, -0.5),
       {'index': (14, 16, -8), 'middle': (16, 18, -2), 'ring': (16, 18, 4), 'pinky': (18, 18, 10)},
       {'dir': (-0.4, 0.6, -0.7), 'nail': (-0.5, 0, 0.9), 'curl': 15}),
    hp((4.3, 1.2, -0.4), (-1, 0.1, 0), (-0.12, 1, -0.5),
       {'index': (14, 16, -8), 'middle': (16, 18, -2), 'ring': (16, 18, 4), 'pinky': (18, 18, 10)},
       {'dir': (-0.4, 0.6, -0.7), 'nail': (-0.5, 0, 0.9), 'curl': 15})))
# Prayer palms with bent fingers: heels pressed, palms open in a slim V, fingers bent at the middle so the tips meet.
SIGNS['prayer'] = dict(frames=12, target=pose(
    hp((-0.82, 1.4, 0.2), (1, -0.1, 0), (-0.12, 1, -0.15),
       {'index': (12, 52, 0), 'middle': (12, 55, 0), 'ring': (12, 52, 0), 'pinky': (14, 50, 0)},
       {'dir': (-0.3, 0.95, -0.05), 'nail': (-1, 0, 0.3), 'curl': 10}),
    hp((0.82, 1.4, 0.2), (-1, -0.1, 0), (0.12, 1, -0.15),
       {'index': (12, 52, 0), 'middle': (12, 55, 0), 'ring': (12, 52, 0), 'pinky': (14, 50, 0)},
       {'dir': (-0.3, 0.95, -0.05), 'nail': (-1, 0, 0.3), 'curl': 10})))
# Deadly Sentencing: left hand open, palm up; right fist above it gripping a gavel handle (the gavel is a separate model).
SIGNS['gavel'] = dict(frames=13, target=pose(
    hp((-3.4, 0.4, 0.6), (0, 1, 0), (0.35, 0.05, -1),
       {'index': (4, 4, -3), 'middle': (4, 4, 0), 'ring': (5, 5, 2), 'pinky': (6, 6, 5)},
       {'dir': (-0.8, 0.45, -0.25), 'nail': (-0.2, 0.2, 1), 'curl': 6}),
    hp((3.0, 5.0, 0.4), (-1, 0, 0), (0, 0.5, -1), FIST,
       {'dir': (0.85, 0.05, -0.65), 'nail': (0, 0.6, 1), 'curl': 28})))

# Coffin of the Iron Mountain (M5, m5-c): palms pressed, the other fingers folded down over the backs of the hands, the
# two index fingers straight up and pressed into one peak (the mountain), thumbs crossed in front of it.
SIGNS['ember_seal'] = dict(frames=12, target=pose(
    hp((-0.82, 1.5, 0.4), (1, 0, 0), (0, 0.97, -0.25),
       {'index': (2, 2, 1), 'middle': (62, 74, 2), 'ring': (64, 76, 3), 'pinky': (66, 76, 4)},
       {'dir': (0.1, 0.55, 0.85), 'nail': (-0.8, 0.2, 0.5), 'curl': 18}),
    hp((0.82, 1.5, 0.4), (-1, 0, 0), (0, 0.97, -0.25),
       {'index': (2, 2, 1), 'middle': (62, 74, 2), 'ring': (64, 76, 3), 'pinky': (66, 76, 4)},
       {'dir': (0.35, 0.5, 0.8), 'nail': (-0.8, 0.2, 0.5), 'curl': 18})))

ORDER = ['dog', 'bird', 'toad', 'cross_fingers', 'palms_thumb', 'enmaten', 'clap', 'seal_mouth', 'blood_palms', 'prayer', 'gavel',
         'ember_seal']

# ------------------------------------------------------------------ pose -> bone euler (BB space, radians) and position
def bone_values(P, near=None):
    """Returns {bone: (euler xyz radians, position or None)} in BB space for a pose. Euler angles are chosen
    closest to `near` (previous frame) so keyframes never jump by a wrap or flip to the twin solution."""
    def nr(k): return near[k][0] if near else (0.0, 0.0, 0.0)
    out = {}
    for sd in ('l', 'r'):
        h = P[sd]; key = 'hand_' + sd
        out[key] = (R_to_euler(h['R'], nr(key)), h['pos'])
        for fn in FINGERS:
            c1, c2, sp = h['f'][fn]
            c1, c2 = max(0.0, c1), max(0.0, c2)   # overshoot may extrapolate past straight: never bend backwards
            rz = -sp if sd == 'r' else sp
            out[f'{fn}_1_{sd}'] = ((-c1 * D, 0.0, rz * D), None)
            out[f'{fn}_2_{sd}'] = ((-c2 * D, 0.0, 0.0), None)
        out[f'thumb_1_{sd}'] = (R_to_euler(h['tR'][sd], nr(f'thumb_1_{sd}')), None)
        out[f'thumb_2_{sd}'] = ((-max(0.0, h['tc']) * D, 0.0, 0.0), None)
    return out

REST_V = bone_values(REST)
def file_rot(e): return (-e[0] / D, -e[1] / D, e[2] / D)

# ------------------------------------------------------------------ geometry
def mirror_box(b): return dict(x0=-b['x1'], x1=-b['x0'], y0=b['y0'], y1=b['y1'], z0=b['z0'], z1=b['z1'])
def box(cx, cz, w, d, y0, y1): return dict(x0=cx - w / 2, x1=cx + w / 2, y0=y0, y1=y1, z0=cz - d / 2, z1=cz + d / 2)

# texture regions per part: face -> (u, v, w, h). Faces are named in BB space (east +x, west -x, up +y,
# down -y, south +z = back of hand, north -z = palm side).
UV = {
    'palm':  {'north': (0, 0, 5, 5), 'south': (6, 0, 5, 5), 'east': (12, 0, 2, 5), 'west': (15, 0, 2, 5), 'up': (18, 0, 5, 2), 'down': (18, 3, 5, 2)},
    'cuff':  {'north': (0, 7, 6, 3), 'south': (7, 7, 6, 3), 'east': (14, 7, 2, 3), 'west': (17, 7, 2, 3), 'up': (20, 7, 6, 2), 'down': (20, 10, 6, 2)},
    'seg1':  {'north': (0, 13, 1, 2), 'south': (2, 13, 1, 2), 'east': (4, 13, 1, 2), 'west': (6, 13, 1, 2), 'up': (8, 13, 1, 1), 'down': (10, 13, 1, 1)},
    'seg2':  {'north': (0, 16, 1, 2), 'south': (2, 16, 1, 2), 'east': (4, 16, 1, 2), 'west': (6, 16, 1, 2), 'up': (8, 16, 1, 1), 'down': (10, 16, 1, 1)},
    'th1':   {'north': (0, 19, 1, 2), 'south': (2, 19, 1, 2), 'east': (4, 19, 1, 2), 'west': (6, 19, 1, 2), 'up': (8, 19, 1, 1), 'down': (10, 19, 1, 1)},
    'th2':   {'north': (0, 22, 1, 2), 'south': (2, 22, 1, 2), 'east': (4, 22, 1, 2), 'west': (6, 22, 1, 2), 'up': (8, 22, 1, 1), 'down': (10, 22, 1, 1)},
}

def hand_parts(sd):
    """Canonical parts for one hand around a wrist at the origin, as (bone, parent, pivot, [boxes with uv key])."""
    mx = (lambda b: b) if sd == 'r' else mirror_box
    px = (lambda p: p) if sd == 'r' else (lambda p: (-p[0], p[1], p[2]))
    parts = [('hand_' + sd, 'root', (0, 0, 0), [(mx(PALM), 'palm'), (mx(CUFF), 'cuff')])]
    for fn, (cx, ky, l1, l2) in FINGERS.items():
        parts.append((f'{fn}_1_{sd}', 'hand_' + sd, px((cx, ky, FZ)), [(mx(box(cx, FZ, FW1, FW1, ky - OVERLAP, ky + l1)), 'seg1')]))
        parts.append((f'{fn}_2_{sd}', f'{fn}_1_{sd}', px((cx, ky + l1, FZ)), [(mx(box(cx, FZ, FW2, FW2, ky + l1 - OVERLAP, ky + l1 + l2)), 'seg2')]))
    tx, ty, tz = THUMB_PIVOT
    parts.append((f'thumb_1_{sd}', 'hand_' + sd, px(THUMB_PIVOT), [(mx(box(tx, tz, THUMB_W1, THUMB_W1, ty - 0.5, ty + THUMB_L1)), 'th1')]))
    parts.append((f'thumb_2_{sd}', f'thumb_1_{sd}', px((tx, ty + THUMB_L1, tz)), [(mx(box(tx, tz, THUMB_W2, THUMB_W2, ty + THUMB_L1 - OVERLAP, ty + THUMB_L1 + THUMB_L2)), 'th2')]))
    return parts

def r3(v): return [round(float(x), 4) + 0.0 for x in v]

def write_geo():
    bones = [{'name': 'root', 'pivot': [0, 0, 0]}]
    for sd in ('l', 'r'):
        off = np.array(REST_POS[sd])
        for name, parent, pivot, boxes in hand_parts(sd):
            pv = np.array(pivot) + off
            b = {'name': name, 'parent': parent, 'pivot': r3([-pv[0], pv[1], pv[2]])}
            rot = file_rot(REST_V[name][0])
            if any(abs(x) > 1e-6 for x in rot): b['rotation'] = r3(rot)
            cubes = []
            for bx, uvk in boxes:
                x0, x1 = bx['x0'] + off[0], bx['x1'] + off[0]
                cubes.append({
                    'origin': r3([-x1, bx['y0'] + off[1], bx['z0'] + off[2]]),
                    'size': r3([x1 - x0, bx['y1'] - bx['y0'], bx['z1'] - bx['z0']]),
                    'uv': {f: {'uv': [u, v], 'uv_size': [w, h]} for f, (u, v, w, h) in UV[uvk].items()},
                })
            b['cubes'] = cubes
            bones.append(b)
    geo = {'format_version': '1.12.0', 'minecraft:geometry': [{
        'description': {'identifier': 'geometry.hand_sign', 'texture_width': 64, 'texture_height': 64,
                        'visible_bounds_width': 2, 'visible_bounds_height': 2, 'visible_bounds_offset': [0, 0.5, 0]},
        'bones': bones}]}
    json.dump(geo, open(path('geo', 'hand_sign.geo.json'), 'w'), indent=1)
    return bones

# ------------------------------------------------------------------ animation baking
def smooth(u): return u * u * (3 - 2 * u)
def ease_out(u): return 1 - (1 - u) ** 3

def clip_poses(spec):
    """Per-frame poses for a clip: relaxed -> anticipation -> overshoot -> settle -> sign (held)."""
    N = spec['frames']; T = spec['target']
    A = spec.get('antic') or blend(RELAXED, T, -0.14)   # pull back against the move before going
    if 'timing' in spec: ta, to, ts, te = spec['timing'][1:]
    else: ta, to, ts, te = round(N * 0.27), round(N * 0.6), round(N * 0.8), N
    O = blend(A, T, 1.07); S = blend(A, T, 0.985)
    keys = [(0, RELAXED, None), (ta, A, smooth), (to, O, ease_out), (ts, S, smooth), (te, T, smooth)]
    def at(f):
        f = max(0.0, min(float(N), f))
        for (fa, Pa, _), (fb, Pb, e) in zip(keys, keys[1:]):
            if f <= fb: u = (f - fa) / max(1e-9, fb - fa); return Pa, Pb, e(u)
        return T, T, 1.0
    frames = []
    for k in range(N + 1):
        Pa, Pb, u = at(k)
        hands = blend(Pa, Pb, u)
        Fa, Fb, uf = at(k - 0.8)                       # fingers trail the hands by most of a frame (follow-through)
        fing = blend(Fa, Fb, uf)
        P = {}
        for sd in ('l', 'r'):
            h = dict(hands[sd]); h['f'] = fing[sd]['f']; h['tR'] = fing[sd]['tR']; h['tc'] = fing[sd]['tc']; P[sd] = h
        frames.append(P)
    frames[-1] = {sd: dict(T[sd]) for sd in ('l', 'r')}
    return frames

def tkey(k): return f'{k / FPS:.2f}'.rstrip('0').rstrip('.') if k else '0.0'

def write_anims():
    anims = {}
    for name in ORDER:
        spec = SIGNS[name]; frames = clip_poses(spec); N = spec['frames']
        bones = {}
        prev = REST_V
        per = []
        for P in frames:
            v = bone_values(P, prev); per.append(v); prev = v
        for bn in REST_V:
            rot, pos = {}, {}
            for k, v in enumerate(per):
                e, p = v[bn]
                fr = file_rot(e); fr0 = file_rot(REST_V[bn][0])
                rot[tkey(k)] = [round(fr[i] - fr0[i], 2) + 0.0 for i in range(3)]
                if p is not None:
                    d = np.asarray(p) - np.asarray(REST_V[bn][1])
                    pos[tkey(k)] = [round(-d[0], 3) + 0.0, round(d[1], 3) + 0.0, round(d[2], 3) + 0.0]
            ch = {'rotation': rot}
            if pos: ch['position'] = pos
            bones[bn] = ch
        anims[name] = {'loop': 'hold_on_last_frame', 'animation_length': round(N / FPS, 2), 'bones': bones}
    json.dump({'format_version': '1.8.0', 'animations': anims}, open(path('animations', 'hand_sign.animation.json'), 'w'), indent=1)
    return anims

# ------------------------------------------------------------------ texture
SK_HI, SK, SK_MID, SK_LO, CREASE = (224, 179, 144), (204, 157, 121), (186, 138, 105), (163, 117, 88), (146, 101, 76)
NAIL, NAIL_HI = (220, 180, 164), (229, 193, 177)
SLV, SLV_HI, SLV_LO, TRIM = (28, 31, 43), (40, 44, 61), (19, 21, 30), (62, 69, 94)
GLOW = (16, 24, 52)

def write_textures():
    img = Image.new('RGBA', (64, 64), (0, 0, 0, 0)); glow = Image.new('RGBA', (64, 64), (0, 0, 0, 0))
    def put(x, y, c, im=img): im.putpixel((x, y), (*c, 255))
    def fill(r, c):
        u, v, w, h = r
        for y in range(v, v + h):
            for x in range(u, u + w): put(x, y, c)
    P = UV['palm']
    # palm side: warm center, darker rim, two creases
    fill(P['north'], SK_HI)
    u, v, w, h = P['north']
    for x in range(u, u + w): put(x, v + h - 1, SK)
    put(u + 1, v + 1, SK); put(u + 2, v + 2, SK); put(u + 3, v + 2, SK)
    # back of the hand: knuckle bumps on the top row, a tendon shadow below, wrist darker
    fill(P['south'], SK); u, v, w, h = P['south']
    for x in range(u, u + w): put(x, v, SK_HI); put(x, v + h - 1, SK_MID)
    for f in ('east', 'west'):
        u, v, w, h = P[f]
        for y in range(v, v + h):
            for x in range(u, u + w): put(x, y, SK if y < v + h - 1 else SK_MID)
        put(u, v, SK_HI)
    fill(P['up'], SK_HI); u, v, w, h = P['up']
    for x in range(u, u + w): put(x, v + 1, SK)
    fill(P['down'], SK_LO)
    # sleeve cuff: dark cloth with a lighter folded rim toward the hand and a stitch line
    C = UV['cuff']
    for f, r in C.items():
        fill(r, SLV); u, v, w, h = r
        if f in ('north', 'south', 'east', 'west'):
            for x in range(u, u + w): put(x, v, TRIM); put(x, v + h - 1, SLV_LO)
    fill(C['up'], SLV_HI)
    # finger segments: pad side lighter, back side with a knuckle highlight; tip segments carry the nail
    for part, tip in (('seg1', False), ('seg2', True), ('th1', False), ('th2', True)):
        R = UV[part]
        u, v, w, h = R['north']; put(u, v, SK_HI); put(u, v + 1, SK if not tip else SK_HI)
        u, v, w, h = R['south']; put(u, v, NAIL if tip else SK_HI); put(u, v + 1, SK_MID if not tip else SK)
        for f in ('east', 'west'):
            u, v, w, h = R[f]; put(u, v, SK_HI if tip else SK); put(u, v + 1, SK_MID)
        u, v, w, h = R['up']; put(u, v, NAIL_HI if tip else SK)
        u, v, w, h = R['down']; put(u, v, SK_LO)
        if tip:  # faint cursed-energy glow on the very tip only
            u, v, w, h = R['up']; put(u, v, GLOW, glow)
            u, v, w, h = R['north']; put(u, v, (GLOW[0] // 2, GLOW[1] // 2, GLOW[2] // 2), glow)
    img.save(path('textures', 'misc', 'hand_sign.png'))
    glow.save(path('textures', 'misc', 'hand_sign_glowmask.png'))

if __name__ == '__main__':
    bones = write_geo()
    anims = write_anims()
    write_textures()
    print('hand_sign: %d bones; clips %s' % (len(bones), ', '.join(f"{k} {v['animation_length']}s" for k, v in anims.items())))
