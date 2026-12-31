L={}
def a(k,en,de): L['lockout.'+k]=(en,de)
def m(p,rows):
    for r in rows.strip().split('\n'):
        k,en,de=[x.strip() for x in r.split('|')]; a(p+k,en,de)
def s(p,rows):
    for r in rows.strip().split('\n'):
        k,en,de,den,dde=[x.strip() for x in r.split('|')]; a(p+k,en,de); a(p+k+'.desc',den,dde)
m('','''
extras|Fun extras|Fun-Extras
extras.back|Back|Zurück
extras.desc|Bots play, you watch|Bots spielen, du schaust zu
extras.level.same|As above|Wie oben
extras.level.easy|Easy|Leicht
extras.level.normal|Normal|Normal
extras.level.hard|Hard|Schwer
extras.level.brutal|Brutal|Brutal
extras.level.mixed|Mixed|Gemischt
extras.gear.none|Nothing|Nichts
extras.gear.stone|Stone|Stein
extras.gear.iron|Iron|Eisen
extras.gear.diamond|Diamond|Diamant
extras.gear.op|OP: netherite and mace|OP: Netherit und Mace
mode.speedrun|Bot Speedrun|Bot-Speedrun
mode.speedrun.short|Bots race for the dragon|Bots rennen zum Drachen
mode.speedrun.desc|Bots play Minecraft through as fast as they can. If you like, other bots hunt them. You watch and meddle.|Bots spielen Minecraft so schnell durch, wie sie können. Wenn du willst, jagen andere Bots sie. Du schaust zu und mischst dich ein.
countdown.speedrun|GO!|LOS!
group.speedrun|Runners and hunters|Runner und Hunter
group.speedrun.desc|How many there are and how good they are.|Wie viele es gibt und wie gut sie sind.
group.speedrun_runners|Every runner|Jeder Runner
group.speedrun_runners.desc|Settings for each runner.|Einstellungen für jeden einzelnen Runner.
group.speedrun_hunters|Every hunter|Jeder Hunter
group.speedrun_hunters.desc|Settings for each hunter.|Einstellungen für jeden einzelnen Hunter.
mode.battle|Bot Battle|Bot-Schlacht
mode.battle.short|Two armies of bots, one winner|Zwei Bot-Armeen, ein Sieger
mode.battle.desc|Two armies loot a map, gear up and go for each other. Up to 500 against 500. You watch and meddle.|Zwei Armeen räumen eine Map leer, rüsten sich aus und gehen aufeinander los. Bis zu 500 gegen 500. Du schaust zu und mischst dich ein.
countdown.battle|DIG!|BUDDELN!
group.battle|Battle|Schlacht
group.battle.desc|Where, how far apart and how much time to prepare.|Wo, wie weit auseinander und wie viel Zeit zum Vorbereiten.
group.battle_red|Red|Rot
group.battle_red.desc|The red army.|Die rote Armee.
group.battle_blue|Blue|Blau
group.battle_blue.desc|The blue army.|Die blaue Armee.
group.show|Watching|Zuschauen
group.show.desc|What people who watch may do.|Was Zuschauer dürfen.
option.sr_lives.endless|Endless|Unendlich
option.sr_limit.off|Off|Aus
option.sr_hunters.0|None|Keine
option.sr_start.0|None|Keiner
option.bt_limit.off|Off|Aus
option.bt_prep.0|None|Keine
option.bt_map.random|Random|Zufällig
option.bt_map.ant|Ant farm|Ameisenglas
option.bt_map.fort|Two castles|Zwei Burgen
option.bt_map.island|Island|Insel
option.bt_map.canyon|Canyon|Schlucht
option.bt_map.sky|Sky islands|Himmelsinseln
option.bt_map.colosseum|Colosseum|Kolosseum
option.bt_map.world|Real world|Echte Welt
''')
s('setting.','''
sr_runners|Runners|Runner|How many bots race for the dragon.|Wie viele Bots zum Drachen rennen.
sr_level|How good the runners are|Wie gut die Runner sind|Brutal ones know every trick of the speedrunners.|Brutale kennen jeden Trick der Speedrunner.
sr_hunters|Hunters|Hunter|How many bots hunt the runners.|Wie viele Bots die Runner jagen.
sr_hlevel|How good the hunters are|Wie gut die Hunter sind|From clumsy to brutal.|Von schusselig bis brutal.
sr_start|Head start|Vorsprung|So long the hunters wait.|So lange warten die Hunter.
sr_lives|Lives of the runners|Leben der Runner|Who has none left is out.|Wer keins mehr hat, ist raus.
sr_respawn|Respawn|Respawn|So long somebody who has died is gone.|So lange ist weg, wer gestorben ist.
sr_limit|Time limit|Zeitlimit|After that the hunters have won.|Danach haben die Hunter gewonnen.
sr_r_level|Runner %s: level|Runner %s: Stufe|How good this one is.|Wie gut genau der ist.
sr_r_gear|Runner %s: starts with|Runner %s: Startausrüstung|What this one has from the start.|Was genau der von Anfang an dabei hat.
sr_h_level|Hunter %s: level|Hunter %s: Stufe|How good this one is.|Wie gut genau der ist.
sr_h_kind|Hunter %s: kind|Hunter %s: Typ|Who this one is.|Wer genau der ist.
sr_h_gear|Hunter %s: starts with|Hunter %s: Startausrüstung|What this one has from the start.|Was genau der von Anfang an dabei hat.
bt_map|Map|Map|The ant farm is one block wide: you see them fight underground.|Das Ameisenglas ist einen Block breit: Du siehst sie unter der Erde kämpfen.
bt_distance|Distance|Abstand|So far apart the armies start.|So weit starten die Armeen auseinander.
bt_prep|Preparation|Vorbereitung|So long nobody can hurt anybody. They dig, craft and build traps.|So lange kann keiner keinem wehtun. Sie buddeln, craften und bauen Fallen.
bt_limit|Time limit|Zeitlimit|Then the bigger army has won.|Dann hat die größere Armee gewonnen.
sh_meddle|Everybody may meddle|Alle dürfen eingreifen|Off: only the host has the tools.|Aus: Nur der Host hat die Werkzeuge.
''')
s('show.role.','''
soldier|Soldier|Soldat|Sword, shield, forward.|Schwert, Schild, vorwärts.
trapper|Trap builder|Fallenbauer|Digs pits with dripstone, mines and powder snow. They work on you, too.|Gräbt Gruben mit Dripstone, legt Minen und Pulverschnee. Die klappen auch bei dir.
mole|Mole|Maulwurf|Stays below and comes up right under your feet.|Bleibt unten und kommt genau unter deinen Füßen raus.
sniper|Sniper|Scharfschütze|Builds himself up and shoots.|Baut sich hoch und schießt.
wrecker|Wrecking ball|Abrissbirne|Wind charge, up, mace, down.|Windkugel, hoch, Mace, runter.
blaster|Blaster|Sprengmeister|TNT solves everything.|TNT löst alles.
bouncer|Bouncer|Türsteher|You are not getting in. Lots of armour, not in a hurry.|Du kommst hier nicht rein. Viel Rüstung, keine Eile.
medic|Medic|Sanitäter|Throws healing potions at his own people.|Wirft Heiltränke auf seine Leute.
ninja|Ninja|Ninja|Pearls behind you and picks the weakest.|Perlt sich hinter dich und sucht sich den Schwächsten.
bather|Lifeguard|Bademeister|Lava, water, cobwebs. Swimming only at your own risk.|Lava, Wasser, Spinnweben. Baden auf eigene Gefahr.
runner|Runner|Runner|Wants to kill the dragon, as fast as possible.|Will den Drachen töten, so schnell es geht.
blitzer|Speed camera|Blitzer|A stone sword is enough. Comes first.|Ein Steinschwert reicht ihm. Kommt als Erster.
kontrolleur|Ticket inspector|Kontrolleur|Gets iron first, then wants to see a ticket.|Holt sich erst Eisen, dann will er den Fahrschein sehen.
hausmeister|Caretaker|Hausmeister|Pockets full of stones. Builds after anybody.|Taschen voller Steine. Baut jedem hinterher.
finanzamt|Tax office|Finanzamt|Empties every chest and comes in diamond.|Räumt jede Kiste leer und kommt in Diamant.
tuev|Inspection|TÜV|Shield first, no mistakes.|Erst Schild, dann keine Fehler.
praktikant|Trainee|Praktikant|First day. Does his best.|Erster Tag. Gibt sein Bestes.
''')
a('show.role.mixed','Mixed','Gemischt')
a('show.plan.random','Random','Zufällig')
s('show.plan.','''
storm|Storm|Sturm|Grab a sword and go before the others are ready.|Schwert schnappen und los, bevor die anderen fertig sind.
wall|Fortress|Festung|Stay at home behind walls and traps and let them come.|Zu Hause bleiben, hinter Mauern und Fallen, und sie kommen lassen.
pincer|Pincer|Zange|From two sides at once, half of them through tunnels.|Von zwei Seiten zugleich, die Hälfte durch Tunnel.
hoard|Hoard|Horten|First diamonds for everybody, then all at once.|Erst Diamanten für alle, dann alle auf einmal.
vault|Treasury|Schatzkammer|The best things are in the middle. Whoever is there first has the mace.|Die besten Sachen liegen in der Mitte. Wer zuerst da ist, hat die Mace.
start|Good start|Guter Start|Wood, stone, iron, food. No step too many.|Holz, Stein, Eisen, Essen. Kein Schritt zu viel.
portal|To the Nether|Ab in den Nether|Lava, a bucket of water, and the portal stands.|Lava, ein Eimer Wasser, und das Portal steht.
rods|Fortress|Festung suchen|Blaze rods and ender pearls.|Lohenruten und Enderperlen.
strong|Stronghold|Stronghold|Eight blocks in the overworld are one in the Nether. That is the way he travels.|Acht Blöcke in der Oberwelt sind einer im Nether. So reist er.
dragon|Dragon|Drache|Crystals away, then beds.|Kristalle weg, dann Betten.
home|Home|Nach Hause|Through the portal, done.|Durchs Portal, fertig.
rush|Rush|Rush|Right behind, with whatever he has.|Direkt hinterher, mit dem, was da ist.
gear|Gear up|Aufrüsten|Iron first, then nobody stops him.|Erst Eisen, dann hält ihn keiner auf.
bomber|Beds|Betten|Collects beds for the Nether.|Sammelt Betten für den Nether.
lancer|Spear|Speer|For whoever falls, sails or runs.|Für alle, die fallen, rudern oder rennen.
angler|Rod|Angel|Pulls people off things.|Zieht Leute irgendwo runter.
cook|Lava|Lava|Everything is better with lava.|Mit Lava schmeckt alles besser.
ahead|Cut off|Abfangen|Goes where somebody will be.|Geht dahin, wo jemand gleich ist.
''')
a('show.plan.sniper','Bow','Bogen'); a('show.plan.sniper.desc','Keeps away and shoots.','Hält Abstand und schießt.')
m('show.state.','''
wait|waits|wartet
gives|hands something over|gibt etwas ab
calls|runs to a friend|rennt zu einem Kumpel
circle|waits for a gap|lauert auf eine Lücke
cheer|celebrates|jubelt
dead|out|raus
held|dangles from a finger|hängt am Finger
burns|BURNS|BRENNT
stone|digs stone|baut Stein ab
coal|looks for coal|sucht Kohle
gold|looks for gold|sucht Gold
lapis|collects lapis|sammelt Lapis
web|collects cobwebs|sammelt Spinnweben
table|enchants|verzaubert
march|marches|marschiert
waits|holds the line|hält die Stellung
tunnel|digs a tunnel|gräbt einen Tunnel
tower|builds himself up|baut sich hoch
smash|JUMPS WITH THE MACE|SPRINGT MIT DER MACE
heals|heals his people|heilt seine Leute
eat|eats|isst
shoot|SHOOTS|SCHIESST
trap|builds a trap|baut eine Falle
run|runs|rennt
up|on the way up|auf dem Weg nach oben
lava|fetches lava|holt Lava
obsidian|builds the portal|baut das Portal
frames|puts eyes into the portal|setzt Augen ins Portal
eye|throws an ender eye|wirft ein Enderauge
eyes|crafts ender eyes|baut Enderaugen
tall|hunts endermen|jagt Endermen
prowl|looks for somebody|schleicht herum
rubble|collects blocks|sammelt Blöcke
cage|breaks a cage|knackt einen Käfig
craft|crafts|craftet
trade|trades with a villager|handelt mit einem Dorfbewohner
guard|keeps watch|passt auf
hide|hides|versteckt sich
back|on the way back|auf dem Rückweg
blind|on the way home|auf dem Heimweg
bed|looks for a bed|sucht ein Bett
beds|looks for beds|sucht Betten
village|on the way to the village|auf dem Weg ins Dorf
company|follows a teammate|läuft zum Teamkollegen
sheep|shears a sheep|schert ein Schaf
blaze|HUNTS BLAZES|JAGT LOHEN
fortress|on the way to the fortress|auf dem Weg zur Festung
warped|on the way to the endermen|auf dem Weg zu den Endermen
island|on the way to the dragon|auf dem Weg zum Drachen
dragon|FIGHTS THE DRAGON|KÄMPFT MIT DEM DRACHEN
room|looks for the portal room|sucht den Portalraum
rooms|looks for the portal room|sucht den Portalraum
stronghold|on the way to the stronghold|auf dem Weg zum Stronghold
shore|swims ashore|schwimmt ans Ufer
down|on the way down|auf dem Weg nach unten
rest|takes a breath|verschnauft kurz
kite|runs circles around the crowd|lockt die Menge im Kreis
regroup|goes back to the others|sammelt sich mit den anderen
back|keeps his distance|hält Abstand
spare|needs a new pickaxe|braucht eine neue Spitzhacke
''')
s('show.event.','''
meteors|Meteor shower|Meteoritenschauer|Heads down!|Köpfe einziehen!
storm|Thunderstorm|Gewitter|Lightning looks for company.|Blitze suchen Anschluss.
anvils|Anvil rain|Ambossregen|The forecast was right.|Der Wetterbericht hatte recht.
tnt|TNT rain|TNT-Regen|Somebody has opened the crate the wrong way round.|Da hat jemand die Kiste falsch rum aufgemacht.
crates|Air drops|Luftpost|Good things fall from the sky. Who gets there first?|Gutes Zeug fällt vom Himmel. Wer ist zuerst da?
undead|The dead|Untote|They were here first.|Die waren zuerst hier.
heal|Full health|Vollheilung|Everybody back to 100 percent.|Alle zurück auf 100 Prozent.
rage|Rage|Wutanfall|Everybody faster and stronger for 30 seconds.|Alle 30 Sekunden schneller und stärker.
moon|Moon gravity|Mondschwerkraft|A small step for a bot.|Ein kleiner Schritt für einen Bot.
giants|Giants|Riesen|Every team gets a giant.|Jedes Team kriegt einen Riesen.
swap|Swap places|Plätze tauschen|Red stands where Blue stood.|Rot steht, wo Blau stand.
bounty|Bounty|Kopfgeld|There is a price on the best one's head.|Auf den Besten ist ein Preis ausgesetzt.
truce|Truce|Waffenruhe|15 seconds of peace. Everybody eats.|15 Sekunden Frieden. Alle essen was.
sudden|Two hearts|Zwei Herzen|Nobody has more than two hearts.|Keiner hat mehr als zwei Herzen.
''')
m('show.','''
named|%s (%s)|%s (%s)
team.0|Red|Rot
team.1|Blue|Blau
runners|Runners|Runner
hunters|Hunters|Hunter
side|%s: %s|%s: %s
fight|FIGHT!|KÄMPFT!
fight.below|The truce is over|Die Schonzeit ist vorbei
race|GO!|LOS!
race.below|The clock is running|Die Uhr läuft
prep|Truce: they gear up|Schonzeit: Sie rüsten sich aus
score|%s, %s kills|%s, %s Kills
event_by|%s (from %s)|%s (von %s)
kills|Kills: %s|Kills: %s
leave|%s: get out of his head|%s: raus aus seinem Kopf
roster|Everybody|Alle Spieler
everybody|All|Alle
living|Alive only|Nur Lebende
alive_of|%s of %s alive|%s von %s leben
nobody_here|Nobody like that here|Keiner da, auf den das passt
wears|Wears|Trägt
bag|In his bag|Im Inventar
hearts|%s of %s hearts|%s von %s Herzen
sort|By %s|Nach %s
sort.kills|kills|Kills
sort.hp|health|Leben
sort.gear|gear|Gear
sort.name|name|Name
loading|One moment…|Moment…
life|%s %%, %s of %s hearts|%s %%, %s von %s Herzen
plan|Plan|Plan
now|Right now|Gerade
mark|Target|Ziel
place|Place|Ort
nobody|nobody|niemand
spot|%s %s %s|%s %s %s
n.kills|Kills|Kills
n.deaths|Deaths|Tode
n.dealt|Hearts dealt|Herzen Schaden
n.armor|Armour|Rüstung
n.gear|Gear|Gear
more|+%s more|+%s weitere
follow|Fly there|Hinfliegen
inside|His eyes|Seine Augen
all|All bots|Alle Bots
tool_with|%s: %s|%s: %s
drop_how|Right click then throws it. On a bot it goes straight into his pockets.|Rechtsklick wirft es dann hin. Auf einen Bot geklickt landet es direkt in seinen Taschen.
pace.0|Pause|Pause
pace.1|¼ speed|¼ Tempo
pace.2|½ speed|½ Tempo
pace.3|Normal|Normal
pace.4|2× speed|2× Tempo
pace.5|3× speed|3× Tempo
pace.6|5× speed|5× Tempo
won|%s wins!|%s gewinnt!
draw|Nobody wins|Keiner gewinnt
race_won|The dragon is dead!|Der Drache ist tot!
race_lost|The hunters win!|Die Hunter gewinnen!
race_over|Time is up|Die Zeit ist um
best|Best of all|Bester von allen
back_in|Back to the lobby in %s s|In %s s zurück zur Lobby
split_at|%s after %s|%s nach %s
split.tools|Tools|Werkzeug
split.iron|Iron|Eisen
split.portal|Portal|Portal
split.nether|Nether|Nether
split.rods|Blaze rods|Lohenruten
split.strong|Stronghold|Stronghold
split.end|The End|Das Ende
split.dragon|Dragon|Drache
''')
s('show.tool.','''
bolt|Lightning|Blitz|Right on the head.|Direkt auf den Kopf.
tnt|TNT|TNT|Falls from above and does what TNT does.|Fällt von oben und macht, was TNT macht.
anvil|Anvil|Amboss|The classic.|Der Klassiker.
meteor|Meteorite|Meteorit|Leaves a hole.|Hinterlässt ein Loch.
bless|Blessing|Segen|Full health, stronger, extra hearts.|Volle Leben, stärker, Extraherzen.
curse|Curse|Fluch|Slow, weak, poisoned.|Langsam, schwach, vergiftet.
''')
m('show.tool.','''
chest|Inventories|Inventare
chest.how|Right click: list of everybody, or straight on a bot. Left click up close: his eyes.|Rechtsklick: Liste aller Bots, oder direkt auf einen Bot. Linksklick aus der Nähe: seine Augen.
drop|Drop an item|Item droppen
drop.how|Right click: throw it (sprint: a stack). Left click: choose.|Rechtsklick: hinwerfen (Sprinten: ganzer Stack). Linksklick: aussuchen.
crate|Supply crate|Versorgungskiste
crate.how|Right click: a crate with good things comes down there.|Rechtsklick: Dort landet eine Kiste mit gutem Zeug.
wrath|Wrath|Zorn
wrath.how|Right click: there! Left click: choose.|Rechtsklick: Da hin! Linksklick: aussuchen.
mob|Mob|Mob
mob.how|Right click: put it there. Left click: choose.|Rechtsklick: hinsetzen. Linksklick: aussuchen.
hand|Hand of God|Hand Gottes
hand.how|Right click: pick up a bot, right click again: throw him.|Rechtsklick: Bot hochheben, nochmal: werfen.
spell|Blessing and curse|Segen und Fluch
spell.how|Right click on a bot. Left click: choose.|Rechtsklick auf einen Bot. Linksklick: aussuchen.
event|Event|Event
event.how|Right click: choose what happens to everybody.|Rechtsklick: aussuchen, was allen passiert.
time|Time|Zeit
time.how|Right click: pause. Left click: slower and faster.|Rechtsklick: Pause. Linksklick: langsamer und schneller.
''')
m('show.news.','''
prep|%s s truce. Dig!|%s s Schonzeit. Buddeln!
go|The fight is on|Der Kampf läuft
tactic|%s plans: %s|%s plant: %s
killed|%s got %s|%s hat %s erwischt
trapped|%s walked into a trap of %s|%s ist in eine Falle von %s getappt
crate|A crate is coming down|Eine Kiste kommt runter
bless|%s is blessed|%s ist gesegnet
curse|%s is cursed|%s ist verflucht
giant|%s is a giant now|%s ist jetzt ein Riese
bounty|Bounty on %s|Kopfgeld auf %s
bounty_paid|%s gets the bounty|%s kassiert das Kopfgeld
split|%s: %s after %s|%s: %s nach %s
out|%s is out|%s ist raus
''')

a('show.role.beast.desc','Fights the way it always does. Only now it has a team.','Kämpft wie immer. Nur hat es jetzt ein Team.')
a('show.plan.beast','Instinct','Instinkt')
a('show.plan.beast.desc','See enemy, bite enemy.','Gegner sehen, Gegner beißen.')
m('battle.','''
bots|%s bots, %s|%s Bots, %s
beasts|%s × %s|%s × %s
army|%s: %s|%s: %s
tab.fights|Fights|Kämpfe
tab.red|Red|Rot
tab.blue|Blue|Blau
tab.place|Map|Map
tab.rules|Rules|Regeln
troop|Troops|Truppe
gear|Gear|Ausrüstung
no_bots|This team has only mobs. They bring everything they need.|Das Team hat nur Mobs. Die haben alles, was sie brauchen.
hint|Click on a team or the map to change it.|Klick auf ein Team oder die Map, um was zu ändern.
start|Start the battle|Schlacht starten
''')
m('','''
group.battle_place|Place|Schauplatz
group.battle_place.desc|Where they fight and what the place is like.|Wo sie kämpfen und wie es da aussieht.
group.battle_red_kit|Red: gear|Rot: Gear
group.battle_red_kit.desc|What the red bots start with.|Womit die roten Bots starten.
group.battle_blue_kit|Blue: gear|Blau: Gear
group.battle_blue_kit.desc|What the blue bots start with.|Womit die blauen Bots starten.
kit|Bag for %s|Tasche für %s
kit.open|Pack a bag|Tasche packen
kit.open.desc|Any item of the game, for every bot of this team|Jedes Item aus dem Spiel, für jeden Bot im Team
kit.empty|Still empty. Click on something below.|Noch leer. Klick unten was an.
kit.how|Left click: one more. Right click: one less. Shift: a whole stack.|Linksklick: eins mehr. Rechtsklick: eins weniger. Shift: ganzer Stack.
kit.clear|Empty it|Ausleeren
extras.beast.none|None|Keins
extras.weapon.standard|From the base kit|Aus dem Grundpaket
extras.armor.standard|From the base kit|Aus dem Grundpaket
extras.armor.none|None|Keine
extras.armor.leather|Leather|Leder
extras.armor.golden|Gold|Gold
extras.armor.chainmail|Chain mail|Kette
extras.armor.iron|Iron|Eisen
extras.armor.diamond|Diamond|Diamant
extras.armor.netherite|Netherite|Netherit
extras.spells.none|None|Keine
extras.spells.good|Good|Gut
extras.spells.most|Maximum|Maximal
extras.off.standard|From the base kit|Aus dem Grundpaket
extras.off.none|Empty|Leer
extras.off.shield|Shield|Schild
extras.off.totem|Totem|Totem
option.bt_preset.standard|Classic|Klassisch
option.bt_preset.standard.desc|20 against 20, a minute to dig.|20 gegen 20, eine Minute zum Buddeln.
option.bt_preset.hundred|100 vs 10|100 gegen 10
option.bt_preset.hundred.desc|100 easy ones against 10 brutal ones.|100 leichte gegen 10 brutale.
option.bt_preset.wardens|Wardens|Wardens
option.bt_preset.wardens.desc|3 wardens against 30 iron golems.|3 Wardens gegen 30 Eisengolems.
option.bt_preset.maces|Only maces|Nur Maces
option.bt_preset.maces.desc|Everybody has a mace and wind charges. Look up.|Alle haben eine Mace und Windkugeln. Schau nach oben.
option.bt_preset.apocalypse|Apocalypse|Apokalypse
option.bt_preset.apocalypse.desc|20 bots dig in, then 210 undead and creepers come.|20 Bots verschanzen sich, dann kommen 210 Untote und Creeper.
option.bt_preset.raid|Raid|Überfall
option.bt_preset.raid.desc|20 bots and 3 golems against pillagers and ravagers.|20 Bots und 3 Golems gegen Plünderer und Verwüster.
option.bt_preset.goliath|Goliath|Goliath
option.bt_preset.goliath.desc|One giant against 50 dwarfs.|Ein Riese gegen 50 Zwerge.
option.bt_preset.withers|2 withers|2 Wither
option.bt_preset.withers.desc|50 bots in netherite against 2 withers.|50 Bots in Netherit gegen 2 Wither.
option.bt_preset.farm|Farm|Bauernhof
option.bt_preset.farm.desc|100 chickens against 15 wolves. Not a mistake.|100 Hühner gegen 15 Wölfe. Kein Versehen.
option.bt_preset.custom|Your own|Eigene
option.bt_preset.custom.desc|Whatever you have set below.|Das, was du unten eingestellt hast.
option.bt_regen.off|Off|Aus
option.bt_regen.normal|Normal|Normal
option.bt_regen.fast|Fast|Schnell
option.bt_respawn.0|At once|Sofort
option.bt_events.off|Off|Aus
option.bt_glow.off|Nobody|Keiner
option.bt_glow.beasts|Mobs|Mobs
option.bt_glow.all|Everybody|Alle
option.bt_look.random|Random|Zufällig
option.bt_look.meadow|Meadow|Wiese
option.bt_look.desert|Desert|Wüste
option.bt_look.snow|Snow|Schnee
option.bt_look.nether|Nether|Nether
option.bt_look.mushroom|Mushrooms|Pilze
option.bt_biome.random|Random|Zufällig
option.bt_biome.plains|Plains|Ebene
option.bt_biome.forest|Forest|Wald
option.bt_biome.desert|Desert|Wüste
option.bt_biome.savanna|Savanna|Savanne
option.bt_biome.jungle|Jungle|Dschungel
option.bt_biome.badlands|Badlands|Tafelberge
option.bt_biome.taiga|Taiga|Taiga
option.bt_biome.snowy|Snow|Schnee
option.bt_biome.mountain|Mountains|Berge
option.bt_rich.none|None|Keine
option.bt_rich.normal|Normal|Normal
option.bt_rich.rich|Lots|Viele
option.bt_rich.absurd|Absurdly many|Absurd viele
option.bt_time.day|Morning|Morgen
option.bt_time.noon|Noon|Mittag
option.bt_time.sunset|Sunset|Sonnenuntergang
option.bt_time.night|Night|Nacht
option.bt_weather.clear|Clear|Klar
option.bt_weather.rain|Rain|Regen
option.bt_weather.thunder|Thunder|Gewitter
''')
s('setting.','''
bt_preset|Fight|Kampf|Ready-made fights. Change something and it is your own.|Fertige Kämpfe. Änderst du was, ist es dein eigener.
bt_regen|Healing|Heilung|How fast wounds close by themselves.|Wie schnell Wunden von selbst heilen.
bt_respawn|Respawn after|Respawn nach|Only with more than one life.|Nur mit mehr als einem Leben.
bt_loot|Dead ones drop things|Tote lassen was fallen|Whoever is there first gets it.|Wer zuerst da ist, kriegt es.
bt_break|Blocks can break|Blöcke gehen kaputt|Creepers, withers and hungry mobs take the place apart.|Creeper, Wither und hungrige Mobs nehmen die Map auseinander.
bt_events|Random events|Zufallsevents|So often something happens: meteors, TNT, giants.|So oft passiert irgendwas: Meteore, TNT, Riesen.
bt_glow|Glowing in team colour|Leuchten in Teamfarbe|So you can tell the mobs apart.|Damit man die Mobs auseinanderhält.
bt_look|Landscape|Landschaft|What the map is made of.|Woraus die Map besteht.
bt_biome|Biome|Biom|Where in the real world they meet.|Wo in der echten Welt sie sich treffen.
bt_extent|Size of the map|Größe der Map|How much room there is around the armies.|Wie viel Platz um die Armeen herum ist.
bt_rich|Ores and chests|Erze und Kisten|How much there is to get.|Wie viel es zu holen gibt.
bt_time|Time of day|Tageszeit|Only in the real world.|Nur in der echten Welt.
bt_weather|Weather|Wetter|Only in the real world.|Nur in der echten Welt.
bt_gravity|Gravity|Schwerkraft|Below 100 percent everybody jumps higher and falls softer.|Unter 100 Prozent springen alle höher und fallen weicher.
bt_x_size|Bots|Bots|0 means: only mobs.|0 heißt: nur Mobs.
bt_x_level|Level of the bots|Stufe der Bots|How good they are.|Wie gut sie sind.
bt_x_kind|Kind of bots|Bot-Typ|All the same, or a bit of everything.|Alle gleich oder von allem etwas.
bt_x_tactic|Plan|Plan|What the bots have agreed on.|Worauf sich die Bots geeinigt haben.
bt_x_beast1|Mobs|Mobs|They fight for this team and go for the others.|Kämpfen für dieses Team und gehen auf die anderen los.
bt_x_beast2|More mobs|Noch mehr Mobs|They fight for this team and go for the others.|Kämpfen für dieses Team und gehen auf die anderen los.
bt_x_beast3|And more mobs|Und noch mehr|They fight for this team and go for the others.|Kämpfen für dieses Team und gehen auf die anderen los.
bt_x_count1|How many|Wie viele|How many of them.|So viele davon.
bt_x_count2|How many|Wie viele|How many of them.|So viele davon.
bt_x_count3|How many|Wie viele|How many of them.|So viele davon.
bt_x_lives|Lives each|Leben pro Kopf|Whoever has one left comes back.|Wer noch eins hat, kommt wieder.
bt_x_life|Health|Lebenspunkte|For bots and mobs of this team.|Für Bots und Mobs in diesem Team.
bt_x_power|Damage|Schaden|How hard this team hits.|Wie hart dieses Team zuschlägt.
bt_x_speed|Speed|Tempo|How fast they run.|Wie schnell sie rennen.
bt_x_scale|Body size|Körpergröße|From dwarf to giant. In the ant farm there is no room for giants.|Vom Zwerg bis zum Riesen. Im Ameisenglas ist für Riesen kein Platz.
bt_x_gear|Base kit|Grundpaket|Everything below comes on top or replaces parts of it.|Alles darunter kommt dazu oder ersetzt Teile davon.
bt_x_weapon|Weapon|Waffe|This one and no other.|Diese und keine andere.
bt_x_armor|Armour|Rüstung|A full set for everybody.|Ein ganzes Set für jeden.
bt_x_spells|Enchantments|Verzauberungen|On everything they start with.|Auf allem, womit sie starten.
bt_x_off|Other hand|Zweite Hand|Shield, totem or nothing.|Schild, Totem oder nichts.
bt_x_arrows|Bow and arrows|Bogen und Pfeile|How many arrows.|Wie viele Pfeile.
bt_x_gapple|Golden apples|Goldene Äpfel|For everybody.|Für jeden.
bt_x_napple|Enchanted golden apples|Verzauberte Goldäpfel|For everybody.|Für jeden.
bt_x_totem|Totems|Totems|For everybody.|Für jeden.
bt_x_pearl|Ender pearls|Enderperlen|For everybody.|Für jeden.
bt_x_wind|Wind charges|Windkugeln|With a mace there are always at least 16.|Mit Mace gibt es immer mindestens 16.
bt_x_tnt|TNT|TNT|For everybody, with a lighter.|Für jeden, mit Feuerzeug.
bt_x_food|Steaks|Steaks|For everybody.|Für jeden.
bt_x_blocks|Blocks|Blöcke|For building.|Zum Bauen.
bt_x_lava|Lava buckets|Lavaeimer|For everybody.|Für jeden.
''')
a('show.news.gives','%s gives %s %s× %s','%s gibt %s %s× %s')
