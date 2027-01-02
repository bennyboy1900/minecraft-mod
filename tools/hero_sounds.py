"""The mixer behind duo_sounds.py, exo_sounds.py, party_sounds.py and car_sounds.py: it builds sounds out of free recordings (all CC0).

The recordings are in two npm packages, "gse" is game-sound-effects 0.2.6 and "fm" is @fastmotion/sfx 0.7.0; see docs/klang-quellen.md.
The heroes themselves are in tools/sounds.py by now.
"""
import pathlib
import subprocess

import numpy as np

RATE = 44100
ROOT = pathlib.Path(__file__).resolve().parent.parent
OUT = ROOT / "src/main/resources/assets/lockout"
CACHE = {}


def load(source, name):
    if name not in CACHE:
        kind, path = name.split(":")
        file = source / "gse/package/public/sounds" / (path + ".mp3") if kind == "g" else source / "fm/package/sounds" / (path + ".flac")
        raw = subprocess.run(["ffmpeg", "-v", "error", "-i", str(file), "-f", "f32le", "-ac", "1", "-ar", str(RATE), "-"], check=True, capture_output=True).stdout
        CACHE[name] = np.frombuffer(raw, dtype=np.float32)
    return CACHE[name]


def L(name, volume=1.0, pitch=1.0, at=0.0, most=None):
    """@param at seconds, @param most cut off after this many seconds of the result"""
    return name, volume, pitch, at, most


IMPACT, SCI, OGA, RPG, FREE, UI = "g:impact-sounds/", "g:sci-fi-sounds/", "g:opengameart/", "g:rpg-audio/", "g:freesound/", "g:digital-audio/"
CINE, WHOOSH, HIT, SHAPE, BOOM, SWISH, DIGI, MECH, RISE, BACK = ("f:cinematic-hits/cinematic-", "f:whooshes/whoosh-", "f:impacts/impact-", "f:shape-changes/transform-", "f:booms-and-bass/", "f:swishes-and-zips/", "f:digital/digital-",
    "f:mechanical/mechanical-", "f:risers-and-fallers/", "f:reverse-whooshes/reverse-whoosh-")

def mix(source, layers):
    parts = []
    for name, volume, pitch, at, most in layers:
        wave = load(source, name)
        wave = wave / max(1e-4, np.abs(wave).max())
        wave = np.interp(np.arange(0, len(wave), pitch), np.arange(len(wave)), wave) * volume
        if most and len(wave) > most * RATE:
            wave = wave[:int(most * RATE)].copy()
            fade = min(len(wave), int(0.15 * RATE))
            wave[-fade:] *= np.linspace(1, 0, fade)
        parts.append((int(at * RATE), wave))
    out = np.zeros(max(a + len(w) for a, w in parts))
    for a, w in parts:
        out[a:a + len(w)] += w
    out = np.tanh(out / max(1e-4, np.abs(out).max()) * 1.6)
    out[-200:] *= np.linspace(1, 0, 200)
    return (out / np.abs(out).max() * 0.92).astype(np.float32)


def soften(wave):
    """Takes the sharp edge off: whoever plays a hero hears these a hundred times in a minute."""
    spectrum, hertz = np.fft.rfft(wave), np.fft.rfftfreq(len(wave), 1 / RATE)
    wave = np.fft.irfft(spectrum / np.sqrt(1 + (hertz / 3200) ** 4), len(wave))
    wave[:130] *= np.linspace(0, 1, 130)
    fade = min(len(wave), int(0.12 * RATE))
    wave[-fade:] *= np.linspace(1, 0, fade)
    return (wave / np.abs(wave).max() * 0.7).astype(np.float32)
