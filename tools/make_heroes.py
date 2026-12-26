"""Draws the superheroes: skins, capes, the order in which each skin grows over the old one, and the edge of the screen.

    python3 tools/make_heroes.py

The skins are ordinary Minecraft skins (64x64). Every one of them may be replaced by any other skin with the same file name;
whoever does that should not run this script again, or only with the names of the others: make_heroes.py spider hulk
"""
import math
import pathlib
import sys

import numpy as np
from PIL import Image

ROOT = pathlib.Path(__file__).resolve().parent.parent
SKINS = ROOT / "src/main/resources/assets/lockout/textures/entity/hero"
EDGES = ROOT / "src/main/resources/assets/lockout/textures/gui/hero"
# top left corner of the unfolded box, width, height, depth
PARTS = {"head": (0, 0, 8, 8, 8), "body": (16, 16, 8, 12, 4), "right_arm": (40, 16, 4, 12, 4), "right_leg": (0, 16, 4, 12, 4),
         "left_leg": (16, 48, 4, 12, 4), "left_arm": (32, 48, 4, 12, 4)}
OVER = {"head": (32, 0), "body": (16, 32), "right_arm": (40, 32), "right_leg": (0, 32), "left_leg": (0, 48), "left_arm": (48, 48)}
LIGHT = {"top": 1.1, "front": 1.0, "back": 0.93, "right": 0.88, "left": 0.88, "bottom": 0.68}


def face(part, name, over=False):
    x, y, w, h, d = PARTS[part]
    if over:
        x, y = OVER[part]
    return {"top": (x + d, y, w, d), "bottom": (x + d + w, y, w, d), "right": (x, y + d, d, h), "front": (x + d, y + d, w, h),
            "left": (x + d + w, y + d, d, h), "back": (x + 2 * d + w, y + d, w, h)}[name]


class Skin:
    def __init__(self, seed):
        self.px = np.zeros((64, 64, 4), dtype=np.float32)
        self.random = np.random.default_rng(seed)

    def fill(self, part, color, faces=("top", "bottom", "right", "front", "left", "back"), rows=None, over=False, noise=7, soft=0.22):
        """One colour with the light and shade of cloth. rows: only from this row to that one."""
        for name in faces:
            x, y, w, h = face(part, name, over)
            a, b = rows if rows and name not in ("top", "bottom") else (0, h)
            for j in range(max(0, a), min(h, b)):
                for i in range(w):
                    side = abs((i + 0.5) / w - 0.5) * 2
                    light = LIGHT[name] * (1.06 - soft * side * side) * (1.05 - 0.16 * j / h if name not in ("top", "bottom") else 1)
                    self.px[y + j, x + i] = [*(np.array(color) * light + self.random.normal(0, noise)), 255]

    def paint(self, part, name, rows, colors, over=False, at=(0, 0)):
        x, y, w, h = face(part, name, over)
        for j, row in enumerate(rows):
            for i, c in enumerate(row):
                if c in ". " or i + at[0] >= w or j + at[1] >= h:
                    continue
                color = colors[c]
                self.px[y + j + at[1], x + i + at[0]] = [*(np.array(color[:3]) * LIGHT[name] + self.random.normal(0, 3)), 255]

    def around(self, part, row, color, over=False, high=1):
        for name in ("right", "front", "left", "back"):
            x, y, w, h = face(part, name, over)
            for j in range(row, row + high):
                for i in range(w):
                    self.px[y + j, x + i] = [*(np.array(color) * LIGHT[name] + self.random.normal(0, 4)), 255]

    def save(self, name):
        SKINS.mkdir(parents=True, exist_ok=True)
        Image.fromarray(np.clip(self.px, 0, 255).astype(np.uint8), "RGBA").save(SKINS / f"{name}.png")


ARMS, LEGS = ("right_arm", "left_arm"), ("right_leg", "left_leg")
SIDES = ("right", "front", "left", "back")


def spider():
    s = Skin(1)
    red, blue, dark, web, white = (205, 30, 36), (30, 58, 150), (14, 12, 18), (120, 12, 20), (238, 244, 250)
    c = {"R": red, "r": web, "K": dark, "W": white, "B": blue, "w": (200, 214, 230), "b": (20, 40, 112)}
    s.fill("head", red)
    for name in ("right", "left", "back", "top"):
        s.paint("head", name, ["r..r...r", "..r..r..", "r...r..r", ".r....r.", "...rr...", "r.r..r.r", "..r..r..", "r..rr..r"], c)
    s.paint("head", "front", ["r.R..R.r", ".r.rr.r.", "R.r..r.R", "KK.rr.KK", "KWK..KWK", "KWWKKWWK", ".KwK.wK.".replace(".w", "Kw"), "r.K..K.r"], c)
    s.paint("head", "front", ["........", "........", "........", "........", ".W....W.", ".WW..WW."], c, over=True)
    s.fill("body", blue)
    s.paint("body", "front", ["RRrRRrRR", "RrRKKRrR", "RRKRRKRR", "BRRKKRRB", "BRKKKKRB", "BRRKKRRB", "BRKRRKRB", "BBRrrRBB", "BBRRRRBB", "BBrRRrBB", "RRRrrRRR", "RrRRRRrR"], c)
    s.paint("body", "back", ["RrRRRRrR", "BRrRRrRB", "BKRRRRKB", "BRKRRKRB", "BBRKKRBB", "BRKRRKRB", "BKBRRBKB", "BBBRRBBB", "BBBRRBBB", "BBBrrBBB", "RRRRRRRR", "rRRrrRRr"], c)
    s.fill("body", red, ("top",))
    for p in ("right", "left"):
        s.paint("body", p, ["RRRR", "BRRB", "BBBB", "BbBB", "BBBB", "BBbB", "BBBB", "BbBB", "BBBB", "BBBB", "RRRR", "rRrR"], c)
    for arm in ARMS:
        s.fill(arm, red)
        for n in SIDES:
            s.paint(arm, n, ["r..r", ".rr.", "R..R", "BRRB", "BBBB", "BBBB", "BRRB", "Rr.R", ".Rr.", "r..r", ".rr.", "r..r"], c)
    for leg in LEGS:
        s.fill(leg, blue)
        for n in SIDES:
            s.paint(leg, n, ["....", ".b..", "....", "..b.", "....", ".b..", "RRRR", "r.Rr", ".rr.", "R..R", "r.r.", ".R.r"], {**c, ".": blue})
            s.around(leg, 7, red)
        s.fill(leg, red, rows=(7, 12))
        for n in SIDES:
            s.paint(leg, n, ["r..r", ".rr.", "....", "r..r", ".rr."], c, at=(0, 7))
        s.fill(leg, red, ("bottom",))
    s.save("spider")


def iron():
    s = Skin(2)
    red, gold, dark, glow, steel = (168, 26, 30), (222, 168, 56), (70, 12, 18), (190, 246, 255), (92, 94, 104)
    c = {"R": red, "G": gold, "K": dark, "W": glow, "S": steel, "g": (170, 118, 32), "L": (206, 52, 48), "C": (110, 220, 255)}
    s.fill("head", red)
    s.paint("head", "front", ["RRKRRKRR", "RKGGGGKR", "KGGGGGGK", "KGGGGGGK", "KWWggWWK", "KGGGGGGK", "KGgKKgGK", "RKGGGGKR"], c)
    s.paint("head", "front", ["........", "........", "GG....GG", "........", "........"], c, over=True)
    for n in ("right", "left"):
        s.paint("head", n, ["RRRRRRRR", "RRRLRRRR", "RKKKKKRR", "RKRRRKRR", "RKRSRKRR", "RKRRRKRR", "RKKKKKRR", "RRRRRRRK"], c)
    s.paint("head", "back", ["RRKRRKRR", "RRKRRKRR", "RRKRRKRR", "RKRRRRKR", "RKRRRRKR", "RRKKKKRR", "RRRGGRRR", "KKKKKKKK"], c)
    s.fill("body", red)
    s.paint("body", "front", ["RRRKKRRR", "RLRCCRLR", "RRCWWCRR", "RRCWWCRR", "KRRCCRRK", "GKRRRRKG", "GGKRRKGG", "gGKRRKGg", "RKKKKKKR", "RRGGGGRR", "KRRGGRRK", "SKKKKKKS"], c)
    s.paint("body", "front", ["........", "...WW...", "..W..W..", "..W..W..", "...WW..."], c, over=True)
    s.paint("body", "back", ["RRKKKKRR", "RKSSSSKR", "RKSRRSKR", "RKSRRSKR", "RKSSSSKR", "RRKKKKRR", "GRRKKRRG", "GGRRRRGG", "RKKKKKKR", "RRRGGRRR", "KRRRRRRK", "SKKKKKKS"], c)
    for n in ("right", "left"):
        s.paint("body", n, ["RRRR", "RKKR", "KSSK", "KSSK", "RKKR", "GRRG", "GGGG", "gGGg", "KKKK", "RGGR", "RRRR", "KKKK"], c)
    for arm in ARMS:
        s.fill(arm, red)
        for n in SIDES:
            s.paint(arm, n, ["RLRR", "RRRR", "KRRK", "GGGG", "GgGG", "GGGg", "KKKK", "RLRR", "RRRR", "RSSR", "KKKK", "RRRR"], c)
        s.fill(arm, red, ("bottom",))
        s.paint(arm, "bottom", ["KKKK", "KWWK", "KWWK", "KKKK"], c)
    for leg in LEGS:
        s.fill(leg, red)
        for n in SIDES:
            s.paint(leg, n, ["GGGG", "GgGG", "GGgG", "GGGG", "KKKK", "KGGK", "RRRR", "RLRR", "RRLR", "KRRK", "RRRR", "KSSK"], c)
        s.paint(leg, "bottom", ["KKKK", "KWWK", "KWWK", "KKKK"], c)
    s.save("iron")


def hulk():
    s = Skin(3)
    skin, shade, deep, hair, pants = (92, 158, 66), (66, 124, 48), (44, 92, 34), (24, 26, 22), (88, 62, 132)
    c = {"G": skin, "g": shade, "d": deep, "H": hair, "W": (232, 238, 220), "E": (20, 60, 20), "P": pants, "p": (62, 42, 100), "L": (122, 190, 88), "T": (240, 236, 220), "M": (60, 24, 24), "y": (196, 240, 90)}
    s.fill("head", skin, noise=5)
    s.fill("head", hair, ("top",), noise=9)
    s.paint("head", "front", ["HHHHHHHH", "HHGHHGHH", "HGGGGGGH", "ddddGddd".replace("Gd", "gd"), "GWydGyWG".replace("dG", "gg"), "GGgGGgGG", "gMTTTTMg", "GgMMMMgG"], c)
    s.paint("head", "right", ["HHHHHHHH", "HHHHHHHH", "HHHHHGHG", "HHHHGGGG", "HHGgGGGG", "HGGGGGgG", "gGGGGGGg", "GGGGgggG"], c)
    s.paint("head", "left", ["HHHHHHHH", "HHHHHHHH", "GHGHHHHH", "GGGGHHHH", "GGGGgGHH", "GgGGGGGH", "gGGGGGGg", "GgggGGGG"], c)
    s.paint("head", "back", ["HHHHHHHH"] * 5 + ["HHGHHGHH", "GgGGGGgG", "GGggggGG"], c)
    s.paint("head", "top", ["HHHHHHHH"] * 8, c, over=True)
    for n in SIDES:
        s.paint("head", n, ["HHHHHHHH", "H.H..H.H" if n == "front" else "HHHHHHHH"], c, over=True)
    s.fill("body", skin, noise=5)
    s.paint("body", "front", ["GGLggLGG", "GLLGgLLG", "LLLGgLLL", "GLGGgGLG", "gdddddgg".replace("gg", "dg"), "GLGddGLG", "gGLggLGg", "GddGgddG", "gGLggLGg", "PGdggdGP", "PPPPPPPP", "pPPppPPp"], c)
    s.paint("body", "back", ["GLGggGLG", "LLGddGLL", "GLLggLLG", "gGLddLGg", "GgGggGgG", "GLGddGLG", "gGLggLGg", "GGGddGGG", "gGgGGgGg", "PPgggGPP", "PPPPPPPP", "pPPppPPp"], c)
    for n in ("right", "left"):
        s.paint("body", n, ["GLLG", "GGGG", "gLLg", "GggG", "dGGd", "GddG", "gGGg", "GddG", "gGGg", "PGGP", "PPPP", "pPPp"], c)
    for arm in ARMS:
        s.fill(arm, skin, noise=5)
        for n in SIDES:
            s.paint(arm, n, ["LLLL", "GLLG", "gGGg", "dggd", "GLLG", "LLGG", "gGLg", "dGGd", "GLgG", "gGGg", "GGGG", "gdgd"], c)
    for leg in LEGS:
        s.fill(leg, pants)
        for n in SIDES:
            s.paint(leg, n, ["PPPP", "pPPP", "PPpP", "PPPP", "PpPP", "PPPp", "pPPP", "PgPG", "GGgG", "gLGg", "GLLG", "dggd"], c)
        s.fill(leg, shade, ("bottom",))
    s.save("hulk")


def flash():
    s = Skin(4)
    red, dark, gold, skin = (196, 24, 30), (128, 12, 20), (255, 208, 56), (224, 172, 132)
    c = {"R": red, "r": dark, "Y": gold, "S": skin, "W": (244, 246, 250), "E": (70, 130, 190), "s": (190, 136, 100), "M": (150, 84, 70), "L": (228, 56, 50), "O": (214, 150, 20)}
    s.fill("head", red)
    s.paint("head", "front", ["RRRRRRRR", "RRRRRRRR", "RLRRRRLR", "rrrRRrrr", "RWErrEWR", "RrrRRrrR", "RSSssSSR", "RSSMMSSR"], c)
    for n, r in (("right", "RYYYRRRR"), ("left", "RRRRYYYR")):
        s.paint("head", n, ["RRRRRRRR", "RRRRRRRR", "RRRYYRRR", r, "RRRYYRRR", "RRRRRRRR", "RRRRRRRR", "rrRRRRrr"], c)
    s.paint("head", "back", ["RRRRRRRR", "RRLRRLRR", "RRRRRRRR", "RRRrrRRR", "RRRrrRRR", "RRRRRRRR", "RRrrrrRR", "rRRRRRRr"], c)
    s.fill("body", red)
    s.paint("body", "front", ["RLRRRRLR", "RRRWWRRR", "RRWWYWRR", "RWWYYWWR", "RWYYYYWR", "RWWYYWWR", "RRWYWWRR", "RRRWWRRR", "RRrRRrRR", "YRRRRRRY", "OYYRRYYO", "RRYYYYRR"], c)
    s.paint("body", "back", ["RLRRRRLR", "RRRrrRRR", "RRRrrRRR", "RrRRRRrR", "RRRrrRRR", "RRRrrRRR", "RrRRRRrR", "RRRrrRRR", "RRRRRRRR", "YYRRRRYY", "OYYYYYYO", "RRROORRR"], c)
    for n in ("right", "left"):
        s.paint("body", n, ["RRRR", "RrrR", "RRRR", "RRRR", "RrrR", "RRRR", "RRRR", "RrrR", "RRRR", "YRRY", "YYYY", "ROOR"], c)
    for arm in ARMS:
        s.fill(arm, red)
        for n in SIDES:
            s.paint(arm, n, ["RLLR", "RRRR", "rRRr", "RRRR", "RRRR", "YRRR", "YYRY", "RYYY", "RRRO", "rRRr", "RRRR", "rrrr"], c)
    for leg in LEGS:
        s.fill(leg, red)
        for n in SIDES:
            s.paint(leg, n, ["RRRR", "RRRR", "rRRr", "RRRR", "RRRR", "YRRY", "YYRY", "RYYY", "YYYY", "YYOY", "OYYY", "OOOO"], c)
        s.fill(leg, gold, ("bottom",))
    s.save("flash")


def batman():
    s = Skin(5)
    grey, black, blue, skin, gold = (76, 80, 90), (24, 26, 34), (34, 38, 52), (218, 168, 132), (214, 174, 60)
    c = {"G": grey, "K": black, "B": blue, "S": skin, "s": (180, 128, 98), "Y": gold, "W": (236, 242, 250), "g": (56, 60, 70), "M": (140, 80, 70), "k": (12, 12, 18), "y": (150, 116, 30)}
    s.fill("head", black, noise=4)
    s.paint("head", "front", ["KKBBBBKK", "KBKKKKBK", "KBBKKBBK", "kkkBBkkk", "kWWkkWWk", "KKkBBkKK", "KSSssSSK", "KSSMMSSK"], c)
    s.paint("head", "front", ["........", "........", "BB....BB", "KKK..KKK"], c, over=True)
    for n in ("right", "left", "back"):
        s.paint("head", n, ["KKKKKKKK", "KKBBBBKK", "KKKKKKKK", "KBKKKKBK", "KKKKKKKK", "KKBKKBKK", "KKKKKKKK", "kkkkkkkk"], c)
    s.fill("body", grey)
    s.paint("body", "front", ["KKGGGGKK", "KGGGGGGK", "KkGkkGkK", "kkkkkkkk", "GkkkkkkG", "GGkkkkGG", "gGGkkGGg", "GgGGGGgG", "gGggggGg", "YyYYYYyY", "yYYWWYYy", "KKKKKKKK"], c)
    s.paint("body", "back", ["KKKKKKKK", "KKKKKKKK", "KBKKKKBK", "KKKBBKKK", "KKKKKKKK", "KBKKKKBK", "gGGggGGg", "GgGGGGgG", "gGggggGg", "YyYYYYyY", "yYYYYYYy", "KKKKKKKK"], c)
    for n in ("right", "left"):
        s.paint("body", n, ["KKKK", "KGGK", "GGGG", "gGGg", "GggG", "gGGg", "GGGG", "gGGg", "GggG", "YYyY", "yYYy", "KKKK"], c)
    for arm in ARMS:
        s.fill(arm, grey)
        for n in SIDES:
            s.paint(arm, n, ["KKKK", "KGGK", "GGGG", "gGGg", "GGGG", "GggG", "KKKK", "BKKB", "KKKK", "BKKB", "KKKK", "kkkk"], c)
        s.paint(arm, "back", ["....", "....", "....", "....", "....", "....", "K..K", "....", "K..K", "....", "K..K"], c, over=True)
    for leg in LEGS:
        s.fill(leg, grey)
        for n in SIDES:
            s.paint(leg, n, ["KKKK", "gGGg", "GGGG", "GggG", "GGGG", "gKKg", "KBBK", "KKKK", "BKKB", "KKKK", "KBBK", "kkkk"], c)
        s.fill(leg, black, ("bottom",))
    s.save("batman")


def superman():
    s = Skin(6)
    blue, red, gold, skin, hair = (34, 88, 190), (204, 28, 34), (250, 206, 60), (232, 182, 146), (22, 22, 32)
    c = {"B": blue, "b": (22, 62, 148), "R": red, "r": (150, 16, 24), "Y": gold, "S": skin, "s": (200, 144, 112), "H": hair, "h": (44, 46, 66), "W": (246, 248, 252), "E": (50, 120, 210), "M": (176, 100, 88), "L": (66, 124, 226)}
    s.fill("head", skin, noise=4)
    s.fill("head", hair, ("top",), noise=6)
    s.paint("head", "front", ["HHHHhHHH", "HhHHHHhH", "HSSHSSSH", "SHHSSHHS", "SWESSEWS", "SSSssSSS", "SSMMMMSS", "sSSssSSs"], c)
    s.paint("head", "front", ["HHHHhHHH", "H..HH..H", "....H...", "........"], c, over=True)
    s.paint("head", "right", ["HHHHHHHH", "HHhHHHHH", "HHHHHHSH", "HHHHHSSS", "HHHHsSSS", "HHSSsSSS", "HSSSSSSS", "sSSSSSSs"], c)
    s.paint("head", "left", ["HHHHHHHH", "HHHHHhHH", "HSHHHHHH", "SSSHHHHH", "SSSsHHHH", "SSSsSSHH", "SSSSSSSH", "sSSSSSSs"], c)
    s.paint("head", "back", ["HHHHHHHH", "HhHHHHhH", "HHHHHHHH", "HHHhhHHH", "HHHHHHHH", "HHHHHHHH", "SHHHHHHS", "SSSSSSSS"], c)
    s.fill("body", blue)
    s.paint("body", "front", ["BLBBBBLB", "BYYYYYYB", "YRRRRRRY", "YRYYYRRY", "BYRRRRYB", "BBYYRYBB", "BBBYYBBB", "BbBBBBbB", "BLbBBbLB", "YYYYYYYY", "RRRYYRRR", "RRRRRRRR"], c)
    s.paint("body", "back", ["RRRRRRRR", "BRRRRRRB", "BBBBBBBB", "BbBBBBbB", "BBBbbBBB", "BBBbbBBB", "BbBBBBbB", "BBBbbBBB", "BBBBBBBB", "YYYYYYYY", "RRRRRRRR", "RRRRRRRR"], c)
    s.fill("body", red, ("top",))
    for n in ("right", "left"):
        s.paint("body", n, ["RRRR", "BBBB", "BbbB", "BBBB", "BBBB", "BbbB", "BBBB", "BBBB", "BbbB", "YYYY", "RRRR", "RRRR"], c)
    for arm in ARMS:
        s.fill(arm, blue)
        for n in SIDES:
            s.paint(arm, n, ["BLLB", "BBBB", "bBBb", "BBBB", "BbbB", "BBBB", "bBBb", "BBBB", "bbbb", "SSSS", "SsSS", "sSsS"], c)
        s.fill(arm, skin, ("bottom",))
    for leg in LEGS:
        s.fill(leg, blue)
        for n in SIDES:
            s.paint(leg, n, ["RRRR", "rBBr", "BBBB", "bBBb", "BBBB", "BbbB", "RBBR", "RRRR", "rRRr", "RRRR", "RrrR", "rrrr"], c)
        s.fill(leg, (150, 16, 24), ("bottom",))
    s.save("superman")


def ant():
    s = Skin(7)
    red, black, steel, glass, dark = (176, 30, 34), (30, 28, 34), (158, 162, 172), (226, 60, 44), (92, 96, 106)
    c = {"R": red, "K": black, "S": steel, "V": glass, "v": (255, 128, 70), "d": dark, "r": (118, 16, 22), "k": (16, 14, 20), "L": (208, 58, 56), "W": (240, 246, 250), "C": (120, 226, 255)}
    s.fill("head", steel)
    s.paint("head", "front", ["dSSSSSSd", "SdRSSRdS", "dkkSSkkd", "kVVkkVVk", "kVvkkvVk", "SkkSSkkS", "dSkddkSd", "SdkSSkdS"], c)
    for n in ("right", "left"):
        s.paint("head", n, ["SSSSSSSS", "SdddddSS", "SdRRRdSS", "SdRkRdSS", "SdRRRdSd", "SdddddSS", "dSSSSSSd", "kddddddk"], c)
    s.paint("head", "back", ["SSSddSSS", "SRSddSRS", "SRSddSRS", "SRSddSRS", "SRSddSRS", "SSSddSSS", "ddddddddd"[:8], "kkkkkkkk"], c)
    s.fill("body", red)
    s.paint("body", "front", ["KRRRRRRK", "KKRLLRKK", "RKKRRKKR", "RRKKKKRR", "RLRKKRLR", "RRKSSKRR", "RKKSSKKR", "KKRKKRKK", "KRRRRRRK", "SSSSSSSS", "SdSCCSdS", "KKKKKKKK"], c)
    s.paint("body", "back", ["KRRRRRRK", "KKRRRRKK", "RKKSSKKR", "RRKddKRR", "RRKSSKRR", "RRKddKRR", "RKKSSKKR", "KKRRRRKK", "KRRRRRRK", "SSSSSSSS", "SdSSSSdS", "KKKKKKKK"], c)
    for n in ("right", "left"):
        s.paint("body", n, ["RRRR", "RKKR", "KKKK", "KRRK", "RRRR", "RrrR", "RRRR", "KRRK", "KKKK", "SSSS", "dSSd", "KKKK"], c)
    for arm in ARMS:
        s.fill(arm, red)
        for n in SIDES:
            s.paint(arm, n, ["SSSS", "dRRd", "RKKR", "RKKR", "RRRR", "KRRK", "KKKK", "SdSS", "KKKK", "KkKK", "KKKK", "kkkk"], c)
    for leg in LEGS:
        s.fill(leg, black)
        for n in SIDES:
            s.paint(leg, n, ["KRRK", "KRRK", "KKKK", "RKKR", "RRRR", "KRRK", "SSSS", "KKKK", "RRRR", "RrrR", "RRRR", "kkkk"], c)
        s.fill(leg, black, ("bottom",))
    s.save("ant")


def venom():
    s = Skin(8)
    black, shine, white, deep = (20, 20, 28), (52, 56, 76), (236, 240, 246), (8, 8, 12)
    c = {"K": black, "s": shine, "W": white, "k": deep, "T": (246, 244, 230), "R": (196, 40, 62), "r": (120, 16, 36), "w": (190, 198, 214)}
    s.fill("head", black, noise=5, soft=0.4)
    s.paint("head", "front", ["KKsKKsKK", "WKKsKKKW", "WWKKKKWW", "KWWWKWWW"[:8], "KKWwKwWK", "TKTKTKTK", "rRRRrRRr", "TrTRTTrT"], c)
    s.paint("head", "front", ["........", "W......W", "WW....WW", ".WW..WW.", "........", "T.T..T.T", "........", ".T.T..T."], c, over=True)
    for n in ("right", "left"):
        s.paint("head", n, ["KsKKKKsK", "KKKsKKKK", "KKsKKKKK", "sKKKKsKK", "KKKKKKKK", "KsKKKsKK", "KKKsKKKK", "kKKKKKKk"], c)
    s.paint("head", "back", ["KKsKKsKK", "KsKKKKsK", "KKKssKKK", "KKKKKKKK", "sKKKKKKs", "KKsKKsKK", "KKKKKKKK", "kKKkkKKk"], c)
    s.fill("body", black, noise=5, soft=0.4)
    s.paint("body", "front", ["WWKKKKWW", "KWWKKWWK", "KKWWWWKK", "WWKWWKWW", "KKWWWWKK", "KWKWWKWK", "WKKWWKKW", "KKsWWsKK", "KKKWWKKK", "KsKwwKsK", "KKKKKKKK", "kKKkkKKk"], c)
    s.paint("body", "back", ["WWKKKKWW", "KWWKKWWK", "KKKWWKKK", "WWWWWWWW", "KKKWWKKK", "KWWKKWWK", "WKKwwKKW", "KKsKKsKK", "KKKKKKKK", "KsKKKKsK", "KKKKKKKK", "kKKkkKKk"], c)
    for n in ("right", "left"):
        s.paint("body", n, ["KKKK", "KsKK", "KKKK", "WWWW", "KKKK", "KKsK", "wKKw", "KKKK", "KsKK", "KKKK", "KKsK", "kKKk"], c)
    for arm in ARMS:
        s.fill(arm, black, noise=5, soft=0.4)
        for n in SIDES:
            s.paint(arm, n, ["KssK", "KKKK", "sKKK", "KKKs", "KKKK", "KsKK", "KKKK", "KWWK", "KWWK", "KKKK", "wKwK", "WkWk"], c)
    for leg in LEGS:
        s.fill(leg, black, noise=5, soft=0.4)
        for n in SIDES:
            s.paint(leg, n, ["KKKK", "KsKK", "KKKK", "KKKs", "sKKK", "KKKK", "KKsK", "KKKK", "KKKK", "sKKK", "wKwK", "kWkW"], c)
    s.save("venom")


# ---------------------------------------------------------------- how the new skin comes
def places():
    """For every pixel of the skin where it sits on the body: x to the left, y up, z to the front, in pixels."""
    at = np.zeros((64, 64, 3), dtype=np.float32)
    known = np.zeros((64, 64), dtype=bool)
    origin = {"head": (0, 28, 0), "body": (0, 18, 0), "right_arm": (-6, 18, 0), "left_arm": (6, 18, 0), "right_leg": (-2, 6, 0), "left_leg": (2, 6, 0)}
    for part, (_, _, w, h, d) in PARTS.items():
        ox, oy, oz = origin[part]
        for over in (False, True):
            for name in LIGHT:
                x, y, fw, fh = face(part, name, over)
                for j in range(fh):
                    for i in range(fw):
                        u, v = i + 0.5, j + 0.5
                        p = {"front": (u - w / 2, h / 2 - v, d / 2), "back": (w / 2 - u, h / 2 - v, -d / 2), "right": (-w / 2, h / 2 - v, u - d / 2), "left": (w / 2, h / 2 - v, d / 2 - u),
                             "top": (u - w / 2, h / 2, v - d / 2), "bottom": (u - w / 2, -h / 2, v - d / 2)}[name]
                        at[y + j, x + i] = (ox + p[0], oy + p[1], oz + p[2])
                        known[y + j, x + i] = True
    return at, known


def order(name):
    """0 comes first, 1 comes last."""
    at, known = places()
    x, y, z = at[..., 0], at[..., 1], at[..., 2]
    random = np.random.default_rng(abs(hash(name)) % 1000 if False else sum(map(ord, name)))
    noise = random.random((64, 64))
    chest = np.sqrt(x ** 2 + (y - 19) ** 2 + ((z - 2) * 0.7) ** 2)
    if name == "spider":
        # threads first, then what lies between them
        a = np.arctan2(y - 19, x)
        thread = np.minimum(np.abs(np.sin(a * 4)), np.abs(np.sin(chest * 0.8)))
        o = chest / 22 * 0.6 + thread * 0.4
    elif name == "iron":
        # plate by plate
        cell = np.floor(x / 3) * 7 + np.floor(y / 4) * 13 + np.floor(z / 3) * 5
        o = 0.55 * np.abs(np.sin(cell * 12.9898) * 43758.5453 % 1) + 0.45 * (1 - y / 32)
    elif name == "hulk":
        # it tears open along cracks
        crack = np.abs(np.sin(x * 0.9 + 2.2 * np.sin(y * 0.5))) * 0.6 + np.abs(np.sin(y * 0.45 + 1.7 * np.sin(x * 0.8 + z))) * 0.4
        o = crack * 0.75 + noise * 0.25
    elif name == "flash":
        bolt = np.abs((x + 3 * np.sign(np.sin(y * 0.55))) / 12)
        o = 0.5 * bolt + 0.35 * (y / 32) + 0.15 * noise
    elif name == "batman":
        # a shadow that comes down from the shoulders
        o = np.clip((32 - y) / 32 * 0.8 + 0.2 * np.abs(np.sin(x * 1.3)), 0, 1)
    elif name == "superman":
        o = chest / 24 * 0.85 + 0.15 * noise
    elif name == "ant":
        # line by line, every second one first
        o = 0.5 * (np.floor(y) % 2) + 0.4 * (y / 32) + 0.1 * noise
    else:
        # blobs that grow until they meet
        o = np.full((64, 64), 9.0)
        for _ in range(16):
            i = random.integers(0, 64 * 64)
            while not known.flat[i]:
                i = random.integers(0, 64 * 64)
            px, py, pz = at.reshape(-1, 3)[i]
            o = np.minimum(o, np.sqrt((x - px) ** 2 + (y - py) ** 2 + (z - pz) ** 2) + random.random() * 2)
    o = np.where(known, o, 1)
    low, high = o[known].min(), o[known].max()
    o = np.clip((o - low) / (high - low), 0, 1)
    out = np.zeros((64, 64, 4), dtype=np.uint8)
    out[..., :3] = 255
    out[..., 3] = (8 + o * 235).astype(np.uint8)
    Image.fromarray(out, "RGBA").save(SKINS / f"{name}_order.png")


def cape(name, color, dark, line):
    """10 wide, 16 high, twice: outside and inside."""
    random = np.random.default_rng(9)
    out = np.zeros((32, 32, 4), dtype=np.uint8)
    for side in range(2):
        for j in range(32):
            for i in range(16):
                base = np.array(color if side == 0 else dark, dtype=float)
                fold = 0.88 + 0.12 * math.cos(i * 1.6)
                p = base * fold * (1.05 - j / 32 * 0.25) + random.normal(0, 4)
                if j >= 31 or side == 0 and line and j in (28,):
                    p = np.array(line or dark, dtype=float)
                out[j, side * 16 + i] = [*np.clip(p, 0, 255), 255]
    Image.fromarray(out, "RGBA").save(SKINS / f"{name}_cape.png")


# ---------------------------------------------------------------- the edge of the screen
def edge(name):
    """What the mask lets one see. Transparent in the middle, drawn at half of full HD."""
    w, h = 480, 270
    yy, xx = np.mgrid[0:h, 0:w].astype(np.float32)
    u, v = (xx + 0.5) / w * 2 - 1, (yy + 0.5) / h * 2 - 1
    rgb, a = np.zeros((h, w, 3), dtype=np.float32), np.zeros((h, w), dtype=np.float32)
    far = np.sqrt((u * 0.96) ** 2 + (v * 0.96) ** 2)
    rect = np.maximum(np.abs(u), np.abs(v))
    random = np.random.default_rng(4)

    def lay(color, alpha):
        nonlocal rgb, a
        alpha = np.clip(alpha, 0, 1)
        rgb = rgb * (1 - alpha[..., None]) + np.array(color, dtype=np.float32) * alpha[..., None]
        a = 1 - (1 - a) * (1 - alpha)

    def smooth(x, low, high):
        t = np.clip((x - low) / (high - low), 0, 1)
        return t * t * (3 - 2 * t)

    def band(x, width):
        return np.clip(1 - np.abs(x) / width, 0, 1)

    if name == "spider":
        # two big lenses that nearly meet in the middle, with a thread pattern in the cloth around them
        lens = ((np.abs(u) - 0.47) / 0.6) ** 2 + ((v + 0.05 - 0.1 * (np.abs(u) - 0.5)) / 0.99) ** 2
        cloth = smooth(lens, 1.0, 1.05)
        lay((110, 12, 18), cloth * 0.75)
        angle = np.arctan2(v, u)
        threads = np.maximum(band(np.sin(angle * 11), 0.08), band(np.sin(far * 26 + 0.5 * np.cos(angle * 22)), 0.14))
        lay((30, 2, 6), cloth * threads * 0.7)
        lay((8, 8, 12), band(lens - 1.0, 0.09) * 0.95)
        lay((210, 230, 255), band(lens - 0.93, 0.03) * 0.25)
    elif name == "iron":
        # the slits of the mask from inside, warm light on the metal, thin lines
        top, low = -0.9 + 0.1 * np.abs(u) ** 3 - 0.05 * (np.abs(u) < 0.12), 0.92 - 0.12 * np.abs(u) ** 4
        metal = np.maximum(np.maximum(smooth(top - v, 0, 0.02), smooth(v - low, 0, 0.02)), smooth(np.abs(u) + 0.05 * v ** 2, 0.955, 0.965))
        lay((46, 14, 12), metal * 0.86)
        lay((255, 184, 70), np.maximum(band(top - v, 0.05), band(v - low, 0.05)) * 0.35)
        lay((120, 226, 255), smooth(rect, 0.7, 1.05) * (1 - metal) * 0.16)
        for r, k in ((0.86, 0.35), (0.8, 0.2)):
            arc = band(np.sqrt((u * 1.0) ** 2 + (v * 0.8) ** 2) - r, 0.006) * (np.abs(v) < 0.5) * (np.abs(u) > 0.5)
            lay((130, 230, 255), arc * (np.sin(np.arctan2(v, u) * 60) > -0.4) * k)
    elif name == "hulk":
        lay((30, 90, 20), smooth(far, 0.86, 1.36) * 0.5)
        for i in range(26):
            # veins from the edge inwards
            t = random.random() * 2 * math.pi
            x, y, d = math.cos(t) * 1.12, math.sin(t) * 1.12, t + math.pi + random.normal(0, 0.5)
            for k in range(26):
                d += random.normal(0, 0.28)
                x += math.cos(d) * 0.014
                y += math.sin(d) * 0.02
                lay((90, 200, 50), np.exp(-(((u - x) / 0.007) ** 2 + ((v - y) / 0.012) ** 2)) * 0.45 * (1 - k / 28))
    elif name == "flash":
        lay((180, 16, 22), smooth(far, 0.94, 1.4) * 0.45)
        for i in range(18):
            side = 1 if i % 2 else -1
            y, x = -0.95 + 1.9 * (i // 2) / 8 + random.normal(0, 0.05), 1.02
            for k in range(5):
                nx, ny = x - 0.03 - random.random() * 0.03, y + random.normal(0, 0.06)
                for s in np.linspace(0, 1, 12):
                    px, py = side * (x + (nx - x) * s), y + (ny - y) * s
                    lay((255, 224, 90), np.exp(-(((u - px) / 0.004) ** 2 + ((v - py) / 0.007) ** 2)) * 0.5)
                x, y = nx, ny
    elif name == "batman":
        # the cowl: two brows and dark cheeks
        brow = v - (-0.98 + 0.34 * (np.abs(u) - 0.42) ** 2 * (np.abs(u) < 0.42) * 0 + 0.5 * smooth(np.abs(u), 0.55, 1.05) + 0.12 * (1 - smooth(np.abs(u), 0, 0.2)))
        cheek = (0.99 - 0.42 * smooth(np.abs(u), 0.6, 1.05)) - v
        lay((8, 9, 14), np.maximum(smooth(-brow, -0.04, 0.05), smooth(-cheek, -0.04, 0.05)) * 0.9)
        lay((10, 12, 22), smooth(far, 0.86, 1.4) * 0.5)
        lay((90, 110, 150), np.maximum(band(brow - 0.05, 0.02), band(cheek - 0.05, 0.02)) * 0.18)
    elif name == "superman":
        lay((30, 74, 190), smooth(np.maximum(np.abs(u) * 0.98, 0), 0.86, 1.06) * 0.32)
        lay((255, 236, 170), smooth(-v, 0.86, 1.08) * 0.28)
        lay((190, 20, 30), smooth(v, 0.88, 1.1) * 0.4)
    elif name == "ant":
        # a round helmet with a red glass
        ring = np.sqrt((u / 1.1) ** 2 + (v / 1.08) ** 2)
        lay((190, 40, 26), smooth(ring, 0.78, 1.04) * 0.2)
        lay((60, 64, 74), smooth(ring, 1.0, 1.015) * 0.94)
        lay((186, 192, 204), band(ring - 1.03, 0.012) * 0.7)
        lay((14, 14, 18), band(ring - 1.0, 0.012) * 0.9)
        for t in np.linspace(0, 2 * math.pi, 20, endpoint=False):
            lay((24, 24, 30), np.exp(-(((u - math.cos(t) * 1.18) / 0.012) ** 2 + ((v - math.sin(t) * 1.15) / 0.02) ** 2)) * 0.9)
    elif name == "venom":
        # it drips from above and there are teeth
        drip = np.zeros(w, dtype=np.float32)
        x = np.linspace(-1, 1, w)
        for i in range(24):
            c0, wide, deep = random.random() * 2 - 1, 0.02 + random.random() * 0.035, 0.05 + random.random() * 0.22 * (0.25 + 0.75 * 1)
            drip = np.maximum(drip, deep * np.exp(-((x - c0) / wide) ** 4))
        drip = drip * (0.35 + 0.65 * np.abs(x)) + 0.045 + 0.1 * np.abs(x) ** 4
        low = 0.04 + 0.13 * np.abs(x) ** 3 + 0.02 * np.sin(x * 21)
        top, bottom = (v + 1) - drip[None, :], (1 - v) - low[None, :]
        side = 0.985 - 0.03 * np.sin(v * 9) - 0.02 * np.sin(v * 23 + 1) - np.abs(u)
        slime = np.maximum(np.maximum(smooth(-top, -0.01, 0.01), smooth(-bottom, -0.01, 0.01)), smooth(-side, -0.008, 0.008))
        lay((10, 10, 16), slime * 0.94)
        lay((150, 166, 200), np.maximum(band(top + 0.03, 0.012), band(bottom + 0.03, 0.012)) * slime * 0.5)
    EDGES.mkdir(parents=True, exist_ok=True)
    out = np.dstack([np.where(a[..., None] > 0, rgb / np.maximum(a[..., None], 1e-4), 0) if False else rgb / np.maximum(a[..., None], 1e-3), a * 255])
    Image.fromarray(np.clip(out, 0, 255).astype(np.uint8), "RGBA").save(EDGES / f"{name}.png")


HEROES = {"spider": spider, "iron": iron, "hulk": hulk, "flash": flash, "batman": batman, "superman": superman, "ant": ant, "venom": venom}


def main():
    names = sys.argv[1:] or list(HEROES)
    for name in names:
        HEROES[name]()
        order(name)
        edge(name)
    cape("batman", (26, 28, 38), (40, 44, 60), (14, 14, 20))
    cape("superman", (198, 26, 32), (150, 16, 24), None)


if __name__ == "__main__":
    main()
