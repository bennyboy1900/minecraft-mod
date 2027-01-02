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
2. **Speedrun**: „Training starten“ öffnet die Welten, und die Kamera ist gleich beim spannendsten Bot. Unten am Bildschirm stehen Tempo, alle Bots und „Besten Lauf ansehen“.
3. **PvP**: trainieren lassen (läuft auch auf dem Titelbildschirm weiter), in der Arena zuschauen oder selbst zum Duell antreten.

| Taste | Wirkung |
|---|---|
| K | Menü öffnen |
| U | Kamera lösen, noch einmal: zurück zum Bot |
| , und . | zum vorigen oder nächsten Bot, in Aufnahmen zum vorigen oder nächsten Kapitel |
| Leertaste, Pfeiltasten | in Aufnahmen Pause und 10 Sekunden vor oder zurück |
| Maus ziehen, Mausrad | Kamera um den Bot drehen, näher ran oder weiter weg |
| Tab halten | im Speedrun alle Schritte neben der Rangliste |

Alle Tasten lassen sich in den Minecraft-Optionen ändern. In Welten von Rambazamba tun K, U, Komma und Punkt nichts.

## Speedrun

Jeder Bot spielt allein in einer eigenen echten Welt mit Oberwelt, Nether und Ende, vom ersten Holz bis zum Enderdrachen. Wer fertig ist oder hoffnungslos zurückliegt, fängt sofort den nächsten Versuch an. Zwischen zwei Generationen wird keine Welt mehr neu geladen.

**Jede Zahl im Menü kommt aus so einem echten Lauf.**

- **Programmiert** ist das Handwerk: Wege finden, abbauen, bauen, kämpfen, Portal gießen, Lohen, Enderperlen, Stronghold und Drache.
- **Gelernt** wird die Taktik, dreizehn Entscheidungen wie Betten, Essen, Rüstung, Dorf, Bogen oder wie früh man in Deckung geht.

### Wie das Training lernt

Der Weg ist in fünf Etappen geteilt: bis zum Eisen, bis in den Nether, Ruten und Perlen, bis ins Ende, Drachenkampf. Nach jedem Versuch wird für jede Etappe einzeln gemessen, wie lange sie gedauert hat. Ein Modell (bayessche lineare Regression) schätzt daraus, wie viele Minuten jede Wahl kostet und wie sicher das ist.

- Der erste Bot spielt immer so, wie es nach aktuellem Wissen am besten ist.
- Die anderen probieren aus, und zwar vor allem das, was noch unsicher ist und gut sein könnte (Thompson Sampling).
- Jeder zweite Bot übt nur eine Etappe, zum Beispiel den Drachen. Sind alle Etappen auf „Profi“, ist es nur noch jeder vierte, damit immer ganze Läufe dabei sind. Zum Üben bekommt er die Ausrüstung, die man bis dahin hätte.
- Auch ein verpatzter Lauf zählt: War der Anfang gut, lernt das Training das trotzdem.

Vorher wurde der beste Lauf als Ganzes kopiert und leicht verändert. In einer Simulation mit demselben Zufall ist das neue Verfahren nach 5 Generationen weiter als das alte nach 20 (`BrainTest`).

Auf der Seite **Gelernt** steht, wo die Zeit bleibt, welche Wahl bisher am schnellsten ist, wie viele Minuten die anderen kosten und wie sicher das ist.

**Zwei Wege zu den Enderperlen:** Mit einem Wirrwald in der Nähe jagen die Bots dort Endermen. Ist keiner in der Nähe, suchen sie eine Bastion, bauen die Goldblöcke ab, setzen sich einen Goldhelm auf und tauschen das Gold bei mehreren Piglins gleichzeitig. Um Piglin-Brutes machen sie einen Bogen, und wer dort stirbt, versucht es mit Endermen. Welcher Weg schneller ist, lernt das Training selbst („Woher die Perlen“). In einem Vergleich über 20 Spielminuten in drei Welten hatten 10 von 24 Bots mit Endermen und 4 von 12 mit Gold alle Perlen, das liegt innerhalb des Zufalls.

**Essen und Endermen:** Vor dem Portal sammeln die Bots mehr Vorrat, und im Nether kochen sie sich aus roten und braunen Pilzen Suppe, wenn das Essen knapp wird. Endermen sehen sie aus bis zu 60 Blöcken Entfernung an, damit die zu ihnen kommen, statt ihnen nachzulaufen. Beim Üben der Jagd hatten damit 7 von 12 Bots in 20 Spielminuten alle Perlen und 3 starben, vorher 5 von 12 bei 5 und 9 Toden. Mit dem Schild warten sie den Schlag ab und schlagen danach zweimal zu, bevor der nächste kommt.

**Ganze Läufe:** Mit erfahrenen Bots, leichter Schwierigkeit und Weiterspielen nach dem Tod besiegten in vier Welten 12 von 18 Läufen den Drachen, der schnellste nach 50 Minuten, in der Mitte lagen sie bei knapp 80. In den drei Durchgängen davor war es etwa jeder zweite, ganz am Anfang 2 von 17. Den größten Unterschied machte ein behobener Fehler: Nach 25 Minuten im Nether gingen die Bots mit einem Auge zu wenig los, und am Endportal fehlte ihnen dann genau eins. Außerdem gibt niemand mehr so früh auf, der die Lohenruten schon hat, ein Lauf darf also länger dauern als früher.

**Ausgesuchte Welten:** Bevor eine Trainingsrunde beginnt, vergleicht das Labor etwa eine Sekunde lang viele Weltseeds (für die nächste Generation sucht es schon im Hintergrund weiter) und nimmt die mit den kürzesten Wegen zu Dorf, Festung und Stronghold. Das Gelände und die Bots bleiben dabei ganz normales Minecraft. Im Spiel steht beim Lauf dabei, ob seine Welt ausgesucht oder zufällig ist, und der Reiter „Fortschritt“ zeigt beide auch getrennt, denn Zeiten aus ausgesuchten Welten sind nicht mit zufälligen vergleichbar. Mit „Gute Welten aussuchen“ in den Optionen schaltest du das ab. Eigene Runden laufen immer in einer zufälligen Welt. Im Test mit vier ausgesuchten Welten besiegten 8 von 18 Läufen den Drachen, der schnellste nach 44 Minuten, in der Mitte lagen die Siege bei etwa 75. In einer der vier Welten kam dabei keiner ins Stronghold, weil alle mit dem Boot endlos zwischen Ufer und Stronghold unter dem Meer pendelten. Das ist danach behoben und nur als Übung in dieser Welt geprüft, nicht mit neuen ganzen Läufen.

**Der Drache:** Seine Flügel schieben jeden weg, der von der Seite kommt, auch wenn er sitzt. Die Bots gehen deshalb im Bogen nach vorn und stellen sich vor sein Maul, einen Block hoch, damit der Atem unter ihnen durchzieht. Bei der Landung halten sie Abstand, mit wenig Leben gehen sie erst essen, und Kristalle geben sie nicht mehr auf. Im letzten Durchgang gewannen damit 9 von 11, die ins Ende kamen, vorher 8 von 16.

**Bis zum Endportal:** Liegt die Festung unter dem Meer, graben die Bots von der nächsten Küste aus einen Tunnel dorthin. Misslingt ein Portal, kippen sie notfalls die Lava aus und holen neues Wasser. Ist „Weiterspielen nach dem Tod“ an und jemand stirbt im Nether, der schon alle Ruten und Perlen hat, dann wacht er mit seinen Sachen zu Hause auf und spart sich den Rückweg. Die meisten Läufe, die jetzt noch scheitern, hängen bei den Lohen in der Netherfestung.

### Zuschauen

- **Im Training**: Die Kamera springt auf Wunsch von selbst zum spannendsten Bot, und eine Meldung sagt, wenn jemand etwas geschafft hat.
- **Besten Lauf ansehen** geht auch, während das Training weiterläuft. Unten ist eine Zeitleiste mit einem Kapitel für jeden Schritt: Steinwerkzeug, Eisen, Portal, Nether, Festung, Ruten, Perlen, Stronghold, Ende, Drache. Dazu Pause, 10 Sekunden vor und zurück und ¼× bis 8×.
- **Eigene Runde**: 1 bis 300 Bots in einer neuen Welt, auf Wunsch gleich ab einer bestimmten Etappe. Auch das zählt als Training: Die Übungszeit, die Taktik und alle Läufe stehen danach als Generation im Fortschritt. Bei mehr als 16 Bots zählt die Übungszeit jedes einzelnen entsprechend weniger, sonst wären sie nach einer Minute Profis.
- **Leiste unten**: Dort stehen immer die zurzeit besten Bots, der beste zuerst.
- **Inventar**: Shift + Rechtsklick auf einen Bot oder auf seine Karte zeigt, was er dabei hat. Mit freier Kamera reicht ein Rechtsklick.

### Passiv trainieren und mehrere Welten

**Passiv trainieren** auf der Übersicht schaltet das Bild der Welt ab und lässt das Training mit Vollgas laufen, eine Generation nach der anderen. Minecraft muss dafür offen bleiben. Wie schnell es wirklich läuft, hängt vom Rechner ab und steht im Fortschritt. Unter **Optionen** lassen sich bis zu vier verschiedene Welten nebeneinander einstellen, zusammen höchstens 16 Bots.

### Fortschritt

Der Reiter **Fortschritt** zeigt für jeden der zehn Schritte, in wie vielen Läufen er geschafft wurde, im Schnitt und am schnellsten, dazu die Kurve und alle Generationen. Ein Klick auf eine Bestzeit spielt die Aufnahme ab.

### Optionen

Voreingestellt ist die Schwierigkeit „Leicht“, wie bei echten Speedrun-Rekorden. Es bleibt Tag, weil die Bots nachts öfter sterben. Beides lässt sich umstellen. „Mit Vorwissen starten“ ist aus, die Bots fangen bei null an. Eingeschaltet nehmen sie Erkenntnisse über die Taktik aus früheren Testläufen mit.

**Vom Anfänger zum Profi**: Am Anfang können die Bots fast nichts. Sie starren herum, laufen gegen Wände, drehen sich im Kreis und sterben oft. Für jede der fünf Etappen steigen sie einzeln auf: nach 20 Spielminuten Übung auf „Okay“, nach 60 auf „Gut“, nach 140 auf „Profi“. Moonwalk-Bridging können erst Profis, vorher bauen sie normal. Alle Bots üben gemeinsam, und eine geschaffte Etappe zählt 4 Minuten extra. Das Herumirren und die unsicheren Hände sind also fest an die Übungszeit gekoppelt. Welche Taktik am schnellsten ist, lernen sie danach aus den gemessenen Zeiten, und nur Etappen auf „Profi“ zählen dafür. Das gilt auch für Spielstände aus älteren Fassungen, die Statistik bleibt dabei erhalten. Direkt mit Profis starten kann man nicht.

**Nach dem Tod weiterspielen** (Voreinstellung an): Wer stirbt, behält seine Sachen und macht nach 20 Sekunden am letzten sicheren Ort weiter. Beim Vergleich zählt jeder Tod wie 3 Minuten mehr. Wer am Ende der Zeit schon im Nether war, darf bis zu 70 Minuten länger spielen. In einem Testlauf mit 18 ganzen Versuchen in vier Welten kamen so 4 bis zum toten Drachen, vorher war es 1 von 37. Ein zweiter Testlauf mit 16 Profis in denselben Welten: alle 16 holten die Lohenruten, 9 die Enderperlen, 4 kamen ins Ende und 2 besiegten den Drachen (nach 70 und 74 Minuten).

**Ganzes KI-Labor löschen**: Unter **Speedrun → Optionen** und **PvP → Einstellungen** löscht „KI-Labor löschen“ nach einer Rückfrage das gesamte Training, alle Aufnahmen, Gruppen, Arenen, Einstellungen und die eigenen Welten des Labors, endgültig und ohne Papierkorb. Andere Welten und die Jar selbst bleiben.

Alle Bots einer Generation laufen in Kopien derselben Welt. Das Gelände wird deshalb nur einmal berechnet und dann kopiert, das brachte in einer Messung mit vier Bots rund ein Viertel mehr Ticks.

Gemessen mit denselben vier Welten, je zwei Bots und 90 Minuten Spielzeit, auf Normal, ohne Vorwissen und ohne Etappentraining. Die Zeit ist der Median der Läufe, die so weit kamen.

| | Alter Stand | Neuer Stand |
|---|---|---|
| Versuche | 8 | 21 |
| Eisen | 8 mal, 7:28 | 18 mal, 6:18 |
| Im Nether | 7 mal, 18:08 | 15 mal, 15:26 |
| Netherfestung | 6 mal, 29:23 | 14 mal, 19:11 |
| Lohenruten | 3 mal, 36:32 | 12 mal, 28:48 |
| Enderperlen | 1 mal, 49:11 | 2 mal, 41:49 |
| Im Ende | 1 mal, 58:22 | 0 mal |
| Tode pro Versuch | 4,5 | 1,2 |

Der neue Stand macht mehr Versuche, weil ein Bot nach einem aussichtslosen Lauf sofort neu anfängt. Einen ganzen Lauf vom ersten Baum bis zum toten Drachen hat in diesem Vergleich keiner geschafft, auch der alte Stand nicht.

Danach kamen noch besseres Essen, bessere Kämpfe gegen Endermen, Blöcke im Fallen und Boote dazu. Mit dieser Fassung, leichter Schwierigkeit und Vorwissen hat ein Bot den ersten ganzen Lauf geschafft: Drache besiegt nach 55:42, ohne einen Tod. Das ist der mitgelieferte Beispiel-Lauf. Das ist noch selten: Ein zweiter Bot hat es später in 1:01:14 geschafft, die meisten anderen sterben vorher oder brauchen zu lange. Seit die Bots den Schild gegen Lohen benutzen, holten sie in denselben vier Welten 25 statt 14 Mal alle Lohenruten und 8 statt 3 Mal alle Enderperlen, Etappentraining mitgezählt. Beim Üben einzelner Etappen, also mit Start kurz vor dem Ziel, fällt der Drache regelmäßig, die beste Zeit dafür war 1:45.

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
| `play` | der Speedrun: Läufer, Welten, Generationen, Aufnahmen |
| `macro` | altes vereinfachtes Survival, im Menü nicht mehr erreichbar |
| `lab` | Gruppen, Generationen, Prüfungen, Speichern |
| `mc` | Bots, Arenen und Duelle im echten Spiel |
| `client` | Menüs und Kamera |

`./gradlew test` prüft unter anderem, dass die Bots messbar lernen, dass am Anfang niemand etwas weiß, dass die besten Versuche gespeichert und nachgeahmt werden und dass nach einem Neustart alles noch da ist.

Befehle zum Testen, nur mit Operator-Rechten: `/kilabor status`, `/kilabor stop`, `/kilabor arena <modus|lager> <anzahl> <zeitraffer>`, `/kilabor wild <anzahl>`.
