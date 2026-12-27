#!/usr/bin/env python3
"""Real anatomy for the event "Gene Lab": the arms, the chest and the legs of somebody with muscle genes, and hands with fingers.

Every muscle is a dome that lies on a limb. Where two of them meet there is a crease, as on a real body. From that come a mesh in two
sizes (gene/flesh.bin, read by Flesh.java) and a picture with everything that is finer than that: creases, fibres, veins and light.
The colour itself is always the skin of the player.

Usage: python3 tools/make_gene_flesh.py [preview.png]     (run from the repository root, needs Pillow and numpy)
"""
import pathlib
import struct
import sys

import numpy as np
from PIL import Image

OUT = pathlib.Path("src/main/resources/assets/lockout")
ATLAS = 512
# Where the fine picture of each part is: x, y, width, height.
TILES = {"arm": (0, 0, 256, 256), "sleeve": (0, 0, 256, 256), "torso": (256, 0, 256, 256), "leg": (0, 256, 128, 256), "palm": (128, 256, 128, 128), "finger": (128, 384, 64, 128)}


def blur(a, sy, sx):
    """Goes around the limb, but stops at both ends."""
    for axis, s in ((0, sy), (1, sx)):
        n = max(1, int(3 * s))
        k = np.exp(-0.5 * (np.arange(-n, n + 1) / max(s, 1e-3)) ** 2)
        k /= k.sum()
        pad = [(0, 0), (0, 0)]
        pad[axis] = (n, n)
        b = np.pad(a, pad, mode="edge" if axis == 0 else "wrap")
        a = sum(w * np.take(b, np.arange(a.shape[axis]) + i, axis) for i, w in enumerate(k))
    return a


def noise(seed, x, y):
    grid = np.random.default_rng(seed).uniform(-1, 1, (64, 64))
    i, j = np.floor(x).astype(int), np.floor(y).astype(int)
    a, b = x - i, y - j
    a, b = a * a * (3 - 2 * a), b * b * (3 - 2 * b)
    g = lambda p, q: grid[q % 64, p % 64]  # noqa: E731
    return (g(i, j) * (1 - a) + g(i + 1, j) * a) * (1 - b) + (g(i, j + 1) * (1 - a) + g(i + 1, j + 1) * a) * b


class Limb:
    """@param top and bottom in pixels  @param wide and deep the bone underneath, as places down the limb and half sizes  @param square 2 is round"""

    def __init__(self, name, top, bottom, wide, deep, square=2.0, middle=0.0, girth=10.4, fill=((0, 0),)):
        self.name, self.n = name, (256, 256)
        h, w = self.n
        self.top, self.bottom, self.middle = top, bottom, middle
        # Around: 0 to 1 is outside, then front, inside, back, just like on a skin.
        self.t = (np.arange(w) + 0.5) / w * 4
        self.y = top + (np.arange(h) + 0.5) / h * (bottom - top)
        a = np.radians((self.t - 0.5) * 90)
        W, D = np.interp(self.y, *zip(*wide))[:, None], np.interp(self.y, *zip(*deep))[:, None]
        q = np.interp(self.y, *zip(*square))[:, None] if isinstance(square, list) else square
        c, s = np.cos(a)[None], np.sin(a)[None]
        far = (np.abs(c) ** q + np.abs(s) ** q) ** (-1 / q)
        self.x0, self.z0 = -W * c * far, -D * s * far
        nx, nz = -np.sign(c) * np.abs(c * far) ** (q - 1) / W, -np.sign(s) * np.abs(s * far) ** (q - 1) / D
        n = np.hypot(nx, nz)
        self.nx, self.nz = nx / n, nz / n
        self.Y = np.broadcast_to(self.y[:, None], self.n)
        # How far around it is from the middle of the front, in pixels, the same number left and right.
        step = np.hypot(np.diff(self.x0, axis=1, append=self.x0[:, :1]), np.diff(self.z0, axis=1, append=self.z0[:, :1]))
        around = np.cumsum(step, axis=1)
        front = around[:, w * 3 // 8][:, None]
        total = around[:, -1:]
        s = around - front
        self.s = ((s + total / 2) % total - total / 2) * (2 * girth / total)
        self.girth = girth
        # What lies between the muscles.
        self.high = np.broadcast_to(np.interp(self.y, *zip(*fill))[:, None], self.n).copy()
        self.fibre = np.zeros(self.n)
        self.veins = np.zeros(self.n)

    def dome(self, at, half, high, tilt=0.0, power=0.55, both=False, grain=0.05, low=None):
        """One muscle. @param at how far around and how far down  @param half its half size, across and along  @param tilt in degrees  @param low another half size below the middle"""
        for side in ((1, -1) if both else (1,)):
            p = self.s * side - at[0]
            if not both:
                p = (p + self.girth) % (2 * self.girth) - self.girth
            q, a = self.Y - at[1], np.radians(tilt)
            u, v = p * np.cos(a) + q * np.sin(a), -p * np.sin(a) + q * np.cos(a)
            along = np.where(v > 0, low or half[1], half[1])
            d = np.abs(u / half[0]) ** 2.2 + np.abs(v / along) ** 2.2
            h = high * np.maximum(0, 1 - d) ** power
            new = h > self.high
            # They touch, so a crease is never quite sharp.
            k = np.maximum(0, 0.22 - np.abs(h - self.high)) / 0.22
            self.high = np.maximum(h, self.high) + np.where(h > 0, k * k * 0.055, 0)
            self.fibre = np.where(new, grain * (noise(7, u * 6 + 40, v * 0.7 + 9) + 0.6 * noise(8, u * 13 + 40, v * 1.1 + 9)), self.fibre)
        return self

    def vein(self, points, thick=0.13, both=False):
        pts = np.array(points, float)
        for side in ((1, -1) if both else (1,)):
            s, best = self.s * side, np.full(self.n, 9.0)
            wave = 0.12 * noise(5, self.Y * 1.7, s * 0.2)
            for a, b in zip(pts[:-1], pts[1:]):
                w = b - a
                t = np.clip(((s - a[0]) * w[0] + (self.Y - a[1]) * w[1]) / (w @ w), 0, 1)
                best = np.minimum(best, np.hypot(s + wave - a[0] - t * w[0], self.Y - a[1] - t * w[1]))
            self.veins = np.maximum(self.veins, np.clip(1 - (best / thick) ** 2, 0, 1))
        return self

    def done(self, soft=0.13):
        py, px = self.n[0] / (self.bottom - self.top), self.n[1] / (2 * self.girth)
        self.high = blur(self.high, soft * py, soft * px)
        full = self.high + 0.05 * self.veins
        self.p = np.stack([self.x0 + self.nx * full + self.middle, self.Y, self.z0 + self.nz * full], 2)
        near, wide = blur(full, 0.28 * py, 0.28 * px), blur(full, 0.8 * py, 0.8 * px)
        self.cave = (full - near) * 4.2 + (full - wide) * 1.25
        # A little light from above, whatever the light in the world does.
        self.lit = np.clip(np.gradient(blur(full, 0.1 * py, 0.1 * px), axis=0) * py, -1.6, 1.6) * 0.17
        return self

    def picture(self, strength=1.0, skin=True):
        v = self.cave + self.lit + self.fibre * (1 if skin else 0.35)
        if skin:
            v = v + 0.22 * self.veins - 0.25 * (blur(self.veins, 3, 3) - self.veins * 0.5).clip(0) * 0.8
        v = v * strength
        dark, light = np.array([52, 16, 8] if skin else [14, 12, 24]), np.array([255, 236, 212] if skin else [255, 255, 255])
        rgb = np.where(v[..., None] < 0, dark, light).astype(float)
        a = np.where(v < 0, np.clip(-v * 0.95, 0, 0.8), np.clip(v * 0.5, 0, 0.32 if skin else 0.2))
        if skin:
            k = np.clip(self.veins * 1.2 - 0.3, 0, 1) * 0.35
            rgb = rgb * (1 - k[..., None]) + np.array([120, 130, 170]) * k[..., None]
            a = np.maximum(a, k * 0.75)
        return np.concatenate([rgb, a[..., None] * 255], 2)

    def grid(self, wide, high, to=None, out=0.0):
        """@param to where it ends, for something that ends in rags"""
        h, w = self.n
        t = np.arange(wide + 1) / wide * 4
        verts = np.zeros((high + 1, wide + 1, 10))
        dy, dt = np.gradient(self.p, axis=0), np.roll(self.p, -1, 1) - np.roll(self.p, 1, 1)
        normal = np.cross(dy, dt)
        normal /= np.maximum(np.linalg.norm(normal, axis=2, keepdims=True), 1e-9)
        for j in range(high + 1):
            v = j / high
            y = np.full(wide + 1, self.top + v * (self.bottom - self.top)) if to is None else self.top + v * (to(t) - self.top)
            fy, fx = (y - self.top) / (self.bottom - self.top) * h - 0.5, t / 4 * w - 0.5
            y0, x0 = np.clip(np.floor(fy), 0, h - 2).astype(int), np.floor(fx).astype(int)
            a, b = np.clip(fy - y0, 0, 1)[:, None], (fx - x0)[:, None]
            f = lambda m: (m[y0, x0 % w] * (1 - b) + m[y0, (x0 + 1) % w] * b) * (1 - a) + (m[y0 + 1, x0 % w] * (1 - b) + m[y0 + 1, (x0 + 1) % w] * b) * a  # noqa: E731
            n = f(normal)
            n /= np.linalg.norm(n, axis=1, keepdims=True)
            verts[j, :, :3], verts[j, :, 3:6] = f(self.p) + n * out, n
            verts[j, :, 6], verts[j, :, 7] = t, y
            verts[j, :, 8], verts[j, :, 9] = t / 4, (y - self.top) / (self.bottom - self.top)
        return sheet(verts[:, ::-1], self.name)


def sheet(verts, tile):
    """A grid of places becomes squares."""
    x, y, w, h = TILES[tile]
    v = verts.copy()
    v[..., 8], v[..., 9] = (x + 0.5 + v[..., 8] * (w - 1)) / ATLAS, (y + 0.5 + v[..., 9] * (h - 1)) / ATLAS
    n, m = v.shape[:2]
    i = np.arange(n * m).reshape(n, m)
    quads = np.stack([i[:-1, :-1], i[1:, :-1], i[1:, 1:], i[:-1, 1:]], 2).reshape(-1, 4)
    return v.reshape(-1, 10), quads


def join(parts):
    verts, quads, n = [], [], 0
    for v, q in parts:
        verts.append(v)
        quads.append(q + n)
        n += len(v)
    return np.concatenate(verts), np.concatenate(quads)


# How far around an arm: 0 is the front, 4.2 the outside, 8.4 the back, minus 4.2 the side towards the body.
def arm():
    a = Limb("arm", -2.75, 9.3, [(-2.75, 0.2), (-2.45, 0.95), (-1.8, 1.4), (0, 1.55), (4, 1.5), (5.6, 1.45), (7.5, 1.35), (8.7, 1.12), (9.3, 1.12)],
             [(-2.75, 0.2), (-2.45, 0.9), (-1.8, 1.35), (0, 1.5), (4, 1.5), (5.6, 1.4), (7.5, 1.4), (8.7, 1.3), (9.3, 1.3)], 2.0, -1.0, 8.4, ((-2.4, 0), (-0.8, 0.6), (4, 0.75), (5.6, 0.5), (7, 0.4), (8.6, 0.08)))
    # Shoulder: three heads that meet halfway down the outside.
    a.dome((4.2, 0.5), (2.0, 3.0), 1.62, low=3.5, grain=0.07).dome((1.75, 0.3), (2.0, 2.9), 1.42, -20, low=3.2, grain=0.07).dome((6.7, 0.3), (2.0, 2.9), 1.42, 20, low=3.2, grain=0.07)
    # Biceps with two heads, the muscle beside it, and the horseshoe at the back.
    a.dome((0.55, 3.6), (1.95, 3.0), 1.75, -3, 0.5, low=2.35).dome((-1.0, 3.7), (1.75, 2.9), 1.66, 4, 0.5, low=2.3)
    a.dome((3.05, 4.7), (0.85, 1.9), 0.95, 6)
    a.dome((5.7, 3.1), (1.9, 2.8), 1.5, -10, low=2.2).dome((8.5, 2.8), (2.0, 3.1), 1.6, 4, low=2.3).dome((-5.4, 3.3), (1.9, 2.8), 1.25)
    a.dome((7.2, 5.2), (0.75, 1.0), 0.5)
    # Forearm: thick below the elbow, all tendons at the wrist.
    a.dome((2.4, 6.0), (1.35, 1.7), 1.2, -14, low=2.8).dome((-1.0, 6.7), (1.4, 1.25), 0.95, 8, low=2.4).dome((-3.6, 6.4), (1.6, 1.4), 1.1, 6, low=2.6)
    a.dome((4.9, 6.3), (1.2, 1.4), 1.05, -6, low=2.6).dome((7.2, 6.5), (1.4, 1.3), 0.95, 4, low=2.5).dome((-6.3, 6.5), (1.4, 1.3), 0.85, low=2.4)
    a.dome((0.35, 8.6), (0.3, 1.3), 0.3).dome((-0.6, 8.7), (0.3, 1.2), 0.26)
    a.vein([(1.7, 0.6), (1.85, 2.2), (1.2, 3.6), (0.9, 5.2), (1.6, 6.2), (2.2, 7.6), (1.8, 9.0)]).vein([(0.9, 5.2), (-0.7, 6.0), (-1.6, 7.4), (-1.2, 9.0)], 0.11).vein([(1.2, 3.6), (0.1, 2.9), (-0.4, 1.9)], 0.09)
    a.vein([(5.2, 9.2), (4.4, 7.9), (4.6, 6.6), (3.7, 5.6)], 0.11).vein([(2.2, 7.6), (3.4, 7.0), (4.5, 7.4)], 0.09)
    return a.done()


def torso():
    b = Limb("torso", -0.05, 12.05, [(-0.05, 2.6), (0.35, 3.9), (1.2, 4.05), (4, 4.05), (6.5, 3.65), (9.2, 3.5), (10.6, 3.75), (12.05, 3.98)],
             [(-0.05, 1.5), (0.4, 1.75), (3, 1.85), (5, 1.8), (8, 1.72), (12.05, 1.95)], 3.2, 0, 10.4, ((0, 0), (1, 0.45), (5, 0.42), (9, 0.3), (12, 0)))
    b.dome((1.95, 2.75), (2.05, 2.2), 1.3, 10, 0.42, True, 0.07, 1.75)
    for i, y in enumerate((5.55, 6.95, 8.35)):
        b.dome((1.06, y), (1.16, 0.84), 0.82, (-7, -3, 0)[i], 0.42, True, 0.03)
    b.dome((1.0, 10.3), (1.1, 1.4), 0.62, 8, 0.5, True)
    for i in range(4):
        b.dome((3.15 + 0.16 * i, 4.75 + 0.82 * i), (1.25, 0.46), 0.52, -28, 0.5, True)
    b.dome((3.15, 8.9), (1.3, 1.75), 0.62, 24, 0.5, True).dome((5.0, 9.6), (1.0, 1.7), 0.4, 0, 0.55, True)
    b.dome((5.4, 3.9), (1.7, 2.6), 1.05, -8, 0.5, True, low=4.0)
    b.dome((9.3, 2.3), (1.15, 2.5), 0.85, 12, 0.5, True, low=3.6).dome((7.5, 1.6), (1.5, 1.2), 0.8, -18, 0.5, True).dome((7.4, 3.5), (1.5, 1.2), 0.85, 14, 0.5, True)
    b.dome((7.3, 6.0), (1.8, 2.4), 0.6, 26, 0.5, True).dome((9.55, 8.7), (0.85, 3.0), 0.7, 0, 0.5, True).dome((3.0, 0.3), (1.6, 0.6), 0.35, 8, 0.5, True)
    return b.done(0.12)


def leg():
    e = Limb("leg", -0.1, 12.02, [(-0.1, 1.98), (4, 1.62), (6, 1.45), (8, 1.4), (10, 1.6), (10.8, 1.98), (12.02, 2.02)], [(-0.1, 1.98), (4, 1.62), (6, 1.45), (8, 1.4), (10, 1.6), (10.8, 1.98), (12.02, 2.02)],
             [(-0.1, 5), (2, 2.6), (9.5, 2.6), (10.8, 6), (12.02, 6)], 0, 8, ((0, 0), (1, 0.4), (4, 0.4), (6, 0.25), (8, 0.35), (10.4, 0)))
    e.dome((0.3, 2.6), (1.35, 3.1), 0.95, 0, low=2.6).dome((2.7, 2.9), (1.55, 3.2), 1.0, 6, low=2.7).dome((-1.9, 3.6), (1.4, 2.6), 0.95, -8, low=2.1)
    e.dome((-4.2, 2.2), (1.7, 3.0), 0.7).dome((6.4, 2.6), (1.7, 3.2), 0.85).dome((-6.6, 2.6), (1.7, 3.2), 0.85)
    e.dome((0.2, 6.1), (0.85, 0.75), 0.6, 0, 0.6)
    e.dome((6.4, 7.6), (1.6, 1.6), 1.05, 0, low=2.3).dome((-6.4, 7.8), (1.6, 1.6), 1.1, 0, low=2.5).dome((1.9, 8.0), (1.0, 1.6), 0.5, low=2.4).dome((-2.4, 8.0), (1.1, 1.6), 0.35, low=2.2).dome((4.2, 7.9), (1.0, 1.5), 0.6, low=2.4)
    return e.done(0.16)


# ---------------------------------------------------------------- hands


def rope(points, radii, steps, around, dorsal, flat=1.0, rounds=4):
    """A finger. @param dorsal the side with the nail"""
    pts, radii = np.array(points, float), np.array(radii, float)
    # A soft line through the joints.
    u = np.linspace(0, len(pts) - 1, steps + 1)
    k = np.arange(len(pts))
    line, r = np.stack([np.interp(u, k, pts[:, i]) for i in range(3)], 1), np.interp(u, k, radii)
    for _ in range(max(1, steps // 7)):
        line[1:-1] = (line[:-2] + 2 * line[1:-1] + line[2:]) / 4
    f = u % 1
    joint = np.exp(-(np.minimum(f, 1 - f) / 0.13) ** 2) * ((u > 0.4) & (u < len(pts) - 1.4))
    r = r * (1 + 0.055 * joint)
    way = np.gradient(line, axis=0)
    way /= np.linalg.norm(way, axis=1, keepdims=True)
    line = np.concatenate([line, np.repeat(line[-1:], rounds, 0)])
    way = np.concatenate([way, np.repeat(way[-1:], rounds, 0)])
    full = np.concatenate([r, np.repeat(r[-1:], rounds)])
    bend = np.concatenate([np.zeros(steps + 1), np.arange(1, rounds + 1) / rounds * np.pi / 2])
    d = np.array(dorsal, float) - (way @ np.array(dorsal, float))[:, None] * way
    d /= np.linalg.norm(d, axis=1, keepdims=True)
    side = np.cross(way, d)
    verts = np.zeros((len(line), around + 1, 10))
    for j in range(around + 1):
        a = 2 * np.pi * j / around - np.pi
        o = d * np.cos(a) * flat + side * np.sin(a)
        n = d * np.cos(a) / flat + side * np.sin(a)
        n /= np.linalg.norm(n, axis=1, keepdims=True)
        verts[:, j, :3] = line + o * (full * np.cos(bend))[:, None] + way * (full * np.sin(bend) * 0.9)[:, None]
        verts[:, j, 3:6] = n * np.cos(bend)[:, None] + way * np.sin(bend)[:, None]
        verts[:, j, 8] = j / around
    verts[:, :, 7] = 9
    verts[:, :, 9] = np.concatenate([np.linspace(0, 0.9, steps + 1), 0.9 + 0.1 * np.arange(1, rounds + 1) / rounds])[:, None]
    # Which way round the squares have to go.
    a, b = verts[1, 0, :3] - verts[0, 0, :3], verts[0, 1, :3] - verts[0, 0, :3]
    if np.cross(b, a) @ verts[0, 0, 3:6] < 0:
        verts = verts[:, ::-1]
    return sheet(verts, "finger")


def palm(wide, high):
    """The thick part, broad from front to back, with the ball of the thumb and four knuckles."""
    m = Limb("palm", 5.9, 12.0, [(5.9, 1.55), (7.2, 1.75), (8.6, 2.1), (10.4, 2.05), (11.3, 1.7), (11.75, 1.2), (12, 0.3)], [(5.9, 1.7), (7.2, 1.9), (8.7, 2.7), (10.4, 3.05), (11.3, 2.95), (11.75, 2.5), (12, 1.4)], 2.9, 0, 9)
    m.dome((-2.6, 8.6), (2.4, 1.9), 0.75, 20).dome((-6.6, 9.2), (1.6, 2.2), 0.45)
    for z in (-2.15, -0.75, 0.7, 2.05):
        m.dome((4.5 + z, 11.0), (0.72, 0.75), 0.5, 0, 0.6).dome((4.5 + z * 0.8, 9.4), (0.22, 1.5), 0.16, 0, 0.7)
    m.vein([(3.4, 10.4), (4.0, 9.2), (4.6, 8.0), (4.4, 6.6)], 0.15).vein([(5.6, 10.4), (5.0, 9.0), (4.6, 8.0)], 0.13)
    m.done(0.14)
    return m, m.grid(wide, high)


def hand(fine):
    k = 1 if fine else 0.55
    n, around = max(6, round(15 * k)), max(6, round(12 * k))
    parts = [palm(round(36 * k), round(18 * k))[1]]
    for z, r, l_ in ((-2.2, 0.84, 0.95), (-0.75, 0.88, 1.06), (0.72, 0.85, 1.0), (2.08, 0.74, 0.82)):
        # Hangs there loosely, a bit bent, the little one more than the others.
        a, b, c = 0.16 + 0.03 * z, 0.62 + 0.05 * z, 1.18 + 0.06 * z
        x, y = -0.35, 10.7
        pts = [(x, y, z * 0.95)]
        for angle, far in ((a, 2.2 * l_), (b, 1.6 * l_), (c, 1.05 * l_)):
            x, y = x + np.sin(angle) * far, y + np.cos(angle) * far
            pts.append((x, y, z * (1.04 if len(pts) < 2 else 1.0)))
        parts.append(rope(pts, (r * 1.02, r, r * 0.95, r * 0.85), n, around, (-1, 0, 0), 0.94))
    parts.append(rope([(0.5, 7.9, -1.6), (0.75, 9.3, -3.35), (1.15, 11.0, -4.05), (1.55, 12.3, -3.95)], (1.1, 1.08, 0.95, 0.82), n, around, (-0.55, 0, -0.8), 0.92))
    return join(parts)


def finger_picture():
    h, w = 128, 64
    v, u = np.meshgrid((np.arange(h) + 0.5) / h, (np.arange(w) + 0.5) / w * 2 - 1, indexing="ij")
    val = 0.035 * noise(3, u * 8 + 20, v * 26) + 0.12 * np.cos(u * np.pi) - 0.1 * np.exp(-((np.abs(u) - 0.55) / 0.2) ** 2)
    for at in (0.3, 0.6):
        for d in (-0.02, 0.005, 0.03):
            val -= 0.34 * np.exp(-((v - at - d - 0.012 * np.cos(u * 6)) / 0.0065) ** 2) * (np.abs(u) < 0.42)
        val -= 0.45 * np.exp(-((v - at) / 0.013) ** 2) * (np.abs(u) > 0.5)
        val += 0.16 * np.exp(-((v - at) / 0.05) ** 2) * np.exp(-(u / 0.3) ** 2)
    rgb = np.where(val[..., None] < 0, [70, 24, 14], [255, 236, 212]).astype(float)
    a = np.where(val < 0, np.clip(-val, 0, 0.7), np.clip(val, 0, 0.4))
    # The nail.
    d = np.abs(u / 0.27) ** 3 + np.abs((v - 0.86) / 0.085) ** 3
    nail, rim = d < 1, (d >= 1) & (d < 1.55)
    rgb[nail], a[nail] = np.array([255, 226, 214]), 0.62
    moon = nail & (np.abs(u / 0.2) ** 2 + ((v - 0.775) / 0.035) ** 2 < 1)
    rgb[moon] = 255
    shine = nail & (np.abs(u + 0.1) < 0.045) & (np.abs(v - 0.87) < 0.05)
    rgb[shine], a[shine] = 255, 0.85
    rgb[rim], a[rim] = np.array([70, 24, 14]), 0.5
    return np.concatenate([rgb, a[..., None] * 255], 2)


def main():
    a, b, e = arm(), torso(), leg()
    rags = lambda t: 0.9 + 0.55 * np.sin(t * np.pi * 3.5) * np.sign(np.sin(t * np.pi * 1.5 + 0.4)) + 0.3 * np.cos(t * np.pi * 6)  # noqa: E731
    rags_ = lambda t: rags(np.where(t >= 4, 0, t))  # noqa: E731
    m, _ = palm(8, 4)
    atlas = np.zeros((ATLAS, ATLAS, 4))
    for name, pic in (("arm", a.picture(1.12)), ("torso", b.picture(0.95, False)), ("leg", e.picture(0.7, False)[:, ::2]), ("palm", m.picture()[::2, ::2]), ("finger", finger_picture())):
        x, y, w, h = TILES[name]
        atlas[y:y + h, x:x + w] = pic
    fine = {"arm": a.grid(48, 44), "sleeve": a.grid(48, 9, rags_, 0.14), "torso": b.grid(60, 44), "leg": e.grid(28, 30), "hand": hand(True)}
    rough = {"arm": a.grid(20, 18), "sleeve": a.grid(20, 4, rags_, 0.14), "torso": b.grid(28, 20), "leg": e.grid(14, 14), "hand": hand(False)}
    data = b""
    for meshes in (fine, rough):
        for v, q in meshes.values():
            data += struct.pack(">HH", len(v), len(q))
            whole = np.empty((len(v), 10), dtype=">i2")
            whole[:, :3], whole[:, 3:6], whole[:, 6:8], whole[:, 8:] = np.round(v[:, :3] * 1000), np.round(v[:, 3:6] * 30000), np.round(v[:, 6:8] * 1000), np.round(v[:, 8:] * 30000)
            data += whole.tobytes() + q.astype(">u2").tobytes()
    (OUT / "gene").mkdir(exist_ok=True)
    (OUT / "gene/flesh.bin").write_bytes(data)
    Image.fromarray(np.clip(np.round(atlas), 0, 255).astype(np.uint8), "RGBA").save(OUT / "textures/entity/gene_flesh.png")
    print({n: len(q) for n, (v, q) in fine.items()}, {n: len(q) for n, (v, q) in rough.items()}, len(data))
    if len(sys.argv) > 1:
        preview(fine, atlas, sys.argv[1])


def preview(meshes, atlas, path):
    """What it looks like, without the game: two sides of each part."""
    size, zoom = 420, 30
    out = Image.new("RGB", (size * 5, size * 2), (150, 185, 235))
    for col, name in enumerate(("arm", "torso", "leg", "hand", "arm")):
        for row in range(2):
            v, q = meshes[name]
            turn = np.radians((-20, 160)[row] + (70 if col == 4 else -60 if name == "hand" else 0))
            p, n = v[:, :3] - [(-1 if name == "arm" else 0), (11 if name == "hand" else 5), 0], v[:, 3:6]
            m = np.array([[np.cos(turn), 0, np.sin(turn)], [0, 1, 0], [-np.sin(turn), 0, np.cos(turn)]])
            p, n = p @ m.T, n @ m.T
            im, deep = np.zeros((size, size, 3)) + np.array([150, 185, 235]), np.full((size, size), 99.0)
            k = np.linspace(0, 1, 15)
            a, b = np.meshgrid(k, k)
            w = np.stack([(1 - a) * (1 - b), (1 - a) * b, a * b, a * (1 - b)], -1).reshape(-1, 4)
            P, N, T = (np.einsum("kc,qcd->qkd", w, z[q]).reshape(-1, z.shape[1]) for z in (p, n, v[:, 8:]))
            keep = N[:, 2] < 0.05
            P, N, T = P[keep], N[keep], T[keep]
            N /= np.linalg.norm(N, axis=1, keepdims=True)
            order = np.argsort(-P[:, 2])
            P, N, T = P[order], N[order], T[order]
            c = atlas[(T[:, 1] * ATLAS).astype(int), (T[:, 0] * ATLAS).astype(int)]
            base = np.array([196, 134, 100]) if name in ("arm", "hand") else np.array([88, 150, 170])
            tone = base * (1 - c[:, 3:] / 255) + c[:, :3] * c[:, 3:] / 255
            light = np.clip(0.4 + 0.6 * np.maximum(0, N @ np.array([0.16, -0.81, 0.57])) + 0.6 * np.maximum(0, N @ np.array([-0.16, -0.81, -0.57])), 0, 1)
            x, y = np.round(P[:, 0] * zoom + size / 2).astype(int), np.round(P[:, 1] * zoom + size / 2).astype(int)
            ok = (x >= 0) & (x < size) & (y >= 0) & (y < size)
            im[y[ok], x[ok]] = (tone * light[:, None])[ok]
            out.paste(Image.fromarray(im.astype(np.uint8)), (col * size, row * size))
    out.save(path)


if __name__ == "__main__":
    main()
