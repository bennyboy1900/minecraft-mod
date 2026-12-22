L={}
def a(k,en,de): L['lockout.'+k]=(en,de)
def m(p,rows):
    for r in rows.strip().split('\n'):
        k,en,de=[x.strip() for x in r.split('|')]; a(p+k,en,de)
m('error.','''
no_uses|No uses left.|Keine Einsätze mehr übrig.
cooldown|Not ready yet.|Noch nicht bereit.
no_safe_spot|No safe spot there.|Dort ist kein sicherer Platz.
no_target|Nothing to aim at.|Kein Ziel in Reichweite.
only_falling|Only works while falling.|Geht nur im Fallen.
stand_first|Stand on the ground first.|Stell dich zuerst auf festen Boden.
cannot_pass|You cannot pass now.|Du kannst jetzt nicht passen.
pick_open|Pick an open field.|Wähle ein offenes Feld.
nothing_to_find|This task has no place to point to.|Zu dieser Aufgabe gibt es keinen Ort.
''')
m('refusal.','''
closed|Bidding is over.|Die Gebote sind geschlossen.
passed|You already passed.|Du hast schon gepasst.
leading|You already lead.|Du führst bereits.
too_low|The bid must be higher.|Das Gebot muss höher sein.
not_allowed|Not possible for your team.|Für dein Team nicht möglich.
already_sealed|Your sealed bid is placed.|Dein verdecktes Gebot liegt schon.
''')
m('ability.','''
frost_on|Frost Walker on|Frostwandler an
frost_off|Frost Walker off|Frostwandler aus
recall_set|Return point set|Rückkehrpunkt gesetzt
second_life|Second life used!|Zweites Leben verbraucht!
lava_warning|The crust breaks soon!|Die Kruste bricht gleich!
''')
m('handicap.','''
leap_high|Moon jumps!|Mondsprünge!
leap_low|Heavy legs!|Schwere Beine!
hot_feet|Keep moving!|Bleib in Bewegung!
darkness|Darkness falls|Dunkelheit fällt
''')
m('bounty.','''
shortened|Bounty paid: a handicap ends sooner|Kopfgeld: Ein Handicap endet früher
speed|Bounty paid: speed for a minute|Kopfgeld: eine Minute Tempo
''')
a('insider','%s: about %s blocks %s','%s: etwa %s Blöcke %s')
m('direction.','''
south|south|südlich
southwest|southwest|südwestlich
west|west|westlich
northwest|northwest|nordwestlich
north|north|nördlich
northeast|northeast|nordöstlich
east|east|östlich
southeast|southeast|südöstlich
''')
a('announce.minutes','%s minutes left','Noch %s Minuten')
a('command.no_match','No match is running here.','Hier läuft kein Spiel.')
a('command.not_now','Not possible in this phase.','In dieser Phase nicht möglich.')
L['item.lockout.locked_slot']=('Locked slot','Gesperrter Platz')
m('unit.','''
hearts|%s hearts|%s Herzen
seconds|%s seconds|%s Sekunden
percent|%s %%|%s %%
slots|%s slots|%s Plätze
food|%s hunger points|%s Hungerpunkte
level|level %s|Stufe %s
''')
m('unit_short.','''
hearts|-%s ❤|-%s ❤
seconds|%s s|%s s
percent|%s %%|%s %%
slots|-%s|-%s
food|-%s|-%s
level|Lv. %s|St. %s
''')
m('bid.','''
hearts_left|You would start with %s hearts|Du würdest mit %s Herzen starten
start_later|You would start %s s late|Du würdest %s s später starten
total_time|%s for %s in total|%s für insgesamt %s
total|%s: %s in total|%s: insgesamt %s
step|Bid %s|Gebot %s
or|or|oder
none|No bid yet|Noch kein Gebot
current|Current bid: %s · %s|Höchstes Gebot: %s · %s
sealed|Sealed round: nobody sees the bids|Verdeckte Runde: Niemand sieht die Gebote
you_lead|You are leading|Du führst
you_passed|You passed|Du hast gepasst
you_sealed|Your bid is in|Dein Gebot liegt vor
cannot|You cannot take part in this auction|Bei dieser Auktion kannst du nicht mitbieten
too_low|Must be higher than the current bid|Muss höher sein als das aktuelle Gebot
too_much|This would exceed the limit for this handicap|Damit wäre die Grenze für dieses Handicap überschritten
offer|Your offer: %s|Dein Gebot: %s
hints|Wheel or 1-9: choose   %s: bid   %s: next step   %s + bid: pass   %s: board   %s: loadouts|Mausrad oder 1-9: wählen   %s: bieten   %s: nächste Stufe   %s + bieten: passen   %s: Karte   %s: Ausrüstung
not_captain|Your captain places the bids. %s suggests the chosen step.|Dein Kapitän bietet. %s schlägt die gewählte Stufe vor.
suggestion|Suggestion from %s|Vorschlag von %s
''')
m('auction.','''
mystery|Mystery reward|Unbekannte Belohnung
mystery.desc|%s, %s. What it is, you learn after winning.|%s, %s. Was es ist, erfährst du nach dem Zuschlag.
choice_title|Choose one of three|Eine von dreien zur Wahl
unsold|No sale|Nicht verkauft
sold|Sold to %s!|Zuschlag für %s!
deciding|%s is choosing ...|%s wählt aus ...
price|for %s: %s|für %s: %s
intro|%s auctions. Bid handicaps, win perks.|%s Auktionen. Biete Handicaps, gewinne Vorteile.
number|AUCTION %s / %s|AUKTION %s / %s
per_team|Once per team|Einmal pro Team
per_player|One for every player of the team|Für jede Person im Team
pay|Paid with: %s|Bezahlt mit: %s
final_call|FINAL CALL|LETZTE GEBOTE
get_ready|Bidding starts in a moment|Gleich darf geboten werden
''')
m('format.','''
mystery|MYSTERY|GEHEIM
mystery.desc|Only kind and rarity are known|Nur Art und Seltenheit sind bekannt
double|DOUBLE|DOPPELT
double.desc|Two rewards, higher price|Zwei Belohnungen, höherer Preis
choice|CHOICE|WAHL
choice.desc|The winner picks one of three|Wer gewinnt, wählt eine von dreien
sealed|SEALED|VERDECKT
sealed.desc|One secret bid per team|Ein geheimes Gebot pro Team
wildcard|WILDCARD|JOKER
wildcard.desc|The winner chooses the handicap|Wer gewinnt, wählt das Handicap
final|FINALE|FINALE
final.desc|The strongest reward comes last|Die stärkste Belohnung kommt zuletzt
''')
m('kind.','''
ability|Ability|Fähigkeit
kit|Kit|Kit
item|Item|Gegenstand
strategic|Strategy|Strategie
''')
m('desk.','''
sealed|Bid is in|Gebot liegt vor
passed|PASSED|GEPASST
thinking|...|...
wins|Won: %s|Gewonnen: %s
''')
m('choice.','''
reward|Choose your reward|Wähle deine Belohnung
handicap|Choose your handicap|Wähle dein Handicap
hint|Wheel or 1-9: choose   %s: confirm   %s|Mausrad oder 1-9: wählen   %s: bestätigen   %s
''')
m('recap.','''
title|YOUR LOADOUT|DEINE AUSRÜSTUNG
nothing|No perks, no handicaps|Keine Vorteile, keine Handicaps
next|The board is next|Gleich kommt die Karte
''')
m('loadout.','''
title|LOADOUTS|AUSRÜSTUNG ALLER TEAMS
''')
m('board.','''
title|THE BOARD|DIE KARTE
none|There is no board yet.|Es gibt noch keine Karte.
or|or, for your team only:|oder, nur für dein Team:
claimed|Locked by %s (%s)|Gesperrt von %s (%s)
reserved|Reserved for %s, %s|Reserviert für %s, %s
covered|This field stays covered until the round begins.|Dieses Feld bleibt bis zum Rundenstart verdeckt.
hint|Hover a field for details. Click up to three open fields to pin them to your screen.|Zeige auf ein Feld für Details. Klicke bis zu drei offene Felder an, um sie dauerhaft zu sehen.
hint_preview|Hover a field for details.|Zeige auf ein Feld für Details.
pick|Now click a field|Klicke jetzt ein Feld an
requires|Needs:|Braucht:
''')
m('hud.','''
skip|%s: skip|%s: überspringen
compass|%s · about %s blocks|%s · etwa %s Blöcke
active|active, %s s|aktiv, %s s
spent|used up|aufgebraucht
key|[%s]|[%s]
key_uses|[%s]  %s left|[%s]  noch %s
limit|%s: %s|%s: %s
stamina|Stamina|Ausdauer
''')
m('claim.','''
own|FIELD CLAIMED|FELD GESICHERT
other|%s claimed|%s sichert
many|%s fields at once|%s Felder auf einmal
''')
m('special.','''
first|First field goes to %s|Das erste Feld geht an %s
lead|%s takes the lead|%s geht in Führung
streak|%s is on a roll: three fields in a minute|%s im Lauf: drei Felder in einer Minute
last_five|Only five fields left|Nur noch fünf Felder
match_point|Match point for %s|Matchball für %s
sudden_death|%s decides the round|%s entscheidet die Runde
sudden_death_begins|SUDDEN DEATH|SUDDEN DEATH
sudden_death_begins.desc|One extra field decides. Press the board key.|Ein Zusatzfeld entscheidet. Öffne die Karte.
''')
m('strategic.','''
reserved|%s reserves: %s|%s reserviert: %s
reroll|%s swaps a field: %s|%s tauscht ein Feld: %s
joker|Joker for %s: %s|Joker für %s: %s
bounty|Bounty for %s: %s|Kopfgeld für %s: %s
''')
m('countdown.','''
events|CHAOS!|CHAOS!
ready|Look around, you cannot move yet|Schau dich um, bewegen geht noch nicht
late|Your start delay is running|Deine Startverzögerung läuft
penalty|Death penalty|Todesstrafe läuft
''')
m('options','''
|Personal options|Eigene Optionen
.camera|Show camera|Kamera der Show
.camera.desc|How auctions and ceremony are filmed.|Wie Auktionen und Siegerehrung gefilmt werden.
.camera.cinematic|Cinematic|Filmisch
.camera.static|Static|Fest
.camera.first_person|First person|Eigene Sicht
.reduced_motion|Reduced motion|Weniger Bewegung
.reduced_motion.desc|No camera moves, no flashes, fewer particles.|Keine Kamerafahrten, keine Blitze, weniger Partikel.
.skip_intro|Skip intro|Einleitung überspringen
.skip_intro.desc|As the host, the opening flight is skipped automatically.|Als Host wird der Flug zu Beginn automatisch übersprungen.
.camera_events|Camera events|Kamera-Events
.camera_events.desc|Random Events may turn or tilt your view.|Random Events dürfen deine Sicht drehen oder kippen.
.mini_board|Mini board|Kleine Karte
.mini_board.desc|Shows the board in a corner while you play.|Zeigt die Karte im Spiel in einer Ecke.
.mini_board.off|Off|Aus
.mini_board.small|Small|Klein
.mini_board.large|Large|Groß
.mini_board_place|Mini board corner|Ecke der kleinen Karte
.mini_board_place.desc|Where the mini board is shown.|Wo die kleine Karte steht.
.mini_board_place.bottom_right|Bottom right|Unten rechts
.mini_board_place.bottom_left|Bottom left|Unten links
.mini_board_place.top_left|Top left|Oben links
.effect_volume|Effects volume|Lautstärke Effekte
.effect_volume.desc|Sounds of this mod.|Klänge dieser Mod.
.music_volume|Music volume|Lautstärke Musik
.music_volume.desc|Music in the lobby, the auctions and the ceremony.|Musik in Lobby, Auktion und Siegerehrung.
''')
m('host.','''
resume|Continue match|Spiel fortsetzen
skip|Skip this phase|Diese Phase überspringen
skip.desc|Works for intro, reveal, summary and board preview.|Geht bei Einleitung, Enthüllung, Übersicht und Kartenvorschau.
abort|Abort match|Spiel abbrechen
abort_sure|Really abort? Click again|Wirklich abbrechen? Nochmal klicken
''')
m('state.','''
lobby|In the lobby|In der Lobby
board_generation|Board is being drawn|Karte wird gezogen
board_preview|Board preview|Kartenvorschau
auction_intro|Auction intro|Einleitung der Auktion
auction_reveal|Reward reveal|Enthüllung der Belohnung
auction_bidding|Bidding|Gebote laufen
auction_result|Auction result|Ergebnis der Auktion
loadout_recap|Loadouts|Ausrüstung
world_preparation|World is being prepared|Welt wird vorbereitet
countdown|Countdown|Countdown
running|Round is running|Runde läuft
sudden_death|Sudden death|Sudden Death
finished|Round is over|Runde beendet
ceremony|Ceremony|Siegerehrung
reset|Back to the lobby|Zurück zur Lobby
''')
m('result.','''
title|Results|Ergebnis
draw|DRAW|UNENTSCHIEDEN
winner|%s WINS|%s GEWINNT
champion|WINNER|SIEG
overview|Overview|Übersicht
log|Timeline|Verlauf
loadouts|Loadouts|Ausrüstung
lead_changes|Lead changes: %s   Length: %s|Führungswechsel: %s   Dauer: %s
no_claims|Nobody claimed a field.|Niemand hat ein Feld gesichert.
first|first|erstes
last|last|letztes
fastest|fastest|schnellstes
auctions_won|Auctions won: %s|Gewonnene Auktionen: %s
wait_host|The host decides what comes next.|Der Host entscheidet, wie es weitergeht.
ceremony|Watch ceremony|Siegerehrung ansehen
rematch|Rematch|Revanche
rematch.desc|Same teams, settings and board, new place in the world.|Gleiche Teams, Einstellungen und Karte, neuer Ort in der Welt.
new_board|New board|Neue Karte
new_board.desc|Same teams and settings, new board.|Gleiche Teams und Einstellungen, neue Karte.
change_settings|Settings|Einstellungen
change_settings.desc|Back to the settings wall. Teams stay together.|Zurück zur Einstellungswand. Die Teams bleiben.
lobby|Lobby|Lobby
lobby.desc|Back to the lobby and dissolve the teams.|Zurück in die Lobby und Teams auflösen.
''')
m('stat.','''
fields|Fields|Felder
distance|Distance in blocks|Strecke in Blöcken
mined|Blocks mined|Abgebaute Blöcke
ores|Ores mined|Abgebaute Erze
kills|Mobs defeated|Besiegte Mobs
deaths|Deaths|Tode
abilities|Abilities used|Eingesetzte Fähigkeiten
biomes|Biomes visited|Besuchte Biome
''')
m('award.','''
gambler|Gambler|Zocker
gambler.desc|Won %s auctions.|%s Auktionen gewonnen.
speedrunner|Speedrunner|Speedrunner
speedrunner.desc|First field after %s seconds.|Erstes Feld nach %s Sekunden.
explorer|Explorer|Entdecker
explorer.desc|Visited %s biomes.|%s Biome besucht.
miner|Miner|Bergbau-Profi
miner.desc|Mined %s ores.|%s Erze abgebaut.
unlucky|Unlucky One|Pechvogel
unlucky.desc|Just missed %s fields.|%s Felder knapp verpasst.
comeback|Comeback|Comeback
comeback.desc|Made up %s points.|%s Punkte aufgeholt.
survivor|Survivor|Überlebt
survivor.desc|Never died with only %s hearts.|Mit nur %s Herzen nie gestorben.
''')
