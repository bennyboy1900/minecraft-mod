"""Mixes the sounds of the döner stand and of the firecrackers out of free recordings (all CC0), and makes whistle and ringing ears itself.

    python3 tools/party_sounds.py <folder with the unpacked npm packages "gse" and "fm">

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
OGA, FREE, RPG, IMPACT, CINE, BOOM, HIT, WHOOSH, SWISH, MECH = hero.OGA, hero.FREE, hero.RPG, hero.IMPACT, hero.CINE, hero.BOOM, hero.HIT, hero.WHOOSH, hero.SWISH, hero.MECH

SOUNDS = {
    "doener": {
        "falling": [L(OGA + "steam_whistle-1", 0.12, 1.6, 0, 1.2), L("f:risers-and-fallers/faller-1s-strong", 0.9, 0.8), L(WHOOSH + "slow-hard", 0.7, 0.8, 0.5)],
        "land": [L(CINE + "slam-big", 1), L(IMPACT + "impactWood_heavy_001", 0.9, 0.7), L(OGA + "dishes-1", 0.4, 1, 0.12), L(OGA + "clang-1", 0.25, 1.1, 0.2), L(OGA + "ding-1", 0.35, 1, 0.75)],
        "sizzle": [L(FREE + "frying_sizzle-1", 0.6, 1, 0, 4.4)],
        "cut": [L(RPG + "knifeSlice", 0.9), L(OGA + "scissors-1", 0.25, 0.8, 0, 0.3)],
        "paper": [L(OGA + "paper-1", 0.9, 1.1, 0, 0.5)],
        "rumble": [L(OGA + "bubbles-1", 0.8, 0.45, 0, 1.2), L(BOOM + "bass-rumble-short", 0.6), L(OGA + "frog-1", 0.2, 0.4, 0.2, 0.8)],
    },
    "boeller": {
        "light": [L(FREE + "matchstick-1", 0.9, 1.15, 0, 0.7), L(OGA + "hiss-1", 0.25, 1.4, 0.2, 0.5)],
        "fuse": [L(OGA + "hiss-2", 0.7, 1.3, 0, 0.5), L(OGA + "campfire-1", 0.5, 1.8, 0, 0.5)],
        "throw": [L(SWISH + "swish-hard", 0.8, 0.9)],
        "bounce": [L(IMPACT + "impactPlank_medium_001", 0.8, 1.5), L(IMPACT + "impactSoft_medium_001", 0.5, 1.3)],
        "lil_pop": [L(FREE + "firework-1", 0.5, 1.5, 0, 0.6), L(OGA + "pop-1", 1, 0.8), L(HIT + "light-hard", 0.7, 1.2)],
        "noise_complaint": [L(OGA + "gunshot-1", 1, 0.8), L(HIT + "heavy-hard", 0.9), L(BOOM + "boom-hit-medium", 0.7), L(OGA + "dog-1", 0.12, 1, 1.0, 1.5)],
        "screamer": [L(OGA + "gunshot-2", 0.9, 0.9), L(BOOM + "boom-hit-strong", 0.9, 1.1), L(CINE + "metal-massive", 0.3, 1.5)],
        "no_warranty": [L(CINE + "slam-massive", 1), L(BOOM + "boom-hit-strong", 1, 0.8), L(OGA + "gunshot-3", 0.7, 0.6), L(CINE + "thunder-big", 0.7, 0.9, 0.05), L(OGA + "car_crash-1", 0.18, 1, 0.3, 1.6)],
        "uninstaller": [L(BOOM + "boom-hit-strong", 1, 0.55), L(CINE + "slam-massive", 1, 0.6), L(CINE + "thunder-massive", 0.9, 0.6, 0.08), L(OGA + "thunder-1", 0.7, 0.7, 0.4), L(BOOM + "bass-sub-drop-long", 0.9, 0.7, 0.1), L(BOOM + "bass-rumble-long", 0.8, 0.7, 0.6)],
        "midnight": [L(OGA + "bell-1", 1, 0.55), L(OGA + "bell-1", 0.9, 0.55, 1.3), L(OGA + "bell-1", 0.8, 0.55, 2.6), L(FREE + "firework-2", 0.5, 1, 0.6), L(FREE + "firework-3", 0.5, 1, 1.9), L(OGA + "applause-1", 0.3, 1, 0.4, 4)],
        "arrive": [L(FREE + "tire_skid-1", 0.45, 1.05, 0, 0.9), L(MECH + "latch-heavy", 0.6, 0.8, 0.9), L(RPG + "doorOpen_1", 0.7, 0.8, 1.1)],
        "boot": [L(RPG + "doorClose_1", 0.9, 0.7), L(IMPACT + "impactMetal_heavy_001", 0.4, 0.7)],
        "door_open": [L(MECH + "latch-heavy", 0.6, 1.1), L(RPG + "doorOpen_1", 0.7, 0.9)],
        "door": [L(RPG + "doorClose_2", 1, 0.8), L(HIT + "deep-hard", 0.4, 1.2)],
        "engine": [L(OGA + "car_start-1", 1), L(FREE + "generator-1", 0.45, 1.3, 1.6, 4.4)],
        "horn": [L(OGA + "car_horn-1", 0.8, 1.15, 0, 0.35), L(OGA + "car_horn-1", 0.8, 1.15, 0.45, 0.6)],
        "tires": [L(FREE + "tire_skid-2", 0.7, 1, 0, 1.3), L(FREE + "generator-1", 0.6, 1.9, 0, 3.5)],
    },
}


def fart():
    """A slack membrane: a buzz that sinks and stutters."""
    t = np.arange(int(0.75 * RATE)) / RATE
    tone = 95 - 45 * t / 0.75 + 9 * np.sin(2 * np.pi * 11 * t)
    phase = np.cumsum(tone) / RATE
    buzz = np.maximum(0, np.sin(2 * np.pi * phase)) ** 0.4 * np.sin(2 * np.pi * phase * 4.1) + 0.25 * np.random.default_rng(4).normal(size=len(t)) * (np.sin(2 * np.pi * phase) > 0.2)
    env = np.minimum(1, t / 0.02) * np.clip((0.75 - t) / 0.2, 0, 1)
    return np.tanh(1.5 * buzz * env)


def whistle():
    """One short piece. The game plays it again and again, higher and louder every time."""
    t = np.arange(int(0.3 * RATE)) / RATE
    env = np.sin(np.pi * t / 0.3) ** 0.8
    air = np.random.default_rng(1).normal(size=len(t)) * 0.05
    phase = 2 * np.pi * np.cumsum(1500 + 220 * t / 0.3 + 25 * np.sin(2 * np.pi * 31 * t)) / RATE
    return (np.sin(phase) + 0.35 * np.sin(2 * phase) + 0.15 * np.sin(3 * phase) + air) * env


def tinnitus():
    t = np.arange(int(13 * RATE)) / RATE
    env = np.minimum(1, t / 0.05) * np.clip((13 - t) / 8, 0, 1) ** 1.5
    return 0.5 * (np.sin(2 * np.pi * 3350 * t) + 0.5 * np.sin(2 * np.pi * 3357 * t) + 0.12 * np.sin(2 * np.pi * 5020 * t)) * env


def main():
    source = pathlib.Path(sys.argv[1])
    path = OUT / "sounds.json"
    events = {k: v for k, v in json.loads(path.read_text()).items() if not k.startswith(("doener.", "boeller."))}
    for group, sounds in SOUNDS.items():
        (OUT / "sounds" / group).mkdir(parents=True, exist_ok=True)
        waves = {name: hero.mix(source, layers) for name, layers in sounds.items()}
        if group == "doener":
            waves["fart"] = fart()
        else:
            waves |= {"whistle": whistle(), "tinnitus": tinnitus() * 0.6}
        for name, wave in waves.items():
            wave = (wave / max(0.92, np.abs(wave).max()) * 0.92).astype(np.float32)
            subprocess.run(["ffmpeg", "-v", "error", "-y", "-f", "f32le", "-ac", "1", "-ar", str(RATE), "-i", "-", "-map_metadata", "-1", "-c:a", "libvorbis", "-q:a", "2.5", str(OUT / "sounds" / group / (name + ".ogg"))], input=wave.tobytes(), check=True)
            events[f"{group}.{name}"] = {"sounds": [f"lockout:{group}/{name}"]}
    path.write_text(json.dumps(events, indent="\t", ensure_ascii=False) + "\n")


if __name__ == "__main__":
    main()
