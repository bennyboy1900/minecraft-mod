package dev.lockout.pillars;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** The events of a round. Everything that can throw somebody down is announced first. */
public final class Happenings {
	/**
	 * @param warn     ticks between the announcement and the start
	 * @param duration ticks it lasts
	 */
	public record Happening(String id, String icon, int warn, int duration) {
	}

	public static final List<Happening> ALL = List.of(
			new Happening("gift_same", "bundle", 40, 1),
			new Happening("low_gravity", "phantom_membrane", 60, 20 * 20),
			new Happening("slime_bridges", "slime_block", 40, 20 * 35),
			new Happening("supply_drop", "chest", 20, 20 * 40),
			new Happening("pillars_move", "piston", 60, 20 * 14),
			new Happening("trail_blocks", "light_blue_stained_glass", 40, 20 * 25),
			new Happening("swap_all", "ender_pearl", 100, 1),
			new Happening("multishot", "arrow", 40, 20 * 25),
			new Happening("shockwave", "heavy_core", 80, 20 * 9),
			new Happening("magnet", "lodestone", 80, 20 * 8),
			new Happening("item_rain", "hopper", 30, 20 * 9),
			new Happening("tiny", "small_amethyst_bud", 50, 20 * 22),
			new Happening("anvils", "anvil", 60, 20 * 14),
			new Happening("hot_floor", "magma_block", 80, 20 * 18),
			new Happening("lightning", "lightning_rod", 60, 20 * 14),
			new Happening("double_items", "chest_minecart", 40, 20 * 30),
			new Happening("wind", "wind_charge", 80, 20 * 14),
			new Happening("hot_potato", "baked_potato", 60, 1));

	private final PillarsMode mode;
	private final Kit kit;
	private final List<Happening> bag = new ArrayList<>();
	private Happening current;
	/** Tick at which the current one really starts. */
	private int start;
	private int next = Integer.MAX_VALUE;
	private final Map<UUID, BlockPos> standing = new HashMap<>();
	private final Map<UUID, Integer> since = new HashMap<>();
	private final Set<Integer> seen = new HashSet<>();
	private double wind;
	private boolean doubling;

	Happenings(PillarsMode mode, Kit kit) {
		this.mode = mode;
		this.kit = kit;
	}

	private int now() {
		return mode.match().runningTicks();
	}

	private int interval() {
		return mode.settings().getInt("pl_event_interval") * 20;
	}

	void begin() {
		if (mode.settings().on("pl_events")) next = interval() * 3 / 4;
	}

	private void refill() {
		for (Happening h : ALL) {
			if (mode.settings().banned().contains("event:" + h.id)) continue;
			if (h.id.equals("double_items") && mode.settings().getInt("pl_interval") > 15) continue;
			bag.add(h);
		}
		Collections.shuffle(bag, mode.random());
	}

	/** Also the test command. */
	public void start(String id) {
		stop();
		current = ALL.stream().filter(h -> h.id.equals(id)).findFirst().orElse(null);
		if (current == null) return;
		start = now() + current.warn;
		next = Math.max(next, start + current.duration + interval() / 2);
		mode.announce("event." + id);
		mode.log(-1, current.icon, "event", "@lockout.pillars.event." + id);
		mode.match().sound(SoundEvents.NOTE_BLOCK_BELL, 1, 0.8F);
		mode.match().markDirty();
	}

	void tick(int now) {
		if (now >= next) {
			next = now + interval();
			if (bag.isEmpty()) refill();
			if (!bag.isEmpty()) start(bag.removeLast().id);
		}
		if (current == null) return;
		int t = now - start;
		if (t < 0) {
			if (t % 20 == 0 && t >= -60 && current.warn >= 60) mode.match().sound(SoundEvents.NOTE_BLOCK_HAT, 1, 1.2F);
			return;
		}
		if (t == 0) first(current.id);
		run(current.id, t);
		if (t >= current.duration) stop();
	}

	private void stop() {
		if (current == null) return;
		for (LivingEntity e : mode.fighters()) clear(e);
		doubling = false;
		standing.clear();
		since.clear();
		current = null;
		mode.match().markDirty();
	}

	void remove(ServerPlayer p) {
		clear(p);
	}

	private static void clear(LivingEntity e) {
		for (var a : List.of(Attributes.GRAVITY, Attributes.SAFE_FALL_DISTANCE, Attributes.SCALE, Attributes.JUMP_STRENGTH)) Toys.modify(e, a, "event", 0, Operation.ADD_VALUE);
	}

	boolean replacesItem(ServerPlayer p) {
		if (doubling) mode.give(p, mode.draw(p), false);
		return false;
	}

	private boolean running(String id) {
		return current != null && current.id.equals(id) && now() >= start;
	}

	// ------------------------------------------------------------------ beginnings

	private void first(String id) {
		Arena a = mode.arena();
		switch (id) {
			case "gift_same" -> {
				ItemStack gift = mode.pool().toy(mode.random(), 0.6);
				for (ServerPlayer p : mode.standing()) mode.give(p, gift.copy(), true);
			}
			case "low_gravity" -> {
				for (LivingEntity e : mode.fighters()) {
					Toys.modify(e, Attributes.GRAVITY, "event", -0.72, Operation.ADD_MULTIPLIED_TOTAL);
					Toys.modify(e, Attributes.SAFE_FALL_DISTANCE, "event", 12, Operation.ADD_VALUE);
				}
				mode.match().sound(SoundEvents.BEACON_ACTIVATE, 0.8F, 1.6F);
			}
			case "tiny" -> {
				for (LivingEntity e : mode.fighters()) {
					Toys.modify(e, Attributes.SCALE, "event", -0.55, Operation.ADD_MULTIPLIED_TOTAL);
					Toys.modify(e, Attributes.JUMP_STRENGTH, "event", 0.25, Operation.ADD_MULTIPLIED_TOTAL);
				}
				mode.match().sound(SoundEvents.PUFFER_FISH_BLOW_OUT, 1, 1.6F);
			}
			case "slime_bridges" -> bridges();
			case "supply_drop" -> crate();
			case "swap_all" -> swap();
			case "double_items" -> doubling = true;
			case "wind" -> wind = mode.random().nextDouble() * Math.PI * 2;
			case "hot_potato" -> {
				List<ServerPlayer> all = mode.standing();
				if (!all.isEmpty()) potato(all.get(mode.random().nextInt(all.size())));
			}
			default -> {
			}
		}
	}

	private void potato(ServerPlayer first) {
		LivingEntity[] holder = {first};
		int[] passed = {0};
		Prop potato = kit.prop(new ItemStack(Kit.toy("hot_potato")), first.position().add(0, 2.4, 0), 420, new Prop.Brain() {
		}).size(1.3F).motion(Prop.SPIN);
		kit.tell(first, "potato");
		mode.toys().go(null, t -> {
			LivingEntity h = holder[0];
			if (!h.isAlive() || h.isSpectator()) {
				potato.discard();
				return true;
			}
			int left = 360 - t;
			potato.setPos(h.position().add(0, h.getBbHeight() + 0.35, 0));
			if (t % Math.max(3, left / 18) == 0) kit.sound(h.position(), SoundEvents.NOTE_BLOCK_HAT, 1, 2 - left / 360F);
			if (t - passed[0] > 15) {
				// Hitting somebody hands it over, from any distance.
				LivingEntity hit = h instanceof ServerPlayer p && p.getLastHurtMob() != null && p.tickCount - p.getLastHurtMobTimestamp() < 3 ? p.getLastHurtMob() : null;
				LivingEntity next = hit != null ? hit : kit.living(h.position().add(0, 1, 0), 2.1).stream().filter(e -> e != holder[0] && mode.fighters().contains(e)).findFirst().orElse(null);
				if (next != null) {
					holder[0] = next;
					passed[0] = t;
					if (next instanceof ServerPlayer p) kit.tell(p, "potato");
					kit.sound(next.position(), SoundEvents.ITEM_PICKUP, 1, 0.6F);
				}
			}
			if (left > 0) return false;
			potato.discard();
			kit.blast(h.position().add(0, 0.3, 0), 2.6F, null, "hot_potato", true);
			return true;
		});
	}

	private void bridges() {
		List<BlockPos> pads = new ArrayList<>(mode.arena().pads);
		pads.sort(java.util.Comparator.comparingDouble(p -> Math.atan2(p.getX(), p.getZ() - Arena.Z)));
		for (int i = 0; i < pads.size(); i++) {
			BlockPos from = pads.get(i).below(), to = pads.get((i + 1) % pads.size()).below();
			if (pads.size() == 2 && i == 1) break;
			line(from, to, (t, pos) -> kit.lend(pos, (t % 5 == 0 ? Blocks.HONEY_BLOCK : Blocks.SLIME_BLOCK).defaultBlockState(), 20 * 33));
		}
		mode.match().sound(Kit.noise("block.slime_block.place"), 1.2F, 0.7F);
	}

	/** Walks along a line, a block every tick. */
	private void line(BlockPos from, BlockPos to, java.util.function.BiConsumer<Integer, BlockPos> action) {
		double length = Math.sqrt(from.distSqr(to));
		mode.toys().go(null, t -> {
			Vec3 at = Vec3.atCenterOf(from).lerp(Vec3.atCenterOf(to), Math.min(1, t / length));
			BlockPos pos = BlockPos.containing(at);
			action.accept(t, pos);
			if (t % 3 == 0) kit.particles(ParticleTypes.ITEM_SLIME, at.add(0, 0.6, 0), 4, 0.3, 0);
			return t >= length;
		});
	}

	private void crate() {
		BlockPos hub = mode.map().hub;
		Vec3 over = hub != null ? Vec3.atBottomCenterOf(hub) : mode.arena().centre(Arena.TOP + 1);
		BlockPos ground = kit.ground(BlockPos.containing(over).above(6), 40);
		if (ground == null) {
			ground = BlockPos.containing(over).below();
			for (BlockPos pos : BlockPos.betweenClosed(ground.offset(-1, 0, -1), ground.offset(1, 0, 1))) kit.place(pos.immutable(), Blocks.SPRUCE_PLANKS.defaultBlockState());
		}
		double land = ground.getY() + 1.3;
		kit.mark(new Vec3(over.x, land - 0.2, over.z), 2, 0xFFC23D, 160);
		Prop chute = kit.prop(new ItemStack(Kit.toy("emergency_parachute")), over.add(0, 40, 0), 400, new Prop.Brain() {
		}).size(3.6F);
		Prop crate = kit.prop(new ItemStack(Kit.toy("supply_crate")), over.add(0, 36, 0), 20 * 60, new Prop.Brain() {
			int hits;

			@Override
			public void tick(Prop crate) {
				if (crate.getY() > land) {
					crate.setPos(crate.getX(), Math.max(land - 0.3, crate.getY() - 0.24), crate.getZ());
					chute.setPos(crate.position().add(0, 2.4, 0));
				} else if (!chute.isRemoved()) {
					chute.discard();
					kit.sound(crate.position(), SoundEvents.BARREL_CLOSE, 1.4F, 0.6F);
					kit.particles(ParticleTypes.POOF, crate.position(), 25, 0.7, 0.05);
				}
				if (crate.age % 10 == 0) kit.particles(ParticleTypes.CAMPFIRE_SIGNAL_SMOKE, crate.position().add(0, 1.4, 0), 1, 0.05, 0.005);
			}

			@Override
			public void struck(Prop crate, ServerPlayer by) {
				if (!chute.isRemoved()) {
					// Shot out of the sky it drops like a stone.
					chute.discard();
					crate.setPos(crate.getX(), Math.max(land - 0.3, crate.getY() - 12), crate.getZ());
					return;
				}
				hits++;
				crate.bar(1 - hits / 5F);
				kit.crumbs(Blocks.SPRUCE_PLANKS.defaultBlockState(), crate.middle(), 14, 0.5);
				kit.sound(crate.position(), SoundEvents.ZOMBIE_ATTACK_WOODEN_DOOR, 0.7F, 1.1F);
				if (hits < 5) return;
				for (int i = 0; i < 6; i++) kit.drop(i < 2 ? mode.pool().prize(mode.random()) : mode.pool().loot(mode.random(), 1), crate.middle(), new Vec3(mode.random().nextGaussian() * 0.14, 0.38, mode.random().nextGaussian() * 0.14));
				kit.particles(ParticleTypes.FIREWORK, crate.middle(), 50, 0.4, 0.2);
				kit.sound(crate.position(), SoundEvents.PLAYER_LEVELUP, 1.2F, 0.9F);
				crate.discard();
			}
		});
		crate.width(1.4F).size(1.9F).tint(0xFFC23D);
	}

	private void swap() {
		List<ServerPlayer> all = new ArrayList<>(mode.standing());
		if (all.size() < 2) {
			// Alone the dummies have to serve.
			mode.fighters().stream().filter(e -> !(e instanceof ServerPlayer)).findFirst().ifPresent(e -> all.forEach(p -> mode.toys().exchange(p, e)));
			return;
		}
		Collections.shuffle(all, mode.random());
		List<Vec3> places = all.stream().map(Entity::position).toList();
		for (int i = 0; i < all.size(); i++) {
			ServerPlayer p = all.get(i);
			Vec3 to = places.get((i + 1) % all.size());
			p.stopRiding();
			kit.particles(ParticleTypes.REVERSE_PORTAL, p.position().add(0, 1, 0), 40, 0.3, 0.1);
			p.teleportTo(to.x, to.y, to.z);
			p.fallDistance = 0;
			kit.launch(p, Vec3.ZERO);
			mode.toys().soft(p, 40);
		}
		mode.match().sound(SoundEvents.PLAYER_TELEPORT, 1, 0.8F);
	}

	// ------------------------------------------------------------------ while they run

	private void run(String id, int t) {
		Arena a = mode.arena();
		switch (id) {
			case "pillars_move" -> {
				if (t % (Shift.TICKS * 2) == 0) move(t / (Shift.TICKS * 2));
			}
			case "trail_blocks" -> {
				BlockState glass = Kit.block("light_blue_stained_glass");
				for (LivingEntity e : mode.fighters()) {
					if (e.isCrouching() || e.getDeltaMovement().y > 0.1) continue;
					for (Vec3 at : List.of(e.position(), e.position().add(e.getDeltaMovement().multiply(4, 0, 4)))) kit.lend(BlockPos.containing(at.add(0, -0.4, 0)), glass, 50);
				}
			}
			case "multishot" -> split();
			case "shockwave" -> {
				if (t % 60 == 0) wave();
			}
			case "magnet" -> {
				Vec3 middle = a.centre(Arena.TOP + 2);
				if (t % 20 == 0) kit.ring(middle, a.ring, 0xB48CFF, 20);
				kit.particles(ParticleTypes.PORTAL, middle, 10, 1.5, 1.5);
				if (t % 2 == 0) for (LivingEntity e : mode.fighters()) {
					Vec3 way = middle.subtract(e.position());
					double force = e.isCrouching() ? 0.02 : e.onGround() ? 0.085 : 0.05;
					if (way.horizontalDistance() > 2) kit.launch(e, e.getDeltaMovement().add(way.multiply(1, 0, 1).normalize().scale(force)));
				}
			}
			case "item_rain" -> {
				if (t % 6 != 0) return;
				for (LivingEntity e : mode.fighters()) {
					Vec3 at = e.position().add(mode.random().nextGaussian() * 2, 14, mode.random().nextGaussian() * 2);
					kit.drop(mode.pool().loot(mode.random(), mode.random().nextInt(8) == 0 ? 1 : 0), at, Vec3.ZERO);
					kit.particles(ParticleTypes.CLOUD, at, 4, 0.2, 0.01);
				}
			}
			case "anvils" -> {
				if (t % 70 != 0 || t > current.duration - 60) return;
				for (LivingEntity e : mode.fighters()) for (int i = 0; i < 3; i++) {
					Vec3 at = i == 0 ? e.position() : e.position().add(mode.random().nextGaussian() * 2.2, 0, mode.random().nextGaussian() * 2.2);
					BlockPos ground = kit.ground(BlockPos.containing(at).above(), 6);
					if (ground == null) continue;
					kit.mark(Vec3.atBottomCenterOf(ground.above()), 0.9, 0xFF5146, 38);
					mode.toys().later(null, 12, () -> anvil(ground.above(14)));
				}
			}
			case "hot_floor" -> heat(t);
			case "lightning" -> {
				if (t % 40 != 0 || t > current.duration - 40) return;
				for (LivingEntity e : mode.fighters()) {
					Vec3 at = e.position().add(mode.random().nextGaussian() * 1.5, 0, mode.random().nextGaussian() * 1.5);
					BlockPos ground = kit.ground(BlockPos.containing(at).above(2), 8);
					if (ground == null) continue;
					Vec3 to = Vec3.atBottomCenterOf(ground.above());
					kit.mark(to, 1.7, 0x9BDCFF, 30);
					mode.toys().later(null, 30, () -> strike(to));
				}
			}
			case "wind" -> {
				// Three gusts, each one swells and fades.
				double force = Math.max(0, Math.sin(t / (double) current.duration * Math.PI * 6)) * 0.075;
				Vec3 way = new Vec3(Math.sin(wind), 0, Math.cos(wind));
				if (t % 45 == 0) mode.match().sound(SoundEvents.ELYTRA_FLYING, 0.35F, 1.3F);
				if (t % 2 == 0) for (LivingEntity e : mode.fighters()) {
					Vec3 upwind = e.position().subtract(way.scale(5)).add(0, 1.2, 0);
					if (force > 0.02) for (ServerPlayer p : mode.match().online()) if (p == e) kit.level.sendParticles(p, ParticleTypes.CLOUD, true, false, upwind.x, upwind.y, upwind.z, 0, way.x, 0.02, way.z, 0.9);
					boolean covered = kit.solid(BlockPos.containing(e.position().subtract(way.scale(1.2)).add(0, 0.5, 0)));
					if (!covered && force > 0.01) kit.launch(e, e.getDeltaMovement().add(way.scale(e.isCrouching() ? force * 0.25 : force)));
				}
			}
			default -> {
			}
		}
	}

	private void anvil(BlockPos pos) {
		if (!kit.level.getBlockState(pos).isAir()) return;
		FallingBlockEntity anvil = FallingBlockEntity.fall(kit.level, pos, Blocks.DAMAGED_ANVIL.defaultBlockState());
		anvil.disableDrop();
		anvil.setHurtsEntities(0.9F, 9);
		kit.level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
	}

	private void strike(Vec3 at) {
		LightningBolt bolt = EntityTypes.LIGHTNING_BOLT.create(kit.level, EntitySpawnReason.EVENT);
		if (bolt == null) return;
		bolt.snapTo(at);
		bolt.setVisualOnly(true);
		kit.level.addFreshEntity(bolt);
		for (LivingEntity e : kit.living(at.add(0, 1, 0), 2.1)) {
			kit.hurt(e, 5, null, "");
			kit.launch(e, e.position().subtract(at).multiply(1, 0, 1).normalize().scale(0.35).add(0, 0.35, 0));
		}
	}

	/** Every pillar goes its own way, one block at a time. */
	private void move(int step) {
		List<BlockPos> pads = mode.arena().pads;
		int[] span = mode.arena().span();
		for (int i = 0; i < pads.size(); i++) {
			// A slow swing up and back that is different for each of them.
			int phase = (step + i * 3) % 12;
			Direction way = phase < 5 ? Direction.UP : phase >= 6 && phase < 11 ? Direction.DOWN : null;
			if (way == null) continue;
			lift(pads.get(i), span, way);
		}
		mode.match().sound(SoundEvents.PISTON_EXTEND, 0.25F, 0.6F);
	}

	/** Pushes the top of a pillar and everything built on it, and fills or eats the shaft below. */
	void lift(BlockPos pad, int[] span, Direction way) {
		// The top may have moved before, so it is looked for.
		BlockPos top = null;
		for (int y = 9; y >= -9 && top == null; y--) if (kit.solid(pad.above(y)) && !kit.solid(pad.above(y + 1))) top = pad.above(y);
		if (top == null || top.getY() + 6 > mode.ceiling() + 8) return;
		List<BlockPos> moving = new ArrayList<>();
		List<BlockPos> below = new ArrayList<>();
		for (int dx = span[0]; dx <= span[1]; dx++) for (int dz = span[0]; dz <= span[1]; dz++) {
			for (int y = 0; y < 5; y++) {
				BlockPos pos = new BlockPos(pad.getX() + dx, top.getY() + y, pad.getZ() + dz);
				if (kit.solid(pos) && kit.soft(pos)) moving.add(pos);
				else if (y > 0) break;
			}
			below.add(new BlockPos(pad.getX() + dx, top.getY() - 1, pad.getZ() + dz));
		}
		if (way == Direction.DOWN) {
			below.removeIf(pos -> !kit.solid(pos) || !kit.soft(pos));
			below.forEach(pos -> kit.level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS));
			kit.shift(moving, way);
		} else {
			BlockState shaft = kit.level.getBlockState(below.get(below.size() / 2));
			kit.shift(moving, way);
			int y = top.getY();
			mode.toys().later(null, Shift.TICKS - 1, () -> {
				for (BlockPos pos : below) if (kit.level.getBlockState(pos.atY(y)).isAir() && kit.solid(pos)) kit.level.setBlockAndUpdate(pos.atY(y), shaft.isAir() ? Blocks.STONE_BRICKS.defaultBlockState() : shaft);
			});
		}
	}

	/** A ring runs from the centre over every height. Whoever stands on the ground when it passes gets thrown outwards. */
	private void wave() {
		Arena a = mode.arena();
		Set<UUID> hit = new HashSet<>();
		double speed = (a.ring + 14) / 40;
		kit.ring(a.centre(Arena.TOP + 1.2), a.ring + 14, 0xFF7A3D, 40);
		mode.match().sound(SoundEvents.WARDEN_SONIC_BOOM, 0.5F, 0.7F);
		mode.toys().go(null, t -> {
			double r = t * speed;
			for (LivingEntity e : mode.fighters()) {
				Vec3 way = e.position().subtract(a.centre(e.getY()));
				if (Math.abs(way.length() - r) > speed * 1.2 || !e.onGround() || !hit.add(e.getUUID())) continue;
				kit.launch(e, way.normalize().scale(e.isCrouching() ? 0.45 : 0.85).add(0, 0.36, 0));
				kit.sound(e.position(), SoundEvents.WIND_CHARGE_BURST, 1, 0.7F);
			}
			return t >= 40;
		});
	}

	private void heat(int t) {
		for (LivingEntity e : mode.fighters()) {
			if (!e.onGround()) continue;
			BlockPos under = BlockPos.containing(e.position().add(0, -0.3, 0));
			if (!under.equals(standing.put(e.getUUID(), under))) {
				since.put(e.getUUID(), t);
				continue;
			}
			int stay = t - since.getOrDefault(e.getUUID(), t);
			if (stay > 0 && stay % 6 == 0) kit.particles(ParticleTypes.LAVA, Vec3.atCenterOf(under).add(0, 0.6, 0), 2, 0.3, 0);
			kit.level.destroyBlockProgress(e.getId() * 31, under, Math.min(9, stay / 5));
			if (stay < 45) continue;
			kit.level.destroyBlockProgress(e.getId() * 31, under, -1);
			since.put(e.getUUID(), t);
			kit.sound(e.position(), SoundEvents.FIRE_EXTINGUISH, 0.8F, 0.8F);
			kit.loosen(under, Vec3.ZERO);
		}
	}

	/** Vanilla projectiles get two companions as soon as they show up. */
	private void split() {
		Arena a = mode.arena();
		for (Projectile shot : kit.level.getEntitiesOfClass(Projectile.class, AABB.ofSize(a.centre(Arena.TOP), a.border() * 2, 160, a.border() * 2))) {
			if (!seen.add(shot.getId()) || shot.tickCount > 2 || shot instanceof net.minecraft.world.entity.projectile.FishingHook) continue;
			for (int side : new int[] {-1, 1}) {
				if (!(shot.getType().create(kit.level, EntitySpawnReason.EVENT) instanceof Projectile copy)) continue;
				copy.restoreFrom(shot);
				copy.setUUID(UUID.randomUUID());
				copy.setDeltaMovement(shot.getDeltaMovement().yRot(side * 0.16F));
				if (copy instanceof net.minecraft.world.entity.projectile.arrow.AbstractArrow arrow) arrow.pickup = net.minecraft.world.entity.projectile.arrow.AbstractArrow.Pickup.DISALLOWED;
				kit.level.addFreshEntity(copy);
				seen.add(copy.getId());
			}
		}
	}

	void volley(Prop prop) {
		if (!running("multishot")) return;
		for (int side : new int[] {-1, 1}) {
			Prop copy = kit.prop(prop.item().copy(), prop.middle(), prop.life, prop.brain).motion(prop.motion()).size(prop.size());
			copy.owner = prop.owner;
			copy.velocity = prop.velocity.yRot(side * 0.2F);
			copy.gravity = prop.gravity;
			copy.seeks = prop.seeks;
		}
	}

	void end() {
		stop();
		next = Integer.MAX_VALUE;
	}

	void write(CompoundTag tag) {
		if (current == null) return;
		CompoundTag e = new CompoundTag();
		e.putString("id", current.id);
		e.putString("icon", current.icon);
		e.putInt("start", start);
		e.putInt("until", start + current.duration);
		tag.put("event", e);
	}
}
