package dev.lockout.events;

import dev.lockout.events.Catalog.Group;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.projectile.EvokerFangs;
import net.minecraft.world.entity.projectile.hurtingprojectile.LargeFireball;
import net.minecraft.world.entity.projectile.hurtingprojectile.SmallFireball;
import net.minecraft.world.entity.projectile.hurtingprojectile.WitherSkull;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

/** You are a monster now, with the body and the powers of one. */
final class MobForms {
	private MobForms() {
	}

	/** Every body there is, for the event in which everybody gets a different one. */
	private static final Map<String, Supplier<Form>> FORMS = new LinkedHashMap<>();

	static {
		FORMS.put("enderman", Enderman::new);
		FORMS.put("ghast", Ghast::new);
		FORMS.put("warden", Warden::new);
		FORMS.put("puffer", Puffer::new);
		FORMS.put("slime", Slime::new);
		FORMS.put("silverfish", Silverfish::new);
		FORMS.put("blaze", Blaze::new);
		FORMS.put("mage", Mage::new);
		FORMS.put("wither", Wither::new);
		FORMS.put("creeper", Creeper::new);
		FORMS.put("illusionist", MoreForms.Illusionist::new);
		FORMS.put("headless", MoreForms.Headless::new);
		FORMS.put("sulfur", MoreForms.Sulfur::new);
		FORMS.put("witch", MoreForms.Witch::new);
	}

	static List<EventDef> list() {
		Group g = new Group("body");
		g.add("be_enderman", "ender_eye", "good", 3, 60, 1.1, "sneak body", s -> true, () -> new Be("enderman"));
		g.add("be_ghast", "ghast_tear", "good", 3, 45, 1.1, "sneak body gravity", s -> true, () -> new Be("ghast"));
		g.add("be_warden", "echo_shard", "mixed", 3, 50, 1.1, "sneak body light", s -> true, () -> new Be("warden"));
		g.add("be_puffer", "pufferfish", "good", 3, 50, 1.1, "sneak body gravity", s -> true, () -> new Be("puffer"));
		g.add("be_slime", "slime_ball", "mixed", 3, 60, 1.1, "sneak body gravity size scale", s -> true, () -> new Be("slime"));
		g.add("be_silverfish", "infested_stone", "good", 3, 50, 1.1, "sneak body gravity size scale", s -> s.grounded() && !s.end(), () -> new Be("silverfish"));
		g.add("be_anything", "spawner", "mixed", 3, 45, 1.2, "sneak body gravity size scale light", s -> s.players().size() > 1, () -> new Be(null));
		g.add("be_wither", "wither_skeleton_skull", "bad", 4, 40, 0.9, "sneak body gravity", s -> true, () -> new Be("wither"));
		g.add("be_blaze", "blaze_powder", "good", 3, 45, 1.1, "sneak body gravity", s -> true, () -> new Be("blaze"));
		g.add("be_mage", "totem_of_undying", "good", 3, 60, 1.1, "sneak body", s -> true, () -> new Be("mage"));
		g.add("be_illusionist", "ender_eye", "good", 3, 60, 1.1, "sneak body", s -> true, () -> new Be("illusionist"));
		g.add("be_headless", "skeleton_skull", "good", 3, 60, 1.1, "sneak body gravity", s -> true, () -> new Be("headless"));
		g.add("be_sulfur", "sulfur_cube_bucket", "good", 3, 75, 1.2, "sneak body gravity size scale", s -> s.grounded(), () -> new Be("sulfur"));
		g.add("be_witch", "splash_potion", "mixed", 3, 60, 1.1, "sneak body", s -> true, () -> new Be("witch"));
		return g.list;
	}

	/** One player in one body. */
	abstract static class Form {
		String kind;
		Be run;
		/** Ticks until the power is ready again. */
		int rest;

		void join(ServerPlayer p) {
		}

		void tick(ServerPlayer p, boolean pressed) {
		}

		void stop(ServerPlayer p) {
		}

		float taken(ServerPlayer p, DamageSource source, float amount) {
			return amount;
		}

		/** What the power of this body does to somebody else. */
		float dealt(DamageSource source, float amount) {
			return amount;
		}

		/** The same, for whoever has to know who it was. */
		float dealt(ServerPlayer p, LivingEntity victim, DamageSource source, float amount) {
			return dealt(source, amount);
		}

		void hurt(ServerPlayer p, DamageSource source) {
		}

		void kill(ServerPlayer p, LivingEntity victim) {
		}

		void action(ServerPlayer p, String what, int value) {
		}

		boolean flies() {
			return false;
		}

		/** Which measurements count at the moment. */
		String body() {
			return kind;
		}
	}

	static final class Be extends Run {
		private final String all;
		private final Map<UUID, Form> forms = new HashMap<>();
		private final List<String> deck = new ArrayList<>();

		Be(String kind) {
			all = kind;
		}

		private Form form(ServerPlayer p) {
			return forms.computeIfAbsent(p.getUUID(), id -> {
				String kind = all;
				if (kind == null) {
					if (deck.isEmpty()) {
						deck.addAll(FORMS.keySet());
						for (int i = deck.size() - 1; i > 0; i--) Collections.swap(deck, i, random.nextInt(i + 1));
					}
					kind = deck.removeLast();
				}
				Form form = FORMS.get(kind).get();
				form.kind = kind;
				form.run = this;
				return form;
			});
		}

		@Override
		protected void join(ServerPlayer p) {
			Form form = form(p);
			CompoundTag bodies = data.getCompoundOrEmpty("bodies");
			bodies.putString(Integer.toString(p.getId()), form.kind);
			data.put("bodies", bodies);
			match.markDirty();
			Shape.become(p, form.body());
			form.join(p);
			particles(p.level(), ParticleTypes.POOF, p.position().add(0, 1, 0), 40, 0.5, 0.06);
			if (all == null) p.sendOverlayMessage(net.minecraft.network.chat.Component.translatable("event.lockout.be_anything." + form.kind).withColor(0xFFC83D));
		}

		@Override
		protected void tick(ServerPlayer p) {
			Form form = form(p);
			if (form.rest > 0) form.rest--;
			if (form.flies()) p.resetFallDistance();
			softLanding(p, 80);
			form.tick(p, sneaked(p));
		}

		@Override
		protected void stop() {
			for (ServerPlayer p : match.online()) {
				Form form = forms.get(p.getUUID());
				if (form == null) continue;
				form.stop(p);
				Shape.become(p, null);
				featherLanding(p, 200);
				particles(p.level(), ParticleTypes.POOF, p.position().add(0, 1, 0), 40, 0.5, 0.06);
				BodyEvents.free(p);
			}
		}

		@Override
		protected float damageTaken(ServerPlayer p, DamageSource source, float amount) {
			// A body that has just grown may stand halfway in a wall.
			if (source.is(DamageTypes.IN_WALL)) return 0;
			return form(p).taken(p, source, amount);
		}

		@Override
		protected float damageDealt(ServerPlayer p, LivingEntity victim, DamageSource source, float amount) {
			return form(p).dealt(p, victim, source, amount);
		}

		@Override
		protected void hurt(ServerPlayer p, DamageSource source, float amount) {
			form(p).hurt(p, source);
		}

		@Override
		protected void kill(ServerPlayer p, LivingEntity victim) {
			form(p).kill(p, victim);
		}

		@Override
		protected void action(ServerPlayer p, String what, int value) {
			form(p).action(p, what, value);
		}

		void anim(ServerPlayer p, String anim) {
			CompoundTag tag = new CompoundTag();
			tag.putInt("entity", p.getId());
			tag.putString("anim", anim);
			showAll("form", tag);
		}

		/** Water is bad for some. */
		void wet(ServerPlayer p) {
			if (!p.isInWaterOrRain() || !every(12)) return;
			hurtBy(p, p.damageSources().drown(), p.isInWater() ? 2 : 1);
			sound(p, SoundEvents.FIRE_EXTINGUISH, 0.6F, 1.4F);
			particles(p.level(), ParticleTypes.LARGE_SMOKE, p.position().add(0, 1, 0), 10, 0.3, 0.02);
		}
	}

	// ------------------------------------------------------------------ enderman

	/** Lifts whatever it wants, a full chest too, and throws it. */
	private static final class Enderman extends Form {
		private record Thrown(FallingBlockEntity block, BlockState state, CompoundTag inside, UUID by, List<UUID> hit) {
		}

		private BlockState carried;
		private CompoundTag inside;
		private final List<Thrown> thrown = new ArrayList<>();
		private int jumped = -100;

		/** The second key: gone, and somewhere else. */
		@Override
		void action(ServerPlayer p, String what, int value) {
			if (!what.equals("skill") || run.match.runningTicks() - jumped < 20) return;
			if (!run.blink(p, 10)) return;
			jumped = run.match.runningTicks();
			run.cooldown(p, "teleport", 20);
			Run.sound(p, SoundEvents.ENDERMAN_TELEPORT, 1, 1);
		}

		@Override
		void join(ServerPlayer p) {
			run.add(p, Attributes.BLOCK_INTERACTION_RANGE, 2.5);
			run.add(p, Attributes.ENTITY_INTERACTION_RANGE, 1.5);
			run.add(p, Attributes.ATTACK_DAMAGE, 4);
			run.add(p, Attributes.STEP_HEIGHT, 0.6);
			Run.sound(p, SoundEvents.ENDERMAN_STARE, 0.7F, 1);
		}

		private void show(ServerPlayer p) {
			CompoundTag loads = run.data.getCompoundOrEmpty("loads");
			String key = Integer.toString(p.getId());
			if (carried == null) loads.remove(key);
			else loads.putInt(key, Block.getId(carried));
			run.data.put("loads", loads);
			run.match.markDirty();
		}

		@Override
		void tick(ServerPlayer p, boolean pressed) {
			run.wet(p);
			ServerLevel level = p.level();
			if (run.every(3)) Run.particles(level, ParticleTypes.PORTAL, p.position().add(0, 1.2, 0), 3, 0.4, 0.4);
			if (pressed && rest == 0) {
				rest = 5;
				if (carried == null) lift(p, level);
				else hurl(p, level);
			}
			thrown.removeIf(t -> fly(p, t));
		}

		private void lift(ServerPlayer p, ServerLevel level) {
			HitResult hit = p.pick(p.blockInteractionRange() + 1, 0, false);
			if (!(hit instanceof BlockHitResult block) || hit.getType() == HitResult.Type.MISS) return;
			BlockPos pos = block.getBlockPos();
			BlockState state = level.getBlockState(pos);
			if (!Fling.loose(level, pos, state, 1000)) {
				run.say(p, "stuck");
				Run.sound(p, SoundEvents.SHIELD_BLOCK, 0.7F, 0.6F);
				return;
			}
			level.levelEvent(2001, pos, Block.getId(state));
			// A chest is only half of a double chest, the other half stays closed.
			carried = state.hasProperty(net.minecraft.world.level.block.ChestBlock.TYPE) ? state.setValue(net.minecraft.world.level.block.ChestBlock.TYPE, net.minecraft.world.level.block.state.properties.ChestType.SINGLE) : state;
			inside = Fling.take(level, pos);
			Run.sound(p, SoundEvents.ENDERMAN_TELEPORT, 0.4F, 0.6F);
			show(p);
		}

		private void hurl(ServerPlayer p, ServerLevel level) {
			Vec3 at = p.getEyePosition().add(p.getLookAngle().scale(0.8)).add(0, -0.4, 0);
			FallingBlockEntity block = Fling.fly(level, at, carried, p.getLookAngle().scale(1.5).add(0, 0.22, 0), inside);
			block.dropItem = false;
			thrown.add(new Thrown(block, carried, inside, p.getUUID(), new ArrayList<>()));
			carried = null;
			inside = null;
			Run.sound(p, SoundEvents.ENDERMAN_SCREAM, 0.6F, 1.2F);
			Run.sound(p, SoundEvents.SNOW_GOLEM_SHOOT, 1, 0.5F);
			show(p);
			run.anim(p, "throw");
		}

		/** @return true when it is over */
		private boolean fly(ServerPlayer p, Thrown t) {
			ServerLevel level = (ServerLevel) t.block.level();
			if (!t.block.isRemoved()) {
				Vec3 v = t.block.getDeltaMovement();
				if (v.length() > 0.35) for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, t.block.getBoundingBox().expandTowards(v).inflate(0.4))) {
					if (e == p || t.hit.contains(e.getUUID())) continue;
					t.hit.add(e.getUUID());
					float hard = Math.min(14, 5 + 2 * t.state.getDestroySpeed(level, t.block.blockPosition()));
					e.hurtServer(level, p.damageSources().playerAttack(p), e instanceof ServerPlayer ? hard / 2 : hard);
					run.push(e, v.normalize().scale(0.9).add(0, 0.35, 0));
					Run.sound(e, SoundEvents.ANVIL_LAND, 0.4F, 1.3F);
					Run.particles(level, Run.dust(t.state), e.position().add(0, 1, 0), 30, 0.4, 0.2);
				}
				return false;
			}
			BlockPos near = t.block.blockPosition();
			for (BlockPos pos : BlockPos.betweenClosed(near.offset(-1, -1, -1), near.offset(1, 1, 1))) if (level.getBlockState(pos).is(t.state.getBlock())) {
				level.levelEvent(2001, pos, Block.getId(t.state));
				return true;
			}
			// No room to land: the game would throw away what was inside.
			Fling.settle(level, near, t.state, t.inside);
			return true;
		}

		@Override
		void stop(ServerPlayer p) {
			if (carried != null) Fling.settle(p.level(), p.blockPosition().relative(p.getDirection()), carried, inside);
			carried = null;
			thrown.forEach(t -> {
				if (!t.block.isRemoved()) {
					t.block.discard();
					Fling.settle((ServerLevel) t.block.level(), t.block.blockPosition(), t.state, t.inside);
				}
			});
			thrown.clear();
		}
	}

	// ------------------------------------------------------------------ ghast

	private static final class Ghast extends Form {
		@Override
		boolean flies() {
			return true;
		}

		@Override
		void join(ServerPlayer p) {
			p.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, run.left() + 100, 0, false, false));
			Run.sound(p, SoundEvents.GHAST_WARN, 0.8F, 0.9F);
		}

		@Override
		void tick(ServerPlayer p, boolean pressed) {
			run.gauge(p, 24 - rest, 24);
			if (run.time % 110 == 60) Run.sound(p, SoundEvents.GHAST_AMBIENT, 0.7F, 1);
			if (!pressed || rest > 0) return;
			rest = 24;
			ServerLevel level = p.level();
			Vec3 look = p.getLookAngle(), at = p.getEyePosition().add(look.scale(1.9));
			LargeFireball ball = new LargeFireball(level, p, look, run.power < 1 ? 1 : 2);
			ball.setPos(at.x, at.y - 0.4, at.z);
			ball.setDeltaMovement(look.scale(0.9));
			level.addFreshEntity(ball);
			Run.sound(p, SoundEvents.GHAST_SHOOT, 1.5F, 1);
			Run.sound(p, SoundEvents.GHAST_WARN, 1, 1.1F);
			Run.particles(level, ParticleTypes.LARGE_SMOKE, at, 14, 0.4, 0.03);
			run.push(p, look.scale(-0.35));
			run.anim(p, "shoot");
		}

		@Override
		float taken(ServerPlayer p, DamageSource source, float amount) {
			return source.is(DamageTypeTags.IS_EXPLOSION) && source.getEntity() == p ? 0 : amount;
		}
	}

	// ------------------------------------------------------------------ warden

	/** Sees next to nothing, but notices everything that moves. */
	private static final class Warden extends Form {
		private static final int CHARGE = 24, FAR = 20;
		private int charge;

		@Override
		void join(ServerPlayer p) {
			p.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, run.left() + 10, 0, false, false));
			run.add(p, Attributes.ATTACK_DAMAGE, 9);
			run.add(p, Attributes.KNOCKBACK_RESISTANCE, 1);
			run.add(p, Attributes.ARMOR, 10);
			run.multiply(p, Attributes.ATTACK_SPEED, 0.6);
			Run.sound(p, SoundEvents.WARDEN_ROAR, 1, 1);
		}

		@Override
		void stop(ServerPlayer p) {
			p.removeEffect(MobEffects.BLINDNESS);
		}

		@Override
		void tick(ServerPlayer p, boolean pressed) {
			if (run.every(charge > 0 ? 8 : 28)) Run.sound(p, SoundEvents.WARDEN_HEARTBEAT, 1.2F, charge > 0 ? 1.3F : 1);
			if (!p.isShiftKeyDown() || rest > 0) {
				charge = 0;
				run.gauge(p, 0, CHARGE);
				return;
			}
			if (++charge == 1) {
				Run.sound(p, SoundEvents.WARDEN_SONIC_CHARGE, 2, 1.4F);
				run.anim(p, "charge");
			}
			run.gauge(p, charge, CHARGE);
			if (charge < CHARGE) return;
			charge = 0;
			rest = 18;
			boom(p);
		}

		private void boom(ServerPlayer p) {
			ServerLevel level = p.level();
			Vec3 from = p.getEyePosition().add(0, -0.3, 0), look = p.getLookAngle();
			for (double d = 1; d < FAR; d++) {
				Vec3 at = from.add(look.scale(d));
				level.sendParticles(ParticleTypes.SONIC_BOOM, true, true, at.x, at.y, at.z, 1, 0, 0, 0, 0);
			}
			Run.sound(p, SoundEvents.WARDEN_SONIC_BOOM, 3, 1);
			run.anim(p, "boom");
			for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(from, from.add(look.scale(FAR))).inflate(2), e -> e != p && e.isAlive())) {
				Vec3 rel = e.position().add(0, e.getBbHeight() / 2, 0).subtract(from);
				double along = Math.clamp(rel.dot(look), 0, FAR);
				if (rel.subtract(look.scale(along)).length() > 1.4 + e.getBbWidth() / 2) continue;
				e.hurtServer(level, p.damageSources().sonicBoom(p), e instanceof ServerPlayer ? 6 : 24);
				run.push(e, look.scale(1.8).add(0, 0.45, 0));
			}
		}
	}

	// ------------------------------------------------------------------ pufferfish

	/** Holds its breath, and everything around has to go. */
	private static final class Puffer extends Form {
		static final int FULL = 10;
		private int air;
		private boolean burst;

		@Override
		String body() {
			return air >= 5 ? "ball" : null;
		}

		@Override
		void tick(ServerPlayer p, boolean pressed) {
			ServerLevel level = p.level();
			boolean blow = p.isShiftKeyDown();
			if (pressed) {
				Run.sound(p, SoundEvents.PUFFER_FISH_BLOW_UP, 1.4F, 0.7F);
				burst = false;
			}
			if (!blow && air == FULL) Run.sound(p, SoundEvents.PUFFER_FISH_BLOW_OUT, 1.4F, 0.7F);
			air = Math.clamp(air + (blow ? 1 : -2), 0, FULL);
			run.multiply(p, Attributes.GRAVITY, 1 - 0.75 * air / FULL);
			run.gauge(p, air, FULL);
			Shape.become(p, body());
			if (air < 5) return;
			Vec3 middle = p.position().add(0, 1, 0);
			if (air == FULL && !burst) {
				burst = true;
				blast(p, level, middle);
			}
			if (!run.every(4)) return;
			for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, AABB.ofSize(middle, 7, 6, 7), e -> e != p && e.isAlive())) {
				Vec3 away = e.position().add(0, 0.6, 0).subtract(middle);
				if (away.length() > 3.6) continue;
				run.push(e, away.normalize().scale(0.75).add(0, 0.25, 0));
				e.addEffect(new MobEffectInstance(MobEffects.POISON, e instanceof ServerPlayer ? 40 : 160, 1), p);
				if (!(e instanceof ServerPlayer)) e.hurtServer(level, p.damageSources().playerAttack(p), 4);
				Run.sound(p, SoundEvents.PUFFER_FISH_STING, 1, 1);
			}
		}

		/** The moment in which the ball is full: a wave that tears loose blocks along. */
		private void blast(ServerPlayer p, ServerLevel level, Vec3 middle) {
			Run.sound(p, SoundEvents.WIND_CHARGE_BURST, 1.6F, 0.6F);
			Run.particles(level, ParticleTypes.GUST_EMITTER_SMALL, middle, 1, 0, 0);
			run.anim(p, "burst");
			for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, AABB.ofSize(middle, 13, 9, 13), e -> e != p && e.isAlive())) {
				Vec3 away = e.position().add(0, 0.6, 0).subtract(middle);
				if (away.length() > 6.5) continue;
				run.push(e, away.normalize().scale(1.9 - away.length() * 0.15).add(0, 0.55, 0));
				e.addEffect(new MobEffectInstance(MobEffects.POISON, e instanceof ServerPlayer ? 40 : 200, 1), p);
			}
			List<BlockPos> loose = new ArrayList<>();
			BlockPos feet = p.blockPosition();
			for (BlockPos pos : BlockPos.betweenClosed(feet.offset(-3, -1, -3), feet.offset(3, 3, 3))) {
				if (pos.getY() < feet.getY() && Math.abs(pos.getX() - feet.getX()) < 2 && Math.abs(pos.getZ() - feet.getZ()) < 2) continue;
				BlockState state = level.getBlockState(pos);
				if (!Fling.loose(level, pos, state, 0.7) || state.hasBlockEntity() || !level.getBlockState(pos.above()).canBeReplaced()) continue;
				loose.add(pos.immutable());
			}
			Collections.shuffle(loose);
			for (BlockPos pos : loose.subList(0, Math.min(18, loose.size()))) {
				Vec3 away = Vec3.atCenterOf(pos).subtract(middle).multiply(1, 0, 1).normalize();
				Fling.tear(level, pos, away.scale(0.45 + run.random.nextDouble() * 0.3).add(0, 0.45 + run.random.nextDouble() * 0.3, 0));
			}
		}
	}

	// ------------------------------------------------------------------ slime

	/** Never stands still. Whoever is below gets flat. */
	private static final class Slime extends Form {
		private static final int SMALLEST = -3, BIGGEST = 7;
		private int size;
		/** How big it is at the moment. In narrow places that is less than it has earned. */
		private double now = 1;
		private boolean air;
		private double fall;
		/** Everybody hit since the last jump. */
		private final List<UUID> flat = new ArrayList<>();

		private void squash(ServerPlayer p, LivingEntity e, double deep) {
			if (flat.contains(e.getUUID())) return;
			flat.add(e.getUUID());
			float damage = (float) (4 + 3 * scale() + deep * 1.6);
			e.hurtServer(p.level(), p.damageSources().playerAttack(p), e instanceof ServerPlayer ? damage * 0.3F : damage);
			if (e.isAlive()) run.push(e, e.position().subtract(p.position()).multiply(1, 0, 1).normalize().scale(0.5).add(0, 0.2, 0));
		}

		@Override
		void join(ServerPlayer p) {
			now = Math.min(scale(), Shape.squeeze(p, scale(), false));
			// Not even the little jolt of a fall. It is made of jelly.
			run.add(p, Attributes.FALL_DAMAGE_MULTIPLIER, -1);
			weigh(p, 0);
		}

		private double scale() {
			return Math.pow(1.19, size);
		}

		/** Gets through every hole at once, and swells again when there is room. */
		private void squeeze(ServerPlayer p) {
			double goal = Shape.squeeze(p, scale(), p.getLastClientInput().forward()), before = now;
			now = goal < now ? goal : Math.min(goal, now * 1.06);
			if (Math.abs(now - before) < 0.004) return;
			run.multiply(p, Attributes.SCALE, now);
			if (before > 0.8 && now < 0.75) Run.sound(p, SoundEvents.SLIME_SQUISH_SMALL, 0.7F, 1.5F);
		}

		private void weigh(ServerPlayer p, int change) {
			size = Math.clamp(size + change, SMALLEST, BIGGEST);
			double s = scale();
			// Growing takes a moment and needs room, see above.
			now = Math.min(now, s);
			run.multiply(p, Attributes.SCALE, now);
			run.add(p, Attributes.MAX_HEALTH, size * 2);
			run.multiply(p, Attributes.STEP_HEIGHT, Math.max(1, s));
			run.multiply(p, Attributes.ENTITY_INTERACTION_RANGE, Math.max(1, s));
			if (p.getHealth() > p.getMaxHealth()) p.setHealth(p.getMaxHealth());
			run.gauge(p, size - SMALLEST, BIGGEST - SMALLEST);
		}

		@Override
		void tick(ServerPlayer p, boolean pressed) {
			ServerLevel level = p.level();
			squeeze(p);
			if (!p.onGround()) {
				air = true;
				fall = Math.max(fall, p.fallDistance);
				// Straight onto a head counts before the ground does.
				if (p.fallDistance > 0.4) for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(0.25, 0.3, 0.25), e -> e != p && e.isAlive())) {
					if (p.getY() > e.getY() + e.getBbHeight() * 0.4) squash(p, e, fall);
				}
				return;
			}
			if (!air) return;
			air = false;
			double s = now, deep = fall;
			fall = 0;
			Run.sound(p, s > 1.3 ? SoundEvents.SLIME_SQUISH : SoundEvents.SLIME_SQUISH_SMALL, (float) (0.5 + s * 0.3), (float) (1.3 - s * 0.2));
			Run.particles(level, ParticleTypes.ITEM_SLIME, p.position().add(0, 0.1, 0), (int) (14 * s), 0.35 * s, 0.1);
			run.anim(p, "squish");
			double reach = 0.75 * s + 0.35;
			for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(reach, 0.8, reach), e -> e != p && e.isAlive())) {
				if (e.position().subtract(p.position()).horizontalDistance() > reach + e.getBbWidth() / 2 || e.getY() > p.getY() + 1.2 * s) continue;
				squash(p, e, deep);
			}
			flat.clear();
		}

		@Override
		void kill(ServerPlayer p, LivingEntity victim) {
			CompoundTag tag = new CompoundTag();
			tag.putInt("entity", victim.getId());
			run.showAll("flat", tag);
			Run.sound(victim, Run.named("block.slime_block.break"), 1.4F, 0.6F);
			p.heal(3);
			weigh(p, 1);
		}

		@Override
		void hurt(ServerPlayer p, DamageSource source) {
			if (source.getEntity() != null && source.getEntity() != p) weigh(p, -1);
		}

		@Override
		float taken(ServerPlayer p, DamageSource source, float amount) {
			return source.is(DamageTypeTags.IS_FALL) ? 0 : amount;
		}
	}

	// ------------------------------------------------------------------ silverfish

	/** Swims through stone and dirt like others through water. */
	private static final class Silverfish extends Form {
		@Override
		void join(ServerPlayer p) {
			run.multiply(p, Attributes.SCALE, 0.55);
			run.multiply(p, Attributes.MOVEMENT_SPEED, 1.25);
		}

		@Override
		void action(ServerPlayer p, String what, int value) {
			if (what.equals("dig")) {
				Phase.set(p, value > 0);
				if (value > 0) Run.sound(p, SoundEvents.SILVERFISH_AMBIENT, 1, 0.8F);
			} else if (what.equals("out")) {
				ServerLevel level = p.level();
				Vec3 at = p.position();
				Run.sound(p, SoundEvents.SILVERFISH_DEATH, 1, 0.7F);
				Run.sound(p, SoundEvents.WIND_CHARGE_BURST, 1, 1.2F);
				Run.farParticles(level, Run.dust(level.getBlockState(Run.under(p)).isAir() ? Run.state("stone") : level.getBlockState(Run.under(p))), at, 70, 0.5, 0.3);
				for (Mob m : Run.mobs(level, at, 2.6)) {
					if (!(m instanceof Enemy)) continue;
					m.hurtServer(level, p.damageSources().playerAttack(p), 10);
					run.push(m, m.position().subtract(at).multiply(1, 0, 1).normalize().scale(0.6).add(0, 0.6, 0));
				}
			}
		}

		@Override
		void tick(ServerPlayer p, boolean pressed) {
			if (!Phase.on(p)) return;
			p.resetFallDistance();
			p.setAirSupply(p.getMaxAirSupply());
			ServerLevel level = p.level();
			BlockState state = level.getBlockState(BlockPos.containing(p.getEyePosition()));
			if (state.isAir()) return;
			if (run.every(2)) Run.particles(level, Run.dust(state), p.position().add(0, 0.5, 0), 8, 0.4, 0.1);
			if (run.every(5)) level.levelEvent(2001, BlockPos.containing(p.getEyePosition()), Block.getId(state));
		}

		@Override
		float taken(ServerPlayer p, DamageSource source, float amount) {
			return source.is(DamageTypes.IN_WALL) ? 0 : amount;
		}

		@Override
		void stop(ServerPlayer p) {
			Phase.set(p, false);
		}
	}

	// ------------------------------------------------------------------ blaze

	private static final class Blaze extends Form {
		private int shots;

		@Override
		boolean flies() {
			return true;
		}

		@Override
		void join(ServerPlayer p) {
			p.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, run.left() + 100, 0, false, false));
			Run.sound(p, SoundEvents.BLAZE_AMBIENT, 1, 1);
		}

		@Override
		void tick(ServerPlayer p, boolean pressed) {
			run.wet(p);
			ServerLevel level = p.level();
			if (run.every(2)) Run.particles(level, ParticleTypes.LARGE_SMOKE, p.position().add(0, 0.6, 0), 1, 0.3, 0);
			if (run.time % 90 == 50) Run.sound(p, SoundEvents.BLAZE_BURN, 0.8F, 1);
			run.gauge(p, 30 - rest, 30);
			if (pressed && rest == 0) {
				rest = 30;
				shots = 11;
				run.anim(p, "shoot");
			}
			if (shots > 0 && shots-- % 5 == 1) {
				Vec3 look = p.getLookAngle().add(run.random.nextGaussian() * 0.02, run.random.nextGaussian() * 0.02, run.random.nextGaussian() * 0.02);
				SmallFireball ball = new SmallFireball(level, p, look);
				Vec3 at = p.getEyePosition().add(look.scale(0.9));
				ball.setPos(at.x, at.y - 0.15, at.z);
				ball.setDeltaMovement(look.scale(1.3));
				level.addFreshEntity(ball);
				Run.sound(p, SoundEvents.BLAZE_SHOOT, 1, 1);
				Run.particles(level, ParticleTypes.FLAME, at, 12, 0.15, 0.06);
			}
			for (Mob m : Run.monsters(level, p.position().add(0, 0.8, 0), 1.7)) if (!m.isOnFire()) m.igniteForSeconds(4);
		}
	}

	// ------------------------------------------------------------------ mage

	/** Teeth out of the ground, and helpers for everyone who falls. */
	private static final class Mage extends Form {
		private static final int LONG = 18;

		@Override
		void join(ServerPlayer p) {
			Run.sound(p, SoundEvents.EVOKER_CELEBRATE, 1, 1);
		}

		@Override
		void tick(ServerPlayer p, boolean pressed) {
			run.gauge(p, 22 - rest, 22);
			if (!pressed || rest > 0) return;
			rest = 22;
			ServerLevel level = p.level();
			run.anim(p, "cast");
			Run.sound(p, SoundEvents.EVOKER_PREPARE_ATTACK, 1.2F, 1.3F);
			Vec3 ahead = Vec3.directionFromRotation(0, p.getYRot()), side = new Vec3(-ahead.z, 0, ahead.x);
			float angle = (float) Math.atan2(ahead.z, ahead.x);
			double y = p.getY();
			for (int i = 0; i < LONG; i++) {
				// Three abreast at the end, so that nobody walks around it.
				for (int s = i < 5 ? 0 : -1; s <= (i < 5 ? 0 : 1); s++) {
					Vec3 at = p.position().add(ahead.scale(1.3 + i * 1.15)).add(side.scale(s * 1.1));
					BlockPos ground = Run.ground(level, (int) Math.floor(at.x), (int) Math.floor(at.z), (int) Math.floor(y), 3, 5);
					if (ground == null) continue;
					if (s == 0) y = ground.getY();
					level.addFreshEntity(new EvokerFangs(level, at.x, ground.getY(), at.z, angle, i, p));
				}
			}
		}

		@Override
		float dealt(DamageSource source, float amount) {
			return source.getDirectEntity() instanceof EvokerFangs ? amount * 1.7F : amount;
		}

		@Override
		void kill(ServerPlayer p, LivingEntity victim) {
			run.mode.friends().call(p, victim.position());
		}
	}

	// ------------------------------------------------------------------ wither

	private static final class Wither extends Form {
		private static final int CHARGE = 36;
		private int charge;
		private int head;

		@Override
		boolean flies() {
			return true;
		}

		@Override
		void join(ServerPlayer p) {
			p.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, run.left() + 100, 0, false, false));
			run.add(p, Attributes.ARMOR, 8);
			Run.sound(p, SoundEvents.WITHER_SPAWN, 0.7F, 1.2F);
		}

		@Override
		void tick(ServerPlayer p, boolean pressed) {
			ServerLevel level = p.level();
			if (run.every(3)) Run.particles(level, ParticleTypes.SMOKE, p.position().add(0, 1.2, 0), 3, 0.4, 0.01);
			if (run.swung(p)) skull(p, level);
			if (!p.isShiftKeyDown() || rest > 0) {
				charge = 0;
				run.gauge(p, 0, CHARGE);
				return;
			}
			if (++charge == 1) {
				run.anim(p, "charge");
				Run.sound(p, SoundEvents.WITHER_AMBIENT, 1.4F, 0.6F);
			}
			run.gauge(p, charge, CHARGE);
			if (charge % 3 == 0) {
				double r = 5 - 4.4 * charge / CHARGE;
				for (int i = 0; i < 12; i++) {
					double a = Math.PI * 2 * i / 12 + charge * 0.2;
					Run.particles(level, ParticleTypes.SOUL_FIRE_FLAME, p.position().add(Math.cos(a) * r, 1, Math.sin(a) * r), 1, 0, 0);
				}
				Run.sound(p, SoundEvents.CREEPER_PRIMED, 0.6F, 0.5F + charge / 36F);
			}
			if (charge < CHARGE) return;
			charge = 0;
			rest = 50;
			run.anim(p, "boom");
			Vec3 at = p.position().add(0, 0.8, 0);
			level.explode(p, at.x, at.y, at.z, 6.5F, PowerEvents.force(run.power));
			Run.sound(p, SoundEvents.WITHER_BREAK_BLOCK, 2, 0.7F);
			Run.farParticles(level, ParticleTypes.EXPLOSION_EMITTER, at, 3, 1.5, 0);
		}

		private void skull(ServerPlayer p, ServerLevel level) {
			Vec3 look = p.getLookAngle(), side = Vec3.directionFromRotation(0, p.getYRot() + 90);
			Vec3 at = p.getEyePosition().add(look.scale(1.1)).add(side.scale((head % 3 - 1) * 0.8)).add(0, -0.2, 0);
			// All three meet where the player looks.
			Vec3 way = p.getEyePosition().add(look.scale(24)).subtract(at).normalize();
			WitherSkull skull = new WitherSkull(level, p, way);
			skull.setPos(at.x, at.y, at.z);
			skull.setDeltaMovement(way.scale(1.1));
			if (head % 6 == 5) skull.setDangerous(true);
			level.addFreshEntity(skull);
			head++;
			Run.sound(p, SoundEvents.WITHER_SHOOT, 0.7F, 1);
			CompoundTag tag = new CompoundTag();
			tag.putInt("entity", p.getId());
			tag.putString("anim", "head" + (head - 1) % 3);
			run.showAll("form", tag);
		}

		@Override
		float taken(ServerPlayer p, DamageSource source, float amount) {
			return source.is(DamageTypeTags.IS_EXPLOSION) && source.getEntity() == p || source.is(DamageTypes.WITHER) ? 0 : amount;
		}
	}

	// ------------------------------------------------------------------ creeper

	/** Already has an event of its own, here it only fills up the choice. */
	private static final class Creeper extends Form {
		private int fuse;
		private int safe = -10;

		@Override
		void tick(ServerPlayer p, boolean pressed) {
			fuse = p.isShiftKeyDown() && rest == 0 ? fuse + 1 : 0;
			run.gauge(p, fuse, 26);
			if (fuse == 1) Run.sound(p, SoundEvents.CREEPER_PRIMED, 1.2F, 1);
			if (fuse < 26) return;
			fuse = 0;
			rest = 50;
			safe = run.time;
			p.level().explode(p, p.getX(), p.getY() + 0.4, p.getZ(), 4.2F, PowerEvents.force(run.power));
			run.launch(p, new Vec3(0, 0.9, 0));
		}

		@Override
		float taken(ServerPlayer p, DamageSource source, float amount) {
			return source.is(DamageTypeTags.IS_EXPLOSION) && source.getEntity() == p && run.time - safe < 2 ? 0 : amount;
		}
	}
}
