import json,collections
R=__import__('os').path.dirname(__import__('os').path.abspath(__file__))+'/../../src/main/resources/'
W=[];EN={};DE={}
def it(id,n=1,**k):return dict(id=id,count=n,**k)
def rw(id,icon,kind,rar,anim,col,en,de,een,dde,tags=(),conf=(),items=(),active=False,cd=0,uses=0,pool='universal',w=1,**p):
    o=dict(id=id,icon=icon,kind=kind,rarity=rar,pool=pool,animation=anim,color=col,weight=w)
    if tags:o['tags']=list(tags)
    if conf:o['conflicts']=list(conf)
    if items:o['items']=list(items);o['grants']=[i['id'] for i in items]
    if active:o.update(active=True,cooldown=cd)
    if uses:o['uses']=uses
    if p:o['params']=p
    W.append(o)
    for L,a,b in((EN,en,een),(DE,de,dde)):L['reward.lockout.'+id]=a;L[f'reward.lockout.{id}.desc']=b
ICE,END,ELE,LIFE,NAT,WAT,GOLD,EARTH='#8FE3FF','#B45CFF','#FFE14D','#FF5C5C','#6BD65F','#35D0C8','#FFC83D','#C9A27A'
A='ability'
rw('frost_walker','diamond_boots',A,'rare','freeze',ICE,'Frost Walker','Frostläufer','Water freezes under your feet and melts again. Can be switched off.','Wasser gefriert unter deinen Füßen und schmilzt wieder. Abschaltbar.',['water','explore'],['aquatic'],active=True,cd=1,toggle=1)
rw('ice_trail','blue_ice',A,'rare','freeze',ICE,'Ice Trail','Eisspur','Sprinting lays a short lived ice track that makes you glide.','Beim Sprinten entsteht eine kurzlebige Eisbahn, auf der du gleitest.',['explore','speed'],['slippery_feet'],pool='wild')
rw('double_jump','rabbit_foot',A,'rare','spring',NAT,'Double Jump','Doppelsprung','Press jump again in the air for a second jump.','Drücke in der Luft erneut Springen für einen zweiten Sprung.',['climb','fall'],['wall_climber'])
rw('thunder_dash','lightning_rod',A,'epic','lightning',ELE,'Thunder Dash','Donnersprint','Dash about eight blocks where you look.','Schieße etwa acht Blöcke in Blickrichtung.',['speed','combat'],['ender_shift'],active=True,cd=25,distance=8)
rw('ender_shift','ender_pearl',A,'epic','ender',END,'Ender Shift','Endersprung','Teleport to a safe spot you aim at, up to 16 blocks away.','Teleportiere dich an eine sichere anvisierte Stelle bis 16 Blöcke entfernt.',['explore','climb'],['thunder_dash'],active=True,cd=40,distance=16)
rw('wall_climber','cobweb',A,'rare','spring',NAT,'Wall Climber','Wandkletterer','Hold jump against a wall to climb up to eight blocks.','Halte Springen an einer Wand, um bis zu acht Blöcke zu klettern.',['climb','deep'],['double_jump'],height=8)
rw('air_glider','feather',A,'rare','wind','#E8F6FF','Air Glider','Luftgleiter','Hold sneak while falling to glide until your stamina runs out.','Halte Schleichen im Fall, um zu gleiten, bis die Ausdauer leer ist.',['climb','explore','fall'],stamina=100)
rw('spring_boots','slime_block',A,'common','spring',NAT,'Spring Boots','Sprungstiefel','Every third jump in a row launches you high up.','Jeder dritte Sprung in Folge schießt dich hoch hinauf.',['climb'],['heavy_boots'],pool='wild')
rw('lava_walker','magma_block',A,'epic','fire','#FF8A3D','Lava Walker','Lavaläufer','Lava hardens under you for a moment. You are warned before it melts.','Lava erhärtet kurz unter dir. Vor dem Schmelzen wirst du gewarnt.',['nether','deep'])
rw('aquatic','heart_of_the_sea',A,'rare','water',WAT,'Aquatic','Meereswesen','Breathe under water and swim a little faster.','Atme unter Wasser und schwimme etwas schneller.',['water'],['frost_walker','short_breath','slow_swimmer','aquatic_kit'])
rw('dolphin_boost','cod',A,'common','water',WAT,'Dolphin Boost','Delfinschub','Swim extremely fast for twelve seconds.','Schwimme zwölf Sekunden lang extrem schnell.',['water'],['slow_swimmer'],active=True,cd=60,duration=12)
rw('magnet','iron_ingot',A,'common','orbit','#D9D9E3','Magnet','Magnet','Dropped items nearby fly towards you.','Gegenstände in der Nähe fliegen auf dich zu.',['mining','nature'],radius=6)
rw('timber','iron_axe',A,'rare','timber',NAT,'Timber','Baumfäller','Chop the lowest log of a natural tree with an axe and the whole tree falls.','Fälle den untersten Stamm eines Baumes mit einer Axt und der ganze Baum fällt.',['nature'],['lumberjack_kit'])
rw('vein_miner','diamond_pickaxe',A,'epic','mine',EARTH,'Vein Miner','Aderabbau','Sneak while mining to break up to eight connected ores.','Schleiche beim Abbauen, um bis zu acht verbundene Erze abzubauen.',['mining','deep'],['lucky_miner'],limit=8)
rw('auto_smelt','furnace',A,'rare','fire','#FF8A3D','Auto Smelt','Schmelzhand','Ores you mine drop smelted.','Abgebaute Erze sind sofort geschmolzen.',['mining'])
rw('ore_pulse','echo_shard',A,'epic','pulse','#4DE1D2','Ore Pulse','Erzimpuls','Highlight nearby ores for three seconds.','Markiere nahe Erze für drei Sekunden.',['mining','deep'],active=True,cd=90,radius=12)
rw('hunters_vision','ender_eye',A,'common','pulse',LIFE,"Hunter's Vision",'Jägerblick','See nearby mobs through walls for five seconds.','Sieh nahe Mobs fünf Sekunden lang durch Wände.',['combat','animals'],active=True,cd=45,radius=40)
rw('second_life','totem_of_undying',A,'legendary','totem',GOLD,'Second Life','Zweites Leben','Your first death is prevented. Once per round.','Dein erster Tod wird verhindert. Einmal pro Runde.',['risk','combat','fall'],uses=1)
rw('recall','recovery_compass',A,'common','ender',END,'Recall','Rückruf','Set a return point, then teleport back to it once.','Setze einen Rückkehrpunkt und teleportiere dich einmal dorthin zurück.',['deep','explore'],active=True,cd=5,uses=1)
rw('pocket_crafting','crafting_table',A,'common','orbit',EARTH,'Pocket Crafting','Taschenwerkbank','Open a crafting table anywhere.','Öffne überall eine Werkbank.',['mining'],['crafting_delay'],active=True,cd=1)
rw('portable_storage','ender_chest',A,'common','orbit',END,'Portable Storage','Tragbares Lager','Nine extra slots that only you can open.','Neun zusätzliche Plätze, die nur du öffnen kannst.',['mining','nature'],['inventory_tax'],active=True,cd=1)
rw('lucky_miner','raw_gold',A,'rare','mine',GOLD,'Lucky Miner','Glückspilz','A small chance for one more resource from every ore.','Kleine Chance auf einen zusätzlichen Rohstoff pro Erz.',['mining'],['vein_miner','unlucky'],chance=0.25)
rw('featherweight','white_wool',A,'common','wind','#E8F6FF','Featherweight','Federgewicht','You take 70 percent less fall damage.','Du nimmst 70 Prozent weniger Fallschaden.',['fall','climb'],['fragile_bones'],reduction=0.7)
rw('vampire','redstone',A,'rare','life',LIFE,'Vampire','Vampir','Killing a hostile mob heals half a heart.','Ein getöteter feindlicher Mob heilt ein halbes Herz.',['combat'],['slow_recovery'])
rw('time_warp','clock',A,'epic','time',ELE,'Time Warp','Zeitraffer','Move and mine much faster for ten seconds. Three uses.','Bewege dich und baue zehn Sekunden viel schneller ab. Drei Einsätze.',['speed','mining'],['movement_speed','mining_speed'],active=True,cd=30,uses=3,duration=10)
rw('xp_engine','experience_bottle',A,'common','orbit','#9BEF4C','XP Engine','XP-Motor','You gain 50 percent more experience.','Du erhältst 50 Prozent mehr Erfahrung.',['xp'],['xp_tax'],bonus=0.5)
rw('mob_whisperer','carved_pumpkin',A,'rare','life',NAT,'Mob Whisperer','Mobflüsterer','Neutral mobs ignore you and monsters notice you later.','Neutrale Mobs ignorieren dich, Monster bemerken dich später.',['animals','explore','risk'],pool='wild')
rw('grappling_hook','fishing_rod',A,'epic','orbit','#D9D9E3','Grappling Hook','Enterhaken','Fire a hook that pulls you to the surface you aim at.','Schieße einen Haken, der dich zur anvisierten Fläche zieht.',['climb','explore'],active=True,cd=12,distance=32,pool='wild')
rw('emergency_platform','scaffolding',A,'common','build',GOLD,'Emergency Platform','Notplattform','Create a short lived platform under you while falling. Three uses.','Erschaffe im Fall kurz eine Plattform unter dir. Drei Einsätze.',['fall','climb'],active=True,cd=3,uses=3)
rw('spectral_scout','spyglass',A,'rare','ender',END,'Spectral Scout','Geisterspäher','Scout from above for eight seconds while your body stays behind. Three uses.','Erkunde acht Sekunden von oben, dein Körper bleibt stehen. Drei Einsätze.',['explore'],active=True,cd=60,uses=3,duration=8,radius=48,pool='wild')
# extra, own ideas
rw('shockwave','mace',A,'rare','lightning',ELE,'Shockwave','Druckwelle','Landing after a fall of five blocks or more throws nearby monsters away.','Eine Landung nach mindestens fünf Blöcken schleudert nahe Monster weg.',['combat','fall'],pool='wild')
rw('night_owl','glow_ink_sac',A,'common','pulse','#7FA8FF','Night Owl','Nachteule','You see clearly in caves and at night.','Du siehst in Höhlen und bei Nacht klar.',['deep','mining'],['darkness_pulse'])
K='kit'
rw('miner_kit','iron_pickaxe',K,'common','mine',EARTH,'Miner Kit','Bergbau-Kit','Iron pickaxe, 16 torches, water bucket, 6 bread.','Eisenspitzhacke, 16 Fackeln, Wassereimer, 6 Brot.',['mining','deep'],items=[it('iron_pickaxe'),it('torch',16),it('water_bucket'),it('bread',6)])
rw('explorer_kit','filled_map',K,'common','build',NAT,'Explorer Kit','Entdecker-Kit','Boat, compass, bed, 12 cooked beef, 2 ender pearls.','Boot, Kompass, Bett, 12 Steaks, 2 Enderperlen.',['explore'],items=[it('oak_boat'),it('compass'),it('white_bed'),it('cooked_beef',12),it('ender_pearl',2)])
rw('hunter_kit','iron_sword',K,'common','orbit',LIFE,'Hunter Kit','Jäger-Kit','Iron sword, bow, 16 arrows, shield.','Eisenschwert, Bogen, 16 Pfeile, Schild.',['combat','ranged'],['no_shield'],[it('iron_sword'),it('bow'),it('arrow',16),it('shield')])
rw('lumberjack_kit','oak_log',K,'common','timber',NAT,'Lumberjack Kit','Holzfäller-Kit','Efficiency iron axe, 16 logs, crafting table, 6 bread.','Eisenaxt mit Effizienz, 16 Stämme, Werkbank, 6 Brot.',['nature'],['timber'],[it('iron_axe',enchantments={'efficiency':1}),it('oak_log',16),it('crafting_table'),it('bread',6)])
rw('farmer_kit','wheat',K,'common','build',NAT,'Farmer Kit','Bauern-Kit','Seeds, 24 bone meal, water bucket, iron hoe, 12 wheat.','Samen, 24 Knochenmehl, Wassereimer, Eisenhacke, 12 Weizen.',['animals','nature'],items=[it('wheat_seeds',16),it('carrot',4),it('bone_meal',24),it('water_bucket'),it('iron_hoe'),it('wheat',12)])
rw('aquatic_kit','nautilus_shell',K,'rare','water',WAT,'Aquatic Kit','Wasser-Kit','Boat, water breathing, bucket, rod, Depth Strider boots.','Boot, Wasseratmung, Eimer, Angel, Stiefel mit Wasserläufer.',['water'],['aquatic'],[it('oak_boat'),it('potion',potion='long_water_breathing'),it('bucket'),it('fishing_rod'),it('leather_boots',enchantments={'depth_strider':2})])
rw('nether_kit','netherrack',K,'rare','fire','#FF8A3D','Nether Kit','Nether-Kit','Flint and steel, golden helmet, fire resistance, 6 obsidian.','Feuerzeug, Goldhelm, Feuerresistenz, 6 Obsidian.',['nether'],items=[it('flint_and_steel'),it('golden_helmet'),it('potion',potion='long_fire_resistance'),it('obsidian',6)])
rw('builder_kit','bricks',K,'common','build',EARTH,'Builder Kit','Baumeister-Kit','64 bricks, water bucket, 24 ladders, 32 scaffolding.','64 Ziegelblöcke, Wassereimer, 24 Leitern, 32 Gerüste.',['climb'],items=[it('bricks',64),it('water_bucket'),it('ladder',24),it('scaffolding',32)])
rw('blacksmith_kit','anvil',K,'rare','fire','#FF8A3D','Blacksmith Kit','Schmiede-Kit','8 iron, furnace, 8 coal, 1 gold ingot.','8 Eisen, Ofen, 8 Kohle, 1 Goldbarren.',['mining'],items=[it('iron_ingot',8),it('furnace'),it('coal',8),it('gold_ingot')])
rw('mystery_chest','chest',K,'rare','ender',GOLD,'Mystery Chest','Mysteriöse Truhe','Three random items, revealed one by one after the sale.','Drei zufällige Gegenstände, nach dem Zuschlag einzeln enthüllt.',pool='wild',random=3)
rw('enchanter_kit','lapis_lazuli',K,'epic','ender',END,'Enchanter Kit','Verzauberer-Kit','12 lapis, 8 levels and a random enchanted tool.','12 Lapislazuli, 8 Level und ein zufälliges verzaubertes Werkzeug.',['xp','mining'],items=[it('lapis_lazuli',12)],levels=8,random_tool=1)
rw('speedrunner_kit','golden_boots',K,'epic','lightning',ELE,'Speedrunner Kit','Speedrunner-Kit','Boat, water bucket, iron tools, flint and steel, 4 bread.','Boot, Wassereimer, Eisenwerkzeuge, Feuerzeug, 4 Brot.',['speed','nether','fall'],items=[it('oak_boat'),it('water_bucket'),it('iron_pickaxe'),it('iron_axe'),it('iron_shovel'),it('flint_and_steel'),it('bread',4)])
I='item'
rw('pearls','ender_pearl',I,'rare','ender',END,'Three Ender Pearls','Drei Enderperlen','Three pearls for tight moments.','Drei Perlen für knappe Momente.',['explore','climb'],items=[it('ender_pearl',3)])
rw('totem','totem_of_undying',I,'legendary','totem',GOLD,'Totem of Undying','Totem der Unsterblichkeit','One totem per team.','Ein Totem pro Team.',['risk'],items=[it('totem_of_undying')],per_team=1)
rw('diamond_pickaxe','diamond_pickaxe',I,'epic','mine',ICE,'Diamond Pickaxe','Diamantspitzhacke','Skip iron and start with diamond.','Überspringe Eisen und starte mit Diamant.',['mining','deep'],items=[it('diamond_pickaxe')])
rw('enchanted_bow','bow',I,'rare','orbit',LIFE,'Power Bow','Verzauberter Bogen','Power II bow with 24 arrows.','Bogen mit Stärke II und 24 Pfeilen.',['ranged','combat'],items=[it('bow',enchantments={'power':2}),it('arrow',24)])
rw('golden_apples','golden_apple',I,'common','life',GOLD,'Two Golden Apples','Zwei goldene Äpfel','For the fight you would rather not lose.','Für den Kampf, den du lieber nicht verlierst.',['risk','combat'],items=[it('golden_apple',2)])
rw('swiftness','potion',I,'common','time',ICE,'Swiftness Bundle','Tempo-Bündel','Three long potions of swiftness.','Drei lange Tränke der Schnelligkeit.',['speed','explore'],['movement_speed'],[it('potion',potion='long_swiftness'),it('potion',potion='long_swiftness'),it('potion',potion='long_swiftness')])
rw('trident','trident',I,'epic','water',WAT,'Riptide Trident','Dreizack mit Sog','A Riptide II trident. Fly through rain and rivers.','Ein Dreizack mit Sog II. Fliege durch Regen und Flüsse.',['water','climb'],items=[it('trident',enchantments={'riptide':2})],pool='wild')
rw('elytra','elytra',I,'legendary','wind','#D9C6FF','Broken Elytra','Beschädigte Elytra','Heavily damaged elytra and four rockets.','Stark beschädigte Elytra und vier Raketen.',['climb','explore','speed'],['armor_lock'],[it('elytra',durability=60),it('firework_rocket',4)],pool='wild',per_team=1)
rw('shulker_box','shulker_box',I,'common','orbit',END,'Shulker Box','Shulkerkiste','A chest you can carry around.','Eine Truhe zum Mitnehmen.',['mining','nature'],items=[it('shulker_box')])
rw('fortune_pickaxe','golden_pickaxe',I,'epic','mine',GOLD,'Fortune III Pickaxe','Glück-III-Spitzhacke','Iron, Fortune III, and only 80 uses left.','Eisen, Glück III und nur noch 80 Einsätze.',['mining','deep'],items=[it('iron_pickaxe',enchantments={'fortune':3},durability=80)])
S='strategic'
rw('compass','compass',S,'rare','pulse',GOLD,'The Compass','Der Kompass','Pick an open field. An arrow leads you roughly there for 60 seconds.','Wähle ein offenes Feld. Ein Pfeil führt dich 60 Sekunden ungefähr hin.',['explore'],active=True,cd=60,uses=3,duration=60)
rw('reservation','name_tag',S,'epic','orbit',GOLD,'Reservation','Reservierung','Only your team can claim a chosen field for 45 seconds.','Nur dein Team kann ein gewähltes Feld 45 Sekunden lang erobern.',active=True,cd=1,uses=1,duration=45)
rw('reroll','rail',S,'rare','time',END,'Reroll','Neuwurf','Swap an open field for a new task of the same difficulty.','Tausche ein offenes Feld gegen eine gleich schwere Aufgabe.',active=True,cd=1,uses=1,pool='wild')
rw('insider','writable_book',S,'common','pulse',NAT,'Insider Information','Insiderwissen','Learn which open field is closest to you.','Erfahre, welches offene Feld dir am nächsten ist.',['explore'],active=True,cd=120,uses=3)
rw('scout_map','filled_map',S,'common','build',EARTH,'Scout Map','Späherkarte','A partly explored map of the starting area.','Eine teilweise aufgedeckte Karte des Startgebiets.',['explore'])
rw('joker','music_disc_cat',S,'epic','ender',GOLD,'Joker','Joker','Give an open field an alternative task that only your team can use.','Gib einem offenen Feld eine Alternative, die nur dein Team nutzen kann.',active=True,cd=1,uses=1,pool='wild')
rw('bounty','emerald',S,'common','orbit',NAT,'Bounty','Kopfgeld','Mark a field. Claim it within three minutes to shorten a timed handicap or gain speed.','Markiere ein Feld. Eroberst du es in drei Minuten, verkürzt sich eine zeitliche Einschränkung oder du wirst schneller.',active=True,cd=180,uses=3,duration=180)
json.dump({'rewards':W},open(R+'data/lockout/lockout/rewards.json','w'),indent='\t',ensure_ascii=False)
print(len(W),collections.Counter(x['kind'] for x in W),collections.Counter(x['rarity'] for x in W))

H=[]
def hc(id,icon,unit,steps,cap,en,de,een,dde,conf=(),chaos=False,vision=False,w=1,capround=0):
    o=dict(id=id,icon=icon,unit=unit,steps=steps,cap=cap,weight=w)
    if capround:o['capRound']=capround
    if conf:o['conflicts']=list(conf)
    if chaos:o['chaos']=True
    if vision:o['visionEffect']=True
    H.append(o)
    for L,a,b in((EN,en,een),(DE,de,dde)):L['handicap.lockout.'+id]=a;L[f'handicap.lockout.{id}.desc']=b
r=lambda a,s:[a+s*i for i in range(9)]
hc('max_health','red_dye','hearts',[.5*i for i in range(1,10)],6,'Maximum Hearts','Maximale Herzen','You play the whole round with fewer hearts.','Du spielst die ganze Runde mit weniger Herzen.',w=1.4)
hc('start_delay','clock','seconds',[10,20,30,40,50,60,75,90,120],180,'Start Delay','Startverzögerung','You start later than everyone else.','Du startest später als alle anderen.',capround=.1,w=1.2)
hc('movement_speed','soul_sand','percent',r(2,2),30,'Movement Speed','Bewegungstempo','You walk slower all round.','Du bist die ganze Runde langsamer.')
hc('mining_speed','wooden_pickaxe','percent',r(5,5),50,'Mining Speed','Abbautempo','You mine slower all round.','Du baust die ganze Runde langsamer ab.')
hc('inventory_tax','barrier','slots',r(1,1),12,'Inventory Tax','Inventarsteuer','Some inventory slots are locked.','Einige Inventarplätze sind gesperrt.',['fullinv'])
hc('hunger','rotten_flesh','percent',r(10,10),120,'Hunger','Hunger','You get hungry faster.','Du wirst schneller hungrig.')
hc('fragile_tools','flint','percent',r(10,10),150,'Fragile Tools','Brüchiges Werkzeug','Your tools wear out faster.','Dein Werkzeug nutzt sich schneller ab.')
hc('weakness','wooden_sword','percent',r(5,5),50,'Weakness','Schwäche','Your melee attacks deal less damage.','Deine Nahkampfangriffe richten weniger Schaden an.')
hc('glass_cannon','glass','percent',r(5,5),60,'Glass Bones','Glaskörper','You take more damage from everything.','Du nimmst durch alles mehr Schaden.')
hc('heavy_boots','iron_boots','percent',[2,3,4,5,6,7,8,9,10],10,'Heavy Boots','Schwere Stiefel','You jump lower, but never below one block.','Du springst niedriger, aber nie unter einen Block.')
hc('short_breath','glass_bottle','percent',r(5,5),45,'Short Breath','Kurzer Atem','You run out of air sooner.','Dir geht die Luft früher aus.',['breath'])
hc('slow_swimmer','anvil','percent',r(5,5),45,'Slow Swimmer','Langsamer Schwimmer','You swim slower.','Du schwimmst langsamer.')
hc('xp_tax','experience_bottle','percent',r(10,10),90,'XP Tax','XP-Steuer','You gain less experience.','Du erhältst weniger Erfahrung.',['xp'])
hc('no_sprint','leather_boots','seconds',[30,45,60,90,120,150,180,210,240],360,'No Sprint','Kein Sprint','You cannot sprint at the beginning.','Du kannst am Anfang nicht sprinten.',capround=.25)
hc('armor_lock','iron_chestplate','seconds',[60,90,120,180,240,300,360,420,480],720,'Armor Lock','Rüstungssperre','You cannot wear armor at the beginning.','Du kannst am Anfang keine Rüstung tragen.',capround=.4)
hc('crafting_delay','crafting_table','seconds',[15,30,45,60,75,90,120,150,180],240,'Crafting Delay','Werkbanksperre','Crafting tables stay closed at the beginning.','Werkbänke bleiben am Anfang geschlossen.',capround=.15)
hc('bedrock_pockets','bedrock','seconds',[60,90,120,180,240,300,360,480,600],900,'Bedrock Pockets','Grundgestein-Taschen','Three hotbar slots are locked at the beginning.','Drei Hotbar-Plätze sind am Anfang gesperrt.',capround=.5)
hc('fragile_bones','bone','percent',r(10,10),100,'Fragile Bones','Brüchige Knochen','You take more fall damage.','Du nimmst mehr Fallschaden.')
hc('cold_start','blue_ice','hearts',r(1,1),9,'Cold Start','Kaltstart','You start wounded, but can heal normally.','Du startest verletzt, kannst aber normal heilen.')
hc('starving_start','bowl','food',r(2,2),18,'Starving Start','Hungerstart','You start hungry.','Du startest hungrig.')
hc('no_shield','shield','seconds',[60,90,120,180,240,300,420,540,720],900,'No Shield','Kein Schild','You cannot use shields at the beginning.','Du kannst am Anfang keine Schilde nutzen.',capround=.5,w=.6)
hc('death_penalty','wither_rose','seconds',[5,10,15,20,25,30,40,50,60],90,'Death Penalty','Todesstrafe','Every death makes you wait longer.','Nach jedem Tod wartest du länger.')
hc('weighted_inventory','chest','percent',r(2,2),25,'Weighted Inventory','Schweres Gepäck','You slow down when your inventory is almost full.','Mit fast vollem Inventar wirst du langsamer.')
hc('slow_recovery','ghast_tear','percent',r(10,8),80,'Slow Recovery','Langsame Heilung','You regenerate slower.','Du regenerierst langsamer.')
hc('unlucky','poisonous_potato','percent',r(5,5),45,'Unlucky','Pechvogel','Common blocks sometimes drop nothing.','Gewöhnliche Blöcke geben manchmal nichts.')
c=dict(chaos=True)
hc('slippery_feet','packed_ice','percent',r(10,10),90,'Slippery Feet','Rutschige Füße','The ground regularly turns to ice for you.','Der Boden wird für dich regelmäßig zu Eis.',**c)
hc('bouncy','slime_ball','level',r(1,1),9,'Bouncy','Hüpfer','You hop on your own every now and then.','Du hüpfst ab und zu von allein.',['still'],**c)
hc('hot_feet','magma_block','level',r(1,1),9,'Hot Feet','Heiße Füße','Stand still too long and the ground starts to burn.','Stehst du zu lange still, beginnt der Boden zu brennen.',['still'],**c)
hc('chicken_curse','egg','level',r(1,1),9,'Chicken Curse','Hühnerfluch','Noisy chickens follow you around.','Laute Hühner laufen dir hinterher.',**c)
hc('heavy_landing','heavy_core','level',r(1,1),9,'Heavy Landing','Harte Landung','Bigger jumps slow you down for a moment.','Größere Sprünge machen dich kurz langsam.',**c)
hc('restless','feather','level',r(1,1),9,'Restless','Rastlos','Standing still charges a small penalty.','Stillstehen lädt einen kleinen Malus auf.',['still'],**c)
hc('torch_tax','torch','percent',r(5,5),45,'Torch Tax','Fackelsteuer','Placing blocks sometimes costs one extra.','Blöcke platzieren kostet manchmal einen mehr.',**c)
hc('darkness_pulse','ink_sac','level',r(1,1),9,'Darkness Pulse','Dunkelpuls','Your sight fades for a short moment, with a warning.','Deine Sicht schwindet kurz, mit Vorwarnung.',vision=True,**c)
hc('tiny_leaps','rabbit_hide','level',r(1,1),9,'Moody Legs','Launische Beine','Your jump height keeps changing.','Deine Sprunghöhe ändert sich ständig.',**c)
hc('golden_touch','gold_block','level',r(1,1),9,'Golden Touch','Goldene Spur','You leave a golden trail others can follow.','Du hinterlässt eine goldene Spur, der andere folgen können.',**c)
# 'fullinv' and 'still' are matched through objective tags
P=R+'data/lockout/lockout/objectives.json';o=json.load(open(P))
for x in o['objectives']:
    if x['id']=='full_inventory':x['tags'].append('fullinv')
    if x['id']=='standstill_60':x['tags'].append('still')
json.dump(o,open(P,'w'),indent='\t',ensure_ascii=False)
json.dump({'handicaps':H},open(R+'data/lockout/lockout/handicaps.json','w'),indent='\t',ensure_ascii=False)
json.dump({'pools':{'matching':.4,'universal':.4,'wild':.2},
 'formats':{'mystery':1.0,'double':.7,'choice':1.0,'sealed':.9,'wildcard':.8},
 'rarity_weights':{'low':[1,.6,.2,.04],'normal':[1,.9,.5,.15],'high':[.5,.9,1,.45],'final':[.05,.4,1,1]},
 'handicap_strength':{'low':.7,'normal':1.0,'high':1.3},
 'special_chance':{'off':0,'rare':.18,'often':.45},
 'max_active_abilities':2},open(R+'data/lockout/lockout/balancing.json','w'),indent='\t')
print(len(H));json.dump([EN,DE],open(__import__('os').path.join(__import__('os').path.dirname(__import__('os').path.abspath(__file__)),'rewlang.json'),'w'),ensure_ascii=False)
