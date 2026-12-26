package dev.lockout.mole;

import dev.lockout.core.Settings;
import dev.lockout.quiz.Tags;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.NoteBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Everything moles can break, and how the others mend it. Only one big thing is broken at a time, doors do not count. */
final class Sabotage {
	/** How long a shut relief valve stays shut. */
	private static final int HOLD = 20 * 16, DOORS = 20 * 12, MASKS = 20 * 30;

	private final MoleMode mode;
	private final ServerLevel level;
	/** What is broken, or "". */
	private String active = "";
	private int since, until;
	int readyAt, doorsAt;
	private final boolean[] on = new boolean[5];
	private final int[] held = new int[2];
	private int note, wanted, cave;
	private final List<BlockPos> rubble = new ArrayList<>();
	private int pile;
	private final Map<Town.Room, Integer> shut = new HashMap<>();

	Sabotage(MoleMode mode) {
		this.mode = mode;
		level = mode.level();
		readyAt = mode.now() + 20 * 15;
		doorsAt = mode.now() + 20 * 15;
	}

	boolean is(String id) {
		return active.equals(id);
	}

	boolean critical() {
		return is("boiler") || is("gas");
	}

	private int pause() {
		return mode.setting("mo_sab_wait") * 20;
	}

	/** @param room only for the doors */
	boolean start(String id, String room) {
		int now = mode.now();
		if (!Settings.MOLE_SABOTAGES.contains(id) || !mode.on("mo_s_" + id)) return false;
		if (id.equals("doors")) return doors(room);
		if (now < readyAt || !active.isEmpty()) return false;
		active = id;
		since = now;
		until = -1;
		switch (id) {
			case "lights" -> {
				for (int i = 0; i < on.length; i++) on[i] = mode.random.nextBoolean();
				int one = mode.random.nextInt(on.length);
				on[one] = false;
				on[(one + 2) % on.length] = false;
				switches();
				mode.sound(SoundEvents.BEACON_DEACTIVATE, 0.8F, 0.7F);
			}
			case "boiler" -> {
				until = now + 20 * 60;
				held[0] = held[1] = 0;
			}
			case "gas" -> {
				until = now + 20 * 60;
				held[0] = held[1] = 0;
			}
			case "radio" -> {
				note = mode.random.nextInt(25);
				wanted = (note + 3 + mode.random.nextInt(5)) % 25;
				tune();
				mode.sound(SoundEvents.ILLUSIONER_PREPARE_BLINDNESS, 0.6F, 1.6F);
			}
			case "rocks" -> fall();
			case "masks" -> {
				until = now + MASKS;
				masks(true);
				mode.sound(SoundEvents.ILLUSIONER_CAST_SPELL, 0.9F, 0.7F);
			}
			default -> {
			}
		}
		mode.effect("sabotage", "id", id);
		mode.dirty();
		return true;
	}

	/** Everybody in the same grey clothes. Faces and names are up to the clients. */
	private void masks(boolean worn) {
		for (Miner m : mode.miners) {
			if (m.masked == worn) continue;
			m.masked = worn;
			if (!m.here()) continue;
			m.dress();
			if (m.net < 0 && m.shadowUntil == 0) mode.puff(m.body().position());
		}
	}

	private boolean doors(String id) {
		Town.Room room = Town.room(id);
		if (mode.now() < doorsAt || room == null || room.doors().isEmpty() || shut.containsKey(room)) return false;
		shut.put(room, mode.now() + DOORS);
		doorsAt = mode.now() + pause();
		gate(room, true);
		mode.dirty();
		return true;
	}

	private void gate(Town.Room room, boolean closed) {
		int floor = room.deep() ? Town.DEEP : 0;
		for (int[] d : room.doors()) for (int x = d[0]; x <= d[2]; x++) for (int z = d[1]; z <= d[3]; z++) for (int y = floor; y < floor + 4; y++) {
			BlockPos at = Town.pos(x, y, z);
			if (!mode.ground.original(at).isAir()) continue;
			boolean across = d[0] != d[2];
			BlockState bars = Blocks.IRON_BARS.defaultBlockState();
			bars = across ? bars.setValue(net.minecraft.world.level.block.CrossCollisionBlock.EAST, true).setValue(net.minecraft.world.level.block.CrossCollisionBlock.WEST, true)
					: bars.setValue(net.minecraft.world.level.block.CrossCollisionBlock.NORTH, true).setValue(net.minecraft.world.level.block.CrossCollisionBlock.SOUTH, true);
			level.setBlock(at, closed ? bars : Blocks.AIR.defaultBlockState(), Ground.FLAGS);
		}
		for (int[] d : room.doors()) mode.sound(Town.vec(d[0], floor + 1, d[1]), closed ? SoundEvents.IRON_DOOR_CLOSE : SoundEvents.IRON_DOOR_OPEN, 1.6F, 0.6F);
	}

	private void fall() {
		cave = mode.random.nextInt(Town.CAVE_INS.length);
		int[] at = Town.CAVE_INS[cave];
		for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++) for (int y = 0; y < 4; y++) {
			if (Math.hypot(x, z) > 3.4 - y * 0.35) continue;
			BlockPos pos = Town.pos(at[0] + x, Town.DEEP + y, at[1] + z);
			if (!level.getBlockState(pos).isAir() || !level.getEntities((net.minecraft.world.entity.Entity) null, new net.minecraft.world.phys.AABB(pos)).isEmpty()) continue;
			level.setBlock(pos, (mode.random.nextInt(3) == 0 ? Blocks.TUFF : Blocks.COBBLED_DEEPSLATE).defaultBlockState(), Ground.FLAGS);
			rubble.add(pos);
		}
		pile = rubble.size();
		until = mode.now() + 20 * 75;
		Vec3 middle = Town.vec(at[0], Town.DEEP + 1, at[1]);
		mode.sound(middle, SoundEvents.GENERIC_EXPLODE.value(), 4, 0.5F);
		level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, middle.x, middle.y, middle.z, 60, 2.4, 1.2, 2.4, 0.02);
	}

	boolean rubble(BlockPos pos) {
		return rubble.contains(pos);
	}

	/** A pile is loose: whoever pulls out one stone brings down those around it. */
	void dug(BlockPos pos) {
		if (!rubble.remove(pos)) return;
		for (BlockPos near : BlockPos.betweenClosed(pos.offset(-1, -1, -1), pos.offset(1, 1, 1))) {
			if (near.distManhattan(pos) > 2 || !rubble.remove(near)) continue;
			level.levelEvent(net.minecraft.world.level.block.LevelEvent.PARTICLES_AND_SOUND_DESTROY_BLOCK, near, net.minecraft.world.level.block.Block.getId(level.getBlockState(near)));
			level.setBlock(near, Blocks.AIR.defaultBlockState(), Ground.FLAGS);
		}
		if (is("rocks") && rubble.size() * 2 <= pile) solved(null);
	}

	private void switches() {
		for (int i = 0; i < on.length; i++) {
			lever(Town.SWITCHES[i], on[i]);
			BlockPos lamp = Town.pos(Town.SWITCHES[i][0], 2, 6);
			BlockState state = level.getBlockState(lamp);
			var lit = net.minecraft.world.level.block.state.properties.BlockStateProperties.LIT;
			if (state.hasProperty(lit)) level.setBlock(lamp, state.setValue(lit, on[i]), Ground.FLAGS);
		}
	}

	private void lever(int[] at, boolean powered) {
		BlockPos pos = Town.pos(at);
		BlockState state = level.getBlockState(pos);
		if (state.hasProperty(LeverBlock.POWERED)) level.setBlock(pos, state.setValue(LeverBlock.POWERED, powered), Ground.FLAGS);
	}

	private void tune() {
		BlockPos pos = Town.pos(Town.RADIO);
		BlockState state = level.getBlockState(pos);
		if (state.hasProperty(NoteBlock.NOTE)) level.setBlock(pos, state.setValue(NoteBlock.NOTE, note), Ground.FLAGS);
	}

	/** @return true when the click belonged to something broken */
	boolean use(Miner m, BlockPos pos) {
		int now = mode.now();
		switch (active) {
			case "lights" -> {
				for (int i = 0; i < on.length; i++) if (pos.equals(Town.pos(Town.SWITCHES[i])) || pos.equals(Town.pos(Town.SWITCHES[i][0], 2, 6))) {
					flip(m, i);
					return true;
				}
			}
			case "boiler", "gas" -> {
				int[][] places = is("boiler") ? Town.RELIEF : Town.FANS;
				for (int i = 0; i < 2; i++) if (pos.distManhattan(Town.pos(places[i])) <= 1) {
					hold(m, i);
					return true;
				}
			}
			case "radio" -> {
				if (!pos.equals(Town.pos(Town.RADIO))) return false;
				turn(m);
				return true;
			}
			default -> {
			}
		}
		return false;
	}

	private void flip(Miner m, int i) {
		on[i] = !on[i];
		switches();
		mode.sound(Town.vec(Town.SWITCHES[i]), SoundEvents.LEVER_CLICK, 1, on[i] ? 1.1F : 0.7F);
		boolean all = true;
		for (boolean b : on) all &= b;
		if (all) solved(m);
		mode.dirty();
	}

	private void hold(Miner m, int i) {
		int[][] places = is("boiler") ? Town.RELIEF : Town.FANS;
		// The valve jumps open again after a while, a fan goes on turning.
		held[i] = is("boiler") ? mode.now() + HOLD : Integer.MAX_VALUE;
		lever(places[i], true);
		Vec3 at = Town.vec(places[i]);
		mode.sound(at, SoundEvents.LEVER_CLICK, 1.2F, 0.6F);
		mode.sound(at, is("boiler") ? SoundEvents.FIRE_EXTINGUISH : SoundEvents.BREEZE_IDLE_GROUND, 1.2F, 0.8F);
		level.sendParticles(ParticleTypes.CLOUD, at.x, at.y + 0.5, at.z, 25, 0.4, 0.4, 0.4, 0.1);
		if (held[0] > mode.now() && held[1] > mode.now()) solved(m);
		mode.dirty();
	}

	private void turn(Miner m) {
		note = (note + 1) % 25;
		tune();
		mode.sound(Town.vec(Town.RADIO), SoundEvents.NOTE_BLOCK_BIT.value(), 1.4F, NoteBlock.getPitchFromNote(note));
		if (note == wanted) solved(m);
		mode.dirty();
	}

	/** An apprentice that has arrived at one of the places. */
	void help(Miner m, int place) {
		switch (active) {
			case "lights" -> {
				for (int i = 0; i < on.length; i++) if (!on[i]) {
					flip(m, i);
					return;
				}
			}
			case "boiler", "gas" -> hold(m, place);
			case "radio" -> turn(m);
			default -> {
			}
		}
	}

	/** Where help is needed, in the numbers of the town. */
	List<int[]> places() {
		return switch (active) {
			case "lights" -> List.of(Town.SWITCHES[2]);
			case "boiler" -> open(Town.RELIEF);
			case "gas" -> open(Town.FANS);
			case "radio" -> List.of(Town.RADIO);
			case "rocks" -> List.of(new int[] {Town.CAVE_INS[cave][0], Town.DEEP, Town.CAVE_INS[cave][1]});
			default -> List.of();
		};
	}

	private List<int[]> open(int[][] both) {
		List<int[]> list = new ArrayList<>();
		for (int i = 0; i < 2; i++) if (held[i] <= mode.now()) list.add(both[i]);
		return list;
	}

	private void solved(Miner m) {
		if (active.isEmpty()) return;
		String was = active;
		clear();
		mode.effect("solved", "id", was, "who", m == null ? -1 : m.index);
		readyAt = mode.now() + pause();
	}

	/** Everything in order again, also when a meeting is called. */
	void clear() {
		if (is("lights")) {
			java.util.Arrays.fill(on, true);
			switches();
		}
		masks(false);
		for (int[][] both : new int[][][] {Town.RELIEF, Town.FANS}) for (int[] at : both) lever(at, false);
		for (BlockPos pos : rubble) level.setBlock(pos, Blocks.AIR.defaultBlockState(), Ground.FLAGS);
		rubble.clear();
		active = "";
		mode.dirty();
	}

	void openDoors() {
		shut.keySet().forEach(r -> gate(r, false));
		shut.clear();
	}

	/** After a meeting nobody can start with the next one right away. */
	void rest() {
		readyAt = Math.max(readyAt, mode.now() + pause() / 2 + 100);
		doorsAt = Math.max(doorsAt, mode.now() + 200);
	}

	void tick() {
		int now = mode.now();
		shut.entrySet().removeIf(e -> {
			if (now < e.getValue()) return false;
			gate(e.getKey(), false);
			mode.dirty();
			return true;
		});
		if (active.isEmpty()) return;
		if (is("boiler")) {
			for (int i = 0; i < 2; i++) if (held[i] != 0 && held[i] <= now) {
				held[i] = 0;
				lever(Town.RELIEF[i], false);
				mode.sound(Town.vec(Town.RELIEF[i]), SoundEvents.IRON_DOOR_CLOSE, 1, 0.6F);
				mode.dirty();
			}
			if (now % 4 == 0) {
				Vec3 at = Town.vec(41 + mode.random.nextInt(5), 6.4, -8 + mode.random.nextInt(11));
				level.sendParticles(ParticleTypes.CLOUD, at.x, at.y, at.z, 6, 0.2, 0.1, 0.2, 0.12);
			}
		}
		if (is("gas") && now % 5 == 0) for (Miner m : mode.miners) if (m.player != null && Town.local(m.player.position()).y < -6) {
			Vec3 at = m.player.position();
			level.sendParticles(ParticleTypes.ITEM_SLIME, at.x, at.y + 1.2, at.z, 10, 4, 1.4, 4, 0);
		}
		if (critical() && now >= until) {
			boolean boiler = is("boiler");
			mode.over("mole", boiler ? "boiler" : "gas");
			return;
		}
		if ((is("rocks") || is("masks")) && now >= until) solved(null);
	}

	CompoundTag write(boolean mole) {
		List<String> doors = new ArrayList<>();
		shut.forEach((r, t) -> doors.add(r.id()));
		CompoundTag tag = Tags.of("id", active, "since", since, "until", until, "doors", doors);
		if (mole) Tags.put(Tags.put(tag, "ready", readyAt), "doorsReady", doorsAt);
		if (!active.isEmpty()) Tags.put(tag, "at", places());
		if (is("lights")) {
			int[] lamps = new int[on.length];
			for (int i = 0; i < lamps.length; i++) lamps[i] = on[i] ? 1 : 0;
			tag.putIntArray("lamps", lamps);
		}
		if (is("radio")) Tags.put(Tags.put(tag, "note", note), "wanted", wanted);
		return tag;
	}
}
