# KI-Labor

Eine eigenständige Fabric-Mod für Minecraft 26.4.1. Bots lernen darin durch Ausprobieren, Belohnung und Strafe. Man kann ihnen zusehen, Generationen vergleichen und selbst gegen sie kämpfen.

Die Mod liegt komplett in diesem Ordner, hat einen eigenen Build und braucht Rambazamba nicht. Sind beide installiert, sitzt der Knopf „KI-Labor“ im Titelbildschirm direkt unter dem von Rambazamba.

![Übersicht](docs/uebersicht.png)

![Trainingslager](docs/trainingslager.png)

## Installieren

Benötigt werden Minecraft 26.4.1, Fabric Loader ab 0.20.1, die passende Fabric API und Java 25. Die Datei `ki-labor-….jar` kommt in den Ordner `mods`.

Selbst bauen:

```
cd ki-labor
./gradlew build
```

Das Ergebnis liegt in `build/libs`. Die Mod ist für den Einzelspieler gedacht.

## Der schnellste Weg

1. Im Titelbildschirm auf **KI-Labor** klicken und eine Gruppe anlegen.
2. **Trainieren** drücken. Das läuft auch auf dem Titelbildschirm weiter und rechnet so schnell, wie der Computer kann.
3. Unter **Welten** das **Trainingslager** starten. Bis zu 100 Bots üben gleichzeitig in einer sichtbaren Welt.
4. Unter **Duell** selbst gegen einen Bot antreten.

| Taste | Wirkung |
|---|---|
| K | Menü öffnen |
| U | dem besten Bot folgen, noch einmal: aufhören |
| , und . | zum vorigen oder nächsten Bot |

Alle Tasten lassen sich in den Minecraft-Optionen ändern.

## Was es gibt

- **Training**: acht Modi, frei mischbar. Anzahl der Bots, parallele Welten, Tempo der Simulation, Lerntempo und Lauftempo sind getrennt einstellbar.
- **Bots**: Rangliste, Werte, Herkunft und Entwicklung jedes einzelnen Bots.
- **Welten**: Trainingslager, einzelne Modi oder echtes Survival ansehen, Ticktempo und Zeitraffer ändern, Bots schubsen, Monster setzen, eigene Arenen bauen und speichern.
- **Duell**: 1 gegen 1 gegen jede gespeicherte Generation, danach eine Auswertung für beide Seiten.
- **Statistiken**: Lernkurve, Fähigkeiten, Gruppen, Generationen, Strategien und Turniere.

## Niemand sagt ihnen, wie Minecraft geht

Eine neue Gruppe weiß nicht, dass Bäume Holz geben, wie eine Spitzhacke gemacht wird oder woher Obsidian, Lohenruten und Enderperlen kommen. Sie kann nur erkunden, graben, kämpfen, sich verstecken und ausprobieren:

- **Unbekanntes abbauen**: Ein Block, den sie sehen, mit dem Werkzeug, das sie haben. Mit dem falschen kommt nichts heraus.
- **Ein unbekanntes Wesen angreifen** und sehen, was es fallen lässt.
- **Einen Gegenstand an etwas benutzen**, zum Beispiel den Wassereimer an Lava.
- **Dinge kombinieren**: ein bis drei Gegenstände in einem von sechs Mustern oder im Ofen.

Was klappt, steht mit Name und Generation im Wissensbuch (**Statistiken → Wissen**) und ist ab dann für die ganze Gruppe möglich. Auch Sackgassen merkt sie sich. Einen Portalrahmen kennt sie erst, wenn jemand eine Portalruine gesehen hat, und Netherfestungen erst, wenn jemand vor einer stand. 42 Dinge gibt es zu entdecken.

Damit sie auch das Herausfinden selbst lernen, beginnen 30 % der Durchgänge ohne oder nur mit einem Teil des Wissens. **Alles vergessen** löscht das Wissen, Kämpfen und Bewegen bleiben.

Gemessen: Im schnellen Training fand eine neue Gruppe aus 100 Bots in einer Minute 41 der 42 Dinge, nach rund 76.000 Versuchen. In einer echten Welt fanden 60 trainierte Bots mit gelöschtem Wissen in etwa 8 Spielminuten 12 Dinge, bis zu Steinspitzhacke, Ofen und Kohle.

Vorgegeben bleiben die Ziele, also welche Schritte Belohnung bringen, und die Auswahl der Muster und Handgriffe. Ein Bot stellt sich keine neuen Aktionen aus dem Nichts vor.

![Wissen](docs/wissen.png)

## Wie die Bots lernen

Jede Gruppe teilt sich drei neuronale Netze. Was ein Bot erlebt, lernen alle.

| Netz | Entscheidet | Wie oft |
|---|---|---|
| Kampf | Laufen, Springen, Sprinten, Schleichen, Zielen, Schlagen, Schild, Bogen | 10× pro Sekunde |
| Bewegung | dasselbe für Parkour, Brücken, MLG, Clutch und Hochbauen | 10× pro Sekunde |
| Strategie | was als Nächstes dran ist, zum Beispiel Holz holen oder Eisen schmelzen | nach jeder Aufgabe |

Gelernt wird mit PPO, einem üblichen Verfahren für Reinforcement Learning, vollständig in Java und ohne fremde Bibliotheken. Dazu kommen:

- **Passende Schwierigkeit**: Jede Übung hat 24 Stufen. Geübt wird vor allem das, was manchmal gelingt.
- **Trainer**: Schwache Fähigkeiten kommen öfter dran.
- **Gegner**: das eigene aktuelle Können, frühere Generationen und einfache Partner mit festen Regeln, die stehen bleiben, angreifen, umkreisen oder fliehen.
- **Vererbung**: Sechs Charakterwerte je Bot werden an Nachkommen weitergegeben und verändern sich leicht.
- **Prüfungen**: Nach jeder Generation beantworten alle dieselben Aufgaben. Nur so sind Generationen vergleichbar, und nur daraus ergeben sich die Phasen 1 bis 4.

### Gelernt oder programmiert?

Gelernt sind alle Bewegungen und Schläge in Kampf und Bewegungsübungen sowie die Strategie im Survival.

Programmiert sind die Regeln der Simulation, die Belohnungen, die einfachen Trainingspartner und im Survival die Ausführung einer Entscheidung: Wegsuche, Abbauen, das Auslegen eines bekannten Rezepts und der Weg, den Enderaugen zeigen.

### Zeitraffer in einer sichtbaren Welt

Im Zeitraffer rechnet jeder Übungsplatz mehrere Schritte je Tick auf mehreren Prozessorkernen, die Welt zeigt den aktuellen Stand. Mit 100 Bots waren das im Test (4 Kerne, 8×) rund 8.300 Entscheidungen pro Sekunde bei stabilen 20 Ticks. In Echtzeit wären es etwa 1.000.

### Gemessen

Eine Gruppe mit 100 Bots nach rund 40 Minuten Training auf 2 bis 3 Kernen (49 Millionen Entscheidungen, 230 Generationen). Der Wert ist der Anteil geschaffter Prüfungen über alle Schwierigkeiten:

| Fähigkeit | Ergebnis |
|---|---|
| Gelände | 100 % |
| Hochbauen | 100 % |
| Parkour | 94 % |
| MLG mit Wassereimer | 69 % |
| Monster und Bosse | 65 % |
| Clutch | 56 % |
| Brückenbau | 22 %, steigt noch |

Gegen einfache Trainingspartner mit gleichem Schwert gewann sie 93 bis 100 % der Kämpfe. Beim Brückenbau zählt nur eine wirklich gebaute Brücke, hinüberspringen gilt nicht.

## Grenzen

- Kämpfe und Bewegung üben die Bots in einer Nachbildung der Minecraft-Physik. Kleine Unterschiede zum echten Spiel bleiben.
- Das ganze Spiel bis zum Drachen wird in einer stark vereinfachten Fassung geübt. In echten Welten kommen die Bots deutlich weniger weit, im Test bis zu Steinwerkzeug, Kohle und Rohreisen. Obsidian, Nether, Lohenruten und Perlen haben sie bisher nur in der vereinfachten Fassung erreicht. **Durchgespielt hat noch kein Bot eine echte Welt.**
- Während eines Duells liegt dein Inventar nur im Arbeitsspeicher. Beim Verlassen der Welt kommt es zurück, nach einem Absturz mitten im Kampf unter Umständen nicht.
- Alle Texte sind deutsch.

## Speicherort

`ki-labor/` im Spielordner. Gesichert wird jede Minute, beim Pausieren und beim Beenden. Von jeder Gruppe bleibt der vorige Stand als Sicherung liegen, entfernte Gruppen werden nur verschoben.

## Für Entwickler

| Ordner | Inhalt |
|---|---|
| `learn` | Netze und PPO |
| `sim` | Physik, Kampf und Bewegungsübungen |
| `macro` | vereinfachtes Survival für die Strategie |
| `lab` | Gruppen, Generationen, Prüfungen, Speichern |
| `mc` | Bots, Arenen und Duelle im echten Spiel |
| `client` | Menüs und Kamera |

`./gradlew test` prüft unter anderem, dass die Bots messbar lernen, dass am Anfang niemand etwas weiß und dass nach einem Neustart alles noch da ist.

Befehle zum Testen, nur mit Operator-Rechten: `/kilabor status`, `/kilabor stop`, `/kilabor arena <modus|lager> <anzahl> <zeitraffer>`, `/kilabor wild <anzahl>`.
