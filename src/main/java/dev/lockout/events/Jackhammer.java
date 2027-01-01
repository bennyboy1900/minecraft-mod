package dev.lockout.events;

import dev.lockout.game.Marks;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundLevelEventPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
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

/** Nine blocks with every bite. It can be heard far away, by everything that is already there. */
public final class Jackhammer {
	/** How far the chisel reaches. Same on the client. */
	public static final double REACH = 4.6;
	private static final double HEARD = 30;

	private static final class Job {
		ServerLevel level;
		List<BlockPos> blocks = List.of();
		/** From 0 to 1. */
		double done;
		int seen;
		boolean warned;
	}

	private final Hardware.Work work;
	private final Map<UUID, Job> jobs = new HashMap<>();

	Jackhammer(Hardware.Work work) {
		this.work = work;
	}

	/** Straight down is a ride, everything else is a tunnel. */
	public static boolean shaft(Player player) {
		return player.getXRot() > 58;
	}

	/** What the chisel is on, or null. In a shaft that is always the ground under the feet. */
	public static BlockHitResult aim(Player player) {
		Level level = player.level();
		Vec3 from = player.getEyePosition(), way = shaft(player) ? new Vec3(0, -REACH + 1.4, 0) : player.getLookAngle().scale(REACH);
		BlockHitResult hit = level.clip(new ClipContext(from, from.add(way), ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
		if (hit.getType() != HitResult.Type.MISS || !shaft(player)) return hit.getType() == HitResult.Type.MISS ? null : hit;
		// On the edge of a hole there is ground under the feet, but not under the eyes.
		for (int i = 0; i < 4; i++) {
			Vec3 foot = player.position().add(i % 2 == 0 ? 0.28 : -0.28, 0.1, i < 2 ? 0.28 : -0.28);
			hit = level.clip(new ClipContext(foot, foot.add(0, -1.2, 0), ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
			if (hit.getType() != HitResult.Type.MISS) return hit;
		}
		return null;
	}

	private static List<BlockPos> plane(BlockHitResult hit, Direction.Axis axis) {
		List<BlockPos> list = new ArrayList<>();
		for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) {
			list.add(axis == Direction.Axis.Y ? hit.getBlockPos().offset(a, 0, b) : axis == Direction.Axis.X ? hit.getBlockPos().offset(0, a, b) : hit.getBlockPos().offset(a, b, 0));
		}
		return list;
	}

	private static boolean soft(ServerLevel level, BlockPos pos, BlockState state) {
		float hard = state.getDestroySpeed(level, pos);
		return !state.isAir() && hard >= 0 && hard <= 55 && !state.hasBlockEntity() && state.getFluidState().isEmpty();
	}

	void dig(ServerPlayer player, ItemStack stack, int ticks) {
		ServerLevel level = player.level();
		if (ticks % 20 == 4) call(player);
		boolean down = shaft(player);
		// It bounces like a pogo stick, so a fall ends on the spring.
		if (down) player.fallDistance = 0;
		if (ticks < 4) return;
		poke(player, stack, ticks);
		Job job = jobs.computeIfAbsent(player.getUUID(), id -> new Job());
		job.seen = work.now();
		BlockHitResult hit = aim(player);
		if (hit == null) {
			crack(player, job, false);
			job.done = 0;
			return;
		}
		List<BlockPos> blocks = plane(hit, down ? Direction.Axis.Y : hit.getDirection().getAxis());
		if (job.level != level || !job.blocks.equals(blocks)) {
			crack(player, job, false);
			job.level = level;
			job.blocks = blocks;
			job.done = 0;
		}
		if (down && lava(level, hit.getBlockPos())) {
			job.done = 0;
			if (!job.warned) {
				work.say(player, "lava");
				Hardware.sound(player, "block.note_block.pling", 1, 0.6F);
			}
			job.warned = true;
			return;
		}
		job.warned = false;
		double hardest = 0;
		BlockState middle = level.getBlockState(hit.getBlockPos());
		if (soft(level, hit.getBlockPos(), middle)) hardest = middle.getDestroySpeed(level, hit.getBlockPos());
		else for (BlockPos pos : blocks) if (soft(level, pos, level.getBlockState(pos))) hardest = Math.max(hardest, level.getBlockState(pos).getDestroySpeed(level, pos));
		int edition = Hardware.edition(stack);
		double takes = (3 + Math.min(hardest, 8) * 1.7 + Math.max(0, hardest - 8) * 0.8) / (edition == Hardware.RAINBOW ? 1.7 : edition == Hardware.GOLD ? 1.4 : 1);
		// With the whole weight on it, down goes faster.
		job.done += (down ? 1.7 : 1) / takes;
		Vec3 at = hit.getLocation();
		level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, middle), at.x, at.y, at.z, 2, 0.25, 0.15, 0.25, 0.1);
		if (ticks % 3 == 0) level.sendParticles(new BlockParticleOption(ParticleTypes.FALLING_DUST, middle), at.x, at.y + 0.2, at.z, 2, 0.7, 0.3, 0.7, 0);
		if (job.done < 1) {
			crack(player, job, true);
			return;
		}
		crack(player, job, false);
		job.done = 0;
		int sounds = 0;
		for (BlockPos pos : blocks) {
			BlockState state = level.getBlockState(pos);
			if (!soft(level, pos, state)) continue;
			int id = Block.getId(state);
			if (player.gameMode.destroyBlock(pos)) {
				// The game expects the player to have seen it already.
				if (sounds++ == 0) player.connection.send(new ClientboundLevelEventPacket(2001, pos, id, false));
			}
			if (stack.isEmpty()) return;
		}
	}

	/** Not one step further when the next one goes into lava. */
	private static boolean lava(ServerLevel level, BlockPos under) {
		for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) for (int y = -2; y <= 0; y++) if (level.getFluidState(under.offset(x, y, z)).is(FluidTags.LAVA)) return true;
		return false;
	}

	/** Not made for that, but whoever stands in front of the chisel feels it. */
	private static void poke(ServerPlayer player, ItemStack stack, int ticks) {
		if (ticks % 5 != 0) return;
		Vec3 eye = player.getEyePosition(), look = player.getLookAngle();
		for (LivingEntity e : player.level().getEntitiesOfClass(LivingEntity.class, new AABB(eye, eye.add(look.scale(2.6))).inflate(0.4), e -> e != player && e.isAlive() && !(e instanceof Player) && !player.isPassengerOfSameVehicle(e))) {
			if (e.hurtServer(player.level(), player.damageSources().playerAttack(player), 2.5F + Hardware.edition(stack))) stack.hurtAndBreak(2, player, InteractionHand.MAIN_HAND);
			return;
		}
	}

	/** The noise calls everything that is already around. Nothing new comes into the world. */
	private static void call(ServerPlayer player) {
		for (Mob mob : Run.monsters(player.level(), player.position(), HEARD)) {
			if (mob.getTarget() != null || mob.isNoAi() || Friends.is(mob)) continue;
			mob.getNavigation().moveTo(player, 1.15);
			if (mob.canAttack(player) && mob.distanceTo(player) < 14) mob.setTarget(player);
		}
	}

	private static void crack(ServerPlayer player, Job job, boolean show) {
		if (job.level == null) return;
		for (int i = 0; i < job.blocks.size(); i++) job.level.destroyBlockProgress(-1000 - player.getId() * 16 - i, job.blocks.get(i), show ? (int) (job.done * 9.9) : -1);
	}

	void tick() {
		jobs.entrySet().removeIf(e -> {
			if (work.now() - e.getValue().seen < 3) return false;
			Job job = e.getValue();
			ServerPlayer p = work.match.server.getPlayerList().getPlayer(e.getKey());
			if (p != null) crack(p, job, false);
			return true;
		});
	}

	/** Five times on and off: it gets stuck, and now the player is what goes up and down. */
	void jam(ServerPlayer player) {
		CompoundTag tag = new CompoundTag();
		tag.putInt("entity", player.getId());
		tag.putInt("ticks", 40);
		work.show("hardware_jam", tag);
		work.say(player, "jam");
		Hardware.sound(player, "block.anvil.land", 0.8F, 0.6F);
		Hardware.sound(player, "entity.generic.explode", 0.6F, 1.6F);
		player.level().sendParticles(ParticleTypes.LARGE_SMOKE, player.getX(), player.getY() + 0.8, player.getZ(), 25, 0.4, 0.4, 0.4, 0.03);
		Vec3 back = player.getLookAngle().multiply(-0.7, 0, -0.7);
		work.throwOff(player, new Vec3(back.x, 0.75, back.z), 2);
	}

	/** Simply a present. */
	static final class Gift extends Run {
		private final java.util.Set<UUID> given = new java.util.HashSet<>();

		@Override
		protected void join(ServerPlayer player) {
			if (!given.add(player.getUUID())) return;
			ItemStack hammer = Hardware.fresh(Hardware.JACKHAMMER, random);
			hammer.set(Marks.BORROWED, true);
			Hardware.take(player, hammer);
			sound(player, named("block.anvil.place"), 0.5F, 1.2F);
			say(player, "use");
		}

		/** It is only lent for this minute. One that was there before stays. */
		@Override
		protected void stop() {
			for (ServerPlayer p : match.online()) {
				var inv = p.getInventory();
				boolean gone = false;
				for (int i = 0; i < inv.getContainerSize(); i++) if (lent(inv.getItem(i))) {
					if (p.getUseItem() == inv.getItem(i)) p.stopUsingItem();
					inv.setItem(i, ItemStack.EMPTY);
					gone = true;
				}
				if (lent(p.containerMenu.getCarried())) p.containerMenu.setCarried(ItemStack.EMPTY);
				if (gone) sound(p, SoundEvents.ITEM_BREAK.value(), 0.8F, 0.7F);
			}
		}

		private static boolean lent(ItemStack stack) {
			return stack.is(Hardware.JACKHAMMER) && Marks.borrowed(stack);
		}
	}
}
