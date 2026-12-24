"""Speaks the sentences of tools/lang/ui_tutorial.py and writes one sound file per shot of a trailer.
With --roasts it speaks what the narrator of the random event says (tools/lang/roasts.py, sounds voice/roast/<language>/<occasion><number>).
With --rainer it speaks the lines of the quiz host instead (tools/quiz/lines.py, sounds voice/quiz/<situation>_<number>).

The narrator does not exist: his voice was designed with a text description (Qwen3-TTS VoiceDesign) and saved as
tools/voice/narrator.flac, and so was Rainer Zufall's, tools/voice/rainer.flac. Qwen3-TTS Base then speaks every sentence with it. Both models are licensed under Apache 2.0.

  pip install qwen-tts
  python3 tools/make_voice.py --model Qwen/Qwen3-TTS-12Hz-1.7B-Base [--take 2] [shot ...]

Without shot names every sentence is recorded that has no file yet. Another --take gives another performance.
Needs ffmpeg. sounds.json gets its entries at the end; --entries does only that."""
import argparse, importlib.util, json, pathlib, subprocess, tempfile

ROOT = pathlib.Path(__file__).resolve().parent.parent
ASSETS = ROOT / "src/main/resources/assets/lockout"
OUT = ASSETS / "sounds/voice"
REFERENCE = ROOT / "tools/voice/narrator.flac"
REFERENCE_TEXT = "Willkommen auf dem Spielfeld! Hier zählt nur eins: Seid schneller als die anderen. Also: Seid ihr bereit?"
RAINER = ROOT / "tools/voice/rainer.flac"
RAINER_TEXT = "Guten Abend, und herzlich willkommen zu Quiz! Ich bin Rainer Zufall, und nein, das ist kein Künstlername."
KID = ROOT / "tools/voice/kid.flac"
KID_TEXT = "Ey Bruder, was guckst du so? Ich schwör, du bist so lost, Digga! Komm doch, wenn du dich traust. Kriegst mich eh nicht!"
# Silence off both ends, less rumble, a bit more presence, even loudness.
MASTER = ("silenceremove=start_periods=1:start_threshold=-45dB:start_silence=0.03,areverse,silenceremove=start_periods=1:start_threshold=-45dB:start_silence=0.12,areverse,"
          "highpass=f=65,equalizer=f=280:t=q:w=1:g=-1.5,equalizer=f=3800:t=q:w=1:g=2,acompressor=threshold=-20dB:ratio=2.5:attack=8:release=120:makeup=2,"
          "loudnorm=I=-16:TP=-1.5:LRA=9")


def load(name, path):
    spec = importlib.util.spec_from_file_location(name, ROOT / path)
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


def narrator():
    return load("ui_tutorial", "tools/lang/ui_tutorial.py").VOICE


def rainer():
    """Every line that can be spoken, the most important ones first."""
    module = load("lines", "tools/quiz/lines.py")
    order = module.FIRST + [c for c in module.LINES if c not in module.FIRST]
    return {f"quiz/{c}_{i}": text for c in order for i, text in enumerate(module.LINES[c]) if "%s" not in text}


def roasts():
    """What the narrator of the random event says, in both languages, English first."""
    lines = load("roasts", "tools/lang/roasts.py").lines()
    return {f"roast/{language}/{about}{i}": row[k] for k, language in enumerate(("en", "de")) for about, rows in lines.items() for i, row in enumerate(rows)}


def kid():
    """The little vaper only speaks German. His lines are the ones in the speech bubbles."""
    texts = json.loads((ROOT / "src/main/resources/assets/lockout/lang/de_de.json").read_text())
    start = "event.lockout.vape_kid."
    # Written like it is said on the playground, spoken like the letters are read out loud.
    said = lambda t: t.replace("AFK", "ah eff kah").replace("NPC", "Enn Peh Ceh").replace("GG", "Geh Geh").replace("IQ", "Ih Kuh").replace("W,", "Weh,")
    return {f"kid/{k[len(start):]}": said(t) for k, t in texts.items() if k.startswith(start) and k[-1].isdigit()}


def sentences():
    return narrator() | rainer() | roasts() | kid()


def entries():
    path = ASSETS / "sounds.json"
    sounds = {k: v for k, v in json.loads(path.read_text()).items() if not k.startswith("voice.")}
    voices = {f"voice.{shot.replace('/', '.')}": {"sounds": [{"name": f"lockout:voice/{shot}", "stream": True} | ({"attenuation_distance": 28} if shot.startswith("kid") else {})]} for shot in sentences() if (OUT / f"{shot}.ogg").exists()}
    path.write_text(json.dumps(voices | sounds, indent="\t", ensure_ascii=False) + "\n")
    print(len(voices), "voices in sounds.json")


def record(model, shots, take, out, voice, words):
    import soundfile
    import torch
    from qwen_tts import Qwen3TTSModel
    speaker = Qwen3TTSModel.from_pretrained(model, device_map="cuda" if torch.cuda.is_available() else "cpu", dtype=torch.bfloat16)
    prompt = speaker.create_voice_clone_prompt(ref_audio=soundfile.read(voice), ref_text=words)
    texts = sentences()
    # Sentences of similar length together, so that nobody waits for the longest.
    # Within blocks of thirty, so that the important ones still come first.
    shots = [s for i in range(0, len(shots), 30) for s in sorted(shots[i:i + 30], key=lambda s: len(texts[s]))]
    for i in range(0, len(shots), 5):
        group = shots[i:i + 5]
        torch.manual_seed(take)
        waves, rate = speaker.generate_voice_clone(text=[texts[s] for s in group], language=["English" if s.startswith("roast/en") else "German" for s in group], voice_clone_prompt=prompt, max_new_tokens=200)
        for shot, wave in zip(group, waves):
            with tempfile.NamedTemporaryFile(suffix=".wav") as raw:
                soundfile.write(raw.name, wave, rate)
                subprocess.run(["ffmpeg", "-v", "error", "-y", "-i", raw.name, "-af", MASTER, "-ac", "1", "-ar", "44100", "-c:a", "libvorbis", "-q:a", "1" if shot.startswith(("roast", "kid")) else "5", str(out / f"{shot}.ogg")], check=True)
            print(shot, flush=True)


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("shots", nargs="*")
    parser.add_argument("--model", default="Qwen/Qwen3-TTS-12Hz-1.7B-Base")
    parser.add_argument("--take", type=int, default=1)
    parser.add_argument("--out", type=pathlib.Path, default=OUT)
    parser.add_argument("--entries", action="store_true")
    parser.add_argument("--rainer", action="store_true")
    parser.add_argument("--roasts", action="store_true")
    parser.add_argument("--kid", action="store_true")
    args = parser.parse_args()
    if not args.entries:
        args.out.mkdir(parents=True, exist_ok=True)
        for folder in ("quiz", "roast/en", "roast/de", "kid"):
            (args.out / folder).mkdir(parents=True, exist_ok=True)
        todo = args.shots or [s for s in (rainer() if args.rainer else roasts() if args.roasts else kid() if args.kid else narrator()) if not (args.out / f"{s}.ogg").exists()]
        # The quiz has its own host, also in the trailer.
        voices = {"quiz": (RAINER, RAINER_TEXT), "kid": (KID, KID_TEXT)}
        for who in ("quiz", "kid", None):
            part = [s for s in todo if (s.split("/")[0] if s.split("/")[0] in voices else None) == who]
            if part:
                record(args.model, part, args.take, args.out, *voices.get(who, (REFERENCE, REFERENCE_TEXT)))
    if args.out == OUT:
        entries()
