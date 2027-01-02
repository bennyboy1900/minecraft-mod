# The event in which creatures appear when somebody says them. The words for them are in spoken_mobs.txt.
L={}
def x(p,rows):
    for r in rows.strip().split('\n'):
        k,a,b=[y.strip() for y in r.split('|')]
        L[p+k]=(a,b)
x('event.lockout.','''
mob_call|Say a mob|Sag einen Mob
mob_call.desc|Say a mob and it spawns next to you. "Ten sheep" brings ten, up to 100. German or English. They all vanish at the end.|Sag einen Mob, und er spawnt bei dir. „Zehn Schafe“ bringt zehn, bis zu 100. Deutsch oder Englisch. Am Ende sind alle wieder weg.
''')
x('event.lockout.mob_call.','''
mic|Say a mob and it spawns|Sag einen Mob, und er spawnt
go|Say a mob!|Sag einen Mob!
best|Called the most|Am meisten gerufen
any|Random mobs|Zufällige Mobs
monster|Random monsters|Zufällige Monster
animal|Random animals|Zufällige Tiere
''')
