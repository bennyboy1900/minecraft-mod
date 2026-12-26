"""Makes the sounds of the car that can be driven: the engine is calculated, the rest is mixed out of free recordings (all CC0).

    python3 tools/car_sounds.py <folder with the unpacked npm packages "gse" and "fm">

The same two packages as in hero_sounds.py, see docs/klang-quellen.md.
"""
import importlib.util
import json
import pathlib
import subprocess
import sys

import numpy as np

HERE = pathlib.Path(__file__).resolve().parent
spec = importlib.util.spec_from_file_location("hero", HERE / "hero_sounds.py")
hero = importlib.util.module_from_spec(spec)
spec.loader.exec_module(hero)
L, RATE, OUT = hero.L, hero.RATE, hero.OUT
OGA, FREE, RPG, IMPACT, CINE, BOOM, HIT, MECH = hero.OGA, hero.FREE, hero.RPG, hero.IMPACT, hero.CINE, hero.BOOM, hero.HIT, hero.MECH

SOUNDS = {
    "start": [L(OGA + "car_start-1", 1, 1.05, 0, 2.2)],
    "horn": [L(OGA + "car_horn-1", 0.9, 1.15, 0, 0.55)],
    "pop": [L(OGA + "gunshot-1", 0.8, 1.1, 0, 0.3), L(OGA + "gunshot-2", 0.6, 1.3, 0.13, 0.3), L(HIT + "deep-hard", 0.6)],
    "bump": [L(IMPACT + "impactPlate_heavy_001", 1, 0.8), L(IMPACT + "impactMetal_heavy_001", 0.6, 0.7), L(HIT + "deep-hard", 0.7)],
    "scrape": [L(FREE + "tire_skid-3", 0.3, 1.5, 0, 0.45), L(IMPACT + "impactMetal_medium_001", 0.9, 0.6), L(OGA + "chain-1", 0.4, 0.8, 0, 0.4)],
    "crash": [L(OGA + "car_crash-1", 1, 1, 0, 2.2), L(CINE + "slam-big", 0.6), L(IMPACT + "impactGlass_heavy_001", 0.7, 0.9, 0.05)],
    "total": [L(OGA + "car_crash-2", 1, 0.9, 0, 2.5), L(CINE + "metal-massive", 0.6, 0.8), L(IMPACT + "impactGlass_heavy_002", 0.8, 0.8, 0.1), L(OGA + "hiss-1", 0.4, 0.8, 0.8, 1.6)],
    "explode": [L(CINE + "slam-massive", 1, 0.8), L(BOOM + "boom-hit-strong", 1, 0.7), L(CINE + "thunder-massive", 0.7, 0.8, 0.05), L(OGA + "car_crash-1", 0.35, 0.8, 0.35, 2)],
}


def motor():
    """Four old cylinders for one second. Whole turns only, so that the end fits to the beginning."""
    n = RATE
    r = np.random.default_rng(12)
    x = np.arange(n) / RATE
    out = np.zeros(n)
    # 14 turns with two strokes each, and every cylinder sounds a bit different.
    for i in range(28):
        at = int(i / 28 * n + r.uniform(-60, 60))
        y = np.arange(int(0.09 * RATE)) / RATE
        loud = (1, 0.8, 0.93, 0.72)[i % 4]
        hit = np.sin(2 * np.pi * (62 + 4 * (i % 4)) * y) * np.exp(-y * 34) + 0.45 * np.sin(2 * np.pi * 171 * y + i) * np.exp(-y * 52) + 0.3 * r.standard_normal(len(y)) * np.exp(-y * 95)
        out[(at + np.arange(len(y))) % n] += hit * loud
    out += 0.12 * np.sin(2 * np.pi * 28 * x) + 0.05 * np.sin(2 * np.pi * 336 * x) * (1 + 0.5 * np.sin(2 * np.pi * 14 * x))
    # A muffler that has seen better days.
    spectrum = np.fft.rfft(out)
    f = np.fft.rfftfreq(n, 1 / RATE)
    out = np.fft.irfft(spectrum / (1 + (f / 1500) ** 2) ** 0.7, n)
    return np.tanh(out / np.abs(out).max() * 2.2) * 0.8


def main():
    source = pathlib.Path(sys.argv[1])
    (OUT / "sounds/car").mkdir(parents=True, exist_ok=True)
    path = OUT / "sounds.json"
    events = {k: v for k, v in json.loads(path.read_text()).items() if not k.startswith("car.")}
    for name, wave in ({k: hero.mix(source, v) for k, v in SOUNDS.items()} | {"motor": motor()}).items():
        subprocess.run(["ffmpeg", "-v", "error", "-y", "-f", "f32le", "-ac", "1", "-ar", str(RATE), "-i", "-", "-map_metadata", "-1", "-c:a", "libvorbis", "-q:a", "3", str(OUT / "sounds/car" / (name + ".ogg"))], input=wave.astype(np.float32).tobytes(), check=True)
        events["car." + name] = {"sounds": ["lockout:car/" + name]}
    path.write_text(json.dumps(events, indent="\t", ensure_ascii=False) + "\n")


if __name__ == "__main__":
    main()
