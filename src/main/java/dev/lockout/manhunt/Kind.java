package dev.lockout.manhunt;

import dev.lockout.events.Faces;
import net.minecraft.world.item.component.ResolvableProfile;

/** The public order office and its people. Each one plays by the same rules, but wants something else first. */
enum Kind {
	/** The speed camera: a stone sword is enough, off he goes. */
	BLITZER("blitzer", 0, 24, 1, 20 * 150, 0.95),
	/** The ticket inspector: a full set of iron, then he is on duty. */
	KONTROLLEUR("kontrolleur", 1, 32, 4, 20 * 420, 0.85),
	/** The caretaker: pockets full of stone, walls himself in, builds over everything. */
	HAUSMEISTER("hausmeister", 1, 96, 3, 20 * 330, 1),
	/** The tax office: takes what it finds, comes late and well equipped. */
	FINANZAMT("finanzamt", 2, 32, 4, 20 * 660, 0.8),
	/** The inspection: careful, shield first, eats in time. */
	TUEV("tuev", 1, 48, 6, 20 * 420, 0.9),
	/** The trainee: means well. */
	PRAKTIKANT("praktikant", 0, 16, 0, 20 * 120, 1.7);

	final String id;
	/** How far he wants to get before he goes hunting for good: 0 stone, 1 iron, 2 diamonds. */
	final int wants;
	final int blocks;
	final int meals;
	/** After so many ticks he goes, ready or not. */
	final int patience;
	final double clumsy;
	final ResolvableProfile face;

	Kind(String id, int wants, int blocks, int meals, int patience, double clumsy) {
		this.id = id;
		this.wants = wants;
		this.blocks = blocks;
		this.meals = meals;
		this.patience = patience;
		this.clumsy = clumsy;
		face = Faces.skin("amt_" + id);
	}

	static Kind of(String id) {
		for (Kind k : values()) if (k.id.equals(id)) return k;
		return BLITZER;
	}
}
