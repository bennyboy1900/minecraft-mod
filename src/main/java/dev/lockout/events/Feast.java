package dev.lockout.events;

import dev.lockout.game.Abilities;
import dev.lockout.game.Match;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Who has eaten a döner, what was in it, and what is left of it in the face. Goes on when the stand is long gone. */
public final class Feast {
	/** So many one after the other are too many. */
	static final int TOO_MANY = 5;
	/** The next one counts as one more as long as the one before is not longer ago than this. */
	private static final int ROW = 600;
	static final int STAINS = 1200;
	private static final int DIGESTS = 1200, RUMBLES = 320, HEAVY = 700;
	private static final double REACH = 5.5;

	private static final class Person {
		int row, last = -100000;
		int garlic, garlicPower;
		int stains, until;
		int rumble = -1, rumbled = -100000;
		/** Too full to walk properly until then. */
		int heavy;
	}

	private final Match match;
	private final EventsMode events;
	private final Map<UUID, Person> people = new HashMap<>();

	Feast(EventsMode events, Match match) {
		this.events = events;
		this.match = match;
	}

	void eat(ServerPlayer player, ItemStack doener) {
		Person p = people.computeIfAbsent(player.getUUID(), id -> new Person());
		int now = match.runningTicks(), extras = Doener.extras(doener);
		String rare = Doener.rare(doener);
		p.row = now - p.last <= ROW ? p.row + 1 : 1;
		p.last = now;
		player.setHealth(player.getMaxHealth());
		player.getFoodData().setFoodLevel(20);
		player.getFoodData().setSaturation(20);
		p.stains = (now < p.until ? p.stains : 0) | extras >> Doener.SAUCES;
		p.until = now + STAINS;
		match.markDirty();
		if (p.row >= TOO_MANY) {
			p.row = 0;
			p.garlic = 0;
			p.heavy = now + HEAVY;
			events.drugs().sleep(player, "doener");
			player.sendOverlayMessage(Component.translatable("lockout.doener.coma").withColor(0xFFC83D));
			return;
		}
		boolean rainbow = rare.equals(Doener.RAINBOW);
		double longer = (1 + 0.5 * Math.min(2, p.row - 1)) * (rainbow ? 2 : rare.isEmpty() ? 1 : 1.5);
		int ticks = (int) (Doener.seconds(extras) * 20 * longer), power = (p.row >= 3 ? 1 : 0) + (rare.isEmpty() ? 0 : 1);
		List<String> parts = new ArrayList<>();
		parts.add(Doener.MEATS.get(Doener.meat(doener)));
		for (int i = 0; i < Doener.EXTRAS.size(); i++) if ((extras & 1 << i) != 0) parts.add(Doener.EXTRAS.get(i));
		for (String part : parts) {
			Holder<MobEffect> effect = Doener.effect(part);
			if (effect != null) player.addEffect(new MobEffectInstance(effect, ticks, power, false, false, true));
		}
		if ((extras & Doener.GARLIC) != 0) {
			p.garlic = now + ticks;
			p.garlicPower = power;
		}
		if (rainbow) events.drugs().aura(player, Math.min(ticks, 1200));
		if (!rare.isEmpty()) {
			Run.sound(player, Run.named("block.amethyst_block.chime"), 1.5F, rainbow ? 1.4F : 1);
			Run.particles(player.level(), rainbow ? ParticleTypes.FIREWORK : ParticleTypes.WAX_ON, player.position().add(0, 1.2, 0), 30, 0.4, 0.1);
		}
		player.sendOverlayMessage(Component.translatable("lockout.doener." + (p.row == TOO_MANY - 1 ? "last" : p.row > 1 ? "again" : "eaten"), p.row, ticks / 20).withColor(0xFFC83D));
	}

	/** Sauce on the fingers, too. */
	boolean stained(LivingEntity player) {
		Person p = people.get(player.getUUID());
		return p != null && match.runningTicks() < p.until;
	}

	int stains(LivingEntity player) {
		return stained(player) ? people.get(player.getUUID()).stains : 0;
	}

	void tick() {
		if (people.isEmpty()) return;
		int now = match.runningTicks();
		for (ServerPlayer player : match.playing()) {
			Person p = people.get(player.getUUID());
			if (p == null) continue;
			if (!player.isAlive()) {
				forget(player);
				continue;
			}
			if (now < p.garlic && now % 4 == 0) garlic(player, p, now);
			if (now == p.until) match.markDirty();
			Match.modifier(player, Attributes.MOVEMENT_SPEED, "feast", now < p.heavy && !events.drugs().lying(player) ? -0.35 : 0, Operation.ADD_MULTIPLIED_TOTAL);
			// Meat, sauce and whatever the dealer had in his coat do not get along with each other.
			if (p.rumble < 0 && now - p.last < DIGESTS && p.rumbled < p.last && events.drugs().high(player)) {
				p.rumble = now;
				p.rumbled = now;
				player.sendOverlayMessage(Component.translatable("lockout.doener.rumble").withColor(0xB7E36A));
			}
			if (p.rumble >= 0) rumble(player, p, now - p.rumble);
		}
	}

	/** Whatever has a nose and bad intentions keeps its distance. */
	private void garlic(ServerPlayer player, Person p, int now) {
		double reach = REACH + p.garlicPower * 1.5;
		for (Mob mob : Run.mobs(player.level(), player.position(), reach)) {
			if (!(mob instanceof Enemy) || mob instanceof EnderDragon || mob instanceof WitherBoss) continue;
			Vec3 away = mob.position().subtract(player.position()).multiply(1, 0, 1);
			double far = away.length();
			if (far > reach) continue;
			away = far < 0.1 ? player.getLookAngle().multiply(1, 0, 1).normalize() : away.scale(1 / far);
			double force = 0.12 + 0.3 * (1 - far / reach);
			mob.setDeltaMovement(mob.getDeltaMovement().add(away.x * force, mob.onGround() ? 0.06 : 0, away.z * force));
			mob.needsSync = true;
			if (now % 40 == 0) Run.particles(player.level(), ParticleTypes.SNEEZE, mob.getEyePosition(), 4, 0.2, 0.01);
		}
		if (now % 20 == 0) Run.particles(player.level(), ParticleTypes.SNEEZE, player.getEyePosition().add(player.getLookAngle().scale(0.5)), 2, 0.12, 0.01);
	}

	/** Every blast throws back whoever stands around, and pushes forward whoever it came from. */
	private void rumble(ServerPlayer player, Person p, int t) {
		if (t >= RUMBLES) {
			p.rumble = -1;
			return;
		}
		if (t % 40 != 20 || events.drugs().lying(player)) {
			if (t % 40 == 5) Run.sound(player, Run.named("lockout:doener.rumble"), 0.8F, 0.9F + player.getRandom().nextFloat() * 0.3F);
			return;
		}
		Run.sound(player, Run.named("lockout:doener.fart"), 1.2F, 0.8F + player.getRandom().nextFloat() * 0.5F);
		Drugs.shove(player, 5, 1.1);
		Vec3 look = player.getLookAngle().multiply(1, 0, 1).normalize(), behind = player.position().add(look.scale(-0.35)).add(0, 0.75, 0);
		Run.particles(player.level(), ParticleTypes.SNEEZE, behind, 26, 0.25, 0.05);
		player.level().sendParticles(ParticleTypes.CLOUD, behind.x, behind.y, behind.z, 0, -look.x, 0.1, -look.z, 0.4);
		Abilities.push(player, look.scale(0.75).add(0, 0.42, 0));
		events.softLanding(player, 60);
	}

	void write(CompoundTag events, ServerPlayer viewer) {
		int now = match.runningTicks();
		CompoundTag stains = new CompoundTag(), bellies = new CompoundTag();
		for (ServerPlayer player : match.playing()) {
			Person p = people.get(player.getUUID());
			if (p == null) continue;
			String id = Integer.toString(player.getId());
			if (now < p.until) stains.putIntArray(id, new int[]{p.stains, p.until});
			// Grows with every one, and goes away slowly.
			int full = now < p.heavy ? TOO_MANY : p.row;
			if (full > 1 && now < Math.max(p.last + ROW, p.heavy)) bellies.putIntArray(id, new int[]{full, p.last, Math.max(p.last + ROW, p.heavy)});
		}
		if (!stains.isEmpty()) events.put("stains", stains);
		if (!bellies.isEmpty()) events.put("bellies", bellies);
	}

	void forget(ServerPlayer player) {
		if (people.remove(player.getUUID()) == null) return;
		Match.modifier(player, Attributes.MOVEMENT_SPEED, "feast", 0, Operation.ADD_MULTIPLIED_TOTAL);
		match.markDirty();
	}

	void clear() {
		match.online().forEach(this::forget);
		people.clear();
	}
}
