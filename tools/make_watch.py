"""The pocket watch of the tempo event: brass case, enamel dial, two hands that the game turns, and the strap for the wrist."""
import importlib.util, json, math, os

HERE = os.path.dirname(os.path.abspath(__file__))
spec = importlib.util.spec_from_file_location('stuff', HERE + '/make_stuff.py')
stuff = importlib.util.module_from_spec(spec)
spec.loader.exec_module(stuff)
box, patches, rgb, shade, Sheet, png, save, ROOT = (getattr(stuff, n) for n in 'box patches rgb shade Sheet png save ROOT'.split())

# Middle of the dial in the model, radius of the case, and how far the hand of the speed swings to each side.
CX, CY, R, SWING = 8, 7, 5.6, 135
SUB = (CX, CY - 2.5)
SIDES = 8
SPEEDS, SECONDS = 180, 60

FONT = {'0': ('111', '101', '101', '101', '111'), '1': ('010', '110', '010', '010', '111'), '2': ('111', '001', '111', '100', '111')}


def mix(a, b, t):
    t = max(0, min(1, t))
    return tuple(round(a[i] + (b[i] - a[i]) * t) for i in range(3))


def brass(x, y, w, h, r):
    return shade(mix(rgb('e2b04a'), rgb('9a6a22'), y / max(1, h - 1)), 1 + r.uniform(-0.05, 0.05))


def dial(n=112):
    """The whole front as one picture, seen from the south. Returns rows of pixels, outside of the circle is nothing."""
    ink, cream = rgb('2b2622'), rgb('f7efda')
    unit = n / (2 * R)
    px = [[None] * n for _ in range(n)]
    for j in range(n):
        for i in range(n):
            x, y = (i + 0.5) / unit - R, R - (j + 0.5) / unit
            d = math.hypot(x, y)
            if d > R:
                continue
            light = (y - x) / (2 * R)
            if d > R - 0.75:
                # Polished ring with a groove in it.
                c = mix(rgb('b27f2c'), rgb('ffe49a'), 0.5 + light * 0.9)
                if abs(d - (R - 0.68)) < 0.09:
                    c = rgb('6b4716')
                px[j][i] = c
                continue
            c = shade(cream, 1.0 + 0.05 * light - 0.07 * max(0, d - 3.6))
            a = math.degrees(math.atan2(x, y))
            if abs(a) <= SWING + 1 and 4.0 < d < 4.55:
                # Slow is blue, fast is red, the middle belongs to the usual speed.
                t = a / SWING
                c = mix(rgb('e9dcb8'), rgb('2f8fe0') if t < 0 else rgb('e8432e'), abs(t) ** 0.7)
            for k in range(21):
                mark = -SWING + k * SWING / 10
                off = abs(math.radians(a - mark)) * d
                big = k % 5 == 0
                if off < (0.11 if big else 0.055) and (3.65 if big else 4.05) < d < 4.6:
                    c = ink
            s = math.hypot(x - SUB[0] + CX, y - SUB[1] + CY)
            if s < 1.35:
                c = shade(rgb('e6d9b6'), 1 + 0.08 * light)
                b = math.degrees(math.atan2(x, y + CY - SUB[1])) % 30
                if s > 1.0 and min(b, 30 - b) < 5:
                    c = rgb('6d6250')
            elif s < 1.5:
                c = rgb('a8925c')
            px[j][i] = c

    def write(text, x, y, size=2):
        left, top = round((x + R) * unit) - (len(text) * 4 - 1) * size // 2, round((R - y) * unit) - 5 * size // 2
        for k, ch in enumerate(text):
            for b, row in enumerate(FONT[ch]):
                for a, on in enumerate(row):
                    if on == '1':
                        for q in range(size * size):
                            px[top + b * size + q // size][left + (k * 4 + a) * size + q % size] = ink
    write('1', -2.35, -2.2)
    write('20', 0, 2.85)
    write('100', 2.35, -2.2)
    return px


def picture(px):
    return lambda x, y, w, h, r: px[y][x]


def case():
    s = Sheet(3, 256)
    n = 112
    front = dial(n)
    deep = [[None if c is None or math.hypot((i + 0.5) / n - 0.5, (j + 0.5) / n - 0.5) * 2 * R > R - 0.6 else c for i, c in enumerate(row)] for j, row in enumerate(front)]
    ring = [[None if c is None or math.hypot((i + 0.5) / n - 0.5, (j + 0.5) / n - 0.5) * 2 * R <= R - 0.74 else c for i, c in enumerate(row)] for j, row in enumerate(front)]
    back = [[None if math.hypot(i - n / 2 + 0.5, j - n / 2 + 0.5) > n / 2 else mix(rgb('a87527'), rgb('f3c763'), 0.5 + (n - i - j) / (2.2 * n) + 0.12 * math.cos(math.hypot(i - n / 2, j - n / 2) * 0.55)) for i in range(n)] for j in range(n)]
    parts = []
    # Eight boards through the middle make a round rim. Only their ends are visible.
    wide = 2 * R * math.tan(math.pi / (2 * SIDES))
    for k in range(SIDES):
        parts.append(box(s, (CX - R + 0.02, CY - wide / 2, 6.9), (CX + R - 0.02, CY + wide / 2, 9.4), {'side': lambda x, y, w, h, r: shade(rgb('d9a441'), (1.16, 0.8, 1.05, 0.95, 0.74)[min(4, x * 5 // w)])}, 2, only=('east', 'west'),
                         turn={'origin': [CX, CY, 8], 'axis': 'z', 'angle': k * 180 / SIDES}))
    lo, hi = (CX - R, CY - R), (CX + R, CY + R)
    parts.append(box(s, (*lo, 9.0), (*hi, 9.0), picture(deep), n / (2 * R), only=('south',)))
    parts.append(box(s, (*lo, 9.4), (*hi, 9.4), picture(ring), n / (2 * R), only=('south',)))
    parts.append(box(s, (*lo, 6.9), (*hi, 6.9), picture(back), n / (2 * R), only=('north',)))
    # Crown and bow.
    parts += [box(s, (7.35, CY + R - 0.1, 7.5), (8.65, CY + R + 0.6, 8.8), brass, 2),
              box(s, (7.0, CY + R + 0.6, 7.2), (9.0, CY + R + 1.5, 9.1), lambda x, y, w, h, r: rgb('ffdf8c') if x % 2 == 0 else rgb('a8752a'), 3),
              box(s, (6.3, CY + R + 0.9, 7.9), (6.8, CY + R + 2.7, 8.4), brass, 2),
              box(s, (9.2, CY + R + 0.9, 7.9), (9.7, CY + R + 2.7, 8.4), brass, 2),
              box(s, (6.3, CY + R + 2.7, 7.9), (9.7, CY + R + 3.2, 8.4), brass, 2)]
    png(ROOT + 'textures/item/stuff/tempo_watch.png', s.px)
    shown = {
        'gui': {'rotation': [8, -14, 0], 'translation': [0, -1.1, 0], 'scale': [1.14] * 3},
        'ground': {'rotation': [0, 0, 0], 'translation': [0, 2.5, 0], 'scale': [0.5] * 3},
        'fixed': {'rotation': [0, 180, 0], 'translation': [0, 0, 0], 'scale': [1] * 3},
        'thirdperson_righthand': {'rotation': [0, 0, 0], 'translation': [0, 2.4, 0.6], 'scale': [0.5] * 3},
        'thirdperson_lefthand': {'rotation': [0, 0, 0], 'translation': [0, 2.4, 0.6], 'scale': [0.5] * 3},
    }
    save('tempo_watch', 'tempo_watch', parts, shown)
    return shown


def hands(shown):
    s = Sheet(4, 32)
    blue = lambda x, y, w, h, r: rgb('3a5f9e') if x == 0 else rgb('1d3157')
    cap = lambda x, y, w, h, r: rgb('ffdf8c') if y == 0 else rgb('b98530')
    red = lambda x, y, w, h, r: rgb('d8362a')
    speed = [box(s, (CX - 0.22, CY - 1.0, 9.1), (CX + 0.22, CY + 3.1, 9.2), blue, 2),
             box(s, (CX - 0.45, CY + 2.2, 9.1), (CX + 0.45, CY + 3.0, 9.21), blue, 2),
             box(s, (CX - 0.12, CY + 3.1, 9.1), (CX + 0.12, CY + 4.2, 9.2), blue, 2),
             box(s, (CX - 0.45, CY - 0.45, 9.1), (CX + 0.45, CY + 0.45, 9.3), cap, 2)]
    second = [box(s, (SUB[0] - 0.09, SUB[1] - 0.35, 9.04), (SUB[0] + 0.09, SUB[1] + 1.1, 9.08), red, 2),
              box(s, (SUB[0] - 0.2, SUB[1] - 0.2, 9.04), (SUB[0] + 0.2, SUB[1] + 0.2, 9.09), red, 2)]
    png(ROOT + 'textures/item/stuff/tempo_hands.png', s.px)
    save('tempo_speed', 'tempo_hands', speed, shown)
    save('tempo_second', 'tempo_hands', second, shown)


def turned(model, middle, degrees):
    """The model turned clockwise around a point of the dial."""
    a = -math.radians(degrees)
    x, y = middle[0] / 16, middle[1] / 16
    c, s = math.cos(a), math.sin(a)
    return {'type': 'minecraft:model', 'model': 'lockout:item/stuff/' + model, 'transformation': {
        'translation': [round(x - c * x + s * y, 6), round(y - s * x - c * y, 6), 0], 'left_rotation': [0, 0, round(math.sin(a / 2), 6), round(math.cos(a / 2), 6)], 'scale': [1, 1, 1], 'right_rotation': [0, 0, 0, 1]}}


def dispatch(hand, steps, model, middle, angle):
    return {'type': 'minecraft:range_dispatch', 'property': 'lockout:tempo', 'hand': hand,
            'entries': [{'threshold': round((k - 0.5) / steps, 6) if k else 0, 'model': turned(model, middle, angle(k / steps))} for k in range(steps + 1)],
            'fallback': turned(model, middle, angle(0))}


def strap():
    s = Sheet(6)
    leather = lambda x, y, w, h, r: rgb('c9965a') if y in (0, h - 1) and x % 2 else shade(rgb('6e3f22'), 1 + r.uniform(-0.08, 0.08))
    # A sleeve around the arm, the arm runs along y. The buckle sits on the far side.
    a, b = 8 - 2.45, 8 + 2.45
    parts = [box(s, (a, 6.6, a), (b, 9.4, b), leather, 2, only=('north', 'south', 'east', 'west')),
             box(s, (a - 0.25, 6.9, 7), (a, 9.1, 9), lambda x, y, w, h, r: rgb('ffdf8c') if x in (0, w - 1) or y in (0, h - 1) else rgb('6e3f22'), 2)]
    png(ROOT + 'textures/item/stuff/tempo_strap.png', s.px)
    save('tempo_strap', 'tempo_strap', parts, {})
    json.dump({'model': {'type': 'minecraft:model', 'model': 'lockout:item/stuff/tempo_strap'}}, open(ROOT + 'items/tempo_strap.json', 'w'), indent='\t')


hands(case())
strap()
json.dump({'model': {'type': 'minecraft:composite', 'models': [
    {'type': 'minecraft:model', 'model': 'lockout:item/stuff/tempo_watch'},
    dispatch('speed', SPEEDS, 'tempo_speed', (CX, CY), lambda t: -SWING + 2 * SWING * t),
    dispatch('second', SECONDS, 'tempo_second', SUB, lambda t: 360 * t)]}}, open(ROOT + 'items/tempo_watch.json', 'w'), separators=(',', ':'))
