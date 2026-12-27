#!/usr/bin/env python3
"""Smoke, spray and water of the tornado and the tsunami as textures, and what one hears of them as ogg files. Needs Pillow, numpy and ffmpeg.

    python3 tools/make_storm.py
"""
import json
import pathlib
import subprocess

import numpy as np
from PIL import Image

OUT = pathlib.Path(__file__).resolve().parent.parent / "src/main/resources/assets/lockout"
SIZE, RATE = 256, 44100
R = np.random.default_rng(11)


def layer(across, down):
    """Soft noise with so many dots per side. It fits to itself on all sides."""
    dots = R.random((down, across))
    y, x = np.arange(SIZE) / SIZE * down, np.arange(SIZE) / SIZE * across
    iy, ix = y.astype(int), x.astype(int)
    fy, fx = y - iy, x - ix
    fy, fx = (fy ** 3 * (fy * (fy * 6 - 15) + 10))[:, None], (fx ** 3 * (fx * (fx * 6 - 15) + 10))[None, :]
    a, b = dots[iy][:, ix], dots[iy][:, (ix + 1) % across]
    c, d = dots[(iy + 1) % down][:, ix], dots[(iy + 1) % down][:, (ix + 1) % across]
    return (a * (1 - fx) + b * fx) * (1 - fy) + (c * (1 - fx) + d * fx) * fy


def smoke(across, down, octaves=5, fold=False):
    out, strong = np.zeros((SIZE, SIZE)), 1
    for i in range(octaves):
        n = layer(across << i, down << i)
        out += strong * (1 - np.abs(n * 2 - 1) if fold else n)
        strong *= 0.52
    return out


def even(a):
    """Every brightness equally often in the middle, so the shader can count on it."""
    a = (a - a.mean()) / a.std()
    return np.clip(0.5 + a * 0.2, 0, 1)


def pictures():
    folder = OUT / "textures/event"
    channels = [even(smoke(4, 4)), even(smoke(6, 6, 5, True)), even(smoke(3, 9, 4, True))]
    Image.fromarray((np.dstack(channels) * 255).astype(np.uint8), "RGB").save(folder / "storm_noise.png")
    puff = even(smoke(5, 4))
    grey = (170 + 85 * puff).astype(np.uint8)
    alpha = (np.clip(puff * 2.1 - 0.35, 0, 1) * 255).astype(np.uint8)
    Image.fromarray(np.dstack([grey, grey, grey, alpha]), "RGBA").save(folder / "storm_smoke.png")


def band(seconds, low, high):
    n = int(seconds * RATE)
    spectrum = np.fft.rfft(R.standard_normal(n))
    f = np.maximum(np.fft.rfftfreq(n, 1 / RATE), 1)
    spectrum *= np.exp(-(np.log(f / np.sqrt(low * high)) / (np.log(high / low) / 2 * 1.35)) ** 4) / np.sqrt(f)
    wave = np.fft.irfft(spectrum, n)
    return wave / np.abs(wave).max()


def slow(seconds, waves):
    """Swells that come back to where they began."""
    x = np.arange(int(seconds * RATE)) / RATE / seconds
    return sum(np.sin(2 * np.pi * (k * x + R.random())) for k in waves) / len(waves)


def save(name, wave):
    wave = (wave / np.abs(wave).max() * 0.92).astype(np.float32)
    subprocess.run(["ffmpeg", "-v", "error", "-y", "-f", "f32le", "-ac", "1", "-ar", str(RATE), "-i", "-", "-map_metadata", "-1", "-c:a", "libvorbis", "-q:a", "4", str(OUT / f"sounds/gear/{name}.ogg")], input=wave.tobytes(), check=True)


def roar():
    """Like a goods train that never ends: a rumble one feels, the roar over it and a howl on top."""
    s = 8
    wave = band(s, 28, 85) * (1 + 0.35 * slow(s, (3, 7, 11))) + band(s, 90, 420) * 0.85 * (1 + 0.4 * slow(s, (5, 9, 17, 23)))
    wave += band(s, 420, 1500) * 0.4 * (1 + 0.6 * slow(s, (2, 5, 13))) + band(s, 610, 760) * 0.22 * (1 + slow(s, (3, 4, 9)))
    save("tornado", np.tanh(wave / np.abs(wave).max() * 1.9))


def surf():
    """The tsunami: a deep rumble, and the hiss of white water that swells over it again and again."""
    s = 9
    wave = band(s, 25, 90) * 1.1 * (1 + 0.3 * slow(s, (2, 5, 9))) + band(s, 120, 700) * 0.7 * (1 + 0.45 * slow(s, (3, 7, 12)))
    wave += band(s, 900, 6500) * 0.5 * (1 + 0.6 * slow(s, (4, 7, 11))) + band(s, 300, 1400) * 0.4 * (1 + 0.8 * slow(s, (5, 13, 19)))
    save("tsunami", np.tanh(wave / np.abs(wave).max() * 1.8))


def siren():
    """Howls up and down once, far away between houses."""
    s = 5
    x = np.arange(s * RATE) / RATE
    tone = 235 + 225 * np.clip(np.minimum(x / 1.6, (s - 0.4 - x) / 2.1), 0, 1) ** 0.6
    turn = 2 * np.pi * np.cumsum(tone) / RATE
    wave = sum(np.sin(turn * k + k) / k ** 1.25 for k in range(1, 8)) + 0.6 * np.sin(turn * 1.2)
    wave *= np.clip(np.minimum(x / 0.5, (s - 0.2 - x) / 1.1), 0, 1)
    for late, loud in ((0.13, 0.45), (0.31, 0.35), (0.52, 0.25)):
        n = int(late * RATE)
        wave[n:] += wave[:-n] * loud
    f = np.fft.rfft(wave)
    f /= 1 + (np.fft.rfftfreq(len(wave), 1 / RATE) / 1500) ** 2
    save("siren", np.fft.irfft(f, len(wave)) * np.clip((s - x) / 0.3, 0, 1))


def water():
    """A cloud of spray with soft edges, and the skin of the wave for everybody who can not have its shader."""
    folder = OUT / "textures/event"
    half = (np.arange(128) + 0.5) / 64 - 1
    far = np.hypot(half[:, None], half[None, :])
    puff = even(smoke(5, 5))[::2, ::2]
    alpha = np.clip((1 - far) * 1.9, 0, 1) ** 1.4 * np.clip(puff * 2 - 0.35 - 0.35 * far, 0, 1)
    grey = 205 + 50 * puff
    Image.fromarray(np.dstack([grey, grey, grey, alpha * 255]).astype(np.uint8), "RGBA").save(folder / "storm_puff.png")
    skin = 0.5 * even(smoke(4, 3, 5, True)) + 0.5 * even(smoke(9, 3, 4, True))
    foam = np.clip(skin * 3.4 - 1.9, 0, 1)[..., None]
    color = np.array([196, 206, 210]) * (0.7 + 0.6 * skin[..., None]) * (1 - foam) + 252 * foam
    Image.fromarray(np.clip(color, 0, 255).astype(np.uint8), "RGB").save(folder / "storm_water.png")


pictures()
roar()
surf()
siren()
water()
path = OUT / "sounds.json"
events = json.loads(path.read_text())
for sound in ("tornado", "tsunami", "siren"):
    events["gear." + sound] = {"sounds": ["lockout:gear/" + sound]}
path.write_text(json.dumps(events, indent="\t", ensure_ascii=False) + "\n")
