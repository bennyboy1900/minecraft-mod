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

L['key.lockout.skill']=('Lucky Pillars: ability','Lucky Pillars: Fähigkeit')
m('lockout.','''
mode.pillars|Lucky Pillars|Lucky Pillars
mode.pillars.short|Random items, long way down|Zufallsitems, tiefer Abgrund
mode.pillars.desc|Everybody stands on a pillar of their own and gets a random item every few seconds. Build, throw, push. The last one standing wins.|Jeder steht auf seiner eigenen Säule und bekommt alle paar Sekunden ein zufälliges Item. Bauen, werfen, schubsen. Wer zuletzt steht, gewinnt.
countdown.pillars|DON'T FALL!|NICHT FALLEN!
group.pillars_arena|Arena|Arena
group.pillars_arena.desc|Size of the pillars, build height and border.|Größe der Säulen, Bauhöhe und Grenze.
group.pillars_items|Items|Items
group.pillars_items.desc|How often, how many and how fair.|Wie oft, wie viele und wie fair.
group.pillars_kinds|Kinds|Kategorien
group.pillars_kinds.desc|Which kinds of Minecraft items can come.|Welche Arten von Minecraft-Items kommen können.
group.pillars_powers|Extras|Extras
group.pillars_powers.desc|Abilities, events and quests.|Fähigkeiten, Events und Quests.
group.pillars_rules|Rules|Regeln
group.pillars_rules.desc|Lives, starting kit, damage and round length.|Leben, Startausrüstung, Schaden und Rundenlänge.
group.pillars_bans|Block list|Sperrliste
group.pillars_bans.desc|Switch off single items, abilities and events.|Einzelne Items, Fähigkeiten und Events ausschalten.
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
pl_amounts|Several at once|Mehrere auf einmal|Blocks and arrows come as a small stack.|Blöcke und Pfeile kommen als kleiner Stapel.
pl_custom|Lucky Items|Lucky Items|43 items that only exist in this mode.|43 Items, die es nur in diesem Modus gibt.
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
pl_events|Events|Events|Something happens to everybody. Dangerous things are announced.|Etwas passiert allen. Gefährliches wird angekündigt.
pl_event_interval|Event every|Event alle|Time between two events.|Zeit zwischen zwei Events.
pl_quests|Quests|Quests|A task in the middle now and then. The best one gets the loot.|Ab und zu eine Aufgabe in der Mitte. Der Beste bekommt die Beute.
pl_time|Round length|Rundenlänge|After this the endgame starts.|Danach beginnt das Endspiel.
pl_sudden|Endgame|Endspiel|When time is up, the map falls apart. Otherwise lives and kills decide.|Wenn die Zeit um ist, zerfällt die Karte. Sonst entscheiden Leben und Kills.
pl_lives|Lives|Leben|How often you may fall.|Wie oft man fallen darf.
pl_kit|Starting kit|Startausrüstung|What everybody has from the beginning.|Was jeder von Anfang an hat.
pl_fall|Fall damage|Fallschaden|Off means only the abyss counts.|Aus heißt: Nur der Abgrund zählt.
pl_regen|Regeneration|Regeneration|Hearts grow back.|Herzen wachsen nach.
pl_hunger|Hunger|Hunger|You have to eat.|Man muss essen.
pl_knockback|Knockback|Rückstoß|How far hits send you flying.|Wie weit Treffer einen schleudern.
pl_friendly|Friendly fire|Teambeschuss|Team mates can hit each other.|Teamkollegen können sich treffen.
''')
s('lockout.option.pl_preset.','''
classic|Classic|Klassisch|Pillars and luck, nothing else.|Säulen und Glück, sonst nichts.
enhanced|Enhanced|Erweitert|Everything on, nicely mixed. Good for the first round.|Alles an, gut gemischt. Gut für die erste Runde.
chaos|Chaos|Chaos|An item every 3 seconds, an event every 30.|Alle 3 Sekunden ein Item, alle 30 ein Event.
competitive|Competitive|Wettkampf|Same items and same ability for everybody.|Gleiche Items und gleiche Fähigkeit für alle.
overpowered|Overpowered|Übermächtig|Armor from the start and the strongest items.|Rüstung ab Start und die stärksten Items.
party|Party|Party|Three lives, double knockback, no fall damage.|Drei Leben, doppelter Rückstoß, kein Fallschaden.
custom|Custom|Eigene|Your own mix.|Deine eigene Mischung.
''')
s('lockout.option.pl_map.','''
random|Surprise|Überraschung|A different map every round.|Jede Runde eine andere Karte.
classic|Classic|Classic|Just pillars, sky and a long way down.|Nur Säulen, Himmel und ein langer Weg nach unten.
inferno|Inferno|Inferno|Geysers shoot out of the lava. Keep moving.|Geysire schießen aus der Lava. Bleib in Bewegung.
vault|The Vault|The Vault|A strongroom in the middle. Quests open the gates.|Ein Tresor in der Mitte. Quests öffnen die Tore.
rising_lava|Rising Lava|Rising Lava|The lava rises. All the time.|Die Lava steigt. Die ganze Zeit.
frozen_peaks|Frozen Peaks|Frozen Peaks|Slippery peaks, thin ice, sudden snowstorms.|Glatte Gipfel, dünnes Eis, plötzliche Schneestürme.
sky_ruins|Sky Ruins|Sky Ruins|A floating city full of gaps and hidden chests.|Eine schwebende Stadt voller Lücken und versteckter Kisten.
deep_ocean|Deep Ocean|Deep Ocean|Falling in is fine. Something down there disagrees.|Reinfallen ist okay. Etwas da unten sieht das anders.
clockwork|Clockwork|Clockwork|Lifts, sliding bridges and a very big clock hand.|Aufzüge, fahrende Brücken und ein sehr großer Uhrzeiger.
abyss|The Abyss|The Abyss|Portals between the islands. Where they lead changes.|Portale zwischen den Inseln. Wohin, ändert sich.
collapse|Collapse|Collapse|One big square. It gets smaller.|Ein großer Platz. Er wird kleiner.
toybox|Toybox|Toybox|You are tiny and the toys are not.|Du bist winzig, das Spielzeug nicht.
greenhouse|Greenhouse|Greenhouse|Giant flowers, growing bridges and a hungry plant.|Riesige Blumen, wachsende Brücken und eine hungrige Pflanze.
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
''')
item('''
gravity_orb|Gravity Orb|Schwerkraftkugel|Throw it. Everything around it falls up.|Werfen. Alles drumherum fällt nach oben.
swap_pearl|Swap Pearl|Tauschperle|Hit somebody and trade places.|Triff jemanden und tauscht die Plätze.
bridge_blaster|Bridge Blaster|Brückenkanone|Shoots a bridge in front of you.|Schießt eine Brücke vor dich hin.
rewind_clock|Rewind Clock|Rückspuluhr|Back to where you were a few seconds ago. Works while falling.|Zurück zu dir vor ein paar Sekunden. Auch im Fallen.
pocket_black_hole|Pocket Black Hole|Schwarzes Loch to go|Sucks in blocks and people. Then spits them out.|Saugt Blöcke und Leute ein. Dann spuckt es sie aus.
fake_floor|Fake Floor|Falscher Boden|Looks like floor. Is not. You can still walk on it.|Sieht aus wie Boden. Ist keiner. Dich trägt er.
rocket_boots|Rocket Boots|Raketenstiefel|Jump, then sneak in the air. Whoosh.|Springen, dann in der Luft schleichen. Wusch.
magnet_glove|Magnet Glove|Magnethandschuh|Pulls items, arrows and everybody who wears metal.|Zieht Items, Pfeile und jeden an, der Metall trägt.
portable_pillar|Portable Pillar|Säule zum Mitnehmen|A pillar shoots up. Whoever stands there comes along.|Eine Säule schießt hoch. Wer draufsteht, fährt mit.
inventory_grenade|Inventory Grenade|Inventargranate|Shuffles their inventory. Three things fall out.|Mischt fremde Inventare. Drei Sachen fallen raus.
bounce_pad|Bounce Pad|Sprungplatte|Place it and jump on. Anybody can use it.|Hinstellen und draufspringen. Gilt für alle.
mirror_shield|Mirror Shield|Spiegelschild|Everything shot at you flies back for a moment.|Was auf dich fliegt, fliegt kurz zurück.
block_eater|Block Eater|Blockfresser|Eats its way through walls. Burps the blocks out at the end.|Frisst sich durch Wände. Rülpst am Ende die Blöcke aus.
emergency_parachute|Emergency Parachute|Notfallschirm|Opens by itself when you fall deep. An arrow makes a hole.|Geht bei tiefem Fall von selbst auf. Ein Pfeil macht ein Loch rein.
dimension_door|Dimension Door|Dimensionstür|Two doors: one here, one where you look. Anybody can use them.|Zwei Türen: eine hier, eine dort, wo du hinschaust. Für alle.
midas_touch|Midas Touch|Midas-Handschuh|Turns blocks and people to gold. Gold is heavy and falls.|Macht Blöcke und Leute zu Gold. Gold ist schwer und fällt.
tnt_delivery|TNT Delivery|TNT-Lieferdienst|A drone brings TNT to your target. It can be shot down.|Eine Drohne bringt TNT zum Ziel. Man kann sie abschießen.
second_chance|Second Chance|Zweite Chance|Brings you back once. Costs half your stuff.|Holt dich einmal zurück. Kostet die Hälfte deiner Sachen.
chicken_taxi|Chicken Taxi|Hühnertaxi|A chicken flies you across. Do not ask about the tariff.|Ein Huhn fliegt dich rüber. Frag nicht nach dem Preis.
banana_peel|Banana Peel|Bananenschale|Throw it on the ground and wait.|Auf den Boden werfen und warten.
harpoon|Harpoon|Harpune|Pulls people to you, or you to a wall.|Zieht Leute zu dir oder dich zur Wand.
cloud_bottle|Bottled Cloud|Wolke in Flaschen|A soft cloud to stand on. Not for long.|Eine weiche Wolke zum Draufstehen. Aber nicht lange.
shrink_ray|Shrink Ray|Schrumpfstrahler|Makes people tiny. Tiny people fly far.|Macht Leute winzig. Winzige fliegen weit.
giant_mushroom|Giant Mushroom|Riesenpilz|Eat it and grow. The floor will not like that.|Essen und wachsen. Der Boden wird das nicht mögen.
glue_gun|Glue Gun|Klebepistole|Glues feet to the floor.|Klebt Füße am Boden fest.
snow_globe|Snow Globe|Schneekugel|Winter for everybody inside. Cold and slippery.|Winter für alle, die drin sind. Kalt und glatt.
boxing_glove|Boxing Glove|Boxhandschuh|Punches on a spring. Very far.|Boxt auf einer Feder. Sehr weit.
long_fingers|Long Fingers|Lange Finger|Steals what your target is holding.|Klaut deinem Ziel, was es in der Hand hat.
lucky_block|Lucky Block|Lucky Block|Put it down and hit it. Good or bad, who knows.|Hinstellen und draufhauen. Gut oder schlecht, wer weiß.
piano_remote|Piano on Demand|Klavier auf Abruf|Drops a piano. The shadow warns.|Lässt ein Klavier fallen. Der Schatten warnt.
voodoo_doll|Voodoo Doll|Voodoo-Puppe|Hit the doll and your target flies.|Schlag die Puppe und dein Ziel fliegt.
pillar_saw|Pillar Saw|Säulensäge|Saws through the pillar you look at. Timber!|Sägt die Säule durch, die du ansiehst. Baum fällt!
hot_potato|Hot Potato|Heiße Kartoffel|Give it to somebody. Whoever has it last, explodes.|Gib sie jemandem. Wer sie zuletzt hat, explodiert.
boombox|Boombox|Ghettoblaster|The bass pushes everybody away.|Der Bass schiebt alle weg.
leaf_blower|Leaf Blower|Laubbläser|Blows away people, items and arrows.|Pustet Leute, Items und Pfeile weg.
lasso|Lasso|Lasso|Catch somebody and swing them around.|Fang jemanden und schleudere ihn herum.
pinata|Piñata|Piñata|Hit it seven times. Candy for everybody.|Siebenmal draufhauen. Süßes für alle.
storm_cloud|Storm Cloud|Gewitterwolke|Follows somebody and throws lightning. A roof helps.|Verfolgt jemanden und blitzt. Ein Dach hilft.
trap_gift|Trap Gift|Fallengeschenk|Looks like a present. Is a spring.|Sieht aus wie ein Geschenk. Ist eine Feder.
rubber_band|Rubber Band|Gummiband|Run, jump, fight. Then it snaps you back.|Laufen, springen, kämpfen. Dann schnipst es dich zurück.
magic_beans|Magic Beans|Zauberbohnen|A beanstalk to climb. Stand on it for a lift.|Eine Bohnenranke zum Klettern. Wer draufsteht, fährt mit.
vanishing_ink|Vanishing Ink|Unsichtbare Tinte|Makes blocks invisible. They are still there.|Macht Blöcke unsichtbar. Sie sind noch da.
reverse_card|Reverse Card|Umkehrkarte|For 8 seconds every trick goes back to its owner.|8 Sekunden lang geht jeder Trick an den Absender zurück.
supply_crate|Supply Crate|Versorgungskiste|Hit it open.|Draufhauen, bis sie aufgeht.
energy_cell|Energy Cell|Energiezelle|Take it to the middle.|Bring sie in die Mitte.
sky_crown|Sky Crown|Himmelskrone|Wear it.|Trag sie.
quest_switch|Switch|Schalter|Press it.|Drücken.
quest_target|Target|Zielscheibe|Hit it.|Treffen.
sealed_chest|Sealed Chest|Versiegelte Truhe|Hit it in time with the pulse.|Im Takt draufhauen.
quest_altar|Altar|Altar|Wants something from you.|Will etwas von dir.
quest_lamp|Lamp|Lampe|Remember the order.|Merk dir die Reihenfolge.
''')
s('lockout.skill.','''
dash|Dash|Sprint|Shoot forward and ram whoever is in the way.|Schieß nach vorn und ramm, wer im Weg steht.
anchor|Anchor|Anker|For 5 seconds nothing pushes you away.|5 Sekunden lang schubst dich nichts weg.
ghost|Ghost|Geist|Invisible and fast until you hit somebody.|Unsichtbar und schnell, bis du zuschlägst.
builder|Builder|Baumeister|A platform where you look, or under your feet.|Eine Plattform vor dir oder unter deinen Füßen.
grappler|Grappling Hook|Enterhaken|Pull yourself to a block.|Zieh dich zu einem Block.
copycat|Copycat|Nachmacher|Copies the last ability somebody else used.|Macht nach, was zuletzt jemand anderes benutzt hat.
time_freeze|Time Freeze|Zeitstopp|A bubble in which arrows stop and enemies crawl.|Eine Blase, in der Pfeile stehen und Gegner kriechen.
decoy|Decoy|Doppelgänger|A copy of you walks off and explodes. You are invisible.|Eine Kopie von dir läuft los und knallt. Du bist unsichtbar.
earthbender|Earthbender|Erdbändiger|Rips blocks out of the ground and throws them.|Reißt Blöcke aus dem Boden und wirft sie.
phase_step|Phase Step|Wandläufer|A short jump, straight through walls.|Ein kurzer Sprung, mitten durch Wände.
reroll|Reroll|Neu würfeln|Trade the item in your hand for a new random one.|Tausch das Item in deiner Hand gegen ein neues zufälliges.
burst|Burst|Druckwelle|Throws everybody around you back.|Wirft alle um dich herum zurück.
stomp|Stomp|Stampfer|Jump up, crash down. The ground breaks.|Hochspringen, runterkrachen. Der Boden bricht.
spider|Spider|Spinne|Climb up walls for 8 seconds.|8 Sekunden lang Wände hochklettern.
shadow_step|Shadow Step|Schattenschritt|You stand behind whoever you look at.|Du stehst hinter dem, den du ansiehst.
bulwark|Bulwark|Bollwerk|A wall shoots up in front of you.|Vor dir schießt eine Mauer hoch.
overcharge|Overcharge|Überladung|Two extra items. Until then you glow and are slow.|Zwei Items extra. Solange leuchtest du und bist langsam.
''')
s('lockout.pillars.event.','''
gift_same|A Gift for All|Geschenk für alle|Everybody gets the same Lucky Item.|Alle bekommen dasselbe Lucky Item.
low_gravity|Low Gravity|Wenig Schwerkraft|Jump high, fall slowly.|Hoch springen, langsam fallen.
slime_bridges|Slime Bridges|Schleimbrücken|Bridges to your neighbours. In both directions.|Brücken zu den Nachbarn. In beide Richtungen.
supply_drop|Supply Drop|Versorgungskiste|A crate lands in the middle. Hit it open.|In der Mitte landet eine Kiste. Hau sie auf.
pillars_move|Moving Pillars|Wandernde Säulen|The pillars go for a walk.|Die Säulen gehen spazieren.
trail_blocks|Glass Steps|Gläserne Schritte|Glass grows under your feet. Just walk off.|Unter deinen Füßen wächst Glas. Lauf einfach los.
swap_all|All Change|Platztausch|In a moment everybody stands somewhere else.|Gleich steht jeder woanders.
multishot|Triple Shot|Dreifachschuss|Everything you throw or shoot comes three times.|Alles, was du wirfst oder schießt, kommt dreifach.
shockwave|Shockwave|Schockwelle|A ring runs outwards. Jump over it!|Ein Ring läuft nach außen. Spring drüber!
magnet|Magnet|Magnet|Everybody is pulled to the middle. Sneak to hold on.|Alle werden in die Mitte gezogen. Schleichen hält dich fest.
item_rain|Item Rain|Itemregen|Look up.|Schau nach oben.
tiny|Tiny|Winzig|Everybody shrinks.|Alle schrumpfen.
anvils|Anvil Weather|Ambosswetter|Anvils from above. Leave the red circles.|Ambosse von oben. Raus aus den roten Kreisen.
hot_floor|Hot Floor|Heißer Boden|Do not stand still.|Bleib nicht stehen.
lightning|Thunderstorm|Gewitter|Lightning strikes in the blue circles.|In den blauen Kreisen schlägt der Blitz ein.
double_items|Double Items|Doppelte Items|Two items instead of one.|Zwei Items statt einem.
wind|Gusts|Windböen|Three gusts. Sneak or stand behind something.|Drei Böen. Schleichen oder hinter etwas stellen.
hot_potato|Hot Potato|Heiße Kartoffel|Somebody has it. Hit somebody to get rid of it.|Einer hat sie. Schlag jemanden, um sie loszuwerden.
''')
s('lockout.pillars.quest.','''
hold|Hold the Middle|Halt die Mitte|Stand in the middle for ten seconds. Alone.|Steh zehn Sekunden in der Mitte. Allein.
switches|Switches|Schalter|Press all the switches.|Drück alle Schalter.
deliver|The Altar|Der Altar|The altar wants something: %s.|Der Altar will etwas haben: %s.
targets|Target Practice|Zielscheiben|Hit the targets. Arrows and snowballs count.|Triff die Zielscheiben. Pfeile und Schneebälle zählen.
chest|Sealed Chest|Versiegelte Truhe|Hit it in time with the pulse.|Hau im Takt des Pulses drauf.
cells|Energy Cells|Energiezellen|Carry the cells to the middle.|Trag die Zellen in die Mitte.
lamps|Four Lamps|Vier Lampen|Watch the lamps and hit them in the same order.|Schau den Lampen zu und triff sie in derselben Reihenfolge.
crown|Sky Crown|Himmelskrone|Wear the crown for 20 seconds. A hit knocks it off.|Trag die Krone 20 Sekunden. Ein Treffer haut sie runter.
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
no_target|Nothing in sight.|Kein Ziel im Blick.
limit|You cannot build any higher.|Höher darfst du nicht bauen.
too_high|Too high! Come down.|Zu hoch! Komm runter.
drone_coming|A drone is on its way to you. Shoot it down!|Eine Drohne ist unterwegs zu dir. Schieß sie ab!
stolen|%s has your item now.|%s hat jetzt dein Item.
voodoo|%s has a doll of you.|%s hat eine Puppe von dir.
storm|A storm cloud follows you. Find a roof!|Eine Gewitterwolke verfolgt dich. Such dir ein Dach!
potato|You have the hot potato! Pass it on!|Du hast die heiße Kartoffel! Gib sie weiter!
nothing_to_steal|There is nothing in that hand.|Da ist nichts in der Hand.
cell|Take the cell to the middle.|Bring die Zelle in die Mitte.
wrong_gift|The altar wants something else: %s|Der Altar will etwas anderes: %s
cold|Something is coming closer. Get out of the water!|Etwas kommt näher. Raus aus dem Wasser!
dummy|Dummy %s|Puppe %s
quest_over|Nobody did it.|Das hat keiner geschafft.
quest_done|%s gets the loot!|%s bekommt die Beute!
crowned|%s wears the crown|%s trägt die Krone
saved|%s gets a second chance|%s bekommt eine zweite Chance
rotated|New abilities!|Neue Fähigkeiten!
lava_near|The lava is almost here|Die Lava ist gleich da
snowstorm|Snowstorm! Hide behind something.|Schneesturm! Stell dich hinter etwas.
portals|The portals lead somewhere else now|Die Portale führen jetzt woandershin
vault_open|The vault is open!|Der Tresor ist offen!
vault_closing|The vault is closing!|Der Tresor schließt!
vines|New bridges are growing|Neue Brücken wachsen
log.sudden|The endgame begins|Das Endspiel beginnt
log.event|Event: %s|Event: %s
log.quest|%s wins the quest: %s|%s gewinnt die Quest: %s
log.out|%s is out|%s ist raus
alone_won|All dummies are down!|Alle Puppen liegen unten!
alone_lost|Beaten by a dummy|Gegen Puppen verloren
watching|You are out. Enjoy the show.|Du bist raus. Genieß die Show.
left|%s left|Noch %s
dummies|and %s dummies|und %s Puppen
leads|In front: %s|Vorne: %s
back|Lives left: %s|Leben übrig: %s
pick|Choose your ability|Wähle deine Fähigkeit
pick_time|After %s seconds luck decides|In %s Sekunden entscheidet das Glück
pick_soon|If you do not choose, luck decides|Wenn du nicht wählst, entscheidet das Glück
pick_later|Later|Später
pick_key|%s: choose ability|%s: Fähigkeit wählen
cooldown|%s seconds cooldown|%s Sekunden Abklingzeit
uses|%s uses|%s Anwendungen
something|something|etwas Bestimmtes
tier.0|Common|Gewöhnlich
tier.1|Rare|Selten
tier.2|Legendary|Legendär
bans.hint|Click to switch things on and off.|Anklicken zum An- und Ausschalten.
bans.on|All on|Alle an
bans.off|All off|Alle aus
bans.reset|Allow everything|Alles erlauben
bans.is_on|Can come|Kann kommen
bans.is_off|Switched off|Ausgeschaltet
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
gravity_orb|%2$s let %1$s fall upwards|%2$s ließ %1$s nach oben fallen
swap_pearl|%2$s traded places with %1$s. Bad deal.|%2$s hat mit %1$s getauscht. Schlechter Tausch.
bridge_blaster|%2$s built a bridge into %1$s|%2$s hat eine Brücke in %1$s gebaut
rewind_clock|%2$s was faster than time for %1$s|%2$s war für %1$s schneller als die Zeit
pocket_black_hole|%2$s's black hole swallowed %1$s|Das Schwarze Loch von %2$s hat %1$s verschluckt
fake_floor|%1$s trusted %2$s's floor|%1$s hat dem Boden von %2$s vertraut
rocket_boots|%2$s took off through %1$s|%2$s ist durch %1$s gestartet
magnet_glove|%2$s found %1$s attractive|%2$s fand %1$s anziehend
portable_pillar|%2$s sent %1$s up and then down|%2$s schickte %1$s erst hoch, dann runter
inventory_grenade|%2$s sorted out %1$s|%2$s hat %1$s aussortiert
bounce_pad|%1$s jumped on %2$s's pad|%1$s sprang auf die Platte von %2$s
mirror_shield|%1$s got it back from %2$s|%1$s bekam es von %2$s zurück
block_eater|%2$s's block eater ate %1$s's floor|Der Blockfresser von %2$s fraß %1$s den Boden weg
emergency_parachute|%2$s shot a hole into %1$s's parachute|%2$s schoss ein Loch in den Schirm von %1$s
dimension_door|%1$s took %2$s's door|%1$s nahm die Tür von %2$s
midas_touch|%2$s turned %1$s into gold|%2$s hat %1$s vergoldet
tnt_delivery|%1$s accepted a parcel from %2$s|%1$s nahm ein Paket von %2$s an
second_chance|%2$s used up %1$s's chance|%2$s hat die Chance von %1$s verbraucht
chicken_taxi|%2$s's chicken ran over %1$s|Das Huhn von %2$s hat %1$s überfahren
banana_peel|%1$s slipped on %2$s's banana|%1$s rutschte auf der Banane von %2$s aus
harpoon|%2$s had %1$s on the hook|%2$s hatte %1$s am Haken
cloud_bottle|%1$s fell through %2$s's cloud|%1$s fiel durch die Wolke von %2$s
shrink_ray|%2$s made %1$s very small|%2$s hat %1$s ganz klein gemacht
giant_mushroom|%1$s was trampled by the giant %2$s|%1$s wurde vom Riesen %2$s zertrampelt
glue_gun|%2$s glued %1$s down|%2$s hat %1$s festgeklebt
snow_globe|%2$s gave %1$s the cold shoulder|%2$s zeigte %1$s die kalte Schulter
boxing_glove|Knockout! %2$s against %1$s|K. o.! %2$s gegen %1$s
long_fingers|%2$s robbed %1$s|%2$s hat %1$s ausgeraubt
lucky_block|%2$s's lucky block was bad luck for %1$s|Der Lucky Block von %2$s war Pech für %1$s
piano_remote|%1$s was played by %2$s's piano|%1$s wurde vom Klavier von %2$s getroffen
voodoo_doll|%2$s played with a doll of %1$s|%2$s spielte mit der Puppe von %1$s
pillar_saw|%2$s cut %1$s down|%2$s hat %1$s abgesägt
hot_potato|%2$s passed %1$s the potato|%2$s gab %1$s die Kartoffel
boombox|%1$s could not stand %2$s's music|%1$s ertrug die Musik von %2$s nicht
leaf_blower|%2$s blew %1$s away|%2$s hat %1$s weggepustet
lasso|%2$s swung %1$s around|%2$s hat %1$s herumgeschleudert
pinata|%2$s's piñata hit back at %1$s|Die Piñata von %2$s schlug bei %1$s zurück
storm_cloud|%1$s stood under %2$s's cloud|%1$s stand unter der Wolke von %2$s
trap_gift|%1$s opened %2$s's present|%1$s hat das Geschenk von %2$s geöffnet
rubber_band|%2$s snapped back into %1$s|%2$s schnipste in %1$s zurück
magic_beans|%1$s was lifted by %2$s's beans|%1$s wurde von den Bohnen von %2$s hochgehoben
vanishing_ink|%1$s did not see %2$s's trick|%1$s hat den Trick von %2$s nicht gesehen
reverse_card|%1$s got their own trick back from %2$s|%1$s bekam den eigenen Trick von %2$s zurück
dash|%2$s ran %1$s over|%2$s hat %1$s umgerannt
anchor|%2$s stood firm against %1$s|%2$s blieb gegen %1$s stehen
ghost|%1$s was pushed by a ghost called %2$s|%1$s wurde von einem Geist namens %2$s geschubst
builder|%2$s built over %1$s|%2$s hat %1$s zugebaut
grappler|%2$s swung into %1$s|%2$s schwang in %1$s hinein
copycat|%2$s copied %1$s to death|%2$s hat %1$s nachgemacht
time_freeze|Time ran out for %1$s, thanks to %2$s|Für %1$s blieb die Zeit stehen, dank %2$s
decoy|%1$s fell for the wrong %2$s|%1$s fiel auf den falschen %2$s herein
earthbender|%2$s threw the ground at %1$s|%2$s bewarf %1$s mit dem Boden
phase_step|%2$s went through %1$s|%2$s ging durch %1$s hindurch
reroll|%2$s had better luck than %1$s|%2$s hatte mehr Glück als %1$s
burst|%2$s blew %1$s off the pillar|%2$s fegte %1$s von der Säule
stomp|%2$s stamped %1$s flat|%2$s hat %1$s plattgemacht
spider|%2$s caught %1$s like a fly|%2$s fing %1$s wie eine Fliege
shadow_step|%2$s stood behind %1$s|%2$s stand plötzlich hinter %1$s
bulwark|%1$s ran into %2$s's wall|%1$s lernte die Mauer von %2$s kennen
overcharge|%2$s overcharged %1$s|%2$s hat %1$s überladen
''')
m('lockout.','''
stat.knockouts|Knockouts|Kills
stat.items|Items received|Erhaltene Items
stat.toys_used|Lucky Items used|Benutzte Lucky Items
stat.quests|Quests won|Gewonnene Quests
codex.pillar_items|Lucky Items|Lucky Items
codex.pillar_skills|Abilities|Fähigkeiten
codex.pillar_events|Events and quests|Events und Quests
''')
s('lockout.award.','''
pusher|Bouncer|Türsteher|Sent %s down|Hat %s runtergeschickt
toymaker|Toy Collector|Spielkind|Used %s Lucky Items|Hat %s Lucky Items benutzt
quester|Treasure Hunter|Schatzjäger|Won %s quests|Hat %s Quests gewonnen
''')
