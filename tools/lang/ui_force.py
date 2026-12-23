L={}
def a(k,en,de): L['lockout.'+k]=(en,de)
def m(p,rows):
    for r in rows.strip().split('\n'):
        k,en,de=[x.strip() for x in r.split('|')]; a(p+k,en,de)
def s(rows):
    for r in rows.strip().split('\n'):
        k,en,de,den,dde=[x.strip() for x in r.split('|')]; a('setting.'+k,en,de); a('setting.'+k+'.desc',den,dde)
m('mode.','''
force|Force|Force
force.short|One quest, first one scores|Eine Quest, wer zuerst fertig ist, punktet
force.desc|Everybody gets the same random quest at the same moment. The first one to finish it scores a point and the next quest follows at once. Most points at the end win.|Alle bekommen gleichzeitig dieselbe zufällige Quest. Wer sie zuerst schafft, holt einen Punkt, und sofort folgt die nächste. Die meisten Punkte am Ende gewinnen.
''')
a('group.force','Force','Force')
s('''
force_time|Round length|Rundenlänge|After this time the most points win.|Nach dieser Zeit gewinnen die meisten Punkte.
force_pace|Time per quest|Zeit je Quest|How long a quest stays before a new one replaces it. Harder quests always get more time.|Wie lange eine Quest bleibt, bevor eine neue sie ablöst. Schwere Quests bekommen immer mehr Zeit.
force_curve|Difficulty|Schwierigkeit|How fast the quests get harder during the round.|Wie schnell die Quests im Lauf der Runde schwerer werden.
force_skip|Skip by vote|Abstimmen|More than half of the players can vote a quest away. Nobody gets a point for it.|Mehr als die Hälfte der Spieler kann eine Quest wegstimmen. Dafür gibt es keinen Punkt.
force_decider|Decider|Entscheidung|After a tie one last quest decides between the best teams.|Bei Gleichstand entscheidet eine letzte Quest zwischen den Besten.
force_item|Force Item|Force Item|Get a certain item.|Besorge einen bestimmten Gegenstand.
force_block|Force Block|Force Block|Stand on a certain block.|Stehe auf einem bestimmten Block.
force_mob|Force Mob|Force Mob|Defeat a certain mob or do something with it.|Besiege einen bestimmten Mob oder mach etwas mit ihm.
force_craft|Force Crafting|Force Crafting|Craft a certain item.|Stelle einen bestimmten Gegenstand her.
force_biome|Force Biome|Force Biome|Enter a certain biome. It is always close enough to reach.|Betritt ein bestimmtes Biom. Es liegt immer in erreichbarer Nähe.
force_structure|Force Structure|Force Struktur|Find a certain structure. It is always close enough to reach.|Finde eine bestimmte Struktur. Sie liegt immer in erreichbarer Nähe.
force_height|Force Height|Force Höhe|Reach a certain height.|Erreiche eine bestimmte Höhe.
force_death|Force Death|Force Tod|Die in a certain way.|Stirb auf eine bestimmte Art.
force_advancement|Force Advancement|Force Fortschritt|Make a certain advancement that nobody has yet.|Schaffe einen bestimmten Fortschritt, den noch keiner hat.
force_challenge|Force Challenge|Force Challenge|Eating, falling, riding and everything else.|Essen, Fallen, Reiten und alles andere.
''')
m('option.','''
force_pace.quick|Short|Kurz
force_pace.normal|Normal|Normal
force_pace.relaxed|Long|Lang
force_curve.gentle|Rises slowly|Steigt langsam
force_curve.normal|Rises|Steigt
force_curve.steep|Rises fast|Steigt schnell
''')
m('wall.','''
force_hint|Everybody plays for the same quest. Your items and your progress stay for the whole round.|Alle spielen um dieselbe Quest. Items und Fortschritt behältst du die ganze Runde.
force_hint2|Alone you play for as many points as possible.|Allein spielst du um möglichst viele Punkte.
force_step.1|1. Everybody gets the same quest.|1. Alle bekommen dieselbe Quest.
force_step.2|2. The first one to finish it scores.|2. Wer sie zuerst schafft, punktet.
force_step.3|3. The next one follows at once, and it gets harder.|3. Sofort kommt die nächste, und es wird schwerer.
''')
a('countdown.force','FORCE!','FORCE!')
m('force.','''
kind.item|FORCE ITEM|FORCE ITEM
kind.block|FORCE BLOCK|FORCE BLOCK
kind.mob|FORCE MOB|FORCE MOB
kind.craft|FORCE CRAFTING|FORCE CRAFTING
kind.biome|FORCE BIOME|FORCE BIOME
kind.structure|FORCE STRUCTURE|FORCE STRUKTUR
kind.height|FORCE HEIGHT|FORCE HÖHE
kind.death|FORCE DEATH|FORCE TOD
kind.advancement|FORCE ADVANCEMENT|FORCE FORTSCHRITT
kind.challenge|FORCE CHALLENGE|FORCE CHALLENGE
number|Quest %s|Quest %s
round_left|Round: %s|Runde: %s
decider|DECIDER|ENTSCHEIDUNG
decider.below|The next quest decides the round|Die nächste Quest entscheidet die Runde
watching|The best teams play for the win|Die Besten spielen um den Sieg
target|About %s blocks away from where you were|Etwa %s Blöcke von deinem Startpunkt entfernt
nearby|A fitting place is about %s blocks away|Ein passender Ort liegt etwa %s Blöcke entfernt
distance_now|You are at Y %s|Du bist auf Y %s
skip|%1$s: skip (%2$s/%3$s)|%1$s: Überspringen (%2$s/%3$s)
skip_voted|Your vote counts (%1$s/%2$s)|Deine Stimme zählt (%1$s/%2$s)
skip_button|Skip this quest (%1$s/%2$s)|Quest überspringen (%1$s/%2$s)
skip_back|Take the vote back (%1$s/%2$s)|Stimme zurücknehmen (%1$s/%2$s)
you_score|Point for you!|Punkt für dich!
team_scores|Point for your team!|Punkt für dein Team!
scores|%s scores!|%s punktet!
in_time|in %s|in %s
streak|%s in a row|%s in Folge
expired|Time is up, nobody scores|Zeit um, niemand punktet
skipped|Skipped|Übersprungen
history|All quests|Alle Quests
history_empty|No quest is over yet.|Noch ist keine Quest vorbei.
nobody|nobody|niemand
current|Current quest|Aktuelle Quest
waiting|The next quest is coming|Die nächste Quest kommt
difficulty|Difficulty %s of 5|Schwierigkeit %s von 5
your_points|Points by kind|Punkte nach Art
last_minutes|Five minutes left|Noch fünf Minuten
last_minute|One minute left!|Noch eine Minute!
alone_won|The round is over|Die Runde ist vorbei
alone_lost|The round is over without a point|Die Runde ist ohne Punkt vorbei
log.done|%1$s, %3$s: %2$s|%1$s, %3$s: %2$s
log.expired|Nobody, %2$s: %1$s|Niemand, %2$s: %1$s
log.skipped|Skipped, %2$s: %1$s|Übersprungen, %2$s: %1$s
log.decider|Tie! One last quest decides|Gleichstand! Eine letzte Quest entscheidet
''')
a('error.no_skipping','This quest cannot be skipped.','Diese Quest kann nicht übersprungen werden.')
m('stat.','''
points|Points|Punkte
fastest|Fastest quest in seconds|Schnellste Quest in Sekunden
streak|Most points in a row|Meiste Punkte in Folge
kinds|Different kinds of quests|Verschiedene Questarten
''')
m('award.','''
quickest|Lightning Fast|Blitzschnell
quickest.desc|Fastest quest: %s seconds|Schnellste Quest: %s Sekunden
on_fire|Unstoppable|Nicht aufzuhalten
on_fire.desc|Points in a row: %s|Punkte in Folge: %s
allrounder|Allrounder|Allrounder
allrounder.desc|Points in %s different kinds|Punkte in %s verschiedenen Arten
undertaker|Died for It|Dafür gestorben
undertaker.desc|Points by dying: %s|Punkte durch Sterben: %s
globetrotter|Globetrotter|Weltenbummler
globetrotter.desc|Biomes reached first: %s|Als Erster erreichte Biome: %s
''')
a('result.points','Points','Punkte')
for k,en,de in [('stand_on','Stand on: %s','Stehe auf: %s'),('biome','Enter: %s','Betritt: %s'),('advancement','Make the advancement: %s','Schaffe den Fortschritt: %s'),
        ('height_min','Climb to Y %s','Klettere auf Y %s'),('height_max','Get down to Y %s','Geh runter bis Y %s'),('height_exact','Stand exactly at Y %s','Stehe genau auf Y %s')]: L['objective.lockout.'+k]=(en,de)
