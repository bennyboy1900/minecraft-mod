"""Paints the little boy with the vape: tracksuit, cap, belt bag, white socks over the trousers. Drawn here, nobody else's skin is used.

    python3 tools/make_kid.py
"""
import importlib.util
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
spec = importlib.util.spec_from_file_location("skins", ROOT / "tools/quiz/make_skins.py")
skins = importlib.util.module_from_spec(spec)
spec.loader.exec_module(skins)
rgb, shade = skins.rgb, skins.shade

SKIN, HAIR, TIPS = rgb("e8b48e"), rgb("4a3222"), rgb("d9b35c")
SUIT, STRIPE, CAP = rgb("23262d"), rgb("e9ecef"), rgb("b3202a")
BAG, GOLD, SOCK = rgb("4b5a38"), rgb("f0c23c"), rgb("f2f2ee")

s = skins.Skin(16)
dot = s.dot


def face():
    s.wrap("head", SKIN, noise=0.02)
    row = lambda y, line, key: [dot("head", "front", x, y, key[c]) for x, c in enumerate(line) if c in key]
    key = {"w": (250, 250, 250), "e": rgb("3d6b8f"), "b": shade(HAIR, 0.8), "c": rgb("e2937c"), "n": shade(SKIN, 0.86), "m": rgb("8c3d38"), "t": (250, 250, 250), "f": rgb("c79a78"), "p": rgb("f6d2b4")}
    # One eyebrow up, a slit shaved into the other one, and a grin to one side.
    # The other brow sits lower and has the slit.
    row(2, ".....bbb", key)
    row(3, "b.bb....", key)
    row(4, ".we..ew.", key)
    row(5, "cc.nn.cc", key)
    row(6, ".fffffm.", key)
    row(7, "...mmm..", key)
    # Shaved sides, longer on top.
    for side in ("right", "left", "back"):
        s.fill("head", side, HAIR, 0, 2, noise=0.08)
        s.fill("head", side, tuple((a * 2 + b) // 3 for a, b in zip(HAIR, SKIN)), 2, 5 if side == "back" else 4, noise=0.05)
    s.fill("head", "top", HAIR, noise=0.08)
    # An ear with a ring in it.
    dot("head", "left", 3, 4, shade(SKIN, 0.85)), dot("head", "left", 3, 5, GOLD)
    dot("head", "right", 4, 4, shade(SKIN, 0.85))


def cap():
    """Backwards, with the fringe looking out in front."""
    s.fill("head", "top", CAP, layer=1, noise=0.04)
    for side in ("right", "left", "back"):
        s.fill("head", side, CAP, 0, 3, layer=1, noise=0.04)
    s.fill("head", "back", shade(CAP, 0.7), 3, 4, layer=1)
    s.fill("head", "front", CAP, 0, 1, layer=1, noise=0.04)
    s.fill("head", "front", shade(CAP, 0.72), 1, 2, layer=1)
    for x, color in ((2, HAIR), (3, TIPS), (4, TIPS), (5, HAIR)):
        dot("head", "front", x, 1, color, 1)
    dot("head", "top", 3, 3, STRIPE, 1), dot("head", "top", 4, 3, STRIPE, 1)


def suit():
    s.wrap("body", SUIT, noise=0.03)
    # Zip half open, a white shirt and a chain under it.
    for y in range(5):
        for x in range(3 if y > 2 else 2, 5 if y > 2 else 6):
            dot("body", "front", x, y, shade(STRIPE, 1 - y * 0.02))
    for x, y in ((2, 1), (3, 2), (4, 2), (5, 1), (3, 3)):
        dot("body", "front", x, y, GOLD)
    for y in range(5, 12):
        dot("body", "front", 3, y, shade(SUIT, 1.9))
    for x in (0, 7):
        dot("body", "front", x, 0, STRIPE), dot("body", "back", x, 0, STRIPE)
    for y, line in enumerate(("X..XX..X", "X..XX..X", ".XX..XX.")):
        for x, c in enumerate(line):
            if c == "X":
                dot("body", "back", x, y + 3, rgb("7be04a"))
    # The bag hangs across the chest, the strap goes over the shoulder.
    for i in range(8):
        dot("body", "front", i, 1 + i, shade(BAG, 0.55), 1)
        dot("body", "back", 7 - i, 1 + i, shade(BAG, 0.55), 1)
    for y in range(6, 10):
        for x in range(3, 8):
            dot("body", "front", x, y, shade(BAG, 1.15 if y == 6 else s.random.uniform(0.92, 1.05)), 1)
    for x in range(3, 7):
        dot("body", "front", x, 7, shade(BAG, 0.6), 1)
    dot("body", "front", 7, 7, GOLD, 1)
    for arm, outside in (("right_arm", "right"), ("left_arm", "left")):
        s.wrap(arm, SKIN, noise=0.02)
        s.wrap(arm, SUIT, 0, 10, noise=0.03)
        for y in range(10):
            dot(arm, outside, 1, y, STRIPE), dot(arm, outside, 2, y, rgb("7be04a") if y % 2 else STRIPE)
        for side in ("right", "front", "left", "back"):
            for x in range(4):
                dot(arm, side, x, 9, shade(SUIT, 0.7))
    for x in range(4):
        dot("left_arm", "front", x, 10, GOLD) if x % 2 else None
    for leg, outside in (("right_leg", "right"), ("left_leg", "left")):
        s.wrap(leg, SUIT, 0, 8, noise=0.03)
        s.wrap(leg, SOCK, 7, 10, noise=0.02)
        s.wrap(leg, STRIPE, 10, 12, noise=0.02)
        for y in range(7):
            dot(leg, outside, 1, y, STRIPE), dot(leg, outside, 2, y, rgb("7be04a") if y % 2 else STRIPE)
        for side in ("right", "front", "left", "back"):
            for x in range(4):
                dot(leg, side, x, 11, rgb("c8c8c8"))
                dot(leg, side, x, 8, rgb("7be04a")) if side != "front" else None
        dot(leg, "front", 1, 10, CAP), dot(leg, "front", 2, 10, CAP)


face()
cap()
suit()
s.image.save(ROOT / "src/main/resources/assets/lockout/textures/entity/vape_kid.png")
