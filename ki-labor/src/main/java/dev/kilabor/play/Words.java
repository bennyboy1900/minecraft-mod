package dev.kilabor.play;

import java.util.Map;

/** What somebody is doing, in words. */
final class Words {
	private static final Map<String, String> ALL = Map.ofEntries(
		Map.entry("golem", "kämpft gegen einen Eisengolem"),
		Map.entry("away", "gestorben, kommt gleich wieder"),
		Map.entry("back", "zieht sich zurück"),
		Map.entry("blaze", "jagt Lohen"),
		Map.entry("blind", "auf dem Heimweg"),
		Map.entry("cage", "knackt einen Käfig"),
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
		Map.entry("run", "rennt"),
		Map.entry("search", "schaut sich um"),
		Map.entry("sheep", "schert ein Schaf"),
		Map.entry("shore", "schwimmt ans Ufer"),
		Map.entry("stronghold", "auf dem Weg zum Stronghold"),
		Map.entry("tall", "jagt Endermen"),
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
		return ALL.getOrDefault(state, "schaut sich um");
	}
}
