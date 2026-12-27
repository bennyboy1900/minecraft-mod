"""Paints the metal of the exoskeleton: one sheet of 16x16 tiles, from which the game cuts every face of backpack, arms and claws.

    python3 tools/make_exo.py
"""
import random
from pathlib import Path

from PIL import Image

OUT = Path(__file__).resolve().parents[1] / "src/main/resources/assets/lockout/textures/entity/exo.png"
R = random.Random(11)
sheet = Image.new("RGBA", (128, 64))


def rgb(h):
    return tuple(int(h[i:i + 2], 16) for i in (0, 2, 4))


def tile(number, paint):
    for y in range(16):
        for x in range(16):
            c = paint(x, y)
            c, noise = (c[:3], c[3]) if len(c) == 4 else (c, 0.05)
            k = 1 + R.uniform(-noise, noise)
            sheet.putpixel((number % 8 * 16 + x, number // 8 * 16 + y), tuple(min(255, int(v * k)) for v in c) + (255,))


def plate(base, light, dark, bolts=True, seam=None):
    """A sheet of metal with a bright upper and a dark lower edge, and a screw in every corner."""
    base, light, dark = rgb(base), rgb(light), rgb(dark)

    def paint(x, y):
        if bolts and (x, y) in ((2, 2), (13, 2), (2, 13), (13, 13)):
            return light
        if bolts and (x, y) in ((3, 3), (14, 3), (3, 14), (14, 14)):
            return dark
        if y == 0 or x == 0:
            return light
        if y == 15 or x == 15:
            return dark
        if seam and (y == seam or x == seam):
            return dark
        if seam and (y == seam + 1 or x == seam + 1):
            return tuple((a + b) // 2 for a, b in zip(base, light))
        return base
    return paint


def glow(middle, edge):
    a, b = rgb(middle), rgb(edge)

    def paint(x, y):
        t = min(1, max(abs(x - 7.5), abs(y - 7.5)) / 7.5) ** 1.6
        return tuple(int(p + (q - p) * t) for p, q in zip(a, b)) + (0.02,)
    return paint


# 0 dark steel, 1 armour, 2 hose, 3 ring, 4 drill, 5 cyan light, 6 warning stripes, 7 vent
tile(0, plate("2b2d38", "42455a", "191a22"))
tile(1, plate("2f5a5c", "4f8a88", "1a3538", seam=7))
tile(2, lambda x, y: rgb("33343c") if y % 4 == 0 else rgb("17181d") if y % 4 == 3 else rgb("26272e"))
tile(3, plate("7c8094", "b4b9cc", "4c4f60", bolts=False))
tile(4, lambda x, y: rgb("c3c8cf") if (x + y * 2) % 8 < 2 else rgb("8a9099") if (x + y * 2) % 8 < 5 else rgb("43474f"))
tile(5, glow("dffcff", "26c8e6"))
tile(6, lambda x, y: rgb("e8a21c") if (x + y) // 3 % 2 else rgb("1d1d22"))
tile(7, lambda x, y: rgb("0c0d12") if y % 3 == 1 else rgb("50546a") if y % 3 == 0 else rgb("2a2c38"))
# 8 claw, 9 leather straps, 10 gears, 11 orange light, 12 copper, 13 light armour, 14 soot, 15 drill tip
tile(8, plate("b0683c", "e29a62", "6e3b1f", bolts=False))
tile(9, lambda x, y: rgb("4a4d5c") if x in (1, 14) and y % 2 else rgb("23242c"))
tile(10, lambda x, y: rgb("8d91a6") if (x // 2 + y // 2) % 2 else rgb("454858"))
tile(11, glow("fff0c8", "ff8a1e"))
tile(12, plate("a86038", "d98c5c", "6b371c", bolts=False))
tile(13, plate("d5d8d2", "f4f5ef", "9a9f9c", bolts=False, seam=7))
tile(14, lambda x, y: rgb("111217"))
tile(15, lambda x, y: rgb("7ff4ea") if (x + y) % 5 < 2 else rgb("27aaa4") if (x + y) % 5 < 4 else rgb("167570"))
for n in range(16, 32):
    tile(n, plate("2b2d38", "42455a", "191a22"))
sheet.save(OUT)
print(OUT)
