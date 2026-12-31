package dev.lockout.manhunt;

import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * What makes a heap of bots a team. Whoever has something left over looks for somebody who needs it, walks over and
 * throws it to him. Whoever is badly hurt and has nothing to eat runs to somebody who has. And nobody watches while a
 * friend is beaten up right beside him.
 */
final class Crew {
	/** Somebody on his way to somebody with something. */
	record Errand(Troop to, int until) {
	}

	/** Something in the air between two hands. */
	private record Gift(ItemEntity item, ItemStack stack, Troop from, Troop to, int until) {
	}

	private final War war;
	private final List<Gift> gifts = new ArrayList<>();
	private int told = -999;
	/** Gifts and rescues so far, for the tests. */
	int given, saved;

	Crew(War war) {
		this.war = war;
	}

	private int now() {
		return war.match().runningTicks();
	}

	// ------------------------------------------------------------------ giving

	/** @return true when he did something for somebody in this tick */
	boolean helps(Troop t, boolean fights, double far) {
		if (t instanceof Beast || !war.clever[t.team]) return false;
		if (t.errand != null) {
			Troop to = t.errand.to;
			if (!to.alive() || t.age > t.errand.until || fights && far < 6 || spare(t, to, false).isEmpty()) {
				t.errand = null;
				return false;
			}
			double way = to.pos.distanceTo(t.pos);
			t.doing = "gives";
			if (way < 4.5 && t.body.hasLineOfSight(to.body)) {
				hand(t, to, spare(t, to, true));
				t.errand = null;
				t.busy = 8;
				return true;
			}
			t.go(to.pos, 1.5);
			return true;
		}
		if (runs(t, fights, far)) return true;
		if ((t.age + t.blink) % 40 != 7 || fights && far < 9 || t.pack.items.isEmpty()) return false;
		Troop best = null;
		double least = fights ? 9 : 20;
		int most = 14;
		for (Troop o : war.around(t.pos, least)) {
			if (o == t || o.team != t.team || o instanceof Beast || o.errand != null || most-- <= 0) continue;
			double d = o.pos.distanceTo(t.pos) + Math.abs(o.pos.y - t.pos.y) * 2;
			if (d >= least || spare(t, o, false).isEmpty()) continue;
			least = d;
			best = o;
		}
		if (best == null) return false;
		t.errand = new Errand(best, t.age + 20 * 9);
		return true;
	}

	/**
	 * What he can do without and the other one cannot.
	 *
	 * @param take whether it leaves his pockets now
	 */
	private ItemStack spare(Troop t, Troop o, boolean take) {
		// Food first. Nobody fights with half a heart.
		if (o.health() < 0.55F && o.pack.count(s -> Pack.meal(s) > 0) == 0) {
			ItemStack food = t.pack.best(s -> s.is(Items.ENCHANTED_GOLDEN_APPLE) ? 0.1 : Pack.meal(s));
			if (!food.isEmpty() && (t.pack.count(s -> Pack.meal(s) > 0) > 1 || t.health() > 0.9F)) return part(t, food, Math.max(1, Math.min(3, food.getCount() / 2)), take);
		}
		for (EquipmentSlot slot : Agent.ARMOR) {
			ItemStack better = t.pack.best(s -> Pack.armor(s, slot));
			if (!better.isEmpty() && Pack.armor(better, slot) > Pack.armor(o.body.getItemBySlot(slot), slot) + 0.3 && Pack.armor(better, slot) > o.pack.items.stream().mapToDouble(s -> Pack.armor(s, slot)).max().orElse(0) + 0.3) return part(t, better, 1, take);
		}
		if (war.fond(t.team) == null) {
			ItemStack blade = t.pack.best(s -> s == t.weapon || !s.is(ItemTags.SWORDS) ? 0 : dev.lockout.events.Human.damage(s));
			if (!blade.isEmpty() && dev.lockout.events.Human.damage(blade) > dev.lockout.events.Human.damage(o.weapon) + 0.5) return part(t, blade, 1, take);
		}
		if (o.pick.isEmpty()) {
			ItemStack pick = t.pack.first(s -> s != t.pick && s.is(ItemTags.PICKAXES));
			if (!pick.isEmpty()) return part(t, pick, 1, take);
			if (o.pack.count(s -> s.is(ItemTags.LOGS)) == 0 && t.pack.count(s -> s.is(ItemTags.LOGS)) > 3) return part(t, t.pack.first(s -> s.is(ItemTags.LOGS)), 2, take);
		}
		// Metal goes to whoever is still in his shirt.
		if (t.grade() > 0 && o.grade() == 0 && t.has(Items.IRON_INGOT) >= 4 && o.has(Items.IRON_INGOT) < 24) return part(t, t.pack.first(s -> s.is(Items.IRON_INGOT)), Math.min(12, t.has(Items.IRON_INGOT)), take);
		if (t.grade() > 1 && o.grade() == 1 && t.has(Items.DIAMOND) >= 2) return part(t, t.pack.first(s -> s.is(Items.DIAMOND)), Math.min(8, t.has(Items.DIAMOND)), take);
		if (o.role == Role.SNIPER && t.role != Role.SNIPER && o.arrows < 16 && t.arrows > 7) return part(t, t.pack.first(s -> s.is(Items.ARROW)), t.arrows / 2, take);
		if (o.stones < 6 && t.stones > 40) return part(t, t.pack.first(Agent::builds), 16, take);
		return ItemStack.EMPTY;
	}

	private static ItemStack part(Troop t, ItemStack stack, int n, boolean take) {
		n = Math.min(n, stack.getCount());
		ItemStack out = stack.copyWithCount(n);
		if (!take) return out;
		stack.shrink(n);
		if (stack.isEmpty()) t.pack.remove(stack);
		t.sort();
		return out;
	}

	/** Throws it over, so that everybody can see it fly. */
	void hand(Troop from, Troop to, ItemStack stack) {
		if (stack.isEmpty() || !to.alive()) return;
		from.look(to.body.getEyePosition());
		from.hold(stack);
		from.swing();
		from.sound(SoundEvents.ITEM_FRAME_REMOVE_ITEM, 0.5F, 1.3F);
		from.favors++;
		given++;
		throwing(from, from.body.getEyePosition().add(0, -0.3, 0), to, stack);
		// Everybody hears about it once in a while. More would be a shopping list.
		if (war.loud() && now() - told > 20 * 12) {
			told = now();
			war.news(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath(), "lockout.show.news.gives", war.colored(from), war.colored(to), stack.getCount(), stack.getHoverName());
		}
	}

	void throwing(Troop from, Vec3 at, Troop to, ItemStack stack) {
		ItemEntity item = new ItemEntity(war.field().level, at.x, at.y, at.z, stack.copy());
		Vec3 way = to.pos.add(0, 1, 0).subtract(at);
		item.setDeltaMovement(way.x * 0.11, way.y * 0.1 + 0.2, way.z * 0.11);
		item.setNeverPickUp();
		war.field().level.addFreshEntity(item);
		gifts.add(new Gift(item, stack, from, to, now() + 11));
	}

	void tick() {
		if (gifts.isEmpty()) return;
		gifts.removeIf(g -> {
			if (now() < g.until && g.to.alive() && g.item.isAlive()) return false;
			if (g.to.alive()) {
				g.to.body.take(g.item, g.stack.getCount());
				war.field().level.playSound(null, g.to.pos.x, g.to.pos.y, g.to.pos.z, SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.35F, 1.5F);
				g.to.give(g.stack);
			}
			g.item.discard();
			return true;
		});
	}

	// ------------------------------------------------------------------ helping

	/** Badly hurt and nothing to eat: to somebody who can do something about it. */
	private boolean runs(Troop t, boolean fights, double far) {
		if (t.skill == 0 || !fights || far > 16 || far < 2.2 || t.health() > 0.35F || t.pack.count(s -> Pack.meal(s) > 0) > 0) return false;
		// Not for ever. At some point one has to turn around.
		if ((t.age + t.id * 7) % 260 > 130) return false;
		Troop best = null;
		double least = 26;
		int most = 16;
		for (Troop o : war.around(t.pos, 22)) {
			if (o == t || o.team != t.team || o instanceof Beast || o.health() < 0.5F || most-- <= 0) continue;
			double d = o.pos.distanceTo(t.pos) - (o.role == Role.MEDIC ? 14 : 0) - (o.pack.count(s -> Pack.meal(s) > 0) > 1 ? 7 : 0);
			// Not through the middle of those he runs from.
			if (o.pos.distanceTo(t.foe.pos) < far) d += 9;
			if (d >= least) continue;
			least = d;
			best = o;
		}
		if (best == null || best.pos.distanceTo(t.pos) < 3) return false;
		t.doing = "calls";
		t.go(best.pos, 2);
		return true;
	}

	/** How much nearer an enemy seems because of what he is doing to a friend. */
	double worry(Troop me, Troop enemy) {
		Troop friend = enemy.foe;
		if (friend == null || friend == me || friend.team != me.team || !friend.alive()) return 0;
		if (enemy.pos.distanceTo(friend.pos) > 6) return 0;
		double sum = friend.health() < 0.5F ? 2 + me.skill : 0;
		if (friend.role == Role.MEDIC || friend.role == Role.SNIPER) sum += me.role == Role.BOUNCER ? 5 : 1.5;
		return sum;
	}

	/** Somebody was struck down while he was after somebody who would not have lived much longer. */
	void fallen(Troop t, Troop by) {
		if (by != null && t.foe != null && t.foe != by && t.foe.team == by.team && t.foe.alive() && t.foe.health() < 0.5F && t.pos.distanceTo(t.foe.pos) < 6) {
			saved++;
			by.favors++;
		}
	}
}
