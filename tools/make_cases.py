"""Paints the six crates of the event "Cases". The boxes are the ones in CasePicture.java."""
import math

from make_machines import Sheet, rgb, shade

# body colour, bands, inside glow, gem, pattern
LOOKS = {
    'copper': ('9C4F31', 'E58A5E', 'FFC08A', '56C9A8', 'patina'),
    'iron': ('6F7883', 'D9DEE4', 'EAF6FF', '9FD8FF', 'plates'),
    'gold': ('8E1F2C', 'FFC832', 'FFF0A0', 'FF5468', 'velvet'),
    'emerald': ('14532F', '2FD873', 'A8FFC8', '7CFFB0', 'facets'),
    'diamond': ('15506B', '5CECE4', 'D2FFFF', 'FFFFFF', 'facets'),
    'netherite': ('2B2628', '4E464A', 'FFB45A', 'C58BFF', 'lava'),
}


def cover(s, base, kind, bands):
    plain = s.metal(base, 0.05, streaks=False)

    def paint(x, y, w, h):
        c = plain(x, y, w, h)
        if kind == 'patina' and math.sin(x * 1.3 + w) + math.sin(y * 1.7 + x * 0.6) + s.r.uniform(-0.4, 0.4) > 1.25:
            return shade(rgb('4FA98C'), 1 + s.r.uniform(-0.1, 0.1))
        if kind == 'plates':
            if x % 6 == 0 or y % 5 == 0:
                return shade(c, 0.78)
            if x % 6 == 1 and y % 5 == 1:
                return shade(c, 1.45)
        if kind == 'velvet':
            # Quilted, with a golden stud where the seams meet.
            if (x + y) % 6 == 0 and (x - y) % 6 == 0:
                return rgb(bands)
            if (x + y) % 6 == 0 or (x - y) % 6 == 0:
                return shade(c, 0.72)
        if kind == 'facets':
            f = (x * 2 + y) // 5 + (x - y * 2) // 7
            return shade(c, 0.85 + 0.17 * (f % 4))
        if kind == 'lava':
            crack = abs(math.sin(x * 0.9 + 2.2 * math.sin(y * 0.8 + w))) < 0.17 and 0 < x < w - 1
            if crack:
                return shade((255, 120 + s.r.randint(0, 70), 30), 1)
        return c

    return paint


def crate(name):
    base, band, glow, gem, kind = LOOKS[name]
    s = Sheet(128, 64, 11 + len(name))
    wood, metal = cover(s, base, kind, band), s.metal(band, 0.04, streaks=False)

    def light(x, y, w, h):
        d = max(abs(x - (w - 1) / 2) / w, abs(y - (h - 1) / 2) / h) * 2
        return shade(rgb(band), 0.7) if d > 0.92 else shade(rgb(glow), 1.12 - 0.35 * d)

    def rim(x, y, w, h):
        return metal(x, y, w, h) if y in (0, h - 1) else wood(x, y, w, h)

    def studs(x, y, w, h):
        return shade(rgb(band), 1.5) if x == w // 2 and y % 4 == 1 else metal(x, y, w, h)

    def jewel(x, y, w, h):
        return shade(rgb(gem), 1.3 if x + y == 0 else 0.8 if x + y >= 3 else 1.05)

    s.box(0, 0, 18, 10, 14, rim, top=light, bottom=wood)
    s.box(0, 24, 18, 6, 14, rim, bottom=light)
    s.box(64, 0, 3, 11, 3, studs)
    s.box(64, 16, 3, 7, 15, studs)
    s.box(64, 40, 5, 7, 2, metal)
    s.box(80, 40, 3, 3, 1, jewel)
    s.box(80, 0, 1, 3, 6, metal)
    s.box(96, 0, 2, 7, 2, (lambda x, y, w, h: shade(rgb(gem if name != 'netherite' else 'E8DCC8'), 1.25 - 0.09 * y + (0.15 if x == 0 else 0))))
    s.save('case_' + name)


if __name__ == '__main__':
    for look in LOOKS:
        crate(look)
