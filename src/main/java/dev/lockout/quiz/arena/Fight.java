package dev.lockout.quiz.arena;

import dev.lockout.quiz.Candidate;
import dev.lockout.quiz.Props;
import dev.lockout.quiz.Stagecraft;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** One candidate against monsters. What counts depends on the rule. */
final class Fight extends Game {
	enum Rule {
		/** All at once. */
		HORDE,
		/** Never more than a few at a time, one after the other, against the clock. */
		STREAM,
		/** Every wave has one more. */
		WAVES,
		/** Seconds, while more and more arrive. */
		LAST,
		/** Seconds, while something in the middle has to stay alive. */
		GUARD,
		/** Seconds without being caught by something strong. */
		DODGE,
		/** Hits taken before the end. */
		HITS,
		/** Creepers, and none of them may explode. */
		FUSE,
		/** Off the platform with them. */
		PUSH,
		/** Arrows caught with a shield. */
		SHIELD
	}

	private final Rule rule;
	private final String kit, set;
	private final List<String> foes;
	private final int seconds, together;
	private final List<Mob> alive = new ArrayList<>();
	private final List<LivingEntity> wards = new ArrayList<>();
	private int spawned, wave, hits;

	Fight(Rule rule, String set, String kit, String foes, int together, int seconds) {
		this.rule = rule;
		this.set = set;
		this.kit = kit;
		this.foes = List.of(foes.split(" "));
		this.together = together;
		this.seconds = seconds;
	}

	@Override
	public Stagecraft set() {
		if (rule == Rule.PUSH) return Sets.of("clouds", "platform", s -> {
			Sets.disc(s, 8, -1, "smooth_quartz*2 polished_diorite");
			Sets.disc(s, 6, -2, "quartz_block");
			Sets.disc(s, 3, -3, "gold_block");
			s.step(() -> s.ring(0, 0, 7.2, 8, (x, z) -> s.set(x, -1, z, "gold_block")));
		});
		return Sets.of(set);
	}

	@Override
	public int length() {
		return seconds * 20;
	}

	@Override
	protected Vec3 spawn(int index, int count) {
		return new Vec3(0, 0, rule == Rule.PUSH ? 0 : 6);
	}

	@Override
	protected Vec3 look() {
		return new Vec3(0, 0, -10);
	}

	@Override
	protected void equip(Candidate c, ServerPlayer p) {
		give(p, kit);
	}

	@Override
	protected void begin() {
		if (rule == Rule.GUARD) {
			int count = Math.max(1, together / 3);
			for (int i = 0; i < count; i++) {
				Mob ward = mob("villager", i * 1.5 - (count - 1) * 0.75, 0, 0);
				ward.getAttribute(Attributes.MAX_HEALTH).setBaseValue(30);
				ward.setHealth(30);
				ward.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0);
				wards.add(ward);
			}
		}
		if (rule == Rule.HORDE || rule == Rule.HITS || rule == Rule.DODGE) {
			int count = rule == Rule.HORDE ? target : together;
			for (int i = 0; i < count; i++) {
				Mob mob = arrive(i, count);
				mob.setNoAi(true);
			}
		}
	}

	private Mob arrive(int index, int count) {
		Vec3 at;
		if (rule == Rule.PUSH) at = circle(random.nextDouble() * 6.28, 3 + random.nextDouble() * 3, 0);
		else if (rule == Rule.HORDE) {
			// Rows in front of the candidate, nobody starts with somebody behind.
			int row = index / 9;
			at = new Vec3((index % 9 - Math.min(8, count - row * 9 - 1) / 2.0) * 2.4, 0, -7 - row * 2.6);
		} else at = circle(Math.PI + (random.nextDouble() - 0.5) * (rule == Rule.WAVES || rule == Rule.STREAM ? 2 : 5), rule == Rule.GUARD ? 15 : 13, 0);
		String type = foes.size() == 1 ? foes.getFirst() : rule == Rule.STREAM || rule == Rule.HORDE ? foes.get(spawned % foes.size()) : foes.get(Math.min(foes.size() - 1, random.nextInt(1 + spawned / 4 + 1)));
		Mob mob = foe(type, at.x, at.y, at.z);
		if (mob.getAttribute(Attributes.FOLLOW_RANGE) != null) mob.getAttribute(Attributes.FOLLOW_RANGE).setBaseValue(60);
		spawned++;
		alive.add(mob);
		if (running()) {
			Props.puff(level, ParticleTypes.POOF, mob.position().add(0, 1, 0), 12, 0.3, 0.02);
			noise(at.x, at.y, at.z, "block.trial_spawner.spawn_mob", 0.8, 1);
		}
		return mob;
	}

	@Override
	public void start() {
		super.start();
		alive.forEach(m -> m.setNoAi(false));
	}

	@Override
	protected void run() {
		Candidate c = players.getFirst();
		sweepItems();
		alive.removeIf(m -> {
			if (!m.isRemoved() && m.isAlive() && rule == Rule.PUSH && m.getY() < at(0, -4, 0).y) {
				m.discard();
				add(c, 1);
				return true;
			}
			return m.isRemoved() || !m.isAlive();
		});
		switch (rule) {
			case STREAM, PUSH, FUSE -> {
				if (alive.size() < together && age % 12 == 0 && spawned < target + together + 4) arrive(0, 1);
			}
			case WAVES -> {
				if (alive.isEmpty() && age % 20 == 0) {
					if (wave > 0) add(c, 1);
					wave++;
					if (score(c) < target) {
						for (int i = 0; i < wave + together; i++) arrive(i, wave + together);
						pop(c, "Welle " + wave, 0xFFC83D);
					}
				}
			}
			case LAST, GUARD -> {
				clock();
				int gap = Math.max(18, 70 - age / 25);
				if (age % gap == 0 && alive.size() < 26) arrive(0, 1);
			}
			case DODGE -> clock();
			case SHIELD -> {
				if (age % Math.max(9, 34 - age / 40) == 0) shoot(c);
			}
			default -> {
			}
		}
		if (rule == Rule.GUARD) {
			if (wards.stream().anyMatch(w -> !w.isAlive())) failed = true;
			if (age % 10 == 0) for (int i = 0; i < alive.size(); i++) {
				if (i % 3 != 2 && !wards.isEmpty()) alive.get(i).setTarget(wards.get(i % wards.size()));
			}
			hunt(alive.stream().filter(m -> m.getTarget() == null).toList());
			note(c, "Leben des Dorfbewohners: " + (int) Math.ceil(wards.getFirst().getHealth() / 2));
		} else {
			hunt(alive);
		}
		if (rule == Rule.FUSE) for (Mob m : alive) if (m instanceof net.minecraft.world.entity.monster.Creeper creeper && creeper.getSwelling(1) > 0.93) {
			failed = true;
			Props.puff(level, ParticleTypes.EXPLOSION_EMITTER, m.position(), 1, 0, 0);
			noise(local(m.position()).x, 0, local(m.position()).z, "entity.generic.explode", 1, 1);
			m.discard();
			break;
		}
	}

	private void shoot(Candidate c) {
		ServerPlayer p = body(c);
		if (p == null) return;
		// From the front, a little to the left and right: it is a test of reaction, not of eyes in the back of the head.
		double a = Math.PI + (random.nextDouble() - 0.5) * Math.min(3, 0.7 + age / 300.0);
		Vec3 from = at(0, 0, 0).add(circle(a, 14, 2));
		var arrow = new net.minecraft.world.entity.projectile.arrow.Arrow(net.minecraft.world.entity.EntityTypes.ARROW, level);
		arrow.setPos(from);
		Vec3 aim = p.getEyePosition().subtract(0, 0.4, 0).subtract(from);
		arrow.shoot(aim.x, aim.y + aim.horizontalDistance() * 0.11, aim.z, 1.7F, 1);
		arrow.setBaseDamage(1.6);
		level.addFreshEntity(arrow);
		keep(arrow);
		Vec3 l = local(from);
		noise(l.x, l.y, l.z, "entity.arrow.shoot", 1, 1);
	}

	/** An arrow on a raised shield does no damage and never reaches {@link #onHit}. */
	@Override
	protected boolean hurts(Candidate c, ServerPlayer p, DamageSource source) {
		if (rule == Rule.SHIELD && source.getDirectEntity() instanceof net.minecraft.world.entity.projectile.arrow.AbstractArrow arrow && p.isBlocking()) {
			Vec3 to = arrow.position().subtract(p.position()).multiply(1, 0, 1).normalize();
			if (to.dot(p.getLookAngle().multiply(1, 0, 1).normalize()) > 0.1) {
				add(c, 1);
				arrow.discard();
				noise(local(p.position()).x, 1, local(p.position()).z, "item.shield.block", 1, 1);
				return false;
			}
		}
		return rule != Rule.PUSH;
	}

	@Override
	protected void onHit(Candidate c, ServerPlayer p, DamageSource source, float damage) {
		if (rule == Rule.HITS && source.getEntity() instanceof Mob) {
			hits++;
			// The hit that kills does not count, nor one after it.
			if (p.getHealth() > 0) add(c, 1);
		}
	}

	@Override
	protected void onDown(Candidate c, ServerPlayer p) {
		if (rule == Rule.PUSH) {
			back(c, 30);
			return;
		}
		super.onDown(c, p);
	}

	@Override
	public boolean onAttack(Candidate c, ServerPlayer p, Entity target) {
		return rule != Rule.HITS && !wards.contains(target);
	}

	@Override
	public void onKill(Candidate c, LivingEntity victim) {
		if (rule == Rule.HORDE || rule == Rule.STREAM || rule == Rule.FUSE) add(c, 1);
	}

	@Override
	protected double floor() {
		return rule == Rule.PUSH ? -6 : -12;
	}
}
