package dev.lockout.events;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AnvilBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Things that come down and things that go off. */
final class FallingEvents {
	private FallingEvents() {
	}

	/** Some fall anywhere, every third one is meant for you. Dark circles tell where. */
	static final class AnvilRain extends Run {
		private record Landed(ServerLevel level, BlockPos pos, int at) {
		}

		private final List<FallingBlockEntity> falling = new ArrayList<>();
		private final List<Landed> landed = new ArrayList<>();

		@Override
		protected void tick(ServerPlayer p) {
			if (left() < 40 || !every(power > 1 ? 3 : power < 1 ? 8 : 5)) return;
			boolean aimed = random.nextInt(3) == 0;
			Vec3 ahead = p.position().add(p.getKnownMovement().multiply(12, 0, 12));
			int x = (int) Math.floor(aimed ? ahead.x : p.getX() + random.nextGaussian() * 7);
			int z = (int) Math.floor(aimed ? ahead.z : p.getZ() + random.nextGaussian() * 7);
			int ground = surface(p.level(), x, z);
			BlockPos from = new BlockPos(x, Math.max(ground, p.getBlockY()) + 26, z);
			if (!p.level().getBlockState(from).isAir()) return;
			BlockState look = (random.nextInt(4) == 0 ? Blocks.CHIPPED_ANVIL : Blocks.ANVIL).defaultBlockState();
			if (random.nextBoolean()) look = look.setValue(AnvilBlock.FACING, net.minecraft.core.Direction.EAST);
			FallingBlockEntity anvil = FallingBlockEntity.fall(p.level(), from, look);
			anvil.setHurtsEntities(1.2F, 12);
			anvil.disableDrop();
			adopt(anvil);
			falling.add(anvil);
			particles(p.level(), ParticleTypes.SQUID_INK, new Vec3(x + 0.5, ground + 0.1, z + 0.5), 14, 0.35, 0);
			if (aimed) sound(p.level(), Vec3.atCenterOf(from.below(12)), SoundEvents.ARROW_SHOOT, 2, 0.4F);
		}

		@Override
		protected void tick() {
			for (Iterator<FallingBlockEntity> i = falling.iterator(); i.hasNext(); ) {
				FallingBlockEntity anvil = i.next();
				if (!anvil.isRemoved()) continue;
				i.remove();
				landed.add(new Landed((ServerLevel) anvil.level(), anvil.blockPosition(), time));
			}
			landed.removeIf(l -> time - l.at > 50 && clear(l));
		}

		private boolean clear(Landed l) {
			for (BlockPos pos : List.of(l.pos, l.pos.above(), l.pos.below())) {
				BlockState state = l.level.getBlockState(pos);
				if (!state.is(BlockTags.ANVIL)) continue;
				l.level.levelEvent(2001, pos, Block.getId(state));
				l.level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
				break;
			}
			return true;
		}

		@Override
		protected float damageTaken(ServerPlayer player, DamageSource source, float amount) {
			return source.is(DamageTypes.FALLING_ANVIL) ? spare(player, amount) : amount;
		}

		@Override
		protected void stop() {
			falling.forEach(f -> landed.add(new Landed((ServerLevel) f.level(), f.blockPosition(), time)));
			landed.forEach(this::clear);
		}
	}

	/** Standing still is the worst idea. */
	static final class TntSnake extends Run {
		private final Map<UUID, ArrayDeque<Vec3>> paths = new HashMap<>();
		private final List<PrimedTnt> lit = new ArrayList<>();

		@Override
		protected void tick(ServerPlayer p) {
			ArrayDeque<Vec3> path = paths.computeIfAbsent(p.getUUID(), k -> new ArrayDeque<>());
			path.add(p.position());
			if (path.size() < 9) return;
			Vec3 at = path.poll();
			if (!every(8) || left() < 45) return;
			PrimedTnt tnt = spawn(EntityTypes.TNT, p.level(), at, t -> {
				t.setFuse(42);
				t.setDeltaMovement(0, 0.12, 0);
			});
			if (tnt == null) return;
			lit.add(tnt);
			sound(p.level(), at, SoundEvents.TNT_PRIMED, 0.7F, 1.3F);
		}

		@Override
		protected void tick() {
			for (Iterator<PrimedTnt> i = lit.iterator(); i.hasNext(); ) {
				PrimedTnt tnt = i.next();
				if (tnt.isRemoved()) {
					i.remove();
				} else if (tnt.getFuse() <= 2) {
					i.remove();
					Vec3 at = tnt.position().add(0, 0.3, 0);
					tnt.discard();
					tnt.level().explode(null, at.x, at.y, at.z, power < 1 ? 2.2F : 3, power < 1 ? Level.ExplosionInteraction.NONE : Level.ExplosionInteraction.TNT);
				}
			}
		}

		@Override
		protected float damageTaken(ServerPlayer player, DamageSource source, float amount) {
			return source.is(DamageTypeTags.IS_EXPLOSION) ? spare(player, amount * 0.7F) : amount;
		}
	}
}
