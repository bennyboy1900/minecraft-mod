package dev.lockout.events;

import dev.lockout.events.Catalog.Group;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** Events without anything new in the pockets: hearts, speed, levels or a blow simply mean something else for a while. */
abstract class BaseStats extends Run {
	/** Other players are not made of paper. */
	private static final double FAIR = 3;

	/** The blow that is just being dealt. */
	private record Blow(ServerPlayer p, LivingEntity victim, double strength, float amount, int at) {
	}

	private Blow last;

	static List<EventDef> body() {
		Group g = new Group("body");
		g.add("last_heart", "totem_of_undying", "mixed", 3, 75, 1.3, "health speed", s -> true, LastHeart::new);
		g.add("momentum", "wind_charge", "mixed", 3, 75, 1.3, "speed push", s -> s.grounded(), Momentum::new);
		return g.list;
	}

	/** Half of them make life harder, the other half cut both ways. */
	static List<EventDef> habits() {
		Group g = new Group("body");
		g.add("wind_up", "iron_sword", "mixed", 3, 75, 1.2, "strike", s -> true, WindUp::new);
		g.add("trex_arms", "armadillo_scute", "bad", 3, 60, 1.2, "reach", s -> true, TrexArms::new);
		g.add("out_of_breath", "sponge", "bad", 3, 60, 1.2, "air speed", s -> s.grounded(), OutOfBreath::new);
		g.add("bleeding", "redstone", "bad", 3, 70, 1.2, "health sneak", s -> true, Bleeding::new);
		g.add("turtle", "turtle_helmet", "mixed", 3, 75, 1.2, "sneak body", s -> true, Turtle::new);
		g.add("bullseye", "target", "mixed", 3, 75, 1.2, "strike victim", s -> true, Bullseye::new);
		g.add("variety", "salmon", "mixed", 3, 75, 1.2, "strike", s -> true, Variety::new);
		return g.list;
	}

	static List<EventDef> loot() {
		Group g = new Group("loot");
		g.add("level_up", "experience_bottle", "good", 3, 90, 1.3, "health card", s -> true, LevelUp::new);
		return g.list;
	}

	/** Somebody has to take the blows. */
	@Override
	protected void tick(ServerPlayer p) {
		if (time % 80 == 10 && left() > 120) reinforce(p, power > 1 ? 8 : 6, time < 20 ? 4 : 2);
	}

	/** How many times as hard this player hits right now. */
	double strength(ServerPlayer p) {
		return 1;
	}

	/** The same, if it matters who is hit and where from. */
	double strength(ServerPlayer p, LivingEntity victim, DamageSource source) {
		return strength(p);
	}

	/** What the blow would do without the event. */
	float base(ServerPlayer p, float amount) {
		return amount;
	}

	/** Called for every blow with the bare result, before anybody has died of it. */
	void landed(ServerPlayer p, LivingEntity victim, double strength) {
	}

	@Override
	protected float damageDealt(ServerPlayer p, LivingEntity victim, DamageSource source, float amount) {
		if (source.getDirectEntity() != p || amount <= 0) return amount;
		double strength = strength(p, victim, source);
		if (victim instanceof ServerPlayer) strength = Math.min(FAIR, strength);
		landed(p, victim, strength);
		last = new Blow(p, victim, strength, (float) (base(p, amount) * strength), time);
		return last.amount;
	}

	/** Every blow shows what it was worth. */
	@Override
	protected void harmed(LivingEntity victim, DamageSource source, float taken) {
		if (last != null && last.victim == victim && last.at == time) number(taken);
	}

	@Override
	protected void fallen(LivingEntity victim) {
		if (last != null && last.victim == victim && last.at == time) number(last.amount);
	}

	private void number(float taken) {
		LivingEntity victim = last.victim;
		CompoundTag tag = at(victim.position().add(0, victim.getBbHeight() * 0.85, 0));
		tag.putFloat("amount", taken);
		tag.putDouble("strength", last.strength);
		tag.putInt("entity", last.p.getId());
		tag.putInt("other", victim.getId());
		showAll("stat_hit", tag);
		last = null;
	}

	/** Dust of whatever lies below. */
	static void kick(ServerLevel level, Vec3 feet, int count, double spread) {
		BlockPos below = BlockPos.containing(feet.x, feet.y - 0.2, feet.z);
		BlockState state = level.getBlockState(below);
		if (!state.isAir()) level.sendParticles(dust(state), feet.x, feet.y + 0.1, feet.z, count, spread, 0.05, spread, 0.12);
	}
}
