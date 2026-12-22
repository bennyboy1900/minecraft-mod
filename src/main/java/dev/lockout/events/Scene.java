package dev.lockout.events;

import dev.lockout.core.Settings;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;

import java.util.List;

/** The situation of the group, asked by the conditions of the events. */
public record Scene(List<ServerPlayer> players, Settings settings) {
	public boolean overworld() {
		return players.stream().allMatch(p -> p.level().dimension() == Level.OVERWORLD);
	}

	public boolean nether() {
		return players.stream().anyMatch(p -> p.level().dimension() == Level.NETHER);
	}

	public boolean end() {
		return players.stream().anyMatch(p -> p.level().dimension() == Level.END);
	}

	/** Everybody stands under the open sky of the overworld. */
	public boolean outside() {
		return overworld() && players.stream().allMatch(p -> p.level().canSeeSky(p.blockPosition().above()));
	}

	public boolean anyOutside() {
		return players.stream().anyMatch(p -> p.level().dimension() == Level.OVERWORLD && p.level().canSeeSky(p.blockPosition().above()));
	}

	public boolean underground() {
		return overworld() && players.stream().allMatch(p -> p.getY() < 50 && !p.level().canSeeSky(p.blockPosition().above()));
	}

	/** Nobody swims, flies, falls or rides. */
	public boolean grounded() {
		return players.stream().allMatch(p -> p.onGround() && !p.isPassenger() && !p.isInWater());
	}

	public boolean day() {
		return overworld() && players.getFirst().level().isBrightOutside();
	}

	public boolean night() {
		return overworld() && players.getFirst().level().isDarkOutside();
	}

	public boolean group() {
		return players.size() > 1;
	}

	public boolean sameLevel() {
		return players.stream().allMatch(p -> p.level() == players.getFirst().level());
	}

	public boolean close(double distance) {
		return group() && sameLevel() && players.stream().allMatch(p -> p.distanceTo(players.getFirst()) < distance);
	}

	/** Room above every head, for events that throw or grow people. */
	public boolean room(int height) {
		return players.stream().allMatch(p -> {
			BlockPos pos = p.blockPosition();
			for (int i = 1; i <= height; i++) if (!p.level().getBlockState(pos.above(i)).getCollisionShape(p.level(), pos.above(i)).isEmpty()) return false;
			return true;
		});
	}

	public boolean holding() {
		return players.stream().allMatch(p -> !p.getMainHandItem().isEmpty());
	}

	public boolean calm() {
		return settings.get("event_intensity").equals("calm");
	}
}
