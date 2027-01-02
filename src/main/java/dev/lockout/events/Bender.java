package dev.lockout.events;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Commands one of the four elements. Punch and skill key attack, sneak moves, the key for swapping hands defends. */
final class Bender extends Run {
	enum Element {EARTH, AIR, WATER, FIRE}

	static final int PUNCH = 0, SKILL = 1, MOVE = 2, GUARD = 3;
	/** Ticks until each power is ready again, in the order of the elements. */
	private static final int[][] WAIT = {{22, 90, 70, 120}, {14, 170, 40, 150}, {16, 130, 110, 170}, {8, 120, 110, 160}};

	/** After a wave, until the next one. */
	private static final int REST = 20;

	/** Something that is under way. */
	private interface Move {
		/** @return true when it is over */
		boolean tick();

		default void end() {
		}
	}

	private static final class Master {
		Element element;
		/** What the shield is made of. */
		Element ward;
		final int[] ready = new int[4];
		/** A punch by the event itself is not one by the player. */
		int quiet;
		int guard;
		boolean gliding, surfing;
		Boulder boulder;

		Master(Element element) {
			this.element = element;
			ward = element;
		}
	}

	private final Element all;
	private final Map<UUID, Master> masters = new HashMap<>();
	private final List<Element> deck = new ArrayList<>();
	private final List<Move> moves = new ArrayList<>(), fresh = new ArrayList<>();
	private int ids;

	/** @param all null when everybody gets an element of their own */
	Bender(Element all) {
		this.all = all;
	}

	private Master master(ServerPlayer p) {
		return masters.computeIfAbsent(p.getUUID(), id -> {
			if (all != null) return new Master(all);
			if (deck.isEmpty()) {
				deck.addAll(List.of(Element.values()));
				Collections.shuffle(deck, new java.util.Random(random.nextLong()));
			}
			return new Master(deck.removeLast());
		});
	}

	@Override
	protected void write(ServerPlayer viewer, CompoundTag tag) {
		if (match.isPlaying(viewer)) tag.putInt("element", master(viewer).element.ordinal());
	}

	@Override
	protected void join(ServerPlayer p) {
		Master m = master(p);
		m.guard = 0;
		// Whoever flies that much should not have to count the blocks on the way down.
		featherLanding(p, length + 100);
		CompoundTag tag = at(p.position());
		tag.putInt("entity", p.getId());
		tag.putInt("element", m.element.ordinal());
		showAll("bender", tag);
		match.markDirty();
	}

	// ------------------------------------------------------------------ keys

	@Override
	protected void tick(ServerPlayer p) {
		if (p.isSpectator()) return;
		Master m = master(p);
		boolean punched = swung(p), sneaks = sneaked(p);
		if (punched && time > m.quiet) use(p, m, PUNCH);
		// A wave also starts when the key is already held, as soon as it may.
		if (sneaks || m.element == Element.WATER && !m.surfing && p.isShiftKeyDown() && m.ready[MOVE] > 0 && time >= m.ready[MOVE]) use(p, m, MOVE);
		if (m.element == Element.AIR) glide(p, m);
		if (m.guard > 0) guard(p, m);
	}

	@Override
	protected void action(ServerPlayer p, String what, int value) {
		if (p.isSpectator() || !p.isAlive()) return;
		if (what.equals("skill")) use(p, master(p), SKILL);
		if (what.equals("defend")) use(p, master(p), GUARD);
	}

	private void use(ServerPlayer p, Master m, int power) {
		if (m.boulder != null && (power == PUNCH || power == SKILL)) {
			if (m.boulder.thrown()) pose(p, m, SKILL, 12);
			return;
		}
		if (time < m.ready[power]) return;
		if (!perform(p, m, power)) return;
		int wait = WAIT[m.element.ordinal()][power];
		m.ready[power] = time + wait;
		if (!m.surfing || power != MOVE) cooldown(p, power(m.element, power), wait);
		if (m.boulder == null || power != SKILL) pose(p, m, power, power == GUARD ? 16 : 12);
	}

	private boolean perform(ServerPlayer p, Master m, int power) {
		return switch (m.element) {
			case EARTH -> switch (power) {
				case PUNCH -> row(p);
				case SKILL -> boulder(p, m);
				case MOVE -> pillar(p);
				default -> wall(p);
			};
			case AIR -> switch (power) {
				case PUNCH -> gust(p);
				case SKILL -> tornado(p);
				case MOVE -> leap(p);
				default -> shield(p, m, 80, SoundEvents.BREEZE_CHARGE);
			};
			case WATER -> switch (power) {
				case PUNCH -> whip(p);
				case SKILL -> spikes(p);
				case MOVE -> glideOn(p, "bend_surf", SoundEvents.PLAYER_SPLASH_HIGH_SPEED);
				default -> shield(p, m, 90, SoundEvents.BUBBLE_COLUMN_UPWARDS_INSIDE);
			};
			case FIRE -> switch (power) {
				case PUNCH -> flame(p);
				case SKILL -> lightning(p);
				case MOVE -> glideOn(p, "rocket", SoundEvents.FIRECHARGE_USE);
				default -> shield(p, m, 100, SoundEvents.BLAZE_SHOOT.value());
			};
		};
	}

	// ------------------------------------------------------------------ for other events, which have no keys for it

	/** One power of any element, without a wait. Whoever calls it ticks this one and ends it with {@link #finish()}. */
	boolean cast(ServerPlayer p, Element element, int power) {
		Master m = master(p);
		// Nobody can hold two rocks.
		if (m.boulder != null && element == Element.EARTH && power == SKILL) return false;
		m.element = element;
		if (!perform(p, m, power)) return false;
		if (m.boulder != null && power == SKILL) m.boulder.patience = 18;
		else pose(p, m, power, power == GUARD ? 16 : 12);
		return true;
	}

	/** Once per tick for a player who may have a shield. */
	void ward(ServerPlayer p) {
		Master m = masters.get(p.getUUID());
		if (m != null && m.guard > 0) guard(p, m);
	}

	boolean warded(ServerPlayer p) {
		Master m = masters.get(p.getUUID());
		return m != null && m.guard > 0;
	}

	/** One beat of everything that is under way. */
	void beat(int now) {
		time = now;
		tick();
	}

	/** The ground jumps up in a circle that gets wider and wider. */
	boolean shock(ServerPlayer p) {
		ServerLevel level = p.level();
		BlockPos under = floor(level, p.getX(), p.getY(), p.getZ(), 0, 4);
		if (under == null) return false;
		Vec3 middle = new Vec3(p.getX(), under.getY() + 1, p.getZ());
		sound(p, SoundEvents.MACE_SMASH_GROUND_HEAVY, 1.4F, 0.6F);
		pose(p, master(p), PUNCH, 12);
		Set<UUID> hit = new HashSet<>();
		fresh.add(new Move() {
			int ring = 1;

			@Override
			public boolean tick() {
				ring++;
				int n = ring * 5;
				for (int i = 0; i < n; i++) {
					double a = Math.PI * 2 * i / n;
					BlockPos pos = floor(level, middle.x + Math.cos(a) * ring, middle.y, middle.z + Math.sin(a) * ring, 2, 4);
					if (pos == null || random.nextInt(4) == 0 || !loose(level, pos) || !level.getBlockState(pos.above()).canBeReplaced()) continue;
					fresh.add(new Heave(level, pos, 0.5 + random.nextDouble() * 0.7));
				}
				for (LivingEntity e : near(level, middle, ring + 1)) {
					if (e == p || Math.abs(e.getY() - middle.y) > 4 || !hit.add(e.getUUID())) continue;
					strike(p, e, 8, e.position().subtract(middle).multiply(1, 0, 1).normalize().scale(0.45).add(0, 0.85, 0));
				}
				CompoundTag tag = at(middle);
				tag.putFloat("hard", 1);
				if (ring % 3 == 0) showAll("quake", tag);
				return ring >= 10;
			}
		});
		return true;
	}

	private static String power(Element element, int power) {
		return element.name().toLowerCase(java.util.Locale.ROOT) + "_" + power;
	}

	private void pose(ServerPlayer p, Master m, int power, int ticks) {
		CompoundTag tag = at(p.position());
		tag.putInt("entity", p.getId());
		tag.putInt("element", m.element.ordinal());
		tag.putInt("power", power);
		tag.putInt("ticks", ticks);
		showAll("bend", tag);
	}

	// ------------------------------------------------------------------ help

	static Vec3 flat(ServerPlayer p) {
		return Vec3.directionFromRotation(0, p.getYRot());
	}

	/** Damage with the name of the player on it. Teammates are spared most of it. */
	void strike(ServerPlayer by, LivingEntity e, double amount, Vec3 motion) {
		if (e == by || !e.isAlive() || e.isSpectator()) return;
		ServerLevel level = (ServerLevel) e.level();
		if (amount > 0) {
			e.setInvulnerableTime(0);
			e.hurtServer(level, level.damageSources().playerAttack(by), (float) (e instanceof ServerPlayer ? amount / 3 : amount));
		}
		if (e instanceof ServerPlayer other) {
			launch(other, motion);
			softLanding(other, 120);
		} else if (!(e instanceof net.minecraft.world.entity.decoration.ArmorStand)) {
			double held = 1 - e.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE);
			e.setDeltaMovement(e.getDeltaMovement().scale(0.3).add(motion.scale(Math.max(0.15, held))));
			e.needsSync = true;
		}
	}

	static List<LivingEntity> near(ServerLevel level, Vec3 at, double r) {
		return level.getEntitiesOfClass(LivingEntity.class, AABB.ofSize(at, r * 2, r * 2, r * 2), e -> e.isAlive() && !e.isSpectator() && e.getBoundingBox().distanceToSqr(at) <= r * r);
	}

	/** The top block of the ground near a height, also under water. */
	static BlockPos floor(ServerLevel level, double x, double y, double z, int up, int down) {
		BlockPos start = BlockPos.containing(x, y, z);
		for (int i = up; i >= -down; i--) {
			BlockPos pos = start.above(i);
			if (solid(level, pos) && !solid(level, pos.above())) return pos;
		}
		return null;
	}

	static boolean solid(ServerLevel level, BlockPos pos) {
		return !level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
	}

	private boolean loose(ServerLevel level, BlockPos pos) {
		BlockState state = level.getBlockState(pos);
		return Fling.loose(level, pos, state, 5) && !state.hasBlockEntity() && !match.temp.contains(level, pos);
	}

	/** What the ground consists of here, from the top down: grass first, then dirt, then stone. */
	private static List<BlockState> layers(ServerLevel level, BlockPos top, int count) {
		List<BlockState> list = new ArrayList<>();
		for (int i = 0; i < count; i++) {
			BlockPos pos = top.below(i);
			BlockState state = level.getBlockState(pos);
			if (!state.isCollisionShapeFullBlock(level, pos) || state.hasBlockEntity() || state.getDestroySpeed(level, pos) < 0 || state.is(Blocks.TNT)) break;
			list.add(state);
		}
		if (list.isEmpty()) list.add(level.dimension() == net.minecraft.world.level.Level.NETHER ? Blocks.NETHERRACK.defaultBlockState() : level.dimension() == net.minecraft.world.level.Level.END ? Blocks.END_STONE.defaultBlockState() : Blocks.DIRT.defaultBlockState());
		while (list.size() < count) list.add(list.getLast());
		return list;
	}

	private void crumble(ServerLevel level, BlockPos pos, BlockState state, float loud) {
		particles(level, dust(state), Vec3.atCenterOf(pos).add(0, 0.6, 0), 14, 0.35, 0.12);
		if (loud > 0) state.getSounds(level).breakSound().ifPresent(s -> sound(level, Vec3.atCenterOf(pos), s, loud, 0.55F + random.nextFloat() * 0.2F));
	}

	// ------------------------------------------------------------------ earth

	/** The ground itself jumps up for a moment, with whatever grows on it. */
	private final class Heave implements Move {
		final ServerLevel level;
		final BlockPos pos;
		final double high;
		final List<Lump> lumps = new ArrayList<>();
		final List<Vec3> homes = new ArrayList<>();
		int age;

		Heave(ServerLevel level, BlockPos pos, double high) {
			this.level = level;
			this.pos = pos;
			this.high = high;
			BlockState state = level.getBlockState(pos), plant = level.getBlockState(pos.above());
			boolean grows = !plant.isAir() && plant.getFluidState().isEmpty() && plant.getCollisionShape(level, pos.above()).isEmpty() && Fling.whole(plant) && !plant.hasBlockEntity();
			// From the top down, so that nothing breaks for want of ground.
			if (grows && match.temp.put(level, pos.above(), Blocks.AIR.defaultBlockState(), 40)) add(plant, pos.above());
			if (match.temp.put(level, pos, Blocks.AIR.defaultBlockState(), 40)) add(state, pos);
			crumble(level, pos, state, 0.7F);
		}

		private void add(BlockState state, BlockPos from) {
			lumps.add(new Lump(Bender.this, level, Vec3.atCenterOf(from), state, 1));
			homes.add(Vec3.atCenterOf(from));
		}

		@Override
		public boolean tick() {
			age++;
			float tilt = (random.nextFloat() - 0.5F) * 0.5F;
			for (int i = 0; i < lumps.size(); i++) {
				Lump l = lumps.get(i);
				if (age == 1) l.to(homes.get(i).add(0, high, 0), tilt, tilt, tilt, 3);
				if (age == 8) {
					l.turn.identity();
					l.reshape(4);
					l.to(homes.get(i), 0, 0, 0, 4);
				}
			}
			// The real ground is back a moment before the picture goes, so that nobody sees through it.
			if (age == 13) back();
			return age >= 19;
		}

		@Override
		public void end() {
			if (age < 13) back();
			lumps.forEach(Lump::remove);
		}

		/** The ground first, then what grows on it. */
		private void back() {
			match.temp.back(level, pos);
			if (lumps.size() > 1) match.temp.back(level, pos.above());
			for (Lump l : lumps) {
				l.size = 0.996F;
				l.reshape(1);
			}
		}
	}

	/** Blocks that push up out of the ground, stand there for real and sink back again. */
	private final class Column implements Move {
		final ServerLevel level;
		/** The first free place above the ground. */
		final BlockPos base;
		final List<BlockState> states;
		final int hold;
		final List<Lump> lumps = new ArrayList<>();
		final Set<BlockPos> placed = new HashSet<>();
		int age;

		/** @param states from the bottom to the top */
		Column(ServerLevel level, BlockPos base, List<BlockState> states, int delay, int hold) {
			this.level = level;
			// Ground that a wave is still throwing around does not leave a gap in the wall.
			for (int i = 0; i < 2 && match.temp.contains(level, base); i++) base = base.above();
			this.base = base;
			this.hold = hold;
			age = -delay;
			int free = 0;
			while (free < states.size() && level.getBlockState(base.above(free)).canBeReplaced() && !match.temp.contains(level, base.above(free))) free++;
			// Under a low roof only the top of it comes out.
			this.states = new ArrayList<>(states.subList(states.size() - free, states.size()));
		}

		private Vec3 home(int i) {
			return Vec3.atCenterOf(base.above(i));
		}

		@Override
		public boolean tick() {
			age++;
			int n = states.size();
			if (n == 0) return true;
			if (age == 1) for (int i = 0; i < n; i++) {
				lumps.add(new Lump(Bender.this, level, home(i).subtract(0, n, 0), states.get(i), 0.998F));
				lumps.get(i).lit(level, home(i));
			}
			if (age == 2) {
				for (int i = 0; i < n; i++) lumps.get(i).to(home(i), 0, 0, 0, 4);
				crumble(level, base.below(), states.getLast(), 0.8F);
			}
			if (age >= 6 && age < hold && placed.size() < n) {
				for (int i = 0; i < n; i++) {
					BlockPos pos = base.above(i);
					if (placed.contains(pos)) continue;
					// Nobody gets walled in: this one stays a picture until the place is free.
					AABB room = new AABB(pos).deflate(0.02);
					for (Entity e : level.getEntities((Entity) null, room, e -> e instanceof LivingEntity && !e.isSpectator())) {
						if (e.getY() > pos.getY() + 0.3) push(e, new Vec3(0, 0.3, 0));
					}
					if (!level.getEntitiesOfClass(LivingEntity.class, room, e -> !e.isSpectator()).isEmpty()) continue;
					if (!match.temp.put(level, pos, states.get(i), hold + 60)) continue;
					placed.add(pos);
				}
			}
			// The picture leaves a moment after the real one has come, so that nothing blinks.
			if (age == 16) for (int i = 0; i < n; i++) if (placed.contains(base.above(i))) lumps.get(i).remove();
			if (age == hold) {
				for (int i = 0; i < n; i++) {
					if (lumps.get(i).gone()) lumps.set(i, new Lump(Bender.this, level, home(i), states.get(i), 0.998F));
				}
			}
			if (age == hold + 2) {
				clear();
				for (int i = 0; i < n; i++) lumps.get(i).to(home(i).subtract(0, n, 0), 0, 0, 0, 8);
				crumble(level, base, states.getFirst(), 0.4F);
			}
			return age >= hold + 11;
		}

		private void clear() {
			placed.stream().sorted(java.util.Comparator.comparingInt(b -> -b.getY())).forEach(pos -> match.temp.back(level, pos));
			placed.clear();
		}

		@Override
		public void end() {
			clear();
			lumps.forEach(Lump::remove);
		}
	}

	/** A wave of ground that runs away from the player, block after block. */
	private boolean row(ServerPlayer p) {
		ServerLevel level = p.level();
		Vec3 dir = flat(p), side = new Vec3(-dir.z, 0, dir.x), from = p.position();
		if (floor(level, from.x + dir.x * 1.6, from.y, from.z + dir.z * 1.6, 1, 4) == null) return false;
		sound(p, SoundEvents.MACE_SMASH_GROUND, 1, 0.8F);
		Set<UUID> hit = new HashSet<>();
		Set<BlockPos> used = new HashSet<>();
		fresh.add(new Move() {
			int step = 0;
			double y = from.y;

			@Override
			public boolean tick() {
				for (int twice = 0; twice < 2; twice++) {
					step++;
					double far = 1 + step * 0.75;
					Vec3 middle = from.add(dir.scale(far));
					BlockPos center = floor(level, middle.x, y, middle.z, 2, 3);
					// A wall or a gorge ends it.
					if (center == null) return true;
					y = center.getY() + 1;
					double high = 0.75 + 0.65 * step / 18 + random.nextDouble() * 0.25;
					for (int s = -1; s <= 1; s++) {
						if (s != 0 && (step + s + 1) % 3 == 0) continue;
						Vec3 at = middle.add(side.scale(s));
						BlockPos pos = floor(level, at.x, y, at.z, 1, 2);
						if (pos == null || !used.add(pos) || !loose(level, pos) || !level.getBlockState(pos.above()).canBeReplaced()) continue;
						fresh.add(new Heave(level, pos, s == 0 ? high : high * 0.55));
					}
					Vec3 top = new Vec3(middle.x, y + 0.6, middle.z);
					for (LivingEntity e : near(level, top, 1.5)) {
						if (e == p || !hit.add(e.getUUID())) continue;
						strike(p, e, 7, dir.scale(0.45).add(0, 0.72, 0));
					}
					if (step % 3 == 0) {
						CompoundTag tag = at(top);
						tag.putFloat("hard", 0.45F);
						showAll("quake", tag);
					}
				}
				return step >= 20;
			}
		});
		return true;
	}

	/** Torn out of the ground, held over the head, thrown. */
	private final class Boulder implements Move {
		private static final int[][] SHAPE = {{0, 0, 0}, {1, 0, 0}, {-1, 0, 0}, {0, 0, 1}, {0, 0, -1}, {0, 1, 0}, {0, -1, 0}, {1, 1, 0}, {-1, 0, 1}, {0, 1, -1}, {1, 0, 1}};
		final ServerPlayer by;
		final Master master;
		final ServerLevel level;
		final List<Lump> lumps = new ArrayList<>();
		final org.joml.Quaternionf roll = new org.joml.Quaternionf();
		Vec3 middle, motion;
		int age, flying;
		/** Ticks until it is thrown, even if nobody does. */
		int patience = 160;

		Boulder(ServerPlayer by, Master master, List<BlockPos> from) {
			this.by = by;
			this.master = master;
			level = by.level();
			middle = above();
			for (BlockPos pos : from) {
				BlockState state = level.getBlockState(pos);
				BlockPos over = pos.above();
				if (level.getBlockState(over).canBeReplaced() && level.getFluidState(over).isEmpty()) level.destroyBlock(over, false);
				Fling.take(level, pos);
				crumble(level, pos, state, 0.8F);
				lumps.add(new Lump(Bender.this, level, Vec3.atCenterOf(pos), state, 0.95F));
			}
		}

		private Vec3 above() {
			return by.position().add(0, by.getBbHeight() + 1.9, 0);
		}

		private Vec3 place(int i, double spread) {
			int[] s = SHAPE[i % SHAPE.length];
			var v = new org.joml.Vector3f(s[0], s[1], s[2]).mul((float) (0.86 * spread)).rotate(roll);
			return middle.add(v.x, v.y, v.z);
		}

		boolean thrown() {
			if (flying > 0 || age < 12) return false;
			flying = 1;
			Vec3 aim = by.getEyePosition().add(by.getLookAngle().scale(26));
			motion = aim.subtract(middle).normalize().scale(1.45).add(0, 0.1, 0);
			master.boulder = null;
			master.quiet = time + 6;
			sound(by, SoundEvents.TRIDENT_THROW.value(), 1.4F, 0.5F);
			sound(by, SoundEvents.MACE_SMASH_AIR, 1, 0.6F);
			return true;
		}

		@Override
		public boolean tick() {
			age++;
			if (flying == 0) {
				if (!by.isAlive() || by.isRemoved() || by.level() != level || by.isSpectator()) return true;
				middle = above();
				roll.rotateY(0.05F).rotateX(0.02F);
				for (int i = 0; i < lumps.size(); i++) {
					double near = Math.min(1, 0.12 + age * 0.045);
					Lump l = lumps.get(i);
					// They stay behind a moment one after the other and then snap together.
					if (age > i) l.to(l.at.lerp(place(i, 1 + Math.max(0, 14 - age) * 0.06), near), 0, 0.05F, 0.02F, 2);
				}
				if (age % 8 == 0) particles(level, dust(lumps.getFirst().state), middle.subtract(0, 1.2, 0), 6, 0.6, 0.02);
				if (age == patience) thrown();
				return false;
			}
			flying++;
			Vec3 before = middle;
			motion = motion.add(0, -0.035, 0);
			middle = middle.add(motion);
			roll.rotateX(0.28F).rotateZ(0.12F);
			for (int i = 0; i < lumps.size(); i++) lumps.get(i).to(place(i, 1), 0.28F, 0, 0.12F, 2);
			particles(level, dust(lumps.getFirst().state), middle, 8, 0.8, 0.05);
			var hit = level.clip(new ClipContext(before, middle, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, net.minecraft.world.phys.shapes.CollisionContext.empty()));
			boolean body = near(level, middle, 1.7).stream().anyMatch(e -> e != by) || near(level, before.lerp(middle, 0.5), 1.7).stream().anyMatch(e -> e != by);
			if (hit.getType() == HitResult.Type.MISS && !body && flying < 90) return false;
			if (hit.getType() != HitResult.Type.MISS) middle = hit.getLocation().subtract(motion.normalize().scale(0.8));
			for (LivingEntity e : near(level, middle, 3.8)) {
				double close = 1 - middle.distanceTo(e.position().add(0, e.getBbHeight() / 2, 0)) / 6;
				Vec3 out = e.position().subtract(middle).multiply(1, 0, 1);
				strike(by, e, 5 + 11 * Math.max(0, close), (out.lengthSqr() < 0.01 ? motion.multiply(1, 0, 1).normalize() : out.normalize()).scale(0.9).add(0, 0.5, 0));
			}
			sound(level, middle, SoundEvents.MACE_SMASH_GROUND_HEAVY, 2, 0.7F);
			sound(level, middle, SoundEvents.GENERIC_EXPLODE.value(), 1, 0.8F);
			farParticles(level, ParticleTypes.EXPLOSION, middle, 5, 1, 0);
			for (Lump l : lumps) farParticles(level, dust(l.state), middle, 26, 1.2, 0.3);
			CompoundTag tag = at(middle);
			tag.putFloat("hard", 1.4F);
			showAll("quake", tag);
			return true;
		}

		/** Every block of it is a real one again. */
		@Override
		public void end() {
			if (master.boulder == this) master.boulder = null;
			for (Lump l : lumps) {
				Vec3 at = level.noCollision(AABB.ofSize(l.at, 0.9, 0.9, 0.9)) ? l.at : middle;
				Fling.fly(level, at.subtract(0, 0.5, 0), l.state, new Vec3(random.nextGaussian() * 0.2, 0.25 + random.nextDouble() * 0.25, random.nextGaussian() * 0.2), null);
				l.remove();
			}
		}
	}

	private boolean boulder(ServerPlayer p, Master m) {
		ServerLevel level = p.level();
		Vec3 middle = p.position().add(flat(p).scale(2.2));
		List<BlockPos> found = new ArrayList<>();
		BlockPos feet = p.blockPosition();
		for (int r = 0; r <= 4 && found.size() < 11; r++) for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) {
			if (Math.max(Math.abs(x), Math.abs(z)) != r || found.size() >= 11) continue;
			BlockPos pos = floor(level, middle.x + x, p.getY(), middle.z + z, 1, 3);
			// Not the ground one stands on.
			if (pos == null || Math.abs(pos.getX() - feet.getX()) < 2 && Math.abs(pos.getZ() - feet.getZ()) < 2) continue;
			if (loose(level, pos) && level.getBlockState(pos).isCollisionShapeFullBlock(level, pos)) found.add(pos);
		}
		if (found.size() < 4) {
			say(p, "no_ground");
			return false;
		}
		m.boulder = new Boulder(p, m, found);
		fresh.add(m.boulder);
		sound(p, SoundEvents.MACE_SMASH_GROUND, 1.2F, 0.6F);
		CompoundTag tag = at(p.position());
		tag.putFloat("hard", 0.8F);
		showAll("quake", tag);
		pose(p, m, SKILL, 160);
		return true;
	}

	private boolean pillar(ServerPlayer p) {
		ServerLevel level = p.level();
		BlockPos top = floor(level, p.getX(), p.getY() + 0.1, p.getZ(), 0, 3);
		if (top == null) return false;
		int room = 1;
		while (room < 9 && !solid(level, top.above(room))) room++;
		if (room < 4) return false;
		int high = Math.min(4, room - 4);
		List<BlockState> ground = layers(level, top, Math.max(1, high));
		launch(p, p.getDeltaMovement().multiply(1, 0, 1).add(flat(p).scale(p.getLastClientInput().forward() ? 0.45 : 0)).add(0, room < 9 ? 0.75 : 1.3, 0));
		sound(p, SoundEvents.MACE_SMASH_AIR, 1, 0.7F);
		sound(p, SoundEvents.MACE_SMASH_GROUND, 1.2F, 0.6F);
		if (high > 0) fresh.add(new Column(level, top.above(), ground.reversed(), 0, 70));
		// Rubble around the foot of it.
		for (BlockPos side : List.of(top.north(), top.south(), top.east(), top.west())) {
			BlockPos at = floor(level, side.getX(), side.getY(), side.getZ(), 1, 1);
			if (at == null) continue;
			if (loose(level, at) && level.getBlockState(at.above()).canBeReplaced()) fresh.add(new Heave(level, at, 0.4 + random.nextDouble() * 0.4));
		}
		for (LivingEntity e : near(level, Vec3.atCenterOf(top.above()), 1.8)) strike(p, e, 5, e.position().subtract(p.position()).multiply(1, 0, 1).normalize().scale(0.6).add(0, 0.6, 0));
		CompoundTag tag = at(p.position());
		tag.putFloat("hard", 0.7F);
		showAll("quake", tag);
		return true;
	}

	private boolean wall(ServerPlayer p) {
		ServerLevel level = p.level();
		Vec3 dir = flat(p), side = new Vec3(-dir.z, 0, dir.x), middle = p.position().add(dir.scale(2.4));
		Set<BlockPos> used = new LinkedHashSet<>();
		for (int i = 0; i <= 12; i++) {
			// From the middle outwards, close enough that a diagonal wall has no holes.
			double s = (i % 2 == 0 ? 1 : -1) * ((i + 1) / 2) * 0.5;
			BlockPos pos = floor(level, middle.x + side.x * s, p.getY(), middle.z + side.z * s, 2, 6);
			if (pos == null || used.stream().anyMatch(u -> u.getX() == pos.getX() && u.getZ() == pos.getZ())) continue;
			used.add(pos);
		}
		if (used.isEmpty()) return false;
		int n = 0;
		for (BlockPos pos : used) {
			for (LivingEntity e : near(level, Vec3.atCenterOf(pos.above()), 1)) strike(p, e, 4, dir.scale(0.8).add(0, 0.45, 0));
			fresh.add(new Column(level, pos.above(), layers(level, pos, n < 5 ? 4 : 3).reversed(), n++ / 2, 120));
		}
		sound(p, SoundEvents.MACE_SMASH_GROUND_HEAVY, 1, 0.8F);
		CompoundTag tag = at(middle);
		tag.putFloat("hard", 0.6F);
		showAll("quake", tag);
		return true;
	}

	// ------------------------------------------------------------------ air

	private boolean gust(ServerPlayer p) {
		ServerLevel level = p.level();
		Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
		for (Entity e : level.getEntities(p, p.getBoundingBox().inflate(13), e -> !e.isSpectator() && e.isAlive())) {
			Vec3 to = e.getBoundingBox().getCenter().subtract(eye);
			double far = to.length();
			if (far > 13 || far > 1.5 && to.normalize().dot(look) < 0.86) continue;
			if (!p.hasLineOfSight(e)) continue;
			Vec3 motion = look.scale(1.9 - far * 0.07).add(0, 0.38, 0);
			if (e instanceof LivingEntity living) strike(p, living, 4, motion);
			else if (e instanceof Projectile || e instanceof ItemEntity) push(e, motion);
		}
		// Fires go out, and what grows on the ground is blown away.
		for (double d = 1; d < 9; d += 0.7) for (int i = 0; i < 4; i++) {
			BlockPos pos = BlockPos.containing(eye.add(look.scale(d)).add(random.nextGaussian() * d * 0.16, random.nextGaussian() * d * 0.16, random.nextGaussian() * d * 0.16));
			BlockState state = level.getBlockState(pos);
			if (state.is(BlockTags.FIRE)) level.removeBlock(pos, false);
			else if (state.is(BlockTags.LEAVES) || state.is(Blocks.SHORT_GRASS) || state.is(Blocks.TALL_GRASS)) particles(level, dust(state), Vec3.atCenterOf(pos), 5, 0.3, 0.2);
		}
		CompoundTag tag = at(p.position().add(0, 1.3, 0));
		tag.putInt("entity", p.getId());
		tag.putDouble("dx", look.x);
		tag.putDouble("dy", look.y);
		tag.putDouble("dz", look.z);
		showAll("spit", tag);
		sound(p, SoundEvents.BREEZE_SHOOT, 1.4F, 0.9F + random.nextFloat() * 0.2F);
		return true;
	}

	private boolean tornado(ServerPlayer p) {
		ServerLevel level = p.level();
		Vec3 dir = flat(p);
		int id = ++ids;
		sound(p, SoundEvents.BREEZE_CHARGE, 1.6F, 0.6F);
		fresh.add(new Move() {
			Vec3 foot = p.position().add(dir.scale(2.5));
			int age;
			final Map<Entity, Double> caught = new HashMap<>();
			final Map<Lump, double[]> debris = new HashMap<>();

			@Override
			public boolean tick() {
				age++;
				Vec3 next = foot.add(dir.scale(0.3));
				BlockPos ground = floor(level, next.x, foot.y + 0.5, next.z, 3, 6);
				// At a high wall it stays and digs in.
				if (ground != null && !solid(level, BlockPos.containing(next.x, ground.getY() + 1.5, next.z))) foot = new Vec3(next.x, foot.y + Math.clamp(ground.getY() + 1 - foot.y, -0.5, 0.5), next.z);
				CompoundTag tag = at(foot);
				tag.putInt("n", id);
				if (age % 2 == 1) showAll("bend_tornado", tag);
				if (age % 12 == 1) sound(level, foot, SoundEvents.BREEZE_WHIRL, 2, 0.7F);
				for (Entity e : level.getEntities(p, AABB.ofSize(foot.add(0, 3, 0), 9, 8, 9), e -> !e.isSpectator() && e.isAlive() && !(e instanceof net.minecraft.world.entity.Display) && !(e instanceof net.minecraft.world.entity.decoration.ArmorStand))) {
					if (!(e instanceof LivingEntity || e instanceof ItemEntity || e instanceof Projectile)) continue;
					caught.putIfAbsent(e, Math.atan2(e.getZ() - foot.z, e.getX() - foot.x));
				}
				caught.keySet().removeIf(e -> e.isRemoved() || !e.isAlive() || e.level() != level || e.position().distanceTo(foot) > 14);
				caught.replaceAll((e, a) -> a + 0.33);
				caught.forEach((e, a) -> {
					double up = Math.min(6, e.getY() - foot.y + 0.35), r = 1.2 + up * 0.42;
					Vec3 v = foot.add(Math.cos(a) * r, up, Math.sin(a) * r).subtract(e.position()).scale(0.4);
					if (v.length() > 1.3) v = v.normalize().scale(1.3);
					if (e instanceof ServerPlayer other) {
						if (age % 2 == 0) launch(other, v);
						softLanding(other, 120);
					} else {
						e.setDeltaMovement(v);
						e.needsSync = true;
						e.resetFallDistance();
					}
					if (age % 10 == 0 && e instanceof LivingEntity living && !(e instanceof ServerPlayer)) {
						living.setInvulnerableTime(0);
						living.hurtServer(level, level.damageSources().playerAttack(p), 2.5F);
					}
				});
				if (debris.size() < 14 && age % 5 == 0) {
					BlockPos pos = floor(level, foot.x + random.nextGaussian() * 1.6, foot.y, foot.z + random.nextGaussian() * 1.6, 1, 2);
					if (pos != null && loose(level, pos) && level.getBlockState(pos).getDestroySpeed(level, pos) < 1.2F && level.getBlockState(pos.above()).canBeReplaced()) {
						BlockState state = level.getBlockState(pos);
						Fling.take(level, pos);
						debris.put(new Lump(Bender.this, level, Vec3.atCenterOf(pos), state, 0.6F), new double[]{random.nextDouble() * 6.28, 0});
					}
				}
				debris.forEach((l, o) -> {
					o[0] += 0.42;
					o[1] = Math.min(7, o[1] + 0.14);
					double r = 1 + o[1] * 0.45;
					l.to(l.at.lerp(foot.add(Math.cos(o[0]) * r, o[1], Math.sin(o[0]) * r), 0.6), 0.2F, 0.25F, 0, 2);
				});
				return age >= 110;
			}

			@Override
			public void end() {
				CompoundTag tag = at(foot);
				tag.putInt("n", id);
				tag.putBoolean("over", true);
				showAll("bend_tornado", tag);
				sound(level, foot, SoundEvents.BREEZE_WIND_CHARGE_BURST, 2, 0.8F);
				caught.forEach((e, a) -> {
					Vec3 out = new Vec3(Math.cos(a) * 0.9, 0.6, Math.sin(a) * 0.9);
					if (e instanceof LivingEntity living) strike(p, living, 4, out);
					else push(e, out);
				});
				debris.keySet().forEach(l -> {
					Fling.fly(level, l.at, l.state, l.at.subtract(foot).multiply(1, 0, 1).normalize().scale(0.4).add(0, 0.2, 0), null);
					l.remove();
				});
			}
		});
		return true;
	}

	private boolean leap(ServerPlayer p) {
		Vec3 look = p.getLookAngle();
		launch(p, look.scale(1.45).add(0, Math.max(0.35, 0.75 - look.y), 0));
		sound(p, SoundEvents.BREEZE_JUMP, 1.4F, 1);
		sound(p, SoundEvents.WIND_CHARGE_BURST, 0.8F, 1.2F);
		CompoundTag tag = at(p.position());
		tag.putInt("entity", p.getId());
		showAll("puff", tag);
		for (LivingEntity e : near(p.level(), p.position(), 3)) strike(p, e, 1, e.position().subtract(p.position()).multiply(1, 0, 1).normalize().scale(0.9).add(0, 0.35, 0));
		return true;
	}

	/** Keeps sneaking in the air: sails down slowly. */
	private void glide(ServerPlayer p, Master m) {
		boolean now = p.isShiftKeyDown() && !p.onGround() && p.getY() < p.yo + 0.05 && !p.isInWater();
		if (now == m.gliding) return;
		m.gliding = now;
		multiply(p, Attributes.GRAVITY, now ? 0.12 : 1);
	}

	// ------------------------------------------------------------------ water

	private boolean whip(ServerPlayer p) {
		ServerLevel level = p.level();
		Vec3 eye = p.getEyePosition(), look = p.getLookAngle(), side = look.cross(new Vec3(0, 1, 0));
		side = side.lengthSqr() < 0.01 ? new Vec3(1, 0, 0) : side.normalize();
		boolean left = count(p, 1) % 2 == 0;
		CompoundTag tag = at(eye);
		tag.putInt("entity", p.getId());
		tag.putDouble("dx", look.x);
		tag.putDouble("dy", look.y);
		tag.putDouble("dz", look.z);
		tag.putBoolean("left", left);
		showAll("whip", tag);
		sound(p, SoundEvents.PLAYER_SPLASH_HIGH_SPEED, 0.7F, 1.5F);
		sound(p, SoundEvents.TRIDENT_RIPTIDE_1, 0.5F, 1.6F);
		Vec3 swing = side.scale(left ? -0.5 : 0.5);
		Set<UUID> hit = new HashSet<>();
		// The tip needs a moment until it is out there.
		fresh.add(new Move() {
			int age;

			@Override
			public boolean tick() {
				age++;
				double far = Math.min(9.5, 2 + age * 1.9);
				for (double d = 1; d <= far; d += 0.9) {
					Vec3 at = eye.add(look.scale(d));
					for (LivingEntity e : near(level, at, 1.35)) {
						if (e == p || !hit.add(e.getUUID())) continue;
						strike(p, e, 6, look.scale(0.5).add(swing).add(0, 0.3, 0));
						e.clearFire();
						particles(level, ParticleTypes.SPLASH, e.position().add(0, e.getBbHeight() / 2, 0), 40, 0.4, 0.3);
						sound(e, SoundEvents.GENERIC_SPLASH, 0.8F, 1.3F);
					}
					BlockPos pos = BlockPos.containing(at);
					if (level.getBlockState(pos).is(BlockTags.FIRE)) level.removeBlock(pos, false);
				}
				return age >= 5;
			}
		});
		return true;
	}

	private boolean spikes(ServerPlayer p) {
		ServerLevel level = p.level();
		Vec3 dir = flat(p), side = new Vec3(-dir.z, 0, dir.x), from = p.position();
		sound(p, SoundEvents.PLAYER_SPLASH_HIGH_SPEED, 1.2F, 0.7F);
		sound(p, named("block.glass.break"), 1, 0.6F);
		Set<BlockPos> used = new HashSet<>();
		Set<UUID> hit = new HashSet<>();
		fresh.add(new Move() {
			int step;
			double y = from.y;

			@Override
			public boolean tick() {
				step++;
				Vec3 middle = from.add(dir.scale(1.4 + step));
				BlockPos center = floor(level, middle.x, y, middle.z, 2, 4);
				if (center != null) y = center.getY() + 1;
				int wide = 1 + step / 4;
				for (int s = -wide; s <= wide; s++) {
					Vec3 at = middle.add(side.scale(s));
					// On water it runs along the top.
					BlockPos pos = surfaceOf(level, at, y);
					if (pos == null || !used.add(pos)) continue;
					int high = Math.abs(s) == wide ? random.nextInt(2) : 1 + random.nextInt(2 + step / 5);
					if (high == 0) {
						if (level.getBlockState(pos).isCollisionShapeFullBlock(level, pos)) match.temp.paint(level, pos, Blocks.PACKED_ICE.defaultBlockState(), 90);
						continue;
					}
					List<BlockState> ice = new ArrayList<>();
					for (int i = 0; i < high; i++) ice.add((i == high - 1 ? Blocks.ICE : i == 0 ? Blocks.BLUE_ICE : Blocks.PACKED_ICE).defaultBlockState());
					fresh.add(new Column(level, pos.above(), ice, 0, 70 + random.nextInt(24)));
					particles(level, ParticleTypes.SNOWFLAKE, Vec3.atCenterOf(pos.above()), 6, 0.4, 0.08);
				}
				for (LivingEntity e : near(level, new Vec3(middle.x, y + 0.8, middle.z), wide + 0.9)) {
					if (e == p || !hit.add(e.getUUID())) continue;
					strike(p, e, 7, new Vec3(0, 0.75, 0).add(dir.scale(0.2)));
					e.setTicksFrozen(400);
					e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 110, 5));
				}
				if (step % 3 == 0) sound(level, middle, named("block.glass.break"), 1, 0.7F + step * 0.04F);
				CompoundTag tag = at(middle);
				tag.putFloat("hard", 0.35F);
				if (step % 3 == 0) showAll("quake", tag);
				return step >= 13;
			}
		});
		return true;
	}

	static BlockPos surfaceOf(ServerLevel level, Vec3 at, double y) {
		for (int i = 2; i >= -4; i--) {
			BlockPos pos = BlockPos.containing(at.x, y - 0.5 + i, at.z);
			boolean carries = solid(level, pos) || !level.getFluidState(pos).isEmpty();
			if (carries && level.getBlockState(pos.above()).canBeReplaced() && level.getFluidState(pos.above()).isEmpty()) return pos;
		}
		return null;
	}

	/** Surfing and flying on fire: the client of the player moves, everybody sees it. */
	private boolean glideOn(ServerPlayer p, String what, net.minecraft.sounds.SoundEvent start) {
		ServerLevel level = p.level();
		boolean water = what.equals("bend_surf");
		// A wave carries as long as the key is held.
		int length = water ? 72000 : 46;
		Master m = master(p);
		m.surfing = water;
		sound(p, start, 1.2F, water ? 0.9F : 0.7F);
		CompoundTag begin = at(p.position());
		begin.putInt("entity", p.getId());
		begin.putInt("ticks", length);
		showAll(what, begin);
		Map<UUID, Integer> hit = new HashMap<>();
		fresh.add(new Move() {
			int age;

			@Override
			public boolean tick() {
				age++;
				if (!p.isAlive() || p.level() != level || age > 5 && !p.isShiftKeyDown()) return true;
				p.resetFallDistance();
				Vec3 feet = p.position();
				if (age % 7 == 0) sound(p, water ? SoundEvents.PLAYER_SPLASH_HIGH_SPEED : SoundEvents.BLAZE_SHOOT.value(), 0.5F, water ? 1.1F + random.nextFloat() * 0.3F : 0.6F);
				if (!water && age % 2 == 0) farParticles(level, ParticleTypes.FLAME, feet, 5, 0.18, 0.04);
				for (LivingEntity e : near(level, water ? feet.add(0, 0.3, 0) : feet.subtract(0, 1.4, 0), water ? 1.9 : 1.6)) {
					if (e == p || age - hit.getOrDefault(e.getUUID(), -99) < 10) continue;
					hit.put(e.getUUID(), age);
					strike(p, e, 4, water ? flat(p).scale(0.9).add(0, 0.45, 0) : new Vec3(0, 0.1, 0));
					if (!water) e.igniteForSeconds(4);
				}
				return age >= length;
			}

			@Override
			public void end() {
				if (water) {
					m.surfing = false;
					m.ready[MOVE] = time + REST;
					cooldown(p, power(m.element, MOVE), REST);
				}
				CompoundTag tag = at(p.position());
				tag.putInt("entity", p.getId());
				tag.putInt("ticks", 0);
				showAll(what, tag);
			}
		});
		return true;
	}

	// ------------------------------------------------------------------ fire

	private boolean flame(ServerPlayer p) {
		ServerLevel level = p.level();
		int id = ++ids;
		boolean left = count(p, 1) % 2 == 0;
		Vec3 look = p.getLookAngle(), side = new Vec3(-look.z, 0, look.x).normalize().scale(left ? -0.35 : 0.35);
		Vec3 begin = p.getEyePosition().add(side).add(0, -0.35, 0).add(look.scale(0.7));
		Vec3 aim = p.getEyePosition().add(look.scale(24)).subtract(begin).normalize().scale(1.35);
		CompoundTag tag = at(begin);
		tag.putInt("n", id);
		tag.putDouble("dx", aim.x);
		tag.putDouble("dy", aim.y);
		tag.putDouble("dz", aim.z);
		showAll("bolt", tag);
		sound(p, SoundEvents.FIRECHARGE_USE, 0.8F, 1.1F + random.nextFloat() * 0.3F);
		fresh.add(new Move() {
			Vec3 at = begin;
			int age;

			@Override
			public boolean tick() {
				Vec3 before = at;
				at = at.add(aim);
				age++;
				particles(level, ParticleTypes.FLAME, at, 5, 0.12, 0.02);
				var wall = level.clip(new ClipContext(before, at, ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, net.minecraft.world.phys.shapes.CollisionContext.empty()));
				if (wall.getType() != HitResult.Type.MISS) at = wall.getLocation();
				LivingEntity body = null;
				for (double d = 0; d <= 1 && body == null; d += 0.34) for (LivingEntity e : near(level, before.lerp(at, d), 0.6)) if (e != p) body = e;
				if (body == null && wall.getType() == HitResult.Type.MISS) return age >= 20;
				for (LivingEntity e : near(level, at, 1.9)) {
					strike(p, e, e == body ? 6 : 3, aim.scale(0.4).add(0, 0.2, 0));
					if (e != p) e.igniteForSeconds(4);
				}
				farParticles(level, ParticleTypes.LAVA, at, 8, 0.2, 0.1);
				particles(level, ParticleTypes.FLAME, at, 30, 0.3, 0.12);
				sound(level, at, SoundEvents.GENERIC_EXPLODE.value(), 0.5F, 1.7F);
				return true;
			}

			@Override
			public void end() {
				CompoundTag tag = at(at);
				tag.putInt("n", id);
				showAll("boltend", tag);
			}

			private CompoundTag at(Vec3 v) {
				return Run.at(v);
			}
		});
		return true;
	}

	/** A short circle with both arms, then it strikes and jumps on to whoever stands next to it. */
	private boolean lightning(ServerPlayer p) {
		ServerLevel level = p.level();
		sound(p, SoundEvents.BEACON_POWER_SELECT, 1, 1.8F);
		CompoundTag charge = at(p.position());
		charge.putInt("entity", p.getId());
		showAll("charge", charge);
		fresh.add(new Move() {
			int age;

			@Override
			public boolean tick() {
				age++;
				if (!p.isAlive() || p.level() != level) return true;
				if (age % 2 == 0) particles(level, ParticleTypes.ELECTRIC_SPARK, p.position().add(0, 1.3, 0), 8, 0.6, 0.3);
				if (age < 13) return false;
				Vec3 eye = p.getEyePosition(), look = p.getLookAngle(), end = eye.add(look.scale(34));
				var wall = level.clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
				if (wall.getType() != HitResult.Type.MISS) end = wall.getLocation();
				LivingEntity first = null;
				double far = eye.distanceTo(end);
				for (double d = 1; d < far && first == null; d += 0.6) for (LivingEntity e : near(level, eye.add(look.scale(d)), 0.9)) if (e != p) first = e;
				List<Vec3> points = new ArrayList<>(List.of(eye.add(look.scale(0.6)).subtract(0, 0.3, 0), first == null ? end : first.getBoundingBox().getCenter()));
				List<LivingEntity> chain = new ArrayList<>();
				while (first != null && chain.size() < 6) {
					chain.add(first);
					LivingEntity from = first;
					Vec3 middle = from.getBoundingBox().getCenter();
					first = near(level, middle, 7).stream().filter(e -> e != p && !(e instanceof ServerPlayer) && !chain.contains(e) && !(e instanceof net.minecraft.world.entity.decoration.ArmorStand)).min(java.util.Comparator.comparingDouble(e -> e.distanceToSqr(from))).orElse(null);
					if (first != null) points.add(first.getBoundingBox().getCenter());
				}
				for (int i = 0; i < chain.size(); i++) {
					strike(p, chain.get(i), i == 0 ? 18 : 10, look.multiply(1, 0, 1).scale(0.5).add(0, 0.4, 0));
					farParticles(level, ParticleTypes.ELECTRIC_SPARK, points.get(i + 1), 40, 0.4, 0.6);
				}
				Vec3 last = points.get(1);
				CompoundTag tag = at(last);
				net.minecraft.nbt.ListTag list = new net.minecraft.nbt.ListTag();
				points.forEach(v -> list.add(Run.at(v)));
				tag.put("points", list);
				showAll("bend_zap", tag);
				sound(p, SoundEvents.TRIDENT_THUNDER.value(), 1, 1.5F);
				sound(level, last, SoundEvents.LIGHTNING_BOLT_IMPACT, 2, 1);
				farParticles(level, ParticleTypes.EXPLOSION, last, 2, 0.4, 0);
				return true;
			}
		});
		return true;
	}

	// ------------------------------------------------------------------ defence

	private boolean shield(ServerPlayer p, Master m, int ticks, net.minecraft.sounds.SoundEvent sound) {
		m.guard = ticks;
		m.ward = m.element;
		sound(p, sound, 1.3F, 0.9F);
		CompoundTag tag = at(p.position());
		tag.putInt("entity", p.getId());
		tag.putInt("element", m.element.ordinal());
		tag.putInt("ticks", ticks);
		showAll("guard", tag);
		return true;
	}

	private void guard(ServerPlayer p, Master m) {
		m.guard--;
		ServerLevel level = p.level();
		Vec3 middle = p.position().add(0, 1, 0);
		double reach = m.ward == Element.FIRE ? 3.4 : 2.9;
		for (Entity e : level.getEntities(p, AABB.ofSize(middle, reach * 2 + 1, reach * 2 + 1, reach * 2 + 1), e -> e.isAlive() && !e.isSpectator())) {
			Vec3 out = e.getBoundingBox().getCenter().subtract(middle);
			if (out.length() > reach + 0.4) continue;
			out = out.lengthSqr() < 0.01 ? new Vec3(0, 1, 0) : out.normalize();
			if (e instanceof Projectile shot && shot.getOwner() != p) {
				if (m.ward == Element.FIRE) {
					particles(level, ParticleTypes.LAVA, e.position(), 6, 0.1, 0.1);
					e.discard();
				} else {
					shot.setDeltaMovement(out.scale(m.ward == Element.AIR ? Math.max(1.2, shot.getDeltaMovement().length()) : 0.15));
					shot.setOwner(p);
					shot.needsSync = true;
				}
				sound(e, SoundEvents.BREEZE_DEFLECT, 1, 1);
			} else if (e instanceof LivingEntity living && !(e instanceof ServerPlayer)) {
				boolean hot = m.ward == Element.FIRE && time % 10 == 0;
				if (hot) living.igniteForSeconds(5);
				strike(p, living, hot ? 4 : 0, out.multiply(1, 0, 1).scale(m.ward == Element.AIR ? 0.5 : 0.28).add(0, 0.08, 0));
			}
		}
		if (m.ward == Element.WATER) {
			p.clearFire();
			if (time % 14 == 0) p.heal(1);
			if (time % 16 == 0) sound(p, SoundEvents.BUBBLE_COLUMN_UPWARDS_AMBIENT, 1, 1);
		}
		if (m.ward == Element.FIRE && time % 12 == 0) sound(p, SoundEvents.FIRE_AMBIENT, 1.4F, 0.8F);
		if (m.ward == Element.AIR && time % 12 == 0) sound(p, SoundEvents.BREEZE_WHIRL, 1, 1.2F);
	}

	@Override
	protected float damageTaken(ServerPlayer p, DamageSource source, float amount) {
		Master m = master(p);
		if (m.element == Element.FIRE && source.is(DamageTypeTags.IS_FIRE)) return 0;
		if (m.element == Element.WATER && source.is(DamageTypeTags.IS_DROWNING)) return 0;
		// Earth stands in the way of its owner now and then, that should not cost anything.
		if (source.is(net.minecraft.world.damagesource.DamageTypes.IN_WALL) || source.is(net.minecraft.world.damagesource.DamageTypes.FALLING_BLOCK)) return 0;
		if (m.guard > 0 && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return m.ward == Element.WATER ? 0 : amount * 0.35F;
		return amount;
	}

	// ------------------------------------------------------------------ time

	@Override
	protected void tick() {
		moves.addAll(fresh);
		fresh.clear();
		moves.removeIf(m -> {
			if (!m.tick()) return false;
			m.end();
			return true;
		});
	}

	@Override
	protected void stop() {
		moves.addAll(fresh);
		fresh.clear();
		moves.forEach(Move::end);
		moves.clear();
		match.online().forEach(p -> featherLanding(p, 200));
	}
}
