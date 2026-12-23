package dev.lockout.quiz.arena;

import dev.lockout.quiz.Candidate;
import dev.lockout.quiz.Facts;
import dev.lockout.quiz.Props;
import dev.lockout.quiz.Stagecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** As many as possible before the clock runs out. */
final class Quick extends Game {
	enum Task {TARGETS, MOVING, CHICKENS, SHEAR, FISH, CARVE, CATCH, SORT, MINE, BUTTONS, CANDLES, FIND, COPY, FLOWERS, MILK, DIG, FEED, WHACK}

	private static final String[] LAMPS = {"red", "yellow", "lime", "light_blue", "magenta"};
	private final Task task;
	private final int seconds;
	private final String tool;
	private final List<Entity> marks = new ArrayList<>();
	private final List<double[]> paths = new ArrayList<>();
	private final List<BlockPos> spots = new ArrayList<>();
	private String wanted = "";
	private BlockPos lit;
	private int litUntil;

	Quick(Task task, String tool, int seconds) {
		this.task = task;
		this.tool = tool;
		this.seconds = seconds;
	}

	@Override
	public Stagecraft set() {
		return switch (task) {
			case TARGETS, MOVING -> Sets.of("western", "range", s -> s.step(() -> {
				s.box(-9, 0, 9, 9, 0, 9, "stripped_spruce_wood");
				for (int y = 0; y < 3; y++) s.box(-13, y * 3, -9 - y * 3, 13, y * 3, -9 - y * 3, "spruce_planks");
			}));
			case CHICKENS, SORT -> Sets.of(task == Task.SORT ? "farm" : "coop", "pens" + task, s -> s.step(() -> {
				fence(s, -4, -14, 4, -8, "oak_fence");
				if (task == Task.SORT) {
					fence(s, -15, -4, -9, 4, "birch_fence");
					fence(s, 9, -4, 15, 4, "dark_oak_fence");
				}
			}));
			case SHEAR, MILK, FEED -> Sets.of("farm", "meadow", s -> s.step(() -> fence(s, -13, -13, 13, 13, "oak_fence")));
			case FISH -> Sets.of("harbour", "pond", s -> s.step(() -> {
				s.box(-8, -4, -8, 8, -4, 8, "sand");
				s.box(-8, -3, -8, 8, -1, 8, "water");
				s.walls(-9, -4, -9, 9, -1, 9, "spruce_planks");
				for (int x = -8; x <= 8; x += 4) s.box(x, -1, -8, x, -1, 8, "spruce_planks");
			}));
			case CARVE -> Sets.of("farm", "pumpkins", s -> s.step(() -> {
				for (int x = -9; x <= 9; x += 2) for (int z = -9; z <= 5; z += 2) s.set(x, 0, z, "pumpkin");
			}));
			case CATCH -> Sets.of("clouds", "deck", s -> Sets.disc(s, 9, -1, "smooth_quartz white_concrete"));
			case MINE -> Sets.of("mine", "wall" + tool, s -> s.step(() -> {
				boolean axe = tool.contains("_axe"), dig = tool.contains("shovel");
				String b = axe ? "oak_log*3 birch_log spruce_log" : dig ? "dirt*3 gravel sand clay" : "stone*4 andesite coal_ore cobblestone";
				s.box(-7, 0, -9, 7, 3, -3, b);
			}));
			case BUTTONS, WHACK -> Sets.of("future", "panel" + task, s -> s.step(() -> {
				s.box(-5, 0, -7, 5, 6, -7, "iron_block gray_concrete");
				for (BlockPos p : panel()) s.set(p.getX(), p.getY(), p.getZ(), "black_concrete");
			}));
			case CANDLES -> Sets.of("ballroom", "candles", s -> s.step(() -> {
				for (int x = -9; x <= 9; x += 2) for (int z = -9; z <= 5; z += 2) {
					s.set(x, 0, z, "smooth_quartz_slab[type=top]");
					s.set(x, 1, z, "white_candle[candles=1,lit=false]");
				}
			}));
			case FIND -> Sets.of("factory", "store", s -> s.step(() -> {
				for (int z = -11; z <= 5; z += 4) for (int x = -10; x <= 10; x++) if (Math.abs(x) > 1) {
					s.set(x, 0, z, "spruce_slab[type=top]");
					s.set(x, 2, z, "spruce_slab[type=top]");
					if (Math.abs(x) == 10 || Math.abs(x) == 2) s.box(x, 0, z, x, 3, z, "stripped_spruce_log");
				}
			}));
			case COPY -> Sets.of("yard", "copy", s -> s.step(() -> {
				s.box(-8, -1, -6, -2, -1, 0, "smooth_stone");
				s.box(2, -1, -6, 8, -1, 0, "white_concrete");
			}));
			case FLOWERS -> Sets.of("jungle", "flowers", s -> s.step(() -> {
				String[] f = {"poppy", "dandelion", "cornflower", "oxeye_daisy", "allium", "blue_orchid"};
				for (int x = -12; x <= 12; x++) for (int z = -12; z <= 10; z++) if (s.hash(x, 3, z) > 0.55) {
					s.set(x, -1, z, "grass_block");
					s.set(x, 0, z, f[(int) (s.hash(x, 4, z) * 5.99)]);
				}
			}));
			case DIG -> Sets.of("western", "treasure", s -> s.step(() -> {
				s.box(-9, -3, -9, 9, -3, 9, "sandstone");
				s.box(-9, -2, -9, 9, -1, 9, "sand");
			}));
		};
	}

	private static void fence(dev.lockout.quiz.Site s, int x0, int z0, int x1, int z1, String fence) {
		for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) {
			if (x != x0 && x != x1 && z != z0 && z != z1) continue;
			// Every pen is open on the side of the middle.
			boolean gate = z1 < 0 && z == z1 && Math.abs(x) <= 2 || x1 < 0 && x == x1 && Math.abs(z) <= 1 || x0 > 0 && x == x0 && Math.abs(z) <= 1;
			if (!gate) s.live(x, 0, z, fence);
		}
	}

	private static List<BlockPos> panel() {
		List<BlockPos> list = new ArrayList<>();
		for (int x = -4; x <= 4; x += 2) for (int y = 1; y <= 3; y++) list.add(new BlockPos(x, y, -7));
		return list;
	}

	@Override
	public int length() {
		return seconds * 20;
	}

	@Override
	protected Vec3 spawn(int index, int count) {
		return switch (task) {
			case TARGETS, MOVING -> new Vec3(0, 0, 11);
			case FISH -> new Vec3(0, 0, 11);
			case BUTTONS, WHACK -> new Vec3(0, 0, -4);
			case MINE -> new Vec3(0, 0, 0);
			case COPY -> new Vec3(0, 0, 3);
			default -> new Vec3(0, 0, task == Task.CARVE || task == Task.CANDLES || task == Task.FIND ? 8 : 0);
		};
	}

	@Override
	protected Vec3 look() {
		return new Vec3(0, 0, -30);
	}

	@Override
	protected void equip(Candidate c, ServerPlayer p) {
		give(p, tool);
	}

	@Override
	protected void begin() {
		switch (task) {
			case TARGETS -> {
				for (int i = 0; i < 6; i++) target(false);
			}
			case MOVING -> {
				for (int i = 0; i < 7; i++) target(true);
			}
			case CHICKENS -> herd("chicken", 14, 9);
			case SORT -> {
				herd("sheep", 5, 6);
				herd("pig", 5, 6);
				herd("cow", 5, 6);
				showText("Schafe", 0, 2.6, -11, 2, 0xFFFFFF);
				showText("Schweine", -12, 2.6, 0, 2, 0xFFB0C0);
				showText("Kühe", 12, 2.6, 0, 2, 0xD8B080);
			}
			case SHEAR -> herd("sheep", 26, 11);
			case MILK -> herd("cow", 22, 11);
			case FEED -> {
				herd("wolf", 6, 9);
				herd("sheep", 6, 9);
				herd("chicken", 6, 9);
				herd("pig", 6, 9);
			}
			case FISH -> {
				for (int i = 0; i < 26; i++) mob(new String[] {"cod", "salmon", "tropical_fish"}[i % 3], random.nextInt(14) - 7, -2, random.nextInt(14) - 7);
			}
			case FIND -> stock();
			case COPY -> model();
			case DIG -> {
				for (int x = -9; x <= 9; x++) for (int z = -9; z <= 9; z++) if (random.nextInt(4) == 0) site.set(x, -2, z, random.nextInt(5) == 0 ? "gold_block" : "raw_gold_block");
			}
			default -> {
			}
		}
	}

	private void herd(String type, int count, double radius) {
		for (int i = 0; i < count; i++) {
			Vec3 at = circle(random.nextDouble() * 6.28, 2 + random.nextDouble() * (radius - 2), 0);
			marks.add(mob(type, at.x, 0, at.z));
		}
	}

	private void target(boolean moving) {
		int row = random.nextInt(3);
		double x = random.nextInt(23) - 11, y = row * 3 + 1, z = -9 - row * 3;
		boolean gold = random.nextInt(6) == 0;
		marks.add(showBlock(gold ? "gold_block" : "target", x, y, z, 1.5, 1.5, 0.5));
		paths.add(new double[] {x, y, z, moving ? (random.nextBoolean() ? 1 : -1) * (0.09 + random.nextDouble() * 0.08) : 0, gold ? 2 : 1, 0});
	}

	private void stock() {
		List<String> items = new ArrayList<>(List.of("compass", "clock", "bucket", "saddle", "spyglass", "bone", "book", "egg", "feather", "shears", "lantern", "bell", "carrot", "bread", "cake", "map", "lead", "name_tag", "slime_ball",
				"blaze_rod", "gunpowder", "string", "emerald", "quartz", "brick", "paper", "sugar", "apple", "melon_slice", "pumpkin_pie", "glass_bottle", "flint", "charcoal", "bowl", "stick", "leather", "honeycomb", "ink_sac"));
		Collections.shuffle(items, random);
		int n = 0;
		for (int z = -11; z <= 5; z += 4) for (int x = -9; x <= 9; x += 2) for (int y = 0; y <= 2; y += 2) {
			if (Math.abs(x) < 3 || n >= items.size()) continue;
			Entity e = show(items.get(n++), x, y + 1.5, z, 0.8);
			marks.add(e);
			paths.add(new double[] {x, y + 1.5, z});
			stockNames.add(items.get(n - 1));
		}
		next();
	}

	private final List<String> stockNames = new ArrayList<>();

	private void next() {
		wanted = stockNames.isEmpty() ? "" : stockNames.get(random.nextInt(stockNames.size()));
		show.dirty();
	}

	private final List<BlockPos> plan = new ArrayList<>();

	/** Something small that looks like a building, in blocks the candidate has in the hand. */
	private void model() {
		String[] blocks = {"red_concrete", "yellow_concrete", "blue_concrete", "white_concrete"};
		for (int x = -7; x <= -3; x++) for (int z = -5; z <= -1; z++) {
			int h = (x == -7 || x == -3) && (z == -5 || z == -1) ? 3 : Math.floorMod(x + z + random.nextInt(2), 3);
			for (int y = 0; y < h; y++) {
				site.set(x, y, z, blocks[(y + Math.abs(x) + (random.nextInt(4) == 0 ? 1 : 0)) % 4]);
				plan.add(new BlockPos(x, y, z));
			}
		}
	}

	@Override
	public boolean mayPlace(Candidate c, ServerPlayer p, BlockPos pos) {
		BlockPos l = local(pos);
		return task == Task.COPY && l.getX() >= 3 && l.getX() <= 7 && l.getZ() >= -5 && l.getZ() <= -1 && l.getY() < 5;
	}

	@Override
	protected void run() {
		Candidate c = players.getFirst();
		ServerPlayer p = body(c);
		if (p == null) return;
		if (task != Task.SHEAR) sweepItems();
		else if (age % 40 == 0) sweepItems();
		Vec3 me = local(p.position());
		switch (task) {
			case TARGETS, MOVING -> {
				for (int i = 0; i < marks.size(); i++) {
					double[] t = paths.get(i);
					if (t[3] != 0) {
						t[0] += t[3];
						if (Math.abs(t[0]) > 12) t[3] = -t[3];
						move(marks.get(i), t[0], t[1], t[2]);
					}
				}
				for (Projectile shot : all(Projectile.class)) for (int i = 0; i < marks.size(); i++) {
					double[] t = paths.get(i);
					Vec3 m = at(t[0], t[1], t[2]);
					if (!touches(shot, new AABB(m.x - 0.9, m.y - 0.15, m.z - 0.5, m.x + 0.9, m.y + 1.65, m.z + 0.5))) continue;
					shot.discard();
					Props.puff(level, ParticleTypes.CRIT, m.add(0, 0.7, 0), 24, 0.4, 0.3);
					noise(t[0], t[1], t[2], "block.target.hit", 1, 1.2);
					add(c, (int) t[4]);
					marks.remove(i).discard();
					paths.remove(i);
					target(task == Task.MOVING);
					break;
				}
				if (age % 100 == 0 && p.getInventory().countItem(net.minecraft.world.item.Items.ARROW) < 16) p.getInventory().add(item(level, "arrow*32"));
			}
			case CHICKENS -> herdInto(c, p, me);
			case SORT -> herdInto(c, p, me);
			case CATCH -> {
				if (age % Math.max(7, 20 - age / 60) == 0) {
					boolean bad = random.nextInt(4) == 0;
					double x = random.nextInt(15) - 7, z = random.nextInt(15) - 7;
					marks.add(show(bad ? "tnt" : new String[] {"diamond", "emerald", "gold_ingot", "apple"}[random.nextInt(4)], x, 15, z, 1.2));
					paths.add(new double[] {x, 15, z, bad ? -2 : 1});
				}
				for (int i = marks.size() - 1; i >= 0; i--) {
					double[] f = paths.get(i);
					f[1] -= 0.17 + age / 9000.0;
					move(marks.get(i), f[0], f[1], f[2]);
					boolean hit = f[1] < me.y + 2.1 && f[1] > me.y - 0.3 && Math.hypot(f[0] - me.x, f[2] - me.z) < 1.05;
					if (!hit && f[1] > 0) continue;
					if (hit) add(c, (int) f[3]);
					marks.remove(i).discard();
					paths.remove(i);
				}
				note(c, "TNT kostet zwei");
			}
			case BUTTONS, WHACK -> {
				if (lit == null || age > litUntil) {
					if (lit != null) site.set(lit.getX(), lit.getY(), lit.getZ(), "black_concrete");
					List<BlockPos> all = panel();
					BlockPos old = lit;
					do lit = all.get(random.nextInt(all.size())); while (lit.equals(old));
					boolean trap = task == Task.WHACK && random.nextInt(4) == 0;
					site.set(lit.getX(), lit.getY(), lit.getZ(), trap ? "redstone_block" : task == Task.WHACK ? "verdant_froglight" : "ochre_froglight");
					litUntil = age + Math.max(16, 38 - score(c) / 2);
					noise(lit.getX(), lit.getY(), lit.getZ(), "block.note_block.hat", 0.7, 1.4);
				}
				if (task == Task.WHACK) note(c, "Rot nicht anfassen");
			}
			case COPY -> {
				if (age % 10 != 0) return;
				int right = 0;
				for (BlockPos b : plan) if (site.get(b.getX(), b.getY(), b.getZ()).equals(site.get(b.getX() + 10, b.getY(), b.getZ()))) right++;
				if (right > score(c)) add(c, right - score(c));
				else score.put(c, right);
			}
			default -> {
			}
		}
	}

	/** Animals run away from whoever comes near, and follow food. What stands in its pen has arrived. */
	private void herdInto(Candidate c, ServerPlayer p, Vec3 me) {
		if (age % 5 != 0) return;
		int inside = 0;
		for (Entity e : marks) {
			if (!(e instanceof Mob mob)) continue;
			Vec3 at = local(mob.position());
			String type = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()).getPath();
			boolean home = switch (type) {
				case "pig" -> at.x > -15 && at.x < -8.5 && Math.abs(at.z) < 4.2;
				case "cow" -> at.x < 15 && at.x > 8.5 && Math.abs(at.z) < 4.2;
				default -> Math.abs(at.x) < 4.2 && at.z > -14 && at.z < -7.6;
			};
			if (home) {
				inside++;
				mob.getNavigation().stop();
				continue;
			}
			double d = Math.hypot(at.x - me.x, at.z - me.z);
			if (d < 4.5) {
				Vec3 away = new Vec3(at.x - me.x, 0, at.z - me.z).normalize().scale(5);
				Vec3 goal = at(Math.clamp(at.x + away.x, -17, 17), 0, Math.clamp(at.z + away.z, -14, 15));
				mob.getNavigation().moveTo(goal.x, goal.y, goal.z, 1.7);
			}
		}
		if (inside != score(c)) {
			if (inside > score(c)) add(c, inside - score(c));
			else score.put(c, inside);
			show.dirty();
		}
	}

	@Override
	public boolean onAttack(Candidate c, ServerPlayer p, Entity target) {
		return false;
	}

	@Override
	public boolean onUse(Candidate c, ServerPlayer p, Entity target) {
		String type = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(target.getType()).getPath();
		switch (task) {
			case SHEAR -> {
				if (target instanceof net.minecraft.world.entity.animal.sheep.Sheep sheep && !sheep.isSheared() && p.getMainHandItem().is(net.minecraft.world.item.Items.SHEARS)) {
					sheep.setSheared(true);
					noise(local(sheep.position()).x, 0, local(sheep.position()).z, "entity.sheep.shear", 1, 1);
					add(c, 1);
					return true;
				}
			}
			case MILK -> {
				if (marks.remove(target)) {
					noise(local(target.position()).x, 0, local(target.position()).z, "entity.cow.milk", 1, 1);
					Props.puff(level, ParticleTypes.HEART, target.position().add(0, 1.4, 0), 4, 0.3, 0);
					add(c, 1);
					return true;
				}
			}
			case FEED -> {
				String food = Props.stack("air").getItem() == p.getMainHandItem().getItem() ? "" : net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(p.getMainHandItem().getItem()).getPath();
				String likes = switch (type) {
					case "wolf" -> "bone";
					case "sheep" -> "wheat";
					case "chicken" -> "wheat_seeds";
					default -> "carrot";
				};
				if (!marks.contains(target)) return true;
				if (food.equals(likes)) {
					marks.remove(target);
					Props.puff(level, ParticleTypes.HEART, target.position().add(0, 1, 0), 6, 0.3, 0);
					noise(local(target.position()).x, 0, local(target.position()).z, "entity.generic.eat", 1, 1);
					add(c, 1);
				} else {
					add(c, -1);
				}
				return true;
			}
			case FISH -> {
				if (target instanceof net.minecraft.world.entity.animal.fish.AbstractFish && p.getMainHandItem().is(net.minecraft.world.item.Items.WATER_BUCKET)) {
					noise(local(target.position()).x, 0, local(target.position()).z, "item.bucket.fill_fish", 1, 1);
					target.discard();
					add(c, 1);
					return true;
				}
			}
			default -> {
			}
		}
		return false;
	}

	@Override
	public boolean onUseBlock(Candidate c, ServerPlayer p, BlockPos pos, BlockState state) {
		BlockPos l = local(pos);
		switch (task) {
			case CARVE -> {
				if (!state.is(Blocks.PUMPKIN)) return true;
				site.set(l.getX(), l.getY(), l.getZ(), "jack_o_lantern[facing=south]");
				noise(l.getX(), 0, l.getZ(), "block.pumpkin.carve", 1, 1);
				add(c, 1);
				return true;
			}
			case CANDLES -> {
				if (!(state.getBlock() instanceof net.minecraft.world.level.block.CandleBlock) || state.getValue(net.minecraft.world.level.block.CandleBlock.LIT)) return true;
				site.set(l.getX(), l.getY(), l.getZ(), "white_candle[candles=1,lit=true]");
				noise(l.getX(), 1, l.getZ(), "item.flintandsteel.use", 1, 1);
				add(c, 1);
				return true;
			}
			case BUTTONS, WHACK -> {
				if (!l.equals(lit)) return true;
				boolean trap = state.is(Blocks.REDSTONE_BLOCK);
				add(c, trap ? -2 : 1);
				litUntil = 0;
				return true;
			}
			case FIND -> {
				pickFrom(c, p);
				return true;
			}
			case FISH -> {
				return true;
			}
			default -> {
				return false;
			}
		}
	}

	/** Takes what the candidate looks at from the shelf. */
	private void pickFrom(Candidate c, ServerPlayer p) {
		Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
		int best = -1;
		double most = 0.93;
		for (int i = 0; i < marks.size(); i++) {
			double[] m = paths.get(i);
			Vec3 to = at(m[0], m[1], m[2]).subtract(eye);
			if (to.length() > 5) continue;
			double dot = to.normalize().dot(look);
			if (dot > most) {
				most = dot;
				best = i;
			}
		}
		if (best < 0) return;
		if (!stockNames.get(best).equals(wanted)) {
			add(c, -1);
			return;
		}
		marks.remove(best).discard();
		paths.remove(best);
		stockNames.remove(best);
		add(c, 1);
		next();
	}

	@Override
	public boolean onBreak(Candidate c, ServerPlayer p, BlockPos pos, BlockState state) {
		BlockPos l = local(pos);
		switch (task) {
			case MINE -> {
				if (l.getY() < 0 || l.getY() > 3 || Math.abs(l.getX()) > 7 || l.getZ() > -3 || l.getZ() < -9) return false;
				add(c, 1);
				return true;
			}
			case FLOWERS -> {
				if (l.getY() != 0 || !state.is(net.minecraft.tags.BlockTags.FLOWERS)) return false;
				boolean good = state.is(Blocks.POPPY) || state.is(Blocks.CORNFLOWER);
				add(c, good ? 1 : -1);
				return true;
			}
			case DIG -> {
				if (l.getY() < -2 || Math.abs(l.getX()) > 9 || Math.abs(l.getZ()) > 9) return false;
				if (state.is(Blocks.GOLD_BLOCK)) add(c, 3);
				else if (state.is(Blocks.RAW_GOLD_BLOCK)) add(c, 1);
				return true;
			}
			case COPY -> {
				return mayPlace(c, p, pos);
			}
			default -> {
				return false;
			}
		}
	}

	@Override
	public net.minecraft.world.level.GameType type() {
		return switch (task) {
			case MINE, FLOWERS, DIG, COPY -> net.minecraft.world.level.GameType.SURVIVAL;
			default -> net.minecraft.world.level.GameType.ADVENTURE;
		};
	}

	@Override
	protected String goal(Candidate c) {
		return task == Task.FIND && !wanted.isEmpty() ? "Suche: " + Facts.name(wanted) : task == Task.FLOWERS ? "Nur Mohn und Kornblumen" : task == Task.FEED ? "Jedes Tier hat ein Lieblingsessen" : "";
	}

	@Override
	protected List<String> goalIcons(Candidate c) {
		return task == Task.FIND && !wanted.isEmpty() ? List.of(wanted) : task == Task.FLOWERS ? List.of("poppy", "cornflower") : List.of();
	}

	@Override
	protected double floor() {
		return -7;
	}

}
