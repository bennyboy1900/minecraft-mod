package dev.lockout.events;

import dev.lockout.Lockout;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/** Walk around the chairs while the music plays. One chair too few, so somebody falls through the floor every time. */
public final class MusicalChairs extends Run {
	public static final Vec3 MIDDLE = new Vec3(0.5, 100, 2500.5);
	public static final double WALL = 14.5;
	/** Distance to the chairs that everybody has to keep while the music plays. */
	private static final double KEEP = 2.6;
	private static final int INTRO = 90;
	private static final int RUSH = 160;
	private static final int PAUSE = 70;
	/** Per person whose pockets are looked through. */
	private static final int PICK = 280;

	private enum Part { INTRO, MUSIC, RUSH, PAUSE, PICK, WON }

	private record Chair(BlockPos pos, Vec3 seat, float yaw) {
	}

	private final List<UUID> in = new ArrayList<>();
	private final List<Chair> chairs = new ArrayList<>();
	private final Map<UUID, Integer> sitting = new HashMap<>();
	private final Map<UUID, Vec3> last = new HashMap<>();
	private final Map<UUID, Integer> lazy = new HashMap<>();
	private Part part = Part.INTRO;
	private int until;
	private int round;
	private int started;
	private int song;
	private ServerPlayer winner;
	private final Deque<ServerPlayer> victims = new ArrayDeque<>();
	private ServerPlayer victim;
	private List<Integer> pockets = List.of();
	private final ListTag loot = new ListTag();

	private ServerLevel hall() {
		return mode.rooms().level();
	}

	/** Radius of the ring of chairs. */
	private static double ring(int count) {
		return count <= 1 ? 0 : Math.max(1.3, count * 0.36);
	}

	@Override
	protected void warn(int left) {
		if (left == 60) build(hall());
		if (left % 20 == 0) each(p -> sound(p, SoundEvents.NOTE_BLOCK_BIT.value(), 1, 1.6F - left / 200F));
	}

	@Override
	protected void start() {
		build(hall());
		List<ServerPlayer> all = players();
		started = all.size();
		song = random.nextInt(5);
		for (int i = 0; i < all.size(); i++) {
			ServerPlayer p = all.get(i);
			in.add(p.getUUID());
			double a = Math.PI * 2 * i / all.size();
			Vec3 at = MIDDLE.add(Math.sin(a) * 9, 0, Math.cos(a) * 9);
			show(p, "blink", new CompoundTag());
			mode.rooms().enter(p, at, (float) Math.toDegrees(Math.atan2(Math.sin(a), -Math.cos(a))), 5);
			sound(p, SoundEvents.PLAYER_TELEPORT, 0.7F, 1);
		}
		chairs(Math.max(1, all.size() - 1));
		next(Part.INTRO, INTRO);
	}

	private void next(Part to, int ticks) {
		part = to;
		until = time + ticks;
		match.markDirty();
	}

	private List<ServerPlayer> standing() {
		return players().stream().filter(p -> in.contains(p.getUUID()) && Rooms.inside(p)).toList();
	}

	@Override
	protected void tick() {
		in.removeIf(id -> players().stream().noneMatch(p -> p.getUUID().equals(id) && Rooms.inside(p)));
		List<ServerPlayer> all = standing();
		if (all.isEmpty()) {
			endNow();
			return;
		}
		if (all.size() == 1 && started > 1 && winner == null) {
			win(all.getFirst());
			return;
		}
		int left = until - time;
		switch (part) {
			case INTRO -> {
				keepAway(all);
				if (left <= 60 && left > 0 && left % 20 == 0) all.forEach(p -> sound(p, SoundEvents.NOTE_BLOCK_PLING.value(), 1, 1));
				if (left <= 0) {
					round++;
					song = (song + 1) % 5;
					last.clear();
					next(Part.MUSIC, 150 + random.nextInt(320));
				}
			}
			case MUSIC -> {
				keepAway(all);
				all.forEach(this::dance);
				if (left <= 0) {
					next(Part.RUSH, RUSH);
					all.forEach(p -> sound(p, SoundEvents.NOTE_BLOCK_DIDGERIDOO.value(), 1.2F, 0.5F));
				}
			}
			case RUSH -> {
				all.forEach(this::sit);
				if (left % 20 == 0 && left <= 60) all.forEach(p -> sound(p, SoundEvents.NOTE_BLOCK_HAT.value(), 1, 1.4F));
				if (sitting.size() >= Math.min(chairs.size(), all.size()) || left <= 0) judge(all);
			}
			case PAUSE -> {
				if (left > 0) return;
				sitting.clear();
				chairs(Math.max(1, standing().size() - 1));
				next(Part.INTRO, INTRO - 20);
			}
			case PICK -> {
				if (victim.hasDisconnected()) frisk();
				else if (left <= 0) take(-1);
				// What is in the pockets can change while somebody thinks.
				else if (every(10)) match.markDirty();
			}
			case WON -> {
				if (every(8)) for (int i = 0; i < 3; i++) particles(hall(), ParticleTypes.FIREWORK, MIDDLE.add(random.nextGaussian() * 5, 5 + random.nextDouble() * 3, random.nextGaussian() * 5), 14, 0.1, 0.12);
				if (left <= 0) endNow();
			}
		}
	}

	/** A soft wall around the chairs, as long as the music plays. */
	private void keepAway(List<ServerPlayer> all) {
		double limit = ring(chairs.size()) + KEEP;
		for (ServerPlayer p : all) {
			Vec3 out = p.position().subtract(MIDDLE).multiply(1, 0, 1);
			if (out.length() >= limit) continue;
			Vec3 way = out.length() < 0.1 ? new Vec3(1, 0, 0) : out.normalize();
			launch(p, way.scale(0.45 + (limit - out.length()) * 0.12).add(0, 0.12, 0));
			if (count(p, 1) % 10 == 1) say(p, "away");
			sound(p, named("block.slime_block.fall"), 0.7F, 1.3F);
		}
	}

	/** Always in a circle. Who stands around is taken along by the floor. */
	private void dance(ServerPlayer p) {
		Vec3 at = p.position(), before = last.put(p.getUUID(), at);
		if (before == null) return;
		Vec3 out = at.subtract(MIDDLE).multiply(1, 0, 1), tangent = new Vec3(out.z, 0, -out.x).normalize();
		double way = at.subtract(before).dot(tangent);
		int still = way > 0.05 ? 0 : lazy.getOrDefault(p.getUUID(), 0) + 1;
		lazy.put(p.getUUID(), still);
		if (still > 12) {
			Vec3 inwards = out.length() > 10 ? out.normalize().scale(-0.06) : Vec3.ZERO;
			push(p, tangent.scale(still > 40 ? 0.13 : 0.075).add(inwards));
			if (still % 40 == 13) say(p, "dance");
		}
		if (every(10)) particles(hall(), ParticleTypes.NOTE, at.add(0, 2.2, 0), 1, 0.3, 1);
	}

	private void sit(ServerPlayer p) {
		if (sitting.containsKey(p.getUUID())) {
			Chair c = chairs.get(sitting.get(p.getUUID()));
			if (p.position().distanceToSqr(c.seat) > 0.09) p.teleportTo(c.seat.x, c.seat.y, c.seat.z);
			return;
		}
		for (int i = 0; i < chairs.size(); i++) {
			if (sitting.containsValue(i)) continue;
			Chair c = chairs.get(i);
			if (p.position().subtract(c.seat).multiply(1, 0, 1).length() > 0.85 || p.getY() > c.seat.y + 1.2) continue;
			sitting.put(p.getUUID(), i);
			p.teleportTo(hall(), c.seat.x, c.seat.y, c.seat.z, java.util.Set.of(), c.yaw, 0, true);
			attribute(p, net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED, -1, net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
			attribute(p, net.minecraft.world.entity.ai.attributes.Attributes.JUMP_STRENGTH, -1, net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
			sound(hall(), c.seat, SoundEvents.PLAYER_LEVELUP, 0.6F, 1.6F);
			sound(hall(), c.seat, named("block.wood.place"), 1, 0.9F);
			particles(hall(), ParticleTypes.HAPPY_VILLAGER, c.seat.add(0, 1, 0), 14, 0.5, 0.1);
			match.markDirty();
			return;
		}
	}

	private void judge(List<ServerPlayer> all) {
		List<ServerPlayer> out = all.stream().filter(p -> !sitting.containsKey(p.getUUID())).toList();
		for (ServerPlayer p : all) free(p);
		// Everybody asleep: then it does not count.
		if (out.size() == all.size()) {
			all.forEach(p -> say(p, "again"));
			next(Part.PAUSE, PAUSE);
			return;
		}
		for (ServerPlayer p : out) {
			in.remove(p.getUUID());
			drop(p);
		}
		if (started == 1) win(all.getFirst());
		else next(Part.PAUSE, PAUSE);
	}

	/** Down through the floor and out of the sky of the world, one block above the old place. */
	private void drop(ServerPlayer p) {
		particles(hall(), ParticleTypes.POOF, p.position().add(0, 0.5, 0), 30, 0.4, 0.08);
		sound(hall(), p.position(), named("block.wooden_trapdoor.open"), 1, 0.7F);
		CompoundTag tag = new CompoundTag();
		tag.putString("name", p.getGameProfile().name());
		showAll("chair_out", tag);
		mode.rooms().back(p);
		show(p, "blink", new CompoundTag());
		sound(p, SoundEvents.VILLAGER_NO, 1, 0.8F);
		failed(p);
		softLanding(p, 100);
	}

	private void free(ServerPlayer p) {
		attribute(p, net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED, 0, net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE);
		attribute(p, net.minecraft.world.entity.ai.attributes.Attributes.JUMP_STRENGTH, 0, net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE);
	}

	/** The winner goes through the pockets of the others, one after the other. */
	private void win(ServerPlayer p) {
		winner = p;
		free(p);
		data.putString("winner", p.getGameProfile().name());
		for (ServerPlayer other : players()) if (other != p) victims.add(other);
		frisk();
	}

	/** Ten pockets of the next one, and a little time to choose. */
	private void frisk() {
		while (!victims.isEmpty()) {
			victim = victims.poll();
			if (victim.hasDisconnected()) continue;
			List<Integer> full = new ArrayList<>();
			for (int i = 0; i < Math.min(41, victim.getInventory().getContainerSize()); i++) if (SplitOrSteal.takeable(victim.getInventory().getItem(i))) full.add(i);
			if (full.isEmpty()) continue;
			Collections.shuffle(full, new Random(random.nextLong()));
			pockets = full.stream().limit(SplitOrSteal.SHOWN).toList();
			victim.sendOverlayMessage(Component.translatable("event.lockout.musical_chairs.frisk", winner.getDisplayName()).withColor(0xFFC83D));
			sound(winner, SoundEvents.BUNDLE_DROP_CONTENTS, 1, 1);
			next(Part.PICK, PICK);
			return;
		}
		victim = null;
		crown();
	}

	/** @param index one of the pockets on show, below zero if there was no answer */
	private void take(int index) {
		Inventory inv = victim.getInventory();
		if (index < 0) {
			List<Integer> left = new ArrayList<>();
			for (int i = 0; i < pockets.size(); i++) if (SplitOrSteal.takeable(inv.getItem(pockets.get(i)))) left.add(i);
			index = left.isEmpty() ? -1 : choose(left);
		}
		if (index >= 0) {
			ItemStack stack = inv.getItem(pockets.get(index)).copy();
			inv.setItem(pockets.get(index), ItemStack.EMPTY);
			Gifts.hand(winner, stack);
			victim.sendOverlayMessage(Component.translatable("event.lockout.musical_chairs.lost", winner.getDisplayName(), stack.getHoverName()).withColor(0xFFC83D));
			sound(victim, SoundEvents.VILLAGER_NO, 1, 0.8F);
			sound(winner, SoundEvents.VAULT_EJECT_ITEM, 1, 1.1F);
			CompoundTag t = new CompoundTag();
			t.putString("name", victim.getGameProfile().name());
			store(t, stack);
			loot.add(t);
		}
		frisk();
	}

	private void store(CompoundTag tag, ItemStack stack) {
		tag.store("item", ItemStack.CODEC, match.server.registryAccess().createSerializationContext(net.minecraft.nbt.NbtOps.INSTANCE), stack);
	}

	@Override
	protected void action(ServerPlayer player, String what, int value) {
		if (!what.equals("chair_pick") || part != Part.PICK || player != winner || victim == null || value < 0 || value >= pockets.size()) return;
		if (SplitOrSteal.takeable(victim.getInventory().getItem(pockets.get(value)))) take(value);
	}

	private void crown() {
		data.put("loot", loot);
		if (loot.isEmpty()) win(winner, 2);
		else mode.succeeded(winner);
		showAll("chair_won", new CompoundTag());
		sound(winner, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1, 1);
		next(Part.WON, 130);
	}

	@Override
	protected float damageTaken(ServerPlayer player, DamageSource source, float amount) {
		return Rooms.inside(player) ? 0 : amount;
	}

	@Override
	protected boolean allowUse(ServerPlayer player, ItemStack stack) {
		return !Rooms.inside(player);
	}

	@Override
	protected void write(ServerPlayer viewer, CompoundTag tag) {
		int base = match.runningTicks() - time;
		tag.putString("part", part.name().toLowerCase(java.util.Locale.ROOT));
		tag.putInt("until", base + until);
		tag.putInt("song", song);
		tag.putInt("round", round);
		tag.putInt("in", in.size());
		tag.putInt("chairs", chairs.size());
		tag.putBoolean("playing", in.contains(viewer.getUUID()));
		tag.putBoolean("seated", sitting.containsKey(viewer.getUUID()));
		tag.putDouble("keep", ring(chairs.size()) + KEEP);
		ListTag list = new ListTag();
		for (int i = 0; i < chairs.size(); i++) {
			CompoundTag c = at(chairs.get(i).seat);
			c.putBoolean("taken", sitting.containsValue(i));
			list.add(c);
		}
		tag.put("seats", list);
		if (part == Part.PICK && viewer == winner && victim != null) {
			CompoundTag t = new CompoundTag();
			t.putString("name", victim.getGameProfile().name());
			t.putString("id", victim.getUUID().toString());
			t.putInt("more", victims.size());
			ListTag items = new ListTag();
			for (int slot : pockets) {
				CompoundTag item = new CompoundTag();
				ItemStack stack = victim.getInventory().getItem(slot);
				if (SplitOrSteal.takeable(stack)) store(item, stack);
				items.add(item);
			}
			t.put("items", items);
			tag.put("pick", t);
		}
		int[] seated = players().stream().filter(p -> sitting.containsKey(p.getUUID()) && part != Part.PAUSE).mapToInt(ServerPlayer::getId).toArray();
		tag.putIntArray("seated_ids", seated);
	}

	@Override
	protected void stop() {
		for (ServerPlayer p : match.online()) if (Rooms.inside(p)) {
			show(p, "blink", new CompoundTag());
			mode.rooms().back(p);
			softLanding(p, 100);
		}
	}

	// ------------------------------------------------------------------ the room

	private void chairs(int count) {
		ServerLevel level = hall();
		int y = (int) MIDDLE.y;
		for (Chair c : chairs) {
			level.setBlockAndUpdate(c.pos, Blocks.AIR.defaultBlockState());
			particles(level, ParticleTypes.POOF, c.seat, 8, 0.3, 0.02);
		}
		chairs.clear();
		double r = ring(count);
		List<BlockPos> used = new ArrayList<>();
		for (int i = 0; i < count; i++) {
			double a = Math.PI * 2 * i / count;
			BlockPos pos = BlockPos.containing(MIDDLE.x + Math.sin(a) * r, y, MIDDLE.z + Math.cos(a) * r);
			for (double more = r; used.contains(pos); more += 0.5) pos = BlockPos.containing(MIDDLE.x + Math.sin(a) * more, y, MIDDLE.z + Math.cos(a) * more);
			used.add(pos);
			Vec3 out = Vec3.atBottomCenterOf(pos).subtract(MIDDLE).multiply(1, 0, 1);
			Direction face = out.length() < 0.1 ? Direction.SOUTH : Direction.getApproximateNearest(out);
			// The back of a stair points to where it faces, so the seat looks outwards.
			BlockState chair = Blocks.CHERRY_STAIRS.defaultBlockState().setValue(StairBlock.FACING, face.getOpposite());
			Rooms.set(level, pos.getX(), y, pos.getZ(), chair);
			Vec3 seat = Vec3.atBottomCenterOf(pos).add(face.getStepX() * 0.12, 0.5, face.getStepZ() * 0.12);
			chairs.add(new Chair(pos, seat, face.toYRot()));
			particles(level, ParticleTypes.CHERRY_LEAVES, seat.add(0, 0.8, 0), 12, 0.4, 0.05);
		}
	}

	/** A little ballroom: a round floor with a track, curtains, lamps and a gallery nobody can reach. */
	private static void build(ServerLevel level) {
		int cx = 0, cy = 99, cz = 2500, r = 16;
		if (level.getBlockState(new BlockPos(cx, cy - 1, cz)).is(Blocks.LODESTONE)) return;
		BlockState[] track = {state("pink_concrete"), state("light_blue_concrete"), state("yellow_concrete"), state("lime_concrete")};
		BlockState air = Blocks.AIR.defaultBlockState();
		for (int x = -r; x <= r; x++) {
			for (int z = -r; z <= r; z++) {
				double far = Math.sqrt(x * x + z * z);
				if (far > r + 0.4) continue;
				double angle = Math.atan2(x, z);
				boolean wall = far > 14.5;
				BlockState floor = far < 5.3 ? ((x + z & 1) == 0 ? Blocks.POLISHED_BLACKSTONE.defaultBlockState() : Blocks.QUARTZ_BLOCK.defaultBlockState())
						: far < 6.2 ? Blocks.GOLD_BLOCK.defaultBlockState()
						: far < 12.6 ? track[Math.floorMod((int) Math.floor(angle / Math.PI * 12), 4)]
						: far < 13.5 ? Blocks.GOLD_BLOCK.defaultBlockState() : Blocks.DARK_OAK_PLANKS.defaultBlockState();
				Rooms.set(level, cx + x, cy, cz + z, floor);
				Rooms.set(level, cx + x, cy - 1, cz + z, far < 13 && (Math.round(far) == 9 && Math.floorMod((int) Math.floor(angle / Math.PI * 12), 2) == 0) ? Blocks.SEA_LANTERN.defaultBlockState() : state("black_concrete"));
				int column = Math.floorMod((int) Math.floor(angle / Math.PI * 16), 4);
				for (int y = 1; y <= 9; y++) {
					BlockState here = air;
					if (wall) here = y == 1 ? Blocks.DARK_OAK_PLANKS.defaultBlockState() : y == 8 ? Blocks.GOLD_BLOCK.defaultBlockState() : y == 9 ? state("black_concrete")
							: column == 0 ? (y == 5 ? Blocks.SHROOMLIGHT.defaultBlockState() : Blocks.STRIPPED_DARK_OAK_LOG.defaultBlockState()) : state(column == 2 ? "red_wool" : "crimson_hyphae");
					Rooms.set(level, cx + x, cy + y, cz + z, here);
				}
				BlockState ceiling = far < 1.5 ? Blocks.SEA_LANTERN.defaultBlockState() : Math.round(far) % 5 == 0 && column == 1 ? Blocks.SHROOMLIGHT.defaultBlockState() : state("black_concrete");
				Rooms.set(level, cx + x, cy + 10, cz + z, ceiling);
			}
		}
		// The big ball in the middle of the ceiling.
		for (int x = -1; x <= 1; x++) for (int y = 0; y <= 2; y++) for (int z = -1; z <= 1; z++) if (Math.abs(x) + Math.abs(y - 1) + Math.abs(z) < 3) Rooms.set(level, cx + x, cy + 7 + y, cz + z, ((x + y + z & 1) == 0 ? Blocks.IRON_BLOCK : Blocks.DIAMOND_BLOCK).defaultBlockState());
		Rooms.set(level, cx, cy - 1, cz, Blocks.LODESTONE.defaultBlockState());
	}
}
