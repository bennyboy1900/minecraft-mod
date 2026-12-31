package dev.lockout.events;

import dev.lockout.Sounds;
import dev.lockout.events.Nanobots.Doing;
import dev.lockout.events.Nanobots.Form;
import dev.lockout.events.Nanobots.Swarm;
import dev.lockout.events.Nanobots.Task;
import dev.lockout.game.Tracker;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.fish.AbstractFish;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CaveVines;
import net.minecraft.world.level.block.CocoaBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

/** One group of a swarm: it looks for work, goes there, becomes the right tool and brings home what it has got. */
final class NanoSquad {
	private enum Kind {
		ORE, ROCK, TREE, CROP, MOB, LOOT, BOX, BLOCK
	}

	/** One thing to do. */
	private static final class Job {
		final Kind kind;
		BlockPos pos;
		Mob mob;
		int strokes;
		int until;
		final ArrayDeque<BlockPos> more = new ArrayDeque<>();

		Job(Kind kind, BlockPos pos) {
			this.kind = kind;
			this.pos = pos;
		}

		BlockPos place() {
			return mob != null ? mob.blockPosition() : pos;
		}

		/** From how many blocks away it can be done. */
		double near() {
			return switch (kind) {
				case ORE, ROCK, BOX, BLOCK -> 1;
				case MOB -> 2;
				default -> 1.5;
			};
		}

		Object key() {
			return mob != null ? mob.getUUID() : pos;
		}
	}

	private static final double RANGE = 42;
	private static final double SPEED = 0.52;
	private static final Set<EntityType<?>> EDIBLE = Set.of(EntityTypes.COW, EntityTypes.PIG, EntityTypes.CHICKEN, EntityTypes.SHEEP, EntityTypes.RABBIT, EntityTypes.MOOSHROOM, EntityTypes.COD, EntityTypes.SALMON, EntityTypes.HOGLIN);

	private final Nanobots run;
	private final Swarm swarm;
	Task task = Task.IDLE;
	private int sub;
	private Item wanted;
	Vec3 at = Vec3.ZERO;
	Form form = Form.SWARM;
	private Vec3 target = Vec3.ZERO;
	private int victim = -1;
	private int since;
	private int period;
	private Doing doing = Doing.WAITING;
	float cover;
	private Job job;
	private final List<ItemStack> load = new ArrayList<>();
	private int xp;
	private int loaded;
	private boolean bring;
	private NanoPath.Way way;
	private BlockPos wayTo;
	/** A way that is still being thought about, and where it leads. */
	private NanoPath plan;
	private BlockPos planTo;
	/** What could be done next, as long as it is not clear what is reached the quickest. */
	private List<Job> offers;
	/** Until when it makes no sense to look for work again. */
	private int bored;
	private double fast = 1;
	private int rolled;
	/** Until when they may dig their way back. */
	private int shutIn;
	private int ahead = -1;
	private int step;
	private int tries;
	private BlockPos hole;
	private int digging;
	private int free;
	private BlockPos cracked;
	private RandomizableContainerBlockEntity open;
	private int close;

	NanoSquad(Nanobots run, Swarm swarm) {
		this.run = run;
		this.swarm = swarm;
	}

	static ItemStack pick() {
		return new ItemStack(Items.DIAMOND_PICKAXE);
	}

	/** Belongs to nobody and is nobody's friend. */
	static boolean wild(LivingEntity e) {
		return e instanceof Mob mob && e.isAlive() && !(e instanceof AbstractVillager) && !(e instanceof TamableAnimal pet && pet.isTame()) && !Friends.is(e) && !mob.isInvulnerable() && !(mob.isLeashed()) && !mob.isPersistenceRequired() | mob instanceof Enemy
				&& !e.hasCustomName() | mob instanceof Enemy && mob.getControllingPassenger() == null;
	}

	// ------------------------------------------------------------------ orders

	void order(Task task, int sub, Item wanted) {
		this.task = task;
		this.sub = sub;
		this.wanted = wanted;
		bring = task == Task.RECALL;
		if (form != Form.ARMOR) rest();
		else drop();
		if (task == Task.FIND) swarm.useless.clear();
	}

	void arrive(Vec3 where) {
		at = where;
		rest();
	}

	/** Lets go of everything and is only a swarm again. */
	void rest() {
		drop();
		cover = 0;
		form(Form.SWARM, at, -1, 0);
	}

	private void drop() {
		clearCracks();
		shut();
		job = null;
		stop();
		bored = 0;
		hole = null;
		digging = 0;
	}

	private void stop() {
		way = null;
		plan = null;
		offers = null;
		ahead = -1;
	}

	/** Another group joins this one. */
	void take(NanoSquad other) {
		other.shut();
		for (ItemStack stack : other.load) stow(stack);
		other.load.clear();
		xp += other.xp;
		other.xp = 0;
	}

	/** Everything into the pockets at once. */
	void pocket(ServerPlayer p) {
		shut();
		for (ItemStack stack : load) if (!p.getInventory().add(stack) || !stack.isEmpty()) if (!stack.isEmpty()) Run.drop(p.level(), p.position().add(0, 0.5, 0), stack);
		load.clear();
		if (xp > 0) p.giveExperiencePoints(xp);
		xp = 0;
	}

	/** Everything onto the ground, right here. */
	void spill() {
		shut();
		for (ItemStack stack : load) Run.drop(swarm.level, at.add(0, 0.4, 0), stack);
		load.clear();
		if (xp > 0) ExperienceOrb.award(swarm.level, at, xp);
		xp = 0;
	}

	boolean guards() {
		return (form == Form.SHIELD || form == Form.ARMOR && task == Task.DEFEND && cover > 0.5F) && at.distanceToSqr(swarm.owner.position()) < 9;
	}

	// ------------------------------------------------------------------ every tick

	/** All of them in a ball above the owner, at the beginning and at the end. */
	void gather(ServerPlayer p) {
		if (form != Form.SPHERE) drop();
		if (!load.isEmpty() || xp > 0) hand(p);
		cover = 0;
		at = p.position();
		doing = Doing.WAITING;
		form(Form.SPHERE, p.position().add(0, p.getBbHeight() + 1.6, 0), p.getId(), 0);
	}

	void tick() {
		ServerPlayer p = swarm.owner;
		if (open != null && run.now() >= close) shut();
		if (at.distanceToSqr(p.position()) > 80 * 80 || !swarm.level.isLoaded(BlockPos.containing(at))) arrive(p.position());
		if (form == Form.ARMOR) {
			wear(p);
			return;
		}
		if (bring) bring(p);
		else switch (task) {
			case IDLE, RECALL -> idle(p);
			case DEFEND -> guard(p);
			default -> work(p);
		}
		// A wheel that has come to rest falls apart.
		if (form == Form.WHEEL && rolled != run.now()) form(Form.SWARM, at, -1, 0);
	}

	private void idle(ServerPlayer p) {
		if (!load.isEmpty() || xp > 0) {
			bring = true;
			return;
		}
		doing = Doing.WAITING;
		home(p, 1.6, SPEED * 1.15);
		loosen();
	}

	/** Goes to the owner, and if there is no way, straight through the air. */
	private boolean home(ServerPlayer p, double near, double speed) {
		if (run.ending()) speed *= 1.9;
		Vec3 feet = p.position();
		if (at.distanceTo(feet) <= near + 0.5) return true;
		// Walled in somewhere: they dig, but only if there is no other way.
		int result = travel(p.blockPosition(), near, speed, shutIn > run.now() ? NanoPath.Digger.of(swarm.level, pos -> run.digs(swarm, pos), 3) : NanoPath.Digger.NEVER);
		if (result < 0 && shutIn <= run.now()) {
			shutIn = run.now() + 200;
			return false;
		}
		if (result < 0) {
			Vec3 to = feet.subtract(at);
			at = to.length() <= speed ? feet : at.add(to.normalize().scale(speed));
		}
		return at.distanceTo(feet) <= near + 0.8;
	}

	private void bring(ServerPlayer p) {
		doing = Doing.CARRYING;
		loosen();
		if (!home(p, 1.4, SPEED * 1.1)) return;
		if (load.isEmpty() && xp == 0) {
			bring = false;
			if (task == Task.RECALL) task = Task.IDLE;
			return;
		}
		if (run.now() % 3 == 0) hand(p);
	}

	/** One stack changes hands. */
	private void hand(ServerPlayer p) {
		if (xp > 0) {
			ExperienceOrb.award(swarm.level, p.position().add(0, 0.6, 0), xp);
			xp = 0;
		}
		if (load.isEmpty()) return;
		ItemStack stack = load.removeFirst();
		CompoundTag tag = Run.at(at);
		tag.putInt("owner", p.getId());
		tag.putInt("item", BuiltInRegistries.ITEM.getId(stack.getItem()));
		run.watchers(swarm).forEach(v -> run.show(v, "nano_give", tag.copy()));
		swarm.level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.35F, 1.2F + run.random().nextFloat() * 0.6F);
		p.getInventory().add(stack);
		if (!stack.isEmpty()) Run.drop(swarm.level, p.position().add(0, 0.5, 0), stack);
	}

	/** Back from a tool to a swarm, but not while it is only a step to the next one. */
	private void loosen() {
		if (form != Form.SWARM && form != Form.WHEEL && ++free > 3) form(Form.SWARM, at, -1, 0);
	}

	private void form(Form f, Vec3 to, int mob, int every) {
		if (form != f) {
			if (f != Form.SWARM && f != Form.SPHERE) Run.sound(swarm.level, at, Sounds.nano("assemble"), 0.55F, 0.9F + run.random().nextFloat() * 0.25F);
			form = f;
			since = run.now();
		}
		free = 0;
		target = to;
		victim = mob;
		period = every;
	}

	/** True in the tick in which the tool hits. */
	private boolean strikes() {
		int age = run.now() - since - Nanobots.BUILD;
		return period > 0 && age >= 0 && age % period == (int) (period * Nanobots.IMPACT);
	}

	private boolean built() {
		return run.now() - since >= Nanobots.BUILD;
	}

	// ------------------------------------------------------------------ ways

	private static Vec3 hold(ServerLevel level, BlockPos pos) {
		Vec3 middle = Vec3.atCenterOf(pos);
		var own = level.getBlockState(pos).getCollisionShape(level, pos);
		if (!own.isEmpty()) return middle.add(0, Math.min(1, own.max(Direction.Axis.Y)) - 0.45, 0);
		if (!level.getBlockState(pos.below()).getCollisionShape(level, pos.below()).isEmpty()) return middle.add(0, -0.45, 0);
		for (Direction d : Direction.Plane.HORIZONTAL) if (!level.getBlockState(pos.relative(d)).getCollisionShape(level, pos.relative(d)).isEmpty()) return middle.add(d.getStepX() * 0.42, 0, d.getStepZ() * 0.42);
		return level.getBlockState(pos.above()).getCollisionShape(level, pos.above()).isEmpty() ? middle : middle.add(0, 0.42, 0);
	}

	/** @return 1 there, 0 on the way, -1 if there is no way */
	private int travel(BlockPos goal, double near, double speed, NanoPath.Digger dig) {
		BlockPos here = BlockPos.containing(at);
		if (here.distSqr(goal) <= near * near + 0.01) {
			way = null;
			plan = null;
			tries = 0;
			return 1;
		}
		double slack = Math.max(1.5, Math.sqrt(here.distSqr(goal)) / 5);
		if (plan == null && (way == null || wayTo.distSqr(goal) > slack * slack)) {
			plan = new NanoPath(swarm.level, here, List.of(new NanoPath.Goal(goal, near, 0)), dig);
			planTo = goal;
		}
		// While they think about a better way they stay on the old one.
		if (plan != null && plan.think(run.thoughts())) {
			NanoPath.Way found = plan.way();
			plan = null;
			if (found == null) {
				way = null;
				tries = 0;
				return -1;
			}
			set(found, planTo);
		}
		if (way == null) return 0;
		walk(speed, dig);
		if (way == null || step < way.steps().size()) return 0;
		boolean whole = way.goal() >= 0;
		way = null;
		if (whole) return 0;
		if (++tries < 4) return 0;
		tries = 0;
		return -1;
	}

	/** Takes a new way, from the place on it where the group is by now. */
	private void set(NanoPath.Way found, BlockPos goal) {
		way = found;
		wayTo = goal;
		step = 1;
		double close = 1e9;
		int here = 0;
		for (int i = 0; i < Math.min(16, found.steps().size()); i++) {
			double d = found.steps().get(i).distToCenterSqr(at);
			if (d < close) {
				close = d;
				here = i;
			}
		}
		if (close < 2) step = here + 1;
	}

	/** One tick along the way: straight across open floor, faster the longer it is free, down a cliff in one go. */
	private void walk(double speed, NanoPath.Digger dig) {
		ServerLevel level = swarm.level;
		int free = runway();
		boolean roll = form == Form.WHEEL ? free >= 2 : form == Form.SWARM && free >= 9;
		if (roll) {
			rolled = run.now();
			form(Form.WHEEL, at, -1, 0);
		}
		// They need a moment to get going and slow down before the next corner.
		double most = roll ? built() ? 2 : 1.4 : free >= 5 ? 1.35 : 1;
		fast += Math.clamp(most - fast, -0.2, 0.09);
		double left = 1;
		while (left > 0.001 && step < way.steps().size()) {
			BlockPos next = way.steps().get(step);
			byte kind = NanoPath.kind(level, next);
			if (kind == NanoPath.SOLID) {
				if (dig.price(next) < 0) way = null;
				else bore(next);
				return;
			}
			// Over the open floor nobody follows the blocks.
			if (kind == NanoPath.FLOOR && ahead != step) {
				for (int far = Math.min(step + 12, way.steps().size() - 1); far > step; far--) if (NanoPath.straight(level, at, way.steps().get(far))) {
					step = far;
					next = way.steps().get(far);
					break;
				}
				ahead = step;
			}
			Vec3 to = hold(level, next), by = to.subtract(at);
			double pace = speed * switch (kind) {
				case NanoPath.FLOOR -> fast;
				case NanoPath.WATER -> 0.8;
				case NanoPath.LEAVES -> 0.7;
				case NanoPath.AIR -> by.y < -0.5 ? 2 : 0.75;
				default -> by.y < -0.5 ? 1.7 : 0.95;
			};
			double d = by.length();
			if (d <= pace * left) {
				at = to;
				left -= d / pace;
				step++;
			} else {
				at = at.add(by.scale(pace * left / d));
				left = 0;
			}
		}
		if (form != Form.WHEEL) return;
		target = at;
		ram();
	}

	/** How many blocks of the way ahead are open floor with space above. */
	private int runway() {
		int n = 0;
		BlockPos last = BlockPos.containing(at);
		for (int i = step; i < Math.min(way.steps().size(), step + 28); i++) {
			BlockPos b = way.steps().get(i);
			if (Math.abs(b.getY() - last.getY()) > 1 || NanoPath.kind(swarm.level, b) != NanoPath.FLOOR || !NanoPath.open(swarm.level, b.above())) break;
			n += (int) Math.round(Math.sqrt(b.distSqr(last)));
			last = b;
		}
		return n;
	}

	/** Monsters should not stand in front of a wheel. */
	private void ram() {
		if (!built() || run.now() % 4 != 0) return;
		for (Mob mob : Run.monsters(swarm.level, at, 1.7)) {
			if (!wild(mob) || mob instanceof NeutralMob neutral && !neutral.isAngry() && mob.getTarget() == null) continue;
			run.hit(swarm, mob, 5);
			Vec3 push = mob.position().subtract(at).multiply(1, 0, 1);
			mob.push((push.lengthSqr() < 0.01 ? new Vec3(1, 0, 0) : push.normalize()).scale(0.7).add(0, 0.4, 0));
			run.spark(swarm, mob.getBoundingBox().getCenter());
			Run.sound(swarm.level, at, Sounds.nano("clank"), 0.8F, 0.8F);
		}
	}

	/** Through whatever is in the way, high enough for somebody to walk after them. */
	private void bore(BlockPos next) {
		doing = Doing.WORKING;
		form(Form.DRILL, Vec3.atCenterOf(next), -1, 0);
		if (!built()) return;
		if (!next.equals(hole)) {
			hole = next;
			digging = 0;
		}
		BlockState state = swarm.level.getBlockState(next);
		int needs = 3 + (int) Math.min(12, state.getDestroySpeed(swarm.level, next) * 1.6F);
		crack(next, digging * 10 / needs);
		if (digging % 3 == 0) {
			Vec3 c = Vec3.atCenterOf(next).lerp(at, 0.4);
			Run.particles(swarm.level, Run.dust(state), c, 5, 0.2, 0.1);
		}
		if (++digging < needs) return;
		mine(next, state, pick(), true);
		if (run.digs(swarm, next.above())) mine(next.above(), swarm.level.getBlockState(next.above()), pick(), false);
		hole = null;
	}

	// ------------------------------------------------------------------ work

	private void work(ServerPlayer p) {
		if (job == null) {
			int full = room();
			if (full >= cap() || !load.isEmpty() && run.now() - loaded > 300) {
				bring = true;
				return;
			}
			if (offers == null) {
				offers = run.now() < bored ? List.of() : choose(p);
				if (!offers.isEmpty()) {
					way = null;
					tries = 0;
					ahead = -1;
					plan = new NanoPath(swarm.level, BlockPos.containing(at), offers.stream().map(j -> new NanoPath.Goal(j.place(), j.near(), against(j))).toList(), digger(offers.getFirst()));
				}
			}
			if (!offers.isEmpty()) {
				loosen();
				doing = Doing.SEARCHING;
				if (!plan.think(run.thoughts())) return;
				NanoPath.Way found = plan.way();
				List<Job> all = offers;
				plan = null;
				offers = null;
				if (found == null || found.goal() < 0 && found.steps().size() < 4) {
					for (Job j : all) swarm.useless.put(j.key(), run.now() + 400);
					return;
				}
				Job quick = all.get(Math.max(0, found.goal()));
				// Another group has made up its mind faster: look for something else.
				if (quick.mob == null ? claimed(quick.pos) : swarm.squads.stream().anyMatch(q -> q != this && q.job != null && q.job.mob == quick.mob)) return;
				job = quick;
				set(found, job.place());
			}
			if (job == null) {
				offers = null;
				if (run.now() >= bored) bored = run.now() + 8;
				if (!load.isEmpty() || xp > 0) {
					bring = true;
					return;
				}
				doing = swarm.radar.finds().whole ? Doing.NOTHING : Doing.SEARCHING;
				loosen();
				roam(p);
				return;
			}
		}
		if (!valid(job)) {
			finish();
			return;
		}
		boolean there = switch (job.kind) {
			case MOB -> at.distanceTo(job.mob.position()) < 2.6;
			default -> job.strokes > 0 || job.until > 0;
		};
		if (!there) {
			if (form == Form.DRILL && hole == null || form != Form.DRILL) loosen();
			doing = Doing.MOVING;
			int result = travel(job.mob != null ? meet(job.mob) : job.pos, job.near(), job.kind == Kind.MOB ? SPEED * 1.15 : SPEED, digger(job));
			if (result < 0) {
				swarm.useless.put(job.key(), run.now() + 400);
				finish();
				return;
			}
			if (result == 0) return;
		}
		doing = Doing.WORKING;
		switch (job.kind) {
			case ORE -> ore();
			case ROCK -> rock();
			case TREE -> tree(p);
			case CROP -> crop();
			case MOB -> fight();
			case LOOT -> loot();
			case BOX -> box(p);
			case BLOCK -> block();
		}
	}

	private void finish() {
		clearCracks();
		job = null;
		stop();
		hole = null;
	}

	private NanoPath.Digger digger(Job j) {
		return switch (j.kind) {
			case ORE, ROCK, BLOCK, LOOT -> NanoPath.Digger.of(swarm.level, pos -> run.digs(swarm, pos), 1);
			default -> NanoPath.Digger.NEVER;
		};
	}

	/** Where a creature will be when they get there, and not where it is now. */
	private BlockPos meet(Mob mob) {
		Vec3 now = mob.position(), step = new Vec3(now.x - mob.xo, 0, now.z - mob.zo);
		if (step.lengthSqr() < 0.0004) return mob.blockPosition();
		BlockPos then = BlockPos.containing(now.add(step.scale(Math.min(16, at.distanceTo(now) / SPEED))));
		return NanoPath.kind(swarm.level, then) == NanoPath.FLOOR ? then : mob.blockPosition();
	}

	/** Reasons to rather do something else, in blocks of detour: little value, far from the owner, close to another group. */
	private double against(Job j) {
		BlockPos pos = j.place();
		double much = 0.4 * Math.sqrt(pos.distToCenterSqr(swarm.owner.position()));
		if (j.kind == Kind.ORE) much += 9 * (3 - value(swarm.level.getBlockState(pos)));
		for (NanoSquad q : swarm.squads) if (q != this && q.job != null && q.job.place().distSqr(pos) < 36) much += 7;
		return much;
	}

	/** While there is nothing to find, the group swarms out around the owner, that looks better than standing around. */
	private void roam(ServerPlayer p) {
		if (way == null && run.now() % 50 != 0 && at.distanceTo(p.position()) < 14) return;
		BlockPos goal = wayTo;
		if (way == null) goal = at.distanceTo(p.position()) > 14 ? p.blockPosition() : Run.ground(swarm.level, p.getBlockX() + run.random().nextInt(17) - 8, p.getBlockZ() + run.random().nextInt(17) - 8, p.getBlockY(), 5, 6);
		if (goal != null) travel(goal, 1, SPEED * 0.8, NanoPath.Digger.NEVER);
	}

	private boolean valid(Job j) {
		BlockState state = j.mob != null ? null : swarm.level.getBlockState(j.pos);
		return switch (j.kind) {
			case ORE -> Tracker.isOre(state) && run.digs(swarm, j.pos);
			case ROCK -> j.strokes > 0 || run.digs(swarm, j.pos);
			case TREE -> j.until > 0 || state.is(BlockTags.LOGS);
			case CROP -> NanoRadar.ripe(state);
			case MOB -> j.mob.isAlive() && j.mob.level() == swarm.level && j.mob.distanceToSqr(swarm.owner) < RANGE * RANGE * 1.4;
			case LOOT -> true;
			case BOX -> j.until > 0 || swarm.level.getBlockEntity(j.pos) instanceof RandomizableContainerBlockEntity;
			case BLOCK -> !state.isAir() && run.loose(swarm, j.pos, state);
		};
	}

	/** The next vein, drilled block by block with strokes of a pickaxe. */
	private void ore() {
		BlockState state = swarm.level.getBlockState(job.pos);
		form(Form.PICK, Vec3.atCenterOf(job.pos), -1, 9);
		if (!strikes()) return;
		int needs = Math.clamp((int) Math.ceil(state.getDestroySpeed(swarm.level, job.pos) / 1.6), 2, 7);
		job.strokes++;
		knock(job.pos, state, "strike");
		crack(job.pos, job.strokes * 10 / needs);
		if (job.strokes < needs) return;
		BlockPos pos = job.pos;
		mine(pos, state, pick(), true);
		onward(pos, 1, 2.6, next -> Tracker.isOre(swarm.level.getBlockState(next)) && run.digs(swarm, next), Kind.ORE);
	}

	/** Goes on with a neighbour. It is struck from here if it is close, otherwise the group has to move. */
	private void onward(BlockPos pos, int wide, double reach, Predicate<BlockPos> same, Kind kind) {
		clearCracks();
		BlockPos best = null;
		double near = 1e9;
		if (room() < cap() + 12) for (BlockPos n : BlockPos.betweenClosed(pos.offset(-wide, -1, -wide), pos.offset(wide, 1, wide))) {
			double d = n.distToCenterSqr(at);
			if (d >= near || claimed(n) || !same.test(n)) continue;
			near = d;
			best = n.immutable();
		}
		Job done = job;
		finish();
		if (best == null) {
			// What fell down or was thrown out of the ground on the way.
			sweep(done.pos);
			return;
		}
		job = new Job(kind, best);
		// Close enough to strike without a step.
		if (Math.sqrt(near) <= reach) job.until = 1;
	}

	private void rock() {
		if (job.strokes == 0) {
			Direction ahead = Direction.getApproximateNearest(Vec3.atCenterOf(job.pos).subtract(at).multiply(1, 0.2, 1));
			boolean flat = ahead.getAxis().isHorizontal();
			Direction side = flat ? ahead.getClockWise() : Direction.EAST, up = flat ? Direction.UP : Direction.SOUTH;
			for (int d = 0; d < 6; d++) for (int s = -1; s <= 1; s++) for (int u = -1; u <= 1; u++) job.more.add(job.pos.relative(ahead, d).relative(side, s).relative(up, u));
			job.strokes = 1;
		}
		BlockPos next = job.more.peek();
		while (next != null && !run.digs(swarm, next)) {
			job.more.poll();
			next = job.more.peek();
		}
		if (next == null || room() >= cap()) {
			sweep(job.pos);
			return;
		}
		// The point of the drill stays in the middle of the layer.
		int layer = (53 - (job.more.size() - 1)) / 9;
		Vec3 middle = Vec3.atCenterOf(job.pos).add(Vec3.atCenterOf(next).subtract(Vec3.atCenterOf(job.pos)).scale(0.25));
		form(Form.DRILL, middle, -1, 0);
		if (!built() || run.now() % 3 != 0) return;
		job.more.poll();
		BlockState state = swarm.level.getBlockState(next);
		mine(next, state, pick(), layer % 2 == 0 || job.more.size() % 3 == 0);
		Vec3 to = Vec3.atCenterOf(next).subtract(at);
		if (to.length() > 3) at = at.add(to.normalize().scale(0.35));
	}

	private void tree(ServerPlayer p) {
		ServerLevel level = swarm.level;
		if (job.until > 0) {
			loosen();
			if (run.now() >= job.until) sweep(job.pos);
			return;
		}
		BlockState state = level.getBlockState(job.pos);
		form(Form.AXE, Vec3.atCenterOf(job.pos), -1, 13);
		if (!strikes()) return;
		job.strokes++;
		knock(job.pos, state, "chop");
		crack(job.pos, job.strokes * 3);
		if (job.strokes < 3) return;
		Vec3 away = Vec3.atCenterOf(job.pos).subtract(p.position());
		ItemStack axe = new ItemStack(Items.DIAMOND_AXE);
		if (!run.mode().forever().cut(p, axe, job.pos, state, away)) {
			swarm.useless.put(job.pos, run.now() + 4000);
			finish();
			return;
		}
		mine(job.pos, state, axe, true);
		run.match().data(p).count("mined", 1);
		job.until = run.now() + 34;
	}

	private void crop() {
		ServerLevel level = swarm.level;
		form(Form.SICKLE, Vec3.atCenterOf(job.pos), -1, 6);
		if (!strikes()) return;
		BlockPos pos = job.pos;
		BlockState state = level.getBlockState(pos), after = Blocks.AIR.defaultBlockState();
		List<ItemStack> drops = new ArrayList<>(Block.getDrops(state, level, pos, null, swarm.owner, new ItemStack(Items.DIAMOND_HOE)));
		Item seed = state.getBlock().asItem();
		if (state.getBlock() instanceof CropBlock crop) after = crop.getStateForAge(0);
		else if (state.is(Blocks.COCOA)) after = state.setValue(CocoaBlock.AGE, 0);
		else if (state.is(Blocks.NETHER_WART)) after = state.setValue(NetherWartBlock.AGE, 0);
		else seed = null;
		if (state.is(Blocks.SWEET_BERRY_BUSH)) after = state.setValue(SweetBerryBushBlock.AGE, 1);
		else if (state.hasProperty(CaveVines.BERRIES)) after = state.setValue(CaveVines.BERRIES, false);
		if (seed != null) {
			boolean sown = false;
			for (ItemStack drop : drops) if (!sown && drop.is(seed)) {
				drop.shrink(1);
				sown = true;
			}
			if (!sown) after = Blocks.AIR.defaultBlockState();
		}
		for (ItemStack drop : drops) stow(drop);
		level.levelEvent(2001, pos, Block.getId(state));
		level.setBlock(pos, after, 3);
		Run.sound(level, Vec3.atCenterOf(pos), Sounds.nano("slash"), 0.6F, 1.2F + run.random().nextFloat() * 0.3F);
		onward(pos, 4, 4.5, next -> NanoRadar.ripe(level.getBlockState(next)), Kind.CROP);
	}

	private void fight() {
		Mob mob = job.mob;
		boolean flies = !mob.onGround() && !mob.isInWater() && mob.getY() - swarm.owner.getY() > 2 || mob.isNoGravity();
		List<Mob> crowd = Run.mobs(swarm.level, mob.position(), 2.6);
		crowd.removeIf(m -> m == mob || !wanted(m));
		// A tool in the middle of a stroke does not turn into another one.
		Form best = form == Form.SPEAR || form == Form.SWORD || form == Form.HAMMER ? form : flies ? Form.SPEAR : crowd.size() >= 2 ? Form.HAMMER : Form.SWORD;
		form(best, mob.getBoundingBox().getCenter(), mob.getId(), best == Form.HAMMER ? 16 : 11);
		if (!strikes()) return;
		float strength = (float) swarm.alive / swarm.squads.size() / 360F;
		float damage = (best == Form.HAMMER ? 9 : 8) * Math.clamp(strength, 0.75F, 1.6F);
		run.hit(swarm, mob, damage);
		Vec3 push = mob.position().subtract(at).multiply(1, 0, 1);
		if (push.lengthSqr() > 0.01) mob.push(push.normalize().scale(0.25).add(0, 0.12, 0));
		Run.particles(swarm.level, ParticleTypes.CRIT, mob.getBoundingBox().getCenter(), 8, 0.3, 0.3);
		if (best == Form.HAMMER) {
			for (Mob m : crowd) {
				run.hit(swarm, m, damage * 0.7F);
				m.push(m.position().subtract(mob.position()).multiply(1, 0, 1).normalize().scale(0.5).add(0, 0.3, 0));
			}
			Run.particles(swarm.level, ParticleTypes.CLOUD, mob.position(), 12, 0.7, 0.04);
		}
		Run.sound(swarm.level, mob.position(), Sounds.nano(best == Form.HAMMER ? "strike" : "slash"), 0.9F, best == Form.HAMMER ? 0.6F : 1);
		if (!mob.isAlive()) sweep(mob.blockPosition());
	}

	/** Next: pick up what lies here. */
	private void sweep(BlockPos pos) {
		finish();
		if (!near(pos).isEmpty()) job = new Job(Kind.LOOT, pos);
	}

	private List<ItemEntity> near(BlockPos pos) {
		return swarm.level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(6, 4, 6), e -> Nanobots.free(e) && (task != Task.FIND || e.getItem().is(wanted)) && !swarm.useless.containsKey(e.getUUID()));
	}

	private void loot() {
		for (ExperienceOrb orb : swarm.level.getEntitiesOfClass(ExperienceOrb.class, AABB.ofSize(at, 10, 8, 10), Entity::isAlive)) {
			xp += orb.getValue();
			orb.discard();
		}
		ItemEntity item = near(job.pos).stream().min(Comparator.comparingDouble(e -> e.distanceToSqr(at))).orElse(null);
		if (item == null || room() >= cap() * 2) {
			finish();
			return;
		}
		job.until = 1;
		if (item.distanceToSqr(at) > 2.4 * 2.4) {
			int result = travel(item.blockPosition(), 1.5, SPEED * 0.8, NanoPath.Digger.NEVER);
			if (result < 0) swarm.useless.put(item.getUUID(), run.now() + 4000);
			if (form == Form.CLAW) form(Form.CLAW, item.position(), -1, 5);
			return;
		}
		way = null;
		form(Form.CLAW, item.position(), -1, 5);
		if (!strikes()) return;
		CompoundTag tag = Run.at(item.position());
		tag.putInt("owner", swarm.owner.getId());
		tag.putInt("squad", swarm.squads.indexOf(this));
		tag.putInt("item", BuiltInRegistries.ITEM.getId(item.getItem().getItem()));
		run.watchers(swarm).forEach(v -> run.show(v, "nano_grab", tag.copy()));
		stow(item.getItem().copy());
		item.discard();
		Run.sound(swarm.level, at, Sounds.nano("grab"), 0.7F, 1 + run.random().nextFloat() * 0.3F);
	}

	private void box(ServerPlayer p) {
		if (!(swarm.level.getBlockEntity(job.pos) instanceof RandomizableContainerBlockEntity box)) {
			finish();
			return;
		}
		form(Form.CLAW, Vec3.atCenterOf(job.pos), -1, 8);
		if (job.until == 0) {
			if (!built()) return;
			box.unpackLootTable(p);
			shut();
			box.startOpen(p);
			open = box;
			job.until = run.now() + 8;
			close = run.now() + 60;
			return;
		}
		if (run.now() < job.until) return;
		if (strikes()) for (int i = 0; i < box.getContainerSize(); i++) {
			if (!box.getItem(i).is(wanted) || room() >= cap()) continue;
			stow(box.removeItem(i, 64));
			box.setChanged();
			Run.sound(swarm.level, at, Sounds.nano("grab"), 0.7F, 1);
			return;
		}
		if (box.hasAnyOf(Set.of(wanted)) && room() < cap()) return;
		if (!box.hasAnyOf(Set.of(wanted))) swarm.useless.put(job.pos, run.now() + 4000);
		close = run.now() + 6;
		finish();
	}

	private void shut() {
		if (open != null && !open.isRemoved()) open.stopOpen(swarm.owner);
		open = null;
	}

	/** Any block, because somebody wants what is in it. */
	private void block() {
		ServerLevel level = swarm.level;
		BlockState state = level.getBlockState(job.pos);
		float hardness = state.getDestroySpeed(level, job.pos);
		boolean soft = hardness < 0.4F, wood = state.is(BlockTags.MINEABLE_WITH_AXE);
		form(soft ? Form.CLAW : wood ? Form.AXE : Form.PICK, Vec3.atCenterOf(job.pos), -1, soft ? 6 : wood ? 13 : 9);
		if (!strikes()) return;
		job.strokes++;
		int needs = soft ? 1 : Math.clamp((int) Math.ceil(hardness / 1.6), 2, 8);
		knock(job.pos, state, wood ? "chop" : "strike");
		crack(job.pos, job.strokes * 10 / needs);
		if (job.strokes < needs) return;
		ItemStack tool = pick();
		// Whoever wants the block itself gets it whole.
		if (state.getBlock().asItem() == wanted) tool.enchant(level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SILK_TOUCH), 1);
		Block kind = state.getBlock();
		BlockPos pos = job.pos;
		mine(pos, state, tool, true);
		onward(pos, 1, 2.6, next -> level.getBlockState(next).is(kind) && run.loose(swarm, next, level.getBlockState(next)), Kind.BLOCK);
	}

	/** The sound of a tool on this block, and what flies off. */
	private void knock(BlockPos pos, BlockState state, String sound) {
		Vec3 c = Vec3.atCenterOf(pos), to = at.subtract(c);
		c = c.add(to.lengthSqr() < 0.01 ? Vec3.ZERO : to.normalize().scale(0.5));
		Run.particles(swarm.level, Run.dust(state), c, 14, 0.15, 0.15);
		state.getSounds(swarm.level).hitSound().ifPresent(h -> swarm.level.playSound(null, pos, h.value(), SoundSource.BLOCKS, 1, 0.7F));
		Run.sound(swarm.level, c, Sounds.nano(sound), 0.7F, 0.9F + run.random().nextFloat() * 0.2F);
	}

	/** Takes a block out of the world and what it leaves behind along. */
	private void mine(BlockPos pos, BlockState state, ItemStack tool, boolean loud) {
		ServerLevel level = swarm.level;
		for (ItemStack drop : Block.getDrops(state, level, pos, null, swarm.owner, tool)) stow(drop);
		state.spawnAfterBreak(level, pos, tool, true, swarm.owner);
		if (loud) level.levelEvent(2001, pos, Block.getId(state));
		level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
		for (ExperienceOrb orb : level.getEntitiesOfClass(ExperienceOrb.class, new AABB(pos).inflate(0.6), e -> e.isAlive() && e.tickCount == 0)) {
			xp += orb.getValue();
			orb.discard();
		}
		run.match().data(swarm.owner).count("mined", 1);
		clearCracks();
	}

	private int id() {
		return -7000000 - swarm.owner.getId() * 4 - Math.max(0, swarm.squads.indexOf(this));
	}

	private void crack(BlockPos pos, int stage) {
		if (cracked != null && !cracked.equals(pos)) clearCracks();
		cracked = pos;
		swarm.level.destroyBlockProgress(id(), pos, Math.min(9, stage));
	}

	void clearCracks() {
		if (cracked != null) swarm.level.destroyBlockProgress(id(), cracked, -1);
		cracked = null;
	}

	// ------------------------------------------------------------------ load

	private static boolean junk(ItemStack stack) {
		return stack.is(Items.COBBLESTONE) || stack.is(Items.COBBLED_DEEPSLATE) || stack.is(Items.DIRT) || stack.is(Items.NETHERRACK) || stack.is(Items.GRAVEL) || stack.is(Items.SAND) || stack.is(Items.TUFF) || stack.is(Items.DIORITE) || stack.is(Items.GRANITE) || stack.is(Items.ANDESITE);
	}

	private void stow(ItemStack drop) {
		if (drop.isEmpty()) return;
		if (load.isEmpty()) loaded = run.now();
		int same = 0;
		for (ItemStack stack : load) {
			if (!ItemStack.isSameItemSameComponents(stack, drop)) continue;
			same += stack.getCount();
			int fits = Math.min(drop.getCount(), stack.getMaxStackSize() - stack.getCount());
			stack.grow(fits);
			drop.shrink(fits);
		}
		// Of stone and dirt nobody needs more than a stack per trip.
		if (!drop.isEmpty() && (same < 64 || !junk(drop) || drop.is(wanted == null ? Items.AIR : wanted))) load.add(drop.copy());
	}

	/** How much of what counts is on their backs. */
	private int room() {
		boolean ore = job != null && job.kind == Kind.ROCK;
		int n = 0;
		for (ItemStack stack : load) if (task == Task.FIND && wanted != null ? stack.is(wanted) : ore || !junk(stack)) n += stack.getCount() * 64 / Math.max(16, stack.getMaxStackSize());
		return n;
	}

	private int cap() {
		return Math.max(12, swarm.alive / swarm.squads.size() / 12);
	}

	// ------------------------------------------------------------------ finding work

	private boolean claimed(BlockPos pos) {
		for (NanoSquad q : swarm.squads) if (q != this && q.job != null && q.job.mob == null && q.job.pos.distSqr(pos) < (q.job.kind == Kind.TREE ? 9 : 2)) return true;
		return false;
	}

	private boolean useless(Object key) {
		Integer until = swarm.useless.get(key);
		return until != null && until > run.now();
	}

	private double worth(BlockPos pos) {
		return Math.sqrt(pos.distToCenterSqr(at)) + 0.5 * Math.sqrt(pos.distToCenterSqr(swarm.owner.position()));
	}

	/** How many things they compare before they set off. */
	private static final int CHOICE = 12;

	private List<BlockPos> nearest(Collection<BlockPos> spots, int most, Predicate<BlockPos> good) {
		return spots.stream().filter(b -> !useless(b) && !claimed(b) && b.distToCenterSqr(swarm.owner.position()) < RANGE * RANGE).sorted(Comparator.comparingDouble(this::worth)).filter(good).limit(most).toList();
	}

	private static List<Job> jobs(Kind kind, List<BlockPos> spots) {
		return spots.stream().map(b -> new Job(kind, b)).toList();
	}

	private boolean wanted(Mob mob) {
		if (!wild(mob) || useless(mob.getUUID()) || mob.isInvisible()) return false;
		boolean foe = mob instanceof Enemy && !(mob instanceof NeutralMob neutral && !neutral.isAngry() && mob.getTarget() == null);
		boolean animal = (mob instanceof Animal || mob instanceof AbstractFish) && !mob.isBaby() && !(mob instanceof NeutralMob);
		return switch (sub) {
			case 0 -> foe;
			case 1 -> animal;
			default -> foe || animal;
		};
	}

	private List<Job> prey(Predicate<Mob> good) {
		return Run.mobs(swarm.level, swarm.owner.position(), 36).stream().filter(m -> !useless(m.getUUID()) && good.test(m) && swarm.squads.stream().noneMatch(q -> q != this && q.job != null && q.job.mob == m))
				.sorted(Comparator.comparingDouble(m -> m.distanceToSqr(at) + m.distanceToSqr(swarm.owner))).limit(6).map(NanoSquad::hunt).toList();
	}

	private static Job hunt(Mob mob) {
		Job j = new Job(Kind.MOB, mob.blockPosition());
		j.mob = mob;
		return j;
	}

	private static double value(BlockState state) {
		if (state.is(Blocks.DIAMOND_ORE) || state.is(Blocks.DEEPSLATE_DIAMOND_ORE) || state.is(Blocks.ANCIENT_DEBRIS) || state.is(Blocks.EMERALD_ORE) || state.is(Blocks.DEEPSLATE_EMERALD_ORE)) return 3;
		if (state.is(BlockTags.GOLD_ORES) || state.is(BlockTags.IRON_ORES)) return 1.7;
		return 1;
	}

	/** What could be done next, more than one thing if possible. Which one it will be is decided by the way there. */
	private List<Job> choose(ServerPlayer p) {
		ServerLevel level = swarm.level;
		NanoRadar.Finds finds = swarm.radar.finds();
		switch (task) {
			case MINE -> {
				List<BlockPos> ores = finds.ores.stream().filter(b -> !useless(b) && !claimed(b) && b.distToCenterSqr(p.position()) < RANGE * RANGE && Tracker.isOre(level.getBlockState(b)) && run.digs(swarm, b))
						.sorted(Comparator.comparingDouble(b -> worth(b) / value(level.getBlockState(b)))).limit(CHOICE).toList();
				if (!ores.isEmpty()) return jobs(Kind.ORE, ores);
				return finds.whole ? jobs(Kind.ROCK, nearest(finds.rock, 6, b -> run.digs(swarm, b))) : List.of();
			}
			case WOOD -> {
				return trees(finds);
			}
			case FOOD -> {
				List<Job> all = new ArrayList<>(level.getEntitiesOfClass(ItemEntity.class, AABB.ofSize(p.position(), 50, 24, 50), e -> Nanobots.free(e) && e.getItem().has(DataComponents.FOOD) && !useless(e.getUUID()) && !useless(e.blockPosition()) && e.distanceTo(p) > 4)
						.stream().limit(4).map(e -> new Job(Kind.LOOT, e.blockPosition())).toList());
				if (!all.isEmpty()) return all;
				all.addAll(jobs(Kind.CROP, nearest(finds.crops, CHOICE, b -> NanoRadar.ripe(level.getBlockState(b)))));
				return !all.isEmpty() ? all : prey(m -> wild(m) && !m.isBaby() && EDIBLE.contains(m.getType()));
			}
			case HUNT -> {
				return prey(this::wanted);
			}
			case FIND -> {
				return find(p, finds);
			}
			default -> {
				return List.of();
			}
		}
	}

	/** A few different trees. */
	private List<Job> trees(NanoRadar.Finds finds) {
		List<Job> all = new ArrayList<>();
		for (BlockPos log : nearest(finds.logs, 60, b -> swarm.level.getBlockState(b).is(BlockTags.LOGS) && !match(b))) {
			if (all.size() == 4) break;
			if (useless(log) || all.stream().anyMatch(j -> Math.abs(j.pos.getX() - log.getX()) < 4 && Math.abs(j.pos.getZ() - log.getZ()) < 4)) continue;
			Job tree = trunk(log);
			if (tree != null && !claimed(tree.pos)) all.add(tree);
		}
		return all;
	}

	private boolean match(BlockPos pos) {
		return run.match().temp.contains(swarm.level, pos);
	}

	/** From any log down to the foot of its tree. What turns out to be a house is left alone. */
	private Job trunk(BlockPos log) {
		Set<BlockPos> seen = new HashSet<>(Set.of(log));
		ArrayDeque<BlockPos> next = new ArrayDeque<>(seen);
		BlockPos low = log;
		while (!next.isEmpty() && seen.size() < 260) {
			BlockPos b = next.poll();
			if (b.getY() < low.getY() || b.getY() == low.getY() && b.distToCenterSqr(at) < low.distToCenterSqr(at)) low = b;
			for (BlockPos n : BlockPos.betweenClosed(b.offset(-1, -1, -1), b.offset(1, 1, 1))) if (swarm.level.getBlockState(n).is(BlockTags.LOGS) && !seen.contains(n)) {
				seen.add(n.immutable());
				next.add(n.immutable());
			}
		}
		if (Forever.tree(swarm.level, low, new HashSet<>(), new HashSet<>()) && !useless(low)) return new Job(Kind.TREE, low);
		for (BlockPos b : seen) swarm.useless.put(b, run.now() + 4000);
		return null;
	}

	/** Lying around, in a chest, in a block, in a creature. In this order. */
	private List<Job> find(ServerPlayer p, NanoRadar.Finds finds) {
		if (wanted == null) return List.of();
		ServerLevel level = swarm.level;
		List<Job> lying = level.getEntitiesOfClass(ItemEntity.class, AABB.ofSize(p.position(), 80, 48, 80), e -> Nanobots.free(e) && e.getItem().is(wanted) && !useless(e.getUUID()) && !useless(e.blockPosition())).stream()
				.sorted(Comparator.comparingDouble(e -> e.distanceToSqr(at))).limit(6).map(e -> new Job(Kind.LOOT, e.blockPosition())).toList();
		if (!lying.isEmpty()) return lying;
		List<Job> boxes = jobs(Kind.BOX, nearest(finds.boxes, 6, b -> level.getBlockEntity(b) instanceof RandomizableContainerBlockEntity c && c.getLootTable() == null && c.canOpen(p) && c.hasAnyOf(Set.of(wanted))));
		if (!boxes.isEmpty()) return boxes;
		List<BlockPos> spots = new ArrayList<>(), built = new ArrayList<>();
		finds.kinds.forEach((block, list) -> {
			if (run.yields(block, wanted)) (block.asItem() == wanted && !Run.natural(block.defaultBlockState()) ? built : spots).addAll(list);
		});
		for (List<BlockPos> list : List.of(spots, built)) {
			List<Job> blocks = jobs(Kind.BLOCK, nearest(list, CHOICE, b -> !level.getBlockState(b).isAir() && run.yields(level.getBlockState(b).getBlock(), wanted) && run.loose(swarm, b, level.getBlockState(b))));
			if (!blocks.isEmpty()) return blocks;
		}
		List<Job> prey = prey(m -> wild(m) && run.yields(m, wanted));
		if (!prey.isEmpty()) return prey;
		// Nobody knows what is in the chests that have never been opened.
		return jobs(Kind.BOX, nearest(finds.boxes, 6, b -> level.getBlockEntity(b) instanceof RandomizableContainerBlockEntity c && c.getLootTable() != null && c.canOpen(p)));
	}

	// ------------------------------------------------------------------ protection

	/** Comes to the owner and becomes an armour. @return true if it did not do that already */
	boolean protect() {
		if (form == Form.ARMOR) return false;
		drop();
		form(Form.ARMOR, swarm.owner.position(), swarm.owner.getId(), 0);
		return true;
	}

	private void wear(ServerPlayer p) {
		doing = Doing.COVERING;
		target = p.position();
		// Whoever was told to defend keeps it on for as long as nothing else is asked for.
		boolean ordered = task == Task.DEFEND, on = (swarm.danger > 0 || ordered) && !run.ending();
		if (!on) {
			if (cover > 0.99F) Run.sound(p, Sounds.nano("armor_off"), 0.8F, 1);
			cover = Math.max(0, cover - 1 / 16F);
			at = p.position();
			if (cover <= 0) form(Form.SWARM, at, -1, 0);
			return;
		}
		if (cover == 0) {
			if (!home(p, 1.2, 0.95)) return;
			// Whatever they were carrying has arrived as well, and they need their hands free.
			pocket(p);
			Run.sound(p, Sounds.nano("armor"), 0.9F, 1);
		}
		at = p.position();
		cover = Math.min(1, cover + 1 / 24F);
		if (!ordered) return;
		if (cover >= 1) doing = Doing.GUARDING;
		if (cover >= 1) beat(p);
	}

	/** The order to defend: they bring back what they carry, and then they are the armour of their owner. */
	private void guard(ServerPlayer p) {
		if (!load.isEmpty() || xp > 0) {
			bring = true;
			return;
		}
		if (run.ending()) return;
		protect();
		wear(p);
	}

	/** Out of the armour they strike whoever comes too close. */
	private void beat(ServerPlayer p) {
		if (run.now() % 12 != 0) return;
		Mob foe = Run.monsters(swarm.level, p.position(), 3.4).stream().filter(m -> wild(m) && (m.getTarget() == p || !(m instanceof NeutralMob))).min(Comparator.comparingDouble(m -> m.distanceToSqr(p))).orElse(null);
		if (foe == null) return;
		run.hit(swarm, foe, 4 + 4F * swarm.alive / swarm.squads.size() / Nanobots.BOTS);
		Vec3 push = foe.position().subtract(p.position()).multiply(1, 0, 1);
		if (push.lengthSqr() > 0.01) foe.push(push.normalize().scale(0.8).add(0, 0.25, 0));
		run.spark(swarm, foe.getBoundingBox().getCenter());
	}

	// ------------------------------------------------------------------ telling the clients

	void write(int[] out, int i) {
		out[i] = task.ordinal();
		out[i + 1] = sub;
		out[i + 2] = form.ordinal();
		out[i + 3] = since;
		out[i + 4] = period;
		int k = i + 5;
		for (Vec3 v : List.of(at, target)) {
			out[k++] = (int) Math.round(v.x * Nanobots.GRID);
			out[k++] = (int) Math.round(v.y * Nanobots.GRID);
			out[k++] = (int) Math.round(v.z * Nanobots.GRID);
		}
		out[i + 11] = victim;
		out[i + 12] = Math.round(cover * 100);
		out[i + 13] = doing.ordinal();
		out[i + 14] = wanted == null ? 0 : BuiltInRegistries.ITEM.getId(wanted);
		for (int n = 0; n < 3; n++) {
			ItemStack stack = n < load.size() ? load.get(load.size() - 1 - n) : ItemStack.EMPTY;
			out[i + 15 + n * 2] = stack.isEmpty() ? 0 : BuiltInRegistries.ITEM.getId(stack.getItem());
			out[i + 16 + n * 2] = stack.getCount();
		}
	}
}
