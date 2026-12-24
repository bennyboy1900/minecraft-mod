"""Trailers before a round. VOICE is what the narrator says, tools/make_voice.py turns it into sound files."""
L={}
def a(k,en,de): L['lockout.'+k]=(en,de)
for k,en,de in [('lockout','LOCKOUT','LOCKOUT'),('events','RANDOM EVENTS','RANDOM EVENTS'),('swap','DEATH SWAP','DEATH SWAP'),('market','MARKET','MARKT'),('force','FORCE','FORCE'),('pillars','LUCKY PILLARS','LUCKY PILLARS'),('quiz','QUIZ','QUIZ')]: a('tutorial.title.'+k,en,de)
a('tutorial.wait','The trailer is about to start','Gleich geht der Trailer los')
a('tutorial.skip','%s: skip','%s: überspringen')
a('tutorial.skip_together','%s: skip together (%s/%s)','%s: gemeinsam überspringen (%s/%s)')
a('tutorial.voted','Skip: %s of %s have agreed','Überspringen: %s von %s sind dafür')
a('setting.tutorial','Trailer','Trailer')
a('setting.tutorial.desc','A short film that explains the mode before the round. It is skipped once everybody wants to.','Ein kurzer Film, der den Modus vor der Runde erklärt. Er wird übersprungen, sobald alle dafür sind.')
for k,en,de in [('always','Always','Immer'),('once','First time','Beim ersten Mal'),('off','Off','Aus')]: a('option.tutorial.'+k,en,de)
a('options.voice_volume','Narrator','Sprecher')
a('options.voice_volume.desc','How loud the narrator of the trailers is.','Wie laut der Sprecher in den Trailern ist.')

VOICE={}
def shot(id,en,de,voice): a('tutorial.'+id,en,de); VOICE[id]=voice

shot('lockout_board','One board. Every team wants it.','Ein Brett. Alle Teams wollen es.','Willkommen bei Lockout! Vor euch liegt ein Brett voller Aufgaben. Und jedes Team will dieselben.')
shot('lockout_auction','First: the auction','Zuerst: die Auktion','Zuerst wird versteigert. Es gibt starke Fähigkeiten, und bezahlt wird mit Handicaps.')
shot('lockout_price','The boldest bid wins','Wer am meisten wagt, gewinnt','Wer am meisten bietet, bekommt den Zuschlag. Und muss dann damit leben.')
shot('lockout_tasks','Gather, craft, fight','Sammeln, bauen, kämpfen','Dann geht es raus in die Welt. Sammeln, bauen, kämpfen, überleben.')
shot('lockout_claim','First come, field locked','Wer zuerst fertig ist, sperrt das Feld','Wer eine Aufgabe zuerst schafft, sperrt das Feld. Für alle anderen ist es weg!')
shot('lockout_win','Most points win','Die meisten Punkte gewinnen','Am Ende gewinnt das Team mit den meisten Punkten. Also: Beeilt euch!')

shot('events_calm','Survival, as always?','Survival wie immer?','Random Events! Eigentlich ganz normales Survival. Bäume fällen, Essen suchen, alles entspannt.')
shot('events_warning','Something happens all the time','Ständig passiert etwas','Nur leider passiert hier ständig irgendwas.')
shot('events_madness','Over 150 events','Über 150 Events','Mal fallen Meteore vom Himmel, mal seid ihr winzig klein, und mal steht ein riesiges Huhn im Garten.')
shot('events_luck','Some help. Some do not.','Manche helfen. Manche nicht.','Manche Events machen euch reich. Aber freut euch lieber nicht zu früh.')
shot('events_dragon','Goal: defeat the Ender Dragon','Ziel: Besiegt den Enderdrachen','Euer Ziel: Haltet zusammen, und besiegt den Enderdrachen!')
shot('events_endless','Goal: survive as long as you can','Ziel: Überlebt so lange wie möglich','Euer Ziel: Haltet zusammen, und überlebt, so lange ihr könnt!')

shot('swap_gather','Gather what you can','Sammelt, was ihr könnt','Death Swap! Am Anfang sammelt jeder für sich, was er kriegen kann.')
shot('swap_switch','Then you swap places','Dann tauscht ihr die Plätze','Aber Achtung: Alle paar Minuten tauscht ihr die Plätze.')
shot('swap_trap','Leave a trap behind','Hinterlasst eine Falle','Wo du gerade noch stehst, steht gleich jemand anderes. Also hinterlass ihm eine böse Überraschung!')
shot('swap_choice','Pick 1 of 3 abilities','Wähle 1 von 3 Fähigkeiten','Nach jedem Tausch wählst du eine von drei neuen Fähigkeiten.')
shot('swap_last','Outlive everyone','Überleb die anderen','Überleb länger als alle anderen, und du gewinnst.')

shot('market_open','Everyone starts with the same money','Alle starten mit demselben Geld','Willkommen am Markt! Alle starten mit demselben Geld. Und am Ende gewinnt, wer am meisten hat.')
shot('market_sell','Almost everything sells','Fast alles lässt sich verkaufen','Grabt, sammelt, handelt! Fast alles lässt sich verkaufen.')
shot('market_crash','Sold a lot? The price falls.','Viel verkauft? Der Preis fällt.','Aber Vorsicht: Verkaufen alle dasselbe, stürzt der Preis ab.')
shot('market_tools','Special tools in the shop','Spezialwerkzeug im Laden','Im Laden gibt es Spezialwerkzeug. Damit geht alles ein bisschen schneller. Und lauter.')
shot('market_close','The richest player wins','Der Reichste gewinnt','Und wenn die Glocke läutet, zählt nur noch eins: dein Kontostand.')

shot('force_quest','The same quest for everyone','Dieselbe Quest für alle','Force! Alle bekommen gleichzeitig dieselbe Quest.')
shot('force_race','First one gets the point','Der Schnellste holt den Punkt','Wer sie zuerst schafft, bekommt den Punkt. Und sofort kommt die nächste.')
shot('force_kinds','Craft, fight, climb, die','Bauen, kämpfen, klettern, sterben','Mal musst du etwas bauen, mal etwas besiegen. Und manchmal musst du einfach nur sterben.')
shot('force_harder','Harder and harder','Es wird immer schwerer','Die Quests werden immer schwerer, und die Zeit läuft gnadenlos.')
shot('force_win','Most points win','Die meisten Punkte gewinnen','Wer am Ende die meisten Punkte hat, gewinnt.')

shot('pillars_start','One pillar for each','Jeder auf seiner Säule','Lucky Pillars! Jeder steht auf seiner eigenen Säule. Und darunter: nichts als Luft.')
shot('pillars_items','One random item at a time','Immer genau ein Zufallsitem','Alle paar Sekunden bekommt jeder ein Item. Genau eins. Welches? Reine Glückssache!')
shot('pillars_bridge','The best loot is in the middle','Der beste Loot liegt in der Mitte','Baut euch damit einen Weg in die Mitte. Dort wartet der beste Loot.')
shot('pillars_fight','Knock the others off','Schubst die anderen runter','Dumm nur: Die anderen wollen da auch hin. Und der Weg nach unten ist sehr, sehr lang.')
shot('pillars_clutch','Save yourself at the last second','Rettung in letzter Sekunde','Aber wer fällt, ist noch nicht verloren. Mit dem richtigen Item rettest du dich in letzter Sekunde.')
shot('pillars_tricks','Lucky Items and abilities','Lucky Items und Fähigkeiten','Dazu kommen verrückte Items und eigene Fähigkeiten. Fair geht anders.')
shot('pillars_end','Last one standing wins','Wer zuletzt oben steht, gewinnt','Wer als Letzter oben steht, gewinnt. Viel Glück! Du wirst es brauchen.')

# Rainer Zufall speaks for his own show, tools/make_voice.py knows that from the name.
shot('quiz_open','Good evening','Guten Abend','Guten Abend! Ich bin Rainer Zufall.')
shot('quiz_studio','The Minecraft game show','Die Spielshow für Minecraft','Und das hier ist Quiz! Die Show für alle, die glauben, sie kennen Minecraft.')
shot('quiz_formats','Over 20 kinds of rounds','Über 20 Arten von Runden','Wie hoch ist ein Enderman? Was fehlt im Rezept? Und was, bitte, soll das hier sein?')
shot('quiz_bid','Big words, then prove it','Große Klappe, dann beweisen','Wie viele Zombies schaffst du? Zwölf? Vierzehn? Zwanzig? Das glaubt dir hier keiner!')
shot('quiz_lab','Nobody knows? Try it out.','Keiner weiß es? Ausprobieren.','Und wenn wir etwas nicht wissen, dann probieren wir es aus. Sprengstoff ist genug da.')
shot('quiz_games','22 games in real arenas','22 Spiele in echten Arenen','Dazu gibt es Spiele. Bei den meisten kann man herunterfallen. Das ist Absicht.')
shot('quiz_finale','One finale, one cup','Ein Finale, ein Pokal','Am Ende kommt das Finale. Einer bekommt den Pokal, die anderen bekommen Applaus.')
shot('quiz_end','Bring friends','Bringt Freunde mit','Quiz! Mit mir, Rainer Zufall. Bringt Freunde mit. Oder wen ihr sonst so kennt.')
