"""The rifle of the sniper event: real faces instead of boxes, with bevelled edges and eight-sided tubes.

    python3 tools/make_sniper.py [folder for a preview]

z is where it shoots, y is up, x is left, 16 units to a block. The origin is the hand at the grip. Parts that move on their
own are written down where they sit in the finished rifle, the game knows the joints. Writes guns/sniper.bin (faces with
their colour), the picture for the inventory and the one for the scope.
"""
import math
import random
import struct
import sys
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw

OUT = Path(__file__).resolve().parent.parent / 'src/main/resources/assets/lockout'
OLIVE, OLIVE_DARK, BLACK, METAL, STEEL, BRIGHT = '8b8a68', '6c6b50', '232429', '35363d', '55575f', '9a9ca5'
HOLE, RUBBER, BRASS, COPPER, RED = '0b0b0d', '1a1a1d', 'c99a3a', 'b8683a', 'c8322a'
# Heights of the bore and of the middle of the scope
BORE, SIGHT = 2.5, 7.0

LETTERS = {'R': '##. #.# ##. #.# #.#', 'M': '#...# ##.## #.#.# #...# #...#', 'B': '##. #.# ##. #.# ##.', 'Z': '### ..# .#. #.. ###', '-': '... ... ### ... ...',
           '3': '### ..# .## ..# ###', '8': '### #.# ### #.# ###'}


def rgb(h):
    return np.array([int(h[i:i + 2], 16) for i in (0, 2, 4)], float)


class Part:
    def __init__(self, name, seed):
        self.name, self.faces, self.r = name, [], random.Random(seed)

    def quad(self, a, b, c, d, color, shade=1.0, glow=False):
        """Seen from outside the corners run against the clock."""
        a, b, c, d = (np.array(p, float) for p in (a, b, c, d))
        n = np.cross(c - a, d - b)
        size = np.linalg.norm(n)
        if size < 1e-9:
            return
        n /= size
        # A little light from above is painted on, so that edges stay visible in any light.
        f = 1 if glow else shade * (1 + 0.13 * n[1] + self.r.uniform(-0.03, 0.03))
        self.faces.append((np.clip(rgb(color) * f, 0, 255), glow, np.array([a, b, c, d])))

    def ring(self, rings, colors, caps=(True, True), edge=1.0):
        """A tube through rings of points, each running left around the way from the first to the last."""
        n = len(rings[0])
        for i in range(len(rings) - 1):
            for k in range(n):
                a, b, c, d = rings[i][k], rings[i][(k + 1) % n], rings[i + 1][(k + 1) % n], rings[i + 1][k]
                self.quad(a, b, c, d, colors[i] if isinstance(colors, (list, tuple)) else colors, edge if k % 2 else 1)
        for end, on in zip((0, -1), caps):
            if not on:
                continue
            r = rings[end] if end else rings[0][::-1]
            mid = np.mean(r, axis=0)
            for k in range(0, n, 2):
                self.quad(mid, r[k], r[(k + 1) % n], r[(k + 2) % n], (colors[0 if end == 0 else -1] if isinstance(colors, (list, tuple)) else colors), 0.92)

    def tube(self, steps, color, y=0.0, x=0.0, n=8, axis='z', caps=(True, True), turn=0.5, edge=1.06, at=(0, 0)):
        """@param steps (place along the axis, radius) one after the other @param at the middle in the two other directions for x and y tubes"""
        rings = []
        for z, r in steps:
            r /= math.cos(math.pi / n)
            ring = []
            for k in range(n):
                a = (k + turn) * 2 * math.pi / n
                u, v = math.cos(a) * r, math.sin(a) * r
                ring.append({'z': (x + u, y + v, z), 'x': (z, at[0] + u, at[1] + v), 'y': (at[0] + v, z, at[1] + u)}[axis])
            rings.append(ring)
        self.ring(rings, color, caps, edge)

    def hollow(self, z0, z1, outer, inner, deep, color, y, n, front):
        """The open end of a tube: a rim, and a dark hole behind it."""
        def ring(z, r):
            r /= math.cos(math.pi / n)
            return [(math.cos((k + 0.5) * 2 * math.pi / n) * r, y + math.sin((k + 0.5) * 2 * math.pi / n) * r, z) for k in range(n)]
        a, b, c = ring(z1, outer), ring(z1, inner), ring(z1 - deep if front else z1 + deep, inner)
        for k in range(n):
            j = (k + 1) % n
            if front:
                self.quad(a[k], a[j], b[j], b[k], color, 1.15)
                self.quad(b[k], b[j], c[j], c[k], BLACK, 0.7)
            else:
                self.quad(a[j], a[k], b[k], b[j], color, 1.15)
                self.quad(b[j], b[k], c[k], c[j], BLACK, 0.7)

    def box(self, x0, y0, z0, x1, y1, z1, color, bevel=0.0, taper=0.0):
        """A box whose long edges along z are cut off."""
        b = bevel
        if b <= 0:
            ring = lambda z: [(x1, y0, z), (x1, y1, z), (x0, y1, z), (x0, y0, z)]
        else:
            ring = lambda z: [(x1 - b, y0, z), (x1, y0 + b, z), (x1, y1 - b, z), (x1 - b, y1, z), (x0 + b, y1, z), (x0, y1 - b, z), (x0, y0 + b, z), (x0 + b, y0, z)]
        rings = [ring(z0), ring(z1)]
        if taper:
            mid = np.array([(x0 + x1) / 2, (y0 + y1) / 2, 0])
            small = lambda r, z: [tuple((np.array(p) - mid) * np.array([1 - taper, 1 - taper, 0]) + mid + np.array([0, 0, z])) for p in r]
            rings = [small(rings[0], z0)] + [ring(z0 + 0.25), ring(z1 - 0.25)] + [small(rings[1], z1)]
        self.ring(rings, color, edge=1.0)

    def both(self, x0, y0, z0, x1, y1, z1, color, **k):
        self.box(x0, y0, z0, x1, y1, z1, color, **k)
        self.box(-x1, y0, z0, -x0, y1, z1, color, **k)

    def plate(self, outline, half, bevel, color, rim=1.12):
        """A shape seen from the side, (z, y), made as thick as said, with its edges cut off."""
        p = [np.array(q, float) for q in outline]
        area = sum(a[0] * b[1] - b[0] * a[1] for a, b in zip(p, p[1:] + p[:1]))
        if area < 0:
            p = p[::-1]
        n = len(p)
        inner = []
        for i in range(n):
            a, b, c = p[i - 1], p[i], p[(i + 1) % n]
            u, v = (b - a) / np.linalg.norm(b - a), (c - b) / np.linalg.norm(c - b)
            m, o = np.array([-u[1], u[0]]), np.array([-v[1], v[0]])
            inner.append(b + (m + o) * bevel / max(0.35, 1 + m @ o))
        P = lambda q, x: (x, q[1], q[0])
        for i in range(n):
            j = (i + 1) % n
            # Around the outside, then the cut edges. Seen from the left z runs to the left.
            self.quad(P(p[j], -half + bevel), P(p[i], -half + bevel), P(p[i], half - bevel), P(p[j], half - bevel), color, 1.03)
            self.quad(P(p[j], half - bevel), P(p[i], half - bevel), P(inner[i], half), P(inner[j], half), color, rim)
            self.quad(P(p[i], -half + bevel), P(p[j], -half + bevel), P(inner[j], -half), P(inner[i], -half), color, rim)
        shade = self.r.uniform(0.98, 1.02)
        for a, b, c in ears(inner):
            # All triangles of one side have to look like one piece.
            keep, self.r = self.r, random.Random(1)
            self.tri(P(a, half), P(b, half), P(c, half), color, shade, (1, 0, 0))
            self.tri(P(a, -half), P(b, -half), P(c, -half), color, shade, (-1, 0, 0))
            self.r = keep

    def tri(self, a, b, c, color, shade, out):
        a, b, c = (np.array(p, float) for p in (a, b, c))
        if np.cross(b - a, c - a) @ np.array(out, float) < 0:
            b, c = c, b
        self.quad(a, b, c, c, color, shade)

    def decal(self, points, x, color, shade=1.0):
        """A flat mark on both sides, (z, y)."""
        for s in (1, -1):
            for a, b, c in ears([np.array(p, float) for p in points]):
                self.tri((s * x, a[1], a[0]), (s * x, b[1], b[0]), (s * x, c[1], c[0]), color, shade, (s, 0, 0))

    def rod(self, a, b, r, color, n=6):
        a, b = np.array(a, float), np.array(b, float)
        w = (b - a) / np.linalg.norm(b - a)
        u = np.cross(w, (0, 1, 0) if abs(w[1]) < 0.9 else (1, 0, 0))
        u /= np.linalg.norm(u)
        v = np.cross(w, u)
        ring = lambda m: [tuple(m + (u * math.cos(k * 2 * math.pi / n) + v * math.sin(k * 2 * math.pi / n)) * r) for k in range(n)]
        self.ring([ring(a), ring(b)], color, edge=1.05)


def ears(points):
    """Cuts any shape without holes into triangles."""
    p = list(points)
    if sum(a[0] * b[1] - b[0] * a[1] for a, b in zip(p, p[1:] + p[:1])) < 0:
        p = p[::-1]
    side = lambda a, b, c: (b[0] - a[0]) * (c[1] - a[1]) - (b[1] - a[1]) * (c[0] - a[0])
    out = []
    while len(p) > 3:
        for i in range(len(p)):
            a, b, c = p[i - 1], p[i], p[(i + 1) % len(p)]
            if side(a, b, c) <= 1e-9:
                continue
            if any(side(a, b, q) >= 0 and side(b, c, q) >= 0 and side(c, a, q) >= 0 for q in p if q is not a and q is not b and q is not c):
                continue
            out.append((a, b, c))
            del p[i]
            break
        else:
            raise ValueError('cannot be cut')
    return out + [tuple(p)]


def body():
    b = Part('body', 1)
    # ---- stock: one piece from the shoulder to the bipod, with a hole for the thumb
    b.plate([(18.6, 2.2), (18.6, 0.9), (17.4, -0.2), (9.2, -1.0), (8.6, -1.6), (2.6, -1.6), (2.0, -1.3), (-1.6, -1.3), (-2.4, -2.0), (-3.6, -5.9), (-4.4, -6.5), (-6.6, -6.3), (-7.2, -5.4),
             (-6.4, -1.6), (-7.2, -0.7), (-9.8, -0.9), (-10.8, -2.0), (-11.4, -4.0), (-12.6, -4.7), (-16.2, -5.6), (-17.0, -5.0), (-17.0, 2.4), (-16.4, 3.0), (-10.2, 3.0), (-9.2, 2.2), (-7.0, 1.9)], 1.45, 0.42, OLIVE)
    b.plate([(-6.2, -5.0), (-6.6, -6.1), (-12.2, -4.6), (-11.4, -3.6)], 0.95, 0.25, OLIVE_DARK)
    # Raised panel along the fore-end and the marks in it
    b.plate([(17.2, 1.5), (16.6, 0.4), (9.8, -0.3), (9.2, 1.5)], 1.6, 0.15, OLIVE, 1.06)
    for z in (10.6, 12.6, 14.6):
        b.decal([(z, 1.05), (z + 1.1, 1.05), (z + 0.9, 0.5), (z - 0.2, 0.5)], 1.615, OLIVE_DARK, 0.62)
    b.decal([(-14.9, 0.2), (-12.2, 0.2), (-12.0, -0.5), (-14.9, -0.5)], 1.46, OLIVE_DARK, 0.62)
    b.decal([(-14.9, -1.2), (-12.4, -1.2), (-12.2, -1.9), (-14.9, -1.9)], 1.46, OLIVE_DARK, 0.62)
    for z, y in ((8.2, 0.9), (1.6, 0.9), (-3.4, 0.6), (-15.8, 1.7), (-15.8, -4.0)):
        b.tube([(-1.56, 0.3), (1.56, 0.3)], STEEL, axis='x', n=6, at=(y, z))
    # Grooves on the grip
    for i in range(4):
        y = -2.7 - i * 0.8
        z = -4.75 - i * 0.12
        b.decal([(z + 1.0, y), (z - 1.0, y + 0.15), (z - 1.05, y - 0.2), (z + 0.9, y - 0.35)], 1.46, OLIVE_DARK, 0.6)
    # Rubber for the shoulder, pad for the cheek
    b.box(-1.5, -5.5, -18.0, 1.5, 2.9, -17.0, RUBBER, 0.4)
    for i in range(6):
        b.box(-1.55, -4.8 + i * 1.25, -17.75, 1.55, -4.3 + i * 1.25, -17.35, HOLE)
    b.box(-1.25, 2.8, -16.2, 1.25, 3.7, -10.6, BLACK, 0.5, taper=0.25)

    # ---- receiver
    b.box(-1.3, 1.5, -6.6, 1.3, 4.1, 9.0, METAL, 0.55, taper=0.12)
    b.box(-1.36, 1.7, 7.4, 1.36, 4.15, 8.4, STEEL, 0.55)
    # Port on the right where the shells jump out, and what one sees in there
    b.quad((-1.315, 1.9, 0.2), (-1.315, 1.9, 5.8), (-1.315, 3.55, 5.8), (-1.315, 3.55, 0.2), HOLE)
    b.quad((-1.32, 1.65, 0.0), (-1.32, 1.65, 6.0), (-1.32, 1.9, 6.0), (-1.32, 1.9, 0.0), BRIGHT)
    # Slot in which the handle runs
    b.quad((-1.315, 2.3, -5.6), (-1.315, 2.3, 0.2), (-1.315, 2.95, 0.2), (-1.315, 2.95, -5.6), HOLE)
    b.both(1.3, 2.0, -5.2, 1.5, 2.7, -4.0, BRIGHT)
    b.decal([(-3.0, 3.3), (2.2, 3.3), (2.2, 3.15), (-3.0, 3.15)], 1.31, BRIGHT, 0.8)

    # ---- barrel with a brake at the end
    b.tube([(8.6, 1.25), (10.6, 1.25), (11.2, 1.02), (30.4, 0.78)], METAL, y=BORE, edge=1.25)
    b.tube([(29.6, 0.98), (30.2, 1.1), (30.8, 1.1), (31.0, 1.3), (35.2, 1.3), (35.5, 1.1)], BLACK, y=BORE, caps=(True, False), edge=1.3)
    b.hollow(0, 35.5, 1.1, 0.5, 2.5, STEEL, BORE, 8, True)
    b.quad((-0.6, BORE - 0.6, 34), (0.6, BORE - 0.6, 34), (0.6, BORE + 0.6, 34), (-0.6, BORE + 0.6, 34), HOLE)
    for z in (31.5, 32.7, 33.9):
        b.both(1.2, BORE - 0.42, z, 1.33, BORE + 0.42, z + 0.7, HOLE)
        b.box(-0.42, BORE + 1.2, z, 0.42, BORE + 1.33, z + 0.7, HOLE)

    # ---- rail and mounts
    b.box(-0.75, 4.0, -5.4, 0.75, 4.45, 8.6, BLACK)
    for i in range(12):
        z = -5.2 + i * 1.18
        b.box(-0.9, 4.45, z, 0.9, 4.8, z + 0.66, BLACK, 0.1)
    for z in (-1.6, 4.6):
        b.box(-1.15, 4.35, z, 1.15, 5.4, z + 1.7, METAL, 0.2)
        b.box(-0.8, 5.3, z + 0.15, 0.8, 6.1, z + 1.55, METAL)
        b.tube([(z, 1.42), (z + 1.7, 1.42)], METAL, y=SIGHT, n=12, edge=1.12)
        b.both(1.3, SIGHT - 0.3, z + 0.3, 1.75, SIGHT + 0.3, z + 1.4, BLACK)
        for k in (0.55, 1.15):
            b.tube([(-1.45, 0.24), (1.45, 0.24)], BRIGHT, axis='x', n=6, at=(4.85, z + k))

    # ---- scope
    n = 12
    b.tube([(-5.4, 1.15), (7.6, 1.15)], BLACK, y=SIGHT, n=n, caps=(False, False), edge=1.18)
    b.tube([(7.6, 1.15), (10.4, 2.05), (10.6, 2.2), (14.6, 2.2), (14.8, 2.32), (16.0, 2.32)], BLACK, y=SIGHT, n=n, caps=(False, False), edge=1.18)
    b.hollow(0, 16.0, 2.32, 1.95, 1.2, METAL, SIGHT, n, True)
    b.tube([(-10.8, 1.95), (-9.4, 1.95), (-9.2, 1.78), (-6.8, 1.78), (-5.4, 1.15)], BLACK, y=SIGHT, n=n, caps=(False, False), edge=1.18)
    b.hollow(0, -10.8, 1.95, 1.6, 1.0, METAL, SIGHT, n, False)
    # Ring to zoom with, with ribs
    for k in range(n):
        a = (k + 0.5) * 2 * math.pi / n
        c, s = math.cos(a) * 1.95, math.sin(a) * 1.95
        b.rod((c, SIGHT + s, -8.8), (c, SIGHT + s, -7.4), 0.16, METAL, 4)
    # Turrets on top, on the left and on the right
    b.box(-1.3, SIGHT - 1.3, 1.0, 1.3, SIGHT + 1.3, 3.8, BLACK, 0.5)
    b.tube([(SIGHT + 1.2, 0.8), (SIGHT + 1.6, 0.8), (SIGHT + 1.65, 1.02), (SIGHT + 2.7, 1.02), (SIGHT + 2.9, 0.85)], METAL, axis='y', n=10, at=(0, 2.4), edge=1.3)
    b.tube([(SIGHT + 1.72, 1.045), (SIGHT + 1.86, 1.045)], RED, axis='y', n=10, at=(0, 2.4))
    for s in (1, -1):
        steps = [(1.2, 0.75), (1.6, 0.75), (1.65, 0.95), (2.5, 0.95), (2.7, 0.8)]
        b.tube([(s * u, r) for u, r in (steps if s > 0 else steps[::-1])], METAL, axis='x', n=10, at=(SIGHT, 2.4), edge=1.3)
    # The name on the bell, on both sides
    word, dot = 'RMBZ-338', 0.105
    wide = sum(len(LETTERS[c].split(' ')[0]) + 1 for c in word) - 1
    for s in (1, -1):
        at = 0
        for c in word:
            rows = LETTERS[c].split(' ')
            for j, row in enumerate(rows):
                for i, on in enumerate(row):
                    if on != '#':
                        continue
                    # On the left side reading runs against z.
                    z0 = 12.6 + s * (wide / 2 - (at + i)) * dot
                    z1 = z0 - s * dot
                    y = SIGHT + 0.27 - j * dot
                    q = [(s * 2.215, y - dot, z0), (s * 2.215, y - dot, z1), (s * 2.215, y, z1), (s * 2.215, y, z0)]
                    b.quad(*q, 'd8d8dc')
            at += len(rows[0]) + 1

    # ---- trigger and guard
    b.plate([(-0.2, -1.0), (0.3, -1.0), (0.55, -2.0), (1.0, -2.8), (0.6, -2.9), (0.05, -2.2)], 0.28, 0.06, BRIGHT)
    b.plate([(-2.2, -1.2), (-2.6, -3.3), (-2.0, -3.7), (1.9, -3.6), (2.6, -2.9), (2.6, -1.2), (2.1, -1.2), (2.1, -2.7), (1.7, -3.15), (-1.9, -3.2), (-1.8, -1.2)], 0.42, 0.1, BLACK)

    # ---- bipod, folded forward
    b.box(-1.0, -0.9, 15.4, 1.0, 0.2, 17.4, BLACK, 0.25)
    for s in (1, -1):
        b.rod((s * 1.35, -0.6, 15.8), (s * 1.75, -0.5, 24.4), 0.42, METAL, 8)
        b.rod((s * 1.75, -0.5, 24.2), (s * 1.95, -0.45, 27.6), 0.29, BRIGHT, 8)
        b.rod((s * 1.93, -0.45, 27.3), (s * 2.0, -0.4, 28.9), 0.55, RUBBER, 8)
        b.rod((s * 1.72, -0.5, 23.6), (s * 1.76, -0.5, 24.7), 0.55, BLACK, 8)
        b.rod((s * 0.6, -0.6, 16.4), (s * 1.6, -0.6, 16.4), 0.5, STEEL, 8)
    return b


def bolt():
    b = Part('bolt', 2)
    b.tube([(-7.8, 0.45), (-7.5, 0.72), (-5.4, 0.72), (-5.2, 0.62), (5.0, 0.62)], BRIGHT, y=BORE + 0.1, edge=1.1)
    b.tube([(-8.6, 0.4), (-7.7, 0.55)], RED, y=BORE + 0.1)
    # The handle goes out to the right and down
    b.rod((-0.4, BORE + 0.1, -4.6), (-2.3, BORE - 0.35, -4.7), 0.36, STEEL, 8)
    b.rod((-2.2, BORE - 0.3, -4.7), (-3.5, BORE - 1.7, -5.0), 0.32, STEEL, 8)
    m = np.array((-3.75, BORE - 1.95, -5.05))
    w = np.array((-1.3, -1.4, -0.3)) / np.linalg.norm((-1.3, -1.4, -0.3))
    u = np.cross(w, (0, 0, 1))
    u /= np.linalg.norm(u)
    v = np.cross(w, u)
    rings = []
    for t, r in ((-0.85, 0.35), (-0.45, 0.75), (0.25, 0.8), (0.7, 0.45)):
        rings.append([tuple(m + w * t + (u * math.cos(k * math.pi / 4) + v * math.sin(k * math.pi / 4)) * r) for k in range(8)])
    b.ring(rings, BLACK, edge=1.3)
    return b


def magazine():
    b = Part('magazine', 3)
    b.plate([(3.0, -0.6), (8.2, -0.6), (8.0, -4.4), (3.4, -5.0)], 1.05, 0.2, BLACK)
    b.plate([(2.9, -4.7), (3.0, -5.3), (8.4, -4.7), (8.4, -4.1)], 1.25, 0.15, METAL)
    for z in (4.2, 5.4, 6.6):
        b.decal([(z, -1.9), (z + 0.55, -1.9), (z + 0.55, -4.0), (z, -4.05)], 1.06, METAL, 1.25)
    # The uppermost one looks out
    b.tube([(3.3, 0.55), (6.6, 0.55), (6.9, 0.36), (7.4, 0.34)], BRASS, y=-0.35, edge=1.1)
    b.tube([(7.4, 0.33), (8.0, 0.26), (8.5, 0.06)], COPPER, y=-0.35)
    return b


def cartridge(name, bullet):
    b = Part(name, 4)
    b.tube([(-2.5, 0.6), (-2.2, 0.6), (-2.15, 0.5), (-1.95, 0.5), (-1.9, 0.6), (1.0, 0.56), (1.4, 0.38), (1.9, 0.37)], BRASS, edge=1.12)
    if bullet:
        b.tube([(1.9, 0.35), (2.7, 0.28), (3.4, 0.05)], COPPER, edge=1.1)
    else:
        b.quad((-0.24, -0.24, 1.91), (0.24, -0.24, 1.91), (0.24, 0.24, 1.91), (-0.24, 0.24, 1.91), HOLE)
    return b


def glass():
    """Both lenses. Drawn see-through."""
    b = Part('glass', 5)
    for z, r, s in ((15.0, 1.95, 1), (-10.0, 1.6, -1)):
        r /= math.cos(math.pi / 12)
        ring = [(math.cos((k + 0.5) * math.pi / 6) * r, SIGHT + math.sin((k + 0.5) * math.pi / 6) * r, z) for k in range(12)]
        if s < 0:
            ring = ring[::-1]
        for k in range(0, 12, 2):
            up = (ring[k][1] - SIGHT) / r
            b.quad((0, SIGHT, z), ring[k], ring[(k + 1) % 12], ring[(k + 2) % 12], '4a86c8' if up > 0.2 else '6a4ab0' if up > -0.5 else '2a2f58', 1, True)
    return b


def picture(parts, turn, size, wide, middle, fine=4, back=None):
    """A drawing of it, for the slot and for looking at it without starting the game. @param turn yaw and pitch"""
    n = size * fine
    yaw, pitch = (math.radians(v) for v in turn[:2])
    roll = math.radians(turn[2]) if len(turn) > 2 else 0
    R = np.array([[1, 0, 0], [0, math.cos(pitch), -math.sin(pitch)], [0, math.sin(pitch), math.cos(pitch)]]) @ np.array([[math.cos(yaw), 0, math.sin(yaw)], [0, 1, 0], [-math.sin(yaw), 0, math.cos(yaw)]])
    R = np.array([[math.cos(roll), -math.sin(roll), 0], [math.sin(roll), math.cos(roll), 0], [0, 0, 1]]) @ R
    depth, color = np.full((n, n), -1e9), np.zeros((n, n, 4))
    if back:
        color[:] = (*rgb(back), 255)
    light = np.array([0.35, 0.75, 0.55]) / np.linalg.norm([0.35, 0.75, 0.55])
    for p in parts:
        for c, glow, q in p.faces:
            v = (q - np.array(middle)) @ R.T
            m = np.cross(v[2] - v[0], v[3] - v[1])
            if np.linalg.norm(m) < 1e-9:
                continue
            m /= np.linalg.norm(m)
            if m[2] <= 0:
                continue
            f = 1 if glow else 0.62 + 0.6 * max(0, m @ light)
            px = np.stack([(v[:, 0] / wide + 0.5) * n, (0.5 - v[:, 1] / wide) * n], 1)
            for tri in ((0, 1, 2), (0, 2, 3)):
                a, b, d = px[list(tri)]
                za, zb, zd = v[list(tri), 2]
                det = (b[0] - a[0]) * (d[1] - a[1]) - (d[0] - a[0]) * (b[1] - a[1])
                if abs(det) < 1e-9:
                    continue
                lo, hi = np.floor(np.minimum(np.minimum(a, b), d)).astype(int), np.ceil(np.maximum(np.maximum(a, b), d)).astype(int)
                x0, y0, x1, y1 = max(0, lo[0]), max(0, lo[1]), min(n, hi[0] + 1), min(n, hi[1] + 1)
                if x0 >= x1 or y0 >= y1:
                    continue
                X, Y = np.meshgrid(np.arange(x0, x1) + 0.5, np.arange(y0, y1) + 0.5)
                s = ((X - a[0]) * (d[1] - a[1]) - (d[0] - a[0]) * (Y - a[1])) / det
                t = ((b[0] - a[0]) * (Y - a[1]) - (X - a[0]) * (b[1] - a[1])) / det
                z = za + s * (zb - za) + t * (zd - za)
                ok = (s >= 0) & (t >= 0) & (s + t <= 1) & (z > depth[y0:y1, x0:x1])
                depth[y0:y1, x0:x1][ok] = z[ok]
                color[y0:y1, x0:x1][ok] = (*np.clip(c * f, 0, 255), 255)
    return Image.fromarray(color.astype(np.uint8), 'RGBA').resize((size, size), Image.BOX)


def icon(parts):
    """Lies across the slot, with hard pixels and a dark rim."""
    im = np.asarray(picture(parts, (-90, 0, 45), 32, 41, (0, 1.4, 8.7), 12)).astype(float)
    solid = im[..., 3] > 88
    px = np.zeros((32, 32, 4), np.uint8)
    px[solid, :3] = np.clip(im[solid, :3] * 1.15, 0, 255)
    px[solid, 3] = 255
    return Image.fromarray(px, 'RGBA')


def rim(size=1024):
    """What one sees looking into the scope: the dark inside of the tube, with corners like the rifle itself. Clear in the middle."""
    fine = 2
    n = size * fine
    im = Image.new('RGBA', (n, n), (6, 6, 8, 255))
    d = ImageDraw.Draw(im)
    corners = 16

    def ring(r):
        return [(n / 2 + math.cos((k + 0.5) * 2 * math.pi / corners) * r * n / 2, n / 2 + math.sin((k + 0.5) * 2 * math.pi / corners) * r * n / 2) for k in range(corners)]
    steps = ((1.06, 1.0, 26), (1.0, 0.972, 58), (0.972, 0.93, 20))
    for outer, inner, bright in steps:
        a, b = ring(outer), ring(inner)
        for k in range(corners):
            j = (k + 1) % corners
            ang = (k + 1) * 2 * math.pi / corners
            f = 0.55 + 0.75 * max(0, math.sin(ang) * 0.8 + 0.25 * math.cos(ang)) + (0.12 if k % 2 else 0)
            c = tuple(int(min(255, bright * f * t)) for t in (1, 1, 1.12))
            d.polygon([a[k], a[j], b[j], b[k]], (*c, 255))
    d.polygon(ring(0.93), (0, 0, 0, 0))
    a = np.asarray(im.resize((size, size), Image.LANCZOS)).copy()
    # Towards the edge of the lens it gets darker.
    y, x = np.mgrid[0:size, 0:size]
    r = np.hypot(x + 0.5 - size / 2, y + 0.5 - size / 2) / (size / 2)
    soft = (np.clip((r - 0.74) / 0.2, 0, 1) ** 2 * 150).astype(int)
    clear = a[..., 3] < 255
    over = np.maximum(a[..., 3].astype(int), soft)
    a[clear, :3] = (a[clear, :3] * (a[clear, 3:4] / 255.0)).astype(np.uint8)
    a[..., 3] = np.where(clear, over, 255)
    return Image.fromarray(a, 'RGBA')


def cartridges(wide=32, high=112):
    """For the display next to the hotbar: a cartridge, the empty case of one, and the shadow where one is missing."""
    fine = 6
    # Radius from the tip down to the rim, as parts of the height and of half the width
    shape = [(0.03, 0.03), (0.06, 0.13), (0.11, 0.24), (0.18, 0.36), (0.26, 0.45), (0.325, 0.48), (0.33, 0.55), (0.40, 0.56), (0.455, 0.80), (0.90, 0.86), (0.905, 0.70), (0.925, 0.70), (0.93, 0.90), (0.965, 0.90), (0.972, 0.84)]
    y, x = np.mgrid[0:high * fine, 0:wide * fine]
    v, u = (y + 0.5) / (high * fine), (x + 0.5) / (wide * fine) * 2 - 1
    r = np.interp(v, *zip(*shape), left=0, right=0) * 0.86
    inside = (np.abs(u) < r) & (v < shape[-1][0])
    n = np.where(inside, u / np.maximum(r, 1e-6), 0)
    # Polished metal: a dark edge, a hard bright stripe on the left, a soft light from the right, and the dark between them
    light = 0.42 + 0.55 * np.sqrt(1 - n ** 2) - 0.22 * np.exp(-((n - 0.28) / 0.22) ** 2) + 0.28 * np.exp(-((n - 0.74) / 0.14) ** 2)
    shine = np.exp(-((n + 0.42) / 0.13) ** 2)
    colors = np.where((v < 0.328)[..., None], rgb('c8703c'), rgb('d8a53c'))
    # The mouth of the case, the shoulder and the groove above the rim
    light = light * np.where((v > 0.328) & (v < 0.342), 1.25, 1) * np.where((v > 0.40) & (v < 0.455), 1.12, 1) * np.where((v > 0.902) & (v < 0.928), 0.5, 1)
    light = light * np.where((v > 0.316) & (v < 0.328), 0.6, 1) * (1.06 - 0.16 * v)
    lit = np.clip(colors * light[..., None] + shine[..., None] * np.array([120, 108, 78]), 0, 255)

    def cut(picture, mask):
        im = Image.fromarray(np.dstack([picture, np.where(mask, 255, 0)]).astype(np.uint8), 'RGBA')
        # Colour runs on under the edge, so that it does not get a dark seam when it is made smaller
        small = np.asarray(im.convert('RGBa').resize((wide, high), Image.LANCZOS).convert('RGBA'))
        return Image.fromarray(small, 'RGBA')
    full = cut(lit, inside)
    hollow = lit.copy()
    hollow[(v > 0.328) & (v < 0.345)] = (40, 28, 16)
    case = cut(hollow, inside & (v > 0.328))
    rim = inside & ~((np.abs(u) < r - 0.11) & (v > 0.045) & (v < 0.955))
    gone = np.dstack([np.where(rim, c, d) for c, d in ((128, 22), (130, 23), (140, 27))])
    ghost = np.asarray(cut(gone, inside)).copy()
    edge = np.asarray(cut(np.dstack([np.where(rim, 255, 0)] * 3), inside))[..., 0] / 255
    ghost[..., 3] = (ghost[..., 3] * (0.55 + 0.25 * edge)).astype(np.uint8)
    sheet = Image.new('RGBA', (wide * 3, high))
    for i, im in enumerate((full, case, Image.fromarray(ghost, 'RGBA'))):
        sheet.paste(im, (i * wide, 0))
    return sheet


def main():
    parts = [body(), bolt(), magazine(), cartridge('round', True), cartridge('casing', False), glass()]
    (OUT / 'guns').mkdir(exist_ok=True)
    with open(OUT / 'guns/sniper.bin', 'wb') as f:
        f.write(struct.pack('>i', len(parts)))
        for p in parts:
            f.write(struct.pack('>i', len(p.faces)))
            for c, glow, q in p.faces:
                f.write(struct.pack('>I12f', 0xFF << 24 | int(c[0]) << 16 | int(c[1]) << 8 | int(c[2]), *q.ravel()))
            print(p.name, len(p.faces), 'faces')
    whole = [parts[0], parts[1], parts[2], parts[5]]
    icon(whole).save(OUT / 'textures/item/sniper.png')
    (OUT / 'textures/gui').mkdir(exist_ok=True)
    rim().save(OUT / 'textures/gui/scope.png')
    (OUT / 'textures/gui/scope.png.mcmeta').write_text('{\n\t"texture": {\n\t\t"blur": true\n\t}\n}\n')
    cartridges().save(OUT / 'textures/gui/cartridge.png')
    (OUT / 'textures/gui/cartridge.png.mcmeta').write_text('{\n\t"texture": {\n\t\t"blur": true\n\t}\n}\n')
    if len(sys.argv) > 1:
        to = Path(sys.argv[1])
        to.mkdir(parents=True, exist_ok=True)
        views = [picture(whole, v, 800, w, m, 2, '9fb7c9') for v, w, m in (((-90, 0), 58, (0, 1, 8.7)), ((90, 0), 58, (0, 1, 8.7)), ((-140, 25), 46, (0, 1, 8)), ((-35, 20), 46, (0, 1, 8)), ((215, 18), 26, (0, 3, -4)), ((60, 30), 26, (0, 3, 2)))]
        sheet = Image.new('RGB', (2400, 1600))
        for i, v in enumerate(views):
            sheet.paste(v.convert('RGB'), (i % 3 * 800, i // 3 * 800))
        sheet.save(to / 'sniper.jpg')
        Image.open(OUT / 'textures/item/sniper.png').resize((512, 512), Image.NEAREST).save(to / 'icon.png')


if __name__ == '__main__':
    main()
