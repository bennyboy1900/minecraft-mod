#!/usr/bin/env python3
"""The second skin of fat creatures: sweat, dimples, stretch marks, a navel. Four pictures in one: belly, flank, face, limb. Needs Pillow."""
import math
import random
from pathlib import Path

from PIL import Image

N = 32
OUT = Path(__file__).parent.parent / 'src/main/resources/assets/lockout/textures/entity/fat_skin.png'
rnd = random.Random(7)
sheet = Image.new('RGBA', (N * 2, N * 2))


def dot(ox, oy, x, y, c):
    if 0 <= x < N and 0 <= y < N:
        sheet.putpixel((ox + x, oy + y), c)


def dimples(ox, oy, count):
    """Cellulite: a dark pixel and a light one next to it."""
    for _ in range(count):
        x, y = rnd.randrange(N), rnd.randrange(N)
        dot(ox, oy, x, y, (96, 30, 34, 50))
        dot(ox, oy, x + 1, y, (96, 30, 34, 34))
        dot(ox, oy, x, y + 1, (255, 232, 214, 44))


def stretch(ox, oy, x, y, length, lean):
    """A thin sore line that wavers a bit."""
    for i in range(length):
        a = int(105 * math.sin(math.pi * (i + 0.7) / (length + 0.4)))
        dot(ox, oy, round(x + lean * i + 0.7 * math.sin(i * 0.9)), y + i, (150, 40, 62, a))


def sweat(ox, oy, count, top=0):
    """Drops with a glint and a wet trail."""
    for _ in range(count):
        x, y = rnd.randrange(1, N - 1), rnd.randrange(top, N - 6)
        for i in range(rnd.randrange(2, 5)):
            dot(ox, oy, x, y + i, (214, 238, 255, 60 + 14 * i))
            last = y + i
        dot(ox, oy, x, last + 1, (255, 255, 255, 215))
        dot(ox, oy, x + 1, last + 1, (190, 224, 250, 130))


def shine(ox, oy, cx, cy, rx, ry, strength):
    """Greasy light on what bulges the most."""
    for y in range(N):
        for x in range(N):
            d = ((x - cx) / rx) ** 2 + ((y - cy) / ry) ** 2
            if d < 1 and (x + y) % 2 == 0 or d < 0.45:
                dot(ox, oy, x, y, (255, 246, 226, int(strength * (1 - d) ** 0.7)))


# belly
shine(0, 0, 11, 15, 6, 3.4, 60)
shine(0, 0, 9, 6, 4, 2.4, 60)
shine(0, 0, 23, 6, 4, 2.4, 50)
dimples(0, 0, 16)
for i, side in enumerate((3, 6, 9, 28, 25, 22)):
    stretch(0, 0, side, 19 + i % 3, 7 + i % 2, 0.28 if side < 16 else -0.28)
for y in range(20, 25):
    for x in range(14, 19):
        d = math.hypot(x - 16, (y - 22) * 0.9)
        if d < 2.3:
            dot(0, 0, x, y, (52, 14, 18, int(200 - 60 * d)))
for y in range(25, 31):
    dot(0, 0, 16 + rnd.choice((-1, 0, 0, 1)), y, (46, 28, 20, 120))
sweat(0, 0, 5)
# flank
shine(N, 0, 12, 8, 8, 3, 46)
dimples(N, 0, 34)
for x in (4, 9, 15, 21, 27):
    stretch(N, 0, x, rnd.randrange(10, 18), rnd.randrange(6, 11), rnd.choice((-0.25, 0.25)))
sweat(N, 0, 4)
# face: only sweat on the forehead and greasy cheeks, it has to stay recognisable
shine(0, N, 5, 21, 4, 3, 70)
shine(0, N, 27, 21, 4, 3, 70)
sweat(0, N, 5, 0)
for x, y in ((6, 24), (25, 23), (21, 27)):
    dot(0, N, x, y, (178, 34, 40, 170))
    dot(0, N, x, y - 1, (255, 244, 190, 150))
# limb
shine(N, N, 12, 8, 5, 4, 40)
dimples(N, N, 28)
stretch(N, N, 8, 16, 8, 0.2)
stretch(N, N, 22, 5, 7, -0.2)
sweat(N, N, 3)

sheet.save(OUT)
