"""Mixes the sounds of the exoskeleton from recordings and writes them as ogg files into the mod.

    python3 tools/exo_sounds.py <folder with the unpacked npm packages "gse" and "fm">

The same two packages as in hero_sounds.py, all CC0: locks, latches, sliders and ratchets. Nothing hums by itself.
"""
import importlib.util
import json
import pathlib
import subprocess
import sys

import numpy as np

spec = importlib.util.spec_from_file_location("hero", pathlib.Path(__file__).with_name("hero_sounds.py"))
hero = importlib.util.module_from_spec(spec)
spec.loader.exec_module(hero)
L, RATE, OUT = hero.L, hero.RATE, hero.OUT
MECH, SWISH, WHOOSH, IMPACT, RPG, OGA, HIT = hero.MECH, hero.SWISH, hero.WHOOSH, hero.IMPACT, hero.RPG, hero.OGA, hero.HIT


def arms(first, last, gap):
    """Eight arms one after the other, each with its slider and its latch."""
    out = []
    for i in range(8):
        pitch = first + (last - first) * i / 7
        out += [L(MECH + "slider-light", 0.5, pitch, i * gap), L(MECH + "latch-light", 0.55, pitch, 0.2 + i * gap)]
    return out


# name: (versions, loudness)
SOUNDS = {
    "servo": ([[L(MECH + "slider-light", 0.9, p)] for p in (0.85, 1, 1.15)], 0.5),
    "clank": ([[L(MECH + "latch-heavy", 0.7, 1.1), L(IMPACT + "impactMetal_light_00" + n, 0.35, 0.8)] for n in "012"], 0.7),
    "deploy": ([[L(MECH + "lock-heavy", 1, 0.8), *[(n, v, p, a + 0.25, m) for n, v, p, a, m in arms(0.8, 1.25, 0.09)], L(MECH + "switch-heavy", 0.9, 0.8, 1.2)]], 0.85),
    "fold": ([[*arms(1.25, 0.8, 0.08), L(MECH + "slider-heavy", 0.8, 0.9, 0.7), L(MECH + "lock-heavy", 1, 0.7, 1.05)]], 0.85),
    "whoosh": ([[L(WHOOSH + "fast-medium", 1, 0.85)], [L(WHOOSH + "fast-medium", 1, 1)]], 0.6),
    "blades": ([[L(RPG + "drawKnife1", 0.9), L(RPG + "drawKnife2", 0.7, 1.1, 0.12), L(MECH + "latch-heavy", 0.6, 1, 0.3)]], 0.75),
}


def drill(source):
    """A real drill, far away and without its whine. The end runs over into the beginning."""
    wave = hero.load(source, "g:opengameart/drill-1").astype(np.float64)
    wave = np.interp(np.arange(0, len(wave), 0.6), np.arange(len(wave)), wave)
    middle, length, over = len(wave) // 2, int(0.9 * RATE), int(0.25 * RATE)
    part = wave[max(0, middle - (length + over) // 2):][:length + over]
    length = len(part) - over
    out, k = part[:length].copy(), np.linspace(0, 1, over)
    out[:over] = part[:over] * np.sqrt(k) + part[length:] * np.sqrt(1 - k)
    spectrum, hertz = np.fft.rfft(out), np.fft.rfftfreq(len(out), 1 / RATE)
    return np.fft.irfft(spectrum / np.sqrt(1 + (hertz / 1400) ** 4), len(out))


def main():
    source = pathlib.Path(sys.argv[1])
    folder = OUT / "sounds/exo"
    folder.mkdir(parents=True, exist_ok=True)
    for old in folder.glob("*.ogg"):
        old.unlink()
    path = OUT / "sounds.json"
    events = {k: v for k, v in json.loads(path.read_text()).items() if not k.startswith("exo.") or k[4:] in SOUNDS or k == "exo.drill"}
    made = {name: ([hero.soften(hero.mix(source, v)) for v in versions], loud) for name, (versions, loud) in SOUNDS.items()}
    made["drill"] = ([drill(source)], 0.5)
    for name, (waves, loud) in made.items():
        files = []
        for i, wave in enumerate(waves):
            wave = (wave / np.abs(wave).max() * loud).astype(np.float32)
            file = name + (f"_{i}" if len(waves) > 1 else "")
            subprocess.run(["ffmpeg", "-v", "error", "-y", "-f", "f32le", "-ac", "1", "-ar", str(RATE), "-i", "-", "-map_metadata", "-1", "-c:a", "libvorbis", "-q:a", "3", str(folder / (file + ".ogg"))], input=wave.tobytes(), check=True)
            files.append("lockout:exo/" + file)
        events["exo." + name] = {"sounds": files}
    path.write_text(json.dumps(events, indent="\t", ensure_ascii=False) + "\n")
    print(len(made), "sounds")


if __name__ == "__main__":
    main()
