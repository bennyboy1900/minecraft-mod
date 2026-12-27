#!/usr/bin/env python3
"""Draws everything of the nanobots event that is not made of corners: the metal of the bots, the plates of the armour,
the slit one looks through, the pieces of the wheel and its icons."""
import json
import math
import pathlib
import random

from PIL import Image, ImageChops, ImageDraw, ImageFilter

OUT = pathlib.Path("src/main/resources/assets/lockout/textures")
GUI = OUT / "gui" / "nano"
WHITE = (255, 255, 255, 255)


def save(img, path, blur=False):
    path.parent.mkdir(parents=True, exist_ok=True)
    img.save(path)
    if blur:
        path.with_suffix(".png.mcmeta").write_text(json.dumps({"texture": {"blur": True}}) + "\n")


def metal(w, h, base, seed, brushed=5):
    """Brushed dark steel."""
    rnd = random.Random(seed)
    img = Image.new("RGBA", (w, h))
    rows = [rnd.randint(-brushed, brushed) for _ in range(w)]
    for y in range(h):
        for x in range(w):
            n = rows[x] + rnd.randint(-3, 3)
            img.putpixel((x, y), tuple(max(0, min(255, c + n)) for c in base) + (255,))
    return img


def bot():
    """Left half: the three kinds of side a capsule has. Top right: bare metal for joint and tips, and white for light."""
    s = 128
    img = metal(s, s, (46, 50, 57), 1)
    d = ImageDraw.Draw(img)
    facet = s / 6
    for i in range(3):
        x0, x1 = round(i * facet), round((i + 1) * facet) - 1
        # Edges catch the light, that is what makes six sides out of a round thing.
        d.line((x0, 0, x0, 63), fill=(104, 111, 122, 255))
        d.line((x1, 0, x1, 63), fill=(22, 24, 28, 255))
        for y in (12, 34, 56):
            d.line((x0 + 1, y, x1 - 1, y), fill=(16, 18, 21, 255))
            d.line((x0 + 1, y + 1, x1 - 1, y + 1), fill=(84, 90, 99, 255))
        if i != 1:
            d.rectangle((x0 + 6, 18, x1 - 6, 29), fill=(30, 33, 38, 255), outline=(14, 15, 18, 255))
        else:
            d.rectangle((x0 + 5, 40, x1 - 5, 43), fill=(14, 15, 18, 255))
            d.rectangle((x0 + 5, 47, x1 - 5, 50), fill=(14, 15, 18, 255))
        d.rectangle((x0 + 1, 57, x1 - 1, 63), fill=(70, 75, 84, 255))
    joint = metal(48, 32, (120, 127, 138), 2)
    img.paste(joint, (68, 0))
    ImageDraw.Draw(img).rectangle((98, 8, 122, 30), fill=WHITE)
    save(img, OUT / "entity" / "nanobot.png")


def plates():
    """Four kinds of plates in the top left quarter, white light at the bottom right."""
    s = 128
    img = metal(s, s, (38, 41, 47), 3, 4)
    d = ImageDraw.Draw(img)
    for t in range(4):
        x, y = t % 2 * 32, t // 2 * 32
        d.rectangle((x, y, x + 31, y + 31), outline=(18, 20, 23, 255))
        d.line((x + 1, y + 1, x + 30, y + 1), fill=(96, 103, 114, 255))
        d.line((x + 1, y + 1, x + 1, y + 30), fill=(78, 84, 94, 255))
        dark, light = (17, 19, 22, 255), (82, 88, 98, 255)
        if t == 0:
            d.line((x + 6, y + 16, x + 25, y + 16), fill=dark, width=2)
            d.line((x + 6, y + 18, x + 25, y + 18), fill=light)
        elif t == 1:
            d.polygon([(x + 16 + 9 * math.cos(math.radians(60 * k)), y + 16 + 9 * math.sin(math.radians(60 * k))) for k in range(6)], outline=dark, fill=(48, 52, 59, 255))
        elif t == 2:
            d.line((x + 6, y + 24, x + 24, y + 6), fill=dark, width=2)
            d.line((x + 8, y + 25, x + 25, y + 8), fill=light)
        else:
            for k in range(3):
                d.rectangle((x + 8, y + 9 + k * 6, x + 23, y + 11 + k * 6), fill=dark)
    d.rectangle((64, 64, 127, 127), fill=WHITE)
    save(img, OUT / "entity" / "nanobot_plate.png")


# ---------------------------------------------------------------------- wheel

SIZE = 960
#: Pixels of the pictures per unit of the screen.
K = 4


def arc_mask(r0, r1, degrees, gap, ss=2):
    """A piece of a ring around the top, with straight gaps of the same width inside and outside."""
    n = SIZE * ss
    c = n / 2
    big = Image.new("L", (n, n), 0)
    d = ImageDraw.Draw(big)
    d.ellipse((c - r1 * K * ss, c - r1 * K * ss, c + r1 * K * ss, c + r1 * K * ss), fill=255)
    d.ellipse((c - r0 * K * ss, c - r0 * K * ss, c + r0 * K * ss, c + r0 * K * ss), fill=0)
    if degrees < 360:
        wedge = Image.new("L", (n, n), 0)
        w = ImageDraw.Draw(wedge)
        half = math.radians(degrees / 2)
        g = gap / 2 * K * ss
        # The tip of the wedge moves out so that its sides are parallel to the cut.
        ty = c - g / math.sin(half)
        far = 3 * n
        points = [(c, ty)]
        steps = 24
        for i in range(steps + 1):
            a = -half + 2 * half * i / steps
            points.append((c + math.sin(a) * far, ty - math.cos(a) * far))
        w.polygon(points, fill=255)
        big = ImageChops.multiply(big, wedge)
    return big


def rounded(mask, r, ss=2):
    """Takes the points off the corners."""
    m = mask.filter(ImageFilter.GaussianBlur(r * K * ss))
    return m.point(lambda v: 255 if v > 127 else 0)


def white(mask):
    img = Image.new("RGBA", mask.size, (255, 255, 255, 0))
    img.putalpha(mask)
    return img


def small(mask, ss=2):
    return mask.resize((mask.width // ss, mask.height // ss), Image.LANCZOS)


def wheel():
    for count in (7, 3):
        mask = rounded(arc_mask(66, 108, 360 / count, 3), 1.6)
        save(white(small(mask)), GUI / f"seg{count}.png", True)
        inner = mask.filter(ImageFilter.MinFilter(9))
        save(white(small(ImageChops.subtract(mask, inner))), GUI / f"seg{count}_edge.png", True)
    for count in (1, 2, 3, 4):
        save(white(small(rounded(arc_mask(46.5, 62, 360 / count, 2.5), 0.8))), GUI / f"ring{count}.png", True)
    save(white(small(arc_mask(0, 44, 360, 0))), GUI / "hub.png", True)


# ---------------------------------------------------------------------- icons

S = 8


class Pen:
    """White lines with round ends on a field of 64."""

    def __init__(self, width=4.2):
        self.img = Image.new("L", (64 * S, 64 * S), 0)
        self.d = ImageDraw.Draw(self.img)
        self.w = width

    def line(self, *points, w=None, fill=255):
        w = w or self.w
        p = [(x * S, y * S) for x, y in points]
        self.d.line(p, fill=fill, width=round(w * S), joint="curve")
        for x, y in p:
            r = w * S / 2
            self.d.ellipse((x - r, y - r, x + r, y + r), fill=fill)

    def shape(self, *points, fill=255):
        self.d.polygon([(x * S, y * S) for x, y in points], fill=fill)

    def ring(self, x, y, r, w=None):
        w = w or self.w
        self.arc(x, y, r, 0, 360, w)

    def arc(self, x, y, r, a, b, w=None):
        n = max(8, int(abs(b - a) / 5))
        self.line(*[(x + r * math.cos(math.radians(a + (b - a) * i / n)), y + r * math.sin(math.radians(a + (b - a) * i / n))) for i in range(n + 1)], w=w)

    def dot(self, x, y, r, fill=255):
        self.d.ellipse(((x - r) * S, (y - r) * S, (x + r) * S, (y + r) * S), fill=fill)

    def save(self, name):
        save(white(self.img.resize((64, 64), Image.LANCZOS)), GUI / f"{name}.png", True)


def curve(a, b, c, n=16):
    return [((1 - t) ** 2 * a[0] + 2 * (1 - t) * t * b[0] + t * t * c[0], (1 - t) ** 2 * a[1] + 2 * (1 - t) * t * b[1] + t * t * c[1]) for t in (i / n for i in range(n + 1))]


def icons():
    p = Pen()  # pickaxe
    p.line((14, 52), (40, 24), w=5.4)
    top = curve((14, 15), (42, 8), (54, 48))
    low = curve((54, 48), (44, 20), (14, 15))
    p.shape(*top, *low)
    p.line(*top, w=2)
    p.save("mine")

    p = Pen()  # axe
    p.line((14, 53), (43, 17), w=5.4)
    p.shape((33, 13), (46, 24), (56, 40), (44, 43), (32, 37), (24, 25))
    p.shape(*curve((56, 40), (40, 46), (24, 25)), (35, 13))
    p.save("wood")

    p = Pen()  # ear of wheat
    p.line((32, 57), (32, 14), w=3.4)
    for y in (18, 28, 38):
        for s in (-1, 1):
            a, c = (32 + 3 * s, y + 8), (32 + 15 * s, y - 6)
            p.shape(*curve(a, (32 + 2 * s, y - 5), c), *curve(c, (32 + 17 * s, y + 6), a))
    p.shape(*curve((32, 16), (25, 9), (32, 3)), *curve((32, 3), (39, 9), (32, 16)))
    p.save("food")

    p = Pen(4)  # crosshair
    p.ring(32, 32, 18)
    for dx, dy in ((0, -1), (0, 1), (-1, 0), (1, 0)):
        p.line((32 + dx * 12, 32 + dy * 12), (32 + dx * 27, 32 + dy * 27))
    p.dot(32, 32, 3.2)
    p.save("hunt")

    p = Pen(5)  # magnifier
    p.ring(27, 27, 16)
    p.line((39, 39), (54, 54), w=7)
    p.save("find")

    def shield(p, k=1.0):
        half = [(32, 32 - 25 * k), *curve((32 + 7 * k, 32 - 20 * k), (32 + 13 * k, 32 - 17 * k), (32 + 21 * k, 32 - 17 * k)), *curve((32 + 21 * k, 32 - 17 * k), (32 + 23 * k, 32 + 14 * k), (32, 32 + 26 * k))]
        return half + [(64 - x, y) for x, y in reversed(half)]
    p = Pen(4.4)
    o = shield(p, 0.96)
    p.line(*o, o[0])
    p.shape(*[(x, y) for x, y in shield(p, 0.6) if x >= 32], (32, 48))
    p.save("defend")

    p = Pen(5)  # back to me
    p.arc(33, 35, 18, -120, 150)
    p.shape((8, 21), (27, 9), (29, 31))
    p.save("recall")

    p = Pen(4)  # a crowd that waits
    for i in range(7):
        a = math.radians(60 * i)
        x, y = (32, 32) if i == 6 else (32 + 18 * math.cos(a), 32 + 18 * math.sin(a))
        p.shape(*[(x + 7.5 * math.cos(math.radians(60 * k + 30)), y + 7.5 * math.sin(math.radians(60 * k + 30))) for k in range(6)])
    p.save("idle")

    p = Pen(3.6)  # the cube of the panel
    hexagon = [(32 + 25 * math.cos(math.radians(60 * k - 90)), 32 + 25 * math.sin(math.radians(60 * k - 90))) for k in range(6)]
    p.line(*hexagon, hexagon[0])
    for k in (1, 3, 5):
        p.line((32, 32), hexagon[k])
    p.shape((32, 32), hexagon[1], hexagon[2], hexagon[3])
    p.save("swarm")

    p = Pen(4)  # a skull
    p.dot(32, 27, 20)
    p.shape((20, 38), (44, 38), (43, 54), (21, 54))
    for x in (24, 40):
        p.dot(x, 28, 5.6, 0)
    p.shape((32, 34), (28.5, 41), (35.5, 41), fill=0)
    for x in (28, 36):
        p.line((x, 48), (x, 56), w=2.4, fill=0)
    p.save("prey_monsters")

    p = Pen(4)  # a paw
    p.shape(*curve((14, 50), (18, 30), (32, 30)), *curve((32, 30), (46, 30), (50, 50)), *curve((50, 50), (42, 60), (32, 53)), *curve((32, 53), (22, 60), (14, 50)))
    for x, y in ((12, 27), (24, 15), (40, 15), (52, 27)):
        p.dot(x, y, 6.6)
    p.save("prey_animals")

    p = Pen(4.4)  # everything that moves
    for s in (-1, 1):
        p.line((32 - 20 * s, 8), (32 + 13 * s, 46), w=5)
        p.line((32 + 5 * s, 50), (32 + 20 * s, 36), w=4.4)
        p.line((32 + 14 * s, 47), (32 + 21 * s, 56), w=5.4)
    p.save("prey_both")


def visor():
    """The rest of the helmet seen from inside: plates that leave a wide slit open."""
    w, h, ss = 960, 540, 1
    rnd = random.Random(9)
    img = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    r = 27
    rows = []
    for row in range(-1, int(h / (r * 1.5)) + 2):
        for col in range(-1, int(w / (r * 1.732)) + 2):
            rows.append((col * r * 1.732 + (row % 2) * r * 0.866, row * r * 1.5))
    # Far from the middle first, so the inner ones lie on top.
    rows.sort(key=lambda p: -math.hypot((p[0] - w / 2) / w, (p[1] - h / 2) / h))
    for x, y in rows:
        e = (abs(x - w / 2) / (w / 2)) ** 3.4 + (abs(y - h / 2) / (h / 2)) ** 3.4
        e += rnd.uniform(-0.07, 0.07)
        if e < 0.86:
            continue
        k = 1.0 if e > 1.02 else 0.72
        lum = rnd.randint(16, 34)
        pts = [(x + r * k * math.cos(math.radians(60 * i + 30)), y + r * k * math.sin(math.radians(60 * i + 30))) for i in range(6)]
        inner = [(x + r * k * 0.72 * math.cos(math.radians(60 * i + 30)), y + r * k * 0.72 * math.sin(math.radians(60 * i + 30))) for i in range(6)]
        d.polygon(pts, fill=(lum // 2, lum // 2, lum // 2 + 2, 255))
        for i in range(6):
            j = (i + 1) % 6
            shade = lum + round(26 * max(0, math.cos(math.radians(60 * i + 60 + 110))))
            d.polygon([pts[i], pts[j], inner[j], inner[i]], fill=(shade, shade + 1, shade + 4, 255))
        d.polygon(inner, fill=(lum + 6, lum + 8, lum + 12, 255))
        if rnd.random() < 0.13:
            a = math.radians(rnd.choice((30, 90, 150)))
            dx, dy = math.cos(a) * r * k * 0.4, math.sin(a) * r * k * 0.4
            d.line((x - dx, y - dy, x + dx, y + dy), fill=(53, 230, 255, 255), width=3)
    glow = Image.new("RGBA", (w, h), (53, 230, 255, 0))
    a = img.getchannel("A")
    bright = Image.merge("RGB", img.split()[:3]).convert("L").point(lambda v: 255 if v > 150 else 0)
    glow.putalpha(ImageChops.multiply(bright, a).filter(ImageFilter.GaussianBlur(7)).point(lambda v: min(255, v * 2)))
    shadow = Image.new("RGBA", (w, h), (4, 6, 8, 0))
    shadow.putalpha(a.filter(ImageFilter.GaussianBlur(26)).point(lambda v: round(v * 0.75)))
    done = Image.alpha_composite(Image.alpha_composite(shadow, img), glow)
    save(done, GUI / "visor.png", True)


if __name__ == "__main__":
    bot()
    plates()
    wheel()
    icons()
    visor()
