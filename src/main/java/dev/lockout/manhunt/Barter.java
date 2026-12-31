package dev.lockout.manhunt;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.item.trading.MerchantOffer;

import java.util.Map;

/** Buys and sells: whoever has thirty sticks to spare gets a shield for them, if he knows whom to ask. */
final class Barter {
	/** What one can do without, and how much of it he keeps. */
	private static final Map<Item, Integer> SURPLUS = Map.ofEntries(Map.entry(Items.STICK, 8), Map.entry(Items.COAL, 12), Map.entry(Items.CHARCOAL, 8), Map.entry(Items.WHEAT, 0), Map.entry(Items.CARROT, 4),
			Map.entry(Items.POTATO, 0), Map.entry(Items.BEETROOT, 0), Map.entry(Items.PUMPKIN, 0), Map.entry(Items.MELON, 0), Map.entry(Items.ROTTEN_FLESH, 0), Map.entry(Items.STRING, 4), Map.entry(Items.FLINT, 2),
			Map.entry(Items.LEATHER, 0), Map.entry(Items.PAPER, 0), Map.entry(Items.BOOK, 0), Map.entry(Items.CLAY_BALL, 0), Map.entry(Items.GOLD_INGOT, 0), Map.entry(Items.RABBIT_HIDE, 0));
	private static final int ENOUGH = 24;

	private final Survivor who;
	private final Map<Integer, Integer> asked = new java.util.HashMap<>();

	Barter(Survivor who) {
		this.who = who;
	}

	/** Somebody around who has something for him, or nothing. */
	Survivor.Task deal() {
		if (who.time < who.since.getOrDefault("deal", -1) || who.agent.body == null) return null;
		who.since.put("deal", who.time + 80);
		Villager best = null;
		double least = 26;
		for (Villager v : who.level().getEntitiesOfClass(Villager.class, who.agent.body.getBoundingBox().inflate(26, 8, 26), v -> v.isAlive() && !v.isBaby() && !v.isTrading() && !v.isSleeping())) {
			if (v.getVillagerData().profession().is(VillagerProfession.NONE) || v.getVillagerData().profession().is(VillagerProfession.NITWIT) || asked.getOrDefault(v.getId(), -1) > who.time) continue;
			double d = v.distanceTo(who.agent.body);
			if (d >= least || pick(v) == null && !carves(v)) continue;
			least = d;
			best = v;
		}
		if (best == null) return null;
		Villager v = best;
		if (pick(v) == null) {
			// Four logs are thirty-two sticks, and he pays for those.
			Survivor.Task sticks = who.obtain(Survivor.STICK, 40);
			return sticks == Survivor.NONE || sticks == Survivor.WAIT ? null : sticks;
		}
		return new Trade(v, 0);
	}

	/** Stands in front of him and clicks through what he has. */
	private final class Trade extends Survivor.Task {
			private final Villager v;
			/** How many arrows he is here for, or 0 for whatever there is. */
			private final int arrows;
			private int wait, done, hold;

			Trade(Villager v, int arrows) {
				super("trade");
				this.v = v;
				this.arrows = arrows;
				most = 900;
			}

			@Override
			void missed() {
				asked.put(v.getId(), who.time + 2400);
			}

			@Override
			boolean tick() {
				if (arrows > 0 && who.pack.count(Items.BOW) > 0 && who.pack.count(Items.ARROW) >= arrows) return true;
				if (!v.isAlive() || v.isTrading() || v.isRemoved()) return true;
				if (v.distanceTo(who.agent.body) > 2.8) {
					who.human().travel(v.position(), 2);
					return who.human().lost > 100;
				}
				who.human().steady();
				who.human().look(v.getEyePosition());
				v.getNavigation().stop();
				v.getLookControl().setLookAt(who.agent.body);
				who.human().doing = "craft";
				// Reads what is on the list first.
				if (++wait < (done == 0 ? 26 : 7)) return false;
				wait = 0;
				MerchantOffer o = pick(v);
				// He has just learned something and is still sorting his shelf.
				if (o == null && arrows > 0 && who.pack.count(Items.BOW) == 0 && v.getVillagerData().level() < 2 && v.getVillagerXp() >= 10 && ++hold < 40) return false;
				if (o == null || done > 30) {
					if (arrows == 0 || o != null || hold >= 40 || done == 0) asked.put(v.getId(), who.time + 3600);
					return true;
				}
				who.pack.take(s -> ItemStack.isSameItem(s, o.getCostA()), o.getCostA().getCount());
				if (!o.getCostB().isEmpty()) who.pack.take(s -> ItemStack.isSameItem(s, o.getCostB()), o.getCostB().getCount());
				who.agent.gain(o.assemble());
				v.notifyTrade(o);
				o.increaseUses();
				who.human().swing();
				who.human().noise(v.blockPosition(), SoundEvents.VILLAGER_YES, 1, 1);
				if (done++ == 0) who.agent.log("trades with " + v.getVillagerData().profession().getRegisteredName());
				if (o.getResult().is(Items.BOW)) who.agent.log("buys a bow");
				return false;
			}
	}

	/** Whether there is a fletcher, or everything he needs to make one: that is a matter of seconds then. */
	boolean handy() {
		boolean yes = near();
		if (who.time - told > 200) {
			told = who.time;
			who.agent.log((yes ? "bow: " : "no bow: ") + who.level().getEntitiesOfClass(Villager.class, who.agent.body.getBoundingBox().inflate(48, 16, 48)).stream().map(v -> v.getVillagerData().profession().getRegisteredName().replace("minecraft:", "") + (v.isBaby() ? "(baby)" : "")).toList() + " flint " + who.pack.count(Items.FLINT) + " gravel " + (who.find(Survivor.FLINT) != null));
		}
		return yes;
	}

	boolean busy() {
		return bench != null || who.pack.count(Items.EMERALD) > 0;
	}

	private void show(Villager idle) {
		var brain = idle.getBrain();
		if (bench == null || idle.isSleeping() || brain.hasMemoryValue(net.minecraft.world.entity.ai.memory.MemoryModuleType.POTENTIAL_JOB_SITE)) return;
		who.level().getPoiManager().take(t -> t.is(net.minecraft.world.entity.ai.village.poi.PoiTypes.FLETCHER), (t, p) -> p.equals(bench), bench, 2);
		brain.setMemory(net.minecraft.world.entity.ai.memory.MemoryModuleType.POTENTIAL_JOB_SITE, net.minecraft.core.GlobalPos.of(who.level().dimension(), bench));
		who.human().swing();
	}

	private int told = -999;

	private boolean near() {
		if (bench != null || who.pack.count(Items.FLETCHING_TABLE) > 0) return true;
		if (nearest(x -> x.getVillagerData().profession().is(VillagerProfession.FLETCHER)) != null) return true;
		// The bow saves him a climb up ten towers, so a little gravel is worth it.
		return (who.pack.count(Items.FLINT) > 1 || who.find(Survivor.FLINT) != null) && (nearest(x -> x.getVillagerData().profession().is(VillagerProfession.NONE)) != null || nearest(x -> site(x) != null) != null);
	}

	/** The table of somebody who has never sold anything. Without it he is free for something better. */
	private BlockPos site(Villager v) {
		if (v.getVillagerXp() > 0 || v.getVillagerData().level() > 1) return null;
		var at = v.getBrain().getMemory(net.minecraft.world.entity.ai.memory.MemoryModuleType.JOB_SITE).orElse(null);
		return at == null || at.dimension() != who.level().dimension() || !at.pos().closerThan(who.here(), 40) || !v.blockPosition().closerThan(at.pos(), 24) || who.level().getBlockState(at.pos()).is(Blocks.FLETCHING_TABLE) ? null : at.pos();
	}

	private int fired;

	private BlockPos bench;
	private int benched, bows;

	private Villager nearest(java.util.function.Predicate<Villager> which) {
		Villager best = null;
		for (Villager v : who.level().getEntitiesOfClass(Villager.class, who.agent.body.getBoundingBox().inflate(48, 16, 48), v -> v.isAlive() && !v.isBaby() && which.test(v)))
			if (best == null || v.distanceTo(who.agent.body) < best.distanceTo(who.agent.body)) best = v;
		return best;
	}

	/**
	 * Twenty logs, a hundred and sixty sticks, five emeralds, one bow and forty-eight arrows. If nobody around makes
	 * bows, he puts up a table for it, and somebody without a job will learn it.
	 *
	 * @return what to do next, or null when he has it or there is no way
	 */
	Survivor.Task archer(int arrows) {
		boolean bow = who.pack.count(Items.BOW) > 0 || !who.agent.human.bow.isEmpty();
		if (bow && who.pack.count(Items.ARROW) >= arrows || who.time < who.since.getOrDefault("archer", -1)) return null;
		if (bows++ > 60) return no(6000);
		Villager v = nearest(x -> x.getVillagerData().profession().is(VillagerProfession.FLETCHER) && asked.getOrDefault(x.getId(), -1) < who.time);
		if (v == null) return apprentice();
		int emeralds = who.pack.count(Items.EMERALD), sticks = who.pack.count(Items.STICK);
		int price = (bow ? 0 : 2) + (Math.max(0, arrows - who.pack.count(Items.ARROW)) + 15) / 16;
		int sales = Math.max(price - emeralds, bow || v.getVillagerData().level() > 1 ? 0 : (11 - v.getVillagerXp()) / 2);
		int one = 32;
		for (MerchantOffer o : v.getOffers()) if (o.getCostA().is(Items.STICK)) one = o.getCostA().getCount();
		if (sales > 0 && sticks < Math.min(sales * one + 8, 168)) {
			Survivor.Task t = who.obtain(Survivor.STICK, Math.min(sales * one + 8, 168));
			// Not a tree around.
			return t == null || t == Survivor.NONE || t == Survivor.WAIT ? no(1200) : t;
		}
		return new Trade(v, arrows);
	}

	private Survivor.Task no(int ticks) {
		who.since.put("archer", who.time + ticks);
		return null;
	}

	/** Somebody who has nothing to do yet, and the table that gives him something. */
	private Survivor.Task apprentice() {
		Villager idle = nearest(x -> x.getVillagerData().profession().is(VillagerProfession.NONE));
		if (idle == null) {
			Villager busy = fired < 3 ? nearest(x -> site(x) != null) : null;
			if (busy == null) return no(400);
			BlockPos site = site(busy);
			int[] n = {0};
			fired++;
			return new Survivor.Task("trade") {
				{
					most = 700;
				}

				@Override
				boolean tick() {
					if (n[0] == 0 && !who.human().fetch(site)) return who.human().lost > 100;
					if (n[0]++ == 0) {
						who.agent.log("takes a table away");
						busy.getBrain().eraseMemory(net.minecraft.world.entity.ai.memory.MemoryModuleType.JOB_SITE);
					}
					who.human().steady();
					who.human().look(busy.getEyePosition());
					return n[0] > 30;
				}
			};
		}
		if (bench != null && who.level().getBlockState(bench).is(Blocks.FLETCHING_TABLE)) {
			// It takes him a moment to find it.
			if (who.time - benched > 1300) {
				bench = null;
				return no(6000);
			}
			Survivor.Task wood = who.pack.count(Survivor.LOG.is()) < 20 && who.pack.count(Items.STICK) < 160 ? who.mine("wood", Survivor.LOG, 20) : null;
			if (wood != null && wood != Survivor.NONE) return wood;
			Survivor.Task t = new Survivor.Task("trade") {
				@Override
				boolean tick() {
					who.human().steady();
					who.human().look(idle.getEyePosition());
					// Some of them walk past it for hours. So he points at it.
					if (age == 20) show(idle);
					if (idle.distanceTo(who.agent.body) > 8) who.human().travel(idle.position(), 5);
					return age > 40;
				}
			};
			return t;
		}
		if (who.pack.count(Items.FLETCHING_TABLE) == 0) {
			Survivor.Task t = who.obtain(TABLE, 1);
			return t == null || t == Survivor.NONE || t == Survivor.WAIT ? no(2400) : t;
		}
		Survivor.Task t = new Survivor.Task("trade") {
			int wait;

			@Override
			boolean tick() {
				if (idle.distanceTo(who.agent.body) > 4) {
					who.human().travel(idle.position(), 3);
					return who.human().lost > 100;
				}
				BlockPos me = who.agent.body.blockPosition(), at = null;
				for (Direction d : Direction.Plane.HORIZONTAL) {
					BlockPos p = me.relative(d);
					if (who.level().getBlockState(p).canBeReplaced() && who.level().getFluidState(p).isEmpty() && who.human().floor(p.below()) && who.level().getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, new net.minecraft.world.phys.AABB(p)).isEmpty()) at = p;
				}
				who.human().steady();
				if (at == null) return age > 200;
				who.human().look(net.minecraft.world.phys.Vec3.atCenterOf(at));
				who.human().hold(new ItemStack(Items.FLETCHING_TABLE));
				if (++wait < 7) return false;
				who.human().place(at, Blocks.FLETCHING_TABLE.defaultBlockState());
				who.pack.take(s -> s.is(Items.FLETCHING_TABLE), 1);
				bench = at;
				benched = who.time;
				show(idle);
				who.agent.log("puts up a fletching table");
				return true;
			}
		};
		t.most = 400;
		return t;
	}

	private static final Survivor.Thing TABLE = Survivor.made("tools", s -> s.is(Items.FLETCHING_TABLE), k -> Items.FLETCHING_TABLE, 1, true, Survivor.p(Survivor.FLINT, 2), Survivor.p(Survivor.PLANK, 4));

	/** A fletcher, and enough wood in his pockets to cut for him. */
	private boolean carves(Villager v) {
		if (who.agent.skill() < 2 || who.pack.count(Items.EMERALD) >= 8 || who.pack.count(Survivor.LOG.is()) < 6) return false;
		for (MerchantOffer o : v.getOffers()) if (o.getCostA().is(Items.STICK) && !o.isOutOfStock()) return true;
		return false;
	}

	/** The best thing he can buy, or else something he can sell. */
	private MerchantOffer pick(Villager v) {
		MerchantOffer sale = null;
		for (MerchantOffer o : v.getOffers()) {
			if (o.isOutOfStock()) continue;
			ItemStack a = o.getCostA(), b = o.getCostB(), out = o.getResult();
			boolean pays = who.pack.count(a.getItem()) >= a.getCount() && (b.isEmpty() || who.pack.count(b.getItem()) >= b.getCount());
			if (!pays) continue;
			if (out.is(Items.EMERALD)) {
				if (SURPLUS.containsKey(a.getItem()) && who.pack.count(a.getItem()) - SURPLUS.get(a.getItem()) >= a.getCount() && who.pack.count(Items.EMERALD) < ENOUGH) sale = o;
			} else if (a.is(Items.EMERALD) && b.isEmpty() && who.wanted(out) && !(out.is(Items.ARROW) && v.getVillagerData().profession().is(VillagerProfession.FLETCHER) && who.pack.count(Items.BOW) == 0)) return o;
		}
		return sale;
	}
}
