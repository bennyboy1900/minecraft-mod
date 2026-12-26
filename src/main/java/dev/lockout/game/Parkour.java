package dev.lockout.game;

import dev.lockout.Sounds;
import dev.lockout.core.Course;
import dev.lockout.core.GameState;
import dev.lockout.world.Stage;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Clock, checkpoints and best times of the parkour above the lobby. */
final class Parkour {
	private static final int KEPT = 3;

	private static final class Run {
		/** Last pad that counts, 0 is the start. */
		int reached;
		int ticks;
		/** Runs since the first jump off the start and goes on through every fall. */
		boolean going;
		/** The clock is only shown to those who are on their way, not to somebody who went on to the settings. */
		boolean climbing;
		boolean sneaked;
	}

	private record Best(UUID id, String name, int ticks) {
	}

	private final Match match;
	private final Map<UUID, Run> runs = new HashMap<>();
	private final List<Best> best = new ArrayList<>();

	Parkour(Match match) {
		this.match = match;
	}

	void tick() {
		if (match.state() != GameState.LOBBY) {
			runs.clear();
			return;
		}
		List<ServerPlayer> players = match.online();
		runs.keySet().removeIf(id -> players.stream().noneMatch(p -> p.getUUID().equals(id)));
		for (ServerPlayer player : players) if (player.level() == match.stage()) tick(player, runs.computeIfAbsent(player.getUUID(), id -> new Run()));
	}

	private void tick(ServerPlayer player, Run run) {
		if (run.going) run.ticks++;
		Vec3 at = player.position().subtract(Vec3.atLowerCornerOf(Stage.LOBBY));
		int step = standsOn(player, at);
		boolean sneaks = player.isShiftKeyDown();
		if (step == 0) {
			run.climbing = false;
			if (run.reached > 0) {
				player.sendOverlayMessage(Component.translatable("lockout.parkour.resume", run.reached).withColor(0xFFCF4A));
				if (sneaks && !run.sneaked) resume(player, run);
			} else player.sendOverlayMessage(Component.translatable("lockout.parkour.ready").withColor(0x7FE03A));
		} else if (step > 0) {
			Course.Step on = Course.STEPS.get(step);
			if (step == 1 && !run.climbing) begin(run);
			// Only those who came up on foot: no pad counts before the one below it.
			if (run.going) run.climbing = true;
			if (run.going && on.shape() == Course.Shape.PAD && on.stage() == run.reached + 1) reach(player, run, on);
		} else if (player.onGround()) {
			run.climbing = false;
		}
		run.sneaked = sneaks;
		if (run.climbing) player.sendOverlayMessage(Component.translatable("lockout.parkour.clock", time(run.ticks)).withColor(0xF1F1EC));
	}

	/** Number of the step under the feet, or -1. */
	private static int standsOn(ServerPlayer player, Vec3 at) {
		if (!player.onGround()) return -1;
		for (int i = 0; i < Course.STEPS.size(); i++) if (Course.STEPS.get(i).carries(at.x, at.y, at.z)) return i;
		return -1;
	}

	private static void begin(Run run) {
		run.reached = 0;
		run.ticks = 0;
		run.going = true;
	}

	private void reach(ServerPlayer player, Run run, Course.Step pad) {
		run.reached = pad.stage();
		Vec3 at = feet(pad);
		if (pad.stage() < Course.STAGES) {
			player.sendSystemMessage(Component.translatable("lockout.parkour.checkpoint", pad.stage(), time(run.ticks), Component.translatable("lockout.parkour.stage." + (pad.stage() + 1))).withColor(0x7FE03A));
			match.sound(player, Sounds.CLAIM, 0.7F, 0.9F + 0.1F * pad.stage());
			match.stage().sendParticles(ParticleTypes.HAPPY_VILLAGER, at.x, at.y + 0.6, at.z, 40, 1.4, 0.5, 1.4, 0);
			return;
		}
		String name = player.getGameProfile().name();
		boolean first = best.isEmpty() || run.ticks < best.getFirst().ticks;
		match.online().forEach(p -> p.sendSystemMessage(Component.translatable(first ? "lockout.parkour.record" : "lockout.parkour.done", name, time(run.ticks)).withColor(0xFFCF4A)));
		match.sound(player, Sounds.VICTORY, 0.8F, 1);
		for (int i = 0; i < 8; i++) {
			double angle = i * Math.PI / 4;
			match.stage().sendParticles(ParticleTypes.FIREWORK, true, true, at.x + Math.sin(angle) * 4, at.y + 1.5, at.z + Math.cos(angle) * 4, 60, 0.2, 0.2, 0.2, 0.25);
		}
		match.stage().sendParticles(ParticleTypes.TOTEM_OF_UNDYING, true, true, at.x, at.y + 2, at.z, 120, 0.6, 0.6, 0.6, 0.5);
		remember(new Best(player.getUUID(), name, run.ticks));
		run.going = run.climbing = false;
		run.reached = 0;
	}

	/** Everybody is on the list once, with the best time. */
	private void remember(Best time) {
		if (best.stream().anyMatch(b -> b.id.equals(time.id) && b.ticks <= time.ticks)) return;
		best.removeIf(b -> b.id.equals(time.id));
		best.add(time);
		best.sort(Comparator.comparingInt(Best::ticks));
		while (best.size() > KEPT) best.removeLast();
		match.markDirty();
	}

	private void resume(ServerPlayer player, Run run) {
		Vec3 at = feet(Course.PADS.get(run.reached));
		Course.Step next = Course.STEPS.get(Course.STEPS.indexOf(Course.PADS.get(run.reached)) + 1);
		Course.Step pad = Course.PADS.get(run.reached);
		float yaw = (float) Math.toDegrees(Math.atan2(pad.cx() - next.cx(), next.cz() - pad.cz()));
		player.teleportTo(match.stage(), at.x, at.y, at.z, Set.of(), yaw, 0, true);
		player.setDeltaMovement(Vec3.ZERO);
		run.climbing = true;
		match.sound(player, Sounds.READY, 0.7F, 1.2F);
	}

	private static Vec3 feet(Course.Step step) {
		return Vec3.atLowerCornerOf(Stage.LOBBY).add(step.cx(), step.top(), step.cz());
	}

	static String time(int ticks) {
		return String.format(java.util.Locale.ROOT, "%d:%02d.%d", ticks / 1200, ticks / 20 % 60, ticks % 20 / 2);
	}

	ListTag save() {
		ListTag list = new ListTag();
		for (Best b : best) {
			CompoundTag tag = new CompoundTag();
			tag.putIntArray("id", UUIDUtil.uuidToIntArray(b.id));
			tag.putString("name", b.name);
			tag.putInt("ticks", b.ticks);
			tag.putString("time", time(b.ticks));
			list.add(tag);
		}
		return list;
	}

	void load(ListTag list) {
		best.clear();
		for (var entry : list) {
			CompoundTag tag = (CompoundTag) entry;
			best.add(new Best(UUIDUtil.uuidFromIntArray(tag.getIntArray("id").orElse(new int[4])), tag.getStringOr("name", "?"), tag.getIntOr("ticks", 0)));
		}
	}
}
