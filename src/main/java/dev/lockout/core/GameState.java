package dev.lockout.core;

import java.util.EnumSet;
import java.util.Set;

/** Explicit match state machine. The server never moves between two states that are not linked here. */
public enum GameState {
	LOBBY,
	/** The trailer that explains the mode, before the round itself begins. */
	TUTORIAL,
	BOARD_GENERATION,
	BOARD_PREVIEW,
	AUCTION_INTRO,
	AUCTION_REVEAL,
	AUCTION_BIDDING,
	AUCTION_RESULT,
	LOADOUT_RECAP,
	WORLD_PREPARATION,
	COUNTDOWN,
	RUNNING,
	SUDDEN_DEATH,
	FINISHED,
	CEREMONY,
	RESET;

	public Set<GameState> next() {
		return switch (this) {
			case LOBBY -> EnumSet.of(TUTORIAL, BOARD_GENERATION, WORLD_PREPARATION);
			case TUTORIAL -> EnumSet.of(BOARD_GENERATION, WORLD_PREPARATION, RESET);
			case BOARD_GENERATION -> EnumSet.of(BOARD_PREVIEW, AUCTION_INTRO, RESET);
			case BOARD_PREVIEW -> EnumSet.of(WORLD_PREPARATION, RESET);
			case AUCTION_INTRO -> EnumSet.of(AUCTION_REVEAL, RESET);
			case AUCTION_REVEAL -> EnumSet.of(AUCTION_BIDDING, RESET);
			case AUCTION_BIDDING -> EnumSet.of(AUCTION_RESULT, RESET);
			case AUCTION_RESULT -> EnumSet.of(AUCTION_REVEAL, LOADOUT_RECAP, RESET);
			case LOADOUT_RECAP -> EnumSet.of(BOARD_PREVIEW, WORLD_PREPARATION, RESET);
			case WORLD_PREPARATION -> EnumSet.of(COUNTDOWN, RESET);
			case COUNTDOWN -> EnumSet.of(RUNNING, RESET);
			case RUNNING -> EnumSet.of(SUDDEN_DEATH, FINISHED, RESET);
			case SUDDEN_DEATH -> EnumSet.of(FINISHED, RESET);
			case FINISHED -> EnumSet.of(CEREMONY, RESET);
			case CEREMONY -> EnumSet.of(RESET);
			case RESET -> EnumSet.of(LOBBY);
		};
	}

	public boolean canMoveTo(GameState target) {
		return next().contains(target);
	}

	public boolean isAuction() {
		return this == AUCTION_INTRO || this == AUCTION_REVEAL || this == AUCTION_BIDDING || this == AUCTION_RESULT;
	}

	/** Objectives, abilities, random events and statistics only count in these states. */
	public boolean isPlaying() {
		return this == RUNNING || this == SUDDEN_DEATH;
	}

	/** A round is on its way or running, so changed settings can still matter to it. */
	public boolean takesChanges() {
		return this != LOBBY && this != TUTORIAL && this != FINISHED && this != CEREMONY && this != RESET;
	}

	/** Players are protected and cannot touch the world. */
	public boolean isStaged() {
		return !isPlaying() && this != COUNTDOWN;
	}
}
