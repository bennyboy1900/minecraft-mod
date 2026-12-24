L={}
def m(p,rows):
    for r in rows.strip().split('\n'):
        k,en,de=[x.strip() for x in r.split('|')]; L[p+k]=(en,de)
def s(p,rows):
    """Name and description in one line."""
    for r in rows.strip().split('\n'):
        k,en,de,den,dde=[x.strip() for x in r.split('|')]; L[p+k]=(en,de); L[p+k+'.desc']=(den,dde)

m('lockout.','''
mode.quiz|Quiz|Quiz
mode.quiz.short|The big game show|Die große Gameshow
mode.quiz.desc|Rainer Zufall asks, bids, blows things up and hands out points. A whole TV show with a studio, minigames and a finale. The questions are in German.|Rainer Zufall fragt, lässt bieten, sprengt Sachen und verteilt Punkte. Eine ganze Fernsehshow mit Studio, Minispielen und Finale.
countdown.quiz|ON AIR!|AUF SENDUNG!
quiz.preview|Tonight on air|Heute auf Sendung
quiz.length|%s rounds, about %s minutes|%s Runden, ungefähr %s Minuten
quiz.building|The studio is being built|Das Studio wird aufgebaut
quiz.on_air|ON AIR|LIVE
quiz.log.round|%s: %s gets %s points|%s: %s holt %s Punkte
quiz.log.nobody|%s: nobody gets anything|%s: keiner holt was
stat.qz_points|Points|Punkte
stat.qz_correct|Right answers|Richtige Antworten
stat.qz_wrong|Wrong answers|Falsche Antworten
stat.qz_bids|Bids won|Gewonnene Gebote
stat.qz_arena|Arenas won|Gewonnene Arenen
''')
m('lockout.quiz.','''
round|Round %s of %s|Runde %s von %s
finale|Finale|Finale
worth|%s points|%s Punkte
points|%s points|%s Punkte
standings|STANDINGS|PUNKTESTAND
round_points|This round, and the total|Diese Runde und Gesamtstand
place|%s. place|%s. Platz
answered|%s of %s answered|%s von %s haben geantwortet
or|or|oder
true|True|Wahr
false|Nonsense|Quatsch
what|What is this?|Was ist das?
where|Where is it?|Wo ist es?
watch|Watch closely!|Genau hinsehen!
who|What am I?|Was bin ich?
answers_now|%s answers|%s antwortet
buzz_now|If you know it, hit the buzzer!|Wer es weiß, drückt den Buzzer!
buzz|BUZZER! (%s)|BUZZER! (%s)
wrong|Wrong!|Falsch!
topic|The topic|Das Thema
stake|How much do you stake?|Wie viel setzt ihr?
gear|You get|Dafür gibt es
no_bid|No bid yet|Noch kein Gebot
bid|Bid|Bieten
bid_mine|Your bid stands|Dein Gebot steht
doubt|I don't buy that!|Glaub ich dir nicht!
doubt_by|%s: I don't buy that!|%s: Das glaub ich dir nicht!
drop|Pass|Raus
last_word|Does anybody dare more?|Traut sich jemand noch mehr?
made_it|DONE!|GESCHAFFT!
failed|FAILED!|DANEBEN!
undecided|Nobody won|Niemand hat gewonnen
now|NOW!|JETZT!
wait|Wait ...|Warten ...
not_yet|Not yet!|Noch nicht!
too_early|too early|zu früh
stop|Stop it in the green!|Im Grünen anhalten!
ten|Press after exactly ten seconds|Nach genau zehn Sekunden drücken
pixel|Rebuild it|Nachbauen
path|This is the way|Das ist der Weg
done|Finished!|Im Ziel!
more_less|1 More   2 Less|1 Mehr   2 Weniger
color.0|RED|ROT
color.1|BLUE|BLAU
color.2|GREEN|GRÜN
color.3|YELLOW|GELB
joker.0|50:50|50:50
joker.1|Crowd|Saal
joker.2|x2|x2
sent|Sent. You can still change it.|Drin. Ändern geht noch.
wheel|Wheel or keys|Mausrad oder Tasten
order_hint|Press first what belongs in first place, then the second, and so on|Drückt zuerst, was auf Platz 1 gehört, dann Platz 2 und so weiter
solution|THE ANSWER|RICHTIG IST
multi_hint|Several can be right|Mehrere können stimmen
camera|Mouse button: next camera|Maustaste: nächste Kamera
back_in|Back in %s|Weiter in %s
''')
s('lockout.group.','''
quiz|Evening|Abend|Length, pace and difficulty.|Länge, Tempo und Schwierigkeit.
quiz_mix|Mix|Mischung|How often each kind of round comes.|Wie oft welche Art von Runde kommt.
quiz_formats|Formats|Formate|Switch single formats on and off.|Einzelne Formate an- und ausschalten.
quiz_show|Show|Show|Host, camera and audience.|Moderator, Kamera und Publikum.
''')
s('lockout.award.','''
quiz_wiki|Know-it-all|Klugscheißer|%s right answers|%s richtige Antworten
quiz_mouth|Big Mouth|Große Klappe|Kept %s promises|Hat %s Versprechen gehalten
quiz_arena|Gladiator|Gladiator|Won %s arenas|Hat %s Arenen gewonnen
quiz_buzzer|Fast Finger|Schneller Finger|First on the buzzer %s times|War %s Mal zuerst am Buzzer
''')
s('lockout.setting.','''
qz_preset|Presets|Voreinstellungen|Many settings with one click.|Viele Einstellungen mit einem Klick.
qz_rounds|Rounds|Runden|How many before the finale.|Wie viele vor dem Finale kommen.
qz_pace|Pace|Tempo|How long talk and pauses take.|Wie lang Gerede und Pausen dauern.
qz_level|Difficulty|Schwierigkeit|How mean the questions get.|Wie gemein die Fragen werden.
qz_topics|Topics|Themen|What the questions are about.|Worum es in den Fragen geht.
qz_time|Thinking time|Bedenkzeit|How long everybody may think.|Wie lange jeder nachdenken darf.
qz_bots|Computer candidates|Computerkandidaten|Automatic fills up when you are alone.|Automatisch füllt auf, wenn du allein bist.
qz_finale|Finale|Finale|Three parts, and nothing is decided before.|Drei Teile, und vorher ist nichts entschieden.
qz_joker|Jokers|Joker|Fifty-fifty, ask the audience, double points. Each once.|Fifty-fifty, Publikum, doppelte Punkte. Jeder genau einmal.
qz_knowledge|Questions|Wissen|Classic questions and riddles.|Klassische Fragen und Rätsel.
qz_stage|Stage|Bühne|Guessing and looking at what stands on the stage.|Schätzen und genau hinschauen, was auf der Bühne steht.
qz_bids|Big Mouth|Große Klappe|Bid on what you can do. Then do it.|Biete darauf, was du schaffst. Und dann mach es.
qz_lab|Experiments|Experimente|Guess what happens, then it really happens.|Tippen, was passiert. Dann passiert es wirklich.
qz_arena|Minigames|Minispiele|Everybody into the arena.|Alle ab in die Arena.
qz_screen|Screen games|Bildschirmspiele|Quick games on the big screen.|Schnelle Spiele auf dem Großbild.
qz_special|Risk and duels|Risiko und Duelle|Stakes, chests, duels.|Einsätze, Kisten, Duelle.
qz_mobs|Fights with monsters|Kämpfe gegen Monster|In arenas and dares.|In Arenen und Herausforderungen.
qz_pvp|Player against player|Spieler gegen Spieler|Snowballs and king of the hill.|Schneebälle und König des Hügels.
qz_skill|Tricky dares|Schwere Kunststücke|Clutches, boats, archery. For people with practice.|Clutchen, Boote, Bogen. Für Leute mit Übung.
qf_wissen|Questions|Wissen|Four answers, one is right.|Vier Antworten, eine stimmt.
qf_quatsch|True or nonsense|Wahr oder Quatsch|Is that so?|Stimmt das wirklich?
qf_sortier|Sort it|Sortier das|Into the right order.|In die richtige Reihenfolge.
qf_ausreisser|Odd one out|Was gehört nicht hin|One does not fit.|Einer passt nicht dazu.
qf_craft|Crafting Panic|Crafting Panic|Read recipes, quickly.|Rezepte lesen, und zwar schnell.
qf_schaetz|Guess the number|Schätzfrage|Closest wins.|Wer am nächsten liegt.
qf_hoeher|Higher or lower|Höher oder niedriger|Which one has more?|Wer hat mehr?
qf_werbinich|Who am I|Wer bin ich|Five hints, one mob.|Fünf Hinweise, ein Mob.
qf_wasfehlt|What is missing|Was fehlt|Look closely, then something is gone.|Gut hinschauen, dann ist was weg.
qf_detektiv|Detective|Detektiv|What happened here?|Was ist hier passiert?
qf_sound|Listen|Hör mal|Name that sound.|Welches Geräusch ist das?
qf_zoom|Zoom|Zoom|A picture, much too close.|Ein Bild, viel zu nah dran.
qf_schirm|Screen games|Bildschirmspiele|18 quick games.|18 schnelle Spiele.
qf_klappe|Big Mouth|Große Klappe|Bid, then deliver.|Bieten, dann beweisen.
qf_experiment|Experiments|Experimente|Zombie against golem, TNT against house.|Zombie gegen Golem, TNT gegen Haus.
qf_weiter|What happens next|Was passiert weiter|A contraption is about to start.|Gleich geht die Maschine los.
qf_arena|Minigames|Minispiele|22 arenas.|22 Arenen.
qf_risiko|Risk|Risiko|Bet on yourself.|Setz auf dich selbst.
qf_kiste|Chests|Kisten|One is a dud.|In einer steckt eine Niete.
qf_aussenseiter|Outsider|Außenseiter|Only rare answers count.|Nur seltene Antworten zählen.
qf_duell|Duel|Duell|Two at the buzzer.|Zwei am Buzzer.
qf_blitz|Lightning round|Blitzrunde|As many as you can.|So viele wie möglich.
qz_talk|How much Rainer talks|Wie viel Rainer redet|He would like more.|Er hätte gern mehr.
qz_voice|Rainer's voice|Rainers Stimme|Subtitles are always there.|Untertitel gibt es immer.
qz_camera|Camera|Kamera|Reduced leaves out flights and quick cuts.|Reduziert lässt Flüge und schnelle Schnitte weg.
qz_crowd|Audience|Publikum|Fewer people for slower computers.|Weniger Leute für langsame Rechner.
qz_eco|Few effects|Wenig Effekte|Less light, fewer particles.|Weniger Licht, weniger Partikel.
qz_history|Known questions|Bekannte Fragen|Keep: new questions first, also next time. Forget: anything can come again.|Merken: neue Fragen zuerst, auch beim nächsten Mal. Vergessen: Alles kann wieder drankommen.
''')
s('lockout.option.qz_preset.','''
classic|Classic|Klassisch|15 rounds, everything mixed.|15 Runden, alles gemischt.
evening|Quiz night|Quizabend|Mostly questions, little running around.|Vor allem Fragen, wenig Rennerei.
arena|Arena|Arena|Mostly minigames.|Vor allem Minispiele.
mouth|Big Mouth|Große Klappe|Bid, bid, bid.|Bieten, bieten, bieten.
party|Party|Party|Easy and loud.|Leicht und laut.
family|Family|Familie|Easy, more time, no fights.|Leicht, mehr Zeit, keine Kämpfe.
expert|Expert|Experten|Hard questions, no jokers.|Schwere Fragen, keine Joker.
quick|Quick|Kurz|8 rounds, little talk.|8 Runden, wenig Gerede.
custom|Custom|Eigene|Your own mix.|Deine eigene Mischung.
''')
FREQ='off|Never|Nie\nrare|Rarely|Selten\nnormal|Normal|Normal\noften|Often|Oft'
for f in 'knowledge stage bids lab arena screen special'.split(): m(f'lockout.option.qz_{f}.',FREQ)
m('lockout.option.','''
qz_pace.short|Quick|Flott
qz_pace.normal|Normal|Normal
qz_pace.long|Relaxed|Gemütlich
qz_level.easy|Easy|Leicht
qz_level.normal|Rising|Steigend
qz_level.hard|Hard|Schwer
qz_level.expert|Expert|Experte
qz_topics.all|Everything|Alles
qz_topics.mobs|Mobs|Mobs
qz_topics.things|Items and blocks|Items und Blöcke
qz_topics.world|World|Welt
qz_topics.history|History|Geschichte
qz_bots.auto|Automatic|Automatisch
qz_talk.few|Little|Wenig
qz_talk.normal|Normal|Normal
qz_talk.many|A lot|Viel
qz_camera.full|TV|Fernsehen
qz_camera.reduced|Reduced|Reduziert
qz_history.keep|Keep|Merken
qz_history.reset|Forget|Vergessen
''')
m('subtitles.lockout.quiz.','''
crowd|Audience reacts|Publikum reagiert
''')
