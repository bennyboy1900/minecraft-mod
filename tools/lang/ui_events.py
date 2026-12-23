L={}
def e(rows):
    for r in rows.strip().split('\n'):
        id,n,nd,d,dd=[x.strip() for x in r.split('|')]
        L['event.lockout.'+id]=(n,nd); L['event.lockout.'+id+'.desc']=(d,dd)
def x(p,rows):
    for r in rows.strip().split('\n'):
        k,en,de=[y.strip() for y in r.split('|')]; L[p+k]=(en,de)
e('''
gravity_flip|Upside Down World|Kopfüber|Gravity turns around. You fall upwards and walk on ceilings, or on the sky itself.|Die Schwerkraft dreht sich um. Du fällst nach oben und läufst an der Decke oder auf dem Himmel.
moon|Moon Walk|Mondspaziergang|One small jump for you. A very high one.|Ein kleiner Sprung für dich. Ein sehr hoher.
jupiter|Greetings from Jupiter|Grüße vom Jupiter|You weigh a ton. Landing after a fall shakes the ground around you.|Du wiegst eine Tonne. Wenn du nach einem Fall landest, bebt der Boden.
bouncy|Rubber Soles|Gummisohlen|Everything bounces. The deeper the fall, the higher the way back.|Alles federt. Je tiefer der Fall, desto höher geht es zurück.
ice_rink|No Grip|Keine Haftung|The whole world is a rink. Run into mobs to send them flying.|Die ganze Welt ist eine Eisbahn. Rutsch in Mobs hinein und sie fliegen davon.
wind_storm|Storm Warning|Sturmwarnung|Gusts from changing directions. Listen for the whistle and hide behind something.|Böen aus wechselnder Richtung. Achte auf das Pfeifen und such dir Deckung.
gravity_pulse|Heartbeat of the Earth|Herzschlag der Erde|Three beats, then everything nearby takes off for a moment.|Drei Schläge, dann hebt alles in der Nähe kurz ab.
tilted_world|Slanted|Schieflage|The world is tipped to one side. Sneaking holds you in place.|Die Welt ist zur Seite gekippt. Schleichen hält dich fest.
recoil|Recoil|Rückstoß|Every punch throws you back. Punch the ground and it becomes a rocket jump.|Jeder Schlag schleudert dich zurück. Schlag auf den Boden und es wird ein Raketensprung.
balloon|Up and Away|Auf und davon|A balloon for everyone. Hold jump to rise, sneak to let go.|Ein Ballon für jeden. Springen halten zum Steigen, Schleichen zum Loslassen.
slow_motion|Slow Motion|Zeitlupe|The world runs at half speed. Time to think.|Die Welt läuft mit halber Geschwindigkeit. Zeit zum Nachdenken.
fast_forward|Fast Forward|Schnellvorlauf|Everything runs almost twice as fast. Everything.|Alles läuft fast doppelt so schnell. Wirklich alles.
tiny|Pocket Size|Taschenformat|You are as small as a mushroom. One block gaps are gates now.|Du bist so klein wie ein Pilz. Lücken von einem Block sind jetzt Tore.
giant|Giant Steps|Riesenschritte|Walk over walls and through trees. Your steps hurt monsters.|Lauf über Mauern und durch Bäume. Deine Schritte tun Monstern weh.
size_pulse|Breathing Body|Ziehharmonika|You grow and shrink without a break.|Du wächst und schrumpfst ohne Pause.
heart_hunger|Heart and Stomach|Herz und Magen|Damage eats your hunger bar first. Eating heals at once.|Schaden frisst zuerst deinen Hungerbalken. Essen heilt sofort.
mirror_controls|Crossed Wires|Verdrahtungsfehler|Forward is back, left is right.|Vorwärts ist rückwärts, links ist rechts.
hiccups|Hiccups|Schluckauf|You jump whether you want to or not. Sometimes something comes up.|Du hüpfst, ob du willst oder nicht. Manchmal kommt etwas mit hoch.
spider|Spider Blood|Spinnenblut|Walk up any wall. Whoever hits you is poisoned.|Lauf jede Wand hinauf. Wer dich trifft, wird vergiftet.
frog|Frog Legs|Froschschenkel|Hold sneak to load up, let go to leap.|Schleichen halten zum Aufladen, loslassen zum Springen.
ghost|Ghost Hour|Geisterstunde|Nobody sees you, nothing hits you. You cannot hit anyone either.|Niemand sieht dich, nichts trifft dich. Du triffst aber auch niemanden.
phoenix|Wings of Fire|Feuerflügel|Jump in the air to beat your wings, hold to glide. Monsters below catch fire, and one deadly hit lets you rise again.|Spring in der Luft für einen Flügelschlag, halte gedrückt zum Gleiten. Monster unter dir brennen, und ein tödlicher Treffer lässt dich auferstehen.
long_arms|Long Arms|Lange Arme|You reach 14 blocks further. What you mine flies to you.|Du greifst 14 Blöcke weiter. Was du abbaust, fliegt zu dir.
glass_bones|Glass Bones|Glasknochen|You deal four times the damage and take twice as much.|Du teilst vierfachen Schaden aus und steckst doppelten ein.
hotbar_shuffle|Pickpocket Shuffle|Slot-Salat|Your hotbar is shuffled every few seconds.|Deine Schnellleiste wird alle paar Sekunden gemischt.
silk_hands|Silk Hands|Seidenhände|Every block drops itself, and mining is twice as fast.|Jeder Block fällt als er selbst, und du baust doppelt so schnell ab.
jackpot_drops|Combo Mining|Combo-Abbau|Drops multiply. Keep mining quickly and the factor climbs.|Alles gibt mehr. Bau schnell weiter ab und der Faktor steigt.
wrong_drops|Wrong Delivery|Falsch geliefert|Every block drops something completely different.|Jeder Block gibt etwas völlig anderes.
butter_fingers|Butter World|Butterwelt|Almost everything breaks at a touch.|Fast alles zerfällt bei Berührung.
chain_reaction|Chain Reaction|Kettenreaktion|One block takes all connected ones of its kind along. Good for ores and trees.|Ein Block reißt alle verbundenen seiner Art mit. Gut für Erze und Bäume.
falling_world|Bad Structural Engineer|Pfusch am Bau|Whatever stands above a broken block comes down.|Was über einem abgebauten Block steht, kommt herunter.
rainbow_bridge|Rainbow Road|Regenbogenbrücke|A bridge grows under your feet. Sneak to drop through.|Unter deinen Füßen wächst eine Brücke. Schleichen lässt dich hindurch.
hot_hand|Hot Goods|Heiße Ware|What you hold heats up. Change the slot before you burn your fingers.|Was du hältst, wird heiß. Wechsle den Slot, bevor du dich verbrennst.
trapped_blocks|Surprise Inside|Mit Überraschung|Every block may hide something. Not everything is friendly.|In jedem Block kann etwas stecken. Nicht alles ist freundlich.
force_fists|Force Fists|Windfäuste|Your punches send out waves of air.|Deine Schläge schleudern Luftwellen.
blink|Blink|Blinzeln|Sneak to appear where you are looking.|Schleiche, um dort aufzutauchen, wo du hinschaust.
mlg|Water Bucket!|Wassereimer!|You are about to be thrown into the sky. Land in your own water.|Gleich fliegst du in den Himmel. Lande in deinem eigenen Wasser.
lava_floor|The Floor Is Lava|Der Boden ist Lava|Natural ground burns. Stand on wood, leaves or anything built.|Natürlicher Boden brennt. Stell dich auf Holz, Blätter oder Gebautes.
red_light|Red Light, Green Light|Rotes Licht, grünes Licht|On red nobody moves, not even the mouse. Every mistake hurts more than the last.|Bei Rot bewegt sich niemand, auch nicht die Maus. Jeder Fehler tut mehr weh als der letzte.
treasure_dash|Treasure Dash|Schatzsprint|A chest appeared nearby. Run before it is gone. Faster means better loot.|In der Nähe steht eine Truhe. Lauf, bevor sie verschwindet. Schneller heißt bessere Beute.
sky_parkour|Sky Stairs|Himmelstreppe|Jump to the golden platform at the top. Falling hurts little.|Spring bis zur goldenen Plattform ganz oben. Stürze tun kaum weh.
quiz|Quiz Master|Quizmaster|Choose your answer with hotbar slots 1 to 3.|Wähle deine Antwort mit den Slots 1 bis 3.
bounty|Wanted|Gesucht|A crowned enemy glows nearby. Defeat it and collect the reward.|In der Nähe leuchtet ein gekrönter Gegner. Besiege ihn und kassiere.
scavenger|Bring Me That|Bring mir das|Hold the item shown before the time is up. The first one gets more.|Halte den gezeigten Gegenstand in der Hand, bevor die Zeit abläuft. Wer zuerst kommt, kriegt mehr.
silence|Shhh|Pssst|Something is listening. Sneak, and do not mine or jump.|Etwas lauscht. Schleiche, bau nicht ab und spring nicht.
laser_rope|Laser Rope|Laserseil|Stay in the circle and jump over the beam. It gets faster.|Bleib im Kreis und spring über den Strahl. Er wird schneller.
frozen_ground|Cold Feet|Kalte Füße|Ice spreads from under your feet. Water freezes, mobs go stiff.|Unter deinen Füßen breitet sich Eis aus. Wasser gefriert, Mobs erstarren.
meteor_shower|Meteor Shower|Meteoritenschauer|Watch the red circles. What lands there is hot and valuable.|Achte auf die roten Kreise. Was dort einschlägt, ist heiß und wertvoll.
flower_steps|Spring in Your Step|Frühlingsgefühle|Flowers grow behind you, and you heal while you walk.|Hinter dir wachsen Blumen, und du heilst beim Laufen.
acid_rain|Acid Rain|Saurer Regen|Get under a roof. A helmet helps, but not for long.|Stell dich unter. Ein Helm hilft, aber nicht lange.
dense_fog|Dense Fog|Dichter Nebel|You can hardly see your hand. Not every sound is real.|Du siehst kaum die Hand vor Augen. Nicht jedes Geräusch ist echt.
time_lapse|Time Lapse|Zeitraffer|Days fly past, plants and animals grow in seconds.|Tage rasen vorbei, Pflanzen und Tiere wachsen in Sekunden.
beanstalk|Beanstalk|Bohnenranke|A beanstalk shoots up next to you. Something waits at the top.|Neben dir schießt eine Ranke empor. Oben wartet etwas.
fish_rain|Fish of the Day|Fang des Tages|It is raining fish.|Es regnet Fische.
earthquake|Earthquake|Erdbeben|The ground heaves. Blocks jump out of it.|Der Boden bäumt sich auf. Blöcke springen heraus.
eclipse|Solar Eclipse|Sonnenfinsternis|Night falls in broad daylight. What comes out of it carries gifts.|Am helllichten Tag wird es Nacht. Was daraus kriecht, trägt Geschenke.
aurora|Northern Lights|Polarlichter|The sky dances. You heal, monsters forget you, stardust falls.|Der Himmel tanzt. Du heilst, Monster vergessen dich, Sternenstaub fällt.
geysers|Geysers|Geysire|Where it bubbles, it will burst. A free lift, if you like.|Wo es blubbert, bricht es gleich aus. Wer will, fährt mit.
xray_floor|Glass Floor|Gläserner Boden|The ground turns transparent. See caves and ores below.|Der Boden wird durchsichtig. Sieh Höhlen und Erze unter dir.
ore_bloom|Ore Bloom|Erzblüte|Ores sprout from the walls around you.|Aus den Wänden um dich herum sprießen Erze.
disco_floor|Disco Fever|Disco-Fieber|When the beat stops, stand on the colour shown.|Wenn der Beat stoppt, steh auf der gezeigten Farbe.
airdrop|Airdrop|Luftfracht|A supply crate is coming down. You are not the only ones who see it.|Eine Vorratskiste schwebt herab. Ihr seid nicht die Einzigen, die sie sehen.
black_market|Black Market|Schwarzmarkt|A masked trader with odd prices. Gone in a minute.|Ein maskierter Händler mit seltsamen Preisen. In einer Minute ist er weg.
slot_machine|One-Armed Bandit|Einarmiger Bandit|Three free spins. Three TNT are not a prize.|Drei Freispiele. Dreimal TNT ist kein Gewinn.
presents|Unwrapping|Bescherung|Presents all around. Most of them mean well.|Ringsum liegen Geschenke. Die meisten meinen es gut.
midas|Midas Touch|Midas|Everything you mine or kill turns to gold. So does your food.|Alles, was du abbaust oder besiegst, wird zu Gold. Dein Essen auch.
enchant_fairy|Fairy Dust|Feenstaub|Hold the item you want enchanted. The fairy decides on the spell.|Halte, was verzaubert werden soll. Den Zauber sucht die Fee aus.
master_smith|Master Smith|Meisterschmied|Blow by blow, all your gear is repaired.|Schlag für Schlag wird deine ganze Ausrüstung repariert.
xp_fountain|Fountain of Knowledge|Quell des Wissens|Experience is bubbling out of the ground nearby.|In der Nähe sprudelt Erfahrung aus dem Boden.
devils_pact|A Tempting Offer|Teufelspakt|Great loot for almost all your health. Nobody forces you.|Große Beute für fast dein ganzes Leben. Niemand zwingt dich.
magnet|Magnetic|Magnetisch|Items and experience fly to you. So does anyone in armour.|Gegenstände und Erfahrung fliegen zu dir. Alles in Rüstung auch.
drunk|Sweet Dizziness|Süßer Schwindel|Everything sways, your legs too. At least it hurts less.|Alles schwankt, deine Beine auch. Dafür tut es weniger weh.
upside_down|Handstand|Handstand|Only the picture is upside down. Your feet are where they always were.|Nur das Bild steht kopf. Deine Füße sind, wo sie immer waren.
director|Director's Cut|Regieanweisung|You are being filmed. The hero takes half the damage.|Du wirst gefilmt. Der Held nimmt nur halben Schaden.
old_movie|Silent Film|Stummfilm|The year is 1921.|Wir schreiben das Jahr 1921.
eight_bit|8 Bit|8 Bit|As if there were not enough blocks already.|Als gäbe es hier nicht schon genug Klötze.
vertigo|Vertigo|Höhenangst|The world stretches and comes closer again.|Die Welt dehnt sich und rückt wieder näher.
keyhole|Through the Keyhole|Durchs Schlüsselloch|You only see what fits through.|Du siehst nur, was hindurchpasst.
mirror_world|Mirror World|Spiegelwelt|You are looking into a mirror. Left is right.|Du blickst in einen Spiegel. Links ist rechts.
comic|Comic Strip|Comicheft|Ink, dots and bold colours.|Tusche, Rasterpunkte und satte Farben.
chicken_army|Chicken Army|Hühnerarmee|A dozen chickens with helmets fight for you.|Ein Dutzend Hühner mit Helm kämpft für dich.
mob_scale|Wrong Measurements|Maßstabsfehler|Mobs are tiny or huge. The big ones carry more.|Mobs sind winzig oder riesig. Die großen haben mehr dabei.
cavalry|Cavalry|Kavallerie|The fastest horse you have ever ridden. Ride down monsters.|Das schnellste Pferd, das du je geritten hast. Reite Monster einfach um.
truce|Flower Power|Flower-Power|Monsters dance with flowers. The first one to strike ends it.|Monster tanzen mit Blumen. Wer zuerst zuschlägt, beendet es.
creeper_party|Surprise Party|Überraschungsparty|These creepers bring confetti. Let them come close.|Diese Creeper bringen Konfetti. Lass sie ruhig heran.
statue|Do Not Blink|Nicht blinzeln|It only moves when nobody is looking.|Sie bewegt sich nur, wenn niemand hinsieht.
bodyguard|Bodyguard|Leibwächter|A golem follows you and takes the hits.|Ein Golem folgt dir und fängt Treffer ab.
parachute|Farm Delivery|Bauernhof frei Haus|Animals are coming down on parachutes. You may keep them.|Tiere schweben an Fallschirmen herab. Ihr dürft sie behalten.
hunters|Bounty Hunters|Kopfgeldjäger|Someone put a price on your head. Defeat them all and it is yours.|Jemand hat ein Kopfgeld auf dich ausgesetzt. Besiege alle und es gehört dir.
chameleon|Chameleons|Chamäleons|Monsters are invisible. Watch for footprints and red eyes.|Monster sind unsichtbar. Achte auf Fußspuren und rote Augen.
thief|Stop the Thief|Haltet den Dieb|A fox has taken something of yours. Catch it for a bonus.|Ein Fuchs hat dir etwas geklaut. Fang ihn und du bekommst mehr zurück.
swap|Musical Chairs|Bäumchen wechsle dich|Every few seconds everyone changes places.|Alle paar Sekunden tauscht ihr die Plätze.
tether|Roped Together|Seilschaft|One rope connects you all. Close together you are faster.|Ein Seil verbindet euch alle. Dicht beieinander seid ihr schneller.
hot_potato|Hot Potato|Heiße Kartoffel|Touch someone to pass it on before it goes off.|Berühre jemanden, um sie weiterzugeben, bevor sie hochgeht.
shared_health|One Heart|Ein Herz|You share all damage. Food heals everyone.|Ihr teilt jeden Schaden. Essen heilt alle.
crown|Protect the Crown|Schützt die Krone|One of you wears it and every monster wants it. Keep them alive.|Eine Person trägt sie, und jedes Monster will sie haben. Haltet sie am Leben.
together|Body Heat|Körperwärme|Together you heal. Alone you freeze.|Zusammen heilt ihr. Allein friert ihr.
race|Race|Wettrennen|First to the light wins. The others still get something.|Wer zuerst am Licht ist, gewinnt. Die anderen gehen nicht leer aus.
assemble|Gathering|Versammlung|Everyone to the bell before the time is up.|Alle zur Glocke, bevor die Zeit abläuft.
jump_tax|Jump Tax|Sprungsteuer|Every jump costs experience, later health. Not jumping pays off.|Jeder Sprung kostet Erfahrung, später Leben. Wer nicht springt, wird belohnt.
keep_moving|Keep Moving|Immer in Bewegung|Standing still heats up your soles. Do not let them explode.|Stillstehen macht die Sohlen heiß. Lass sie nicht hochgehen.
karma|Karma|Karma|Hurt the peaceful and it comes back. Fight monsters or feed animals to heal.|Wer Friedliche verletzt, spürt es selbst. Monster besiegen und Tiere füttern heilt.
only_forward|Only Forward|Nur vorwärts|There is no way back, and none to the side.|Es gibt kein Zurück und kein Zur-Seite.
vampire|Night Creature|Nachtgestalt|Hits give you life, sunlight takes it. A hat helps.|Treffer schenken dir Leben, Sonnenlicht nimmt es. Ein Hut hilft.
cursed_slot|Cursed Slot|Verfluchter Slot|One hotbar slot bites. The curse keeps moving.|Ein Slot der Schnellleiste beißt. Der Fluch wandert weiter.
opposite_day|Opposite Day|Verkehrte Welt|Damage heals you. Food hurts. Peaceful mobs grow stronger when hit.|Schaden heilt dich. Essen tut weh. Schläge heilen friedliche Mobs.
ufo|First Contact|Erster Kontakt|They are only here for the cows. Mostly.|Sie sind nur wegen der Kühe hier. Meistens.
black_hole|Black Hole|Schwarzes Loch|Get under a roof or hold on by sneaking. It gives everything back in the end.|Such ein Dach oder halte dich schleichend fest. Am Ende gibt es alles zurück.
titan|Footsteps of the Titan|Schritte des Titanen|Something enormous is passing by. Do not stand where it steps.|Etwas Gewaltiges geht vorüber. Steh nicht dort, wo es hintritt.
kaiju_chicken|Chickzilla|Huhnzilla|It is hungry, clumsy and lays exploding eggs. Hit it to drive it off.|Es ist hungrig, tollpatschig und legt explosive Eier. Schlag zu, um es zu vertreiben.
sky_island|Island in the Sky|Insel im Himmel|A short holiday above the clouds. Take what is in the chests.|Ein kurzer Urlaub über den Wolken. Nehmt mit, was in den Truhen liegt.
shadow|Your Shadow|Dein Schatten|It walks where you walked three seconds ago. Do not let it touch you.|Er geht, wo du vor drei Sekunden warst. Lass dich nicht berühren.
''')
x('event.lockout.','''
phoenix.risen|Risen from the ashes!|Aus der Asche auferstanden!
jackpot_drops.factor|x%s|x%s
midas.food|Gold is hard to chew.|Gold kaut sich schlecht.
enchant_fairy.nothing|Nothing to enchant in your hand. Here is something else.|Nichts Verzauberbares in der Hand. Hier ist etwas anderes.
truce.broken|The truce is over!|Der Frieden ist vorbei!
thief.back|The fox had second thoughts. Your items are back.|Der Fuchs hat es sich überlegt. Deine Sachen sind zurück.
thief.name|Sticky Paws|Langpfote
hot_potato.yours|You have it! Touch someone!|Du hast sie! Berühre jemanden!
race.place|Place %s!|Platz %s!
jump_tax.paid|Jump tax paid: %s|Sprungsteuer bezahlt: %s
ufo.probe|Thank you for taking part in our study.|Danke für die Teilnahme an unserer Studie.
black_market.name|A Friend of a Friend|Ein Freund eines Freundes
creeper_party.guest|Party Guest|Partygast
bodyguard.name|Bodyguard of %s|Leibwächter von %s
kaiju_chicken.name|Chickzilla|Huhnzilla
hunters.role0|The Captain|Der Hauptmann
hunters.role1|The Marksman|Der Scharfschütze
hunters.role2|The Tracker|Der Fährtenleser
bounty.name0|Grim Gerald|Grimmiger Gerald
bounty.name1|Lady Rust|Lady Rost
bounty.name2|The Accountant|Der Buchhalter
bounty.name3|Two-Teeth Tilda|Zweizahn-Tilda
bounty.name4|Baron Bonk|Baron Bumms
bounty.name5|Silent Horst|Stiller Horst
bounty.name6|The Tax Collector|Der Steuereintreiber
bounty.name7|Uncle Doom|Onkel Unheil
red_light.stop|FREEZE!|STOPP!
red_light.go|GO!|LAUF!
disco_floor.stand|STAND ON THIS|HIER DRAUF
scavenger.bring|Hold this|Halte das
slot_machine.key|Press %s to spin|Drücke %s zum Drehen
devils_pact.key|Hold %s to sign|Halte %s, um zu unterschreiben
old_movie.title0|Meanwhile, in a wild land ...|Derweil, in einem wilden Land ...
old_movie.title1|Our hero suspects nothing.|Unser Held ahnt nichts Böses.
old_movie.title2|What was that sound?|Was war das für ein Geräusch?
old_movie.title3|To be continued.|Fortsetzung folgt.
quiz.right|Correct!|Richtig!
quiz.wrong|Wrong!|Falsch!
''')
q=[('How many planks does a boat need?','Wie viele Bretter braucht ein Boot?',('5','6','4')),
('Which mob is afraid of cats?','Welcher Mob hat Angst vor Katzen?',('Creeper',)*2,('Zombie',)*2,('Skeleton','Skelett')),
('What do you need to craft an Eye of Ender?','Woraus entsteht ein Enderauge?',('Ender pearl and blaze powder','Enderperle und Lohenstaub'),('Ender pearl and glowstone','Enderperle und Leuchtstein'),('Ender pearl and gold','Enderperle und Gold')),
('How many eyes fill an End portal at most?','Wie viele Augen passen höchstens in ein Endportal?',('12','10','16')),
('Which tool do you need for obsidian?','Womit baut man Obsidian ab?',('Diamond pickaxe','Diamantspitzhacke'),('Iron pickaxe','Eisenspitzhacke'),('Golden pickaxe','Goldspitzhacke')),
('What do Piglins love?','Was lieben Piglins?',('Gold',)*2,('Diamonds','Diamanten'),('Emeralds','Smaragde')),
('What makes sponges dry again?','Was macht Schwämme wieder trocken?',('A furnace','Ein Ofen'),('A cauldron','Ein Kessel'),('Sand','Sand')),
('Which animal scares Phantoms away?','Welches Tier vertreibt Phantome?',('Cat','Katze'),('Wolf','Wolf'),('Parrot','Papagei')),
('How many slots does a single chest have?','Wie viele Plätze hat eine einzelne Truhe?',('27','36','54')),
('What does a Creeper struck by lightning become?','Was wird aus einem Creeper nach einem Blitzschlag?',('A charged Creeper','Ein geladener Creeper'),('A Witch','Eine Hexe'),('Dust','Staub')),
('What do villagers trade with?','Womit handeln Dorfbewohner?',('Emeralds','Smaragde'),('Gold ingots','Goldbarren'),('Diamonds','Diamanten')),
('Which food tames wolves?','Womit zähmt man Wölfe?',('Bones','Knochen'),('Beef','Rindfleisch'),('Fish','Fisch')),
('How long is a full Minecraft day?','Wie lang ist ein ganzer Minecraft-Tag?',('20 minutes','20 Minuten'),('10 minutes','10 Minuten'),('30 minutes','30 Minuten')),
('What do you throw to find a stronghold?','Was wirft man, um eine Festung zu finden?',('Eye of Ender','Enderauge'),('Ender pearl','Enderperle'),('Snowball','Schneeball')),
('How far does redstone carry a signal?','Wie weit trägt Redstone ein Signal?',('15 blocks','15 Blöcke'),('12 blocks','12 Blöcke'),('16 blocks','16 Blöcke')),
('What does milk do?','Was bewirkt Milch?',('Removes effects','Entfernt Effekte'),('Heals 5 hearts','Heilt 5 Herzen'),('Gives speed','Macht schneller')),
('Where do Blazes live?','Wo leben Lohen?',('Nether fortress','Netherfestung'),('Bastion','Bastion'),('End city','Endstadt')),
('How many gold blocks does a notch apple cost?','Wie bekommt man einen verzauberten goldenen Apfel?',('None, only by finding it','Nur durch Finden'),('8 blocks and an apple','8 Goldblöcke und ein Apfel'),('By trading','Durch Handel')),
('What happens when you sleep in the Nether?','Was passiert, wenn man im Nether schläft?',('The bed explodes','Das Bett explodiert'),('Morning comes','Es wird Morgen'),('Nothing','Nichts')),
('Which mob drops gunpowder?','Welcher Mob lässt Schwarzpulver fallen?',('Creeper','Creeper'),('Husk','Wüstenzombie'),('Enderman','Enderman')),
('What does an iron golem need besides iron?','Was braucht ein Eisengolem außer Eisen?',('A carved pumpkin','Einen geschnitzten Kürbis'),('A heart of the sea','Ein Herz des Meeres'),('Redstone','Redstone')),
('Which colour are lapis ores?','Welche Farbe hat Lapislazuli?',('Blue','Blau'),('Violet','Violett'),('Green','Grün')),
('What must you not do with an Enderman?','Was sollte man bei einem Enderman lassen?',('Look at him','Ihn ansehen'),('Give him blocks','Ihm Blöcke geben'),('Stand in the rain','Im Regen stehen')),
('What does a Totem of Undying need to work?','Wie wirkt ein Totem der Unsterblichkeit?',('Hold it in a hand','In einer Hand halten'),('Wear it on the head','Auf dem Kopf tragen'),('Eat it','Aufessen'))]
for i,t in enumerate(q):
    L[f'event.lockout.quiz.q{i}']=(t[0],t[1])
    a=t[2] if len(t)==3 else None
    for k in range(3): L[f'event.lockout.quiz.q{i}.{k}']=(a[k],a[k]) if a else (t[2+k][0],t[2+k][1])
L['event.lockout.quiz.q17']=('How do you get an enchanted golden apple?',L['event.lockout.quiz.q17'][1])
x('lockout.events.','''
next|Next event|Nächstes Event
warning|Get ready!|Mach dich bereit!
distance|%s blocks away|%s Blöcke entfernt
success|Well done!|Geschafft!
failed|Not this time.|Diesmal nicht.
rare|RARE EVENT|SELTENES EVENT
won|THE DRAGON HAS FALLEN|DER DRACHE IST GEFALLEN
survived|RUN COMPLETE|DURCHLAUF BEENDET
lost|NO LIVES LEFT|KEINE LEBEN MEHR
count|%s events survived in %s|%s Events in %s überlebt
stat.passed|Events mastered|Events gemeistert
''')
L['lockout.host.end_run']=('End the run','Durchlauf beenden')
L['lockout.host.end_run.desc']=('Finishes the run for everyone and shows the result.','Beendet den Durchlauf für alle und zeigt das Ergebnis.')

e('''
bodycam|Bodycam|Bodycam|You see the world through a camera on your chest. Everything is on record.|Du siehst die Welt durch eine Kamera an deiner Brust. Alles wird aufgezeichnet.
google_maps|Map Service|Kartendienst|You are a dot on a map now. Forward is always up.|Du bist jetzt ein Punkt auf der Karte. Vorwärts ist immer oben.
top_down|Bird's Eye|Vogelperspektive|You see yourself from straight above.|Du siehst dich senkrecht von oben.
third_person|Third Person Only|Nur dritte Person|First person is out of order.|Die Ich-Perspektive ist außer Betrieb.
delayed_vision|Delayed Vision|Verzögerte Sicht|Your eyes are one second behind. Your body is not.|Deine Augen hängen eine Sekunde hinterher. Dein Körper nicht.
tunnel_vision|Tunnel Vision|Tunnelblick|Only a small circle in the middle stays visible.|Nur ein kleiner Kreis in der Mitte bleibt sichtbar.
flat_world|No Depth|Keine Tiefe|Light, shadow and haze are gone. Good luck judging distances.|Licht, Schatten und Dunst sind weg. Viel Glück beim Abschätzen.
dynamic_zoom|Zoom by Speed|Tempo-Zoom|Stand still and you see far. Run and the view tears open.|Im Stehen siehst du weit, beim Rennen reißt der Blick auf.
portal_gun|Portal Gun|Portalkanone|Two portals, one way through. Speed is kept, only the direction changes.|Zwei Portale, ein Weg. Dein Tempo bleibt, nur die Richtung ändert sich.
multi_jump|Multi Jump|Mehrfachsprung|Jump in the air, as often as you like. Falling does not hurt.|Spring in der Luft, so oft du willst. Fallen tut nicht weh.
random_enchants|Wild Magic|Wilde Magie|Everything you wear and hold gets random enchantments. The usual rules do not count.|Alles, was du trägst und hältst, wird zufällig verzaubert. Die üblichen Regeln gelten nicht.
inventory_upgrade|Tool Upgrade|Werkzeug-Upgrade|All your tools get one material better. Forever.|Alle deine Werkzeuge werden ein Material besser. Für immer.
random_durability|Wear Roulette|Verschleiß-Roulette|Good as new or one last hit? Every tool gets a random durability.|Wie neu oder ein letzter Schlag? Jedes Werkzeug bekommt eine zufällige Haltbarkeit.
time_stop|Time Stop|Zeitstopp|Mobs, arrows, water: everything stands still. Except you.|Mobs, Pfeile, Wasser: alles steht still. Nur du nicht.
time_rewind|Rewind|Zurückspulen|The last 15 seconds run backwards, with you in them.|Die letzten 15 Sekunden laufen rückwärts, mit dir mittendrin.
waterdrop|Waterdrop|Waterdrop|150 blocks up. One random item in your hand can save you.|150 Blöcke nach oben. Ein zufälliges Item in deiner Hand kann dich retten.
fruit_ninja|Fruit Ninja|Fruit Ninja|Slice what flies past with the mouse. Every TNT costs you a heart for the rest of the run.|Zerschneide mit der Maus, was vorbeifliegt. Jedes TNT kostet dich ein Herz für den Rest des Runs.
chunk_shuffle|Chunk Shuffle|Chunk-Mischer|The chunks around you change places, with everything in them.|Die Chunks um dich herum tauschen ihre Plätze, mit allem, was darin ist.
chunk_delete|Chunk Delete|Chunk-Löschung|This chunk will be gone in 15 seconds, bedrock included. Get out!|Dieser Chunk ist in 15 Sekunden weg, samt Bedrock. Raus hier!
anvil_rain|Anvil Rain|Ambossregen|Look up, watch for the dark marks and keep moving.|Schau nach oben, achte auf dunkle Flecken und bleib in Bewegung.
tnt_snake|TNT Snake|TNT-Schlange|You leave a trail of lit TNT. Do not stop, do not turn back.|Du ziehst eine Spur aus gezündetem TNT hinter dir her. Nicht stehen bleiben, nicht umkehren.
healing_rain|Healing Rain|Heilender Regen|Full health for everyone, and a warm rain that keeps it that way.|Volle Herzen für alle und ein warmer Regen, der es dabei belässt.
fireworks|Fireworks Party|Feuerwerksparty|A colourful show lights up the sky. A few rockets are for you.|Eine bunte Show erhellt den Himmel. Ein paar Raketen sind für dich.
total_darkness|Total Darkness|Totale Finsternis|You see nothing. Something breathes, and it is coming closer.|Du siehst nichts. Etwas atmet, und es kommt näher.
web_trap|Web Trap|Netzfalle|Cobwebs all around you. Cut your way out or wait.|Spinnennetze rund um dich. Schneide dich frei oder warte.
chicken_rain|Chickenpocalypse|Hühnerapokalypse|Chickens are falling from the sky. Nobody knows why.|Hühner fallen vom Himmel. Niemand weiß, warum.
food_drop|Food Drop|Essenslieferung|Hot meals from above. Catch them.|Warme Mahlzeiten von oben. Fang sie auf.
xp_rain|XP Rain|XP-Regen|Experience is raining down. Run through it.|Es regnet Erfahrung. Lauf hindurch.
lucky_minute|Lucky Minute|Glücksminute|Luck II. Blocks may drop double, and monsters may carry gifts.|Glück II. Blöcke droppen manchmal doppelt, und Monster tragen manchmal Geschenke.
speed_boost|Speed Boost|Tempo-Schub|Speed II for 30 seconds.|Schnelligkeit II für 30 Sekunden.
sonic|Sonic Speed|Überschall|Ridiculously fast. Run monsters over, mind the trees.|Lächerlich schnell. Renn Monster um und pass auf Bäume auf.
super_jump|Feather Leap|Federsprung|Jump Boost V up, slow falling down.|Sprungkraft V nach oben, sanfter Fall nach unten.
mystery_potion|Mystery Potion|Geheimnisvoller Trank|Nobody read the label, but it is something good.|Niemand hat das Etikett gelesen, aber es ist etwas Gutes.
sudden_hunger|Sudden Hunger|Plötzlicher Hunger|Your stomach is almost empty. Eat something.|Dein Magen ist fast leer. Iss etwas.
levitation|Drifting Off|Schwerelos|Your body forgets its weight, in waves.|Dein Körper vergisst in Wellen, dass er etwas wiegt.
frozen|Frozen!|Eingefroren!|You are stuck in a block of ice. Break it or wait until it melts.|Du steckst in einem Eisblock. Zerschlag ihn oder warte, bis er schmilzt.
zombie_swarm|Zombie Swarm|Zombieschwarm|Five zombies for each of you, straight out of the ground. Beat them all for a reward.|Fünf Zombies für jeden, direkt aus dem Boden. Besiege alle für eine Belohnung.
inventory_swap|Inventory Swap|Inventartausch|Your complete inventory now belongs to someone else, and theirs to you.|Dein komplettes Inventar gehört jetzt jemand anderem, und du bekommst ein fremdes.
body_swap|Body Swap|Körpertausch|You steer someone else. Someone else steers you.|Du steuerst jemand anderen. Jemand anderes steuert dich.
mouse_swap|Mouse Swap|Maustausch|Your mouse turns another player's head.|Deine Maus dreht den Kopf eines anderen Spielers.
shared_damage|Shared Pain|Geteiltes Leid|Whatever hurts one of you hurts all of you, in full.|Was einem von euch wehtut, tut allen weh, und zwar voll.
player_magnet|Player Magnet|Spielermagnet|You are pulled towards each other without a break.|Ihr werdet ununterbrochen zueinander gezogen.
player_repulsion|Player Repulsion|Abstoßung|Keep your distance. Whoever comes close is flung away.|Haltet Abstand. Wer sich nähert, wird weggeschleudert.
random_pov|Friend Cam|Freundeskamera|You see through the eyes of a friend, but you still walk yourself.|Du siehst durch die Augen eines Freundes, läufst aber selbst.
teleport_chaos|Teleport Chaos|Teleport-Chaos|All of you land on the same spot, somewhere nearby.|Ihr landet alle an derselben Stelle, irgendwo in der Nähe.
snail|The Snail|Die Schnecke|It is slow. It always knows where you are. If it touches you, you die. It never leaves.|Sie ist langsam. Sie weiß immer, wo du bist. Berührt sie dich, stirbst du. Sie geht nie wieder.
''')
x('event.lockout.','''
snail.followed|The snail has followed you.|Die Schnecke ist dir gefolgt.
snail.elsewhere|other world|andere Welt
portal_gun.keys|%s blue portal, %s orange portal|%s blaues Portal, %s oranges Portal
portal_gun.no_place|No room for a portal here|Hier passt kein Portal hin
portal_gun.full|No free slot for the portal gun|Kein freier Platz für die Portalkanone
random_enchants.done|Something wild has happened to your gear|Mit deiner Ausrüstung ist etwas Wildes passiert
random_enchants.nothing|Nothing here that could be enchanted|Hier gibt es nichts zu verzaubern
inventory_upgrade.done|Your tools are better now|Deine Werkzeuge sind jetzt besser
inventory_upgrade.nothing|No tool to improve|Kein Werkzeug zum Verbessern
random_durability.done|New durability for every tool|Neue Haltbarkeit für jedes Werkzeug
random_durability.nothing|You have no tools|Du hast keine Werkzeuge
inventory_swap.from|You now have the inventory of %s|Du hast jetzt das Inventar von %s
body_swap.whose|You are steering %s|Du steuerst %s
random_pov.whose|You see what %s sees|Du siehst, was %s sieht
waterdrop.item|Your way out: %s|Deine Rettung: %s
fruit_ninja.cut|sliced|zerschnitten
fruit_ninja.boom|One heart less|Ein Herz weniger
shared_damage.by|That was %s|Das war %s
time_rewind.label|REWIND|REWIND
google_maps.search|%s near me|%s in meiner Nähe
mystery_potion.got|It was %s!|Es war %s!
''')
x('','''
item.lockout.portal_gun|Portal Gun|Portalkanone
death.attack.lockout.snail|%1$s was caught by the snail|%1$s wurde von der Schnecke eingeholt
death.attack.lockout.snail.player|%1$s was caught by the snail|%1$s wurde von der Schnecke eingeholt
''')
L['lockout.hud.paused']=('ROUND PAUSED','RUNDE PAUSIERT')
L['lockout.hud.paused.host']=('Everybody back? %s continues the round.','Alle wieder da? %s setzt die Runde fort.')
L['lockout.hud.paused.wait']=('The host continues it as soon as everybody is back.','Der Host setzt sie fort, sobald alle wieder da sind.')

e('''
simon|Simon Says|Simon sagt|Do what Simon says, but only if Simon really says so.|Tu, was Simon sagt. Aber nur, wenn Simon es wirklich sagt.
speed_limit|Speed Trap|Blitzermarathon|Watch the signs and your speed. Every photo costs hearts and a point.|Achte auf die Schilder und dein Tempo. Jedes Foto kostet Herzen und einen Punkt.
piano|Floor Piano|Bodenklavier|Step or jump on the glowing key. Play the whole tune for a big reward.|Tritt oder spring auf die leuchtende Taste. Für das ganze Lied gibt es viel.
shell_game|Shell Game|Hütchenspiel|Keep your eyes on the pearl, then choose with slots 1 to 3.|Lass die Perle nicht aus den Augen und wähle mit den Slots 1 bis 3.
bomb|Bomb Squad|Bombenkommando|Read the hint, choose a wire with slots 1 to 3 and cut it by sneaking.|Lies den Hinweis, wähle ein Kabel mit den Slots 1 bis 3 und schneide es mit Schleichen durch.
minefield|Minefield|Minenfeld|Mines are hidden around you. The beeping tells how close. Sneak next to one to defuse it.|Um dich herum liegen Minen. Das Piepen verrät, wie nah. Schleiche neben einer, um sie zu entschärfen.
red_button|Do Not Press|Nicht drücken|There is a big red button. Please leave it alone.|Hier steht ein großer roter Knopf. Lass ihn bitte in Ruhe.
fake_news|Breaking News|Eilmeldung|Something terrible is about to happen. Or is it?|Gleich passiert etwas Schreckliches. Oder doch nicht?
snowball|Snowball Effect|Schneeballeffekt|Roll your ball and watch it grow. Sneak to let it go.|Roll deine Kugel und sieh zu, wie sie wächst. Schleichen lässt sie los.
disguise|I Am a Block|Ich bin ein Block|Stand still and nobody knows you exist. The first hit from hiding does four times the damage.|Steh still und niemand weiß, dass es dich gibt. Schläge aus dem Versteck machen vierfachen Schaden.
chicken_hat|Chicken on Board|Huhn an Bord|A chicken sits on your head. It breaks your falls, warns you and lays things.|Auf deinem Kopf sitzt ein Huhn. Es bremst deinen Fall, warnt dich und legt Dinge.
telekinesis|Telekinesis|Telekinese|Hold sneak to lift what you are looking at. Punch to throw it.|Halte Schleichen, um zu heben, was du ansiehst. Schlag zu, um es zu werfen.
web_swing|Web Swinger|Netzschwinger|Punch towards something far away and a line pulls you there. Animals are pulled to you.|Schlag in Richtung von etwas Entferntem und ein Faden zieht dich hin. Tiere zieht er zu dir.
thunder_hands|Thunder Hands|Donnerhände|Every punch calls down lightning. Do not let your hands overheat.|Jeder Schlag ruft einen Blitz. Lass deine Hände nicht überhitzen.
home_run|Home Run|Homerun|Whoever you hit flies. Far. Over 25 metres there is a prize.|Wen du triffst, der fliegt. Weit. Ab 25 Metern gibt es einen Preis.
narrator|The Narrator|Der Erzähler|Somebody comments on everything you do.|Jemand kommentiert alles, was du tust.
missing_textures|Texture Not Found|Textur nicht gefunden|The world seems to have lost some files.|Der Welt fehlen offenbar ein paar Dateien.
pig_boss|Final Boss|Endgegner|A creature of legend awakens. It oinks.|Ein Wesen aus alten Legenden erwacht. Es grunzt.
pet_creeper|Bernd|Bernd|This is Bernd. He explodes for you, not at you. You can pet him.|Das ist Bernd. Er explodiert für dich, nicht an dir. Du kannst ihn streicheln.
talking_mobs|They Can Talk|Sie können sprechen|The animals have opinions. Some even know where the ores are.|Die Tiere haben Meinungen. Manche wissen sogar, wo Erze liegen.
hydra|Hydra|Hydra|Defeat one monster and two smaller ones rise. The smallest carry loot.|Besiegst du ein Monster, stehen zwei kleinere auf. Die kleinsten tragen Beute.
pinata|Piñata|Piñata|Hit it until it bursts. It will not hold still.|Schlag zu, bis sie platzt. Stillhalten wird sie nicht.
falling_moon|The Moon Is Falling|Der Mond fällt|Stand in the pillars of light to charge them. Three of four must shine before the moon is here.|Stell dich in die Lichtsäulen, um sie aufzuladen. Drei von vier müssen leuchten, bevor der Mond da ist.
orbital|?|?|?|?
ghost_train|Ghost Train|Geisterzug|When rails of light appear, get off them. The last train brings presents.|Wenn Schienen aus Licht erscheinen, geh runter davon. Der letzte Zug bringt Geschenke.
''')
x('event.lockout.','''
red_light.wait|CAREFUL ...|ACHTUNG ...
phoenix.key|Press %s in the air to beat your wings|%s in der Luft drücken: Flügelschlag
snowball.key|Walk to grow it, %s to let go|Laufen macht sie größer, %s lässt sie los
telekinesis.key|Hold %1$s to lift, %2$s to throw|%1$s halten zum Heben, %2$s zum Werfen
web_swing.key|%s to shoot a line|%s schießt einen Faden
simon.says|Simon says:|Simon sagt:
simon.jump|Jump!|Spring!
simon.sneak|Sneak!|Schleich!
simon.punch|Punch!|Schlag zu!
simon.up|Look up!|Schau nach oben!
simon.down|Look down!|Schau nach unten!
simon.spin|Turn around once!|Dreh dich einmal!
simon.freeze|Do not move!|Nicht bewegen!
simon.good|Good!|Gut gemacht!
simon.bad|Caught!|Erwischt!
simon.slow|Too slow!|Zu langsam!
simon.trick|Simon did not say that!|Das hat Simon nicht gesagt!
speed_limit.fine|%s km/h too fast|%s km/h zu schnell
speed_limit.points|Points in Flensburg: %s|Punkte in Flensburg: %s
piano.hint|Step on the glowing key|Tritt auf die leuchtende Taste
shell_game.watch|Watch the pearl!|Merk dir die Perle!
shell_game.choose|Where is it?|Wo ist sie?
shell_game.right|Correct!|Richtig!
shell_game.wrong|Wrong!|Falsch!
shell_game.guest|Wrong shell|Falsches Hütchen
bomb.keys|1 to 3 to choose, %s to cut|1 bis 3 zum Wählen, %s zum Schneiden
bomb.safe|Defused!|Entschärft!
bomb.boom|Boom.|Bumm.
bomb.color.red|red|Rot
bomb.color.blue|blue|Blau
bomb.color.green|green|Grün
bomb.color.yellow|yellow|Gelb
bomb.color.white|white|Weiß
bomb.clue.not|Whatever you do: not %1$s. And certainly not %2$s.|Was auch immer du tust: nicht %1$s. Und schon gar nicht %2$s.
bomb.clue.liar|Exactly ONE label tells the truth. Which wire is the right one?|Genau EIN Schild sagt die Wahrheit. Welches Kabel ist das richtige?
bomb.clue.labels|ALL labels are lying. Which wire is the right one?|ALLE Schilder lügen. Welches Kabel ist das richtige?
bomb.clue.beside.left|The right wire is directly above %1$s.|Das richtige Kabel liegt direkt über %1$s.
bomb.clue.beside.right|The right wire is directly below %1$s.|Das richtige Kabel liegt direkt unter %1$s.
bomb.clue.riddle.red|The right wire has the colour of a poppy.|Das richtige Kabel hat die Farbe einer Mohnblume.
bomb.clue.riddle.blue|The right wire has the colour of lapis lazuli.|Das richtige Kabel hat die Farbe von Lapislazuli.
bomb.clue.riddle.green|The right wire has the colour of a creeper.|Das richtige Kabel hat die Farbe eines Creepers.
bomb.clue.riddle.yellow|The right wire has the colour of a dandelion.|Das richtige Kabel hat die Farbe eines Löwenzahns.
bomb.clue.riddle.white|The right wire has the colour of a skeleton.|Das richtige Kabel hat die Farbe eines Skeletts.
bomb.label.me|It is me|Ich bin es
bomb.label.not_me|It is not me|Ich bin es nicht
bomb.label.not|It is not %s|%s ist es nicht
bomb.label.that|It is %s|Es ist %s
minefield.far|All quiet|Alles ruhig
minefield.near|Something is there|Da ist etwas
minefield.close|STOP! Sneak!|HALT! Schleichen!
minefield.working|Defusing ...|Wird entschärft ...
minefield.defused|Defused: %s of %s|Entschärft: %s von %s
red_button.sign|DO NOT PRESS|NICHT DRÜCKEN
red_button.line0|Psst. Hey, you.|Pssst. Hey, du.
red_button.line1|Just once. Nobody will know.|Nur einmal. Merkt doch keiner.
red_button.line2|I am soft and warm.|Ich bin ganz weich und warm.
red_button.line3|What could possibly happen?|Was soll schon passieren?
red_button.line4|Diamonds. Maybe. Probably.|Diamanten. Vielleicht. Bestimmt.
red_button.line5|Everybody else would do it.|Alle anderen würden es tun.
red_button.line6|Fine. I did not want it anyway.|Na gut. Wollte ich sowieso nicht.
red_button.line7|PLEASE!|BITTE!
red_button.result0|%s pressed it. Elevator going up!|%s hat gedrückt. Der Aufzug fährt nach oben!
red_button.result1|%s pressed it. You ordered chickens?|%s hat gedrückt. Hier sind die bestellten Hühner!
red_button.result2|%s pressed it. Jackpot!|%s hat gedrückt. Jackpot!
red_button.result3|%s pressed it. That was the light switch.|%s hat gedrückt. Das war der Lichtschalter.
red_button.result4|%s pressed it. We did say so.|%s hat gedrückt. Wir hatten es ja gesagt.
red_button.result5|%s pressed it. Nothing happens. How embarrassing.|%s hat gedrückt. Nichts passiert. Wie peinlich.
red_button.respect|Nobody pressed it. Respect!|Niemand hat gedrückt. Respekt!
fake_news.t0|The End Is Near|Das Ende ist nah
fake_news.d0|In a few seconds everything explodes. Really everything.|In wenigen Sekunden explodiert alles. Wirklich alles.
fake_news.t1|100 Creepers|100 Creeper
fake_news.d1|A hundred creepers have been spotted. All of them are looking at you.|Hundert Creeper wurden gesichtet. Alle schauen dich an.
fake_news.t2|Inventory Tax|Inventarsteuer
fake_news.d2|Your whole inventory will be deleted now. Thank you for your understanding.|Dein gesamtes Inventar wird jetzt gelöscht. Danke für dein Verständnis.
fake_news.t3|Double Wither|Doppelter Wither
fake_news.d3|Two withers are on their way. They are in a bad mood.|Zwei Wither sind unterwegs. Sie haben schlechte Laune.
fake_news.fooled|Fooled You!|Reingefallen!
fake_news.fooled.desc|Nothing happens. There is cake.|Es passiert nichts. Es gibt Kuchen.
disguise.ambush|Nobody expected the block!|Damit hat niemand gerechnet!
thunder_hands.hot|Hot, hot, hot!|Heiß, heiß, heiß!
home_run.best|Best shot: %s m|Bester Schlag: %s m
home_run.meters|%s m|%s m
home_run.record|%s m, record!|%s m, Rekord!
narrator.who|NARRATOR|ERZÄHLER
narrator.start0|And so began a minute that nobody would ever talk about again.|Und so begann eine Minute, über die nie wieder jemand sprechen sollte.
narrator.start1|This is our hero. We had no other one.|Das ist unser Held. Wir hatten keinen anderen.
narrator.start2|Once upon a time there was somebody with a plan. This is not about that person.|Es war einmal jemand mit einem Plan. Um diese Person geht es hier nicht.
narrator.end0|That was it. You may stop pretending to be busy now.|Das war es. Du kannst jetzt aufhören, beschäftigt zu tun.
narrator.end1|I have seen enough. To be honest, more than enough.|Ich habe genug gesehen. Ehrlich gesagt mehr als genug.
narrator.end2|To be continued. Unfortunately.|Fortsetzung folgt. Leider.
narrator.punch0|A blow into empty air. The air did not see it coming.|Ein Schlag ins Leere. Die Luft war nicht darauf vorbereitet.
narrator.punch1|Violence is not a solution. But it makes a nice sound.|Gewalt ist keine Lösung. Klingt aber gut.
narrator.punch2|The arm works. We will tick that off.|Der Arm funktioniert. Das haken wir ab.
narrator.idle0|Somebody is standing there. Deep in thought. Or frozen.|Da steht jemand. Tief in Gedanken. Oder abgestürzt.
narrator.idle1|We interrupt this silence for more silence.|Wir unterbrechen diese Stille für noch mehr Stille.
narrator.idle2|At this very moment a snail overtakes our hero.|In diesem Moment wird unser Held von einer Schnecke überholt.
narrator.sneak0|Very stealthy. Everybody can see it.|Sehr unauffällig. Alle können es sehen.
narrator.sneak1|Knees bent, back straight. Physiotherapists are delighted.|Knie gebeugt, Rücken gerade. Die Physiotherapie ist begeistert.
narrator.sneak2|Sneaking. As if that had ever helped.|Schleichen. Als hätte das jemals geholfen.
narrator.fall0|Down is also a direction.|Unten ist auch eine Richtung.
narrator.fall1|A short but beautiful flight.|Ein kurzer, aber schöner Flug.
narrator.fall2|Gravity sends its regards.|Die Schwerkraft lässt grüßen.
narrator.sky0|Looking for help from above. Nobody answers.|Ein Blick nach oben, auf der Suche nach Hilfe. Niemand antwortet.
narrator.sky1|Yes, that is the sky. It has been there all along.|Ja, das ist der Himmel. Der war die ganze Zeit da.
narrator.sky2|Even I do not know what is supposed to be up there.|Nicht einmal ich weiß, was da oben sein soll.
narrator.run0|Running. Where to? Nobody knows.|Es wird gerannt. Wohin? Das weiß niemand.
narrator.run1|Look at that speed. Almost as fast as a pig.|Was für ein Tempo. Fast so schnell wie ein Schwein.
narrator.run2|Running away from problems is a kind of sport too.|Vor Problemen wegzulaufen ist auch Sport.
narrator.swim0|Wet. Our hero is now officially wet.|Nass. Unser Held ist jetzt offiziell nass.
narrator.swim1|A dolphin would weep.|Ein Delfin würde weinen.
narrator.swim2|Swimming badges can be handed in at the counter.|Das Seepferdchen gibt es vorne an der Kasse.
narrator.hurt0|Ouch. I felt that all the way up here.|Aua. Das habe ich bis hier oben gespürt.
narrator.hurt1|That was avoidable. I only mention it.|Das wäre vermeidbar gewesen. Ich sage es nur.
narrator.hurt2|Hearts are overrated anyway.|Herzen werden sowieso überbewertet.
narrator.kill0|It had a family. A small one, but still.|Es hatte eine Familie. Eine kleine, aber immerhin.
narrator.kill1|Another name that will not be in the credits.|Noch ein Name, der nicht im Abspann steht.
narrator.kill2|And silence returned. A rather guilty silence.|Und es kehrte Ruhe ein. Eine ziemlich schuldige Ruhe.
narrator.eat0|Five star kitchen. Out of the pocket.|Sterneküche. Direkt aus der Hosentasche.
narrator.eat1|Chew, please. We are being watched.|Kauen, bitte. Wir werden beobachtet.
narrator.eat2|Food. The highlight of this story so far.|Essen. Der bisherige Höhepunkt dieser Geschichte.
narrator.mine0|That block stood there for a thousand years. Well.|Tausend Jahre stand dieser Block dort. Nun ja.
narrator.mine1|With great care a hole is made where there was none.|Mit viel Liebe entsteht ein Loch, wo vorher keines war.
narrator.mine2|Property damage. I am writing everything down.|Sachbeschädigung. Ich schreibe alles mit.
pig_boss.boss|Schnitzel, Lord of the Pasture|Schnitzel, Herrscher der Weide
pig_boss.angry|Schnitzel, Seriously Offended|Schnitzel, ernsthaft beleidigt
pig_boss.phase|Now it is personal!|Jetzt wird es persönlich!
pig_boss.won|Schnitzel has been served!|Schnitzel ist angerichtet!
pig_boss.bored|Schnitzel lost interest and went home.|Schnitzel hat das Interesse verloren und geht nach Hause.
pet_creeper.name|Bernd|Bernd
pet_creeper.boom0|Bernd did that for you.|Das hat Bernd für dich getan.
pet_creeper.boom1|Good Bernd!|Braver Bernd!
pet_creeper.boom2|Bernd needed that.|Das hat Bernd gebraucht.
pet_creeper.pet|Bernd is happy.|Bernd freut sich.
falling_moon.lit|Pillar shines: %s of %s|Säule leuchtet: %s von %s
falling_moon.saved|The moon breaks apart. The world is safe!|Der Mond zerbricht. Die Welt ist gerettet!
talking_mobs.ore|There is %1$s right below me. %2$s blocks down. You did not hear that from me.|Direkt unter mir liegt %1$s. %2$s Blöcke tief. Von mir hast du das nicht.
talking_mobs.any0|Do you live around here?|Wohnst du hier in der Gegend?
talking_mobs.any1|Please do not look at me like that.|Schau mich bitte nicht so an.
talking_mobs.any2|I have been standing here since the world was generated.|Ich stehe hier, seit die Welt generiert wurde.
talking_mobs.any3|You have got something on your face. A cube.|Du hast da was im Gesicht. Einen Würfel.
talking_mobs.any4|Is it Friday yet?|Ist schon Freitag?
talking_mobs.any5|I would help you, but I do not want to.|Ich würde dir helfen, aber ich will nicht.
talking_mobs.any6|Somebody is commenting on us, I can feel it.|Ich glaube, wir sind in einem Video.
talking_mobs.any7|The dragon owes me money.|Der Drache schuldet mir noch Geld.
talking_mobs.any8|I dreamed I was round.|Ich habe geträumt, ich wäre rund.
talking_mobs.any9|Act natural.|Tu ganz normal.
talking_mobs.any10|Those are nice pockets. What is in there?|Schöne Taschen. Was ist da drin?
talking_mobs.any11|I saw what you did to that tree.|Ich habe gesehen, was du mit dem Baum gemacht hast.
talking_mobs.cow0|Moo. That was a joke, I speak three languages.|Muh. Kleiner Scherz, ich spreche drei Sprachen.
talking_mobs.cow1|If you have a bucket on you, keep walking.|Wenn du einen Eimer dabeihast, geh weiter.
talking_mobs.cow2|Leather boots? Really? In front of me?|Lederstiefel? Echt jetzt? Vor mir?
talking_mobs.pig0|You also think of bacon when you look at me, do you not?|Du denkst auch an Speck, wenn du mich siehst, oder?
talking_mobs.pig1|I once had a rider. We do not talk about it.|Ich hatte mal einen Reiter. Wir reden nicht darüber.
talking_mobs.pig2|One day I will be the final boss.|Eines Tages bin ich der Endgegner.
talking_mobs.chicken0|I was here first. And the egg knows it.|Ich war zuerst da. Und das Ei weiß es.
talking_mobs.chicken1|I am not falling. I am gliding with style.|Ich falle nicht. Ich gleite mit Stil.
talking_mobs.chicken2|Cluck is a legally binding answer.|Gack ist eine rechtsgültige Antwort.
talking_mobs.sheep0|The scissors stay in your pocket.|Die Schere bleibt schön stecken.
talking_mobs.sheep1|I count people to fall asleep.|Ich zähle Menschen zum Einschlafen.
talking_mobs.sheep2|Winter is coming and you want my wool?|Der Winter kommt und du willst meine Wolle?
talking_mobs.villager0|Hmm.|Hmm.
talking_mobs.villager1|For you my friend: 40 emeralds. For one bread.|Für dich, mein Freund: 40 Smaragde. Für ein Brot.
talking_mobs.villager2|Get out of my house.|Raus aus meinem Haus.
talking_mobs.zombie0|Braaains. Or a salad, I am trying to change.|Hiiirn. Oder Salat, ich versuche mich umzustellen.
talking_mobs.zombie1|I only want a hug. With teeth.|Ich will nur umarmen. Mit Zähnen.
talking_mobs.zombie2|Is that sunscreen?|Hast du Sonnencreme?
talking_mobs.skeleton0|I practise every night. For your knee.|Ich übe jede Nacht. Für dein Knie.
talking_mobs.skeleton1|I have not eaten for years. You can tell.|Ich habe seit Jahren nichts gegessen. Sieht man, oder?
talking_mobs.skeleton2|Dogs make me nervous.|Hunde machen mich nervös.
talking_mobs.creeper0|I only want to talk. Come closer.|Ich will nur reden. Komm ruhig näher.
talking_mobs.creeper1|Nice house you have there.|Schönes Haus hast du da.
talking_mobs.creeper2|My therapist says I should let things out.|Meine Therapeutin sagt, ich soll mal alles rauslassen.
talking_mobs.spider0|During the day I am actually quite nice.|Tagsüber bin ich eigentlich ganz nett.
talking_mobs.spider1|Eight legs and still no driving licence.|Acht Beine und trotzdem keinen Führerschein.
talking_mobs.spider2|The ceiling is lovely. You should try it.|Die Decke ist herrlich. Solltest du mal probieren.
''')
x('lockout.events.','''
deadly|DEADLY|TÖDLICH
next_mistake|Next mistake:|Nächster Fehler:
''')
x('','''
death.attack.lockout.disaster|%1$s did not survive the event|%1$s hat das Event nicht überlebt
death.attack.lockout.disaster.player|%1$s did not survive the event|%1$s hat das Event nicht überlebt
death.attack.lockout.mistake|%1$s made one mistake too many|%1$s hat einen Fehler zu viel gemacht
death.attack.lockout.mistake.player|%1$s made one mistake too many|%1$s hat einen Fehler zu viel gemacht
''')
e('''
tornado|Tornado|Tornado|It is looking for you. Hold on by sneaking, or ride it all the way up for a prize.|Er sucht dich. Halte dich mit Schleichen fest oder lass dich bis ganz nach oben tragen, dort gibt es etwas.
volcano|Volcano|Vulkan|Something is growing out of the ground. It throws rocks, and there is treasure inside them.|Etwas wächst aus dem Boden. Es wirft mit Brocken, und in denen stecken Schätze.
hamster_ball|Hamster Ball|Hamsterkugel|You sit in a ball. Roll into mobs and bounce off everything. Sneaking brakes the bounce.|Du sitzt in einer Kugel. Roll Mobs um und prall überall ab. Schleichen bremst das Hüpfen.
cannonball|Human Cannonball|Lebende Kanonenkugel|You are the ball. Aim at the target and sneak to fire. You can steer a little in the air.|Du bist die Kugel. Ziel auf die Scheibe und schleich zum Abfeuern. In der Luft kannst du etwas lenken.
whack_a_mole|Whack-a-Mole|Maulwurfalarm|Hit the moles before they are gone. The golden one counts three times, the green one is no mole.|Triff die Maulwürfe, bevor sie weg sind. Der goldene zählt dreifach, der grüne ist keiner.
talent_show|Talent Show|Talentshow|Three judges want to see something. New tricks bring points, repeating them bores them.|Drei Juroren wollen etwas sehen. Neue Tricks bringen Punkte, Wiederholungen langweilen sie.
tax_inspector|Tax Inspector|Steuerprüfer|He knows what is in your pockets. Sneak next to him to pay. Whoever does not pay gets a fine.|Er weiß, was du in den Taschen hast. Schleich neben ihm, um zu zahlen. Wer nicht zahlt, zahlt Strafe.
ad_break|Commercial Break|Werbepause|We will be right back. Whoever watches to the end gets a free sample.|Gleich geht es weiter. Wer bis zum Ende zuschaut, bekommt eine Gratisprobe.
lag|Bad Connection|Schlechte Verbindung|The server has hiccups. Or maybe it is you.|Der Server hat Schluckauf. Oder liegt es an dir?
oil_painting|Oil Painting|Ölgemälde|Somebody painted the world. By hand.|Jemand hat die Welt gemalt. Von Hand.
matrix|There Is No Block|Es gibt keinen Block|You see what the world is really made of.|Du siehst, woraus die Welt wirklich besteht.
synthwave|Synthwave|Synthwave|The eighties called. They brought neon light.|Die Achtziger haben angerufen. Sie bringen Neonlicht mit.
thermal|Thermal Camera|Wärmebild|Everything warm glows, even behind walls.|Alles Warme leuchtet, auch hinter Wänden.
''')
x('event.lockout.','''
tornado.eye|You rode the tornado!|Du hast den Tornado geritten!
hamster_ball.strike|Ten knocked over. Strike!|Zehn umgekegelt. Strike!
cannonball.key|%s to fire|%s zum Abfeuern
cannonball.bull|Bullseye! Only %s m off|Volltreffer! Nur %s m daneben
cannonball.off|%s m off|%s m daneben
whack_a_mole.creeper|That was not a mole!|Das war kein Maulwurf!
whack_a_mole.result|Moles: %s|Maulwürfe: %s
talent_show.judge0|Kalle|Kalle
talent_show.judge1|Gundula|Gundula
talent_show.judge2|Professor Hmm|Professor Hmm
talent_show.hint|Jump, spin, dance, pose, eat, swap props|Springen, drehen, tanzen, posieren, essen, Requisiten wechseln
talent_show.spin|Pirouette!|Pirouette!
talent_show.air_spin|Spin in the air!|Drehung in der Luft!
talent_show.jump|A jump. Solid.|Ein Sprung. Solide.
talent_show.dance|What a dance!|Was für ein Tanz!
talent_show.wave|Waves at the crowd!|Winkt ins Publikum!
talent_show.sky|A dramatic look up!|Dramatischer Blick nach oben!
talent_show.bow|A bow! How polite.|Eine Verbeugung! Wie höflich.
talent_show.run|What energy!|Was für eine Energie!
talent_show.pose|Stands still. Is this art?|Steht still. Ist das Kunst?
talent_show.prop|A new prop!|Eine neue Requisite!
talent_show.eat|Eats on stage. Bold!|Isst auf der Bühne. Mutig!
talent_show.star|%s points. A star is born!|%s Punkte. Ein Star ist geboren!
talent_show.good|%s points. Come back any time!|%s Punkte. Komm gern wieder!
talent_show.ok|%s points. It was something.|%s Punkte. Es war etwas.
talent_show.boo|%s points. And a beetroot.|%s Punkte. Und eine Rote Bete.
tax_inspector.name|Mr Kassel, Tax Office|Herr Kassel, Finanzamt
tax_inspector.title|TAX NOTICE|STEUERBESCHEID
tax_inspector.due|Due immediately|Sofort fällig
tax_inspector.key|Stand next to him and press %s|Neben ihn stellen und %s drücken
tax_inspector.stamp|PAID|BEZAHLT
tax_inspector.paid|Thank you. Here is your refund.|Vielen Dank. Hier ist Ihre Rückerstattung.
tax_inspector.missing|It was in your pocket a moment ago!|Eben war es noch in Ihrer Tasche!
tax_inspector.fine|Fine: %s pieces. Have a nice day.|Bußgeld: %s Stück. Schönen Tag noch.
ad_break.label|ADVERTISEMENT %s of 3|WERBUNG %s von 3
ad_break.wait|Skip in %s|Überspringen in %s
ad_break.skip|%s to skip|%s zum Überspringen
ad_break.free|Free sample in %s|Gratisprobe in %s
ad_break.sample|Here is your free sample!|Hier ist deine Gratisprobe!
ad_break.t0|Golden Carrots|Goldene Karotten
ad_break.d0|See in the dark. See your savings disappear.|Sieh im Dunkeln. Sieh, wie dein Erspartes verschwindet.
ad_break.t1|SlimeFit|SlimeFit
ad_break.d1|The gym that bounces back. First jump free.|Das Fitnessstudio, das zurückfedert. Der erste Sprung ist gratis.
ad_break.t2|Creeper Insurance|Creeper-Versicherung
ad_break.d2|House gone? We pay in steak. No questions asked.|Haus weg? Wir zahlen in Steak. Ohne Fragen.
ad_break.t3|Torch Plus|Fackel Plus
ad_break.d3|Now with 14 light. Our competitors have 14 too. But ours are nicer.|Jetzt mit Lichtstufe 14. Die der anderen auch. Aber unsere sind netter.
ad_break.t4|Ender Airways|Ender Airways
ad_break.d4|Arrive before you have left. Two and a half hearts of baggage fee.|Ankommen, bevor du losfliegst. Zweieinhalb Herzen Gepäckgebühr.
ad_break.t5|Villager Bakery|Bäckerei Hmm
ad_break.d5|Hmm. Hmmm. Hmm! (Two for the price of three.)|Hmm. Hmmm. Hmm! (Zwei zum Preis von drei.)
ad_break.t6|Golem Dating|Golem-Partnerbörse
ad_break.d6|He brings flowers. He throws your ex ten blocks high.|Er bringt Blumen. Er wirft deinen Ex zehn Blöcke hoch.
ad_break.t7|Bee & Breakfast|Bee & Breakfast
ad_break.d7|Sleep among 40,000 friends. Please do not hit anyone.|Schlaf unter 40.000 Freunden. Bitte niemanden schlagen.
lag.lost|Connection interrupted|Verbindung unterbrochen
lag.wait|Trying to reach the server ...|Server wird gesucht ...
lag.name0|xX_Brot_Xx|xX_Brot_Xx
lag.name1|DefinitelyNoHerobrine|GanzSicherNichtHerobrine
lag.name2|CreeperKevin|CreeperKevin
lag.name3|Player404|Spieler404
''')
