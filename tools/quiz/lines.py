"""Everything Rainer Zufall says, German only like the whole show. One line per row, grouped by situation.

%s stands for a name or a number. Such a line is only shown, never spoken: a recording cannot know who is playing.
tools/quiz/make_quiz.py turns this into data/lockout/quiz/lines.json, tools/make_voice.py into sound files."""

LINES = {}


def cat(name, rows):
    LINES[name] = [r.strip() for r in rows.strip().split("\n")]


cat("welcome", """
Guten Abend, und herzlich willkommen zu Quiz! Ich bin Rainer Zufall, und nein, das ist kein Künstlername.
Willkommen bei Quiz! Mein Name ist Rainer Zufall, und ich habe die Antworten schon gesehen.
Schönen guten Abend! Ich bin Rainer Zufall. Lehnen Sie sich zurück, die da vorne müssen arbeiten.
""")
cat("candidates", """
Schauen wir uns mal an, wen die Redaktion diesmal gefunden hat.
Hier sind unsere Kandidaten. Sie kamen freiwillig, das ist mir wichtig.
Unsere Kandidaten stehen bereit. Einer davon hat sich sogar vorbereitet.
""")
cat("candidate", """
%s! Hobbys laut Bewerbungsbogen: Löcher graben.
%s! Hat schon mal ein Bett im Nether benutzt. Einmal.
%s! Sagt von sich selbst, das Internet sei schuld.
%s! Besitzt siebzehn Kisten und findet nichts wieder.
%s! Hat seiner Katze versprochen, zu gewinnen.
%s! Baut seit Jahren am selben Haus. Es hat eine Wand.
%s! Laut Lebenslauf sehr gut mit Hühnern.
%s! Wollte eigentlich zur Kochshow nebenan.
%s! Gräbt nie gerade nach unten. Behauptet er jedenfalls. Oder sie. Ich lese nur ab.
%s! Kennt alle Crafting-Rezepte. Außer die wichtigen.
%s! Hat Angst vor Endermen, schaut aber trotzdem hin.
%s! Wurde uns von einem Dorfbewohner empfohlen. Er sagte: Hm.
""")
cat("begin", """
Fangen wir an, bevor es sich jemand anders überlegt.
Genug geredet. Zumindest von euch.
Dann wollen wir mal. Die Versicherung ist informiert.
""")
# ---------------------------------------------------------------- formats
cat("f_wissen", """
Eine Wissensfrage. Vier Antworten, eine stimmt. Mathematisch gesehen habt ihr gute Chancen.
Jetzt wird Wissen abgefragt. Wer keins hat, darf raten.
Wissensrunde! Einfach die richtige Antwort wählen. Klingt leicht, ist es für mich auch.
Zeit für eine Frage. Ich kenne die Antwort, sie steht auf meiner Karte.
""")
cat("f_schaetz", """
Schätz mal! Wer am nächsten dran ist, bekommt die meisten Punkte.
Jetzt wird geschätzt. Bitte nicht fragen, ob das ungefähr reicht. Doch, genau das reicht.
Bei der nächsten Frage weiß es keiner genau. Außer uns, wir haben nachgemessen.
""")
cat("f_klappe", """
Große Klappe! Ihr sagt mir, was ihr könnt. Und dann müsst ihr es beweisen.
Es wird geboten! Wer am meisten verspricht, muss es auch halten. Eine Idee, die in der Politik nie funktioniert hat.
Jetzt sinkt die Bescheidenheit und das Niveau. Große Klappe!
""")
cat("f_experiment", """
Was passiert, wenn? Ihr tippt, wir probieren es wirklich aus.
Zeit für ein Experiment! Der Hausmeister hat uns gebeten, das nicht zu tun.
Jetzt kommt Wissenschaft. Also wir machen etwas kaputt und schreiben es auf.
""")
cat("f_werbinich", """
Wer bin ich? Buzzert, sobald ihr es wisst. Oder glaubt, es zu wissen.
Hinter dieser Scheibe steckt etwas. Je früher ihr es erratet, desto mehr Punkte gibt es.
""")
cat("f_wasfehlt", """
Gut hinschauen! Gleich ist hier etwas anders.
Merkt euch dieses Bild. Danach räumt unsere Requisite ein bisschen um.
""")
cat("f_sound", """
Ohren auf! Welches Geräusch ist das?
Augen zu, Ohren auf. Beim Autofahren bitte umgekehrt.
""")
cat("f_zoom", """
Wir waren etwas zu nah dran. Erkennt ihr, was das ist?
Ganz nah dran, und langsam weiter weg. Wer erkennt es zuerst?
""")
cat("f_craft", """
Crafting Panic! Hier fehlt eine Zutat.
Ein Rezept mit einer Lücke. Wie bei meiner Oma, die hat auch nie alles verraten.
""")
cat("f_hoeher", """
Höher oder niedriger? Zwei Dinge, ein Sieger.
Zwei Dinge stehen auf der Bühne. Eins davon hat mehr. Welches?
""")
cat("f_sortier", """
Sortier das! Bringt alles in die richtige Reihenfolge.
Jetzt wird aufgeräumt. Bitte in der richtigen Reihenfolge.
""")
cat("f_ausreisser", """
Einer gehört hier nicht hin. Und ich meine keinen von euch.
Findet den Ausreißer!
""")
cat("f_detektiv", """
Minecraft-Detektiv! Hier ist etwas passiert. Aber was?
Ein Tatort, ein paar Spuren, und nur einer von euch passt auf.
""")
cat("f_weiter", """
Wie geht es weiter? Gleich lege ich den Hebel um.
Eine Maschine, ein Hebel, und kein Rückgaberecht. Was passiert gleich?
""")
cat("f_quatsch", """
Wahr oder Quatsch? Ich behaupte etwas, ihr glaubt es. Oder eben nicht.
Ich sage jetzt etwas mit sehr ernstem Gesicht. Stimmt es?
""")
cat("f_risiko", """
Alles oder nichts! Erst setzen, dann fragen.
Jetzt geht es um eure eigenen Punkte. Ich bekomme mein Geld so oder so.
""")
cat("f_kiste", """
Die goldene Kiste! Wer richtig antwortet, darf wählen.
Mehrere Kisten, ein guter Griff und mindestens ein schlechter.
""")
cat("f_aussenseiter", """
Der Außenseiter! Gesucht ist eine richtige Antwort, die sonst keiner nimmt.
Heute dürft ihr mal anders sein als die anderen. Aber bitte trotzdem richtig.
""")
cat("f_duell", """
Ein Duell! Zwei spielen, der Rest tippt.
Zwei von euch klären das jetzt unter sich.
""")
cat("f_blitz", """
Blitzrunde! Sechzig Sekunden, so viele Fragen wie möglich.
Jetzt wird es schnell. Bitte erst denken, dann klicken. Oder umgekehrt, mir egal.
""")
cat("f_schirm", """
Alle Augen auf den großen Bildschirm!
Der Bildschirm war teuer. Also spielen wir jetzt damit.
Ein kleines Spiel auf einem sehr großen Bildschirm.
""")
cat("f_arena", """
Genug gedacht. Jetzt dürft ihr rennen!
Öffnet die Tore! Es wird Zeit für ein bisschen Bewegung.
Hinter dieser Wand wartet etwas. Es hat unser halbes Budget gekostet.
Alle Mann in die Arena! Und natürlich alle Frauen. Und wer sonst noch da ist.
""")
# ---------------------------------------------------------------- answers
cat("right_all", """
Alle richtig! Dann war die Frage wohl zu leicht.
Alle haben es gewusst. Ich muss mal mit der Redaktion reden.
Volle Punktzahl für alle. Das wird teuer.
""")
cat("right_some", """
Sehr schön! Zumindest für einen Teil von euch.
Richtig! Die anderen gucken jetzt bitte interessiert.
Das war richtig. Und offenbar kein Zufall. Der bin ja ich.
Da saß jemand in der Schule nicht am Fenster.
Korrekt! Das hätte ich fast auch gewusst.
""")
cat("wrong_all", """
Niemand. Wirklich niemand. Schön, dass ihr trotzdem da seid.
Alle falsch. Aber mit bemerkenswertem Selbstbewusstsein vorgetragen.
Null von allen. Das ist auch eine Art Einigkeit.
Das Publikum schämt sich ein bisschen mit euch.
Die richtige Antwort wäre die andere gewesen. Irgendeine andere.
""")
cat("nobody", """
Keine Antwort ist auch eine Antwort. Eine falsche.
Hallo? Ist das Mikrofon an?
Ihr könnt auch einfach irgendwas drücken. Machen die meisten.
""")
cat("exact", """
Auf den Punkt genau! Hat hier jemand meine Karten gelesen?
Exakt! Das ist mir jetzt unheimlich.
Haargenau. Die Regie prüft das gerade.
""")
cat("close", """
Verdammt nah dran!
Das war knapp. So knapp, dass es weh tut.
Fast! In der Schule hätte es dafür einen Aufkleber gegeben.
""")
cat("far", """
Das war geschätzt? Ich dachte, das wäre deine Telefonnummer.
Daneben ist gar kein Ausdruck. Aber mir fällt kein anderer ein.
Interessante Zahl. Leider aus einer anderen Frage.
""")
cat("suspense", """
Und die Antwort ist ...
Schauen wir mal nach.
Gleich wissen wir mehr. Also ich weiß es schon.
Dann lösen wir mal auf.
Jetzt wird es ernst.
""")
cat("locked", """
Alle haben sich entschieden. Zurück geht nicht mehr.
Die Antworten sind drin. Das Bereuen beginnt in wenigen Sekunden.
""")
cat("hurry", """
Die Uhr läuft übrigens. Nur so als Hinweis.
Noch jemand? Wir haben nur bis heute Abend.
""")
# ---------------------------------------------------------------- bidding
cat("bid_first", """
Ein Anfang. Mehr nicht, aber ein Anfang.
Vorsichtig, vorsichtig. Wer traut sich mehr zu?
Das Gebot steht. Kann das jemand überbieten?
Das hat sogar meine Mutter schon geschafft. Mehr?
""")
cat("bid_up", """
Oh, da geht noch was!
Wir halten fest: Das wurde freiwillig gesagt.
Mutig! Oder verwirrt. Beides ist willkommen.
Und es steigt weiter. Im Gegensatz zu meinem Gehalt.
Das wird ja immer schöner!
Hat das Publikum das gehört? Ich habe es gehört.
Du kannst natürlich noch höher gehen. Wir haben den ganzen Abend Zeit.
""")
cat("bid_extreme", """
Moment. Sagst du das noch mal? Für das Protokoll.
Ich wünsche deiner Familie alles Gute.
Wir haben die Versicherung informiert. Es kann losgehen.
Das ist entweder genial oder sehr, sehr dumm. Ich tippe auf zweitens.
Nur zur Sicherheit: Du hast die Aufgabe gelesen, ja?
""")
cat("bid_none", """
Keiner traut sich? Dann bestimme ich eben jemanden.
Niemand bietet. Früher hatten die Leute noch Mut!
""")
cat("bid_out", """
Ausgestiegen. Vernunft! In meiner Sendung!
Eine kluge Entscheidung. Langweilig, aber klug.
""")
cat("buzz", """
Buzzer! Da glaubt jemand kein Wort.
Der Buzzer! Jetzt wird es verbindlich.
Und schon ist Schluss mit Angeben.
Da hat jemand genug gehört.
""")
cat("last_chance", """
Letzte Chance, das noch zu überbieten.
Noch jemand? Danach gibt es kein Zurück.
""")
cat("prove", """
Dann wollen wir doch mal sehen.
Große Worte. Jetzt bitte die Taten dazu.
Öffnet die Tore!
Das Publikum glaubt an dich. Ich persönlich möchte mich noch nicht festlegen.
Du wolltest es so. Bitte schön.
""")
cat("ch_win", """
Geschafft! Ich nehme alles zurück. Fast alles.
Unglaublich! Das war gar nicht gelogen!
Bestanden! Ich habe nie gezweifelt. Schneiden Sie das bitte so.
Respekt. Dieses Wort sage ich sonst nur zu meinem Friseur.
""")
cat("ch_lose", """
Das war vermutlich die teuerste Fehlentscheidung dieser Sendung.
Leider nein. Aber das Publikum wurde gut unterhalten.
Große Klappe, kleine Ausbeute.
Das hatte ich mir irgendwie länger vorgestellt.
Tja. Hättest du mal weniger gesagt.
""")
cat("ch_close", """
So knapp! Ich kann gar nicht hinsehen. Habe aber alles gesehen.
Ganz kurz davor. Das ist die schlimmste Art zu verlieren.
""")
cat("counter", """
Du warst dir ja sehr sicher, dass das nicht klappt. Kannst du es denn selbst?
Gebuzzert ist schnell. Jetzt zeig du es uns!
""")
cat("counter_no", """
Verstehe. Kritik ja, Leistung nein.
Kein Interesse? Das habe ich mir gedacht.
""")
cat("counter_yes", """
Oh! Jetzt wird es persönlich.
Das gefällt mir. Bitte einmal in die Arena.
""")
cat("encore", """
Punkte sichern oder noch einmal alles riskieren? Ich weiß, was ich sehen will.
Wie wäre es mit einer Zugabe? Für das Publikum. Und für mich.
""")
cat("encore_yes", """
Gier ist eine wunderbare Sache. Vor allem für die Quote!
Das wollte ich hören!
""")
cat("encore_no", """
Sicher ist sicher. Und sicher ist langweilig.
Die Punkte sind im Trockenen. Weise.
""")
# ---------------------------------------------------------------- experiments
cat("exp_ready", """
Bitte alle einen Schritt zurück. Wir auch.
Alles echt, nichts gestellt. Die Beteiligten wurden nicht gefragt.
Der Versuch läuft. Bitte nicht nachmachen. Oder doch, ist ja Minecraft.
""")
cat("exp_done", """
Damit hätten wir das auch geklärt.
Und das, liebe Kinder, nennt man Wissenschaft.
Wer räumt das jetzt eigentlich auf?
""")
cat("exp_surprise", """
Damit hat hier niemand gerechnet!
Was war das denn? Können wir das noch mal sehen? Nein? Schade.
""")
cat("exp_timeout", """
So wird das nichts mehr. Die Regie bricht ab.
Wir zählen, was jetzt noch steht.
""")
cat("mob_fight", """
Auf der einen Seite Fäuste, auf der anderen Seite Zähne. Los!
Fairer Kampf! Also fast.
""")
# ---------------------------------------------------------------- arenas
cat("arena_go", """
Und los!
Viel Glück! Ihr werdet es brauchen.
Möge der Bessere gewinnen. Oder der mit mehr Glück.
""")
cat("arena_mid", """
Da unten geht es ja zu wie im Schlussverkauf.
Ich sehe viel Einsatz und wenig Plan.
Das Publikum steht schon. Wegen der Sicht, aber immerhin.
""")
cat("arena_fall", """
Und weg ist er. Oder sie. Weg jedenfalls.
Der Boden war leider woanders.
Das sah schmerzhaft aus. Schön!
Unten ist es auch ganz nett.
""")
cat("arena_end", """
Schluss! Aus! Hände weg von den Requisiten!
Und das war es! Zurück ins Studio, bitte Füße abtreten.
Feierabend! Das war sehenswert.
""")
cat("arena_draw", """
Unentschieden. Das mag niemand, am wenigsten ich.
""")
# ---------------------------------------------------------------- show
cat("transition", """
Weiter geht es!
Die nächste Runde. Wir haben noch Budget.
Einmal durchatmen. Das reicht.
Und jetzt etwas völlig anderes. Fast völlig.
Bleiben Sie dran. Sie können ja eh nicht weg.
Nächste Runde! Der Bühnentechniker hat schon geschwitzt.
""")
cat("lead_change", """
Wir haben eine neue Führung! Bitte nicht zu früh freuen.
Führungswechsel! Das gefällt der Quote.
""")
cat("tight", """
Das ist eng da oben. Eine Runde kann alles ändern.
Zwischen den Plätzen passt gerade kein Blatt Papier.
""")
cat("runaway", """
Da zieht jemand davon. Die anderen dürfen gern etwas dagegen tun.
""")
cat("halftime", """
Halbzeit! Kurzer Blick auf die Punkte. Bitte nicht weinen.
Die Hälfte ist geschafft. Manche von euch sehen auch so aus.
Halbzeit! Es ist noch alles drin.
""")
cat("joker", """
Ein Joker! Endlich denkt mal jemand mit.
Da wird ein Joker gezogen. Hoffentlich lohnt er sich.
""")
cat("stake_high", """
Alles rein? Ich liebe diese Sendung.
Ein hoher Einsatz. Ich hole schon mal Taschentücher.
""")
cat("stake_low", """
Sehr vorsichtig. Man sieht, wer hier Miete zahlt.
""")
cat("chest_offer", """
Ich mache dir ein Angebot. Sichere Punkte, und die Kiste bleibt zu.
""")
cat("chest_good", """
Volltreffer! Die Kiste war gut gefüllt.
""")
cat("chest_bad", """
Oh. Da war wohl jemand schneller. Oder die Redaktion geizig.
""")
cat("leave", """
Da ist jemand gegangen. War es etwas, das ich gesagt habe?
""")
cat("streak", """
Schon wieder richtig! Ich fange an, mir Sorgen um meine Karten zu machen.
Das ist eine Serie! Bitte nicht anfassen, sonst reißt sie.
Läuft bei dir. Mach einfach so weiter und erzähl keinem, warum.
""")
cat("drought", """
Auch ein blindes Huhn findet mal ein Korn. Wir warten noch.
Dabei sein ist alles. Sagt man. Zu den Verlierern.
""")
cat("sleep", """
Da vorne schläft jemand. Bitte leise weiterspielen.
Eine Kandidatin oder ein Kandidat ist innerlich schon zu Hause.
""")
cat("bots", """
Weil heute niemand sonst Zeit hatte, spielen zwei Freunde der Redaktion mit.
""")
cat("teams", """
Heute wird in Teams gespielt. So kann man die Schuld verteilen.
Teams! Dann darf ab jetzt auch der Nebenmann falschliegen.
""")
cat("category", """
Bei diesem Thema würde ich mich ja auskennen.
Ein schönes Thema. Meine Beileidsbekundungen.
Oh, dieses Thema! Da habe ich letzte Woche etwas drüber geträumt.
""")
cat("idle", """
Ich hatte mal ein Haustier. Es war ein Kaktus. Er ist weggelaufen.
Mein Anzug ist übrigens geliehen. Bitte nichts spritzen lassen.
Falls jemand meinen Autoschlüssel findet: Er liegt vermutlich im Lavabecken.
Kurzer Gruß an meine Mutter. Sie schaut nicht zu, aber trotzdem.
""")
cat("bravo", """
Großer Applaus dafür!
Das Publikum tobt. Und niemand hat ihm Geld gegeben.
""")
cat("last_round", """
Die letzte Runde vor dem Finale. Wer jetzt noch aufholen will, sollte damit anfangen.
""")
cat("rejoin", """
Da ist ja wieder jemand! Die Schnittchen sind leider alle.
""")
# ---------------------------------------------------------------- finale
cat("final", """
Meine Damen und Herren, jetzt gilt es. Das Finale!
Alles, was bisher war, war Aufwärmen. Willkommen im Finale!
""")
cat("final_1", """
Erster Teil: schnelles Wissen. Und es wird von Frage zu Frage schwerer.
""")
cat("final_2", """
Zweiter Teil: das letzte Experiment. Wir haben noch Sprengstoff übrig.
""")
cat("final_3", """
Die letzte Entscheidung. Ihr kennt nur das Thema. Wie viel ist es euch wert?
""")
cat("tiebreak", """
Gleichstand! Dann muss eben ein Stichkampf her.
""")
cat("winner", """
Wir haben einen Sieger! Applaus bitte!
Und der Pokal geht an die richtige Adresse. Herzlichen Glückwunsch!
Was für ein Abend! Und was für ein Pokal. Er ist nur vergoldet, aber psst.
""")
cat("goodbye", """
Das war Quiz! Ich war Rainer Zufall. Und ihr wart auch dabei.
Danke fürs Zuschauen! Nächstes Mal wieder, wenn die Bühne repariert ist.
""")
# ---------------------------------------------------------------- the trailer
cat("t_open", "Guten Abend! Mein Name ist Rainer Zufall. Und das hier ist Quiz.")
cat("t_studio", "Eine Bühne, ein Buzzer, und Kandidaten, die sich hoffnungslos überschätzen.")
cat("t_formats", "Ihr ratet, ihr schätzt, ihr buzzert. Und wir messen gnadenlos nach.")
cat("t_bid", "Wer die größte Klappe hat, muss es beweisen.")
cat("t_tests", "Was passiert, wenn? Bei uns wird nicht diskutiert. Bei uns wird ausprobiert!")
cat("t_games", "Über zwanzig Arenen warten hinter dieser Wand. Und keine davon ist versichert.")
cat("t_final", "Am Ende setzt ihr alles auf eine einzige Antwort.")
cat("t_end", "Quiz. Die Antworten kenne ich. Und ihr?")

# Spoken first when there is not enough time to record everything.
FIRST = "t_open t_studio t_formats t_bid t_tests t_games t_final t_end welcome candidates begin final final_1 final_2 final_3 winner goodbye".split()
