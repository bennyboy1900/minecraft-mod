package dev.lockout.events;

import dev.lockout.game.Marks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Everybody fights against a copy of one of the others, with the things that one has in the pockets. Who is alone fights against himself. */
final class Duel extends Run {
	private final Map<UUID, Twin> twins = new HashMap<>();

	private final class Twin {
		final ServerPlayer owner;
		/** Whose looks and things he has. */
		final ServerPlayer face;
		final Mannequin body;
		final Bot bot;
		final List<ItemStack> pockets = new ArrayList<>();
		final List<ItemStack> loot = new ArrayList<>();
		ItemStack weapon = ItemStack.EMPTY;
		ItemStack bow = ItemStack.EMPTY;
		ItemStack shield = ItemStack.EMPTY;
		int arrows;
		int pearls;
		boolean lava;
		int swing;
		int block;
		int draw = -1;
		int shots;
		int eating = -1;
		ItemStack meal = ItemStack.EMPTY;
		int walls = 1;
		/** What is still missing of the box he builds around himself, one block after the other. */
		final java.util.Deque<BlockPos> todo = new java.util.ArrayDeque<>();
		int pause;
		/** Moments in which he thinks, backs off or simply stands wrong. */
		int think;
		int retreat;
		int combo;
		/** Where his hand really points, next to where it should. */
		Vec3 slip = Vec3.ZERO;
		float before = 20;
		int inside;
		int side = 1;
		int cheer = -1;
		boolean over;

		Twin(ServerPlayer owner, ServerPlayer face, Mannequin body) {
			this.owner = owner;
			this.face = face;
			this.body = body;
			bot = new Bot(Duel.this, body);
			bot.speed = 0.118;
			bot.turn = 17;
			bot.blocks = 0;
			pack();
		}

		/** Goes through the pockets of the original and copies what is useful. */
		private void pack() {
			Inventory inv = face.getInventory();
			double best = 0;
			int most = 0;
			for (int i = 0; i < inv.getContainerSize(); i++) {
				ItemStack s = inv.getItem(i);
				if (s.isEmpty() || Marks.borrowed(s)) continue;
				ItemStack copy = s.copy();
				loot.add(copy);
				if (i >= 36 && i < 40) continue;
				double damage = damage(s);
				if (damage > best) {
					best = damage;
					weapon = copy;
				}
				if (s.is(Items.BOW)) bow = copy;
				if (s.is(Items.ARROW)) arrows += s.getCount();
				if (s.is(Items.ENDER_PEARL)) pearls += s.getCount();
				if (s.is(Items.LAVA_BUCKET)) lava = true;
				if (s.is(Items.SHIELD)) shield = copy;
				if (s.has(DataComponents.FOOD)) pockets.add(copy.copy());
				if (s.getItem() instanceof BlockItem b) {
					BlockState state = b.getBlock().defaultBlockState();
					if (!state.hasBlockEntity() && state.isCollisionShapeFullBlock(owner.level(), BlockPos.ZERO) && s.getCount() > most) {
						most = s.getCount();
						bot.material = state;
						bot.blocks = most;
					}
				}
			}
			// The best meals first.
			pockets.sort((a, b) -> Integer.compare(worth(b), worth(a)));
			for (EquipmentSlot slot : List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET)) body.setItemSlot(slot, face.getItemBySlot(slot).copy());
			ItemStack off = face.getOffhandItem();
			body.setItemSlot(EquipmentSlot.OFFHAND, off.has(DataComponents.DEATH_PROTECTION) ? off.copy() : shield.copy());
			bot.dig = loot.stream().anyMatch(s -> s.is(net.minecraft.tags.ItemTags.PICKAXES));
			bot.digging = 12;
			hold(weapon);
		}

		private int worth(ItemStack s) {
			return s.is(Items.ENCHANTED_GOLDEN_APPLE) ? 100 : s.is(Items.GOLDEN_APPLE) ? 50 : s.get(DataComponents.FOOD).nutrition();
		}

		private void hold(ItemStack s) {
			if (!ItemStack.matches(body.getMainHandItem(), s)) body.setItemSlot(EquipmentSlot.MAINHAND, s.copy());
		}

		private boolean shielded() {
			return body.getOffhandItem().is(Items.SHIELD);
		}

		void tick() {
			if (over) return;
			ServerLevel level = (ServerLevel) body.level();
			if (!body.isAlive()) {
				lose();
				return;
			}
			if (cheer >= 0) {
				// Bad winners look down and sneak up and down.
				body.setPose(cheer / 3 % 2 == 0 ? Pose.CROUCHING : Pose.STANDING);
				bot.stay();
				bot.look(body.position().add(body.getLookAngle().multiply(1, 0, 1)));
				bot.tick();
				if (cheer-- == 0) vanish();
				return;
			}
			if (!owner.isAlive() || owner.level() != level) {
				if (!owner.isAlive()) {
					failed(owner);
					cheer = 60;
				} else vanish();
				return;
			}
			double far = body.distanceTo(owner);
			boolean sees = bot.sees(owner);
			if (swing > 0) swing--;
			if (every(8)) slip = new Vec3(random.nextGaussian(), random.nextGaussian() * 0.6, random.nextGaussian()).scale(0.2 + 0.05 * far + 0.5 * owner.getKnownMovement().horizontalDistance());
			boolean hurt = body.getHealth() < before - 0.1F;
			before = body.getHealth();
			if (!todo.isEmpty()) {
				wall(level, hurt);
				return;
			}
			if (hurt) {
				combo = 0;
				// Nobody stays calm when it hurts.
				if (random.nextInt(3) == 0) retreat = 12 + random.nextInt(16);
				else if (random.nextInt(4) == 0) think = 5 + random.nextInt(7);
			}
			if (body.isInLava()) {
				bot.quench(body.blockPosition());
				body.clearFire();
			}
			if (eating >= 0) {
				eat(level, far);
				return;
			}
			if (inside > 0) inside--;
			boolean hungry = body.getHealth() < body.getMaxHealth() * 0.45 && !pockets.isEmpty();
			if (hungry && walls > 0 && bot.blocks >= 9 && body.onGround() && far < 12) {
				wallIn();
				walls--;
				return;
			}
			if (hungry && (far > 5 || !sees) || body.getHealth() < 7 && !pockets.isEmpty() && random.nextInt(70) == 0) {
				startEating();
				return;
			}
			if (inside > 0 && far > 3) {
				// Out of the box again.
				bot.dig = true;
			}
			if (shoot(level, far, sees)) return;
			if (pearls > 0 && far > 14 && sees && random.nextInt(50) == 0) pearl(level);
			fight(level, far, sees);
		}

		private void fight(ServerLevel level, double far, boolean sees) {
			hold(weapon);
			bot.look(owner.getEyePosition().add(slip));
			// The shield goes up when the other one is about to hit.
			if (block > 0) {
				if (--block == 0) body.stopUsingItem();
			} else if (shielded() && far < 4.5 && swing > 4 && random.nextInt(owner.isSwinging() ? 9 : 50) == 0) {
				body.startUsingItem(InteractionHand.OFF_HAND);
				block = 14 + random.nextInt(18);
			}
			if (lava && far < 4 && far > 2 && random.nextInt(60) == 0 && owner.onGround()) {
				lava = false;
				place(level, owner.blockPosition(), Blocks.LAVA.defaultBlockState(), 60);
				sound(owner, SoundEvents.BUCKET_EMPTY_LAVA, 1, 1);
				bot.swing();
			}
			if (think > 0) {
				// Stops for a moment, like somebody who looks for the right key.
				think--;
				bot.stay();
				bot.tick();
				return;
			}
			if (random.nextInt(170) == 0) think = 6 + random.nextInt(12);
			// Lets go of the sprint key now and then.
			bot.speed = block > 0 ? 0.05 : (time / 24 + body.getId()) % 5 == 0 ? 0.095 : 0.118;
			if (retreat > 0) {
				retreat--;
				Vec3 away = body.position().subtract(owner.position()).multiply(1, 0, 1).normalize();
				bot.go(body.position().add(away.scale(4)).add(new Vec3(-away.z, 0, away.x).scale(side * 2.5)), 0.5);
				bot.tick();
				return;
			}
			if (far < 3.4 && sees) {
				// Close: circles around instead of standing there like a zombie.
				if (random.nextInt(26) == 0) side = -side;
				Vec3 d = body.position().subtract(owner.position()).multiply(1, 0, 1).normalize();
				Vec3 around = new Vec3(-d.z * side, 0, d.x * side);
				double keep = swing > 7 ? 3.4 : 2.3;
				if (random.nextInt(70) == 0 && body.onGround()) body.setDeltaMovement(body.getDeltaMovement().add(0, 0.42, 0));
				bot.go(owner.position().add(d.scale(keep)).add(around.scale(1.1)), 0.3);
			} else bot.go(owner.position(), 2.2);
			bot.tick();
			if (far < 3 && sees && swing == 0 && block == 0) {
				boolean crit = random.nextInt(6) == 0 && body.onGround();
				if (crit) body.setDeltaMovement(body.getDeltaMovement().add(0, 0.42, 0));
				hit(level, crit);
			}
		}

		private void hit(ServerLevel level, boolean crit) {
			bot.swing();
			swing = weapon.is(net.minecraft.tags.ItemTags.AXES) ? 30 : 17 + random.nextInt(11);
			// Only hits what he points at, and that is not always the other one.
			Vec3 aim = owner.getBoundingBox().getCenter().subtract(body.getEyePosition()).normalize();
			double miss = 0.16 + 0.9 * owner.getKnownMovement().horizontalDistance() + (body.onGround() ? 0 : 0.08);
			if (aim.dot(body.getLookAngle().multiply(1, 0, 1).add(0, aim.y, 0).normalize()) < 0.9 || random.nextDouble() < miss) {
				sound(body, SoundEvents.PLAYER_ATTACK_NODAMAGE, 0.8F, 1);
				combo = 0;
				return;
			}
			if (++combo >= 3) {
				// Three in a row, then he gets careless.
				combo = 0;
				retreat = 14 + random.nextInt(14);
			}
			DamageSource source = body.damageSources().mobAttack(body);
			double amount = 1 + damage(weapon);
			amount = EnchantmentHelper.modifyDamage(level, weapon, owner, source, (float) amount) * (crit ? 1.35 : 1) * 0.65;
			if (owner.hurtServer(level, source, spare(owner, (float) amount))) {
				launch(owner, owner.position().subtract(body.position()).multiply(1, 0, 1).normalize().scale(0.36).add(0, 0.32, 0));
				EnchantmentHelper.doPostAttackEffectsWithItemSource(level, owner, source, weapon);
				sound(owner, crit ? SoundEvents.PLAYER_ATTACK_CRIT : SoundEvents.PLAYER_ATTACK_STRONG, 1, 1);
				if (crit) particles(level, ParticleTypes.CRIT, owner.position().add(0, 1.2, 0), 12, 0.3, 0.3);
			} else sound(owner, SoundEvents.PLAYER_ATTACK_NODAMAGE, 1, 1);
		}

		/** @return true while the bow is in the hand */
		private boolean shoot(ServerLevel level, double far, boolean sees) {
			if (draw < 0) {
				if (bow.isEmpty() || arrows <= 0 || !sees || far < 7 || far > 32 || time < shots) return false;
				hold(bow);
				body.startUsingItem(InteractionHand.MAIN_HAND);
				draw = 0;
			}
			bot.look(owner.getEyePosition().add(owner.getDeltaMovement().scale(far * 0.35)).add(0, far * 0.03, 0));
			bot.speed = 0.04;
			bot.go(owner.position(), 6);
			bot.tick();
			if (++draw < 30) return true;
			body.stopUsingItem();
			Vec3 aim = owner.getEyePosition().add(0, -0.3 + far * far * 0.0024, 0).subtract(body.getEyePosition());
			ItemStack ammo = new ItemStack(Items.ARROW);
			var arrow = ((net.minecraft.world.item.ArrowItem) Items.ARROW).createArrow(level, ammo, body, bow);
			arrow.pickup = net.minecraft.world.entity.projectile.arrow.AbstractArrow.Pickup.DISALLOWED;
			Projectile.spawnProjectileUsingShoot(arrow, level, ammo, aim.x, aim.y, aim.z, 2.6F, 5);
			sound(body, SoundEvents.ARROW_SHOOT, 1, 1);
			arrows--;
			draw = -1;
			shots = time + 70 + random.nextInt(100);
			return true;
		}

		private void pearl(ServerLevel level) {
			BlockPos to = spot(level, owner.blockPosition(), 3, 5);
			if (to == null) return;
			pearls--;
			bot.swing();
			sound(body, SoundEvents.ENDER_PEARL_THROW, 1, 0.5F);
			particles(level, ParticleTypes.PORTAL, body.position().add(0, 1, 0), 40, 0.4, 0.4);
			Vec3 at = center(to);
			body.teleportTo(at.x, at.y, at.z);
			particles(level, ParticleTypes.PORTAL, at.add(0, 1, 0), 40, 0.4, 0.4);
			sound(body, SoundEvents.PLAYER_TELEPORT, 1, 1);
		}

		/** Two high all around and a lid, like everybody does it: first the side the other one comes from. */
		private void wallIn() {
			BlockPos feet = body.blockPosition();
			Vec3 to = owner.position().subtract(body.position());
			List<net.minecraft.core.Direction> sides = new ArrayList<>(List.of(net.minecraft.core.Direction.NORTH, net.minecraft.core.Direction.EAST, net.minecraft.core.Direction.SOUTH, net.minecraft.core.Direction.WEST));
			sides.sort((a, b) -> Double.compare(b.getStepX() * to.x + b.getStepZ() * to.z, a.getStepX() * to.x + a.getStepZ() * to.z));
			for (var side : sides) for (int y = 0; y < 2; y++) todo.add(feet.relative(side).above(y));
			todo.add(feet.above(2));
			pause = 6;
		}

		/** Looks at the place, puts the block there, turns to the next one. A good hit makes him give up. */
		private void wall(ServerLevel level, boolean hurt) {
			BlockPos next = todo.getFirst();
			Vec3 middle = new Vec3(Math.floor(body.getX()) + 0.5, body.getY(), Math.floor(body.getZ()) + 0.5);
			if (hurt && random.nextInt(5) < 2 || body.distanceToSqr(center(next)) > 9) {
				todo.clear();
				body.setPose(Pose.STANDING);
				retreat = 10;
				return;
			}
			hold(new ItemStack(bot.material.getBlock()));
			bot.speed = 0.04;
			bot.go(middle, 0.12);
			bot.look(Vec3.atCenterOf(next).add(0, -0.3, 0));
			bot.tick();
			if (--pause > 0) return;
			// Somebody stands there. He waits, or leaves the gap.
			boolean blocked = owner.getBoundingBox().intersects(new net.minecraft.world.phys.AABB(next));
			if (blocked && pause > -25) return;
			todo.removeFirst();
			if (!blocked) bot.build(next);
			// The next one on the same side is quick, for another side he has to turn around.
			pause = todo.isEmpty() ? 0 : todo.getFirst().getX() == next.getX() && todo.getFirst().getZ() == next.getZ() ? 4 + random.nextInt(3) : 7 + random.nextInt(6);
			if (random.nextInt(9) == 0) pause += 8;
			if (!todo.isEmpty()) return;
			inside = 200;
			if (!bot.dig) bot.digging = 10;
			startEating();
		}

		private void startEating() {
			meal = pockets.getFirst().copyWithCount(1);
			pockets.getFirst().shrink(1);
			if (pockets.getFirst().isEmpty()) pockets.removeFirst();
			body.stopUsingItem();
			block = 0;
			hold(meal);
			body.startUsingItem(InteractionHand.MAIN_HAND);
			eating = 36;
		}

		private void eat(ServerLevel level, double far) {
			bot.look(owner.getEyePosition());
			// Backs off while chewing, if nothing is around.
			if (inside <= 0 && far < 9) {
				bot.speed = 0.075;
				Vec3 away = body.position().subtract(owner.position()).multiply(1, 0, 1).normalize();
				bot.go(body.position().add(away.scale(5)), 1);
			} else bot.stay();
			bot.tick();
			if (--eating > 0) return;
			eating = -1;
			// What a full stomach does for a player, it does for the twin right away.
			body.heal(meal.get(DataComponents.FOOD) == null ? 2 : Math.min(8, meal.get(DataComponents.FOOD).nutrition() * 0.55F));
			sound(body, SoundEvents.PLAYER_BURP, 0.6F, 1);
			body.stopUsingItem();
			hold(weapon);
			if (inside > 0 && body.getHealth() > 12 || pockets.isEmpty()) inside = Math.min(inside, 20);
			if (inside > 0) open(level);
		}

		/** Opens the box on the side of the other one. */
		private void open(ServerLevel level) {
			if (body.getHealth() < 13 && !pockets.isEmpty()) return;
			Vec3 d = owner.position().subtract(body.position());
			var side = net.minecraft.core.Direction.getApproximateNearest(d.x, 0, d.z);
			for (int y = 0; y < 2; y++) {
				BlockPos p = body.blockPosition().relative(side).above(y);
				if (match.temp.contains(level, p)) match.temp.back(level, p);
				sound(level, center(p), named("block.stone.break"), 1, 1);
			}
			bot.swing();
			inside = 0;
		}

		private void lose() {
			over = true;
			ServerLevel level = (ServerLevel) body.level();
			Vec3 at = body.position().add(0, 0.6, 0);
			farParticles(level, ParticleTypes.SOUL, at, 26, 0.4, 0.06);
			farParticles(level, ParticleTypes.TOTEM_OF_UNDYING, at, 60, 0.4, 0.5);
			// Part of what he had on him.
			int things = Math.min(loot.size(), 3 + loot.size() / 8);
			for (int i = 0; i < things; i++) {
				ItemStack s = loot.remove(random.nextInt(loot.size()));
				if (Marks.locked(s)) continue;
				if (s.getCount() > 1) s.setCount(Math.max(1, s.getCount() / 2));
				drop(level, at, s);
			}
			sound(owner, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 0.8F, 1);
			win(owner, 2);
			if (twins.values().stream().allMatch(t -> t.over)) endNow();
			match.markDirty();
		}

		void vanish() {
			over = true;
			if (body.level() instanceof ServerLevel level) particles(level, ParticleTypes.LARGE_SMOKE, body.position().add(0, 1, 0), 30, 0.3, 0.03);
			body.discard();
			if (twins.values().stream().allMatch(t -> t.over)) endNow();
			match.markDirty();
		}
	}

	/** What the item adds to a punch. */
	private static double damage(ItemStack stack) {
		double[] sum = {0};
		stack.forEachModifier(EquipmentSlot.MAINHAND, (attribute, modifier) -> {
			if (attribute.is(Attributes.ATTACK_DAMAGE)) sum[0] += modifier.amount();
		});
		return sum[0];
	}

	@Override
	protected void start() {
		each(p -> {
			List<ServerPlayer> others = players().stream().filter(o -> o != p).toList();
			ServerPlayer face = others.isEmpty() ? p : choose(others);
			BlockPos spot = spot(p, 5, 8);
			Vec3 at = spot == null ? p.position() : center(spot);
			Mannequin body = spawn(EntityTypes.MANNEQUIN, p.level(), at, m -> {
				m.setComponent(DataComponents.PROFILE, ResolvableProfile.createResolved(face.getGameProfile()));
				m.setCustomName(face.getDisplayName());
				m.setCustomNameVisible(true);
				m.setHideDescription(true);
				m.getAttribute(Attributes.MAX_HEALTH).setBaseValue(20);
				m.setHealth(20);
			});
			if (body == null) return;
			twins.put(p.getUUID(), new Twin(p, face, body));
			particles(p.level(), ParticleTypes.REVERSE_PORTAL, at.add(0, 1, 0), 60, 0.4, 0.2);
			sound(body, SoundEvents.ILLUSIONER_MIRROR_MOVE, 1.3F, 0.7F);
			sound(body, SoundEvents.RAID_HORN, 6, 1.2F);
		});
		if (twins.isEmpty()) endNow();
		match.markDirty();
	}

	@Override
	protected void tick() {
		if (time < 30) {
			for (Twin t : twins.values()) {
				t.bot.look(t.owner.getEyePosition());
				t.bot.tick();
			}
			return;
		}
		List.copyOf(twins.values()).forEach(Twin::tick);
		if (every(5)) match.markDirty();
	}

	@Override
	protected void write(ServerPlayer viewer, CompoundTag tag) {
		Twin t = twins.get(viewer.getUUID());
		if (t == null) return;
		tag.putInt("twin", t.body.getId());
		tag.putFloat("health", t.body.getHealth() + t.body.getAbsorptionAmount());
		if (t.face != t.owner) tag.putString("foe", t.face.getPlainTextName());
		tag.putBoolean("over", t.over);
	}
}
