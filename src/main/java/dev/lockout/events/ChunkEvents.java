package dev.lockout.events;

import dev.lockout.world.Chunks;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Events that treat the world like a puzzle of chunks. */
final class ChunkEvents {
	private ChunkEvents() {
	}

	static boolean possible(Scene s) {
		return !s.end() && s.players().stream().noneMatch(p -> Chunks.precious(p.level().getChunk(p.chunkPosition().x(), p.chunkPosition().z())));
	}

	private static CompoundTag tag(ChunkPos pos) {
		CompoundTag tag = new CompoundTag();
		tag.putInt("x", pos.x());
		tag.putInt("z", pos.z());
		return tag;
	}

	/** Red walls show what will be gone. */
	static final class Delete extends Run {
		private final Map<ChunkPos, ServerLevel> doomed = new LinkedHashMap<>();

		@Override
		protected void warn(int left) {
			if (doomed.isEmpty()) {
				ListTag list = new ListTag();
				each(p -> {
					if (doomed.put(p.chunkPosition(), p.level()) == null) list.add(tag(p.chunkPosition()));
				});
				data.put("chunks", list);
				match.markDirty();
			}
			if (left % (left < 100 ? 10 : 20) == 0) each(p -> sound(p, SoundEvents.NOTE_BLOCK_BIT.value(), 1.2F, left < 100 ? 1.6F : 1));
		}

		@Override
		protected void start() {
			doomed.forEach((pos, level) -> {
				Vec3 middle = new Vec3(pos.getMinBlockX() + 8, 0, pos.getMinBlockZ() + 8);
				Chunks.erase(level, pos);
				for (ServerPlayer p : players()) {
					if (p.level() != level || p.position().multiply(1, 0, 1).distanceTo(middle) > 64) continue;
					sound(p, SoundEvents.WITHER_BREAK_BLOCK, 1.4F, 0.5F);
					show(p, "strike", at(p.position()));
				}
				for (int y = -50; y < 120; y += 6) farParticles(level, ParticleTypes.REVERSE_PORTAL, middle.add(0, y, 0), 24, 4, 0.1);
			});
			data.remove("chunks");
		}
	}

	/** Three by three chunks change places, with everything and everybody in them. */
	static final class Shuffle extends Run {
		private void shuffle() {
			List<ChunkPos> done = new ArrayList<>();
			for (ServerPlayer p : players()) {
				ChunkPos middle = p.chunkPosition();
				List<ChunkPos> from = new ArrayList<>();
				for (int x = -1; x <= 1; x++) {
					for (int z = -1; z <= 1; z++) {
						ChunkPos pos = new ChunkPos(middle.x() + x, middle.z() + z);
						if (done.contains(pos) || !p.level().hasChunk(pos.x(), pos.z()) || Chunks.precious(p.level().getChunk(pos.x(), pos.z()))) continue;
						from.add(pos);
					}
				}
				done.addAll(from);
				if (from.size() < 2) continue;
				// A ring of random order, so that no chunk stays where it was.
				for (int i = from.size() - 1; i > 0; i--) java.util.Collections.swap(from, i, random.nextInt(i + 1));
				List<ChunkPos> to = new ArrayList<>(from);
				java.util.Collections.rotate(to, 1);
				Chunks.move(p.level(), from, to);
			}
			each(p -> {
				p.fallDistance = 0;
				softLanding(p, 100);
				sound(p, SoundEvents.PISTON_CONTRACT, 1.5F, 0.5F);
				sound(p, SoundEvents.GENERIC_EXPLODE.value(), 0.6F, 0.6F);
				show(p, "shake", new CompoundTag());
			});
		}

		@Override
		protected void tick() {
			int phase = time % 400;
			if (phase < 60 && phase % 20 == 0) each(p -> sound(p, SoundEvents.PISTON_EXTEND, 1, 0.6F + phase / 100F));
			if (phase == 60) shuffle();
		}
	}
}
