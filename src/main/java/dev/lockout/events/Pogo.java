package dev.lockout.events;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Everybody stands on a pogo stick. The jumps happen on the client, the server does what a landing does to the world. */
public final class Pogo extends Run {
	/** Ticks the spring needs to go in and out again. */
	public static final int CONTACT = 4, STOMPED = 7;
	/** Speed upwards for each charge of the spring: from a good block to more than seven. */
	public static final double[] JUMP = {0.43, 0.6, 0.77, 0.93, 1.08};
	/** A small hop for somebody who only wants to stay where they are. */
	public static final double IDLE = 0.2;
	/** Speed of a stomp. */
	public static final double DOWN = 1.7;
	/** From this height on a stomp goes through the ground. */
	private static final double DIGS = 2.5, DEEP = 5.5;

	private final Map<UUID, Integer> stomps = new HashMap<>();

	@Override
	protected float damageTaken(ServerPlayer p, DamageSource source, float amount) {
		return source.is(DamageTypeTags.IS_FALL) ? 0 : amount;
	}

	/** pogo_jump: the charge of the spring. pogo_stomp: the height of the fall in tenths of a block. */
	@Override
	protected void action(ServerPlayer p, String what, int value) {
		if (!p.isAlive() || p.isSpectator() || !what.startsWith("pogo_")) return;
		p.resetFallDistance();
		CompoundTag tag = at(p.position());
		tag.putInt("entity", p.getId());
		if (what.equals("pogo_jump")) {
			tag.putInt("value", Math.clamp(value, 0, JUMP.length - 1));
			match.online().stream().filter(o -> o != p).forEach(o -> show(o, "pogo_jump", tag.copy()));
			return;
		}
		if (!what.equals("pogo_stomp") || time - stomps.getOrDefault(p.getUUID(), -100) < 8) return;
		stomps.put(p.getUUID(), time);
		double high = Math.clamp(value / 10.0, 0, 30);
		tag.putDouble("high", high);
		showAll("pogo_stomp", tag);
		stomp(p, high);
	}

	private void stomp(ServerPlayer p, double high) {
		ServerLevel level = p.level();
		Vec3 at = p.position();
		double wide = 1.6 + Math.min(2.6, high * 0.25);
		for (Mob m : mobs(level, at, wide + 1)) {
			Vec3 way = m.position().subtract(at);
			if (way.horizontalDistance() > wide + m.getBbWidth() / 2 || Math.abs(way.y) > 2.2) continue;
			m.hurtServer(level, p.damageSources().playerAttack(p), (float) (Math.min(20, 4 + high * 1.3) * power));
			Vec3 out = way.multiply(1, 0, 1);
			push(m, (out.lengthSqr() < 1e-4 ? Vec3.ZERO : out.normalize().scale(0.55)).add(0, 0.45, 0));
			sound(m, SoundEvents.PLAYER_ATTACK_CRIT, 0.9F, 0.9F);
		}
		BlockPos under = BlockPos.containing(at.x, at.y - 0.3, at.z);
		BlockState ground = level.getBlockState(under);
		if (!ground.isAir()) farParticles(level, dust(ground), at.add(0, 0.1, 0), (int) (20 + high * 5), 0.5 + wide * 0.2, 0.12);
		sound(p, SoundEvents.MACE_SMASH_GROUND, (float) Math.min(1.2, 0.4 + high * 0.1), 1.1F);
		if (high < DIGS) return;
		// Only what the world is made of, never what somebody has built. And never into lava.
		int deep = high >= DEEP ? 2 : 1;
		if (lava(level, under, deep)) {
			say(p, "lava");
			return;
		}
		farParticles(level, ParticleTypes.CLOUD, at.add(0, 0.2, 0), 14, 0.7, 0.08);
		for (int y = 0; y < deep; y++) for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
			BlockPos pos = under.offset(x, -y, z);
			BlockState state = level.getBlockState(pos);
			if (natural(state) || state.is(BlockTags.ORES) || state.is(BlockTags.LEAVES)) Toys.mine(p, pos);
		}
	}

	private static boolean lava(ServerLevel level, BlockPos under, int deep) {
		for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) for (int y = -deep - 1; y <= 0; y++) if (level.getFluidState(under.offset(x, y, z)).is(FluidTags.LAVA)) return true;
		return false;
	}

	/** Somebody may be high up in the air at the end. */
	@Override
	protected void stop() {
		for (ServerPlayer p : match.online()) if (!p.onGround()) featherLanding(p, 300);
	}
}
