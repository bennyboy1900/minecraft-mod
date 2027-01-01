package dev.lockout.events;

import dev.lockout.events.MobForms.Form;
import dev.lockout.game.Marks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownSplashPotion;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** More monsters to be: the four that Ben kept from the list. */
final class MoreForms {
	private MoreForms() {
	}

	// ------------------------------------------------------------------ illusionist

	/** Four copies that do everything along and go for every monster around. They break after a few hits and never come back. */
	static final class Illusionist extends Form {
		private static final int COPIES = 4, HITS = 5;
		/** How far from the player they look for a fight, and how far one may lead them away. */
		private static final double WATCH = 16, LEASH = 24;

		private static final class Copy {
			Mannequin body;
			/** Where it walks, seen from the player. */
			Vec3 beside;
			int hits, late;
			double fall;
			boolean dead;
			Bot bot;
			LivingEntity prey;
			/** On the way back to the place next to the player. */
			boolean back;
			int wait, side = 1, draw = -1;
		}

		private final List<Copy> copies = new ArrayList<>();
		private boolean rising;

		@Override
		void join(ServerPlayer p) {
			if (copies.isEmpty()) for (int i = 0; i < COPIES; i++) {
				Copy c = new Copy();
				double angle = Math.toRadians(45 + 90 * i - p.getYRot());
				c.beside = new Vec3(Math.sin(angle) * 2.6, 0, Math.cos(angle) * 2.6);
				copies.add(c);
			}
			Run.sound(p, SoundEvents.ILLUSIONER_PREPARE_MIRROR, 1.2F, 1);
			for (Copy c : copies) if (!c.dead) appear(p, c);
			count(p);
		}

		private void count(ServerPlayer p) {
			run.gauge(p, (int) copies.stream().filter(c -> !c.dead).count(), COPIES);
		}

		private Vec3 spot(ServerPlayer p, Vec3 beside) {
			Vec3 goal = p.position().add(beside);
			BlockPos ground = Run.ground(p.level(), (int) Math.floor(goal.x), (int) Math.floor(goal.z), (int) Math.floor(p.getY()), 3, 5);
			return ground == null ? p.position() : new Vec3(goal.x, ground.getY(), goal.z);
		}

		private void appear(ServerPlayer p, Copy c) {
			if (c.body != null && !c.body.isRemoved()) c.body.discard();
			c.body = run.spawn(EntityTypes.MANNEQUIN, p.level(), spot(p, c.beside), m -> {
				m.setComponent(DataComponents.PROFILE, ResolvableProfile.createResolved(p.getGameProfile()));
				m.setHideDescription(true);
				m.setCustomName(p.getDisplayName().copy());
				m.setNoGravity(true);
				m.setYRot(p.getYRot());
				m.setYHeadRot(p.getYHeadRot());
			});
			c.prey = null;
			c.back = false;
			c.draw = -1;
			if (c.body == null) return;
			c.bot = new Bot(run, c.body);
			c.bot.turn = 24;
			c.bot.drop = 5;
			CompoundTag bodies = run.data.getCompoundOrEmpty("bodies");
			bodies.putString(Integer.toString(c.body.getId()), kind);
			run.data.put("bodies", bodies);
			run.match.markDirty();
			Run.particles(p.level(), ParticleTypes.POOF, c.body.position().add(0, 1, 0), 20, 0.4, 0.03);
		}

		@Override
		void tick(ServerPlayer p, boolean pressed) {
			boolean jumped = !rising && !p.onGround() && p.getKnownMovement().y > 0.2;
			rising = !p.onGround() && p.getKnownMovement().y > 0;
			boolean struck = run.swung(p);
			for (Copy c : copies) {
				if (c.dead) continue;
				if (c.body == null || c.body.level() != p.level()) appear(p, c);
				if (c.body == null) continue;
				if (c.body.isRemoved() || !c.body.isAlive()) {
					burst(p, c);
					continue;
				}
				if (c.body.getHealth() < c.body.getMaxHealth()) {
					c.body.setHealth(c.body.getMaxHealth());
					if (++c.hits >= HITS) {
						burst(p, c);
						continue;
					}
					Run.sound(c.body, SoundEvents.ILLUSIONER_HURT, 0.8F, 1);
				}
				dress(p, c.body);
				if (c.wait > 0) c.wait--;
				if (run.every(6) && c.draw < 0 || c.prey != null && !worth(p, c.prey)) hunt(p, c);
				if (c.prey != null) {
					fight(p, c);
					continue;
				}
				if (c.back && home(p, c)) continue;
				walk(p, c, jumped);
				copy(p, c.body);
				if (struck) strike(p, c.body);
			}
			if (run.every(10)) confuse(p);
			if (pressed && rest == 0) swap(p);
		}

		private void walk(ServerPlayer p, Copy c, boolean jumped) {
			Mannequin m = c.body;
			Vec3 way = p.position().add(c.beside).subtract(m.position());
			Vec3 flat = way.multiply(1, 0, 1);
			c.late = flat.length() > 2.5 || Math.abs(way.y) > 4 ? c.late + 1 : 0;
			if (c.late > 30 || way.length() > 14) {
				// Lost behind a wall or down a hole.
				Vec3 to = spot(p, c.beside);
				Run.particles((ServerLevel) m.level(), ParticleTypes.POOF, m.position().add(0, 1, 0), 10, 0.3, 0.02);
				m.teleportTo(to.x, to.y, to.z);
				c.late = 0;
				c.fall = 0;
				return;
			}
			double most = Math.max(0.35, p.getKnownMovement().horizontalDistance() * 1.25);
			if (flat.length() > most) flat = flat.normalize().scale(most);
			boolean floats = p.isInWater() || p.getAbilities().flying || p.isFallFlying() || p.onClimbable();
			if (floats) c.fall = Math.clamp(way.y, -0.4, 0.4);
			else if (m.onGround()) c.fall = jumped || m.horizontalCollision && flat.length() > 0.08 ? 0.42 : -0.08;
			else c.fall = (c.fall - 0.08) * 0.98;
			m.move(MoverType.SELF, new Vec3(flat.x, c.fall, flat.z));
			if (m.verticalCollision && c.fall > 0) c.fall = 0;
			m.resetFallDistance();
		}

		private static void copy(ServerPlayer p, Mannequin m) {
			m.setYRot(p.getYRot());
			m.setYBodyRot(p.yBodyRot);
			m.setYHeadRot(p.getYHeadRot());
			m.setXRot(p.getXRot());
			if (m.getPose() != p.getPose()) m.setPose(p.getPose());
			m.setSprinting(p.isSprinting());
			if (p.isUsingItem() && !m.isUsingItem()) m.startUsingItem(p.getUsedItemHand());
			if (!p.isUsingItem() && m.isUsingItem()) m.stopUsingItem();
		}

		private static void dress(ServerPlayer p, Mannequin m) {
			for (EquipmentSlot slot : EquipmentSlot.values()) {
				if (slot == EquipmentSlot.BODY || slot == EquipmentSlot.SADDLE) continue;
				ItemStack worn = p.getItemBySlot(slot);
				if (!ItemStack.matches(m.getItemBySlot(slot), worn)) m.setItemSlot(slot, worn.copy());
			}
		}

		// -------------------------------------------------------------- fighting

		/** Monsters, whoever is after the player or a copy, and whoever the player has just hit. */
		private boolean worth(ServerPlayer p, LivingEntity e) {
			if (!e.isAlive() || e.isRemoved() || e == p || own(e) || e.level() != p.level() || e.isInvulnerable() || e.isSpectator()) return false;
			if (e.distanceTo(p) > LEASH) return false;
			if (e == p.getLastHurtMob() && p.tickCount - p.getLastHurtMobTimestamp() < 120) return !(e instanceof Mannequin);
			if (!(e instanceof Mob mob)) return false;
			LivingEntity target = mob.getTarget();
			if (target != null && (target == p || own(target))) return true;
			return e instanceof net.minecraft.world.entity.monster.Enemy && !(e instanceof net.minecraft.world.entity.NeutralMob) && e.distanceTo(p) < WATCH;
		}

		private void hunt(ServerPlayer p, Copy c) {
			LivingEntity best = null;
			double least = Double.MAX_VALUE;
			for (LivingEntity e : p.level().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(LEASH), e -> worth(p, e))) {
				if (e != c.prey && !c.bot.sees(e) && !p.hasLineOfSight(e)) continue;
				// Not all of them on the same one, as long as there are others.
				double cost = c.body.distanceTo(e) + e.distanceTo(p) * 0.6 + (e == c.prey ? -6 : 0) + 5 * copies.stream().filter(o -> o != c && !o.dead && o.prey == e).count();
				if (cost >= least) continue;
				least = cost;
				best = e;
			}
			if (best == c.prey) return;
			if (best == null) c.back = true;
			c.prey = best;
			c.draw = -1;
			c.body.stopUsingItem();
			c.body.setPose(net.minecraft.world.entity.Pose.STANDING);
			c.body.setNoGravity(false);
		}

		private void fight(ServerPlayer p, Copy c) {
			Mannequin m = c.body;
			LivingEntity e = c.prey;
			ServerLevel level = p.level();
			m.resetFallDistance();
			double far = m.distanceTo(e), reach = 2.6 + e.getBbWidth() / 2;
			boolean sees = c.bot.sees(e);
			c.bot.look(e.getEyePosition());
			if (shoot(p, c, far, sees)) return;
			c.bot.speed = 0.13;
			if (far < reach + 0.6 && sees) {
				// Around the enemy instead of in front of it, a bit back after every hit.
				if (run.random.nextInt(24) == 0) c.side = -c.side;
				Vec3 d = m.position().subtract(e.position()).multiply(1, 0, 1);
				d = d.lengthSqr() < 1e-3 ? new Vec3(1, 0, 0) : d.normalize();
				c.bot.go(e.position().add(d.scale(c.wait > 8 ? reach + 0.5 : reach - 0.8)).add(new Vec3(-d.z, 0, d.x).scale(c.side)), 0.3);
			} else c.bot.go(e.position(), reach - 0.8);
			c.bot.tick();
			if (c.wait > 0 || far > reach || !sees) return;
			boolean crit = m.onGround() && run.random.nextInt(4) == 0;
			if (crit) m.setDeltaMovement(m.getDeltaMovement().add(0, 0.42, 0));
			c.bot.swing();
			c.wait = 14 + run.random.nextInt(9);
			float amount = e instanceof ServerPlayer ? 1 : (float) Math.max(3, p.getAttributeValue(Attributes.ATTACK_DAMAGE) * 0.6) * (crit ? 1.4F : 1);
			hit(p, m, e, amount, level);
			Run.sound(e, crit ? SoundEvents.PLAYER_ATTACK_CRIT : SoundEvents.PLAYER_ATTACK_STRONG, 0.7F, 1.1F);
			if (crit) Run.particles(level, ParticleTypes.CRIT, e.getBoundingBox().getCenter(), 10, 0.3, 0.3);
		}

		/** The copy gets the anger, the player gets the loot. */
		private void hit(ServerPlayer p, Mannequin m, LivingEntity e, float amount, ServerLevel level) {
			if (!(e instanceof ServerPlayer)) e.setLastHurtByPlayer(p, 100);
			if (!e.hurtServer(level, p.damageSources().mobAttack(m), amount)) return;
			// Nobody else, above all not the player, should hit in vain because of it.
			e.setInvulnerableTime(0);
		}

		/** With a bow in the hand all of them are archers. */
		private boolean shoot(ServerPlayer p, Copy c, double far, boolean sees) {
			Mannequin m = c.body;
			ItemStack bow = m.getMainHandItem();
			if (c.draw < 0) {
				if (!bow.is(Items.BOW) || !sees || far < 4 || c.wait > 0) {
					if (!bow.is(Items.BOW) || far < 4 || !sees) return false;
					c.bot.stay();
					c.bot.tick();
					return true;
				}
				if (behind(p, c)) {
					// Steps aside until nobody is in the way.
					Vec3 d = c.prey.position().subtract(m.position()).multiply(1, 0, 1).normalize();
					c.bot.speed = 0.13;
					c.bot.go(m.position().add(new Vec3(-d.z, 0, d.x).scale(c.side * 2)).add(d.scale(0.8)), 0.3);
					c.bot.tick();
					return true;
				}
				m.startUsingItem(InteractionHand.MAIN_HAND);
				c.draw = 0;
			}
			if (!bow.is(Items.BOW)) {
				c.draw = -1;
				m.stopUsingItem();
				return false;
			}
			c.bot.stay();
			c.bot.tick();
			if (++c.draw < 22) return true;
			m.stopUsingItem();
			c.draw = -1;
			c.wait = 10 + run.random.nextInt(14);
			if (behind(p, c)) return true;
			Vec3 from = m.getEyePosition(), to = c.prey.getBoundingBox().getCenter().add(c.prey.getDeltaMovement().multiply(1, 0, 1).scale(far * 0.3));
			Vec3 aim = to.add(0, far * far * 0.0028, 0).subtract(from);
			ItemStack ammo = new ItemStack(Items.ARROW);
			var arrow = ((net.minecraft.world.item.ArrowItem) Items.ARROW).createArrow(p.level(), ammo, m, bow);
			arrow.pickup = net.minecraft.world.entity.projectile.arrow.AbstractArrow.Pickup.DISALLOWED;
			if (!(c.prey instanceof ServerPlayer)) c.prey.setLastHurtByPlayer(p, 100);
			net.minecraft.world.entity.projectile.Projectile.spawnProjectileUsingShoot(arrow, p.level(), ammo, aim.x, aim.y, aim.z, 2.6F, 3);
			Run.sound(m, SoundEvents.ARROW_SHOOT, 1, 1);
			return true;
		}

		/** Whether an arrow would end in the back of a friend. */
		private boolean behind(ServerPlayer p, Copy c) {
			Vec3 from = c.body.getEyePosition(), to = c.prey.getBoundingBox().getCenter();
			if (p.getBoundingBox().inflate(0.5).clip(from, to).isPresent()) return true;
			return copies.stream().anyMatch(o -> o != c && !o.dead && o.body != null && o.body.getBoundingBox().inflate(0.5).clip(from, to).isPresent());
		}

		/** Runs back to its place. False once it is there. */
		private boolean home(ServerPlayer p, Copy c) {
			Mannequin m = c.body;
			Vec3 to = spot(p, c.beside);
			m.resetFallDistance();
			if (m.position().distanceTo(to) < 1.4 || m.distanceTo(p) > LEASH || ++c.late > 100) {
				c.back = false;
				c.late = 0;
				c.fall = 0;
				c.bot.stay();
				m.setNoGravity(true);
				m.setDeltaMovement(Vec3.ZERO);
				return false;
			}
			c.bot.speed = 0.14;
			c.bot.go(to, 1);
			c.bot.tick();
			return true;
		}

		/** What stands in front of a copy feels it, but only a little. */
		private void strike(ServerPlayer p, Mannequin m) {
			m.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, true);
			ServerLevel level = p.level();
			Vec3 eye = m.getEyePosition(), end = eye.add(p.getLookAngle().scale(3));
			for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(eye, end).inflate(0.5), e -> e != p && e.isAlive() && !e.isSpectator() && !own(e))) {
				if (e.getBoundingBox().inflate(0.3).clip(eye, end).isEmpty()) continue;
				hit(p, m, e, e instanceof ServerPlayer ? 1 : 3, level);
				return;
			}
		}

		private boolean own(LivingEntity e) {
			return copies.stream().anyMatch(c -> c.body == e);
		}

		/** Whoever hunts the player picks one of the five, and every now and then another one. */
		private void confuse(ServerPlayer p) {
			List<Mannequin> alive = copies.stream().filter(c -> !c.dead && c.body != null && c.body.isAlive()).map(c -> c.body).toList();
			if (alive.isEmpty()) return;
			for (Mob mob : Run.mobs(p.level(), p.position(), 28)) {
				LivingEntity target = mob.getTarget();
				if (target == null || target != p && !own(target) || run.random.nextInt(target == p ? 2 : 14) != 0) continue;
				int pick = run.random.nextInt(alive.size() + 1);
				mob.setTarget(pick == alive.size() ? p : alive.get(pick));
			}
		}

		/** Changes places with the copy that is closest to the crosshair. */
		private void swap(ServerPlayer p) {
			Vec3 look = p.getLookAngle();
			Copy with = copies.stream().filter(c -> !c.dead && c.body != null && c.body.isAlive())
					.max(java.util.Comparator.comparingDouble(c -> c.body.position().subtract(p.position()).normalize().dot(look))).orElse(null);
			if (with == null) {
				run.say(p, "alone");
				return;
			}
			rest = 12;
			Vec3 mine = p.position(), other = with.body.position(), way = other.subtract(mine);
			for (Vec3 at : List.of(mine, other)) Run.particles(p.level(), ParticleTypes.POOF, at.add(0, 0.4, 0), 14, 0.35, 0.03);
			p.teleportTo(other.x, other.y, other.z);
			p.resetFallDistance();
			with.body.teleportTo(mine.x, mine.y, mine.z);
			// Nobody else moves, otherwise everybody could see who it was.
			for (Copy c : copies) c.beside = (c == with ? mine : mine.add(c.beside)).subtract(other).multiply(1, 0, 1);
			Run.sound(p, SoundEvents.ILLUSIONER_MIRROR_MOVE, 1, 1.2F);
			for (Mob mob : Run.mobs(p.level(), p.position(), 28)) if (mob.getTarget() == p) mob.setTarget(with.body);
		}

		private void burst(ServerPlayer p, Copy c) {
			c.dead = true;
			ServerLevel level = (ServerLevel) c.body.level();
			Vec3 at = c.body.position().add(0, 1, 0);
			Run.particles(level, Run.dust(Blocks.GLASS.defaultBlockState()), at, 60, 0.4, 0.25);
			Run.particles(level, ParticleTypes.POOF, at, 40, 0.4, 0.12);
			Run.particles(level, ParticleTypes.WITCH, at, 30, 0.5, 0.2);
			Run.sound(level, at, SoundEvents.ILLUSIONER_DEATH, 1, 1.4F);
			Run.sound(level, at, Run.named("block.glass.break"), 1.4F, 0.8F);
			c.body.discard();
			count(p);
		}

		@Override
		float dealt(ServerPlayer p, LivingEntity victim, DamageSource source, float amount) {
			return own(victim) ? 0 : amount;
		}

		@Override
		void stop(ServerPlayer p) {
			copies.forEach(c -> {
				if (c.body != null) c.body.discard();
			});
		}
	}

	// ------------------------------------------------------------------ headless

	/** Throws its own head and is the head until the bones have caught up. */
	static final class Headless extends Form {
		static final int WHOLE = 0, FLYING = 1, SKULL = 2, HALF = 3;
		/** Ticks from the landing until half and until all of the bones are there. */
		static final int LEGS = 14, ALL = 28;
		/** A skull to the face kills a zombie. The bony fists hit like a good sword. */
		private static final int THROW = 26, FISTS = 7;
		private int phase, since;
		private final List<UUID> hit = new ArrayList<>();

		@Override
		String body() {
			return phase == WHOLE ? "headless" : phase == HALF ? "bones" : "skull";
		}

		@Override
		void join(ServerPlayer p) {
			set(p, WHOLE);
			Run.sound(p, SoundEvents.SKELETON_AMBIENT, 1, 1);
		}

		private void set(ServerPlayer p, int to) {
			phase = to;
			since = 0;
			CompoundTag heads = run.data.getCompoundOrEmpty("heads");
			heads.putInt(Integer.toString(p.getId()), to);
			run.data.put("heads", heads);
			run.match.markDirty();
			Shape.become(p, body());
			run.multiply(p, Attributes.MOVEMENT_SPEED, to == WHOLE ? 1 : to == SKULL ? 0.35 : 0);
			run.multiply(p, Attributes.JUMP_STRENGTH, to == WHOLE ? 1 : 0);
			run.add(p, Attributes.ATTACK_DAMAGE, FISTS);
		}

		private void send(ServerPlayer p, String anim) {
			CompoundTag tag = Run.at(p.position());
			tag.putInt("entity", p.getId());
			tag.putString("anim", anim);
			tag.putFloat("yaw", p.yBodyRot);
			run.showAll("form", tag);
		}

		@Override
		void tick(ServerPlayer p, boolean pressed) {
			ServerLevel level = p.level();
			since++;
			switch (phase) {
				case WHOLE -> {
					run.gauge(p, 30 - rest, 30);
					if (!pressed || rest > 0) return;
					Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
					send(p, "behead");
					hit.clear();
					set(p, FLYING);
					// From where the head was, not from between the feet.
					p.teleportTo(eye.x, eye.y - 0.27, eye.z);
					run.launch(p, look.scale(1.75).add(0, 0.28, 0));
					Run.sound(p, SoundEvents.SKELETON_HURT, 1, 0.8F);
					Run.sound(p, SoundEvents.SNOWBALL_THROW, 1.2F, 0.6F);
				}
				case FLYING -> {
					p.resetFallDistance();
					Vec3 v = p.getKnownMovement();
					if (since > 1) for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().expandTowards(v).inflate(0.35), e -> e != p && e.isAlive() && !hit.contains(e.getUUID()))) {
						hit.add(e.getUUID());
						e.hurtServer(level, p.damageSources().playerAttack(p), e instanceof ServerPlayer ? 6 : THROW);
						run.push(e, v.multiply(1, 0, 1).normalize().scale(1.1).add(0, 0.4, 0));
						// Straight through whoever does not survive it, back from everybody else.
						if (e.isAlive()) run.launch(p, new Vec3(-v.x * 0.25, 0.4, -v.z * 0.25));
						Run.sound(e, Run.named("block.bone_block.break"), 1.4F, 0.8F);
						Run.particles(level, ParticleTypes.CRIT, p.position(), 20, 0.3, 0.3);
					}
					if (since > 3 && (p.onGround() || p.isInWater()) || since > 100) {
						set(p, SKULL);
						Run.sound(p, Run.named("block.bone_block.fall"), 1.4F, 1.2F);
						if (room(p)) send(p, "gather");
						else since = -1;
					}
				}
				case SKULL -> {
					p.resetFallDistance();
					if (since == 0) {
						// No room to stand: rolls on until there is some.
						if (room(p)) send(p, "gather");
						else since = -1;
						return;
					}
					if (since == 1) run.multiply(p, Attributes.MOVEMENT_SPEED, 0);
					if (since % 5 == 4) Run.sound(p, SoundEvents.SKELETON_STEP, 1.2F, 1 + since * 0.02F);
					if (since >= LEGS) set(p, HALF);
				}
				default -> {
					p.resetFallDistance();
					if (since % 5 == 4) Run.sound(p, SoundEvents.SKELETON_STEP, 1.2F, 1.3F + since * 0.02F);
					if (since < ALL - LEGS) return;
					set(p, WHOLE);
					rest = 30;
					Run.sound(p, Run.named("block.bone_block.place"), 1.4F, 0.9F);
					Run.particles(level, Run.dust(Blocks.BONE_BLOCK.defaultBlockState()), p.position().add(0, 1, 0), 30, 0.3, 0.1);
				}
			}
		}

		private static boolean room(ServerPlayer p) {
			return p.level().noBlockCollision(p, new AABB(-0.3, 0.02, -0.3, 0.3, 1.8, 0.3).move(p.position()));
		}

		@Override
		float taken(ServerPlayer p, DamageSource source, float amount) {
			return phase != WHOLE && source.is(DamageTypeTags.IS_FALL) ? 0 : amount;
		}
	}

	// ------------------------------------------------------------------ sulfur cube

	/** What a block inside does. The groups are the ones of the sulfur cube in the game, a few blocks have their own idea. */
	private record Trait(String name, double hearts, double taken, double speed, double jump, double bounce, double grip, double gravity, double firm) {
		static final Trait NONE = new Trait("none", 0, 1, 1, 1, 0, 1, 1, 0);

		static Trait of(BlockState state) {
			ItemStack stack = new ItemStack(state.getBlock());
			Block b = state.getBlock();
			float tough = b.getExplosionResistance();
			if (stack.is(ItemTags.SULFUR_CUBE_ARCHETYPE_EXPLOSIVE)) return new Trait("tnt", 0, 0.5, 1.5, 1.2, 0.5, 0.3, 1, 0);
			if (b == Blocks.SLIME_BLOCK) return new Trait("slime", 2, 0.7, 1.1, 1.6, 1, 0.5, 1, 0);
			Trait own = special(b, BuiltInRegistries.BLOCK.getKey(b).getPath());
			if (own != null) return own;
			if (stack.is(ItemTags.SULFUR_CUBE_ARCHETYPE_STICKY) || b == Blocks.HONEY_BLOCK) return new Trait("honey", 4, 0.8, 0.8, 1, 0, 2, 1, 0.5);
			if (stack.is(ItemTags.SULFUR_CUBE_ARCHETYPE_HOT)) return new Trait("magma", 2, 0.8, 1.1, 1.1, 0.4, 0.5, 1, 0);
			if (stack.is(ItemTags.SULFUR_CUBE_ARCHETYPE_COLD)) return new Trait("blue_ice", 2, 0.9, 1.9, 1, 0.1, 0.04, 1, 0.3);
			if (stack.is(ItemTags.SULFUR_CUBE_ARCHETYPE_FAST_SLIDING) || state.is(BlockTags.ICE)) return new Trait("ice", 1, 0.9, 1.6, 1, 0.1, 0.05, 1, 0.3);
			if (stack.is(ItemTags.SULFUR_CUBE_ARCHETYPE_SLOW_SLIDING)) return new Trait("mushroom", 4, 0.9, 0.9, 1.2, 0.1, 0.12, 1, 0.5);
			if (stack.is(ItemTags.SULFUR_CUBE_ARCHETYPE_LIGHT)) return new Trait("wool", 1, 1, 1.1, 1.5, 0.5, 0.6, 0.22, 0);
			if (stack.is(ItemTags.SULFUR_CUBE_ARCHETYPE_HIGH_RESISTANCE)) return new Trait("soul", 6, 0.75, 0.8, 1, 0.1, 1, 1, 1);
			if (b == Blocks.CACTUS) return new Trait("cactus", 1, 0.9, 1, 1, 0.1, 1, 1, 0);
			if (b == Blocks.REDSTONE_BLOCK) return new Trait("redstone", 1, 1, 2.4, 1.5, 0, 1, 1, 0);
			String id = BuiltInRegistries.BLOCK.getKey(b).getPath();
			if (id.contains("glass")) return new Trait("glass", 0, 1.5, 1.3, 1.1, 0, 1, 1, 0);
			if (tough >= 1000) return new Trait("obsidian", 20, 0.25, 0.7, 0.9, 0, 1, 1.2, 1);
			if (b instanceof net.minecraft.world.level.block.FallingBlock) return new Trait("sand", 2, 0.8, 0.9, 1.35, 0, 1, 1.9, 0.6);
			if (b == Blocks.DIAMOND_BLOCK || b == Blocks.EMERALD_BLOCK) return new Trait("metal", 14, 0.45, 1, 1, 0.1, 0.8, 1, 0.8);
			if (stack.is(ItemTags.SULFUR_CUBE_ARCHETYPE_SLOW_FLAT)) return new Trait("metal", state.is(BlockTags.MINEABLE_WITH_PICKAXE) && b.defaultDestroyTime() >= 5 ? 10 : 6, 0.55, 0.8, 0.9, 0.15, 0.6, 1.2, 0.9);
			if (stack.is(ItemTags.SULFUR_CUBE_ARCHETYPE_FAST_FLAT)) return new Trait("fast", 1, 1, 1.9, 1.1, 0.3, 0.35, 1, 0);
			if (stack.is(ItemTags.SULFUR_CUBE_ARCHETYPE_BOUNCY)) return new Trait("wood", 2, 0.9, 1.15, 1.35, 0.85, 0.5, 1, 0);
			if (stack.is(ItemTags.SULFUR_CUBE_ARCHETYPE_SLOW_BOUNCY) || tough >= 3) return new Trait("stone", Math.clamp(Math.round(tough), 3, 10), 0.7, 0.9, 1.1, 0.45, 0.6, 1, 0.5);
			return new Trait("dirt", 2, 0.9, 1.1, 1.15, 0.45, 0.6, 1, 0);
		}

		/** Blocks with an idea of their own, or null. */
		private static Trait special(Block b, String id) {
			if (b == Blocks.GOLD_BLOCK || b == Blocks.RAW_GOLD_BLOCK || b == Blocks.GILDED_BLACKSTONE) return new Trait("gold", 4, 0.8, 1.2, 1.1, 0.1, 0.8, 1, 0.5);
			if (b == Blocks.DIAMOND_BLOCK) return new Trait("diamond", 12, 0.4, 1, 1, 0.1, 0.8, 1, 0.8);
			if (b == Blocks.EMERALD_BLOCK) return new Trait("emerald", 6, 0.7, 1.2, 1.1, 0.2, 0.8, 1, 0.3);
			if (b == Blocks.LAPIS_BLOCK || b == Blocks.BOOKSHELF) return new Trait("wisdom", 2, 0.9, 1.1, 1.4, 0.7, 0.7, 1, 0);
			if (b == Blocks.COAL_BLOCK) return new Trait("coal", 3, 0.8, 1.1, 1.1, 0.2, 0.7, 1, 0.3);
			if (id.contains("copper") && !id.endsWith("_ore")) return new Trait("copper", 4, 0.75, 1, 1, 0.1, 0.8, 1, 0.6);
			if (b == Blocks.SPONGE || b == Blocks.WET_SPONGE) return new Trait("sponge", 2, 0.8, 1.2, 1.3, 0.6, 0.8, 1, 0);
			if (b == Blocks.PUMPKIN || b == Blocks.CARVED_PUMPKIN || b == Blocks.JACK_O_LANTERN) return new Trait("pumpkin", 2, 0.9, 1.2, 1.1, 0.3, 0.6, 1, 0);
			if (b == Blocks.MELON) return new Trait("melon", 3, 0.9, 1.1, 1.2, 0.4, 0.6, 1, 0);
			if (b == Blocks.HAY_BLOCK) return new Trait("hay", 3, 0.8, 1, 1.2, 0.4, 0.8, 1, 0);
			if (b == Blocks.GLOWSTONE || b == Blocks.SEA_LANTERN || b == Blocks.SHROOMLIGHT || b == Blocks.REDSTONE_LAMP || id.endsWith("froglight")) return new Trait("glow", 2, 0.9, 1.3, 1.2, 0.3, 0.6, 1, 0);
			if (b == Blocks.AMETHYST_BLOCK || b == Blocks.BUDDING_AMETHYST) return new Trait("amethyst", 3, 0.8, 1.1, 1.2, 0.3, 0.6, 1, 0.2);
			if (b == Blocks.SCULK) return new Trait("sculk", 8, 0.7, 0.9, 1, 0, 1, 1, 0.8);
			if (b == Blocks.NETHERRACK || b == Blocks.CRIMSON_NYLIUM || b == Blocks.WARPED_NYLIUM) return new Trait("netherrack", 2, 0.9, 1.4, 1.2, 0.3, 0.5, 1, 0);
			if (id.contains("end_stone") || id.contains("purpur")) return new Trait("end", 2, 1, 1.2, 1.3, 0.3, 0.6, 0.6, 0);
			if (b == Blocks.MOSS_BLOCK || b == Blocks.PALE_MOSS_BLOCK || id.endsWith("_leaves")) return new Trait("green", 2, 0.9, 1.2, 1.3, 0.5, 0.6, 0.7, 0);
			if (b == Blocks.NOTE_BLOCK) return new Trait("note", 2, 0.9, 1.2, 1.5, 0.8, 0.5, 1, 0);
			if (b == Blocks.SNOW_BLOCK) return new Trait("snow", 2, 0.9, 1.5, 1.1, 0.2, 0.15, 1, 0);
			if (b == Blocks.BONE_BLOCK) return new Trait("bone", 5, 0.7, 1.1, 1.1, 0.3, 0.6, 1, 0.4);
			return null;
		}
	}

	static final class Sulfur extends Form {
		private static final Set<String> TALK = Set.of("gold", "diamond", "emerald", "wisdom", "coal", "copper", "sponge", "pumpkin", "melon", "hay", "glow", "amethyst", "sculk", "netherrack", "end", "green", "note", "snow", "bone",
				"tnt", "slime", "honey", "magma", "blue_ice", "ice", "mushroom", "wool", "soul", "cactus", "redstone", "glass", "obsidian", "sand", "metal", "fast", "wood", "stone", "dirt");
		private static final int FUSE = 70;
		private BlockState eaten;
		private Trait trait = Trait.NONE;
		private int fuse;
		private boolean air;
		private double fall;

		@Override
		void join(ServerPlayer p) {
			eaten = null;
			become(p, Trait.NONE);
			Run.sound(p, SoundEvents.SULFUR_CUBE_SQUISH, 1, 1);
		}

		private void become(ServerPlayer p, Trait t) {
			trait = t;
			fuse = 0;
			CompoundTag loads = run.data.getCompoundOrEmpty("loads");
			String key = Integer.toString(p.getId());
			if (eaten == null) loads.remove(key);
			else loads.putInt(key, Block.getId(eaten));
			run.data.put("loads", loads);
			run.match.markDirty();
			float before = p.getMaxHealth();
			run.add(p, Attributes.MAX_HEALTH, t.hearts * 2);
			if (p.getMaxHealth() > before) p.heal(p.getMaxHealth() - before);
			if (p.getHealth() > p.getMaxHealth()) p.setHealth(p.getMaxHealth());
			run.multiply(p, Attributes.MOVEMENT_SPEED, t.speed);
			run.multiply(p, Attributes.JUMP_STRENGTH, t.jump);
			run.add(p, Attributes.BOUNCINESS, t.bounce);
			run.multiply(p, Attributes.FRICTION_MODIFIER, t.grip);
			run.multiply(p, Attributes.GRAVITY, t.gravity);
			run.add(p, Attributes.KNOCKBACK_RESISTANCE, t.firm);
			run.add(p, Attributes.STEP_HEIGHT, 0.5);
			run.add(p, Attributes.WATER_MOVEMENT_EFFICIENCY, 0.5);
		}

		@Override
		void tick(ServerPlayer p, boolean pressed) {
			if (pressed && rest == 0 && fuse == 0) eat(p);
			ServerLevel level = p.level();
			if (!p.onGround()) {
				air = true;
				fall = Math.max(fall, p.fallDistance);
			} else if (air) {
				air = false;
				land(p, level);
				fall = 0;
			}
			if (eaten == null) return;
			AABB near = p.getBoundingBox().inflate(0.35);
			switch (trait.name) {
				case "tnt" -> {
					if (fuse == 0) fuse = FUSE;
					if (--fuse == 0) blow(p, level);
					else if (fuse % 10 == 0) Run.sound(p, Run.named("block.note_block.hat"), 1, 2 - fuse / (float) FUSE);
					if (fuse > 0) Run.particles(level, ParticleTypes.SMOKE, p.position().add(0, 1.6, 0), 2, 0.1, 0.02);
				}
				case "slime" -> {
					for (LivingEntity e : others(p, near)) {
						run.push(e, away(p, e).scale(1.3).add(0, 0.55, 0));
						Run.sound(e, SoundEvents.SLIME_ATTACK, 1, 1);
					}
				}
				case "magma" -> {
					p.clearFire();
					if (run.every(5)) Run.particles(level, ParticleTypes.FLAME, p.position().add(0, 0.7, 0), 5, 0.6, 0.02);
					if (run.every(10)) for (LivingEntity e : others(p, near)) {
						e.igniteForSeconds(4);
						e.hurtServer(level, p.damageSources().playerAttack(p), 4);
					}
				}
				case "cactus" -> {
					if (run.every(10)) for (LivingEntity e : others(p, near)) {
						e.hurtServer(level, p.damageSources().thorns(p), 4);
						run.push(e, away(p, e).scale(0.4).add(0, 0.2, 0));
					}
				}
				case "blue_ice" -> {
					freeze(p, level);
					if (run.every(10)) for (LivingEntity e : others(p, near)) e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 60, 3), p);
				}
				case "ice" -> {
					// Slides right through whoever stands in the way.
					double v = p.getKnownMovement().horizontalDistance();
					if (v > 0.3 && run.every(4)) for (LivingEntity e : others(p, near)) {
						e.hurtServer(level, p.damageSources().playerAttack(p), 5);
						run.push(e, away(p, e).scale(0.9).add(0, 0.35, 0));
					}
				}
				case "mushroom" -> {
					if (run.every(30)) p.heal(1);
				}
				case "soul" -> {
					if (run.every(20)) for (Mob e : Run.monsters(level, p.position(), 6)) e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 40, 4), p);
					if (run.every(6)) Run.particles(level, ParticleTypes.SOUL, p.position().add(0, 0.3, 0), 2, 1.5, 0.02);
				}
				case "glass" -> {
					// Nobody sees a pane of glass.
					for (Mob e : Run.mobs(level, p.position(), 32)) if (e.getTarget() == p) e.setTarget(null);
				}
				default -> special(p, level);
			}
		}

		/** The blocks with an idea of their own. */
		private void special(ServerPlayer p, ServerLevel level) {
			Vec3 middle = p.position().add(0, 0.7, 0);
			switch (trait.name) {
				case "gold" -> {
					for (var e : level.getEntities(p, p.getBoundingBox().inflate(9), e -> e instanceof ItemEntity || e instanceof net.minecraft.world.entity.ExperienceOrb)) {
						Vec3 way = middle.subtract(e.position());
						if (way.length() > 0.8) e.setDeltaMovement(way.normalize().scale(Math.min(0.55, 0.18 + 0.8 / way.length())));
						e.needsSync = true;
						if (run.every(4)) Run.particles(level, ParticleTypes.WAX_ON, e.position().add(0, 0.2, 0), 1, 0.1, 0);
					}
				}
				case "coal" -> {
					if (run.every(2)) Run.particles(level, ParticleTypes.LARGE_SMOKE, middle, 4, 0.9, 0.02);
					if (run.every(10)) for (Mob e : Run.monsters(level, p.position(), 6)) {
						// Blind monsters do not find anybody.
						e.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 40, 0), p);
						e.setTarget(null);
						e.getNavigation().stop();
					}
				}
				case "copper" -> {
					if (run.every(4)) Run.particles(level, ParticleTypes.ELECTRIC_SPARK, middle, 3, 0.7, 0.1);
					if (!run.every(50)) return;
					Run.monsters(level, p.position(), 14).stream().filter(p::hasLineOfSight).min(java.util.Comparator.comparingDouble(e -> e.distanceToSqr(p))).ifPresent(e -> {
						var bolt = EntityTypes.LIGHTNING_BOLT.create(level, net.minecraft.world.entity.EntitySpawnReason.EVENT);
						if (bolt != null) {
							bolt.snapTo(e.getX(), e.getY(), e.getZ());
							bolt.setVisualOnly(true);
							level.addFreshEntity(bolt);
						}
						e.hurtServer(level, p.damageSources().playerAttack(p), 12);
					});
				}
				case "sponge" -> {
					p.setAirSupply(p.getMaxAirSupply());
					if (!run.every(2)) return;
					BlockPos at = BlockPos.containing(middle);
					boolean any = false;
					for (BlockPos pos : BlockPos.betweenClosed(at.offset(-4, -4, -4), at.offset(4, 4, 4))) {
						if (pos.distSqr(at) > 18 || !level.getBlockState(pos).is(Blocks.WATER)) continue;
						// It comes back behind the cube.
						run.place(level, pos.immutable(), Blocks.AIR.defaultBlockState(), 60);
						any = true;
					}
					if (any && run.every(8)) Run.sound(p, SoundEvents.SPONGE_ABSORB, 0.7F, 1);
				}
				case "pumpkin" -> {
					if (run.every(5)) for (Mob e : Run.monsters(level, p.position(), 11)) {
						Vec3 to = e.position().add(away(p, e).scale(8));
						e.setTarget(null);
						e.getNavigation().moveTo(to.x, to.y, to.z, 1.5);
						if (run.random.nextInt(4) == 0) Run.particles(level, ParticleTypes.SPLASH, e.getEyePosition(), 6, 0.2, 0.1);
					}
				}
				case "melon" -> {
					if (run.every(30)) for (ServerPlayer o : level.players()) if (o.distanceTo(p) < 8 && o.getFoodData().needsFood()) {
						o.getFoodData().eat(2, 0.5F);
						Run.sound(o, SoundEvents.GENERIC_EAT, 0.6F, 1.2F);
						Run.particles(level, Run.dust(eaten), middle, 8, 0.5, 0.1);
					}
				}
				case "hay" -> {
					if (run.every(10)) for (Mob e : Run.mobs(level, p.position(), 20)) if (e instanceof net.minecraft.world.entity.animal.Animal && e.distanceTo(p) > 2.5) {
						e.getNavigation().moveTo(p, 1.4);
						if (run.random.nextInt(8) == 0) Run.particles(level, ParticleTypes.HEART, e.getEyePosition().add(0, 0.4, 0), 1, 0.1, 0);
					}
				}
				case "glow" -> {
					if (run.every(20)) for (Mob e : Run.mobs(level, p.position(), 40)) e.addEffect(new MobEffectInstance(MobEffects.GLOWING, 40, 0, false, false));
					if (run.every(6)) Run.particles(level, ParticleTypes.END_ROD, middle, 1, 0.7, 0.01);
				}
				case "amethyst" -> {
					if (!run.every(60)) return;
					for (int i = 0; i < 40; i++) Run.particles(level, ParticleTypes.WITCH, middle.add(Math.cos(i * 0.157) * 5, -0.3, Math.sin(i * 0.157) * 5), 1, 0.05, 0);
					Run.sound(p, SoundEvents.AMETHYST_BLOCK_RESONATE, 2, 1);
					Run.sound(p, Run.named("block.amethyst_cluster.break"), 1, 0.7F);
					for (Mob e : Run.monsters(level, p.position(), 5.5)) {
						e.hurtServer(level, p.damageSources().playerAttack(p), 7);
						run.push(e, away(p, e).scale(0.5).add(0, 0.25, 0));
					}
				}
				case "sculk" -> {
					if (run.every(8)) Run.particles(level, ParticleTypes.SCULK_SOUL, middle, 1, 0.6, 0.02);
					if (!run.every(80)) return;
					Vec3 look = p.getLookAngle(), from = p.getEyePosition();
					for (int i = 1; i < 14; i++) Run.farParticles(level, ParticleTypes.SONIC_BOOM, from.add(look.scale(i)), 1, 0, 0);
					Run.sound(p, SoundEvents.WARDEN_SONIC_BOOM, 1.2F, 1.1F);
					for (LivingEntity e : others(p, p.getBoundingBox().expandTowards(look.scale(14)).inflate(1.5))) {
						Vec3 to = e.getBoundingBox().getCenter().subtract(from);
						double along = to.dot(look);
						if (along < 0 || along > 14 || to.subtract(look.scale(along)).length() > 1.7) continue;
						e.hurtServer(level, p.damageSources().sonicBoom(p), e instanceof ServerPlayer ? 4 : 14);
						run.push(e, look.multiply(1, 0, 1).scale(1.1).add(0, 0.35, 0));
					}
				}
				case "netherrack" -> {
					p.clearFire();
					BlockPos behind = BlockPos.containing(p.position().subtract(p.getKnownMovement().multiply(1, 0, 1).normalize().scale(1.3)).add(0, 0.2, 0));
					if (p.onGround() && run.every(2) && p.getKnownMovement().horizontalDistance() > 0.08 && level.getBlockState(behind).isAir() && level.getBlockState(behind.below()).isFaceSturdy(level, behind.below(), net.minecraft.core.Direction.UP)
							&& !level.getBlockState(behind.below()).ignitedByLava()) run.place(level, behind, Blocks.FIRE.defaultBlockState(), 70);
				}
				case "green" -> {
					if (!run.every(4)) return;
					BlockPos pos = p.blockPosition().offset(run.random.nextInt(7) - 3, run.random.nextInt(3) - 1, run.random.nextInt(7) - 3);
					BlockState state = level.getBlockState(pos);
					if (!(state.getBlock() instanceof net.minecraft.world.level.block.BonemealableBlock plant) || !plant.isValidBonemealTarget(level, pos, state, net.minecraft.world.level.block.BonemealSource.INTERACTION)) return;
					plant.performBonemeal(level, level.getRandom(), pos, state, net.minecraft.world.level.block.BonemealSource.INTERACTION);
					Run.particles(level, ParticleTypes.HAPPY_VILLAGER, Vec3.atCenterOf(pos), 8, 0.5, 0);
				}
				case "snow" -> {
					if (run.every(3)) Run.particles(level, ParticleTypes.SNOWFLAKE, middle, 2, 0.6, 0.02);
					if (!run.every(9)) return;
					Run.monsters(level, p.position(), 13).stream().filter(p::hasLineOfSight).min(java.util.Comparator.comparingDouble(e -> e.distanceToSqr(p))).ifPresent(e -> {
						var ball = new net.minecraft.world.entity.projectile.throwableitemprojectile.Snowball(level, p, new ItemStack(Items.SNOWBALL));
						Vec3 to = e.getEyePosition().subtract(ball.position());
						ball.shoot(to.x, to.y + to.horizontalDistance() * 0.1, to.z, 1.9F, 2);
						level.addFreshEntity(ball);
						Run.sound(p, SoundEvents.SNOWBALL_THROW, 0.7F, 0.9F);
						e.hurtServer(level, p.damageSources().thrown(ball, p), 3);
						e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 60, 1), p);
					});
				}
				case "bone" -> {
					for (Mob e : Run.mobs(level, p.position(), 32)) if (e.getTarget() == p && e.is(net.minecraft.tags.EntityTypeTags.UNDEAD)) e.setTarget(null);
				}
				default -> {
				}
			}
		}

		private List<LivingEntity> others(ServerPlayer p, AABB box) {
			return p.level().getEntitiesOfClass(LivingEntity.class, box, e -> e != p && e.isAlive() && !e.isSpectator());
		}

		private static Vec3 away(ServerPlayer p, LivingEntity e) {
			Vec3 way = e.position().subtract(p.position()).multiply(1, 0, 1);
			return way.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : way.normalize();
		}

		private void land(ServerPlayer p, ServerLevel level) {
			if (fall < 0.5) return;
			run.anim(p, "squish");
			Run.sound(p, eaten == null ? SoundEvents.SULFUR_CUBE_SQUISH : SoundEvents.SULFUR_CUBE_BOUNCE, 0.8F, 1);
			Run.particles(level, eaten == null ? ParticleTypes.SULFUR_CUBE_GOO : Run.dust(eaten), p.position().add(0, 0.1, 0), 14, 0.6, 0.1);
			if (trait.name.equals("wisdom")) {
				net.minecraft.world.entity.ExperienceOrb.award(level, p.position().add(0, 0.3, 0), 2);
				Run.particles(level, ParticleTypes.ENCHANT, p.position().add(0, 1, 0), 20, 0.6, 0.4);
			}
			if (trait.name.equals("note")) {
				Run.sound(p, SoundEvents.NOTE_BLOCK_BASEDRUM.value(), 2, 0.8F);
				for (float pitch : new float[]{0.84F, 1.06F, 1.26F}) Run.sound(p, SoundEvents.NOTE_BLOCK_PLING.value(), 1, pitch);
				Run.particles(level, ParticleTypes.NOTE, p.position().add(0, 1.2, 0), 12, 1.2, 1);
				for (LivingEntity e : others(p, p.getBoundingBox().inflate(5, 1.5, 5))) if (e.onGround()) {
					run.push(e, new Vec3(0, 0.95, 0));
					if (e instanceof ServerPlayer o) run.softLanding(o, 80);
				}
			}
			// Sand and metal come down like a hammer.
			if (fall < 1.4 || !trait.name.equals("sand") && !trait.name.equals("metal") && !trait.name.equals("obsidian")) return;
			for (LivingEntity e : others(p, p.getBoundingBox().inflate(3, 1, 3))) {
				e.hurtServer(level, p.damageSources().playerAttack(p), (float) Math.min(24, 5 + fall * 2) * (e instanceof ServerPlayer ? 0.4F : 1));
				run.push(e, away(p, e).scale(0.7).add(0, 0.45, 0));
			}
			Run.sound(p, SoundEvents.MACE_SMASH_GROUND_HEAVY, 1, 0.9F);
			Run.particles(level, Run.dust(level.getBlockState(p.getOnPos())), p.position().add(0, 0.2, 0), 90, 1.6, 0.2);
		}

		private void freeze(ServerPlayer p, ServerLevel level) {
			BlockPos below = BlockPos.containing(p.getX(), p.getY() - 0.4, p.getZ());
			for (BlockPos pos : BlockPos.betweenClosed(below.offset(-3, 0, -3), below.offset(3, 0, 3))) {
				if (pos.distSqr(below) > 10 || !level.getFluidState(pos).isSource() || !level.getBlockState(pos).is(Blocks.WATER) || !level.getBlockState(pos.above()).isAir()) continue;
				level.setBlock(pos, Blocks.FROSTED_ICE.defaultBlockState(), 3);
				level.scheduleTick(pos.immutable(), Blocks.FROSTED_ICE, 60 + run.random.nextInt(60));
			}
		}

		private void eat(ServerPlayer p) {
			ServerLevel level = p.level();
			HitResult hit = p.pick(p.blockInteractionRange() + 0.5, 0, false);
			if (!(hit instanceof BlockHitResult block) || hit.getType() == HitResult.Type.MISS) {
				if (eaten == null) return;
				spit(p);
				become(p, Trait.NONE);
				rest = 10;
				return;
			}
			BlockPos pos = block.getBlockPos();
			BlockState state = level.getBlockState(pos);
			if (!Fling.loose(level, pos, state, 1000) || state.hasBlockEntity() || state.getCollisionShape(level, pos).isEmpty()) {
				run.say(p, "stuck");
				Run.sound(p, SoundEvents.SHIELD_BLOCK, 0.7F, 0.6F);
				return;
			}
			rest = 12;
			spit(p);
			CompoundTag tag = Run.at(Vec3.atCenterOf(pos));
			tag.putInt("entity", p.getId());
			tag.putString("anim", "eat");
			tag.putInt("block", Block.getId(state));
			run.showAll("form", tag);
			Fling.take(level, pos);
			eaten = state;
			become(p, Trait.of(state));
			Run.sound(p, SoundEvents.SULFUR_CUBE_ABSORB, 1.4F, 1);
			Run.particles(level, Run.dust(state), Vec3.atCenterOf(pos), 30, 0.4, 0.1);
			if (trait.name.equals("tnt")) Run.sound(p, SoundEvents.TNT_PRIMED, 1.2F, 1);
			if (TALK.contains(trait.name)) p.sendOverlayMessage(Component.translatable("event.lockout.be_sulfur." + trait.name, new ItemStack(state.getBlock()).getHoverName(), (int) trait.hearts).withColor(0xFFE86A));
		}

		@Override
		void kill(ServerPlayer p, LivingEntity victim) {
			if (!trait.name.equals("emerald")) return;
			Run.drop(p.level(), victim.position().add(0, 0.5, 0), new ItemStack(Items.EMERALD, 1 + run.random.nextInt(3)));
			Run.particles(p.level(), ParticleTypes.HAPPY_VILLAGER, victim.position().add(0, 0.8, 0), 12, 0.4, 0);
		}

		/** The old block comes out again as something to pick up. */
		private void spit(ServerPlayer p) {
			if (eaten == null) return;
			ItemStack stack = new ItemStack(eaten.getBlock());
			eaten = null;
			if (stack.isEmpty()) return;
			ItemEntity item = new ItemEntity(p.level(), p.getX(), p.getY() + 1, p.getZ(), stack);
			item.setDeltaMovement(p.getLookAngle().scale(-0.35).add(0, 0.3, 0));
			item.setPickUpDelay(30);
			p.level().addFreshEntity(item);
			Run.sound(p, SoundEvents.SULFUR_CUBE_EJECT, 1, 1);
		}

		private void blow(ServerPlayer p, ServerLevel level) {
			Vec3 at = p.position().add(0, 0.7, 0);
			eaten = null;
			become(p, Trait.NONE);
			level.explode(p, null, null, at.x, at.y, at.z, 5, false, Level.ExplosionInteraction.TNT);
			Run.farParticles(level, ParticleTypes.EXPLOSION_EMITTER, at, 2, 0.5, 0);
			run.launch(p, new Vec3(p.getLookAngle().x * 0.5, 2.1, p.getLookAngle().z * 0.5));
			run.featherLanding(p, 200);
			run.hurtBy(p, p.damageSources().explosion(null, null), 5);
			run.anim(p, "squish");
			rest = 20;
		}

		@Override
		float taken(ServerPlayer p, DamageSource source, float amount) {
			if (source.is(DamageTypeTags.IS_FALL)) return eaten == null ? amount * 0.4F : 0;
			if ((trait.name.equals("magma") || trait.name.equals("netherrack")) && source.is(DamageTypeTags.IS_FIRE)) return 0;
			return (float) (amount * trait.taken);
		}

		@Override
		void hurt(ServerPlayer p, DamageSource source) {
			if (trait.name.equals("glass") && source.getEntity() != null) {
				// One hit and it is in pieces, which is not nice for anybody nearby.
				Run.sound(p, Run.named("block.glass.break"), 2, 0.8F);
				Run.particles(p.level(), Run.dust(eaten), p.position().add(0, 0.8, 0), 120, 0.8, 0.3);
				eaten = null;
				become(p, Trait.NONE);
				for (LivingEntity e : others(p, p.getBoundingBox().inflate(3.5))) e.hurtServer(p.level(), p.damageSources().playerAttack(p), 9);
			}
			if (trait.name.equals("diamond") && source.getEntity() instanceof LivingEntity e && e != p) {
				e.hurtServer(p.level(), p.damageSources().thorns(p), e instanceof ServerPlayer ? 3 : 9);
				Run.sound(e, SoundEvents.THORNS_HIT, 1, 1.3F);
				Run.particles(p.level(), Run.dust(eaten), e.getBoundingBox().getCenter(), 14, 0.3, 0.2);
			}
			if (trait.name.equals("end") && source.getEntity() != null && source.getEntity() != p) {
				BlockPos to = run.spot(p, 6, 12);
				if (to != null) {
					Run.particles(p.level(), ParticleTypes.PORTAL, p.position().add(0, 0.7, 0), 40, 0.5, 0.5);
					p.teleportTo(to.getX() + 0.5, to.getY(), to.getZ() + 0.5);
					p.resetFallDistance();
					Run.sound(p, SoundEvents.ENDERMAN_TELEPORT, 1, 1.2F);
				}
			}
			if (trait.name.equals("slime") && source.getEntity() instanceof LivingEntity e && e != p) run.push(e, away(p, e).scale(1.6).add(0, 0.6, 0));
		}

		@Override
		void stop(ServerPlayer p) {
			spit(p);
			if (p.getHealth() > p.getMaxHealth()) p.setHealth(p.getMaxHealth());
		}
	}

	// ------------------------------------------------------------------ witch

	/** The next potion is always in the off hand. How strong it is and for how long, only the victim finds out. */
	static final class Witch extends Form {
		/** These do nothing by themselves. */
		private static final Set<String> BORING = Set.of("bad_omen", "raid_omen", "trial_omen", "hero_of_the_village", "luck", "unluck");
		private int empty = 10;

		static boolean brew(ItemStack stack) {
			return stack.has(Marks.BREW);
		}

		@Override
		void join(ServerPlayer p) {
			Run.sound(p, SoundEvents.WITCH_CELEBRATE, 1, 1);
		}

		private ItemStack mix() {
			List<Holder.Reference<MobEffect>> all = BuiltInRegistries.MOB_EFFECT.listElements().filter(e -> e.key().identifier().getNamespace().equals("minecraft") && !BORING.contains(e.key().identifier().getPath())).toList();
			Holder<MobEffect> effect = run.choose(all);
			int level = run.random.nextInt(100), strength = level < 45 ? 0 : level < 70 ? 1 : level < 85 ? 2 : level < 95 ? 3 : 4 + run.random.nextInt(4);
			boolean atOnce = effect.value().isInstantaneous();
			MobEffectInstance what = new MobEffectInstance(effect, atOnce ? 1 : 20 * (4 + run.random.nextInt(57)), atOnce ? Math.min(2, strength) : strength);
			ItemStack stack = new ItemStack(Items.SPLASH_POTION);
			stack.set(DataComponents.POTION_CONTENTS, new PotionContents(Optional.empty(), Optional.of(effect.value().getColor()), List.of(what), Optional.empty()));
			stack.set(DataComponents.CUSTOM_NAME, Component.translatable("event.lockout.be_witch.potion", effect.value().getDisplayName()).withStyle(s -> s.withItalic(false)));
			stack.set(DataComponents.TOOLTIP_DISPLAY, TooltipDisplay.DEFAULT.withHidden(DataComponents.POTION_CONTENTS, true));
			stack.set(Marks.BREW, true);
			return stack;
		}

		@Override
		void tick(ServerPlayer p, boolean pressed) {
			tidy(p);
			ItemStack off = p.getOffhandItem();
			if (!off.isEmpty() && !brew(off)) {
				run.mode.forever().keep(p, off.copy());
				p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
				off = ItemStack.EMPTY;
			}
			if (off.isEmpty()) {
				if (empty > 0 && --empty > 0) return;
				off = mix();
				p.setItemInHand(InteractionHand.OFF_HAND, off);
				Run.sound(p, SoundEvents.BREWING_STAND_BREW, 0.7F, 1.3F);
				p.sendOverlayMessage(off.getHoverName().copy().withColor(0xFFC58BFF));
				return;
			}
			if (!pressed || rest > 0) return;
			rest = 8;
			empty = 16;
			ItemStack thrown = off.copy();
			thrown.remove(Marks.BREW);
			p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
			ThrownSplashPotion potion = new ThrownSplashPotion(p.level(), p, thrown);
			potion.shootFromRotation(p, p.getXRot(), p.getYRot(), -12, 0.95F, 0.6F);
			p.level().addFreshEntity(potion);
			run.anim(p, "toss");
			Run.sound(p, SoundEvents.WITCH_THROW, 1, 0.9F + run.random.nextFloat() * 0.2F);
			if (run.random.nextInt(3) == 0) Run.sound(p, SoundEvents.WITCH_CELEBRATE, 1, 1);
		}

		/** A potion belongs in the off hand and nowhere else. */
		private static void tidy(ServerPlayer p) {
			Inventory inv = p.getInventory();
			for (int i = 0; i < inv.getContainerSize(); i++) if (i != Inventory.SLOT_OFFHAND && brew(inv.getItem(i))) inv.setItem(i, ItemStack.EMPTY);
			if (brew(p.containerMenu.getCarried())) p.containerMenu.setCarried(ItemStack.EMPTY);
			if (p.tickCount % 5 == 0) for (ItemEntity e : p.level().getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(8), e -> brew(e.getItem()))) e.discard();
		}

		@Override
		void stop(ServerPlayer p) {
			tidy(p);
			run.mode.forever().giveBack(p);
		}
	}
}
