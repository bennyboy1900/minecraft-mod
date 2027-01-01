package dev.kilabor.play;

import java.util.Map;

/** What somebody is doing, in words. */
final class Words {
	private static final Map<String, String> ALL = Map.ofEntries(
		Map.entry("dragon", "kämpft gegen den Enderdrachen"),
		Map.entry("frame", "gießt das Portal"),
		Map.entry("trade", "tauscht mit Piglins"),
		Map.entry("roast", "brät Fleisch"),
		Map.entry("boat", "baut ein Boot"),
		Map.entry("beds", "besorgt Betten"),
		Map.entry("sail", "fährt Boot"),
		Map.entry("golem", "kämpft gegen einen Eisengolem"),
		Map.entry("away", "gestorben, kommt gleich wieder"),
		Map.entry("bastion", "auf dem Weg zur Bastion"),
		Map.entry("gold", "baut Goldblöcke ab"),
		Map.entry("back", "zieht sich zurück"),
		Map.entry("blaze", "jagt Lohen für Ruten"),
		Map.entry("blind", "auf dem Heimweg"),
		Map.entry("cage", "belagert den Lohen-Käfig"),
		Map.entry("chest", "räumt eine Kiste aus"),
		Map.entry("cobble", "baut Stein ab"),
		Map.entry("company", "läuft zum Teamkollegen"),
		Map.entry("diamond", "sucht Diamanten"),
		Map.entry("down", "auf dem Weg nach unten"),
		Map.entry("eye", "wirft ein Enderauge"),
		Map.entry("eyes", "baut Enderaugen"),
		Map.entry("fight", "kämpft"),
		Map.entry("flint", "sucht Feuerstein"),
		Map.entry("follow", "folgt dem Enderauge"),
		Map.entry("food", "holt was zu essen"),
		Map.entry("fortress", "auf dem Weg zur Festung"),
		Map.entry("frames", "setzt Augen ins Portal"),
		Map.entry("gear", "baut Ausrüstung"),
		Map.entry("grave", "holt seine Sachen zurück"),
		Map.entry("hunt", "jagt"),
		Map.entry("iron", "sucht Eisen"),
		Map.entry("island", "auf dem Weg zum Drachen"),
		Map.entry("lava", "holt Lava"),
		Map.entry("loot", "sammelt auf"),
		Map.entry("measure", "peilt das Enderauge an"),
		Map.entry("obsidian", "baut das Portal"),
		Map.entry("oven", "wartet auf den Ofen"),
		Map.entry("portal", "sucht das Portal"),
		Map.entry("prowl", "schleicht herum"),
		Map.entry("reel", "sammelt seine Brücke ein"),
		Map.entry("rest", "erholt sich"),
		Map.entry("room", "sucht den Portalraum"),
		Map.entry("rooms", "sucht den Portalraum"),
		Map.entry("rubble", "sammelt Blöcke"),
		Map.entry("run", "orientiert sich"),
		Map.entry("search", "erkundet die Gegend"),
		Map.entry("sheep", "schert ein Schaf"),
		Map.entry("shore", "schwimmt ans Ufer"),
		Map.entry("stronghold", "auf dem Weg zum Stronghold"),
		Map.entry("tall", "jagt Endermen für Perlen"),
		Map.entry("tools", "baut Werkzeug"),
		Map.entry("up", "klettert nach oben"),
		Map.entry("village", "auf dem Weg ins Dorf"),
		Map.entry("wait", "wartet"),
		Map.entry("warped", "auf dem Weg zu den Endermen"),
		Map.entry("water", "holt Wasser"),
		Map.entry("wood", "hackt Holz"));

	private Words() {
	}

	static String of(String state) {
		return ALL.getOrDefault(state, "überlegt kurz");
	}

	/** What he does with his hands matters more than where he wants to go. */
	static String of(String state, String hands, String foe) {
		return switch (hands) {
			case "silly" -> "weiß gerade nicht, was zu tun ist";
			case "eat" -> "isst etwas";
			case "hide" -> "versteckt sich und heilt";
			case "bridge", "god" -> "baut eine Brücke";
			case "fight", "brawl" -> foe == null ? of(state) : "kämpft gegen " + foe;
			default -> of(state);
		};
	}
}
