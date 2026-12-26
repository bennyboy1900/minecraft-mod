"""Builds the five firecrackers after the picture Ben has made, with a fuse that gets shorter, and the small red car they are sold from.

    python3 tools/make_boeller.py
"""
import colorsys, importlib.util, json, math, os, random

HERE = os.path.dirname(os.path.abspath(__file__))
spec = importlib.util.spec_from_file_location('stuff', HERE + '/make_stuff.py')
stuff = importlib.util.module_from_spec(spec)
spec.loader.exec_module(stuff)
rgb, shade, png, OUT = stuff.rgb, stuff.shade, stuff.png, stuff.ROOT
S2 = math.sqrt(2)


def pixels(text):
    return text.strip('\n').split('\n')


LIL = pixels('''
#...#.#..#
#...#.#..#
#...#.#...
#...#.#...
###.#.###.
''')
POP = pixels('''
###.###.###
#.#.#.#.#.#
###.#.#.###
#...#.#.#..
#...###.#..
''')
STAR = pixels('''
......#......
......#......
.....###.....
.....###.....
#############
.###########.
..#########..
...#######...
...#######...
..####.####..
..###...###..
.##.......##.
''')
SKULL = pixels('''
..#######..
.#########.
###########
###########
#...###...#
#...###...#
#...###...#
#####.#####
.####.####.
..#######..
..#.#.#.#..
''')
BIG = pixels('''
......##########......
....##############....
...################...
..##################..
.####################.
.####################.
######################
######################
####....######....####
###......####......###
###......####......###
###......####......###
####....##..##....####
.########....########.
..#######....#######..
...######.##.######...
....##############....
....###.###.###.##....
....###.###.###.##....
....###.###.###.##....
''')
PAPER = pixels('''
#########
#.......#
#########
#......##
#########
#.....###
#########
#.#.#.#.#
''')


def at(art, x, y, cx, cy):
    """x and y are pixels of the wrapping, the picture is centred on cx, cy."""
    i, j = math.floor(x - cx + len(art[0]) / 2), math.floor(y - cy + len(art) / 2)
    return art[j][i] == '#' if 0 <= j < len(art) and 0 <= i < len(art[j]) else None


def ray(x, y, cx, cy, near, far, angles, wide=1.0):
    dx, dy = x + 0.5 - cx, y + 0.5 - cy
    for a in angles:
        c, s = math.cos(math.radians(a)), -math.sin(math.radians(a))
        along, across = dx * c + dy * s, abs(-dx * s + dy * c)
        if near <= along <= far and across < wide:
            return True
    return False


RED, DEEP, YELLOW, BLACK, WHITE, PURPLE, CREAM, INK = 'd8242c', 'b01822', 'f7bd18', '26211f', 'f4f1ee', '4a3f4c', 'f6e2b8', '3a2723'


def teeth(x, y, edge, up, size=3):
    """A band with a jagged edge."""
    return (y < edge + size * ((x // size) % 2)) if up else (y >= edge - size * ((x // size) % 2))


def pop(x, y, h):
    if h * 0.32 <= y < h * 0.74:
        # y counts pixels, the letters sit in two rows.
        if at(LIL, x, y, 0.5, h * 0.43) or at(POP, x, y, 0.5, h * 0.63):
            return INK
        return CREAM
    return RED if (x // 2 + y // 2) % 2 else 'c41d26'


def noise(x, y, h):
    if y < h * 0.09 or y >= h * 0.92:
        return RED
    if teeth(x, y, h * 0.17, True, 2) or teeth(x, y, h * 0.86, False, 2):
        return YELLOW
    c = h * 0.52
    if at(STAR, x, y, 0.5, c) or ray(x, y, 0.5, c, 8, 11, (45, 90, 135, 225, 270, 315)):
        return YELLOW
    return DEEP if (x // 2 + y // 2) % 2 else 'b81c26'


def screamer(x, y, h):
    if y < h * 0.06 or y >= h * 0.95:
        return BLACK
    if teeth(x, y, h * 0.12, True, 2) or teeth(x, y, h * 0.91, False, 2):
        return WHITE
    c = h * 0.52
    hit = at(SKULL, x, y, 0.5, c)
    if hit:
        return WHITE
    if hit is None and ray(x, y, 0.5, c, 8, 12, (62, 90, 118, 242, 270, 298), 0.8):
        return WHITE
    return BLACK


def warranty(x, y, h):
    c = h * 0.54
    r = math.hypot(x, y + 0.5 - c)
    if 9 <= r < 11 or r < 10 and abs((x) + (y + 0.5 - c)) < 1.6:
        return 'ee2a26'
    if r < 9:
        hit = at(PAPER, x, y, 0, c)
        return CREAM if hit else '9a7f6a' if hit is False else '2b2326'
    if teeth(x, y, h * 0.17, True, 2) or teeth(x, y, h * 0.86, False, 2):
        return PURPLE
    return '8e141c' if (x // 3 + y // 3) % 2 else 'a01822'


def uninstaller(x, y, h):
    if teeth(x, y, h * 0.1, True, 3) or teeth(x, y, h * 0.9, False, 3):
        return RED
    c = h * 0.51
    hit = at(BIG, x, y, 0, c)
    if hit:
        return CREAM
    if hit is None and ray(x, y, 0, c, 13, 17, (0, 35, 145, 180, 215, 325), 1.1):
        return RED
    return BLACK


# Width, how much of the edges is cut off, height, picture, cap, scale in hand and slot.
KINDS = {
    'lil_pop': (5, 1.3, 11, pop, RED, 0.62, 0.95),
    'noise_complaint': (7, 1.8, 14, noise, RED, 0.62, 0.8),
    'screamer': (5.6, 1.45, 19, screamer, PURPLE, 0.58, 0.68),
    'no_warranty': (11, 2.8, 11.5, warranty, 'c41d26', 0.6, 0.82),
    'uninstaller': (13, 1.9, 14.5, uninstaller, PURPLE, 0.62, 0.7),
}
FUSE = [(0, 0), (0, 1), (0, 2), (0.9, 3), (1.8, 3.8), (2.8, 4.1), (3.7, 3.5)]
DENSITY = 2


def drum(s, wide, corner, y0, y1, paint, ends):
    """Eight sides with one picture wound around them. Its middle is at the front, which is north."""
    c, straight, slant = 8, wide - 2 * corner, corner * S2
    deep = (wide + straight) / S2
    h = round((y1 - y0) * DENSITY)
    list_ = []

    def side(face, middle, w):
        n = max(1, round(w * DENSITY))
        left = round(middle * DENSITY - n / 2)
        return s.face(w * DENSITY, h, lambda i, j, a, b, r: shade(rgb(paint(left + i, j, h)), 1 + r.uniform(-0.03, 0.03)))

    # As seen from outside the picture runs from left to right: north-east, north, north-west, west and so on.
    middles = {'north': 0, 'nw': (straight + slant) / 2, 'west': straight + slant, 'ne': -(straight + slant) / 2, 'east': -(straight + slant), 'sw': 1.5 * (straight + slant), 'south': 0, 'se': -1.5 * (straight + slant)}
    tops = lambda w, d: {k: {'uv': s.face(w, d, ends), 'texture': '#t'} for k in ('up', 'down')}
    f = lambda face, w: {'uv': side(face, middles[face], w), 'texture': '#t'}
    a = {'from': [c - straight / 2, y0, c - wide / 2], 'to': [c + straight / 2, y1, c + wide / 2], 'faces': {'north': f('north', straight), 'south': f('south', straight), **tops(straight, wide)}}
    b = {'from': [c - wide / 2, y0, c - straight / 2], 'to': [c + wide / 2, y1, c + straight / 2], 'faces': {'east': f('east', straight), 'west': f('west', straight), **tops(wide, straight)}}
    list_ += [a, b]
    for angle, north, south in ((45, 'nw', 'se'), (-45, 'ne', 'sw')):
        list_.append({'from': [c - slant / 2, y0, c - deep / 2], 'to': [c + slant / 2, y1, c + deep / 2], 'rotation': {'origin': [8, 8, 8], 'axis': 'y', 'angle': angle},
                      'faces': {'north': f(north, slant), 'south': f(south, slant), **tops(slant, deep)}})
    return list_


def fuse_sheet():
    """One small picture for all fuses: green, glowing."""
    r = random.Random(2)
    px = [[(0, 0, 0, 0)] * 16 for _ in range(16)]
    for y in range(16):
        for x in range(16):
            px[y][x] = rgb(r.choice(['2f7d1c', '3a9423', '256815'] if y < 8 else ['ffd34a', 'ff8a1e', 'fff2b0'])) + (255,)
    png(OUT + 'textures/item/stuff/boeller/fuse.png', px)


def fuses(name, look):
    high = KINDS[name][2]
    for burnt in range(len(FUSE) + 1):
        left = FUSE[:len(FUSE) + 1 - burnt] if burnt else FUSE
        list_ = []
        for i, (dx, dy) in enumerate(left):
            tip = burnt > 0 and i == len(left) - 1
            y, v = high + 1.2 + dy, 9 if tip else 1
            e = {'from': [round(7.5 - dx, 3), round(y, 3), 7.5], 'to': [round(8.5 - dx, 3), round(y + 1.05, 3), 8.5], 'faces': {k: {'uv': [i, v, i + 1, v + 1], 'texture': '#t'} for k in ('north', 'south', 'east', 'west', 'up', 'down')}}
            if tip:
                e['light_emission'] = 15
                e['shade'] = False
            list_.append(e)
        stuff.save(f'boeller/{name}_fuse_{burnt}', 'boeller/fuse', list_, look)


def crackers():
    os.makedirs(OUT + 'models/item/stuff/boeller', exist_ok=True)
    fuse_sheet()
    for name in KINDS:
        look = body(name)
        fuses(name, look)
        model = lambda n: {'type': 'minecraft:model', 'model': 'lockout:item/stuff/boeller/' + n}
        shell = {'type': 'minecraft:select', 'property': 'minecraft:custom_model_data', 'index': 0, 'cases': [{'when': rare, 'model': model(f'{name}_{rare}')} for rare in ('gold', 'rainbow')], 'fallback': model(name)}
        # How far the fuse has burnt down is a number in the item, see Boeller.java. In the hand the client works it out.
        fuse = {'type': 'minecraft:range_dispatch', 'property': 'lockout:fuse', 'fallback': model(f'{name}_fuse_0'), 'entries': [{'threshold': i, 'model': model(f'{name}_fuse_{i}')} for i in range(1, len(FUSE) + 1)]}
        stuff.item(name, {'type': 'minecraft:composite', 'models': [shell, fuse]})


def body(name):
    wide, corner, high, paint, cap, hand, slot = KINDS[name]
    look = None
    for rare in ('', 'gold', 'rainbow'):
        s = stuff.Sheet(41, 128)

        def tone(x, y, h):
            c = paint(x, y, h)
            if not rare:
                return c
            hue, sat, val = colorsys.rgb_to_hsv(*(k / 255 for k in rgb(c)))
            # The ground changes its colour, the picture stays what it is.
            if not (sat > 0.55 or val < 0.35):
                return c
            dark = 0.5 if val < 0.35 else 0.78 if val < 0.75 else 1
            hsv = (0.125, 0.8, dark) if rare == 'gold' else ((y / h * 0.9 + x * 0.008) % 1, 0.75, 0.55 + 0.45 * dark)
            return '%02x%02x%02x' % tuple(round(255 * k) for k in colorsys.hsv_to_rgb(*hsv))

        lid = {'': cap, 'gold': 'e8b422', 'rainbow': 'c86bff'}[rare]
        ends = stuff.patches([lid, '%02x%02x%02x' % shade(rgb(lid), 0.9)])
        parts = drum(s, wide, corner, 0, high, tone, ends)
        parts += stuff.octagon(s, wide * 0.78, corner * 0.78, high, high + 0.7, ends)
        parts += stuff.octagon(s, wide * 0.52, corner * 0.52, high + 0.7, high + 1.3, ends)
        file = f'boeller/{name}' + ('_' + rare if rare else '')
        png(OUT + f'textures/item/stuff/{file}.png', s.px)
        look = stuff.display(slot, hand, hand * 1.05, gui_rot=(18, 205, -8), first_rot=(0, 195, 0), third_rot=(0, 180, 0))
        # Small and high enough that the label can be read in the hand.
        for side in ('left', 'right'):
            look[f'firstperson_{side}hand'].update(translation=[1.2, 4.4, 0], scale=[hand * 0.74] * 3)
        for k in ('gui', 'fixed'):
            look[k]['translation'][1] = round(-(high + 5 - 16) / 2 * look[k]['scale'][0], 2)
        stuff.save(file, file, parts, look)
    return look


# ------------------------------------------------------------------ the car

def car():
    """A small hatchback, 2.6 units longer than a real model may be for one piece, so it is drawn bigger in the game. The front is north."""
    s = stuff.Sheet(51, 256)
    r = random.Random(6)

    def paint(x, y, w, h, rr):
        c = shade(rgb('c4202a'), 1.06 - 0.16 * y / max(1, h) + rr.uniform(-0.025, 0.025))
        return shade(c, 1.18) if y == 0 else c
    top = lambda x, y, w, h, rr: shade(rgb('d02a34'), 1 + rr.uniform(-0.03, 0.03))
    red = {'side': paint, 'end': top}
    plastic, under = stuff.patches(['2a2b2e', '313236', '25262a']), stuff.patches(['17181a', '1d1e21'])
    seat, grey = stuff.patches(['3b4250', '454d5d', '343a47']), stuff.patches(['8d9096', '9da0a6'])
    carpet = stuff.patches(['4a4d55', '53565f', '43464d'])
    chrome = stuff.patches(['c9ccd1', 'dfe2e6', 'b4b7bd'])
    lamp, orange, tail = stuff.patches(['f4f7ff', 'dfe8f7']), stuff.patches(['ff9a2a', 'f08a1c']), stuff.patches(['d8141c', 'f0323a'])
    glass = lambda x, y, w, h, rr: (rgb('bfe0ee') if (x + y) % 11 in (0, 1) else None)
    b = lambda a, c, p, **k: stuff.box(s, a, c, p, **k)
    # x from -1 to 17, z from -12 at the front to 28 at the back, y from 0 on the road.
    body = [
        b((-0.5, 1.6, -9), (16.5, 2.6, 26), under),
        # Below the bonnet is a real engine.
        b((-1, 5.2, -7), (17, 7.4, 1), {'side': paint, 'end': under}),
        b((3.4, 7.4, -5.6), (12.6, 7.7, -0.6), stuff.patches(['55585f', '62656c', '4a4d53'])), b((6.8, 7.4, -4.6), (9.2, 7.9, -1.6), stuff.patches(['b8461c', '9d3a16'])),
        b((-1, 2.4, -1.6), (17, 5.2, 1), red),
        # Sills and floor.
        b((-1, 2.2, 1), (-0.2, 3.4, 16), red), b((16.2, 2.2, 1), (17, 3.4, 16), red),
        b((-0.2, 2.4, 1), (16.2, 3, 26), plastic),
        # The side at the right and the back sides, up to the windows. The door of the driver is a part of its own.
        b((16.3, 3.4, 1), (17, 8.6, 10.4), red),
        b((-1, 3.4, 10.4), (0, 8.8, 16.4), red), b((16, 3.4, 10.4), (17, 8.8, 16.4), red),
        b((-1, 5.6, 16.4), (0, 8.8, 23.2), red), b((16, 5.6, 16.4), (17, 8.8, 23.2), red),
        b((-1, 2.4, 22.6), (0.4, 8.8, 26.4), red), b((15.6, 2.4, 22.6), (17, 8.8, 26.4), red),
        # Below the opening of the boot.
        b((0.4, 2.4, 25.6), (15.6, 3.6, 26.4), red), b((0, 3, 14), (0.4, 8.6, 25), plastic), b((15.6, 3, 14), (16, 8.6, 25), plastic),
        # Low floor of the boot, a step for the big ones, the wheels below their covers, and the rear seats pushed far to the front.
        b((0.4, 3, 14), (15.6, 3.3, 25.6), carpet), b((1.5, 3.3, 14), (14.5, 6.2, 21.6), carpet),
        b((0.4, 3.3, 15.8), (1.5, 6.2, 22.8), plastic), b((14.5, 3.3, 15.8), (15.6, 6.2, 22.8), plastic),
        b((0.4, 3, 12.6), (15.6, 10.4, 14), seat),
        # Roof and pillars.
        b((0.2, 14.6, 5), (15.8, 15.4, 23.6), {'side': paint, 'end': top}),
        b((-0.6, 8.6, 10.2), (0.2, 14.8, 11.4), red), b((15.8, 8.6, 10.2), (16.6, 14.8, 11.4), red),
        b((-0.6, 8.7, 21), (0.4, 14.8, 24), red), b((15.6, 8.7, 21), (16.6, 14.8, 24), red),
        b((-0.4, 8.6, 11.4), (-0.3, 14.6, 21), glass), b((16.3, 8.6, 11.4), (16.4, 14.6, 21), glass),
        b((-0.6, 14, 5.2), (0.2, 14.8, 21), red), b((15.8, 14, 5.2), (16.6, 14.8, 21), red),
        # Dashboard, wheel, front seats, two dice at the mirror.
        b((0, 5, 0.6), (16, 9, 3), plastic),
        b((1.6, 3, 6), (6.4, 5.2, 10.6), seat), b((1.6, 5, 9.8), (6.4, 12, 11), seat), b((9.6, 3, 6), (14.4, 5.2, 10.6), seat), b((9.6, 5, 9.8), (14.4, 12, 11), seat),
        b((7.2, 11, 4.4), (8, 11.8, 5.2), stuff.patches(['f7f4ec', 'ff6fd8'])), b((8.3, 10.4, 4.5), (9.1, 11.2, 5.3), stuff.patches(['f7f4ec', '6fd8ff'])),
        # Bumpers, lights, grille, plates.
        b((-1.2, 1.4, 25.6), (17.2, 3.6, 27.6), plastic),
        b((-0.9, 4.6, 26.3), (0.4, 8.6, 26.7), tail, light=4), b((15.6, 4.6, 26.3), (16.9, 8.6, 26.7), tail, light=4),
        # A little rust, he has had it for a while.
        b((-1.05, 2.6, 22.6), (-1, 5.4, 25.4), lambda x, y, w, h, rr: rgb('8a4b22') if rr.random() < 0.35 else None, density=2, only=('west',)),
        b((0.6, 1.6, 26), (2.4, 2.6, 28.4), grey),
        # Mirrors.
        b((-2.6, 8.4, 3), (-0.6, 9.8, 4), plastic), b((16.6, 8.4, 3), (18.6, 9.8, 4), plastic),
    ]
    signs = {'B': '## #.# ## #.# ##', 'Ö': '#.# ... ### #.# ###', 'L': '#.. #.. #.. #.. ###', '3': '### ..# .## ..# ###', '1': '.#. ##. .#. .#. ###', '2': '### ..# ### #.. ###', 'C': '### #.. #.. #.. ###', 'O': '### #.# #.# #.# ###',
             'R': '### #.# ##. #.# #.#', 'S': '### #.. ### ..# ###', 'A': '### #.# ### #.# #.#', ' ': '. . . . .'}

    def write(text, ink, ground):
        rows = ['.'.join(signs[c].split()[y].ljust(1 if c == ' ' else 3, '.') for c in text) for y in range(5)]
        return [row.replace('#', ink).replace('.', ground) for row in rows]

    words = write('BÖ LL 3112', 'k', 'w')
    wide = len(words[0]) + 4
    plate = stuff.art('\n'.join(['b' + 'w' * (wide - 1)] + ['bw' + w + 'ww' for w in words] + ['b' + 'w' * (wide - 1)]), {'b': '2a4fb0', 'w': 'f7f7f4', 'k': '151515'})
    name = write('CORSA', 'k', '.')
    body.append(b((3.8, 1.8, 27.6), (12.2, 3.3, 27.7), plate, density=wide / 8.4, only=('south',)))
    # The windscreen leans back.
    screen = lambda x: {'origin': [8, 8, 0.8], 'axis': 'x', 'angle': 35}
    for x0, x1 in ((-0.4, 0.5), (15.5, 16.4)):
        body.append(b((x0, 8, 0.5), (x1, 16, 1.1), red, turn=screen(0)))
    show = stuff.display(0.36, 0.3, 0.3)

    def save(name, parts):
        stuff.save(name, 'corsa', parts, show)
        stuff.item(name, stuff.plain(name))
        # The same with scratches, with dents and soot, and burnt out.
        for worse in range(1, 4):
            tex = f'lockout:item/stuff/corsa_{worse}'
            json.dump({'parent': 'lockout:item/stuff/' + name, 'textures': {'t': tex, 'particle': tex}}, open(OUT + f'models/item/stuff/{name}_{worse}.json', 'w'), separators=(',', ':'))
            stuff.item(f'{name}_{worse}', stuff.plain(f'{name}_{worse}'))

    save('corsa', body)
    # Everything in front of z -7, which is where it folds.
    save('corsa_nose', [b((-0.6, 2.4, -10.6), (16.6, 7.4, -7), red), b((-1.2, 1.8, -11.6), (17.2, 4.2, -9.4), plastic),
        b((0, 4.8, -10.9), (4, 7, -10.5), lamp, light=8), b((12, 4.8, -10.9), (16, 7, -10.5), lamp, light=8),
        b((-0.7, 4.8, -10.8), (0, 7, -9), orange), b((16, 4.8, -10.8), (16.7, 7, -9), orange),
        b((4.4, 5, -10.8), (11.6, 6.8, -10.5), stuff.art('kkkkkkkkkkkkkk\nggggggggggggggg\nkkkkkkkkkkkkkk\nggggggggggggggg', {'k': '1b1c1f', 'g': '3a3b40'}), density=2, only=('north',)),
        b((7.2, 5.2, -11), (8.8, 6.6, -10.8), chrome),
        b((3.8, 2.4, -11.7), (12.2, 3.9, -11.6), plate, density=wide / 8.4, only=('north',))])
    # Its hinge is at y 7.6 and z 0.8.
    save('corsa_hood', [b((-1, 7.4, -7.2), (17, 8, 0.9), {'side': paint, 'end': top}), b((-0.5, 7.4, -10.4), (16.5, 7.9, -7.2), {'side': paint, 'end': top})])
    save('corsa_steer', [b((2.2, 6.9, 3.4), (6.4, 10.7, 4), stuff.art('.kkk.\nk...k\nkkkkk\nk.k.k\n.kkk.', {'k': '1b1c1f'}), only=('north', 'south'))])

    def web(x, y, w, h, rr):
        dx, dy = x - w * 0.36, y - h * 0.45
        angle, far = math.atan2(dy, dx), math.hypot(dx, dy)
        ray = abs((angle * 11 / math.tau) % 1 - 0.5) > 0.5 - 0.5 / max(2, far)
        ring = any(abs(far - k - 0.7 * math.sin(angle * 5)) < 0.45 for k in (2.5, 5.5, 9.5))
        return rgb('eef6fa') if far < 1.2 or ray or ring and rr.random() < 0.75 else None
    save('corsa_screen', [b((0.5, 8, 0.5), (15.5, 16, 0.6), glass, turn=screen(0), only=('north', 'south'))])
    save('corsa_cracked', [b((0.5, 8, 0.5), (15.5, 16, 0.6), web, density=2, turn=screen(0), only=('north', 'south'))])
    # Boot lid: closed it hangs from the edge of the roof, its hinge is at y 14.8 and z 23.8.
    lid = [b((0.4, 13.6, 23.6), (15.6, 14.9, 25), red), b((0.4, 3.6, 25.7), (15.6, 9, 26.6), red), b((0.4, 9, 24.6), (1.6, 13.8, 26), red), b((14.4, 9, 24.6), (15.6, 13.8, 26), red),
           b((1.6, 9, 25.4), (14.4, 13.8, 25.5), glass), b((6.4, 6.8, 26.6), (9.6, 7.6, 26.8), plastic), b((7.2, 7.8, 26.6), (8.8, 9, 26.8), chrome),
           b((9.8, 5.6, 26.6), (14, 6.9, 26.65), stuff.art('\n'.join(name), {'k': 'dfe2e6'}), density=19 / 4.2, only=('south',))]
    save('corsa_lid', lid)
    door = [b((-1, 3.4, 1), (-0.3, 8.6, 10.4), red), b((-1.2, 7.4, 8.2), (-0.95, 8, 9.8), plastic), b((-0.3, 4, 1.6), (-0.1, 8.4, 10), plastic), b((-0.5, 8.6, 4), (-0.4, 14.2, 10.2), glass, only=('east', 'west'))]
    save('corsa_door', door)
    tyre = stuff.patches(['1c1c1e', '232326', '18181a'])
    hub = stuff.art('kkkkkkkk\nkkggggkk\nkgwggwgk\nkggkkggk\nkggkkggk\nkgwggwgk\nkkggggkk\nkkkkkkkk', {'k': '1c1c1e', 'g': 'a9acb2', 'w': '4a4c52'})
    wheel = []
    for turn in (0, 45):
        e = b((6.8, 5.6 if turn else 5, 6.6 if turn else 6.6), (9.2, 10.4 if turn else 11, 9.4), {'side': tyre, 'end': tyre})
        f = b((6.8, 6.6, 5 if not turn else 5.6), (9.2, 9.4, 11 if not turn else 10.4), {'side': tyre, 'end': tyre})
        for k in (e, f):
            if turn:
                k['from'][1 if k is e else 2] = 5; k['to'][1 if k is e else 2] = 11
                k['rotation'] = {'origin': [8, 8, 8], 'axis': 'x', 'angle': 45}
            wheel.append(k)
    wheel.append(b((6.6, 5.6, 5.6), (9.4, 10.4, 10.4), {'side': hub}, density=8 / 4.8, only=('east', 'west')))
    save('corsa_wheel', wheel)
    png(OUT + 'textures/item/stuff/corsa.png', s.px)
    for worse in range(1, 4):
        png(OUT + f'textures/item/stuff/corsa_{worse}.png', battered(s.px, worse))


def battered(px, worse):
    """Scratches down to the metal first, then dents and soot, and in the end nothing but grey."""
    r = random.Random(80 + worse)
    size = len(px)
    out = [list(row) for row in px]
    red = lambda c: c[3] and c[0] > 110 and c[1] < 90 and c[2] < 90
    if worse == 3:
        for y in range(size):
            for x in range(size):
                if px[y][x][3]:
                    grey = 44 + 0.22 * sum(px[y][x][:3]) / 3 + r.uniform(-13, 13)
                    rust = r.random() < 0.07
                    out[y][x] = shade((grey * (1.35 if rust else 1.02), grey * (1.02 if rust else 1), grey * (0.8 if rust else 0.98)), 1) + (255,)
        return out
    for _ in range(420 if worse == 1 else 1000):
        x, y, long, up = r.randrange(size), r.randrange(size), r.randrange(2, 9), r.choice((-1, 0, 0, 1))
        metal = r.choice(('9a9da3', '7d1218', 'c9ccd1', '6a0f14'))
        for i in range(long):
            a, c = x + i, y + (i // 3) * up
            if a < size and 0 <= c < size and red(px[c][a]):
                out[c][a] = rgb(metal) + (255,)
    if worse == 2:
        spots = [(r.randrange(size), r.randrange(size), r.uniform(3, 9)) for _ in range(150)]
        for y in range(size):
            for x in range(size):
                if out[y][x][3]:
                    # Broken lamps.
                    if min(px[y][x][:3]) > 150 and r.random() < 0.4:
                        out[y][x] = rgb('33363d') + (255,)
                    near = max(0, max(1 - math.hypot(x - a, y - b) / c for a, b, c in spots))
                    out[y][x] = shade(out[y][x], 0.92 - 0.6 * near * r.uniform(0.6, 1)) + (255,)
    return out


if __name__ == '__main__':
    crackers()
    car()
