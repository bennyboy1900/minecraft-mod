package dev.lockout.events;

import dev.lockout.Lockout;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.enderdragon.EnderDragonPart;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/**
 * Two faces, seven scores, one winner. Everything is decided in the moment a battle begins, the screen only takes its
 * time to tell. Until it has, nothing can happen to the two of them.
 */
public final class MogBattle extends Run {
	/** Ticks since the beginning of a battle, the screen uses the same ones. */
	public static final int SCAN = 44, FIRST = 94, STEP = 32, TOTAL = FIRST + MogStats.COUNT * STEP + 4, VERDICT = TOTAL + 46, OVER = VERDICT + 95;
	/** The winner against a player chooses something, from here on for so long. */
	public static final int PICK = VERDICT + 60, THINK = 15 * 20, AFTER = 50;
	/** Hearts are counted in halves. */
	private static final float LOSS = 6;
	/** From how far away somebody can be challenged. */
	public static final double REACH = 8;
	private static final int PATIENCE = 12 * 20;
	/** A creature that has been stopped for a battle. Should the game end in the middle of it, the tag tells who to wake up again. */
	static final String HELD = "lockout_mog";
	private static final ResourceKey<DamageType> MOGGED = ResourceKey.create(Registries.DAMAGE_TYPE, Lockout.id("mogged"));

	private static final class Battle {
		final ServerPlayer a;
		/** The same as the first one if somebody only looks into the mirror. */
		final LivingEntity b;
		final int[] scoresA, scoresB;
		final Vec3 place;
		final boolean wasStill;
		int begun;
		/** Tick in which the winner has chosen, or -1. */
		int picked = -1;
		ItemStack loot = ItemStack.EMPTY;

		Battle(ServerPlayer a, LivingEntity b, int[] scoresA, int[] scoresB, int begun) {
			this.a = a;
			this.b = b;
			this.scoresA = scoresA;
			this.scoresB = scoresB;
			this.begun = begun;
			place = b.position();
			wasStill = b instanceof Mob mob && mob.isNoAi();
		}

		boolean alone() {
			return a == b;
		}

		boolean duel() {
			return !alone() && b instanceof ServerPlayer;
		}

		boolean won() {
			return alone() || MogStats.total(scoresA) > MogStats.total(scoresB);
		}

		ServerPlayer winner() {
			return won() ? a : (ServerPlayer) b;
		}

		ServerPlayer loser() {
			return won() ? (ServerPlayer) b : a;
		}

		private static boolean gone(LivingEntity e) {
			return !e.isAlive() || e.isRemoved() || e instanceof ServerPlayer p && (p.hasDisconnected() || p.isSpectator());
		}

		boolean broken() {
			return gone(a) || gone(b) || a.level() != b.level();
		}
	}

	private record Challenge(ServerPlayer from, ServerPlayer to, int until) {
	}

	private final List<Battle> battles = new ArrayList<>();
	private final Map<UUID, Challenge> challenges = new HashMap<>();
	/** After this only what has begun is brought to its end. */
	private int regular;

	static List<EventDef> list() {
		Catalog.Group g = new Catalog.Group("mobs");
		g.add("mog_battle", "golden_helmet", "mixed", 5, 150, 1.4, "sneak card", s -> true, MogBattle::new);
		return g.list;
	}

	/** Wakes up a creature whose battle was cut off by the end of the game. */
	public static void wake(Entity entity) {
		if (entity instanceof Mob mob && mob.removeTag(HELD)) {
			mob.setNoAi(false);
			mob.setSilent(false);
		}
	}

	@Override
	protected void start() {
		regular = length;
	}

	private Battle battle(Entity e) {
		for (Battle b : battles) if (b.a == e || b.b == e) return b;
		return null;
	}

	// ------------------------------------------------------------------ challenging

	@Override
	protected void action(ServerPlayer player, String what, int value) {
		Battle mine = battle(player);
		switch (what) {
			case "mog" -> challenge(player, value);
			case "skill" -> {
				if (mine != null) return;
				if (challenges.containsKey(player.getUUID())) accept(player);
				else if (time < regular) begin(player, player);
			}
			case "mog_skip" -> {
				// Between two players nobody decides alone how long it takes.
				if (mine == null || mine.duel()) return;
				int age = time - mine.begun;
				if (age < VERDICT - 6) mine.begun = time - VERDICT + 6;
				else if (age > VERDICT + 12) mine.begun = Math.min(mine.begun, time - OVER);
				match.markDirty();
			}
			case "mog_pick" -> pick(player, value);
			default -> {
			}
		}
	}

	private void challenge(ServerPlayer player, int id) {
		if (!player.isAlive() || player.isSpectator() || battle(player) != null) return;
		Entity found = player.level().getEntity(id);
		if (found instanceof EnderDragonPart part) found = part.parentMob;
		if (found == null || found == player || !found.isAlive()) return;
		// Measured to the body, some creatures are bigger than the reach.
		if (Math.sqrt(found.getBoundingBox().distanceToSqr(player.getEyePosition())) > REACH + 2) return;
		if (time >= regular) {
			say(player, "late");
			return;
		}
		if (battle(found) != null) {
			say(player, "busy", found.getDisplayName());
			return;
		}
		if (found instanceof Mob mob) begin(player, mob);
		else if (found instanceof ServerPlayer other && players().contains(other)) {
			Challenge theirs = challenges.get(player.getUUID());
			// Both want it.
			if (theirs != null && theirs.from == other) {
				accept(player);
				return;
			}
			if (challenges.values().stream().anyMatch(c -> c.from == player || c.to == other)) return;
			challenges.put(other.getUUID(), new Challenge(player, other, time + PATIENCE));
			say(player, "asked", other.getDisplayName());
			sound(player, SoundEvents.UI_BUTTON_CLICK, 0.5F, 1.4F);
			show(other, "mog_asked", new CompoundTag());
			match.markDirty();
		}
	}

	private void accept(ServerPlayer player) {
		Challenge c = challenges.remove(player.getUUID());
		match.markDirty();
		if (c == null || battle(c.from) != null || !players().contains(c.from) || c.from.level() != player.level() || c.from.distanceTo(player) > 48) {
			say(player, "gone");
			return;
		}
		begin(c.from, player);
	}

	private void begin(ServerPlayer a, LivingEntity b) {
		Random dice = new Random(random.nextLong());
		int[] mine = MogStats.roll(MogStats.player(a.getUUID()), dice), theirs = mine;
		if (a != b) {
			theirs = MogStats.roll(b instanceof ServerPlayer p ? MogStats.player(p.getUUID()) : MogStats.mob(BuiltInRegistries.ENTITY_TYPE.getKey(b.getType()).getPath()), dice);
			MogStats.settle(mine, theirs, dice);
		}
		Battle battle = new Battle(a, b, mine, theirs, time);
		battles.add(battle);
		challenges.values().removeIf(c -> c.from == a || c.from == b || c.to == a || c.to == b);
		for (LivingEntity e : List.of(a, b)) {
			if (!(e instanceof ServerPlayer p)) continue;
			p.stopUsingItem();
			p.closeContainer();
		}
		if (b instanceof Mob mob) hold(mob, battle);
		// Nobody is torn out of it by the end of the event.
		int need = time + (battle.duel() ? PICK + THINK + AFTER : OVER) + 5;
		if (need > length) length = need;
		match.markDirty();
	}

	private static void hold(Mob mob, Battle battle) {
		if (!battle.wasStill) mob.addTag(HELD);
		mob.setTarget(null);
		mob.getNavigation().stop();
		mob.setNoAi(true);
		if (mob instanceof Creeper creeper) creeper.setSwellDir(-1);
	}

	private static void release(Battle battle) {
		if (!(battle.b instanceof Mob mob)) return;
		if (!battle.wasStill) mob.setNoAi(false);
		mob.removeTag(HELD);
	}

	// ------------------------------------------------------------------ battles

	@Override
	protected void tick() {
		if (challenges.values().removeIf(c -> {
			boolean over = time >= c.until || !c.from.isAlive() || !c.to.isAlive() || c.from.hasDisconnected() || c.to.hasDisconnected();
			if (over && c.from.isAlive() && !c.from.hasDisconnected()) say(c.from, "refused", c.to.getDisplayName());
			return over;
		})) match.markDirty();
		for (Battle b : List.copyOf(battles)) {
			if (!battles.contains(b)) continue;
			if (b.broken()) {
				end(b);
				continue;
			}
			int age = time - b.begun;
			b.a.resetFallDistance();
			b.b.resetFallDistance();
			if (b.b instanceof Mob mob) {
				mob.setDeltaMovement(Vec3.ZERO);
				if (mob.position().distanceToSqr(b.place) > 0.01) mob.teleportTo(b.place.x, b.place.y, b.place.z);
			}
			if (age == VERDICT) news(b);
			if (!b.duel()) {
				if (age >= OVER) finish(b);
				continue;
			}
			if (age == PICK) {
				if (loot(b.loser()).isEmpty()) b.picked = time;
				match.markDirty();
			}
			// Whoever can not decide gets something anyway.
			if (b.picked < 0 && age >= PICK + THINK) {
				List<Integer> slots = loot(b.loser());
				if (slots.isEmpty()) b.picked = time;
				else pick(b.winner(), choose(slots));
				match.markDirty();
			}
			if (b.picked >= 0 && time >= b.picked + AFTER) finish(b);
		}
		if (time >= regular && battles.isEmpty()) endNow();
	}

	/** Slots with something in them that can change hands. */
	private static List<Integer> loot(ServerPlayer from) {
		List<Integer> slots = new ArrayList<>();
		Inventory inv = from.getInventory();
		for (int i = 0; i < Math.min(41, inv.getContainerSize()); i++) if (SplitOrSteal.takeable(inv.getItem(i))) slots.add(i);
		return slots;
	}

	private void pick(ServerPlayer player, int slot) {
		Battle b = battle(player);
		if (b == null || !b.duel() || b.winner() != player || b.picked >= 0 || time - b.begun < PICK || !loot(b.loser()).contains(slot)) return;
		Inventory inv = b.loser().getInventory();
		b.loot = inv.getItem(slot).copy();
		b.picked = time;
		inv.setItem(slot, ItemStack.EMPTY);
		Gifts.hand(player, b.loot);
		match.markDirty();
	}

	private static String score(int[] scores) {
		int total = MogStats.total(scores);
		return total / 10 + "." + total % 10;
	}

	private void news(Battle b) {
		if (b.alone()) return;
		Component text = Component.translatable("event.lockout.mog_battle.news", (b.won() ? b.a : b.b).getDisplayName(), (b.won() ? b.b : b.a).getDisplayName(), score(b.won() ? b.scoresA : b.scoresB), score(b.won() ? b.scoresB : b.scoresA));
		for (ServerPlayer p : match.online()) if (p != b.a && p != b.b) p.sendOverlayMessage(text.copy().withColor(0xFFC83D));
	}

	/** Now it counts. */
	private void finish(Battle b) {
		end(b);
		if (b.alone()) return;
		if (b.duel()) mog(b.loser(), b.winner());
		else if (b.won()) slay(b.a, (Mob) b.b);
		else mog(b.a, b.b);
	}

	private void end(Battle b) {
		battles.remove(b);
		release(b);
		match.markDirty();
	}

	private void slay(ServerPlayer player, Mob mob) {
		ServerLevel level = player.level();
		Vec3 at = mob.position().add(0, mob.getBbHeight() / 2, 0);
		DamageSource source = player.damageSources().playerAttack(player);
		mob.setInvulnerableTime(0);
		// The dragon only falls to a hit on one of its parts, and then takes its time.
		if (mob instanceof EnderDragon dragon) dragon.hurt(level, dragon.head, source, Float.MAX_VALUE);
		else {
			mob.hurtServer(level, source, Float.MAX_VALUE);
			if (mob.isAlive()) mob.kill(level);
			if (mob.isAlive()) mob.discard();
		}
		particles(level, ParticleTypes.CRIT, at, 40, mob.getBbWidth() / 2, 0.5);
		particles(level, ParticleTypes.TOTEM_OF_UNDYING, at, 25, mob.getBbWidth() / 2, 0.35);
		sound(level, at, SoundEvents.PLAYER_ATTACK_CRIT, 1, 0.7F);
	}

	private void mog(ServerPlayer loser, LivingEntity by) {
		mode.punish(loser, LOSS, MOGGED);
		particles(loser.level(), ParticleTypes.DAMAGE_INDICATOR, loser.position().add(0, 1.2, 0), 14, 0.4, 0.2);
		if (!loser.isAlive()) return;
		Vec3 away = loser.position().subtract(by.position()).multiply(1, 0, 1);
		if (away.lengthSqr() > 1e-4) launch(loser, away.normalize().scale(0.6).add(0, 0.3, 0));
	}

	// ------------------------------------------------------------------ meanwhile

	@Override
	protected float damageTaken(ServerPlayer player, DamageSource source, float amount) {
		return battle(player) != null ? 0 : amount;
	}

	@Override
	protected float harm(LivingEntity victim, DamageSource source, float amount) {
		return battle(victim) != null ? 0 : amount;
	}

	@Override
	protected double visibility(ServerPlayer player) {
		return battle(player) != null ? 0 : 1;
	}

	@Override
	protected void leave(ServerPlayer player) {
		Battle b = battle(player);
		if (b != null) end(b);
		if (challenges.values().removeIf(c -> c.from == player || c.to == player)) match.markDirty();
	}

	@Override
	protected void stop() {
		for (Battle b : List.copyOf(battles)) end(b);
		challenges.clear();
	}

	// ------------------------------------------------------------------ for the screen

	private static CompoundTag side(LivingEntity e, int[] scores) {
		CompoundTag t = new CompoundTag();
		t.putInt("entity", e.getId());
		t.putString("name", e.getName().getString());
		t.putString("kind", BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getPath());
		t.putIntArray("scores", scores);
		return t;
	}

	private void store(CompoundTag tag, String key, ItemStack stack) {
		if (!stack.isEmpty()) tag.store(key, ItemStack.CODEC, match.server.registryAccess().createSerializationContext(NbtOps.INSTANCE), stack);
	}

	@Override
	protected void write(ServerPlayer viewer, CompoundTag tag) {
		int base = match.runningTicks() - time;
		tag.putBoolean("late", time >= regular);
		Challenge c = challenges.get(viewer.getUUID());
		if (c != null) {
			CompoundTag t = new CompoundTag();
			t.putString("name", c.from.getName().getString());
			t.putString("id", c.from.getUUID().toString());
			t.putInt("until", base + c.until);
			tag.put("asked", t);
		}
		Battle b = battle(viewer);
		if (b == null) return;
		// Everybody sees oneself on the left.
		boolean first = viewer == b.a;
		CompoundTag t = new CompoundTag();
		t.putInt("begun", base + b.begun);
		t.putString("kind", b.alone() ? "self" : b.duel() ? "player" : "mob");
		t.putBoolean("won", first == b.won());
		t.put("mine", side(viewer, first ? b.scoresA : b.scoresB));
		if (!b.alone()) t.put("theirs", side(first ? b.b : b.a, first ? b.scoresB : b.scoresA));
		if (b.picked >= 0) {
			t.putInt("picked", base + b.picked);
			store(t, "loot", b.loot);
		} else if (b.duel() && time - b.begun >= PICK) {
			t.putInt("until", base + b.begun + PICK + THINK);
			if (viewer == b.winner()) {
				ListTag list = new ListTag();
				for (int slot : loot(b.loser())) {
					CompoundTag s = new CompoundTag();
					s.putInt("slot", slot);
					store(s, "item", b.loser().getInventory().getItem(slot));
					list.add(s);
				}
				t.put("loot_from", list);
			}
		}
		tag.put("battle", t);
	}
}
