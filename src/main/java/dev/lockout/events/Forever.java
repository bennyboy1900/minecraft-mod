package dev.lockout.events;

import dev.lockout.game.Abilities;
import dev.lockout.game.Marks;
import dev.lockout.game.Match;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Powers that events have left on tools. They work long after the event is over. */
final class Forever {
	private static final int FALL = 30;
	private final Match match;
	private final List<Trunk> falling = new ArrayList<>();
	private boolean felling;

	/** A tree on its way down. The clients show it, here only what drops out of it is kept. */
	private static final class Trunk {
		ServerLevel level;
		ServerPlayer owner;
		Vec3 foot;
		Vec3 way;
		double height;
		final List<ItemStack> loot = new ArrayList<>();
		BlockState wood;
		int left = FALL;
	}

	private final EventsMode mode;

	Forever(EventsMode mode, Match match) {
		this.mode = mode;
		this.match = match;
	}

	static List<ItemStack> drops(ServerPlayer player, BlockState state, BlockPos pos, ItemStack tool, List<ItemStack> drops) {
		if (!tool.has(Marks.SMELTING) || drops.isEmpty() || !dev.lockout.game.Tracker.isOre(state)) return drops;
		// With Silk Touch somebody wants the ore itself.
		if (drops.stream().anyMatch(s -> s.is(state.getBlock().asItem()))) return drops;
		List<ItemStack> done = Abilities.smelt(player.level(), drops);
		Vec3 at = Vec3.atCenterOf(pos);
		player.level().sendParticles(ParticleTypes.FLAME, at.x, at.y, at.z, 14, 0.28, 0.28, 0.28, 0.02);
		player.level().sendParticles(ParticleTypes.LAVA, at.x, at.y, at.z, 3, 0.2, 0.2, 0.2, 0);
		player.level().playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.35F, 1.5F);
		return done;
	}

	void broken(ServerPlayer player, BlockPos pos, BlockState state) {
		ItemStack axe = player.getMainHandItem();
		if (felling || player.isShiftKeyDown() || !axe.has(Marks.FELLING) || !state.is(BlockTags.LOGS) || !lowest(player.level(), pos)) return;
		cut(player, axe, pos, state, player.getLookAngle());
	}

	/** Only at the very bottom. Whoever chops higher up just wants that one log. */
	private static boolean lowest(ServerLevel level, BlockPos pos) {
		for (BlockPos n : BlockPos.betweenClosed(pos.offset(-1, -1, -1), pos.offset(1, -1, 1))) if (level.getBlockState(n).is(BlockTags.LOGS)) return false;
		// The end of a branch has nothing but air or leaves below it, and the trunk further down.
		Set<BlockPos> seen = new HashSet<>(Set.of(pos));
		ArrayDeque<BlockPos> next = new ArrayDeque<>(seen);
		while (!next.isEmpty() && seen.size() < 260) {
			for (BlockPos n : BlockPos.betweenClosed(next.peek().offset(-1, -1, -1), next.poll().offset(1, 1, 1))) {
				if (Math.abs(n.getX() - pos.getX()) > 9 || Math.abs(n.getZ() - pos.getZ()) > 9 || seen.contains(n) || !level.getBlockState(n).is(BlockTags.LOGS)) continue;
				if (n.getY() < pos.getY() && level.getBlockState(pos.below()).getCollisionShape(level, pos.below()).isEmpty()) return false;
				seen.add(n.immutable());
				next.add(n.immutable());
			}
		}
		return !level.getBlockState(pos.below()).is(BlockTags.LEAVES);
	}

	/** Lets the tree above this log fall, if it is one. The log itself is up to the caller. */
	boolean cut(ServerPlayer player, ItemStack axe, BlockPos pos, BlockState state, Vec3 look) {
		ServerLevel level = player.level();
		Set<BlockPos> logs = new HashSet<>();
		Set<BlockPos> leaves = new HashSet<>();
		if (!tree(level, pos, logs, leaves)) return false;
		felling = true;
		try {
			fell(player, axe, pos, state, logs, leaves, look);
		} finally {
			felling = false;
		}
		return true;
	}

	/** Collects what hangs on this log. @return false if a wall or a pillar is all that it is */
	static boolean tree(ServerLevel level, BlockPos pos, Set<BlockPos> logs, Set<BlockPos> leaves) {
		ArrayDeque<BlockPos> next = new ArrayDeque<>(List.of(pos));
		while (!next.isEmpty() && logs.size() < 220) {
			BlockPos at = next.poll();
			for (BlockPos n : BlockPos.betweenClosed(at.offset(-1, 0, -1), at.offset(1, 1, 1))) {
				if (n.getY() < pos.getY() || Math.abs(n.getX() - pos.getX()) > 9 || Math.abs(n.getZ() - pos.getZ()) > 9 || !level.getBlockState(n).is(BlockTags.LOGS)) continue;
				BlockPos log = n.immutable();
				if (!log.equals(pos) && logs.add(log)) next.add(log);
			}
		}
		// A wall of a log house has no leaves. Trees have plenty.
		ArrayDeque<BlockPos> crown = new ArrayDeque<>(logs);
		crown.add(pos);
		java.util.Map<BlockPos, Integer> depth = new java.util.HashMap<>();
		while (!crown.isEmpty() && leaves.size() < 420) {
			BlockPos at = crown.poll();
			int d = depth.getOrDefault(at, 0);
			if (d >= 5) continue;
			for (var side : net.minecraft.core.Direction.values()) {
				BlockPos n = at.relative(side);
				BlockState s = level.getBlockState(n);
				boolean crownBlock = s.is(BlockTags.LEAVES) && !(s.hasProperty(LeavesBlock.PERSISTENT) && s.getValue(LeavesBlock.PERSISTENT)) || s.is(Blocks.NETHER_WART_BLOCK) || s.is(Blocks.WARPED_WART_BLOCK) || s.is(Blocks.SHROOMLIGHT);
				if (!crownBlock || n.getY() < pos.getY() - 1 || !leaves.add(n)) continue;
				// Leaves that hold on to another tree stay there.
				if (s.hasProperty(LeavesBlock.DISTANCE) && s.getValue(LeavesBlock.DISTANCE) <= d) {
					leaves.remove(n);
					continue;
				}
				depth.put(n, d + 1);
				crown.add(n);
			}
		}
		return leaves.size() >= 5 && (!logs.isEmpty() || leaves.size() >= 12);
	}

	private void fell(ServerPlayer player, ItemStack axe, BlockPos foot, BlockState wood, Set<BlockPos> logs, Set<BlockPos> leaves, Vec3 towards) {
		ServerLevel level = player.level();
		Trunk t = new Trunk();
		t.level = level;
		t.owner = player;
		t.wood = wood;
		t.foot = Vec3.atBottomCenterOf(foot);
		Vec3 look = towards.multiply(1, 0, 1);
		t.way = look.lengthSqr() < 0.01 ? new Vec3(1, 0, 0) : look.normalize();
		List<Integer> spots = new ArrayList<>(), states = new ArrayList<>();
		List<BlockPos> all = new ArrayList<>(logs);
		all.addAll(leaves);
		for (BlockPos p : all) {
			BlockState s = level.getBlockState(p);
			t.loot.addAll(Block.getDrops(s, level, p, null, player, axe));
			t.height = Math.max(t.height, p.getY() - foot.getY() + 1);
			boolean hidden = leaves.contains(p);
			for (var side : net.minecraft.core.Direction.values()) hidden &= leaves.contains(p.relative(side));
			if (!hidden && spots.size() < 420) {
				spots.add((p.getX() - foot.getX() + 32) | (p.getY() - foot.getY() + 4) << 6 | (p.getZ() - foot.getZ() + 32) << 13);
				states.add(Block.getId(s));
			}
		}
		for (BlockPos p : all) level.setBlock(p, Blocks.AIR.defaultBlockState(), 2 | 16);
		for (BlockPos p : logs) level.updateNeighborsAt(p, wood.getBlock());
		axe.hurtAndBreak(Math.max(1, logs.size() / 3), player, net.minecraft.world.entity.EquipmentSlot.MAINHAND);
		falling.add(t);
		CompoundTag tag = Run.at(t.foot);
		tag.putString("id", "lumberjack");
		tag.putString("what", "tree");
		tag.putDouble("wx", t.way.x);
		tag.putDouble("wz", t.way.z);
		tag.putInt("ticks", FALL);
		tag.putIntArray("spots", spots.stream().mapToInt(i -> i).toArray());
		tag.putIntArray("states", states.stream().mapToInt(i -> i).toArray());
		match.online().stream().filter(p -> p.level() == level && p.distanceToSqr(t.foot) < 96 * 96).forEach(p -> match.effect(p, "event", tag.copy()));
		// Nothing but wood and leaves, and quiet. A forest gets cut down one tree after the other.
		level.playSound(null, foot, Run.named("block.wood.break"), SoundSource.BLOCKS, 0.5F, 0.7F);
	}

	// ------------------------------------------------------------------ boomerang

	/** A sword on its way out or back. */
	private static final class Flight {
		ServerLevel level;
		ServerPlayer owner;
		ItemStack sword;
		int slot, age, hits;
		float damage;
		Vec3 at, dir;
		boolean back;
		net.minecraft.world.entity.Display.ItemDisplay display;
		final Set<Integer> hit = new HashSet<>();
		final List<net.minecraft.world.entity.item.ItemEntity> found = new ArrayList<>();
	}

	private final List<Flight> flights = new ArrayList<>();
	private static final int OUT = 17;

	/** @return true if this right click has thrown a sword */
	boolean hurl(ServerPlayer player, ItemStack stack) {
		if (!stack.has(Marks.BOOMERANG) || player.getMainHandItem() != stack || player.isSpectator()) return false;
		Flight f = new Flight();
		f.level = player.level();
		f.owner = player;
		f.slot = player.getInventory().getSelectedSlot();
		f.damage = (float) player.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE);
		f.sword = stack.copy();
		f.dir = player.getLookAngle();
		f.at = player.getEyePosition().add(f.dir.scale(0.8)).add(0, -0.25, 0);
		f.display = net.minecraft.world.entity.EntityTypes.ITEM_DISPLAY.create(f.level, net.minecraft.world.entity.EntitySpawnReason.EVENT);
		if (f.display == null) return false;
		f.display.addTag(Run.TAG);
		f.display.setPos(f.at);
		f.display.setItemStack(f.sword.copy());
		f.display.setPosRotInterpolationDuration(1);
		f.display.setViewRange(2);
		f.display.setTransformationInterpolationDuration(1);
		f.display.setTransformation(spin(f, 0));
		Run.guard(f.display);
		f.level.addFreshEntity(f.display);
		player.getInventory().setItem(f.slot, ItemStack.EMPTY);
		player.swing(net.minecraft.world.InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, true);
		player.inventoryMenu.broadcastChanges();
		flights.add(f);
		f.level.playSound(null, f.at.x, f.at.y, f.at.z, SoundEvents.TRIDENT_THROW.value(), SoundSource.PLAYERS, 1, 1.4F);
		return true;
	}

	/** The slot a flying sword comes back to. */
	boolean reserved(ServerPlayer player, int slot) {
		for (Flight f : flights) if (f.owner == player && f.slot == slot) return true;
		return false;
	}

	/** Lies flat in the air and whirls, a little tilted. */
	private static com.mojang.math.Transformation spin(Flight f, float turn) {
		float yaw = (float) -Math.atan2(f.dir.x, f.dir.z);
		var q = new org.joml.Quaternionf().rotateY(-yaw).rotateZ(0.22F).rotateY(-turn).rotateX((float) Math.PI / 2);
		return new com.mojang.math.Transformation(new org.joml.Vector3f(), q, new org.joml.Vector3f(1.35F), new org.joml.Quaternionf());
	}

	private boolean fly(Flight f) {
		f.age++;
		boolean gone = f.owner.hasDisconnected() || f.owner.isRemoved() || !f.owner.isAlive() || f.owner.level() != f.level;
		if (gone || f.age > 160) {
			Vec3 to = gone ? f.at : f.owner.position();
			f.display.discard();
			Run.drop(f.level, to, f.sword);
			return true;
		}
		Vec3 before = f.at, hand = f.owner.getEyePosition().add(0, -0.4, 0);
		if (!f.back) {
			// Fast at first, slower at the turning point, with a bow to the side.
			double t = f.age / (double) OUT;
			Vec3 side = f.dir.cross(new Vec3(0, 1, 0));
			side = side.lengthSqr() < 0.01 ? new Vec3(1, 0, 0) : side.normalize();
			f.at = f.at.add(f.dir.scale(1.55 * (1 - t * 0.82))).add(side.scale(0.24 * Math.cos(t * Math.PI)));
			var wall = f.level.clip(new net.minecraft.world.level.ClipContext(before, f.at, net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, f.owner));
			if (wall.getType() != net.minecraft.world.phys.HitResult.Type.MISS) {
				f.at = wall.getLocation().subtract(f.dir.scale(0.3));
				f.back = true;
				f.level.playSound(null, f.at.x, f.at.y, f.at.z, SoundEvents.TRIDENT_HIT_GROUND, SoundSource.PLAYERS, 1, 1.5F);
				f.level.sendParticles(ParticleTypes.CRIT, f.at.x, f.at.y, f.at.z, 10, 0.2, 0.2, 0.2, 0.3);
			} else if (f.age >= OUT) f.back = true;
			if (f.back) f.hit.clear();
		} else {
			Vec3 way = hand.subtract(f.at);
			double speed = Math.min(1.9, 0.35 + (f.age - 8) * 0.075);
			if (way.length() <= speed + 0.6) {
				home(f);
				return true;
			}
			// On the way home nothing stops it.
			f.at = f.at.add(way.normalize().scale(speed));
		}
		f.display.setPos(f.at);
		f.display.setTransformationInterpolationDelay(0);
		f.display.setTransformation(spin(f, f.age * 1.15F));
		if (f.age % 3 == 0) f.level.playSound(null, f.at.x, f.at.y, f.at.z, SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 0.45F, 1.6F);
		if (f.age % 2 == 0) f.level.sendParticles(ParticleTypes.CRIT, f.at.x, f.at.y, f.at.z, 1, 0.2, 0.1, 0.2, 0);
		AABB path = new AABB(before, f.at).inflate(0.95, 0.7, 0.95);
		for (LivingEntity e : f.level.getEntitiesOfClass(LivingEntity.class, path, e -> e != f.owner && e.isAlive() && !e.isSpectator())) {
			if (!f.hit.add(e.getId())) continue;
			e.setInvulnerableTime(0);
			if (!e.hurtServer(f.level, f.level.damageSources().playerAttack(f.owner), f.damage)) continue;
			f.hits++;
			Vec3 at = e.getBoundingBox().getCenter();
			f.level.sendParticles(ParticleTypes.SWEEP_ATTACK, at.x, at.y, at.z, 1, 0, 0, 0, 0);
			f.level.playSound(null, at.x, at.y, at.z, SoundEvents.PLAYER_ATTACK_STRONG, SoundSource.PLAYERS, 1, 1.2F);
		}
		for (var item : f.level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, path)) if (!f.found.contains(item)) f.found.add(item);
		// Whatever lies on the way comes along.
		f.found.removeIf(i -> i.isRemoved());
		f.found.forEach(i -> {
			i.setPos(f.at.add(0, -0.2, 0));
			i.setDeltaMovement(Vec3.ZERO);
		});
		for (BlockPos p : BlockPos.betweenClosed(BlockPos.containing(f.at.add(-0.5, -0.3, -0.5)), BlockPos.containing(f.at.add(0.5, 0.3, 0.5)))) {
			BlockState s = f.level.getBlockState(p);
			if (!s.isAir() && s.getFluidState().isEmpty() && s.getCollisionShape(f.level, p).isEmpty() && s.getDestroySpeed(f.level, p) == 0 && s.canBeReplaced()) f.level.destroyBlock(p.immutable(), true, f.owner);
		}
		return false;
	}

	/** Lands in the hand it came from. */
	private void home(Flight f) {
		f.display.discard();
		ServerPlayer p = f.owner;
		if (f.hits > 0) f.sword.hurtAndBreak(f.hits, f.level, p, i -> {
		});
		Inventory inv = p.getInventory();
		if (!f.sword.isEmpty()) {
			// Whatever somebody has put there by hand in the meantime makes room again.
			ItemStack there = inv.getItem(f.slot);
			boolean fixed = Marks.locked(there);
			if (!fixed) inv.setItem(f.slot, f.sword);
			ItemStack rest = fixed ? f.sword : there;
			if (!rest.isEmpty() && !inv.add(rest)) Run.drop(f.level, p.position(), rest);
			p.inventoryMenu.broadcastChanges();
		}
		f.level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.TRIDENT_RETURN, SoundSource.PLAYERS, 1, 1.3F);
		f.level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.5F, 0.8F);
	}

	// ------------------------------------------------------------------ stolen hearts

	/** Half hearts that one has from the other. They stay there until one of the two dies. */
	private record Theft(java.util.UUID thief, java.util.UUID victim, int halves) {
	}

	private final List<Theft> thefts = new ArrayList<>();

	int stolen(java.util.UUID id) {
		int n = 0;
		for (Theft t : thefts) n += t.thief.equals(id) ? t.halves : t.victim.equals(id) ? -t.halves : 0;
		return n;
	}

	/** @return false if there is nothing left to take */
	boolean steal(ServerPlayer thief, ServerPlayer victim) {
		if (victim.getMaxHealth() <= 2 || thief.getMaxHealth() >= 60) return false;
		java.util.UUID a = thief.getUUID(), b = victim.getUUID();
		int n = 0;
		for (Theft t : List.copyOf(thefts)) if (t.thief.equals(a) && t.victim.equals(b)) {
			n = t.halves;
			thefts.remove(t);
		} else if (t.thief.equals(b) && t.victim.equals(a)) {
			n = -t.halves;
			thefts.remove(t);
		}
		n++;
		if (n > 0) thefts.add(new Theft(a, b, n));
		else if (n < 0) thefts.add(new Theft(b, a, -n));
		hearts(thief);
		hearts(victim);
		thief.setHealth(Math.min(thief.getMaxHealth(), thief.getHealth() + 1));
		return true;
	}

	private void hearts(ServerPlayer p) {
		Match.modifier(p, net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH, "stolen_hearts", stolen(p.getUUID()), net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE);
		if (p.getHealth() > p.getMaxHealth()) p.setHealth(p.getMaxHealth());
	}

	// ---- what was in the off hand of a witch

	private final java.util.Map<java.util.UUID, ItemStack> kept = new java.util.HashMap<>();

	/** Puts an item aside until the event is over. A second one goes into the inventory. */
	void keep(ServerPlayer p, ItemStack stack) {
		if (kept.putIfAbsent(p.getUUID(), stack) != null && !p.getInventory().add(stack)) p.level().addFreshEntity(new net.minecraft.world.entity.item.ItemEntity(p.level(), p.getX(), p.getY() + 1, p.getZ(), stack));
	}

	/** Takes the potion away and gives back what was there before. */
	void giveBack(ServerPlayer p) {
		ItemStack off = p.getOffhandItem(), stack = kept.remove(p.getUUID());
		if (off.has(Marks.BREW)) {
			p.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, ItemStack.EMPTY);
			off = ItemStack.EMPTY;
		}
		if (stack == null) return;
		if (off.isEmpty()) p.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, stack);
		else if (!p.getInventory().add(stack)) p.level().addFreshEntity(new net.minecraft.world.entity.item.ItemEntity(p.level(), p.getX(), p.getY() + 1, p.getZ(), stack));
	}

	CompoundTag saveKept() {
		CompoundTag tag = new CompoundTag();
		var ops = match.server.registryAccess().createSerializationContext(net.minecraft.nbt.NbtOps.INSTANCE);
		kept.forEach((id, stack) -> ItemStack.CODEC.encodeStart(ops, stack).result().ifPresent(t -> tag.put(id.toString(), t)));
		return tag;
	}

	void loadKept(CompoundTag tag) {
		kept.clear();
		var ops = match.server.registryAccess().createSerializationContext(net.minecraft.nbt.NbtOps.INSTANCE);
		tag.keySet().forEach(k -> ItemStack.CODEC.parse(ops, tag.get(k)).result().ifPresent(s -> kept.put(java.util.UUID.fromString(k), s)));
	}

	/** Everybody has their own hearts again, and nobody hears about it. */
	void clear() {
		thefts.clear();
		match.online().forEach(this::hearts);
	}

	/** Whoever took from this one or gave to him has the normal hearts again. */
	void died(ServerPlayer player) {
		java.util.UUID id = player.getUUID();
		if (!thefts.removeIf(t -> t.thief.equals(id) || t.victim.equals(id))) return;
		for (ServerPlayer p : match.online()) {
			hearts(p);
			if (p != player) p.level().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.6F, 1.3F);
			p.sendSystemMessage(net.minecraft.network.chat.Component.translatable("event.lockout.heart_theft.reset", player.getDisplayName()));
		}
	}

	net.minecraft.nbt.ListTag save() {
		net.minecraft.nbt.ListTag list = new net.minecraft.nbt.ListTag();
		for (Theft t : thefts) {
			CompoundTag tag = new CompoundTag();
			tag.putString("thief", t.thief.toString());
			tag.putString("victim", t.victim.toString());
			tag.putInt("halves", t.halves);
			list.add(tag);
		}
		return list;
	}

	void load(net.minecraft.nbt.ListTag list) {
		thefts.clear();
		for (int i = 0; i < list.size(); i++) {
			CompoundTag tag = list.getCompoundOrEmpty(i);
			thefts.add(new Theft(java.util.UUID.fromString(tag.getStringOr("thief", "")), java.util.UUID.fromString(tag.getStringOr("victim", "")), tag.getIntOr("halves", 0)));
		}
	}

	void tick() {
		// Modifiers do not survive a new body or a new connection.
		if (!thefts.isEmpty() && match.runningTicks() % 20 == 0) match.playing().forEach(this::hearts);
		// Somebody left as a witch and is back after the event.
		if (match.runningTicks() % 20 == 7) for (ServerPlayer p : match.playing()) if ((kept.containsKey(p.getUUID()) || p.getOffhandItem().has(Marks.BREW)) && !mode.witches()) giveBack(p);
		flights.removeIf(this::fly);
		falling.removeIf(t -> {
			if (t.left == 14) t.level.playSound(null, t.foot.x, t.foot.y + 3, t.foot.z, Run.named("block.azalea_leaves.step"), SoundSource.BLOCKS, 0.4F, 0.7F);
			if (--t.left > 0) return false;
			land(t);
			return true;
		});
	}

	/** Lies on the ground, breaks into its pieces, and whoever stood below had bad luck. */
	private void land(Trunk t) {
		var random = t.level.getRandom();
		Vec3 end = t.foot.add(t.way.scale(t.height));
		for (double d = 1; d <= t.height; d++) {
			Vec3 at = t.foot.add(t.way.scale(d));
			t.level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, t.wood), at.x, at.y + 0.4, at.z, 14, 0.5, 0.2, 0.5, 0.1);
			t.level.sendParticles(ParticleTypes.CLOUD, at.x, at.y + 0.2, at.z, 3, 0.7, 0.1, 0.7, 0.04);
		}
		t.level.playSound(null, end.x, end.y, end.z, Run.named("block.azalea_leaves.fall"), SoundSource.BLOCKS, 0.5F, 0.7F);
		t.level.playSound(null, t.foot.x, t.foot.y, t.foot.z, Run.named("block.wood.fall"), SoundSource.BLOCKS, 0.5F, 0.7F);
		for (LivingEntity e : t.level.getEntitiesOfClass(LivingEntity.class, new AABB(t.foot, end).inflate(1.2, 2, 1.2), e -> !(e instanceof Player))) {
			e.hurtServer(t.level, t.level.damageSources().fallingBlock(t.owner), 12);
		}
		List<ItemStack> packed = new ArrayList<>();
		for (ItemStack s : t.loot) {
			for (ItemStack p : packed) {
				if (!ItemStack.isSameItemSameComponents(p, s) || p.getCount() >= p.getMaxStackSize()) continue;
				int move = Math.min(s.getCount(), p.getMaxStackSize() - p.getCount());
				p.grow(move);
				s.shrink(move);
			}
			if (!s.isEmpty()) packed.add(s);
		}
		// In handfuls along the trunk, that looks like more than one big pile.
		for (ItemStack s : packed) while (!s.isEmpty()) {
			Vec3 at = t.foot.add(t.way.scale(0.5 + random.nextDouble() * Math.min(5, t.height)));
			BlockPos pos = BlockPos.containing(at.add(0, 0.6, 0));
			if (!t.level.getBlockState(pos).getCollisionShape(t.level, pos).isEmpty()) at = t.foot;
			Run.drop(t.level, at.add(0, 0.7, 0), s.split(Math.min(s.getCount(), 8)));
		}
	}

	/** Food that was only food for a minute. Also finds what was in a chest or on the ground when the event ended. */
	static void clean(ServerPlayer player) {
		Inventory inv = player.getInventory();
		for (int i = 0; i < inv.getContainerSize(); i++) clean(inv.getItem(i));
	}

	static void clean(ItemStack stack) {
		if (!stack.has(Marks.EDIBLE)) return;
		stack.remove(Marks.EDIBLE);
		stack.remove(DataComponents.FOOD);
		stack.remove(DataComponents.CONSUMABLE);
		var lines = stack.getOrDefault(DataComponents.LORE, net.minecraft.world.item.component.ItemLore.EMPTY).lines();
		// The last line was ours.
		if (!lines.isEmpty()) stack.set(DataComponents.LORE, lines.size() == 1 ? net.minecraft.world.item.component.ItemLore.EMPTY : new net.minecraft.world.item.component.ItemLore(lines.subList(0, lines.size() - 1)));
	}
}
