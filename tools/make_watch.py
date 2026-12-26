"""The pocket watch of the tempo event: brass case, enamel dial, two hands that the game turns, and the strap for the wrist."""
import importlib.util, json, math, os
from PIL import Image, ImageDraw

HERE = os.path.dirname(os.path.abspath(__file__))
spec = importlib.util.spec_from_file_location('stuff', HERE + '/make_stuff.py')
stuff = importlib.util.module_from_spec(spec)
spec.loader.exec_module(stuff)
box, patches, rgb, shade, Sheet, png, save, ROOT = (getattr(stuff, n) for n in 'box patches rgb shade Sheet png save ROOT'.split())

# Middle of the dial in the model, radius of the case, and how far the hand of the speed swings to each side.
CX, CY, R, SWING = 8, 7, 5.6, 135
SUB = (CX, CY - 1.72)
SIDES = 12
SPEEDS, SECONDS = 180, 60
USUAL, MOST = 20, 100

# Numerals as strokes in a box of 0.6 x 1, y goes down. Arcs are (middle, radii, from, to) in degrees like a clock.
FONT = {
    '0': [('arc', 0.3, 0.5, 0.23, 0.42, 0, 360)],
    '1': [('line', (0.1, 0.27), (0.32, 0.08), (0.32, 0.92)), ('line', (0.12, 0.92), (0.52, 0.92))],
    '2': [('arc', 0.3, 0.32, 0.21, 0.24, -80, 118), ('line', (0.485, 0.433), (0.09, 0.92), (0.54, 0.92))],
    '5': [('line', (0.5, 0.08), (0.14, 0.08), (0.11, 0.46)), ('arc', 0.29, 0.64, 0.23, 0.28, -50, 232)],
}


def mix(a, b, t):
    t = max(0, min(1, t))
    return tuple(round(a[i] + (b[i] - a[i]) * t) for i in range(3))


def metal(t):
    """Polished gold: 0 is in the shadow, 1 mirrors the sky."""
    stops = [(0, '5a3510'), (0.3, 'a06a22'), (0.55, 'dca545'), (0.78, 'ffdf8a'), (1, 'fffbe0')]
    t = max(0, min(1, t))
    for (p, a), (q, b) in zip(stops, stops[1:]):
        if t <= q:
            return mix(rgb(a), rgb(b), (t - p) / (q - p))


def brass(x, y, w, h, r):
    return metal(0.8 - 0.5 * y / max(1, h - 1) + r.uniform(-0.04, 0.04))


def fluted(x, y, w, h, r):
    return metal((0.85 if x % 2 == 0 else 0.3) - 0.2 * y / max(1, h - 1))


def swing(speed):
    """The same scale as in the game: the usual speed is at the top."""
    return SWING * ((speed - 1) / (USUAL - 1) - 1 if speed < USUAL else (speed - USUAL) / (MOST - USUAL))


def dial(n):
    """The whole front as one picture, seen from the south. Returns rows of pixels, outside of the circle is nothing."""
    fine = 4
    unit = n * fine / (2 * R)
    ink, ivory, night = rgb('2a2540'), rgb('fbf3de'), rgb('16264f')
    image = Image.new('RGB', (n * fine, n * fine))
    pen = ImageDraw.Draw(image)
    at = lambda x, y: ((x + R) * unit, (R - y) * unit)

    def disc(radius, color, x=0, y=0):
        (a, b), (c, d) = at(x - radius, y + radius), at(x + radius, y - radius)
        pen.ellipse((a, b, c, d), fill=color)

    def polar(angle, d, x=0, y=0):
        return at(x + d * math.sin(math.radians(angle)), y + d * math.cos(math.radians(angle)))

    def wedge(a, b, inner, outer, color):
        pen.polygon([polar(a, inner), polar(a, outer), polar(b, outer), polar(b, inner)], fill=color)

    # Rays that mirror the light, on each ring of the case in the other direction.
    def ring(outer, inner, glow):
        for k in range(720):
            a = k / 2
            wedge(a, a + 0.8, inner, outer, metal(glow(math.radians(a))))
    ring(R, 5.28, lambda a: 0.62 + 0.36 * math.cos(a + 0.8) + 0.1 * math.cos(3 * a))
    ring(5.28, 5.2, lambda a: 0.12)
    ring(5.2, 4.86, lambda a: 0.52 - 0.4 * math.cos(a + 0.8))
    ring(4.86, 4.78, lambda a: 0.05)
    # Enamel with the numerals.
    disc(4.78, ivory)
    for k in range(4):
        disc(4.78 - 0.04 * k, shade(ivory, 0.8 + 0.05 * k))
    disc(4.6, ivory)
    disc(3.2, rgb('b98a36'))
    # Slow is blue, fast is red, the middle belongs to the usual speed.
    for k in range(-SWING, SWING):
        t = (k + 0.5) / SWING
        wedge(k - 0.1, k + 1.1, 3.08, 3.42, mix(rgb('ffd873'), rgb('1f7fe0') if t < 0 else rgb('e5341f'), abs(t) ** 0.6))
    for speed in list(range(1, 21)) + list(range(25, 101, 5)):
        a, big = swing(speed), speed in (1, 5, 10, 15, 20, 40, 60, 80, 100)
        half = 0.9 if big else 0.4
        wedge(a - half, a + half, 3.08, 3.62 if big else 3.42, ink)
    disc(3.08, metal(0.75))
    disc(2.98, rgb('0b1330'))
    # Midnight blue with an engraving like waves, darker to the edge.
    raw = image.load()
    for j in range(n * fine):
        for i in range(n * fine):
            x, y = (i + 0.5) / unit - R, R - (j + 0.5) / unit
            d = math.hypot(x, y)
            if d < 2.93:
                a = math.atan2(x, y)
                wave = math.sin(24 * a + 5 * math.sin(d * 2.1)) * min(1, d)
                shine = 0.5 + 0.5 * math.cos(2 * (a + 0.7))
                raw[i, j] = mix(shade(night, 1.05 - 0.13 * d + 0.16 * wave), rgb('4f7fd0'), 0.34 * shine ** 3 * (0.6 + 0.4 * wave))

    # Dots of gold for the stars.
    for x, y, size in ((-1.7, 1.2, 0.07), (-1.15, 1.85, 0.05), (1.45, 1.6, 0.07), (2.05, 0.75, 0.05), (-2.15, 0.35, 0.05), (0.85, 2.3, 0.05), (-0.6, 2.35, 0.06), (1.2, 0.85, 0.045), (-1.3, 0.45, 0.045)):
        disc(size, rgb('ffe7a3'), x, y)
    # Small dial of the seconds.
    sx, sy = SUB[0] - CX, SUB[1] - CY
    disc(1.14, metal(0.35), sx, sy)
    disc(1.08, metal(0.85), sx, sy)
    disc(0.98, ivory, sx, sy)
    for k in range(12):
        pen.line([polar(k * 30, 0.7 if k % 3 == 0 else 0.8, sx, sy), polar(k * 30, 0.92, sx, sy)], fill=ink, width=round((0.1 if k % 3 == 0 else 0.055) * unit))

    def write(text, x, y, high):
        wide, thick = 0.68 * high, 0.15 * high * unit
        left, top = x - (len(text) * wide - 0.08 * high) / 2, y + high / 2
        for k, sign in enumerate(text):
            for stroke in FONT[sign]:
                if stroke[0] == 'line':
                    points = stroke[1:]
                else:
                    _, mx, my, rx, ry, a, b = stroke
                    points = [(mx + rx * math.sin(math.radians(a + (b - a) * q / 40)), my - ry * math.cos(math.radians(a + (b - a) * q / 40))) for q in range(41)]
                points = [at(left + k * wide + px * high, top - py * high) for px, py in points]
                pen.line(points, fill=ink, width=round(thick), joint='curve')
                for px, py in points:
                    pen.ellipse((px - thick / 2, py - thick / 2, px + thick / 2, py + thick / 2), fill=ink)

    for speed, high in ((1, 0.95), (5, 0.8), (10, 0.8), (20, 1.0), (50, 0.8), (100, 0.9)):
        a = math.radians(swing(speed))
        far = 4.12 if speed != 100 else 4.06
        write(str(speed), far * math.sin(a), far * math.cos(a), high)
    # The gap at the bottom gets a small ornament.
    for x, size in ((0, 0.26), (-0.5, 0.14), (0.5, 0.14)):
        pen.polygon([at(x, -4.08 + size), at(x + size, -4.08), at(x, -4.08 - size), at(x - size, -4.08)], fill=metal(0.4))
    # Light on the glass.
    glass = Image.new('L', image.size)
    lit = ImageDraw.Draw(glass)
    lit.polygon([at(-4.9, 0.6), at(0.4, 5.9), at(1.7, 5.9), at(-4.9, -0.7)], fill=34)
    lit.polygon([at(-4.9, -1.2), at(2.2, 5.9), at(2.6, 5.9), at(-4.9, -1.6)], fill=26)
    round_ = Image.new('L', image.size)
    (a, b), (c, d) = at(-4.78, 4.78), at(4.78, -4.78)
    ImageDraw.Draw(round_).ellipse((a, b, c, d), fill=255)
    image = Image.composite(Image.composite(Image.new('RGB', image.size, (255, 255, 255)), image, glass), image, round_)
    small = image.resize((n, n), Image.BOX).load()
    return [[small[i, j] if math.hypot(i + 0.5 - n / 2, j + 0.5 - n / 2) <= n / 2 else None for i in range(n)] for j in range(n)]


def picture(px):
    return lambda x, y, w, h, r: px[y][x]


def around(k, count, middle=(CX, CY)):
    return {'origin': [*middle, 8], 'axis': 'z', 'angle': round(k * 360 / count, 4)}


def case():
    s = Sheet(3, 512)
    n = 224
    front = dial(n)
    far = lambda i, j: math.hypot((i + 0.5) / n - 0.5, (j + 0.5) / n - 0.5) * 2 * R
    cut = lambda low, high: [[c if c is not None and low < far(i, j) <= high else None for i, c in enumerate(row)] for j, row in enumerate(front)]
    # On the back a rose is engraved.
    back = [[None if far(i, j) > R else metal(0.6 + 0.3 * math.cos(math.atan2(i - n / 2, n / 2 - j) + 0.8) + (0.16 * math.sin(16 * math.atan2(i - n / 2, j - n / 2) + 4 * math.sin(far(i, j) * 2)) if far(i, j) < 4.4 else -0.35 if far(i, j) < 4.6 else 0))
             for i in range(n)] for j in range(n)]
    lo, hi = (CX - R, CY - R), (CX + R, CY + R)
    parts = [box(s, (*lo, 9.0), (*hi, 9.0), picture(cut(0, 5.0)), n / (2 * R), only=('south',)),
             box(s, (*lo, 9.3), (*hi, 9.3), picture(cut(4.84, 5.3)), n / (2 * R), only=('south',)),
             box(s, (*lo, 9.55), (*hi, 9.55), picture(cut(5.22, R)), n / (2 * R), only=('south',)),
             box(s, (*lo, 6.9), (*hi, 6.9), picture(back), n / (2 * R), only=('north',))]
    # Boards through the middle make a round rim. Only their ends are visible, cut like the edge of a coin.
    wide = 2 * R * math.tan(math.pi / (2 * SIDES))
    edge = lambda x, y, w, h, r: metal(0.8 if x in (0, w - 1) else 0.62 if y % 2 == 0 else 0.25)
    for k in range(SIDES):
        parts.append(box(s, (CX - R + 0.03, CY - wide / 2, 6.9), (CX + R - 0.03, CY + wide / 2, 9.55), {'side': edge}, 4, only=('east', 'west'), turn=around(k, 2 * SIDES)))
    top = CY + R
    # Neck, crown, and a round bow around the crown.
    parts += [box(s, (7.3, top - 0.15, 7.5), (8.7, top + 0.45, 8.9), brass, 4),
              box(s, (6.95, top + 0.45, 7.15), (9.05, top + 1.35, 9.25), fluted, 5),
              box(s, (7.35, top + 1.35, 7.55), (8.65, top + 1.6, 8.85), brass, 4)]
    middle, bow, count = (CX, top + 1.25), 1.85, 14
    for k in range(-5, 6):
        half = bow * math.tan(math.pi / count) + 0.05
        parts.append(box(s, (CX - half, middle[1] + bow - 0.24, 7.95), (CX + half, middle[1] + bow + 0.24, 8.45), brass, 4, turn=around(-k, count, middle)))
    # Two buttons, one for each thumb.
    for side in (-1, 1):
        turn = {'origin': [CX, CY, 8], 'axis': 'z', 'angle': -47 * side}
        parts += [box(s, (7.6, top - 0.1, 7.8), (8.4, top + 0.45, 8.6), brass, 4, turn=turn),
                  box(s, (7.25, top + 0.45, 7.45), (8.75, top + 0.95, 8.95), fluted, 5, turn=turn)]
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
    s = Sheet(4, 64)
    # Lacquer with a lit and a dark half, like a ground blade.
    red = lambda x, y, w, h, r: rgb('ff7a4d') if x < w / 2 else rgb('c92a1a')
    cap = lambda x, y, w, h, r: metal(0.95 - 0.5 * (x + y) / max(1, w + h - 2))
    turn = lambda x, y: {'origin': [x, y, 9], 'axis': 'z', 'angle': 45}
    speed = [box(s, (CX - 0.2, CY - 1.0, 9.12), (CX + 0.2, CY + 1.2, 9.22), red, 5),
             box(s, (CX - 0.3, CY + 1.2, 9.12), (CX + 0.3, CY + 1.9, 9.23), red, 5),
             box(s, (CX - 0.2, CY + 1.9, 9.12), (CX + 0.2, CY + 2.6, 9.22), red, 5),
             box(s, (CX - 0.1, CY + 2.6, 9.12), (CX + 0.1, CY + 3.4, 9.22), red, 10),
             box(s, (CX - 0.3, CY - 1.4, 9.12), (CX + 0.3, CY - 0.8, 9.23), cap, 5, turn=turn(CX, CY - 1.1)),
             box(s, (CX - 0.45, CY - 0.45, 9.1), (CX + 0.45, CY + 0.45, 9.3), cap, 5),
             box(s, (CX - 0.45, CY - 0.45, 9.1), (CX + 0.45, CY + 0.45, 9.31), cap, 5, turn=turn(CX, CY))]
    ink = lambda x, y, w, h, r: rgb('2a2540')
    second = [box(s, (SUB[0] - 0.055, SUB[1] - 0.3, 9.04), (SUB[0] + 0.055, SUB[1] + 0.82, 9.08), ink, 2),
              box(s, (SUB[0] - 0.13, SUB[1] - 0.13, 9.04), (SUB[0] + 0.13, SUB[1] + 0.13, 9.09), cap, 6)]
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
    s = Sheet(6, 128)

    def leather(x, y, w, h, r):
        # Dark edges, a seam next to them, and the grain in between.
        off = min(y, h - 1 - y)
        if off == 0:
            return rgb('3a1f12')
        if off == 2 and x % 3 != 0:
            return rgb('e3bd84')
        return shade(rgb('7a4527'), (1.12 if off == 1 else 1) + r.uniform(-0.06, 0.06))

    # A sleeve around the arm, the arm runs along y. The buckle sits on the far side, a wider pad under the watch.
    a, b = 8 - 2.45, 8 + 2.45
    parts = [box(s, (a, 6.5, a), (b, 9.5, b), leather, 4, only=('north', 'south', 'east', 'west')),
             box(s, (a, 6.5, a), (b, 9.5, b), lambda x, y, w, h, r: rgb('3a1f12') if 2 < x < w - 3 or 2 < y < h - 3 else rgb('5c321b'), 4, only=('up', 'down')),
             box(s, (b, 5.9, a + 0.2), (b + 0.3, 10.1, b - 0.2), leather, 4),
             box(s, (a - 0.3, 6.9, 6.8), (a, 9.1, 9.2), lambda x, y, w, h, r: brass(x, y, w, h, r) if x in (0, 1, w - 2, w - 1) or y in (0, h - 1) or abs(x - w / 2) < 1 else rgb('5c321b'), 4)]
    png(ROOT + 'textures/item/stuff/tempo_strap.png', s.px)
    save('tempo_strap', 'tempo_strap', parts, {})
    json.dump({'model': {'type': 'minecraft:model', 'model': 'lockout:item/stuff/tempo_strap'}}, open(ROOT + 'items/tempo_strap.json', 'w'), indent='\t')


hands(case())
strap()
json.dump({'model': {'type': 'minecraft:composite', 'models': [
    {'type': 'minecraft:model', 'model': 'lockout:item/stuff/tempo_watch'},
    dispatch('speed', SPEEDS, 'tempo_speed', (CX, CY), lambda t: -SWING + 2 * SWING * t),
    dispatch('second', SECONDS, 'tempo_second', SUB, lambda t: 360 * t)]}}, open(ROOT + 'items/tempo_watch.json', 'w'), separators=(',', ':'))
