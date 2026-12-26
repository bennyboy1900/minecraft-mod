package dev.lockout.mole;

import dev.lockout.game.Match;
import dev.lockout.tutorial.FilmSet;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;

/** The trailer of the mole is filmed in the town itself. */
public final class MoleSet extends FilmSet {
	private final Ground ground;
	private boolean used;

	public MoleSet(Match match) {
		super(match.stage(), Town.ORIGIN, 0, 0);
		ground = match.town;
	}

	public Ground town() {
		return ground;
	}

	@Override
	public boolean ready() {
		ground.open();
		return ground.ready();
	}

	@Override
	public double ground(int x, int z) {
		return 0;
	}

	@Override
	public void hold(boolean on) {
		if (on) ground.open();
		else {
			ground.repair();
			ground.leave();
		}
	}

	@Override
	public void remember() {
	}

	/** Scenes put back what they change, only the actors have to go. */
	@Override
	public void restore() {
		ground.sweep();
	}

	@Override
	public void write(CompoundTag tag, ServerPlayer viewer) {
		if (!ground.ready()) tag.putFloat("built", ground.progress());
	}
}
