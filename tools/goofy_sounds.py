"""Makes the silly sounds of the event "The Goofy Pack" and writes them as ogg files into the mod.

    python3 tools/goofy_sounds.py <folder with the unpacked npm packages "gse" and "fm">

The memes are clips from myinstants.com, which are downloaded into the folder "mi" next to the packages. The other recordings come from
the same two packages as in hero_sounds.py (all CC0), the rest is calculated here. See docs/klang-quellen.md.
Which sound of the game becomes which of these is written in GoofySounds.java.
"""
import importlib.util
import json
import pathlib
import subprocess
import sys
import urllib.request

import numpy as np

HERE = pathlib.Path(__file__).resolve().parent
spec = importlib.util.spec_from_file_location("hero", HERE / "hero_sounds.py")
hero = importlib.util.module_from_spec(spec)
spec.loader.exec_module(hero)
L, RATE, OUT = hero.L, hero.RATE, hero.OUT
OGA, FREE, RPG, IMPACT, CINE, BOOM, HIT, SWISH = hero.OGA, hero.FREE, hero.RPG, hero.IMPACT, hero.CINE, hero.BOOM, hero.HIT, hero.SWISH
POP, NOTE = "f:pops/", "f:notifications/notification-"


def M(name, start=0.0, most=None):
    """A meme from myinstants.com. @param start, most seconds"""
    return "meme", name, start, most


def meme(source, clip):
    _, name, start, most = clip
    file = source / "mi" / (name + ".mp3")
    if not file.exists():
        file.parent.mkdir(exist_ok=True)
        request = urllib.request.Request(f"https://www.myinstants.com/media/sounds/{name}.mp3", headers={"User-Agent": "Mozilla/5.0"})
        file.write_bytes(urllib.request.urlopen(request, timeout=30).read())
    raw = subprocess.run(["ffmpeg", "-v", "error", "-i", str(file), "-f", "f32le", "-ac", "1", "-ar", str(RATE), "-"], check=True, capture_output=True).stdout
    x = np.frombuffer(raw, dtype=np.float32)[int(start * RATE):].astype(np.float64)
    if most and len(x) > most * RATE:
        x = x[:int(most * RATE)]
        x[-int(0.12 * RATE):] *= np.linspace(1, 0, int(0.12 * RATE))
    return x


def time(seconds):
    return np.arange(int(seconds * RATE)) / RATE


def wave(freq, t):
    """Phase of a tone whose pitch changes."""
    return 2 * np.pi * np.cumsum(np.broadcast_to(freq, t.shape)) / RATE


def noise(t, seed):
    return np.random.default_rng(seed).normal(size=len(t))


def echo(x, seconds, amount, seed=3):
    """A big empty hall."""
    t = time(seconds)
    tail = noise(t, seed) * np.exp(-5 * t / seconds)
    n = len(x) + len(tail)
    wet = np.fft.irfft(np.fft.rfft(x, n) * np.fft.rfft(tail, n), n)
    dry = np.zeros(n)
    dry[:len(x)] = x
    return dry / np.abs(dry).max() + amount * wet / np.abs(wet).max()


def horn(notes, vibrato=0.0, bend=0.0):
    """Brass from sawtooths. @param notes start, length and pitch of each"""
    out = np.zeros(int((max(a + l for a, l, _ in notes) + 0.05) * RATE))
    for at, length, freq in notes:
        t = time(length)
        f = freq * (1 + vibrato * np.sin(2 * np.pi * 6 * t) * np.minimum(1, t / 0.25)) * (1 - bend * np.clip(t / length, 0, 1) ** 2)
        phase = wave(f, t)
        tone = sum(np.sin(k * phase) / k ** 0.75 * np.minimum(1, t / (0.012 * k)) for k in range(1, 14))
        env = np.minimum(1, t / 0.025) * np.minimum(1, (length - t) / 0.06)
        start = int(at * RATE)
        out[start:start + len(t)] += tone * env
    return out


def whistle(low, high, seconds):
    """Slide whistle."""
    t = time(seconds)
    freq = low * (high / low) ** ((t / seconds) ** 1.3) * (1 + 0.012 * np.sin(2 * np.pi * 7 * t))
    phase = wave(freq, t)
    return (np.sin(phase) + 0.16 * np.sin(2 * phase) + 0.05 * noise(t, 2)) * np.minimum(1, t / 0.03) * np.minimum(1, (seconds - t) / 0.08)


def boing(freq, seconds=0.75):
    """A ruler on the edge of a table."""
    t = time(seconds)
    wobble = freq * (1 + 0.45 * np.exp(-t * 4) * np.sin(2 * np.pi * (9 + 13 * t) * t))
    phase = wave(wobble, t)
    return (np.sin(phase) + 0.6 * np.sin(2 * phase) + 0.4 * np.sin(3 * phase)) * np.exp(-t * 4.5)


def squeak(freq):
    """The shoe of a clown."""
    t = time(0.13)
    phase = wave(freq * (1 + 0.5 * np.sin(np.pi * t / 0.13)), t)
    return (np.sin(phase) + 0.5 * np.sin(2 * phase) + 0.3 * np.sin(3 * phase)) * np.sin(np.pi * t / 0.13) ** 0.6


def fart(seconds, start, end, seed):
    t = time(seconds)
    tone = start + (end - start) * (t / seconds) + 10 * np.sin(2 * np.pi * 9 * t) + 7 * np.sin(2 * np.pi * 23 * t)
    phase = wave(tone, t)
    buzz = np.maximum(0, np.sin(phase)) ** 0.4 * np.sin(4.1 * phase) + 0.2 * noise(t, seed) * (np.sin(phase) > 0.2)
    return np.tanh(1.6 * buzz) * np.minimum(1, t / 0.02) * np.minimum(1, (seconds - t) / 0.12)


# Every name with all its versions: a meme, a mix of recordings or something calculated.
SOUNDS = {
    "pipe": [M("metal-pipe-clang"), M("jixaw-metal-pipe-falling-sound")],
    "boom": [M("vine-boom")],
    "bonk": [M("bonk_7zPAD7C"), M("goofy-bonk")],
    "slap": [[L(OGA + "slap-1", 1), L(IMPACT + "impactPunch_medium_001", 0.4)]],
    "oof": [M("roblox-death-sound_1")],
    "yell": [M("goofy-yell_LvAybRd"), M("wilhelmscream"), M("auuuuuuugh", 0, 2.4)],
    "womp": [M("sadtrombone.swf"), M("emotional-damage-meme"), M("spongebob-fail")],
    "airhorn": [M("airhorn")],
    "bruh": [M("bruh-sound-effect_WstdzdM")],
    "nope": [M("engineer_no01_1"), M("neinnn-timgiohhhhhh", 0, 1.6)],
    "fbi": [M("fbi-open-up-sfx")],
    "taco": [M("taco-bell")],
    "discord": [M("discord-notification")],
    "yoink": [M("yoink")],
    "huh": [M("huh-cat-short")],
    "lego": [M("lego-breaking")],
    "hog": [M("hog-rider")],
    "wow": [M("anime-wow-sound-effect", 0, 3.5), M("hallelujahshort.swf")],
    # Tim Gioh
    "monte": [M("monte-man-yess"), M("monte-man-yesss")],
    "cup": [M("ich-hab-ne-neue-tasse", 0.4, 3.2)],
    "get_out": [M("hol-ihn-raus")],
    "private": [M("auch-das-ist-privat"), M("offentlich-nicht-sagen")],
    "yeah": [M("jaaaaaaa-jaaaaaaa")],
    "what": [M("timgioh-waasss", 0.6, 2.8)],
    # And the rest
    "fuse": [fart(1.5, 70, 330, 2)],
    "toot": [M("perfect-fart"), M("dry-fart"), fart(0.4, 120, 85, 4), fart(0.28, 170, 210, 5), fart(0.55, 95, 60, 6)],
    "burp": [[L(FREE + "burp-1", 1, 0.9)], [L(FREE + "burp-2", 1, 0.8)], [L(FREE + "burp-3", 1)]],
    "squeak": [squeak(1050), squeak(1180), squeak(960), squeak(1290)],
    "boing": [M("cartoon-boing_7vRWDlc"), boing(150), boing(190)],
    "up": [whistle(480, 2100, 0.55)],
    "down": [whistle(2100, 380, 0.7)],
    "pop": [[L(OGA + "pop-1", 1)], [L(OGA + "pop-2", 1)], [L(POP + "pop-small-out", 1)]],
    "coin": [[L("f:money/money-coin-drop", 1, 1.2, 0, 0.6)]],
    "cash": [M("cash-register-cha-ching_6aNWTGV")],
    "tada": [[L(NOTE + "success-fanfare", 1), L("f:celebration/celebration-popper", 0.7, 1, 0.2)]],
    "doorbell": [[L("f:everyday-props/props-doorbell", 1, 1.1, 0, 1.5)], M("knock-door", 0, 1.4)],
    "flush": [M("toilet_flush", 0, 2.8)],
    "error": [M("windows-error-sound_9PcNR0C"), M("windows-xp-critical-error-full-version")],
    "duck": [M("mac-quack"), [L(FREE + "duck-1", 1, 1, 0, 0.9)], [L(FREE + "duck-2", 1, 1, 0, 0.9)]],
    "car_horn": [M("goofy-ahh-car-horn", 0, 1.8), [L(OGA + "car_horn-1", 0.9, 1.1, 0, 0.3), L(OGA + "car_horn-1", 0.9, 1.1, 0.4, 0.5)]],
    "clown_horn": [[L(OGA + "bicycle_horn-1", 1, 1, 0, 1)]],
    "scream": [M("screaming-goat"), M("screaming-beaver", 0, 1.8)],
    "rooster": [[L(FREE + "rooster-1", 1, 1, 0, 2.2)]],
    "monkey": [[L(FREE + "monkey-1", 1, 1, 0, 1.6)]],
    "snore": [M("snore-mimimimimimi", 0, 4), [L(FREE + "snore-1", 1, 1, 0, 2.2)]],
    "laugh": [[L(OGA + "laugh-1", 1, 1.1, 0, 1.8)], [L(OGA + "laugh-2", 1, 1.1, 0, 1.8)]],
    "gasp": [[L(FREE + "gasp-1", 1)], [L(FREE + "gasp-2", 1)]],
    "siren": [[L(OGA + "siren-1", 0.9, 1.2, 0, 2.4)]],
    "doot": [M("skull-trumpet_JuhMvzS")],
}


def finish(x):
    """Without the silence in front, which would make every hit come late, and equally loud."""
    x = np.asarray(x, dtype=np.float64)
    x = x / np.abs(x).max()
    first = np.argmax(np.abs(x) > 0.02)
    x = x[max(0, first - 60):]
    last = len(x) - np.argmax(np.abs(x[::-1]) > 0.004)
    x = x[:last]
    # Loudness of the loudest 50 milliseconds, that is how the ear judges something short.
    block = int(0.05 * RATE)
    power = np.sqrt(np.convolve(x ** 2, np.ones(block) / block, "same").max()) if len(x) > block else np.sqrt(np.mean(x ** 2))
    x = np.tanh(x * 0.36 / power) if power > 0 else x
    x = x / max(1, np.abs(x).max() / 0.92)
    fade = min(300, len(x) // 4)
    x[-fade:] *= np.linspace(1, 0, fade)
    return x.astype(np.float32)


def main():
    source = pathlib.Path(sys.argv[1])
    folder = OUT / "sounds/goofy"
    folder.mkdir(parents=True, exist_ok=True)
    for old in folder.glob("*.ogg"):
        old.unlink()
    path = OUT / "sounds.json"
    events = {k: v for k, v in json.loads(path.read_text()).items() if not k.startswith("goofy.")}
    for name, versions in SOUNDS.items():
        files = []
        for i, version in enumerate(versions):
            x = finish(hero.mix(source, version) if isinstance(version, list) else meme(source, version) if isinstance(version, tuple) else version)
            file = name + (str(i + 1) if len(versions) > 1 else "")
            subprocess.run(["ffmpeg", "-v", "error", "-y", "-f", "f32le", "-ac", "1", "-ar", str(RATE), "-i", "-", "-map_metadata", "-1", "-c:a", "libvorbis", "-q:a", "3", str(folder / (file + ".ogg"))], input=x.tobytes(), check=True)
            files.append("lockout:goofy/" + file)
        events["goofy." + name] = {"sounds": files}
    path.write_text(json.dumps(events, indent="\t", ensure_ascii=False) + "\n")
    print(sum(map(len, SOUNDS.values())), "sounds")


if __name__ == "__main__":
    main()
