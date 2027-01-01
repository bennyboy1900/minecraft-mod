"""Makes the silly sounds of the event "The Goofy Pack" and writes them as ogg files into the mod.

    python3 tools/goofy_sounds.py <folder>

Everything is a clip from myinstants.com, downloaded into the folder "mi" inside that folder. See docs/klang-quellen.md.
Which sound of the game becomes which of these is written in GoofySounds.java.
"""
import json
import pathlib
import subprocess
import sys
import urllib.request

import numpy as np

OUT = pathlib.Path(__file__).resolve().parent.parent / "src/main/resources/assets/lockout"
RATE = 44100


def M(name, start=0.0, most=None):
    """A meme from myinstants.com. @param start, most seconds"""
    return name, start, most


def meme(source, clip):
    name, start, most = clip
    file = source / "mi" / (name + ".mp3")
    if not file.exists():
        file.parent.mkdir(exist_ok=True)
        request = urllib.request.Request(f"https://www.myinstants.com/media/sounds/{name}.mp3", headers={"User-Agent": "Mozilla/5.0"})
        file.write_bytes(urllib.request.urlopen(request, timeout=30).read())
    raw = subprocess.run(["ffmpeg", "-v", "error", "-i", str(file), "-f", "f32le", "-ac", "1", "-ar", str(RATE), "-"], check=True, capture_output=True).stdout
    x = np.frombuffer(raw, dtype=np.float32)[int(start * RATE):].astype(np.float64)
    x = x[np.argmax(np.abs(x) > 0.02 * np.abs(x).max()):]
    if most and len(x) > most * RATE:
        x = x[:int(most * RATE)]
        x[-int(0.12 * RATE):] *= np.linspace(1, 0, int(0.12 * RATE))
    return x


# Every name with all its versions. Only memes that people know, nothing made up.
SOUNDS = {
    "pipe": [M("metal-pipe-clang"), M("jixaw-metal-pipe-falling-sound")],
    "boom": [M("vine-boom")],
    "bonk": [M("bonk_7zPAD7C"), M("goofy-bonk")],
    "slap": [M("slap-sound-effect-funny-memes", 0, 0.8), M("slap-oh_LGvkhyt", 0, 1.6)],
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
    "fuse": [M("creeper-aw-man-remastered_cYYKhIl", 0, 2.4)],
    "toot": [M("perfect-fart"), M("dry-fart"), M("fart-meme-sound", 0, 1.5)],
    "burp": [M("burp-sfx_5AG53aq", 0, 1.5), M("loud-burp-goofy", 0, 1.6)],
    "squeak": [M("spongebob-walking-sound-single", 0, 0.4)],
    "boing": [M("cartoon-boing_7vRWDlc"), M("boing_lmke36X", 0, 1.2)],
    "up": [M("cartoon-slide", 0, 1.2)],
    "down": [M("descending-slide-whistle", 0, 1.4)],
    "pop": [M("pop-sound-effect_AsEdnw2", 0, 0.5)],
    "coin": [M("mario_coin_sound", 0, 1)],
    "cash": [M("cash-register-cha-ching_6aNWTGV")],
    "tada": [M("ta-da_yrvBrlS", 0, 2.2)],
    "doorbell": [M("door-bell-sound-effect", 0, 1.6), M("knock-door", 0, 1.4)],
    "flush": [M("toilet_flush", 0, 2.8)],
    "error": [M("windows-error-sound_9PcNR0C"), M("windows-xp-critical-error-full-version")],
    "duck": [M("mac-quack"), M("single-quack-meme", 0, 1)],
    "car_horn": [M("goofy-ahh-car-horn", 0, 1.8), M("la-cucaracha", 0, 2.6)],
    "clown_horn": [M("clown-horn-short", 0, 1.2)],
    "scream": [M("screaming-goat"), M("screaming-beaver", 0, 1.8)],
    "rooster": [M("rooster-screaming-meme", 0, 2.4)],
    "uh_oh": [M("uh-oh_xRepHpt", 0, 1.6)],
    "dog": [M("what-the-dog-doing-vine", 0, 2)],
    "snore": [M("snore-mimimimimimi", 0, 4)],
    "laugh": [M("sitcom-laughing-1", 0, 2.2), M("cat-laugh-meme-1", 0, 2)],
    "gasp": [M("gasp_SJHmiqB", 0, 1.4)],
    "siren": [M("999-social-credit-siren", 0, 2.6)],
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
    events = {k: v for k, v in json.loads(path.read_text()).items() if not k.startswith("goofy.") or k[6:] in SOUNDS}
    for name, versions in SOUNDS.items():
        files = []
        for i, version in enumerate(versions):
            x = finish(meme(source, version))
            file = name + (str(i + 1) if len(versions) > 1 else "")
            subprocess.run(["ffmpeg", "-v", "error", "-y", "-f", "f32le", "-ac", "1", "-ar", str(RATE), "-i", "-", "-map_metadata", "-1", "-c:a", "libvorbis", "-q:a", "3", str(folder / (file + ".ogg"))], input=x.tobytes(), check=True)
            files.append("lockout:goofy/" + file)
        events["goofy." + name] = {"sounds": files}
    path.write_text(json.dumps(events, indent="\t", ensure_ascii=False) + "\n")
    print(sum(map(len, SOUNDS.values())), "sounds")


if __name__ == "__main__":
    main()
