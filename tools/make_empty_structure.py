"""Writes data/jjkcraft/structure/empty.nbt: a 5x3x5 GameTest template with a stone floor."""
import gzip, struct, sys

def s(x): b = x.encode(); return struct.pack('>H', len(b)) + b
def tag(t, name, payload): return bytes([t]) + s(name) + payload
def i32(v): return struct.pack('>i', v)
def compound(items): return b''.join(items) + b'\x00'
def lst(t, elems): return bytes([t]) + i32(len(elems)) + b''.join(elems)

blocks = []
for x in range(5):
    for z in range(5):
        blocks.append(compound([tag(9, 'pos', lst(3, [i32(x), i32(0), i32(z)])), tag(3, 'state', i32(1))]))
root = compound([
    tag(3, 'DataVersion', i32(3955)),
    tag(9, 'size', lst(3, [i32(5), i32(3), i32(5)])),
    tag(9, 'palette', lst(10, [compound([tag(8, 'Name', s('minecraft:air'))]),
                               compound([tag(8, 'Name', s('minecraft:stone'))])])),
    tag(9, 'blocks', lst(10, blocks)),
    tag(9, 'entities', lst(10, [])),
])
data = tag(10, '', root)
with gzip.open(sys.argv[1], 'wb') as f:
    f.write(data)
