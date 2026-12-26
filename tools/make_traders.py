"""Paints the two men with something to sell: the one at the döner spit and the one with the boot full of firecrackers. Drawn here, nobody else's skins are used.

    python3 tools/make_traders.py
"""
import importlib.util
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
spec = importlib.util.spec_from_file_location("skins", ROOT / "tools/quiz/make_skins.py")
skins = importlib.util.module_from_spec(spec)
spec.loader.exec_module(skins)
rgb, shade = skins.rgb, skins.shade
OUT = ROOT / "src/main/resources/assets/lockout/textures/entity"
AROUND = ("right", "front", "left", "back")


def art(s, limb, side, rows, key, y=0, layer=0):
    for j, row in enumerate(rows):
        for i, c in enumerate(row):
            if c in key:
                s.dot(limb, side, i, y + j, key[c], layer)


def doenermann():
    s = skins.Skin(31)
    skin, hair, white, red, dark = rgb("cf9a70"), rgb("241a14"), rgb("f3f1ec"), rgb("c4242c"), rgb("8d161d")
    s.wrap("head", skin, noise=0.02)
    key = {"b": hair, "w": (248, 248, 248), "e": rgb("3b2415"), "n": shade(skin, 0.86), "m": hair, "s": shade(skin, 0.82), "t": rgb("a5564a"), "g": shade(hair, 1.6)}
    # Big moustache with ends that point up.
    art(s, "head", "front", [".bb..bb.", ".we..ew.", "mssnnssm", "gmmmmmmg", "..sttss."], key, 3)
    for side in ("right", "left", "back"):
        s.fill("head", side, hair, 2, 6 if side == "back" else 5)
    for side, x in (("right", 7), ("left", 0)):
        s.dot("head", side, x, 4, skin), s.dot("head", side, x, 3, hair)
    # A small paper cap in red and white.
    s.fill("head", "top", white, layer=1, noise=0.02)
    for side in AROUND:
        for x in range(8):
            for y in range(3):
                s.dot("head", side, x, y, shade(red if y == 2 or x % 2 == 0 else white, 1.02 - 0.03 * y), 1)
    # White shirt, sleeves rolled up.
    s.wrap("body", white, noise=0.02)
    for arm in ("right_arm", "left_arm"):
        s.wrap(arm, skin, noise=0.02)
        s.wrap(arm, white, 0, 5, noise=0.02)
        for side in AROUND:
            for x in range(4):
                s.dot(arm, side, x, 5, shade(white, 0.86))
                if (x + len(side)) % 3 == 0:
                    s.dot(arm, side, x, 7, shade(hair, 1.9))
    for x in range(4):
        s.dot("left_arm", "left", x, 9, rgb("d9b040") if x in (1, 2) else rgb("9a7a28"))
    # Red apron with a spit on it. Not every spot comes off in the wash.
    for y in range(2, 12):
        for x in range(8):
            if y >= 4 or x in (1, 2, 3, 4, 5, 6):
                s.dot("body", "front", x, y, shade(red, 1.05 - 0.012 * y + s.random.uniform(-0.03, 0.03)), 1)
    for x in (1, 6):
        s.dot("body", "front", x, 0, red, 1), s.dot("body", "front", x, 1, red, 1), s.dot("body", "back", x, 0, red, 1)
        for y in range(1, 5):
            s.dot("body", "back", x, y, red, 1)
    for side in ("right", "left", "back"):
        for x in range(8):
            s.dot("body", side, x, 7, dark, 1)
    art(s, "body", "front", ["...gg...", "..wbbw..", "..bwbb..", "...bb...", "...gg..."], {"g": rgb("e6e6e6"), "b": rgb("8a4b22"), "w": rgb("c98148")}, 5, 1)
    for x, y, c in ((1, 10, "f0ead2"), (6, 8, "e8581e"), (5, 11, "9fc25a"), (1, 6, "e8581e")):
        s.dot("body", "front", x, y, rgb(c), 1)
    jeans = rgb("2b3140")
    for leg in ("right_leg", "left_leg"):
        s.wrap(leg, jeans, noise=0.05)
        for x in range(4):
            for y in range(0, 4):
                s.dot(leg, "front", x, y, shade(red, 0.98 - 0.02 * y), 1)
            for side in AROUND:
                s.dot(leg, side, x, 10, rgb("e8e8e6")), s.dot(leg, side, x, 11, rgb("c9c9c6"))
        s.fill(leg, "bottom", rgb("5b5b58"))
    s.image.save(OUT / "doenermann.png")


def dealer():
    s = skins.Skin(47)
    skin, hair, coat, stripe, grey = rgb("e0ae88"), rgb("2a1d16"), rgb("17181c"), rgb("f2f2f2"), rgb("8c9097")
    s.wrap("head", skin, noise=0.02)
    # Sunglasses at midnight, and a grin.
    key = {"k": rgb("0d0d10"), "l": rgb("4b5a78"), "n": shade(skin, 0.86), "t": (250, 250, 250), "g": rgb("f2c230"), "h": hair, "b": hair}
    art(s, "head", "front", [".bb..bb.", "kkkkkkkk", ".lk..lk.", "h..nn..h", "hhttgthh", ".hhhhhh."], key, 2)
    for side, x in (("right", 7), ("left", 0)):
        for y in (5, 6):
            s.dot("head", side, x, y, hair)
        for i in range(4):
            s.dot("head", side, x - i if x else i, 3, rgb("0d0d10"))
    for side in ("right", "left", "back"):
        s.fill("head", side, shade(skin, 0.8), 2, 4)
        s.fill("head", side, hair, 0, 3)
    # Flat cap, worn backwards.
    s.fill("head", "top", rgb("b3202a"), layer=1, noise=0.04)
    for side in AROUND:
        for x in range(8):
            for y in range(2):
                s.dot("head", side, x, y, shade(rgb("b3202a"), 1 - 0.08 * y), 1)
    for x in range(2, 6):
        s.dot("head", "front", x, 1, skin, 1)
        s.dot("head", "back", x, 2, rgb("7d141c"), 1)
    # Black track suit with three white stripes, a gold chain, and a belt bag for the money.
    s.wrap("body", coat, noise=0.06)
    for y in range(12):
        s.dot("body", "front", 3, y, grey)
    art(s, "body", "front", ["..swws..", "..gwwg..", "...gg...", "...gy..."], {"s": skin, "w": rgb("e9e9e9"), "g": rgb("e8b422"), "y": rgb("ffe27a")})
    art(s, "body", "front", ["rrrrrrrr", ".bbbbbb.", ".bzzzzb.", ".bbbbbb."], {"r": rgb("3c6e2f"), "b": rgb("4a8a3a"), "z": rgb("d9c25a")}, 8, 1)
    for side in ("right", "left", "back"):
        for x in range(8):
            s.dot("body", side, x, 8, rgb("3c6e2f"), 1)
    for limb, end in (("right_arm", 10), ("left_arm", 10), ("right_leg", 10), ("left_leg", 10)):
        s.wrap(limb, skin if "arm" in limb else stripe, noise=0.02)
        s.wrap(limb, coat, 0, end, noise=0.06)
        outside = limb.split("_")[0]
        for y in range(end):
            for x in (0, 2) if "leg" in limb else (0, 2, 3):
                s.dot(limb, outside, x, y, stripe if x != 3 else coat)
    for x in range(4):
        s.dot("right_arm", "right", x, 10, rgb("e8b422")), s.dot("right_arm", "front", x, 10, rgb("e8b422"))
        for leg in ("right_leg", "left_leg"):
            for side in AROUND:
                s.dot(leg, side, x, 11, rgb("cfcfcf"))
    for leg in ("right_leg", "left_leg"):
        s.fill(leg, "bottom", rgb("77777a"))
    s.image.save(OUT / "boeller_dealer.png")


doenermann()
dealer()
