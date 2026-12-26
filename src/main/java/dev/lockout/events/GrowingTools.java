package dev.lockout.events;

import dev.lockout.core.Growth;
import dev.lockout.events.Catalog.Group;
import dev.lockout.game.Marks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Every block makes the tool bigger, every kill the blade. Nothing is written on the items, so afterwards they are what they were. */
public final class GrowingTools extends Run {
	public enum Kind {
		BLADE, PICKAXE, AXE, SHOVEL, HOE;

		/** What is held, or null if it does not grow. */
		public static Kind of(ItemStack stack) {
			if (stack.is(ItemTags.PICKAXES)) return PICKAXE;
			if (stack.is(ItemTags.AXES)) return AXE;
			if (stack.is(ItemTags.SHOVELS)) return SHOVEL;
			if (stack.is(ItemTags.HOES)) return HOE;
			return stack.is(ItemTags.SWORDS) || stack.is(ItemTags.SPEARS) || stack.is(Items.MACE) || stack.is(Items.TRIDENT) ? BLADE : null;
		}

		/** A pickaxe also takes the dirt between the stones, otherwise it would hang in the air. */
		boolean digs(BlockState state) {
			return switch (this) {
				case PICKAXE -> state.is(BlockTags.MINEABLE_WITH_PICKAXE) || state.is(BlockTags.MINEABLE_WITH_SHOVEL);
				case AXE -> state.is(BlockTags.MINEABLE_WITH_AXE) || state.is(BlockTags.LEAVES);
				case SHOVEL -> state.is(BlockTags.MINEABLE_WITH_SHOVEL);
				case HOE -> state.is(BlockTags.MINEABLE_WITH_HOE) || state.is(BlockTags.CROPS);
				case BLADE -> false;
			};
		}
	}

	/** Swings of a blade are at least this far apart. */
	private static final int SWING = 8;

	/** A hole that opens from the block that was mined outwards. */
	private static final class Hole {
		final ServerPlayer by;
		final ServerLevel level;
		final BlockPos start;
		final Kind kind;
		final ItemStack tool;
		final double hardest;
		final List<BlockPos> blocks = new ArrayList<>();
		final List<ItemStack> loot = new ArrayList<>();
		int next;
		double far;

		Hole(ServerPlayer by, BlockPos start, Kind kind, double hardest) {
			this.by = by;
			this.level = by.level();
			this.start = start;
			this.kind = kind;
			this.tool = by.getMainHandItem().copy();
			this.hardest = hardest;
		}
	}

	private final Map<UUID, EnumMap<Kind, Integer>> counts = new HashMap<>();
	private final Map<UUID, Integer> swings = new HashMap<>();
	private final List<Hole> holes = new ArrayList<>();

	static List<EventDef> list() {
		Group g = new Group("mechanics");
		g.add("growing_tools", "diamond_pickaxe", "good", 3, 90, 1.3, "mining reach", s -> true, GrowingTools::new);
		return g.list;
	}

	private int count(ServerPlayer p, Kind kind) {
		var own = counts.get(p.getUUID());
		return own == null ? 0 : own.getOrDefault(kind, 0);
	}

	private int stage(ServerPlayer p, Kind kind) {
		return kind == null ? 0 : Growth.stage(count(p, kind), kind == Kind.BLADE);
	}

	// ------------------------------------------------------------------ hands

	@Override
	protected void join(ServerPlayer p) {
		lend(p, Kind.PICKAXE, Items.IRON_PICKAXE);
		lend(p, Kind.BLADE, Items.IRON_SWORD);
		p.inventoryMenu.broadcastChanges();
		// Whoever has just come sees everybody the way they are.
		each(o -> {
			for (Kind kind : Kind.values()) if (count(o, kind) > 0) show(p, "grown", size(o, kind, false));
		});
		for (Kind kind : Kind.values()) if (count(p, kind) > 0) showAll("grown", size(p, kind, false));
	}

	/** Nobody has to craft something first. */
	private static void lend(ServerPlayer p, Kind kind, net.minecraft.world.item.Item item) {
		Inventory inv = p.getInventory();
		for (int i = 0; i < inv.getContainerSize(); i++) if (Kind.of(inv.getItem(i)) == kind) return;
		int slot = -1;
		for (int i = 0; i < 36 && slot < 0; i++) if (inv.getItem(i).isEmpty()) slot = i;
		if (slot < 0) return;
		ItemStack stack = new ItemStack(item);
		stack.set(Marks.BORROWED, true);
		inv.setItem(slot, stack);
	}

	private static void takeBack(ServerPlayer p) {
		Inventory inv = p.getInventory();
		for (int i = 0; i < inv.getContainerSize(); i++) if (lent(inv.getItem(i))) inv.setItem(i, ItemStack.EMPTY);
		if (lent(p.containerMenu.getCarried())) p.containerMenu.setCarried(ItemStack.EMPTY);
		p.inventoryMenu.broadcastChanges();
	}

	private static boolean lent(ItemStack stack) {
		return Marks.borrowed(stack) && Kind.of(stack) != null;
	}

	@Override
	protected void dying(ServerPlayer p, DamageSource source) {
		takeBack(p);
	}

	@Override
	protected void leave(ServerPlayer p) {
		takeBack(p);
	}

	@Override
	protected void stop() {
		for (Hole hole : holes) spill(hole);
		holes.clear();
		match.online().forEach(GrowingTools::takeBack);
		each(p -> {
			if (counts.containsKey(p.getUUID())) sound(p, SoundEvents.ILLUSIONER_MIRROR_MOVE, 0.8F, 1.5F);
		});
	}

	// ------------------------------------------------------------------ growing

	private CompoundTag size(ServerPlayer p, Kind kind, boolean step) {
		CompoundTag tag = new CompoundTag();
		tag.putInt("entity", p.getId());
		tag.putInt("kind", kind.ordinal());
		tag.putDouble("size", Growth.size(count(p, kind), kind == Kind.BLADE));
		tag.putBoolean("step", step);
		return tag;
	}

	private void grow(ServerPlayer p, Kind kind, int by) {
		boolean blade = kind == Kind.BLADE;
		int before = count(p, kind), stage = Growth.stage(before, blade);
		counts.computeIfAbsent(p.getUUID(), id -> new EnumMap<>(Kind.class)).merge(kind, by, Integer::sum);
		if (stage == Growth.LAST) return;
		int now = stage(p, kind);
		showAll("grown", size(p, kind, now > stage));
		float pitch = (float) (0.7 + 0.22 * Growth.size(before + by, blade));
		if (now == stage) {
			sound(p, SoundEvents.EXPERIENCE_ORB_PICKUP, 0.35F, Math.min(2, pitch));
			return;
		}
		sound(p, SoundEvents.ANVIL_USE, 0.35F, 1.9F - now * 0.18F);
		sound(p, SoundEvents.PLAYER_LEVELUP, 0.7F, Math.min(2, pitch));
		if (now == Growth.LAST) sound(p, SoundEvents.TOTEM_USE, 0.6F, 1.1F);
		if (blade) say(p, now == Growth.LAST ? "blade_full" : "blade", count(p, kind));
		else say(p, now == Growth.LAST ? "full" : "size", Growth.wide(now), Growth.wide(now), Growth.deep(now));
	}

	@Override
	protected void tick(ServerPlayer p) {
		Kind kind = Kind.of(p.getMainHandItem());
		int count = kind == null ? 0 : count(p, kind), stage = stage(p, kind);
		boolean blade = kind == Kind.BLADE;
		gauge(p, (int) Math.round(Growth.size(count, blade) * 20), Growth.LAST * 20);
		if (!every(2)) return;
		add(p, Attributes.ENTITY_INTERACTION_RANGE, blade ? Growth.reach(stage) - 3 : 0);
		add(p, Attributes.BLOCK_INTERACTION_RANGE, blade ? 0 : stage * 0.6);
		multiply(p, Attributes.BLOCK_BREAK_SPEED, blade ? 1 : 1 + stage * 0.3);
		// Whoever digs down falls into the own hole.
		if (stage > 1 && !blade) softLanding(p, 60);
	}

	// ------------------------------------------------------------------ digging

	@Override
	protected void broken(ServerPlayer p, BlockPos pos, BlockState state) {
		Kind kind = Kind.of(p.getMainHandItem());
		float hardness = state.getDestroySpeed(p.level(), pos);
		// A ripe field breaks at once and still is work for a hoe.
		if (kind == null || !kind.digs(state) || hardness <= 0 && !state.is(BlockTags.CROPS)) return;
		grow(p, kind, 1);
		int stage = stage(p, kind);
		if (stage > 0 && !p.isShiftKeyDown()) open(p, pos, kind, stage, hardness);
	}

	private void open(ServerPlayer p, BlockPos pos, Kind kind, int stage, float hardness) {
		Hole hole = new Hole(p, pos.immutable(), kind, Math.max(5, hardness + 1.5));
		Direction ahead = Direction.getApproximateNearest(p.getLookAngle());
		int wide = Growth.wide(stage), deep = Growth.deep(stage), half = wide / 2;
		boolean flat = ahead.getAxis().isHorizontal();
		Direction side = flat ? ahead.getClockWise() : Direction.EAST, up = flat ? Direction.UP : Direction.SOUTH;
		int low = flat ? Growth.bottom(wide, p.blockPosition().getY() - pos.getY()) : -half;
		for (int d = 0; d < deep; d++) for (int s = -half; s <= half; s++) for (int u = low; u < low + wide; u++) {
			if (d != 0 || s != 0 || u != 0) hole.blocks.add(pos.relative(ahead, d).relative(side, s).relative(up, u));
		}
		hole.blocks.sort(Comparator.comparingDouble(b -> b.distSqr(pos)));
		holes.add(hole);
	}

	@Override
	protected void tick() {
		holes.removeIf(this::widen);
	}

	private boolean goes(Hole hole, BlockPos pos, BlockState state) {
		if (state.isAir() || state.hasBlockEntity() || !state.getFluidState().isEmpty() || !hole.kind.digs(state) || match.temp.contains(hole.level, pos)) return false;
		float hardness = state.getDestroySpeed(hole.level, pos);
		return hardness >= 0 && hardness <= hole.hardest && (!state.requiresCorrectToolForDrops() || hole.tool.isCorrectToolForDrops(state));
	}

	/** One ring further. @return true when all of it is gone */
	private boolean widen(Hole hole) {
		hole.far += 1.6;
		ServerLevel level = hole.level;
		int broken = 0;
		BlockPos last = null;
		int wreck = 0;
		while (hole.next < hole.blocks.size() && hole.blocks.get(hole.next).distSqr(hole.start) <= hole.far * hole.far) {
			BlockPos pos = hole.blocks.get(hole.next++);
			BlockState state = level.getBlockState(pos);
			if (!level.isLoaded(pos) || !goes(hole, pos, state)) continue;
			for (ItemStack drop : Block.getDrops(state, level, pos, null, hole.by, hole.tool)) gather(hole.loot, drop);
			state.spawnAfterBreak(level, pos, hole.tool, true, hole.by);
			level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
			if (broken++ % 5 == 0) farParticles(level, dust(state), Vec3.atCenterOf(pos), 7, 0.35, 0.15);
			last = pos;
			wreck = Block.getId(state);
		}
		if (broken > 0) {
			match.data(hole.by).count("mined", broken);
			level.levelEvent(2001, last, wreck);
			if (hole.far > 3) sound(level, Vec3.atCenterOf(last), SoundEvents.GENERIC_EXPLODE, 0.12F + (float) hole.far * 0.03F, 1.5F);
		}
		if (hole.next < hole.blocks.size()) return false;
		if (hole.blocks.size() > 100) {
			CompoundTag tag = at(Vec3.atCenterOf(hole.start));
			showAll("rumble", tag);
		}
		spill(hole);
		return true;
	}

	/** Hundreds of single items on the ground would only cost pictures per second. */
	private static void gather(List<ItemStack> loot, ItemStack drop) {
		for (ItemStack stack : loot) {
			if (drop.isEmpty()) return;
			if (!ItemStack.isSameItemSameComponents(stack, drop)) continue;
			int fits = Math.min(drop.getCount(), stack.getMaxStackSize() - stack.getCount());
			stack.grow(fits);
			drop.shrink(fits);
		}
		if (!drop.isEmpty()) loot.add(drop.copy());
	}

	private static void spill(Hole hole) {
		for (ItemStack stack : hole.loot) drop(hole.level, Vec3.atCenterOf(hole.start), stack);
		hole.loot.clear();
	}

	// ------------------------------------------------------------------ fields

	private static boolean tillable(ServerLevel level, BlockPos pos) {
		BlockState state = level.getBlockState(pos), above = level.getBlockState(pos.above());
		return (state.is(Blocks.GRASS_BLOCK) || state.is(Blocks.DIRT) || state.is(Blocks.DIRT_PATH)) && (above.isAir() || above.canBeReplaced() && above.getFluidState().isEmpty());
	}

	@Override
	protected boolean useBlock(ServerPlayer p, BlockPos pos) {
		ServerLevel level = p.level();
		if (Kind.of(p.getMainHandItem()) != Kind.HOE || !tillable(level, pos)) return false;
		grow(p, Kind.HOE, 1);
		int half = p.isShiftKeyDown() ? 0 : Growth.wide(stage(p, Kind.HOE)) / 2;
		if (half > 0) for (BlockPos flat : BlockPos.betweenClosed(pos.offset(-half, 0, -half), pos.offset(half, 0, half))) for (int up = 1; up >= -1; up--) {
			BlockPos at = flat.above(up).immutable();
			// The one in the middle is for the game itself.
			if (at.equals(pos) || match.temp.contains(level, at) || !tillable(level, at)) continue;
			if (!level.getBlockState(at.above()).isAir()) level.destroyBlock(at.above(), true, p);
			level.setBlock(at, Blocks.FARMLAND.defaultBlockState(), 3);
			break;
		}
		return false;
	}

	// ------------------------------------------------------------------ fighting

	@Override
	protected void kill(ServerPlayer p, LivingEntity victim) {
		Kind kind = Kind.of(p.getMainHandItem());
		if (kind == Kind.BLADE) grow(p, kind, 1);
		// For an axe a monster is as good as three logs.
		else if (kind == Kind.AXE) grow(p, kind, 3);
	}

	@Override
	protected void struck(ServerPlayer p, Entity target) {
		swing(p, target);
	}

	@Override
	protected void punch(ServerPlayer p) {
		swing(p, null);
	}

	/** Everything the blade passes on its way. */
	private void swing(ServerPlayer p, Entity target) {
		int stage = Kind.of(p.getMainHandItem()) == Kind.BLADE ? stage(p, Kind.BLADE) : 0;
		if (stage == 0 || time - swings.getOrDefault(p.getUUID(), -SWING) < SWING) return;
		swings.put(p.getUUID(), time);
		ServerLevel level = p.level();
		double reach = Growth.reach(stage), wide = Growth.angle(stage);
		Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
		CompoundTag tag = at(p.position().add(0, p.getBbHeight() * 0.62, 0));
		tag.putInt("entity", p.getId());
		tag.putDouble("reach", reach);
		tag.putDouble("wide", Math.acos(wide));
		tag.putDouble("yaw", p.getYRot());
		tag.putDouble("pitch", p.getXRot());
		showAll("big_swing", tag);
		sound(p, SoundEvents.PLAYER_ATTACK_SWEEP, 0.6F + stage * 0.12F, 1.15F - stage * 0.11F);
		float damage = (float) p.getAttributeValue(Attributes.ATTACK_DAMAGE);
		DamageSource source = level.damageSources().playerAttack(p);
		for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, AABB.ofSize(eye, reach * 2, reach * 2, reach * 2), e -> e != target && prey(p, e))) {
			Vec3 to = e.getBoundingBox().getCenter().subtract(eye);
			if (Math.sqrt(e.getBoundingBox().distanceToSqr(eye)) > reach || to.length() > 1.2 && to.normalize().dot(look) < wide || !p.hasLineOfSight(e)) continue;
			if (!e.hurtServer(level, source, damage)) continue;
			push(e, to.multiply(1, 0, 1).normalize().scale(0.35 + stage * 0.09).add(0, 0.18 + stage * 0.03, 0));
			particles(level, ParticleTypes.CRIT, e.getBoundingBox().getCenter(), 6, 0.3, 0.3);
		}
	}

	private static boolean prey(ServerPlayer p, LivingEntity e) {
		return e.isAlive() && !(e instanceof Player) && !(e instanceof ArmorStand) && !(e instanceof AbstractVillager) && !(e instanceof TamableAnimal pet && pet.isTame());
	}
}
