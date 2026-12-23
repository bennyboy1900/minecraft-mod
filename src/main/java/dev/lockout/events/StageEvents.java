package dev.lockout.events;

import dev.lockout.events.Catalog.Group;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.*;
import net.minecraft.nbt.*;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.stats.*;
import net.minecraft.tags.*;
import net.minecraft.world.damagesource.*;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.entity.item.*;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.phys.*;

import java.util.*;

/** The biggest shows. All of them can kill, and all of them can be beaten. */
final class StageEvents {
	private StageEvents() {
	}

	static List<EventDef> list() {
		Group g = new Group("special");
		g.add("falling_moon", "clock", "bad", 8, 50, 1, "sky place push gravity", s -> s.outside() && s.grounded() && s.sameLevel(), FallingMoon::new);
		g.add("ghost_train", "rail", "bad", 6, 34, 1.1, "place push", s -> s.grounded() && s.sameLevel(), GhostTrain::new);
		return g.list;
	}

	static List<EventDef> world() {
		Group g = new Group("world");
		// Its name is a question mark, and nobody is told more than that.
		g.add("orbital", "structure_void", "bad", 5, 8, 0.9, "sky place blocks push", s -> s.outside(), Orbital::new);
		return g.list;
	}

	/** Rings of TNT gather in the sky and come down from the middle outwards. Running at once is enough, a deep cave as well. */
	static final class Orbital extends Run {
		static final int FALL = 30, RADIUS = 26;
		private Vec3 middle;
		private ServerLevel level;
		private int dug;
		private final Set<UUID> hit = new HashSet<>();

		@Override
		protected void warn(int left) {
			if (middle == null) {
				ServerPlayer p = choose(players());
				level = p.level();
				middle = p.position();
				data.put("target", at(middle));
				match.markDirty();
			}
			if (left % 20 == 0) each(p -> {
				sound(p, SoundEvents.NOTE_BLOCK_BIT, 1.5F, 0.6F + (100 - left) / 160F);
				sound(p, SoundEvents.WARDEN_HEARTBEAT, 2, 0.8F);
			});
			if (left % 7 == 0) sound(level, middle.add(0, 20, 0), SoundEvents.TNT_PRIMED, 3, 0.7F);
		}

		@Override
		protected void start() {
			each(p -> sound(p, SoundEvents.TRIDENT_THUNDER, 1.5F, 0.6F));
		}

		@Override
		protected void tick() {
			int ring = time - FALL;
			if (ring < 0 || ring > RADIUS) return;
			int points = 1 + ring / 5;
			for (int i = 0; i < points; i++) {
				double a = random.nextDouble() * Math.PI * 2;
				Vec3 at = middle.add(Math.sin(a) * ring, 0, Math.cos(a) * ring);
				farParticles(level, ParticleTypes.EXPLOSION_EMITTER, new Vec3(at.x, surface(level, (int) at.x, (int) at.z), at.z), 1, 0, 0);
			}
			double b = random.nextDouble() * Math.PI * 2;
			if (ring % 2 == 0) sound(level, middle.add(Math.sin(b) * ring, 0, Math.cos(b) * ring), SoundEvents.GENERIC_EXPLODE, 5, 0.6F + random.nextFloat() * 0.3F);
			dig(ring);
			dug = ring + 1;
			for (ServerPlayer p : players()) {
				if (p.level() != level) continue;
				Vec3 way = p.position().subtract(middle).multiply(1, 0, 1);
				double distance = way.length();
				if (distance < 60) show(p, "rumble", new CompoundTag());
				// Whoever is below the crater only hears it.
				if (distance > ring + 1 || distance > RADIUS || p.getY() < middle.y - 9 || !hit.add(p.getUUID())) continue;
				launch(p, way.normalize().scale(0.9).add(0, 0.8, 0));
				softLanding(p, 100);
				deadly(p, 19 - 11 * distance / RADIUS);
			}
			for (Mob m : mobs(level, middle, ring + 1)) if (hit.add(m.getUUID())) {
				m.hurtServer(level, level.damageSources().explosion(null, null), 18);
				push(m, m.position().subtract(middle).multiply(1, 0, 1).normalize().scale(0.8).add(0, 0.7, 0));
			}
		}

		/** One ring of a single big bowl. That costs a fraction of a thousand real explosions and drops nothing. */
		private void dig(int ring) {
			int cx = (int) Math.floor(middle.x), cz = (int) Math.floor(middle.z);
			for (int x = -ring; x <= ring; x++) for (int z = -ring; z <= ring; z++) {
				double r = Math.hypot(x, z);
				if (r > ring || r <= ring - 1) continue;
				int top = Math.min(level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, cx + x, cz + z), (int) middle.y + 28);
				double bumps = Math.sin((cx + x) * 0.7) * Math.cos((cz + z) * 0.6) * 1.2 + random.nextDouble();
				int bottom = (int) Math.round(middle.y - 8 * (1 - Math.pow(r / (RADIUS + 1), 2)) + bumps);
				BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
				for (int y = top; y >= Math.max(bottom, level.getMinY() + 2); y--) {
					BlockState state = level.getBlockState(pos.set(cx + x, y, cz + z));
					// Chests, furnaces and beds survive together with everything inside.
					if (state.isAir() || state.hasBlockEntity() || state.getDestroySpeed(level, pos) < 0 || state.is(BlockTags.BEDS) || !state.getFluidState().isEmpty()) continue;
					level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
				}
				BlockPos floor = pos.set(cx + x, bottom - 1, cz + z).immutable();
				if (!natural(level.getBlockState(floor))) continue;
				int look = random.nextInt(14);
				if (look < 4) level.setBlock(floor, (look == 0 ? Blocks.MAGMA_BLOCK : Blocks.COARSE_DIRT).defaultBlockState(), Block.UPDATE_ALL);
				else if (look == 4 && level.getBlockState(floor.above()).isAir()) level.setBlock(floor.above(), Blocks.FIRE.defaultBlockState(), Block.UPDATE_ALL);
			}
		}

		@Override
		protected void stop() {
			// The last player fell in the middle of it. What is in the air still comes down.
			while (dug > 0 && dug <= RADIUS) dig(dug++);
			if (time >= length) each(p -> {
				if (!hit.contains(p.getUUID())) reward(p, 3);
			});
		}
	}

	/** Four pillars, and three of them have to shine before the moon is there. */
	static final class FallingMoon extends Run {
		private static final int NEED = 3;
		private static final int CHARGE = 50;
		private final List<Vec3> pillars = new ArrayList<>();
		private final int[] charge = new int[4];
		private ServerLevel level;
		private Vec3 middle;
		private boolean saved;
		private boolean over;

		@Override
		protected void warn(int left) {
			if (middle == null) {
				ServerPlayer p = players().getFirst();
				level = p.level();
				middle = p.position();
				double first = random.nextDouble() * Math.PI * 2;
				for (int i = 0; i < 4; i++) {
					BlockPos found = null;
					for (int k = 0; k < 12 && found == null; k++) {
						double a = first + i * Math.PI / 2 + random.nextGaussian() * 0.25, r = 13 + random.nextInt(8);
						int x = (int) (middle.x + Math.sin(a) * r), z = (int) (middle.z + Math.cos(a) * r);
						found = ground(level, x, z, (int) middle.y, 12, 14);
					}
					pillars.add(found == null ? middle.add(i - 1.5, 0, 0) : center(found));
				}
				ListTag list = new ListTag();
				pillars.forEach(v -> list.add(at(v)));
				data.put("pillars", list);
				data.put("middle", at(middle));
				// It comes from where everybody is looking.
				data.put("from", at(Vec3.directionFromRotation(0, p.getYRot() - 12)));
				data.putInt("mask", 0);
				match.markDirty();
			}
			if (left % 40 == 0) each(p -> sound(p, SoundEvents.WARDEN_HEARTBEAT, 2, 0.6F));
		}

		@Override
		protected void tick() {
			if (over) return;
			int left = left();
			if (every(left > 400 ? 50 : left > 200 ? 30 : 15)) each(p -> {
				sound(p, SoundEvents.BELL_RESONATE, 1, 0.5F);
				show(p, left > 300 ? "none" : "rumble", new CompoundTag());
			});
			int full = 0;
			int mask = 0;
			for (int i = 0; i < 4; i++) {
				Vec3 pillar = pillars.get(i);
				boolean someone = players().stream().anyMatch(p -> p.level() == level && p.position().subtract(pillar).horizontalDistance() < 2.2 && Math.abs(p.getY() - pillar.y) < 4);
				if (charge[i] < CHARGE && someone) {
					charge[i]++;
					if (charge[i] % 5 == 0) sound(level, pillar, SoundEvents.NOTE_BLOCK_CHIME.value(), 1.5F, 0.6F + charge[i] / (float) CHARGE);
					particles(level, ParticleTypes.END_ROD, pillar.add(0, 0.5, 0), 2, 0.8, 0.05);
					if (charge[i] == CHARGE) {
						sound(level, pillar, SoundEvents.BEACON_ACTIVATE, 3, 1.2F);
						each(p -> say(p, "lit", Math.min(NEED, lit()), NEED));
					}
				}
				if (charge[i] >= CHARGE) {
					full++;
					mask |= 1 << i;
				}
			}
			int now = 0;
			for (int c : charge) now += c;
			int sum = now;
			each(p -> gauge(p, Math.min(sum, NEED * CHARGE), NEED * CHARGE));
			if (data.getIntOr("mask", 0) != mask) {
				data.putInt("mask", mask);
				match.markDirty();
			}
			if (full >= NEED) save();
			else if (left <= 1) impact();
		}

		private int lit() {
			int n = 0;
			for (int c : charge) if (c >= CHARGE) n++;
			return n;
		}

		private void save() {
			over = saved = true;
			data.putInt("saved", match.runningTicks());
			length = time + 90;
			match.markDirty();
			each(p -> {
				sound(p, SoundEvents.BEACON_POWER_SELECT, 2, 0.7F);
				sound(p, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1, 1);
				say(p, "saved");
				reward(p, 3);
			});
		}

		private void impact() {
			over = true;
			data.putInt("impact", match.runningTicks());
			length = time + 60;
			match.markDirty();
			each(p -> {
				sound(p, SoundEvents.GENERIC_EXPLODE.value(), 4, 0.5F);
				sound(p, SoundEvents.LIGHTNING_BOLT_THUNDER, 3, 0.5F);
				show(p, "impact", new CompoundTag());
				farParticles(p.level(), ParticleTypes.EXPLOSION_EMITTER, p.position().add(0, 2, 0), 8, 6, 0);
				// Rock above the head takes a good part of it.
				boolean covered = p.level() != level || !p.level().canSeeSky(p.blockPosition().above());
				launch(p, new Vec3(random.nextGaussian() * 0.5, 0.9, random.nextGaussian() * 0.5));
				softLanding(p, 100);
				deadly(p, covered ? 8 : 18);
			});
		}

		/** Splinters of the broken moon. */
		@Override
		protected void stop() {
			if (saved) each(p -> {
				for (int i = 0; i < 3; i++) drop(p.level(), p.position().add(random.nextGaussian() * 2, 8, random.nextGaussian() * 2), new ItemStack(choose(List.of(Items.AMETHYST_SHARD, Items.QUARTZ, Items.GLOWSTONE_DUST, Items.ENDER_PEARL)), 2));
			});
		}
	}

	/** Rails of light appear, then it is there. The last one brings presents. */
	static final class GhostTrain extends Run {
		/** Ticks between the rails and the train, and how long it takes for its way. */
		static final int NOTICE = 52, RIDE = 44;
		static final double HALF = 55;
		private int next = 10;
		private int run;
		private Vec3 middle;
		private Vec3 dir;
		private int starts;
		private boolean gifts;
		private ServerLevel level;
		private final Set<UUID> hit = new HashSet<>();

		@Override
		protected void tick() {
			if (time == next && run < 5) {
				ServerPlayer p = choose(players());
				run++;
				gifts = run == 5;
				level = p.level();
				double yaw = random.nextDouble() * Math.PI * 2;
				dir = new Vec3(Math.sin(yaw), 0, Math.cos(yaw));
				middle = gifts ? p.position().add(dir.z * 4, 0, -dir.x * 4) : p.position();
				starts = time + (gifts ? NOTICE : NOTICE - run * 3);
				next = time + 118 - run * 4;
				hit.clear();
				CompoundTag tag = at(middle);
				tag.putDouble("dx", dir.x);
				tag.putDouble("dz", dir.z);
				tag.putInt("ticks", starts - time);
				tag.putBoolean("gifts", gifts);
				showAll("train", tag);
				each(o -> sound(o, SoundEvents.GHAST_SCREAM, 1.2F, gifts ? 1.4F : 0.6F));
			}
			if (middle == null) return;
			int age = time - starts;
			if (age < 0) {
				if (age % 8 == 0) sound(level, middle, SoundEvents.NOTE_BLOCK_BELL.value(), 2, age % 16 == 0 ? 1.2F : 1);
				return;
			}
			if (age > RIDE) return;
			double front = -HALF + 2 * HALF * age / RIDE;
			Vec3 head = middle.add(dir.scale(front));
			if (age % 2 == 0) sound(level, head, SoundEvents.MINECART_RIDING, 3, 0.8F);
			if (gifts) {
				if (Math.abs(front) < 14 && age % 2 == 0) drop(level, head.add(0, 2.5, 0), Gifts.roll(random.nextInt(3) == 0 ? 2 : 1, random));
				return;
			}
			for (ServerPlayer p : players()) {
				if (p.level() != level) continue;
				Vec3 way = p.position().subtract(middle);
				double along = way.dot(dir), side = Math.abs(way.x * dir.z - way.z * dir.x);
				// The locomotive and three wagons.
				if (side > 1.75 || along > front + 2 || along < front - 17 || Math.abs(way.y) > 3.4 || !hit.add(p.getUUID())) continue;
				count(p, 1);
				sound(p, SoundEvents.ANVIL_LAND, 1.5F, 0.6F);
				show(p, "shake", new CompoundTag());
				launch(p, dir.scale(1.5).add(0, 0.75, 0));
				softLanding(p, 80);
				deadly(p, 7 + number(p) * 3);
			}
			for (Mob m : mobs(level, head, 3)) push(m, dir.scale(1.6).add(0, 0.6, 0));
		}

		@Override
		protected void stop() {
			if (time >= length) each(p -> {
				if (number(p) == 0) reward(p, 3);
			});
		}
	}
}
