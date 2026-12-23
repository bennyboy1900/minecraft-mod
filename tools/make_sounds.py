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
Ab = 415.3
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
    "swap.swap": lambda: room(mix((0, 1, sweep(1400, 90, 0.45, 2)), (0, 0.6, noise(0.5, 200, 4000, 5, 0.05)), (0.3, 1, noise(0.5, 25, 160, 6)), (0.34, 0.6, bell(D * 2, 1.2)), (0.4, 0.5, bell(Ab * 2, 1.2))), 0.3, 1.3),
    "swap.warn": lambda: room(mix((0, 1, tone(D, 0.5, 0.01, 6)), (0, 0.8, tone(Ab, 0.5, 0.01, 6)), (0, 0.5, noise(0.4, 30, 200, 8)))),
    "swap.trap": lambda: room(mix((0, 1, noise(0.7, 30, 500, 6)), (0.1, 0.8, brass(D, 0.3)), (0.35, 0.8, brass(F, 0.3)), (0.6, 0.9, brass(D * 2, 0.8)))),
    "market.coin": lambda: room(mix((0, 0.8, bell(A * 8, 0.35, 12)), (0.06, 1, bell(D * 16, 0.5, 9)), (0, 0.2, noise(0.05, 3000, 9000, 40))), 0.12, 0.5),
    "market.jackpot": lambda: room(mix(*[(i * 0.055, 0.8, bell(n, 0.5, 9)) for i, n in enumerate((D * 8, F * 8, A * 8, D * 16, F * 16, A * 16))], (0.32, 0.6, pluck(D * 4, 0.8, 5))), 0.2, 0.9),
    "market.buy": lambda: room(mix((0, 0.8, pluck(D * 4, 0.3, 14)), (0.07, 0.9, pluck(A * 4, 0.35, 12)), (0.02, 0.25, noise(0.08, 800, 4000, 30))), 0.12, 0.5),
    "market.bell": lambda: room(mix((0, 1, bell(D * 4, 2.0, 2.5)), (0, 0.5, bell(A * 4, 1.6, 3)), (0.4, 1, bell(D * 4, 2.0, 2.5)), (0.4, 0.5, bell(F * 4, 1.6, 3))), 0.3, 1.5),
    "event.end": lambda: room(melody([A * 2, F * 2, D * 2], 0.08, bell, 0.6)),
}


def loop(bpm, beats, parts, echo=0.22):
    """A piece without a seam: whatever rings on after the last beat is folded back onto the first. Starts are in beats."""
    beat = 60 / bpm
    size = int(beats * beat * RATE)
    out = np.zeros(size)
    for start, volume, wave in parts:
        at = (int(start * beat * RATE) + np.arange(len(wave))) % size
        np.add.at(out, at, volume * wave)
    x = t(1.2)
    impulse = lowpass(RNG.standard_normal(len(x)), 3800) * np.exp(-5 * x)
    impulse /= np.sqrt(np.sum(impulse ** 2))
    # A product of spectra is a circular convolution, so the echo has no seam either.
    return out + echo * np.fft.irfft(np.fft.rfft(out) * np.fft.rfft(impulse, size), size)


def pad(freq, seconds, bright=1400):
    x = t(seconds)
    wave = sum(np.sin(2 * np.pi * freq * d * n * x + n) / n for n in range(1, 6) for d in (0.997, 1.003))
    return lowpass(wave * np.minimum(x / 0.4, 1) * np.minimum((seconds - x) / 0.5, 1), bright) * 0.4


def bass(freq, seconds):
    return tone(freq, seconds, 0.006, 3.2, ((1, 1), (2, 0.4), (3, 0.18), (4, 0.06)))


KICK = tone(150 * (45 / 150) ** np.minimum(t(0.3) / 0.12, 1), 0.3, 0.002, 11)
SNARE = noise(0.22, 700, 6500, 17) + 0.4 * tone(185, 0.22, 0.002, 22)
HAT = noise(0.06, 6000, 14000, 70)
CLAP = mix(*[(i * 0.012, 0.7, noise(0.16, 900, 5200, 24)) for i in range(3)])


def note(name):
    """a3 is the A below middle C, cs4 the C sharp above it."""
    steps = {"c": 0, "d": 2, "e": 4, "f": 5, "g": 7, "a": 9, "b": 11}
    return 440 * 2 ** ((steps[name[0]] + ("s" in name[1:]) - ("b" in name[1:]) + (int(name[-1]) - 4) * 12 - 9) / 12)


def lobby():
    """Relaxed waiting music: electric piano chords, a walking bass and soft drums."""
    chords = [("d3", "a3", "c4", "f4", "e4"), ("g2", "b3", "f4", "a4", "e4"), ("c3", "b3", "e4", "g4", "d4"), ("a2", "g3", "c4", "e4", "b4")] * 2
    chords += [("f2", "a3", "c4", "e4", "g4"), ("e2", "g3", "b3", "d4", "g4"), ("d3", "a3", "c4", "f4", "e4"), ("c3", "g3", "b3", "e4", "d4"),
               ("f2", "a3", "c4", "e4", "g4"), ("e2", "gs3", "b3", "d4", "e4"), ("a2", "g3", "c4", "e4", "b4"), ("g2", "b3", "f4", "a4", "d4")]
    bpm, parts = 88, []
    beat = 60 / bpm
    lead = {2.5: "a4", 3: "c5", 3.5: "d5", 5: "b4", 6.5: "a4", 7: "g4", 10: "e5", 11: "d5", 11.5: "b4", 13: "c5", 14.5: "b4", 15: "g4",
            18: "f5", 19: "e5", 19.5: "c5", 21: "d5", 22.5: "b4", 25: "g5", 26: "e5", 27.5: "d5", 29: "c5", 30: "a4", 31: "e4",
            33: "c5", 34: "e5", 35.5: "g5", 37: "d5", 38.5: "b4", 41: "a4", 42: "c5", 43: "f5", 43.5: "e5", 45: "b4", 47: "g4",
            49: "c5", 49.5: "e5", 50.5: "a5", 52: "gs5", 54: "e5", 56.5: "c5", 57: "e5", 58: "b4", 60.5: "a4", 62: "b4", 63: "d5"}
    for bar in range(16):
        root, *upper = chords[bar]
        for hit, volume in ((0, 0.3), (1.5, 0.2), (2.75, 0.16)):
            parts += [(bar * 4 + hit + i * 0.02, volume, tone(note(n), beat * 1.7, 0.004, 2.2, ((1, 1), (2, 0.2), (4, 0.12)))) for i, n in enumerate(upper)]
        parts += [(bar * 4 + i, 0.55, bass(note(root) * m, beat * 0.95)) for i, m in ((0, 1), (1.5, 1), (2, 1.5), (3, 2), (3.5, 1.5))]
        parts += [(bar * 4 + i, 0.75, KICK) for i in (0, 2.25)] + [(bar * 4 + i, 0.24, CLAP) for i in (1, 3)]
        parts += [(bar * 4 + i / 2 + (0.06 if i % 2 else 0), 0.1 if i % 2 else 0.05, HAT) for i in range(8)]
    parts += [(at, 0.26, bell(note(n), beat * 2, 3.4)) for at, n in lead.items()]
    return loop(bpm, 64, parts, 0.3)


def auction():
    """A ticking, creeping game show: the pulse never stops and the harmony never quite resolves."""
    bpm, parts = 112, []
    beat = 60 / bpm
    for bar, (root, third, fifth, extra) in enumerate([("a2", "c4", "e4", "gs4"), ("a2", "c4", "f4", "a4"), ("b2", "d4", "gs4", "b4"), ("e2", "b3", "gs4", "d4"),
                                                       ("a2", "c4", "e4", "b4"), ("f2", "c4", "a4", "e4"), ("d3", "d4", "f4", "b4"), ("e2", "b3", "e4", "gs4")]):
        parts += [(bar * 4, 0.24, pad(note(n), beat * 4.4, 900 + 90 * bar)) for n in (third, fifth, extra)]
        parts += [(bar * 4 + i / 2, 0.5 if i % 4 == 0 else 0.33, bass(note(root) * (2 if i in (3, 6) else 1), beat * 0.45)) for i in range(8)]
        parts += [(bar * 4 + i / 4 * 2, 0.17, pluck(note([third, fifth, extra, fifth][i % 4]) * 2, beat * 0.7, 11)) for i in range(8)]
        parts += [(bar * 4 + i, 0.7, KICK) for i in range(4)] + [(bar * 4 + i + 0.5, 0.13, HAT) for i in range(4)]
        parts += [(bar * 4 + i, 0.08, bell(note("e6") if i % 2 == 0 else note("b5"), 0.09, 40)) for i in range(4)]
        if bar % 2: parts += [(bar * 4 + 3, 0.22, CLAP), (bar * 4 + 3.75, 0.14, CLAP)]
    parts += [(31 + i / 4, 0.12 + i * 0.05, SNARE) for i in range(4)]
    return loop(bpm, 32, parts, 0.26)


def ceremony():
    """Fanfare with a beat for the winner."""
    bpm, parts = 124, []
    beat = 60 / bpm
    chords = [("c3", "e4", "g4", "c5"), ("g2", "d4", "g4", "b4"), ("a2", "e4", "a4", "c5"), ("f2", "f4", "a4", "c5")] * 2
    theme = [(0, "g4", 0.75), (0.75, "g4", 0.25), (1, "c5", 1), (2, "e5", 1), (3, "d5", 0.5), (3.5, "c5", 0.5), (4, "d5", 1.5), (5.5, "b4", 0.5), (6, "g4", 2),
             (8, "a4", 0.75), (8.75, "a4", 0.25), (9, "c5", 1), (10, "e5", 1), (11, "g5", 1), (12, "f5", 1.5), (13.5, "e5", 0.5), (14, "d5", 1), (15, "c5", 1),
             (16, "g4", 0.75), (16.75, "g4", 0.25), (17, "c5", 1), (18, "e5", 1), (19, "g5", 1), (20, "g5", 1.5), (21.5, "f5", 0.5), (22, "d5", 2),
             (24, "e5", 1), (25, "d5", 1), (26, "c5", 1), (27, "e5", 1), (28, "f5", 1.5), (29.5, "e5", 0.5), (30, "d5", 1), (31, "b4", 1)]
    parts += [(at, 0.34, brass(note(n), beat * length * 0.96)) for at, n, length in theme]
    parts += [(at, 0.07, bell(note(n) * 2, beat * 1.6, 4)) for at, n, _ in theme]
    for bar, (root, *upper) in enumerate(chords):
        parts += [(bar * 4 + i + 0.5, 0.13, brass(note(n), beat * 0.4)) for i in range(4) for n in upper]
        parts += [(bar * 4 + i / 2, 0.42, bass(note(root) * (2 if i % 2 else 1), beat * 0.45)) for i in range(8)]
        parts += [(bar * 4 + i, 0.75, KICK) for i in (0, 1.5, 2)] + [(bar * 4 + i, 0.3, SNARE) for i in (1, 3)]
        parts += [(bar * 4 + i / 2, 0.09, HAT) for i in range(8)]
    parts += [(30 + i / 4, 0.08 + i * 0.03, SNARE) for i in range(8)]
    return loop(bpm, 32, parts, 0.28)


MUSIC = {"music.lobby": lobby, "music.auction": auction, "music.ceremony": ceremony}


def main():
    index = {}
    for name, make in {**SOUNDS, **MUSIC}.items():
        path = name.replace(".", "/")
        target = OUT / "sounds" / (path + ".ogg")
        target.parent.mkdir(parents=True, exist_ok=True)
        wave = make()
        wave = wave / np.max(np.abs(wave)) * 0.8
        if name not in MUSIC: wave = np.concatenate([wave, np.zeros(200)])
        subprocess.run(["ffmpeg", "-v", "error", "-y", "-f", "s16le", "-ar", str(RATE), "-ac", "1", "-i", "-", "-map_metadata", "-1",
                        "-c:a", "libvorbis", "-q:a", "4", str(target)], input=(wave * 32767).astype("<i2").tobytes(), check=True)
        index[name] = {"subtitle": "subtitles.lockout." + name, "sounds": ["lockout:" + path]} if not name.startswith("ui.") \
            else {"sounds": ["lockout:" + path]}
        if name in MUSIC: index[name] = {"sounds": [{"name": "lockout:" + path, "stream": True}]}
    (OUT / "sounds.json").write_text(json.dumps(index, indent="\t") + "\n")
    print(len(index), "sounds written")


if __name__ == "__main__":
    main()
