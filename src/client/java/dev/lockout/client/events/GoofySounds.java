package dev.lockout.client.events;

import dev.lockout.Lockout;
import net.minecraft.client.Minecraft;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.resources.Identifier;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;

/** The Goofy Pack: every sound that people know by heart becomes a silly one, always the same. The silly ones come from tools/goofy_sounds.py. */
public final class GoofySounds {
	private static final String ID = "goofy_pack";
	/** The silly sound, then which sounds of the game it stands in for. The first line that fits counts, and what fits nowhere stays as it is. */
	private static final String TABLE = """
			pipe        block\\.anvil\\.(land|use|destroy|place|break|fall) | block\\.(heavy_core|chain|iron|netherite_block)\\.(place|break|fall) | item\\.mace\\..* | item\\.trident\\.hit_ground | item\\.shield\\.block | entity\\.iron_golem\\.(attack|death) | entity\\.zombie\\.attack_iron_door
			boom        entity\\.(generic|dragon_fireball)\\.explode | entity\\.lightning_bolt\\..* | entity\\.warden\\.sonic_boom | entity\\.wither\\.(spawn|death) | block\\.end_portal\\.spawn | entity\\.player\\.attack\\.crit
			fuse        entity\\.creeper\\.primed
			siren       entity\\.tnt\\.primed | block\\.sculk_shrieker\\.shriek
			fbi         event\\.raid\\.horn | entity\\.zombie\\.break_wooden_door | block\\.trial_spawner\\.detect_player
			taco        block\\.bell\\.use
			womp        entity\\.player\\.death
			oof         entity\\.player\\.hurt.*
			yell        entity\\.(player|generic|hostile)\\.big_fall
			boing       entity\\.(player|generic|hostile)\\.small_fall | block\\.slime_block\\..* | entity\\.(slime|magma_cube|sulfur_cube|rabbit)\\.jump.* | block\\.shelf_mushroom\\.bounce
			bonk        entity\\.player\\.attack\\.(strong|knockback) | entity\\.zombie\\.attack_wooden_door
			slap        entity\\.player\\.attack\\.(weak|nodamage|sweep)
			yeah        item\\.totem\\.use
			airhorn     entity\\.player\\.levelup | entity\\.goat\\.screaming\\..*
			wow         ui\\.toast\\.challenge_complete
			coin        entity\\.experience_orb\\.pickup
			pop         entity\\.item\\.pickup | .*\\.place | entity\\.chicken\\.egg
			squeak      .*\\.step
			private     block\\.(\\w*chest\\w*|barrel|shulker_box)\\.open | block\\.chest\\.locked
			get_out     item\\.bucket\\.empty.* | entity\\.fishing_bobber\\.retrieve
			cup         item\\.bucket\\.fill.* | item\\.bottle\\.fill
			yoink       entity\\.(glow_)?item_frame\\.remove_item | item\\.lead\\..* | item\\.armor\\.equip_.*
			tada        block\\.enchantment_table\\.use | block\\.smithing_table\\.use
			toot        block\\.(\\w*chest\\w*|barrel|shulker_box)\\.close | entity\\.(slime|magma_cube)\\.squish.* | block\\.piston\\..*
			doorbell    block\\..*door\\.(open|close) | block\\..*fence_gate\\.(open|close)
			error       block\\..*(button|pressure_plate)\\.click_.* | block\\.lever\\.click | ui\\.button\\.click
			burp        entity\\.player\\.burp | entity\\.generic\\.drink
			flush       entity\\.(player|generic)\\.splash.*
			up          entity\\.enderman\\.teleport | entity\\.ender_pearl\\.throw | entity\\.firework_rocket\\.launch | item\\.chorus_fruit\\.teleport | item\\.trident\\.riptide.*
			down        entity\\.(arrow|skeleton|egg|snowball)\\.(shoot|throw) | item\\.crossbow\\.shoot | item\\.trident\\.throw | entity\\.fishing_bobber\\.throw
			slap        entity\\.arrow\\.hit.*
			discord     entity\\.enderman\\.ambient
			what        entity\\.enderman\\.(stare|scream) | entity\\.warden\\.(emerge|roar) | entity\\.elder_guardian\\.curse
			scream      entity\\.(ghast\\.(hurt|scream|warn)|\\w*sheep\\w*\\.(hurt|death)|.*pig\\w*\\.(hurt|death))
			snore       entity\\.(zombie|husk|drowned|zombie_villager)\\.ambient.*
			doot        entity\\.(skeleton|stray|bogged|parched|wither_skeleton)\\.(ambient|hurt|death)
			monte       entity\\.(villager|wandering_trader)\\.(yes|celebrate)
			laugh       entity\\.(villager|witch|pillager|vindicator|evoker|wandering_trader)\\.(ambient|celebrate)
			cash        entity\\.(villager|wandering_trader)\\.trade
			nope        entity\\.(villager|wandering_trader)\\.no
			gasp        entity\\.(villager|wandering_trader|witch|pillager|vindicator|evoker)\\.(hurt|death)
			car_horn    entity\\.\\w*cow\\w*\\.(ambient|hurt|death)
			rooster     entity\\.\\w*sheep\\w*\\.ambient
			duck        entity\\.\\w*chicken\\w*\\.(ambient|hurt|death)
			hog         entity\\.\\w*pig(_big|_mini)?\\.ambient
			clown_horn  entity\\.\\w*(horse|donkey|mule|camel)\\.(ambient|hurt|death|angry)
			dog         entity\\.\\w*wolf\\w*\\.(ambient|hurt|death)
			huh         entity\\.\\w*(cat|ocelot)\\w*\\.(ambient|hurt|death)
			uh_oh       entity\\.(spider|creeper|piglin|piglin_brute|zombified_piglin)\\.(ambient|hurt|death|angry)
			lego        block\\.glass\\.break
			bruh        entity\\.item\\.break
			toot        .*\\.break
			yell        entity\\..*\\.death
			bonk        entity\\..*\\.hurt.*
			huh         entity\\..*\\.ambient.*
			""";
	private static final Map<Pattern, Identifier> RULES = new LinkedHashMap<>();
	private static final Map<Identifier, Identifier> KNOWN = new HashMap<>();

	static {
		for (String line : TABLE.split("\n")) {
			String[] parts = line.split("\\s+", 2);
			RULES.put(Pattern.compile(parts[1].replace(" ", "")), Lockout.id("goofy." + parts[0]));
		}
	}

	private GoofySounds() {
	}

	/** @return the silly one while the event runs, otherwise what came in */
	public static WeighedSoundEvents swap(Identifier id, WeighedSoundEvents before) {
		if (before == null || !id.getNamespace().equals(Identifier.DEFAULT_NAMESPACE) || !Minecraft.getInstance().isSameThread() || !EventView.active(ID)) return before;
		Identifier other = KNOWN.computeIfAbsent(id, GoofySounds::find);
		WeighedSoundEvents found = other.equals(id) ? null : Minecraft.getInstance().getSoundManager().getSoundEvent(other);
		return found == null ? before : found;
	}

	/** An anvil is quiet, but the metal pipe is what everybody waits for. */
	public static float volume(Identifier id, float usual) {
		return usual < 1 && id.getPath().startsWith("block.anvil.") && Minecraft.getInstance().isSameThread() && EventView.active(ID) ? 1 : usual;
	}

	private static Identifier find(Identifier id) {
		for (var rule : RULES.entrySet()) if (rule.getKey().matcher(id.getPath()).matches()) return rule.getValue();
		return id;
	}
}
