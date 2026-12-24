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

	/** Four copies that do everything along. They break after a few hits and never come back. */
	static final class Illusionist extends Form {
		private static final int COPIES = 4, HITS = 3;

		private static final class Copy {
			Mannequin body;
			/** Where it walks, seen from the player. */
			Vec3 beside;
			int hits, late;
			double fall;
			boolean dead;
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
			if (c.body == null) return;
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
			for (EquipmentSlot slot : EquipmentSlot.values()) {
				if (slot == EquipmentSlot.BODY || slot == EquipmentSlot.SADDLE) continue;
				ItemStack worn = p.getItemBySlot(slot);
				if (!ItemStack.matches(m.getItemBySlot(slot), worn)) m.setItemSlot(slot, worn.copy());
			}
			if (p.isUsingItem() && !m.isUsingItem()) m.startUsingItem(p.getUsedItemHand());
			if (!p.isUsingItem() && m.isUsingItem()) m.stopUsingItem();
		}

		/** What stands in front of a copy feels it, but only a little. */
		private void strike(ServerPlayer p, Mannequin m) {
			m.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, true);
			ServerLevel level = p.level();
			Vec3 eye = m.getEyePosition(), end = eye.add(p.getLookAngle().scale(3));
			for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(eye, end).inflate(0.5), e -> e != p && e.isAlive() && !e.isSpectator() && !own(e))) {
				if (e.getBoundingBox().inflate(0.3).clip(eye, end).isEmpty()) continue;
				e.hurtServer(level, p.damageSources().mobAttack(m), e instanceof ServerPlayer ? 1 : 3);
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
						e.hurtServer(level, p.damageSources().playerAttack(p), e instanceof ServerPlayer ? 3 : 8);
						run.push(e, v.multiply(1, 0, 1).normalize().scale(0.8).add(0, 0.3, 0));
						run.launch(p, new Vec3(-v.x * 0.25, 0.4, -v.z * 0.25));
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
	}

	static final class Sulfur extends Form {
		private static final Set<String> TALK = Set.of("tnt", "slime", "honey", "magma", "blue_ice", "ice", "mushroom", "wool", "soul", "cactus", "redstone", "glass", "obsidian", "sand", "metal", "fast", "wood", "stone", "dirt");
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
			if (trait.name.equals("magma") && source.is(DamageTypeTags.IS_FIRE)) return 0;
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
