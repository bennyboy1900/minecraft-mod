"""Calculates the sounds of the exoskeleton and writes them as ogg files into the mod.

    python3 tools/exo_sounds.py

Nothing here is a recording. Loops are made in a circle, so their end fits to their beginning.
"""
import importlib.util
import json
import pathlib
import subprocess

import numpy as np

spec = importlib.util.spec_from_file_location("gear", pathlib.Path(__file__).with_name("gear_sounds.py"))
gear = importlib.util.module_from_spec(spec)
spec.loader.exec_module(gear)
RATE, OUT, t, band, tone, ding, put = gear.RATE, gear.OUT, gear.t, gear.band, gear.tone, gear.ding, gear.put


def sweep(seconds, start, end, shape=(1, 0.45, 0.3, 0.12)):
    """A motor that changes its speed on the way."""
    x = t(seconds)
    turn = np.cumsum(start + (end - start) * (0.5 - 0.5 * np.cos(np.pi * x / seconds))) / RATE
    return sum(a * np.sin(2 * np.pi * turn * (i + 1)) for i, a in enumerate(shape))


def soft(wave, on=0.012, off=0.05):
    x = t(len(wave) / RATE)[:len(wave)]
    return wave * np.minimum(1, x / on) * np.minimum(1, (x[-1] - x) / off)


def servo(start, end, seconds):
    def make():
        grind = sweep(seconds, start, end) * (1 + 0.35 * np.sin(2 * np.pi * 63 * t(seconds)))
        return soft(grind * 0.55 + band(seconds, 1400, 5200) * 0.22 + sweep(seconds, start * 3.02, end * 3.02, (0.25,)))
    return make


def clank(pitch):
    def make():
        out = np.zeros(int(0.5 * RATE))
        x = t(0.07)
        put(out, np.sin(2 * np.pi * np.cumsum(190 * np.exp(-x * 30) + 60) / RATE) * np.exp(-x * 40) * 1.2, 0)
        put(out, ding(0.45, pitch, 13) * 0.4, 0)
        put(out, band(0.05, 1500, 8000) * np.exp(-t(0.05) * 90) * 0.8, 0)
        put(out, ding(0.2, pitch * 1.7, 30) * 0.18, 0.045)
        return out
    return make


def deploy():
    out = np.zeros(int(1.9 * RATE))
    put(out, soft(sweep(0.5, 60, 240)) * 0.7, 0)
    put(out, soft(band(0.45, 1800, 9000)) * 0.45, 0.1)
    for i in range(8):
        put(out, servo(190 + i * 22, 430 + i * 30, 0.34)() * 0.4, 0.28 + i * 0.1)
        put(out, clank(620 + i * 70)() * 0.35, 0.56 + i * 0.1)
    put(out, soft(tone(0.7, 880, (1, 0, 0.3)) + tone(0.7, 1320, (0.6,)), 0.1, 0.5) * 0.18, 1.15)
    return out


def fold():
    out = np.zeros(int(1.7 * RATE))
    for i in range(8):
        put(out, servo(470 - i * 20, 170, 0.36)() * 0.42, i * 0.09)
        put(out, clank(700 - i * 40)() * 0.3, 0.36 + i * 0.09)
    put(out, soft(band(0.5, 1200, 7000), 0.02, 0.4) * 0.5, 1.05)
    put(out, clank(300)() * 0.8, 1.12)
    return out


def drill():
    x = t(1)
    whine = tone(1, 310, (1, 0.6, 0.45, 0.3, 0.15)) * 0.4 + tone(1, 1240, (1, 0.3)) * 0.13
    grit = band(1, 700, 6000) * (0.6 + 0.4 * np.sign(np.sin(2 * np.pi * 31 * x))) * 0.7
    return whine * (1 + 0.25 * np.sin(2 * np.pi * 31 * x)) + grit + tone(1, 62, (1, 0.6)) * 0.3


def hum():
    x = t(2)
    return tone(2, 74, (1, 0.5, 0.3, 0.12)) * (1 + 0.12 * np.sin(2 * np.pi * 1.5 * x)) + tone(2, 592, (0.12,)) + band(2, 200, 900) * 0.12


def whoosh():
    x = t(0.38)
    air = band(0.38, 350, 2600) * np.sin(np.pi * x / 0.38) ** 2.4
    return air + band(0.38, 2600, 9000) * np.sin(np.pi * x / 0.38) ** 5 * 0.45 + soft(sweep(0.38, 520, 180)) * 0.12


def blades():
    out = np.zeros(int(1.0 * RATE))
    for i in range(4):
        x = t(0.5)
        put(out, ding(0.5, 1500 + i * 260, 7) * 0.3 * np.minimum(1, x * 14) + band(0.5, 4000, 12000) * np.exp(-x * 16) * 0.22, i * 0.075)
        put(out, servo(260 + i * 40, 520, 0.25)() * 0.3, i * 0.075)
    return out


# name: (sounds, loudness)
SOUNDS = {
    "servo": ([servo(210, 480, 0.3), servo(430, 240, 0.34), servo(300, 620, 0.24), servo(520, 330, 0.28)], 0.6),
    "clank": ([clank(540), clank(690), clank(820)], 0.8),
    "deploy": ([deploy], 0.95), "fold": ([fold], 0.95), "drill": ([drill], 0.75), "hum": ([hum], 0.6),
    "whoosh": ([whoosh], 0.8), "blades": ([blades], 0.9),
}


def main():
    folder = OUT / "sounds/exo"
    folder.mkdir(parents=True, exist_ok=True)
    path = OUT / "sounds.json"
    events = {k: v for k, v in json.loads(path.read_text()).items() if not k.startswith("exo.")}
    for name, (makers, loud) in SOUNDS.items():
        files = []
        for i, make in enumerate(makers):
            wave = make()
            wave = np.tanh(wave / np.abs(wave).max() * 1.5)
            wave = (wave / np.abs(wave).max() * loud).astype(np.float32)
            file = name + (f"_{i}" if len(makers) > 1 else "")
            subprocess.run(["ffmpeg", "-v", "error", "-y", "-f", "f32le", "-ac", "1", "-ar", str(RATE), "-i", "-", "-map_metadata", "-1", "-c:a", "libvorbis", "-q:a", "3", str(folder / (file + ".ogg"))], input=wave.tobytes(), check=True)
            files.append("lockout:exo/" + file)
        events["exo." + name] = {"sounds": files}
    path.write_text(json.dumps(events, indent="\t", ensure_ascii=False) + "\n")
    print(len(SOUNDS), "sounds")


if __name__ == "__main__":
    main()
