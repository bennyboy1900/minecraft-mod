![Rambazamba](src/main/resources/assets/lockout/textures/gui/logo.png)

# Rambazamba

Eine Fabric-Mod für Minecraft 26.4.1 mit einer gemeinsamen Lobby und mehreren Spielmodi. Alles läuft in einer eigenen Welt. Deine normalen Survival-Welten bleiben unverändert.

| Modus | Worum es geht |
| --- | --- |
| **LOCKOUT Auktion** | Teams ersteigern Fähigkeiten und bezahlen mit Handicaps. Danach geht es auf die Karte. |
| **LOCKOUT Klassisch** | Direkt auf die Karte: Wer eine Aufgabe zuerst schafft, sperrt das Feld für alle anderen. |
| **Random Events** | Survival zusammen bis zum Enderdrachen, aber jede Minute passiert etwas. 362 Events. |
| **Death Swap** | Alle paar Minuten steht jeder dort, wo eben noch ein anderer war. Bau Fallen und überleb die der anderen. |
| **Markt** | Alle starten mit 1.000 Münzen. Verkaufen, Preise beobachten, Special Items kaufen, am Ende gewinnt der Reichste. |
| **Force** | Alle bekommen gleichzeitig dieselbe zufällige Quest. Wer sie zuerst schafft, holt den Punkt, und sofort kommt die nächste. |
| **Lucky Pillars** | Jeder steht auf seiner eigenen Säule und bekommt alle paar Sekunden ein zufälliges Item. Wer als Letzter oben ist, gewinnt. |
| **Quiz** | Eine ganze Gameshow mit Rainer Zufall: Fragen, große Klappe, Experimente, Minispiele und ein Finale. Auch für Leute, die nicht kämpfen wollen. |
| **Maulwurf** | Nachtschicht in einer Bergbaustadt: Alle arbeiten, aber einer von euch ist ein Maulwurf. Findet ihn, bevor er euch findet. |
| **Manhunt** | Einer rennt zum Drachen, die anderen jagen. Oder alle zusammen gegen Bots vom Ordnungsamt, die genau wie ihr mit nichts anfangen. |

## Schnellstart

1. Mod installieren: [docs/installation.md](docs/installation.md)
2. Im Hauptmenü auf **Rambazamba** klicken und die Welt erstellen.
3. In der Lobby an der Wand Modus und Einstellungen wählen, dann **SPIEL STARTEN**.

Mit Freunden spielen, auch über Essential: [docs/multiplayer.md](docs/multiplayer.md)

## Steuerung

| Taste | Funktion |
| --- | --- |
| B | Karte öffnen, in Death Swap: neue Fähigkeit wählen, im Markt: Marktbildschirm, in Force: alle Quests und Punkte nach Art |
| G | Im Markt: Gegenstand in der Hand verkaufen, mit Schleichen alles davon. In Force: für das Überspringen stimmen |
| Z | In Lucky Pillars: Fähigkeit einsetzen |
| V | Ausrüstung aller Teams |
| R, G, H | Drei aktive Fähigkeiten, in LOCKOUT ist H der strategische Bonus |
| N, M | Event-Review: weiter zum nächsten Event, Menü mit Notizen und Items |
| O | Spielmenü: fortsetzen, überspringen, abbrechen, persönliche Optionen |

Das Kürzel für die Sprachausgabe (Narrator) liegt mit dieser Mod nicht mehr auf Strg+B. Unter „Steuerung“ lässt es sich frei belegen, am Anfang ist es leer.

| Befehl | Funktion |
| --- | --- |
| `/settings` | Alle Einstellungen aller Modi, in der Lobby und mitten in der Runde |
| `/rambazamba stop` | Spiel sofort beenden, alle zurück in die Lobby |
| `/rambazamba end` | Runde jetzt auswerten, danach Siegerehrung |
| `/randomqueue` | Random Events: Events heimlich in die Warteschlange stellen |

Diese Befehle darf nur der Host oder ein OP nutzen, Cheats sind dafür nicht nötig. `/settings` öffnen darf jeder, ändern kann dort nur der Host oder ein OP.

## Einstellungen im Spiel

`/settings` oder O und dann **Einstellungen** zeigt zuerst alle Modi groß in der Mitte. Ein Klick öffnet die Einstellungen des Modus, links wechselst du über die Icons zu den anderen, und die Suche geht über alle Modi. Der große Bildschirm in der Lobby funktioniert genauso. Wählt dort der Host einen Modus, wird er auch gespielt.

- Während einer Runde zeigt der Rand jeder Zeile, wann eine Änderung gilt: **grün** sofort, **orange** ab der nächsten Runde. Orange ist, was beim Start gebaut oder verteilt wird, zum Beispiel Kartengröße, Säulen, Auktionen oder Startmünzen.
- Eine kürzere Rundenlänge beendet die Runde nie sofort, es bleibt mindestens eine Minute.
- Was sofort gilt, steht kurz danach für alle im Chat.

## Lobby

Die Lobby ist eine fliegende Insel. Im Norden steht die Einstellungswand, im Osten Vorschau und Nachschlagewerk, im Süden die Spielerverwaltung, im Westen die Team-Werkzeuge. Die Tore der Teams stehen rund um die Mitte verteilt. Wer von der Insel springt, steht gleich wieder am Startpunkt.

- **Einstellungswand:** Modus, Regeln und bei LOCKOUT per Slider, wie viel Prozent der Aufgaben aus welcher Art kommen.
- **Parcours** (grünes Feld links neben der Einstellungswand): fünf Etappen in der Luft über der Insel, von ganz leicht bis extrem. Die Zeit läuft ab dem ersten Sprung, auch nach einem Sturz. Auf dem Startfeld schleichen bringt dich zum letzten Checkpoint zurück, die drei besten Zeiten hängen darüber.
- **Teams:** Klick auf den Glasblock vor einem Tor.
- **Spieler** (Wand im Süden, hinter dem Startpunkt): Der Ersteller der Welt und OPs setzen Spieler in Teams oder auf Zuschauer. Der Ersteller vergibt OP-Rechte, damit andere die Einstellungswand bedienen können.
- **Nachschlagewerk** (Podest vor dem Brett): alle Quests, Vorteile, Handicaps, Fähigkeiten, Events und Waren, nach Modus sortiert. In der Spielerverwaltung lässt es sich für alle außer OPs sperren.

Alle Tasten lassen sich in den Minecraft-Einstellungen ändern. Unter „Persönliche Optionen“ gibt es Lautstärken und reduzierte Bewegung.

## Trailer

Vor der Runde erklärt ein kurzer Film den Modus: mit euren eigenen Figuren, Kamerafahrten und einem deutschen Sprecher. Die Szenen spielt der Server live in einem eigens gebauten Tal, die von Lucky Pillars hoch über der Leere.

- **Leertaste** stimmt fürs Überspringen. Der Trailer endet erst, wenn alle Mitspieler dafür sind, auch der Host kann das nicht allein. Zuschauer zählen nicht mit.
- An der Einstellungswand unter „Trailer“: immer, nur beim ersten Mal oder aus. Eine Revanche beginnt immer ohne Trailer.
- Die Lautstärke des Sprechers steht unter „Persönliche Optionen“.

## Random Events: Einstellungen

An der Wand stellst du Abstand, Intensität, Ziel, Leben, seltene Specials und jede Event-Kategorie einzeln ein. **Tod beendet den Run** beendet das Spiel, sobald jemand stirbt.

**Synchronsprecher** gibt jedem drei Sounds nacheinander und nimmt mit dem Mikrofon auf, aber nur zwischen „Aufnehmen“ und „Stopp“. Die Aufnahme geht an die Mitspieler und liegt bis zum Ende der Runde im Spielstand. Wie nah man dran war, rechnet `Likeness.java` aus. Welche Sounds drankommen, steht in `DubSounds.java`.

Am Ende zeigt eine Übersicht alle Spieler und das tödlichste Event. Dazu gibt es elf Titel wie Pechvogel, Glückspilz oder Boxsack mit den Zahlen aller Spieler, und eine Liste, wer wann woran und bei welchem Event gestorben ist.

### Event-Review

In den Einstellungen von Random Events steht unten der Knopf **Alle Events testen**, an der Wand in der Lobby unten rechts. Er fragt den Host nach einem Passwort. Danach kommen alle Events nacheinander, zuerst die, die noch niemand gesehen hat.

- **N** (Weiter) bricht das laufende Event sofort ab und startet das nächste. Sonst läuft es in voller Länge, und das nächste kommt acht Sekunden danach.
- **M** öffnet das Menü: Notizfeld zum Event, Pause, Nochmal, Zurück, Neuer Ort, Übersicht aller Notizen und alle Custom Items. Strg+Enter im Notizfeld heißt Weiter. Wer im Menü ist, bekommt keinen Schaden, und das nächste Event wartet.
- Schreiben und Items holen darf jeder Mitspieler, weiterschalten nur der Host.
- Gespeichert wird von allein, im Minecraft-Ordner unter `rambazamba-review/`: `notizen.md` zum Lesen, `notizen.json` für das Spiel. Der Ordner gehört zu keiner Welt, beim nächsten Mal geht es dort weiter. Wer bei jemand anderem mitspielt, bekommt eine Kopie.
- Was der Host sonst eingestellt hat, gilt im Review nicht und ist danach wieder da.

## Death Swap

- Nach jedem Tausch wählst du eine von drei Fähigkeiten. Drei passen gleichzeitig, danach ersetzt eine neue eine alte. 21 gibt es nur in diesem Modus, zum Beispiel Phasenschritt, Fehlalarm, Falltür, Schleudersitz, Eiskapsel, Tarnung und Karma.
- Stirbt jemand in den 45 Sekunden nach dem Tausch, zählt das als Falle für den, der vorher dort stand.
- Wer keine Leben mehr hat, schaut zu. Zuschauer sehen mit B, welche drei Fähigkeiten jeder zur Wahl hat, was er nimmt und was er schon besitzt. Der letzte Spieler oder das letzte Team gewinnt.
- An der Wand stellst du Abstand, Leben, Rundenlänge, Fähigkeiten-Plätze und die Tausch-Uhr ein. Die Uhr kann auch versteckt laufen.
- Allein spielst du gegen Herobrine, der bei jedem Tausch eine seiner Fallen bereithält.

## Markt

- Fast jeder Gegenstand hat einen Preis, über 1.500 insgesamt. Gecraftetes richtet sich nach seinem Rezept. Verkauft jemand viel, sinkt der Preis und erholt sich langsam wieder.
- 34 Wirtschaftsevents aus der Minecraft-Welt bewegen die Preise, zum Beispiel Streik der Eisengolems, Piglins im Goldrausch oder Börsenkrach. 20 Sekunden vorher gibt es ein Gerücht.
- Im Laden gibt es 13 Special Items: Sternenspitzhacke und Sternenschaufel (3×3), Sternenaxt (ganzer Baum), Sternenhacke (5×5 ernten), Händlerstab, Wünschelrute, Sprengladung, Schmelzamulett, Magnet, Goldene Waage, Kopfgeldmünze, Endertasche und Rückkehrrolle. Dazu Dienste wie Zollschranke, Lebensversicherung und Gerücht, Waren und Bücher.
- Dorfbewohner suchen große Mengen eines Gegenstands. Wer zuerst liefert, bekommt die Belohnung.
- An der Wand stellst du Rundenlänge, Startmünzen, Preisreaktion, Events, Laden, Rangliste und Verlust beim Tod ein.
- Preise, Events und Laden stehen in `data/lockout/lockout/market.json`.

## Force

- Über 840 Quests in zehn Arten: Item, Block, Mob, Crafting, Biom, Struktur, Höhe, Tod, Fortschritt und Challenge. Jede Art lässt sich an der Wand abschalten.
- Jede Quest hat ihr eigenes Zeitlimit. Schafft sie niemand, kommt eine neue ohne Punkt.
- Die Quests werden im Lauf der Runde schwerer. Laufen zwei hintereinander ab, wird es wieder etwas leichter.
- Biome und Strukturen werden nur verlangt, wenn sie in Reichweite liegen. Was jemand schon dabei hat, kommt nicht dran.
- Gegenstände, Erfahrung und Fortschritte bleiben die ganze Runde, auch nach einem Force Tod.
- Mehr als die Hälfte der Spieler kann eine Quest wegstimmen. Bei Gleichstand entscheidet eine letzte Quest. Beides ist abschaltbar.
- Die Quests stehen in `data/lockout/lockout/force.json` und werden von `tools/lang/force.py` erzeugt.

## Lucky Pillars

- Zwölf Karten von Classic bis Greenhouse. Jede hat eigene Gefahren, ein eigenes Endspiel und eine große Kulisse außerhalb des Spielfelds. Zur Mitte und zu den anderen kommt nur, wer baut. Die Anordnung der Säulen und ihr Abstand sind einstellbar.
- Immer genau ein Item, auch bei Blöcken. Die Chance auf ein zweites ist eine Einstellung und ab Werk aus.
- Beute gibt es nur in den Truhen in der Mitte. Sie werden alle 90 Sekunden aufgefüllt.
- Fünf eigene Items mit eigenem Modell: Enterhaken, Riesenpilz, Zauberbohnen, Menschenkanone und Ballons. Dazu kommt fast alles aus Minecraft. An der Wand steht, wie oft sie kommen und wie viele jeder höchstens bekommt. Die Sperrliste schaltet einzelne aus.
- 15 Fähigkeiten auf einer Taste.
- Sechs Voreinstellungen: Klassisch, Erweitert, Chaos, Wettkampf, Übermächtig und Party.
- Wer allein startet, bekommt drei Puppen zum Üben.

## Quiz

- Eine Show hat ab Werk 15 Runden, ein Finale und eine Siegerehrung mit Pokal. Moderator ist Rainer Zufall, im Publikum sitzen ein paar Hundert Leute.
- Geantwortet wird immer mit den Zahlentasten 1 bis 9, egal wie die Hotbar belegt ist. In den Minispielen gelten wieder deine eigenen Tasten.
- Über 20 Formate: Quizfragen, Schätz mal, Rezepte, Texturen aus der Nähe, Geräusche raten, Wer bin ich und mehr. Dazu 18 Spiele direkt auf der Leinwand und 22 Minispiele in eigenen Arenen.
- **Große Klappe**: Alle überbieten sich, wie viel sie schaffen. Wer das nicht glaubt, drückt den Buzzer, und dann muss der andere es vormachen. 125 Mutproben.
- **Was passiert, wenn?**: Erst tippen, dann läuft das Experiment wirklich vor euren Augen ab.
- Antworten mit 1 bis 4, buzzern mit einem Klick oder der Leertaste. Alles Weitere steht im Spiel unten am Bild.
- Acht Voreinstellungen, vom Quizabend über Party bis Experte. Wer keine Mobs, kein PvP oder keine Geschicklichkeit mag, schaltet sie an der Wand aus.
- Wer allein startet, spielt gegen zwei Computer-Kandidaten.
- Kürzere Shows, eine ruhige Kamera und die Lautstärke des Publikums sind einstellbar.
- Die Fragen gibt es nur auf Deutsch.
- Der Trailer lässt sich mit `record` als Film aufnehmen, siehe [docs/bauen.md](docs/bauen.md).

## Maulwurf

Ab einem Spieler, gedacht für vier und mehr. Bis sechs füllen Lehrlinge auf, die selbst arbeiten, reden, abstimmen und auch Maulwurf sein können.

- **Ablauf:** Ihr startet auf einem Luftschiff über der Stadt. Dort steht die Wand mit Rollen und Einstellungen, der Knopf darunter startet die Schicht. Wer später in die Welt kommt, landet auch dort
- **Kumpel** arbeiten mit echtem Minecraft: Erz abbauen und schmelzen, Weizen ernten und Brot backen, Schafe scheren, angeln, Schienen legen, Ventile drehen. 17 Quests gibt es. Ist der Balken voll, gewinnen sie
- **Maulwürfe** töten heimlich auf vier Arten, schlüpfen durch Löcher im Boden und sabotieren: Licht, Kessel, Gas, Funk, Einsturz, Türen und Maskerade, bei der alle gleich aussehen
- **Grubentafel (B):** Karte, Quests, Sabotagen und Abstimmung
- **R** tötet oder meldet eine Leiche, **G** gräbt, **H** ist die Spezialfähigkeit. Die Tasten sind dieselben wie bei den Events und lassen sich ändern
- **Sondertouren:** Durch die Mine fahren Loren, in die man einsteigen kann. Im See geht es mit Blasen nach unten und wieder nach oben, und zwei Bücherregale sind Türen
- **Finale:** Kann niemand mehr rausgewählt werden, hält der Förderkorb am Turm. Wer hineinkommt, rettet die Kumpel

## Manhunt

Zu zweit bis zu acht, oder allein gegen Bots.

- **Normal**: Ein Runner mit einem Leben muss den Drachen töten. Die Hunter kommen immer wieder und haben einen Kompass, der ungefähr zu ihm zeigt. Ist er in einer anderen Welt, sagt der Kompass das und zeigt zum Portal.
- **Balanced**: mehr Herzen für den Runner, Kompass nur alle 30 Sekunden, tote Hunter warten, 8 Sekunden Schutz nach einem Portal.
- **Gegen Bots**: Alle rennen zusammen vor 1 bis 10 Bots weg. Sie hacken Holz, bauen Werkzeug, suchen Eisen und gehen dann jagen, auch durch Nether und End. Wer stirbt, kommt wieder und holt seine Sachen. Sechs Sorten: Blitzer, Kontrolleur, Hausmeister, Finanzamt, TÜV und Praktikant.
- Wer raus ist, schaut zu: Zahl drücken springt zu jemandem, nochmal drücken schaut durch seine Augen, die Inventartaste zeigt alle. Weiter als 100 Blöcke kommt man nicht weg.

## Fun-Extras

Unten in der Ecke der Einstellungen, neben dem Schleimball. Hier spielen nur Bots, ihr schaut zu und mischt euch ein.

- **Bot-Speedrun**: 1 bis 10 Runner spielen Minecraft durch, so schnell sie können: Portal aus einem Lavasee, Fahrten durch den Nether, Betten gegen den Drachen. Wer mag, lässt Hunter auf sie los. Stufe, Sorte und Ausrüstung gehen für jeden Bot einzeln.
- **Bot-Schlacht**: Rot gegen Blau, bis zu 500 gegen 500. Erst Schonzeit zum Buddeln und Ausrüsten, dann Krieg. Karten: Ameisenglas (nur einen Block dick, man sieht alles), Insel, Schlucht, Himmelsinseln, Kolosseum, echte Welt. Zehn Sorten vom Fallenbauer bis zum Maulwurf, fünf Taktiken. Statt Bots gehen auch 43 Mobs als Team, zum Beispiel Wardens gegen Eisengolems. Startausrüstung, eine Tasche mit beliebigen Items, Leben, Schaden, Tempo, Körpergröße, Schwerkraft, Wetter und Regeln stellt ihr je Team oder für die Welt ein, oder ihr nehmt einen von neun fertigen Kämpfen.
- **Zuschauen**: Die Hotbar ist voll mit Werkzeugen: Inventare ansehen, Sachen fallen lassen, Blitz, TNT und Meteore, Mobs, Segen und Fluch, Events, Zeit anhalten oder beschleunigen. Rechtsklick auf einen Bot zeigt Taschen, Rolle, Werte und Plan.

## Weitere Seiten

- [Selbst bauen](docs/bauen.md)
- [Was getestet ist und was nicht](docs/getestet.md)
- [Archiv: erstes Ideen-Dokument für Events](docs/event-ideen-1.md)

Texturen und Shader sind für diese Mod entstanden. Die Klänge sind Arrangements aus den Aufnahmen, die Minecraft mitbringt, und die Musik sind Schallplatten aus dem Spiel: Otherside, Relic und Creator in der Lobby, Pigstep in der Auktion und Lava Chicken bei der Siegerehrung. In den Trailern laufen Creator, Pigstep, Precipice, Chirp, Otherside und Blocks. Die Mod verweist nur darauf und enthält davon keine Audiodateien.

Die Stimme der Trailer ist künstlich und gehört keinem echten Menschen: Sie wurde nach einer Beschreibung erzeugt, mit [Qwen3-TTS](https://github.com/QwenLM/Qwen3-TTS) (Apache-Lizenz 2.0). `tools/make_voice.py` nimmt neue Sätze mit derselben Stimme auf.

Das Event „Alles, was du sagst, ist weg“ versteht Sprache mit [Vosk](https://alphacephei.com/vosk/) und den kleinen Modellen für Deutsch und Englisch (Apache-Lizenz 2.0). Die Mod lädt sie beim ersten Mal selbst herunter, rund 113 MB. Erkannt wird alles auf dem eigenen PC, es geht kein Ton ins Internet.
