package dev.kilabor.sim;

/** Exercises of the movement academy. */
public enum Task {
	RUN("Gelände", "leather_boots", "Über Hügel, Mauern und Wasser zum Ziel laufen"),
	JUMP("Parkour", "rabbit_foot", "Von Plattform zu Plattform über dem Abgrund springen"),
	BRIDGE("Brückenbau", "scaffolding", "Eine Brücke über die Leere bauen, je schneller desto besser"),
	MLG("MLG-Wassereimer", "water_bucket", "Einen tiefen Fall mit dem Wassereimer überleben"),
	CLUTCH("Clutch", "cobblestone", "Nach einem Stoß über die Kante noch einen Block setzen"),
	TOWER("Hochbauen", "ladder", "Springen und unter sich Blöcke setzen");

	public static final int COUNT = 6;
	public final String title, icon, desc;

	Task(String title, String icon, String desc) {
		this.title = title;
		this.icon = icon;
		this.desc = desc;
	}
}
