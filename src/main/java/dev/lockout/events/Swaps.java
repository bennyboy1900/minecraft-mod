package dev.lockout.events;

import dev.lockout.events.Catalog.Group;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Three events in which something changes places: the armour, the hearts, or who hunts whom. */
abstract class Swaps extends Run {
	/** Two who have just swapped do not swap back with the same swing. */
	private static final int PAUSE = 13;

	private record Pair(LivingEntity from, LivingEntity to) {
	}

	private final List<Pair> hits = new ArrayList<>();
	private final Map<Long, Integer> last = new HashMap<>();

	static List<EventDef> list() {
		Group g = new Group("mechanics");
		g.add("armor_swap", "golden_chestplate", "mixed", 4, 75, 1.3, "swing mobs inventory", s -> true, ArmorSwap::new);
		g.add("health_swap", "golden_apple", "mixed", 4, 60, 1.3, "swing mobs health", s -> true, HealthSwap::new);
		g.add("role_swap", "cow_spawn_egg", "mixed", 4, 75, 1.3, "mobs drops", s -> s.grounded(), RoleSwap::new);
		return g.list;
	}

	/** Whether this one has something to give. */
	abstract boolean able(LivingEntity e);

	abstract void swap(LivingEntity from, LivingEntity to);

	@Override
	protected void harmed(LivingEntity victim, DamageSource source, float taken) {
		if (source.getEntity() instanceof LivingEntity from) note(from, victim);
	}

	/** Between friends it works without PvP too. */
	@Override
	protected void punch(ServerPlayer p) {
		ServerPlayer o = CrewEvents.seen(p, players(), 3.6, 0.1);
		if (o != null) note(p, o);
	}

	private void note(LivingEntity from, LivingEntity to) {
		if (from == to || !(from instanceof ServerPlayer || to instanceof ServerPlayer) || !able(from) || !able(to)) return;
		long key = (long) Math.min(from.getId(), to.getId()) << 32 | Math.max(from.getId(), to.getId());
		if (time - last.getOrDefault(key, -PAUSE) < PAUSE) return;
		last.put(key, time);
		hits.add(new Pair(from, to));
	}

	@Override
	protected void tick() {
		// Not in the middle of the hit, the game is not done with the victim then.
		List<Pair> now = List.copyOf(hits);
		hits.clear();
		for (Pair h : now) if (h.from.isAlive() && h.to.isAlive() && h.from.level() == h.to.level()) swap(h.from, h.to);
	}

	protected boolean plays(LivingEntity e) {
		return e instanceof ServerPlayer p && players().contains(p) && !p.isCreative() && !p.isSpectator();
	}
}
