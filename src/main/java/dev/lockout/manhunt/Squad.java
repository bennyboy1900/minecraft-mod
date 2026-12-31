package dev.lockout.manhunt;

import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

import java.util.function.Predicate;

/** What one of them does for the others: hands over what he does not need, beats beasts off a friend, covers him while he eats. */
final class Squad {
	/** So far he walks for a friend. */
	private static final double NEAR = 18;
	private final Agent me;
	private Agent to;
	private Predicate<ItemStack> gift;
	private int amount, since, held, next;
	/** Somebody is about to throw him something, until then he waits for it. */
	private Agent giver;
	private int waits;
	int given, saved, covered;

	Squad(Agent me) {
		this.me = me;
	}

	private boolean near(Agent a, double far) {
		return a != me && a.in() && !a.body.isDeadOrDying() && a.level == me.level && a.pos.distanceTo(me.pos) < far;
	}

	/** @return true when this tick belongs to somebody else */
	boolean tick() {
		if (me.skill() == 0 && me.number % 2 == 0) return false;
		if (rescue()) return true;
		if (me.engaged > 0 || me.age < me.flee || !me.body.onGround() || me.human.sailing()) {
			drop();
			return false;
		}
		if (giver != null) {
			if (me.age > waits || !near(giver, NEAR + 4) || giver.squad.to != me) giver = null;
			else if (giver.pos.distanceTo(me.pos) < 7) {
				Vec3 eyes = giver.body.getEyePosition();
				me.human.chore = () -> {
					me.human.steady();
					me.human.look(eyes);
				};
				return true;
			}
		}
		if (to == null && me.age > next && me.age % 20 == me.number * 5 % 20) choose();
		return to != null && hand();
	}

	private void drop() {
		to = null;
		gift = null;
	}

	private void choose() {
		if (me.calmly()) for (Agent a : me.crew.mates()) {
			if (!near(a, NEAR) || Math.abs(a.pos.y - me.pos.y) > 6 || a.squad.to != null || a.squad.giver != null || a.engaged > 0 && a.health() > 9 || !a.calmly() || !wants(a) || !me.human.sees(a.body)) continue;
			to = a;
			since = me.age;
			held = 0;
			a.squad.giver = me;
			a.squad.waits = me.age + 160;
			return;
		}
	}

	/** Whether there is something he can spare and the other one lacks. */
	private boolean wants(Agent a) {
		Pack own = me.pack, his = a.pack;
		int food = own.count(s -> Pack.meal(s) > 0), hisFood = his.count(s -> Pack.meal(s) > 0);
		if (a.health() < 9 && me.health() > 13 && own.count(Items.GOLDEN_APPLE) > 0 && his.count(Items.GOLDEN_APPLE) == 0) return offer(s -> s.is(Items.GOLDEN_APPLE), 1);
		if (hisFood < 2 && food > 4) return offer(s -> Pack.meal(s) > 0 && !s.is(Items.GOLDEN_APPLE) && !s.is(Items.ENCHANTED_GOLDEN_APPLE), Math.min(8, food / 2));
		for (EquipmentSlot slot : Agent.ARMOR) {
			ItemStack best = own.best(s -> Pack.armor(s, slot));
			// What he puts on himself in a moment is not to spare.
			if (!best.isEmpty() && Pack.armor(best, slot) <= me.wears(slot) + 0.05 && Pack.armor(best, slot) > Math.max(a.wears(slot), Pack.armor(his.best(s -> Pack.armor(s, slot)), slot)) + 0.9) return offer(s -> s == best, 1);
		}
		ItemStack spare = own.best(s -> s == me.human.weapon ? 0 : me.blade(s) - (s == me.human.axe ? 50 : 0));
		if (!spare.isEmpty() && spare.is(ItemTags.SWORDS) && me.blade(spare) > Math.max(1, a.blade(a.human.weapon)) + 0.9) return offer(s -> s == spare, 1);
		if (own.count(s -> s.is(ItemTags.PICKAXES)) > 1 && his.count(s -> s.is(ItemTags.PICKAXES)) == 0) {
			ItemStack pick = own.first(s -> s.is(ItemTags.PICKAXES) && s != me.human.pickaxe);
			if (!pick.isEmpty()) return offer(s -> s == pick, 1);
		}
		if (own.count(Items.SHIELD) > 0 && me.body.getOffhandItem().is(Items.SHIELD) && !a.body.getOffhandItem().is(Items.SHIELD) && his.count(Items.SHIELD) == 0) return offer(s -> s.is(Items.SHIELD), 1);
		if (own.count(Items.BOW) == 0 && own.count(Items.ARROW) > 3 && his.count(Items.BOW) > 0) return offer(s -> s.is(Items.ARROW), 64);
		if (own.count(Items.ARROW) > 24 && his.count(Items.BOW) > 0 && his.count(Items.ARROW) < 4) return offer(s -> s.is(Items.ARROW), own.count(Items.ARROW) / 2);
		int blocks = own.count(Agent::builds);
		if (blocks > 60 && his.count(Agent::builds) < 10) return offer(Agent::builds, Math.min(48, blocks / 2));
		// Whoever has everything he wanted has no use for the rest of the iron.
		int iron = own.count(Items.IRON_INGOT);
		if (me.done() && !a.done() && iron > 2) return offer(s -> s.is(Items.IRON_INGOT), iron);
		if (me instanceof Runner r && r.smith() == a && !a.done() && iron > (me.done() ? 0 : 7)) return offer(s -> s.is(Items.IRON_INGOT), me.done() ? iron : iron - 7);
		if (own.count(s -> s.is(ItemTags.BOATS)) > 1 && his.count(s -> s.is(ItemTags.BOATS)) == 0) return offer(s -> s.is(ItemTags.BOATS), 1);
		if (own.count(Items.WATER_BUCKET) > 1 && his.count(Items.WATER_BUCKET) == 0) return offer(s -> s.is(Items.WATER_BUCKET), 1);
		return false;
	}

	private boolean offer(Predicate<ItemStack> what, int most) {
		gift = what;
		amount = most;
		return true;
	}

	/** Over to him, a look, and he throws it to him. */
	private boolean hand() {
		ItemStack s = me.pack.first(gift);
		if (!near(to, NEAR + 6) || me.age - since > 160 || s.isEmpty() || to.engaged > 0 && to.health() > 9) {
			drop();
			next = me.age + 200;
			return false;
		}
		Agent a = to;
		double far = a.pos.distanceTo(me.pos);
		if (far > 4 || !me.human.sees(a.body)) {
			me.human.chore = () -> me.human.travel(a.pos, 3);
			return true;
		}
		me.human.chore = () -> {
			me.human.steady();
			me.human.look(a.body.getEyePosition());
			me.human.hold(s);
			if (++held < 7 + me.dawdle) return;
			toss(a, s);
		};
		return true;
	}

	private void toss(Agent a, ItemStack s) {
		ItemStack out = s.copyWithCount(Math.min(amount, s.getCount()));
		int left = amount - out.getCount();
		me.pack.take(x -> x == s, out.getCount());
		Vec3 from = me.body.getEyePosition().add(0, -0.3, 0), way = a.pos.add(0, 0.6, 0).subtract(from);
		ItemEntity item = new ItemEntity(me.level, from.x, from.y, from.z, out, way.x * 0.11, 0.16 + way.y * 0.05, way.z * 0.11);
		me.level.addFreshEntity(item);
		a.expect(item, 11);
		me.human.swing();
		me.sound(SoundEvents.ITEM_PICKUP, 0.25F, 0.6F);
		me.log("gives " + out + " to " + a.kind.id + a.number);
		given++;
		me.speak("share");
		held = 0;
		amount = left;
		if (left > 0 && !me.pack.first(gift).isEmpty()) return;
		drop();
		next = me.age + 120;
	}

	/** Something has a friend between its teeth, and he himself is fine. */
	private boolean rescue() {
		if (me.health() < 9 || me.human.weapon.isEmpty() || me.engaged > 0) return false;
		for (Agent a : me.crew.mates()) {
			if (!near(a, 16) || a.health() > 13) continue;
			LivingEntity by = a.body.getLastHurtByMob();
			if (!(by instanceof Mob m) || !(by instanceof Enemy) || !m.isAlive() || m.level() != me.level || a.body.tickCount - a.body.getLastHurtByMobTimestamp() > 60 || m.distanceTo(me.body) > 16 || !me.human.sees(m)) continue;
			if (me.age % 40 == 0) {
				me.log("helps " + a.kind.id + a.number + " against " + m.getType().toShortString());
				saved++;
				me.speak("help");
			}
			me.human.target = m;
			return true;
		}
		return false;
	}

	/** Badly hurt, and somebody fresh is there to take over: he steps back and eats. */
	boolean covered(LivingEntity foe) {
		if (me.skill() == 0 || me.health() > 7 || me.human.food.isEmpty()) return false;
		for (Agent a : me.crew.mates()) if (near(a, 14) && a.health() > 11 && a.engaged > 0 && a.pos.distanceTo(foe.position()) < 10) {
			me.log("steps back");
			covered++;
			me.speak("cover");
			return true;
		}
		return false;
	}
}
