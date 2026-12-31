# KI-Labor

Eine eigenständige Fabric-Mod für Minecraft 26.4.1. Bots lernen darin durch Ausprobieren, Belohnung und Strafe. Man kann ihnen zusehen, Generationen vergleichen und selbst gegen sie kämpfen.

Die Mod liegt komplett in diesem Ordner, hat einen eigenen Build und braucht Rambazamba nicht. Sind beide installiert, sitzt der Knopf „KI-Labor“ im Titelbildschirm direkt unter dem von Rambazamba.

![Aufnahme eines Laufs in der Netherfestung](docs/uebersicht.png)

## Installieren

Benötigt werden Minecraft 26.4.1, Fabric Loader ab 0.20.1, die passende Fabric API und Java 25. Die Datei `ki-labor-….jar` kommt in den Ordner `mods`.

Selbst bauen:

```
cd ki-labor
./gradlew build
```

Das Ergebnis liegt in `build/libs`. Die Mod ist für den Einzelspieler gedacht.

## Der schnellste Weg

1. Im Titelbildschirm auf **KI-Labor** klicken und **Speedrun** oder **PvP** aussuchen. Beides ist komplett getrennt, mit eigenen Menüs und eigenen Welten.
2. **Speedrun**: „Generation 0 starten“ öffnet eine nagelneue Welt, und die Kamera ist gleich beim ersten Bot.
3. **PvP**: trainieren lassen (läuft auch auf dem Titelbildschirm weiter), in der Arena zuschauen oder selbst zum Duell antreten.

| Taste | Wirkung |
|---|---|
| K | Menü öffnen |
| U | Kamera lösen, noch einmal: zurück zum Bot |
| , und . | zum vorigen oder nächsten Bot, in Aufnahmen zum vorigen oder nächsten Schritt |
| Tab halten | im Speedrun alle Schritte neben der Rangliste |

Alle Tasten lassen sich in den Minecraft-Optionen ändern.

## Speedrun

Eine Generation ist ein Rennen in echten Minecraft-Welten, vom ersten Holz bis zum Enderdrachen. Alle Bots starten auf derselben Map, aber jeder ist allein in seiner eigenen Kopie von Oberwelt, Nether und Ende. Danach geben die Besten weiter, wie sie spielen, und die nächste Generation startet von selbst, auf Wunsch auf einer neuen Map.

**Jede Zahl im Menü kommt aus so einem echten Lauf.** Es gibt keine Schnellrechnung mehr, die etwas anderes behauptet als das, was man in der Welt sieht.

- **Programmiert** ist, wie man Minecraft spielt: Wege finden, abbauen, bauen, kämpfen, Portal gießen, Lohen, Enderperlen, Stronghold und Drache. Die Bots benutzen dafür denselben Läufer wie der Manhunt-Modus von Rambazamba.
- **Gelernt** wird die Strategie: wie viele Ruten, Perlen, Betten, Blöcke und Mahlzeiten man mitnimmt, ob sich Dorf und Bogen lohnen, was man weglässt und wie sicher die Hände sind. Bleibt die Map gleich, merken sie sich auch, wo Lava, Festung und Stronghold liegen.
- **Beste Läufe**: Die schnellsten und die ersten Läufe zu jedem Schritt werden aufgenommen und lassen sich im Spiel noch einmal anschauen, mit freier Kamera, Pause und Sprung zu jedem Schritt.
- **Aus Fehlern gelernt** wird direkt: Stirbt mindestens ein Viertel der Bots an derselben Sache (kein Essen, zu wenig Rüstung, Endermen), nimmt die ganze nächste Generation mehr Essen, mehr Eisenrüstung oder ein Boot mehr mit. Auf der Übersicht steht, was sie daraus gemacht haben.
- **Eigene Runde**: 1 bis 300 Bots nur zum Zuschauen, immer in einer neuen Welt. Bis 8 Bots bekommt jeder seine eigene Kopie, darüber stehen alle mit Abstand in einer Welt. Das Training bleibt davon unberührt.
- Wer stirbt, fängt am Startpunkt wieder an. Sterben kostet nur Zeit.

Bei hohem Tempo wartet die Uhr auf die Welt, wenn sie noch nicht fertig gebaut ist, damit kein Bot vor leerem Land herumsteht. In der Einstellung „Es wird Nacht“ lässt sich wählen, ob es dunkel wird. Standard ist immer Tag, weil die Bots nachts oft sterben. Weiter weg als etwa 50 Blöcke von Bots und Zuschauer halten Tiere und Monster still, das spart die meiste Rechenzeit.

**Gemessen am 31.12.2026** (16 Läufe, zwei Maps je Generation, 40 Spielminuten, immer Tag): Alle 16 bauten das Portal, 14 kamen in den Nether oder weiter, 7 hatten die Lohenruten, der schnellste nach 20:31. Enderperlen, Ende und Drache hat in dieser Zeit niemand geschafft. Ob Generation 1 besser ist als Generation 0, ließ sich mit so wenigen Läufen nicht zeigen: Auf der einen Map war sie schneller, auf der anderen schlechter.

## PvP

Die Kits sind fest eingestellt, mit echten Items und Verzauberungen: Mace mit Windkugeln, Speer mit Lunge III, Speer und Mace zusammen, TNT-Lore, Netherite mit Totem, Schwert, Axt mit Schild, Schwert mit Schild, Bogen, volle Ausrüstung und Fäuste. Von allein kommt niemand darauf, dass man sich hochschießen, mit Lunge hinüberfliegen und dann mit der Mace zuschlagen kann. Deshalb macht ein programmierter Vorführer diese Tricks anfangs vor. Je besser die Bots werden, desto weniger zählt er, danach lernen sie nur noch aus eigenen Kämpfen.

**Training → Kampftraining** mischt acht Arten zu üben, jede von aus bis viel:

| Art | Wirkung |
|---|---|
| Sparring | einfache Gegner mit festen Regeln, daran wird jedes Kit gemessen |
| Liga | frühere Generationen, wer die Gruppe öfter schlägt, kommt öfter dran |
| Jäger | ein eigenes Netz sucht nur nach Schwächen der Gruppe und spielt danach in der Liga mit |
| Lehrmeister | Kämpfe gegen den Vorführer selbst |
| Technik | der Kampf beginnt mitten im Trick |
| Endspiel | beide haben kaum noch Leben |
| Handicap | einer startet geschwächt |
| Kit gegen Kit | beide haben verschiedene Kits |

Die letzten zwei und der Lehrmeister sind anfangs aus, weil sie im Vergleich für gleiche Kämpfe nichts brachten. Sie lohnen sich, wenn man sich auf etwas Bestimmtes vorbereiten will.

![Kampftraining](docs/kampftraining.png)

Wer nur hinter dem Schild wartet, verliert Punkte. Vorher endeten Kämpfe zwischen zwei guten Bots mit Schild fast immer unentschieden.

Mit Speer und Mace gewinnen die Bots vor allem mit Windkugel und Mace. Den Sprung mit Lunge dazwischen nutzen sie selten. Ihn stärker zu belohnen machte sie im Test schwächer, deshalb bleibt es bei einem kleinen Anreiz.

**Duell → Bot gegen Bot** lässt zwei beliebige Bots gegeneinander antreten, auch aus verschiedenen Gruppen oder Generationen und mit verschiedenen Kits. Zusehen kann man in der Arena, oder man lässt in Sekunden 200 Kämpfe ausrechnen. Mit `/kilabor duell mace` (oder `spear_mace`, `spear`, `cart`, `totem` und so weiter) kämpft man ohne Menü selbst gegen den besten Bot.

![Bot gegen Bot](docs/bot-gegen-bot.png)

## Wie die PvP-Bots lernen

Jede Gruppe teilt sich neuronale Netze. Was ein Bot erlebt, lernen alle.

| Netz | Entscheidet | Wie oft |
|---|---|---|
| Kampf | Laufen, Springen, Sprinten, Schleichen, Zielen, Schlagen, Schild, Bogen | 10× pro Sekunde |
| Bewegung | dasselbe für Parkour, Brücken, MLG, Clutch und Hochbauen | 10× pro Sekunde |

Gelernt wird mit PPO, einem üblichen Verfahren für Reinforcement Learning, vollständig in Java und ohne fremde Bibliotheken. Dazu kommen:

- **Passende Schwierigkeit**: Jede Übung hat 24 Stufen. Geübt wird vor allem das, was manchmal gelingt.
- **Trainer**: Schwache Fähigkeiten kommen öfter dran.
- **Gegner**: das eigene aktuelle Können, frühere Generationen und einfache Partner mit festen Regeln, die stehen bleiben, angreifen, umkreisen oder fliehen.
- **Ruhige Netze**: Gespielt, geprüft und gespeichert wird der Durchschnitt der letzten Lernschritte. Der gewann im Test 58 % gegen das neueste Netz allein.
- **Vom Ersten lernen**: Von jeder Fähigkeit werden die 16 besten Versuche Schritt für Schritt gespeichert, mit Name und Generation (**Statistiken → Meister**). Beim Lernen dienen sie allen anderen als Vorbild. Alte Bestleistungen verlieren langsam an Wert und werden durch neue ersetzt.
- **Neues ausprobieren**: In 8 von 100 Versuchen folgt ein Bot absichtlich einem ungewöhnlichen Einfall. Geht es schief, wird daraus nicht gelernt. Gehört es zu den besten Versuchen, wird es zum Vorbild. Der Anteil ist einstellbar.
- **Verschiedene Kampfplätze**: flach, mit Blöcken, Hügeln, Wasser, Mauern oder einer Anhöhe.
- **Vererbung**: Sechs Charakterwerte je Bot werden an Nachkommen weitergegeben und verändern sich leicht.
- **Prüfungen**: Nach jeder Generation beantworten alle dieselben Aufgaben. Nur so sind Generationen vergleichbar, und nur daraus ergeben sich die Phasen 1 bis 4.

### Zeitraffer in einer sichtbaren Welt

Im Zeitraffer rechnet jeder Übungsplatz mehrere Schritte je Tick auf mehreren Prozessorkernen, die Welt zeigt den aktuellen Stand. Körper und Blöcke gibt es nur in deiner Nähe, weiter weg üben die Bots im Speicher weiter. Sind es zu viele für den Rechner, sinkt der Zeitraffer von selbst, damit das Spiel flüssig bleibt. Im Test (4 Kerne) brauchte ein Tick mit 200 Bots bei 8× etwa 3 bis 7 ms von 50. In Echtzeit ohne Zeitraffer üben nur die Bots in deiner Nähe.

### Gemessen

Tempo auf demselben Rechner mit 4 Kernen und derselben Gruppe: vorher 34.000, jetzt 96.000 Entscheidungen pro Sekunde.

Die Werte sind der Anteil geschaffter Prüfungen über alle Schwierigkeiten. Beide Gruppen begannen bei null, trainiert wurde auf 2 bis 3 Kernen, während nebenher anderes lief:

| Fähigkeit | Vorher, 41 Minuten | Jetzt, 10 Minuten |
|---|---|---|
| Gelände | 100 % | 100 % |
| Hochbauen | 100 % | 100 % |
| Brückenbau | 22 % | 97 % |
| Parkour | 94 % | 97 % |
| Monster und Bosse | 65 % | 89 % |
| MLG mit Wassereimer | 69 % | 66 % |
| Clutch | 56 % | 53 % |

Der große Sprung beim Brückenbau kommt von einer besseren Übung: Vorher lohnte es sich, loszurennen und zu springen, jetzt zählt nur Boden unter den Füßen. Hinüberspringen gilt nicht. Ob das Lernen vom Ersten für sich allein hilft, ließ sich in kurzen Vergleichen nicht sicher messen, die Unterschiede lagen im Bereich des Zufalls.

## Grenzen

- Kämpfe und Bewegung üben die Bots in einer Nachbildung der Minecraft-Physik. Kleine Unterschiede zum echten Spiel bleiben.
- Während eines Duells liegt dein Inventar nur im Arbeitsspeicher. Beim Verlassen der Welt kommt es zurück, nach einem Absturz mitten im Kampf unter Umständen nicht.
- Alle Texte sind deutsch.

## Speicherort

`ki-labor/` im Spielordner. Gesichert wird jede Minute, beim Pausieren und beim Beenden. Von jeder Gruppe bleibt der vorige Stand als Sicherung liegen, entfernte Gruppen werden nur verschoben.

## Für Entwickler

| Ordner | Inhalt |
|---|---|
| `learn` | Netze und PPO |
| `sim` | Physik, Kampf und Bewegungsübungen |
| `play` | der Speedrun: Läufer, Welten, Generationen, Aufnahmen |
| `macro` | altes vereinfachtes Survival, im Menü nicht mehr erreichbar |
| `lab` | Gruppen, Generationen, Prüfungen, Speichern |
| `mc` | Bots, Arenen und Duelle im echten Spiel |
| `client` | Menüs und Kamera |

`./gradlew test` prüft unter anderem, dass die Bots messbar lernen, dass am Anfang niemand etwas weiß, dass die besten Versuche gespeichert und nachgeahmt werden und dass nach einem Neustart alles noch da ist.

Befehle zum Testen, nur mit Operator-Rechten: `/kilabor status`, `/kilabor stop`, `/kilabor arena <modus|lager> <anzahl> <zeitraffer>`, `/kilabor wild <anzahl>`.
