L={}
def _x(prefix,rows):
    for r in rows.strip().split('\n'):
        k,en,de=r.split('|'); L[prefix+k]=(en,de)
_x('event.lockout.','''
sniper.aside|Your pockets are full. %s waits until the event is over.|Dein Inventar ist voll. %s wartet, bis das Event vorbei ist.
sniper.down|You shot the sniper out of the sky! The next one is on his way.|Du hast den Scharfschützen vom Himmel geholt! Der nächste ist schon unterwegs.
sniper.best|Longest kill: %s blocks|Weitester Kill: %s Blöcke
sniper.head|HEADSHOT|HEADSHOT
sniper.kill|KILL|KILL
''')
_x('lockout.events.hint.','''
scope|Hold: scope|Halten: zielen
zoom|Zoom|Zoom
reload|Reload|Nachladen
''')
_x('item.lockout.','''
sniper|Sniper Rifle|Sniper
''')
