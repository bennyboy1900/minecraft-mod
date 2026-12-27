"""Builds what makes a stand a stand: awnings, menu boards, signs, the front of the counter, the glass case with the toppings and the shelves.
The words on the boards are written by the game, so that they are in the language of the player. See events/Decor.java.

    python3 tools/make_stands.py
"""
import importlib.util, json, math, os, random

ROOT = os.path.dirname(os.path.abspath(__file__))


def load(name):
    spec = importlib.util.spec_from_file_location(name, f'{ROOT}/{name}.py')
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


stuff, doener = load('make_stuff'), load('make_doener')
rgb, shade, box, patches, flat = stuff.rgb, stuff.shade, stuff.box, stuff.patches, stuff.flat

LOOK = stuff.display(0.5, 0.4, 0.4)
LOOK['fixed'] = {'rotation': [0, 0, 0], 'translation': [0, 0, 0], 'scale': [1] * 3}


def finish(name, sheet, parts, tints=None):
    stuff.png(stuff.ROOT + f'textures/item/stuff/{name}.png', sheet.px)
    stuff.save(name, name, parts, LOOK)
    model = stuff.plain(name)
    if tints:
        model['tints'] = [{'type': 'minecraft:custom_model_data', 'index': i, 'default': t} for i, t in enumerate(tints)]
    stuff.item(name, model)


# ------------------------------------------------------------------ letters

GLYPHS = {
    'D': '####. ##.## ##.## ##.## ##.## ##.## ####.', 'O': '.###. ##.## ##.## ##.## ##.## ##.## .###.', 'N': '##..## ###.## ###### ##.### ##..## ##..## ##..##',
    'E': '##### ##... ##... ####. ##... ##... #####', 'R': '####. ##.## ##.## ####. ##.## ##.## ##.##', 'V': '##.## ##.## ##.## ##.## ##.## .###. ..#..',
    'A': '.###. ##.## ##.## ##### ##.## ##.## ##.##', 'P': '####. ##.## ##.## ####. ##... ##... ##...', 'S': '.#### ##... ##... .###. ...## ...## ####.',
}


def word(text):
    """The dots of a word, twice as big as drawn, and how wide it is. An umlaut gets its dots above."""
    dots, x = set(), 0
    for c in text:
        rows = GLYPHS[{'Ö': 'O'}.get(c, c)].split()
        for j, row in enumerate(rows):
            dots |= {(x + 2 * i + a, 2 * j + b) for i, k in enumerate(row) if k == '#' for a in (0, 1) for b in (0, 1)}
        if c == 'Ö':
            dots |= {(x + i, j) for i in (1, 2, 3, 6, 7, 8) for j in (-4, -3, -2)}
        x += 2 * len(rows[0]) + 2
    return dots, x - 2


# ------------------------------------------------------------------ awning

def awning():
    """Slopes down towards the customers. Nine stripes in two colours, each of them ends in a round flap."""
    s = stuff.Sheet(41, 256)
    parts, n, long, angle = [], 9, 17, 22.5
    wide = 48 / n
    y, z = 14, 16
    drop, reach = long * math.sin(math.radians(angle)), long * math.cos(math.radians(angle))
    cloth = lambda x, y, w, h, r: shade((250, 250, 250), (0.9 if x in (0, w - 1) else 1) * (1 - 0.05 * (y % 4 == 3)) + r.uniform(-0.025, 0.025))

    def flap(x, y, w, h, r):
        edge = {h - 1: 3, h - 2: 1}.get(y, 0)
        return None if x < edge or x >= w - edge else shade((250, 250, 250), (0.8 if y == 0 else 0.94) + r.uniform(-0.025, 0.025))
    for i in range(n):
        x = -16 + i * wide
        parts.append(box(s, (x, y, z - long), (x + wide, y + 0.5, z), cloth, 2, turn={'origin': [8, y, z], 'axis': 'x', 'angle': -angle}, only=('up', 'down', 'north'), tint=i % 2))
        parts.append(box(s, (x, y - drop - 3.6, z - reach), (x + wide, y - drop + 0.4, z - reach + 0.3), flap, 2, only=('north', 'south'), tint=i % 2))
    # The cloth at the ends, and the bar it hangs on.
    steel = patches(['c9ccd0', 'b9bcc0', 'd6d9dc'])
    for x in (-15.6, 47.2 - 16):
        parts.append(box(s, (x, y - 0.5, z - long + 0.6), (x + 0.4, y, z), steel, turn={'origin': [8, y, z], 'axis': 'x', 'angle': -angle}))
    parts.append(box(s, (-16, y - drop - 0.2, z - reach + 0.3), (32, y - drop + 0.3, z - reach + 0.8), steel, 0.5))
    finish('stand_awning', s, parts, [0xC8281E, 0xFFFFFF])


# ------------------------------------------------------------------ boards

def board(name, frame, back, head, line, light, neon=None):
    """An empty menu: a strip for the title and room for the list."""
    s = stuff.Sheet(42, 256)

    def face(x, y, w, h, r):
        rim = min(x, y, w - 1 - x, h - 1 - y)
        if rim < 2:
            return shade(rgb(frame), 1 + r.uniform(-0.05, 0.05))
        if neon and rim == 3:
            return rgb(neon)
        if neon and rim in (2, 4):
            return shade(rgb(neon), 0.42)
        if not neon and rim == 2:
            return shade(rgb(back if y > 19 else head), 0.8)
        if not neon and y < 20:
            return shade(rgb(head), 1 + r.uniform(-0.03, 0.03))
        if y in (20, 21):
            return rgb(line) if not neon or 9 < x < w - 10 else rgb(back)
        return shade(rgb(back), 1 + r.uniform(-0.015, 0.015))
    side = patches([frame])
    finish(name, s, [box(s, (-2.5, -6.5, 8), (18.5, 22.5, 9), {'side': side, 'end': side}), box(s, (-2.5, -6.5, 7.9), (18.5, 22.5, 8), face, 4, only=('north',), light=light)])


def easel(name, wood, chalk):
    """Stands on the ground in front and says what is cheap today."""
    s = stuff.Sheet(43, 256)
    frame = patches(wood)

    def face(x, y, w, h, r):
        if min(x, y, w - 1 - x, h - 1 - y) < 4:
            return shade(rgb(r.choice(wood)), 0.92 if min(x, y, w - 1 - x, h - 1 - y) == 3 else 1)
        # Wiped a hundred times.
        return shade(rgb(chalk), 1 + r.uniform(-0.04, 0.04) + 0.12 * max(0, math.sin(x * 0.21 + y * 0.13)) ** 6)
    parts = []
    for front in (True, False):
        turn = {'origin': [8, 17, 8], 'axis': 'x', 'angle': 11 if front else -11}
        z = 7.2 if front else 8.2
        out, back = ('north', 'south') if front else ('south', 'north')
        parts.append(box(s, (2, 2, z), (14, 17, z + 0.6), face, 4, turn=turn, only=(out,)))
        parts.append(box(s, (2, 2, z), (14, 17, z + 0.6), frame, turn=turn, only=(back, 'east', 'west', 'up', 'down')))
        for x in (2, 12.8):
            parts.append(box(s, (x, 0, z), (x + 1.2, 2, z + 0.6), frame, turn=turn))
    finish(name, s, parts)


# ------------------------------------------------------------------ signs and counters

def chef(x, y):
    lines = doener.CHEF.strip('\n').split('\n')
    return 0 <= y < len(lines) - 2 and 0 <= x < len(lines[y]) and lines[y][x] == 'r'


def sign_doener():
    s = stuff.Sheet(44, 256)
    dots, wide = word('DÖNER')
    ends = patches(['8e1712', '9c1d16'])

    def face(x, y, w, h, r):
        rim = min(x, y, w - 1 - x, h - 1 - y)
        if rim < 3:
            # Bulbs all around.
            along = x if y < 3 or y >= h - 3 else y
            return rgb('ffe9a8') if rim == 1 and along % 6 in (2, 3) else shade(rgb('a81c14'), 1 + r.uniform(-0.04, 0.04))
        a, b = x - (w - wide) // 2, y - 13
        if (a, b) in dots:
            return rgb('fffaf0')
        if (a - 1, b - 1) in dots or (a - 1, b) in dots or (a, b - 1) in dots:
            return rgb('7c0f0a')
        return shade(rgb('d62a1e'), 1 + r.uniform(-0.025, 0.025))
    finish('stand_sign_doener', s, [box(s, (-14, 0, 8), (30, 15, 9.4), {'side': ends, 'end': ends}, 0.5), box(s, (-14, 0, 7.9), (30, 15, 8), face, 2.2, only=('north',), light=15), box(s, (-14, 0, 9.4), (30, 15, 9.5), face, 2.2, only=('south',), light=15)])


def glow(dots, x, y):
    """Light around the letters, less with every pixel."""
    for d in range(1, 4):
        if any((x + a, y + b) in dots for a in range(-d, d + 1) for b in range(-d, d + 1) if abs(a) + abs(b) <= d + 1):
            return (0.5, 0.28, 0.13)[d - 1]
    return 0


def mix(a, b, t):
    return tuple(round(p + (q - p) * t) for p, q in zip(a, b))


def sign_vape():
    s = stuff.Sheet(45, 256)
    dots, wide = word('VAPES')
    pink, cyan, dark = rgb('ff5fd2'), rgb('46e6ff'), rgb('17131f')
    ends = patches(['17131f', '201a2b'])

    def face(x, y, w, h, r):
        rim = min(x, y, w - 1 - x, h - 1 - y)
        a, b = x - (w - wide) // 2, y - 9
        if (a, b) in dots:
            # White in the middle of the tube.
            inner = all((a + i, b + j) in dots for i, j in ((1, 0), (-1, 0), (0, 1), (0, -1)))
            return mix(pink, (255, 255, 255), 0.75 if inner else 0.15)
        if rim in (2, 3):
            return mix(cyan, (255, 255, 255), 0.35 if rim == 2 else 0)
        light = glow(dots, a, b)
        return mix(mix(dark, pink, light), cyan, 0.3 if rim in (1, 4) else 0.1 if rim == 5 else 0)
    finish('stand_sign_vape', s, [box(s, (-14, 0, 8), (30, 14, 9.4), {'side': ends, 'end': ends}, 0.5), box(s, (-14, 0, 7.9), (30, 14, 8), face, 2.2, only=('north',), light=15), box(s, (-14, 0, 9.4), (30, 14, 9.5), face, 2.2, only=('south',), light=15)])


def counter(name, face, top, light=0):
    """Fits on the front of a counter that is five blocks long, with a worktop that stands out a little. Five blocks are 48 here."""
    s = stuff.Sheet(46, 256)
    parts = [box(s, (-16, 0, 8), (32, 9, 8.2), face, 3, only=('north',), light=light)]
    parts.append(box(s, (-16, 9, 7.4), (32, 9.8, 8.4), {'side': top, 'end': top}, 1))
    finish(name, s, parts)


def counters():
    def red(x, y, w, h, r):
        a, b = x - w // 2 + 24, y - 3
        if abs(x - w // 2) < 29:
            if abs(x - w // 2) > 26:
                return rgb('8e1712')
            return rgb('b3201a') if chef(a, b) else shade(rgb('f8f2ea'), 1 + r.uniform(-0.02, 0.02))
        if y >= h - 3:
            return shade(rgb('5c5f64'), 1 + r.uniform(-0.05, 0.05))
        return shade(rgb('cf2a1f' if (x + 3) // 9 % 2 else 'f8f2ea'), (0.9 if (x + 3) % 9 == 0 else 1) + r.uniform(-0.02, 0.02))
    counter('stand_counter_doener', red, patches(['d5d8dc', 'c6cace', 'e0e3e6']))

    def cloud(x, y):
        return any((x - a) ** 2 + (y - b) ** 2 < c * c for a, b, c in ((-9, 3, 5), (-2, -1, 7), (6, 2, 6), (12, 4, 3.5))) and y < 7

    def neon(x, y, w, h, r):
        a, b = x - w // 2, y - 12
        line = cloud(a, b) and not all(cloud(a + i, b + j) for i, j in ((1, 0), (-1, 0), (0, 1), (0, -1)))
        near = any(cloud(a + i, b + j) != cloud(a, b) for i in (-2, 0, 2) for j in (-2, 0, 2))
        base = shade(rgb('1b1624' if x // 12 % 2 else '211b2c'), (0.8 if x % 12 == 0 else 1) + r.uniform(-0.04, 0.04))
        if line:
            return rgb('ffd6f4')
        if near:
            return mix(base, rgb('ff5fd2'), 0.45)
        for at, c in ((4, '46e6ff'), (h - 5, 'ff5fd2')):
            if abs(a) > 22:
                if y == at:
                    return mix(rgb(c), (255, 255, 255), 0.4)
                if abs(y - at) == 1:
                    return mix(base, rgb(c), 0.45)
                if abs(y - at) == 2:
                    return mix(base, rgb(c), 0.18)
        return base
    counter('stand_counter_vape', neon, patches(['2b2438', '342c44', '3b3150']), light=9)


# ------------------------------------------------------------------ on the counter

def case():
    """Everything that can go into it, behind glass."""
    s = stuff.Sheet(47, 256)
    steel = patches(['c9ccd0', 'b9bcc0', 'd6d9dc'])
    parts = [box(s, (-6, 0, 4), (22, 1, 12), steel)]
    trays = ['salad', 'tomato', 'onion', 'cucumber', 'cabbage', 'feta']
    r = random.Random(7)
    for i, name in enumerate(trays):
        x = -5.4 + i * 4.6
        food = patches(doener.TILES[name])
        parts.append(box(s, (x, 1, 4.8), (x + 3.8, 2.6, 11.2), {'side': steel, 'end': food}))
        for _ in range(9):
            a, b, c = x + r.uniform(0.1, 2.5), r.uniform(5, 10), r.uniform(0.7, 1.4)
            parts.append(box(s, (a, 2.4, b), (a + 1.2, 2.6 + c, b + 1.1), food))

    def glass(x, y, w, h, r):
        if y == 0 or x in (0, w - 1):
            return rgb('eef6f8')
        # A little light on it, the rest is a hole.
        return rgb('f4fbfd') if (x + y) % 17 == 0 and 2 < y < h - 2 and (x + 2 * y) % 5 < 3 else None
    parts.append(box(s, (-6, 1, 3.9), (22, 7, 4), glass, 2, only=('north', 'south')))
    for x in (-6, 21.8):
        parts.append(box(s, (x, 1, 4), (x + 0.2, 7, 11), glass, 2, only=('east', 'west')))
    parts.append(box(s, (-6, 7, 3.7), (22, 7.4, 9), steel))
    finish('stand_case', s, parts)


def bottles():
    """Herbs, garlic and hot, in the order of the board."""
    s = stuff.Sheet(48, 128)
    parts = []
    for i, (body, cap) in enumerate((('8cc152', 'e9f2d6'), ('fdf3d3', 'e3cf98'), ('e8380d', 'ffd23d'))):
        x = 2.6 + i * 4
        skin = lambda a, b, w, h, r, body=body: shade(rgb(body), (1.08 if a == 0 else 1) + r.uniform(-0.03, 0.03))
        parts += [box(s, (x, 0, 6.6), (x + 2.8, 5.6, 9.4), {'side': skin, 'end': skin}, 2), box(s, (x + 0.5, 5.6, 7.1), (x + 2.3, 6.4, 8.9), flat(cap, 0.03)), box(s, (x + 1, 6.4, 7.6), (x + 1.8, 8.6, 8.4), flat(cap, 0.03))]
    finish('stand_bottles', s, parts)


def shelf():
    s = stuff.Sheet(49, 128)
    wood = patches(['2b2438', '342c44', '3b3150'])
    parts = [box(s, (-3, 7.2, 5), (19, 8, 10), wood), box(s, (-3, 6.8, 5), (19, 7.2, 5.4), flat('ff8ae0', 0.02), light=15)]
    finish('stand_shelf', s, parts)


# ------------------------------------------------------------------ pictures between the words

ICONS = {
    'beef': ('.777777.|77888877|78999987|89999998|77888877|.777777.|..7777..|...77...', {'7': '6b3a22', '8': '8c5230', '9': 'a8683e'}),
    'chicken': ('....bbb.|..bbbbbb|.bbcccbb|.bccccbb|.bbccbb.|..bbbb..|.ww.....|www.....', {'b': 'b57d3d', 'c': 'e6bd80', 'w': 'f4ead8'}),
    'falafel': ('..ffff..|.fggfff.|fggffgff|ffffffff|ffgfffgf|ffffgfff|.fffffg.|..ffff..', {'f': '8a6a2c', 'g': 'b9964e'}),
    'salad': ('..gg.gg.|.ghhghhg|ghhlhhlg|ghlhhlhg|.ghhlhhg|gghlhhg.|.gghhgg.|...gg...', {'g': '458a18', 'h': '6fbf2a', 'l': 'b4ee6a'}),
    'tomato': ('...gg...|.rrggrr.|rrsrrrrr|rssrrrrr|rsrrrrrd|rrrrrrrd|.rrrrdd.|..rddd..', {'g': '55a01f', 'r': 'd8301c', 's': 'ff8f78', 'd': 'a81f10'}),
    'onion': ('..pppp..|.pwwwwp.|pwwppwwp|pwpwwpwp|pwpwwpwp|pwwppwwp|.pwwwwp.|..pppp..', {'p': '9a4f9c', 'w': 'f3e6f2'}),
    'cucumber': ('..gggg..|.gllllg.|gllwlllg|glwllwlg|gllwlllg|glllwllg|.gllllg.|..gggg..', {'g': '3d822b', 'l': 'b9e07c', 'w': 'eef9d4'}),
    'cabbage': ('..pppp..|.pqqwqp.|pqwqqwqp|pwqqwqqp|pqqwwqwp|pqwqqwqp|.pqwqqp.|..pppp..', {'p': '652272', 'q': '94429f', 'w': 'e3c8e2'}),
    'feta': ('........|..wwwww.|.wwwwwww|wwwwwwsw|kkkkkksw|kwkkwkss|kkkwkks.|kkkkkk..', {'w': 'ffffff', 's': 'cfc9b6', 'k': 'e6e1d0'}),
    'herb': ('..cccc..|..cccc..|.wwwwww.|.wgwwgw.|.wwggww.|.wgwwgw.|.wwwwww.|..wwww..', {'c': '55a01f', 'w': 'e4efcf', 'g': '7fb04a'}),
    'garlic': ('...kk...|...kk...|..kwwk..|.kwwwwk.|kwwkwwwk|kwwkwwwk|kwwkwwwk|.kkkkkk.', {'k': 'c9b27a', 'w': 'fdf3d3'}),
    'hot': ('......gg|.....gg.|...rrr..|..rsrr..|.rsrr...|rsrr....|rrr.....|rr......', {'g': '3d822b', 'r': 'e8380d', 's': 'ff9a6a'}),
}


def icons():
    for name, (rows, colors) in ICONS.items():
        px = [[(0, 0, 0, 0) if c == '.' else rgb(colors[c]) + (255,) for c in row] for row in rows.split('|')]
        assert len(px) == 8 and all(len(row) == 8 for row in px), name
        stuff.png(stuff.ROOT + f'textures/item/menu/{name}.png', px)


if __name__ == '__main__':
    awning()
    board('stand_menu_doener', 'a81c14', 'fbf4e6', 'd62a1e', 'ffc83d', 12)
    board('stand_menu_vape', '120e19', '1b1624', '1b1624', '46e6ff', 12, 'ff5fd2')
    easel('stand_easel', ['8a5a30', '7b4f29', '996636'], '2c332f')
    sign_doener()
    sign_vape()
    counters()
    case()
    bottles()
    shelf()
    icons()
