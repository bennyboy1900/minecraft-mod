package dev.lockout.events;

import dev.lockout.game.Match;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.ExplosionDamageCalculator;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerExplosion;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** What happens at the end of a fuse, and to the ears of whoever cannot get enough of it. */
public final class Bangs {
	/** So many one after the other are too many. */
	static final int TOO_MANY = 5;
	/** Ticks from one to the next that still count as one row. */
	private static final int ROW = 200;
	/** Same on the client: how long the ears ring. */
	public static final int DEAF = 280;
	/** Sauce in the powder. Nobody knows why, but it helps. */
	private static final double SAUCE = 1.25;

	private static final class Person {
		int row, last = -100000;
		int deaf = -100000;
	}

	private final Match match;
	private final EventsMode events;
	private final Map<UUID, Person> people = new HashMap<>();

	Bangs(EventsMode events, Match match) {
		this.events = events;
		this.match = match;
	}

	/** @param held it was still in the hand of its owner */
	void blow(ServerLevel level, Vec3 at, ItemStack stack, ServerPlayer owner, boolean held, int sauce) {
		if (!(stack.getItem() instanceof Boeller item)) return;
		Boeller.Kind kind = item.kind;
		String rare = Boeller.rare(stack);
		int row = row(owner);
		double power = (1 + 0.12 * (row - 1)) * (rare.isEmpty() ? 1 : rare.equals(Doener.GOLD) ? 1.35 : 1.6) * (sauce != 0 ? SAUCE : 1), reach = kind.reach * Math.sqrt(power);
		CompoundTag tag = Run.at(at);
		tag.putString("id", "");
		tag.putString("what", "boeller");
		tag.putInt("kind", kind.ordinal());
		tag.putFloat("power", (float) power);
		tag.putString("rare", rare);
		tag.putInt("sauce", sauce);
		match.effect("event", tag);
		DamageSource source = level.damageSources().explosion(null, owner);
		people(level, at, kind, power, reach, owner, held, source);
		for (Cracker other : level.getEntitiesOfClass(Cracker.class, AABB.ofSize(at, reach * 2, reach * 2, reach * 2))) if (!other.isRemoved()) other.hurry();
		for (Corsa car : level.getEntitiesOfClass(Corsa.class, AABB.ofSize(at, reach * 2, reach * 2, reach * 2))) car.harm(kind.damage / 70.0 * power * Math.max(0, 1.2 - car.position().distanceTo(at) / reach));
		if (kind.hole > 0) hole(level, at, (float) (kind.hole * Math.sqrt(power)), source);
		Run.sound(level, at, Run.named("lockout:boeller." + kind.id), new float[]{2, 4, 5, 7, 12}[kind.ordinal()], 0.94F + level.getRandom().nextFloat() * 0.12F);
		if (row >= TOO_MANY) deafen(owner);
	}

	private void hole(ServerLevel level, Vec3 at, float size, DamageSource source) {
		level.explode(null, source, new ExplosionDamageCalculator() {
			@Override
			public boolean shouldBlockExplode(Explosion explosion, BlockGetter world, BlockPos pos, BlockState state, float left) {
				return !match.temp.contains(level, pos) && super.shouldBlockExplode(explosion, world, pos, state, left);
			}

			@Override
			public boolean shouldDamageEntity(Explosion explosion, Entity entity) {
				return false;
			}

			@Override
			public float getKnockbackMultiplier(Entity entity) {
				return 0;
			}
		}, at, size, false, Level.ExplosionInteraction.TNT);
	}

	/** The tank of a car. */
	void car(ServerLevel level, Vec3 at) {
		Boeller.Kind kind = Boeller.Kind.NO_WARRANTY;
		double power = 1.7;
		CompoundTag tag = Run.at(at);
		tag.putString("id", "");
		tag.putString("what", "boeller");
		tag.putInt("kind", kind.ordinal());
		tag.putFloat("power", (float) power);
		match.effect("event", tag);
		DamageSource source = level.damageSources().explosion(null, null);
		people(level, at, kind, power, kind.reach * 1.2, null, false, source);
		hole(level, at, 3.4F, source);
		Run.sound(level, at, Run.named("lockout:car.explode"), 9, 1);
	}

	private int row(ServerPlayer player) {
		Person p = people.computeIfAbsent(player.getUUID(), id -> new Person());
		int now = match.runningTicks();
		p.row = now - p.last <= ROW ? p.row + 1 : 1;
		p.last = now;
		if (p.row > 1 && p.row < TOO_MANY) player.sendOverlayMessage(Component.translatable("lockout.boeller." + (p.row == TOO_MANY - 1 ? "last" : "row"), p.row).withColor(0xFFC83D));
		return p.row;
	}

	private void people(ServerLevel level, Vec3 at, Boeller.Kind kind, double power, double reach, ServerPlayer owner, boolean held, DamageSource source) {
		for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, AABB.ofSize(at, reach * 2, reach * 2, reach * 2), e -> e.isAlive() && !(e instanceof ArmorStand))) {
			Vec3 middle = e.getBoundingBox().getCenter(), way = middle.subtract(at);
			double far = Math.max(0, way.length() - e.getBbWidth() / 2);
			boolean holds = held && e == owner;
			if (far >= reach && !holds || e instanceof ServerPlayer p && (!match.isPlaying(p) || events.drugs().lying(p))) continue;
			float seen = holds ? 1 : ServerExplosion.getSeenPercent(at, e);
			if (seen <= 0) continue;
			double near = holds ? 1 : 1 - far / reach, force = kind.push * near * Math.sqrt(power) * (0.4 + 0.6 * seen);
			// Whoever has thrown it far enough away has done everything right.
			double amount = holds ? kind.inHand * power : kind.damage * power * (0.25 + 0.75 * near) * seen * (e instanceof ServerPlayer ? 0.3 : 1);
			// Friendly fire is off, and that would count for one's own hand as well.
			if (e instanceof ServerPlayer p) events.gentle(p, p == owner ? level.damageSources().explosion(null, null) : source, amount);
			else e.hurtServer(level, source, (float) amount);
			Vec3 away = holds ? owner.getLookAngle().multiply(-1, 0, -1) : way.multiply(1, 0, 1);
			away = away.lengthSqr() < 0.01 ? Vec3.ZERO : away.normalize();
			Vec3 push = away.scale(force).add(0, 0.18 + force * 0.32, 0);
			if (e instanceof ServerPlayer p) {
				dev.lockout.game.Abilities.push(p, p.getDeltaMovement().scale(0.3).add(push));
				events.softLanding(p, 80);
			} else {
				e.setDeltaMovement(e.getDeltaMovement().add(push.scale(1 - e.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE))));
				e.needsSync = true;
			}
			if (kind == Boeller.Kind.SCREAMER) {
				e.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, e instanceof ServerPlayer ? 70 : 120, 0, false, false, true));
				// Monsters do not find anybody for a while either.
				if (e instanceof Mob mob) {
					mob.setTarget(null);
					mob.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 120, 2, false, false, true));
				}
			}
		}
	}

	/** Nothing but one high note in both ears, and the floor does not stay where it is. */
	private void deafen(ServerPlayer player) {
		Person p = people.get(player.getUUID());
		p.row = 0;
		if (!player.isAlive()) return;
		p.deaf = match.runningTicks();
		Run.particles(player.level(), ParticleTypes.CRIT, player.getEyePosition().add(0, 0.4, 0), 20, 0.4, 0.1);
		player.sendOverlayMessage(Component.translatable("lockout.boeller.deaf").withColor(0xFFC83D));
		match.markDirty();
	}

	void tick() {
		if (people.isEmpty()) return;
		int now = match.runningTicks();
		for (ServerPlayer player : match.playing()) {
			Person p = people.get(player.getUUID());
			if (p == null) continue;
			int t = now - p.deaf;
			Match.modifier(player, Attributes.MOVEMENT_SPEED, "bangs", t < DEAF ? -0.45 * (1 - t / (double) DEAF) - 0.05 : 0, Operation.ADD_MULTIPLIED_TOTAL);
			if (t == DEAF) match.markDirty();
			if (t < DEAF && t % 12 == 0) {
				double a = t * 0.5;
				Vec3 star = player.getEyePosition().add(Math.cos(a) * 0.5, 0.45, Math.sin(a) * 0.5);
				player.level().sendParticles(ParticleTypes.WAX_ON, star.x, star.y, star.z, 1, 0.02, 0.02, 0.02, 0);
			}
		}
	}

	void write(CompoundTag events, ServerPlayer viewer) {
		Person p = people.get(viewer.getUUID());
		if (p != null && match.runningTicks() - p.deaf < DEAF) events.putInt("deaf", p.deaf);
	}

	void forget(ServerPlayer player) {
		if (people.remove(player.getUUID()) == null) return;
		Match.modifier(player, Attributes.MOVEMENT_SPEED, "bangs", 0, Operation.ADD_MULTIPLIED_TOTAL);
		match.markDirty();
	}

	void clear() {
		match.online().forEach(this::forget);
		people.clear();
	}
}
