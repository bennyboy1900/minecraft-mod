L={}
def _x(prefix,rows):
    for r in rows.strip().split('\n'):
        k,en,de=r.split('|'); L[prefix+k]=(en,de)
_x('event.lockout.','''
railgun.aside|Your pockets are full. %s waits until the event is over.|Dein Inventar ist voll. %s wartet, bis das Event vorbei ist.
railgun.kills|Hits from orbit: %s|Treffer aus dem All: %s
prism.aside|Your pockets are full. %s waits until the event is over.|Dein Inventar ist voll. %s wartet, bis das Event vorbei ist.
prism.kills|Pixelated: %s|Verpixelt: %s
prism.wild|OVERLOAD|ÜBERLADUNG
railgun.scope|ORBITAL RAILGUN|ORBITAL RAILGUN
railgun.ready|READY TO FIRE|FEUERBEREIT
railgun.wait|RAILGUN LOADING|RAILGUN LÄDT
railgun.far|NO TARGET|KEIN ZIEL
''')
_x('lockout.events.hint.','''
prism|Hold: laser|Halten: Laser
rail_aim|Hold: aim|Halten: zielen
rail_fire|Fire from orbit|Aus dem All feuern
''')
_x('item.lockout.','''
prism|Prism Laser|Prisma
railgun|Orbital Railgun|Orbital Railgun
''')
