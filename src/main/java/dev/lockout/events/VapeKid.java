package dev.lockout.events;

import dev.lockout.Lockout;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** A little loudmouth in a tracksuit. Comes over, says something nobody has asked for and is gone before anybody can answer. */
public final class VapeKid extends Avatar {
	private static final ResourceKey<EntityType<?>> KEY = ResourceKey.create(Registries.ENTITY_TYPE, Lockout.id("vape_kid"));
	public static final EntityType<VapeKid> TYPE = Registry.register(BuiltInRegistries.ENTITY_TYPE, KEY, EntityType.Builder.<VapeKid>of(VapeKid::new, MobCategory.MISC)
			.sized(0.6F, 1.97F).eyeHeight(1.68F).noSummon().noSave().noLootTable().clientTrackingRange(10).updateInterval(1).build(KEY));
	/** Children have big heads. The box above goes up to the top of it. */
	public static final float HEAD = 1.2F;
	/** Next to a player he is clearly a child. */
	private static final double SIZE = 0.6;

	/** How far the hand with the vape or the can is at the mouth, for the pictures only. */
	public float vape, vapeBefore, can, canBefore;

	public VapeKid(EntityType<? extends LivingEntity> type, Level level) {
		super(type, level);
	}

	public static void init() {
		FabricDefaultAttributeRegistry.register(TYPE, LivingEntity.createLivingAttributes());
	}

	@Override
	public ResolvableProfile getProfile() {
		return Mannequin.DEFAULT_PROFILE;
	}

	@Override
	public void tick() {
		super.tick();
		if (!level().isClientSide()) return;
		vapeBefore = vape;
		canBefore = can;
		vape += ((isUsingItem() && getUsedItemHand() == InteractionHand.MAIN_HAND ? 1 : 0) - vape) * 0.4F;
		can += ((isUsingItem() && getUsedItemHand() == InteractionHand.OFF_HAND ? 1 : 0) - can) * 0.3F;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return SoundEvents.PLAYER_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return SoundEvents.PLAYER_DEATH;
	}

	@Override
	public float getVoicePitch() {
		return 1.5F + random.nextFloat() * 0.15F;
	}

	// ------------------------------------------------------------------ event

	private enum Mood {
		COME, TALK, RUN, WAIT
	}

	/** One for every group of players. */
	static final class Visit extends Run {
		/** How many different things he knows for every occasion. */
		private static final Map<String, Integer> LINES = Map.of("hello", 20, "run", 8, "taunt", 10, "hurt", 6, "dead", 4, "bye", 3);
		/** Every five seconds. */
		private static final int PULL = 100;
		private static final int INHALES = Stuff.VAPE.ticks;

		private final List<Kid> kids = new ArrayList<>();
		private final Map<String, List<Integer>> unsaid = new HashMap<>();

		private final class Kid {
			final VapeKid body;
			final Bot bot;
			final ItemStack vape;
			ServerPlayer target;
			Mood mood = Mood.COME;
			int since;
			int pull = 40;
			int exhale = -1;
			int turn;
			int side = random.nextBoolean() ? 1 : -1;
			int hop = 10;
			int hops;
			int peek = 30;
			int breath;
			int said = -100;
			int calm;
			float before;
			Vec3 mark = Vec3.ZERO;
			boolean gone;

			Kid(VapeKid body, ServerPlayer target) {
				this.body = body;
				this.target = target;
				vape = body.getMainHandItem();
				before = body.getHealth();
				bot = new Bot(Visit.this, body);
				bot.turn = 24;
				bot.drop = 4;
			}

			private void feel(Mood mood) {
				this.mood = mood;
				since = 0;
				turn = 0;
				body.setPose(Pose.STANDING);
			}

			private void speak(String occasion, boolean important) {
				if (!important && time - said < 45) return;
				said = time;
				CompoundTag tag = new CompoundTag();
				tag.putInt("entity", body.getId());
				String line = occasion + next(occasion);
				tag.putString("key", "vape_kid." + line);
				tag.putString("voice", "kid." + line);
				showAll("bubble", tag);
			}

			/** Whoever is closest, that is who he runs away from. */
			private ServerPlayer closest() {
				ServerPlayer best = null;
				for (ServerPlayer p : players()) if (p.level() == body.level() && (best == null || p.distanceToSqr(body) < best.distanceToSqr(body))) best = p;
				return best;
			}

			void tick() {
				if (gone) return;
				if (!body.isAlive()) {
					gone = true;
					if (body.isRemoved()) return;
					ServerLevel level = (ServerLevel) body.level();
					speak("dead", true);
					drop(level, body.position().add(0, 0.5, 0), vape.copy());
					drop(level, body.position().add(0, 0.5, 0), body.getOffhandItem().copy());
					mode.drugs().puff(body, Stuff.flavour(vape), true);
					return;
				}
				since++;
				ServerPlayer near = closest();
				if (near == null) {
					bot.stay();
					bot.tick();
					return;
				}
				if (mood == Mood.RUN || mood == Mood.WAIT || target == null || !target.isAlive() || target.level() != body.level()) target = near;
				if (body.isInWater()) body.setAirSupply(300);
				boolean hurt = body.getHealth() < before - 0.1F;
				before = body.getHealth();
				if (hurt) {
					speak("hurt", true);
					// Fear makes fast, for a moment.
					breath = -30;
					if (mood != Mood.RUN) feel(Mood.RUN);
					turn = 0;
				}
				smoke();
				double far = body.distanceTo(target);
				switch (mood) {
					case COME -> come(far);
					case TALK -> talk(far);
					case RUN -> run(far);
					case WAIT -> wait(far);
				}
				bot.tick();
				body.setYHeadRot(body.yBodyRot + Math.clamp(net.minecraft.util.Mth.wrapDegrees(body.getYHeadRot() - body.yBodyRot), -80, 80));
				if (mood == Mood.COME || mood == Mood.RUN) jump();
				if (left() == 34) speak("bye", true);
				if (left() == 6 || left() == 3) mode.drugs().puff(body, Stuff.flavour(vape), true);
			}

			/** Comes before everything else, whatever he is doing. */
			private void smoke() {
				if (exhale >= 0 && exhale-- == 0) {
					sound(body, named("entity.player.breath"), 0.7F, 1.1F);
					mode.drugs().puff(body, Stuff.flavour(vape), true);
				}
				if (--pull > 0) return;
				pull = PULL;
				body.stopUsingItem();
				body.startUsingItem(InteractionHand.MAIN_HAND);
				exhale = INHALES + 1;
			}

			private void come(double far) {
				bot.speed = 0.118;
				bot.look(target.getEyePosition());
				bot.go(target.position(), 2.8);
				if (far < 3.4 && bot.sees(target) || since > 200) feel(Mood.TALK);
			}

			private void talk(double far) {
				bot.stay();
				bot.look(target.getEyePosition());
				if (since == 5) speak("hello", true);
				// Talks with his hands, too.
				if (since == 14 || since == 24 || since == 33) body.swing(since == 24 ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, true);
				if (since == 70) pull = 1;
				if (since >= 44 && since < 60) body.setPose((since - 44) / 4 % 2 == 0 ? Pose.CROUCHING : Pose.STANDING);
				// The longest line takes four and a half seconds.
				if (since < 98) return;
				speak("run", true);
				feel(Mood.RUN);
			}

			private void run(double far) {
				// Sprints, runs out of breath, sprints again. Whoever stays on his heels gets him.
				if (++breath > 170) breath = 0;
				bot.speed = breath < 0 ? 0.14 : breath > 125 ? 0.106 : 0.13;
				if (--turn <= 0 || body.position().distanceTo(mark) < 1.6) away();
				if (--peek <= 0) {
					// A look over the shoulder, as far as a neck can turn.
					if (peek < -9) peek = 28 + random.nextInt(40);
					Vec3 d = target.getEyePosition().subtract(body.getEyePosition());
					float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z)), neck = Math.clamp(net.minecraft.util.Mth.wrapDegrees(yaw - body.getYRot()), -78, 78);
					bot.look(body.getEyePosition().add(Vec3.directionFromRotation(4, body.getYRot() + neck).scale(6)));
				}
				if (far > 14 && random.nextInt(60) == 0) speak("taunt", false);
				if (far > 21 && since > 30 && body.onGround()) {
					feel(Mood.WAIT);
					calm = 0;
				}
			}

			/** Always away, but never straight: left, right, left. Around walls, not into water, lava or holes. */
			private void away() {
				ServerLevel level = (ServerLevel) body.level();
				Vec3 at = body.position(), from = at.subtract(target.position()).multiply(1, 0, 1);
				if (from.lengthSqr() < 0.01) from = body.getLookAngle().multiply(1, 0, 1);
				from = from.normalize();
				side = -side;
				BlockPos best = null;
				double most = -1e9;
				for (int i = 0; i < 14; i++) {
					double angle = side * (0.25 + random.nextDouble() * 0.75) + (i < 4 ? 0 : random.nextGaussian() * 0.25 * (i - 3)), wide = 6 + random.nextDouble() * 7;
					Vec3 dir = from.yRot((float) angle);
					BlockPos to = ground(level, (int) Math.floor(at.x + dir.x * wide), (int) Math.floor(at.z + dir.z * wide), body.getBlockY(), 5, 6);
					if (to == null || !level.getWorldBorder().isWithinBounds(to)) continue;
					double score = Math.sqrt(to.distToCenterSqr(target.position())) - 0.8 * Math.abs(to.getY() - at.y) + random.nextDouble() * 2 + (clear(level, at, center(to)) ? 4 : 0);
					if (score <= most) continue;
					most = score;
					best = to;
				}
				turn = 14 + random.nextInt(16);
				mark = best == null ? at.add(from.scale(6)) : center(best);
				bot.go(mark, 0.8);
			}

			private boolean clear(ServerLevel level, Vec3 a, Vec3 b) {
				return level.clip(new net.minecraft.world.level.ClipContext(a.add(0, 0.7, 0), b.add(0, 0.7, 0), net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.ANY, body))
						.getType() == net.minecraft.world.phys.HitResult.Type.MISS;
			}

			/** Jumps while sprinting, a few times in a row, like everybody who wants to be faster. */
			private void jump() {
				if (!body.onGround() || body.isInWater() || bot.idle() || --hop > 0) return;
				Vec3 way = Vec3.directionFromRotation(0, body.getYRot());
				ServerLevel level = (ServerLevel) body.level();
				for (double d = 1; d <= 4; d++) {
					Vec3 at = body.position().add(way.scale(d));
					if (ground(level, (int) Math.floor(at.x), (int) Math.floor(at.z), body.getBlockY(), 1, 2) == null) return;
				}
				body.setJumping(true);
				if (--hops > 0) hop = 1;
				else {
					hops = 1 + random.nextInt(4);
					hop = 12 + random.nextInt(22);
				}
			}

			private void wait(double far) {
				bot.stay();
				bot.look(target.getEyePosition());
				if (since == 12) speak("taunt", true);
				if (since == 26) body.swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, true);
				if (since >= 34 && since < 58) body.setPose((since - 34) / 4 % 2 == 0 ? Pose.CROUCHING : Pose.STANDING);
				// There is time for a sip.
				if (since >= 60 && !body.isUsingItem() && exhale < 0 && pull > Stuff.WHITE_MONSTER.ticks + 4 && calm++ == 0) body.startUsingItem(InteractionHand.OFF_HAND);
				if (far < 10 || far < 14 && target.isSprinting()) {
					if (body.getUsedItemHand() == InteractionHand.OFF_HAND) body.stopUsingItem();
					speak("run", false);
					feel(Mood.RUN);
				} else if (since > 170) {
					// Nobody plays along? Then he has to come back.
					feel(Mood.COME);
				}
			}
		}

		/** Nothing twice before everything has been said once. */
		private int next(String occasion) {
			List<Integer> rest = unsaid.computeIfAbsent(occasion, k -> new ArrayList<>());
			if (rest.isEmpty()) for (int i = 0; i < LINES.get(occasion); i++) rest.add(i);
			return rest.remove(random.nextInt(rest.size()));
		}

		@Override
		protected void join(ServerPlayer player) {
			// Friends share one.
			if (kids.stream().anyMatch(k -> k.body.level() == player.level() && (k.gone || k.body.distanceTo(player) < 48))) return;
			BlockPos spot = spot(player, 8, 13);
			if (spot == null) spot = spot(player, 2, 8);
			Vec3 at = spot == null ? player.position() : center(spot);
			VapeKid body = spawn(TYPE, player.level(), at, k -> {
				k.getAttribute(Attributes.SCALE).setBaseValue(SIZE);
				k.getAttribute(Attributes.MAX_HEALTH).setBaseValue(12);
				k.setHealth(12);
				k.setItemSlot(EquipmentSlot.MAINHAND, Stuff.fresh(Stuff.VAPE, random));
				k.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Stuff.WHITE_MONSTER));
			});
			if (body != null) kids.add(new Kid(body, player));
		}

		@Override
		protected void tick() {
			for (Kid k : List.copyOf(kids)) k.tick();
			// His last words should still be readable.
			if (kids.isEmpty() || kids.stream().allMatch(k -> k.gone)) length = Math.min(length, time + (kids.stream().allMatch(k -> k.body.isRemoved()) ? 0 : 25));
		}
	}
}
