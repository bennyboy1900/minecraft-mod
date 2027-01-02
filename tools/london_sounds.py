"""Cuts the sounds of the event "London, UK" out of recordings and writes them as ogg files into the mod.

    python3 tools/london_sounds.py <folder with the recordings, each named after its number on freesound.org>

All of them are CC0, see docs/klang-quellen.md.
"""
import json
import pathlib
import subprocess
import sys

import numpy as np

from shotgun_sounds import RATE, load

OUT = pathlib.Path(__file__).resolve().parent.parent / "src/main/resources/assets/lockout"

# Each layer: recording, from and to in seconds, volume, pitch, when it starts. Then how loud the whole thing is and how hard it is pressed.
SOUNDS = {
    "glock": (1.2, [("427592", 0.0, 1.5, 1, 1.0, 0), ("392229", 0.0, 0.9, 0.55, 1.08, 0)], 0.8, 2.2),
    "swish": (0.4, [("344403", 0.5, 0.95, 1, 1.0, 0)], 0.7, 1),
    "stab": (0.5, [("269483", 0.08, 0.4, 1, 0.85, 0), ("344403", 0.5, 0.9, 0.35, 1.1, 0)], 0.9, 1.3),
    "draw": (0.8, [("387957", 0.62, 1.4, 1, 1.1, 0)], 0.6, 1),
    "siren": (7.0, [("159750", 0.6, 7.6, 1, 1.0, 0)], 0.6, 1.5),
}


def main():
    source = pathlib.Path(sys.argv[1])
    folder = OUT / "sounds/london"
    folder.mkdir(parents=True, exist_ok=True)
    path = OUT / "sounds.json"
    events = {k: v for k, v in json.loads(path.read_text()).items() if not k.startswith("london.")}
    for name, (seconds, layers, loud, press) in SOUNDS.items():
        out = np.zeros(int(seconds * RATE))
        for file, a, b, volume, pitch, at in layers:
            wave = load(source, file)[int(a * RATE):int(b * RATE)]
            first = np.nonzero(np.abs(wave) > 0.25 * np.abs(wave).max())[0][0]
            wave = wave[max(0, first - (60 if name != "swish" else 2200)):]
            wave = np.interp(np.arange(0, len(wave), pitch), np.arange(len(wave)), wave) / np.abs(wave).max() * volume
            n = min(len(wave), len(out) - int(at * RATE))
            fade = min(n, int((1.6 if name == "siren" else 0.06) * RATE))
            wave = wave[:n].copy()
            wave[-fade:] *= np.linspace(1, 0, fade)
            out[int(at * RATE):int(at * RATE) + n] += wave
        out = np.tanh(out / np.abs(out).max() * press)
        wave = (out / np.abs(out).max() * loud).astype(np.float32)
        subprocess.run(["ffmpeg", "-v", "error", "-y", "-f", "f32le", "-ac", "1", "-ar", str(RATE), "-i", "-", "-map_metadata", "-1", "-c:a", "libvorbis", "-q:a", "4", str(folder / (name + ".ogg"))], input=wave.tobytes(), check=True)
        events["london." + name] = {"sounds": ["lockout:london/" + name]}
    path.write_text(json.dumps(events, indent="\t", ensure_ascii=False) + "\n")


if __name__ == "__main__":
    main()
