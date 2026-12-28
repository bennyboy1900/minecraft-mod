# Yo-yo, pogo stick and hula hoop.
L={}
def _x(prefix,rows):
    for r in rows.strip().split('\n'):
        k,en,de=r.split('|'); L[prefix+k]=(en,de)
_x('event.lockout.','''
yo_yo|Yo-Yo|Jo-Jo
yo_yo.desc|Sneak throws it, holding makes it follow your eyes. It hits hard, saws ore out of the wall and brings everything home.|Schleichen wirft, Halten lenkt es mit deinem Blick. Es haut fest zu, sägt Erze aus der Wand und bringt dir alles mit.
pogo|Pogo Stick|Pogo-Stick
pogo.desc|You can't stop hopping. Hold jump and every hop gets higher. Sneak in the air to stomp mobs and holes into the ground.|Du kannst nicht aufhören zu hüpfen. Halt Springen und es geht jedes Mal höher. Schleichen in der Luft stampft Mobs platt und Löcher in den Boden.
pogo.lava|Lava below!|Da unten ist Lava!
hula_hoop|Hula Hoop|Hula-Hoop
hula_hoop.desc|Left, right, left, right! The faster it spins, the bigger it gets, and it knocks everything away. At full speed, sneak lets it fly.|Links, rechts, links, rechts! Je schneller er kreist, desto größer wird er, und er haut alles weg. Bei vollem Tempo lässt Schleichen ihn losfliegen.
''')
_x('lockout.events.hint.','''
yoyo_throw|Throw, hold to steer|Werfen, halten zum Lenken
yoyo_hold|Let go: comes back|Loslassen: kommt zurück
pogo_high|Hold: higher|Halten: höher
pogo_stomp|In the air: stomp|In der Luft: stampfen
hoop_swing|Keep swinging|Im Wechsel: Schwung
hoop_throw|Let it fly!|Losfliegen lassen!
hoop_up|Pick it up|Aufheben
''')
