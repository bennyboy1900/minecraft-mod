L={}
def a(k,en,de): L['lockout.'+k]=(en,de)
def m(p,rows):
    for r in rows.strip().split('\n'):
        k,en,de=[x.strip() for x in r.split('|')]; a(p+k,en,de)
def s(p,rows):
    for r in rows.strip().split('\n'):
        k,en,de,den,dde=[x.strip() for x in r.split('|')]; a(p+k,en,de); a(p+k+'.desc',den,dde)
m('','''
mode.manhunt|Manhunt|Manhunt
mode.manhunt.short|One runs, the others hunt|Einer rennt, die anderen jagen
mode.manhunt.desc|Kill the dragon while the others are after you. Or all of you together against bots that start with nothing, just like you.|Töte den Drachen, während die anderen hinter dir her sind. Oder alle zusammen gegen Bots, die genau wie ihr mit nichts anfangen.
countdown.manhunt|RUN!|LAUF!
group.manhunt_rules|Rules|Regeln
group.manhunt_rules.desc|Who runs, how much head start there is and what the compass can do.|Wer rennt, wie viel Vorsprung es gibt und was der Kompass kann.
group.manhunt_bots|Bots|Bots
group.manhunt_bots.desc|How many come, how good they are and who they are.|Wie viele kommen, wie gut sie sind und wer sie sind.
stat.catches|Runners caught|Runner erwischt
stat.bots|Bots killed|Bots erledigt
''')
s('setting.','''
mh_variant|Way to play|Spielart|Sets all rules at once. You can still change each of them.|Stellt alle Regeln auf einmal. Danach kannst du jede einzeln ändern.
mh_runners|Runners|Runner|How many are drawn to run. With teams, the first team runs.|Wie viele zum Rennen ausgelost werden. Bei Teams rennt das erste Team.
mh_start|Head start|Vorsprung|Until then the hunters stand still and see nothing.|So lange stehen die Hunter still und sehen nichts.
mh_lives|Lives of the runners|Leben der Runner|After the last one they can only watch.|Nach dem letzten kann man nur noch zuschauen.
mh_limit|Time limit|Zeitlimit|When it is up, the hunters win.|Ist sie um, gewinnen die Hunter.
mh_compass|Compass|Kompass|Always on, every 30 seconds, or with a right-click.|Immer an, alle 30 Sekunden oder per Rechtsklick.
mh_respawn|Hunters wait|Hunter warten|Seconds a dead hunter has to sit out.|So viele Sekunden sitzt ein toter Hunter aus.
mh_hearts|More hearts|Mehr Herzen|Runners get two more hearts for every hunter too many.|Runner bekommen zwei Herzen mehr für jeden Hunter zu viel.
mh_portal|Portal protection|Portalschutz|Nobody can hit a runner for 8 seconds after a portal.|Nach einem Portal kann 8 Sekunden lang keiner den Runner schlagen.
mh_heart|Heartbeat|Herzklopfen|Runners hear their heart when a hunter is close.|Runner hören ihr Herz, wenn ein Hunter in der Nähe ist.
mh_keep|Keep items|Items behalten|Nobody loses anything when they die. Bots still do.|Wer stirbt, verliert nichts. Bots schon.
mh_leash|Leash for the dead|Leine für Tote|How far you may fly away from the others when you are out.|Wie weit du von den anderen wegfliegen darfst, wenn du raus bist.
mh_bots|Number of bots|Anzahl Bots|Everybody on the map runs from them together.|Alle auf der Map rennen zusammen vor ihnen weg.
mh_level|How good they are|Wie gut sie sind|Aim, damage and how long they dawdle.|Zielen, Schaden und wie sehr sie trödeln.
mh_kind|Who comes|Wer kommt|Everybody from the office, or only one kind.|Das ganze Amt oder nur eine Sorte.
''')
s('option.mh_variant.','''
normal|Normal|Normal|One life against hunters with a compass.|Ein Leben gegen Hunter mit Kompass.
balanced|Balanced|Balanced|More hearts, a slower compass, and dead hunters have to wait.|Mehr Herzen, trägerer Kompass, und tote Hunter müssen warten.
bots|Against bots|Gegen Bots|All of you together against the public order office.|Alle zusammen gegen das Ordnungsamt.
''')
m('option.','''
mh_runners.team|First team|Erstes Team
mh_start.0|None|Keiner
mh_limit.off|No limit|Ohne Limit
mh_compass.live|Always on|Immer an
mh_compass.pulse|Every 30 s|Alle 30 s
mh_compass.click|Right-click|Rechtsklick
mh_respawn.0|Not at all|Gar nicht
mh_leash.off|Off|Aus
mh_level.easy|Easy|Leicht
mh_level.normal|Normal|Normal
mh_level.hard|Hard|Schwer
mh_kind.mixed|Mixed|Gemischt
mh_kind.blitzer|Speed cameras|Blitzer
mh_kind.kontrolleur|Ticket inspectors|Kontrolleure
mh_kind.hausmeister|Caretakers|Hausmeister
mh_kind.finanzamt|Tax office|Finanzamt
mh_kind.tuev|Inspection|TÜV
mh_kind.praktikant|Interns|Praktikanten
''')
m('wall.','''
manhunt_hint|One life, one dragon, and somebody behind you.|Ein Leben, ein Drache und jemand hinter dir.
manhunt_hint2|If you are alone, bots come instead.|Wenn du allein bist, kommen Bots.
manhunt_normal.1|The runner has to kill the dragon.|Der Runner muss den Drachen töten.
manhunt_normal.2|The hunters only have to catch him once.|Die Hunter müssen ihn nur einmal erwischen.
manhunt_normal.3|Hunters come back, the runner does not.|Hunter kommen wieder, der Runner nicht.
manhunt_normal.4|The compass always shows the way.|Der Kompass zeigt immer die Richtung.
manhunt_normal.5|In the Nether it only shows the portal.|Ist er im Nether, zeigt er nur das Portal.
manhunt_balanced.1|The same, but fairer for the runner.|Das Gleiche, nur fairer für den Runner.
manhunt_balanced.2|Two more hearts per hunter too many.|Zwei Herzen mehr pro Hunter zu viel.
manhunt_balanced.3|The compass only updates every 30 seconds.|Der Kompass meldet sich nur alle 30 Sekunden.
manhunt_balanced.4|Dead hunters wait for 20 seconds.|Tote Hunter warten 20 Sekunden.
manhunt_balanced.5|8 seconds of protection after a portal.|8 Sekunden Schutz nach jedem Portal.
''')
s('manhunt.bot.','''
blitzer|Speed Camera|Blitzer|A stone sword is enough. He is the first to come.|Ein Steinschwert reicht ihm. Er kommt als Erster.
kontrolleur|Ticket Inspector|Kontrolleur|Gets his iron together first. Then he wants to see your ticket.|Holt sich erst Eisen. Dann will er deinen Fahrschein sehen.
hausmeister|Caretaker|Hausmeister|Pockets full of stone. Builds after you, no matter where.|Taschen voller Steine. Baut dir überallhin nach.
finanzamt|Tax Office|Finanzamt|Empties every chest, comes late and comes in diamond.|Räumt jede Kiste leer, kommt spät und kommt in Diamant.
tuev|Inspection|TÜV|Shield first, plenty to eat, no mistakes.|Erst Schild, dann genug zu essen, keine Fehler.
praktikant|Intern|Praktikant|First day. Does his best.|Erster Tag. Gibt sein Bestes.
''')
m('manhunt.','''
bot_n|%1$s %2$s|%1$s %2$s
you_run|YOU RUN|DU RENNST
you_hunt|YOU HUNT|DU JAGST
goal_run|Kill the dragon. Do not die.|Töte den Drachen. Stirb nicht.
goal_hunt|Get the runner before the dragon is dead.|Erwisch den Runner, bevor der Drache tot ist.
goal_bots|Kill the dragon. The office is on its way.|Tötet den Drachen. Das Amt ist unterwegs.
role.run|You run|Du rennst
role.hunt|You hunt|Du jagst
role.watch|You are out|Du bist raus
ahead|Hunters start in %s|Hunter starten in %s
ahead_bots|Bots come in %s|Bots kommen in %s
wait|Back in %s s|Weiter in %s s
down|%s is down|%s liegt
caught|%s got caught|%s ist erwischt
is_out|One less.|Einer weniger.
lives_left|Lives left: %s|Leben übrig: %s
safe|Safe for %s seconds|%s Sekunden sicher
leash|You cannot get further away from the others.|Weiter weg von den anderen geht es nicht.
watch|Who do you want to see?|Zu wem willst du?
watch_keys|Number: jump there, again: see through their eyes · %s: all|Zahl: hinspringen, nochmal: durch ihre Augen sehen · %s: alle
watch_leave|%s: get out|%s: wieder raus
click_jump|Click to jump there|Klick: hinspringen
click_inside|Click to see through their eyes|Klick: durch ihre Augen sehen
nobody|Nobody is there right now.|Gerade ist niemand da.
star|%1$s, %2$s blocks|%1$s, %2$s Blöcke
far|%s blocks|%s Blöcke
compass|Compass: %s|Kompass: %s
compass.near|%s is close|%s ist ganz in der Nähe
compass.far|%1$s: about %2$s blocks|%1$s: ungefähr %2$s Blöcke
compass.away|%1$s is somewhere else: %2$s|%1$s ist woanders: %2$s
compass.click|Right-click to look for %s|Rechtsklick, um %s zu suchen
compass.wait|No sign of %s yet|Noch keine Spur von %s
compass.cooldown|Again in %s s|Wieder in %s s
alone_won|You got away!|Entkommen!
alone_lost|The office got you|Das Amt hat euch
end.runners|The runners win|Die Runner gewinnen
end.hunters|The hunters win|Die Hunter gewinnen
state.start|on the way to work|auf dem Weg zur Arbeit
state.away|not here|gerade nicht da
state.fight|FIGHTING|KÄMPFT
state.grave|gets his things back|holt seine Sachen zurück
state.portal|looks for the portal|sucht das Portal
state.hunt|HUNTING|JAGT
state.wood|chops wood|hackt Holz
state.tools|makes tools|baut Werkzeug
state.gear|makes gear|baut Ausrüstung
state.cobble|mines stone|baut Stein ab
state.iron|looks for iron|sucht Eisen
state.diamond|looks for diamonds|sucht Diamanten
state.flint|looks for flint|sucht Feuerstein
state.oven|waits for the furnace|wartet auf den Ofen
state.food|gets something to eat|holt was zu essen
state.water|gets water|holt Wasser
state.loot|picks things up|sammelt auf
state.chest|empties a chest|räumt eine Kiste aus
state.search|has a look around|schaut sich um
log.out|%s is out|%s ist raus
log.died|%s died|%s ist gestorben
log.killed|%2$s got %1$s|%2$s hat %1$s erwischt
log.dragon|The dragon is dead|Der Drache ist tot
log.bot_died|%s had an accident at work|%s hatte einen Arbeitsunfall
log.bot_killed|%2$s dealt with: %1$s|%2$s hat erledigt: %1$s
''')
s('award.','''
manhunt_catcher|Got You|Hab dich|Caught runners %s times|Hat %s Mal einen Runner erwischt
manhunt_fighter|Not So Fast|Nicht so schnell|Killed %s hunters|Hat %s Hunter erledigt
manhunt_office|Objection!|Einspruch!|Sent %s bots home|Hat %s Bots nach Hause geschickt
manhunt_bones|Regular Customer|Stammgast|Died %s times|Ist %s Mal gestorben
''')
# go: sets off, spot: sees somebody, die, win, share: throws a friend something, help: beats a beast off him, cover: steps back
m('manhunt.say.','''
blitzer.go|You were 4 km/h too fast.|Sie waren 4 km/h zu schnell.
blitzer.spot|Smile!|Bitte lächeln!
blitzer.die|The film was empty anyway.|War eh kein Film drin.
blitzer.win|The photo comes by mail.|Das Foto kommt per Post.
kontrolleur.go|Tickets, please!|Die Fahrscheine, bitte!
kontrolleur.spot|You there! Your ticket!|Sie da! Ihren Fahrschein!
kontrolleur.die|I will get out at the next stop.|Ich steig an der nächsten aus.
kontrolleur.win|That will be 60 emeralds.|Macht 60 Smaragde.
hausmeister.go|Who left the door open again?|Wer hat hier schon wieder die Tür offen gelassen?
hausmeister.spot|I just mopped there!|Da hab ich grad gewischt!
hausmeister.die|And who cleans that up now?|Und wer macht das jetzt weg?
hausmeister.win|Quiet hours are from 1 to 3.|Von 13 bis 15 Uhr ist Ruhe.
finanzamt.go|We found something in your records.|Uns ist da was aufgefallen.
finanzamt.spot|Did you declare those diamonds?|Haben Sie die Diamanten angegeben?
finanzamt.die|We will be back. Every year.|Wir kommen wieder. Jedes Jahr.
finanzamt.win|That covers the first instalment.|Das deckt die erste Rate.
tuev.go|Your sticker has expired.|Ihre Plakette ist abgelaufen.
tuev.spot|Stop! That armour is not approved!|Halt! Die Rüstung ist nicht zugelassen!
tuev.die|Major defects.|Erhebliche Mängel.
tuev.win|Failed.|Durchgefallen.
praktikant.go|Which way was it again?|Wo ging's noch mal lang?
praktikant.spot|Oh. Hello. Uhm. Stop?|Oh. Hallo. Ähm. Stehen bleiben?
praktikant.die|Do I still get my certificate?|Krieg ich trotzdem mein Zeugnis?
praktikant.win|Wait, that worked?|Moment, das hat geklappt?
blitzer.share|Company property. Sign here.|Dienstgerät. Hier unterschreiben.
blitzer.help|I got its number!|Das Kennzeichen hab ich!
blitzer.cover|Lens is cracked, take over!|Linse kaputt, übernimm mal!
kontrolleur.share|Here, on the house.|Hier, geht aufs Haus.
kontrolleur.help|Hey! Is that thing with you?|He! Gehört das Vieh zu Ihnen?
kontrolleur.cover|Shift change!|Schichtwechsel!
hausmeister.share|I want that back clean!|Aber sauber zurückgeben!
hausmeister.help|No pets in here!|Haustiere sind hier verboten!
hausmeister.cover|My back. You go.|Mein Rücken. Mach du mal.
finanzamt.share|That is tax deductible.|Das kannst du absetzen.
finanzamt.help|That one is not registered either!|Der ist auch nicht angemeldet!
finanzamt.cover|Please hold the line.|Bitte haben Sie einen Moment Geduld.
tuev.share|Tested and approved.|Geprüft und für gut befunden.
tuev.help|Safety hazard!|Sicherheitsrisiko!
tuev.cover|I need an inspection.|Ich muss kurz selbst in die Werkstatt.
praktikant.share|I made too many. Want one?|Hab zu viele gemacht. Magst du?
praktikant.help|I am coming! Slowly!|Ich komme! Langsam!
praktikant.cover|Lunch break!|Mittagspause!
''')
