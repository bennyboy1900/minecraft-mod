# Spells by voice. The words one has to say are in Spell.java, here are only the names that are shown.
L={}
def x(p,rows):
    for r in rows.strip().split('\n'):
        k,a,b=[y.strip() for y in r.split('|')]
        L[p+k]=(a,b)
x('event.lockout.','''
spells|Magic words|Zaubersprüche
spells.desc|Say "fire" and you spit fire. There are 62 spells, and you have to find out which. Just try words, in German or English!|Sag „Feuer“ und du spuckst Feuer. Es gibt 62 Sprüche, und welche das sind, müsst ihr selbst rausfinden. Probiert einfach Wörter aus, Deutsch oder Englisch!
''')
x('event.lockout.spells.','''
mic|You're about to cast spells with it|Damit wird gleich gezaubert
go|Say a spell!|Sag einen Zauberspruch!
found|New in the book!|Neu im Zauberbuch!
book|Spell book|Zauberbuch
hint|Hint: try "%s"|Tipp: Sag mal „%s“
wait|in %s s|in %s s
fizzle|fizzles out|verpufft
best|The greatest wizards|Die größten Zauberer
total|%s of %s spells found|%s von %s Sprüchen gefunden
''')
x('event.lockout.spells.spell.','''
fire|Fire breath|Feuer
fireball|Fireball|Feuerball
lava|Lava|Lava
ice|Ice spikes|Eiszacken
snow|Blizzard|Schneesturm
water|Water whip|Wasserpeitsche
lightning|Lightning|Blitz
thunder|Thunderstorm|Gewitter
wind|Gust of wind|Windstoß
tornado|Tornado|Tornado
quake|Earthquake|Erdbeben
rock|Boulder|Felsbrocken
meteor|Meteor|Meteor
laser|Laser eyes|Laseraugen
arrows|Hail of arrows|Pfeilhagel
explosion|Explosion|Explosion
bomb|Bombs|Bomben
anvil|Anvil|Amboss
death|Death curse|Todesfluch
web|Spider web|Spinnennetz
hole|Hole|Loch
fly|Fly|Fliegen
teleport|Teleport|Teleport
rocket|Human rocket|Rakete
jump|Giant leap|Riesensprung
speed|Turbo|Turbo
swap|Swap places|Platztausch
back|Rewind|Zeitreise
giant|Giant|Riese
tiny|Tiny|Zwerg
invisible|Invisible|Unsichtbar
strong|Super strength|Superkraft
heal|Heal|Heilung
shield|Shield|Schutzschild
stop|Freeze|Stopp
float|Levitate|Schweben
chicken|Turn into a chicken|Verhuhnung
dance|Party|Party
magnet|Magnet|Magnet
away|Go away|Hau ab
help|Help|Hilfe
horse|Horse|Pferd
hello|Hello|Hallo
wall|Wall|Mauer
tower|Tower|Turm
bridge|Bridge|Brücke
tree|Tree|Baum
tunnel|Tunnel|Tunnel
light|Light|Licht
day|Sunrise|Sonnenaufgang
night|Nightfall|Nacht
trampoline|Trampoline|Trampolin
doener|Kebab|Döner
food|It's raining food|Es regnet Essen
cake|Cake|Kuchen
money|It's raining money|Geldregen
fart|Fart|Furz
poop|Oops|Ups
magic|Hocus-pocus|Hokuspokus
fish|It's raining fish|Fischregen
firework|Fireworks|Feuerwerk
bees|Bees|Bienen
''')
