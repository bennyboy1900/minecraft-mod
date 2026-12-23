package dev.lockout.quiz;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;

/**
 * What comes up from below to go with an answer. Written as one word and its details: "item:diamond", "mob:cow",
 * "block:tnt", "ruler:enderman" (with a measuring wall behind it), "jar:diamond:137" (that many in a glass),
 * "herd:chicken:14", "tower:stone:9", "house".
 */
public final class Demo {
	private Demo() {
	}

	/** Puts it on the platform. The client draws the scale of a ruler itself. */
	public static void put(Show show, String spec) {
		if (spec.isEmpty()) return;
		String[] p = spec.split(":");
		Props props = show.props;
		switch (p[0]) {
			case "item" -> {
				Entity item = props.item(p[1], 0, 1.7, 0, 2.2);
				props.spin(item, 2);
				props.block("smooth_quartz", 0, 0, 0, 1.4, 0.3, 1.4);
				props.block("gold_block", 0, 0.3, 0, 1.1, 0.08, 1.1);
			}
			case "block" -> props.spin(props.block(p[1], 0, 0.4, 0, 2.2, 2.2, 2.2), 1);
			case "mob", "ruler" -> mob(show, p[1], 0);
			case "herd" -> {
				int count = Integer.parseInt(p[2]);
				EntityType<? extends Mob> type = Props.mobType(p[1]);
				for (int i = 0; i < count; i++) {
					double a = i * 2.39996, r = 3.6 * Math.sqrt((i + 0.5) / count);
					props.mob(type, Math.sin(a) * r, 0, Math.cos(a) * r, show.random.nextInt(360));
				}
			}
			case "jar" -> jar(show, p[1], Integer.parseInt(p[2]));
			case "tower" -> {
				int height = Integer.parseInt(p[2]);
				for (int i = 0; i < height; i++) props.block(p[1], 0, i * 0.9, 0, 0.9, 0.9, 0.9);
			}
			default -> {
			}
		}
	}

	/** The height a measuring wall should show for this, in blocks, or 0 for none. */
	public static double ruler(String spec) {
		String[] p = spec.split(":");
		return p[0].equals("ruler") ? Props.type(p[1]).getHeight() : p[0].equals("tower") ? Integer.parseInt(p[2]) * 0.9 : 0;
	}

	/** Large ones are not made smaller: that is what the shaft is for. */
	private static void mob(Show show, String id, double x) {
		Mob mob = show.props.mob(Props.mobType(id), x, 0, 0, 0);
		if (mob instanceof net.minecraft.world.entity.monster.cubemob.Slime slime) slime.setSize(2, true);
	}

	/** Items in a glass container, thrown in layers. */
	private static void jar(Show show, String item, int count) {
		Props props = show.props;
		props.block("smooth_quartz", 0, 0, 0, 3.4, 0.25, 3.4);
		for (int side = 0; side < 4; side++) {
			double a = side * Math.PI / 2;
			boolean along = side % 2 == 0;
			props.block("glass", Math.sin(a) * 1.5, 0.25, Math.cos(a) * 1.5, along ? 3 : 0.06, 3, along ? 0.06 : 3);
		}
		java.util.Random random = new java.util.Random(count);
		int layer = 42;
		for (int i = 0; i < count; i++) {
			props.item(item, random.nextDouble() * 2.6 - 1.3, 0.4 + (i / layer) * 0.32 + random.nextDouble() * 0.25, random.nextDouble() * 2.6 - 1.3, 0.55);
		}
	}
}
