#!/usr/bin/env python3
"""Pictures of the event "Gene Lab": an icon for every gene, what the genes do to the skin (drawn over any player), and the grain of
everything that grows on the body. The shapes themselves are in GeneBody.java.

Usage: python3 tools/make_genes.py     (run from the repository root, needs Pillow)
"""
import math
import pathlib
import random
import sys

from PIL import Image

sys.path.insert(0, str(pathlib.Path(__file__).parent))
import make_sick as sick  # noqa: E402
import make_stuff as stuff  # noqa: E402

OUT = pathlib.Path("src/main/resources/assets/lockout/textures")


class Icon(sick.Icon):
    """Without a background, but with a dark line around it."""

    def __init__(self):
        super().__init__("000000")
        self.im = Image.new("RGBA", (32, 32))

    def done(self):
        im = self.im.copy()
        for y in range(32):
            for x in range(32):
                if self.im.getpixel((x, y))[3]:
                    continue
                if any(0 <= x + i < 32 and 0 <= y + j < 32 and self.im.getpixel((x + i, y + j))[3] for i, j in ((1, 0), (-1, 0), (0, 1), (0, -1))):
                    im.putpixel((x, y), (22, 16, 24, 255))
        return im


def shades(c, light=1.25, dark=0.72):
    n = [int(c[i:i + 2], 16) for i in (0, 2, 4)]
    return tuple("".join(f"{max(0, min(255, round(v * k))):02x}" for v in n) for k in (light, 1, dark))


def eyes(i, *at, c="1a1418"):
    for x, y in at:
        i.box(c, x, y, 2, 3)
        i.dot("ffffff", (x, y))


def muscles():
    i = Icon()
    s = shades("e8a07c")
    # An arm that shows what it has got.
    i.blob(s, 9, 20, 7.5, 5.5)
    i.blob(s, 12, 14.5, 6.5, 5.5)
    i.blob(s, 20, 19, 6, 4, -0.5)
    i.blob(s, 21, 11, 3.6, 7)
    i.blob(s, 19, 5, 4.6, 3.8)
    i.line(s[2], (15, 4), (18, 4))
    i.line(s[2], (15, 6), (18, 6))
    i.line(s[2], (8, 18), (12, 20), (16, 19))
    i.line("fff0e0", (9, 11), (12, 10))
    i.box("e4574a", 2, 22, 5, 5)
    return i


def cheetah():
    i = Icon()
    s = shades("f2b33d")
    i.blob(s, 5, 6, 3.5, 3.5), i.blob(s, 22, 6, 3.5, 3.5)
    i.box("5a3414", 4, 5, 2, 2), i.box("5a3414", 21, 5, 2, 2)
    i.blob(s, 13.5, 14, 11.5, 11)
    i.blob(("fff8e8", "fbe9c8", "e0c090"), 13.5, 20, 6, 4.5)
    for x, y in ((7, 8), (11, 5), (15, 5), (19, 8), (13, 8), (4, 14), (22, 14), (5, 18), (21, 18)):
        i.box("4a2c10", x, y, 2, 2)
    eyes(i, (8, 12), (18, 12))
    for x, d in ((9, -1), (18, 1)):
        i.line("2a1808", (x, 15), (x, 18), (x - d, 21))
    i.box("2a1808", 12, 17, 4, 2)
    i.line("2a1808", (13, 19), (13, 21), (10, 22)), i.line("2a1808", (14, 21), (17, 22))
    return i


def frog():
    i = Icon()
    s = shades("6cc644")
    i.blob(s, 13.5, 16, 12.5, 9.5)
    i.blob(s, 6, 7, 4.6, 4.6), i.blob(s, 21, 7, 4.6, 4.6)
    for x in (6, 21):
        i.blob(("ffffff", "f6f2d0", "e0d8a0"), x, 7, 3, 3)
        i.box("1a1418", x - 1, 6, 3, 2)
    i.blob(("eef8c8", "dcf0a8", "b8d880"), 13.5, 21.5, 8, 3.4)
    i.line("2e6a1c", (4, 16), (8, 19), (19, 19), (23, 16))
    i.dot("2e6a1c", (12, 13), (15, 13))
    i.dot("f08aa0", (5, 18), (6, 18), (21, 18), (22, 18))
    return i


def turtle():
    i = Icon()
    s, skin = shades("4e9a5b"), shades("a8cc6a")
    i.blob(skin, 23, 17, 4.2, 3.6)
    i.box("1a1418", 24, 16, 1, 2)
    i.blob(skin, 6, 22, 3, 3.6), i.blob(skin, 17, 22, 3, 3.6), i.blob(skin, 1.8, 19, 2, 1.4)
    i.blob(s, 11.5, 14, 10.5, 9)
    i.box("d8c078", 2, 19, 19, 2)
    for x, y in ((11, 9), (6, 14), (16, 14), (11, 15)):
        i.line("2c5c38", (x - 2, y), (x - 1, y - 2), (x + 2, y - 2), (x + 3, y), (x + 2, y + 2), (x - 1, y + 2), (x - 2, y))
    return i


def shark():
    i = Icon()
    s = shades("5fa8d8")
    i.rows(8, 1, {"a": s[1], "b": s[2], "l": s[0]}, "....la......", "...laab.....", "...laaab....", "..laaaab....", "..laaaaab...", ".laaaaaab...")
    i.blob(s, 13, 14, 12.5, 7.5)
    i.blob(("ffffff", "eef6fa", "c4d4de"), 13, 18, 10.5, 4)
    i.rows(22, 6, {"a": s[1], "b": s[2]}, "....a", "...ab", "..aab", "..ab.", "..aa.", "..aab", "...ab")
    i.box("1a1418", 5, 11, 2, 2)
    for x in (12, 14, 16):
        i.line(s[2], (x, 11), (x - 1, 15))
    i.line("8a2430", (2, 17), (10, 17))
    i.dot("ffffff", (3, 18), (5, 18), (7, 18), (9, 18))
    i.rows(9, 20, {"a": s[1], "b": s[2]}, "aaab", ".aab", "..ab", "...b")
    return i


def gorilla():
    i = Icon()
    s, f = shades("4c3a34"), shades("a88474")
    i.blob(s, 13.5, 13, 11.5, 12)
    i.blob(s, 2.8, 14, 2.8, 3.6), i.blob(s, 24.2, 14, 2.8, 3.6)
    i.blob(f, 13.5, 12, 8, 4.4)
    i.blob(f, 13.5, 19, 8.2, 6)
    i.box(s[2], 6, 8, 16, 2)
    eyes(i, (8, 11), (18, 11))
    i.box("3a2420", 11, 16, 2, 2), i.box("3a2420", 15, 16, 2, 2)
    i.line("3a2420", (8, 21), (11, 22), (16, 22), (19, 21))
    return i


def mole():
    i = Icon()
    s, p = shades("5c4a50"), shades("f0a0a0")
    i.blob(s, 13.5, 14, 10, 11.5)
    i.blob(p, 13.5, 13, 4, 3)
    i.blob(("ffd0d0", "f07888", "c05068"), 13.5, 11.5, 2.4, 1.8)
    i.box("1a1418", 8, 8, 1, 2), i.box("1a1418", 18, 8, 1, 2)
    i.box("ffffff", 12, 16, 3, 2)
    for x, d in ((3, 1), (24, -1)):
        i.blob(p, x, 19, 3.6, 4)
        for k in (-2, 0, 2):
            i.line("f4ecd8", (x + k, 21), (x + k, 25))
    return i


def elephant():
    i = Icon()
    s = shades("9aa7bd")
    i.blob(s, 5, 11, 5.4, 8), i.blob(s, 22, 11, 5.4, 8)
    i.blob(("f4c8d0", "e0a8b8", "c08898"), 5, 11.5, 2.8, 5), i.blob(("f4c8d0", "e0a8b8", "c08898"), 22, 11.5, 2.8, 5)
    i.blob(s, 13.5, 10, 7.5, 9)
    i.blob(s, 13.5, 18, 3, 6)
    i.blob(s, 15.5, 24, 4, 2.6)
    for y in (14, 17, 20):
        i.line(s[2], (11, y), (15, y))
    eyes(i, (9, 8), (17, 8))
    i.line("fffbe8", (9, 16), (8, 20)), i.line("fffbe8", (18, 16), (19, 20))
    i.line("e8dcb8", (10, 16), (9, 20)), i.line("e8dcb8", (17, 16), (18, 20))
    return i


def mouse():
    i = Icon()
    s, p = shades("b8aca4"), ("ffc8d0", "f0a0b0", "d08090")
    i.blob(s, 6, 7, 5.6, 5.6), i.blob(s, 21, 7, 5.6, 5.6)
    i.blob(p, 6, 7, 3.4, 3.4), i.blob(p, 21, 7, 3.4, 3.4)
    i.blob(s, 13.5, 16, 9, 8.5)
    eyes(i, (9, 13), (17, 13))
    i.blob(p, 13.5, 19, 2, 1.5)
    for x, d in ((9, -1), (18, 1)):
        i.line("5a5050", (x, 19), (x + 6 * d, 17)), i.line("5a5050", (x, 21), (x + 6 * d, 22))
    i.box("ffffff", 12, 22, 4, 2)
    return i


def giraffe():
    i = Icon()
    s = shades("f0c060")
    i.box(s[1], 11, 12, 7, 16), i.box(s[2], 16, 12, 2, 16)
    for x in (9, 15):
        i.line("8a5a24", (x, 5), (x, 1)), i.box("5a3414", x - 1, 0, 3, 2)
    i.blob(s, 12, 8, 6.5, 5)
    i.blob(s, 20, 6, 3.4, 2)
    i.blob(("fff0d0", "f4dca8", "d8b878"), 6, 11, 5.4, 3.6)
    i.box("1a1418", 11, 6, 2, 3), i.dot("ffffff", (11, 6))
    i.dot("5a3414", (3, 10), (6, 10)), i.line("8a5a24", (2, 13), (8, 13))
    for x, y, w, h in ((12, 14, 3, 3), (16, 17, 2, 3), (11, 19, 3, 3), (15, 22, 3, 3), (11, 24, 3, 3), (14, 5, 3, 2)):
        i.box("a8641e", x, y, w, h)
    return i


def bird():
    i = Icon()
    s = shades("8fd3f4")
    # A wing.
    for n, (dy, far) in enumerate(((0, 23), (5, 20), (10, 16), (15, 11))):
        i.line(s[2], (4, 8 + dy), (far, 4 + dy))
        for k in range(1, 5):
            i.line(s[1] if k < 3 else s[0], (4, 8 + dy - k), (far + (2 if k < 3 else 0), 4 + dy - k))
    i.blob(s, 5, 11, 4, 9)
    i.line("ffffff", (3, 5), (2, 9), (2, 13))
    i.line("5a98bc", (8, 20), (12, 18)), i.line("5a98bc", (8, 15), (17, 12)), i.line("5a98bc", (8, 10), (21, 7))
    return i


def yeti():
    i = Icon()
    s, f = ("ffffff", "e4eef6", "b0c4d8"), shades("7ea0c0")
    for a in range(12):
        i.blob(s, 13.5 + 10 * math.cos(a * math.pi / 6), 14 + 10 * math.sin(a * math.pi / 6), 3.6, 3.6)
    i.blob(s, 13.5, 14, 11, 11)
    i.blob(f, 13.5, 14, 6.5, 6)
    for x, d in ((5, -1), (22, 1)):
        i.line("d8c8a0", (x, 5), (x + 2 * d, 2), (x + 2 * d, 0)), i.line("b8a070", (x - d, 5), (x + d, 2), (x + d, 0))
    eyes(i, (9, 12), (17, 12))
    i.line("2c3c50", (9, 18), (18, 18)), i.dot("ffffff", (10, 17), (17, 17), (10, 16), (17, 16))
    return i


def scorpion():
    i = Icon()
    s = shades("a45bd6")
    for x, y, r in ((10, 23, 4.4), (15, 22, 3.8), (19.5, 19, 3.4), (22, 14.5, 3.1), (21.5, 10, 2.9), (18.5, 6.5, 2.8)):
        i.blob(s, x, y, r, r)
        i.line(s[2], (round(x - r + 1), round(y + r / 2)), (round(x + r - 1), round(y + r / 2)))
    i.blob(("e8c8ff", "c890f0", "8a48b8"), 13, 5.5, 3.6, 3.2)
    i.line("f4ecd8", (10, 7), (8, 10), (8, 13)), i.line("d8c898", (11, 8), (9, 11))
    i.box("8cf060", 7, 15, 2, 3), i.dot("d0ffb0", (7, 15)), i.dot("8cf060", (7, 14))
    return i


def brain():
    i = Icon()
    s = shades("f58bb8")
    for x, y, a, b in ((8, 10, 6, 6), (18, 9, 7, 6), (13, 7, 7, 5), (7, 16, 5, 5), (19, 16, 6, 5), (13, 15, 7, 6)):
        i.blob(s, x, y, a, b)
    i.blob(("d06898", "b84c80", "943864"), 19, 22, 4.5, 2.6)
    i.line(s[2], (13, 3), (13, 8), (14, 12), (13, 20))
    for pts in (((4, 9), (7, 8), (9, 10), (7, 12)), ((5, 16), (8, 15), (10, 17)), ((17, 6), (20, 7), (19, 10), (22, 12)), ((16, 14), (19, 14), (21, 17)), ((8, 5), (11, 6))):
        i.line(s[2], *pts)
    return i


def rhino():
    i = Icon()
    s = shades("8a95a5")
    i.blob(s, 21, 4, 2.6, 3.6)
    i.blob(s, 18, 13, 9, 9)
    i.blob(s, 10, 17, 8.5, 6)
    i.rows(1, 1, {"a": "fffbe8", "b": "e0d0a0", "c": "b8a070"}, "a.......", "ab......", ".ab.....", ".abc....", ".aabc...", "..abbc..", "..aabbc.", "...abbcc", "...aabbc", "....abbc", "....abbc")
    i.line("e0d0a0", (11, 11), (12, 7)), i.line("b8a070", (12, 11), (13, 8))
    eyes(i, (15, 11))
    i.box("4a525e", 4, 16, 2, 2)
    i.line("4a525e", (4, 21), (9, 21), (12, 19)), i.line(s[2], (20, 16), (23, 19)), i.line(s[2], (19, 19), (22, 22))
    return i


def owl():
    i = Icon()
    s = shades("9a7448")
    i.rows(3, 1, {"a": s[1], "b": s[2]}, "a...", "aab.", "aaab", "aaaa")
    i.rows(20, 1, {"a": s[1], "b": s[2]}, "...a", ".baa", "baaa", "aaaa")
    i.blob(s, 13.5, 14, 11.5, 12)
    for x in (8, 19):
        i.blob(("fff8c0", "ffe04a", "e8a820"), x, 11, 5.4, 5.4)
        i.blob(("302420", "14100e", "14100e"), x, 11, 2.8, 2.8)
        i.dot("ffffff", (x - 1, 9), (x, 9))
    i.box("f09030", 12, 14, 4, 2), i.box("d87820", 13, 16, 2, 2)
    for x, y in ((9, 20), (13, 20), (17, 20), (11, 23), (15, 23)):
        i.line("e8d0a0", (x, y), (x + 1, y + 1), (x + 2, y))
    return i


def axolotl():
    i = Icon()
    s, r = shades("ffb0cc"), ("ff90b0", "e84880", "b82860")
    for d, x in ((-1, 6), (1, 21)):
        for y, up in ((10, -6), (14, 0), (18, 5)):
            i.line(r[1], (x, y), (x + 6 * d, y + up)), i.line(r[0], (x, y - 1), (x + 6 * d, y + up - 1))
            i.line(r[2], (x, y + 1), (x + 4 * d, y + up // 2 + 1))
    i.blob(s, 13.5, 14, 9.5, 8)
    i.box("1a1418", 7, 13, 2, 3), i.box("1a1418", 18, 13, 2, 3), i.dot("ffffff", (7, 13), (18, 13))
    i.line("c05080", (10, 18), (12, 19), (15, 19), (17, 18))
    i.dot("ff80a8", (6, 17), (7, 17), (20, 17), (21, 17))
    return i


ICONS = {f.__name__: f for f in (muscles, cheetah, frog, turtle, shark, gorilla, mole, elephant, mouse, giraffe, bird, yeti, scorpion, brain, rhino, owl, axolotl)}


class Hide:
    """Something that lies over the skin of any player. The jacket and the sleeves get it as well, otherwise clothes would hide it."""

    def __init__(self, seed):
        self.im = Image.new("RGBA", (64, 64))
        self.rnd = random.Random(seed)

    def each(self, paint, limbs=range(6), outer=True):
        """@param paint gets the limb, x around the body, y from the top, width and height, and returns a colour with alpha or None"""
        for n in limbs:
            inner, over, w, h, d = sick.BOXES[n]
            wide = 2 * (w + d)
            for y in range(h):
                for x in range(wide):
                    c = paint(n, x, y, wide, h, d, w)
                    if c is None:
                        continue
                    for ox, oy in (inner, over) if outer else (inner,):
                        self.im.putpixel((ox + x, oy + d + y), c)
            for x in range(2 * w):
                for z in range(d):
                    c = paint(n, d + x % w, 0 if x < w else h - 1, wide, h, d, w)
                    if c is not None:
                        for ox, oy in (inner, over) if outer else (inner,):
                            self.im.putpixel((ox + d + x, oy + z), c)

    def tone(self, c, alpha, noise=0.08):
        k = 1 + self.rnd.uniform(-noise, noise)
        return tuple(max(0, min(255, round(int(c[i:i + 2], 16) * k))) for i in (0, 2, 4)) + (alpha,)


def front(x, d, w):
    return d <= x < d + w


def eye(n, x, y, d):
    """Where most skins have their eyes."""
    return n == 0 and 3 <= y <= 5 and d + 1 <= x <= d + 6


def tint(seed, colour, alpha, belly=None, more=None):
    s = Hide(seed)

    def paint(n, x, y, wide, h, d, w):
        if eye(n, x, y, d):
            return None
        if more:
            c = more(s, n, x, y, wide, h, d, w)
            if c:
                return c
        if belly and n == 1 and front(x, d, w) and d + 1 <= x < d + w - 1 and y > 0:
            return s.tone(belly, alpha)
        return s.tone(colour, alpha)
    s.each(paint)
    return s.im


def blotches(seed, colour, alpha, many, size, ring=None):
    """Spots of a big cat, or the plates of a giraffe."""
    s = Hide(seed)
    marks = {}
    for n in range(6):
        _, _, w, h, d = sick.BOXES[n]
        wide, on = 2 * (w + d), {}
        for _ in range(round(wide * h * many)):
            x, y = s.rnd.randrange(wide), s.rnd.randrange(h)
            a, b = s.rnd.choice(size)
            spot = [((x + i) % wide, y + j) for i in range(a) for j in range(b) if y + j < h]
            if any(((p + i) % wide, q + j) in on for p, q in spot for i in (-1, 0, 1) for j in (-1, 0, 1)):
                continue
            for p in spot:
                on[p] = colour
            if ring and a > 1 and b > 1:
                on[spot[0]] = ring
        marks[n] = on
    return s, lambda n, x, y, d: None if eye(n, x, y, d) or (x, y) not in marks[n] else s.tone(marks[n][(x, y)], alpha)


def hide_cheetah():
    s, spot = blotches(5, "4a2c10", 235, 0.5, [(1, 1), (2, 1), (1, 2), (2, 2)])

    def paint(n, x, y, wide, h, d, w):
        if n == 0 and x in (d + 2, d + 5) and y in (5, 6, 7):
            return s.tone("2a1808", 235)
        return spot(n, x, y, d) or (None if eye(n, x, y, d) else s.tone("f2b33d", 150))
    s.each(paint)
    return s.im


def hide_giraffe():
    s, spot = blotches(9, "a05c1c", 240, 1.6, [(3, 3), (2, 3), (3, 2), (2, 2)])
    s.each(lambda n, x, y, wide, h, d, w: spot(n, x, y, d) or (None if eye(n, x, y, d) else s.tone("f4d48c", 165)))
    return s.im


def hide_muscles():
    """Only light and shadow: chest, six pack, shoulder blades and veins."""
    s = Hide(3)
    dark, light = (40, 12, 8, 95), (255, 236, 214, 70)

    def paint(n, x, y, wide, h, d, w):
        if n == 1:
            a = x - d
            if 0 <= a < 8:
                if a in (3, 4) and 1 <= y <= 10:
                    return dark if a == 3 else (40, 12, 8, 60)
                if y == 5 and a not in (0, 7) or y in (7, 9) and 1 < a < 6:
                    return dark
                if y == 2 and a in (1, 2, 5, 6):
                    return light
            b = x - 2 * d - 8
            if 0 <= b < 8 and (y == 4 and b not in (3, 4) or b in (3, 4) and y < 10):
                return dark
        if n in (2, 3):
            if y == 6:
                return dark
            if y == 2 and x % 4 == 1:
                return light
            if x % 8 == 5 and y in (7, 8, 9):
                return (70, 40, 110, 80)
        return None
    s.each(paint)
    return s.im


def hide_shark():
    def gills(s, n, x, y, wide, h, d, w):
        if n == 0 and y in (5, 6) and x in (3, 5, 2 * d + w - 3, 2 * d + w - 5) or n == 1 and y in (1, 2, 3) and x < d and x % 2 == 0:
            return (24, 48, 70, 255)
        return s.tone("8cc4e8", 200) if (x + 2 * y) % 5 == 0 else None
    return tint(12, "3f7ea8", 190, "eef4f8", gills)


def hide_frog():
    def warts(s, n, x, y, wide, h, d, w):
        return s.tone("3c8a24", 225) if s.rnd.random() < 0.07 else None
    return tint(13, "6cc644", 185, "e4f4b0", warts)


def hide_gorilla():
    """Fur up to the elbows and beyond, only on the arms and shoulders."""
    s = Hide(14)

    def paint(n, x, y, wide, h, d, w):
        if n in (2, 3):
            return s.tone("8a7468" if y >= 10 else "3c2c26" if (x * 3 + y) % 4 else "5a443a", 245, 0.16)
        return s.tone("3c2c26", 235, 0.16) if n == 1 and y < 2 + (x * 5) % 3 else None
    s.each(paint)
    return s.im


def hide_yeti():
    s = Hide(15)

    def paint(n, x, y, wide, h, d, w):
        if n == 0 and front(x, d, w) and y > 1 and 0 < x - d < 7:
            return None if eye(n, x, y, d) else s.tone("8eb0cc", 150)
        return s.tone("ffffff" if (x * 5 + y * 3) % 7 < 3 else "d4e4f0", 235, 0.05)
    s.each(paint)
    return s.im


def hide_mole():
    s = Hide(16)
    s.each(lambda n, x, y, wide, h, d, w: s.tone("f0a0a0", 235) if y >= 9 else s.tone("4c3c42", 235, 0.14) if y > 5 + x % 2 else None, (2, 3))
    return s.im


HIDES = {
    "muscles": hide_muscles, "cheetah": hide_cheetah, "frog": hide_frog, "shark": hide_shark, "gorilla": hide_gorilla, "mole": hide_mole, "giraffe": hide_giraffe, "yeti": hide_yeti,
    "turtle": lambda: tint(17, "7fae52", 150, "e0cc84"),
    "elephant": lambda: tint(18, "8e9ab0", 205, None, lambda s, n, x, y, wide, h, d, w: s.tone("727e94", 225) if y % 4 == 3 and s.rnd.random() < 0.6 else None),
    "rhino": lambda: tint(19, "737e8e", 215, None, lambda s, n, x, y, wide, h, d, w: s.tone("566070", 235) if y % 5 == 4 or x % 9 == 0 else None),
    "axolotl": lambda: tint(20, "ff9ec4", 150, "ffe0ec"),
    "scorpion": lambda: tint(21, "7a3fb0", 120, None, lambda s, n, x, y, wide, h, d, w: s.tone("54208a", 200) if n in (1, 2, 3) and y % 3 == 2 else None),
}


def grain():
    """Hair and pores for everything that grows. White, so that any colour can be laid over it."""
    im, rnd = Image.new("RGBA", (32, 32)), random.Random(4)
    for x in range(32):
        streak = rnd.uniform(-9, 9)
        for y in range(32):
            v = round(238 + streak + rnd.uniform(-17, 17))
            im.putpixel((x, y), (v, v, v, 255))
    return im


def syringe():
    """Lies diagonally in the menu and points away from the hand of the doctor."""
    s = stuff.Sheet(64)
    rnd = random.Random(8)
    steel = stuff.patches(["c8d0d8", "dfe5ea", "b0b8c2"])
    ring = stuff.patches(["38b8b0", "50d0c8", "2a9890"])

    def glass(x, y, w, h, r):
        """Green up to where the piston is, with lines to read it off."""
        if y < h * 0.25:
            return stuff.rgb("dceaf2")
        return stuff.rgb("d8ffd8") if y % 3 == 0 and x == 0 else stuff.rgb(rnd.choice(["58f07c", "3cd868", "80ff9c"]))
    parts = [
        stuff.box(s, (6, -1, 6), (10, 0, 10), ring), stuff.box(s, (7.4, 0, 7.4), (8.6, 5, 8.6), steel),
        stuff.box(s, (5, 5, 6.4), (11, 5.9, 9.6), ring), stuff.box(s, (6.4, 5.9, 6.4), (9.6, 15, 9.6), glass, light=9),
        stuff.box(s, (6.8, 15, 6.8), (9.2, 16.4, 9.2), ring), stuff.box(s, (7.75, 16.4, 7.75), (8.25, 23, 8.25), steel),
    ]
    look = stuff.display(0.72, 0.7, 0.7, gui_rot=(0, 0, -45), gui_shift=(-1.4, -1.6, 0))
    for hand in ("thirdperson_righthand", "thirdperson_lefthand"):
        look[hand] = {"rotation": [0, 0, 0], "translation": [0, 3, 1], "scale": [0.62] * 3}
    stuff.png(str(OUT / "item/stuff/gene_syringe.png"), s.px)
    stuff.save("gene_syringe", "gene_syringe", parts, look)
    stuff.item("gene_syringe", stuff.plain("gene_syringe"))


def main():
    syringe()
    (OUT / "gui/gene").mkdir(parents=True, exist_ok=True)
    for name, draw in ICONS.items():
        draw().done().save(OUT / f"gui/gene/{name}.png")
    for name, draw in HIDES.items():
        draw().save(OUT / f"entity/gene_{name}.png")
    grain().save(OUT / "entity/gene_grain.png")


if __name__ == "__main__":
    main()
