package dev.lockout.events;

import dev.lockout.game.Marks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** A laser that every wall throws back. Whoever holds it long enough loses control: it splits up, burns through stone and pushes its owner around. */
public final class Prism extends Run {
	/** What it does. The client knows the same numbers. */
	public static final int OFF = 0, ON = 1, WILD = 2, HOT = 3;
	/** Ticks until it goes wild, how long that takes and how long it has to cool down */
	public static final int FULL = 80, RAGE = 60, COOL = 44;
	/** Before it goes wild the light pulls itself together for that long, and hurts nobody. */
	public static final int GATHER = 9;
	public static final int BOUNCES = 6, SPLIT = 6;
	public static final double REACH = 72;

	/** @param normal of the wall at the end, or null where the light just goes on */
	public record Part(Vec3 from, Vec3 to, Vec3 normal) {
	}

	private static final class Laser {
		int state, time;
		float heat;
		boolean held;
	}

	private final Loan loan = new Loan(Marks.PRISM);
	private final Map<UUID, Laser> lasers = new HashMap<>();

	// ------------------------------------------------------------------ the way of the light, the same for everybody

	/** @param bounces how often it may be thrown back @param reach blocks all together */
	public static List<Part> way(Level level, Entity owner, Vec3 from, Vec3 look, int bounces, double reach) {
		List<Part> all = new ArrayList<>();
		Vec3 dir = look.normalize(), at = from;
		for (int i = 0; i <= bounces && reach > 0.1; i++) {
			BlockHitResult hit = level.clip(new ClipContext(at, at.add(dir.scale(reach)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, owner));
			if (hit.getType() == HitResult.Type.MISS) {
				all.add(new Part(at, at.add(dir.scale(reach)), null));
				break;
			}
			Vec3 normal = Vec3.atLowerCornerOf(hit.getDirection().getUnitVec3i()), end = hit.getLocation();
			all.add(new Part(at, end, normal));
			reach -= end.distanceTo(at);
			dir = dir.subtract(normal.scale(2 * dir.dot(normal)));
			at = end.add(normal.scale(0.01));
		}
		return all;
	}

	/** One of the lights around the big one. They turn around it and breathe. @param time of the world */
	public static Vec3 turned(Vec3 look, int which, float time) {
		Vec3 side = look.cross(Math.abs(look.y) > 0.95 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).normalize(), up = side.cross(look);
		double a = which * Math.PI * 2 / SPLIT + time * 0.13, wide = 0.34 + 0.2 * Math.sin(time * 0.21 + (which % 2) * Math.PI);
		return look.add(side.scale(Math.cos(a) * wide)).add(up.scale(Math.sin(a) * wide)).normalize();
	}

	// ------------------------------------------------------------------ event

	@Override
	protected void join(ServerPlayer p) {
		if (loan.hotbar(this, p)) sound(p, SoundEvents.ARMOR_EQUIP_NETHERITE, 1, 1.4F);
	}

	@Override
	protected void leave(ServerPlayer p) {
		Laser l = lasers.remove(p.getUUID());
		if (l != null) tell(p, l, OFF);
		loan.back(p);
	}

	@Override
	protected void action(ServerPlayer p, String what, int value) {
		if (what.equals("prism") && p.isAlive() && !p.isSpectator()) lasers.computeIfAbsent(p.getUUID(), id -> new Laser()).held = value > 0;
	}

	private void tell(ServerPlayer p, Laser l, int state) {
		l.state = state;
		l.time = 0;
		CompoundTag tag = new CompoundTag();
		tag.putInt("entity", p.getId());
		tag.putInt("state", state);
		tag.putFloat("heat", l.heat);
		showAll("prism_state", tag);
	}

	@Override
	protected void tick(ServerPlayer p) {
		if (every(20) && loan.find(p) < 0) loan.hotbar(this, p);
		Laser l = lasers.computeIfAbsent(p.getUUID(), id -> new Laser());
		boolean can = p.isAlive() && !p.isSpectator() && p.getMainHandItem().is(Marks.PRISM);
		l.time++;
		switch (l.state) {
			case OFF -> {
				l.heat = Math.max(0, l.heat - 1.3F / FULL);
				if (can && l.held) tell(p, l, ON);
			}
			case ON -> {
				l.heat += 1F / FULL;
				if (!can || !l.held) tell(p, l, OFF);
				else if (l.heat >= 1) {
					l.heat = 1;
					tell(p, l, WILD);
				}
			}
			case WILD -> {
				if (!can || l.time >= RAGE) tell(p, l, HOT);
				else p.resetFallDistance();
			}
			default -> {
				l.heat = Math.max(0, 1 - l.time / (float) COOL);
				if (l.time >= COOL) tell(p, l, OFF);
			}
		}
		// Those who come later or were somewhere else have to see it as well.
		if (l.state != OFF && l.time > 0 && l.time % 20 == 0) {
			int time = l.time;
			tell(p, l, l.state);
			l.time = time;
		}
		if (l.state == ON || l.state == WILD) shine(p, l);
	}

	private void shine(ServerPlayer p, Laser l) {
		boolean wild = l.state == WILD;
		if (wild && l.time < GATHER) return;
		Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
		List<Part> main = way(p.level(), p, eye, look, wild ? 0 : BOUNCES, REACH);
		if (wild) melt(p, main.getFirst());
		if (l.time % 4 != 0) return;
		burn(p, main, wild ? 1.1 : 0.3, wild ? 16 : 7);
		if (wild) for (int i = 0; i < SPLIT; i++) burn(p, way(p.level(), p, eye, turned(look, i, p.level().getGameTime()), 2, REACH / 2), 0.35, 7);
		for (Part part : main) if (part.normal != null) p.level().sendParticles(ParticleTypes.ELECTRIC_SPARK, part.to.x, part.to.y, part.to.z, wild ? 6 : 2, 0.1, 0.1, 0.1, 0.5);
	}

	/** Everything that stands in the light. Its owner only after it has been thrown back. */
	private void burn(ServerPlayer p, List<Part> parts, double wide, double amount) {
		java.util.Set<LivingEntity> hit = new java.util.HashSet<>();
		for (int i = 0; i < parts.size(); i++) {
			Part part = parts.get(i);
			for (LivingEntity e : p.level().getEntitiesOfClass(LivingEntity.class, new AABB(part.from, part.to).inflate(wide + 1))) {
				if (e == p && i == 0 || !e.isAlive() || e.isSpectator() || hit.contains(e)) continue;
				AABB box = e.getBoundingBox().inflate(e == p ? 0 : wide);
				if (box.contains(part.from) || box.clip(part.from, part.to).isPresent()) hit.add(e);
			}
		}
		for (LivingEntity e : hit) {
			if (e instanceof ServerPlayer o) {
				// One can jump out of it.
				if (!o.isCreative() && o.tickCount % 8 < 4) deadly(o, o == p ? amount * 0.5 : amount * 0.8);
				continue;
			}
			e.setInvulnerableTime(0);
			e.igniteForSeconds(3);
			if (!e.hurtServer(p.level(), p.damageSources().playerAttack(p), (float) amount) || !e.isDeadOrDying()) continue;
			count(p, 1);
			CompoundTag tag = at(e.position());
			tag.putInt("entity", e.getId());
			tag.putFloat("wide", e.getBbWidth());
			tag.putFloat("tall", e.getBbHeight());
			showAll("prism_gone", tag);
			// It falls apart into light, nothing is left that could fall over.
			if (!(e instanceof EnderDragon)) e.discard();
		}
	}

	/** Eats its way through the stone at the end of the big light. */
	private void melt(ServerPlayer p, Part part) {
		if (part.normal == null) return;
		ServerLevel level = p.level();
		BlockPos middle = BlockPos.containing(part.to.subtract(part.normal.scale(0.5)));
		var random = level.getRandom();
		for (BlockPos pos : BlockPos.betweenClosed(middle.offset(-2, -2, -2), middle.offset(2, 2, 2))) {
			double far = Vec3.atCenterOf(pos).distanceTo(Vec3.atCenterOf(middle));
			BlockState state = level.getBlockState(pos);
			if (far > 2.3 || state.isAir() || state.hasBlockEntity() || state.getDestroySpeed(level, pos) < 0 || state.is(BlockTags.BEDS) || !state.getFluidState().isEmpty()) continue;
			if (far <= 1.5) level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
			else if (natural(state) && random.nextInt(4) == 0) level.setBlock(pos, (random.nextInt(4) == 0 ? Blocks.CRYING_OBSIDIAN : random.nextBoolean() ? Blocks.MAGMA_BLOCK : Blocks.BLACKSTONE).defaultBlockState(), Block.UPDATE_ALL);
		}
		farParticles(level, ParticleTypes.LAVA, part.to, 3, 0.4, 0.1);
	}

	@Override
	protected void stop() {
		for (ServerPlayer p : match.online()) {
			Laser l = lasers.get(p.getUUID());
			if (l != null && l.state != OFF) tell(p, l, OFF);
			if (loan.find(p) >= 0) sound(p, SoundEvents.ITEM_BREAK, 0.7F, 0.8F);
			loan.back(p);
			if (number(p) > 0) {
				say(p, "kills", number(p));
				reward(p, 2);
			}
		}
	}
}
