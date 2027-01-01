"""Paints the crepe paper of the pinata onto the llama of the game: a rainbow from the ears to the feet, with a fringe under every stripe.

Usage: python3 tools/make_pinata.py
"""
import os
from PIL import Image

OUT = os.path.dirname(os.path.abspath(__file__)) + '/../src/main/resources/assets/lockout/textures/entity/pinata.png'
# The colours of wool, from top to bottom.
RAINBOW = ['E8434A', 'F58A2E', 'FBD13A', '7CC93B', '39B7C9', '4468D8', '9A45C4', 'EE7FB4']
BAND = 3  # pixels per stripe
TOP = -12  # where the ears end

img = Image.new('RGBA', (128, 64), (0, 0, 0, 0))


def rgb(h):
    return tuple(int(h[i:i + 2], 16) for i in (0, 2, 4))


def mix(a, b, t):
    return tuple(round(x + (y - x) * t) for x, y in zip(a, b))


def paper(y, across):
    """Colour at a height of the model. Each stripe is lit at the top and ends in short strips."""
    row = int(y - TOP)
    color = rgb(RAINBOW[row // BAND % len(RAINBOW)])
    line = row % BAND
    if line == 0:
        return mix(color, (255, 255, 255), 0.28 if across % 3 else 0.14)
    if line == BAND - 1:
        return mix(color, (30, 10, 50), 0.34 if across % 2 else 0.1)
    return mix(color, (255, 255, 255) if across % 4 == 1 else (30, 10, 50), 0.06)


def put(x, y, color):
    img.putpixel((int(x), int(y)), color + (255,))


def upright(u, v, w, h, d, top):
    """A box that stands the way it is drawn."""
    for i in range(2 * (w + d)):
        for j in range(h):
            put(u + i, v + d + j, paper(top + j, i))
    for i in range(w):
        for j in range(d):
            put(u + d + i, v + j, paper(top, i + j))
            put(u + d + w + i, v + j, mix(paper(top + h - 1, i), (30, 10, 50), 0.15))


upright(0, 0, 4, 4, 9, -7)  # snout
upright(0, 14, 8, 18, 6, -9)  # neck and head
upright(17, 0, 3, 3, 2, -12)  # ears
upright(29, 29, 4, 14, 4, 10)  # legs

# The body lies on its belly: what is its depth in the picture is its height in the world.
u, v, w, h, d = 29, 0, 12, 18, 10
for j in range(h):
    for i in range(d):
        put(u + i, v + d + j, paper(2 + i, j))
        put(u + d + w + i, v + d + j, paper(11 - i, j))
    for i in range(w):
        put(u + d + i, v + d + j, mix(paper(11, i + j), (30, 10, 50), 0.15))
        put(u + 2 * d + w + i, v + d + j, paper(2 + j % BAND, i))
for i in range(w):
    for j in range(d):
        put(u + d + i, v + j, paper(2 + j, i))
        put(u + d + w + i, v + j, paper(2 + j, i))

# Gold paper around the neck and the hooves, and a face that looks forward to what is coming.
GOLD = rgb('FFD957')
for i in range(28):
    put(i, 14 + 6 + 14, mix(GOLD, (160, 90, 10), 0.25 if i % 2 else 0))
    put(i, 14 + 6 + 15, mix(GOLD, (160, 90, 10), 0.5 if i % 2 else 0.2))
for i in range(16):
    put(29 + i, 29 + 4 + 12, mix(GOLD, (160, 90, 10), 0.25 if i % 2 else 0))
    put(29 + i, 29 + 4 + 13, mix(GOLD, (160, 90, 10), 0.45))
DARK, WHITE = (32, 20, 36), (250, 250, 250)
for x in (7, 12):  # eyes on the front of the head, left and right of the snout
    put(x - 1, 22, WHITE), put(x, 22, DARK), put(x - 1, 23, WHITE), put(x, 23, DARK)
for i in range(4):  # a light muzzle with nostrils and a mouth
    for j in range(4):
        put(9 + i, 9 + j, mix((255, 246, 232), (200, 160, 130), 0.15 * (j % 2)))
put(9, 10, DARK), put(12, 10, DARK), put(10, 12, DARK), put(11, 12, DARK)
img.save(OUT)
