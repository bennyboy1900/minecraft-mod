#!/usr/bin/env python3
"""Pictures of the event "Gene Lab": what the genes do to the skin (drawn over any player), and what everything that grows on the body
is made of. The shapes themselves are in GeneBody.java, the icons come from make_gene_icons.py.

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



def soft(edge0, edge1, x):
    t = max(0, min(1, (x - edge0) / (edge1 - edge0)))
    return t * t * (3 - 2 * t)


def limbs(seed, colour, dark, strong, start=5, legs=True, more=None):
    """Only hands and feet, running out towards the body. The rest of the skin stays as it is."""
    s = Hide(seed)

    def paint(n, x, y, wide, h, d, w):
        ragged = 1.6 * math.sin(x * 2.1 + n) + 0.9 * math.sin(x * 4.7 + 2 * n)
        k = soft(start + ragged, start + 5 + ragged, y)
        if k <= 0.03:
            return None
        c = more(s, n, x, y) if more else None
        return s.tone(c or (dark if (x * 7 + y * 5) % 11 < 2 else colour), round(strong * k), 0.05)
    s.each(paint, (2, 3, 4, 5) if legs else (2, 3))
    return s


def hide_cheetah():
    """Spots without a costume: arms, shoulders and shins."""
    s = Hide(5)
    for n in (2, 3, 4, 5):
        inner, over, w, h, d = sick.BOXES[n]
        wide = 2 * (w + d)
        for row in range(6):
            for col in range(wide // 4):
                x, y = (col * 4 + (row % 2) * 2 + s.rnd.randrange(2)) % wide, row * 2 + (0 if n < 4 else 1)
                k = 1 - soft(5, 11, y) * 0.55 if n < 4 else soft(3, 9, y)
                if k < 0.15:
                    continue
                for i, j, c, a in ((0, 0, "2c180a", 215), (1, 0, "4a2c10", 190), (0, 1, "8a5a24", 120)):
                    if y + j < h:
                        for ox, oy in (inner, over):
                            s.im.putpixel((ox + (x + i) % wide, oy + d + y + j), s.tone(c, round(a * k)))
    return s.im


def hide_shark():
    s = limbs(12, "6fa0c0", "4c7c9e", 190)
    # Gills on the neck.
    for ox, oy in (sick.BOXES[0][0], sick.BOXES[0][1]):
        for x in (2, 4, 6, 17, 19, 21):
            for y, a in ((5, 130), (6, 215), (7, 160)):
                s.im.putpixel((ox + x, oy + 8 + y), (28, 44, 62, a))
    return s.im


def cracks(seed, limbs_, many):
    """Lines that branch, as places on the skin with how bright they are."""
    rnd, found = random.Random(seed), {}
    for n in limbs_:
        _, _, w, h, d = sick.BOXES[n]
        wide = 2 * (w + d)
        for _ in range(many):
            x, y = rnd.randrange(wide), h - 1 - rnd.randrange(3) if n > 1 else rnd.randrange(h)
            for step in range(rnd.randrange(6, 13)):
                if 0 <= y < h:
                    found[(n, x % wide, y)] = 1 - step / 16
                if rnd.random() < 0.45:
                    x += rnd.choice((-1, 1))
                else:
                    y -= 1 if n > 1 or rnd.random() < 0.6 else -1
    return found


def hide_ember():
    s, lines = Hide(31), cracks(37, (1, 2, 3, 4, 5), 3)

    def paint(n, x, y, wide, h, d, w):
        k = lines.get((n, x, y))
        if k:
            return s.tone("ffc850" if k > 0.95 else "ff8a2c" if k > 0.6 else "f0521c", round(150 + 105 * k), 0.03)
        near = max((lines.get((n, (x + i) % wide, y + j), 0) for i, j in ((1, 0), (-1, 0), (0, 1), (0, -1))), default=0)
        return s.tone("7a1c08", round(120 * near)) if near else None
    s.each(paint)
    return s.im


def hide_glow():
    """Rows of dots like on a fish from the deep sea."""
    s, dots = Hide(33), {}
    for n in (2, 3, 4, 5):
        for x in range(1, 16, 4):
            for y in range(1, 12, 2):
                dots[(n, (x + (y // 2) % 2 * (1 if n % 2 else -1)) % 16, y)] = 0.55 + 0.45 * ((y // 2 + x // 4) % 3 == 0)
    for y in range(1, 11, 2):
        for x in (4 + 1, 4 + 6, 17, 22):
            dots[(1, x + (1 if y > 5 and x in (5, 17) else -1 if y > 5 else 0), y)] = 0.7
    for x, y in ((9, 6), (10, 7), (14, 6), (13, 7), (3, 5), (5, 4), (18, 4), (20, 5)):
        dots[(0, x, y)] = 0.8

    def paint(n, x, y, wide, h, d, w):
        k = dots.get((n, x, y))
        if k:
            return s.tone("c8fff0" if k > 0.9 else "4cf0c0" if y % 4 < 2 else "48c8f8", round(255 * k), 0.02)
        near = max((dots.get((n, (x + i) % wide, y + j), 0) for i, j in ((1, 0), (-1, 0), (0, 1), (0, -1))), default=0)
        return s.tone("1c9c90", round(75 * near)) if near else None
    s.each(paint)
    return s.im


HIDES = {
    "cheetah": hide_cheetah, "shark": hide_shark, "ember": hide_ember, "glow": hide_glow,
    "frog": lambda: limbs(13, "7cc850", "4c9434", 205).im,
    "turtle": lambda: limbs(17, "94a860", "66783c", 185).im,
    "gorilla": lambda: limbs(14, "3a2c28", "241a18", 225, 6, False).im,
    "mole": lambda: limbs(16, "eca4a4", "cc7c80", 225, 7, False).im,
    "elephant": lambda: limbs(18, "98a2b4", "76808f", 185, 5, True, lambda s, n, x, y: "707a8c" if y % 3 == 2 and (x + y) % 4 else None).im,
    "giraffe": lambda: limbs(9, "e8c480", "e8c480", 200, 6, True, lambda s, n, x, y: "965a24" if (x // 3 + y // 3) % 2 and x % 3 + y % 3 else None).im,
    "yeti": lambda: limbs(15, "dce8f2", "b4c8dc", 205, 6).im,
    "axolotl": lambda: limbs(20, "ffb0cc", "f088b0", 185).im,
    "scorpion": lambda: limbs(21, "7a44ac", "52287c", 190, 5, False, lambda s, n, x, y: "3c1a60" if y % 3 == 0 else None).im,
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


# ---------------------------------------------------------------- what the shapes in GeneBody.java are made of

TILE = 64


def tile(paint):
    """@param paint gets u and v between 0 and 1 and returns red, green, blue and alpha, all between 0 and 1. Two values are enough for grey and alpha."""
    im = Image.new("RGBA", (TILE, TILE))
    for y in range(TILE):
        for x in range(TILE):
            c = paint((x + 0.5) / TILE, (y + 0.5) / TILE)
            c = (c[0],) * 3 + (c[1],) if len(c) == 2 else c
            im.putpixel((x, y), tuple(round(255 * max(0, min(1, k))) for k in c[:3]) + (255 if c[3] > 0.5 else 0,))
    return im


def noise(seed):
    """Smooth, between -1 and 1."""
    rnd = random.Random(seed)
    grid = [[rnd.uniform(-1, 1) for _ in range(64)] for _ in range(64)]

    def at(x, y):
        i, j = math.floor(x), math.floor(y)
        a, b = soft(0, 1, x - i), soft(0, 1, y - j)
        g = lambda p, q: grid[q % 64][p % 64]  # noqa: E731
        return (g(i, j) * (1 - a) + g(i + 1, j) * a) * (1 - b) + (g(i, j + 1) * (1 - a) + g(i + 1, j + 1) * a) * b
    return at


def rgb(c, k=1.0):
    return tuple(int(c[i:i + 2], 16) / 255 * k for i in (0, 2, 4)) + (1,)


def blend(a, b, t):
    return tuple(p + (q - p) * max(0, min(1, t)) for p, q in zip(a, b))


def cells(seed, wide, high, wrap=False):
    """For a place: how far it is to the edge of its cell, and which one that is."""
    rnd = random.Random(seed)
    dots = [((i + 0.5 + (j % 2) * 0.5 + rnd.uniform(-0.16, 0.16)) / wide, (j + 0.5 + rnd.uniform(-0.16, 0.16)) / high) for i in range(-1, wide + 1) for j in range(-1, high + 1)]

    def at(u, v):
        d = sorted((math.hypot((u - a) * wide, (v - b) * high), n) for n, (a, b) in enumerate(dots))
        return d[1][0] - d[0][0], d[0][1]
    return at


def hair():
    a, b = noise(41), noise(42)
    return lambda u, v: (0.86 + 0.11 * a(u * 26, v * 5) + 0.07 * b(u * 48, v * 9), 1)


def cat():
    spots, a = cells(43, 4, 13), noise(44)

    def paint(u, v):
        fur = blend(rgb("d99a3e"), rgb("fbe6bc"), u * 0.75 + 0.1)
        k = 0.92 + 0.1 * a(u * 22, v * 30)
        edge, n = spots(u, v)
        c = blend(fur, rgb("2c180a"), 1 if edge > 0.42 + 0.1 * (n % 3) and v < 0.72 else 0)
        if v > 0.72:
            c = rgb("26160c") if int((v - 0.72) * 25) % 2 == 0 and v < 0.93 else fur if v < 0.93 else rgb("f8f0e0")
        return tuple(x * k for x in c[:3]) + (1,)
    return paint


def wrinkles():
    a, b, c = noise(45), noise(46), noise(47)

    def paint(u, v):
        fold = abs(math.sin(math.pi * (v * 15 + 0.55 * a(u * 4, v * 7))))
        return 0.9 - 0.3 * (1 - soft(0, 0.38, fold)) + 0.07 * b(u * 20, v * 20) - 0.12 * max(0, c(u * 9, v * 6) - 0.5), 1
    return paint


def horn():
    a, b = noise(48), noise(49)

    def paint(u, v):
        ring = (v * 13 + 0.35 * a(u * 5, v * 6)) % 1
        k = 0.8 + 0.2 * ring if v < 0.75 else 0.95
        return k + 0.07 * b(u * 34, v * 3) - (0.2 if ring < 0.13 and v < 0.75 else 0), 1
    return paint


def shell():
    """Seen from behind: five plates in the middle, four on each side, small ones around the edge."""
    mid = [(0, -0.72), (0, -0.37), (0, 0), (0, 0.37), (0, 0.72)]
    dots = [(x, y, 1.0) for x, y in mid] + [(s * 0.5, y, 1.0) for s in (-1, 1) for y in (-0.54, -0.18, 0.19, 0.55)]
    dots += [(0.93 * math.cos(math.tau * i / 22), 0.93 * math.sin(math.tau * i / 22), 0.72) for i in range(22)]
    a = noise(50)

    def paint(u, v):
        x, y = u * 2 - 1, v * 2 - 1
        d = sorted((math.hypot(x - p, (y - q) * 1.05) / k, n) for n, (p, q, k) in enumerate(dots))
        edge, (far, n) = d[1][0] - d[0][0], d[0]
        k = soft(0, 0.09, edge)
        rings = 0.5 + 0.5 * math.sin(edge * 42)
        c = blend(rgb("7a9a48"), rgb("3c6c3a"), min(1, far * 2.6))
        c = blend(c, rgb("b8b45c"), max(0, 1 - far * 5.5) * 0.65)
        c = tuple(q * (0.9 + 0.13 * rings * k + 0.07 * a(u * 30, v * 30)) for q in c[:3]) + (1,)
        return blend(rgb("1e3420"), c, k)
    return paint


def shark():
    a, b = noise(51), noise(52)

    def paint(u, v):
        c = blend(rgb("5c86a4"), rgb("3a5c78"), v * 0.9)
        c = blend(c, rgb("9cc0d4"), soft(0.72, 1, u) * 0.6)
        c = blend(c, rgb("c4dce8"), soft(0.16, 0, u) * 0.35)
        ray = 0.04 * math.sin((u * 0.8 + v * 0.35) * 46)
        return tuple(q * (0.97 + 0.07 * a(u * 40, v * 40) + ray + 0.06 * b(u * 6, v * 6)) for q in c[:3]) + (1,)
    return paint


def feather():
    a = noise(53)

    def paint(u, v):
        x = u * 2 - 1
        wide = (0.94 * soft(-0.12, 0.2, v) * math.sqrt(max(0, 1 - soft(0.62, 1.02, v) ** 1.4)))
        slit = math.sin((v * 1.0 - abs(x) * 0.32) * 78 + 2 * a(u * 3, v * 5))
        ragged = wide * (0.94 + 0.05 * slit)
        if abs(x) < 0.07:
            return 1.0, 1 if v < 0.97 else 0
        shade = 0.86 + 0.09 * slit - 0.12 * soft(0.2, 0.07, abs(x)) + 0.08 * (x < 0)
        gap = a(3 + (x > 0) * 9, v * 11) > 0.72 and abs(x) > 0.5
        return shade, 1 if abs(x) < ragged and not gap else 0
    return paint


def chitin():
    a = noise(54)

    def paint(u, v):
        gloss = math.exp(-((u - 0.62) / 0.09) ** 2) * soft(0.08, 0.3, v) * soft(0.95, 0.7, v)
        k = 0.72 + 0.2 * math.sin(math.pi * v) + 0.06 * a(u * 26, v * 26) - 0.35 * soft(0.88, 1, v) - 0.2 * soft(0.1, 0, v)
        c = tuple(k * q for q in (1, 1, 1))
        return tuple(q + 0.55 * gloss for q in c) + (1,)
    return paint


def brain_():
    a, b, c = noise(55), noise(56), noise(57)

    def paint(u, v):
        x, y = u * 7 + 1.4 * a(u * 5, v * 5), v * 7 + 1.4 * b(u * 5, v * 5)
        fold = abs(math.sin(math.pi * (x * 0.55 + 0.9 * math.sin(y * 0.9 + 1.2 * c(u * 4, v * 4)))))
        k = soft(0.02, 0.5, fold)
        out = blend(rgb("a8486c"), rgb("ffc4d4"), k)
        return blend(out, rgb("fff0f4"), max(0, fold - 0.86) * 2.4)
    return paint


def iris(inner, outer, ring, pupil, white=None, size=0.86):
    """A round eye. @param pupil how wide and how high"""
    a, b = noise(58), noise(59)

    def paint(u, v):
        x, y = u * 2 - 1, v * 2 - 1
        r, w = math.hypot(x, y), math.atan2(y, x)
        if (x + 0.24) ** 2 + (y + 0.27) ** 2 < 0.021 or (x - 0.22) ** 2 + (y - 0.24) ** 2 < 0.006:
            return rgb("ffffff")
        if r > size:
            if not white:
                return rgb(ring, 0.8)
            vein = abs(b(w * 3 + 9, r * 5)) < 0.05 and r > size + 0.12
            return blend(rgb(white), rgb("d86a70"), 0.55 if vein else 0.25 * soft(size + 0.1, 1, r))
        if abs(x / pupil[0]) ** 2.4 + abs(y / pupil[1]) ** 2.4 < 1:
            return rgb("0a0810")
        c = blend(rgb(inner), rgb(outer), soft(0.2, size, r))
        c = tuple(q * (0.9 + 0.22 * a((w + 4) * 9, r * 3)) for q in c[:3]) + (1,)
        return blend(c, rgb(ring), soft(size - 0.16, size - 0.02, r))
    return paint


def gill():
    """Runs out to the right, threads up and down."""
    a = noise(60)

    def paint(u, v):
        y = v * 2 - 1
        high = (0.35 + 0.65 * math.sin(math.pi * min(1, u * 0.8 + 0.18))) * (1 - 0.12 * a(u * 30, 1))
        thread = math.sin((u * 1.0 - abs(y) * 0.2) * 92)
        there = abs(y) < high and (thread > -0.35 + 0.0 * u or abs(y) < 0.16)
        c = blend(rgb("ff8cb4"), rgb("c81e60"), abs(y) / max(0.1, high))
        return tuple(q * (0.95 + 0.12 * thread) for q in c[:3]) + (1 if there else 0,)
    return paint


def patches():
    c, a = cells(61, 4, 3), noise(62)

    def paint(u, v):
        edge, n = c(u + 0.02 * a(u * 9, v * 9), v)
        k = 0.93 + 0.09 * a(u * 40, v * 24)
        return tuple(q * k for q in blend(rgb("f2dca8"), rgb(("9a5a24", "a8662c", "8a4c1c")[n % 3]), soft(0.13, 0.2, edge))[:3]) + (1,)
    return paint


def soft_():
    a, b = noise(63), noise(64)
    return lambda u, v: (0.93 + 0.05 * a(u * 8, v * 8) + 0.045 * b(u * 30, v * 30), 1)


def crystal():
    a, b = noise(65), noise(66)

    def paint(u, v):
        line = abs(((u * 1.3 + v * 0.8 + 0.2 * a(u * 3, v * 3)) * 3) % 1 - 0.5)
        k = 0.82 + 0.14 * b(u * 4, v * 7) + (0.18 if line < 0.05 else 0)
        rim = soft(0.1, 0, min(u, 1 - u)) * 0.35
        return min(1, k + rim), 1
    return paint


def leaf():
    a = noise(67)

    def paint(u, v):
        x, y = abs(u * 2 - 1), 1 - v
        wide = 0.95 * math.sin(math.pi * min(1, max(0, 1 - y)) ** 0.8) ** 0.85
        saw = 0.06 * abs(math.sin(y * 34))
        vein = abs(((y - x * 0.5) * 7) % 1 - 0.5) > 0.43
        k = 1.05 if x < 0.06 else 0.98 if vein else 0.84 + 0.08 * a(u * 22, v * 22)
        return k, 1 if x < wide - saw or x < 0.07 and y > 0.5 else 0
    # The sheet starts at its stem, so the picture stands on its head.
    return lambda u, v: paint(u, 1 - v)


def flower():
    a = noise(68)

    def paint(u, v):
        x, y = u * 2 - 1, v * 2 - 1
        r, w = math.hypot(x, y), math.atan2(y, x)
        far = 0.56 + 0.4 * abs(math.cos(w * 2.5)) ** 0.6
        k = 0.8 + 0.2 * soft(0.1, 0.7, r) + 0.05 * a((w + 4) * 14, r * 3) - 0.1 * soft(0.4, 0, abs(math.cos(w * 2.5)))
        return k, 1 if r < far else 0
    return paint


def wing():
    """Skin between the fingers of a dragon: veins that branch, and light that shines through."""
    a, b = noise(71), noise(72)

    def paint(u, v):
        vein = abs(a(u * 5 + 0.6 * b(u * 4, v * 4), v * 5))
        fine = abs(b(u * 13 + 9, v * 13))
        k = 0.86 + 0.1 * b(u * 5, v * 5) - 0.34 * soft(0.07, 0, vein) - 0.13 * soft(0.09, 0, fine) + 0.05 * math.sin(v * 60 + 3 * a(u * 6, v * 2))
        return k, 1
    return paint


def scales():
    a = noise(73)

    def paint(u, v):
        best = 0
        for row in range(-1, 14):
            for col in range(-1, 9):
                x, y = u * 8 - col - 0.5 * (row % 2), v * 12 - row
                if 0 <= y < 1.7 and (x / 0.62) ** 2 + ((y - 0.4) / 1.15) ** 2 < 1:
                    best = 0.62 + 0.36 * y / 1.5 - 0.3 * soft(0.72, 1, (x / 0.62) ** 2 + ((y - 0.4) / 1.15) ** 2) + (0.12 if abs(x) < 0.07 else 0)
        return max(0.3, best) + 0.05 * a(u * 30, v * 30), 1
    return paint


def suckers():
    """Two rows of them along one side, spots on the other."""
    a, b = noise(74), noise(75)

    def paint(u, v):
        c = blend(rgb("ffffff"), rgb("ffd8e8"), soft(0.62, 0.8, u))
        k = 0.88 + 0.07 * a(u * 9, v * 30) + 0.05 * b(u * 30, v * 60)
        if u < 0.55 and b(u * 6 + 3, v * 22) > 0.42:
            k *= 0.68
        x, y = (u - 0.86) / 0.105, (v * 17 % 1 - 0.5) / 0.4
        r = math.hypot(x, y)
        if r < 1:
            c = rgb("ffe8f0") if r > 0.55 else rgb("a85880")
            k = 0.82 + 0.25 * soft(0.55, 0.8, r) if r > 0.55 else 0.75 + 0.3 * r
        return tuple(q * k for q in c[:3]) + (1,)
    return paint


def metal():
    """Brushed steel with seams and rivets."""
    a = noise(76)

    def paint(u, v):
        k = 0.8 + 0.06 * a(u * 3, v * 60) + 0.1 * math.sin(u * math.pi * 2) + 0.12 * math.exp(-((u - 0.4) / 0.08) ** 2)
        seam = min(abs(v * 3 % 1 - 0.5), 9)
        k -= 0.42 * soft(0.03, 0.012, seam)
        k += 0.15 * soft(0.02, 0.0, abs(seam - 0.045))
        x, y = (u * 4 % 1 - 0.5) / 0.13, ((v * 3 + 0.36) % 1 - 0.5) / 0.1
        r = math.hypot(x, y)
        if r < 1:
            k = 0.95 - 0.35 * soft(0.6, 1, r) + 0.1 * (x + y < -0.5)
        return k, 1
    return paint


def bone():
    a, b = noise(77), noise(78)

    def paint(u, v):
        crack = abs(a(u * 5, v * 16))
        k = 0.92 + 0.07 * b(u * 9, v * 14) - 0.22 * soft(0.05, 0, crack) - 0.25 * (b(u * 30, v * 40) > 0.72)
        return tuple(q * k for q in blend(rgb("fffaf0"), rgb("e4d2ac"), 0.5 + 0.7 * a(u * 4 + 7, v * 6))[:3]) + (1,)
    return paint


SKINS = [hair, cat, wrinkles, horn, shell, shark, feather, chitin, brain_, lambda: iris("ffd84a", "e07a10", "2a1408", (0.4, 0.4)), lambda: iris("e8c84a", "b88a1c", "2c3a14", (0.62, 0.24)),
         gill, patches, soft_, None, None, lambda: iris("d8a0ff", "6a28b8", "2a0c4c", (0.2, 0.2), "fbf4f0", 0.52), crystal, leaf, flower, wing, scales, suckers, metal, bone]


def body():
    """All of them in one picture, four in a row, in the order of Pen.Skin."""
    im = Image.new("RGBA", (4 * TILE, 8 * TILE))
    for n, skin in enumerate(SKINS):
        if skin:
            im.paste(tile(skin()), (n % 4 * TILE, n // 4 * TILE))
    # Fur in eight layers: the further out, the fewer and the thinner the hairs.
    rnd, a = random.Random(70), noise(71)
    hairs = [[rnd.random() for _ in range(32)] for _ in range(32)]
    for n in range(8):
        for y in range(32):
            for x in range(32):
                clump = 0.5 + 0.5 * a(x / 3.2, y / 7)
                there = n == 0 or hairs[y // 2][x] * 0.62 + clump * 0.5 > n / 8 * 1.0 + 0.1
                if there:
                    k = round(255 * (0.86 + 0.14 * hairs[y // 2][x]))
                    im.putpixel((2 * TILE + n % 4 * 32 + x, 3 * TILE + n // 4 * 32 + y), (k, k, k, 255))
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
    for name, draw in HIDES.items():
        draw().save(OUT / f"entity/gene_{name}.png")
    body().save(OUT / "entity/gene_body.png")
    grain().save(OUT / "entity/gene_grain.png")


if __name__ == "__main__":
    main()
