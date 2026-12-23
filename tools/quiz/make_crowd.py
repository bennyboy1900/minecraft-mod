#!/usr/bin/env python3
"""The audience of the quiz: cuts, fades and levels real recordings into assets/lockout/sounds/quiz/crowd_*.ogg.

All of them are CC0 clips of the data set FSD50K (https://huggingface.co/datasets/Fhrozen/FSD50k, clips/dev/<number>.wav);
who recorded what is written down in docs/klang-quellen.md.

Usage: python3 tools/quiz/make_crowd.py <folder with the .wav files>     (needs numpy and ffmpeg)
"""
import pathlib
import subprocess
import sys

import numpy as np

RATE = 44100
OUT = pathlib.Path("src/main/resources/assets/lockout/sounds/quiz")
# mood: (clip, from, to, fade out), all in seconds
CLIPS = {
    "clap": [(277021, 0.5, 6.0, 1.5), (277022, 0.6, 6.2, 1.5), (381355, 0.4, 6.4, 1.5), (333386, 0, 5.2, 1.2)],
    "cheer": [(354036, 0, 7.5, 2), (346684, 0.4, 5.5, 1.5), (182571, 0.4, 7, 1.5), (139972, 0, 4.6, 1)],
    "stand": [(354037, 0.6, 15, 5), (381358, 0, 9.8, 3)],
    "gasp": [(333397, 0, 2.6, 0.8), (333412, 0, 1.6, 0.4), (333396, 0, 1.0, 0.2), (324890, 0.8, 3.6, 0.8), (324890, 5.8, 9.2, 0.8)],
    "laugh": [(262978, 0.3, 4.4, 0.8), (262979, 0, 3.6, 0.6), (262980, 0, 5, 1), (262981, 0, 3.4, 0.6), (262982, 0, 2.7, 0.6), (262983, 0, 3, 0.6), (262976, 0, 6, 1.5)],
    "aww": [(124996, 0, 2.0, 0.4)],
    "count": [(424793, 0, 5.4, 1.4)],
    "wave": [(333404, 0, 3.4, 1), (333405, 0, 4.8, 1)],
}


def read(path):
    data = subprocess.run(["ffmpeg", "-v", "error", "-i", path, "-f", "f32le", "-ac", "2", "-ar", str(RATE), "-"], capture_output=True, check=True).stdout
    return np.frombuffer(data, np.float32).reshape(-1, 2).copy()


def main(folder):
    OUT.mkdir(parents=True, exist_ok=True)
    for mood, clips in CLIPS.items():
        for i, (clip, start, end, fade) in enumerate(clips):
            a = read(pathlib.Path(folder) / f"{clip}.wav")[int(start * RATE):int(end * RATE)]
            a -= a.mean(axis=0)
            # As loud as its loudest half second, then softly limited.
            blocks = [np.sqrt((b ** 2).mean()) for b in np.array_split(a, max(1, len(a) * 2 // RATE))]
            a = np.tanh(a * 0.16 / max(blocks) * 1.1) / 1.1
            a[:int(0.02 * RATE)] *= np.linspace(0, 1, int(0.02 * RATE))[:, None]
            tail = min(len(a), int(fade * RATE))
            a[-tail:] *= (np.linspace(1, 0, tail) ** 1.5)[:, None]
            subprocess.run(["ffmpeg", "-v", "error", "-y", "-f", "f32le", "-ac", "2", "-ar", str(RATE), "-i", "-", "-c:a", "libvorbis", "-q:a", "3", "-map_metadata", "-1", OUT / f"crowd_{mood}_{i}.ogg"],
                           input=a.astype(np.float32).tobytes(), check=True)


if __name__ == "__main__":
    main(sys.argv[1])
