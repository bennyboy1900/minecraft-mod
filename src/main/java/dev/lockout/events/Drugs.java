package dev.lockout.events;

import dev.lockout.game.Match;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.network.chat.Component;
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
public final class Drugs {
	/** Not a colour, but all of them. */
	public static final int RAINBOW = -1;
	private static final int MINUTE = 1200;
	/** What it does to somebody. Whoever has this much of it within a minute falls over: a blotter, two puffs and a beer. Five puffs in a row are enough by themselves. */
	private static final int ENOUGH = 7;
	private static final Map<String, Integer> WEIGHT = Map.of("vape", 1, "joint", 3, "beer", 2, "blotter", 3, "shrooms", 3, "white_monster", 2);
	/** How strong the first, second, third and every further one is, in thousandths. */
	private static final int[] DOSES = {220, 440, 700, 1000};
	/** Same on the client: ticks from one strength to the next. */
	public static final int GROWS = 140;
	/** Same on the client: how long a joint burns by itself. */
	public static final int BURNS = 130;
	/** Staggers, falls over, wakes up somewhere else, gets clear again. In ticks since it was too much. */
	static final int DROP = 45;
	static final int MOVE = 115;
	static final int WAKE = 215;
	static final int CLEAR = 330;
	private static final Map<String, Integer> LASTS = Map.of("vape", 600, "joint", 800, "beer", 600, "blotter", 600, "shrooms", 700, "white_monster", 600, "crash", 200);

	private static final class Person {
		final Map<String, int[]> high = new HashMap<>();
		final List<Map.Entry<String, Integer>> taken = new ArrayList<>();
		int out = -1;
		/** What was one too many. */
		String last = "";
		int smoke = -1;
		/** Until when the rainbow goes around them. */
		int aura = -1;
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
			case "joint" -> player.addEffect(new MobEffectInstance(MobEffects.SATURATION, 200, 0, false, false, true));
			case "shrooms" -> {
				player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 600, 0, false, false, true));
				p.chest = goal(player);
			}
			default -> {
			}
		}
		if (kind.equals("joint")) puff(player, colour, false);
		count(player, p, kind, now);
	}

	/** Puffs count as one row as long as the one before still shows on the screen, whatever they taste of. */
	void vape(ServerPlayer player, Flavour flavour) {
		Person p = people.computeIfAbsent(player.getUUID(), id -> new Person());
		int now = now();
		puff(player, flavour == Flavour.RAINBOW ? RAINBOW : flavour.colour, true);
		// Already on the way to the floor.
		if (p.out >= 0) return;
		start(p, "vape", now);
		int[] high = java.util.Arrays.copyOf(p.high.get("vape"), 7);
		high[6] = flavour.ordinal();
		p.high.put("vape", high);
		int row = high[5];
		if (row >= Flavour.KNOCKOUT) {
			knockOut(player, p, "vape", now);
			match.markDirty();
			return;
		}
		player.getFoodData().setFoodLevel(Math.max(0, player.getFoodData().getFoodLevel() - 1));
		flavour.work(player, row);
		taste(player, flavour, row);
		if (flavour == Flavour.RAINBOW) p.aura = now + 300 + 100 * row;
		player.sendOverlayMessage(Component.translatable("lockout.flavour." + (row == Flavour.KNOCKOUT - 1 ? "last" : "puff"), flavour.title(), row).withColor(flavour.colour));
		count(player, p, "vape", now);
	}

	/** Some of them do a little more than their effects. */
	private static void taste(ServerPlayer player, Flavour flavour, int row) {
		ServerLevel level = player.level();
		Vec3 at = player.position().add(0, 1, 0);
		switch (flavour) {
			case HAIRY_TOENAILS -> {
				// Nobody wants to stand next to that.
				shove(player, 4 + row, 0.7 + 0.15 * row);
				Run.sound(player, Run.named("entity.panda.sneeze"), 0.9F, 0.7F);
				Run.particles(level, ParticleTypes.SNEEZE, at, 20 * row, 1, 0.05);
			}
			case CREEPER_FART -> {
				shove(player, 3 + row, 0.9 + 0.2 * row);
				Run.sound(player, Run.named("entity.creeper.primed"), 0.8F, 1.6F);
				Run.sound(player, Run.named("entity.generic.explode"), 0.35F, 1.5F);
				Run.particles(level, ParticleTypes.EXPLOSION, at, 1 + row, 0.8, 0);
			}
			case RAINBOW -> {
				Run.sound(player, Run.named("block.beacon.power_select"), 0.8F, 1.3F + 0.1F * row);
				Run.sound(player, Run.named("block.amethyst_block.chime"), 1.5F, 0.8F + 0.2F * row);
				Run.particles(level, ParticleTypes.FIREWORK, at, 25 * row, 0.4, 0.15);
			}
			case KEBAB -> Run.sound(player, Run.named("entity.player.burp"), 0.9F, 0.8F);
			case GRANDMAS_COUCH -> Run.particles(level, ParticleTypes.WHITE_ASH, at, 30 * row, 1, 0);
			case WET_DOG -> {
				Run.sound(player, Run.named("entity.wolf.shake"), 1, 1);
				Run.particles(level, ParticleTypes.SPLASH, at, 30 * row, 0.6, 0.2);
			}
			case BATTERY_ACID -> {
				Run.sound(player, Run.named("entity.firework_rocket.twinkle"), 0.7F, 1.7F);
				Run.particles(level, ParticleTypes.ELECTRIC_SPARK, at, 20 * row, 0.6, 0.3);
			}
			default -> {
			}
		}
	}

	static void shove(ServerPlayer player, double reach, double force) {
		for (var mob : Run.mobs(player.level(), player.position(), reach)) {
			Vec3 away = mob.position().subtract(player.position()).multiply(1, 0, 1);
			away = away.lengthSqr() < 0.01 ? player.getLookAngle().multiply(1, 0, 1) : away.normalize();
			mob.setDeltaMovement(mob.getDeltaMovement().add(away.x * force, 0.3, away.z * force));
			mob.needsSync = true;
		}
	}

	private void count(ServerPlayer player, Person p, String kind, int now) {
		p.taken.removeIf(e -> now - e.getValue() > MINUTE);
		p.taken.add(Map.entry(kind, now));
		if (p.out < 0 && p.taken.stream().mapToInt(e -> WEIGHT.getOrDefault(e.getKey(), 1)).sum() >= ENOUGH) knockOut(player, p, kind, now);
		match.markDirty();
	}

	/** Falls asleep on the spot, for reasons that have nothing to do with the dealer. */
	void sleep(ServerPlayer player, String kind) {
		Person p = people.computeIfAbsent(player.getUUID(), id -> new Person());
		if (p.out < 0) knockOut(player, p, kind, now());
		match.markDirty();
	}

	void aura(ServerPlayer player, int ticks) {
		people.computeIfAbsent(player.getUUID(), id -> new Person()).aura = now() + ticks;
		match.markDirty();
	}

	private void knockOut(ServerPlayer player, Person p, String kind, int now) {
		p.taken.clear();
		// Whoever wakes up starts a new row.
		p.high.remove("vape");
		p.out = now;
		p.last = kind;
		tooMuch(player, kind);
	}

	/**
	 * Another one of the same does not start anew. What is there stays as it is, slowly gets stronger and lasts as long as
	 * a fresh one. Values: begin, end, strength before, strength it grows to, when it began to grow, how many.
	 */
	private void start(Person p, String kind, int now) {
		int[] before = p.high.get(kind);
		int end = now + LASTS.get(kind);
		if (before == null) p.high.put(kind, new int[]{now, end, 0, kind.equals("crash") ? 700 : DOSES[0], now, 1});
		else {
			int many = before[5] + 1;
			p.high.put(kind, new int[]{before[0], Math.max(end, before[1]), Math.round(1000 * strength(before, now)), DOSES[Math.min(many, DOSES.length) - 1], now, many});
		}
		if (kind.equals("white_monster")) p.high.remove("crash");
	}

	/** 0 to 1, comes slowly, grows slowly and goes slowly. */
	public static float strength(int[] t, float now) {
		float grown = Math.clamp((now - t[4]) / GROWS, 0, 1), left = Math.clamp((t[1] - now) / 60F, 0, 1);
		return net.minecraft.util.Mth.lerp(grown * grown * (3 - 2 * grown), t[2], t[3]) / 1000F * left * left * (3 - 2 * left);
	}

	/** Lit, and from now on it burns without any help. */
	void smoke(ServerPlayer player) {
		Person p = people.computeIfAbsent(player.getUUID(), id -> new Person());
		// A second one is taken in at once.
		if (p.smoke >= 0) take(player, "joint", 0xFFFFFF);
		p.smoke = now();
		match.markDirty();
	}

	private void burn(ServerPlayer player, Person p) {
		int t = now() - p.smoke;
		if (t == 14 || t == 58 || t == 100) Run.sound(player, Run.named("block.campfire.crackle"), 0.9F, 1.4F);
		if (t == 34 || t == 78) {
			Run.sound(player, Run.named("entity.player.breath"), 0.6F, 0.7F);
			puff(player, 0xFFFFFF, false);
		}
		if (t < BURNS) return;
		p.smoke = -1;
		Run.sound(player, Run.named("entity.player.breath"), 0.8F, 0.5F);
		take(player, "joint", 0xFFFFFF);
	}

	void puff(net.minecraft.world.entity.LivingEntity player, int colour, boolean big) {
		CompoundTag tag = new CompoundTag();
		tag.putString("id", "");
		tag.putString("what", "vape_cloud");
		tag.putInt("who", player.getId());
		tag.putInt("colour", colour);
		tag.putBoolean("big", big);
		match.effect("event", tag);
	}

	/** Everything has its own way of being too much. */
	private void tooMuch(ServerPlayer player, String kind) {
		switch (kind) {
			case "vape", "joint" -> {
				for (int i = 0; i < 4; i++) puff(player, i % 2 == 0 ? 0xFFFFFF : 0xB8FFC0, true);
				Run.sound(player, Run.named("entity.panda.sneeze"), 1, 0.6F);
			}
			case "beer" -> {
				Run.sound(player, Run.named("entity.player.burp"), 1, 0.6F);
				player.addEffect(new MobEffectInstance(MobEffects.NAUSEA, 90, 0, false, false, false));
			}
			case "white_monster" -> Run.sound(player, Run.named("entity.warden.heartbeat"), 1.5F, 1.6F);
			case "doener" -> Run.sound(player, Run.named("entity.player.burp"), 1.2F, 0.45F);
			default -> {
				Run.sound(player, Run.named("entity.illusioner.prepare_mirror"), 1, 0.7F);
				Run.particles(player.level(), ParticleTypes.WITCH, player.position().add(0, 1.2, 0), 60, 0.6, 0.1);
			}
		}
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
			if (p.aura >= 0 && p.aura <= now) {
				p.aura = -1;
				changed = true;
			}
			int[] shrooms = p.high.get("shrooms");
			if (shrooms != null && now % (guide == null ? 40 : 6) == 0) {
				BlockPos next = goal(player);
				if (next != null && !next.equals(p.chest)) {
					p.chest = next;
					changed = true;
				}
			}
			if (p.smoke >= 0) burn(player, p);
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
		if (t == MOVE && !p.last.equals("doener") && !Rooms.inside(player)) move(player);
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
			if (p.out >= 0) {
				tag.putInt("out", p.out);
				tag.putString("last", p.last);
			}
			if (p.chest != null && p.high.containsKey("shrooms")) tag.putLong("chest", p.chest.asLong());
			events.put("trip", tag);
		}
		int[] lying = match.playing().stream().filter(this::lying).mapToInt(Entity::getId).toArray();
		if (lying.length > 0) events.putIntArray("lying", lying);
		CompoundTag smoke = new CompoundTag();
		for (ServerPlayer player : match.playing()) {
			Person s = people.get(player.getUUID());
			if (s != null && s.smoke >= 0) smoke.putInt(Integer.toString(player.getId()), s.smoke);
		}
		if (!smoke.isEmpty()) events.put("smoke", smoke);
		CompoundTag aura = new CompoundTag();
		for (ServerPlayer player : match.playing()) {
			Person s = people.get(player.getUUID());
			if (s != null && s.aura >= 0) aura.putInt(Integer.toString(player.getId()), s.aura);
		}
		if (!aura.isEmpty()) events.put("aura", aura);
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
