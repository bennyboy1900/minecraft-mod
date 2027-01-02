"""Everything for the event "London, UK": the tracksuit of the gang, their knife and the Glock.

    python3 tools/make_london.py [folder for a preview]

Writes textures/entity/london_zombie.png and london_skeleton.png (four pixels for every pixel of the model, the boxes stand in
LondonView), guns/knife.bin and guns/glock.bin, and the picture of the Glock for the slot.
"""
import math
import random
import struct
import sys
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw

from make_sniper import OUT, Part, picture

FINE, SIZE = 4, 128
BLACK, SEAM, WHITE, GOLD = (24, 24, 27), (13, 13, 15), (232, 232, 235), (222, 168, 52)
ZOMBIE = [(70, 122, 46), (81, 137, 53), (62, 109, 41), (93, 150, 61)]
BONE = [(196, 196, 198), (212, 212, 213), (180, 180, 183), (224, 224, 224)]


class Skin:
    def __init__(self, seed):
        self.im = Image.new('RGBA', (SIZE * FINE, SIZE * FINE), (0, 0, 0, 0))
        self.d = ImageDraw.Draw(self.im)
        self.r = random.Random(seed)

    def rect(self, x, y, w, h, c):
        """In pixels of the model."""
        self.d.rectangle([round(x * FINE), round(y * FINE), round((x + w) * FINE) - 1, round((y + h) * FINE) - 1], fill=c)

    def noise(self, x, y, w, h, colors, step=1.0, spread=0.05):
        n, m = round(w / step), round(h / step)
        for i in range(n):
            for j in range(m):
                c = self.r.choice(colors)
                f = 1 + self.r.uniform(-spread, spread)
                self.rect(x + i * step, y + j * step, step, step, tuple(min(255, int(v * f)) for v in c))

    def box(self, u, v, w, h, d, colors, **k):
        """All sides of a box. Returns where each of them begins."""
        at = {'up': (u + d, v, w, d), 'down': (u + d + w, v, w, d), 'right': (u, v + d, d, h), 'front': (u + d, v + d, w, h), 'left': (u + d + w, v + d, d, h), 'back': (u + 2 * d + w, v + d, w, h)}
        for s in at.values():
            self.noise(*s, colors, **k)
        return at

    def art(self, x, y, rows, color, size=0.25):
        for j, row in enumerate(rows):
            for i, c in enumerate(row):
                if c != '.':
                    self.rect(x + i * size, y + j * size, size, size, color if c == '#' else tuple(int(v * 0.72) for v in color))


CLOTH = [BLACK, (28, 28, 31), (21, 21, 24), (31, 31, 35)]
LEAF = ['.....#.....', '....###....', '....###....', '.##.###.##.', '.#########.', '###.###.###', '.##.###.##.', '..#######..', '...........', '.#########.', '...........', '..#######..']
SMALL = ['...#...', '##.#.##', '.#####.', '..###..', '.......', '.#####.']
# Two letters that hang in each other
LETTERS = ['...#####....#####...', '.###...######...###.', '.##.....####.....##.', '##.......##.........', '##.......##.........', '##....#####....#####', '##.......##.......##', '.##......###......##', '.###...######...###.', '...#####....#####...']


def face(s, at, zombie):
    x, y, _, _ = at['front']
    hole, deep = (16, 17, 18), (34, 36, 38)
    skin = ZOMBIE if zombie else BONE
    dark = tuple(int(v * 0.66) for v in skin[2])
    # Angry: the outer ends of the eyes are higher.
    for side in (0, 1):
        for k in range(10):
            lift = 0.25 * (k // 3)
            px = x + (3.25 - k * 0.25 if side == 0 else 4.5 + k * 0.25)
            s.rect(px, y + 4.25 - lift + 0.25, 0.25, 1.35, hole)
            s.rect(px, y + 4.25 - lift, 0.25, 0.3, dark)
        s.rect(x + (1.25 if side == 0 else 5.75), y + 4.5, 0.75, 0.5, deep)
    if zombie:
        s.rect(x + 3, y + 5.5, 2, 1, tuple(int(v * 0.78) for v in skin[2]))
        s.rect(x + 2, y + 7, 4, 0.5, tuple(int(v * 0.6) for v in skin[2]))
    else:
        s.rect(x + 3.25, y + 5.5, 1.5, 0.75, hole)
        s.rect(x + 3.75, y + 5.25, 0.5, 0.25, hole)
        s.rect(x + 0.75, y + 6.75, 6.5, 0.5, (70, 70, 73))
        for k in range(7):
            s.rect(x + 1 + k, y + 6.5, 0.25, 1, (70, 70, 73))
        for w in ('left', 'right'):
            a = at[w]
            s.rect(a[0] + (0 if w == 'left' else 5), a[1] + 6.5, 3, 0.5, (120, 120, 123))


def cloth(s, *a):
    at = s.box(*a, CLOTH, step=1, spread=0.1)
    for x, y, w, h in at.values():
        s.rect(x, y + h - 0.25, w, 0.25, SEAM)
    return at


def stripes(s, at, side, top=True, until=None):
    """Three of them down the outside, and over the shoulder."""
    x, y, w, h = at[side]
    for k in range(3):
        px = x + 0.5 + k * 1.25
        for j in range(int((until or h) * 2)):
            s.rect(px, y + j * 0.5, 0.5, 0.5, s.r.choice([WHITE, (222, 222, 226), (240, 240, 242)]))
    if top:
        u, v, a, b = at['up']
        for k in range(3):
            # On the picture of the top z runs downwards, and the outside is left or right.
            s.rect(u if side == 'right' else u + a - 2, v + (0.5 + k * 1.25 if side == 'left' else 3 - k * 1.25), 2, 0.5, WHITE)


def skin(zombie):
    s = Skin(7 if zombie else 8)
    flesh = ZOMBIE if zombie else BONE
    head = s.box(0, 0, 8, 8, 8, flesh)
    face(s, head, zombie)
    # ---- cap
    crown = cloth(s, 0, 16, 9, 5, 9)
    x, y, w, h = crown['front']
    s.art(x + 2, y + 1, LETTERS, GOLD)
    for side in ('left', 'right'):
        x, y, w, h = crown[side]
        for k, c in enumerate(((20, 74, 52), (190, 30, 34), (20, 74, 52))):
            s.rect(x + (2 if side == 'left' else 0), y + 3 + k * 0.5, 7, 0.5, c)
    x, y, w, h = crown['back']
    s.rect(x + 2.5, y + 3, 4, 2, SEAM)
    cloth(s, 36, 16, 8, 1, 8)
    cloth(s, 32, 0, 10, 1, 4)
    cloth(s, 0, 112, 2, 1, 2)
    # ---- tracksuit
    cloth(s, 0, 32, 8, 12, 4)
    jacket = cloth(s, 24, 32, 8, 11, 4)
    x, y, w, h = jacket['front']
    s.rect(x + 3.75, y, 0.5, h - 0.5, WHITE)
    s.rect(x + 4.25, y + 3, 0.25, 0.75, (150, 150, 155))
    s.art(x + 4.75, y + 2.5, LEAF, WHITE)
    for side in ('front', 'back', 'left', 'right'):
        x, y, w, h = jacket[side]
        s.rect(x, y + h - 1, w, 0.25, SEAM)
    collar = cloth(s, 48, 32, 7, 2, 5)
    x, y, w, h = collar['front']
    s.rect(x + 2.5, y, 2, h, flesh[2])
    for u, outer in ((0, 'right'), (32, 'left')):
        s.box(u, 48, 4, 12, 4, flesh)
        sleeve = cloth(s, u + 16, 48, 4, 9, 4)
        stripes(s, sleeve, outer, until=7.75)
        for side in ('front', 'back', 'left', 'right'):
            x, y, w, h = sleeve[side]
            s.rect(x, y + 7.75, w, 0.25, SEAM)
    for u, outer in ((0, 'right'), (16, 'left')):
        leg = cloth(s, u, 64, 4, 10, 4)
        stripes(s, leg, outer, False)
        if outer == 'left':
            x, y, w, h = leg['front']
            s.art(x + 0.5, y + 2, LEAF, WHITE)
    # ---- shoes: black with a white sole and a white toe
    shoe = s.box(32, 64, 4, 3, 6, CLOTH, spread=0.1)
    for side in ('front', 'back', 'left', 'right'):
        x, y, w, h = shoe[side]
        s.noise(x, y + 2, w, 1, [(206, 206, 208), (190, 190, 194), (220, 220, 222)])
    x, y, w, h = shoe['front']
    s.noise(x, y + 1, w, 1, [(206, 206, 208), (222, 222, 224)])
    x, y, w, h = shoe['up']
    for k in range(3):
        s.rect(x + 0.5, y + 2 + k, 3, 0.5, WHITE)
    for side in ('left', 'right'):
        x, y, w, h = shoe[side]
        s.art(x + 2, y + 0.25, SMALL, WHITE)
    s.box(60, 64, 1, 1, 1, [GOLD, (240, 196, 84), (196, 138, 34)], step=0.5, spread=0.05)
    s.box(68, 64, 1, 1, 1, [(190, 134, 32), (168, 112, 24)], step=0.5, spread=0.05)
    return s.im


# ------------------------------------------------------------------ weapons, z is where they point, y is up, the hand is at the origin

def knife():
    p = Part('knife', 31)
    p.plate([(-3.4, -0.7), (-3.6, 0.1), (-3.2, 0.8), (1.0, 0.75), (1.0, -0.65), (-1.2, -0.85)], 0.55, 0.15, '1c1c20')
    for z in (-2.5, -1.2, 0.1):
        p.tube([(-0.6, 0.2), (0.6, 0.2)], '8d9099', axis='x', n=6, at=(0.02, z))
    p.box(-0.75, -1.1, 1.0, 0.75, 1.1, 1.6, '2a2b30', 0.15)
    # The blade: dark, and bright along the edge. Its back is cut off towards the tip.
    p.plate([(1.6, 0.95), (7.2, 0.95), (9.0, 0.35), (10.6, -0.75), (9.6, -0.8), (1.6, -0.55)], 0.22, 0.08, '4a4d55', 1.15)
    p.plate([(1.9, -0.5), (9.7, -0.75), (10.6, -0.75), (9.0, -1.2), (7.0, -1.35), (1.9, -1.2)], 0.12, 0.06, 'd5d8de', 1.2)
    p.decal([(2.4, 0.5), (6.6, 0.5), (7.0, 0.25), (2.4, 0.2)], 0.23, '2b2d33')
    return p


BORE = 2.1


def frame():
    """Grip, trigger and the part below the slide. The hand is in the middle of the grip."""
    p = Part('frame', 32)
    p.plate([(-2.5, 1.2), (-3.0, 0.6), (-2.3, -0.6), (-2.9, -2.6), (-3.4, -4.3), (-3.2, -4.8), (0.1, -4.8), (0.6, -3.0), (1.0, -1.2), (1.3, 0.1), (7.6, 0.1), (7.9, 0.5), (7.9, 1.2)], 0.95, 0.25, '202126')
    for i in range(6):
        y, z = -0.9 - i * 0.58, -0.85 - i * 0.16
        p.decal([(z + 1.25, y), (z - 1.25, y), (z - 1.3, y - 0.3), (z + 1.2, y - 0.3)], 0.96, '121215')
    p.plate([(-3.3, -4.75), (-3.4, -5.3), (0.3, -5.3), (0.2, -4.75)], 1.0, 0.15, '33353c')
    p.plate([(1.2, 0.2), (1.1, -1.9), (1.6, -2.3), (4.0, -2.2), (4.6, -1.6), (4.6, 0.2), (4.1, 0.2), (4.0, -1.5), (3.7, -1.75), (1.9, -1.8), (1.7, -1.5), (1.75, 0.2)], 0.45, 0.12, '202126')
    p.plate([(2.3, 0.2), (2.9, 0.2), (2.75, -0.7), (3.05, -1.4), (2.6, -1.5), (2.25, -0.7)], 0.22, 0.05, '4b4e57')
    for z in (5.2, 6.1, 7.0):
        p.both(0.9, 0.15, z, 1.0, 0.55, z + 0.45, '0d0d10')
    p.both(0.95, 0.75, 0.4, 1.06, 1.05, 2.2, '565a63')
    # What the slide uncovers when it runs back: barrel and spring
    p.tube([(-0.5, 0.5), (8.2, 0.5)], '9a9ca5', y=BORE + 0.2, n=8)
    p.hollow(0, 8.25, 0.5, 0.3, 0.9, 'b9bcc4', BORE + 0.2, 8, True)
    p.tube([(1.0, 0.3), (7.9, 0.3)], '6b6e77', y=BORE - 0.55, n=6)
    return p


def slide():
    p = Part('slide', 33)
    steel, edge = '3a3c44', '4a4d56'
    for s in (1, -1):
        a, b = sorted((s * 0.6, s * 1.05))
        p.box(a, 1.2, -3.0, b, 3.1, 8.0, steel, 0.1)
    p.box(-0.95, 2.85, -3.0, 0.95, 3.45, 0.8, edge, 0.25)
    p.box(-0.95, 2.85, 3.3, 0.95, 3.45, 8.0, edge, 0.25)
    p.box(-0.3, 2.85, 0.8, 0.95, 3.45, 3.3, edge, 0.15)
    p.box(-0.9, 1.25, -3.1, 0.9, 3.2, -2.6, '2b2d33', 0.15)
    # Ribs to pull it back, the mark and the sights
    for i in range(6):
        p.both(1.03, 1.4, -2.5 + i * 0.42, 1.1, 2.95, -2.3 + i * 0.42, '16171a')
    p.decal([(4.2, 2.5), (6.6, 2.5), (6.6, 2.1), (4.2, 2.1)], 1.06, '7f838d')
    for s in (1, -1):
        p.box(min(s * 0.25, s * 0.7), 3.4, -2.7, max(s * 0.25, s * 0.7), 3.95, -2.2, '121215')
        p.box(s * 0.47 - 0.1, 3.6, -2.74, s * 0.47 + 0.1, 3.8, -2.7, 'f0f0f0')
    p.box(-0.18, 3.4, 7.2, 0.18, 3.95, 7.6, '121215')
    p.box(-0.1, 3.65, 7.16, 0.1, 3.85, 7.2, 'f0f0f0')
    return p


def casing():
    p = Part('casing', 34)
    p.tube([(-0.7, 0.34), (-0.5, 0.34), (-0.45, 0.28), (0.7, 0.32)], 'd0a040', n=6)
    return p


def write(name, parts):
    with open(OUT / f'guns/{name}.bin', 'wb') as f:
        f.write(struct.pack('>i', len(parts)))
        for p in parts:
            f.write(struct.pack('>i', len(p.faces)))
            for c, glow, q in p.faces:
                f.write(struct.pack('>I12f', 0xFF << 24 | int(c[0]) << 16 | int(c[1]) << 8 | int(c[2]), *q.ravel()))
            print(name, p.name, len(p.faces), 'faces')


def icon(parts, wide, middle, turn, size=32):
    im = np.asarray(picture(parts, turn, size, wide, middle, 12)).astype(float)
    solid = im[..., 3] > 88
    px = np.zeros((size, size, 4), np.uint8)
    px[solid, :3] = np.clip(im[solid, :3] * 1.5 + 12, 0, 255)
    px[solid, 3] = 255
    return Image.fromarray(px, 'RGBA')


def main():
    for zombie in (True, False):
        skin(zombie).save(OUT / f'textures/entity/london_{"zombie" if zombie else "skeleton"}.png', optimize=True)
    gun, blade = [frame(), slide()], [knife()]
    write('glock', gun + [casing()])
    write('knife', blade)
    icon(gun, 15, (0, -0.9, 2.3), (-90, 0, 25)).save(OUT / 'textures/item/glock.png')
    if len(sys.argv) > 1:
        to = Path(sys.argv[1])
        to.mkdir(parents=True, exist_ok=True)
        views = [picture(gun, (-90, 0), 500, 14, (0, -0.7, 2.4), 2, '8f9aa5'), picture(gun, (-140, 25), 500, 13, (0, -0.7, 2.4), 2, '8f9aa5'), picture(gun, (40, 20), 500, 13, (0, -0.7, 2.4), 2, '8f9aa5'),
                 picture(blade, (-90, 0), 500, 16, (0, 0, 3.5), 2, '8f9aa5'), picture(blade, (-140, 25), 500, 15, (0, 0, 3.5), 2, '8f9aa5'), Image.open(OUT / 'textures/item/glock.png').resize((500, 500), Image.NEAREST)]
        sheet = Image.new('RGB', (1500, 1000), (139, 139, 139))
        for i, v in enumerate(views):
            sheet.paste(v.convert('RGB') if i < 5 else v, (i % 3 * 500, i // 3 * 500), None if i < 5 else v)
        sheet.save(to / 'weapons.png')
        both = Image.new('RGB', (1024, 360), (120, 120, 120))
        for i, n in enumerate(('zombie', 'skeleton')):
            t = Image.open(OUT / f'textures/entity/london_{n}.png')
            both.paste(t.crop((0, 0, 512, 360)), (i * 512, 0), t.crop((0, 0, 512, 360)))
        both.resize((2048, 720), Image.NEAREST).save(to / 'skins.png')


if __name__ == '__main__':
    main()
