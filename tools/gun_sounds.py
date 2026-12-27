"""Calculates the sounds of the bow with the minigun, of the shotgun and of the sniper rifle and writes them as ogg files into the mod.

    python3 tools/gun_sounds.py [name ...]

Nothing here is a recording. The tools are those of gear_sounds.py.
"""
import json
import subprocess
import sys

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


def sniper():
    """A crack, a deep blow behind it, and a long way back from the mountains."""
    x = t(2.6)
    out = drop(2.6, 170, 30, 4.2, 20) * 1.8
    out += band(2.6, 1200, 11000) * np.exp(-x * 42) * 2.2
    out += band(2.6, 90, 1500) * np.exp(-x * 8) * 1.4
    for at, loud in ((0.19, 0.34), (0.38, 0.26), (0.66, 0.18), (1.02, 0.12), (1.45, 0.07)):
        put(out, band(1.1, 70, 1100) * np.exp(-t(1.1) * 4.5) * loud, at)
    return out * np.minimum(1, x * 5000)


def slide(low, high, seconds, end):
    """Steel that runs along steel and stops hard."""
    out = np.zeros(int((seconds + 0.2) * RATE))
    x = t(seconds)
    put(out, band(seconds, low, high) * np.sin(np.pi * np.minimum(1, x / seconds)) * 0.55, 0)
    put(out, click(end, 1.2), seconds * 0.85)
    put(out, drop(0.14, 300, 110, 30, 40) * 0.8, seconds * 0.85)
    return out


def mag_out():
    out = np.zeros(int(0.4 * RATE))
    put(out, click(980), 0)
    put(out, slide(500, 3200, 0.12, 560), 0.05)
    return out


def mag_in():
    out = np.zeros(int(0.45 * RATE))
    put(out, slide(400, 2600, 0.07, 700), 0)
    put(out, drop(0.2, 260, 70, 22, 40) * 1.3, 0.06)
    put(out, click(1350, 1.1), 0.11)
    return out


def hit():
    return click(1750) + band(0.12, 2500, 9000) * np.exp(-t(0.12) * 60) * 0.6


def headshot():
    out = np.zeros(int(0.7 * RATE))
    put(out, click(2100, 1.2), 0)
    put(out, ding(0.65, 2349, 9) * 0.9, 0.01)
    put(out, ding(0.5, 3520, 12) * 0.45, 0.03)
    return out


# name: (sound, loudness)
SOUNDS = {"blast": (blast, 0.98), "shot": (shot, 0.85), "spin": (spin, 0.6), "open": (open_, 0.75), "shell": (shell, 0.7), "close": (close, 0.85), "casing": (casing, 0.4), "trick": (trick, 0.7),
          "sniper": (sniper, 0.98), "bolt_up": (lambda: click(1500), 0.6), "bolt_back": (lambda: slide(900, 5200, 0.1, 760), 0.75), "bolt_forward": (lambda: slide(800, 4600, 0.11, 980), 0.8),
          "bolt_down": (lambda: click(640, 1.2), 0.75), "mag_out": (mag_out, 0.75), "mag_in": (mag_in, 0.85), "hit": (hit, 0.7), "headshot": (headshot, 0.8)}


def main():
    folder = OUT / "sounds/gun"
    folder.mkdir(parents=True, exist_ok=True)
    path = OUT / "sounds.json"
    events = {k: v for k, v in json.loads(path.read_text()).items() if not k.startswith("gun.")}
    for name, (make, loud) in SOUNDS.items():
        events["gun." + name] = {"sounds": ["lockout:gun/" + name]}
        if len(sys.argv) > 1 and name not in sys.argv:
            continue
        wave = make()
        wave = np.tanh(wave / np.abs(wave).max() * 1.6)
        wave = (wave / np.abs(wave).max() * loud).astype(np.float32)
        subprocess.run(["ffmpeg", "-v", "error", "-y", "-f", "f32le", "-ac", "1", "-ar", str(RATE), "-i", "-", "-map_metadata", "-1", "-c:a", "libvorbis", "-q:a", "3", str(folder / (name + ".ogg"))], input=wave.tobytes(), check=True)
    path.write_text(json.dumps(events, indent="\t", ensure_ascii=False) + "\n")
    print(len(SOUNDS), "sounds")


if __name__ == "__main__":
    main()
