package dev.lockout.events;

import dev.lockout.core.Grips;
import dev.lockout.game.Marks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.protocol.game.ClientboundLevelEventPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * A backpack with eight robot arms. They go on building what the player builds, dig around what the player digs, fight with every weapon
 * from the pockets, and carry the player from wall to wall. Work and blows are decided here, the way through the air on the client,
 * like every movement of a player.
 */
public final class Exoskeleton extends Run {
	/** Even arms are on the right, odd ones on the left, from the top to the bottom. */
	public static final int ARMS = 8;
	/** Ticks between a block leaving the backpack and lying where it belongs, and until a blow lands. */
	public static final int CARRY = 6, BLOW = 6;
	/** Ticks a whole blow takes, and until a drill has reached its block. */
	public static final int STRIKE = 12, SWING_OUT = 5;
	public static final int SLASH = 0, CHOP = 1, THRUST = 2, UPPERCUT = 3, CROSS = 4;
	/** Until all arms are in the backpack and the backpack is gone. */
	public static final int FOLD = 44;
	/** The longest anybody is let down for. */
	private static final int DOWN = 300;
	private static final double WORK = 7.5, FIGHT = 9;
	/** A tool that is nearly gone is left alone. */
	private static final int SPARE = 8;
	private static final int[] WORKERS = {0, 1, 2, 3, 4, 5}, BUSY_LEGS = {0, 1, 2, 3};

	/** A structure that grows where the player looks. */
	private static final class Plan {
		final BlockState state;
		final ItemStack kind;
		final Direction.Axis flat;
		final int layer;
		Direction ahead;
		final LinkedHashSet<BlockPos> built = new LinkedHashSet<>();
		/** Blocks that still come after a single click. */
		int more;
		int last;

		Plan(BlockState state, ItemStack kind, Direction.Axis flat, int layer) {
			this.state = state;
			this.kind = kind;
			this.flat = flat;
			this.layer = layer;
		}
	}

	private record Load(int arm, BlockPos pos, Plan plan, int due) {
	}

	private static final class Drill {
		final BlockPos pos;
		final int from;
		double done;
		int shown = -1;

		Drill(BlockPos pos, int from) {
			this.pos = pos;
			this.from = from;
		}
	}

	private static final class Weapon {
		/** Empty for a bare claw. */
		ItemStack stack = ItemStack.EMPTY;
		int ready, due = -1;
		LivingEntity target;
		int blows;
	}

	private static final class Wearer {
		boolean walks, uses, landed, folded;
		int held;
		// building
		Plan plan;
		final List<Load> loads = new ArrayList<>();
		// digging
		BlockPos dig;
		Direction face = Direction.UP;
		int digSeen;
		final Drill[] drills = new Drill[ARMS];
		boolean warned;
		// fighting
		boolean fights;
		int calm;
		/** One blow after the other: that hits harder than a heap of arms. */
		int blow;
		LivingEntity prey;
		final Weapon[] weapons = new Weapon[ARMS];
		/** When every arm has its hand free again. */
		final int[] free = new int[ARMS];
		/** What each arm holds on to, for everybody who has just come close. */
		final Map<Integer, CompoundTag> grips = new HashMap<>();
	}

	private final Map<UUID, Wearer> wearers = new HashMap<>();
	private int closing = -1;

	static List<EventDef> list() {
		Catalog.Group g = new Catalog.Group("mechanics");
		g.add("exoskeleton", "netherite_chestplate", "good", 4, 120, 1.5, "body camera push gravity speed sneak swing input ground mining reach", s -> true, Exoskeleton::new);
		return g.list;
	}

	// ------------------------------------------------------------------ on and off

	@Override
	protected void join(ServerPlayer p) {
		if (closing >= 0) return;
		wearers.put(p.getUUID(), new Wearer());
		tell(p, true);
		for (ServerPlayer o : players()) if (o != p && wearers.containsKey(o.getUUID())) tell(o, true);
		if (time < 5) say(p, "on");
	}

	private Wearer of(ServerPlayer p) {
		Wearer w = wearers.get(p.getUUID());
		return w == null || w.folded ? null : w;
	}

	/** Repeated all the time, for everybody who has just come close enough to see it. */
	private void tell(ServerPlayer p, boolean on) {
		Wearer w = wearers.get(p.getUUID());
		CompoundTag tag = new CompoundTag();
		tag.putInt("entity", p.getId());
		tag.putBoolean("on", on);
		tag.putBoolean("walks", w != null && w.walks);
		tag.putBoolean("fights", w != null && w.fights);
		showAll("exo", tag);
	}

	private CompoundTag arm(ServerPlayer p, int arm) {
		CompoundTag tag = new CompoundTag();
		tag.putInt("entity", p.getId());
		tag.putInt("arm", arm);
		return tag;
	}

	/** Everybody who could see it, apart from those far away. */
	private void near(ServerPlayer p, String what, CompoundTag tag) {
		for (ServerPlayer o : match.online()) if (o.level() == p.level() && o.distanceToSqr(p) < 128 * 128) show(o, what, tag.copy());
	}

	private void idle(ServerPlayer p, int arm) {
		near(p, "exo_idle", arm(p, arm));
	}

	private void item(CompoundTag tag, ServerPlayer p, ItemStack stack) {
		if (!stack.isEmpty()) tag.store("item", ItemStack.CODEC, p.registryAccess().createSerializationContext(NbtOps.INSTANCE), stack.copyWithCount(1));
	}

	private boolean free(Wearer w, int arm) {
		return w.free[arm] <= time && w.drills[arm] == null && w.weapons[arm] == null;
	}

	/** While four arms carry the player, the upper four are left for work. */
	private static int[] workers(Wearer w) {
		return w.walks ? BUSY_LEGS : WORKERS;
	}

	@Override
	protected void tick() {
		if (closing < 0 && left() <= 1) {
			closing = time;
			for (ServerPlayer p : players()) {
				Wearer w = of(p);
				if (w == null) continue;
				stopWork(p, w);
				near(p, "exo_land", arm(p, 0));
				say(p, "off");
			}
			length = time + FOLD + 20;
			match.markDirty();
		}
		if (closing < 0) return;
		boolean all = true;
		for (ServerPlayer p : players()) {
			Wearer w = wearers.get(p.getUUID());
			if (w == null || w.folded) continue;
			featherLanding(p, 60);
			if (!p.onGround() && !p.isInWater() && !p.isPassenger() && !p.getAbilities().flying && time - closing < DOWN) {
				all = false;
				continue;
			}
			w.folded = true;
			w.walks = false;
			multiply(p, Attributes.BLOCK_BREAK_SPEED, 1);
			tell(p, false);
			sound(p, net.minecraft.sounds.SoundEvent.createVariableRangeEvent(dev.lockout.Lockout.id("exo.fold")), 0.9F, 1);
		}
		if (!all) length = Math.max(length, time + FOLD + 2);
	}

	@Override
	protected void tick(ServerPlayer p) {
		Wearer w = of(p);
		if (w == null) return;
		if (every(20)) {
			tell(p, true);
			if (w.fights) for (int i = 0; i < ARMS; i++) if (w.weapons[i] != null) show(p, i, w.weapons[i]);
			w.grips.values().forEach(t -> others(p, "exo_grip", t));
		}
		if (closing >= 0) return;
		if (w.walks) {
			featherLanding(p, 60);
			p.resetFallDistance();
			// A body that hangs on four arms works as calmly as one that stands.
			multiply(p, Attributes.BLOCK_BREAK_SPEED, p.onGround() ? 1 : 5);
		}
		build(p, w);
		dig(p, w);
		fight(p, w);
	}

	private void others(ServerPlayer p, String what, CompoundTag tag) {
		for (ServerPlayer o : match.online()) if (o != p && o.level() == p.level() && o.distanceToSqr(p) < 128 * 128) show(o, what, tag.copy());
	}

	private void stopWork(ServerPlayer p, Wearer w) {
		w.plan = null;
		w.loads.clear();
		for (int i = 0; i < ARMS; i++) {
			undrill(p, w, i);
			w.weapons[i] = null;
			idle(p, i);
		}
		w.dig = null;
		w.fights = false;
	}

	private void takeOff(ServerPlayer p) {
		Wearer w = wearers.remove(p.getUUID());
		if (w == null) return;
		for (int i = 0; i < ARMS; i++) undrill(p, w, i);
		if (!w.folded) tell(p, false);
	}

	@Override
	protected void dying(ServerPlayer p, DamageSource source) {
		takeOff(p);
	}

	@Override
	protected void leave(ServerPlayer p) {
		takeOff(p);
	}

	@Override
	protected void stop() {
		for (ServerPlayer p : match.online()) {
			// Whoever is still up there when somebody ends the event comes down safely all the same.
			if (wearers.containsKey(p.getUUID()) && !p.onGround()) featherLanding(p, 200);
			takeOff(p);
		}
		wearers.clear();
	}

	// ------------------------------------------------------------------ keys

	@Override
	protected void action(ServerPlayer p, String what, int value) {
		Wearer w = of(p);
		if (w == null) return;
		String[] part = what.split(":");
		switch (part[0]) {
			case "exo_walk" -> {
				if (closing >= 0) return;
				w.walks = value == 1;
				if (!w.walks) {
					featherLanding(p, 200);
					multiply(p, Attributes.BLOCK_BREAK_SPEED, 1);
				} else for (int i = BUSY_LEGS.length; i < ARMS; i++) {
					// Those are needed to hold on.
					undrill(p, w, i);
					if (w.weapons[i] != null) idle(p, i);
					w.weapons[i] = null;
				}
				w.grips.clear();
				tell(p, true);
			}
			case "exo_grip" -> {
				Vec3 at = part.length < 3 ? null : point(part[2]);
				int arm = part.length < 3 ? -1 : number(part[1]);
				if (at == null || arm < 0 || arm >= ARMS || at.distanceTo(p.position()) > Grips.REACH + 8) return;
				CompoundTag tag = arm(p, arm);
				tag.merge(at(at));
				tag.putInt("face", value);
				w.grips.put(arm, tag);
				others(p, "exo_grip", tag);
			}
			case "exo_free" -> {
				if (w.grips.remove(value) != null) others(p, "exo_free", arm(p, value));
			}
			case "exo_use" -> w.uses = value == 1;
			case "exo_dig" -> {
				Vec3 at = part.length < 2 ? null : point(part[1]);
				w.dig = at == null || closing >= 0 ? null : BlockPos.containing(at);
				w.face = Direction.from3DDataValue(Math.floorMod(value, 6));
				w.digSeen = time;
			}
			case "skill" -> {
				if (closing < 0) attack(p, w);
			}
			default -> {
			}
		}
	}

	private static int number(String text) {
		try {
			return Integer.parseInt(text);
		} catch (NumberFormatException e) {
			return -1;
		}
	}

	private static Vec3 point(String text) {
		String[] n = text.split(",");
		if (n.length != 3) return null;
		try {
			Vec3 at = new Vec3(Double.parseDouble(n[0]), Double.parseDouble(n[1]), Double.parseDouble(n[2]));
			return Double.isFinite(at.lengthSqr()) ? at : null;
		} catch (NumberFormatException e) {
			return null;
		}
	}

	// ------------------------------------------------------------------ building

	/** What can be repeated without thinking: whole blocks and everything one builds walls and floors with. */
	private static boolean simple(ServerLevel level, BlockPos pos, BlockState state) {
		if (state.hasBlockEntity() || !state.getFluidState().isEmpty()) return false;
		Block b = state.getBlock();
		return state.isCollisionShapeFullBlock(level, pos) || b instanceof SlabBlock || b instanceof StairBlock || b instanceof FenceBlock || b instanceof WallBlock || b instanceof IronBarsBlock;
	}

	@Override
	protected void placed(ServerPlayer p, BlockPos pos, ItemStack stack, Direction face) {
		Wearer w = of(p);
		if (w == null || closing >= 0) return;
		ServerLevel level = p.level();
		BlockState state = level.getBlockState(pos);
		if (!(stack.getItem() instanceof BlockItem) || !simple(level, pos, state)) {
			w.plan = null;
			return;
		}
		// Whoever sneaks sets a single block, and the arms only go on while the key is held.
		boolean careful = p.isShiftKeyDown() && !w.walks;
		Plan old = w.plan;
		if (old != null && time - old.last < 40 && ItemStack.isSameItemSameComponents(old.kind, stack) && pos.get(old.flat) == old.layer) {
			// Still the same wall.
			old.built.add(pos);
			old.last = time;
			if (!careful) old.more = Math.max(old.more, 3);
			if (face.getAxis().isHorizontal()) old.ahead = face;
			return;
		}
		Direction look = Direction.fromYRot(p.getYRot());
		boolean low = pos.getY() < p.blockPosition().getY(), over = pos.getY() > p.getEyeY() + 0.6;
		Direction.Axis flat;
		if (low || over && face.getAxis().isHorizontal() || face == Direction.DOWN) flat = Direction.Axis.Y;
		// A wall stands across the view, or goes on along the side that was clicked.
		else flat = face.getAxis().isHorizontal() && face.getAxis() != look.getAxis() ? face.getClockWise().getAxis() : look.getAxis();
		Plan plan = new Plan(state, stack.copyWithCount(1), flat, pos.get(flat));
		plan.ahead = face.getAxis().isHorizontal() ? face : look;
		plan.built.add(pos);
		plan.last = time;
		plan.more = careful ? 0 : 4;
		w.plan = plan;
	}

	private static boolean holds(ServerPlayer p, Plan plan) {
		return ItemStack.isSameItemSameComponents(p.getMainHandItem(), plan.kind) || ItemStack.isSameItemSameComponents(p.getOffhandItem(), plan.kind);
	}

	/** Where the next blocks belong: the place on the wall or the floor the eyes are on. */
	private static Vec3 aim(ServerPlayer p, Plan plan) {
		Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
		Vec3 ahead = Vec3.atLowerCornerOf(plan.ahead.getUnitVec3i());
		if (plan.flat == Direction.Axis.Y) {
			Vec3 flat = Vec3.directionFromRotation(0, p.getYRot());
			// Whoever looks at the own feet wants to go on in the direction they build in.
			if (p.getXRot() > 62) return onLayer(plan, p.position().add(ahead.scale(4)));
			double far = Math.abs(look.y) < 0.05 ? 99 : (plan.layer + 0.5 - eye.y) / look.y;
			double out = far <= 0 || far > 40 ? 5.5 : Math.min(5.5, look.horizontalDistance() * far);
			return onLayer(plan, p.position().add(flat.scale(out)));
		}
		double way = look.get(plan.flat), far = Math.abs(way) < 0.05 ? 99 : (plan.layer + 0.5 - eye.get(plan.flat)) / way;
		return onLayer(plan, eye.add(look.scale(far <= 0 || far > 6.5 ? 5 : far)));
	}

	private static Vec3 onLayer(Plan plan, Vec3 at) {
		return at.with(plan.flat, plan.layer + 0.5);
	}

	private void build(ServerPlayer p, Wearer w) {
		w.loads.removeIf(l -> {
			if (l.due > time) return false;
			put(p, w, l);
			return true;
		});
		w.held = w.uses ? w.held + 1 : 0;
		if (w.plan == null && w.held > 3) w.plan = bridge(p, w);
		Plan plan = w.plan;
		if (plan == null) return;
		if (w.uses && holds(p, plan)) plan.last = time;
		if (time - plan.last > 40 || !holds(p, plan) || w.fights) {
			w.plan = null;
			return;
		}
		if (!w.uses && plan.more <= 0) return;
		if (stock(p, plan.kind) <= w.loads.size()) return;
		BlockPos next = next(p, w, plan);
		if (next == null) return;
		double side = side(p, Vec3.atCenterOf(next));
		// The arm on the side of the block goes first, so that they do not cross each other.
		int most = w.walks ? BUSY_LEGS.length : ARMS;
		for (int k = 0; k < most; k++) {
			int arm = k * 2 % most + (k * 2 < most == side >= 0 ? 0 : 1);
			if (!free(w, arm)) continue;
			plan.more--;
			w.free[arm] = time + CARRY + 2;
			w.loads.add(new Load(arm, next, plan, time + CARRY));
			CompoundTag tag = arm(p, arm);
			tag.merge(at(Vec3.atCenterOf(next)));
			item(tag, p, plan.kind);
			near(p, "exo_build", tag);
			// One after the other looks better than all at once, and is quicker than anybody can walk.
			return;
		}
	}

	/** Nothing in front to build on, but ground under the feet: then it goes on from there, out over the edge. */
	private Plan bridge(ServerPlayer p, Wearer w) {
		ItemStack stack = p.getMainHandItem().getItem() instanceof BlockItem ? p.getMainHandItem() : p.getOffhandItem();
		if (w.fights || w.walks || !p.onGround() || p.getXRot() < -20 || !(stack.getItem() instanceof BlockItem item)) return null;
		ServerLevel level = p.level();
		Vec3 eye = p.getEyePosition();
		if (level.clip(new ClipContext(eye, eye.add(p.getLookAngle().scale(5)), ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, p)).getType() != HitResult.Type.MISS) return null;
		BlockPos under = p.getOnPos();
		BlockState state = item.getBlock().defaultBlockState();
		if (!simple(level, under, state) || level.getBlockState(under).getCollisionShape(level, under).isEmpty()) return null;
		Plan plan = new Plan(state, stack.copyWithCount(1), Direction.Axis.Y, under.getY());
		plan.ahead = Direction.fromYRot(p.getYRot());
		plan.built.add(under);
		plan.last = time;
		return plan;
	}

	private BlockPos next(ServerPlayer p, Wearer w, Plan plan) {
		ServerLevel level = p.level();
		Vec3 aim = aim(p, plan), eye = p.getEyePosition(), feet = onLayer(plan, p.position());
		boolean floor = plan.flat == Direction.Axis.Y;
		while (plan.built.size() > 160) plan.built.remove(plan.built.getFirst());
		BlockPos best = null;
		double least = 99;
		Set<BlockPos> seen = new HashSet<>();
		for (Load l : w.loads) seen.add(l.pos);
		for (BlockPos from : plan.built) for (Direction d : Direction.values()) {
			if (d.getAxis() == plan.flat) continue;
			BlockPos pos = from.relative(d);
			if (!seen.add(pos)) continue;
			Vec3 at = Vec3.atCenterOf(pos);
			if (at.distanceTo(eye) > WORK) continue;
			double score = at.distanceTo(aim);
			if (floor) {
				// A way three blocks wide, from the feet to where the eyes are.
				Vec3 line = aim.subtract(feet);
				double t = line.lengthSqr() < 0.01 ? 0 : Math.clamp(at.subtract(feet).dot(line) / line.lengthSqr(), 0, 1), aside = at.distanceTo(feet.add(line.scale(t)));
				if (aside > 1.55) continue;
				// First the middle, far enough ahead to go on walking, then the sides.
				score = at.distanceTo(feet) + aside * 2.2;
			} else if (score > 2.3) continue;
			if (score >= least || !fits(p, level, pos, plan.state)) continue;
			least = score;
			best = pos;
		}
		return best;
	}

	private boolean fits(ServerPlayer p, ServerLevel level, BlockPos pos, BlockState state) {
		if (!level.isLoaded(pos) || !level.getWorldBorder().isWithinBounds(pos) || level.isOutsideBuildHeight(pos)) return false;
		BlockState now = level.getBlockState(pos);
		if (!now.canBeReplaced() || now.getFluidState().is(FluidTags.LAVA) && !now.getFluidState().isSource() || match.temp.contains(level, pos)) return false;
		if (state.getBlock() instanceof FallingBlock && level.getBlockState(pos.below()).canBeReplaced()) return false;
		return state.canSurvive(level, pos) && level.isUnobstructed(state, pos, CollisionContext.empty()) && match.mode().allowPlace(p, pos);
	}

	private static boolean usable(ItemStack stack, ItemStack kind) {
		return ItemStack.isSameItemSameComponents(stack, kind) && !Marks.auctioned(stack) && !Marks.fixed(stack) && !Marks.lent(stack);
	}

	private static int stock(ServerPlayer p, ItemStack kind) {
		if (p.hasInfiniteMaterials()) return 999;
		int sum = 0;
		Inventory inv = p.getInventory();
		for (int i = 0; i < inv.getContainerSize(); i++) if (usable(inv.getItem(i), kind)) sum += inv.getItem(i).getCount();
		return sum;
	}

	/** One block out of the pockets. What is in the hand comes last. */
	private static boolean pay(ServerPlayer p, ItemStack kind) {
		if (p.hasInfiniteMaterials()) return true;
		Inventory inv = p.getInventory();
		int found = -1;
		for (int i = 0; i < inv.getContainerSize(); i++) {
			if (!usable(inv.getItem(i), kind)) continue;
			if (found < 0 || found == inv.getSelectedSlot()) found = i;
		}
		if (found < 0) return false;
		inv.getItem(found).shrink(1);
		return true;
	}

	/** An arm lets go of its block. Only now it leaves the pockets, so nothing is ever lost on the way. */
	private void put(ServerPlayer p, Wearer w, Load l) {
		ServerLevel level = p.level();
		if (Vec3.atCenterOf(l.pos).distanceTo(p.getEyePosition()) > WORK + 4 || !fits(p, level, l.pos, l.plan.state) || !pay(p, l.plan.kind)) return;
		BlockState state = Block.updateFromNeighbourShapes(l.plan.state, level, l.pos);
		if (state.isAir()) state = l.plan.state;
		level.setBlock(l.pos, state, 3);
		state.getBlock().setPlacedBy(level, l.pos, state, p, l.plan.kind.copy());
		var type = state.getSounds(level);
		type.placeSound().ifPresent(s -> level.playSound(null, l.pos, s.value(), net.minecraft.sounds.SoundSource.BLOCKS, (type.volume() + 1) / 2, type.pitch() * (0.8F + random.nextFloat() * 0.15F)));
		l.plan.built.add(l.pos);
	}

	// ------------------------------------------------------------------ digging

	private static boolean pickaxe(ServerPlayer p) {
		return p.getMainHandItem().is(ItemTags.PICKAXES);
	}

	/** How much is left of a tool, or very much if it does not wear off. */
	private static int life(ItemStack stack) {
		return stack.isDamageableItem() ? stack.getMaxDamage() - stack.getDamageValue() : 99999;
	}

	private void dig(ServerPlayer p, Wearer w) {
		boolean on = w.dig != null && time - w.digSeen < 16 && pickaxe(p) && !w.fights && Vec3.atCenterOf(w.dig).distanceTo(p.getEyePosition()) < WORK;
		if (on && life(p.getMainHandItem()) <= SPARE) {
			if (!w.warned) {
				say(p, "worn");
				w.warned = true;
			}
			on = false;
		}
		ServerLevel level = p.level();
		if (!on) {
			// The arms wait a moment at the wall, between two blocks nobody holds the key exactly.
			if (time - w.digSeen > 8 || !pickaxe(p) || w.fights || w.dig == null) for (int i = 0; i < ARMS; i++) if (w.drills[i] != null) {
				undrill(p, w, i);
				idle(p, i);
			}
			return;
		}
		for (int arm : workers(w)) {
			Drill d = w.drills[arm];
			if (d != null) {
				if (!goes(p, level, d.pos) || d.pos.equals(w.dig) || !near(w, d.pos)) undrill(p, w, arm);
				else if (time - d.from >= SWING_OUT) grind(p, w, arm, d);
			}
			if (w.drills[arm] != null || w.free[arm] > time || w.weapons[arm] != null) continue;
			BlockPos next = target(p, w, arm, level);
			if (next == null) {
				if (d != null) idle(p, arm);
				continue;
			}
			w.drills[arm] = new Drill(next, d == null ? time : time - 2);
			CompoundTag tag = arm(p, arm);
			tag.merge(at(Vec3.atCenterOf(next)));
			tag.putInt("face", w.face.get3DDataValue());
			near(p, "exo_drill", tag);
		}
	}

	private void undrill(ServerPlayer p, Wearer w, int arm) {
		Drill d = w.drills[arm];
		if (d == null) return;
		w.drills[arm] = null;
		p.level().destroyBlockProgress(crack(p, arm), d.pos, -1);
	}

	/** Every arm has a crack of its own. The game does not show players their own ones, so these belong to nobody. */
	private static int crack(ServerPlayer p, int arm) {
		return -5000 - p.getId() * ARMS - arm;
	}

	/** The 3x3 around what is being mined, two deep. In a tunnel it stands on the ground the player walks on. */
	private static List<BlockPos> field(ServerPlayer p, Wearer w) {
		List<BlockPos> list = new ArrayList<>();
		Direction in = w.face.getOpposite();
		boolean flat = in.getAxis().isHorizontal();
		Direction side = flat ? in.getClockWise() : Direction.EAST, up = flat ? Direction.UP : Direction.SOUTH;
		int low = -1, feet = p.blockPosition().getY() - w.dig.getY();
		if (flat && feet <= 0 && feet >= -2) low = feet;
		for (int deep = 0; deep < 2; deep++) for (int s = -1; s <= 1; s++) for (int u = low; u < low + 3; u++) list.add(w.dig.relative(in, deep).relative(side, s).relative(up, u));
		return list;
	}

	/** What an arm has begun it also finishes, even if the player is already a little further. */
	private static boolean near(Wearer w, BlockPos pos) {
		return pos.distSqr(w.dig) <= 9;
	}

	private boolean goes(ServerPlayer p, ServerLevel level, BlockPos pos) {
		BlockState state = level.getBlockState(pos);
		if (state.isAir() || state.hasBlockEntity() || !state.getFluidState().isEmpty() || state.getDestroySpeed(level, pos) < 0 || match.temp.contains(level, pos)) return false;
		ItemStack tool = p.getMainHandItem();
		if (state.requiresCorrectToolForDrops() && !tool.isCorrectToolForDrops(state)) return false;
		if (!state.is(BlockTags.MINEABLE_WITH_PICKAXE) && !state.is(BlockTags.MINEABLE_WITH_SHOVEL)) return false;
		// Behind it is something nobody wants in their tunnel.
		for (Direction d : Direction.values()) if (level.getFluidState(pos.relative(d)).is(FluidTags.LAVA)) return false;
		return true;
	}

	private BlockPos target(ServerPlayer p, Wearer w, int arm, ServerLevel level) {
		BlockPos best = null;
		double least = 99;
		for (BlockPos pos : field(p, w)) {
			if (pos.equals(w.dig) || !goes(p, level, pos)) continue;
			// Only what a drill can get to.
			BlockPos before = pos.relative(w.face);
			if (level.getBlockState(before).isCollisionShapeFullBlock(level, before)) continue;
			boolean taken = false;
			for (Drill d : w.drills) taken |= d != null && d.pos.equals(pos);
			// Right arms dig on the right, upper ones above.
			Vec3 at = Vec3.atCenterOf(pos);
			double far = pos.distSqr(w.dig) + random.nextDouble() * 0.5 - side(p, at) * (arm % 2 == 0 ? 0.9 : -0.9) - (at.y - p.getEyeY()) * (0.6 - arm / 2 * 0.4);
			if (taken || far >= least) continue;
			least = far;
			best = pos;
		}
		return best;
	}

	/** Every drill works as fast as the pickaxe in the hand, with all its enchantments. */
	private void grind(ServerPlayer p, Wearer w, int arm, Drill d) {
		ServerLevel level = p.level();
		BlockState state = level.getBlockState(d.pos);
		d.done += state.getDestroyProgress(p, level, d.pos);
		if (d.done < 1) {
			int stage = (int) (d.done * 9.9);
			if (stage != d.shown) level.destroyBlockProgress(crack(p, arm), d.pos, stage);
			d.shown = stage;
			return;
		}
		undrill(p, w, arm);
		int id = Block.getId(state);
		// Drops, wear of the tool and everything else are those of a block the player has mined.
		if (p.gameMode.destroyBlock(d.pos)) p.connection.send(new ClientboundLevelEventPacket(2001, d.pos, id, false));
	}

	// ------------------------------------------------------------------ fighting

	/** What a blow with this is worth before enchantments, 0 for everything that is no weapon. */
	private static double damage(ItemStack stack) {
		ItemAttributeModifiers mods = stack.get(DataComponents.ATTRIBUTE_MODIFIERS);
		return stack.isEmpty() || mods == null ? 0 : mods.compute(Attributes.ATTACK_DAMAGE, 1, EquipmentSlot.MAINHAND) - 1;
	}

	private static double speed(ItemStack stack) {
		ItemAttributeModifiers mods = stack.get(DataComponents.ATTRIBUTE_MODIFIERS);
		return mods == null ? 4 : Math.max(0.4, mods.compute(Attributes.ATTACK_SPEED, 4, EquipmentSlot.MAINHAND));
	}

	private void attack(ServerPlayer p, Wearer w) {
		LivingEntity aimed = aimed(p);
		if (w.fights && (aimed == null || aimed == w.prey)) {
			sheathe(p, w);
			return;
		}
		if (aimed == null) {
			List<LivingEntity> close = foes(p, null);
			if (close.isEmpty()) {
				say(p, "nobody");
				return;
			}
			aimed = close.getFirst();
		}
		w.prey = aimed;
		w.calm = time + 100;
		if (w.fights) return;
		w.fights = true;
		w.plan = null;
		for (int i = 0; i < ARMS; i++) undrill(p, w, i);
		arm(p, w);
		tell(p, true);
		sound(p, net.minecraft.sounds.SoundEvent.createVariableRangeEvent(dev.lockout.Lockout.id("exo.blades")), 1, 1);
	}

	private void sheathe(ServerPlayer p, Wearer w) {
		w.fights = false;
		w.prey = null;
		for (int i = 0; i < ARMS; i++) if (w.weapons[i] != null) {
			w.weapons[i] = null;
			idle(p, i);
		}
		tell(p, true);
		sound(p, net.minecraft.sounds.SoundEvent.createVariableRangeEvent(dev.lockout.Lockout.id("exo.servo")), 0.8F, 0.8F);
	}

	private void show(ServerPlayer p, int arm, Weapon weapon) {
		CompoundTag tag = arm(p, arm);
		item(tag, p, weapon.stack);
		near(p, "exo_weapon", tag);
	}

	/** How far to the right of the player something is, seen from where they look. */
	private static double side(ServerPlayer p, Vec3 at) {
		return at.subtract(p.position()).dot(Vec3.directionFromRotation(0, p.getYRot() + 90));
	}

	/** Every weapon and every tool out of the pockets into an arm, the best ones first. */
	private void arm(ServerPlayer p, Wearer w) {
		Inventory inv = p.getInventory();
		List<ItemStack> found = new ArrayList<>();
		for (int i = 0; i < inv.getContainerSize(); i++) {
			ItemStack stack = inv.getItem(i);
			// The one in the hand is already in a hand.
			if (i != inv.getSelectedSlot() && damage(stack) > 0 && life(stack) > 1) found.add(stack);
		}
		if (found.isEmpty() && damage(p.getMainHandItem()) > 0 && life(p.getMainHandItem()) > 1) found.add(p.getMainHandItem());
		found.sort(Comparator.comparingDouble((ItemStack s) -> -damage(s) * speed(s)));
		int most = w.walks ? BUSY_LEGS.length : ARMS;
		if (found.size() > most) found = new ArrayList<>(found.subList(0, most));
		// What is still in the right arm stays there.
		for (int i = 0; i < ARMS; i++) {
			Weapon old = w.weapons[i];
			if (old == null) continue;
			if (i >= most) {
				w.weapons[i] = null;
				idle(p, i);
				continue;
			}
			boolean kept = false;
			for (int k = 0; k < found.size() && !kept; k++) if (found.get(k) == old.stack) {
				found.remove(k);
				kept = true;
			}
			if (!kept && !old.stack.isEmpty()) {
				old.stack = ItemStack.EMPTY;
				show(p, i, old);
			}
		}
		for (int i = 0; i < most; i++) {
			Weapon own = w.weapons[i];
			if (own != null && !own.stack.isEmpty() || found.isEmpty() && (own != null || i >= 4)) continue;
			Weapon next = own == null ? new Weapon() : own;
			if (!found.isEmpty()) next.stack = found.removeFirst();
			if (own == null) next.ready = time + 7 + i * 2;
			w.weapons[i] = next;
			show(p, i, next);
		}
	}

	/** The creature in front of the eyes. Peaceful ones only if they are really meant. */
	private static LivingEntity aimed(ServerPlayer p) {
		Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
		LivingEntity best = null;
		double most = 0.965;
		for (LivingEntity e : p.level().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(18), e -> prey(p, e))) {
			Vec3 to = e.getBoundingBox().getCenter().subtract(eye);
			double far = to.length(), dot = to.normalize().dot(look), size = Math.max(e.getBbWidth(), e.getBbHeight()) / 2 / Math.max(1, far);
			if (dot + size * size * 0.6 < most || !p.hasLineOfSight(e)) continue;
			most = dot + size * size * 0.6;
			best = e;
		}
		return best;
	}

	private static boolean prey(ServerPlayer p, LivingEntity e) {
		return e.isAlive() && !(e instanceof Player) && !(e instanceof ArmorStand) && !(e instanceof net.minecraft.world.entity.decoration.Mannequin) && !Friends.is(e)
				&& !(e instanceof net.minecraft.world.entity.TamableAnimal pet && pet.isTame()) && !p.isPassengerOfSameVehicle(e);
	}

	private static double gap(ServerPlayer p, LivingEntity e) {
		return Math.sqrt(e.getBoundingBox().distanceToSqr(p.position().add(0, 1.2, 0)));
	}

	/** Everything that is close and means trouble, the chosen one first. */
	private static List<LivingEntity> foes(ServerPlayer p, LivingEntity chosen) {
		List<LivingEntity> list = new ArrayList<>(p.level().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(FIGHT), e -> prey(p, e) && gap(p, e) <= FIGHT
				&& (e == chosen || e instanceof Mob m && (m.getTarget() == p || m instanceof Enemy && !(m instanceof NeutralMob))) && p.hasLineOfSight(e)));
		list.sort(Comparator.comparingDouble(e -> e == chosen ? -1 : gap(p, e)));
		return list;
	}

	private void fight(ServerPlayer p, Wearer w) {
		if (!w.fights) return;
		if (every(5)) arm(p, w);
		List<LivingEntity> foes = foes(p, w.prey);
		if (!foes.isEmpty() || w.prey != null && w.prey.isAlive() && w.prey.distanceTo(p) < 20) w.calm = Math.max(w.calm, time + 60);
		for (int i = 0; i < ARMS; i++) {
			Weapon arm = w.weapons[i];
			if (arm == null) continue;
			if (arm.due >= 0 && arm.due <= time) {
				arm.due = -1;
				land(p, w, i, arm);
			}
			if (w.weapons[i] != arm || arm.due >= 0 || arm.ready > time || w.blow > time || foes.isEmpty()) continue;
			// Half of the arms go for the chosen one, the others share the rest.
			LivingEntity target = foes.getFirst();
			if (foes.size() > 1 && i / 2 % 2 == 1) {
				double sign = i % 2 == 0 ? -1 : 1;
				target = foes.subList(1, foes.size()).stream().min(Comparator.comparingDouble(e -> side(p, e.position()) * sign + gap(p, e) * 0.5)).get();
			}
			w.blow = time + 2;
			arm.target = target;
			arm.due = time + BLOW;
			arm.ready = time + Math.max(STRIKE, (int) Math.round(arm.stack.isEmpty() ? STRIKE : 20 / speed(arm.stack)));
			CompoundTag tag = arm(p, i);
			tag.putInt("other", target.getId());
			tag.putInt("kind", kind(arm));
			near(p, "exo_strike", tag);
		}
		if (time > w.calm) sheathe(p, w);
	}

	private static int kind(Weapon arm) {
		int n = arm.blows++;
		ItemStack s = arm.stack;
		if (s.isEmpty() || s.is(ItemTags.SPEARS) || s.is(net.minecraft.world.item.Items.TRIDENT)) return n % 3 == 2 && !s.isEmpty() ? SLASH : THRUST;
		if (s.is(ItemTags.AXES) || s.is(ItemTags.PICKAXES) || s.is(net.minecraft.world.item.Items.MACE)) return n % 3 == 2 ? CROSS : CHOP;
		if (s.is(ItemTags.SHOVELS)) return n % 2 == 0 ? UPPERCUT : CHOP;
		return new int[]{SLASH, CROSS, THRUST, UPPERCUT}[n % 4];
	}

	/** The blow arrives, with everything the weapon can do. */
	private void land(ServerPlayer p, Wearer w, int i, Weapon arm) {
		LivingEntity e = arm.target;
		arm.target = null;
		if (e == null || !e.isAlive() || e.level() != p.level() || gap(p, e) > FIGHT + 2) return;
		ServerLevel level = p.level();
		ItemStack stack = arm.stack;
		DamageSource source = level.damageSources().playerAttack(p);
		float amount = stack.isEmpty() ? 2 : 1 + (float) damage(stack);
		if (!stack.isEmpty()) {
			amount += stack.getItem().getAttackDamageBonus(e, amount, source);
			amount = EnchantmentHelper.modifyDamage(level, stack, e, source, amount);
		}
		// Every arm is an attacker of its own. The pause after a hit is only meant for one and the same.
		e.setInvulnerableTime(0);
		Vec3 before = e.getDeltaMovement();
		if (!e.hurtServer(level, source, amount)) return;
		if (!(e instanceof net.minecraft.world.entity.boss.enderdragon.EnderDragon)) {
			// Eight blows from the front would only push everything out of reach.
			Vec3 out = e.position().subtract(p.position()).multiply(1, 0, 1).normalize();
			e.setDeltaMovement(before.scale(0.6).add(out.scale(0.09)).add(0, e.onGround() ? 0.13 : 0.03, 0));
			e.needsSync = true;
		}
		Vec3 at = e.getBoundingBox().getCenter();
		particles(level, ParticleTypes.CRIT, at, 7, 0.3, 0.45);
		particles(level, ParticleTypes.SWEEP_ATTACK, at, 1, 0.3, 0);
		if (amount >= 8) particles(level, ParticleTypes.ELECTRIC_SPARK, at, 8, 0.25, 0.5);
		sound(level, at, amount >= 8 ? SoundEvents.PLAYER_ATTACK_CRIT : SoundEvents.PLAYER_ATTACK_STRONG, 0.7F, 0.8F + random.nextFloat() * 0.4F);
		if (stack.isEmpty()) return;
		boolean wears = stack.hurtEnemy(e, p);
		EnchantmentHelper.doPostAttackEffectsWithItemSource(level, e, source, stack);
		if (wears) stack.postHurtEnemy(e, p);
		if (stack.isEmpty()) {
			sound(p, SoundEvents.ITEM_BREAK, 1, 1);
			arm(p, w);
		}
	}
}
