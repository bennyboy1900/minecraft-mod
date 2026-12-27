package dev.lockout.events;

import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * What can be dubbed: sounds that everybody hears again and again on the way to the dragon, and short enough for one
 * breath. Whatever hardly ever happens is left out on purpose, nobody would ever hear it. Names are in tools/lang/ui_dubs.py.
 */
public final class DubSounds {
	/** @param sample the sound that is played as the original */
	public record Sound(String id, String icon, String sample, Pattern stands) {
	}

	/** Name, item that stands for it, the original, and all sounds of the game that it takes the place of. */
	private static final String TABLE = """
			door_open        oak_door             block.wooden_door.open              block\\.\\w*door\\.open
			door_close       oak_door             block.wooden_door.close             block\\.\\w*door\\.close
			gate_open        oak_fence_gate       block.fence_gate.open               block\\.\\w*fence_gate\\.(open|close)
			chest_open       chest                block.chest.open                    block\\.\\w*chest\\w*\\.open
			chest_close      chest                block.chest.close                   block\\.\\w*chest\\w*\\.close
			barrel           barrel               block.barrel.open                   block\\.barrel\\.(open|close)
			button           stone_button         block.stone_button.click_on         block\\.\\w*button\\.click_on
			lever            lever                block.lever.click                   block\\.lever\\.click
			plate            stone_pressure_plate block.stone_pressure_plate.click_on block\\.\\w*pressure_plate\\.click_on
			piston           piston               block.piston.extend                 block\\.piston\\.(extend|contract)
			furnace          furnace              block.furnace.fire_crackle          block\\.(furnace|smoker|blastfurnace)\\.\\w+
			fire             flint_and_steel      block.fire.ambient                  block\\.fire\\.ambient
			extinguish       cobblestone          block.lava.extinguish               block\\.(lava|fire)\\.extinguish
			lava             lava_bucket          block.lava.pop                      block\\.lava\\.pop
			water            water_bucket         block.water.ambient                 block\\.water\\.ambient
			glass            glass                block.glass.break                   block\\.glass\\.break
			anvil            anvil                block.anvil.use                     block\\.anvil\\.use
			enchanting       enchanting_table     block.enchantment_table.use         block\\.enchantment_table\\.use
			crop_break       wheat                block.crop.break                    block\\.crop\\.break
			crop_plant       wheat_seeds          item.crop.plant                     item\\.crop\\.plant
			wood_break       oak_log              block.wood.break                    block\\.wood\\.break
			wood_hit         iron_axe             block.wood.hit                      block\\.wood\\.hit
			wood_place       oak_planks           block.wood.place                    block\\.wood\\.place
			wood_step        oak_planks           block.wood.step                     block\\.wood\\.step
			stone_break      cobblestone          block.stone.break                   block\\.stone\\.break
			stone_hit        iron_pickaxe         block.stone.hit                     block\\.stone\\.hit
			stone_place      cobblestone          block.stone.place                   block\\.stone\\.place
			stone_step       stone                block.stone.step                    block\\.stone\\.step
			deepslate_break  deepslate            block.deepslate.break               block\\.deepslate\\.break
			deepslate_hit    diamond_pickaxe      block.deepslate.hit                 block\\.deepslate\\.hit
			deepslate_step   deepslate            block.deepslate.step                block\\.deepslate\\.step
			grass_break      short_grass          block.grass.break                   block\\.grass\\.break
			grass_step       grass_block          block.grass.step                    block\\.grass\\.step
			gravel_break     dirt                 block.gravel.break                  block\\.gravel\\.break
			gravel_hit       iron_shovel          block.gravel.hit                    block\\.gravel\\.hit
			gravel_step      gravel               block.gravel.step                   block\\.gravel\\.step
			sand_break       sand                 block.sand.break                    block\\.sand\\.break
			sand_step        sand                 block.sand.step                     block\\.sand\\.step
			snow_step        snow_block           block.snow.step                     block\\.snow\\.step
			wool_place       white_wool           block.wool.place                    block\\.wool\\.(place|break)
			ladder           ladder               block.ladder.step                   block\\.ladder\\.step
			netherrack_break netherrack           block.netherrack.break              block\\.netherrack\\.break
			netherrack_step  netherrack           block.netherrack.step               block\\.netherrack\\.step
			soul_sand        soul_sand            block.soul_sand.step                block\\.soul_(sand|soil)\\.step
			click            oak_button           ui.button.click                     ui\\.button\\.click
			pickup           hopper               entity.item.pickup                  entity\\.item\\.pickup
			item_break       wooden_pickaxe       entity.item.break                   entity\\.item\\.break
			xp               experience_bottle    entity.experience_orb.pickup        entity\\.experience_orb\\.pickup
			levelup          experience_bottle    entity.player.levelup               entity\\.player\\.levelup
			eat              cooked_beef          entity.generic.eat                  entity\\.generic\\.eat
			drink            potion               entity.generic.drink                entity\\.generic\\.drink
			burp             golden_carrot        entity.player.burp                  entity\\.player\\.burp
			player_hurt      player_head          entity.player.hurt                  entity\\.player\\.hurt
			player_burn      blaze_powder         entity.player.hurt_on_fire          entity\\.player\\.hurt_on_fire
			player_death     skeleton_skull       entity.player.death                 entity\\.player\\.death
			small_fall       leather_boots        entity.player.small_fall            entity\\.(player|generic|hostile)\\.small_fall
			big_fall         iron_boots           entity.player.big_fall              entity\\.(player|generic|hostile)\\.big_fall
			splash           water_bucket         entity.player.splash                entity\\.(player|generic|hostile)\\.splash(\\.high_speed)?
			swim             cod                  entity.player.swim                  entity\\.(player|generic|hostile)\\.swim
			paddle           oak_boat             entity.boat.paddle_water            entity\\.boat\\.paddle_water
			hit_strong       iron_sword           entity.player.attack.strong         entity\\.player\\.attack\\.(strong|weak)
			hit_crit         diamond_sword        entity.player.attack.crit           entity\\.player\\.attack\\.crit
			hit_sweep        golden_sword         entity.player.attack.sweep          entity\\.player\\.attack\\.sweep
			hit_knockback    stick                entity.player.attack.knockback      entity\\.player\\.attack\\.knockback
			bow              bow                  entity.arrow.shoot                  entity\\.(arrow|skeleton)\\.shoot
			arrow_hit        arrow                entity.arrow.hit                    entity\\.arrow\\.hit
			arrow_ding       target               entity.arrow.hit_player             entity\\.arrow\\.hit_player
			shield           shield               item.shield.block                   item\\.shield\\.block
			armor            iron_chestplate      item.armor.equip_iron               item\\.armor\\.equip_\\w+
			bucket_fill      bucket               item.bucket.fill                    item\\.bucket\\.fill\\w*
			bucket_empty     water_bucket         item.bucket.empty                   item\\.bucket\\.empty\\w*
			flint            flint_and_steel      item.flintandsteel.use              item\\.flintandsteel\\.use
			hoe              iron_hoe             item.hoe.till                       item\\.hoe\\.till
			bone_meal        bone_meal            item.bone_meal.use                  item\\.bone_meal\\.use
			pearl            ender_pearl          entity.ender_pearl.throw            entity\\.(ender_pearl|snowball|egg|experience_bottle|splash_potion)\\.throw
			fuse             tnt                  entity.tnt.primed                   entity\\.tnt\\.primed
			explosion        tnt                  entity.generic.explode              entity\\.generic\\.explode
			teleport         ender_pearl          entity.enderman.teleport            entity\\.(enderman|player)\\.teleport
			zombie           zombie_head          entity.zombie.ambient               entity\\.zombie(_villager)?\\.ambient
			zombie_hurt      rotten_flesh         entity.zombie.hurt                  entity\\.zombie(_villager)?\\.hurt
			zombie_death     rotten_flesh         entity.zombie.death                 entity\\.zombie(_villager)?\\.death
			skeleton         skeleton_skull       entity.skeleton.ambient             entity\\.skeleton\\.ambient
			skeleton_hurt    bone                 entity.skeleton.hurt                entity\\.skeleton\\.hurt
			skeleton_death   bone                 entity.skeleton.death               entity\\.skeleton\\.death
			creeper          creeper_head         entity.creeper.primed               entity\\.creeper\\.primed
			creeper_hurt     gunpowder            entity.creeper.hurt                 entity\\.creeper\\.hurt
			creeper_death    gunpowder            entity.creeper.death                entity\\.creeper\\.death
			spider           spider_eye           entity.spider.ambient               entity\\.spider\\.ambient
			spider_hurt      spider_eye           entity.spider.hurt                  entity\\.spider\\.hurt
			spider_death     string               entity.spider.death                 entity\\.spider\\.death
			enderman         ender_pearl          entity.enderman.ambient             entity\\.enderman\\.ambient
			enderman_scream  ender_eye            entity.enderman.scream              entity\\.enderman\\.scream
			enderman_hurt    ender_pearl          entity.enderman.hurt                entity\\.enderman\\.hurt
			witch            glass_bottle         entity.witch.ambient                entity\\.witch\\.(ambient|celebrate)
			drowned          trident              entity.drowned.ambient              entity\\.drowned\\.ambient(_water)?
			slime            slime_ball           entity.slime.squish                 entity\\.(slime|magma_cube)\\.(squish|jump)(_small)?
			bat              bat_spawn_egg        entity.bat.ambient                  entity\\.bat\\.ambient
			cow              beef                 entity.cow.ambient                  entity\\.(cow|cow_moody|mooshroom)\\.ambient
			cow_hurt         leather              entity.cow.hurt                     entity\\.(cow|cow_moody|mooshroom)\\.(hurt|death)
			pig              porkchop             entity.pig.ambient                  entity\\.pig(_big|_mini)?\\.ambient
			pig_hurt         cooked_porkchop      entity.pig.hurt                     entity\\.pig(_big|_mini)?\\.(hurt|death)
			piglet           carrot               entity.baby_pig.ambient             entity\\.baby_pig\\.ambient
			sheep            white_wool           entity.sheep.ambient                entity\\.sheep\\.ambient
			sheep_hurt       mutton               entity.sheep.hurt                   entity\\.sheep\\.(hurt|death)
			shears           shears               entity.sheep.shear                  entity\\.sheep\\.shear
			chicken          chicken              entity.chicken.ambient              entity\\.chicken(_picky)?\\.ambient
			chicken_hurt     feather              entity.chicken.hurt                 entity\\.chicken(_picky)?\\.(hurt|death)
			chick            wheat_seeds          entity.baby_chicken.ambient         entity\\.baby_chicken\\.ambient
			egg              egg                  entity.chicken.egg                  entity\\.chicken\\.egg
			wolf             bone                 entity.wolf.ambient                 entity\\.wolf(_\\w+)?\\.ambient
			wolf_hurt        bone                 entity.wolf.hurt                    entity\\.wolf(_\\w+)?\\.hurt
			cat              cod                  entity.cat.ambient                  entity\\.cat(_royal)?\\.(stray_)?ambient
			horse            saddle               entity.horse.ambient                entity\\.horse\\.ambient
			gallop           golden_horse_armor   entity.horse.gallop                 entity\\.horse\\.gallop
			squid            ink_sac              entity.squid.ambient                entity\\.squid\\.ambient
			villager         emerald              entity.villager.ambient             entity\\.villager\\.ambient
			villager_yes     emerald              entity.villager.yes                 entity\\.villager\\.yes
			villager_no      emerald_block        entity.villager.no                  entity\\.villager\\.no
			villager_hurt    bread                entity.villager.hurt                entity\\.villager\\.(hurt|death)
			golem            iron_ingot           entity.iron_golem.attack            entity\\.iron_golem\\.attack
			golem_step       iron_block           entity.iron_golem.step              entity\\.iron_golem\\.step
			pillager         crossbow             entity.pillager.ambient             entity\\.(pillager|vindicator)\\.ambient
			piglin           gold_ingot           entity.piglin.ambient               entity\\.piglin\\.ambient
			piglin_angry     golden_sword         entity.piglin.angry                 entity\\.piglin\\.angry
			zombified_piglin gold_nugget          entity.zombified_piglin.ambient     entity\\.zombified_piglin\\.ambient
			zombified_angry  golden_sword         entity.zombified_piglin.angry       entity\\.zombified_piglin\\.angry
			hoglin           cooked_porkchop      entity.hoglin.ambient               entity\\.hoglin\\.ambient
			ghast            ghast_tear           entity.ghast.ambient                entity\\.ghast\\.ambient
			ghast_scream     ghast_tear           entity.ghast.warn                   entity\\.ghast\\.(warn|scream)
			fireball         fire_charge          entity.ghast.shoot                  entity\\.(ghast|blaze)\\.shoot
			blaze            blaze_rod            entity.blaze.ambient                entity\\.blaze\\.ambient
			blaze_hurt       blaze_powder         entity.blaze.hurt                   entity\\.blaze\\.hurt
			strider          warped_fungus        entity.strider.ambient              entity\\.strider\\.ambient
			""";

	public static final Map<String, Sound> ALL;
	private static final Map<String, String> KNOWN = new HashMap<>();

	static {
		Map<String, Sound> all = new LinkedHashMap<>();
		for (String line : TABLE.split("\n")) {
			String[] p = line.split("\\s+");
			all.put(p[0], new Sound(p[0], p[1], p[2], Pattern.compile(p[3])));
		}
		ALL = Collections.unmodifiableMap(all);
	}

	private DubSounds() {
	}

	/** @return which of them a sound of the game belongs to, empty if it is none of them */
	public static synchronized String of(String path) {
		return KNOWN.computeIfAbsent(path, k -> {
			for (Sound s : ALL.values()) if (s.stands.matcher(k).matches()) return s.id;
			return "";
		});
	}
}
