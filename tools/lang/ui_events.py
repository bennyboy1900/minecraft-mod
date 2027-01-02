L={}
def e(rows):
    for r in rows.strip().split('\n'):
        id,n,nd,d,dd=[x.strip() for x in r.split('|')]
        L['event.lockout.'+id]=(n,nd); L['event.lockout.'+id+'.desc']=(d,dd)
def x(p,rows):
    for r in rows.strip().split('\n'):
        k,en,de=[y.strip() for y in r.split('|')]; L[p+k]=(en,de)
e('''
gravity_flip|Upside Down World|Kopfüber|Gravity flips. You fall up.|Die Schwerkraft dreht sich um. Du fällst nach oben.
moon|Moon Walk|Mondspaziergang|You jump really high.|Du springst richtig hoch.
jupiter|Greetings from Jupiter|Grüße vom Jupiter|You are super heavy and barely get off the ground.|Du bist megaschwer und kommst kaum vom Boden weg.
ice_rink|No Grip|Keine Haftung|The ground turns to ice. Ram mobs to send them flying.|Der Boden wird zu Eis. Ramm Mobs weg.
wind_storm|Storm Warning|Sturmwarnung|A strong wind pushes you the whole time. It turns three times.|Ein starker Wind schiebt dich die ganze Zeit. Er dreht sich dreimal.
gravity_pulse|Heartbeat of the Earth|Herzschlag der Erde|After three beats everything flies up.|Nach drei Schlägen fliegt alles hoch.
tilted_world|Slanted|Schieflage|The world is tilted. Sneak to hold on.|Die Welt ist schief. Schleichen hält dich fest.
recoil|Recoil|Rückstoß|Every punch throws you back.|Jeder Schlag wirft dich zurück.
balloon|Up and Away|Auf und davon|You hang on a balloon and get another one every 10 seconds, up to three. Jump: up. Sneak: pop one.|Du hängst an einem Ballon und kriegst alle 10 Sekunden noch einen, bis zu drei. Springen: hoch. Schleichen: einen platzen lassen.
slow_motion|Slow Motion|Zeitlupe|Everything is slow.|Alles läuft langsam.
mixer|Mixing Desk|Mischpult|Five sliders for the rules of the world, and everyone has the same ones. Work together!|Fünf Regler für die Regeln der Welt, und alle haben dieselben. Sprecht euch ab!
tickspeed|Pacemaker|Taktgeber|The watch on your wrist sets the speed of the whole world. For everyone.|Die Uhr an deinem Arm bestimmt das Tempo der ganzen Welt. Für alle.
fast_forward|Fast Forward|Schnellvorlauf|Everything runs twice as fast.|Alles läuft doppelt so schnell.
fast_forward_5x|Fast Forward 5x|Schnellvorlauf 5x|Everything runs five times as fast. Good luck steering.|Alles läuft fünfmal so schnell. Viel Glück beim Lenken.
tiny|Pocket Size|Taschenformat|You are tiny.|Du bist winzig.
giant|Giant Steps|Riesenschritte|You are huge. Trample monsters or jump on them.|Du bist riesig. Zertrampel Monster oder spring drauf.
size_pulse|Breathing Body|Ziehharmonika|You keep growing and shrinking.|Du wirst ständig größer und kleiner.
mirror_controls|Crossed Wires|Verdrahtungsfehler|Your controls are reversed.|Deine Steuerung ist vertauscht.
hiccups|Hiccups|Schluckauf|You have hiccups and jump randomly.|Du hast Schluckauf und hüpfst einfach los.
spider|Spider Blood|Spinnenblut|You can climb walls. Attackers get poisoned.|Du kannst Wände hochklettern. Wer dich haut, wird vergiftet.
frog|Frog Legs|Froschschenkel|Hold sneak, let go, big jump.|Schleichen halten, loslassen, Riesensprung.
ghost|Ghost Hour|Geisterstunde|You are invisible and nothing can hurt you.|Du bist unsichtbar und nichts kann dich verletzen.
phoenix|Wings of Fire|Feuerflügel|Jump in the air to fly. If you die, you come back once.|Spring in der Luft, um zu fliegen. Wenn du stirbst, kommst du einmal zurück.
long_arms|Long Arms|Lange Arme|You can reach 14 blocks further.|Du kommst 14 Blöcke weiter ran.
glass_bones|Glass Bones|Glasknochen|You deal 4x damage but take double.|Du machst 4x Schaden, kriegst aber doppelt.
hotbar_shuffle|Pickpocket Shuffle|Slot-Salat|Your hotbar gets shuffled all the time.|Deine Hotbar wird ständig gemischt.
jackpot_drops|Combo Mining|Combo-Abbau|Mine fast to get more and more drops.|Bau schnell ab und du kriegst immer mehr.
wrong_drops|Wrong Delivery|Falsch geliefert|Blocks drop the wrong stuff.|Blöcke droppen das falsche Zeug.
butter_fingers|Butter World|Butterwelt|Almost everything breaks instantly.|Fast alles geht sofort kaputt.
chain_reaction|Chain Reaction|Kettenreaktion|Mine one and all connected ones break too.|Bau einen ab und alle verbundenen gehen mit kaputt.
rainbow_bridge|Rainbow Road|Regenbogenbrücke|A bridge appears under your feet. Sneak to drop.|Unter dir entsteht eine Brücke. Schleichen: runterfallen.
hot_hand|Hot Goods|Heiße Ware|Your item gets hot. Switch slots or it burns.|Dein Item wird heiß. Wechsel den Slot, sonst brennt's.
trapped_blocks|Surprise Inside|Mit Überraschung|There is something in every block. Could be diamonds, could be a warden.|In jedem Block steckt was. Vielleicht Diamanten, vielleicht ein Warden.
force_fists|Force Fists|Windfäuste|Your punches blow everything away.|Deine Schläge pusten alles weg.
blink|Blink|Blinzeln|Sneak to teleport where you look.|Schleichen teleportiert dich dahin, wo du hinguckst.
mlg|Water Bucket!|Wassereimer!|You get launched really high. Water bucket or dead.|Du fliegst richtig hoch. Wassereimer oder tot.
lava_floor|The Floor Is Lava|Der Boden ist Lava|Keep moving. What you stand on turns to basalt, then magma, then lava.|Bleib nicht stehen. Worauf du stehst, wird zu Basalt, dann Magma, dann Lava.
red_light|Red Light, Green Light|Rotes Licht, grünes Licht|Red: don't move. Not even the mouse.|Bei Rot nicht bewegen. Auch nicht die Maus.
treasure_dash|Treasure Dash|Schatzsprint|There's a chest nearby. Get there fast.|In der Nähe steht eine Truhe. Schnell hin.
sky_parkour|Sky Stairs|Himmelstreppe|Jump to the golden platform.|Spring bis zur goldenen Plattform.
quiz|Quiz Master|Quizmaster|Pick an answer with 1 to 3.|Wähl deine Antwort mit 1 bis 3.
bounty|Wanted|Gesucht|Kill the glowing boss and get the reward.|Töte den leuchtenden Boss und hol dir die Belohnung.
scavenger|Bring Me That|Bring mir das|Get the item shown and hold it.|Besorg das gezeigte Item und halt es in der Hand.
silence|Shhh|Pssst|Be quiet. Sneak, don't jump, don't mine.|Sei leise. Schleichen, nicht springen, nichts abbauen.
laser_rope|Laser Rope|Laserseil|Jump over the laser. It gets faster.|Spring über den Laser. Er wird schneller.
frozen_ground|Cold Feet|Kalte Füße|Everything around you freezes.|Um dich herum friert alles ein.
meteor_shower|Meteor Shower|Meteoritenschauer|Meteors! Get out of the red circles.|Meteoriten! Raus aus den roten Kreisen.
acid_rain|Acid Rain|Saurer Regen|The rain burns. Get under a roof.|Der Regen tut weh. Ab unters Dach.
dense_fog|Dense Fog|Dichter Nebel|You can barely see anything.|Du siehst fast nichts mehr.
time_lapse|Time Lapse|Zeitraffer|Time flies. Plants and animals grow instantly.|Die Zeit rast. Pflanzen und Tiere wachsen sofort.
beanstalk|Beanstalk|Bohnenranke|A beanstalk grows. There's loot on top.|Eine Ranke wächst hoch. Oben gibt's Loot.
fish_rain|Fish of the Day|Fang des Tages|It's raining fish.|Es regnet Fische.
geysers|Geysers|Geysire|Where it bubbles in front of you, you get shot up.|Wo es vor dir blubbert, wirst du hochgeschossen.
xray_floor|Glass Floor|Gläserner Boden|The ground is see-through. Look for ores.|Der Boden ist durchsichtig. Such Erze.
ore_bloom|Ore Bloom|Erzblüte|Ores grow out of the walls.|Aus den Wänden wachsen Erze.
disco_floor|Disco Fever|Disco-Fieber|Music stops: stand on the right colour.|Musik aus: Stell dich auf die richtige Farbe.
airdrop|Airdrop|Luftfracht|A supply crate is dropping. Monsters want it too.|Eine Lootkiste kommt runter. Monster wollen sie auch.
black_market|Black Market|Schwarzmarkt|A weird trader is here for one minute.|Ein komischer Händler ist für eine Minute da.
slot_machine|One-Armed Bandit|Einarmiger Bandit|Three free spins. Three TNT means real TNT.|Drei Freispiele. Dreimal TNT heißt echtes TNT.
presents|Unwrapping|Bescherung|Presents everywhere. Click one to open it. Not all of them are nice.|Überall Geschenke. Klick eins an und es geht auf. Nicht alle sind nett.
midas|Midas Touch|Midas|Everything you mine turns to gold. Your food too.|Alles, was du abbaust, wird Gold. Dein Essen auch.
enchant_fairy|Fairy Dust|Feenstaub|The item in your hand gets enchanted.|Das Item in deiner Hand wird verzaubert.
master_smith|Master Smith|Meisterschmied|Your gear gets repaired.|Deine Ausrüstung wird repariert.
devils_pact|A Tempting Offer|Teufelspakt|Great loot, but you're left with one heart. Deal?|Krasser Loot, aber du hast danach nur noch ein Herz. Deal?
magnet|Magnetic|Magnetisch|Items fly to you. So does everything in armour.|Items fliegen zu dir. Alles mit Rüstung auch.
drunk|Sweet Dizziness|Süßer Schwindel|You're drunk. Good luck walking.|Du bist besoffen. Viel Spaß beim Laufen.
upside_down|Handstand|Handstand|Your screen is upside down.|Dein Bild steht auf dem Kopf.
director|Director's Cut|Regieanweisung|Someone is filming you.|Jemand filmt dich.
old_movie|Silent Film|Stummfilm|Black and white like 1921, and one of you is the star.|Schwarz-weiß wie 1921, und einer von euch ist der Star.
eight_bit|8 Bit|8 Bit|Even more pixels.|Noch mehr Pixel.
vertigo|Vertigo|Höhenangst|Your view keeps stretching.|Deine Sicht zieht sich ständig lang.
keyhole|Through the Keyhole|Durchs Schlüsselloch|You look through a keyhole.|Du guckst durch ein Schlüsselloch.
mirror_world|Mirror World|Spiegelwelt|Left is right and right is left.|Links ist rechts und rechts ist links.
comic|Comic Strip|Comicheft|Everything looks like a comic.|Alles sieht aus wie ein Comic.
chicken_army|Chicken Army|Hühnerarmee|Chickens with helmets fight for you.|Hühner mit Helm kämpfen für dich.
mob_scale|Wrong Measurements|Maßstabsfehler|Mobs are tiny or huge. Big ones drop much more.|Mobs sind winzig oder riesig. Große droppen viel mehr.
cavalry|Cavalry|Kavallerie|You get a super fast horse. Run monsters over.|Du kriegst ein richtig schnelles Pferd. Reite Monster um.
statue|Do Not Blink|Nicht blinzeln|It only moves when you look away.|Sie bewegt sich nur, wenn du wegguckst.
bodyguard|Bodyguard|Leibwächter|A golem protects you.|Ein Golem beschützt dich.
parachute|Farm Delivery|Bauernhof frei Haus|Animals drop in by parachute. You can keep them.|Tiere landen mit Fallschirm. Du darfst sie behalten.
hunters|Bounty Hunters|Kopfgeldjäger|Three killers are after you. Kill them for loot.|Drei Killer sind hinter dir her. Besiege sie für Loot.
bare_hands|No Wall Is Safe|Keine Wand ist sicher|Monsters are twice as fast and dig through any block with their bare hands. Hiding does not help.|Monster sind doppelt so schnell und buddeln sich mit bloßen Händen durch jeden Block. Verstecken bringt nichts.
chameleon|Chameleons|Chamäleons|All monsters are invisible.|Alle Monster sind unsichtbar.
thief|Stop the Thief|Haltet den Dieb|A fox stole your stuff. Get it!|Ein Fuchs hat dich beklaut. Hol ihn dir!
swap|Musical Chairs|Bäumchen wechsle dich|You all keep swapping places.|Ihr tauscht ständig die Plätze.
tether|Chained Together|Aneinandergekettet|Two of you share one chain. If one falls, the other gets dragged along. Or sneak and hold on.|Immer zwei hängen an einer Kette. Fällt einer runter, reißt er den anderen mit. Oder der schleicht und hält fest.
throw_homies|Throw Your Homies|Throw Your Homies|Right-click a friend to lift them. Hit the green part up to six times, then they fly. At stage 6 through everything.|Rechtsklick auf einen Freund hebt ihn hoch. Triff bis zu sechsmal den grünen Bereich, dann fliegt er. Bei Stufe 6 durch alles durch.
hot_potato|Hot Potato|Heiße Kartoffel|You've got a bomb. Touch someone to pass it on.|Du hast eine Bombe. Berühr jemanden, dann hat er sie.
shared_health|One Heart|Ein Herz|You share all damage.|Ihr teilt euch den Schaden.
crown|Protect the Crown|Schützt die Krone|All monsters attack the one with the crown.|Alle Monster gehen auf den mit der Krone.
together|Body Heat|Körperwärme|Stay together or you freeze.|Bleibt zusammen, sonst friert ihr.
race|Race|Wettrennen|Run to the light. First one wins.|Lauft zum Licht. Wer zuerst da ist, gewinnt.
assemble|Gathering|Versammlung|Everyone to the bell!|Alle zur Glocke!
jump_tax|Jump Tax|Sprungsteuer|Every jump costs XP. No XP left? Then hearts.|Jeder Sprung kostet XP. Keine mehr da? Dann Herzen.
keep_moving|Keep Moving|Immer in Bewegung|Don't stop or your shoes blow up.|Nicht stehen bleiben, sonst explodieren deine Schuhe.
karma|Karma|Karma|Hit animals and it hurts you. Kill monsters to heal.|Haust du Tiere, tut's dir weh. Monster töten heilt dich.
only_forward|Only Forward|Nur vorwärts|You can only walk forward.|Du kannst nur noch vorwärts laufen.
vampire|Night Creature|Nachtgestalt|Hitting heals you, sunlight burns you.|Schlagen heilt dich, Sonne verbrennt dich.
cursed_slot|Cursed Slot|Verfluchter Slot|One slot is cursed. Don't stay on it.|Ein Slot ist verflucht. Bleib nicht drauf.
opposite_day|Opposite Day|Verkehrte Welt|Damage heals and fills you up, food hurts.|Schaden heilt und macht satt, Essen tut weh.
black_hole|Black Hole|Schwarzes Loch|A black hole sucks everything in. Sneak or get inside.|Ein schwarzes Loch saugt alles ein. Schleichen oder ab ins Haus.
kaiju_chicken|Chickzilla|Huhnzilla|A giant chicken throws exploding eggs at you. Hit it!|Ein Riesenhuhn bewirft dich mit explosiven Eiern. Hau drauf!
sky_island|Island in the Sky|Insel im Himmel|You're on a sky island. Grab the loot.|Du bist auf einer Insel im Himmel. Nimm den Loot mit.
''')
x('event.lockout.','''
crumbling_floor.deep|Too deep! Now dig or climb.|Zu tief! Jetzt hilft nur graben oder klettern.
phoenix.risen|Risen from the ashes!|Aus der Asche auferstanden!
jackpot_drops.factor|x%s|x%s
midas.food|Gold is hard to chew.|Gold kaut sich schlecht.
enchant_fairy.nothing|Nothing to enchant in your hand. Here is something else.|Nichts Verzauberbares in der Hand. Hier ist etwas anderes.
thief.back|The fox had second thoughts. Your items are back.|Der Fuchs hat es sich überlegt. Deine Sachen sind zurück.
thief.name|Sticky Paws|Langpfote
hot_potato.yours|You have it! Touch someone!|Du hast sie! Berühre jemanden!
race.place|Place %s!|Platz %s!
jump_tax.xp|-%s XP|-%s XP
jump_tax.blood|Broke! Paid in blood|Pleite! Mit Blut bezahlt
black_market.name|A Friend of a Friend|Ein Freund eines Freundes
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
old_movie.title0|%s is the worst player ever.|%s spielt schlechter als jeder andere auf der Welt.
old_movie.title1|%s looked for diamonds and found gravel.|%s suchte Diamanten und fand Kies.
old_movie.title2|Nobody had invited %s.|Niemand hatte %s eingeladen.
old_movie.title3|%s dug straight down. Again.|%s grub gerade nach unten. Schon wieder.
old_movie.title4|Scientists still do not know what %s is doing.|Die Wissenschaft rätselt bis heute, was %s da macht.
old_movie.title5|Even the chickens laughed at %s.|Selbst die Hühner lachten über %s.
old_movie.title6|%s forgot how doors work.|%s hatte vergessen, wie Türen funktionieren.
old_movie.title7|%s: brave, strong, and completely lost.|%s: mutig, stark und völlig verlaufen.
old_movie.title8|This scene was shot 47 times because of %s.|Diese Szene wurde wegen %s 47 Mal gedreht.
old_movie.title9|%s blamed the lag.|%s schob es auf den Lag.
old_movie.title10|The doctor had bad news: %s has a skill issue.|Der Arzt hatte schlechte Nachrichten: %s hat ein Skill Issue.
old_movie.title11|%s was once beaten by a sheep.|%s hat mal gegen ein Schaf verloren.
old_movie.title12|Meanwhile, %s was no help at all.|Derweil war %s überhaupt keine Hilfe.
old_movie.title13|%s thinks this is a documentary.|%s hält das hier für eine Doku.
old_movie.title14|Ladies and gentlemen, %s. We are sorry.|Meine Damen und Herren, %s. Wir bitten um Entschuldigung.
old_movie.title15|%s has not washed since the world was generated.|%s hat sich nicht gewaschen, seit es diese Welt gibt.
old_movie.title16|The villain was scared. Not of %s, though.|Der Bösewicht hatte Angst. Aber nicht vor %s.
old_movie.title17|%s was replaced by a better actor later.|%s wurde später durch jemand Besseren ersetzt.
old_movie.title18|"I have a plan", said %s. There was no plan.|„Ich habe einen Plan“, sagte %s. Es gab keinen Plan.
old_movie.title19|%s ate the props.|%s hat die Requisiten gegessen.
old_movie.title20|Nobody trusted %s with the lava bucket.|Niemand traute %s mit dem Lavaeimer.
old_movie.title21|%s was paid in rotten flesh.|%s wurde in Gammelfleisch bezahlt.
old_movie.title22|In this moment %s needed the toilet.|In diesem Moment musste %s dringend aufs Klo.
old_movie.title23|%s practised this walk for three weeks.|%s hat diesen Gang drei Wochen lang geübt.
old_movie.title24|The creeper felt sorry for %s.|Dem Creeper tat %s leid.
old_movie.title25|%s does their own stunts. Badly.|%s macht alle Stunts selbst. Leider.
old_movie.title26|Mom said %s has to be in this film.|Mama hat gesagt, %s muss in dem Film mitspielen.
old_movie.title27|%s would lose against an armor stand.|%s würde gegen einen Rüstungsständer verlieren.
old_movie.title28|Here you can see %s thinking. It hurts.|Hier sieht man %s beim Denken. Es tut weh.
old_movie.title29|%s was the smartest in the room. The room was empty.|%s war im Raum am klügsten. Der Raum war leer.
old_movie.title30|Critics call %s "present".|Die Kritik nennt %s „anwesend“.
old_movie.title31|%s has died 300 times and learned nothing.|%s ist 300 Mal gestorben und hat nichts daraus gelernt.
old_movie.title32|A hero was needed. %s came instead.|Man brauchte jemanden mit Mut. Es kam %s.
old_movie.title33|%s sold the horse for a stick.|%s hat das Pferd gegen einen Stock getauscht.
old_movie.title34|Even the silence was louder than the charm of %s.|Selbst die Stille war lauter als der Charme von %s.
old_movie.title35|%s waved at the camera. We had to cut it.|%s winkte in die Kamera. Wir mussten es rausschneiden.
old_movie.title36|%s is secretly three chickens in a coat.|%s besteht in Wahrheit aus drei Hühnern im Mantel.
old_movie.title37|Nobody knew that %s cannot read this.|Niemand ahnte, dass %s das hier nicht lesen kann.
old_movie.title38|%s will not survive this film.|%s wird diesen Film nicht überleben.
old_movie.title39|To be continued. Without %s.|Fortsetzung folgt. Ohne %s.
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
('What does a Totem of Undying need to work?','Wie wirkt ein Totem der Unsterblichkeit?',('Hold it in a hand','In einer Hand halten'),('Wear it on the head','Auf dem Kopf tragen'),('Eat it','Aufessen')),
# Harder ones, to be guessed. Every number is taken from the code and data of 26.4.1, so check them after an update.
('How many hearts does the Ender Dragon have?','Wie viele Herzen hat der Enderdrache?',('100','75','150')),
('How many hearts does a Warden have?','Wie viele Herzen hat ein Warden?',('250','150','200')),
('How many hearts does a Ghast have?','Wie viele Herzen hat ein Ghast?',('5','10','20')),
('How many blocks does a diamond pickaxe last?','Wie viele Blöcke hält eine Diamantspitzhacke?',('1561','1024','2031')),
('Which pickaxe is the fastest, unenchanted?','Welche Spitzhacke ist unverzaubert am schnellsten?',('Gold',)*2,('Diamond','Diamant'),('Netherite','Netherit')),
('How long can you glide with new, unenchanted Elytra?','Wie lange fliegt man mit neuen Elytren ohne Verzauberung?',('About 7 min','Etwa 7 Min.'),('About 3 min','Etwa 3 Min.'),('About 15 min','Etwa 15 Min.')),
('How many strongholds does a world have?','Wie viele Festungen gibt es in einer Welt?',('128','3','64')),
('How likely does a portal frame already hold an eye?','Wie oft steckt im Endportalrahmen schon ein Auge?',('10 %','5 %','25 %')),
('How often do Wither Skeletons drop a skull?','Wie oft droppen Wither-Skelette ihren Schädel?',('2.5 %','2,5 %'),('1 %','1 %'),('5 %','5 %')),
('How rare is a naturally pink sheep?','Wie selten ist ein von Natur aus rosa Schaf?',('1 in 600','1 von 600'),('1 in 100','1 von 100'),('1 in 5000','1 von 5000')),
('How many blocks can a piston push?','Wie viele Blöcke schiebt ein Kolben höchstens?',('12','10','16')),
('How many blocks does a full beacon pyramid need?','Wie viele Blöcke braucht eine volle Leuchtfeuer-Pyramide?',('164','128','200')),
('How much ancient debris is in full netherite armour?','Wie viel antiker Schrott steckt in voller Netheritrüstung?',('16','4','36')),
('How many iron ingots does full armour cost?','Wie viele Eisenbarren kostet eine volle Rüstung?',('24','20','28')),
('How many iron ingots does an anvil cost in total?','Wie viele Eisenbarren kostet ein Amboss insgesamt?',('31','27','36')),
('How many bookshelves for the best enchantments?','Wie viele Bücherregale braucht der beste Zaubertisch?',('15','12','20')),
('How often does a thrown egg hatch?','Wie oft schlüpft aus einem geworfenen Ei ein Küken?',('1 in 8','1 von 8'),('1 in 4','1 von 4'),('1 in 16','1 von 16')),
('How long does lit TNT take to explode?','Wie lange braucht gezündetes TNT bis zur Explosion?',('4 seconds','4 Sekunden'),('3 seconds','3 Sekunden'),('6 seconds','6 Sekunden')),
('How many items does a lava bucket smelt?','Wie viele Items schmilzt ein Lavaeimer im Ofen?',('100','64','80')),
('After how many days without sleep do Phantoms come?','Nach wie vielen Tagen ohne Schlaf kommen Phantome?',('3','2','5')),
('How much damage does an ender pearl deal to you?','Wie viel Schaden macht dir eine Enderperle?',('2.5 hearts','2,5 Herzen'),('1 heart','1 Herz'),('4 hearts','4 Herzen')),
('How often does gravel drop flint?','Wie oft droppt Kies einen Feuerstein?',('10 %','5 %','25 %')),
('How often do oak leaves drop an apple?','Wie oft droppt Eichenlaub einen Apfel?',('0.5 %','0,5 %'),('2 %','2 %'),('5 %','5 %')),
('What does an ender chest drop without Silk Touch?','Was droppt eine Endertruhe ohne Behutsamkeit?',('8 obsidian','8 Obsidian'),('4 obsidian','4 Obsidian'),('Nothing','Nichts')),
('When does a dropped item disappear?','Wann verschwindet ein gedropptes Item?',('After 5 min','Nach 5 Min.'),('After 3 min','Nach 3 Min.'),('After 10 min','Nach 10 Min.')),
('How little obsidian is enough for a Nether portal?','Wie wenig Obsidian reicht für ein Netherportal?',('10','12','14')),
('How often do Piglins give ender pearls for gold?','Wie oft geben Piglins für Gold Enderperlen her?',('About 2 %','Etwa 2 %'),('About 5 %','Etwa 5 %'),('About 10 %','Etwa 10 %')),
('What fills the most hunger?','Was füllt den meisten Hunger?',('Steak',)*2,('Golden carrot','Goldene Karotte'),('Golden apple','Goldener Apfel')),
('How long can you hold your breath under water?','Wie lange kann man unter Wasser die Luft anhalten?',('15 seconds','15 Sekunden'),('10 seconds','10 Sekunden'),('30 seconds','30 Sekunden')),
('How long does obsidian take with a diamond pickaxe?','Wie lange braucht eine Diamantspitzhacke für Obsidian?',('About 9 s','Etwa 9 s'),('About 5 s','Etwa 5 s'),('About 15 s','Etwa 15 s'))]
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
bodycam|Bodycam|Bodycam|You see through a bodycam.|Du guckst durch eine Bodycam.
google_maps|Map Service|Kartendienst|You see yourself like on Google Maps. Zoom with the arrow keys up and down, all the way into space.|Du siehst dich wie auf Google Maps. Zoom mit den Pfeiltasten hoch und runter, bis ins Weltall.
top_down|Bird's Eye|Vogelperspektive|You see yourself from above.|Du siehst dich von oben.
third_person|Third Person Only|Nur dritte Person|Only third person works.|Es geht nur noch Third Person.
delayed_vision|Delayed Vision|Verzögerte Sicht|You see everything one second too late.|Du siehst alles eine Sekunde zu spät.
tunnel_vision|Tunnel Vision|Tunnelblick|You only see the middle.|Du siehst nur noch die Mitte.
flat_world|No Depth|Keine Tiefe|No light, no shadows. Everything looks flat.|Kein Licht, keine Schatten. Alles sieht flach aus.
dynamic_zoom|Zoom by Speed|Tempo-Zoom|The faster you go, the more it zooms out.|Je schneller du bist, desto weiter zoomt es raus.
portal_gun|Portal Gun|Portalkanone|You get a portal gun.|Du kriegst eine Portal Gun.
multi_jump|Multi Jump|Mehrfachsprung|Jump in the air as often as you like.|Spring in der Luft, so oft du willst.
random_enchants|Wild Magic|Wilde Magie|Every tool you carry gets random enchantments. Even ones that make no sense.|Alles Werkzeug, das du hast, wird zufällig verzaubert. Auch mit völligem Quatsch, und der wirkt.
inventory_upgrade|Tool Upgrade|Werkzeug-Upgrade|All your tools get one tier better. Netherite gets more Efficiency, blades get Sharpness.|Alle deine Tools werden eine Stufe besser. Netherite bekommt mehr Effizienz, Klingen Schärfe.
random_durability|Wear Roulette|Verschleiß-Roulette|Your tools and armor get random durability. Good luck.|Deine Werkzeuge und deine Rüstung kriegen zufällige Haltbarkeit. Viel Glück.
time_stop|Time Stop|Zeitstopp|Everything stops except you.|Alles steht still, nur du nicht.
time_rewind|Rewind|Zurückspulen|The last 15 seconds get rewound.|Die letzten 15 Sekunden werden zurückgespult.
waterdrop|Waterdrop|Waterdrop|You fall from 150 blocks. Land with your item or you're dead.|Du fällst aus 150 Blöcken. Lande mit deinem Item oder du bist tot.
fruit_ninja|Fruit Ninja|Fruit Ninja|Slice fruit with the mouse. Every TNT costs a heart until you die.|Zerschneide Obst mit der Maus. Jedes TNT kostet ein Herz, bis du stirbst.
chunk_shuffle|Chunk Shuffle|Chunk-Mischer|The chunks around you swap places.|Die Chunks um dich herum tauschen die Plätze.
chunk_delete|Chunk Delete|Chunk-Löschung|This chunk gets deleted in 15 seconds. RUN!|Dieser Chunk wird in 15 Sekunden gelöscht. LAUF!
anvil_rain|Anvil Rain|Ambossregen|It's raining anvils. Look up.|Es regnet Ambosse. Guck nach oben.
tnt_snake|TNT Snake|TNT-Schlange|TNT spawns behind you. Don't stop.|Hinter dir spawnt TNT. Nicht stehen bleiben.
healing_rain|Healing Rain|Heilender Regen|The rain heals you.|Der Regen heilt dich.
total_darkness|Total Darkness|Totale Finsternis|It's completely dark. And you're not alone.|Es ist stockdunkel. Und du bist nicht allein.
web_trap|Web Trap|Netzfalle|You're stuck in cobwebs.|Du steckst in Spinnennetzen fest.
chicken_rain|Chickenpocalypse|Hühnerapokalypse|It's raining chickens.|Es regnet Hühner.
food_drop|Food Drop|Essenslieferung|It's raining food.|Es regnet Essen.
xp_rain|XP Rain|XP-Regen|It's raining XP.|Es regnet XP.
lucky_minute|Lucky Minute|Glücksminute|Blocks and monsters drop extra stuff.|Blöcke und Monster droppen mehr.
speed_boost|Speed Boost|Tempo-Schub|You're faster.|Du bist schneller.
sonic|Sonic Speed|Überschall|You're insanely fast. Watch out for trees.|Du bist brutal schnell. Pass auf Bäume auf.
super_jump|Feather Leap|Federsprung|High jumps, soft landing.|Hoch springen, sanft landen.
mystery_potion|Mystery Potion|Geheimnisvoller Trank|You drink a random potion.|Du trinkst einen zufälligen Trank.
sudden_hunger|Sudden Hunger|Plötzlicher Hunger|You're starving. Eat something.|Du hast plötzlich Hunger. Iss was.
levitation|Drifting Off|Schwerelos|You keep floating up.|Du schwebst immer wieder hoch.
frozen|Frozen!|Eingefroren!|You're frozen. Break the ice.|Du bist eingefroren. Schlag das Eis kaputt.
zombie_swarm|Zombie Swarm|Zombieschwarm|Zombies crawl out of the ground. Kill them all for loot.|Zombies kommen aus dem Boden. Töte alle für Loot.
inventory_swap|Inventory Swap|Inventartausch|You swap inventories.|Ihr tauscht eure Inventare.
body_swap|Body Swap|Körpertausch|You control someone else.|Du steuerst jemand anderen.
mouse_swap|Mouse Swap|Maustausch|Someone else controls your camera.|Jemand anderes steuert deine Kamera.
shared_damage|Shared Pain|Geteiltes Leid|If one gets hurt, everyone gets hurt.|Kriegt einer Schaden, kriegen ihn alle.
player_magnet|Player Magnet|Spielermagnet|You get pulled together.|Ihr zieht euch gegenseitig an.
player_repulsion|Player Repulsion|Abstoßung|You push each other away.|Ihr stoßt euch gegenseitig ab.
random_pov|Friend Cam|Freundeskamera|You see through someone else's eyes.|Du guckst durch die Augen von jemand anderem.
teleport_chaos|Teleport Chaos|Teleport-Chaos|Everyone gets teleported somewhere.|Alle werden irgendwohin teleportiert.
snail|The Snail|Die Schnecke|A snail is after you. If it touches you, you're dead. It never stops.|Eine Schnecke verfolgt dich. Berührt sie dich, bist du tot. Sie hört nie auf.
hunter|The Hunter|Der Hunter|Someone is after you and plays like a real player. He builds, digs and fights. Kill him or he never stops.|Jemand ist hinter dir her und spielt wie ein echter Spieler. Er baut, gräbt und kämpft. Töte ihn, sonst hört er nie auf.
''')
x('event.lockout.','''
snail.followed|The snail has followed you.|Die Schnecke ist dir gefolgt.
snail.elsewhere|other world|andere Welt
hunter.name|Hunter|Hunter
hunter.away|on his way|unterwegs
hunter.killed|%s killed the Hunter. He's gone for good.|%s hat den Hunter getötet. Er kommt nicht wieder.
hunter.died|The Hunter is dead. He's gone for good.|Der Hunter ist tot. Er kommt nicht wieder.
hunter.win1|gg|gg
hunter.win2|too easy|zu einfach
hunter.lose1|lag|lag
hunter.lose2|I wasn't even trying|hab eh nicht richtig gespielt
hunter.lose3|gg|gg
portal_gun.no_place|No room for a portal here|Hier passt kein Portal hin
two_in_one.legs|You walk, %s looks and hits (%s)|Du läufst, %s guckt und schlägt (%s)
two_in_one.eyes|You look and hit, %s walks (%s)|Du guckst und schlägst, %s läuft (%s)
two_in_one.rest|You're along for the ride with %s (%s)|Du fährst bei %s nur mit (%s)
one_for_all.jump|%s jumped|%s ist gesprungen
one_for_all.sneak|%s sneaks|%s schleicht
one_for_all.hit|%s hit|%s hat geschlagen
dont_look.by|%s is looking at you|%s guckt dich an
heart_theft.empty|%s has nothing left to steal|Bei %s ist nichts mehr zu holen
heart_theft.up|You stole %s hearts. They're yours now.|Du hast %s Herzen geklaut. Die gehören jetzt dir.
heart_theft.down|You lost %s hearts. They stay gone for now.|Dir fehlen %s Herzen. Die sind erst mal weg.
heart_theft.reset|%s died. The stolen hearts are back where they belong.|%s ist gestorben. Die geklauten Herzen sind wieder da, wo sie hingehören.
who_is_who.animal|That was a %s|Das war: %s
auto_mlg.lore|Deep falls: lands you in water on its own, not in the Nether|Tiefe Stürze: setzt von selbst Wasser unter dich, nicht im Nether
auto_mlg.done|Your bucket does the MLG for you now!|Dein Eimer macht ab jetzt den MLG für dich!
boomerang.lore|Right-click: throw it, it comes back|Rechtsklick: werfen, kommt zurück
boomerang.done|Your sword can fly now!|Dein Schwert kann jetzt fliegen!
bubblegum.full|No free slot for the gum|Kein freier Platz für das Kaugummi
mixer.aside|%s waits inside the mixing desk until the end|%s liegt bis zum Ende im Mischpult
mixer.gravity|Gravity|Schwerkraft
mixer.jump|Jump|Sprung
mixer.size|Size|Größe
mixer.slip|Slip|Glätte
mixer.reach|Reach|Reichweite
mixer.step|Steps|Stufen
mixer.dig|Mining|Abbauen
mixer.hit|Attack|Zuschlagen
mixer.knock|Knockback|Rückstoß
mixer.boom|Explosion|Explosion
mixer.mobs|Mobs|Mobs
mixer.heads|Heads|Köpfe
mixer.plants|Plants|Pflanzen
mixer.ovens|Furnaces|Öfen
mixer.fall|Fall damage|Fallschaden
tickspeed.full|No free slot for the watch|Kein freier Platz für die Uhr
tickspeed.unit|TPS|TPS
shrink_ray.full|No free slot for the shrink ray|Kein freier Platz für den Schrumpfstrahler
portal_gun.full|No free slot for the portal gun|Kein freier Platz für die Portalkanone
random_enchants.done|Something wild has happened to your gear|Mit deiner Ausrüstung ist etwas Wildes passiert
random_enchants.nothing|Nothing here that could be enchanted|Hier gibt es nichts zu verzaubern
inventory_upgrade.done|Your tools are better now|Deine Werkzeuge sind jetzt besser
inventory_upgrade.nothing|No tool to improve|Kein Werkzeug zum Verbessern
random_durability.done|New durability for all your gear|Neue Haltbarkeit für deine ganze Ausrüstung
random_durability.nothing|You have no tools or armor|Du hast keine Werkzeuge und keine Rüstung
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
item.lockout.mixer|Mixing Desk|Mischpult
item.lockout.tempo_watch|Pocket Watch|Taschenuhr
item.lockout.shrink_ray|Shrink Ray|Schrumpfstrahler
item.lockout.bubblegum|Bubble Gum|Kaugummi
item.lockout.portal_gun|Portal Gun|Portalkanone
death.attack.lockout.snail|%1$s was caught by the snail|%1$s wurde von der Schnecke eingeholt
death.attack.lockout.snail.player|%1$s was caught by the snail|%1$s wurde von der Schnecke eingeholt
''')
L['lockout.hud.paused']=('ROUND PAUSED','RUNDE PAUSIERT')
L['lockout.hud.paused.host']=('Everybody back? %s continues the round.','Alle wieder da? %s setzt die Runde fort.')
L['lockout.hud.paused.wait']=('The host continues it as soon as everybody is back.','Der Host setzt sie fort, sobald alle wieder da sind.')

e('''
simon|Simon Says|Simon sagt|Do it only if Simon says so.|Mach es nur, wenn Simon es sagt.
speed_limit|Speed Trap|Blitzermarathon|Speed trap! Don't run too fast.|Blitzer! Lauf nicht zu schnell.
piano|Floor Piano|Bodenklavier|Step on the glowing keys.|Tritt auf die leuchtenden Tasten.
shell_game|Shell Game|Hütchenspiel|Where's the pearl? Pick with 1 to 3 and it's yours.|Wo ist die Perle? Wähl mit 1 bis 3, dann gehört sie dir.
bomb|Bomb Squad|Bombenkommando|Cut the right wire or you blow up. 1 to 3, then sneak.|Schneid das richtige Kabel durch oder du fliegst in die Luft. 1 bis 3, dann schleichen.
red_button|Do Not Press|Nicht drücken|Do NOT press the button.|Drück NICHT auf den Knopf.
fake_news|Breaking News|Eilmeldung|Something bad is about to happen. Maybe.|Gleich passiert was Schlimmes. Vielleicht.
chicken_hat|Chicken on Board|Huhn an Bord|You have a chicken on your head.|Du hast ein Huhn auf dem Kopf.
telekinesis|Telekinesis|Telekinese|Hold sneak to lift things, punch to throw.|Schleichen hebt Sachen hoch, Schlagen wirft sie.
web_swing|Web Swinger|Netzschwinger|Hold left-click to swing on a web like Spider-Man. The longer you hold, the harder it pulls.|Halt Linksklick und schwing dich an einem Netz wie Spider-Man. Je länger du hältst, desto stärker zieht es.
thunder_hands|Thunder Hands|Donnerhände|Every punch is a lightning bolt.|Jeder Schlag ist ein Blitz.
home_run|Home Run|Homerun|Hit mobs as far as you can.|Schlag Mobs so weit weg, wie du kannst.
missing_textures|Texture Not Found|Textur nicht gefunden|Some textures are gone. Oops.|Ein paar Texturen fehlen. Ups.
pig_boss|Final Boss|Endgegner|A pig. But as a boss.|Ein Schwein. Aber als Boss.
pet_creeper|Bernd|Bernd|This is Bernd. Bernd blows up your enemies.|Das ist Bernd. Bernd sprengt deine Gegner.
talking_mobs|They Can Talk|Sie können sprechen|The mobs can talk.|Die Mobs können reden.
hydra|Hydra|Hydra|Kill one monster and two smaller ones appear.|Tötest du ein Monster, kommen zwei kleinere.
pinata|Piñata|Piñata|Hit the piñata until it bursts.|Hau auf die Piñata, bis sie platzt.
orbital|?|?|?|?
ghost_train|Ghost Train|Geisterzug|A train is coming. Get off the rails!|Ein Zug kommt. Runter von den Schienen!
''')
x('event.lockout.','''
red_light.wait|CAREFUL ...|ACHTUNG ...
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
thunder_hands.hot|Hot, hot, hot!|Heiß, heiß, heiß!
home_run.best|Best shot: %s m|Bester Schlag: %s m
home_run.meters|%s m|%s m
home_run.record|%s m, record!|%s m, Rekord!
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
talking_mobs.any12|%s, your fly is open.|%s, dein Hosenstall ist offen.
talking_mobs.any13|%s smells like a furnace full of rotten flesh.|%s riecht wie ein Ofen voll Gammelfleisch.
talking_mobs.any14|I have seen your base. I have seen better dirt.|Ich hab deine Base gesehen. Ich hab schon schöneren Dreck gesehen.
talking_mobs.any15|Your skin was free, right?|Dein Skin war gratis, oder?
talking_mobs.any16|%s plays with a trackpad. Everybody knows it.|%s spielt mit Trackpad. Das wissen alle.
talking_mobs.any17|Hit me and I will tell your mom.|Schlag mich und ich sag's deiner Mama.
talking_mobs.any18|I peed in your water bucket.|Ich hab in deinen Wassereimer gepinkelt.
talking_mobs.any19|Somebody should tell %s that this is not Fortnite.|Kann mal jemand %s sagen, dass das hier nicht Fortnite ist?
talking_mobs.any20|Is that your face or did the texture not load?|Ist das dein Gesicht oder hat die Textur nicht geladen?
talking_mobs.any21|I bet you dig straight down.|Ich wette, du gräbst gerade nach unten.
talking_mobs.any22|I have 200 ping and I still move better than you.|Ich hab 200 Ping und beweg mich trotzdem besser als du.
talking_mobs.any23|My wife left me for a boat.|Meine Frau hat mich für ein Boot verlassen.
talking_mobs.any24|Do not turn around. Seriously. Ok, now you look stupid.|Dreh dich nicht um. Im Ernst. Okay, jetzt siehst du blöd aus.
talking_mobs.any25|%s owes me 12 emeralds and an apology.|%s schuldet mir 12 Smaragde und eine Entschuldigung.
talking_mobs.any26|I know where your bed is, %s.|Ich weiß, wo dein Bett steht, %s.
talking_mobs.any27|Breathe manually.|Ab jetzt musst du selber ans Atmen denken.
talking_mobs.any28|I do not pay rent and neither should you.|Ich zahl keine Miete, und du solltest das auch nicht.
talking_mobs.any29|I ate grass once. Changed my life.|Ich hab mal Gras gegessen. Hat mein Leben verändert.
talking_mobs.any30|Skill issue.|Skill Issue.
talking_mobs.any31|You walk like you need the toilet.|Du läufst, als müsstest du aufs Klo.
talking_mobs.any32|I would fight you, but my back hurts.|Ich würd mich ja mit dir prügeln, aber ich hab Rücken.
talking_mobs.any33|Herobrine says hi.|Schöne Grüße von Herobrine.
talking_mobs.any34|I am not lost. I despawn on purpose.|Ich hab mich nicht verlaufen. Ich despawne mit Absicht.
talking_mobs.any35|Last time somebody looked at me like that, we had three kids.|Als mich das letzte Mal jemand so angeschaut hat, hatten wir danach drei Kinder.
talking_mobs.any36|%s is why shampoo has instructions.|Wegen %s steht auf Shampoo eine Anleitung.
talking_mobs.any37|Psst. Want to buy a used chunk?|Psst. Willst du einen gebrauchten Chunk kaufen?
talking_mobs.any38|I have one brain cell and it is on vacation.|Ich hab eine Gehirnzelle, und die ist im Urlaub.
talking_mobs.any39|Touch grass. It is right there.|Geh mal Gras anfassen. Liegt direkt da.
talking_mobs.any40|I farted in this chunk. Enjoy.|Ich hab in diesen Chunk gefurzt. Viel Spaß.
talking_mobs.any41|You look expensive. Like a mistake.|Du siehst teuer aus. Wie ein Fehler.
talking_mobs.any42|Does %s know that we all laugh about them in the group chat?|Weiß %s eigentlich, dass wir alle in der Gruppe Witze darüber machen?
talking_mobs.any43|I put a curse on you. It is mostly itchy.|Ich hab dich verflucht. Es juckt hauptsächlich.
talking_mobs.any44|If you die here, can I have your stuff?|Wenn du hier stirbst, krieg ich dann deine Sachen?
talking_mobs.any45|My lawyer told me not to talk to %s.|Mein Anwalt sagt, ich soll nicht mit %s reden.
talking_mobs.cow3|You drink my milk and never text back.|Du trinkst meine Milch und meldest dich dann nie wieder.
talking_mobs.cow4|My ex is a belt now.|Meine Ex ist jetzt ein Gürtel.
talking_mobs.cow5|Touch my udder one more time and I call the police.|Fass mir noch einmal ans Euter und ich ruf die Polizei.
talking_mobs.cow6|I have four stomachs and none of them likes you.|Ich hab vier Mägen und keiner davon mag dich.
talking_mobs.pig3|I identify as a horse. Get me a saddle.|Ich bin im Herzen ein Pferd. Hol mir einen Sattel.
talking_mobs.pig4|That is not mud. Do not ask.|Das ist kein Schlamm. Frag nicht.
talking_mobs.pig5|You eat like me, but without the charm.|Du isst wie ich, nur ohne den Charme.
talking_mobs.pig6|My cousin went to a barbecue. He never came back.|Mein Cousin war mal grillen. Er kam nie zurück.
talking_mobs.chicken3|I lay eggs for a living. What do you do?|Ich leg beruflich Eier. Und du so?
talking_mobs.chicken4|You threw my kids at a wall. I saw it.|Du hast meine Kinder an eine Wand geworfen. Ich hab's gesehen.
talking_mobs.chicken5|BAWK. Sorry. Tourette.|BOAK. Sorry. Ist mir rausgerutscht.
talking_mobs.chicken6|A baby zombie rides me to work. Every day.|Jeden Morgen reitet ein Babyzombie auf mir zur Arbeit.
talking_mobs.sheep3|Dye me pink and I will ruin your life.|Färb mich pink und ich ruinier dein Leben.
talking_mobs.sheep4|Under this wool I am completely naked.|Unter der Wolle bin ich komplett nackt.
talking_mobs.sheep5|Baa. That means idiot.|Mäh. Das heißt Idiot.
talking_mobs.sheep6|Nice haircut. Did you lose a bet?|Schöne Frisur. Wette verloren?
talking_mobs.villager3|I have a degree and I sell sticks.|Ich hab studiert und verkauf jetzt Stöcke.
talking_mobs.villager4|Hit me again and I raise the price of everything.|Schlag mich nochmal und alles wird teurer.
talking_mobs.villager5|You slept in my bed. With shoes on.|Du hast in meinem Bett geschlafen. Mit Schuhen.
talking_mobs.villager6|My nose is real. Your personality is not.|Meine Nase ist echt. Dein Charakter nicht.
talking_mobs.zombie3|I lost an arm. If you find it, it waves.|Ich hab einen Arm verloren. Wenn du ihn findest, er winkt.
talking_mobs.zombie4|You are safe. There is nothing in there to eat.|Keine Angst. Bei dir gibt's kein Hirn zu holen.
talking_mobs.zombie5|I knocked on your door. It was rude to ignore me.|Ich hab bei dir geklopft. Nicht aufmachen ist unhöflich.
talking_mobs.zombie6|I have been dead for years and still have more rizz than you.|Ich bin seit Jahren tot und hab trotzdem mehr Rizz als du.
talking_mobs.skeleton3|I got no body to go out with.|Ich bin nur noch Haut und Knochen. Ohne Haut.
talking_mobs.skeleton4|I see right through you. You see right through me.|Ich durchschau dich. Du mich aber auch.
talking_mobs.skeleton5|I had a six-pack once. Now I have ribs.|Früher hatte ich ein Sixpack. Jetzt hab ich Rippen.
talking_mobs.skeleton6|Hold still, I have to show this to my friends.|Halt mal still, das will ich meinen Kumpels zeigen.
talking_mobs.creeper3|Aw man.|So we back in the mine.
talking_mobs.creeper4|I only have one trick, but it is a banger.|Ich kann nur einen Trick, aber der knallt.
talking_mobs.creeper5|Hug? It will be a short one.|Umarmung? Wird auch nur eine kurze.
talking_mobs.creeper6|Ssssorry, I have gas.|Tssssschuldigung, Blähungen.
talking_mobs.spider3|I was in your bed last night. All eight of me.|Ich war heute Nacht in deinem Bett. Mit allen acht Beinen.
talking_mobs.spider4|You eat eight of us a year. In your sleep. Monster.|Du isst acht von uns im Jahr. Im Schlaf. Du Monster.
talking_mobs.spider5|Shoes? Do you know what eight shoes cost?|Schuhe? Weißt du, was acht Schuhe kosten?
talking_mobs.spider6|Your mom screamed when she saw me. I screamed too.|Deine Mama hat geschrien, als sie mich gesehen hat. Ich auch.
talking_mobs.enderman0|Eyes down. Further. Good.|Blick nach unten. Tiefer. Brav.
talking_mobs.enderman1|I stole one block from your house. Guess which one.|Ich hab einen Block aus deinem Haus geklaut. Rate mal, welchen.
talking_mobs.enderman2|I am 3 meters tall and still single.|Ich bin 3 Meter groß und trotzdem Single.
talking_mobs.enderman3|Water? Ew.|Wasser? Ih.
talking_mobs.enderman4|I carry this dirt because it listens.|Ich trag den Dreck rum, weil er mir zuhört.
talking_mobs.enderman5|%1$s has looked at me. %1$s has made a mistake.|%1$s hat mich angeschaut. %1$s hat einen Fehler gemacht.
talking_mobs.enderman6|I could be anywhere. I chose this. Sad.|Ich könnte überall sein. Und bin hier. Traurig.
talking_mobs.slime0|Blob.|Blob.
talking_mobs.slime1|I am not fat, I am three small guys.|Ich bin nicht dick, ich bin drei Kleine.
talking_mobs.slime2|Do not touch me, I am still wet.|Nicht anfassen, ich bin noch nass.
talking_mobs.slime3|I came out of somebody's nose.|Ich komm aus irgendeiner Nase.
talking_mobs.slime4|Legs are overrated.|Beine werden überschätzt.
talking_mobs.slime5|Cut me in half, I dare you.|Trau dich, schneid mich durch.
talking_mobs.slime6|I am basically a door for pistons.|Im Grunde bin ich nur Klebstoff mit Gefühlen.
talking_mobs.bat0|I am useless and proud of it.|Ich bin nutzlos und stolz drauf.
talking_mobs.bat1|No drops, no XP, no problem.|Keine Drops, kein XP, kein Problem.
talking_mobs.bat2|Na na na na na na na na, me.|Na na na na na na na na, ich.
talking_mobs.bat3|I hear everything. Even that fart just now.|Ich hör alles. Auch den Furz gerade eben.
talking_mobs.bat4|Everything is upside down. Or am I?|Steht alles auf dem Kopf? Oder bin ich das?
talking_mobs.bat5|I flew into your face on purpose.|Ich bin dir mit Absicht ins Gesicht geflogen.
talking_mobs.bat6|I am a mouse with a pilot licence.|Ich bin eine Maus mit Flugschein.
talking_mobs.wolf0|You do not own me. You own a collar.|Ich gehör dir nicht. Dir gehört nur das Halsband.
talking_mobs.wolf1|I smelled your butt. We have to talk.|Ich hab an deinem Hintern gerochen. Wir müssen reden.
talking_mobs.wolf2|Who is a good boy? Not you.|Wer ist ein braver Junge? Du jedenfalls nicht.
talking_mobs.wolf3|Throw the bone. No, the skeleton.|Wirf den Knochen. Nein, das ganze Skelett.
talking_mobs.wolf4|I said sit and %s did it.|Ich hab Sitz gesagt und %s hat's gemacht.
talking_mobs.wolf5|I left you something in your shoe.|Ich hab dir was in den Schuh gelegt.
talking_mobs.wolf6|You forgot me in that cave for 40 days.|Du hast mich 40 Tage in der Höhle vergessen.
talking_mobs.cat0|No.|Nein.
talking_mobs.cat1|I sit on your chest because you will not need it.|Ich sitz auf deiner Kiste. Komm damit klar.
talking_mobs.cat2|I knocked it over. I would do it again.|Ich hab's runtergeworfen. Und ich würd's wieder tun.
talking_mobs.cat3|You may feed me and leave.|Du darfst mich füttern und dann gehen.
talking_mobs.cat4|Creepers fear me. You amuse me.|Creeper haben Angst vor mir. Du bist nur lustig.
talking_mobs.cat5|I have nine lives. You have one. Interesting.|Ich hab neun Leben. Du eins. Interessant.
talking_mobs.cat6|%s is my human. It is not going well.|%s ist mein Mensch. Es läuft nicht gut.
talking_mobs.horse0|Why the long face? Say it. Say it and I kick you.|Sag jetzt nix über mein langes Gesicht. Sonst tret ich.
talking_mobs.horse1|Lose some weight before you get on.|Nimm erst mal ab, bevor du aufsteigst.
talking_mobs.horse2|I have more horsepower than your PC.|Ich hab mehr PS als dein PC.
talking_mobs.horse3|Golden carrots or we walk.|Goldene Karotten oder du läufst.
talking_mobs.horse4|Neigh means neigh.|Wieher heißt Nein.
talking_mobs.horse5|I have been ridden harder.|Auf mir saßen schon bessere Reiter.
talking_mobs.horse6|Somebody glued my cousin to a shelf.|Mein Cousin ist jetzt Kleber.
talking_mobs.squid0|That was ink. I promise.|Das war Tinte. Versprochen.
talking_mobs.squid1|Ten arms and nobody to hug.|Zehn Arme und keiner zum Umarmen.
talking_mobs.squid2|I do nothing all day and I get paid in fish.|Ich mach den ganzen Tag nix und werd in Fisch bezahlt.
talking_mobs.squid3|You swim like a stone with feelings.|Du schwimmst wie ein Stein mit Gefühlen.
talking_mobs.squid4|Blub means help.|Blubb heißt Hilfe.
talking_mobs.squid5|Do not pee in here. I drink this.|Nicht hier reinpinkeln. Ich trink das.
talking_mobs.squid6|My milk was patched out.|Mich konnte man früher melken. Echt jetzt.
talking_mobs.witch0|It is not a wart, it is a beauty block.|Das ist keine Warze, das ist ein Schönheitsblock.
talking_mobs.witch1|I put something in your soup, %s.|Ich hab dir was in die Suppe getan, %s.
talking_mobs.witch2|This potion makes you handsome. Take five.|Der Trank macht schön. Nimm lieber fünf.
talking_mobs.witch3|My house is on stilts because of people like you.|Mein Haus steht wegen Leuten wie dir auf Stelzen.
talking_mobs.witch4|I used to be a villager. Then I got interesting.|Ich war mal Dorfbewohnerin. Dann wurde ich interessant.
talking_mobs.witch5|Hihihi. Sorry, I am drunk.|Hihihi. Sorry, ich bin besoffen.
talking_mobs.witch6|You want glowstone? Then ask nicely.|Du willst Glowstone? Dann frag nett.
talking_mobs.iron_golem0|I have a flower. And fists.|Ich hab eine Blume. Und Fäuste.
talking_mobs.iron_golem1|Touch the villager. Please. I am bored.|Fass den Dorfbewohner an. Bitte. Mir ist langweilig.
talking_mobs.iron_golem2|I bench press houses.|Ich drück Häuser auf der Bank.
talking_mobs.iron_golem3|You are 4 ingots at best.|Du bist höchstens 4 Barren wert.
talking_mobs.iron_golem4|I rust when I cry.|Wenn ich weine, rost ich.
talking_mobs.iron_golem5|My head is a pumpkin. What is your excuse?|Mein Kopf ist ein Kürbis. Was ist deine Ausrede?
talking_mobs.iron_golem6|Leave by the door or through the roof, %s.|Durch die Tür oder durchs Dach, %s?
talking_mobs.piglin0|Gold? GOLD? Gold.|Gold? GOLD? Gold.
talking_mobs.piglin1|I gave you gravel. Be grateful.|Ich hab dir Kies gegeben. Sei dankbar.
talking_mobs.piglin2|No gold on you? How embarrassing.|Kein Gold an? Wie peinlich.
talking_mobs.piglin3|I am not a pig. My mother was a pig.|Ich bin kein Schwein. Meine Mutter war eins.
talking_mobs.piglin4|You opened a chest. I felt it.|Du hast eine Truhe aufgemacht. Ich hab's gespürt.
talking_mobs.piglin5|I would sell %s for one nugget.|Ich würd %s für ein Nugget verkaufen.
talking_mobs.piglin6|It is hot here and I still do not shower.|Es ist heiß hier und ich dusch trotzdem nicht.
talking_mobs.bee0|Bzzz off.|Summ ab.
talking_mobs.bee1|I die if I sting you. Worth it.|Wenn ich dich steche, sterb ich. Das ist es wert.
talking_mobs.bee2|You eat my vomit on bread.|Du schmierst dir meine Kotze aufs Brot.
talking_mobs.bee3|I have a queen and it is not you.|Ich hab eine Königin, und du bist es nicht.
talking_mobs.bee4|My butt is a weapon.|Mein Hintern ist eine Waffe.
talking_mobs.bee5|I work 16 hours a day. You jump on beds.|Ich arbeite 16 Stunden am Tag. Du hüpfst auf Betten.
talking_mobs.bee6|I know what you did to the flowers, %s.|Ich weiß, was du mit den Blumen gemacht hast, %s.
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
tornado|Tornado|Tornado|A storm is coming. The tornado rips out blocks and pulls you up. There's loot at the top.|Ein Sturm zieht auf. Der Tornado reißt Blöcke mit und zieht dich hoch. Ganz oben gibt's Loot.
volcano|Volcano|Vulkan|A volcano grows and throws rocks. There's loot in them.|Ein Vulkan wächst und wirft mit Steinen. Da ist Loot drin.
tax_inspector|Tax Inspector|Steuerprüfer|Taxes! Stand next to him and sneak to pay.|Steuern! Stell dich neben ihn und schleich, um zu zahlen.
ad_break|Commercial Break|Werbepause|Ads. Watch them all and you get something.|Werbung. Guck bis zum Ende, dann kriegst du was.
lag|Bad Connection|Schlechte Verbindung|Your internet is bad. Or so it seems.|Dein Internet ist schlecht. Angeblich.
oil_painting|Oil Painting|Ölgemälde|Everything looks painted.|Alles sieht aus wie gemalt.
matrix|There Is No Block|Es gibt keinen Block|You're in the Matrix.|Du bist in der Matrix.
synthwave|Synthwave|Synthwave|Neon like in the eighties.|Neon wie in den Achtzigern.
thermal|Thermal Camera|Wärmebild|You see heat, even through walls.|Du siehst Wärme, auch durch Wände.
''')
x('event.lockout.','''
tsunami.ride|You rode the tsunami!|Du hast den Tsunami geritten!
tsunami.dry|You stayed dry!|Du bist trocken geblieben!
tornado.eye|You rode the tornado!|Du hast den Tornado geritten!
tax_inspector.name|Mr Kassel, Tax Office|Herr Kassel, Finanzamt
tax_inspector.title|TAX NOTICE|STEUERBESCHEID
tax_inspector.due|Due immediately|Sofort fällig
tax_inspector.how|Stand next to him to pay|Zum Zahlen neben ihn stellen
tax_inspector.stamp|PAID|BEZAHLT
tax_inspector.paid|Thank you. Here is your refund.|Vielen Dank. Hier ist Ihre Rückerstattung.
tax_inspector.missing|It was in your pocket a moment ago!|Eben war es noch in Ihrer Tasche!
tax_inspector.fine|Fine: %s pieces. Have a nice day.|Bußgeld: %s Stück. Schönen Tag noch.
ad_break.label|ADVERTISEMENT %s of 3|WERBUNG %s von 3
ad_break.wait|Skip in %s|Überspringen in %s
ad_break.skip|Skip|Überspringen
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
e('''
boulder|Rolling Stone|Felsbrocken|A giant rock is rolling at you. It's bad at turning.|Ein riesiger Felsen rollt auf dich zu. Kurven kann er nicht so gut.
tsunami|Tsunami|Tsunami|A giant wave rolls over the land and takes everything with it. Swim up and ride on its crest, or get somewhere really high.|Eine Riesenwelle rollt über das Land und reißt alles mit. Schwimm nach oben und reite auf dem Kamm, oder rette dich weit nach oben.
crumbling_floor|The Floor Is Crumbling|Der Boden bröckelt|The ground around you breaks away, further and further. Keep running or you end up at the bottom.|Der Boden um dich herum bricht weg, und zwar immer weiter. Bleib in Bewegung, sonst bist du ganz unten.
spikes|Spikes|Stacheln|Spikes shoot out of the ground. Get out of the red circles.|Stacheln schießen aus dem Boden. Raus aus den roten Kreisen.
arrow_rain|Arrow Rain|Pfeilhagel|Three waves of arrows from above. Get under a roof.|Drei Wellen Pfeile von oben. Ab unters Dach.
thunderstorm|Lightning Storm|Blitzgewitter|Lightning strikes where the red circles are.|Blitze schlagen in die roten Kreise ein.
hole_wall|Hole in the Wall|Loch in der Wand|Walls are coming. Get through the hole: walk, sneak or jump.|Wände kommen auf dich zu. Ab durchs Loch: laufen, schleichen oder springen.
sniper|Sniper|Scharfschütze|You get a sniper rifle with a scope. But somebody in the sky has one too. If his laser stops on you, move! Or shoot him down.|Du kriegst eine Sniper mit Zielfernrohr. Aber am Himmel sitzt einer, der auch eine hat. Bleibt sein Laser auf dir stehen: weg da! Oder hol ihn runter.
prism|Prism Laser|Prisma|Your laser bounces off every wall. Hold it down long enough and it goes nuts.|Dein Laser prallt von jeder Wand ab. Halte ihn lange genug und er dreht komplett durch.
railgun|Orbital Railgun|Orbital Railgun|You are now in charge of a railgun in space. Aim, shoot, get away.|Dir gehört jetzt eine Railgun im Weltall. Zielen, abdrücken, wegrennen.
tnt_throw|TNT Hands|TNT-Hände|Every punch throws TNT. Don't blow yourself up.|Jeder Schlag wirft TNT. Spreng dich nicht selbst.
cow_cannon|Cow Cannon|Kuhkanone|You shoot cows. They explode.|Du schießt Kühe. Die explodieren.
be_creeper|You're a Creeper|Du bist ein Creeper|Hold sneak to explode. It doesn't hurt you.|Schleichen halten und du explodierst. Dir passiert nichts.
bulldozer|Bulldozer|Bulldozer|Sprint through anything.|Sprinte einfach durch alles durch.
big_dig|XXL Mining|XXL-Abbau|You mine 3x3x3. Sneak for single blocks.|Du baust 3x3x3 ab. Schleichen für einzelne Blöcke.
item_rain|Item Rain|Itemregen|It's raining random items.|Es regnet zufällige Items.
double_or_nothing|Double or Nothing|Alles oder nichts|Sneak to bet the item in your hand. Doubled or gone.|Schleichen setzt dein Item in der Hand. Verdoppelt oder weg.
loot_llama|Loot Llama|Loot-Lama|Catch the llama and hit it 6 times.|Fang das Lama und hau es 6 Mal.
creeper_rain|Creeper Rain|Creeper-Regen|It's raining creepers. Run!|Es regnet Creeper. Lauf!
tnt_chickens|Kamikaze Chickens|Kamikaze-Hühner|Chickens with TNT on their heads walk after you. Punch them away!|Hühner mit TNT auf dem Kopf laufen dir nach. Hau sie weg!
killer_bunnies|Killer Bunnies|Killerkaninchen|They look cute. They're not.|Sie sehen süß aus. Sind sie nicht.
bee_swarm|Bee Attack|Bienenalarm|The bees are angry. Jump into water.|Die Bienen sind sauer. Spring ins Wasser.
ghast_tennis|Ghast Tennis|Ghast-Tennis|Hit the fireball back at the ghast.|Schlag dem Ghast seinen Feuerball zurück.
mini_wither|Mini Wither|Mini-Wither|A wither, but small. Still angry.|Ein Wither, nur klein. Trotzdem sauer.
mob_tower|Mob Tower|Mob-Turm|All mobs stack on top of each other.|Alle Mobs stapeln sich übereinander.
one_hit|One Hit|Ein Treffer|One hit kills. You too.|Ein Treffer und tot. Du auch.
''')
x('event.lockout.','''
slot_machine.tnt|TNT! RUN!|TNT! LAUF!
arrow_rain.cover|Arrows in %s|Pfeile in %s
arrow_rain.now|TAKE COVER!|IN DECKUNG!
double_or_nothing.bet|%sx %s ...|%sx %s ...
double_or_nothing.won|DOUBLED!|VERDOPPELT!
double_or_nothing.lost|Gone.|Weg.
''')
e('''
inception|Inception|Inception|The world folds up and hangs above your head.|Die Welt klappt hoch und hängt über deinem Kopf.
little_planet|Tiny Planet|Kleiner Planet|You live on a very small planet.|Du wohnst jetzt auf einem sehr kleinen Planeten.
tube_world|Tube World|Röhrenwelt|The ground rolls up and closes above you.|Der Boden rollt sich auf und schließt sich über dir.
loading_world|World Still Loading|Die Welt lädt noch|Nothing there yet. Just walk, the blocks will come.|Noch nichts da. Lauf einfach, die Blöcke kommen schon.
breathing_world|The World Breathes|Die Welt atmet|The ground moves up and down. It only looks that way.|Der Boden hebt und senkt sich. Sieht nur so aus.
panorama|All-Round View|Rundumblick|You see all the way around, even behind you.|Du siehst einmal rundum, auch hinter dich.
toy_world|Toy World|Spielzeugwelt|Everything looks like a model railway.|Alles sieht aus wie eine Modelleisenbahn.
only_red|Only Red|Nur Rot|Everything is grey. Whatever is red wants to kill you.|Alles ist grau. Was rot ist, will dich töten.
face_cam|Face Cam|Gesichtskamera|The camera hangs right in front of your face.|Die Kamera hängt dir direkt vor dem Gesicht.
''')
e('''
armor_upgrade|Armor Upgrade|Rüstungs-Upgrade|Your armor gets one tier better. Netherite gets more Protection.|Deine Rüstung wird eine Stufe besser. Netherite bekommt mehr Schutz.
full_enchant|Fully Enchanted|Voll verzaubert|You get a random tool, weapon or piece of armor with the best enchantments on it.|Du bekommst ein zufälliges Werkzeug, eine Waffe oder ein Rüstungsteil mit den besten Verzauberungen drauf.
material_roulette|Material Roulette|Material-Roulette|Your tools and armor get a random material.|Dein Werkzeug und deine Rüstung bekommen ein zufälliges Material.
oven_pickaxe|Furnace Pickaxe|Ofen-Spitzhacke|Your pickaxe smelts everything it mines.|Deine Spitzhacke schmilzt alles, was sie abbaut.
lumberjack|Lumberjack|Holzfäller|Chop the lowest log with the axe and the whole tree falls. Don't stand under it.|Hau mit der Axt den untersten Stamm ab und der ganze Baum fällt. Nicht drunter stehen.
double_craft|Two for One|Zwei zum Preis von einem|Everything you craft comes out twice.|Alles, was du craftest, kommt doppelt raus.
heavy_load|Heavy Load|Schweres Gepäck|Everything has a weight now. The more you carry, the slower you are.|Alles wiegt jetzt etwas. Je mehr du schleppst, desto langsamer bist du.
combo|Combo|Combo|Every hit in a row hits harder. Get hit and it's gone.|Jeder Treffer in Folge haut stärker rein. Wirst du getroffen, ist sie weg.
all_edible|Everything Is Food|Alles ist essbar|You can eat everything. Really everything.|Du kannst alles essen. Wirklich alles.
goofy_pack|The Goofy Pack|The Goofy Pack|Every sound is a meme now. Anvils are metal pipes.|Jedes Geräusch ist jetzt ein Meme. Ambosse sind Metallrohre.
sound_swap|Mixed-Up Sounds|Vertauschte Sounds|Every sound is now a different one.|Jedes Geräusch ist jetzt ein anderes.
baby_alarm|Baby Alarm|Baby-Alarm|All mobs are babies. Fast babies.|Alle Mobs sind Babys. Schnelle Babys.
wide|Twice as Wide|Doppelt so breit|Everyone and everything is twice as wide. Doors are now a problem.|Alles und jeder ist doppelt so breit. Türen sind jetzt ein Problem.
''')
x('event.lockout.','''
trapped_blocks.any|Random find: %s|Zufallsfund: %s
trapped_blocks.jackpot|Jackpot!|Jackpot!
trapped_blocks.doom|You should not have mined that.|Den hättest du nicht abbauen sollen.
oven_pickaxe.lore|Smelts everything it mines|Schmilzt alles, was sie abbaut
oven_pickaxe.done|Your pickaxe is red hot now. For good.|Deine Spitzhacke glüht jetzt. Für immer.
lumberjack.lore|Fells whole trees|Fällt ganze Bäume
lumberjack.done|Your axe fells whole trees now. For good.|Deine Axt fällt jetzt ganze Bäume. Für immer.
heavy_load.more|and %s more|und %s weitere
all_edible.food|You ate %s|Du hast %s gegessen
all_edible.boom|That was TNT ...|Das war TNT ...
all_edible.hot|HOT!|HEISS!
all_edible.teeth|Your teeth didn't like that|Das fanden deine Zähne nicht gut
all_edible.prick|Ouch. Spikes.|Aua. Stacheln.
all_edible.far|Where are you now?|Wo bist du denn jetzt?
''')
e('''
vape_stand|The Vape Stand|Der Vape-Stand|The first vape is on the house. After that it gets expensive.|Die erste Vape geht aufs Haus. Danach wird es teuer.
dealer|The Dealer|Der Dealer|Some guy is selling weird stuff.|Ein Typ verkauft komisches Zeug.
''')
x('event.lockout.','''
vape_stand.hello0|Ahlan wa sahlan! Welcome to my stand!|Ahlan wa sahlan! Willkommen an meinem Stand!
vape_stand.hello1|Come closer, my friend! Best flavors in the whole overworld.|Komm näher, mein Freund! Beste Sorten der ganzen Oberwelt.
vape_stand.hello2|Fresh in today: Hairy Toenails. Don't ask.|Heute frisch reingekommen: Hairy Toenails. Frag nicht.
vape_stand.gift0|The first one is on the house. Enjoy!|Die erste geht aufs Haus. Lass sie dir schmecken!
vape_stand.gift1|Here, a present. The next one costs you.|Hier, geschenkt. Die nächste kostet.
vape_stand.free|A free vape! Right-click the seller to buy more.|Eine Vape geschenkt! Rechtsklick auf den Verkäufer, um mehr zu kaufen.
vape_stand.sold0|Excellent choice!|Ausgezeichnete Wahl!
vape_stand.sold1|Expensive? That's quality!|Teuer? Das ist Qualität!
vape_stand.sold2|Never five in a row, okay?|Aber nie fünf hintereinander, ja?
vape_stand.sold3|You're paying for my holiday.|Du bezahlst mir gerade den Urlaub.
vape_stand.bye|I'm closing up. Take care!|Ich mach Feierabend. Pass auf dich auf!
dealer.hello|Psst. You. Come here.|Psst. Du. Komm mal her.
dealer.waiting|You buying or just looking?|Kaufst du was oder guckst du nur?
dealer.leaving|I gotta go. Ten seconds.|Ich muss weg. Zehn Sekunden.
dealer.other|Not you. You've got your own.|Du nicht. Du hast deinen eigenen.
dealer.sold1|Good stuff. You don't know me.|Gute Ware. Du kennst mich nicht.
dealer.sold2|You'll be back.|Du kommst wieder.
dealer.sold3|Not all at once, okay?|Nicht alles auf einmal, ja?
dealer.sold4|My best customer.|Mein bester Kunde.
dealer.sold5|Are you okay?|Geht's dir gut?
dealer.sold6|Sold out. I was never here.|Ausverkauft. Ich war nie hier.
''')
x('','''
entity.lockout.dealer|Dealer|Dealer
item.lockout.vape|Vape|Vape
item.lockout.joint|Joint|Joint
item.lockout.beer|Beer|Bier
item.lockout.blotter|LSD|LSD
item.lockout.shrooms|Shrooms|Shrooms
item.lockout.white_monster|white Monster|white Monster
item.lockout.bat|Baseball Bat|Baseballschläger
''')
e('''
legs_swap|WASD Swap|WASD-Tausch|Someone else walks for you. Looking, jumping and hitting is up to you.|Jemand anderes läuft für dich. Gucken, springen und schlagen musst du selbst.
hotbar_control|Hotbar Control|Hotbar Control|Someone else picks what you hold.|Jemand anderes bestimmt, was du in der Hand hast.
split_or_steal|Split or Steal|Split or Steal|Share or steal? If both steal, both lose their item.|Teilen oder klauen? Klaut ihr beide, sind beide Items weg.
split_or_steal_extreme|Split or Steal Extreme|Split or Steal Extrem|Share or steal? This time it's about your whole inventory.|Teilen oder klauen? Diesmal geht's ums ganze Inventar.
''')
x('event.lockout.','''
legs_swap.boss|%s walks for you|%s läuft für dich
legs_swap.you|Your WASD moves %s|Dein WASD bewegt %s
hotbar_control.theirs|Hotbar of %s: you decide|Hotbar von %s: du bestimmst
hotbar_control.yours|%s picks your items|%s sucht deine Items aus
split_or_steal.mine|%s can steal this from you|Das kann %s dir klauen
split_or_steal.theirs|You can steal this from %s|Das kannst du %s klauen
split_or_steal.rules|Pick an item to steal, or share. Both steal: both items gone.|Such dir was zum Klauen aus oder teile. Klauen beide, ist beides weg.
split_or_steal.rules_all|One steals: gets everything. Both steal: everything is gone.|Einer klaut: kriegt alles. Beide klauen: alles ist weg.
split_or_steal.share|SPLIT|TEILEN
split_or_steal.steal|STEAL|KLAUEN
split_or_steal.steal_all|STEAL EVERYTHING|ALLES KLAUEN
split_or_steal.pick|Pick an item first|Erst ein Item anklicken
split_or_steal.ready|%s has decided|%s hat sich entschieden
split_or_steal.waiting|%s is still thinking ...|%s überlegt noch ...
split_or_steal.both|Let's see ...|Mal sehen ...
split_or_steal.empty|Nothing at all|Gar nichts
split_or_steal.you|You|Du
split_or_steal.card.share|SPLIT|GETEILT
split_or_steal.card.steal|STOLE|GEKLAUT
split_or_steal.end.gone|Both stole. Both gone.|Beide geklaut. Beides weg.
split_or_steal.end.win|You robbed %s!|Du hast %s beklaut!
split_or_steal.end.robbed|%s robbed you!|%s hat dich beklaut!
split_or_steal.end.fair|How nice! A present for both.|Wie nett! Ein Geschenk für beide.
split_or_steal.news.one|%s robbed %s|%s hat %s beklaut
split_or_steal.news.both|%s and %s robbed each other. All gone.|%s und %s haben sich gegenseitig beklaut. Alles weg.
''')
e('''
musical_chairs|Reise nach Jerusalem|Reise nach Jerusalem|Music on: dance around the chairs. Music off: sit down, fast! The winner picks an item from everyone.|Musik an: um die Stühle tanzen. Musik aus: schnell hinsetzen! Der Sieger darf sich von jedem ein Item nehmen.
''')
x('event.lockout.','''
musical_chairs.count|Players: %s   Chairs: %s|Spieler: %s   Stühle: %s
musical_chairs.music|Dance around the chairs!|Tanz um die Stühle!
musical_chairs.sit|SIT DOWN!|HINSETZEN!
musical_chairs.seated|You're sitting!|Du sitzt!
musical_chairs.away|Keep your distance from the chairs!|Abstand zu den Stühlen!
musical_chairs.dance|Keep moving!|Nicht stehen bleiben!
musical_chairs.again|Nobody sat down. Once more!|Keiner hat sich gesetzt. Noch mal!
musical_chairs.out|%s is out!|%s ist raus!
musical_chairs.winner|%s wins!|%s gewinnt!
musical_chairs.frisk|%s is going through your pockets|%s durchsucht gerade deine Taschen
musical_chairs.pick|What do you want from %s?|Was willst du von %s?
musical_chairs.hurry|Take something, or you get anything|Such dir was aus, sonst kriegst du irgendwas
musical_chairs.more|Still to come: %s|Danach noch: %s
musical_chairs.lost|%s got %s from you|%s hat %s von dir bekommen
''')
e('''
sahur|Tung Tung Tung Sahur|Tung Tung Tung Sahur|He has a bat and he gets everywhere. Run! He's gone once he has got everyone, or after a minute.|Er hat einen Schläger und kommt überall hin. Lauf! Er geht erst, wenn er jeden einmal hatte oder die Minute um ist.
self_duel|Friendly Duel|Freundschaftsduell|You against a copy of one of your mates, gear included. The winner keeps some of the loot.|Du gegen die Kopie eines Mitspielers, samt Ausrüstung. Wer gewinnt, kriegt einen Teil der Beute.
homing_bow|Homing Arrows|Pfeile mit Köpfchen|Your bow never runs out of arrows, and they hunt enemies on their own and jump from one to the next. No bow? You get one, to keep.|Dein Bogen hat unendlich Pfeile, und die jagen Gegner von allein und springen von einem zum nächsten. Hast du keinen, kriegst du einen und darfst ihn behalten.
vape_kid|The Little Vaper|Der kleine Vaper|A little boy insults you and runs away. Catch him and his vape and energy drink are yours.|Ein kleiner Junge beleidigt dich und rennt weg. Erwischst du ihn, gehören Vape und Energydrink dir.
doppelganger|The Doppelganger|Der Doppelgänger|There are two fakes of each of you, and they steal. Hit one 5 times and you get everything back.|Von jedem von euch laufen zwei Falsche herum und klauen. Schlag einen 5-mal, dann kriegst du alles zurück.
''')
x('event.lockout.','''
sahur.tung|TUNG|TUNG
sahur.sahur|SAHUR!|SAHUR!
sahur.you|He's after you! %s m|Er ist hinter dir her! %s m
sahur.other|He's after %s|Er ist hinter %s her
sahur.done|He's done with you|Mit dir ist er fertig
homing_bow.over|The magic is gone. The bow is yours.|Der Zauber ist weg. Der Bogen gehört dir.
full_enchant.done|%s, fully enchanted. Yours to keep!|%s, voll verzaubert. Gehört dir!
material_roulette.held|Spin first, throw away later!|Erst drehen, dann wegwerfen!
self_duel.you|You|Du
self_duel.twin|Also you|Auch du
self_duel.fight|FIGHT!|KAMPF!
doppelganger.busted|Busted! That wasn't a friend.|Erwischt! Das war kein Freund.
doppelganger.gone|The fake has left with some of your things|Der Falsche ist mit deinen Sachen abgehauen
''')
# He only speaks German, whatever language the game is in.
x('event.lockout.','''
vape_kid.hello0|Bruder, wie siehst du denn aus? War dein Skin im Angebot?|Bruder, wie siehst du denn aus? War dein Skin im Angebot?
vape_kid.hello1|Digga, bist du ein NPC oder guckst du immer so?|Digga, bist du ein NPC oder guckst du immer so?
vape_kid.hello2|Ey du Lauch, sogar mein Energy hat mehr Muskeln als du.|Ey du Lauch, sogar mein Energy hat mehr Muskeln als du.
vape_kid.hello3|Was guckst du so, du Opfer? Noch nie Drip gesehen?|Was guckst du so, du Opfer? Noch nie Drip gesehen?
vape_kid.hello4|Deine Rüstung ist safe von Temu, Bruder.|Deine Rüstung ist safe von Temu, Bruder.
vape_kid.hello5|Minus Aura, Digga. Minus zehntausend.|Minus Aura, Digga. Minus zehntausend.
vape_kid.hello6|Dein Haus sieht aus wie Hausaufgaben, die man im Bus gemacht hat.|Dein Haus sieht aus wie Hausaufgaben, die man im Bus gemacht hat.
vape_kid.hello7|Alter, sogar mein Opa spielt besser. Und der hat keinen PC.|Alter, sogar mein Opa spielt besser. Und der hat keinen PC.
vape_kid.hello8|Geh mal Gras anfassen, du Kellerkind. Ach nee, du haust ja nur drauf.|Geh mal Gras anfassen, du Kellerkind. Ach nee, du haust ja nur drauf.
vape_kid.hello9|Ich schwör, jeder Zombie hat mehr Rizz als du.|Ich schwör, jeder Zombie hat mehr Rizz als du.
vape_kid.hello10|Bist du lost oder ist das dein Gesicht?|Bist du lost oder ist das dein Gesicht?
vape_kid.hello11|Du bist so cringe, sogar die Creeper halten Abstand.|Du bist so cringe, sogar die Creeper halten Abstand.
vape_kid.hello12|Na, du Knecht? Schon wieder Steine kloppen?|Na, du Knecht? Schon wieder Steine kloppen?
vape_kid.hello13|Deine Skills sind wie mein Handyakku. Ein Prozent.|Deine Skills sind wie mein Handyakku. Ein Prozent.
vape_kid.hello14|Digga, das ist kein Schwert, das ist ein Zahnstocher.|Digga, das ist kein Schwert, das ist ein Zahnstocher.
vape_kid.hello15|Du riechst wie verrottetes Fleisch, Bruder. Kein Witz.|Du riechst wie verrottetes Fleisch, Bruder. Kein Witz.
vape_kid.hello16|Wer hat dich denn gecraftet? Da haben safe drei Zutaten gefehlt.|Wer hat dich denn gecraftet? Da haben safe drei Zutaten gefehlt.
vape_kid.hello17|Was los, du Lappen? Hat Mama dir das Inventar gepackt?|Was los, du Lappen? Hat Mama dir das Inventar gepackt?
vape_kid.hello18|Bruder, du hast den IQ von einem Kiesblock. Und der fällt wenigstens gut.|Bruder, du hast den IQ von einem Kiesblock. Und der fällt wenigstens gut.
vape_kid.hello19|Komm mal klar auf dein Leben, du Kartoffel.|Komm mal klar auf dein Leben, du Kartoffel.
vape_kid.run0|Fang mich doch, du Lappen!|Fang mich doch, du Lappen!
vape_kid.run1|Tschüss, du Opfer!|Tschüss, du Opfer!
vape_kid.run2|Viel zu langsam, Digga!|Viel zu langsam, Digga!
vape_kid.run3|Ciao Kakao, du Lauch!|Ciao Kakao, du Lauch!
vape_kid.run4|Renn, Opa, renn!|Renn, Opa, renn!
vape_kid.run5|Ich bin weg, du Knecht!|Ich bin weg, du Knecht!
vape_kid.run6|Kriegst mich eh nicht!|Kriegst mich eh nicht!
vape_kid.run7|Ehrenlos langsam, Alter!|Ehrenlos langsam, Alter!
vape_kid.taunt0|Na, schon aus der Puste?|Na, schon aus der Puste?
vape_kid.taunt1|Bruder, hast du Blei in den Schuhen?|Bruder, hast du Blei in den Schuhen?
vape_kid.taunt2|Lass dir Zeit, ich vape hier noch gemütlich eine.|Lass dir Zeit, ich vape hier noch gemütlich eine.
vape_kid.taunt3|Komm doch! Traust dich eh nicht.|Komm doch! Traust dich eh nicht.
vape_kid.taunt4|Jede Schildkröte wär schon hier.|Jede Schildkröte wär schon hier.
vape_kid.taunt5|Digga, spielst du auf Slowmotion?|Digga, spielst du auf Slowmotion?
vape_kid.taunt6|Ich warte, du Schnecke!|Ich warte, du Schnecke!
vape_kid.taunt7|Das ist Blaubeere, Bruder. Kriegst du nix von ab.|Das ist Blaubeere, Bruder. Kriegst du nix von ab.
vape_kid.taunt8|Bist du AFK oder rennst du wirklich so?|Bist du AFK oder rennst du wirklich so?
vape_kid.taunt9|Drück mal W, Bruder. Kleiner Tipp.|Drück mal W, Bruder. Kleiner Tipp.
vape_kid.hurt0|Aua, Digga! Spinnst du?|Aua, Digga! Spinnst du?
vape_kid.hurt1|Ey, das sag ich meinem großen Bruder!|Ey, das sag ich meinem großen Bruder!
vape_kid.hurt2|Bist du dumm oder was?|Bist du dumm oder was?
vape_kid.hurt3|Meine Jacke, Alter! Die war teuer!|Meine Jacke, Alter! Die war teuer!
vape_kid.hurt4|Chill mal, war doch nur Spaß!|Chill mal, war doch nur Spaß!
vape_kid.hurt5|Au! Das gibt Anzeige!|Au! Das gibt Anzeige!
vape_kid.dead0|Nicht meine Vape...|Nicht meine Vape...
vape_kid.dead1|Mein Energy war noch voll...|Mein Energy war noch voll...
vape_kid.dead2|Digga... GG...|Digga... GG...
vape_kid.dead3|Sag Mama... ich komm später...|Sag Mama... ich komm später...
vape_kid.bye0|Muss los, Mama ruft!|Muss los, Mama ruft!
vape_kid.bye1|Ciao, es gibt Nudeln!|Ciao, es gibt Nudeln!
vape_kid.bye2|Ich muss heim, sonst krieg ich Hausarrest!|Ich muss heim, sonst krieg ich Hausarrest!
''')
x('','''
entity.lockout.homing_arrow|Homing Arrow|Zielsuchender Pfeil
entity.lockout.vape_seller|Vape Seller|Vape-Verkäufer
item.lockout.vape.flavour|%s Vape|Vape: %s
lockout.flavour.blueberry_ice|Blueberry Ice|Blueberry Ice
lockout.flavour.strawberry_peach|Strawberry Peach|Strawberry Peach
lockout.flavour.watermelon_bubblegum|Watermelon Bubblegum|Watermelon Bubblegum
lockout.flavour.double_apple|Double Apple|Double Apple
lockout.flavour.mango_ice|Mango Ice|Mango Ice
lockout.flavour.grape_ice|Grape Ice|Grape Ice
lockout.flavour.arctic_mint|Arctic Mint|Arctic Mint
lockout.flavour.cherry_cola|Cherry Cola|Cherry Cola
lockout.flavour.cotton_candy|Cotton Candy|Cotton Candy
lockout.flavour.dragon_fruit|Dragon Fruit|Dragon Fruit
lockout.flavour.hairy_toenails|Hairy Toenails|Hairy Toenails
lockout.flavour.creeper_fart|Creeper Fart|Creeper-Furz
lockout.flavour.kebab|Kebab with Everything|Döner mit alles
lockout.flavour.grandmas_couch|Grandma's Couch|Omas Sofa
lockout.flavour.wet_dog|Wet Dog|Nasser Hund
lockout.flavour.battery_acid|Battery Acid|Batteriesäure
lockout.flavour.every|Every puff: %s|Jeder Zug: %s
lockout.flavour.row|%s puffs in a row: Good night|%s Züge am Stück: Gute Nacht
lockout.flavour.blueberry_ice.does|Freezes monsters around you, plus Speed|Friert Monster um dich ein, dazu Tempo
lockout.flavour.strawberry_peach.does|Heals 3 hearts, plus Regeneration|Heilt 3 Herzen, dazu Regeneration
lockout.flavour.watermelon_bubblegum.does|Huge jumps|Riesige Sprünge
lockout.flavour.double_apple.does|4 extra hearts|4 Extra-Herzen
lockout.flavour.mango_ice.does|Really fast legs|Richtig schnelle Beine
lockout.flavour.grape_ice.does|Makes you invisible|Macht dich unsichtbar
lockout.flavour.arctic_mint.does|Fire and lava can't hurt you|Feuer und Lava tun dir nichts
lockout.flavour.cherry_cola.does|Sugar rush: mine and hit faster|Zuckerschock: schneller abbauen und schlagen
lockout.flavour.cotton_candy.does|Lifts you up, then you float down|Hebt dich hoch, dann schwebst du runter
lockout.flavour.dragon_fruit.does|You breathe fire, plus Strength|Du spuckst Feuer, dazu Stärke
lockout.flavour.hairy_toenails.does|Blows monsters away, plus Strength|Pustet Monster weg, dazu Stärke
lockout.flavour.creeper_fart.does|Explodes, but only hurts monsters|Explodiert, trifft aber nur Monster
lockout.flavour.kebab.does|Fills you up|Macht dich satt
lockout.flavour.grandmas_couch.does|Almost nothing hurts you|Fast nichts tut dir weh
lockout.flavour.wet_dog.does|A dog comes and fights for you|Ein Hund kommt und kämpft für dich
lockout.flavour.battery_acid.does|Shocks every monster near you|Verpasst jedem Monster in der Nähe einen Schlag
lockout.flavour.rainbow.does|8 good effects at once|8 gute Effekte auf einmal
lockout.flavour.puff|%s, puff %s|%s, Zug %s
lockout.flavour.last|%s, puff %s. One more and you're out.|%s, Zug %s. Noch einer und du liegst flach.
entity.lockout.vape_kid|Little Vaper|Kleiner Vaper
entity.lockout.sahur|Tung Tung Tung Sahur|Tung Tung Tung Sahur
''')
e('''
super_rod|Super Rod|Superangel|Fish anywhere, even in the ground. Sheep in the grass, diamonds in the stone, helmets on your mates.|Angel überall, auch im Boden. Im Gras hängen Schafe, im Stein Diamanten, am Mitspieler sein Helm.
''')
x('event.lockout.','''
super_rod.pull|Something's biting! Pull!|Da beißt was! Zieh!
super_rod.early|Too early! Wait until something bites.|Zu früh! Warte, bis was anbeißt.
super_rod.count|Catch no. %s|Fang Nr. %s
super_rod.robbed|%s has fished %s off you|%s hat dir %s weggeangelt
super_rod.drugs|%s has found %s on you. Sure, it's not yours.|%s hat %s bei dir gefunden. Ist klar, gehört dir nicht.
super_rod.empty|%s has nothing left|%s hat nichts mehr
super_rod.tnt|TNT. Run!|TNT. Lauf!
super_rod.mole|Mole|Maulwurf
''')
e('''
rollercoaster|Roller Coaster|Achterbahn|Everybody gets a track of their own. It is built to where you look. Items on the way are yours.|Jeder bekommt seine eigene Bahn. Sie baut sich dahin, wo du hinguckst. Items unterwegs gehören dir.
''')
x('event.lockout.','''
rollercoaster.wait|Your roller coaster is being built|Deine Achterbahn wird gebaut
rollercoaster.speed|%s km/h|%s km/h
rollercoaster.steer|Look where you want to go, up and down too|Guck dahin, wo du hinfahren willst, auch hoch und runter
rollercoaster.style_wood|Wooden Giant|Holzriese
rollercoaster.style_nether|Hell Ride|Höllenritt
rollercoaster.style_candy|Candy Express|Zuckerexpress
rollercoaster.style_ice|Ice Pipe|Eisröhre
rollercoaster.style_space|Milky Way|Milchstraße
rollercoaster.style_jungle|Jungle Temple|Dschungeltempel
rollercoaster.style_steam|Steam Works|Dampfwerk
rollercoaster.style_rainbow|Rainbow|Regenbogen
''')
e('''
backrooms|The Backrooms|Backrooms|You fall through the floor. Find the way out before somebody finds you. The chests help.|Du fällst durch den Boden. Finde den Ausgang, bevor dich jemand findet. Die Truhen helfen.
''')
x('event.lockout.','''
backrooms.find|Find the way out!|Finde den Ausgang!
backrooms.sign|EXIT|AUSGANG
backrooms.exit|Exit %s m|Ausgang %s m
backrooms.dir_0|S|S
backrooms.dir_1|SW|SW
backrooms.dir_2|W|W
backrooms.dir_3|NW|NW
backrooms.dir_4|N|N
backrooms.dir_5|NE|NO
backrooms.dir_6|E|O
backrooms.dir_7|SE|SO
backrooms.rewind|REWIND|ZURÜCK
backrooms.out|You're out!|Du bist raus!
backrooms.dark|The lights are going out. Hurry!|Das Licht geht aus. Beeil dich!
backrooms.found_shrooms|Shrooms! Eat them and follow the frog.|Shrooms! Iss sie und folg dem Frosch.
backrooms.found_water|Almond milk! You're fast and patched up.|Mandelmilch! Du bist schnell und wieder fit.
backrooms.found_compass|A compass! It points to the way out.|Ein Kompass! Er zeigt zum Ausgang.
''')
x('','''
block.lockout.backrooms_wall|Wallpaper|Tapete
block.lockout.backrooms_wall_base|Wallpaper|Tapete
block.lockout.backrooms_carpet|Damp Carpet|Feuchter Teppich
block.lockout.backrooms_ceiling|Ceiling Tile|Deckenplatte
block.lockout.backrooms_lamp|Humming Lamp|Summende Lampe
''')
e('''
shaken_bag|Well Shaken|Durchgeschüttelt|Your whole inventory gets shaken. You might end up with a fish on your head.|Dein ganzes Inventar wird durchgeschüttelt. Kann sein, dass du danach einen Fisch auf dem Kopf hast.
pocket_hole|Hole in the Pocket|Loch in der Tasche|Every four seconds something falls out behind you. Even your armor.|Alle vier Sekunden fällt hinter dir etwas raus. Auch deine Rüstung.
number_swap|Mixed-up Numbers|Zahlendreher|All amounts in your inventory swap places. 64 dirt and 3 diamonds become 3 dirt and 64 diamonds.|Alle Anzahlen im Inventar tauschen den Platz. Aus 64 Erde und 3 Diamanten werden 3 Erde und 64 Diamanten.
next_item|One Further|Alles eins weiter|Every item turns into the next one from the creative menu.|Jedes Item wird zum nächsten aus dem Kreativmenü.
diet|You Are What You Eat|Du bist, was du isst|Eating makes you fat, running makes you thin. Fat has more hearts, thin is faster.|Essen macht dick, Rennen macht dünn. Dicke haben mehr Herzen, Dünne sind schneller.
size_theft|Size Thief|Größenklau|Every hit steals size. You grow, the other one shrinks. Monsters can do that too.|Jeder Treffer klaut Größe. Du wächst, der andere schrumpft. Monster können das auch.
big_heads|Big Heads|Riesenkopf|Everybody has a huge head. Hits on it do triple damage.|Alle haben einen riesigen Kopf. Treffer darauf machen dreifachen Schaden.
no_limit|No Limit|Kein Limit|You run faster and faster, up to 999 km/h, even across water and lava. Don't hit a wall. Or do, or each other.|Du rennst immer schneller, bis 999 km/h, sogar über Wasser und Lava. Lauf nicht gegen eine Wand. Oder doch, oder ineinander.
dash|Dash|Dash|Sneak shoots you forward. Even in the air, through enemies and through walls.|Schleichen schießt dich nach vorn. Auch in der Luft, durch Gegner und durch Wände.
wall_run|Wall Run|Wallrun|Jump at a wall and run along it. Jump again to get to the next one.|Spring an eine Wand und renn an ihr entlang. Mit Springen kommst du zur nächsten.
''')
x('event.lockout.','''
diet.fat|You can't get any fatter.|Dicker geht nicht.
diet.thin|You can't get any thinner.|Dünner geht nicht.
big_heads.shot|HEADSHOT!|KOPFTREFFER!
no_limit.crash|Crashed at %s km/h!|Einschlag mit %s km/h!
no_limit.clash|Head-on with %s at %s km/h!|Frontal in %s mit zusammen %s km/h!
no_limit.stage5|OVERDRIVE|OVERDRIVE
no_limit.stage6|HYPERSONIC|HYPERSCHALL
no_limit.stage7|METEOR|METEOR
no_limit.stage8|PLASMA|PLASMA
no_limit.stage9|WARP SPEED|WARPSPEED
no_limit.stage10|LIGHT SPEED|LICHTGESCHWINDIGKEIT
no_limit.stage11|NO LIMIT|KEIN LIMIT
wall_run.goal|Made it to the end!|Bis ans Ende geschafft!
''')
e('''
be_enderman|You're an Enderman|Du bist ein Enderman|Sneak picks up any block, even full chests. Sneak again throws it. The other key teleports you. Stay out of the water.|Schleichen hebt jeden Block hoch, auch volle Kisten. Nochmal schleichen wirft ihn. Mit der anderen Taste teleportierst du dich. Wasser tut weh.
be_ghast|You're a Ghast|Du bist ein Ghast|You fly slowly to where you look. Sneak shoots a fireball.|Du fliegst langsam dahin, wo du hinschaust. Schleichen schießt einen Feuerball.
be_warden|You're a Warden|Du bist ein Warden|You're almost blind, but everything that moves glows. Hold sneak for a sonic boom.|Du siehst fast nichts, aber alles, was sich bewegt, leuchtet. Schleichen halten für den Schallstoß.
be_puffer|You're a Pufferfish|Du bist ein Kugelfisch|Hold sneak to blow yourself up. Everything around you flies away and gets poisoned.|Schleichen halten bläst dich auf. Alles um dich herum fliegt weg und wird vergiftet.
be_slime|You're a Slime|Du bist ein Schleim|You can't stop jumping. Land on things to squash them. Kills make you bigger, hits smaller. You squeeze through every hole.|Du kannst nicht aufhören zu springen. Spring auf alles drauf. Kills machen dich größer, Treffer kleiner. Du passt durch jedes Loch.
be_silverfish|You're a Silverfish|Du bist ein Silberfisch|Hold sneak to swim through dirt and stone. Let go and you shoot out.|Schleichen halten, dann schwimmst du durch Erde und Stein. Beim Loslassen schießt du raus.
be_anything|Everybody's Something|Jeder ist was anderes|Everybody turns into a different monster with its own power on sneak.|Jeder wird ein anderes Monster mit eigener Fähigkeit auf Schleichen.
be_wither|You're a Wither|Du bist ein Wither|You float with three heads. Hitting shoots skulls, holding sneak blows up everything around you.|Du schwebst mit drei Köpfen. Zuschlagen schießt Schädel, Schleichen halten sprengt alles um dich weg.
be_blaze|You're a Blaze|Du bist eine Blaze|You float. Sneak shoots three fireballs in a row. Water hurts.|Du schwebst. Schleichen schießt drei Feuerbälle nacheinander. Wasser tut weh.
ice_slide|Ice Slide|Eisrutsche|A slide of ice builds itself wherever you look. Sneak jumps off, sneak again starts a new one. In a boat it's twice as fast.|Eine Rutsche aus Eis baut sich dahin, wo du hinschaust. Schleichen springt ab, nochmal schleichen baut eine neue. Im Boot ist sie doppelt so schnell.
walk_nether|Nether Walker|Höllenläufer|Everything you walk past turns into the Nether. Trees too. The mobs move in a bit later.|Alles, woran du vorbeiläufst, wird zum Nether. Auch die Bäume. Die Viecher ziehen kurz danach ein.
walk_end|End Walker|Endläufer|Everything you walk past turns into the End. Don't look the new neighbours in the eyes.|Alles, woran du vorbeiläufst, wird zum End. Schau den neuen Nachbarn nicht in die Augen.
walk_snow|Snow Walker|Schneeläufer|You bring the winter with you. Snow foxes and snow golems included.|Du bringst den Winter mit. Polarfüchse und Schneegolems inklusive.
walk_mushroom|Mushroom Walker|Pilzläufer|Everything behind you becomes a mushroom island, with mooshrooms.|Hinter dir wird alles zur Pilzinsel, mit Mooshrooms.
mountain_walk|Through the Mountain|Durch den Berg|Just walk into the mountain. The blocks jump out of your way and close again behind you. Look up or down to go there.|Lauf einfach in den Berg rein. Die Blöcke springen dir aus dem Weg und hinter dir geht alles wieder zu. Hoch und runter geht auch, einfach hinschauen.
vacuum|Vacuum Cleaner|Einsaugen|Hold sneak and suck in mobs, items and blocks. Let go and everything flies where you look.|Schleichen halten saugt Mobs, Items und Blöcke ein. Loslassen, und alles fliegt dahin, wo du hinschaust.
bend_earth|Earthbender|Erdbändiger|The ground does what you want. It rolls at enemies, flies at their heads or shoots you into the air.|Der Boden macht, was du willst. Er rollt auf Gegner zu, fliegt ihnen an den Kopf oder schießt dich in die Luft.
bend_air|Airbender|Windbändiger|Gusts, tornadoes and huge leaps. The keys are at the bottom left.|Windstöße, Tornados und riesige Sprünge. Die Tasten stehen unten links.
bend_water|Waterbender|Wasserbändiger|You have a whip of water, spikes of ice and a wave to surf on.|Du hast eine Peitsche aus Wasser, Stacheln aus Eis und eine Welle zum Surfen.
bend_fire|Firebender|Feuerbändiger|Fireballs, lightning and flying. Fire doesn't hurt you.|Feuerbälle, Blitze und Fliegen. Feuer tut dir nicht weh.
avatar|Avatar|Avatar|Everyone masters a different element. Yours is at the bottom left.|Jeder beherrscht ein anderes Element. Deins steht unten links.
vending|Vending Machine|Getränkeautomat|A drinks machine falls from the sky and stays. It takes what it wants to have. If it gets stuck, hit it.|Ein Getränkeautomat fällt vom Himmel und bleibt stehen. Er will ein bestimmtes Item. Wenn er klemmt, hau drauf.
trash_press|Trash Press|Müllpresse|Throw in ten items and it makes a cube. Break the cube. Better trash, better cube.|Wirf zehn Items rein, dann macht sie einen Würfel. Hau den Würfel kaputt. Besserer Müll, besserer Würfel.
fortune_wheel|Wheel of Fortune|Glücksrad|You can spin it three times. Half the fields are nice.|Jeder darf dreimal drehen. Die Hälfte der Felder ist nett.
chunk_flip|Upside Down|Chunk umgedreht|Your chunk gets flipped like a pancake. The ores are on top now.|Dein Chunk wird gewendet wie ein Pfannkuchen. Die Erze liegen jetzt oben.
chunk_fly|Lift-off|Chunk hebt ab|Your chunk takes off, with you on it. It stays up there.|Dein Chunk hebt ab, und du mit ihm. Er bleibt da oben.
replace_ground|Swapped Ground|Ersetzen|Everything under your feet turns into another block and stays that way.|Alles unter deinen Füßen wird zu einem anderen Block und bleibt so.
rift|The Rift|Erdspalte|The ground tears open and the gorge is coming for you. Jump aside!|Der Boden reißt auf und die Schlucht kommt auf dich zu. Spring zur Seite!
cube_planet|Cube Planet|Würfelplanet|The world has edges now. It folds straight down just ahead of you.|Die Welt hat jetzt Kanten. Kurz vor dir klappt sie senkrecht nach unten.
atlantis|Atlantis|Atlantis|You swim through the air, the fish do too. Jump goes up, sneak goes down.|Du schwimmst durch die Luft, die Fische auch. Springen geht hoch, Schleichen runter.
lego_world|Brick World|Noppenwelt|Everything is made of plastic bricks. Mobs fall to pieces when they die.|Alles ist aus Plastiksteinen. Mobs zerfallen in ihre Einzelteile.
auto_mlg|Auto MLG|Auto MLG|Fall 10 blocks or more and your water bucket saves you on its own. It only has to be in your inventory. Works forever, except in the Nether.|Fällst du 10 Blöcke oder tiefer, rettet dich dein Wassereimer von selbst. Er muss nur im Inventar sein. Klappt für immer, nur nicht im Nether.
boomerang|Boomerang Sword|Bumerang-Schwert|Right-click throws your sword. It hits everything on the way and comes back.|Rechtsklick wirft dein Schwert. Es trifft alles auf dem Weg und kommt zurück.
bubblegum|Bubble Gum|Kaugummi|Hold right-click to blow a bubble and float up. Too big and it sticks to your face.|Halt Rechtsklick und du schwebst an deiner Blase hoch. Zu groß, und sie klebt dir im Gesicht.
shrink_ray|Shrink Ray|Schrumpfstrahler|Left-click shrinks, right-click grows. Sneak to aim at yourself.|Linksklick macht klein, Rechtsklick macht groß. Beim Schleichen triffst du dich selbst.
echo|Echo|Echo|Your ghost repeats everything you do three seconds later. Its hits count.|Dein Geist macht dir alles nach, drei Sekunden später. Seine Schläge zählen.
two_in_one|Two in One|Zwei in einem Körper|One of you walks, the other looks and hits. You swap every 20 seconds.|Einer läuft, der andere guckt und schlägt. Alle 20 Sekunden wird getauscht.
one_for_all|One for All|Einer für alle|If one of you jumps, sneaks or hits, everyone does.|Springt, schleicht oder schlägt einer, machen es alle.
splitscreen|Split Screen|Splitscreen|You see everybody's screen at once. Yours too, just smaller.|Du siehst die Bildschirme von allen. Deinen auch, nur kleiner.
dont_look|Don't Look|Nicht angucken|Whoever you look at turns to stone. Look at each other and you're both stuck.|Wen du anguckst, der wird zu Stein. Guckt ihr euch beide an, hängt ihr fest.
heart_theft|Heart Theft|Herzklau|Hit a friend and steal half a heart. You keep it until one of you dies.|Schlag einen Freund und klau ihm ein halbes Herz. Es bleibt deins, bis einer von euch stirbt.
who_is_who|Who Is Who|Wer ist wer|You all look the same and have the same name. Some of you are cows.|Ihr seht alle gleich aus und heißt gleich. Ein paar von euch sind Kühe.
be_illusionist|You're an Illusioner|Du bist ein Illusionist|Four copies of you copy your moves and attack monsters. Sneak to swap places with one. Five hits and a copy is gone for good.|Vier Kopien von dir machen dir alles nach und greifen Monster an. Schleichen tauscht dich mit einer. Nach fünf Treffern ist eine Kopie für immer weg.
be_headless|You're a Headless Skeleton|Du bist ein Skelett ohne Kopf|Sneak throws your head, and you fly with it. It kills most things it hits. Your bones come running after.|Schleichen wirft deinen Kopf, und du fliegst mit. Was er trifft, ist meistens tot. Die Knochen kommen einzeln hinterher.
be_sulfur|You're a Sulfur Cube|Du bist ein Schwefelwürfel|Sneak eats the block you look at, and you become like it. Almost every block does something else. Try copper, sculk or TNT.|Schleichen frisst den Block, den du anschaust, und du wirst wie er. Fast jeder Block kann was anderes. Probier mal Kupfer, Sculk oder TNT.
be_witch|You're a Witch|Du bist eine Hexe|Sneak throws the potion in your off hand. It's a random one. How strong it is, you'll see.|Schleichen wirft den Trank aus deiner Nebenhand. Der ist jedes Mal zufällig. Wie stark er ist, siehst du dann.
be_mage|You're an Evoker|Du bist ein Magier|Sneak makes a row of fangs snap out of the ground. Every kill gives you a Vex that fights for you.|Schleichen lässt eine Reihe Zähne aus dem Boden schnappen. Jeder Kill gibt dir einen Plagegeist, der für dich kämpft.
''')
e('''
hero_spider|Spider-Man|Spider-Man|Climb walls, walk on ceilings, swing on webs. Hold sneak to swing, even with nothing above you.|Kletter an Wänden, lauf an Decken, schwing an Netzen. Schleichen halten zum Schwingen, auch wenn nichts über dir ist.
hero_iron|Iron Man|Iron Man|Jump in the air to start the jets. Your chest can do more than you think.|In der Luft springen startet die Düsen. Deine Brust kann mehr, als du denkst.
hero_hulk|Hulk|Hulk|Twice as big, twice the hearts. Every hit makes you angrier. Doors are optional.|Doppelt so groß, doppelt so viele Herzen. Jeder Treffer macht dich wütender. Türen sind nur ein Vorschlag.
hero_flash|Flash|Flash|You run over water and up walls. Hold attack for ten punches a second.|Du rennst über Wasser und Wände hoch. Schlagen halten macht zehn Schläge pro Sekunde.
hero_batman|Batman|Batman|No superpowers, but a full belt. Hold the skill key to pick a gadget.|Keine Superkraft, aber ein voller Gürtel. Halt die Fähigkeitstaste und such dir was aus.
hero_superman|Superman|Superman|Fly wherever you want. Almost nothing hurts you. Be nice to the houses.|Flieg, wohin du willst. Fast nichts tut dir weh. Sei nett zu den Häusern.
hero_ant|Ant-Man|Ant-Man|Tiny or gigantic, never normal. The ants do what you say.|Winzig oder riesig, nie normal. Die Ameisen machen, was du sagst.
hero_venom|Venom|Venom|Turn into slime, creep through every gap and pull everything together. Stay away from fire and bells.|Werd zu Schleim, kriech durch jede Lücke und zieh alles zusammen. Bleib weg von Feuer und Glocken.
hero_lottery|Hero Lottery|Heldenlotterie|Everyone becomes a random superhero.|Jeder wird ein zufälliger Superheld.
''')
x('event.lockout.','''
hero.ready|%s is ready!|%s ist bereit!
hero.no_ground|There's nothing to lift here.|Hier gibt es nichts zum Hochheben.
hero.no_target|The ants can't find anyone.|Die Ameisen finden niemanden.
hero.land|Mouse: where you come down|Maus: wo du aufschlägst
hero.spider.ulti|Web of Everything|Alles im Netz
hero.iron.ulti|Chest Laser|Brustlaser
hero.hulk.ulti|Smash It All|Alles kaputt
hero.flash.ulti|One Second|Eine Sekunde
hero.batman.ulti|Night Falls|Es wird Nacht
hero.superman.ulti|Fall from Space|Fall aus dem All
hero.ant.ulti|Army of Ants|Ameisenarmee
hero.venom.ulti|All Mine|Alles gehört mir
hero.spider.line.0|%s flicked %s past the horizon.|%s hat %s bis hinter den Horizont geschnippst.
hero.spider.line.1|%2$s was only hanging around. %1$s took it personally.|%2$s hing hier nur rum. %1$s fand das nicht gut.
hero.spider.line.2|%s wrapped up %s and sent it by air mail.|%s hat %s eingepackt und als Luftpost verschickt.
hero.iron.line.0|%2$s is a firework now. Sent by %1$s.|%2$s ist jetzt ein Feuerwerk. Gruß von %1$s.
hero.iron.line.1|%s had %s for lunch. Well done.|%s hat %s gegrillt. Gut durch.
hero.iron.line.2|%2$s stood in front of %1$s. That was the mistake.|%2$s stand vor %1$s. Das war der Fehler.
hero.hulk.line.0|%s used %s as a hammer.|%s hat %s als Hammer benutzt.
hero.hulk.line.1|Left, right, left. %s says goodbye to %s.|Links, rechts, links. %s sagt tschüss zu %s.
hero.hulk.line.2|%2$s made %1$s angry. Bad idea.|%2$s hat %1$s wütend gemacht. Schlechte Idee.
hero.flash.line.0|%2$s blinked. %1$s was already done.|%2$s hat geblinzelt. %1$s war da schon fertig.
hero.flash.line.1|%s paid %s back, all at once.|%s hat %s alles auf einmal zurückgezahlt.
hero.flash.line.2|For %2$s it took a second. %1$s got bored.|Für %2$s war es eine Sekunde. %1$s war langweilig.
hero.batman.line.0|%s tapped %s on the shoulder.|%s hat %s auf die Schulter getippt.
hero.batman.line.1|%2$s turned around. %1$s was already there.|%2$s hat sich umgedreht. %1$s stand schon da.
hero.batman.line.2|%s came out of the dark. %s didn't.|%s kam aus dem Dunkeln. %s nicht mehr.
hero.superman.line.0|%s showed %s the stars. All of them.|%s hat %s die Sterne gezeigt. Alle.
hero.superman.line.1|%2$s flew with %1$s. One way.|%2$s ist mit %1$s geflogen. Ohne Rückflug.
hero.superman.line.2|%s dropped %s. From space.|%s hat %s fallen lassen. Aus dem All.
hero.ant.line.0|%2$s was a picnic for the ants of %1$s.|%2$s war ein Picknick für die Ameisen von %1$s.
hero.ant.line.1|Nothing is left of %2$s. %1$s says thanks for the meal.|Von %2$s ist nichts mehr da. %1$s sagt danke fürs Essen.
hero.ant.line.2|%2$s laughed at the little ones of %1$s.|%2$s hat über die Kleinen von %1$s gelacht.
hero.venom.line.0|%s swallowed %s whole.|%s hat %s am Stück verschluckt.
hero.venom.line.1|%2$s belongs to %1$s now.|%2$s gehört jetzt %1$s.
hero.venom.line.2|%s was hungry. %s was close.|%s hatte Hunger. %s war in der Nähe.
''')
x('event.lockout.','''
bend_earth.no_ground|There's nothing to lift here.|Hier gibt es nichts zum Hochheben.
avatar.no_ground|There's nothing to lift here.|Hier gibt es nichts zum Hochheben.
be_enderman.stuck|That one is stuck.|Der sitzt fest.
be_anything.enderman|You're an Enderman!|Du bist ein Enderman!
be_anything.ghast|You're a Ghast!|Du bist ein Ghast!
be_anything.warden|You're a Warden!|Du bist ein Warden!
be_anything.puffer|You're a Pufferfish!|Du bist ein Kugelfisch!
be_anything.slime|You're a Slime! Land on everything|Du bist ein Schleim! Spring auf alles drauf
be_anything.silverfish|You're a Silverfish!|Du bist ein Silberfisch!
be_anything.blaze|You're a Blaze!|Du bist eine Blaze!
be_anything.stuck|That one is stuck.|Der sitzt fest.
be_anything.alone|No copies left.|Keine Kopie mehr da.
be_anything.illusionist|You're an Illusioner!|Du bist ein Illusionist!
be_anything.headless|You're a Headless Skeleton!|Du bist ein Skelett ohne Kopf!
be_anything.sulfur|You're a Sulfur Cube!|Du bist ein Schwefelwürfel!
be_anything.witch|You're a Witch!|Du bist eine Hexe!
be_illusionist.alone|No copies left.|Keine Kopie mehr da.
be_witch.potion|Splash Potion: %s|Wurftrank: %s
be_sulfur.stuck|That one doesn't fit in.|Der passt nicht rein.
be_sulfur.tnt|%s: you're going up in 3 seconds!|%s: In 3 Sekunden gehst du hoch!
be_sulfur.slime|%s: you bounce off everything|%s: Du prallst überall ab
be_sulfur.honey|%s: you stick to walls|%s: Du klebst an Wänden
be_sulfur.magma|%s: whoever touches you burns|%s: Wer dich berührt, brennt
be_sulfur.blue_ice|%s: super slippery, and water freezes|%s: spiegelglatt, und Wasser friert zu
be_sulfur.ice|%s: you slide and knock everyone over|%s: Du rutschst und haust alle um
be_sulfur.mushroom|%s: you slowly heal|%s: Du heilst langsam
be_sulfur.wool|%s: light as a feather|%s: Leicht wie eine Feder
be_sulfur.soul|%s: monsters around you get slow|%s: Monster in deiner Nähe werden langsam
be_sulfur.cactus|%s: don't hug anyone|%s: Bitte niemanden umarmen
be_sulfur.redstone|%s: full power, you're twice as fast|%s: Voller Strom, du bist doppelt so schnell
be_sulfur.glass|%s: monsters can't see you, but one hit and you shatter|%s: Monster sehen dich nicht, aber ein Treffer und du zersplitterst
be_sulfur.obsidian|%1$s: %2$s extra hearts, almost nothing hurts you|%1$s: %2$s Herzen mehr, dir tut fast nichts weh
be_sulfur.sand|%s: heavy, jump on something|%s: schwer, spring mal auf was drauf
be_sulfur.metal|%1$s: %2$s extra hearts, and you land like a hammer|%1$s: %2$s Herzen mehr, und du landest wie ein Hammer
be_sulfur.fast|%s: you roll twice as fast|%s: Du rollst doppelt so schnell
be_sulfur.wood|%s: you're a rubber ball|%s: Du bist ein Flummi
be_sulfur.stone|%1$s: %2$s extra hearts|%1$s: %2$s Herzen mehr
be_sulfur.dirt|%s: you bounce a little|%s: Du hüpfst ein bisschen
be_sulfur.gold|%s: everything lying around flies to you|%s: Alles, was rumliegt, fliegt zu dir
be_sulfur.diamond|%1$s: %2$s extra hearts, and whoever hits you gets hurt more than you|%1$s: %2$s Herzen mehr, und wer dich haut, tut sich selber mehr weh
be_sulfur.emerald|%s: everything you kill drops emeralds|%s: Alles, was du tötest, droppt Smaragde
be_sulfur.wisdom|%s: every landing gives XP|%s: Jede Landung bringt XP
be_sulfur.coal|%s: you smoke so much that monsters go blind|%s: Du qualmst so, dass Monster blind werden
be_sulfur.copper|%s: you attract lightning, and it hits the monsters|%s: Du ziehst Blitze an, und die treffen die Monster
be_sulfur.sponge|%s: water runs away from you|%s: Das Wasser haut vor dir ab
be_sulfur.pumpkin|%s: monsters are scared of you|%s: Monster haben Angst vor dir
be_sulfur.melon|%s: you and everybody near you never get hungry|%s: Du und alle in deiner Nähe werden satt
be_sulfur.hay|%s: every animal follows you|%s: Alle Tiere laufen dir nach
be_sulfur.glow|%s: you see every mob through the walls|%s: Du siehst alle Mobs durch die Wände
be_sulfur.amethyst|%s: every three seconds you ring, and that hurts|%s: Alle drei Sekunden klingelst du, und das tut weh
be_sulfur.sculk|%s: every four seconds you scream like a Warden|%s: Alle vier Sekunden schreist du wie ein Warden
be_sulfur.netherrack|%s: you leave a trail of fire|%s: Du ziehst eine Feuerspur hinter dir her
be_sulfur.end|%s: whoever hits you, you're already gone|%s: Wer dich haut, und zack bist du weg
be_sulfur.green|%s: everything grows where you roll|%s: Wo du langrollst, wächst alles
be_sulfur.note|%s: every landing throws everybody around you into the air|%s: Jede Landung wirft alle um dich rum in die Luft
be_sulfur.snow|%s: you throw snowballs at everything evil|%s: Du wirfst Schneebälle auf alles Böse
be_sulfur.bone|%s: the undead think you're one of them|%s: Untote halten dich für einen von ihnen
be_anything.mage|You're an Evoker!|Du bist ein Magier!
be_anything.wither|You're a Wither!|Du bist ein Wither!
be_anything.creeper|You're a Creeper!|Du bist ein Creeper!
''')
e('''
gamble_upgrade|Upgrade|Upgrade|Sneak, put something in and turn it into something better. Or into nothing.|Schleichen, was reinlegen und was Besseres draus machen. Oder nichts.
gamble_cases|Cases|Cases|Sneak and open crates. Every ore is a key.|Schleichen und Kisten öffnen. Jedes Erz ist ein Schlüssel.
gamble_crash|Crash|Crash|Sneak, put items on the rocket and get out before it blows up.|Schleichen, Items auf die Rakete setzen und raus, bevor sie hochgeht.
gamble_tradeup|Trade-Up|Trade-Up|Sneak and trade five items for a random one.|Schleichen und fünf Items gegen ein zufälliges tauschen.
''')
x('event.lockout.gamble.','''
news|%1$s just won %2$s× %3$s|%1$s hat gerade %2$s× %3$s gewonnen
stake|STAKE|EINSATZ
target|TARGET|ZIEL
chance|CHANCE|CHANCE
payout|PAYOUT|GEWINN
ready|Ready|Bereit
drop|Put an item in|Leg ein Item rein
pick|Pick a target|Such dir ein Ziel aus
hopeless|Your stake is worth more than that|Dein Einsatz ist mehr wert als das
too_few|Too few for that. Click the item again|Zu wenig dafür. Klick nochmal auf das Item
more|Click: one more (Shift: 10)|Klick: eins mehr (Shift: 10)
less|Click: one less (Shift: 10)|Klick: eins weniger (Shift: 10)
search|Search...|Suchen...
nothing|Nothing found|Nichts gefunden
upgrade|Upgrade|Upgrade
spinning|Good luck...|Viel Glück...
won|WON!|GEWONNEN!
lost|Gone.|Weg.
close|Damn, that was close!|Boah, war das knapp!
changed|Your pockets have changed|In deinen Taschen hat sich was geändert
over|The table is closing|Der Tisch macht zu
value|Value: %s|Wert: %s
refused|Can't be put in|Geht hier nicht
shelf|Every ore opens its own case. The rarer the ore, the better the loot.|Jedes Erz öffnet seine eigene Kiste. Je seltener das Erz, desto besser der Inhalt.
choose|CHOOSE A CASE|WÄHL EINE KISTE
crate.copper|Copper Case|Kupferkiste
crate.iron|Iron Case|Eisenkiste
crate.gold|Gold Case|Goldkiste
crate.emerald|Emerald Case|Smaragdkiste
crate.diamond|Diamond Case|Diamantkiste
crate.netherite|Netherite Case|Netheritkiste
contents|CONTENTS|INHALT
key|Put in 1× %s|Leg 1× %s rein
no_key|You need: %s|Dir fehlt: %s
price|PRICE|PREIS
average|ON AVERAGE|IM SCHNITT
open|Open the case|Kiste öffnen
opening|Opening...|Geht auf...
back|All cases|Alle Kisten
owned|You have %s|Du hast %s
best|Best: %s|Bestes: %s
bet|BET|EINSATZ
engaged|ON BOARD|AN BORD
now|YOU'D GET|DU KRIEGST
table|TABLE|TISCH
players|%s on board|%s an Bord
wait|Waiting for the first bet|Wartet auf den ersten Einsatz
start_in|Launch in %s|Start in %s
place|Bet|Setzen
place_later|Bet on the next flight|Auf den nächsten Flug setzen
withdraw|Take it back|Zurücknehmen
out|GET OUT  ×%s|AUSSTEIGEN  ×%s
out_at|You got out at ×%s|Ausgestiegen bei ×%s
crashed|CRASHED|EXPLODIERT
gone|It would have made it to ×%s|Sie wäre bis ×%s gekommen
away|It made it!|Sie hat's geschafft!
next_flight|You're on the next flight|Du bist beim nächsten Flug dabei
contract|CONTRACT ITEMS|DEINE ITEMS
rewards|POSSIBLE REWARDS|MÖGLICHE GEWINNE
fill|Any five items. The better they are, the better the reward.|Egal welche fünf Items. Je besser sie sind, desto besser der Gewinn.
missing|%s more|Noch %s
exchange|Exchange 5 items|5 Items tauschen
exchanging|Exchanging...|Wird getauscht...
''')

e('''
doener_stand|Döner with Everything|Döner mit alles|A döner stand lands next to you. Right-click the seller and pick your 3 favorite extras.|Neben euch landet ein Dönerstand. Rechtsklick auf den Verkäufer, dann suchst du dir 3 Zutaten aus.
silvester|New Year's Eve|Silvester|Midnight comes early. A guy sells firecrackers out of his car.|Es wird schnell Mitternacht. Ein Typ verkauft Böller aus dem Kofferraum.
''')
x('event.lockout.','''
doener_stand.hello0|Hello my friend! One döner?|Hallo mein Freund! Einmal Döner?
doener_stand.hello1|Next, please! What can I get you?|Der Nächste bitte! Was darf's sein?
doener_stand.hello2|Come, come! Fresh off the spit!|Komm, komm! Frisch vom Spieß!
doener_stand.call0|First one is free, boss!|Der erste ist geschenkt, Chef!
doener_stand.call1|With everything?|Mit alles?
doener_stand.call2|Eat here or take away?|Zum Hieressen oder zum Mitnehmen?
doener_stand.call3|You look hungry, my friend.|Du siehst hungrig aus, mein Freund.
doener_stand.yes|Very good. One minute, boss.|Sehr gut. Kommt sofort, Chef.
doener_stand.done0|Here you go! Enjoy!|Bitte schön! Lass es dir schmecken!
doener_stand.done1|With everything and hot, my friend.|Mit alles und scharf, mein Freund.
doener_stand.done2|Napkin? You'll need it.|Serviette? Wirst du brauchen.
doener_stand.gold|Psst. This one is special.|Psst. Der hier ist was Besonderes.
doener_stand.rainbow|Boss ... I don't know what happened there either.|Chef ... ich weiß auch nicht, was da passiert ist.
doener_stand.poor|You can't pay for that.|Das kannst du nicht bezahlen.
doener_stand.bye|Closing time! See you tomorrow!|Feierabend! Bis morgen!
silvester.midnight|Happy New Year!|Frohes neues Jahr!
silvester.hello0|Psst, bro. You need firecrackers?|Psst, Bruder. Brauchst du Böller?
silvester.hello1|Come over, take a look in my trunk.|Komm rüber, guck mal in meinen Kofferraum.
silvester.legal|All totally legal, bro.|Ganz legal, Bruder.
silvester.call0|From Poland. Best quality.|Aus Polen. Beste Qualität.
silvester.call1|The black one? You didn't see that one.|Der Schwarze? Den hast du nicht gesehen.
silvester.call2|Light it, throw it, run. Simple.|Anzünden, werfen, weglaufen. Ganz einfach.
silvester.call3|My cousin still has eight fingers.|Mein Cousin hat noch acht Finger.
silvester.gift|Here, three on the house. To get a taste.|Hier, drei gehen aufs Haus. Zum Probieren.
silvester.sold0|Good man.|Guter Mann.
silvester.sold1|You don't know me, bro.|Du kennst mich nicht, Bruder.
silvester.sold2|Not indoors, okay?|Aber nicht drinnen, ja?
silvester.sold3|No refunds.|Umtausch gibt's nicht.
silvester.sold_big|Bro. BRO. Run far away.|Bruder. BRUDER. Lauf ganz weit weg.
silvester.bye|Police! I mean ... I have to go.|Polizei! Äh ... ich muss los.
silvester.shop|Totally legal|Ganz legal
silvester.mine|Hey! Those are mine, bro. You pay first.|Ey! Das sind meine, Bruder. Erst zahlen.
silvester.thief|I warned you. Come here!|Ich hab dich gewarnt. Komm her!
silvester.hit|Are you serious, bro?!|Ist das dein Ernst, Bruder?!
silvester.dead|Not ... my Corsa ...|Nicht ... mein Corsa ...
silvester.yours|His car is yours now. So is everything in the trunk.|Sein Auto gehört jetzt dir. Und alles im Kofferraum.
''')
x('lockout.','''
stand.vape.today|Fresh today|Heute frisch
stand.vape.special|Specials|Spezial
stand.vape.free0|First vape|Erste Vape
stand.vape.free1|for free!|gratis!
stand.doener.free0|First döner|Erster Döner
stand.doener.free1|for free!|gratis!
stand.boeller|100% legal!|100% legal!
doener.title|DÖNER|DÖNER
doener.motto|Build it yourself|Stell ihn dir zusammen
doener.meat|Filling|Fleisch
doener.extras|Toppings|Belag
doener.sauces|Sauces|Soßen
doener.lasts|Each effect: %s seconds|Jede Wirkung: %s Sekunden
doener.heals|Always heals you completely|Heilt dich immer komplett
doener.free|The first one is free!|Der erste ist geschenkt!
doener.price|Price:|Preis:
doener.order|Order|Bestellen
doener.poor|Not enough|Zu wenig
doener.beef|Veal|Kalb
doener.beef.does|Strength|Stärke
doener.chicken|Chicken|Hähnchen
doener.chicken.does|Speed|Tempo
doener.falafel|Falafel|Falafel
doener.falafel.does|Never hungry|Kein Hunger
doener.salad|Lettuce|Salat
doener.salad.does|Jump higher|Höher springen
doener.tomato|Tomato|Tomate
doener.tomato.does|Extra hearts|Extra-Herzen
doener.onion|Onion|Zwiebel
doener.onion.does|Night vision|Nachtsicht
doener.cucumber|Cucumber|Gurke
doener.cucumber.does|Water breathing|Unterwasseratmung
doener.cabbage|Red cabbage|Rotkohl
doener.cabbage.does|Mine faster|Schneller abbauen
doener.feta|Feta|Feta
doener.feta.does|Less damage|Weniger Schaden
doener.herb|Herbs|Kräuter
doener.herb.does|Regeneration|Regeneration
doener.garlic|Garlic|Knoblauch
doener.garlic.does|Repels monsters|Vertreibt Monster
doener.hot|Hot|Scharf
doener.hot.does|Fire resistance|Feuerschutz
doener.eaten|Tasty! The effects last %2$s seconds.|Lecker! Die Wirkung hält %2$s Sekunden.
doener.again|Döner number %s in a row! Now for %s seconds.|Döner Nummer %s am Stück! Jetzt %s Sekunden lang.
doener.last|Number %s. One more and you'll pop.|Nummer %s. Noch einer und du platzt.
doener.coma|Food coma.|Fresskoma.
doener.rumble|Your stomach did not like that mix ...|Die Mischung war für deinen Magen keine gute Idee ...
car.total|That's a write-off.|Totalschaden.
boeller.gold|Golden %s|%s in Gold
boeller.rainbow|Rainbow %s|%s in Regenbogen
boeller.row|%s in a row! Louder!|%s am Stück! Lauter!
boeller.last|%s in a row. Your ears are starting to ring.|%s am Stück. Deine Ohren fangen an zu pfeifen.
boeller.deaf|WHAT? I CAN'T HEAR YOU!|WAS? ICH HÖR NICHTS!
''')
x('','''
item.lockout.doener|Döner with Everything|Döner mit alles
item.lockout.doener.gold|Golden Döner|Goldener Döner
item.lockout.doener.rainbow|Rainbow Döner|Regenbogen-Döner
item.lockout.lil_pop|Lil' Pop|Lil' Pop
item.lockout.lil_pop.about|Small bang, big push. Breaks nothing.|Kleiner Knall, ordentlicher Schubs. Macht nichts kaputt.
item.lockout.noise_complaint|Noise Complaint|Noise Complaint
item.lockout.noise_complaint.about|Loud. The neighbors are already on the phone.|Laut. Die Nachbarn rufen schon an.
item.lockout.screamer|The Screamer|The Screamer
item.lockout.screamer.about|When it whistles, run. Then nobody sees anything.|Wenn er pfeift, lauf. Danach sieht keiner mehr was.
item.lockout.no_warranty|No Warranty|No Warranty
item.lockout.no_warranty.about|Lots of smoke, lots of push, no returns.|Viel Rauch, viel Wucht, kein Umtausch.
item.lockout.uninstaller|The Uninstaller|The Uninstaller
item.lockout.uninstaller.about|Removes everything. Throw far, run further.|Entfernt alles. Weit werfen, noch weiter rennen.
entity.lockout.doenermann|Döner Man|Dönermann
entity.lockout.boeller_dealer|Totally Legal Dealer|Ganz legaler Händler
entity.lockout.corsa|Car|Auto
entity.lockout.cracker|Firecracker|Böller
''')
e('''
betting|Betting Office|Wettbüro|One question, everybody bets. Whoever is closest gets what the others put in.|Eine Frage, alle wetten. Wer am nächsten dran ist, kriegt den Einsatz der anderen.
rule_vote|Rule Vote|Regel-Abstimmung|Vote on new rules. They all stay until the round is over. The more players, the fewer votes.|Ihr stimmt über neue Regeln ab. Alle bleiben, bis die Runde vorbei ist. Je mehr Spieler, desto weniger Abstimmungen.
bans|Ban Round|Verbotsrunde|Everybody bans something, again and again. For everyone, themselves included. After two minutes it is over.|Jeder verbietet was, immer wieder. Für alle, auch für sich selbst. Nach zwei Minuten ist es vorbei.
''')
x('event.lockout.betting.','''
q.who_death|Who dies next?|Wer stirbt als Nächstes?
q.who_jumps|Who jumps the most in the next %s seconds?|Wer springt in den nächsten %s Sekunden am häufigsten?
q.who_mined|Who mines the most blocks in the next %s seconds?|Wer baut in den nächsten %s Sekunden die meisten Blöcke ab?
q.who_walked|Who walks the furthest in the next %s seconds?|Wer läuft in den nächsten %s Sekunden am weitesten?
q.who_hurt|Who loses the most hearts in the next %s seconds?|Wer verliert in den nächsten %s Sekunden die meisten Herzen?
q.who_kills|Who kills the most in the next %s seconds?|Wer killt in den nächsten %s Sekunden am meisten?
q.who_placed|Who places the most blocks in the next %s seconds?|Wer setzt in den nächsten %s Sekunden die meisten Blöcke?
q.who_sneaked|Who sneaks the longest in the next %s seconds?|Wer schleicht in den nächsten %s Sekunden am längsten?
q.who_punches|Who clicks the most in the next %s seconds?|Wer schlägt in den nächsten %s Sekunden am häufigsten zu?
q.all_jumps|How often will you all jump in the next %s seconds?|Wie oft springt ihr alle zusammen in den nächsten %s Sekunden?
q.all_mined|How many blocks will you all mine in the next %s seconds?|Wie viele Blöcke baut ihr alle zusammen in den nächsten %s Sekunden ab?
q.all_walked|How many blocks will you all walk in the next %s seconds?|Wie viele Blöcke lauft ihr alle zusammen in den nächsten %s Sekunden?
q.all_hurt|How many hearts will you all lose in the next %s seconds?|Wie viele Herzen verliert ihr alle zusammen in den nächsten %s Sekunden?
q.all_kills|How many mobs will you all kill in the next %s seconds?|Wie viele Mobs killt ihr alle zusammen in den nächsten %s Sekunden?
q.all_placed|How many blocks will you all place in the next %s seconds?|Wie viele Blöcke setzt ihr alle zusammen in den nächsten %s Sekunden?
q.all_punches|How often will you all punch in the next %s seconds?|Wie oft schlagt ihr alle zusammen in den nächsten %s Sekunden zu?
n.deaths|Deaths: %s|Tode: %s
n.jumps|Jumps: %s|Sprünge: %s
n.mined|Mined: %s|Abgebaut: %s
n.walked|Blocks walked: %s|Blöcke gelaufen: %s
n.hurt|Hearts lost: %s|Herzen verloren: %s
n.kills|Kills: %s|Kills: %s
n.placed|Placed: %s|Gesetzt: %s
n.sneaked|Seconds sneaked: %s|Sekunden geschlichen: %s
n.punches|Punches: %s|Schläge: %s
self|OR A PIECE OF YOURSELF|ODER EIN STÜCK VON DIR
stat.heart|Heart|Herz
stat.heart.n|-%s|-%s
stat.heart.desc|One heart of your health|Ein Herz von deinem Leben
stat.speed|Speed|Tempo
stat.speed.n|-%s%%|-%s %%
stat.speed.desc|%s percent of your walking speed|%s Prozent von deinem Lauftempo
stat.jump|Jump|Sprung
stat.jump.n|-%s%%|-%s %%
stat.jump.desc|%s percent of your jump strength|%s Prozent von deiner Sprungkraft
stat.attack|Attack|Angriff
stat.attack.n|-%s%%|-%s %%
stat.attack.desc|%s percent of your damage|%s Prozent von deinem Schaden
stat.dig|Digging|Abbau
stat.dig.n|-%s%%|-%s %%
stat.dig.desc|%s percent of your mining speed|%s Prozent von deinem Abbautempo
stat.how|Left click: more, right click: less|Linksklick: mehr, Rechtsklick: weniger
stat.risk|Lose and it's gone until the round ends|Verloren heißt weg bis zum Rundenende
stat.none|You have nothing left to give|Davon hast du nichts mehr übrig
tip_who|YOUR TIP|DEIN TIPP
tip_number|YOUR TIP: CLOSEST WINS|DEIN TIPP: WER NÄHER DRAN IST, GEWINNT
type|Type a number or use the mouse wheel|Zahl eintippen oder Mausrad drehen
need_tip|Pick someone first|Tipp erst auf jemanden
need_stake|Put in at least %s|Setz mindestens %s Wert
place|Place bet|Wetten
pass|I'm out this time|Ich setze diesmal aus
passed|You're sitting this one out|Du setzt aus
back|Take it back|Zurücknehmen
waiting|Your bet is in. Waiting for the others ...|Deine Wette steht. Warte auf die anderen ...
set|All bets are in!|Die Wetten stehen!
off|No bet|Keine Wette
tips|bets on %s|tippt auf %s
on|%1$s: %2$s|%1$s: %2$s
no_one|Nobody|Niemand
right|right|richtig
wrong|wrong|falsch
exact|spot on|genau richtig
off.by|%s off|%s daneben
why.few|Not enough bets. Everybody gets their stuff back.|Zu wenige Wetten. Alle kriegen ihr Zeug zurück.
why.all|All equally right. Everybody gets their stuff back.|Alle gleich gut. Jeder kriegt sein Zeug zurück.
why.nobody|Nobody was right. Everybody gets their stuff back.|Keiner lag richtig. Alle kriegen ihr Zeug zurück.
''')
x('event.lockout.rule_vote.','''
question|Which rule applies from now on?|Welche Regel gilt ab jetzt?
round|Vote %s of %s|Abstimmung %s von %s
applies|This applies from now on!|Das gilt ab jetzt!
waiting|Still thinking: %s|Überlegen noch: %s
next|Next vote in %s s|Nächste Abstimmung in %s s
''')
x('event.lockout.bans.','''
question|What is banned for everyone?|Was ist ab jetzt für alle verboten?
applies|BANNED!|VERBOTEN!
waiting|Still thinking: %s|Überlegen noch: %s
by|by %s|von %s
held|Dropping items is banned!|Wegwerfen ist verboten!
level1|Annoying|Nervig
level2|Mean|Fies
level3|Brutal|Krass
''')
def cards(p,rows):
    for r in rows.strip().split('\n'):
        id,n,nd,t,td=[y.strip() for y in r.split('|')]
        L[p+id]=(n,nd); L[p+id+'.desc']=(t,td)
cards('event.lockout.rule_vote.r.','''
big_mobs|Big Mobs|Große Mobs|All mobs are 1.5 times as big.|Alle Mobs sind 1,5-mal so groß.
small_mobs|Small Mobs|Kleine Mobs|All mobs shrink by a third.|Alle Mobs schrumpfen um ein Drittel.
fast_mobs|Fast Mobs|Flinke Mobs|Mobs run 20% faster.|Mobs laufen 20 % schneller.
slow_mobs|Tired Mobs|Müde Mobs|Mobs run 25% slower.|Mobs laufen 25 % langsamer.
weak_mobs|Weak Mobs|Schwache Mobs|Mobs deal 25% less damage.|Mobs machen 25 % weniger Schaden.
strong_mobs|Strong Mobs|Starke Mobs|Mobs deal 25% more damage.|Mobs machen 25 % mehr Schaden.
no_fall|No Fall Damage|Kein Fallschaden|Falling doesn't hurt.|Runterfallen tut nicht weh.
exploding_arrows|Exploding Arrows|Pfeile explodieren|Every arrow goes off, skeletons' too. Blocks stay whole.|Jeder Pfeil knallt, auch der von Skeletten. Blöcke bleiben heil.
high_jump|Jump Higher|Höher springen|You jump half a block higher.|Du springst einen halben Block höher.
hungry_jump|Jumping Makes Hungry|Springen macht hungrig|Every jump costs a bit of food.|Jeder Sprung kostet etwas Hunger.
no_hunger|No Hunger|Kein Hunger|Your food bar stays as it is.|Deine Hungerleiste bleibt, wie sie ist.
fast_players|Quick Feet|Schnelle Füße|You walk 15% faster.|Du läufst 15 % schneller.
small_players|Shrunk|Geschrumpft|You are a quarter smaller.|Du bist ein Viertel kleiner.
big_players|Grown|Gewachsen|You are a bit bigger, but still fit through doors.|Du bist etwas größer, passt aber noch durch Türen.
less_gravity|Less Gravity|Weniger Schwerkraft|You fall more slowly and jump further.|Du fällst langsamer und springst weiter.
quick_digging|Quick Digging|Schneller abbauen|You mine 50% faster.|Du baust 50 % schneller ab.
more_ore|More Ore|Mehr Erz|Every ore drops one more.|Jedes Erz droppt eins mehr.
double_xp|Double XP|Doppelte XP|All experience counts twice.|Alle Erfahrung zählt doppelt.
long_arms|Longer Arms|Längere Arme|You reach 2 blocks further.|Du kommst 2 Blöcke weiter ran.
hard_hits|Hard Hits|Harte Schläge|Your hits knock back further.|Deine Schläge stoßen weiter weg.
burning_hits|Burning Hits|Brennende Schläge|Your hits set mobs on fire for 2 seconds.|Deine Schläge zünden Mobs für 2 Sekunden an.
healing_kills|Healing Kills|Kills heilen|Every kill heals one heart.|Jeder Kill heilt ein Herz.
strong_hits|Strong Hits|Starke Schläge|You deal 25% more damage.|Du machst 25 % mehr Schaden.
tough_tools|Unbreakable|Unkaputtbar|Tools and armor don't wear out.|Werkzeug und Rüstung nutzen nicht ab.
big_steps|Big Steps|Große Schritte|You walk up blocks without jumping.|Du läufst Blöcke hoch, ohne zu springen.
night_vision|Cat Eyes|Katzenaugen|You can see in the dark.|Du siehst im Dunkeln.
sneaky|Sneaky|Leisetreter|Mobs barely notice you when you sneak.|Beim Schleichen bemerken dich Mobs kaum.
gills|Gills|Kiemen|You can breathe underwater.|Du kannst unter Wasser atmen.
chicken_souls|Chicken Souls|Hühnerseelen|A chicken hatches from every killed mob.|Aus jedem gekillten Mob schlüpft ein Huhn.
twin_mobs|Two for One|Zwei für einen|Every killed mob splits into two tiny ones.|Jeder gekillte Mob teilt sich in zwei winzige.
rocket_hits|Rocket Fists|Raketenfäuste|Your hits send mobs straight up into the sky.|Deine Schläge schießen Mobs senkrecht in den Himmel.
egg_jumps|Egg Jumps|Eiersprünge|You lay an egg with every jump.|Bei jedem Sprung legst du ein Ei.
''')
cards('event.lockout.bans.r.','''
left|Walking Left|Nach links laufen|The key for left does nothing.|Die Taste für links geht nicht.
right|Walking Right|Nach rechts laufen|The key for right does nothing.|Die Taste für rechts geht nicht.
back|Walking Backwards|Rückwärts laufen|No way back, turn around.|Kein Zurück, du musst dich umdrehen.
sneak|Sneaking|Schleichen|Careful at edges.|Vorsicht an Kanten.
drop|Throwing Away|Wegwerfen|What you have, you keep.|Was du hast, behältst du.
pickup|Picking Up|Aufheben|Items stay on the ground.|Items bleiben auf dem Boden liegen.
craft|Crafting|Craften|No crafting table and no result in the inventory.|Keine Werkbank und kein Ergebnis im Inventar.
chest|Opening Chests|Kisten öffnen|Furnaces and barrels stay shut too.|Auch Öfen und Fässer bleiben zu.
door|Opening Doors|Türen öffnen|Trapdoors and gates too.|Auch Falltüren und Zauntore.
look_up|Looking Up|Nach oben gucken|You can't look higher than straight ahead.|Höher als geradeaus geht nicht.
jump|Jumping|Springen|Only in water you still get up.|Nur im Wasser kommst du noch hoch.
sprint|Sprinting|Sprinten|Walking only, whoever is after you.|Nur noch gehen, egal wer hinter dir her ist.
eat|Eating|Essen|Drinking and golden apples too.|Auch Trinken und goldene Äpfel.
place|Placing Blocks|Blöcke setzen|No bridges, no walls.|Keine Brücken, keine Mauern.
shoot|Shooting|Schießen|No bows and nothing to throw, pearls included.|Kein Bogen und nichts zum Werfen, auch keine Perlen.
inventory|Opening the Inventory|Inventar öffnen|You only have your hotbar.|Du hast nur deine Hotbar.
look_down|Looking Down|Nach unten gucken|You no longer see your feet.|Deine Füße siehst du nicht mehr.
slot|Switching Slots|Slot wechseln|Your hand keeps what it holds now.|In der Hand bleibt, was du gerade hältst.
armor|Armor|Rüstung|You can wear it, but it doesn't protect.|Du kannst sie tragen, aber sie schützt nicht.
forward|Walking Forward|Vorwärts laufen|Sideways or backwards only.|Nur noch seitwärts oder rückwärts.
break|Mining|Abbauen|Not a single block breaks.|Kein einziger Block geht kaputt.
hit|Hitting|Schlagen|You can't hit mobs or players.|Du kannst weder Mobs noch Spieler hauen.
heal|Healing|Heilen|Lost hearts stay lost, whatever you take.|Weg ist weg, egal was du nimmst.
stand|Standing Still|Stehen bleiben|You keep walking, like it or not.|Du läufst immer weiter, ob du willst oder nicht.
turn|Turning Left|Nach links drehen|Your head only turns right.|Dein Kopf dreht sich nur noch nach rechts.
use|Right-clicking|Rechtsklick|No eating, no placing, no opening.|Kein Essen, kein Setzen, kein Öffnen.
sight|Seeing Far|Weit gucken|You only see a few blocks.|Du siehst nur noch ein paar Blöcke weit.
''')
e('''
one_hotbar|One Hotbar for All|Eine Hotbar für alle|You all share nine slots. What one holds is gone for the others. In the end everyone gets their own stuff back.|Ihr teilt euch neun Slots. Was einer in der Hand hat, ist bei den anderen weg. Am Ende bekommt jeder sein Zeug zurück.
piggyback|Blind and Strapped On|Blind und festgeklebt|One of you walks but sees nothing. The other rides piggyback and hits the air to show the way.|Einer läuft, sieht aber nichts. Der andere sitzt huckepack und zeigt den Weg, indem er in die Richtung schlägt.
percent|Percent Instead of Hearts|Prozent statt Herzen|Hits don't hurt, they add up. The higher your percent, the further you fly. At 300 you're gone.|Treffer tun nicht weh, sie zählen hoch. Je mehr Prozent, desto weiter fliegst du. Ab 300 bist du weg.
mixed_recipes|Mixed-up Recipes|Vertauschte Rezepte|Every recipe makes something else. Find out what and tell the others.|Jedes Rezept gibt etwas anderes. Findet raus was und sagt es euch.
fat_mobs|FAT Mobs|FETTE Mobs|Everyone is disgustingly fat, you too. More health, slower, and fat mobs drop twice as much. Jump on somebody from above and you hit like a mace: the higher, the harder.|Alle sind eklig fett, du auch. Mehr Leben, dafür langsamer, und fette Mobs droppen doppelt so viel. Spring von oben auf jemanden drauf und du triffst wie mit der Mace: je höher, desto krasser.
double_mobs|Double Monsters|Doppelte Monster|Whatever you hit is there twice, players too. The old one keeps its damage, the new one has full health.|Was du haust, gibt es danach zweimal, auch Mitspieler. Der alte behält den Schaden, der neue hat volle Leben.
surprise_mob|Surprise Mob|Überraschungsmob|Every hit turns the mob into another one. It drops whatever it was at the last hit.|Mit jedem Treffer wird der Mob zu einem anderen. Er droppt das, was er beim letzten Schlag war.
one_enchant|One Enchantment at 255|Ein Zauber auf 255|One of your items gets an enchantment at level 255. Only for now.|Eins deiner Items kriegt eine Verzauberung auf Stufe 255. Aber nur für kurze Zeit.
''')
x('event.lockout.','''
one_hotbar.held|These slots belong to everyone, nothing gets thrown away|Die Slots gehören allen, hier wird nichts weggeworfen
piggyback.walker|You walk. %s shows you the way|Du läufst. %s zeigt dir den Weg
tether.with|You're chained to %s|Du hängst mit %s an einer Kette
throw_homies.stage|STAGE %s|STUFE %s
throw_homies.held|%s is carrying you. Enjoy the view|%s trägt dich. Genieß die Aussicht
throw_homies.slipped|Slipped out of your hands|Aus den Händen gerutscht
throw_homies.thrown|%s flies at stage %s!|%s fliegt mit Stufe %s!
piggyback.guide|You're on %s's back. Hit in the direction to go|Du sitzt auf %s. Schlag in die Richtung, in die es geht
mixed_recipes.found|Found out: %s|Rausgefunden: %s
''')
x('','''
enchantment.level.255|255|255
death.attack.lockout.knockout|%1$s was knocked out of the picture|%1$s wurde aus dem Bild geschlagen
death.attack.lockout.knockout.player|%1$s was knocked out of the picture by %2$s|%1$s wurde von %2$s aus dem Bild geschlagen
''')

e('''
high_five|High Five|High Five|Hit each other at the same moment! The more exact, the longer you're faster and stronger. Hit alone and you only push.|Schlagt euch im selben Moment! Je genauer, desto länger seid ihr schneller und stärker. Schlägt nur einer, schubst er den anderen weg.
growing_tools|The Tool Grows|Das Tool wächst|The more you mine, the bigger your tools get, up to 9x9x9. Every kill makes your blade bigger until it hits everything in front of you. Sneak for single blocks.|Je mehr du abbaust, desto größer werden deine Werkzeuge, bis 9x9x9. Jeder Kill macht deine Klinge größer, bis sie alles vor dir trifft. Schleichen für einzelne Blöcke.
chain_strike|Bam, Bam|Zack, zack|Hit towards an enemy up to 24 blocks away and you're there at once. Don't let the series end. Whoever has lost only falls when it's over.|Schlag in Richtung eines Gegners, bis zu 24 Blöcke weit, und du bist sofort bei ihm. Lass die Serie nicht abreißen. Wer verloren hat, fällt erst um, wenn sie vorbei ist.
feed_friends|No Feeding Yourself|Selber essen verboten|You can only feed others. Right-click a friend with food in your hand.|Du kannst nur andere füttern. Rechtsklick mit Essen auf einen Mitspieler.
look_at_me|Look at Me|Guck mich an|You can only move while a friend looks at you. Looking around and hitting always works.|Du kannst dich nur bewegen, solange dich ein Mitspieler anguckt. Umschauen und schlagen geht immer.
take_that|Take That|Nimm du das|You don't take damage anymore. Whoever stands closest to you does.|Du bekommst keinen Schaden mehr. Den kriegt der Mitspieler, der am nächsten bei dir steht.
swap_bow|Swap Bow|Tauschbogen|You trade places with whoever your bow hits, be it a friend, a cow or a creeper. Arrows are free. No bow? You get one, to keep.|Wen du mit deinem Bogen triffst, mit dem tauschst du den Platz, egal ob Mitspieler, Kuh oder Creeper. Pfeile sind gratis. Hast du keinen Bogen, kriegst du einen und darfst ihn behalten.
regrow|Growing Back|Nachwachsen|Every block you break is back after three seconds, and you keep the drops. Find the best ore, quick!|Jeder abgebaute Block ist nach drei Sekunden wieder da, und die Drops darfst du behalten. Such dir schnell das beste Erz!
''')
x('event.lockout.','''
high_five.tier1|Well ...|Na ja ...
high_five.tier2|Clean!|Sauber!
high_five.tier3|MASSIVE!|HEFTIG!
high_five.tier4|LEGENDARY!|LEGENDÄR!
high_five.exact|Exactly at the same time|Genau gleichzeitig
high_five.apart|%s milliseconds apart|%s Millisekunden auseinander
growing_tools.size|Now %s×%s×%s|Jetzt %s×%s×%s
growing_tools.full|%s×%s×%s! It doesn't get any bigger.|%s×%s×%s! Größer geht es nicht.
growing_tools.blade|Kills: %s. Your blade is growing.|Kills: %s. Deine Klinge wächst.
growing_tools.blade_full|Kills: %s! Now you hit everything in front of you.|Kills: %s! Jetzt triffst du alles vor dir.
chain_strike.fallen|%s at one stroke, %s hits|%s auf einen Streich, %s Treffer
chain_strike.word0|Not bad|Nicht schlecht
chain_strike.word1|Brutal!|Brutal!
chain_strike.word2|Unstoppable!|Nicht zu stoppen!
chain_strike.word3|Superhuman!|Übermenschlich!
chain_strike.word4|GODLIKE!|GÖTTLICH!
feed_friends.self|You can't feed yourself. Aim at a friend!|Selber essen ist verboten. Ziel auf einen Mitspieler!
feed_friends.full|%s is full|%s ist satt
feed_friends.feeds|Open wide, %s!|Mund auf, %s!
feed_friends.fed|%s is feeding you|%s füttert dich
look_at_me.stuck|Nobody is looking at you|Keiner guckt dich an
look_at_me.by|%s is looking at you. Go!|%s guckt dich an. Lauf!
look_at_me.lost|Nobody can see you here. You may walk until someone does.|Hier sieht dich keiner. Du darfst laufen, bis dich wieder jemand sehen kann.
take_that.title|They hurt you|Schaden durch
take_that.none|No damage yet|Noch kein Schaden
swap_bow.swapped|Swapped with %s|Platz getauscht mit %s
swap_bow.over|The magic is gone. The bow is yours.|Der Zauber ist weg. Der Bogen gehört dir.
''')

# The keys of the events, at the bottom left. The keys themselves only where the game has a long name for them.
x('lockout.key.','''
mouse|Mouse|Maus
wheel|Wheel|Mausrad
key.keyboard.left.shift|Shift|Shift
key.keyboard.right.shift|Right Shift|Shift rechts
key.keyboard.left.control|Ctrl|Strg
key.keyboard.right.control|Right Ctrl|Strg rechts
key.keyboard.left.alt|Alt|Alt
key.keyboard.space|Space|Leertaste
key.mouse.left|Left click|Linksklick
key.mouse.right|Right click|Rechtsklick
key.mouse.middle|Middle click|Mittelklick
''')
e('''
ragdoll|Ragdoll|Ragdoll|A hard fall and your body goes limp. Sneak to drop on purpose, and roll down a whole mountain. Hit mobs or friends to send them flying. After a second on the ground everyone gets up again, jump gets you up sooner.|Bei Fallschaden wird dein Körper schlaff. Mit Schleichen lässt du dich selbst fallen und kullerst ganze Berge runter. Mit einem Schlag haust du Mobs und Mitspieler um. Nach einer Sekunde am Boden steht jeder wieder auf, mit Springen geht es schneller.
''')
e('''
bunny_hop|Bunny Hop|Bunny Hop|Jump again right when you land. Every good jump is faster and higher than the last, soon right over the trees. Miss one and it's all gone.|Spring genau beim Landen wieder ab. Mit jedem guten Sprung wirst du schneller und höher, bald über ganze Wälder. Einmal verpasst, und der Schwung ist weg.
arrow_rider|Arrow Rider|Pfeilreiter|Shoot your bow and you sit on the arrow. Steer with your eyes and jump off whenever you like. What it hits gets hurt, and you fly on. Arrows are free, and the bow is yours to keep.|Schieß mit deinem Bogen und du sitzt auf dem Pfeil. Lenk ihn mit der Maus und spring ab, wann du willst. Was er trifft, kriegt den Schaden, und du fliegst weiter. Pfeile sind gratis, den Bogen darfst du behalten.
supersonic|Supersonic|Überschall|Jump twice and you fly. Keep the speed up and you grow jet wings, and at 400 km/h you turn into a flash of light in your own colour. Sprint fires your boost, and flying low fills it up again. Don't crash. The faster, the bigger the bang.|Spring zweimal und du fliegst. Gib Gas, dann wachsen dir Düsenflügel, und ab 400 km/h wirst du zum Lichtblitz in deiner eigenen Farbe. Mit Sprinten zündest du den Schub, und im Tiefflug lädt er schneller. Flieg nirgends gegen. Je schneller, desto größer der Knall.
drone|Drone|Drohne|Put on the goggles and fly off as a drone. Find villages, look into caves and drop TNT. Pull the mouse for flips and roll with left and right. Your body just stands there meanwhile, and your friends can mess with it.|Setz die Brille auf und flieg als Drohne los. Finde Dörfer, guck in Höhlen und wirf TNT ab. Mit der Maus machst du Flips, mit links und rechts Rollen. Dein Körper steht so lange einfach rum, und deine Freunde können Quatsch damit machen.
exoskeleton|Exoskeleton|Exoskeleton|A backpack with eight robot arms. They go on building what you build, drill along with your pickaxe and fight with every weapon from your pockets. Tap sneak and they carry you along walls and ceilings.|Ein Rucksack mit acht Roboterarmen. Sie bauen weiter, was du baust, bohren mit deiner Spitzhacke mit und kämpfen mit allen Waffen aus deinen Taschen. Tipp kurz auf Schleichen, dann tragen sie dich an Wänden und Decken entlang.
''')
x('event.lockout.','''
bunny_hop.perfect|PERFECT|PERFEKT
bunny_hop.good|Good|Gut
bunny_hop.missed|Missed!|Verpasst!
bunny_hop.how|Jump right when you land|Spring genau beim Landen ab
arrow_rider.over|The magic is gone. The bow is yours.|Der Zauber ist weg. Der Bogen gehört dir.
exoskeleton.on|The arms are yours. Build, dig, fight, climb!|Die Arme gehören dir. Bauen, bohren, kämpfen, klettern!
exoskeleton.off|The arms go back in|Die Arme fahren ein
exoskeleton.worn|Your pickaxe is nearly broken, the drills stop|Deine Spitzhacke ist fast kaputt, die Bohrer halten an
exoskeleton.nobody|Nobody here to fight|Hier ist niemand zum Kämpfen
supersonic.free|FREE FLIGHT|FREIFLUG
supersonic.jets|SUPERSONIC|ÜBERSCHALL
supersonic.overload|OVERLOAD|ÜBERLADUNG
supersonic.light|FLASH OF LIGHT|LICHTBLITZ
supersonic.loading|WORLD IS LOADING|WELT LÄDT
supersonic.now_jets|JET WINGS|DÜSENFLÜGEL
supersonic.now_light|FLASH OF LIGHT|LICHTBLITZ
supersonic.height|HEIGHT|HÖHE
supersonic.crash|Crashed at %s km/h!|Einschlag mit %s km/h!
supersonic.clash|Head-on with %s at %s km/h!|Frontal in %s mit zusammen %s km/h!
drone.stand|Stand on the ground first|Stell dich dafür erst auf den Boden
drone.danger|Something attacked your body, so you're back|Dein Körper wurde angegriffen, darum bist du wieder da
drone.found|%s found this with the drone: %s at X %s, Z %s|%s hat mit der Drohne was gefunden: %s bei X %s, Z %s
drone.place.village|Village|Dorf
drone.place.pillager_outpost|Pillager outpost|Plünderer-Außenposten
drone.place.desert_pyramid|Desert temple|Wüstentempel
drone.place.jungle_pyramid|Jungle temple|Dschungeltempel
drone.place.swamp_hut|Witch hut|Hexenhütte
drone.place.igloo|Igloo|Iglu
drone.place.mansion|Woodland mansion|Waldanwesen
drone.place.monument|Ocean monument|Ozeanmonument
drone.place.shipwreck|Shipwreck|Schiffswrack
drone.place.ocean_ruin|Ocean ruin|Ozeanruine
drone.place.ruined_portal|Ruined portal|Zerstörtes Portal
drone.place.stronghold|Stronghold|Festung
drone.place.trial_chambers|Trial chambers|Prüfungskammern
drone.place.ancient_city|Ancient city|Antike Stätte
drone.place.fortress|Nether fortress|Netherfestung
drone.place.bastion_remnant|Bastion|Bastionsruine
drone.place.end_city|End city|Endsiedlung
drone.osd.speed|KM/H|KM/H
drone.osd.height|HEIGHT|HÖHE
drone.osd.home|HOME|HOME
drone.osd.tnt|TNT|TNT
drone.osd.signal|SIGNAL|SIGNAL
drone.osd.night|NIGHT|NACHT
drone.osd.rec|REC|REC
drone.osd.weak|WEAK SIGNAL|SIGNAL SCHWACH
drone.osd.loading|TERRAIN IS LOADING|GELÄNDE LÄDT
drone.osd.battery|BATTERY LOW|AKKU SCHWACH
drone.osd.empty|NO TNT LEFT|KEIN TNT MEHR
drone.osd.lost|SIGNAL LOST|SIGNAL VERLOREN
drone.osd.start|CONNECTING|VERBINDE
drone.osd.place|FOUND: %s|ENTDECKT: %s
drone.osd.carried|%s is carrying you away!|%s trägt dich weg!
drone.osd.poked|%s is hitting your body!|%s haut auf deinen Körper!
drone.osd.hat|You're wearing this now: %s|Du trägst jetzt: %s
drone.osd.attacked|Your body is under attack!|Dein Körper wird angegriffen!
''')
x('lockout.events.hint.','''
go_limp|Go limp|Fallen lassen
maps_zoom|Zoom in and out|Rein und raus zoomen
pop_one|Pop a balloon|Ballon platzen lassen
stay_down|Hold: stay down|Halten: liegen bleiben
get_up|Get up|Aufstehen
knock_over|Knock over|Umhauen
hop|When you land|Beim Landen
jump_off|Jump off|Abspringen
shoot_off|Hold: ride off|Halten: losreiten
hold_on|Hold on|Festhalten
sky_start|Twice: take off|Zweimal: abheben
sky_gas|Faster|Gas geben
sky_up|Straight up|Steil hoch
sky_boost|Boost|Schub
sky_brake|Brake, tight curves|Bremsen, enge Kurven
sky_drop|Stop flying|Fallen lassen
goggles|Goggles on|Brille auf
goggles_off|Goggles off|Brille ab
exo_walk|Tap: arms carry you|Antippen: Arme tragen dich
exo_swing|Climb and swing where you look|Klettern und schwingen, wohin du schaust
exo_down|Tap: let go, hold: down|Antippen: loslassen, halten: runter
exo_build|Hold: arms keep building|Halten: Arme bauen weiter
exo_fight|Arms fight|Arme kämpfen lassen
exo_peace|Put weapons away|Waffen wegstecken
drone_gas|Throttle|Gas
drone_roll|Roll|Rolle
drone_flip|Flip|Flip
drone_cut|Cut throttle|Gas weg
bomb|Drop TNT|TNT abwerfen
drone_hat|Put on their head|Auf den Kopf setzen
drone_carry|Carry|Wegtragen
drone_toss|Throw off|Abwerfen
climb|Hold: climb up|Halten: hochklettern
pull_up|Hold: pull up|Halten: hochziehen
pick_up|Lift|Hochheben
green|Hit the green part|Grün treffen
throw_now|Throw now|Sofort werfen
up|Up|Hoch
down|Down|Runter
leap|Hold: giant leap|Halten: Riesensprung
drop|Drop down|Runterfallen
blink|Teleport|Teleportieren
dash|Dash|Dash
suck|Hold: suck in|Halten: einsaugen
chain|Strike|Zuschlagen
single|Single blocks|Einzelne Blöcke
launch|Let the ball go|Kugel loslassen
lift|Hold: lift|Halten: hochheben
throw|Throw|Werfen
wings|Beat your wings|Flügelschlag
again|Jump again|Nochmal springen
next_wall|To the next wall|Zur nächsten Wand
web|Hold: swing on a web|Halten: am Netz schwingen
cow|Shoot a cow|Kuh schießen
tnt|Throw TNT|TNT werfen
bolt|Lightning|Blitz
high_five|High five|Einschlagen
feed|Feed a friend|Mitspieler füttern
spin|Spin|Drehen
sign|Hold: sign|Halten: unterschreiben
bet|Bet your item|Item setzen
open|Open|Öffnen
answer|Choose an answer|Antwort wählen
shell|Choose a shell|Hütchen wählen
wire|Choose a wire|Kabel wählen
cut|Cut|Durchschneiden
fire|Fire|Abfeuern
pay|Pay|Bezahlen
skip|Skip|Überspringen
point|Show the way|Weg zeigen
shroom|Eat a shroom|Shroom essen
sword|Throw the sword|Schwert werfen
gum|Hold: blow a bubble|Halten: Blase machen
rod|Cast, pull|Auswerfen, ziehen
portal_blue|Blue portal|Blaues Portal
portal_orange|Orange portal|Oranges Portal
shrink|Smaller|Kleiner
grow|Bigger|Größer
self|Hold: yourself|Halten: dich selbst
faster|Faster|Schneller
slower|Slower|Langsamer
five|Hold: 5 steps at once|Halten: 5 auf einmal
slider|Other slider|Anderer Regler
more|More|Mehr
less|Less|Weniger
item|Other item|Anderes Item
foam|Hold: foam|Halten: Schaum
dig|Hold: dig|Halten: graben
light|Hold, then throw|Halten, dann werfen
lay|Hold: put it down|Halten: nur hinlegen
ride|Ride|Fahren
pocket|Put it away|Einpacken
get_off|Get off|Absteigen
scooter_bell|Bell|Klingel
scooter_blink|Turn signal|Blinker
scooter_drift|Drift, turbo|Driften, Turbo
car_horn|Horn|Hupe
car_drift|Handbrake, drift|Handbremse, Driften
surf|In the air: surf|In der Luft: surfen
wither_skull|Shoot skulls|Schädel schießen
wither|Hold: explosion|Halten: Explosion
creeper|Hold: explode|Halten: explodieren
ghast|Fireball|Feuerball
warden|Hold: sonic boom|Halten: Schallstoß
puffer|Hold: blow up|Halten: aufblasen
silverfish|Hold: through stone|Halten: durch Stein
blaze|Three fireballs|Drei Feuerbälle
mage|Fangs|Zähne aus dem Boden
illusionist|Swap with a copy|Mit Kopie tauschen
headless|Throw your head|Kopf werfen
sulfur|Eat a block|Block fressen
witch|Throw a potion|Trank werfen
''')

# the end of a run
x('lockout.run.','''
overview|Overview|Übersicht
titles|Titles|Titel
deaths|Deaths|Tode
time|Run time|Spielzeit
events|Events|Events
deaths_all|Deaths together|Tode zusammen
deadliest|Deadliest event|Tödlichstes Event
deadliest.count|Deaths while it was running: %s|Tode, während es lief: %s
deadliest.none|No event caught anybody|Kein Event hat jemanden erwischt
passed|Mastered|Gemeistert
passed.desc|Tasks of events that worked out|Aufgaben in Events, die geklappt haben
mined|Mined|Abgebaut
mined.desc|Blocks mined|Abgebaute Blöcke
kills|Kills|Kills
kills.desc|Mobs defeated|Besiegte Mobs
deaths_stat|Deaths|Tode
deaths_stat.desc|How often everybody died|Wie oft jeder gestorben ist
distance|Distance|Strecke
distance.desc|Blocks covered, no matter how|Zurückgelegte Blöcke, egal wie
all|Everybody|Alle
during|%s · during %s|%s · bei %s
no_event|%s · without an event|%s · ohne Event
ranking|Deadliest events|Tödlichste Events
log|Who died of what|Wer woran gestorben ist
nobody|Nobody died. Respect!|Niemand ist gestorben. Respekt!
no_titles|Too short for titles. Play a little longer next time.|Zu kurz für Titel. Spielt beim nächsten Mal etwas länger.
unknown|%s died|%s ist gestorben
''')
x('lockout.award.run_','''
master|Event Master|Event-Meister
master.desc|Tasks in events mastered: %s|Aufgaben in Events geschafft: %s
unlucky|Born Unlucky|Pechvogel
unlucky.desc|Died most often: %s|Am häufigsten gestorben: %s
untouched|Indestructible|Unkaputtbar
untouched.desc|Deaths in the whole run: %s|Tode im ganzen Run: %s
escape|Lucky Devil|Glückspilz
escape.desc|Down to the last heart and survived: %s|Beim letzten Herz noch überlebt: %s
hunter|Monster Hunter|Monsterjäger
hunter.desc|Mobs defeated: %s|Besiegte Mobs: %s
miner|Human Excavator|Bagger
miner.desc|Blocks mined: %s|Abgebaute Blöcke: %s
punchbag|Punching Bag|Boxsack
punchbag.desc|Hearts lost: %s|Verlorene Herzen: %s
clumsy|Butterfingers|Tollpatsch
clumsy.desc|Hard landings: %s|Harte Landungen: %s
marathon|Marathon Runner|Marathonläufer
marathon.desc|Blocks covered: %s|Zurückgelegte Blöcke: %s
glutton|Big Eater|Vielfraß
glutton.desc|Things eaten: %s|Gegessen: %s
jumper|Bouncy Ball|Flummi
jumper.desc|Jumps: %s|Sprünge: %s
''')
e('''
mog_battle|Mog Battle|Mog Battle|Sneak and right-click any mob or player. The better face wins, the other one gets hurt.|Schleichen und Rechtsklick auf Mobs oder Spieler. Das bessere Gesicht gewinnt, das andere leidet.
''')
x('event.lockout.mog_battle.','''
late|Too late for another battle.|Zu spät für noch ein Battle.
busy|%s is already in a battle.|%s ist schon in einem Battle.
asked|You challenged %s.|Du hast %s herausgefordert.
gone|Nobody is challenging you any more.|Niemand fordert dich mehr heraus.
refused|%s didn't dare.|%s hat sich nicht getraut.
news|%s mogged %s (%s to %s)|%s hat %s gemoggt (%s zu %s)
aim|%s: Mog Battle|%s: Mog Battle
wants|%s wants to mog you!|%s will dich moggen!
accept|Accept|Annehmen
disclaimer|Based on absolutely no science|Wissenschaftlich absolut wertlos
no_signal|NO SIGNAL|KEIN SIGNAL
winner|MOGGER|MOGGER
scanned|SCANNED|GESCANNT
mogged|MOGGED|MOGGED
total|Total score|Gesamtwert
wait|Chin up...|Kinn hoch...
face|Mapping faces...|Gesichter werden vermessen...
measuring|Measuring...|Messung läuft...
analyse|Analyzing: %s|Analysiere: %s
verdict|And the verdict is...|Und das Urteil lautet...
done|Analysis complete|Analyse fertig
end.win_mob|You mogged %s. It won't survive that.|Du hast %s gemoggt. Das überlebt es nicht.
end.win_player|You mogged %s. Three hearts and one item.|Du hast %s gemoggt. Drei Herzen und ein Item.
end.lose|%s mogged you. That costs three hearts.|%s hat dich gemoggt. Das kostet drei Herzen.
skip|Skip (%s)|Überspringen (%s)
go_on|Continue (%s)|Weiter (%s)
choose|Take one item from %s|Nimm dir ein Item von %s
chooses|%s is choosing one of your items|%s sucht sich eins deiner Items aus
yours|You take this from %s|Das nimmst du %s weg
gone_item|%s takes this from you|Das nimmt dir %s weg
empty|%s has nothing worth taking.|Bei %s gibt es nichts zu holen.
cat.tilt|Canthal Tilt|Canthal Tilt
cat.cheekbones|Cheekbones|Wangenknochen
cat.jawline|Jawline|Jawline
cat.eyes|Eye Area|Augenpartie
cat.symmetry|Facial Symmetry|Symmetrie
cat.proportions|Proportions|Proportionen
cat.aura|Aura|Aura
tilt.low|LOW TILT|LOW TILT
tilt.neutral|NEUTRAL TILT|NEUTRAL TILT
tilt.positive|POSITIVE TILT|POSITIVE TILT
rating.0|Sub 5|Sub 5
rating.1|Normie|Normalo
rating.2|High Tier Normie|High Tier Normie
rating.3|Chadlite|Chadlite
rating.4|Chad|Chad
rating.5|Giga Chad|Giga Chad
''')
x('lockout.events.hint.','''
mog|Mog Battle|Mog Battle
mog_self|Scan yourself|Dich selbst scannen
mog_accept|Accept battle|Battle annehmen
''')
x('','''
death.attack.lockout.mogged|%1$s got mogged|%1$s wurde gemoggt
death.attack.lockout.mogged.player|%1$s got mogged|%1$s wurde gemoggt
''')
for k,en,de in [('asked','Mog challenge','Mog-Herausforderung'),('start','Mog Battle begins','Mog Battle beginnt'),('scan','Face is scanned','Gesicht wird gescannt'),('score','Score lands','Wertung steht'),('tension','Drum roll','Trommelwirbel'),('win','Mogger celebrates','Mogger feiert'),('lose','Someone got mogged','Jemand wurde gemoggt'),('stamp','Stamp slams','Stempel knallt')]: L['subtitles.lockout.mog.'+k]=(en,de)
e('''
diseases|Diseases|Krankheiten|Everybody comes down with something else. Look at the top right to see what you have. Attacks come at random and slow you down, but they never cost hearts.|Jeder kriegt eine andere Krankheit. Oben rechts siehst du, was du hast. Die Anfälle kommen zufällig und bremsen dich, kosten aber nie Herzen.
''')
x('event.lockout.diseases.','''
air|Breath|Luft
winded|Rest!|Pause!
covid|COVID-19|COVID-19
covid.does|Coughing fits. You run out of breath quickly, so take breaks from sprinting.|Hustenanfälle. Beim Rennen geht dir schnell die Luft aus, also mach Pausen.
flu|Flu|Grippe
flu.does|You shiver and sneeze, walk slower and hit and mine more weakly.|Du zitterst und niest, läufst langsamer und schlägst und baust schwächer.
noro|Norovirus|Norovirus
noro.does|Everything turns green. Now and then you have to throw up, which costs food.|Alles wird grün. Ab und zu musst du dich übergeben, das kostet Hunger.
salmonella|Salmonella|Salmonellose
salmonella.does|You get hungry much faster, and stomach cramps hold you up.|Du wirst viel schneller hungrig, und Bauchkrämpfe bremsen dich aus.
pox|Chickenpox|Windpocken
pox.does|Red spots everywhere. While you scratch, you mine and hit more slowly.|Überall rote Punkte. Während du kratzt, baust und schlägst du langsamer.
malaria|Malaria|Malaria
malaria.does|Long waves of fever come and go. During a wave you are slow.|Lange Fieberschübe kommen und gehen. In einem Schub bist du langsam.
lyme|Lyme disease|Borreliose
lyme.does|Your joints go stiff at times. Then you walk slowly and cannot jump.|Zeitweise werden deine Gelenke steif. Dann gehst du langsam und kannst nicht springen.
mono|Mononucleosis|Pfeiffersches Drüsenfieber
mono.does|Worn out. You can only sprint for a very short time and mine more slowly.|Total erschöpft. Du kannst nur sehr kurz rennen und baust langsamer ab.
tetanus|Tetanus|Tetanus
tetanus.does|Short muscle cramps jerk you around and stop you in your tracks.|Kurze Muskelkrämpfe rucken an dir und halten dich fest.
hiv|HIV/AIDS|HIV/AIDS
hiv.does|Weakened immune system. Bad effects last longer and you heal more slowly.|Geschwächte Abwehr. Schlechte Effekte wirken länger, und du heilst langsamer.
rabies|Rabies|Tollwut
rabies.does|You hit harder and get hungry faster. At times you leap forward, and water scares you.|Du schlägst härter und wirst schneller hungrig. Manchmal springst du einfach los, und Wasser macht dir Angst.
plague|Plague|Pest
plague.does|You break down at times. Friends close by have to cough as well, so keep your distance.|Du brichst manchmal zusammen. Wer nah bei dir steht, muss mithusten, also halt Abstand.
sleeping|Sleeping sickness|Schlafkrankheit
sleeping.does|You nod off again and again. A hit wakes you up right away.|Du nickst immer wieder ein. Ein Treffer weckt dich sofort.
hiccups|Hiccups|Schluckauf
hiccups.does|Every few seconds a little hop. It interrupts you while eating and drinking.|Alle paar Sekunden ein kleiner Hüpfer. Beim Essen und Trinken kommt er dir dazwischen.
measles|Measles|Masern
measles.does|The sun blinds you. In caves, in the shade and at night you are much better off.|Die Sonne blendet dich. In Höhlen, im Schatten und nachts geht es dir viel besser.
migraine|Migraine|Migräne
migraine.does|Your head pounds and you see zigzags. Sprinting brings the next attack sooner.|Dein Kopf hämmert, und du siehst Zacken. Wer rennt, kriegt den nächsten Anfall früher.
vertigo|Vertigo|Drehschwindel
vertigo.does|Everything spins, and your feet carry you off to the side. Mind the edges.|Alles dreht sich, und deine Füße tragen dich zur Seite. Pass an Kanten auf.
gas|Gas|Blähungen
gas.does|Now and then it pushes you forward. Anybody behind you has to cough.|Ab und zu schiebt es dich nach vorne. Wer in der Nähe steht, muss husten.
hayfever|Hay fever|Heuschnupfen
hayfever.does|You sneeze yourself backward. Grass and flowers make it come more often.|Du niest dich nach hinten weg. Auf Gras und bei Blumen kommt es öfter.
gout|Gout|Gicht
gout.does|Your foot hurts and you hop on one leg. Every landing makes the next attack come sooner.|Dein Fuß tut weh, und du hüpfst auf einem Bein. Jede Landung bringt den nächsten Anfall näher.
dementia|Dementia|Demenz
dementia.does|You forget what you have. Slots suddenly look empty, until you click on them.|Du vergisst, was du dabeihast. Slots sehen plötzlich leer aus, bis du draufklickst.
now.cough|Coughing fit!|Hustenanfall!
now.sneeze|Achoo!|Hatschi!
now.shiver|Chills|Schüttelfrost
now.vomit|Throwing up!|Du musst dich übergeben!
now.cramp|Stomach cramps|Bauchkrämpfe
now.scratch|So itchy!|Das juckt!
now.fever|Wave of fever|Fieberschub
now.stiff|Stiff joints|Steife Gelenke
now.yawn|So tired|So müde
now.spasm|Muscle cramp!|Muskelkrampf!
now.weak|Weak|Schwächeanfall
now.lunge|Attack!|Angriff!
now.collapse|You break down|Du brichst zusammen
now.doze|Nodding off|Eingenickt
now.hic|Hic!|Hicks!
now.glare|Too bright!|Viel zu hell!
now.throb|Throbbing head|Pochender Kopf
now.spin|Everything spins|Alles dreht sich
now.blow|Oops!|Ups!
now.sneezes|Achoo! Achoo!|Hatschi! Hatschi!
now.hop|My foot!|Mein Fuß!
now.forget|Where did I put it?|Wo hab ich das bloß?
''')
e('''
nanobots|Nanobots|Nanobots|720 tiny robots do what you say. Press the nanobot key to give them orders.|720 winzige Roboter hören auf dich. Mit der Nanobot-Taste gibst du ihnen Befehle.
''')
x('event.lockout.nanobots.','''
menu|Command the nanobots|Nanobots steuern
hud|NANOBOTS|NANOBOTS
task.mine|Mining|Bergbau
task.wood|Wood|Holz
task.food|Food|Essen
task.hunt|Hunt|Jagen
task.find|Find item|Item suchen
task.defend|Defense|Schutz
task.recall|Recall|Rückruf
task.idle|With you|Bei dir
task.armor|Armor|Rüstung
prey.monsters|Monsters|Monster
prey.animals|Animals|Tiere
prey.both|Both|Beides
doing.waiting|ready|bereit
doing.searching|searching|sucht
doing.moving|on the way|unterwegs
doing.working|working|arbeitet
doing.carrying|carrying it to you|bringt es dir
doing.nothing|nothing found here|hier nichts gefunden
doing.guarding|protecting you|passt auf dich auf
doing.covering|covering you|schützt dich
groups|Groups|Gruppen
group|Group %s|Gruppe %s
all|All groups|Alle Gruppen
choose|All bots|Alle Bots
back|Back|Zurück
tip.none|Pick a job. With several groups, pick the group first.|Such eine Aufgabe aus. Bei mehreren Gruppen erst die Gruppe anklicken.
tip.mine|Digs out ores and brings them to you|Baut Erze ab und bringt sie dir
tip.wood|Fells whole trees and brings the wood|Fällt ganze Bäume und bringt das Holz
tip.food|Harvests fields and berries, hunts animals if there are none|Erntet Felder und Beeren, sonst werden Tiere gejagt
tip.hunt|Chases what you choose and brings the loot|Jagt, was du willst, und bringt die Beute
tip.find|Looks for one item in the area|Sucht ein bestimmtes Item in der Gegend
tip.defend|Becomes your armor, blocks arrows and hits attackers|Wird deine Rüstung, wehrt Pfeile ab und schlägt Angreifer
tip.recall|Everybody back to you|Alle zurück zu dir
tip.search|Marked in blue: already seen nearby|Blau markiert: schon in der Nähe gesehen
find|Find item|Item suchen
search|Search...|Suchen...
scanning|The bots are still looking around...|Die Bots schauen sich noch um...
unknown|No such item|So ein Item gibt es nicht
meters|%s blocks away|%s Blöcke entfernt
not_seen|not seen nearby|in der Nähe nicht gesehen
''')
x('lockout.events.hint.','''
nano|command the nanobots|Nanobots steuern
''')
L['key.lockout.swarm']=('Command nanobots (Random Events)','Nanobots steuern (Random Events)')
e('''
gene_lab|Gene Lab|Genlabor|A doctor appears in front of you. Sit down on his chair and pick a new gene. It stays until the end.|Vor dir taucht ein Doktor auf. Setz dich auf seinen Stuhl und such dir ein neues Gen aus. Es bleibt bis zum Ende.
''')
x('event.lockout.gene_lab.','''
hello0|Ah, fresh material! Please have a seat.|Ah, frisches Material! Bitte nehmen Sie Platz.
hello1|The doctor will see you now. I am the doctor.|Der Nächste bitte! Der Nächste sind Sie.
hello2|Just a tiny little gene. You won't feel a thing!|Nur ein klitzekleines Gen. Tut gar nicht weh!
call0|The chair won't bite.|Der Stuhl beißt nicht.
call1|All of my patients are still alive. Mostly.|Meine Patienten leben alle noch. Meistens.
call2|Do you have an appointment? Never mind!|Haben Sie einen Termin? Ach, egal!
bye|Last call! My shift is almost over.|Letzte Chance! Ich habe gleich Feierabend.
sit0|Lean back and relax. Say aaah!|Zurücklehnen und entspannen. Sagen Sie mal Aaah!
sit1|Let me have a look at you...|Dann schauen wir mal...
queue|One at a time! You have a chair of your own.|Immer einer nach dem anderen! Sie haben einen eigenen Stuhl.
work0|Excellent choice! Good night.|Ausgezeichnete Wahl! Gute Nacht.
work1|Hold still. This has almost never gone wrong.|Stillhalten. Das ist fast noch nie schiefgegangen.
work2|Scalpel! Oh, right, I'm alone.|Skalpell! Ach so, ich bin ja allein.
no|Too scared? I'll wait a little.|Doch zu viel Angst? Ich warte noch ein bisschen.
done0|Beautiful! No refunds.|Wunderschön! Umtausch ausgeschlossen.
done1|It worked! I mean: of course it worked.|Es hat geklappt! Ich meine: natürlich hat es geklappt.
done2|My masterpiece! Bye!|Mein Meisterwerk! Tschüss!
not_yours|This chair is for somebody else|Dieser Stuhl ist für jemand anderen
perfect|There is nothing left to improve about you|An dir gibt es nichts mehr zu verbessern
''')
x('entity.lockout.','''
gene_doctor|Doctor|Doktor
gene_chair|Doctor's Chair|Arztstuhl
''')
x('lockout.events.hint.','''
gene_sit|sit down|hinsetzen
gene_up|get up|aufstehen
''')
x('lockout.gene.','''
title|GENE LAB|GENLABOR
motto|Choose one gene. It stays until the end of the run.|Such dir ein Gen aus. Es bleibt bis zum Ende.
hint|Hover over an icon|Fahr mit der Maus über ein Symbol
hint.sub|The strand stops while you look|Der Strang hält an, solange du schaust
take|Click to splice|Klicken zum Einpflanzen
patient|PATIENT|PATIENT
owned|Your genes|Deine Gene
none|All original|Noch alles original
cancel|Better not|Lieber nicht
left|%s left|noch %s
muscles|Muscle Mountain|Muskelberg
muscles.look|Bulging biceps, a six pack and thick veins|Fetter Bizeps, Sixpack und dicke Adern
cheetah|Cheetah Legs|Gepardenbeine
cheetah.look|Spots on your arms, round ears and a tail|Flecken an den Armen, runde Ohren und Schwanz
frog|Frog Thighs|Froschschenkel
frog.look|Green hands and eyes on top of your head|Grüne Hände und Augen oben auf dem Kopf
turtle|Turtle Shell|Schildkrötenpanzer
turtle.look|A shell grows on your back|Auf deinem Rücken wächst ein Panzer
shark|Shark Gills|Haikiemen
shark.look|Fins on your back and your arms|Flossen am Rücken und an den Armen
gorilla|Gorilla Arms|Gorillaarme
gorilla.look|Thick fur on your forearms|Dichtes Fell an den Unterarmen
mole|Mole Claws|Maulwurfskrallen
mole.look|Curved claws and a pink nose|Gebogene Krallen und eine rosa Nase
elephant|Elephant Heart|Elefantenherz
elephant.look|Trunk, small tusks and big ears|Rüssel, kleine Stoßzähne und große Ohren
mouse|Mouse Size|Mausgröße
mouse.look|You shrink and grow ears and a tail|Du schrumpfst und bekommst Ohren und Schwanz
giraffe|Giraffe Neck|Giraffenhals
giraffe.look|A longer neck with a pattern|Ein längerer Hals mit Muster
bird|Hollow Bones|Vogelknochen
bird.look|Small wings of real feathers|Kleine Flügel aus echten Federn
yeti|Yeti Fur|Yetifell
yeti.look|White fur on your shoulders and small horns|Weißes Fell an den Schultern und kleine Hörner
scorpion|Scorpion Sting|Skorpionstachel
scorpion.look|A tail with a sting above your head|Ein Schwanz mit Stachel über deinem Kopf
brain|Mastermind|Superhirn
brain.look|Your brain needs more room|Dein Gehirn braucht mehr Platz
rhino|Rhino Skull|Nashornschädel
rhino.look|A curved horn on your nose|Ein gebogenes Horn auf der Nase
owl|Owl Eyes|Eulenaugen
owl.look|Amber eyes under feathered brows|Bernsteinaugen unter Federbrauen
axolotl|Axolotl Blood|Axolotlblut
axolotl.look|Feathery gills and a small tail|Federkiemen und ein kleiner Schwanz
hands|Giant Hands|Riesenhände
hands.look|Huge hands with real fingers|Riesige Hände mit echten Fingern
head|Big Head|Dickkopf
head.look|Your head gets clearly bigger|Dein Kopf wird deutlich größer
legs|Long Legs|Lange Beine
legs.look|You stand taller than everybody else|Du überragst alle anderen
arms|Four Arms|Vier Arme
arms.look|A second pair of arms below your own|Ein zweites Paar Arme unter deinen eigenen
eye|Third Eye|Drittes Auge
eye.look|An eye on your forehead that looks around|Ein Auge auf der Stirn, das sich umschaut
crystal|Crystal Skin|Kristallhaut
crystal.look|Shining crystals break through your skin|Leuchtende Kristalle brechen durch deine Haut
ember|Lava Blood|Lavablut
ember.look|Glowing cracks run through your skin|Glühende Risse ziehen durch deine Haut
glow|Glow Cells|Leuchtzellen
glow.look|Patterns that pulse in the dark|Muster, die im Dunkeln pulsieren
plant|Green Thumb|Pflanzengene
plant.look|Leaves and flowers grow on you|Blätter und Blüten wachsen auf dir
horns|Ram Horns|Widderhörner
horns.look|Two heavy horns curl around your ears|Zwei schwere Hörner rollen sich um deine Ohren
dragon|Dragon Wings|Drachenflügel
dragon.look|Leathery wings that open in the air|Lederflügel, die sich in der Luft öffnen
tentacles|Tentacles|Tentakel
tentacles.look|Four tentacles writhe on your back|Vier Tentakel schlängeln sich an deinem Rücken
metal|Metal Arm|Metallarm
metal.look|Your right arm is all steel and light|Dein rechter Arm ist aus Stahl und leuchtet
spider|Spider Legs|Spinnenbeine
spider.look|Four long legs grow out of your back|Vier lange Beine wachsen aus deinem Rücken
antlers|Antlers|Hirschgeweih
antlers.look|Mighty antlers with many tips|Ein mächtiges Geweih mit vielen Enden
fox|Fox Tail|Fuchsschwanz
fox.look|A bushy tail and pointed ears|Ein buschiger Schwanz und spitze Ohren
bones|Bone Armor|Knochenpanzer
bones.look|Your ribs grow around the outside|Deine Rippen wachsen außen um dich herum
storm|Lightning Hair|Blitzhaare
storm.look|Your hair stands up and throws sparks|Deine Haare stehen hoch und sprühen Funken
''')
x('lockout.gene.stat.','''
damage.up|%s more damage|%s mehr Schaden
damage.down|%s less damage|%s weniger Schaden
knock.up|Your hits throw enemies back further|Deine Schläge werfen Gegner weiter weg
knock.down|Your hits barely push anyone|Deine Schläge schubsen kaum
attack_speed.up|%s faster attacks|%s schneller zuschlagen
attack_speed.down|%s slower attacks|%s langsamer zuschlagen
speed.up|%s faster on your feet|%s schneller laufen
speed.down|%s slower on your feet|%s langsamer laufen
jump.up|%s stronger jumps|%s mehr Sprungkraft
jump.down|%s weaker jumps|%s weniger Sprungkraft
safe_fall.up|Fall %s blocks further without damage|%s Blöcke tiefer fallen ohne Schaden
safe_fall.down|Fall damage starts %s blocks earlier|Fallschaden schon %s Blöcke früher
armor.up|%s armor points|%s Rüstungspunkte
armor.down|%s armor points|%s Rüstungspunkte
steady.up|%s less knockback for you|%s weniger Rückstoß für dich
steady.down|%s more knockback for you|%s mehr Rückstoß für dich
hearts.up|%s extra hearts|%s Herzen mehr
hearts.up.one|%s extra heart|%s Herz mehr
hearts.down|%s hearts less|%s Herzen weniger
hearts.down.one|%s heart less|%s Herz weniger
swim.up|Move much faster under water|Unter Wasser viel schneller
swim.down|Slower under water|Unter Wasser langsamer
breath.up|Hold your breath much longer|Viel länger die Luft anhalten
breath.down|You run out of air sooner|Die Luft reicht kürzer
wet_dig.up|Dig fast under water|Unter Wasser schnell abbauen
wet_dig.down|Dig slowly under water|Unter Wasser langsam abbauen
reach.up|Reach %s blocks further|%s Blöcke weiter greifen
reach.down|Reach %s blocks less|%s Blöcke kürzer greifen
hit_reach.up|Hit %s blocks further|%s Blöcke weiter schlagen
hit_reach.down|Hit %s blocks less far|%s Blöcke kürzer schlagen
dig.up|%s faster digging|%s schneller abbauen
dig.down|%s slower digging|%s langsamer abbauen
sneak.up|%s faster sneaking|%s schneller schleichen
sneak.down|%s slower sneaking|%s langsamer schleichen
step.up|Walk up blocks without jumping|Blöcke hochlaufen ohne zu springen
step.down|Slabs become obstacles|Stufen werden zum Hindernis
burn.up|Burn %s shorter|%s kürzer brennen
burn.down|Burn %s longer|%s länger brennen
fall.up|%s less fall damage|%s weniger Fallschaden
fall.down|%s more fall damage|%s mehr Fallschaden
glide.up|%s lighter: jump higher, fall slower|%s leichter: höher springen, langsamer fallen
glide.down|%s heavier|%s schwerer
small.up|%s smaller and harder to hit|%s kleiner und schwer zu treffen
small.down|%s bigger and easy to hit|%s größer und leicht zu treffen
hunger.up|Hungry %s slower|%s langsamer hungrig
hunger.down|Hungry %s faster|%s schneller hungrig
venom.up|%s of your hits poison|%s deiner Treffer vergiften
venom.down|Poison hurts more|Gift tut mehr weh
wisdom.up|%s more experience|%s mehr Erfahrung
wisdom.down|%s less experience|%s weniger Erfahrung
night.up|See in the dark|Im Dunkeln sehen
night.down|See badly in the dark|Im Dunkeln schlecht sehen
heal.up|Wounds slowly close by themselves|Wunden heilen langsam von selbst
heal.down|Wounds heal slower|Wunden heilen langsamer
''')
