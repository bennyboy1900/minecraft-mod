#!/usr/bin/env python3
"""Pictures of the event "Diseases": ten icons of 32 x 32 pixels, after the picture Ben has sent, and the spots of chickenpox as a second skin.

Usage: python3 tools/make_sick.py     (run from the repository root, needs Pillow)
"""
import math
import pathlib
import random

from PIL import Image, ImageDraw

OUT = pathlib.Path("src/main/resources/assets/lockout/textures")
EDGE = (16, 13, 15)


def hex(c):
    return tuple(int(c[i:i + 2], 16) for i in (0, 2, 4)) + (255,)


class Icon:
    """Coordinates run from 0 to 27, inside of the frame."""

    def __init__(self, back):
        self.im = Image.new("RGBA", (32, 32))
        d = ImageDraw.Draw(self.im)
        d.rectangle((2, 0, 29, 31), fill=EDGE)
        d.rectangle((0, 2, 31, 29), fill=EDGE)
        d.rectangle((2, 2, 29, 29), fill=hex(back))
        for x, y in ((2, 2), (29, 2), (2, 29), (29, 29)):
            self.im.putpixel((x, y), EDGE + (255,))
        self.d = d

    def dot(self, c, *points):
        for x, y in points:
            if 0 <= x < 28 and 0 <= y < 28:
                self.im.putpixel((x + 2, y + 2), hex(c))

    def box(self, c, x, y, w=1, h=1):
        self.dot(c, *[(x + i, y + j) for i in range(w) for j in range(h)])

    def line(self, c, *points):
        for (x0, y0), (x1, y1) in zip(points, points[1:]):
            n = max(abs(x1 - x0), abs(y1 - y0), 1)
            self.dot(c, *[(round(x0 + (x1 - x0) * i / n), round(y0 + (y1 - y0) * i / n)) for i in range(n + 1)])

    def rows(self, x, y, colours, *rows):
        """A picture out of letters, a space is nothing."""
        for j, row in enumerate(rows):
            for i, ch in enumerate(row):
                if ch != " " and ch != ".":
                    self.dot(colours[ch], (x + i, y + j))

    def blob(self, colours, cx, cy, rx, ry, turn=0.0):
        """An ellipse with light from the upper left. colours: light, middle, dark."""
        s, c = math.sin(turn), math.cos(turn)
        for y in range(28):
            for x in range(28):
                u, v = x - cx, y - cy
                p, q = (u * c + v * s) / rx, (-u * s + v * c) / ry
                if p * p + q * q <= 1:
                    light = -(u / rx + v / ry) * 0.6
                    self.dot(colours[0 if light > 0.42 else 2 if light < -0.42 else 1], (x, y))


def covid():
    i = Icon("240d0c")
    red, dark = "e2403c", "a82a2c"
    for a in range(8):
        dx, dy = round(math.cos(a * math.pi / 4) * 1.3), round(math.sin(a * math.pi / 4) * 1.3)
        far = 12 if a % 2 == 0 else 9
        for r in range(7 if a % 2 == 0 else 5, far + 1):
            i.box(red, 13 + dx * r + (dx < 0), 13 + dy * r + (dy < 0), 1 if dx else 2, 1 if dy else 2)
        x, y = 13 + dx * far + (dx < 0), 13 + dy * far + (dy < 0)
        if a % 2 == 0:
            i.box(red, x - (0 if dx else 1), y - (0 if dy else 1), 1 if dx else 4, 1 if dy else 4)
        else:
            i.dot(red, (x + dx, y - dy), (x - dx, y + dy), (x + dx, y), (x, y + dy))
    i.blob(("f0605a", "e2403c", "b93034"), 13.5, 13.5, 7.6, 7.6)
    for x, y, w, h in ((9, 9, 3, 3), (15, 8, 2, 2), (14, 12, 4, 4), (9, 15, 3, 3), (13, 17, 3, 2)):
        i.box(dark, x, y, w, h)
        i.box("8a2226", x + w - 1, y + h - 1)
    i.box("f88a80", 10, 7, 2, 1)
    return i


def flu():
    i = Icon("1b1c24")
    pale, blue, deep = "8fd2f8", "2f6fe8", "1c35c4"
    i.box(pale, 10, 1, 5, 1)
    i.box(pale, 9, 2, 7, 15)
    i.blob((pale, pale, pale), 12, 20.5, 6.4, 6.2)
    i.box("1a2038", 11, 3, 3, 14)
    i.blob((deep, deep, deep), 12, 20.5, 4.4, 4.3)
    i.box(deep, 11, 10, 3, 10)
    i.box("4a9cf4", 12, 10, 1, 9)
    i.box("4a7cc8", 12, 5, 2, 1)
    i.box("4a7cc8", 12, 8, 2, 1)
    i.blob(("8fd2f8", "4aa2f6", blue), 12, 20.5, 2.6, 2.6)
    i.box("ffffff", 11, 19)
    ice, mid = "6cbcf6", "c4e8ff"
    i.line(ice, (22, 3), (22, 13))
    i.line(ice, (18, 6), (26, 10))
    i.line(ice, (18, 10), (26, 6))
    i.dot(ice, (21, 4), (23, 4), (21, 12), (23, 12), (18, 5), (17, 6), (26, 5), (27, 6), (18, 11), (17, 10), (26, 11), (27, 10))
    i.box(mid, 21, 7, 3, 3)
    i.line(ice, (4, 7), (4, 13))
    i.line(ice, (1, 8), (7, 12))
    i.line(ice, (1, 12), (7, 8))
    i.box(mid, 4, 10)
    i.line(ice, (22, 18), (22, 22))
    i.line(ice, (20, 20), (24, 20))
    return i


def noro():
    i = Icon("0f2a14")
    # The outline of a stomach: down the gullet, round the big curve on the right, out to the left at the bottom.
    shape = [(11, 15)] * 3 + [(11, 16), (11, 17), (12, 19), (12, 21), (12, 22), (13, 23), (13, 24), (13, 24), (13, 25), (12, 25), (10, 25), (7, 25), (5, 25), (4, 24), (3, 24), (2, 23), (2, 23), (2, 22), (2, 21), (2, 6), (2, 6), (2, 5)]
    shape[-4] = (2, 20)
    green, light, dark = "56c832", "8ee858", "2f8a24"
    for y, (a, b) in enumerate(shape):
        for x in range(a, b + 1):
            tone = light if x <= a + 1 and y < 13 or y in (12, 13, 14) and x - a < 4 else dark if x >= b - 1 else green
            if y >= 19 and 6 < x < b - 1:
                tone = dark if y > 20 else green
            i.dot(tone, (x, y + 1))
    i.blob(("2f8a24",) * 3, 17, 14.5, 4.6, 4.6)
    i.blob((light, green, green), 17, 14.5, 3.4, 3.4)
    i.blob(("2f8a24",) * 3, 17, 14.5, 1.6, 1.6)
    i.box("c8ff98", 13, 4, 1, 5)
    i.box("c8ff98", 14, 9, 1, 2)
    return i


def salmonella():
    i = Icon("241a06")
    hair = "e8b428"
    turn = -0.72
    s, c = math.sin(turn), math.cos(turn)
    for a in range(18):
        t = a / 18 * math.tau
        p, q = math.cos(t) * 11, math.sin(t) * 6.4
        out = 3.4 if a % 2 else 2.4
        x, y = 13.5 + p * c - q * s, 13.5 + p * s + q * c
        nx, ny = math.cos(t) * 0.8, math.sin(t)
        n = math.hypot(nx, ny)
        nx, ny = nx / n, ny / n
        i.line(hair, (round(x - 1.5 * (nx * c - ny * s)), round(y - 1.5 * (nx * s + ny * c))), (round(x + out * (nx * c - ny * s)), round(y + out * (nx * s + ny * c))))
    i.blob(("c88a14",) * 3, 13.5, 13.5, 11.2, 6.6, turn)
    i.blob(("ffe066", "f6c02c", "e0a01c"), 13.5, 13.5, 10.2, 5.7, turn)
    for x, y, r in ((8, 18, 2), (13, 14, 2), (18, 8, 2), (12, 19, 1), (18, 13, 1), (13, 9, 1)):
        i.box("e07818", x - r + 1, y - r + 1, r * 2 - 1, r * 2 - 1)
        i.box("b8500f", x, y)
    i.dot("fff4b0", (15, 5), (16, 5), (14, 6), (9, 11), (8, 12))
    return i


def pox():
    i = Icon("f0a890")
    rnd = random.Random(4)
    for _ in range(46):
        i.box(rnd.choice(("e89c84", "f6b8a2", "eaa088")), rnd.randrange(27), rnd.randrange(27), rnd.randint(1, 3), rnd.randint(1, 2))
    for x, y, r in ((5, 8, 2), (17, 4, 2), (24, 11, 2), (12, 16, 3), (22, 20, 2), (4, 22, 2), (14, 25, 1), (11, 3, 1), (18, 11, 1)):
        if r > 1:
            i.blob(("e07868",) * 3, x, y, r + 0.9, r + 0.9)
        i.blob(("d84848", "c43038", "9c2230"), x, y, r + 0.2, r + 0.2)
        i.box("ff9a90", x - r + 1, y - r + 1)
    return i


def malaria():
    i = Icon("1c1b20")
    leg = "8c8690"
    for points in (((9, 13), (4, 18), (4, 25)), ((10, 14), (8, 20), (9, 27)), ((13, 15), (14, 20), (13, 27)), ((14, 14), (18, 19), (18, 27)), ((8, 12), (2, 11), (1, 8)), ((10, 9), (12, 3), (14, 1))):
        i.line(leg, *points)
    i.rows(11, 2, {"a": "e4ecf8", "b": "b4c4e0", "c": "8496bc"},
           "          aaaaa ",
           "       aaaabbaab",
           "     aaabbaabbab",
           "   aabbaabbaabc ",
           " aaabaabbaabcc  ",
           "aabbaabbaabcc   ",
           "abbbbbbbccc     ")
    i.blob(("a8a2ac", "7c7684", "544e5c"), 10, 11, 3.2, 3.0)
    i.rows(12, 11, {"r": "e8403a", "d": "b02428", "l": "ff8078", "k": "6c1a20"},
           "ddd         ",
           "lrrdd       ",
           " lrrrdd     ",
           " klrrrrdd   ",
           "  krlrrrrd  ",
           "   krrlrrrd ",
           "    kkrrrrdk",
           "      kkrrdk",
           "        kkk ")
    i.blob(("8c8690", "6a6472", "4a4452"), 6, 10, 2.2, 2.2)
    i.box("e8403a", 5, 9)
    i.line("d8d4dc", (4, 12), (1, 18))
    return i


def lyme():
    i = Icon("eeb050")
    rnd = random.Random(8)
    for _ in range(30):
        i.box(rnd.choice(("e6a444", "f4ba60")), rnd.randrange(27), rnd.randrange(27), rnd.randint(1, 3), 1)
    dark = "2e1a12"
    for side in (0, 1):
        for points in (((9, 10), (5, 7), (5, 3), (7, 1)), ((8, 13), (3, 11), (1, 7)), ((8, 17), (3, 18), (1, 22)), ((9, 20), (6, 23), (6, 27))):
            for off in (0, 1):
                i.line(dark, *[((27 - x if side else x), y + off) for x, y in points])
    i.blob((dark,) * 3, 13.5, 16, 7.2, 8.6)
    i.blob(("a05a34", "7c3e24", "5a2a1a"), 13.5, 16, 6.0, 7.4)
    i.box(dark, 10, 6, 8, 4)
    i.box("6a3420", 11, 7, 6, 3)
    i.box(dark, 11, 3, 2, 3)
    i.box(dark, 15, 3, 2, 3)
    i.box("5a2a1a", 10, 11, 8, 1)
    i.box("5a2a1a", 13, 12, 2, 9)
    i.dot("c88050", (10, 13), (10, 14), (11, 12), (17, 13))
    return i


def mono():
    i = Icon("1a1520")
    light, violet, dark = "b98cf8", "8c50e8", "5c2cb0"
    i.box(light, 2, 7, 21, 14)
    i.box("1a1520", 2, 7)
    i.box("1a1520", 22, 7)
    i.box("1a1520", 2, 20)
    i.box("1a1520", 22, 20)
    i.box("231838", 4, 9, 17, 10)
    i.box(light, 23, 11, 3, 6)
    i.box("231838", 23, 13, 1, 2)
    for x in (5, 10):
        i.box(violet, x, 10, 4, 8)
        i.box("c8a4ff", x, 10, 1, 8)
        i.box(dark, x + 3, 10, 1, 8)
    i.box(dark, 2, 19, 21, 1)
    i.box("1a1520", 2, 20)
    return i


def tetanus():
    i = Icon("19181e")
    i.rows(6, 2, {"a": "d8bce8", "b": "ac8cc4", "c": "7c5c98", "k": "4c3664"},
           "      ck  ck      ",
           "  ck  bbc bbk     ",
           " cbbc abbkabbk ck ",
           " abbk abbkabbkcbbk",
           " kabbkabbkabbcabbk",
           "  abbkabbbabbcabk ",
           "  kabbabbbabbbabk ",
           "   abbbbbbbbbbbbk ",
           "   abbbbbbbcbbbck ",
           "ck kabbabbbbcbbck ",
           "bbkcabbbabbbbbbck ",
           "abbcabbbbabbbbck  ",
           "kabbbbbbbbbbbbck  ",
           " kabbbbbbbbbbck   ",
           "  kabbbbbbbbck    ",
           "   kabbbbbbck     ",
           "    aabbbbck      ",
           "    aabbbbck      ",
           "   aabbbbcck      ",
           "   aabbbbck       ",
           "  aabbbbcck       ",
           "  aabbbbck        ",
           " aabbbbcck        ",
           " aabbbbck         ",
           "aabbbbcck         ",
           "aabbbbck          ")
    for points in (((25, 4), (26, 6), (25, 8), (26, 10)), ((2, 8), (1, 10), (3, 12), (2, 14)), ((23, 17), (25, 18), (23, 20), (25, 22))):
        i.line("f4f0fa", *points)
    return i


def hiv():
    i = Icon("220b0c")
    half = [9, 11, 11, 11, 11, 11, 11, 11, 11, 10, 10, 9, 9, 8, 7, 6, 5, 4, 3, 2, 1]
    for y, w in enumerate(half):
        i.box("e8483e", 13 - w, y + 3, w * 2, 1)
    i.box("e8483e", 11, 2, 4, 1)
    for y, w in enumerate(half[2:-3]):
        i.box("b0262a", 13 - w + 2, y + 5, w - 2, 1)
        i.box("7c181e", 13, y + 5, w - 2, 1)
    i.box("d83c38", 4, 5, 1, 6)
    back = "220b0c"
    # A crack from the top, and pieces that have come off below on the right.
    i.line(back, (17, 3), (16, 6), (18, 8), (16, 11), (17, 13))
    i.box(back, 18, 14, 6, 9)
    i.box(back, 16, 18, 4, 7)
    i.box(back, 21, 12, 4, 3)
    i.box("e8483e", 17, 14, 1, 4)
    i.box("e8483e", 15, 18, 1, 3)
    i.box("e8483e", 18, 13, 3, 1)
    for x, y, s in ((20, 16, 3), (24, 14, 2), (18, 20, 2), (23, 20, 2), (21, 24, 1)):
        i.box("e8483e", x, y, s, s)
        i.box("9c2024", x + s - 1, y + s - 1)
    return i


ICONS = dict(covid=covid, flu=flu, noro=noro, salmonella=salmonella, pox=pox, malaria=malaria, lyme=lyme, mono=mono, tetanus=tetanus, hiv=hiv)


def spots(step):
    """Lies over any skin. Where the jacket or the sleeves cover the body, the spots come through on top of them. @param step 1 to 3"""
    im = Image.new("RGBA", (64, 64))
    rnd = random.Random(21)
    # Every box of the body with its second layer: corner of the inner one, corner of the outer one, width, height, depth.
    boxes = [((0, 0), (32, 0), 8, 8, 8), ((16, 16), (16, 32), 8, 12, 4), ((40, 16), (40, 32), 4, 12, 4), ((32, 48), (48, 48), 4, 12, 4), ((0, 16), (0, 32), 4, 12, 4), ((16, 48), (0, 48), 4, 12, 4)]
    for inner, outer, w, h, d in boxes:
        wide = 2 * (w + d)
        many = round(wide * h / 34 * (1, 1.6, 2.4)[2]) + 2
        for n in range(many):
            x, y, big = rnd.randrange(wide - 1), d + rnd.randrange(h - 1), rnd.random() < 0.45
            if n >= many * (0.4, 0.68, 1)[step - 1]:
                continue
            if h == 8 and d + 1 <= x <= d + 6 and y == d + 4:
                y += 2  # not into the eyes
            for ox, oy in (inner, outer):
                put = lambda a, b, colour: im.putpixel((ox + a, oy + b), hex(colour)[:3] + (235,)) if a < wide and b < d + h else None
                put(x, y, "c02c34")
                if big:
                    put(x + 1, y, "d84844")
                    put(x, y + 1, "a02430")
                    put(x + 1, y + 1, "c02c34")
    return im


def main():
    (OUT / "gui/sick").mkdir(parents=True, exist_ok=True)
    for name, draw in ICONS.items():
        draw().im.save(OUT / f"gui/sick/{name}.png")
    for step in (1, 2, 3):
        spots(step).save(OUT / f"entity/pox_{step}.png")


if __name__ == "__main__":
    main()
