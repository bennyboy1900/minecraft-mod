"""Mixes the sounds of the weapons from the future out of real recordings (all CC0): a railgun of the navy, a lightning that hits right
next to the microphone, a rocket engine, a sonic boom, bowed glass. What the shooter hears in the film is in stereo and in one piece.

    python3 tools/cyber_sounds.py <folder with the clips of FSD50K> <folder with the unpacked npm packages "gse" and "fm">

The clips come from https://huggingface.co/datasets/Fhrozen/FSD50k (clips/dev/<number>.wav), see docs/klang-quellen.md.
"""
import json
import pathlib
import subprocess
import sys

import numpy as np

RATE = 44100
OUT = pathlib.Path(__file__).resolve().parent.parent / "src/main/resources/assets/lockout"
CLIPS, PACKS = (pathlib.Path(a) for a in sys.argv[1:3])
RNG = np.random.default_rng(7)
CACHE = {}

# ---- FSD50K
NAVY, SHIP, SONIC, BOLT = 162260, 155790, 182050, 186907
CLOSE, LONG, IMPACT, PLATES, DEBRIS, HUGE = 251759, 366086, 366088, 366090, 367622, 110818
ENGINE, FLYBY, WIND, SUCK, SUCKED = 237974, 189446, 162417, 121942, 121941
ARC, ARC2, WELD, LAMPS, HUM, SHIELD, ENERGY = 341609, 341612, 396240, 262510, 328359, 350602, 413220
GLASS, BOWED, BOWL, SHATTER, AIR, PUNCH = 256222, 396536, 411481, 349905, 275443, 71274


# ------------------------------------------------------------------ tools

def load(name):
    """A recording as two channels, without the silence before it, its loudest moment at 1."""
    if name not in CACHE:
        file = CLIPS / f"{name}.wav" if isinstance(name, int) else PACKS / "gse/package/public/sounds" / (name[2:] + ".mp3") if name.startswith("g:") else PACKS / "fm/package/sounds" / (name + ".flac")
        raw = subprocess.run(["ffmpeg", "-v", "error", "-i", str(file), "-f", "f32le", "-ac", "2", "-ar", str(RATE), "-"], check=True, capture_output=True).stdout
        wave = np.frombuffer(raw, np.float32).reshape(-1, 2).astype(np.float64)
        wave = wave - wave.mean(0)
        CACHE[name] = wave / max(1e-5, np.abs(wave).max())
    return CACHE[name]


def cut(name, start=0.0, long=None, fade_in=0.004, fade_out=0.05):
    wave = load(name)[int(start * RATE):]
    if long:
        wave = wave[:int(long * RATE)]
    wave = wave / max(1e-5, np.abs(wave).max())
    a, b = max(1, int(fade_in * RATE)), max(1, int(fade_out * RATE))
    wave[:a] *= np.linspace(0, 1, a)[:, None]
    wave[-b:] *= np.linspace(1, 0, b)[:, None] ** 1.5
    return wave


def bend(wave, *pitch):
    """Changes the pitch along the way: several numbers are points from the beginning to the end."""
    if len(pitch) == 1:
        pitch = pitch * 2
    top = max(pitch)
    if top > 1:
        # nothing above what the new speed can still hold
        wave = band(wave, 0, RATE / 2 / top * 0.95)
    steps = np.interp(np.linspace(0, 1, int(len(wave) / min(pitch)) + 1), np.linspace(0, 1, len(pitch)), pitch)
    at = np.concatenate([[0], np.cumsum(steps)])
    at = at[at < len(wave) - 3]
    i, f = at.astype(int), (at % 1)[:, None]
    p0, p1, p2, p3 = wave[np.maximum(i - 1, 0)], wave[i], wave[i + 1], wave[i + 2]
    return p1 + 0.5 * f * (p2 - p0 + f * (2 * p0 - 5 * p1 + 4 * p2 - p3 + f * (3 * (p1 - p2) + p3 - p0)))


def band(wave, low, high, steep=2):
    """Keeps what is between two frequencies."""
    n = len(wave)
    size = 2 ** int(np.ceil(np.log2(n + 4096)))
    f = np.maximum(np.fft.rfftfreq(size, 1 / RATE), 1e-3)
    gain = 1 / np.sqrt(1 + (f / max(high, 1)) ** (2 * steep))
    if low > 0:
        gain = gain / np.sqrt(1 + (low / f) ** (2 * steep))
    return np.fft.irfft(np.fft.rfft(wave, size, axis=0) * gain[:, None], size, axis=0)[:n]


def sweep(wave, *highs):
    """A filter that opens or closes. The numbers are the highest frequencies from the beginning to the end."""
    out, size = np.zeros_like(wave), 4096
    pad = np.concatenate([np.zeros((size, 2)), wave, np.zeros((size, 2))])
    out = np.zeros_like(pad)
    window, f = np.hanning(size)[:, None], np.fft.rfftfreq(size, 1 / RATE)
    for o in range(0, len(pad) - size, size // 4):
        k = np.clip((o - size / 2) / max(1, len(wave)), 0, 1)
        high = np.exp(np.interp(k, np.linspace(0, 1, len(highs)), np.log(highs)))
        out[o:o + size] += np.fft.irfft(np.fft.rfft(pad[o:o + size] * window, axis=0) * (1 / np.sqrt(1 + (f / high) ** 6))[:, None], size, axis=0) * window / 1.5
    return out[size:size + len(wave)]


def shape(wave, *points):
    """How loud it is along the way, as pairs of seconds and loudness."""
    t = np.arange(len(wave)) / RATE
    return wave * np.interp(t, points[0::2], points[1::2])[:, None]


def push(wave, much):
    """Warmth and density, like a tape that is played too loud."""
    return np.tanh(wave * much) / np.tanh(much)


def wide(wave, much):
    """More or less difference between left and right. 0 is mono."""
    m, s = wave.mean(1), (wave[:, 0] - wave[:, 1]) / 2
    if much > 1 and np.abs(s).max() < 0.02:
        # A recording in mono: the sides get the same a little later.
        d = int(0.011 * RATE)
        s = band(np.stack([np.concatenate([np.zeros(d), m[:-d]])] * 2, 1), 250, 12000)[:, 0] * 0.4
    return np.stack([m + s * much, m - s * much], 1)


def pan(wave, *where):
    """From -1 on the left to 1 on the right, along the way"""
    x = np.interp(np.linspace(0, 1, len(wave)), np.linspace(0, 1, len(where)), where) if len(where) > 1 else np.full(len(wave), where[0])
    a = (x + 1) * np.pi / 4
    return wave * np.stack([np.cos(a), np.sin(a)], 1) * 1.414


def room(wave, seconds, wet, dark=4500, before=0.02):
    """Echo of a big place: noise that dies away, the high parts first."""
    n = int(seconds * RATE * 1.2)
    t = np.arange(n) / RATE
    tail = np.zeros((n, 2))
    for low, high, faster in ((60, 400, 1.0), (400, 1800, 1.25), (1800, dark, 1.9)):
        tail += band(RNG.standard_normal((n, 2)), low, high) * np.exp(-6.9 * t / seconds * faster)[:, None]
    tail /= np.sqrt((tail ** 2).sum(0))
    size = 2 ** int(np.ceil(np.log2(len(wave) + n)))
    echo = np.fft.irfft(np.fft.rfft(wave, size, axis=0) * np.fft.rfft(tail, size, axis=0), size, axis=0)[:len(wave) + n]
    return lay((0, wave, 1), (before, echo, wet))


def turn(wave):
    return wave[::-1].copy()


def lay(*parts):
    """Puts (second, wave, loudness) over each other."""
    parts = [(int(a * RATE), w, v) for a, w, v in parts]
    out = np.zeros((max(a + len(w) for a, w, v in parts), 2))
    for a, w, v in parts:
        out[a:a + len(w)] += w * v
    return out


def duck(wave, at, depth, down=0.02, back=0.5):
    """Makes room for a hit."""
    t = np.arange(len(wave)) / RATE - at
    return wave * (1 - depth * np.where(t < 0, np.clip(1 + t / down, 0, 1), np.exp(-np.maximum(t, 0) / back)))[:, None]


def level(wave, loud):
    """As loud as it sounds, measured where it is loud. A soft limiter holds the peaks."""
    heard = band(wave, 90, 9000, 1).mean(1)
    n = int(0.2 * RATE)
    power = np.convolve(heard ** 2, np.ones(n) / n, "same")
    wave = wave * loud / np.sqrt(np.percentile(power, 95) + 1e-9)
    top = np.abs(wave).max(1)
    m = int(0.004 * RATE)
    peak = np.lib.stride_tricks.sliding_window_view(np.pad(top, (m, m), mode="edge"), 2 * m + 1)[::1].max(1)
    gain = np.minimum(1, 0.93 / np.maximum(peak, 1e-6))
    k = int(0.06 * RATE)
    # quickly down, slowly up again
    slow = np.minimum(gain, np.convolve(np.pad(gain, (k, k), mode="edge"), np.ones(k) / k, "same")[k:-k])
    soft = np.convolve(np.pad(slow, (m, m), mode="edge"), np.ones(m) / m, "same")[m:-m]
    return np.clip(wave * soft[:, None], -0.97, 0.97)


def circle(wave, fade):
    """Lays the end over the beginning, so that nobody hears where it starts again."""
    n = int(fade * RATE)
    k = np.linspace(0, np.pi / 2, n)[:, None]
    body = wave[:-n].copy()
    body[:n] = body[:n] * np.sin(k) + wave[-n:] * np.cos(k)
    return body


# ------------------------------------------------------------------ the parts

SUB = "booms-and-bass/bass-sub-drop-long"


def steady(name, start, long, *pitch):
    """A piece of a sound that goes on and on, repeated until it is long enough."""
    piece = cut(name, start, None, 0.001, 0.001)
    while len(piece) < long * max(pitch) * RATE * 1.1:
        n = min(len(piece) // 3, int(0.4 * RATE))
        k = np.linspace(0, np.pi / 2, n)[:, None]
        piece = np.concatenate([piece[:-n], piece[-n:] * np.cos(k) + piece[:n] * np.sin(k), piece[n:]])
    return bend(piece[:int(long * max(pitch) * RATE * 1.05)], *pitch)[:int(long * RATE)]


def coils(long, start, end, dark, bright):
    """Something huge that loads. The film ends in the middle of it and the ground goes on, so both take it from here.
    start and end say how far it is, from 0 to 1."""
    note = lambda k: 0.5 * 3.2 ** k
    heard = lambda k: 0.25 + 0.75 * k
    a, b = note(start), note(end)
    m = (a * b) ** 0.5
    return shape(lay((0, sweep(steady(HUM, 0.5, long, a, m, b), dark, (dark * bright) ** 0.5, bright), 0.62),
                     (0, shape(steady(ENGINE, 1, long, 0.4 + 0.5 * start, 0.4 + 0.5 * end), 0, heard(start), long, heard(end)), 0.55),
                     (0, shape(wide(steady(ARC, 0.5, long, 0.6 + start * 0.8, 0.6 + end * 0.8), 1.7), 0, start, long, end), 0.42),
                     (0, shape(band(steady(GLASS, 1, long, a, m, b), 80, 7000), 0, 0.3 + start * 0.7, long, 0.3 + end * 0.7), 0.30)), 0, heard(start), long, heard(end))


def film():
    """What the shooter hears, from the click until the camera is back: 0 fires, 1 rises, 3.6 space, 4.6 loads, 6.3 closer, 7.5 back."""
    # the ground falls away: a jet that goes by, wind, and a rocket below it
    lift = lay((0, shape(sweep(wide(bend(cut(FLYBY, 4.2, 5), 0.9, 1.25, 0.8), 1.6), 900, 9000, 7000, 700), 0, 0, 0.7, 0.35, 1.5, 1, 2.5, 0.8, 3.4, 0), 0.75),
               (0.2, shape(sweep(steady(ENGINE, 1, 3.4, 0.8, 1.35), 500, 4000, 300), 0, 0, 0.8, 0.9, 1.9, 1, 3.3, 0), 0.7),
               (0.1, shape(band(steady(WIND, 0, 3.2, 0.8, 1.7), 300, 9000), 0, 0, 1.2, 0.5, 2.0, 0.9, 3.1, 0), 0.45),
               (0.75, bend(cut(SUB, 0, 3), 0.8), 0.8))
    # Up there it is quiet. One hears the station through its own hull.
    hull = lay((0, shape(band(steady(ENGINE, 2, 4.2, 0.42), 25, 260), 0, 0, 1, 0.8, 4.2, 0.6), 0.8),
               (0, shape(wide(band(steady(BOWL, 0.1, 4.2, 0.31), 60, 1800), 2), 0, 0, 0.3, 1, 4.2, 0.1), 0.35),
               (0.5, band(cut("digital/digital-radio"), 400, 3000), 0.07))
    # Bolts that lock, one after the other, faster and faster
    locks = lay(*((0.1 + 2.3 * (1 - 0.74 ** i) / (1 - 0.74 ** 8), pan(band(bend(cut("mechanical/mechanical-latch-heavy"), 0.55 + 0.08 * i), 60, 7000), (-0.6, 0.6)[i % 2]), 0.40 + 0.05 * i) for i in range(8)))
    whole = room(lay((0, lift, 0.9), (3.3, hull, 0.45), (4.55, shape(coils(2.95, 0.0, 0.55, 300, 5000), 0, 0, 0.5, 1), 0.85), (4.6, locks, 0.5), (0.05, wide(cut("whooshes/whoosh-slow-hard"), 1.6), 0.5),
                     (6.35, wide(shape(turn(cut(CLOSE, 0, 1.15)), 0, 0.2, 1.15, 1), 1.4), 0.55), (6.5, wide(turn(cut(SUCK, 1.8, 1.0, 0.004, 0.4)), 1.4), 0.6)), 2.2, 0.16)
    # It does not end here. The ground takes over the same tone.
    return shape(whole, 0, 1, 7.45, 1, 7.75, 0)[:int(7.75 * RATE)]


def alarm():
    """A place that knows what comes: a deep tone every other second, far away. Until the light starts to run."""
    tone = lay((0, shape(band(steady(BOWL, 0.05, 1.8, 0.22), 40, 900), 0, 1, 1.8, 0), 0.8), (0, shape(band(cut(PLATES, 0, 1.8), 25, 200), 0, 1, 1.8, 0), 0.6), (0, bend(cut("impacts/impact-deep-soft"), 0.6), 0.5))
    air = shape(sweep(steady(WIND, 0, 8, 0.5, 0.8), 300, 900), 0, 0, 6, 0.7, 8, 0)
    return room(lay(*((1.61 * i, tone, 0.6 + 0.16 * i) for i in range(5)), (0, air, 0.25)), 3, 0.3, 2500)


def gather():
    """3.55 seconds: goes on where the film has stopped. Everything runs together, then the pull into the middle, then nothing."""
    long = 3.55
    return shape(room(lay((0, coils(long, 0.5, 1.0, 4000, 9000), 0.95),
                          (0, bend(cut(SUB, 0, 2.5), 0.9), 0.55), (0, band(cut(PUNCH), 30, 3000), 0.5),
                          (0, shape(band(cut(PLATES, 0, long), 25, 300), 0, 0.4, 3, 1), 0.6),
                          *((a, band(bend(cut(PUNCH), 0.5 + 0.06 * i), 30, 2500), 0.36 + 0.07 * i) for i, a in enumerate((0.95, 1.6, 2.1, 2.48, 2.76, 2.97))),
                          (long - 1.35, turn(cut(SUCK, 1.8, 1.25, 0.004, 0.4)), 0.8), (long - 0.95, turn(cut(CLOSE, 0, 0.85)), 0.55)), 1.8, 0.14), 0, 1, long - 0.13, 1, long - 0.05, 0, 9, 0)[:int(long * RATE)]


def hit():
    """The beam arrives, stands there for two seconds, and what it has thrown up comes down again."""
    crack = lay((0, push(cut(NAVY, 0, 2.6, 0.001, 0.9), 2.5), 0.8), (0, push(cut(BOLT, 5.4, 6, 0.002, 2), 1.6), 0.6), (0, push(cut(CLOSE, 0, 3), 2.2), 0.9), (0.0, cut("cinematic-hits/cinematic-slam-massive"), 0.6))
    weight = lay((0.0, push(bend(cut(HUGE, 0, 6), 0.75), 1.6), 0.75), (0.02, bend(cut(IMPACT, 0, 7), 0.8), 1.0), (0.02, bend(cut(SUB, 0, 4), 0.7), 1.0), (0.12, bend(cut(SONIC, 0.55, 6), 0.8), 0.45))
    beam = lay((0, shape(push(steady(ENGINE, 1, 2.6, 1.05, 0.95), 1.8), 0, 0, 0.12, 1, 1.7, 0.9, 2.45, 0), 0.75),
               (0, shape(steady(ARC, 1, 2.6, 0.62), 0, 0, 0.12, 1, 1.7, 0.7, 2.5, 0), 0.30), (0, shape(band(steady(HUM, 0, 2.6, 0.8, 0.7), 40, 5000), 0, 0, 0.15, 1, 1.8, 0.8, 2.5, 0), 0.40),
               (0, shape(steady(WELD, 0.4, 2.5, 0.5), 0, 0, 0.3, 1, 2.4, 0), 0.22))
    after = lay((0.35, shape(cut(DEBRIS, 0.2, 4.8), 0, 0, 0.6, 1, 4.8, 0.5), 0.40), (1.2, cut(LONG, 0.5, 6.5, 1, 3), 0.5), (2.2, shape(turn(bend(cut(SUCKED, 0, 3), 1.2)), 0, 0, 1, 0.5, 2.3, 0), 0.25))
    return shape(room(lay((0, crack, 1.25), (0, weight, 1.0), (0, beam, 0.80), (0, after, 0.8)), 4, 0.22, 3500), 0, 1, 6, 0.8, 8.5, 0)[:int(8.5 * RATE)]


def laser_loop():
    """Has no note of its own, because it gets higher with the heat."""
    long = 4.4
    hum = lay((0, band(steady(HUM, 0.3, long, 1.0), 50, 6000), 0.55), (0, band(steady(ARC, 0.5, long, 0.85), 500, 11000), 0.30), (0, band(steady(GLASS, 2, long, 1.0), 120, 5000), 0.34),
              (0, band(steady(GLASS, 5, long, 1.5), 120, 5000), 0.16), (0, band(steady(ENGINE, 2, long, 1.6), 60, 1800), 0.30))
    t = np.arange(len(hum)) / RATE
    return circle(hum * (1 + 0.10 * np.sin(2 * np.pi * 15 * t))[:, None], 0.4)


def wild_loop():
    long = 3.4
    return circle(push(lay((0, steady(ENGINE, 1, long, 1.25), 0.7), (0, steady(ARC, 2, long, 0.7), 0.45), (0, steady(WELD, 0.4, long, 0.7), 0.3), (0, steady(HUM, 0.2, long, 1.4), 0.4), (0, band(steady(GLASS, 3, long, 2.0), 200, 7000), 0.22)), 1.6), 0.4)


def wild():
    """0.45 seconds of pulling together, a gap, and it breaks loose."""
    pull = shape(lay((0, turn(cut(CLOSE, 0, 0.42)), 0.7), (0, turn(cut(SHATTER, 0.4, 0.42)), 0.35), (0, bend(cut(ARC, 1, 0.8), 1, 3)[:int(0.42 * RATE)], 0.4)), 0, 0.5, 0.36, 1, 0.41, 0, 9, 0)
    burst = lay((0, push(cut(NAVY, 0, 2.5, 0.001, 0.9), 2.2), 0.7), (0, push(cut(CLOSE, 0, 2), 2.2), 0.8), (0, cut(ENERGY, 1.9, 3), 0.5), (0, bend(cut(SUB, 0, 2.5), 1.0), 0.8), (0, cut(SHATTER, 0, 2), 0.20), (0, bend(cut(BOLT, 5.4, 2.4, 0.002, 1), 1.2), 0.35))
    return room(lay((0, pull, 0.7), (0.45, burst, 1)), 2, 0.16)


SOUNDS = {
    # name: (how, loudness, stereo)
    "rail.scope_on": (lambda: room(lay((0, cut("mechanical/mechanical-slider-heavy"), 0.6), (0.10, bend(cut("mechanical/mechanical-lock-light"), 1.1), 0.6), (0.02, shape(bend(cut(LAMPS, 6.7, 0.9), 1.6), 0, 0.4, 0.2, 1, 0.55, 0), 0.35), (0.12, shape(band(steady(BOWL, 0, 0.6, 1.5), 200, 6000), 0, 1, 0.6, 0), 0.16)), 0.5, 0.10), 0.13, False),
    "rail.scope_off": (lambda: room(lay((0, bend(cut("mechanical/mechanical-slider-light"), 0.8), 0.6), (0.06, bend(cut("mechanical/mechanical-latch-light"), 0.8), 0.7)), 0.4, 0.08), 0.10, False),
    "rail.fire": (lambda: room(lay((0, bend(cut("mechanical/mechanical-switch-heavy"), 0.7), 0.9), (0.02, bend(cut(PUNCH), 0.7), 0.7), (0.05, shape(bend(cut(LAMPS, 6.7, 1.4), 1.2, 0.7), 0, 0, 0.1, 1, 1.0, 0), 0.4), (0.0, bend(cut("impacts/impact-deep-firm"), 0.8), 0.5)), 1.2, 0.14), 0.18, False),
    "rail.film": (film, 0.21, True),
    "rail.alarm": (alarm, 0.13, False),
    "rail.gather": (gather, 0.19, False),
    "rail.hit": (hit, 0.30, False),
    "prism.on": (lambda: room(lay((0, bend(cut(PUNCH), 1.3), 0.6), (0, bend(cut("mechanical/mechanical-latch-heavy"), 1.3), 0.4), (0, shape(bend(cut(ARC2, 0.1, 1), 1.6, 0.9), 0, 1, 0.5, 0), 0.45), (0, shape(band(steady(GLASS, 1, 0.7, 0.6, 1.0), 100, 7000), 0, 1, 0.7, 0), 0.5), (0, shape(cut(NAVY, 0, 0.6), 0, 1, 0.35, 0), 0.35)), 0.9, 0.12), 0.19, False),
    "prism.off": (lambda: room(lay((0, shape(bend(cut(HUM, 1, 1), 1.2, 0.4), 0, 1, 0.45, 0), 0.5), (0, shape(band(steady(GLASS, 1, 0.8, 1.0, 0.45), 100, 5000), 0, 1, 0.7, 0), 0.45), (0.04, bend(cut("mechanical/mechanical-latch-light"), 0.9), 0.5)), 0.9, 0.14), 0.12, False),
    "prism.loop": (laser_loop, 0.15, False),
    "prism.rage": (wild_loop, 0.21, False),
    "prism.wild": (wild, 0.27, False),
    "prism.hot": (lambda: room(lay((0, shape(bend(cut(ENGINE, 2, 3), 1.1, 0.35), 0, 1, 1.3, 0), 0.6), (0, shape(bend(cut(HUM, 1, 3), 1.3, 0.3), 0, 1, 1.4, 0), 0.4), (0.25, shape(cut("g:sci-fi-sounds/thrusterFire_003", 0, 1.4), 0, 0.2, 0.1, 1, 1.4, 0), 0.30), (0.22, cut("mechanical/mechanical-latch-heavy"), 0.7), (0.5, shape(cut(WELD, 0, 1.4), 0, 0.5, 1.4, 0), 0.14)), 1, 0.12), 0.17, False),
    "prism.gone": (lambda: room(lay((0, shape(cut(SHATTER, 0.2, 1.4), 0, 1, 0.5, 0.5, 1.4, 0), 0.40), (0, bend(cut(PUNCH), 1.1), 0.7), (0, shape(cut(ENERGY, 1.9, 0.9), 0, 1, 0.8, 0), 0.4), (0.02, shape(bend(cut(BOWL, 0, 2), 2.2, 2.6), 0, 1, 0.7, 0), 0.25)), 1.1, 0.14), 0.18, False),
}


def main():
    path = OUT / "sounds.json"
    events = {k: v for k, v in json.loads(path.read_text()).items() if not k.startswith(("rail.", "prism."))}
    for file in (*OUT.glob("sounds/rail/*.ogg"), *OUT.glob("sounds/prism/*.ogg")):
        file.unlink()
    for name, (how, loud, stereo) in SOUNDS.items():
        wave = level(how(), loud)
        group, short = name.split(".")
        (OUT / "sounds" / group).mkdir(parents=True, exist_ok=True)
        # Only a sound with one channel can come from somewhere in the world.
        data = wave if stereo else wave.mean(1, keepdims=True)
        subprocess.run(["ffmpeg", "-v", "error", "-y", "-f", "f32le", "-ac", str(data.shape[1]), "-ar", str(RATE), "-i", "-", "-map_metadata", "-1", "-c:a", "libvorbis", "-q:a", "5", str(OUT / "sounds" / group / (short + ".ogg"))], input=data.astype(np.float32).tobytes(), check=True)
        events[name] = {"sounds": ["lockout:" + group + "/" + short]}
        print(name, round(len(wave) / RATE, 2), "s, peak", round(float(np.abs(data).max()), 2), "rms", round(float(np.sqrt((data ** 2).mean())), 3))
    path.write_text(json.dumps(events, indent="\t", ensure_ascii=False) + "\n")


if __name__ == "__main__":
    main()
