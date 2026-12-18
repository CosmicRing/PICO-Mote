"""Build MOTE's little reef and edible light. Python 3.9+, standard library only.

All sketches use millimetres, Y up and +Z towards the observer. Each GLB
contains one mesh, indexed by opaque material. No external assets or extensions.
"""
from collections import Counter
import json
from math import cos, sin, pi, sqrt
from pathlib import Path
from struct import pack, unpack_from, iter_unpack

ASSETS = Path(__file__).resolve().parents[1] / "app/src/main/assets"


def add(a, b):
    return tuple(x + y for x, y in zip(a, b))


def mul(a, f):
    return tuple(x * f for x in a)


def sub(a, b):
    return add(a, mul(b, -1))


def cross(a, b):
    x, y, z = a
    u, v, w = b
    return (y*w-z*v, z*u-x*w, x*v-y*u)


def unit(a):
    return mul(a, 1 / sqrt(sum(x*x for x in a)))


def lerp(a, b, t):
    return add(mul(a, 1-t), mul(b, t))


def bounds(points):
    cols = list(zip(*points))
    return tuple(map(min, cols)), tuple(map(max, cols))


class Surface:
    """One color family. Vertex tints add gradients across the enamel."""
    def __init__(self, name, base, glow, roughness):
        self.mat = {
            "name": name,
            "pbrMetallicRoughness": {
                "baseColorFactor": [*base, 1],
                "metallicFactor": 0.02,
                "roughnessFactor": roughness,
            },
            "emissiveFactor": glow,
        }
        self.p, self.c, self.f = [], [], []

    def v(self, point, tint):
        self.p.append(point)
        self.c.append(tuple(round(c*255) for c in tint)+(255,))
        return len(self.p)-1

    def connect(self, rows):
        # Rings run counterclockwise about the direction of growth.
        for lower, upper in zip(rows, rows[1:]):
            for i in range(max(len(lower), len(upper))):
                a, b = lower[i % len(lower)], lower[(i+1) % len(lower)]
                c, d = upper[i % len(upper)], upper[(i+1) % len(upper)]
                if a != b:
                    self.f.append((a, b, c))
                if c != d:
                    self.f.append((b, d, c))

    def pebble(self, center, radii, low, high, sides=10, steps=5, phase=0, irregular=False):
        rx, ry, rz = radii
        rows = [[self.v(add(center, (0, -ry, 0)), low)]]
        for j in range(1, steps):
            v = pi*(j/steps - .5)
            y = sin(v)
            row = []
            for i in range(sides):
                u = 2*pi*i/sides+phase
                r = cos(v)
                if irregular:
                    r *= 1 + .044*sin(3*u + phase) + .025*cos(5*u + phase)
                tint = lerp(low, high, (1+y)*.5)
                row.append(self.v(add(center, (rx*r*cos(u), ry*y, -rz*r*sin(u))), tint))
            rows.append(row)
        rows.append([self.v(add(center, (0, ry, 0)), high)])
        self.connect(rows)

    def sweep(self, knots, low, high, sides=6, blade=False, turn=0):
        # Tubular branches and folded ribbon-like leaves both end in closed tips.
        rows = []
        for j, (x, y, z, r) in enumerate(knots):
            p = x, y, z
            prev, nxt = knots[max(j-1, 0)][:3], knots[min(j+1, len(knots)-1)][:3]
            axis = unit(sub(nxt, prev))
            t = j/(len(knots)-1)
            angle = turn + (t*.76 if blade else 0)
            width = unit(cross(axis, (sin(angle), 0, cos(angle))))
            depth = cross(axis, width)
            tint = lerp(low, high, t)
            if r == 0:
                rows.append([self.v(p, tint)])
                continue
            row = []
            for i in range(sides):
                u = 2*pi*i/sides
                a = r*cos(u)
                b = r*sin(u)*(.29 if blade else 1)
                color = lerp(tint, high, .43*max(0, -sin(u))) if blade else tint
                row.append(self.v(add(p, add(mul(width, a), mul(depth, b))), color))
            rows.append(row)
        self.connect(rows)


def gold():
    return Surface("Sunlit plankton", (1, .84, .42), (.62, .193, .015), .23)


def reef():
    stone = Surface("Blue chalcedony", (.18, .42, .82), (.012, .021, .065), .35)
    kelp = Surface("Lagoon kelp", (.22, .96, .93), (.006, .155, .151), .4)
    coral = Surface("Peach staghorn", (1, .76, .51), (.34, .044, .021), .41)
    light = gold()
    dark, blue, pale = (.07, .035, .14), (.38, .41, .76), (.55, .94, 1)
    stone.pebble((0, 16, 0), (108, 16, 75), dark, blue, 18, 7, .7, True)
    stone.pebble((-14, 30, -8), (84, 13, 55), dark, blue, 16, 6, 1.1, True)
    stone.pebble((54, 29, -6), (49, 10, 43), dark, (.69, .66, .87), 12, 5, .2, True)
    chips = [
        (-76, 24, 24, 23, 9, 19), (80, 21, 28, 24, 8, 20),
        (-30, 29, 34, 33, 10, 18), (21, 25, 43, 32, 9, 23),
        (-64, 20, 45, 15, 6, 9), (-31, 20, 59, 20, 6, 10),
        (52, 32, 21, 16, 9, 12), (-49, 34, 24, 11, 6, 9),
        (6, 35, 25, 14, 8, 10), (41, 29, 52, 10, 6, 7),
    ]
    for i, (x, y, z, a, b, c) in enumerate(chips):
        stone.pebble((x,y,z), (a,b,c), dark, pale if i % 3 == 0 else blue, 9, 4, i, True)

    # Each branch is laid out in profile, with a small stagger along Z.
    trunk = [(0, 0), (-3, 12), (0, 23), (1, 37), (-2, 48), (1, 61)]
    branches = [
        (6.4, trunk),
        (4.8, [(-2, 14), (-11, 18), (-19, 25), (-20, 35), (-23, 44)]),
        (3.4, [(-19, 26), (-26, 27), (-32, 32), (-33, 38)]),
        (4.8, [(0, 23), (10, 26), (18, 33), (17, 43), (20, 51)]),
        (3.1, [(17, 35), (26, 37), (30, 44)]),
        (3.6, [(0, 40), (-9, 44), (-12, 54)]),
    ]

    def cluster(x, y, z, scale, flip, lean):
        for j, (radius, xy) in enumerate(branches):
            stem = []
            for i, (u, v) in enumerate(xy):
                stem.append((x+(u*flip+v*lean)*scale, y+v*scale,
                             z+(sin(v*.10)*3+u*.15*flip)*scale,
                             radius*scale*(1-.35*i/(len(xy)-1))))
            a,b,c,r = stem[0]
            stem.insert(0, (a,b-r*.78,c,0))
            a,b,c,r = stem[-1]
            stem.extend([(a, b+r*.72, c, r*.69), (a, b+r, c, 0)])
            coral.sweep(stem, (1,.056,.26), (1,.78,.53), sides=7 if not j else 6)

    cluster(-47, 36, -4, 1.05, 1, -.11)
    cluster(55, 29, 12, .68, -1, .20)

    # A fan of sea ribbons. Width is half the leaf's maximum span.
    for i, (x, y, z, height, lean, width, bend) in enumerate([
        (9,32,-28,60,14,12,-7), (1,34,-23,53,-16,10,6),
        (14,32,-22,46,29,10,3), (8,31,-16,40,-1,11,4),
        (-71,23,-16,43,-17,9,-6), (-68,26,-23,52,-7,8,6),
        (-79,23,0,29,-19,7,4), (69,25,-9,37,23,8,3),
        (72,27,-8,52,6,9,6), (52,27,-20,43,12,8,-3),
        (-21,29,26,29,8,7,-5), (-19,32,25,21,-11,6,2),
        (18,28,31,23,15,6,3), (19,28,30,26,3,6,-3),
    ]):
        stem=[]
        for j, span in enumerate([0, .4, .83, 1, .91, .57, 0]):
            t = j/6
            stem.append((x+lean*t+bend*sin(t*pi*1.5), y+height*t,
                         z+sin(i*2.1)*t*t*13, width*span))
        kelp.sweep(stem, (.02,.13,.38), (.76,1,.8), blade=True, turn=-.65+.2*(i%4))

    for x,y,z,r in [(-41,39,27,3.2), (-32,38,33,2.1), (10,44,23,3),
                    (53,40,25,3.5), (60,37,25,1.9), (-82,32,20,2.7)]:
        light.pebble((x,y,z),(r,r,r),(.96,.29,.09),(1,1,.58),7,4)
    return [stone,kelp,coral,light]


def food():
    shell = gold()
    fire = Surface("Glints", (1,1,.84), (.89,.71,.28), .32)
    shell.pebble((0,0,0), (17,17,17), (1,.14,.04), (1,.94,.48),16,10)
    # A warm pinpoint and a scattering of tiny drifting flecks.
    for center,radii in [
        ((-6.7,8.3,12.7),(2.9,3.2,1.9)), ((-1.5,10.1,13.3),(1,1,1)),
        ((-17,14,6),(1.2,2.6,1.2)), ((18,9,-9),(1.6,1.6,1.6)),
        ((12,-15,9),(.9,1.5,.9)), ((-18,-12,-7),(.9,.9,.9)),
    ]:
        fire.pebble(center,radii,(1,.69,.21),(1,1,.97),6,3)
    return [shell,fire]


def save(name, parts, target_mm=None):
    data = bytearray()
    gltf = {
        "asset":{"version":"2.0","generator":"MOTE / Reef sketchbook"},
        "scene":0, "scenes":[{"nodes":[0]}], "nodes":[{"name":name,"mesh":0}],
        "meshes":[{"name":name,"primitives":[]}], "bufferViews":[], "accessors":[],
        "materials":[s.mat for s in parts],
    }

    def accessor(values, fmt, shape, code, position=False):
        data.extend(bytes(-len(data)%4))
        view = {"buffer":0, "byteOffset":len(data), "target":34963 if code==5123 else 34962}
        block = b"".join(pack("<"+fmt, *v) for v in values)
        data.extend(block)
        view["byteLength"] = len(block)
        acc = {"bufferView":len(gltf["bufferViews"]),"type":shape,"componentType":code,"count":len(values)}
        if position:
            acc["min"], acc["max"] = bounds(iter_unpack("<3f",block))
        if code == 5121:
            acc["normalized"] = True
        gltf["bufferViews"].append(view)
        gltf["accessors"].append(acc)
        return len(gltf["accessors"])-1

    if target_mm:
        lo, hi = bounds(p for surface in parts for p in surface.p)
        offset = ((lo[0]+hi[0])/2,lo[1],(lo[2]+hi[2])/2)
        scale = [t/s for t,s in zip(target_mm, sub(hi,lo))]
    else:
        offset, scale = (0,0,0), (1,1,1)

    for k,s in enumerate(parts):
        pos = [tuple(a*b/1000 for a,b in zip(sub(p,offset),scale)) for p in s.p]
        normals = [(0,0,0)]*len(pos)
        for a,b,c in s.f:
            n = unit(cross(sub(pos[b],pos[a]),sub(pos[c],pos[a])))
            for idx in (a,b,c):
                normals[idx] = add(normals[idx], n)
        attrs = {"POSITION":accessor(pos,"3f","VEC3",5126,True),
                 "NORMAL":accessor(list(map(unit,normals)),"3f","VEC3",5126),
                 "COLOR_0":accessor(s.c,"4B","VEC4",5121)}
        ind = accessor([(i,) for face in s.f for i in face],"H","SCALAR",5123)
        gltf["meshes"][0]["primitives"].append({"attributes":attrs,"indices":ind,"material":k})
    data.extend(bytes(-len(data)%4))
    gltf["buffers"] = [{"byteLength":len(data)}]
    doc = json.dumps(gltf, separators=(",",":")).encode()
    doc += b" "*(-len(doc)%4)
    raw = (pack("<4sII",b"glTF",2,28+len(doc)+len(data)) + pack("<I4s",len(doc),b"JSON") +
           doc + pack("<I4s",len(data),b"BIN\0") + data)
    check(name,raw)
    ASSETS.mkdir(parents=True,exist_ok=True)
    (ASSETS/(name+".glb")).write_bytes(raw)


def check(name, raw):
    assert unpack_from("<4sII",raw) == (b"glTF",2,len(raw))
    size, kind = unpack_from("<I4s",raw,12)
    assert kind == b"JSON"
    d = json.loads(raw[20:20+size])
    data = raw[28+size:]
    assert unpack_from("<I4s",raw,20+size) == (len(data),b"BIN\0")
    assert len(data) == d["buffers"][0]["byteLength"]

    def read(i,fmt):
        a = d["accessors"][i]
        view = d["bufferViews"][a["bufferView"]]
        start = view["byteOffset"]
        assert start%4==0 and start+view["byteLength"]<=len(data)
        items = list(iter_unpack("<"+fmt,data[start:start+view["byteLength"]]))
        assert len(items)==a["count"]
        return items

    total = []
    triangles = 0
    for k,prim in enumerate(d["meshes"][0]["primitives"]):
        att = prim["attributes"]
        p = read(att["POSITION"],"3f")
        ns = read(att["NORMAL"],"3f")
        assert len(p) == len(ns) == len(read(att["COLOR_0"],"4B"))
        assert all(abs(sum(x*x for x in n)-1)<1e-5 for n in ns)
        ix=[a for a, in read(prim["indices"],"H")]
        assert max(ix)<len(p) and len(ix)%3==0
        edges=Counter()
        for a,b,c in zip(ix[::3],ix[1::3],ix[2::3]):
            unit(cross(sub(p[b],p[a]),sub(p[c],p[a])))
            edges.update([(a,b),(b,c),(c,a)])
        assert all(edges[b,a] == count == 1 for (a,b),count in edges.items())
        total.extend(p)
        triangles += len(ix)//3
        if name=="food" and k==0:
            assert all(abs(sum(x*x for x in v)-.017**2)<1e-9 for v in p)
    lo, hi = (tuple(round(v*1000,3) for v in row) for row in bounds(total))
    if name=="reef":
        assert lo == (-115,0,-80) and hi == (115,105,80)
    print(name,len(raw),"bytes,",len(total),"vertices,",triangles,"triangles, mm",lo,hi)


if __name__=="__main__":
    save("reef",reef(),(230,105,160))
    save("food",food())
