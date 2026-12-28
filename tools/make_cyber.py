"""The weapons from the future: the remote for the railgun in orbit, and the prism. Real faces, built like the rifle in make_sniper.py.

    python3 tools/make_cyber.py [folder for a preview]

Writes guns/<name>.bin and the picture for the slot. The parts and what the game does with them stand in RailgunView and PrismView.
"""
import math
import struct
import sys
from pathlib import Path

import numpy as np
from PIL import Image

from make_sniper import OUT, Part, picture

SHELL, SHELL_DARK, FRAME, STEEL, BRIGHT, HOLE, RUBBER = 'c9cfd2', '8f979c', '2a2e33', '4b5158', '9aa2aa', '0b0d0e', '1a1c1f'
GREEN, GREEN_HOT, GREEN_DEEP, AMBER = '3dff62', 'c8ffd0', '12a838', 'ffb02e'
BORE = 2.6


def stripes(p, z0, z1, y0, y1, x, n):
    """Warning stripes."""
    w = (z1 - z0) / n
    for i in range(n):
        a = z0 + i * w
        p.decal([(a, y0), (a + w * 0.55, y0), (a + w * 1.05, y1), (a + w * 0.5, y1)], x, 'e0a818')


def railgun_body():
    b = Part('body', 11)
    # ---- frame: grip, stock and the long keel below the rails
    b.plate([(16, 0.4), (15, -1.2), (6.5, -1.8), (2.4, -1.8), (2.0, -1.4), (-2.2, -1.4), (-3.4, -5.8), (-4.2, -6.6), (-6.6, -6.4), (-7.0, -5.4), (-5.9, -1.4), (-7.6, -0.6), (-13.4, -1.0), (-15.0, -3.6),
             (-17.4, -3.9), (-18.0, -3.0), (-18.0, 3.6), (-17.0, 4.4), (-7.0, 4.4), (-5.6, 1.2)], 1.25, 0.35, FRAME)
    # Hole in the stock, seen as a dark field with a rim
    b.decal([(-9.0, 2.9), (-15.4, 2.9), (-15.9, -0.2), (-9.4, 0.4)], 1.26, HOLE)
    b.box(-1.45, -4.0, -19.0, 1.45, 4.2, -17.9, RUBBER, 0.4)
    for i in range(6):
        b.box(-1.5, -3.4 + i * 1.25, -18.75, 1.5, -2.9 + i * 1.25, -18.3, HOLE)
    for i in range(5):
        y, z = -2.4 - i * 0.75, -4.2 - i * 0.32
        b.decal([(z + 1.1, y), (z - 1.0, y + 0.1), (z - 1.05, y - 0.25), (z + 1.0, y - 0.35)], 1.26, HOLE)
    b.plate([(-0.2, -1.0), (0.35, -1.0), (0.6, -2.0), (1.0, -2.8), (0.6, -2.9), (0.05, -2.2)], 0.26, 0.06, AMBER)
    b.plate([(-2.2, -1.2), (-2.7, -3.4), (-2.0, -3.8), (2.2, -3.7), (3.0, -3.0), (3.0, -1.4), (2.5, -1.4), (2.4, -2.8), (1.9, -3.25), (-1.9, -3.3), (-1.7, -1.2)], 0.4, 0.1, STEEL)

    # ---- white shell around the reactor, open in the middle so that the turning drum shows
    b.plate([(-7.6, 1.2), (-6.4, 4.9), (-4.4, 5.6), (-2.2, 5.6), (-1.6, 4.9), (-1.6, 0.4), (-2.4, -0.6), (-6.2, -0.6)], 2.1, 0.55, SHELL)
    b.plate([(6.2, 0.2), (6.2, 4.9), (6.8, 5.6), (10.6, 5.6), (13.0, 4.6), (13.6, 2.6), (12.6, 0.2), (10.4, -0.9), (7.0, -0.9)], 2.1, 0.55, SHELL)
    b.box(-1.1, 5.0, -2.0, 1.1, 5.9, 6.6, SHELL_DARK, 0.3)
    b.box(-1.7, -1.5, -1.8, 1.7, -0.1, 6.4, FRAME, 0.3)
    b.both(1.6, 0.0, -1.8, 2.0, 0.6, 6.4, STEEL)
    b.both(1.6, 4.5, -1.8, 2.0, 5.0, 6.4, STEEL)
    stripes(b, 7.4, 11.4, -0.3, 0.35, 2.115, 5)
    b.decal([(-6.0, 1.0), (-2.4, 1.0), (-2.4, 0.4), (-5.8, 0.4)], 2.115, SHELL_DARK, 0.7)
    for z, y in ((-5.4, 4.5), (-2.4, 4.6), (7.1, 4.6), (11.8, 3.9), (-5.6, 0.1)):
        b.tube([(-2.17, 0.28), (2.17, 0.28)], STEEL, axis='x', n=6, at=(y, z))
    # Cooling slots
    for i in range(4):
        z = 8.0 + i * 1.0
        b.decal([(z, 4.8), (z + 0.5, 4.8), (z + 0.1, 3.6), (z - 0.4, 3.6)], 2.115, HOLE)

    # ---- two rails with a gap, held together by five clamps
    for s in (1, -1):
        y = BORE + s * 1.55
        lo, hi = min(y, y + s * 1.5), max(y, y + s * 1.5)
        b.box(-0.95, lo, 12.0, 0.95, hi, 34.6, FRAME, 0.25)
        b.box(-0.6, min(y, y - s * 0.22), 12.4, 0.6, max(y, y - s * 0.22), 35.0, BRIGHT)
        # The ends point inwards, like a beak.
        e = [(34.6, y), (34.6, y + s * 1.5), (37.8, y + s * 0.5), (38.4, y - s * 0.3), (36.4, y - s * 0.22)]
        b.plate(e, 0.8, 0.2, SHELL)
        b.both(0.95, lo + 0.35, 13.4, 1.12, hi - 0.35, 33.8, STEEL)
    for i, z in enumerate((14.0, 18.2, 22.4, 26.6, 30.8)):
        r = 1.0 - i * 0.05
        for s in (1, -1):
            b.box(min(s * 1.25, s * 2.0), BORE - 3.3 * r, z, max(s * 1.25, s * 2.0), BORE + 3.3 * r, z + 1.5, SHELL, 0.25)
        b.box(-1.7, BORE + 2.9 * r, z + 0.1, 1.7, BORE + 3.6 * r, z + 1.4, SHELL_DARK, 0.25)
        b.box(-1.7, BORE - 3.6 * r, z + 0.1, 1.7, BORE - 2.9 * r, z + 1.4, SHELL_DARK, 0.25)
    # Handle for the left hand
    b.plate([(9.6, -0.8), (13.6, -0.8), (13.2, -2.0), (12.6, -4.6), (11.0, -4.8), (10.4, -2.0)], 0.95, 0.3, RUBBER)
    # Cables from the reactor to the first clamps
    for s in (1, -1):
        pts = [(s * 1.9, 4.0, 11.6), (s * 2.55, 4.7, 13.2), (s * 2.5, 5.0, 15.6), (s * 1.6, 5.7, 18.4)]
        for a, c in zip(pts, pts[1:]):
            b.rod(a, c, 0.3, RUBBER, 6)
        pts = [(s * 1.7, 0.6, -6.6), (s * 1.9, -0.4, -9.0), (s * 1.3, 0.2, -11.0)]
        for a, c in zip(pts, pts[1:]):
            b.rod(a, c, 0.26, 'a8342c' if s > 0 else RUBBER, 6)

    # ---- on top: arm of the screen, foot of the dish, antenna
    b.box(-0.5, 5.7, 3.4, 0.5, 6.6, 5.4, FRAME, 0.15)
    b.plate([(3.6, 6.3), (5.0, 6.3), (5.6, 10.4), (4.4, 10.4)], 2.35, 0.15, FRAME)
    b.tube([(5.4, 0.7), (6.3, 0.7), (6.4, 0.45), (7.2, 0.45)], STEEL, axis='y', n=8, at=(0, -5))
    b.rod((-1.5, 4.6, -7.6), (-1.7, 10.8, -8.6), 0.14, BRIGHT, 5)
    b.rod((-1.45, 4.4, -7.5), (-1.55, 6.2, -7.85), 0.3, RUBBER, 6)
    return b


def railgun_glow():
    b = Part('glow', 12)
    q = lambda *a, c=GREEN: b.quad(*a, c, 1, True)
    # Light inside the rails, brightest in the middle
    for s in (1, -1):
        for x, w, c in ((0, 0.34, GREEN_HOT),):
            y = BORE + s * 1.31
            a, z0, z1 = w, 13, 34.4
            p = [(x - a, y, z0), (x + a, y, z0), (x + a, y, z1), (x - a, y, z1)]
            q(*(p if s > 0 else p[::-1]), c=c)
        for sx in (1, -1):
            x, lo = sx * 1.13, BORE + s * 2.3
            p = [(x, lo - 0.12, 13.8), (x, lo - 0.12, 33.4), (x, lo + 0.12, 33.4), (x, lo + 0.12, 13.8)]
            q(*(p[::-1] if sx > 0 else p))
    # A bar through the whole gap: what is going to be shot
    b.tube([(12.4, 0.5), (13, 0.62), (33, 0.34), (36.5, 0.02)], GREEN, y=BORE, n=6)
    for p in b.faces:
        pass
    # Clamps
    for i, z in enumerate((14.0, 18.2, 22.4, 26.6, 30.8)):
        r = 1.0 - i * 0.05
        for sx in (1, -1):
            x = sx * 2.02
            p = [(x, BORE - 1.7 * r, z + 0.5), (x, BORE - 1.7 * r, z + 1.0), (x, BORE + 1.7 * r, z + 1.0), (x, BORE + 1.7 * r, z + 0.5)]
            q(*(p[::-1] if sx > 0 else p))
    # Screen: towards the eye with a cross, a globe and lines
    z, y0, y1 = 3.5, 6.75, 10.05
    lean = lambda x, y: (x, y, 3.52 + (y - 6.3) * 0.195 - 0.06)
    def pane(x0, y0, x1, y1, c, up=0.0):
        a = [np.array(lean(x, y)) - np.array((0, 0, up)) for x, y in ((x1, y0), (x0, y0), (x0, y1), (x1, y1))]
        b.quad(*a[::-1], c, 1, True)
    pane(-2.05, 6.7, 2.05, 10.05, '06240e')
    for k in range(14):
        a, c = k * math.tau / 14, (k + 1) * math.tau / 14
        for r in (1.15, 0.6):
            m = (math.cos((a + c) / 2) * r, 8.45 + math.sin((a + c) / 2) * r)
            pane(m[0] - 0.13, m[1] - 0.13, m[0] + 0.13, m[1] + 0.13, GREEN, 0.02)
    pane(-1.5, 8.41, 1.5, 8.49, GREEN_DEEP, 0.015)
    pane(-0.04, 7.1, 0.04, 9.8, GREEN_DEEP, 0.015)
    for i in range(4):
        pane(1.45, 7.0 + i * 0.32, 1.45 + 0.42 - 0.1 * i, 7.16 + i * 0.32, GREEN_HOT, 0.02)
        pane(-1.9, 9.25 + i * 0.18, -1.35 + 0.12 * (i % 3), 9.34 + i * 0.18, GREEN, 0.02)
    # Small lights on the shell, tip of the antenna
    for sx in (1, -1):
        for k in range(3):
            x, zz = sx * 2.12, -5.6 + k * 0.9
            p = [(x, 2.6, zz), (x, 2.6, zz + 0.55), (x, 3.2, zz + 0.55), (x, 3.2, zz)]
            q(*(p[::-1] if sx > 0 else p), c=GREEN if k else AMBER)
    b.tube([(10.7, 0.24), (11.2, 0.24)], 'ff4a3a', axis='y', n=6, at=(-1.7, -8.6))
    b.faces = [(np.clip(np.array(c), 0, 255), True, f) for c, _, f in b.faces]
    return b


def railgun_drum():
    """The reactor: turns around the barrel, stripes of light between its ribs."""
    b = Part('drum', 13)
    b.tube([(-1.6, 1.5), (6.2, 1.5)], HOLE, y=BORE, n=12)
    for k in range(6):
        a = k * math.tau / 6
        c, s = math.cos(a) * 1.62, math.sin(a) * 1.62
        b.rod((c, BORE + s, -1.6), (c, BORE + s, 6.2), 0.38, STEEL, 6)
        c, s = math.cos(a + math.pi / 6) * 1.42, math.sin(a + math.pi / 6) * 1.42
        b.rod((c, BORE + s, -1.5), (c, BORE + s, 6.1), 0.3, GREEN, 6)
    for z in (-1.2, 2.0, 5.2):
        b.tube([(z, 1.95), (z + 0.6, 1.95)], BRIGHT, y=BORE, n=12, edge=1.2)
    return b


def dish():
    """Origin at its joint."""
    b = Part('dish', 14)
    n = 12
    ring = lambda r, z, turn=1: [(math.cos(turn * (k + 0.5) * math.tau / n) * r, 1.6 + math.sin(turn * (k + 0.5) * math.tau / n) * r, z) for k in range(n)]
    b.rod((0, 0, 0), (0, 1.2, 0), 0.4, STEEL, 8)
    b.tube([(-0.9, 0.5), (0.2, 0.7)], STEEL, y=1.6, n=8)
    b.ring([ring(0.6, 0), ring(1.7, 0.45), ring(2.6, 1.2)], SHELL, (True, False))
    inner = [ring(2.6, 1.2), ring(1.7, 0.6), ring(0.5, 0.2)]
    b.ring(inner, SHELL_DARK, (False, True))
    b.rod((0, 1.6, 0.2), (0, 1.6, 2.4), 0.12, BRIGHT, 5)
    b.tube([(2.3, 0.3), (2.8, 0.3)], AMBER, y=1.6, n=6)
    return b


PINK, PINK_HOT, CYAN, CYAN_HOT, VIOLET, NIGHT, NIGHT_EDGE = 'ff2fb4', 'ffd0f2', '22e6ff', 'd4fbff', '8a4bff', '1b1c26', '34364a'
# The middle of the glass, where the light goes through
GLASS = 24.5


def prism_body():
    """Short and heavy: everything stands around the piece of glass at the front."""
    b = Part('body', 21)
    b.plate([(12.5, -1.0), (6.6, -2.2), (2.6, -2.0), (2.0, -1.5), (-2.0, -1.5), (-3.2, -5.9), (-4.1, -6.7), (-6.6, -6.4), (-7.0, -5.5), (-5.8, -1.6), (-9.0, -1.2), (-11.0, -3.6), (-13.8, -3.8), (-14.6, -2.8), (-14.6, 3.0),
             (-12.8, 5.0), (-6.4, 5.4), (-2.0, 6.4), (6.8, 6.4), (12.5, 4.8)], 1.7, 0.5, NIGHT)
    # Plates on both sides, cut like the wing of a jet
    for s in (1, -1):
        for outline, x, c in (([(-11.6, 3.6), (-6.0, 4.2), (-1.6, 5.2), (1.4, 5.2), (-1.0, 2.4), (-7.0, 1.2), (-11.6, 1.2)], 1.95, NIGHT_EDGE),
                              ([(3.0, 5.2), (6.6, 5.2), (11.8, 3.8), (11.8, 2.8), (4.6, 2.8)], 1.95, NIGHT_EDGE),
                              ([(3.6, 0.6), (11.8, 0.6), (11.8, -0.2), (6.4, -1.2), (2.4, -1.0)], 1.95, NIGHT_EDGE)):
            q = Part('plate', 3)
            q.plate(outline, 0.3, 0.12, c, 1.35)
            b.faces += [(k, g, f + np.array([s * x, 0, 0])) for k, g, f in q.faces]
    b.box(-1.4, -3.8, -15.6, 1.4, 3.2, -14.4, RUBBER, 0.4)
    for i in range(5):
        y, z = -2.6 - i * 0.75, -4.2 - i * 0.3
        b.decal([(z + 1.1, y), (z - 1.0, y + 0.1), (z - 1.05, y - 0.25), (z + 1.0, y - 0.35)], 1.71, HOLE)
    b.plate([(-0.2, -1.2), (0.35, -1.2), (0.6, -2.2), (1.0, -3.0), (0.6, -3.1), (0.05, -2.4)], 0.26, 0.06, PINK)
    b.plate([(-2.2, -1.4), (-2.7, -3.6), (-2.0, -4.0), (2.2, -3.9), (3.0, -3.2), (3.0, -1.6), (2.5, -1.6), (2.4, -3.0), (1.9, -3.45), (-1.9, -3.5), (-1.7, -1.4)], 0.4, 0.1, STEEL)
    # Handle in front
    b.plate([(8.2, -1.4), (11.6, -1.0), (11.0, -4.8), (10.2, -5.6), (8.6, -5.4), (8.0, -4.4)], 0.95, 0.3, RUBBER)
    # Neck: the light is made in here and leaves through the lens
    b.tube([(12.0, 2.5), (14.2, 2.5), (15.0, 1.9), (17.6, 1.6)], NIGHT_EDGE, y=BORE, n=8, edge=1.3)
    b.hollow(0, 17.6, 1.6, 1.1, 1.4, STEEL, BORE, 8, True)
    # Three arms that hold the glass without touching it
    for k in range(3):
        a = math.pi / 2 + k * math.tau / 3
        c, s = math.cos(a), math.sin(a)
        at = lambda r, z, side=0.0: (c * r - s * side, BORE + s * r, z) if abs(c) < 0.01 else (c * r - s * side, BORE + s * r + c * side, z)
        pts = [(2.0, 13.4, 0.75), (4.6, 18.2, 0.8), (5.1, 23.0, 0.7), (4.4, 28.6, 0.5), (3.0, 31.6, 0.22)]
        rings = []
        for r, z, w in pts:
            rings.append([at(r - w, z, w), at(r + w, z, w * 0.8), at(r + w, z, -w * 0.8), at(r - w, z, -w)][::-1])
        b.ring(rings, [NIGHT, NIGHT_EDGE, NIGHT_EDGE, SHELL], edge=1.15)
    # Pipes for whatever keeps it cold
    for s in (1, -1):
        pts = [(s * 1.8, 5.6, -8.8), (s * 2.5, 6.3, -4.4), (s * 2.5, 6.6, 2.0), (s * 1.9, 5.8, 9.4)]
        for a, c in zip(pts, pts[1:]):
            b.rod(a, c, 0.36, STEEL if s > 0 else 'b06a35', 8)
    b.box(-0.9, 6.2, -1.6, 0.9, 7.0, 6.4, NIGHT_EDGE, 0.3)
    # Sight: a frame without glass
    b.plate([(1.0, 7.0), (2.4, 7.0), (2.0, 10.0), (1.2, 10.0)], 1.9, 0.2, NIGHT)
    return b


def prism_glow():
    b = Part('glow', 22)
    side = lambda pts, x, c: [b.quad(*[(s * x, y, z) for z, y in (pts if s < 0 else pts[::-1])], c, 1, True) for s in (1, -1)]
    # Lines of light along the plates: pink behind, blue in front
    side([(-11.4, 0.75), (-6.9, 0.75), (-6.9, 1.05), (-11.4, 1.05)], 2.0, PINK)
    side([(-6.9, 0.75), (-0.8, 1.95), (-0.8, 2.25), (-6.9, 1.05)], 2.0, PINK)
    side([(-0.8, 1.95), (1.8, 4.9), (1.8, 5.3), (-0.8, 2.25)], 2.0, PINK)
    side([(3.4, 2.1), (11.8, 2.1), (11.8, 2.45), (3.7, 2.45)], 2.0, CYAN)
    side([(3.0, 0.9), (11.8, 0.9), (11.8, 1.2), (2.9, 1.2)], 2.0, CYAN)
    side([(-13.6, -2.8), (-11.3, -2.6), (-11.0, -2.2), (-13.6, -2.3)], 1.72, PINK)
    # Core that one sees between the plates
    for i in range(4):
        z = 4.6 + i * 1.8
        side([(z, 1.35), (z + 1.2, 1.35), (z + 1.2, 1.95), (z, 1.95)], 1.75, CYAN_HOT)
    # The lens
    r = 1.1 / math.cos(math.pi / 8)
    ring = [(math.cos((k + 0.5) * math.tau / 8) * r, BORE + math.sin((k + 0.5) * math.tau / 8) * r, 16.9) for k in range(8)]
    for k in range(0, 8, 2):
        b.quad((0, BORE, 16.9), ring[k], ring[(k + 1) % 8], ring[(k + 2) % 8], PINK_HOT, 1, True)
    # Marks of the sight, and the insides of the arms
    for x in (-1.6, 1.6):
        b.box(x - 0.1, 7.6, 1.02, x + 0.1, 9.4, 1.1, CYAN)
    b.box(-0.12, 9.7, 1.02, 0.12, 9.94, 1.14, PINK)
    for k in range(3):
        a = math.pi / 2 + k * math.tau / 3
        c, s = math.cos(a), math.sin(a)
        for (r0, z0), (r1, z1) in (((3.74, 18.4), (4.34, 23.0)), ((4.34, 23.0), (3.86, 28.4))):
            w = 0.24
            p = [(c * r0 - s * w, BORE + s * r0 + c * w, z0), (c * r0 + s * w, BORE + s * r0 - c * w, z0), (c * r1 + s * w, BORE + s * r1 - c * w, z1), (c * r1 - s * w, BORE + s * r1 + c * w, z1)]
            b.quad(*p, CYAN if k else PINK, 1, True)
            b.quad(*p[::-1], CYAN if k else PINK, 1, True)
    b.faces = [(np.clip(np.array(c), 0, 255), True, f) for c, _, f in b.faces]
    return b


def prism_glass():
    """Two pyramids, one on the other, three-sided. Origin in its middle."""
    b = Part('glass', 23)
    r, h = 2.7, 4.6
    ring = [(math.cos(math.pi / 2 + k * math.tau / 3) * r, math.sin(math.pi / 2 + k * math.tau / 3) * r, 0) for k in range(3)]
    for k, (one, two) in enumerate(((PINK, CYAN), (CYAN, VIOLET), (VIOLET, PINK))):
        a, c = np.array(ring[k]), np.array(ring[(k + 1) % 3])
        for tip, color in ((np.array((0, 0, h)), one), (np.array((0, 0, -h)), two)):
            m = (a + c) / 2
            pts = ((a, m), (m, c)) if tip[2] > 0 else ((m, a), (c, m))
            for i, (u, v) in enumerate(pts):
                b.quad(tip, tip * 0.5 + u * 0.5, (u + v) / 2, tip * 0.5 + v * 0.5, CYAN_HOT if i else color, 1, True)
                b.quad(tip * 0.5 + u * 0.5, u, (u + v) / 2, (u + v) / 2, color, 1, True)
                b.quad(tip * 0.5 + v * 0.5, (u + v) / 2, v, v, color, 1, True)
    return b


def prism_vents():
    """Flaps on the back that open when it gets hot. Origin at their joint, one of them, the game mirrors it."""
    b = Part('vent', 24)
    b.plate([(-4.6, 0.0), (-0.2, 0.0), (-0.6, 1.1), (-4.0, 1.7)], 0.28, 0.1, SHELL)
    b.decal([(-3.6, 0.45), (-1.2, 0.45), (-1.3, 0.75), (-3.5, 0.75)], 0.29, 'ff7a2a')
    return b


def moved(p, by):
    q = Part(p.name, 1)
    q.faces = [(c, g, f + np.array(by)) for c, g, f in p.faces]
    return q


def icon(parts, size=32):
    im = np.asarray(picture(parts, (-90, 0, 45), size, 48, (0, 2.2, 9.6), 12)).astype(float)
    solid = im[..., 3] > 88
    px = np.zeros((size, size, 4), np.uint8)
    px[solid, :3] = np.clip(im[solid, :3] * 1.12, 0, 255)
    px[solid, 3] = 255
    return Image.fromarray(px, 'RGBA')


def write(name, parts, whole, to):
    with open(OUT / f'guns/{name}.bin', 'wb') as f:
        f.write(struct.pack('>i', len(parts)))
        for p in parts:
            f.write(struct.pack('>i', len(p.faces)))
            for c, glow, q in p.faces:
                f.write(struct.pack('>I12f', 0xFF << 24 | int(c[0]) << 16 | int(c[1]) << 8 | int(c[2]), *q.ravel()))
            print(name, p.name, len(p.faces), 'faces')
    icon(whole).save(OUT / f'textures/item/{name}.png')
    if to:
        to.mkdir(parents=True, exist_ok=True)
        views = [picture(whole, v, 700, w, m, 2, '7f93a5') for v, w, m in (((-90, 0), 62, (0, 1.5, 9.6)), ((-140, 25), 50, (0, 1, 9)), ((-35, 20), 50, (0, 1, 9)), ((200, 14), 26, (0, 4, 0)), ((60, 25), 30, (0, 3, 2)))]
        views.append(Image.open(OUT / f'textures/item/{name}.png').resize((700, 700), Image.NEAREST))
        sheet = Image.new('RGB', (2100, 1400), (139, 139, 139))
        for i, v in enumerate(views):
            sheet.paste(v.convert('RGB') if i < 5 else v, (i % 3 * 700, i // 3 * 700), None if i < 5 else v)
        sheet.save(to / f'{name}.jpg')


def main():
    to = Path(sys.argv[1]) if len(sys.argv) > 1 else None
    parts = [railgun_body(), railgun_glow(), railgun_drum(), dish()]
    write('railgun', parts, parts[:3] + [moved(parts[3], (0, 7.2, -5))], to)
    parts = [prism_body(), prism_glow(), prism_glass(), prism_vents()]
    write('prism', parts, parts[:2] + [moved(parts[2], (0, BORE, GLASS)), moved(parts[3], (1.2, 4.6, -7)), moved(parts[3], (-1.2, 4.6, -7))], to)


if __name__ == '__main__':
    main()
