"""Draws the golden frame around the card of a rare event, one pixel is one pixel of the interface. Needs Pillow and numpy.

    python3 tools/make_rare_frame.py

rare_frame.png, 176x96: the whole frame around a card of 160x64 that starts at 8, 16. EventsHud cuts it apart and stretches
only the straight parts between corners, middle pieces and the two ends of the name plate.
"""
from pathlib import Path

import numpy as np
from PIL import Image

OUT = Path(__file__).resolve().parent.parent / "src/main/resources/assets/lockout/textures/gui/rare_frame.png"
W, H, X, Y, CW, CH = 176, 96, 8, 16, 160, 64
DARK, LIGHT, GOLD, SHADE = (43, 24, 6), (255, 240, 158), (255, 200, 61), (190, 120, 26)
GEM = ["..##..", ".#wo#.", "#wwoo#", "#wooo#", ".#oo#.", "..##.."]


def block(mask, x0, y0, x1, y1, on=True):
    mask[y0:y1, x0:x1] = on


def moved(mask, dx, dy):
    return np.roll(mask, (dy, dx), (0, 1))


def metal(px, mask):
    """Dark outline, light from above and from the left."""
    inner = mask & moved(mask, 1, 0) & moved(mask, -1, 0) & moved(mask, 0, 1) & moved(mask, 0, -1)
    line = mask & ~inner
    px[inner] = (*GOLD, 255)
    px[inner & (moved(line, 0, -1) | moved(line, -1, 0))] = (*SHADE, 255)
    px[inner & (moved(line, 0, 1) | moved(line, 1, 0))] = (*LIGHT, 255)
    px[line] = (*DARK, 255)


def main():
    px = np.zeros((H, W, 4), np.uint8)
    r, b, cx, cy = X + CW, Y + CH, W // 2, Y + CH // 2
    bar = np.zeros((H, W), bool)
    block(bar, X - 4, Y - 4, r + 4, b + 4)
    block(bar, X + 1, Y + 1, r - 1, b - 1, False)
    # A little wider in the middle of every side.
    for half, out in ((9, 1), (6, 2)):
        block(bar, X - 4 - out, cy - half, X, cy + half)
        block(bar, r, cy - half, r + 4 + out, cy + half)
    for half, out in ((24, 1), (16, 2), (8, 4)):
        block(bar, cx - half, b, cx + half, b + 4 + out)
    metal(px, bar)
    # Studs on the corners.
    for x in (X - 6, r - 4):
        for y in (Y - 6, b - 4):
            stud = np.zeros((H, W), bool)
            block(stud, x + 1, y, x + 9, y + 10)
            block(stud, x, y + 1, x + 10, y + 9)
            metal(px, stud)
            px[y + 4:y + 6, x + 4:x + 6] = (*DARK, 255)
            px[y + 4, x + 4] = (*SHADE, 255)
    # The plate for the words in the middle of the upper edge.
    plate = np.zeros((H, W), bool)
    block(plate, cx - 20, Y - 13, cx + 20, Y + 4)
    block(plate, cx - 22, Y - 11, cx + 22, Y + 2)
    block(plate, cx - 24, Y - 8, cx + 24, Y)
    metal(px, plate)
    hole = np.zeros((H, W), bool)
    block(hole, cx - 17, Y - 10, cx + 17, Y + 1)
    block(hole, cx - 18, Y - 9, cx + 18, Y)
    px[hole] = (*DARK, 255)
    px[hole & moved(hole, 1, 0) & moved(hole, -1, 0) & moved(hole, 0, 1) & moved(hole, 0, -1)] = (30, 26, 28, 255)
    for j, row in enumerate(GEM):
        for i, c in enumerate(row):
            if c != ".":
                px[b + j, cx - 3 + i] = {"#": (*DARK, 255), "o": (*LIGHT, 255), "w": (255, 255, 255, 255)}[c]
    Image.fromarray(px).save(OUT, optimize=True)


if __name__ == "__main__":
    main()
