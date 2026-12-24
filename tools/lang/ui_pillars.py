L={}
def m(p,rows):
    for r in rows.strip().split('\n'):
        k,en,de=[x.strip() for x in r.split('|')]; L[p+k]=(en,de)
def s(p,rows):
    """Name and description in one line."""
    for r in rows.strip().split('\n'):
        k,en,de,den,dde=[x.strip() for x in r.split('|')]; L[p+k]=(en,de); L[p+k+'.desc']=(den,dde)
def item(rows):
    for r in rows.strip().split('\n'):
        k,en,de,den,dde=[x.strip() for x in r.split('|')]; L['item.lockout.'+k]=(en,de); L['item.lockout.'+k+'.hint']=(den,dde)

L['key.lockout.skill']=('Special ability (events, Lucky Pillars)','Spezialfähigkeit (Events, Lucky Pillars)')
m('lockout.','''
mode.pillars|Lucky Pillars|Lucky Pillars
mode.pillars.short|Random items, long way down|Zufallsitems, tiefer Abgrund
mode.pillars.desc|Everybody stands on a pillar of their own and gets a random item every few seconds. Build, throw, push. The last one standing wins.|Jeder steht auf seiner eigenen Säule und bekommt alle paar Sekunden ein zufälliges Item. Bauen, werfen, schubsen. Wer zuletzt steht, gewinnt.
countdown.pillars|DON'T FALL!|NICHT FALLEN!
group.pillars_arena|Arena|Arena
group.pillars_arena.desc|How the pillars stand, build height and border.|Wie die Säulen stehen, Bauhöhe und Grenze.
group.pillars_items|Items|Items
group.pillars_items.desc|How often, how fair and what is in the middle.|Wie oft, wie fair und was es in der Mitte gibt.
group.pillars_kinds|Kinds|Kategorien
group.pillars_kinds.desc|Which kinds of Minecraft items can come.|Welche Arten von Minecraft-Items kommen können.
group.pillars_powers|Extras|Extras
group.pillars_powers.desc|Abilities and how they are handed out.|Fähigkeiten und wer welche bekommt.
group.pillars_rules|Rules|Regeln
group.pillars_rules.desc|Lives, starting kit, damage and round length.|Leben, Startausrüstung, Schaden und Rundenlänge.
group.pillars_bans|Block list|Sperrliste
group.pillars_bans.desc|Switch off single items and abilities.|Einzelne Items und Fähigkeiten ausschalten.
''')
s('lockout.setting.','''
pl_preset|Presets|Voreinstellungen|Many settings with one click.|Viele Einstellungen mit einem Klick.
pl_map|Map|Karte|Where the pillars stand.|Wo die Säulen stehen.
pl_height|Pillar height|Säulenhöhe|How tall the pillars are.|Wie hoch die Säulen sind.
pl_width|Pillar width|Säulenbreite|How much room everybody has at the start.|Wie viel Platz jeder am Anfang hat.
pl_spacing|Distance|Abstand|From one pillar to the next.|Von einer Säule zur nächsten.
pl_limit|Build height|Bauhöhe|How far up you may build above the pillars.|Wie weit man über die Säulen hinaus bauen darf.
pl_border|Border|Grenze|When the world border closes in.|Wann die Weltgrenze enger wird.
pl_border_speed|Border speed|Grenztempo|How fast it closes in.|Wie schnell sie enger wird.
pl_pace|Map dangers|Gefahren der Karte|How often the map itself strikes: lava, storms, machines.|Wie oft die Karte selbst zuschlägt: Lava, Stürme, Maschinen.
pl_interval|New item every|Neues Item alle|Time between two items.|Zeit zwischen zwei Items.
pl_spread|Distribution|Verteilung|How luck is dealt out.|Wie das Glück verteilt wird.
pl_same|Same for all|Alle dasselbe|Everybody gets the same item at the same time.|Jeder bekommt gleichzeitig dasselbe Item.
pl_custom|Lucky Items|Lucky Items|Five items that only exist in this mode.|Fünf Items, die es nur in diesem Modus gibt.
pl_custom_rate|Lucky Item chance|Lucky-Item-Chance|How often an item is a Lucky Item.|Wie oft ein Item ein Lucky Item ist.
plk_blocks|Blocks|Blöcke|Everything to build with.|Alles zum Bauen.
plk_weapons|Weapons|Waffen|Swords, axes, bows and the mace.|Schwerter, Äxte, Bögen und der Streitkolben.
plk_armor|Armor|Rüstung|Something to wear.|Etwas zum Anziehen.
plk_tools|Tools|Werkzeuge|Pickaxes, shovels, shears and rods.|Spitzhacken, Schaufeln, Scheren und Angeln.
plk_food|Food|Essen|From bread to pufferfish.|Vom Brot bis zum Kugelfisch.
plk_projectiles|Projectiles|Geschosse|Arrows, snowballs, pearls, wind charges.|Pfeile, Schneebälle, Perlen, Windkugeln.
plk_redstone|Redstone|Redstone|Pistons, TNT and everything with a switch.|Kolben, TNT und alles mit Schalter.
plk_potions|Potions|Tränke|To drink and to throw.|Zum Trinken und zum Werfen.
plk_eggs|Spawn eggs|Spawn-Eier|Pets with bad intentions.|Haustiere mit bösen Absichten.
plk_enchanted|Enchanted|Verzaubertes|Books and enchanted gear.|Bücher und verzauberte Ausrüstung.
plk_buckets|Buckets|Eimer|Water, lava and fish.|Wasser, Lava und Fisch.
plk_decoration|Decoration|Deko|Pretty useless, mostly.|Hübsch und meistens nutzlos.
plk_transport|Transport|Transport|Boats, minecarts, saddles.|Boote, Loren, Sättel.
plk_rare|Rare finds|Seltenes|Totems, elytra, golden apples.|Totems, Elytren, goldene Äpfel.
pl_abilities|Abilities|Fähigkeiten|Everybody has one ability on a key of their own.|Jeder hat eine Fähigkeit auf einer eigenen Taste.
pl_assign|Who gets which|Wer bekommt was|How the abilities are handed out.|Wie die Fähigkeiten verteilt werden.
pl_rotate|New ability every|Neue Fähigkeit alle|Then everybody gets another one.|Dann bekommt jeder eine andere.
pl_cooldown|Cooldown|Abklingzeit|How long abilities need to recharge.|Wie lange Fähigkeiten zum Aufladen brauchen.
pl_time|Round length|Rundenlänge|After this the endgame starts.|Danach beginnt das Endspiel.
pl_sudden|Endgame|Endspiel|When time is up, the map falls apart. Otherwise lives and kills decide.|Wenn die Zeit um ist, zerfällt die Karte. Sonst entscheiden Leben und Kills.
pl_lives|Lives|Leben|How often you may fall.|Wie oft man fallen darf.
pl_kit|Starting kit|Startausrüstung|What everybody has from the beginning.|Was jeder von Anfang an hat.
pl_fall|Fall damage|Fallschaden|Off means only the abyss counts.|Aus heißt: Nur der Abgrund zählt.
pl_regen|Regeneration|Regeneration|Hearts grow back.|Herzen wachsen nach.
pl_hunger|Hunger|Hunger|You have to eat.|Man muss essen.
pl_knockback|Knockback|Rückstoß|How far hits send you flying.|Wie weit Treffer einen schleudern.
pl_friendly|Friendly fire|Teambeschuss|Team mates can hit each other.|Teamkollegen können sich treffen.
pl_layout|Formation|Aufstellung|How the pillars stand around the middle.|Wie die Säulen um die Mitte stehen.
pl_double|Chance of two|Chance auf zwei|You always get one item. This is the chance of getting two.|Es gibt immer ein Item. Das ist die Chance, dass es zwei sind.
pl_loot|Chests in the middle|Truhen in der Mitte|New loot every 90 seconds, only once, or none.|Alle 90 Sekunden neue Beute, nur einmal oder gar nicht.
pl_custom_max|Lucky Items at most|Lucky Items höchstens|So many per player and round. Chests do not count.|So viele pro Spieler und Runde. Truhen zählen nicht mit.
''')
s('lockout.option.pl_preset.','''
classic|Classic|Klassisch|Pillars and luck, nothing else.|Säulen und Glück, sonst nichts.
enhanced|Enhanced|Erweitert|Everything on, nicely mixed. Good for the first round.|Alles an, gut gemischt. Gut für die erste Runde.
chaos|Chaos|Chaos|An item every 3 seconds, new abilities all the time.|Alle 3 Sekunden ein Item, ständig neue Fähigkeiten.
competitive|Competitive|Wettkampf|Same items and same ability for everybody.|Gleiche Items und gleiche Fähigkeit für alle.
overpowered|Overpowered|Übermächtig|Armor from the start and the strongest items.|Rüstung ab Start und die stärksten Items.
party|Party|Party|Three lives, double knockback, no fall damage.|Drei Leben, doppelter Rückstoß, kein Fallschaden.
custom|Custom|Eigene|Your own mix.|Deine eigene Mischung.
''')
s('lockout.option.pl_map.','''
random|Surprise|Überraschung|A different map every round.|Jede Runde eine andere Karte.
classic|Classic|Classic|Just pillars, sky and a long way down.|Nur Säulen, Himmel und ein langer Weg nach unten.
inferno|Inferno|Inferno|Geysers shoot out of the lava. They like bridge builders.|Geysire schießen aus der Lava. Am liebsten unter Brückenbauern.
vault|The Vault|The Vault|A strongroom in the middle. It opens once a minute.|Ein Tresor in der Mitte. Er geht einmal pro Minute auf.
rising_lava|Rising Lava|Rising Lava|The lava rises. All the time.|Die Lava steigt. Die ganze Zeit.
frozen_peaks|Frozen Peaks|Frozen Peaks|Lonely peaks and sudden snowstorms.|Einsame Gipfel und plötzliche Schneestürme.
sky_ruins|Sky Ruins|Sky Ruins|A temple in the evening light. One chest is hidden.|Ein Tempel im Abendlicht. Eine Truhe ist versteckt.
deep_ocean|Deep Ocean|Deep Ocean|Falling in is fine. Something down there disagrees.|Reinfallen ist okay. Etwas da unten sieht das anders.
clockwork|Clockwork|Clockwork|A giant clock that stopped long ago. Nothing moves but you.|Eine riesige Uhr, die längst stehen geblieben ist. Nur du bewegst dich.
abyss|The Abyss|The Abyss|Gates float far below. Fall into one and you are back up.|Tief unten schweben Tore. Fall in eins und du bist wieder oben.
collapse|Collapse|Collapse|There is ground below. It hurts, and it gets smaller.|Unten ist Boden. Er tut weh und wird kleiner.
toybox|Toybox|Toybox|You are tiny and the toys are not.|Du bist winzig, das Spielzeug nicht.
greenhouse|Greenhouse|Greenhouse|Fall into the pond, climb back up. The flower in the middle bites.|Fall in den Teich, kletter wieder hoch. Die Blume in der Mitte beißt.
''')
m('lockout.option.','''
blocks|%s blocks|%s Blöcke
pl_limit.off|No limit|Ohne Limit
pl_border.off|Off|Aus
pl_border.late|In the endgame|Im Endspiel
pl_border.always|From the start|Von Anfang an
pl_border_speed.slow|Slow|Langsam
pl_border_speed.normal|Normal|Normal
pl_border_speed.fast|Fast|Schnell
pl_pace.off|Off|Aus
pl_pace.calm|Rarely|Selten
pl_pace.normal|Normal|Normal
pl_pace.wild|Often|Oft
pl_spread.true|Pure luck|Reines Glück
pl_spread.balanced|Balanced|Ausgeglichen
pl_spread.progressive|Gets better|Wird besser
pl_spread.same|Same for all|Alle gleich
pl_spread.chaos|Chaos|Chaos
pl_assign.random|Random|Zufall
pl_assign.choice|Pick 1 of 3|1 aus 3
pl_assign.free|Free choice|Freie Wahl
pl_assign.same|Same for all|Alle gleich
pl_assign.rotate|Changing|Wechselnd
pl_kit.none|Nothing|Nichts
pl_kit.blocks|Some blocks|Ein paar Blöcke
pl_kit.basic|Blocks and sword|Blöcke und Schwert
pl_kit.armored|Full armor|Volle Rüstung
pl_layout.map|Fits the map|Passend zur Karte
pl_layout.ring|Circle|Kreis
pl_layout.star|Star|Stern
pl_layout.rows|Two rows|Zwei Reihen
pl_layout.scattered|Scattered|Verstreut
pl_loot.off|None|Keine
pl_loot.once|Once|Einmal
pl_loot.refill|Refilled|Aufgefüllt
pl_custom_max.unlimited|No limit|Ohne Limit
''')
item('''
grappling_hook|Grappling Hook|Enterhaken|Pulls you to a block. Sneak to let go. Does not work next to other players.|Zieht dich zu einem Block. Schleichen lässt los. Neben anderen Spielern hält er nicht.
giant_mushroom|Giant Mushroom|Riesenpilz|Eat it and grow. The floor will not like that.|Essen und wachsen. Der Boden wird das nicht mögen.
magic_beans|Magic Beans|Zauberbohnen|Look at the ground: a stalk grows up. Look ahead: a bridge grows out.|Blick auf den Boden: Ranke nach oben. Blick nach vorn: Brücke ins Leere.
cannon|Human Cannon|Menschenkanone|Put it down, climb in, aim. Three shots, for anybody.|Hinstellen, reinklettern, zielen. Drei Schuss, für jeden.
balloons|Balloons|Ballons|Four carry you up, one does not. Everybody can pop them.|Vier tragen dich hoch, einer nicht mehr. Jeder kann sie platzen lassen.
''')
s('lockout.skill.','''
dash|Dash|Sprint|Shoot forward and ram whoever is in the way.|Schieß nach vorn und ramm, wer im Weg steht.
builder|Builder|Baumeister|Three planks straight ahead.|Drei Bretter geradeaus.
time_freeze|Time Freeze|Zeitstopp|A bubble in which arrows stop and enemies crawl.|Eine Blase, in der Pfeile stehen und Gegner kriechen.
decoy|Decoy|Doppelgänger|A copy of you walks off and explodes. You are invisible.|Eine Kopie von dir läuft los und knallt. Du bist unsichtbar.
earthbender|Earthbender|Erdbändiger|Three rocks fly where you look.|Drei Brocken fliegen dahin, wo du hinschaust.
reroll|Reroll|Neu würfeln|Trade the item in your hand for a new random one.|Tausch das Item in deiner Hand gegen ein neues zufälliges.
burst|Burst|Druckwelle|Throws everybody around you back. Arrows too.|Wirft alle um dich herum zurück. Pfeile auch.
stomp|Stomp|Stampfer|Jump up, crash down. Whoever stands close goes flying.|Hochspringen, runterkrachen. Wer nah dran steht, fliegt.
spider|Spider|Spinne|Walls hold you for 8 seconds. Sneak to hang on.|8 Sekunden lang halten dich Wände. Schleichen zum Festhalten.
bulwark|Bulwark|Bollwerk|A wall shoots up in front of you.|Vor dir schießt eine Mauer hoch.
air_jump|Double Jump|Doppelsprung|Jump once more in the air.|Spring in der Luft noch mal.
lifeline|Lifeline|Rettungsleine|Falling? It pulls you back to where you stood.|Du fällst? Sie zieht dich dahin zurück, wo du standest.
fireball|Fireball|Feuerball|Straight from the ghast. Can be hit back.|Direkt vom Ghast. Kann zurückgeschlagen werden.
tornado|Whirlwind|Wirbelwind|Wanders off and lifts whoever is too slow.|Zieht los und hebt hoch, wer zu langsam ist.
double|Double|Verdoppler|Doubles the item in your hand, up to 16.|Verdoppelt das Item in deiner Hand, höchstens 16.
''')
m('lockout.pillars.sudden','''
|ENDGAME|ENDSPIEL
.classic|The pillars crumble.|Die Säulen bröckeln.
.inferno|The lava rises to the top.|Die Lava steigt bis ganz nach oben.
.vault|The strongroom falls apart.|Der Tresor fällt auseinander.
.rising_lava|The volcano erupts.|Der Vulkan bricht aus.
.frozen_peaks|The ice melts.|Das Eis schmilzt.
.sky_ruins|The city falls down.|Die Stadt stürzt ab.
.deep_ocean|The sea rises.|Das Meer steigt.
.clockwork|The springs break.|Die Federn springen.
.abyss|The islands are swallowed.|Die Inseln werden verschluckt.
.collapse|The last pieces fall.|Die letzten Stücke fallen.
.toybox|Tidying up time.|Jetzt wird aufgeräumt.
.greenhouse|The roof comes down.|Das Dach kommt runter.
''')
m('lockout.pillars.','''
sudden_soon|One minute until the endgame|Noch eine Minute bis zum Endspiel
too_far|Too far for the hook.|Zu weit für den Haken.
hook_people|Somebody is standing there. The hook does not want to.|Da steht jemand. Der Haken will nicht.
cannon|Aim! %s to climb out|Zielen! %s zum Aussteigen
no_target|Nothing in sight.|Kein Ziel im Blick.
limit|You cannot build any higher.|Höher darfst du nicht bauen.
too_high|Too high! Come down.|Zu hoch! Komm runter.
cold|Something is coming closer. Get out of the water!|Etwas kommt näher. Raus aus dem Wasser!
dummy|Dummy %s|Puppe %s
rotated|New abilities!|Neue Fähigkeiten!
lava_near|The lava is almost here|Die Lava ist gleich da
snowstorm|Snowstorm! Hide behind something.|Schneesturm! Stell dich hinter etwas.
vault_open|The vault is open!|Der Tresor ist offen!
vault_closing|The vault is closing!|Der Tresor schließt!
log.sudden|The endgame begins|Das Endspiel beginnt
log.out|%s is out|%s ist raus
alone_won|All dummies are down!|Alle Puppen liegen unten!
alone_lost|Beaten by a dummy|Gegen Puppen verloren
watching|You are out. Enjoy the show.|Du bist raus. Genieß die Show.
left|%s left|Noch %s
dummies|and %s dummies|und %s Puppen
back|Lives left: %s|Leben übrig: %s
pick|Choose your ability|Wähle deine Fähigkeit
pick_time|After %s seconds luck decides|In %s Sekunden entscheidet das Glück
pick_soon|If you do not choose, luck decides|Wenn du nicht wählst, entscheidet das Glück
pick_later|Later|Später
pick_key|%s: choose ability|%s: Fähigkeit wählen
cooldown|%s seconds cooldown|%s Sekunden Abklingzeit
uses|%s uses|%s Anwendungen
bans.hint|Click to switch things on and off.|Anklicken zum An- und Ausschalten.
bans.on|All on|Alle an
bans.off|All off|Alle aus
bans.reset|Allow everything|Alles erlauben
bans.is_on|Can come|Kann kommen
bans.is_off|Switched off|Ausgeschaltet
empty_hand|Take an item in your hand first.|Nimm erst ein Item in die Hand.
only_falling|Only works while you fall.|Geht nur, wenn du fällst.
no_ground|Nothing below you but air.|Unter dir ist nur Luft.
no_room|No room for that here.|Hier ist kein Platz dafür.
nothing_to_copy|Custom items cannot be doubled.|Custom Items lassen sich nicht verdoppeln.
refill|New loot in the middle!|Neue Beute in der Mitte!
''')
# %1$s is who fell, %2$s who did it.
m('lockout.pillars.death.','''
pushed|%1$s was pushed off by %2$s|%1$s wurde von %2$s runtergeschubst
killed|%1$s was beaten by %2$s|%1$s wurde von %2$s besiegt
fall|%1$s forgot the floor|%1$s hat den Boden vergessen
fire|%1$s is well done|%1$s ist gut durch
blast|%1$s went off with a bang|%1$s ging mit einem Knall
ground|%1$s hit the ground too hard|%1$s ist zu hart gelandet
ice|%1$s is an ice lolly now|%1$s ist jetzt ein Eis am Stiel
water|%1$s cannot breathe water|%1$s kann kein Wasser atmen
other|%1$s did not make it|%1$s hat es nicht geschafft
giant_mushroom|%1$s was trampled by the giant %2$s|%1$s wurde vom Riesen %2$s zertrampelt
grappling_hook|%2$s got the hook into %1$s|%2$s hatte %1$s am Haken
cannon|%2$s fired right through %1$s|%2$s schoss mitten durch %1$s
balloons|%2$s popped %1$s's balloons|%2$s ließ die Ballons von %1$s platzen
magic_beans|%1$s was lifted by %2$s's beans|%1$s wurde von den Bohnen von %2$s hochgehoben
dash|%2$s ran %1$s over|%2$s hat %1$s umgerannt
builder|%2$s built over %1$s|%2$s hat %1$s zugebaut
time_freeze|Time ran out for %1$s, thanks to %2$s|Für %1$s blieb die Zeit stehen, dank %2$s
decoy|%1$s fell for the wrong %2$s|%1$s fiel auf den falschen %2$s herein
earthbender|%2$s threw the ground at %1$s|%2$s bewarf %1$s mit dem Boden
reroll|%2$s had better luck than %1$s|%2$s hatte mehr Glück als %1$s
burst|%2$s blew %1$s off the pillar|%2$s fegte %1$s von der Säule
stomp|%2$s stamped %1$s flat|%2$s hat %1$s plattgemacht
spider|%2$s caught %1$s like a fly|%2$s fing %1$s wie eine Fliege
bulwark|%1$s ran into %2$s's wall|%1$s lernte die Mauer von %2$s kennen
air_jump|%2$s jumped higher than %1$s|%2$s sprang höher als %1$s
lifeline|%2$s let %1$s's line go|%2$s ließ die Leine von %1$s los
fireball|%1$s caught %2$s's fireball|%1$s fing den Feuerball von %2$s
tornado|%2$s's whirlwind took %1$s along|Der Wirbelwind von %2$s nahm %1$s mit
double|%2$s was twice as good as %1$s|%2$s war doppelt so gut wie %1$s
''')
m('lockout.','''
stat.knockouts|Knockouts|Kills
stat.items|Items received|Erhaltene Items
stat.toys_used|Lucky Items used|Benutzte Lucky Items
codex.pillar_items|Lucky Items|Lucky Items
codex.pillar_skills|Abilities|Fähigkeiten
''')
s('lockout.award.','''
pusher|Bouncer|Türsteher|Sent %s down|Hat %s runtergeschickt
toymaker|Toy Collector|Spielkind|Used %s Lucky Items|Hat %s Lucky Items benutzt
''')
