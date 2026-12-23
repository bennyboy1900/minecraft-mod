L={}
def m(p,rows):
    for r in rows.strip().split('\n'):
        k,en,de=[x.strip() for x in r.split('|')]; L[p+k]=(en,de)
m('item.lockout.',"""
storm_staff|Storm Staff|Sturmstab
storm_staff.hint|Right click: lightning strikes where you aim|Rechtsklick: Blitz auf das anvisierte Ziel
bubble_wand|Bubble Wand|Blasenstab
bubble_wand.hint|Right click: bubble a mob. Sneak: bubble yourself|Rechtsklick: Mob in eine Blase. Schleichen: du selbst
bee_blaster|Bee Blaster|Bienenkanone
bee_blaster.hint|Right click: four furious bees|Rechtsklick: vier wütende Bienen
wind_cannon|Wind Cannon|Windkanone
wind_cannon.hint|Right click: blow mobs away and yourself backwards|Rechtsklick: pustet Mobs weg und dich zurück
lucky_dice|Lucky Dice|Glückswürfel
lucky_dice.hint|Right click: roll. One is bad, six is great|Rechtsklick: würfeln. Eins ist übel, Sechs ist super
pocket_house|Pocket House|Taschenhaus
pocket_house.hint|Right click on the ground: the door goes there|Rechtsklick auf den Boden: dort kommt die Tür hin
growing_pickaxe|Growing Pickaxe %s|Wachsende Spitzhacke %s
""")
m('lockout.',"""
error.hold_tool|Hold a tool in your hand.|Nimm ein Werkzeug in die Hand.
error.no_past|There is nothing to rewind yet.|Es gibt noch nichts zum Zurückspulen.
error.no_mob|No suitable mob in sight.|Kein passender Mob im Blick.
error.not_liftable|This block cannot be lifted.|Dieser Block lässt sich nicht anheben.
error.no_room|There is no room for that.|Dafür ist hier kein Platz.
error.nothing_to_hide|There is no trap around you that could be hidden.|Hier ist keine Falle, die sich tarnen lässt.
error.jammed|Your abilities are jammed.|Deine Fähigkeiten sind gestört.
error.no_opponent|There is no opponent to reach right now.|Gerade ist kein Gegner erreichbar.
error.aim_at_ground|Aim at the ground.|Ziel auf den Boden.
error.no_building_site|Something is in the way of the house.|Dem Haus steht etwas im Weg.
error.no_ground|There is no ground for a wall.|Hier ist kein Boden für eine Mauer.
error.nothing_grows|Nothing around you can grow.|Hier kann nichts wachsen.
ability.grown|%s things have grown|%s Dinge sind gewachsen
ability.carpet_ends|The carpet lands in three seconds.|Der Teppich landet in drei Sekunden.
ability.pocketed|%s is in your pocket|%s ist in deiner Tasche
ability.hold_ends|Your grip is slipping.|Dein Griff lässt nach.
swap.pitfall|The shaft opens at the next swap.|Der Schacht öffnet sich beim nächsten Tausch.
swap.ejector_seat|The seat fires at the next swap.|Der Sitz zündet beim nächsten Tausch.
swap.hidden|%s blocks are hidden.|%s Blöcke sind getarnt.
swap.karma|Karma: %s fell into your trap, and so did you.|Karma: Deine Falle traf %s, und ein bisschen auch dich.
dice.1|A one. Run!|Eine Eins. Lauf!
dice.2|A two. Chicken shower.|Eine Zwei. Hühnerregen.
dice.3|A three. Full and healthy.|Eine Drei. Satt und gesund.
dice.4|A four. Ten iron ingots.|Eine Vier. Zehn Eisenbarren.
dice.5|A five. Two minutes of turbo.|Eine Fünf. Zwei Minuten Turbo.
dice.6|A six! Jackpot!|Eine Sechs! Jackpot!
gadget.growing|Growing %s|Wächst %s
gadget.grown|Your pickaxe has grown!|Deine Spitzhacke ist gewachsen!
trick.jammer|%s jams your abilities|%s stört eure Fähigkeiten
trick.jammer.own|The others are jammed|Die anderen sind gestört
trick.jammer.below|No active abilities for %s seconds|%s Sekunden keine aktiven Fähigkeiten
trick.switcheroo|%s pulled the Switcheroo|%s hat den Platztausch gezündet
trick.switcheroo.below|You traded places with %s|Du hast den Platz getauscht mit %s
hud.jammed|jammed %s s|gestört %s s
invsee.choose|Whose inventory?|Wessen Inventar?
invsee.only_look|Just looking, no touching|Nur gucken, nicht anfassen
invsee.hand|In hand: %s|In der Hand: %s
error.invsee_gone|This player is not there anymore.|Dieser Spieler ist nicht mehr da.
hud.inside|Inside: %s|Drin: %s
""")
