"""The bow with a minigun in front of it ("Full Auto") and the double-barrelled shotgun ("Shotgun").

    python3 tools/make_guns.py

z is where they shoot, y is up, 16 units to a block. Parts that move on their own have a joint: the bundle of barrels
turns around z, the barrels of the shotgun break open around x.
"""
import importlib.util
import math
import os

HERE = os.path.dirname(os.path.abspath(__file__))
spec = importlib.util.spec_from_file_location('hardware', HERE + '/make_hardware.py')
hw = importlib.util.module_from_spec(spec)
spec.loader.exec_module(hw)
patches, rgb, shade, Part, finish, png, save, item, ROOT, stuff = (getattr(hw, n) for n in 'patches rgb shade Part finish png save item ROOT stuff'.split())

IRON = patches(['4a4d55', '51545d', '454850', '585b64'])
DARK = patches(['26272c', '2b2c32', '222328', '303138'])
BLACK = patches(['141417', '18181b', '1b1b1f'])
STEEL = patches(['8d9099', '989ba4', '83868f', 'a5a8b0'])
BRIGHT = patches(['b9bcc4', 'c6c9d0', 'aeb1b9'])
BRASS = patches(['c9962f', 'd8a63c', 'b98526', 'e6ba55'])
RED = patches(['b3221c', 'c42a22', 'a11c17', 'cf372d'])
STRING = patches(['e9e4d8', 'f6f2e8', 'dcd6c8'])
GLOW = patches(['ff8a2a', 'ffa53d', 'ff7118'])


def wood(*colors):
    """Grain that runs along the longer side."""
    cs = [rgb(c) for c in colors]

    def paint(x, y, w, h, r):
        k = y if w >= h else x
        return shade(cs[(k * 7 + (x if w >= h else y) // 5) % len(cs)], 1 + r.uniform(-0.05, 0.05))
    return paint


OAK = wood('7a4f24', '8a5a2b', '6d4520', '94642f')
WALNUT = wood('5a2f17', '6b3a1d', '4e2813', '78451f')


def muzzle(rim):
    """A tube seen from the front."""
    def paint(x, y, w, h, r):
        u, v = (x + 0.5) / w * 2 - 1, (y + 0.5) / h * 2 - 1
        return rgb('08080a') if math.hypot(u, v) < 0.66 else rim(x, y, w, h, r)
    return paint


def flash():
    """The fire in front of a barrel: three crossed pictures of a star, bright whatever the light. The joint is the muzzle."""
    p = Part('flash', (0, 0, 0), 128, 71)

    def star(x, y, w, h, r):
        u, v = (x + 0.5) / w * 2 - 1, (y + 0.5) / h * 2 - 1
        d, a = math.hypot(u, v), math.atan2(v, u)
        d /= 0.55 + 0.42 * abs(math.cos(a * 2.5 + 0.6)) ** 1.5
        return None if d > 1 else rgb('fffbe0' if d < 0.4 else 'ffd95a' if d < 0.66 else 'ff9a26' if d < 0.86 else 'f2601a')

    def tongue(x, y, w, h, r):
        # Long side along z, thick at the muzzle. Both sides of the plane are painted mirrored, so it is symmetric enough.
        u, v = (x + 0.5) / w * 2 - 1, abs((y + 0.5) / h * 2 - 1)
        d = v / max(0.05, 0.92 * (1 - abs(u) ** 1.7))
        return None if d > 1 else rgb('fffbe0' if d < 0.4 else 'ffd95a' if d < 0.7 else 'ff9a26')
    p.box(-6.5, -6.5, 1.6, 6.5, 6.5, 1.62, star, only=('north', 'south'), light=15)
    p.box(-0.01, -2.6, 0, 0.01, 2.6, 13, tongue, only=('east', 'west'), light=15)
    p.box(-2.6, -0.01, 0, 2.6, 0.01, 13, lambda x, y, w, h, r: tongue(y, x, h, w, r), only=('up', 'down'), light=15)
    write('gun_flash', p)


def write(name, part):
    save(name, name, part.list, {})
    png(ROOT + f'textures/item/stuff/{name}.png', part.sheet.px)
    item(name, stuff.plain(name))


# ------------------------------------------------------------------ the bow: the hand is at the origin, the arrow goes along z

BARRELS = (0, 3.2, 4.2)


def gatling():
    b = Part('body', (0, 0, 0), 256, 61)
    # Limbs, bent back towards the archer, in pieces that get thinner. The ends curl forwards again.
    way = [(1.6, 2.2), (4.6, 2.9), (7.6, 2.5), (10.2, 0.9), (12.2, -1.5), (13.4, -4.0), (14.6, -4.6)]
    for s in (1, -1):
        for i, ((y0, z0), (y1, z1)) in enumerate(zip(way, way[1:])):
            long_, angle = math.hypot(y1 - y0, z1 - z0) / 2 + 0.3, math.degrees(math.atan2(z1 - z0, y1 - y0))
            cy, cz, t, w = s * (y0 + y1) / 2, (z0 + z1) / 2, 1.15 - i * 0.12, 1.2 - i * 0.11
            b.box(-w, cy - long_, cz - t, w, cy + long_, cz + t, STEEL if i == 5 else BRASS if i == 3 else OAK, turn=('x', s * angle, (0, cy, cz)))
        # Iron plates where the limbs leave the machine
        b.box(-1.5, min(s * 2.0, s * 4.6), 1.3, 1.5, max(s * 2.0, s * 4.6), 4.1, IRON, turn=('x', s * 12, (0, s * 3.2, 2.7)))
    b.box(-0.18, -13.6, -4.35, 0.18, 13.6, -4.0, STRING)
    # Handle, wrapped in leather
    b.box(-1.1, -3.4, -1.4, 1.1, 1.0, 1.2, {'side': hw.ribs, 'up': DARK, 'down': DARK})
    b.box(-1.3, -4.2, -1.6, 1.3, -3.4, 1.4, BRASS)
    # The machine: motor behind, bearing in front
    c = BARRELS[1]
    b.box(-2.4, c - 2.0, -5.6, 2.4, c + 2.0, 2.4, IRON)
    b.box(-2.0, c - 2.4, -5.2, 2.0, c + 2.4, 2.0, IRON)
    b.box(-1.8, c - 1.8, -7.0, 1.8, c + 1.8, -5.6, DARK)
    b.box(-0.8, c - 0.8, -7.5, 0.8, c + 0.8, -7.0, BRASS)
    for z in (-4.4, -2.6, -0.8):
        b.box(-2.55, c - 1.4, z, 2.55, c + 1.4, z + 0.8, BLACK, only=('east', 'west', 'up', 'down', 'north', 'south'))
    b.box(-3.0, c - 1.9, 2.0, 3.0, c + 1.9, 4.2, BRASS)
    b.box(-1.9, c - 3.0, 2.0, 1.9, c + 3.0, 4.2, BRASS)
    b.box(-2.6, c - 2.6, 2.2, 2.6, c + 2.6, 4.0, STEEL)
    # Quiver as a magazine on the left, arrows look out at the back
    b.box(2.4, c - 3.6, -3.8, 5.8, c + 1.6, 0.6, {'side': OAK, 'up': DARK, 'down': OAK})
    b.box(2.3, c - 2.9, -3.95, 5.95, c - 2.2, 0.75, BRASS)
    b.box(2.3, c + 0.4, -3.95, 5.95, c + 1.1, 0.75, BRASS)
    for x, z in ((3.0, -3.0), (4.6, -2.6), (3.5, -1.2), (4.9, -0.6)):
        b.box(x - 0.18, c + 1.6, z - 0.18, x + 0.18, c + 4.0, z + 0.18, OAK)
        b.box(x - 0.6, c + 2.9, z - 0.06, x + 0.6, c + 4.4, z + 0.06, RED if x < 4 else STRING)
        b.box(x - 0.06, c + 2.9, z - 0.6, x + 0.06, c + 4.4, z + 0.6, RED if x < 4 else STRING)
    # Handle on top, to carry something this heavy
    b.box(-0.5, c + 2.4, -4.0, 0.5, c + 4.4, -3.0, DARK)
    b.box(-0.5, c + 2.4, 0.4, 0.5, c + 4.4, 1.4, DARK)
    b.box(-0.6, c + 4.2, -4.2, 0.6, c + 5.2, 1.6, WALNUT)

    m = Part('barrels', BARRELS, 256, 62)
    x, y, z = BARRELS
    m.box(x - 0.6, y - 0.6, z, x + 0.6, y + 0.6, z + 13.4, DARK)
    for i in range(6):
        a = math.radians(i * 60)
        cx, cy = x + math.cos(a) * 1.75, y + math.sin(a) * 1.75
        m.box(cx - 0.55, cy - 0.55, z, cx + 0.55, cy + 0.55, z + 15.2, {'side': STEEL if i % 2 else BRIGHT, 'south': muzzle(STEEL), 'north': DARK, 'up': BRIGHT, 'down': IRON})
        # The tips get hot.
        m.box(cx - 0.62, cy - 0.62, z + 13.9, cx + 0.62, cy + 0.62, z + 14.9, GLOW if i % 2 else BRASS)
    for at, wide in ((4.6, 0.8), (11.6, 1.0)):
        for w, h in ((2.75, 1.5), (2.3, 2.3), (1.5, 2.75)):
            m.box(x - w, y - h, z + at, x + w, y + h, z + at + wide, IRON)
    finish('gatling_bow', 'ffffff', [b, m], 0.5, (12, -118, 0), (0.6, -0.4, 0), ground=0.5, hand=0.5, first=0.5)


# ------------------------------------------------------------------ the shotgun: the right hand is at the origin

HINGE = (0, 1.6, 5.6)


def shotgun():
    b = Part('body', (0, 0, 0), 256, 63)
    # Butt, deeper towards the shoulder
    for z0, z1, top, low in ((-14.6, -11.4, 1.2, -4.8), (-11.4, -8.4, 1.5, -3.9), (-8.4, -5.6, 1.8, -3.0), (-5.6, -3.2, 2.0, -2.0)):
        b.box(-1.15, low, z0, 1.15, top, z1, WALNUT)
        b.box(-0.8, low - 0.25, z0 + 0.1, 0.8, top + 0.25, z1 - 0.1, WALNUT)
    b.box(-1.25, -5.1, -15.3, 1.25, 1.4, -14.6, {'side': BLACK, 'north': hw.ribs, 'up': BLACK, 'down': BLACK})
    b.both(1.15, -2.0, -11.0, 1.25, -0.2, -9.0, BRASS)
    # Grip behind the trigger
    b.box(-1.05, -2.2, -4.0, 1.05, 1.0, -0.6, WALNUT, turn=('x', 18, (0, 0, -2)))
    # Receiver with engraved plates
    b.box(-1.6, -0.4, -3.2, 1.6, 3.0, 4.8, STEEL)
    b.box(-1.3, -0.7, -2.8, 1.3, 3.3, 3.9, IRON)

    def engraved(x, y, w, h, r):
        u, v = x / w * 4 % 1 - 0.5, y / h * 2 - 1
        return rgb('6d7079') if abs(v - math.sin(x / w * 13) * 0.5) < 0.22 or abs(v) > 0.86 else BRIGHT(x, y, w, h, r)
    b.both(1.6, 0.2, -2.4, 1.7, 2.6, 3.6, engraved, density=4)
    b.both(1.7, 1.0, 4.0, 1.95, 2.2, 5.2, BRASS)
    b.box(-1.5, -0.6, 4.8, 1.5, 0.5, 6.2, STEEL)
    # Trigger and guard
    b.box(-0.3, -2.0, 0.6, 0.3, -0.6, 1.1, BRASS, turn=('x', -14))
    b.box(-0.4, -2.9, -0.8, 0.4, -2.5, 2.6, DARK)
    b.box(-0.4, -2.7, 2.3, 0.4, -0.5, 2.7, DARK)
    # Two hammers and the lever between them
    b.both(0.6, 3.0, -2.5, 1.15, 4.0, -1.9, DARK, turn=('x', -24, (0, 3.0, -2.2)))
    b.both(0.55, 3.7, -3.2, 1.2, 4.1, -2.4, STEEL)
    b.box(-0.3, 3.1, -4.0, 0.3, 3.5, -1.2, BRASS)

    m = Part('barrels', HINGE, 256, 64)
    x, y, z = HINGE
    for s in (-1, 1):
        cx = s * 1.02
        side = {'side': IRON, 'south': muzzle(STEEL), 'north': muzzle(BRASS), 'up': STEEL, 'down': DARK}
        m.box(cx - 1.0, 0.95, z - 0.8, cx + 1.0, 2.55, z + 15.6, side, only=('north', 'south', 'east', 'west', 'up', 'down'))
        m.box(cx - 0.75, 0.7, z - 0.7, cx + 0.75, 2.8, z + 15.5, IRON)
        m.box(cx - 1.08, 0.7, z + 14.4, cx + 1.08, 2.8, z + 15.7, {'side': STEEL, 'south': muzzle(BRIGHT), 'north': STEEL, 'up': BRIGHT, 'down': STEEL}, density=4)
    # Rib with a bead to aim over
    m.box(-0.35, 2.7, z - 0.6, 0.35, 3.1, z + 15.2, DARK)
    m.box(-0.3, 3.0, z + 14.4, 0.3, 3.6, z + 15.0, BRASS)
    # Fore-end
    m.box(-1.9, -0.5, z + 0.8, 1.9, 1.3, z + 8.6, WALNUT)
    m.box(-1.5, -0.9, z + 1.0, 1.5, 0.9, z + 8.2, WALNUT)
    m.box(-1.95, -0.55, z + 8.6, 1.95, 1.35, z + 9.1, BRASS)

    # Lies along z like in the barrel, brass at the back.
    p = Part('shell', (0, 0, 0), 64, 65)
    for w, h in ((0.72, 0.5), (0.5, 0.72)):
        p.box(-w, -h, -1.9, w, h, -0.9, BRASS)
        p.box(-w, -h, -0.9, w, h, 1.9, RED)
    p.box(-0.85, -0.85, -2.1, 0.85, 0.85, -1.85, BRASS)
    finish('shotgun', 'ffffff', [b, m], 0.62, (14, -118, 28), (0.4, -0.2, 0), ground=0.5, hand=0.5, first=0.5)
    write('shotgun_shell', p)


if __name__ == '__main__':
    gatling()
    shotgun()
    flash()
