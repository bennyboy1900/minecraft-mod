package dev.lockout.mole;

import dev.lockout.game.Match;
import dev.lockout.quiz.Tags;
import dev.lockout.tutorial.FilmSet;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.block.TrapDoorBlock;

import java.util.ArrayList;
import java.util.List;

/** The trailer of the mole is filmed in the town itself. */
public final class MoleSet extends FilmSet {
	/** One of the actors, for the doubles that play the crimes. */
	private record Role(int entity, String name, int color, boolean mole) {
	}

	private final Match match;
	private final Ground ground;
	private final List<Role> roles = new ArrayList<>();
	private final List<int[]> touched = new ArrayList<>();
	/** What the viewers take for the shift of tonight. */
	private CompoundTag story = new CompoundTag();
	private int clock;

	public MoleSet(Match match) {
		super(match.stage(), Town.ORIGIN, 0, 0);
		this.match = match;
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

	/** The whole town would be too much, so scenes say which blocks they touch. */
	@Override
	public void restore() {
		ground.sweep();
		for (int[] at : touched) ground.restore(at[0], at[1], at[2]);
		touched.clear();
		roles.clear();
		story = Tags.of("phase", "film", "since", clock);
		match.markDirty();
	}

	/** A scene is going to change this block. */
	public void touch(int x, int y, int z) {
		touched.add(new int[] {x, y, z});
	}

	/** Every actor who appears in the story, in the order of their numbers. */
	public void cast(int entity, String name, int color, boolean mole) {
		roles.add(new Role(entity, name, color, mole));
		match.markDirty();
	}

	/** Changes something in the story. Times count from now. */
	public void tell(Object... pairs) {
		for (int i = 0; i < pairs.length; i += 2) {
			if (pairs[i].equals("phase")) story.putInt("since", clock);
			if (pairs[i + 1] instanceof CompoundTag tag) {
				if (tag.contains("until")) tag.putInt("until", clock + tag.getIntOr("until", 0));
				tag.putInt("since", clock);
				story.put((String) pairs[i], tag);
			} else Tags.put(story, (String) pairs[i], pairs[i + 1]);
		}
		match.markDirty();
	}

	/** The trapdoor in the round table. */
	public void trap(boolean open) {
		for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) {
			var at = Town.pos(Town.TABLE[0] + x, -1, Town.TABLE[2] + z);
			var state = level.getBlockState(at);
			if (!(state.getBlock() instanceof TrapDoorBlock)) continue;
			touch(Town.TABLE[0] + x, -1, Town.TABLE[2] + z);
			level.setBlock(at, state.setValue(TrapDoorBlock.OPEN, open), Ground.FLAGS);
		}
		var at = Town.vec(Town.TABLE);
		level.playSound(null, at.x, at.y, at.z, SoundEvents.IRON_TRAPDOOR_OPEN, net.minecraft.sounds.SoundSource.PLAYERS, 2, 0.6F);
	}

	@Override
	public void tick() {
		clock++;
	}

	@Override
	public void write(CompoundTag tag, ServerPlayer viewer) {
		if (!ground.ready()) {
			tag.putFloat("built", ground.progress());
			return;
		}
		CompoundTag t = story.copy();
		List<CompoundTag> people = new ArrayList<>();
		for (Role r : roles) people.add(Tags.of("name", r.name, "color", r.color, "entity", r.entity, "bot", true, "alive", true, "mole", r.mole));
		Tags.put(Tags.put(t, "people", people), "now", clock);
		tag.put("mole", t);
	}
}
