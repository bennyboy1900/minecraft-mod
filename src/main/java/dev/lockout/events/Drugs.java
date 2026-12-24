package dev.lockout.events;

import dev.lockout.game.Match;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecartContainer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Who has taken what, how long it lasts, and what happens when it was too much. Goes on when the event is long over. */
final class Drugs {
	/** Three different things in this time knock everybody out. */
	private static final int MINUTE = 1200;
	/** Staggers, falls over, wakes up somewhere else, gets clear again. In ticks since it was too much. */
	static final int DROP = 45;
	static final int MOVE = 115;
	static final int WAKE = 215;
	static final int CLEAR = 330;
	private static final Map<String, Integer> LASTS = Map.of("vape", 160, "joint", 800, "beer", 600, "blotter", 600, "shrooms", 700, "white_monster", 600, "crash", 200);

	private static final class Person {
		final Map<String, int[]> high = new HashMap<>();
		final List<Map.Entry<String, Integer>> taken = new ArrayList<>();
		int out = -1;
		BlockPos chest;
	}

	private final Match match;
	private final Map<UUID, Person> people = new HashMap<>();
	/** An event that knows a better place for the frog to go to. */
	java.util.function.Function<ServerPlayer, BlockPos> guide;

	Drugs(Match match) {
		this.match = match;
	}

	private int now() {
		return match.runningTicks();
	}

	void take(ServerPlayer player, String kind, int colour) {
		Person p = people.computeIfAbsent(player.getUUID(), id -> new Person());
		int now = now();
		start(p, kind, now);
		switch (kind) {
			case "vape" -> {
				player.addEffect(new MobEffectInstance(MobEffects.SPEED, 160, 1, false, false, true));
				player.getFoodData().setFoodLevel(Math.max(0, player.getFoodData().getFoodLevel() - 1));
			}
			case "joint" -> player.addEffect(new MobEffectInstance(MobEffects.SATURATION, 200, 0, false, false, true));
			case "shrooms" -> {
				player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 600, 0, false, false, true));
				p.chest = goal(player);
			}
			default -> {
			}
		}
		if (kind.equals("vape") || kind.equals("joint")) {
			CompoundTag tag = new CompoundTag();
			tag.putString("id", "");
			tag.putString("what", "puff");
			tag.putInt("who", player.getId());
			tag.putInt("colour", colour);
			tag.putBoolean("big", kind.equals("vape"));
			match.effect("event", tag);
		}
		// Twenty puffs are still one vape.
		p.taken.removeIf(e -> now - e.getValue() > MINUTE || kind.equals("vape") && e.getKey().equals("vape"));
		p.taken.add(Map.entry(kind, now));
		if (p.taken.size() >= 3 && p.out < 0) {
			p.taken.clear();
			p.out = now;
		}
		match.markDirty();
	}

	/** Also for events that make somebody high without asking. */
	private void start(Person p, String kind, int now) {
		p.high.put(kind, new int[]{now, now + LASTS.get(kind)});
		if (kind.equals("white_monster")) p.high.remove("crash");
	}

	void tick() {
		if (people.isEmpty()) return;
		int now = now();
		for (ServerPlayer player : match.playing()) {
			Person p = people.get(player.getUUID());
			if (p == null) continue;
			if (!player.isAlive()) {
				forget(player);
				continue;
			}
			boolean changed = false;
			int[] energy = p.high.get("white_monster");
			if (energy != null && energy[1] <= now) {
				start(p, "crash", now);
				p.high.remove("white_monster");
				changed = true;
			}
			changed |= p.high.values().removeIf(t -> t[1] <= now);
			attributes(player, p);
			int[] shrooms = p.high.get("shrooms");
			if (shrooms != null && now % (guide == null ? 40 : 6) == 0) {
				BlockPos next = goal(player);
				if (next != null && !next.equals(p.chest)) {
					p.chest = next;
					changed = true;
				}
			}
			if (p.out >= 0) changed |= out(player, p, now - p.out);
			if (changed) match.markDirty();
		}
	}

	private static void attributes(ServerPlayer player, Person p) {
		boolean energy = p.high.containsKey("white_monster"), lying = lying(p, player);
		Match.modifier(player, Attributes.ATTACK_SPEED, "drug_energy", energy ? 1 : 0, Operation.ADD_MULTIPLIED_TOTAL);
		Match.modifier(player, Attributes.BLOCK_BREAK_SPEED, "drug_energy", lying ? -1 : energy ? 1.5 : 0, Operation.ADD_MULTIPLIED_TOTAL);
		Match.modifier(player, Attributes.KNOCKBACK_RESISTANCE, "drug_beer", p.high.containsKey("beer") ? 0.85 : 0, Operation.ADD_VALUE);
		Match.modifier(player, Attributes.MOVEMENT_SPEED, "drug_slow", lying ? -1 : p.high.containsKey("crash") ? -0.4 : 0, Operation.ADD_MULTIPLIED_TOTAL);
		Match.modifier(player, Attributes.JUMP_STRENGTH, "drug_slow", lying ? -1 : 0, Operation.ADD_MULTIPLIED_TOTAL);
	}

	private static boolean lying(Person p, ServerPlayer player) {
		if (p.out < 0) return false;
		int t = Match.of(player).runningTicks() - p.out;
		return t >= DROP && t < WAKE;
	}

	/** @return true if somebody has to be told */
	private boolean out(ServerPlayer player, Person p, int t) {
		if (t == DROP) Run.sound(player, Run.named("entity.player.big_fall"), 1, 0.8F);
		if (t > DROP && t < WAKE && t % 40 == 0) Run.sound(player, Run.named("entity.fox.sleep"), 0.7F, 0.7F);
		if (t == MOVE) move(player);
		if (t >= CLEAR) {
			p.out = -1;
			return true;
		}
		return t == DROP || t == MOVE || t == WAKE || t == 1;
	}

	/** Nobody knows how, but the body is somewhere else now. */
	private void move(ServerPlayer player) {
		ServerLevel level = player.level();
		var random = level.getRandom();
		player.stopRiding();
		for (int i = 0; i < 60; i++) {
			double angle = random.nextDouble() * Math.PI * 2, far = 14 + random.nextDouble() * 26;
			int x = player.getBlockX() + (int) (Math.sin(angle) * far), z = player.getBlockZ() + (int) (Math.cos(angle) * far);
			BlockPos spot = Run.ground(level, x, z, player.getBlockY(), 10, 14);
			if (spot == null || !level.getWorldBorder().isWithinBounds(spot) || !level.getFluidState(spot.below()).isEmpty()) continue;
			Vec3 at = Vec3.atBottomCenterOf(spot);
			player.teleportTo(at.x, at.y, at.z);
			level.sendParticles(ParticleTypes.POOF, at.x, at.y + 0.3, at.z, 12, 0.5, 0.2, 0.5, 0.02);
			return;
		}
	}

	/** Lies on the floor and cannot be hurt there, asleep is asleep. */
	boolean lying(ServerPlayer player) {
		Person p = people.get(player.getUUID());
		return p != null && lying(p, player);
	}

	private BlockPos goal(ServerPlayer player) {
		BlockPos better = guide == null ? null : guide.apply(player);
		return better != null ? better : chest(player);
	}

	/** The nearest real chest in the chunks around, those nobody has opened yet first. */
	private static BlockPos chest(ServerPlayer player) {
		ServerLevel level = player.level();
		BlockPos best = null;
		double nearest = Double.MAX_VALUE;
		int cx = player.chunkPosition().x(), cz = player.chunkPosition().z();
		for (int x = -9; x <= 9; x++) {
			for (int z = -9; z <= 9; z++) {
				var chunk = level.getChunkSource().getChunkNow(cx + x, cz + z);
				if (chunk == null) continue;
				for (BlockEntity e : chunk.getBlockEntities().values()) {
					if (!(e instanceof RandomizableContainerBlockEntity box) || box.getContainerSize() < 27) continue;
					double far = e.getBlockPos().distToCenterSqr(player.position()) + (box.getLootTable() == null ? 160 * 160 : 0);
					if (far < nearest) {
						nearest = far;
						best = e.getBlockPos();
					}
				}
			}
		}
		for (Entity e : level.getEntitiesOfClass(AbstractMinecartContainer.class, AABB.ofSize(player.position(), 220, 160, 220), c -> c.getContainerLootTable() != null)) {
			double far = e.distanceToSqr(player);
			if (far < nearest) {
				nearest = far;
				best = e.blockPosition();
			}
		}
		return best;
	}

	void write(CompoundTag events, ServerPlayer viewer) {
		Person p = people.get(viewer.getUUID());
		if (p != null) {
			CompoundTag tag = new CompoundTag();
			CompoundTag high = new CompoundTag();
			p.high.forEach((kind, t) -> high.put(kind, new IntArrayTag(t.clone())));
			tag.put("high", high);
			if (p.out >= 0) tag.putInt("out", p.out);
			if (p.chest != null && p.high.containsKey("shrooms")) tag.putLong("chest", p.chest.asLong());
			events.put("trip", tag);
		}
		int[] lying = match.playing().stream().filter(this::lying).mapToInt(Entity::getId).toArray();
		if (lying.length > 0) events.putIntArray("lying", lying);
	}

	void forget(ServerPlayer player) {
		Person p = people.remove(player.getUUID());
		if (p == null) return;
		attributes(player, new Person());
		match.markDirty();
	}

	void clear() {
		match.online().forEach(this::forget);
		people.clear();
	}

	/** Everything back on its feet: used where a player has to be fit. */
	boolean high(LivingEntity entity) {
		return people.containsKey(entity.getUUID()) && !people.get(entity.getUUID()).high.isEmpty();
	}
}
