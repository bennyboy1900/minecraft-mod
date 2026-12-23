L={}
def a(k,en,de): L['lockout.'+k]=(en,de)
def m(p,rows):
    for r in rows.strip().split('\n'):
        k,en,de=[x.strip() for x in r.split('|')]; a(p+k,en,de)
def s(rows):
    for r in rows.strip().split('\n'):
        k,en,de,den,dde=[x.strip() for x in r.split('|')]; a('setting.'+k,en,de); a('setting.'+k+'.desc',den,dde)
m('mode.','''
market|Market|Markt
market.short|Trade, get rich, win|Handeln, reich werden, gewinnen
market.desc|Everybody starts with the same coins. Sell what the world gives, watch the prices and buy tools nobody else has. The richest player wins when the market closes.|Alle starten mit gleich vielen Münzen. Verkauf, was die Welt hergibt, achte auf die Preise und kauf Werkzeuge, die es sonst nirgends gibt. Wer am Ende am reichsten ist, gewinnt.
''')
a('group.market','Market','Markt')
s('''
market_time|Round length|Rundenlänge|After this time the market closes and the richest player wins.|Nach dieser Zeit schließt der Markt und der reichste Spieler gewinnt.
market_start|Starting coins|Startmünzen|What everybody owns at the beginning.|Was jeder am Anfang besitzt.
market_swing|Prices react|Preise reagieren|How strongly prices move with every sale and every event.|Wie stark sich Preise bei jedem Verkauf und jedem Event bewegen.
market_events|Economy events|Wirtschaftsevents|Average time between two events that shake the market.|Durchschnittliche Zeit zwischen zwei Events, die den Markt bewegen.
market_orders|Big orders|Großaufträge|Villagers pay extra for a large amount of one item. The first one to deliver gets the money.|Dorfbewohner zahlen extra für eine große Menge eines Gegenstands. Wer zuerst liefert, bekommt das Geld.
market_shop|Shop|Laden|Everything, only ordinary goods, or no shop at all.|Alles, nur gewöhnliche Waren oder gar kein Laden.
market_rivalry|Dirty tricks|Fiese Tricks|The shop sells toll gates and rumours against other players.|Der Laden verkauft Zollschranken und Gerüchte gegen andere Spieler.
market_board|Ranking|Rangliste|Always visible, hidden for the last ten minutes, or never visible.|Immer sichtbar, in den letzten zehn Minuten versteckt oder nie sichtbar.
market_death|Lost by dying|Verlust beim Tod|Share of your coins you lose when you die. A player who kills you gets them.|Anteil deiner Münzen, den du beim Sterben verlierst. Tötet dich ein Spieler, bekommt er sie.
market_wealth|What counts|Was zählt|Only coins, or also everything in your pockets at the closing price.|Nur Münzen oder auch alles in den Taschen zum Schlusskurs.
''')
m('option.','''
coins|%s coins|%s Münzen
market_swing.calm|Calmly|Ruhig
market_swing.normal|Normal|Normal
market_swing.wild|Wildly|Wild
market_events.off|Off|Aus
market_shop.full|Everything|Alles
market_shop.simple|Goods only|Nur Waren
market_shop.off|Closed|Geschlossen
market_board.visible|Visible|Sichtbar
market_board.late|Secret finale|Geheimes Finale
market_board.hidden|Hidden|Versteckt
market_wealth.coins|Coins|Münzen
market_wealth.all|Coins and items|Münzen und Items
''')
m('wall.','''
market_hint|Selling a lot of one thing makes it cheap. Look for what others leave behind.|Viel vom Gleichen macht es billig. Such dir, was andere liegen lassen.
market_hint2|Alone you play for your own best result.|Allein spielst du um dein eigenes bestes Ergebnis.
market_step.1|1. Gather and sell before the price falls.|1. Sammeln und verkaufen, bevor der Preis fällt.
market_step.2|2. Follow the news and buy better tools.|2. Nachrichten verfolgen und bessere Werkzeuge kaufen.
market_step.3|3. Own the most coins when the market closes.|3. Zum Marktschluss die meisten Münzen besitzen.
''')
a('countdown.market','MARKET OPENS!','MARKT ERÖFFNET!')
m('market.','''
tab.sell|Sell|Verkaufen
tab.buy|Buy|Kaufen
tab.shop|Shop|Laden
tab.news|News|Nachrichten
category.ores|Ores|Erze
category.stone|Stone|Stein
category.wood|Wood|Holz
category.nature|Nature|Natur
category.food|Food|Essen
category.mobs|Loot|Beute
category.nether|Nether|Nether
category.ocean|Ocean|Ozean
category.end|End|Ende
kind.special|Special items|Special Items
kind.service|Services|Dienste
kind.goods|Goods|Waren
kind.book|Books|Bücher
closing|Market closes|Marktschluss
rumour|Rumour, event in %s|Gerücht, Event in %s
tip|Insider tip, starts in %s|Insidertipp, beginnt in %s
hand|%1$s: sell for %2$s|%1$s: für %2$s verkaufen
confirm|%1$s again: sell for %2$s|Nochmal %1$s: für %2$s verkaufen
toll|You pay toll: %s|Du zahlst Zoll: %s
toll_own|Your toll gate: %s|Deine Zollschranke: %s
nothing|You have nothing the market buys.|Du hast nichts, was der Markt kauft.
nothing_hint|Almost everything counts: ores, wood, crops, mob loot, crafted items.|Fast alles zählt: Erze, Holz, Ernte, Mob-Beute, Gecraftetes.
sell_all|All +%s|Alle +%s
sell_some|Sell %1$s for %2$s|%1$s für %2$s verkaufen
owned|In your pockets: %s|In deinen Taschen: %s
buy|Buy %s|%s kaufen
shop_closed|Nothing for sale here in this round.|Hier gibt es in dieser Runde nichts zu kaufen.
orders|Big orders|Großaufträge
no_orders|Nobody is looking for anything right now. New orders come every few minutes.|Gerade sucht niemand etwas. Alle paar Minuten kommen neue Aufträge.
orders_off|Big orders are switched off.|Großaufträge sind ausgeschaltet.
reward|Pays %s|Zahlt %s
deliver|Deliver|Liefern
ores_found|Ores around you: %s|Erze in deiner Nähe: %s
last_minutes|The market closes in five minutes|Der Markt schließt in fünf Minuten
last_minute|One minute left: sell what you have!|Noch eine Minute: Verkauf, was du hast!
alone_won|The market is closed|Der Markt ist geschlossen
alone_lost|The market is closed|Der Markt ist geschlossen
news.event|%s|%s
news.over|Over: %s|Vorbei: %s
news.tax|%1$s pays %2$s coins of tax|%1$s zahlt %2$s Münzen Steuern
news.order|Wanted: %1$s× %2$s for %3$s coins|Gesucht: %1$s× %2$s für %3$s Münzen
news.delivered|%1$s delivers %2$s× %3$s for %4$s coins|%1$s liefert %2$s× %3$s für %4$s Münzen
news.big_sale|%1$s sells %2$s× %3$s for %4$s|%1$s verkauft %2$s× %3$s für %4$s
news.chest_sale|%1$s sells a chest with %2$s items for %3$s|%1$s verkauft eine Kiste mit %2$s Gegenständen für %3$s
news.shop|%1$s buys: %2$s|%1$s kauft: %2$s
news.lottery|%1$s wins the lottery: %2$s coins|%1$s gewinnt die Lotterie: %2$s Münzen
news.insured|The insurance pays: %1$s keeps %2$s coins|Die Versicherung zahlt: %1$s behält %2$s Münzen
news.rumour|People say bad things about: %s|Man erzählt sich Schlechtes über: %s
news.robbed|%2$s kills %1$s and takes %3$s coins|%2$s tötet %1$s und nimmt %3$s Münzen
news.death|%1$s dies and loses %2$s coins|%1$s stirbt und verliert %2$s Münzen
''')
m('error.','''
too_expensive|You do not have enough coins.|Dafür hast du nicht genug Münzen.
not_sellable|Nobody on the market wants that.|Das will auf dem Markt niemand haben.
nothing_to_sell|There is nothing in it the market buys.|Darin ist nichts, was der Markt kauft.
not_enough_goods|You do not have enough of it yet.|Davon hast du noch nicht genug.
insured|You are already insured.|Du bist schon versichert.
toll_active|There is already a toll gate.|Es steht schon eine Zollschranke.
no_sales_yet|Your opponents have not sold anything yet.|Deine Gegner haben noch nichts verkauft.
''')
m('stat.','''
coins|Coins|Münzen
earned|Earned|Eingenommen
best|Best sale|Bester Verkauf
sold|Items sold|Verkaufte Gegenstände
spent|Spent|Ausgegeben
orders|Big orders|Großaufträge
''')
m('award.','''
big_deal|Deal of the Day|Deal des Tages
big_deal.desc|Best single sale: %s coins|Bester Einzelverkauf: %s Münzen
supplier|Reliable Supplier|Zuverlässiger Lieferant
supplier.desc|Big orders delivered: %s|Gelieferte Großaufträge: %s
big_spender|Big Spender|Spendierhosen
big_spender.desc|Coins spent: %s|Ausgegebene Münzen: %s
farmer|Farmer of the Year|Bauer des Jahres
farmer.desc|Fields harvested with the Star Hoe: %s|Mit der Sternenhacke geerntete Felder: %s
''')
a('result.chart','Wealth','Vermögen')
for k,en,de in [('market.coin','Coins clink','Münzen klimpern'),('market.jackpot','Big deal','Großes Geschäft'),('market.buy','Something is bought','Etwas wird gekauft'),('market.bell','Market bell rings','Marktglocke läutet')]: L['subtitles.lockout.'+k]=(en,de)
