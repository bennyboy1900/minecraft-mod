package dev.kilabor.play;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.piglin.AbstractPiglin;
import net.minecraft.world.entity.monster.piglin.Piglin;
import net.minecraft.world.entity.monster.piglin.PiglinAi;
import net.minecraft.world.entity.monster.piglin.PiglinBrute;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.BuiltinStructures;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * The other way to pearls: there is a lot of gold in a bastion, and piglins give things away for it, now and then
 * pearls. Out of one block come nine bars, and about fifteen bars are worth a pearl.
 */
final class Hoard {
	static final Survivor.Thing BLOCK = Survivor.raw("gold_block", s -> s.is(Items.GOLD_BLOCK));
	static final Survivor.Thing BAR = Survivor.raw("gold", s -> s.is(Items.GOLD_INGOT));
	private static final Survivor.Recipe SPLIT = new Survivor.Recipe(k -> Items.GOLD_INGOT, 9, false, List.of(Survivor.p(BLOCK, 1)));
	/** What the game gives on average, in bars for one pearl. */
	private static final int PRICE = 15;
	/** Further away than that it is never worth it. In blocks. */
	private static final int FAR = 700;
	/** For tests: everybody takes this way. */
	private static final int FORCED = Integer.getInteger("kilabor.gold", -1);

	/** Not fast enough yet to be let loose on the training. */
	static final boolean ON = FORCED >= 0;

	private final Runner me;
	private boolean decided, over, inside;
	private int since, thrown, had = -1, idle, dug;

	Hoard(Runner me) {
		this.me = me;
	}

	private int bars() {
		return me.has(Items.GOLD_INGOT);
	}

	private int gold() {
		return bars() + 9 * me.has(Items.GOLD_BLOCK);
	}

	/** Whether he is at it. Gold is worth nothing to him otherwise. */
	boolean active() {
		return decided && !over && Lane.kind(me.level) == net.minecraft.world.level.Level.NETHER;
	}

	private boolean pick() {
		return me.human.pickaxe.isCorrectToolForDrops(Blocks.GOLD_BLOCK.defaultBlockState());
	}

	/** How far that is, or a very long way. */
	private double far(BlockPos p) {
		return p == null ? 1e9 : Math.sqrt(p.atY(0).distSqr(me.body.blockPosition().atY(0)));
	}

	/** Makes up his mind once, as soon as it matters. */
	private void decide() {
		decided = true;
		if (!ON) {
			over = true;
			return;
		}
		int will = FORCED >= 0 ? FORCED : me.genes.of(Gene.SOURCE);
		if (!pick() && gold() < 60) {
			over = true;
			return;
		}
		BlockPos forest = me.forest();
		if (will == 1 && forest != null) {
			over = true;
			return;
		}
		BlockPos fort = me.place("bastion");
		if (fort == null) {
			fort = me.structure(BuiltinStructures.BASTION_REMNANT, 8);
			if (fort != null) me.remember("bastion", fort);
		}
		double there = far(fort), blue = far(forest);
		// Collecting and trading takes its time. For that he can walk a bit to the forest.
		over = there > FAR || will != 2 && there + 100 > blue;
		me.log("pearls from " + (over ? "endermen" : "gold") + ", bastion " + (int) Math.min(there, 9999) + " forest " + (int) Math.min(blue, 9999));
	}

	/** Right on his way, before he even has the rods. */
	boolean close() {
		if (!decided) decide();
		return active() && (inside || far(me.place("bastion")) < 130);
	}

	/** @return null once there is nothing more to get that way */
	Survivor.Task next() {
		if (!decided) decide();
		if (!active()) return null;
		int missing = me.part() - me.has(Items.ENDER_PEARL) - me.has(Items.ENDER_EYE);
		if (missing <= 0) return end("enough pearls");
		if (inside && me.age - since > 20 * 60 * 11) return end("took too long");
		BlockPos fort = me.place("bastion");
		if (!inside) {
			BlockPos near = far(fort) > 90 ? null : room();
			BlockPos to = near == null ? fort.atY(60) : near;
			if (near == null && far(fort) > 20 || near != null && Eyes.way(me.body.blockPosition(), near) > 26 && me.tried("bastion") < 30) return me.trek("bastion", Vec3.atCenterOf(to), near == null ? 16 : 12, 20 * 60 * 4);
			inside = true;
			since = me.age;
			me.split("bastion");
		}
		me.human.lost = 0;
		if (gold() > 3 && !safe()) {
			Survivor.Task hat = hat();
			if (hat != null) return hat;
		}
		// First all of it, then the market. Whoever goes back and forth walks twice.
		int want = Math.min(240, missing * PRICE);
		boolean some = safe() && gold() >= Math.min(want, dug > 0 ? 27 : want);
		if (!(some && crowd() > 1) && gold() < want && pick() && me.tried("gold") < 60) {
			Survivor.Task t = dig((want - bars() + 8) / 9);
			if (t != null) return t;
			// None in sight. There are more rooms.
			BlockPos room = me.tried("rooms") > 14 || gold() > 90 ? null : room();
			if (room != null) {
				idle = 0;
				return me.task("bastion", 900, () -> {
					if (room.distToCenterSqr(me.pos) < 49 || me.human.lost > 100 || me.age % 40 == 0 && me.survivor.find(BLOCK) != null) {
						if (me.human.lost > 100 || room.distToCenterSqr(me.pos) < 49) seen.add(room);
						return true;
					}
					me.human.travel(Vec3.atCenterOf(room), 5);
					return false;
				});
			}
		}
		if (gold() == 0) return end("no gold left");
		if (bars() < 9 && me.has(Items.GOLD_BLOCK) > 0) return me.survivor.craft(new Survivor.Recipe(SPLIT.item(), 9 * me.has(Items.GOLD_BLOCK), false, List.of(Survivor.p(BLOCK, me.has(Items.GOLD_BLOCK)))), "trade");
		if (crowd() == 0) {
			if (me.tried("market") > 12) return end("no piglins");
			Piglin one = me.nearest(Piglin.class, 60, 30, p -> p.isAdult() && calm(p));
			if (one != null) return me.task("trade", 400, () -> {
				if (one.distanceTo(me.body) < 7 && me.human.sees(one) || !one.isAlive() || me.human.lost > 80) return true;
				me.human.travel(one.position(), 5);
				return false;
			});
			return me.trek("bastion", Vec3.atBottomCenterOf(fort.atY((int) me.pos.y)).add(me.level.getRandom().nextInt(50) - 25, 0, me.level.getRandom().nextInt(50) - 25), 6, 500);
		}
		return trade();
	}

	private final List<BlockPos> seen = new java.util.ArrayList<>();

	/** The next part of the ruin he has not been to. */
	private BlockPos room() {
		BlockPos best = null, here = me.body.blockPosition();
		for (var p : me.pieces(BuiltinStructures.BASTION_REMNANT, me.place("bastion"))) {
			var b = p.getBoundingBox();
			if (b.getXSpan() < 5 || b.getZSpan() < 5) continue;
			BlockPos c = b.getCenter();
			if (seen.stream().anyMatch(s -> s.closerThan(c, 16)) || best != null && Eyes.way(here, c) >= Eyes.way(here, best)) continue;
			best = c;
		}
		return best;
	}

	private Survivor.Task end(String why) {
		over = true;
		me.log("gold done: " + why + ", thrown " + thrown + " bars, pearls " + me.has(Items.ENDER_PEARL) + ", " + (me.age - since) / 20 + " s");
		if (inside) me.split("gold");
		return null;
	}

	private boolean safe() {
		return PiglinAi.isWearingSafeArmor(me.body);
	}

	/** Gold on his head, or they go for him on sight. */
	private Survivor.Task hat() {
		boolean boots = !me.body.getItemBySlot(EquipmentSlot.HEAD).isEmpty() && me.body.getItemBySlot(EquipmentSlot.FEET).isEmpty() || gold() < 5;
		Item what = boots ? Items.GOLDEN_BOOTS : Items.GOLDEN_HELMET;
		EquipmentSlot slot = boots ? EquipmentSlot.FEET : EquipmentSlot.HEAD;
		ItemStack made = me.pack.first(s -> s.is(what));
		if (!made.isEmpty()) {
			ItemStack old = me.body.getItemBySlot(slot).copy();
			me.pack.remove(made);
			me.body.setItemSlot(slot, made);
			me.gain(old);
			me.human.swing();
			me.log("wears gold");
			return me.task("trade", 2, () -> true);
		}
		if (me.tried("hat") > 12) return null;
		int cost = boots ? 4 : 5;
		if (bars() < cost) return me.survivor.craft(SPLIT, "gear");
		return me.survivor.craft(new Survivor.Recipe(k -> what, 1, true, List.of(Survivor.p(BAR, cost))), "gear");
	}

	private Survivor.Task dig(int blocks) {
		int before = me.has(Items.GOLD_BLOCK);
		// The first one only for the hat: with gold on his head the rest is a walk in the park.
		Survivor.Task t = me.survivor.mine("gold", BLOCK, safe() ? blocks : before + 1);
		if (t == Survivor.NONE) return null;
		if (before == had && ++idle > 8) return null;
		if (before != had) idle = 0;
		had = before;
		dug++;
		return t;
	}

	/** What a block of gold costs him besides the way: nobody walks up to somebody with an axe. */
	static double risk(Agent a, BlockPos pos) {
		double more = 0;
		boolean safe = PiglinAi.isWearingSafeArmor(a.body);
		for (AbstractPiglin p : a.level.getEntitiesOfClass(AbstractPiglin.class, new net.minecraft.world.phys.AABB(pos).inflate(14, 6, 14), net.minecraft.world.entity.LivingEntity::isAlive)) more += p instanceof PiglinBrute ? 90 : safe ? 1 : 9;
		return more;
	}

	// ------------------------------------------------------------------ the market

	private static boolean calm(AbstractPiglin p) {
		return !p.getBrain().hasMemoryValue(MemoryModuleType.ATTACK_TARGET) && !p.getBrain().hasMemoryValue(MemoryModuleType.ANGRY_AT) && !p.isConverting();
	}

	private List<Piglin> guests(double far) {
		return me.level.getEntitiesOfClass(Piglin.class, me.body.getBoundingBox().inflate(far, 4, far), p -> p.isAlive() && p.isAdult() && calm(p) && me.human.sees(p));
	}

	private int crowd() {
		return guests(11).size();
	}

	private Survivor.Task trade() {
		int[] n = {0, 0, 0};
		me.log("trades with " + crowd() + " piglins, " + bars() + " bars and " + me.has(Items.GOLD_BLOCK) + " blocks");
		return me.task("trade", 1200, () -> {
			if (me.has(Items.ENDER_PEARL) + me.has(Items.ENDER_EYE) >= me.part()) return true;
			if (bars() == 0) return true;
			if (me.level.getEntitiesOfClass(AbstractPiglin.class, me.body.getBoundingBox().inflate(12, 5, 12), p -> p.isAlive() && !calm(p) && me.human.sees(p)).size() > 0) {
				// Somebody is angry. First that, and the others look away until then.
				if (++n[2] > 60) return true;
			} else n[2] = 0;
			ItemEntity prize = null;
			for (ItemEntity i : me.level.getEntitiesOfClass(ItemEntity.class, me.body.getBoundingBox().inflate(11, 4, 11), i -> i.isAlive() && me.fancies(i.getItem()) && !i.getItem().is(Items.GOLD_INGOT))) if (prize == null || i.distanceTo(me.body) < prize.distanceTo(me.body)) prize = i;
			n[0]++;
			if (prize != null && ++n[1] < 200) {
				if (prize.distanceTo(me.body) < 1.8) me.human.push(prize.position());
				else me.human.travel(prize.position(), 1);
			} else if (prize == null) n[1] = 0;
			List<Piglin> all = guests(10);
			Piglin to = null;
			for (Piglin p : all) {
				if (!p.getOffhandItem().isEmpty() || asked.getOrDefault(p.getId(), 0) > me.age) continue;
				if (to == null || p.distanceTo(me.body) < to.distanceTo(me.body)) to = p;
			}
			if (to == null) {
				if (prize == null) {
					me.human.steady();
					if (!all.isEmpty()) me.human.look(all.getFirst().getEyePosition());
				}
				// Everybody has gone.
				return all.isEmpty() && n[0] > 60 && prize == null;
			}
			if (prize == null) me.human.steady();
			if (to.distanceTo(me.body) > 7 && prize == null) {
				me.human.travel(to.position(), 5);
				return false;
			}
			me.human.look(to.position().add(0, 0.6, 0));
			me.human.hold(me.pack.first(s -> s.is(Items.GOLD_INGOT)));
			if (me.age < wait) return false;
			wait = me.age + new int[]{16, 9, 5, 3}[me.skill()];
			asked.put(to.getId(), me.age + 50);
			toss(to);
			return false;
		});
	}

	private int wait;
	/** Who has just got one and only has to pick it up. */
	private final java.util.Map<Integer, Integer> asked = new java.util.HashMap<>();

	private void toss(Piglin to) {
		me.pack.take(s -> s.is(Items.GOLD_INGOT), 1);
		thrown++;
		Vec3 from = me.body.getEyePosition().add(0, -0.3, 0), way = to.position().add(0, 0.3, 0).subtract(from);
		ItemEntity bar = new ItemEntity(me.level, from.x, from.y, from.z, new ItemStack(Items.GOLD_INGOT), way.x * 0.1, 0.14 + way.y * 0.05, way.z * 0.1);
		bar.setPickUpDelay(10);
		me.level.addFreshEntity(bar);
		me.human.swing();
	}

	// ------------------------------------------------------------------ what they think of him

	/** They only get angry at players, and he is one. Somebody took their gold or opened their chest. */
	static void stir(Agent a) {
		for (AbstractPiglin p : a.level.getEntitiesOfClass(AbstractPiglin.class, a.body.getBoundingBox().inflate(16), x -> x.isAlive() && x.getBrain().isActive(net.minecraft.world.entity.schedule.Activity.IDLE) && x.hasLineOfSight(a.body))) rage(p, a);
	}

	private static void rage(AbstractPiglin p, Agent a) {
		p.getBrain().eraseMemory(MemoryModuleType.CANT_REACH_WALK_TARGET_SINCE);
		p.getBrain().setMemoryWithExpiry(MemoryModuleType.ANGRY_AT, a.body.getUUID(), 600L);
	}

	/** Without gold on him they come for him as soon as they see him, and the ones with the axes always do. */
	static void meet(Agent a) {
		if (!ON) return;
		boolean safe = PiglinAi.isWearingSafeArmor(a.body);
		for (AbstractPiglin p : a.level.getEntitiesOfClass(AbstractPiglin.class, a.body.getBoundingBox().inflate(12, 6, 12), x -> x.isAlive() && !x.isBaby() && (x instanceof PiglinBrute || !safe) && calm(x) && x.getOffhandItem().isEmpty() && x.hasLineOfSight(a.body))) rage(p, a);
	}
}
