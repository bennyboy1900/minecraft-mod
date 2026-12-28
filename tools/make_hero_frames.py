"""Draws the frame around the screen, the hotbar and the inventory of every superhero, pixel by pixel.

    python3 tools/make_hero_frames.py [spider hulk ...]

frame_<hero>.png, 256x288, one pixel is one pixel of the interface:
    the four corners (96x96) in the first two rows, right of them the edges, 32 long, that repeat between them:
    top (192,0,32,24), bottom (192,24,32,24), left (192,48,24,32), right (216,48,24,32),
    then the pieces that sit on the middle of an edge: top (0,192,128,48), bottom (128,192,128,48), left (0,240,24,48), right (24,240,24,48).
inventory_<hero>.png, 256x256: the window of the inventory (176x166).
sprites/hero/: the hotbar with its selection and the slot of the other hand.
"""
import math
import sys

import numpy as np
from PIL import Image

from make_hero_hud import OUT, SIGNS, FULL_SIGNS, TONES, grow

SPRITES = OUT.parent / "sprites" / "hero"
Q, DARK = 96, (14, 13, 18)
E = {"spider": 9, "iron": 9, "hulk": 8, "flash": 7, "batman": 6, "superman": 7, "ant": 9, "venom": 8}
P = {"spider": 2.5, "iron": 5.5, "hulk": 3.0, "flash": 2.8, "batman": 2.6, "superman": 3.4, "ant": 2.3, "venom": 3.2}


def sheet(w, h):
    return np.zeros((h, w, 4))


def lay(px, mask, color, alpha=255):
    px[mask] = [*color, alpha]


def steps(px, mask, tones, light):
    step = np.clip((light * len(tones)).astype(int), 0, len(tones) - 1)
    for i, tone in enumerate(tones):
        lay(px, mask & (step == i), tone)


def dither(x, y):
    """Four by four, 0 to 1."""
    order = np.array([[0, 8, 2, 10], [12, 4, 14, 6], [3, 11, 1, 9], [15, 7, 13, 5]]) / 16
    return order[y.astype(int) % 4, x.astype(int) % 4]


def sign(px, name, x, y, scale=1):
    """The sign of the hero, middle of the upper edge at x, y."""
    if name == "iron":
        yy, xx = np.mgrid[0:px.shape[0], 0:px.shape[1]].astype(float)
        r, turn = np.hypot(xx - x + 0.5, yy - y - 7.5), (np.arctan2(xx - x + 0.5, y + 7.5 - yy) / (2 * math.pi)) % 1
        for far, tone in ((8, (22, 26, 36)), (7, (70, 196, 236)), (4.4, (30, 96, 132)), (3.6, (190, 246, 255)), (2, (255, 255, 255))):
            lay(px, r < far, tone)
        lay(px, (r < 7) & (r >= 4.4) & (np.abs(((turn * 8) % 1) - 0.5) > 0.36), (22, 26, 36))
        return
    rows = (FULL_SIGNS.get(name) or SIGNS[name]).strip("\n").split("\n")
    for j, row in enumerate(rows):
        whole = row if name in FULL_SIGNS else row + row[::-1]
        for i, c in enumerate(whole):
            if c != ".":
                px[y + j, x - len(whole) // 2 + i] = [*TONES[name][c], 255]


def height(name):
    return 16 if name == "iron" else len((FULL_SIGNS.get(name) or SIGNS[name]).strip("\n").split("\n"))


# ---------------------------------------------------------------- what the frames are made of

def wave(name, t, side):
    """How far the inner edge goes in and out along it, repeats after 32."""
    a = t * 2 * math.pi / 32
    if name == "hulk":
        return 1.6 * np.sin(a + 0.5) + 1.3 * np.sin(3 * a) + 0.8 * np.sin(5 * a + 2)
    if name == "venom" and side == "top":
        drops = np.zeros_like(t)
        for at, wide, deep in ((5, 2.6, 12), (12, 1.8, 5), (19, 3.2, 8), (27, 2.2, 14)):
            drops = np.maximum(drops, deep * np.clip(1 - (np.abs((t - at + 16) % 32 - 16) / wide) ** 2, 0, 1) ** 0.5)
        return drops - 2
    if name == "venom":
        return 1.8 * np.sin(a) + 1.2 * np.sin(2 * a + 1) + (0 if side == "bottom" else 1.0 * np.sin(3 * a))
    if name == "flash":
        return np.abs((t % 16) - 8) * 0.8 - 3.2
    if name == "batman" and side == "bottom":
        house = np.array([3, 3, 3, 3, 3, 9, 9, 9, 9, 9, 9, 1, 1, 1, 1, 6, 6, 6, 6, 6, 6, 6, 12, 12, 12, 12, 0, 0, 5, 5, 5, 5])
        return house[t.astype(int) % 32] - 1.0
    if name == "batman" and side == "top":
        return 5 - 9 * np.sin(np.pi * (t % 32) / 32) ** 0.6
    if name == "batman":
        return 2.5 - 5 * np.sin(np.pi * (t % 32) / 32) ** 0.7
    return np.zeros_like(t)


def paint(name, x, y, d, lit, along, side):
    """Fills everything with d > 0: d is the way to the inner edge, along runs with the edge, lit is the light, 0 to 1."""
    px = np.zeros((*x.shape, 4))
    on, grain = d > 0, dither(x, y)
    # a hard shadow on the world, dithered
    lay(px, (d <= 0) & (d > -2.2) & ((x + y) % 2 == 0), (8, 8, 12), 120)
    if name == "spider":
        steps(px, on, [(104, 10, 20), (152, 18, 28), (196, 28, 36), (226, 52, 50)], np.clip(lit * 0.75 + d / 60 + (grain - 0.5) * 0.12, 0, 0.99))
        lay(px, on & (d < 4), (28, 24, 34))
        lay(px, on & (d < 2), (236, 240, 250))
        lay(px, on & (d < 1), (150, 158, 180))
    elif name == "iron":
        steps(px, on, [(96, 12, 20), (140, 20, 28), (184, 32, 34), (220, 66, 54)], np.clip(lit * 0.9 + (grain - 0.5) * 0.1, 0, 0.99))
        lay(px, on & (along.astype(int) % 32 == 15) & (d > 5), (60, 8, 14))
        lay(px, on & (along.astype(int) % 32 == 16) & (d > 5), (236, 96, 74))
        steps(px, on & (d < 5), [(140, 88, 22), (196, 134, 36), (240, 186, 64), (255, 228, 134)], lit)
        lay(px, on & (d < 2), (24, 40, 54))
        lay(px, on & (d < 1), (110, 230, 255))
    elif name == "hulk":
        bump = np.sin(x * 0.42 + 1.7 * np.sin(y * 0.31)) * np.cos(y * 0.45 + 1.3 * np.sin(x * 0.27))
        if side != "corner":
            t = along * 2 * math.pi / 32
            bump = np.sin(2 * t + d * 0.5) * np.cos(3 * t - d * 0.4)
        tones = [(34, 72, 26), (56, 110, 38), (82, 148, 52), (118, 190, 74)]
        steps(px, on, tones, np.clip(lit * 0.7 + 0.2 * bump + 0.1 + (grain - 0.5) * 0.12, 0, 0.99))
        lay(px, on & (np.abs(bump) < 0.05) & (d > 2.5), (24, 52, 20))
        lay(px, on & (d < 2.2), (24, 52, 20))
        lay(px, on & (d < 1), (158, 224, 96))
    elif name == "flash":
        steps(px, on, [(120, 10, 22), (168, 16, 28), (208, 28, 34), (240, 74, 58)], np.clip(lit * 0.85 + (grain - 0.5) * 0.15, 0, 0.99))
        lay(px, on & (d < 4.6), (96, 8, 18))
        lay(px, on & (d < 3.6), (232, 150, 24))
        lay(px, on & (d < 2.6), (255, 214, 60))
        lay(px, on & (d < 1), (255, 250, 190))
    elif name == "batman":
        steps(px, on, [(16, 17, 24), (24, 26, 36), (34, 37, 50)], np.clip(lit * 0.8 + (grain - 0.5) * 0.2, 0, 0.99))
        lay(px, on & (d < 1), (70, 77, 104))
    elif name == "superman":
        steps(px, on, [(22, 46, 126), (32, 70, 170), (44, 98, 212), (92, 148, 246)], np.clip(lit * 0.9 + (grain - 0.5) * 0.12, 0, 0.99))
        lay(px, on & (d < 4), (190, 128, 24))
        lay(px, on & (d < 3), (255, 212, 70))
        lay(px, on & (d < 1), (255, 240, 170))
    elif name == "ant":
        steps(px, on, [(70, 74, 88), (104, 110, 126), (146, 152, 168), (196, 202, 216)], np.clip(lit * 0.9 + (grain - 0.5) * 0.1, 0, 0.99))
        plate = on & ((along.astype(int) + 5) % 32 < 10) & (d > 4)
        steps(px, plate, [(112, 14, 20), (158, 22, 26), (198, 36, 34), (236, 84, 62)], lit)
        lay(px, on & (((along.astype(int) + 5) % 32 == 0) | ((along.astype(int) + 5) % 32 == 10)) & (d > 4), (30, 28, 36))
        lay(px, on & (along.astype(int) % 16 == 8) & (np.abs(d - 6.5) < 0.6), (255, 200, 170))
        lay(px, on & (d < 4) & (d >= 3), (30, 28, 36))
        lay(px, on & (d < 1), (236, 64, 48))
    elif name == "venom":
        steps(px, on, [(12, 12, 20), (18, 19, 30), (28, 30, 46)], np.clip(lit * 0.7 + (grain - 0.5) * 0.18, 0, 0.99))
        shine = on & (np.abs(d - 3.4) < 0.6) & ((along.astype(int) // 5) % 3 != 0)
        lay(px, shine, (112, 124, 166))
        lay(px, on & (np.abs(d - 4.4) < 0.5) & ((along.astype(int) // 5) % 3 == 1), (214, 224, 250))
        lay(px, on & (d < 1), (52, 56, 84))
    lay(px, on & (d >= 1) & (d < 1.01), DARK)
    return px


def corner(name, bottom):
    """Top left; the lower one is turned over, with its own edge."""
    y, x = np.mgrid[0:Q, 0:Q].astype(float)
    e, p = E[name], P[name]
    a = Q - e
    u, v = np.clip((Q - x - 0.5) / a, 0, None), np.clip((Q - y - 0.5) / a, 0, None)
    far = u ** p + v ** p
    over = v ** p / np.maximum(far, 1e-9)
    side = "bottom" if bottom else "top"
    shift = over * wave(name, x, side) + (1 - over) * wave(name, y, "side")
    d = (far ** (1 / p) - 1) * a + shift
    # the upper left shines, the lower edges lie in the shade
    lit = (0.25 + 0.25 * (1 - over) if bottom else 0.62 + 0.2 * over) + np.clip(d, 0, 40) / 200
    along = np.where(over > 0.5, x, y)
    px = paint(name, x, y, d, lit, along, "corner")
    on = d > 0
    r, turn = np.hypot(x + 6, y + 6), np.arctan2(y + 6, x + 6)
    if name == "spider":
        web = on & (d > 4)
        lay(px, web & (np.abs(((turn / (math.pi / 2) * 7) % 1) - 0.5) > 0.5 - 0.42 * 7 / (r * math.pi / 2)), (44, 8, 18))
        sag = r + 3.2 * np.abs(np.sin(turn * 7 * 2 / 2 * 1.0))
        lay(px, web & ((sag % 11) < 1), (44, 8, 18))
    elif name == "iron":
        for k in (18, 19):
            lay(px, on & (d > 5) & (np.floor(x + y) == k * 1), (60, 8, 14) if k == 18 else (236, 96, 74))
        for cx, cy in ((7, 7), (24, 4), (4, 24)):
            lay(px, on & (np.hypot(x - cx, y - cy) < 2.2), (110, 66, 16))
            lay(px, on & (np.hypot(x - cx + 0.5, y - cy + 0.5) < 1.4), (255, 228, 134))
    elif name == "flash":
        # a bolt out of the corner
        bolt = [(0, 0), (22, 10), (16, 14), (36, 24), (25, 27), (48, 46), (20, 30), (28, 25), (9, 17), (16, 12)]
        m = poly(x, y, bolt)
        lay(px, grow(m) & ~m, (110, 10, 20))
        lay(px, m, (255, 214, 60))
        lay(px, m & (x < y * 1.25), (232, 150, 24))
        lay(px, m & (x > y * 1.75), (255, 250, 190))
    elif name == "batman":
        if bottom:
            yy = Q - 1 - y
            windows = on & (d > 2.5) & (x.astype(int) % 4 == 1) & (y.astype(int) % 5 == 2) & (np.sin(x * 12.9 + y * 78.2) > -0.1)
            lay(px, windows, (255, 212, 84))
        else:
            # bats that fly out of the corner
            for bx, by in ((17, 15), (42, 8), (8, 44)):
                bat(px, bx, by, (250, 202, 64) if bx == 17 else (62, 68, 94))
    elif name == "superman":
        for k in range(3):
            lay(px, on & (d > 5) & (np.abs(x + y - 8 - k * 7) < 1.2), (255, 212, 70) if k != 1 else (214, 34, 40))
        if bottom:
            cape = (x + y * 1.35 < 62 + 3.5 * np.sin(x * 0.55)) & (y < 52)
            fold = np.sin(x * 0.42 + y * 0.12)
            steps(px, cape, [(116, 10, 24), (158, 18, 30), (198, 30, 38), (232, 66, 58)], np.clip(0.5 + 0.46 * fold, 0, 0.99))
            lay(px, grow(cape) & ~cape & (d < 60), (64, 6, 16))
    elif name == "ant":
        for cx, cy in ((11, 11),):
            m = np.hypot(x - cx, y - cy)
            for far_, tone in ((8, (30, 28, 36)), (7, (150, 22, 26)), (5, (232, 60, 46)), (2.4, (255, 176, 140))):
                lay(px, m < far_, tone)
        if not bottom:
            for path in ([(20, 18), (34, 26), (38, 40)], [(18, 20), (26, 34), (40, 38)]):
                pass
    elif name == "venom":
        # veins that crawl out of the corner
        for i, (a0, l) in enumerate(((0.35, 58), (0.78, 74), (1.2, 56))):
            for s in np.linspace(0, 1, 160):
                rr = s * l
                aa = a0 + 0.16 * math.sin(s * 7 + i * 2)
                cx, cy, w = rr * math.cos(aa), rr * math.sin(aa), 3.4 * (1 - s) + 0.7
                m = np.hypot(x - cx, y - cy) < w
                lay(px, m & (px[..., 3] < 255), (18, 19, 30))
                if 0.15 < s < 0.85 and int(s * 160) % 9 < 5:
                    ix, iy = int(cx - w * 0.3), int(cy - w * 0.4)
                    if 0 <= ix < Q and 0 <= iy < Q:
                        px[iy, ix] = [112, 124, 166, 255]
    elif name == "hulk":
        random = np.random.default_rng(5 + bottom)
        for a0 in (0.3, 0.8, 1.25):
            cx, cy, aa = 2.0, 2.0, a0
            for _ in range(46):
                cx, cy, aa = cx + math.cos(aa), cy + math.sin(aa), aa + random.normal(0, 0.24)
                ix, iy = int(cx), int(cy)
                if 0 <= ix < Q - 1 and 0 <= iy < Q - 1 and d[iy, ix] > 1:
                    px[iy, ix] = [20, 44, 16, 255]
                    if d[iy + 1, ix + 1] > 1:
                        px[iy + 1, ix + 1] = [158, 224, 96, 255]
    return px[::-1] if bottom else px


def poly(x, y, points):
    inside = np.zeros(x.shape, bool)
    for (x0, y0), (x1, y1) in zip(points, points[1:] + points[:1]):
        if y0 != y1:
            inside ^= (y + 0.5 >= min(y0, y1)) & (y + 0.5 < max(y0, y1)) & (x + 0.5 < x0 + (y + 0.5 - y0) * (x1 - x0) / (y1 - y0))
    return inside


def bat(px, x, y, color):
    for j, row in enumerate(("..#...#..#...#..", ".##...####...##.", "################", "######.##.######", ".##....##....##.")):
        for i, c in enumerate(row):
            if c == "#" and 0 <= x - 8 + i < px.shape[1] and 0 <= y - 2 + j < px.shape[0]:
                px[y - 2 + j, x - 8 + i] = [*color, 255]


def edge(name, side):
    if side in ("top", "bottom"):
        y, x = np.mgrid[0:24, 0:32].astype(float)
        t, deep = x, y
    else:
        y, x = np.mgrid[0:32, 0:24].astype(float)
        t, deep = y, x
    d = E[name] - deep - 0.5 + wave(name, t, side if side in ("top", "bottom") else "side")
    lit = {"top": 0.82, "bottom": 0.25, "left": 0.62, "right": 0.62}[side] + np.clip(d, 0, 40) / 200
    px = paint(name, x, y, d, np.full_like(d, 1.0) * lit, t, side)
    if name == "batman" and side == "bottom":
        lay(px, (d > 2.5) & (x.astype(int) % 4 == 1) & (y.astype(int) % 5 == 2) & (np.sin(x * 12.9 + y * 78.2) > -0.1), (255, 212, 84))
    if name == "spider":
        lay(px, (d > 4) & (t.astype(int) % 16 == 8), (44, 8, 18))
        lay(px, (d > 4) & (np.abs(deep - 2 - 1.6 * np.abs(np.cos(t * math.pi / 16))) < 0.6), (44, 8, 18))
    return px[::-1] if side == "bottom" else px[:, ::-1] if side == "right" else px


def bordered(px, mask, tones, y, inner=None):
    """A plate: black line, bright upper and dark lower edge."""
    lay(px, grow(mask) & ~mask, DARK)
    lay(px, mask, tones[1])
    up, down = mask.copy(), mask.copy()
    up[1:] &= ~mask[:-1]
    down[:-1] &= ~mask[1:]
    lay(px, up, tones[2])
    lay(px, down, tones[0])
    if inner is not None:
        small = mask & ~grow(~mask)
        small &= ~grow(~small)
        lay(px, small, inner)


def middle(name, side):
    """What sits on the middle of an edge."""
    if side in ("left", "right"):
        y, x = np.mgrid[0:48, 0:24].astype(float)
        px, c = np.zeros((48, 24, 4)), np.abs(y - 23.5)
        if name == "spider":
            bordered(px, (x < 10 - np.maximum(0, c - 9) * 0.8) & (c < 20), [(74, 6, 16), (164, 20, 28), (236, 74, 66)], y)
            lay(px, (c < 1) & (x < 7), (44, 8, 18))
        elif name == "iron":
            bordered(px, (x < 12 - np.maximum(0, c - 10) * 1.0) & (c < 18), [(146, 92, 22), (222, 160, 48), (255, 232, 140)], y, (184, 32, 34))
            lay(px, (c < 6) & (np.abs(x - 6) < 1.6), (22, 26, 36))
            lay(px, (c < 5) & (np.abs(x - 6) < 0.8), (150, 240, 255))
        elif name == "hulk":
            for k in (-11, 0, 11):
                bordered(px, ((x / 12) ** 2 + ((y - 23.5 - k) / 6) ** 2 < 1), [(46, 92, 30), (88, 154, 54), (150, 214, 92)], y)
        elif name == "flash":
            # the wing on the ear
            for k in range(4):
                m = poly(x, y, [(0, 8 + k * 7), (20 - k * 4, 4 + k * 7), (12 - k * 2, 15 + k * 7), (0, 17 + k * 7)])
                bordered(px, m, [(200, 118, 16), (255, 206, 48), (255, 250, 180)], y)
        elif name == "batman":
            # the blades of the gauntlet
            for k in range(3):
                m = poly(x, y, [(0, 4 + k * 13), (17, 2 + k * 13), (7, 12 + k * 13), (0, 15 + k * 13)])
                bordered(px, m, [(20, 21, 30), (44, 48, 66), (96, 104, 136)], y)
        elif name == "superman":
            m = np.abs(y - 23.5) / 14 + x / 11 < 1
            bordered(px, m, [(156, 14, 24), (212, 34, 40), (255, 128, 104)], y, (255, 212, 70))
        elif name == "ant":
            bordered(px, (x < 11) & (c < 15 - np.maximum(0, x - 6)), [(84, 88, 100), (150, 156, 172), (222, 226, 238)], y, (40, 36, 44))
            for k in (-8, 0, 8):
                lay(px, (np.abs(y - 23.5 - k) < 2) & (np.abs(x - 5) < 2.6), (236, 64, 48))
        elif name == "venom":
            for k in range(5):
                m = (np.abs(y - 6 - k * 9) < 4.2 * (1 - x / (11 + 4 * (k % 2 == 0)))) & (x < 16)
                bordered(px, m, [(176, 186, 214), (226, 232, 248), (255, 255, 255)], y)
        return px[:, ::-1] if side == "right" else px
    y, x = np.mgrid[0:48, 0:128].astype(float)
    px, c = np.zeros((48, 128, 4)), np.abs(x - 63.5)
    top = side == "top"
    if name == "spider":
        # the nose between the two eyes
        deep = np.maximum(0, (26 if top else 12) * (1 - (c / 46) ** 0.75))
        d = E[name] + deep - y - 0.5
        px = paint(name, x, y, np.where(c < 46, d, -9), np.full_like(x, 0.8 if top else 0.3), x, side)
        web = (d > 4) & (c < 46)
        lay(px, web & ((c.astype(int) % 11) == 0), (44, 8, 18))
        lay(px, web & (((y + 0.12 * c) % 8) < 1), (44, 8, 18))
    elif name == "iron":
        m = (y < (15 if top else 9)) & (c < 46 - y * 1.3)
        bordered(px, m, [(146, 92, 22), (222, 160, 48), (255, 232, 140)], y)
        m = (y < (11 if top else 6)) & (c < 36 - y * 1.3)
        bordered(px, m, [(96, 12, 20), (170, 28, 32), (232, 88, 66)], y)
        if top:
            sign(px, name, 64, 2)
        else:
            lay(px, (np.abs(y - 3) < 1.1) & (c < 18) & (c.astype(int) % 6 < 4), (110, 230, 255))
    elif name == "hulk":
        if top:
            for k in range(-2, 3):
                m = ((x - 63.5 - k * 15) / 9.5) ** 2 + (y / (17 - abs(k) * 2.5)) ** 2 < 1
                bordered(px, m, [(46, 92, 30), (88, 154, 54), (150, 214, 92)], y)
                lay(px, m & (np.abs(y - 6) < 0.6) & (np.abs(x - 63.5 - k * 15) < 5), (34, 72, 26))
        else:
            # torn trousers
            m = (c < 60) & (y < 7 + 4 * np.abs(((x / 9) % 1) - 0.5) * 2 + 2 * np.sin(x * 0.3) - c / 14)
            bordered(px, m, [(58, 32, 96), (92, 54, 140), (130, 88, 190)], y)
            lay(px, m & (x.astype(int) % 9 == 4) & (y > 1), (58, 32, 96))
    elif name == "flash":
        if top:
            for s in (-1, 1):
                for k in range(3):
                    a = [(s * 12, 1 + k * 5), (s * (52 - k * 10), 0 + k * 5), (s * (36 - k * 8), 6 + k * 5), (s * 12, 7 + k * 5)]
                    bordered(px, poly(x - 63.5, y, a), [(200, 118, 16), (255, 206, 48), (255, 250, 180)], y)
            r = np.hypot(x - 63.5, y - 9.5)
            for far, tone in ((13.4, DARK), (12.4, (244, 178, 38)), (10.6, (188, 20, 28)), (9.6, (255, 255, 255))):
                lay(px, r < far, tone)
            sign(px, name, 64, 3)
        else:
            m = (y < 4 + (c.astype(int) % 12 < 6) * 3) & (c < 54)
            bordered(px, m, [(200, 118, 16), (255, 206, 48), (255, 250, 180)], y)
    elif name == "batman":
        if top:
            m = (y < 16 - np.abs(np.sin((c - 4) * math.pi / 22)) * 9 * (c > 4)) & (c < 50 - y)
            bordered(px, m, [(16, 17, 24), (30, 33, 46), (74, 81, 108)], y)
            oval = ((x - 63.5) / 15) ** 2 + ((y - 9.5) / 9.4) ** 2
            for far, tone in ((1.2, DARK), (1, (166, 112, 16)), (0.84, (245, 194, 50))):
                lay(px, oval < far, tone)
            sign(px, name, 64, 2)
        else:
            # the lamp on the highest roof
            m = ((c < 14) & (y < 13)) | ((c < 8) & (y < 18))
            bordered(px, m, [(12, 13, 18), (22, 24, 34), (62, 68, 94)], y)
            lay(px, m & (x.astype(int) % 4 == 1) & (y.astype(int) % 5 == 3), (255, 212, 84))
    elif name == "superman":
        if top:
            for s in (-1, 1):
                m = poly(x - 63.5, y, [(s * 10, 0), (s * 58, 0), (s * 48, 7), (s * 10, 14)])
                bordered(px, m, [(156, 14, 24), (206, 32, 38), (255, 110, 90)], y)
            sign(px, name, 64, 1)
            solid = px[..., 3] > 0
            lay(px, grow(solid) & ~solid, DARK)
        else:
            m = (c < 40) & (y < 8 - c / 8)
            bordered(px, m, [(190, 128, 24), (255, 212, 70), (255, 240, 170)], y)
            lay(px, (c < 26) & (np.abs(y - 3) < 1.2), (212, 34, 40))
    elif name == "ant":
        if top:
            m = (y < 17 - c / 6) & (c < 50 - y)
            bordered(px, m, [(84, 88, 100), (150, 156, 172), (222, 226, 238)], y)
            r = np.hypot(x - 63.5, (y - 9.5) * 1.1)
            for far, tone in ((14, DARK), (13, (198, 36, 34)), (10.8, (40, 30, 34))):
                lay(px, (r < far), tone)
            sign(px, name, 64, 1)
        else:
            # they walk along the edge
            for k in range(-3, 4):
                at = 63 + k * 17
                for i, j in ((0, 1), (1, 1), (1, 2), (0, 2), (3, 1), (4, 1), (3, 2), (6, 1), (7, 1), (7, 2), (6, 2), (8, 3), (0, 0), (3, 0), (6, 0), (2, 1), (5, 1)):
                    px[E[name] + j, at - 4 + i] = [24, 16, 20, 255] if (i, j) not in ((7, 2), (1, 2)) else [214, 50, 40, 255]
    elif name == "venom":
        if top:
            for s in (-1, 1):
                m = poly(x - 63.5, y, [(s * 6, 20), (s * 14, 8), (s * 46, 1), (s * 36, 12), (s * 22, 20)])
                bordered(px, m, [(176, 186, 214), (232, 238, 252), (255, 255, 255)], y)
            back = px.copy()
            m = (c < 54) & (y < 24 - (c / 54) ** 2 * 14)
            under = np.zeros_like(px)
            bordered(under, m, [(12, 12, 20), (20, 21, 32), (52, 56, 84)], y)
            keep = back[..., 3] > 0
            px = np.where(keep[..., None], back, under)
        else:
            m = (c < 44) & (y < 12 - (c / 44) ** 2 * 7)
            bordered(px, m, [(12, 12, 20), (60, 10, 26), (52, 56, 84)], y)
            for k in range(-5, 6):
                tooth = (np.abs(x - 63.5 - k * 7.5) < 3.2 * (1 - (y - 1) / 9)) & (y >= 0) & (y < 9 - abs(k) * 0.6)
                bordered(px, tooth, [(176, 186, 214), (232, 238, 252), (255, 255, 255)], y)
    return px if top else px[::-1]


def frame(name):
    out = sheet(256, 288)
    for k, bottom in enumerate((False, True)):
        c = corner(name, bottom)
        out[k * 96:k * 96 + 96, 0:96] = c
        out[k * 96:k * 96 + 96, 96:192] = c[:, ::-1]
    out[0:24, 192:224] = edge(name, "top")
    out[24:48, 192:224] = edge(name, "bottom")
    out[48:80, 192:216] = edge(name, "left")
    out[48:80, 216:240] = edge(name, "right")
    out[192:240, 0:128] = middle(name, "top")
    out[192:240, 128:256] = middle(name, "bottom")
    out[240:288, 0:24] = middle(name, "left")
    out[240:288, 24:48] = middle(name, "right")
    return out


# ---------------------------------------------------------------- hotbar and inventory

# line, body dark to light, trim dark to light, slot, plate for the writing
LOOK = {
    "spider": ([(112, 12, 22), (158, 20, 30), (192, 30, 38), (226, 60, 56)], [(92, 84, 104), (206, 210, 226)], (34, 20, 28), (232, 214, 218)),
    "iron": ([(104, 14, 22), (148, 22, 30), (186, 34, 36), (226, 76, 60)], [(166, 108, 28), (244, 192, 72)], (34, 30, 38), (248, 220, 150)),
    "hulk": ([(40, 82, 28), (62, 118, 40), (86, 150, 54), (130, 198, 82)], [(70, 40, 112), (118, 78, 176)], (26, 38, 24), (196, 226, 164)),
    "flash": ([(126, 12, 24), (172, 18, 30), (208, 30, 36), (244, 84, 64)], [(216, 138, 22), (255, 216, 64)], (52, 18, 24), (255, 240, 200)),
    "batman": ([(20, 22, 30), (32, 35, 48), (46, 50, 68), (80, 88, 116)], [(166, 118, 22), (246, 200, 62)], (14, 15, 21), (188, 192, 208)),
    "superman": ([(22, 46, 126), (34, 74, 176), (48, 102, 214), (108, 162, 250)], [(200, 138, 28), (255, 216, 76)], (18, 28, 64), (214, 226, 252)),
    "ant": ([(74, 78, 92), (108, 114, 130), (146, 152, 168), (204, 210, 222)], [(150, 22, 26), (228, 58, 46)], (40, 36, 44), (226, 228, 236)),
    "venom": ([(12, 12, 20), (20, 21, 33), (30, 32, 48), (72, 78, 112)], [(150, 160, 190), (240, 244, 255)], (8, 8, 14), (196, 202, 220)),
}


def body(name, w, h):
    """The stuff everything is made of."""
    y, x = np.mgrid[0:h, 0:w].astype(float)
    tones = LOOK[name][0]
    grain = dither(x, y)
    light = 0.62 - 0.3 * y / max(h - 1, 1)
    px = np.zeros((h, w, 4))
    if name == "hulk":
        light = light + 0.2 * np.sin(x * 0.33 + 1.6 * np.sin(y * 0.27)) * np.cos(y * 0.37 + np.sin(x * 0.21))
    elif name == "flash":
        light = light + 0.16 * (((x + y * 1.5) // 9) % 2 - 0.5)
    elif name == "superman":
        light = light + 0.1 * np.sin(x * 0.22 + y * 0.05)
    steps(px, x >= 0, tones[:3], np.clip(light + (grain - 0.5) * 0.22, 0, 0.99))
    if name == "spider":
        cx, cy = w / 2, h * 0.36
        r, turn = np.hypot(x - cx, (y - cy) * 1.0), (np.arctan2(x - cx, y - cy) / (2 * math.pi)) % 1
        lay(px, np.abs(((turn * 18) % 1) - 0.5) > 0.5 - 0.45 * 18 / np.maximum(r * 2 * math.pi, 1), tones[0])
        lay(px, ((r + 2.6 * np.abs(np.sin(turn * 18 * math.pi))) % 13) < 1, tones[0])
    elif name == "iron":
        lay(px, (np.abs(x - w / 2 + 0.5) == np.floor(w * 0.34)) | (y == h // 2), tones[0])
        lay(px, (y == h // 2 + 1), tones[3])
    elif name == "ant":
        lay(px, ((x + (y // 6 % 2) * 6) % 12 == 0) | (y % 6 == 0), tones[0])
    elif name == "venom":
        vein = np.abs(np.sin(x * 0.09 + 2.2 * np.sin(y * 0.06)) * 6 - 5 * np.sin(y * 0.11 + x * 0.03))
        lay(px, vein < 0.45, tones[3])
    elif name == "batman":
        lay(px, ((x + y) % 8 == 0) & (grain > 0.4), tones[0])
    return px


def well(px, x, y, name, w=18, h=18):
    """A slot: sunk in, dark above, bright below."""
    tones, trim, slot, _ = LOOK[name]
    px[y:y + h, x:x + w] = [*DARK, 255]
    px[y + h - 1, x:x + w] = px[y:y + h, x + w - 1] = [*trim[1], 255]
    px[y + h - 1, x] = px[y, x + w - 1] = [*trim[0], 255]
    px[y + 1:y + h - 1, x + 1:x + w - 1] = [*slot, 255]
    px[y + 1, x + 1:x + w - 1] = [*(np.array(slot) * 0.7), 255]


def inventory(name):
    out = sheet(256, 256)
    tones, trim, slot, plate = LOOK[name]
    px = body(name, 176, 166)
    # black line, trim, bevel
    for i, color in enumerate((DARK, trim[1], trim[0], DARK)):
        px[i, i:176 - i] = px[165 - i, i:176 - i] = [*color, 255]
        px[i:166 - i, i] = px[i:166 - i, 175 - i] = [*color, 255]
    px[164, 1:175] = px[1:165, 174] = [*trim[0], 255]
    px[4, 4:172] = px[4:162, 4] = [*tones[3], 255]
    # corners cut off, a rivet in each
    for cx in (0, 1):
        for cy in (0, 1):
            fx, fy = (lambda i: 175 - i if cx else i), (lambda j: 165 - j if cy else j)
            for i, j in ((0, 0), (1, 0), (0, 1)):
                px[fy(j), fx(i)] = 0
            px[fy(1), fx(1)] = [*DARK, 255]
            for i in range(2, 6):
                for j in range(2, 6):
                    px[fy(j), fx(i)] = [*(trim[1] if i + j < 8 else trim[0]), 255]
            px[fy(3), fx(3)] = [255, 255, 255, 255]
    for k in range(4):
        well(px, 7, 7 + k * 18, name)
    well(px, 76, 61, name)
    well(px, 25, 7, name, 51, 72)
    px[8:78, 26:75] = [*(np.array(slot) * 0.75), 255]
    # his sign on the wall behind him
    wall = sheet(51, 72)
    sign(wall, name, 25, 36 - height(name) // 2)
    tint = wall[..., 3] > 0
    part = px[7:79, 25:76]
    part[tint] = [*(np.array(slot) * 0.6 + np.array(tones[2]) * 0.4), 255]
    for i in range(2):
        for j in range(2):
            well(px, 97 + i * 18, 17 + j * 18, name)
    well(px, 153, 27, name)
    arrow = ["........#.......", "........##......", "........###.....", "############....", "#############...", "##############..", "#############...", "############....", "........###.....", "........##......", "........#......."]
    for j, row in enumerate(arrow):
        for i, c in enumerate(row):
            if c == "#":
                px[31 + j, 136 + i] = [*DARK, 255]
                px[30 + j, 135 + i] = [*trim[1], 255]
    # a plate for the writing
    px[4:16, 94:159] = [*DARK, 255]
    px[5:15, 95:158] = [*plate, 255]
    px[5, 95:158] = [*np.minimum(255, np.array(plate) * 1.1), 255]
    px[14, 95:158] = [*(np.array(plate) * 0.8), 255]
    for j in range(3):
        for i in range(9):
            well(px, 7 + i * 18, 83 + j * 18, name)
    for i in range(9):
        well(px, 7 + i * 18, 141, name)
    # and between the two halves a bar in his colours
    px[79:82, 7:169] = [*DARK, 255]
    px[80, 8:168] = [*trim[1], 255]
    out[0:166, 0:176] = px
    return out


def hotbar(name):
    tones, trim, slot, _ = LOOK[name]
    px = body(name, 182, 22)
    px[0] = px[21] = [*DARK, 255]
    px[:, 0] = px[:, 181] = [*DARK, 255]
    px[1, 1:181] = [*tones[3], 255]
    px[20, 1:181] = [*tones[0], 255]
    for i in range(9):
        x = 2 + i * 20
        px[2:20, x:x + 18] = [*DARK, 255]
        px[3:19, x + 1:x + 17] = [*slot, 215]
        px[19, x:x + 18] = [*trim[0], 255]
        px[3, x + 1:x + 17] = [*(np.array(slot) * 0.7), 225]
        if i:
            # between two slots something shines
            px[10:12, x - 2:x] = [*trim[1], 255]
    for x in (0, 1, 180, 181):
        px[8:14, x] = [*trim[1], 255]
    for x, y in ((0, 0), (181, 0), (0, 21), (181, 21)):
        px[y, x] = 0
    chosen = sheet(24, 23)
    chosen[0:23, 0:24] = [*DARK, 255]
    chosen[1:23, 1:23] = [*trim[1], 255]
    chosen[2:22, 2:22] = [*(np.array(trim[1]) * 0.55 + 255 * 0.45), 255]
    chosen[21, 2:22] = chosen[2:22, 21] = [*trim[0], 255]
    chosen[3:21, 3:21] = [*DARK, 255]
    chosen[4:20, 4:20] = 0
    for x in (0, 23):
        chosen[0, x] = 0
    # the corners grip the slot
    for x in (1, 20):
        for y in (1, 19):
            chosen[y:y + 3, x:x + 3] = [255, 255, 255, 255]
            chosen[y + 1, x + 1] = [*trim[0], 255]
    hand = sheet(29, 24)
    hand[1:23, 0:22] = px[0:22, 0:22]
    hand[1:23, 20:22] = [*DARK, 255]
    hand[9:15, 20] = [*trim[1], 255]
    hand[1, 21] = hand[22, 21] = 0
    return {"hotbar": px, "selection": chosen, "left": hand, "right": hand[:, ::-1]}


def save(px, path):
    path.parent.mkdir(parents=True, exist_ok=True)
    Image.fromarray(np.clip(px, 0, 255).astype(np.uint8), "RGBA").save(path)


if __name__ == "__main__":
    for hero in sys.argv[1:] or list(E):
        save(frame(hero), OUT / f"frame_{hero}.png")
        save(inventory(hero), OUT / f"inventory_{hero}.png")
        for part, picture in hotbar(hero).items():
            save(picture, SPRITES / f"{hero}_{part}.png")
