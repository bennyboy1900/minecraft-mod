# KI-Labor

Eine eigenständige Fabric-Mod für Minecraft 26.4.1. Bots lernen darin durch Ausprobieren, Belohnung und Strafe. Man kann ihnen zusehen, Generationen vergleichen und selbst gegen sie kämpfen.

Die Mod liegt komplett in diesem Ordner, hat einen eigenen Build und braucht Rambazamba nicht. Sind beide installiert, sitzt der Knopf „KI-Labor“ im Titelbildschirm direkt unter dem von Rambazamba.

## Installieren

Benötigt werden Minecraft 26.4.1, Fabric Loader ab 0.20.1, die passende Fabric API und Java 25. Die Datei `ki-labor-….jar` kommt in den Ordner `mods`.

Selbst bauen:

```
cd ki-labor
./gradlew build
```

Das Ergebnis liegt in `build/libs`. Die Mod ist für den Einzelspieler gedacht.

## Der schnellste Weg

1. Im Titelbildschirm auf **KI-Labor** klicken und **Minecraft lernen** oder **PvP** aussuchen. Beides ist komplett getrennt.
2. **Minecraft lernen**: „Training starten“ läuft im Hintergrund, auch im Hauptmenü und beim Spielen. Mit „Zuschauen“ und „Testlauf“ siehst du jederzeit, was sie gerade können.
3. **PvP**: trainieren lassen, in der Arena zuschauen oder selbst zum Duell antreten.

| Taste | Wirkung |
|---|---|
| K | Menü öffnen |
| U | Kamera lösen, noch einmal: zurück zum Bot |
| , und . oder Pfeiltasten | zum vorigen oder nächsten Bot |
| Maus ziehen, Mausrad | Kamera um den Bot drehen, näher ran oder weiter weg |
| Tab halten | bei ganzen Läufen alle Schritte |

Alle Tasten lassen sich in den Minecraft-Optionen ändern. In Welten von Rambazamba tun K, U, Komma und Punkt nichts.

## Minecraft lernen

Die Bots können am Anfang **nichts**. Es gibt keine eingebauten Abläufe, keine Wege, keine Tricks und kein mitgeliefertes Training. Alle teilen sich ein neuronales Netz, das mit Zufallszahlen startet.

- **Was ein Bot tun kann:** laufen, springen, schleichen, schauen, linke und rechte Maustaste, etwas in die Hand nehmen, ein Rezept anklicken. Alle drei Ticks drückt er neue Tasten.
- **Was ein Bot sieht:** 77 Blickstrahlen nach vorn, die am ersten Block enden. Dazu spürt er, was ihn berührt, und weiß, was in seinen Taschen ist. Durch Wände sieht er nie etwas (das prüft ein Test).
- **Was er gesagt bekommt:** nur das Ziel, zum Beispiel „Hol 8 Stämme“. Bei Laufen, Springen und Bauen kennt er die Richtung zum Ziel. Wie etwas geht, sagt ihm niemand.
- **Wofür es Belohnung gibt:** Ziel erreicht, näher gekommen, am gesuchten Block Fortschritt gemacht, etwas zum ersten Mal in der Hand, neue Orte. Schaden und Tod kosten.

Gelernt wird mit PPO (Proximal Policy Optimization). 256 Bots üben gleichzeitig in kleinen nachgebauten Welten im Speicher, mit derselben Spielerphysik, denselben Abbauzeiten und Rezepten wie in Minecraft. Nur deshalb geht es über tausendmal schneller als im echten Spiel. Beim Zuschauen spielt dasselbe Netz mit demselben Körper in echten Blöcken.

Jede Übung fängt leicht an und wird schwerer, sobald sie klappt. Die nächste wird erst freigeschaltet, wenn die davor halbwegs sitzt.

| Ganzer Lauf | Einzelne Übungen |
|---|---|
| Holz, Werkbank, Holzspitzhacke, Stein, Steinspitzhacke, Eisen, Ofen, Schmelzen, Eisenspitzhacke, Diamant | Laufen, Springen, Kämpfen, Bauen, Wasser-MLG |

Gemessen mit vier Prozessorkernen, von null an. Die Zahl sagt, wie viele der letzten ganzen Übungsläufe den Schritt geschafft haben, jeder ohne alles in einer neuen Übungswelt:

| Training | Holz | Holzspitzhacke | Steinspitzhacke | Eisen | Eisenspitzhacke | Diamant |
|---|---|---|---|---|---|---|
| 3 min | 53 % | 52 % | 18 % | 0 % | 0 % | 0 % |
| 5 min | 77 % | 76 % | 55 % | 5 % | 0 % | 0 % |
| 9 min | 86 % | 86 % | 76 % | 29 % | 0 % | 0 % |
| 20 min | 87 % | 87 % | 86 % | 32 % | 6 % | 2 % |

Jedes Training verläuft anders, weil der Zufall mitspielt. Echte Minecraft-Welten sind schwerer als die Übungswelten, vor allem beim Eisen.

**Nicht dabei** sind Nether und Enderdrache. Das von null zu lernen schafft ein normaler PC nicht in vernünftiger Zeit, und feste Abläufe soll es hier nicht geben.

### Zuschauen

- **Übungswelten**: bis zu 100 Bots, jeder auf seiner eigenen Insel. Alles gemischt, ganze Läufe oder nur eine Übung.
- **Testlauf**: bis zu 16 Bots starten ohne alles in einer normalen Minecraft-Welt mit echten Monstern und Truhen.
- **Generationen**: Rund 25 frühere Gehirne bleiben gespeichert, auch Generation 0. Jedes lässt sich ansehen und vergleichen.
- **Inventar**: Shift + Rechtsklick auf einen Bot oder seine Karte. Mit freier Kamera reicht ein Rechtsklick.

Das Training läuft dabei weiter, und wer keinen festen Stand ansieht, bekommt bei jedem neuen Versuch das neueste Gehirn.

### Optionen

Unter **Optionen** steht, wie viele Prozessor-Threads das Training bekommt, voreingestellt ist die Hälfte. „KI-Labor löschen“ löscht nach einer Rückfrage alles, was das Labor je gespeichert hat.

## PvP

Eine neue Gruppe kann schon kämpfen, sie startet mit dem Können aus einem langen Training und wird von da an besser. Wer lieber alles von Anfang an sehen will, legt unter „Mehr zeigen“ eine Gruppe mit „+ Von null“ an.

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
| `life` | „Minecraft lernen“: Körper, Augen, Übungswelten, Aufgaben, Training, Generationen |
| `macro` | altes vereinfachtes Survival, im Menü nicht mehr erreichbar |
| `lab` | Gruppen, Generationen, Prüfungen, Speichern |
| `mc` | Bots, Arenen und Duelle im echten Spiel |
| `client` | Menüs und Kamera |

`./gradlew test` prüft unter anderem, dass die Bots messbar lernen, dass am Anfang niemand etwas weiß, dass die besten Versuche gespeichert und nachgeahmt werden und dass nach einem Neustart alles noch da ist.

Befehle zum Testen, nur mit Operator-Rechten: `/kilabor status`, `/kilabor stop`, `/kilabor arena <modus|lager> <anzahl> <zeitraffer>`, `/kilabor wild <anzahl>`.
