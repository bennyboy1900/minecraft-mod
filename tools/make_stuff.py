"""Builds what the dealer sells: six small 3D models with their own textures, after the picture Ben has made for them.

Every model is a handful of boxes. A painter gives each face its pixels, all faces end up in one texture per item.
"""
import colorsys, json, math, os, random, struct, zlib

ROOT = os.path.dirname(os.path.abspath(__file__)) + '/../src/main/resources/assets/lockout/'


def rgb(h):
    return tuple(int(h[i:i + 2], 16) for i in (0, 2, 4))


def shade(c, f):
    return tuple(max(0, min(255, round(v * f))) for v in c[:3])


def png(path, px):
    raw = b''.join(b'\0' + b''.join(bytes(p) for p in row) for row in px)
    chunk = lambda k, d: struct.pack('>I', len(d)) + k + d + struct.pack('>I', zlib.crc32(k + d))
    os.makedirs(os.path.dirname(path), exist_ok=True)
    open(path, 'wb').write(b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', struct.pack('>IIBBBBB', len(px[0]), len(px), 8, 6, 0, 0, 0)) + chunk(b'IDAT', zlib.compress(raw, 9)) + chunk(b'IEND', b''))


class Sheet:
    """One texture. Faces are put side by side in rows."""

    def __init__(self, seed, size=64):
        self.size = size
        self.px = [[(0, 0, 0, 0)] * size for _ in range(size)]
        self.x = self.y = self.row = 0
        self.r = random.Random(seed)

    def face(self, w, h, paint):
        w, h = max(1, math.ceil(w - 0.01)), max(1, math.ceil(h - 0.01))
        if self.x + w > self.size:
            self.x, self.y, self.row = 0, self.y + self.row, 0
        assert self.y + h <= self.size
        for j in range(h):
            for i in range(w):
                c = paint(i, j, w, h, self.r)
                self.px[self.y + j][self.x + i] = (0, 0, 0, 0) if c is None else tuple(c[:3]) + (255,)
        uv = [self.x, self.y, self.x + w, self.y + h]
        self.x += w
        self.row = max(self.row, h)
        return [round(v * 16 / self.size, 4) for v in uv]


def flat(color, noise=0.0):
    base = rgb(color)
    return lambda x, y, w, h, r: shade(base, 1 + r.uniform(-noise, noise))


def patches(colors, block=1):
    """Soft pixel noise out of a few related colours."""
    cs = [rgb(c) for c in colors]
    return lambda x, y, w, h, r: r.choice(cs)


def art(text, colors):
    lines = text.strip('\n').split('\n')
    return lambda x, y, w, h, r: (lambda c: None if c == '.' else shade(rgb(colors[c]), 1 + r.uniform(-0.025, 0.025)))(lines[min(y, len(lines) - 1)][min(x, len(lines[0]) - 1)])


def box(sheet, a, b, paints, density=1, turn=None, only=None, light=0, tint=None):
    dx, dy, dz = (b[i] - a[i] for i in range(3))
    size = {'north': (dx, dy), 'south': (dx, dy), 'east': (dz, dy), 'west': (dz, dy), 'up': (dx, dz), 'down': (dx, dz)}
    faces = {}
    for side, (w, h) in size.items():
        if only and side not in only:
            continue
        paint = paints if callable(paints) else paints.get(side) or paints.get('side' if side not in ('up', 'down') else 'end') or paints['side']
        faces[side] = {'uv': sheet.face(w * density, h * density, paint), 'texture': '#t'}
        if tint is not None:
            faces[side]['tintindex'] = tint
    e = {'from': [round(v, 4) for v in a], 'to': [round(v, 4) for v in b], 'faces': faces}
    if turn:
        e['rotation'] = turn
    if light:
        e['light_emission'] = light
        e['shade'] = False
    return e


def octagon(sheet, wide, corner, y0, y1, paint, density=1, ends=None):
    """A round body: two boxes and two turned ones that cut the edges. The front is north."""
    flatside = wide - 2 * corner
    slant = corner * math.sqrt(2)
    deep = (wide + flatside) / math.sqrt(2)
    c = 8
    ends = ends or paint
    both = lambda side: {'side': paint.get(side, paint['side']) if isinstance(paint, dict) else paint, 'end': ends}
    list_ = []
    p = paint if isinstance(paint, dict) else {'side': paint}
    side = p['side']
    list_.append(box(sheet, (c - flatside / 2, y0, c - wide / 2), (c + flatside / 2, y1, c + wide / 2), {'north': p.get('north', side), 'south': p.get('south', p.get('north', side)), 'side': side, 'end': ends}, density, only=('north', 'south', 'up', 'down')))
    list_.append(box(sheet, (c - wide / 2, y0, c - flatside / 2), (c + wide / 2, y1, c + flatside / 2), {'side': p.get('east', side), 'end': ends}, density, only=('east', 'west', 'up', 'down')))
    for angle in (45, -45):
        list_.append(box(sheet, (c - slant / 2, y0, c - deep / 2), (c + slant / 2, y1, c + deep / 2), {'side': p.get('slant', side), 'end': ends}, density, only=('north', 'south', 'up', 'down'),
                         turn={'origin': [8, 8, 8], 'axis': 'y', 'angle': angle}))
    return list_


def display(gui, first, third, ground=0.45, gui_rot=(28, 215, 0), gui_shift=(0, 0, 0), first_rot=(0, 25, 0), third_rot=(0, 0, 0)):
    return {
        'gui': {'rotation': list(gui_rot), 'translation': list(gui_shift), 'scale': [gui] * 3},
        'ground': {'rotation': [0, 0, 0], 'translation': [0, 2.5, 0], 'scale': [ground] * 3},
        'fixed': {'rotation': [0, 0, 0], 'translation': [0, 0, 0], 'scale': [gui * 0.8] * 3},
        'thirdperson_righthand': {'rotation': list(third_rot), 'translation': [0, 2.4, 0.6], 'scale': [third] * 3},
        'thirdperson_lefthand': {'rotation': list(third_rot), 'translation': [0, 2.4, 0.6], 'scale': [third] * 3},
        'firstperson_righthand': {'rotation': list(first_rot), 'translation': [0.6, 3, 0], 'scale': [first] * 3},
        'firstperson_lefthand': {'rotation': [first_rot[0], -first_rot[1], first_rot[2]], 'translation': [0.6, 3, 0], 'scale': [first] * 3},
    }


def save(name, texture, elements, shown):
    path = ROOT + f'models/item/stuff/{name}.json'
    os.makedirs(os.path.dirname(path), exist_ok=True)
    json.dump({'gui_light': 'side', 'textures': {'t': 'lockout:item/stuff/' + texture, 'particle': 'lockout:item/stuff/' + texture}, 'elements': elements, 'display': shown}, open(path, 'w'), separators=(',', ':'))


def item(name, model):
    json.dump({'model': model}, open(ROOT + f'items/{name}.json', 'w'), indent='\t')


def plain(name, tint=None):
    m = {'type': 'minecraft:model', 'model': 'lockout:item/stuff/' + name}
    if tint is not None:
        m['tints'] = [{'type': 'minecraft:custom_model_data', 'index': 0, 'default': tint}]
    return m


def using(yes, no):
    return {'type': 'minecraft:condition', 'property': 'minecraft:using_item', 'on_true': yes, 'on_false': no}


# ------------------------------------------------------------------ vape

def vape(name='vape', rainbow=False):
    s = Sheet(11)
    dark = patches(['232326', '232326', '27272a', '2c2c30', '363639'])
    # Nearly white, the flavour gives it its colour.
    skin = patches(['e6e6e6', 'eeeeee', 'f6f6f6', 'dcdcdc'])
    front = art('''
kkkkk
kkgkk
kkGkk
kkGkk
kkkkk
kmmkk
kkmmk
kmkmk
kkkkk
kkkmk''', {'k': '242427', 'g': '4a7dff', 'G': '2f5fe0', 'm': '37373a'})
    if rainbow:
        # All colours from the bottom to the top. The tint stays white.
        band = lambda x, y, w, h, r: shade([255 * c for c in colorsys.hsv_to_rgb(((y + 0.5) / max(h, 2) * 0.86 + (0.05 if x % 2 else 0)) % 1, 0.78, 1)], 1 + r.uniform(-0.04, 0.04))
        skin = band
    window = lambda x, y, w, h, r: front(x + 1, y + 1, 5, 10, r)
    top = patches(['3a3a3e', '34343a'])
    shape = [
        box(s, (5.5, 0, 6.5), (10.5, 10, 9.5), {'side': skin, 'end': skin}, tint=0),
        # The black window with the lights sits on top of the coloured case.
        box(s, (6.5, 1, 6.4), (9.5, 9, 6.5), window, only=('north',)),
        box(s, (6, 10, 6.6), (10, 10.6, 9.4), {'side': dark, 'end': top}),
        box(s, (6.4, 12, 6.9), (9.6, 12.6, 9.1), {'side': dark, 'end': top}),
    ]
    ring = patches(['e8e8e8', 'ffffff', 'c4c4c4', 'd8d8d8'])
    if rainbow:
        ring = lambda x, y, w, h, r: tuple(round(255 * c) for c in colorsys.hsv_to_rgb((x + 0.5) / w, 0.78, 1))
    mouth = lambda x, y, w, h, r: rgb('050506') if 0 < x < w - 1 and 0 < y < h - 1 else rgb('4b4b50')
    mouthpiece = box(s, (6.8, 12.6, 6.8), (9.2, 16, 9.2), {'side': patches(['1f1f22', '29292c', '242427']), 'end': patches(['1f1f22'])}, only=('north', 'south', 'east', 'west'))
    rim = box(s, (6.8, 12.6, 6.8), (9.2, 16, 9.2), mouth, 2, only=('up',))
    glow = box(s, (6, 10.6, 6.6), (10, 12, 9.4), {'side': ring, 'end': ring}, tint=0)
    bright = dict(glow, light_emission=15, shade=False)
    look = display(0.95, 0.46, 0.5, first_rot=(0, 158, 0))
    png(ROOT + 'textures/item/stuff/' + name + '.png', s.px)
    save(name, name, shape + [mouthpiece, rim, glow], look)
    save(name + '_on', name, shape + [mouthpiece, rim, bright], look)


def vapes():
    vape()
    vape('vape_rainbow', True)
    each = lambda name: using(plain(name + '_on', 0x2F6BFF), plain(name, 0x2F6BFF))
    item('vape', {'type': 'minecraft:select', 'property': 'minecraft:custom_model_data', 'index': 0, 'cases': [{'when': 'rainbow', 'model': each('vape_rainbow')}], 'fallback': each('vape')})


# ------------------------------------------------------------------ joint

def joint():
    s = Sheet(12)
    paper = ['f2f0ee', 'e2dfdd', 'f7f6f4', 'cfccca']
    def wrap(x, y, w, h, r):
        if (x, y) in ((1, 1), (2, 2), (1, 3), (0, 4), (1, 4)):
            return rgb(r.choice(['7f8b42', '6b7734', '8d9a4e']))
        return rgb(r.choice(paper))
    filt = patches(['b5752f', 'a5672a', 'c08238', '95591f'])
    tip = patches(paper)
    base = [
        box(s, (6.5, 0, 6.5), (9.5, 4, 9.5), {'side': filt, 'end': patches(['8a5220', 'a5672a', '6f4019'])}),
        box(s, (6.6, 4, 6.6), (9.4, 12, 9.4), {'side': wrap, 'end': tip}),
    ]
    end = [
        box(s, (7, 12, 7), (9, 14, 9), {'side': tip, 'end': tip}),
        box(s, (7.6, 14, 7.6), (8.6, 15.4, 8.6), {'side': tip, 'end': tip}),
    ]
    ember = patches(['ff8a1e', 'ffb13d', 'ff5a12', 'ffd76a'])
    ash = patches(['6d6a69', '8b8886', '55524f'])
    lit = [
        box(s, (6.95, 12, 6.95), (9.05, 13, 9.05), {'side': ember, 'end': ember}, light=15),
        box(s, (7.1, 13, 7.1), (8.9, 13.7, 8.9), {'side': ash, 'end': ash}),
    ]
    short = [box(s, (6.6, 4, 6.6), (9.4, 8, 9.4), {'side': wrap, 'end': tip})]
    burnt = [
        box(s, (6.95, 8, 6.95), (9.05, 9, 9.05), {'side': ember, 'end': ember}, light=15),
        box(s, (7.1, 9, 7.1), (8.9, 9.6, 8.9), {'side': ash, 'end': ash}),
    ]
    look = display(1.0, 0.42, 0.45, gui_rot=(25, 215, -48), first_rot=(0, -20, 0))
    png(ROOT + 'textures/item/stuff/joint.png', s.px)
    save('joint', 'joint', base + end, look)
    save('joint_lit', 'joint', base + lit, look)
    save('joint_short', 'joint', base[:1] + short + burnt, look)
    item('joint', using({'type': 'minecraft:range_dispatch', 'property': 'minecraft:use_duration', 'remaining': False, 'fallback': plain('joint'),
                         'entries': [{'threshold': 12, 'model': plain('joint_lit')}, {'threshold': 46, 'model': plain('joint_short')}]}, plain('joint')))


# ------------------------------------------------------------------ beer

def beer():
    s = Sheet(13)
    glass = patches(['8a4708', '9c5410', 'a85f16', '7a3d06', 'b06a1c'])
    dark = patches(['5e2f05', '6b3706', '7a3d06'])
    label = art('''
ccccccc
cggcggc
ccgcccc
ccgggcc
ccgggcc
cgccgcc
ggcccgg''', {'c': 'e6d9bd', 'g': '8f7d66'})
    labelside = art('''
ccccccc
gggcccg
cccgggc
ccccccc
ccccccc
gcccggg
ccccccc''', {'c': 'd8caac', 'g': '9a8a72'})
    def body(x, y, w, h, r):
        return (dark if y >= h - 1 or x in (0, w - 1) else glass)(x, y, w, h, r)
    parts = [
        box(s, (4.5, 0, 4.5), (11.5, 9, 11.5), {'side': body, 'end': dark}),
        box(s, (4.4, 1.7, 4.4), (11.6, 7.2, 11.6), {'north': label, 'south': label, 'side': labelside}, only=('north', 'south', 'east', 'west')),
        box(s, (5.3, 9, 5.3), (10.7, 10.2, 10.7), {'side': glass, 'end': glass}),
        box(s, (6.2, 10.2, 6.2), (9.8, 14, 9.8), {'side': body, 'end': patches(['3a1c03'])}),
    ]
    grey = patches(['9d9da0', 'b1b1b4', '8c8c90', 'c2c2c5'])
    cap = octagon(s, 5, 1.1, 13.4, 15.6, grey, ends=flat('b4b4b7'))
    foam = [box(s, (6.4, 14, 6.4), (9.6, 14.5, 9.6), patches(['fff6df', 'f6e8c6', 'ffffff']))]
    look = display(0.92, 0.42, 0.5, first_rot=(0, -20, 0))
    png(ROOT + 'textures/item/stuff/beer.png', s.px)
    save('beer', 'beer', parts + cap, look)
    save('beer_open', 'beer', parts + foam, look)
    item('beer', using({'type': 'minecraft:range_dispatch', 'property': 'minecraft:use_duration', 'remaining': False, 'fallback': plain('beer'),
                        'entries': [{'threshold': 9, 'model': plain('beer_open')}]}, plain('beer')))


# ------------------------------------------------------------------ lsd

def blotter():
    s = Sheet(14)
    top = art('''
.PPccmcPP.c
PPcccmcccPP
Pccmmmmmcc.
ccmmpppmmcc
cmmpppppmmc
mmmppMppmmm
cmmpppppmmc
ccmmpppmmcc
.ccmmmmmccP
PPcccmcccPP
PP.ccmcc.PP''', {'P': 'dd6fa3', 'p': 'ea86a5', 'c': 'efe3c4', 'm': '7a3f96', 'M': 'b0357f'})
    edge = patches(['dccfae', 'c98aa6', 'efe3c4'])
    sheet_ = [box(s, (2.5, 7.6, 2.5), (13.5, 8.2, 13.5), {'side': edge, 'end': top})]
    look = display(1.05, 0.4, 0.35, gui_rot=(48, 215, 0), first_rot=(35, 0, 0))
    png(ROOT + 'textures/item/stuff/blotter.png', s.px)
    save('blotter', 'blotter', sheet_, look)
    item('blotter', plain('blotter'))


# ------------------------------------------------------------------ shrooms

def shrooms():
    s = Sheet(15)
    cap = patches(['b57a3c', 'a56c31', 'c48a4b', '97602a', 'cf9a5e'])
    light = patches(['cf9a5e', 'c48a4b', 'd9a86e'])
    under = patches(['8a5a2c', '7a4d24', '96653a'])
    stem = patches(['efe6d0', 'e2d5b8', 'f6efdd', 'd2c3a2'])
    big = [
        box(s, (4.5, 0, 6), (7.5, 6, 9), {'side': stem, 'end': stem}),
        box(s, (5.2, 0, 8.6), (7.2, 2, 10), {'side': stem, 'end': stem}),
        box(s, (2, 5.6, 3.5), (10, 8.4, 11.5), {'side': cap, 'up': light, 'down': under}),
        box(s, (3, 8.4, 4.5), (9, 9.9, 10.5), {'side': cap, 'up': cap, 'down': under}),
        box(s, (4.1, 9.9, 5.6), (7.9, 11.6, 9.4), {'side': cap, 'up': light, 'down': under}),
    ]
    small = [
        box(s, (10.4, 0, 3), (12.6, 3.2, 5.2), {'side': stem, 'end': stem}),
        box(s, (9, 3, 1.6), (14, 5, 6.6), {'side': cap, 'up': light, 'down': under}),
        box(s, (10, 5, 2.6), (13, 6.4, 5.6), {'side': cap, 'up': light, 'down': under}),
    ]
    flesh = patches(['f3e7cd', 'e6d6b4', 'dcc9a2'])
    bitten = big[:2] + [
        box(s, (2, 5.6, 3.5), (6.4, 8.4, 11.5), {'side': cap, 'up': light, 'down': under, 'east': flesh}),
        box(s, (6.4, 5.6, 7), (10, 8.4, 11.5), {'side': cap, 'up': light, 'down': under, 'north': flesh}),
        box(s, (3, 8.4, 4.5), (6.2, 9.9, 10.5), {'side': cap, 'up': cap, 'down': under, 'east': flesh}),
    ]
    look = display(0.95, 0.42, 0.45, first_rot=(0, -20, 0))
    png(ROOT + 'textures/item/stuff/shrooms.png', s.px)
    save('shrooms', 'shrooms', big + small, look)
    save('shrooms_1', 'shrooms', big, look)
    save('shrooms_2', 'shrooms', bitten, look)
    save('shrooms_3', 'shrooms', big[:2], look)
    item('shrooms', using({'type': 'minecraft:range_dispatch', 'property': 'minecraft:use_duration', 'remaining': False, 'fallback': plain('shrooms'),
                           'entries': [{'threshold': 14, 'model': plain('shrooms_1')}, {'threshold': 27, 'model': plain('shrooms_2')}, {'threshold': 40, 'model': plain('shrooms_3')}]}, plain('shrooms')))


# ------------------------------------------------------------------ white monster

def monster():
    s = Sheet(16, 128)
    white, spot = ['eceaea', 'f4f3f3', 'e4e2e2'], ['b4b2b3', 'a5a3a4', 'c6c4c5']
    front = art('''
wwwwwwwwww
wwwwwgwwww
wggwwwwwgw
wwwwwwwwww
wkkwkkwkkw
wwkkwkkwkk
wwkkwkkwkk
wwkkwkkwkw
wwwkwkkwkw
wwkkwkkwkw
wwkwwkkwkw
wwkwwwkwkw
wwkwwwkwww
wwwwwwkwww
wwwwwwwwww
kwkwkkkwkk
kkkwwkwwkw
kwkwwkwwkk
wwwwwwwwww
wbbwbbwbbw
wwwwwwwwww
wwbbbbbwww
wwwwwwwwww
gwwwwwwwwg''', {'w': 'efedee', 'g': 'bab8b9', 'k': '2a292b', 'b': '56a6b4'})
    def pattern(x, y, w, h, r):
        import math as m
        v = m.sin(x * 1.9 + y * 0.7) + m.sin(y * 1.3 - x * 0.9 + 1.7) + r.uniform(-0.45, 0.45)
        return rgb(r.choice(spot if v > 0.75 else white))
    grey, deep, top = patches(['a2a1a3', 'b3b2b4', '949395']), flat('807f82'), flat('a9a8aa')
    can = octagon(s, 8, 1.5, 1, 13, {'side': pattern, 'north': front, 'slant': pattern}, 2, ends=deep)
    can += octagon(s, 7, 1.4, 0, 1, grey, 1, ends=top)
    can += octagon(s, 7, 1.4, 13, 13.7, grey, 1, ends=top)
    can += octagon(s, 6, 1.2, 13.7, 13.72, deep, 1, ends=deep)
    ring = patches(['c9c8ca', 'bdbcbf'])
    shut = [box(s, (7.1, 13.72, 6), (8.9, 14.1, 9.2), ring), box(s, (7.6, 14.1, 6.3), (8.4, 14.13, 7.3), flat('6d6c6f'))]
    hole = [box(s, (6.9, 13.72, 5.4), (9.1, 13.76, 7.2), flat('101012')),
            box(s, (7.1, 13.9, 7.4), (8.9, 14.25, 10.4), ring, turn={'origin': [8, 13.9, 7.6], 'axis': 'x', 'angle': -45})]
    look = display(0.98, 0.44, 0.52, first_rot=(0, -22, 0))
    png(ROOT + 'textures/item/stuff/white_monster.png', s.px)
    save('white_monster', 'white_monster', can + shut, look)
    save('white_monster_open', 'white_monster', can + hole, look)
    item('white_monster', using({'type': 'minecraft:range_dispatch', 'property': 'minecraft:use_duration', 'remaining': False, 'fallback': plain('white_monster'),
                                 'entries': [{'threshold': 12, 'model': plain('white_monster_open')}]}, plain('white_monster')))


# ------------------------------------------------------------------ bat of the wooden runner

def bat():
    s = Sheet(17)
    wood = patches(['a5713c', 'b07b44', '996532', 'b98650'])
    grip = lambda x, y, w, h, r: rgb('3b2b22' if y % 2 else '53402f')
    parts = [
        box(s, (7, 0, 7), (9, 1, 9), wood),
        box(s, (7.4, 1, 7.4), (8.6, 5, 8.6), {'side': grip, 'end': wood}),
        box(s, (7.3, 5, 7.3), (8.7, 8, 8.7), wood),
        box(s, (6.9, 8, 6.9), (9.1, 11, 9.1), wood),
        box(s, (6.5, 11, 6.5), (9.5, 18, 9.5), wood),
        box(s, (6.9, 18, 6.9), (9.1, 18.6, 9.1), wood),
    ]
    look = display(0.85, 0.85, 1.0, gui_rot=(25, 215, -45), third_rot=(0, 0, 0))
    for k in ('thirdperson_righthand', 'thirdperson_lefthand'):
        look[k] = {'rotation': [0, 0, 0], 'translation': [0, 7.5, 1], 'scale': [1.15] * 3}
    png(ROOT + 'textures/item/stuff/bat.png', s.px)
    save('bat', 'bat', parts, look)
    item('bat', plain('bat'))


# ------------------------------------------------------------------ skins

class Skin:
    """64 x 64, painted box by box in the layout every model of the game uses."""

    def __init__(self, seed, width=64):
        self.px = [[(0, 0, 0, 0)] * width for _ in range(64)]
        self.r = random.Random(seed)

    def box(self, u, v, w, h, d, paint):
        """paint(side, x, y, width, height) with x from the left as seen from outside."""
        for side, x0, y0, fw, fh in (('top', u + d, v, w, d), ('bottom', u + d + w, v, w, d), ('right', u, v + d, d, h), ('front', u + d, v + d, w, h),
                                     ('left', u + d + w, v + d, d, h), ('back', u + 2 * d + w, v + d, w, h)):
            for y in range(fh):
                for x in range(fw):
                    c = paint(side, x, y, fw, fh)
                    if c is not None:
                        self.px[y0 + y][x0 + x] = tuple(c[:3]) + (255,)

    def pick(self, *colors):
        return rgb(self.r.choice(colors))

    def save(self, name):
        png(ROOT + f'textures/entity/{name}.png', self.px)


def dealer():
    s = Skin(21)
    skin = ('b98766', 'b27f5f', 'bd8d6c', 'aa7856')
    beard = ('6f6459', '7d7267', '5f564d', '8a7f73')
    face = art('''
ssssssss
ssssssss
sbbbbbbs
swgssgws
seesseEs
ssssssss
dbdssdbd
bbbbbbbb
bbbmmbbb
bbbbbbbb''', {'s': 'b98766', 'b': '6a5f55', 'w': 'e9e2d6', 'g': '4f6b52', 'e': '8d5f52', 'E': '935f55', 'm': '7c3f38', 'd': '9a7a64'})
    def head(side, x, y, w, h):
        if side == 'front':
            return face(x, y, w, h, s.r)
        if side in ('left', 'right') and y > 5 + (x if side == 'left' else w - 1 - x) // 3:
            return s.pick(*beard)
        return s.pick(*skin) if side != 'top' else s.pick('5a5047', '4d443c')
    s.box(0, 0, 8, 10, 8, head)
    s.box(24, 0, 2, 4, 2, lambda side, x, y, w, h: s.pick('c4806a', 'b8745f', 'cc8a72') if y > 1 else s.pick(*skin))
    # A knitted cap with a hole in it
    def cap(side, x, y, w, h):
        if side == 'bottom':
            return None
        if side == 'top':
            return s.pick('7a2f2a', '6a2622', '86382f')
        if y > 3:
            return None
        if y == 3:
            return s.pick('5b1f1c', '4f1a18')
        if side == 'left' and (x, y) in ((3, 1), (4, 1), (3, 2)):
            return s.pick(*skin)
        return rgb('86382f') if x % 2 else rgb('6a2622')
    s.box(32, 0, 8, 10, 8, cap)
    s.box(16, 20, 8, 12, 6, lambda side, x, y, w, h: s.pick('5c6b4a', '53613f', '667653') if (x + y) % 5 else s.pick('4a5638'))
    # A coat that was olive once, open in front, with patches, a rope as a belt and things in the pockets
    def coat(side, x, y, w, h):
        base = s.pick('5b5340', '544c3a', '635a46', '4d4635')
        if side == 'top':
            return base
        if side == 'front':
            if x in (3, 4) and y < 17:
                return s.pick('d0c6b2', 'c4b9a4', 'b8ad98') if y < 7 else s.pick('8a8272', '7d7566')
            if x in (2, 5) and y < 17:
                return s.pick('3f392b', '464032')
            if y == 10:
                return s.pick('b79a5e', 'a88c52')
            if x < 2 and 12 <= y <= 14:
                return rgb('6b3f86') if y == 12 and x == 1 else s.pick('7a4b34', '6d422d')
            if x > 5 and 13 <= y <= 15:
                return rgb('4fb36a') if y == 13 and x == 6 else s.pick('3e4f63', '36465a')
        if side == 'back' and 3 <= x <= 5 and 5 <= y <= 8:
            return s.pick('7f3b33', '733530') if (x + y) % 2 else rgb('8d4a3f')
        if side == 'right' and 1 <= x <= 3 and 9 <= y <= 11:
            return s.pick('3e4f63', '46586e')
        if y >= 18 and s.r.random() < 0.4 or y == 19 and s.r.random() < 0.6:
            return None
        return s.pick('3a3427', '423b2d') if y > 15 and s.r.random() < 0.5 else base
    s.box(0, 38, 8, 20, 6, coat)
    def arm(side, x, y, w, h):
        return s.pick('7f3b33', '8d4a3f') if side == 'front' and 1 <= x <= 2 and 3 <= y <= 5 else s.pick('5b5340', '544c3a', '4d4635')
    s.box(44, 22, 4, 8, 4, arm)
    # Gloves without fingertips
    s.box(40, 38, 8, 4, 4, lambda side, x, y, w, h: s.pick('2f3136', '3a3c42') if 2 <= x <= 5 else s.pick('5b5340', '544c3a'))
    s.box(0, 22, 4, 12, 4, lambda side, x, y, w, h: (s.pick('2c2621', '241f1b') if y > 8 else s.pick(*skin) if side == 'front' and (x, y) in ((1, 4), (2, 4), (2, 5)) else s.pick('46505f', '3d4655', '4f5a6a')) if side != 'bottom' else rgb('1a1613'))
    s.save('dealer')


def sahur():
    """A split log on two legs. The front of the inner box carries the face."""
    s = Skin(9, 128)
    bark = ('8a5a30', '7f512a', '946339', '754a26')
    pale = ('c08a4e', 'b98247', 'c99557', 'ad7840')
    def grain(side, x, y, w, h):
        if side in ('top', 'bottom'):
            ring = max(abs(2 * x - w + 1), abs(2 * y - h + 1)) // 2
            return s.pick('d9ab6c', 'd2a262') if ring % 2 else s.pick('b98549', 'b17d42')
        line = (x * 7 + (y // 5) * 3 + (0 if side in ('left', 'back') else 2)) % 5
        if line == 0:
            return s.pick('9c6a38', '946333')
        if (x * 3 + y * 5) % 37 == 0:
            return rgb('7a4f29')
        return s.pick(*pale)
    def rim(paint):
        return lambda side, x, y, w, h: s.pick(*bark) if side not in ('top', 'bottom') and (y == 0 or y == h - 1) else paint(side, x, y, w, h)
    face = art('''
........
.dd..dd.
d......d
........
........
........
...dd...
........
........
........
r......r
rmmmmmmr
.mwwwwm.
.mmmmmm.
..mttm..
...rr...''', {'d': '6b4422', 'm': '2a120c', 'w': 'f3ead8', 't': 'b04a45', 'r': '94602f'})
    def front(side, x, y, w, h):
        if side == 'front' and y < 16:
            c = face(x, y, w, h, s.r)
            if c is not None:
                return c
        return grain(side, x, y, w, h)
    s.box(0, 0, 10, 23, 8, rim(grain))
    s.box(40, 0, 8, 23, 10, rim(front))
    limb = lambda side, x, y, w, h: s.pick(*bark) if y % 4 == 0 else s.pick('a87241', 'a06a3a', 'b27b48')
    s.box(80, 0, 2, 11, 2, limb)
    s.box(80, 16, 2, 10, 2, limb)
    s.box(92, 16, 3, 2, 6, lambda side, x, y, w, h: s.pick('9a6636', '8f5d30', 'a5703d'))
    s.box(92, 0, 3, 3, 3, lambda side, x, y, w, h: s.pick('9a6636', '8f5d30', 'a5703d'))
    # Eyes, brow and nose stand out of the wood.
    pupil = lambda side, x, y, w, h: rgb('14100e') if side == 'front' and 1 <= x <= 2 and 1 <= y <= 3 and (x, y) != (1, 1) else s.pick('f6f1e4', 'efe8d8')
    s.box(80, 32, 4, 5, 1, pupil)
    s.box(80, 40, 4, 1, 2, lambda side, x, y, w, h: s.pick('5a381c', '4f3018'))
    s.box(94, 40, 2, 4, 3, lambda side, x, y, w, h: s.pick('b57c43', 'aa733c', 'bf864b'))
    s.save('sahur')
    glow = Skin(9, 128)
    glow.box(80, 32, 4, 5, 1, lambda side, x, y, w, h: (rgb('2a0500') if 1 <= x <= 2 and 1 <= y <= 3 else rgb('fff0cc')) if side == 'front' else None)
    glow.save('sahur_eyes')


def herobrine():
    """The old blue shirt, and nothing in the eyes."""
    s = Skin(66)
    hair, skin = ('2f200d', '2a1c0b', '342410'), ('b4846d', 'ab7b64', 'bb8b73')
    face = art('''
hhhhhhhh
hhhhhhhh
hsssssss
ssssssss
swwsswws
sssnnsss
ssbbbbss
ssbssbss''', {'h': '2f200d', 's': 'b4846d', 'w': 'ffffff', 'n': '8a5a45', 'b': '5d3b28'})
    def head(side, x, y, w, h):
        if side == 'front':
            return rgb('ffffff') if y == 4 and x in (1, 2, 5, 6) else face(x, y, w, h, s.r)
        if side == 'top' or side != 'bottom' and y < 4:
            return s.pick(*hair)
        return s.pick(*hair) if side == 'back' and y < 6 else s.pick(*skin)
    s.box(0, 0, 8, 8, 8, head)
    shirt = ('0a7f7f', '087474', '0c8a8a')
    s.box(16, 16, 8, 12, 4, lambda side, x, y, w, h: s.pick(*skin) if side == 'front' and y < 2 and 2 < x < 5 else s.pick(*shirt))
    for u, v in ((40, 16), (32, 48)):
        s.box(u, v, 4, 12, 4, lambda side, x, y, w, h: s.pick(*shirt) if side == 'top' or side != 'bottom' and y < 5 else s.pick(*skin))
    for u, v in ((0, 16), (16, 48)):
        s.box(u, v, 4, 12, 4, lambda side, x, y, w, h: s.pick('3a3189', '332b7a', '413896') if side == 'top' or side != 'bottom' and y < 10 else s.pick('5a5a5a', '505050'))
    s.save('herobrine')


# ------------------------------------------------------------------ the yellow rooms

def rooms():
    r = random.Random(1996)
    def tile(name, paint):
        png(ROOT + f'textures/block/{name}.png', [[tuple(paint(x, y)[:3]) + (255,) for x in range(16)] for y in range(16)])
    def noise(c, f=0.02):
        return shade(rgb(c), 1 + r.uniform(-f, f))
    # Old wallpaper: pale stripes with little arrows in between
    def paper(x, y):
        if x % 8 == 0:
            return noise('b9a556')
        if x % 8 == 4:
            return noise('c9b769') if (y + 1) % 4 else noise('b09a49')
        return noise('b5a04e') if (x % 8 in (3, 5) and y % 4 == 2) or (x % 8 in (2, 6) and y % 4 == 1) else noise('c6b262')
    tile('backrooms_wall', paper)
    def base(x, y):
        if y < 12:
            return shade(paper(x, y), 1 - max(0, y - 7) * 0.02)
        return noise('d8cda0') if y == 12 else noise('8d7b3e') if y == 15 else noise('c2b47e')
    tile('backrooms_wall_base', base)
    tile('backrooms_carpet', lambda x, y: noise(r.choice(['9c8a52', '94824b', 'a3915a', '8b7a45']), 0.05))
    tile('backrooms_ceiling', lambda x, y: noise('a39c7c') if x == 0 or y == 0 else noise('b5ae8e') if x == 15 or y == 15 else noise(r.choice(['d6cfae', 'd0c9a7', 'dbd5b5'] + ['b9b291'] * (r.random() < 0.3)), 0.01))
    tile('backrooms_lamp', lambda x, y: noise('a39c7c') if x in (0, 15) else noise('fffbe0', 0.005) if 3 <= x <= 5 or 10 <= x <= 12 else noise('f7efc4', 0.01))
    tile('backrooms_lamp_off', lambda x, y: noise('8b8468') if x in (0, 15) else noise('8f8b78') if 3 <= x <= 5 or 10 <= x <= 12 else noise('77725e'))
    def out(path, data):
        os.makedirs(os.path.dirname(ROOT + path), exist_ok=True)
        open(ROOT + path, 'w').write(json.dumps(data, indent='\t') + '\n')
    for name in ('backrooms_wall', 'backrooms_wall_base', 'backrooms_carpet', 'backrooms_ceiling', 'backrooms_lamp', 'backrooms_lamp_off'):
        out(f'models/block/{name}.json', {'parent': 'minecraft:block/cube_all', 'textures': {'all': f'lockout:block/{name}'}})
    for name in ('backrooms_wall', 'backrooms_wall_base', 'backrooms_carpet', 'backrooms_ceiling'):
        out(f'blockstates/{name}.json', {'variants': {'': {'model': f'lockout:block/{name}'}}})
    out('blockstates/backrooms_lamp.json', {'variants': {'lit=true': {'model': 'lockout:block/backrooms_lamp'}, 'lit=false': {'model': 'lockout:block/backrooms_lamp_off'}}})


def puff():
    """One breath of vapour: soft lumps in big pixels."""
    r, n = random.Random(5), 32
    lumps = [(16 + r.uniform(-6, 6), 16 + r.uniform(-6, 6), r.uniform(5, 9)) for _ in range(9)]
    def dot(x, y):
        a = 1
        for cx, cy, s in lumps:
            a *= 1 - 0.42 * max(0, 1 - ((x - cx) ** 2 + (y - cy) ** 2) / (s * s))
        a = (1 - a) * max(0, 1 - ((x - 15.5) ** 2 + (y - 15.5) ** 2) / 225) ** 0.5
        light = round(255 - 34 * y / n)
        return (light, light, light, round(255 * min(1, round(a * 1.5 * 8) / 8)))
    png(ROOT + 'textures/event/puff.png', [[dot(x, y) for x in range(n)] for y in range(n)])


for make in (puff, rooms, sahur, herobrine, dealer, vapes, joint, beer, blotter, shrooms, monster, bat):
    make()
print('stuff done')
