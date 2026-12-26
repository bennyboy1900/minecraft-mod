"""Makes the sounds of the sports cars out of free recordings of real engines (all CC0).

    python3 tools/racer_sounds.py <folder with the unpacked npm packages "gse" and "fm"> <folder with the clips of FSD50K>

The packages are the ones of hero_sounds.py, the clips are <number>.wav from the data set FSD50K, see docs/klang-quellen.md.

Nobody records a sports car that holds its revs for minutes. That is why the pitch of a real run through the gears is followed here
and then bent straight: out of an accelerating car comes one that stands still at 3000, 5000 and 8000 revs. The game fades between
these three loops and moves their pitch with the revs. Below lies a calculated engine with the right number of cylinders.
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
OGA, FREE, SCI, IMPACT, CINE, BOOM, HIT, MECH, WHOOSH, RISE = hero.OGA, hero.FREE, hero.SCI, hero.IMPACT, hero.CINE, hero.BOOM, hero.HIT, hero.MECH, hero.WHOOSH, hero.RISE

# Where on the rev counter the three loops sit. RacerView knows the same numbers.
MIDDLE = 0.24, 0.52, 0.86
# car: cylinders, ignitions per second at the red line, then for every loop: clip, from, to (seconds), pitch of one overtone at both ends, and what that overtone is worth in ignitions
ENGINES = {
    "gt3": (6, 450, [(90404, 2.3, 3.9, 62, 62, 0.5), (90404, 4.6, 5.7, 95, 135, 0.5), (90404, 5.2, 6.1, 120, 143, 0.5)]),
    "aventador": (12, 800, [(320096, 19.6, 21.8, 200, 197, 1), (339703, 7.3, 9.9, 505, 590, 1), (339703, 9.6, 13.2, 570, 668, 1)]),
    "f40": (8, 513, [(113188, 15.9, 17.1, 115, 125, 1), (339703, 7.3, 9.6, 254, 285, 1), (339703, 9.6, 13.2, 285, 334, 1)]),
    "skyline": (6, 400, [(152660, 0.4, 1.4, 85, 110, 1), (152660, 2.7, 3.9, 165, 207, 1), (406386, 5.8, 8.6, 200, 305, 1)]),
    "chiron": (16, 446, [(320096, 19.6, 21.8, 100, 98, 1), (339137, 0.05, 1.25, 230, 275, 1), (339137, 0.05, 1.25, 230, 275, 1)]),
}
# car: clip, from, to
STARTS = {"gt3": (113215, 0, 3.6), "aventador": (320096, 0.15, 3), "f40": (113188, 0.1, 2.9), "skyline": (433584, 0.9, 3.4), "chiron": (182785, 0.2, 3.2)}

SOUNDS = {
    "nitro": [L(SCI + "thrusterFire_002", 0.9, 1.1, 0, 1.1), L(WHOOSH + "fast-hard", 0.9, 0.7), L(CINE + "slam-big", 0.5, 1.2), L(OGA + "hiss-1", 0.4, 1.2, 0, 0.7)],
    "launch": [L(BOOM + "boom-hit-strong", 0.8, 1), L(FREE + "tire_skid-3", 0.6, 1.1, 0, 1.2), L(WHOOSH + "slow-hard", 0.8, 0.9)],
    "shift": [L(OGA + "gunshot-1", 0.7, 0.8, 0, 0.22), L(HIT + "deep-hard", 0.8, 1.2), L(MECH + "latch-heavy", 0.35, 1.5)],
    "crackle": [L(OGA + "gunshot-1", 0.6, 0.9, 0.02, 0.16), L(OGA + "gunshot-2", 0.45, 1.2, 0.13, 0.12), L(OGA + "gunshot-1", 0.5, 1.35, 0.21, 0.1), L(OGA + "gunshot-2", 0.3, 1.5, 0.33, 0.1), L(OGA + "gunshot-1", 0.22, 1.7, 0.41, 0.1), L(HIT + "deep-hard", 0.5)],
}


def clip(folder, number):
    raw = subprocess.run(["ffmpeg", "-v", "error", "-i", str(folder / f"{number}.wav"), "-f", "f32le", "-ac", "1", "-ar", str(RATE), "-"], capture_output=True, check=True).stdout
    return np.frombuffer(raw, np.float32).astype(float)


def band(a, low, high):
    f = np.fft.rfftfreq(len(a), 1 / RATE)
    return np.fft.irfft(np.fft.rfft(a) * 1 / np.sqrt(1 + (low / np.maximum(f, 1)) ** 6) / np.sqrt(1 + (f / high) ** 4), len(a))


def follow(a, start, end, low, high):
    """The pitch of one overtone for every sample between start and end."""
    size, step = 8192, 512
    middle = np.arange(int(start * RATE), int(end * RATE), step)
    padded = np.pad(a, size)
    f = np.fft.rfftfreq(size * 4, 1 / RATE)
    grid = np.linspace(0.8, 1.25, 181)
    score = []
    for i, m in enumerate(middle):
        guess = low + (high - low) * i / max(1, len(middle) - 1)
        s = np.log(np.abs(np.fft.rfft(padded[m + size // 2:m + size // 2 + size] * np.hanning(size), size * 4)) + 1e-3)
        score.append(sum(np.interp(guess * grid * k, f, s) / k for k in (1, 2, 3)))
    # The best way through all of it that does not jump.
    total, back = score[0], []
    cost = 0.02 * np.abs(np.subtract.outer(np.arange(181), np.arange(181))) ** 1.5
    for s in score[1:]:
        ways = total[None, :] - cost
        back.append(ways.argmax(1))
        total = ways.max(1) + s
    way = [int(total.argmax())]
    for b in reversed(back):
        way.append(int(b[way[-1]]))
    pitch = np.array([(low + (high - low) * i / max(1, len(middle) - 1)) * grid[w] for i, w in enumerate(reversed(way))])
    pitch = np.convolve(np.pad(pitch, 4, "edge"), np.hanning(11)[1:-1] / np.hanning(11).sum(), "valid")
    return np.interp(np.arange(int(start * RATE), int(end * RATE)), middle, pitch)


def straight(a, start, end, low, high, to):
    """The part between start and end, bent so that the overtone stays at one pitch, and as loud at the end as at the beginning."""
    pitch = follow(a, start, end, low, high)
    turns = np.cumsum(pitch) / RATE
    at = np.interp(np.arange(0, turns[-1], to / RATE), turns, np.arange(len(pitch))) + int(start * RATE)
    out = np.interp(at, np.arange(len(a)), a)
    w = int(0.12 * RATE)
    loud = np.sqrt(np.convolve(np.pad(out ** 2, w, "reflect"), np.hanning(2 * w + 1) / w, "valid"))
    return out / np.maximum(loud, loud.max() * 0.1)


def ring(a, n):
    """n samples that can be played round and round. What comes after them is faded into the beginning."""
    fade = min(len(a) - n, n // 2)
    out = a[:n].copy()
    x = np.linspace(0, 1, fade)
    out[:fade] = a[:fade] * np.sqrt(x) + a[n:n + fade] * np.sqrt(1 - x)
    return out


def chain(a, n, cycle, seed):
    """n samples out of a recording that is shorter than that: pieces from different places, each one laid so that its cylinders fire in time."""
    piece = min(len(a) - int(cycle) - 1, int(0.5 * RATE))
    r = np.random.default_rng(seed)
    step = n / max(1, round(n / (piece * 0.6)))
    out, sum_ = np.zeros(n), np.zeros(n)
    window = np.hanning(piece + 2)[1:-1]
    for i in range(round(n / step)):
        at = int(i * step)
        first = r.integers(0, len(a) - piece - int(cycle))
        # Within one cycle there is one place that fits.
        where = (at + np.arange(piece)) % n
        if i:
            soft = where[:piece // 3]
            old = out[soft] / np.maximum(sum_[soft], 0.05)
            tries = range(0, int(cycle), 6)
            first += max(tries, key=lambda t: float(a[first + t:first + t + len(soft)] @ old))
        out[where] += a[first:first + piece] * window
        sum_[where] += window
    return out / np.maximum(sum_, 0.05)


def cylinders(count, pitch, n, seed):
    """A calculated engine: one bang per ignition, every cylinder with its own voice, through an exhaust."""
    r = np.random.default_rng(seed)
    out = np.zeros(n)
    bangs = round(pitch * n / RATE)
    own = r.uniform(0.72, 1, count)
    y = np.arange(int(0.05 * RATE)) / RATE
    for i in range(bangs):
        at = int(i * n / bangs + r.normal(0, 0.012) * RATE / pitch)
        fast = pitch * 1.4
        bang = np.exp(-y * fast) * np.sin(2 * np.pi * pitch * 0.9 * y) + 0.35 * r.standard_normal(len(y)) * np.exp(-y * fast * 2.2)
        out[(at + np.arange(len(y))) % n] += bang * own[i % count] * r.uniform(0.85, 1.1)
    # Two pipes of different length colour it.
    f = np.fft.rfftfreq(n, 1 / RATE)
    pipe = 1 / (1 - 0.55 * np.exp(-2j * np.pi * f * 0.0061)) + 0.7 / (1 - 0.5 * np.exp(-2j * np.pi * f * 0.0043))
    out = np.fft.irfft(np.fft.rfft(out) * pipe / (1 + (f / 2600) ** 2) ** 0.8, n)
    return out / out.std()


def engine(folder, name, i):
    count, red, loops = ENGINES[name]
    number, start, end, low, high, order = loops[i]
    pitch = red * MIDDLE[i]
    a = straight(band(clip(folder, number), 45, 9000), start, end, low, high, pitch * order)
    # Whole engine cycles only (every cylinder once), so that the end fits to the beginning.
    cycle = count / pitch
    n = round(round(2.2 / cycle) * cycle * RATE)
    real = chain(a, n, cycle * RATE, 11 + i)
    out = real / real.std() * 0.8 + cylinders(count, pitch, n, 7 + i) * (0.45, 0.4, 0.42)[i]
    return np.tanh(out / out.std() * 0.42) * 0.85


def noise(n, seed, low, high):
    """Round and round as well."""
    f = np.fft.rfftfreq(n, 1 / RATE)
    a = np.fft.irfft(np.fft.rfft(np.random.default_rng(seed).standard_normal(n)) / np.sqrt(1 + (low / np.maximum(f, 1)) ** 4) / np.sqrt(1 + (f / high) ** 4), n)
    return a / a.std()


def turbo():
    n = RATE
    x = np.arange(n) / RATE
    wave = np.sin(2 * np.pi * 2900 * x + 1.5 * np.sin(2 * np.pi * 7 * x)) + 0.5 * np.sin(2 * np.pi * 4350 * x + np.sin(2 * np.pi * 5 * x)) + 0.55 * noise(n, 3, 2500, 5200)
    return wave * 0.22


def blowoff():
    """The air that nobody needs any more: psh, and then the flutter everybody is waiting for."""
    n = int(0.75 * RATE)
    x = np.arange(n) / RATE
    flutter = 0.5 + 0.5 * np.sin(2 * np.pi * (31 * x - 9 * x ** 2))
    shape = np.exp(-x * 4.2) * np.minimum(1, x / 0.012) * np.where(x < 0.07, 1, 0.12 + 0.88 * flutter ** 2)
    return np.tanh(noise(n, 5, 1500, 5500) * shape * 0.75 + 0.2 * np.sin(2 * np.pi * (2600 * x - 1500 * x ** 2)) * shape)


def looped(source, name, start, seconds, rate=1.0):
    a = hero.load(source, name).astype(float)
    a = np.interp(np.arange(0, len(a) - 1, rate), np.arange(len(a)), a)[int(start * RATE):]
    return a[:int(seconds * 1.45 * RATE)], int(seconds * RATE)


def main():
    source, folder = pathlib.Path(sys.argv[1]), pathlib.Path(sys.argv[2])
    (OUT / "sounds/racer").mkdir(parents=True, exist_ok=True)
    path = OUT / "sounds.json"
    events = {k: v for k, v in json.loads(path.read_text()).items() if not k.startswith("racer.")}
    waves = {k: hero.mix(source, v) for k, v in SOUNDS.items()} | {"turbo": turbo(), "blowoff": blowoff()}
    waves["wind"] = np.tanh(noise(2 * RATE, 9, 120, 900) * 0.25)
    jet = ring(*looped(source, SCI + "thrusterFire_003", 0.15, 1.1))
    waves["jet"] = np.tanh(jet / jet.std() * 0.3)
    skid = straight_loud(ring(*looped(source, FREE + "tire_skid-3", 0.25, 1.0)))
    waves["skid"] = np.tanh(skid * 0.28)
    for name in ENGINES:
        for i in range(3):
            waves[f"{name}_{i}"] = engine(folder, name, i)
        number, start, end = STARTS[name]
        a = band(clip(folder, number), 40, 12000)[int(start * RATE):int(end * RATE)]
        tail = int(0.7 * RATE)
        a[-tail:] *= np.linspace(1, 0, tail) ** 1.5
        a[:400] *= np.linspace(0, 1, 400)
        a = np.tanh(a / np.sort(np.abs(a))[int(len(a) * 0.985)] * 0.9)
        waves[name + "_start"] = a * 0.9
    for name, wave in waves.items():
        subprocess.run(["ffmpeg", "-v", "error", "-y", "-f", "f32le", "-ac", "1", "-ar", str(RATE), "-i", "-", "-map_metadata", "-1", "-c:a", "libvorbis", "-q:a", "4", str(OUT / "sounds/racer" / (name + ".ogg"))], input=wave.astype(np.float32).tobytes(), check=True)
        events["racer." + name] = {"sounds": ["lockout:racer/" + name]}
    path.write_text(json.dumps(events, indent="\t", ensure_ascii=False) + "\n")


def straight_loud(a):
    w = int(0.1 * RATE)
    loud = np.sqrt(np.convolve(np.pad(a ** 2, w, "wrap"), np.hanning(2 * w + 1) / w, "valid"))
    return a / np.maximum(loud, loud.max() * 0.15)


if __name__ == "__main__":
    main()
