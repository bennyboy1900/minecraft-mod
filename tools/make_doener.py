"""Builds the kebab with everything on it: bread, meat, six toppings and three sauces as parts that are put together in the game,
each of them in six states from whole to nearly gone. Also the spit, the grill and the knife of the stand. After the pictures Ben has made.

    python3 tools/make_doener.py
"""
import colorsys, importlib.util, json, math, os, random

ROOT = os.path.dirname(os.path.abspath(__file__))
spec = importlib.util.spec_from_file_location('stuff', ROOT + '/make_stuff.py')
stuff = importlib.util.module_from_spec(spec)
spec.loader.exec_module(stuff)
rgb, shade, png, OUT = stuff.rgb, stuff.shade, stuff.png, stuff.ROOT

SIZE = 128
# Every material has a square of 16 pixels, the print on the paper a big one below.
TILES = {
    'bread': ['f6d592', 'edc67c', 'e3b566', 'f9dea2', 'd9a655'],
    'toast': ['c98f45', 'b97d38', 'd9a655', 'a86c2c'],
    'crumb': ['f4e3ba', 'eed7a4', 'e6caa0', 'f9ecc9'],
    'beef': ['6b3a22', '7d4629', '5a2f1a', '8c5230', '4b2615'],
    'chicken': ['d9a765', 'c8924f', 'e6bd80', 'b57d3d', 'efcf9a'],
    'falafel': ['8a6a2c', '9c7b35', '75591f', '6f7a35', 'ab8a40'],
    'salad': ['6fbf2a', '86d63a', '55a01f', '9be34f', '458a18'],
    'tomato': ['d8301c', 'ec4630', 'bf2414', 'f26a4c'],
    'onion': ['f3e6f2', 'e3c8e2', 'b06bb0', 'fbf4fa', '9a4f9c'],
    'cucumber': ['b9e07c', 'd0ee9c', '4f9a3a', 'c4e68a', '3d822b'],
    'cabbage': ['7a2f86', '94429f', '652272', 'ad5bb6'],
    'feta': ['fbfaf4', 'efece0', 'ffffff', 'e4e0d2'],
    'herb': ['f4f8e8', 'e9f2d6', '7fb04a', 'f9fbf0', 'dcebc2'],
    'garlic': ['fdf3d3', 'f8e8b8', 'fff9e6', 'f1dca0'],
    'hot': ['ff6a12', 'f24a0c', 'ff8a2a', 'e03606', 'ffa53d'],
    'paper': ['f4eeea', 'ece4df', 'f8f4f1', 'e3dad5'],
}
PRINT = (0, 64)

CHEF = '''
................................r...............
..........rrrrrr................r...............
........rrrwwwwr..............rrrrr.............
.......rrwwwwwwr................r...............
.......rwwwwrrrr.............rrrrrrrr...........
.......rrrrrwwwr.............rrrrrrrr...........
.......rrwwwwwwr.............rwwwwwwr...........
.......rrwwwwrwrr.............rrrrrrr...........
.......rrwwwwrwwr.............rrrrrrr...........
........rwwwwwwrr......rr.....rwwwwwr...........
........rwwwrrrrr....rrrwr.....rrrrr............
.........rwwwwwr...rrrwrr......rrrrr............
........rrrrrrrr..rrwrrr.......rwwwr............
......rrrwrrrrrwrrrwrr..........rrr.............
.....rrwwwrwwrwwwwwrr...........rrr.............
....rrwwwwrwwrwwwrrr............rwr.............
....rwwwwwrrrrwwrr..............rrr.............
....rwwrwrrrrrrrr................r..............
....rwwrwrrrrrrr................rrr.............
....rwwrrrrrrrrr..............rrrrrrr...........
................................................
..rrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrr......
'''


def texture(name, bread=None):
    r = random.Random(5)
    px = [[(0, 0, 0, 0)] * SIZE for _ in range(SIZE)]
    for i, (tile, colors) in enumerate(TILES.items()):
        u, v = i % 8 * 16, i // 8 * 16
        cs = [rgb(c) for c in colors]
        for y in range(16):
            for x in range(16):
                c = shade(r.choice(cs), 1 + r.uniform(-0.03, 0.03))
                if bread and tile in ('bread', 'toast', 'crumb'):
                    c = bread(x, y, tile, r)
                px[v + y][u + x] = c + (255,)
    # The print: 56 pixels for the width of the paper, 34 for its height.
    lines = CHEF.strip('\n').split('\n')
    for y in range(40):
        for x in range(56):
            c = shade(rgb('f1ebe7'), 1 + r.uniform(-0.025, 0.025))
            j, i = y - 9, x - 6
            if 0 <= j < len(lines) and 0 <= i < len(lines[j]) and lines[j][i] == 'r':
                c = shade(rgb('b3201a'), 1 + r.uniform(-0.06, 0.06))
            px[PRINT[1] + y][PRINT[0] + x] = c + (255,)
    png(OUT + f'textures/item/stuff/{name}.png', px)


class Part:
    def __init__(self, stage):
        self.stage, self.list = stage, []
        self.r = random.Random(9)

    def uv(self, tile, w, h, at=None):
        i = list(TILES).index(tile)
        u, v = i % 8 * 16, i // 8 * 16
        w, h = min(16, w), min(16, h)
        x = min(at, 16 - w) if at is not None else self.r.randint(0, int(16 - w))
        y = self.r.randint(0, int(16 - h))
        return [round(k * 16 / SIZE, 4) for k in (u + x, v + y, u + x + w, v + y + h)]

    def box(self, a, b, tile, faces='nsewud', top=None, along=False, light=0):
        if b[1] - a[1] < 0.05:
            return
        dx, dy, dz = (max(0.6, b[i] - a[i]) for i in range(3))
        size = {'north': (dx, dy), 'south': (dx, dy), 'east': (dz, dy), 'west': (dz, dy), 'up': (dx, dz), 'down': (dx, dz)}
        e = {'from': [round(v, 3) for v in a], 'to': [round(v, 3) for v in b], 'faces': {}}
        for side, (w, h) in size.items():
            if side[0] in faces:
                e['faces'][side] = {'uv': self.uv(top if top and side == 'up' else tile, w, h, a[0] if along else None), 'texture': '#t'}
        self.list.append(e)


BITES = 5


def limit(stage, x):
    """How high the kebab still is at this place after so many bites."""
    y = 99
    round_ = lambda cx, cy, r: cy - math.sqrt(max(0, r * r - (x - cx) ** 2)) if abs(x - cx) < r else 99
    if stage >= 1:
        y = min(y, round_(4.6, 15.6, 3.7))
    if stage >= 2:
        y = min(y, round_(10.6, 16.2, 4.4))
    if stage >= 3:
        y = min(y, round_(7.4, 13, 4), round_(14, 13, 3.2))
    if stage >= 4:
        y = min(y, 8.2 - 0.9 * ((x * 1.7) % 1.9 > 0.9) - 2.4 * max(0, 1 - abs(x - 5) / 4))
    if stage >= 5:
        y = min(y, 4.6 - 0.8 * ((x * 1.3) % 1.7 > 0.8) - 1.4 * max(0, 1 - abs(x - 10) / 4))
    return y


def arch(x, low, high):
    return low + (high - low) * math.sqrt(max(0, 1 - ((x - 8) / 7.2) ** 2))


# The paper gets narrower towards the bottom: from, to, and its outer walls there.
ROWS = ((0, 2, 2.6, 13.4, 5.9, 10.1), (2, 4.4, 1.9, 14.1, 5.3, 10.7), (4.4, 6.6, 1.2, 14.8, 4.8, 11.2), (6.6, 8.6, 0.6, 15.4, 4.4, 11.6))


def base(stage):
    p = Part(stage)
    step = lambda h: round(h * 1.4) / 1.4
    # Two flat breads, the one at the back stands higher.
    for i in range(14):
        x = 1 + i
        cut = limit(stage, x + 0.5)
        back, front = step(arch(x + 0.5, 8.6, 15.9)), step(arch(x + 0.5, 8.3, 10.6))
        for z0, z1, high in ((9.7, 11, back), (5, 6.2, front)):
            top = min(high, cut)
            bitten = cut < high
            p.box((x, 6.6, z0), (x + 1, top, z1), 'bread' if i % 3 else 'toast', faces='nsewu', top='crumb' if bitten else 'bread', along=True)
            # The edge is baked darker.
            if not bitten:
                p.box((x - 0.02, top - 0.5, z0 - 0.06), (x + 1.02, top + 0.06, z1 + 0.06), 'toast' if (i * 7 + int(z0)) % 5 < 2 else 'bread', along=True)
            # Deeper down it follows the paper. Nobody sees that before a lot of it is gone.
            if stage >= 3:
                for y0, y1, x0, x1, za, zb in ROWS[:3]:
                    a, b = max(x, x0 + 0.4), min(x + 1, x1 - 0.4)
                    if b > a:
                        z = za + 0.25 if z0 < 8 else zb - 1.35
                        p.box((a, y0 + 0.2, z), (b, min(y1, cut), z + 1.1), 'bread', faces='nsewu', top='crumb', along=True)
    # The ends of the pocket.
    for x in (0.9, 14.1):
        p.box((x, 6.6, 5.7), (x + 1, min(9.4, limit(stage, 8 + (x - 7.5))), 10.3), 'bread', along=True)
    paper(p, stage)
    return p.list


def paper(p, stage):
    """Thin walls all around. Torn off strip by strip, so they are made of strips."""
    p.box((2.6, 0, 5.9), (13.4, 0.1, 10.1), 'paper')
    u = lambda x: round((PRINT[0] + (15.4 - x) / 14.8 * 56) * 16 / SIZE, 4)
    v = lambda y: round((PRINT[1] + (8.6 - y) / 8.6 * 40) * 16 / SIZE, 4)
    thin = 0.25
    for y0, y1, x0, x1, z0, z1 in ROWS:
        strips = 1 if stage < 2 else 10
        for i in range(strips):
            a, b = x0 + (x1 - x0) * i / strips, x0 + (x1 - x0) * (i + 1) / strips
            top = y1
            if stage >= 2:
                top = min(y1, {2: 8.6 - 1.4 * (i > 5) - 0.7 * (i % 2), 3: 7.8 - 1.7 * (i % 3 == 0) - 1.2 * (i > 6), 4: 6.4 - 1.5 * (i % 3 == 1), 5: 3.6 - 1.1 * (i % 3 == 0)}[stage])
            if top <= y0 + 0.05:
                continue
            for front in (True, False):
                z = (z0, z0 + thin) if front else (z1 - thin, z1)
                # The other side has the same print, so that it is seen from everywhere.
                p.box((a, y0, z[0]), (b, top, z[1]), 'paper')
                p.list[-1]['faces']['north' if front else 'south']['uv'] = [u(b), v(top), u(a), v(y0)] if front else [u(16 - a), v(top), u(16 - b), v(y0)]
            if i in (0, strips - 1):
                for x in {(x0, x0 + thin) if i == 0 else None, (x1 - thin, x1) if i == strips - 1 else None} - {None}:
                    p.box((x[0], y0, z0), (x[1], top, z1), 'paper')
        # The step to the next wider part.
        if y0:
            p.box((x0, y0, z0), (x1, y0 + 0.02, z1), 'paper', faces='d')


COLS = 9


def slot(col, row):
    """Middle of a place on the filling and how high the meat is there. Row 0 is the front."""
    x = 1.9 + (col + 0.5) * 12.2 / COLS
    lift = (col * 5 + row * 3) % 4 * 0.28
    return x, (7.1, 8.8)[row], arch(x, 8.5, (11.2, 13.2)[row]) + lift - 0.5


def filling(stage):
    p = Part(stage)
    r = random.Random(3)
    for col in range(COLS):
        for row in range(2):
            x, z, y = slot(col, row)
            cut = limit(stage, x)
            top = min(y, cut)
            p.box((x - 0.68, 6.6, z - 0.86), (x + 0.68, top, z + 0.86), '%', faces='nsewu')
            if stage >= 3:
                # The narrow part inside the paper.
                a, b = max(x - 0.68, 3), min(x + 0.68, 13)
                if b > a:
                    p.box((a, 1.2, max(z - 0.86, 6.3)), (b, min(top, 6.6), min(z + 0.86, 9.7)), '%', faces='nsewu')
            if y < cut and (col + row) % 2 == 0:
                s = r.uniform(0.42, 0.56)
                dx, dz = r.uniform(-0.2, 0.2), r.uniform(-0.2, 0.2)
                p.box((x - s + dx, y, z - s + dz), (x + s + dx, y + 2 * s * 0.8, z + s + dz), '%')
    return p.list


class Meat(Part):
    pass


# Which place on the filling belongs to what. Two rows, front first.
PLACES = {'tomato': [(0, 0), (3, 0), (6, 0)], 'onion': [(1, 0), (7, 0), (7, 1)], 'cabbage': [(2, 0), (8, 0), (3, 1)], 'feta': [(4, 0), (5, 1), (1, 1)], 'cucumber': [(5, 0), (4, 1)], 'salad': [(0, 1), (2, 1), (6, 1), (8, 1)]}


def topping(name, stage):
    p = Part(stage)
    p.r = random.Random(name)
    for i, (col, row) in enumerate(PLACES[name]):
        x, z, y = slot(col, row)
        y -= 0.25
        if y + 0.6 > limit(stage, x):
            continue
        r = p.r
        j = lambda k: r.uniform(-k, k)
        if name == 'salad':
            for k in range(3):
                dx, dz, s = (k - 1) * 0.55, j(0.35), r.uniform(0.5, 0.75)
                p.box((x + dx - s, y + 0.2 + k % 2 * 0.5, z + dz - s), (x + dx + s, y + 1.1 + k % 2 * 0.7, z + dz + s), name)
            # A leaf hangs over the front.
            if row and stage < 3:
                p.box((x - 1, y + 1.2, z - 0.4), (x + 0.3, y + 1.5, z + 1), name)
        elif name == 'tomato':
            p.box((x - 0.85, y, z - 0.9), (x + 0.85, y + 1.7, z + 0.7), name)
        elif name == 'onion':
            for k in range(2):
                p.box((x - 0.9, y + k * 0.75, z - 0.7 + k * 0.3), (x + 0.9, y + 0.45 + k * 0.75, z + 0.6), name)
        elif name == 'cabbage':
            for k in range(4):
                dx = (k - 1.5) * 0.45
                p.box((x + dx - 0.2, y, z - 0.9 + (k % 2) * 0.3), (x + dx + 0.2, y + 1 + (k * 3 % 4) * 0.25, z + 0.7), name)
        elif name == 'feta':
            for dx, dz, s, up in ((-0.4, -0.2, 0.55, 0), (0.55, 0.3, 0.42, 0), (0, 0.1, 0.4, 1)):
                p.box((x + dx - s, y + up, z + dz - s), (x + dx + s, y + up + 2 * s, z + dz + s), name)
        else:
            p.box((x - 1, y + 0.1, z - 0.8), (x + 1, y + 1.9, z - 0.3), 'cucumber')
            p.box((x - 0.7, y, z), (x + 1.1, y + 1.5, z + 0.5), 'cucumber')
    return p.list


SAUCES = {'herb': (0.0, 0.9, 1), 'garlic': (2.1, 0.75, 0), 'hot': (4.2, 1.0, 2)}


def sauce(name, stage):
    """A line that winds over everything and runs down over the bread and the paper in three places."""
    p = Part(stage)
    phase, wide, drip = SAUCES[name]
    n = 24
    for i in range(n):
        x = 1.9 + i * 12.2 / (n - 1)
        z = 7.75 + 1.25 * math.sin(i * 0.7 + phase)
        front = arch(x, 8.5, 11.2) + 0.75
        y = front + (z - 6.6) / 2.4 * (arch(x, 8.5, 13.2) - arch(x, 8.5, 11.2)) + 0.3 + SAUCES[name][2] * 0.12
        if y > limit(stage, x):
            continue
        p.box((x - 0.52, y - 0.75, z - wide / 2), (x + 0.52, y + 0.2, z + wide / 2), name)
    for k in range(3):
        x = 2.6 + drip * 1.25 + k * 4.1
        top = arch(x, 8.3, 10.6) + 0.15
        if top > limit(stage, x):
            continue
        p.box((x - 0.45, top - 0.5, 4.85), (x + 0.45, top + 0.18, 6.4), name)
        p.box((x - 0.36, max(6.2, top - 2.2 - k % 2 * 0.9), 4.25), (x + 0.36, top, 4.95), name)
    return p.list


def models():
    look = stuff.display(0.9, 0.5, 0.62, gui_rot=(24, 205, 0), first_rot=(0, 190, 0), third_rot=(0, 180, 0))
    keep = lambda name, tex, elements: json.dump({'gui_light': 'side', 'textures': {'t': 'lockout:item/stuff/' + tex, 'particle': 'lockout:item/stuff/' + tex}, 'elements': elements, 'display': look},
                                                open(OUT + f'models/item/stuff/doener/{name}.json', 'w'), separators=(',', ':'))
    os.makedirs(OUT + 'models/item/stuff/doener', exist_ok=True)
    child = lambda name, parent, tex: json.dump({'parent': 'lockout:item/stuff/doener/' + parent, 'textures': {'t': 'lockout:item/stuff/' + tex, 'particle': 'lockout:item/stuff/' + tex}}, open(OUT + f'models/item/stuff/doener/{name}.json', 'w'), separators=(',', ':'))
    uv = Part.uv
    for stage in range(BITES + 1):
        keep(f'base_{stage}', 'doener', base(stage))
        for rare in ('gold', 'rainbow'):
            child(f'base_{rare}_{stage}', f'base_{stage}', 'doener_' + rare)
        for meat in ('beef', 'chicken', 'falafel'):
            Part.uv = lambda self, tile, w, h, at=None, meat=meat: uv(self, meat if tile == '%' else tile, w, h, at)
            keep(f'{meat}_{stage}', 'doener', filling(stage))
        Part.uv = uv
        for name in PLACES:
            keep(f'{name}_{stage}', 'doener', topping(name, stage))
        for name in SAUCES:
            keep(f'{name}_{stage}', 'doener', sauce(name, stage))


def dispatch():
    """Which parts are there is written in the item, how much is left comes from the time it is being eaten."""
    model = lambda name: {'type': 'minecraft:model', 'model': 'lockout:item/stuff/doener/' + name}
    flag = lambda index, yes, no=None: {'type': 'minecraft:condition', 'property': 'minecraft:custom_model_data', 'index': index, 'on_true': yes, 'on_false': no or {'type': 'minecraft:empty'}}

    def whole(stage):
        parts = [{'type': 'minecraft:select', 'property': 'minecraft:custom_model_data', 'index': 0, 'cases': [{'when': rare, 'model': model(f'base_{rare}_{stage}')} for rare in ('gold', 'rainbow')], 'fallback': model(f'base_{stage}')},
                 {'type': 'minecraft:select', 'property': 'minecraft:custom_model_data', 'index': 1, 'cases': [{'when': meat, 'model': model(f'{meat}_{stage}')} for meat in ('chicken', 'falafel')], 'fallback': model(f'beef_{stage}')}]
        for i, name in enumerate(list(PARTS)):
            parts.append(flag(i, model(f'{name}_{stage}')))
        return {'type': 'minecraft:composite', 'models': parts}

    stuff.item('doener', stuff.using({'type': 'minecraft:range_dispatch', 'property': 'minecraft:use_duration', 'remaining': False, 'fallback': whole(0),
                                      'entries': [{'threshold': t, 'model': whole(i + 1)} for i, t in enumerate(TIMES)]}, whole(0)))


# The same order as in Doener.java, and the ticks of the bites.
PARTS = ['salad', 'tomato', 'onion', 'cucumber', 'cabbage', 'feta', 'herb', 'garlic', 'hot']
TIMES = [13, 26, 39, 52, 65]


# ------------------------------------------------------------------ the stand

def spit():
    s = stuff.Sheet(31, 128)
    r = random.Random(4)
    meat = stuff.patches(['7d4629', '6b3a22', '8c5230', '9d6238', '5a2f1a', 'a8703f'])
    fat = stuff.patches(['c99a62', 'b98650', 'd8b07a', '9d6238'])
    steel = stuff.patches(['b9bcc0', 'c9ccd0', 'a5a8ad'])
    parts = [stuff.box(s, (7.6, -2, 7.6), (8.4, 27, 8.4), steel)]
    # Slices on top of each other, thick at the top and thin at the bottom, none of them straight.
    y, i = 1, 0
    while y < 23:
        t = (y - 1) / 22
        wide = 4.2 + 7.6 * t ** 0.8 if t < 0.86 else 11 - 5 * (t - 0.86) / 0.14
        high = r.choice((1.2, 1.6, 2))
        wide += r.uniform(-0.6, 0.6)
        for e in stuff.octagon(s, wide, wide * 0.27, y, y + high, fat if i % 4 == 3 else meat):
            dx, dz = r.uniform(-0.25, 0.25), r.uniform(-0.25, 0.25)
            if 'rotation' not in e:
                e['from'][0] += dx; e['to'][0] += dx; e['from'][2] += dz; e['to'][2] += dz
            parts.append(e)
        y += high
        i += 1
    parts.append(stuff.box(s, (6.4, 23, 6.4), (9.6, 24.4, 9.6), stuff.patches(['d8301c', 'ec4630', 'bf2414'])))
    parts.append(stuff.box(s, (7, 24.4, 7), (9, 25.6, 9), stuff.patches(['6fbf2a', '55a01f'])))
    png(OUT + 'textures/item/stuff/doener_spit.png', s.px)
    stuff.save('doener_spit', 'doener_spit', parts, stuff.display(0.5, 0.4, 0.4))
    stuff.item('doener_spit', stuff.plain('doener_spit'))

    s = stuff.Sheet(32, 128)
    dark, edge = stuff.patches(['6e7278', '7b8087', '62666c']), stuff.patches(['9da1a7', 'afb3b9'])
    hot = lambda x, y, w, h, r: rgb(r.choice(['ff8a1e', 'ffb13d', 'ff6a12'])) if y % 3 else rgb('5a2a12')
    parts = [
        stuff.box(s, (1, -2, 2), (15, 0, 15), {'side': edge, 'end': steel}),
        stuff.box(s, (2, 0, 13), (14, 26, 15.5), {'side': dark, 'end': edge}),
        stuff.box(s, (1, 26, 4), (15, 27.5, 15.5), {'side': edge, 'end': edge}),
        stuff.box(s, (3, 2, 12.7), (13, 25, 13), hot, only=('north',), light=15),
        stuff.box(s, (1.6, 0, 11.5), (2.2, 26, 15), edge), stuff.box(s, (13.8, 0, 11.5), (14.4, 26, 15), edge),
    ]
    # Meat that has already been cut off lies in the tray.
    for i in range(14):
        x, z = r.uniform(2, 13), r.uniform(3, 9)
        parts.append(stuff.box(s, (x, 0, z), (x + 1.4, 0.7, z + 1), meat))
    png(OUT + 'textures/item/stuff/doener_grill.png', s.px)
    stuff.save('doener_grill', 'doener_grill', parts, stuff.display(0.5, 0.4, 0.4))
    stuff.item('doener_grill', stuff.plain('doener_grill'))

    s = stuff.Sheet(33)
    blade = lambda x, y, w, h, r: rgb(r.choice(['dfe3e8', 'cfd4da', 'eef1f4']))
    parts = [stuff.box(s, (7.2, 0, 7), (8.8, 5, 9), stuff.patches(['2a1c14', '3a281c'])), stuff.box(s, (7, 5, 6.8), (9, 5.7, 9.2), steel), stuff.box(s, (7.7, 5.7, 6.9), (8.3, 19, 9), blade), stuff.box(s, (7.7, 19, 7.6), (8.3, 20.4, 9), blade)]
    look = stuff.display(0.8, 0.7, 0.8)
    for k in ('thirdperson_righthand', 'thirdperson_lefthand'):
        look[k] = {'rotation': [0, 0, 0], 'translation': [0, 5, 1], 'scale': [0.85] * 3}
    png(OUT + 'textures/item/stuff/doener_knife.png', s.px)
    stuff.save('doener_knife', 'doener_knife', parts, look)
    stuff.item('doener_knife', stuff.plain('doener_knife'))


# ------------------------------------------------------------------ what stays in the face

def stains():
    r = random.Random(12)
    spots = {'herb': [(9, 13), (10, 14), (12, 15), (14, 13), (13, 12)], 'garlic': [(11, 14), (12, 14), (13, 15), (9, 15), (15, 14)], 'hot': [(10, 13), (13, 14), (14, 15), (11, 15), (8, 14)]}
    for name, places in spots.items():
        px = [[(0, 0, 0, 0)] * 64 for _ in range(64)]
        cs = [rgb(c) for c in TILES[name]]
        for x, y in places:
            px[y][x] = r.choice(cs) + (255,)
        # The cheeks.
        px[13][{'herb': 7, 'garlic': 16, 'hot': 6}[name]] = cs[0] + (255,)
        png(OUT + f'textures/entity/stain_{name}.png', px)


if __name__ == '__main__':
    texture('doener')
    gold = lambda x, y, tile, r: shade(rgb(r.choice({'bread': ['ffd84a', 'ffe680', 'f7c22e'], 'toast': ['d99a16', 'e8ae22'], 'crumb': ['fff3b8', 'ffe98f']}[tile])), 1 + r.uniform(-0.03, 0.03))
    bow = lambda x, y, tile, r: tuple(round(255 * c) for c in colorsys.hsv_to_rgb((x + 0.5) / 16, {'bread': 0.6, 'toast': 0.8, 'crumb': 0.3}[tile], 1 if tile != 'toast' else 0.9))
    texture('doener_gold', gold)
    texture('doener_rainbow', bow)
    models()
    dispatch()
    spit()
    stains()
