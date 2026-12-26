"""The e-scooter, the fire extinguisher and the jackhammer, after the pictures Ben has made for them.

Every thing consists of parts that the game moves on its own: wheels, handlebar, needle, chisel. A part is written down
in the space of the whole thing, 16 units to a block, and is moved so that its joint is in the middle of its model.
The picture in the inventory is put together out of the same parts. Painted faces are grey and get their colour from the
game, that is how the golden ones and the rainbow ones are made.
"""
import importlib.util, json, math, os

HERE = os.path.dirname(os.path.abspath(__file__))
spec = importlib.util.spec_from_file_location('stuff', HERE + '/make_stuff.py')
stuff = importlib.util.module_from_spec(spec)
spec.loader.exec_module(stuff)
patches, rgb, shade, Sheet, png, save, item, ROOT = (getattr(stuff, n) for n in 'patches rgb shade Sheet png save item ROOT'.split())

BLACK = patches(['1b1b1e', '1e1e21', '212125', '1c1c1f'])
RUBBER = patches(['151517', '19191b', '1d1d20', '232327'])
GREY = patches(['3a3b40', '404146', '37383c', '45464c'])
DARK = patches(['2b2c31', '303137', '34353b', '28292d'])
STEEL = patches(['9a9ca3', 'a4a6ad', '8f9198', 'adafb6'])
LIGHT = patches(['b7b9c0', 'c4c6cc', 'aeb0b7'])
CREAM = patches(['e2d9ba', 'e8dfc2', 'dcd3b3'])
WHITE = patches(['e9e9ec', 'f3f3f5', 'e2e2e6'])
PAINT = patches(['f2f2f2', 'ffffff', 'e9e9e9', 'dedede', 'f7f7f7'])
SHADED = patches(['c4c4c4', 'cdcdcd', 'bababa', 'd2d2d2'])
AMBER = patches(['8a4a10', '95521a'])


def grip(x, y, w, h, r):
    """Little squares, so that no foot slips."""
    return shade(rgb('2a292e') if (x // 2 + y // 2) % 2 else rgb('37363c'), 1 + r.uniform(-0.08, 0.08))


def ribs(x, y, w, h, r):
    return shade(rgb('0f0f11') if x % 4 == 3 else rgb('27272b'), 1 + r.uniform(-0.1, 0.1))


class Part:
    """Boxes around one joint."""

    def __init__(self, name, joint=(0, 0, 0), size=128, seed=1, density=2):
        self.name, self.joint, self.density = name, joint, density
        self.sheet, self.list = Sheet(seed, size), []

    def box(self, x0, y0, z0, x1, y1, z1, paint, tint=None, turn=None, only=None, light=0, density=None):
        """@param turn (axis, degrees) or (axis, degrees, place it turns around)"""
        j = self.joint
        move = lambda p: [round(p[i] - j[i] + 8, 4) for i in range(3)]
        rotation = None
        if turn:
            axis, angle = turn[:2]
            middle = turn[2] if len(turn) > 2 else ((x0 + x1) / 2, (y0 + y1) / 2, (z0 + z1) / 2)
            rotation = {'origin': move(middle), 'axis': axis, 'angle': angle}
        self.list.append(stuff.box(self.sheet, move((x0, y0, z0)), move((x1, y1, z1)), paint, density or self.density, turn=rotation, only=only, light=light, tint=tint))
        return self

    def both(self, x0, y0, z0, x1, y1, z1, *a, **k):
        """The same thing on both sides."""
        self.box(x0, y0, z0, x1, y1, z1, *a, **k)
        return self.box(-x1, y0, z0, -x0, y1, z1, *a, **k)

    def disc(self, x0, x1, y, z, r, paint, steps=((1, 0.42), (0.92, 0.66), (0.78, 0.84), (0.55, 0.96)), **k):
        """A wheel out of stairs, standing across."""
        for high, long_ in steps:
            self.box(x0, y - r * high, z - r * long_, x1, y + r * high, z + r * long_, paint, **k)
        return self


def hue(shift, base):
    return {'type': 'lockout:paint', 'base': int(base, 16), 'shift': shift}


def finish(thing, base, parts, gui, turn, shift=(0, 0, 0), ground=0.5, hand=0.5, extra=(), first=0.6, base2=None):
    """Writes all parts, and an item that is made of them."""
    shown = {
        'gui': {'rotation': list(turn), 'translation': list(shift), 'scale': [gui] * 3},
        'ground': {'rotation': [0, 0, 0], 'translation': [0, 3, 0], 'scale': [ground] * 3},
        'fixed': {'rotation': [0, 90, 0], 'translation': [0, 0, 0], 'scale': [gui] * 3},
        'thirdperson_righthand': {'rotation': [0, 0, 0], 'translation': [0, 3, 1], 'scale': [hand] * 3},
        'thirdperson_lefthand': {'rotation': [0, 0, 0], 'translation': [0, 3, 1], 'scale': [hand] * 3},
        'firstperson_righthand': {'rotation': [0, 25, 0], 'translation': [0.6, 3, 0], 'scale': [first] * 3},
        'firstperson_lefthand': {'rotation': [0, -25, 0], 'translation': [0.6, 3, 0], 'scale': [first] * 3},
    }
    tints = [hue(i * 0.13, base) for i in range(4)]
    models = []
    for part in parts:
        name = f'{thing}_{part.name}'
        save(name, name, part.list, shown)
        used = part.sheet.y + part.sheet.row
        png(ROOT + f'textures/item/stuff/{name}.png', part.sheet.px)
        print(name, len(part.list), 'boxes,', used, 'of', part.sheet.size, 'rows')
        item(name, {'type': 'minecraft:model', 'model': 'lockout:item/stuff/' + name, 'tints': tints})
        models.append({'type': 'minecraft:model', 'model': 'lockout:item/stuff/' + name, 'tints': tints,
                       'transformation': {'translation': [round(v / 16, 4) for v in part.joint], 'left_rotation': [0, 0, 0, 1], 'scale': [1, 1, 1], 'right_rotation': [0, 0, 0, 1]}})
    for other, joint in extra:
        models.append({'type': 'minecraft:model', 'model': 'lockout:item/stuff/' + f'{thing}_{other}', 'tints': tints,
                       'transformation': {'translation': [round(v / 16, 4) for v in joint], 'left_rotation': [0, 0, 0, 1], 'scale': [1, 1, 1], 'right_rotation': [0, 0, 0, 1]}})
    # The middle of the thing belongs in the middle of the slot.
    item(thing, {'type': 'minecraft:composite', 'models': models})


# ------------------------------------------------------------------ e-scooter: z is forward, the wheels stand on y = 0

FRONT, REAR, R = (0, 3.3, 13.4), (0, 3.3, -12.6), 3.3
# The axis of the handlebar leans back towards the driver.
LEAN = 12


def scooter():
    f = Part('frame', (0, 0, 0), 256, 5)
    # Deck
    f.box(-2.7, 3.0, -9.5, 2.7, 5.0, 8.6, {'side': BLACK, 'up': grip, 'down': BLACK})
    f.box(-2.2, 3.1, 8.6, 2.2, 5.0, 9.7, {'side': BLACK, 'up': grip, 'down': BLACK})
    f.box(-1.5, 3.3, 9.7, 1.5, 4.9, 10.5, BLACK)
    f.box(-2.5, 2.6, -8.5, 2.5, 3.0, 7.6, DARK)
    f.both(2.7, 3.8, -8.4, 2.78, 4.35, 7.4, CREAM)
    f.both(2.7, 3.1, 6.4, 2.95, 3.7, 7.6, AMBER)
    # Brace up to the handlebar
    f.box(-0.8, 3.9, 8.6, 0.8, 11.4, 9.9, BLACK, turn=('x', 24, (0, 4.4, 9.2)))
    f.box(-1.15, 7.6, 10.5, 1.15, 10.6, 12.9, DARK, turn=('x', -LEAN, (0, 9, 12)))
    # Arms that hold the rear wheel
    f.both(1.3, 2.5, -13.6, 2.0, 4.1, -8.5, BLACK)
    # Mudguard, in stairs, and the light behind it
    f.box(-1.9, 5.0, -10.2, 1.9, 6.4, -8.2, BLACK)
    f.box(-1.8, 6.2, -11.4, 1.8, 7.5, -9.0, BLACK)
    f.box(-1.7, 7.0, -14.6, 1.7, 8.0, -10.0, {'side': BLACK, 'up': DARK, 'down': BLACK})
    f.box(-1.6, 6.3, -16.2, 1.6, 7.6, -14.2, BLACK)
    f.box(-1.5, 4.9, -17.0, 1.5, 6.5, -15.9, BLACK, turn=('x', 14))
    f.box(-1.0, 6.4, -16.35, 1.0, 7.3, -16.2, patches(['e02a20', 'ff3b2e']), light=15)
    f.both(1.25, 5.4, -15.4, 1.8, 7.3, -9.6, BLACK)

    # Everything that turns with the handlebar. Joint: where the tube enters the fork.
    joint = (0, 8, 12.4)
    h = Part('front', joint, 256, 6)
    t = ('x', -LEAN, joint)
    h.box(-1.2, 7.4, 11.2, 1.2, 10.4, 13.6, BLACK, turn=t)
    h.box(-1.3, 10.4, 11.1, 1.3, 11.1, 13.7, CREAM, turn=t)
    for i in range(3):
        h.box(-1.25, 11.1 + i * 1.9, 11.15, 1.25, 11.1 + (i + 1) * 1.9, 13.65, PAINT, tint=i, turn=t)
    # The bend towards the driver
    h.box(-0.95, 16.6, 11.5, 0.95, 18.3, 13.3, BLACK, turn=t)
    h.box(-0.95, 17.3, 8.35, 0.95, 19.2, 10.2, BLACK, turn=('x', -30))
    h.box(-0.95, 18.5, 7.2, 0.95, 20.1, 9.3, BLACK, turn=('x', -48))
    # Head with lamp and display
    h.box(-1.7, 18.8, 6.5, 1.7, 21.3, 9.4, {'side': DARK, 'up': BLACK, 'down': BLACK})
    h.box(-0.95, 19.3, 9.4, 0.95, 20.8, 9.5, WHITE, light=15)
    h.box(-1.35, 20.0, 6.0, 1.35, 21.5, 6.6, BLACK, turn=('x', 28))
    # Bar and grips
    h.both(1.7, 19.5, 7.2, 4.2, 20.6, 8.3, BLACK)
    h.both(4.2, 19.2, 6.9, 8.0, 20.9, 8.6, {'side': grip, 'up': grip, 'down': grip})
    h.both(8.0, 19.45, 7.15, 8.5, 20.65, 8.35, AMBER)
    # Bell on the left, brake levers in front of both grips
    h.box(2.5, 20.6, 7.1, 3.8, 21.2, 8.4, LIGHT)
    h.box(2.75, 21.2, 7.35, 3.55, 21.55, 8.15, STEEL)
    h.both(3.4, 19.9, 8.9, 7.3, 20.3, 9.3, GREY)
    # Fork and mudguard in the colour of the company
    h.both(1.45, 2.7, 12.55, 2.05, 7.6, 14.0, PAINT, tint=3, turn=('x', -LEAN * 0.4, (0, 3.3, 13.4)))
    h.box(-2.05, 6.9, 11.6, 2.05, 7.7, 14.9, PAINT, tint=3)
    h.box(-1.75, 6.5, 14.6, 1.75, 7.3, 16.3, PAINT, tint=3)
    h.box(-1.65, 5.7, 16.0, 1.65, 6.7, 17.1, PAINT, tint=3)
    h.box(-1.65, 6.1, 10.0, 1.65, 7.2, 11.8, PAINT, tint=3)
    h.box(-1.6, 4.9, 9.55, 1.6, 6.3, 10.3, SHADED, tint=3)

    w = Part('wheel', (0, 0, 0), 128, 7)
    w.disc(-1.1, 1.1, 0, 0, R, RUBBER)
    w.disc(-1.17, 1.17, 0, 0, 2.05, GREY, only=('east', 'west'))
    for a in (0, 90):
        w.box(-1.22, -0.3, -1.9, 1.22, 0.3, 1.9, DARK, turn=('x', a), only=('east', 'west'))
    w.box(-1.4, -0.65, -0.65, 1.4, 0.65, 0.65, LIGHT)
    finish('scooter', '5fdc8c', [f, h, w], 0.56, (18, 232, 0), (0.6, -4.2, 0), ground=0.4, hand=0.42, first=0.24)
    # The wheel is needed twice, but not at its own joint.
    path = ROOT + 'items/scooter.json'
    d = json.load(open(path))
    wheel = d['model']['models'].pop()
    for place in (FRONT, REAR):
        w2 = json.loads(json.dumps(wheel))
        w2['transformation']['translation'] = [round(v / 16, 4) for v in place]
        d['model']['models'].append(w2)
    json.dump(d, open(path, 'w'), indent='\t')


# ------------------------------------------------------------------ extinguisher: stands on y = 0, z is the side with the label

FLAME = '''
wwwwwwwwwwwwww
wwwwwwwowwwwrw
wwwwwwoowwwrrw
wwwwwwooowrrww
wwwwowoooorrww
wwwwoooyorroww
wwowooyyrrooww
wwooooyrryooww
wwoooyrryyoоww
wwooyrryyyooww
wwoorryLyyooww
wwworrLLLyoowww
wwrryyLLyyowww
wrryyyyyyowwww
wrwwwwwwwwwwww
wwwwwwwwwwwwww
'''.replace('о', 'o')


def label(x, y, w, h, r):
    rows = FLAME.strip('\n').split('\n')
    c = rows[min(len(rows) - 1, y * len(rows) // h)][min(13, x * 14 // w)]
    return shade(rgb({'w': 'ececef', 'o': 'ee7414', 'y': 'f9b81f', 'L': 'ffe873', 'r': 'a3141a'}[c]), 1 + r.uniform(-0.03, 0.03))


def extinguisher():
    b = Part('body', (0, 0, 0), 256, 21)

    def round_(y0, y1, wide, cut, paint, tint=None):
        b.box(-wide, y0, -wide + cut, wide, y1, wide - cut, paint, tint=tint)
        b.box(-wide + cut, y0, -wide, wide - cut, y1, wide, paint, tint=tint)

    round_(0, 1.3, 3.1, 0.9, RUBBER)
    round_(1.3, 3.0, 3.4, 0.9, PAINT, 0)
    round_(3.0, 3.9, 3.48, 0.92, WHITE)
    round_(3.9, 6.6, 3.4, 0.9, PAINT, 1)
    round_(6.6, 9.4, 3.4, 0.9, PAINT, 2)
    round_(9.4, 10.3, 3.48, 0.92, WHITE)
    round_(10.3, 12.4, 3.4, 0.9, PAINT, 3)
    round_(12.4, 13.2, 2.8, 0.8, PAINT, 3)
    round_(13.2, 13.9, 2.0, 0.6, SHADED, 3)
    b.box(-1.9, 4.3, 3.4, 1.9, 9.1, 3.5, label, only=('south',), density=5)
    # Neck and valve
    b.box(-1.0, 13.9, -1.0, 1.0, 14.9, 1.0, BLACK)
    b.box(-1.15, 14.9, -1.4, 1.15, 16.9, 1.3, STEEL)
    b.box(-2.0, 15.1, -0.6, -1.15, 16.3, 0.6, LIGHT)
    # Lower handle, it does not move
    b.box(-0.75, 15.5, -5.6, 0.75, 16.5, -1.4, BLACK, turn=('x', 14, (0, 16, -1.4)))
    # Gauge: rim, and the dial that looks towards the label
    for w, h_ in ((1.75, 0.85), (1.4, 1.4), (0.85, 1.75)):
        b.box(-w, 15.4 - h_, 1.3, w, 15.4 + h_, 1.9, STEEL)

    def dial(x, y, w, h, r):
        u, v = (x + 0.5) / w * 2 - 1, 1 - (y + 0.5) / h * 2
        d, a = math.hypot(u, v), math.degrees(math.atan2(u, v))
        if d > 1:
            return None
        if 0.55 < d < 0.95 and abs(a) < 105:
            return rgb('3fae2a') if a < -30 else rgb('f2b51d') if a < 45 else rgb('e2321f')
        return shade(rgb('2a2b30'), 1 + r.uniform(-0.06, 0.06))
    b.box(-1.35, 14.05, 1.92, 1.35, 16.75, 1.95, dial, only=('south',), density=8)

    lever = Part('lever', (0, 16.9, 0.9), 64, 22)
    lever.box(-0.8, 16.9, -1.8, 0.8, 18.1, 1.2, BLACK)
    lever.box(-0.8, 17.2, -6.4, 0.8, 18.4, -1.6, BLACK, turn=('x', -9, (0, 17.5, -1.6)))

    needle = Part('needle', (0, 15.4, 2.1), 32, 23)
    needle.box(-0.13, 15.3, 2.0, 0.13, 16.5, 2.1, WHITE)
    needle.box(-0.26, 15.14, 2.0, 0.26, 15.66, 2.14, LIGHT)

    # The end of the hose. It points along its own z.
    horn = Part('horn', (0, 0, 0), 64, 24)
    horn.box(-0.6, -0.6, -1.5, 0.6, 0.6, 0.4, STEEL)
    horn.box(-0.8, -0.8, 0.4, 0.8, 0.8, 1.6, BLACK)
    horn.box(-1.05, -1.05, 1.6, 1.05, 1.05, 3.0, BLACK)
    horn.box(-1.3, -1.3, 3.0, 1.3, 1.3, 4.6, {'side': GREY, 'south': patches(['0a0a0b', '0d0d0e']), 'up': GREY, 'down': GREY})

    # Hanging down at the side, for the slot and for the floor.
    hose = Part('hose', (0, 0, 0), 128, 25)
    way = [(-2.0, 15.7), (-3.4, 15.4), (-4.7, 14.4), (-5.4, 12.8), (-5.6, 11.0), (-5.5, 9.2), (-5.0, 7.6)]
    for (x0, y0), (x1, y1) in zip(way, way[1:]):
        l, a = math.hypot(x1 - x0, y1 - y0) / 2 + 0.25, math.degrees(math.atan2(y1 - y0, x1 - x0))
        cx, cy = (x0 + x1) / 2, (y0 + y1) / 2
        hose.box(cx - l, cy - 0.62, -0.62, cx + l, cy + 0.62, 0.62, BLACK, turn=('z', a))
    for k, (y0, y1, w, c) in enumerate(((7.0, 8.2, 0.75, STEEL), (5.6, 7.0, 0.95, BLACK), (3.6, 5.6, 1.3, GREY))):
        hose.box(-4.9 - w, y0, -w, -4.9 + w, y1, w, c, turn=('z', 16, (-4.9, 7.8, 0)))
    finish('extinguisher', 'e3261d', [b, lever, needle, hose], 0.82, (14, -28, 0), (1.4, -7.2, 0), ground=0.5, hand=0.62, first=0.6)
    save('extinguisher_horn', 'extinguisher_horn', horn.list, {})
    png(ROOT + 'textures/item/stuff/extinguisher_horn.png', horn.sheet.px)
    item('extinguisher_horn', stuff.plain('extinguisher_horn'))


# ------------------------------------------------------------------ jackhammer: the tip of the chisel is at y = 0, z is the front

def jackhammer():
    b = Part('body', (0, 14, 0), 256, 31)

    def vents(x, y, w, h, r):
        u, v = x / w, y / h
        inside = 0.2 < u < 0.8 and 0.14 < v < 0.78
        if inside:
            return rgb('17171a') if int((u - 0.2) / 0.6 * 7) % 2 == 0 else None
        return PAINT(x, y, w, h, r)

    # Cap
    b.box(-1.9, 26.3, -1.7, 1.9, 27.2, 1.7, DARK)
    b.box(-2.5, 25.2, -2.2, 2.5, 26.3, 2.2, GREY)
    # Housing, wider in the middle
    b.box(-3.2, 23.9, -2.8, 3.2, 25.2, 2.8, PAINT, tint=0)
    b.box(-3.0, 19.4, -2.6, 3.0, 23.9, 2.6, PAINT, tint=1)
    b.both(3.0, 20.6, -2.0, 3.9, 23.6, 2.0, PAINT, tint=1)
    for s in (1, -1):
        z0, z1 = sorted((s * 2.6, s * 3.2))
        b.box(-2.1, 19.0, z0, 2.1, 24.4, z1, PAINT, tint=1)
        z0, z1 = sorted((s * 3.2, s * 3.24))
        b.box(-1.5, 20.0, z0, 1.5, 23.4, z1, patches(['141416', '19191b']))
        for k in (-0.95, 0, 0.95):
            z0, z1 = sorted((s * 3.2, s * 3.42))
            b.box(k - 0.22, 20.0, z0, k + 0.22, 23.4, z1, PAINT, tint=1)
    b.box(-2.7, 17.2, -2.3, 2.7, 19.4, 2.3, PAINT, tint=2)
    b.box(-1.7, 16.2, -2.75, 1.7, 19.2, 2.75, PAINT, tint=2)
    for x in (-2.75, 2.05):
        for z in (-2.5, 1.8):
            b.box(x, 24.1, z - 0.4 if z < 0 else z + 0.4, x + 0.7, 24.8, z + 0.3 if z < 0 else z + 1.1, DARK)
            b.box(x + 0.1, 16.3, z, x + 0.7, 17.0, z + 0.7, DARK)
    # Clamps and grips
    b.both(3.7, 20.0, -1.35, 5.0, 23.0, 1.35, GREY)
    b.both(5.0, 20.7, -0.8, 9.6, 22.3, 0.8, {'side': ribs, 'up': ribs, 'down': ribs, 'east': RUBBER, 'west': RUBBER})
    b.both(9.6, 20.95, -0.55, 9.9, 22.05, 0.55, RUBBER)
    # Neck
    b.box(-2.5, 15.2, -2.1, 2.5, 16.4, 2.1, DARK)
    b.box(-1.95, 11.6, -1.75, 1.95, 15.2, 1.75, GREY)
    b.box(-2.15, 10.6, -1.95, 2.15, 11.6, 1.95, PAINT, tint=3)
    b.box(-1.7, 9.0, -1.5, 1.7, 10.6, 1.5, GREY)
    b.box(-1.25, 8.0, -1.15, 1.25, 9.0, 1.15, DARK)

    c = Part('chisel', (0, 8, 0), 64, 32)
    c.box(-0.95, 2.6, -0.65, 0.95, 9.4, 0.65, STEEL)
    c.box(-0.65, 2.6, -0.95, 0.65, 9.4, 0.95, LIGHT)
    c.box(-0.7, 1.4, -0.7, 0.7, 2.6, 0.7, STEEL)
    c.box(-0.42, 0.6, -0.42, 0.42, 1.4, 0.42, LIGHT)
    c.box(-0.18, 0.0, -0.18, 0.18, 0.6, 0.18, WHITE)
    finish('jackhammer', 'f79a1e', [b, c], 0.56, (18, -32, -28), (-2.6, -6.6, 0), ground=0.42, hand=0.5, first=0.5)


if __name__ == '__main__':
    scooter()
    extinguisher()
    jackhammer()
