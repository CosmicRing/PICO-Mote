"""Build Mote, a freshwater star ray. Run with Python 3.11, NumPy and Pillow.

The modelling functions use millimetres. The writer emits metres, +Y up, +Z
toward the viewer. Translation-only nodes give the app stable local pivots.
"""
import io
import json
from pathlib import Path
import struct

import numpy as np
from numpy import cos, sin, pi, exp, sqrt
from PIL import Image

DEST = Path(__file__).resolve().parents[1] / "app/src/main/assets/mote.glb"
SIZE = 1024
ATLAS = np.zeros((SIZE, SIZE, 3), np.uint8)
PANELS = {
    "pearl": (0, 0, 1024, 512), "wing": (0, 512, 512, 512),
    "eyes": (512, 512, 256, 256), "amber": (768, 512, 256, 256),
    "tail": (512, 768, 512, 128), "fin": (512, 896, 256, 128),
    "gold": (768, 896, 128, 128), "glint": (896, 896, 128, 128),
}


def xyz(x, y, z):
    return np.stack(np.broadcast_arrays(x, y, z), axis=-1)


def unit(v):
    return v / np.maximum(np.linalg.norm(v, axis=-1, keepdims=True), 1e-14)


def grid(nx, ny):
    return np.meshgrid(np.linspace(0, 1, nx + 1), np.linspace(0, 1, ny + 1))


def ramp(t, *stops):
    keys, colors = zip(*stops)
    return xyz(*(np.interp(t, keys, line) for line in zip(*colors)))


def tint(rgb, color, strength):
    return rgb + (color - rgb) * np.clip(strength, 0, 1)[..., None]


def dab(x, y, cx, cy, rx, ry, sharp=1):
    return exp(-(((x - cx) / rx) ** 2 + ((y - cy) / ry) ** 2) ** sharp)


def sphere(u, v):
    a, b = (u - .5) * 2*pi, (v - .5) * pi
    return xyz(cos(b)*sin(a), sin(b), cos(b)*cos(a))


def head(u, v):
    x, y, z = np.moveaxis(sphere(u, v), -1, 0)
    return xyz(94.45*x*(1 - .115*y - .06*y*y), 80*y, 78*z*(1 - .045*y))


def skin_z(x, y):
    h = y / 80
    r = x / (94.45 * (1 - .115*h - .06*h*h))
    return 78 * (1 - .045*h) * sqrt(np.maximum(0, 1 - h*h - r*r))


def paint(panel):
    # Eight-texel dilation on each side protects the atlas from mip bleed.
    x, y, w, h = PANELS[panel]
    u, v = grid(w - 17, h - 17)
    rgb = panel_paint(panel, u, v)
    ATLAS[y:y+h, x:x+w] = np.pad(
        np.clip(rgb + .5, 0, 255).astype(np.uint8), ((8, 8), (8, 8), (0, 0)), "edge")


def panel_paint(panel, u, v):
    if panel == "pearl":
        x, y, z = np.moveaxis(head(u, v), -1, 0)
        front = np.clip(z / 28, 0, 1)
        rgb = ramp(y, (-80, (71, 181, 193)), (-64, (134, 230, 224)),
                   (-37, (220, 255, 249)), (-8, (253, 255, 246)),
                   (37, (255, 250, 224)), (80, (173, 244, 227)))
        back = np.clip(-z / 38, 0, 1)
        rgb = tint(rgb, (46, 202, 205), .7 * (1-front) * (1 - (y/80)**4))
        rgb = tint(rgb, (8, 142, 170), .8*back*dab(x, y, 0, -25, 85, 45))
        for i in range(7):
            cx, cy = 25+i*8, 35-1.16*i*i
            r = 2.3 + 1.05*cos(i*2.4)
            rgb = tint(rgb, (201, 255, 244), .85*back*dab(abs(x), y, cx, cy, r, r, 2))
        rgb = tint(rgb, (154, 255, 236), .65*back*dab(x, y+.004*x*x, 0, 13, 68, 2.5))
        rgb = tint(rgb, (255, 255, 249), .82 * dab(x, y, -15, 34, 58, 45)*front)
        rgb = tint(rgb, (234, 255, 255), .68 * dab(y, x, -62 + .0017*x*x, 0, 2, 95)*front)
        rgb = tint(rgb, (255, 180, 68), .65 * dab(x, y, 0, 43, 26, 18)*front)
        # The blush belongs to the skin, so it stays put during a blink.
        xx = abs(x)
        rgb = tint(rgb, (255, 128, 103), .87*dab(xx, y, 63, -34, 16, 9)*front)
        for cx, cy, r in [(57, -35, 1.5), (64, -36, 2.1), (70, -33, 1.3)]:
            rgb = tint(rgb, (255, 255, 247), dab(xx, y, cx, cy, r, r, 3)*front)
        for cx, cy, r in [(26, 39, 1.5), (33, 46, 2.1), (39, 40, .95)]:
            rgb = tint(rgb, (255, 164, 37), dab(xx, y, cx, cy, r, r, 3)*front)
        return rgb
    if panel == "eyes":
        x, y, z = np.moveaxis(sphere(u, v), -1, 0)
        r = sqrt(x*x + y*y)
        rgb = ramp(y, (-1, (6, 21, 55)), (-.87, (21, 192, 226)), (-.72, (38, 85, 165)),
                   (-.28, (9, 18, 59)), (.5, (9, 16, 46)), (1, (28, 58, 94)))
        rgb = tint(rgb, (3, 6, 34), dab(x, y, 0, .12, .76, .78, 4))
        rgb = tint(rgb, (82, 131, 198), .45 * dab(x, y, -.27, .54, .76, .33, 2))
        rgb = tint(rgb, (125, 255, 253), .9*exp(-((r-.81)/.032)**2)*np.clip(-2*y, 0, 1))
        rgb = tint(rgb, (7, 13, 40), np.clip((r-.895)*19, 0, 1))
        return tint(rgb, (108, 255, 252), dab(x, y, .27, .66, .092, .085, 3))
    if panel == "wing":
        a = (v - .5)*2*pi
        t = .5 + .5*cos(a)
        rgb = ramp(t, (0, (30, 83, 141)), (.22, (9, 133, 166)), (.5, (0, 192, 198)),
                   (.85, (26, 229, 208)), (1, (161, 255, 227)))
        rgb = tint(rgb, (0, 98, 143), .52 * exp(-((u-.07)/.25)**2))
        for i, lane in enumerate([.09, .24, .4, .57, .75]):
            curve = lane + .22 * u**2 * (1-lane) - .035*sin(pi*u)
            stripe = exp(-((t-curve)/(.009+.007*i))**2)
            rgb = tint(rgb, (119, 255, 238), stripe*(.25+.32*u))
        for i in range(14):
            cx = .27 + .047*i
            cy = .83 - .12*sin(4*cx) + .034*cos(i*1.9)
            r = .010 + .004*cos(i*2.5)
            rgb = tint(rgb, (230, 255, 244), dab(u, t, cx, cy, r, r*1.6, 2))
        for i in range(9):
            cx = .31 + .066*i
            cy = .26 + .38*cx**2 + .047*sin(i*2)
            rgb = tint(rgb, (111, 253, 251), dab(u, t, cx, cy, .008, .012, 2))
        rgb = tint(rgb, (175, 255, 244), .94*exp(-((t-.012)/.009)**2))
        return tint(rgb, (254, 255, 234), .92*exp(-((t-1)/.018)**2) + .94*u**12)
    if panel == "amber":
        rgb = ramp(v, (0, (236, 82, 7)), (.4, (255, 142, 6)),
                   (.77, (255, 193, 38)), (1, (255, 228, 103)))
        return tint(rgb, (255, 241, 147), .9*dab(u, v, .34, .66, .24, .22))
    if panel == "tail":
        rgb = ramp(u, (0, (13, 136, 165)), (.32, (34, 216, 205)),
                   (.65, (110, 241, 208)), (1, (255, 164, 26)))
        rgb = tint(rgb, (233, 255, 244), .64*exp(-((v-.42)/.12)**2))
        return tint(rgb, (255, 245, 143), .9*exp(-(sin(pi*12*u)/.18)**2))
    if panel == "fin":
        return ramp(v, (0, (132, 255, 243)), (.4, (1, 210, 204)), (1, (8, 105, 142)))
    if panel == "gold":
        return ramp(v, (0, (255, 104, 4)), (.5, (255, 183, 16)), (1, (255, 244, 133)))
    return xyz(255+0*u, 255, 244)


class Part:
    def __init__(self, name, pivot=(0, 0, 0), glow=.44, rough=.48):
        self.name, self.pivot = name, np.asarray(pivot)
        self.glow, self.rough = glow, rough
        self.points, self.uv, self.tris = [], [], []
        self.count = 0

    def surface(self, points, panel, u, v):
        # Closed parametric shell. Weld shading normals across longitude seams
        # but keep the UVs split. Choose outward winding even on mirrored fins.
        rows, cols, _ = points.shape
        p = points.reshape(-1, 3)
        a = np.arange(len(p)).reshape(rows, cols)[:-1, :-1].ravel()
        f = np.concatenate((xyz(a, a+1, a+cols), xyz(a+cols, a+1, a+cols+1)))
        A, B, C = p[f].transpose(1, 0, 2)
        n = np.cross(B-A, C-A)
        valid = np.linalg.norm(n, axis=1) > 1e-6
        if (A*n).sum() < 0:
            f = f[:, ::-1]
        self.tris.append(f[valid] + self.count)
        self.points.append(p)
        x, y, w, h = PANELS[panel]
        self.uv.append(np.stack((x+8.5+u*(w-17), y+8.5+v*(h-17)), -1).reshape(-1, 2)/SIZE)
        self.count += len(p)

    def ball(self, center, scale, panel, n=14, yaw=0):
        u, v = grid(n, n//2)
        p = sphere(u, v)*scale
        x, y, z = np.moveaxis(p, -1, 0)
        self.surface(center + xyz(cos(yaw)*x+sin(yaw)*z, y, cos(yaw)*z-sin(yaw)*x), panel, u, v)

    def arrays(self):
        p = np.concatenate(self.points)
        f = np.concatenate(self.tris)
        A, B, C = p[f].transpose(1, 0, 2)
        face = np.cross(B-A, C-A)
        _, keys = np.unique(p.round(6), axis=0, return_inverse=True)
        keys = keys.ravel()
        normal = np.zeros_like(p)
        for i in f.T:
            np.add.at(normal, keys[i], face)
        n = unit(normal[keys])
        assert np.isfinite(p).all() and np.all(np.linalg.norm(n, axis=-1) > .99)
        return (p-self.pivot)/1000, n, np.concatenate(self.uv), f


def body():
    part = Part("Body")
    u, v = grid(64, 40)
    part.surface(head(u, v), "pearl", u, v)
    for sign in (-1, 1):
        u, v = grid(24, 20)
        x, y, z = np.moveaxis(sphere(u, v), -1, 0)
        # Paired pelvic fins lean back under the rounded cheeks.
        p = xyz(sign*(62 - 17*y + 17*x), -72 + 26*y, -14 + 21*y + 10*z)
        part.surface(p, "fin", u, v)
    return part


def eye(sign, side):
    center = np.array([sign*44, -9, skin_z(44, -9)])
    part = Part("Eye"+side, center, .33, .24)
    yaw = sign*.34
    part.ball(center, (22, 25, 12), "eyes", 40, yaw)
    for x, y, r in [(-7, 8.8, 5.55), (8, -5.4, 2.68), (3.6, -12, 1.04)]:
        z = 12*sqrt(1-(x/22)**2-(y/25)**2)
        pt = center + [x*cos(yaw)+z*sin(yaw), y, z*cos(yaw)-x*sin(yaw)]
        part.ball(pt, (r, r, r*.53), "glint", 16, yaw)
    return part


def heart():
    part = Part("Heart", (0, 43, skin_z(0, 43)), .82, .32)
    u, v = grid(64, 22)
    a, b = u*2*pi, (v-.5)*pi
    x = 19*(.96*sin(a)**3 + .04*sin(a))*cos(b)
    y = 43 + 1.085*(13*cos(a)-5*cos(2*a)-2*cos(3*a)-cos(4*a)+2)*cos(b)
    z = skin_z(x, y) + 1.7 + 5.8*sin(b)
    part.surface(xyz(x, y, z), "amber", .5+x/40, .5+(y-43)/35)
    for x, y, r in [(-8.5, 50, 2.7), (-12.8, 47.5, 1.18), (8, 48, 1.52)]:
        part.ball((x, y, skin_z(x, y)+5.5), (r, r, r), "glint")
    return part


def wing(sign, side):
    part = Part("Wing"+side, (sign*68, -3, -18), .46, .39)
    u, v = grid(44, 32)
    # Sweep a biconvex airfoil from the shoulder to a rolled, tapered tip.
    s = .5 - .5*cos(pi*u)
    a = (v-.5)*2*pi
    chord = sqrt(np.clip(1-s**3.35, 0, 1)) * (1 - .33*s)
    chord *= sqrt(1-np.maximum(0, 1-s/.29)**2) * (1+.46*s**6)
    y0 = -6 - 18*s + 58*s*s + 68*s**5
    z0 = -21 + 15*exp(-14*s*s) - 44*s*s + 12*sin(pi*s)
    x = sign*(52+163*s)
    y = y0 + chord*(55*cos(a)-11*sin(a))
    z = z0 + chord*(55*cos(a)+13*sin(a))
    part.surface(xyz(x, y, z), "wing", s, v)
    return part


def tail_path(t):
    # Two tangent-continuous cubic arcs rise behind the skull, then curl left.
    control = np.array([[0, 12, -55], [15, 26, -134], [80, 86, -179],
                        [43, 136, -163], [6, 186, -147], [-53, 92, -128],
                        [-89, 132, -110]], dtype=float)
    i = np.where(t < .5, 0, 3)
    a = np.where(t < .5, 2*t, 2*t-1)[..., None]
    b = 1-a
    return (b**3*control[i] + 3*b*b*a*control[i+1] +
            3*b*a*a*control[i+2] + a**3*control[i+3])


def tail():
    part = Part("Tail", (0, 12, -55), .68, .37)
    u, v = grid(96, 14)
    c = tail_path(u)
    tangent = unit(tail_path(u+.0001) - tail_path(u-.0001))
    along = unit(np.cross(tangent, [0, 0, 1]))
    outward = np.cross(along, tangent)
    a = (v-.5)*2*pi
    radius = (3+9*(1-u)**2) * (1-.092*cos(24*pi*u))
    radius[:, [0, -1]] = 0
    p = c + (radius*sin(a))[..., None]*along + (radius*cos(a))[..., None]*outward
    part.surface(p, "tail", u, v)
    for i in range(4, 13):
        t = i/12
        center = tail_path(np.array(t))
        r = 4 if i != 12 else 7.2
        if i != 12:
            center[2] += 3 + 8*(1-t)**2
        part.ball(center, (r, r, r), "gold", 16)
        part.ball(center+[-.16*r, .24*r, .79*r], (.45*r, .45*r, .3*r), "glint", 12)
    return part


def export(parts):
    for name in PANELS:
        paint(name)
    png = io.BytesIO()
    Image.fromarray(ATLAS).save(png, "PNG")
    data = bytearray()
    doc = dict(asset=dict(version="2.0", generator="Mote"), scene=0,
               scenes=[dict(nodes=[0])], nodes=[dict(name="Mote", children=[])],
               meshes=[], materials=[], accessors=[], bufferViews=[],
               textures=[dict(source=0, sampler=0)], samplers=[dict(magFilter=9729, minFilter=9987)])

    def view(raw, target=None):
        entry = dict(buffer=0, byteOffset=len(data), byteLength=len(raw))
        if target:
            entry["target"] = target
        doc["bufferViews"].append(entry)
        data.extend(raw)
        data.extend(bytes(-len(data) % 4))
        return len(doc["bufferViews"])-1

    def accessor(array, kind):
        index = kind == "SCALAR"
        a = array.astype("<u2" if index else "<f4")
        item = dict(bufferView=view(a.tobytes(), 34963 if index else 34962),
                    componentType=5123 if index else 5126, count=len(a), type=kind)
        if kind == "VEC3":
            item.update(min=a.min(axis=0).tolist(), max=a.max(axis=0).tolist())
        doc["accessors"].append(item)
        return len(doc["accessors"])-1

    doc["images"] = [dict(bufferView=view(png.getvalue()), mimeType="image/png")]
    bounds = []
    for part in parts:
        p, n, uv, f = part.arrays()
        assert len(p) <= 65535 and f.max() < len(p) and uv.min() >= 0 and uv.max() <= 1
        attrs = dict(POSITION=accessor(p, "VEC3"), NORMAL=accessor(n, "VEC3"),
                     TEXCOORD_0=accessor(uv, "VEC2"))
        mat = dict(name=part.name+"Silk", emissiveTexture=dict(index=0),
                   emissiveFactor=[part.glow]*3, pbrMetallicRoughness=dict(
                       baseColorTexture=dict(index=0), metallicFactor=0, roughnessFactor=part.rough))
        doc["materials"].append(mat)
        primitive = dict(attributes=attrs, indices=accessor(f.ravel(), "SCALAR"),
                         material=len(doc["materials"])-1)
        doc["nodes"][0]["children"].append(len(doc["nodes"]))
        doc["nodes"].append(dict(name=part.name, mesh=len(doc["meshes"]),
                                 translation=(part.pivot/1000).tolist()))
        doc["meshes"].append(dict(name=part.name+"Mesh", primitives=[primitive]))
        world = p*1000+part.pivot
        print(part.name, len(f), "triangles, mm", world.min(0).round(2), world.max(0).round(2))
        bounds.append(world)
    points = np.concatenate(bounds)
    assert np.isclose(np.ptp(points[:, 0]), 430) and np.ptp(points[:, 1]) <= 300
    assert points[:, 2].min() >= -210 and points[:, 1].max() <= 200
    doc["buffers"] = [dict(byteLength=len(data))]
    meta = json.dumps(doc, separators=(",", ":")).encode()
    meta += b" "*(-len(meta) % 4)
    out = struct.pack("<4sIII4s", b"glTF", 2, 28+len(meta)+len(data), len(meta), b"JSON")
    out += meta + struct.pack("<I4s", len(data), b"BIN\0") + data
    DEST.write_bytes(out)
    print("Wrote", DEST, len(out), "bytes")


if __name__ == "__main__":
    export([body(), wing(-1, "L"), wing(1, "R"), eye(-1, "L"), eye(1, "R"),
            heart(), tail()])
