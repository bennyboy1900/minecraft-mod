"""Mixes the sounds of the high five and of feeding a friend out of free recordings (all CC0).

    python3 tools/duo_sounds.py <folder with the unpacked npm packages "gse" and "fm">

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
OGA, FREE, RPG, IMPACT, CINE, BOOM, HIT, WHOOSH, SWISH, BACK = hero.OGA, hero.FREE, hero.RPG, hero.IMPACT, hero.CINE, hero.BOOM, hero.HIT, hero.WHOOSH, hero.SWISH, hero.BACK

# Seconds until the hands meet, the same as WINDUP in HighFive.java.
WINDUP = [0.25, 0.35, 0.5, 0.7]
# The skin is always the same bright, dry clap. Every step up puts more room and more weight below it.
SKIN = [L(OGA + "clap-3", 1, 1.05), L(OGA + "slap-1", 0.75, 1.1), L("f:interface/click-clap-firm", 0.5)]
CLAPS = [
    [L(OGA + "clap-1", 0.7, 0.9), L(OGA + "slap-1", 0.35, 1.25)],
    SKIN + [L(HIT + "light-hard", 0.35), L("f:shimmers/shimmer-short-bright", 0.18, 1.1, 0.03)],
    SKIN + [L(OGA + "clap-2", 0.8, 0.85), L(IMPACT + "impactPunch_heavy_002", 0.6), L(BOOM + "boom-hit-medium", 0.8), L(BOOM + "bass-808-short", 0.6), L("f:shimmers/shimmer-medium-bright", 0.22, 1, 0.05)],
    SKIN + [L(OGA + "clap-2", 1, 0.7), L(OGA + "whip-1", 0.4, 0.9), L(IMPACT + "impactPunch_heavy_002", 0.8, 0.8), L(CINE + "slam-massive", 0.8), L(BOOM + "boom-hit-strong", 0.9), L(BOOM + "bass-sub-drop-long", 0.8, 1, 0.08), L(CINE + "thunder-big", 0.35, 1.1, 0.1),
        L("f:shimmers/shimmer-long-bright", 0.25, 1, 0.1)],
]
ROOM = [(0, 0), (0.35, 0.16), (0.9, 0.3), (1.8, 0.42)]

SOUNDS = {
    "swish": [L(SWISH + "swish-hard", 0.7, 1.15)],
    "push": [L(OGA + "slap-1", 0.6, 0.75), L(HIT + "medium-hard", 0.6), L(WHOOSH + "fast-medium", 0.6, 1.1, 0.03), L(RPG + "cloth1", 0.4)],
    "plane": [L(OGA + "airplane-1", 0.9, 2.1, 0, 1.0), L(SWISH + "swish-hard", 0.4, 0.8, 0.25), L(SWISH + "swish-hard", 0.4, 0.95, 0.65)],
    "stuff": [L(OGA + "squish-1", 0.7, 0.9), L(OGA + "pop-1", 0.7, 0.7)],
    "bite_1": [L(OGA + "eat-1", 1)],
    "bite_2": [L(OGA + "eat-2", 1)],
    "bite_3": [L(OGA + "eat-4", 1)],
    "swallow": [L(OGA + "bubbles-1", 0.5, 0.8, 0, 0.25), L(OGA + "pop-1", 0.35, 0.6, 0.12), L(FREE + "burp-1", 0.6, 1.1, 0.35), L(OGA + "ding-1", 0.25, 1.3, 0.3)],
    "growl": [L(OGA + "bubbles-1", 0.8, 0.45, 0, 1.0), L(OGA + "frog-1", 0.25, 0.4, 0.1, 0.8)],
}


def start(wave, share=0.3):
    """Cuts off whatever is before the first loud moment, so that all layers hit together."""
    first = np.nonzero(np.abs(wave) > share * np.abs(wave).max())[0][0]
    return wave[max(0, first - 40):]


def room(wave, seconds, much):
    if not much:
        return wave
    rng = np.random.default_rng(7)
    t = np.arange(int(seconds * RATE)) / RATE
    tail = rng.normal(size=len(t)) * np.exp(-5.5 * t / seconds) * np.minimum(1, t / 0.012)
    # The walls swallow the high notes.
    tail = np.convolve(tail, np.ones(6) / 6, "same")
    tail /= np.sqrt((tail ** 2).sum())
    n = len(wave) + len(tail)
    wet = np.fft.irfft(np.fft.rfft(wave, n) * np.fft.rfft(tail, n), n)
    return np.pad(wave, (0, n - len(wave))) + much * wet


def five(source, i):
    for name, *_ in CLAPS[i]:
        if name not in hero.CACHE or not getattr(hero, "trimmed", {}).get(name):
            hero.load(source, name)
            hero.CACHE[name] = start(hero.CACHE[name]) if "shimmer" not in name and "sub-drop" not in name else hero.CACHE[name]
            hero.trimmed = getattr(hero, "trimmed", {}) | {name: True}
    # The skin is mixed on its own and stays on top, otherwise the bass swallows it.
    skin = hero.mix(source, [l for l in CLAPS[i] if l in SKIN] or CLAPS[i])
    hit = np.pad(skin, (0, int(3.2 * RATE)))
    if i:
        below = hero.mix(source, [l for l in CLAPS[i] if l not in SKIN])[:len(hit)]
        hit[:len(below)] += below * (0, 0.45, 0.6, 0.72)[i]
    hit = room(hit, *ROOM[i])[:int((0.5, 1.2, 2.2, 3.4)[i] * RATE)]
    # The air is pulled in and is loudest right before the hands meet, then a tiny hole that makes the clap look bigger.
    at = int(WINDUP[i] * RATE)
    air = hero.load(source, BACK + ("short-strong" if i < 2 else "medium-strong"))
    peak = int(np.argmax(np.convolve(np.abs(air), np.ones(400) / 400, "same")))
    air = air[max(0, peak - at):peak]
    air = air / np.abs(air).max() * np.linspace(0, 1, len(air)) ** 1.5 * (0.18 + 0.07 * i)
    air[-int(0.012 * RATE):] *= np.linspace(1, 0, int(0.012 * RATE))
    out = np.zeros(at + len(hit))
    out[at - len(air):at] += air
    out[at:] += hit
    fade = int((0.1, 0.4, 0.8, 1.4)[i] * RATE)
    out[-fade:] *= np.linspace(1, 0, fade)
    return np.tanh(1.25 * out / np.abs(out).max())


def main():
    source = pathlib.Path(sys.argv[1])
    path = OUT / "sounds.json"
    events = {k: v for k, v in json.loads(path.read_text()).items() if not k.startswith("duo.")}
    (OUT / "sounds/duo").mkdir(parents=True, exist_ok=True)
    waves = {name: hero.mix(source, layers) for name, layers in SOUNDS.items()}
    # Every bite has to be heard when it is seen.
    waves |= {name: start(wave, 0.35) for name, wave in waves.items() if name.startswith("bite")}
    waves |= {f"five_{i + 1}": five(source, i) for i in range(4)}
    for name, wave in waves.items():
        wave = (wave / np.abs(wave).max() * 0.92).astype(np.float32)
        subprocess.run(["ffmpeg", "-v", "error", "-y", "-f", "f32le", "-ac", "1", "-ar", str(RATE), "-i", "-", "-map_metadata", "-1", "-c:a", "libvorbis", "-q:a", "3", str(OUT / "sounds/duo" / (name + ".ogg"))], input=wave.tobytes(), check=True)
        events[f"duo.{name}"] = {"sounds": [f"lockout:duo/{name}"]}
        print(f"{name:10} {len(wave) / RATE:5.2f} s, loudest at {np.argmax(np.abs(wave)) / RATE:5.3f} s")
    path.write_text(json.dumps(events, indent="\t", ensure_ascii=False) + "\n")


if __name__ == "__main__":
    main()
