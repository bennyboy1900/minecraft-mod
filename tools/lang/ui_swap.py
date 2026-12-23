L={}
def a(k,en,de): L['lockout.'+k]=(en,de)
def m(p,rows):
    for r in rows.strip().split('\n'):
        k,en,de=[x.strip() for x in r.split('|')]; a(p+k,en,de)
def s(rows):
    for r in rows.strip().split('\n'):
        k,en,de,den,dde=[x.strip() for x in r.split('|')]; a('setting.'+k,en,de); a('setting.'+k+'.desc',den,dde)
m('mode.','''
swap|Death Swap|Death Swap
swap.short|Build traps, swap places|Fallen bauen, Plätze tauschen
swap.desc|Every few minutes everybody stands where somebody else just was. Leave them a deadly place and survive what is waiting for you.|Alle paar Minuten steht jeder dort, wo eben noch jemand anderes war. Hinterlass einen tödlichen Ort und überleb, was auf dich wartet.
''')
a('group.swap','Death Swap','Death Swap')
s('''
swap_interval|Swap every|Tausch alle|Time between two swaps.|Zeit zwischen zwei Tauschen.
swap_first|First swap after|Erster Tausch nach|Quiet time to collect things before the first swap.|Ruhige Zeit zum Sammeln vor dem ersten Tausch.
swap_clock|Swap clock|Tausch-Uhr|Always visible, only for the last ten seconds, or never.|Immer sichtbar, nur in den letzten zehn Sekunden oder nie.
swap_lives|Lives|Leben|How often each player may die. With endless lives the most trap kills win.|Wie oft jeder sterben darf. Bei endlosen Leben gewinnen die meisten Fallen-Kills.
swap_limit|Round length|Rundenlänge|After this time the most lives win, then the most trap kills.|Nach dieser Zeit gewinnen die meisten Leben, danach die meisten Fallen-Kills.
swap_abilities|Abilities|Fähigkeiten|After every swap each player picks one of three abilities.|Nach jedem Tausch wählt jeder eine von drei Fähigkeiten.
swap_slots|Ability slots|Fähigkeiten-Plätze|How many abilities one player can hold at the same time.|Wie viele Fähigkeiten man gleichzeitig haben kann.
''')
m('option.','''
swap_first.same|Like the others|Wie die anderen
swap_clock.visible|Visible|Sichtbar
swap_clock.late|Last 10 s|Letzte 10 s
swap_clock.hidden|Hidden|Versteckt
swap_lives.endless|Endless|Endlos
swap_limit.off|No limit|Ohne Limit
''')
m('wall.','''
swap_hint|Two or more: everybody against everybody. Alone: against Herobrine.|Ab zwei Spielern: jeder gegen jeden. Allein: gegen Herobrine.
swap_hint2|In teams you mostly take the places of your opponents.|In Teams bekommst du vor allem die Plätze der Gegner.
swap_abilities|New abilities just for this mode|Neue Fähigkeiten nur für diesen Modus
swap_step.trap|1. Stand somewhere deadly just before the swap.|1. Stell dich kurz vor dem Tausch an einen tödlichen Ort.
swap_step.swap|2. Swap, look around, survive.|2. Tauschen, umsehen, überleben.
swap_step.pick|3. Pick a new ability and plan the next trap.|3. Neue Fähigkeit wählen und die nächste Falle planen.
''')
a('countdown.swap','SURVIVE!','ÜBERLEBE!')
m('swap.','''
next|Next swap|Nächster Tausch
sitting_out|Anchored|Verankert
round_left|Round ends in %s|Runde endet in %s
choose_key|New ability: %s|Neue Fähigkeit: %s
choose|Pick a new ability|Wähle eine neue Fähigkeit
abilities|Your abilities|Deine Fähigkeiten
no_choice|The next choice comes with the next swap.|Die nächste Auswahl kommt mit dem nächsten Tausch.
yours|What you have|Was du hast
replace|All slots are taken. Click the ability that has to go.|Alle Plätze sind belegt. Klick die Fähigkeit an, die weichen soll.
goes|will be replaced|wird ersetzt
free|free|frei
later|Later|Später
kind.passive|Always on|Wirkt immer
kind.active|On key press|Auf Tastendruck
kind.cooldown|On key press, every %s s|Auf Tastendruck, alle %s s
kind.uses|On key press, uses: %s|Auf Tastendruck, Einsätze: %s
swapped|SWAP %s|TAUSCH %s
place_of|You are where %s just was|Du bist, wo %s eben noch war
trapped|%1$s fell into %2$s's trap|%1$s ist in die Falle von %2$s getappt
died|%s died|%s ist gestorben
is_out|and is out|und ist raus
lives_left|Lives left: %s|Übrige Leben: %s
watch|Abilities of the players|Fähigkeiten der Spieler
watch_key|%s: see what the others choose|%s: Auswahl der anderen ansehen
watch_choosing|Still choosing ...|Wählt noch ...
watch_took|Took %s|Hat %s genommen
watch_none|No choice yet. It comes with the next swap.|Noch keine Auswahl. Die kommt mit dem nächsten Tausch.
watch_has|Has now|Hat gerade
watching|You are out and can watch the others.|Du bist raus und kannst den anderen zusehen.
false_alarm|False alarm!|Fehlalarm!
hastened|Somebody is impatient: swap in ten seconds|Jemand ist ungeduldig: Tausch in zehn Sekunden
anchored|You sit out the next swap.|Beim nächsten Tausch setzt du aus.
nothing_nasty|Nothing nasty around you.|Nichts Böses in deiner Nähe.
foresight|You will take %s's place.|Du bekommst den Platz von %s.
spy.health|%s hearts|%s Herzen
spy.where|%s, %s|%s, %s
spy.height|Height %s, on %s|Höhe %s, auf %s
alone_won|You outlasted Herobrine|Du hast Herobrine überdauert
alone_lost|Herobrine wins|Herobrine gewinnt
log.swap|Swap %s|Tausch %s
log.trap|%1$s fell into %2$s's trap|%1$s ist in die Falle von %2$s getappt
log.killed|%1$s was killed by %2$s|%1$s wurde von %2$s getötet
log.died|%1$s died without anybody's help|%1$s ist ganz ohne fremde Hilfe gestorben
log.out|%s is out|%s ist raus
''')
m('dimension.','''
overworld|Overworld|Oberwelt
the_nether|Nether|Nether
the_end|End|Ende
''')
m('error.','''
swap_soon|The next swap is coming anyway.|Der nächste Tausch kommt sowieso gleich.
no_wall|There is no wall in front of you.|Vor dir ist keine Wand.
too_many_active|You can only use three active abilities at once.|Du kannst höchstens drei aktive Fähigkeiten gleichzeitig nutzen.
''')
m('stat.','''
traps|Trap kills|Fallen-Kills
swaps|Swaps survived|Überstandene Tausche
''')
m('award.','''
trapper|Trap Master|Fallenmeister
trapper.desc|Deadly traps: %s|Tödliche Fallen: %s
gadgeteer|Gadgeteer|Tüftler
gadgeteer.desc|Abilities used: %s|Eingesetzte Fähigkeiten: %s
untouched|Untouchable|Unantastbar
untouched.desc|Swaps without a single death: %s|Tausche ohne einen einzigen Tod: %s
''')
m('result.','''
new_round|New round|Neue Runde
new_round.desc|Same teams and settings, new area and new luck.|Gleiche Teams und Einstellungen, neues Gebiet und neues Glück.
same_seed|Rematch|Revanche
same_seed.desc|Same teams and settings, with the same luck in another place.|Gleiche Teams und Einstellungen, mit demselben Zufall an einem anderen Ort.
duration|Round time %s|Rundenzeit %s
nothing_happened|Nothing worth telling happened.|Es ist nichts Erzählenswertes passiert.
''')
for k,en,de in [('swap.swap','Places swap','Plätze werden getauscht'),('swap.warn','Swap is close','Tausch steht bevor'),('swap.trap','Trap snaps shut','Falle schnappt zu')]: L['subtitles.lockout.'+k]=(en,de)
