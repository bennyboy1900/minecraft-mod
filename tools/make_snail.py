#!/usr/bin/env python3
"""Builds the snail: a coiled shell, a soft body in slices that can ripple, a head with eyes on stalks, and its skin.

    python3 tools/make_snail.py

Writes snail.json (boxes per bone) and textures/entity/snail.png. x is left, y is up, z is ahead, 32 units are one block.
SnailView.java puts the bones together and moves them.
"""
import json
import math
import pathlib

import numpy as np
from PIL import Image

OUT = pathlib.Path(__file__).resolve().parent.parent / 'src/main/resources/assets/lockout'
SIZE = 256
# Order of the faces, also in SnailView.java
FACES = ('left', 'right', 'up', 'down', 'front', 'back')
SKIN, PALE, DEEP = (201, 172, 122), (236, 216, 172), (140, 108, 76)
SHELL = [(236, 176, 98), (206, 122, 58), (164, 82, 44), (112, 52, 36)]
BAND, CREAM = (92, 42, 34), (250, 226, 172)

rng = np.random.default_rng(7)
sheet = np.zeros((SIZE, SIZE, 4), np.uint8)
shelf = [0, 0, 0]
bones = {}


def mix(a, b, t):
    return np.asarray(a, float) * (1 - t) + np.asarray(b, float) * t


def noise(h, w, much):
    return rng.normal(0, much, (h, w, 1))


def place(img):
    h, w = img.shape[:2]
    if shelf[0] + w > SIZE:
        shelf[0], shelf[1], shelf[2] = 0, shelf[1] + shelf[2], 0
    x, y = shelf[0], shelf[1]
    assert y + h <= SIZE, 'the sheet is full'
    sheet[y:y + h, x:x + w, :3] = np.clip(img, 0, 255)
    sheet[y:y + h, x:x + w, 3] = 255
    shelf[0] += w
    shelf[2] = max(shelf[2], h)
    return [x, y, x + w, y + h]


def box(bone, at, size, paint, turn=0.0, fine=1):
    """A box around a point, turned around x. The painter gets the face and its height and width in pixels, row 0 is the upper edge.
    fine: pixels per unit"""
    sx, sy, sz = size
    uv = []
    for face in FACES:
        w, h = {'l': (sz, sy), 'r': (sz, sy), 'u': (sx, sz), 'd': (sx, sz), 'f': (sx, sy), 'b': (sx, sy)}[face[0]]
        uv += place(paint(face, max(1, round(h * fine)), max(1, round(w * fine))))
    bones.setdefault(bone, []).append([round(float(v), 4) for v in (*at, sx / 2, sy / 2, sz / 2, turn, *uv)])


def skin(low=0.0, high=1.0, spots=0.10):
    """Lighter towards the ground, darker on the back, with the net of fine wrinkles snails have."""
    def paint(face, h, w):
        up = np.linspace(high, low, h)[:, None] if face not in ('up', 'down') else np.full((h, 1), high if face == 'up' else low)
        img = np.zeros((h, w, 3))
        img[:] = mix(PALE, SKIN, 1)[None, None]
        img = img * 0 + np.asarray(PALE) * (1 - up[..., None]) + np.asarray(SKIN) * up[..., None]
        yy, xx = np.mgrid[0:h, 0:w]
        net = ((xx + yy * 2) % 5 == 0) & (rng.random((h, w)) < 0.6)
        img[net] = img[net] * 0.9
        dots = rng.random((h, w)) < spots * (0.35 + up)
        img[dots] = mix(img[dots], DEEP, 0.45)
        if face == 'up':
            # A dark line along the back.
            mid = np.abs(xx - (w - 1) / 2) < 1
            img[mid] = mix(img[mid], DEEP, 0.4)
        return img + noise(h, w, 3)
    return paint


def frill(face, h, w):
    img = np.zeros((h, w, 3)) + PALE
    img[:, ::3] = mix(PALE, SKIN, 0.75)
    return img + noise(h, w, 3)


def coil(age, ridge):
    """age: 0 at the opening, 1 in the middle of the spiral."""
    def paint(face, h, w):
        t = age * 2.4
        i = min(int(t), 2)
        base = mix(SHELL[i], SHELL[i + 1], t - i)
        img = np.zeros((h, w, 3)) + base
        yy, xx = np.mgrid[0:h, 0:w]
        if face in ('left', 'right'):
            out = 1 - (yy + 0.5) / h
            # Bright where the tube bulges, a dark seam where it touches the next turn.
            img *= (0.72 + 0.46 * np.sin(np.pi * np.clip(out * 0.9 + 0.12, 0, 1)))[..., None]
            if h >= 4:
                band = yy == int(h * 0.42)
                img[band] = mix(img[band], BAND, 0.75)
            img[h - 1] = mix(img[h - 1], BAND, 0.6)
            img[:, 0] = mix(img[:, 0], CREAM, 0.42)
            img[:, w // 2] *= 0.93
        elif face == 'up':
            # Growth lines run across, two dark bands along.
            for k in (w // 4, w - 1 - w // 4):
                img[:, k] = mix(img[:, k], BAND, 0.7)
            img[0] = mix(img[0], CREAM, 0.5)
            img[h // 2] *= 0.93
            img *= 1.06 if ridge else 1
        else:
            img *= 0.75
        return img + noise(h, w, 4)
    return paint


def plain(colour, much=3):
    return lambda face, h, w: np.zeros((h, w, 3)) + colour + noise(h, w, much)


def head(face, h, w):
    img = skin(0.25, 1, 0.08)(face, h, w)
    if face in ('left', 'right'):
        # Cheeks
        img[h - 4:h - 2, w - 4:w - 1] = mix(img[h - 4:h - 2, w - 4:w - 1], (232, 128, 104), 0.55)
    return img


def eye(face, h, w):
    img = np.zeros((h, w, 3)) + (250, 248, 238)
    img[h - 1] = (222, 214, 200)
    if face == 'front':
        # Iris with a tall pupil and a spark
        img[0:h, 1:w - 1] = (222, 142, 40)
        img[0, 1:w - 1] = (170, 92, 28)
        img[1:h - 1, w // 2 - (1 - w % 2):w // 2 + 1] = (22, 16, 20)
        img[1, 1] = (255, 255, 255)
    return img


def teeth(face, h, w):
    img = np.zeros((h, w, 3)) + (58, 14, 22)
    if face == 'front':
        # Two long fangs above, two short ones below, a tongue between them
        ivory, shade = (250, 244, 224), (214, 200, 170)
        img[h - 2:, 3:w - 3] = (178, 62, 70)
        for x in (1, w - 3):
            img[0:2, x:x + 2] = ivory
            img[2, x + (x > 1)] = shade
        for x in range(4, w - 4, 2):
            img[0, x] = ivory
        for x in (3, w - 4):
            img[h - 1, x] = ivory
    return img


# ---- body, from the tail to the chest: z from, z to, width, height
for i, (a, b, w, h) in enumerate([(-17, -13, 4, 2), (-13.5, -9.5, 6.4, 3.2), (-10, -6, 8.4, 4.2), (-6.5, -2.5, 9.6, 5), (-3, 1, 10, 5.6), (0.5, 4.5, 9.8, 6), (4, 8, 9.2, 6.4), (7.5, 11.5, 7.8, 6)]):
    box(f'foot{i}', (0, h / 2 + 0.4, 0), (w, h - 0.8, b - a), skin(0.1, 0.9))
    box(f'foot{i}', (0, 0.65 + i * 0.012, 0), (w + 2.6 - i * 0.04, 1.3, b - a + 0.05), frill)
box('neck', (0, 3.4, 1), (6.8, 9.5, 6), skin(0.1, 0.95), 0)
box('head', (0, 2.6, 2.6), (8.6, 7.2, 8), head)
box('head', (0, 6.4, 2.4), (6.6, 0.8, 6), skin(0.9, 1))
box('head', (0, 0.9, 7), (6.8, 3.4, 1.4), skin(0, 0.3, 0.04))
box('mouth', (0, 0, 0), (5.2, 2.6, 0.6), teeth, fine=2)
box('stalk', (0, 2.6, 0), (2.1, 5.8, 2.1), skin(0.6, 1))
box('tip', (0, 2.4, 0), (1.7, 5.4, 1.7), skin(0.3, 0.8, 0.03))
box('eye', (0, 0, 0), (4.4, 4.4, 4.4), eye)
box('lid', (0, 0, 0), (4.9, 1.7, 4.9), skin(0.8, 1, 0.05))
box('feeler', (0, 0, 1.4), (1.2, 1.2, 3), skin(0, 0.4, 0))

# ---- shell: a tube that gets smaller by the same factor every turn, so that each turn touches the one before
R, SHRINK, STEPS, TURNS = 12.0, 0.55, 12, 2.5
count = int(STEPS * TURNS)
for i in range(count):
    angle = 60 + i * 360 / STEPS
    r = R * SHRINK ** (i / STEPS)
    thick, mid, length = (1 - SHRINK) * r, (1 + SHRINK) / 2 * r, 2 * r * math.tan(math.pi / STEPS) + 0.1
    y, z = -math.cos(math.radians(angle)), math.sin(math.radians(angle))
    # A bit wider with every step: the spiral stands out like stairs and no two sides lie in the same place.
    wide, age = 7.6 + i * 0.1, i / (count - 1)
    box('shell', (0, y * mid, z * mid), (wide, thick, length), coil(age, False), 180 - angle)
    if i < STEPS + 3:
        # The bulge that makes the tube look round
        high = mid + thick * 0.5
        box('shell', (0, y * high, z * high), (wide - 3 - i * 0.02, 1.5, length + 0.35), coil(age, True), 180 - angle)
# The knob in the middle, a bit flatter than the last step around it
last = 2 * R * SHRINK ** TURNS + 0.4
box('shell', (0, 0, 0), (7.4 + count * 0.1, last, last), coil(0.8, False), 15)
box('shell', (0, 0, 0), (7.9 + count * 0.1, last * 0.5, last * 0.5), coil(0.3, True), 15)

Image.fromarray(sheet).save(OUT / 'textures/entity/snail.png')
(OUT / 'snail.json').write_text(json.dumps({'size': SIZE, 'bones': bones}, separators=(',', ':')) + '\n')
print(sum(map(len, bones.values())), 'boxes, sheet used up to row', shelf[1] + shelf[2])
