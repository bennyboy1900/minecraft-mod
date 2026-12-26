package dev.lockout.events;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Two who hit each other at the same moment get faster and stronger, the more exactly the better. Whoever hits alone only pushes. */
public final class HighFive extends Duo {
	/** Ticks from the second blow to the hands meeting, for each strength. The sounds are made for exactly this, see tools/duo_sounds.py. */
	public static final int[] WINDUP = {5, 7, 10, 14};
	/** All of it. Only the strongest one is filmed from outside. */
	public static final int[] FILM = {18, 24, 30, 68};
	/** How far apart both blows may be. */
	private static final int[] EXACT = {8, 5, 3, 1};
	private static final int[] SECONDS = {5, 8, 12, 20};
	private static final double[] SPEED = {1.15, 1.3, 1.5, 1.75}, STRENGTH = {1.25, 1.5, 2, 3};
	private static final double REACH = 4.5;
	/** Ticks until the next push of the same player. */
	private static final int PAUSE = 8;

	private record Raised(ServerPlayer by, ServerPlayer to, int at) {
	}

	private record Boost(int tier, int until) {
	}

	private static final class Clap extends Act {
		final int tier;

		Clap(ServerPlayer a, ServerPlayer b, int tier) {
			super(a, b, FILM[tier]);
			this.tier = tier;
		}
	}

	private final Map<UUID, Raised> raised = new HashMap<>();
	private final Map<UUID, Boost> boosts = new HashMap<>();
	private final Map<UUID, Integer> rests = new HashMap<>();

	/** 0 to 3 for that many ticks between two blows. */
	static int tier(int apart) {
		int tier = 0;
		while (tier < 3 && apart <= EXACT[tier + 1]) tier++;
		return tier;
	}

	@Override
	protected boolean fists() {
		return true;
	}

	@Override
	protected void punch(ServerPlayer p) {
		if (p.isSpectator() || busy(p) || raised.containsKey(p.getUUID())) return;
		ServerPlayer o = CrewEvents.seen(p, players(), REACH, 0.35);
		if (o == null || busy(o)) return;
		Raised other = raised.get(o.getUUID());
		if (other != null && other.to == p) {
			raised.remove(o.getUUID());
			clap(o, p, time - other.at);
			return;
		}
		if (time < rests.getOrDefault(p.getUUID(), 0)) return;
		raised.put(p.getUUID(), new Raised(p, o, time));
		CompoundTag tag = new CompoundTag();
		tag.putInt("entity", p.getId());
		tag.putInt("other", o.getId());
		tag.putInt("ticks", EXACT[0]);
		showAll("five_up", tag);
	}

	private void clap(ServerPlayer a, ServerPlayer b, int apart) {
		Clap clap = new Clap(a, b, tier(apart));
		begin(clap, 1.3 * Math.max(0.3, (a.getScale() + b.getScale()) / 2), 0.5, 14);
		CompoundTag tag = tag(clap, middle(clap, 1.25 * (a.getScale() + b.getScale()) / 2));
		tag.putInt("tier", clap.tier);
		tag.putInt("apart", apart * 50);
		showAll("five", tag);
	}

	@Override
	protected void act(Act act) {
		Clap clap = (Clap) act;
		if (act.age != WINDUP[clap.tier]) return;
		boost(act.a, clap.tier);
		boost(act.b, clap.tier);
		if (clap.tier < 2) return;
		// Everything around feels it.
		Vec3 at = middle(act, 0.5);
		double wide = clap.tier == 3 ? 8 : 5;
		for (Mob m : mobs(act.a.level(), at, wide)) {
			Vec3 away = m.position().subtract(at).multiply(1, 0, 1);
			if (away.length() < wide) push(m, away.normalize().scale(clap.tier == 3 ? 1.4 : 0.9).add(0, 0.4, 0));
		}
	}

	private void boost(ServerPlayer p, int tier) {
		int until = time + SECONDS[tier] * 20 + FILM[tier] - WINDUP[tier];
		Boost before = boosts.get(p.getUUID());
		// A weak one never takes away a strong one.
		if (before != null && before.tier > tier) tier = before.tier;
		if (before != null) until = Math.max(until, before.until);
		boosts.put(p.getUUID(), new Boost(tier, until));
		apply(p);
		tell();
	}

	private void apply(ServerPlayer p) {
		Boost b = boosts.get(p.getUUID());
		multiply(p, Attributes.MOVEMENT_SPEED, b == null ? 1 : SPEED[b.tier]);
		multiply(p, Attributes.ATTACK_DAMAGE, b == null ? 1 : STRENGTH[b.tier]);
	}

	/** Everybody sees who is glowing. */
	private void tell() {
		CompoundTag all = new CompoundTag();
		each(p -> {
			Boost b = boosts.get(p.getUUID());
			if (b != null) all.putInt(Integer.toString(p.getId()), b.tier);
		});
		data.put("boosts", all);
		match.markDirty();
	}

	@Override
	protected void tick() {
		super.tick();
		for (Iterator<Raised> i = raised.values().iterator(); i.hasNext(); ) {
			Raised r = i.next();
			if (time - r.at <= EXACT[0]) continue;
			i.remove();
			rests.put(r.by.getUUID(), time + PAUSE);
			if (!r.by.isAlive() || !r.to.isAlive() || r.to.hasDisconnected() || r.by.level() != r.to.level() || busy(r.to) || busy(r.by) || r.by.distanceTo(r.to) > REACH + 1.5) continue;
			shove(r.by, r.to);
		}
	}

	/** Nobody answered. */
	private void shove(ServerPlayer by, ServerPlayer to) {
		Vec3 way = to.position().subtract(by.position()).multiply(1, 0, 1);
		way = way.lengthSqr() < 1e-4 ? by.getLookAngle().multiply(1, 0, 1).normalize() : way.normalize();
		launch(to, way.scale(0.7 * Math.min(1.2, 0.7 + power * 0.3)).add(0, 0.36, 0));
		softLanding(to, 80);
		CompoundTag tag = at(to.position().add(0, to.getBbHeight() * 0.65, 0));
		tag.putInt("entity", by.getId());
		tag.putDouble("dx", way.x);
		tag.putDouble("dz", way.z);
		showAll("five_push", tag);
	}

	@Override
	protected void tick(ServerPlayer p) {
		Boost b = boosts.get(p.getUUID());
		if (b == null) return;
		if (every(4)) gauge(p, Math.max(0, b.until - time), SECONDS[b.tier] * 20);
		if (time < b.until) return;
		boosts.remove(p.getUUID());
		apply(p);
		gauge(p, 0, 0);
		tell();
	}

	@Override
	protected void join(ServerPlayer p) {
		// The entity may be a new one, after a portal for example.
		if (!boosts.containsKey(p.getUUID())) return;
		apply(p);
		tell();
	}

	@Override
	protected void fallen(LivingEntity victim) {
		if (boosts.remove(victim.getUUID()) != null) tell();
	}

	@Override
	protected void leave(ServerPlayer p) {
		super.leave(p);
		raised.values().removeIf(r -> r.by == p || r.to == p);
	}

	static List<EventDef> list() {
		Catalog.Group g = new Catalog.Group("multiplayer");
		g.add("high_five", "golden_sword", "good", 4, 60, 1.2, "swing push", s -> s.close(60), HighFive::new);
		g.add("feed_friends", "cooked_beef", "mixed", 4, 90, 1.2, "food", s -> s.close(60), Feeding::new);
		return g.list;
	}
}
