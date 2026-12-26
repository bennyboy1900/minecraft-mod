L={}
def _x(prefix,rows):
    for r in rows.strip().split('\n'):
        k,en,de=r.split('|'); L[prefix+k]=(en,de)
for r in '''
gatling_bow|Full Auto|Dauerfeuer|Your bow turns into a minigun. Hold right click and it shoots faster and faster, without using arrows. Look down and the recoil makes you fly. The bow is yours to keep.|Dein Bogen wird zur Minigun. Halt Rechtsklick, dann schießt er immer schneller und verbraucht nichts. Guck nach unten und der Rückstoß lässt dich fliegen. Den Bogen darfst du behalten.
shotgun|Shotgun|Shotgun|You get a shotgun with two shots. The recoil throws you through the air. Shoot down to stay up there. Falling doesn't hurt.|Du kriegst eine Shotgun mit zwei Schuss. Der Rückstoß schleudert dich durch die Luft. Schieß nach unten, um oben zu bleiben. Fallen tut nicht weh.
'''.strip().split('\n'):
    k,en,de,den,dde=r.split('|'); L['event.lockout.'+k]=(en,de); L['event.lockout.'+k+'.desc']=(den,dde)
_x('event.lockout.','''
gatling_bow.over|The minigun is gone. The bow is yours.|Die Minigun ist weg. Der Bogen gehört dir.
shotgun.aside|Your pockets are full. %s waits until the event is over.|Dein Inventar ist voll. %s wartet, bis das Event vorbei ist.
shotgun.trick|TRICKSHOT|TRICKSHOT
shotgun.spin|360 TRICKSHOT|360 TRICKSHOT
shotgun.best|Best combo: %s hits without landing|Beste Combo: %s Treffer ohne zu landen
''')
_x('lockout.events.hint.','''
full_auto|Hold: shoot|Halten: schießen
shoot|Shoot|Schießen
''')
_x('item.lockout.','''
shotgun|Shotgun|Shotgun
''')
