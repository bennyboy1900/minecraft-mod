package dev.lockout.events;

import dev.lockout.game.Marks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Worlds that cannot be, and things that nobody should hold in their hands. */
final class DreamEvents {
	private DreamEvents() {
	}

	static List<EventDef> world() {
		Catalog.Group g = new Catalog.Group("camera");
		g.add("cube_planet", "grass_block", "mixed", 3, 45, 1.2, "picture bend", s -> s.anyOutside() && !s.end(), Quiet::new);
		g.add("atlantis", "nautilus_shell", "good", 4, 60, 1.2, "picture gravity body mobs", s -> true, Atlantis::new);
		g.add("lego_world", "bricks", "good", 3, 60, 1.2, "picture", s -> true, Bricks::new);
		return g.list;
	}

	static List<EventDef> mechanics() {
		Catalog.Group g = new Catalog.Group("mechanics");
		g.add("boomerang", "iron_sword", "good", 2, 8, 1.1, "", s -> true, () -> new GearEvents.Gift(Marks.BOOMERANG, "_sword", Items.IRON_SWORD));
		g.add("bubblegum", "pink_dye", "good", 3, 60, 1.2, "gravity hands", s -> true, Gum::new);
		g.add("shrink_ray", "amethyst_shard", "mixed", 3, 75, 1.2, "hands swing body health", s -> true, Ray::new);
		g.add("echo", "echo_shard", "good", 3, 75, 1.2, "mobs", s -> true, Ghosts::new);
		return g.list;
	}

	/** Puts something that only exists for this event into the hand, and moves aside what was there. */
	static boolean hand(Run run, ServerPlayer p, Item item) {
		return hand(run, p, item, p.getInventory().getSelectedSlot());
	}

	static boolean hand(Run run, ServerPlayer p, Item item, int slot) {
		Inventory inv = p.getInventory();
		for (int i = 0; i < inv.getContainerSize(); i++) if (inv.getItem(i).is(item)) return true;
		int free = inv.getItem(slot).isEmpty() ? slot : inv.getFreeSlot();
		if (free < 0) {
			run.say(p, "full");
			return false;
		}
		ItemStack stack = new ItemStack(item);
		stack.set(Marks.BORROWED, true);
		if (free != slot) inv.setItem(free, inv.getItem(slot));
		inv.setItem(slot, stack);
		return true;
	}

	static void takeBack(ServerPlayer p, Item item) {
		Inventory inv = p.getInventory();
		for (int i = 0; i < inv.getContainerSize(); i++) if (inv.getItem(i).is(item)) inv.setItem(i, ItemStack.EMPTY);
		if (p.containerMenu.getCarried().is(item)) p.containerMenu.setCarried(ItemStack.EMPTY);
	}

	// ------------------------------------------------------------------ plastic

	/** The studs and the shine are up to the screens. Here only the click of the bricks is made. */
	private static final class Bricks extends Run {
		@Override
		protected void fallen(LivingEntity victim) {
			sound(victim, dev.lockout.Sounds.BRICK_DEATH, 1, 0.95F + random.nextFloat() * 0.1F);
		}

		@Override
		protected void broken(ServerPlayer p, BlockPos pos, BlockState state) {
			sound(p.level(), Vec3.atCenterOf(pos), named("block.bone_block.place"), 0.8F, 1.7F);
		}
	}

	// ------------------------------------------------------------------ gum

	/** Blows itself up while the key is held. The bigger the bubble, the higher it carries, and then it bursts. */
	static final class Gum extends Run {
		static final int LIFTS = 14, BURSTS = 95, STICKS = 60;
		private final Map<UUID, Integer> stuck = new HashMap<>();
		private final Map<UUID, Integer> held = new HashMap<>();

		@Override
		protected void join(ServerPlayer p) {
			if (hand(this, p, Marks.BUBBLEGUM, 6)) sound(p, SoundEvents.SLIME_SQUISH, 0.8F, 1.6F);
		}

		@Override
		protected void tick(ServerPlayer p) {
			boolean blowing = p.isUsingItem() && p.getUseItem().is(Marks.BUBBLEGUM) && !stuck.containsKey(p.getUUID());
			int t = blowing ? p.getTicksUsingItem() : 0, before = held.getOrDefault(p.getUUID(), 0);
			held.put(p.getUUID(), t);
			if (blowing) {
				float size = Math.min(1, t / (float) BURSTS);
				if (t % 7 == 1) sound(p, SoundEvents.PUFFER_FISH_BLOW_UP, 0.35F, 0.7F + size);
				// Weightless first, then up.
				if (t >= LIFTS) {
					add(p, Attributes.GRAVITY, -p.getAttributeBaseValue(Attributes.GRAVITY) - 0.002 - 0.0055 * size);
					if (t == LIFTS && p.onGround()) push(p, new Vec3(0, 0.22, 0));
					p.resetFallDistance();
				}
				if (t > BURSTS - 24 && t % 4 == 0) sound(p, SoundEvents.SLIME_SQUISH_SMALL, 0.5F, 1.4F + (t - BURSTS + 24) * 0.02F);
				if (t >= BURSTS) pop(p);
			} else if (before > 0) {
				// Let go in time: the air goes out slowly and one floats down.
				add(p, Attributes.GRAVITY, 0);
				if (before >= LIFTS) {
					featherLanding(p, 160);
					sound(p, SoundEvents.PUFFER_FISH_BLOW_OUT, 0.8F, 1.3F);
				}
			}
			Integer until = stuck.get(p.getUUID());
			if (until == null) return;
			if (p.onGround() || until > 0) {
				if (until == 0) {
					stuck.put(p.getUUID(), time + STICKS);
					multiply(p, Attributes.MOVEMENT_SPEED, 0);
					multiply(p, Attributes.JUMP_STRENGTH, 0);
					sound(p, named("block.slime_block.place"), 1.2F, 0.6F);
					particles(p.level(), dust(state("pink_concrete")), p.position().add(0, 0.1, 0), 40, 0.6, 0.1);
					show(p, "gum_stuck", new CompoundTag());
				} else if (time >= until) {
					stuck.remove(p.getUUID());
					multiply(p, Attributes.MOVEMENT_SPEED, 1);
					multiply(p, Attributes.JUMP_STRENGTH, 1);
					sound(p, SoundEvents.SLIME_JUMP, 0.8F, 0.8F);
				} else if (every(6)) particles(p.level(), dust(state("pink_concrete")), p.position().add(0, 0.1, 0), 4, 0.4, 0.05);
			}
		}

		private void pop(ServerPlayer p) {
			p.releaseUsingItem();
			p.stopUsingItem();
			held.put(p.getUUID(), 0);
			add(p, Attributes.GRAVITY, 0);
			stuck.put(p.getUUID(), 0);
			Vec3 at = p.getEyePosition().add(p.getLookAngle());
			sound(p, SoundEvents.FIREWORK_ROCKET_BLAST, 1, 1.5F);
			sound(p, SoundEvents.SLIME_ATTACK, 1.4F, 0.7F);
			particles(p.level(), dust(state("pink_concrete")), at, 90, 0.7, 0.3);
			particles(p.level(), new DustParticleOptions(0xFF7EC2, 2.2F), at, 50, 0.9, 0.1);
			CompoundTag tag = at(at);
			tag.putInt("entity", p.getId());
			showAll("gum_pop", tag);
		}

		@Override
		protected boolean allowUse(ServerPlayer p, ItemStack stack) {
			return !stack.is(Marks.BUBBLEGUM) || !stuck.containsKey(p.getUUID());
		}

		@Override
		protected float damageTaken(ServerPlayer p, DamageSource source, float amount) {
			// The gum takes a good part of the landing.
			return source.is(DamageTypeTags.IS_FALL) && stuck.containsKey(p.getUUID()) ? amount * 0.45F : amount;
		}

		@Override
		protected void stop() {
			for (ServerPlayer p : match.online()) {
				if (p.getUseItem().is(Marks.BUBBLEGUM)) p.stopUsingItem();
				takeBack(p, Marks.BUBBLEGUM);
				featherLanding(p, 300);
			}
		}
	}

	// ------------------------------------------------------------------ shrink ray

	/** Left makes small, right makes big, and with the sneak key it is about oneself. */
	static final class Ray extends Run {
		private static final double SMALL = 0.08, BIG = 9, REACH = 48;
		private final Map<UUID, Double> sizes = new HashMap<>();
		private final Map<UUID, Integer> shot = new HashMap<>();

		@Override
		protected void join(ServerPlayer p) {
			if (hand(this, p, Marks.SHRINK_RAY)) sound(p, SoundEvents.BEACON_ACTIVATE, 0.8F, 1.9F);
		}

		private double size(LivingEntity e) {
			return sizes.getOrDefault(e.getUUID(), 1.0);
		}

		@Override
		protected void action(ServerPlayer p, String what, int value) {
			if (!what.equals("ray") || value < 0 || value > 1 || !p.getMainHandItem().is(Marks.SHRINK_RAY) || time - shot.getOrDefault(p.getUUID(), -9) < 3) return;
			shot.put(p.getUUID(), time);
			boolean grow = value == 1;
			Vec3 eye = p.getEyePosition(), end = eye.add(p.getLookAngle().scale(REACH));
			LivingEntity target = p.isShiftKeyDown() ? p : null;
			if (target == null) {
				var wall = p.level().clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
				end = wall.getLocation();
				// Tiny ones are hard to hit, so the ray is a bit wider than a finger.
				double best = eye.distanceToSqr(end);
				for (LivingEntity e : p.level().getEntitiesOfClass(LivingEntity.class, new AABB(eye, end).inflate(1), e -> e != p && e.isAlive() && !e.isSpectator())) {
					AABB box = e.getBoundingBox().inflate(0.15 + Math.max(0, 0.4 - e.getBbWidth()) * 0.8);
					var hit = box.contains(eye) ? java.util.Optional.of(eye) : box.clip(eye, end);
					if (hit.isEmpty() || hit.get().distanceToSqr(eye) > best) continue;
					best = hit.get().distanceToSqr(eye);
					target = e;
				}
				if (target != null) end = target.getBoundingBox().getCenter();
			} else end = p.getBoundingBox().getCenter();
			CompoundTag tag = at(end);
			tag.putInt("entity", p.getId());
			tag.putBoolean("grow", grow);
			tag.putBoolean("self", target == p);
			showAll("ray", tag);
			if (every(2)) sound(p, SoundEvents.BEACON_AMBIENT, 0.5F, grow ? 0.7F : 1.9F);
			sound(p, SoundEvents.AMETHYST_BLOCK_RESONATE, 0.5F, grow ? 0.7F : 1.7F);
			if (target != null) resize(target, size(target) * (grow ? 1.13 : 1 / 1.13));
		}

		private void resize(LivingEntity e, double wish) {
			double before = size(e), next = Math.clamp(wish, SMALL, BIG);
			if (Math.abs(next - before) < 1e-4) return;
			if (e instanceof ServerPlayer p) {
				AABB room = p.getBoundingBox().setMaxY(p.getY() + p.getBbHeight() * next / before).deflate(0.1, 0.05, 0.1);
				// Under a low ceiling nobody grows into the stone.
				if (next > before && !p.level().noBlockCollision(p, room)) {
					sound(p, SoundEvents.VILLAGER_NO, 0.5F, 1);
					return;
				}
				multiply(p, Attributes.SCALE, next);
				multiply(p, Attributes.MOVEMENT_SPEED, Math.clamp(0.5 + 0.5 * next, 0.55, 2.6));
				multiply(p, Attributes.JUMP_STRENGTH, Math.clamp(0.7 + 0.3 * next, 0.72, 2.4));
				multiply(p, Attributes.STEP_HEIGHT, Math.max(1, next));
				multiply(p, Attributes.BLOCK_INTERACTION_RANGE, Math.clamp(next, 0.6, 3));
				multiply(p, Attributes.ENTITY_INTERACTION_RANGE, Math.clamp(next, 0.7, 3.5));
				multiply(p, Attributes.ATTACK_DAMAGE, Math.clamp(next, 0.25, 6));
				multiply(p, Attributes.SAFE_FALL_DISTANCE, Math.max(1, next * 2));
				multiply(p, Attributes.CAMERA_DISTANCE, Math.clamp(next, 0.15, 5));
			} else {
				change(e, Attributes.SCALE, next);
				change(e, Attributes.ATTACK_DAMAGE, Math.clamp(next, 0.1, 5));
				change(e, Attributes.MOVEMENT_SPEED, Math.clamp(0.55 + 0.45 * next, 0.6, 2));
				change(e, Attributes.STEP_HEIGHT, Math.max(1, next));
			}
			sizes.put(e.getUUID(), next);
			sound(e, next > before ? SoundEvents.PUFFER_FISH_BLOW_UP : SoundEvents.PUFFER_FISH_BLOW_OUT, 0.5F, (float) Math.clamp(1.7 - Math.log(next) * 0.4, 0.5, 2));
			particles((ServerLevel) e.level(), new DustParticleOptions(next > before ? 0xFFA63D : 0x59E3FF, (float) Math.clamp(next, 0.5, 3)), e.getBoundingBox().getCenter(), 8, e.getBbWidth() * 0.5, 0);
		}

		@Override
		protected float damageDealt(ServerPlayer p, LivingEntity victim, DamageSource source, float amount) {
			// Small ones break easily, giants hardly feel it.
			return (float) (amount / Math.clamp(size(victim), 0.15, 3));
		}

		@Override
		protected float damageTaken(ServerPlayer p, DamageSource source, float amount) {
			// Hits by players have been counted on their side.
			return source.getEntity() instanceof ServerPlayer || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) ? amount : (float) (amount / Math.clamp(size(p), 0.4, 3));
		}

		/** Whoever is big enough steps on what is small enough. */
		@Override
		protected void tick(ServerPlayer p) {
			double own = p.getBbHeight();
			if (!p.onGround() || p.getDeltaMovement().horizontalDistanceSqr() < 1e-5 && !every(10)) return;
			AABB feet = p.getBoundingBox().setMaxY(p.getY() + own * 0.2);
			for (LivingEntity e : p.level().getEntitiesOfClass(LivingEntity.class, feet, e -> e != p && e.isAlive() && !e.isSpectator() && e.getBbHeight() < own * 0.17)) {
				CompoundTag tag = new CompoundTag();
				tag.putInt("entity", e.getId());
				showAll("flat", tag);
				sound(e, SoundEvents.SLIME_SQUISH, 1, 0.8F);
				if (e instanceof ServerPlayer small) hurtBy(small, p.damageSources().playerAttack(p), 40);
				else e.hurtServer(p.level(), p.damageSources().playerAttack(p), 400);
			}
		}

		@Override
		protected void stop() {
			for (ServerPlayer p : match.online()) {
				takeBack(p, Marks.SHRINK_RAY);
				softLanding(p, 100);
				if (sizes.containsKey(p.getUUID())) BodyEvents.free(p);
			}
		}
	}

	// ------------------------------------------------------------------ echo

	/** Three seconds later a ghost does it all again, and what it hits is hit. */
	static final class Ghosts extends Run {
		static final int LATE = 60;

		private record Frame(ServerLevel level, Vec3 at, float yaw, float body, float pitch, Pose pose, ItemStack hand, ItemStack off, boolean ground) {
		}

		private record Deed(int at, float damage, BlockPos pos, BlockState state, List<ItemStack> loot, boolean swing) {
		}

		private static final class Shadow {
			final ArrayDeque<Frame> frames = new ArrayDeque<>();
			final ArrayDeque<Deed> deeds = new ArrayDeque<>();
			Mannequin body;
		}

		private final Map<UUID, Shadow> shadows = new HashMap<>();
		private boolean repeating;

		@Override
		protected void tick(ServerPlayer p) {
			Shadow s = shadows.computeIfAbsent(p.getUUID(), k -> new Shadow());
			s.frames.add(new Frame(p.level(), p.position(), p.getYHeadRot(), p.yBodyRot, p.getXRot(), p.getPose(), p.getMainHandItem().copy(), p.getOffhandItem().copy(), p.onGround()));
			if (swung(p)) s.deeds.add(new Deed(time + LATE, 0, null, null, null, true));
			if (s.frames.size() <= LATE) return;
			Frame f = s.frames.poll();
			if (s.body == null || s.body.isRemoved() || s.body.level() != f.level) {
				if (s.body != null) s.body.discard();
				s.body = body(p, f);
				if (s.body == null) return;
			}
			Mannequin g = s.body;
			g.setPos(f.at);
			g.setYRot(f.body);
			g.setYHeadRot(f.yaw);
			g.setYBodyRot(f.body);
			g.setXRot(f.pitch);
			g.setPose(f.pose);
			g.setOnGround(f.ground);
			if (!ItemStack.matches(g.getMainHandItem(), f.hand)) g.setItemInHand(InteractionHand.MAIN_HAND, f.hand);
			if (!ItemStack.matches(g.getOffhandItem(), f.off)) g.setItemInHand(InteractionHand.OFF_HAND, f.off);
			if (every(3)) particles(f.level, ParticleTypes.SCULK_SOUL, f.at.add(0, 0.3, 0), 1, 0.2, 0.01);
			while (!s.deeds.isEmpty() && s.deeds.peek().at <= time) repeat(p, s, s.deeds.poll());
		}

		private Mannequin body(ServerPlayer p, Frame f) {
			Mannequin made = spawn(EntityTypes.MANNEQUIN, f.level, f.at, m -> {
				m.setComponent(DataComponents.PROFILE, ResolvableProfile.createResolved(p.getGameProfile()));
				m.setHideDescription(true);
				m.setNoGravity(true);
				m.setPermanentlyInvulnerable(true);
				m.noPhysics = true;
				m.setInvisible(true);
			});
			if (made == null) return null;
			data.putIntArray("ghosts", shadows.values().stream().filter(s -> s.body != null && !s.body.isRemoved()).mapToInt(s -> s.body.getId()).toArray());
			int[] all = data.getIntArray("ghosts").orElse(new int[0]);
			int[] more = java.util.Arrays.copyOf(all, all.length + 1);
			more[all.length] = made.getId();
			data.putIntArray("ghosts", more);
			match.markDirty();
			sound(made, SoundEvents.ILLUSIONER_MIRROR_MOVE, 1, 0.8F);
			particles(f.level, ParticleTypes.SCULK_SOUL, f.at.add(0, 1, 0), 20, 0.4, 0.05);
			return made;
		}

		private void repeat(ServerPlayer p, Shadow s, Deed d) {
			Mannequin g = s.body;
			ServerLevel level = (ServerLevel) g.level();
			if (d.swing) {
				g.swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, true);
				return;
			}
			if (d.pos != null) {
				BlockState there = level.getBlockState(d.pos);
				Vec3 at = Vec3.atCenterOf(d.pos);
				if (!there.isAir() && there.getFluidState().isEmpty() && there.getDestroySpeed(level, d.pos) >= 0 && there.getDestroySpeed(level, d.pos) <= Math.max(3, d.state.getDestroySpeed(level, d.pos)) && !there.hasBlockEntity()) level.destroyBlock(d.pos, true, g);
				else {
					// Somebody was faster, but a ghost finds the same thing again.
					level.levelEvent(2001, d.pos, net.minecraft.world.level.block.Block.getId(d.state));
					for (ItemStack stack : d.loot) drop(level, at, stack.copy());
				}
				particles(level, ParticleTypes.SCULK_SOUL, at, 6, 0.3, 0.03);
				return;
			}
			// Hits whatever stands there now.
			Vec3 eye = g.getEyePosition(), end = eye.add(Vec3.directionFromRotation(g.getXRot(), g.getYHeadRot()).scale(3.6));
			LivingEntity best = null;
			double near = 99;
			for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(eye, end).inflate(1), e -> e != g && e != p && e.isAlive() && !e.isSpectator() && !(e instanceof Mannequin m && m.isInvulnerable()))) {
				AABB box = e.getBoundingBox().inflate(0.35);
				double far = box.contains(eye) ? 0 : box.clip(eye, end).map(v -> v.distanceTo(eye)).orElse(99.0);
				if (far >= near) continue;
				near = far;
				best = e;
			}
			if (best == null) return;
			repeating = true;
			try {
				best.setInvulnerableTime(0);
				if (best.hurtServer(level, level.damageSources().playerAttack(p), d.damage)) {
					push(best, best.position().subtract(g.position()).multiply(1, 0, 1).normalize().scale(0.4).add(0, 0.25, 0));
					sound(best, SoundEvents.PLAYER_ATTACK_STRONG, 1, 0.7F);
					particles(level, ParticleTypes.SCULK_SOUL, best.getBoundingBox().getCenter(), 10, 0.3, 0.05);
				}
			} finally {
				repeating = false;
			}
		}

		@Override
		protected float damageDealt(ServerPlayer p, LivingEntity victim, DamageSource source, float amount) {
			Shadow s = shadows.get(p.getUUID());
			if (!repeating && s != null && source.getDirectEntity() == p) s.deeds.add(new Deed(time + LATE, amount, null, null, null, false));
			return amount;
		}

		@Override
		protected void broken(ServerPlayer p, BlockPos pos, BlockState state) {
			Shadow s = shadows.get(p.getUUID());
			if (s == null) return;
			s.deeds.add(new Deed(time + LATE, 0, pos.immutable(), state, net.minecraft.world.level.block.Block.getDrops(state, p.level(), pos, null, p, p.getMainHandItem()), false));
		}

		@Override
		protected void stop() {
			for (Shadow s : shadows.values()) if (s.body != null && !s.body.isRemoved()) particles((ServerLevel) s.body.level(), ParticleTypes.SCULK_SOUL, s.body.position().add(0, 1, 0), 30, 0.4, 0.08);
		}
	}
}
