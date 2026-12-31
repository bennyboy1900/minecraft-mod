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

1. Im Titelbildschirm auf **KI-Labor** klicken und aussuchen, wofür die Bots trainieren: Speedrun, PvP, Full Netherite oder How Did We Get Here.
2. **Trainieren** drücken. Das läuft auch auf dem Titelbildschirm weiter und rechnet so schnell, wie der Computer kann.
3. Unter **Welten** das **Trainingslager** starten. Bis zu 300 Bots üben gleichzeitig in einer sichtbaren Welt, U folgt dem Ersten der Rangliste.
4. Unter **Duell** selbst gegen einen Bot antreten.

| Taste | Wirkung |
|---|---|
| K | Menü öffnen |
| U | dem Ersten der Rangliste folgen, noch einmal: aufhören |
| , und . | zum vorigen oder nächsten Bot |

Alle Tasten lassen sich in den Minecraft-Optionen ändern.

## Vier Ziele

Jede Gruppe trainiert für genau ein Ziel. Netze, Wissen, Bestleistungen und Generationen liegen getrennt in einem eigenen Ordner, und jedes Ziel hat seine eigene Laborwelt. Wer eine neue Welt mit den Arenen erstellt, wird beim ersten Betreten nach dem Ziel gefragt.

| Ziel | Worum es geht |
|---|---|
| Speedrun | so schnell wie möglich zum Enderdrachen |
| PvP | 1 gegen 1 mit elf Kits, von der Faust bis zu Speer und Mace |
| Full Netherite | so schnell wie möglich eine komplette Netheritrüstung |
| How Did We Get Here | so schnell wie möglich alle 35 Effekte gleichzeitig |

Speedrun, Netherite und Effekte werden in einer vereinfachten Fassung des Spiels geübt. In echten Welten können die Bots nicht brauen und weder Wither noch Leuchtfeuer benutzen, die Effekte gibt es deshalb nur in der Simulation vollständig.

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

## Was es gibt

- **Training**: acht Modi, frei mischbar. Anzahl der Bots, parallele Welten, Tempo der Simulation, Lerntempo und Lauftempo sind getrennt einstellbar.
- **Bots**: Rangliste, Werte, Herkunft und Entwicklung jedes einzelnen Bots.
- **Welten**: Trainingslager, einzelne Modi oder echtes Survival ansehen, Ticktempo und Zeitraffer ändern, Bots schubsen, Monster setzen, eigene Arenen bauen und speichern. Mehrere Gruppen können nebeneinander in derselben Welt trainieren. Unter PvP kämpfen auf Wunsch alle in einer einzigen großen Arena.
- **Duell**: 1 gegen 1 gegen jede gespeicherte Generation, danach eine Auswertung für beide Seiten.
- **Statistiken**: Lernkurve, Fähigkeiten, Gruppen, Generationen, Strategien, Meister, Wissen und Turniere, bei denen man das Kit aussuchen kann.

## Niemand sagt ihnen, wie Minecraft geht

Eine neue Gruppe weiß nicht, dass Bäume Holz geben, wie eine Spitzhacke gemacht wird oder woher Obsidian, Lohenruten und Enderperlen kommen. Sie kann nur erkunden, graben, kämpfen, sich verstecken und ausprobieren:

- **Unbekanntes abbauen**: Ein Block, den sie sehen, mit dem Werkzeug, das sie haben. Mit dem falschen kommt nichts heraus.
- **Ein unbekanntes Wesen angreifen** und sehen, was es fallen lässt.
- **Einen Gegenstand an etwas benutzen**, zum Beispiel den Wassereimer an Lava.
- **Dinge kombinieren**: ein bis drei Gegenstände in einem von sechs Mustern oder im Ofen.

Was klappt, steht mit Name und Generation im Wissensbuch (**Statistiken → Wissen**) und ist ab dann für die ganze Gruppe möglich. Auch Sackgassen merkt sie sich. Einen Portalrahmen kennt sie erst, wenn jemand eine Portalruine gesehen hat, und Netherfestungen erst, wenn jemand vor einer stand. 44 Dinge gibt es zu entdecken.

Damit sie auch das Herausfinden selbst lernen, beginnen 30 % der Durchgänge ohne oder nur mit einem Teil des Wissens. **Alles vergessen** löscht das Wissen, Kämpfen und Bewegen bleiben.

Gemessen: Im schnellen Training fand eine neue Gruppe aus 100 Bots, die nur Strategie übte, in 30 Sekunden alle 44 Dinge, nach rund 125.000 Versuchen. In einer echten Welt fanden 60 trainierte Bots mit gelöschtem Wissen in etwa 8 Spielminuten 12 Dinge, bis zu Steinspitzhacke, Ofen und Kohle.

Vorgegeben bleiben die Ziele, also welche Schritte Belohnung bringen, und die Auswahl der Muster und Handgriffe. Ein Bot stellt sich keine neuen Aktionen aus dem Nichts vor.

![Wissen](docs/wissen.png)

## Kein Schritt ist Pflicht

Der **Weg zum Drachen** auf der Übersicht ist kein Plan, sondern zeigt, was die Bots wirklich machen. Wer ohne einen Schritt weiterkommt, hat ihn ausgelassen und bekommt dafür genauso viel wie jemand, der ihn gemacht hat. Weil Zeit etwas kostet, lohnen sich Abkürzungen.

In den Nether führen drei Wege, und alle müssen erst entdeckt werden:

- **Mit Diamanten**: Diamantspitzhacke, dann zehn Obsidian abbauen.
- **Gießen**: eine Form aus Stein neben einem Lavasee, dann Eimer für Eimer Lava mit Wasser zu Obsidian machen. Darauf kommt nur, wer schon ein Portal gesehen hat und weiß, was Wasser mit Lava macht.
- **Portalruine**: Truhe leeren, weinenden Obsidian aus dem Weg räumen, Lücken mit gefundenem oder gegossenem Obsidian schließen. Weinenden Obsidian bricht auch eine Steinspitzhacke weg, es dauert nur etwa eine Minute und bringt nichts ein.

![Erst die Form, dann das fertige Portal](docs/portal.png)

Auch Rüstung, Schild oder Eisenspitzhacke sind freiwillig. Schritte, die zuletzt meist fehlen, sind in der Leiste durchgestrichen und haben einen goldenen Balken. Fährt man mit der Maus darüber, steht dort, wie viele Bots sie auslassen. Wer einem Bot in einer Survival-Welt folgt, sieht oben links dessen eigenen Weg.

Gemessen: Eine neue Gruppe entdeckte beide Abkürzungen selbst. Nach 100 Sekunden Training waren in der vereinfachten Fassung von rund 18.300 Portalen 98 % gegossen und 2 % reparierte Ruinen. Nur eines entstand aus selbst abgebautem Obsidian.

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
- **Ruhige Netze**: Gespielt, geprüft und gespeichert wird der Durchschnitt der letzten Lernschritte. Der gewann im Test 58 % gegen das neueste Netz allein.
- **Vom Ersten lernen**: Von jeder Fähigkeit werden die 16 besten Versuche Schritt für Schritt gespeichert, mit Name und Generation (**Statistiken → Meister**). Beim Lernen dienen sie allen anderen als Vorbild. Alte Bestleistungen verlieren langsam an Wert und werden durch neue ersetzt.
- **Neues ausprobieren**: In 8 von 100 Versuchen folgt ein Bot absichtlich einem ungewöhnlichen Einfall. Geht es schief, wird daraus nicht gelernt. Gehört es zu den besten Versuchen, wird es zum Vorbild. Der Anteil ist einstellbar.
- **Zwischenstände**: Die Hälfte der Survival-Versuche beginnt dort, wo ein anderer schon war. Behalten werden die Stände mit der besten Ausrüstung, und Stellen, an denen es zuletzt voranging, kommen öfter dran.
- **Neugier**: Etwa jede dreißigste Entscheidung im Survival gehört etwas Unbekanntem in der Nähe, wenn es dort eines gibt, und jede hundertste einer frischen Entdeckung. Ohne das blieb eine Gruppe im Test vor den Lohen hängen, mit Neugier besiegte sie nach knapp zwei Minuten den Drachen in der vereinfachten Fassung.
- **Selten Benutztes**: Was im Survival bekannt ist, aber kaum jemand macht, bringt einen kleinen Bonus und wird ab und zu bewusst ausprobiert, solange es an der Stelle überhaupt geht. Erst damit begann die Gruppe für die Effekte in der Simulation zu brauen und den Wither zu besiegen.
- **Verschiedene Kampfplätze**: flach, mit Blöcken, Hügeln, Wasser, Mauern oder einer Anhöhe.
- **Vererbung**: Sechs Charakterwerte je Bot werden an Nachkommen weitergegeben und verändern sich leicht.
- **Prüfungen**: Nach jeder Generation beantworten alle dieselben Aufgaben. Nur so sind Generationen vergleichbar, und nur daraus ergeben sich die Phasen 1 bis 4.

### Gelernt oder programmiert?

Gelernt sind alle Bewegungen und Schläge in Kampf und Bewegungsübungen sowie die Strategie im Survival.

Programmiert sind die Regeln der Simulation, die Belohnungen, die einfachen Trainingspartner und im Survival die Ausführung einer Entscheidung: Wegsuche, Abbauen, das Auslegen eines bekannten Rezepts, das Gießen und Reparieren eines Portals, Schwimmen und der Weg, den Enderaugen zeigen. Kommt das Bewegungsnetz an einer Stelle zwei Sekunden lang nicht weiter, hilft eine einfache Regel über diese Stelle hinweg.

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
- Das ganze Spiel bis zum Drachen wird in einer stark vereinfachten Fassung geübt. In echten Welten kommen die Bots deutlich weniger weit, im Test bis zu Steinwerkzeug, Kohle und Rohreisen. Gießen, Ruine reparieren und der Gang in den Nether klappten in der echten Welt mit fertiger Ausrüstung neben einem Lavasee. Von null aus haben die Bots das dort noch nicht geschafft. **Durchgespielt hat noch kein Bot eine echte Welt.**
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

`./gradlew test` prüft unter anderem, dass die Bots messbar lernen, dass am Anfang niemand etwas weiß, dass die besten Versuche gespeichert und nachgeahmt werden und dass nach einem Neustart alles noch da ist.

Befehle zum Testen, nur mit Operator-Rechten: `/kilabor status`, `/kilabor stop`, `/kilabor arena <modus|lager> <anzahl> <zeitraffer>`, `/kilabor wild <anzahl>`.
