package dev.lockout.events;

import dev.lockout.Lockout;
import dev.lockout.world.RoomBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.InteractionHand;
import dev.lockout.game.Marks;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Whoever is not careful falls through the floor and ends up here: endless yellow rooms, wet carpet, humming tubes. One
 * way out, a few chests in the corners, and somebody with white eyes.
 */
public final class Backrooms extends Run {
	/** Same on the client: ticks from the first step through the floor until the room, and from there until one can walk. */
	public static final int FALL = 48;
	public static final int LAND = 58;
	/** Backwards through the ceiling, then up out of the ground at home. */
	public static final int RISE = 34;
	public static final int HOME = 40;
	private static final int CELL = 6;
	private static final int CELLS = 15;
	private static final int SIZE = CELL * CELLS + 1;
	private static final int X = -45;
	private static final int Y = 100;
	private static final int Z = 3000;
	private static final int DARK = 3600;
	private static final int[] DX = {0, 1, 0, -1};
	private static final int[] DZ = {-1, 0, 1, 0};

	/** true is something nobody walks through. */
	private final boolean[][] solid = new boolean[SIZE][SIZE];
	private final boolean[][] lamps = new boolean[SIZE][SIZE];
	private final Map<BlockPos, Boolean> chests = new HashMap<>();
	private final List<BlockPos> cells = new ArrayList<>();
	private int[] toExit;
	private BlockPos exit;
	private Direction exitSide;
	private boolean drawn;
	private int built;
	private final Map<UUID, BlockPos> starts = new HashMap<>();
	private final Set<UUID> inside = new HashSet<>();
	private final Map<UUID, Integer> leaving = new HashMap<>();
	private final Map<UUID, Integer> compass = new HashMap<>();
	private final Map<Integer, Integer> flicker = new HashMap<>();
	private Mannequin he;
	private Bot bot;
	private int away = 300;
	private int stare;
	/** Ticks since he began to run, -1 as long as he only stands there. */
	private int hunt = -1;
	private int unseen;
	private ServerPlayer held;
	private int grabbed;
	private int shrooms;
	/** Shrooms somebody has with them. They are eaten with the sneak key. */
	private final Map<UUID, Integer> pockets = new HashMap<>();
	private final Map<UUID, Meal> meals = new HashMap<>();

	/** For the moment of eating the shrooms lie in the hand, what was there before comes back right after. */
	private record Meal(int slot, ItemStack before, int since) {
	}

	private ServerLevel room() {
		return mode.rooms().level();
	}

	// ------------------------------------------------------------------ the place

	/** Walls on a grid of small rooms. First everything can be reached, then many more walls fall. */
	private void draw() {
		drawn = true;
		boolean[][] right = new boolean[CELLS][CELLS], down = new boolean[CELLS][CELLS], seen = new boolean[CELLS][CELLS];
		ArrayDeque<int[]> trail = new ArrayDeque<>();
		int[] at = {random.nextInt(CELLS), random.nextInt(CELLS)};
		seen[at[0]][at[1]] = true;
		trail.push(at);
		while (!trail.isEmpty()) {
			at = trail.peek();
			List<Integer> free = new ArrayList<>();
			for (int d = 0; d < 4; d++) {
				int x = at[0] + DX[d], z = at[1] + DZ[d];
				if (x >= 0 && z >= 0 && x < CELLS && z < CELLS && !seen[x][z]) free.add(d);
			}
			if (free.isEmpty()) {
				trail.pop();
				continue;
			}
			int d = choose(free), x = at[0] + DX[d], z = at[1] + DZ[d];
			seen[x][z] = true;
			if (d == 1) right[at[0]][at[1]] = true;
			if (d == 3) right[x][z] = true;
			if (d == 2) down[at[0]][at[1]] = true;
			if (d == 0) down[x][z] = true;
			trail.push(new int[]{x, z});
		}
		for (int x = 0; x < SIZE; x++) for (int z = 0; z < SIZE; z++) solid[x][z] = x == 0 || z == 0 || x == SIZE - 1 || z == SIZE - 1;
		for (int cx = 0; cx < CELLS; cx++) for (int cz = 0; cz < CELLS; cz++) {
			if (cx < CELLS - 1) wall(cx * CELL + CELL, cz * CELL, false, right[cx][cz]);
			if (cz < CELLS - 1) wall(cx * CELL, cz * CELL + CELL, true, down[cx][cz]);
			cells.add(new BlockPos(cx, 0, cz));
			// A column that holds nothing in particular.
			if (random.nextInt(9) == 0) solid[cx * CELL + 2 + random.nextInt(3)][cz * CELL + 2 + random.nextInt(3)] = true;
			lamps[cx * CELL + 3][cz * CELL + 2] = lamps[cx * CELL + 3][cz * CELL + 3] = true;
		}
		// The way out is in the outer wall.
		exitSide = Direction.from2DDataValue(random.nextInt(4));
		int along = (1 + random.nextInt(CELLS - 2)) * CELL + 3;
		int ex = exitSide == Direction.EAST ? SIZE - 1 : exitSide == Direction.WEST ? 0 : along, ez = exitSide == Direction.SOUTH ? SIZE - 1 : exitSide == Direction.NORTH ? 0 : along;
		exit = new BlockPos(X + ex, Y + 1, Z + ez);
		int ix = ex - exitSide.getStepX(), iz = ez - exitSide.getStepZ();
		solid[ix][iz] = false;
		toExit = flood(ix, iz);
		// Chests stand in corners, the further from the way the better.
		List<int[]> corners = new ArrayList<>();
		for (int x = 1; x < SIZE - 1; x++) for (int z = 1; z < SIZE - 1; z++) {
			if (solid[x][z] || toExit[x * SIZE + z] < 6) continue;
			boolean n = solid[x][z - 1], s = solid[x][z + 1], w = solid[x - 1][z], e = solid[x + 1][z];
			if ((n || s) && (w || e) && !(n && s) && !(w && e)) corners.add(new int[]{x, z});
		}
		for (int i = 0; i < 6 && !corners.isEmpty(); i++) {
			int[] c = corners.remove(random.nextInt(corners.size()));
			corners.removeIf(o -> Math.abs(o[0] - c[0]) + Math.abs(o[1] - c[1]) < 16);
			solid[c[0]][c[1]] = true;
			chests.put(new BlockPos(X + c[0], Y + 1, Z + c[1]), true);
		}
		toExit = flood(ix, iz);
	}

	private void wall(int x, int z, boolean alongX, boolean way) {
		int kind = random.nextInt(10);
		// 0 nothing at all, 1 a gap, 2 closed
		int how = way ? kind < 5 ? 0 : 1 : kind < 3 ? 0 : kind < 5 ? 1 : 2;
		int gap = 1 + random.nextInt(CELL - 2), wide = random.nextInt(3) == 0 ? 1 : 2;
		for (int i = 0; i <= CELL; i++) {
			boolean corner = i == 0 || i == CELL;
			boolean here = how == 2 || how == 1 && !(i >= gap && i < gap + wide && !corner) || how == 0 && corner && random.nextInt(4) > 0;
			if (here) solid[alongX ? x + i : x][alongX ? z : z + i] = true;
		}
	}

	/** Steps from every spot to one of them, -1 if there is no way. */
	private int[] flood(int x, int z) {
		int[] far = new int[SIZE * SIZE];
		Arrays.fill(far, -1);
		ArrayDeque<Integer> open = new ArrayDeque<>();
		far[x * SIZE + z] = 0;
		open.add(x * SIZE + z);
		while (!open.isEmpty()) {
			int n = open.poll(), nx = n / SIZE, nz = n % SIZE;
			for (int d = 0; d < 4; d++) {
				int ax = nx + DX[d], az = nz + DZ[d];
				if (ax < 0 || az < 0 || ax >= SIZE || az >= SIZE || solid[ax][az] || far[ax * SIZE + az] >= 0) continue;
				far[ax * SIZE + az] = far[n] + 1;
				open.add(ax * SIZE + az);
			}
		}
		return far;
	}

	/** A few steps along the shortest way. */
	private BlockPos along(int[] far, Vec3 from, int steps) {
		int x = Math.clamp((int) Math.floor(from.x) - X, 1, SIZE - 2), z = Math.clamp((int) Math.floor(from.z) - Z, 1, SIZE - 2);
		if (far[x * SIZE + z] < 0) for (int d = 0; d < 4; d++) if (far[(x + DX[d]) * SIZE + z + DZ[d]] >= 0) {
			x += DX[d];
			z += DZ[d];
			break;
		}
		for (int i = 0; i < steps; i++) {
			int here = far[x * SIZE + z];
			if (here <= 0) break;
			for (int d = 0; d < 4; d++) {
				int n = far[(x + DX[d]) * SIZE + z + DZ[d]];
				if (n >= 0 && n == here - 1) {
					x += DX[d];
					z += DZ[d];
					break;
				}
			}
		}
		return new BlockPos(X + x, Y + 1, Z + z);
	}

	private int steps(int[] far, Vec3 from) {
		int x = Math.clamp((int) Math.floor(from.x) - X, 0, SIZE - 1), z = Math.clamp((int) Math.floor(from.z) - Z, 0, SIZE - 1);
		return far[x * SIZE + z];
	}

	private void build(int row) {
		ServerLevel level = room();
		BlockState air = Blocks.AIR.defaultBlockState(), wall = RoomBlocks.WALL.defaultBlockState(), base = RoomBlocks.WALL_BASE.defaultBlockState();
		for (int z = 0; z < SIZE; z++) {
			int x = X + row, bz = Z + z;
			BlockPos spot = new BlockPos(x, Y + 1, bz);
			boolean chest = chests.containsKey(spot), full = solid[row][z] && !chest;
			Rooms.set(level, x, Y, bz, RoomBlocks.CARPET.defaultBlockState());
			for (int y = 1; y <= 3; y++) Rooms.set(level, x, Y + y, bz, full ? y == 1 ? base : wall : air);
			Rooms.set(level, x, Y + 4, bz, lamps[row][z] && !full ? RoomBlocks.LAMP.defaultBlockState().setValue(RoomBlocks.LIT, !broken(row, z)) : RoomBlocks.CEILING.defaultBlockState());
			Rooms.set(level, x, Y + 5, bz, RoomBlocks.CEILING.defaultBlockState());
			if (chest) Rooms.set(level, x, Y + 1, bz, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, front(row, z)));
		}
	}

	private Direction front(int x, int z) {
		for (int d = 0; d < 4; d++) if (!solid[x + DX[d]][z + DZ[d]]) return Direction.getApproximateNearest(DX[d], 0, DZ[d]);
		return Direction.NORTH;
	}

	/** Whole corners of the place are without light. */
	private boolean broken(int x, int z) {
		int cx = x / CELL, cz = z / CELL;
		double noise = Math.sin(cx * 1.3 + exit.getX() * 0.7) + Math.cos(cz * 1.7 + exit.getZ() * 0.3);
		return noise > 1.05 || Math.floorMod(cx * 31 + cz * 17 + exit.getZ(), 11) == 0;
	}

	private void door() {
		ServerLevel level = room();
		boolean alongX = exitSide.getAxis() == Direction.Axis.Z;
		for (int i = -1; i <= 1; i++) for (int y = 1; y <= 3; y++) {
			BlockPos p = exit.offset(alongX ? i : 0, y - 1, alongX ? 0 : i);
			boolean open = i == 0 && y < 3;
			Rooms.set(level, p.getX(), p.getY(), p.getZ(), open ? Blocks.AIR.defaultBlockState() : state("smooth_quartz"));
			BlockPos behind = p.relative(exitSide);
			Rooms.set(level, behind.getX(), behind.getY(), behind.getZ(), Blocks.SEA_LANTERN.defaultBlockState());
		}
		Rooms.set(level, exit.getX(), Y, exit.getZ(), Blocks.SEA_LANTERN.defaultBlockState());
	}

	@Override
	protected void warn(int left) {
		if (!drawn) draw();
		// Piece by piece, so that nobody notices.
		int want = left <= 1 ? SIZE : SIZE * (def.warning() * 20 - left) / Math.max(1, def.warning() * 20 - 4);
		while (built < Math.min(SIZE, want)) build(built++);
	}

	// ------------------------------------------------------------------ the visit

	@Override
	protected void start() {
		// There is no way out but the door, so nobody has to hurry because of a clock.
		length = 20 * 60 * 30;
		data.putBoolean("open", true);
		if (!drawn) draw();
		while (built < SIZE) build(built++);
		door();
		for (ServerPlayer p : players()) {
			inside.add(p.getUUID());
			starts.put(p.getUUID(), entry());
			CompoundTag tag = new CompoundTag();
			show(p, "noclip", tag);
			p.closeContainer();
			p.stopRiding();
			sound(p, SoundEvents.ENDERMAN_TELEPORT, 0.6F, 0.4F);
			sound(p, named("block.sculk_shrieker.shriek"), 0.35F, 0.5F);
		}
		mode.drugs().guide = p -> inside.contains(p.getUUID()) && Rooms.inside(p) ? along(toExit, p.position(), 9) : null;
	}

	/** Far from the exit and not next to anybody else. */
	private BlockPos entry() {
		BlockPos best = null;
		double most = -1;
		for (int i = 0; i < 40; i++) {
			BlockPos cell = choose(cells);
			int x = cell.getX() * CELL + 3, z = cell.getZ() * CELL + 3;
			if (solid[x][z] || toExit[x * SIZE + z] < 0) continue;
			BlockPos at = new BlockPos(X + x, Y + 1, Z + z);
			double score = Math.min(70, toExit[x * SIZE + z]);
			for (BlockPos other : starts.values()) score = Math.min(score, Math.sqrt(other.distSqr(at)) * 2.2);
			if (score <= most) continue;
			most = score;
			best = at;
		}
		return best == null ? new BlockPos(X + CELL / 2, Y + 1, Z + CELL / 2) : best;
	}

	@Override
	protected void tick(ServerPlayer p) {
		UUID id = p.getUUID();
		if (!inside.contains(id)) return;
		if (leaving.containsKey(id)) {
			int t = time - leaving.get(id);
			if (t == RISE) {
				mode.rooms().back(p);
				softLanding(p, 160);
			}
			if (t >= RISE + HOME) {
				inside.remove(id);
				leaving.remove(id);
				sound(p, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 0.8F, 1);
				win(p, 3);
				match.markDirty();
			}
			return;
		}
		if (time == FALL) {
			mode.rooms().enter(p, center(starts.get(id)), random.nextInt(4) * 90, 0);
			sound(p, named("entity.player.big_fall"), 1, 0.7F);
			sound(p, SoundEvents.AMBIENT_CAVE.value(), 0.8F, 0.6F);
			return;
		}
		if (time < FALL) return;
		if (!Rooms.inside(p)) {
			// Died or was taken away by something else.
			uneat(p);
			inside.remove(id);
			match.markDirty();
			return;
		}
		p.fallDistance = 0;
		meal(p);
		if (p.position().distanceTo(center(exit)) < 1.3) {
			leaving.put(id, time);
			uneat(p);
			show(p, "escape", new CompoundTag());
			sound(p, SoundEvents.PORTAL_TRIGGER, 0.35F, 1.7F);
			match.markDirty();
		}
	}

	@Override
	protected void tick() {
		if (time > FALL + 20 && inside.isEmpty()) {
			endNow();
			return;
		}
		if (time < FALL + LAND) return;
		lights();
		if (time == DARK) {
			each(p -> {
				if (inside.contains(p.getUUID())) {
					sound(p, named("block.beacon.deactivate"), 1.2F, 0.6F);
					say(p, "dark");
				}
			});
			match.markDirty();
		}
		haunt();
	}

	/** Tubes near him go out, others flicker because they always do. */
	private void lights() {
		ServerLevel level = room();
		flicker.entrySet().removeIf(f -> {
			if (f.getValue() > time) return false;
			lamp(level, f.getKey(), !broken(f.getKey() / SIZE, f.getKey() % SIZE));
			return true;
		});
		if (time > DARK) {
			// One after the other, for good.
			if (every(2)) {
				int cx = random.nextInt(CELLS) * CELL + 3, cz = random.nextInt(CELLS) * CELL + 2;
				lamp(level, cx * SIZE + cz, false);
				lamp(level, cx * SIZE + cz + 1, false);
			}
			return;
		}
		if (every(9)) flick(random.nextInt(CELLS), random.nextInt(CELLS), 3 + random.nextInt(8));
		if (he != null && every(6)) flick(((int) he.getX() - X) / CELL + random.nextInt(3) - 1, ((int) he.getZ() - Z) / CELL + random.nextInt(3) - 1, 2 + random.nextInt(6));
	}

	private void flick(int cx, int cz, int ticks) {
		if (cx < 0 || cz < 0 || cx >= CELLS || cz >= CELLS) return;
		int x = cx * CELL + 3, z = cz * CELL + 2;
		if (broken(x, z) || flicker.containsKey(x * SIZE + z)) return;
		for (int i = 0; i < 2; i++) {
			flicker.put(x * SIZE + z + i, time + ticks);
			lamp(room(), x * SIZE + z + i, false);
		}
	}

	private static void lamp(ServerLevel level, int index, boolean lit) {
		BlockPos p = new BlockPos(X + index / SIZE, Y + 4, Z + index % SIZE);
		BlockState s = level.getBlockState(p);
		if (s.is(RoomBlocks.LAMP) && s.getValue(RoomBlocks.LIT) != lit) level.setBlock(p, s.setValue(RoomBlocks.LIT, lit), 2 | 16);
	}

	// ------------------------------------------------------------------ him

	private List<ServerPlayer> prey() {
		return players().stream().filter(p -> inside.contains(p.getUUID()) && !leaving.containsKey(p.getUUID()) && Rooms.inside(p)).toList();
	}

	private void haunt() {
		if (held != null) {
			hold();
			return;
		}
		List<ServerPlayer> prey = prey();
		if (prey.isEmpty()) return;
		if (he == null || he.isRemoved()) {
			if (--away > 0) return;
			appear(prey);
			return;
		}
		ServerPlayer target = null;
		for (ServerPlayer p : prey) if (target == null || p.distanceTo(he) < target.distanceTo(he)) target = p;
		double far = target.distanceTo(he);
		boolean sees = bot.sees(target), late = time > DARK;
		// First he only stands there at the end of the corridor, and everybody can see him.
		if (hunt < 0) {
			bot.stay();
			bot.look(target.getEyePosition());
			bot.tick();
			if (stare++ == 0) sound(target, SoundEvents.AMBIENT_CAVE.value(), 1, 0.5F);
			if (stare < 40 && far > 6 || !sees && stare < 90) return;
			hunt = 0;
			for (ServerPlayer p : prey) if (p.distanceTo(he) < 34) {
				sound(p, SoundEvents.ENDERMAN_SCREAM, 1, 0.55F);
				sound(p, SoundEvents.WARDEN_ROAR, 0.8F, 1.4F);
			}
			match.markDirty();
		}
		hunt++;
		unseen = sees ? 0 : unseen + 1;
		// Whoever shakes him off has some peace, but not for long.
		if (far > 44 || unseen > (late ? 400 : 200) || hunt > (late ? 1200 : 640)) {
			vanish(late ? 60 : 200);
			return;
		}
		// Just as fast as somebody who sprints, and faster around the corners. He runs out of breath in the end.
		bot.speed = (late ? 0.138 : hunt < 200 ? 0.13 : 0.122) + (far > 16 ? 0.02 : 0);
		if (far < 4 && sees) bot.go(target.position(), 0.4);
		else if (every(3) || bot.idle()) {
			int[] map = flood(Math.clamp((int) Math.floor(target.getX()) - X, 1, SIZE - 2), Math.clamp((int) Math.floor(target.getZ()) - Z, 1, SIZE - 2));
			// Straight across the room to the furthest point of the way he can already see.
			BlockPos to = along(map, he.position(), 2);
			for (int i = 9; i > 2; i--) {
				BlockPos later = along(map, he.position(), i);
				if (walkable(he.position(), center(later))) {
					to = later;
					break;
				}
			}
			bot.go(center(to), 0.3);
		}
		bot.look(target.getEyePosition());
		bot.tick();
		if (every(5)) sound(he, named("block.wet_grass.step"), 1.6F, 0.55F);
		if (every(46)) sound(he, SoundEvents.WARDEN_ANGRY, 1.4F, 0.6F);
		if (far < 10 && every(far < 5 ? 9 : 15)) sound(target, SoundEvents.WARDEN_HEARTBEAT, 1, 1.1F);
		if (far < 1.8 && sees) grab(target);
	}

	/** No wall between two points, with room for the shoulders. */
	private boolean walkable(Vec3 from, Vec3 to) {
		Vec3 way = to.subtract(from).multiply(1, 0, 1);
		int n = (int) Math.ceil(way.length() * 3);
		Vec3 side = n == 0 ? Vec3.ZERO : new Vec3(-way.z, 0, way.x).normalize().scale(0.34);
		for (int i = 0; i <= n; i++) for (int k = -1; k <= 1; k += 2) {
			Vec3 at = from.add(way.scale(i / (double) Math.max(1, n))).add(side.scale(k));
			int x = (int) Math.floor(at.x) - X, z = (int) Math.floor(at.z) - Z;
			if (x < 0 || z < 0 || x >= SIZE || z >= SIZE || solid[x][z]) return false;
		}
		return true;
	}

	/** Same on the client: how long he has somebody by the collar. */
	public static final int GRAB = 26;

	private void grab(ServerPlayer p) {
		held = p;
		grabbed = time;
		uneat(p);
		CompoundTag tag = new CompoundTag();
		tag.putInt("he", he.getId());
		show(p, "scare", tag);
		sound(p, SoundEvents.GHAST_SCREAM, 1.6F, 0.5F);
		sound(p, SoundEvents.ENDERMAN_SCREAM, 1.4F, 0.5F);
		sound(p, SoundEvents.WARDEN_ROAR, 1, 1.5F);
	}

	/** His face right in front of the other one, then the lights go out. */
	private void hold() {
		ServerPlayer p = held;
		if (he == null || he.isRemoved() || !p.isAlive() || p.hasDisconnected() || !Rooms.inside(p)) {
			held = null;
			vanish(180);
			return;
		}
		Vec3 look = Vec3.directionFromRotation(0, p.getYRot());
		int t = time - grabbed;
		double near = Math.max(0.62, 1.5 - t * 0.16);
		Vec3 at = p.position().add(look.scale(near));
		he.setDeltaMovement(Vec3.ZERO);
		he.setPos(at.x, p.getY(), at.z);
		float yaw = p.getYRot() + 180;
		he.setYRot(yaw);
		he.setYHeadRot(yaw);
		he.setYBodyRot(yaw);
		p.setDeltaMovement(Vec3.ZERO);
		if (t < GRAB) return;
		held = null;
		catches(p);
	}

	private void appear(List<ServerPlayer> prey) {
		ServerPlayer p = choose(prey);
		BlockPos best = null;
		double most = -1e9;
		Vec3 look = p.getLookAngle().multiply(1, 0, 1).normalize();
		for (int i = 0; i < 220; i++) {
			int x = 1 + random.nextInt(SIZE - 2), z = 1 + random.nextInt(SIZE - 2);
			Vec3 at = new Vec3(X + x + 0.5, Y + 1, Z + z + 0.5);
			double far = at.distanceTo(p.position());
			if (solid[x][z] || far > 40 || prey.stream().anyMatch(o -> o.position().distanceTo(at) < 11)) continue;
			// At the end of the corridor somebody is looking down, that is where he belongs.
			boolean seen = walkable(at, p.position());
			double score = (seen ? 60 + 30 * at.subtract(p.position()).normalize().dot(look) : 0) - Math.abs(far - 16);
			if (score <= most) continue;
			most = score;
			best = new BlockPos(X + x, Y + 1, Z + z);
		}
		if (best == null) {
			away = 40;
			return;
		}
		CompoundTag skin = new CompoundTag();
		skin.putString("texture", Lockout.id("entity/herobrine").toString());
		ResolvableProfile face = ResolvableProfile.CODEC.parse(NbtOps.INSTANCE, skin).result().orElse(null);
		he = spawn(EntityTypes.MANNEQUIN, room(), center(best), m -> {
			if (face != null) m.setComponent(DataComponents.PROFILE, face);
			m.setHideDescription(true);
			m.setPermanentlyInvulnerable(true);
			m.setSilent(true);
		});
		if (he == null) return;
		bot = new Bot(this, he);
		bot.dig = false;
		stare = 0;
		hunt = -1;
		unseen = 0;
		Vec3 d = p.position().subtract(center(best));
		float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
		he.setYRot(yaw);
		he.setYHeadRot(yaw);
		he.setYBodyRot(yaw);
		match.markDirty();
	}

	private void vanish(int ticks) {
		if (he != null) {
			particles(room(), ParticleTypes.LARGE_SMOKE, he.position().add(0, 1, 0), 30, 0.3, 0.02);
			he.discard();
		}
		he = null;
		bot = null;
		away = ticks;
		match.markDirty();
	}

	private void catches(ServerPlayer p) {
		sound(p, SoundEvents.ELDER_GUARDIAN_CURSE, 0.9F, 0.6F);
		double hurt = (time > DARK ? 13 : 9) * Math.min(1.2, power);
		boolean dies = !match.settings.get("event_intensity").equals("calm") && p.getHealth() + p.getAbsorptionAmount() <= hurt;
		// What a dead player carries has to fall where friends can find it.
		if (dies) {
			mode.rooms().back(p);
			inside.remove(p.getUUID());
		}
		deadly(p, (time > DARK ? 13 : 9));
		if (!dies) p.addEffect(new MobEffectInstance(MobEffects.SPEED, 100, 1, false, false));
		vanish(time > DARK ? 60 : 180);
	}

	// ------------------------------------------------------------------ chests

	@Override
	protected boolean useBlock(ServerPlayer player, BlockPos pos) {
		Boolean full = chests.get(pos);
		if (full == null) return Rooms.inside(player);
		if (!full) return true;
		chests.put(pos.immutable(), false);
		ServerLevel level = room();
		level.blockEvent(pos, Blocks.CHEST, 1, 1);
		Vec3 at = Vec3.atCenterOf(pos).add(0, 0.5, 0);
		sound(level, at, SoundEvents.CHEST_OPEN, 1, 0.8F);
		int kind = shrooms == 0 && chests.values().stream().filter(b -> !b).count() >= 2 ? 0 : random.nextInt(10);
		if (kind < 5) {
			shrooms++;
			pop(player, new ItemStack(Stuff.SHROOMS), "shrooms");
			sound(player, SoundEvents.ITEM_PICKUP, 1, 0.8F);
			pockets.merge(player.getUUID(), 1 + random.nextInt(2), Integer::sum);
		} else if (kind < 7) {
			pop(player, new ItemStack(net.minecraft.world.item.Items.MILK_BUCKET), "water");
			sound(player, SoundEvents.GENERIC_DRINK.value(), 1, 1);
			player.heal(10);
			player.addEffect(new MobEffectInstance(MobEffects.SPEED, 300, 1, false, false, true));
		} else {
			pop(player, new ItemStack(net.minecraft.world.item.Items.COMPASS), "compass");
			compass.put(player.getUUID(), time + 300);
		}
		ItemStack extra = Gifts.roll(2 + random.nextInt(2), random);
		drop(level, at, extra);
		for (ItemEntity e : level.getEntitiesOfClass(ItemEntity.class, new net.minecraft.world.phys.AABB(pos).inflate(1.5))) {
			Vec3 to = player.position().subtract(at);
			e.setDeltaMovement(to.x * 0.12, 0.25, to.z * 0.12);
		}
		particles(level, ParticleTypes.WAX_ON, at, 12, 0.3, 0.5);
		match.markDirty();
		return true;
	}

	/** Lifts them to the mouth like any other time, only that the sneak key does it. */
	private void meal(ServerPlayer p) {
		UUID id = p.getUUID();
		Meal meal = meals.get(id);
		boolean key = sneaked(p);
		if (meal == null) {
			if (!key || held == p || pockets.getOrDefault(id, 0) <= 0) return;
			Inventory inv = p.getInventory();
			int slot = inv.getSelectedSlot();
			meals.put(id, new Meal(slot, inv.getItem(slot), time));
			ItemStack shrooms = new ItemStack(Stuff.SHROOMS);
			shrooms.set(Marks.BORROWED, true);
			inv.setItem(slot, shrooms);
			p.inventoryMenu.broadcastChanges();
			p.startUsingItem(InteractionHand.MAIN_HAND);
			show(p, "eat", new CompoundTag());
			return;
		}
		if (p.isUsingItem() && p.getInventory().getSelectedSlot() == meal.slot && time - meal.since < Stuff.SHROOMS.ticks + 10) return;
		// Eaten means that the hand is empty now.
		boolean eaten = !p.getInventory().getItem(meal.slot).is(Stuff.SHROOMS);
		uneat(p);
		if (eaten) pockets.merge(id, -1, Integer::sum);
		match.markDirty();
	}

	/** Back to what was in the hand. */
	private void uneat(ServerPlayer p) {
		Meal meal = meals.remove(p.getUUID());
		if (meal == null) return;
		p.stopUsingItem();
		p.getInventory().setItem(meal.slot, meal.before);
	}

	private void pop(ServerPlayer player, ItemStack stack, String key) {
		CompoundTag tag = new CompoundTag();
		tag.store("item", ItemStack.CODEC, match.server.registryAccess().createSerializationContext(NbtOps.INSTANCE), stack);
		tag.putString("key", key);
		show(player, "found", tag);
	}

	// ------------------------------------------------------------------ rules in there

	@Override
	protected boolean allowUse(ServerPlayer player, ItemStack stack) {
		return !inside.contains(player.getUUID());
	}

	/** Only he is dangerous here, and nobody gets hurt on the way in or out. */
	@Override
	protected float damageTaken(ServerPlayer player, DamageSource source, float amount) {
		return inside.contains(player.getUUID()) && !source.is(EventsMode.DISASTER) ? 0 : amount;
	}

	@Override
	protected void write(ServerPlayer viewer, CompoundTag tag) {
		boolean in = inside.contains(viewer.getUUID());
		tag.putBoolean("in", in);
		if (!in) return;
		tag.put("exit", at(center(exit)));
		tag.putInt("side", exitSide.get2DDataValue());
		if (he != null) tag.putInt("he", he.getId());
		tag.putBoolean("hunt", he != null && hunt >= 0);
		tag.putInt("shrooms", pockets.getOrDefault(viewer.getUUID(), 0));
		tag.putBoolean("dark", time > DARK);
		int until = compass.getOrDefault(viewer.getUUID(), 0);
		if (until > time) tag.putInt("compass", match.runningTicks() - time + until);
		ListTag list = new ListTag();
		chests.forEach((pos, full) -> {
			if (!full) list.add(at(center(pos)));
		});
		tag.put("empty", list);
		tag.putInt("others", inside.size() - 1);
	}

	/** Whoever has not found the way out is spat out, and not gently. */
	@Override
	protected void stop() {
		mode.drugs().guide = null;
		match.online().forEach(this::uneat);
		if (he != null) he.discard();
		for (ServerPlayer p : match.online()) {
			if (!Rooms.inside(p) || !inside.contains(p.getUUID())) continue;
			mode.rooms().back(p);
			show(p, "blink", new CompoundTag());
			softLanding(p, 100);
			if (p.isAlive() && time >= length) {
				failed(p);
				deadly(p, 12);
			}
		}
	}
}
