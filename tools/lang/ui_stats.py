# Three events in which hearts, speed and levels mean something else.
L={}
def _x(prefix,rows):
    for r in rows.strip().split('\n'):
        k,en,de=r.split('|'); L[prefix+k]=(en,de)
_x('event.lockout.','''
last_heart|Hanging by a Thread|Kurz vor knapp
last_heart.desc|The fewer hearts you have, the stronger and faster you are. You only heal by eating. So eat, or stay dangerous.|Je weniger Herzen du hast, desto stärker und schneller bist du. Heilen geht nur durch Essen. Also iss was, oder bleib gefährlich.
momentum|Run-Up|Mit Anlauf
momentum.desc|Your speed is your damage. Standing still you only tickle them. Get a run-up or drop on somebody from above.|Dein Tempo ist dein Schaden. Im Stehen kitzelst du nur. Nimm Anlauf oder spring jemandem von oben auf den Kopf.
level_up|Level Up|Level Up
level_up.desc|Every level is one more heart and more damage, and XP counts four times. Hits knock XP out of you. Grab it before it is gone.|Jedes Level ist ein Herz mehr und mehr Schaden, und XP zählt vierfach. Treffer hauen dir XP raus. Sammel sie ein, bevor sie weg ist.
level_up.up|LEVEL %s|LEVEL %s
''')
