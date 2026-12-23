package dev.lockout.quiz.arena;

import dev.lockout.core.Settings;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntFunction;

/** The catalogue of everything one can boast about. */
public final class Dares {
	private static final List<Dare> ALL = new ArrayList<>();

	private Dares() {
	}

	public static List<Dare> all() {
		return ALL;
	}

	public static Dare of(String id) {
		return ALL.stream().filter(d -> d.id().equals(id)).findFirst().orElse(null);
	}

	/** The ones the settings allow. */
	public static List<Dare> open(Settings settings) {
		return ALL.stream().filter(d -> d.group() != 'A' || settings.on("qz_mobs")).filter(d -> d.group() != 'E' || settings.on("qz_skill")).toList();
	}

	private static String unit = "";

	private static void add(String id, char group, String question, String rules, int min, int max, int step, int start, int bonus, int encore, String icon, String gear, IntFunction<Game> make) {
		ALL.add(new Dare(id, group, question, rules, unit, min, max, step, start, false, bonus, false, true, encore, icon, gear, make));
	}

	private static void luck(String id, char group, String question, String rules, int min, int max, int step, int start, int bonus, String icon, String gear, IntFunction<Game> make) {
		ALL.add(new Dare(id, group, question, rules + " Hier spielt auch Glück mit.", unit, min, max, step, start, false, bonus, true, true, 0, icon, gear, make));
	}

	/** A fixed amount as fast as possible. The bid is the time. */
	private static void race(String id, char group, String question, String rules, int amount, int min, int max, int bonus, String icon, String gear, IntFunction<Game> make) {
		ALL.add(new Dare(id, group, question, rules, "Sekunden", min, max, 1, max, true, bonus, false, true, 0, icon, gear, seconds -> {
			Game game = make.apply(seconds);
			game.target = amount;
			return game;
		}));
	}

	// ---- shorthands

	private static final String LEATHER = "leather_helmet leather_chestplate leather_leggings leather_boots", CHAIN = "chainmail_helmet chainmail_chestplate chainmail_leggings chainmail_boots",
			IRON = "iron_helmet iron_chestplate iron_leggings iron_boots", GOLD = "golden_helmet golden_chestplate golden_leggings golden_boots";

	private static String wear(String kit) {
		return kit.replace(LEATHER, "Lederrüstung").replace(CHAIN, "Kettenrüstung").replace(IRON, "Eisenrüstung").replace(GOLD, "Goldrüstung");
	}

	private static void horde(String id, String question, String set, String kit, String foes, int max, int start, int bonus, int encore, String icon) {
		unit = "Gegner";
		add("horde_" + id, 'A', question, "Alle kommen gleichzeitig. Zwei Minuten Zeit.", 1, max, 1, start, bonus, encore, icon, kit, n -> new Fight(Fight.Rule.HORDE, set, kit, foes, 0, 120));
	}

	private static void stream(String id, String question, String set, String kit, String foes, int together, int seconds, int max, int start, int bonus, String icon) {
		unit = "Gegner";
		add("stream_" + id, 'A', question, "Höchstens " + together + " auf einmal, " + seconds + " Sekunden Zeit.", 2, max, 1, start, bonus, 0, icon, kit, n -> new Fight(Fight.Rule.STREAM, set, kit, foes, together, seconds));
	}

	private static void quick(String id, String question, String rules, Quick.Task task, String tool, int seconds, int max, int start, int bonus, int encore, String icon) {
		add(id, 'C', question, seconds + " Sekunden Zeit. " + rules, 1, max, 1, start, bonus, encore, icon, tool, n -> new Quick(task, tool, seconds));
	}

	private static void endure(String id, String question, String rules, Endure.Danger danger, String kit, int max, int start, int bonus, String icon) {
		unit = "Sekunden";
		add(id, 'B', question, rules, 5, max, 5, start, bonus, 0, icon, kit, n -> new Endure(danger, kit, n + 5));
	}

	private static void recall(String id, String question, String rules, Recall.Kind kind, int max, int start, int bonus, String icon) {
		add(id, 'D', question, rules + " Ein Fehler, und es ist vorbei.", 2, max, 1, start, bonus, 0, icon, "", n -> new Recall(kind));
	}

	static {
		// ---- A: fights
		horde("zombie", "Wie viele Zombies besiegst du gleichzeitig?", "crypt", "iron_sword " + LEATHER, "zombie", 24, 4, 11, 4, "zombie_spawn_egg");
		horde("zombie_stone", "Wie viele Zombies besiegst du nur mit einer Steinaxt?", "colosseum", "stone_axe " + LEATHER, "zombie", 18, 3, 8, 3, "stone_axe");
		horde("zombie_wood", "Wie viele Zombies besiegst du mit einer Holzschaufel?", "farm", "wooden_shovel " + CHAIN, "zombie", 14, 2, 6, 2, "wooden_shovel");
		horde("zombie_iron", "Wie viele gepanzerte Zombies besiegst du?", "colosseum", "diamond_sword shield " + CHAIN, "zombie@armored", 18, 3, 8, 3, "iron_chestplate");
		horde("skeleton", "Wie viele Skelette besiegst du mit Schild und Steinaxt?", "crypt", "stone_axe shield " + LEATHER, "skeleton", 14, 3, 7, 2, "skeleton_skull");
		horde("skeleton_iron", "Wie viele Skelette besiegst du mit Eisenschwert und Schild?", "colosseum", "iron_sword shield " + CHAIN, "skeleton", 18, 4, 9, 3, "bow");
		horde("stray", "Wie viele Eiswanderer besiegst du?", "winter", "iron_axe shield " + CHAIN, "stray", 14, 3, 7, 2, "tipped_arrow");
		horde("spider", "Wie viele Spinnen besiegst du in dieser Höhle?", "cave", "iron_sword " + LEATHER, "spider", 22, 4, 10, 4, "spider_eye");
		horde("cave_spider", "Wie viele Höhlenspinnen besiegst du?", "cave", "iron_sword milk_bucket " + CHAIN, "cave_spider", 18, 3, 8, 3, "fermented_spider_eye");
		horde("baby", "Wie viele Babyzombies hältst du gleichzeitig aus?", "farm", "iron_sword " + LEATHER, "zombie@baby", 16, 2, 7, 2, "egg");
		horde("husk", "Wie viele Wüstenzombies besiegst du?", "western", "stone_sword shield " + CHAIN, "husk", 16, 3, 8, 3, "rotten_flesh");
		horde("silverfish", "Wie viele Silberfische besiegst du mit einer Holzschaufel?", "crypt", "wooden_shovel " + LEATHER, "silverfish", 40, 8, 20, 8, "infested_stone");
		horde("endermite", "Wie viele Endermiten besiegst du mit einem Holzschwert?", "end", "wooden_sword " + LEATHER, "endermite", 34, 7, 17, 6, "ender_pearl");
		horde("pillager", "Wie viele Plünderer besiegst du?", "jungle", "iron_sword shield " + IRON, "pillager", 14, 3, 7, 2, "crossbow");
		horde("vindicator", "Wie viele Diener besiegst du?", "ballroom", "diamond_sword shield " + IRON, "vindicator", 12, 2, 5, 2, "iron_axe");
		horde("wither", "Wie viele Witherskelette besiegst du?", "nether", "iron_sword shield " + IRON, "wither_skeleton", 14, 2, 6, 2, "wither_skeleton_skull");
		horde("piglin", "Wie viele Zombie-Piglins besiegst du?", "nether", "stone_sword " + IRON, "zombified_piglin", 16, 3, 7, 3, "gold_nugget");
		horde("hoglin", "Wie viele Hoglins besiegst du mit einem Diamantschwert?", "nether", "diamond_sword " + IRON, "hoglin", 10, 2, 5, 1, "crimson_fungus");
		horde("blaze", "Wie viele Lohen besiegst du mit Schild und Bogen?", "nether", "bow{power:2} iron_sword shield arrow*64 " + IRON, "blaze", 10, 2, 5, 1, "blaze_rod");
		horde("enderman", "Wie viele wütende Endermen besiegst du?", "end", "diamond_sword " + IRON, "enderman", 10, 1, 4, 1, "ender_eye");
		horde("slime", "Wie viele große Schleime besiegst du mit allem, was darin steckt?", "yard", "iron_sword " + CHAIN, "slime@4", 8, 1, 4, 1, "slime_ball");
		horde("drowned", "Wie viele Ertrunkene besiegst du?", "tank", "iron_sword " + CHAIN, "drowned", 18, 3, 9, 3, "trident");
		horde("mix", "Wie viele Monster aus einer bunten Mischung besiegst du?", "colosseum", "iron_sword shield " + IRON, "zombie spider skeleton", 22, 4, 10, 4, "bone");
		horde("night", "Wie viele Nachtgestalten besiegst du mit Bogen und Schwert?", "maze", "bow{power:2} stone_sword arrow*64 " + CHAIN, "zombie skeleton spider zombie@baby", 18, 4, 9, 3, "clock");
		horde("mace", "Wie viele Zombies besiegst du mit einem Streitkolben?", "colosseum", "mace " + CHAIN, "zombie", 22, 4, 11, 4, "mace");
		horde("trident", "Wie viele Zombies besiegst du mit einem Dreizack?", "harbour", "trident{loyalty:3} " + LEATHER, "zombie", 18, 3, 8, 3, "trident");
		horde("fist", "Wie viele Zombies besiegst du mit bloßen Fäusten?", "western", IRON, "zombie", 8, 1, 4, 1, "leather");
		stream("slime", "Wie viele Schleime schaffst du in 30 Sekunden?", "yard", "iron_sword " + LEATHER, "slime@1", 9, 30, 60, 10, 26, "slime_block");
		stream("magma", "Wie viele kleine Magmawürfel schaffst du in 30 Sekunden?", "nether", "iron_sword " + CHAIN, "magma_cube@1", 9, 30, 55, 9, 24, "magma_cream");
		stream("bow", "Wie viele Zombies erledigst du nur mit dem Bogen?", "western", "bow{power:3} arrow*64 arrow*64 " + LEATHER, "zombie", 4, 45, 30, 5, 14, "bow");
		stream("crossbow", "Wie viele Zombies erledigst du nur mit der Armbrust?", "colosseum", "crossbow{quick_charge:3} arrow*64 " + LEATHER, "zombie", 4, 45, 26, 4, 12, "crossbow");
		stream("skeleton", "Wie viele Skelette holst du dir in 45 Sekunden?", "crypt", "iron_sword shield " + IRON, "skeleton", 3, 45, 26, 5, 13, "bone");
		stream("baby", "Wie viele Babyzombies erwischst du in 40 Sekunden?", "coop", "stone_sword " + CHAIN, "zombie@baby", 3, 40, 26, 5, 13, "wheat");
		stream("chain", "Wie viele verschiedene Gegner schaffst du hintereinander?", "colosseum", "iron_sword shield " + CHAIN, "silverfish zombie spider husk skeleton cave_spider pillager vindicator wither_skeleton zombie@armored hoglin piglin_brute", 1, 120, 12, 3, 8, "nether_star");
		unit = "Wellen";
		add("waves_zombie", 'A', "Wie viele Wellen einer Zombie-Invasion überstehst du?", "Jede Welle hat einen Zombie mehr. Zwei Minuten Zeit.", 1, 10, 1, 2, 6, 0, "zombie_head", "iron_sword shield " + CHAIN, n -> new Fight(Fight.Rule.WAVES, "crypt", "iron_sword shield " + CHAIN, "zombie", 1, 120));
		add("waves_mix", 'A', "Wie viele gemischte Wellen überstehst du?", "Jede Welle hat ein Monster mehr. Zwei Minuten Zeit.", 1, 10, 1, 2, 5, 0, "spider_eye", "iron_sword shield " + IRON, n -> new Fight(Fight.Rule.WAVES, "maze", "iron_sword shield " + IRON, "zombie spider skeleton", 1, 120));
		add("waves_raid", 'A', "Wie viele Überfälle auf das Dorf schlägst du zurück?", "Jede Welle hat einen Plünderer mehr. Zwei Minuten Zeit.", 1, 7, 1, 1, 4, 0, "white_banner", "diamond_sword shield " + IRON, n -> new Fight(Fight.Rule.WAVES, "market", "diamond_sword shield " + IRON, "pillager vindicator", 0, 120));
		unit = "Creeper";
		add("creeper", 'A', "Wie viele Creeper besiegst du, ohne dass einer explodiert?", "Zwei auf einmal, 60 Sekunden Zeit. Ein Knall, und es ist vorbei.", 1, 20, 1, 3, 9, 2, "creeper_head", "diamond_sword{knockback:1} " + LEATHER, n -> new Fight(Fight.Rule.FUSE, "yard", "diamond_sword{knockback:1} " + LEATHER, "creeper", 2, 60));
		add("creeper_bow", 'A', "Wie viele Creeper erschießt du, bevor einer hochgeht?", "Zwei auf einmal, 60 Sekunden Zeit. Ein Knall, und es ist vorbei.", 1, 18, 1, 3, 9, 2, "gunpowder", "bow{power:5} arrow*64", n -> new Fight(Fight.Rule.FUSE, "western", "bow{power:5} arrow*64", "creeper", 2, 60));
		unit = "Gegner";
		add("push", 'A', "Wie viele Gegner stößt du von der Plattform?", "45 Sekunden Zeit. Wer selbst fällt, verliert nur Zeit.", 1, 40, 1, 6, 18, 5, "stick", "stick{knockback:2}", n -> new Fight(Fight.Rule.PUSH, "", "stick{knockback:2}", "zombie husk", 5, 45));
		unit = "Treffer";
		luck("hits_zombie", 'A', "Wie viele Zombieschläge steckst du in Lederrüstung ein?", "Du darfst dich nicht wehren. Der letzte, tödliche Treffer zählt nicht.", 3, 14, 1, 5, 9, "leather_chestplate", LEATHER, n -> new Fight(Fight.Rule.HITS, "colosseum", LEATHER, "zombie", 4, 60));
		luck("hits_iron", 'A', "Wie viele Schläge steckst du in Eisenrüstung ein?", "Du darfst dich nicht wehren. Der letzte, tödliche Treffer zählt nicht.", 5, 28, 1, 9, 17, "iron_chestplate", IRON, n -> new Fight(Fight.Rule.HITS, "crypt", IRON, "zombie", 6, 80));
		unit = "Pfeile";
		add("shield", 'A', "Wie viele Pfeile wehrst du mit dem Schild ab?", "60 Sekunden Zeit. Sie kommen immer schneller.", 2, 60, 1, 8, 26, 0, "shield", "shield " + LEATHER, n -> new Fight(Fight.Rule.SHIELD, "colosseum", "shield " + LEATHER, "zombie", 0, 60));
		unit = "Sekunden";
		add("last_mix", 'A', "Wie lange überlebst du, wenn immer mehr Gegner kommen?", "Gezählt werden Sekunden.", 10, 180, 5, 30, 90, 0, "totem_of_undying", "iron_sword shield " + CHAIN, n -> new Fight(Fight.Rule.LAST, "colosseum", "iron_sword shield " + CHAIN, "zombie spider zombie skeleton", 0, 185));
		add("last_axe", 'A', "Wie lange hältst du mit einer Holzaxt durch?", "Gezählt werden Sekunden. Es kommen immer mehr.", 10, 150, 5, 20, 65, 0, "wooden_axe", "wooden_axe " + LEATHER, n -> new Fight(Fight.Rule.LAST, "maze", "wooden_axe " + LEATHER, "zombie zombie@baby spider", 0, 155));
		add("guard_one", 'A', "Wie lange beschützt du diesen Dorfbewohner?", "Die Angriffe werden stärker. Stirbt er, ist es vorbei.", 10, 150, 5, 25, 75, 0, "emerald", "diamond_sword " + IRON, n -> new Fight(Fight.Rule.GUARD, "market", "diamond_sword " + IRON, "zombie husk zombie@baby", 1, 155));
		add("guard_three", 'A', "Wie lange beschützt du drei Dorfbewohner auf einmal?", "Die Angriffe werden stärker. Stirbt einer, ist es vorbei.", 10, 120, 5, 20, 60, 0, "bell", "diamond_sword{sweeping_edge:2} " + IRON, n -> new Fight(Fight.Rule.GUARD, "farm", "diamond_sword{sweeping_edge:2} " + IRON, "zombie", 9, 125));
		add("dodge_ravager", 'A', "Wie lange weichst du einem Verwüster aus?", "Keine Waffen. Sekunden zählen.", 5, 90, 5, 15, 45, 0, "saddle", IRON, n -> new Fight(Fight.Rule.DODGE, "colosseum", IRON, "ravager", 1, 95));
		add("dodge_warden", 'A', "Wie lange überlebst du mit einem Wärter in einer Arena?", "Volle Netheritrüstung hilft weniger, als man denkt.", 5, 60, 5, 10, 20, 0, "sculk_shrieker", "netherite_helmet netherite_chestplate netherite_leggings netherite_boots golden_apple*3", n -> new Fight(Fight.Rule.DODGE, "crypt", "netherite_helmet netherite_chestplate netherite_leggings netherite_boots golden_apple*3", "warden", 1, 65));
		add("dodge_golem", 'A', "Wie lange weichst du drei Hoglins aus?", "Keine Waffen. Sekunden zählen.", 5, 90, 5, 15, 45, 0, "cooked_porkchop", IRON, n -> new Fight(Fight.Rule.DODGE, "nether", IRON, "hoglin", 3, 95));

		// ---- B: survival
		endure("bees", "Wie lange weichst du wütenden Bienen aus?", "Es werden immer mehr.", Endure.Danger.BEES, CHAIN, 120, 20, 60, "bee_nest");
		endure("arrows", "Wie lange überlebst du im Pfeilhagel?", "Geschossen wird von allen Seiten, immer schneller.", Endure.Danger.ARROWS, IRON, 120, 20, 60, "dispenser");
		endure("arrows_naked", "Wie lange überlebst du im Pfeilhagel ohne Rüstung?", "Geschossen wird von allen Seiten, immer schneller.", Endure.Danger.ARROWS, "", 80, 10, 35, "arrow");
		endure("shrink", "Wie lange überlebst du auf einer Insel, die immer kleiner wird?", "Darunter ist Lava. Und Zombies gibt es keine, ausnahmsweise.", Endure.Danger.SHRINK, "", 50, 20, 40, "magma_block");
		endure("crumble", "Wie lange bleibst du auf Boden, der unter dir zerfällt?", "Stehen bleiben ist keine gute Idee.", Endure.Danger.CRUMBLE, "", 80, 15, 45, "sand");
		endure("snow", "Wie lange hältst du dich auf der Plattform, während Schneebälle fliegen?", "Schneebälle tun nicht weh. Der Sturz schon.", Endure.Danger.SNOW, "", 90, 15, 45, "snowball");
		endure("flood", "Wie lange überlebst du in einem Raum, der vollläuft?", "Am Ende ist oben zu.", Endure.Danger.FLOOD, "", 75, 40, 60, "water_bucket");
		endure("drown", "Wie lange überlebst du unter Wasser mit Atmung II?", "Auftauchen geht nicht, oben ist Glas.", Endure.Danger.DROWN, "turtle_helmet{respiration:2}", 80, 25, 55, "turtle_helmet");
		endure("drown_bare", "Wie lange überlebst du unter Wasser ohne Hilfe?", "Auftauchen geht nicht, oben ist Glas.", Endure.Danger.DROWN, "", 35, 15, 25, "bubble_coral");
		endure("maze", "Wie lange entkommst du dem Verwüster im Heckengarten?", "Kommt er dir zu nahe, ist es vorbei.", Endure.Danger.MAZE, "", 90, 15, 45, "dark_oak_leaves");
		endure("anvils", "Wie lange weichst du fallenden Ambossen aus?", "Achte auf die roten Felder.", Endure.Danger.ANVILS, "", 100, 20, 55, "anvil");
		endure("laser", "Wie lange springst und duckst du dich durch die Lichtbalken?", "Rot ist unten, Blau ist oben. Es wird schneller.", Endure.Danger.LASER, "", 100, 20, 55, "redstone_lamp");
		endure("fire", "Wie lange weichst du Feuerkugeln aus?", "Ohne Rüstung. Es werden immer mehr.", Endure.Danger.FIREBALLS, "", 90, 15, 45, "fire_charge");
		endure("geyser", "Wie lange tanzt du durch die Feuersäulen?", "Wo es glüht, wird es gleich heiß.", Endure.Danger.GEYSER, "", 100, 20, 55, "blaze_powder");

		// ---- C: speed
		unit = "Treffer";
		quick("targets", "Wie viele Zielscheiben triffst du in 20 Sekunden?", "Gold zählt doppelt.", Quick.Task.TARGETS, "bow{power:1} arrow*64", 20, 30, 5, 12, 5, "target");
		quick("targets_crossbow", "Wie viele Zielscheiben triffst du mit der Armbrust?", "Gold zählt doppelt.", Quick.Task.TARGETS, "crossbow{quick_charge:3} arrow*64", 25, 32, 5, 13, 5, "crossbow");
		quick("targets_snow", "Wie viele Zielscheiben triffst du mit Schneebällen?", "Gold zählt doppelt.", Quick.Task.TARGETS, "snowball*16 snowball*16 snowball*16 snowball*16", 20, 44, 7, 20, 7, "snowball");
		quick("moving", "Wie viele bewegliche Ziele triffst du?", "Gold zählt doppelt.", Quick.Task.MOVING, "bow{power:1} arrow*64", 30, 30, 5, 13, 5, "arrow");
		quick("moving_snow", "Wie viele bewegliche Ziele triffst du mit Schneebällen?", "Gold zählt doppelt.", Quick.Task.MOVING, "snowball*16 snowball*16 snowball*16 snowball*16", 25, 40, 7, 18, 6, "snow_block");
		quick("moving_trident", "Wie viele bewegliche Ziele triffst du mit Dreizacken?", "Gold zählt doppelt.", Quick.Task.MOVING, "trident{loyalty:3} trident{loyalty:3} trident{loyalty:3}", 35, 28, 4, 12, 4, "trident");
		unit = "Tiere";
		quick("chickens", "Wie viele Hühner treibst du ins Gehege?", "Sie laufen vor dir weg. Vierzehn sind da.", Quick.Task.CHICKENS, "", 45, 14, 3, 9, 0, "chicken_spawn_egg");
		quick("sort", "Wie viele Tiere treibst du in das richtige Gehege?", "Schafe, Schweine und Kühe haben je ein eigenes. Fünfzehn sind da.", Quick.Task.SORT, "", 60, 15, 2, 8, 0, "oak_fence");
		quick("milk", "Wie viele Kühe melkst du in 25 Sekunden?", "Jede nur einmal.", Quick.Task.MILK, "bucket", 25, 22, 5, 13, 0, "milk_bucket");
		quick("feed", "Wie viele Tiere fütterst du mit dem richtigen Futter?", "Falsches Futter kostet einen Punkt.", Quick.Task.FEED, "bone*64 wheat*64 wheat_seeds*64 carrot*64", 30, 24, 5, 14, 0, "wheat");
		unit = "Schafe";
		quick("shear", "Wie viele Schafe scherst du in 30 Sekunden?", "Sechsundzwanzig stehen auf der Weide.", Quick.Task.SHEAR, "shears", 30, 26, 6, 17, 0, "shears");
		quick("shear_short", "Wie viele Schafe scherst du in 15 Sekunden?", "Schnell sein reicht.", Quick.Task.SHEAR, "shears", 15, 20, 3, 9, 0, "white_wool");
		unit = "Fische";
		quick("fish", "Wie viele Fische fängst du mit dem Eimer?", "Rechtsklick auf den Fisch.", Quick.Task.FISH, "water_bucket", 30, 24, 4, 12, 0, "cod_bucket");
		unit = "Kürbisse";
		quick("carve", "Wie viele Kürbisse schnitzt du?", "Rechtsklick mit der Schere.", Quick.Task.CARVE, "shears", 20, 60, 12, 34, 0, "carved_pumpkin");
		quick("carve_short", "Wie viele Kürbisse schnitzt du in zehn Sekunden?", "Rechtsklick mit der Schere.", Quick.Task.CARVE, "shears", 10, 34, 6, 18, 0, "jack_o_lantern");
		unit = "Punkte";
		quick("catch", "Wie viele fallende Gegenstände fängst du auf?", "TNT kostet zwei Punkte.", Quick.Task.CATCH, "", 40, 40, 7, 20, 0, "diamond");
		quick("dig", "Wie viel Gold gräbst du aus dem Sand?", "Rohgold zählt eins, ein Goldblock drei.", Quick.Task.DIG, "iron_shovel{efficiency:2}", 30, 70, 14, 40, 0, "raw_gold");
		quick("flowers", "Wie viele der richtigen Blumen pflückst du?", "Nur Mohn und Kornblumen. Alles andere kostet einen Punkt.", Quick.Task.FLOWERS, "", 25, 50, 10, 28, 0, "poppy");
		unit = "Blöcke";
		quick("mine", "Wie viele Steinblöcke baust du in 20 Sekunden ab?", "Mit einer Eisenspitzhacke.", Quick.Task.MINE, "iron_pickaxe", 20, 60, 12, 30, 0, "iron_pickaxe");
		quick("mine_diamond", "Wie viele Steinblöcke schafft eine verzauberte Diamantspitzhacke in 20 Sekunden?", "Effizienz III, und du bist am anderen Ende.", Quick.Task.MINE, "diamond_pickaxe{efficiency:3}", 20, 100, 24, 56, 0, "diamond_pickaxe");
		quick("mine_wood", "Wie viele Baumstämme hackst du in 25 Sekunden?", "Mit einer Eisenaxt.", Quick.Task.MINE, "iron_axe", 25, 50, 10, 27, 0, "oak_log");
		quick("mine_dirt", "Wie viele Blöcke schaufelst du in 20 Sekunden weg?", "Mit einer Steinschaufel.", Quick.Task.MINE, "stone_shovel", 20, 80, 16, 42, 0, "stone_shovel");
		quick("mine_gold", "Wie viele Steinblöcke schafft eine Goldspitzhacke in 15 Sekunden?", "Gold ist weich, aber schnell.", Quick.Task.MINE, "golden_pickaxe", 15, 70, 14, 36, 0, "golden_pickaxe");
		quick("copy", "Wie viele Blöcke der Vorlage baust du richtig nach?", "Links steht das Original, rechts baust du.", Quick.Task.COPY, "red_concrete*64 yellow_concrete*64 blue_concrete*64 white_concrete*64 diamond_pickaxe{efficiency:5}", 40, 24, 5, 15, 0, "bricks");
		unit = "Lichter";
		quick("buttons", "Wie viele leuchtende Felder klickst du rechtzeitig an?", "Jedes leuchtet nur kurz.", Quick.Task.BUTTONS, "", 25, 45, 9, 24, 0, "ochre_froglight");
		quick("whack", "Wie viele grüne Felder klickst du an?", "Rot kostet zwei Punkte.", Quick.Task.WHACK, "", 30, 45, 9, 22, 0, "verdant_froglight");
		unit = "Kerzen";
		quick("candles", "Wie viele Kerzen zündest du in 20 Sekunden an?", "Mit dem Feuerzeug, eine nach der anderen.", Quick.Task.CANDLES, "flint_and_steel", 20, 60, 12, 34, 0, "candle");
		unit = "Gegenstände";
		quick("find", "Wie viele Gegenstände findest du in diesem Lager?", "Du bekommst einen nach dem anderen genannt. Ein falscher Griff kostet einen Punkt.", Quick.Task.FIND, "", 60, 24, 4, 11, 0, "chest");
		quick("find_short", "Wie viele Gegenstände findest du in 30 Sekunden?", "Ein falscher Griff kostet einen Punkt.", Quick.Task.FIND, "", 30, 14, 2, 6, 0, "barrel");
		race("race_shear", 'C', "Wie schnell scherst du zehn Schafe?", "Weniger ist besser.", 10, 6, 45, 14, "shears", "shears", t -> new Quick(Quick.Task.SHEAR, "shears", t));
		race("race_candles", 'C', "Wie schnell zündest du zwanzig Kerzen an?", "Weniger ist besser.", 20, 6, 45, 13, "red_candle", "flint_and_steel", t -> new Quick(Quick.Task.CANDLES, "flint_and_steel", t));
		race("race_mine", 'C', "Wie schnell baust du zwanzig Steinblöcke ab?", "Mit einer Eisenspitzhacke. Weniger ist besser.", 20, 9, 40, 15, "stone", "iron_pickaxe", t -> new Quick(Quick.Task.MINE, "iron_pickaxe", t));
		race("race_targets", 'C', "Wie schnell triffst du acht Zielscheiben?", "Gold zählt doppelt. Weniger ist besser.", 8, 6, 60, 15, "target", "bow{power:1} arrow*64", t -> new Quick(Quick.Task.TARGETS, "bow{power:1} arrow*64", t));
		race("race_zombies", 'A', "Wie schnell besiegst du sechs Zombies?", "Weniger ist besser. Sterben ist schlechter.", 6, 8, 70, 18, "iron_sword", "iron_sword " + CHAIN, t -> new Fight(Fight.Rule.STREAM, "colosseum", "iron_sword " + CHAIN, "zombie", 6, t));
		race("race_find", 'C', "Wie schnell findest du fünf Gegenstände im Lager?", "Weniger ist besser.", 5, 10, 70, 24, "spyglass", "", t -> new Quick(Quick.Task.FIND, "", t));

		// ---- D: memory
		unit = "Farben";
		recall("colors", "Wie viele Farben einer Reihe merkst du dir?", "Die Reihe wächst jedes Mal um eine.", Recall.Kind.COLORS, 16, 4, 9, "magenta_dye");
		recall("lights", "Wie viele Lichter einer immer schnelleren Reihe merkst du dir?", "Die Reihe wächst und wird schneller.", Recall.Kind.LIGHTS, 15, 4, 8, "sea_lantern");
		unit = "Tiere";
		recall("mobs", "Wie viele Mobs gibst du in der richtigen Reihenfolge wieder?", "Die Reihe wächst jedes Mal um einen.", Recall.Kind.MOBS, 14, 3, 8, "creeper_spawn_egg");
		unit = "Geräusche";
		recall("sounds", "Wie viele Geräusche merkst du dir in der richtigen Reihenfolge?", "Die Reihe wächst jedes Mal um eins.", Recall.Kind.SOUNDS, 12, 3, 7, "note_block");
		unit = "Gegenstände";
		recall("items", "Wie viele Gegenstände einer Reihe merkst du dir?", "Die Reihe wächst jedes Mal um einen.", Recall.Kind.ITEMS, 14, 3, 8, "bundle");
		recall("shelf", "Wie viele Gegenstände merkst du dir in fünf Sekunden?", "Danach musst du sie unter anderen wiederfinden.", Recall.Kind.SHELF, 14, 3, 8, "book");
		recall("swaps", "Wie viele vertauschte Gegenstände erkennst du?", "Sechs Sekunden schauen, dann wird vertauscht.", Recall.Kind.SWAPS, 9, 2, 5, "ender_pearl");
		recall("errors", "Wie viele Veränderungen findest du in diesem Regal?", "Sechs Sekunden schauen, dann wird ausgetauscht.", Recall.Kind.ERRORS, 10, 2, 6, "spyglass");
		unit = "Felder";
		recall("spots", "Wie viele Felder eines Musters merkst du dir?", "Kurz leuchten sie, dann bist du dran.", Recall.Kind.SPOTS, 15, 4, 9, "map");

		// ---- E: rare tricks
		unit = "Blöcke";
		add("fall", 'E', "Aus welcher Höhe überlebst du einen Sturz ohne Hilfe?", "Du bestimmst die Höhe. Volle Herzen, keine Rüstung.", 5, 30, 1, 10, 21, 0, "feather", "", n -> new Skill(Skill.Trick.FALL, "", 30));
		add("fall_iron", 'E', "Aus welcher Höhe überlebst du einen Sturz mit Federfall IV?", "Du bestimmst die Höhe.", 10, 37, 1, 20, 33, 0, "iron_boots", "iron_boots{feather_falling:4}", n -> new Skill(Skill.Trick.FALL, "iron_boots{feather_falling:4}", 30));
		add("water", 'E', "Aus welcher Höhe landest du mit dem Wassereimer?", "Ein Versuch, ein Eimer.", 8, 37, 1, 12, 24, 0, "water_bucket", "water_bucket", n -> new Skill(Skill.Trick.WATER, "water_bucket", 30));
		add("slime", 'E', "Aus welcher Höhe triffst du den Schleimblock?", "Drei mal drei Blöcke groß. Daneben tut es weh.", 24, 37, 1, 25, 32, 0, "slime_block", "", n -> new Skill(Skill.Trick.SLIME, "", 40));
		add("hay", 'E', "Aus welcher Höhe überlebst du eine Landung im Heu?", "Drei mal drei Blöcke groß.", 15, 37, 1, 20, 34, 0, "hay_block", "", n -> new Skill(Skill.Trick.HAY, "", 30));
		add("bridge", 'E', "Wie viele Blöcke weit baust du in 30 Sekunden über die Leere?", "Wolle ist genug da. Wer fällt, hat verloren.", 5, 40, 1, 12, 28, 0, "white_wool", "white_wool*64", n -> new Skill(Skill.Trick.BRIDGE, "white_wool*64", 30));
		add("ladder", 'E', "Wie hoch kletterst du in 20 Sekunden?", "Die Leitern wechseln die Seite.", 5, 33, 1, 12, 26, 0, "ladder", "", n -> new Skill(Skill.Trick.LADDER, "", 20));
		unit = "Landungen";
		add("waters", 'E', "Wie viele Landungen mit dem Wassereimer schaffst du hintereinander?", "Immer aus vierzehn Blöcken Höhe.", 1, 10, 1, 1, 4, 0, "water_bucket", "water_bucket", n -> new Skill(Skill.Trick.WATERS, "water_bucket", 80));
		unit = "Sprünge";
		add("parkour", 'E', "Wie viele Sprünge dieses Parcours schaffst du?", "40 Sekunden Zeit. Ein Sturz, und es ist vorbei.", 2, 21, 1, 6, 15, 0, "rabbit_foot", "", n -> new Skill(Skill.Trick.PARKOUR, "", 40));
		add("gaps", 'E', "Wie viele Präzisionssprünge schaffst du?", "Einzelne Blöcke, 50 Sekunden Zeit. Ein Sturz, und es ist vorbei.", 2, 21, 1, 4, 12, 0, "golden_boots", "", n -> new Skill(Skill.Trick.GAPS, "", 50));
		unit = "Türme";
		add("pearls", 'E', "Auf wie vielen Türmen landest du mit Enderperlen?", "45 Sekunden Zeit, Perlen gibt es genug.", 1, 12, 1, 3, 8, 0, "ender_pearl", "ender_pearl*16", n -> new Skill(Skill.Trick.PEARLS, "ender_pearl*16", 45));
		unit = "Ringe";
		add("rings", 'E', "Durch wie viele Ringe fliegst du mit den Elytren?", "50 Sekunden Zeit. Wer landet, fängt oben neu an.", 1, 10, 1, 3, 7, 0, "elytra", "elytra", n -> new Skill(Skill.Trick.RINGS, "elytra", 50));
	}
}
