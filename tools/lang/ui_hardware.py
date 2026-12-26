L={}
def _x(prefix,rows):
    for r in rows.strip().split('\n'):
        k,en,de=r.split('|'); L[prefix+k]=(en,de)
for r in '''
e_scooter|E-Scooter|E-Scooter|Everybody gets an e-scooter. It is faster than a horse, seats two and fits into one slot. The ride is free while the event lasts, after that the battery counts.|Jeder kriegt einen E-Scooter. Er ist schneller als ein Pferd, trägt zwei und passt in einen Slot. Solange das Event läuft, fährst du gratis, danach zählt der Akku.
fire_drill|Fire Drill|Feueralarm|It burns all around you, and in front of every fire stands an extinguisher. Put them all out in time to get things for fire and lava. You keep the extinguishers.|Um euch herum brennt es, und vor jedem Feuer steht ein Feuerlöscher. Löscht alle rechtzeitig, dann kriegt ihr Sachen für Feuer und Lava. Die Feuerlöscher dürft ihr behalten.
jackhammer|Jackhammer|Presslufthammer|You get a jackhammer. It digs three by three, and straight down it is the fastest way to the diamonds. But it is loud.|Du kriegst einen Presslufthammer. Er gräbt drei mal drei, und nach unten ist er der schnellste Weg zu den Diamanten. Aber er ist laut.
'''.strip().split('\n'):
    k,en,de,den,dde=r.split('|'); L['event.lockout.'+k]=(en,de); L['event.lockout.'+k+'.desc']=(den,dde)
_x('event.lockout.','''
e_scooter.use|Right-click to ride. Hit it to put it in your pocket.|Rechtsklick zum Fahren. Einmal schlagen packt ihn ein.
e_scooter.pocket|Your e-scooter is in your hand. Right-click to ride.|Dein E-Scooter ist in deiner Hand. Rechtsklick zum Fahren.
e_scooter.over|The free ride is over. From now on the battery counts.|Die Freifahrt ist vorbei. Ab jetzt zählt der Akku.
fire_drill.use|Hold right-click for foam. Jump and spray down to fly.|Rechtsklick halten für Schaum. Springen und nach unten sprühen trägt dich hoch.
fire_drill.left|Fire out! %s to go.|Feuer aus! Noch %s.
fire_drill.done|All out! Here is your reward.|Alles gelöscht! Hier ist eure Belohnung.
jackhammer.use|Hold to dig. Look straight down for a shaft.|Halten zum Graben. Für einen Schacht senkrecht nach unten gucken.
hardware.battery|The battery is almost empty!|Der Akku ist fast leer!
hardware.turbo|Five turbos in a row were too much!|Fünf Turbos hintereinander waren zu viel!
hardware.wobble|Look the same way next time!|Guckt nächstes Mal in dieselbe Richtung!
hardware.hose|The hose does what it wants!|Der Schlauch macht, was er will!
hardware.jam|It's stuck!|Der Hammer klemmt!
hardware.lava|Lava below you!|Unter dir ist Lava!
''')
_x('item.lockout.','''
scooter|E-Scooter|E-Scooter
extinguisher|Fire Extinguisher|Feuerlöscher
jackhammer|Jackhammer|Presslufthammer
edition.gold|Golden %s|%s aus Gold
edition.rainbow|Rainbow %s|Regenbogen-%s
scooter.tip0|Right-click to get on, sneak to get off.|Rechtsklick zum Aufsteigen, Schleichen zum Absteigen.
scooter.tip1|Hold jump in a curve to drift, let go for a turbo.|In der Kurve Springen halten zum Driften, Loslassen gibt Turbo.
extinguisher.tip0|Foam puts out fire, slows mobs and turns lava to obsidian.|Schaum löscht Feuer, bremst Mobs und macht Lava zu Obsidian.
extinguisher.tip1|Jump and spray down to get over a lava lake.|Springen und nach unten sprühen trägt dich über Lavaseen.
jackhammer.tip0|Digs three by three, straight down even faster.|Gräbt drei mal drei, nach unten noch schneller.
jackhammer.tip1|Every monster around can hear it.|Alle Monster in der Nähe hören ihn.
''')
_x('lockout.events.power.','''
scooter_bell|Bell|Klingel
scooter_blink|Turn signal|Blinker
scooter_drift|Drift, turbo|Driften, Turbo
car_horn|Horn|Hupe
car_drift|Handbrake, drift|Handbremse, Driften
''')
_x('entity.lockout.','''
scooter|E-Scooter|E-Scooter
''')
