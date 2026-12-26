package dev.lockout.events;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Blaze;
import net.minecraft.world.entity.monster.cubemob.MagmaCube;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.LiquidBlock;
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

/** Foam as the world feels it: it puts out, slows down and turns lava to stone. The white flakes themselves only fly on the clients. */
public final class Extinguisher {
	/** Ticks until the lever is down and the first foam comes. Same on the client. */
	public static final int LEVER = 3;
	/** Same on the client: speed of the foam, what the air leaves of it, and how it falls. */
	public static final double SPEED = 1.3, DRAG = 0.92, FALL = 0.035;
	private static final int FLIES = 24;

	private static final class Blob {
		final ServerPlayer from;
		final ServerLevel level;
		final int edition;
		Vec3 at, motion;
		int age;

		Blob(ServerPlayer from, Vec3 at, Vec3 motion, int edition) {
			this.from = from;
			this.level = from.level();
			this.at = at;
			this.motion = motion;
			this.edition = edition;
		}
	}

	private final Hardware.Work work;
	private final List<Blob> blobs = new ArrayList<>();
	/** Hoses that nobody holds any more. */
	private final Map<UUID, Integer> wild = new HashMap<>();

	Extinguisher(Hardware.Work work) {
		this.work = work;
	}

	/** Where the foam leaves the horn. */
	public static Vec3 nozzle(Vec3 eye, float yaw, float pitch) {
		Vec3 look = Vec3.directionFromRotation(pitch, yaw), side = Vec3.directionFromRotation(0, yaw + 90);
		return eye.add(look.scale(0.75)).add(side.scale(0.2)).add(0, -0.32, 0);
	}

	/** Foam falls on its way. So it leaves the horn a little higher, and lands where the crosshair is. */
	public static Vec3 way(Player player, int edition) {
		Vec3 eye = player.getEyePosition(), look = player.getLookAngle(), from = nozzle(eye, player.getYRot(), player.getXRot());
		Vec3 at = player.level().clip(new ClipContext(eye, eye.add(look.scale(12)), ClipContext.Block.OUTLINE, ClipContext.Fluid.ANY, player)).getLocation();
		double far = at.distanceTo(from), speed = speed(edition), gone = 0, falls = 0, down = 0;
		if (far < 0.6) return look;
		for (int i = 0; i < FLIES && gone < far; i++) {
			gone += speed;
			down += falls;
			speed *= DRAG;
			falls = falls * DRAG + FALL;
		}
		return at.add(0, down, 0).subtract(from).normalize();
	}

	public static double speed(int edition) {
		return SPEED * (edition == Hardware.NORMAL ? 1 : 1.2);
	}

	/** Looks down and has no ground under the feet: the foam carries. */
	public static boolean lifts(Player player) {
		return !player.onGround() && !player.isPassenger() && !player.isInWater() && player.getXRot() > 28;
	}

	void spray(ServerPlayer player, ItemStack stack, int ticks) {
		if (ticks < LEVER) return;
		boolean lifts = lifts(player);
		if (lifts) player.fallDistance = 0;
		stack.hurtAndBreak(lifts && ticks % 2 == 0 ? 2 : 1, player, net.minecraft.world.InteractionHand.MAIN_HAND);
		shoot(player, nozzle(player.getEyePosition(), player.getYRot(), player.getXRot()), way(player, Hardware.edition(stack)), Hardware.edition(stack));
	}

	private void shoot(ServerPlayer player, Vec3 from, Vec3 look, int edition) {
		blobs.add(new Blob(player, from, look.scale(speed(edition)), edition));
	}

	void tick() {
		blobs.removeIf(b -> !fly(b));
		wild.entrySet().removeIf(e -> {
			ServerPlayer p = work.match.server.getPlayerList().getPlayer(e.getKey());
			int left = e.getValue() - 1;
			e.setValue(left);
			if (p == null || !p.isAlive()) return true;
			var random = p.getRandom();
			Vec3 way = new Vec3(random.nextGaussian(), random.nextGaussian() * 0.6, random.nextGaussian()).normalize();
			shoot(p, p.getEyePosition().add(0, -0.4, 0), way, Hardware.NORMAL);
			if (left % 7 == 0) dev.lockout.game.Abilities.push(p, new Vec3(way.x * -0.55, 0.32, way.z * -0.55));
			p.fallDistance = 0;
			if (left > 0) return false;
			work.throwOff(p, new Vec3(way.x * -0.6, 0.6, way.z * -0.6), 2);
			return true;
		});
	}

	/** Five times on and off, and the hose is stronger than its owner. */
	void wild(ServerPlayer player, ItemStack stack) {
		wild.put(player.getUUID(), 45);
		stack.hurtAndBreak(20, player, net.minecraft.world.InteractionHand.MAIN_HAND);
		CompoundTag tag = new CompoundTag();
		tag.putInt("entity", player.getId());
		tag.putInt("ticks", 45);
		work.show("hardware_hose", tag);
		work.say(player, "hose");
	}

	private boolean fly(Blob b) {
		if (++b.age > FLIES || b.from.level() != b.level) return false;
		Vec3 to = b.at.add(b.motion);
		BlockHitResult hit = b.level.clip(new ClipContext(b.at, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, b.from));
		boolean lands = hit.getType() != HitResult.Type.MISS;
		Vec3 at = lands ? hit.getLocation() : to;
		// It spreads on its way.
		double wide = 0.7 + b.age * 0.05 + (b.edition == Hardware.NORMAL ? 0 : 0.4);
		douse(b.level, at, lands ? wide + 0.75 : wide);
		foam(b, new AABB(b.at, at).inflate(wide * 0.7));
		b.at = at;
		b.motion = b.motion.scale(DRAG).add(0, -FALL, 0);
		return !lands;
	}

	private void foam(Blob b, AABB box) {
		for (LivingEntity e : b.level.getEntitiesOfClass(LivingEntity.class, box, LivingEntity::isAlive)) {
			e.clearFire();
			// Never on the one who sprays, not even with the wind in the face.
			if (e == b.from || Friends.is(e)) continue;
			e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 80, b.edition == Hardware.NORMAL ? 2 : 3, false, false, e instanceof Player), b.from);
			if (e instanceof Blaze || e instanceof MagmaCube) e.hurtServer(b.level, b.level.damageSources().freeze(), b.edition == Hardware.NORMAL ? 3 : 5);
			else if (!(e instanceof Player)) e.push(b.motion.x * 0.04, 0, b.motion.z * 0.04);
		}
	}

	private void douse(ServerLevel level, Vec3 at, double radius) {
		BlockPos middle = BlockPos.containing(at);
		int r = (int) Math.ceil(radius);
		boolean hissed = false;
		for (BlockPos pos : BlockPos.betweenClosed(middle.offset(-r, -r, -r), middle.offset(r, r, r))) {
			if (Vec3.atCenterOf(pos).distanceToSqr(at) > radius * radius + 0.3) continue;
			BlockState state = level.getBlockState(pos);
			boolean borrowed = work.match.temp.contains(level, pos);
			if (state.getBlock() instanceof BaseFireBlock) {
				if (borrowed) work.match.temp.back(level, pos);
				else level.removeBlock(pos, false);
			} else if (state.getBlock() instanceof CampfireBlock && state.getValue(CampfireBlock.LIT)) {
				level.setBlockAndUpdate(pos, state.setValue(CampfireBlock.LIT, false));
			} else if (state.is(Blocks.LAVA) && state.getBlock() instanceof LiquidBlock) {
				BlockState stone = (state.getFluidState().isSource() ? Blocks.OBSIDIAN : Blocks.COBBLESTONE).defaultBlockState();
				if (borrowed) work.match.temp.put(level, pos, stone, 1);
				else level.setBlockAndUpdate(pos, stone);
			} else continue;
			level.sendParticles(ParticleTypes.CLOUD, pos.getX() + 0.5, pos.getY() + 0.8, pos.getZ() + 0.5, 3, 0.3, 0.2, 0.3, 0.02);
			if (hissed) continue;
			hissed = true;
			level.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.5F, 1.1F + level.getRandom().nextFloat() * 0.5F);
		}
	}
}
