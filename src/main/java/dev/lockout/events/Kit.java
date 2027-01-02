package dev.lockout.events;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** What one hero can do. One of these belongs to every player for as long as the event runs, also after a death. */
abstract class Kit {
	final Heroes run;
	final Hero hero;
	ServerPlayer p;
	final int[] ready = new int[5];
	/** Before this tick nothing works, the skin is still growing. */
	int wake;
	int energy;
	private int shownEnergy = -1, lastGain;
	/** While this is set the ulti runs, and the player is in the hands of its choreography. */
	boolean ulting;
	/** Until this tick nothing can hurt. */
	int untouchable;
	/** What the dragon has lost to this ulti. */
	float dragon;
	int keys, combo;
	private int comboAt;
	/** Since when each of the keys is down, or -1. */
	int punchSince = -1, skillSince = -1, moveSince = -1;
	/** What the client says it is doing: fly, swing, climb and so on. */
	String mode = "";
	Vec3 anchor;
	/** The biggest victim of this ulti. It waits for the last act. */
	LivingEntity star;
	/** Where the stage of the last act looks. The mouse has no say in it, or everything would swing around with it. */
	float staged = Float.NaN;

	Kit(Heroes run, Hero hero) {
		this.run = run;
		this.hero = hero;
	}

	/** At the start, after a death and after changing the dimension. */
	void passive() {
	}

	void tick() {
	}

	/** @return true if it happened */
	abstract boolean punch();

	abstract boolean skill();

	void skillHeld(int ticks) {
	}

	void skillReleased(int ticks) {
	}

	boolean move() {
		return false;
	}

	void moveHeld(int ticks) {
	}

	void moveReleased(int ticks) {
	}

	abstract boolean guard();

	/** @return true if it has begun */
	abstract boolean ulti();

	/** Ticks until each power is ready again; 0 when the hero counts on its own. */
	abstract int wait(int power);

	/** Whether holding the attack key goes on hitting. */
	boolean rapid() {
		return true;
	}

	float hurt(DamageSource source, float amount) {
		return amount;
	}

	/** Damage by the bare hands or weapon of the player. */
	float deals(LivingEntity victim, DamageSource source, float amount) {
		return amount;
	}

	void action(String what, int value) {
	}

	/** The end of the event or of the player. */
	void end() {
	}

	// ------------------------------------------------------------------ help

	ServerLevel level() {
		return p.level();
	}

	boolean held(int key) {
		return (keys & key) != 0;
	}

	Vec3 look() {
		return p.getLookAngle();
	}

	float yaw() {
		return Float.isNaN(staged) ? p.getYRot() : staged;
	}

	Vec3 flat() {
		return Vec3.directionFromRotation(0, yaw());
	}

	Vec3 side() {
		return Vec3.directionFromRotation(0, yaw() + 90);
	}

	Vec3 middle() {
		return p.position().add(0, p.getBbHeight() * 0.6, 0);
	}

	boolean asleep() {
		return run.time < wake;
	}

	void act(String clip, int ticks) {
		CompoundTag tag = new CompoundTag();
		tag.putInt("entity", p.getId());
		tag.putString("act", clip);
		tag.putInt("ticks", ticks);
		run.showAll("hero_act", tag);
	}

	void hear(String sound, double volume, double pitch) {
		run.hear(level(), p.position().add(0, 1, 0), sound, volume, pitch);
	}

	/** Counts hits that follow each other quickly. */
	int step(int of, int within) {
		combo = run.time - comboAt > within ? 0 : (combo + 1) % of;
		comboAt = run.time;
		return combo;
	}

	void again(int step) {
		combo = step;
		comboAt = run.time;
	}

	void charge(double amount) {
		if (ulting || energy >= Hero.FULL) return;
		int before = energy;
		energy = Math.min(Hero.FULL, energy + (int) Math.round(amount));
		if (before < Hero.FULL && energy >= Hero.FULL) {
			run.hearOnly(p, "ready", 0.9, 1);
			run.tell(p, "ready", net.minecraft.network.chat.Component.translatable("event.lockout.hero." + hero.key() + ".ulti"));
		}
	}

	void hit(double damage) {
		// Ten quick blows are not worth more than one good one.
		if (run.time - lastGain < 5) return;
		lastGain = run.time;
		charge(Math.min(64, 14 + damage * 4));
	}

	void showEnergy() {
		int shown = energy / 10;
		if (shown == shownEnergy) return;
		shownEnergy = shown;
		CompoundTag tag = new CompoundTag();
		tag.putInt("value", energy);
		run.show(p, "hero_energy", tag);
	}

	void refresh() {
		shownEnergy = -1;
	}
}
