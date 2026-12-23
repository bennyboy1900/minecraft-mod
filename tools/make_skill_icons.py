"""Draws the ability icons of Lucky Pillars (32 x 32) and the worn texture of the rocket boots."""
import math, os
from PIL import Image, ImageDraw

ASSETS = os.path.dirname(os.path.abspath(__file__)) + '/../src/main/resources/assets/lockout/'
N = 32
OUT = (18, 14, 30, 255)


def c(h):
    return (*(int(h[i:i + 2], 16) for i in (0, 2, 4)), 255)


class Icon:
    def __init__(self):
        self.image = Image.new('RGBA', (N, N))

    def layer(self, draw, color, light=True):
        """One shape with its own light from the top left and a dark outline."""
        mask = Image.new('1', (N, N))
        draw(ImageDraw.Draw(mask))
        on = lambda x, y: 0 <= x < N and 0 <= y < N and mask.getpixel((x, y))
        px = self.image.load()
        for y in range(N):
            for x in range(N):
                if on(x, y):
                    r, g, b, _ = c(color)
                    f = 1.0
                    if light:
                        if not on(x, y - 1) or not on(x - 1, y): f = 1.28
                        elif not on(x, y + 1) or not on(x + 1, y): f = 0.68
                        elif (x + y) % 2 and not on(x + 2, y + 2): f = 0.84
                    px[x, y] = (min(255, int(r * f)), min(255, int(g * f)), min(255, int(b * f)), 255)
                elif any(on(x + i, y + j) for i, j in ((1, 0), (-1, 0), (0, 1), (0, -1))):
                    px[x, y] = OUT
        return self

    def poly(self, color, *points, **more):
        return self.layer(lambda d: d.polygon(points, 1), color, **more)

    def oval(self, color, x1, y1, x2, y2, **more):
        return self.layer(lambda d: d.ellipse((x1, y1, x2, y2), 1), color, **more)

    def rect(self, color, x1, y1, x2, y2, **more):
        return self.layer(lambda d: d.rectangle((x1, y1, x2, y2), 1), color, **more)

    def line(self, color, width, *points, **more):
        return self.layer(lambda d: d.line(points, 1, width, 'curve'), color, **more)

    def arc(self, color, x1, y1, x2, y2, a, b, width=3, **more):
        return self.layer(lambda d: d.arc((x1, y1, x2, y2), a, b, 1, width), color, **more)

    def dots(self, color, *points):
        px = self.image.load()
        for x, y in points: px[x, y] = c(color)
        return self

    def person(self, body, head, x=0, y=0):
        """A little figure from the side of the game's own proportions."""
        self.rect(body, 12 + x, 13 + y, 19 + x, 21 + y).rect(body, 12 + x, 22 + y, 14 + x, 28 + y).rect(body, 17 + x, 22 + y, 19 + x, 28 + y)
        return self.rect(head, 12 + x, 5 + y, 19 + x, 11 + y)


def star(x, y, r, inner, n=5, turn=-math.pi / 2):
    return [(x + (r if i % 2 == 0 else inner) * math.cos(turn + math.pi * i / n), y + (r if i % 2 == 0 else inner) * math.sin(turn + math.pi * i / n)) for i in range(2 * n)]


ICONS = {}


def icon(f):
    i = Icon()
    f(i)
    ICONS[f.__name__] = i.image


@icon
def dash(i):
    i.line('4fc3ff', 2, (2, 9), (12, 9)).line('4fc3ff', 2, (1, 16), (9, 16)).line('4fc3ff', 2, (2, 23), (12, 23))
    i.poly('9be8ff', (11, 4), (18, 4), (29, 16), (18, 28), (11, 28), (20, 16)).poly('ffffff', (20, 8), (23, 8), (30, 16), (23, 24), (20, 24), (26, 16))


@icon
def anchor(i):
    i.oval('c9ced8', 12, 2, 19, 9).oval('12101c', 14, 4, 17, 7, light=False).rect('c9ced8', 14, 9, 17, 27).rect('ffb52e', 8, 11, 23, 13)
    i.arc('c9ced8', 4, 8, 27, 29, 10, 170, 4).poly('ffffff', (2, 15), (8, 21), (2, 23)).poly('ffffff', (29, 15), (23, 21), (29, 23))


@icon
def ghost(i):
    i.layer(lambda d: (d.ellipse((6, 3, 25, 22), 1), d.rectangle((6, 13, 25, 25), 1), [d.polygon([(6 + 5 * k, 25), (10 + 5 * k, 25), (8 + 5 * k, 29)], 1) for k in range(4)]), 'cfe6ff')
    i.oval('2b2450', 10, 10, 14, 16, light=False).oval('2b2450', 18, 10, 22, 16, light=False).rect('2b2450', 14, 19, 18, 21, light=False).dots('ffffff', (11, 11), (19, 11))


@icon
def builder(i):
    for k, (x, y) in enumerate(((2, 21), (12, 21), (22, 21), (7, 14))): i.rect(('d4784a', 'c96a3e', 'd4784a', 'e08a58')[k], x, y, x + 8, y + 6)
    i.line('8a5a34', 3, (28, 2), (18, 12)).poly('dfe4ec', (18, 6), (24, 12), (15, 15), (13, 13))


@icon
def grappler(i):
    i.line('cfa863', 2, (3, 29), (9, 22), (13, 21), (19, 14)).line('c9ced8', 3, (17, 16), (24, 8))
    i.arc('c9ced8', 13, 2, 27, 14, 100, 215, 3).arc('e6eaf2', 18, 4, 31, 20, 220, 60, 3).poly('ffffff', (12, 4), (17, 6), (12, 11)).poly('ffffff', (29, 18), (24, 15), (23, 21))


@icon
def copycat(i):
    i.rect('7b5cff', 4, 9, 18, 26).rect('ff9a3c', 12, 11, 27, 28).poly('ff9a3c', (12, 12), (12, 4), (18, 11)).poly('ff9a3c', (27, 12), (27, 4), (21, 11))
    i.rect('fff3ae', 15, 16, 17, 20, light=False).rect('fff3ae', 22, 16, 24, 20, light=False).rect('2b1430', 16, 17, 17, 20, light=False).rect('2b1430', 23, 17, 24, 20, light=False).rect('ff5a7a', 19, 22, 20, 23, light=False)


@icon
def time_freeze(i):
    i.poly('c08a35', (6, 2), (25, 2), (25, 6), (6, 6)).poly('c08a35', (6, 26), (25, 26), (25, 30), (6, 30))
    i.poly('8fe4ff', (8, 6), (23, 6), (23, 10), (17, 16), (23, 22), (23, 26), (8, 26), (8, 22), (14, 16), (8, 10))
    i.poly('ffffff', (11, 25), (15, 20), (20, 25)).line('ffffff', 1, (15, 13), (15, 19)).dots('ffffff', (11, 9), (13, 10), (18, 9), (20, 8))


@icon
def decoy(i):
    i.person('6f7cff', 'aab2ff', -6, -1).person('ffb547', 'ffd9a0', 5, 0).dots('2b1430', (19, 8), (22, 8), (8, 7), (11, 7))


@icon
def earthbender(i):
    i.poly('8d9199', (3, 29), (6, 15), (11, 12), (14, 20), (16, 6), (21, 3), (24, 16), (27, 20), (29, 29)).poly('6fae49', (6, 15), (11, 12), (12, 15), (6, 18)).poly('6fae49', (16, 6), (21, 3), (22, 8), (16, 11))
    i.line('ff8a2b', 1, (5, 25), (11, 23), (15, 27), (22, 22), (27, 26), light=False)


@icon
def phase_step(i):
    i.rect('7a7f8c', 13, 2, 19, 29).rect('8d95a6', 13, 9, 19, 9, light=False).rect('5c616d', 13, 16, 19, 16, light=False).rect('5c616d', 13, 23, 19, 23, light=False)
    i.oval('b06bff', 10, 11, 22, 21).poly('ffffff', (1, 13), (20, 13), (20, 8), (30, 16), (20, 24), (20, 19), (1, 19))


@icon
def reroll(i):
    i.poly('ffffff', (15, 4), (27, 10), (15, 16), (4, 10)).poly('d9dcf0', (4, 11), (15, 17), (15, 29), (4, 22)).poly('b7bce0', (27, 11), (16, 17), (16, 29), (27, 22))
    i.dots('d8323a', (15, 10), (16, 10), (15, 9), (16, 9), (7, 15), (7, 16), (12, 23), (12, 24), (9, 19), (10, 20), (20, 19), (20, 20), (23, 17), (23, 18), (20, 24), (23, 22))


@icon
def burst(i):
    i.layer(lambda d: d.polygon(star(16, 16, 15, 8, 9), 1), 'ff6a2b').layer(lambda d: d.polygon(star(16, 16, 10, 6, 9), 1), 'ffc83d').oval('fff6c8', 12, 12, 20, 20)


@icon
def stomp(i):
    i.poly('8d5530', (9, 2), (18, 2), (18, 12), (26, 16), (26, 21), (9, 21)).rect('f2e6cf', 8, 2, 19, 5).rect('3a2a22', 8, 21, 27, 23)
    i.poly('ffc83d', (3, 29), (7, 25), (10, 29)).poly('ffc83d', (13, 30), (17, 25), (21, 30)).poly('ffc83d', (24, 29), (28, 25), (30, 29))


@icon
def spider(i):
    for s in (-1, 1):
        for k, (y, e) in enumerate(((12, 5), (15, 12), (18, 22), (20, 28))): i.line('4b3b5c', 2, (16, y), (16 + s * 9, y - 4 + k * 2), (16 + s * 13, e))
    i.oval('5b4870', 9, 14, 23, 28).oval('6d5786', 11, 6, 21, 16).dots('ff4040', (13, 10), (14, 10), (18, 10), (19, 10), (13, 11), (14, 11), (18, 11), (19, 11), (15, 13), (17, 13))


@icon
def shadow_step(i):
    i.poly('2f2350', (5, 29), (8, 12), (13, 4), (19, 4), (24, 12), (27, 29), (21, 26), (16, 30), (11, 26)).poly('0f0b1c', (11, 14), (13, 8), (19, 8), (21, 14), (16, 18), light=False)
    i.dots('c78bff', (13, 12), (14, 12), (14, 13), (18, 12), (19, 12), (18, 13)).poly('d9dfe8', (22, 18), (29, 9), (30, 12), (25, 20)).line('ffb52e', 2, (21, 17), (26, 22))


@icon
def bulwark(i):
    i.poly('5a78d8', (4, 5), (16, 2), (28, 5), (27, 18), (16, 30), (5, 18)).poly('c9d6ff', (8, 8), (16, 6), (16, 26), (9, 17)).poly('8fa8f5', (17, 6), (24, 8), (23, 17), (17, 26)).layer(lambda d: d.polygon(star(16, 14, 6, 3), 1), 'ffd23d')


@icon
def overcharge(i):
    i.oval('2b3f8c', 2, 2, 29, 29).oval('16204f', 5, 5, 26, 26).poly('ffe14d', (18, 2), (7, 17), (14, 17), (11, 30), (25, 12), (17, 12))


def boots():
    image = Image.new('RGBA', (64, 32))
    d = ImageDraw.Draw(image)
    d.rectangle((0, 26, 15, 31), c('d8413a'))
    d.rectangle((0, 25, 15, 25), c('f4f1e6'))
    d.rectangle((0, 31, 15, 31), c('2f3240'))
    d.rectangle((8, 16, 11, 19), c('ff8a1f'))
    d.rectangle((9, 17, 10, 18), c('ffe27a'))
    for x in (0, 8): d.rectangle((x + 1, 27, x + 2, 29), c('f2b632'))
    d.rectangle((4, 29, 7, 30), c('c9ced8'))
    d.rectangle((5, 27, 6, 28), c('ffe27a'))
    d.rectangle((12, 26, 15, 30), c('6d7583'))
    d.rectangle((13, 29, 14, 30), c('ff8a1f'))
    os.makedirs(ASSETS + 'textures/entity/equipment/humanoid', exist_ok=True)
    os.makedirs(ASSETS + 'equipment', exist_ok=True)
    image.save(ASSETS + 'textures/entity/equipment/humanoid/rocket.png')
    with open(ASSETS + 'equipment/rocket.json', 'w') as f: f.write('{\n\t"layers": {\n\t\t"humanoid": [{"texture": "lockout:rocket"}]\n\t}\n}\n')


if __name__ == '__main__':
    os.makedirs(ASSETS + 'textures/gui/skill', exist_ok=True)
    sheet = Image.new('RGBA', (6 * 100, 3 * 100), (60, 64, 78, 255))
    for n, (name, image) in enumerate(ICONS.items()):
        image.save(ASSETS + f'textures/gui/skill/{name}.png')
        sheet.alpha_composite(image.resize((96, 96), Image.NEAREST), (n % 6 * 100 + 2, n // 6 * 100 + 2))
    if os.environ.get('PREVIEW'): sheet.save(os.environ['PREVIEW'])
    boots()
    print(len(ICONS), 'icons')
