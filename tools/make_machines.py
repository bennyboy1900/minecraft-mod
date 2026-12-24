"""Paints the big machines that fall from the sky: drinks, rubbish press, wheel of fortune and the pressed cube.

The sizes and places of the boxes are the ones in MachineRenderer.java. A box is unfolded the way the game does it.
"""
import os, random, struct, zlib

OUT = os.path.dirname(os.path.abspath(__file__)) + '/../src/main/resources/assets/lockout/textures/entity/'
FONT = {'D': '110101101101110', 'R': '110101110101101', 'I': '111010010010111', 'N': '101111111101101', 'K': '101101110101101', '1': '010110010010111', '2': '110001010100111', '3': '110001010001110'}


def rgb(h):
    return tuple(int(h[i:i + 2], 16) for i in (0, 2, 4))


def shade(c, f):
    return tuple(max(0, min(255, round(v * f))) for v in c[:3])


class Sheet:
    def __init__(self, w, h, seed):
        self.w, self.h = w, h
        self.px = [[(0, 0, 0, 0)] * w for _ in range(h)]
        self.r = random.Random(seed)

    def face(self, x0, y0, w, h, paint):
        for y in range(h):
            for x in range(w):
                c = paint(x, y, w, h)
                if c is not None:
                    self.px[y0 + y][x0 + x] = tuple(c[:3]) + ((c[3],) if len(c) > 3 else (255,))

    def box(self, u, v, w, h, d, all, **faces):
        """The six sides of a box, each with its own painter if it needs one."""
        at = {'top': (u + d, v, w, d), 'bottom': (u + d + w, v, w, d), 'right': (u, v + d, d, h), 'front': (u + d, v + d, w, h), 'left': (u + d + w, v + d, d, h), 'back': (u + 2 * d + w, v + d, w, h)}
        for name, place in at.items():
            self.face(*place, faces.get(name, all))

    def text(self, x0, y0, text, color):
        for i, ch in enumerate(text):
            for k, bit in enumerate(FONT[ch]):
                if bit == '1':
                    self.px[y0 + k // 3][x0 + i * 4 + k % 3] = rgb(color) + (255,)

    def save(self, name):
        raw = b''.join(b'\0' + b''.join(bytes(p) for p in row) for row in self.px)
        chunk = lambda k, d: struct.pack('>I', len(d)) + k + d + struct.pack('>I', zlib.crc32(k + d))
        open(OUT + name + '.png', 'wb').write(b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', struct.pack('>IIBBBBB', self.w, self.h, 8, 6, 0, 0, 0)) + chunk(b'IDAT', zlib.compress(raw, 9)) + chunk(b'IEND', b''))

    def metal(self, color, noise=0.025, rivets=0, streaks=True):
        """A painted sheet of metal: light above and left, dark below and right, a few scratches."""
        base = rgb(color)
        lines = {}

        def paint(x, y, w, h):
            f = 1 + self.r.uniform(-noise, noise) + 0.05 * (0.5 - y / max(1, h))
            if streaks:
                f += lines.setdefault((w, h, x), self.r.uniform(-0.02, 0.02))
            if x == 0 or y == 0:
                f += 0.16
            if x == w - 1 or y == h - 1:
                f -= 0.2
            if rivets and (x in (2, w - 3) and (y - 2) % rivets == 0 or y in (2, h - 3) and (x - 2) % rivets == 0) and w > 8 and h > 5:
                f += 0.3
            return shade(base, f)

        return paint


def hazard(sheet, below, a='F2B61E', b='26262A', band=(0, 6)):
    def paint(x, y, w, h):
        if band[0] <= y < band[1]:
            return shade(rgb(a) if (x + y) // 4 % 2 else rgb(b), 1 + sheet.r.uniform(-0.04, 0.04))
        return below(x, y, w, h)
    return paint


def vending():
    s = Sheet(128, 128, 5)
    red, dark, steel = s.metal('C22B2F'), s.metal('2A2D35'), s.metal('8E96A3')

    def inside(x, y, w, h):
        # Cold light from above falls on the back wall.
        if 2 <= x <= 14 and 6 <= y < 32:
            return shade((92, 150, 196), 1.25 - (y - 6) * 0.022 + s.r.uniform(-0.02, 0.02))
        return red(x, y, w, h)

    def side(x, y, w, h):
        # A big bubble picture on both sides.
        for cx, cy, r in ((3, 30, 2), (7, 22, 3), (4, 13, 2), (8, 8, 1)):
            d = (x - cx) ** 2 + (y - cy) ** 2
            if d <= r * r:
                return shade((255, 240, 224), 0.9 if d > (r - 1) ** 2 else 1.0) if d > (r - 1) ** 2 or (x, y) == (cx - 1, cy - 1) else shade((222, 74, 66), 1.1)
        return red(x, y, w, h)

    def grille(x, y, w, h):
        return shade((30, 32, 38), 1) if y % 3 == 1 and 3 < x < w - 4 and 4 < y < h - 5 else steel(x, y, w, h)

    s.box(0, 0, 22, 40, 11, red, front=inside, right=side, left=side, back=grille, top=steel, bottom=dark)
    s.box(68, 0, 2, 26, 5, red)

    def pad(x, y, w, h):
        if 1 <= x <= 5 and 1 <= y <= 7:
            return shade((20, 32, 30), 1.0)  # the little screen, the price hangs in front of it
        if 1 <= x <= 5 and 14 <= y <= 20 and (x - 1) % 2 == 0 and (y - 14) % 2 == 0:
            return (236, 232, 214)
        if x in (2, 3, 4) and y == 23:
            return (18, 18, 20)
        return dark(x, y, w, h)

    s.box(84, 0, 7, 26, 5, dark, front=pad)

    def sign(x, y, w, h):
        edge = x in (0, w - 1) or y in (0, h - 1)
        return (255, 214, 92) if edge else shade((214, 40, 44), 1.05 - 0.03 * y)

    s.box(0, 54, 22, 7, 5, red, front=sign)
    s.text(5 + 1 + 1, 54 + 5 + 1, 'DRINK', 'FFFFFF')

    def flap(x, y, w, h):
        if 3 <= x <= 15 and 2 <= y <= 5:
            return (12, 13, 16) if y > 2 else (150, 158, 170)
        return red(x, y, w, h)

    s.box(56, 54, 22, 8, 5, red, front=flap, bottom=dark)
    s.box(0, 70, 13, 1, 4, s.metal('C9D3DE', streaks=False))
    # Glass with two bright stripes.
    s.face(0, 80, 13, 26, lambda x, y, w, h: (255, 255, 255, 105) if (x + y) % 23 in (4, 5, 8) else (190, 226, 255, 34))
    s.save('machine_vending')


def press():
    s = Sheet(256, 256, 7)
    yellow, dark, steel, rust = s.metal('D9A21B', rivets=7), s.metal('33363D', rivets=6), s.metal('9AA2AD'), s.metal('5C6068')

    def headline(x, y, w, h):
        if 4 <= y <= 9 and 8 <= x <= 25:
            # A row of lamps, one for each thing that fits in.
            return (18, 20, 22) if y in (4, 9) or x in (8, 25) else (34, 38, 40)
        return hazard(s, yellow, band=(h - 3, h))(x, y, w, h)

    s.box(0, 0, 34, 14, 34, hazard(s, yellow, band=(11, 14)), front=headline, top=yellow, bottom=dark)
    s.box(0, 48, 34, 10, 34, hazard(s, dark, band=(0, 3)), top=lambda x, y, w, h: shade((70, 74, 82), 1 + s.r.uniform(-0.05, 0.05) - (0.25 if (x % 8 == 0 or y % 8 == 0) else 0)), bottom=dark)
    s.box(0, 96, 23, 7, 23, steel, bottom=lambda x, y, w, h: shade((128, 134, 142), 1.1 if (x // 3 + y // 3) % 2 else 0.8), front=hazard(s, steel, band=(4, 7)), back=hazard(s, steel, band=(4, 7)), left=hazard(s, steel, band=(4, 7)), right=hazard(s, steel, band=(4, 7)))

    def hole(x, y, w, h):
        d = min(x, y, w - 1 - x, h - 1 - y)
        return shade((8, 8, 10), 1 + d * 0.2) if d >= 3 else shade((150, 158, 168), 1.1 - d * 0.12)

    s.box(0, 130, 24, 3, 24, steel, top=hole)
    s.box(140, 0, 5, 28, 5, steel)
    s.box(140, 40, 8, 20, 8, s.metal('C6CDD6'))
    s.box(140, 80, 16, 6, 6, dark, front=lambda x, y, w, h: (10, 10, 12) if 2 <= x < w - 2 and 1 <= y < h - 1 else yellow(x, y, w, h))

    def wall(x, y, w, h):
        cx, cy = x - 17.5, y - 8.5
        d = (cx * cx + cy * cy) ** 0.5
        if d < 5:
            return (30, 30, 34) if d > 4 else (236, 232, 220) if not (abs(cx - cy) < 0.8 and cx < 0.6) else (206, 40, 36)
        if 3 <= x <= 9 and y % 4 == 1 and 4 < y < 24:
            return (34, 36, 42)
        return rust(x, y, w, h)

    s.box(140, 100, 24, 28, 3, rust, front=wall)
    s.box(200, 0, 4, 3, 4, lambda x, y, w, h: (255, 86, 60) if 0 < x < w - 1 else (214, 40, 30))
    s.save('machine_press')


def wheel():
    s = Sheet(256, 96, 11)
    wood = lambda x, y, w, h: shade((122, 74, 40), 1 + (0.1 if (x + y * 3) % 7 < 2 else 0) + s.r.uniform(-0.05, 0.05) - (0.2 if y == h - 1 or x == w - 1 else 0))
    gold = s.metal('E9B93A')

    def carpet(x, y, w, h):
        return (236, 190, 70) if y in (0, h - 1) else shade((150, 26, 34), 1 + s.r.uniform(-0.05, 0.05)) if h > 2 else (150, 26, 34)

    s.box(0, 0, 52, 5, 14, carpet, top=carpet)
    s.box(136, 0, 5, 62, 4, wood)
    s.box(160, 0, 10, 10, 4, gold)
    s.box(0, 24, 40, 4, 4, wood)
    s.save('machine_wheel')


def cube():
    s = Sheet(64, 32, 13)
    cs = ['6A625A', '7C7266', '58524C', '8A7A62', '5E6A70', '74584A', '4E5A50', '8C8478']

    def crushed(x, y, w, h):
        # Crumpled patches with a bright and a dark edge, tied up with two straps.
        k = (x // 3 * 7 + y // 3 * 13 + (x // 2) * (y // 4)) % len(cs)
        f = 1 + s.r.uniform(-0.1, 0.1) + (0.14 if x % 3 == 0 or y % 3 == 0 else -0.05)
        if x in (0, w - 1) or y in (0, h - 1):
            f -= 0.22
        return shade(rgb(cs[k]), f)

    s.box(0, 0, 14, 14, 14, crushed)
    s.save('machine_cube')


if __name__ == '__main__':
    vending()
    press()
    wheel()
    cube()
