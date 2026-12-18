"""Small pure-Python math + Epic Fight biped armature for tools/anim/ef_anim.py.

Coordinate frame ("character frame") used everywhere in the specs: Epic Fight's Blender-side armature space,
X = the character's right, Y = forward (the way the player faces), Z = up, metres. Epic Fight converts this to
Minecraft space itself (JsonAssetLoader.BLENDER_TO_MINECRAFT_COORD, -90 deg about X), so nothing here does.
"""
import math

# Epic Fight biped armature (assets/epicfight/animmodels/entity/biped.json, "armature.hierarchy"):
# (joint, parent, bind-local 4x4 row-major, translation in the 4th column). Values copied from Epic Fight 21.17.3.1
# so the generator can run without the jar; tools/anim/ef_anim.py --check-armature compares them with the jar.
BIPED = [
    ('Root', None, [1.0, 0.0, 0.0, -5e-06, 0.0, 0.0, -1.0, 0.000946, 0.0, 1.0, 0.0, 0.763972, 0.0, 0.0, 0.0, 1.0]),
    ('Thigh_R', 'Root', [1.0, -0.0, -0.0, 0.124994, 0.0, -1.0, 1e-06, -0.002831, -0.0, -0.0, -1.0, -1.2e-05, 0.0, 0.0, 0.0, 1.0]),
    ('Leg_R', 'Thigh_R', [1.0, 0.0, 1e-06, 0.0, -0.0, 1.0, 0.0, 0.37472, -1e-06, -0.0, 1.0, 0.0, 0.0, 0.0, 0.0, 1.0]),
    ('Knee_R', 'Thigh_R', [1.0, 0.0, -0.0, 0.0, -0.0, 1e-06, -1.0, 0.37472, -0.0, 1.0, 1e-06, 0.0, 0.0, 0.0, 0.0, 1.0]),
    ('Thigh_L', 'Root', [1.0, -0.0, -0.0, -0.125006, 0.0, -1.0, 1e-06, -0.002831, -0.0, -0.0, -1.0, -1.2e-05, 0.0, 0.0, 0.0, 1.0]),
    ('Leg_L', 'Thigh_L', [1.0, 0.0, 1e-06, -0.0, -0.0, 1.0, 0.0, 0.37472, -1e-06, -0.0, 1.0, 0.0, 0.0, 0.0, 0.0, 1.0]),
    ('Knee_L', 'Thigh_L', [1.0, 0.0, -0.0, -0.0, -0.0, 1e-06, -1.0, 0.37472, -0.0, 1.0, 1e-06, 0.0, 0.0, 0.0, 0.0, 1.0]),
    ('Torso', 'Root', [1.0, 0.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.05, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 0.0, 1.0]),
    ('Chest', 'Torso', [1.0, 0.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.3, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 0.0, 1.0]),
    ('Head', 'Chest', [1.0, 0.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.4, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 0.0, 1.0]),
    ('Shoulder_R', 'Chest', [0.0, 0.952114, 0.305743, 0.0, 0.0, -0.305743, 0.952114, 0.4, 1.0, 0.0, -0.0, 0.0, 0.0, 0.0, 0.0, 1.0]),
    ('Arm_R', 'Shoulder_R', [0.0, -0.0, -1.0, -0.0, 0.952114, 0.305743, 0.0, 0.39386, 0.305743, -0.952114, 0.0, 0.0, 0.0, 0.0, 0.0, 1.0]),
    ('Hand_R', 'Arm_R', [1.0, 0.0, 0.0, 0.0, -0.0, 0.993938, 0.109947, 0.3, -0.0, -0.109947, 0.993937, -0.0, 0.0, 0.0, 0.0, 1.0]),
    ('Tool_R', 'Hand_R', [1.0, 0.0, 0.0, -0.0, 0.0, -0.999836, 0.018122, 0.272858, 0.0, -0.018122, -0.999244, 0.0, 0.0, 0.0, 0.0, 1.0]),
    ('Elbow_R', 'Arm_R', [-1.0, 0.0, -0.0, 0.0, 0.0, -0.0, -1.0, 0.3, -0.0, -1.0, 0.0, -0.0, 0.0, 0.0, 0.0, 1.0]),
    ('Shoulder_L', 'Chest', [-0.0, -0.952114, -0.305743, 0.0, 0.0, -0.305743, 0.952114, 0.4, -1.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 1.0]),
    ('Arm_L', 'Shoulder_L', [-0.0, -0.0, 1.0, -0.0, -0.952114, 0.305743, -0.0, 0.39386, -0.305743, -0.952114, -0.0, 0.0, 0.0, 0.0, 0.0, 1.0]),
    ('Hand_L', 'Arm_L', [1.0, 0.0, 0.0, -0.0, -0.0, 0.993937, 0.109947, 0.3, -0.0, -0.109947, 0.993937, 0.0, 0.0, 0.0, 0.0, 1.0]),
    ('Tool_L', 'Hand_L', [1.0, 0.0, 0.0, -0.0, 0.0, -0.999836, 0.018122, 0.272858, 0.0, -0.018122, -0.999247, -0.0, 0.0, 0.0, 0.0, 1.0]),
    ('Elbow_L', 'Arm_L', [-1.0, 0.0, -0.0, -0.0, 0.0, -0.0, -1.0, 0.3, -0.0, -1.0, -0.0, 0.0, 0.0, 0.0, 0.0, 1.0]),
]
# order of the "joints" list in biped.json; Epic Fight's own clips list joints in this order
JOINT_ORDER = ['Root', 'Thigh_R', 'Leg_R', 'Knee_R', 'Thigh_L', 'Leg_L', 'Knee_L', 'Torso', 'Chest', 'Head',
               'Shoulder_R', 'Arm_R', 'Hand_R', 'Tool_R', 'Elbow_R', 'Shoulder_L', 'Arm_L', 'Hand_L', 'Tool_L', 'Elbow_L']

# ---------------------------------------------------------------- vectors
def add(a, b): return [a[0] + b[0], a[1] + b[1], a[2] + b[2]]
def sub(a, b): return [a[0] - b[0], a[1] - b[1], a[2] - b[2]]
def mul(a, s): return [a[0] * s, a[1] * s, a[2] * s]
def dot(a, b): return a[0] * b[0] + a[1] * b[1] + a[2] * b[2]
def cross(a, b): return [a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]]
def length(a): return math.sqrt(dot(a, a))
def norm(a):
    l = length(a)
    return [a[0] / l, a[1] / l, a[2] / l] if l > 1e-12 else [0.0, 0.0, 0.0]
def lerp(a, b, f): return [a[i] + (b[i] - a[i]) * f for i in range(len(a))]

def slerp_dir(a, b, f):
    """Spherical interpolation of two directions (unit vectors)."""
    a, b = norm(a), norm(b)
    d = max(-1.0, min(1.0, dot(a, b)))
    om = math.acos(d)
    if om < 1e-6: return norm(lerp(a, b, f))
    if math.pi - om < 1e-3:  # antiparallel: go round through any perpendicular
        p = norm(cross(a, [0, 0, 1] if abs(a[2]) < 0.9 else [1, 0, 0]))
        return norm(add(mul(a, math.cos(om * f)), mul(p, math.sin(om * f))))
    s = math.sin(om)
    return norm(add(mul(a, math.sin((1 - f) * om) / s), mul(b, math.sin(f * om) / s)))

# ---------------------------------------------------------------- 3x3 rotations (row-major lists of rows)
I3 = [[1.0, 0.0, 0.0], [0.0, 1.0, 0.0], [0.0, 0.0, 1.0]]
def m3mul(a, b): return [[sum(a[i][k] * b[k][j] for k in range(3)) for j in range(3)] for i in range(3)]
def m3T(a): return [[a[j][i] for j in range(3)] for i in range(3)]
def m3v(a, v): return [dot(a[0], v), dot(a[1], v), dot(a[2], v)]
def cols(x, y, z): return [[x[0], y[0], z[0]], [x[1], y[1], z[1]], [x[2], y[2], z[2]]]
def col(m, i): return [m[0][i], m[1][i], m[2][i]]

def rx(deg):
    c, s = math.cos(math.radians(deg)), math.sin(math.radians(deg))
    return [[1, 0, 0], [0, c, -s], [0, s, c]]
def ry(deg):
    c, s = math.cos(math.radians(deg)), math.sin(math.radians(deg))
    return [[c, 0, s], [0, 1, 0], [-s, 0, c]]
def rz(deg):
    c, s = math.cos(math.radians(deg)), math.sin(math.radians(deg))
    return [[c, -s, 0], [s, c, 0], [0, 0, 1]]

def orthonormalize(m):
    x, y = col(m, 0), col(m, 1)
    x = norm(x); z = norm(cross(x, y)); y = cross(z, x)
    return cols(x, y, z)

def quat_from_m3(m):
    """Unit quaternion [w, x, y, z] (Blender order, column-vector convention) for rotation matrix m."""
    m = orthonormalize(m)
    tr = m[0][0] + m[1][1] + m[2][2]
    if tr > 0:
        s = math.sqrt(tr + 1.0) * 2
        q = [0.25 * s, (m[2][1] - m[1][2]) / s, (m[0][2] - m[2][0]) / s, (m[1][0] - m[0][1]) / s]
    elif m[0][0] > m[1][1] and m[0][0] > m[2][2]:
        s = math.sqrt(1.0 + m[0][0] - m[1][1] - m[2][2]) * 2
        q = [(m[2][1] - m[1][2]) / s, 0.25 * s, (m[0][1] + m[1][0]) / s, (m[0][2] + m[2][0]) / s]
    elif m[1][1] > m[2][2]:
        s = math.sqrt(1.0 + m[1][1] - m[0][0] - m[2][2]) * 2
        q = [(m[0][2] - m[2][0]) / s, (m[0][1] + m[1][0]) / s, 0.25 * s, (m[1][2] + m[2][1]) / s]
    else:
        s = math.sqrt(1.0 + m[2][2] - m[0][0] - m[1][1]) * 2
        q = [(m[1][0] - m[0][1]) / s, (m[0][2] + m[2][0]) / s, (m[1][2] + m[2][1]) / s, 0.25 * s]
    n = math.sqrt(sum(c * c for c in q))
    return [c / n for c in q]

def m3_from_quat(q):
    w, x, y, z = q
    return [[1 - 2 * (y * y + z * z), 2 * (x * y - z * w), 2 * (x * z + y * w)],
            [2 * (x * y + z * w), 1 - 2 * (x * x + z * z), 2 * (y * z - x * w)],
            [2 * (x * z - y * w), 2 * (y * z + x * w), 1 - 2 * (x * x + y * y)]]

def quat_angle_deg(a, b):
    d = abs(sum(a[i] * b[i] for i in range(4)))
    return math.degrees(2 * math.acos(min(1.0, d)))

def quat_slerp(a, b, f):
    d = sum(a[i] * b[i] for i in range(4))
    if d < 0: b = [-c for c in b]; d = -d
    if d > 0.9995:
        q = [a[i] + (b[i] - a[i]) * f for i in range(4)]
    else:
        om = math.acos(d); s = math.sin(om)
        q = [a[i] * math.sin((1 - f) * om) / s + b[i] * math.sin(f * om) / s for i in range(4)]
    n = math.sqrt(sum(c * c for c in q))
    return [c / n for c in q]

# ---------------------------------------------------------------- 4x4 as (R 3x3, t vec3)
class Xf:
    __slots__ = ('r', 't')
    def __init__(self, r=None, t=None):
        self.r = r if r is not None else [row[:] for row in I3]
        self.t = t if t is not None else [0.0, 0.0, 0.0]
    @staticmethod
    def from_rowmajor(a):
        return Xf([[a[0], a[1], a[2]], [a[4], a[5], a[6]], [a[8], a[9], a[10]]], [a[3], a[7], a[11]])
    def __mul__(self, o):
        return Xf(m3mul(self.r, o.r), add(m3v(self.r, o.t), self.t))
    def apply(self, p): return add(m3v(self.r, p), self.t)


class Armature:
    def __init__(self, table=BIPED):
        self.local, self.parent, self.order = {}, {}, []
        for name, parent, m in table:
            self.local[name] = Xf.from_rowmajor(m)
            self.parent[name] = parent
            self.order.append(name)
        self.bind = {}
        for n in self.order:
            p = self.parent[n]
            self.bind[n] = (self.bind[p] * self.local[n]) if p else self.local[n]
