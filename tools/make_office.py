"""The skins of the public order office, the bots of Manhunt. Needs Pillow."""
import random
from pathlib import Path
from PIL import Image

OUT = Path(__file__).parent.parent / 'src/main/resources/assets/lockout/textures/entity'
SKIN, WHITE, BLACK = (214, 164, 130), (236, 236, 230), (34, 34, 40)


def shade(c, f):
    return tuple(int(v * f) for v in c)


def skin(name, seed, parts):
    """parts: function by body part, each gives the colour of a pixel or None for a hole."""
    rnd = random.Random(seed)
    img = Image.new('RGBA', (64, 64))

    def box(u, v, w, h, d, paint):
        for side, x0, y0, sw, sh in (('top', u + d, v, w, d), ('bottom', u + d + w, v, w, d), ('right', u, v + d, d, h), ('front', u + d, v + d, w, h),
                                     ('left', u + d + w, v + d, d, h), ('back', u + d + w + d, v + d, w, h)):
            for y in range(sh):
                for x in range(sw):
                    c = paint(side, x, y)
                    if not c: continue
                    n = rnd.randint(-4, 4)
                    img.putpixel((x0 + x, y0 + y), tuple(max(0, min(255, v2 + n)) for v2 in c) + (255,))

    box(0, 0, 8, 8, 8, parts['head'])
    box(16, 16, 8, 12, 4, parts['body'])
    for u, v in ((40, 16), (32, 48)): box(u, v, 4, 12, 4, parts['arm'])
    for u, v in ((0, 16), (16, 48)): box(u, v, 4, 12, 4, parts['leg'])
    for key, spots, w, d in (('hat', ((32, 0),), 8, 8), ('coat', ((16, 32),), 8, 4), ('sleeve', ((40, 32), (48, 48)), 4, 4), ('trouser', ((0, 32), (0, 48)), 4, 4)):
        for u, v in spots:
            if key in parts: box(u, v, w, 8 if key == 'hat' else 12, d, parts[key])
    img.save(OUT / f'amt_{name}.png')


def face(hair, eye, skin_=SKIN, moustache=None, brow=None, mouth=None, wide=False, line=2):
    """line: how far the hair comes down over the forehead."""
    def paint(side, x, y):
        if side == 'top': return shade(hair, 1.05)
        if side == 'bottom': return shade(skin_, 0.8)
        if side == 'back': return shade(hair, 1 - 0.03 * y) if y < 7 else shade(skin_, 0.85)
        if side in ('left', 'right'):
            front = x >= 4 if side == 'right' else x < 4
            if y < line + 1 or not front and y < 6: return shade(hair, 0.95)
            return shade(skin_, 0.82 if y == 4 and x in (3, 4) else 0.93)
        if y < line: return hair
        if y == 3 and brow and x in (1, 2, 5, 6): return brow
        if wide and y == 3 and x in (1, 2, 5, 6): return WHITE
        if y == 4 and x in (1, 6): return WHITE
        if y == 4 and x in (2, 5): return eye
        if y == 5 and x in (3, 4): return shade(skin_, 0.86)
        if y == 6 and moustache and 1 < x < 6 or y == 5 and moustache and x in (2, 5): return moustache
        if y == 6 and mouth and x in mouth: return shade(skin_, 0.6)
        return shade(skin_, 1 - 0.015 * y)
    return paint


def cap(main, peak, badge=None, deep=2):
    def paint(side, x, y):
        if side == 'top': return shade(main, 1.1)
        if side == 'bottom': return None
        if side == 'front' and y == deep: return peak
        if side == 'front' and y == deep - 1 and badge and x in (3, 4): return badge
        return shade(main, 1 - 0.06 * y) if y < deep else peak if y == deep and side != 'back' and (x == 7 if side == 'right' else x == 0) else None
    return paint


def plain(main, end=12, below=None, hand=SKIN, cuff=None):
    def paint(side, x, y):
        if side == 'top': return shade(main, 1.05)
        if side == 'bottom': return hand
        if y >= end: return shade(hand, 1 - 0.02 * (y - end))
        if y == end - 1 and cuff: return cuff
        return shade(main, 1.05 - 0.02 * y - (0.06 if side in ('back', 'left') else 0))
    return paint


def legs(main, shoe, stripe=None, high=10):
    def paint(side, x, y):
        if side == 'top': return main
        if side == 'bottom': return shade(shoe, 0.6)
        if y >= high: return shade(shoe, 1.1 if y == high else 0.95)
        if stripe and side in ('left', 'right') and x in (1, 2): return stripe
        return shade(main, 1.03 - 0.02 * y)
    return paint


# ---------------------------------------------------------------- the speed camera: a grey box with a lens for a face
GREY, RED = (128, 132, 138), (196, 44, 40)


def camera(side, x, y):
    if side in ('top', 'bottom'): return shade(GREY, 1.15 if side == 'top' else 0.7)
    if side != 'front':
        if y in (0, 7): return shade(GREY, 0.8)
        if side == 'back': return shade(GREY, 0.75 if x in (2, 5) and 1 < y < 6 or y in (2, 5) and 1 < x < 6 else 0.95)
        return shade(GREY, 0.7 if y in (3, 5) and 1 < x < 6 else 0.98)
    if y == 0 or y == 7 or x in (0, 7): return shade(GREY, 0.82)
    if 1 <= y <= 4 and 1 <= x <= 4:
        if (x, y) == (2, 2): return (190, 226, 255)
        if x in (2, 3) and y in (2, 3): return (44, 70, 124)
        return BLACK
    if 1 <= y <= 3 and x in (5, 6): return (255, 244, 170) if y == 2 else (232, 214, 128)
    if y == 6: return RED if x % 2 else WHITE
    return GREY


def post(side, x, y):
    if side == 'top': return GREY
    if side == 'bottom': return shade(GREY, 0.7)
    if side == 'front' and 3 <= y <= 6 and 2 <= x <= 5:
        # A little sign: 30.
        return RED if y in (3, 6) or x in (2, 5) else WHITE if (x + y) % 2 else BLACK
    if (y + x) % 6 < 2 and y > 7: return RED
    return WHITE if y > 7 else shade((74, 80, 90), 1.05 - 0.03 * y)


skin('blitzer', 1, dict(head=camera, body=post, arm=plain((74, 80, 90), 9, hand=BLACK, cuff=RED), leg=legs((92, 96, 104), BLACK)))

# ---------------------------------------------------------------- the ticket inspector: peaked cap, moustache, bag across the shoulder
NAVY, GOLD = (38, 52, 96), (222, 182, 78)


def uniform(side, x, y):
    if side in ('top', 'bottom'): return NAVY
    if side == 'front':
        if y < 3 and x in (3, 4): return RED if y else WHITE
        if y < 2 and x in (2, 5): return WHITE
        if y in (4, 6, 8) and x == 3: return GOLD
        if y == 3 and x == 6: return GOLD
        if 7 <= y <= 9 and x in (0, 1): return (120, 78, 44)
    if y == 10: return BLACK
    if side == 'front' and x == 7 - y or side == 'back' and x == y: return (96, 62, 36)
    return shade(NAVY, 1.08 - 0.02 * y)


skin('kontrolleur', 2, dict(head=face((92, 62, 40), (54, 84, 120), moustache=(84, 54, 34), brow=(84, 54, 34)), hat=cap(NAVY, BLACK, GOLD),
                            body=uniform, arm=plain(NAVY, 10, cuff=GOLD), leg=legs((30, 40, 74), BLACK, (150, 40, 40))))

# ---------------------------------------------------------------- the caretaker: grey-blue coat, flat cap, a pencil and far too many keys
COAT, CORD = (92, 112, 124), (104, 84, 62)


def coat(side, x, y):
    if side in ('top', 'bottom'): return COAT
    if side == 'front':
        if y < 4 and x in (3, 4): return (176, 70, 56) if (x + y) % 2 else (224, 208, 190)
        if y == 3 and x == 6: return (240, 190, 60)
        if 4 <= y <= 5 and x in (5, 6): return shade(COAT, 0.75)
        if y == 9 and x == 1 or y == 10 and x in (0, 1, 2): return (226, 206, 120) if x != 1 or y == 9 else (190, 190, 196)
        if x == 3 and y % 2: return shade(COAT, 0.6)
    return shade(COAT, 1.04 - 0.02 * y)


skin('hausmeister', 3, dict(head=face((158, 156, 150), (74, 66, 54), (206, 148, 118), moustache=(178, 176, 170), brow=(170, 168, 162)), hat=cap((110, 92, 62), shade((110, 92, 62), 0.7)),
                            body=coat, arm=plain(COAT, 9), leg=legs(CORD, (58, 48, 40)), trouser=lambda s, x, y: shade(COAT, 0.95) if s not in ('top', 'bottom') and y < 3 else None))

# ---------------------------------------------------------------- the tax office: grey suit, glasses, a very straight parting
SUIT = (88, 88, 96)
clerk = face((62, 52, 44), (40, 60, 70), (222, 180, 150), mouth=(2, 3, 4, 5), line=2)


def glasses(side, x, y):
    if side == 'front' and (y in (3, 5) and x not in (3, 4) and 0 < x < 7 or y == 4 and x in (0, 3, 4, 7)): return BLACK
    if side == 'right' and y == 4 and x > 3 or side == 'left' and y == 4 and x < 4: return BLACK
    return (44, 36, 30) if side == 'top' and x == 5 else (62, 52, 44) if side == 'front' and y == 0 else None


def suit(side, x, y):
    if side in ('top', 'bottom'): return SUIT
    if side == 'front':
        if x in (3, 4) and 0 < y < 7: return shade((150, 32, 40), 1.1 - 0.05 * y)
        if y < 6 and abs(x - 3.5) < 2.6 - y * 0.3: return WHITE
        if y == 3 and x == 6: return (120, 200, 120)
        if y in (8, 10) and x == 4: return BLACK
    return shade(SUIT, 1.05 - 0.02 * y - (0.08 if (x + y * 0) % 2 else 0))


skin('finanzamt', 4, dict(head=clerk, hat=glasses, body=suit, arm=plain(SUIT, 10, cuff=WHITE), leg=legs(SUIT, (40, 28, 22))))

# ---------------------------------------------------------------- the inspection: hard hat, blue overall and a sticker on the chest
BLUE = (44, 92, 160)
STICKER = ('.OO.', 'OWBO', 'OBWO', '.OO.')


def overall(side, x, y):
    if side in ('top', 'bottom'): return BLUE
    if side == 'front':
        if 2 <= y <= 5 and 2 <= x <= 5:
            c = STICKER[y - 2][x - 2]
            if c != '.': return {'O': (240, 140, 40), 'W': (255, 214, 120), 'B': BLACK}[c]
        if y < 3 and x in (1, 6): return shade(BLUE, 0.7)
        if y == 0: return WHITE
        if 8 <= y <= 10 and x in (5, 6): return WHITE if y > 8 else (150, 110, 70)
    if y in (7,): return (214, 220, 226)
    return shade(BLUE, 1.05 - 0.02 * y)


skin('tuev', 5, dict(head=face((40, 34, 32), (60, 90, 60), (190, 138, 104), brow=(40, 34, 32), mouth=(3, 4, 5)), hat=cap((238, 238, 236), (206, 208, 212), (44, 92, 160)),
                     body=overall, arm=plain(BLUE, 9, hand=(224, 150, 50), cuff=(214, 220, 226)), leg=legs(BLUE, (54, 46, 40), high=9)))

# ---------------------------------------------------------------- the intern: a vest three sizes too big, a name tag and no plan
VEST, SHIRT = (232, 240, 60), (222, 222, 226)
MOP = (206, 142, 64)


def mop(side, x, y):
    if side == 'bottom': return None
    if side == 'top': return shade(MOP, 0.9 + 0.2 * ((x * 5 + y * 3) % 3 == 0))
    return shade(MOP, 1.05 - 0.04 * y) if y < 1 + (x * 5 + len(side)) % 3 + (2 if side == 'back' else 0) else None


def vest(side, x, y):
    if side == 'bottom': return None
    if side == 'top': return VEST
    if side == 'front' and x in (3, 4) and y != 9: return None
    if y in (5, 9): return (206, 212, 216)
    if side == 'front' and y in (2, 3) and x in (5, 6): return WHITE if y == 2 else RED
    return shade(VEST, 1 - 0.015 * y)


skin('praktikant', 6, dict(head=face(MOP, (70, 130, 190), (238, 192, 164), wide=True, mouth=(3, 4), line=1), hat=mop,
                           body=lambda s, x, y: SHIRT if s != 'front' or x not in (3, 4) else (90, 150, 210) if 0 < y < 5 else shade(SHIRT, 0.95), coat=vest,
                           arm=plain(SHIRT, 4, hand=(238, 192, 164)), leg=legs((74, 98, 140), (230, 230, 230)),
                           sleeve=lambda s, x, y: VEST if s not in ('bottom',) and y < 2 else None))
