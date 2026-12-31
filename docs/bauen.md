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
python3 tools/make_percent.py    # Ziffern für Prozent statt Herzen, braucht Pillow
python3 tools/make_fat.py       # Schweiß und Dellen für fette Mobs, braucht Pillow
python3 tools/make_sick.py      # Icons der Krankheiten und Windpocken, braucht Pillow
python3 tools/make_genes.py     # Haut, Fell, Federn und Hörner der Gene, Spritze, braucht Pillow
python3 tools/make_gene_icons.py # Icons der Gene, braucht Pillow und numpy
python3 tools/make_gene_flesh.py # Muskeln und Hände mit Fingern, braucht Pillow und numpy
python3 tools/sick_sounds.py     # Husten, Niesen und Co., siehe klang-quellen.md
python3 tools/make_stands.py     # Markisen, Schilder und Menütafeln der Stände
python3 tools/make_logo.py       # Logo und Icon, braucht Pillow
python3 tools/make_storm.py     # Rauch, Gischt und Klang von Tornado und Tsunami, braucht Pillow
python3 tools/make_racers.py     # Modelle und Texturen der Sportwagen, braucht Pillow
python3 tools/make_snail.py      # Modell und Haut der Schnecke, braucht Pillow und numpy
python3 tools/make_exo.py        # Metall vom Exoskeleton, braucht Pillow
python3 tools/make_hunter.py     # Haut des Hunters, braucht Pillow
python3 tools/make_nanobots.py   # Haut, Sichtfeld und Symbole der Nanobots, braucht Pillow
python3 tools/exo_sounds.py      # Klänge vom Exoskeleton, braucht numpy und ffmpeg
python3 tools/racer_sounds.py    # Motoren der Sportwagen, siehe klang-quellen.md
python3 tools/sounds.py          # Klänge und Musik
python3 tools/make_voice.py      # Sprecher der Trailer, braucht qwen-tts und ein Sprachmodell
```

## Testkonsole

```bash
./gradlew runClientGameTest -Pconsole=/tmp/konsole
```

Startet das Spiel und führt Skripte aus, die als Datei `in` in den Ordner gelegt werden. Mit `-Pjoin=localhost:25565` tritt es stattdessen einem Server bei, ein zweiter Client braucht dazu einen eigenen Namen: `-Pname2=Zweiter`. In einer Welt mit Cheats helfen außerdem `/lockout event <name>`, `/lockout sick <krankheit> <stärke 1-3>`, `/lockout gene <gen>`, `/lockout claim <feld>` und `/lockout time <sekunden>`.

`sorted on` schaltet „Verbesserte Transparenz“ ein. `bots 3` lässt in einer eigenen Welt drei Mitspieler dazukommen, die herumstehen, sterben und wiederkommen. So lassen sich Ergebnisseiten allein ansehen.

Ohne Bildschirm (`xvfb-run`) hilft `SDL_VIDEO_FORCE_EGL=1`, wenn das Fenster nicht aufgeht.

`as Alex rail*0*40` lässt einen dieser Mitspieler etwas tun, hier mit der Orbital Railgun schießen (Sternchen stehen für Leerzeichen).
`clip <ordner> <bilder pro sekunde> <ticks> <tick:befehl*mit*sternen> …` filmt das laufende Spiel flüssig, egal wie lange ein Bild dauert, zum
Beispiel `clip /tmp/clip 30 200 10:turn*90*5*25 15:hold*attack 80:release*attack`. Es entsteht `video.mp4` im Ordner (braucht `ffmpeg`), den Ton dazu setzt `tools/film_sound.py` zusammen.
Dabei helfen `aim*husk*0.3` (schaut dem nächsten nach, `aim*off` beendet das), `full` (Ulti der Helden bereit), `alone` (fünf Minuten kein weiteres Event)
und `rest on` (zeichnet beim Warten nichts, geht viel schneller).

Neue Strecken für `CHASE`: `c-boat`, `c-slime`, `c-hay`, `c-ladder`, `c-pearl`, `c-void`, `start`, `startnether`, `startsea`, `sail`, `row`, `rod`, `rodup`, `spear`, `lance`, `dive`, `pearls`, `baiter`, `bomb`. Höchstens sieben je Server.

Bots filmen: `site <x> <z>` sucht eine flache Wiese, `scene <ordner> <bilder/s> <strecke> <bot> <x> <y> <z> <wann@ticks@abstand@höhe> …` spielt dort eine Strecke aus `Chase` und filmt den Bot von außen (`<ordner>_0`, `_1`, …). `wann`: `t100` ab diesem Tick, `d20` höchstens so weit weg, `p9` so nah am Portal, `s:grave` was er vorhat, sonst was er gerade tut (`pillar`, `bridge`, `tease`, …). Vorher eine Manhunt-Runde starten und mit `bots 1` jemanden dazuholen, den er jagt.

`climb 0 68` läuft in der Lobby den Parcours wirklich ab, nur mit Tasten und Maus. Dafür vorher auf das Startfeld stellen.

`record <ordner> <bilder pro sekunde> <erste szene>` nimmt den Trailer der laufenden Runde Bild für Bild auf, egal wie langsam der Rechner ist. Das geht nur in einer eigenen Welt, nicht auf einem Server. `bare on` lässt vorher die Untertitel weg. Die Liste der Klänge landet daneben, `python3 tools/film_sound.py <ordner> ton.wav` mischt daraus die Tonspur. So ist der Trailer vom Quiz entstanden:

```bash
printf 'set mode quiz\nset tutorial always\nbare on\nact start\nrecord /tmp/film 30 quiz_open\n' > /tmp/konsole/in
python3 tools/film_sound.py /tmp/film /tmp/film/ton.wav
ffmpeg -framerate 30 -i /tmp/film/%05d.png -i /tmp/film/ton.wav -c:v libx264 -crf 18 -pix_fmt yuv420p -c:a aac trailer.mp4
```

## Hindernisläufe für die Bots

```bash
./gradlew runEventSweep -Plab=/tmp/lab.txt -PlabOnly=bridge,tower,wild*
```

Schickt die Bots (`Human`) ohne Bild durch gebaute Strecken und echtes Gelände und schreibt auf, wie sie durchkommen. Ohne `-PlabOnly` laufen alle. Mit `LAB_PATH=1` steht jeder Tick im Bericht.
Bei den Strecken heißt `FAIL` manchmal nur, dass das Ziel schon tot war. Vorher `eula.txt` und `server.properties` in `build/run/eventSweep` anlegen und die alte Welt dort löschen.

## Bots von Manhunt

```bash
./gradlew runEventSweep -Ptrial=/tmp/trial.txt -PtrialTicks=6000
CHASE=tower,nether,end ./gradlew runEventSweep -Ptrial=/tmp/chase.txt -PtrialTicks=2000
```

Die Umgebungsvariable `LEVEL` (0 easy bis 3 brutal) stellt die Stufe ein. `DUEL=3,2 ./gradlew runEventSweep -Plab=/tmp/duel.txt -PlabOnly=duel*` lässt zwei Stufen gegeneinander kämpfen.

Das erste lässt alle sechs Sorten mit nichts anfangen und schreibt auf, wie weit sie kommen. Heißt die Datei etwas mit `chase`, jagen sie stattdessen Testspieler. Mehrere Läufe gleichzeitig gehen mit `-PsweepPart=A` und eigenem Port in `build/run/eventSweepA/server.properties`.

Speedrunner und Bot-Schlacht (Fun-Extras), auch ohne Bild:

```bash
STAGE=fresh LEVELS=3,2 SHIFT=40 ./gradlew runEventSweep -Ptrial=/tmp/sprint.txt -PtrialTicks=60000
BATTLE=bt_map=ant,bt_r_size=100,bt_b_size=10 EVENTS=400:meteors ./gradlew runEventSweep -Ptrial=/tmp/battle.txt -PtrialTicks=3000
```

Feldherr läuft genauso: `BATTLE=mode=warlord,wl_prep=90,wl_ai=hard GENERALS=1`, dann spielt der Computer beide Seiten und der Bericht zeigt Lager, Coins, Trupps, Außenposten und Katapult. `tight` zählt, wie viele Bots enger als 1,3 Blöcke an einem Kumpel stehen. Die Map mit den zwei Burgen baut `Fort`, die Wege darauf kennt `Paths`, die Formation eines Trupps steht in `Band`, die Vorteile der Außenposten in `Outposts`.

Der Dateiname entscheidet: `sprint` lässt je Zahl in `LEVELS` einen Speedrunner los, `battle` eine ganze Schlacht. `STAGE` ist der Anfang: `fresh`, `portal`, `nether`, `fort`, `tall`, `strong` (alle Augen dabei) `end`, `bare` (das End ohne Betten) oder `melee` (ein Kampf nach dem anderen in einem geschlossenen Raum, die Zeilen mit `CARD` sind die Auswertung). `SHIFT` sucht andere Orte. `BATTLE` nimmt alle Einstellungen, die mit `bt_` anfangen, `EVENTS` löst zu einem Tick etwas aus, `ONE=0/12` schreibt einen einzelnen Bot mit. Dazu gehört in `server.properties` `level-type=lockout\\:lockout`.

`STAGE=bow` ist der Drachenkampf mit Bogen, 48 Pfeilen und Betten. `POOL=20 WIDTH=4 UNTIL=nether` lässt 20 Runner nacheinander los, immer vier zugleich, jeden bis zu diesem Abschnitt, und schreibt je Lauf eine Zeile mit den Zeiten. Im End geht nur `WIDTH=1`, sonst teilen sie sich einen Drachen. `CLEVER=0` oder `1` nimmt in der Schlacht Rot oder Blau das Verteilen und Ausweichen weg, zum Vergleichen, `EVERY` bestimmt, wie oft eine Zeile kommt. `PLAIN=0` oder `1` nimmt im Duell einem der beiden die Angewohnheiten aus `Habits`.

`speedrun <ordner> <bilder/s> <höchstens so viele ticks>` filmt in der Testkonsole die Höhepunkte eines laufenden Bot-Speedruns: Was vorne passiert, bekommt je nach Art ein paar kurze Clips, dazwischen läuft das Spiel ohne Bild so schnell es geht. `list.txt` im Ordner sagt, was auf welchem Clip ist. `leg <fort|tall|strong|end>` setzt den Runner an den Anfang dieses Abschnitts (zum Filmen und Nachstellen). Mit `hands off` und `hud off` verschwinden Zuschauer-Leiste und Anzeige.

Kamerafahrten in `clip`: `arc*x*y*z*weit*hoch*von*bis*ticks` kreist um einen Punkt, `ride*x*y*z*x*y*z*ticks*x*y*z` fährt von A nach B und schaut dabei auf C, `swirl` wie `arc` um die Mitte des Kampfes, `stay` hält an.

## Dauertest der Events

```bash
./gradlew runEventSweep -Psweep=/tmp/bericht.txt -PsweepPlace=surface
```

Startet einen Server ohne Bild und lässt jedes Event einmal laufen, so schnell der Rechner kann. Drei Testspieler laufen dabei herum und drücken alles durcheinander. Nach jedem Event steht im Bericht `ok` oder `LEFT` mit dem, was liegen geblieben ist, zum Beispiel Mobs, geliehene Gegenstände oder Effekte. Vorher braucht der Ordner `build/run/eventSweep` eine `eula.txt` und eine `server.properties` mit `level-type=lockout\\:lockout`, `online-mode=false`, `max-tick-time=-1` und `pause-when-empty-seconds=0`.

- `-PsweepPlace=` `surface`, `cave`, `nether` oder `end`
- `-PsweepChaos=true` Mitten im Event sterben, vom Server gehen, wiederkommen und die Dimension wechseln
- `-PsweepOnly=boulder,tornado` nur diese Events
- `-PsweepCut=100` jedes Event nach so vielen Ticks abbrechen wie mit „Weiter“ im Event-Review; 4 Ticks später darf nichts übrig sein
- `-PsweepPlayers=5` mehr Spieler, `-PsweepSeed=7` anderer Zufall
- `-PsweepPart=0 -PsweepParts=3` nur jedes dritte Event, für mehrere Server nebeneinander
