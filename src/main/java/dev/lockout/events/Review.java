package dev.lockout.events;

import dev.lockout.Sounds;
import dev.lockout.game.Match;
import dev.lockout.net.ActionPayload;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * A round in which all events come one after the other, so that somebody can say what is wrong with them. Each runs for as
 * long as it takes, and "next" cuts it off at any moment without leaving anything of it behind.
 */
public final class Review {
	/** Ticks between the end of an event and the next one, and the least an event gets that is over in a moment. */
	private static final int BREAK = 160, LEAST = 300;
	/** While nothing suits: when it gets dark, light again, and when the next one has to start anyway. */
	private static final int DARK = 60, LIGHT = 160, FORCE = 220;

	private final EventsMode mode;
	private final Match match;
	private final ReviewDesk desk;
	private final List<String> order;
	private final Deque<String> before = new ArrayDeque<>();
	/** Found no place once. Comes again at the end, but not a third time. */
	private final Set<String> failed = new HashSet<>();
	/** Who has the menu open. Nothing hurts them, and the next event waits for them. */
	private final Set<UUID> readers = new HashSet<>();
	/** Who has got the tools and the notes, with the connection it was sent to. */
	private final Map<UUID, Object> greeted = new HashMap<>();
	private final Set<UUID> equipped = new HashSet<>();
	private String current = "";
	private int begun, rest = BREAK;
	private boolean over = true, gaveUp, paused, done, nightly;
	/** Since when an event is looked for that suits the situation, -1 while none is. */
	private int searching = -1;

	Review(EventsMode mode, Match match) {
		this.mode = mode;
		this.match = match;
		desk = match.reviews;
		order = new ArrayList<>(Catalog.ALL.keySet());
		Collections.shuffle(order, new Random());
	}

	// ------------------------------------------------------------------ flow

	/** Instead of the countdown to the next random event. */
	void tick() {
		int now = match.runningTicks();
		readers.removeIf(id -> match.server.getPlayerList().getPlayer(id) == null);
		for (ServerPlayer p : match.playing()) {
			if (greeted.put(p.getUUID(), p.connection) != p.connection) desk.sendAll(p);
			if (equipped.add(p.getUUID())) ReviewItems.outfit(p);
		}
		if (searching >= 0) {
			search(now);
			return;
		}
		if (done) return;
		if (current.isEmpty()) {
			// Everybody has just arrived and looks around.
			if (now >= 40) next();
			return;
		}
		if (!over && !mode.pending(current)) {
			over = true;
			rest = Math.max(BREAK, LEAST - (now - begun));
			if (!gaveUp) desk.see(current);
			match.markDirty();
		}
		if (!over || holds()) return;
		if (--rest <= 0) next();
	}

	/** The next event waits. */
	private boolean holds() {
		return paused || !readers.isEmpty();
	}

	/** The event has found no place for itself. */
	void failed(String id) {
		if (id.equals(current)) gaveUp = true;
	}

	private void next() {
		if (!current.isEmpty()) {
			if (gaveUp && failed.add(current)) {
				order.remove(current);
				order.add(current);
			} else desk.see(current);
			before.push(current);
			current = "";
		}
		clear();
		String id = pick(false);
		if (id != null) {
			begin(id);
			return;
		}
		searching = match.runningTicks();
		match.markDirty();
	}

	/** Some events need the night, others that nobody is in the air. That can be arranged. */
	private void search(int now) {
		int since = now - searching;
		String id = since % 5 == 0 ? pick(false) : null;
		if (id == null && since == DARK && !nightly) {
			nightly = true;
			match.setTime(14000);
		} else if (id == null && since == LIGHT) {
			nightly = false;
			match.setTime(1000);
		} else if (id == null && since >= FORCE) {
			id = pick(true);
			if (id == null) {
				searching = -1;
				done = true;
				match.sound(Sounds.VICTORY, 0.8F, 1);
				match.markDirty();
				return;
			}
		}
		if (id != null) begin(id);
	}

	/** @param anyway also one that does not suit, as long as there are enough players for it */
	private String pick(boolean anyway) {
		for (String id : order) {
			if (desk.book().seen(id)) continue;
			EventDef def = Catalog.ALL.get(id);
			if (anyway ? !lonely(def) : mode.possible(def)) return id;
		}
		return null;
	}

	/** Whether all it lacks is a second player. */
	private boolean lonely(EventDef def) {
		List<ServerPlayer> all = match.playing().stream().filter(LivingEntity::isAlive).toList();
		if (all.size() != 1) return false;
		ServerPlayer p = all.getFirst();
		return !def.when().test(new Scene(all, match.settings)) && def.when().test(new Scene(List.of(p, p), match.settings));
	}

	/** What is still open but needs more players. */
	private int lonely() {
		return (int) order.stream().filter(id -> !desk.book().seen(id) && lonely(Catalog.ALL.get(id))).count();
	}

	private void begin(String id) {
		searching = -1;
		current = id;
		begun = match.runningTicks();
		over = gaveUp = done = false;
		if (!nightly && match.server.overworld().isDarkOutside()) match.setTime(1000);
		mode.trigger(id);
		match.markDirty();
	}

	/** One that somebody has asked for. */
	private void play(String id) {
		if (!Catalog.ALL.containsKey(id)) return;
		clear();
		if (!current.isEmpty() && !current.equals(id)) {
			if (over && !gaveUp) desk.see(current);
			before.push(current);
		}
		begin(id);
	}

	/** Nothing of the last event is left, and everybody is well again and on their feet. */
	private void clear() {
		mode.wipe();
		for (ServerPlayer dead : List.copyOf(match.participants())) if (!dead.isAlive()) match.revive(dead);
		for (ServerPlayer p : match.participants()) {
			// Closing nothing would still close the menu of somebody who is writing.
			if (p.hasContainerOpen()) p.closeContainer();
			p.stopRiding();
			if (p.getY() < p.level().getMinY()) match.rescue(p);
			p.removeAllEffects();
			for (BlockPos pos : BlockPos.betweenClosed(p.blockPosition().offset(-10, -6, -10), p.blockPosition().offset(10, 8, 10))) {
				if (p.level().getBlockState(pos).is(BlockTags.FIRE)) p.level().removeBlock(pos, false);
			}
			p.clearFire();
			p.setTicksFrozen(0);
			p.setAirSupply(p.getMaxAirSupply());
			p.setHealth(p.getMaxHealth());
			p.setAbsorptionAmount(0);
			p.getFoodData().setFoodLevel(20);
			p.getFoodData().setSaturation(5);
			p.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
			p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket(p));
			mode.featherLanding(p, 200);
			if (p.getInventory().isEmpty()) ReviewItems.outfit(p);
		}
		for (var level : match.server.getAllLevels()) {
			List<Entity> left = new ArrayList<>();
			level.getAllEntities().forEach(e -> {
				if (e.entityTags().contains(Run.TAG)) left.add(e);
			});
			left.forEach(Entity::discard);
		}
		match.temp.restoreAll();
		CompoundTag tag = new CompoundTag();
		tag.putString("what", "cut");
		match.effect("review", tag);
	}

	// ------------------------------------------------------------------ what players do

	boolean reads(ServerPlayer player) {
		return readers.contains(player.getUUID());
	}

	void onAction(ServerPlayer player, boolean host, ActionPayload action) {
		if (!match.isPlaying(player)) return;
		String id = action.target();
		switch (action.action()) {
			case "review_menu" -> {
				if (action.value() > 0) readers.add(player.getUUID());
				else readers.remove(player.getUUID());
				match.markDirty();
				return;
			}
			case "review_item" -> {
				ReviewItems.Offer offer = ReviewItems.find(id);
				if (offer != null && offer.event().isEmpty()) {
					ReviewItems.give(player, offer);
					return;
				}
				if (offer == null) return;
				id = offer.event();
			}
			default -> {
			}
		}
		if (!host) {
			match.deny(player, "lockout.error.host_only");
			return;
		}
		switch (action.action()) {
			case "review_next" -> {
				// Pressed again while something suitable is looked for: then without waiting.
				if (searching >= 0) searching = Math.min(searching, match.runningTicks() - FORCE);
				else if (done) match.deny(player, "lockout.review.nothing_left");
				else next();
			}
			case "review_back" -> {
				if (before.isEmpty()) match.deny(player, "lockout.review.nothing_before");
				else {
					String last = before.pop();
					play(last);
					// The way back must not lead in circles.
					if (!before.isEmpty() && !before.peek().equals(last)) before.pop();
				}
			}
			case "review_again" -> {
				if (!current.isEmpty()) play(current);
			}
			case "review_play", "review_item" -> play(id);
			case "review_pause" -> paused = !paused;
			case "review_move" -> match.relocate();
			case "review_exit" -> {
				if (over && !gaveUp && !current.isEmpty()) desk.see(current);
				desk.save();
				match.leaveReview();
				return;
			}
			default -> {
				return;
			}
		}
		match.markDirty();
	}

	// ------------------------------------------------------------------ sync and storage

	void write(CompoundTag events) {
		CompoundTag tag = new CompoundTag();
		tag.putString("current", current);
		tag.putBoolean("over", over);
		tag.putBoolean("gave_up", gaveUp);
		tag.putBoolean("paused", paused);
		tag.putBoolean("done", done);
		tag.putBoolean("searching", searching >= 0);
		tag.putBoolean("back", !before.isEmpty());
		tag.putBoolean("moving", match.relocating());
		// Counts down by itself in the game of the players, unless something holds it.
		if (over && !done && searching < 0 && !current.isEmpty()) tag.putInt(holds() ? "held" : "due", holds() ? rest : match.runningTicks() + rest);
		tag.putInt("looked", desk.looked());
		if (done) tag.putInt("lonely", lonely());
		events.put("review", tag);
	}
}
