package dev.lockout.events;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** What the orbital railgun has been told to hit. A beam that is on its way still arrives when the event is over. */
public final class Strikes {
	/** Ticks from the trigger: the shooter is back in their own eyes, the beam arrives, one can shoot again. Same on the client. */
	public static final int BACK = 150, HIT = 222, READY = 234;
	/** Radius of the hole, and as far as the ring in the scope it kills or nearly does. */
	public static final int CRATER = 14, REACH = 20;
	private static final int DEEP = 11, SHAFT = 4, DIG = 9;

	private static final class Strike {
		final Railgun run;
		final ServerPlayer owner;
		final ServerLevel level;
		final BlockPos at;
		final int id;
		final boolean open;
		int time;

		Strike(Railgun run, ServerPlayer owner, BlockPos at, int id) {
			this.run = run;
			this.owner = owner;
			this.level = owner.level();
			this.at = at;
			this.id = id;
			open = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at.getX(), at.getZ()) <= at.getY() + 14;
		}
	}

	private final List<Strike> strikes = new ArrayList<>();
	private int number;

	/** Ticks since this player has pulled the trigger, or -1 if nothing is on its way. */
	int since(ServerPlayer p) {
		for (Strike s : strikes) if (s.owner.getUUID().equals(p.getUUID()) && s.time < READY) return s.time;
		return -1;
	}

	/** In the film nobody can be hurt, or it would be over in the first cave. */
	boolean away(ServerPlayer p) {
		int since = since(p);
		return since >= 0 && since < BACK;
	}

	void fire(Railgun run, ServerPlayer p, BlockPos at) {
		Strike s = new Strike(run, p, at, ++number);
		strikes.add(s);
		p.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, BACK + 10, 4, false, false, false));
		CompoundTag tag = Run.at(Vec3.atLowerCornerOf(at));
		tag.putInt("entity", p.getId());
		tag.putInt("strike", s.id);
		tell(s, "rail_fire", tag);
	}

	private void tell(Strike s, String what, CompoundTag tag) {
		for (ServerPlayer o : s.level.players()) if (o == s.owner || o.position().distanceToSqr(Vec3.atCenterOf(s.at)) < 400 * 400) s.run.show(o, what, tag.copy());
	}

	void tick() {
		for (Strike s : List.copyOf(strikes)) {
			int since = s.time++ - HIT;
			if (since == 0) hit(s);
			if (since >= 0 && since <= CRATER + 4) {
				dig(s, since * 2);
				dig(s, since * 2 + 1);
			}
			// Whoever walks into the beam
			if (since > 0 && since < 36 && since % 4 == 0) for (LivingEntity e : s.level.getEntitiesOfClass(LivingEntity.class, new AABB(s.at).inflate(6, 40, 6)))
				if (Math.hypot(e.getX() - s.at.getX() - 0.5, e.getZ() - s.at.getZ() - 0.5) < 5.4 && e.getY() > s.at.getY() - DEEP - DIG - 2) hurt(s, e, 1);
			if (s.time > HIT + 40) strikes.remove(s);
		}
	}

	void clear() {
		strikes.clear();
	}

	private void hit(Strike s) {
		CompoundTag tag = new CompoundTag();
		tag.putInt("strike", s.id);
		tell(s, "rail_hit", tag);
		Vec3 at = Vec3.atCenterOf(s.at);
		RandomSource random = s.level.getRandom();
		// Some of the ground flies before the rest of it is gone.
		List<BlockPos> loose = new ArrayList<>();
		for (BlockPos pos : BlockPos.betweenClosed(s.at.offset(-10, -2, -10), s.at.offset(10, 4, 10)))
			if (Math.hypot(pos.getX() - s.at.getX(), pos.getZ() - s.at.getZ()) > 5 && s.level.getBlockState(pos.above()).isAir() && Fling.loose(s.level, pos, s.level.getBlockState(pos), 4) && !s.level.getBlockState(pos).hasBlockEntity()) loose.add(pos.immutable());
		Collections.shuffle(loose);
		for (BlockPos pos : loose.subList(0, Math.min(70, loose.size()))) {
			Vec3 away = Vec3.atCenterOf(pos).subtract(at).multiply(1, 0, 1).normalize().scale(0.35 + random.nextDouble() * 0.9);
			var block = Fling.tear(s.level, pos, away.add(0, 0.7 + random.nextDouble() * 0.9, 0));
			block.dropItem = false;
			if (random.nextInt(3) == 0) block.igniteForSeconds(5);
		}
		for (LivingEntity e : s.level.getEntitiesOfClass(LivingEntity.class, new AABB(s.at).inflate(REACH + 10, 60, REACH + 10))) {
			double far = Math.hypot(e.getX() - at.x, e.getZ() - at.z);
			if (far > REACH + 8 || e.getY() < s.at.getY() - DEEP - 3 && far > SHAFT + 1) continue;
			if (far <= REACH) hurt(s, e, far <= CRATER ? 1 : 1 - (far - CRATER) / (REACH - CRATER) * 0.75);
			Vec3 way = e.position().subtract(at).multiply(1, 0, 1).normalize();
			if (e.isAlive() && !(e instanceof ServerPlayer p && away(p))) s.run.push(e, way.scale(1.5 * (1.4 - far / (REACH + 8))).add(0, 0.7, 0));
		}
		Run.farParticles(s.level, ParticleTypes.EXPLOSION_EMITTER, at.add(0, 1, 0), 10, 5, 0);
		Run.farParticles(s.level, ParticleTypes.CAMPFIRE_SIGNAL_SMOKE, at, 90, 6, 0.09);
	}

	/** @param strong 1 where nobody survives */
	private void hurt(Strike s, LivingEntity e, double strong) {
		if (!e.isAlive() || e.isSpectator()) return;
		if (e instanceof ServerPlayer p) {
			if (!away(p) && !p.isCreative()) s.run.burn(p, strong >= 1 ? 100 : 24 * strong);
			return;
		}
		e.setInvulnerableTime(0);
		var source = s.owner.isRemoved() ? s.level.damageSources().explosion(null, null) : s.level.damageSources().explosion(null, s.owner);
		boolean hurt = e.hurtServer(s.level, source, (float) (strong >= 1 ? 400 : 60 * strong));
		if (hurt && e.isDeadOrDying()) s.run.counted(s.owner);
	}

	/** One ring of a bowl with a shaft in the middle. Under a roof only as high as it has to be. */
	private void dig(Strike s, int step) {
		int r = step / 2;
		if (r > CRATER + 3) return;
		boolean even = step % 2 == 0;
		RandomSource random = s.level.getRandom();
		int cx = s.at.getX(), cz = s.at.getZ();
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int x = -r - 1; x <= r + 1; x++) for (int z = -r - 1; z <= r + 1; z++) {
			double far = Math.hypot(x, z);
			// Half of a ring in every step, so that no single tick has too much to do
			if (far > r || far <= r - 1 && r > 0 || (x + z & 1) == 0 != even) continue;
			boolean rim = far > CRATER;
			double bumps = Math.sin((cx + x) * 0.8) * Math.cos((cz + z) * 0.7) * 0.8 + random.nextDouble() * 0.8;
			int bottom = far <= SHAFT ? s.at.getY() - DEEP - DIG + (int) (far * 0.8) : rim ? s.at.getY() + 1 : (int) Math.round(s.at.getY() - DEEP * Math.sqrt(1 - Math.pow(far / (CRATER + 1), 2)) + bumps);
			int top = s.open ? Math.min(s.level.getHeight(Heightmap.Types.MOTION_BLOCKING, cx + x, cz + z), s.at.getY() + 34) : s.at.getY() + (far <= SHAFT ? 30 : (int) (10 * Math.sqrt(Math.max(0, 1 - Math.pow(far / (CRATER + 1), 2)))));
			if (rim) {
				scorch(s, pos.set(cx + x, s.level.getHeight(Heightmap.Types.MOTION_BLOCKING, cx + x, cz + z) - 1, cz + z), random, 0.6F);
				continue;
			}
			boolean wet = false;
			for (int y = top; y >= Math.max(bottom, s.level.getMinY() + 1); y--) {
				BlockState state = s.level.getBlockState(pos.set(cx + x, y, cz + z));
				if (state.getFluidState().isSource() && y <= s.at.getY() + 1) wet = true;
				// Chests, furnaces and beds survive together with everything inside.
				if (state.isAir() || state.hasBlockEntity() || state.getDestroySpeed(s.level, pos) < 0 || state.is(BlockTags.BEDS) || !state.getFluidState().isEmpty()) continue;
				s.level.setBlock(pos, (wet ? Blocks.WATER : Blocks.AIR).defaultBlockState(), Block.UPDATE_CLIENTS);
			}
			if (!wet) scorch(s, pos.set(cx + x, bottom - 1, cz + z), random, 1);
		}
	}

	private static void scorch(Strike s, BlockPos.MutableBlockPos at, RandomSource random, float much) {
		BlockPos floor = at.immutable();
		if (Math.abs(floor.getY() - s.at.getY()) > DEEP + DIG + 4) return;
		BlockState state = s.level.getBlockState(floor);
		if (state.is(BlockTags.LEAVES) || state.is(BlockTags.LOGS)) {
			if (random.nextInt(3) == 0 && s.level.getBlockState(floor.above()).isAir()) s.level.setBlock(floor.above(), Blocks.FIRE.defaultBlockState(), Block.UPDATE_ALL);
			return;
		}
		if (!Run.natural(state) || random.nextFloat() > much) return;
		int look = random.nextInt(16);
		Block burnt = look < 2 ? Blocks.MAGMA_BLOCK : look < 7 ? Blocks.BLACKSTONE : look < 10 ? Blocks.BASALT : look < 13 ? Blocks.TUFF : null;
		if (much < 1 && burnt != null) burnt = look < 6 ? Blocks.COARSE_DIRT : Blocks.TUFF;
		if (burnt != null) s.level.setBlock(floor, burnt.defaultBlockState(), Block.UPDATE_ALL);
		if (look == 15 && s.level.getBlockState(floor.above()).isAir()) s.level.setBlock(floor.above(), Blocks.FIRE.defaultBlockState(), Block.UPDATE_ALL);
	}
}
