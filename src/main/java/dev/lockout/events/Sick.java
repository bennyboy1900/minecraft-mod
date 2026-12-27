package dev.lockout.events;

import dev.lockout.events.Disease.Symptom;
import net.minecraft.core.Holder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Everybody comes down with something else. The server decides who has what and when an attack comes, everything that can be
 * seen or heard happens on the clients, for all players around. Nothing here ever takes a heart.
 */
final class Sick extends Run {
	/** Whoever is hit in the middle of an attack can run away for so long. */
	private static final int ADRENALINE = 60;
	/** A bad effect lasts longer, but never by more than this. */
	private static final int LONGER = 200;

	private static final class Patient {
		final Disease disease;
		final int level;
		Symptom now;
		int since, next, awake;
		/** Ticks of running that are left. */
		double breath;
		boolean winded, stood = true;
		double speed = 1, jump = 1, dig = 1, hit = 1;
		int told = -1;
		/** How long every bad effect was still going to last when it was last looked at. */
		final Map<Holder<MobEffect>, Integer> effects = new HashMap<>();

		Patient(Disease disease, int level) {
			this.disease = disease;
			this.level = level;
			breath = disease.breath(level);
		}
	}

	private final Map<UUID, Patient> patients = new HashMap<>();
	/** Everybody draws from the same pile, so nobody has what somebody else has until all of them are gone. */
	private final List<Disease> pile = new ArrayList<>();

	static List<EventDef> list() {
		Catalog.Group g = new Catalog.Group("body");
		g.add("diseases", "fermented_spider_eye", "bad", 3, 90, 1.4, "body speed picture food camera push input", s -> true, Sick::new);
		return g.list;
	}

	@Override
	protected void start() {
		length = match.settings.getInt("disease_time") * 20;
	}

	private int level() {
		int level = switch (match.settings.get("disease_strength")) {
			case "mild" -> 1;
			case "medium" -> 2;
			case "severe" -> 3;
			default -> 1 + random.nextInt(3);
		};
		return power < 1 ? Math.min(level, 2) : level;
	}

	@Override
	protected void join(ServerPlayer p) {
		Patient old = patients.get(p.getUUID());
		if (old != null) {
			// A new body knows nothing of what held back the old one.
			old.speed = old.jump = old.dig = old.hit = 1;
			old.now = null;
			old.next = time + 60;
			old.told = -1;
			old.effects.clear();
			return;
		}
		if (pile.isEmpty()) {
			pile.addAll(List.of(Disease.values()));
			Collections.shuffle(pile, new java.util.Random(random.nextLong()));
		}
		give(p, new Patient(pile.removeLast(), level()));
	}

	/** For tests: gives somebody exactly this. */
	boolean infect(ServerPlayer p, Disease disease, int level) {
		Patient before = patients.get(p.getUUID()), patient = new Patient(disease, level);
		if (before != null) {
			patient.speed = before.speed;
			patient.jump = before.jump;
			patient.dig = before.dig;
			patient.hit = before.hit;
		}
		give(p, patient);
		// Nobody who tests it wants to wait.
		patient.next = time + 20;
		return true;
	}

	private void give(ServerPlayer p, Patient patient) {
		patient.next = time + 60 + random.nextInt(40);
		patients.put(p.getUUID(), patient);
		// A new list each time, so that everybody notices that it has changed.
		CompoundTag all = data.getCompoundOrEmpty("sick").copy();
		all.putIntArray(p.getUUID().toString(), new int[]{patient.disease.ordinal(), patient.level});
		data.put("sick", all);
		match.markDirty();
	}

	// ------------------------------------------------------------------ attacks

	/** Nobody is held while falling, swimming, climbing, riding, in need, or right at a cliff. */
	private boolean safe(ServerPlayer p, Symptom s) {
		if (p.isSleeping() || p.isSpectator()) return false;
		if (!s.holds) return true;
		return p.onGround() && !p.isPassenger() && !p.isInWater() && !p.isInLava() && !p.isOnFire() && p.getHealth() > 6 && time >= patients.get(p.getUUID()).awake;
	}

	private void begin(ServerPlayer p, Patient patient, Symptom s) {
		patient.now = s;
		patient.since = time;
		CompoundTag tag = new CompoundTag();
		tag.putString("who", p.getUUID().toString());
		tag.putInt("symptom", s.ordinal());
		tag.putInt("seed", random.nextInt(1 << 16));
		showAll("sick_symptom", tag);
	}

	/** Has woken up or been torn out of it: everybody else sees that too. */
	private void free(ServerPlayer p, Patient patient) {
		rest(patient);
		CompoundTag tag = new CompoundTag();
		tag.putString("who", p.getUUID().toString());
		showAll("sick_free", tag);
	}

	/** Everybody else nearby who is not busy already has to cough. */
	private void infect(ServerPlayer p, double near) {
		for (ServerPlayer other : players()) {
			Patient patient = patients.get(other.getUUID());
			if (other == p || patient == null || patient.now != null || other.level() != p.level() || other.distanceTo(p) > near || !other.hasLineOfSight(p)) continue;
			begin(other, patient, Symptom.COUGH);
		}
	}

	private Symptom next(ServerPlayer p, Patient patient) {
		// In the shade there is nothing that could blind anybody.
		if (patient.disease == Disease.MEASLES && !sunny(p)) return Symptom.COUGH;
		return choose(patient.disease.symptoms);
	}

	private static boolean sunny(ServerPlayer p) {
		ServerLevel level = p.level();
		return level.isBrightOutside() && level.canSeeSky(p.blockPosition().above()) && !level.isRainingAt(p.blockPosition().above());
	}

	private static boolean meadow(ServerPlayer p) {
		var at = p.blockPosition();
		return p.level().getBlockState(at.below()).is(net.minecraft.world.level.block.Blocks.GRASS_BLOCK) || p.level().getBlockState(at).is(net.minecraft.tags.BlockTags.FLOWERS);
	}

	private void rest(Patient patient) {
		Disease d = patient.disease;
		patient.now = null;
		patient.next = time + (int) ((d.least + random.nextInt(d.most - d.least)) / Math.sqrt(Disease.strength(patient.level)));
	}

	@Override
	protected void tick(ServerPlayer p) {
		Patient patient = patients.get(p.getUUID());
		if (patient == null) return;
		int age = time - patient.since;
		if (patient.now != null && age >= patient.now.ticks) rest(patient);
		// One that began now would be cut off by the end.
		else if (patient.now == null && time >= patient.next && left() > 30) {
			Symptom s = next(p, patient);
			if (safe(p, s)) begin(p, patient, s);
		}
		if (patient.now != null) attack(p, patient, time - patient.since);
		if (patient.disease.breath > 0) breathe(p, patient);
		// Hunger that comes on top, whatever is done. The rest is in exhaustion().
		if (patient.disease == Disease.SALMONELLA && every(20)) p.causeFoodExhaustion((float) (0.07 * Disease.strength(patient.level)));
		if (patient.disease == Disease.HIV) worsen(p, patient);
		if (patient.disease == Disease.MIGRAINE && p.isSprinting() && time % 2 == 0) patient.next--;
		if (patient.disease == Disease.HAYFEVER && meadow(p)) patient.next--;
		if (patient.disease == Disease.GOUT) {
			if (p.onGround() && !patient.stood) patient.next -= 30;
			patient.stood = p.onGround();
		}
		body(p, patient);
	}

	private void attack(ServerPlayer p, Patient patient, int age) {
		switch (patient.now) {
			case VOMIT -> {
				// Always leaves enough to run.
				int food = p.getFoodData().getFoodLevel();
				if (age == Disease.VOMITS && food > 7) p.getFoodData().setFoodLevel(Math.max(7, food - 1 - patient.level));
			}
			case CRAMP -> {
				if (age == 8 && patient.disease == Disease.SALMONELLA) p.causeFoodExhaustion((float) (0.8 * Disease.strength(patient.level)));
			}
			case SPASM -> {
				if (age % 8 != 0 || time < patient.awake) return;
				double angle = random.nextDouble() * Math.PI * 2, far = 0.16 * Disease.strength(patient.level);
				Vec3 jerk = new Vec3(Math.cos(angle) * far, 0, Math.sin(angle) * far);
				if (p.onGround() && ground(p, jerk)) push(p, jerk);
			}
			case COUGH -> {
				if (age == Disease.COUGHS[1] && patient.disease == Disease.PLAGUE) infect(p, 5);
			}
			case COLLAPSE -> {
				if (age == 30) infect(p, 5);
			}
			case LUNGE -> {
				if (age == Disease.LEAPS) leap(p, 0.62 + 0.12 * patient.level, 0.26, false);
			}
			case BLOW -> {
				if (age != Disease.BLOWS) return;
				leap(p, 0.3 + 0.12 * patient.level, 0.2, false);
				infect(p, 4);
			}
			case SNEEZES -> {
				for (int at : Disease.ALLERGY) if (age == at) leap(p, 0.2 + 0.07 * patient.level, 0.08, true);
			}
			case HIC -> {
				if (age != 2) return;
				if (p.onGround() && time >= patient.awake) push(p, new Vec3(0, 0.2 + 0.05 * patient.level, 0));
				// Nobody can swallow anything like this.
				if (p.isUsingItem() && p.getUseItem().has(net.minecraft.core.component.DataComponents.CONSUMABLE)) p.stopUsingItem();
			}
			default -> {
			}
		}
	}

	/** Forward or backward off the ground, but never where there is nothing to land on. */
	private void leap(ServerPlayer p, double fast, double up, boolean back) {
		Vec3 way = Vec3.directionFromRotation(0, p.getYRot()).scale(back ? -1 : 1);
		if (!p.onGround() || time < patients.get(p.getUUID()).awake || p.isPassenger()) return;
		for (int i = 1; i <= (int) Math.ceil(fast * 6); i++) if (!ground(p, way.scale(i / 9.0))) return;
		push(p, way.scale(fast).add(0, up, 0));
	}

	/** Whether there is something to stand on where the jerk leads, and nothing that burns. */
	private static boolean ground(ServerPlayer p, Vec3 jerk) {
		ServerLevel level = p.level();
		for (int i = 0; i < 9; i++) {
			// All around, because somebody who walks goes on walking.
			Vec3 to = p.position().add(i == 8 ? jerk.scale(9) : new Vec3(Math.cos(i * Math.PI / 4), 0, Math.sin(i * Math.PI / 4)).scale(1.6));
			AABB below = new AABB(to.x - 0.3, to.y - 2.2, to.z - 0.3, to.x + 0.3, to.y + 0.5, to.z + 0.3);
			if (level.noCollision(p, below)) return false;
			if (net.minecraft.core.BlockPos.betweenClosedStream(below).anyMatch(b -> level.getFluidState(b).is(FluidTags.LAVA) || level.getBlockState(b).is(net.minecraft.world.level.block.Blocks.CACTUS)
					|| level.getBlockState(b).is(net.minecraft.world.level.block.Blocks.MAGMA_BLOCK) || level.getBlockState(b).is(net.minecraft.tags.BlockTags.FIRE))) return false;
		}
		return true;
	}

	private void breathe(ServerPlayer p, Patient patient) {
		int full = patient.disease.breath(patient.level);
		patient.breath = Math.clamp(patient.breath + (p.isSprinting() ? -1 : 0.6), 0, full);
		boolean before = patient.winded;
		if (patient.breath <= 0) patient.winded = true;
		else if (patient.breath >= full * 0.45) patient.winded = false;
		if (patient.winded) p.setSprinting(false);
		// Out of breath: that makes everybody cough.
		if (patient.winded && !before && patient.disease == Disease.COVID && patient.now == null) patient.next = Math.min(patient.next, time + 4);
		int told = (int) Math.round(patient.breath * 40 / full) * 2 + (patient.winded ? 1 : 0);
		if (told == patient.told) return;
		patient.told = told;
		CompoundTag tag = new CompoundTag();
		tag.putFloat("left", (float) (patient.breath / full));
		tag.putBoolean("winded", patient.winded);
		show(p, "sick_breath", tag);
	}

	/** What the body can still do. Attributes are only touched when something changes. */
	private void body(ServerPlayer p, Patient patient) {
		Disease d = patient.disease;
		Symptom s = time < patient.awake ? null : patient.now;
		int level = patient.level;
		double speed = Disease.weaker(d.speed, level);
		if (s != null) speed *= Disease.weaker(s.speed(time - patient.since), level);
		// The fear of water.
		if (d == Disease.RABIES && time >= patient.awake && p.isInWaterOrRain()) speed *= Disease.weaker(0.7, level);
		if (d == Disease.MEASLES && sunny(p)) speed *= Disease.weaker(0.94, level);
		double jump = s != null && s.holds ? 0 : 1, dig = 1, hit = 1;
		if (d == Disease.FLU) dig = Disease.weaker(0.88, level);
		if (d == Disease.MONO) dig = Disease.weaker(0.82, level);
		if (s == Symptom.SCRATCH) {
			dig *= Disease.weaker(0.5, level);
			hit = Disease.weaker(0.6, level);
		}
		if (speed != patient.speed) multiply(p, Attributes.MOVEMENT_SPEED, patient.speed = speed);
		if (jump != patient.jump) multiply(p, Attributes.JUMP_STRENGTH, patient.jump = jump);
		if (dig != patient.dig) multiply(p, Attributes.BLOCK_BREAK_SPEED, patient.dig = dig);
		if (hit != patient.hit) multiply(p, Attributes.ATTACK_SPEED, patient.hit = hit);
	}

	// ------------------------------------------------------------------ what gets weaker

	/** Every bad effect that is new or has been renewed lasts longer, and with a severe case it is a level stronger. */
	private void worsen(ServerPlayer p, Patient patient) {
		for (MobEffectInstance e : List.copyOf(p.getActiveEffects())) {
			Holder<MobEffect> kind = e.getEffect();
			if (kind.value().getCategory() != MobEffectCategory.HARMFUL || e.isInfiniteDuration()) continue;
			int before = patient.effects.getOrDefault(kind, 0), now = e.getDuration();
			if (now > before) {
				now += Math.min(LONGER, (int) (now * 0.5 * Disease.strength(patient.level)));
				// Withering can kill, so that one only lasts longer.
				int more = patient.level >= 3 && !kind.is(MobEffects.WITHER) ? 1 : 0;
				p.addEffect(new MobEffectInstance(kind, now, Math.min(4, e.getAmplifier() + more), e.isAmbient(), e.isVisible(), e.showIcon()));
				show(p, "sick_worse", new CompoundTag());
			}
			patient.effects.put(kind, now);
		}
		patient.effects.keySet().removeIf(k -> !p.hasEffect(k));
	}

	@Override
	protected float healing(ServerPlayer p, float amount) {
		Patient patient = patients.get(p.getUUID());
		return patient == null || patient.disease != Disease.HIV ? amount : amount * (float) Disease.weaker(0.7, patient.level);
	}

	@Override
	protected float exhaustion(ServerPlayer p, float amount) {
		Patient patient = patients.get(p.getUUID());
		return patient == null || patient.disease != Disease.SALMONELLA && patient.disease != Disease.RABIES ? amount : amount * (float) (1 + (patient.disease == Disease.RABIES ? 0.5 : 1.4) * Disease.strength(patient.level));
	}

	@Override
	protected float damageDealt(ServerPlayer p, LivingEntity victim, DamageSource source, float amount) {
		Patient patient = patients.get(p.getUUID());
		if (patient == null) return amount;
		double left = patient.disease == Disease.FLU ? 0.75 : 1;
		if (patient.now == Symptom.WEAK) left = 0.7;
		// At least one good thing about it.
		if (patient.disease == Disease.RABIES) return amount * (1.15F + 0.1F * patient.level);
		return amount * (float) Disease.weaker(left, patient.level);
	}

	@Override
	protected void hurt(ServerPlayer p, DamageSource source, float amount) {
		Patient patient = patients.get(p.getUUID());
		if (patient == null || source.getEntity() == null) return;
		patient.awake = time + ADRENALINE;
		if (patient.now != null && patient.now.holds) free(p, patient);
	}

	@Override
	protected void stop() {
		patients.clear();
	}
}
