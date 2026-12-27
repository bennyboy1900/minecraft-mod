#!/usr/bin/env python3
"""The sounds of the event "Diseases": cuts, fades and levels real recordings into assets/lockout/sounds/sick/.

All of them are CC0 clips of the data set FSD50K (https://huggingface.co/datasets/Fhrozen/FSD50k, clips/dev/<number>.wav or
clips/eval/<number>.wav); who recorded what is written down in docs/klang-quellen.md. Only the chattering teeth are calculated.

Usage: python3 tools/sick_sounds.py <folder with the .wav files>     (needs numpy and ffmpeg)
"""
import json
import pathlib
import subprocess
import sys

import numpy as np

RATE = 44100
OUT = pathlib.Path("src/main/resources/assets/lockout")


def C(clip, start, end, volume=1.0, pitch=1.0, at=0.0):
    """One layer. @param start, end, at seconds"""
    return clip, start, end, volume, pitch, at


# Every sound of the game has one or several versions, and every version one or several layers.
SOUNDS = {
    "cough": [[C(154434, 0, 0.42)], [C(142603, 1.05, 1.62)], [C(319363, 0, 0.42)], [C(426271, 0.98, 1.45)]],
    "sneeze": [[C(198374, 0.65, 2.2)], [C(142605, 1.0, 1.7)], [C(54505, 1.4, 2.5)]],
    "vomit": [[C(157835, 1.0, 2.9), C(370710, 3.0, 4.6, 0.75, 1, 0.3)], [C(157835, 4.4, 6.1), C(370710, 4.35, 6.0, 0.75, 1, 0.3)]],
    "gurgle": [[C(190580, 0, 1.0, 1, 0.55)], [C(423959, 0.0, 1.1, 1, 0.5)], [C(423959, 2.0, 3.1, 1, 0.45)]],
    "groan": [[C(218894, 0, 0.35, 1, 0.9)], [C(218894, 2.1, 2.6, 1, 0.9)]],
    "yawn": [[C(240139, 1.8, 3.3)], [C(238399, 0.4, 2.0)], [C(202105, 0.2, 2.4)]],
    "mosquito": [[C(188708, 0.6, 3.4)]],
    "scratch": [[C(409608, 0, 0.55, 1, 1.1), C(409608, 0.6, 1.3, 1, 1.25, 0.55), C(409608, 0, 0.55, 1, 1.2, 1.15)]],
    "crack": [[C(395423, 0, 0.5)], [C(249811, 0.9, 1.8, 1, 1.15)]],
    "breath": [[C(238495, 0, 1.4)], [C(238495, 2.7, 4.2)], [C(339182, 0, 1.8)]],
}


def read(folder, layer):
    clip, start, end, volume, pitch, at = layer
    raw = subprocess.run(["ffmpeg", "-v", "error", "-i", str(folder / f"{clip}.wav"), "-f", "f32le", "-ac", "1", "-ar", str(RATE), "-"], capture_output=True, check=True).stdout
    a = np.frombuffer(raw, np.float32)[int(start * RATE):int(end * RATE)].astype(np.float64)
    a = a - a.mean()
    a = np.interp(np.arange(0, len(a) - 1, pitch), np.arange(len(a)), a)
    n, tail = int(0.006 * RATE), int(min(0.12, 0.25 * len(a) / RATE) * RATE)
    a[:n] *= np.linspace(0, 1, n)
    a[-tail:] *= np.linspace(1, 0, tail)
    return np.pad(a / np.abs(a).max() * volume, (int(at * RATE), 0))


def mix(parts):
    out = np.zeros(max(map(len, parts)))
    for part in parts:
        out[:len(part)] += part
    return out


def teeth():
    """Small hard clicks, a little uneven, that come in waves like a shiver does."""
    rng = np.random.default_rng(5)
    out = np.zeros(int(2.1 * RATE))
    t = np.arange(int(0.03 * RATE)) / RATE
    at = 0.05
    while at < 2.0:
        click = sum(a * np.sin(2 * np.pi * f * rng.uniform(0.94, 1.06) * t) * np.exp(-t * k) for f, a, k in ((2300, 1, 260), (3900, 0.6, 340), (1150, 0.5, 210)))
        click = click + rng.normal(size=len(t)) * np.exp(-t * 900) * 0.7
        i = int(at * RATE)
        out[i:i + len(t)] += click[:len(out) - i] * (0.45 + 0.55 * np.sin(np.pi * at / 2.05)) * rng.uniform(0.7, 1)
        at += rng.uniform(0.066, 0.092) * (1.5 if rng.random() < 0.08 else 1)
    return out


def main(folder):
    path = OUT / "sounds.json"
    events = {k: v for k, v in json.loads(path.read_text()).items() if not k.startswith("sick.")}
    (OUT / "sounds/sick").mkdir(parents=True, exist_ok=True)
    waves = {name: [mix([read(folder, layer) for layer in version]) for version in versions] for name, versions in SOUNDS.items()} | {"teeth": [teeth()]}
    for name, versions in waves.items():
        for i, wave in enumerate(versions):
            # As loud as its loudest tenth of a second, then softly limited.
            blocks = [np.sqrt((b ** 2).mean()) for b in np.array_split(wave, max(1, len(wave) * 10 // RATE))]
            wave = np.tanh(wave * 0.24 / max(blocks) * 1.1) / 1.1
            subprocess.run(["ffmpeg", "-v", "error", "-y", "-f", "f32le", "-ac", "1", "-ar", str(RATE), "-i", "-", "-map_metadata", "-1", "-c:a", "libvorbis", "-q:a", "3", str(OUT / f"sounds/sick/{name}_{i}.ogg")],
                           input=wave.astype(np.float32).tobytes(), check=True)
            print(f"{name}_{i:<3} {len(wave) / RATE:5.2f} s, loudest at {np.argmax(np.abs(wave)) / RATE:5.2f} s")
        events[f"sick.{name}"] = {"sounds": [f"lockout:sick/{name}_{i}" for i in range(len(versions))]}
    path.write_text(json.dumps(events, indent="\t", ensure_ascii=False) + "\n")


if __name__ == "__main__":
    main(pathlib.Path(sys.argv[1]))
