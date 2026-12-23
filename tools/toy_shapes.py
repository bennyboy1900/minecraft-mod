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


@model('gun')
def bridge_blaster(m):
    m.box(6.2, 6.6, 3, 9.8, 10.2, 13, OAK)
    m.box(6.7, 7, -2.5, 9.3, 9.7, 3, DARK)
    for z in (-2.9, 0, 2.6):
        m.box(6, 6.3, z, 10, 10.4, z + 0.9, COPPER)
    m.box(7.2, 7.5, -3.2, 8.8, 9.2, -2.6, FIRE)
    m.box(6.9, 1.4, 9.6, 9.1, 6.8, 12.2, SPRUCE, rx=16)
    m.box(7.2, 6, 12.4, 8.8, 9.2, 17, SPRUCE, rx=8)
    m.box(7.5, 4, 6, 8.5, 6.6, 6.8, STEEL).box(7.5, 3.8, 6, 8.5, 4.6, 9.6, STEEL)
    m.box(5.2, 10.1, 5, 10.8, 11, 10.6, COPPER)
    for i, mat in enumerate((OAK, BIRCH, Mat('b0563c', 'brick'))):
        m.box(5.8 + i * 0.3, 11 + i * 2.1, 5.6 + i * 0.3, 10.2 - i * 0.3, 13 + i * 2.1, 10 - i * 0.3, mat, ry=(8, -10, 14)[i])
    m.box(9.8, 7.8, 4, 10.4, 9, 9, SPARK)


@model('flat')
def rewind_clock(m):
    face = '''
......kk......
....k....k....
..k........k..
.......r......
.k.....r....k.
..r....r......
...r...r......
k...rr.r.....k
......kk......
..............
.k..........k.
..............
..k........k..
....k....k....
......kk......'''
    m.disc(8, 7.4, 8, 6, 2.6, GOLD, axis='z')
    m.disc(8, 7.4, 8, 5, 3.1, Mat('fbf3da', 'plain', edge=0), axis='z')
    m.box(4, 3.4, 6.3, 12, 11.4, 6.5, Mat('fbf3da', 'plain', edge=0), art={'n': face}, skip='s')
    m.box(7, 13, 7, 9, 14.8, 9, GOLD).box(6.4, 14.6, 6.4, 9.6, 15.8, 9.6, BRASS)
    m.box(12, 11.6, 7.2, 13.6, 13.6, 8.8, GOLD, rz=-45)
    blue = Mat('4fd6ff', 'glow', glow=15)
    m.hoop(8, 7.4, 8, 7.6, 0.9, 0.9, blue, axis='z', n=16, part=(3, 4, 5, 6, 10, 11, 12, 13))
    m.mid(1.2, 11.2, 8, 2.8, 2.8, 0.8, blue, rz=45).mid(14.8, 3.6, 8, 2.8, 2.8, 0.8, blue, rz=45)


@model()
def fake_floor(m):
    m.box(1, 8, 1, 15, 11, 15, Mat('8b8f96', 'stone'))
    m.box(1, 11, 1, 15, 13, 15, Mat('71b04a', 'fur'))
    for i, h in enumerate((1.4, 0.8, 1.7, 0.9, 1.3, 0.7, 1.6)):
        m.box(1 + 2 * i, 11 - h, 0.9, 3 + 2 * i, 11, 1.5, Mat('71b04a', 'fur'), skip='u')
        m.box(0.9, 11 - (2 - h), 1 + 2 * i, 1.5, 11, 3 + 2 * i, Mat('71b04a', 'fur'), skip='u')
    m.box(1.6, 4.6, 1.8, 14.4, 7, 14.4, Mat('261a33', 'plain'))
    for i in range(6):
        m.box(2 + 2.1 * i, 6.2, 1.2, 3.4 + 2.1 * i, 8, 2.2, WHITE, rz=0).box(3 + 2.1 * i, 4.4, 1.2, 4.2 + 2.1 * i, 5.8, 2.2, WHITE)
        m.box(1.0, 6.2, 2.4 + 2.1 * i, 2, 8, 3.8 + 2.1 * i, WHITE)
    m.mirror(3.4, 12.6, 3.4, 6.4, 15, 6, Mat('ffe14d', 'glow', glow=12), art={'n': 'kk\nkk\nkk'})
    m.box(3.2, 14.6, 3.2, 6.6, 15.4, 6.2, Mat('5c9a3a', 'fur'), rz=-14).box(9.4, 14.6, 3.2, 12.8, 15.4, 6.2, Mat('5c9a3a', 'fur'), rz=14)


@model()
def portable_pillar(m):
    stone, grass = Mat('8d9199', 'brick'), Mat('6fae49', 'fur')
    m.box(4.6, 0.6, 4.6, 11.4, 2.4, 11.4, Mat('747985', 'stone'))
    m.box(5.4, 2.4, 5.4, 10.6, 11, 10.6, stone)
    m.box(4.4, 11, 4.4, 11.6, 12.6, 11.6, Mat('8a5b38', 'fur')).box(4, 12.6, 4, 12, 14, 12, grass)
    m.box(4, 11.6, 3.9, 5.6, 12.7, 4.6, grass).box(8, 11.8, 3.9, 10.4, 12.7, 4.6, grass).box(3.9, 11.4, 7, 4.5, 12.7, 9.4, grass)
    m.box(5, 5.6, 5, 11, 7.4, 11, LEATHER).box(7, 5.4, 4.6, 9, 7.6, 5.2, GOLD)
    m.box(3.4, 3.4, 7.2, 5.6, 4.6, 8.8, STEEL).box(2.6, 1.8, 7.4, 3.6, 4.8, 8.6, STEEL).box(1.4, 1.4, 7.2, 3.6, 2.8, 8.8, RED)
    m.box(9.4, 14, 9, 10, 16.4, 9.6, SPRUCE).box(8, 15.2, 9.1, 9.5, 16.3, 9.5, RED)


@model()
def bounce_pad(m):
    m.disc(8, 3.6, 8, 6.6, 1.6, DARK)
    for x, z in ((4.4, 4.4), (11.6, 4.4), (4.4, 11.6), (11.6, 11.6)):
        for i in range(4):
            m.mid(x, 5 + i * 0.9, z, 2.4, 0.5, 2.4, IRON, rz=8 if i % 2 else -8, ry=45 * (i % 2))
    m.disc(8, 9.4, 8, 7.4, 1.6, Mat('39b8ff', 'stripes', 'f5fbff'))
    m.disc(8, 10.1, 8, 5.8, 1.2, Mat('5bdc6b', 'plain'))
    up = Mat('fff6b8', 'glow', glow=15)
    m.box(7, 10.6, 6, 9, 11.1, 12, up).box(5.6, 10.6, 5.2, 7.4, 11, 9.6, up, ry=-45).box(8.6, 10.6, 5.2, 10.4, 11, 9.6, up, ry=45)


@model('flat')
def mirror_shield(m):
    mirror = Mat('a9e6ff', 'mirror')
    m.box(3, 5.4, 7, 13, 14, 8.2, mirror).box(4.4, 3.2, 7, 11.6, 5.4, 8.2, mirror).box(6.2, 1.2, 7, 9.8, 3.2, 8.2, mirror)
    m.box(2.2, 13.4, 6.6, 13.8, 14.8, 8.8, GOLD).mirror(2, 5, 6.6, 3.4, 14, 8.8, GOLD)
    m.mirror(3.4, 2.8, 6.6, 4.7, 5.6, 8.8, GOLD).mirror(5.2, 0.9, 6.6, 6.5, 3.4, 8.8, GOLD).box(6, 0.4, 6.6, 10, 1.5, 8.8, GOLD)
    m.box(7.3, 3, 6.5, 8.7, 13.6, 7.2, GOLD).box(3, 9, 6.5, 13, 10.2, 7.2, GOLD)
    m.box(6.6, 8.2, 5.9, 9.4, 11, 7, Mat('7a5cff', 'glow', glow=14), rz=45)
    m.mirror(1.4, 13, 6.4, 3.6, 15.6, 9, BRASS, rz=20)
    m.box(6.4, 6, 8.2, 9.6, 12, 10, LEATHER)


@model()
def emergency_parachute(m):
    a, b = Mat('ff7a2b', 'cloth'), Mat('fdf6e8', 'cloth')
    m.box(5.6, 13.4, 3.4, 10.4, 14.8, 12.6, a)
    m.mirror(2.2, 12.6, 3.2, 5.8, 13.9, 12.8, b, rz=14).mirror(-0.6, 10.8, 3.4, 2.8, 12.2, 12.6, a, rz=32)
    m.box(5.8, 12.8, 1.6, 10.2, 14, 3.6, b, rx=-24).box(5.8, 12.8, 12.4, 10.2, 14, 14.4, b, rx=24)
    m.mirror(2.8, 11.8, 1.6, 5.8, 13, 3.6, a, rz=14, rx=-24).mirror(2.8, 11.8, 12.4, 5.8, 13, 14.4, a, rz=14, rx=24)
    for x, lean in ((1.6, 38), (5, 14)):
        for z in (4, 12):
            m.mirror(x + 1.2, 4, z - 0.2, x + 1.6, 12.6, z + 0.2, WHITE, rz=lean, rx=-14 if z == 4 else 14, at=(7, 4, 8))
    m.box(5.6, 1, 6, 10.4, 5.6, 10, Mat('3f6fd6', 'cloth')).box(6.2, 1.6, 5, 9.8, 4, 6, Mat('2f55aa', 'cloth'))
    m.box(7.4, 2.4, 4.7, 8.6, 3.2, 5.1, GOLD).mirror(5, 1.4, 9.6, 6, 5.4, 10.6, LEATHER)


@model('flat')
def second_chance(m):
    heart = Mat('ff3b5c', 'plain')
    m.mirror(4.2, 8, 6.4, 7.99, 11.8, 9.6, heart).box(4.2, 6.4, 6.4, 11.8, 9, 9.6, heart).box(5.4, 4.6, 6.5, 10.6, 6.6, 9.5, heart).box(6.8, 3, 6.6, 9.2, 4.8, 9.4, heart)
    m.box(5.2, 9.2, 6, 6.8, 10.8, 6.5, Mat('ffd6de', 'glow', glow=12))
    wing = Mat('fffbe6', 'cloth')
    for i, (length, y) in enumerate(((6.4, 10), (5.4, 8.2), (4.2, 6.6))):
        m.box(4.6 - length, y, 8.2, 4.8, y + 1.7, 9.2, wing, rz=-24 + i * 6, at=(4.6, y, 8.7))
        m.box(11.2, y, 8.2, 11.4 + length, y + 1.7, 9.2, wing, rz=24 - i * 6, at=(11.4, y, 8.7))
    m.hoop(8, 14.4, 8, 3.1, 0.7, 0.8, SPARK, n=10, tilt=(12, 0, 0))


@model()
def banana_peel(m):
    skin, inside = Mat('ffd52e', 'plain'), Mat('fff1b8', 'plain')
    m.box(6.6, 4.4, 6.6, 9.4, 10, 9.4, skin).box(7, 10, 7, 9, 12.4, 9, skin, rz=10).box(7.2, 12.2, 7.4, 8.8, 14, 8.8, Mat('6b4a1f', 'plain'), rz=18)
    for sx, sz in ((1, 0), (-1, 0), (0, 1), (0, -1)):
        cx, cz = 8 + sx * 3.6, 8 + sz * 3.6
        w, d = (5.4, 2.8) if sx else (2.8, 5.4)
        m.mid(cx, 5.2, cz, w, 0.8, d, skin, rz=-26 * sx, rx=26 * sz).mid(cx, 5.75, cz, w - 0.6, 0.4, d - 0.7, inside, rz=-26 * sx, rx=26 * sz)
        cx, cz = 8 + sx * 7, 8 + sz * 7
        w, d = (3, 2.4) if sx else (2.4, 3)
        m.mid(cx, 3.1, cz, w, 0.8, d, skin, rz=-52 * sx, rx=52 * sz)
    m.box(7.6, 6, 6.5, 8, 9, 6.7, Mat('b98519', 'plain')).box(9.3, 5.6, 7.4, 9.5, 8.4, 7.9, Mat('b98519', 'plain'))


@model()
def cloud_bottle(m):
    puff = Mat('ffffff', 'cloth', edge=0.4)
    m.box(5.4, 2.6, 5.8, 10.6, 5.4, 10.2, puff, glow=5).box(6.6, 5, 6.4, 9.6, 7.4, 9.6, puff, glow=5).box(4.8, 3.4, 7, 7, 5.8, 9.4, puff, glow=5)
    m.box(3.6, 1.2, 3.6, 12.4, 8.6, 12.4, GLASS).box(5, 8.6, 5, 11, 10.4, 11, GLASS).box(6.2, 10.4, 6.2, 9.8, 12.8, 9.8, GLASS)
    m.box(6, 12.4, 6, 10, 13.2, 10, ROPE).box(6.6, 13, 6.6, 9.4, 15, 9.4, Mat('b98a56', 'spots', '7d5630'))
    m.box(3.4, 0.8, 3.4, 12.6, 1.4, 12.6, IRON)
    m.box(9.6, 8, 4.6, 12, 11, 5, Mat('f1e3bd', 'plain'), rz=-12, art={'n': '.ww.\nwwww\n.bb.'})
    m.box(11, 14, 8, 14, 15.6, 10, puff, glow=5).box(12, 15, 8.4, 13.6, 16.4, 9.8, puff, glow=5)


@model('gun')
def shrink_ray(m):
    shell, glow = Mat('eef2f6', 'metal'), Mat('6dff5a', 'glow', glow=15)
    m.box(6, 6.4, 5, 10, 10.6, 14, shell).box(6.6, 7, 13.8, 9.4, 10, 15.4, DARK)
    m.box(7.1, 7.6, -2, 8.9, 9.4, 5, glow)
    for z, r in ((4, 3.4), (1.6, 2.7), (-0.6, 2.0), (-2.6, 1.5)):
        m.hoop(8, 8.5, z, r, 0.8, 0.8, Mat('2f7fe0', 'metal'), axis='z', n=8)
    m.mid(8, 8.5, -4, 1.6, 1.6, 1.6, glow, rx=45, ry=45)
    m.box(6.9, 1.6, 9.4, 9.1, 6.8, 12, DARK, rx=14).box(7.6, 4.2, 7, 8.4, 6.6, 8, RED)
    m.box(6.8, 10.6, 7, 9.2, 12.4, 11.6, GLASS).box(7.3, 10.7, 7.5, 8.7, 11.8, 11.1, glow)
    m.box(7.7, 12.2, 8.8, 8.3, 14.4, 9.4, STEEL).mid(8, 14.6, 9.1, 1.2, 1.2, 1.2, RED)
    m.mirror(5.4, 7.4, 7, 6.1, 9.6, 11, Mat('2f7fe0', 'metal'))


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


@model('gun')
def glue_gun(m):
    body, glue = Mat('3b82e6', 'plain'), Mat('ffb52e', 'glass', alpha=190, glow=6)
    m.box(6.2, 6.6, 3, 9.8, 11, 13.4, body).box(6.6, 1.4, 9, 9.4, 7, 12.6, body, rx=16).box(6, 8, 5, 10, 9, 12, Mat('ffd23d', 'plain'))
    m.box(6.8, 7.2, 0.6, 9.2, 10, 3, STEEL).box(7.3, 7.7, -1.6, 8.7, 9.3, 0.6, BRASS)
    m.box(7.4, 6, -2.6, 8.8, 9, -1.4, glue).box(7.6, 3.6, -2.4, 8.5, 6.1, -1.6, glue).box(7.2, 2, -2.8, 8.9, 3.7, -1.2, glue)
    m.box(7, 7.6, 13.4, 9, 9.6, 18, glue).box(7.4, 4.2, 6.6, 8.6, 6.6, 7.6, RED)
    m.box(6.8, 11, 6, 9.2, 12, 10, Mat('ffd23d', 'plain'), art={'u': 'kkk\nk.k\nkkk'})


@model()
def snow_globe(m):
    snow, tree = Mat('fbfdff', 'cloth', edge=0.4), Mat('2f7d4b', 'fur')
    m.disc(8, 1.6, 8, 5.8, 2.6, Mat('7a3f2a', 'wood')).disc(8, 3.1, 8, 5.2, 0.8, GOLD)
    m.box(6.4, 0.8, 1.8, 9.6, 2.2, 2.6, GOLD)
    m.disc(8, 4, 8, 4.6, 1.4, snow)
    m.box(5.2, 4.6, 8.2, 6, 6, 9, SPRUCE).box(3.6, 5.6, 6.6, 7.6, 7.2, 10.6, tree).box(4.2, 7.2, 7.2, 7, 8.8, 10, tree).box(4.9, 8.8, 7.9, 6.3, 10.4, 9.3, tree).box(5.2, 10.4, 8.2, 6, 11, 9, snow)
    m.box(8.6, 4.6, 6, 11.4, 6.8, 8.8, Mat('b5533c', 'brick')).box(8.3, 6.8, 5.7, 11.7, 7.4, 9.1, snow).box(8.9, 7.3, 6.3, 11.1, 8.2, 8.5, snow)
    m.box(9.4, 4.7, 5.8, 10.6, 6, 6.2, SPARK)
    for w, h, d in ((6, 3.6, 3.6), (3.6, 3.6, 6), (5, 5.2, 5), (3.4, 6.2, 3.4)):
        m.box(8 - w, 4, 8 - d, 8 + w, 8.4 + h * 0.9, 8 + d, GLASS, skip='d')
    for x, y, z in ((6, 11.6, 6), (10, 10.6, 9.6), (8, 9.4, 5), (4.2, 9.4, 5.2), (11, 9, 5)): m.mid(x, y, z, 0.6, 0.6, 0.6, snow, glow=10)


@model('fist')
def boxing_glove(m):
    glove, dark = Mat('e0312c', 'plain'), Mat('a81f28', 'plain')
    m.box(3.8, 4.4, -1.4, 12.2, 11.6, 5.4, glove).box(4.6, 5.2, -2.6, 11.4, 10.8, -1.2, glove).box(4.6, 11.4, -0.6, 11.4, 12.6, 4.6, glove)
    m.box(2.2, 5.6, 0.6, 4.2, 9.6, 5.2, dark, ry=-14)
    m.box(5, 5.2, 5.2, 11, 10.8, 7, WHITE).box(5, 7.4, 5.1, 11.1, 8.4, 7.1, RED)
    m.box(5.4, 9.6, -1.8, 8, 11.8, -0.4, Mat('ff8b80', 'plain'))
    for i in range(5):
        m.hoop(8, 8, 7.8 + i * 1.2, 1.9, 0.5, 0.5, IRON, axis='z', n=8, tilt=(8, 0, 0))
    m.box(4, 4, 13.6, 12, 12, 16, Mat('ffcf33', 'stripes', '2b2733'))


@model()
def lucky_block(m):
    q = '''
...kkkkkkk...
..kYYYYYYwk..
.kYwwwwwwwwk.
.kwwwkkkwwwk.
.kwwk...kwwk.
..kk...kwwwk.
......kwwwk..
.....kwwwk...
.....kwwk....
.....kwwk....
......kk.....
.....kwwk....
.....kwwk....
......kk.....'''
    m.box(1, 1, 1, 15, 15, 15, Mat('ffc21f', 'plain'), art={k: q for k in 'news'}, skip='')
    edge = Mat('d98a12', 'metal')
    for a in (0.6, 14.2):
        for b in (0.6, 14.2):
            m.box(0.6, a, b, 15.4, a + 1.2, b + 1.2, edge).box(a, 0.62, b, a + 1.2, 15.38, b + 1.2, edge).box(a, b, 0.58, a + 1.2, b + 1.2, 15.42, edge)
    for x in (0.2, 13.8):
        for y in (0.2, 13.8):
            for z in (0.2, 13.8): m.box(x, y, z, x + 2, y + 2, z + 2, Mat('fff0a0', 'metal'))
    m.box(5.5, 14.8, 5.5, 10.5, 15.4, 10.5, Mat('ffe98a', 'glow', glow=12), ry=45)


@model()
def hot_potato(m):
    skin = Mat('b9773a', 'spots', '7e4a22')
    m.box(3.4, 4, 4.4, 12.6, 10, 11.6, skin).box(2.4, 5, 5.2, 13.6, 9, 10.8, skin).box(4.4, 3.2, 5.2, 11.6, 11, 10.8, skin).box(4.6, 4.8, 3.8, 11.4, 9.2, 12.2, skin)
    m.mirror(5, 6.8, 3.4, 7.2, 9.4, 4, WHITE, art={'n': '....\n.kk.\n.kk.'}).box(6.6, 5, 3.4, 9.4, 6.4, 4, BLACK, art={'n': 'wwwww'})
    m.box(12.2, 9, 4, 13.2, 10.8, 5, Mat('6fd6ff', 'glow', glow=10), rz=20)
    for x, z, h in ((5, 7, 3), (8, 9, 4.6), (10.6, 6.6, 2.6), (7.4, 5.6, 2.4), (10, 10, 2.8)):
        m.box(x - 0.9, 10.4, z - 0.9, x + 0.9, 10.6 + h * 0.7, z + 0.9, FIRE, ry=20).box(x - 0.5, 10.6 + h * 0.7, z - 0.5, x + 0.5, 10.8 + h, z + 0.5, SPARK, ry=40)


@model()
def boombox(m):
    body = Mat('e8468f', 'plain')
    m.box(0.6, 2, 5, 15.4, 11, 11, body).box(0.4, 9.4, 4.8, 15.6, 11.2, 11.2, Mat('3a2a6b', 'plain'))
    for x in (3.9, 12.1):
        m.disc(x, 5.6, 4.9, 2.9, 0.9, DARK, axis='z').disc(x, 5.6, 4.6, 2, 0.9, Mat('8d95a6', 'metal'), axis='z').disc(x, 5.6, 4.3, 0.9, 0.9, SPARK, axis='z')
    m.box(6.6, 3, 4.4, 9.4, 6.4, 5.2, Mat('23212e', 'plain'), art={'n': '.....\nw.w.w\n.www.\n.....'})
    for i, (h, c) in enumerate(((1.4, '6be36b'), (2.2, 'ffd23d'), (1.0, '6be36b'), (1.8, 'ff5146'))): m.box(6.6 + i * 0.72, 6.8, 4.6, 7.2 + i * 0.72, 6.8 + h, 5.2, Mat(c, 'glow', glow=15))
    m.mirror(2, 11.2, 7.4, 3.2, 14, 8.6, STEEL).box(2, 13.6, 7.3, 14, 14.8, 8.7, STEEL)
    for i, c in enumerate(('5cf2ff', 'ffd23d', 'ff5146', '6be36b')): m.box(4.4 + i * 1.9, 11, 7, 5.6 + i * 1.9, 11.8, 8.4, Mat(c, 'plain'))
    m.box(13.6, 11, 9.6, 14, 17, 10, IRON, rz=-24, at=(13.8, 11, 9.8))
    m.mirror(1.6, 1.2, 6, 3.4, 2.2, 10, DARK)


@model('gun')
def leaf_blower(m):
    orange, leaf = Mat('ff7a22', 'plain'), Mat('58b13c', 'fur')
    m.box(5.4, 5.6, 7, 10.6, 11, 14.4, orange).disc(10.7, 8.2, 10.8, 2.2, 0.8, DARK, axis='x').disc(5.3, 8.2, 10.8, 2.2, 0.8, DARK, axis='x')
    m.box(6.4, 6.4, 1, 9.6, 9.6, 7.2, DARK).box(6.8, 6.8, -5, 9.2, 9.2, 1.2, STEEL).box(6.2, 6.2, -6.4, 9.8, 9.8, -4.6, orange)
    m.box(7.2, 11, 8, 8.8, 12, 9.4, DARK).box(7.2, 11, 12.4, 8.8, 12, 13.8, DARK).box(7, 12, 7.8, 9, 13.4, 14, DARK)
    m.box(6.4, 7, 14.2, 9.6, 10, 15.4, Mat('8d95a6', 'stripes', '3b3f4d'))
    for x, y, z in ((7, 10, -8.4), (10, 7.4, -10), (6.2, 6, -9), (8.6, 8.6, -12)): m.mid(x, y, z, 1.9, 0.4, 1.4, leaf, rx=x * 20, rz=y * 24)


@model()
def pinata(m):
    a, b, c = Mat('ff4f7b', 'rows', 'ffd23d'), Mat('3fc7e8', 'rows', 'ffffff'), Mat('7ed957', 'rows', 'ff8a2b')
    m.box(4.6, 5, 5, 11.4, 10.4, 9, a).box(4.6, 5, 9, 11.4, 10.4, 13.6, b)
    m.box(5.6, 9.4, 2.6, 10.4, 14, 6.4, c).box(6, 9.8, -0.6, 10, 12.6, 2.8, Mat('ffd23d', 'rows', 'ff4f7b'))
    m.mirror(5.8, 13.6, 4, 7, 17, 5.2, b, rz=-10).mirror(5.4, 11.8, 2.4, 6.4, 13.2, 3.4, BLACK)
    m.box(7.2, 13.8, 4.8, 8.8, 15.4, 7.4, Mat('a964f0', 'fur')).box(7.2, 10.4, 6.6, 8.8, 12, 9, Mat('a964f0', 'fur'))
    for z in (5.4, 11): m.mirror(4.8, 0.8, z, 7, 5.2, z + 2.2, c if z == 11 else b)
    m.box(7.2, 6.6, 13.4, 8.8, 10.2, 15.4, Mat('a964f0', 'fur'), rx=-24)
    m.box(7.8, 10.2, 9, 8.2, 18, 9.4, ROPE)


@model()
def trap_gift(m):
    paper, ribbon = Mat('3e9b57', 'spots', 'fff3ae'), Mat('e0342f', 'cloth')
    m.box(2.4, 0.6, 2.4, 13.6, 8.4, 13.6, paper).box(3, 8.4, 3, 13, 9.6, 13, Mat('1b0d24', 'plain'))
    m.box(6.8, 0.5, 2.1, 9.2, 8.5, 13.9, ribbon).box(2.1, 0.5, 6.8, 13.9, 8.5, 9.2, ribbon)
    m.mirror(4.2, 8.5, 2.9, 5.8, 9.7, 3.4, Mat('ff5a3c', 'glow', glow=15))
    for i in range(3): m.box(6.4 + i * 1.2, 8.3, 2.7, 7.3 + i * 1.2, 9.2, 3.3, WHITE)
    m.box(1.8, 9.6, 1.8, 14.2, 12.2, 14.2, paper, rx=-9, at=(8, 9.6, 14)).box(6.7, 9.6, 1.6, 9.3, 12.4, 14.3, ribbon, rx=-9, at=(8, 9.6, 14)).box(1.6, 9.6, 6.7, 14.4, 12.35, 9.3, ribbon, rx=-9, at=(8, 9.6, 14))
    m.mirror(3.8, 12.6, 7, 8, 14.8, 9, ribbon, rz=20).box(7, 12.4, 7, 9, 14.4, 9, Mat('ff6a5c', 'cloth'))


@model('flat')
def rubber_band(m):
    band = Mat('ff4f8a', 'plain')
    m.box(7, -0.4, 7, 9, 7, 9, OAK).box(6.8, 0.4, 6.8, 9.2, 4, 9.2, LEATHER)
    m.mirror(4.4, 5.4, 7, 7.6, 7.4, 9, OAK, rz=-28).mirror(2.8, 7, 7, 4.8, 14, 9, OAK, rz=6)
    m.mirror(2, 12, 6.6, 4.8, 13.4, 9.4, band)
    m.box(3.4, 12.2, 4.4, 8, 13.2, 5, band, ry=32, at=(3.4, 12.7, 6.6)).box(8, 12.2, 4.4, 12.6, 13.2, 5, band, ry=-32, at=(12.6, 12.7, 6.6))
    m.box(6.6, 11.4, 2, 9.4, 14, 3.4, LEATHER).mid(8, 12.7, 4, 1.8, 1.8, 1.8, Mat('8b8f96', 'stone'), ry=30)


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


@model('flat')
def rope_ladder(m):
    for x in (3, 11.6):
        m.box(x, 0, 7.3, x + 1.4, 16, 8.7, ROPE)
    for i in range(4):
        m.box(2, 1.6 + 4 * i, 7, 14, 3.2 + 4 * i, 9, OAK)
    m.box(2.4, 14.6, 6.4, 5, 16.6, 9.6, IRON).box(11, 14.6, 6.4, 13.6, 16.6, 9.6, IRON)


@model('flat')
def soap_bubble(m):
    soap = Mat('9fe8ff', 'glass', alpha=70)
    m.hoop(8, 11, 8, 4.4, 1.1, 1.1, Mat('ff6fae', 'plain'), axis='z', n=12)
    m.box(7.3, -1, 7.3, 8.7, 7, 8.7, Mat('ff6fae', 'plain')).box(6.9, 1, 6.9, 9.1, 2.2, 9.1, WHITE)
    m.disc(8, 11, 8, 3.8, 0.4, soap, axis='z')
    m.ball(13.4, 14.4, 5.6, 1.9, soap).ball(2.8, 7.4, 5, 1.3, soap)


@model()
def duplicator(m):
    m.box(2, 1, 3, 14, 7, 13, Mat('d8d2c4', 'plain')).box(2.6, 7, 3.6, 13.4, 8.2, 12.4, DARK)
    m.box(3.4, 8.2, 4.4, 12.6, 8.8, 11.6, GLASS).box(3.8, 8.1, 5.6, 12.2, 8.5, 6.8, Mat('8dff9a', 'glow', glow=15))
    m.box(1.6, 8.4, 11.8, 14.4, 10, 13.4, Mat('b9b3a4', 'plain')).box(3, 2.4, 2.2, 13, 3.2, 3, DARK)
    m.box(4, 2.6, -1, 12, 3, 3, WHITE, art={'u': 'gggg..\n......\nggg...\n......\ngggg..'})
    m.box(10.4, 4.6, 2.6, 12.6, 6, 3, Mat('53d15a', 'glow', glow=10)).box(3.4, 4.6, 2.6, 7.6, 6, 3, BLACK)


@model()
def rescue_net(m):
    slime = Mat('8ed672', 'glass', alpha=150)
    m.box(2, 7, 2, 14, 8.4, 14, slime)
    for a in (0.6, 13.4):
        m.box(a, 6.6, 0.6, a + 2, 9, 15.4, OAK).box(2.6, 6.6, a, 13.4, 9, a + 2, OAK)
    for x in (0.8, 13.6):
        for z in (0.8, 13.6): m.box(x, 9, z, x + 1.6, 15, z + 1.6, ROPE)
    for i in range(3): m.box(4.4 + 3 * i, 8.4, 2.6, 5 + 3 * i, 8.8, 13.4, ROPE).box(2.6, 8.4, 4.4 + 3 * i, 13.4, 8.8, 5 + 3 * i, ROPE)


@model()
def smoke_bomb(m):
    m.ball(8, 7, 8, 4.8, Mat('4a4e59', 'plain'))
    m.hoop(8, 7, 8, 5.2, 1.4, 0.8, Mat('c9ced8', 'plain'), n=12)
    m.box(6.8, 11.2, 6.8, 9.2, 13, 9.2, STEEL).box(7.5, 13, 7.5, 8.5, 15.4, 8.5, ROPE, rz=-16)
    m.mid(8.6, 16, 8, 1.6, 1.6, 1.6, FIRE, rx=30, rz=30)


@model()
def pumpkin_bomb(m):
    skin = Mat('e08426', 'rows', 'c96f1b', edge=0.4)
    face = """
................
..kk........kk..
..kkk......kkk..
..kkkk....kkkk..
................
.......kk.......
................
.k............k.
.kkk.kkkkkk.kkk.
..kkkkk..kkkkk..
...kkk....kkk..."""
    m.box(2.5, 1, 2.5, 13.5, 11, 13.5, skin, art={'n': face})
    m.box(2, 2.4, 4.4, 14, 9.6, 11.6, skin).box(4.4, 2.4, 2, 11.6, 9.6, 14, skin, skip='n')
    m.box(7, 11, 7, 9, 13.6, 9, Mat('5e7f36', 'wood'), rz=10).mid(8.8, 14.2, 8, 1.4, 1.4, 1.4, FIRE, rx=30, rz=30)


@model()
def lunchbox(m):
    m.box(1.6, 2, 4, 14.4, 9, 12, Mat('d23a35', 'plain')).box(1.6, 9.3, 4, 14.4, 11.6, 12, Mat('e4574f', 'plain'))
    m.box(1.8, 9, 4.2, 14.2, 9.3, 11.8, IRON).box(6.8, 8, 3.4, 9.2, 10.4, 4.2, GOLD)
    m.box(4.6, 11.6, 7.4, 5.8, 14, 8.6, STEEL).box(10.2, 11.6, 7.4, 11.4, 14, 8.6, STEEL).box(4.6, 13.4, 7.2, 11.4, 14.8, 8.8, STEEL)
    m.box(4, 3.4, 3.8, 6.6, 6.6, 4, WHITE, art={'n': '.rr.r\nrrrrr\n.rrr.\n..r..'})


@model()
def spring_boots(m):
    boot, trim = Mat('3f9e4d', 'plain'), Mat('f4f1e6', 'plain')
    for s, y in ((0, 0), (8.2, 0.8)):
        m.box(0.8 + s, 6 + y, 7, 6.6 + s, 14 + y, 12.6, boot).box(0.8 + s, 6 + y, 2.4, 6.6 + s, 9.6 + y, 7, boot)
        m.box(0.4 + s, 13.4 + y, 6.6, 7 + s, 15 + y, 13, trim).box(0.6 + s, 5 + y, 1.8, 6.8 + s, 6.2 + y, 12.8, DARK)
        for z in (4, 10.4):
            for k in range(3): m.box(2 + s + (k % 2) * 0.5, 0.6 + 1.5 * k + y, z - 1.4, 5 + s + (k % 2) * 0.5, 1.4 + 1.5 * k + y, z + 1.4, IRON, rz=(-8, 8, -8)[k])
        m.box(0.8 + s, -0.2 + y, 1.8, 6.6 + s, 0.8 + y, 12.8, RED)


@model()
def firecracker(m):
    for i in range(4):
        side = -1 if i % 2 else 1
        m.box(8 + side * 1 - 1.4 + side * 1.6, 1.4 + 3 * i, 6.6, 8 + side * 1 + 1.4 + side * 1.6, 5.4 + 3 * i, 9.4, (RED, GOLD)[i % 2], rz=side * -34)
        m.box(8 + side * 2.6 - 0.4, 5 + 3 * i, 7.4, 8 + side * 2.6 + 0.6, 6.4 + 3 * i, 8.6, WHITE, rz=side * -34)
    m.box(7.5, 1, 7.5, 8.5, 15.6, 8.5, ROPE).mid(8, 16.2, 8, 1.8, 1.8, 1.8, SPARK, rx=30, rz=30)


@model()
def bee_jar(m):
    m.box(3, 0.6, 3, 13, 12, 13, Mat('dff4ff', 'glass', alpha=46)).box(4, 12, 4, 12, 13, 12, Mat('dff4ff', 'glass', alpha=60)).box(3.4, 13, 3.4, 12.6, 15, 12.6, BIRCH)
    m.box(3.6, 0.9, 3.6, 12.4, 2.6, 12.4, Mat('f0a72c', 'plain'))
    for x, y, z, ry in ((5.8, 5, 6, 30), (9.6, 8.4, 9, -50), (9.8, 4.6, 5.4, 160)):
        m.mid(x, y, z, 2.6, 2.4, 3.6, Mat('f2c530', 'rows', '2b2440', edge=0), ry=ry).mid(x, y + 1.7, z, 3.8, 0.3, 1.6, GLASS, ry=ry)


@model('gun')
def ram_horn(m):
    horn, dark = Mat('d9cba4', 'rows', 'c2ae7f'), Mat('6e5a3a', 'plain')
    for i, (y, z, w, r) in enumerate(((8, 1, 5, 0), (8.2, 4.4, 4.2, 10), (9, 7.6, 3.4, 26), (10.8, 10.2, 2.6, 48), (13, 11.8, 1.9, 72))):
        m.mid(8, y, z, w, w, 4.2, horn, rx=-r)
    m.mid(8, 8, -1.4, 6, 6, 1, dark).mid(8, 8, -2, 3.8, 3.8, 0.4, BLACK).mid(8, 14.8, 12, 1.2, 1.2, 1.6, GOLD, rx=-80)


@model()
def block_printer(m):
    m.box(1.6, 0.6, 2.6, 14.4, 8, 13.4, Mat('b7793f', 'metal')).box(1, 0, 2, 15, 1.2, 14, DARK)
    m.box(3, 8, 4, 13, 9.4, 12, STEEL).box(4.6, 9.4, 5, 11.4, 10, 11, BLACK)
    m.box(5.4, 10, 5.4, 10.6, 14.6, 10.6, Mat('b0563c', 'brick'))
    m.box(3.4, 2.6, 2.2, 8.4, 6, 2.6, BLACK, art={'n': '.e.ee.e.\n........\n.eee.ee.'}, glow=8)
    m.mid(11.4, 5, 2.4, 2.2, 2.2, 0.8, RED).box(14.4, 4, 6, 15.4, 5, 9, IRON).box(15.4, 4, 8, 16.6, 7.4, 9, IRON)


@model()
def snowman(m):
    snow = Mat('f6fbff', 'spots', 'dbe9f5')
    m.box(2.6, 0, 2.6, 13.4, 7, 13.4, snow).box(3.8, 7, 3.8, 12.2, 11.6, 12.2, snow)
    face = """
...kk......kk...
...kk......kk...
................
................
..k..........k..
...kk.k..k.kk..."""
    m.box(4.8, 11.6, 4.8, 11.2, 16.6, 11.2, snow, art={'n': face})
    m.box(7.3, 13.4, 2, 8.7, 14.6, 4.8, Mat('ff8a2b', 'plain')).box(4.4, 11, 4.4, 11.6, 12.2, 11.6, RED).box(9, 7.6, 3.2, 10.8, 11, 4, RED)
    m.box(4, 16.6, 4, 12, 17.4, 12, BLACK).box(5.4, 17.4, 5.4, 10.6, 19, 10.6, BLACK).box(5.2, 17.4, 5.2, 10.8, 18, 10.8, GOLD)
    m.box(12, 8.6, 7.5, 17, 9.4, 8.3, SPRUCE, rz=26).box(-1, 8.6, 7.5, 4, 9.4, 8.3, SPRUCE, rz=-26)


@model()
def water_balloon(m):
    skin = Mat('3f8df0', 'plain')
    m.ball(8, 7.6, 8, 5.4, skin).mid(8, 13, 8, 3, 1.6, 3, skin).mid(8, 14.4, 8, 1.4, 1.4, 1.4, Mat('2a63b8', 'plain')).mid(8, 15.4, 8, 2.6, 0.9, 2.6, skin)
    m.box(4.8, 8.6, 2.2, 7, 11.4, 2.8, Mat('d6ecff', 'plain', edge=0))
