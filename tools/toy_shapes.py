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


@model()
def gravity_orb(m):
    core, ring = Mat('8a4dff', 'glow', glow=13), Mat('3b2a63', 'metal')
    m.ball(8, 8, 8, 3.6, core)
    m.hoop(8, 8, 8, 6.4, 1.3, 0.8, ring, tilt=(28, 0, 18), n=12)
    m.hoop(8, 8, 8, 5.2, 0.9, 0.6, GOLD, tilt=(-52, 0, -24), n=12)
    for x, y, z in ((2.6, 11.6, 5), (13.4, 4.4, 11), (11.6, 13, 9.4)):
        m.mid(x, y, z, 1.6, 1.6, 1.6, Mat('77c86b', 'spots', '8a5a34'), rx=30, rz=25)
    m.mid(8, 14.2, 8, 0.7, 2, 0.7, core).mid(8, 1.8, 8, 0.7, 2, 0.7, core)


@model()
def swap_pearl(m):
    left, right = Mat('1fc7b0', 'plain'), Mat('e2459b', 'plain')
    for w, h, d in ((5, .6, .6), (3, 1, .6), (3, .6, 1), (4.3, .86, .42), (4.3, .42, .86), (2.1, .86, .86)):
        m.box(8 - w, 8 - 5 * h, 8 - 5 * d, 8, 8 + 5 * h, 8 + 5 * d, left, skip='e')
        m.box(8, 8 - 5 * h, 8 - 5 * d, 8 + w, 8 + 5 * h, 8 + 5 * d, right, skip='w')
    eye = '''
..wwww..
.wkkkkw.
wkkYYkkw
.wkkkkw.
..wwww..'''
    m.box(5.4, 6.2, 2.7, 10.6, 9.8, 3.05, BLACK, art={'n': eye}, glow=8)
    for turned in (0, 180):
        m.hoop(8, 8, 8, 7, 1.2, 0.8, SPARK, part=(0, 1, 2), n=8, start=turned, tilt=(0, 0, 14))
        s = 1 if turned == 0 else -1
        m.mid(8 - s * 7.2, 8 - 1.7, 8 - s * 0.6, 1, 2.8, 2.8, SPARK, rx=45)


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
def pocket_black_hole(m):
    m.ball(8, 8, 8, 3.7, Mat('07050f', 'plain', edge=0))
    for r, mat, wide, n in ((5, 'ffe9b0', 0.5, 12), (6.2, 'ff9a3c', 0.45, 12), (7.4, 'c2388f', 0.4, 14), (8.5, '5b2ea8', 0.35, 16)):
        m.hoop(8, 8, 8, r, wide, 1.0, Mat(mat, 'glow', glow=15), tilt=(-20, 0, 12), n=n, start=r * 9)
    m.hoop(8, 8, 8.2, 4.3, 0.5, 0.4, Mat('ffd890', 'glow', glow=15), axis='z', n=12)
    for x, y, z in ((2, 12, 4), (14, 13, 11), (13, 2.6, 4), (3.4, 3, 12)):
        m.mid(x, y, z, 0.9, 0.9, 0.9, Mat('d7b3ff', 'glow', glow=15), rx=40, rz=40)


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
def rocket_boots(m):
    boot, trim = Mat('d8413a', 'plain'), Mat('f4f1e6', 'plain')
    for s, y in ((0, 0), (8.2, 0.8)):
        m.box(0.8 + s, 4 + y, 7, 6.6 + s, 13 + y, 12.6, boot)
        m.box(0.8 + s, 4 + y, 2.4, 6.6 + s, 8 + y, 7, boot).box(1.2 + s, 4.2 + y, 1.4, 6.2 + s, 7 + y, 2.4, IRON)
        m.box(0.4 + s, 12.2 + y, 6.6, 7 + s, 14 + y, 13, trim)
        m.box(0.6 + s, 3 + y, 1.8, 6.8 + s, 4.2 + y, 12.8, DARK)
        m.box(3 + s, 8 + y, 6.4, 4.4 + s, 12 + y, 7, SPARK)
        out = 0.4 if s == 0 else 5.6
        m.box(out + s - 0.6, 8 + y, 8, out + s + 2, 11 + y, 11.6, GOLD, rz=0)
        m.box(1.8 + s, 1.6 + y, 8.6, 5.6 + s, 3.2 + y, 12, STEEL)
        m.box(2.2 + s, 0 + y, 9, 5.2 + s, 1.7 + y, 11.6, FIRE).box(2.9 + s, -1.8 + y, 9.6, 4.5 + s, 0.2 + y, 11, SPARK)
        m.box(2.4 + s, 6 + y, 12.4, 5 + s, 12 + y, 14.6, IRON).box(2.9 + s, 4.6 + y, 12.9, 4.5 + s, 6 + y, 14.2, FIRE)


@model('fist')
def magnet_glove(m):
    m.box(4.4, 4.6, 5, 11.6, 11, 13, LEATHER)
    m.box(3.8, 4, 12.4, 12.2, 11.6, 14.4, BRASS).box(4.6, 4.8, 14.2, 11.4, 10.8, 16.4, Mat('6d3f22', 'cloth'))
    for i in range(4):
        m.box(4.5 + 1.8 * i, 9.2, 2.6, 6 + 1.8 * i, 11.2, 5.4, LEATHER, rx=18)
    m.box(2.6, 5.4, 6, 4.6, 7.6, 10.4, LEATHER, ry=-20)
    red, pole = Mat('e0342f', 'metal'), Mat('eef1f5', 'metal')
    m.box(3.4, 5.6, 1.4, 12.6, 8.4, 4, red)
    m.mirror(3.4, 5.6, -2, 6, 8.4, 1.6, red).mirror(3.4, 5.6, -4.4, 6, 8.4, -2, pole)
    m.box(7.4, 6.6, -4.6, 8.6, 7.4, -2.2, Mat('6fe8ff', 'glow', glow=15), rx=20).box(6.4, 6.8, -3.8, 9.6, 7.3, -3.2, Mat('6fe8ff', 'glow', glow=15), rz=22)
    m.box(6.6, 11, 7.6, 9.4, 11.8, 10.4, Mat('6fe8ff', 'glow', glow=12))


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
def inventory_grenade(m):
    chest = Mat('a8722f', 'wood')
    m.ball(8, 6.6, 8, 5, chest)
    m.hoop(8, 6.6, 8, 4.6, 1.2, 1, DARK, n=8).hoop(8, 6.6, 8, 4.6, 1, 1, DARK, axis='x', n=8)
    m.box(6.8, 5.6, 2.2, 9.2, 8.6, 3.6, IRON, art={'n': '....\n.kk.\n.kk.\n..k.\n..k.'})
    m.box(6.4, 11.2, 6.4, 9.6, 13.4, 9.6, STEEL).box(6.9, 13.2, 6.9, 9.1, 14.2, 9.1, DARK)
    m.box(9.4, 9, 7.2, 10.4, 14.6, 8.8, IRON, rz=24)
    m.hoop(5, 13.4, 8, 1.7, 0.5, 0.5, GOLD, axis='z', n=8)
    m.box(11.4, 11.4, 5, 13.4, 13.4, 7, Mat('5ce0d8', 'plain'), rx=30, rz=30).box(2.6, 10.6, 9, 4.2, 12.2, 10.6, Mat('e45b4f', 'plain'), rx=20, rz=50)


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
def block_eater(m):
    body, dark = Mat('8f55d6', 'fur'), Mat('2a1038', 'plain')
    m.box(2.6, 7.4, 2.6, 13.4, 13.6, 13.4, body)
    m.box(2.6, 2, 3.4, 13.4, 5, 13.4, body)
    m.box(3.4, 4.6, 4, 12.6, 7.6, 12.8, dark).box(5, 4.9, 3.4, 11, 5.6, 9, Mat('ff6f8b', 'plain'))
    for i in range(5):
        m.box(2.8 + 2.1 * i, 5.8, 2.7, 4.6 + 2.1 * i, 7.6, 3.6, WHITE).box(3.6 + 2 * i, 4.6, 3.5, 5 + 2 * i, 6.2, 4.3, WHITE)
    m.mirror(3.6, 10, 1.8, 7.2, 14.2, 4.4, WHITE, art={'n': '.....\n..kkk\n..kwk\n..kkk'})
    m.mirror(2.8, 14, 1.4, 7.4, 15, 4.6, Mat('6a35ab', 'fur'), rz=-12)
    m.mirror(3.4, 0.4, 4, 6.6, 2.2, 8.6, Mat('f2a43a', 'plain')).mirror(1, 13, 8, 4, 16, 9.4, Mat('f2d9a0', 'plain'), rz=24)
    m.box(6.8, 13.4, 9, 9.2, 15, 12, body).box(7.2, 5, 13, 8.8, 8, 15.2, body)
    m.box(9, 6, 3.8, 11.6, 8, 6, Mat('8b8f96', 'stone'), rz=20, ry=20)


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
def dimension_door(m):
    frame = Mat('3a2f5e', 'brick')
    m.box(2.6, 0.6, 6.6, 4.4, 15, 9.4, frame).box(11.6, 0.6, 6.6, 13.4, 15, 9.4, frame).box(2.2, 14.2, 6.2, 13.8, 16, 9.8, frame).box(2.2, -0.2, 6.2, 13.8, 0.9, 9.8, frame)
    m.box(4.4, 0.9, 7.6, 11.6, 14.2, 8.4, Mat('7b2ff0', 'swirl', '29d8e8', glow=15))
    door = Mat('8c5a2f', 'wood')
    m.box(4.4, 0.9, 6.2, 11.4, 14.2, 7.2, door, ry=62, at=(4.4, 7, 6.8), art={'n': 'NNNNNNNNN\nN.......N\nN.......N\nN.......N\nNNNNNNNNN\n.........\n.........\nNNNNNNNNN\nN.......N\nN.......N\nN.......N\nNNNNNNNNN'})
    m.box(6.9, 14.9, 5.8, 9.1, 16.8, 6.6, SPARK, rz=45)
    for x, y in ((1.2, 5), (15, 9), (1, 12.4), (14.8, 2.4)):
        m.mid(x, y, 8, 0.9, 0.9, 0.9, Mat('9f6bff', 'glow', glow=15), rz=45)


@model('fist')
def midas_touch(m):
    m.box(4.4, 4.6, 5, 11.6, 11, 12.4, GOLD).box(3.6, 3.8, 12, 12.4, 11.8, 16, GOLD).box(3.2, 3.4, 15, 12.8, 12.2, 16.4, BRASS)
    for i in range(4):
        m.box(4.4 + 1.85 * i, 8, 1.4, 6 + 1.85 * i, 10.6, 5.2, GOLD).box(4.5 + 1.85 * i, 6.4, 0.2, 5.9 + 1.85 * i, 9.6, 2, BRASS)
    m.box(2.4, 5.2, 4.6, 4.6, 7.6, 10, GOLD, ry=-18)
    m.box(6.4, 10.8, 7, 9.6, 12.2, 10.2, Mat('ff3d4f', 'glow', glow=13), ry=45)
    for x, y, z in ((5, 3.2, 2), (9, 2, 5), (11.6, 3, 1)):
        m.disc(x, y, z, 1.4, 0.6, SPARK, axis='x', start=10)
    m.mirror(3.4, 6.6, 13, 3.8, 9, 15, Mat('ff3d4f', 'glow', glow=10))


@model()
def tnt_delivery(m):
    m.box(4.4, 1.4, 4.4, 11.6, 7.4, 11.6, Mat('d8352c', 'plain'), art={'*': '''
wwwwwwwwwwwwww
wwwwwwwwwwwwww
wkkkwkwkwkkkww
wwkwwkkkwwkwww
wwkwwkwkwwkwww
wwwwwwwwwwwwww'''})
    m.box(4.2, 8.4, 4.2, 11.8, 11, 11.8, Mat('e9ecf2', 'metal')).box(5.6, 11, 5.6, 10.4, 12, 10.4, STEEL)
    m.mirror(5, 6, 4, 5.6, 8.8, 12, DARK)
    for x in (2.2, 13.8):
        for z in (2.2, 13.8):
            m.mid((x + 8) / 2, 10, (z + 8) / 2, 8, 0.9, 1.1, STEEL, ry=-45 if (x < 8) == (z < 8) else 45)
            m.mid(x, 10.6, z, 1.6, 2.2, 1.6, DARK).mid(x, 12, z, 6.2, 0.3, 0.9, Mat('dfe8f5', 'plain', alpha=190), ry=20 + x * 3 + z * 5).mid(x, 12.05, z, 0.9, 0.3, 6.2, Mat('dfe8f5', 'plain', alpha=190), ry=20 + x * 3 + z * 5)
    m.box(7, 8.9, 3.4, 9, 10.6, 4.4, Mat('ff4040', 'glow', glow=15)).box(7.6, 12, 7.6, 8.4, 14, 8.4, DARK).mid(8, 14.2, 8, 1.2, 1.2, 1.2, Mat('6be36b', 'glow', glow=15))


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
def chicken_taxi(m):
    taxi, band = Mat('ffc91f', 'plain'), Mat('f5f5f0', 'checks', '17151f')
    m.box(4, 3.6, 4.4, 12, 10, 13, taxi).box(3.9, 5.6, 4.3, 12.1, 7.6, 13.1, band)
    m.mirror(2.8, 5, 6, 4, 9.4, 12, WHITE)
    m.box(5.2, 9, 0.8, 10.8, 14, 5, taxi)
    m.mirror(5.1, 11.4, 0.6, 6.7, 13, 2.2, WHITE, art={'n': 'kk\nkk'})
    m.box(6.2, 9.8, -1.4, 9.8, 11.4, 1, Mat('ff8a2b', 'plain')).box(7, 8, -0.4, 9, 9.8, 1, RED)
    m.box(5.8, 14, 1.6, 10.2, 16, 4, Mat('fff3b0', 'glow', glow=12), art={'n': 'kkkkkkk\n.k.k.k.\n.k..k..', 's': 'kkkkkkk\n.k.k.k.\n.k..k..'})
    m.box(6.4, 9.4, 12.4, 9.6, 12.4, 14.4, taxi, rx=20)
    m.mirror(5.6, 0.6, 8, 6.8, 3.8, 9, Mat('ff8a2b', 'plain')).mirror(4.8, 0, 6.6, 7.4, 0.8, 9.2, Mat('ff8a2b', 'plain'))
    m.box(5, 10, 6.4, 11, 11, 11.4, Mat('a5332c', 'cloth')).mirror(4.4, 7.8, 3.8, 5.8, 9, 4.6, SPARK)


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


@model('gun')
def harpoon(m):
    m.box(6.8, 6.8, 2, 9.2, 9.4, 14, SPRUCE).box(6.4, 6.4, 1, 9.6, 9.8, 3, BRASS)
    m.box(7.5, 9.4, -4, 8.5, 10.4, 11, IRON)
    m.box(7.2, 9.1, -7, 8.8, 10.7, -4, STEEL, rz=45).box(7.6, 9.4, -9.4, 8.4, 10.4, -6.8, IRON, rz=45)
    m.mirror(5.4, 9.5, -5, 7.4, 10.3, -4, STEEL, ry=-40)
    m.mirror(1.2, 7.6, 1.6, 6.6, 8.8, 3, OAK, ry=-18).mirror(0.6, 7.4, 2.6, 1.8, 9, 4.2, BRASS)
    m.disc(8, 4.8, 6.6, 2.6, 2.6, ROPE, axis='x').disc(8, 4.8, 6.6, 3, 0.6, OAK, axis='x')
    m.box(7.1, 1.6, 10.4, 8.9, 7, 12.8, SPRUCE, rx=14).box(7.3, 5.6, 13.4, 8.7, 9.4, 17, SPRUCE)
    m.box(7.7, 4.6, 8.6, 8.3, 6.8, 9.2, STEEL)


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


@model('gun')
def long_fingers(m):
    hand = Mat('f0b58a', 'plain')
    for i in range(4):
        z = 10 - i * 4
        m.box(7.6, 7.6, z - 2.6, 8.4, 8.6, z + 2.6, IRON, rx=38).box(8.4, 7.6, z - 2.6, 9.1, 8.6, z + 2.6, STEEL, rx=-38)
        m.box(7.3, 7.7, z - 0.4, 9.4, 8.5, z + 0.4, GOLD)
    m.box(6.8, 6.2, -6.6, 9.8, 10, -4, WHITE)
    for i in range(4): m.box(5.9 + 1.25 * i, 8.6, -10.4, 6.9 + 1.25 * i, 9.6, -6.4, WHITE, rx=-10 - 4 * i)
    m.box(5.2, 6.6, -8.2, 6.4, 7.8, -5.4, WHITE, ry=-28)
    m.box(6.6, 6, -4.2, 10, 10.2, -3.2, Mat('3b82e6', 'plain'))
    m.mirror(5, 2, 12, 7, 8.6, 14, Mat('e0503a', 'plain'), rz=-12).box(6.6, 7, 11.6, 10, 9.2, 14, DARK)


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
def piano_remote(m):
    lack = Mat('1a1822', 'mirror')
    m.box(1.4, 5, 3.6, 14.6, 8, 15, lack).box(1.4, 5, 1, 14.6, 6.2, 3.8, lack)
    m.box(2.2, 6.2, 1.2, 13.8, 7, 3.8, Mat('fbf8ee', 'stripes', 'e3dfd0'))
    for i in (0, 1, 3, 4, 5, 7): m.box(3 + i * 1.4, 7, 2.2, 3.8 + i * 1.4, 7.5, 3.8, BLACK)
    m.mirror(1.2, 5, 0.8, 2.3, 8, 3.8, lack)
    m.box(1.4, 8, 14, 14.6, 8.8, 15, lack)
    m.box(1.2, 8.2, 5.4, 1.9, 17, 15, lack, rz=-34, at=(1.4, 8.2, 10))
    m.box(2.2, 7.9, 5.4, 13.8, 8.1, 14.2, Mat('c98f2e', 'stripes', 'f0c765'))
    m.box(9, 8, 9, 9.4, 14, 9.4, OAK, rz=30)
    m.box(4, 8, 4, 12, 10.6, 4.6, lack, rx=-14).box(5.4, 8.4, 3.4, 10.6, 11.2, 3.8, WHITE, rx=-14, art={'n': 'k.kk.k.k\nkkkkkkkk\n.k..k.kk'})
    for x, z in ((2, 3.2), (12.4, 3.2), (7.2, 13)): m.box(x, 0.4, z, x + 1.6, 5, z + 1.6, lack).box(x + 0.1, 0, z + 0.1, x + 1.5, 0.6, z + 1.5, GOLD)
    m.box(12.6, 8, 12.4, 14, 9, 13.8, Mat('ff3a3a', 'glow', glow=15)).box(13, 8.6, 9.4, 13.4, 15, 9.8, STEEL).mid(13.2, 15.2, 9.6, 1.1, 1.1, 1.1, RED)


@model('flat')
def voodoo_doll(m):
    cloth = Mat('c9a878', 'burlap')
    m.box(4.2, 9, 5.4, 11.8, 15.4, 10.6, cloth, art={'n': '''
.............
.k.k.....kkk.
..k......kwk.
.k.k.....kkk.
.............
..R.R.R.R.R..
.RRRRRRRRRRR.
..R.R.R.R.R..'''})
    m.box(5.4, 3.4, 6, 10.6, 9, 10, cloth, art={'n': '..........\n..rr..rr..\n.rrrrrrrr.\n..rrrrrr..\n...rrrr...\n....rr....'})
    m.mirror(1.6, 6.6, 6.8, 5.6, 8.8, 9.2, cloth, rz=22).mirror(5.2, 0.2, 6.6, 7.4, 3.8, 9.4, cloth, rz=-6)
    for x, y, rz, c in ((10.4, 12, -40, 'ff4a4a'), (4.6, 6.8, 50, '4fd6ff'), (9.6, 6, -65, 'ffd23d')):
        m.mid(x, y + 1.6, 4.6, 0.4, 5.4, 0.4, IRON, rz=rz, rx=-24).mid(x - (3 if rz > 0 else -3) * 0.7, y + 3.4, 3.6, 1.4, 1.4, 1.4, Mat(c, 'plain'))
    for i in range(4): m.box(5 + i * 1.6, 15, 7, 5.6 + i * 1.6, 17.2 - (i % 2), 8.4, Mat('6b3f8e', 'cloth'), rz=(-14, 6, -6, 14)[i])


@model()
def pillar_saw(m):
    m.disc(8, 8, 8, 6.6, 0.9, IRON)
    m.hoop(8, 8, 8, 7.2, 0.8, 2.4, STEEL, n=16)
    for i in range(16):
        a = math.pi * 2 * i / 16
        m.mid(8 + 8.3 * math.sin(a), 8, 8 + 8.3 * math.cos(a), 1.7, 0.7, 1.7, IRON, ry=360 / 16 * i + 45 + 14)
    m.disc(8, 8.5, 8, 3.2, 1.6, Mat('e0362f', 'metal')).disc(8, 9.4, 8, 1.6, 1.4, GOLD).disc(8, 7.2, 8, 2.6, 1.4, DARK)
    for x, z in ((8, 3.6), (8, 12.4), (3.6, 8), (12.4, 8)): m.mid(x, 8.5, z, 1.3, 0.4, 1.3, FIRE, ry=45)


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


@model('flat')
def lasso(m):
    m.hoop(8, 10.6, 8, 5, 1.1, 1.1, ROPE, axis='z', n=12)
    m.hoop(8, 10.6, 8.2, 3.9, 0.8, 0.8, ROPE, axis='z', n=12, tilt=(10, 12, 0))
    m.box(7, 4.6, 7, 9, 7, 9, Mat('a57f42', 'diagonal', '7d5c2c')).box(7.4, -0.4, 7.4, 8.6, 5, 8.6, ROPE)
    m.box(7, 0.6, 7, 9, 3.6, 9, LEATHER).hoop(10.2, 1.8, 8, 1.7, 0.8, 0.8, ROPE, axis='z', n=8)
    m.mid(3, 14.2, 8, 1.5, 1.5, 1.5, SPARK, rz=45).mid(13.4, 13.4, 8, 1.1, 1.1, 1.1, SPARK, rz=45)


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
def storm_cloud(m):
    dark, light = Mat('4b5163', 'cloth', edge=0.5), Mat('6c7388', 'cloth', edge=0.5)
    m.box(1, 7, 4, 15, 11.4, 12, dark).box(3, 10, 5, 9, 14, 11.6, light).box(8, 10, 4.4, 13, 12.8, 10.8, light).box(-0.4, 7.8, 5.4, 2, 10.4, 10.4, dark).box(14, 7.6, 5.4, 16.4, 10, 10.6, dark)
    m.box(3.4, 7.4, 2.8, 10, 10.4, 5, light).box(5, 6.4, 5, 12, 7.4, 11, dark)
    bolt = Mat('fff04a', 'glow', glow=15)
    m.box(8, 3.6, 6.4, 10.2, 7, 7.6, bolt, rz=-20).box(6.6, 2.8, 6.4, 9.4, 4.4, 7.6, bolt).box(6, -0.6, 6.4, 7.6, 3.4, 7.6, bolt, rz=-20)
    for x, z in ((3, 5), (4.4, 9), (12, 9.6), (13.2, 5.6)): m.box(x, 3 + x % 2, z, x + 0.5, 5.4 + x % 2, z + 0.5, Mat('6fc3ff', 'glow', glow=8))
    m.mirror(3.6, 8.4, 2.5, 5.4, 9.4, 3, bolt, rz=-16)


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


@model()
def vanishing_ink(m):
    ink = Mat('8c4dff', 'swirl', '3a1c7a', glow=8)
    m.box(4, 1.6, 4, 12, 6, 12, ink).box(3.4, 0.8, 3.4, 12.6, 8, 12.6, GLASS).box(5, 8, 5, 11, 9.4, 11, GLASS).box(5.6, 9.2, 5.6, 10.4, 10.6, 10.4, BRASS)
    m.box(4.6, 2, 3.1, 11.4, 6.8, 3.4, Mat('f4e6c0', 'plain'), art={'n': '.....r.....\n..kkkkkrk..\n.k..kkr..k.\nk..kkrkk..k\n.k..rkk..k.\n..krkkkkk..\n..r........'})
    feather = Mat('f4f7ff', 'cloth')
    m.box(7.7, 9, 7.7, 8.3, 17.4, 8.3, IRON, rz=-16, at=(8, 9, 8)).box(8.2, 12, 7.8, 10.4, 17.6, 8.2, feather, rz=-16, at=(8, 9, 8)).box(6.2, 12.8, 7.8, 7.8, 16.6, 8.2, feather, rz=-16, at=(8, 9, 8))
    for x, y in ((2, 11), (4.6, 13.6), (3, 15.6)): m.mid(x, y, 8, 1.1, 1.1, 1.1, Mat('b58aff', 'glass', alpha=120), rz=45)


@model('flat')
def reverse_card(m):
    art = '''
................
.......yy.......
......yyyyyy....
.....yyyyyyyy...
......yyyyyyyy..
.......yy..yyy..
............yy..
................
................
..cc............
..ccc..cc.......
..cccccccc......
...cccccccc.....
....cccccc......
.......cc.......
................'''
    m.box(3, 1, 7.4, 13, 15, 8.6, Mat('f6f2e4', 'plain'))
    m.box(3.8, 1.8, 7.1, 12.2, 14.2, 7.5, Mat('2a1f4a', 'plain'), art={'n': art}, glow=9).box(3.8, 1.8, 8.5, 12.2, 14.2, 8.9, Mat('2a1f4a', 'diagonal', 'd9a62e'))
    for x, y in ((3, 1), (11.6, 1), (3, 13.6), (11.6, 13.6)): m.box(x - 0.3, y - 0.3, 7, x + 1.7, y + 1.7, 9, GOLD)
    m.mid(1.4, 11.6, 8, 1.4, 1.4, 1.4, SPARK, rz=45).mid(14.8, 4.6, 8, 1.4, 1.4, 1.4, Mat('5cf2ff', 'glow', glow=15), rz=45)


# --------------------------------------------------------------------- parts of tasks and events


@model()
def supply_crate(m):
    m.box(1.4, 1.4, 1.4, 14.6, 13.6, 14.6, OAK)
    for a in (0.8, 13):
        for b in (0.8, 13): m.box(a, 0.8, b, a + 2.2, 14.2, b + 2.2, SPRUCE)
    for y in (0.7, 12.2):
        for a in (0.7, 13.1): m.box(0.7, y, a, 15.3, y + 2, a + 2.2, SPRUCE).box(a, y, 0.72, a + 2.2, y + 2, 15.28, SPRUCE)
    for side in (1, 14.4): m.box(3, 6.6, side, 13, 8.6, side + 0.6, SPRUCE, rz=40).box(side, 6.6, 3, side + 0.6, 8.6, 13, SPRUCE, rx=40)
    m.box(5.4, 5, 0.5, 10.6, 10.2, 1.3, Mat('ffcf33', 'plain'), art={'n': '....kk....\n....kk....\n.kkkkkkkk.\n.kkkkkkkk.\n....kk....\n....kk....'})
    m.box(6.6, 14, 6.6, 9.4, 15.4, 9.4, IRON).mirror(3, 14, 3, 5, 14.8, 5, SPARK)


@model()
def energy_cell(m):
    core = Mat('48f0ff', 'glow', glow=15)
    m.disc(8, 2, 8, 4.6, 2.4, DARK).disc(8, 14, 8, 4.6, 2.4, DARK).disc(8, 0.8, 8, 3, 1, GOLD).disc(8, 15.4, 8, 3, 1, GOLD)
    m.disc(8, 8, 8, 2.8, 9.8, core)
    for x, z in ((4.4, 4.4), (11.6, 4.4), (4.4, 11.6), (11.6, 11.6)): m.box(x - 0.5, 3, z - 0.5, x + 0.5, 13, z + 0.5, STEEL)
    m.disc(8, 8, 8, 4, 1, GOLD)


@model()
def sky_crown(m):
    m.hoop(8, 6, 8, 5.4, 3, 1.1, GOLD, n=8).hoop(8, 4.4, 8, 5.7, 1, 1.4, BRASS, n=8)
    for i in range(8):
        a = math.pi / 4 * i
        x, z = 8 + 5.4 * math.sin(a), 8 + 5.4 * math.cos(a)
        m.mid(x, 9 if i % 2 else 9.8, z, 1.9, 4 if i % 2 else 5.4, 1, GOLD, ry=45 * i)
        m.mid(x, 11.6 if i % 2 else 13.2, z, 1.5, 1.5, 1.5, Mat(('5cf2ff', 'ff5a7a')[i % 2], 'glow', glow=15), rx=45, ry=45 * i)
        m.mid(8 + 6.1 * math.sin(a), 6, 8 + 6.1 * math.cos(a), 1.3, 1.3, 0.6, Mat(('ff5a7a', '7dff8a')[i % 2], 'glow', glow=12), ry=45 * i, rz=0)
    m.disc(8, 6, 8, 4.6, 1.6, Mat('7b2fa8', 'cloth')).box(5.8, 6, 5.8, 10.2, 8.8, 10.2, Mat('7b2fa8', 'cloth'))


@model()
def quest_switch(m):
    m.disc(8, 1.6, 8, 6.4, 3, Mat('565d6e', 'stone')).disc(8, 3.4, 8, 5.4, 1, GOLD)
    m.disc(8, 4.6, 8, 4.2, 2.4, Mat('ff4b3e', 'glow', glow=12)).disc(8, 6, 8, 3, 0.8, Mat('ffb0a0', 'glow', glow=15))
    for x, z in ((8, 2.4), (8, 13.6), (2.4, 8), (13.6, 8)): m.mid(x, 3.6, z, 1.6, 1.6, 1.6, STEEL, ry=45)


@model('flat')
def quest_target(m):
    for r, t, c in ((7.4, 1.6, 'f5f2ea'), (5.9, 2.2, 'e0342f'), (4.4, 2.8, 'f5f2ea'), (2.9, 3.4, 'e0342f')): m.disc(8, 8, 8, r, t, Mat(c, 'plain'), axis='z')
    m.disc(8, 8, 8, 1.4, 4.2, SPARK, axis='z')
    m.box(7.4, 14.6, 7.4, 8.6, 17, 8.6, ROPE).hoop(8, 8, 8, 7.8, 1.2, 0.9, OAK, axis='z', n=12)


@model()
def sealed_chest(m):
    wood, lock = Mat('3c2a6e', 'wood'), Mat('ff9a2b', 'glow', glow=14)
    m.box(1.4, 0.6, 2.6, 14.6, 8, 13.4, wood).box(1.4, 8.4, 2.6, 14.6, 12.4, 13.4, wood).box(2, 12.4, 3.4, 14, 13.6, 12.6, wood)
    m.box(1.2, 7.7, 2.4, 14.8, 8.7, 13.6, lock)
    for x in (1, 6.9, 12.8): m.box(x, 0.4, 2.2, x + 2.2, 13, 13.8, GOLD).box(x, 12.6, 3, x + 2.2, 14, 13, GOLD)
    m.box(5.6, 5.4, 1.2, 10.4, 10.8, 2.6, GOLD, art={'n': '..kkkk..\n..kook..\n..kook..\n...oo...\n...oo...'})
    for a, b in ((22, 0), (-22, 0)): m.box(-0.6, 6, 1.6, 16.6, 7, 2.3, STEEL, rz=a)


@model()
def quest_altar(m):
    stone = Mat('6f6a86', 'brick')
    m.box(1.4, 0, 1.4, 14.6, 2, 14.6, Mat('565069', 'stone')).box(3.4, 2, 3.4, 12.6, 7, 12.6, stone).box(1.8, 7, 1.8, 14.2, 9.4, 14.2, Mat('7f7999', 'stone'))
    m.box(4, 9.4, 4, 12, 9.8, 12, Mat('a96bff', 'swirl', 'ffd9ff', glow=15))
    for x in (2, 12): 
        for z in (2, 12): m.box(x, 9.4, z, x + 2, 11.6, z + 2, GOLD).box(x + 0.5, 11.6, z + 0.5, x + 1.5, 13, z + 1.5, Mat('b48cff', 'glow', glow=15))
    rune = '..vv..\n.v..v.\nv.vv.v\n.v..v.\n..vv..'
    m.box(5.4, 3, 3.1, 10.6, 6.4, 3.5, stone, art={'n': rune}, glow=8).box(5.4, 3, 12.5, 10.6, 6.4, 12.9, stone, art={'s': rune}, glow=8)


@model()
def quest_lamp(m):
    m.box(4.4, 0.8, 4.4, 11.6, 2.4, 11.6, DARK).box(4.4, 11.6, 4.4, 11.6, 13.2, 11.6, DARK).box(5.8, 13.2, 5.8, 10.2, 14.4, 10.2, DARK)
    m.box(5.4, 2.4, 5.4, 10.6, 11.6, 10.6, Mat('fffaf0', 'glow', glow=15))
    for x in (4.6, 10.4):
        for z in (4.6, 10.4): m.box(x, 2.4, z, x + 1, 11.6, z + 1, STEEL)
    m.hoop(8, 15.4, 8, 1.4, 0.5, 0.5, IRON, axis='z', n=8)
