"""Minimal NBT writer and a block grid that exports structure templates (.nbt, gzip, DataVersion 3955 = 1.21.1)."""
import gzip, struct

def _s(x):
    b = x.encode('utf-8'); return struct.pack('>H', len(b)) + b

TAG = {'byte': 1, 'short': 2, 'int': 3, 'long': 4, 'float': 5, 'double': 6, 'string': 8, 'list': 9, 'compound': 10, 'int_array': 11}

class T:
    """Typed NBT value: T('int', 3), T('list', ('double', [..])), T('compound', {...})."""
    def __init__(self, kind, v): self.kind, self.v = kind, v

def enc(t):
    k, v = t.kind, t.v
    if k == 'byte': return struct.pack('>b', v)
    if k == 'short': return struct.pack('>h', v)
    if k == 'int': return struct.pack('>i', v)
    if k == 'long': return struct.pack('>q', v)
    if k == 'float': return struct.pack('>f', v)
    if k == 'double': return struct.pack('>d', v)
    if k == 'string': return _s(v)
    if k == 'int_array': return struct.pack('>i', len(v)) + b''.join(struct.pack('>i', x) for x in v)
    if k == 'list':
        ek, items = v
        return bytes([TAG[ek] if items else 0]) + struct.pack('>i', len(items)) + b''.join(enc(T(ek, x)) if not isinstance(x, T) else enc(x) for x in items)
    if k == 'compound':
        out = b''
        for name, val in v.items():
            out += bytes([TAG[val.kind]]) + _s(name) + enc(val)
        return out + b'\x00'
    raise ValueError(k)

def auto(v):
    """Python -> NBT for block entity / entity data: str, int, float, bool, dict, list of same."""
    if isinstance(v, T): return v
    if isinstance(v, bool): return T('byte', 1 if v else 0)
    if isinstance(v, int): return T('int', v)
    if isinstance(v, float): return T('float', v)
    if isinstance(v, str): return T('string', v)
    if isinstance(v, dict): return T('compound', {k: auto(x) for k, x in v.items()})
    if isinstance(v, list):
        items = [auto(x) for x in v]
        return T('list', (items[0].kind if items else 'compound', items))
    raise TypeError(v)

class Grid:
    def __init__(self):
        self.b = {}      # (x,y,z) -> (name, props tuple, nbt dict or None)
        self.ents = []   # (x,y,z float, nbt dict)

    def set(self, x, y, z, name, nbt=None, **props):
        if ':' not in name: name = 'minecraft:' + name
        self.b[(x, y, z)] = (name, tuple(sorted((k, str(v).lower()) for k, v in props.items())), nbt)

    def get(self, x, y, z):
        v = self.b.get((x, y, z)); return v[0] if v else None

    def clear(self, x, y, z):
        self.b.pop((x, y, z), None)

    def fill(self, x0, y0, z0, x1, y1, z1, name, **props):
        for x in range(min(x0, x1), max(x0, x1) + 1):
            for y in range(min(y0, y1), max(y0, y1) + 1):
                for z in range(min(z0, z1), max(z0, z1) + 1):
                    self.set(x, y, z, name, **props)

    def entity(self, x, y, z, nbt):
        self.ents.append((x, y, z, nbt))

    def export(self, path, box=None, take=None, entities=True):
        """Writes the blocks inside box ((x0,y0,z0),(x1,y1,z1)) inclusive (all if None), relative to box min.
        take(x,y,z) -> bool filters further. Returns the min corner used."""
        keys = [k for k in self.b if (box is None or all(box[0][i] <= k[i] <= box[1][i] for i in range(3))) and (take is None or take(*k))]
        if box is None:
            mn = tuple(min(k[i] for k in keys) for i in range(3)); mx = tuple(max(k[i] for k in keys) for i in range(3))
        else:
            mn, mx = box
        size = [mx[i] - mn[i] + 1 for i in range(3)]
        pal, pidx, blocks = [], {}, []
        for k in sorted(keys, key=lambda k: (k[1], k[2], k[0])):
            name, props, nbt = self.b[k]
            key = (name, props)
            if key not in pidx:
                pidx[key] = len(pal)
                c = {'Name': T('string', name)}
                if props: c['Properties'] = T('compound', {a: T('string', v) for a, v in props})
                pal.append(T('compound', c))
            bc = {'pos': T('list', ('int', [k[0] - mn[0], k[1] - mn[1], k[2] - mn[2]])), 'state': T('int', pidx[key])}
            if nbt: bc['nbt'] = auto(nbt)
            blocks.append(T('compound', bc))
        ents = []
        for (x, y, z, nbt) in (self.ents if entities else []):
            if box is not None and not all(box[0][i] <= (x, y, z)[i] < box[1][i] + 1 for i in range(3)): continue
            rx, ry, rz = x - mn[0], y - mn[1], z - mn[2]
            ents.append(T('compound', {'pos': T('list', ('double', [float(rx), float(ry), float(rz)])),
                                       'blockPos': T('list', ('int', [int(rx // 1), int(ry // 1), int(rz // 1)])),
                                       'nbt': auto(nbt)}))
        root = T('compound', {'DataVersion': T('int', 3955), 'size': T('list', ('int', size)),
                              'palette': T('list', ('compound', pal)), 'blocks': T('list', ('compound', blocks)),
                              'entities': T('list', ('compound', ents))})
        with gzip.open(path, 'wb') as f:
            f.write(bytes([10]) + _s('') + enc(root))
        return mn, size, len(blocks)
