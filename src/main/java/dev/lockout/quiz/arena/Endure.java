package dev.lockout.quiz.arena;

import dev.lockout.quiz.Candidate;
import dev.lockout.quiz.Props;
import dev.lockout.quiz.Site;
import dev.lockout.quiz.Stagecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.entity.projectile.throwableitemprojectile.Snowball;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Seconds count. The hall gets more and more unpleasant. */
final class Endure extends Game {
	enum Danger {BEES, ARROWS, SHRINK, CRUMBLE, SNOW, FLOOD, DROWN, MAZE, ANVILS, LASER, FIREBALLS, GEYSER}

	private final Danger danger;
	private final String kit;
	private final int longest;
	private final List<Entity> shots = new ArrayList<>();
	private final Map<BlockPos, Integer> cracks = new HashMap<>();
	private final List<double[]> falling = new ArrayList<>();
	private double edge = 14.5;
	private final int[] rest = new int[2];
	private int water;
	private Entity beam, beam2;
	private Mob hunter;

	Endure(Danger danger, String kit, int longest) {
		this.danger = danger;
		this.kit = kit;
		this.longest = longest;
	}

	@Override
	public Stagecraft set() {
		return switch (danger) {
			case BEES -> Sets.of("farm");
			case ARROWS -> Sets.of("jungle", "arrows", s -> s.step(() -> {
				for (int i = 0; i < 20; i++) {
					Vec3 p = circle(i, 20, 13, 0);
					int x = (int) Math.round(p.x), z = (int) Math.round(p.z);
					s.box(x, 0, z, x, 3, z, "chiseled_stone_bricks");
					s.set(x, 1, z, "dispenser");
				}
			}));
			case SHRINK, CRUMBLE, SNOW -> Sets.of(danger == Danger.SNOW ? "clouds" : "nether", "disc" + danger, s -> {
				if (danger != Danger.SNOW) pit(s, "lava");
				Sets.disc(s, 9, danger == Danger.SNOW ? -1 : 5, danger == Danger.CRUMBLE ? "cut_sandstone*4 sandstone" : danger == Danger.SNOW ? "snow_block" : "blackstone*2 gilded_blackstone polished_blackstone");
			});
			case FLOOD, DROWN -> Sets.of("tank", "box" + danger, s -> s.step(() -> {
				s.walls(-6, 0, -6, 6, 16, 6, "glass");
				s.box(-5, 0, -5, 5, 0, 5, "prismarine");
				if (danger == Danger.DROWN) {
					s.box(-5, 1, -5, 5, 9, 5, "water");
					s.box(-5, 10, -5, 5, 10, 5, "glass");
				} else {
					for (int[] b : new int[][] {{-3, -3, 2}, {3, 2, 4}, {-2, 3, 6}, {2, -3, 8}}) s.box(b[0], 1, b[1], b[0], b[2], b[1], "prismarine_bricks");
				}
			}));
			case MAZE -> Sets.of("maze", "maze", Endure::hedges);
			case ANVILS -> Sets.of("factory");
			case LASER -> Sets.of("future");
			case FIREBALLS -> Sets.of("end");
			case GEYSER -> Sets.of("nether", "geyser", s -> Sets.disc(s, 13, -1, "blackstone*3 basalt"));
		};
	}

	private static void pit(Site s, String liquid) {
		s.slices(-31, 30, x -> {
			for (int z = -31; z <= 30; z++) if (Math.hypot(x, z) < 17) {
				s.set(x, -1, z, liquid);
				s.set(x, -2, z, "netherrack");
			}
		});
	}

	private static void hedges(Site s) {
		s.step(() -> {
			// A grid of cells with walls. Enough gaps that there is never a dead end without a way round.
			for (int x = -13; x <= 13; x++) for (int z = -13; z <= 13; z++) {
				boolean wx = Math.floorMod(x + 13, 4) == 0, wz = Math.floorMod(z + 13, 4) == 0;
				if (!wx && !wz) continue;
				boolean edge = Math.abs(x) == 13 || Math.abs(z) == 13;
				boolean corner = wx && wz;
				int cx = Math.floorDiv(x + 13, 4), cz = Math.floorDiv(z + 13, 4);
				if (!edge && !corner && s.hash(cx, wx ? 1 : 2, cz) > 0.42) continue;
				for (int y = 0; y < 3; y++) s.set(x, y, z, "dark_oak_leaves[persistent=true]*3 azalea_leaves[persistent=true]");
			}
			for (int x = -11; x <= 11; x += 8) for (int z = -11; z <= 11; z += 8) s.set(x, -1, z, "shroomlight");
		});
	}

	@Override
	public int length() {
		return longest * 20;
	}

	@Override
	protected Vec3 spawn(int index, int count) {
		return switch (danger) {
			case SHRINK, CRUMBLE -> new Vec3(0, 6, 0);
			case FLOOD, DROWN -> new Vec3(0, 1, 0);
			case MAZE -> new Vec3(-11, 0, 11);
			default -> Vec3.ZERO;
		};
	}

	@Override
	protected Vec3 look() {
		return new Vec3(0, 0, -20);
	}

	@Override
	protected void equip(Candidate c, ServerPlayer p) {
		give(p, kit);
	}

	@Override
	protected void begin() {
		if (danger == Danger.SHRINK) {
			Vec3 last = circle(random.nextDouble() * 6.28, 5.5, 0);
			rest[0] = (int) Math.round(last.x);
			rest[1] = (int) Math.round(last.z);
		}
		if (danger == Danger.MAZE) {
			hunter = mob("ravager", 11, 0, -11);
			hunter.setNoAi(true);
		}
		if (danger == Danger.LASER) {
			beam = showBlock("red_stained_glass", 0, 0.2, 0, 0.35, 0.35, 0.35);
			beam2 = showBlock("light_blue_stained_glass", 0, 1.45, 0, 0.35, 0.35, 0.35);
		}
	}

	@Override
	protected double floor() {
		return danger == Danger.SHRINK || danger == Danger.CRUMBLE ? 1.5 : danger == Danger.SNOW ? -5 : -12;
	}

	@Override
	protected boolean hurts(Candidate c, ServerPlayer p, DamageSource source) {
		return danger != Danger.SNOW && danger != Danger.CRUMBLE;
	}

	@Override
	protected void run() {
		Candidate c = players.getFirst();
		ServerPlayer p = body(c);
		clock();
		sweepItems();
		if (p == null) return;
		Vec3 me = local(p.position());
		if (danger != Danger.DROWN && danger != Danger.FLOOD && Math.hypot(me.x, me.z) > 19.5) {
			// Running away is not surviving.
			Vec3 back = me.multiply(1, 0, 1).normalize().scale(-0.6);
			dev.lockout.game.Abilities.push(p, new Vec3(back.x, 0.2, back.z));
		}
		switch (danger) {
			case BEES -> {
				if (age % 60 == 1 && things.size() < 24) for (int i = 0; i < 2 + age / 400; i++) {
					Vec3 at = circle(random.nextDouble() * 6.28, 13, 3);
					mob("bee", at.x, at.y, at.z);
				}
				List<Mob> bees = things.stream().filter(e -> e instanceof Mob && e.isAlive()).map(e -> (Mob) e).toList();
				hunt(bees);
			}
			case ARROWS -> {
				if (age % Math.max(4, 26 - age / 40) == 0) {
					Vec3 from = circle(random.nextInt(20), 20, 12.2, 1.5);
					arrow(from, p, 1.5F, 6);
				}
			}
			case SNOW -> {
				if (age % Math.max(4, 22 - age / 45) == 0) {
					Vec3 from = circle(random.nextDouble() * 6.28, 17, 2 + random.nextDouble() * 3);
					Snowball ball = new Snowball(EntityTypes.SNOWBALL, level);
					ball.setPos(at(from.x, from.y, from.z));
					Vec3 aim = p.position().add(0, 1, 0).subtract(ball.position());
					ball.shoot(aim.x, aim.y + 0.8, aim.z, 1.5F, 3);
					level.addFreshEntity(ball);
					keep(ball);
					shots.add(ball);
				}
				shots.removeIf(e -> {
					if (e.isRemoved()) return true;
					if (!touches((Projectile) e, p.getBoundingBox().inflate(0.25))) return false;
					Vec3 push = e.getDeltaMovement().multiply(1, 0, 1).normalize().scale(0.85 + age / 1200.0);
					dev.lockout.game.Abilities.push(p, p.getDeltaMovement().add(push.x, 0.32, push.z));
					Props.puff(level, ParticleTypes.SNOWFLAKE, e.position(), 14, 0.2, 0.1);
					e.discard();
					return true;
				});
			}
			case SHRINK -> {
				// What is left at the end does not lie in the middle, so nobody can simply wait there.
				if (age % 50 == 0 && edge > 1) {
					edge -= 0.8;
					site.ring(rest[0], rest[1], edge, edge + 1.6, (x, z) -> site.set(x, 5, z, "air"));
					noise(0, 5, 0, "block.stone.break", 1.5, 0.6);
				}
				if (age % 50 == 25) site.ring(rest[0], rest[1], edge - 0.8, edge + 1.6, (x, z) -> {
					if (!site.air(x, 5, z)) site.set(x, 5, z, "magma_block");
				});
			}
			case CRUMBLE -> {
				for (double dx = -0.29; dx <= 0.3; dx += 0.58) for (double dz = -0.29; dz <= 0.3; dz += 0.58) {
					BlockPos under = BlockPos.containing(p.getX() + dx, p.getY() - 0.4, p.getZ() + dz);
					if (p.onGround() && !level.getBlockState(under).isAir()) cracks.putIfAbsent(under.immutable(), age + Math.max(8, 26 - age / 60));
				}
				cracks.entrySet().removeIf(e -> {
					int left = e.getValue() - age;
					BlockPos l = local(e.getKey());
					if (left == 8) site.set(l.getX(), l.getY(), l.getZ(), "red_sand");
					if (left > 0) return false;
					site.set(l.getX(), l.getY(), l.getZ(), "air");
					noise(l.getX(), l.getY(), l.getZ(), "block.sand.break", 0.8, 0.9);
					return true;
				});
				// Whole pieces go as well, so that nobody can jump on the spot forever.
				if (age % 14 == 0) {
					int x = random.nextInt(19) - 9, z = random.nextInt(19) - 9;
					if (!site.air(x, 5, z)) cracks.putIfAbsent(site.at(x, 5, z), age + 20);
				}
			}
			case FLOOD -> {
				if (age % 55 == 0 && water < 14) {
					water++;
					for (int x = -5; x <= 5; x++) for (int z = -5; z <= 5; z++) if (site.air(x, water, z)) site.set(x, water, z, "water");
				}
				if (water > 9 && age % 40 == 0) {
					// The lid comes down.
					int lid = Math.max(water, 16 - (water - 9));
					for (int x = -5; x <= 5; x++) for (int z = -5; z <= 5; z++) site.set(x, lid, z, "glass");
				}
			}
			case MAZE -> {
				if (age == 40) hunter.setNoAi(false);
				if (hunter != null) hunt(List.of(hunter));
				if (hunter != null && age > 40 && hunter.distanceToSqr(p) < 5) failed = true;
			}
			case ANVILS -> {
				if (age % Math.max(3, 16 - age / 60) == 0) {
					boolean aimed = random.nextInt(3) == 0;
					double x = aimed ? me.x + p.getDeltaMovement().x * 10 : random.nextInt(25) - 12, z = aimed ? me.z : random.nextInt(25) - 12;
					Entity shadow = showBlock("red_stained_glass", x, 0.02, z, 1.6, 0.03, 1.6);
					Entity anvil = showBlock("anvil", x, 19, z, 1.4, 1.4, 1.4);
					falling.add(new double[] {x, z, 19, 0, shadow.getId(), anvil.getId()});
				}
				falling.removeIf(f -> {
					f[3] += 0.035;
					f[2] -= f[3];
					Entity anvil = level.getEntity((int) f[5]), shadow = level.getEntity((int) f[4]);
					if (anvil != null) move(anvil, f[0], Math.max(0, f[2]), f[1]);
					if (f[2] > 0) return false;
					noise(f[0], 0, f[1], "block.anvil.land", 0.5, 0.8 + random.nextDouble() * 0.3);
					Props.puff(level, ParticleTypes.CLOUD, at(f[0], 0.2, f[1]), 8, 0.4, 0.05);
					if (Math.abs(me.x - f[0]) < 0.95 && Math.abs(me.z - f[1]) < 0.95 && me.y < 1.5) p.hurtServer(level, level.damageSources().generic(), 9);
					if (anvil != null) anvil.discard();
					if (shadow != null) shadow.discard();
					return true;
				});
			}
			case LASER -> {
				Beams.turn(this, p, beam, age * (0.022 + age / 90000.0), 16, 0.2, 0.35);
				if (age > 200) Beams.turn(this, p, beam2, -age * (0.019 + age / 100000.0), 16, 1.35, 0.35);
			}
			case FIREBALLS -> {
				if (age % Math.max(9, 40 - age / 40) == 0) {
					Vec3 from = circle(random.nextDouble() * 6.28, 24, 13);
					Vec3 start = at(from.x, from.y, from.z), aim = p.position().add(p.getDeltaMovement().multiply(12, 0, 12)).subtract(start).normalize();
					var ball = new net.minecraft.world.entity.projectile.hurtingprojectile.SmallFireball(level, start.x, start.y, start.z, aim.scale(1.2));
					level.addFreshEntity(ball);
					keep(ball);
					noise(from.x, from.y, from.z, "entity.blaze.shoot", 1.4, 1);
				}
				if (age % 10 == 0) p.clearFire();
			}
			case GEYSER -> {
				if (age % Math.max(6, 24 - age / 60) == 0) {
					double x = random.nextInt(3) == 0 ? me.x : random.nextInt(25) - 12, z = random.nextInt(3) == 0 ? me.z : random.nextInt(25) - 12;
					Entity mark = showBlock("magma_block", x, -0.05, z, 2.4, 0.1, 2.4);
					falling.add(new double[] {x, z, age + 28, 0, mark.getId()});
				}
				falling.removeIf(f -> {
					if (age < f[2]) return false;
					Props.puff(level, ParticleTypes.FLAME, at(f[0], 1.5, f[1]), 40, 0.5, 0.08);
					Props.puff(level, ParticleTypes.LAVA, at(f[0], 0.5, f[1]), 12, 0.5, 0);
					noise(f[0], 0, f[1], "entity.blaze.shoot", 0.7, 0.7);
					if (Math.abs(me.x - f[0]) < 1.4 && Math.abs(me.z - f[1]) < 1.4 && me.y < 3) p.hurtServer(level, level.damageSources().generic(), 6);
					if (age < f[2] + 8) return false;
					Entity mark = level.getEntity((int) f[4]);
					if (mark != null) mark.discard();
					return true;
				});
			}
			default -> {
			}
		}
	}

	private void arrow(Vec3 from, ServerPlayer p, float speed, float spread) {
		Arrow arrow = new Arrow(EntityTypes.ARROW, level);
		arrow.setPos(at(from.x, from.y, from.z));
		Vec3 aim = p.position().add(0, 1, 0).subtract(arrow.position());
		arrow.shoot(aim.x, aim.y + aim.horizontalDistance() * 0.12, aim.z, speed, spread);
		arrow.setBaseDamage(1.8);
		level.addFreshEntity(arrow);
		keep(arrow);
		noise(from.x, from.y, from.z, "block.dispenser.launch", 0.7, 1.1);
	}
}
