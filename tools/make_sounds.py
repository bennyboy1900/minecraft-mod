#!/usr/bin/env python3
"""Synthesises every sound of the mod, so that no foreign samples are needed. Requires numpy and ffmpeg.

Usage: python3 tools/make_sounds.py   (run from the repository root)
"""
import json
import pathlib
import subprocess

import numpy as np

RATE = 44100
OUT = pathlib.Path("src/main/resources/assets/lockout")
RNG = np.random.default_rng(7)
C, D, E, F, G, A, B = 261.63, 293.66, 329.63, 349.23, 392.0, 440.0, 493.88


def t(seconds):
    return np.arange(int(seconds * RATE)) / RATE


def tone(freq, seconds, attack=0.004, decay=6.0, partials=((1, 1), (2, 0.35), (3, 0.12))):
    x = t(seconds)
    phase = 2 * np.pi * np.cumsum(np.broadcast_to(freq, x.shape)) / RATE
    wave = sum(a * np.sin(n * phase) for n, a in partials)
    return wave * np.minimum(x / attack, 1) * np.exp(-decay * x) * np.minimum((seconds - x) / 0.01, 1)


def bell(freq, seconds, decay=4.0):
    return tone(freq, seconds, 0.002, decay, ((1, 1), (2.76, 0.4), (5.4, 0.18), (8.93, 0.06)))


def pluck(freq, seconds, decay=9.0):
    return tone(freq, seconds, 0.002, decay, ((1, 1), (2, 0.5), (3, 0.3), (4, 0.15), (5, 0.08)))


def brass(freq, seconds):
    x = t(seconds)
    wave = sum(np.sin(2 * np.pi * freq * n * x) / n for n in range(1, 9))
    envelope = np.minimum(x / 0.04, 1) * np.minimum((seconds - x) / 0.18, 1)
    return lowpass(wave * envelope, 2600) * 0.7


def noise(seconds, low, high, decay=8.0, attack=0.002):
    x = t(seconds)
    raw = RNG.standard_normal(len(x))
    return (lowpass(raw, high) - lowpass(raw, low)) * np.minimum(x / attack, 1) * np.exp(-decay * x) * 2


def lowpass(signal, cutoff):
    spectrum = np.fft.rfft(signal)
    freq = np.fft.rfftfreq(len(signal), 1 / RATE)
    return np.fft.irfft(spectrum / np.sqrt(1 + (freq / cutoff) ** 4), len(signal))


def sweep(start, end, seconds, decay=3.0):
    x = t(seconds)
    return tone(start * (end / start) ** (x / seconds), seconds, 0.01, decay)


def mix(*parts):
    """Each part is (start in seconds, volume, signal)."""
    out = np.zeros(int(max(s + len(w) / RATE for s, _, w in parts) * RATE) + 1)
    for start, volume, wave in parts:
        i = int(start * RATE)
        out[i:i + len(wave)] += volume * wave
    return out


def room(signal, amount=0.25, seconds=0.9):
    """Short diffuse echo, computed by convolution."""
    x = t(seconds)
    impulse = lowpass(RNG.standard_normal(len(x)), 4500) * np.exp(-6 * x)
    impulse /= np.sqrt(np.sum(impulse ** 2))
    size = len(signal) + len(impulse)
    wet = np.fft.irfft(np.fft.rfft(signal, size) * np.fft.rfft(impulse, size), size)
    wet[:len(signal)] += signal / amount
    return wet * amount


def melody(notes, step, voice, length):
    return mix(*[(i * step, 1, voice(n, length)) for i, n in enumerate(notes)])


SOUNDS = {
    "ui.hover": lambda: tone(1250, 0.05, 0.002, 60),
    "ui.click": lambda: mix((0, 1, noise(0.03, 900, 5000, 120)), (0, 0.7, pluck(620, 0.09, 40))),
    "ui.change": lambda: mix((0, 1, pluck(C * 2, 0.12, 25)), (0.045, 0.9, pluck(G * 2, 0.14, 22))),
    "ui.deny": lambda: mix((0, 1, pluck(150, 0.14, 14)), (0.1, 1, pluck(118, 0.2, 12))),
    "ui.join": lambda: room(melody([G, C * 2], 0.08, bell, 0.5)),
    "ui.ready": lambda: room(melody([C * 2, E * 2, G * 2], 0.05, pluck, 0.35)),
    "show.tick": lambda: mix((0, 1, bell(A * 2, 0.35, 14)), (0, 0.4, noise(0.02, 1500, 7000, 160))),
    "show.go": lambda: room(mix((0, 0.9, brass(C, 0.9)), (0, 0.8, brass(G, 0.9)), (0, 0.7, brass(C * 2, 0.9)), (0, 0.9, noise(0.5, 40, 300, 9)))),
    "show.intro": lambda: room(mix((0, 0.9, sweep(60, 220, 1.4, 0.4)), (0, 0.4, noise(1.4, 400, 6000, -1.6, 0.6) * 0.12),
                                   (1.4, 1, brass(C, 1.5)), (1.4, 0.8, brass(G, 1.5)), (1.4, 1, noise(0.9, 30, 220, 5)))),
    "show.reveal": lambda: room(mix((0, 0.5, sweep(300, 900, 0.35, 2)), (0.3, 1, bell(C * 2, 0.9)), (0.36, 0.7, bell(G * 2, 0.9)))),
    "show.reveal_rare": lambda: room(mix((0, 0.5, sweep(250, 1000, 0.4, 2)), *[(0.35 + i * 0.07, 0.8, bell(n, 1.1)) for i, n in enumerate([C * 2, E * 2, G * 2, B * 2])])),
    "show.reveal_legendary": lambda: room(mix((0, 0.9, noise(0.8, 30, 260, 5)), (0, 0.5, sweep(110, 880, 0.8, 1)),
                                              (0.75, 0.8, brass(C, 1.6)), (0.75, 0.7, brass(E, 1.6)), (0.75, 0.7, brass(G, 1.6)),
                                              *[(0.8 + i * 0.08, 0.5, bell(n, 1.4)) for i, n in enumerate([C * 4, E * 4, G * 4, C * 8])]), 0.32, 1.4),
    "show.bid": lambda: mix((0, 1, bell(E * 4, 0.45, 9)), (0, 0.5, pluck(E * 2, 0.2, 18))),
    "show.outbid": lambda: melody([E * 2, C * 2], 0.07, pluck, 0.25),
    "show.final_call": lambda: room(melody([A * 2, A * 2, A * 2], 0.14, bell, 0.4)),
    "show.sold": lambda: room(mix((0, 1.2, noise(0.12, 90, 900, 35)), (0, 1, pluck(95, 0.3, 16)), (0.16, 1.2, noise(0.12, 90, 900, 35)),
                                  (0.3, 0.7, brass(C * 2, 0.8)), (0.3, 0.6, brass(E * 2, 0.8)), (0.3, 0.6, brass(G * 2, 0.8)))),
    "show.passed": lambda: sweep(420, 210, 0.22, 9),
    "play.claim": lambda: room(mix(*[(i * 0.075, 0.9, bell(n, 0.9)) for i, n in enumerate([C * 2, E * 2, G * 2, C * 4])], (0, 0.5, noise(0.1, 60, 500, 30)))),
    "play.claim_other": lambda: room(mix((0, 1, pluck(D, 0.4, 8)), (0.12, 0.9, pluck(A / 2, 0.6, 6)))),
    "play.lead": lambda: room(mix((0, 0.8, brass(G, 0.22)), (0.2, 0.8, brass(G, 0.22)), (0.4, 1, brass(C * 2, 0.8)))),
    "play.match_point": lambda: room(mix(*[(i * 0.3, 1.1, noise(0.3, 30, 180, 12)) for i in range(4)], (0.9, 0.7, brass(A / 2, 1.0)), (0.9, 0.6, brass(E, 1.0)))),
    "play.victory": lambda: room(mix((0, 0.8, brass(C * 2, 0.16)), (0.17, 0.8, brass(C * 2, 0.16)), (0.34, 0.8, brass(C * 2, 0.16)), (0.51, 0.9, brass(E * 2, 0.4)),
                                     (0.92, 0.8, brass(D * 2, 0.2)), (1.13, 0.9, brass(E * 2, 0.2)), (1.35, 1, brass(G * 2, 1.4)), (1.35, 0.8, brass(C, 1.4)),
                                     *[(1.4 + i * 0.09, 0.35, bell(n, 1.0)) for i, n in enumerate([G * 4, C * 8, E * 8, G * 8])]), 0.3, 1.4),
    "play.ability": lambda: mix((0, 0.8, sweep(280, 1300, 0.28, 5)), (0, 0.5, noise(0.3, 900, 7000, 10))),
    "play.ability_ready": lambda: melody([G * 2, D * 4], 0.06, pluck, 0.25),
    "event.warn": lambda: room(mix((0, 1, sweep(520, 380, 0.4, 2)), (0.45, 1, sweep(520, 380, 0.45, 2)), (0, 0.6, noise(0.9, 30, 140, 2)))),
    "event.start": lambda: room(mix((0, 0.6, noise(0.5, 300, 5000, 6, 0.1)), (0.08, 1, bell(D * 2, 1.1)), (0.16, 0.9, bell(F * 2, 1.1)), (0.24, 0.9, bell(A * 2, 1.1)))),
    "event.special": lambda: room(mix((0, 1, noise(1.2, 25, 180, 3)), (0, 0.6, sweep(80, 640, 1.0, 1)), (0.9, 0.8, brass(D, 1.4)), (0.9, 0.7, brass(F, 1.4)),
                                      (0.9, 0.7, brass(A, 1.4)), (0.95, 0.5, bell(D * 4, 1.4)), (1.05, 0.5, bell(A * 4, 1.4))), 0.34, 1.6),
    "event.end": lambda: room(melody([A * 2, F * 2, D * 2], 0.08, bell, 0.6)),
}


def main():
    index = {}
    for name, make in SOUNDS.items():
        path = name.replace(".", "/")
        target = OUT / "sounds" / (path + ".ogg")
        target.parent.mkdir(parents=True, exist_ok=True)
        wave = make()
        wave = np.concatenate([wave / np.max(np.abs(wave)) * 0.8, np.zeros(200)])
        subprocess.run(["ffmpeg", "-v", "error", "-y", "-f", "s16le", "-ar", str(RATE), "-ac", "1", "-i", "-", "-map_metadata", "-1",
                        "-c:a", "libvorbis", "-q:a", "4", str(target)], input=(wave * 32767).astype("<i2").tobytes(), check=True)
        index[name] = {"subtitle": "subtitles.lockout." + name, "sounds": ["lockout:" + path]} if not name.startswith("ui.") \
            else {"sounds": ["lockout:" + path]}
    (OUT / "sounds.json").write_text(json.dumps(index, indent="\t") + "\n")
    print(len(index), "sounds written")


if __name__ == "__main__":
    main()
