#!/usr/bin/env python3
"""The neon rain of the acid rain event. Same size as the rain of the game, and it fits to itself at the top and the bottom. Needs Pillow.

    python3 tools/make_acid.py
"""
import pathlib
import random

from PIL import Image

W, H = 32, 128
r = random.Random(7)
img = Image.new("RGBA", (W, H))
px = img.load()


def dot(x, y, c, a):
    x, y = x % W, y % H
    old = px[x, y]
    if a > old[3]:
        px[x, y] = (*c, a)


for i in range(13):
    x, y, long_ = r.randrange(W), r.randrange(H), r.choice((7, 9, 12, 15, 19))
    thick = i % 4 == 0
    for k in range(long_):
        t = k / (long_ - 1)
        # Dark green at the tail, nearly white at the head.
        c = tuple(round(a + (b - a) * t) for a, b in zip((22, 200, 10), (120, 255, 40)))
        if k >= long_ - 2:
            c = (232, 255, 150)
        a = round(40 + 190 * t)
        dot(x, y + k, c, a)
        if thick and t > 0.45:
            dot(x + 1, y + k, c, a)
        if t > 0.3:
            for s in (-1, 2 if thick else 1):
                dot(x + s, y + k, (57, 255, 20), round(45 * t))
img.resize((W * 2, H * 2), Image.NEAREST).save(pathlib.Path(__file__).resolve().parent.parent / "src/main/resources/assets/lockout/textures/event/acid_rain.png")
