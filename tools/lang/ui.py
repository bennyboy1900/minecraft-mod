L={}
def a(k,en,de): L[k]=(en,de)
def s(k,en,de,den,dde): a('lockout.setting.'+k,en,de); a('lockout.setting.'+k+'.desc',den,dde)
def o(k,**kw):
    for kk,v in kw.items(): a('lockout.option.%s.%s'%(k,kk.strip('_')),*v)
a('generator.lockout.lockout','Rambazamba','Rambazamba')
a('lockout.quick_start','Rambazamba','Rambazamba'); a('lockout.quick_start.desc','Create a world with the lobby for all modes. Your other worlds stay untouched.','Erstellt eine Welt mit der Lobby für alle Spielmodi. Deine anderen Welten bleiben unverändert.')
for k,en,de in [('lockout','Rambazamba','Rambazamba')]: a('key.category.lockout.'+k,en,de)
for k,en,de in [('board','Open board','Karte öffnen'),('loadout','Show loadout','Ausrüstung anzeigen'),('ability_1','Ability 1','Fähigkeit 1'),('ability_2','Ability 2','Fähigkeit 2'),('ability_3','Ability 3 or strategic bonus','Fähigkeit 3 oder strategischer Bonus'),('host_menu','Match menu','Spielmenü'),('narrator','Narrator on/off','Sprachausgabe (Narrator) an/aus')]: a('key.lockout.'+k,en,de)
for k,en,de in [('mode','Mode','Modus'),('teams','Teams','Teams'),('game','Game','Spiel'),('auction','Auction','Auktion'),('world','World','Welt'),('objectives','Tasks','Aufgaben'),('events','Random Events','Random Events')]: a('lockout.group.'+k,en,de)
M='lockout.mode.'
a('lockout.wall.variant','Played as','Gespielt als')
a(M+'lockout','LOCKOUT','LOCKOUT');a(M+'lockout.short','Win the race for the board','Das Rennen um die Karte')
a(M+'lockout.desc','Whoever finishes a task first locks its field for all others. Below you choose between auction and classic.','Wer eine Aufgabe zuerst schafft, sperrt das Feld für alle anderen. Danach wählst du Auktion oder Klassisch.')
a(M+'auction','Auction','Auktion');a(M+'auction.short','Bid handicaps, win perks','Handicaps bieten, Vorteile holen')
a(M+'auction.desc','Before the round, teams bid handicaps on powerful advantages. Then the race for the board begins.','Vor der Runde bieten Teams Handicaps auf starke Vorteile. Danach beginnt das Rennen um die Karte.')
a(M+'classic','Classic','Klassisch');a(M+'classic.short','Straight to the board','Direkt zur Karte')
a(M+'classic.desc','Everyone starts equal. Whoever finishes a task first locks its field for all others.','Alle starten gleich. Wer eine Aufgabe zuerst schafft, sperrt das Feld für alle anderen.')
a(M+'events','Random Events','Random Events');a(M+'events.short','Survive the chaos','Überlebe das Chaos')
a(M+'events.desc','Play through survival while a new event turns the world upside down every minute. Alone or together.','Spiele Survival durch, während jede Minute ein neues Event die Welt auf den Kopf stellt. Allein oder zusammen.')
s('mode','Mode','Modus','Which game is played.','Welches Spiel gespielt wird.')
s('preset','Preset','Vorlage','A set of matching settings.','Ein Satz passender Einstellungen.')
P='lockout.option.preset.'
for k,en,de,den,dde in [('quick','Quick','Schnell','3 × 3 board, 15 minutes, 3 auctions, easy tasks.','3 × 3 Felder, 15 Minuten, 3 Auktionen, leichte Aufgaben.'),
('standard','Standard','Standard','5 × 5 board, 35 minutes, 5 auctions.','5 × 5 Felder, 35 Minuten, 5 Auktionen.'),
('competitive','Competitive','Wettkampf','5 × 5 board, 45 minutes, 6 auctions, no special rounds.','5 × 5 Felder, 45 Minuten, 6 Auktionen, keine Sonderrunden.'),
('chaos','Chaos','Chaos','8 auctions with chaos handicaps and frequent special rounds.','8 Auktionen mit Chaos-Handicaps und vielen Sonderrunden.'),
('marathon','Marathon','Marathon','7 × 7 board, 90 minutes, 10 auctions, hard tasks.','7 × 7 Felder, 90 Minuten, 10 Auktionen, schwere Aufgaben.'),
('custom','Custom','Eigene','Your own mix. Chosen automatically when you change something.','Deine eigene Mischung. Wird automatisch gewählt, wenn du etwas änderst.')]:
    a(P+k,en,de); a(P+k+'.desc',den,dde)
s('team_size','Team size','Teamgröße','Largest number of players per team.','Größte Zahl an Spielern pro Team.'); o('team_size',free=('Any','Beliebig'))
s('test_bots','Test teams','Testteams','Empty teams that bid along, so you can try an auction alone.','Leere Teams, die mitbieten, damit du eine Auktion allein ausprobieren kannst.')
s('board_size','Board size','Kartengröße','Number of fields on the board.','Anzahl der Felder auf der Karte.')
s('time_limit','Time limit','Zeitlimit','Length of the survival round.','Länge der Survival-Runde.')
s('difficulty','Difficulty','Schwierigkeit','How hard the tasks on the board are.','Wie schwer die Aufgaben auf der Karte sind.'); o('difficulty',easy=('Easy','Leicht'),mixed=('Mixed','Gemischt'),hard=('Hard','Schwer'))
s('scoring','Scoring','Wertung','Fields counts every field once. Weighted gives more points for harder tasks.','Felder zählt jedes Feld einfach. Gewichtet gibt mehr Punkte für schwere Aufgaben.'); o('scoring',fields=('Fields','Felder'),weighted=('Weighted','Gewichtet'))
s('spawn_type','Start','Start','Where teams begin: same spot, nearby, far apart, or comparable areas.','Wo Teams beginnen: am selben Ort, nah, weit verteilt oder in vergleichbaren Gebieten.'); o('spawn_type',same=('Same spot','Gleicher Ort'),nearby=('Nearby','Nah'),spread=('Spread','Verteilt'),balanced=('Balanced','Fair'))
s('keep_inventory','Keep inventory','Inventar behalten','Players keep their items after dying.','Spieler behalten ihre Items nach dem Tod.')
s('pvp','PvP','PvP','Players can hurt each other.','Spieler können sich gegenseitig verletzen.')
s('world_border','World border','Weltgrenze','Limits the round to an area of this many blocks.','Begrenzt die Runde auf ein Gebiet mit so vielen Blöcken.'); o('world_border',off=('Off','Aus'))
s('sudden_death','Sudden death','Sudden Death','On a tie, one extra task decides the round.','Bei Gleichstand entscheidet eine Zusatzaufgabe.')
s('auctions','Auctions','Auktionen','Number of auctions before the round.','Anzahl der Auktionen vor der Runde.')
s('preview','Board preview','Kartenvorschau','How much of the board is visible during the auctions.','Wie viel der Karte während der Auktionen sichtbar ist.')
o('preview',full=('Visible','Sichtbar'),partial=('Partial','Teilweise'),progressive=('Step by step','Schrittweise'),hidden=('Hidden','Verdeckt'))
s('bid_time','Bid time','Gebotszeit','Bidding time per auction. Late bids add three seconds.','Bietzeit pro Auktion. Späte Gebote verlängern um drei Sekunden.')
s('reward_strength','Rewards','Vorteile','How strong the auctioned advantages are.','Wie stark die versteigerten Vorteile sind.'); o('reward_strength',low=('Low','Schwach'),normal=('Normal','Normal'),high=('High','Stark'))
s('handicap_strength','Handicaps','Handicaps','How much each bid step hurts.','Wie sehr jede Gebotsstufe schmerzt.'); o('handicap_strength',low=('Low','Mild'),normal=('Normal','Normal'),high=('High','Hart'))
s('max_wins','Win limit','Gewinnlimit','Largest number of auctions one team can win.','Wie viele Auktionen ein Team höchstens gewinnt.'); o('max_wins',auto=('Auto','Auto'))
s('special_auctions','Special rounds','Sonderrunden','Mystery, double, choice, sealed and wildcard auctions.','Rätsel-, Doppel-, Auswahl-, verdeckte und Joker-Auktionen.'); o('special_auctions',off=('Off','Aus'),rare=('Rare','Selten'),often=('Often','Oft'))
s('chaos_handicaps','Chaos handicaps','Chaos-Handicaps','Adds silly handicaps such as a chicken curse.','Fügt alberne Handicaps wie den Hühnerfluch hinzu.')
s('vision_effects','Vision effects','Sichteffekte','Allows handicaps that dim the view for a moment.','Erlaubt Handicaps, die kurz die Sicht verdunkeln.')
for k,en,de,den,dde in [('ability','Abilities','Fähigkeiten','Auctions special abilities.','Versteigert besondere Fähigkeiten.'),('kit','Kits','Kits','Auctions starter kits.','Versteigert Startausrüstung.'),('item','Items','Items','Auctions single strong items.','Versteigert einzelne starke Items.'),('strategic','Strategy','Strategie','Auctions bonuses that affect the board.','Versteigert Boni, die auf die Karte wirken.')]: s('reward_'+k,en,de,den,dde)
s('seed','Seed','Seed','A custom seed gives the same board, auctions and region again. Click to type one.','Ein eigener Seed ergibt dieselbe Karte, dieselben Auktionen und dieselbe Region. Klicke zum Eintippen.'); o('seed',random=('Random','Zufällig'))
s('start_time','Start time','Startzeit','Time of day when the round begins.','Tageszeit beim Rundenstart.'); o('start_time',day=('Morning','Morgen'),noon=('Noon','Mittag'),night=('Night','Nacht'))
s('weather','Weather','Wetter','Weather during the round.','Wetter während der Runde.'); o('weather',clear=('Clear','Klar'),rain=('Rain','Regen'),natural=('Changing','Wechselnd'))
s('nether','Nether','Nether','Allows the Nether and tasks that need it.','Erlaubt den Nether und Aufgaben dafür.')
s('end','End','Ende','Allows tasks that need the End.','Erlaubt Aufgaben, die das Ende brauchen.')
s('structures','Structures','Strukturen','Allows tasks that need structures.','Erlaubt Aufgaben, die Strukturen brauchen.')
s('rejoin_grace','Rejoin time','Rückkehrzeit','How long a place is kept for a player who lost the connection.','Wie lange der Platz eines Spielers ohne Verbindung frei bleibt.')
for k,en,de,den,dde in [('items','Items','Items','Collect certain items.','Bestimmte Items sammeln.'),('crafting','Crafting','Craften','Craft certain items.','Bestimmte Items herstellen.'),('combat','Combat','Kampf','Defeat mobs in certain ways.','Mobs auf bestimmte Art besiegen.'),('exploration','Explore','Erkunden','Find biomes, structures and heights.','Biome, Strukturen und Höhen finden.'),('movement','Movement','Bewegung','Run, swim, climb and ride.','Laufen, schwimmen, klettern und reiten.'),('special','Special','Spezial','Unusual tasks of all kinds.','Ungewöhnliche Aufgaben aller Art.'),('survival','Survival','Überleben','Lose hearts, take damage, die or stay unharmed.','Herzen verlieren, Schaden nehmen, sterben oder unverletzt bleiben.'),('nether','Nether','Nether','Tasks in the Nether.','Aufgaben im Nether.'),('animals','Animals','Tiere','Tame, breed and use animals.','Tiere zähmen, züchten und nutzen.'),('chaos','Chaos','Chaos','Tasks where things go wrong on purpose.','Aufgaben, bei denen absichtlich etwas schiefgeht.')]: s('cat_'+k,en,de,den,dde)
s('event_interval','Interval','Abstand','Time between two events.','Zeit zwischen zwei Events.')
s('event_intensity','Intensity','Intensität','How rough the events are. Only on calm they can never kill you.','Wie heftig die Events sind. Nur auf „Ruhig“ können sie dich nicht töten.'); o('event_intensity',calm=('Calm','Ruhig'),normal=('Normal','Normal'),wild=('Wild','Wild'))
s('event_goal','Goal','Ziel','Defeat the Ender Dragon, or play without an end.','Besiege den Enderdrachen oder spiele ohne Ende.'); o('event_goal',dragon=('Ender Dragon','Enderdrache'),endless=('Endless','Endlos'))
s('event_specials','Rare specials','Seltene Specials','Huge events that appear only now and then.','Riesige Events, die nur ab und zu erscheinen.'); o('event_specials',off=('Off','Aus'),rare=('Rare','Selten'),often=('Often','Oft'))
s('event_lives','Lives','Leben','Shared lives of the whole group.','Gemeinsame Leben der ganzen Gruppe.'); o('event_lives',endless=('Endless','Endlos'))
s('event_death_ends','Death ends the run','Tod beendet den Run','The run is over as soon as one player dies.','Der Run ist vorbei, sobald ein Spieler stirbt.')
s('event_camera','Camera events','Kamera-Events','Events that turn, tilt or tint the view.','Events, die die Sicht drehen, kippen oder färben.')
s('disease_time','Diseases: length','Krankheiten: Dauer','How long everybody is ill during the event “Diseases”.','Wie lange im Event „Krankheiten“ alle krank sind.')
s('disease_strength','Diseases: strength','Krankheiten: Stärke','How hard it hits. Random gives everybody a level of their own.','Wie heftig es einen erwischt. Bei „Zufall“ bekommt jeder eine eigene Stufe.'); o('disease_strength',random=('Random','Zufall'),mild=('Mild','Leicht'),medium=('Medium','Mittel'),severe=('Severe','Schwer'))
for k,en,de,den,dde in [('physics','Physics','Physik','Gravity, bounce, wind and friction change.','Schwerkraft, Sprungkraft, Wind und Reibung ändern sich.'),('body','Body','Körper','You shrink, grow or swap abilities.','Du schrumpfst, wächst oder veränderst dich.'),('mechanics','Mechanics','Mechanik','Mining, crafting and items follow new rules.','Abbauen, Craften und Items folgen neuen Regeln.'),('challenge','Challenges','Prüfungen','Short tests with a reward or a price.','Kurze Prüfungen mit Belohnung oder Preis.'),('world','World','Welt','The terrain, sky and weather come alive.','Gelände, Himmel und Wetter werden lebendig.'),('loot','Loot','Beute','Gifts, trades and golden moments.','Geschenke, Tauschgeschäfte und goldene Momente.'),('mobs','Mobs','Mobs','Animals and monsters behave differently.','Tiere und Monster verhalten sich anders.'),('multiplayer','Together','Gemeinsam','Events that need at least two players.','Events, die mindestens zwei Spieler brauchen.'),('rules','Rules','Regeln','A new rule applies for a while.','Für eine Weile gilt eine neue Regel.')]: s('ev_'+k,en,de,den,dde)
a('lockout.option.on','On','An');a('lockout.option.off','Off','Aus');a('lockout.option.minutes','%s min','%s Min.');a('lockout.option.seconds','%s s','%s s')
W='lockout.wall.'
for k,en,de in [('click_hint','Right click: next. Left click: previous.','Rechtsklick: weiter. Linksklick: zurück.'),('host_hint','Only the host can change this.','Nur der Host kann das ändern.'),('start','START MATCH','SPIEL STARTEN'),('start.desc','Starts the match for everyone in the lobby.','Startet das Spiel für alle in der Lobby.'),('ready','Ready?','Bereit?'),('is_ready','Ready','Bereit'),('ready.desc','Tells the host that you can begin.','Zeigt dem Host, dass du loslegen kannst.'),('players','%s players, %s ready','%s Spieler, %s bereit'),('board','Possible tasks','Mögliche Aufgaben'),('events_hint','All events and their categories','Alle Events und ihre Kategorien'),('events_hint2','are also on the preview wall.','findest du auch auf der Vorschauwand.')]: a(W+k,en,de)
for k,en,de in [('red','Red','Rot'),('blue','Blue','Blau'),('lime','Lime','Hellgrün'),('yellow','Yellow','Gelb'),('purple','Purple','Violett'),('orange','Orange','Orange'),('cyan','Cyan','Türkis'),('pink','Pink','Rosa'),('white','White','Weiß'),('green','Green','Grün'),('brown','Brown','Braun'),('light_blue','Sky','Hellblau'),('own','This is your team.','Das ist dein Team.'),('join','Click the glass block to join.','Klicke auf den Glasblock, um beizutreten.'),('count','%s players','%s Spieler')]: a('lockout.team.'+k,en,de)
for k,en,de,den,dde in [('shuffle','Shuffle teams','Teams mischen','Spreads all players randomly over the teams.','Verteilt alle Spieler zufällig auf die Teams.'),('spectate','Spectate','Zuschauen','Watch without taking part.','Zuschauen, ohne mitzuspielen.'),('team_name','Rename team','Team umbenennen','Gives your team its own name.','Gibt deinem Team einen eigenen Namen.'),('captain','Become captain','Captain werden','The captain places the bids of the team.','Der Captain gibt die Gebote des Teams ab.')]:
    a('lockout.tool.'+k,en,de);a('lockout.tool.'+k+'.desc',den,dde)
a('lockout.tool.hint','Click the glass block in front of a gate to join that team.','Klicke auf den Glasblock vor einem Tor, um dem Team beizutreten.')
for k,en,de in [('host_only','Only the host can do that.','Das kann nur der Host.'),('no_players','Nobody is on a team yet.','Noch niemand ist in einem Team.'),('too_few_tasks','Too few tasks fit these settings. Choose a smaller board, more time or more categories.','Zu wenige Aufgaben passen dazu. Wähle eine kleinere Karte, mehr Zeit oder mehr Kategorien.'),('team_full','This team is full.','Dieses Team ist voll.')]: a('lockout.error.'+k,en,de)
for k,en,de in [('common','Common','Gewöhnlich'),('rare','Rare','Selten'),('epic','Epic','Episch'),('legendary','Legendary','Legendär')]: a('lockout.rarity.'+k,en,de)
a('objective.lockout.obtain','Obtain: %s','Besorge: %s');a('objective.lockout.obtain_n','Obtain %s × %s','Besorge %s × %s')
a('objective.lockout.craft','Craft: %s','Stelle her: %s');a('objective.lockout.craft_n','Craft %s × %s','Stelle her: %s × %s')
a('objective.lockout.kill','Defeat: %s','Besiege: %s');a('objective.lockout.kill_n','Defeat %s × %s','Besiege %s × %s')
a('lockout.group.shares','Share of tasks','Anteil der Aufgaben')
a('lockout.wall.shares','How much of the board each kind of task gets. The other sliders move along, together they make 100%.','Welchen Anteil der Karte jede Aufgabenart bekommt. Die anderen Regler gehen mit, zusammen sind es immer 100 %.')
a('lockout.wall.shares_even','Click here: all kinds equally often.','Klick hierauf: alle Arten gleich oft.')
a('lockout.wall.slide_hint','Hold the mouse button and pull.','Maustaste halten und ziehen.')
a('lockout.board.close','Close (also with %s or Esc)','Schließen (auch mit %s oder Esc)')
a('lockout.events.details','%s: what the events do','%s: was die Events machen')
a('lockout.events.power.teleport','Teleport','Teleportieren')
a('lockout.events.power.slide','New slide','Neue Rutsche')
for id,en,de in [l.split('|') for l in '''earth_0|Wave of earth|Erdwelle
earth_1|Boulder|Brocken
earth_2|Pillar|Säule
earth_3|Wall|Mauer
air_0|Gust|Windstoß
air_1|Tornado|Tornado
air_2|Leap and glide|Sprung und gleiten
air_3|Wind shield|Windschild
water_0|Water whip|Wasserpeitsche
water_1|Ice spikes|Eisstacheln
water_2|Hold to surf|Halten zum Surfen
water_3|Healing bubble|Heilblase
fire_0|Fireball|Feuerball
fire_1|Lightning|Blitz
fire_2|Hold to fly|Halten zum Fliegen
fire_3|Ring of fire|Feuerring
spider_0|Combo|Combo
spider_1|Web: pull, tie together|Netz: ziehen, verkleben
spider_2|Hold to swing|Halten zum Schwingen
spider_3|Backflip|Rückwärtssalto
iron_0|Repulsor|Handstrahl
iron_1|Shoulder rockets|Schulterraketen
iron_2|Thrust|Schubstoß
iron_3|Close the armor|Panzerung zu
hulk_0|Fists|Fäuste
hulk_1|Throw a chunk|Brocken werfen
hulk_2|Hold for a giant leap|Halten für Riesensprung
hulk_3|Thunderclap|Donnerklatschen
flash_0|Hold to drum|Halten zum Trommeln
flash_1|Throw lightning|Blitzwurf
flash_2|Walk through walls|Durch Wände laufen
flash_3|Whirl|Wirbel
batman_0|Throwing blade|Wurfklinge
batman_belt0|Smoke bomb|Rauchbombe
batman_belt1|Sticky charge|Haftladung
batman_belt2|Bats|Fledermäuse
batman_2|Grapple|Greifhaken
batman_3|Counter|Konter
superman_0|Heavy punch|Schwerer Schlag
superman_1|Hold for heat vision|Halten für Hitzeblick
superman_2|Shock wave|Schallwelle
superman_3|Ice breath|Eisatem
ant_0|Combo|Combo
ant_1|Send the ants|Ameisen losschicken
ant_2|Leap|Sprung
ant_3|Tiny or giant|Winzig oder riesig
venom_0|Claws|Krallen
venom_1|Tentacles|Tentakel
venom_2|Hold for slime|Halten für Schleim
venom_3|Shield|Schild'''.split('\n')]: a('lockout.events.power.'+id,en,de)
for id,en,de in [l.split('|') for l in '''stuck|It\'s stuck. Hit it!|Er klemmt. Hau drauf!
price|It wants %s × %s|Er will %s × %s
two|Oh, two!|Oh, zwei!
works|There you go!|Geht doch!
free|A free one!|Eine geschenkt!
feed|%s more items to go. Hold something and click.|Noch %s Items. Nimm was in die Hand und klick.
count|%s of %s|%s von %s
no_spins|You\'ve used all your spins.|Du hast schon dreimal gedreht.
spins|Spins left: %s|Noch übrig: %s
field.diamonds|Three diamonds!|Drei Diamanten!
field.pearls|Ender pearls!|Enderperlen!
field.iron|Iron!|Eisen!
field.apple|Golden apples!|Goldene Äpfel!
field.steak|Steak for everyone. Well, for you.|Steak für alle. Also für dich.
field.heal|Full health!|Volle Herzen!
field.levels|Ten levels!|Zehn Level!
field.drinks|Cheers!|Prost!
field.speed|Sugar rush!|Zuckerschock!
field.wolves|Two new friends!|Zwei neue Freunde!
field.totem|A totem!|Ein Totem!
field.jackpot|JACKPOT!|JACKPOT!
field.rockets|Up and away!|Ab nach oben!
field.blaze|Blaze rods!|Lohenruten!
field.tnt|TNT. Run.|TNT. Lauf.
field.chickens|It\'s raining chickens!|Es regnet Hühner!
field.zombies|You\'ve got visitors.|Du hast Besuch.
field.creeper|Behind you.|Hinter dir.
field.lightning|Zap!|Zack!
field.launch|Bye!|Tschüss!
field.potato|A poisonous potato. Congratulations.|Eine giftige Kartoffel. Glückwunsch.
field.anvils|Look up.|Schau mal hoch.
field.hunger|All that luck makes you hungry.|So viel Glück macht hungrig.
field.cobwebs|Stuck!|Klebt!
field.half|Half a heart left.|Noch ein halbes Herz.
field.dark|Lights out!|Licht aus!'''.split('\n')]: a('lockout.machine.'+id,en,de)
a('entity.lockout.machine','Machine','Automat')
a('lockout.machine.name.vending','Vending Machine','Getränkeautomat')
a('lockout.machine.name.press','Trash Press','Müllpresse')
a('lockout.machine.name.wheel','Wheel of Fortune','Glücksrad')
a('lockout.machine.name.cube','Trash Cube','Müllwürfel')
a('lockout.events.power.lift','Lift, throw','Heben, werfen')
a('lockout.command.stopped','The match was stopped. Back to the lobby.','Das Spiel wurde beendet. Zurück in die Lobby.')
a('lockout.command.mic','The next microphone event asks for it again.','Beim nächsten Mikrofon-Event wird wieder gefragt.')
a('lockout.command.ended','The round ends with the current standing.','Die Runde endet mit dem aktuellen Stand.')
a('lockout.command.not_running','No round is running right now.','Gerade läuft keine Runde.')

# player management
P='lockout.players.'
a(P+'title','PLAYERS','SPIELER')
a(P+'hint','Click a colour to move a player into that team.','Klick auf eine Farbe, um einen Spieler in das Team zu setzen.')
a(P+'locked','Only the creator of the world and operators can use this screen.','Diese Tafel können nur der Ersteller der Welt und OPs bedienen.')
a(P+'move','Put %s into this team','%s in dieses Team setzen')
a(P+'spectator','Spectator','Zuschauer'); a(P+'spectate','Let %s watch','%s zuschauen lassen')
a(P+'op','OP','OP'); a(P+'creator','HOST','HOST')
a(P+'op.on','Take operator rights from %s','%s die OP-Rechte nehmen'); a(P+'op.off','Make %s an operator','%s zum OP machen')
a(P+'op.desc','Operators can change the settings wall, start the match and use commands.','OPs können die Einstellungswand bedienen, das Spiel starten und Befehle nutzen.')
a(P+'creator.desc','Created this world and always has all rights.','Hat diese Welt erstellt und immer alle Rechte.')
a(P+'creator_only','Only the creator of the world can hand out operator rights.','OP-Rechte vergibt nur der Ersteller der Welt.')
a(P+'page','%s / %s','%s / %s')
a(P+'now_op','%s made you an operator. You can now use the settings wall.','%s hat dich zum OP gemacht. Du kannst jetzt die Einstellungswand bedienen.')
a(P+'no_op','%s took your operator rights.','%s hat dir die OP-Rechte genommen.')
a(P+'to_team','%s moved you to %s','%s hat dich in %s gesetzt'); a(P+'to_spectator','%s made you a spectator','%s hat dich zum Zuschauer gemacht')
a(P+'codex','Reference book on the podium','Nachschlagewerk am Podest')
a(P+'codex.desc','Shows every quest, event, reward and ability. Switch it off if nobody should be spoiled.','Zeigt alle Quests, Events, Belohnungen und Fähigkeiten. Ausschalten, wenn sich niemand spoilern soll.')
a(P+'codex.all','For everyone','Für alle'); a(P+'codex.host','Only OPs','Nur für OPs')
a('lockout.codex.locked','Locked by the host, so that nobody gets spoiled.','Vom Host gesperrt, damit sich niemand spoilert.')
a('lockout.codex.sign.locked','Reference book locked','Nachschlagewerk gesperrt')
a('lockout.error.creator_only','Only the creator of the world can hand out operator rights.','OP-Rechte vergibt nur der Ersteller der Welt.')
a('lockout.error.own_rights','You cannot change these rights.','Diese Rechte lassen sich nicht ändern.')

# reference book on the showcase podium
X='lockout.codex.'
a(X+'title','Reference book','Nachschlagewerk'); a(X+'sign','BROWSE EVERYTHING','ALLES DURCHSTÖBERN')
a(X+'open','Click: all quests, auctions, abilities and events','Klick: alle Quests, Auktionen, Fähigkeiten und Events')
a(X+'search','Search','Suchen'); a(X+'all','All','Alle'); a(X+'count','Entries: %s','Einträge: %s'); a(X+'nothing','Nothing found','Nichts gefunden')
for k,en,de in [('quests','Quests','Quests'),('rewards','Auction rewards','Auktion: Vorteile'),('handicaps','Handicaps','Handicaps'),('events','Events','Events'),('abilities','Abilities','Fähigkeiten'),('shop','Shop','Laden'),('economy','Economy events','Wirtschaftsevents'),('force','Quests','Quests')]: a(X+k,en,de)
for k,en,de in [('physics','Physics','Physik'),('body','Body','Körper'),('mechanics','Mechanics','Spielmechanik'),('challenge','Challenges','Herausforderungen'),('world','World','Welt'),('loot','Loot','Beute'),('camera','Camera and view','Kamera und Sicht'),('mobs','Mobs','Mobs'),('multiplayer','Players together','Mitspieler'),('rules','Rules','Regeln'),('special','Special','Spezial')]: a(X+'event.'+k,en,de)
Q='lockout.queue.'
a(Q+'title','Event queue','Event-Warteschlange'); a(Q+'sort.newest','Newest first','Neueste zuerst'); a(Q+'sort.name','A to Z','A bis Z'); a(Q+'sort.kind','By type','Nach Art')
a(Q+'new','NEW','NEU'); a(Q+'deadly','DEADLY','TÖDLICH'); a(Q+'up_next','Coming up','Als Nächstes'); a(Q+'empty','Click an event to line it up.','Klick auf ein Event, um es einzureihen.')
a(Q+'random','After that it is random again.','Danach geht es zufällig weiter.'); a(Q+'secret','The others notice nothing. The events come at the usual time.','Die anderen merken nichts. Die Events kommen zur normalen Zeit.')
a(Q+'waiting','Not possible right now. It stays in the queue until it is.','Geht gerade nicht. Es bleibt drin, bis es passt.')
a(Q+'next_round','For the next round','Für die nächste Runde'); a(Q+'clear','Clear','Leeren'); a(Q+'up','Move up','Weiter nach vorne'); a(Q+'remove','Click: remove','Klick: entfernen')
a(Q+'wrong_mode','This only works with Random Events.','Das geht nur bei Random Events.')
a(X+'minutes','Takes about %s min','Dauert etwa %s Min.'); a(X+'lasts','Lasts %s','Dauert %s')
a(X+'bid','Bids from %s to %s','Gebote von %s bis %s'); a(X+'cap','At most %s in total','Zusammen höchstens %s')
a(X+'price','%s coins','%s Münzen'); a(X+'amount','Amount: %s','Menge: %s')
