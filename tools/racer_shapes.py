"""What the sports cars are made of: surfaces with soft normals, one texture per car, and a painter that knows for every pixel where on the car it is.

Used by make_racers.py. All lengths are metres: x to the left, y up from the road, z to the front, 0 is in the middle between the axles.
"""
import math

import numpy as np

SIGNS = {'A': '### #.# ### #.# #.#', 'B': '##. #.# ##. #.# ##.', 'C': '### #.. #.. #.. ###', 'D': '##. #.# #.# #.# ##.', 'E': '### #.. ##. #.. ###', 'F': '### #.. ##. #.. #..', 'G': '### #.. #.# #.# ###',
         'H': '#.# #.# ### #.# #.#', 'I': '# # # # #', 'K': '#.# #.# ##. #.# #.#', 'L': '#.. #.. #.. #.. ###', 'M': '#...# ##.## #.#.# #...# #...#', 'N': '#..# ##.# #.## #..# #..#', 'O': '### #.# #.# #.# ###',
         'P': '### #.# ### #.. #..', 'R': '##. #.# ##. #.# #.#', 'S': '### #.. ### ..# ###', 'T': '### .#. .#. .#. .#.', 'U': '#.# #.# #.# #.# ###', 'V': '#.# #.# #.# #.# .#.', 'W': '#...# #...# #.#.# ##.## #...#', 'Y': '#.# #.# .#. .#. .#.',
         'Z': '### ..# .#. #.. ###', '0': '### #.# #.# #.# ###', '1': '.# ## .# .# .#', '2': '### ..# ### #.. ###', '3': '### ..# .## ..# ###', '4': '#.# #.# ### ..# ..#', '5': '### #.. ### ..# ###',
         '6': '### #.. ### #.# ###', '7': '### ..# .#. .#. .#.', '8': '### #.# ### #.# ###', '9': '### #.# ### ..# ###', '-': '.. .. ## .. ..', ' ': '.. .. .. .. ..'}


def rgb(h):
    return np.array([int(h[i:i + 2], 16) for i in (0, 2, 4)], float)


def curve(points):
    """Through all points without ever swinging over them (monotone cubic)."""
    points = sorted(points)
    x, y = np.array([p[0] for p in points], float), np.array([p[1] for p in points], float)
    h, d = np.diff(x), np.diff(y) / np.diff(x)
    m = np.zeros(len(x))
    m[0], m[-1] = d[0], d[-1]
    for i in range(1, len(x) - 1):
        if d[i - 1] * d[i] > 0:
            a, b = 2 * h[i] + h[i - 1], h[i] + 2 * h[i - 1]
            m[i] = (a + b) / (a / d[i - 1] + b / d[i])

    def at(q):
        q = np.clip(np.asarray(q, float), x[0], x[-1])
        i = np.clip(np.searchsorted(x, q) - 1, 0, len(h) - 1)
        t = (q - x[i]) / h[i]
        return (2 * t ** 3 - 3 * t ** 2 + 1) * y[i] + (t ** 3 - 2 * t ** 2 + t) * h[i] * m[i] + (-2 * t ** 3 + 3 * t ** 2) * y[i + 1] + (t ** 3 - t ** 2) * h[i] * m[i + 1]
    return at


def lines(points):
    """The same with straight lines, for cars with edges."""
    points = sorted(points)
    return lambda q: np.interp(q, [p[0] for p in points], [p[1] for p in points])


class Spots:
    """The pixels of one piece of surface, and where on the car they are."""

    def __init__(self, pos, normal, s, t, tag):
        self.x, self.y, self.z = pos.T
        self.nx, self.ny, self.nz = normal.T
        self.ax = np.abs(self.x)
        self.s, self.t, self.tag = s, t, tag
        n = len(pos)
        self.col, self.a, self.glow = np.zeros((n, 3)), np.full(n, 255.0), np.zeros(n, int)

    def put(self, where, color=None, a=None, glow=None):
        where = np.broadcast_to(where, self.x.shape)
        if color is not None:
            self.col[where] = rgb(color) if isinstance(color, str) else color
        if a is not None:
            self.a[where] = a
        if glow is not None:
            self.glow[where] = glow

    def tint(self, where, f):
        self.col[np.broadcast_to(where, self.x.shape)] *= f


def ell(u, v, cu, cv, ru, rv, turn=0):
    c, s = math.cos(math.radians(turn)), math.sin(math.radians(turn))
    a, b = u - cu, v - cv
    return ((a * c + b * s) / ru) ** 2 + ((b * c - a * s) / rv) ** 2 < 1


def poly(u, v, pts):
    inside = np.zeros(u.shape, bool)
    for (a, b), (c, d) in zip(pts, pts[1:] + pts[:1]):
        if b == d:
            continue
        inside ^= ((b > v) != (d > v)) & (u < (c - a) * (v - b) / (d - b) + a)
    return inside


def line(u, v, pts, wide):
    near = np.full(u.shape, 9.0)
    for (a, b), (c, d) in zip(pts, pts[1:]):
        k = np.clip(((u - a) * (c - a) + (v - b) * (d - b)) / max(1e-9, (c - a) ** 2 + (d - b) ** 2), 0, 1)
        near = np.minimum(near, np.hypot(u - a - k * (c - a), v - b - k * (d - b)))
    return near < wide


def text(u, v, words, mid, base, pixel):
    """Letters of 5 pixels, u runs in the direction of reading."""
    rows = ['.'.join(SIGNS[c].split(' ')[y] for c in words) for y in range(5)]
    mask = np.array([[c == '#' for c in r] for r in rows])
    i, j = np.floor((u - mid) / pixel + mask.shape[1] / 2).astype(int), 4 - np.floor((v - base) / pixel).astype(int)
    ok = (i >= 0) & (i < mask.shape[1]) & (j >= 0) & (j < 5)
    out = np.zeros(u.shape, bool)
    out[ok] = mask[j[ok], i[ok]]
    return out


class Model:
    """Collects faces in groups. Every patch of surface becomes a piece of the texture."""
    DENSE = 80
    WIDE = 1024

    def __init__(self, seed=1):
        self.patches, self.faces = [], []
        self.group, self.shine, self.painter = 'body', 0, None
        self.r = np.random.default_rng(seed)
        self.flats = {}

    # ---- pieces

    def grid(self, pts, tag, painter, s=None, t=None, flip=False, shine=None, dense=None, close=False, smooth=42):
        """@param pts [i][j] points, i runs along the car, j across. Seen from outside, i to the right and j down has to be the front."""
        pts = np.asarray(pts, float)
        m, n = pts.shape[:2]
        dense = dense or self.DENSE
        if s is None:
            s = np.repeat(np.linspace(0, 1, m)[:, None], n, 1)
        if t is None:
            t = np.repeat(np.linspace(0, 1, n)[None], m, 0)
        w = [max(1, int(math.ceil(np.linalg.norm(pts[i + 1] - pts[i], axis=1).max() * dense - 0.2))) for i in range(m - 1)]
        h = [max(1, int(math.ceil(np.linalg.norm(pts[:, j + 1] - pts[:, j], axis=1).max() * dense - 0.2))) for j in range(n - 1)]
        us, vs = np.concatenate([[0], np.cumsum(w)]), np.concatenate([[0], np.cumsum(h)])
        normals = np.zeros((m - 1, n - 1, 3))
        for i in range(m - 1):
            for j in range(n - 1):
                a, b, c, d = pts[i, j], pts[i, j + 1], pts[i + 1, j + 1], pts[i + 1, j]
                k = np.cross(c - a, d - b)
                normals[i, j] = -k if flip else k
        size = np.linalg.norm(normals, axis=2)
        unit = normals / np.maximum(size, 1e-12)[..., None]
        corner = np.zeros((m - 1, n - 1, 4, 3))
        limit = math.cos(math.radians(smooth))
        for i in range(m - 1):
            for j in range(n - 1):
                if size[i, j] < 1e-9:
                    continue
                for k, (di, dj) in enumerate(((0, 0), (0, 1), (1, 1), (1, 0))):
                    total = np.zeros(3)
                    for a in (i + di - 1, i + di):
                        for b in (j + dj - 1, j + dj):
                            if close:
                                a %= m - 1
                            if 0 <= a < m - 1 and 0 <= b < n - 1 and size[a, b] > 1e-9 and unit[a, b] @ unit[i, j] > limit:
                                total += normals[a, b]
                    corner[i, j, k] = total / max(1e-12, np.linalg.norm(total))
        # What is on every pixel
        W, H = us[-1], vs[-1]
        pos, nor, ps, pt = np.zeros((H, W, 3)), np.zeros((H, W, 3)), np.zeros((H, W)), np.zeros((H, W))
        for i in range(m - 1):
            fu = ((np.arange(w[i]) + 0.5) / w[i])[None, :, None]
            for j in range(n - 1):
                fv = ((np.arange(h[j]) + 0.5) / h[j])[:, None, None]
                box = (slice(vs[j], vs[j + 1]), slice(us[i], us[i + 1]))
                mix = lambda a, b, c, d: (a * (1 - fu) + d * fu) * (1 - fv) + (b * (1 - fu) + c * fu) * fv
                pos[box] = mix(pts[i, j], pts[i, j + 1], pts[i + 1, j + 1], pts[i + 1, j])
                nor[box] = mix(*corner[i, j])
                ps[box] = mix(*(np.array([v]) for v in (s[i, j], s[i, j + 1], s[i + 1, j + 1], s[i + 1, j])))[..., 0]
                pt[box] = mix(*(np.array([v]) for v in (t[i, j], t[i, j + 1], t[i + 1, j + 1], t[i + 1, j])))[..., 0]
        nor /= np.maximum(np.linalg.norm(nor, axis=2), 1e-9)[..., None]
        spots = Spots(pos.reshape(-1, 3), nor.reshape(-1, 3), ps.ravel(), pt.ravel(), tag)
        painter(spots)
        patch = {'w': W, 'h': H, 'col': np.concatenate([np.clip(spots.col, 0, 255), np.clip(spots.a, 0, 255)[:, None]], 1).reshape(H, W, 4), 'glow': spots.glow.reshape(H, W)}
        self.patches.append(patch)
        shine = self.shine if shine is None else shine
        for i in range(m - 1):
            for j in range(n - 1):
                if size[i, j] < 1e-9:
                    continue
                box = (slice(vs[j], vs[j + 1]), slice(us[i], us[i + 1]))
                if patch['col'][box][..., 3].max() < 1:
                    continue
                q = [(pts[i, j], us[i], vs[j]), (pts[i, j + 1], us[i], vs[j + 1]), (pts[i + 1, j + 1], us[i + 1], vs[j + 1]), (pts[i + 1, j], us[i + 1], vs[j])]
                c = corner[i, j]
                if flip:
                    q, c = q[::-1], c[::-1]
                glow = patch['glow'][box]
                self.faces.append((self.group, patch, q, c, shine, glow.max() if (glow > 0).any() else 0))

    def flat(self, color, noise=0.05):
        """A few pixels of the same colour for everything small."""
        def paint(p):
            p.put(True, color)
            p.col *= (1 + self.r.uniform(-noise, noise, len(p.x)))[:, None]
        return paint

    def quad(self, a, b, c, d, painter, tag='flat', shine=None, dense=None, two=False):
        """a b c d run against the clock, seen from outside."""
        for flip in (False, True) if two else (False,):
            self.grid([[a, b], [d, c]], tag, painter, flip=flip, shine=shine, dense=dense)

    def box(self, a, b, painter, tag='flat', turn=None, shine=None, dense=30, taper=None):
        """@param turn (origin, axis, degrees) @param taper (x, z) how much smaller the top is"""
        x0, y0, z0 = np.minimum(a, b)
        x1, y1, z1 = np.maximum(a, b)
        c = {(i, j, k): np.array([(x0, x1)[i], (y0, y1)[j], (z0, z1)[k]], float) for i in (0, 1) for j in (0, 1) for k in (0, 1)}
        if taper:
            for (i, j, k), v in c.items():
                if j:
                    v[0] += (1 - 2 * i) * taper[0]
                    v[2] += (1 - 2 * k) * taper[1]
        if turn:
            for k, v in c.items():
                c[k] = rotate(v, *turn)
        for f in (((0, 1, 1), (0, 0, 1), (1, 0, 1), (1, 1, 1)), ((1, 1, 0), (1, 0, 0), (0, 0, 0), (0, 1, 0)), ((1, 1, 1), (1, 0, 1), (1, 0, 0), (1, 1, 0)),
                  ((0, 1, 0), (0, 0, 0), (0, 0, 1), (0, 1, 1)), ((0, 1, 0), (0, 1, 1), (1, 1, 1), (1, 1, 0)), ((0, 0, 1), (0, 0, 0), (1, 0, 0), (1, 0, 1))):
            self.quad(*(c[k] for k in f), painter, tag, shine, dense)

    def turned(self, profile, middle, axis, parts, painter, tag='flat', shine=None, dense=40, part=1.0):
        """A round body. @param profile (along the axis, radius), from the front side of the axis around the outside to the back"""
        middle = np.array(middle, float)
        a = np.array(axis, float) / np.linalg.norm(axis)
        u = np.cross(a, [0, 1, 0] if abs(a[1]) < 0.9 else [1, 0, 0])
        u /= np.linalg.norm(u)
        v = np.cross(a, u)
        ring = np.linspace(0, 2 * math.pi * part, parts + 1)
        pts = [[middle + a * h + (u * math.cos(w) + v * math.sin(w)) * r for h, r in profile] for w in ring]
        self.grid(pts, tag, painter, shine=shine, dense=dense, close=part == 1)

    def tube(self, path, radius, painter, parts=8, shine=None, dense=40, tag='flat', close=False):
        path = [np.array(p, float) for p in path]
        pts, side = [], None
        for i, p in enumerate(path):
            d = path[(i + 1) % len(path)] - path[i - 1] if close else path[min(i + 1, len(path) - 1)] - path[max(i - 1, 0)]
            d /= np.linalg.norm(d)
            if side is None:
                side = np.cross(d, [0, 1, 0] if abs(d[1]) < 0.9 else [1, 0, 0])
            side = side - d * (side @ d)
            side /= np.linalg.norm(side)
            up = np.cross(d, side)
            pts.append([p + (side * math.cos(w) + up * math.sin(w)) * radius for w in np.linspace(0, 2 * math.pi, parts + 1)])
        self.grid(pts, tag, painter, shine=shine, dense=dense, flip=True)

    def slab(self, outline, wide, painter, place, tag='flat', shine=None, dense=40):
        """A flat piece with a given outline. @param place turns (u, v, w) into a place on the car, w is 0 or wide"""
        n = len(outline)
        area = sum(outline[i][0] * outline[(i + 1) % n][1] - outline[(i + 1) % n][0] * outline[i][1] for i in range(n))
        if area < 0:
            outline = outline[::-1]
        mid = np.mean(outline, 0)
        for i in range(n):
            (a, b), (c, d) = outline[i], outline[(i + 1) % n]
            self.quad(place(a, b, wide), place(a, b, 0), place(c, d, 0), place(c, d, wide), painter, tag, shine, dense)
            self.quad(place(*mid, wide), place(a, b, wide), place(c, d, wide), place(*mid, wide), painter, tag, shine, dense)
            self.quad(place(*mid, 0), place(c, d, 0), place(a, b, 0), place(*mid, 0), painter, tag, shine, dense)

    # ---- texture

    def pack(self):
        """Shelves, the tallest first. Pieces that look the same share their place."""
        unique = {}
        for p in self.patches:
            key = (p['w'], p['h'], p['col'].astype(np.uint8).tobytes(), p['glow'].tobytes())
            p['same'] = unique.setdefault(key, p)
        x = y = row = 0
        for p in sorted(unique.values(), key=lambda p: (-p['h'], -p['w'])):
            assert p['w'] <= self.WIDE, p['w']
            if x + p['w'] > self.WIDE:
                x, y, row = 0, y + row, 0
            p['x'], p['y'] = x, y
            x += p['w']
            row = max(row, p['h'])
        self.high = 64 * math.ceil((y + row) / 64)
        out, glow = np.zeros((self.high, self.WIDE, 4), np.uint8), np.zeros((self.high, self.WIDE, 4), np.uint8)
        for p in unique.values():
            box = (slice(p['y'], p['y'] + p['h']), slice(p['x'], p['x'] + p['w']))
            out[box] = np.round(p['col'])
            lit = p['glow'] > 0
            glow[box][lit] = np.concatenate([out[box][lit][:, :3], np.full((lit.sum(), 1), 255, np.uint8)], 1)
        return out, glow


def rotate(p, origin, axis, degrees):
    o, a, w = np.array(origin, float), np.array(axis, float), math.radians(degrees)
    a /= np.linalg.norm(a)
    v = np.array(p, float) - o
    return o + v * math.cos(w) + np.cross(a, v) * math.sin(w) + a * (a @ v) * (1 - math.cos(w))
