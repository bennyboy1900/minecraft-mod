#!/usr/bin/env python3
"""The icons of the genes in the event "Gene Lab": small sculptures, lit and rendered here.

Every picture is a handful of soft shapes that melt into each other. Right is x, up is y, towards the viewer is z, everything between -1 and 1.

Usage: python3 tools/make_gene_icons.py [name ...]     (run from the repository root, needs Pillow and numpy)
"""
import json
import math
import pathlib
import sys

import numpy as np
from PIL import Image, ImageFilter

OUT = pathlib.Path("src/main/resources/assets/lockout/textures/gui/gene")
SIZE, FINE = 64, 4


def rgb(c):
    return np.array([int(c[i:i + 2], 16) / 255 for i in (0, 2, 4)]) ** 2.2


def turn(x=0, y=0, z=0):
    a, b, c = (math.radians(v) for v in (x, y, z))
    rx = np.array([[1, 0, 0], [0, math.cos(a), -math.sin(a)], [0, math.sin(a), math.cos(a)]])
    ry = np.array([[math.cos(b), 0, math.sin(b)], [0, 1, 0], [-math.sin(b), 0, math.cos(b)]])
    rz = np.array([[math.cos(c), -math.sin(c), 0], [math.sin(c), math.cos(c), 0], [0, 0, 1]])
    return rz @ ry @ rx


class Clay:
    """@param yaw how far it is turned to the side  @param pitch and how far one looks down on it"""

    def __init__(self, yaw=-18, pitch=8, zoom=1.0, shift=(0, 0)):
        self.view, self.zoom, self.shift, self.parts = turn(pitch, yaw), zoom, shift, []

    def add(self, shape, colour, melt=0.0, twin=False, shine=0.25, glow=0.0, paint=None):
        """@param melt how softly it flows into what is there already  @param twin the same on the other side  @param paint changes the colour from place to place"""
        self.parts.append((shape, rgb(colour), melt, twin, shine, glow, paint))
        return self

    def ball(self, at, r, colour, rot=None, **more):
        at, r = np.array(at, float), np.array(r if hasattr(r, "__len__") else (r,) * 3, float)
        m = None if rot is None else turn(*rot)

        def shape(p):
            q = p - at
            if m is not None:
                q = q @ m
            k0, k1 = np.linalg.norm(q / r, axis=1), np.linalg.norm(q / (r * r), axis=1)
            return k0 * (k0 - 1) / np.maximum(k1, 1e-6)
        return self.add(shape, colour, **more)

    def rope(self, points, colour, **more):
        """Through some points, each with its own thickness: x, y, z, r."""
        pts = np.array(points, float)

        def shape(p):
            best = None
            for a, b in zip(pts[:-1], pts[1:]):
                way = b[:3] - a[:3]
                t = np.clip(((p - a[:3]) @ way) / max(1e-9, way @ way), 0, 1)
                d = np.linalg.norm(p - a[:3] - t[:, None] * way, axis=1) - (a[3] + t * (b[3] - a[3]))
                best = d if best is None else np.minimum(best, d)
            return best * 0.9
        return self.add(shape, colour, **more)

    def block(self, at, half, colour, edge=0.05, rot=None, **more):
        at, half = np.array(at, float), np.array(half, float) - edge
        m = None if rot is None else turn(*rot)

        def shape(p):
            q = p - at
            if m is not None:
                q = q @ m
            q = np.abs(q) - half
            return np.linalg.norm(np.maximum(q, 0), axis=1) + np.minimum(q.max(axis=1), 0) - edge
        return self.add(shape, colour, **more)

    def gem(self, foot, tip, r, colour, **more):
        """A crystal with six sides and a point."""
        foot, tip = np.array(foot, float), np.array(tip, float)
        high = np.linalg.norm(tip - foot)
        up = (tip - foot) / high
        side = np.cross(up, (0, 0, 1.0) if abs(up[2]) < 0.9 else (1.0, 0, 0))
        side /= np.linalg.norm(side)
        other = np.cross(up, side)

        def shape(p):
            q = p - foot
            x, y, z = q @ side, q @ up, q @ other
            best = -y
            for k in range(6):
                a = math.tau * k / 6 + 0.3
                out = x * math.cos(a) + z * math.sin(a)
                best = np.maximum(best, out - r)
                n = math.hypot(high * 0.34, r)
                best = np.maximum(best, (out * high * 0.34 + (y - high) * r) / n)
            return best
        return self.add(shape, colour, **more)

    # ------------------------------------------------------------------ the picture

    def measure(self, p):
        """How far it is, which colour, how shiny and how bright by itself."""
        far = np.full(len(p), 9.0)
        colour, shine, glow = np.zeros((len(p), 3)), np.zeros(len(p)), np.zeros(len(p))
        for shape, c, melt, twin, s, g, paint in self.parts:
            q = p
            if twin:
                q = p.copy()
                q[:, 0] = np.abs(q[:, 0])
            d = shape(q)
            if melt:
                h = np.clip(0.5 + 0.5 * (far - d) / melt, 0, 1)
                far = far * (1 - h) + d * h - melt * h * (1 - h)
            else:
                h = (d < far).astype(float)
                far = np.minimum(far, d)
            tone = np.broadcast_to(c, colour.shape) if paint is None else paint(q, c)
            colour = colour * (1 - h[:, None]) + tone * h[:, None]
            shine, glow = shine * (1 - h) + s * h, glow * (1 - h) + g * h
        return far, colour, shine, glow

    def render(self):
        n = SIZE * FINE
        axis = (np.arange(n) + 0.5) / n * 2 - 1
        x, y = np.meshgrid(axis, -axis)
        eye = np.stack([x.ravel() / self.zoom * 1.12 - self.shift[0], y.ravel() / self.zoom * 1.12 - self.shift[1], np.full(n * n, 2.2)], 1)
        m = self.view
        p, way = eye @ m, np.array([0, 0, -1.0]) @ m
        travelled, alive, hit = np.zeros(n * n), np.arange(n * n), np.zeros(n * n, bool)
        for _ in range(70):
            d = self.measure(p[alive] + travelled[alive, None] * way)[0]
            travelled[alive] += d * 0.85
            hit[alive[d < 0.003]] = True
            alive = alive[(d >= 0.003) & (travelled[alive] < 4.4)]
            if not len(alive):
                break
        where = np.flatnonzero(hit)
        q = p[where] + travelled[where, None] * way
        _, colour, shine, glow = self.measure(q)
        e = 0.006
        normal = np.stack([self.measure(q + e * axis_)[0] - self.measure(q - e * axis_)[0] for axis_ in np.eye(3)], 1)
        normal /= np.maximum(np.linalg.norm(normal, axis=1, keepdims=True), 1e-9)
        dark = np.ones(len(q))
        for step, weight in ((0.06, 3.2), (0.16, 1.5), (0.32, 0.7)):
            dark -= weight * np.maximum(0, step - self.measure(q + normal * step)[0])
        dark = np.clip(dark, 0.25, 1)
        face = normal @ m.T
        key, fill = np.array([-0.5, 0.72, 0.62]), np.array([0.8, 0.05, 0.45])
        key, fill = key / np.linalg.norm(key), fill / np.linalg.norm(fill)
        a, b = np.clip(face @ key * 0.6 + 0.4, 0, 1) ** 1.35, np.clip(face @ fill, 0, 1)
        half = key + np.array([0, 0, 1.0])
        spark = np.clip(face @ (half / np.linalg.norm(half)), 0, 1) ** 38
        rim = np.clip(1 - face[:, 2], 0, 1) ** 2.6 * np.clip(face[:, 1] * 0.6 + 0.55, 0, 1)
        light = (1.28 * a[:, None] * np.array([1, 0.965, 0.9]) + 0.2 * b[:, None] * np.array([0.6, 0.8, 1]) + 0.13) * dark[:, None]
        out = colour * (light * (1 - glow[:, None]) + glow[:, None] * 1.15) + (spark * shine * dark)[:, None] + (rim * 0.24 * dark)[:, None] * np.array([0.75, 0.92, 1])
        im = np.zeros((n * n, 4))
        im[where, :3], im[where, 3] = np.clip(out, 0, 1) ** (1 / 2.2), 1
        im = im.reshape(n, n, 4)
        solid = im[..., 3:].copy()
        im[..., :3] *= solid
        small = im.reshape(SIZE, FINE, SIZE, FINE, 4).mean((1, 3))
        alpha = small[..., 3:]
        colour = np.divide(small[..., :3], alpha, out=np.zeros_like(small[..., :3]), where=alpha > 0)
        # A thin dark line all around, so it stands out from everything.
        mask = Image.fromarray((solid[..., 0] * 255).astype(np.uint8)).filter(ImageFilter.MaxFilter(2 * FINE + 1)).resize((SIZE, SIZE), Image.BOX)
        line = np.maximum(np.asarray(mask, float)[..., None] / 255 * 0.85, alpha)
        mixed = (colour * alpha + np.array([0.05, 0.05, 0.075]) * (line - alpha)) / np.maximum(line, 1e-6)
        return Image.fromarray((np.concatenate([mixed, line], 2) * 255).round().astype(np.uint8), "RGBA")


def eyes(c, x, y, z, r, iris=None, slit=None):
    """Shiny eyes with a light in them, left and right."""
    if iris:
        c.ball((x, y, z), r, iris, twin=True, shine=0.5)
        z += r * 0.62
        r *= 0.62
    c.ball((x, y, z), slit or r, "0c0a10", twin=True, shine=0.4)
    for s in (-1, 1):
        c.ball((s * x - r * 0.36, y + r * 0.4, z + r * 0.72), r * 0.34, "ffffff", glow=1)


def dots(places, colour, r):
    """Spots of another colour. @param places x, y, z"""
    pts, tone = np.array(places, float), rgb(colour)

    def paint(p, c):
        near = np.min(np.linalg.norm(p[:, None] - pts[None], axis=2), axis=1)
        k = np.clip((r - near) / 0.02 + 0.5, 0, 1)[:, None]
        return c * (1 - k) + tone * k
    return paint


def bands(axis, wide, colour, share=0.5, shift=0.0):
    tone, way = rgb(colour), np.array(axis, float)

    def paint(p, c):
        k = np.clip((np.cos(((p @ way) / wide + shift) * math.tau) - math.cos(share * math.pi)) * 5 + 0.5, 0, 1)[:, None]
        return c * (1 - k) + tone * k
    return paint


def fluff(colour, fine=26.0):
    """Hair, as streaks of light and dark."""
    tone = rgb(colour)

    def paint(p, c):
        k = 0.5 + 0.5 * np.sin(p[:, 0] * fine + 3 * np.sin(p[:, 1] * 5) + p[:, 2] * 9) * np.cos(p[:, 1] * fine * 0.42 + p[:, 0] * 4)
        return c * (1 - k[:, None]) + tone * k[:, None]
    return paint


def muscles():
    c, s = Clay(-8, 6, 1.02, (0.02, 0.06)), "e09a74"
    c.rope([(0.62, -0.62, 0, 0.3), (0.05, -0.5, 0, 0.3), (-0.42, -0.42, 0, 0.25)], s)
    c.ball((0.04, -0.2, 0.06), (0.36, 0.31, 0.32), s, melt=0.1, shine=0.4)
    c.ball((0.1, -0.66, 0), (0.42, 0.2, 0.26), s, melt=0.12)
    c.ball((0.74, -0.44, 0), (0.32, 0.4, 0.34), s, melt=0.14)
    c.rope([(-0.52, -0.4, 0, 0.22), (-0.46, 0.05, 0.02, 0.24), (-0.36, 0.42, 0.04, 0.15)], s, melt=0.08)
    c.ball((-0.24, 0.66, 0.08), (0.27, 0.24, 0.24), s, melt=0.06)
    for i in range(4):
        c.rope([(-0.2 + i * 0.005, 0.84 - i * 0.115, 0.2, 0.075), (0.02, 0.82 - i * 0.115, 0.2, 0.075)], "eaa880", melt=0.02)
    c.rope([(-0.4, 0.78, 0.26, 0.075), (-0.2, 0.66, 0.36, 0.07)], "eaa880", melt=0.03)
    return c


def cheetah():
    spots = [(0.3, 0.62, 0.5), (0.12, 0.72, 0.4), (0.5, 0.42, 0.42), (0.62, 0.1, 0.3), (0.62, -0.12, 0.34), (0.55, -0.32, 0.4), (0.32, 0.4, 0.6), (0.0, 0.52, 0.62), (0.44, 0.2, 0.55), (0.16, 0.3, 0.68), (0.7, 0.3, 0.1)]
    c, s = Clay(-20, 6, 1.02), "eba844"
    c.ball((0.5, 0.62, -0.05), (0.25, 0.27, 0.12), s, twin=True, rot=(0, 20, -20)).ball((0.5, 0.6, 0.06), (0.15, 0.17, 0.07), "3a2416", twin=True, rot=(0, 20, -20))
    c.ball((0, 0, 0), (0.74, 0.7, 0.62), s, paint=dots(spots, "2c1a0e", 0.082))
    c.ball((0, -0.3, 0.46), (0.36, 0.26, 0.26), "fbeccd", melt=0.12)
    c.rope([(0.27, 0.0, 0.57, 0.035), (0.24, -0.18, 0.64, 0.035), (0.32, -0.38, 0.56, 0.03)], "20130a", twin=True)
    eyes(c, 0.29, 0.12, 0.5, 0.125, "f8c838")
    c.ball((0, -0.17, 0.7), (0.12, 0.08, 0.07), "40221c", shine=0.7)
    c.rope([(0, -0.24, 0.72, 0.018), (0, -0.33, 0.71, 0.018), (0.12, -0.41, 0.66, 0.018)], "40221c", twin=True)
    return c


def frog():
    c, s = Clay(-16, 10, 1.0, (0, 0.05)), "66bc3c"
    c.ball((0, -0.12, 0), (0.84, 0.56, 0.64), s, shine=0.5, paint=dots([(0.5, 0.2, 0.36), (0.3, 0.34, 0.3), (0.66, 0.02, 0.3), (0.1, 0.38, 0.34)], "3f8a24", 0.075))
    c.ball((0, -0.38, 0.2), (0.66, 0.3, 0.5), "dff0a4", melt=0.08)
    c.ball((0.46, 0.42, 0.12), 0.31, s, twin=True, melt=0.08, shine=0.5)
    c.ball((0.47, 0.45, 0.24), 0.23, "f0d040", twin=True, shine=0.6)
    c.ball((0.48, 0.45, 0.42), (0.15, 0.07, 0.07), "0c0a10", twin=True, shine=0.5)
    c.ball((0.42, 0.53, 0.46), 0.04, "ffffff", glow=1).ball((-0.54, 0.53, 0.46), 0.04, "ffffff", glow=1)
    c.rope([(0, -0.27, 0.68, 0.022), (0.3, -0.24, 0.62, 0.022), (0.6, -0.12, 0.43, 0.022)], "2c5c18", twin=True)
    c.ball((0.07, 0.03, 0.62), 0.025, "2c5c18", twin=True).ball((0.58, -0.28, 0.42), (0.1, 0.06, 0.05), "f49aa8", twin=True, melt=0.03)
    return c


def turtle():
    c, skin = Clay(-32, 16, 1.0, (-0.04, 0.02)), "9cc05c"

    def plates(p, base):
        a, b = p[:, 0], p[:, 2]
        d = []
        for x, z in [(0, 0), (0.42, 0), (-0.42, 0), (0.21, 0.38), (-0.21, 0.38), (0.21, -0.38), (-0.21, -0.38), (0.63, 0.38), (-0.63, 0.38), (0.0, 0.72), (0.4, 0.72), (-0.4, 0.72)]:
            d.append(np.hypot(a - x, (b - z)))
        d = np.sort(np.array(d), axis=0)
        k = np.clip((d[1] - d[0] - 0.035) / 0.03, 0, 1)[:, None]
        mid = np.clip(1 - d[0] / 0.24, 0, 1)[:, None]
        return rgb("1f4424") * (1 - k) + k * (base * (1 - 0.6 * mid) + rgb("b4b850") * 0.6 * mid)
    for x, z in ((0.5, 0.5), (0.5, -0.42)):
        c.ball((x, -0.5, z), (0.18, 0.26, 0.2), skin, twin=True)
    c.ball((0, -0.08, 0), (0.78, 0.6, 0.72), "4c9048", shine=0.6, paint=plates)
    c.ball((0, -0.26, 0), (0.86, 0.12, 0.8), "d8cc88")
    c.ball((0, -0.4, 0), (0.7, 0.16, 0.64), "e8dca4")
    c.ball((0, -0.08, 0.9), (0.24, 0.24, 0.27), skin, shine=0.4).rope([(0, -0.3, 0.6, 0.16), (0, -0.14, 0.84, 0.17)], skin, melt=0.08)
    eyes(c, 0.17, 0.0, 1.03, 0.07)
    c.rope([(0, -0.17, 1.16, 0.014), (0.12, -0.15, 1.1, 0.014)], "4c6428", twin=True)
    return c


def shark():
    c, s = Clay(-34, 4, 1.0, (0.02, 0.04)), "4f86ac"
    c.ball((0, 0, 0), (0.5, 0.52, 0.95), s, shine=0.6)
    c.ball((0, -0.14, 0.62), (0.34, 0.3, 0.46), s, melt=0.2)
    c.ball((0, -0.3, 0.12), (0.44, 0.34, 0.84), "eef4f8", melt=0.06)
    c.rope([(0, 0.36, 0.12, 0.13), (0, 0.66, -0.12, 0.085), (0, 0.94, -0.36, 0.03)], s, melt=0.1).rope([(0, 0.4, -0.2, 0.09), (0, 0.9, -0.36, 0.03)], s, melt=0.1)
    c.rope([(0.42, -0.2, 0.0, 0.1), (0.72, -0.42, -0.22, 0.07), (0.9, -0.58, -0.42, 0.02)], s, twin=True, melt=0.08)
    c.rope([(0, -0.38, 0.84, 0.035), (0.26, -0.34, 0.62, 0.035), (0.36, -0.22, 0.42, 0.02)], "501824", twin=True)
    for i in range(4):
        c.gem((0.07 + i * 0.075, -0.35 + i * 0.012, 0.85 - i * 0.075), (0.075 + i * 0.08, -0.44 + i * 0.014, 0.87 - i * 0.075), 0.034, "ffffff", twin=True)
    eyes(c, 0.36, 0.08, 0.58, 0.075)
    for i in range(3):
        c.rope([(0.475 - 0.004 * i, 0.12, 0.16 - i * 0.11, 0.016), (0.5, -0.12, 0.13 - i * 0.11, 0.016)], "26465c", twin=True)
    return c


def gorilla():
    c, f, s = Clay(-18, 4, 1.02), "3a2f2e", "8c7468"
    c.ball((0, 0.12, -0.08), (0.72, 0.76, 0.62), f, paint=fluff("241c1c")).ball((0, 0.62, -0.12), (0.42, 0.34, 0.42), f, melt=0.15, paint=fluff("241c1c"))
    c.ball((0.72, 0.02, -0.05), (0.13, 0.19, 0.1), s, twin=True)
    c.ball((0, 0.1, 0.36), (0.46, 0.26, 0.24), s, melt=0.05)
    c.rope([(0, 0.27, 0.6, 0.11), (0.36, 0.25, 0.48, 0.1)], "6c5850", twin=True, melt=0.06)
    c.ball((0, -0.32, 0.38), (0.5, 0.36, 0.34), s, melt=0.1)
    eyes(c, 0.21, 0.1, 0.58, 0.075, "a8602c")
    c.ball((0, -0.12, 0.64), (0.22, 0.12, 0.12), "7c645a", melt=0.05).ball((0.09, -0.13, 0.75), (0.055, 0.045, 0.04), "1c1414", twin=True)
    c.rope([(0, -0.44, 0.71, 0.018), (0.2, -0.42, 0.67, 0.018), (0.32, -0.36, 0.58, 0.018)], "30201e", twin=True)
    return c


def mole():
    c, f = Clay(-14, 6, 1.0, (0, 0.03)), "5c4c54"
    c.ball((0, 0.06, 0), (0.6, 0.74, 0.56), f, paint=fluff("41353c"))
    c.ball((0, -0.02, 0.5), (0.24, 0.2, 0.28), "8a727a", melt=0.14)
    c.ball((0, 0.04, 0.78), (0.14, 0.11, 0.1), "f48ca0", shine=0.8)
    c.ball((0.045, 0.02, 0.87), 0.025, "7c2c40", twin=True)
    c.ball((0.24, 0.26, 0.46), 0.05, "0c0a10", twin=True, shine=0.6)
    c.block((0, -0.23, 0.62), (0.075, 0.07, 0.03), "fffdf4", edge=0.02)
    c.ball((0.56, -0.42, 0.42), (0.27, 0.2, 0.2), "f4a8ac", twin=True, shine=0.4)
    for i in range(4):
        x = 0.38 + i * 0.125
        c.rope([(x, -0.5, 0.56, 0.06), (x + 0.015, -0.68, 0.64, 0.05), (x + 0.03, -0.84, 0.6, 0.018)], "fbf0d8", twin=True, shine=0.6)
    return c


def elephant():
    c, s = Clay(-16, 6, 1.0, (0, 0.06)), "93a2ba"
    c.ball((0.68, 0.16, -0.12), (0.4, 0.52, 0.1), s, twin=True, rot=(0, 24, 8)).ball((0.68, 0.14, -0.02), (0.28, 0.38, 0.07), "d8a4b4", twin=True, rot=(0, 24, 8), melt=0.05)
    c.ball((0, 0.2, 0.02), (0.52, 0.56, 0.5), s).ball((0, 0.44, 0.1), (0.38, 0.32, 0.38), s, melt=0.12)
    trunk = [(0, 0.08, 0.5, 0.2), (0, -0.2, 0.6, 0.17), (0, -0.48, 0.6, 0.145), (0.06, -0.72, 0.62, 0.12), (0.24, -0.82, 0.7, 0.105), (0.4, -0.72, 0.76, 0.09)]
    c.rope(trunk, s, melt=0.07, paint=bands((0, 1, 0), 0.1, "71809a", 0.22))
    c.rope([(0.22, -0.1, 0.42, 0.085), (0.32, -0.32, 0.56, 0.07), (0.34, -0.44, 0.74, 0.025)], "fff4dc", twin=True, shine=0.7)
    eyes(c, 0.29, 0.24, 0.42, 0.08)
    return c


def mouse():
    c, s = Clay(-18, 8, 1.0, (0, -0.04)), "a89c94"
    c.ball((0.54, 0.5, -0.1), (0.4, 0.42, 0.1), s, twin=True, rot=(0, 18, -14)).ball((0.54, 0.49, 0.0), (0.29, 0.31, 0.07), "f4a8b4", twin=True, rot=(0, 18, -14), melt=0.03)
    c.ball((0, -0.14, 0), (0.58, 0.52, 0.54), s, paint=fluff("948880", 40)).ball((0, -0.28, 0.44), (0.3, 0.22, 0.32), "d8cec6", melt=0.16)
    eyes(c, 0.26, 0.0, 0.42, 0.105)
    c.ball((0, -0.2, 0.76), (0.095, 0.075, 0.07), "f0788c", shine=0.8)
    for y in (-0.04, 0.06):
        c.rope([(0.2, -0.3, 0.64, 0.012), (0.5, -0.29 + y, 0.66, 0.01), (0.86, -0.22 + y * 3, 0.5, 0.006)], "f0ece8", twin=True)
    c.block((0, -0.47, 0.6), (0.06, 0.07, 0.03), "ffffff", edge=0.02)
    return c


def giraffe():
    spots = [(0.12, -0.5, 0.22), (-0.13, -0.66, 0.22), (0.16, -0.86, 0.2), (-0.12, -0.34, 0.16), (0.28, -0.66, 0.05), (0.3, -0.36, 0.0), (-0.08, -0.98, 0.24), (0.24, 0.42, 0.2), (-0.02, 0.56, 0.22), (0.3, 0.2, 0.12), (-0.24, -0.86, 0.1)]
    c, s, n = Clay(-24, 6, 1.0, (0, -0.02)), "f2c874", "9c5a22"
    c.rope([(0, -1.2, -0.12, 0.3), (0, -0.4, -0.08, 0.24), (0, 0.1, 0, 0.24)], s, paint=dots(spots, n, 0.115))
    c.ball((0, 0.28, 0.06), (0.36, 0.36, 0.38), s, melt=0.1, paint=dots(spots, n, 0.1)).ball((0, 0.06, 0.46), (0.25, 0.21, 0.32), "fbe8c0", melt=0.16)
    c.rope([(0.15, 0.56, 0, 0.055), (0.18, 0.86, -0.04, 0.045)], s, twin=True, melt=0.03).ball((0.185, 0.9, -0.04), 0.09, "3c2416", twin=True)
    c.ball((0.5, 0.38, -0.06), (0.24, 0.09, 0.05), s, twin=True, rot=(0, 20, 18)).ball((0.5, 0.37, -0.015), (0.16, 0.05, 0.03), "f4b8a8", twin=True, rot=(0, 20, 18))
    eyes(c, 0.27, 0.3, 0.3, 0.085)
    c.ball((0.09, 0.08, 0.77), (0.03, 0.022, 0.02), "6c4028", twin=True).rope([(0, -0.05, 0.75, 0.014), (0.13, -0.03, 0.68, 0.014)], "8c5a34", twin=True)
    return c


def bird():
    c = Clay(0, 0, 0.86, (-0.12, 0.0))
    # A wing: three rows of feathers under one bone.
    for row, (many, long_, colour, tip) in enumerate(((8, 1.1, "4e98cc", "b8e2f8"), (7, 0.72, "80c4ec", "dcf4ff"), (6, 0.42, "b8e4fa", "ffffff"))):
        for i in range(many):
            t = i / (many - 1)
            x, y, a = -0.72 + 1.32 * t, 0.36 + 0.42 * math.sin(t * 2.2), math.radians(-88 + 50 * t)
            l_ = long_ * (0.72 + 0.42 * t)
            end = (x + math.cos(a) * l_, y + math.sin(a) * l_, 0.1 * row)
            mid = np.array([x, y, 0.14 * row])
            light = rgb(tip)

            def paint(p, base, mid=mid, l_=l_, light=light, a=a):
                along = np.clip(((p - mid) @ np.array([math.cos(a), math.sin(a), 0])) / l_, 0, 1)
                across = (p - mid) @ np.array([-math.sin(a), math.cos(a), 0])
                k = np.clip(along * 1.5 - 0.5, 0, 1)[:, None]
                barb = 0.93 + 0.07 * np.sign(np.sin((along * 3 + np.abs(across) * 5) * 22))
                quill = (np.abs(across) < 0.012)[:, None]
                return np.where(quill, light, (base * (1 - k) + light * k) * barb[:, None])
            c.ball(((x + end[0]) / 2, (y + end[1]) / 2, 0.14 * row + 0.012 * i), (l_ / 2, 0.105, 0.06), colour, rot=(0, 0, math.degrees(a)), paint=paint)
    c.rope([(-0.8, 0.34, 0.36, 0.11), (-0.4, 0.62, 0.38, 0.12), (0.1, 0.78, 0.38, 0.1), (0.62, 0.7, 0.36, 0.06)], "eaf8ff", shine=0.3)
    return c


def yeti():
    c, f = Clay(-14, 4, 1.0, (0, -0.02)), "f4f8fc"
    c.ball((0, 0, -0.05), (0.7, 0.72, 0.6), f, paint=fluff("c4d6e6", 30))
    for i in range(16):
        a = math.tau * (i + 0.5) / 16
        c.rope([(0.62 * math.cos(a), 0.62 * math.sin(a), 0.06, 0.15), (0.84 * math.cos(a - 0.12), 0.84 * math.sin(a - 0.12) - 0.05, 0.1, 0.035)], f, melt=0.1, paint=fluff("c4d6e6", 30))
    c.ball((0, 0.02, 0.4), (0.44, 0.38, 0.24), "7898b8", melt=0.05)
    c.rope([(0, 0.25, 0.66, 0.09), (0.34, 0.27, 0.54, 0.09)], f, twin=True, melt=0.05)
    eyes(c, 0.18, 0.08, 0.6, 0.075, "9ce4ff")
    c.ball((0, -0.06, 0.67), (0.08, 0.055, 0.05), "2c3c50", shine=0.6)
    c.rope([(0, -0.2, 0.65, 0.022), (0.22, -0.19, 0.58, 0.022)], "22303f", twin=True).gem((0.13, -0.2, 0.62), (0.13, -0.09, 0.64), 0.035, "ffffff", twin=True)
    c.rope([(0.46, 0.56, 0.05, 0.12), (0.68, 0.74, 0.06, 0.09), (0.7, 0.96, 0.08, 0.025)], "8c98a4", twin=True, shine=0.5, paint=bands((0.5, 0.8, 0), 0.09, "5c6874", 0.3))
    return c


def scorpion():
    c = Clay(0, 0, 1.0, (0.03, 0.0))
    path = [(-0.62, -0.78, 0.2), (-0.2, -0.8, 0.205), (0.2, -0.66, 0.2), (0.5, -0.36, 0.19), (0.6, 0.0, 0.18), (0.48, 0.34, 0.17), (0.2, 0.56, 0.16)]
    for i, (x, y, r) in enumerate(path):
        c.ball((x, y, 0.02 * i), (r * 1.1, r, r * 1.05), "8a48c4", shine=0.9, paint=bands((0.6, 0.8, 0), 0.5, "6a30a0", 0.3))
        if i:
            a, b = path[i - 1], path[i]
            c.ball(((a[0] + b[0]) / 2, (a[1] + b[1]) / 2, 0.02 * i), r * 0.72, "3c1a60")
    c.ball((-0.12, 0.62, 0.14), (0.27, 0.21, 0.21), "b070ec", shine=1.0)
    c.rope([(-0.3, 0.62, 0.14, 0.12), (-0.56, 0.52, 0.16, 0.075), (-0.68, 0.24, 0.18, 0.02)], "2a1040", melt=0.05, shine=1.0)
    c.rope([(-0.69, 0.0, 0.18, 0.085), (-0.685, 0.13, 0.18, 0.015)], "8cff58", glow=0.7, shine=1)
    return c


def brain():
    c = Clay(-30, 20, 1.02, (0, 0.03))

    def folds(p, base):
        q = p * 6.4
        w = np.sin(q[:, 0] * 1.1 + 1.7 * np.sin(q[:, 1] * 0.9 + q[:, 2] * 0.5)) + np.sin(q[:, 1] * 1.2 + 1.5 * np.sin(q[:, 2] * 1.0 + q[:, 0] * 0.6)) + 0.8 * np.sin(q[:, 2] * 1.1 + 1.9 * np.sin(q[:, 0] * 0.8))
        k = np.clip(np.abs(w) / 0.55, 0, 1)[:, None]
        return rgb("a83c6c") * (1 - k) + base * k

    def lobe(at, r, rot=None):
        at_, r_ = np.array(at, float), np.array(r, float)

        def shape(p):
            q = p - at_
            k0, k1 = np.linalg.norm(q / r_, axis=1), np.linalg.norm(q / (r_ * r_), axis=1)
            t = p * 6.4
            w = np.sin(t[:, 0] * 1.1 + 1.7 * np.sin(t[:, 1] * 0.9 + t[:, 2] * 0.5)) + np.sin(t[:, 1] * 1.2 + 1.5 * np.sin(t[:, 2] * 1.0 + t[:, 0] * 0.6)) + 0.8 * np.sin(t[:, 2] * 1.1 + 1.9 * np.sin(t[:, 0] * 0.8))
            return (k0 * (k0 - 1) / np.maximum(k1, 1e-6) + 0.05 * (1 - np.clip(np.abs(w) / 0.7, 0, 1))) * 0.8
        return shape
    c.rope([(0, -0.3, -0.25, 0.16), (0, -0.78, -0.3, 0.1)], "d88aa8")
    c.add(lobe((0.3, 0.12, 0), (0.42, 0.56, 0.8)), "ff9cbc", twin=True, shine=0.7, paint=folds)
    c.ball((0.24, -0.4, -0.42), (0.28, 0.22, 0.28), "e07ca0", twin=True, melt=0.03, paint=bands((0, 1, 0), 0.08, "a83c6c", 0.3))
    return c


def rhino():
    c, s = Clay(-46, 6, 1.0, (0.12, -0.02)), "8c96a6"
    c.ball((0, 0.02, -0.2), (0.5, 0.52, 0.56), s, shine=0.3).ball((0, -0.2, 0.42), (0.36, 0.32, 0.46), s, melt=0.22)
    c.ball((0.34, 0.56, -0.36), (0.13, 0.22, 0.08), s, twin=True, rot=(-10, 10, -20), melt=0.04).ball((0.35, 0.56, -0.3), (0.075, 0.14, 0.05), "c09aa4", twin=True, rot=(-10, 10, -20))
    c.rope([(0, 0.02, 0.68, 0.19), (0, 0.28, 0.84, 0.145), (0, 0.56, 0.88, 0.09), (0, 0.86, 0.78, 0.02)], "ecdcb8", melt=0.03, shine=0.7, paint=bands((0, 1, 0.1), 0.13, "bfa478", 0.25))
    c.rope([(0, 0.14, 0.36, 0.13), (0, 0.4, 0.42, 0.03)], "ecdcb8", melt=0.03, shine=0.7, paint=bands((0, 1, 0), 0.13, "bfa478", 0.25))
    eyes(c, 0.37, 0.1, 0.2, 0.065)
    c.ball((0.2, -0.16, 0.82), (0.05, 0.04, 0.04), "3a404c", twin=True)
    c.rope([(0, -0.36, 0.84, 0.016), (0.22, -0.34, 0.7, 0.016), (0.34, -0.26, 0.44, 0.016)], "454c5a", twin=True)
    c.rope([(0.46, -0.1, 0.0, 0.016), (0.5, 0.1, -0.12, 0.016)], "68727f", twin=True)
    return c


def owl():
    c, f = Clay(-14, 6, 1.0, (0, -0.02)), "8c6440"
    c.ball((0, -0.06, 0), (0.72, 0.74, 0.58), f, paint=fluff("6c4a2c", 22))
    c.rope([(0.4, 0.46, 0.12, 0.18), (0.62, 0.86, 0.08, 0.03)], "6c4a2c", twin=True, melt=0.12)
    c.ball((0.29, 0.1, 0.4), (0.35, 0.36, 0.18), "e4c898", twin=True, melt=0.05, paint=fluff("cca870", 30))
    c.ball((0.28, 0.1, 0.46), 0.23, "2c1808", twin=True)
    c.ball((0.28, 0.1, 0.5), 0.215, "ffae1c", twin=True, shine=0.8, glow=0.25)
    c.ball((0.27, 0.1, 0.66), (0.115, 0.115, 0.08), "0c0a10", twin=True, shine=0.6)
    c.ball((0.21, 0.17, 0.74), 0.04, "ffffff", glow=1).ball((-0.33, 0.17, 0.74), 0.04, "ffffff", glow=1)
    c.rope([(0, -0.03, 0.64, 0.08), (0, -0.18, 0.72, 0.055), (0, -0.28, 0.68, 0.015)], "f09a34", shine=0.8)
    for y in range(3):
        for x in range(-2 + y % 2, 3 - y % 2 * 0):
            c.rope([(x * 0.19 + (y % 2) * 0.0, -0.38 - y * 0.12, 0.52 - y * 0.06 - abs(x) * 0.07, 0.035), (x * 0.19, -0.44 - y * 0.12, 0.53 - y * 0.07 - abs(x) * 0.07, 0.01)], "e4c898")
    return c


def axolotl():
    c, s = Clay(-14, 8, 0.9, (0, 0.04)), "ffb4cc"
    for y, up, l_ in ((0.24, 0.5, 0.56), (0.0, 0.1, 0.62), (-0.22, -0.3, 0.5)):
        a = (0.52, y, -0.1)
        b = (0.52 + l_ * math.cos(up), y + l_ * math.sin(up), -0.16)
        c.rope([(*a, 0.075), (*b, 0.025)], "f06090", twin=True)
        for k in range(1, 7):
            t = k / 6.6
            p = [a[i] + (b[i] - a[i]) * t for i in range(3)]
            for side in (-1, 1):
                w = up + side * 1.05
                far = 0.2 * (1 - 0.45 * t)
                c.rope([(*p, 0.026), (p[0] + far * math.cos(w), p[1] + far * math.sin(w), p[2] + 0.03, 0.016)], "e02c70", twin=True)
    c.ball((0, 0, 0), (0.62, 0.48, 0.5), s, shine=0.5).ball((0, -0.12, 0.2), (0.52, 0.32, 0.42), "ffcadb", melt=0.12)
    eyes(c, 0.4, 0.08, 0.38, 0.075)
    c.rope([(0, -0.17, 0.64, 0.018), (0.16, -0.15, 0.61, 0.018), (0.26, -0.08, 0.55, 0.018)], "b84c78", twin=True)
    c.ball((0.4, -0.12, 0.42), (0.08, 0.045, 0.05), "ff80a8", twin=True, melt=0.03)
    return c


# -------------------------------------------------------------------- no animals from here on


def hands():
    c, s = Clay(-14, 4, 1.0, (0.06, 0.02)), "e8a884"
    c.rope([(0.02, -1.15, 0, 0.17), (0.02, -0.7, 0, 0.19)], s).block((0.02, -0.98, 0), (0.27, 0.16, 0.24), "4c8ccc", edge=0.08)
    c.block((0, -0.26, 0), (0.4, 0.4, 0.19), s, edge=0.18, melt=0.12)
    for x, y, t, r in ((-0.31, 0.5, -0.09, 0.105), (-0.1, 0.72, -0.03, 0.115), (0.12, 0.68, 0.03, 0.115), (0.32, 0.44, 0.1, 0.1)):
        c.rope([(x, 0.05, 0, r * 1.08), (x + t * 0.6, y * 0.55, 0.05, r * 1.1), (x + t, y, 0.03, r)], s, melt=0.03)
        c.ball((x + t, y + 0.03, 0.1), (r * 0.55, r * 0.7, 0.05), "ffd0b8", melt=0.02, shine=0.7)
    c.rope([(-0.3, -0.4, 0.06, 0.15), (-0.62, -0.12, 0.16, 0.125), (-0.76, 0.12, 0.2, 0.105)], s, melt=0.08)
    c.ball((-0.24, -0.4, 0.16), (0.18, 0.22, 0.12), "f0b494", melt=0.1)
    return c


def head():
    c, s = Clay(-22, 6, 1.0, (0, 0.0)), "e8b08c"
    c.rope([(0, -1.1, 0, 0.16), (0, -0.66, 0, 0.16)], s).ball((0, -1.02, 0), (0.42, 0.2, 0.24), "d85048")
    c.block((0, 0.06, 0), (0.74, 0.7, 0.66), s, edge=0.24, melt=0.04)
    c.block((0, 0.52, -0.08), (0.79, 0.3, 0.68), "5c3820", edge=0.2, paint=fluff("442814", 24)).block((0.62, 0.22, -0.2), (0.17, 0.36, 0.5), "5c3820", edge=0.12, twin=True, melt=0.06)
    c.ball((0.78, -0.02, 0.06), (0.1, 0.16, 0.12), s, twin=True)
    c.ball((0.28, 0.02, 0.6), (0.15, 0.17, 0.09), "ffffff", twin=True, shine=0.6).ball((0.26, 0.0, 0.67), (0.08, 0.1, 0.05), "2c5ca8", twin=True, shine=0.6).ball((0.26, 0.0, 0.7), (0.04, 0.055, 0.035), "0c0a10", twin=True)
    c.rope([(0.14, 0.24, 0.66, 0.03), (0.4, 0.27, 0.62, 0.03)], "442814", twin=True)
    c.ball((0, -0.14, 0.7), (0.1, 0.085, 0.1), "f0b896", melt=0.05)
    c.rope([(0, -0.38, 0.67, 0.025), (0.18, -0.35, 0.65, 0.025), (0.3, -0.27, 0.6, 0.02)], "8c4034", twin=True)
    return c


def legs():
    c = Clay(-26, 6, 1.0, (0.0, 0.02))
    blue, skin, shoe = "4a78c8", "e8b08c", "d84c40"
    c.block((0, 0.82, 0), (0.34, 0.16, 0.2), blue, edge=0.1).block((0, 0.95, 0), (0.35, 0.05, 0.21), "3c2a20", edge=0.03).block((0, 0.95, 0.2), (0.07, 0.06, 0.03), "f0c84c", edge=0.02, shine=0.8)
    for side, k in ((-1, 0.22), (1, -0.2)):
        x = side * 0.18
        c.rope([(x, 0.76, 0, 0.17), (x * 1.1, 0.1, k * 0.7, 0.14), (x * 1.15, -0.34, k * 0.55, 0.125)], blue, melt=0.04, paint=bands((0, 1, 0), 2.6, "3c64ac", 0.35))
        c.rope([(x * 1.15, -0.36, k * 0.55, 0.095), (x * 1.18, -0.72, k * 0.4, 0.085)], skin)
        c.rope([(x * 1.18, -0.72, k * 0.4, 0.11), (x * 1.18, -0.8, k * 0.4, 0.115)], "f4f4f4")
        c.ball((x * 1.18, -0.9, k * 0.4 + 0.14), (0.15, 0.12, 0.28), shoe, shine=0.6).block((x * 1.18, -1.0, k * 0.4 + 0.12), (0.15, 0.035, 0.28), "f8f8f8", edge=0.03)
    return c


def arms():
    c, s, t = Clay(-10, 4, 1.0, (0, 0.06)), "e8a884", "d85048"
    c.ball((0, 0.62, 0.02), (0.22, 0.25, 0.22), s).ball((0, 0.76, -0.03), (0.24, 0.18, 0.24), "5c3820").ball((0.08, 0.61, 0.22), 0.028, "0c0a10", twin=True)
    c.rope([(0, 0.4, 0, 0.12), (0, 0.3, 0, 0.12)], s)
    c.block((0, -0.22, 0), (0.33, 0.54, 0.2), t, edge=0.16)
    c.rope([(0.26, 0.14, 0, 0.15), (0.56, 0.24, 0.04, 0.12)], t, twin=True, melt=0.06).rope([(0.56, 0.24, 0.04, 0.105), (0.78, 0.4, 0.06, 0.095), (0.82, 0.68, 0.1, 0.085)], s, twin=True, melt=0.02).ball((0.82, 0.8, 0.1), 0.135, s, twin=True, melt=0.04)
    c.rope([(0.26, -0.28, 0, 0.14), (0.54, -0.36, 0.04, 0.115)], t, twin=True, melt=0.06).rope([(0.54, -0.36, 0.04, 0.1), (0.76, -0.46, 0.08, 0.09), (0.84, -0.7, 0.16, 0.08)], s, twin=True, melt=0.02).ball((0.85, -0.82, 0.18), 0.13, s, twin=True, melt=0.04)
    c.block((0, -0.82, 0), (0.33, 0.14, 0.2), "3c5488", edge=0.08)
    return c


def eye():
    c, l_ = Clay(-10, 2, 1.0), "9c64c8"
    lines = rgb("e88cff")

    def iris(p, base):
        x, y = p[:, 0], p[:, 1]
        r, w = np.hypot(x, y), np.arctan2(y, x)
        ray = 0.75 + 0.25 * np.sin(w * 17 + 3 * np.sin(w * 5))
        k = np.clip(r / 0.34, 0, 1)[:, None]
        tone = (lines * (1 - k) + rgb("5a1cb0") * k) * ray[:, None]
        tone = np.where((r > 0.3)[:, None], rgb("240a4c"), tone)
        tone = np.where((r < 0.13)[:, None], rgb("08060c"), tone)
        return np.where((r < 0.35)[:, None], tone, base)
    c.ball((0, 0, 0), 0.62, "fbf6f2", shine=1.0, paint=iris)
    for s in (-1, 1):
        for i in range(8):
            a, b = math.radians(-78 + i * 156 / 8), math.radians(-78 + (i + 1) * 156 / 8)
            f = lambda q: (0.86 * math.sin(q), s * (0.5 * math.cos(q) ** 1.1 + 0.02), 0.62 * math.cos(q) * 0.62 + 0.1)  # noqa: E731
            c.rope([(*f(a), 0.15), (*f(b), 0.15)], l_, melt=0.04)
    for i in range(5):
        a = math.radians(-50 + i * 25)
        c.rope([(0.8 * math.sin(a), 0.5 * math.cos(a) + 0.12, 0.42, 0.035), (1.02 * math.sin(a), 0.62 * math.cos(a) + 0.32, 0.5, 0.012)], "38184c")
    c.ball((-0.16, 0.17, 0.57), 0.075, "ffffff", glow=1).ball((0.13, -0.14, 0.6), 0.035, "ffffff", glow=1)
    return c


def crystal():
    c = Clay(-12, 8, 1.0, (0, 0.06))

    def light(p, base):
        k = np.clip((p[:, 1] + 0.8) / 1.7, 0, 1)[:, None]
        vein = (np.abs(((p[:, 0] * 1.4 + p[:, 1] * 0.9 + p[:, 2]) * 2.4) % 1 - 0.5) < 0.04)[:, None]
        return np.where(vein, rgb("e8ffff"), rgb("1c5cb8") * (1 - k) + rgb("9cf4ff") * k)
    for foot, tip, r in (((0, -0.7, 0), (0.05, 0.98, 0.02), 0.25), ((0.2, -0.7, 0.06), (0.62, 0.5, 0.12), 0.18), ((-0.2, -0.7, 0.08), (-0.6, 0.62, 0.1), 0.19), ((0.3, -0.72, 0.16), (0.94, -0.02, 0.24), 0.13), ((-0.3, -0.72, 0.16), (-0.92, 0.06, 0.24), 0.14), ((0.04, -0.72, 0.26), (0.18, 0.2, 0.46), 0.14), ((-0.12, -0.72, 0.26), (-0.28, -0.02, 0.5), 0.11)):
        c.gem(foot, tip, r, "6cd8f0", shine=1.0, glow=0.3, paint=light)
    c.ball((0, -0.82, 0.05), (0.72, 0.2, 0.42), "545c70").ball((0.42, -0.84, 0.3), (0.26, 0.14, 0.2), "6a7288", melt=0.05).ball((-0.4, -0.84, 0.32), (0.28, 0.15, 0.2), "485064", melt=0.05)
    return c


def ember():
    c = Clay(0, 0, 1.0, (0, 0.05))

    def fire(p, base):
        y = np.clip((p[:, 1] + 0.95) / 1.9 + 0.12 * np.sin(p[:, 0] * 9), 0, 1)[:, None]
        r = np.clip(1.15 - np.hypot(p[:, 0] * 1.5, (p[:, 1] + 0.42) * 1.0), 0, 1)[:, None]
        hot = np.clip(r * 1.5 - 0.4, 0, 1)
        return (rgb("ff7a18") * (1 - y) + rgb("d82c10") * y) * (1 - hot) + rgb("ffd84c") * hot
    # A drop of blood that burns.
    c.ball((0, -0.38, 0), (0.6, 0.56, 0.42), "ff7a18", glow=0.45, shine=0.9, paint=fire)
    c.rope([(0, -0.2, 0, 0.44), (-0.06, 0.24, 0, 0.28), (0.06, 0.62, 0, 0.13), (-0.04, 0.98, 0, 0.015)], "ff7a18", melt=0.1, glow=0.45, shine=0.9, paint=fire)
    c.rope([(0.42, -0.16, 0, 0.18), (0.6, 0.18, 0, 0.09), (0.52, 0.46, 0, 0.012)], "ff7a18", melt=0.1, glow=0.45, paint=fire).rope([(-0.4, -0.12, 0, 0.18), (-0.6, 0.2, 0, 0.1), (-0.56, 0.58, 0, 0.012)], "ff7a18", melt=0.1, glow=0.45, paint=fire)
    c.rope([(0, -0.62, 0.36, 0.2), (0.0, -0.32, 0.38, 0.13), (0.03, -0.04, 0.36, 0.015)], "fff4b0", glow=1, melt=0.03)
    return c


def glow():
    c = Clay(-12, 14, 1.0, (0, -0.02))

    def shine(p, base):
        k = np.clip((p[:, 1] - 0.0) / 0.75, 0, 1)[:, None]
        rib = (0.5 + 0.5 * np.cos(np.arctan2(p[:, 0], p[:, 2]) * 10))[:, None] ** 3
        return (rgb("18a8b0") * (1 - k) + rgb("8cffe0") * k) * (1 - 0.35 * rib) + rgb("d0fff4") * 0.2 * rib
    # A jellyfish.
    c.ball((0, 0.3, 0), (0.7, 0.56, 0.66), "40e0c0", glow=0.4, shine=1.0, paint=shine)
    c.ball((0, 0.04, 0), (0.7, 0.12, 0.66), "20808c", glow=0.3)
    for i in range(9):
        a = math.tau * i / 9
        x, z = 0.62 * math.sin(a), 0.58 * math.cos(a)
        c.ball((x * 1.06, 0.08, z * 1.06), 0.075, "e0fff8", glow=1)
    for i in range(7):
        x, z = -0.48 + i * 0.16, 0.26 * math.cos(i * 1.9)
        c.rope([(x + 0.07 * math.sin(k * 1.5 + i), 0.02 - k * 0.15 * (1 + 0.12 * math.sin(i * 2.2)), z, 0.05 - k * 0.006) for k in range(7)], "50e8d8" if i % 2 else "58a8f8", glow=0.55, shine=0.5)
    for x, y, z in ((0.2, 0.62, 0.44), (-0.24, 0.52, 0.56), (0.36, 0.36, 0.52), (-0.02, 0.32, 0.66)):
        c.ball((x, y, z), 0.05, "ffffff", glow=1)
    return c


def plant():
    c = Clay(-10, 10, 1.0, (0, 0.04))

    def green(mid, a):
        way, side = np.array([math.cos(a), math.sin(a), 0]), np.array([-math.sin(a), math.cos(a), 0])

        def paint(p, base):
            q = p - np.array(mid)
            x, y = q @ side, q @ way
            vein = (np.abs(x) < 0.016) | (np.abs(((y * 1.0 - np.abs(x) * 0.8) * 6) % 1 - 0.5) < 0.07)
            return np.where(vein[:, None], rgb("b8ec80"), base)
        return paint
    c.rope([(0.0, -1.1, 0, 0.055), (0.05, -0.6, 0, 0.055), (-0.02, 0.1, 0, 0.045)], "4c8c38")
    for at, a, l_, w, tone in (((-0.44, -0.46, 0.04), 150, 0.46, 0.2, "3f9c3c"), ((0.48, -0.36, 0.04), 32, 0.46, 0.2, "52b044"), ((0.36, -0.82, 0.1), -4, 0.36, 0.16, "3f9c3c"), ((-0.34, -0.86, 0.1), 184, 0.34, 0.15, "52b044")):
        c.ball(at, (l_, w, 0.05), tone, rot=(24, 0, a), shine=0.6, paint=green(at, math.radians(a)))
    petal = rgb("d83c80")
    for i in range(6):
        a = math.tau * i / 6 + 0.26

        def paint(p, base, a=a):
            k = np.clip(1 - np.hypot(p[:, 0], p[:, 1] - 0.34) / 0.44, 0, 1)[:, None]
            return base * (1 - k) + petal * k
        c.ball((0.4 * math.cos(a), 0.34 + 0.4 * math.sin(a), 0.1), (0.31, 0.215, 0.075), "ffa8cc", rot=(0, -16, math.degrees(a)), shine=0.4, paint=paint)
    c.ball((0, 0.34, 0.2), (0.2, 0.2, 0.13), "f8c02c", paint=dots([(x * 0.09, 0.34 + y * 0.09, 0.3) for x in (-1, 0, 1) for y in (-1, 0, 1)], "c87c14", 0.028))
    return c


def horns():
    c = Clay(-14, 8, 1.0, (0, 0.0))
    s = "e8b08c"
    c.block((0, -0.2, -0.05), (0.44, 0.52, 0.42), s, edge=0.2).block((0, 0.16, -0.1), (0.48, 0.24, 0.45), "3a2220", edge=0.16, paint=fluff("281614", 24))
    c.ball((0.18, -0.16, 0.36), (0.085, 0.07, 0.05), "ffffff", twin=True).ball((0.17, -0.165, 0.4), (0.045, 0.055, 0.03), "c02c20", twin=True, glow=0.4)
    c.rope([(0.08, -0.06, 0.4, 0.028), (0.28, 0.0, 0.36, 0.028)], "281614", twin=True).rope([(0, -0.44, 0.38, 0.02), (0.14, -0.42, 0.36, 0.02), (0.2, -0.37, 0.34, 0.016)], "7c342c", twin=True)
    spiral = []
    for k in range(26):
        t = k / 25
        a, r = 2.2 - 5.6 * t, 0.42 - 0.24 * t
        spiral.append((0.56 + 0.05 * t + r * math.cos(a) * 0.95, 0.2 + r * math.sin(a), 0.02 + 0.3 * t, 0.175 * (1 - t) ** 0.75 + 0.012))
    pts = np.array(spiral)

    def rings(p, base):
        near = np.argmin(np.linalg.norm(p[:, None] - pts[None, :, :3], axis=2), axis=1)
        a = np.arctan2(p[:, 1] - 0.2, p[:, 0] - 0.58)
        k = np.clip((np.cos(a * 15) - 0.45) * 4, 0, 1)[:, None] * 0.6
        t = (near / 25)[:, None]
        tone = rgb("7c6450") * (1 - t) + rgb("f0e0bc") * t
        return tone * (1 - k) + rgb("4a3a2e") * k
    c.rope(spiral, "c0a47c", twin=True, shine=0.6, paint=rings)
    return c


def dragon():
    c = Clay(-6, 4, 0.98, (0, 0.0))
    wrist = (-0.34, 0.66, 0.1)
    tips = [(0.92, 0.66, -0.05), (0.96, 0.02, -0.05), (0.62, -0.56, 0), (0.08, -0.88, 0.02), (-0.62, -0.7, 0.06)]

    def skin(p, base):
        r = np.hypot(p[:, 0] - wrist[0], p[:, 1] - wrist[1])
        k = np.clip(r / 1.5, 0, 1)[:, None]
        w = np.arctan2(p[:, 1] - wrist[1], p[:, 0] - wrist[0])
        vein = (np.abs(np.sin(w * 13 + np.sin(r * 9))) < 0.09)[:, None]
        return (rgb("7c1420") * (1 - k) + rgb("f0603c") * k) * np.where(vein, 0.62, 1)

    # Membrane: a thin sheet, cut out in arcs between the fingers.
    def sheet(p):
        x, y, z = p[:, 0], p[:, 1], p[:, 2]
        best = np.full(len(p), -9.0)
        inside = np.full(len(p), 9.0)
        for a, b in zip(tips[:-1], tips[1:]):
            tri = np.array([wrist[:2], a[:2], b[:2]])
            d = np.full(len(p), -9.0)
            for i in range(3):
                q, r = tri[i], tri[(i + 1) % 3]
                e = r - q
                n = np.array([-e[1], e[0]]) / np.hypot(*e)
                d = np.maximum(d, (x - q[0]) * n[0] + (y - q[1]) * n[1])
            mid = (np.array(a[:2]) + np.array(b[:2])) / 2
            out = mid + (mid - np.array(wrist[:2])) * 0.16
            half = np.hypot(a[0] - b[0], a[1] - b[1]) / 2
            d = np.maximum(d, half * 0.92 - np.hypot(x - out[0], y - out[1]))
            inside = np.minimum(inside, d)
        return np.maximum(inside, np.abs(z - 0.02 - 0.05 * np.sin(x * 5)) - 0.03) * 0.7
    c.add(sheet, "c83028", shine=0.35, paint=skin)
    for t in tips:
        m = [(wrist[i] + t[i]) / 2 for i in range(3)]
        c.rope([(*wrist, 0.065), (m[0] + 0.03, m[1] + 0.05, 0.12, 0.05), (*t, 0.014)], "8a1c24", shine=0.6)
    c.rope([(-0.92, -0.78, 0.08, 0.15), (-0.8, -0.1, 0.12, 0.125), (*wrist, 0.1)], "a82830", shine=0.6, paint=bands((0.2, 1, 0), 0.1, "6c1820", 0.3))
    c.rope([(-0.36, 0.7, 0.1, 0.08), (-0.5, 0.88, 0.14, 0.05), (-0.46, 1.02, 0.18, 0.01)], "f4e4c0", shine=0.7)
    return c


def tentacles():
    c = Clay(-6, 6, 0.96, (0, 0.02))

    def arm(foot, lean, high, r, side, curl, colour, z):
        """Straight up in a bow, then rolled up at the end."""
        pts, x, y, a = [], foot, -0.98, math.radians(90 + lean)
        for k in range(40):
            t = k / 39
            pts.append((x, y, z + 0.05 * math.sin(t * 6), r * (1 - t) ** 0.72 + 0.014))
            a += math.radians(side * (-lean * side * 0.05 + (1.5 if t < 0.45 else curl * (0.6 + t))))
            x, y = x + math.cos(a) * high / 39, y + math.sin(a) * high / 39
        c.rope(pts, colour, shine=0.9, paint=dots([(p[0] + side * p[3] * 0.5, p[1], p[2] + p[3] * 0.8) for p in pts[2:26:5]], "5434a4", 0.05))
        for k in range(2, 34, 3):
            (px, py, pz, w), (qx, qy, _, _) = pts[k], pts[k + 1]
            n = math.hypot(qx - px, qy - py)
            ox, oy = -side * -(qy - py) / n * -1, -side * (qx - px) / n * -1
            c.ball((px + ox * w * 0.62, py + oy * w * 0.62, pz + w * 0.66), (w * 0.38, w * 0.38, w * 0.26), "ffd8ea", shine=0.7).ball((px + ox * w * 0.68, py + oy * w * 0.68, pz + w * 0.88), (w * 0.19, w * 0.19, w * 0.1), "a8487c")
    arm(-0.05, 26, 3.1, 0.27, -1, 13, "9468ec", 0.0)
    arm(-0.4, 24, 1.5, 0.16, 1, 14, "7c54d8", 0.16)
    arm(0.42, -26, 1.35, 0.15, -1, 14, "7c54d8", 0.2)
    c.ball((0, -1.04, 0.1), (0.66, 0.18, 0.4), "5c38b0", melt=0.08, shine=0.6)
    return c


def metal():
    c, s, d = Clay(-10, 6, 1.0, (0.04, 0.02)), "b8c6d6", "3c4656"
    c.block((0, -0.3, 0), (0.36, 0.34, 0.2), s, edge=0.1, shine=1.0)
    c.block((0, -0.32, 0.2), (0.22, 0.2, 0.04), d, edge=0.03, shine=0.7).ball((0, -0.32, 0.25), (0.11, 0.11, 0.05), "50e0ff", glow=0.9)
    for x, y in ((-0.28, 0.42), (-0.09, 0.62), (0.1, 0.6), (0.29, 0.4)):
        for k in range(3):
            a, b = 0.04 + (y - 0.04) * k / 3, 0.04 + (y - 0.04) * (k + 0.8) / 3
            c.block((x * (1 + 0.08 * k), (a + b) / 2, 0.04 + 0.03 * k), (0.078, (b - a) / 2, 0.085), s, edge=0.035, shine=1.0)
            c.ball((x * (1 + 0.08 * k), a - 0.02, 0.04 + 0.03 * k), (0.06, 0.05, 0.075), d, shine=0.6)
    for k, (x, y) in enumerate(((-0.46, -0.34), (-0.6, -0.12), (-0.66, 0.1))):
        c.block((x, y, 0.14), (0.085, 0.115, 0.09), s, edge=0.035, rot=(0, 0, 28 - 14 * k), shine=1.0)
    c.block((0, -0.68, 0), (0.25, 0.06, 0.17), d, edge=0.04).block((0, -0.9, 0), (0.33, 0.17, 0.22), "d84438", edge=0.07, shine=0.9).block((0, -0.77, 0), (0.35, 0.025, 0.24), "f0f4f8", edge=0.02, shine=1.0)
    for x in (-0.26, 0.26):
        c.ball((x, -0.52, 0.2), 0.04, "f0f4f8", shine=1.0).ball((x, -0.1, 0.2), 0.04, "f0f4f8", shine=1.0)
    return c


def spider():
    c = Clay(0, 14, 1.0, (0, 0.02))
    b = "3a2a34"
    c.ball((0, 0.14, -0.12), (0.4, 0.42, 0.36), b, shine=0.9, paint=dots([(0, 0.32, 0.18), (0, 0.12, 0.26), (0.1, 0.4, 0.12), (-0.1, 0.4, 0.12), (0.09, 0.04, 0.24), (-0.09, 0.04, 0.24)], "f03848", 0.085))
    c.ball((0, -0.3, 0.12), (0.27, 0.24, 0.25), b, shine=0.9)
    for i, (kx, ky, fx, fy) in enumerate(((0.56, 0.72, 0.92, 0.5), (0.7, 0.38, 1.0, 0.02), (0.68, 0.0, 0.98, -0.5), (0.5, -0.24, 0.66, -0.92))):
        c.rope([(0.2, -0.18 + 0.04 * (1.5 - i), 0.06, 0.06), (kx, ky, 0.22, 0.075), (fx, fy, 0.06, 0.02)], b, twin=True, shine=0.9, paint=bands((0.5, 0.6, 0), 0.34, "b03044", 0.3))
        c.ball((kx, ky, 0.22), 0.09, "c83848", twin=True, shine=0.9)
    for x, y, r in ((0.07, -0.26, 0.055), (0.17, -0.2, 0.045), (0.06, -0.14, 0.035), (0.14, -0.33, 0.035)):
        c.ball((x, y, 0.36 - x * 0.35), r, "ff4c50", twin=True, glow=0.6, shine=1.0)
    c.rope([(0.07, -0.46, 0.3, 0.05), (0.06, -0.62, 0.34, 0.012)], "f0e0d0", twin=True, shine=0.8)
    return c


def antlers():
    c, s, h = Clay(-10, 4, 0.98, (0, -0.06)), "b07c4c", "e8d0a4"
    for pts in ([(0.16, 0.02, 0, 0.085), (0.4, 0.26, 0, 0.08), (0.66, 0.5, 0.02, 0.07), (0.72, 0.84, 0.06, 0.05), (0.6, 1.12, 0.1, 0.012)], [(0.36, 0.22, 0, 0.06), (0.3, 0.44, 0.14, 0.045), (0.34, 0.66, 0.2, 0.01)], [(0.58, 0.44, 0.02, 0.06), (0.48, 0.66, 0.1, 0.045), (0.46, 0.92, 0.14, 0.01)], [(0.7, 0.62, 0.03, 0.055), (0.88, 0.76, 0.06, 0.04), (0.96, 0.98, 0.08, 0.01)]):
        c.rope(pts, h, twin=True, melt=0.04, shine=0.5, paint=bands((0.6, 1, 0.3), 0.09, "c4a070", 0.25))
    c.ball((0, -0.12, 0), (0.34, 0.34, 0.34), s, paint=fluff("986840", 30)).ball((0, -0.46, 0.3), (0.2, 0.3, 0.3), "d8b080", melt=0.18)
    c.ball((0.46, -0.06, -0.04), (0.25, 0.1, 0.07), s, twin=True, rot=(0, 20, 14)).ball((0.46, -0.07, 0.01), (0.16, 0.055, 0.04), "f0c0ac", twin=True, rot=(0, 20, 14))
    eyes(c, 0.22, -0.16, 0.26, 0.075)
    c.ball((0, -0.56, 0.58), (0.12, 0.085, 0.07), "2c1c18", shine=1.0)
    c.rope([(0, -0.68, 0.55, 0.012), (0.1, -0.7, 0.5, 0.012)], "6c4830", twin=True)
    return c


def fox():
    c, s = Clay(-16, 6, 1.0, (0, -0.02)), "f08434"
    c.rope([(0.44, 0.34, -0.06, 0.24), (0.56, 0.66, -0.06, 0.14), (0.62, 0.92, -0.06, 0.02)], s, twin=True, paint=lambda p, base: np.where((p[:, 1] > 0.68)[:, None], rgb("2c1a14"), base)).rope([(0.44, 0.4, 0.1, 0.13), (0.55, 0.68, 0.05, 0.05)], "ffe8d0", twin=True)
    c.ball((0, 0, 0), (0.66, 0.56, 0.52), s, paint=fluff("e0702c", 30)).rope([(0.4, -0.12, 0.2, 0.24), (0.74, -0.28, 0.1, 0.03)], "fff4e6", twin=True, melt=0.1)
    c.ball((0, -0.22, 0.44), (0.26, 0.2, 0.36), "fff4e6", melt=0.14).ball((0, -0.06, 0.44), (0.13, 0.13, 0.36), s, melt=0.1)
    c.ball((0, -0.14, 0.82), (0.095, 0.075, 0.07), "1c1214", shine=1.0)
    eyes(c, 0.27, 0.06, 0.44, 0.09, "f0b030")
    c.rope([(0, -0.3, 0.74, 0.014), (0.14, -0.31, 0.66, 0.014)], "8c4c2c", twin=True)
    return c


def bones():
    c, s = Clay(-16, 8, 1.0, (0, 0.02)), "f2ead6"
    c.rope([(0, 0.56, 0.42, 0.09), (0, 0.1, 0.5, 0.085), (0, -0.2, 0.46, 0.05)], s, shine=0.5)
    for y in range(9):
        c.ball((0, 0.86 - y * 0.21, -0.28), (0.12, 0.085, 0.12), "dccfae")
    for r in range(5):
        y, w = 0.56 - r * 0.24, (0.56, 0.68, 0.74, 0.74, 0.66)[r]
        reach = 0.04 if r < 3 else 0.2 + 0.16 * (r - 3)
        pts = [(0.06, y + 0.14, -0.3, 0.06)]
        for k in range(9):
            a = math.radians(-50 + k * (128 if r < 3 else 116) / 8)
            pts.append((w * math.cos(a) if k < 8 else reach, y - 0.02 - 0.03 * k + (0.07 if k == 8 and r < 3 else 0), 0.46 * math.sin(a), 0.07 - 0.003 * k))
        c.rope(pts, s, twin=True, shine=0.5)
    c.rope([(0.06, 0.66, 0.42, 0.06), (0.4, 0.78, 0.26, 0.05), (0.74, 0.74, 0.04, 0.075)], s, twin=True, shine=0.5)
    return c


def storm():
    c = Clay(-12, 4, 1.0, (0, 0.06))

    def hot(p, base):
        k = np.clip((p[:, 1] - 0.1) / 0.75, 0, 1)[:, None]
        return rgb("2c78f0") * (1 - k) + rgb("c8f6ff") * k
    c.block((0, -0.42, 0), (0.44, 0.42, 0.4), "e8b08c", edge=0.2)
    c.ball((0.17, -0.42, 0.38), (0.085, 0.09, 0.05), "ffffff", twin=True, shine=0.6).ball((0.17, -0.42, 0.42), (0.045, 0.055, 0.03), "2c8cf0", twin=True, glow=0.5)
    c.rope([(0.08, -0.26, 0.4, 0.028), (0.28, -0.22, 0.36, 0.028)], "2450a8", twin=True).rope([(0, -0.66, 0.39, 0.02), (0.16, -0.62, 0.37, 0.02)], "8c4034", twin=True)
    for x, z, tx, ty, r in ((0, -0.1, 0.02, 1.0, 0.2), (-0.24, -0.05, -0.42, 0.92, 0.18), (0.24, -0.05, 0.44, 0.88, 0.18), (-0.4, 0, -0.84, 0.58, 0.16), (0.4, 0, 0.86, 0.54, 0.16), (-0.13, 0.26, -0.22, 0.66, 0.15), (0.14, 0.26, 0.24, 0.62, 0.15), (-0.34, 0.2, -0.6, 0.36, 0.13), (0.34, 0.2, 0.62, 0.34, 0.13)):
        mx, my = x + (tx - x) * 0.5, -0.06 + (ty + 0.06) * 0.5
        k = 0.075 if tx > 0 else -0.075
        c.rope([(x, -0.08, z, r), (mx + k, my, z * 1.2, r * 0.62), (mx - k * 0.3, my + 0.06, z * 1.2, r * 0.56), (tx, ty, z * 1.3, 0.012)], "58b8ff", melt=0.03, glow=0.45, shine=0.8, paint=hot)
    for s in (-1, 1):
        c.rope([(s * 0.66, -0.1, 0.2, 0.03), (s * 0.82, -0.26, 0.2, 0.03), (s * 0.7, -0.32, 0.2, 0.03), (s * 0.88, -0.58, 0.2, 0.008)], "fff4a0", glow=1)
    return c


ICONS = [muscles, cheetah, frog, turtle, shark, gorilla, mole, elephant, mouse, giraffe, bird, yeti, scorpion, brain, rhino, owl, axolotl, hands, head, legs, arms, eye, crystal, ember, glow, plant, horns, dragon, tentacles, metal, spider, antlers, fox, bones, storm]


def draw(icon):
    icon().render().save(OUT / f"{icon.__name__}.png")
    # Drawn smaller than it is, so it has to be smoothed.
    (OUT / f"{icon.__name__}.png.mcmeta").write_text(json.dumps({"texture": {"blur": True}}) + "\n")


if __name__ == "__main__":
    from multiprocessing import Pool
    OUT.mkdir(parents=True, exist_ok=True)
    with Pool() as pool:
        pool.map(draw, [i for i in ICONS if len(sys.argv) < 2 or i.__name__ in sys.argv[1:]])
