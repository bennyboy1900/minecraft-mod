"""The music of the quiz. Written for this show and played live by the note blocks everybody has in their base; only the notes are
stored, tools/sounds.py puts them into assets/lockout/band.json.

A step is a note block pitch from 0 (F sharp) to 24. The tune of the show is G C E D | C A B G C: the first four notes are Q-U-I-Z.
"""

# bass note, three or four notes above it
CHORDS = {
    "C": (6, [10, 13, 18]), "Am": (3, [10, 15, 18]), "F": (11, [11, 15, 18]), "G": (1, [8, 13, 17]), "Dm": (8, [11, 15, 20]), "Em": (10, [10, 13, 17]),
    "Cm": (6, [9, 13, 18]), "Ab": (2, [9, 14, 18]), "Fm": (11, [11, 14, 18]), "Bb": (4, [11, 16, 20]), "Eb": (9, [9, 13, 16]), "G7": (1, [11, 13, 17]),
    "Dm7": (8, [11, 15, 18]), "Cj7": (6, [10, 13, 17]), "A7": (3, [7, 13, 19]), "Fj7": (11, [10, 15, 18]), "D7": (8, [12, 15, 18]),
}


class Band:
    def __init__(self, beat, bars):
        self.beat, self.bars, self.notes = beat, bars, []

    @property
    def length(self):
        return self.beat * 4 * self.bars

    def play(self, instrument, bar, beat, step, volume):
        at = round((bar * 4 + beat) * self.beat)
        if at < self.length:
            self.notes.append((instrument if "/" in instrument else "note/" + instrument, at, volume, 2 ** ((step - 12) / 12)))

    def melody(self, instrument, bar, line, volume, lift=0):
        """line: "beat:step" words, one string for each bar."""
        for i, words in enumerate(line):
            for word in words.split():
                beat, step = word.split(":")
                for s in step.split("+"):
                    self.play(instrument, bar + i, float(beat), int(s) + lift, volume)

    def beats(self, instrument, bars, beats, step, volume):
        for bar in bars:
            for i, beat in enumerate(beats):
                self.play(instrument, bar, beat, step, volume * (1 if i % 2 == 0 else 0.8))

    def bass(self, chords, beats, volume, instrument="bass", first=0):
        for i, name in enumerate(chords):
            root = CHORDS[name][0]
            for beat, up in beats:
                self.play(instrument, first + i, beat, root + up, volume)

    def chords(self, instrument, chords, beats, volume, first=0):
        for i, name in enumerate(chords):
            for beat in beats:
                for step in CHORDS[name][1]:
                    self.play(instrument, first + i, beat, step, volume)

    def broken(self, instrument, chords, pattern, every, volume, first=0):
        for i, name in enumerate(chords):
            tones = CHORDS[name][1]
            for j, tone in enumerate(pattern):
                if tone is not None:
                    self.play(instrument, first + i, j * every, tones[tone % 3] + (12 if tone > 2 and tones[tone % 3] < 13 else 0), volume)


TUNE = ["0:13 1:18 2:22 3:20", "0:18 1.5:15 2:17 3:13", "0:13 1:18 2:22 3:20", "0:22 1:20 1.5:18 2:17 3:20", "0:15 1:18 2:23 3:22", "0:22 1.5:20 2:18 3:13", "0:15 0.5:17 1:18 2:20 3:17", "0:18 2:13 2.5:15 3:17 3.5:18"]
HOME = ["C", "Am", "F", "G", "F", "C", "Dm", "G"]


def show(beat, brass, full):
    """The tune with everybody."""
    b = Band(beat, 16 if full else 8)
    rounds = 2 if full else 1
    for r in range(rounds):
        first = r * 8
        b.melody("trumpet", first, TUNE, brass)
        if r:
            b.melody("bell", first, TUNE, 0.3)
        else:
            b.melody("iron_xylophone", first, TUNE, 0.35)
        b.bass(HOME, [(0, 0), (1.5, 0), (2, 7), (3, 0)], 0.75, first=first)
        b.chords("guitar", HOME, [0.5, 1.5, 2.5, 3.5], 0.28, first)
        b.beats("bd", range(first, first + 8), [0, 2, 2.5], 6, 0.7)
        b.beats("snare", range(first, first + 8), [1, 3], 12, 0.4)
        b.beats("hat", range(first, first + 8), [0, 0.5, 1, 1.5, 2, 2.5, 3, 3.5], 14, 0.28)
        b.beats("snare", [first + 7], [2, 2.5, 3.25, 3.5, 3.75], 14, 0.45)
    return b


def lounge():
    """Under the host. Nearly nothing, but it swings."""
    b = Band(11, 16)
    walk = ["Dm7", "G7", "Cj7", "A7", "Dm7", "G7", "Cj7", "Cj7"] * 2
    b.bass(walk, [(0, 0), (2, 7)], 0.5)
    for i in range(16):
        b.play("bass", i, 1, CHORDS[walk[i]][0] + 4 if "m" not in walk[i] else CHORDS[walk[i]][0] + 3, 0.38)
        b.play("bass", i, 3, CHORDS[walk[(i + 1) % 16]][0] + 1, 0.38)
    b.chords("iron_xylophone", walk, [1.64], 0.2)
    b.beats("hat", range(16), [0, 1, 1.64, 2, 3, 3.64], 16, 0.16)
    b.melody("harp2", 4, ["0:15 0.64:18 2:17", "1.64:13 2:11 3:8", "0:10 2:13 2.64:18", ""], 0.32)
    b.melody("harp2", 12, ["1:18 1.64:20 3:15", "0:17 1.64:13", "0:18 0.64:17 1:13 2:10", "2:13 2.64:18"], 0.3)
    return b


def drive():
    """A new round is announced."""
    b = Band(8, 8)
    line = ["C", "Bb", "F", "G"] * 2
    b.bass(line, [(0, 0), (0.75, 0), (1.5, 0), (2, 0), (2.75, 0), (3.5, 7)], 0.7)
    b.chords("trumpet", line, [0], 0.24)
    b.broken("iron_xylophone", line, [0, 1, 2, 1, 0, 1, 2, 1], 0.5, 0.3)
    b.beats("bd", range(8), [0, 1, 2, 3], 6, 0.6)
    b.beats("hat", range(8), [0.5, 1.5, 2.5, 3.5], 16, 0.3)
    b.beats("snare", range(8), [1, 3], 12, 0.32)
    b.melody("bell", 0, ["0:13 0.5:18 1:22 1.5:20"], 0.35)
    b.melody("bell", 4, ["0:13 0.5:18 1:22 1.5:20"], 0.35)
    return b


def clock():
    """Everybody thinks. The clock does the talking."""
    b = Band(10, 16)
    line = ["Cm", "Cm", "Ab", "Ab", "Fm", "Fm", "G7", "G7"] * 2
    b.beats("random/wood_click", range(16), [0, 1, 2, 3], 14, 0.3)
    b.bass(line, [(0, 0), (1.5, 0), (3, 0)], 0.5)
    b.broken("harp", line, [0, None, 2, None, 1, None, 2, None], 0.5, 0.24)
    for i in range(8, 16):
        b.play("pling", i, 0.5, CHORDS[line[i]][1][2], 0.14)
        b.play("pling", i, 2.5, CHORDS[line[i]][1][1], 0.14)
    b.beats("hat", range(8, 16), [0.5, 1.5, 2.5, 3.5], 18, 0.14)
    b.beats("bd", range(4, 16), [0, 2], 3, 0.35)
    b.melody("iron_xylophone", 6, ["0:13 1:17 2:20", "0:19 2:17"], 0.22)
    b.melody("iron_xylophone", 14, ["0:20 1:17 2:13", "0:11 2:8"], 0.22)
    return b


def chase(beat, brass):
    """Something is running, usually away."""
    b = Band(beat, 16)
    line = ["Cm", "Cm", "Ab", "Bb", "Cm", "Cm", "Fm", "G7"] * 2
    b.bass(line, [(i / 2, 12 if i % 4 == 3 else 0) for i in range(8)], 0.6)
    b.beats("bd", range(16), [0, 1, 2, 3], 6, 0.65)
    b.beats("snare", range(16), [1, 3], 14, 0.42)
    b.beats("hat", range(16), [0.5, 1.5, 2.5, 3.5], 18, 0.3)
    b.chords("guitar", line, [0.5, 1.5, 2.5], 0.2)
    b.broken("harp2", line[8:], [0, 1, 2, 1, 2, 1, 0, 1], 0.5, 0.3, 8)
    riff = ["0:18 0.5:18 1.5:21 2:20 3:16", "0:18 2:13", "0:18 0.5:18 1.5:21 2:23 3:21", "0:20 1.5:16 3:20"]
    b.melody("trumpet", 0, riff, brass)
    b.melody("trumpet", 8, riff, brass)
    b.melody("trumpet", 12, ["0:21 1:20 2:18 3:13", "0:18 2:21", "0:23 1:21 2:20 3:18", "0:17 1:17 2:20 3:23"], brass)
    b.beats("snare", [7, 15], [2, 2.5, 3, 3.25, 3.5, 3.75], 12, 0.4)
    return b


def last():
    """The finale: slow, low, and with bells."""
    b = Band(12, 16)
    line = ["Cm", "Ab", "Eb", "G7", "Cm", "Fm", "Ab", "G7"] * 2
    b.bass(line, [(0, 0), (0.5, 0), (2, 0), (2.5, 0), (3.5, 0)], 0.65)
    b.play("block/bell/bell_use01", 0, 0, 5, 0.5)
    b.play("block/bell/bell_use01", 8, 0, 5, 0.5)
    b.beats("bd", range(16), [0, 0.5, 2], 2, 0.75)
    b.beats("snare", range(4, 16), [2], 6, 0.42)
    b.broken("iron_xylophone", line, [0, 1, 2, 1], 1, 0.24)
    b.chords("trumpet_weathered", line, [0], 0.17)
    b.melody("trumpet", 8, ["0:13 1:18 2:21 3:20", "0:18 2:14", "0:13 1:16 2:21 3:20", "0:17 2:20", "0:21 1:20 2:18", "0:14 1:18 2:23", "0:21 2:18", "0:17 1:20 2:23"], 0.26)
    b.beats("random/wood_click", range(8), [0, 1, 2, 3], 8, 0.22)
    b.beats("snare", [7, 15], [3, 3.25, 3.5, 3.75], 10, 0.4)
    return b


TRACKS = {"opening": show(8, 0.34, True), "talk": lounge(), "intro": drive(), "think": clock(), "fast": chase(6, 0.2), "arena": chase(7, 0.27), "finale": last(), "awards": show(9, 0.36, True)}

# A bed lies under the voices. Found with tools/sounds.py --check.
GAIN = {"opening": 0.52, "talk": 0.72, "intro": 0.45, "think": 0.66, "fast": 0.4, "arena": 0.4, "finale": 0.42, "awards": 0.52}
for name, track in TRACKS.items():
    track.notes = [(file, at, volume * GAIN[name], pitch) for file, at, volume, pitch in track.notes]
