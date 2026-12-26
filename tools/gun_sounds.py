"""Calculates the sounds of the bow with the minigun and of the shotgun and writes them as ogg files into the mod.

    python3 tools/gun_sounds.py

Nothing here is a recording. The tools are those of gear_sounds.py.
"""
import json
import subprocess

import numpy as np

from gear_sounds import OUT, RATE, band, ding, put, t, tone


def drop(seconds, high, low, fade, quick):
    """A deep hit whose pitch falls."""
    x = t(seconds)
    return np.sin(2 * np.pi * np.cumsum((high - low) * np.exp(-x * quick) + low) / RATE) * np.exp(-x * fade)


def blast():
    x = t(1.5)
    out = drop(1.5, 210, 38, 6, 26) * 1.5
    out += band(1.5, 500, 9000) * np.exp(-x * 34) * 1.6
    out += band(1.5, 120, 1300) * np.exp(-x * 11) * 1.2
    # It comes back from the hills.
    for at, loud in ((0.16, 0.2), (0.31, 0.13), (0.52, 0.08)):
        put(out, band(0.7, 90, 900) * np.exp(-t(0.7) * 7) * loud, at)
    return out * np.minimum(1, x * 4000)


def shot():
    """String, wood and a little powder. Short, because at the end forty of them come every second."""
    x = t(0.2)
    string = sum(a * np.sin(2 * np.pi * 196 * k * x) for k, a in ((1, 0.6), (2.01, 0.45), (3.03, 0.3), (4.9, 0.14))) * np.exp(-x * 34)
    return string + drop(0.2, 260, 70, 30, 50) * 1.1 + band(0.2, 900, 7000) * np.exp(-x * 70) * 0.8


def spin():
    x = t(1)
    out = tone(1, 96, (1, 0.6, 0.4, 0.3)) * 0.35 + tone(1, 412, (1, 0.4, 0.2)) * 0.2 + band(1, 700, 3600) * 0.22
    return out * (1 + 0.35 * np.sin(2 * np.pi * 24 * x))


def click(pitch, loud=1.0):
    x = t(0.12)
    return (ding(0.12, pitch, 46) * 0.5 + band(0.12, 900, 6500) * np.exp(-x * 90)) * loud


def open_():
    out = np.zeros(int(0.32 * RATE))
    put(out, click(1250), 0)
    put(out, click(620, 0.9), 0.07)
    # The empty shells jump out.
    put(out, band(0.12, 600, 3000) * np.exp(-t(0.12) * 30) * 0.5, 0.09)
    return out


def shell():
    out = np.zeros(int(0.22 * RATE))
    put(out, drop(0.1, 420, 180, 40, 40) * 0.9, 0)
    put(out, band(0.09, 1200, 5200) * np.exp(-t(0.09) * 55) * 0.6, 0.01)
    put(out, click(1900, 0.45), 0.055)
    return out


def close():
    out = np.zeros(int(0.35 * RATE))
    put(out, drop(0.2, 240, 85, 24, 40) * 1.1, 0)
    put(out, click(820, 1.1), 0)
    put(out, click(1480, 0.7), 0.045)
    return out


def casing():
    """An empty shell on the floor."""
    out = np.zeros(int(0.5 * RATE))
    for at, loud in ((0, 1), (0.13, 0.55), (0.2, 0.3), (0.25, 0.16)):
        put(out, ding(0.2, 2600 + 300 * at, 34) * loud, at)
    return out


def trick():
    """A small fanfare of bells, for a hit out of the air."""
    out = np.zeros(int(0.9 * RATE))
    for i, pitch in enumerate((1046.5, 1318.5, 1568, 2093)):
        put(out, ding(0.6, pitch, 8) * 0.8, i * 0.055)
    return out


# name: (sound, loudness)
SOUNDS = {"blast": (blast, 0.98), "shot": (shot, 0.85), "spin": (spin, 0.6), "open": (open_, 0.75), "shell": (shell, 0.7), "close": (close, 0.85), "casing": (casing, 0.4), "trick": (trick, 0.7)}


def main():
    folder = OUT / "sounds/gun"
    folder.mkdir(parents=True, exist_ok=True)
    path = OUT / "sounds.json"
    events = {k: v for k, v in json.loads(path.read_text()).items() if not k.startswith("gun.")}
    for name, (make, loud) in SOUNDS.items():
        wave = make()
        wave = np.tanh(wave / np.abs(wave).max() * 1.6)
        wave = (wave / np.abs(wave).max() * loud).astype(np.float32)
        subprocess.run(["ffmpeg", "-v", "error", "-y", "-f", "f32le", "-ac", "1", "-ar", str(RATE), "-i", "-", "-map_metadata", "-1", "-c:a", "libvorbis", "-q:a", "3", str(folder / (name + ".ogg"))], input=wave.tobytes(), check=True)
        events["gun." + name] = {"sounds": ["lockout:gun/" + name]}
    path.write_text(json.dumps(events, indent="\t", ensure_ascii=False) + "\n")
    print(len(SOUNDS), "sounds")


if __name__ == "__main__":
    main()
