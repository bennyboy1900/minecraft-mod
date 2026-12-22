package dev.lockout.world;

import net.minecraft.server.level.ServerLevel;

/** The auction hall: a round stage with a podium, a half circle for the desks, stands and a ring shaped light rig. */
final class ArenaBuilder {
	private static final int RADIUS = 27;
	private static final String DARK = "polished_deepslate";
	private static final String TILES = "deepslate_tiles";
	private static final String GOLD = "gold_block";
	private static final String LIGHT = "ochre_froglight";
	private final Painter p;

	private ArenaBuilder(ServerLevel level) {
		p = new Painter(level, Stage.ARENA);
	}

	static void build(ServerLevel level) {
		ArenaBuilder b = new ArenaBuilder(level);
		b.shell();
		b.floor();
		b.podium();
		b.stands();
		b.ceiling();
	}

	private void shell() {
		p.columns(RADIUS + 3, -2, 20, Painter.ring(0, RADIUS + 2.6), "air");
		p.columns(RADIUS + 3, -2, 20, Painter.ring(RADIUS, RADIUS + 2.6), "polished_blackstone_bricks");
		p.columns(RADIUS + 3, -2, -1, Painter.ring(0, RADIUS + 2.6), "deepslate_bricks");
		p.columns(RADIUS + 3, 20, 21, Painter.ring(0, RADIUS + 2.6), "black_concrete");
		// Vertical light seams every 15 degrees.
		for (int a = 0; a < 360; a += 15) {
			int x = (int) Math.round(Math.sin(Math.toRadians(a)) * (RADIUS + 0.4));
			int z = (int) Math.round(Math.cos(Math.toRadians(a)) * (RADIUS + 0.4));
			p.box(x, 6, z, x, 17, z, a % 45 == 0 ? "quartz_pillar" : DARK);
			p.set(x, 12, z, LIGHT);
		}
	}

	private void floor() {
		p.columns(RADIUS, 0, 0, Painter.ring(0, RADIUS), TILES);
		p.columns(RADIUS, 0, 0, Painter.ring(16.5, 17.5), GOLD);
		p.columns(RADIUS, 0, 0, Painter.ring(9.5, 16.5), "black_concrete");
		p.columns(RADIUS, 0, 0, Painter.ring(9, 9.9), "smooth_quartz");
		p.columns(RADIUS, 0, 0, Painter.ring(5.5, 9), "polished_blackstone");
		// Fixed light spokes in the free northern half. The client draws the coloured lines to the desks.
		for (int a = 120; a <= 240; a += 20) {
			for (int r = 10; r < 17; r += 2) {
				p.set((int) Math.round(Math.sin(Math.toRadians(a)) * r), 0, (int) Math.round(Math.cos(Math.toRadians(a)) * r), LIGHT);
			}
		}
	}

	private void podium() {
		p.columns(6, 0, 0, Painter.ring(0, 5.5), GOLD);
		p.columns(6, 0, 0, Painter.ring(0, 4.6), LIGHT);
		p.columns(6, 1, 1, Painter.ring(0, 4.6), "smooth_quartz_slab[type=bottom]");
		p.columns(6, 1, 1, Painter.ring(0, 3.7), "smooth_quartz");
		p.columns(6, 1, 1, Painter.ring(0, 2.6), "black_concrete");
		p.columns(6, 1, 1, Painter.ring(0, 1.2), "sea_lantern");
	}

	private void stands() {
		// Three steps of audience seats, open towards the north where the camera flies in.
		for (int step = 0; step < 3; step++) {
			double inner = 19 + step * 2.6;
			int height = step + 1;
			for (int x = -RADIUS; x <= RADIUS; x++) {
				for (int z = -RADIUS; z <= RADIUS; z++) {
					double d = Math.sqrt(x * x + z * z);
					double angle = Math.toDegrees(Math.atan2(x, -z));
					if (d < inner || d >= RADIUS || Math.abs(angle) < 24) continue;
					p.box(x, 1, z, x, height, z, DARK);
					if (d < inner + 0.9) p.set(x, height, z, step % 2 == 0 ? "chiseled_deepslate" : "polished_blackstone_bricks");
					if (d < inner + 0.9 && Math.floorMod((int) Math.round(angle), 18) < 3) p.set(x, height, z, LIGHT);
				}
			}
		}
	}

	private void ceiling() {
		p.columns(RADIUS, 19, 19, Painter.ring(20, RADIUS), DARK);
		p.columns(RADIUS, 18, 18, Painter.ring(24, RADIUS), "deepslate_bricks");
		p.columns(RADIUS, 17, 17, Painter.ring(9.5, 11), "polished_blackstone");
		p.columns(RADIUS, 16, 16, Painter.ring(9.5, 10.4), GOLD);
		for (int a = 0; a < 360; a += 30) {
			int x = (int) Math.round(Math.sin(Math.toRadians(a)) * 10);
			int z = (int) Math.round(Math.cos(Math.toRadians(a)) * 10);
			p.set(x, 16, z, LIGHT);
			p.box(x, 18, z, x, 19, z, "iron_chain[axis=y]");
		}
		p.columns(RADIUS, 19, 19, Painter.ring(0, 5), DARK);
		p.columns(RADIUS, 18, 18, Painter.ring(0, 3), "sea_lantern");
		p.columns(RADIUS, 17, 17, Painter.ring(0, 3), "white_stained_glass");
		p.columns(RADIUS, 17, 18, Painter.ring(3, 4), GOLD);
	}
}
