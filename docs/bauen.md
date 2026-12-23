# Selbst bauen

Nötig ist nur ein **JDK 25**. Gradle bringt das Projekt mit.

```bash
./gradlew build          # Tests und JAR, liegt danach in build/libs/
./gradlew test           # nur die Tests der Spielregeln
./gradlew runClient      # Minecraft mit der Mod starten
```

Unter Windows `gradlew.bat` statt `./gradlew`.

## Aufbau

| Ordner | Inhalt |
| --- | --- |
| `src/main/java/dev/lockout/core` | Spielregeln ohne Minecraft-Klassen: Karte, Auktion, Wertung, Einstellungen |
| `src/main/java/dev/lockout/game` | Ablauf einer Runde, Teams, Speichern; jeder Modus erbt von `Mode` |
| `src/main/java/dev/lockout/events` | Random Events, eine Datei je Kategorie |
| `src/client/java` | Lobby-Wände, Kamera, HUD, Bildschirme, Effekte |
| `src/gametest` | Testkonsole, die ein echtes Spiel steuert |
| `src/main/resources/data/lockout/lockout` | Aufgaben, Belohnungen und Handicaps als JSON |

## Erzeugte Dateien

Texte, Shader und Klänge nicht von Hand ändern, sondern das Skript:

```bash
python3 tools/lang/lang.py       # Deutsch und Englisch
python3 tools/make_shaders.py    # Bildeffekte
python3 tools/make_logo.py       # Logo und Icon, braucht Pillow
python3 tools/sounds.py          # Klänge und Musik
python3 tools/make_voice.py      # Sprecher der Trailer, braucht qwen-tts und ein Sprachmodell
```

## Testkonsole

```bash
./gradlew runClientGameTest -Pconsole=/tmp/konsole
```

Startet das Spiel und führt Skripte aus, die als Datei `in` in den Ordner gelegt werden. Mit `-Pjoin=localhost:25565` tritt es stattdessen einem Server bei, ein zweiter Client braucht dazu einen eigenen Namen: `-Pname2=Zweiter`. In einer Welt mit Cheats helfen außerdem `/lockout event <name>`, `/lockout claim <feld>` und `/lockout time <sekunden>`.
