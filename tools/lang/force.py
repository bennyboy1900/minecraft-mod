"""Writes the quests of the mode Force to force.json and their own texts to forcelang.json.

Everything that can be named with a vanilla name (items, blocks, mobs, biomes, advancements) needs no text here.
Run obj.py first, because some quests are taken over from the board tasks of LOCKOUT.
"""
import json, os

HERE = os.path.dirname(os.path.abspath(__file__))
DATA = HERE + '/../../src/main/resources/data/lockout/lockout/'
KINDS = ['item', 'block', 'mob', 'craft', 'biome', 'structure', 'height', 'death', 'advancement', 'challenge']
# Minutes somebody with fitting equipment needs at most, by difficulty.
MINUTES = {
    'item': [0, 3, 4.5, 7, 9, 12], 'block': [0, 2.5, 4, 6.5, 9, 12], 'mob': [0, 3, 5, 7, 9, 12], 'craft': [0, 3, 4.5, 7, 9, 12],
    'biome': [0, 4, 5, 6, 7, 8], 'structure': [0, 5, 6, 7, 9, 10], 'height': [0, 2.5, 4, 5, 6.5, 8], 'death': [0, 2.5, 3.5, 5, 7, 9],
    'advancement': [0, 3, 5, 8, 10, 14], 'challenge': [0, 3, 4.5, 6, 8, 10],
}
QUESTS = []
EN = {}
DE = {}


def add(kind, name, icon, tier, trigger, goal=1, minutes=None, requires=(), group=None, text=None, id=None):
    q = dict(id=id or f'force_{kind}_{name}', icon=icon, category=kind, difficulty=tier, minutes=minutes or MINUTES[kind][tier], weight=1)
    if group: q['groups'] = [group]
    if requires: q['requires'] = list(requires)
    q['goal'] = goal
    q['trigger'] = trigger
    if text:
        q['named'] = True
        EN['objective.lockout.' + q['id']], DE['objective.lockout.' + q['id']] = text
    QUESTS.append(q)


def words(text):
    """Yields (name, options): 'cactus@desert,badlands' needs one of these biomes close by, 'quartz!' needs the nether."""
    for word in text.split():
        near = None
        nether = word.endswith('!')
        word = word.rstrip('!')
        if '@' in word:
            word, near = word.split('@')
            near = NEAR.get(near, near).split(',')
        name, _, count = word.partition('*')
        yield name, int(count or 1), near, ['nether'] if nether else []


NEAR = {
    'desert': 'desert', 'dry': 'desert,#is_badlands', 'badlands': '#is_badlands', 'jungle': '#is_jungle', 'bamboo': 'bamboo_jungle,jungle',
    'swamp': 'swamp,mangrove_swamp', 'mangrove': 'mangrove_swamp', 'taiga': 'taiga,snowy_taiga,old_growth_pine_taiga,old_growth_spruce_taiga',
    'cold': 'snowy_plains,ice_spikes,snowy_taiga,grove,snowy_slopes,frozen_peaks,jagged_peaks,frozen_river,frozen_ocean',
    'ice': 'ice_spikes,frozen_peaks,frozen_river,frozen_ocean,snowy_plains', 'savanna': '#is_savanna', 'ocean': '#is_ocean', 'warm': 'warm_ocean,lukewarm_ocean,deep_lukewarm_ocean',
    'lush': 'lush_caves', 'drip': 'dripstone_caves', 'peaks': 'snowy_slopes,jagged_peaks,frozen_peaks', 'cherry': 'cherry_grove', 'sunny': 'sunflower_plains',
    'water': '#is_ocean,#is_river,#is_beach', 'river': '#is_river,#is_ocean', 'forest': '#is_forest', 'flower': 'flower_forest', 'meadow': 'meadow,flower_forest,plains,sunflower_plains',
    'dark': 'dark_forest', 'poplar': 'dappled_forest', 'sulfur': 'sulfur_caves', 'pale': 'pale_garden', 'sculk': 'deep_dark', 'beach': 'beach', 'llama': 'savanna_plateau,windswept_hills,windswept_forest,windswept_gravelly_hills',
}


def trigger(type, near, **more):
    t = dict(type=type, **more)
    if near: t['near'] = near
    return t


# ---- Force Item
for tier, text in {
    1: '''cobblestone*16 coal raw_iron raw_copper sand*8 gravel*4 clay_ball@water granite diorite andesite dandelion wheat_seeds leather feather beef porkchop mutton
        chicken white_wool egg oak_sapling cooked_beef cooked_porkchop cooked_mutton cooked_chicken charcoal smooth_stone glass kelp@ocean ink_sac@water sugar_cane@water
        rotten_flesh cobbled_deepslate stone*8 poppy bread water_bucket leaf_litter*4 stick*32 bowl''',
    2: '''iron_ingot*5 copper_ingot*4 redstone lapis_lazuli raw_gold flint tuff bone string spider_eye gunpowder arrow*8 apple lava_bucket milk_bucket cooked_cod@ocean cooked_salmon@river
        brick terracotta pumpkin sweet_berries@taiga cactus@dry lily_pad@swamp dead_bush@dry sunflower@sunny lilac@forest rose_bush@forest peony@forest lily_of_the_valley@forest
        cornflower@meadow oxeye_daisy@meadow azure_bluet@meadow allium@flower red_mushroom brown_mushroom snowball@cold short_grass vine@jungle honeycomb seagrass@ocean
        coal_block copper_block paper*3 book leather*5 bone_meal*6 moss_block@lush acacia_log@savanna spruce_log@taiga birch_log@forest dark_oak_log@dark cherry_log@cherry poplar_log@poplar lead red_cushion blue_wool brown_egg@taiga''',
    3: '''gold_ingot*3 diamond emerald amethyst_shard obsidian ender_pearl calcite cobweb cocoa_beans@jungle bamboo@bamboo melon_slice@jungle glow_berries@lush azalea@lush pointed_dripstone@drip
        glow_ink_sac blue_orchid@swamp rabbit_hide golden_apple saddle iron_block lapis_block redstone_block bone_block hay_block bookshelf tropical_fish@warm pufferfish@warm
        flowering_azalea@lush mud@swamp mangrove_log@mangrove jungle_log@jungle pale_oak_log@pale sea_pickle@warm honey_bottle honey_block red_sand@badlands crying_obsidian
        fermented_spider_eye golden_carrot tnt armadillo_scute@savanna netherrack! resin_clump@pale firefly_bush@swamp ice@ice carrot potato beetroot poisonous_potato sulfur@sulfur cinnabar@sulfur blue_egg@cold shelf_mushroom@poplar powder_snow_bucket@peaks''',
    4: '''diamond*4 slime_ball slime_block@swamp gold_block spore_blossom@lush big_dripleaf@lush name_tag quartz! soul_sand! glowstone_dust! magma_cream! blackstone! basalt! crimson_stem! warped_stem!
        nether_brick! enchanted_book emerald*5 packed_ice@ice axolotl_bucket@lush rabbit_foot sculk@sculk turtle_egg@beach shroomlight! crimson_fungus! warped_fungus! weeping_vines!
        twisting_vines! music_disc_cat experience_bottle suspicious_stew cake''',
    5: '''diamond_block emerald_block nether_wart! blaze_rod! ghast_tear! gilded_blackstone! ancient_debris! goat_horn@peaks nautilus_shell@ocean blaze_powder! end_crystal! ender_eye!
        netherite_scrap! sculk_sensor@sculk potion! enchanted_golden_apple trident@ocean heart_of_the_sea@ocean''',
}.items():
    for name, count, near, needs in words(text):
        if name in ('music_disc_cat', 'enchanted_golden_apple', 'poisonous_potato', 'potion', 'rabbit_foot', 'end_crystal'): continue
        add('item', name + (f'_{count}' if count > 1 else ''), name, tier, trigger('obtain', near, items=[name]), count, requires=needs, group=name)

# ---- Force Block
ORES = ['coal', 'iron', 'copper', 'gold', 'redstone', 'lapis', 'diamond', 'emerald']
for tier, text in {
    1: 'stone cobblestone sand gravel granite diorite andesite clay@water coal_ore iron_ore copper_ore crafting_table furnace chest glass white_wool oak_leaves barrel composter coarse_dirt water_cauldron',
    2: '''deepslate tuff terracotta stone_bricks smooth_stone note_block white_bed snow_block@cold cactus@dry sandstone@dry pumpkin carved_pumpkin coal_block mossy_cobblestone bricks piston
        gold_ore redstone_ore lapis_ore loom smoker stonecutter blast_furnace smithing_table white_concrete rooted_dirt podzol@taiga chiseled_stone_bricks polished_granite campfire''',
    3: '''obsidian amethyst_block calcite dripstone_block@drip moss_block@lush ice@ice honey_block iron_block lapis_block redstone_block copper_block tnt target hopper dispenser jack_o_lantern bookshelf
        diamond_ore emerald_ore@peaks mud@swamp netherrack! hay_block cake lectern crafter powder_snow@peaks cauldron melon@jungle bone_block red_sand@badlands sulfur@sulfur cinnabar@sulfur scaffolding@bamboo''',
    4: '''gold_block enchanting_table jukebox anvil slime_block@swamp soul_sand! magma_block! glowstone! nether_bricks! crimson_nylium! warped_nylium! basalt! blackstone! shroomlight! packed_ice@ice
        crying_obsidian observer! nether_quartz_ore! sculk@sculk nether_wart_block! soul_soil! red_sandstone@badlands''',
    5: 'diamond_block emerald_block respawn_anchor! ancient_debris! gilded_blackstone! blue_ice@ice ender_chest! redstone_lamp! mycelium@mushroom_fields',
}.items():
    for name, count, near, needs in words(text):
        if name in ('water_cauldron', 'powder_snow', 'chiseled_stone_bricks'): continue
        blocks = [name]
        if name.endswith('_ore') and name[:-4] in ORES: blocks.append('deepslate_' + name)
        add('block', name, name, tier, trigger('stand_on', near, blocks=blocks), requires=needs, group=name)
add('block', 'farmland', 'wooden_hoe', 1, dict(type='stand_on', blocks=['farmland']), text=('Stand on farmland', 'Stehe auf Ackerboden'))
add('block', 'dirt_path', 'wooden_shovel', 1, dict(type='stand_on', blocks=['dirt_path']), text=('Stand on a dirt path', 'Stehe auf einem Trampelpfad'))
add('block', 'bedrock', 'bedrock', 3, dict(type='stand_on', blocks=['bedrock']))
add('block', 'any_bed', 'red_bed', 1, dict(type='stand_on', blocks=[c + '_bed' for c in 'white orange magenta light_blue yellow lime pink gray light_gray cyan purple blue brown green red black'.split()]),
    text=('Stand on any bed', 'Stehe auf einem beliebigen Bett'))

# ---- Force Mob
for tier, text in {
    1: 'cow pig sheep chicken cod@ocean salmon@river squid@river cow*3 sheep*3 chicken*4 pig*3',
    2: 'zombie skeleton spider creeper zombie*3 rabbit bee bat horse donkey salmon*4@river cod*4@ocean spider*2 skeleton*3',
    3: '''enderman drowned glow_squid wolf fox@taiga husk@desert stray@cold dolphin@ocean tropical_fish@warm pufferfish@warm armadillo@savanna frog@swamp creeper*3 zombie*6 spider*4 skeleton*5
        turtle@beach''',
    4: '''slime@swamp goat@peaks polar_bear@ice llama@llama parrot@jungle bogged@swamp witch panda@bamboo enderman*3 piglin! zombified_piglin! hoglin! magma_cube! strider!
        silverfish ocelot@jungle creaking@pale sulfur_cube@sulfur''',
    5: 'blaze! ghast! wither_skeleton! piglin_brute! slime*5@swamp witch*2 enderman*6 blaze*3!',
}.items():
    for name, count, near, needs in words(text):
        if name in ('silverfish', 'creaking', 'donkey', 'bat', 'piglin_brute', 'witch'): continue
        add('mob', name + (f'_{count}' if count > 1 else ''), name + '_spawn_egg', tier, trigger('kill', near, entities=[name]), count, requires=needs, group=name)

# ---- Force Crafting
for tier, text in {
    1: '''torch ladder chest furnace bread white_bed bucket lever glass_pane glass_bottle stone_bricks white_banner white_carpet shears barrel composter campfire flower_pot@water
        cartography_table grindstone smithing_table smoker loom fishing_rod painting item_frame armor_stand lantern stone_axe chiseled_stone_bricks lightning_rod
        polished_andesite trapped_chest flint_and_steel shield oak_shelf copper_torch copper_chestplate stone_spear leaf_litter bundle''',
    2: '''iron_pickaxe iron_sword iron_helmet iron_boots bow arrow hay_block bricks iron_door iron_trapdoor iron_bars redstone_torch repeater rail minecart chest_minecart leather_boots leather_helmet
        leather_chestplate book bone_meal mushroom_stew tripwire_hook heavy_weighted_pressure_plate piston dispenser dropper hopper cauldron crossbow blast_furnace stonecutter note_block bookshelf
        compass target map decorated_pot@water chiseled_bookshelf copper_door writable_book activator_rail detector_rail suspicious_stew mud_bricks jack_o_lantern leather_leggings copper_lantern copper_chest iron_spear brush straw_bed red_cushion''',
    3: '''iron_chestplate golden_helmet golden_sword golden_boots clock lectern cake pumpkin_pie golden_apple golden_carrot firework_rocket candle beehive powered_rail tnt crafter jukebox spyglass
        enchanting_table rabbit_stew hopper_minecart fire_charge! tinted_glass carrot_on_a_stick beetroot_soup fermented_spider_eye leather_horse_armor anvil diamond_shovel recovery_compass''',
    4: '''diamond_pickaxe diamond_sword diamond_boots diamond_helmet tnt_minecart sticky_piston lead observer! comparator! daylight_detector! soul_lantern! glowstone! spectral_arrow! nether_bricks!
        golden_chestplate polished_blackstone_bricks!''',
    5: 'diamond_chestplate diamond_leggings brewing_stand! ender_chest! redstone_lamp! respawn_anchor! magma_cream! ender_eye! copper_bulb! end_crystal!',
}.items():
    for name, count, near, needs in words(text):
        if name in ('recovery_compass', 'fire_charge', 'end_crystal', 'soul_lantern'): continue
        add('craft', name, name, tier, trigger('craft', near, items=[name]), requires=needs, group=name)

# ---- Force Biome: how hard one is depends on the way there, which the game measures before it chooses.
for name, icon, tier in [x.split(':') for x in '''plains:grass_block:1 forest:oak_log:1 river:water_bucket:1 beach:sand:1 ocean:cod:1 birch_forest:birch_log:1 taiga:spruce_log:2 desert:cactus:2
        savanna:acacia_log:2 swamp:lily_pad:2 dark_forest:dark_oak_log:2 jungle:jungle_log:3 sparse_jungle:vine:2 bamboo_jungle:bamboo:3 snowy_plains:snow_block:2 snowy_taiga:snowball:2
        frozen_river:ice:3 flower_forest:allium:2 meadow:cornflower:2 cherry_grove:cherry_leaves:3 mangrove_swamp:mangrove_propagule:3 badlands:red_sand:3 wooded_badlands:terracotta:4
        old_growth_pine_taiga:podzol:3 old_growth_spruce_taiga:mossy_cobblestone:3 old_growth_birch_forest:birch_leaves:2 sunflower_plains:sunflower:2 windswept_hills:stone:2 windswept_forest:spruce_leaves:3
        stony_shore:andesite:2 stony_peaks:calcite:3 jagged_peaks:packed_ice:3 frozen_peaks:blue_ice:3 snowy_slopes:powder_snow_bucket:3 grove:spruce_sapling:3 savanna_plateau:acacia_sapling:3
        deep_ocean:prismarine:2 lukewarm_ocean:tropical_fish:2 warm_ocean:brain_coral:3 cold_ocean:salmon:2 frozen_ocean:ice:3 pale_garden:pale_oak_log:4 ice_spikes:packed_ice:4
        dripstone_caves:pointed_dripstone:3 lush_caves:flowering_azalea:3 deep_dark:sculk:4 mushroom_fields:red_mushroom_block:5 dappled_forest:orange_poplar_leaves:3 sulfur_caves:potent_sulfur:3 ice_caves:packed_ice:4'''.split()]:
    add('biome', name, icon, int(tier), dict(type='biome', biomes=[name], near=[name]), group=name)
for name, icon, tier in [('nether_wastes', 'netherrack', 3), ('crimson_forest', 'crimson_nylium', 4), ('warped_forest', 'warped_nylium', 4), ('soul_sand_valley', 'soul_sand', 4), ('basalt_deltas', 'basalt', 5)]:
    add('biome', name, icon, tier, dict(type='biome', biomes=[name]), requires=['nether'], minutes=9)

# ---- Force Height
for y, tier in [(100, 1), (120, 1), (150, 2), (180, 2), (200, 3), (250, 3), (319, 4)]:
    add('height', f'min_{y}', 'feather' if y < 200 else 'phantom_membrane', tier, dict(type='height', min=y), y, group='up')
for y, tier in [(30, 1), (0, 2), (-20, 2), (-40, 3), (-59, 3)]:
    add('height', f'max_{abs(y)}' if y <= 0 else f'below_{y}', 'deepslate' if y < 0 else 'stone', tier, dict(type='height', max=y), abs(y) if y < 0 else 1, group='down')
for y, tier in [(42, 1), (69, 1), (88, 1), (111, 2), (133, 2), (-7, 2), (-33, 3), (222, 3)]:
    add('height', f'exact_{y}'.replace('-', 'm'), 'target', tier, dict(type='height', exact=y), group='exact')
add('height', 'nether_ceiling', 'blackstone', 5, dict(type='height', min=118, dimension='the_nether'), 118, requires=['nether'], group='up', text=('Climb to Y 118 in the Nether', 'Klettere im Nether auf Y 118'))

# ---- Force Death
def death(name, icon, tier, en, de, near=None, nether=False, **by):
    add('death', name, icon, tier, trigger('death', near and NEAR.get(near, near).split(','), **by), requires=['nether'] if nether else [], group=name, text=(en, de))


death('fall', 'feather', 1, 'Die from a fall', 'Stirb durch einen Sturz', types=['fall'])
death('drown', 'water_bucket', 1, 'Drown', 'Ertrinke', types=['drown'])
death('lava', 'lava_bucket', 2, 'Die in lava', 'Stirb in Lava', types=['lava'])
death('fire', 'flint_and_steel', 2, 'Burn to death', 'Verbrenne', types=['in_fire', 'on_fire', 'campfire'])
death('suffocate', 'gravel', 2, 'Suffocate in a wall', 'Ersticke in einer Wand', types=['in_wall'])
death('cactus', 'cactus', 2, 'Get pricked to death by a cactus', 'Stirb an einem Kaktus', near='dry', types=['cactus'])
death('berries', 'sweet_berries', 3, 'Die in a sweet berry bush', 'Stirb in einem Süßbeerenstrauch', near='taiga', types=['sweet_berry_bush'])
death('freeze', 'powder_snow_bucket', 4, 'Freeze to death', 'Erfriere', near='peaks', types=['freeze'])
death('stalagmite', 'pointed_dripstone', 3, 'Get impaled on a stalagmite', 'Werde von einem Stalagmiten aufgespießt', near='drip', types=['stalagmite'])
death('explosion', 'tnt', 3, 'Get blown up by TNT', 'Werde von TNT gesprengt', direct=['tnt'])
death('campfire', 'campfire', 2, 'Burn to death on a campfire', 'Verbrenne auf einem Lagerfeuer', types=['campfire'])
death('stalactite', 'dripstone_block', 5, 'Get killed by a falling stalactite', 'Werde von einem fallenden Stalaktiten erschlagen', near='drip', types=['falling_stalactite'])
death('anvil', 'anvil', 4, 'Get squashed by a falling anvil', 'Werde von einem fallenden Amboss zerquetscht', types=['falling_anvil'])
death('pearl', 'ender_pearl', 4, 'Die from throwing an ender pearl', 'Stirb durch das Werfen einer Enderperle', types=['ender_pearl'])
death('magma', 'magma_block', 3, 'Find out that the floor was lava', 'Finde heraus, dass der Boden Lava war', types=['hot_floor'], nether=True)
death('bed', 'red_bed', 4, 'Blow yourself up with a bed in the Nether', 'Spreng dich im Nether mit einem Bett in die Luft', types=['bad_respawn_point'], nether=True)
for name, tier, near, nether, en, de in [
        ('zombie', 1, None, False, 'a zombie', 'einem Zombie'), ('skeleton', 1, None, False, 'a skeleton', 'einem Skelett'), ('spider', 2, None, False, 'a spider', 'einer Spinne'),
        ('creeper', 1, None, False, 'a creeper', 'einem Creeper'), ('enderman', 3, None, False, 'an enderman', 'einem Enderman'), ('drowned', 3, 'ocean', False, 'a drowned', 'einem Ertrunkenen'),
        ('wolf', 3, 'taiga', False, 'a wolf', 'einem Wolf'), ('bee', 2, None, False, 'a bee', 'einer Biene'), ('husk', 3, 'desert', False, 'a husk', 'einem Wüstenzombie'),
        ('stray', 3, 'cold', False, 'a stray', 'einem Eiswanderer'), ('polar_bear', 4, 'ice', False, 'a polar bear', 'einem Eisbären'), ('goat', 5, 'peaks', False, 'a goat', 'einer Ziege'),
        ('slime', 4, 'swamp', False, 'a slime', 'einem Schleim'), ('pufferfish', 4, 'warm', False, 'a pufferfish', 'einem Kugelfisch'), ('dolphin', 4, 'ocean', False, 'a dolphin', 'einem Delfin'),
        ('warden', 5, 'sculk', False, 'a warden', 'einem Wärter'), ('bogged', 4, 'swamp', False, 'a bogged', 'einem Sumpfskelett'),
        ('llama', 4, 'llama', False, 'a llama', 'einem Lama'), ('zombified_piglin', 3, None, True, 'a zombified piglin', 'einem zombifizierten Piglin'), ('piglin', 3, None, True, 'a piglin', 'einem Piglin'),
        ('hoglin', 4, None, True, 'a hoglin', 'einem Hoglin'), ('ghast', 4, None, True, 'a ghast', 'einem Ghast'), ('magma_cube', 4, None, True, 'a magma cube', 'einem Magmawürfel'),
        ('blaze', 5, None, True, 'a blaze', 'einer Lohe'), ('wither_skeleton', 5, None, True, 'a wither skeleton', 'einem Witherskelett')]:
    if name in ('pufferfish', 'llama'): continue
    death(name, name + '_spawn_egg', tier, f'Get killed by {en}', f'Werde von {de} getötet', near=near, nether=nether, entities=[name])
add('death', 'iron_golem', 'iron_golem_spawn_egg', 4, dict(type='death', entities=['iron_golem'], near_structures=['#village'], radius=2), requires=['structures'],
    text=('Get killed by an iron golem', 'Werde von einem Eisengolem getötet'))

# ---- Force Advancement: title and description come from the game
for name, icon, tier, needs, near in [
        ('story/mine_stone', 'wooden_pickaxe', 1, '', 0), ('story/upgrade_tools', 'stone_pickaxe', 1, '', 0), ('story/smelt_iron', 'iron_ingot', 1, '', 0), ('husbandry/plant_seed', 'wheat', 1, '', 0),
        ('adventure/kill_a_mob', 'iron_sword', 1, '', 0), ('husbandry/breed_an_animal', 'wheat', 2, '', 0), ('husbandry/fishy_business', 'fishing_rod', 2, '', 'river'),
        ('story/obtain_armor', 'iron_chestplate', 2, '', 0), ('story/lava_bucket', 'lava_bucket', 2, '', 0), ('story/iron_tools', 'iron_pickaxe', 2, '', 0), ('adventure/shoot_arrow', 'bow', 2, '', 0),
        ('husbandry/tactical_fishing', 'pufferfish_bucket', 2, '', 'river'), ('story/deflect_arrow', 'shield', 3, '', 0), ('husbandry/make_a_sign_glow', 'glow_ink_sac', 3, '', 0),
        ('adventure/ol_betsy', 'crossbow', 3, '', 0), ('husbandry/tame_an_animal', 'lead', 3, '', 0), ('husbandry/wax_on', 'honeycomb', 3, '', 0), ('husbandry/safely_harvest_honey', 'honey_bottle', 3, '', 0),
        ('story/form_obsidian', 'obsidian', 3, '', 0), ('story/mine_diamond', 'diamond', 3, '', 0), ('nether/obtain_crying_obsidian', 'crying_obsidian', 4, '', 0), ('story/enchant_item', 'enchanted_book', 4, '', 0),
        ('story/enter_the_nether', 'flint_and_steel', 4, 'nether', 0), ('husbandry/wax_off', 'stone_axe', 4, '', 0), ('adventure/honey_block_slide', 'honey_block', 4, '', 0),
        ('nether/distract_piglin', 'gold_ingot', 4, 'nether', 0), ('adventure/summon_iron_golem', 'carved_pumpkin', 4, '', 0), ('adventure/bullseye', 'target', 4, '', 0),
        ('husbandry/axolotl_in_a_bucket', 'axolotl_bucket', 4, '', 'lush'), ('husbandry/tadpole_in_a_bucket', 'tadpole_bucket', 4, '', 'swamp'), ('adventure/brush_armadillo', 'armadillo_scute', 4, '', 'savanna'),
        ('husbandry/ride_a_boat_with_a_goat', 'oak_boat', 4, '', 'peaks'), ('adventure/walk_on_powder_snow_with_leather_boots', 'leather_boots', 4, '', 'peaks'),
        ('story/shiny_gear', 'diamond_chestplate', 5, '', 0), ('nether/find_fortress', 'nether_bricks', 5, 'nether', 0), ('nether/find_bastion', 'polished_blackstone_bricks', 5, 'nether', 0),
        ('nether/obtain_blaze_rod', 'blaze_rod', 5, 'nether', 0), ('nether/ride_strider', 'warped_fungus_on_a_stick', 5, 'nether', 0), ('nether/return_to_sender', 'fire_charge', 5, 'nether', 0),
        ('adventure/fall_from_world_height', 'water_bucket', 5, '', 0), ('nether/obtain_ancient_debris', 'ancient_debris', 5, 'nether', 0), ('adventure/crafters_crafting_crafters', 'crafter', 5, '', 0)]:
    add('advancement', name.replace('/', '_'), icon, tier, trigger('advancement', near and NEAR.get(near, near).split(','), id=name), requires=[needs] if needs else [], group=name)
add('advancement', 'adventure_trade', 'emerald', 3, dict(type='advancement', id='adventure/trade', near_structures=['#village'], radius=2), requires=['structures'], group='village')

# ---- taken over from the board tasks: id, difficulty, minutes
SHARED = {
    'structure': 'find_village:1 find_shipwreck:2 find_mineshaft:3 find_ruined_portal:2 find_ocean_ruin:2 find_desert_pyramid:3 find_jungle_temple:4 find_igloo:4 find_outpost:3 find_trial_chambers:4 '
                 'find_monument:4 find_mansion:5 find_swamp_hut:4 find_ancient_city:5 find_fortress:5 find_bastion:5',
    'mob': 'shear_sheep:2 dye_sheep:1 milk:2 fish_bucket:2 breed_chicken:1 breed_pig:3 breed_bee:3 tame_wolf:3 tame_horse:2 kill_creeper_bow:3 kill_spider_axe:2 kill_zombie_shovel:2 kill_types_3:3 '
           'kill_crit:2 kill_5_in_30s:3 kill_fist:2 kill_hoe:2 kill_airborne:3 kill_burning:2 kill_in_water:2 kill_skeleton_30m:4 feed_types_4:3 see_types_10:3 creeper_boat:3 snow_golem:4 '
           'kill_fish:2 kill_flower:2 kill_stick:3 kill_spear:3 kill_riding:3 kill_baby_zombie:4 crowd_sheep:2 crowd_chickens:3 crowd_hostile:4 leash_farm_animal:2 '
           'ride_horse:2 egg_chicken:2 leash_animal:4 bee_sting:2 hurt_by_types_5:4 kill_half_heart:4',
    'item': 'wood_types_3:2 dyes_4:2 dyes_8:4 flowers_5:3 raw_meat_5:3 stone_types_6:3 ores_6:3 seeds_4:4 fish_3:4 music_disc:5 eggs_2:3 saplings_4:3 buckets_4:3 wool_5:2 stained_glass_6:3 mushrooms_2:2 sulfur_cube_bucket:4',
    'craft': 'repair_anvil:4 break_tool:1',
    'challenge': 'backwards_200:1 spin_20:1:2 stare_sun_20:1:3 fence_30s:2 cactus_stand:3 drop_30:1:2 noteblock_40:2 trapped_chest:2 wash_armor:4 straw_sleep:3 fireworks_5:3 gross_food_3:3 raw_food_4:2 pig_100:4 '
                 'walk_500:1:3 swim_100:1 jump_300:1 sneak_150:1 climb_60:1 underwater_walk_40:1 standstill_60:1 tower_30:1 drown_damage:1 damage_5_hearts:1 place_200:2 ride_minecart:2 pot_flowers:2 '
                 'sleep:1 bone_meal_10:2 sneak_flower:1 boat_300:2 underwater_30s:1 no_jump_400:2 fall_30_survive:2 hay_landing:3 water_mlg_20:3 boat_clutch:3 fall_200:2 explode_self:2 lava_survive:2 '
                 'effects_3:5 bad_effects_2:4 low_health_10s:2 dash_100_in_15s:4 foods_5:3 damage_types_4:2 damage_types_8:4 place_types_20:3 wear_full_leather:3 wear_full_iron:3 wear_full_gold:4 '
                 'wear_pumpkin:2 armor_materials_4:4 fill_cauldron:3 tune_noteblock:2 hit_target:3 armor_stand_dress:2 ignite_tnt:3 ender_pearl_throw:3 mine_ores_40:3 dig_blocks_500:3 minecart_100:3 '
                 'horse_300:3 level_10:3 fish_5:3 cake_slices:4 slime_landing:4 clean_banner:4 totem_use:5 nether_bed:4 spyglass_use:4 play_disc:5 forests_3:3 biomes_5:3 berry_bush_hurt:2 freeze:4',
}
NEARBY = {'cactus_stand': 'dry', 'sulfur_cube_bucket': 'sulfur', 'berry_bush_hurt': 'taiga', 'freeze': 'peaks', 'tame_wolf': 'taiga', 'swim_100': 'river', 'underwater_walk_40': 'river', 'underwater_30s': 'river', 'drown_damage': 'river', 'boat_300': 'river',
          'fish_bucket': 'river', 'fish_5': 'river', 'fish_3': 'warm', 'slime_landing': 'swamp', 'snow_golem': 'cold'}
RADIUS = {'find_mineshaft': 40, 'find_ocean_ruin': 3, 'find_shipwreck': 2, 'find_ancient_city': 2, 'find_mansion': 1, 'find_fortress': 1, 'find_bastion': 1}
board = {o['id']: o for o in json.load(open(DATA + 'objectives.json'))['objectives']}
for kind, text in SHARED.items():
    for entry in text.split():
        id, tier, *minutes = entry.split(':')
        q = dict(board[id])
        t = dict(q['trigger'])
        if id in NEARBY: t['near'] = NEAR[NEARBY[id]].split(',')
        if kind == 'structure': t['near_structures'], t['radius'] = t['structures'], RADIUS.get(id, 2)
        q.update(category=kind, difficulty=int(tier), minutes=float(minutes[0]) if minutes else MINUTES[kind][int(tier)], weight=1, trigger=t)
        q.pop('tags', None)
        QUESTS.append(q)


def eat(name, tier, en, de, near=None):
    add('challenge', 'eat_' + name, name, tier, trigger('eat', near and NEAR[near].split(','), items=[name]), group='eat', text=('Eat ' + en, 'Iss ' + de))


eat('bread', 1, 'bread', 'ein Brot')
eat('chicken', 1, 'raw chicken', 'rohes Hühnchen')
eat('rotten_flesh', 2, 'rotten flesh', 'verrottetes Fleisch')
eat('spider_eye', 2, 'a spider eye', 'ein Spinnenauge')
eat('apple', 2, 'an apple', 'einen Apfel')
eat('mushroom_stew', 2, 'mushroom stew', 'eine Pilzsuppe')
eat('dried_kelp', 2, 'dried kelp', 'getrockneten Seetang', 'ocean')
eat('sweet_berries', 2, 'sweet berries', 'Süßbeeren', 'taiga')
eat('glow_berries', 3, 'glow berries', 'Leuchtbeeren', 'lush')
eat('pumpkin_pie', 3, 'pumpkin pie', 'einen Kürbiskuchen')
eat('golden_carrot', 3, 'a golden carrot', 'eine goldene Karotte')
eat('golden_apple', 3, 'a golden apple', 'einen goldenen Apfel')
eat('honey_bottle', 3, 'honey', 'Honig')

if __name__ == '__main__':
    ids = [q['id'] for q in QUESTS]
    assert len(ids) == len(set(ids)), sorted(i for i in set(ids) if ids.count(i) > 1)
    with open(DATA + 'force.json', 'w') as f:
        f.write('{\n\t"force": [\n' + ',\n'.join('\t\t' + json.dumps(q, ensure_ascii=False) for q in QUESTS) + '\n\t]\n}\n')
    json.dump([EN, DE], open(HERE + '/forcelang.json', 'w'), ensure_ascii=False, indent='\t', sort_keys=True)
    print(len(QUESTS), 'quests', {k: sum(q['category'] == k for q in QUESTS) for k in KINDS}, 'by difficulty', [sum(q['difficulty'] == d for q in QUESTS) for d in range(1, 6)])
