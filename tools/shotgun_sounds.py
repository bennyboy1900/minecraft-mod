"""Cuts the sounds of the shotgun out of recordings of real ones and writes them as ogg files into the mod.

    python3 tools/shotgun_sounds.py <folder with the recordings, each named after its number on freesound.org>

All of them are CC0, see docs/klang-quellen.md. The gun in the game breaks open and has two barrels, so there is nothing to pump.
"""
import pathlib
import subprocess
import sys

import numpy as np

RATE = 44100
OUT = pathlib.Path(__file__).resolve().parent.parent / "src/main/resources/assets/lockout/sounds/gun"

# Each layer: recording, from and to in seconds, volume, pitch, when it starts.
SOUNDS = {
    # A Beretta from close by, a second gun for the weight, and the long way back from an old film recording.
    "blast": (1.5, [("382219", 0.02, 1.0, 1, 0.92, 0), ("473846", 0.02, 1.6, 0.8, 0.85, 0), ("486055", 0.24, 1.7, 0.4, 0.95, 0.01)]),
    "open": (0.34, [("171623", 0.17, 0.52, 1, 1, 0)]),
    "casing": (0.5, [("436070", 1.63, 2.1, 1, 1.05, 0), ("522296", 0.16, 0.4, 0.5, 1, 0.14)]),
    "shell": (0.2, [("522286", 2.36, 2.56, 1, 0.95, 0)]),
    "close": (0.34, [("513350", 2.97, 3.3, 1, 0.95, 0)]),
}


def load(source, name):
    file = next(source.glob(name + ".*"))
    raw = subprocess.run(["ffmpeg", "-v", "error", "-i", str(file), "-f", "f32le", "-ac", "1", "-ar", str(RATE), "-"], check=True, capture_output=True).stdout
    return np.frombuffer(raw, np.float32)


def main():
    source = pathlib.Path(sys.argv[1])
    for name, (seconds, layers) in SOUNDS.items():
        out = np.zeros(int(seconds * RATE))
        for file, a, b, volume, pitch, at in layers:
            wave = load(source, file)[int(a * RATE):int(b * RATE)]
            # The layers have to hit together, so each begins at its own first loud moment.
            first = np.nonzero(np.abs(wave) > 0.25 * np.abs(wave).max())[0][0]
            wave = wave[max(0, first - 60):]
            wave = np.interp(np.arange(0, len(wave), pitch), np.arange(len(wave)), wave) / np.abs(wave).max() * volume
            fade = min(len(wave), int(0.06 * RATE))
            wave[-fade:] *= np.linspace(1, 0, fade)
            start = int(at * RATE)
            n = min(len(wave), len(out) - start)
            out[start:start + n] += wave[:n]
        if name == "blast":
            # Real shots are far louder than any file can be. Pressed together it still feels that way.
            out = np.tanh(out / np.abs(out).max() * 2.6)
        out[-400:] *= np.linspace(1, 0, 400)
        wave = (out / np.abs(out).max() * (0.74 if name == "blast" else 0.9)).astype(np.float32)
        subprocess.run(["ffmpeg", "-v", "error", "-y", "-f", "f32le", "-ac", "1", "-ar", str(RATE), "-i", "-", "-map_metadata", "-1", "-c:a", "libvorbis", "-q:a", "4", str(OUT / (name + ".ogg"))], input=wave.tobytes(), check=True)


if __name__ == "__main__":
    main()
