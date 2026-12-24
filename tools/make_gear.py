"""The shrink ray and the bubble gum: small models out of boxes, each with its own texture."""
import math
import importlib.util, json, os

HERE = os.path.dirname(os.path.abspath(__file__))
spec = importlib.util.spec_from_file_location('stuff', HERE + '/make_stuff.py')
stuff = importlib.util.module_from_spec(spec)
spec.loader.exec_module(stuff)
box, patches, rgb, shade, Sheet, png, save, item, plain, ROOT = (getattr(stuff, n) for n in 'box patches rgb shade Sheet png save item plain ROOT'.split())


def plate(base, light, dark):
    """Sheet metal: bright upper edge, dark lower edge, a rivet in the corners."""
    b, l, d = rgb(base), rgb(light), rgb(dark)
    def paint(x, y, w, h, r):
        if y == 0: return l
        if y == h - 1: return d
        if w > 5 and h > 4 and x in (1, w - 2) and y in (1, h - 2): return d
        return shade(b, 1 + r.uniform(-0.03, 0.03) + 0.06 * (1 - y / h))
    return paint


def stripes(a, b, step=2):
    a, b = rgb(a), rgb(b)
    return lambda x, y, w, h, r: a if (x // step) % 2 == 0 else b


def ray():
    s = Sheet(5, 128)
    white, red, steel, dark = plate('e9edf2', 'ffffff', 'aeb6c2'), plate('e2433f', 'ff7d6e', '9d2227'), plate('9aa5b3', 'd3dbe4', '5e6875'), plate('3a4049', '59616d', '23272d')
    glass = lambda c: (lambda x, y, w, h, r: rgb('ffffff') if x == 1 and y < h - 1 else shade(rgb(c), 1.15 - 0.3 * y / max(1, h)))
    parts = [
        # body with a round back
        box(s, (5.5, 6, 5), (10.5, 11.5, 13), white, 2),
        box(s, (6.25, 6.75, 13), (9.75, 10.75, 14.5), red, 2),
        box(s, (7, 7.5, 14.5), (9, 10, 15.25), steel, 2),
        box(s, (6.75, 11.5, 6), (9.25, 12.25, 12.5), red, 2),
        # fin on the top like on an old rocket
        box(s, (7.6, 12.25, 9), (8.4, 14, 13), red, 2),
        box(s, (7.6, 14, 11), (8.4, 15, 13.5), red, 2),
        # barrel
        box(s, (6.75, 7.5, 1), (9.25, 10, 5), steel, 2),
        # grip and trigger
        box(s, (6.75, 0.5, 9.75), (9.25, 6.2, 12.5), {'side': dark, 'end': dark}, 2, turn={'origin': [8, 6, 11], 'axis': 'x', 'angle': 22.5}),
        box(s, (7.5, 3.8, 7.6), (8.5, 6, 8.4), steel, 2),
        box(s, (7.4, 3.4, 7.4), (8.6, 3.9, 10), dark, 2),
        # muzzle
        box(s, (6, 6.75, 0), (10, 10.75, 0.9), red, 2),
        box(s, (7.25, 8, -0.2), (8.75, 9.5, 0), glass('fff3b0'), 2, light=15),
        # small dial on both sides
        box(s, (5.1, 7.6, 10), (10.9, 9.8, 12.2), {'side': lambda x, y, w, h, r: rgb('2b2f36') if x in (0, w - 1) or y in (0, h - 1) else (rgb('ff5b3a') if x == y else rgb('f7f3df')), 'end': dark}, 2),
    ]
    # Rings around the barrel: blue makes small, orange makes big.
    for i, c in enumerate(('46dcff', '46dcff', 'ff9d2e', 'ff9d2e')):
        z = 1.35 + i * 0.95
        parts.append(box(s, (6.1, 6.85, z), (9.9, 10.65, z + 0.5), glass(c), 2, light=14))
    # Glass tanks on the sides.
    parts.append(box(s, (10.5, 7, 5.6), (11.6, 9.4, 9.4), glass('46dcff'), 2, light=12))
    parts.append(box(s, (4.4, 7, 5.6), (5.5, 9.4, 9.4), glass('ff9d2e'), 2, light=12))
    shown = json.load(open(ROOT + 'models/item/portal_gun.json'))['display']
    png(ROOT + 'textures/item/stuff/shrink_ray.png', s.px)
    save('shrink_ray', 'shrink_ray', parts, shown)
    item('shrink_ray', plain('shrink_ray'))


def gum():
    s = Sheet(9)
    paper = lambda x, y, w, h, r: rgb('ffffff') if (y in (0, h - 1)) else rgb('ff5fae') if (x + y) % 5 < 3 else rgb('ff8fc8')
    foil = patches(['dfe5ea', 'f4f7fa', 'c5cdd5'])
    pink = patches(['ff9ccf', 'ffa8d6', 'ff8ec6'])
    label = lambda x, y, w, h, r: rgb('fff36b') if 2 <= y <= h - 3 and 2 <= x <= w - 3 and (x * 7 + y * 3) % 4 else rgb('ff4aa2')
    parts = [
        box(s, (4, 4, 6.75), (12, 12, 9.25), {'side': paper, 'north': label, 'south': label, 'end': paper}, 2),
        box(s, (3.4, 5, 7), (4, 11, 9), foil, 2),
        # Two strips look out of the pack.
        box(s, (5, 12, 7.1), (7.4, 15, 7.9), pink, 2),
        box(s, (8.2, 12, 8), (10.6, 14, 8.8), pink, 2),
        box(s, (12, 5, 7), (12.6, 11, 9), foil, 2),
    ]
    png(ROOT + 'textures/item/stuff/bubblegum.png', s.px)
    save('bubblegum', 'bubblegum', parts, stuff.display(0.95, 0.42, 0.45, first_rot=(0, 160, 0)))
    item('bubblegum', plain('bubblegum'))


ray()
gum()


def splats():
    """Gum on the camera: round blobs with a rim, light on the upper left and drops that run down."""
    import random
    for n in range(4):
        r = random.Random(40 + n)
        size = 48
        blobs = [(24, 18, 11 + r.random() * 3)]
        for _ in range(7):
            a, far = r.random() * 6.283, 8 + r.random() * 8
            blobs.append((24 + math.cos(a) * far, 18 + math.sin(a) * far * 0.75, 3 + r.random() * 5))
        drops = [(24 + (i - 1.5) * 7 + r.random() * 3, 18, 1.4 + r.random() * 1.3, 30 + r.random() * 15) for i in range(4)]

        def inside(x, y):
            if any((x - bx) ** 2 + (y - by) ** 2 < br * br for bx, by, br in blobs):
                return True
            return any(abs(x - dx) < w and y0 < y < y1 or (x - dx) ** 2 + (y - y1) ** 2 < (w + 0.9) ** 2 for dx, y0, w, y1 in drops)

        px = []
        for y in range(size):
            row = []
            for x in range(size):
                if not inside(x, y):
                    row.append((0, 0, 0, 0))
                    continue
                rim = not all(inside(x + dx, y + dy) for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)))
                light = not all(inside(x + dx, y + dy) for dx, dy in ((-3, -3), (-2, -3), (-3, -2))) and not rim
                low = not all(inside(x + dx, y + dy) for dx, dy in ((2, 3), (3, 2)))
                c = (226, 74, 150) if rim else (255, 214, 236) if light else (240, 104, 172) if low else (255, 138, 200) if (x * 5 + y * 3) % 11 else (255, 150, 206)
                row.append(c + (238 if not rim else 250,))
            px.append(row)
        png(ROOT + 'textures/event/gum_%d.png' % n, px)


splats()
