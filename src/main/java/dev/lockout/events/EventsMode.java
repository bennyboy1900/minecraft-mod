package dev.lockout.events;

import dev.lockout.core.GameState;
import dev.lockout.game.Match;
import dev.lockout.game.Mode;

public final class EventsMode extends Mode {
	public EventsMode(Match match) {
		super(match);
	}

	public static java.util.Collection<String> ids() {
		return java.util.List.of();
	}

	public boolean trigger(String id) {
		return false;
	}

	@Override
	public void begin() {
		match.prepareWorld();
		match.go(GameState.WORLD_PREPARATION, -1);
	}
}
