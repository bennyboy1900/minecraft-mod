"""What the scripts share that paint people: a skin as a picture, with faces, hair and clothes. Everything is drawn here, nobody else's skin is used."""
import random

from PIL import Image

# Upper left corner of every limb in the picture, with width, height and depth: inner and outer layer.
LIMBS = {
    "head": ((0, 0), (32, 0), 8, 8, 8),
    "body": ((16, 16), (16, 32), 8, 12, 4),
    "right_arm": ((40, 16), (40, 32), 4, 12, 4),
    "left_arm": ((32, 48), (48, 48), 4, 12, 4),
    "right_leg": ((0, 16), (0, 32), 4, 12, 4),
    "left_leg": ((16, 48), (0, 48), 4, 12, 4),
}


def rgb(text):
    return tuple(int(text[i:i + 2], 16) for i in (0, 2, 4))


def shade(color, by):
    return tuple(max(0, min(255, int(c * by))) for c in color)


class Skin:
    def __init__(self, seed):
        self.image = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
        self.random = random.Random(seed)

    def place(self, limb, side, layer=0):
        (u, v), w, h, d = LIMBS[limb][layer], *LIMBS[limb][2:]
        return {
            "right": (u, v + d, d, h), "front": (u + d, v + d, w, h), "left": (u + d + w, v + d, d, h),
            "back": (u + 2 * d + w, v + d, w, h), "top": (u + d, v, w, d), "bottom": (u + d + w, v, w, d),
        }[side]

    def dot(self, limb, side, x, y, color, layer=0):
        u, v, w, h = self.place(limb, side, layer)
        if 0 <= x < w and 0 <= y < h:
            self.image.putpixel((u + x, v + y), (*color, 255))

    def fill(self, limb, side, color, y0=0, y1=99, x0=0, x1=99, layer=0, noise=0.05):
        """Cloth and skin are never one flat colour: a little noise, darker towards the lower edge."""
        _, _, w, h = self.place(limb, side, layer)
        for y in range(y0, min(y1, h)):
            for x in range(x0, min(x1, w)):
                by = 1.03 - 0.10 * y / h + self.random.uniform(-noise, noise)
                if side in ("right", "left"):
                    by -= 0.05
                self.dot(limb, side, x, y, shade(color, by), layer)

    def wrap(self, limb, color, y0=0, y1=99, layer=0, noise=0.05):
        for side in ("right", "front", "left", "back"):
            self.fill(limb, side, color, y0, y1, layer=layer, noise=noise)
        if y0 == 0:
            self.fill(limb, "top", color, layer=layer, noise=noise)
        if y1 >= LIMBS[limb][3]:
            self.fill(limb, "bottom", shade(color, 0.85), layer=layer, noise=noise)


def face(s, skin, eyes, brows, smile="smile"):
    s.wrap("head", skin, noise=0.025)
    for x, white in ((1, 1), (2, 0), (5, 0), (6, 1)):
        s.dot("head", "front", x, 4, (245, 245, 245) if white else eyes)
    for x in (1, 2, 5, 6):
        s.dot("head", "front", x, 3, brows)
    for x in (3, 4):
        s.dot("head", "front", x, 5, shade(skin, 0.86))
    mouth = shade(skin, 0.55)
    if smile == "grin":
        for x in (2, 3, 4, 5):
            s.dot("head", "front", x, 6, (250, 250, 250))
        s.dot("head", "front", 1, 6, mouth)
        s.dot("head", "front", 6, 6, mouth)
    elif smile == "smirk":
        for x in (3, 4, 5):
            s.dot("head", "front", x, 6, mouth)
        s.dot("head", "front", 6, 5, mouth)
    else:
        for x in (3, 4):
            s.dot("head", "front", x, 6, mouth)
        if smile == "smile":
            s.dot("head", "front", 2, 6, shade(skin, 0.75))
            s.dot("head", "front", 5, 6, shade(skin, 0.75))


def hair(s, color, style):
    if style == "bald":
        for x in range(8):
            for side in ("right", "left", "back"):
                for y in (3, 4):
                    s.dot("head", side, x, y, shade(color, s.random.uniform(0.9, 1.08)))
        return
    s.fill("head", "top", color, noise=0.09)
    long = {"short": 3, "side": 3, "long": 8, "bob": 6, "bun": 4, "curls": 5, "tail": 4}[style]
    for side in ("right", "left", "back"):
        s.fill("head", side, color, 0, long + (1 if side == "back" else 0), noise=0.09)
    s.fill("head", "front", color, 0, 1, noise=0.09)
    fringe = {"short": (0, 7), "side": (0, 1, 2, 3, 7), "long": (0, 1, 6, 7), "bob": (0, 1, 2, 5, 6, 7), "bun": (0, 7), "curls": (0, 2, 3, 5, 7), "tail": (0, 1, 7)}[style]
    for x in fringe:
        s.dot("head", "front", x, 1, shade(color, 0.95))
    if style in ("long", "bob"):
        for x in (0, 7):
            for y in range(1, 7):
                s.dot("head", "front", x, y, shade(color, 0.92))
    # The second layer gives it some volume.
    if style in ("curls", "long", "bob", "bun", "tail"):
        s.fill("head", "top", shade(color, 1.06), layer=1, noise=0.12)
        for side in ("right", "left", "back"):
            s.fill("head", side, shade(color, 1.05), 0, 2 if style in ("bun", "tail") else long - 1, layer=1, noise=0.12)
        if style == "curls":
            for x in range(8):
                if x % 3:
                    s.dot("head", "front", x, 0, shade(color, 1.1), 1)
        if style == "tail":
            s.fill("body", "back", color, 0, 5, 3, 5, layer=1, noise=0.09)
        if style == "long":
            s.fill("body", "back", color, 0, 4, 1, 7, layer=1, noise=0.09)


def trousers(s, color, shoes, skirt=False, skin=None):
    for leg in ("right_leg", "left_leg"):
        s.wrap(leg, color, 0, 10 if not skirt else 5)
        if skirt:
            s.wrap(leg, skin, 5, 10, noise=0.03)
        s.wrap(leg, shoes, 10, 12)


def top(s, color, skin, sleeves, extra, second):
    s.wrap("body", color)
    for arm in ("right_arm", "left_arm"):
        s.wrap(arm, skin, noise=0.03)
        s.wrap(arm, color, 0, sleeves)
    front = lambda x, y, c, layer=0: s.dot("body", "front", x, y, c, layer)
    if extra == "stripes":
        for y in (2, 3, 6, 7, 10):
            for side in ("front", "back", "left", "right"):
                for x in range(8):
                    s.dot("body", side, x, y, shade(second, s.random.uniform(0.95, 1.03)))
            for arm in ("right_arm", "left_arm"):
                if y < sleeves:
                    for side in ("front", "back", "left", "right"):
                        for x in range(4):
                            s.dot(arm, side, x, y, second)
    elif extra == "jacket":
        for x in (3, 4):
            for y in range(12):
                front(x, y, shade(second, 1.02 - 0.01 * y))
        for y in range(12):
            front(2, y, shade(color, 0.8))
            front(5, y, shade(color, 0.8))
    elif extra == "hoodie":
        for x in range(1, 7):
            front(x, 0, shade(color, 0.75))
        front(2, 2, second), front(5, 2, second), front(2, 3, second), front(5, 3, second)
        for x in range(1, 7):
            for y in (8, 9, 10):
                front(x, y, shade(color, 0.88))
        s.fill("body", "back", shade(color, 0.85), 0, 3, 1, 7, layer=1)
    elif extra == "heart":
        for x, y in ((2, 3), (3, 3), (5, 3), (4, 3), (2, 4), (3, 4), (4, 4), (5, 4), (3, 5), (4, 5)):
            front(x, y, second)
        front(3, 2, color), front(4, 2, color), front(2, 2, second), front(5, 2, second)
    elif extra == "check":
        for side in ("front", "back"):
            for x in range(8):
                for y in range(12):
                    if (x // 2 + y // 2) % 2:
                        s.dot("body", side, x, y, shade(second, s.random.uniform(0.94, 1.04)))
        for arm in ("right_arm", "left_arm"):
            for side in ("front", "back", "left", "right"):
                for x in range(4):
                    for y in range(sleeves):
                        if (x // 2 + y // 2) % 2:
                            s.dot(arm, side, x, y, second)
    elif extra == "creeper":
        for x, y in ((2, 2), (5, 2), (2, 3), (5, 3), (3, 4), (4, 4), (2, 5), (3, 5), (4, 5), (5, 5), (2, 6), (5, 6)):
            front(x, y, (18, 30, 18))
    elif extra == "scarf":
        for side in ("front", "back", "left", "right"):
            s.fill("body", side, second, 0, 2, layer=1)
        s.fill("body", "front", second, 2, 6, 5, 7, layer=1)
    elif extra == "tie":
        for x in (2, 5):
            front(x, 0, (240, 240, 240))
        for y in range(7):
            front(3, y, second), front(4, y, shade(second, 0.85))


def glasses(s, color):
    for x in (0, 1, 2, 5, 6, 7):
        s.dot("head", "front", x, 3, color, 1)
    for x in (0, 3, 4, 7):
        s.dot("head", "front", x, 4, color, 1)
    for side in ("right", "left"):
        for x in range(4):
            s.dot("head", side, x + (4 if side == "right" else 0), 3, color, 1)


def beard(s, color):
    for x in range(8):
        s.dot("head", "front", x, 7, color)
        if x in (0, 1, 6, 7):
            s.dot("head", "front", x, 6, color)
    for side in ("right", "left"):
        for x in range(3):
            for y in (5, 6, 7):
                s.dot("head", side, x + (5 if side == "right" else 0), y, color)


def cap(s, color):
    s.wrap("head", color, 0, 2, layer=1)
    for x in range(8):
        s.dot("head", "front", x, 2, shade(color, 0.7), 1)

