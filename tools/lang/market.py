"""Base prices, economy events and shop of the Market mode. Writes market.json and the texts for events and shop."""
import json, os

HERE = os.path.dirname(os.path.abspath(__file__))
# One line per commodity: root=price, then everything that shares its supply. "!" means it can only be sold.
# Everything craftable that is missing here gets its price from its recipes when a round starts.
GOODS = {
    'ores': '''
coal=3 charcoal=2 coal_ore=5 deepslate_coal_ore=5
raw_iron=10 iron_ingot=12 iron_ore=14 deepslate_iron_ore=14 chainmail_helmet=50! chainmail_chestplate=70! chainmail_leggings=60! chainmail_boots=40! iron_horse_armor=60! iron_nautilus_armor=60! bell=40! water_bucket=40! lava_bucket=42! powder_snow_bucket=42! chipped_anvil=270! damaged_anvil=130!
raw_copper=3 copper_ingot=4 copper_ore=8 deepslate_copper_ore=8 exposed_copper=36! weathered_copper=38! oxidized_copper=40! copper_horse_armor=30! copper_nautilus_armor=30! *copper_golem_statue=30! *_copper_chest=38! *_copper_door=8! *_copper_trapdoor=12! *_copper_lantern=5! *_copper_bars=2! *_copper_chain=3! *_lightning_rod=12!
raw_gold=18 gold_ingot=22 gold_ore=26 deepslate_gold_ore=26 nether_gold_ore=14 golden_horse_armor=80! golden_nautilus_armor=80!
redstone=3 redstone_ore=14 deepslate_redstone_ore=14
lapis_lazuli=4 lapis_ore=24 deepslate_lapis_ore=24
emerald=25 emerald_ore=34 deepslate_emerald_ore=34
diamond=120 diamond_ore=160 deepslate_diamond_ore=160 diamond_horse_armor=300! diamond_nautilus_armor=300!
amethyst_shard=4 small_amethyst_bud=4! medium_amethyst_bud=5! large_amethyst_bud=6! amethyst_cluster=16!
flint=1.5
sulfur=1.5 potent_sulfur=6 sulfur_spike=3
cinnabar=1.5
''',
    'stone': '''
cobblestone=0.3 stone=0.5 mossy_cobblestone=0.8
cobbled_deepslate=0.4 deepslate=0.6
granite=0.4
diorite=0.4
andesite=0.4
tuff=0.5
calcite=0.7
dripstone_block=0.8 pointed_dripstone=0.5
sand=0.4 red_sand=0.5 glass=0.8 suspicious_sand=8!
gravel=0.4 suspicious_gravel=8! *_concrete=0.9! *_concrete_stairs=0.9! *_concrete_slab=0.5!
dirt=0.2 grass_block=1 coarse_dirt=0.3 podzol=1 rooted_dirt=0.4 mycelium=2
clay_ball=1 mud=0.4
terracotta=1.5
obsidian=8 crying_obsidian=12
snowball=0.2 ice=0.8 packed_ice=2 ice_ball=0.3 ice_crystal=2 icicle=1 brittle_ice=0.6
''',
    'wood': '''
oak_log=2 *_log=2 *_wood=2.2 stripped_*_log=2.1 stripped_*_wood=2.3 mangrove_roots=1
bamboo=0.3 bamboo_block=2.6 stripped_bamboo_block=2.7
oak_sapling=1 *_sapling=1 mangrove_propagule=1
oak_leaves=0.3 *_leaves=0.3
resin_clump=2
creaking_heart=40!
''',
    'nature': '''
wheat=2.5 wheat_seeds=0.4 hay_block=23
sugar_cane=1.5
cactus=1 cactus_flower=2
bone_meal=0.8
dandelion=1 poppy=1 blue_orchid=1.5 allium=1.5 azure_bluet=1 *_tulip=1.2 oxeye_daisy=1 cornflower=1.2 lily_of_the_valley=1.5 sunflower=2 lilac=2 rose_bush=2 peony=2 pink_petals=0.5 wildflowers=0.5 golden_dandelion=20!
wither_rose=60!
torchflower=12 torchflower_seeds=10 pitcher_plant=14 pitcher_pod=12 *_eyeblossom=3
short_grass=0.2 fern=0.2 tall_grass=0.4 large_fern=0.4 bush=0.3 red_shrub=0.3 dead_bush=0.4 firefly_bush=1.5 short_dry_grass=0.2 tall_dry_grass=0.3 leaf_litter=0.1
vine=0.6 lily_pad=1 glow_lichen=0.6
moss_block=0.8 moss_carpet=0.5 pale_moss_block=1 pale_moss_carpet=0.6 pale_hanging_moss=0.8 azalea=2 flowering_azalea=2.5 hanging_roots=0.4 big_dripleaf=2 small_dripleaf=2 spore_blossom=8
brown_mushroom=1.2 red_mushroom=1.2 shelf_mushroom=1.2 brown_mushroom_block=1 red_mushroom_block=1 mushroom_stem=1
honeycomb=6 bee_nest=40!
cobweb=4
white_wool=3 *_wool=3
leather=6 rabbit_hide=2
feather=1.2
egg=1 blue_egg=1 brown_egg=1
armadillo_scute=12
goat_horn=35!
frogspawn=10! sniffer_egg=60! *_froglight=18
sculk=2 sculk_vein=1 sculk_catalyst=40! sculk_sensor=25! sculk_shrieker=60!
''',
    'food': '''
apple=3
carrot=1.5
potato=1.5 poisonous_potato=0.5
beetroot=1.5 beetroot_seeds=0.4
pumpkin=3 carved_pumpkin=3 pumpkin_seeds=0.6
melon_slice=0.8 melon_seeds=0.6
sweet_berries=1
glow_berries=1.5
cocoa_beans=1.5
beef=3 cooked_beef=4
porkchop=3 cooked_porkchop=4
mutton=2.5 cooked_mutton=3.2
chicken=2 cooked_chicken=2.6
rabbit=3 cooked_rabbit=4 rabbit_foot=20
milk_bucket=40 honey_bottle=8 suspicious_stew=5!
enchanted_golden_apple=900!
''',
    'mobs': '''
rotten_flesh=0.8
bone=2 skeleton_skull=60! zombie_head=60!
string=2
spider_eye=3
gunpowder=6 creeper_head=80! firework_star=7!
slime_ball=6
ender_pearl=25
phantom_membrane=20
experience_bottle=14 enchanted_book=8!
potion=12! splash_potion=14! lingering_potion=30! tipped_arrow=4!
name_tag=40
saddle=60
totem_of_undying=350
echo_shard=70 disc_fragment_5=30!
breeze_rod=22 wind_charge=6
trial_key=45! ominous_trial_key=120! ominous_bottle=40! heavy_core=900!
*_smithing_template=130! netherite_upgrade_smithing_template=400!
music_disc_*=90!
*_pottery_sherd=30! *_banner_pattern=25! player_head=40!
''',
    'nether': '''
netherrack=0.1 crimson_nylium=0.5 warped_nylium=0.5
quartz=4 nether_quartz_ore=8
glowstone_dust=3
soul_sand=1 soul_soil=1 chiseled_soulshale=1
basalt=0.4
blackstone=0.5 gilded_blackstone=16
magma_block=2
crimson_stem=2.5 warped_stem=2.5 crimson_hyphae=2.7 warped_hyphae=2.7 crimson_fungus=2 warped_fungus=2 *_roots=0.5 nether_sprouts=0.4 weeping_vines=0.8 twisting_vines=0.8 nether_wart_block=3 warped_wart_block=3 shroomlight=6 stripped_*_stem=2.6 stripped_*_hyphae=2.8
nether_wart=3
blaze_rod=28
ghast_tear=45 dried_ghast=90!
magma_cream=14
netherite_scrap=420 netherite_nautilus_armor=1700! ancient_debris=400
wither_skeleton_skull=260 nether_star=2200!
piglin_head=90!
''',
    'ocean': '''
cod=2.5 cooked_cod=3
salmon=3 cooked_salmon=3.6
tropical_fish=5
pufferfish=6
axolotl_bucket=44! *_bucket=42!
kelp=0.4 dried_kelp=0.5 seagrass=0.4 sea_pickle=2
ink_sac=2.5 glow_ink_sac=8
prismarine_shard=4 prismarine_crystals=6
sponge=45 wet_sponge=44
nautilus_shell=60
heart_of_the_sea=450
turtle_scute=20 turtle_egg=12!
trident=600!
*_coral=3 *_coral_fan=3 *_coral_block=4
''',
    'end': '''
end_stone=0.8
chorus_fruit=6 chorus_plant=2! chorus_flower=14
shulker_shell=180
elytra=2600!
dragon_breath=50
dragon_head=700! dragon_egg=5000!
''',
}
goods = []
for category, text in GOODS.items():
    for line in text.strip().split('\n'):
        root = None
        for word in line.split():
            name, price = word.split('=')
            # Ore blocks are sold only: bought ones would turn into a profit with Fortune.
            only_sell = price.endswith('!') or name.endswith('_ore')
            root = root or name
            goods.append({'id': name, 'price': float(price.rstrip('!')), 'root': root, 'category': category, 'buy': not only_sell})

EVENTS, EN, DE = [], {}, {}


def ev(id, icon, seconds, factors, name, dname, text, dtext, rumour, drumour, weight=1.0, **extra):
    """factors: commodity, category or * to a multiplier"""
    EVENTS.append({'id': id, 'icon': icon, 'seconds': seconds, 'factors': factors, 'weight': weight, **extra})
    for lang, n, t, r in ((EN, name, text, rumour), (DE, dname, dtext, drumour)):
        lang['economy.lockout.' + id] = n
        lang[f'economy.lockout.{id}.desc'] = t
        lang[f'economy.lockout.{id}.rumour'] = r


ev('piglin_gold', 'gold_ingot', 150, {'raw_gold': 2.4}, 'Piglins Want Gold', 'Piglins im Goldrausch', 'A bastion pays any price for gold.', 'Eine Bastion zahlt jeden Preis für Gold.', 'Piglins are polishing their scales.', 'Die Piglins polieren ihre Waagen.')
ev('golem_strike', 'iron_ingot', 150, {'raw_iron': 2.1}, 'Iron Golem Strike', 'Streik der Eisengolems', 'The golems stopped working. Iron gets rare.', 'Die Golems arbeiten nicht mehr. Eisen wird knapp.', 'Golems hand out poppies and pamphlets.', 'Golems verteilen Mohnblumen und Flugblätter.')
ev('creeper_plague', 'creeper_head', 150, {'gunpowder': 0.35, 'stone': 1.9, 'wood': 1.8}, 'Creeper Plague', 'Creeper-Plage', 'Everything has to be rebuilt: stone and wood rise. Gunpowder lies around everywhere.', 'Alles muss neu gebaut werden: Stein und Holz steigen. Schwarzpulver liegt überall herum.', 'A quiet hissing can be heard at the village edge.', 'Am Dorfrand hört man ein leises Zischen.')
ev('raid', 'crossbow', 150, {'emerald': 2, 'raw_iron': 1.5, 'food': 1.6}, 'Pillager Raid', 'Überfall der Plünderer', 'The villages are under siege and pay for iron, food and emeralds.', 'Die Dörfer werden belagert und brauchen Eisen, Essen und Smaragde.', 'Grey banners were seen on the hill.', 'Auf dem Hügel wurden graue Banner gesehen.')
ev('trader_caravan', 'lead', 150, {'nature': 0.45, 'wood': 0.6, 'ocean': 0.6}, 'Trader Caravan', 'Karawane der Händler', 'Wandering traders flood the market with plants, wood and fish. Buy now.', 'Fahrende Händler überschwemmen den Markt mit Pflanzen, Holz und Fisch. Jetzt einkaufen.', 'Llama tracks lead into town.', 'Lamaspuren führen in die Stadt.')
ev('dragon_sighted', 'dragon_head', 150, {'ender_pearl': 2.3, 'obsidian': 2, 'end': 1.8}, 'Dragon Sighted', 'Drache gesichtet', 'Everybody wants to go to the End: ender pearls and obsidian rise.', 'Alle wollen ins Ende: Enderperlen und Obsidian steigen.', 'Endermen behave strangely.', 'Die Endermen benehmen sich seltsam.')
ev('wither_awakes', 'wither_skeleton_skull', 150, {'soul_sand': 6, 'obsidian': 2.2, 'wither_skeleton_skull': 1.8, 'milk_bucket': 2}, 'The Wither Awakes', 'Der Wither erwacht', 'Bunkers are built from obsidian, and soul sand is suddenly worth something.', 'Man baut Bunker aus Obsidian, und Seelensand ist plötzlich etwas wert.', 'The sky darkens a little.', 'Der Himmel wird ein wenig dunkler.')
ev('harvest_festival', 'pumpkin', 150, {'food': 2.1, 'wheat': 2.1, 'sugar_cane': 1.8}, 'Harvest Festival', 'Erntedankfest', 'The farmers celebrate and buy everything one can eat.', 'Die Bauern feiern und kaufen alles, was man essen kann.', 'Hay bales are being carried to the square.', 'Auf dem Dorfplatz werden Heuballen gestapelt.')
ev('blight', 'poisonous_potato', 150, {'potato': 3, 'carrot': 3, 'wheat': 2.8, 'beetroot': 3}, 'Potato Blight', 'Kartoffelfäule', 'The fields rot. Crops cost a fortune.', 'Die Felder verfaulen. Feldfrüchte kosten ein Vermögen.', 'A farmer stares at a potato for a long time.', 'Ein Bauer starrt lange auf eine Kartoffel.')
ev('zombie_siege', 'rotten_flesh', 150, {'rotten_flesh': 0.2, 'coal': 2.2, 'wood': 1.6, 'raw_iron': 1.4}, 'Zombie Siege', 'Zombie-Belagerung', 'Torches, doors and swords are needed. Nobody needs rotten flesh.', 'Gebraucht werden Fackeln, Türen und Schwerter. Verrottetes Fleisch braucht niemand.', 'Somebody is knocking on every door at night.', 'Nachts klopft jemand an alle Türen.')
ev('mineshaft', 'chest_minecart', 150, {'ores': 0.55}, 'Lost Mineshaft Found', 'Verlassene Mine entdeckt', 'Carts full of ore reach the market. Ores are cheap for a while.', 'Loren voller Erz erreichen den Markt. Erze sind für eine Weile billig.', 'Rails were found behind a waterfall.', 'Hinter einem Wasserfall wurden Schienen gefunden.')
ev('diamond_fever', 'diamond', 120, {'diamond': 2.1}, 'Diamond Fever', 'Diamantfieber', 'Armorers outbid each other for every single diamond.', 'Rüstungsschmiede überbieten sich für jeden einzelnen Diamanten.', 'The armorer asks everybody about deepslate.', 'Der Rüstungsschmied fragt alle nach Tiefenschiefer.')
ev('enchanters', 'enchanted_book', 150, {'lapis_lazuli': 2.7, 'experience_bottle': 1.8, 'leather': 2, 'sugar_cane': 2.2, 'amethyst_shard': 1.8}, 'Enchanters Meeting', 'Treffen der Verzauberer', 'Librarians hoard lapis, leather and paper.', 'Die Bibliothekare horten Lapislazuli, Leder und Papier.', 'Strange letters float around the library.', 'Um die Bibliothek schweben fremde Zeichen.')
ev('redstone_fair', 'comparator', 150, {'redstone': 2.6, 'quartz': 2, 'slime_ball': 2}, 'Redstone Fair', 'Redstone-Messe', 'Inventors buy redstone, quartz and slime for machines nobody understands.', 'Tüftler kaufen Redstone, Quarz und Schleim für Maschinen, die niemand versteht.', 'It ticks in the workshop. All the time.', 'In der Werkstatt tickt es. Ununterbrochen.')
ev('portal_quake', 'netherrack', 150, {'nether': 2.2}, 'Portal Quake', 'Portalbeben', 'The portals flicker. Everything from the Nether becomes rare.', 'Die Portale flackern. Alles aus dem Nether wird knapp.', 'Portal frames hum at night.', 'Portalrahmen summen in der Nacht.')
ev('great_catch', 'fishing_rod', 150, {'ocean': 0.45}, 'The Great Catch', 'Der große Fang', 'The nets are bursting. Fish and sea goods are cheap.', 'Die Netze platzen. Fisch und Meeresware sind billig.', 'All cats run to the harbour.', 'Alle Katzen laufen zum Hafen.')
ev('guardian_wrath', 'prismarine_shard', 150, {'ocean': 2.3}, 'Wrath of the Guardians', 'Zorn der Wächter', 'No boat gets through any more. Everything from the sea rises.', 'Kein Boot kommt mehr durch. Alles aus dem Meer steigt.', 'The sea glows green tonight.', 'Das Meer leuchtet heute Nacht grün.')
ev('long_winter', 'powder_snow_bucket', 150, {'white_wool': 2.3, 'coal': 2.2, 'leather': 2.2, 'oak_log': 1.6}, 'Long Winter', 'Langer Winter', 'Strays roam the plains. Wool, coal and leather keep people warm.', 'Eiswanderer ziehen durch die Ebene. Wolle, Kohle und Leder halten warm.', 'The first snow falls on the desert village.', 'Im Wüstendorf fällt der erste Schnee.')
ev('sheep_glut', 'white_wool', 150, {'white_wool': 0.3, 'mutton': 0.4}, 'Too Many Sheep', 'Zu viele Schafe', 'The shepherds do not know where to put all the wool.', 'Die Hirten wissen nicht, wohin mit der Wolle.', 'It baas from every house.', 'Aus jedem Haus blökt es.')
ev('witches_market', 'splash_potion', 150, {'nether_wart': 2.6, 'spider_eye': 2.6, 'glowstone_dust': 2.2, 'gunpowder': 1.9, 'ghast_tear': 1.8, 'blaze_rod': 1.7, 'brown_mushroom': 2.2}, 'Witches Market', 'Hexenmarkt', 'Witches shop for ingredients and never ask for the price.', 'Hexen kaufen Zutaten ein und fragen nie nach dem Preis.', 'Cauldrons bubble in the swamp.', 'Im Sumpf blubbern die Kessel.')
ev('warden', 'echo_shard', 150, {'sculk': 4, 'echo_shard': 2, 'cobbled_deepslate': 3, 'white_wool': 1.6}, 'The Warden Listens', 'Der Wärter lauscht', 'Nobody dares to go deep. Deepslate, sculk and quiet wool are in demand.', 'Niemand traut sich in die Tiefe. Tiefenschiefer, Sculk und leise Wolle sind gefragt.', 'Something breathes under the floor.', 'Unter dem Boden atmet etwas.')
ev('copper_boom', 'copper_ingot', 150, {'raw_copper': 3}, 'Copper Boom', 'Kupferboom', 'Copper golems are in fashion. Everybody wants one.', 'Kupfergolems sind in Mode. Jeder will einen.', 'Somebody waxes a golem in the marketplace.', 'Auf dem Marktplatz wachst jemand einen Golem.')
ev('builders', 'bricks', 150, {'stone': 2.6, 'wood': 1.7}, 'Builders Craze', 'Bauwut', 'The villagers build a castle and need stone, glass and wood.', 'Die Dorfbewohner bauen eine Burg und brauchen Stein, Glas und Holz.', 'Masons draw lines into the sand.', 'Maurer ziehen Linien in den Sand.')
ev('emerald_glut', 'emerald_block', 120, {'*': 1.5}, 'Emerald Glut', 'Smaragdschwemme', 'The bank mints too many emeralds. All prices rise.', 'Die Bank prägt zu viele Smaragde. Alle Preise steigen.', 'The bank works at night.', 'In der Bank wird nachts gearbeitet.', 0.7)
ev('market_crash', 'barrier', 120, {'*': 0.55}, 'Market Crash', 'Börsenkrach', 'Villagers sell in panic. Everything is almost half price.', 'Die Dorfbewohner verkaufen in Panik. Alles kostet fast nur noch die Hälfte.', 'The cartographer hides his savings.', 'Der Kartograf versteckt sein Erspartes.', 0.7)
ev('tax_day', 'paper', 60, {}, 'Tax Day', 'Steuertag', 'The village elder collects ten percent of all coins above 1,000.', 'Der Dorfälteste kassiert zehn Prozent aller Münzen über 1.000.', 'The elder sharpens his quill.', 'Der Dorfälteste spitzt seine Feder.', 0.6, special='tax')
ev('black_market', 'ender_chest', 120, {}, 'Black Market', 'Schwarzmarkt', 'Special items cost 35 percent less in the shop.', 'Special Items kosten im Laden 35 Prozent weniger.', 'A hooded trader asks for discretion.', 'Ein Händler mit Kapuze bittet um Diskretion.', 0.8, special='discount')
ev('free_trade', 'bell', 120, {}, 'Free Trade', 'Freihandel', 'Buying costs no surcharge.', 'Beim Kaufen fällt kein Aufschlag an.', 'The customs officer packs his bags.', 'Der Zöllner packt seine Koffer.', 0.8, special='free_trade')
ev('steady_prices', 'heavy_core', 90, {}, 'The King Guarantees', 'Der König garantiert', 'For 90 seconds prices do not move. Empty your chests now, nothing gets cheaper.', '90 Sekunden lang bewegen sich die Preise nicht. Räum jetzt deine Truhen leer, nichts wird billiger.', 'A royal seal was seen at the notice board.', 'Am Aushang wurde ein königliches Siegel gesehen.', 0.8, special='steady')
ev('lottery', 'gold_nugget', 20, {}, 'Village Lottery', 'Dorflotterie', 'The elder draws a winner. Whoever has less has the better chances.', 'Der Dorfälteste zieht einen Gewinner. Wer weniger hat, hat die besseren Chancen.', 'Somebody shakes a bucket full of paper slips.', 'Jemand schüttelt einen Eimer voller Zettel.', 0.7, special='lottery')
ev('fashion_week', 'pink_dye', 150, {'dandelion': 3, 'cactus': 2.6, 'ink_sac': 2.6, 'lapis_lazuli': 1.9, 'white_wool': 1.9}, 'Fashion Week', 'Modewoche', 'Everybody wants to be colorful: flowers, ink, cactus and wool rise.', 'Alle wollen bunt sein: Blumen, Tinte, Kaktus und Wolle steigen.', 'The shepherd wears a pink hat.', 'Der Schäfer trägt einen rosa Hut.')
ev('sleepless_nights', 'phantom_membrane', 150, {'white_wool': 2.4, 'string': 2.4, 'honeycomb': 1.7, 'phantom_membrane': 0.4}, 'Sleepless Nights', 'Schlaflose Nächte', 'Phantoms keep the whole village awake. Beds, candles and bowstrings are wanted.', 'Phantome halten das ganze Dorf wach. Gebraucht werden Betten, Kerzen und Bogensehnen.', 'The librarian yawns all day.', 'Der Bibliothekar gähnt den ganzen Tag.')
ev('sulfur_springs', 'sulfur', 150, {'sulfur': 6, 'cinnabar': 6, 'gunpowder': 1.6}, 'Sulfur Baths', 'Schwefelbäder', 'Doctors recommend it, noses do not. Sulfur and cinnabar cost a fortune.', 'Ärzte empfehlen es, Nasen nicht. Schwefel und Zinnober kosten ein Vermögen.', 'It smells of eggs near the bathhouse.', 'Beim Badehaus riecht es nach Eiern.')
ev('moving_day', 'chest', 150, {'wood': 1.9, 'leather': 1.7, 'food': 1.4, 'stone': 0.55}, 'Moving Day', 'Umzugstag', 'Half the village moves. Wood for chests is wanted, the old houses are sold as stone.', 'Das halbe Dorf zieht um. Holz für Truhen ist gefragt, die alten Häuser gehen als Stein weg.', 'Boxes stand in front of every door.', 'Vor jeder Tür stehen Kisten.')

SHOP = []


def item(id, icon, price, name, dname, text, dtext, kind='special', **extra):
    SHOP.append({'id': id, 'icon': icon, 'price': price, 'kind': kind, **extra})
    if name:
        for lang, n, t in ((EN, name, text), (DE, dname, dtext)):
            lang['shop.lockout.' + id] = n
            lang[f'shop.lockout.{id}.desc'] = t
            lang['item.lockout.' + id] = n


item('star_pickaxe', 'lockout:star_pickaxe', 1100, 'Star Pickaxe', 'Sternenspitzhacke', 'Mines 3×3 blocks at once. Sneak to mine a single one.', 'Baut 3×3 Blöcke auf einmal ab. Schleichen baut nur einen ab.')
item('star_shovel', 'lockout:star_shovel', 450, 'Star Shovel', 'Sternenschaufel', 'Digs 3×3 blocks of earth, sand or gravel at once.', 'Gräbt 3×3 Blöcke Erde, Sand oder Kies auf einmal.')
item('star_axe', 'lockout:star_axe', 600, 'Star Axe', 'Sternenaxt', 'Fells the whole tree with one block. Also a mighty weapon.', 'Fällt mit einem Block den ganzen Baum. Auch eine mächtige Waffe.')
item('star_hoe', 'lockout:star_hoe', 400, 'Star Hoe', 'Sternenhacke', 'Harvests ripe crops in 5×5 and plants them again.', 'Erntet reife Felder in 5×5 und pflanzt sie gleich wieder an.')
item('sell_wand', 'lockout:sell_wand', 650, 'Trader Wand', 'Händlerstab', 'Right-click a chest to sell everything inside.', 'Rechtsklick auf eine Truhe verkauft alles, was darin liegt.')
item('dowsing_rod', 'lockout:dowsing_rod', 700, 'Dowsing Rod', 'Wünschelrute', 'Right-click shows all ores within 12 blocks. Recharges for 30 seconds.', 'Rechtsklick zeigt alle Erze im Umkreis von 12 Blöcken. Lädt 30 Sekunden nach.')
item('blast_charge', 'lockout:blast_charge', 90, 'Blast Charge', 'Sprengladung', 'Throw it with a right-click: sticks, burns down and blows a 7×7×5 hole. All the drops stay.', 'Mit Rechtsklick werfen: bleibt kleben, zündet und sprengt ein Loch von 7×7×5. Alle Drops bleiben übrig.', count=2)
item('smelt_charm', 'lockout:smelt_charm', 800, 'Smelter Charm', 'Schmelzamulett', 'While you carry it, everything you mine drops smelted.', 'Solange du es trägst, fällt alles Abgebaute schon geschmolzen.')
item('magnet_charm', 'lockout:magnet_charm', 300, 'Magnet', 'Magnet', 'While you carry it, items within 8 blocks fly to you.', 'Solange du ihn trägst, fliegen Gegenstände im Umkreis von 8 Blöcken zu dir.')
item('golden_scale', 'lockout:golden_scale', 1500, 'Golden Scale', 'Goldene Waage', 'While you carry it, every sale brings ten percent more.', 'Solange du sie trägst, bringt jeder Verkauf zehn Prozent mehr.')
item('bounty_coin', 'lockout:bounty_coin', 500, 'Bounty Coin', 'Kopfgeldmünze', 'While you carry it, every hostile mob you kill pays coins.', 'Solange du sie trägst, bringt jeder getötete feindliche Mob Münzen.')
item('ender_bag', 'lockout:ender_bag', 350, 'Ender Bag', 'Endertasche', 'Right-click opens your ender chest anywhere.', 'Rechtsklick öffnet überall deine Endertruhe.')
item('home_scroll', 'lockout:home_scroll', 80, 'Scroll of Return', 'Rückkehrrolle', 'Right-click brings you back to your bed or the start. Gets used up.', 'Rechtsklick bringt dich zu deinem Bett oder zum Start. Wird verbraucht.')
item('tip', 'writable_book', 150, 'Insider Tip', 'Insidertipp', 'Tells only you which event comes next.', 'Verrät nur dir, welches Event als Nächstes kommt.', kind='service')
item('bribe', 'gold_nugget', 700, 'Bribe the Mayor', 'Bürgermeister bestechen', 'The next economy event starts right now.', 'Das nächste Wirtschaftsevent beginnt sofort.', kind='service')
item('toll', 'iron_bars', 600, 'Toll Gate', 'Zollschranke', 'For two minutes your opponents get 20 percent less for their sales, and half of it goes to you.', 'Zwei Minuten lang bekommen deine Gegner 20 Prozent weniger für Verkäufe, und die Hälfte davon geht an dich.', kind='service', rivalry=True)
item('rumour', 'paper', 450, 'Spread a Rumour', 'Gerücht streuen', 'The commodity your strongest opponent sold most loses half its value.', 'Die Ware, die dein stärkster Gegner am meisten verkauft hat, verliert die Hälfte ihres Werts.', kind='service', rivalry=True)
item('insurance', 'shield', 250, 'Life Insurance', 'Lebensversicherung', 'Your next death costs no coins.', 'Dein nächster Tod kostet keine Münzen.', kind='service')
for id, price, count in [('bread', 20, 8), ('cooked_beef', 45, 8), ('torch', 15, 32), ('golden_apple', 220, 1), ('totem_of_undying', 900, 1), ('ender_pearl', 90, 2), ('water_bucket', 60, 1),
                         ('white_bed', 25, 1), ('oak_boat', 20, 1), ('shield', 45, 1), ('saddle', 100, 1), ('spyglass', 40, 1), ('iron_pickaxe', 60, 1), ('diamond_pickaxe', 480, 1),
                         ('iron_chestplate', 130, 1), ('bow', 30, 1), ('arrow', 25, 16), ('flint_and_steel', 25, 1), ('obsidian', 160, 10), ('experience_bottle', 90, 5), ('elytra', 5200, 1),
                         ('firework_rocket', 50, 16), ('netherite_ingot', 2700, 1), ('enchanting_table', 420, 1), ('villager_spawn_egg', 500, 1)]:
    SHOP.append({'id': id, 'icon': id, 'price': price, 'kind': 'goods', 'count': count})
SHOP += [{'id': f'{n}_{e}', 'icon': 'enchanted_book', 'price': p, 'kind': 'book', 'enchantment': n, 'level': e}
         for n, e, p in [('fortune', 3, 900), ('efficiency', 4, 450), ('looting', 3, 700), ('silk_touch', 1, 350), ('unbreaking', 3, 400), ('mending', 1, 900), ('protection', 3, 400), ('sharpness', 4, 380), ('feather_falling', 4, 300), ('respiration', 3, 220)]]

target = HERE + '/../../src/main/resources/data/lockout/lockout/market.json'
json.dump({'goods': goods, 'economy': EVENTS, 'shop': SHOP}, open(target, 'w'), indent='\t', ensure_ascii=False)
json.dump([EN, DE], open(HERE + '/marketlang.json', 'w'), ensure_ascii=False)
print(len(goods), 'prices,', len(EVENTS), 'economy events,', len(SHOP), 'shop entries')
