"""The mixing desk of the mixer event: a dark case with grey corners and five empty tracks, the knob that slides in them and the
yellow frame around the chosen one. Icons, names and numbers are put on by the game, see MixerView, which knows the same places."""
import importlib.util, json, math, os

HERE = os.path.dirname(os.path.abspath(__file__))
spec = importlib.util.spec_from_file_location('stuff', HERE + '/make_stuff.py')
stuff = importlib.util.module_from_spec(spec)
spec.loader.exec_module(stuff)
box, rgb, shade, Sheet, png, save, ROOT = (getattr(stuff, n) for n in 'box rgb shade Sheet png save ROOT'.split())

# Outer edges of the case, how much of each corner is missing, and the height of the panel above the back.
X0, X1, Y0, Y1, CUT = 0, 16, 2.2, 13.8, 1.7
BACK, PANEL, RIM = 6.2, 8.9, 9.5
# The columns, and in each of them: middle of the track beside the middle of the column, its lower and upper end.
FIRST, STEP, COLUMNS = 2.32, 2.84, 5
TRACK, LOW, HIGH = 0.5, 4.95, 10.55
ICON, NUMBER = 12.0, 3.95

DOT = 8
YELLOW = rgb('ffd21a')


def noise(color, r, amount=0.06):
    return shade(rgb(color), 1 + r.uniform(-amount, amount))


def panel():
    """The whole front, as a painter."""
    spots = {}

    def paint(i, j, w, h, r):
        x, y = X0 + (i + 0.5) / DOT, Y1 - (j + 0.5) / DOT
        if min(x - X0, X1 - x) + min(y - Y0, Y1 - y) < CUT:
            return None
        # Big soft pixels, like on every block.
        c = spots.setdefault((i // 5, j // 5), noise('2b2a33', r, 0.09))
        k = min(COLUMNS - 1, max(0, int((x - FIRST + STEP / 2) / STEP)))
        mid = FIRST + k * STEP
        a, b = abs(x - mid), abs(y - ICON)
        if max(a, b) < 1.18 and a + b < 2.05:
            c = shade(c, 0.72)
        if abs(x - mid) < 1.2 and abs(y - NUMBER) < 0.55:
            c = shade(c, 0.72)
        a = abs(x - mid - TRACK)
        if a < 0.56 and LOW - 0.25 < y < HIGH + 0.25:
            c = noise('565560', r)
            if a < 0.38 and LOW - 0.07 < y < HIGH + 0.07:
                c = noise('121116', r)
                part = (y - LOW) / (HIGH - LOW) * 8
                if abs(part - round(part)) < 0.1 and a < 0.2:
                    c = rgb('3b3a45')
        return c
    return paint


def grey(x, y, w, h, r):
    edge = 1.12 if y == 0 else 0.86 if y == h - 1 else 1
    return shade(noise('85848d', r, 0.07), edge)


def dark(x, y, w, h, r):
    return noise('33323b', r, 0.1)


def lamp(x, y, w, h, r):
    return rgb('ffe769') if y == 0 else YELLOW if y < h - 1 else rgb('d79a00')


def case(shown):
    s = Sheet(21, 256)
    parts = [box(s, (X0, Y0, PANEL), (X1, Y1, PANEL), panel(), DOT, only=('south',))]
    back = lambda i, j, w, h, r: None if min(i, w - 1 - i) + min(j, h - 1 - j) < CUT * 3 else noise('28272f', r, 0.1)
    parts.append(box(s, (X0 + 0.1, Y0 + 0.1, BACK), (X1 - 0.1, Y1 - 0.1, BACK), back, 3, only=('north',)))
    # Four bars with a dark side, and a grey edge on top of each.
    bars = [((X0 + CUT, Y0), (X1 - CUT, Y0 + 0.8)), ((X0 + CUT, Y1 - 0.8), (X1 - CUT, Y1)), ((X0, Y0 + CUT), (X0 + 0.8, Y1 - CUT)), ((X1 - 0.8, Y0 + CUT), (X1, Y1 - CUT))]
    for (x0, y0), (x1, y1) in bars:
        parts.append(box(s, (x0, y0, BACK), (x1, y1, PANEL - 0.5), dark, 3))
        parts.append(box(s, (x0, y0, PANEL - 0.5), (x1, y1, RIM), grey, 3))
    # The corners are thicker than the rest, as if they had to survive a fall.
    long = CUT * math.sqrt(2) + 0.35
    for x, y, turn in ((X0, Y0, 45), (X1, Y1, 45), (X0, Y1, -45), (X1, Y0, -45)):
        # A flat bar across the corner. Its outer side lies on the cut.
        cx, cy = x + (CUT / 2 + 0.29) * (1 if x == X0 else -1), y + (CUT / 2 + 0.29) * (1 if y == Y0 else -1)
        parts.append(box(s, (cx - 0.6, cy - long / 2, BACK - 0.25), (cx + 0.6, cy + long / 2, RIM + 0.3), grey, 3, turn={'origin': [cx, cy, 8], 'axis': 'z', 'angle': turn}))
        # And a piece along each side that holds it.
        out, deep, end = 0.14, 1.15, CUT + 1.5
        for flat in (True, False):
            u = (x + (CUT - 0.25) * (1 if x == X0 else -1), x + end * (1 if x == X0 else -1)) if flat else (x - out * (1 if x == X0 else -1), x + deep * (1 if x == X0 else -1))
            v = (y - out * (1 if y == Y0 else -1), y + deep * (1 if y == Y0 else -1)) if flat else (y + (CUT - 0.25) * (1 if y == Y0 else -1), y + end * (1 if y == Y0 else -1))
            parts.append(box(s, (min(u), min(v), BACK - 0.2), (max(u), max(v), RIM + 0.25), grey, 3))
    # Lamps in the sides.
    for x0, x1 in ((5.6, 10.4), (2.6, 3.8), (12.2, 13.4)):
        parts.append(box(s, (x0, Y0 - 0.12, 7.0), (x1, Y0 + 0.2, 7.9), lamp, 3, light=12))
    parts.append(box(s, (4.9, Y0 - 0.25, 6.5), (11.1, Y0 + 0.1, 7.0), grey, 3))
    for x0, x1 in ((X0 - 0.12, X0 + 0.2), (X1 - 0.2, X1 + 0.12)):
        parts.append(box(s, (x0, 6.4, 7.0), (x1, 9.6, 7.9), lamp, 3, light=12))
    png(ROOT + 'textures/item/stuff/mixer.png', s.px)
    save('mixer', 'mixer', parts, shown)


def moving():
    """Both are drawn around the middle of the model and moved to where they belong."""
    s = Sheet(22, 64)
    top = lambda x, y, w, h, r: rgb('ffe14d') if y == h // 2 - 1 else YELLOW if y == h // 2 else shade(noise('9a99a2', r), 1.12 if y < h // 2 else 0.88)
    side = lambda x, y, w, h, r: shade(noise('7d7c86', r), 1.1 if y == 0 else 0.9)
    save('mixer_knob', 'mixer_moving', [
        box(s, (8 - 0.72, 8 - 0.52, 8), (8 + 0.72, 8 + 0.52, 8.5), {'side': side, 'south': side}, 6, only=('north', 'south', 'east', 'west', 'up', 'down')),
        box(s, (8 - 0.6, 8 - 0.42, 8.5), (8 + 0.6, 8 + 0.42, 8.95), {'side': side, 'south': top}, 6, only=('south', 'east', 'west', 'up', 'down')),
        box(s, (8 - 0.61, 8 - 0.09, 8.5), (8 + 0.61, 8 + 0.09, 8.96), lambda x, y, w, h, r: YELLOW, 6, only=('south', 'east', 'west'), light=10)], {})
    gold = lambda x, y, w, h, r: YELLOW
    a, b, c, t = 1.36, 5.05, 0.4, 0.13
    bars = [box(s, (8 - a + c, 8 + v * b - t / 2, 8), (8 + a - c, 8 + v * b + t / 2, 8.12), gold, 2, light=15) for v in (-1, 1)]
    bars += [box(s, (8 + v * a - t / 2, 8 - b + c, 8), (8 + v * a + t / 2, 8 + b - c, 8.12), gold, 2, light=15) for v in (-1, 1)]
    long = c * math.sqrt(2) + 0.06
    for v in (-1, 1):
        for u in (-1, 1):
            x, y = 8 + v * (a - c / 2), 8 + u * (b - c / 2)
            bars.append(box(s, (x - t / 2, y - long / 2, 8), (x + t / 2, y + long / 2, 8.11), gold, 2, light=15, turn={'origin': [x, y, 8], 'axis': 'z', 'angle': 45 * u * v}))
    save('mixer_frame', 'mixer_moving', bars, {})
    png(ROOT + 'textures/item/stuff/mixer_moving.png', s.px)
    for name in ('mixer_knob', 'mixer_frame'):
        json.dump({'model': {'type': 'minecraft:model', 'model': 'lockout:item/stuff/' + name}}, open(ROOT + f'items/{name}.json', 'w'), indent='\t')


hand = {'rotation': [-62, 0, 0], 'translation': [0, 3.2, -3.4], 'scale': [0.62] * 3}
case({
    'gui': {'rotation': [14, -16, -4], 'translation': [0, 0, 0], 'scale': [0.96] * 3},
    'ground': {'rotation': [0, 0, 0], 'translation': [0, 2.5, 0], 'scale': [0.5] * 3},
    'fixed': {'rotation': [0, 180, 0], 'translation': [0, 0, 0], 'scale': [1] * 3},
    'thirdperson_righthand': hand,
    'thirdperson_lefthand': hand,
})
moving()
json.dump({'model': {'type': 'minecraft:composite', 'models': [
    {'type': 'minecraft:model', 'model': 'lockout:item/stuff/mixer'},
    {'type': 'minecraft:special', 'base': 'lockout:item/stuff/mixer', 'model': {'type': 'lockout:mixer'}}]}}, open(ROOT + 'items/mixer.json', 'w'), indent='\t')
