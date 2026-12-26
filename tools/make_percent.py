"""Draws the digits of the percent event: slanted, thick, with a dark edge. White, so that the game can colour them. Needs Pillow and the font Inter."""
import os
from PIL import Image, ImageDraw, ImageFont

OUT = os.path.dirname(os.path.abspath(__file__)) + '/../src/main/resources/assets/lockout/textures/event/percent.png'
FONT = '/usr/share/fonts/opentype/inter/Inter-ExtraBold.otf'
W, H, BIG = 48, 64, 4


def cell(char):
    w, h = W * BIG, H * BIG
    font = ImageFont.truetype(FONT, int((54 if char != '%' else 42) * BIG))
    face, edge = Image.new('L', (w, h)), Image.new('L', (w, h))
    at = (w / 2 + 4 * BIG, h * (0.9 if char != '%' else 0.88))
    ImageDraw.Draw(face).text(at, char, 255, font, anchor='ms')
    ImageDraw.Draw(edge).text(at, char, 255, font, anchor='ms', stroke_width=5 * BIG)
    slant = lambda im: im.transform((w, h), Image.AFFINE, (1, 0.17, -0.17 * h * 0.62, 0, 1, 0), Image.BICUBIC)
    face, edge = slant(face), slant(edge)
    # Lighter at the top, with a hard step in the middle.
    shade = Image.new('L', (1, h))
    for y in range(h):
        shade.putpixel((0, y), 255 if y < h * 0.52 else 226 - int(40 * (y / h - 0.52) / 0.48))
    shade = shade.resize((w, h))
    im = Image.new('RGBA', (w, h), (14, 12, 18, 0))
    im.putalpha(edge)
    im.paste(Image.merge('RGBA', (shade, shade, shade, face)), (0, 0), face)
    im.putalpha(edge)
    return im.resize((W, H), Image.LANCZOS)


sheet = Image.new('RGBA', (W * 11, H))
for i, c in enumerate('0123456789%'):
    sheet.paste(cell(c), (i * W, 0))
sheet.save(OUT)
