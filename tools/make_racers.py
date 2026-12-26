"""Builds the sports cars: a real surface for every one of them instead of boxes, and one texture per colour.

    python3 tools/make_racers.py [name ...]

Writes racers/<name>.bin (faces), racers/<name>.json (where people, wheels, lamps and exhausts are) and the textures.
"""
import colorsys
import json
import math
import pathlib
import struct
import sys

import numpy as np
from PIL import Image

import racer_shapes
from racer_shapes import Model, curve, ell, line, lines, poly, rgb, rotate, text

OUT = pathlib.Path(__file__).resolve().parent.parent / 'src/main/resources/assets/lockout'
HEAD, TAIL = 1, 2
# Points around half a wheel arch
RING = 23
BLACK, RUBBER, CARBON, DARK = '101113', '1a1a1c', '1d1f23', '26282c'


def dim(c, f):
    c = rgb(c) if isinstance(c, str) else c
    return np.clip(c * f, 0, 255)


class Car:
    """Everything that all of them have in common. The numbers come from the subclasses."""
    name = ''
    colours = ()
    scale = (1.15, 1.15, 1.15)
    axles = (1.2285, -1.2285)
    radius = (0.345, 0.36)
    tyre = (0.26, 0.31)
    track = (0.90, 0.93)
    arch = 0.045
    flare = 0.012
    round = 2.0
    make = staticmethod(curve)
    seat = (0.37, 0.0, -0.18)
    wheel_at = (0.37, 0.80, 0.36)
    cabin = (-0.75, 0.70)
    plate = 'B GT 3 '
    inside = '1b1c20'
    caliper = 'd8a514'

    def __init__(self, paint, seed=4):
        self.paint = paint
        self.m = Model(seed)
        for k in ('hc', 'hs', 'ws', 'ww', 'hw', 'wb', 'hb', 'gc', 'gr', 'gw', 'gb', 'gy'):
            setattr(self, 'c_' + k, self.make(getattr(self, k)))

    # ---- body

    def wheel_y(self, i):
        return self.radius[i]

    def cut(self, z):
        """The lowest point of the side: the sill, or the edge of the hole for a wheel."""
        y = float(self.c_hb(z))
        for i in (0, 1):
            r, d = self.radius[i] + self.arch, abs(z - self.axles[i])
            if d < r:
                y = max(y, self.wheel_y(i) + math.sqrt(r * r - d * d))
        return y

    def side(self, z):
        """The uncut side as points from the shoulder down to the sill."""
        ws, hs, ww, hw, wb, hb = (float(f(z)) for f in (self.c_ws, self.c_hs, self.c_ww, self.c_hw, self.c_wb, self.c_hb))
        hw = min(hw, hs - 0.005)
        e = 2 / self.round
        out = []
        for a in np.linspace(0, math.pi / 2, 20):
            out.append((ws + (ww - ws) * math.sin(a) ** e, hw + (hs - hw) * math.cos(a) ** e))
        for s in np.linspace(0, 1, 20)[1:]:
            out.append((ww - (ww - wb) * s ** self.tuck, hw + (hb - hw) * s))
        for k, (x, y) in enumerate(out):
            for i in (0, 1):
                d = math.hypot(z - self.axles[i], y - self.wheel_y(i)) - self.radius[i] - self.arch
                out[k] = (out[k][0] + self.flare * math.exp(-(max(d, 0) / 0.07) ** 2), y)
        return np.array(out)
    tuck = 1.6

    def section(self, z):
        """Half of the car from the middle of the top around the shoulder to the edge below."""
        hc, hs, ws = float(self.c_hc(z)), float(self.c_hs(z)), float(self.c_ws(z))
        top = [(ws * t, hc + (hs - hc) * t ** self.crown) for t in np.interp(self.across()[:self.TOP], range(7), (0, 0.2, 0.4, 0.57, 0.72, 0.84, 0.93))]
        side = self.side(z)
        y0 = self.cut(z)
        keep = side[side[:, 1] > y0 + 1e-6]
        if len(keep) < len(side):
            k = len(keep)
            a, b = side[k - 1], side[k]
            f = (a[1] - y0) / max(1e-9, a[1] - b[1])
            keep = np.vstack([keep, a + (b - a) * f])
        far = np.concatenate([[0], np.cumsum(np.linalg.norm(np.diff(keep, axis=0), axis=1))])
        q = np.linspace(0, far[-1], self.SIDE)
        return np.vstack([top, np.stack([np.interp(q, far, keep[:, 0]), np.interp(q, far, keep[:, 1])], 1)])
    crown = 2.6
    TOP, SIDE = 10, 22

    def across(self):
        """What the painters call t: 0 in the middle, 6 at the end of the top, 7 at the shoulder and 21 at the sill."""
        return np.concatenate([np.linspace(0, 6, self.TOP), np.linspace(7, 21, self.SIDE)])

    def stations(self):
        lo, hi = self.hc[0][0], self.hc[-1][0]
        lo, hi = min(lo, hi), max(lo, hi)
        n = 72
        z = list(np.linspace(lo + 0.16, hi - 0.16, n))
        z += [lo + d for d in (0, 0.012, 0.03, 0.055, 0.085, 0.12)] + [hi - d for d in (0, 0.012, 0.03, 0.055, 0.085, 0.12)]
        for i in (0, 1):
            r, c = self.radius[i] + self.arch, self.axles[i]
            ring = [c + r * math.cos(w) for w in np.linspace(0, math.pi, RING)]
            z = [v for v in z if abs(v - c) > r + 0.025]
            z += ring + [c - r - 0.002, c + r + 0.002]
        return sorted(z)

    def body(self):
        m = self.m
        m.group, m.shine = 'body', 255
        zs = self.stations()
        half = [self.section(z) for z in zs]
        pts, t = [], []
        k = len(half[0])
        for z, h in zip(zs, half):
            right = [(-x, y, z) for x, y in h[:0:-1]]
            pts.append(right + [(x, y, z) for x, y in h])
        at = self.across()
        t = np.repeat(np.concatenate([-at[:0:-1], at])[None], len(zs), 0)
        m.grid(pts, 'body', self.paint_body, t=t, flip=True)
        # The two ends
        for end in (0, -1):
            h, z = half[end], zs[end]
            m.grid([[(x, y, z) for x, y in h], [(-x, y, z) for x, y in h]], 'body', self.paint_body, t=np.zeros((2, k)) + 20, flip=end != 0)
        # Dark holes for the wheels, and a flat belly
        m.shine = 0
        dark = m.flat('0c0c0d', 0.1)
        for i in (0, 1):
            r, c = self.radius[i] + self.arch, self.axles[i]
            ring = [c + r * math.cos(w) for w in np.linspace(0, math.pi, RING)]
            edge = [self.section(z)[-1] for z in ring]
            for s in (1, -1):
                # Under a low bonnet the hole has to be lower towards the middle.
                inner = [min(e[1], float(self.c_hc(z)) - 0.04) for z, e in zip(ring, edge)]
                m.grid([[(s * e[0], e[1], z), (s * 0.4, y, z)] for z, e, y in zip(ring, edge, inner)], 'flat', dark, flip=s < 0, dense=8)
                m.grid([[(s * 0.4, y, z), (s * 0.4, 0.14, z)] for z, y in zip(ring, inner)], 'flat', dark, flip=s < 0, dense=8)
        lo, hi = zs[0], zs[-1]
        ends = [lo, self.axles[1] - self.radius[1] - self.arch, self.axles[1] + self.radius[1] + self.arch, self.axles[0] - self.radius[0] - self.arch, self.axles[0] + self.radius[0] + self.arch, hi]
        for a, b, hole in zip(ends, ends[1:], (0, 1, 0, 1, 0)):
            row = []
            for z in np.linspace(a, b, 9 if not hole else 2):
                e = self.section(z + (0.003 if z == a else -0.003 if z == b else 0))[-1]
                w = 0.4 if hole else e[0]
                y = max(0.13, float(self.c_hb(z)))
                row.append([(-w, y, z), (w, y, z)])
            m.grid(row, 'flat', dark, dense=8)

    # ---- cabin

    def glass(self):
        """Roof, pillars and windows in one piece: whatever is a window is see-through."""
        m = self.m
        m.group, m.shine = 'glass', 255
        lo, hi = min(p[0] for p in self.gc), max(p[0] for p in self.gc)
        zs = sorted(set([lo, lo + 0.03, hi - 0.03, hi] + list(np.linspace(lo, hi, 40))))
        rows, ts, k = [], [], 0
        for z in zs:
            yc, yr, wr, wb, yb = (float(f(z)) for f in (self.c_gc, self.c_gr, self.c_gw, self.c_gb, self.c_gy))
            top = [(wr * a, yc + (yr - yc) * a ** 2.2) for a in (0, 0.25, 0.5, 0.7, 0.86, 0.96)]
            # A soft edge between roof and window
            side = [(wr + (wb - wr) * a + self.belly * math.sin(a * math.pi), yr + (yb - yr) * a) for a in (0.05, 0.13, 0.3, 0.5, 0.75, 1)]
            h = top + side
            k = len(h)
            rows.append([(-x, y, z) for x, y in h[:0:-1]] + [(x, y, z) for x, y in h])
            a = [0, 0.25, 0.5, 0.7, 0.86, 0.96, 1.05, 1.13, 1.3, 1.5, 1.75, 2]
            ts.append([-v for v in a[:0:-1]] + a)
        m.grid(rows, 'glass', self.paint_glass, t=np.array(ts), flip=True)
        # From inside it is dark cloth, and the windows stay windows.
        def inner(p):
            self.paint_glass(p)
            p.put(p.a > 200, '17181b')
            p.put(p.a <= 200, a=26)
            p.glow[:] = 0
        pts = np.array(rows)
        pts[..., 0] *= 0.985
        pts[..., 1] -= 0.012
        m.grid(pts, 'glass', inner, t=np.array(ts), shine=0, dense=60)
    belly = 0.012
    tinted = ('0d1318', 150)

    def window(self, p, where):
        p.put(where, self.tinted[0], a=self.tinted[1])

    def cockpit(self):
        """Dashboard, seats and doors from inside."""
        m = self.m
        m.group, m.shine = 'body', 0
        lo, hi = self.cabin
        cloth, dark, seat, seam = m.flat(self.inside, 0.12), m.flat('0f1012', 0.1), m.flat(self.leather, 0.08), m.flat(self.accent, 0.05)
        w = float(self.c_gb(0)) - 0.03
        belt = float(self.c_gy(0))
        m.grid([[(-w, 0.17, lo), (w, 0.17, lo)], [(-w, 0.17, hi), (w, 0.17, hi)]], 'flat', dark, dense=20, flip=True)
        for s in (1, -1):
            m.grid([[(s * w, belt + 0.01, z), (s * (w - 0.03), 0.17, z)] for z in (lo, (lo + hi) / 2, hi)], 'flat', cloth, flip=s < 0, dense=30)
        m.grid([[(-w, belt + 0.02, lo), (-w, 0.17, lo)], [(w, belt + 0.02, lo), (w, 0.17, lo)]], 'flat', dark, dense=20, flip=True)
        x, y, z = self.wheel_at
        dash = hi
        cowl = float(self.c_gy(dash))
        m.box((-w, 0.45, dash - 0.18), (w, cowl - 0.02, dash + 0.1), cloth, taper=(0, 0.05))
        m.box((-w, cowl - 0.14, dash - 0.26), (w, cowl - 0.07, dash - 0.1), seam)
        # A hood with glowing dials in front of the driver, a screen in the middle
        m.box((x - 0.19, cowl - 0.11, dash - 0.25), (x + 0.19, cowl + 0.035, dash - 0.1), dark, taper=(0.03, 0.02))

        def dials(p):
            p.put(True, '08090b')
            u, v = -(p.x - x), p.y - (cowl - 0.04)
            for c in (-0.105, 0, 0.105):
                p.put(ell(u, v, c, 0, 0.05, 0.05) & ~ell(u, v, c, 0, 0.042, 0.042), 'e8edf2')
                p.put(line(u, v, [(c, 0), (c + 0.03, 0.02 + c * 0.1)], 0.006), 'ff3020')
        self.m.quad((x + 0.16, cowl + 0.02, dash - 0.236), (x + 0.16, cowl - 0.1, dash - 0.255), (x - 0.16, cowl - 0.1, dash - 0.255), (x - 0.16, cowl + 0.02, dash - 0.236), dials, dense=300)

        def screen(p):
            p.put(True, '0a1420')
            p.put(line(p.x, p.y, [(-0.1, cowl - 0.1), (0.02, cowl - 0.06), (0.1, cowl - 0.09)], 0.006), '3fa9ff')
        self.m.quad((0.12, cowl - 0.02, dash - 0.262), (0.12, cowl - 0.14, dash - 0.262), (-0.12, cowl - 0.14, dash - 0.262), (-0.12, cowl - 0.02, dash - 0.262), screen, dense=300)
        m.box((-0.1, 0.17, lo + 0.05), (0.1, 0.42, dash - 0.1), cloth)
        sx, _, sz = self.seat
        for s in (1, -1):
            c = s * sx
            m.box((c - 0.23, 0.17, sz - 0.16), (c + 0.23, 0.30, sz + 0.36), seat, taper=(0.02, 0.02))
            for e in (1, -1):
                m.box((c + e * 0.23, 0.2, sz - 0.14), (c + e * 0.16, 0.38, sz + 0.34), seat)
                m.box((c + e * 0.25, 0.3, sz - 0.3), (c + e * 0.17, 0.80, sz - 0.12), seat, turn=((c, 0.3, sz - 0.2), (1, 0, 0), -14))
            back = ((c, 0.3, sz - 0.2), (1, 0, 0), -14)
            m.box((c - 0.23, 0.28, sz - 0.3), (c + 0.23, 0.88, sz - 0.2), seat, turn=back, taper=(0.05, 0))
            m.box((c - 0.05, 0.32, sz - 0.196), (c + 0.05, 0.86, sz - 0.192), seam, turn=back)
        # The wheel in the hands of the driver, around its own middle
        m.group = 'steer'
        m.tube([(0.17 * math.cos(w), 0.17 * math.sin(w), 0) for w in np.linspace(0, 2 * math.pi, 17)], 0.016, m.flat('141416', 0.1), 6)
        m.box((-0.055, -0.05, -0.02), (0.055, 0.05, 0.02), dark)
        for w in (0, 180, 270):
            m.box((0.04, -0.018, -0.008), (0.165, 0.018, 0.008), dark, turn=((0, 0, 0), (0, 0, 1), w))
        m.box((-0.012, 0.155, -0.02), (0.012, 0.187, 0.02), seam)
        m.box((-0.02, -0.02, -0.026), (0.02, 0.02, -0.02), m.flat(self.badge))
    leather, accent, badge = '1f2024', 'c21f24', 'e2b32b'

    # ---- wheels

    rim_colour = '35373c'
    spokes = 10

    def wheels(self):
        m = self.m
        for i in (0, 1):
            m.group = 'front' if i == 0 else 'rear'
            r, w = self.radius[i], self.tyre[i]
            rim = r * self.rim
            out = w / 2

            def rubber(p):
                p.put(True, RUBBER)
                p.col *= (1 + m.r.uniform(-0.1, 0.1, len(p.x)))[:, None]
                far = np.hypot(p.y, p.z)
                p.put((np.abs(p.x) < out - 0.02) & (far > r - 0.012) & (np.abs(np.abs(p.x) - out * 0.4) < 0.012), '0b0b0c')
                p.put((far > r - 0.055) & (far < r - 0.045) & (np.abs(p.x) > out - 0.03), '3a3a3d')
            m.turned([(out - 0.012, rim), (out, rim + 0.02), (out, r - 0.035), (out - 0.022, r - 0.008), (out - 0.05, r), (-out + 0.05, r), (-out + 0.022, r - 0.008), (-out, r - 0.035), (-out, rim)], (0, 0, 0), (1, 0, 0), 44, rubber, shine=20, dense=130)
            metal, inner = m.flat(self.rim_colour, 0.04), m.flat('191a1c', 0.08)
            # Lip, the tube behind it, and the inside
            m.turned([(out - 0.02, rim - 0.022), (out - 0.004, rim - 0.012), (out - 0.004, rim), (out - 0.014, rim + 0.004)], (0, 0, 0), (1, 0, 0), 44, metal, shine=200)
            m.turned([(-out, rim - 0.01), (out - 0.02, rim - 0.022)], (0, 0, 0), (-1, 0, 0), 20, inner)
            m.turned([(-0.02, 0), (-0.02, rim)], (0, 0, 0), (1, 0, 0), 20, m.flat('0b0b0c', 0.1))

            def disc(p):
                far, turn = np.hypot(p.y, p.z), np.arctan2(p.y, p.z)
                p.put(True, '8b8e94')
                p.tint((np.floor(far * 110) + np.floor(turn * 14)) % 3 == 0, 0.72)
                p.put(far < rim * 0.42, '2a2b2f')
            m.turned([(0.012, 0.03), (0.012, rim * 0.8)], (0, 0, 0), (1, 0, 0), 36, disc, shine=130, dense=220)
            self.spoke(m, metal, rim, out)
            lock = m.flat(self.lock, 0.03)
            m.turned([(out - 0.018, 0), (out - 0.018, 0.024), (out - 0.03, 0.034), (out - 0.06, 0.036)], (0, 0, 0), (1, 0, 0), 8, lock, shine=200)
            m.group = 'caliper' + str(i)
            grip = m.flat(self.caliper, 0.03)
            rr = rim * 0.70
            for a in (-32, 0, 32):
                m.box((-0.03, rr - 0.045, -0.055), (0.05, rr + 0.045, 0.055), grip, turn=((0, 0, 0), (1, 0, 0), (90 if i == 0 else -90) + a * 0.7), shine=120)
    rim, lock = 0.76, 'b3202a'

    def spoke(self, m, metal, rim, out):
        """Pairs of slim arms that fall towards the hub."""
        n = self.spokes
        for k in range(n):
            a = 2 * math.pi * k / n
            for split in (-1, 1):
                b = a + split * 0.09
                def at(far, w, h, a=a, b=b):
                    turn = a + (b - a) * min(1, far / rim * 1.25)
                    c, s = math.cos(turn), math.sin(turn)
                    return np.array([h, far * c - w * s, far * s + w * c])
                rows = []
                for far, w, h in ((0.028, 0.012, out - 0.055), (rim * 0.45, 0.012, out - 0.045), (rim * 0.8, 0.0125, out - 0.028), (rim - 0.012, 0.017, out - 0.014)):
                    rows.append([at(far, w, h - 0.03), at(far, w * 0.75, h), at(far, -w * 0.75, h), at(far, -w, h - 0.03)])
                m.grid(rows, 'flat', metal, shine=200, dense=36)

    # ---- small things

    def mirrors(self, x, y, z, colour=None, size=1.0):
        m = self.m
        m.group = 'body'
        shell, dark, glass = m.flat(colour if colour is not None else self.paint, 0.02), m.flat(CARBON), m.flat('b9cbd8', 0.03)
        for s in (1, -1):
            m.box((s * (x - 0.16), y - 0.035, z - 0.01), (s * (x + 0.02), y - 0.005, z + 0.045), dark, shine=60)
            rows = []
            for a, (w, h) in zip((0, 0.03, 0.06, 0.085, 0.095), ((1, 1), (0.98, 0.97), (0.85, 0.84), (0.55, 0.55), (0.2, 0.2))):
                ring = []
                for q in np.linspace(0, 2 * math.pi, 13):
                    c, d = math.cos(q), math.sin(q)
                    ring.append((s * (x + 0.075 * size) + 0.105 * size * w * np.sign(c) * abs(c) ** 0.6, y + 0.03 + 0.062 * size * h * np.sign(d) * abs(d) ** 0.6, z + a * size))
                rows.append(ring)
            m.grid(rows, 'flat', shell, shine=255, dense=30)
            m.grid([[p, (s * (x + 0.075 * size), y + 0.03, z)] for p in rows[0]], 'flat', glass, shine=255, dense=30)

    def pipe(self, x, y, z, r, long=0.12, colour='b9bcc2'):
        m = self.m
        m.group = 'body'
        m.turned([(0, r * 0.84), (0.004, r * 0.92), (0, r), (-long, r)], (x, y, z), (0, 0, -1), 14, m.flat(colour, 0.05), shine=255)
        m.turned([(-0.03, 0), (-0.03, r * 0.86), (0, r * 0.84)], (x, y, z), (0, 0, -1), 14, m.flat('070707'), shine=0)
        self.pipes.append((x, y, z))

    def number(self, p, u, y0, words=None, wide=0.52, high=0.11):
        """A number plate. u runs in the direction of reading."""
        v = p.y - y0
        p.put((np.abs(u) < wide / 2) & (v > 0) & (v < high), 'f2f3f0')
        p.put((np.abs(u) < wide / 2) & (v > 0) & (v < high) & (u < -wide / 2 + 0.045), '1f49b0')
        p.put(text(u, v, words or self.plate, 0.02, 0.02, 0.0137), '101010')

    def build(self):
        self.pipes = []
        self.body()
        self.glass()
        self.cockpit()
        self.wheels()
        self.details()
        return self.m


# ------------------------------------------------------------------ Porsche 911 GT3

class Gt3(Car):
    name = 'gt3'
    colours = ('1560b8', 'f2c410', 'e9ebee', '3f9b35')
    hc = [(2.27, .40), (2.22, .52), (2.12, .60), (1.9, .665), (1.6, .72), (1.25, .775), (.95, .825), (.72, .87), (0, .90), (-.9, .93), (-1.45, .93), (-1.8, .905), (-2.08, .865), (-2.2, .805), (-2.3, .62), (-2.33, .50)]
    hs = [(2.27, .42), (2.22, .53), (2.1, .655), (1.9, .765), (1.6, .822), (1.25, .84), (.9, .84), (.4, .855), (-.3, .875), (-.8, .90), (-1.25, .905), (-1.6, .895), (-1.9, .87), (-2.12, .82), (-2.25, .70), (-2.33, .50)]
    ws = [(2.27, .28), (2.22, .46), (2.1, .60), (1.9, .68), (1.6, .715), (1.25, .73), (.8, .745), (0, .755), (-.7, .76), (-1.25, .76), (-1.6, .73), (-1.9, .67), (-2.15, .58), (-2.28, .47), (-2.33, .36)]
    ww = [(2.27, .46), (2.24, .62), (2.18, .72), (2.05, .82), (1.85, .885), (1.55, .915), (1.2285, .925), (.85, .905), (.4, .885), (-.2, .885), (-.6, .905), (-.95, .935), (-1.2285, .945), (-1.6, .935), (-1.9, .895), (-2.12, .82), (-2.26, .70), (-2.33, .56)]
    hw = [(2.27, .30), (2.15, .46), (1.9, .60), (1.2, .66), (.4, .60), (-.4, .62), (-1.2, .69), (-1.9, .66), (-2.33, .45)]
    wb = [(2.27, .42), (2.18, .68), (2.0, .80), (1.7, .86), (.8, .85), (0, .845), (-.8, .87), (-1.7, .89), (-2.1, .78), (-2.33, .52)]
    hb = [(2.27, .15), (2.0, .125), (1.6, .13), (.8, .17), (-.8, .17), (-1.6, .19), (-2.0, .22), (-2.33, .27)]
    gc = [(.86, .845), (.72, .925), (.5, 1.055), (.3, 1.155), (.12, 1.225), (-.05, 1.262), (-.25, 1.275), (-.5, 1.262), (-.8, 1.205), (-1.1, 1.115), (-1.4, 1.005), (-1.68, .895)]
    gr = [(.86, .835), (.72, .895), (.5, 1.005), (.3, 1.095), (.12, 1.165), (-.05, 1.205), (-.25, 1.22), (-.5, 1.205), (-.8, 1.145), (-1.1, 1.055), (-1.4, .955), (-1.68, .87)]
    gw = [(.86, .50), (.72, .575), (.5, .575), (.3, .565), (.12, .555), (-.25, .54), (-.6, .52), (-1.0, .485), (-1.4, .44), (-1.68, .38)]
    gb = [(.86, .56), (.72, .69), (.55, .735), (.2, .75), (-.3, .75), (-.7, .73), (-1.1, .665), (-1.4, .58), (-1.68, .46)]
    gy = [(.86, .82), (.6, .835), (0, .855), (-.7, .885), (-1.2, .90), (-1.68, .86)]
    cabin = (-.85, .72)
    plate = 'S GT 911'
    rim = 0.79
    rim_colour = '8f939b'

    def paint_body(self, p):
        c = self.paint
        p.put(True, c)
        top = np.abs(p.t) < 6.5
        p.tint(p.y < 0.26, 0.9)
        # Where people sit there is no metal.
        p.put(top & (np.abs(p.t) < 6.9) & (p.z < .70) & (p.z > -.95) & (p.ax < .70), a=0)
        front, back = p.z > 1.95, p.z < -1.9
        seam = dim(c, 0.35)
        # Bumper: one wide mouth, side ducts, a black lip
        p.put(front & (p.nz > .25) & poly(p.ax, p.y, [(-.01, .20), (.44, .20), (.48, .25), (.45, .345), (-.01, .345)]), '0d0e10')
        p.put(front & (p.nz > .1) & poly(p.ax, p.y, [(.52, .20), (.80, .22), (.80, .36), (.56, .345)]), '0d0e10')
        p.put(front & (p.nz > .25) & (p.ax < .45) & (p.y > .21) & (p.y < .335) & (np.floor(p.y * 80) % 2 == 0), '1f2125')
        p.put((p.z > 1.62) & (p.y < .175), BLACK)
        p.put(front & (p.nz > .3) & (p.ax < .43) & (np.abs(p.y - .385) < .010), '0d0e10')
        # Thin day lights above the ducts
        lamp = front & (p.nz > .1) & (np.abs(p.y - .392) < .009) & (p.ax > .54) & (p.ax < .77)
        p.put(lamp, 'f4f8ff', glow=HEAD)
        # The oval eyes
        eye = (p.z > 1.6) & (p.nz > .05) & (p.ny > -.2)
        cx, cy, rx, ry = .655, .65, .108, .122
        p.put(eye & ell(p.ax, p.y, cx, cy, rx + .012, ry + .012), seam)
        p.put(eye & ell(p.ax, p.y, cx, cy, rx, ry), '1b2026')
        p.put(eye & ell(p.ax, p.y, cx, cy, rx * .9, ry * .9) & ~ell(p.ax, p.y, cx, cy, rx * .78, ry * .78), '59636e')
        for dx in (-.042, .042):
            for dy in (-.045, .045):
                p.put(eye & ell(p.ax, p.y, cx + dx, cy + dy, .024, .026), 'ffffff', glow=HEAD)
        p.put(eye & ell(p.ax, p.y, cx, cy, .026, .028), 'cfe6ff', glow=HEAD)
        # Bonnet with its two nostrils
        hood = top & (p.z > .8) & (p.z < 2.1)
        for a, b in (((.40, 2.02), (.52, 1.55)), ((.52, 1.55), (.585, .84))):
            p.put(hood & line(p.ax, p.z, [a, b], .0085), seam)
        p.put(hood & (np.abs(p.z - (2.02 + p.ax * .02)) < .0085) & (p.ax < .40), seam)
        p.put(hood & poly(p.ax, p.z, [(.07, 1.80), (.36, 1.74), (.33, 1.54), (.10, 1.60)]), '0c0d0f')
        p.put(hood & poly(p.ax, p.z, [(.09, 1.765), (.34, 1.715), (.33, 1.68), (.095, 1.73)]), '2c2e33')
        p.put(hood & ell(p.x, p.z, 0, 1.94, .035, .045), 'd9ae2e')
        p.put(hood & ell(p.x, p.z, 0, 1.94, .02, .028), '9c1c22')
        # Doors, handles, fuel cap, sill
        side = np.abs(p.t) >= 5.5
        door = [(.70, .845), (.70, .55), (.63, .235), (-.40, .235), (-.52, .45), (-.56, .87)]
        p.put(side & (p.z < .9) & (p.z > -.8) & line(p.z, p.y, door, .0085), seam)
        p.put(side & (np.abs(p.y - .735) < .014) & (p.z > -.44) & (p.z < -.24), dim(c, .6))
        p.put(side & (np.abs(p.y - .753) < .006) & (p.z > -.44) & (p.z < -.24), dim(c, 1.25))
        p.put((p.x < 0) & side & (np.abs(np.hypot(p.z - 1.02, p.y - .80) - .06) < .007) & (p.nx < -.3), seam)
        p.put(side & (p.y < .205) & (p.z < .82) & (p.z > -.82), BLACK)
        p.put(side & (p.nx * np.sign(p.x) > .3) & poly(p.z, p.y, [(.80, .56), (.84, .56), (.88, .36), (.84, .30)]), '0d0e10')
        # GT3 letters low on the door
        u = -p.z * np.sign(p.x)
        p.put(side & (p.y < .5) & text(u, p.y, 'GT3', -.05 * np.sign(p.x), .285, .024), dim('f4f5f7', 1) if np.mean(rgb(c)) < 150 else '17181b')
        # The tail: one red line across the whole width, black below the bumper
        rear = back & (p.nz < -.12)
        p.put(rear & (np.abs(p.y - .775) < .036) & (p.ax < .80), '17090a')
        p.put(rear & (np.abs(p.y - .782) < .012) & (p.ax < .80), 'ff2a1c', glow=TAIL)
        p.put(rear & (p.ax > .50) & (p.ax < .80) & (np.abs(p.y - .775) < .030), 'e01a12', glow=TAIL)
        p.put(rear & text(-p.x, p.y, 'PORSCHE', 0, .64, .0125), 'e8eaee' if np.mean(rgb(c)) < 150 else '17181b')
        p.put(rear & (np.abs(p.y - .60) < .0065), seam)
        p.put(rear & poly(p.ax, p.y, [(-.01, .22), (.85, .22), (.80, .36), (.40, .40), (-.01, .40)]), '121316')
        p.put(rear & (p.ax < .72) & (p.y < .36) & (np.floor(p.ax * 9 + .5) % 2 == 0) & (p.y < .31), '1e2024')
        self.number(p, np.where(rear & (p.nz < -.3), -p.x, 9), .455)
        # Slats between window and wing
        lid = top & (p.z < -1.55) & (p.z > -2.02) & (p.ax < .40)
        p.put(lid, '141518')
        p.put(lid & (np.floor(p.z * 26) % 2 == 0), '2b2d32')
        p.put(top & (p.z < -1.5) & line(p.ax, p.z, [(.44, -1.5), (.47, -2.05), (0, -2.09)], .008), seam)

    def paint_glass(self, p):
        c = self.paint
        at, roof = np.abs(p.t), np.abs(p.t) < 1
        p.put(True, c)
        screen = roof & (p.z > .10)
        self.window(p, screen & (at < .90) & (p.z < .81))
        p.put(screen & ((p.z >= .81) | (at >= .90) & (at < .94)), '0f1012')
        p.put(roof & (np.abs(p.z - .115) < .018) & (at < .92), '0f1012')
        self.window(p, roof & (p.z < -.72) & (at < .84) & (p.z > -1.52))
        p.put(roof & (p.z < -.72) & (p.z > -1.54) & (np.abs(at - .85) < .03), '0f1012')
        p.put(roof & (np.abs(p.z + .72) < .015) & (at < .86), '0f1012')
        p.put(roof & (p.z <= -1.52), '141518')
        # The window of the 911 ends in a point far behind the door.
        k = np.sign(p.x)
        belt, edge = self.c_gy(p.z) + .035, self.c_gr(p.z) - .045
        wide = ~roof & (p.y > belt) & (p.y < edge) & (p.z < .60) & (p.z > -1.02)
        p.put(~roof & (p.y > belt - .022) & (p.y < edge + .018) & (p.z < .64) & (p.z > -1.06), '0f1012')
        self.window(p, wide)
        p.put(wide & (np.abs(p.z + .50) < .035), '0f1012', a=255)
        # A double bubble in the roof is only a shadow
        p.tint(roof & (p.z < .08) & (p.z > -.7) & (at < .06), .93)

    def details(self):
        m = self.m
        carbon, paint, black = m.weave(CARBON), m.flat(self.paint, .015), m.flat(BLACK, .06)
        m.group = 'body'
        # Splitter and skirts
        rows = []
        for z in (2.31, 2.27, 2.18, 2.02, 1.8, 1.66):
            w = float(self.c_wb(min(z, 2.26))) + (.03 if z < 2.3 else -.1)
            rows.append([(-w, .115, z), (-w, .135, z), (w, .135, z), (w, .115, z)])
        m.grid(rows, 'flat', black, shine=70, dense=20)
        m.quad(rows[0][0], rows[0][1], rows[0][2], rows[0][3], black, two=True, dense=20)
        for s in (1, -1):
            m.box((s * .84, .14, .78), (s * .915, .165, -.80), black, shine=70)
        # The wing hangs from two swan necks.
        wing_z, wing_y = -2.16, 1.13
        def profile(x):
            drop = .0 if abs(x) < .55 else (abs(x) - .55) * .10
            chord = .30
            return [(x, wing_y - drop + yy, wing_z + zz * chord) for zz, yy in ((.5, .012), (.42, .032), (.15, .040), (-.2, .058), (-.5, .092), (-.48, .078), (-.1, .024), (.3, .0), (.5, .012))]
        m.grid([profile(x) for x in np.linspace(-.88, .88, 13)], 'flat', carbon, shine=150, dense=220, smooth=50)
        for s in (1, -1):
            place = lambda a, b, w, s=s: (s * .885 + w - .006, b, a)
            m.slab([(-1.98, 1.07), (-1.99, 1.13), (-2.10, 1.15), (-2.33, 1.215), (-2.34, 1.06), (-2.2, 1.03)], .012, black, place, shine=220)
            neck = [(-1.86, .855), (-1.80, .86), (-1.83, 1.05), (-1.90, 1.17), (-1.99, 1.215), (-2.10, 1.21), (-2.16, 1.165), (-2.08, 1.16), (-2.0, 1.165), (-1.945, 1.13), (-1.90, 1.03), (-1.90, .84)]
            for k in range(len(neck) // 2 - 1):
                a, b, c, d = neck[k + 1], neck[k + 2], neck[-(k + 2)], neck[-(k + 1)]
                m.slab([a, b, c, d], .014, black, lambda a, b, w, s=s: (s * .33 + w - .007, b, a), shine=120)
        # Ducktail below it
        m.grid([[(x, .875 - abs(x) ** 2 * .12, -1.98), (x, .925 - abs(x) ** 2 * .12, -2.16), (x, .918 - abs(x) ** 2 * .12, -2.17), (x, .82 - abs(x) ** 2 * .1, -2.15)] for x in np.linspace(-.62, .62, 11)], 'flat', paint, shine=255, dense=20)
        for x in (.075, -.075):
            self.pipe(x, .335, -2.355, .052)
        for x in (-.50, -.32, -.18, .18, .32, .50):
            m.box((x - .006, .185, -2.05), (x + .006, .30, -2.33), black, shine=60)
        self.mirrors(.80, .925, .52)
        m.box((-.015, 1.255, -.55), (.015, 1.29, -.62), black, taper=(.006, .02))
    lamps = ((.655, .635, 2.02), (.66, .735, -2.2))


# ------------------------------------------------------------------ Lamborghini Aventador

class Aventador(Car):
    name = 'aventador'
    colours = ('8fd12b', 'ff7a14', 'f3c80e', '17181c')
    scale = (1.12, 1.2, 1.13)
    axles = (1.35, -1.35)
    radius = (.345, .365)
    tyre = (.26, .34)
    track = (.985, 1.005)
    round = 1.06
    crown = 3.0
    tuck = 1.3
    flare = .008
    make = staticmethod(lines)
    seat = (.38, 0, -.05)
    wheel_at = (.38, .69, .50)
    cabin = (-.62, .88)
    plate = 'BO LA 12'
    leather, accent, badge, caliper = '17181b', 'ff8a1f', 'e2b32b', '1d1e21'
    rim_colour, lock, spokes, rim = '2b2c30', '2b2c30', 5, .80
    hc = [(2.40, .26), (2.36, .34), (2.15, .43), (1.35, .60), (1.0, .69), (0, .72), (-.85, .98), (-1.4, .955), (-2.1, .90), (-2.36, .85), (-2.42, .72)]
    hs = [(2.40, .27), (2.34, .35), (2.1, .50), (1.7, .69), (1.35, .775), (.95, .755), (.4, .715), (-.1, .73), (-.55, .84), (-1.0, .90), (-1.5, .905), (-2.1, .865), (-2.36, .82), (-2.42, .71)]
    ws = [(2.40, .20), (2.33, .48), (2.1, .70), (1.7, .79), (1.35, .82), (.9, .79), (.2, .77), (-.4, .80), (-1.0, .84), (-1.6, .83), (-2.2, .78), (-2.42, .72)]
    ww = [(2.40, .30), (2.33, .66), (2.18, .88), (1.9, .965), (1.35, .995), (.95, .97), (.5, .935), (0, .925), (-.35, .955), (-.8, 1.005), (-1.35, 1.02), (-1.95, .995), (-2.3, .92), (-2.42, .87)]
    hw = [(2.40, .20), (2.2, .32), (1.7, .50), (1.35, .55), (.6, .46), (-.2, .50), (-.8, .62), (-1.35, .66), (-2.1, .62), (-2.42, .56)]
    wb = [(2.40, .26), (2.3, .66), (2.1, .84), (1.7, .92), (.9, .90), (0, .90), (-.9, .94), (-1.9, .92), (-2.42, .78)]
    hb = [(2.40, .13), (2.0, .115), (.9, .13), (0, .14), (-.9, .15), (-1.9, .19), (-2.42, .27)]
    gc = [(1.12, .655), (1.0, .72), (.55, .925), (.15, 1.075), (-.1, 1.128), (-.35, 1.135), (-.7, 1.095), (-1.1, 1.03), (-1.55, .95)]
    gr = [(1.12, .65), (1.0, .70), (.55, .885), (.15, 1.02), (-.1, 1.075), (-.35, 1.08), (-.7, 1.035), (-1.1, .975), (-1.55, .93)]
    gw = [(1.12, .52), (1.0, .60), (.55, .575), (.15, .545), (-.35, .52), (-.7, .53), (-1.1, .50), (-1.55, .42)]
    gb = [(1.12, .56), (1.0, .72), (.6, .775), (0, .775), (-.5, .75), (-.9, .68), (-1.55, .50)]
    gy = [(1.12, .645), (1.0, .665), (.4, .68), (-.1, .715), (-.55, .82), (-.9, .88), (-1.55, .90)]

    def paint_body(self, p):
        c = self.paint
        p.put(True, c)
        dark, seam = '0d0e10', dim(c, .35)
        top, side = np.abs(p.t) < 6.5, np.abs(p.t) >= 5.5
        front, rear = p.z > 1.75, (p.z < -2.0) & (p.nz < -.2)
        p.put((np.abs(p.t) < 6.9) & (p.z < .86) & (p.z > -.72) & (p.ax < .70), a=0)
        # Two huge ducts with a blade between them
        p.put(front & (p.y < .165), CARBON)
        mouth = front & (p.nz > .12) & poly(p.ax, p.y, [(.16, .17), (.88, .17), (.86, .30), (.60, .335), (.30, .27)])
        p.put(mouth, dark)
        p.put(mouth & line(p.ax, p.y, [(.52, .17), (.62, .335)], .016), c)
        p.put(mouth & (np.floor(p.y * 55) % 2 == 0) & (p.ax < .5), '222429')
        # Lamps like an arrow, with a Y inside
        eye = front & (p.ny > -.1)
        shape = [(.50, 2.17), (.62, 2.04), (.86, 1.70), (.90, 1.86), (.80, 2.08), (.66, 2.21)]
        p.put(eye & poly(p.ax, p.z, shape), '14171c')
        for a in ([(.60, 2.13), (.74, 1.98)], [(.74, 1.98), (.85, 1.76)], [(.74, 1.98), (.84, 1.94)]):
            p.put(eye & poly(p.ax, p.z, shape) & line(p.ax, p.z, a, .016), 'f6faff', glow=HEAD)
        # Creases of the bonnet
        for a in ([(.10, 2.30), (.42, 1.10)], [(.50, 2.14), (.68, 1.06)]):
            p.tint(top & line(p.ax, p.z, a, .012), .72)
        p.put(top & ell(p.x, p.z, 0, 2.19, .038, .05), '15161a')
        p.put(top & ell(p.x, p.z, 0, 2.19, .022, .032), 'dcb23a')
        p.put(top & (p.z > 1.10) & (p.z < 1.19) & (p.ax < .62), dark)
        # Doors that open upwards, and the air intake behind them
        p.put(side & (p.z < 1.0) & (p.z > -.6) & line(p.z, p.y, [(.94, .72), (.90, .40), (.72, .20), (-.02, .20), (-.22, .42), (-.30, .78)], .0085), seam)
        intake = side & poly(p.z, p.y, [(-.10, .25), (-.32, .30), (-.80, .62), (-.86, .80), (-.52, .80), (-.30, .52)])
        p.put(intake, dark)
        p.put(intake & (np.floor((p.z + p.y) * 22) % 3 == 0), '25272c')
        p.tint(side & line(p.z, p.y, [(.90, .47), (-.25, .43)], .012), .72)
        p.put(side & poly(p.z, p.y, [(.94, .56), (1.0, .56), (.92, .28), (.84, .24)]), dark)
        p.put(side & (p.y < .185) & (p.z < .95) & (p.z > -.95), CARBON)
        p.put(side & (np.abs(p.y - .60) < .010) & (p.z > -.18) & (p.z < 0), dim(c, .55))
        # The rear is nearly all grille, with three arrows on each side
        p.put(rear & poly(p.ax, p.y, [(-.01, .20), (.95, .20), (.97, .42), (.84, .78), (-.01, .78)]), '131417')
        p.put(rear & (p.y > .20) & (p.y < .77) & (p.ax < .84) & ((np.floor(p.x * 34) + np.floor(p.y * 34)) % 2 == 0), '1f2126')
        for k in (.50, .64, .78):
            for a in ([(k - .10, .70), (k, .655)], [(k, .655), (k + .07, .705)], [(k, .655), (k + .02, .60)]):
                p.put(rear & line(p.ax, p.y, a, .013), 'ff2517', glow=TAIL)
        p.put(rear & poly(p.ax, p.y, [(.30, .53), (.96, .50), (.92, .43), (.36, .45)]), c)
        self.number(p, np.where(rear & (p.nz < -.4), -p.x, 9), .50)
        # Hexagons over the engine
        lid = top & (p.z < -.9) & (p.z > -2.1) & (p.ax < .46)
        p.put(top & (p.z < -1.0) & (p.z > -2.15) & (p.ax < .50) , dark)
        p.put(lid & (np.floor(p.z * 5) % 2 == 0) & (np.floor(p.z * 40) % 8 > 1), '2a2c31')
        p.put(top & (p.z < -.95) & line(p.ax, p.z, [(.53, -.95), (.58, -2.2)], .009), seam)

    def paint_glass(self, p):
        c = self.paint
        at, roof = np.abs(p.t), np.abs(p.t) < 1
        p.put(True, c)
        self.window(p, roof & (p.z > .10) & (at < .90) & (p.z < 1.07))
        p.put(roof & (p.z > .06) & ((at >= .90) & (at < .95) | (p.z >= 1.07) | (p.z < .10)), '0f1012')
        p.put(roof & (p.z < -.62), '101114')
        p.put(roof & (p.z < -.62) & (np.floor(p.z * 8.5) % 2 == 0) & (at < .8), '2a2c31')
        belt, edge = self.c_gy(p.z) + .035, self.c_gr(p.z) - .035
        p.put(~roof & (p.y > belt - .02) & (p.y < edge + .015) & (p.z < .86) & (p.z > -.50), '0f1012')
        self.window(p, ~roof & (p.y > belt) & (p.y < edge) & (p.z < .82) & (p.z > -.46))
        p.put(~roof & (p.z < -.62) & (p.y > belt), '141518')

    def details(self):
        m = self.m
        carbon, paint, black = m.weave(CARBON), m.flat(self.paint, .015), m.flat(BLACK, .06)
        m.group = 'body'
        rows = []
        for z in (2.44, 2.38, 2.25, 2.0, 1.78):
            w = float(self.c_wb(min(z, 2.38))) + .035
            rows.append([(-w, .095, z), (-w, .115, z), (w, .115, z), (w, .095, z)])
        m.grid(rows, 'flat', carbon, shine=120, dense=220)
        m.quad(*rows[0], black, two=True, dense=20)
        for s in (1, -1):
            m.box((s * .89, .11, .92), (s * .985, .14, -.92), carbon, shine=120)
            # Shoulders over the intakes
            m.slab([(-.55, .845), (-.95, .895), (-1.05, .86), (-.75, .80)], .05, paint, lambda a, b, w, s=s: (s * (.86 + w), b, a), shine=255)
        # The wing on two blades
        prof = lambda x: [(x, 1.075 + yy, -2.27 + zz * .26 - abs(x) * .06) for zz, yy in ((.5, .0), (.3, .02), (-.2, .032), (-.5, .062), (-.48, .05), (-.1, .008), (.5, 0))]
        m.grid([prof(x) for x in np.linspace(-.92, .92, 9)], 'flat', carbon, shine=170, dense=220, smooth=50)
        for s in (1, -1):
            m.slab([(-2.02, .86), (-2.16, 1.09), (-2.32, 1.09), (-2.24, .84)], .018, carbon, lambda a, b, w, s=s: (s * .60 + w - .009, b, a), shine=150)
            m.slab([(-2.14, 1.10), (-2.44, 1.15), (-2.46, 1.0), (-2.2, .98)], .014, carbon, lambda a, b, w, s=s: (s * .925 + w - .007, b, a), shine=150)
        for x in (-.09, .09):
            self.pipe(x, .385, -2.45, .068, colour='8f9299')
        m.group = 'body'
        for x in (-.62, -.42, -.24, .24, .42, .62):
            m.box((x - .008, .19, -2.05), (x + .008, .29, -2.46), black, shine=60)
        self.mirrors(.83, .80, .66)
    lamps = ((.74, .52, 2.02), (.64, .67, -2.42))

    def spoke(self, m, metal, rim, out):
        """Five wide arms, each split like a fork."""
        for k in range(5):
            a = 2 * math.pi * k / 5
            for split in (-1, 1):
                rows = []
                for far, off, w, h in ((.03, 0, .020, out - .05), (rim * .45, .05, .018, out - .042), (rim * .8, .20, .018, out - .026), (rim - .01, .30, .024, out - .014)):
                    b = a + split * off
                    q = lambda ww, hh, far=far, b=b: np.array([hh, far * math.cos(b) - ww * math.sin(b), far * math.sin(b) + ww * math.cos(b)])
                    rows.append([q(w, h - .03), q(w * .8, h), q(-w * .8, h), q(-w, h - .03)])
                m.grid(rows, 'flat', metal, shine=200, dense=36)


# ------------------------------------------------------------------ Ferrari F40

class F40(Car):
    name = 'f40'
    colours = ('c8141a', 'f1c40f', '15161a')
    scale = (1.13, 1.22, 1.17)
    axles = (1.225, -1.225)
    radius = (.32, .335)
    tyre = (.25, .33)
    track = (.935, .97)
    arch = .04
    round = 1.35
    crown = 2.4
    tuck = 1.5
    flare = .006
    seat = (.36, 0, -.05)
    wheel_at = (.36, .68, .46)
    cabin = (-.66, .82)
    plate = 'MO F 40 '
    leather, accent, badge, caliper = 'a3161b', '55585e', 'f1c40f', '6f7278'
    rim_colour, lock, spokes, rim = 'b9bcc3', '8d9097', 5, .76
    hc = [(2.18, .34), (2.14, .42), (1.95, .505), (1.6, .575), (1.225, .635), (.95, .69), (0, .72), (-.9, .95), (-1.5, .925), (-1.95, .90), (-2.10, .87), (-2.15, .80)]
    hs = [(2.18, .35), (2.13, .43), (1.95, .535), (1.6, .68), (1.225, .735), (.8, .725), (.2, .72), (-.3, .75), (-.7, .81), (-1.225, .865), (-1.7, .875), (-2.08, .875), (-2.15, .82)]
    ws = [(2.18, .40), (2.13, .62), (1.95, .72), (1.6, .765), (1.225, .78), (.7, .765), (0, .765), (-.6, .79), (-1.225, .80), (-2.0, .80), (-2.15, .78)]
    ww = [(2.18, .56), (2.14, .74), (2.0, .86), (1.7, .925), (1.225, .95), (.8, .935), (.2, .92), (-.4, .935), (-.8, .965), (-1.225, .985), (-1.8, .975), (-2.08, .945), (-2.15, .90)]
    hw = [(2.18, .24), (1.9, .40), (1.225, .52), (.4, .47), (-.5, .52), (-1.225, .60), (-2.15, .60)]
    wb = [(2.18, .54), (2.05, .78), (1.7, .88), (.8, .89), (0, .885), (-.8, .92), (-1.8, .92), (-2.15, .84)]
    hb = [(2.18, .15), (1.9, .13), (.8, .15), (-.8, .16), (-1.7, .20), (-2.15, .26)]
    gc = [(1.08, .665), (.95, .725), (.6, .90), (.3, 1.025), (.05, 1.098), (-.2, 1.122), (-.5, 1.10), (-.85, 1.03), (-1.3, .955), (-1.72, .90)]
    gr = [(1.08, .66), (.95, .705), (.6, .865), (.3, .98), (.05, 1.05), (-.2, 1.07), (-.5, 1.05), (-.85, .98), (-1.3, .92), (-1.72, .885)]
    gw = [(1.08, .50), (.95, .585), (.6, .575), (.3, .56), (-.2, .54), (-.85, .52), (-1.3, .50), (-1.72, .47)]
    gb = [(1.08, .54), (.95, .70), (.6, .755), (0, .755), (-.5, .74), (-.9, .68), (-1.72, .55)]
    gy = [(1.08, .655), (.9, .675), (.2, .70), (-.3, .735), (-.75, .81), (-1.72, .865)]

    def paint_body(self, p):
        c = self.paint
        p.put(True, c)
        dark, seam = '0d0e10', dim(c, .35)
        top, side = np.abs(p.t) < 6.5, np.abs(p.t) >= 5.5
        front, rear = p.z > 1.8, (p.z < -1.95) & (p.nz < -.25)
        p.put((np.abs(p.t) < 6.9) & (p.z < .80) & (p.z > -.68) & (p.ax < .69), a=0)
        # Low nose: three slots, lamps behind glass, and the pop-up lids
        p.put(front & (p.nz > .3) & (p.ax < .26) & (p.y > .185) & (p.y < .285), dark)
        p.put(front & (p.nz > .15) & (p.ax > .34) & (p.ax < .80) & (p.y > .185) & (p.y < .285), dark)
        p.put(front & (p.nz > .15) & (p.ax > .50) & (p.ax < .62) & (p.y > .195) & (p.y < .275), 'eef2f6', glow=HEAD)
        p.put(front & (p.nz > .1) & (p.ax > .52) & (p.ax < .82) & (p.y > .335) & (p.y < .385), 'fff1d8', glow=HEAD)
        p.put(front & (p.nz > .1) & (p.ax > .74) & (p.ax < .90) & (p.y > .335) & (p.y < .385), 'ff9a24')
        for a in ([(.42, 1.93), (.72, 1.86), (.74, 1.62), (.45, 1.66), (.42, 1.93)],):
            p.put(top & line(p.ax, p.z, a, .008), seam)
        # Scoops in the bonnet, the line around it
        p.put(top & poly(p.ax, p.z, [(.20, 1.52), (.33, 1.36), (.36, 1.16), (.22, 1.16)]), dark)
        p.put(top & (p.z > .85) & line(p.ax, p.z, [(0, 1.985), (.66, 1.93)], .008), seam)
        p.put(top & (np.abs(p.z - 1.10) < .012) & (p.ax < .60), dark)
        p.put(top & (p.ax < .024) & (p.z > 2.0) & (p.z < 2.07), 'f1c40f')
        # The black stripe along the side, doors, scoops
        p.put(side & (np.abs(p.y - .40) < .011) & (p.z < 1.9), dark)
        p.put(side & (p.z < .9) & (p.z > -.7) & line(p.z, p.y, [(.80, .72), (.80, .50), (.70, .19), (-.30, .19), (-.42, .45), (-.48, .77)], .0085), seam)
        p.put(side & poly(p.z, p.y, [(-.50, .30), (-.74, .27), (-.80, .53), (-.62, .53)]), dark)
        p.put(side & poly(p.z, p.y, [(-.46, .64), (-.72, .63), (-.80, .755), (-.60, .755)]), dark)
        p.put(side & poly(p.z, p.y, [(.36, .57), (.10, .61), (.10, .69), (.18, .69)]), dark)
        p.put(side & (p.y < .185) & (p.z < .85) & (p.z > -.85), BLACK)
        p.put(side & (p.z < -1.62) & (p.z > -2.0) & (p.y > .33) & (p.y < .62) & (np.floor(p.y * 26) % 2 == 0), dark)
        # Two round lamps on each side in a black mesh
        p.put(rear & (p.ax < .86) & (p.y > .40) & (p.y < .80), '111215')
        p.put(rear & (p.ax < .86) & (p.y > .40) & (p.y < .80) & ((np.floor(p.x * 45) + np.floor(p.y * 45)) % 2 == 0), '24262b')
        for x in (.545, .735):
            p.put(rear & ell(p.ax, p.y, x, .675, .088, .083), '1a0c0c')
        p.put(rear & ell(p.ax, p.y, .735, .675, .076, .071), 'f0241a', glow=TAIL)
        p.put(rear & ell(p.ax, p.y, .735, .675, .032, .030), 'ff7a66', glow=TAIL)
        p.put(rear & ell(p.ax, p.y, .545, .675, .076, .071), 'e01a12', glow=TAIL)
        p.put(rear & ell(p.ax, p.y, .545, .675, .032, .030), 'f7f3ea')
        p.put(rear & (p.y < .33), BLACK)
        self.number(p, np.where(rear, -p.x, 9), .44)
        p.put(top & (p.z < -.75) & (p.z > -1.9) & (p.ax < .52), dark)

    def paint_glass(self, p):
        c = self.paint
        at, roof = np.abs(p.t), np.abs(p.t) < 1
        p.put(True, c)
        self.window(p, roof & (p.z > .12) & (at < .92) & (p.z < 1.03))
        p.put(roof & (p.z > .09) & ((at >= .92) & (at < .96) | (p.z >= 1.03) | (p.z < .12)), '0f1012')
        # The famous slats of plexiglass over the engine
        back = roof & (p.z < -.62) & (p.z > -1.66) & (at < .92)
        self.window(p, back)
        p.put(back & ((p.z * 9.2) % 1 < .36), '16171a', a=255)
        belt, edge = self.c_gy(p.z) + .035, self.c_gr(p.z) - .035
        wide = ~roof & (p.y > belt) & (p.y < edge) & (p.z < .84) & (p.z > -.62)
        p.put(~roof & (p.y > belt - .02) & (p.y < edge + .015) & (p.z < .88) & (p.z > -.66), '0f1012')
        self.window(p, wide)
        p.put(wide & (np.abs(p.z + .30) < .028), c, a=255)

    def details(self):
        m = self.m
        paint, black = m.flat(self.paint, .015), m.flat(BLACK, .06)
        m.group = 'body'
        rows = []
        for z in (2.21, 2.16, 2.02, 1.7):
            w = float(self.c_wb(min(z, 2.17))) + .03
            rows.append([(-w, .115, z), (-w, .145, z), (w, .145, z), (w, .115, z)])
        m.grid(rows, 'flat', black, shine=60, dense=20)
        m.quad(*rows[0], black, two=True, dense=20)
        # The wing grows out of the rear fenders, all in one piece.
        for s in (1, -1):
            m.slab([(-1.50, .84), (-1.80, .98), (-1.95, 1.105), (-2.16, 1.125), (-2.17, .82)], .045, paint, lambda a, b, w, s=s: (s * (.862 + w), b, a), shine=255)
        prof = lambda x: [(x, 1.075 + yy, -2.03 + zz * .30) for zz, yy in ((.5, .008), (.35, .034), (-.1, .046), (-.5, .058), (-.5, .036), (-.1, .012), (.35, -.004), (.5, .008))]
        m.grid([prof(x) for x in np.linspace(-.875, .875, 5)], 'flat', paint, shine=255, dense=20, smooth=50)
        for x, r in ((-.105, .046), (0, .036), (.105, .046)):
            self.pipe(x, .335, -2.19, r)
        self.mirrors(.79, .84, .66, size=.9)
    lamps = ((.67, .37, 2.12), (.64, .675, -2.12))

    def spoke(self, m, metal, rim, out):
        """A star with five plain arms."""
        for k in range(5):
            a = 2 * math.pi * k / 5 + .3
            rows = []
            for far, w, h in ((.03, .045, out - .055), (rim * .4, .042, out - .042), (rim * .75, .036, out - .028), (rim - .01, .05, out - .014)):
                q = lambda ww, hh, far=far: np.array([hh, far * math.cos(a) - ww * math.sin(a), far * math.sin(a) + ww * math.cos(a)])
                rows.append([q(w, h - .035), q(w * .72, h), q(-w * .72, h), q(-w, h - .035)])
            m.grid(rows, 'flat', metal, shine=220, dense=36)


# ------------------------------------------------------------------ Nissan Skyline GT-R R34

class Skyline(Car):
    name = 'skyline'
    colours = ('1a4fc4', 'dfe3e8', '4b2a78')
    scale = (1.17, 1.1, 1.13)
    axles = (1.35, -1.315)
    radius = (.33, .33)
    tyre = (.25, .25)
    track = (.90, .905)
    arch = .04
    round = 1.15
    crown = 3.4
    tuck = 1.4
    flare = .020
    seat = (.36, 0, -.22)
    wheel_at = (.36, .86, .34)
    cabin = (-.95, .74)
    plate = 'R 34 GTR'
    leather, accent, badge, caliper = '23252a', '2f63d8', 'c21f24', 'd8a514'
    rim_colour, lock, spokes, rim = 'a7abb3', '55585e', 6, .77
    hc = [(2.22, .44), (2.19, .60), (2.10, .685), (1.85, .735), (1.35, .80), (.95, .86), (.75, .89), (0, .92), (-1.0, .965), (-1.5, .985), (-2.1, .985), (-2.30, .97), (-2.38, .90), (-2.41, .74)]
    hs = [(2.22, .45), (2.19, .60), (2.10, .685), (1.85, .745), (1.35, .825), (.95, .865), (.4, .885), (-.4, .915), (-1.0, .945), (-1.5, .965), (-2.1, .965), (-2.30, .95), (-2.38, .88), (-2.41, .74)]
    ws = [(2.22, .60), (2.19, .70), (2.05, .76), (1.6, .78), (1.0, .785), (0, .785), (-1.0, .79), (-1.8, .775), (-2.25, .745), (-2.41, .70)]
    ww = [(2.22, .70), (2.18, .78), (2.05, .85), (1.75, .885), (1.35, .90), (.9, .88), (.4, .865), (-.4, .865), (-.85, .885), (-1.315, .905), (-1.8, .89), (-2.2, .865), (-2.36, .82), (-2.41, .78)]
    hw = [(2.22, .36), (2.0, .55), (1.35, .68), (.5, .62), (-.5, .64), (-1.315, .72), (-2.1, .68), (-2.41, .55)]
    wb = [(2.22, .66), (2.1, .78), (1.8, .83), (.9, .84), (0, .835), (-.9, .845), (-1.8, .85), (-2.41, .72)]
    hb = [(2.22, .16), (1.8, .15), (.9, .18), (-.9, .18), (-1.8, .21), (-2.41, .27)]
    gc = [(.88, .86), (.75, .945), (.45, 1.13), (.2, 1.265), (.02, 1.325), (-.2, 1.352), (-.6, 1.345), (-.92, 1.30), (-1.2, 1.18), (-1.5, 1.03), (-1.64, .965)]
    gr = [(.88, .855), (.75, .92), (.45, 1.085), (.2, 1.215), (.02, 1.28), (-.2, 1.305), (-.6, 1.295), (-.92, 1.25), (-1.2, 1.135), (-1.5, 1.0), (-1.64, .955)]
    gw = [(.88, .56), (.75, .62), (.45, .60), (.2, .585), (-.2, .57), (-.6, .565), (-.92, .56), (-1.2, .575), (-1.5, .59), (-1.64, .56)]
    gb = [(.88, .60), (.75, .735), (.45, .765), (-.2, .765), (-.9, .755), (-1.3, .72), (-1.64, .60)]
    gy = [(.88, .85), (.6, .865), (0, .89), (-.7, .92), (-1.64, .95)]

    def paint_body(self, p):
        c = self.paint
        p.put(True, c)
        dark, seam = '0d0e10', dim(c, .35)
        top, side = np.abs(p.t) < 6.5, np.abs(p.t) >= 5.5
        front, rear = p.z > 1.9, (p.z < -2.1) & (p.nz < -.3)
        p.put((np.abs(p.t) < 6.9) & (p.z < .72) & (p.z > -1.08) & (p.ax < .71), a=0)
        nose = front & (p.nz > .15)
        # The big mouth with the intercooler, slots beside it, the slim grille with the badge
        p.put(nose & poly(p.ax, p.y, [(-.01, .21), (.46, .21), (.50, .40), (-.01, .40)]), dark)
        p.put(nose & (p.ax < .44) & (p.y > .235) & (p.y < .375) & (np.floor(p.y * 60) % 2 == 0), '6d7178')
        p.put(nose & poly(p.ax, p.y, [(.57, .24), (.76, .25), (.76, .38), (.59, .38)]), dark)
        p.put(nose & (p.ax > .30) & (p.ax < .46) & (p.y > .425) & (p.y < .455), dark)
        p.put(nose & (p.ax < .36) & (p.y > .555) & (p.y < .625), dark)
        p.put(nose & text(p.x, p.y, 'GT-R', 0, .562, .0125), 'e8383d')
        # Angular lamps
        eye = front & (p.nz > .05)
        lamp = [(.42, .55), (.42, .635), (.60, .69), (.87, .70), (.87, .575), (.60, .54)]
        p.put(eye & poly(p.ax, p.y, lamp), '9ba4ae')
        p.put(eye & poly(p.ax, p.y, lamp) & line(p.ax, p.y, lamp + lamp[:1], .009), '14161a')
        for x, r in ((.52, .036), (.655, .044)):
            p.put(eye & ell(p.ax, p.y, x, .612, r + .008, r + .008), '22262b')
            p.put(eye & ell(p.ax, p.y, x, .612, r, r), 'ffffff', glow=HEAD)
        p.put(eye & (p.ax > .775) & poly(p.ax, p.y, lamp), 'ff9a24')
        # Bonnet, doors, fuel cap
        p.put(top & (p.z > .8) & line(p.ax, p.z, [(0, 2.12), (.66, 2.07), (.72, .84)], .0085), seam)
        p.tint(top & (p.z > .95) & line(p.ax, p.z, [(.34, 2.05), (.44, .95)], .012), .78)
        p.put(top & (p.z > 1.0) & (p.z < 1.05) & (p.ax < .22), dark)
        p.put(side & (p.z < .9) & (p.z > -.8) & line(p.z, p.y, [(.70, .88), (.70, .28), (.62, .235), (-.50, .235), (-.56, .50), (-.62, .92)], .0085), seam)
        p.put(side & (np.abs(p.y - .765) < .017) & (p.z > -.50) & (p.z < -.30), dim(c, .55))
        p.put(side & (np.abs(p.y - .36) < .008) & (p.z < .84) & (p.z > -.86), dim(c, .6))
        p.put(side & (p.y < .205) & (p.z < .84) & (p.z > -.84), BLACK)
        p.put((p.x < 0) & side & (np.abs(np.maximum(np.abs(p.z + 1.66), np.abs(p.y - .80)) - .07) < .007), seam)
        p.put(side & (p.z > .74) & (p.z < .90) & (np.abs(p.y - .60) < .035), dark)
        # The four rings
        for x, r in ((.665, .098), (.405, .083)):
            p.put(rear & ell(p.ax, p.y, x, .755, r + .014, r + .014), '17090a')
            p.put(rear & ell(p.ax, p.y, x, .755, r, r), 'ff2a1c', glow=TAIL)
            p.put(rear & ell(p.ax, p.y, x, .755, r * .62, r * .62), '8f0f0d')
            p.put(rear & ell(p.ax, p.y, x, .755, r * .34, r * .34), 'ff5a40', glow=TAIL)
        p.put(rear & text(-p.x, p.y, 'GT-R', .17, .86, .0105), 'e8383d')
        p.put(rear & (np.abs(p.y - .60) < .0075), seam)
        p.put(rear & (p.y < .30), BLACK)
        self.number(p, np.where(rear, -p.x, 9), .44)
        p.put(top & (p.z < -1.6) & line(p.ax, p.z, [(.72, -1.62), (.70, -2.36)], .0085), seam)

    def paint_glass(self, p):
        c = self.paint
        at, roof = np.abs(p.t), np.abs(p.t) < 1
        p.put(True, c)
        self.window(p, roof & (p.z > .05) & (at < .92) & (p.z < .83))
        p.put(roof & (p.z > .02) & ((at >= .92) & (at < .96) | (p.z >= .83) | (p.z < .05)), '0f1012')
        self.window(p, roof & (p.z < -.96) & (p.z > -1.55) & (at < .90))
        p.put(roof & (p.z < -.93) & ((at >= .90) & (at < .95) | (p.z <= -1.55) | (p.z > -.96)), '0f1012')
        belt, edge = self.c_gy(p.z) + .035, self.c_gr(p.z) - .04
        wide = ~roof & (p.y > belt) & (p.y < edge) & (p.z < .62) & (p.z > -1.12)
        p.put(~roof & (p.y > belt - .02) & (p.y < edge + .015) & (p.z < .66) & (p.z > -1.16), '0f1012')
        self.window(p, wide)
        p.put(wide & (np.abs(p.z + .58) < .035), '0f1012', a=255)

    def details(self):
        m = self.m
        paint, black, carbon = m.flat(self.paint, .015), m.flat(BLACK, .06), m.weave(CARBON)
        m.group = 'body'
        rows = []
        for z in (2.27, 2.23, 2.12, 1.86):
            w = float(self.c_wb(min(z, 2.2))) + .035
            rows.append([(-w, .125, z), (-w, .155, z), (w, .155, z), (w, .125, z)])
        m.grid(rows, 'flat', carbon, shine=90, dense=220)
        m.quad(*rows[0], black, two=True, dense=20)
        for s in (1, -1):
            m.box((s * .82, .15, .86), (s * .89, .20, -.86), paint, shine=220)
        # The big wing: two posts and a blade that can be set
        prof = lambda x: [(x, 1.245 + yy, -2.16 + zz * .27) for zz, yy in ((.5, .0), (.35, .03), (-.1, .042), (-.5, .062), (-.5, .048), (-.1, .012), (.5, 0))]
        m.grid([prof(x) for x in np.linspace(-.78, .78, 5)], 'flat', paint, shine=255, dense=20, smooth=50)
        for s in (1, -1):
            m.slab([(-1.98, 1.20), (-2.0, 1.29), (-2.31, 1.325), (-2.32, 1.21)], .02, paint, lambda a, b, w, s=s: (s * .785 + w - .01, b, a), shine=255)
            m.slab([(-1.98, .96), (-2.06, 1.25), (-2.24, 1.27), (-2.28, .95)], .05, paint, lambda a, b, w, s=s: (s * .60 + w - .025, b, a), shine=255)
        self.pipe(-.55, .27, -2.44, .062)
        m.group = 'body'
        for x in (-.30, -.10, .10, .30):
            m.box((x - .006, .205, -2.1), (x + .006, .27, -2.41), black, shine=60)
        self.mirrors(.81, .965, .58)
    lamps = ((.60, .612, 2.14), (.60, .755, -2.40))

    def spoke(self, m, metal, rim, out):
        """Six straight arms, as every tuned Japanese car has them."""
        for k in range(6):
            a = 2 * math.pi * k / 6
            rows = []
            for far, w, h in ((.03, .030, out - .06), (rim * .4, .026, out - .045), (rim * .8, .023, out - .028), (rim - .01, .034, out - .014)):
                q = lambda ww, hh, far=far, a=a: np.array([hh, far * math.cos(a) - ww * math.sin(a), far * math.sin(a) + ww * math.cos(a)])
                rows.append([q(w, h - .035), q(w * .75, h), q(-w * .75, h), q(-w, h - .035)])
            m.grid(rows, 'flat', metal, shine=220, dense=36)


# ------------------------------------------------------------------ Bugatti Chiron

class Chiron(Car):
    name = 'chiron'
    colours = ('1f86d6', 'c21f28', 'e6e8ec')
    scale = (1.12, 1.17, 1.16)
    axles = (1.355, -1.355)
    radius = (.35, .365)
    tyre = (.285, .355)
    track = (.985, 1.0)
    round = 1.9
    seat = (.38, 0, -.10)
    wheel_at = (.38, .74, .46)
    cabin = (-.72, .84)
    plate = 'W 16 1500'
    leather, accent, badge, caliper = '2a2220', '1f86d6', 'c21f28', '1f86d6'
    rim_colour, lock, spokes, rim = '5b5e66', '23252a', 9, .80
    hc = [(2.28, .44), (2.24, .565), (2.12, .635), (1.8, .69), (1.355, .755), (1.0, .82), (0, .86), (-.9, 1.02), (-1.4, .985), (-1.9, .92), (-2.15, .87), (-2.24, .78), (-2.28, .66)]
    hs = [(2.28, .43), (2.24, .54), (2.12, .635), (1.8, .755), (1.355, .83), (.9, .825), (.3, .81), (-.3, .84), (-.8, .90), (-1.355, .935), (-1.9, .905), (-2.15, .86), (-2.24, .78), (-2.28, .66)]
    ws = [(2.28, .34), (2.24, .50), (2.12, .62), (1.8, .735), (1.355, .78), (.8, .775), (0, .775), (-.8, .81), (-1.355, .81), (-1.9, .75), (-2.2, .66), (-2.28, .56)]
    ww = [(2.28, .46), (2.24, .64), (2.12, .80), (1.85, .945), (1.355, 1.0), (.9, .975), (.4, .945), (-.2, .95), (-.7, .99), (-1.355, 1.02), (-1.8, .995), (-2.1, .93), (-2.24, .84), (-2.28, .76)]
    hw = [(2.28, .28), (2.1, .42), (1.355, .60), (.4, .54), (-.5, .60), (-1.355, .68), (-2.0, .66), (-2.28, .52)]
    wb = [(2.28, .42), (2.15, .74), (1.8, .90), (.9, .92), (0, .91), (-.9, .95), (-1.8, .94), (-2.28, .72)]
    hb = [(2.28, .15), (1.9, .125), (.9, .14), (-.9, .15), (-1.8, .19), (-2.28, .27)]
    gc = [(1.10, .785), (.95, .86), (.6, 1.01), (.3, 1.12), (.05, 1.18), (-.2, 1.205), (-.5, 1.195), (-.9, 1.135), (-1.4, 1.02), (-1.85, .925)]
    gr = [(1.10, .78), (.95, .835), (.6, .97), (.3, 1.07), (.05, 1.13), (-.2, 1.15), (-.5, 1.135), (-.9, 1.075), (-1.4, .985), (-1.85, .905)]
    gw = [(1.10, .50), (.95, .59), (.6, .585), (.3, .565), (-.2, .535), (-.9, .47), (-1.4, .38), (-1.85, .26)]
    gb = [(1.10, .55), (.95, .72), (.6, .77), (0, .775), (-.5, .765), (-.9, .69), (-1.4, .52), (-1.85, .34)]
    gy = [(1.10, .775), (.9, .795), (.2, .80), (-.3, .83), (-.9, .92), (-1.4, .955), (-1.85, .90)]

    def paint_body(self, p):
        c, second = self.paint, '14161b'
        p.put(True, c)
        dark, seam = '0a0b0d', dim(c, .35)
        top, side = np.abs(p.t) < 6.5, np.abs(p.t) >= 5.5
        front, rear = p.z > 1.8, (p.z < -1.95) & (p.nz < -.2)
        # Everything behind the big C is dark.
        big = ((p.z + .02) / .62) ** 2 + ((p.y - .54) / .42) ** 2
        p.put((p.z < -.02) & side & (big > 1) | (p.z < -.55) & top, second)
        p.put(side & (p.z < .02) & (np.abs(np.sqrt(big) - 1) < .045) & (p.y > .15), 'c9ccd2')
        p.put(side & (p.z < -.10) & (big > .62) & (big < .92) & (p.y > .28) & (p.y < .80), dark)
        p.put((np.abs(p.t) < 6.9) & (p.z < .82) & (p.z > -.80) & (p.ax < .71), a=0)
        nose = front & (p.nz > .12)
        # The horseshoe
        shoe = lambda k: ell(p.ax, p.y, 0, .40, .175 * k, .185 * k) & (p.y > .33) | (p.ax < (.175 - (.33 - p.y) * .25) * k) & (p.y > .19) & (p.y <= .40)
        p.put(nose & shoe(1.12), 'd5d8dd')
        p.put(nose & shoe(1), '0e0f12')
        p.put(nose & shoe(1) & ((np.floor(p.x * 50) + np.floor(p.y * 50)) % 2 == 0), '3a3d44')
        p.put(nose & ell(p.ax, p.y, 0, .535, .055, .026), 'd3202a')
        # Ducts and four square eyes on each side
        p.put(nose & poly(p.ax, p.y, [(.26, .19), (.88, .19), (.93, .30), (.80, .385), (.30, .345)]), dark)
        p.put(nose & (p.ax > .30) & (p.ax < .74) & (p.y > .22) & (p.y < .32) & (np.floor(p.y * 55) % 2 == 0), '26282e')
        eye = front & (p.nz > .02)
        p.put(eye & poly(p.ax, p.y, [(.40, .505), (.86, .585), (.90, .515), (.44, .425)]), '14171c')
        for k in range(4):
            x = .485 + k * .105
            y = .478 + k * .0185
            p.put(eye & (np.abs(p.ax - x) < .036) & (np.abs(p.y - y) < .025), 'f6faff', glow=HEAD)
        # A spine over the whole length
        p.put(top & (p.ax < .012) & (p.z > .8), dim(c, .55))
        p.put(top & (p.z > .8) & line(p.ax, p.z, [(.16, 2.2), (.36, 1.6), (.58, 1.02)], .008), seam)
        p.put(side & (p.z > -.60) & (p.z < .9) & line(p.z, p.y, [(.80, .81), (.80, .45), (.68, .20), (-.20, .20)], .0085), seam)
        p.put(side & (p.y < .185) & (p.z < .93) & (p.z > -.93), BLACK)
        # One thin line of light over a black grille
        p.put(rear & (p.ax < .94) & (p.y > .20) & (p.y < .76), '0e0f12')
        p.put(rear & (p.ax < .84) & (p.y > .42) & (p.y < .70) & ((np.floor(p.x * 40) + np.floor(p.y * 40)) % 2 == 0), '24262c')
        p.put(rear & (np.abs(p.y - .735) < .014) & (p.ax < .86), 'ff2a1c', glow=TAIL)
        p.put(rear & text(-p.x, p.y, 'BUGATTI', 0, .60, .016), 'd5d8dd')
        self.number(p, np.where(rear, -p.x, 9), .455, 'W 16 15')

    def paint_glass(self, p):
        c = self.paint
        at, roof = np.abs(p.t), np.abs(p.t) < 1
        p.put(True, '14161b')
        p.put((at < 1.13) & (p.z > -.45), c)
        self.window(p, roof & (p.z > .06) & (at < .92) & (p.z < 1.05))
        p.put(roof & (p.z > .03) & ((at >= .92) & (at < .96) | (p.z >= 1.05) | (p.z < .06)), '0f1012')
        belt, edge = self.c_gy(p.z) + .035, self.c_gr(p.z) - .035
        p.put(~roof & (p.y > belt - .02) & (p.y < edge + .015) & (p.z < .86) & (p.z > -.62), '0f1012')
        self.window(p, ~roof & (p.y > belt) & (p.y < edge) & (p.z < .82) & (p.z > -.56))
        p.put(roof & (at < .05) & (p.z < 0), 'c9ccd2')
        # The engine lies open between two strips.
        p.put(roof & (p.z < -.95) & (p.z > -1.75) & (at > .12) & (at < .8), '08090a')
        p.put(roof & (p.z < -.95) & (p.z > -1.75) & (at > .2) & (at < .72) & (np.floor(p.z * 18) % 2 == 0), '70747c')
        # The silver C ends in the edge of the roof.
        p.put((np.abs(at - 1.13) < .07) & (p.z < .55) & (p.z > -.62), 'c9ccd2')

    def details(self):
        m = self.m
        black, carbon, silver, dark = m.flat(BLACK, .06), m.weave(CARBON), m.flat('c9ccd2', .03), m.flat('14161b', .05)
        m.group = 'body'
        rows = []
        for z in (2.31, 2.27, 2.15, 1.88):
            w = float(self.c_wb(min(z, 2.26))) + .03
            rows.append([(-w, .11, z), (-w, .135, z), (w, .135, z), (w, .11, z)])
        m.grid(rows, 'flat', carbon, shine=110, dense=220)
        m.quad(*rows[0], black, two=True, dense=20)
        prof = lambda x: [(x, .955 + yy - abs(x) ** 2 * .05, -2.10 + zz * .26) for zz, yy in ((.5, .0), (.3, .02), (-.2, .034), (-.5, .062), (-.5, .048), (-.1, .008), (.5, 0))]
        m.grid([prof(x) for x in np.linspace(-.74, .74, 7)], 'flat', dark, shine=230, dense=20, smooth=50)
        for s in (1, -1):
            m.box((s * .42, .84, -2.0), (s * .47, .975, -2.12), black, shine=80)
            m.box((s * .92, .115, .92), (s * .985, .145, -.92), carbon, shine=110)
        for x in (-.15, -.052, .052, .15):
            self.pipe(x, .345, -2.32, .048)
        m.group = 'body'
        for x in (-.66, -.44, -.26, .26, .44, .66):
            m.box((x - .008, .19, -1.98), (x + .008, .30, -2.30), black, shine=60)
        self.mirrors(.83, .905, .66)
    lamps = ((.64, .505, 2.12), (.60, .735, -2.26))


CARS = {c.name: c for c in (Gt3, Aventador, F40, Skyline, Chiron)}


# ------------------------------------------------------------------ files

GROUPS = ['body', 'glass', 'front', 'rear', 'caliper0', 'caliper1', 'steer']


def write(cls):
    base = OUT / 'racers'
    base.mkdir(parents=True, exist_ok=True)
    art = OUT / 'textures/entity/racer'
    art.mkdir(parents=True, exist_ok=True)
    for n, colour in enumerate(cls.colours):
        car = cls(colour)
        m = car.build()
        px, glow = m.pack()
        Image.fromarray(px, 'RGBA').save(art / f'{cls.name}_{n}.png', optimize=True)
        if n:
            continue
        Image.fromarray(glow, 'RGBA').save(art / f'{cls.name}_glow.png', optimize=True)
        sx, sy, sz = cls.scale
        out = [struct.pack('>i', len(GROUPS))]
        count = {}
        for g in GROUPS:
            faces = [f for f in m.faces if f[0] == g]
            count[g] = len(faces)
            out.append(struct.pack('>i', len(faces)))
            for _, patch, q, c, shine, lit in faces:
                patch = patch['same']
                out.append(struct.pack('>BB', shine, lit))
                for (p, u, v), nn in zip(q, c):
                    nn = nn / np.array([sx, sy, sz])
                    nn = nn / max(1e-9, np.linalg.norm(nn))
                    out.append(struct.pack('>3f3h2f', p[0] * sx, p[1] * sy, p[2] * sz, *(int(round(x * 32767)) for x in nn), (patch['x'] + u) / m.WIDE, (patch['y'] + v) / m.high))
        (base / f'{cls.name}.bin').write_bytes(b''.join(out))
        three = lambda p: [round(p[0] * sx, 3), round(p[1] * sy, 3), round(p[2] * sz, 3)]
        meta = {'colours': len(cls.colours), 'axles': [round(a * sz, 3) for a in cls.axles], 'radius': [round(r * sy, 3) for r in cls.radius], 'track': [round((t - w / 2) * sx, 3) for t, w in zip(cls.track, cls.tyre)],
                'seat': three(cls.seat), 'wheel': three(cls.wheel_at), 'pipes': [three(p) for p in car.pipes], 'lamps': [three(p) for p in cls.lamps], 'size': [round(max(v for _, v in cls.ww) * 2 * sx, 3), round(max(v for _, v in cls.gc) * sy, 3), round((max(v for v, _ in cls.hc) - min(v for v, _ in cls.hc)) * sz, 3)]}
        (base / f'{cls.name}.json').write_text(json.dumps(meta, indent='\t') + '\n')
        print(cls.name, sum(count.values()), 'faces', count, 'texture', px.shape)


if __name__ == '__main__':
    for name in sys.argv[1:] or CARS:
        write(CARS[name])
