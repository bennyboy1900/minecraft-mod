"""The shapes of all Lucky Pillars items. North (small z) is the front, one block is 16 units wide."""
import math

from make_toys import MODELS, DISPLAYS, Mat, model  # noqa: F401

GOLD, IRON, STEEL = Mat('f2b632', 'metal'), Mat('c9ced8', 'metal'), Mat('6d7583', 'metal')
DARK, COPPER, BRASS = Mat('2f3240', 'metal'), Mat('d4784a', 'metal'), Mat('c08a35', 'metal')
OAK, SPRUCE, BIRCH = Mat('a9793f', 'wood'), Mat('6e4a2a', 'wood'), Mat('dcc384', 'wood')
LEATHER, ROPE, WHITE = Mat('8d5530', 'cloth'), Mat('cfa863', 'diagonal', 'a57f42'), Mat('f3f3ef', 'plain')
RED, BLACK = Mat('d23a35', 'plain'), Mat('1d1a28', 'plain')
GLASS = Mat('bfeaff', 'glass', alpha=34)
FIRE, SPARK = Mat('ff8a1f', 'glow', glow=15), Mat('ffe27a', 'glow', glow=15)


def claw(m, x, y, z):
    """Four bent prongs around a ring."""
    m.disc(x, y, z, 1.5, 1.2, DARK, axis='z')
    m.box(x - 1.3, y - 1.3, z - 1.4, x + 1.3, y + 1.3, z - 0.4, GOLD, rz=45)
    for sx, sy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
        a, b = 1.1, 3.6
        lo = (x + min(sx * a, sx * b) - (0.55 if sy else 0), y + min(sy * a, sy * b) - (0.55 if sx else 0))
        hi = (x + max(sx * a, sx * b) + (0.55 if sy else 0), y + max(sy * a, sy * b) + (0.55 if sx else 0))
        m.box(lo[0], lo[1], z - 1.6, hi[0], hi[1], z - 0.5, IRON)
        cx, cy = x + sx * 3.4, y + sy * 3.4
        m.mid(cx, cy, z - 3.4, 1.2, 1.2, 4.2, IRON, rx=sy * -14, ry=sx * 14)
        m.mid(x + sx * 2.8, y + sy * 2.8, z - 5.6, 0.8, 0.8, 1.8, STEEL, rx=sy * -24, ry=sx * 24)


@model('hook')
def grappling_hook(m):
    m.box(6.6, 6.6, 1.6, 9.4, 9.6, 14, SPRUCE).box(6.2, 6.2, 0.6, 9.8, 10, 3, BRASS).box(6.2, 6.2, 9.4, 9.8, 10, 10.6, BRASS)
    m.box(7.2, 9.5, -1, 8.8, 10.8, 8, IRON).box(7.4, 7.4, -4.6, 8.6, 8.6, 1, STEEL)
    claw(m, 8, 8, -4.6)
    m.disc(8, 4.6, 6, 3.2, 2.4, ROPE, axis='x').disc(8, 4.6, 6, 3.7, 0.7, OAK, axis='x')
    m.mirror(5.7, 3.8, 5.2, 6.7, 7, 6.8, BRASS)
    m.box(9.4, 4.2, 5.6, 11.4, 5, 6.4, IRON).box(10.8, 4.2, 5.6, 11.6, 7.2, 6.4, RED)
    m.box(7, 0.6, 10.6, 9, 7, 13.2, LEATHER, rx=14).box(7.3, 5.4, 14, 8.7, 9.2, 17.4, SPRUCE)
    m.box(7.7, 4.4, 8.8, 8.3, 6.8, 9.4, STEEL)
    for b in m.boxes:
        for p in (b.a, b.b): p[2] += 3
        b.origin = (b.origin[0], b.origin[1], b.origin[2] + 3)


@model('gun')
def grappling_claw(m):
    m.box(7.3, 7.3, 6, 8.7, 8.7, 15, STEEL).box(6.8, 6.8, 13.6, 9.2, 9.2, 15.4, ROPE)
    m.hoop(8, 8, 16.2, 1.2, 0.7, 0.6, GOLD, axis='x')
    claw(m, 8, 8, 6)


@model()
def giant_mushroom(m):
    cap, stem = Mat('dd3a34', 'plain'), Mat('efe3c8', 'fur')
    m.box(5.8, 0.6, 5.8, 10.2, 8, 10.2, stem).box(5.2, 0.4, 5.2, 10.8, 1.8, 10.8, stem)
    m.box(1.4, 7.4, 1.4, 14.6, 10.4, 14.6, cap).box(2.8, 10.4, 2.8, 13.2, 12.8, 13.2, cap).box(5, 12.8, 5, 11, 14.2, 11, cap)
    m.box(2.2, 6.8, 2.2, 13.8, 7.5, 13.8, Mat('f7dcc0', 'rows', 'dcb794'))
    for x, y, z in ((3, 8, 1.1), (9.4, 8.6, 1.1), (1.1, 8.2, 8), (1.1, 8.6, 3.2)):
        dx, dz = (2.6, 0.5) if z == 1.1 else (0.5, 2.6)
        m.box(x, y, z, x + dx, y + 1.8, z + dz, WHITE)
    for x, z in ((4, 9.4), (9.6, 4), (10, 10.4)): m.box(x, 12.6, z, x + 2.2, 13.2, z + 2.2, WHITE)
    m.box(7, 14, 7, 9, 14.5, 9, WHITE)
    m.mirror(6.2, 3.6, 5.5, 7.4, 5.4, 6, BLACK).box(7, 2.4, 5.5, 9, 3, 6, BLACK)
    m.box(12, 0.4, 3, 13.4, 3, 4.4, stem).box(11, 2.8, 2, 14.4, 4.6, 5.4, cap).box(2.4, 0.4, 11.4, 3.4, 2, 12.4, stem).box(1.6, 1.8, 10.6, 4.2, 3.2, 13.2, cap)


@model()
def magic_beans(m):
    pouch = Mat('9a6334', 'burlap')
    m.box(3.4, 0.6, 3.8, 12.6, 7, 12.2, pouch).box(4.2, 7, 4.6, 11.8, 9, 11.4, pouch).box(4.8, 8.6, 5.2, 11.2, 9.6, 10.8, ROPE).box(4, 9.4, 4.4, 12, 11, 11.6, pouch)
    m.box(3.2, 1.8, 3.4, 12.4, 5.4, 4, Mat('5aa845', 'cloth'), art={'n': '....ee....\n..eEEe....\n.eEEEEe...\n..eEEe....\n....e.....'})
    for x, z, c in ((5.4, 6, '6bffb0'), (8.6, 5.6, 'ff8ae0'), (10.2, 8.6, 'ffe14d'), (6.4, 9.4, '6bb8ff')): m.mid(x, 11.2, z, 2, 1.6, 1.4, Mat(c, 'glow', glow=13), rz=20, ry=x * 30)
    vine = Mat('3f9d42', 'fur')
    m.box(7.6, 10.4, 7.4, 8.6, 14.4, 8.4, vine, rz=8).box(8.2, 13.8, 7.5, 9.1, 16.6, 8.3, vine, rz=-16)
    m.box(8.8, 14, 7.2, 12, 14.8, 8.8, Mat('77d64f', 'fur'), rz=18).box(4.4, 12.6, 7.2, 7.8, 13.4, 8.8, Mat('77d64f', 'fur'), rz=-22)
    m.mid(13.6, 1, 4, 2, 1.2, 1.4, Mat('ff8ae0', 'glow', glow=13), ry=30)


STRIPE, CREAM = Mat('d8352f', 'metal'), Mat('f6ead0', 'plain')
STAR = Mat('ffd84a', 'metal')


def barrel(m, y, z, s):
    """A fat circus barrel around (8, y, z). It opens to the north."""
    q = lambda v: v * s
    m.disc(8, y, z + q(4.4), q(3.7), q(3.6), STRIPE, axis='z').disc(8, y, z + q(1), q(3.9), q(3.4), CREAM, axis='z')
    m.disc(8, y, z - q(2.4), q(4.1), q(3.4), STRIPE, axis='z').disc(8, y, z + q(6.6), q(3), q(1.4), GOLD, axis='z')
    m.disc(8, y, z + q(7.6), q(1.3), q(1.2), GOLD, axis='z')
    m.hoop(8, y, z - q(4.8), q(4.4), q(1.8), q(1.1), GOLD, axis='z')
    m.disc(8, y, z - q(4.2), q(3.6), q(0.5), BLACK, axis='z')
    m.box(8 - q(0.5), y + q(3.4), z + q(5), 8 + q(0.5), y + q(5.4), z + q(5.8), ROPE, rx=18).mid(8, y + q(5.7), z + q(5.7), q(1.1), q(1.1), q(1.1), FIRE, ry=45)
    for side in (-1, 1): m.mid(8 + side * q(4), y, z + q(1), q(0.5), q(2.2), q(2.2), STAR, rx=45)


def carriage(m, y, s):
    """Two wheels and the cheeks that hold the barrel."""
    q = lambda v: v * s
    for side in (-1, 1):
        x = 8 + side * q(5.6)
        m.disc(x, y + q(3.6), 8.6, q(3.6), q(1), SPRUCE, axis='x').disc(x, y + q(3.6), 8.6, q(2.7), q(1.3), OAK, axis='x').disc(x, y + q(3.6), 8.6, q(1), q(2), GOLD, axis='x')
        m.box(8 + side * q(4.2), y + q(2.4), 8 - q(3), 8 + side * q(5), y + q(8.2), 8 + q(3.4), RED)
        m.disc(8 + side * q(4.6), y + q(8), 8, q(2), q(0.9), GOLD, axis='x')
    m.box(8 - q(4.4), y + q(1.8), 8 - q(2.8), 8 + q(4.4), y + q(3.2), 8 + q(6), OAK)
    m.box(8 - q(1.2), y + q(0.2), 8 + q(4), 8 + q(1.2), y + q(1.8), 8 + q(9), SPRUCE, rx=10)
    m.box(8 - q(5.6), y + q(3.2), 8 + q(0.2), 8 + q(5.6), y + q(4), 8 + q(1), DARK)


@model()
def cannon(m):
    carriage(m, 0.4, 0.9)
    barrel(m, 9.2, 8, 0.85)


@model()
def cannon_base(m):
    carriage(m, 2, 0.9)


@model()
def cannon_barrel(m):
    barrel(m, 8, 8, 0.95)


def balloon(m, x, y, z, r, color):
    skin = Mat(color, 'plain', alpha=255, edge=0.3)
    for high, wide, thick in ((-1, 0.5, 0.36), (-0.68, 0.8, 0.4), (-0.02, 1, 1), (0.66, 0.84, 0.4), (0.98, 0.56, 0.34)):
        m.disc(x, y + high * r, z, r * wide, r * thick, skin)
    m.mid(x, y - r * 1.24, z, r * 0.42, r * 0.3, r * 0.42, skin, ry=45)
    m.mid(x - r * 0.3, y + r * 0.2, z - r * 0.98, r * 0.24, r * 0.42, r * 0.1, WHITE)


BALLOONS = {'red': 'e23b3b', 'yellow': 'ffd035', 'green': '4fc04c', 'blue': '3d86f0'}


@model()
def balloons(m):
    for (x, y, z), color in zip(((4.6, 10, 9.6), (11.4, 10.6, 10), (6.4, 13, 5.8), (11.2, 8.4, 5)), BALLOONS.values()):
        balloon(m, x, y, z, 2.9, color)
        dx, dz, dy = 8 - x, 8 - z, y - 3.8 - 2
        m.mid((x + 8) / 2, (y - 3.8 + 2) / 2, (z + 8) / 2, 0.3, math.sqrt(dx * dx + dy * dy + dz * dz), 0.3, WHITE, rz=math.degrees(math.atan2(dx, dy)), rx=-math.degrees(math.atan2(dz, dy)))
    m.box(7.3, 0, 7.3, 8.7, 2.4, 8.7, OAK).box(6.8, 1.6, 6.8, 9.2, 2.6, 9.2, RED)


for _name, _color in BALLOONS.items():
    def _one(m, color=_color):
        balloon(m, 8, 8.6, 8, 5.4, color)
    _one.__name__ = 'balloon_' + _name
    model()(_one)
