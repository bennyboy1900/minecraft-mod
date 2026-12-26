"""Draws the round gauge of the ulti and the slots of the powers, for every superhero in the own style.

    python3 tools/make_hero_hud.py [spider hulk ...]

One sheet per hero, 512x576: in the first row the ring (64x64), the light around it when it is full (64x64) and a slot (22x22).
Below are 64 pictures of the filling, 8 in a row, from empty to full.
"""
import math
import pathlib
import sys

import numpy as np
from PIL import Image

OUT = pathlib.Path(__file__).resolve().parent.parent / "src/main/resources/assets/lockout/textures/gui/hero"
S, C = 64, 31.5
YY, XX = np.mgrid[0:S, 0:S].astype(float)
DX, DY = XX - C, YY - C
R = np.hypot(DX, DY)
# 0 at the top, clockwise up to 1
TURN = (np.arctan2(DX, -DY) / (2 * math.pi)) % 1
INNER, LOW, HIGH, RIM, EDGE = 14.6, 15.6, 21.2, 22.2, 26.6

# half of each sign, the last column is the middle
SIGNS = {
    "spider": """
..k......
..k...k..
...k..k..
...k...kk
.k..k.kkk
..k..kkkk
...kkkkkk
.....kkkk
..kkkkkkk
.k...kkkk
.k..k.kkk
k..k..kkk
k..k...kk
...k...kk
....k...k
""",
    "hulk": """
.........
....GGGG.
...GggGgg
..GggdGgg
..GggdGgg
..GggdGgg
..GgddGgd
..gddddgd
.GGggdddd
GGggggggg
Ggggggggg
.gggggggg
..ggggggg
...dgggdd
...dddddd
....ppppp
....PpPpP
""",
    "batman": """
.........
.........
........k
.......kk
..k....kk
.kk....kk
kkk...kkk
kkkkkkkkk
kkkkkkkkk
kkkkkkkkk
kkkk.kkkk
.kk...kkk
..k....kk
........k
.........
""",
    "ant": """
...a.....
....a....
....a....
..dssssss
.dsRsssSs
.dssssssS
.skkkksss
skrrrrkks
skroorrkk
skrrrrrkk
.skkrrkkk
.sskkkkkk
..dsskkks
..dssskss
...dsskss
....ddkdd
......ddd
""",
    "venom": """
.........
.w.......
.ww......
.www.....
.wwww....
.wwwww...
..wwwww..
..wwwwww.
...wwwww.
....www..
.........
twtwtwtwt
.rrrrrrrr
.rrRRRRRR
wrrwrRRRr
.w.w.wRRr
.......rR
""",
}
FULL_SIGNS = {
    "flash": """
...........
.......YYY.
......YYy..
.....YYy...
....YYy....
...YYYYYY..
..yYYYYy...
.....YYy...
....YYy....
...YYy.....
...Yy......
..Yy.......
..y........
""",
    "superman": """
..yyyyyyyyyyyyy..
.yrrrrrrrrrrrrry.
yrrryyyyyyyyyrrry
yrryyyrrrrryyyrry
yrryyrrrrrrrrrrry
.yrryyyyyyyyrrry.
.yrrryyyyyyyyrry.
..yrrrrrrrryyry..
..yryyrrrryyrry..
...yryyyyyyrry...
....yrrrrrrry....
.....yrrrrry.....
......yrrry......
.......yry.......
........y........
""",
}
TONES = {
    "spider": {"k": (16, 12, 18)},
    "hulk": {"G": (150, 214, 92), "g": (98, 170, 58), "d": (52, 104, 34), "p": (92, 54, 140), "P": (62, 34, 100)},
    "batman": {"k": (18, 19, 26)},
    "ant": {"a": (210, 60, 50), "d": (92, 96, 108), "s": (156, 162, 176), "S": (212, 218, 230), "R": (210, 40, 36), "k": (18, 16, 22), "r": (226, 50, 34), "o": (255, 160, 70)},
    "venom": {"w": (240, 245, 255), "t": (120, 24, 40), "r": (176, 26, 52), "R": (232, 66, 92)},
    "flash": {"Y": (255, 214, 60), "y": (222, 146, 24)},
    "superman": {"y": (255, 208, 56), "r": (206, 28, 34)},
}


class Art:
    def __init__(self, w=S, h=S):
        self.px = np.zeros((h, w, 4))

    def lay(self, mask, color):
        self.px[mask] = [*color, 255]

    def shaded(self, mask, tones, light):
        """Flat steps of light, as if drawn by hand."""
        step = np.clip((light * len(tones)).astype(int), 0, len(tones) - 1)
        for i, tone in enumerate(tones):
            self.lay(mask & (step == i), tone)

    def dot(self, x, y, color):
        if 0 <= x < self.px.shape[1] and 0 <= y < self.px.shape[0]:
            self.px[int(y), int(x)] = [*color, 255]

    def both(self, x, y, color):
        self.dot(x, y, color)
        self.dot(S - 1 - x, y, color)

    def poly(self, points, color, mirror=True):
        """Filled, by the middle of each pixel."""
        inside = np.zeros((S, S), bool)
        n = len(points)
        for i in range(n):
            (x0, y0), (x1, y1) = points[i], points[(i + 1) % n]
            if y0 == y1:
                continue
            cross = (YY + 0.5 >= min(y0, y1)) & (YY + 0.5 < max(y0, y1)) & (XX + 0.5 < x0 + (YY + 0.5 - y0) * (x1 - x0) / (y1 - y0))
            inside ^= cross
        if mirror:
            inside |= inside[:, ::-1]
        self.lay(inside, color)
        return inside

    def outline(self, color):
        solid = self.px[..., 3] > 0
        self.lay(grow(solid) & ~solid, color)


def grow(mask, corners=False):
    out = mask.copy()
    out[1:] |= mask[:-1]
    out[:-1] |= mask[1:]
    out[:, 1:] |= mask[:, :-1]
    out[:, :-1] |= mask[:, 1:]
    return out | grow(out) if corners else out


def light():
    """From the top left, 0 to 1."""
    return np.clip(0.5 - (DX + 1.5 * DY) / (2 * np.maximum(R, 1)) * 0.55, 0, 0.999)


def line(points):
    """All pixels on a path."""
    for (x0, y0), (x1, y1) in zip(points, points[1:]):
        n = int(max(abs(x1 - x0), abs(y1 - y0), 1))
        for i in range(n + 1):
            yield round(x0 + (x1 - x0) * i / n), round(y0 + (y1 - y0) * i / n)


def sign(art, name, top):
    if name in FULL_SIGNS:
        rows = FULL_SIGNS[name].strip("\n").split("\n")
        for j, row in enumerate(rows):
            for i, c in enumerate(row):
                if c != ".":
                    art.dot(32 - (len(row) + 1) // 2 + i, top + j, TONES[name][c])
        return
    for j, row in enumerate(SIGNS[name].strip("\n").split("\n")):
        for i, c in enumerate(row):
            if c != ".":
                art.both(32 - len(row) + i, top + j, TONES[name][c])


FRAME, DISC = (R > RIM) & (R <= EDGE), R <= INNER
SEGMENT = lambda n, wide, shift=0.0: np.abs(((TURN * n + shift) % 1) - 0.5) * 2 > 1 - wide


def ring(name):
    a = Art()
    lit = light()
    dark = (14, 13, 18)
    if name == "spider":
        # legs that hold on to the ring
        for path in ([(18, 12), (11, 4), (3, 7)], [(12, 21), (4, 17), (1, 23)], [(12, 42), (4, 46), (1, 40)], [(18, 51), (11, 59), (3, 56)]):
            for x, y in line(path):
                for px, py in ((x, y), (x + 1, y)):
                    a.both(px, py, (34, 28, 40))
            a.both(*path[1], (92, 80, 104))
        a.shaded(FRAME, [(112, 12, 22), (164, 20, 28), (206, 32, 38), (240, 74, 66)], lit)
        a.lay(FRAME & SEGMENT(16, 0.17), (74, 6, 16))
        a.lay(FRAME & (np.abs(R - 24.4 + 0.9 * np.cos(TURN * 32 * math.pi)) < 0.5), (74, 6, 16))
        a.lay(DISC, (188, 26, 34))
        a.lay(DISC & (R > 12.4), (140, 14, 24))
        a.lay(DISC & (R < 9) & (DY < -2) & (DX < 2), (216, 44, 46))
        sign(a, name, 24)
    elif name == "iron":
        a.shaded(FRAME, [(112, 14, 20), (158, 22, 28), (196, 34, 34), (232, 88, 66)], lit)
        a.lay((R > RIM) & (R < 23.4), (120, 76, 18))
        gold = (R > RIM) & (R <= EDGE + 1.6) & SEGMENT(4, 0.3)
        a.shaded(gold, [(146, 92, 22), (200, 136, 36), (240, 184, 62), (255, 226, 128)], lit)
        a.lay(gold & (np.abs(R - 25.2) < 0.6) & SEGMENT(4, 0.16), (110, 66, 16))
        for x, y in ((14, 14), (14, 49)):
            a.both(x, y, (255, 226, 128))
            a.both(x - 1, y, (110, 66, 16))
        a.shaded(DISC, [(34, 40, 52), (52, 60, 76), (78, 90, 110)], lit)
        # coils around the reactor
        coil = (R > 10.2) & (R < 13.6)
        a.lay(coil, (22, 26, 36))
        a.lay(coil & SEGMENT(10, 0.62), (70, 196, 236))
        a.lay((R > 11.2) & (R < 12.6) & SEGMENT(10, 0.5), (190, 246, 255))
        a.lay(R < 8.8, (30, 96, 132))
        a.lay(R < 7.6, (96, 214, 246))
        a.lay(R < 5.4, (190, 246, 255))
        a.lay(R < 3, (255, 255, 255))
    elif name == "hulk":
        rough = R + 1.1 * np.sin(TURN * 2 * math.pi * 9) + 0.8 * np.sin(TURN * 2 * math.pi * 17 + 1)
        rock = (R > RIM) & (rough <= EDGE + 1.6)
        a.shaded(rock, [(40, 82, 28), (62, 118, 40), (88, 154, 54), (130, 198, 82)], np.clip(lit + 0.12 * np.sin(TURN * 2 * math.pi * 13), 0, 0.999))
        # torn violet cloth below
        cloth = (R > RIM) & (DY > 13 + 1.6 * np.sin(DX * 1.9)) & (R < 29.5 + 1.6 * np.sin(DX * 2.6))
        a.shaded(cloth, [(58, 32, 96), (82, 48, 130), (110, 70, 166)], np.clip(lit * 1.5 + 0.18 * np.sin(DX * 1.3), 0, 0.999))
        random = np.random.default_rng(8)
        for t in (0.07, 0.2, 0.31, 0.7, 0.83, 0.93):
            r, t0 = 22.5, t
            while r < 27.5:
                a.dot(round(C + math.sin(t0 * 2 * math.pi) * r), round(C - math.cos(t0 * 2 * math.pi) * r), (22, 48, 18))
                r += 0.8
                t0 += random.normal(0, 0.006)
        a.lay(DISC, (30, 44, 26))
        a.lay(DISC & (R > 12.6), (20, 30, 18))
        sign(a, name, 23)
    elif name == "flash":
        # bolts that shoot out at both sides
        for up in (1, -1):
            points = [(10, C - up * 14), (0.5, C - up * 25), (6, C - up * 14), (1, C - up * 13), (9, C - up * 2)]
            a.poly(points, (255, 208, 54))
        a.poly([(8, 21), (0.5, 33), (5, 33), (1, 44), (11, 32), (7, 32), (12, 22)], (255, 232, 120))
        a.shaded(FRAME, [(126, 10, 20), (172, 16, 26), (212, 26, 32), (244, 82, 62)], lit)
        a.lay((R > 25.2) & (R <= EDGE), (244, 178, 38))
        a.lay((R > 25.2) & (R <= EDGE) & (lit > 0.62), (255, 232, 128))
        a.shaded(DISC, [(204, 212, 226), (232, 238, 246), (255, 255, 255)], lit)
        a.lay(DISC & (R > 13), (188, 20, 28))
        sign(a, name, 25)
    elif name == "batman":
        # ears and wings
        a.poly([(12, 16), (13, 0.5), (22, 9)], (34, 37, 50))
        a.poly([(14, 14), (14, 4), (17, 9)], (58, 63, 84))
        a.poly([(9, 24), (0.5, 21), (3, 29), (0.5, 33), (3.5, 38), (1.5, 45), (8, 43), (13, 50)], (34, 37, 50))
        a.shaded(FRAME, [(24, 26, 36), (36, 39, 52), (52, 57, 76), (86, 94, 122)], lit)
        a.lay((R > RIM) & (R < 23.3), (196, 150, 34))
        a.lay((R > RIM) & (R < 23.3) & (lit > 0.6), (250, 212, 88))
        for t in np.arange(8) / 8 + 1 / 16:
            a.dot(round(C + math.sin(t * 2 * math.pi) * 25), round(C - math.cos(t * 2 * math.pi) * 25), (140, 150, 184))
        a.lay(DISC, (28, 30, 40))
        a.lay((DX / 14) ** 2 + (DY / 9.4) ** 2 < 1, (150, 104, 20))
        a.lay((DX / 13.2) ** 2 + (DY / 8.6) ** 2 < 1, (240, 188, 44))
        a.lay(((DX / 13.2) ** 2 + (DY / 8.6) ** 2 < 1) & (DY < -5), (255, 220, 104))
        sign(a, name, 24)
    elif name == "superman":
        # the cape blows out from under it
        cape = a.poly([(12, 40), (3, 56), (6, 60), (12, 57), (17, 62), (23, 58), (28, 62.5), (32, 59), (32, 45)], (186, 24, 32))
        a.lay(cape & (np.sin(np.abs(DX) * 0.95) > 0.55), (134, 14, 24))
        a.lay(cape & (np.sin(np.abs(DX) * 0.95) < -0.8), (222, 52, 50))
        a.shaded(FRAME, [(22, 48, 128), (32, 74, 176), (46, 102, 216), (110, 164, 250)], lit)
        a.lay((R > 25.4) & (R <= EDGE), (232, 170, 36))
        a.lay((R > 25.4) & (R <= EDGE) & (lit > 0.6), (255, 226, 118))
        a.lay((R > RIM) & (R < 23.2), (232, 170, 36))
        stars = SEGMENT(8, 0.09, 0.5) & (R > 23) & (R < 25.6)
        a.lay(stars, (255, 226, 118))
        a.shaded(DISC, [(24, 54, 142), (34, 78, 184), (52, 108, 222)], lit)
        sign(a, name, 25)
    elif name == "ant":
        # feelers above, jaws below
        for path in ([(24, 8), (19, 2), (13, 2)],):
            for x, y in line(path):
                a.both(x, y, (150, 156, 170))
                a.both(x, y + 1, (84, 88, 100))
        for x, y in ((11, 1), (12, 1), (11, 2), (12, 2), (11, 3), (12, 3)):
            a.both(x, y, (236, 64, 48))
        a.both(11, 1, (255, 170, 130))
        a.poly([(17, 53), (13, 60), (19, 63), (27, 62.5), (21, 60), (22, 55)], (96, 100, 114))
        a.shaded(FRAME, [(76, 80, 92), (112, 118, 132), (156, 162, 176), (214, 220, 232)], lit)
        a.shaded(FRAME & SEGMENT(6, 0.42), [(112, 14, 18), (160, 22, 24), (200, 36, 32), (238, 88, 64)], lit)
        a.lay(FRAME & SEGMENT(6, 0.5) & ~SEGMENT(6, 0.42), (26, 24, 30))
        for t in np.arange(6) / 6:
            a.dot(round(C + math.sin(t * 2 * math.pi) * 24.4), round(C - math.cos(t * 2 * math.pi) * 24.4), (255, 190, 150))
        a.lay(DISC, (40, 30, 34))
        a.lay(DISC & (R > 12.8), (24, 20, 26))
        sign(a, name, 22)
    elif name == "venom":
        # slime that runs and drips
        drops = 26.4 + 1.2 * np.sin(TURN * 2 * math.pi * 7 + 0.6) + 0.9 * np.sin(TURN * 2 * math.pi * 12)
        slime = (R > RIM) & (R < drops)
        for x, wide, deep in ((10, 2.0, 54), (18, 2.4, 62), (25, 1.7, 59), (33, 2.2, 63), (42, 1.8, 60), (49, 2.6, 61), (55, 1.6, 51)):
            slime |= (np.abs(XX - x) < wide * np.clip((deep + 1.5 - YY) / 2.2, 0, 1) ** 0.5) & (YY > 36) & (YY < deep) & (R > RIM)
        a.shaded(slime, [(14, 14, 22), (22, 23, 34), (36, 38, 56), (92, 102, 140)], np.clip(lit - 0.06, 0, 0.999))
        # teeth that bite into the ring from outside
        for i in range(14):
            t = (i + 0.5) / 14 * 0.62 - 0.31
            for k, wide in ((0, 1.1), (1, 1.0), (2, 0.6), (3, 0.5), (4, 0.3)):
                r = 26.2 - k
                mask = (np.abs(R - r) < 0.55) & (np.abs(((TURN - t + 0.5) % 1) - 0.5) * 2 * math.pi * r < wide)
                a.lay(mask, (240, 244, 255) if k < 3 else (190, 198, 220))
        a.lay(DISC, (16, 16, 24))
        a.lay(DISC & (R > 12.8), (10, 10, 16))
        sign(a, name, 22)
    # the groove the filling lies in
    a.lay((R > INNER) & (R <= RIM), dark)
    a.lay((R > LOW) & (R <= HIGH), (34, 33, 42))
    a.lay((R > LOW) & (R <= HIGH) & (R > 20), (26, 25, 33))
    solid = a.px[..., 3] > 0
    a.outline(dark)
    return a, solid


FILL = {
    "spider": [(150, 160, 184), (206, 214, 232), (246, 250, 255)],
    "iron": [(30, 132, 190), (84, 206, 246), (206, 250, 255)],
    "hulk": [(66, 150, 30), (126, 220, 56), (212, 255, 130)],
    "flash": [(226, 132, 16), (255, 206, 48), (255, 250, 180)],
    "batman": [(166, 112, 16), (240, 186, 44), (255, 232, 140)],
    "superman": [(156, 14, 24), (222, 36, 42), (255, 128, 104)],
    "ant": [(170, 30, 20), (240, 74, 44), (255, 176, 110)],
    "venom": [(116, 18, 52), (190, 36, 78), (250, 120, 150)],
}


def filled(name):
    """The whole ring full, each with its own stuff in it."""
    a = Art()
    low, mid, top = FILL[name]
    track = (R > LOW) & (R <= HIGH)
    a.lay(track, mid)
    a.lay(track & (R > 19.8), low)
    a.lay(track & (R < 17.6) & (R > 16.5), top)
    if name == "spider":
        a.lay(track & SEGMENT(24, 0.24), low)
        a.lay(track & (np.abs(R - 18.8 + 0.9 * np.cos(TURN * 48 * math.pi)) < 0.5), low)
    elif name == "iron":
        a.lay(track & SEGMENT(20, 0.2), (16, 66, 104))
    elif name == "hulk":
        for i in range(22):
            t, r = (i * 0.382) % 1, 17 + (i * 7 % 5) * 0.8
            a.dot(round(C + math.sin(t * 2 * math.pi) * r), round(C - math.cos(t * 2 * math.pi) * r), top if i % 2 else low)
    elif name == "flash":
        saw = np.abs(((TURN * 16) % 1) - 0.5) * 2
        a.lay(track, mid)
        a.lay(track & (R > 20.2), low)
        a.lay(track & (np.abs(R - 16.6 - 3.4 * saw) < 0.85), top)
    elif name == "batman":
        a.lay(track & SEGMENT(12, 0.12), low)
    elif name == "superman":
        a.lay(track & ((TURN * 14 + (R - 18) * 0.13) % 1 < 0.24), top)
    elif name == "ant":
        a.lay(track & SEGMENT(30, 0.36) & (R > 17.6), low)
    elif name == "venom":
        wave = 18.4 + 1.3 * np.sin(TURN * 2 * math.pi * 10)
        a.lay(track, low)
        a.lay(track & (np.abs(R - wave) < 1.5), mid)
        a.lay(track & (np.abs(R - wave + 0.6) < 0.55), top)
    return a.px, track, top


SLOTS = {
    "spider": ((206, 32, 38), (112, 12, 22), (240, 240, 250)), "iron": ((240, 184, 62), (146, 92, 22), (120, 226, 255)), "hulk": ((98, 170, 58), (46, 92, 30), (130, 86, 190)),
    "flash": ((255, 208, 54), (186, 22, 28), (255, 250, 190)), "batman": ((74, 81, 108), (30, 33, 46), (250, 202, 64)), "superman": ((46, 102, 216), (22, 48, 128), (255, 208, 56)),
    "ant": ((156, 162, 176), (84, 88, 100), (236, 64, 48)), "venom": ((62, 66, 92), (20, 21, 32), (240, 244, 255)),
}


def slot(name):
    a = np.zeros((22, 22, 4))
    main, dark, dot = SLOTS[name]
    black = (14, 13, 18)
    a[1:21, 0:22] = a[0:22, 1:21] = [*black, 255]
    a[1:21, 1:21] = [*main, 255]
    a[11:21, 1:21] = [*np.array(main) * 0.5 + np.array(dark) * 0.5, 255]
    a[20, 1:21] = a[1:21, 20] = [*dark, 255]
    a[1, 1:20] = [*np.array(main) * 0.6 + 255 * 0.4, 255]
    a[3:19, 3:19] = [22, 23, 30, 235]
    a[2, 3:19] = a[3:19, 2] = [*black, 255]
    # in the corners something of the hero
    corners = {"spider": [(1, 1), (2, 2), (3, 3), (3, 4), (4, 3)], "iron": [(1, 1), (2, 1), (1, 2)], "hulk": [(1, 1), (2, 1), (1, 2), (3, 1), (2, 2)], "flash": [(1, 1), (2, 2), (3, 2), (3, 3), (4, 4)],
               "batman": [(1, 1), (2, 1), (1, 2), (3, 3)], "superman": [(1, 1), (2, 1), (3, 1), (1, 2), (1, 3), (2, 2)], "ant": [(2, 2), (1, 2), (2, 1)], "venom": [(5, 2), (5, 3), (8, 2), (3, 2), (3, 3), (3, 4), (8, 3)]}[name]
    for x, y in corners:
        a[y, x] = a[y, 21 - x] = [*dot, 255]
        if name != "venom" or x == 3:
            a[21 - y, x] = a[21 - y, 21 - x] = [*(np.array(dot) * 0.8), 255]
    return a


def sheet(name):
    out = np.zeros((576, 512, 4))
    art, solid = ring(name)
    out[0:64, 0:64] = art.px
    full, track, top = filled(name)
    # light around everything and in the ring
    shape = art.px[..., 3] > 0
    glow = np.zeros((S, S, 4))
    halo = grow(shape) & ~shape
    glow[halo] = [*FILL[name][2], 255]
    glow[grow(halo) & ~shape & ~halo] = [*FILL[name][1], 110]
    glow[track & (R < 19)] = [255, 255, 255, 150]
    glow[(R > INNER) & (R <= LOW)] = [*FILL[name][2], 255]
    glow[(R > HIGH) & (R <= RIM)] = [*FILL[name][2], 255]
    out[0:64, 64:128] = glow
    out[0:22, 128:150] = slot(name)
    for i in range(64):
        part = i / 63
        picture = np.where((track & (TURN < part))[..., None], full, 0)
        if 0 < i < 63:
            # the tip shines
            tip = track & (TURN < part) & (TURN > part - 0.018)
            picture[tip] = [*(np.array(top) * 0.4 + 255 * 0.6), 255]
        out[64 + i // 8 * 64:128 + i // 8 * 64, i % 8 * 64:i % 8 * 64 + 64] = picture
    Image.fromarray(np.clip(out, 0, 255).astype(np.uint8), "RGBA").save(OUT / f"ring_{name}.png")


if __name__ == "__main__":
    for hero in sys.argv[1:] or list(FILL):
        sheet(hero)
