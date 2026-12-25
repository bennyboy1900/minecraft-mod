package dev.lockout.events;

import dev.lockout.game.Marks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.Container;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** Somebody walks around with the face and the name of a friend. Does what friends do, and empties pockets. */
final class Doubles extends Run {
	private static final int HITS = 5;
	private static final int MOST = 6;
	/** Copies of every player. */
	private static final int EACH = 2;

	private enum Job { STROLL, MINE, CHEST, SNEAK, HANG }

	private final class Fake {
		final Mannequin body;
		final Bot bot;
		final List<ItemStack> stolen = new ArrayList<>();
		ServerPlayer near;
		Job job = Job.HANG;
		int until;
		int hits;
		int busy;
		int crouch;
		int patience;
		BlockPos aim;

		Fake(Mannequin body, ServerPlayer near) {
			this.body = body;
			this.near = near;
			bot = new Bot(Doubles.this, body);
			bot.heals = 1800;
			until = 60;
		}

		private void next() {
			ServerLevel level = (ServerLevel) body.level();
			List<ServerPlayer> all = players().stream().filter(p -> p.level() == level).toList();
			if (!all.isEmpty() && (near == null || !near.isAlive() || near.level() != level || random.nextInt(4) == 0)) near = choose(all);
			busy = 0;
			patience = 0;
			aim = null;
			body.setPose(Pose.STANDING);
			if (near == null) return;
			int r = random.nextInt(10);
			if (r < 3 && stolen.size() < MOST) {
				job = Job.SNEAK;
				until = time + 260;
				return;
			}
			if (r < 5 && stolen.size() < MOST) {
				aim = search(level, 14, 4, p -> level.getBlockEntity(p) instanceof Container c && !c.isEmpty() && (level.getBlockState(p).getBlock() instanceof ChestBlock || level.getBlockState(p).getBlock() instanceof BarrelBlock));
				if (aim != null) {
					job = Job.CHEST;
					until = time + 400;
					return;
				}
			}
			if (r < 8) {
				aim = search(level, 9, 3, p -> {
					BlockState s = level.getBlockState(p);
					return (s.is(BlockTags.LOGS) || s.is(BlockTags.BASE_STONE_OVERWORLD) || s.is(BlockTags.ORES)) && open(level, p);
				});
				if (aim != null) {
					job = Job.MINE;
					until = time + 300;
					return;
				}
			}
			if (r == 8) {
				job = Job.HANG;
				until = time + 80 + random.nextInt(80);
				return;
			}
			job = Job.STROLL;
			aim = spot(level, near.blockPosition(), 3, 14);
			until = time + 160;
		}

		private boolean open(ServerLevel level, BlockPos p) {
			for (var side : net.minecraft.core.Direction.values()) if (level.getBlockState(p.relative(side)).isAir()) return true;
			return false;
		}

		private BlockPos search(ServerLevel level, int wide, int high, java.util.function.Predicate<BlockPos> test) {
			BlockPos best = null;
			double least = Double.MAX_VALUE;
			for (BlockPos p : BlockPos.betweenClosed(body.blockPosition().offset(-wide, -high, -wide), body.blockPosition().offset(wide, high, wide))) {
				double d = p.distSqr(body.blockPosition()) * (0.6 + random.nextDouble());
				if (d >= least || !test.test(p)) continue;
				least = d;
				best = p.immutable();
			}
			return best;
		}

		void tick() {
			ServerLevel level = (ServerLevel) body.level();
			body.setHealth(body.getMaxHealth());
			if (time >= until || near == null || !near.isAlive() || near.level() != level) next();
			if (near == null) return;
			bot.speed = body.distanceTo(near) > 18 ? 0.13 : 0.1;
			// Little habits everybody has.
			if (crouch > 0) {
				crouch--;
				body.setPose(crouch / 4 % 2 == 0 ? Pose.STANDING : Pose.CROUCHING);
			} else if (body.distanceTo(near) < 6 && bot.sees(near) && (near.isShiftKeyDown() && random.nextInt(12) == 0 || random.nextInt(260) == 0)) crouch = 24;
			if (random.nextInt(170) == 0 && body.onGround() && !bot.idle()) body.setDeltaMovement(body.getDeltaMovement().add(0, 0.42, 0));
			switch (job) {
				case STROLL -> {
					if (aim == null || body.position().distanceTo(center(aim)) < 1.5) {
						if (++patience > 30) until = time;
						bot.stay();
						bot.look(near.getEyePosition());
					} else bot.go(center(aim), 1.2);
				}
				case HANG -> {
					// Stays close and stares, like somebody who types.
					if (body.distanceTo(near) > 5) bot.go(near.position(), 3.5);
					else {
						bot.stay();
						bot.look(near.getEyePosition());
						if (random.nextInt(45) == 0) bot.swing();
					}
				}
				case MINE -> mine(level);
				case CHEST -> chest(level);
				case SNEAK -> sneak(level);
			}
			bot.tick();
		}

		private void mine(ServerLevel level) {
			Vec3 at = Vec3.atCenterOf(aim);
			if (at.distanceTo(body.getEyePosition()) > 3.6) {
				bot.go(center(aim), 2.2);
				return;
			}
			bot.stay();
			bot.look(at);
			BlockState state = level.getBlockState(aim);
			if (state.isAir()) {
				until = time;
				return;
			}
			if (busy % 5 == 0) {
				bot.swing();
				state.getSounds(level).hitSound().ifPresent(s -> sound(level, at, s, 0.4F, 0.6F));
			}
			level.destroyBlockProgress(body.getId(), aim, Math.min(9, busy / 3));
			if (++busy < 30) return;
			level.destroyBlockProgress(body.getId(), aim, -1);
			bot.take(aim);
			busy = 0;
			// Goes on with the block next to it, as everybody does.
			for (BlockPos p : BlockPos.betweenClosed(aim.offset(-1, -1, -1), aim.offset(1, 2, 1))) if (level.getBlockState(p).is(state.getBlock()) && open(level, p)) {
				aim = p.immutable();
				return;
			}
			until = time;
		}

		private void chest(ServerLevel level) {
			Vec3 at = Vec3.atCenterOf(aim);
			if (!(level.getBlockEntity(aim) instanceof Container box)) {
				until = time;
				return;
			}
			if (at.distanceTo(body.getEyePosition()) > 3) {
				bot.go(center(aim), 1.8);
				return;
			}
			bot.stay();
			bot.look(at);
			boolean lid = level.getBlockState(aim).getBlock() instanceof ChestBlock;
			if (busy++ == 0) {
				bot.swing();
				if (lid) level.blockEvent(aim, level.getBlockState(aim).getBlock(), 1, 1);
				sound(level, at, lid ? SoundEvents.CHEST_OPEN : SoundEvents.BARREL_OPEN, 0.5F, 1);
			}
			if (busy == 30 || busy == 48) {
				List<Integer> full = new ArrayList<>();
				for (int i = 0; i < box.getContainerSize(); i++) if (!box.getItem(i).isEmpty()) full.add(i);
				if (!full.isEmpty()) {
					stolen.add(box.removeItemNoUpdate(choose(full)));
					box.setChanged();
				}
			}
			if (busy < 62) return;
			if (lid) level.blockEvent(aim, level.getBlockState(aim).getBlock(), 1, 0);
			sound(level, at, lid ? SoundEvents.CHEST_CLOSE : SoundEvents.BARREL_CLOSE, 0.5F, 1);
			until = time;
		}

		/** Goes where nobody looks. */
		private void sneak(ServerLevel level) {
			Vec3 look = near.getLookAngle().multiply(1, 0, 1).normalize(), from = body.position().subtract(near.position());
			boolean behind = from.multiply(1, 0, 1).normalize().dot(look) < -0.35;
			Vec3 back = near.position().subtract(look.scale(1.4));
			body.setPose(from.length() < 5 && behind ? Pose.CROUCHING : Pose.STANDING);
			if (from.length() < 5 && behind) bot.speed = 0.055;
			// In front of the victim he acts as if nothing was.
			if (!behind && from.length() < 6) {
				Vec3 around = new Vec3(-look.z, 0, look.x);
				bot.go(near.position().add(around.scale(from.dot(around) > 0 ? 4 : -4)).subtract(look.scale(2)), 0.8);
				return;
			}
			bot.go(back, 0.6);
			if (from.length() < 2.1 && behind) {
				bot.look(near.position().add(0, 0.8, 0));
				if (++busy < 14) return;
				Inventory inv = near.getInventory();
				List<Integer> full = new ArrayList<>();
				for (int i = 0; i < 36; i++) if (i != inv.getSelectedSlot() && !inv.getItem(i).isEmpty() && !Marks.borrowed(inv.getItem(i)) && !Marks.locked(inv.getItem(i))) full.add(i);
				if (!full.isEmpty()) {
					int slot = choose(full);
					stolen.add(inv.getItem(slot).copy());
					inv.setItem(slot, ItemStack.EMPTY);
					sound(near, SoundEvents.BUNDLE_REMOVE_ONE, 0.5F, 0.8F);
				}
				bot.swing();
				// And off.
				job = Job.STROLL;
				aim = spot(level, near.blockPosition(), 10, 18);
				until = time + 160;
				body.setPose(Pose.STANDING);
			} else busy = 0;
		}

		void bust(ServerPlayer by) {
			ServerLevel level = (ServerLevel) body.level();
			Vec3 at = body.position().add(0, 1, 0);
			farParticles(level, ParticleTypes.LARGE_SMOKE, at, 40, 0.35, 0.04);
			farParticles(level, ParticleTypes.WITCH, at, 40, 0.4, 0.2);
			sound(level, at, SoundEvents.ILLUSIONER_DEATH, 1, 1.2F);
			for (ItemStack s : stolen) drop(level, at, s);
			stolen.clear();
			body.discard();
			fakes.remove(this);
			say(by, "busted");
			reward(by, 2);
			if (fakes.isEmpty()) endNow();
		}
	}

	private final List<Fake> fakes = new ArrayList<>();

	@Override
	protected void start() {
		List<ServerPlayer> all = players();
		for (int n = 0; n < EACH * all.size(); n++) {
			// Each one starts with somebody else than the person he looks like, as far as there are enough of them.
			int i = n % all.size(), next = 1 + n / all.size() % Math.max(1, all.size() - 1);
			ServerPlayer face = all.get(i), near = all.get((i + next) % all.size());
			BlockPos spot = spot(near.level(), near.blockPosition(), 14, 24);
			if (spot == null) spot = spot(near.level(), near.blockPosition(), 5, 14);
			if (spot == null) continue;
			Mannequin body = spawn(EntityTypes.MANNEQUIN, near.level(), center(spot), m -> {
				m.setComponent(DataComponents.PROFILE, ResolvableProfile.createResolved(face.getGameProfile()));
				m.setCustomName(face.getDisplayName());
				m.setCustomNameVisible(true);
				m.setHideDescription(true);
				for (EquipmentSlot slot : EquipmentSlot.values()) if (slot != EquipmentSlot.BODY && slot != EquipmentSlot.SADDLE) m.setItemSlot(slot, face.getItemBySlot(slot).copy());
			});
			if (body != null) fakes.add(new Fake(body, near));
		}
		if (fakes.isEmpty()) endNow();
	}

	@Override
	protected void tick() {
		fakes.removeIf(f -> f.body.isRemoved());
		List.copyOf(fakes).forEach(Fake::tick);
	}

	@Override
	protected float damageDealt(ServerPlayer player, LivingEntity victim, DamageSource source, float amount) {
		for (Fake f : List.copyOf(fakes)) {
			if (f.body != victim) continue;
			if (++f.hits >= HITS) f.bust(player);
			else {
				// Caught in the act: runs.
				f.job = Job.STROLL;
				f.aim = spot((ServerLevel) victim.level(), player.blockPosition(), 12, 20);
				f.until = time + 100;
			}
			return 0.01F;
		}
		return amount;
	}

	/** Whoever was not caught still has what he took, and leaves with it. */
	@Override
	protected void stop() {
		for (Fake f : fakes) if (!f.stolen.isEmpty()) players().stream().filter(p -> p == f.near).forEach(p -> say(p, "gone"));
	}
}
