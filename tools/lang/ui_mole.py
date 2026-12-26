L={}
def m(p,rows):
    for r in rows.strip().split('\n'):
        k,en,de=[x.strip() for x in r.split('|')]; L[p+k]=(en,de)
def s(p,rows):
    """Name and description in one line."""
    for r in rows.strip().split('\n'):
        k,en,de,den,dde=[x.strip() for x in r.split('|')]; L[p+k]=(en,de); L[p+k+'.desc']=(den,dde)

m('lockout.','''
mode.mole|Mole|Maulwurf
mode.mole.short|One of you digs for the other side|Einer gräbt für die andere Seite
mode.mole.desc|Night shift in a mining town. Dig, bake and repair together, while at least one of you is a mole, kills in secret and sabotages the machines. Find them before the shift is over.|Nachtschicht in einer Bergbaustadt. Ihr grabt, backt und repariert zusammen, aber mindestens einer von euch ist ein Maulwurf, tötet heimlich und sabotiert die Maschinen. Findet ihn, bevor die Schicht vorbei ist.
countdown.mole|SHIFT STARTS!|SCHICHTBEGINN!
mole.building|The town is being built|Die Stadt wird aufgebaut
stat.mo_quests|Quests|Quests
stat.mo_kills|Victims|Opfer
stat.mo_right|Right votes|Richtig gestimmt
stat.mo_souls|Soul lights|Seelenlichter
stat.mo_mole|Mole|Maulwurf
stat.mo_won|Shifts won|Gewonnene Schichten
stat.mo_reports|Bodies found|Leichen gemeldet
''')
s('lockout.group.','''
mole_roles|Roles|Rollen|Who is a mole, and what moles can do.|Wer Maulwurf ist und was Maulwürfe können.
mole_quests|Work|Arbeit|How much there is to do, and who sees the progress.|Wie viel zu tun ist und wer den Fortschritt sieht.
mole_meetings|Meetings|Besprechungen|Talking, voting, ringing the bell.|Reden, abstimmen, Glocke läuten.
mole_sabotage|Sabotage|Sabotage|What can be broken, and how often.|Was kaputtgehen kann und wie oft.
''')
s('lockout.award.','''
mole_worker|Miner of the Night|Kumpel der Nacht|%s quests finished|%s Quests geschafft
mole_killer|Terror of the Pit|Schrecken der Grube|%s victims|%s Opfer
mole_nose|Good Nose|Gute Nase|Voted against a mole %s times|Hat %s Mal gegen einen Maulwurf gestimmt
mole_soul|Restless Soul|Rastlose Seele|Collected %s soul lights|Hat %s Seelenlichter gesammelt
''')
s('lockout.setting.','''
mo_preset|Presets|Voreinstellungen|Many settings with one click.|Viele Einstellungen mit einem Klick.
mo_moles|Moles|Maulwürfe|Automatic: one up to six people, two up to nine, then three.|Automatisch: einer bis sechs Leute, zwei bis neun, danach drei.
mo_bots|Apprentices|Lehrlinge|Computer miners who work, watch and vote. Automatic fills up to six, so that four friends have enough suspects.|Computer-Kumpel, die arbeiten, aufpassen und abstimmen. Automatisch füllt auf sechs auf, damit es auch zu viert genug Verdächtige gibt.
mo_guard|Guard|Wächter|One of the crew has a single shot. If it hits somebody innocent, the guard dies.|Einer der Kumpel hat genau einen Schuss. Trifft er einen Unschuldigen, stirbt er selbst.
mo_medic|Medic|Sanitäter|One of the crew can protect somebody once from a murder.|Einer der Kumpel kann einmal jemanden vor einem Mord schützen.
mo_kill|Pause between kills|Pause zwischen Morden|Seconds until a mole can strike again.|Sekunden, bis ein Maulwurf wieder zuschlagen kann.
mo_reach|Reach of moles|Reichweite der Maulwürfe|How close they have to come.|Wie nah sie herankommen müssen.
mo_burrow|Burrows|Gänge|Moles travel underground from hole to hole.|Maulwürfe reisen unter der Erde von Loch zu Loch.
mo_special|Special abilities|Spezialfähigkeiten|Disguise, bury bodies, smoke, shadow.|Verkleiden, Leichen vergraben, Rauch, Schatten.
mo_finale|Last lift|Letzter Aufzug|When voting is pointless, the last ones can still escape by lift.|Wenn Abstimmen nichts mehr bringt, können die Letzten noch mit dem Aufzug fliehen.
mo_quests|Quests per person|Quests pro Person|How many pieces of work everybody gets.|Wie viel Arbeit jeder bekommt.
mo_effort|Effort|Aufwand|How much ore, bread and wool it takes.|Wie viel Erz, Brot und Wolle es sein müssen.
mo_bar|Progress of everybody|Fortschritt aller|When the mine cart at the top moves.|Wann sich die Lore oben bewegt.
mo_ghosts|Ghosts help|Geister helfen|The dead collect soul lights and finish their work that way.|Tote sammeln Seelenlichter und beenden so ihre Arbeit.
mo_time|End of the shift|Schichtende|Minutes until the moles win by themselves.|Minuten, bis die Maulwürfe von selbst gewinnen.
mo_talk|Talking|Redezeit|Seconds before the vote opens.|Sekunden, bevor abgestimmt wird.
mo_vote|Voting|Abstimmzeit|Seconds to choose. It ends early when everybody has voted.|Sekunden zum Wählen. Endet früher, wenn alle abgestimmt haben.
mo_secret|Secret ballot|Geheime Wahl|Nobody sees who voted for whom.|Keiner sieht, wer wen gewählt hat.
mo_reveal|Tell the role|Rolle verraten|After a verdict everybody learns whether it was a mole.|Nach dem Urteil erfahren alle, ob es ein Maulwurf war.
mo_bell|Bell per person|Glocke pro Person|How often everybody may call a meeting without a body.|Wie oft jeder ohne Leiche eine Besprechung einberufen darf.
mo_bell_wait|Pause of the bell|Pause der Glocke|Seconds after a meeting before it can ring again.|Sekunden nach einer Besprechung, bis sie wieder läuten kann.
mo_sab_wait|Pause between sabotages|Pause zwischen Sabotagen|Seconds until the next thing can break.|Sekunden, bis das Nächste kaputtgehen kann.
mo_s_lights|Lights out|Licht aus|The crew sees only a few blocks until five switches are on.|Die Kumpel sehen nur ein paar Blöcke weit, bis fünf Schalter umgelegt sind.
mo_s_boiler|Boiler|Kessel|Explodes after a minute unless two valves are opened.|Fliegt nach einer Minute in die Luft, wenn nicht zwei Ventile geöffnet werden.
mo_s_gas|Pit gas|Grubengas|Fills the mine. Two fans have to be switched on within a minute.|Füllt die Mine. Zwei Lüfter müssen in einer Minute an sein.
mo_s_radio|Radio|Funk|Hides the quests until somebody finds the right note.|Versteckt die Quests, bis jemand den richtigen Ton findet.
mo_s_doors|Gates|Gitter|Locks single buildings for a few seconds.|Sperrt einzelne Gebäude für ein paar Sekunden zu.
mo_s_rocks|Cave in|Einsturz|A tunnel comes down and has to be dug free.|Ein Stollen stürzt ein und muss freigegraben werden.
mo_s_masks|Masquerade|Maskerade|For half a minute everybody looks the same and nobody has a name.|Eine halbe Minute lang sehen alle gleich aus und keiner hat einen Namen.
''')
s('lockout.option.mo_preset.','''
standard|Standard|Standard|Balanced for four to eight people.|Ausgewogen für vier bis acht Leute.
beginner|First shift|Erste Schicht|Little work, more time to talk, tame moles.|Wenig Arbeit, mehr Redezeit, zahme Maulwürfe.
detective|Detectives|Detektive|Guard and medic, hidden roles, long talks.|Wächter und Sanitäter, geheime Rollen, lange Gespräche.
chaos|Chaos|Chaos|Everything breaks, everybody is armed.|Alles geht kaputt, alle sind bewaffnet.
quick|Quick|Kurz|Done in about five minutes.|In etwa fünf Minuten vorbei.
custom|Custom|Eigene|Your own mix.|Deine eigene Mischung.
''')
m('lockout.option.','''
mo_moles.auto|Automatic|Automatisch
mo_bots.auto|Automatic|Automatisch
mo_reach.short|Short|Kurz
mo_reach.normal|Normal|Normal
mo_reach.long|Long|Weit
mo_effort.light|Light|Leicht
mo_effort.normal|Normal|Normal
mo_effort.heavy|Heavy|Schwer
mo_bar.always|Always|Immer
mo_bar.meetings|In meetings|In Besprechungen
mo_bar.hidden|Hidden|Versteckt
mo_time.off|Never|Nie
''')
m('lockout.mole.log.','''
quest|%s finished: %s|%s hat erledigt: %s
bell|%s rang the bell%s|%s hat die Glocke geläutet%s
report|%s found the body of %s|%s hat die Leiche von %s gefunden
''')
m('lockout.mole.sky.','''
start|Start the shift|Schicht starten
start.desc|The airship stays above the town, everybody goes down.|Das Luftschiff bleibt über der Stadt, alle fahren hinunter.
start.host|The host starts.|Der Host startet.
waiting|Waiting for the host|Warten auf den Host
cancel|Stop (%s)|Abbrechen (%s)
crew|%s players, %s apprentices|%s Spieler, %s Lehrlinge
crew.hint|Whoever joins lands here|Wer dazukommt, landet hier
mole|%s mole among you|%s Maulwurf unter euch
moles|%s moles among you|%s Maulwürfe unter euch
moles.hint|Can be changed on the wall|An der Wand einstellbar
down|You are going down|Gleich geht es runter
hint.host|Set the roles on the wall, then press start|Stell an der Wand die Rollen ein, dann drück auf Start
hint|Look around, the host is getting everything ready|Schau dich um, der Host stellt alles ein
''')
m('lockout.mole.','''
tablet|Foreman's slate|Grubentafel
title|NIGHT SHIFT|NACHTSCHICHT
title.below|Not everybody here is digging for you|Nicht jeder hier gräbt für euch
watching|You are watching this shift|Du schaust bei dieser Schicht zu
role.you|You are|Du bist
role.crew|MINER|KUMPEL
role.crew.desc|Do your quests in the town and in the mine. Watch who is behind you.|Erledige deine Quests in Stadt und Mine. Und pass auf, wer hinter dir steht.
role.mole|MOLE|MAULWURF
role.mole.desc|Kill without being seen, break the machines, and look innocent at the table.|Töte, ohne gesehen zu werden, mach Maschinen kaputt und schau am Tisch unschuldig.
role.guard|GUARD|WÄCHTER
role.guard.desc|You have one shot. If it hits somebody innocent, you die instead.|Du hast genau einen Schuss. Triffst du einen Unschuldigen, stirbst du selbst.
role.medic|MEDIC|SANITÄTER
role.medic.desc|You can protect one person from the next murder.|Du kannst eine Person vor dem nächsten Mord schützen.
role.one|There is %s mole among you|Unter euch ist %s Maulwurf
role.many|There are %s moles among you|Unter euch sind %s Maulwürfe
role.mates|Digging with you|Mit dir gräbt
job.guard|Guard|Wächter
job.medic|Medic|Sanitäter
dead|YOU ARE DEAD|DU BIST TOT
dead.crew|Fly around and collect soul lights, that still counts as work|Flieg herum und sammle Seelenlichter, das zählt weiter als Arbeit
dead.mole|Your digging is over, but you may watch|Für dich ist ausgegraben, aber zuschauen darfst du
no_signal|No signal, the quests are gone|Kein Empfang, die Quests sind weg
shielded|SOMEBODY PROTECTED YOU|JEMAND HAT DICH BESCHÜTZT
quest_done|QUEST DONE|QUEST GESCHAFFT
dawn|The shift ends in|Schichtende in
wait|Done in %s|Fertig in %s
list.crew|Your work|Deine Arbeit
list.mole|Pretend to do this|Tu so, als ob
list.ghost|Your work as a ghost|Deine Arbeit als Geist
list.done|%s of %s done|%s von %s erledigt
ghost.souls|Fly through the blue lights|Flieg durch die blauen Lichter
ghost.done|Your work is done, now you may watch|Deine Arbeit ist getan, jetzt darfst du zuschauen
ghost.mole|You are watching|Du schaust zu
ghost.found|Soul light!|Seelenlicht!
no_bells|You have already rung your bell|Du hast deine Glocke schon geläutet
bell_wait|The bell is still swinging, try again soon|Die Glocke schwingt noch, versuch es gleich nochmal
bell_critical|Not now, the emergency comes first!|Jetzt nicht, erst der Notfall!
bell_finale|Nobody listens to the bell any more|Auf die Glocke hört keiner mehr
no_body|There is no body here|Hier liegt keine Leiche
no_chat|Talking is for the meeting|Geredet wird in der Besprechung
dead_chat|[Ghost] %s: %s|[Geist] %s: %s
say.saw|I saw it! It was %s!|Ich hab's gesehen! Das war %s!
say.was.0|I was working here: %s.|Ich hab gearbeitet, und zwar hier: %s.
say.was.1|%s. I saw nothing.|%s. Gesehen hab ich nichts.
say.was.2|I was here the whole time: %s. Really!|Ich war die ganze Zeit hier: %s. Ehrlich!
map.here|You are here|Du bist hier
map.work|Work of all|Arbeit aller
level.town|Town|Stadt
level.mine|Mine|Mine
tab.map|Map|Karte
tab.tasks|Quests|Quests
tab.mole|Mole|Maulwurf
tab.vote|Vote|Wahl
tasks.title|Your quests|Deine Quests
tasks.mole|Your cover story|Deine Tarnung
sabotage|Break something|Kaputtmachen
special|Special|Spezial
style|Finisher|Finisher
finale.wait|LAST LIFT arrives in|LETZTER AUFZUG kommt in
finale.go|Into the cage under the tower!|Rein in den Förderkorb am Turm!
finale.mole|Don't let anyone into the cage!|Lass keinen in den Förderkorb!
meeting.talk|Talk about it|Redet darüber
meeting.vote|Vote now|Jetzt abstimmen
count|THE VOTES|DIE STIMMEN
count.skip|Nobody|Keiner
alarm.body|BODY FOUND|LEICHE GEFUNDEN
alarm.bell|MEETING|BESPRECHUNG
alarm.found|%s found %s|%s hat %s gefunden
alarm.rang|%s rang the bell|%s hat die Glocke geläutet
verdict.none|Nobody has to go|Keiner muss gehen
verdict.tie|A tie, nobody has to go|Gleichstand, keiner muss gehen
verdict.back|Back to work!|Zurück an die Arbeit!
verdict.out|%s has to go|%s muss gehen
verdict.mole|was a mole!|war ein Maulwurf!
verdict.crew|was not a mole|war kein Maulwurf
verdict.secret|What was it? Nobody knows|Was war das für einer? Keiner weiß es
verdict.last|No mole is left|Kein Maulwurf mehr übrig
verdict.one|%s mole is still here|%s Maulwurf ist noch da
verdict.more|%s moles are still here|%s Maulwürfe sind noch da
end.crew|THE CREW WINS|DIE KUMPEL GEWINNEN
end.mole|THE MOLES WIN|DIE MAULWÜRFE GEWINNEN
end.quests|All the work is done, the mine is saved|Die ganze Arbeit ist getan, die Mine ist gerettet
end.found|Every mole has been found|Alle Maulwürfe sind enttarnt
end.escaped|Out with the last lift|Mit dem letzten Aufzug entkommen
end.killed|Nobody is left to stop them|Keiner ist mehr da, der sie aufhält
end.boiler|The boiler has exploded|Der Kessel ist explodiert
end.gas|Nobody breathes in the mine any more|In der Mine atmet keiner mehr
end.late|The last lift went up empty|Der letzte Aufzug fuhr leer nach oben
end.time|The shift is over and nobody noticed anything|Die Schicht ist um, und keiner hat was gemerkt
end.won|You have won|Du hast gewonnen
end.lost|You have lost|Du hast verloren
end.was|The mole was|Der Maulwurf war
end.were|The moles were|Die Maulwürfe waren
''')
m('lockout.mole.key.','''
tablet|Slate|Grubentafel
vote|Ballot|Stimmzettel
kill|Kill|Töten
report|Report the body|Leiche melden
bell|Ring the bell|Glocke läuten
in|Into the ground|In die Erde
out|Out of the ground|Aus der Erde
hole|Next hole|Nächstes Loch
talk|Talk|Reden
guard|Shoot|Schießen
medic|Protect|Beschützen
spent|used up|verbraucht
''')
m('lockout.mole.special.','''
disguise|Disguise|Verkleiden
bury|Bury the body|Leiche vergraben
smoke|Smoke|Rauch
shadow|Shadow|Schatten
''')
m('lockout.mole.style.','''
random|Surprise|Zufall
pickaxe|Pickaxe|Spitzhacke
ground|Into the ground|Unter die Erde
dynamite|Dynamite|Dynamit
cart|Runaway cart|Wilde Lore
''')
m('lockout.mole.sab.','''
lights|Lights out|Licht aus
lights.short|Nobody sees far|Keiner sieht weit
lights.desc|The crew sees only a few blocks.|Die Kumpel sehen nur ein paar Blöcke weit.
lights.help|Lights out! Five switches in the engine house|Licht aus! Fünf Schalter im Maschinenhaus
boiler|Boiler|Kessel
boiler.short|Explodes in a minute|Explodiert in 1 Minute
boiler.desc|If nobody helps, you win.|Wenn keiner hilft, gewinnt ihr.
boiler.help|Too much pressure! Open both valves at the same time|Überdruck! Beide Ventile gleichzeitig öffnen
gas|Pit gas|Grubengas
gas.short|One minute of air|1 Minute Luft
gas.desc|If nobody helps, you win.|Wenn keiner hilft, gewinnt ihr.
gas.help|Pit gas! Switch on both fans|Grubengas! Beide Lüfter einschalten
radio|Radio|Funk
radio.short|Hides the quests|Versteckt die Quests
radio.desc|Nobody sees their quests until the radio is tuned.|Keiner sieht seine Quests, bis der Funk eingestellt ist.
radio.help|No signal! Tune the radio in the library|Kein Empfang! Funkgerät in der Bibliothek einstellen
rocks|Cave in|Einsturz
rocks.short|Blocks a tunnel|Sperrt einen Stollen
rocks.desc|A tunnel comes down.|Ein Stollen stürzt ein.
rocks.help|Cave in! Dig the tunnel free|Einsturz! Grabt den Stollen frei
masks|Masquerade|Maskerade
masks.short|Everybody looks the same|Alle sehen gleich aus
masks.desc|For half a minute nobody has a name or a face of their own.|Eine halbe Minute lang hat keiner einen Namen oder ein eigenes Gesicht.
masks.help|Masquerade! Everybody looks the same|Maskerade! Alle sehen gleich aus
''')
m('lockout.mole.vote.','''
title|Who is the mole?|Wer ist der Maulwurf?
talk|Talk first|Erst reden
wait|You can vote in a moment|Gleich könnt ihr abstimmen
dead|dead|tot
rang|rang the bell|hat geläutet
found|found the body|hat die Leiche gefunden
speaks|is talking|redet gerade
mate|digs with you|gräbt mit dir
given|VOTE CAST|STIMME ABGEGEBEN
ghost|The dead have no vote|Tote haben keine Stimme
for|Vote for %s|%s wählen
pick|Choose somebody|Wähl jemanden aus
skip|Nobody|Keiner
''')
m('lockout.mole.grave.','''
killed|on this shift|in dieser Schicht
lava|into the lava|in die Lava
''')
m('lockout.mole.room.','''
hall|Town hall|Rathaus
engine|Engine house|Maschinenhaus
smithy|Smithy|Schmiede
storage|Storage|Lager
tower|Winding tower|Förderturm
bakery|Bakery|Bäckerei
library|Library|Bibliothek
weaver|Weaver|Weberei
clinic|Doctor|Arzt
chapel|Chapel|Kapelle
barn|Barn|Scheune
farm|Farm|Farm
lake|Lake|See
range|Archery range|Schießstand
cavern|Great cavern|Große Höhle
iron|Iron mine|Eisenmine
station|Mine station|Grubenbahnhof
grotto|Crystal grotto|Kristallgrotte
pumps|Pump room|Pumpenraum
tunnels|Tunnels|Stollen
plaza|Market square|Marktplatz
streets|Streets|Gassen
''')
m('lockout.mole.quest.','''
iron|Iron for the smithy|Eisen für die Schmiede
iron.0|Mine iron %s (%s)|Eisen abbauen %s (%s)
iron.1|Into the furnace with it%s (%s)|Ab in den Ofen%s (%s)
iron.2|It is melting%s (%s)|Es schmilzt%s (%s)
iron.3|Take out the iron%s (%s)|Eisen herausholen%s (%s)
coal|Feed the boiler|Den Kessel füttern
coal.0|Mine coal %s (%s)|Kohle abbauen %s (%s)
coal.1|Coal into the boiler%s (%s)|Kohle in den Kessel%s (%s)
bread|Bread for the baker|Brot für den Bäcker
bread.0|Harvest wheat %s (%s)|Weizen ernten %s (%s)
bread.1|Bake bread at a workbench %s (%s)|Brot an der Werkbank machen %s (%s)
bread.2|Bring it to the baker%s (%s)|Zum Bäcker bringen%s (%s)
wool|Wool for the weaver|Wolle für die Weberei
wool.0|Shear sheep %s (%s)|Schafe scheren %s (%s)
wool.1|Wool to the loom%s (%s)|Wolle zum Webstuhl%s (%s)
milk|Milk for the doctor|Milch für den Arzt
milk.0|Milk a cow%s (%s)|Eine Kuh melken%s (%s)
milk.1|Bring it to the doctor%s (%s)|Zum Arzt bringen%s (%s)
pipes|Patch the pipes|Rohre flicken
pipes.0|Mend the leaks %s (%s)|Lecks abdichten %s (%s)
fuse|Lay the wire|Leitung legen
fuse.0|Close the gaps with redstone %s (%s)|Lücken mit Redstone schließen %s (%s)
crate|Move a crate|Kiste schleppen
crate.0|Pick up a crate%s (%s)|Kiste holen%s (%s)
crate.1|Carry it there%s (%s)|Hintragen%s (%s)
fish|Dinner from the lake|Abendessen aus dem See
fish.0|Catch fish %s (%s)|Fische fangen %s (%s)
fish.1|Smoke the fish%s (%s)|Fisch räuchern%s (%s)
valves|Drain the pumps|Pumpen entwässern
valves.0|Turn the valves %s (%s)|Ventile drehen %s (%s)
candles|Light in the chapel|Licht in der Kapelle
candles.0|Light the candles %s (%s)|Kerzen anzünden %s (%s)
vermin|Vermin in the storage|Ungeziefer im Lager
vermin.0|Kill silverfish %s (%s)|Silberfische erledigen %s (%s)
targets|Target practice|Zielübung
targets.0|Hit the targets with the bow %s (%s)|Zielscheiben mit dem Bogen treffen %s (%s)
post|Post for everybody|Post für alle
post.0|Fetch the letters%s (%s)|Briefe holen%s (%s)
post.1|Into the letter boxes %s (%s)|In die Briefkästen %s (%s)
sample|Sample for the doctor|Probe für den Arzt
sample.0|Start the sample%s (%s)|Probe ansetzen%s (%s)
sample.1|It is bubbling%s (%s)|Es blubbert%s (%s)
sample.2|Take the sample%s (%s)|Probe abholen%s (%s)
dig|Old bones|Alte Knochen
dig.0|Brush the suspicious gravel %s (%s)|Verdächtigen Kies abpinseln %s (%s)
rails|Mend the railway|Grubenbahn reparieren
rails.0|Lay the missing rails %s (%s)|Fehlende Schienen legen %s (%s)
rails.1|Send the cart off%s (%s)|Lore losschicken%s (%s)
''')
for k in list(L):
    # The first gap is a count, and empty when there is nothing to count.
    if '.quest.' in k and k[-1].isdigit(): L[k]=tuple(t.replace('  ',' ') for t in L[k])
