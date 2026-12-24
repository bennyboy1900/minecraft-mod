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

/** Everybody fights against a copy of themselves that has the same things in the pockets and knows how to use them. */
final class Duel extends Run {
	private final Map<UUID, Twin> twins = new HashMap<>();

	private final class Twin {
		final ServerPlayer owner;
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
		int walls = 2;
		int inside;
		int side = 1;
		int cheer = -1;
		boolean over;

		Twin(ServerPlayer owner, Mannequin body) {
			this.owner = owner;
			this.body = body;
			bot = new Bot(Duel.this, body);
			bot.speed = 0.125;
			bot.blocks = 0;
			pack();
		}

		/** Goes through the pockets of the original and copies what is useful. */
		private void pack() {
			Inventory inv = owner.getInventory();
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
			for (EquipmentSlot slot : List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET)) body.setItemSlot(slot, owner.getItemBySlot(slot).copy());
			ItemStack off = owner.getOffhandItem();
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
				wallIn(level);
				walls--;
				startEating();
				return;
			}
			if (hungry && (far > 5 || !sees) || body.getHealth() < 7 && !pockets.isEmpty() && random.nextInt(40) == 0) {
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
			bot.look(owner.getEyePosition());
			// The shield goes up when the other one is about to hit.
			if (block > 0) {
				if (--block == 0) body.stopUsingItem();
			} else if (shielded() && far < 4.5 && swing > 4 && random.nextInt(owner.isSwinging() ? 4 : 28) == 0) {
				body.startUsingItem(InteractionHand.OFF_HAND);
				block = 14 + random.nextInt(18);
			}
			if (lava && far < 4 && far > 2 && random.nextInt(60) == 0 && owner.onGround()) {
				lava = false;
				place(level, owner.blockPosition(), Blocks.LAVA.defaultBlockState(), 60);
				sound(owner, SoundEvents.BUCKET_EMPTY_LAVA, 1, 1);
				bot.swing();
			}
			bot.speed = block > 0 ? 0.05 : 0.125;
			if (far < 3.4 && sees) {
				// Close: circles around instead of standing there like a zombie.
				if (random.nextInt(30) == 0) side = -side;
				Vec3 d = body.position().subtract(owner.position()).multiply(1, 0, 1).normalize();
				Vec3 around = new Vec3(-d.z * side, 0, d.x * side);
				double keep = swing > 5 ? 3.3 : 2.2;
				bot.go(owner.position().add(d.scale(keep)).add(around.scale(1.1)), 0.3);
			} else bot.go(owner.position(), 2.2);
			bot.tick();
			if (far < 3 && sees && swing == 0 && block == 0) {
				boolean crit = random.nextInt(3) == 0 && body.onGround();
				if (crit) body.setDeltaMovement(body.getDeltaMovement().add(0, 0.42, 0));
				hit(level, crit);
			}
		}

		private void hit(ServerLevel level, boolean crit) {
			bot.swing();
			DamageSource source = body.damageSources().mobAttack(body);
			double amount = 1 + damage(weapon);
			amount = EnchantmentHelper.modifyDamage(level, weapon, owner, source, (float) amount) * (crit ? 1.4 : 1) * 0.85;
			swing = weapon.is(net.minecraft.tags.ItemTags.AXES) ? 24 : 14 + random.nextInt(6);
			if (owner.hurtServer(level, source, spare(owner, (float) amount))) {
				launch(owner, owner.position().subtract(body.position()).multiply(1, 0, 1).normalize().scale(0.42).add(0, 0.34, 0));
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
			if (++draw < 24) return true;
			body.stopUsingItem();
			Vec3 aim = owner.getEyePosition().add(0, -0.3 + far * far * 0.0024, 0).subtract(body.getEyePosition());
			ItemStack ammo = new ItemStack(Items.ARROW);
			var arrow = ((net.minecraft.world.item.ArrowItem) Items.ARROW).createArrow(level, ammo, body, bow);
			arrow.pickup = net.minecraft.world.entity.projectile.arrow.AbstractArrow.Pickup.DISALLOWED;
			Projectile.spawnProjectileUsingShoot(arrow, level, ammo, aim.x, aim.y, aim.z, 2.8F, 2);
			sound(body, SoundEvents.ARROW_SHOOT, 1, 1);
			arrows--;
			draw = -1;
			shots = time + 40 + random.nextInt(80);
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

		/** Two high all around and a lid, like everybody does it. */
		private void wallIn(ServerLevel level) {
			BlockPos feet = body.blockPosition();
			Vec3 c = center(feet);
			body.teleportTo(c.x, body.getY(), c.z);
			for (var side : net.minecraft.core.Direction.Plane.HORIZONTAL) for (int y = 0; y < 2; y++) {
				BlockPos p = feet.relative(side).above(y);
				if (owner.getBoundingBox().intersects(new net.minecraft.world.phys.AABB(p))) launch(owner, owner.position().subtract(c).multiply(1, 0, 1).normalize().scale(0.6).add(0, 0.25, 0));
				bot.build(p);
			}
			bot.build(feet.above(2));
			inside = 200;
			if (!bot.dig) bot.digging = 10;
		}

		private void startEating() {
			meal = pockets.getFirst().copyWithCount(1);
			pockets.getFirst().shrink(1);
			if (pockets.getFirst().isEmpty()) pockets.removeFirst();
			body.stopUsingItem();
			block = 0;
			hold(meal);
			body.startUsingItem(InteractionHand.MAIN_HAND);
			eating = 32;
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
			body.heal(meal.get(DataComponents.FOOD) == null ? 2 : Math.min(8, meal.get(DataComponents.FOOD).nutrition() * 0.8F));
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
			BlockPos spot = spot(p, 5, 8);
			Vec3 at = spot == null ? p.position() : center(spot);
			Mannequin body = spawn(EntityTypes.MANNEQUIN, p.level(), at, m -> {
				m.setComponent(DataComponents.PROFILE, ResolvableProfile.createResolved(p.getGameProfile()));
				m.setCustomName(p.getDisplayName());
				m.setCustomNameVisible(true);
				m.setHideDescription(true);
				m.getAttribute(Attributes.MAX_HEALTH).setBaseValue(20);
				m.setHealth(20);
			});
			if (body == null) return;
			twins.put(p.getUUID(), new Twin(p, body));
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
		tag.putBoolean("over", t.over);
	}
}
