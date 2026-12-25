"""Paints the man behind the vape stand: white thobe, red and white headscarf with a black cord, trimmed beard. Drawn here, nobody else's skin is used.

    python3 tools/make_seller.py
"""
import importlib.util
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
spec = importlib.util.spec_from_file_location("skins", ROOT / "tools/quiz/make_skins.py")
skins = importlib.util.module_from_spec(spec)
spec.loader.exec_module(skins)
rgb, shade = skins.rgb, skins.shade

SKIN, HAIR, EYES = rgb("c68f65"), rgb("231a15"), rgb("4a2f1c")
THOBE, SEAM, GOLD = rgb("f1eee6"), rgb("cfcabd"), rgb("d9b040")
SCARF, RED, CORD = rgb("f4f1ec"), rgb("b8262e"), rgb("17161a")
SANDAL = rgb("6b4428")

s = skins.Skin(21)
dot = s.dot


def face():
    s.wrap("head", SKIN, noise=0.02)
    key = {"b": HAIR, "w": (248, 248, 248), "e": EYES, "n": shade(SKIN, 0.86), "h": HAIR, "m": rgb("8f4a3e"), "t": (250, 250, 250), "s": shade(SKIN, 0.8)}
    # A friendly smile inside a short, well kept beard.
    for y, line in ((3, ".bb..bb."), (4, ".we..ew."), (5, "s..nn..s"), (6, "hhhhhhhh"), (7, "hhttthh.")):
        for x, c in enumerate(line):
            if c in key:
                dot("head", "front", x, y, key[c])
    dot("head", "front", 7, 7, HAIR)
    for side, front in (("right", 7), ("left", 0)):
        for y in (5, 6, 7):
            dot("head", side, front, y, HAIR)
    s.fill("head", "bottom", HAIR, noise=0.05)


def check(x, y):
    """The pattern of the cloth, small red crosses on white."""
    return RED if (x + y) % 2 == 0 and not (x % 4 == 0 and y % 4 == 0) else SCARF


def scarf():
    for side in ("top", "right", "left", "back"):
        for y in range(8):
            for x in range(8):
                dot("head", side, x, y, shade(check(x, y), s.random.uniform(0.95, 1.03)), 1)
    # The face stays free.
    for x in range(8):
        dot("head", "front", x, 0, check(x, 0), 1)
        dot("head", "front", x, 1, check(x, 1), 1)
    for y in range(2, 8):
        dot("head", "front", 0, y, check(0, y), 1), dot("head", "front", 7, y, check(1, y), 1)
    # The cord goes once around.
    for side in ("front", "right", "left", "back"):
        for x in range(8):
            dot("head", side, x, 1, shade(CORD, 1.4 if x % 3 == 0 else 1), 1)
    # It falls over the shoulders.
    for y in range(6):
        for x in range(8):
            dot("body", "back", x, y, shade(check(x, y), s.random.uniform(0.92, 1)), 1)
    for y in range(4):
        for x in (0, 1, 6, 7):
            dot("body", "front", x, y, shade(check(x, y), s.random.uniform(0.95, 1.02)), 1)


def thobe():
    s.wrap("body", THOBE, noise=0.02)
    for y in range(1, 7):
        dot("body", "front", 3, y, SEAM)
    for y in (1, 3, 5):
        dot("body", "front", 4, y, GOLD)
    for x in (3, 4):
        dot("body", "front", x, 0, SEAM)
    # A pen in the breast pocket, he does his own books.
    for x in (5, 6):
        dot("body", "front", x, 5, SEAM)
    dot("body", "front", 6, 4, rgb("2f6bff"))
    for arm in ("right_arm", "left_arm"):
        s.wrap(arm, SKIN, noise=0.02)
        s.wrap(arm, THOBE, 0, 10, noise=0.02)
        for side in ("right", "front", "left", "back"):
            for x in range(4):
                dot(arm, side, x, 9, SEAM)
    for x in range(4):
        dot("left_arm", "left", x, 10, GOLD if x in (1, 2) else shade(GOLD, 0.7))
    for leg in ("right_leg", "left_leg"):
        s.wrap(leg, SKIN, noise=0.02)
        s.wrap(leg, THOBE, 0, 10, noise=0.02)
        for side in ("right", "front", "left", "back"):
            for x in range(4):
                dot(leg, side, x, 9, SEAM)
                dot(leg, side, x, 11, SANDAL)
        s.fill(leg, "bottom", SANDAL)


face()
scarf()
thobe()
s.image.save(ROOT / "src/main/resources/assets/lockout/textures/entity/vape_seller.png")
