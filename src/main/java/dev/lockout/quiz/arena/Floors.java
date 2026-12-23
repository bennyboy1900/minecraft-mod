package dev.lockout.quiz.arena;

import dev.lockout.Sounds;
import dev.lockout.quiz.Candidate;
import dev.lockout.quiz.Facts;
import dev.lockout.quiz.Props;
import dev.lockout.quiz.Site;
import dev.lockout.quiz.Stagecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Games in which one cannot trust the ground. */
final class Floors {
	private Floors() {
	}

	/** A round shaft with something glowing at its end. */
	private static void shaft(Site s, double radius, String wall, String bottom) {
		s.slices((int) -radius - 1, (int) radius + 1, x -> {
			for (int z = (int) -radius - 1; z <= radius + 1; z++) {
				double d = Math.hypot(x, z);
				if (d > radius + 1) continue;
				for (int y = -27; y <= -1; y++) s.set(x, y, z, d > radius ? wall : "air");
				s.set(x, -28, z, bottom);
			}
		});
	}

	/** Several layers over an abyss. Whoever is still up gets a point every second. */
	private abstract static class Layers extends Game {
		@Override
		public int length() {
			return 20 * 75;
		}

		@Override
		public int par() {
			return 55;
		}

		@Override
		protected double floor() {
			return -20;
		}

		@Override
		protected void onDown(Candidate c, ServerPlayer p) {
			c.count("falls", 1);
			add(c, -5);
			back(c, 40);
			show.crowd("gasp", 0.5);
		}

		@Override
		protected void run() {
			clock();
		}
	}

	static final class Spleef extends Layers {
		@Override
		public Stagecraft set() {
			return Sets.of("rink", "spleef", s -> {
				shaft(s, 14, "packed_ice*3 blue_ice", "sea_lantern verdant_froglight");
				for (int k = 0; k < 3; k++) Sets.disc(s, 14, -1 - k * 6, k == 0 ? "snow_block" : k == 1 ? "snow_block*4 clay" : "snow_block*3 clay");
			});
		}

		@Override
		protected Vec3 spawn(int index, int count) {
			return circle(index, count, 11, 0);
		}

		@Override
		protected void equip(Candidate c, ServerPlayer p) {
			give(p, "diamond_shovel{efficiency:5} snowball*16");
		}

		@Override
		public GameType type() {
			return GameType.SURVIVAL;
		}

		@Override
		public boolean onBreak(Candidate c, ServerPlayer p, BlockPos pos, BlockState state) {
			BlockPos l = local(pos);
			return l.getY() < 0 && Math.hypot(l.getX(), l.getZ()) <= 14.3;
		}

		@Override
		protected void run() {
			super.run();
			sweepItems();
			// The rink gets smaller, so that it does end.
			if (age % 100 == 0) {
				double r = 14.5 - age / 160.0;
				for (int k = 0; k < 3; k++) {
					int y = -1 - k * 6;
					site.ring(0, 0, Math.max(3, r - 0.8), 15, (x, z) -> {
						if (Math.hypot(x, z) <= 14.3 && !site.air(x, y, z)) site.set(x, y, z, "air");
					});
				}
				noise(0, 0, 0, "block.snow.break", 1.5, 0.6);
			}
			// A lone player needs somebody who digs as well.
			if (players.size() == 1 && age % 5 == 0) {
				ServerPlayer p = body(players.getFirst());
				Vec3 me = local(p.position());
				int y = me.y > -2 ? -1 : me.y > -8 ? -7 : -13;
				for (int i = 0; i < 2; i++) site.set((int) Math.round(me.x + random.nextInt(9) - 4), y, (int) Math.round(me.z + random.nextInt(9) - 4), "air");
			}
		}
	}

	static final class TntRun extends Layers {
		private final Map<BlockPos, Integer> gone = new HashMap<>();
		private static final int[] LEVELS = {4, -4, -12};

		@Override
		public Stagecraft set() {
			return Sets.of("factory", "tntrun", s -> {
				shaft(s, 14, "deepslate_bricks weathered_copper", "magma_block shroomlight");
				for (int k = 0; k < 3; k++) {
					Sets.disc(s, 13.5, LEVELS[k], new String[] {"cut_red_sandstone*3 orange_terracotta", "cut_sandstone*3 yellow_terracotta", "stone*3 gray_terracotta"}[k]);
				}
			});
		}

		@Override
		protected Vec3 spawn(int index, int count) {
			return circle(index, count, 10, 5);
		}

		@Override
		protected void run() {
			super.run();
			for (Candidate c : alive()) {
				ServerPlayer p = body(c);
				if (!p.onGround() || isSafe(c)) continue;
				for (double dx = -0.3; dx <= 0.3; dx += 0.6) for (double dz = -0.3; dz <= 0.3; dz += 0.6) {
					BlockPos under = BlockPos.containing(p.getX() + dx, p.getY() - 0.3, p.getZ() + dz);
					BlockPos l = local(under);
					if (Math.hypot(l.getX(), l.getZ()) < 13.8 && !level.getBlockState(under).isAir()) gone.putIfAbsent(l, age + 9);
				}
			}
			gone.entrySet().removeIf(e -> {
				if (e.getValue() > age) return false;
				BlockPos l = e.getKey();
				site.set(l.getX(), l.getY(), l.getZ(), "air");
				if (random.nextInt(3) == 0) noise(l.getX(), l.getY(), l.getZ(), "block.sand.break", 0.5, 1);
				return true;
			});
		}
	}

	static final class BlockParty extends Game {
		private static final String[] TILES = {"red_glazed_terracotta", "lime_concrete", "light_blue_glazed_terracotta", "yellow_concrete", "purple_wool", "white_glazed_terracotta", "orange_concrete", "black_glazed_terracotta"};
		private final String[] tiles = new String[64];
		private String wanted = "";
		private int phase, next, turn;

		@Override
		public Stagecraft set() {
			return Sets.of("disco", "floor", s -> {
				shaft(s, 18, "black_concrete purple_concrete", "pearlescent_froglight");
				s.step(() -> s.box(-12, -1, -12, 11, -1, 11, "purple_wool"));
			});
		}

		@Override
		public int length() {
			return 20 * 80;
		}

		@Override
		public int par() {
			return 22;
		}

		@Override
		protected Vec3 spawn(int index, int count) {
			return circle(index, count, count == 1 ? 0 : 5, 0);
		}

		@Override
		protected double floor() {
			return -10;
		}

		@Override
		protected void begin() {
			lay();
		}

		private void lay() {
			for (int i = 0; i < 64; i++) tiles[i] = TILES[random.nextInt(TILES.length)];
			paint(null);
		}

		private void paint(String only) {
			for (int i = 0; i < 64; i++) {
				int x = -12 + i % 8 * 3, z = -12 + i / 8 * 3;
				site.box(x, -1, z, x + 2, -1, z + 2, only == null || only.equals(tiles[i]) ? tiles[i] : "air");
			}
		}

		@Override
		protected void run() {
			if (age < next) {
				if (phase == 1 && (next - age) % 10 == 0) noise(0, 2, 0, "block.note_block.hat", 1, 1.2);
				return;
			}
			switch (phase) {
				case 0 -> {
					wanted = tiles[random.nextInt(64)];
					next = age + Math.max(26, 84 - turn * 6);
					phase = 1;
					popAll(Facts.name(wanted), 0xFFC83D);
				}
				case 1 -> {
					paint(wanted);
					noise(0, 0, 0, "block.beacon.deactivate", 1.4, 1.5);
					next = age + 44;
					phase = 2;
				}
				default -> {
					for (Candidate c : alive()) if (local(body(c).position()).y > -1.5) add(c, 2);
					turn++;
					lay();
					wanted = "";
					next = age + 24;
					phase = 0;
				}
			}
			show.dirty();
		}

		@Override
		protected void onDown(Candidate c, ServerPlayer p) {
			c.count("falls", 1);
			back(c, Math.max(20, next - age + 10));
		}

		@Override
		protected String goal(Candidate c) {
			return wanted.isEmpty() ? "Tanzen!" : "Auf: " + Facts.name(wanted);
		}

		@Override
		protected List<String> goalIcons(Candidate c) {
			return wanted.isEmpty() ? List.of() : List.of(wanted);
		}
	}

	static final class Lava extends Game {
		/** x, z, width, depth, height and block of the furniture. */
		private record Piece(int x, int z, int w, int d, int h, String block) {
		}

		private static final List<Piece> PIECES = List.of(new Piece(-3, -3, 5, 5, 2, "dark_oak_planks"), new Piece(-12, -9, 5, 3, 1, "blue_wool"), new Piece(6, -10, 4, 4, 1, "white_wool"),
				new Piece(-12, 4, 3, 5, 1, "green_wool"), new Piece(8, 3, 4, 3, 2, "spruce_planks"), new Piece(-2, 9, 5, 3, 1, "purple_wool"), new Piece(-3, -12, 4, 3, 2, "bookshelf"),
				new Piece(4, 7, 2, 2, 1, "yellow_wool"), new Piece(-7, -2, 2, 2, 1, "orange_wool"), new Piece(5, -3, 2, 2, 1, "lime_wool"), new Piece(-7, 9, 2, 2, 1, "pink_wool"), new Piece(12, -5, 2, 3, 1, "cyan_wool"));
		private final List<Piece> left = new ArrayList<>(PIECES);
		private int phase, next = 60, wave;

		@Override
		public Stagecraft set() {
			return Sets.of("parlour", "lava", s -> s.step(() -> {
				for (Piece p : PIECES) {
					s.box(p.x, 0, p.z, p.x + p.w - 1, p.h - 1, p.z + p.d - 1, p.block);
					if (p.h > 1) for (int i = 0; i < p.w; i++) s.set(p.x + i, 0, p.z + p.d, "oak_stairs[facing=north]");
				}
			}));
		}

		@Override
		public int length() {
			return 20 * 85;
		}

		@Override
		public int par() {
			return 20;
		}

		@Override
		protected Vec3 spawn(int index, int count) {
			return circle(index, count, 7, 0.1).add(0, count == 1 ? 2 : 0, 0);
		}

		private void floor(String block) {
			site.disc(0, 0, 15.4, (x, z) -> site.set(x, -1, z, block.isEmpty() ? Math.hypot(x, z) > 13 ? "yellow_wool" : "red_wool*4 orange_wool" : block));
		}

		@Override
		protected void run() {
			fence(15);
			for (Candidate c : alive()) {
				ServerPlayer p = body(c);
				if (phase == 2 && !isSafe(c) && local(p.position()).y < 0.6 && p.onGround() || p.isInLava()) {
					add(c, -2);
					back(c, Math.max(20, next - age + 5));
					feet(c, "entity.generic.burn", 1);
				}
			}
			if (age < next) return;
			switch (phase) {
				case 0 -> {
					popAll("Lava!", 0xFF5A2E);
					show.cue(Sounds.QZ_NOPE);
					phase = 1;
					next = age + Math.max(34, 74 - wave * 5);
					floor("orange_concrete");
				}
				case 1 -> {
					floor("magma_block");
					site.disc(0, 0, 15.4, (x, z) -> {
						if (site.air(x, 0, z)) site.set(x, 0, z, "lava[level=6]");
					});
					noise(0, 0, 0, "block.lava.pop", 2, 0.6);
					phase = 2;
					next = age + 70;
				}
				default -> {
					for (Candidate c : alive()) add(c, 3);
					site.disc(0, 0, 16, (x, z) -> {
						if (site.get(x, 0, z).is(Blocks.LAVA)) site.set(x, 0, z, "air");
					});
					floor("");
					wave++;
					if (left.size() > Math.max(2, players.size() / 2 + 1)) {
						Piece p = left.remove(random.nextInt(left.size()));
						site.box(p.x, 0, p.z, p.x + p.w - 1, p.h - 1, p.z + p.d, "air");
						Props.puff(level, ParticleTypes.POOF, at(p.x + p.w / 2.0, 0.5, p.z + p.d / 2.0), 40, 1, 0.05);
					}
					phase = 0;
					next = age + 50;
				}
			}
			show.dirty();
		}

		@Override
		protected String goal(Candidate c) {
			return phase == 0 ? "Durchatmen" : "Rauf auf die Möbel!";
		}
	}

	static final class Chairs extends Game {
		private final Set<BlockPos> seats = new HashSet<>();
		private int next = 100, phase;

		@Override
		public Stagecraft set() {
			return Sets.of("ballroom", "chairs", s -> Sets.disc(s, 13, -1, "red_wool*5 red_concrete"));
		}

		@Override
		public int length() {
			return 20 * 80;
		}

		@Override
		public int par() {
			return 21;
		}

		@Override
		protected Vec3 spawn(int index, int count) {
			return circle(index, count, 9, 0);
		}

		@Override
		protected void run() {
			fence(14);
			if (phase == 1) {
				// One each. Whoever stands there first keeps it.
				seats.removeIf(b -> {
					for (Candidate c : alive()) if (!sitting.contains(c)) {
						Vec3 me = local(body(c).position());
						if (Math.abs(me.x - b.getX()) < 0.95 && Math.abs(me.z - b.getZ()) < 0.95 && me.y < 1) {
							sitting.add(c);
							add(c, 3);
							site.box(b.getX(), -1, b.getZ(), b.getX(), -1, b.getZ(), "lime_concrete");
							noise(b.getX(), 0, b.getZ(), "block.note_block.pling", 1, 1.4);
							return true;
						}
					}
					return false;
				});
			} else if (age % 20 == 0) {
				// Standing still while the music plays is not dancing.
				for (Candidate c : alive()) {
					Vec3 me = body(c).position();
					Vec3 old = last.put(c, me);
					if (old != null && old.distanceToSqr(me) < 0.5) note(c, "Nicht stehen bleiben!");
					else note(c, "");
				}
			}
			if (age < next && !(phase == 1 && seats.isEmpty())) return;
			if (phase == 0) {
				show.music("silence");
				show.light("dark", 0.5);
				sitting.clear();
				int count = players.size() == 1 ? 1 : Math.max(1, players.size() - 1 - (age > 900 && players.size() > 3 ? 1 : 0));
				while (seats.size() < count) {
					Vec3 p = circle(random.nextDouble() * 6.28, 3 + random.nextDouble() * 9, 0);
					seats.add(new BlockPos((int) p.x, -1, (int) p.z));
				}
				for (BlockPos b : seats) {
					site.set(b.getX(), -1, b.getZ(), "gold_block");
					Props.puff(level, ParticleTypes.END_ROD, at(b.getX(), 1, b.getZ()), 14, 0.2, 0.05);
				}
				popAll("Hinsetzen!", 0xFFC83D);
				phase = 1;
				next = age + (players.size() == 1 ? Math.max(24, 70 - age / 30) : 90);
			} else {
				site.disc(0, 0, 13, (x, z) -> site.set(x, -1, z, "red_wool*5 red_concrete"));
				seats.clear();
				show.music("fast");
				show.light("violet", 0.9);
				phase = 0;
				next = age + 60 + random.nextInt(90);
			}
			show.dirty();
		}

		private final Set<Candidate> sitting = new HashSet<>();
		private final Map<Candidate, Vec3> last = new HashMap<>();

		@Override
		protected String goal(Candidate c) {
			return phase == 0 ? "Laufen, solange die Musik spielt" : sitting.contains(c) ? "Du sitzt" : "Such dir ein goldenes Feld!";
		}

		@Override
		public void start() {
			super.start();
			show.music("fast");
		}
	}

}
