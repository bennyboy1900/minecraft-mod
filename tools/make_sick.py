#!/usr/bin/env python3
"""Pictures of the event "Diseases": an icon of 32 x 32 pixels for each, the first ten after the picture Ben has sent, and what
they do to skin and face, to be drawn over any player.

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


def rabies():
    i = Icon("2a0f12")
    fur, dark, gum, tooth = "8a5a3c", "5c3826", "a82a38", "fff4dc"
    # The open jaws of a dog from the side, dripping.
    i.rows(1, 1, {"f": fur, "d": dark, "l": "b07c54", "e": "ffe040", "k": "1a0c0c", "g": gum, "t": tooth, "r": "6a1420"},
           "    dd                    ",
           "   dffd   dd              ",
           "   dfffd dffd             ",
           "   dffffdffffddd          ",
           "  dfllffffffffffdd        ",
           "  dflfffeekffffffffdddd   ",
           " dffffffekkffffffffffffkk ",
           " dfffffffffflllffffffffkkk",
           " dfffffffffffffllllffffffk",
           " dffffffffffffffffffffffd ",
           " dffffffffddgggggggggggd  ",
           " dffffffffdgttgtggtgttg   ",
           " dfffffffdrrttrtrrtrttr   ",
           " ddffffffdrrtrrrrrrrtr    ",
           " ddffffffdrrrrrrrrr       ",
           "  dffffffdrrrrgggg        ",
           "  ddfffffdrrggtrrt        ",
           "  ddffffffdgtggtgtg       ",
           "   ddfffffffdggggggd      ",
           "   dddffffffffffffd       ",
           "    dddfffffffdddd        ",
           "     ddddffddd            ")
    for x, y, h in ((13, 19, 6), (17, 20, 4), (20, 15, 7), (22, 14, 3)):
        i.box("d8f0f4", x, y, 1, h)
        i.box("ffffff", x, y + h - 1, 2, 2)
    return i


def plague():
    i = Icon("17161c")
    # The mask of a plague doctor.
    i.blob(("4a4450", "2c2832", "1c1a22"), 11, 5, 11, 4)
    i.box("2c2832", 1, 7, 25, 2)
    i.box("5c5464", 1, 7, 25, 1)
    i.blob(("d8b888", "b08a58", "7c5c38"), 11, 14, 8.4, 7.4)
    i.rows(12, 11, {"a": "e0c494", "b": "b08a58", "c": "7c5c38"},
           "aaa            ",
           "aaaaaa         ",
           "aaaaaaaaa      ",
           "bbaaaaaaaaa    ",
           "bbbbbaaaaaaaa  ",
           "bbbbbbbbbaaaaa ",
           "cbbbbbbbbbbbbaa",
           " ccccbbbbbbbbbb",
           "   ccccccbbbbbc",
           "       ccccbbc ",
           "           cc  ")
    i.blob(("2a2024",) * 3, 9, 12.5, 3.6, 3.6)
    i.blob(("b8f0a0", "58c058", "2c8040"), 9, 12.5, 2.4, 2.4)
    i.box("f0ffe8", 8, 11)
    i.line("4a3420", (3, 18), (8, 21), (13, 21))
    i.blob(("38343e", "26222c", "1a181e"), 10, 26, 10, 4)
    i.dot("4a3420", (14, 17), (16, 18), (18, 18))
    return i


def sleeping():
    i = Icon("101630")
    i.blob(("fff0b0", "f4d060", "d0a030"), 11, 15.5, 9.6, 9.6)
    i.blob(("101630",) * 3, 15.5, 12.5, 8.6, 8.6)
    for x, y, n, c in ((13, 13, 5, "8cb8ff"), (19, 6, 6, "c4dcff"), (15, 3, 3, "6888d8")):
        i.box(c, x, y, n, 1)
        i.box(c, x, y + n - 1, n, 1)
        i.line(c, (x + n - 1, y), (x, y + n - 1))
    for x, y in ((3, 3), (24, 16), (20, 23), (8, 1), (25, 25)):
        i.dot("e8f0ff", (x, y))
    i.dot("90a0d0", (2, 3), (4, 3), (3, 2), (3, 4), (23, 16), (25, 16), (24, 15), (24, 17))
    return i


def hiccups():
    i = Icon("0c2a30")
    # An open mouth, and bubbles that jump out of it.
    i.blob(("f89080", "e05850", "b03840"), 11, 19, 10, 7.4)
    i.blob(("4a1018",) * 3, 11, 19, 7.4, 4.8)
    i.box("fff8ec", 7, 14, 9, 2)
    i.blob(("ff9890", "f07078", "c85060"), 11, 22.4, 4.6, 2.2)
    for x, y, r in ((13, 9, 2.6), (20, 5, 3.6), (22, 13, 1.8), (7, 5, 1.8)):
        i.blob(("e8ffff", "78dcec", "38a0bc"), x, y, r, r)
        i.blob(("0c5060", "0f4452", "0c3844"), x + 0.3, y + 0.3, r - 1, r - 1)
        i.box("ffffff", round(x - r / 2), round(y - r / 2))
    i.line("ffe060", (24, 19), (26, 18))
    i.line("ffe060", (23, 23), (26, 24))
    return i


def measles():
    i = Icon("ffd048")
    # The sun burns, and somebody covered in spots cannot stand it.
    for a in range(12):
        t = a / 12 * math.tau
        i.line("ff9c28", (round(13.5 + math.cos(t) * 11), round(13.5 + math.sin(t) * 11)), (round(13.5 + math.cos(t) * 15), round(13.5 + math.sin(t) * 15)))
    i.blob(("b87850",) * 3, 13.5, 14, 9.6, 9.8)
    i.blob(("ffd8b8", "f0b490", "d08c6c"), 13.5, 14, 8.6, 8.8)
    for x in (8, 16):
        i.box("4a2420", x, 12, 4, 1)
        i.box("4a2420", x + (0 if x > 10 else 3), 11, 1, 1)
    i.box("8c3430", 11, 19, 6, 1)
    i.box("8c3430", 10, 20)
    i.box("8c3430", 17, 20)
    for x, y in ((8, 8), (12, 7), (17, 8), (20, 14), (6, 15), (9, 16), (18, 17), (13, 15), (14, 10), (8, 20), (19, 20), (13, 22)):
        i.box("e04840", x, y, 2, 1)
        i.box("c02c34", x, y + 1)
    return i


def migraine():
    i = Icon("1c1024")
    # A head with lightning in it.
    i.blob(("c8a8d8", "9874b0", "684884"), 12, 12, 9.6, 9.4)
    i.box("9874b0", 8, 19, 9, 8)
    i.box("684884", 14, 21, 3, 6)
    i.box("9874b0", 2, 13, 2, 4)
    i.box("c8a8d8", 1, 15, 2, 2)
    i.blob(("e04858", "b82c48", "801c38"), 13, 9.4, 6.4, 5.4)
    i.line("ffffff", (14, 3), (11, 8), (15, 9), (11, 15))
    i.line("ffe45c", (15, 3), (12, 8), (16, 9), (12, 15))
    i.box("2c1838", 4, 13, 3, 1)
    i.line("ffe45c", (22, 3), (25, 1))
    i.line("ffe45c", (24, 8), (27, 8))
    i.line("ffe45c", (23, 14), (26, 16))
    i.line("ff8c5c", (21, 1), (22, 0))
    return i


def vertigo():
    i = Icon("0e2430")
    tones = ("f4fcff", "8ce0f4", "3ca8d8", "2070b0")
    for n in range(620):
        t = n / 620
        a, r = t * math.tau * 2.6, 1 + t * 12.4
        for w in (0, 0.5, 1.0) if t > 0.25 else (0,):
            i.dot(tones[min(3, int((1 - t) * 3.2 + w))] if t > 0.1 else tones[0], (round(13.5 + math.cos(a) * (r - w)), round(13.5 + math.sin(a) * (r - w))))
    for x, y in ((3, 3), (24, 4), (23, 24)):
        i.dot("ffe060", (x, y), (x - 1, y), (x + 1, y), (x, y - 1), (x, y + 1))
        i.dot("ffffff", (x, y))
    return i


def gas():
    i = Icon("1c2410")
    for x, y, r in ((8, 18, 6), (15, 20, 6), (20, 16, 5), (13, 12, 6), (20, 9, 3.4), (7, 10, 3.2)):
        i.blob(("5c7c20",) * 3, x, y, r + 1, r + 1)
    for x, y, r in ((20, 16, 5), (8, 18, 6), (15, 20, 6), (13, 12, 6), (20, 9, 3.4), (7, 10, 3.2)):
        i.blob(("d8f070", "a8cc3c", "80a428"), x, y, r, r)
    i.box("3c5010", 9, 14, 3, 2)
    i.box("3c5010", 16, 14, 3, 2)
    i.line("3c5010", (10, 20), (12, 18), (14, 20), (16, 18), (18, 20))
    for x in (22, 25):
        i.line("d8f070", (x, 5), (x + 1, 3), (x, 1))
    return i


def hayfever():
    i = Icon("1c3a1c")
    for a in range(8):
        t = a / 8 * math.tau
        i.blob(("ffffff", "f4e8f8", "d0b4dc"), 11 + math.cos(t) * 6.2, 11 + math.sin(t) * 6.2, 3.2, 3.2)
    i.blob(("ffe870", "f8c030", "d08c18"), 11, 11, 3.8, 3.8)
    i.line("58b040", (13, 19), (15, 23), (14, 27))
    i.line("3c8430", (14, 19), (16, 23), (15, 27))
    i.blob(("8cd860", "58b040", "3c8430"), 10, 24, 3.6, 1.8, 0.4)
    for x, y in ((20, 4), (24, 7), (21, 10), (25, 13), (20, 16), (23, 19), (19, 21), (25, 24), (4, 22), (2, 3)):
        i.box("ffe058", x, y, 2, 2)
        i.box("c89020", x + 1, y + 1)
    return i


def gout():
    i = Icon("2c1c14")
    i.rows(1, 2, {"a": "ffd8b4", "b": "eCb088".lower(), "c": "b87c58", "r": "ff5038", "d": "c82c28", "o": "ff9870"},
           "   aabbbc             ",
           "   aabbbc             ",
           "   aabbbc             ",
           "   aabbbc             ",
           "   aabbbbc            ",
           "   aabbbbc            ",
           "   aabbbbbc           ",
           "  aabbbbbbbc          ",
           "  aabbbbbbbbc         ",
           " aabbbbbbbbbbc        ",
           " aabbbbbbbbbbbcc      ",
           " aabbbbbbbbbbbbbooo   ",
           " aabbbbbbbbbbbborrrro ",
           " aabbbbbbbbbbbborrrrro",
           " cabbbbbbbbbbbboarrrrd",
           "  cbbbbbbbbbbbbborrrrd",
           "  ccccbbbccccccccddddd",
           "    ccccc      cccc   ")
    i.box("fff0e0", 19, 14, 2, 1)
    for points in (((23, 10), (25, 7)), ((19, 10), (18, 6)), ((26, 14), (27, 13)), ((14, 9), (13, 6))):
        i.line("ffe050", *points)
    i.line("ff8030", (21, 9), (22, 5))
    i.line("ffe050", (21, 23), (22, 26))
    i.line("ffe050", (25, 21), (27, 24))
    return i


def dementia():
    """A brain of which pieces come off and fly away, like slots that turn empty."""
    i = Icon("0e2426")
    i.rows(1, 6, {"a": "ffc8d0", "b": "f098a8", "c": "c06478", "d": "8c4058"},
           "     aaaaa  aa         ",
           "   aabbbbcabbbb        ",
           "  abbcbbbcbbbbbb       ",
           " abbbcbbccbbcbbbb      ",
           " abccbbbcbbbcbbb       ",
           "abbbbbbcbbbccbb        ",
           "abcbbccbbbbcbbbbb      ",
           "abcbbcbbbccbbbbbc      ",
           "abbccbbbccbbbccb       ",
           "cbbbbbbbcbbbccbbbc     ",
           " cbccbbccbbbcbbbcc     ",
           " ccbccbcbbcbbbccd      ",
           "  dccbbccbbbccdd       ",
           "    dddcccccdd         ",
           "        dbbcd          ",
           "         bbc           ",
           "         dbc           ")
    for x, y, n, c in ((18, 11, 3, "f098a8"), (21, 6, 3, "c06478"), (18, 3, 2, "c06478"), (25, 9, 2, "8c4058"), (24, 2, 2, "5c3448"), (21, 15, 2, "8c4058")):
        i.box(c, x, y, n, n)
    i.rows(21, 18, {"q": "7cf0dc"}, " qqq ", "q   q", "    q", "  qq ", "  q  ", "     ", "  q  ")
    return i


ICONS = dict(covid=covid, flu=flu, noro=noro, salmonella=salmonella, pox=pox, malaria=malaria, lyme=lyme, mono=mono, tetanus=tetanus, hiv=hiv,
             rabies=rabies, plague=plague, sleeping=sleeping, hiccups=hiccups, measles=measles, migraine=migraine, vertigo=vertigo, gas=gas, hayfever=hayfever, gout=gout, dementia=dementia)

# Every box of the body with its second layer: corner of the inner one, corner of the outer one, width, height, depth.
BOXES = [((0, 0), (32, 0), 8, 8, 8), ((16, 16), (16, 32), 8, 12, 4), ((40, 16), (40, 32), 4, 12, 4), ((32, 48), (48, 48), 4, 12, 4), ((0, 16), (0, 32), 4, 12, 4), ((16, 48), (0, 48), 4, 12, 4)]


def rash(step):
    """Measles: small, close together, and running into each other from the head downwards."""
    im = Image.new("RGBA", (64, 64))
    rnd = random.Random(9)
    for inner, outer, w, h, d in BOXES:
        wide = 2 * (w + d)
        for y in range(h):
            for x in range(wide):
                if h == 8 and d <= x < d + 8 and y == 4:
                    continue
                thick = (0.10, 0.16, 0.23)[step - 1] * (1.25 - 0.5 * y / h)
                roll = rnd.random()
                if roll < thick:
                    tone = rnd.choice(("d84c44", "c83c40", "e06858")) if roll < thick * 0.7 else "e88878"
                    for ox, oy in (inner, outer):
                        im.putpixel((ox + x, oy + d + y), hex(tone)[:3] + (205 if roll < thick * 0.7 else 130,))
    return im


def boils(step):
    """The plague: dark swellings with a pale top, and grey skin around them."""
    im = Image.new("RGBA", (64, 64))
    rnd = random.Random(33)
    for inner, outer, w, h, d in BOXES:
        wide = 2 * (w + d)
        for y in range(h):
            for x in range(wide):
                if rnd.random() < 0.55:
                    for ox, oy in (inner, outer):
                        im.putpixel((ox + x, oy + d + y), (74, 84, 62, 46 + 16 * step))
        many = max(2, round(wide * h / 60))
        for n in range(many):
            x, y = rnd.randrange(wide - 2), rnd.randrange(h - 2)
            if n >= many * (0.5, 0.75, 1)[step - 1]:
                continue
            if h == 8 and d - 1 <= x < d + 8 and 2 <= y <= 4:
                y = 0 if rnd.random() < 0.5 else 5
            shape = {(0, 0): "4a2440", (1, 0): "5c2c4c", (2, 0): "3c1c34", (0, 1): "5c2c4c", (1, 1): "c8b050", (2, 1): "3c1c34", (0, 2): "3c1c34", (1, 2): "301428", (2, 2): "301428"}
            for (a, b), tone in shape.items():
                for ox, oy in (inner, outer):
                    im.putpixel((ox + x + a, oy + d + y + b), hex(tone)[:3] + (240,))
    return im


class Face:
    """What an illness does to a face. The front of the head is 8 x 8 and lies at 8, 8; eyes are in row 4 of nearly every skin."""

    def __init__(self):
        self.im = Image.new("RGBA", (64, 64))

    def dot(self, colour, alpha, *points):
        for x, y in points:
            self.im.putpixel((8 + x, 8 + y), hex(colour)[:3] + (alpha,))
        return self

    def all(self, colour, alpha, first=0):
        """Face and cheeks. @param first the row it starts in, below the hair"""
        for y in range(first, 8):
            for x in range(24):
                self.im.putpixel((x, 8 + y), hex(colour)[:3] + (alpha,))
        return self


EYES = ((1, 4), (2, 4), (5, 4), (6, 4))
FACES = {
    # Colours of the skin.
    "green": lambda: Face().all("7cb848", 92, 2).dot("4c7c2c", 130, (1, 5), (2, 5), (5, 5), (6, 5)),
    "pale": lambda: Face().all("d4dce0", 88, 2).dot("6c5c78", 135, (1, 5), (2, 5), (5, 5), (6, 5)),
    "hot": lambda: Face().all("e06848", 62, 2).dot("e84838", 130, (0, 5), (1, 5), (6, 5), (7, 5), (0, 6), (7, 6)).dot("d8f0ff", 230, (1, 2), (6, 3), (0, 4)),
    "cold": lambda: Face().all("8cb4dc", 84, 2).dot("4c6cb8", 190, (3, 6), (4, 6)).dot("e84848", 160, (3, 5), (4, 5)),
    "grey": lambda: Face().all("6c7460", 105, 2).dot("38303c", 160, (1, 5), (2, 5), (5, 5), (6, 5), (0, 4), (7, 4)),
    "tired": lambda: Face().all("b8a8c8", 46, 2).dot("5c4470", 165, (1, 5), (2, 5), (5, 5), (6, 5)).dot("241824", 120, *EYES),
    "nose": lambda: Face().dot("f03c34", 200, (3, 5), (4, 5)).dot("f07868", 130, (1, 5), (2, 5), (5, 5), (6, 5)).dot("b8e4f8", 220, (2, 6), (5, 5)),
    "foam": lambda: Face().dot("f8fcff", 245, (2, 6), (3, 6), (4, 6), (5, 6), (3, 7), (4, 7), (2, 7)).dot("d0dce4", 235, (5, 7), (1, 7)).dot("d02c28", 190, *EYES),
    # Expressions.
    "shut": lambda: Face().dot("2a1a18", 245, *EYES),
    "squint": lambda: Face().dot("2a1a18", 215, (1, 4), (6, 4)).dot("2a1a18", 150, (2, 3), (5, 3), (2, 4), (5, 4)),
    "open": lambda: Face().dot("3a0c10", 250, (3, 6), (4, 6), (3, 7), (4, 7), (2, 6), (5, 6)).dot("c04850", 250, (3, 7), (4, 7)),
    "wide": lambda: Face().dot("ffffff", 255, (1, 4), (6, 4), (1, 3), (6, 3), (2, 3), (5, 3)).dot("181014", 255, (2, 4), (5, 4)),
    "teeth": lambda: Face().dot("f8f0e0", 250, (2, 6), (3, 6), (4, 6), (5, 6)).dot("3a0c10", 250, (2, 7), (3, 7), (4, 7), (5, 7)),
    "puff": lambda: Face().dot("88c850", 220, (0, 6), (1, 6), (6, 6), (7, 6), (0, 5), (7, 5)).dot("3c5c1c", 235, (3, 6), (4, 6)),
}


def spots(step):
    """Lies over any skin. Where the jacket or the sleeves cover the body, the spots come through on top of them. @param step 1 to 3"""
    im = Image.new("RGBA", (64, 64))
    rnd = random.Random(21)
    for inner, outer, w, h, d in BOXES:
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


SIGNS = {
    "z": ("6c9cf0", "e8f2ff", ["########", "########", "     ###", "    ### ", "   ###  ", "  ###   ", "########", "########"]),
    "star": ("e09018", "fff070", ["   ##   ", "   ##   ", "########", " ###### ", "  ####  ", " ###### ", " ##  ## ", " #    # "]),
    "bolt": ("c82c20", "ffe060", ["    ### ", "   ###  ", "  ###   ", " ###### ", "   ###  ", "  ###   ", " ###    ", " #      "]),
    "what": ("187868", "90ffe8", ["  ####  ", " ##  ## ", "     ## ", "    ##  ", "   ##   ", "   ##   ", "        ", "   ##   "]),
    "fly": ("20202a", "14141a", ["##    ##", "###  ###", " ###### ", "  ####  ", "  ####  ", "  ####  ", "   ##   ", "        "]),
}


def sign(edge, fill, rows):
    """Small pictures that float in the air, twice as big and with an edge."""
    im = Image.new("RGBA", (20, 20))
    on = {(2 + x * 2 + i, 2 + y * 2 + j) for y, row in enumerate(rows) for x, ch in enumerate(row) if ch == "#" for i in (0, 1) for j in (0, 1)}
    for x, y in on:
        for i, j in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            if (x + i, y + j) not in on:
                im.putpixel((x + i, y + j), hex(edge))
    for p in on:
        im.putpixel(p, hex(fill))
    return im


def main():
    for name, (edge, fill, rows) in SIGNS.items():
        sign(edge, fill, rows).save(OUT / f"entity/sick_{name}.png")
    (OUT / "gui/sick").mkdir(parents=True, exist_ok=True)
    for name, draw in ICONS.items():
        draw().im.save(OUT / f"gui/sick/{name}.png")
    for step in (1, 2, 3):
        spots(step).save(OUT / f"entity/pox_{step}.png")
        rash(step).save(OUT / f"entity/measles_{step}.png")
        boils(step).save(OUT / f"entity/plague_{step}.png")
    for name, draw in FACES.items():
        draw().im.save(OUT / f"entity/ill_{name}.png")


if __name__ == "__main__":
    main()
