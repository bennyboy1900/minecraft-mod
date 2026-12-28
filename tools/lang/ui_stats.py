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
# Seven more: a blow, the arms, the lungs, wounds, a shell, the back and what is in the hand.
_x('event.lockout.','''
wind_up|Wind-Up|Ausholen
wind_up.desc|The longer you wait, the harder your next hit. Your weapon glows when it is ready. Miss, and all of it is gone.|Je länger du wartest, desto härter wird dein nächster Schlag. Glüht deine Waffe, ist sie voll. Haust du daneben, ist alles weg.
trex_arms|T. rex Arms|T-Rex-Arme
trex_arms.desc|Your arms are tiny. You have to get really close to hit, mine or open anything.|Deine Arme sind winzig. Du musst ganz nah ran, um was zu treffen, abzubauen oder zu öffnen.
out_of_breath|Out of Breath|Außer Atem
out_of_breath.desc|Running, jumping and hitting cost air. Without air it hurts. Stand still to catch your breath.|Rennen, Springen und Schlagen kosten Luft. Ohne Luft tut es weh. Bleib stehen, um durchzuatmen.
bleeding|Still Bleeding|Nachbluten
bleeding.desc|Every hit keeps bleeding, and wounds add up. Sneak for a moment to bandage them one by one.|Jeder Treffer blutet weiter, und Wunden sammeln sich an. Schleich kurz, dann verbindest du eine nach der anderen.
turtle|Turtle|Schildkröte
turtle.desc|Sneak to hide in your shell. Hardly anything gets in there, but you can not hit. Outside of it everything hurts more.|Schleich, dann sitzt du im Panzer. Da kommt fast nichts durch, aber du kannst nicht schlagen. Draußen tut alles mehr weh.
bullseye|Watch Your Back|Zielscheibe
bullseye.desc|Everybody has a target on their back. Hits from behind do triple damage, from the front only half. That includes you.|Alle haben eine Zielscheibe auf dem Rücken. Von hinten macht jeder Treffer dreifachen Schaden, von vorne nur halben. Auch bei dir.
variety|Mix It Up|Abwechslung
variety.desc|Hit with something else every time and it gets harder and harder. Even a fish will do. The same thing twice does almost nothing.|Schlag jedes Mal mit was anderem zu, dann wird es immer härter. Auch ein Fisch zählt. Zweimal dasselbe bringt fast nichts.
''')
