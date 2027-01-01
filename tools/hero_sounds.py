"""Mixes the sounds of the superheroes out of free recordings (all CC0) and writes them as ogg files into the mod.

    python3 tools/hero_sounds.py <folder with the unpacked npm packages "gse" and "fm">

gse is game-sound-effects 0.2.6, fm is @fastmotion/sfx 0.7.0; see docs/klang-quellen.md.
"""
import json
import pathlib
import subprocess
import sys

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

SOUNDS = {
    # everybody
    "land": [L(HIT + "deep-hard", 0.8), L(OGA + "ground_slam-1", 0.7, 0.8)],
    "slam": [L(CINE + "slam-massive", 1), L(OGA + "ground_slam-1", 0.8, 0.6), L(BOOM + "boom-hit-strong", 0.8, 0.8)],
    "ready": [L(RISE + "riser-1s-soft", 0.5), L("f:shimmers/shimmer-short-bright", 0.8, 1, 0.7), L(BOOM + "boom-hit-medium", 0.7, 1, 0.9)],
    "reel": [L(MECH + "ratchet-light", 0.9, 1.3)],
    "reel_stop": [L(MECH + "switch-heavy", 0.9, 0.9), L(CINE + "drum-big", 0.6, 1.2), L("f:shimmers/shimmer-medium-sparkle", 0.5, 1, 0.1)],
    "hit": [L(IMPACT + "impactPunch_heavy_002", 1, 0.9), L(HIT + "heavy-hard", 0.6)],
    "hit_light": [L(IMPACT + "impactPunch_medium_001", 1), L(HIT + "light-hard", 0.4)],
    "finish": [L(CINE + "slam-big", 1), L(CINE + "metal-massive", 0.4, 0.8), L(BOOM + "bass-sub-drop-long", 0.6, 1, 0.1)],
    "slow": [L(RISE + "faller-1s-strong", 0.6), L(BOOM + "bass-rumble-medium", 0.6)],
    # Spider-Man
    "web": [L(SWISH + "zip-out-hard", 0.7, 0.85), L(OGA + "whip-1", 0.35, 1.1)],
    "web_hit": [L(OGA + "slap-1", 0.5, 0.9), L(RPG + "cloth2", 0.5)],
    "web_pull": [L(SWISH + "zip-in-hard", 0.9), L(OGA + "spring-2", 0.25, 0.8, 0.1)],
    "swing": [L(WHOOSH + "medium-hard", 0.9, 0.85), L(RPG + "cloth2", 0.4)],
    "flip": [L(WHOOSH + "fast-hard", 0.9, 0.8), L(WHOOSH + "fast-medium", 0.7, 0.9, 0.18), L(RPG + "cloth1", 0.4)],
    "sense": [L(BACK + "short-strong", 0.8), L(OGA + "heartbeat-1", 0.5, 1.1, 0.15)],
    "cocoon": [L(RPG + "cloth3", 0.8), L(OGA + "squish-2", 0.8, 0.8), L(SHAPE + "stretch", 0.7, 0.8, 0.05)],
    "snap": [L("f:interface/click-snap-firm", 1.2), L(IMPACT + "impactWood_light_001", 0.4, 1.7)],
    "web_wave": [L(OGA + "whip-1", 0.8, 0.5), L(CINE + "drum-massive", 0.9), L(SHAPE + "stretch", 0.5, 0.5)],
    # Iron Man
    "repulsor": [L(SCI + "laserLarge_002", 0.45, 0.65), L(HIT + "medium-hard", 0.8)],
    "lock": [L("f:interface/click-toggle-on-firm", 0.7, 1)],
    "missile": [L(SCI + "thrusterFire_002", 0.7, 1.4, 0, 0.9), L(WHOOSH + "medium-hard", 0.8, 1.2), L(MECH + "latch-heavy", 0.5, 1.4)],
    "thrust": [L(SCI + "thrusterFire_000", 0.9, 1.1, 0, 0.7), L(WHOOSH + "fast-hard", 0.7, 0.7)],
    "jet": [L(SCI + "thrusterFire_003", 0.7, 0.7, 0, 1.6)],
    "sonic": [L(BOOM + "boom-hit-strong", 1, 0.9), L(CINE + "thunder-big", 0.7, 1.2), L(WHOOSH + "slow-hard", 0.7, 1.1, 0.05)],
    "suit": [L(MECH + "latch-heavy", 0.9, 0.9), L(IMPACT + "impactMetal_medium_001", 0.6, 1.1), L(MECH + "slider-light", 0.4, 1.3)],
    "suit_done": [L(MECH + "lock-heavy", 1, 0.8), L(DIGI + "power-up", 0.7), L(IMPACT + "impactMetal_heavy_001", 0.6, 0.8)],
    "chest_charge": [L(RISE + "riser-1s-strong", 0.8, 0.85), L(DIGI + "power-up", 0.35, 0.6)],
    "chest_beam": [L(SCI + "laserLarge_004", 0.9, 0.5), L(SCI + "spaceEngineLarge_002", 0.9, 1.3, 0, 5), L(OGA + "electric-1", 0.4, 0.8, 0, 5), L(BOOM + "bass-rumble-long", 0.8), L(BOOM + "bass-rumble-long", 0.8, 1, 2.2)],
    "field": [L(SCI + "forceField_000", 0.9), L(DIGI + "power-up", 0.4, 1.4)],
    "clank": [L(IMPACT + "impactMetal_medium_003", 0.9, 1.1), L(OGA + "clang-1", 0.3, 1.4)],
    # Hulk
    "roar": [L(OGA + "roar-2", 1, 0.72), L(OGA + "roar-3", 0.6, 0.62), L(BOOM + "bass-rumble-long", 0.7)],
    "grunt": [L(OGA + "roar-4", 1, 0.75), L(OGA + "roar-5", 0.4, 0.65)],
    "smash": [L(CINE + "slam-big", 0.9, 1.1), L(IMPACT + "impactPunch_heavy_000", 1, 0.7), L(OGA + "ground_slam-3", 0.8, 0.7)],
    "clap": [L(OGA + "clap-1", 0.8, 0.6), L(CINE + "thunder-big", 0.9, 1.1), L(BOOM + "boom-hit-strong", 1)],
    "leap": [L(HIT + "deep-hard", 1, 0.8), L(WHOOSH + "slow-hard", 0.9, 0.8, 0.05)],
    "rip": [L(OGA + "ground_slam-1", 0.8, 0.5), L(OGA + "twig_snap-1", 0.5, 0.5), L(BOOM + "bass-rumble-medium", 0.8), L(IMPACT + "impactMining_001", 0.8, 0.7, 0.1)],
    "tear": [L(OGA + "paper-1", 0.8, 0.7), L(RPG + "cloth4", 1, 0.8), L(OGA + "zipper-1", 0.3, 0.6)],
    # Flash
    "spark": [L(OGA + "electric-1", 0.6, 1.5, 0, 0.35), L(WHOOSH + "fast-hard", 0.6, 1.4)],
    "bolt": [L(CINE + "thunder-big", 0.8, 1.6), L(OGA + "electric-1", 0.7, 1.2, 0, 0.8), L(HIT + "medium-hard", 0.6)],
    "vortex": [L(WHOOSH + "medium-hard", 0.7, 1.2, 0.16 * i) for i in range(6)] + [L(OGA + "wind-1", 0.6, 1.5, 0, 1.6)],
    "freeze": [L(RISE + "faller-2s-strong", 0.7, 0.9), L(BOOM + "bass-sub-drop-long", 0.7)],
    "tick": [L(OGA + "heartbeat-1", 0.6, 0.9)],
    "resume": [L(BACK + "short-strong", 0.8), L(CINE + "thunder-massive", 1, 1.2, 0.25), L(BOOM + "boom-hit-strong", 0.8, 1, 0.3)],
    "phase": [L(WHOOSH + "fast-medium", 0.7, 0.8), L(SCI + "forceField_003", 0.2, 0.9)],
    "drum": [L(OGA + "drum-1", 1, 0.8), L(HIT + "heavy-firm", 0.7)],
    # Batman
    "blade": [L(SWISH + "swish-hard", 0.9), L(RPG + "drawKnife2", 0.4, 1.4)],
    "blade_hit": [L(RPG + "knifeSlice", 0.9), L(IMPACT + "impactMetal_light_002", 0.5, 1.4)],
    "cape": [L(OGA + "wing_flap-2", 1, 0.6), L(RPG + "cloth1", 0.7, 0.7)],
    "hook": [L(OGA + "gunshot-2", 0.25, 1.4), L(SWISH + "zip-out-hard", 0.9, 0.8), L(MECH + "latch-light", 0.6)],
    "hook_pull": [L(MECH + "ratchet-heavy", 0.6, 1.4), L(SWISH + "zip-in-medium", 0.7, 0.8)],
    "smoke": [L(OGA + "spray-1", 0.7, 0.8, 0, 1.2), L("f:appear-and-vanish/appear-poof", 0.9, 0.8)],
    "bats": [*[L(OGA + "wing_flap-2", 0.6, 0.9 + 0.1 * (i % 3), 0.16 * i) for i in range(6)]],
    "beep": [L("f:interface/click-tap-firm", 0.7, 1.1)],
    "counter": [L(OGA + "clang-2", 0.6, 1.2), L(IMPACT + "impactPunch_heavy_001", 1), L(WHOOSH + "fast-hard", 0.6)],
    "night": [L(OGA + "bell-1", 0.6, 0.5), L(BOOM + "bass-sub-drop-long", 0.9, 0.8), L(CINE + "drum-massive", 0.7, 0.8), L(OGA + "wing_flap-1", 0.5, 0.8, 0.4)],
    "tap": [L("f:interface/click-tap-firm", 1, 0.8), L(RPG + "cloth1", 0.3, 1.3)],
    "slice": [L(RPG + "knifeSlice2", 1, 0.9), L(SWISH + "swish-hard", 0.8, 1.2), L("f:shimmers/shimmer-short-bright", 0.4, 1.3)],
    # Superman
    "fly": [L(WHOOSH + "slow-hard", 0.9, 0.9), L(HIT + "deep-firm", 0.7)],
    "punch": [L(HIT + "deep-hard", 1), L(IMPACT + "impactPunch_heavy_004", 1, 0.8), L(CINE + "drum-big", 0.5, 1.2)],
    "eyes": [L(SCI + "laserLarge_001", 0.6, 0.6), L(SCI + "spaceEngineSmall_001", 0.8, 1.2, 0, 1.6), L(OGA + "campfire-1", 0.4, 1.3, 0, 1.6)],
    "shout": [L(OGA + "roar-5", 0.35, 0.9), L(BOOM + "boom-drop-strong", 0.9), L(SCI + "lowFrequency_explosion_000", 0.6, 1.2)],
    "ice": [L(OGA + "wind-1", 0.9, 1.3, 0, 1.4), L(OGA + "ice-1", 0.6), L(OGA + "ice-2", 0.5, 1, 0.5)],
    "space": [L("f:logo-stings/sting-airy-long", 0.7, 0.6), L(OGA + "heartbeat-1", 0.6, 0.7), L(OGA + "heartbeat-1", 0.6, 0.7, 1.1)],
    "reentry": [L(WHOOSH + "slow-hard", 0.8, 0.5), L(OGA + "wind-1", 0.7, 1.6), L(SCI + "thrusterFire_001", 0.8, 0.7, 0, 3), L(RISE + "riser-2s-strong", 0.6)],
    "meteor": [L(CINE + "thunder-massive", 1, 0.8), L(CINE + "slam-massive", 1, 0.8), L(SCI + "lowFrequency_explosion_001", 1, 0.8), L(BOOM + "bass-sub-drop-long", 1, 0.8, 0.2)],
    # Ant-Man
    "shrink": [L(WHOOSH + "fast-medium", 0.8, 0.9), L(RPG + "cloth1", 0.35, 1.1)],
    "grow": [L(WHOOSH + "medium-hard", 0.8, 0.7), L(HIT + "deep-firm", 0.5, 0.9, 0.12)],
    "ants": [L(OGA + "leaves-1", 0.5, 1.1), L(OGA + "leaves-3", 0.4, 1.2, 0.3), L(OGA + "leaves-2", 0.3, 1.15, 0.6)],
    "small_hit": [L(IMPACT + "impactPunch_medium_003", 1, 1.1)],
    # Venom
    "slime": [L(OGA + "squish-4", 0.7, 0.6), L(RPG + "cloth1", 0.3, 0.7)],
    "claw": [L(WHOOSH + "fast-hard", 0.7, 0.7), L(RPG + "knifeSlice", 0.35, 0.7), L(HIT + "light-hard", 0.5)],
    "screech": [L(OGA + "roar-1", 0.9, 0.65), L(OGA + "roar-3", 0.5, 0.55), L(BOOM + "bass-rumble-medium", 0.5)],
    "spread": [L(OGA + "squish-2", 0.6, 0.45), L(OGA + "squish-3", 0.45, 0.42, 0.5), L(BOOM + "bass-rumble-medium", 0.4)],
    "gather": [L(BACK + "short-strong", 0.9, 0.9), L(OGA + "squish-1", 1, 0.6, 0.3), L(BOOM + "boom-hit-medium", 0.9, 1, 0.33)],
    "swallow": [L(OGA + "drink-1", 0.5, 0.5), L(OGA + "squish-4", 0.6, 0.5, 0.2), L(BOOM + "bass-808-short", 0.6, 1, 0.4)],
    "burp": [L(FREE + "burp-2", 1, 0.62)],
}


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


def main():
    source = pathlib.Path(sys.argv[1])
    folder = OUT / "sounds/hero"
    folder.mkdir(parents=True, exist_ok=True)
    path = OUT / "sounds.json"
    events = {k: v for k, v in json.loads(path.read_text()).items() if not k.startswith("hero.")}
    for name, layers in SOUNDS.items():
        wave = soften(mix(source, layers))
        subprocess.run(["ffmpeg", "-v", "error", "-y", "-f", "f32le", "-ac", "1", "-ar", str(RATE), "-i", "-", "-map_metadata", "-1", "-c:a", "libvorbis", "-q:a", "2.5", str(folder / (name + ".ogg"))], input=wave.tobytes(), check=True)
        events["hero." + name] = {"sounds": ["lockout:hero/" + name]}
    path.write_text(json.dumps(events, indent="\t", ensure_ascii=False) + "\n")
    print(len(SOUNDS), "sounds from", len({l[0] for s in SOUNDS.values() for l in s}), "recordings")


if __name__ == "__main__":
    main()
