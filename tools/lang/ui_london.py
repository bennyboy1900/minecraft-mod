# The event with the gang, their knives and the Glock.
L={}
def x(p,rows):
    for r in rows.strip().split('\n'):
        k,a,b=[y.strip() for y in r.split('|')]
        L[p+k]=(a,b)
x('event.lockout.','''
london|London, UK|London, UK
london.desc|Every zombie has a knife and every skeleton has a Glock. Keep moving and let nobody get close. Skeletons sometimes drop the Glock, with 7 shots in it.|Jeder Zombie hat ein Messer und jedes Skelett eine Glock. Bleib in Bewegung und lass keinen an dich ran. Skelette lassen die Glock manchmal fallen, mit 7 Schuss drin.
''')
x('item.lockout.','''
glock|Glock|Glock
glock.empty|Glock (empty)|Glock (leer)
glock.rounds|%s of %s shots left|Noch %s von %s Schuss
''')
x('death.attack.lockout.','''
stabbed|%1$s got stabbed in London|%1$s wurde in London abgestochen
stabbed.player|%1$s got stabbed in London|%1$s wurde in London abgestochen
shot|%1$s got shot in London|%1$s wurde in London abgeknallt
shot.player|%1$s got shot in London|%1$s wurde in London abgeknallt
''')
