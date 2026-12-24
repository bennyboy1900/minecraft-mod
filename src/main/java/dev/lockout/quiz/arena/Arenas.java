package dev.lockout.quiz.arena;

import dev.lockout.core.Settings;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/** All games for everybody at once. */
public final class Arenas {
	/**
	 * @param people least number of players
	 * @param pvp    players hit each other
	 * @param mobs   there is fighting against monsters
	 */
	public record Entry(String id, String title, String rule, String icon, int people, boolean pvp, boolean mobs, List<String> lines, Supplier<Game> make) {
	}

	private static final List<Entry> ALL = new ArrayList<>();

	private Arenas() {
	}

	public static List<Entry> all() {
		return ALL;
	}

	public static Entry of(String id) {
		return ALL.stream().filter(e -> e.id.equals(id)).findFirst().orElse(null);
	}

	public static List<Entry> open(Settings settings, int people) {
		List<Entry> list = ALL.stream().filter(e -> e.people <= people && (!e.pvp || settings.on("qz_pvp")) && (!e.mobs || settings.on("qz_mobs"))).toList();
		return list.isEmpty() ? List.of(of("boats")) : list;
	}

	private static void add(String id, String title, String rule, String icon, int people, boolean pvp, boolean mobs, Supplier<Game> make, String... lines) {
		ALL.add(new Entry(id, title, rule, icon, people, pvp, mobs, List.of(lines), make));
	}

	static {
		add("snowball", "Schneeballschlacht", "Wirf die anderen mit Schneebällen ab und weich ihren aus.", "snowball", 2, true, false, Hits.Snowballs::new, "Ein Treffer bringt zwei Punkte.", "Wer getroffen wird, verliert einen.", "Manche Deckung schmilzt.");
		add("hill", "König des Hügels", "Stell dich auf das Gold und schubs die anderen runter.", "golden_helmet", 2, true, false, Hits.Hill::new, "Jede Sekunde auf dem Gold zählt.", "Stehen mehrere oben, zählt es für keinen.", "Der Stock schubst.");
		add("potato", "Heiße Kartoffel", "Hast du die Kartoffel, schlag jemanden, dann hat er sie.", "baked_potato", 2, true, false, Hits.Potato::new, "Wer die Kartoffel hat, haut sie jemandem weiter.", "Geht sie hoch, kostet das fünf Punkte.", "Jede Sekunde ohne sie zählt.");
		add("spleef", "Spleef", "Grab den anderen den Schnee unter den Füßen weg und fall selbst nicht.", "diamond_shovel", 1, false, false, Floors.Spleef::new, "Schnee schaufeln, nicht fallen.", "Jede Sekunde oben zählt, ein Sturz kostet fünf.", "Unten warten noch zwei Schichten.");
		add("tntrun", "TNT Run", "Lauf immer weiter, denn der Boden fällt hinter dir weg.", "tnt", 1, false, false, Floors.TntRun::new, "Der Boden verschwindet unter dir.", "Jede Sekunde oben zählt.", "Drei Etagen, dann ist Schluss.");
		add("blocks", "Block Party", "Stell dich auf die Farbe, die oben steht, bevor der Rest verschwindet.", "jukebox", 1, false, false, Floors.BlockParty::new, "Oben steht, worauf du stehen musst.", "Der Rest verschwindet.", "Es wird schneller.");
		add("lava", "Der Boden ist Lava", "Spring auf die Möbel, bevor die Lava steigt.", "lava_bucket", 1, false, false, Floors.Lava::new, "Wenn es ruft, steigt die Lava.", "Jede überstandene Welle zählt.", "Es bleiben immer weniger Möbel.");
		add("chairs", "Reise nach Jerusalem", "Geht die Musik aus, stell dich schnell auf ein goldenes Feld.", "red_carpet", 1, false, false, Floors.Chairs::new, "Lauf, solange Musik spielt.", "Danach such dir ein goldenes Feld.", "Es sind immer zu wenige.");
		add("laser", "Laser Dodge", "Spring über rote Balken und duck dich unter blauen.", "redstone_lamp", 1, false, false, Dodges.Laser::new, "Rote Balken: springen.", "Blaue Balken: ducken.", "Jede Sekunde ohne Treffer zählt, ein Treffer kostet drei.");
		add("anvils", "Ambossregen", "Lauf von roten Feldern weg, dort kracht gleich ein Amboss runter.", "anvil", 1, false, false, Dodges.Anvils::new, "Rote Felder werden gleich getroffen.", "Diamanten auf dem Boden zählen extra.", "Ein Treffer kostet drei Punkte.");
		add("mobs", "Mob-Arena", "Besieg in der Zeit so viele Monster wie möglich.", "zombie_head", 1, false, true, Hunts.Gladiators::new, "Jeder Gegner bringt Punkte, starke mehr.", "Wer stirbt, verliert nur Zeit.", "Die Wellen werden größer.");
		add("targets", "Zielscheiben", "Schieß auf die Zielscheiben, aber nicht auf den Dorfbewohner.", "target", 1, false, false, Hunts.Targets::new, "Rot-weiß zählt eins, Gold drei.", "Der Dorfbewohner kostet zwei.", "Alles wird schneller.");
		add("chickens", "Hühnerjagd", "Fang mit Rechtsklick nur die Hühner mit goldenem Stern.", "chicken_spawn_egg", 1, false, false, Hunts.Chickens::new, "Rechtsklick auf Hühner mit goldenem Stern.", "Die anderen kosten einen Punkt.", "Sie sind schneller, als sie aussehen.");
		add("animals", "Tierchaos", "Lock die Tiere mit Futter in dein Gehege.", "wheat", 1, false, false, Hunts.Animals::new, "Weizen für Kühe und Schafe, Karotten für Schweine, Körner für Hühner.", "Tiere in deinem Gehege zählen am Ende.", "Seltene zählen doppelt.");
		add("gold", "Goldrausch", "Grab Erze aus. Je seltener, desto mehr Punkte.", "gold_ore", 1, false, false, Hunts.GoldRush::new, "Kohle 1, Kupfer 2, Eisen 3, Gold 5, Diamant 10.", "Jeder hat einen eigenen, gleich guten Stollen.", "Diamanten liegen tief.");
		add("build", "Baumeister", "Merk dir das Bauwerk und bau es genau so nach.", "bricks", 1, false, false, Hunts.Builders::new, "Acht Sekunden für die Vorlage.", "Jeder richtige Block zählt zwei, jeder falsche kostet einen.", "Zwei Durchgänge.");
		add("fishing", "Angelfieber", "Angel die Sachen heraus, die im Wasser schwimmen.", "fishing_rod", 1, false, false, Hunts.Fishing::new, "Wirf die Angel zu dem, was im Wasser schwimmt.", "Einholen, wenn es am Haken hängt.", "Truhe 5, Gold 3, Fisch 1, Stiefel nichts.");
		add("potions", "Trankpanik", "Hol die Zutaten von oben der Reihe nach und wirf sie in den Kessel.", "brewing_stand", 1, false, false, Hunts.Potions::new, "Oben steht das Rezept.", "Hol die Zutaten in der richtigen Reihenfolge.", "Dann ab in den Kessel.");
		add("delivery", "Eilzustellung", "Hol am Stand ein Paket und bring es zum richtigen Kunden.", "chest_minecart", 1, false, false, Hunts.Delivery::new, "Am Stand abholen, beim Kunden abgeben.", "Jede Lieferung zählt drei Punkte.", "Wer am falschen klingelt, verliert einen.");
		add("boats", "Bootsrennen", "Fahr mit dem Boot der Reihe nach durch alle Tore.", "oak_boat", 1, false, false, Races.Boats::new, "Durch alle Tore, in der richtigen Reihenfolge.", "Jedes Tor zählt einen Punkt.", "Schieben ist erlaubt.");
		add("carts", "Loren-Wahnsinn", "Wechsle mit links und rechts das Gleis, sammle Gold und weich dem TNT aus.", "minecart", 1, false, false, Races.Carts::new, "Mit links und rechts wechselst du das Gleis.", "Gold einsammeln, TNT ausweichen.", "Es wird immer schneller.");
		add("parkour", "Dächerlauf", "Spring von Dach zu Dach und schaff so viele wie möglich.", "rabbit_foot", 1, false, false, Races.Roofs::new, "Jedes neue Dach zählt einen Punkt.", "Wer fällt, fängt beim letzten Dach wieder an.", "Es geht im Kreis.");
	}
}
