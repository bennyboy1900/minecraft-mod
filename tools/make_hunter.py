"""The skin of the Hunter: a hood, a scarf over the mouth, a leather vest and a belt. Needs Pillow."""
import random
from pathlib import Path
from PIL import Image

OUT = Path(__file__).parent.parent / 'src/main/resources/assets/lockout/textures/entity/hunter.png'
rnd = random.Random(4)
img = Image.new('RGBA', (64, 64))

HOOD, HOOD_D, SKIN, SCARF = (58, 74, 52), (40, 53, 38), (205, 156, 122), (138, 40, 34)
VEST, SHIRT, BELT, GOLD = (104, 70, 43), (74, 80, 72), (48, 32, 22), (214, 172, 74)
PANTS, BOOT, GLOVE = (52, 52, 60), (62, 42, 29), (72, 48, 32)


def dot(x, y, c, noise=7):
    n = rnd.randint(-noise, noise)
    img.putpixel((x, y), tuple(max(0, min(255, v + n)) for v in c) + (255,))


def box(u, v, w, h, d, paint):
    """paint(side, x, y, w, h) gives the colour of every pixel of a box laid out like all skins, or None for a hole."""
    for side, x0, y0, sw, sh in (('top', u + d, v, w, d), ('bottom', u + d + w, v, w, d), ('right', u, v + d, d, h), ('front', u + d, v + d, w, h),
                                 ('left', u + d + w, v + d, d, h), ('back', u + d + w + d, v + d, w, h)):
        for y in range(sh):
            for x in range(sw):
                c = paint(side, x, y, sw, sh)
                if c: dot(x0 + x, y0 + y, c)


def shade(c, f):
    return tuple(int(v * f) for v in c)


def head(side, x, y, w, h):
    if side == 'top': return shade(HOOD_D, 0.9)
    if side == 'bottom': return SCARF if y < 4 else shade(SKIN, 0.8)
    if side == 'front':
        if y < 2: return shade((66, 42, 28), 1 if y else 0.8)
        if y == 2: return (66, 42, 28) if x in (0, 1, 6, 7) else shade(SKIN, 0.86)
        if y == 3: return (52, 33, 22) if x in (1, 2, 5, 6) else shade(SKIN, 0.94)
        if y == 4: return (238, 238, 232) if x in (1, 6) else (60, 104, 74) if x in (2, 5) else SKIN
        if y == 5: return shade(SKIN, 0.9) if x in (3, 4) else SKIN
        return shade(SCARF, 1 if y == 6 else 0.82)
    return shade(HOOD_D, 1 - y * 0.02) if y < 6 else shade(SCARF, 0.85)


def hood(side, x, y, w, h):
    if side == 'top': return shade(HOOD, 1.08 if 2 <= x <= 5 else 1)
    if side == 'bottom': return None
    if side == 'front': return shade(HOOD, 1.1) if y == 0 else shade(HOOD, 0.95) if x in (0, 7) or y == 1 and x in (1, 6) else None
    if side in ('right', 'left'): return shade(HOOD, 1.02 - 0.03 * y)
    return shade(HOOD, 1.05 - 0.04 * y - (0.12 if x in (3, 4) else 0))


def body(side, x, y, w, h):
    if side == 'top': return HOOD
    if side == 'bottom': return PANTS
    if y == 9: return GOLD if side == 'front' and x in (3, 4) else BELT
    if y > 9: return shade(PANTS, 1.05)
    if y < 1: return SCARF
    if side == 'front':
        # A strap across the chest, for the quiver on the back.
        if x == y - 1 or x == y - 2: return shade(BELT, 1.25)
        if x in (3, 4): return shade(SHIRT, 0.95)
        return shade(VEST, 1 - 0.02 * y)
    if side == 'back':
        if x == 8 - y or x == 9 - y: return shade(BELT, 1.25)
        return shade(VEST, 0.92 - 0.02 * y)
    return shade(VEST, 0.86)


def arm(side, x, y, w, h):
    if side == 'top': return shade(VEST, 1.1)
    if side == 'bottom': return GLOVE
    if y < 3: return shade(VEST, 1.08 - 0.06 * y)
    if y == 7: return shade(GLOVE, 0.75)
    if y > 7: return SKIN if y == 11 and side in ('front', 'right') else GLOVE
    return shade(SHIRT, 1 - 0.03 * y + (0.05 if x in (1, 2) else -0.05))


def leg(side, x, y, w, h):
    if side == 'top': return PANTS
    if side == 'bottom': return shade(BOOT, 0.6)
    if y == 7: return shade(BOOT, 1.3)
    if y > 7: return shade(BOOT, 1.05 - 0.05 * (y - 8))
    if 3 <= y <= 4 and side == 'front' and x in (1, 2): return shade(PANTS, 1.35)
    return shade(PANTS, 1.05 - 0.03 * y)


def cloak(side, x, y, w, h):
    """The shoulders of the hood, torn at the lower edge."""
    if side == 'top': return HOOD
    if side == 'bottom': return None
    end = 2 + (x * 7 + len(side)) % 2 + (3 if side == 'back' else 0)
    return shade(HOOD, 1 - 0.05 * y) if y < end else None


box(0, 0, 8, 8, 8, head)
box(32, 0, 8, 8, 8, hood)
box(16, 16, 8, 12, 4, body)
box(16, 32, 8, 12, 4, cloak)
for u, v in ((40, 16), (32, 48)): box(u, v, 4, 12, 4, arm)
for u, v in ((0, 16), (16, 48)): box(u, v, 4, 12, 4, leg)
OUT.parent.mkdir(parents=True, exist_ok=True)
img.save(OUT)
