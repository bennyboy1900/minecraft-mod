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
phoenix|Phoenix|Phönix|You burn without pain. One deadly hit only makes you rise again.|Du brennst ohne Schmerz. Ein tödlicher Treffer lässt dich einmal auferstehen.
long_arms|Long Arms|Lange Arme|You reach 14 blocks further. What you mine flies to you.|Du greifst 14 Blöcke weiter. Was du abbaust, fliegt zu dir.
glass_bones|Glass Bones|Glasknochen|You deal four times the damage and take twice as much.|Du teilst vierfachen Schaden aus und steckst doppelten ein.
hotbar_shuffle|Pickpocket Shuffle|Hütchenspiel|Your hotbar is shuffled every few seconds.|Deine Schnellleiste wird alle paar Sekunden gemischt.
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
red_light|Red Light, Green Light|Rotes Licht, grünes Licht|On red nobody moves, not even the mouse.|Bei Rot bewegt sich niemand, auch nicht die Maus.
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
