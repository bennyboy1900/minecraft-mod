#!/usr/bin/env python3
"""Veins for "Kurz vor knapp": one sheet over the skin of a player, one that grows in from the edges of the screen. Needs Pillow.

White with alpha, the game gives them their colour. Every vein is one pixel wide and forks like a real one: thick where it
comes from the heart, thin at the ends."""
import math, os, random
from PIL import Image, ImageChops, ImageFilter

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '../src/main/resources/assets/lockout/textures')


# Drawn by hand, in pixels of the skin. x runs around the box: right side, front, left side, back. The first number is how strong it is.
HEAD = [(255, (6, 8), (6.5, 6), (5.5, 4.3), (6.5, 2.5)), (180, (6, 5), (4.2, 4), (3.4, 2.6)), (255, (18, 8), (17.5, 6), (18.5, 4.3), (17.5, 2.5)),
        (180, (18.2, 5), (20, 4), (20.6, 2.6)), (200, (7.4, 2.8), (8.6, 2.4), (9.4, 1.4)), (200, (16.6, 2.8), (15.4, 2.4), (14.7, 1.4)),
        (255, (28, 8), (27.5, 6), (28.4, 4.2)), (180, (27.6, 6.4), (26, 5.2))]
CHEST = [(255, (9, 4.5), (8, 3), (6.6, 1.7), (6, 0)), (255, (9, 4.5), (10, 2.7), (11.5, 1.6), (13.5, 0)), (255, (9, 4.5), (7, 5), (5, 4.1), (3, 4.6), (1.6, 3), (1.2, 0)),
         (230, (7, 5), (6, 7), (6.6, 9), (5.6, 11.5)), (170, (6, 7), (4.5, 8.4), (3, 9)), (255, (9, 4.5), (9.6, 6.5), (9, 8.6), (10, 11)),
         (190, (9.5, 6.4), (11.5, 7.4), (13, 9.6)), (170, (11.4, 1.6), (12.4, 3.4), (14.4, 4.4)),
         (255, (20, 0), (20.6, 3), (19.6, 6), (20.4, 9), (20, 11.5)), (200, (20.5, 2.8), (22.4, 4), (23.4, 6.4)), (200, (20.3, 3.4), (18.2, 4.4), (17, 7)),
         (170, (19.7, 6.2), (18.2, 8), (18.4, 10)), (170, (20.2, 8), (22, 9.6))]
ARM = [(255, (2, 0), (2.6, 3), (1.6, 6), (2.6, 9), (2.1, 12)), (220, (2.5, 3.4), (4.5, 5), (5.6, 8), (5, 11.5)), (190, (1.6, 6), (0.3, 8), (-0.7, 10.4)),
       (220, (6, 0), (6.6, 2.5), (5, 4.8)), (230, (10, 0), (9.4, 4), (10.6, 7), (10, 11)), (170, (9.6, 4.4), (7.9, 6.4), (7.6, 9)),
       (230, (14, 0), (13.4, 3.5), (14.6, 7), (13.7, 10.6)), (170, (13.5, 4), (12, 6))]
LEG = [(240, (6, 0), (5.4, 3), (6.6, 6), (6, 9)), (170, (5.6, 3), (4.2, 5), (4.5, 7)), (220, (2, 0), (2.6, 4), (1.7, 7.4)),
       (240, (14, 0), (14.6, 3), (13.4, 6), (14, 8.6)), (170, (14.5, 3), (15.8, 5)), (200, (10, 0), (9.4, 4), (10.4, 6.6))]


def skin():
    """Twice as fine as a skin, so that a vein is a line and not a stain."""
    N = 2
    img = Image.new('L', (64 * N, 64 * N))
    halo = Image.new('L', (64 * N, 64 * N))
    px, hx = img.load(), halo.load()

    def limb(u, v, w, h, d, veins):
        """One box of the model. Its four sides are one long strip, so a vein can run around the corner."""
        def put(to, x, y, a):
            if 0 <= y < h * N:
                X, Y = u * N + x % (2 * (w + d) * N), (v + d) * N + y
                to[X, Y] = max(to[X, Y], int(a))
        for a, *points in veins:
            last, parts = None, len(points) - 1
            for i in range(parts * 40):
                k, t = divmod(i, 40)
                (x0, y0), (x1, y1) = points[k], points[k + 1]
                x, y = x0 + (x1 - x0) * t / 40, y0 + (y1 - y0) * t / 40
                spot = int(math.floor(x * N)), int(math.floor(y * N))
                if spot == last: continue
                last = spot
                bright = a * (1 - 0.55 * i / (parts * 40))
                put(px, *spot, bright)
                for ox, oy in ((1, 0), (-1, 0), (0, 1), (0, -1)): put(hx, spot[0] + ox, spot[1] + oy, bright * 0.2)

    limb(0, 0, 8, 8, 8, HEAD)
    limb(16, 16, 8, 12, 4, CHEST)
    for u, v in ((40, 16), (32, 48)): limb(u, v, 4, 12, 4, ARM)
    for u, v in ((0, 16), (16, 48)): limb(u, v, 4, 12, 4, LEG)
    out = Image.new('RGBA', img.size, (255, 255, 255, 0))
    out.putalpha(ImageChops.lighter(img, halo))
    return out


def edge():
    """Bloodshot like an eye: veins that come in from the border and get thinner towards the middle."""
    W, H = 320, 180
    img = Image.new('L', (W, H))
    px = img.load()
    rnd = random.Random(5)

    def free(x, y):
        return math.hypot((x - W / 2) / (W / 2), (y - H / 2) / (H / 2))

    def grow(x, y, angle, left, a, depth):
        while left > 0 and a > 22:
            for ox, oy in ((0, 0), (1, 0), (0, 1)) if a > 200 else ((0, 0),):
                X, Y = int(x) + ox, int(y) + oy
                if 0 <= X < W and 0 <= Y < H: px[X, Y] = max(px[X, Y], int(a))
            x += math.cos(angle); y += math.sin(angle)
            to = math.atan2(H / 2 - y, W / 2 - x)
            off = math.atan2(math.sin(to - angle), math.cos(to - angle))
            angle += off * 0.03 + rnd.gauss(0, 0.26)
            a *= 0.972 if free(x, y) > 0.95 else 0.93
            left -= 1
            if depth and rnd.random() < 0.09: grow(x, y, angle + rnd.choice((-1, 1)) * rnd.uniform(0.5, 1), left * 0.7, a * 0.8, depth - 1)
    for i in range(54):
        t = (i + rnd.random() * 0.8) / 54 * 2 * (W + H)
        x, y = (t, 0) if t < W else (W - 1, t - W) if t < W + H else (2 * W + H - t, H - 1) if t < 2 * W + H else (0, 2 * (W + H) - t)
        # The corners have the most, the middle of the edges the least.
        grow(x, y, math.atan2(H / 2 - y, W / 2 - x) + rnd.gauss(0, 0.5), 20 + 55 * max(0, free(x, y) - 0.95) / 0.45, 235, 3)
    out = Image.new('RGBA', (W, H))
    glow = img.filter(ImageFilter.GaussianBlur(3)).load()
    o = out.load()
    for y in range(H):
        for x in range(W):
            f = min(1, max(0, (free(x, y) - 0.78) / 0.62))
            o[x, y] = (255, 255, 255, min(255, int(px[x, y] * 0.75 + glow[x, y] * 0.5 + 120 * f * f)))
    return out


os.makedirs(OUT + '/entity', exist_ok=True)
skin().save(OUT + '/entity/veins.png')
edge().save(OUT + '/event/veins_edge.png')
