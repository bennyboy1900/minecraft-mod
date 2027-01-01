package dev.kilabor.play;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.Container;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.chicken.Chicken;
import net.minecraft.world.entity.animal.cow.AbstractCow;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.entity.animal.sheep.Sheep;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Plays the game from the start: knocks on wood, builds a table, digs for stone and iron, melts it and puts it on. It
 * always asks what is missing for the next thing on the list and goes for that. Every item goes through the pockets.
 */
final class Survivor {
	/** Something he is busy with. */
	abstract static class Task {
		/** Word for the list on the screen. */
		final String name;
		int age;
		int most = 1800;

		Task(String name) {
			this.name = name;
		}

		/** @return true when it is done, or cannot be done */
		abstract boolean tick();

		/** Took too long. */
		void missed() {
		}

		/** Somebody to go after instead of standing at a block. */
		LivingEntity victim() {
			return null;
		}
	}

	/** Everything there is of a kind, and how to make more of it. */
	record Thing(String id, Predicate<ItemStack> is, Recipe recipe) {
	}

	record Part(Thing thing, int amount) {
	}

	record Recipe(Function<Pack, Item> item, int out, boolean table, List<Part> parts) {
	}

	static Item block(String id) {
		return BuiltInRegistries.ITEM.getValue(Identifier.parse(id));
	}

	static Thing raw(String id, Predicate<ItemStack> is) {
		return new Thing(id, is, null);
	}

	static Thing made(String id, Predicate<ItemStack> is, Function<Pack, Item> item, int out, boolean table, Part... parts) {
		return new Thing(id, is, new Recipe(item, out, table, List.of(parts)));
	}

	static Part p(Thing thing, int amount) {
		return new Part(thing, amount);
	}

	static Predicate<ItemStack> pick(Block mines) {
		return s -> s.is(ItemTags.PICKAXES) && s.isCorrectToolForDrops(mines.defaultBlockState());
	}

	static Predicate<ItemStack> sword(double damage) {
		return s -> s.is(ItemTags.SWORDS) && Human.damage(s) >= damage;
	}

	/** The boards of the tree he has most of. */
	static Item planks(Pack pack) {
		ItemStack log = pack.first(s -> s.is(ItemTags.LOGS));
		String id = BuiltInRegistries.ITEM.getKey(log.getItem()).toString().replace("stripped_", "").replaceAll("_(log|wood|stem|hyphae)$", "_planks");
		Item item = block(id);
		return item == Items.AIR ? Items.OAK_PLANKS : item;
	}

	/** Out of the boards he has most of. */
	static Item boat(Pack pack) {
		ItemStack board = pack.best(s -> s.is(ItemTags.PLANKS) ? s.getCount() : 0);
		String id = BuiltInRegistries.ITEM.getKey(board.getItem()).toString();
		Item item = block(id.equals("minecraft:bamboo_planks") ? "minecraft:bamboo_raft" : id.replace("_planks", "_boat"));
		return item == Items.AIR ? Items.OAK_BOAT : item;
	}

	static final Thing LOG = raw("log", s -> s.is(ItemTags.LOGS));
	static final Thing COBBLE = raw("cobble", s -> s.is(ItemTags.STONE_TOOL_MATERIALS));
	/** Whatever one can build with, out of a place without stones. */
	static final Thing RUBBLE = raw("rubble", Agent::builds);
	static final Thing IRON = raw("iron", s -> s.is(Items.IRON_INGOT));
	static final Thing RAW_IRON = raw("raw_iron", s -> s.is(Items.RAW_IRON));
	static final Thing FLINT = raw("flint", s -> s.is(Items.FLINT));
	static final Thing OBSIDIAN = raw("obsidian", s -> s.is(Items.OBSIDIAN));
	static final Thing DIAMOND = raw("diamond", s -> s.is(Items.DIAMOND));
	static final Thing PLANK = made("wood", s -> s.is(ItemTags.PLANKS), Survivor::planks, 4, false, p(LOG, 1));
	static final Thing STICK = made("wood", s -> s.is(Items.STICK), k -> Items.STICK, 4, false, p(PLANK, 2));
	static final Thing TABLE = made("wood", s -> s.is(Items.CRAFTING_TABLE), k -> Items.CRAFTING_TABLE, 1, false, p(PLANK, 4));
	static final Thing WOOD_PICK = made("tools", pick(Blocks.STONE), k -> Items.WOODEN_PICKAXE, 1, true, p(STICK, 2), p(PLANK, 3));
	static final Thing STONE_PICK = made("tools", pick(Blocks.IRON_ORE), k -> Items.STONE_PICKAXE, 1, true, p(STICK, 2), p(COBBLE, 3));
	static final Thing STONE_SWORD = made("tools", sword(4), k -> Items.STONE_SWORD, 1, true, p(STICK, 1), p(COBBLE, 2));
	static final Thing STONE_AXE = made("tools", s -> s.is(ItemTags.AXES), k -> Items.STONE_AXE, 1, true, p(STICK, 2), p(COBBLE, 3));
	static final Thing STONE_SHOVEL = made("tools", s -> s.is(ItemTags.SHOVELS), k -> Items.STONE_SHOVEL, 1, true, p(STICK, 2), p(COBBLE, 1));
	static final Thing FURNACE = made("tools", s -> s.is(Items.FURNACE), k -> Items.FURNACE, 1, true, p(COBBLE, 8));
	static final Thing SHIELD = made("gear", s -> s.is(Items.SHIELD), k -> Items.SHIELD, 1, true, p(IRON, 1), p(PLANK, 6));
	static final Thing BUCKET = made("gear", s -> s.is(Items.BUCKET) || s.is(Items.WATER_BUCKET) || s.is(Items.LAVA_BUCKET), k -> Items.BUCKET, 1, true, p(IRON, 3));
	static final Thing IRON_SWORD = made("gear", sword(5), k -> Items.IRON_SWORD, 1, true, p(STICK, 1), p(IRON, 2));
	static final Thing IRON_PICK = made("gear", pick(Blocks.DIAMOND_ORE), k -> Items.IRON_PICKAXE, 1, true, p(STICK, 2), p(IRON, 3));
	static final Thing DIAMOND_PICK = made("gear", pick(Blocks.OBSIDIAN), k -> Items.DIAMOND_PICKAXE, 1, true, p(STICK, 2), p(DIAMOND, 3));
	static final Thing LIGHTER = made("gear", s -> s.is(Items.FLINT_AND_STEEL), k -> Items.FLINT_AND_STEEL, 1, false, p(FLINT, 1), p(IRON, 1));
	static final Thing DIAMOND_SWORD = made("gear", sword(6), k -> Items.DIAMOND_SWORD, 1, true, p(STICK, 1), p(DIAMOND, 2));
	static final Thing SPARE = made("gear", s -> s.is(Items.BUCKET) || s.is(Items.LAVA_BUCKET), k -> Items.BUCKET, 1, true, p(IRON, 3));
	static final Thing STRING = raw("string", s -> s.is(Items.STRING));
	static final Thing FEATHER = raw("feather", s -> s.is(Items.FEATHER));
	static final Thing BOW = made("gear", s -> s.is(Items.BOW), k -> Items.BOW, 1, true, p(STICK, 3), p(STRING, 3));
	static final Thing ARROW = made("gear", s -> s.is(Items.ARROW), k -> Items.ARROW, 4, true, p(FLINT, 1), p(STICK, 1), p(FEATHER, 1));
	static final Thing ROD = made("gear", s -> s.is(Items.FISHING_ROD), k -> Items.FISHING_ROD, 1, true, p(STICK, 3), p(STRING, 2));
	static final Thing STONE_SPEAR = made("spear", s -> s.is(ItemTags.SPEARS) && !s.is(Items.WOODEN_SPEAR), k -> Items.STONE_SPEAR, 1, true, p(STICK, 2), p(COBBLE, 1));
	static final Thing IRON_SPEAR = made("spear", s -> s.is(Items.IRON_SPEAR) || s.is(Items.DIAMOND_SPEAR) || s.is(Items.NETHERITE_SPEAR), k -> Items.IRON_SPEAR, 1, true, p(STICK, 2), p(IRON, 1));
	static final Thing LADDER = made("wood", s -> s.is(Items.LADDER), k -> Items.LADDER, 3, true, p(STICK, 7));
	static final Thing HAY = raw("hay", s -> s.is(Items.HAY_BLOCK));
	static final Thing BREAD = made("food", s -> s.is(Items.BREAD), k -> Items.BREAD, 3, true, p(HAY, 1));
	static final Thing REDCAP = raw("redcap", s -> s.is(Items.RED_MUSHROOM));
	static final Thing BROWNCAP = raw("browncap", s -> s.is(Items.BROWN_MUSHROOM));
	static final Thing BOWL = made("food", s -> s.is(Items.BOWL), k -> Items.BOWL, 4, true, p(PLANK, 3));
	static final Thing STEW = made("food", s -> s.is(Items.MUSHROOM_STEW), k -> Items.MUSHROOM_STEW, 1, false, p(BOWL, 1), p(REDCAP, 1), p(BROWNCAP, 1));
	static final Thing BOAT = made("boat", s -> s.is(ItemTags.BOATS), Survivor::boat, 1, true, p(PLANK, 5));
	static final Item[] IRONS = {Items.IRON_CHESTPLATE, Items.IRON_LEGGINGS, Items.IRON_HELMET, Items.IRON_BOOTS};
	static final Item[] GEMS = {Items.DIAMOND_CHESTPLATE, Items.DIAMOND_LEGGINGS, Items.DIAMOND_HELMET, Items.DIAMOND_BOOTS};
	static final int[] COSTS = {8, 7, 5, 4};

	static final Task WAIT = new Task("oven") {
		@Override
		boolean tick() {
			return true;
		}
	};
	static final Task NONE = new Task("search") {
		@Override
		boolean tick() {
			return true;
		}
	};

	final Agent agent;
	final Pack pack;
	Task task;
	BlockPos table;
	BlockPos oven;
	ServerLevel ovenAt;
	Item baked;
	/** Good players do not wait for one furnace, they put up a few. */
	final List<BlockPos> more = new ArrayList<>();
	int inside;
	int due;
	int time;
	/** Places that led nowhere, and until when he forgets about them. */
	final Map<BlockPos, Integer> skip = new HashMap<>();
	/** Kinds of things there are none of around here, and where that was. */
	final Map<String, BlockPos> missing = new HashMap<>();
	final Map<String, Integer> since = new HashMap<>();
	final Set<BlockPos> looted = new HashSet<>();
	final Set<BlockPos> unreachable = new HashSet<>();
	int searches;
	private final Barter barter = new Barter(this);

	/** Something to buy or sell around here. */
	Task deal() {
		return barter.deal();
	}

	/** A bow and that many arrows from somebody in the village. */
	/** @see Barter#handy() */
	boolean fletcher() {
		return barter.handy();
	}

	/** Somebody is learning the trade already. */
	boolean taught() {
		return barter.busy();
	}

	Task archer(int arrows) {
		return barter.archer(arrows);
	}

	Survivor(Agent agent) {
		this.agent = agent;
		pack = agent.pack;
	}

	Task task() {
		return task;
	}

	void drop() {
		if (task != null && agent.human != null) agent.human.stopMining();
		task = null;
	}

	Human human() {
		return agent.human;
	}

	ServerLevel level() {
		return agent.level;
	}

	BlockPos here() {
		return agent.body.blockPosition();
	}

	/** The stage of somebody who has started long ago and only needs one thing. */
	static final int ERRAND = 9;

	/** One tick of whatever is on. @return false when there is nothing left to do */
	boolean tick(int stage) {
		time++;
		if (task != null && (task.age++ > task.most || task.tick())) {
			if (task.age > task.most) {
				agent.log("gave up " + task.name + " " + human().doing + " " + here().toShortString() + " table " + table + " oven " + oven + " " + human().way());
				task.missed();
				human().forget();
			}
			drop();
		}
		// On the hunt he does only what he was sent for.
		if (task == null && stage < ERRAND) {
			task = next(stage);
			if (task != null) agent.log(task.name);
		}
		return task != null;
	}

	/** Also counts what he is not doing right now. */
	void rest() {
		time++;
	}

	// ------------------------------------------------------------------ what next

	Task next(int stage) {
		if (Lane.kind(level()) != Level.OVERWORLD) return null;
		skip.values().removeIf(until -> until < time);
		Task loot = loot(8);
		if (loot != null) return loot;
		if (baked == null) {
			Vec3 to = agent.leash();
			if (to != null) return walk("hunt", to, 8, 220);
		}
		if (agent.wet) {
			// Nothing else gets him over there.
			Task t = obtain(BOAT, 1);
			if (t != null && t != NONE) return t;
		}
		boolean waiting = false, lacking = false;
		int bronze = 1;
		// The pickaxe goes first, then everything else that one table makes possible.
		Object[][] wishes = {{WOOD_PICK, 1}, {STONE_PICK, 1}, {STONE_SWORD, 1}, {STONE_AXE, 1}};
		for (Object[] w : wishes) {
			Task t = obtain((Thing) w[0], (int) w[1]);
			if (t == NONE) lacking = true;
			else if (t != null) return t;
		}
		if (blocks() < agent.stones() && !lacking) {
			Task t = mine("cobble", COBBLE, pack.count(COBBLE.is) + Math.min(24, agent.stones() - blocks()));
			if (t != NONE) return t;
		}
		Task food = food(agent.meals());
		if (food != null) return food;
		if (lacking) return search(false);
		Task bits = pack.count(WOOD_PICK.is) > 0 ? grab(agent.plan == Plan.BOMBER ? 44 : 16) : null;
		if (bits != null) return bits;
		if (agent.skill() > 0) {
			Task deal = deal();
			if (deal != null) return deal;
		}
		if (stage < bronze) return plan(false);

		// Down there grow no trees, and the furnace wants something to burn.
		if (pack.count(IRON_PICK.is) == 0 && pack.count(RAW_IRON.is) + pack.count(IRON.is) == 0 && pack.count(LOG.is) < 4 && pack.count(PLANK.is) < 12) {
			Task logs = mine("wood", LOG, 4);
			if (logs != NONE) return logs;
		}
		Task t = batch();
		if (t == null) t = plan(true);
		if (t == null) t = water();
		if (t == null) t = cook();
		if (t == null) t = armor(IRONS, IRON, 1);
		if (t == null) t = obtain(IRON_SWORD, 1);
		if (t == null && agent.skill() > 1) t = extras();
		if (t == null && stage > 1) t = obtain(DIAMOND_SWORD, 1);
		if (t == null && stage > 1) t = armor(GEMS, DIAMOND, 2);
		if (t == WAIT) waiting = true;
		else if (t == NONE) return search(true);
		else if (t != null) return t;
		return waiting ? linger() : null;
	}

	/** What his plan needs. Nobody turns the world upside down for it. */
	Task plan(boolean iron) {
		if (time - since.getOrDefault("plan", -9999) < 200) return null;
		Task t = switch (agent.plan) {
			case LANCER -> obtain(iron ? IRON_SPEAR : STONE_SPEAR, 1);
			case BOMBER -> beds(3);
			case ANGLER -> pack.count(Items.FISHING_ROD) > 0 ? null : pack.count(Items.STRING) >= 2 ? obtain(ROD, 1) : prowl();
			case SNIPER -> pack.count(Items.BOW) == 0 ? pack.count(Items.STRING) >= 3 ? obtain(BOW, 1) : prowl() : pack.count(Items.ARROW) < 12 && pack.count(Items.FEATHER) > 0 ? obtain(ARROW, pack.count(Items.ARROW) + 1) : null;
			case COOK -> !iron ? null : pack.count(LIGHTER.is) == 0 ? obtain(LIGHTER, 1) : pack.count(Items.WATER_BUCKET) > 0 && pack.count(Items.LAVA_BUCKET) == 0 ? lava() : null;
			default -> null;
		};
		if (t == NONE || t == WAIT) t = null;
		if (t == null && agent.skill() > 0) {
			t = switch (agent.kit) {
				case 1 -> obtain(BOAT, 1);
				case 2 -> obtain(LADDER, 1);
				default -> null;
			};
			if (t == NONE || t == WAIT) t = null;
		}
		// Whatever did not work now will not work in the next second either.
		if (t == null) since.put("plan", time);
		return t;
	}

	/** A boat, if there is enough wood in his pockets already. */
	Task boat() {
		if (pack.count(BOAT.is) > 0 || Lane.kind(level()) != Level.OVERWORLD || pack.count(PLANK.is) + pack.count(LOG.is) * 4 < (stands(table, Blocks.CRAFTING_TABLE, 20) || pack.count(TABLE.is) > 0 ? 5 : 9)) return null;
		Task t = obtain(BOAT, 1);
		return t == NONE || t == WAIT ? null : t;
	}

	/** Three of the same colour. */
	ItemStack wool() {
		return pack.first(s -> s.is(ItemTags.WOOL) && pack.count(s.getItem()) >= 3);
	}

	Task beds(int amount) {
		if (agent.bunks() == 0 || pack.count(s -> s.is(ItemTags.BEDS)) >= amount) return null;
		ItemStack wool = wool();
		if (!wool.isEmpty()) {
			Item of = wool.getItem();
			Thing soft = raw("wool", s -> s.is(of));
			Item bed = block(BuiltInRegistries.ITEM.getKey(of).toString().replace("_wool", "_bed"));
			return obtain(made("bed", s -> false, k -> bed, 1, true, p(PLANK, 3), p(soft, 3)), 1);
		}
		if (time < since.getOrDefault("sheep", -1)) return null;
		Sheep sheep = sheep(amount > 1 ? agent.steadfast() ? 56 : 40 : 15);
		if (sheep == null) {
			since.put("sheep", time + 300);
			return null;
		}
		Task t = new Task("sheep") {
			@Override
			boolean tick() {
				if (sheep.isAlive() && !sheep.isRemoved()) {
					if (age == most - 1) since.put("sheep", time + 600);
					return false;
				}
				Task drops = loot(7);
				if (drops != null) order(drops);
				return true;
			}

			@Override
			LivingEntity victim() {
				return sheep.isAlive() ? sheep : null;
			}
		};
		t.most = 400;
		return t;
	}

	Sheep sheep(double far) {
		if (agent.body == null) return null;
		Sheep best = null;
		for (Sheep s : level().getEntitiesOfClass(Sheep.class, agent.body.getBoundingBox().inflate(far, 12, far), s -> s.isAlive() && !s.isBaby() && !s.isSheared() && !s.isInWater()))
			if (best == null || s.distanceTo(agent.body) < best.distanceTo(agent.body)) best = s;
		return best;
	}

	/** Something is standing around that somebody with ideas takes along: beds, wool, hay, slime. */
	Task grab(double far) {
		if (agent.bunks() == 0 && agent.kit != 3 || time < since.getOrDefault("grab", -1)) return null;
		since.put("grab", time + 60);
		boolean nights = agent.bunks() > 0 && Lane.kind(level()) == Level.OVERWORLD;
		boolean beds = nights && pack.count(s -> s.is(ItemTags.BEDS)) < agent.bunks(), wool = beds && pack.count(s -> s.is(ItemTags.WOOL)) < (agent.bunks() > 5 ? 15 : 6), hay = pack.count(Items.HAY_BLOCK) < 3, slime = pack.count(Items.SLIME_BLOCK) < 3;
		BlockPos me = here();
		BlockPos at = Eyes.find(level(), me, far > 20 ? 3 : 1, 10, 12, s -> beds && s.is(BlockTags.BEDS) && s.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.BED_PART) == net.minecraft.world.level.block.state.properties.BedPart.HEAD
				|| wool && s.is(BlockTags.WOOL) || hay && s.is(Blocks.HAY_BLOCK) || slime && s.is(Blocks.SLIME_BLOCK), (p, s) -> {
			double way = Eyes.way(me, p);
			return skip.containsKey(p) || way > (s.is(BlockTags.BEDS) ? far * 1.5 : far) ? -1 : way;
		});
		if (at != null) {
			Task t = new Task(level().getBlockState(at).is(BlockTags.BEDS) ? "bed" : "loot") {
				@Override
				void missed() {
					skip.put(at, time + 6000);
				}

				@Override
				boolean tick() {
					if (!human().fetch(at)) return false;
					Task drops = loot(5);
					if (drops != null) order(drops);
					return true;
				}
			};
			t.most = 420;
			return t;
		}
		// Enough wool already, or a sheep right in front of his nose.
		return nights && far < 20 && agent.plan != Plan.RUSH && pack.count(s -> s.is(ItemTags.BEDS)) == 0 && (!wool().isEmpty() || sheep(12) != null) ? beds(1) : null;
	}

	/** Something of his is in a furnace right now. */
	boolean waits() {
		return baked != null;
	}

	/** What only those take along who have done this a thousand times. None of it is worth a long search. */
	Task extras() {
		Task t = null;
		if (pack.count(Items.WATER_BUCKET) > 0 && pack.count(Items.LAVA_BUCKET) == 0) t = lava();
		if (t == null && pack.count(LIGHTER.is) == 0) t = obtain(LIGHTER, 1);
		if (t == null || t == NONE || t == WAIT) t = pack.count(Items.BOW) == 0 && pack.count(Items.STRING) >= 3 ? obtain(BOW, 1) : null;
		if (t == null && pack.count(Items.BOW) > 0 && pack.count(Items.ARROW) < 12 && pack.count(Items.FEATHER) > 0) t = obtain(ARROW, pack.count(Items.ARROW) + 1);
		if (t == null || t == NONE) t = prowl();
		return t == NONE || t == WAIT ? null : t;
	}

	/** Things that shoot or jump have what one needs for a bow, and the tall ones have pearls. */
	Task prowl() {
		if (time < since.getOrDefault("prowl", -1) || agent.health() < 14 || !agent.body.getOffhandItem().is(Items.SHIELD)) return null;
		boolean bow = pack.count(Items.BOW) == 0 || agent.plan == Plan.ANGLER && pack.count(Items.FISHING_ROD) == 0, tall = agent.skill() == 3 && pack.count(Items.ENDER_PEARL) < 3 && agent.wears(net.minecraft.world.entity.EquipmentSlot.CHEST) > 5;
		LivingEntity best = null;
		for (var m : level().getEntitiesOfClass(net.minecraft.world.entity.Mob.class, agent.body.getBoundingBox().inflate(24, 6, 24), m -> m.isAlive() && human().sees(m))) {
			if (!(bow && (m instanceof net.minecraft.world.entity.monster.spider.Spider || m instanceof net.minecraft.world.entity.monster.skeleton.Skeleton) || tall && m instanceof net.minecraft.world.entity.monster.Enderman)) continue;
			if (best == null || m.distanceTo(agent.body) < best.distanceTo(agent.body)) best = m;
		}
		since.put("prowl", time + (best == null ? 60 : 500));
		if (best == null) return null;
		LivingEntity prey = best;
		Task t = new Task("prowl") {
			@Override
			boolean tick() {
				if (prey.isAlive() && !prey.isRemoved() && agent.health() > 8 && prey.level() == level()) return false;
				Task drops = loot(7);
				if (drops != null) order(drops);
				return true;
			}

			@Override
			LivingEntity victim() {
				return prey.isAlive() ? prey : null;
			}
		};
		t.most = 500;
		return t;
	}

	/** A second bucket, and something hot in it. */
	Task lava() {
		if (time < since.getOrDefault("lava", -1)) return null;
		BlockPos me = here();
		BlockPos at = Eyes.find(level(), me, 4, 24, 32, s -> s.is(Blocks.LAVA) && s.getFluidState().isSource(), (p, s) -> skip.containsKey(p) || !level().getBlockState(p.above()).isAir() ? -1 : Eyes.way(me, p));
		if (at == null) {
			since.put("lava", time + 600);
			return null;
		}
		Task bucket = obtain(SPARE, 1);
		if (bucket != null) return bucket;
		Task t = new Task("lava") {
			int still;

			@Override
			boolean tick() {
				if (age > most - 2) skip.put(at, time + 6000);
				if (!level().getFluidState(at).is(FluidTags.LAVA)) return true;
				if (!human().approach(at)) return false;
				human().hold(new ItemStack(Items.BUCKET));
				if (still++ < 7) return false;
				level().setBlock(at, Blocks.AIR.defaultBlockState(), 3);
				human().noise(at, SoundEvents.BUCKET_FILL_LAVA, 1, 1);
				human().swing();
				pack.take(s -> s.is(Items.BUCKET), 1);
				agent.gain(new ItemStack(Items.LAVA_BUCKET));
				return true;
			}
		};
		t.most = 500;
		return t;
	}

	/** Pickaxe, shield, bucket and sword come out of one go at the furnace. */
	Task batch() {
		boolean shield = agent.body.getOffhandItem().is(Items.SHIELD) || pack.count(SHIELD.is) > 0;
		int need = (pack.count(IRON_PICK.is) > 0 ? 0 : 3) + (shield ? 0 : 1) + (pack.count(BUCKET.is) > 0 ? 0 : 3) + (pack.count(IRON_SWORD.is) > 0 ? 0 : 2);
		if (need == 0) return null;
		// Some iron at hand: the important things first.
		int has = pack.count(IRON.is);
		if (!shield && has >= 1) return obtain(SHIELD, 1);
		if (pack.count(BUCKET.is) == 0 && has >= 3) return obtain(BUCKET, 1);
		if (pack.count(IRON_SWORD.is) == 0 && has >= 2) return obtain(IRON_SWORD, 1);
		if (pack.count(IRON_PICK.is) == 0 && has >= 3) return obtain(IRON_PICK, 1);
		return obtain(IRON, need);
	}

	Task armor(Item[] set, Thing from, int tier) {
		int missing = 0;
		for (int i = 0; i < set.length; i++) {
			var slot = Agent.ARMOR.get(i);
			ItemStack piece = new ItemStack(set[i]);
			if (agent.wears(slot) >= Pack.armor(piece, slot) - 0.1) continue;
			if (pack.count(set[i]) > 0) continue;
			if (pack.count(from.is) >= COSTS[i]) return craft(new Recipe(k -> piece.getItem(), 1, true, List.of(p(from, COSTS[i]))), "gear");
			// Good players put on the first piece as soon as there is enough for it.
			int most = agent.skill() < 2 || tier == 2 ? 15 : pack.count(RAW_IRON.is) + pack.count(IRON.is) + (baked == Items.IRON_INGOT ? inside : 0);
			missing = missing == 0 ? COSTS[i] : missing + COSTS[i] <= Math.min(15, most) ? missing + COSTS[i] : missing;
		}
		return missing == 0 ? null : tier == 2 ? obtain(DIAMOND, Math.min(missing, pack.count(DIAMOND.is) + 3)) : obtain(IRON, missing);
	}

	int blocks() {
		return pack.count(Agent::builds);
	}

	/** @return null when he has it, or what has to be done for it */
	Task obtain(Thing thing, int amount) {
		int has = pack.count(thing.is);
		if (has >= amount) return null;
		if (thing.recipe != null) {
			Recipe r = thing.recipe;
			int times = (amount - has + r.out - 1) / r.out;
			for (Part part : r.parts) {
				// Sticks eat the boards somebody has just counted, so he takes a few more.
				Task t = obtain(part.thing, part.amount * times);
				if (t != null) return t;
			}
			return craft(new Recipe(r.item, r.out * times, r.table, r.parts.stream().map(q -> p(q.thing, q.amount * times)).toList()), thing.id);
		}
		if (thing == IRON) {
			int coming = baked == Items.IRON_INGOT ? inside : 0;
			if (has + coming >= amount) return collect();
			if (baked != null) {
				Task t = collect();
				if (t != WAIT) return t;
			}
			// A handful is enough to get the fire going, more comes later.
			if (baked == null && pack.count(RAW_IRON.is) >= 6) {
				Task t = smelt(RAW_IRON.is, Items.IRON_INGOT, "iron");
				if (t != null && t != NONE) return t;
			}
			// What is still in the ground can be fetched while the rest is melting.
			Task t = obtain(RAW_IRON, amount - has - coming);
			if (t != null) return t == NONE && pack.count(RAW_IRON.is) > 0 && baked == null ? smelt(RAW_IRON.is, Items.IRON_INGOT, "iron") : t;
			return baked != null ? WAIT : smelt(RAW_IRON.is, Items.IRON_INGOT, "iron");
		}
		if (thing == LOG) return mine("wood", LOG, Math.max(amount, pack.count(WOOD_PICK.is) == 0 ? agent.skill() == 0 ? 6 : 4 : pack.count(PLANK.is) < 8 ? 3 : amount));
		if (thing == COBBLE) {
			Task t = obtain(WOOD_PICK, 1);
			return t != null ? t : mine("cobble", COBBLE, Math.max(amount, has + 8));
		}
		if (thing == RAW_IRON) {
			Task t = obtain(STONE_PICK, 1);
			return t != null ? t : mine("iron", RAW_IRON, amount);
		}
		if (thing == DIAMOND) {
			Task t = obtain(IRON_PICK, 1);
			return t != null ? t : mine("diamond", DIAMOND, amount);
		}
		if (thing == OBSIDIAN) {
			Task t = obtain(DIAMOND_PICK, 1);
			return t != null ? t : mine("obsidian", OBSIDIAN, amount);
		}
		if (thing == FLINT) {
			if (agent.skill() > 1 && agent.steadfast()) {
				Task t = pack.count(STONE_PICK.is) > 0 ? obtain(STONE_SHOVEL, 1) : null;
				return t != null && t != NONE ? t : sift(amount);
			}
			return mine("flint", FLINT, amount);
		}
		if (thing == HAY) return mine("food", HAY, amount);
		return NONE;
	}

	/** One heap of gravel is enough: down with it, dug up again, until the flint falls out. */
	private Task sift(int amount) {
		BlockPos first = find(FLINT);
		if (first == null) return NONE;
		Task t = new Task("flint") {
			BlockPos at = first;
			int had = pack.count(FLINT.is), wait, lost;
			boolean mine;

			@Override
			void missed() {
				skip.put(at, time + 6000);
			}

			@Override
			boolean tick() {
				if (pack.count(FLINT.is) >= amount) return true;
				if (level().getBlockState(at).is(Blocks.GRAVEL)) {
					mine = true;
					if (!human().fetch(at)) {
						lost = human().doing.equals("mine") ? 0 : lost + 1;
						if (lost < 300) return false;
						missed();
						return true;
					}
				}
				if (!mine) return true;
				if (pack.count(FLINT.is) > had) {
					had = pack.count(FLINT.is);
					// That heap is gone now. The next one.
					mine = false;
					BlockPos next = find(FLINT);
					if (next == null) return true;
					at = next;
					return false;
				}
				if (!human().floor(at.below()) || at.distToCenterSqr(agent.body.getEyePosition()) > 18 || !level().getBlockState(at).canBeReplaced() || new net.minecraft.world.phys.AABB(at).intersects(agent.body.getBoundingBox())) {
					// Not there. On the ground beside him, then.
					BlockPos spot = null;
					for (net.minecraft.core.Direction d : net.minecraft.core.Direction.Plane.HORIZONTAL) {
						BlockPos p = here().relative(d);
						if (human().floor(p.below()) && level().getBlockState(p).canBeReplaced() && level().getFluidState(p).isEmpty()) spot = p;
					}
					if (spot == null) return true;
					at = spot;
				}
				human().steady();
				human().look(net.minecraft.world.phys.Vec3.atCenterOf(at));
				human().hold(new ItemStack(Items.GRAVEL));
				if (++wait < 5) return false;
				wait = 0;
				human().place(at, Blocks.GRAVEL.defaultBlockState());
				return false;
			}
		};
		t.most = 1500;
		return t;
	}

	/** Something to light a portal with. @return null when he has it */
	Task lighter() {
		return obtain(LIGHTER, 1);
	}

	Task meal() {
		return food(3);
	}

	/** Runs something the hunt itself needs, the same way as everything else. */
	void order(Task t) {
		if (t == NONE) t = search(true);
		if (t == WAIT) t = linger();
		if (t != null) agent.log(t.name);
		task = t;
	}

	// ------------------------------------------------------------------ digging

	Predicate<BlockState> source(Thing thing) {
		if (thing == LOG) return s -> s.is(BlockTags.LOGS);
		if (thing == RAW_IRON) return s -> s.is(BlockTags.IRON_ORES);
		if (thing == DIAMOND) return s -> s.is(Blocks.DIAMOND_ORE) || s.is(Blocks.DEEPSLATE_DIAMOND_ORE);
		if (thing == FLINT) return s -> s.is(Blocks.GRAVEL);
		if (thing == RUBBLE) return s -> s.is(Blocks.NETHERRACK) || s.is(Blocks.BLACKSTONE) || s.is(Blocks.BASALT) || s.is(Blocks.END_STONE) || s.is(Blocks.WARPED_NYLIUM) || s.is(Blocks.CRIMSON_NYLIUM) || s.is(Blocks.NETHER_BRICKS) || s.is(Blocks.SOUL_SOIL) || s.is(Blocks.WARPED_WART_BLOCK) || s.is(Blocks.NETHER_WART_BLOCK);
		if (thing == OBSIDIAN) return s -> s.is(Blocks.OBSIDIAN);
		if (thing == Hoard.BLOCK) return s -> s.is(Blocks.GOLD_BLOCK);
		if (thing == REDCAP) return s -> s.is(Blocks.RED_MUSHROOM);
		if (thing == BROWNCAP) return s -> s.is(Blocks.BROWN_MUSHROOM);
		if (thing == HAY) return s -> s.is(Blocks.HAY_BLOCK);
		if (thing == COBBLE && Lane.kind(level()) == Level.NETHER) return s -> s.is(Blocks.BLACKSTONE);
		return s -> s.is(Blocks.STONE) || s.is(Blocks.COBBLESTONE) || s.is(Blocks.DEEPSLATE) || s.is(Blocks.COBBLED_DEEPSLATE);
	}

	private static boolean rock(BlockState s) {
		return s.is(Blocks.STONE) || s.is(Blocks.DEEPSLATE);
	}

	private static boolean earthy(ServerLevel level, BlockPos pos) {
		BlockState s = Eyes.state(level, pos);
		return s.is(BlockTags.DIRT) || s.is(Blocks.GRASS_BLOCK) || s.is(Blocks.GRAVEL) || s.is(BlockTags.SAND);
	}

	private static boolean hollow(ServerLevel level, BlockPos pos) {
		BlockState s = Eyes.state(level, pos);
		return s.canBeReplaced();
	}

	private static int veins(ServerLevel level, BlockPos pos) {
		int n = 0;
		for (BlockPos p : BlockPos.betweenClosed(pos.offset(-1, -1, -1), pos.offset(1, 1, 1))) if (Eyes.state(level, p).is(BlockTags.IRON_ORES)) n++;
		return n;
	}

	private static boolean leafy(ServerLevel level, BlockPos pos) {
		for (int y = 0; y < 8; y++) for (int x = -1; x < 2; x++) for (int z = -1; z < 2; z++) if (Eyes.state(level, pos.offset(x, y, z)).is(BlockTags.LEAVES)) return true;
		return false;
	}

	/** How much water stands over that place. */
	private static int deep(ServerLevel level, BlockPos pos) {
		if (Lane.kind(level) != Level.OVERWORLD) return 0;
		return level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, pos.getX(), pos.getZ()) - level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.OCEAN_FLOOR, pos.getX(), pos.getZ());
	}

	BlockPos find(Thing thing) {
		BlockPos me = here();
		ServerLevel level = level();
		// From inside a dry cave the lake overhead does not matter.
		boolean dry = agent.steadfast() && !agent.body.isInWater() && level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.OCEAN_FLOOR, me.getX(), me.getZ()) - me.getY() > 6;
		boolean ore = thing == RAW_IRON || thing == DIAMOND, stone = thing == COBBLE || thing == RUBBLE;
		// Rock under his feet and earth all around his head: two deeper and there is rock on every side of him, without any earth in the way.
		int walls = 0;
		if (thing == COBBLE && agent.steadfast() && agent.skill() > 1 && Lane.kind(level) == Level.OVERWORLD) for (net.minecraft.core.Direction d : net.minecraft.core.Direction.Plane.HORIZONTAL) if (rock(Eyes.state(level, me.above().relative(d)))) walls++;
		boolean down = thing == COBBLE && agent.steadfast() && agent.skill() > 1 && Lane.kind(level) == Level.OVERWORLD && walls < 3 && rock(Eyes.state(level, me.below())) && rock(Eyes.state(level, me.below(2)));
		Eyes.Price price = (pos, state) -> {
			if (skip.containsKey(pos)) return -1;
			double way = Eyes.way(me, pos);
			if (agent.steadfast() && !dry) {
				// Nobody dives for that. The air does not last, and digging under water takes five times as long.
				int deep = deep(level, pos);
				if (deep > 3) {
					if (!stone) return -1;
					way += 12 + 4 * deep;
				} else if (deep > 1) way += 8 * deep;
			}
			if (thing == Hoard.BLOCK) return Eyes.safe(level, pos) ? way + Hoard.risk(agent, pos) : -1;
			// With bare hands the rock only turns to dust.
			if (thing == RUBBLE && state.requiresCorrectToolForDrops() && !agent.human.pickaxe.isCorrectToolForDrops(state)) return -1;
			if (stone || ore) {
				// His own bridge stays where it is, he may want to go back.
				if (thing == RUBBLE && state.is(Blocks.NETHER_BRICKS)) way += 6;
				// Without a hoe a wart block takes as long as ten of the red stones, however far they are.
				if (thing == RUBBLE && (state.is(Blocks.WARPED_WART_BLOCK) || state.is(Blocks.NETHER_WART_BLOCK))) way += 45;
				if (thing == RUBBLE && Lane.kind(level) == Level.NETHER && hollow(level, pos.below()) && hollow(level, pos.below(2))) return -1;
				if (!Eyes.safe(level, pos) || !stone && !Eyes.dry(level, pos)) return -1;
				// Nobody digs away what he stands on when there may be a sea of fire below.
				if (stone && Lane.kind(level) == Level.NETHER && pos.getY() < me.getY() && Math.abs(pos.getX() - me.getX()) < 2 && Math.abs(pos.getZ() - me.getZ()) < 2) return way + 30;
				// Under a lid of earth it takes three times as long. One layer deeper everything around him is rock.
				if (thing == COBBLE && agent.steadfast() && agent.skill() > 1 && Lane.kind(level) == Level.OVERWORLD && earthy(level, pos.above())) way += 14;
				// What is open can be seen from a cave. What is not, somebody only finds when he digs right past it.
				if (thing == COBBLE && down && !Eyes.open(level, pos)) return pos.getX() == me.getX() && pos.getZ() == me.getZ() && pos.getY() == me.getY() - 1 ? 0.5 : way + 6;
				if (!Eyes.open(level, pos)) return ore ? way < (agent.steadfast() ? 24 : 14) ? way + 6 : -1 : way + 4;
				// Out of his own tower he only gets back what he has just put there.
				if (thing == COBBLE && state.is(Blocks.COBBLESTONE) && pos.getY() < me.getY() && Math.abs(pos.getX() - me.getX()) < 2 && Math.abs(pos.getZ() - me.getZ()) < 2) return -1;
				if (stone && !level.getFluidState(pos.above()).isEmpty()) return way + 25;
				if (thing == COBBLE && down) return pos.getX() == me.getX() && pos.getZ() == me.getZ() && pos.getY() == me.getY() - 1 ? 0.5 : way + 2;
			}
			if (thing == OBSIDIAN && !Eyes.safe(level, pos) && !Eyes.state(level, pos.above()).getFluidState().is(FluidTags.WATER)) return -1;
			// Down there it is dark and the way back is long.
			if (ore && agent.steadfast() && agent.skill() > 1) return Eyes.toil(level, me, pos) + (thing == RAW_IRON && veins(level, pos) < 3 ? 12 : 0);
			// The beams of somebody's house are wood as well, but there is a wall around them.
			if (thing == LOG && agent.steadfast() && !leafy(level, pos)) return way + 26;
			if (ore) return way + Math.max(0, me.getY() - pos.getY()) * 0.4;
			return way;
		};
		int near = stone ? 1 : 0;
		// Only what grows right on his way.
		if (thing == REDCAP || thing == BROWNCAP) return Eyes.find(level, me, 3, 12, 16, source(thing), (pos, state) -> skip.containsKey(pos) || Eyes.way(me, pos) > (pack.count(thing == REDCAP ? BROWNCAP.is : REDCAP.is) > 0 ? 56 : 30) ? -1 : Eyes.way(me, pos));
		if (thing == Hoard.BLOCK) return Eyes.find(level, me, 6, 70, 70, source(thing), price);
		BlockPos found = Eyes.find(level, me, near, 8, stone ? 24 : 8, source(thing), price);
		if (found != null && Eyes.way(me, found) < 9 && !level.getBlockState(found).is(BlockTags.WART_BLOCKS)) return found;
		return Eyes.find(level, me, stone ? 2 : 4, ore ? 40 : 24, ore ? 100 : 40, source(thing), price);
	}

	Task mine(String name, Thing thing, int amount) {
		BlockPos none = missing.get(thing.id);
		if (none != null && none.closerThan(here(), 24) && time - since.getOrDefault(thing.id, 0) < 1200) return NONE;
		BlockPos first = find(thing);
		if (first == null) {
			missing.put(thing.id, here());
			since.put(thing.id, time);
			return NONE;
		}
		missing.remove(thing.id);
		return new Task(name) {
			BlockPos at = first;
			int hanging, spent, shut, given;
			double least = 1e9;

			@Override
			void missed() {
				if (at == null) return;
				var what = source(thing);
				for (BlockPos p : BlockPos.betweenClosed(at.offset(-5, -6, -5), at.offset(5, 6, 5))) if (what.test(level().getBlockState(p))) skip.put(p.immutable(), time + 6000);
				at = null;
			}

			@Override
			boolean tick() {
				if (pack.count(thing.is) >= amount) return true;
				if (thing == RUBBLE && at != null && human().walled() && human().doing.equals("travel")) {
					if (++shut > 24) {
						// Over there and no stone in his hand. The rock next to it is no closer.
						shut = 0;
						for (BlockPos p : BlockPos.betweenClosed(at.offset(-4, -4, -4), at.offset(4, 4, 4))) skip.put(p.immutable(), time + 900);
						at = null;
						human().forget();
						if (++given > 3) return true;
					}
				} else shut = 0;
				if (at == null) {
					at = find(thing);
					if (at == null) return true;
					hanging = spent = 0;
					least = 1e9;
					most = Math.max(most, age + 900);
				}
				BlockState there = level().getBlockState(at);
				// Bricks and warts take their time. Enough for the next few steps, the soft stuff comes later.
				if (thing == RUBBLE && agent.steadfast() && agent.skill() > 1 && pack.count(thing.is) >= 26 && (there.is(Blocks.NETHER_BRICKS) || there.is(BlockTags.WART_BLOCKS))) return true;
				if (there.requiresCorrectToolForDrops() && !agent.human.pickaxe.isCorrectToolForDrops(there)) return true;
				if (human().fetch(at)) {
					at = null;
					hanging = 0;
					return false;
				}
				if (human().scalded()) {
					skip.put(at, time + 6000);
					at = null;
					return false;
				}
				double far = Eyes.way(here(), at);
				hanging = far < least - 0.8 || human().doing.equals("mine") && hanging < 500 ? human().doing.equals("mine") ? hanging + 1 : 0 : hanging + 1;
				least = Math.min(least, far);
				if (++spent > 1500 || hanging > (human().doing.equals("mine") ? 500 : 260)) {
					// Cannot get there. There are others.
					// And the ones right beside it are just as far away.
					if (spent > 1500) for (BlockPos p : BlockPos.betweenClosed(at.offset(-3, -3, -3), at.offset(3, 3, 3))) if (level().getBlockState(p).is(there.getBlock())) skip.put(p.immutable(), time + 6000);
					skip.put(at, time + 6000);
					human().forget();
					at = null;
				}
				return false;
			}
		};
	}

	/** Goes somewhere else to look for it: over land, or down to where the ore is. */
	Task search(boolean ore) {
		if (!ore && agent.steadfast() && Lane.kind(level()) == Level.OVERWORLD) {
			// From down there one does not see much.
			BlockPos me = here();
			int roof = level().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, me.getX(), me.getZ());
			if (roof - me.getY() > 14 && level().getRandom().nextInt(4) != 0) return walk("up", new Vec3(me.getX() + 0.5, roof, me.getZ() + 0.5), 3, 900);
		}
		var random = level().getRandom();
		Vec3 me = agent.body.position(), to = agent.heading();
		Vec3 way = to == null || !agent.steadfast() && random.nextInt(3) == 0 ? new Vec3(random.nextGaussian(), 0, random.nextGaussian()).normalize() : to.subtract(me).multiply(1, 0, 1).normalize();
		searches++;
		double far = 44;
		if (!ore && agent.steadfast() && agent.skill() > 1 && Lane.kind(level()) == Level.OVERWORLD) {
			// Around the mountain, not over it, and not through the lake either.
			double least = 1e9;
			Vec3 first = way;
			boolean lake = agent.body.isInWater();
			for (int i = 0; i < (lake ? 24 : 9); i++) {
				// In the middle of the water any shore will do, the nearest first.
				double wide = lake ? 20 + i * 4 : 44;
				Vec3 w = first.yRot(i == 0 ? 0 : (random.nextFloat() - 0.5F) * (to == null || lake ? 6.28F : 2.4F));
				int x = (int) Math.floor(me.x + w.x * wide), z = (int) Math.floor(me.z + w.z * wide);
				if (!level().hasChunk(x >> 4, z >> 4)) continue;
				int top = level().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
				double cost = Math.abs(top - me.y) + (level().getFluidState(new BlockPos(x, top - 1, z)).isEmpty() ? 0 : lake ? 80 : 20) + i;
				if (cost >= least) continue;
				least = cost;
				way = w;
				far = wide;
			}
		}
		double y;
		if (ore && pack.count(STONE_PICK.is) > 0) y = Math.max(level().getMinY() + 14, 16);
		else y = me.y;
		Vec3 goal = me.add(way.scale(ore ? 26 : far));
		if (!ore) {
			int x = (int) Math.floor(goal.x), z = (int) Math.floor(goal.z);
			if (level().dimensionType().hasCeiling()) y = ground(x, z);
			else if (level().hasChunk(x >> 4, z >> 4)) y = level().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
		}
		return walk("search", new Vec3(goal.x, y, goal.z), 4, 600);
	}

	/** Under a roof the highest block is the roof. Some ground closest to his own height, but never right under it. */
	private int ground(int x, int z) {
		int me = Math.clamp(here().getY(), 40, 95);
		if (level().hasChunk(x >> 4, z >> 4)) for (int i = 0; i < 60; i++) {
			BlockPos p = new BlockPos(x, me + (i % 2 == 0 ? i / 2 : -i / 2 - 1), z);
			if (p.getY() > 33 && p.getY() < 100 && level().getBlockState(p).isAir() && level().getBlockState(p.above()).isAir() && human().floor(p.below())) return p.getY();
		}
		return me;
	}

	Task walk(String name, Vec3 goal, double near, int most) {
		human().lost = 0;
		Task t = new Task(name) {
			@Override
			boolean tick() {
				if (agent.body.position().distanceTo(goal) <= near || human().lost > 120) return true;
				human().travel(goal, near * 0.8);
				return false;
			}
		};
		t.most = most;
		return t;
	}

	// ------------------------------------------------------------------ table and furnace

	/** A free place on the ground next to him. */
	BlockPos spot(boolean picky) {
		BlockPos me = here(), best = null;
		double most = -10;
		for (BlockPos p : BlockPos.betweenClosed(me.offset(-2, -1, -2), me.offset(2, 1, 2))) {
			if (!level().getBlockState(p).canBeReplaced() || !level().getFluidState(p).isEmpty() || picky && (!human().floor(p.below()) || !human().empty(p.above()))) continue;
			if (new AABB(p).inflate(0.05).intersects(agent.body.getBoundingBox()) || !level().getEntitiesOfClass(LivingEntity.class, new AABB(p)).isEmpty()) continue;
			double d = agent.body.getLookAngle().dot(Vec3.atCenterOf(p).subtract(agent.body.getEyePosition()).normalize()) - Math.abs(p.getY() - me.getY()) * 0.4;
			if (d <= most) continue;
			most = d;
			best = p.immutable();
		}
		return best;
	}

	/** Puts a block down in front of him. Digs a hole for it where there is no room. */
	final class Setting {
		private BlockPos at;
		private int wait;
		private int tries;

		/** @return the place once it stands there */
		BlockPos tick(ItemStack item) {
			human().hold(item);
			if (at == null) at = spot(++tries < 40);
			if (at == null) {
				// In a narrow shaft: one block out of the wall makes room.
				for (Direction d : Direction.Plane.HORIZONTAL) {
					BlockPos p = here().relative(d);
					BlockState s = level().getBlockState(p);
					if (s.getDestroySpeed(level(), p) < 0 || s.isAir() || s.hasBlockEntity() || !Eyes.safe(level(), p)) continue;
					human().fetch(p);
					return null;
				}
				// On top of a post or a tree: down first.
				if (Eyes.safe(level(), here().below())) human().fetch(here().below());
				return null;
			}
			human().look(Vec3.atCenterOf(at).add(0, -0.4, 0));
			if (++wait < 8 + level().getRandom().nextInt(6)) return null;
			if (!level().getBlockState(at).canBeReplaced() || !level().getEntitiesOfClass(LivingEntity.class, new AABB(at)).isEmpty()) {
				at = null;
				wait = 0;
				return null;
			}
			human().place(at, Block.byItem(item.getItem()).defaultBlockState());
			pack.take(s -> s.is(item.getItem()), 1);
			return at;
		}
	}

	boolean stands(BlockPos pos, Block block, double far) {
		return pos != null && pos.closerThan(here(), far) && level().getBlockState(pos).is(block);
	}

	Task craft(Recipe r, String name) {
		// With wood in his pockets a new one is there faster than he is back at the old one.
		int walk = agent.skill() > 1 && pack.count(PLANK.is) + pack.count(LOG.is) * 4 > 11 ? 5 : 20;
		// The same down in a shaft: four boards are cheaper than all those stones back up to the old one.
		if (agent.skill() > 1 && agent.steadfast() && table != null && table.getY() - here().getY() > 2 && pack.count(PLANK.is) + pack.count(LOG.is) * 4 > 3) walk = 3;
		if (r.table && !stands(table, Blocks.CRAFTING_TABLE, walk)) {
			table = Eyes.find(level(), here(), 1, 6, 6, s -> s.is(Blocks.CRAFTING_TABLE), (p, s) -> unreachable.contains(p) ? -1 : Eyes.way(here(), p));
			if (!stands(table, Blocks.CRAFTING_TABLE, walk)) {
				table = null;
				Task t = obtain(TABLE, 1);
				if (t != null) return t;
			}
		}
		Task made = new Task(name) {
			final Setting setting = new Setting();
			int open;

			@Override
			void missed() {
				if (table != null) unreachable.add(table);
				table = null;
			}

			@Override
			boolean tick() {
				boolean stands = agent.body.onGround() || agent.body.isInWater();
				if (!stands && (!r.table || table == null)) return false;
				if (r.table) {
					if (table == null) {
						if (pack.count(TABLE.is) == 0) return true;
						table = setting.tick(new ItemStack(Items.CRAFTING_TABLE));
						return false;
					}
					if (!level().getBlockState(table).is(Blocks.CRAFTING_TABLE)) {
						table = null;
						return true;
					}
					if (!human().approach(table)) return false;
				}
				// Clicks the recipe together, which takes everybody a moment.
				if (open++ == 0 && r.table) human().swing();
				human().doing = "craft";
				if (open < (r.table ? 14 : 9) + agent.dawdle) return false;
				for (Part part : r.parts) if (pack.count(part.thing.is) < part.amount) return true;
				Item item = r.item.apply(pack);
				for (Part part : r.parts) pack.take(part.thing.is, part.amount);
				agent.gain(new ItemStack(item, r.out));
				human().noise(here(), SoundEvents.ITEM_PICKUP, 0.2F, 1.6F);
				return true;
			}
		};
		made.most = 500;
		return made;
	}

	static boolean fuel(ItemStack s) {
		return s.is(Items.COAL) || s.is(Items.CHARCOAL);
	}

	Task smelt(Predicate<ItemStack> what, Item result, String name) {
		if (!stands(oven, Blocks.FURNACE, 24) || ovenAt != level()) {
			oven = null;
			Task t = obtain(FURNACE, 1);
			if (t != null) return t;
		}
		int amount = Math.min(64, pack.count(what)), coal = (amount + 7) / 8, wood = (amount * 2 + 2) / 3;
		if (amount == 0) return null;
		boolean burns = pack.count(Survivor::fuel) >= coal;
		if (!burns) {
			Task t = obtain(PLANK, wood);
			if (t != null) return t;
		}
		Task fill = new Task(name) {
			final Setting setting = new Setting();
			Setting extra = new Setting();
			int open, filled;

			@Override
			void missed() {
				// What is burning already stays worth a way back.
				if (filled > 0) return;
				oven = null;
			}

			@Override
			boolean tick() {
				if (oven == null) {
					if (pack.count(FURNACE.is) == 0) return true;
					oven = setting.tick(new ItemStack(Items.FURNACE));
					ovenAt = level();
					return false;
				}
				if (!(level().getBlockEntity(oven) instanceof AbstractFurnaceBlockEntity box)) {
					oven = null;
					return true;
				}
				if (filled > 0) return spread();
				if (!human().approach(oven)) return false;
				if (open++ == 0) human().swing();
				human().doing = "craft";
				if (open < 14 + agent.dawdle) return false;
				ItemStack in = pack.first(what);
				if (in.isEmpty()) return true;
				Item item = in.getItem();
				int n = Math.min(amount, pack.count(item));
				share = n;
				if (agent.skill() >= 1 || agent.steadfast()) {
					more.removeIf(p -> !stands(p, Blocks.FURNACE, 8));
					int fires = Math.min(agent.steadfast() && agent.skill() > 1 ? 8 : Math.max(4, agent.skill() + 2), (n + 2) / (agent.steadfast() && agent.skill() > 1 ? 2 : 3)), spare = (pack.count(COBBLE.is) - 8) / 8;
					fires = Math.min(fires, 1 + more.size() + Math.max(0, spare));
					share = (n + fires - 1) / fires;
				}
				int all = n;
				n = share;
				// Whatever was in there comes along.
				for (int slot = 0; slot < 3; slot++) agent.gain(box.removeItemNoUpdate(slot));
				box.setItem(0, new ItemStack(item, n));
				pack.take(s -> s.is(item), n);
				ItemStack burn = burns ? pack.first(Survivor::fuel) : pack.first(PLANK.is);
				int logs = burns ? (n + 7) / 8 : (n * 2 + 2) / 3;
				box.setItem(1, new ItemStack(burn.getItem(), logs));
				pack.take(burns ? Survivor::fuel : PLANK.is, logs);
				box.setChanged();
				baked = result;
				inside = n;
				due = time + n * 200 + 30;
				filled = 1;
				rest = all - n;
				of = item;
				return rest <= 0;
			}

			int share, rest, next;
			Item of;

			/** The others beside it, one after the other. */
			private boolean spread() {
				if (rest <= 0 || pack.count(of) == 0) return true;
				if (next >= more.size()) {
					if (pack.count(COBBLE.is) < 8) return true;
					BlockPos p = extra.tick(new ItemStack(Items.FURNACE));
					if (p == null) return false;
					pack.take(COBBLE.is, 8);
					more.add(p);
					agent.log("furnace " + (more.size() + 1));
					extra = new Setting();
					open = 0;
					return false;
				}
				BlockPos p = more.get(next);
				if (!(level().getBlockEntity(p) instanceof AbstractFurnaceBlockEntity box)) {
					more.remove(next);
					return false;
				}
				if (!human().approach(p)) return false;
				if (open++ == 0) human().swing();
				human().doing = "craft";
				if (open < 8) return false;
				int n = Math.min(share, Math.min(rest, pack.count(of))), logs = burns ? (n + 7) / 8 : (n * 2 + 2) / 3;
				ItemStack burn = burns ? pack.first(Survivor::fuel) : pack.first(PLANK.is);
				if (burn.isEmpty() || pack.count(burn.getItem()) < logs) return true;
				Item wood = burn.getItem();
				for (int slot = 0; slot < 3; slot++) agent.gain(box.removeItemNoUpdate(slot));
				box.setItem(0, new ItemStack(of, n));
				box.setItem(1, new ItemStack(wood, logs));
				pack.take(s -> s.is(of), n);
				pack.take(s -> s.is(wood), logs);
				box.setChanged();
				inside += n;
				due = Math.max(due, time + n * 200 + 30);
				rest -= n;
				next++;
				open = 0;
				return rest <= 0;
			}
		};
		fill.most = 600;
		return fill;
	}

	private int cold;

	/** Back to the furnace for what is in it. */
	Task collect() {
		if (baked == null) return null;
		if (ovenAt != level() || !oven.closerThan(here(), 90) || level().isLoaded(oven) && !(level().getBlockEntity(oven) instanceof AbstractFurnaceBlockEntity)) {
			// Gone, or too far away to be worth it.
			baked = null;
			inside = 0;
			return NONE;
		}
		if (time < due) return WAIT;
		return new Task("oven") {
			int open, next;
			boolean first;

			@Override
			void missed() {
				// Twice in vain. What is in there stays in there.
				if (++cold < 2) return;
				cold = 0;
				baked = null;
				inside = 0;
				oven = null;
			}

			@Override
			boolean tick() {
				if (first) {
					while (next < more.size() && !(level().getBlockEntity(more.get(next)) instanceof AbstractFurnaceBlockEntity b && !b.isEmpty())) next++;
					if (next >= more.size() || age > 1200) {
						baked = null;
						inside = 0;
						return true;
					}
					if (!human().approach(more.get(next))) return false;
					if (open++ == 0) human().swing();
					human().doing = "craft";
					if (open < 7) return false;
					var b = (AbstractFurnaceBlockEntity) level().getBlockEntity(more.get(next));
					for (int slot = 0; slot < 3; slot++) agent.gain(b.removeItemNoUpdate(slot));
					b.setChanged();
					human().noise(here(), SoundEvents.ITEM_PICKUP, 0.3F, 1.2F);
					open = 0;
					next++;
					return false;
				}
				if (!(level().getBlockEntity(oven) instanceof AbstractFurnaceBlockEntity box)) {
					baked = null;
					inside = 0;
					return true;
				}
				if (!human().approach(oven)) {
					if (age < 1200) return false;
					baked = null;
					inside = 0;
					return true;
				}
				if (open++ == 0) human().swing();
				human().doing = "craft";
				if (open < 10 + agent.dawdle) return false;
				ItemStack out = box.getItem(2);
				if (!box.getItem(0).isEmpty() && !box.getItem(1).isEmpty() && age < 600) return false;
				for (int slot = 0; slot < 3; slot++) agent.gain(box.removeItemNoUpdate(slot));
				if (!out.isEmpty()) human().noise(here(), SoundEvents.ITEM_PICKUP, 0.3F, 1.2F);
				box.setChanged();
				if (more.isEmpty()) {
					baked = null;
					inside = 0;
					return true;
				}
				first = true;
				open = 0;
				return false;
			}
		};
	}

	/** Nothing to do but to wait for the furnace: digs a few more stones, or looks into the fire. */
	Task linger() {
		Task meat = food(agent.meals() + 4);
		if (meat != null && !agent.steadfast()) return meat;
		if (!agent.steadfast() && pack.count(STONE_PICK.is) > 0 && pack.count(RAW_IRON.is) < 16) {
			Task t = mine("iron", RAW_IRON, pack.count(RAW_IRON.is) + 4);
			if (t != NONE) return t;
		}
		// Standing around is the worst he can do. Blocks and wood are always good for something.
		if (pack.count(PLANK.is) + pack.count(LOG.is) * 4 < 24) {
			Task t = mine("wood", LOG, pack.count(LOG.is) + 3);
			if (t != NONE && t != null) return t;
		}
		if (blocks() < 220 && pack.count(WOOD_PICK.is) > 0) {
			Task t = mine("cobble", COBBLE, pack.count(COBBLE.is) + 6);
			if (t != NONE && t != null) return t;
		}
		Task t = new Task("oven") {
			@Override
			boolean tick() {
				if (oven == null || time >= due) return true;
				if (human().approach(oven)) human().rest();
				return false;
			}
		};
		t.most = 200;
		return t;
	}

	// ------------------------------------------------------------------ food and water

	static boolean edible(Animal a) {
		return a instanceof AbstractCow || a instanceof Pig || a instanceof Sheep || a instanceof Chicken || a instanceof net.minecraft.world.entity.monster.hoglin.Hoglin;
	}

	int meals() {
		return pack.count(s -> Pack.meal(s) > 0);
	}

	/** Every village has hay lying around, and that is three loaves each. */
	Task bread(int amount) {
		int left = amount - meals();
		if (left <= 0) return null;
		Task t = obtain(BREAD, pack.count(BREAD.is) + left);
		return t == NONE || t == WAIT ? null : t;
	}

	Task food(int amount) {
		if (meals() >= amount || time < since.getOrDefault("food", -1)) return null;
		Animal nearest = null;
		double least = 1e9;
		for (Animal a : level().getEntitiesOfClass(Animal.class, agent.body.getBoundingBox().inflate(agent.steadfast() ? 64 : 40, agent.steadfast() ? 24 : 14, agent.steadfast() ? 64 : 40), a -> edible(a) && a.isAlive() && !a.isBaby() && !a.isInWater())) {
			double d = a.distanceTo(agent.body) + Math.abs(a.getY() - agent.body.getY()) * 2;
			if (d >= least) continue;
			least = d;
			nearest = a;
		}
		if (nearest == null) {
			since.put("food", time + (agent.steadfast() ? 100 : 500));
			return null;
		}
		Animal a = nearest;
		Task t = new Task("food") {
			@Override
			boolean tick() {
				if (a.isAlive() && !a.isRemoved()) {
					if (age == most - 1) since.put("food", time + 900);
					return false;
				}
				Task drops = loot(7);
				if (drops != null) order(drops);
				return true;
			}

			@Override
			LivingEntity victim() {
				return a.isAlive() ? a : null;
			}
		};
		t.most = agent.steadfast() ? 700 : 500;
		return t;
	}

	/** Collects what grows around him, a few of both kinds. @return null if there is nothing to do about it */
	Task stew() {
		if (pack.count(BOWL.is) == 0 && pack.count(PLANK.is) + 4 * pack.count(LOG.is) < 7) return null;
		int red = pack.count(REDCAP.is), brown = pack.count(BROWNCAP.is);
		for (Thing next : red <= brown ? List.of(REDCAP, BROWNCAP) : List.of(BROWNCAP, REDCAP)) {
			int own = next == REDCAP ? red : brown;
			Task t = own > 4 ? NONE : mine("food", next, own + 1);
			if (t != NONE) return t;
		}
		if (red == 0 || brown == 0) return null;
		Task t = obtain(STEW, pack.count(STEW.is) + 1);
		return t == NONE || t == WAIT ? null : t;
	}

	/** Raw meat goes into the furnace while he is there anyway. */
	Task cook() {
		Predicate<ItemStack> raw = s -> s.is(Items.BEEF) || s.is(Items.PORKCHOP) || s.is(Items.MUTTON) || s.is(Items.CHICKEN);
		// Nobody walks back half a mountain for a chop.
		if (baked != null && baked != Items.IRON_INGOT && agent.steadfast() && (oven == null || !oven.closerThan(here(), 26))) baked = null;
		if (baked != null && baked != Items.IRON_INGOT) return collect() == WAIT ? null : collect();
		if (baked != null || pack.count(raw) < 3 || !stands(oven, Blocks.FURNACE, 24)) return null;
		return smelt(raw, Items.COOKED_BEEF, "food");
	}

	/** The same for somebody who is about to leave for a place without cows. He puts up a furnace for it, and waits. */
	Task roast() {
		if (baked != null) return collect();
		Predicate<ItemStack> raw = s -> s.is(Items.BEEF) || s.is(Items.PORKCHOP) || s.is(Items.MUTTON) || s.is(Items.CHICKEN);
		if (pack.count(raw) < 3 || !stands(oven, Blocks.FURNACE, 24) && pack.count(FURNACE.is) == 0 && pack.count(COBBLE.is) < 16) return null;
		return smelt(raw, Items.COOKED_BEEF, "roast");
	}

	Task water() {
		if (pack.count(Items.WATER_BUCKET) > 0 || pack.count(Items.BUCKET) == 0 || time < since.getOrDefault("water", -1)) return null;
		BlockPos me = here();
		BlockPos at = Eyes.find(level(), me, agent.steadfast() ? 6 : 4, 24, 40, s -> s.is(Blocks.WATER) && s.getFluidState().isSource(), (p, s) -> skip.containsKey(p) || !level().getBlockState(p.above()).isAir() ? -1 : Eyes.way(me, p) + (p.getY() < me.getY() - 7 && !level().canSeeSky(p.above()) ? 60 : 0));
		if (at == null) {
			since.put("water", time + 900);
			return null;
		}
		Task t = new Task("water") {
			int still;

			@Override
			boolean tick() {
				if (age > most - 2) skip.put(at, time + 6000);
				if (!level().getFluidState(at).is(FluidTags.WATER)) return true;
				if (!human().approach(at)) return false;
				human().hold(new ItemStack(Items.BUCKET));
				if (still++ < 7) return false;
				level().setBlock(at, Blocks.AIR.defaultBlockState(), 3);
				human().noise(at, SoundEvents.BUCKET_FILL, 1, 1);
				human().swing();
				pack.take(s -> s.is(Items.BUCKET), 1);
				agent.gain(new ItemStack(Items.WATER_BUCKET));
				return true;
			}
		};
		t.most = 700;
		return t;
	}

	// ------------------------------------------------------------------ what lies around

	boolean wanted(ItemStack s) {
		if (agent.fancies(s)) return true;
		if (agent.skill() > 1 && (s.is(Items.STRING) || s.is(Items.FEATHER) || s.is(Items.FLINT) || s.is(Items.TOTEM_OF_UNDYING))) return pack.count(s.getItem()) < 16;
		if (Agent.trick(s)) return pack.count(s.getItem()) < (s.is(ItemTags.WOOL) ? 12 : s.is(ItemTags.BOATS) || s.is(Items.FISHING_ROD) || s.is(ItemTags.SPEARS) ? 1 : 4);
		if ((s.is(Items.STRING) || s.is(Items.FEATHER) || s.is(Items.FLINT)) && (agent.plan == Plan.ANGLER || agent.plan == Plan.SNIPER)) return pack.count(s.getItem()) < 16;
		if (s.is(Items.EMERALD)) return agent.skill() > 0;
		if (Pack.meal(s) > 0) return meals() < 24;
		if (s.is(ItemTags.LOGS)) return pack.count(LOG.is) < 16;
		for (var slot : Agent.ARMOR) if (Pack.armor(s, slot) > agent.wears(slot)) return true;
		return s.is(Items.RAW_IRON) || s.is(Items.IRON_INGOT) || s.is(Items.DIAMOND) || fuel(s) || s.is(Items.ENDER_PEARL) || s.is(Items.ARROW) || s.is(Items.BOW) && pack.count(Items.BOW) == 0
				|| s.is(Items.FLINT_AND_STEEL) && pack.count(Items.FLINT_AND_STEEL) == 0 || s.is(Items.OBSIDIAN) || s.is(Items.WATER_BUCKET) && pack.count(BUCKET.is) == 0
				|| s.is(ItemTags.SWORDS) && Human.damage(s) > Human.damage(agent.human.weapon) || s.is(Items.SHIELD) && !agent.body.getOffhandItem().is(Items.SHIELD)
				|| s.is(ItemTags.PICKAXES) && s.getDestroySpeed(Blocks.STONE.defaultBlockState()) > agent.human.pickaxe.getDestroySpeed(Blocks.STONE.defaultBlockState());
	}

	/** Things on the ground, or a chest nobody has asked for. */
	Task loot(double far) {
		ItemEntity best = null;
		double least = far;
		for (ItemEntity i : level().getEntitiesOfClass(ItemEntity.class, agent.body.getBoundingBox().inflate(far, 5, far), i -> i.isAlive() && wanted(i.getItem()) && !agent.leaves(i.getItem()) && !skip.containsKey(i.blockPosition()))) {
			double d = i.distanceTo(agent.body);
			if (d >= least) continue;
			least = d;
			best = i;
		}
		if (best != null) {
			ItemEntity item = best;
			int seen = agent.age;
			Task t = new Task("loot") {
				@Override
				boolean tick() {
					// Hiding and fighting in between counts as well. A single rod is not worth three fights.
					if (agent.age - seen > 500) {
						skip.put(item.blockPosition(), time + 2400);
						return true;
					}
					if (age > most - 2) skip.put(item.blockPosition(), time + 2400);
					if (!item.isAlive()) return true;
					if (agent.body.distanceTo(item) < 1 && age > 60) {
						// It does not fit in. Then it stays there.
						skip.put(item.blockPosition(), time + 2400);
						return true;
					}
					if (agent.body.distanceTo(item) < 1.8) human().push(item.position());
					else human().travel(item.position(), 1);
					return false;
				}
			};
			t.most = 240;
			return t;
		}
		double reach = agent.kind == Kind.FINANZAMT ? 26 : 11;
		BlockPos me = here();
		BlockPos chest = !agent.browses() ? null : Eyes.find(level(), me, 1, 8, 8, s -> s.is(Blocks.CHEST) || s.is(Blocks.BARREL), (p, s) -> looted.contains(p) || skip.containsKey(p) || Eyes.way(me, p) > reach ? -1 : Eyes.way(me, p));
		if (chest == null) return null;
		looted.add(chest);
		Task t = new Task("chest") {
			int open;

			@Override
			boolean tick() {
				if (!(level().getBlockEntity(chest) instanceof Container box)) return true;
				if (!human().approach(chest)) return false;
				if (open++ == 0) {
					human().swing();
					human().noise(chest, SoundEvents.CHEST_OPEN, 0.5F, 1);
					if (Lane.kind(level()) == Level.NETHER) Hoard.stir(agent);
				}
				human().doing = "craft";
				if (open < (agent.steadfast() && agent.skill() > 1 ? 10 : 24)) return false;
				for (int i = 0; i < box.getContainerSize(); i++) {
					ItemStack s = box.getItem(i);
					if (s.isEmpty() || !wanted(s)) continue;
					agent.gain(box.removeItemNoUpdate(i));
				}
				box.setChanged();
				human().noise(chest, SoundEvents.CHEST_CLOSE, 0.5F, 1);
				return true;
			}
		};
		t.most = 400;
		return t;
	}
}
