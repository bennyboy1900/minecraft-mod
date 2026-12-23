package dev.lockout.pillars;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** The other half of the maps. */
final class Sights {
	private static final int TOP = Arena.TOP;

	private Sights() {
	}

	/** Nothing but pillars, sky and a long way down. */
	static final class Classic extends ArenaMap {
		private static final String[][] LOOKS = {
				{"smooth_stone", "stone_bricks*4 cracked_stone_bricks andesite", "deepslate_bricks*3 cobbled_deepslate"},
				{"polished_andesite", "stone_bricks*3 andesite*2 mossy_stone_bricks", "deepslate_tiles*2 deepslate_bricks"},
				{"smooth_stone", "stone_bricks*3 stone*2 cobblestone", "cobbled_deepslate*2 deepslate_bricks"}};

		@Override
		public double core() {
			return 5;
		}

		@Override
		public String layout() {
			return "ring";
		}

		@Override
		public void build() {
			int[] span = a.span();
			a.pillars((i, x, z, dx, dz) -> {
				String[] look = LOOKS[i % 3];
				boolean edge = a.width > 2 && (dx == span[0] || dx == span[1]) && (dz == span[0] || dz == span[1]);
				for (int y = a.bottom(); y <= TOP; y++) {
					int up = y - a.bottom();
					a.mix(x + dx, y, z + dz, y == TOP ? look[0] : up == a.height - 1 ? "chiseled_stone_bricks" : edge && up % 8 == 5 ? "polished_deepslate" : up < a.height * 0.4 + a.hash(x + dx, 0, z + dz) * 5 ? look[2] : look[1]);
				}
				// The foot breaks off into nothing.
				int hang = 3 + (int) (a.hash(x + dx, 5, z + dz) * 6);
				for (int k = 1; k <= hang; k++) a.mix(x + dx, a.bottom() - k, z + dz, "cobbled_deepslate*2 deepslate tuff");
			});
			a.step(() -> {
				// The island everybody wants to get to.
				int y = TOP + 1;
				a.island(0, y, 0, 4.6, 9, "stone_bricks*3 andesite", "stone*3 andesite cobblestone tuff");
				a.disc(0, 0, 4.2, (x, z) -> {
					double d = Math.hypot(x, z);
					a.mix(x, y, z, d > 3.4 ? "polished_andesite" : d < 1.2 ? "chiseled_stone_bricks" : "stone_bricks*4 cracked_stone_bricks mossy_stone_bricks");
					for (int k = 1; k < 6; k++) a.set(x, y + k, z, "air");
				});
				int[][] corners = {{2, 2}, {-2, 2}, {-2, -2}, {2, -2}};
				for (int i = 0; i < 4; i++) {
					chest(corners[i][0], y + 1, corners[i][1], i == 0 ? 2 : 1);
					a.set(corners[i][0] * 3 / 2, y + 1, 0, "stone_brick_wall");
				}
				a.set(3, y + 2, 0, "lantern");
				a.set(-3, y + 2, 0, "lantern");
				hub(0, y + 1, 0);
			});
			// Pillars of rounds long ago, some of them already broken.
			a.around(22, 0, 46, (x, z) -> {
				int top = TOP - 34 + a.random.nextInt(48), h = 22 + a.random.nextInt(30), w = 1 + a.random.nextInt(2);
				boolean broken = a.random.nextInt(3) == 0;
				for (int y = top - h; y <= top; y++) for (int dx = 0; dx <= w; dx++) for (int dz = 0; dz <= w; dz++) {
					if (y - (top - h) < a.hash(x + dx, 3, z + dz) * 7) continue;
					if (broken && y > top - 9 && y < top - 6) continue;
					if (broken && y >= top - 2 && a.hash(x + dx, y, z + dz) > 0.5) continue;
					a.mix(x + dx + (broken && y > top - 7 ? 1 : 0), y, z + dz, "stone_bricks*3 cracked_stone_bricks andesite deepslate_bricks");
				}
			});
		}

		/** The pillars get shorter lives: their feet break away, the tops lose their edges. */
		@Override
		public void sudden(int since) {
			erode(this, since, 10);
		}
	}

	/** Bites single blocks out of the upper part of the pillars. */
	static void erode(ArenaMap map, int since, int every) {
		if (since < 200 || since % every != 0) return;
		BlockPos pad = map.a.pads.get(map.round.random().nextInt(map.a.pads.size()));
		int r = map.a.width / 2 + 2;
		for (int tries = 0; tries < 12; tries++) {
			BlockPos pos = pad.offset(map.round.random().nextInt(r * 2 + 1) - r, -1 - map.round.random().nextInt(4), map.round.random().nextInt(r * 2 + 1) - r);
			if (!map.kit().solid(pos) || !map.kit().soft(pos)) continue;
			map.kit().particles(ParticleTypes.WHITE_SMOKE, Vec3.atCenterOf(pos), 6, 0.4, 0.02);
			map.round.toys().later(24, () -> map.kit().loosen(pos, Vec3.ZERO));
			return;
		}
	}

	/** A strongroom on chains. Its four gates open once a minute, and they close again. */
	static final class Vault extends ArenaMap {
		private static final String WALL = "polished_deepslate*3 deepslate_tiles*3 cracked_deepslate_tiles*0.7";
		private static final int R = 5;
		private final List<BlockPos> gates = new ArrayList<>();
		private int floor;
		private int shut = -1;
		private int next = 20 * 40;

		@Override
		public boolean essential() {
			return true;
		}

		@Override
		public double core() {
			return 8;
		}

		@Override
		public String layout() {
			return "ring";
		}

		private static boolean gate(int x, int z) {
			return Math.abs(x) <= 1 && Math.abs(z) == R || Math.abs(z) <= 1 && Math.abs(x) == R;
		}

		@Override
		public void build() {
			floor = TOP + 2;
			pillars("polished_deepslate", "gold_block*0.7 chiseled_deepslate*2 polished_blackstone_bricks*2", "deepslate_bricks*4 deepslate_tiles*2 polished_blackstone", "blackstone*2 deepslate*3");
			a.step(() -> {
				a.island(0, floor - 1, 0, 7, 16, "deepslate_tiles*2 polished_blackstone_bricks", "deepslate*3 blackstone*2 tuff raw_gold_block*0.25");
				a.disc(0, 0, 7.6, (x, z) -> {
					double d = Math.hypot(x, z);
					a.mix(x, floor - 1, z, d > 7 ? "chiseled_deepslate polished_deepslate" : d > R + 0.6 ? "deepslate_tiles*4 cracked_deepslate_tiles polished_blackstone_bricks" : (x + z & 1) == 0 ? "polished_blackstone" : "smooth_quartz*2 gold_block*0.4");
					for (int k = 0; k < 14; k++) a.set(x, floor + k, z, "air");
				});
				// An octagon with a gate on four sides and a lamp in every corner.
				for (int x = -R; x <= R; x++) for (int z = -R; z <= R; z++) {
					int d = Math.max(Math.max(Math.abs(x), Math.abs(z)), (int) Math.ceil((Math.abs(x) + Math.abs(z)) / 1.45));
					if (d == R) for (int k = 0; k < 5; k++) {
						boolean door = gate(x, z) && k < 3;
						if (door) {
							a.set(x, floor + k, z, "iron_bars[" + (Math.abs(z) == R ? "east=true,west=true" : "north=true,south=true") + "]");
							gates.add(a.at(x, floor + k, z));
						} else {
							a.mix(x, floor + k, z, k == 4 ? "gold_block chiseled_deepslate*2" : k == 0 ? "polished_blackstone_bricks" : WALL);
						}
						guarded.add(a.at(x, floor + k, z));
					}
					if (d <= R) {
						a.mix(x, floor + 5, z, d == R ? "chiseled_deepslate" : d < 3 ? "polished_blackstone" : "deepslate_tiles*3 polished_deepslate");
						guarded.add(a.at(x, floor + 5, z));
						guarded.add(a.at(x, floor - 1, z));
					}
				}
				for (int[] c : new int[][] {{2, 2}, {-2, 2}, {2, -2}, {-2, -2}}) {
					a.set(c[0], floor, c[1], "chiseled_polished_blackstone");
					a.set(c[0], floor + 4, c[1], "sea_lantern");
				}
				for (int[] c : new int[][] {{0, 2}, {0, -2}, {2, 0}, {-2, 0}}) {
					a.set(c[0], floor, c[1], "gold_block");
					chest(c[0], floor + 1, c[1], 2);
				}
				a.set(0, floor, 0, "gilded_blackstone");
				a.set(0, floor + 1, 0, "dragon_head");
				hub(0, floor + 6, 0);
			});
			// Heavy chains hold it, from somewhere up there.
			for (int i = 0; i < 4; i++) {
				int cx = i < 2 ? 3 : -3, cz = i % 2 == 0 ? 3 : -3;
				a.step(() -> {
					for (int k = 0; k < 60; k++) {
						int y = floor + 6 + k, out = k / 9;
						a.add(cx + (cx > 0 ? out : -out), y, cz + (cz > 0 ? out : -out), k % 4 < 2 ? "polished_blackstone_wall" : "iron_chain[axis=y]");
					}
				});
			}
			a.around(12, 0, 34, (x, z) -> {
				// Other strongrooms, long since robbed.
				int y = TOP - 30 + a.random.nextInt(48), s = 3 + a.random.nextInt(4);
				a.island(x, y, z, s + 3, s * 2, "deepslate_tiles cobbled_deepslate", "deepslate*3 blackstone tuff");
				for (int dx = -s; dx <= s; dx++) for (int dz = -s; dz <= s; dz++) for (int k = 1; k <= s; k++) {
					boolean wall = Math.abs(dx) == s || Math.abs(dz) == s;
					if (wall && a.noise((x + dx) * 0.3, k * 0.3, (z + dz) * 0.3) < 0.18) a.mix(x + dx, y + k, z + dz, k == s ? "gold_block*0.5 chiseled_deepslate*2" : WALL);
				}
				a.set(x, y + 2, z, "sea_lantern");
			});
		}

		/** The bars sink into the ground row by row. */
		private void gates(boolean open) {
			for (int k = 0; k < 3; k++) {
				int row = open ? k : 2 - k;
				round.toys().later(k * 7, () -> {
					for (BlockPos pos : gates) {
						if (pos.getY() != floor + (open ? 2 - row : row)) continue;
						boolean along = Math.abs(pos.getZ() - Arena.Z) == R;
						a.level.setBlock(pos, open ? Blocks.AIR.defaultBlockState() : a.state("iron_bars[" + (along ? "east=true,west=true" : "north=true,south=true") + "]"), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
						kit().particles(ParticleTypes.WAX_ON, Vec3.atCenterOf(pos), 4, 0.4, 0.1);
					}
					kit().sound(a.centre(floor), SoundEvents.IRON_DOOR_OPEN, 3, 0.5F);
				});
			}
		}

		@Override
		public void tick(int now) {
			if (shut < 0) {
				if (now < next || round.sudden()) return;
				// It opens for everybody at once. The loot is new every time.
				if (now > 20 * 60) round.stock();
				gates(true);
				shut = now + 20 * 18;
				next = now + 20 * 60;
				round.announce("vault_open");
				round.match().sound(SoundEvents.VAULT_ACTIVATE, 1, 0.8F);
				return;
			}
			if (now == shut - 60) round.announce("vault_closing");
			if (now < shut) return;
			shut = -1;
			// Nobody gets locked in: whoever is still inside is thrown out through the nearest gate.
			for (LivingEntity e : round.fighters()) {
				Vec3 way = e.position().subtract(a.centre(floor));
				if (Math.max(Math.abs(way.x), Math.abs(way.z)) > R + 0.2 || e.getY() < floor - 0.5 || e.getY() > floor + 4.5) continue;
				Vec3 out = Math.abs(way.x) > Math.abs(way.z) ? new Vec3(Math.signum(way.x), 0, 0) : new Vec3(0, 0, way.z < 0 ? -1 : 1);
				Vec3 to = a.centre(floor).add(out.scale(R + 1.8));
				e.teleportTo(to.x, to.y, to.z);
				kit().launch(e, out.scale(0.2).add(0, 0.2, 0));
			}
			gates(false);
		}

		@Override
		public void sudden(int since) {
			if (since == 100) {
				guarded.clear();
				gates(true);
			}
			erode(this, since, 12);
		}
	}

	/** What is left of a city in the evening light. The best chest is where nobody looks. */
	static final class SkyRuins extends ArenaMap {
		private static final String STONE = "sandstone*2 cut_sandstone*3 smooth_sandstone*2 chiseled_sandstone*0.4 mossy_stone_bricks*0.5";
		private static final String EARTH = "stone*2 andesite dirt*2 coarse_dirt";

		@Override
		public double core() {
			return 7;
		}

		@Override
		public String layout() {
			return "star";
		}

		@Override
		public void build() {
			int[] span = a.span();
			a.pillars((i, x, z, dx, dz) -> {
				boolean corner = a.width > 2 && (dx == span[0] || dx == span[1]) && (dz == span[0] || dz == span[1]);
				for (int y = a.bottom(); y <= TOP; y++) {
					int up = TOP - y;
					a.mix(x + dx, y, z + dz, up == 0 ? "smooth_sandstone" : up == 1 ? "chiseled_sandstone" : corner && up > 3 && a.hash(x + dx, y, z + dz) > 0.75 ? "air" : up % 9 == 8 ? "smooth_sandstone" : STONE);
				}
			});
			a.pillars((i, x, z, dx, dz) -> {
				if (dx == 0 && dz == 0) a.island(x, a.bottom(), z, 3.8, 10, "grass_block moss_block", EARTH);
			});
			temple();
			a.around(15, 0, 38, (x, z) -> {
				int y = TOP - 32 + a.random.nextInt(50);
				double r = 5 + a.random.nextDouble() * 7;
				a.island(x, y, z, r, r * 1.7, "grass_block*3 moss_block", EARTH);
				if (a.random.nextInt(3) > 0) {
					int count = 2 + a.random.nextInt(3), h = 6 + a.random.nextInt(8);
					for (int c = 0; c < count; c++) column(x - 4 + c * 4, y + 1, z, h - a.random.nextInt(4));
					if (count > 2) a.box(x - 4, y + h - 3, z, x + 4, y + h - 3, z, STONE);
				} else {
					tree(x, y + 1, z);
				}
			});
		}

		private void column(int x, int y, int z, int h) {
			a.mix(x, y, z, "chiseled_sandstone");
			for (int k = 1; k < h; k++) a.set(x, y + k, z, "quartz_pillar[axis=y]");
			a.mix(x, y + h, z, "smooth_sandstone");
		}

		private void tree(int x, int y, int z) {
			int h = 5 + a.random.nextInt(4);
			for (int k = 0; k < h; k++) a.set(x + k / 3, y + k, z, "acacia_log[axis=y]");
			int cx = x + h / 3, cy = y + h;
			for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++) for (int k = 0; k < 2; k++) if (Math.hypot(dx, dz) < 3.3 - k * 1.2 + a.hash(x + dx, k, z + dz) * 0.6) a.add(cx + dx, cy + k, z + dz, "acacia_leaves[persistent=true]");
		}

		private void temple() {
			int y = TOP + 1;
			a.step(() -> {
				a.island(0, y, 0, 6.4, 18, "grass_block*2 moss_block coarse_dirt", EARTH);
				a.disc(0, 0, 6.4, (x, z) -> {
					double d = Math.hypot(x, z);
					a.mix(x, y, z, d > 5.7 ? "chiseled_sandstone smooth_sandstone" : d < 2.4 ? "waxed_oxidized_cut_copper" : a.hash(x, 0, z) < 0.12 ? "moss_block" : STONE);
					for (int k = 1; k < 12; k++) a.set(x, y + k, z, "air");
				});
				for (int i = 0; i < 8; i++) {
					double angle = Math.PI / 4 * i + Math.PI / 8;
					int x = (int) Math.round(Math.sin(angle) * 5), z = (int) Math.round(Math.cos(angle) * 5);
					column(x, y + 1, z, i % 3 == 1 ? 3 : 7);
				}
				// Half of the roof ring is still up there.
				for (double t = 0.2; t < Math.PI * 1.25; t += 0.08) {
					int x = (int) Math.round(Math.sin(t) * 5), z = (int) Math.round(Math.cos(t) * 5);
					a.mix(x, y + 9, z, STONE);
					if (a.hash(x, 9, z) > 0.4) a.mix(x, y + 10, z, "waxed_oxidized_cut_copper smooth_sandstone");
				}
				chest(-3, y + 1, 1, 1);
				chest(3, y + 1, -2, 1);
				chest(1, y + 1, 3, 1);
				// Below a loose carpet of moss, where nobody looks.
				chest(-1, y, -3, 2);
				a.set(-1, y + 1, -3, "moss_carpet");
				hub(0, y + 1, 0);
			});
		}

		@Override
		public void sudden(int since) {
			erode(this, since, 9);
		}
	}

	/** Falling in is not the end here. Getting out again is the problem. */
	static final class DeepOcean extends ArenaMap {
		private static final String BED = "sand*3 gravel*2 clay sandstone";
		private static final String TEMPLE = "prismarine*3 prismarine_bricks*3 dark_prismarine*2";
		private final List<BlockPos> springs = new ArrayList<>();
		/** Seconds somebody has been swimming. */
		private final Map<UUID, Integer> wet = new HashMap<>();
		private int sea;
		private int bed;

		@Override
		public boolean essential() {
			return true;
		}

		@Override
		public double core() {
			return 6;
		}

		@Override
		public String layout() {
			return "scattered";
		}

		@Override
		public void build() {
			sea = TOP - 15;
			bed = sea - 16;
			double deep = a.border() + 7, wide = a.outside() + 84;
			for (int part = 0; part < 20; part++) {
				int p = part;
				a.step(() -> a.disc(0, 0, wide, (x, z) -> {
					if (Math.floorMod(x, 20) != p) return;
					double d = Math.hypot(x, z);
					double shore = Math.max(0, d - deep);
					int ground = Math.min(sea - 5, bed + (int) (shore * 1.6 + a.noise(x * 0.09, 2, z * 0.09) * 3));
					for (int y = ground - 2; y <= ground; y++) a.mix(x, y, z, shore > 8 ? "sand*3 sandstone" : BED);
					for (int y = ground + 1; y <= sea; y++) a.set(x, y, z, "water");
					double plant = a.hash(x, 1, z);
					if (shore < 12 && plant < 0.05) for (int y = ground + 1, h = 3 + (int) (a.hash(x, 2, z) * 9); y < Math.min(sea - 1, ground + h); y++) a.set(x, y, z, "kelp_plant");
					else if (plant > (shore > 8 ? 0.975 : 0.9)) a.set(x, ground + 1, z, plant > 0.97 ? "tube_coral" : plant > 0.95 ? "brain_coral" : "seagrass");
				}));
			}
			int[] span = a.span();
			a.pillars((i, x, z, dx, dz) -> {
				for (int y = bed - 1; y <= TOP; y++) {
					boolean wet = y <= sea + 1;
					a.mix(x + dx, y, z + dz, y == TOP ? "dark_prismarine" : y == TOP - 1 ? "sea_lantern*0.6 prismarine_bricks*3" : wet ? "prismarine*3 mossy_cobblestone*2 dark_prismarine" : TEMPLE);
				}
				// Barnacles and one short ladder that ends too early.
				if (dx == span[1] && dz == 0 && i % 3 == 0) for (int y = sea - 1; y < sea + 7; y++) a.set(x + dx + 1, y, z, "ladder[facing=east]");
			});
			temple();
			wreck();
			for (int i = 0; i < 4; i++) {
				double angle = Math.PI / 2 * i + 0.6;
				int x = (int) Math.round(Math.sin(angle) * a.ring * 0.62), z = (int) Math.round(Math.cos(angle) * a.ring * 0.62);
				a.step(() -> {
					// Springs shoot swimmers back into the air, in a fixed rhythm.
					a.disc(x, z, 2.3, (px, pz) -> a.mix(px, bed + 1, pz, "magma_block dark_prismarine*2 prismarine"));
					springs.add(a.at(x, sea + 1, z));
				});
			}
			a.around(13, 0, 36, (x, z) -> {
				int h = 14 + a.random.nextInt(26);
				a.spike(x, bed, z, 5 + a.random.nextDouble() * 6, h, a.random.nextGaussian() * 3, a.random.nextGaussian() * 3, "stone*3 andesite*2 mossy_cobblestone tuff");
			});
		}

		private void temple() {
			int y = TOP + 1;
			a.step(() -> {
				a.spike(0, bed, 0, 5, y - bed - 3, 0, 0, "prismarine*3 mossy_cobblestone*2 dark_prismarine*2");
				a.disc(0, 0, 5.6, (x, z) -> {
					double d = Math.hypot(x, z);
					a.mix(x, y, z, d > 4.6 ? "dark_prismarine" : TEMPLE);
					a.mix(x, y - 1, z, TEMPLE);
				});
				for (int i = 0; i < 6; i++) {
					int x = (int) Math.round(Math.sin(Math.PI / 3 * i) * 4.8), z = (int) Math.round(Math.cos(Math.PI / 3 * i) * 4.8);
					a.box(x, y + 1, z, x, y + 2 + i % 3, z, "prismarine_wall");
					a.set(x, y + 3 + i % 3, z, "sea_lantern");
				}
				chest(2, y + 1, 2, 1);
				chest(-2, y + 1, 2, 1);
				chest(2, y + 1, -2, 1);
				chest(-2, y + 1, -2, 2);
				hub(0, y + 1, 0);
			});
		}

		private void wreck() {
			a.step(() -> {
				int cx = (int) (a.ring * 0.45), cz = -(int) (a.ring * 0.5), y = bed + 1;
				for (int t = -9; t <= 9; t++) {
					double w = 3.2 * Math.sqrt(Math.max(0, 1 - Math.pow(t / 9.6, 2)));
					for (int s = -(int) Math.ceil(w); s <= Math.ceil(w); s++) {
						boolean hull = Math.abs(s) >= w - 0.9;
						for (int k = 0; k < (hull ? 5 : 1); k++) if (a.hash(cx + t, k, cz + s) > 0.16) a.mix(cx + t, y + k, cz + s, "dark_oak_planks*3 spruce_planks stripped_dark_oak_log");
					}
				}
				for (int k = 1; k < 12; k++) a.set(cx + 1 + k / 4, y + k, cz, "spruce_log[axis=y]");
			});
			a.step(() -> {
				int cx = -(int) (a.ring * 0.5), cz = (int) (a.ring * 0.45), y = bed + 1;
				for (int i = 0; i < 10; i++) {
					int x = cx + (int) Math.round(Math.sin(Math.PI / 5 * i) * 4), z = cz + (int) Math.round(Math.cos(Math.PI / 5 * i) * 4);
					a.box(x, y, z, x, y + 2 + a.random.nextInt(4), z, TEMPLE);
				}
				a.set(cx + 1, y, cz, "sea_lantern");
			});
		}

		@Override
		public double floor() {
			return bed - 6;
		}

		@Override
		public void start() {
			for (int i = 0; i < 2; i++) {
				if (!(EntityTypes.GUARDIAN.create(a.level, EntitySpawnReason.EVENT) instanceof Mob guard)) continue;
				Vec3 at = a.centre(bed + 5).add(i == 0 ? a.ring * 0.45 : -a.ring * 0.5, 0, i == 0 ? -a.ring * 0.5 : a.ring * 0.45);
				guard.snapTo(at.x, at.y, at.z, 0, 0);
				guard.setPersistenceRequired();
				a.level.addFreshEntity(guard);
			}
		}

		@Override
		public void tick(int now) {
			int every = (int) (20 * 8 / pace());
			for (int i = 0; i < springs.size(); i++) {
				int t = (now + i * every / 4) % every;
				Vec3 at = Vec3.atBottomCenterOf(springs.get(i));
				if (t < 40 && t % 4 == 0) kit().particles(ParticleTypes.BUBBLE_POP, at, 10, 1.1, 0.05);
				if (t == 0) kit().sound(at, SoundEvents.BUBBLE_COLUMN_UPWARDS_AMBIENT, 2, 0.7F);
				if (t != 40) continue;
				kit().sound(at, SoundEvents.PLAYER_SPLASH_HIGH_SPEED, 2, 0.6F);
				for (int k = 0; k < 14; k++) kit().particles(ParticleTypes.SPLASH, at.add(0, k, 0), 16, 0.6, 0.2);
				for (LivingEntity e : kit().living(at, 2.8)) {
					Vec3 to = Vec3.atBottomCenterOf(a.pads.stream().min(java.util.Comparator.comparingDouble(p -> p.distSqr(e.blockPosition()))).orElseThrow()).subtract(e.position());
					kit().launch(e, new Vec3(to.x, 0, to.z).scale(0.045).add(0, 1.95, 0));
					round.toys().soft(e, 80);
				}
			}
			// Cold water tires. Whoever stays too long pays for it, so nobody waits down there until the others are gone.
			if (now % 40 == 0) for (LivingEntity e : round.fighters()) {
				if (!e.isInWater()) wet.remove(e.getUUID());
				else if (wet.merge(e.getUUID(), 2, Integer::sum) > 24) {
					e.hurtServer(a.level, a.level.damageSources().freeze(), 2);
					if (e instanceof ServerPlayer p) kit().tell(p, "cold");
				}
			}
		}

		@Override
		public void sudden(int since) {
			int level = sea + since / 60, part = since % 60;
			if (part < 20 && level < TOP - 2) flood(level + 1, a.border() + 6, part, 20, "water");
			erode(this, since, 14);
		}
	}

	/** On the carpet of a child who is much too big. The boxes contain what boxes in such rooms contain. */
	static final class Toybox extends ArenaMap {
		private static final String[] COLORS = {"red", "blue", "yellow", "lime", "orange", "magenta", "light_blue", "purple"};
		private final List<BlockPos> boxes = new ArrayList<>();

		@Override
		public double core() {
			return 6;
		}

		@Override
		public String layout() {
			return "rows";
		}

		@Override
		public void build() {
			int[] span = a.span();
			a.pillars((i, x, z, dx, dz) -> {
				// A tower of building bricks, every brick another color.
				boolean corner = (dx == span[0] || dx == span[1]) && (dz == span[0] || dz == span[1]);
				for (int y = a.bottom(); y <= TOP; y++) {
					int up = TOP - y;
					String color = COLORS[(i + up / 4) % COLORS.length];
					a.set(x + dx, y, z + dz, up == 0 ? COLORS[i % COLORS.length] + "_wool" : up % 4 == 0 && !corner ? color + "_glazed_terracotta" : color + "_concrete");
				}
			});
			a.step(() -> {
				int y = TOP + 1;
				// A drum with a tight skin: whoever falls on it comes back up.
				a.disc(0, 0, 6, (x, z) -> {
					double d = Math.hypot(x, z);
					for (int k = 0; k < 6; k++) if (d > 4.9 || k == 5) a.set(x, y - k, z, k == 0 ? "white_concrete" : k == 5 ? "white_concrete" : (x + z + k & 3) < 2 ? "red_concrete" : "yellow_concrete");
					if (d <= 4.9) a.set(x, y, z, d < 3 ? "slime_block" : "white_wool");
				});
				// Something in the middle wants out.
				boxes.add(a.at(0, y + 1, 0));
				chest(4, y + 1, 0, 1);
				chest(-4, y + 1, 0, 1);
				chest(0, y + 1, 4, 1);
				chest(0, y + 1, -4, 2);
				hub(0, y + 1, 0);
			});
			a.around(12, 2, 32, (x, z) -> {
				int y = TOP - 24 + a.random.nextInt(34), kind = a.random.nextInt(4);
				String color = COLORS[a.random.nextInt(8)], other = COLORS[a.random.nextInt(8)];
				switch (kind) {
					case 0 -> {
						// Pencil
						for (int k = 0; k < 40; k++) {
							int yy = y - 14 + k;
							double r = k > 33 ? (39.5 - k) * 0.4 : 2.2;
							a.disc(x, z, Math.max(0.4, r), (px, pz) -> a.set(px, yy, pz, yy > y + 22 ? color + "_concrete" : yy > y + 19 ? "birch_planks" : yy < y - 11 ? "pink_wool" : yy < y - 9 ? "iron_block" : color + "_concrete"));
						}
					}
					case 1 -> {
						int s = 4 + a.random.nextInt(3);
						a.box(x - s, y - s, z - s, x + s, y + s, z + s, color + "_concrete");
						a.box(x - s + 2, y - s + 2, z - s - 1, x + s - 2, y + s - 2, z - s - 1, "white_concrete");
						a.box(x - s + 2, y - s + 2, z + s + 1, x + s - 2, y + s - 2, z + s + 1, "white_concrete");
						a.box(x - 1, y - 1, z - s - 2, x + 1, y + 1, z - s - 2, other + "_concrete");
						a.box(x - 1, y - 1, z + s + 2, x + 1, y + 1, z + s + 2, other + "_concrete");
					}
					case 2 -> {
						// Stacking rings
						for (int k = 0; k < 6; k++) {
							int yy = y + k * 3, kk = k;
							a.disc(x, z, 8 - k, (px, pz) -> {
								if (Math.hypot(px - x, pz - z) > 1.5) for (int h = 0; h < 3; h++) a.set(px, yy + h, pz, COLORS[(kk + 2) % 8] + "_concrete");
							});
						}
						a.box(x, y, z, x, y + 20, z, "birch_log");
					}
					default -> {
						double r = 6;
						for (int dx = -6; dx <= 6; dx++) for (int dy = -6; dy <= 6; dy++) for (int dz = -6; dz <= 6; dz++) {
							double d = Math.sqrt(dx * dx + dy * dy + dz * dz);
							if (d < r && d > r - 1.6) a.set(x + dx, y + dy, z + dz, Math.abs(dy) < 2 ? "white_wool" : color + "_wool");
						}
					}
				}
			});
		}

		@Override
		public void tick(int now) {
			int every = (int) (20 * 14 / pace());
			if (now % every != 0) return;
			// The lids rattle, then they fly open.
			for (BlockPos box : boxes) {
				Vec3 at = Vec3.atBottomCenterOf(box);
				if (!kit().solid(box.below())) continue;
				kit().mark(at.add(0, 0.05, 0), 1.7, 0xFFD23D, 40);
				round.toys().go(t -> {
					if (t % 8 == 0 && t < 40) kit().sound(at, SoundEvents.NOTE_BLOCK_XYLOPHONE, 1.4F, 0.8F + t * 0.02F);
					if (t < 40) return false;
					kit().sound(at, SoundEvents.PISTON_EXTEND, 1.6F, 1.3F);
					kit().sound(at, SoundEvents.WITCH_CELEBRATE, 1, 1.6F);
					kit().particles(ParticleTypes.FIREWORK, at.add(0, 1, 0), 30, 0.3, 0.2);
					for (LivingEntity e : kit().living(at.add(0, 0.8, 0), 2.1)) {
						kit().launch(e, new Vec3(round.random().nextGaussian() * 0.2, 1.5, round.random().nextGaussian() * 0.2));
						round.toys().soft(e, 80);
					}
					return true;
				});
			}
		}

		@Override
		public void sudden(int since) {
			// Somebody tidies up: brick by brick.
			erode(this, since, 8);
		}
	}

	/** Giant flowers in an old glass house. Whoever falls into the pond can climb back up, and one plant is hungry. */
	static final class Greenhouse extends ArenaMap {
		private static final String[] PETALS = {"pink", "yellow", "white", "orange", "magenta", "light_blue"};
		private final List<BlockPos> traps = new ArrayList<>();
		private final Map<UUID, Integer> wet = new HashMap<>();
		private int pond;

		@Override
		public boolean essential() {
			return true;
		}

		@Override
		public double core() {
			return 6;
		}

		@Override
		public String layout() {
			return "scattered";
		}

		@Override
		public void build() {
			int pond = this.pond = a.bottom() - 4;
			a.step(() -> a.disc(0, 0, a.border() + 10, (x, z) -> {
				double d = Math.hypot(x, z);
				a.mix(x, pond - 4, z, "mud*2 moss_block clay");
				a.mix(x, pond - 3, z, "mud moss_block*2");
				for (int k = 1; k < 3; k++) a.set(x, pond - k, z, d > a.border() + 8 ? "mossy_stone_bricks" : "water");
				a.set(x, pond, z, d > a.border() + 8 ? "mossy_stone_bricks" : "water");
				if (d < a.border() + 6 && a.hash(x, 3, z) > 0.93) a.set(x, pond + 1, z, "lily_pad");
			}));
			for (int part = 0; part < 10; part++) {
				int p = part;
				double from = a.border() + 10, to = a.outside() + 35;
				a.step(() -> a.disc(0, 0, to, (x, z) -> {
					double d = Math.hypot(x, z);
					if (Math.floorMod(x, 10) != p || d <= from) return;
					int y = pond + (int) Math.max(0, a.noise(x * 0.09, 6, z * 0.09) * 4 + 1);
					for (int k = -3; k < y - pond; k++) a.mix(x, pond + k, z, "dirt*2 mud moss_block");
					a.mix(x, y, z, "moss_block*4 grass_block*2 podzol*0.5");
					double plant = a.hash(x, 8, z);
					if (plant > 0.9) a.set(x, y + 1, z, plant > 0.98 ? "azalea" : plant > 0.96 ? "flowering_azalea" : plant > 0.93 ? "fern" : "short_grass");
				}));
			}
			int[] span = a.span();
			a.pillars((i, x, z, dx, dz) -> {
				boolean shaft = Math.abs(dx) + Math.abs(dz) <= Math.max(1, a.width / 2);
				for (int y = pond - 2; y < TOP - 1; y++) if (shaft || y > TOP - 5 || dz == 0 && dx > 0) a.mix(x + dx, y, z + dz, "moss_block*2 green_terracotta*2 lime_terracotta mangrove_roots*0.2");
				a.set(x + dx, TOP - 1, z + dz, "green_wool");
				a.set(x + dx, TOP, z + dz, dx == 0 && dz == 0 ? "honeycomb_block" : "yellow_terracotta");
				if (dx != span[1] || dz != span[1]) return;
				// Petals hang down around the head, so that they look good and are of little use.
				String petal = PETALS[i % PETALS.length] + "_wool";
				for (int p = 0; p < 8; p++) {
					double angle = Math.PI / 4 * p;
					for (int k = 1; k <= 2; k++) {
						int px = x + (int) Math.round(Math.sin(angle) * (a.width / 2.0 + k)), pz = z + (int) Math.round(Math.cos(angle) * (a.width / 2.0 + k));
						a.add(px, TOP - k, pz, petal);
					}
				}
				// One side is overgrown: the long way back up.
				for (int y = pond + 1; y <= TOP; y++) a.set(x + span[1] + 1, y, z, "vine[west=true]");
			});
			a.step(() -> {
				// A water lily as large as a house, hanging from the roof by its roots.
				int y = TOP + 1;
				a.disc(0, 0, 5.6, (x, z) -> {
					double d = Math.hypot(x, z);
					boolean cut = Math.abs(Math.atan2(x, z)) < 0.22 && d > 2;
					if (cut) return;
					a.mix(x, y, z, d > 4.8 ? "lime_terracotta moss_block" : Math.abs(Math.sin(Math.atan2(x, z) * 5)) < 0.12 ? "lime_concrete_powder" : "moss_block*3 green_terracotta");
					if (d < 5) a.mix(x, y - 1, z, "green_terracotta moss_block");
				});
				for (int k = 2; k < 22; k++) a.set((int) Math.round(Math.sin(k * 0.4) * 1.4), y - k, (int) Math.round(Math.cos(k * 0.4) * 1.4), "mangrove_roots");
				hub(0, y + 1, 0);
				chest(-3, y + 1, -3, 1);
				chest(3, y + 1, -3, 1);
				chest(-4, y + 1, 1, 1);
				chest(4, y + 1, 1, 2);
				// And the flower in the middle is hungry.
				a.disc(0, 0, 1.4, (x, z) -> a.mix(x, y, z, "red_nether_bricks*0.7 crimson_hyphae netherrack*0.6"));
				traps.add(a.at(0, y + 1, 0));
			});
			house();
		}

		/** Ribs and panes, half of them broken. */
		private void house() {
			double r = a.outside() + 34;
			int ground = a.bottom() - 6;
			for (int part = 0; part < 16; part++) {
				int p = part;
				a.step(() -> {
					double from = Math.PI * 2 * p / 16, to = Math.PI * 2 * (p + 1) / 16;
					for (double t = from; t < to; t += 0.7 / r) {
						boolean rib = Math.abs(Math.sin(t * 12)) < 0.045;
						for (int k = 0; k < 74; k++) {
							double in = k < 40 ? r : r * Math.sqrt(Math.max(0, 1 - Math.pow((k - 40) / 34.5, 2)));
							int x = (int) Math.round(Math.sin(t) * in), z = (int) Math.round(Math.cos(t) * in), y = ground + k + 4;
							boolean belt = k % 13 == 0;
							if (rib || belt) a.add(x, y, z, a.pick("waxed_oxidized_copper*2 waxed_weathered_copper waxed_oxidized_cut_copper", x, y, z));
							else if (a.noise(x * 0.12, y * 0.12, z * 0.12) < 0.1) a.add(x, y, z, "light_blue_stained_glass");
							else if (a.hash(x, y, z) > 0.86) a.add(x, y, z, "azalea_leaves[persistent=true]");
						}
					}
				});
			}
			a.around(11, -4, -2, (x, z) -> {
				int h = 26 + a.random.nextInt(24);
				String petal = PETALS[a.random.nextInt(6)] + "_wool";
				int y0 = a.bottom() - 4;
				for (int k = 0; k < h; k++) a.box(x, y0 + k, z, x + 1, y0 + k, z + 1, "green_terracotta moss_block");
				a.disc(x, z, 4.5, (px, pz) -> {
					double d = Math.hypot(px - x, pz - z);
					a.set(px, y0 + h - (int) (d * 0.4), pz, d < 1.8 ? "honeycomb_block" : petal);
				});
			});
		}

		@Override
		public double floor() {
			return a.bottom() - 7;
		}

		@Override
		public void tick(int now) {
			// The pond is no place to wait. Something in there nibbles.
			if (now % 40 == 0) for (LivingEntity e : round.fighters()) {
				if (!e.isInWater()) wet.remove(e.getUUID());
				else if (wet.merge(e.getUUID(), 2, Integer::sum) > 14) {
					e.hurtServer(a.level, a.level.damageSources().cactus(), 2);
					kit().sound(e.position(), SoundEvents.PUFFER_FISH_STING, 1, 1);
				}
			}
			for (BlockPos trap : traps) {
				Vec3 at = Vec3.atBottomCenterOf(trap);
				List<LivingEntity> prey = kit().living(at.add(0, 0.8, 0), 2);
				if (now % 40 == 0) kit().particles(ParticleTypes.CRIMSON_SPORE, at.add(0, 1, 0), 8, 1, 0);
				if (prey.isEmpty() || now % 30 != 0) continue;
				// It needs a moment to notice, then it snaps.
				kit().mark(at.add(0, 0.05, 0), 2.6, 0xFF5146, 24);
				kit().sound(at, SoundEvents.EVOKER_FANGS_ATTACK, 0.8F, 0.6F);
				round.toys().later(24, () -> {
					kit().sound(at, SoundEvents.RAVAGER_ATTACK, 1.2F, 1.3F);
					for (LivingEntity e : kit().living(at.add(0, 0.8, 0), 2.6)) {
						e.hurtServer(a.level, a.level.damageSources().cactus(), 5);
						kit().launch(e, e.position().subtract(at).multiply(1, 0, 1).normalize().scale(0.8).add(0, 0.55, 0));
					}
				});
			}
		}

		@Override
		public void sudden(int since) {
			erode(this, since, 9);
		}
	}
}
