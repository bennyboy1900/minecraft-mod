"""Paints the bows of the events "Homing Arrows", "Swap Bow" and "Arrow Rider" in their four stages. Drawn here from curves, no picture of the game is used.

    python3 tools/make_bow.py
"""
import json
import math
from pathlib import Path

from PIL import Image

ASSETS = Path(__file__).resolve().parents[1] / "src/main/resources/assets/lockout"
SIZE = 32
rgb = lambda h: tuple(int(h[i:i + 2], 16) for i in (0, 2, 4)) + (255,)
NAMES = "DARK DEEP MID LIGHT SHINE STRING GOLD GOLD_DARK WHITE".split()
BOWS = {
    "homing_bow": "23103f 4a2182 7a3fc4 b57bf0 f3dcff ffd9fb ffcf5a b57a1e ffffff",
    # The colours of an ender pearl.
    "swap_bow": "06211f 0c4a45 1b8577 4fd6b8 d2fff2 c9fff0 8a5cf0 4b2a96 ffffff",
    # Sky and sun.
    "rider_bow": "0b2a4a 14578f 2f9be0 8fdcff f2fcff ffffff ff9d3c b3541a ffffff",
}


def bow(pull):
    """pull is None for a bow at rest, otherwise 0 to 1."""
    image = Image.new("RGBA", (SIZE, SIZE))
    dot = lambda x, y, c: image.putpixel((x, y), c) if 0 <= x < SIZE and 0 <= y < SIZE else None
    # Everything is a mirror image along the diagonal from top left to bottom right.
    bent = 0 if pull is None else 0.35 + 0.65 * pull
    tip = (28.5 - 1.0 * bent, 3.2 + 2.6 * bent)
    grip = 8.2 - 0.6 * bent

    def limb(t):
        """0 at the grip, 1 at the tip, with the ends curled forwards."""
        x = grip + (tip[0] - grip) * t
        y = grip + (tip[1] - grip) * (1 - (1 - t) ** (1.9 + 0.5 * bent)) - 1.5 * math.sin(t * math.pi) * (1 - 0.4 * bent) + 1.0 * max(0, t - 0.72) * (1 - bent)
        return x, y

    points = [limb(i / 200) for i in range(201)]
    for y in range(SIZE):
        for x in range(SIZE):
            # Only the upper half, the other one is mirrored.
            if x < y:
                continue
            far, at = min((math.hypot(px - x, py - y), i) for i, (px, py) in enumerate(points))
            t = at / 200
            thick = 2.25 - 0.95 * t
            if far > thick:
                continue
            above = y < points[at][1]
            c = DARK if far > thick - 0.75 else LIGHT if above and far > 0.35 else MID if above or far < 0.7 else DEEP
            if c in (MID, DEEP) and at % 46 < 9 and t > 0.2:
                c = LIGHT
            dot(x, y, c), dot(y, x, c)
    # String, from tip to tip over the hand.
    ends = (round(tip[0]) - 1, round(tip[1]) + 2)
    hand = None if pull is None else 17.5 + 6.5 * pull
    middle = (hand, hand) if hand else ((ends[0] + ends[1]) / 2,) * 2
    for i in range(101):
        t = i / 100
        x, y = round(ends[0] + (middle[0] - ends[0]) * t), round(ends[1] + (middle[1] - ends[1]) * t)
        for a, b in ((x, y), (y, x)):
            if image.getpixel((a, b))[3] == 0:
                dot(a, b, STRING if i % 9 else SHINE)
    # Star at both ends.
    ex, ey = round(tip[0]), round(tip[1])
    for a, b in ((ex, ey), (ey, ex)):
        dot(a, b, WHITE)
        for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            dot(a + dx, b + dy, SHINE)
    # Gold grip with a gem.
    g = round(grip)
    for i in range(-3, 4):
        for k in range(-1, 3):
            a, b = g + i + k - 1, g - i + k - 1
            dot(a, b, GOLD if k < 1 else GOLD_DARK)
            if a + 1 < SIZE and i < 3:
                dot(a + 1, b, GOLD if k < 1 else GOLD_DARK)
    for dx, dy, c in ((0, 0, WHITE), (1, 0, SHINE), (0, 1, SHINE), (1, 1, LIGHT), (-1, 0, LIGHT), (0, -1, LIGHT), (2, 1, MID), (1, 2, MID)):
        dot(g - 1 + dx, g - 1 + dy, c)
    if hand:
        # The arrow lies on the diagonal, with a head of light.
        end = round(hand)
        head = max(2, end - 22)
        for i in range(head + 3, end + 1):
            dot(i, i, SHINE), dot(i + 1, i, LIGHT), dot(i, i + 1, MID)
        for i, reach in ((0, 0), (1, 1), (2, 2), (3, 3)):
            for k in range(-reach, reach + 1):
                a, b = head + i + (k if k > 0 else 0) - (reach if k > 0 else 0), head + i + (-k if k < 0 else 0) - (reach if k < 0 else 0)
                dot(a, b, WHITE if abs(k) < 2 else STRING)
        for i in (end - 3, end - 1):
            for k in (1, 2, 3):
                dot(i + k, i - k + 1, STRING if k < 3 else LIGHT), dot(i - k + 1, i + k, STRING if k < 3 else LIGHT)
    return image


for base, colors in BOWS.items():
    globals().update(zip(NAMES, map(rgb, colors.split())))
    for name, pull in ((base, None), (base + "_0", 0.0), (base + "_1", 0.5), (base + "_2", 1.0)):
        bow(pull).save(ASSETS / f"textures/item/{name}.png")
        (ASSETS / f"models/item/{name}.json").write_text(json.dumps({"parent": "minecraft:item/bow", "textures": {"layer0": f"lockout:item/{name}"}}, indent="\t") + "\n")
    model = lambda n: {"type": "minecraft:model", "model": f"lockout:item/{base}{n}"}
    (ASSETS / f"items/{base}.json").write_text(json.dumps({"model": {"type": "minecraft:condition", "property": "minecraft:using_item", "on_false": model(""), "on_true": {
        "type": "minecraft:range_dispatch", "property": "minecraft:use_duration", "scale": 0.05, "fallback": model("_0"),
        "entries": [{"threshold": 0.65, "model": model("_1")}, {"threshold": 0.9, "model": model("_2")}]}}}, indent="\t") + "\n")
