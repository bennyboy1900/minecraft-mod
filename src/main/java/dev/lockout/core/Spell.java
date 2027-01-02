package dev.lockout.core;

import java.util.List;

/**
 * Everything one can say to make something happen. Who adds a spell writes its effect in Magic and its name in ui_spells.py.
 * The first word of each language is the one that is given away as a hint.
 */
public enum Spell {
	// What comes out of the hands.
	FIRE("blaze_powder", 0xFF7A2E, 6, "feuer, flamme, flammen, brennen, brenn", "fire, flame, flames, burn"),
	FIREBALL("fire_charge", 0xFF9A3C, 5, "feuerball, feuerkugel", "fireball, fire ball"),
	LAVA("lava_bucket", 0xFF5A1E, 10, "lava, magma, vulkan", "lava, magma, volcano"),
	ICE("blue_ice", 0x8FD8FF, 7, "eis, eiszeit, eiszapfen, frost", "ice, ice age, frost, icicle"),
	SNOW("snowball", 0xE8F6FF, 7, "schneesturm, schnee, schneeball, winter", "blizzard, snow, snowball, winter"),
	WATER("water_bucket", 0x4F9BFF, 5, "wasser, welle, nass", "water, wave, splash"),
	LIGHTNING("lightning_rod", 0xFFF27A, 6, "blitz, blitze, strom", "lightning, shock"),
	THUNDER("trident", 0xC9B8FF, 15, "gewitter, donner, donnerwetter", "thunder, thunderstorm, thunder storm"),
	WIND("wind_charge", 0xD9F2F0, 3, "wind, puste, pusten, luft", "wind, air, blow"),
	TORNADO("breeze_rod", 0xBFD4DC, 14, "tornado, wirbelsturm, orkan, hurrikan", "tornado, hurricane, twister"),
	QUAKE("cracked_stone_bricks", 0xC08A5A, 9, "erdbeben, beben, erde", "earthquake, earth, quake"),
	ROCK("cobblestone", 0xB0A79A, 8, "stein, fels, felsen, brocken", "rock, stone, boulder"),
	METEOR("magma_block", 0xFF6A2A, 16, "meteor, komet, asteroid, meteorit", "meteor, comet, asteroid"),
	LASER("redstone_torch", 0xFF3B3B, 9, "laser, strahl, laserstrahl", "laser, beam, laser beam"),
	ARROWS("spectral_arrow", 0xFFE08A, 6, "pfeile, pfeil", "arrows, arrow"),
	EXPLOSION("gunpowder", 0xFF8A4A, 8, "explosion, explodieren, explodiere, bumm, boom", "explosion, explode, boom, kaboom"),
	BOMB("tnt", 0xFF4A3A, 8, "bombe, bomben, dynamit, sprengstoff", "bomb, bombs, dynamite"),
	ANVIL("anvil", 0x9AA0AC, 7, "amboss", "anvil"),
	DEATH("wither_skeleton_skull", 0x5CFF6A, 18, "tod, tot, stirb, stirbt, todesfluch", "death, die, kill"),
	WEB("cobweb", 0xF0F0F0, 7, "spinnennetz, netz, spinne", "web, spider web, cobweb, spider"),
	HOLE("bucket", 0x8A6A4A, 9, "loch, grube, falltür", "hole, pit, trap"),
	// How one gets around.
	FLY("feather", 0xCFF3FF, 7, "fliegen, flieg, fliege, flug, abheben, abflug, katapult", "fly, flying, flight, launch, catapult"),
	TELEPORT("ender_pearl", 0xC77DFF, 4, "teleport, teleportieren, beamen, beam", "teleport, blink, warp"),
	ROCKET("firework_rocket", 0xFF6B9A, 9, "rakete, raketen", "rocket, rockets"),
	JUMP("rabbit_foot", 0x9BE870, 3, "springen, sprung, spring, hüpfen, hüpf", "jump, leap, hop"),
	SPEED("sugar", 0x7AF0FF, 14, "turbo, tempo, schnell, schneller, rennen", "turbo, speed, fast, faster"),
	SWAP("ender_eye", 0x7DE0B0, 5, "tauschen, tausch, tausche, wechsel", "swap, switch, swap places"),
	BACK("clock", 0xFFD56A, 12, "zeitreise, rückwärts, zurück", "rewind, time travel, go back"),
	// What happens to the own body.
	GIANT("red_mushroom", 0xFF9A7A, 20, "riese, riesig, groß, gigantisch", "giant, huge, big"),
	TINY("brown_mushroom", 0xD9B08A, 18, "zwerg, winzig, klein, schrumpfen", "tiny, small, shrink"),
	INVISIBLE("glass", 0xDCE8F0, 20, "unsichtbar, geist, verstecken", "invisible, ghost, hide"),
	STRONG("golden_apple", 0xFFB02E, 20, "stark, stärke, kraft, muskeln, faust", "strong, strength, muscles, punch"),
	HEAL("glistering_melon_slice", 0xFF7AA8, 16, "heilen, heilung, heile, medizin, gesund", "heal, healing, medicine"),
	SHIELD("shield", 0x6FC3FF, 14, "schild, schutz, beschützen", "shield, protect, protection"),
	// What the creatures around have to put up with.
	STOP("packed_ice", 0xA8E8FF, 14, "stopp, stop, halt, einfrieren", "freeze, stop, halt"),
	FLOAT("shulker_shell", 0xD8A8FF, 9, "schweben, schwebe, schwerkraft, schwerelos", "levitate, float, gravity"),
	CHICKEN("egg", 0xFFF1C9, 8, "huhn, hühnchen, hühner, verwandeln, verwandlung", "chicken, transform, polymorph"),
	DANCE("jukebox", 0xFF7AF0, 15, "party, tanzen, tanz, disco, musik", "party, dance, disco, music"),
	MAGNET("iron_ingot", 0xFF6A6A, 8, "magnet, magnetisch, anziehen", "magnet, pull"),
	AWAY("piston", 0xC8D8A0, 6, "hau ab, verschwinde, weg da, abstand", "go away, get away, push, back off"),
	HELP("iron_block", 0xE8E8F0, 25, "hilfe, helft, retten, golem", "help, rescue, golem"),
	HORSE("saddle", 0xC98A4A, 15, "pferd, reiten, pony", "horse, ride, pony"),
	HELLO("goat_horn", 0xFFE0A8, 6, "hallo, servus, moin, guten tag", "hello, good morning"),
	// What it does to the world.
	WALL("stone_bricks", 0xA8A8A8, 7, "mauer, wand, wände", "wall, walls"),
	TOWER("scaffolding", 0xE0C080, 5, "turm, säule, aufzug", "tower, pillar, elevator"),
	BRIDGE("cherry_planks", 0xF0B0B8, 8, "brücke, steg", "bridge"),
	TREE("oak_sapling", 0x6FCB5A, 8, "baum, bäume, wald", "tree, trees, forest"),
	TUNNEL("diamond_pickaxe", 0x7AE8E0, 10, "tunnel, graben, bohrer, bagger", "tunnel, dig, drill"),
	LIGHT("glowstone", 0xFFF0A0, 15, "licht, lampe, hell, leuchten", "light, lamp, bright"),
	DAY("sunflower", 0xFFE04A, 20, "sonne, sonnenaufgang, guten morgen", "sun, sunrise, daylight"),
	NIGHT("coal_block", 0x7A86D8, 20, "nacht, mond, dunkel, gute nacht", "night, moon, dark, good night"),
	TRAMPOLINE("slime_block", 0x8AE06A, 10, "trampolin, gummi, schleim", "trampoline, slime, bouncy"),
	// What makes no sense at all.
	DOENER("cooked_mutton", 0xE0A05A, 30, "döner, kebab", "kebab, doner"),
	FOOD("cooked_beef", 0xE88A5A, 20, "hunger, essen, pizza, hungrig", "food, hungry, pizza"),
	CAKE("cake", 0xFFC0D8, 15, "kuchen, torte, geburtstag", "cake, birthday"),
	MONEY("gold_nugget", 0xFFD700, 35, "geld, kohle, reich, lotto", "money, cash, rich, gold"),
	FART("green_dye", 0xA8C84A, 5, "furz, furzen, pups, pupsen", "fart"),
	POOP("brown_dye", 0x9A6A3A, 9, "scheiße, kacke, kacken, mist", "poop, crap, shit"),
	MAGIC("enchanted_book", 0xE070FF, 6, "hokuspokus, abrakadabra, simsalabim, zauber, zaubern, magie", "abracadabra, magic, hocus pocus"),
	FISH("cod", 0x7AB8E0, 12, "fische, fisch, fischstäbchen", "fish, fishes"),
	FIREWORK("firework_star", 0xFF9AE0, 10, "feuerwerk, silvester", "fireworks, firework"),
	BEES("bee_nest", 0xFFC83D, 16, "bienen, biene, honig", "bees, bee");

	public final String icon;
	public final int color;
	/** Ticks until the same player can use it again. */
	public final int rest;
	private final List<String> german, english;

	Spell(String icon, int color, int seconds, String german, String english) {
		this.icon = icon;
		this.color = 0xFF000000 | color;
		rest = seconds * 20;
		this.german = List.of(german.split(", "));
		this.english = List.of(english.split(", "));
	}

	public String key() {
		return name().toLowerCase(java.util.Locale.ROOT);
	}

	public List<String> words(String language) {
		return language.equals("de") ? german : english;
	}

	public static Spell of(int index) {
		return index < 0 || index >= values().length ? null : values()[index];
	}
}
