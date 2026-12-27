#!/usr/bin/env python3
"""Bakes the clouds of the flight event: eight soft puffs with the sun above them, in one picture. Needs numpy and Pillow."""
import os
import numpy as np
from PIL import Image

OUT = os.path.join(os.path.dirname(__file__), '..', 'src/main/resources/assets/lockout/textures/event/sky_clouds.png')
SIZE, DEEP = 256, 96
random = np.random.default_rng(7)


def lattice(cells):
    return random.random((cells + 1, cells + 1, cells + 1), dtype=np.float32)


def noise(shape, cells):
    """Smooth noise between 0 and 1 in a box."""
    grid = lattice(cells)
    index, part = [], []
    for n in shape:
        at = np.linspace(0, cells, n, endpoint=False, dtype=np.float32)
        low = at.astype(int)
        f = at - low
        index.append(low)
        part.append(f * f * (3 - 2 * f))
    total = np.zeros(shape, np.float32)
    for corner in range(8):
        bits = [(corner >> k) & 1 for k in range(3)]
        value = grid[np.ix_(*[index[k] + bits[k] for k in range(3)])]
        w = [part[k] if bits[k] else 1 - part[k] for k in range(3)]
        total += value * w[0][:, None, None] * w[1][None, :, None] * w[2][None, None, :]
    return total


def puff(number):
    shape = (SIZE, SIZE, DEEP)  # down, right, away
    y, x, z = np.meshgrid(*[np.linspace(-1, 1, n, dtype=np.float32) for n in shape], indexing='ij')
    fade = np.clip((1 - np.maximum(abs(x), abs(y))) * 6, 0, 1)
    # So that they fill their field.
    x, y, z = x * 0.84, y * 0.8 + 0.02, z * 0.8
    body = np.full(shape, -1, np.float32)
    # Several round heaps on a flatter ground.
    for _ in range(6 + number % 3):
        cx, cz = random.uniform(-0.45, 0.45), random.uniform(-0.3, 0.3)
        r = random.uniform(0.24, 0.42) * (1 - 0.4 * abs(cx))
        cy = 0.16 - random.uniform(0, 0.34) * (1 - abs(cx))
        flat = np.where(y > cy, 1.7, 1.0)
        body = np.maximum(body, 1 - np.sqrt(((x - cx) / 1.25) ** 2 + ((y - cy) * flat) ** 2 + (z - cz) ** 2) / r)
    rough = sum(noise(shape, c) * a for c, a in ((5, .5), (11, .27), (23, .15), (47, .08)))
    dense = np.clip(body * 1.1 + (rough - 0.52) * 3.1, 0, 1) * fade
    # What is above takes the light away.
    shade = np.exp(-np.cumsum(dense, axis=0) * 0.042)
    lit = 0.68 + 0.36 * shade
    lit *= 0.94 + 0.12 * rough
    step = dense * 0.085
    through = np.exp(-np.cumsum(step, axis=2))
    before = np.concatenate([np.ones(shape[:2] + (1,), np.float32), through[:, :, :-1]], axis=2)
    seen = before - through
    alpha = seen.sum(axis=2)
    light = (seen * lit).sum(axis=2) / np.maximum(alpha, 1e-3)
    light = np.where(alpha > 0.004, light, 0.8)
    cool = np.array([0.80, 0.88, 1.0]), np.array([1.0, 0.985, 0.96])
    colour = cool[0] + (cool[1] - cool[0]) * np.clip((light - 0.45) * 2, 0, 1)[..., None]
    picture = np.concatenate([np.clip(colour * light[..., None] * 1.02, 0, 1), alpha[..., None]], axis=2)
    return (picture * 255 + random.random(picture.shape)).clip(0, 255).astype(np.uint8)


sheet = np.zeros((SIZE * 2, SIZE * 4, 4), np.uint8)
for n in range(8):
    sheet[n // 4 * SIZE:(n // 4 + 1) * SIZE, n % 4 * SIZE:(n % 4 + 1) * SIZE] = puff(n)
Image.fromarray(sheet, 'RGBA').save(OUT)
print(OUT, os.path.getsize(OUT))
