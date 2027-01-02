"""Paints the bows of the events "Homing Arrows", "Swap Bow" and "Arrow Rider" in their four stages.

They are meant to pass for bows of the game: 16 x 16 pixels, wood, the usual shape and size, and only a few pixels in
the colour of the event. Painted here by hand, no picture of the game is used.

    python3 tools/make_bow.py
"""
import json
from pathlib import Path

from PIL import Image

ASSETS = Path(__file__).resolve().parents[1] / "src/main/resources/assets/lockout"
SIZE = 16
rgb = lambda h: tuple(int(h[i:i + 2], 16) for i in (0, 2, 4)) + (255,)

# Upper limb of each stage, the lower one is its mirror image along the diagonal from top left to bottom right.
# o outer edge, l light and m dark wood, d inner edge, g grip, s string. In capitals: in the colour of the event.
STAGES = {
    "": """
        ................
        ...........oOOO.
        ........oooLMLLD
        ......oolmldDDD.
        ....oGglddd..s..
        .....Ggd....s...
        ......g....s....
        ..........s.....
        .........s......""",
    "_0": """
        ................
        ................
        ...........oOOO.
        ........oooLMLLD
        ....oooolmldDDD.
        .....Gglddd...s.
        ......gd.....s..
        .............s..
        ............s...
        ...........s....
        ..........s.....""",
    "_1": """
        ................
        ................
        ............OOO.
        ........ooooLMLD
        ....oooolmlmDDD.
        .....Ggldddd..s.
        ......gd......s.
        .............s..
        .............s..
        ............s...
        ............s...
        ...........s....""",
    "_2": """
        ................
        ................
        ................
        .......oooooOOO.
        ....ooolmlmlLMLD
        .....GglddddDDD.
        ......gd......s.
        ..............s.
        ..............s.
        .............s..
        .............s..
        .............s..
        ............s...""",
}
# Where the arrow starts and ends on the diagonal.
ARROWS = {"_0": (1, 9), "_1": (2, 10), "_2": (3, 11)}
WOOD = dict(zip("olmd", map(rgb, "4a3717 8f6b2b 6a5020 2a1e0c".split())))
STEEL = dict(zip("Gg", map(rgb, "9a9a9a 6e6e6e".split())))

# Colours: outer edge, light, dark, inner edge, string, shine. Extras are pixels on top, mirrored like the limbs,
# and given relative to the tip of the bow or to the middle of the grip.
BOWS = {
    # Amethyst at the tips, and an eye in the grip that looks for somebody.
    "homing_bow": {
        "colors": "54398a b38ef3 8d6acc 3b2754 8a63c9 fecbe6",
        "tip": {(-2, -2): "L"},
        "grip": {(0, 0): "W", (1, 0): "L", (1, 1): "M", (0, -1): "O", (1, -1): "O", (-1, -1): "O"},
    },
    # An ender pearl in the grip.
    "swap_bow": {
        "colors": "0c3730 2ccdb1 14806f 032620 258474 b9fff0",
        "tip": {},
        "grip": {(-1, -1): "M", (0, -1): "L", (1, -1): "M", (0, 0): "W", (1, 0): "L", (2, 0): "D", (1, 1): "M", (2, 1): "D"},
    },
    # Feathers at the tips, gold in the grip.
    "rider_bow": {
        "colors": "97a3ad f4f7f9 cdd6dc 6d7983 a3adb5 ffffff",
        "tip": {(-3, -2): "M", (-4, -2): "O"},
        "grip": {(0, 0): "Y", (1, 0): "y", (0, -1): "y", (1, 1): "y", (-1, -1): "y"},
    },
}
GOLD = dict(zip("Yy", map(rgb, "fdf55f e9b115".split())))


def bow(style, stage):
    image = Image.new("RGBA", (SIZE, SIZE))
    edge, light, dark, inner, string, shine = map(rgb, style["colors"].split())
    paint = WOOD | STEEL | GOLD | {"O": edge, "L": light, "M": dark, "D": inner, "s": string, "W": shine}

    def dot(x, y, c, mirrored=True):
        for a, b in {(x, y), (y, x)} if mirrored else {(x, y)}:
            if 0 <= a < SIZE and 0 <= b < SIZE:
                image.putpixel((a, b), paint[c])

    rows = STAGES[stage].split()
    for y, row in enumerate(rows):
        for x, c in enumerate(row):
            if c != "." and x >= y:
                dot(x, y, c)
    tip = next((row.index("D"), y) for y, row in enumerate(rows) if row.endswith("LD"))
    for (x, y), c in style["tip"].items():
        dot(tip[0] + x, tip[1] + y, c)
    for (x, y), c in style["grip"].items():
        dot(5 + x, 5 + y, c)
    if stage:
        # A wooden arrow with its head and feathers in the colour of the event.
        start, end = ARROWS[stage]
        for i in range(start + 1, end + 1):
            dot(i, i, "d", False), dot(i + 1, i, "l", False)
        dot(start, start - 1, "W", False), dot(start, start, "M", False), dot(start + 1, start, "L", False)
        dot(end, end - 2, "L", False), dot(end - 2, end - 1, "M", False)
    return image


for base, style in BOWS.items():
    for stage in STAGES:
        name = base + stage
        bow(style, stage).save(ASSETS / f"textures/item/{name}.png")
        (ASSETS / f"models/item/{name}.json").write_text(json.dumps({"parent": "minecraft:item/bow", "textures": {"layer0": f"lockout:item/{name}"}}, indent="\t") + "\n")
    model = lambda n: {"type": "minecraft:model", "model": f"lockout:item/{base}{n}"}
    (ASSETS / f"items/{base}.json").write_text(json.dumps({"model": {"type": "minecraft:condition", "property": "minecraft:using_item", "on_false": model(""), "on_true": {
        "type": "minecraft:range_dispatch", "property": "minecraft:use_duration", "scale": 0.05, "fallback": model("_0"),
        "entries": [{"threshold": 0.65, "model": model("_1")}, {"threshold": 0.9, "model": model("_2")}]}}}, indent="\t") + "\n")
