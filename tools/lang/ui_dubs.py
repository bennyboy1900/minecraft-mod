# The event in which everybody dubs a sound. The ids are the ones in DubSounds.java.
L={}
def x(p,rows):
    for r in rows.strip().split('\n'):
        k,a,b=[y.strip() for y in r.split('|')]
        L[p+k]=(a,b)
x('event.lockout.','''
voice_over|Voice-Over|Synchronsprecher
voice_over.desc|Everybody dubs three sounds of the game with their own voice. That's how they sound for all of you until the round ends.|Jeder spricht drei Sounds aus dem Spiel selbst nach. So klingen sie dann für alle bis zum Ende der Runde.
''')
x('event.lockout.voice_over.','''
original|Original|Original
yours|Your recording|Deine Aufnahme
hint.start|Listen, then do it yourself|Hör ihn dir an und mach ihn dann nach
hint.opening|Microphone is starting ...|Mikrofon startet ...
hint.recording|Make the sound!|Mach den Sound!
hint.take|That's how everyone will hear it|So hören ihn gleich alle
hint.silent|I heard nothing. Is that the right microphone?|Ich hab nichts gehört. Ist das richtige Mikrofon an?
hint.no_mic|The microphone won't start. Try another one below.|Das Mikrofon geht nicht an. Probier unten ein anderes.
hint.waiting|It's in. Waiting for the others: %s|Ist drin. Warte noch auf: %s
hint.passed|You're sitting this one out. Waiting for: %s|Du setzt aus. Warte noch auf: %s
accurate|%s%% accurate|%s%% accurate
record|Record|Aufnehmen
stop|Stop|Stopp
again|Again|Nochmal
next|Next sound|Nächster Sound
send|Done|Fertig
pass|Without me|Ohne mich
mic|Microphone: %s|Mikrofon: %s
mic.default|Default|Standard
mic.change|Click to switch|Klicken zum Wechseln
as|%1$s: %2$s|%1$s: %2$s
now|This is how it sounds from now on!|So klingt das ab jetzt!
stays|This stays until the round ends|Das bleibt bis zum Ende der Runde
nobody|Nobody dared. Everything sounds as always.|Keiner hat sich getraut. Alles klingt wie immer.
''')
x('event.lockout.voice_over.s.','''
door_open|Door opens|Tür geht auf
door_close|Door closes|Tür geht zu
gate_open|Fence gate|Zauntor
chest_open|Chest opens|Truhe geht auf
chest_close|Chest closes|Truhe geht zu
barrel|Barrel|Fass
button|Button is pressed|Knopf wird gedrückt
lever|Lever|Hebel
plate|Pressure plate|Druckplatte
piston|Piston|Kolben
furnace|Furnace crackles|Ofen knistert
fire|Fire burns|Feuer brennt
extinguish|Hisses out|Zischt aus
lava|Lava bubbles|Lava blubbert
water|Water flows|Wasser plätschert
glass|Glass breaks|Glas zerbricht
anvil|Anvil is used|Amboss wird benutzt
enchanting|Enchanting|Verzaubern
crop_break|Harvesting wheat|Weizen ernten
crop_plant|Planting seeds|Samen pflanzen
wood_break|Wood breaks|Holz geht kaputt
wood_hit|Chopping wood|Holz hacken
wood_place|Placing wood|Holz setzen
wood_step|Steps on wood|Schritte auf Holz
stone_break|Stone breaks|Stein geht kaputt
stone_hit|Mining stone|Stein abbauen
stone_place|Placing stone|Stein setzen
stone_step|Steps on stone|Schritte auf Stein
deepslate_break|Deepslate breaks|Tiefenschiefer geht kaputt
deepslate_hit|Mining deepslate|Tiefenschiefer abbauen
deepslate_step|Steps on deepslate|Schritte auf Tiefenschiefer
grass_break|Grass breaks|Gras geht kaputt
grass_step|Steps on grass|Schritte auf Gras
gravel_break|Dirt breaks|Erde geht kaputt
gravel_hit|Digging dirt|Erde graben
gravel_step|Steps on dirt|Schritte auf Erde
sand_break|Sand breaks|Sand geht kaputt
sand_step|Steps on sand|Schritte auf Sand
snow_step|Steps on snow|Schritte auf Schnee
wool_place|Wool|Wolle
ladder|Climbing a ladder|Leiter hochklettern
netherrack_break|Netherrack breaks|Netherrack geht kaputt
netherrack_step|Steps on netherrack|Schritte auf Netherrack
soul_sand|Steps on soul sand|Schritte auf Seelensand
click|Click in a menu|Klick im Menü
pickup|Picking up an item|Item aufheben
item_break|Tool breaks|Werkzeug geht kaputt
xp|Collecting XP|XP einsammeln
levelup|Level up|Level aufgestiegen
eat|Eating|Essen
drink|Drinking|Trinken
burp|Burping|Rülpsen
player_hurt|Player gets hurt|Spieler kriegt Schaden
player_burn|Player burns|Spieler brennt
player_death|Player dies|Spieler stirbt
small_fall|Small fall|Kleiner Sturz
big_fall|Big fall|Tiefer Sturz
splash|Splash into water|Ins Wasser platschen
swim|Swimming|Schwimmen
paddle|Rowing a boat|Boot rudern
hit_strong|Hitting something|Zuschlagen
hit_crit|Critical hit|Kritischer Treffer
hit_sweep|Sweeping sword|Schwerthieb
hit_knockback|Knockback hit|Schlag mit Rückstoß
bow|Shooting a bow|Bogen schießen
arrow_hit|Arrow lands|Pfeil schlägt ein
arrow_ding|Arrow hits its target|Pfeil trifft Ziel
shield|Shield blocks|Schild blockt
armor|Putting on armor|Rüstung anziehen
bucket_fill|Filling a bucket|Eimer füllen
bucket_empty|Emptying a bucket|Eimer ausleeren
flint|Flint and steel|Feuerzeug
hoe|Tilling soil|Feld umgraben
bone_meal|Bone meal|Knochenmehl
pearl|Throwing something|Etwas werfen
fuse|TNT is lit|TNT zündet
explosion|Explosion|Explosion
teleport|Teleporting|Teleport
zombie|Zombie groans|Zombie stöhnt
zombie_hurt|Zombie gets hurt|Zombie kriegt Schaden
zombie_death|Zombie dies|Zombie stirbt
skeleton|Skeleton rattles|Skelett klappert
skeleton_hurt|Skeleton gets hurt|Skelett kriegt Schaden
skeleton_death|Skeleton dies|Skelett stirbt
creeper|Creeper hisses|Creeper zischt
creeper_hurt|Creeper gets hurt|Creeper kriegt Schaden
creeper_death|Creeper dies|Creeper stirbt
spider|Spider hisses|Spinne faucht
spider_hurt|Spider gets hurt|Spinne kriegt Schaden
spider_death|Spider dies|Spinne stirbt
enderman|Enderman mumbles|Enderman murmelt
enderman_scream|Enderman screams|Enderman schreit
enderman_hurt|Enderman gets hurt|Enderman kriegt Schaden
witch|Witch giggles|Hexe kichert
drowned|Drowned gurgles|Ertrunkener gurgelt
slime|Slime squishes|Schleim glibbert
bat|Bat squeaks|Fledermaus fiept
cow|Cow moos|Kuh muht
cow_hurt|Cow gets hurt|Kuh kriegt Schaden
pig|Pig oinks|Schwein grunzt
pig_hurt|Pig gets hurt|Schwein kriegt Schaden
piglet|Piglet squeals|Ferkel quiekt
sheep|Sheep bleats|Schaf mäht
sheep_hurt|Sheep gets hurt|Schaf kriegt Schaden
shears|Shearing a sheep|Schaf scheren
chicken|Chicken clucks|Huhn gackert
chicken_hurt|Chicken gets hurt|Huhn kriegt Schaden
chick|Chick peeps|Küken piept
egg|Chicken lays an egg|Huhn legt ein Ei
wolf|Wolf barks|Wolf bellt
wolf_hurt|Wolf gets hurt|Wolf kriegt Schaden
cat|Cat meows|Katze miaut
horse|Horse neighs|Pferd wiehert
gallop|Horse gallops|Pferd galoppiert
squid|Squid swims|Tintenfisch schwimmt
villager|Villager mumbles|Dorfbewohner brummt
villager_yes|Villager agrees|Dorfbewohner stimmt zu
villager_no|Villager refuses|Dorfbewohner lehnt ab
villager_hurt|Villager gets hurt|Dorfbewohner kriegt Schaden
golem|Iron golem strikes|Eisengolem schlägt zu
golem_step|Iron golem walks|Eisengolem läuft
pillager|Pillager mumbles|Plünderer murmelt
piglin|Piglin snorts|Piglin schnaubt
piglin_angry|Piglin gets angry|Piglin wird sauer
zombified_piglin|Zombified piglin grunts|Zombie-Piglin grunzt
zombified_angry|Zombified piglin gets angry|Zombie-Piglin wird sauer
hoglin|Hoglin growls|Hoglin knurrt
ghast|Ghast cries|Ghast weint
ghast_scream|Ghast screams|Ghast schreit
fireball|Fireball flies|Feuerball fliegt
blaze|Blaze breathes|Lohe atmet
blaze_hurt|Blaze gets hurt|Lohe kriegt Schaden
strider|Strider warbles|Schreiter trällert
''')
