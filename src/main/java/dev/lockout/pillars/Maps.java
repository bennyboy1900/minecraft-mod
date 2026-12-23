package dev.lockout.pillars;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The maps with their own rules. The quieter ones are in {@link Sights}. */
final class Maps {
	private Maps() {
	}

	static ArenaMap create(String id) {
		return switch (id) {
			case "inferno" -> new Inferno();
			case "vault" -> new Sights.Vault();
			case "rising_lava" -> new RisingLava();
			case "frozen_peaks" -> new FrozenPeaks();
			case "sky_ruins" -> new Sights.SkyRuins();
			case "deep_ocean" -> new Sights.DeepOcean();
			case "clockwork" -> new Clockwork();
			case "abyss" -> new Abyss();
			case "collapse" -> new Collapse();
			case "toybox" -> new Sights.Toybox();
			case "greenhouse" -> new Sights.Greenhouse();
			default -> new Sights.Classic();
		};
	}

	private static final int TOP = Arena.TOP;
	private static final Block GRATE = block("waxed_exposed_copper_grate"), PLATE = block("waxed_exposed_cut_copper");

	private static Block block(String id) {
		return net.minecraft.core.registries.BuiltInRegistries.BLOCK.getValue(net.minecraft.resources.Identifier.withDefaultNamespace(id));
	}

	/** Below everything a lake of lava, close enough to feel the heat. Rocks swim in it, geysers shoot out of it. */
	static final class Inferno extends ArenaMap {
		private static final String ROCK = "basalt*2 blackstone*4 smooth_basalt*2 deepslate magma_block*0.6";
		private int sea;
		private int level;

		@Override
		public int least() {
			return 17;
		}

		@Override
		public void build() {
			sea = a.bottom() + 6;
			level = sea;
			double wide = a.outside() + 50;
			for (int part = 0; part < 12; part++) {
				int p = part;
				a.step(() -> a.disc(0, 0, wide, (x, z) -> {
					if (Math.floorMod(x, 12) != p) return;
					double shore = Math.hypot(x, z) - (wide - 9) + a.noise(x * 0.09, 1, z * 0.09) * 6;
					for (int y = sea - 4; y <= sea; y++) a.set(x, y, z, y < sea - 1 ? a.pick("blackstone*3 magma_block basalt", x, y, z) : "lava");
					// The crust is not closed: dark plates drift on the glow.
					if (a.noise(x * 0.13, 4, z * 0.13) > 0.34 && Math.hypot(x, z) > a.border()) a.mix(x, sea, z, "magma_block blackstone*2 basalt");
					if (shore > 0) for (int y = sea; y <= sea + shore * 1.4; y++) a.mix(x, y, z, ROCK);
				}));
			}
			pillars("polished_blackstone_bricks*3 cracked_polished_blackstone_bricks", "gilded_blackstone chiseled_polished_blackstone*2 polished_blackstone*3", "blackstone*4 basalt*3 smooth_basalt*2", "magma_block*2 blackstone*3 basalt*2");
			a.pillars((i, x, z, dx, dz) -> {
				if (dx != 0 || dz != 0) return;
				a.spike(x, sea - 1, z, 3.4, 8, 0, 0, ROCK);
			});
			// Safe rocks, just above the surface.
			for (int i = 0; i < 9; i++) {
				double angle = Math.PI * 2 * i / 9 + 0.35, r = i % 3 == 0 ? a.ring * 0.45 : a.ring * 0.8 + (i % 2) * 7;
				int x = (int) (Math.sin(angle) * r), z = (int) (Math.cos(angle) * r);
				a.step(() -> {
					a.island(x, sea + 1, z, 2.6 + a.random.nextDouble() * 1.6, 3, "smooth_basalt*2 blackstone*3 magma_block*0.4", ROCK);
					spots.add(a.at(x, sea + 2, z));
				});
			}
			int[][] chests = {{4, 0}, {-3, 5}};
			a.step(() -> {
				for (int[] c : chests) {
					a.island(c[0] * 3, sea + 1, c[1] * 3, 2.4, 2, "gilded_blackstone blackstone*3", ROCK);
					chest(c[0] * 3, sea + 2, c[1] * 3, 1);
				}
			});
			forge();
			// Far away: columns, falls of lava, the arch of something that burned down long ago.
			a.around(13, 4, 34, (x, z) -> {
				int h = 26 + a.random.nextInt(34);
				a.spike(x, sea - 1, z, 5 + a.random.nextDouble() * 4, h, a.random.nextGaussian() * 5, a.random.nextGaussian() * 5, "basalt*4 blackstone*3 smooth_basalt*3 magma_block*0.3");
				if (a.random.nextInt(3) == 0) for (int y = sea + 1; y < sea + h / 2; y++) a.set(x + 6, y, z, "lava");
			});
			a.around(5, 14, 26, (x, z) -> {
				for (int t = 0; t <= 24; t++) {
					double b = Math.PI * t / 24;
					int ax = x + (int) Math.round(Math.cos(b) * 9), ay = sea + (int) Math.round(Math.sin(b) * 16);
					if (a.random.nextInt(9) > 0) a.box(ax, ay, z, ax + 2, ay + 2, z + 2, "nether_bricks*3 red_nether_bricks cracked_nether_bricks");
				}
			});
		}

		/** The old forge in the middle. */
		private void forge() {
			int y = TOP - 7;
			a.step(() -> a.spike(0, sea - 2, 0, 5, y - sea + 2, 0, 0, ROCK));
			a.step(() -> {
				a.island(0, y, 0, 6, 9, "polished_blackstone_bricks*3 cracked_polished_blackstone_bricks polished_basalt", ROCK);
				a.disc(0, 0, 6.4, (x, z) -> {
					double d = Math.hypot(x, z);
					a.mix(x, y, z, d < 2.2 ? "chiseled_polished_blackstone" : "polished_blackstone_bricks*3 cracked_polished_blackstone_bricks gilded_blackstone*0.4");
					for (int k = 1; k < 6; k++) a.set(x, y + k, z, "air");
				});
				for (int[] c : new int[][] {{5, 0}, {-5, 0}, {0, 5}, {0, -5}}) {
					a.set(c[0], y + 1, c[1], "polished_blackstone_brick_wall");
					a.set(c[0], y + 2, c[1], "polished_blackstone_brick_wall");
					a.set(c[0], y + 3, c[1], "lantern");
				}
				for (int[] c : new int[][] {{4, 4}, {-4, 4}, {4, -4}, {-4, -4}}) a.set(c[0], y, c[1], "magma_block");
				hub(0, y + 1, 0);
			});
		}

		@Override
		public double floor() {
			return sea - 6;
		}

		@Override
		public void tick(int now) {
			int every = (int) (20 * 16 / pace());
			if (now % every != every - 1) return;
			// A geyser announces itself with bubbles, then it throws whoever stands there back up. Burning.
			for (LivingEntity e : round.fighters()) if (e.getY() < TOP - 12) geyser(e.position());
			BlockPos spot = spots.isEmpty() ? null : spots.get(round.random().nextInt(spots.size()));
			if (spot != null) geyser(Vec3.atBottomCenterOf(spot));
		}

		private void geyser(Vec3 at) {
			kit().mark(at, 2.2, 0xFF7A1E, 45);
			kit().sound(at, SoundEvents.LAVA_POP, 2, 0.5F);
			round.toys().go(null, t -> {
				if (t < 45) {
					if (t % 4 == 0) kit().particles(ParticleTypes.LAVA, at, 3, 0.9, 0);
					return false;
				}
				if (t == 45) {
					kit().sound(at, SoundEvents.FIRECHARGE_USE, 1.6F, 0.5F);
					for (LivingEntity e : kit().living(at.add(0, 1, 0), 2.6)) {
						kit().launch(e, new Vec3(0, 2.1, 0));
						round.toys().soft(e, 60);
						e.igniteForSeconds(3);
					}
				}
				for (int k = 0; k < 12; k++) kit().particles(ParticleTypes.FLAME, at.add(0, k * 1.4, 0), 3, 0.35, 0.05);
				return t > 60;
			});
		}

		/** The lake rises until only the tops are left. */
		@Override
		public void sudden(int since) {
			int wanted = sea + since / 45;
			int part = since % 45;
			if (part < 15 && wanted < TOP - 1) flood(wanted + 1, a.border() + 4, part, 15, "lava");
		}
	}

	/** Inside a crater. The lava comes up from below, all the time, and nobody can stop it. */
	static final class RisingLava extends ArenaMap {
		private static final String WALL = "tuff*3 deepslate*3 basalt*2 blackstone*2 cobbled_deepslate*2 magma_block*0.35";
		private int level;
		private int next;
		private int flowing = -1;

		@Override
		public int height(int wanted) {
			return Math.max(wanted + 16, 46);
		}

		@Override
		public int least() {
			return 15;
		}

		@Override
		public void build() {
			level = a.bottom() + 3;
			double inner = a.border() + 6;
			int part = 24;
			for (int i = 0; i < part; i++) {
				int p = i;
				a.step(() -> {
					int r = (int) inner + 16;
					for (int x = -r; x <= r; x++) {
						if (Math.floorMod(x, part) != p) continue;
						for (int z = -r; z <= r; z++) {
							double d = Math.hypot(x, z);
							if (d < inner - 3) {
								for (int y = level - 3; y <= level; y++) a.set(x, y, z, y < level - 1 ? "magma_block" : "lava");
								continue;
							}
							// The wall leans outwards and has terraces.
							for (int y = level - 3; y <= TOP + 22; y++) {
								double lean = (y - level) * 0.16 + Math.floor((y - level) / 9.0) * 0.9;
								double in = inner + lean + a.noise(x * 0.11, y * 0.09, z * 0.11) * 3.4;
								double rim = TOP + 12 + a.noise(x * 0.07, 9, z * 0.07) * 11;
								if (d >= in && d < in + 3.2 && y < rim) a.mix(x, y, z, WALL);
							}
						}
					}
				});
			}
			pillars("polished_tuff*3 tuff_bricks*2", "chiseled_tuff_bricks cut_copper*2 polished_tuff", "tuff*3 tuff_bricks*3 andesite*2", "magma_block deepslate*2 cobbled_deepslate*2");
			// Small ledges on the way up save those who fell early.
			a.pillars((i, x, z, dx, dz) -> {
				if (dx != 0 || dz != 0) return;
				for (int k = 1; k < 4; k++) {
					int y = a.bottom() + a.height * k / 4 + i % 3;
					double angle = i * 1.7 + k * 2.2;
					int lx = x + (int) Math.round(Math.sin(angle) * (a.width / 2.0 + 1.6)), lz = z + (int) Math.round(Math.cos(angle) * (a.width / 2.0 + 1.6));
					a.island(lx, y, lz, 1.7, 2, "tuff_bricks tuff", "tuff*2 deepslate");
				}
			});
			a.step(() -> {
				// A drill that broke down exactly in the middle.
				int y = TOP - 4;
				a.disc(0, 0, 5, (x, z) -> a.mix(x, y, z, Math.hypot(x, z) > 4 ? "waxed_oxidized_cut_copper waxed_weathered_cut_copper*2" : "waxed_copper_grate*2 polished_tuff*3"));
				for (int k = 1; k <= 14; k++) {
					double r = Math.max(0.6, 3.4 - k * 0.2);
					int yy = y - k;
					a.disc(0, 0, r, (x, z) -> a.mix(x, yy, z, (yy & 1) == 0 ? "iron_block waxed_cut_copper*2" : "waxed_exposed_cut_copper*2 polished_tuff"));
				}
				for (int[] c : new int[][] {{4, 0}, {-4, 0}, {0, 4}, {0, -4}}) {
					a.box(c[0], y + 1, c[1], c[0], y + 3, c[1], "lightning_rod[facing=up]");
					a.set(c[0], y + 4, c[1], "redstone_lamp[lit=true]");
				}
				chest(2, y + 1, 2, 1);
				hub(0, y + 1, 0);
			});
			a.around(9, -2, 12, (x, z) -> {
				int y = TOP - 6 + a.random.nextInt(14);
				for (int k = 0; k < 26; k++) a.add(x, y - k, z, "lava");
			});
		}

		@Override
		public double floor() {
			return a.bottom() - 6;
		}

		@Override
		public void tick(int now) {
			if (next == 0) next = 20 * 30;
			if (flowing >= 0) {
				flood(level, a.border() + 4, flowing, 20, "lava");
				if (++flowing >= 20) flowing = -1;
				return;
			}
			if (now < next || level >= TOP + 1) return;
			level++;
			flowing = 0;
			// So timed that it reaches the tops when the time is up.
			double rest = Math.max(20, round.roundTicks() * 0.9 - now) / Math.max(1, TOP - 2 - level);
			next = now + (int) Math.clamp(rest / pace(), 30, 400);
			round.match().sound(SoundEvents.LAVA_AMBIENT, 1, 0.6F);
			if (level == TOP - 12 || level == TOP - 5) round.announce("lava_near");
		}

		@Override
		public void sudden(int since) {
			next = Math.min(next, round.match().runningTicks() + 45);
		}
	}

	/** Peaks of ice with thin ice between them. Every now and then a storm comes through, announced by its howling. */
	static final class FrozenPeaks extends ArenaMap {
		private static final String SNOW = "snow_block*4 packed_ice*2 powder_snow*0.3";
		private final Map<BlockPos, Integer> cracks = new HashMap<>();
		private final Set<BlockPos> thin = new HashSet<>();
		private int storm = 20 * 40;
		private double wind;

		@Override
		public void build() {
			pillars("snow_block", "snow_block*2 packed_ice", "packed_ice*3 blue_ice*2 snow_block", "blue_ice*2 packed_ice*2 calcite diorite");
			a.pillars((i, x, z, dx, dz) -> {
				if (dx == 0 && dz == 0) a.spike(x, a.bottom() - 9, z, 3.6, 16, 0, 0, "calcite*2 diorite*2 packed_ice*2 snow_block");
			});
			// Plates of thin ice at two heights. They hold for about a second.
			for (int i = 0; i < 12; i++) {
				double angle = Math.PI * 2 * i / 12 + 0.2, r = i % 2 == 0 ? a.ring * 0.62 : a.ring * 1.08;
				int x = (int) Math.round(Math.sin(angle) * r), z = (int) Math.round(Math.cos(angle) * r), y = TOP - 3 - i % 3 * 2;
				boolean firm = i % 4 == 1;
				a.step(() -> {
					if (firm) {
						a.island(x, y, z, 2.8, 7, "snow_block*3 packed_ice", "packed_ice*3 blue_ice calcite");
						spots.add(a.at(x, y + (a.air(x, y + 1, z) ? 1 : 2), z));
						return;
					}
					a.disc(x, z, 2.4 + a.random.nextDouble(), (px, pz) -> {
						if (!a.air(px, y, pz)) return;
						a.set(px, y, pz, "ice");
						thin.add(a.at(px, y, pz));
					});
				});
			}
			a.step(() -> {
				int y = TOP - 2;
				a.island(0, y, 0, 7, 16, "snow_block*4 packed_ice", "packed_ice*3 blue_ice*2 calcite*2");
				a.disc(0, 0, 4.4, (x, z) -> {
					a.mix(x, y, z, Math.hypot(x, z) < 2 ? "chiseled_quartz_block" : "polished_diorite*2 packed_ice calcite");
					for (int k = 1; k < 7; k++) a.set(x, y + k, z, "air");
				});
				// Frozen teeth around the shrine, with something warm in between.
				for (int i = 0; i < 6; i++) {
					double b = Math.PI * 2 * i / 6;
					a.spike((int) Math.round(Math.sin(b) * 5.6), y, (int) Math.round(Math.cos(b) * 5.6), 1.1, 5 + i % 3 * 2, -Math.sin(b) * 2, -Math.cos(b) * 2, "blue_ice packed_ice*2");
				}
				a.set(3, y + 1, 0, "campfire[lit=true]");
				a.set(-3, y + 1, 0, "campfire[lit=true]");
				chest(0, y + 1, -3, 1);
				hub(0, y + 1, 0);
			});
			a.around(15, 0, 36, (x, z) -> {
				int h = 40 + a.random.nextInt(44);
				double lx = a.random.nextGaussian() * 5, lz = a.random.nextGaussian() * 5;
				a.spike(x, a.bottom() - 26, z, 8 + a.random.nextDouble() * 6, h, lx, lz, "calcite*2 diorite*2 stone*2 packed_ice*2 snow_block*3");
			});
			a.around(8, -4, 24, (x, z) -> {
				int y = TOP - 16 + a.random.nextInt(26);
				a.island(x, y, z, 3 + a.random.nextDouble() * 4, 9, SNOW, "packed_ice*3 blue_ice stone");
				if (a.random.nextBoolean()) for (int k = 1; k < 7; k++) {
					int kk = k;
					a.disc(x, z, Math.max(0.4, 2.6 - k * 0.4), (px, pz) -> a.add(px, y + 1 + kk, pz, kk % 2 == 0 ? "snow_block" : "spruce_leaves[persistent=true]"));
				}
			});
		}

		@Override
		public void tick(int now) {
			for (LivingEntity e : round.fighters()) {
				BlockPos under = BlockPos.containing(e.position().add(0, -0.3, 0));
				if (e.onGround() && thin.contains(under) && a.level.getBlockState(under).is(Blocks.ICE)) cracks.merge(under, e.isCrouching() ? 1 : 2, Integer::sum);
			}
			for (var crack : List.copyOf(cracks.entrySet())) {
				BlockPos pos = crack.getKey();
				a.level.destroyBlockProgress(pos.hashCode(), pos, Math.min(9, crack.getValue() / 5));
				if (crack.getValue() % 10 < 2) kit().sound(Vec3.atCenterOf(pos), Kit.noise("block.glass.hit"), 0.6F, 0.7F);
				if (crack.getValue() < 46) continue;
				cracks.remove(pos);
				a.level.destroyBlockProgress(pos.hashCode(), pos, -1);
				for (BlockPos near : BlockPos.betweenClosed(pos.offset(-1, 0, -1), pos.offset(1, 0, 1))) if (thin.remove(near.immutable())) kit().shatter(near.immutable());
				kit().sound(Vec3.atCenterOf(pos), Kit.noise("block.glass.break"), 1.2F, 0.7F);
			}
			int t = now - storm;
			if (t == 0) {
				wind = round.random().nextDouble() * Math.PI * 2;
				round.announce("snowstorm");
				round.match().sound(SoundEvents.ELYTRA_FLYING, 0.6F, 0.6F);
			}
			if (t < 60) return;
			if (t > 60 + 20 * 11) {
				storm = now + (int) (20 * 45 / pace());
				return;
			}
			Vec3 way = new Vec3(Math.sin(wind), 0, Math.cos(wind));
			for (LivingEntity e : round.fighters()) {
				Vec3 from = e.position().add(0, 1.4, 0).subtract(way.scale(7));
				kit().particles(ParticleTypes.SNOWFLAKE, from.add(way.scale(3)), 12, 2.5, 0.12);
				boolean covered = kit().solid(BlockPos.containing(e.position().subtract(way.scale(1.3)).add(0, 0.6, 0)));
				boolean warm = warm(e.blockPosition());
				if (!warm) e.setTicksFrozen(Math.min(e.getTicksRequiredToFreeze() + 20, e.getTicksFrozen() + (covered ? 2 : 4)));
				if (!covered && now % 2 == 0) kit().launch(e, e.getDeltaMovement().add(way.scale(e.isCrouching() ? 0.012 : 0.042)));
			}
		}

		private boolean warm(BlockPos at) {
			for (BlockPos pos : BlockPos.withinManhattan(at, 3)) {
				var state = a.level.getBlockState(pos);
				if (state.is(net.minecraft.tags.BlockTags.CAMPFIRES) || state.is(net.minecraft.tags.BlockTags.FIRE) || state.is(Blocks.LAVA) || state.is(Blocks.MAGMA_BLOCK)) return true;
			}
			return false;
		}

		@Override
		public void sudden(int since) {
			storm = Math.min(storm, round.match().runningTicks() + 200);
			// The cold eats the pillars from the edges.
			if (since % 12 != 0) return;
			BlockPos pad = a.pads.get(round.random().nextInt(a.pads.size()));
			BlockPos pos = pad.offset(round.random().nextInt(5) - 2, -1 - round.random().nextInt(3), round.random().nextInt(5) - 2);
			if (since > 400 && kit().solid(pos)) kit().shatter(pos);
		}
	}

	/** A clockwork the size of a house. Lifts, bridges that come and go, and a big hand that says when. */
	static final class Clockwork extends ArenaMap {
		private static final String BRASS = "waxed_cut_copper*3 waxed_copper_block waxed_exposed_cut_copper*2";

		private static final class Lift {
			int x, z, y, low, high, way = 1;
			boolean big;
		}

		private static final class Bridge {
			Direction way;
			int out;
			boolean opening;
		}

		private final List<Lift> lifts = new ArrayList<>();
		private final List<Bridge> bridges = new ArrayList<>();
		private int deck;
		private int beat;

		@Override
		public int least() {
			return 18;
		}

		@Override
		public void build() {
			deck = TOP - 3;
			pillars("smooth_stone*2 polished_andesite*2", "waxed_cut_copper", "bricks*3 polished_andesite waxed_copper_block*0.6", "bricks*2 deepslate_bricks*2");
			// Pipes run up two sides of every pillar.
			a.pillars((i, x, z, dx, dz) -> {
				if (dx != 0 || dz != 0) return;
				int out = a.width / 2 + 1;
				for (int y = a.bottom(); y < TOP - 2; y++) {
					a.add(x + out, y, z, y % 7 == 3 ? "waxed_copper_block" : "waxed_lightning_rod[facing=up]");
					a.add(x - out + (a.width % 2 == 0 ? 1 : 0), y, z, y % 6 == 1 ? "iron_block" : "iron_chain[axis=y]");
				}
			});
			tower();
			for (int i = 0; i < 6; i++) {
				double angle = Math.PI * 2 * i / 6 + Math.PI / 6;
				Lift lift = new Lift();
				lift.x = (int) Math.round(Math.sin(angle) * a.ring * 0.68);
				lift.z = (int) Math.round(Math.cos(angle) * a.ring * 0.68);
				lift.low = TOP - 11;
				lift.high = TOP + 4;
				lift.y = lift.low + i * 4 % 15;
				lift.way = i % 2 == 0 ? 1 : -1;
				lifts.add(lift);
				a.step(() -> {
					for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) a.set(lift.x + dx, lift.y, lift.z + dz, dx == 0 && dz == 0 ? "waxed_copper_bulb[lit=true]" : "waxed_copper_grate");
				});
			}
			for (Direction way : Direction.Plane.HORIZONTAL) {
				Bridge bridge = new Bridge();
				bridge.way = way;
				bridges.add(bridge);
			}
			a.around(10, 2, 30, (x, z) -> gear(x, TOP - 26 + a.random.nextInt(46), z, 6 + a.random.nextInt(8)));
			a.around(7, 6, 32, (x, z) -> {
				// Chimneys
				int h = 34 + a.random.nextInt(24), y0 = TOP - 46;
				for (int y = y0; y < y0 + h; y++) {
					int yy = y;
					a.disc(x, z, 3.2 - (y - y0) / (double) h * 0.9, (px, pz) -> {
						if (Math.hypot(px - x, pz - z) > 1.6) a.mix(px, yy, pz, (yy - y0) % 11 == 0 ? "waxed_oxidized_copper" : "bricks*4 granite");
					});
				}
				a.set(x, y0 + h - 2, z, "campfire[lit=true,signal_fire=true]");
				a.set(x, y0 + h - 3, z, "hay_block");
			});
		}

		private void tower() {
			a.step(() -> {
				a.disc(0, 0, 5.4, (x, z) -> {
					double d = Math.hypot(x, z);
					a.mix(x, deck, z, d > 4.4 ? "waxed_cut_copper" : (x == 0 || z == 0) ? "polished_deepslate" : "smooth_quartz");
					for (int k = 1; k < 26; k++) if (d < 4.2 - k * 0.1) a.mix(x, deck - k, z, d > 3 - k * 0.1 ? (k % 6 == 0 ? BRASS : "bricks*3 deepslate_bricks") : "iron_block waxed_copper_block");
				});
				// Twelve marks of an hour, the big hand shows which bridge comes next.
				for (int i = 0; i < 12; i++) a.set((int) Math.round(Math.sin(Math.PI / 6 * i) * 4), deck, (int) Math.round(Math.cos(Math.PI / 6 * i) * 4), i % 3 == 0 ? "gold_block" : "raw_gold_block");
				hub(0, deck + 1, 0);
				chest(3, deck + 1, 3, 1);
				for (int[] c : new int[][] {{-4, -2}, {4, -2}, {-2, 4}}) {
					a.set(c[0], deck + 1, c[1], "waxed_copper_block");
					a.set(c[0], deck + 2, c[1], "waxed_copper_bulb[lit=true]");
				}
			});
			a.step(() -> gear(0, deck - 15, 0, 12));
		}

		/** A wheel with teeth and spokes, flat in the air. */
		private void gear(int cx, int y, int cz, int radius) {
			String metal = a.random.nextBoolean() ? "waxed_weathered_cut_copper*2 waxed_oxidized_cut_copper" : BRASS;
			a.disc(cx, cz, radius + 1.5, (x, z) -> {
				double dx = x - cx, dz = z - cz, d = Math.hypot(dx, dz), angle = Math.atan2(dx, dz);
				boolean tooth = d > radius - 0.5 && Math.sin(angle * radius) > 0.1;
				boolean rim = d <= radius && d > radius - 2.4;
				boolean spoke = d <= radius && Math.abs(Math.sin(angle * 3)) * d < 1.1;
				if (tooth || rim || spoke || d < 2.2) for (int k = 0; k < 2; k++) if (a.air(x, y + k, z)) a.mix(x, y + k, z, d < 1.5 ? "iron_block" : metal);
			});
		}

		private int step() {
			return Math.max(5, (int) (9 / pace()));
		}

		@Override
		public void tick(int now) {
			int step = step();
			if (now % step == 0) for (Lift lift : lifts) {
				if (now / step % 26 < 5 && lift.y == lift.low) continue;
				ride(lift);
			}
			int turn = (int) (20 * 15 / pace());
			if (now % turn == turn - 40) {
				Bridge next = bridges.get((beat + 1) % 4);
				kit().beam(Vec3.atCenterOf(a.at(0, deck + 1, 0)), Vec3.atCenterOf(a.at(0, deck + 1, 0).relative(next.way, 6)), 0xFFC23D, 40);
				for (int i = 0; i < 4; i++) round.toys().later(null, i * 10, () -> kit().sound(a.centre(deck), SoundEvents.NOTE_BLOCK_HAT, 3, 0.7F));
			}
			if (now % turn == 0) {
				beat++;
				for (int i = 0; i < 4; i++) bridges.get(i).opening = i == beat % 4 || i == (beat + 3) % 4;
				kit().sound(a.centre(deck), SoundEvents.BELL_BLOCK, 3, 0.6F);
			}
			if (now % 5 == 0) bridges.forEach(this::slide);
		}

		private void ride(Lift lift) {
			if (lift.y >= lift.high) lift.way = -1;
			if (lift.y <= lift.low) lift.way = 1;
			List<BlockPos> plate = new ArrayList<>();
			for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) for (int k = 0; k < 4; k++) {
				BlockPos pos = a.at(lift.x + dx, lift.y + k, lift.z + dz);
				if (kit().solid(pos) && kit().soft(pos)) plate.add(pos);
				else if (k > 0) break;
			}
			if (plate.isEmpty()) return;
			kit().shift(plate, lift.way > 0 ? Direction.UP : Direction.DOWN);
			lift.y += lift.way;
		}

		/** The whole bridge slides, and a new piece comes out of the tower behind it. */
		private void slide(Bridge bridge) {
			int full = (int) a.ring - 9;
			if (bridge.opening ? bridge.out >= full : bridge.out <= 0) return;
			Direction side = bridge.way.getClockWise();
			BlockPos root = a.at(0, deck, 0).relative(bridge.way, 6);
			List<BlockPos> plates = new ArrayList<>();
			for (int i = 0; i < bridge.out; i++) for (int s = -1; s <= 1; s++) {
				BlockPos pos = root.relative(bridge.way, i).relative(side, s);
				if (a.level.getBlockState(pos).is(GRATE) || a.level.getBlockState(pos).is(PLATE)) plates.add(pos);
			}
			if (bridge.opening) {
				kit().shift(plates, bridge.way);
				bridge.out++;
				round.toys().later(null, 3, () -> {
					for (int s = -1; s <= 1; s++) kit().place(root.relative(side, s), (s == 0 ? GRATE : PLATE).defaultBlockState());
				});
			} else {
				for (int s = -1; s <= 1; s++) {
					BlockPos first = root.relative(side, s);
					if (plates.remove(first)) a.level.setBlock(first, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
				}
				kit().shift(plates, bridge.way.getOpposite());
				bridge.out--;
			}
			if (bridge.out % 3 == 0) kit().sound(Vec3.atCenterOf(root), SoundEvents.PISTON_EXTEND, 0.8F, 0.6F);
		}

		/** The springs break: pillars start to pump up and down. */
		@Override
		public void sudden(int since) {
			if (since % 40 != 0) return;
			int[] span = a.span();
			for (int i = 0; i < a.pads.size(); i++) if ((since / 40 + i) % 3 != 0) round.happenings().lift(a.pads.get(i), span, round.random().nextInt(5) < 2 ? Direction.UP : Direction.DOWN);
		}
	}

	/** Somewhere behind the end. Gates of the same color belong together, until they change their minds. */
	static final class Abyss extends ArenaMap {
		private static final String[] COLORS = {"magenta", "cyan", "lime", "orange"};
		private static final int[] LIGHTS = {0xE05CFF, 0x4FE8E8, 0x8CFF5C, 0xFFA23D};
		private final List<BlockPos> gates = new ArrayList<>();
		private final Map<java.util.UUID, Integer> used = new HashMap<>();
		private int[] links;
		private int change = 20 * 45;

		@Override
		public int least() {
			return 18;
		}

		@Override
		public void build() {
			pillars("end_stone_bricks", "purpur_block*3 purpur_pillar", "obsidian*3 crying_obsidian end_stone*0.3", "obsidian*3 crying_obsidian blackstone");
			a.pillars((i, x, z, dx, dz) -> {
				if (dx == 0 && dz == 0) a.island(x, a.bottom(), z, 4, 12, "end_stone", "end_stone*3 obsidian");
			});
			a.step(() -> {
				a.island(0, TOP - 2, 0, 8, 20, "end_stone*4 end_stone_bricks", "end_stone*3 obsidian crying_obsidian*0.4");
				a.disc(0, 0, 4.6, (x, z) -> {
					double d = Math.hypot(x, z);
					a.mix(x, TOP - 2, z, d > 3.8 ? "purpur_pillar" : d < 1.6 ? "crying_obsidian" : "end_stone_bricks*3 purpur_block");
					for (int k = 1; k < 5; k++) a.set(x, TOP - 2 + k, z, "air");
				});
				hub(0, TOP - 1, 0);
				chest(0, TOP - 1, 4, 1);
			});
			// Eight islands on three levels, a gate on every one.
			for (int i = 0; i < 8; i++) {
				double angle = Math.PI * 2 * i / 8 + 0.4, r = i % 2 == 0 ? a.ring * 0.58 : a.ring * 1.12;
				int x = (int) Math.round(Math.sin(angle) * r), z = (int) Math.round(Math.cos(angle) * r), y = TOP + new int[] {-9, 5, -4, 9}[i % 4];
				int index = i;
				a.step(() -> {
					a.island(x, y, z, 3.4, 7, "end_stone", "end_stone*3 obsidian*0.6");
					a.disc(x, z, 2.5, (px, pz) -> {
						a.set(px, y, pz, Math.hypot(px - x, pz - z) > 1.5 ? "obsidian" : "end_stone_bricks");
						for (int k = 1; k < 4; k++) a.set(px, y + k, pz, "air");
					});
					gates.add(a.at(x, y, z));
					if (index % 2 == 1) a.set(x + 2, y + 1, z, "end_rod[facing=up]");
					spots.add(a.at(x - 2, y + 1, z));
					if (index % 4 == 3) chest(x, y + 1, z + 2, 2);
				});
			}
			a.around(12, 0, 34, (x, z) -> {
				int y = TOP - 34 + a.random.nextInt(60);
				double r = 5 + a.random.nextDouble() * 7;
				a.island(x, y, z, r, r * 1.6, "end_stone", "end_stone*4 obsidian*0.5");
				if (a.random.nextInt(3) == 0) {
					int h = 14 + a.random.nextInt(18);
					for (int k = 1; k <= h; k++) {
						int kk = k;
						a.disc(x, z, 2.6, (px, pz) -> a.set(px, y + kk, pz, kk == h ? "crying_obsidian" : "obsidian"));
					}
					a.set(x, y + h + 1, z, "end_rod[facing=up]");
				} else {
					chorus(x, y + 1, z, 5);
				}
			});
			a.step(() -> {
				// The broken gate: a ring so large that it only makes sense from here.
				double r = 34;
				double far = a.outside() + 40;
				for (double t = 0.7; t < Math.PI * 2 - 0.5; t += 0.02) {
					int x = (int) Math.round(Math.cos(t) * r), y = TOP + 4 + (int) Math.round(Math.sin(t) * r);
					if (a.noise(t * 4, 2, 0) > 0.42) continue;
					for (int w = 0; w < 4; w++) for (int d = 0; d < 3; d++) a.add(x + (int) Math.round(Math.cos(t) * w), y + (int) Math.round(Math.sin(t) * w), -(int) far + d, w == 0 ? "crying_obsidian" : a.pick("purpur_block*3 purpur_pillar obsidian*2", x, y, d));
				}
			});
		}

		private void chorus(int x, int y, int z, int left) {
			for (int k = 0; k < 2 + a.random.nextInt(3); k++) a.add(x, y++, z, "purpur_pillar");
			if (left <= 0) {
				a.add(x, y, z, "end_rod[facing=up]");
				return;
			}
			int[][] ways = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
			for (int i = 0; i < 1 + a.random.nextInt(2); i++) {
				int[] w = ways[a.random.nextInt(4)];
				a.add(x + w[0], y - 1, z + w[1], "purpur_block");
				chorus(x + w[0], y, z + w[1], left - 2);
			}
		}

		@Override
		public void start() {
			links = new int[gates.size()];
			shuffle();
		}

		private void shuffle() {
			List<Integer> order = new ArrayList<>();
			for (int i = 0; i < gates.size(); i++) order.add(i);
			java.util.Collections.shuffle(order, round.random());
			for (int i = 0; i + 1 < order.size(); i += 2) {
				links[order.get(i)] = order.get(i + 1);
				links[order.get(i + 1)] = order.get(i);
				for (int k = 0; k < 2; k++) {
					BlockPos gate = gates.get(order.get(i + k));
					for (BlockPos pos : BlockPos.betweenClosed(gate.offset(-1, 0, -1), gate.offset(1, 0, 1))) {
						a.level.setBlock(pos, a.state(pos.equals(gate) ? "sea_lantern" : COLORS[i / 2 % 4] + "_stained_glass"), Block.UPDATE_CLIENTS);
					}
				}
			}
		}

		private int color(int gate) {
			String name = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(a.level.getBlockState(gates.get(gate).north()).getBlock()).getPath();
			for (int i = 0; i < 4; i++) if (name.startsWith(COLORS[i])) return LIGHTS[i];
			return 0xFFFFFF;
		}

		@Override
		public void tick(int now) {
			if (now == change - 60) {
				round.announce("portals");
				round.match().sound(SoundEvents.PORTAL_TRIGGER, 0.4F, 1.4F);
			}
			if (now >= change) {
				change = now + (int) (20 * 40 / pace());
				shuffle();
				for (int i = 0; i < gates.size(); i++) kit().ring(Vec3.atCenterOf(gates.get(i)).add(0, 0.6, 0), 3, color(i), 14);
				round.match().sound(SoundEvents.END_PORTAL_FRAME_FILL, 1, 0.7F);
			}
			for (int i = 0; i < gates.size(); i++) {
				Vec3 at = Vec3.atBottomCenterOf(gates.get(i).above());
				if (now % 5 == 0) kit().particles(ParticleTypes.PORTAL, at.add(0, 0.6, 0), 4, 0.6, 0.5);
				for (LivingEntity e : kit().living(at.add(0, 0.8, 0), 1.35)) {
					if (!e.onGround() || used.getOrDefault(e.getUUID(), 0) > now) continue;
					used.put(e.getUUID(), now + 50);
					Vec3 to = Vec3.atBottomCenterOf(gates.get(links[i]).above());
					kit().sound(at, SoundEvents.ENDERMAN_TELEPORT, 0.8F, 1.3F);
					e.teleportTo(to.x, to.y, to.z);
					e.fallDistance = 0;
					kit().sound(to, SoundEvents.ENDERMAN_TELEPORT, 0.8F, 0.8F);
					kit().particles(ParticleTypes.REVERSE_PORTAL, to.add(0, 1, 0), 40, 0.4, 0.1);
				}
			}
		}

		/** Island after island is swallowed. */
		@Override
		public void sudden(int since) {
			change = Math.min(change, round.match().runningTicks() + 200);
			if (since % 240 != 200 || gates.size() <= 2) return;
			BlockPos lost = gates.get((since / 240) % gates.size());
			kit().mark(Vec3.atBottomCenterOf(lost.above()), 4, 0xE05CFF, 50);
			round.toys().later(null, 50, () -> {
				kit().sound(Vec3.atCenterOf(lost), SoundEvents.ENDER_DRAGON_GROWL, 0.8F, 0.6F);
				for (BlockPos pos : BlockPos.betweenClosed(lost.offset(-5, -8, -5), lost.offset(5, 1, 5))) if (!pos.closerThan(lost, 1.9) && round.random().nextInt(3) > 0) kit().loosen(pos.immutable(), new Vec3(0, -0.1, 0));
			});
		}
	}

	/** A square high above the clouds, large enough for everybody. For now. */
	static final class Collapse extends ArenaMap {
		/** Centre of a part of the ground and all blocks that go down with it. */
		private record Part(Vec3 middle, List<BlockPos> blocks) {
		}

		private final List<Part> parts = new ArrayList<>();
		private int next = 20 * 25;

		@Override
		public int least() {
			return 13;
		}

		@Override
		public void build() {
			int y = TOP - 3;
			double wide = a.ring + 5;
			int count = Math.max(14, (int) (wide * wide / 34));
			List<double[]> seeds = new ArrayList<>();
			for (int i = 0; i < count; i++) {
				// Sunflower points: even, but without rows.
				double r = wide * Math.sqrt((i + 0.5) / count), angle = i * 2.39996;
				seeds.add(new double[] {Math.sin(angle) * r, Math.cos(angle) * r});
				parts.add(new Part(new Vec3(Math.sin(angle) * r + 0.5, y + 1, Math.cos(angle) * r + 0.5 + Arena.Z), new ArrayList<>()));
			}
			a.step(() -> a.disc(0, 0, wide, (x, z) -> {
				int best = 0;
				double d1 = 1e9, d2 = 1e9;
				for (int i = 0; i < seeds.size(); i++) {
					double dx = x - seeds.get(i)[0] + a.noise(x * 0.4, 1, z * 0.4) * 1.6, dz = z - seeds.get(i)[1] + a.noise(x * 0.4, 5, z * 0.4) * 1.6, d = Math.hypot(dx, dz);
					if (d < d1) {
						d2 = d1;
						d1 = d;
						best = i;
					} else if (d < d2) {
						d2 = d;
					}
				}
				boolean seam = d2 - d1 < 0.8;
				double r = Math.hypot(x, z);
				String tile = seam ? "cracked_stone_bricks cobblestone gravel*0.4" : Math.abs(r - a.ring * 0.5) < 1.1 ? "polished_diorite*3 calcite" : r < 4.5 ? "chiseled_stone_bricks polished_diorite*3" : (x + z & 3) == 0 ? "stone_bricks mossy_stone_bricks" : "stone_bricks*3 andesite mossy_stone_bricks*0.6 cracked_stone_bricks*0.6";
				int thick = 1 + (int) (2 + a.noise(x * 0.3, 2, z * 0.3) * 2);
				for (int k = 0; k <= thick; k++) {
					a.mix(x, y - k, z, k == 0 ? tile : "stone*2 cobblestone andesite dirt");
					parts.get(best).blocks.add(a.at(x, y - k, z));
				}
			}));
			pillars("smooth_stone", "polished_andesite*2 chiseled_stone_bricks", "stone_bricks*3 andesite*2 cracked_stone_bricks", "stone*2 cobblestone andesite");
			a.step(() -> {
				// Remains of a town: fountain, corners of houses, lamps.
				a.disc(0, 0, 3, (x, z) -> {
					double d = Math.hypot(x, z);
					if (d > 2.1) a.set(x, y + 1, z, "stone_brick_wall");
				});
				hub(0, y + 1, 0);
				for (int i = 0; i < 7; i++) {
					double angle = Math.PI * 2 * i / 7 + 0.5, r = a.ring * 0.55;
					int x = (int) Math.round(Math.sin(angle) * r), z = (int) Math.round(Math.cos(angle) * r);
					int dx = x > 0 ? -1 : 1, dz = z > 0 ? -1 : 1;
					for (int k = 0; k < 4; k++) for (int h = 1; h <= 4 - k - i % 2; h++) {
						a.mix(x + dx * k, y + h, z, "bricks*2 mud_bricks*2 packed_mud");
						a.mix(x, y + h, z + dz * k, "bricks*2 mud_bricks*2 packed_mud");
					}
					if (i % 3 == 0) chest(x + dx, y + 1, z + dz, i == 0 ? 2 : 1);
					else spots.add(a.at(x + dx, y + 1, z + dz));
				}
				for (int i = 0; i < 5; i++) {
					double angle = Math.PI * 2 * i / 5;
					int x = (int) Math.round(Math.sin(angle) * 6), z = (int) Math.round(Math.cos(angle) * 6);
					a.box(x, y + 1, z, x, y + 3, z, "polished_blackstone_wall");
					a.set(x, y + 4, z, "lantern");
				}
			});
			// Other pieces of the town that are already on their way down.
			a.around(14, -3, 34, (x, z) -> {
				int yy = TOP - 30 + a.random.nextInt(44);
				a.island(x, yy, z, 4 + a.random.nextDouble() * 4, 7, "stone_bricks*2 cobblestone grass_block", "stone*3 cobblestone dirt");
				int h = 5 + a.random.nextInt(9);
				for (int k = 1; k <= h; k++) for (int s = 0; s < 5; s++) if (a.random.nextInt(h + 2) >= k - 1) {
					a.mix(x - 2 + s, yy + k, z - 2, s == 2 && k % 4 > 1 ? "glass_pane" : "bricks*2 mud_bricks deepslate_bricks*0.5");
					a.mix(x - 2, yy + k, z - 2 + s, "bricks*2 mud_bricks deepslate_bricks*0.5");
				}
			});
		}

		@Override
		public void tick(int now) {
			if (now < next || parts.isEmpty()) return;
			next = now + (int) ((round.sudden() ? 50 : 20 * 9) / pace());
			// From the outside in, with a bit of chance, so that the middle lasts longest.
			parts.sort(java.util.Comparator.comparingDouble(p -> -p.middle.distanceTo(a.centre(p.middle.y)) + round.random().nextDouble() * 9));
			fall(parts.removeFirst());
			if (parts.size() > 12 && now > 20 * 90) fall(parts.removeFirst());
		}

		private void fall(Part part) {
			kit().mark(part.middle.add(0, 0.1, 0), 3, 0xFF5146, 50);
			round.toys().go(null, t -> {
				if (t % 10 == 0 && t < 50) {
					kit().sound(part.middle, Kit.noise("block.stone.break"), 1.6F, 0.5F + t * 0.008F);
					for (BlockPos pos : part.blocks) if (pos.getY() == TOP - 3) a.level.destroyBlockProgress(pos.hashCode(), pos, t / 6);
				}
				if (t < 50) return false;
				kit().sound(part.middle, SoundEvents.GENERIC_EXPLODE, 0.8F, 0.5F);
				kit().shake(part.middle, 30, 0.5F);
				for (BlockPos pos : part.blocks) {
					a.level.destroyBlockProgress(pos.hashCode(), pos, -1);
					// Everything that stood on it comes along.
					for (int k = pos.getY() == TOP - 3 ? 4 : 0; k >= 0; k--) {
						BlockPos up = pos.above(k);
						if (a.level.getBlockState(up).hasBlockEntity()) kit().shatter(up);
						else if (k == 0 && pos.getY() < TOP - 3 && pos.hashCode() % 3 != 0) kit().shatter(up);
						else kit().loosen(up, new Vec3(0, -0.05 - (pos.hashCode() & 7) * 0.02, 0));
					}
				}
				return true;
			});
		}
	}
}
