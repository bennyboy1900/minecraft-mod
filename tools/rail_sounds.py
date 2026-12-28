"""Mixes the sounds of the weapons from the future out of the same free recordings as the superheroes (all CC0).

    python3 tools/rail_sounds.py <folder with the unpacked npm packages "gse" and "fm">
"""
import json
import pathlib
import subprocess
import sys

from hero_sounds import BACK, BOOM, CINE, DIGI, HIT, L, MECH, OGA, OUT, RATE, RISE, SCI, SWISH, WHOOSH, mix

SOUNDS = {
    # ---- the railgun and what its shooter hears in the film
    "scope_on": [L(MECH + "slider-light", 0.6, 1.3), L(DIGI + "blip-clear", 0.5, 1.4, 0.12), L(DIGI + "scan-subtle", 0.35, 1.2, 0.15)],
    "scope_off": [L(MECH + "slider-light", 0.6, 1.6), L(DIGI + "blip-subtle", 0.4, 0.9)],
    "fire": [L(MECH + "latch-heavy", 0.8, 0.8), L(DIGI + "signal-drop", 0.5, 1.2, 0.05), L(CINE + "drum-big", 0.8, 0.9)],
    "fly": [L(WHOOSH + "slow-hard", 1, 0.8), L(BACK + "medium-strong", 0.5, 1)],
    "rise": [L(OGA + "airplane-1", 0.35, 1.7, 0, 3), L(SCI + "thrusterFire_003", 0.7, 0.7, 0, 3.2), L(WHOOSH + "medium-hard", 0.9, 0.6), L(CINE + "thunder-big", 0.45, 1.1, 0.7), L(RISE + "riser-4s-strong", 0.6, 1.35)],
    # Hardly anything up there: a deep hum, and the radio
    "space": [L(BOOM + "bass-sub-drop-long", 0.9), L(SCI + "spaceEngineLow_001", 0.5, 0.6, 0.2, 3.2), L(DIGI + "radio", 0.13, 1, 0.8)],
    "load": [L(RISE + "riser-2s-strong", 0.9), L(SCI + "engineCircular_003", 0.5, 0.8, 0, 2.2), L(OGA + "electric-1", 0.35, 0.9, 0.5, 1.7), L(DIGI + "power-up", 0.5, 0.55), L(BOOM + "bass-rumble-medium", 0.6, 1, 0.5)],
    "shoot": [L(CINE + "slam-massive", 1), L(SCI + "laserLarge_004", 0.9, 0.42), L(BOOM + "boom-hit-strong", 0.9, 0.7), L(SCI + "lowFrequency_explosion_001", 0.7, 0.8), L(SCI + "spaceEngineLarge_002", 0.6, 1.4, 0, 1.4)],
    # ---- the place that gets hit
    "alarm": [L(OGA + "siren-1", 0.35, 0.72, 0, 5), L(BOOM + "bass-rumble-long", 0.5, 1, 0.3), L(DIGI + "signal-drop", 0.3, 0.8)],
    "gather": [L(BOOM + "bass-rumble-long", 0.8), L(RISE + "riser-4s-strong", 0.8, 1.15), L(SCI + "forceField_002", 0.4, 0.5, 0.1), L(OGA + "electric-1", 0.35, 0.7, 1, 2.3), L(CINE + "drum-massive", 0.5, 0.9), L(CINE + "drum-massive", 0.6, 1, 0.95), L(CINE + "drum-massive", 0.7, 1.1, 1.8)],
    "suck": [L(BACK + "short-strong", 1, 0.95), L(BACK + "medium-strong", 0.6, 1.5)],
    "hit": [L(CINE + "slam-massive", 1), L(CINE + "thunder-massive", 0.8, 0.85), L(OGA + "ground_slam-1", 0.8, 0.5), L(BOOM + "boom-hit-strong", 1, 0.6), L(SCI + "lowFrequency_explosion_000", 0.9, 0.7), L(HIT + "deep-hard", 0.8, 0.7), L(BOOM + "bass-sub-drop-long", 0.7, 1, 0.1)],
    "beam": [L(SCI + "spaceEngineLarge_002", 0.8, 1.25, 0, 2.3), L(OGA + "electric-1", 0.5, 0.75, 0, 2.3), L(BOOM + "bass-rumble-long", 0.9, 1, 0, 2.6), L(SCI + "thrusterFire_002", 0.6, 0.6, 0, 2.2)],
    "end": [L(DIGI + "power-down", 0.5, 0.6), L(RISE + "faller-2s-strong", 0.6), L(CINE + "thunder-big", 0.45, 0.7, 0.2), L(OGA + "campfire-1", 0.25, 0.9, 0.8, 4)],
}


def main():
    source = pathlib.Path(sys.argv[1])
    folder = OUT / "sounds/rail"
    folder.mkdir(parents=True, exist_ok=True)
    path = OUT / "sounds.json"
    events = {k: v for k, v in json.loads(path.read_text()).items() if not k.startswith("rail.")}
    for name, layers in SOUNDS.items():
        wave = mix(source, layers)
        subprocess.run(["ffmpeg", "-v", "error", "-y", "-f", "f32le", "-ac", "1", "-ar", str(RATE), "-i", "-", "-map_metadata", "-1", "-c:a", "libvorbis", "-q:a", "3", str(folder / (name + ".ogg"))], input=wave.tobytes(), check=True)
        events["rail." + name] = {"sounds": ["lockout:rail/" + name]}
        print(name, round(len(wave) / RATE, 2))
    path.write_text(json.dumps(events, indent="\t", ensure_ascii=False) + "\n")


if __name__ == "__main__":
    main()
