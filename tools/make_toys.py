"""Builds the 3D models and textures of the Lucky Pillars items out of boxes. The front of every model looks north.

Usage: python3 tools/make_toys.py [preview.png]
"""
import json, math, os, random, sys
import numpy as np
from PIL import Image, ImageDraw

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.dirname(os.path.abspath(__file__)) + '/../src/main/resources/assets/lockout/'
DENSITY = 2  # pixels per model unit

# --------------------------------------------------------------------- colors and surfaces


def rgb(h):
    return tuple(int(h[i:i + 2], 16) for i in (0, 2, 4))


def shade(color, amount):
    """Darker shades drift towards violet, lighter ones towards warm yellow."""
    target = np.array((30, 18, 58) if amount < 0 else (255, 246, 214), float)
    return tuple(int(v) for v in np.array(color, float) * (1 - abs(amount)) + target * abs(amount))


class Mat:
    def __init__(self, color, kind='plain', second=None, alpha=255, glow=0, art=None, edge=1.0):
        self.color, self.kind, self.alpha, self.glow = rgb(color), kind, alpha, glow
        self.second = rgb(second) if second else None
        self.art, self.edge = art, edge
        self.key = (color, kind, second, alpha, glow, art, edge)


def paint(mat, w, h, side):
    """One face as RGBA."""
    rnd = random.Random(repr((mat.key, w, h, side)))
    out = np.zeros((h, w, 4), np.uint8)
    for y in range(h):
        for x in range(w):
            base, a = mat.color, 0.0
            k, alpha = mat.kind, mat.alpha
            n = rnd.random()
            if k == 'plain':
                a = (n - 0.5) * 0.10 + (0.06 if y < h / 3 else -0.06 if y > h * 0.75 else 0)
            elif k == 'metal':
                a = 0.22 * math.cos((x * 0.9 + y * 0.55) * 0.55) + (n - 0.5) * 0.05
                if (x + y) % 11 == 3: a += 0.22
            elif k == 'wood':
                along, across = (x, y) if w >= h else (y, x)
                a = -0.22 if (across + (along // 5) % 2) % 4 == 0 and n > 0.2 else (n - 0.5) * 0.16
            elif k == 'cloth':
                a = 0.07 if (x + y) % 2 else -0.05
                a += (n - 0.5) * 0.06
            elif k == 'burlap':
                a = 0.10 if (x // 1 + y) % 2 else -0.12
                if n > 0.9: a -= 0.12
            elif k == 'fur':
                a = -0.18 if n > 0.78 else 0.12 if n < 0.2 else 0
            elif k == 'stone':
                a = -0.2 if n > 0.82 else 0.14 if n < 0.16 else (n - 0.5) * 0.08
            elif k == 'brick':
                row = y // 3
                a = -0.34 if y % 3 == 2 or (x + row * 3) % 6 == 5 else (n - 0.5) * 0.12
            elif k == 'stripes':
                if (x // 2) % 2: base = mat.second
                a = (n - 0.5) * 0.06
            elif k == 'rows':
                if (y // 2) % 2: base = mat.second
                a = (n - 0.5) * 0.08
            elif k == 'diagonal':
                if ((x + y) // 3) % 2: base = mat.second
            elif k == 'checks':
                if (x // 2 + y // 2) % 2: base = mat.second
            elif k == 'spots':
                if n > 0.86: base = mat.second
                a = (n - 0.5) * 0.06
            elif k == 'halves':
                if x >= w / 2: base = mat.second
            elif k == 'glow':
                d = max(abs(x + 0.5 - w / 2) / max(w, 1), abs(y + 0.5 - h / 2) / max(h, 1)) * 2
                a = 0.55 * (1 - d) - 0.05 + (n - 0.5) * 0.08
            elif k == 'swirl':
                dx, dy = x + 0.5 - w / 2, y + 0.5 - h / 2
                t = math.sin(math.atan2(dy, dx) * 2 + math.hypot(dx, dy) * 0.9)
                if t > 0.2 and mat.second: base = mat.second
                a = 0.25 * t + 0.35 * max(0, 1 - math.hypot(dx, dy) / 3)
            elif k == 'glass':
                border = x == 0 or y == 0 or x == w - 1 or y == h - 1
                a = 0.35 if border else 0.75 if (x + y) in (w // 3 + 1, w // 3 + 2) else 0
                alpha = min(255, mat.alpha + (110 if border or a > 0.6 else 0))
            elif k == 'mirror':
                a = 0.75 if (x + y * 0.8) % 14 < 2.4 else 0.45 if (x + y * 0.8) % 14 < 4 else -0.12 * y / max(1, h)
            if mat.edge and k not in ('glass', 'glow', 'swirl') and w > 2 and h > 2:
                e = mat.edge
                if y == 0: a += 0.16 * e
                elif x == 0: a += 0.08 * e
                if y == h - 1: a -= 0.2 * e
                elif x == w - 1: a -= 0.12 * e
            out[y, x] = (*shade(base, max(-0.9, min(0.9, a))), alpha)
    return out


INK = {
    'k': '14101f', 'K': '2b2440', 'w': 'ffffff', 'W': 'dfe3ea', 'g': '9298a3', 'G': '5b606c', 'r': 'd8323a', 'R': '8c1a2a', 'o': 'ff8a2b', 'y': 'ffd23d',
    'Y': 'fff3ae', 'e': '53d15a', 'E': '1f7d3a', 'c': '5cf2ff', 'C': '1a93b8', 'b': '3f77e8', 'B': '1f3a8c', 'p': 'ff8fc4', 'P': 'c23a86',
    'v': 'a964f0', 'V': '5b2a99', 'n': '8a5a34', 'N': '4d2d1a', 't': 'e6d2a4', 'T': 'b89a66',
}


def stamp(face, art):
    rows = [r for r in art.strip('\n').split('\n')]
    h, w = len(rows), max(map(len, rows))
    top, left = (face.shape[0] - h) // 2, (face.shape[1] - w) // 2
    for y, row in enumerate(rows):
        for x, c in enumerate(row):
            if c in '. ': continue
            if 0 <= y + top < face.shape[0] and 0 <= x + left < face.shape[1]: face[y + top, x + left] = (*rgb(INK[c]), 255)


# --------------------------------------------------------------------- boxes

SIDES = {'n': 'north', 's': 'south', 'e': 'east', 'w': 'west', 'u': 'up', 'd': 'down'}


class Box:
    def __init__(self, a, b, mat, rot=(0, 0, 0), origin=None, art=None, glow=None, skip=''):
        self.a = [min(p, q) for p, q in zip(a, b)]
        self.b = [max(p, q) for p, q in zip(a, b)]
        self.mat, self.rot, self.art, self.skip = mat, rot, art or {}, skip
        self.origin = origin or [(p + q) / 2 for p, q in zip(self.a, self.b)]
        self.glow = mat.glow if glow is None else glow

    def size(self, side):
        d = [q - p for p, q in zip(self.a, self.b)]
        w, h = {'n': (d[0], d[1]), 's': (d[0], d[1]), 'e': (d[2], d[1]), 'w': (d[2], d[1]), 'u': (d[0], d[2]), 'd': (d[0], d[2])}[side]
        return max(1, round(w * DENSITY)), max(1, round(h * DENSITY))

    def corners(self, side):
        """Top left, top right, bottom right, bottom left as seen from outside."""
        x1, y1, z1 = self.a
        x2, y2, z2 = self.b
        return {'n': [(x2, y2, z1), (x1, y2, z1), (x1, y1, z1), (x2, y1, z1)], 's': [(x1, y2, z2), (x2, y2, z2), (x2, y1, z2), (x1, y1, z2)],
                'e': [(x2, y2, z2), (x2, y2, z1), (x2, y1, z1), (x2, y1, z2)], 'w': [(x1, y2, z1), (x1, y2, z2), (x1, y1, z2), (x1, y1, z1)],
                'u': [(x1, y2, z1), (x2, y2, z1), (x2, y2, z2), (x1, y2, z2)], 'd': [(x1, y1, z2), (x2, y1, z2), (x2, y1, z1), (x1, y1, z1)]}[side]


def turn(rot):
    x, y, z = (math.radians(v) for v in rot)
    rx = np.array([[1, 0, 0], [0, math.cos(x), -math.sin(x)], [0, math.sin(x), math.cos(x)]])
    ry = np.array([[math.cos(y), 0, math.sin(y)], [0, 1, 0], [-math.sin(y), 0, math.cos(y)]])
    rz = np.array([[math.cos(z), -math.sin(z), 0], [math.sin(z), math.cos(z), 0], [0, 0, 1]])
    return rz @ ry @ rx


class Model:
    def __init__(self, hold='thing'):
        self.boxes, self.hold = [], hold

    def box(self, x1, y1, z1, x2, y2, z2, mat, rx=0, ry=0, rz=0, at=None, art=None, glow=None, skip=''):
        self.boxes.append(Box((x1, y1, z1), (x2, y2, z2), mat, (rx, ry, rz), at, art, glow, skip))
        return self

    def mid(self, x, y, z, w, h, d, mat, **more):
        """A box around its middle."""
        return self.box(x - w / 2, y - h / 2, z - d / 2, x + w / 2, y + h / 2, z + d / 2, mat, **more)

    def disc(self, x, y, z, r, thick, mat, axis='y', art=None, start=0):
        """An octagon out of four crossed boxes. The hair's breadth between them keeps the surfaces from flickering."""
        side = r * 2 * math.tan(math.pi / 8)
        for i in range(4):
            t = thick - i * 0.03
            size = {'y': (r * 2, t, side), 'z': (r * 2, side, t), 'x': (t, r * 2, side)}[axis]
            self.mid(x, y, z, *size, mat, **{'r' + axis: 45 * i + start}, art=art if i == 0 else None)
        return self

    def hoop(self, x, y, z, r, wide, thick, mat, axis='y', n=8, tilt=(0, 0, 0), part=None, start=0):
        """A ring of single boxes, or only the part of it that is listed."""
        side = 2 * r * math.tan(math.pi / n) * 1.04
        for i in part or range(n):
            a = 360 / n * i + start
            m = turn(tilt) @ turn({'y': (0, a, 0), 'z': (0, 0, a), 'x': (a, 0, 0)}[axis])
            off = m @ np.array({'y': (0, 0, -r), 'z': (0, r, 0), 'x': (0, r, 0)}[axis])
            size = {'y': (side, wide, thick), 'z': (side, thick, wide), 'x': (wide, thick, side)}[axis]
            ry = math.degrees(math.asin(max(-1, min(1, -m[2, 0]))))
            rx = math.degrees(math.atan2(m[2, 1], m[2, 2]))
            rz = math.degrees(math.atan2(m[1, 0], m[0, 0]))
            self.mid(x + off[0], y + off[1], z + off[2], *size, mat, rx=rx, ry=ry, rz=rz)
        return self

    def ball(self, x, y, z, r, mat, squash=1.0, art=None):
        for w, h, d in ((1, .6, .6), (.6, 1, .6), (.6, .6, 1), (.86, .86, .42), (.86, .42, .86), (.42, .86, .86), (.8, .74, .74)):
            self.mid(x, y, z, 2 * r * w, 2 * r * h * squash, 2 * r * d, mat, art=art if d == 1 else None)
        return self

    def mirror(self, *args, **more):
        """The box and its twin on the other side of x = 8."""
        x1, y1, z1, x2, y2, z2, mat = args
        self.box(*args, **more)
        twin = dict(more)
        for k in ('ry', 'rz'):
            if k in twin: twin[k] = -twin[k]
        if twin.get('at'): twin['at'] = (16 - twin['at'][0], *twin['at'][1:])
        return self.box(16 - x2, y1, z1, 16 - x1, y2, z2, mat, **twin)


# Where a model sits in the hand, in the inventory and on the ground.
DISPLAYS = {
    'thing': {'gui': ([26, 218, 0], [0, 0, 0], 0.72), 'fixed': ([0, 180, 0], [0, 0, 0], 0.7), 'ground': ([0, 0, 0], [0, 3, 0], 0.45), 'head': ([0, 0, 0], [0, 12, 0], 1),
              'thirdperson_righthand': ([70, 45, 0], [0, 2.5, 0], 0.42), 'firstperson_righthand': ([4, 205, 0], [0.5, 2.5, 0], 0.36)},
    'gun': {'gui': ([20, 130, 12], [0, 0, 0], 0.8), 'fixed': ([0, 90, 0], [0, 0, 0], 0.85), 'ground': ([0, 0, 0], [0, 3, 0], 0.5), 'head': ([0, 0, 0], [0, 12, 0], 1),
            'thirdperson_righthand': ([0, 0, 0], [0, 1.5, -2], 0.7), 'firstperson_righthand': ([0, -4, 0], [1, 3, -1], 0.6)},
    'fist': {'gui': ([22, 215, -8], [0, 0, 0], 0.8), 'fixed': ([0, 180, 0], [0, 0, 0], 0.8), 'ground': ([0, 0, 0], [0, 3, 0], 0.5), 'head': ([0, 0, 0], [0, 12, 0], 1),
             'thirdperson_righthand': ([0, 0, 0], [0, 0, 0], 0.62), 'firstperson_righthand': ([-6, 12, 0], [0.5, 3, -1.5], 0.48)},
    'flat': {'gui': ([10, 200, 4], [0, 0, 0], 0.85), 'fixed': ([0, 180, 0], [0, 0, 0], 0.85), 'ground': ([0, 0, 0], [0, 3, 0], 0.5), 'head': ([0, 0, 0], [0, 12, 0], 1),
             'thirdperson_righthand': ([75, 180, 0], [0, 3, 0.5], 0.55), 'firstperson_righthand': ([0, 200, 0], [0.5, 3.5, 0], 0.42)},
}

MODELS = {}


def model(hold='thing'):
    def add(f):
        m = Model(hold)
        f(m)
        MODELS[f.__name__] = m
        return f
    return add


# --------------------------------------------------------------------- atlas and files


def pack(m, name):
    faces, places = {}, {}
    for i, b in enumerate(m.boxes):
        for side in SIDES:
            if side in b.skip: continue
            w, h = b.size(side)
            art = b.art.get(side) or b.art.get('*')
            key = (b.mat.key, w, h, side if side in 'ud' else 'x', art)
            if key not in faces:
                face = paint(b.mat, w, h, 'x' if side not in 'ud' else side)
                if b.mat.art: stamp(face, b.mat.art)
                if art: stamp(face, art)
                faces[key] = face
            places[i, side] = key
    order = sorted(faces, key=lambda k: (-faces[k].shape[0], -faces[k].shape[1]))
    size = 32
    while True:
        spot, x, y, high, fits = {}, 0, 0, 0, True
        for key in order:
            h, w = faces[key].shape[:2]
            if x + w > size: x, y, high = 0, y + high, 0
            if w > size or y + h > size:
                fits = False
                break
            spot[key] = (x, y)
            x, high = x + w, max(high, h)
        if fits: break
        size *= 2
    if size > 256: print('  big atlas', name, size)
    image = np.zeros((size, size, 4), np.uint8)
    for key, (x, y) in spot.items():
        h, w = faces[key].shape[:2]
        image[y:y + h, x:x + w] = faces[key]
    return image, {k: (*spot[v], *faces[v].shape[1::-1]) for k, v in places.items()}


def write(name, m):
    image, uv = pack(m, name)
    size = image.shape[0]
    elements = []
    r = lambda v: round(float(v), 4)
    for i, b in enumerate(m.boxes):
        assert all(-16 <= v <= 32 for v in b.a + b.b), name
        e = {'from': [r(v) for v in b.a], 'to': [r(v) for v in b.b]}
        if any(b.rot): e['rotation'] = {'origin': [r(v) for v in b.origin], **{k: r(v) for k, v in zip('xyz', b.rot)}}
        if b.glow: e['light_emission'] = b.glow
        e['faces'] = {}
        for side, full in SIDES.items():
            if (i, side) not in uv: continue
            x, y, w, h = uv[i, side]
            e['faces'][full] = {'uv': [r(v * 16 / size) for v in (x, y, x + w, y + h)], 'texture': '#0'}
        elements.append(e)
    display = {}
    for where, (rot, move, scale) in DISPLAYS[m.hold].items():
        display[where] = {'rotation': rot, 'translation': move, 'scale': [scale] * 3}
    for hand in ('thirdperson', 'firstperson'):
        d = display[hand + '_righthand']
        display[hand + '_lefthand'] = d
    out = {'textures': {'0': f'lockout:item/toy/{name}', 'particle': f'lockout:item/toy/{name}'}, 'elements': elements, 'display': display}
    os.makedirs(ASSETS + 'textures/item/toy', exist_ok=True)
    os.makedirs(ASSETS + 'models/item/toy', exist_ok=True)
    Image.fromarray(image).save(ASSETS + f'textures/item/toy/{name}.png')
    with open(ASSETS + f'models/item/toy/{name}.json', 'w') as f: json.dump(out, f, separators=(',', ':'))
    with open(ASSETS + f'items/{name}.json', 'w') as f: json.dump({'model': {'type': 'minecraft:model', 'model': f'lockout:item/toy/{name}'}}, f, indent='\t')
    return image, uv


def render(m, image, uv, px, view):
    """A rough picture of how the item looks in the inventory, to check shapes without starting the game."""
    ss = 2
    n = px * ss
    canvas, depth = np.zeros((n, n, 4)), np.full((n, n), -1e9)
    # The game turns displays around x last.
    v = turn((view[0], 0, 0)) @ turn((0, view[1], 0)) @ turn((0, 0, view[2]))
    light = np.array((0.35, 0.85, 0.45))
    clear = []
    for i, b in enumerate(m.boxes):
        q = turn(b.rot)
        o = np.array(b.origin)
        for side in SIDES:
            if (i, side) not in uv: continue
            c = [v @ ((q @ (np.array(p) - o) + o) - 8) for p in b.corners(side)]
            right, down = c[1] - c[0], c[3] - c[0]
            normal = np.cross(down, right)
            length = np.linalg.norm(normal)
            if length < 1e-9 or normal[2] <= 0: continue
            lit = 1 if b.glow else 0.55 + 0.45 * max(0, float(normal @ light / length))
            x, y, w, h = uv[i, side]
            scale = n / 18
            nu, nv = max(2, int(np.linalg.norm(right) * scale * 1.5)), max(2, int(np.linalg.norm(down) * scale * 1.5))
            u, t = np.meshgrid((np.arange(nu) + .5) / nu, (np.arange(nv) + .5) / nv)
            p = c[0] + u[..., None] * right + t[..., None] * down
            tex = image[y + (t * h).astype(int), x + (u * w).astype(int)].astype(float)
            sx, sy = (n / 2 + p[..., 0] * scale).astype(int), (n / 2 - p[..., 1] * scale).astype(int)
            ok = (sx >= 0) & (sx < n) & (sy >= 0) & (sy < n)
            sx, sy, z, tex = sx[ok], sy[ok], p[..., 2][ok], tex[ok]
            if not len(z): continue
            tex[:, :3] *= lit
            if tex[:, 3].min() < 250:
                clear.append((z.mean(), sx, sy, z, tex))
                continue
            order = np.argsort(z)
            sx, sy, z, tex = sx[order], sy[order], z[order], tex[order]
            near = z >= depth[sy, sx]
            canvas[sy[near], sx[near]] = tex[near]
            depth[sy[near], sx[near]] = z[near]
    for _, sx, sy, z, tex in sorted(clear, key=lambda c: c[0]):
        near = z >= depth[sy, sx]
        sx, sy, tex = sx[near], sy[near], tex[near]
        _, one = np.unique(sy * n + sx, return_index=True)
        sx, sy, tex = sx[one], sy[one], tex[one]
        a = tex[:, 3:] / 255
        old = canvas[sy, sx]
        canvas[sy, sx, :3] = old[:, :3] * (1 - a) + tex[:, :3] * a
        canvas[sy, sx, 3] = np.maximum(old[:, 3], tex[:, 3])
    return Image.fromarray(canvas.clip(0, 255).astype(np.uint8)).resize((px, px), Image.BOX)


def boots():
    """How the spring boots look on somebody's feet."""
    image = Image.new('RGBA', (64, 32))
    d = ImageDraw.Draw(image)
    d.rectangle((0, 26, 15, 31), rgb('3f9e4d'))
    d.rectangle((0, 25, 15, 25), rgb('f4f1e6'))
    d.rectangle((0, 31, 15, 31), rgb('2f3240'))
    d.rectangle((8, 16, 11, 19), rgb('d23a35'))
    d.rectangle((9, 17, 10, 18), rgb('c9ced8'))
    for x in (0, 8): d.rectangle((x + 1, 27, x + 2, 29), rgb('f2b632'))
    d.rectangle((4, 29, 7, 30), rgb('c9ced8'))
    d.rectangle((5, 27, 6, 28), rgb('c9ced8'))
    d.rectangle((12, 26, 15, 30), rgb('6d7583'))
    d.rectangle((13, 29, 14, 30), rgb('c9ced8'))
    os.makedirs(ASSETS + 'textures/entity/equipment/humanoid', exist_ok=True)
    os.makedirs(ASSETS + 'equipment', exist_ok=True)
    image.save(ASSETS + 'textures/entity/equipment/humanoid/spring.png')
    with open(ASSETS + 'equipment/spring.json', 'w') as f: f.write('{\n\t"layers": {\n\t\t"humanoid": [{"texture": "lockout:spring"}]\n\t}\n}\n')


def main():
    boots()
    import toy_shapes  # noqa: F401  fills MODELS
    preview = sys.argv[1] if len(sys.argv) > 1 else None
    only = sys.argv[2].split(',') if len(sys.argv) > 2 else list(toy_shapes.MODELS)
    cols, px = 9, 128 if len(only) > 12 else 256
    if len(only) <= 12: cols = 4
    sheet = Image.new('RGBA', (cols * px, -(-len(only) // cols) * px), (72, 78, 92, 255))
    for i, name in enumerate(only):
        m = toy_shapes.MODELS[name]
        image, uv = write(name, m)
        if preview:
            icon = render(m, image, uv, px, toy_shapes.DISPLAYS[m.hold]['gui'][0])
            sheet.alpha_composite(icon, (i % cols * px, i // cols * px))
    if preview: sheet.save(preview)
    print(len(only), 'models')


if __name__ == '__main__':
    main()
