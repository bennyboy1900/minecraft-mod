"""Draws the pictures on the cards of the events: traffic light, road signs, cup and the face of Simon. Needs Pillow."""
import os
from PIL import Image, ImageDraw

OUT = os.path.dirname(os.path.abspath(__file__)) + '/../src/main/resources/assets/lockout/textures/event/'
os.makedirs(OUT, exist_ok=True)


def mix(a, b, t):
    return tuple(round(x + (y - x) * t) for x, y in zip(a, b))


def lamp(im, cx, cy, r, color, on):
    """A lens with rings and a highlight, dark when it is off."""
    d = ImageDraw.Draw(im)
    dark = mix(color, (12, 13, 16), 0.8)
    d.ellipse((cx - r - 1, cy - r - 1, cx + r + 1, cy + r + 1), fill=(9, 10, 12, 255))
    for y in range(-r, r + 1):
        for x in range(-r, r + 1):
            q = (x * x + y * y) ** 0.5
            if q > r + 0.2:
                continue
            base = mix(mix(color, (255, 255, 255), 0.55), color, min(1, q / r * 1.3)) if on else mix(dark, (0, 0, 0), 0.25 * q / r)
            # The pattern of the glass.
            if (x + y) % 4 == 0 or (x - y) % 4 == 0:
                base = mix(base, (0, 0, 0), 0.14)
            if q > r - 1:
                base = mix(base, (0, 0, 0), 0.3)
            im.putpixel((cx + x, cy + y), base + (255,))
    for x, y in ((-4, -5), (-3, -6), (-2, -6), (-5, -4), (-5, -3)):
        im.putpixel((cx + x, cy + y), mix(color, (255, 255, 255), 0.85 if on else 0.25) + (255,))


def traffic_light():
    w, h = 40, 88
    sheet = Image.new('RGBA', (w * 4, h))
    colors = [(238, 46, 48), (255, 184, 40), (56, 214, 104)]
    # off, green, amber, red
    for frame, on in enumerate((None, 2, 1, 0)):
        im = Image.new('RGBA', (w, h))
        d = ImageDraw.Draw(im)
        # Hangs on a cable with a clamp.
        d.rectangle((18, 0, 21, 6), fill=(74, 79, 88, 255))
        d.rectangle((18, 0, 18, 6), fill=(118, 124, 134, 255))
        d.rectangle((14, 5, 25, 7), fill=(58, 62, 70, 255))
        # White edged board behind the housing, as on real ones.
        d.rounded_rectangle((2, 7, 37, 87), 5, fill=(18, 19, 22, 255), outline=(226, 228, 232, 255))
        d.rounded_rectangle((7, 10, 32, 84), 4, fill=(38, 42, 48, 255), outline=(10, 11, 13, 255))
        d.line((8, 13, 8, 81), fill=(74, 80, 90, 255))
        d.line((31, 13, 31, 81), fill=(24, 26, 30, 255))
        for i, color in enumerate(colors):
            cy = 23 + i * 24
            lamp(im, 19, cy, 9, color, on == i)
            # Hood with its shadow.
            d.arc((8, cy - 12, 30, cy + 10), 195, 345, fill=(12, 13, 15, 255), width=3)
            d.arc((8, cy - 13, 30, cy + 9), 200, 340, fill=(88, 94, 104, 255), width=1)
            d.line((10, cy + 12, 29, cy + 12), fill=(20, 22, 26, 255))
        for x, y in ((9, 12), (30, 12), (9, 82), (30, 82)):
            im.putpixel((x, y), (130, 137, 148, 255))
        sheet.paste(im, (frame * w, 0))
    sheet.save(OUT + 'traffic_light.png')


DIGITS = {
    '1': ['..##.', '.###.', '####.', '..##.', '..##.', '..##.', '..##.', '..##.', '..##.', '..##.', '..##.'],
    '7': ['######', '######', '....##', '...##.', '...##.', '..##..', '..##..', '..##..', '.##...', '.##...', '.##...'],
}


def number(im, text, cx, cy, color):
    width = sum(len(DIGITS[c][0]) + 2 for c in text) - 2
    x = cx - width // 2
    for c in text:
        for j, row in enumerate(DIGITS[c]):
            for i, p in enumerate(row):
                if p == '#':
                    im.putpixel((x + i, cy - 5 + j), color)
        x += len(DIGITS[c][0]) + 2


def signs():
    s = 44
    sheet = Image.new('RGBA', (s * 3, s))
    for i, text in enumerate(('7', '17', '')):
        im = Image.new('RGBA', (s, s))
        d = ImageDraw.Draw(im)
        d.ellipse((1, 1, 42, 42), fill=(120, 124, 132, 255))
        d.ellipse((2, 2, 41, 41), fill=(250, 250, 246, 255))
        if text:
            d.ellipse((3, 3, 40, 40), fill=(206, 32, 40, 255))
            d.arc((3, 3, 40, 40), 180, 300, fill=(236, 84, 84, 255), width=1)
            d.ellipse((9, 9, 34, 34), fill=(250, 250, 246, 255))
            number(im, text, 22, 22, (22, 23, 26, 255))
        else:
            # End of all limits: thin grey stripes from the lower left to the upper right.
            for y in range(44):
                for x in range(44):
                    if (x - 21.5) ** 2 + (y - 21.5) ** 2 < 17.5 ** 2 and abs(x + y - 43) < 9 and (x + y) % 4 < 2:
                        im.putpixel((x, y), (60, 63, 70, 255))
        for x, y in ((21, 5), (21, 38)):
            im.putpixel((x, y), (150, 154, 160, 255))
        sheet.paste(im, (i * s, 0))
    sheet.save(OUT + 'signs.png')


def cup():
    w, h = 40, 44
    im = Image.new('RGBA', (w, h))
    for y in range(3, 42):
        half = 11 + (y - 3) * 7 / 38
        for x in range(w):
            t = (x + 0.5 - w / 2) / half
            if abs(t) > 1:
                continue
            shade = 0.5 - 0.5 * t if t > -0.45 else 0.95 - (-0.45 - t) * 0.9
            color = mix((92, 18, 26), (236, 74, 66), max(0, min(1, shade)))
            if 12 <= y <= 14 or 31 <= y <= 33:
                color = mix((148, 92, 18), (255, 220, 110), max(0, min(1, shade)))
            if y > 38:
                color = mix(color, (0, 0, 0), 0.25)
            if abs(t) > 0.93 or y in (3, 41):
                color = mix(color, (0, 0, 0), 0.55)
            im.putpixel((x, y), color + (255,))
    # A star between the bands.
    d = ImageDraw.Draw(im)
    d.polygon([(20, 17), (22, 21), (26, 21), (23, 24), (24, 28), (20, 26), (16, 28), (17, 24), (14, 21), (18, 21)], fill=(255, 214, 92, 255))
    im.save(OUT + 'cup.png')


def simon():
    """Quiz host with a golden tie: speaks, stays silent, is not amused."""
    s = 32
    sheet = Image.new('RGBA', (s * 3, s))
    skin, dark, hair = (214, 164, 128, 255), (176, 122, 92, 255), (72, 44, 30, 255)
    for i in range(3):
        im = Image.new('RGBA', (s, s))
        d = ImageDraw.Draw(im)
        d.rectangle((4, 27, 27, 31), fill=(44, 50, 92, 255))
        d.rectangle((13, 26, 18, 31), fill=(240, 240, 236, 255))
        d.rectangle((15, 28, 16, 31), fill=(255, 200, 61, 255))
        d.rectangle((8, 5, 23, 26), fill=skin)
        d.rectangle((8, 5, 9, 26), fill=dark)
        d.rectangle((6, 14, 7, 18), fill=dark)
        d.rectangle((24, 14, 25, 18), fill=skin)
        # Showmaster hair.
        d.rectangle((7, 2, 24, 7), fill=hair)
        d.rectangle((9, 0, 21, 2), fill=hair)
        d.rectangle((10, 2, 19, 3), fill=(112, 72, 48, 255))
        d.rectangle((7, 7, 8, 12), fill=hair)
        d.rectangle((23, 7, 24, 12), fill=hair)
        brow = (0, 1)[i == 2]
        d.rectangle((11, 10 + brow, 14, 11 + brow), fill=hair)
        d.rectangle((18, 10 + brow, 21, 11 + brow), fill=hair)
        if i == 2:
            im.putpixel((11, 11), skin)
            im.putpixel((21, 11), skin)
        for x in (11, 18):
            d.rectangle((x, 13, x + 3, 15), fill=(250, 250, 250, 255))
            d.rectangle((x + 1, 13, x + 2, 15), fill=(52, 120, 84, 255))
        d.rectangle((14, 15, 17, 19), fill=dark)
        d.rectangle((14, 15, 16, 18), fill=(226, 176, 140, 255))
        if i == 0:
            d.rectangle((11, 21, 20, 24), fill=(92, 26, 30, 255))
            d.rectangle((11, 21, 20, 21), fill=(250, 250, 250, 255))
        elif i == 1:
            d.rectangle((12, 22, 19, 22), fill=(128, 66, 58, 255))
        else:
            d.rectangle((12, 22, 19, 22), fill=(128, 40, 40, 255))
            im.putpixel((11, 23), (128, 40, 40, 255))
            im.putpixel((20, 23), (128, 40, 40, 255))
        sheet.paste(im, (i * s, 0))
    sheet.save(OUT + 'simon.png')


traffic_light()
signs()
cup()
simon()
