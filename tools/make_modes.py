#!/usr/bin/env python3
"""Draws the pixel art icons of the modes, 32 by 32 each. Needs Pillow.

A new mode needs a function here that is named like the mode. Shapes are drawn without outlines, the dark edge around
everything is added at the end.

Usage: python3 tools/make_modes.py     (run from the repository root)
"""
import pathlib
from PIL import Image, ImageDraw

OUT = pathlib.Path("src/main/resources/assets/lockout/textures/gui/mode")
INK = (20, 17, 28)
WHITE, BONE, GREY, STONE, DARK = (255, 255, 255), (232, 228, 214), (168, 172, 184), (120, 124, 138), (74, 77, 92)
GOLD, LIGHT, AMBER = (255, 200, 48), (255, 236, 140), (206, 134, 24)
RED, MAROON, PINK = (236, 64, 58), (164, 34, 40), (255, 130, 112)
GREEN, FOREST, LIME = (84, 200, 74), (40, 128, 56), (164, 240, 120)
BLUE, NAVY, SKY = (56, 140, 255), (30, 84, 190), (130, 196, 255)
PURPLE, PLUM, LILAC = (160, 84, 240), (98, 44, 170), (208, 160, 255)
TEAL, SEA = (52, 208, 196), (22, 136, 142)
WOOD, BARK, OAK = (176, 112, 58), (118, 70, 36), (214, 152, 90)

QUESTION = [".###.", "##.##", "...##", "..##.", "..##.", ".....", "..##."]


def stamp(d, rows, x, y, color, size=1):
    for j, row in enumerate(rows):
        for i, c in enumerate(row):
            if c == "#":
                d.rectangle((x + i * size, y + j * size, x + i * size + size - 1, y + j * size + size - 1), fill=color)


def lockout(d):
    """A padlock."""
    d.rectangle((10, 3, 21, 16), fill=GREY)
    d.rectangle((9, 5, 22, 16), fill=GREY)
    d.rectangle((10, 4, 12, 16), fill=WHITE)
    d.rectangle((13, 7, 18, 16), fill=(0, 0, 0, 0))
    d.rectangle((20, 6, 22, 16), fill=STONE)
    d.rectangle((5, 14, 26, 28), fill=GOLD)
    d.rectangle((5, 14, 26, 15), fill=LIGHT)
    d.rectangle((5, 14, 6, 28), fill=LIGHT)
    d.rectangle((25, 16, 26, 28), fill=AMBER)
    d.rectangle((5, 27, 26, 28), fill=AMBER)
    d.rectangle((14, 18, 17, 21), fill=INK)
    d.rectangle((15, 21, 16, 24), fill=INK)


def auction(d):
    """A gavel on its block."""
    for i in range(13):
        d.rectangle((15 + i, 13 + i, 17 + i, 15 + i), fill=WOOD if i % 4 else OAK)
    d.polygon([(4, 12), (13, 3), (20, 10), (11, 19)], fill=WOOD)
    d.polygon([(6, 12), (13, 5), (15, 7), (8, 14)], fill=OAK)
    d.line((3, 11, 12, 2), fill=GOLD, width=2)
    d.line((11, 20, 20, 11), fill=AMBER, width=2)
    d.rectangle((3, 25, 17, 28), fill=BARK)
    d.rectangle((5, 23, 15, 25), fill=WOOD)
    d.rectangle((5, 23, 15, 23), fill=OAK)


def classic(d):
    """The board with fields that are taken."""
    d.rectangle((3, 3, 28, 28), fill=DARK)
    taken = {(0, 0): (BLUE, SKY), (1, 1): (BLUE, SKY), (2, 2): (BLUE, SKY), (2, 0): (RED, PINK), (0, 1): (RED, PINK), (1, 2): (GREEN, LIME)}
    for j in range(3):
        for i in range(3):
            base, light = taken.get((i, j), (BONE, WHITE))
            x, y = 5 + i * 8, 5 + j * 8
            d.rectangle((x, y, x + 5, y + 5), fill=base)
            d.rectangle((x, y, x + 5, y), fill=light)
            d.rectangle((x, y, x, y + 5), fill=light)


def events(d):
    """Lightning out of a burst of colours."""
    d.polygon([(16, 1), (20, 8), (28, 4), (25, 12), (31, 16), (25, 20), (28, 28), (20, 25), (16, 31), (12, 25), (4, 28), (7, 20), (1, 16), (7, 12), (4, 4), (12, 8)], fill=PURPLE)
    d.ellipse((7, 7, 25, 25), fill=PLUM)
    d.polygon([(16, 1), (19, 8), (13, 8)], fill=LILAC)
    d.polygon([(4, 4), (11, 9), (8, 12)], fill=TEAL)
    d.polygon([(28, 4), (21, 9), (24, 12)], fill=PINK)
    d.polygon([(4, 28), (11, 23), (8, 20)], fill=GREEN)
    d.polygon([(28, 28), (21, 23), (24, 20)], fill=BLUE)
    d.polygon([(18, 5), (10, 17), (15, 17), (13, 27), (22, 14), (17, 14), (20, 5)], fill=GOLD)
    d.line((17, 6, 11, 16), fill=LIGHT)


def swap(d):
    """Two arrows chase each other around a skull."""
    d.rectangle((6, 3, 21, 6), fill=TEAL)
    d.rectangle((3, 5, 6, 14), fill=TEAL)
    d.rectangle((5, 3, 20, 3), fill=(150, 246, 236))
    d.polygon([(21, 0), (21, 9), (27, 4)], fill=TEAL)
    d.rectangle((10, 25, 25, 28), fill=PURPLE)
    d.rectangle((25, 17, 28, 26), fill=PURPLE)
    d.rectangle((11, 25, 25, 25), fill=LILAC)
    d.polygon([(10, 22), (10, 31), (4, 27)], fill=PURPLE)
    d.rectangle((10, 10, 21, 18), fill=BONE)
    d.rectangle((12, 19, 19, 21), fill=BONE)
    d.rectangle((10, 10, 21, 11), fill=WHITE)
    d.rectangle((12, 13, 14, 16), fill=INK)
    d.rectangle((17, 13, 19, 16), fill=INK)
    d.rectangle((15, 17, 16, 18), fill=STONE)
    for x in (13, 16, 18):
        d.point((x, 21), fill=STONE)


def market(d):
    """Coins and a price that climbs."""
    for x, y, count in ((3, 28, 3), (12, 28, 5), (21, 28, 7)):
        for i in range(count):
            top = y - 2 - i * 3
            d.rectangle((x, top, x + 7, top + 2), fill=GOLD)
            d.rectangle((x, top, x + 7, top), fill=LIGHT)
            d.rectangle((x + 6, top + 1, x + 7, top + 2), fill=AMBER)
            d.rectangle((x, top + 2, x + 7, top + 2), fill=AMBER)
    for a, b in (((2, 14), (9, 9)), ((9, 9), (13, 11)), ((13, 11), (18, 4))):
        d.line((*a, *b), fill=GREEN, width=3)
    d.polygon([(14, 1), (22, 1), (22, 9)], fill=GREEN)
    d.line((15, 1, 21, 1), fill=LIME)


def force(d):
    """An arrow right in the middle of the target."""
    for r, c in ((13, RED), (10, BONE), (7, RED), (4, BONE), (1, MAROON)):
        d.ellipse((15 - r, 17 - r, 15 + r, 17 + r), fill=c)
    d.arc((2, 4, 28, 30), 120, 180, fill=PINK, width=1)
    d.line((15, 17, 25, 7), fill=BARK, width=2)
    d.polygon([(23, 8), (23, 4), (27, 0), (27, 4), (31, 4), (27, 8)], fill=BLUE)
    d.polygon([(23, 8), (23, 4), (27, 0), (27, 4)], fill=SKY)


def pillars(d):
    """A lucky block on the highest pillar."""
    for x, top, w in ((2, 19, 6), (12, 14, 8), (24, 22, 6)):
        d.rectangle((x, top, x + w - 1, 29), fill=STONE)
        d.rectangle((x, top, x + 1, 29), fill=GREY)
        d.rectangle((x + w - 2, top, x + w - 1, 29), fill=DARK)
        d.rectangle((x - 1, top, x + w, top + 2), fill=GREEN)
        d.rectangle((x - 1, top, x + w, top), fill=LIME)
        for y in range(top + 6, 30, 4):
            d.line((x, y, x + w - 1, y), fill=DARK)
    d.rectangle((10, 1, 21, 12), fill=GOLD)
    d.rectangle((10, 1, 21, 1), fill=LIGHT)
    d.rectangle((10, 1, 10, 12), fill=LIGHT)
    d.rectangle((21, 2, 21, 12), fill=AMBER)
    d.rectangle((10, 12, 21, 12), fill=AMBER)
    stamp(d, QUESTION, 14, 3, WHITE)
    d.point((14, 4), fill=WHITE)
    d.rectangle((3, 14, 5, 17), fill=RED)
    d.rectangle((25, 17, 27, 20), fill=BLUE)


def quiz(d):
    """A question from the stage."""
    d.rectangle((4, 2, 27, 23), fill=BLUE)
    d.rectangle((2, 4, 29, 21), fill=BLUE)
    d.polygon([(7, 22), (7, 30), (15, 23)], fill=BLUE)
    d.rectangle((4, 2, 27, 3), fill=SKY)
    d.rectangle((2, 4, 3, 20), fill=SKY)
    d.rectangle((28, 5, 29, 21), fill=NAVY)
    d.rectangle((5, 22, 27, 23), fill=NAVY)
    stamp(d, QUESTION, 11, 6, AMBER, 2)
    stamp(d, QUESTION, 11, 5, GOLD, 2)


def outlined(draw):
    image = Image.new("RGBA", (32, 32), (0, 0, 0, 0))
    draw(ImageDraw.Draw(image))
    result = image.copy()
    for y in range(32):
        for x in range(32):
            if image.getpixel((x, y))[3]:
                continue
            around = ((x + i, y + j) for i, j in ((1, 0), (-1, 0), (0, 1), (0, -1)))
            if any(0 <= a < 32 and 0 <= b < 32 and image.getpixel((a, b))[3] for a, b in around):
                result.putpixel((x, y), (*INK, 255))
    return result


if __name__ == "__main__":
    OUT.mkdir(parents=True, exist_ok=True)
    for draw in (lockout, auction, classic, events, swap, market, force, pillars, quiz):
        outlined(draw).save(OUT / (draw.__name__ + ".png"))
