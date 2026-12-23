#!/usr/bin/env python3
"""Draws the name of the mod and its mascot, a TNT block on its way to a party. Needs Pillow.

Usage: python3 tools/make_logo.py     (run from the repository root)
"""
import pathlib
from PIL import Image

OUT = pathlib.Path("src/main/resources/assets/lockout")
INK = (22, 18, 30, 255)
RED, YELLOW, BLUE, GREEN, PURPLE = (236, 64, 58), (255, 200, 48), (56, 152, 255), (92, 206, 74), (184, 92, 246)

GLYPHS = {
    "R": "######. ####### ##...## ##...## ######. #####.. ##.###. ##..### ##...##",
    "A": ".#####. ####### ##...## ##...## ####### ####### ##...## ##...## ##...##",
    "M": "##.....## ###...### ####.#### ######### ##.###.## ##..#..## ##.....## ##.....## ##.....##",
    "B": "######. ####### ##...## ######. ######. ##...## ##...## ####### ######.",
    "Z": "####### ####### ....### ...###. ..###.. .###... ###.... ####### #######",
}

# r and d: red and its shadow, w: paper band, k: ink, y b g p: hat and confetti, l: light red
MASCOT = """
................................
...............yy...............
......b.......yyyy........g.....
......bb.......yy........gg.....
...............pp...............
..............pppp..............
...r..........ybby..............
.............yybbyy.......y.....
.............pppppp......yy.....
............pppppppp............
............bbyybbyy............
...p.......bbyybbyybb...........
...pp......pppppppppp......b....
..........pppppppppppp..........
.....lllllllllllllllllllll......
.....lrrdrrrdrrrdrrrdrrrdd......
.....lrrdrrrdrrrdrrrdrrrdd......
.....lrrdrrrdrrrdrrrdrrrdd......
.....wwwwwwwwwwwwwwwwwwwwv......
.....wwwkkwwwwwwwwwwkkwwwv..r...
.....wwkkkkwwwwwwwwkkkkwwv......
..g..wwkwkkwwwwwwwwkwkkwwv......
..gg.wwkkkkwwwwwwwwkkkkwwv......
.....wwwkkwwkkkkkkwwkkwwwv......
.....woowwwwkrrrrkwwwwoowv...p..
.....woowwwwwkrrkwwwwwoowv......
.....wwwwwwwwwkkwwwwwwwwwv......
.....lrrdrrrdrrrdrrrdrrrdd......
.....lrrdrrrdrrrdrrrdrrrdd......
.....lrrdrrrdrrrdrrrdrrrdd......
.....ddddddddddddddddddddd......
................................
""".strip().split("\n")
COLORS = {"r": RED, "d": (164, 34, 40), "l": (255, 122, 104), "w": (246, 238, 220), "v": (208, 194, 170), "k": INK[:3],
          "o": (255, 158, 150), "y": YELLOW, "b": BLUE, "g": GREEN, "p": PURPLE}


def shade(color, factor):
    target = 255 if factor > 0 else 0
    return tuple(round(c + (target - c) * abs(factor)) for c in color) + (255,)


def outline(image):
    """One pixel of ink around everything, corners included."""
    result = Image.new("RGBA", image.size)
    solid = Image.new("RGBA", image.size, INK)
    mask = image.getchannel("A")
    for dx in (-1, 0, 1):
        for dy in (-1, 0, 1):
            result.paste(solid, (dx, dy), mask)
    result.alpha_composite(image)
    return result


def letter(char, color):
    rows = GLYPHS[char].split()
    image = Image.new("RGBA", (len(rows[0]), len(rows) + 3))
    solid = lambda x, y: 0 <= y < len(rows) and 0 <= x < len(rows[0]) and rows[y][x] == "#"
    for y in range(len(rows)):
        for x in range(len(rows[0])):
            if not solid(x, y):
                continue
            for depth in range(1, 4):
                image.putpixel((x, y + depth), shade(color, -0.45 - 0.08 * (depth == 3)))
    for y in range(len(rows)):
        for x in range(len(rows[0])):
            if solid(x, y):
                light = 0.55 if not solid(x, y - 1) else 0.16 - 0.045 * y
                image.putpixel((x, y), shade(color, light))
    return image


def word(text, colors, hops):
    image = Image.new("RGBA", (60, 18))
    x = 2
    for char, color, hop in zip(text, colors, hops):
        glyph = letter(char, color)
        image.alpha_composite(glyph, (x, 3 + hop))
        x += glyph.width + 2
    return outline(image).crop((0, 0, x + 1, 18))


def mascot():
    image = Image.new("RGBA", (32, 32))
    for y, row in enumerate(MASCOT):
        for x, char in enumerate(row[:32]):
            if char != ".":
                image.putpixel((x, y), COLORS[char] + (255,))
    return image


def logo():
    top = word("RAMBA", (RED, YELLOW, BLUE, GREEN, PURPLE), (1, -1, 0, 1, -1))
    below = word("ZAMBA", (PURPLE, GREEN, RED, YELLOW, BLUE), (-1, 1, 0, -1, 1))
    image = Image.new("RGBA", (96, 34))
    image.alpha_composite(outline(mascot()), (0, 1))
    image.alpha_composite(top, (32, 0))
    image.alpha_composite(below, (34, 16))
    return image.crop(image.getbbox())


def icon():
    image = Image.new("RGBA", (32, 32))
    for y in range(32):
        for x in range(32):
            if (x in (0, 31)) + (y in (0, 31)) < 2:
                image.putpixel((x, y), shade((62, 40, 104), -0.5 * (abs(x - 15.5) + abs(y - 15.5)) / 31))
    image.alpha_composite(outline(mascot()))
    return image


def save(image, path, scale):
    path.parent.mkdir(parents=True, exist_ok=True)
    image.resize((image.width * scale, image.height * scale), Image.NEAREST).save(path)


if __name__ == "__main__":
    save(icon(), OUT / "icon.png", 8)
    save(logo(), OUT / "textures/gui/logo.png", 4)
