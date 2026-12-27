"""Calculates the sounds of the e-scooter, the fire extinguisher, the jackhammer and the surf shield and writes them as ogg files into the mod.

    python3 tools/gear_sounds.py

Nothing here is a recording. Loops are made in a circle, so their end fits to their beginning.
"""
import json
import pathlib
import subprocess

import numpy as np

RATE = 44100
ROOT = pathlib.Path(__file__).resolve().parent.parent
OUT = ROOT / "src/main/resources/assets/lockout"
R = np.random.default_rng(7)


def t(seconds):
    return np.arange(int(seconds * RATE)) / RATE


def band(seconds, low, high, soft=0.35):
    """Noise between two pitches. Its end fits to its beginning."""
    n = int(seconds * RATE)
    spectrum = np.fft.rfft(R.standard_normal(n))
    f = np.maximum(np.fft.rfftfreq(n, 1 / RATE), 1)
    spectrum *= np.exp(-(np.log(f / np.sqrt(low * high)) / (np.log(high / low) / 2 * (1 + soft))) ** 4)
    wave = np.fft.irfft(spectrum, n)
    return wave / np.abs(wave).max()


def tone(seconds, pitch, shape=(1,)):
    """Whole waves only, for the same reason."""
    pitch = round(pitch * seconds) / seconds
    x = t(seconds)
    return sum(a * np.sin(2 * np.pi * pitch * (i + 1) * x) for i, a in enumerate(shape))


def ding(seconds, pitch, fade):
    x = t(seconds)
    parts = ((1, 1, 1), (2.02, 0.55, 1.5), (2.98, 0.4, 2.2), (4.17, 0.3, 3), (5.43, 0.22, 4), (6.8, 0.12, 6))
    wave = sum(a * np.sin(2 * np.pi * pitch * k * x + i) * np.exp(-x * fade * q) for i, (k, a, q) in enumerate(parts))
    return wave * np.minimum(1, x * 1500)


def put(out, wave, at, around=False):
    i = int(at * RATE)
    for start in (i, i - len(out)) if around else (i,):
        a, b = max(0, start), min(len(out), start + len(wave))
        if b > a:
            out[a:b] += wave[a - start:b - start]


def motor():
    x = t(2)
    hum = tone(2, 118, (1, 0.5, 0.35, 0.2, 0.12)) * 0.5
    whine = tone(2, 742, (1, 0.3, 0.1)) * 0.22 + tone(2, 1113, (1, 0.2)) * 0.1
    return (hum + whine) * (1 + 0.08 * np.sin(2 * np.pi * 9 * x)) + band(2, 300, 1800) * 0.28


def bell():
    out = np.zeros(int(1.5 * RATE))
    for start in (0, 0.27):
        for i in range(5):
            put(out, ding(0.9, 2093 * (1 if i % 2 == 0 else 1.006), 6.5) * (0.9 if i == 0 else 0.5), start + i * 0.043)
    return out


def skid():
    x = t(2)
    squeal = tone(2, 884, (1, 0.5, 0.35, 0.2)) * (0.5 + 0.5 * np.abs(band(2, 6, 22)))
    return band(2, 700, 4200) * 0.8 + squeal * 0.28 * (1 + 0.3 * np.sin(2 * np.pi * 5 * x)) + band(2, 90, 260) * 0.5


def turbo():
    x = t(0.9)
    rise = np.sin(2 * np.pi * np.cumsum(260 + 900 * (1 - np.exp(-x * 5))) / RATE)
    return (band(0.9, 300, 5200) * np.exp(-x * 3.4) + rise * 0.32 * np.exp(-x * 4.2) + np.sin(2 * np.pi * np.cumsum(150 * np.exp(-x * 9) + 42) / RATE) * np.exp(-x * 7)) * np.minimum(1, x * 90)


def foam():
    return band(2, 1500, 9500) * (0.85 + 0.15 * band(2, 8, 30)) + band(2, 250, 900) * 0.35


def hiss():
    x = t(0.55)
    return band(0.55, 1200, 9000) * np.exp(-x * 9) * np.minimum(1, x * 300)


def hammer():
    out = np.zeros(int(1.0 * RATE))
    for i in range(12):
        x = t(0.16)
        k = 1 + R.uniform(-0.06, 0.06)
        hit = np.sin(2 * np.pi * np.cumsum(165 * k * np.exp(-x * 38) + 58) / RATE) * np.exp(-x * 26) * 1.1
        hit += ding(0.16, 910 * k, 30) * 0.3 + band(0.16, 900, 6500) * np.exp(-x * 60) * 0.7
        put(out, hit * (1 if i % 3 == 0 else 0.86), i / 12, True)
        # The air that is let out in between
        y = t(0.05)
        put(out, band(0.05, 2500, 9000) * np.sin(np.pi * y / 0.05) * 0.16, i / 12 + 0.036, True)
    return out + tone(1, 48, (1, 0.6, 0.4, 0.3, 0.2)) * 0.16


def tick():
    x = t(0.05)
    return (np.sin(2 * np.pi * 2300 * x) * 0.5 + band(0.05, 1800, 7000)) * np.exp(-x * 130)


def surf():
    """Iron-bound wood over gravel."""
    x = t(2)
    grit = band(2, 500, 3200) * (0.7 + 0.3 * np.abs(band(2, 9, 40)))
    return grit * 0.75 + band(2, 120, 420) * 0.9 + tone(2, 233, (1, 0.4, 0.2)) * 0.07 * (1 + 0.4 * np.sin(2 * np.pi * 3 * x))


# name: (sound, loudness)
SOUNDS = {"motor": (motor, 0.7), "bell": (bell, 0.9), "skid": (skid, 0.75), "turbo": (turbo, 0.95), "foam": (foam, 0.75), "hiss": (hiss, 0.9), "hammer": (hammer, 0.95), "tick": (tick, 0.7), "surf": (surf, 0.75)}


def main():
    folder = OUT / "sounds/gear"
    folder.mkdir(parents=True, exist_ok=True)
    path = OUT / "sounds.json"
    events = {k: v for k, v in json.loads(path.read_text()).items() if k not in {"gear." + n for n in SOUNDS}}
    for name, (make, loud) in SOUNDS.items():
        wave = make()
        wave = np.tanh(wave / np.abs(wave).max() * 1.5)
        wave = (wave / np.abs(wave).max() * loud).astype(np.float32)
        subprocess.run(["ffmpeg", "-v", "error", "-y", "-f", "f32le", "-ac", "1", "-ar", str(RATE), "-i", "-", "-map_metadata", "-1", "-c:a", "libvorbis", "-q:a", "3", str(folder / (name + ".ogg"))], input=wave.tobytes(), check=True)
        events["gear." + name] = {"sounds": ["lockout:gear/" + name]}
    path.write_text(json.dumps(events, indent="\t", ensure_ascii=False) + "\n")
    print(len(SOUNDS), "sounds")


if __name__ == "__main__":
    main()
