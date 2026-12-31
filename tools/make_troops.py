"""The skins of the soldiers in the bot battle, once in red and once in blue, and of the bots who run. Needs Pillow."""
from make_office import BLACK, OUT, SKIN, WHITE, cap, face, legs, plain, shade, skin

TEAMS = {'red': (206, 58, 48), 'blue': (52, 112, 214)}
STEEL, YELLOW, BROWN, FUR, PINK = (150, 156, 166), (244, 196, 52), (112, 76, 44), (88, 64, 50), (240, 142, 158)
TAN, DARK, GREEN = (196, 138, 98), (30, 31, 36), (84, 108, 58)


def torso(main, front=None, belt=None, back=None):
    """front and back: extra pixels, a function of x and y that gives a colour or None."""
    def paint(side, x, y):
        if side in ('top', 'bottom'): return shade(main, 1.05 if side == 'top' else 0.8)
        extra = front if side == 'front' else back if side == 'back' else None
        c = extra(x, y) if extra else None
        if c: return c
        if belt and y == 10: return belt
        return shade(main, 1.06 - 0.022 * y - (0.06 if side == 'back' else 0))
    return paint


def over(base, extra):
    """Paints something on top of a face."""
    return lambda side, x, y: extra(side, x, y) or base(side, x, y)


def shades(side, x, y):
    if side == 'front' and y == 4: return (90, 200, 240) if x in (1, 5) else BLACK
    if side in ('left', 'right') and y == 4: return BLACK
    if side == 'front' and y == 5 and x in (1, 2, 5, 6): return BLACK


def helmet(main, trim):
    def paint(side, x, y):
        if side == 'top': return shade(main, 1.12)
        if side == 'bottom': return None
        if y < 3: return shade(main, 1.05 - 0.05 * y)
        if y == 3: return trim
        if side in ('left', 'right') and y < 7 and (x < 5 if side == 'right' else x > 2): return shade(main, 0.88)
        if side == 'back' and y < 7: return shade(main, 0.85)
    return paint


def band(color, tail=True):
    def paint(side, x, y):
        if side in ('top', 'bottom'): return None
        if y in (2, 3): return shade(color, 1.05 if y == 2 else 0.9)
        if tail and side == 'back' and x in (3, 4) and y < 7: return color
    return paint


def camo(side, x, y):
    if side in ('top', 'bottom'): return GREEN
    return (GREEN, shade(GREEN, 0.72), (128, 112, 70), shade(GREEN, 1.15))[(x * 7 // 3 + y * 5 // 2 + (x * y) % 3) % 4]


def make(team, main):
    name = lambda role: f'tr_{role}_{team}'
    dark = shade(main, 0.7)

    skin_to(name('soldier'), 11, dict(head=face((96, 66, 40), (60, 100, 70), brow=(70, 48, 30)), hat=helmet(STEEL, main),
        body=torso(main, lambda x, y: shade(STEEL, 1.1) if 1 < x < 6 and 1 < y < 6 and (x, y) not in ((3, 3), (4, 3), (3, 4), (4, 4)) else None, BROWN),
        arm=plain(main, 9, hand=SKIN, cuff=STEEL), leg=legs(DARK, BROWN)))

    def straw(side, x, y):
        if side == 'top': return (226, 196, 108) if (x + y) % 2 else (206, 174, 88)
        if side != 'bottom' and y == 2: return (190, 158, 76)
        if side != 'bottom' and y < 2: return main if y == 1 else (216, 184, 98)
    skin_to(name('trapper'), 12, dict(head=face((150, 96, 44), (74, 120, 60), moustache=(150, 96, 44), wide=True), hat=straw,
        body=torso(main, lambda x, y: BROWN if x in (1, 6) or y > 5 else (178, 150, 120) if (x, y) in ((3, 7), (4, 8)) else None, back=lambda x, y: BROWN if x in (1, 6) or y > 6 else None),
        arm=plain(main, 6, hand=TAN), leg=legs(BROWN, (70, 48, 30))))

    def mole(side, x, y):
        if side == 'bottom': return shade(FUR, 0.8)
        if side == 'front':
            if y == 4 and x in (1, 2, 5, 6): return BLACK if x in (2, 5) else (70, 74, 84)
            if y in (5, 6) and x in (3, 4): return PINK if y == 5 else shade(PINK, 0.8)
            if y == 7 and x in (3, 4): return WHITE
        return shade(FUR, 1.08 - 0.03 * y)

    def lamp(side, x, y):
        if side == 'top': return shade(YELLOW, 1.05)
        if side == 'bottom' or y > 2: return None
        if side == 'front' and x in (3, 4) and y < 2: return (255, 252, 214)
        return main if y == 2 else YELLOW
    skin_to(name('mole'), 13, dict(head=mole, hat=lamp, body=torso(main, lambda x, y: shade(FUR, 1.25) if 1 < x < 6 and y > 3 else None),
        arm=plain(FUR, 9, hand=PINK), leg=legs(FUR, PINK)))

    skin_to(name('sniper'), 14, dict(head=over(face((60, 48, 36), (70, 110, 70)), lambda s, x, y: shade(SKIN, 0.7) if s == 'front' and y == 4 and x in (1, 2) else (72, 92, 52) if s == 'front' and (x, y) in ((1, 5), (6, 5), (6, 6)) else None),
        hat=band(main), body=camo, arm=camo, leg=lambda s, x, y: BROWN if s not in ('top',) and y > 9 else camo(s, x, y)))

    skin_to(name('wrecker'), 15, dict(head=face((40, 34, 32), (80, 60, 40), TAN, moustache=(40, 34, 32), brow=(40, 34, 32)), hat=cap(YELLOW, YELLOW, main),
        body=torso(WHITE, lambda x, y: TAN if y < 3 and 1 < x < 6 or x in (0, 7) and y < 4 else main if y == 7 else None, BROWN, lambda x, y: TAN if y < 3 and x in (3, 4) else None),
        arm=plain(TAN, 12, hand=TAN), leg=legs(main, BROWN)))

    def soot(side, x, y):
        if side == 'front' and y > 2 and (x * 5 + y * 3) % 7 < 2 and not (y == 4 and x in (1, 2, 5, 6)): return (70, 58, 52)

    def tnt(x, y):
        if y in (4, 5, 6): return (WHITE, BLACK)[(x * 3 + y) % 4 == 0] if 0 < x < 7 else WHITE
        if y in (2, 3, 7, 8): return (214, 66, 42) if x % 2 else (178, 44, 30)
    skin_to(name('blaster'), 16, dict(head=over(face((52, 44, 42), (240, 150, 60), wide=True, mouth=(2, 3, 4, 5)), soot),
        hat=lambda s, x, y: (52, 44, 42) if s == 'top' and (x + y) % 2 or s not in ('top', 'bottom') and y == 0 and x % 2 else None,
        body=torso(main, tnt, back=tnt), arm=plain(main, 7, hand=(120, 90, 72)), leg=legs(DARK, BROWN)))

    skin_to(name('bouncer'), 17, dict(head=over(face(shade(SKIN, 0.97), BLACK, line=0), shades), hat=lambda s, x, y: WHITE if s == 'left' and (x, y) in ((3, 5), (3, 6)) else None,
        body=torso(DARK, lambda x, y: main if x in (3, 4) and y < 8 and y > 0 else WHITE if 1 < x < 6 and y < 5 - abs(x - 3.5) else None),
        arm=plain(DARK, 10, cuff=WHITE), leg=legs(DARK, BLACK)))

    def cross(x, y):
        if x in (3, 4) and 2 < y < 9 or 1 < x < 6 and y in (5, 6): return main
    skin_to(name('medic'), 18, dict(head=face((206, 160, 84), (70, 120, 190)), hat=lambda s, x, y: main if s == 'front' and y in (0, 1) and x in (3, 4) else WHITE if s == 'top' or s != 'bottom' and y < 2 else None,
        body=torso((236, 238, 240), cross, back=cross), arm=plain((236, 238, 240), 10, cuff=main), leg=legs((214, 218, 224), WHITE)))

    skin_to(name('ninja'), 19, dict(head=lambda s, x, y: (WHITE if x in (1, 6) else BLACK if x in (2, 5) else shade(SKIN, 0.95)) if s == 'front' and y == 4 else shade(DARK, 1.2 if s == 'top' else 1),
        hat=band(main), body=torso(DARK, lambda x, y: shade(DARK, 1.6) if x == y or x == 7 - y else None, main), arm=plain(DARK, 11, hand=DARK, cuff=main), leg=legs(DARK, shade(DARK, 0.8))))

    skin_to(name('bather'), 20, dict(head=over(face((226, 188, 96), BLACK, TAN), shades), hat=cap(main, WHITE),
        body=torso(TAN, lambda x, y: YELLOW if (x, y) == (3, 6) else dark if (x, y) in ((2, 3), (2, 4), (3, 5), (5, 3), (5, 4), (4, 5)) else shade(TAN, 0.86) if y in (7, 9) and x in (3, 4) else None, main),
        arm=plain(TAN, 12, hand=TAN), leg=lambda s, x, y: (main if x != 1 or s in ('front', 'back', 'top') else WHITE) if s == 'top' or s != 'bottom' and y < 5 else shade(TAN, 0.98)))


def skin_to(name, seed, parts):
    skin(name, seed, parts)
    (OUT / f'amt_{name}.png').replace(OUT / f'{name}.png')


for team, main in TEAMS.items(): make(team, main)


def runner(i, main, hair, eyes, tone=SKIN):
    """Headband, a vest with his number, short trousers and shoes that are far too bright."""
    digits = ('.#.##..#..#.###', '##...#.#.#..###', '##...#.#...###.', '#.##.####..#..#', '####..##...###.')[i]

    def vest(x, y):
        if 1 < y < 8 and 0 < x < 7:
            if 1 < x < 5 and digits[(y - 2) % 5 * 3 + x - 2] == '#' and y < 7: return BLACK
            return WHITE
        if x in (0, 7): return shade(main, 0.7)

    def leg(side, x, y):
        if side == 'bottom': return WHITE
        if side == 'top' or y < 5: return WHITE if x == 0 and side != 'top' else shade(DARK, 1.2)
        if y > 9: return WHITE if y == 11 else (240, 80, 150) if main[1] > 120 else (120, 240, 90)
        return WHITE if y == 9 else tone
    skin_to(f'run_{i}', 30 + i, dict(head=face(hair, eyes, tone), hat=band(main, False), body=torso(main, vest, back=vest), arm=plain(tone, 12, hand=tone, cuff=main), leg=leg))


for i, r in enumerate((((40, 190, 220), (110, 72, 40), (60, 100, 170)), ((250, 140, 30), (40, 34, 32), (80, 60, 40)), ((120, 210, 60), (216, 180, 96), (70, 120, 190)), ((236, 80, 160), (96, 50, 34), (60, 120, 70), TAN), ((250, 214, 50), (60, 48, 40), (70, 50, 34), (150, 100, 70)))): runner(i, *r)
