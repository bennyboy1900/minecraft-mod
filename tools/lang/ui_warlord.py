L={}
def a(k,en,de): L['lockout.'+k]=(en,de)
def m(p,rows):
    for r in rows.strip().split('\n'):
        k,en,de=[x.strip() for x in r.split('|')]; a(p+k,en,de)
def s(p,rows):
    for r in rows.strip().split('\n'):
        k,en,de,den,dde=[x.strip() for x in r.split('|')]; a(p+k,en,de); a(p+k+'.desc',den,dde)
m('','''
mode.warlord|Warlord|Feldherr
mode.warlord.short|Your bots against theirs|Deine Bots gegen ihre
mode.warlord.desc|Everybody commands an army of bots. Hand out jobs, buy gear with coins and send your squads. No bed, no respawn. No bots, no win.|Jeder führt eine Bot-Armee. Verteil Jobs, kauf Ausrüstung mit Coins und schick deine Trupps los. Ohne Bett kein Respawn, ohne Bots kein Sieg.
countdown.warlord|TO WORK!|AN DIE ARBEIT!
group.warlord|Warlord|Feldherr
group.warlord.desc|Armies, coins and the map.|Armeen, Coins und die Map.
option.wl_versus.friends|Each other|Gegeneinander
option.wl_versus.computer|All vs. computer|Alle gegen Computer
option.wl_ai.easy|Easy|Leicht
option.wl_ai.normal|Normal|Normal
option.wl_ai.hard|Hard|Schwer
option.wl_coins.few|Few|Wenig
option.wl_coins.normal|Normal|Normal
option.wl_coins.many|Many|Viel
''')
s('setting.','''
wl_versus|Who against whom|Wer gegen wen|Each other: the lobby teams are split into red and blue. If you are alone, the computer takes over the other army.|Gegeneinander: Die Teams aus der Lobby werden auf Rot und Blau verteilt. Bist du allein, übernimmt der Computer die andere Armee.
wl_ai|Computer|Computer|How well the computer commands.|Wie gut der Computer seine Armee führt.
wl_size|Bots per army|Bots pro Armee|More can be bought during the round.|In der Runde kann man noch welche dazukaufen.
wl_level|Level of the bots|Stufe der Bots|The same for both armies.|Für beide Armeen gleich.
wl_prep|Preparation|Vorbereitung|So long nobody can attack. Time for jobs and shopping.|So lange kann keiner angreifen. Zeit für Jobs und Einkauf.
wl_coins|Coins|Coins|How fast they come in.|Wie schnell sie reinkommen.
wl_beds|Beds break after|Betten platzen nach|Then nobody respawns any more and it gets serious.|Dann respawnt keiner mehr und es wird ernst.
wl_map|Map|Map|The same on both sides, more or less.|Auf beiden Seiten ungefähr gleich.
wl_look|Landscape|Landschaft|What the place looks like.|Wie es da aussieht.
wl_distance|Distance|Abstand|How far apart the camps are.|Wie weit die Lager auseinander liegen.
''')
w='warlord.'
m(w,'''
desk|Command|Kommando
bots|bots|Bots
computer|Computer|Computer
everybody|Everybody|Alle
squad|Squad %s|Trupp %s
workers|Workers|Arbeiter
workers.desc|Keep working during the fight. What the smith does not need is sold for coins.|Arbeiten auch im Kampf weiter. Was der Schmied nicht braucht, wird zu Coins.
tab.jobs|Jobs|Jobs
tab.squads|Squads|Trupps
tab.shop|Shop|Shop
tab.map|Map|Karte
hint|Drag heads into another squad. Right click a head: look closer.|Zieh Köpfe in einen anderen Trupp. Rechtsklick auf einen Kopf: genauer ansehen.
hint.jobs|Drag heads onto a job. A green dot means: he is good at it.|Zieh Köpfe auf einen Job. Grüner Punkt heißt: Das kann er gut.
ready|Ready to fight|Bereit zum Kampf
ready.wait|Waiting for the others|Warten auf die anderen
todo.ready|All set? Press Ready in there|Fertig? Da drin auf Bereit drücken
count|%s bots|%s Bots
fights|IN A FIGHT|IM KAMPF
empty|Nobody in it|Keiner drin
squad_back|Back in %s s|Zurück in %s s
now|Now: %s|Gerade: %s
into|Joins|Kommt in
all|Counts for your whole army and stays all round.|Gilt für deine ganze Armee und bleibt die ganze Runde.
prize.drop|Treasure|Schatz
prize.drop.below|Stand next to it with more bots than they have. 80 coins.|Steht mit mehr Bots daneben als die anderen. 80 Coins.
prize.drop.soon|Treasure lands in %s s|Schatz landet in %s s
prize.drop.now|Treasure: get over there!|Schatz: nichts wie hin!
prize.rich|Gold rush|Goldrausch
prize.rich.below|One flag pays five times as much now.|Eine Flagge zahlt jetzt das Fünffache.
prize.rich.line|Gold rush: flag %s, %s s|Goldrausch: Flagge %s, noch %s s
prize.blood|Payday|Zahltag
prize.blood.below|Every kill pays double.|Jeder Kill zahlt doppelt.
prize.blood.line|Kills pay double, %s s|Kills zahlen doppelt, noch %s s
crumbles|Falls apart: %s|Bröckelt: noch %s
crumble.ours|YOUR BED FALLS APART|DEIN BETT BRÖCKELT
crumble.ours.below|They hold all three flags. Take one back!|Sie haben alle drei Flaggen. Hol dir eine zurück!
crumble.theirs|THEIR BED FALLS APART|IHR BETT BRÖCKELT
crumble.theirs.below|As long as you hold all three flags.|Solange du alle drei Flaggen hältst.
news.crumble|%s holds all flags, the bed of %s falls apart|%s hält alle Flaggen, das Bett von %s bröckelt
news.crumbled|The bed of %s has fallen apart|Das Bett von %s ist zerbröselt
news.drop|A treasure is about to land|Gleich landet ein Schatz
news.rich|Gold rush at flag %s|Goldrausch an Flagge %s
news.blood|Every kill pays double|Jeder Kill zahlt doppelt
news.opened|%s has got the treasure|%s hat den Schatz
news.streak|%s: %s kills in a row|%s: %s Kills am Stück
news.bounty|%s stops %s and gets %s coins|%s stoppt %s und kassiert %s Coins
sum.kills|Kills|Kills
sum.coins|Coins|Coins
sum.flags|Flags|Flaggen
sum.bed|Bed damage|Bettschaden
sum.dug|Collected|Gesammelt
sum.prizes|Treasures|Schätze
hint.chosen|%s chosen. Now click a box.|%s ausgewählt. Jetzt ein Feld anklicken.
good|Good at: %s|Kann gut: %s
good.fight|Born to fight|Zum Kämpfen geboren
back_in|back in %s s|in %s s zurück
for|Gear for|Ausrüstung für
shelf.gear|Gear|Ausrüstung
shelf.upgrade|Upgrades|Upgrades
shelf.troop|New bots|Neue Bots
shelf.power|Powers|Powers
best|Maxed|Voll
aim|Pick one, then point at a place and right click.|Eine aussuchen, dann auf eine Stelle zielen und Rechtsklick.
who|Who?|Wer?
what|What?|Was?
map.how|Click the map to send them there. Right click: fly there.|Klick auf die Karte und sie gehen hin. Rechtsklick: hinfliegen.
told|%s: %s|%s: %s
bed_hp|Bed %s / %s|Bett %s / %s
bed_gone|NO BED|BETT WEG
prep|Truce, nobody attacks yet|Waffenruhe, noch greift keiner an
fuse|Beds break in %s|Betten platzen in %s
burning|The ground is burning|Der Boden brennt
burning.below|Only around flag B it is safe.|Nur rund um Flagge B ist es sicher.
burst|NO MORE BEDS|KEINE BETTEN MEHR
burst.below|Nobody comes back any more.|Ab jetzt kommt keiner mehr zurück.
alarm|YOUR BED!|DEIN BETT!
alarm.below|Somebody is hitting it.|Da haut jemand drauf.
bed.ours|BED DESTROYED|BETT ZERSTÖRT
bed.ours.below|Your bots don't come back any more.|Deine Bots kommen nicht mehr zurück.
bed.theirs|THEIR BED IS GONE|IHR BETT IST WEG
bed.theirs.below|Now get the rest of them.|Jetzt noch den Rest erledigen.
income|+%s every 3 s|+%s alle 3 s
todo|Before the fight|Vor dem Kampf
todo.jobs|%s: hand out jobs|%s: Jobs verteilen
todo.shop|%s: buy gear|%s: Ausrüstung kaufen
tool.squad.how|Right click: go there. Left click: orders|Rechtsklick: dahin. Linksklick: Befehle
tool.all|All squads|Alle Trupps
tool.all.how|Right click: go there. Left click: orders|Rechtsklick: dahin. Linksklick: Befehle
tool.power|Powers|Powers
tool.power.how|Right click: use it there. Left click: choose another|Rechtsklick: dort einsetzen. Linksklick: andere wählen
tool.shop|Shop|Shop
tool.shop.how|Right click: open|Rechtsklick: öffnen
tool.army|Army|Armee
tool.army.how|Right click: open|Rechtsklick: öffnen
tool.map|Map|Karte
tool.map.how|Right click: open|Rechtsklick: öffnen
tool.bots|All bots|Alle Bots
tool.bots.how|Right click: open|Rechtsklick: öffnen
no.what|That is not for sale|Das gibt es nicht
no.best|Already maxed|Schon auf der höchsten Stufe
no.coins|Not enough coins|Zu wenig Coins
no.room|Your army is full (24 bots)|Deine Armee ist voll (24 Bots)
no.squad|Nobody is in this squad|In diesem Trupp ist keiner
no.truce|Powers only work once the fight is on|Powers gehen erst, wenn der Kampf läuft
no.wait|Not ready yet|Noch nicht wieder bereit
no.there|Not there|Da geht das nicht
plan.balanced.short|A bit of everything|Von allem etwas
plan.rush.short|Straight for the bed|Direkt aufs Bett
plan.fort.short|Walls and traps|Mauern und Fallen
plan.rich.short|Diamonds and flags|Diamanten und Flaggen
job.wood.short|Swords, shields, arrows|Schwerter, Schilde, Pfeile
job.iron.short|For iron armour|Für Eisenrüstung
job.gems.short|Slow but strong|Dauert, lohnt sich
job.loot.short|Empties chests|Räumt Kisten leer
job.smith.short|Forges for everybody|Schmiedet für alle
job.build.short|Walls in the bed|Mauert das Bett ein
job.trap.short|Pits before the camp|Gruben vorm Lager
job.self.short|Does what he likes|Macht, was er will
order.bed.short|Attack|Angriff
order.defend.short|Defend|Abwehr
order.back.short|Retreat|Rückzug
order.flag0.short|Flag A|Flagge A
order.flag1.short|Flag B|Flagge B
order.flag2.short|Flag C|Flagge C
news.start|Your army is waiting for orders|Deine Armee wartet auf Befehle
news.flag|%s holds flag %s|%s hält Flagge %s
news.bed|%s has destroyed the bed of %s|%s hat das Bett von %s zerstört
news.burst|Both beds are gone. Nobody comes back any more|Beide Betten sind weg. Ab jetzt kommt keiner zurück
news.burning|The ground is burning. Everybody to flag B|Der Boden brennt. Alle zu Flagge B
''')
s(w,'''
step0|Prepare|Vorbereiten|Who chops, who digs, who forges?|Wer hackt, wer buddelt, wer schmiedet?
step1|Command|Befehlen|Send three squads for flags and beds.|Drei Trupps zu Flaggen und Betten schicken.
step2|Buy|Einkaufen|Coins come in all the time. Flags bring more.|Coins kommen ständig. Flaggen bringen mehr.
step3|Win|Gewinnen|Break their bed, then get everybody.|Bett kaputt machen, dann alle erledigen.
plan.balanced|Balanced|Ausgewogen|A bit of everything.|Von allem etwas.
plan.rush|Attack|Angriff|Lots of iron, two big squads, straight for the bed.|Viel Eisen, zwei große Trupps, direkt aufs Bett.
plan.fort|Fortress|Festung|Walls and traps, and most of them at home.|Mauern und Fallen, und die meisten bleiben daheim.
plan.rich|Get rich|Reich werden|Diamonds, chests and flags. Pays off later.|Diamanten, Kisten und Flaggen. Zahlt sich später aus.
job.wood|Wood|Holz|For swords, shields and arrows.|Für Schwerter, Schilde und Pfeile.
job.iron|Iron|Eisen|The smith makes armour out of it.|Daraus macht der Schmied Rüstung.
job.gems|Diamonds|Diamanten|Slow, but diamond gear is diamond gear.|Dauert, aber Dia-Gear ist Dia-Gear.
job.loot|Chests|Kisten|Empties every chest on the map and brings the loot home.|Räumt alle Kisten auf der Map leer und bringt die Beute heim.
job.smith|Smith|Schmied|Makes gear from what is in the store and hands it out. Squad 1 comes first.|Macht aus dem Lager Ausrüstung und verteilt sie. Trupp 1 kommt zuerst dran.
job.build|Walls|Mauern|Walls in the bed. They have to dig through that first.|Mauert das Bett ein. Da müssen sie erst mal durch.
job.trap|Traps|Fallen|Dripstone pits in front of the camp.|Dripstone-Gruben vor dem Lager.
job.self|Free|Freizeit|Looks after himself, like in the bot battle.|Kümmert sich um sich selbst, wie in der Bot-Schlacht.
order.bed|Attack the bed|Bett angreifen|Through the wall and at their bed. When it is gone, everybody else.|Durch die Mauer und aufs Bett. Ist es weg, sind die anderen dran.
order.flag0|Flag A|Flagge A|Take it and hold it. Brings coins.|Holen und halten. Bringt Coins.
order.flag1|Flag B|Flagge B|Take it and hold it. With all three their bed falls apart.|Holen und halten. Mit allen dreien bröckelt ihr Bett.
order.flag2|Flag C|Flagge C|Take it and hold it. Brings coins.|Holen und halten. Bringt Coins.
order.defend|Defend|Verteidigen|Stay at your bed and get whoever comes.|Am eigenen Bett bleiben und jeden holen, der kommt.
order.back|Retreat|Rückzug|Home to heal and pick up new gear.|Heim zum Heilen und neue Ausrüstung holen.
order.hold|Hold here|Stellung halten|Stay at that spot.|An dieser Stelle bleiben.
order.hunt|Hunt|Jagen|All at one enemy.|Alle auf einen Gegner.
ware.armor|Armour|Rüstung|Better armour for the whole squad. Stays when they die.|Bessere Rüstung für den ganzen Trupp. Bleibt auch nach dem Tod.
ware.weapon|Swords|Schwerter|Better swords for the whole squad. Stay when they die.|Bessere Schwerter für den ganzen Trupp. Bleiben auch nach dem Tod.
ware.bow|Bows|Bögen|A bow and 24 arrows for everybody in the squad.|Bogen und 24 Pfeile für jeden im Trupp.
ware.gapple|Golden apples|Goldäpfel|Two for everybody in the squad.|Zwei für jeden im Trupp.
ware.pearl|Ender pearls|Enderperlen|Three for everybody in the squad.|Drei für jeden im Trupp.
ware.mace|Mace|Mace|One of them gets a mace and wind charges.|Einer bekommt eine Mace und Windkugeln.
ware.totem|Totems|Totems|One for everybody in the squad.|Eins für jeden im Trupp.
ware.food|Steaks|Steaks|Six for everybody in the squad.|Sechs für jeden im Trupp.
ware.sharp|Damage|Schaden|+15 % damage per level.|+15 % Schaden pro Stufe.
ware.guard|Protection|Schutz|10 % less damage per level.|10 % weniger Schaden pro Stufe.
ware.speed|Speed|Tempo|10 % faster per level.|10 % schneller pro Stufe.
ware.wage|Income|Einkommen|+2 coins every 3 seconds per level.|+2 Coins alle 3 Sekunden pro Stufe.
ware.back|Respawn|Respawn|Back 4 seconds sooner per level.|Pro Stufe 4 Sekunden früher zurück.
ware.bed|Bed|Bett|50 more health for your bed.|50 Leben mehr für dein Bett.
ware.soldier|Soldier|Soldat|Can do a bit of everything.|Kann von allem ein bisschen.
ware.sniper|Sniper|Scharfschütze|Brings a bow and stays back.|Bringt den Bogen mit und hält Abstand.
ware.bouncer|Bouncer|Türsteher|Hard to get rid of.|Kaum kleinzukriegen.
ware.medic|Medic|Sanitäter|Heals the squad.|Heilt den Trupp.
ware.ninja|Ninja|Ninja|Goes for the weakest.|Holt sich den Schwächsten.
ware.wrecker|Wrecking ball|Abrissbirne|Has a mace and knows how to use it.|Hat eine Mace und weiß, wie das geht.
ware.iron_golem|Iron golem|Eisengolem|100 health. Does not come back.|100 Leben. Kommt nicht wieder.
ware.ravager|Ravager|Verwüster|Runs everybody over. Does not come back.|Rennt alle um. Kommt nicht wieder.
ware.heal|Healing|Heilung|Heals your bots there for 5 seconds.|Heilt deine Bots dort 5 Sekunden lang.
ware.rage|Rage|Wut|Your bots there get strength and speed for 15 seconds.|Deine Bots dort bekommen 15 Sekunden Stärke und Tempo.
ware.freeze|Freeze|Einfrieren|Enemies there can hardly move for 7 seconds.|Gegner dort kommen 7 Sekunden kaum vom Fleck.
ware.bolt|Lightning|Blitz|Straight on the head.|Genau auf den Kopf.
ware.wall|Wall|Mauer|A brick wall out of nowhere.|Eine Ziegelmauer aus dem Nichts.
ware.crate|Supply drop|Lieferung|A crate with good things. For whoever is there first.|Eine Kiste mit guten Sachen. Für den, der zuerst da ist.
ware.tnt|TNT rain|TNT-Regen|Six of them. Your own bots are not safe either.|Sechs Stück. Auch deine eigenen Bots sind nicht sicher.
ware.meteors|Meteors|Meteore|For when you are really angry.|Für wenn du richtig sauer bist.
''')
# The list of all bots shows the order or the job as the plan.
for k in list(L):
    for kind,to in (('order.','wl_'),('job.','wl_job_')):
        p='lockout.warlord.'+kind
        if k.startswith(p) and k!='lockout.warlord.order.click': L['lockout.show.plan.'+to+k[len(p):]]=L[k]
m('show.state.','''
gives|hands something over|gibt etwas ab
calls|runs to a friend|rennt zu einem Kumpel
deliver|carries it home|bringt es heim
smith|forges|schmiedet
build|builds a wall|mauert
capture|holds the flag|hält die Flagge
guard|stands guard|hält Wache
siege|SMASHES THE BED|HAUT AUFS BETT
gathers|waits for the others|wartet auf die anderen
rest|catches his breath|erholt sich
back|falls back|zieht sich zurück
''')
a('show.news.gives','%s gives %s %s× %s','%s gibt %s %s× %s')
