# Three events in which something changes places.
L={}
def _x(prefix,rows):
    for r in rows.strip().split('\n'):
        k,en,de=r.split('|'); L[prefix+k]=(en,de)
_x('event.lockout.','''
armor_swap|Armor Swap|Rüstungstausch
armor_swap.desc|Every hit swaps your armor with the one you hit, or who hits you. Hit the diamond guy. What you wear at the end is yours.|Jeder Treffer tauscht eure Rüstungen, egal wer wen trifft. Also hau den mit Diamant. Was du am Ende trägst, gehört dir.
health_swap|Heart Swap|Herztausch
health_swap.desc|Every hit swaps your hearts with the other one. Nearly dead? Hit something healthy.|Jeder Treffer tauscht eure Herzen. Fast tot? Dann hau schnell was Gesundes.
role_swap|Role Swap|Rollentausch
role_swap.desc|Animals hunt you, monsters just want to eat grass. They swapped their drops too: cows have ender pearls.|Tiere jagen dich, Monster wollen nur grasen. Die Beute ist auch vertauscht: Kühe haben Enderperlen.
''')
