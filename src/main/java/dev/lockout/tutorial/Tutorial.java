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
import java.util.stream.Collectors;

/**
 * The trailer before a round. The server plays the scenes on a film set and tells everybody which shot is running;
 * camera, voice and captions belong to the client.
 */
public final class Tutorial {
	private final Match match;
	private final FilmSet set;
	private final Set<UUID> votes = new HashSet<>();
	private List<Shot> shots;
	private Film film;
	private Scenes scenes;
	private int waited;
	private int index;
	private int tick;
	private int needed;

	public Tutorial(Match match, FilmSet set) {
		this.match = match;
		this.set = set;
		shots = Scripts.of(match.settings);
		set.hold(true);
	}

	/** @return true when the trailer is over */
	public boolean tick() {
		if (agreed()) return true;
		if (film == null) {
			if (waited++ % 20 == 0) tell("wait", "");
			if (!set.ready()) return waited > set.patience();
			set.remember();
			film = new Film(set, match.participants().stream().map(ServerPlayer::getGameProfile).toList(), match::effect);
			scenes = new Scenes(film, match.settings, set.show());
			match.online().forEach(this::place);
			index = -1;
			// A moment for the clients to receive the place.
			tick = -30;
			return false;
		}
		if (tick < 0) {
			tick++;
			set.tick();
			return false;
		}
		if (index < 0 || tick >= shots.get(index).ticks) {
			index++;
			tick = 0;
			set.restore();
			weather(film.level, false);
			if (index >= shots.size()) return true;
			film.begin();
			tell("shot", shots.get(index).id);
			if (index == shots.size() - 1) match.prepareEarly();
		}
		film.t = tick;
		scenes.play(shots.get(index).id, tick);
		film.end();
		set.tick();
		if (tick % 10 == 0) guard();
		tick++;
		return false;
	}

	/** Nobody drifts away and no uninvited monster walks into the picture. */
	private void guard() {
		for (ServerPlayer player : match.online()) if (player.level() != film.level || player.position().distanceTo(spot()) > 4) place(player);
		for (Entity e : film.level.getEntities((Entity) null, new AABB(set.origin()).inflate(70, 40, 70),
				e -> e instanceof Mob mob && !mob.isNoAi() && !(e instanceof EnderDragon))) e.discard();
	}

	private Vec3 spot() {
		return Vec3.atBottomCenterOf(set.origin()).add(0, 16, 0);
	}

	/** Players watch as spectators from the middle of the set. Their own camera shows something else. */
	public void place(ServerPlayer player) {
		match.watch(player);
		Vec3 at = spot();
		player.teleportTo(set.level(), at.x, at.y, at.z, Set.of(), 180, 20, true);
		player.setDeltaMovement(Vec3.ZERO);
		set.arrived(player);
	}

	/** One vote to skip. Nobody can end the trailer alone, not even the host. */
	public void vote(ServerPlayer player) {
		if (match.participants().contains(player) && votes.add(player.getUUID())) tell("votes", "");
	}

	/** Everybody who takes part has to agree. Whoever leaves is not waited for. */
	private boolean agreed() {
		Set<UUID> players = match.participants().stream().map(ServerPlayer::getUUID).collect(Collectors.toSet());
		if (votes.retainAll(players) | needed != players.size()) {
			needed = players.size();
			tell("votes", "");
		}
		return needed > 0 && votes.size() >= needed;
	}

	/** Leaves the set clean, no matter in which moment the trailer ends. */
	public void stop() {
		if (film != null) {
			set.restore();
			weather(film.level, false);
		}
		set.hold(false);
		tell("end", "");
	}

	public void write(CompoundTag tag, ServerPlayer viewer) {
		set.write(tag, viewer);
	}

	private void tell(String what, String shot) {
		CompoundTag tag = new CompoundTag();
		tag.putString("what", what);
		tag.putString("shot", shot);
		tag.putInt("votes", votes.size());
		tag.putInt("needed", needed);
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
