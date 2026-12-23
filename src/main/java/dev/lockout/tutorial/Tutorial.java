package dev.lockout.tutorial;

import dev.lockout.game.Match;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.clock.WorldClocks;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * The trailer before a round. The server plays the scenes in the valley and tells everybody which shot is running;
 * camera, voice and captions belong to the client.
 */
public final class Tutorial {
	/** If the valley is still not there after this time, the round starts without a trailer. */
	private static final int PATIENCE = 20 * 30;
	private final Match match;
	private final Landscape valley;
	private final Set<UUID> votes = new HashSet<>();
	private List<Shot> shots;
	private Film film;
	private Scenes scenes;
	private int waited;
	private int index;
	private int tick;

	public Tutorial(Match match, Landscape valley) {
		this.match = match;
		this.valley = valley;
		shots = Scripts.of(match.settings);
		valley.hold(true);
	}

	/** @return true when the trailer is over */
	public boolean tick() {
		if (film == null) {
			if (waited++ % 20 == 0) tell("wait", "");
			if (!valley.built() || !valley.loaded()) return waited > PATIENCE;
			valley.remember();
			film = new Film(match.server.overworld(), match.participants().stream().map(ServerPlayer::getGameProfile).toList(), match::effect);
			scenes = new Scenes(film, match.settings);
			match.online().forEach(this::place);
			index = -1;
			// A moment for the clients to receive the valley.
			tick = -30;
			return false;
		}
		if (tick < 0) {
			tick++;
			return false;
		}
		if (index < 0 || tick >= shots.get(index).ticks) {
			index++;
			tick = 0;
			valley.restore();
			weather(film.level, false);
			if (index >= shots.size()) return true;
			film.begin();
			tell("shot", shots.get(index).id);
			if (index == shots.size() - 1) match.prepareEarly();
		}
		film.t = tick;
		scenes.play(shots.get(index).id, tick);
		film.end();
		if (tick % 10 == 0) guard();
		tick++;
		return false;
	}

	/** Nobody drifts away and no uninvited monster walks into the picture. */
	private void guard() {
		for (ServerPlayer player : match.online()) if (player.level() != film.level || player.position().distanceTo(spot()) > 4) place(player);
		for (Entity e : film.level.getEntities((Entity) null, new AABB(Landscape.ORIGIN).inflate(70, 40, 70),
				e -> e instanceof Mob mob && !mob.isNoAi() && !(e instanceof EnderDragon))) e.discard();
	}

	private static Vec3 spot() {
		return Landscape.MIDDLE.add(0, 16, 0);
	}

	/** Players watch as spectators from the middle of the valley. Their own camera shows something else. */
	public void place(ServerPlayer player) {
		match.watch(player);
		Vec3 at = spot();
		player.teleportTo(match.server.overworld(), at.x, at.y, at.z, Set.of(), 180, 20, true);
		player.setDeltaMovement(Vec3.ZERO);
	}

	/** The host ends the trailer for everybody, otherwise more than half have to agree. */
	public boolean skip(ServerPlayer player, boolean host) {
		votes.add(player.getUUID());
		votes.removeIf(id -> match.online().stream().noneMatch(p -> p.getUUID().equals(id)));
		tell("votes", "");
		return host || votes.size() * 2 > match.online().size();
	}

	/** Leaves the valley clean, no matter in which moment the trailer ends. */
	public void stop() {
		if (film != null) {
			valley.restore();
			weather(film.level, false);
		}
		valley.hold(false);
		tell("end", "");
	}

	private void tell(String what, String shot) {
		CompoundTag tag = new CompoundTag();
		tag.putString("what", what);
		tag.putString("shot", shot);
		tag.putInt("votes", votes.size());
		tag.putInt("needed", match.online().size() / 2 + 1);
		match.effect("tutorial", tag);
	}

	static void time(ServerLevel level, int ticks) {
		MinecraftServer server = level.getServer();
		level.clockManager().setTotalTicks(server.registryAccess().lookupOrThrow(Registries.WORLD_CLOCK).getOrThrow(WorldClocks.OVERWORLD), ticks);
	}

	static void weather(ServerLevel level, boolean thunder) {
		level.getServer().setWeatherParameters(thunder ? 0 : 12000, thunder ? 12000 : 0, thunder, thunder);
		level.setRainLevel(thunder ? 1 : 0);
		level.setThunderLevel(thunder ? 1 : 0);
	}
}
