"""Turns what the editors wrote (questions.txt, guesses.txt, lines.py) into data/lockout/quiz/*.json.

  python3 tools/quiz/make_quiz.py

The lines get the length of their recordings (assets/lockout/sounds/voice/quiz, see tools/make_voice.py), so that the
show waits for the host. Whether ids and numbers are right is checked by the game: /rambazamba quiz check."""
import importlib.util, json, math, pathlib, re, subprocess, sys, zlib

HERE = pathlib.Path(__file__).resolve().parent
RESOURCES = HERE.parent.parent / "src/main/resources"
OUT = RESOURCES / "data/lockout/quiz"
VOICE = RESOURCES / "assets/lockout/sounds/voice/quiz"


def ident(prefix, text):
    return f"{prefix}_{zlib.crc32(text.encode()):08x}"


def rows(name):
    text = (HERE / name).read_text()
    for number, line in enumerate(text.split("\n"), 1):
        if line.startswith("== ") or re.match(r"\d \| ", line):
            yield number, line


def parts(text):
    return [t.strip() for t in text.split(";") if t.strip()]


def stage(icon):
    return "mob:" + icon.removesuffix("_spawn_egg") if icon.endswith("_spawn_egg") else "item:" + icon


def questions():
    out, category, kind = [], "", ""
    for number, line in rows("questions.txt"):
        if line.startswith("== "):
            category, kind = line[3:].rsplit(" ", 1)
            continue
        f = [t.strip() for t in line.split(" | ")]
        assert 5 <= len(f) <= 6, (number, line)
        level, question, answers, info, icon = int(f[0]), f[1], f[2], f[3], f[4]
        entry = {"cat": category, "level": level, "type": kind, "q": question, "info": info}
        icons = parts(icon)
        if kind == "true":
            assert answers in ("ja", "nein"), number
            entry |= {"a": [], "right": int(answers == "ja")}
        elif kind == "multi":
            right, wrong = (parts(t) for t in answers.split("//"))
            assert len(right) + len(wrong) in (5, 6) and len(right) >= 3, number
            entry |= {"a": right + wrong, "right": len(right)}
        else:
            entry["a"] = parts(answers)
            assert len(entry["a"]) == 4, (number, line)
            if kind != "choice":
                assert len(icons) == 4, (number, line)
        assert kind == "odd" or len(set(entry["a"])) == len(entry["a"]), number
        assert max(map(len, entry["a"]), default=0) <= 60, (number, line)
        entry |= {"icons": icons, "show": stage(icons[0]) if kind in ("choice", "true", "odd") else ""}
        entry["id"] = ident(kind, question if kind != "odd" else answers)
        if len(f) == 6:
            entry["check"] = f[5]
        out.append(entry)
    assert len({e["id"] for e in out}) == len(out)
    return out


def scaled(text, decimals):
    return round(float(text.replace(",", ".")) * 10 ** decimals)


def guesses():
    out = []
    for number, line in rows("guesses.txt"):
        f = [t.strip() for t in line.replace(" | | ", " |  | ").split(" | ")]
        assert 8 <= len(f) <= 9, (number, f)
        decimals = max(len(t.split(",")[1]) if "," in t else 0 for t in (f[2], f[4], f[5]))
        entry = {"id": ident("g", f[1]), "level": int(f[0]), "q": f[1], "value": scaled(f[2], decimals), "dec": decimals, "unit": f[3], "min": scaled(f[4], decimals),
                 "max": scaled(f[5], decimals), "info": f[6], "icon": f[7], "show": stage(f[7])}
        assert entry["min"] <= entry["value"] <= entry["max"], number
        if len(f) == 9:
            entry["check"] = f[8]
        out.append(entry)
    return out


def seconds(path):
    return float(subprocess.run(["ffprobe", "-v", "error", "-show_entries", "format=duration", "-of", "csv=p=0", str(path)], capture_output=True, text=True, check=True).stdout)


def lines():
    spec = importlib.util.spec_from_file_location("lines", HERE / "lines.py")
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    out = {}
    for category, texts in module.LINES.items():
        out[category] = []
        for i, text in enumerate(texts):
            file = VOICE / f"{category}_{i}.ogg"
            out[category].append({"text": text} | ({"ticks": math.ceil(seconds(file) * 20)} if file.exists() and "%s" not in text else {}))
    return out


def write(name, data):
    OUT.mkdir(parents=True, exist_ok=True)
    (OUT / f"{name}.json").write_text(json.dumps(data, ensure_ascii=False, indent="\t") + "\n")


if __name__ == "__main__":
    q, g, l = questions(), guesses(), lines()
    write("questions", q)
    write("guesses", g)
    write("lines", l)
    kinds = {k: sum(e["type"] == k for e in q) for k in ("choice", "true", "multi", "order", "odd")}
    print(len(q), "questions", kinds, "|", len(g), "guesses |", sum(map(len, l.values())), "lines,", sum("ticks" in x for v in l.values() for x in v), "spoken")
