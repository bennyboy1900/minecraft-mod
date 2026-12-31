package dev.kilabor.lab;

/** Ways to practise fighting. The order is written into files, new ones only at the end. */
public enum Drill {
	RULES("Sparring", "wooden_sword", "Gegner mit einfachen Regeln. Gegen sie wird gemessen, wie gut ein Kit sitzt.", 2),
	LEAGUE("Liga", "golden_helmet", "Kämpfe gegen alte Generationen. Wer öfter gewinnt, kommt öfter dran.", 2),
	HUNT("Jäger", "spyglass", "Eigene Bots suchen nur nach Schwächen und kommen dann als Gegner in die Liga.", 2),
	TUTOR("Lehrmeister", "enchanted_book", "Kämpfe gegen einen Meister in Mace, Speer und TNT-Lore, der die Tricks beherrscht.", 0),
	TECHNIQUE("Technik", "wind_charge", "Der Kampf beginnt mitten im Trick, zum Beispiel hoch in der Luft mit der Mace.", 2),
	ENDGAME("Endspiel", "totem_of_undying", "Beide haben kaum noch Leben. Lernt, einen Kampf sicher zu beenden.", 2),
	HANDICAP("Handicap", "iron_chestplate", "Einer startet mit halbem Leben. Lernt Verteidigung und Aufholen.", 0),
	VERSUS("Kit gegen Kit", "shield", "Beide haben verschiedene Kits, etwa Mace gegen TNT-Lore.", 0);

	public static final int COUNT = values().length;
	public final String title, icon, desc;
	/**
	 * From 0 to 3, as long as nobody changes it. Measured from the same start: a group with this mix wins 71 %
	 * against one that was trained longer the way it was done before. With some of the others as well it was a little
	 * weaker in an even fight, so those are for whoever wants to prepare for something special.
	 */
	public final int usual;

	Drill(String title, String icon, String desc, int usual) {
		this.title = title;
		this.icon = icon;
		this.desc = desc;
		this.usual = usual;
	}
}
