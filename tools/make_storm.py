#!/usr/bin/env python3
"""The smoke of the tornado as two textures and its roar as an ogg file. Needs Pillow, numpy and ffmpeg.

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


def roar():
    """Like a goods train that never ends: a rumble one feels, the roar over it and a howl on top."""
    s = 8
    wave = band(s, 28, 85) * (1 + 0.35 * slow(s, (3, 7, 11))) + band(s, 90, 420) * 0.85 * (1 + 0.4 * slow(s, (5, 9, 17, 23)))
    wave += band(s, 420, 1500) * 0.4 * (1 + 0.6 * slow(s, (2, 5, 13))) + band(s, 610, 760) * 0.22 * (1 + slow(s, (3, 4, 9)))
    wave = np.tanh(wave / np.abs(wave).max() * 1.9)
    wave = (wave / np.abs(wave).max() * 0.92).astype(np.float32)
    subprocess.run(["ffmpeg", "-v", "error", "-y", "-f", "f32le", "-ac", "1", "-ar", str(RATE), "-i", "-", "-map_metadata", "-1", "-c:a", "libvorbis", "-q:a", "4", str(OUT / "sounds/gear/tornado.ogg")], input=wave.tobytes(), check=True)


pictures()
roar()
path = OUT / "sounds.json"
events = json.loads(path.read_text())
events["gear.tornado"] = {"sounds": ["lockout:gear/tornado"]}
path.write_text(json.dumps(events, indent="\t", ensure_ascii=False) + "\n")
