"""The space station of the orbital railgun event: a real model, not made of blocks, because one looks at it from close by.

    python3 tools/make_station.py

z is where it shoots, y is up, one unit is one block. Writes guns/station.bin: faces with four corners, a colour, a material,
whether they belong to the ring that turns, and how much of the sky each corner sees. Needs numpy and moderngl. Plates, seams and rivets are drawn by the shader core/station.
"""
import math
import random
import struct
from pathlib import Path

import numpy as np

OUT = Path(__file__).resolve().parent.parent / 'src/main/resources/assets/lockout'
# What a face is made of, the same numbers as in core/station.fsh
HULL, DARK, SOLAR, GOLD, GLOW, WINDOW, COPPER, BEACON, RADIATOR, PAINT, LAMP = range(11)
COLOR = {HULL: 'c9ccd2', DARK: '33363e', SOLAR: '16244e', GOLD: 'c8902c', GLOW: '52ff6a', WINDOW: 'ffd79a', COPPER: 'b8683a', BEACON: 'ff3020', RADIATOR: 'e4e7ec', PAINT: 'd87a1e', LAMP: 'e8f4ff'}
R = random.Random(7)


def rgb(h):
    return tuple(int(h[i:i + 2], 16) for i in (0, 2, 4))


def turn(axis, a):
    c, s = math.cos(a), math.sin(a)
    return np.array({'x': [[1, 0, 0], [0, c, -s], [0, s, c]], 'y': [[c, 0, s], [0, 1, 0], [-s, 0, c]], 'z': [[c, -s, 0], [s, c, 0], [0, 0, 1]]}[axis], float)


class Mesh:
    def __init__(self):
        self.faces, self.at, self.rot, self.ring = [], np.zeros(3), np.eye(3), 0

    def moved(self, at=(0, 0, 0), rot=np.eye(3)):
        """The same mesh, seen from another place."""
        m = Mesh()
        m.faces, m.ring = self.faces, self.ring
        m.at, m.rot = self.at + self.rot @ np.array(at, float), self.rot @ rot
        return m

    def quad(self, a, b, c, d, mat, color=None, shade=1.0):
        """Against the clock, seen from outside."""
        q = np.array([a, b, c, d], float) @ self.rot.T + self.at
        n = np.cross(q[2] - q[0], q[3] - q[1])
        if np.linalg.norm(n) < 1e-9:
            return
        col = np.clip(np.array(rgb(color or COLOR[mat]), float) * shade, 0, 255).astype(int)
        self.faces.append((q, tuple(col), mat, self.ring))

    def box(self, x0, y0, z0, x1, y1, z1, mat, color=None, bevel=0.0, shade=1.0):
        """With edges along z that are cut off."""
        b = bevel
        p = [(x1, y0), (x1, y1), (x0, y1), (x0, y0)] if b <= 0 else [(x1, y0 + b), (x1, y1 - b), (x1 - b, y1), (x0 + b, y1), (x0, y1 - b), (x0, y0 + b), (x0 + b, y0), (x1 - b, y0)]
        self.prism(p, z0, z1, mat, color, shade)

    def prism(self, p, z0, z1, mat, color=None, shade=1.0, end=1.0, caps=True):
        """@param p outline against the clock, seen from +z @param end how big it is at z1"""
        n = len(p)
        mid = np.mean(p, axis=0)
        q = [tuple(mid + (np.array(v) - mid) * end) for v in p]
        for i in range(n):
            j = (i + 1) % n
            self.quad((*p[i], z0), (*p[j], z0), (*q[j], z1), (*q[i], z1), mat, color, shade)
        if caps:
            for r, z, back in ((p, z0, True), (q, z1, False)):
                r = r[::-1] if back else r
                for i in range(1, n - 1, 2):
                    self.quad((*r[0], z), (*r[i], z), (*r[i + 1], z), (*r[min(i + 2, n - 1)], z), mat, color, shade)

    def tube(self, steps, mat, n=16, color=None, caps=(True, True), phase=0.5, shade=1.0):
        """@param steps (z, radius) from behind to the front, or with a material of its own as the third"""
        ring = lambda z, r: [(math.cos((k + phase) * 2 * math.pi / n) * r, math.sin((k + phase) * 2 * math.pi / n) * r, z) for k in range(n)]
        for a, b in zip(steps, steps[1:]):
            m = a[2] if len(a) > 2 else mat
            ra, rb = ring(*a[:2]), ring(*b[:2])
            for k in range(n):
                j = (k + 1) % n
                self.quad(ra[k], ra[j], rb[j], rb[k], m, color if m == mat else None, shade)
        for s, on, front in ((steps[0], caps[0], False), (steps[-1], caps[1], True)):
            if on and s[1] > 1e-6:
                r = ring(*s[:2])
                r = r if front else r[::-1]
                for i in range(1, n - 1, 2):
                    self.quad(r[0], r[i], r[i + 1], r[min(i + 2, n - 1)], mat, color, shade)

    def hoop(self, z0, z1, inner, outer, mat, n=24, inside=None, color=None, phase=0.5):
        """A flat ring with a hole."""
        def ring(z, r):
            return [(math.cos((k + phase) * 2 * math.pi / n) * r, math.sin((k + phase) * 2 * math.pi / n) * r, z) for k in range(n)]
        a, b, c, d = ring(z0, outer), ring(z1, outer), ring(z1, inner), ring(z0, inner)
        for k in range(n):
            j = (k + 1) % n
            self.quad(a[k], a[j], b[j], b[k], mat, color)
            self.quad(b[k], b[j], c[j], c[k], mat, color, 0.95)
            self.quad(c[k], c[j], d[j], d[k], inside if inside is not None else mat, color if inside is None else None)
            self.quad(d[k], d[j], a[j], a[k], mat, color, 0.95)

    def rod(self, a, b, r, mat, n=5, color=None):
        a, b = np.array(a, float), np.array(b, float)
        w = b - a
        length = np.linalg.norm(w)
        w /= length
        u = np.cross((0, 1, 0) if abs(w[1]) < 0.9 else (1, 0, 0), w)
        u /= np.linalg.norm(u)
        self.moved(a, np.stack([u, np.cross(w, u), w], 1)).tube([(0, r), (length, r)], mat, n, color, caps=(False, False))

    def truss(self, a, b, half, r, mat=DARK, step=None):
        """Lattice between two points: four beams and what holds them together."""
        a, b = np.array(a, float), np.array(b, float)
        w = b - a
        length = np.linalg.norm(w)
        w /= length
        u = np.cross((0, 1, 0) if abs(w[1]) < 0.9 else (1, 0, 0), w)
        u /= np.linalg.norm(u)
        m = self.moved(a, np.stack([u, np.cross(w, u), w], 1))
        c = [(half, half), (-half, half), (-half, -half), (half, -half)]
        for x, y in c:
            m.rod((x, y, 0), (x, y, length), r, mat)
        n = max(1, round(length / (step or half * 2)))
        for i in range(n):
            z0, z1 = length * i / n, length * (i + 1) / n
            for k in range(4):
                p, q = c[k], c[(k + 1) % 4]
                m.rod((*p, z0), (*q, z0), r * 0.7, mat, 4)
                m.rod((*(p if i % 2 else q), z0), (*(q if i % 2 else p), z1), r * 0.6, mat, 4)

    def greebles(self, x0, y0, z, x1, y1, count, high, mats=(HULL, DARK, DARK), small=0.6, big=2.4):
        """Boxes of machinery on a flat piece of the hull that looks to +z."""
        for _ in range(count):
            w, h = R.uniform(small, big), R.uniform(small, big)
            if w > x1 - x0 or h > y1 - y0:
                continue
            x, y, t, m = R.uniform(x0, x1 - w), R.uniform(y0, y1 - h), R.uniform(0.15, 1) * high, R.choice(mats)
            self.box(x, y, z - 0.05, x + w, y + h, z + t, m, shade=R.uniform(0.7, 1.05))
            if R.random() < 0.3:
                self.box(x + w * 0.25, y + h * 0.25, z + t, x + w * 0.75, y + h * 0.75, z + t + 0.25, R.choice((DARK, HULL, GOLD)))


def octagon(r, flat=0.42):
    c = r * flat
    return [(r, -c), (r, c), (c, r), (-c, r), (-r, c), (-r, -c), (-c, -r), (c, -r)]


def around(m, n, r, first=0.0):
    """n places around the axis; +z of each looks away from it, +y along the axis."""
    for k in range(n):
        a = first + k * 2 * math.pi / n
        out = np.array([math.cos(a), math.sin(a), 0])
        along = np.array([0, 0, 1.0])
        yield m.moved(out * r, np.stack([np.cross(along, out), along, out], 1))


def weapon(m):
    """Four rails around the axis, held by coils. Between them it glows."""
    z0, z1 = 22, 128
    for k in range(4):
        r = m.moved(rot=turn('z', math.pi / 4 + k * math.pi / 2))
        # One rail: a heavy beam of armour that gets thinner in steps
        parts = [(z0, 52, 7.6, 3.1), (52, 84, 7.0, 2.6), (84, 112, 6.4, 2.1), (112, z1, 5.9, 1.6)]
        for i, (a, b, far, wide) in enumerate(parts):
            r.moved((far, 0, 0)).box(-1.5, -wide, a, 2.2 + (3 - i) * 0.35, wide, b - 0.5, HULL if i % 2 == 0 else DARK, bevel=0.7, color='aeb3bd' if i % 2 == 0 else None)
            r.moved((far, 0, 0)).box(-1.1, -wide + 0.5, b - 0.6, 1.8, wide - 0.5, b + 0.1, DARK)
            # Light that runs along the inside, and a strip on the outside
            r.moved((far, 0, 0)).box(-1.85, -0.45, a + 0.6, -1.45, 0.45, b - 1, GLOW)
            top = far + 2.2 + (3 - i) * 0.35
            r.box(top - 0.1, -0.35, a + 3, top + 0.12, 0.35, b - 3, GLOW)
            for z in np.arange(a + 2, b - 3, 5.2):
                r.box(top - 0.1, 0.8, z, top + 0.55, wide - 0.8, z + 3.4, DARK, shade=1.3)
                r.box(top - 0.1, -wide + 0.8, z, top + 0.55, -0.8, z + 3.4, DARK, shade=1.3)
            for side in (1, -1):
                for z in np.arange(a + 1.5, b - 2, 3.1):
                    if R.random() < 0.75:
                        r.box(far - R.uniform(0.2, 1), side * wide - 0.25, z, far + R.uniform(0.6, 1.6), side * wide + 0.3, z + R.uniform(0.8, 2.4), R.choice((DARK, HULL, COPPER)), shade=R.uniform(0.7, 1.1))
        # The claw at the end leans inwards
        r.quad((6.6, -1.5, z1), (6.6, 1.5, z1), (3.4, 0.6, z1 + 9), (3.4, -0.6, z1 + 9), DARK)
        r.quad((4.4, 1.5, z1), (4.4, -1.5, z1), (2.8, -0.6, z1 + 9), (2.8, 0.6, z1 + 9), GLOW)
        r.quad((6.6, 1.5, z1), (4.4, 1.5, z1), (2.8, 0.6, z1 + 9), (3.4, 0.6, z1 + 9), DARK)
        r.quad((4.4, -1.5, z1), (6.6, -1.5, z1), (3.4, -0.6, z1 + 9), (2.8, -0.6, z1 + 9), DARK)
        r.quad((2.8, -0.6, z1 + 9), (3.4, -0.6, z1 + 9), (3.4, 0.6, z1 + 9), (2.8, 0.6, z1 + 9), LAMP)
    # Coils
    for i, z in enumerate((30, 40, 50, 60, 70, 80, 90, 100, 110, 120)):
        out = 11.6 - i * 0.32
        m.hoop(z, z + 2.6, out - 2.2, out, DARK, 24, inside=GLOW)
        m.hoop(z + 0.6, z + 2.0, out - 0.05, out + 0.5, COPPER, 24)
        for p in around(m, 8, out + 0.4, math.pi / 8):
            p.box(-0.9, z - 0.4, -0.4, 0.9, z + 3, 0.8, HULL if i % 2 else DARK, shade=0.9)
    # The core one looks at from behind and from the side
    m.tube([(20, 2.6), (22, 3.0), (24, 1.2), (126, 0.7)], GLOW, 10)


def reactor(m):
    """Between the rails and the rest: armour, capacitors, vents."""
    m.prism(octagon(15), -8, 14, HULL, 'b9bdc6')
    m.prism(octagon(15), 14, 21, DARK, end=0.72)
    m.prism(octagon(12.5), 21, 24, HULL, 'aeb3bd', end=0.9)
    m.prism(octagon(16.2), -4, -1, DARK)
    m.prism(octagon(16.2), 7, 10, DARK)
    m.prism(octagon(15.35), 2.2, 3.4, PAINT)
    for i, p in enumerate(around(m, 8, 15)):
        p.greebles(-4.6, -7, 0, 4.6, -4.4, 6, 1.0)
        p.greebles(-4.6, 10.4, 0, 4.6, 13.6, 6, 1.2)
        if i % 2 == 0:
            # Vents that glow from the inside
            p.box(-4, -0.6, 0, 4, 6.6, 0.9, DARK)
            for y in np.arange(0, 6.2, 1.25):
                p.box(-3.4, y, 0.85, 3.4, y + 0.55, 1.0, GLOW)
                p.box(-3.6, y + 0.6, 0.85, 3.6, y + 1.1, 1.7, DARK, shade=1.4)
        else:
            p.greebles(-4.6, -0.6, 0, 4.6, 6.6, 14, 1.4)
    # Capacitors like the cylinders of a revolver
    for p in around(m, 4, 19.5, math.pi / 4):
        q = p.moved(rot=turn('x', -math.pi / 2))
        q.tube([(-12, 1.6, DARK), (-11, 3.3), (-6, 3.3, DARK), (-5.6, 3.6, GLOW), (-4.8, 3.6, DARK), (-4.4, 3.3), (2, 3.3, DARK), (2.4, 3.6, GLOW), (3.2, 3.6, DARK), (3.6, 3.3), (9, 3.3, DARK), (10, 1.9), (13, 1.2)], HULL, 14, 'd5d8de')
        p.box(-1.2, -4, -5, 1.2, -2, -3, DARK)
        p.box(-1.2, 4, -5, 1.2, 6, -3, DARK)
        for s in (-1, 1):
            p.rod((s * 1.4, 10, 0), (s * 1.0, 16, -7.5), 0.45, COPPER)


def spine(m):
    """Modules one behind the other, as they were brought up."""
    n = 20
    m.tube([(-12, 7.5, DARK), (-10.5, 9.5), (-8, 11)], DARK, n)
    m.tube([(-34, 6.8, DARK), (-33, 8.4), (-14, 8.4, DARK), (-12, 6.8)], HULL, n, 'dcdfe4')
    m.tube([(-31.5, 8.7), (-30.5, 8.7)], DARK, n)
    m.tube([(-17, 8.7), (-16, 8.7)], PAINT, n)
    # Windows of the module, in two rows
    for z in (-27.5, -21.5):
        for p in around(m, n, 8.4 * math.cos(math.pi / n), 0):
            if R.random() < 0.6:
                p.box(-0.75, z, -0.05, 0.75, z + 1.6, 0.18, DARK)
                p.box(-0.5, z + 0.25, 0.1, 0.5, z + 1.35, 0.24, WINDOW)
    # Hub on which the ring turns
    m.tube([(-49, 7.5, DARK), (-47.5, 10.5), (-36.5, 10.5, DARK), (-35, 7.5)], DARK, 24, shade=1.35)
    m.tube([(-43, 10.75), (-41, 10.75)], GLOW, 24)
    m.tube([(-72, 5.6, DARK), (-70.5, 7.2), (-51, 7.2, DARK), (-49.5, 5.6)], HULL, n, 'd2d5db')
    for z in (-66, -58):
        m.tube([(z, 7.5), (z + 1, 7.5)], DARK, n)
    # Tanks in foil, strapped to the last module
    for p in around(m, 6, 11.2, 0):
        q = p.moved((0, 0, 0), turn('x', -math.pi / 2))
        q.tube([(51.5, 0.8), (53, 2.6), (54, 3.2), (66, 3.2), (67, 2.6), (68.5, 0.8)], GOLD, 12)
        for z in (55.5, 60, 64.5):
            q.tube([(z, 3.35), (z + 0.7, 3.35)], DARK, 12)
    # Pipes from the back to the weapon
    for k in range(6):
        a = k * math.pi / 3 + 0.26
        x, y = math.cos(a), math.sin(a)
        m.rod((x * 9.2, y * 9.2, -34), (x * 9.2, y * 9.2, -10), 0.5, COPPER if k % 2 else DARK, 6)
        m.rod((x * 7.9, y * 7.9, -71), (x * 7.9, y * 7.9, -50), 0.4, DARK, 6)


def ring(m):
    """People live in here. It turns, so that they can stand."""
    m = m.moved((0, 0, -42))
    m.ring = 1
    n, r = 30, 46
    step = 2 * math.pi / n
    for k in range(n):
        p = next(iter(around(m, 1, r, k * step)))
        half = math.tan(step / 2) * (r + 2.6)
        inner = math.tan(step / 2) * (r - 3.2)
        # A piece of the ring, wider outside than inside
        o = [(-half, 2.6), (half, 2.6), (inner, -3.2), (-inner, -3.2)]
        color = 'd9dce2' if k % 5 else 'aeb3bd'
        for a, b in ((0, 1), (2, 3)):
            (x0, z0), (x1, z1) = o[a], o[b]
            hi = 4.6
            lo = -4.6
            if a == 0:
                p.quad((x0, lo + 1, z0), (x1, lo + 1, z1), (x1, hi - 1, z1), (x0, hi - 1, z0), HULL, color)
            else:
                p.quad((x0, lo + 1, z0), (x1, lo + 1, z1), (x1, hi - 1, z1), (x0, hi - 1, z0), DARK, shade=1.5)
        mid_out, mid_in = math.tan(step / 2) * (r + 1.4), math.tan(step / 2) * (r - 2.2)
        for s in (1, -1):
            y0, y1 = s * 3.6, s * 4.6
            q = [((-half, y0, 2.6), (half, y0, 2.6), (mid_out, y1, 1.4), (-mid_out, y1, 1.4)), ((-mid_out, y1, 1.4), (mid_out, y1, 1.4), (mid_in, y1, -2.2), (-mid_in, y1, -2.2)), ((-mid_in, y1, -2.2), (mid_in, y1, -2.2), (inner, y0, -3.2), (-inner, y0, -3.2))]
            for i, f in enumerate(q):
                f = f if s > 0 else f[::-1]
                p.quad(*f, HULL if i != 1 else (DARK if k % 5 == 0 else HULL), None if i == 1 and k % 5 == 0 else color, 0.97)
            # Windows on the sides, most of them lit
            for x in (-2.9, -1.0, 0.9):
                if k % 5 and R.random() < 0.8:
                    w = [(x, y1 + s * 0.06, 0.6), (x + 1.3, y1 + s * 0.06, 0.6), (x + 1.3, y1 + s * 0.06, -0.8), (x, y1 + s * 0.06, -0.8)]
                    p.quad(*(w if s > 0 else w[::-1]), WINDOW, shade=R.uniform(0.6, 1))
        if k % 5 == 0:
            p.box(-3.4, -5.2, -3.6, 3.4, 5.2, 3.3, DARK, bevel=0.8, shade=1.25)
            p.box(-1, -1.2, 3.3, 1, 1.2, 3.7, BEACON if k % 10 == 0 else LAMP)
        else:
            p.greebles(-3.8, -3.2, 2.6, 3.8, 3.2, 5, 0.8, small=0.7, big=2.2)
    for k in range(6):
        a = k * 5 * step
        c, s = math.cos(a), math.sin(a)
        m.truss((c * 10, s * 10, 0), (c * 43, s * 43, 0), 1.5, 0.28, HULL)
        m.rod((c * 10, s * 10, 0), (c * 43, s * 43, 0), 0.8, HULL, 8, 'b9bdc6')
    m.ring = 0


def wings(m):
    """Solar panels: two masts, each with four sails on both sides."""
    m.tube([(-90, 3.2, DARK), (-89, 4.4), (-74, 4.4, DARK), (-72, 3.2)], HULL, 14, 'c4c8d0')
    for s in (1, -1):
        for z in (-86, -77):
            m.moved((0, 0, z)).tube([(-1.8, 5.2), (1.8, 5.2)], DARK, 14)
        m.truss((s * 4, 0, -82), (s * 118, 0, -82), 1.4, 0.26, HULL)
        for i in range(4):
            x = 24 + i * 25
            for up in (1, -1):
                q = m.moved((s * x, 0, -82), turn('x', math.pi / 2 - 0.32))
                y0, y1 = (3.0, 36) if up > 0 else (-36, -3.0)
                # Frame and cells. From behind they are the colour of copper foil.
                w = 10.6
                q.quad((-w, y0, 0.12), (w, y0, 0.12), (w, y1, 0.12), (-w, y1, 0.12), SOLAR)
                q.quad((w, y0, -0.12), (-w, y0, -0.12), (-w, y1, -0.12), (w, y1, -0.12), SOLAR)
                for X in (-w, 0, w):
                    q.box(X - 0.3, y0, -0.35, X + 0.3, y1, 0.35, HULL, '8b9099', shade=0.8)
                for Y in (y0, y1):
                    q.box(-w, Y - 0.35, -0.35, w, Y + 0.35, 0.35, HULL, '8b9099', shade=0.8)
                q.rod((0, 0, 0), (0, y0 if up > 0 else y1, 0), 0.5, DARK)
            m.moved((s * x, 0, -82)).box(-1.8, -2.2, -2.2, 1.8, 2.2, 2.2, DARK, bevel=0.5, shade=1.3)
        m.moved((s * 118, 0, -82)).box(-1, -1.6, -1.6, 1, 1.6, 1.6, BEACON)


def radiators(m):
    for s in (1, -1):
        q = m.moved((0, 0, 0), turn('z', math.pi / 2 * s))
        q.truss((9, 0, -61), (26, 0, -61), 1.0, 0.22)
        for i in range(5):
            x = 14 + i * 8.6
            q.quad((x, 0.12, -52), (x, 0.12, -72), (x + 8, 0.12, -72), (x + 8, 0.12, -52), RADIATOR)
            q.quad((x, -0.12, -72), (x, -0.12, -52), (x + 8, -0.12, -52), (x + 8, -0.12, -72), RADIATOR)
            q.box(x - 0.3, -0.35, -72, x, 0.35, -52, DARK)
        q.box(57.4, -0.35, -72, 57.8, 0.35, -52, DARK)


def antennas(m):
    # A big dish, looking home
    for at, tilt, size in (((13, 19, -24), 0.5, 7.5), ((-15, -18, -26), -0.6, 5.5)):
        q = m.moved(at, turn('x', tilt) @ turn('y', tilt * 0.8))
        n = 18
        prev = None
        for i in range(6):
            r = size * i / 5
            z = 0.07 * r * r
            ringp = [(math.cos(k * 2 * math.pi / n) * r, math.sin(k * 2 * math.pi / n) * r, z) for k in range(n)]
            if prev:
                for k in range(n):
                    j = (k + 1) % n
                    q.quad(prev[k], ringp[k], ringp[j], prev[j], HULL, 'e8eaee')
                    q.quad(prev[j], ringp[j], ringp[k], prev[k], DARK, shade=1.5)
            prev = ringp
        for k in range(3):
            a = k * 2 * math.pi / 3
            q.rod((math.cos(a) * size * 0.8, math.sin(a) * size * 0.8, size * size * 0.045), (0, 0, size * 0.85), 0.14, DARK, 4)
        q.box(-0.5, -0.5, size * 0.8, 0.5, 0.5, size * 0.95, GOLD)
        m.rod(np.array(at) * np.array([0.45, 0.45, 1]), at, 0.6, HULL, 6)
    for x, y, z, l in ((4, 9, -18, 26), (-6, 8, -20, 19), (5, -9, -30, 22), (-3, 9, -29, 12)):
        m.rod((x, y, z), (x * 1.2, y + math.copysign(l, y), z - 3), 0.16, HULL, 4)
        m.moved((x * 1.2, y + math.copysign(l, y), z - 3)).box(-0.35, -0.35, -0.35, 0.35, 0.35, 0.35, BEACON)


def engines(m):
    m.tube([(-98, 6.5, DARK), (-96, 8.8), (-91, 8.8, DARK), (-90, 6)], DARK, 16, shade=1.3)
    for p in [(0, 0)] + [(math.cos(k * math.pi / 3) * 6.2, math.sin(k * math.pi / 3) * 6.2) for k in range(6)]:
        q = m.moved((*p, -98))
        q.tube([(-7, 2.7, DARK), (-5, 2.1), (-2, 1.2), (0.5, 1.4)], DARK, 12, shade=1.5, caps=(False, False))
        q.tube([(-1.8, 1.1), (-6.9, 2.6)], COPPER, 12, caps=(False, False))
        q.tube([(-2.4, 1.05), (-2.2, 1.05)], GLOW, 12)
    for p in around(m, 4, 8.8, math.pi / 4):
        p.box(-1, -95.5, 0, 1, -92, 1.2, HULL)


def dock(m):
    """A small ship is visiting."""
    q = m.moved((0, -9, -24), turn('x', math.pi / 2))
    q.tube([(0, 2.6), (3, 2.6, DARK), (3.2, 3.1), (4, 3.1)], HULL, 14)
    q.tube([(4.2, 2.2, DARK), (5.5, 3.6), (13, 3.6), (13.4, 3.6, GOLD), (17, 3.6, DARK), (17.4, 2.2), (19, 2.6)], HULL, 14, 'eceef1')
    for s in (1, -1):
        q.quad((s * 3.6, 0.1, 9), (s * 15, 0.1, 9), (s * 15, 0.1, 13), (s * 3.6, 0.1, 13), SOLAR)
        q.quad((s * 3.6, -0.1, 13), (s * 15, -0.1, 13), (s * 15, -0.1, 9), (s * 3.6, -0.1, 9), SOLAR)


def build():
    m = Mesh()
    for part in (weapon, reactor, spine, ring, wings, radiators, antennas, engines, dock):
        before = len(m.faces)
        part(m)
        print(part.__name__, len(m.faces) - before, 'faces')
    return m


def shade(faces, directions=96, size=1400):
    """How much of the sky every corner sees. Looks at the station from many sides and asks each time which corners are visible."""
    import moderngl
    c = moderngl.create_standalone_context(backend='egl')
    corners = np.array([f[0] for f in faces], np.float32)
    normal = np.cross(corners[:, 2] - corners[:, 0], corners[:, 3] - corners[:, 1])
    normal /= np.linalg.norm(normal, axis=1, keepdims=True)
    # A little inside of the face and in front of it, so that neighbours do not count as walls
    middle = corners.mean(1, keepdims=True)
    probe = corners + (middle - corners) * 0.08 + normal[:, None] * 0.12
    program = c.program('#version 330\nuniform mat4 M; in vec3 p; void main() { gl_Position = M * vec4(p, 1.0); }', '#version 330\nvoid main() {}')
    v = c.vertex_array(program, [(c.buffer(corners[:, [0, 1, 2, 0, 2, 3]].tobytes()), '3f', 'p')])
    depth = c.depth_texture((size, size))
    frame = c.framebuffer(depth_attachment=depth)
    frame.use()
    c.enable(moderngl.DEPTH_TEST)
    seen, most = np.zeros(corners.shape[:2]), np.zeros(corners.shape[:2])
    far = np.abs(corners).max() * 1.8
    for i in range(directions):
        # Evenly spread over a ball
        y = 1 - 2 * (i + 0.5) / directions
        a = i * math.pi * (3 - math.sqrt(5))
        w = np.array([math.cos(a) * math.sqrt(1 - y * y), y, math.sin(a) * math.sqrt(1 - y * y)])
        u = np.cross((0, 1, 0) if abs(y) < 0.9 else (1, 0, 0), w)
        u /= np.linalg.norm(u)
        M = np.eye(4)
        M[:3, :3] = np.stack([u, np.cross(w, u), -w]) / far
        program['M'].write(M.T.astype(np.float32).tobytes())
        frame.clear(depth=1.0)
        v.render()
        z = np.frombuffer(depth.read(), np.float32).reshape(size, size)
        q = probe @ M[:3, :3].T * 0.5 + 0.5
        x, h = np.clip((q[..., 0] * size).astype(int), 0, size - 1), np.clip((q[..., 1] * size).astype(int), 0, size - 1)
        weight = np.maximum(0, normal @ w)[:, None]
        seen += weight * (q[..., 2] <= z[h, x] + 0.0006)
        most += weight
    return seen / np.maximum(most, 1e-6)


def main():
    m = build()
    light = np.clip(np.round(shade(m.faces) * 255), 0, 255).astype(int)
    (OUT / 'guns').mkdir(exist_ok=True)
    with open(OUT / 'guns/station.bin', 'wb') as f:
        f.write(struct.pack('>i', len(m.faces)))
        for (q, color, mat, ring_), sky in zip(m.faces, light):
            # In 128ths of a block
            f.write(struct.pack('>12h', *np.clip(np.round(q.ravel() * 128), -32767, 32767).astype(int)))
            f.write(struct.pack('>9B', *color, mat, ring_, *sky))
    print(len(m.faces), 'faces')


if __name__ == '__main__':
    main()
