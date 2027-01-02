package dev.lockout.events;

import dev.lockout.game.Marks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.Container;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** Somebody walks around with the face and the name of a friend. Does what friends do, and empties pockets. */
final class Doubles extends Run {
	private static final int HITS = 5;
	private static final int MOST = 6;
	/** Copies of every player. */
	private static final int EACH = 2;

	/** What they carry to build with. */
	private static final int PLANKS = 64;
	/** From here on he runs after somebody like the hunter does. Closer than this he acts like a friend. */
	private static final double CLOSE = 7;
	/** Further away than this, and out of sight, he turns up closer by. */
	private static final double TOO_FAR = 70;
	private static final List<EquipmentSlot> WORN = List.of(EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND, EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET);

	private enum Job { STROLL, MINE, CHEST, SNEAK, HANG, FLEE }

	/** Has the legs, the eyes and the hands of the hunter, see {@link Human}. Only what he is up to is his own. */
	private final class Fake {
		final ResolvableProfile face;
		final Component name;
		final Map<EquipmentSlot, ItemStack> wears = new EnumMap<>(EquipmentSlot.class);
		final List<ItemStack> stolen = new ArrayList<>();
		Puppet body;
		Human human;
		ServerPlayer near;
		/** Whom he runs away from. */
		ServerPlayer from;
		Job job = Job.HANG;
		int until;
		int hits;
		int busy;
		int crouch;
		int patience;
		/** Not again before that, when there was no room for him. */
		int later;
		BlockPos aim;

		Fake(ServerPlayer face, ServerPlayer near) {
			this.face = ResolvableProfile.createResolved(face.getGameProfile());
			this.name = face.getDisplayName();
			this.near = near;
			for (EquipmentSlot slot : WORN) wears.put(slot, face.getItemBySlot(slot).copy());
			until = 60;
		}

		/** Into the world, a few steps away from the one he is after. */
		boolean enter() {
			ServerLevel level = near.level();
			BlockPos spot = spot(level, near.blockPosition(), 14, 24);
			if (spot == null) spot = spot(level, near.blockPosition(), 5, 14);
			if (spot == null) return false;
			Vec3 at = center(spot);
			Puppet now = new Puppet(level);
			now.snapTo(at.x, at.y, at.z, random.nextInt(360), 0);
			// Only the five hits count, nothing else may kill him.
			now.tough = true;
			now.setComponent(DataComponents.PROFILE, face);
			now.setCustomName(name);
			now.setCustomNameVisible(true);
			now.setHideDescription(true);
			wears.forEach((slot, s) -> now.setItemSlot(slot, s.copy()));
			adopt(now);
			if (!level.addFreshEntity(now)) return false;
			body = now;
			human = new Human(now, hands(), random);
			human.fights = false;
			human.calm = true;
			human.bucket = true;
			human.material = Blocks.OAK_PLANKS.defaultBlockState();
			human.blocks = PLANKS;
			Hunter.arm(human, near);
			// That was for the tools. In his hands is what his friend has in his.
			human.weapon = wears.get(EquipmentSlot.MAINHAND).copy();
			now.setItemSlot(EquipmentSlot.OFFHAND, wears.get(EquipmentSlot.OFFHAND).copy());
			human.hold(human.weapon);
			return true;
		}

		void leave() {
			if (body == null) return;
			human.stopMining();
			human.quit();
			body.discard();
			body = null;
			human = null;
		}

		/** Lost him for good, or has no body any more: comes back closer, as long as nobody sees that. */
		private boolean astray() {
			if (body == null) return true;
			if (body.isRemoved() || body.level() != near.level() || body.getY() < body.level().getMinY() - 12) return true;
			if (body.distanceTo(near) < TOO_FAR && human.lost < 300) return false;
			return players().stream().noneMatch(p -> p.level() == body.level() && p.distanceTo(body) < 48 && human.sees(p));
		}

		private void next() {
			List<ServerPlayer> all = players().stream().filter(ServerPlayer::isAlive).toList();
			List<ServerPlayer> here = all.stream().filter(p -> body != null && p.level() == body.level()).toList();
			if (!all.isEmpty() && (near == null || !all.contains(near) || random.nextInt(4) == 0)) near = choose(here.isEmpty() ? all : here);
			if (near != null && !all.contains(near)) near = null;
			busy = 0;
			patience = 0;
			aim = null;
			if (near == null || body == null || body.level() != near.level()) return;
			ServerLevel level = near.level();
			int r = random.nextInt(10);
			// Too far away for anything else.
			if (body.distanceTo(near) > 24) r = stolen.size() < MOST ? 0 : 8;
			if (r < 4 && stolen.size() < MOST) {
				job = Job.SNEAK;
				until = time + 400;
				return;
			}
			if (r < 6 && stolen.size() < MOST) {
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
				until = time + 120 + random.nextInt(80);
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
			if (time >= until || near == null || !near.isAlive() || near.isRemoved()) next();
			if (near == null) {
				if (body != null && !body.isRemoved()) {
					human.target = null;
					human.chore = human::steady;
					human.tick();
				}
				return;
			}
			if (astray() && time >= later) {
				leave();
				later = time + 40;
				if (!enter()) return;
				next();
				if (near == null) return;
			}
			if (body == null || body.isRemoved() || body.level() != near.level()) return;
			body.setHealth(body.getMaxHealth());
			human.hungry = 20;
			// There are always a few more planks in his pockets.
			if (human.blocks < 16) human.blocks = PLANKS;
			if (human.lost > 120 && job != Job.SNEAK && job != Job.HANG) until = time;
			double far = body.distanceTo(near);
			// Whoever runs away with full pockets is a little slower, or nobody would ever catch him.
			body.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(job == Job.FLEE ? 0.086 : 0.1);
			// Little habits everybody has.
			if (crouch > 0) crouch--;
			else if (far < 6 && job != Job.FLEE && human.sees(near) && (near.isShiftKeyDown() && random.nextInt(12) == 0 || random.nextInt(260) == 0)) crouch = 24;
			if ((job == Job.SNEAK || job == Job.HANG) && (far > CLOSE || Math.abs(near.getY() - body.getY()) > 2 || !human.sees(near))) {
				// Too far away, on another floor or behind a wall: after him, by all means.
				human.chore = null;
				human.target = near;
			} else {
				human.target = null;
				human.chore = () -> {
					switch (job) {
						case STROLL -> stroll();
						case FLEE -> flee();
						case HANG -> hang();
						case MINE -> mine();
						case CHEST -> chest();
						case SNEAK -> sneak();
					}
					if (crouch > 0 && crouch / 4 % 2 == 1) human.crouch();
				};
			}
			human.tick();
		}

		private void stand(Vec3 look) {
			human.steady();
			human.look(look);
		}

		private void stroll() {
			if (aim == null || body.position().distanceTo(center(aim)) < 1.5) {
				if (++patience > 30) until = time;
				stand(near.getEyePosition());
			} else human.travel(center(aim), 1.2);
		}

		/** Away from whoever has hit him, and further away as long as that one comes after him. */
		private void flee() {
			boolean chased = from != null && from.isAlive() && from.level() == body.level() && from.distanceTo(body) < 9;
			if (aim == null || body.position().distanceTo(center(aim)) < 2.5) {
				if (!chased) {
					// Shaken off. A short breath, and then he is up to something again.
					until = Math.min(until, time + 30);
					stand(from == null ? near.getEyePosition() : from.getEyePosition());
					return;
				}
				aim = refuge(from);
			}
			if (aim != null) human.travel(center(aim), 1.2);
		}

		/** The best of a few places: far from somebody, and not past him. */
		private BlockPos refuge(ServerPlayer from) {
			BlockPos best = null;
			double most = -1e9;
			Vec3 away = body.position().subtract(from.position()).multiply(1, 0, 1).normalize();
			for (int i = 0; i < 6; i++) {
				BlockPos p = spot((ServerLevel) body.level(), body.blockPosition(), 9, 20);
				if (p == null) continue;
				Vec3 way = center(p).subtract(body.position());
				double worth = way.multiply(1, 0, 1).normalize().dot(away) * 12 + center(p).distanceTo(from.position()) * 0.4 - Math.abs(way.y);
				if (worth <= most) continue;
				most = worth;
				best = p;
			}
			return best;
		}

		/** Stays close and stares, like somebody who types. */
		private void hang() {
			if (body.distanceTo(near) > 4.5) human.travel(floor(near.position()), 3.5);
			else {
				stand(near.getEyePosition());
				if (random.nextInt(45) == 0) human.swing();
			}
		}

		private void mine() {
			BlockState state = body.level().getBlockState(aim);
			if (!state.isAir()) kind = state.getBlock();
			if (!human.fetch(aim)) return;
			// Goes on with the block next to it, as everybody does.
			ServerLevel level = (ServerLevel) body.level();
			for (BlockPos p : BlockPos.betweenClosed(aim.offset(-1, -1, -1), aim.offset(1, 2, 1))) if (kind != null && level.getBlockState(p).is(kind) && open(level, p)) {
				aim = p.immutable();
				return;
			}
			until = time;
		}

		/** What he is digging up. */
		private Block kind;

		private void chest() {
			ServerLevel level = (ServerLevel) body.level();
			Vec3 at = Vec3.atCenterOf(aim);
			if (!(level.getBlockEntity(aim) instanceof Container box)) {
				until = time;
				return;
			}
			if (busy == 0 && !human.approach(aim)) return;
			stand(at);
			boolean lid = level.getBlockState(aim).getBlock() instanceof ChestBlock;
			if (busy++ == 0) {
				// However long the way was, now he takes his time.
				until = time + 100;
				human.swing();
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
			shut();
			until = time;
		}

		/** Closes the chest he has his hands in. */
		private void shut() {
			if (job != Job.CHEST || busy == 0 || aim == null || !(body.level() instanceof ServerLevel level)) return;
			busy = 0;
			BlockState state = level.getBlockState(aim);
			boolean lid = state.getBlock() instanceof ChestBlock;
			if (lid) level.blockEvent(aim, state.getBlock(), 1, 0);
			if (lid || state.getBlock() instanceof BarrelBlock) sound(level, Vec3.atCenterOf(aim), lid ? SoundEvents.CHEST_CLOSE : SoundEvents.BARREL_CLOSE, 0.5F, 1);
		}

		/** A place to stand there, or he would build himself a tower to a point in the air. */
		private Vec3 floor(Vec3 at) {
			BlockPos p = ground((ServerLevel) body.level(), (int) Math.floor(at.x), (int) Math.floor(at.z), near.getBlockY(), 2, 4);
			return p == null ? near.position() : new Vec3(at.x, p.getY(), at.z);
		}

		/** Goes where nobody looks. */
		private void sneak() {
			Vec3 look = near.getLookAngle().multiply(1, 0, 1).normalize(), from = body.position().subtract(near.position());
			boolean behind = from.multiply(1, 0, 1).normalize().dot(look) < -0.35;
			// In front of the victim he acts as if nothing was, and walks around him.
			if (!behind && from.length() < 6) {
				Vec3 around = new Vec3(-look.z, 0, look.x);
				human.travel(floor(near.position().add(around.scale(from.dot(around) > 0 ? 4 : -4)).subtract(look.scale(2))), 0.8);
				busy = 0;
				return;
			}
			if (from.length() > 1.9) {
				human.travel(floor(near.position().subtract(look.scale(1.4))), 0.6);
				// On tiptoe, but not at somebody who walks away from him.
				if (from.length() < 5 && near.getKnownMovement().horizontalDistance() < 0.08) human.crouch();
			} else {
				stand(near.position().add(0, 0.8, 0));
				human.crouch();
			}
			if (from.length() > 2.3) {
				busy = 0;
				return;
			}
			if (++busy < 14 || !human.sees(near)) return;
			Inventory inv = near.getInventory();
			List<Integer> full = new ArrayList<>();
			for (int i = 0; i < 36; i++) if (i != inv.getSelectedSlot() && !inv.getItem(i).isEmpty() && !Marks.borrowed(inv.getItem(i)) && !Marks.locked(inv.getItem(i))) full.add(i);
			if (!full.isEmpty()) {
				int slot = choose(full);
				stolen.add(inv.getItem(slot).copy());
				inv.setItem(slot, ItemStack.EMPTY);
				sound(near, SoundEvents.BUNDLE_REMOVE_ONE, 0.5F, 0.8F);
			}
			human.swing();
			// And off.
			run(near, 160);
		}

		void run(ServerPlayer from, int ticks) {
			shut();
			human.stopMining();
			this.from = from;
			job = Job.FLEE;
			crouch = 0;
			aim = refuge(from);
			until = time + ticks;
		}

		void bust(ServerPlayer by) {
			ServerLevel level = (ServerLevel) body.level();
			Vec3 at = body.position().add(0, 1, 0);
			farParticles(level, ParticleTypes.LARGE_SMOKE, at, 40, 0.35, 0.04);
			farParticles(level, ParticleTypes.WITCH, at, 40, 0.4, 0.2);
			sound(level, at, SoundEvents.ILLUSIONER_DEATH, 1, 1.2F);
			for (ItemStack s : stolen) drop(level, at, s);
			stolen.clear();
			shut();
			leave();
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
			Fake fake = new Fake(face, near);
			// No room around him right now, on the sea for example: then he comes as soon as there is.
			if (!fake.enter()) fake.later = 40;
			fakes.add(fake);
		}
		if (fakes.isEmpty()) endNow();
	}

	@Override
	protected void tick() {
		fakes.removeIf(f -> f.body != null && f.body.isDeadOrDying());
		List.copyOf(fakes).forEach(Fake::tick);
	}

	@Override
	protected float damageDealt(ServerPlayer player, LivingEntity victim, DamageSource source, float amount) {
		for (Fake f : List.copyOf(fakes)) {
			if (f.body != victim) continue;
			if (++f.hits >= HITS) f.bust(player);
			else {
				// Caught in the act: runs.
				f.run(player, 120);
			}
			return 0.01F;
		}
		return amount;
	}

	/** Whoever was not caught still has what he took, and leaves with it. */
	@Override
	protected void stop() {
		for (Fake f : fakes) if (f.body != null) {
			f.shut();
			f.leave();
		}
		for (Fake f : fakes) if (!f.stolen.isEmpty()) players().stream().filter(p -> p == f.near).forEach(p -> say(p, "gone"));
	}
}
