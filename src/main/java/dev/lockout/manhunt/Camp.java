package dev.lockout.manhunt;

import dev.lockout.core.Wares;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** One side in the mode Warlord: the bed, the store beside it, the coins, and what everybody has been told to do. */
final class Camp {
	/** What a squad has been told. */
	enum Kind {
		BED, FLAG, DEFEND, BACK, HOLD, HUNT
	}

	/** @param flag which one, for FLAG. @param to where, for HOLD. @param whom for HUNT */
	record Order(Kind kind, int flag, Vec3 to, Troop whom) {
		static Order of(String id) {
			return switch (id) {
				case "flag0", "flag1", "flag2" -> new Order(Kind.FLAG, id.charAt(4) - '0', null, null);
				case "defend" -> new Order(Kind.DEFEND, 0, null, null);
				case "back" -> new Order(Kind.BACK, 0, null, null);
				default -> new Order(Kind.BED, 0, null, null);
			};
		}

		String id() {
			return kind == Kind.FLAG ? "flag" + flag : kind.name().toLowerCase(java.util.Locale.ROOT);
		}
	}

	/** The first one is the workers, who never stop working. */
	static final class Squad {
		int armor, weapon;
		Order order = Order.of("defend");
	}

	/** What one of them has been told, and what is waiting for him in the store. */
	static final class Duty {
		String job = "self";
		int squad = 1, placed, since;
		/** Kills since he last fell. */
		int streak;
		boolean full;
		final List<ItemStack> parcel = new ArrayList<>();
	}

	static final int WOOD = 0, IRON = 1, GOLD = 2, GEMS = 3, LAPIS = 4;
	private static final List<EquipmentSlot> SLOTS = List.of(EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.HEAD, EquipmentSlot.FEET);
	private static final Item[] STEEL = {Items.IRON_CHESTPLATE, Items.IRON_LEGGINGS, Items.IRON_HELMET, Items.IRON_BOOTS}, JEWEL = {Items.DIAMOND_CHESTPLATE, Items.DIAMOND_LEGGINGS, Items.DIAMOND_HELMET, Items.DIAMOND_BOOTS};
	private static final int[] COST = {8, 7, 5, 4};

	final Warlord war;
	final int team;
	final List<String> names = new ArrayList<>();
	/** Nobody is in charge here, so the computer is. */
	General general;
	int coins, earned;
	/** For the end: kills, flags taken, stones thrown, and what the other bed has suffered. */
	int kills, taken, shots;
	float smashed;
	/** Whether whoever commands here is done preparing. */
	boolean set;
	final int[] store = new int[5];
	/** Everything that was ever brought here, for the end. */
	final int[] brought = new int[5];
	int forged, sold;
	final Squad[] squads = {new Squad(), new Squad(), new Squad(), new Squad()};
	final Band[] bands = new Band[4];
	final Map<String, Integer> levels = new HashMap<>();
	final Map<String, Integer> ready = new HashMap<>();
	float bed = 100;
	int most = 100, alarm = -9999, told = -9999;
	/** Middle of the camp on the ground, the bed and the things around it. */
	Vec3 mid;
	BlockPos foot, head, chest, anvil;
	private BlockState footState, headState;
	/** Where the walls around the bed go, from the inside out. */
	final List<BlockPos> walls = new ArrayList<>();
	private int inner;
	final java.util.Set<BlockPos> mine = new java.util.HashSet<>();
	private final Map<BlockPos, BlockState> kept = new HashMap<>();

	Camp(Warlord war, int team) {
		this.war = war;
		this.team = team;
		for (int i = 1; i < 4; i++) bands[i] = new Band(this, i);
	}

	int level(String id) {
		return levels.getOrDefault(id, 0);
	}

	int sign() {
		return team == 0 ? -1 : 1;
	}

	private ServerLevel world() {
		return war.field().level;
	}

	// ------------------------------------------------------------------ the place

	private void set(BlockPos p, BlockState s) {
		world().setBlock(p, s, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS);
	}

	/** Something that belongs here and comes back whatever happens to it. */
	private void keep(BlockPos p, BlockState s) {
		set(p, s);
		kept.put(p.immutable(), s);
	}

	void build() {
		Field field = war.field();
		Vec3 c = field.ground(sign() * (field.half + 9), 0);
		BlockPos o = BlockPos.containing(c.x, c.y, c.z);
		boolean red = team == 0;
		BlockState wool = (red ? Blocks.CONCRETE.red() : Blocks.CONCRETE.blue()).defaultBlockState(), soft = (red ? Blocks.WOOL.red() : Blocks.WOOL.blue()).defaultBlockState();
		boolean made = field.fort != null;
		for (int dx = -7; dx <= 7 && !made; dx++) for (int dz = -7; dz <= 7; dz++) {
			double d = Math.hypot(dx, dz);
			if (d > 7.3) continue;
			BlockPos p = o.offset(dx, -1, dz);
			for (int y = 1; y < 10; y++) if (!world().getBlockState(p.above(y)).isAir()) set(p.above(y), Blocks.AIR.defaultBlockState());
			int pick = Math.floorMod(dx * 31 + dz * 17 + dx * dz, 7);
			set(p, d > 6.4 ? wool : (pick < 4 ? Blocks.STONE_BRICKS : pick < 5 ? Blocks.CRACKED_STONE_BRICKS : pick < 6 ? Blocks.POLISHED_ANDESITE : Blocks.SMOOTH_STONE).defaultBlockState());
			for (int y = 1; y < 5 && d < 6.4; y++) if (!world().getBlockState(p.below(y)).isSolidRender()) set(p.below(y), Blocks.STONE.defaultBlockState());
		}
		mid = Vec3.atBottomCenterOf(o);
		foot = o;
		head = o.east();
		Block bedding = red ? Blocks.BED.red() : Blocks.BED.blue();
		footState = bedding.defaultBlockState().setValue(net.minecraft.world.level.block.BedBlock.FACING, Direction.EAST).setValue(net.minecraft.world.level.block.BedBlock.PART, net.minecraft.world.level.block.state.properties.BedPart.FOOT);
		headState = footState.setValue(net.minecraft.world.level.block.BedBlock.PART, net.minecraft.world.level.block.state.properties.BedPart.HEAD);
		makeBed();
		chest = o.offset(0, 0, 5);
		anvil = o.offset(0, 0, -5);
		keep(chest, Blocks.CHEST.defaultBlockState().setValue(net.minecraft.world.level.block.ChestBlock.FACING, Direction.NORTH));
		keep(chest.west(), Blocks.BARREL.defaultBlockState());
		keep(chest.east(), Blocks.BARREL.defaultBlockState());
		keep(anvil, Blocks.SMITHING_TABLE.defaultBlockState());
		keep(anvil.west(), Blocks.BLAST_FURNACE.defaultBlockState().setValue(net.minecraft.world.level.block.AbstractFurnaceBlock.LIT, true).setValue(net.minecraft.world.level.block.AbstractFurnaceBlock.FACING, Direction.SOUTH));
		keep(anvil.east(), Blocks.ENCHANTING_TABLE.defaultBlockState());
		if (!made) for (int dx : new int[]{-4, 5}) for (int dz : new int[]{-5, 5}) {
			BlockPos p = o.offset(dx, 0, dz);
			for (int y = 0; y < 5; y++) keep(p.above(y), Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState());
			keep(p.above(5), Blocks.LANTERN.defaultBlockState());
			// Two rows of cloth, so that everybody sees from afar whose camp it is.
			for (int y = 3; y < 5; y++) for (int i = 1; i < 3; i++) keep(p.above(y).east(dx < 0 ? i : -i), soft);
		}
		shell(1, 2);
		inner = walls.size();
		shell(2, 3);
	}

	private void shell(int wide, int high) {
		List<BlockPos> more = new ArrayList<>();
		for (int y = 0; y < high; y++) for (int x = -wide; x <= wide + 1; x++) for (int z = -wide; z <= wide; z++) {
			BlockPos p = foot.offset(x, y, z);
			if (p.equals(foot) || p.equals(head) || walls.contains(p)) continue;
			more.add(p);
		}
		// The side they come from first.
		more.sort(java.util.Comparator.comparingInt((BlockPos p) -> p.getY()).thenComparingInt(p -> p.getX() * sign()));
		walls.addAll(more);
		mine.addAll(more);
	}

	private void makeBed() {
		set(foot, footState);
		set(head, headState);
	}

	boolean belongs(BlockPos p) {
		return p.equals(foot) || p.equals(head) || kept.containsKey(p);
	}

	Vec3 bedside() {
		return new Vec3(foot.getX() + 1, foot.getY() + 0.4, foot.getZ() + 0.5);
	}

	/** Whatever was blown up comes back. Only what the workers have built has to be built again. */
	void mend() {
		kept.forEach((p, s) -> {
			if (!world().getBlockState(p).is(s.getBlock())) set(p, s);
		});
		if (bed > 0) {
			if (!world().getBlockState(foot).is(footState.getBlock()) || !world().getBlockState(head).is(headState.getBlock())) makeBed();
		} else if (world().getBlockState(foot).is(footState.getBlock())) {
			set(foot, Blocks.AIR.defaultBlockState());
			set(head, Blocks.AIR.defaultBlockState());
		}
	}

	/** Breaks some of the wall around the bed. @return how many blocks there were to break */
	int breach(int most) {
		int n = 0;
		for (int i = walls.size() - 1; i >= 0 && n < most; i--) {
			BlockPos p = walls.get(i);
			if (world().getBlockState(p).canBeReplaced()) continue;
			world().destroyBlock(p, false);
			n++;
		}
		return n;
	}

	private BlockPos gap() {
		int most = 9;
		for (int i = 0; i < walls.size(); i++) {
			BlockPos p = walls.get(i);
			if (!world().getBlockState(p).canBeReplaced()) continue;
			if (world().getEntitiesOfClass(LivingEntity.class, new AABB(p), LivingEntity::isAlive).isEmpty()) return p;
			if (most-- < 0) return null;
		}
		return null;
	}

	int walled() {
		int n = 0;
		for (BlockPos p : walls) if (!world().getBlockState(p).canBeReplaced()) n++;
		return walls.isEmpty() ? 0 : n * 100 / walls.size();
	}

	// ------------------------------------------------------------------ work

	/** Brings what he was told to bring, builds what he was told to build. @return false when he looks after himself */
	boolean labour(Troop t, Duty d) {
		return switch (d.job) {
			case "wood", "iron", "gems", "loot" -> fetch(t, d);
			case "smith" -> smith(t, d);
			case "build" -> wall(t, d);
			case "trap" -> snare(t, d);
			default -> false;
		};
	}

	private int load(Troop t, String job) {
		int logs = t.pack.count(s -> s.is(ItemTags.LOGS)), metal = t.has(Items.RAW_IRON) + t.has(Items.IRON_INGOT), rare = t.has(Items.DIAMOND) + (t.has(Items.RAW_GOLD) + t.has(Items.GOLD_INGOT)) / 2 + t.has(Items.LAPIS_LAZULI) / 6;
		return switch (job) {
			case "wood" -> logs * 10;
			case "iron" -> metal * 11;
			case "gems" -> rare * 25 + metal * 6;
			default -> metal * 8 + rare * 20 + logs * 3;
		};
	}

	private boolean fetch(Troop t, Duty d) {
		int load = load(t, d.job);
		if (load == 0) d.since = t.age;
		if (load >= 100 || load > 0 && t.age - d.since > 20 * 40 || t.tries > 2 && load > 0) {
			if (!d.full) t.calm();
			d.full = true;
		}
		if (!d.full) {
			if (d.job.equals("gems") && !t.pick.isCorrectToolForDrops(Blocks.DIAMOND_ORE.defaultBlockState())) t.give(new ItemStack(Items.IRON_PICKAXE));
			return t.work();
		}
		if (t.at != null) {
			war.release(t.at);
			t.at = null;
			t.calm();
		}
		t.doing = "deliver";
		Vec3 to = Vec3.atBottomCenterOf(chest).add(0, 0, -1.4);
		if (t.pos.distanceTo(to) > 3.2 && !t.go(to, 2)) return true;
		unload(t);
		d.full = false;
		t.busy = 10;
		return true;
	}

	/** Out of his pockets into the store. Whatever somebody can wear waits for whoever needs it most. */
	private void unload(Troop t) {
		int more = 0;
		for (ItemStack s : List.copyOf(t.pack.items)) {
			int kind = s.is(ItemTags.LOGS) ? WOOD : s.is(Items.RAW_IRON) || s.is(Items.IRON_INGOT) ? IRON : s.is(Items.RAW_GOLD) || s.is(Items.GOLD_INGOT) ? GOLD : s.is(Items.DIAMOND) ? GEMS : s.is(Items.LAPIS_LAZULI) ? LAPIS : -1;
			if (kind >= 0) {
				store[kind] += s.getCount();
				brought[kind] += s.getCount();
				more += s.getCount();
				t.pack.remove(s);
				continue;
			}
			EquipmentSlot slot = SLOTS.stream().filter(e -> Pack.armor(s, e) > Pack.armor(t.body.getItemBySlot(e), e) + 0.1).findFirst().orElse(null);
			if (slot == null && SLOTS.stream().anyMatch(e -> Pack.armor(s, e) > 0)) {
				Troop o = barest(SLOTS.stream().filter(e -> Pack.armor(s, e) > 0).findFirst().get(), s);
				if (o != null && o != t) {
					war.duty(o).parcel.add(s.copy());
					t.pack.remove(s);
				}
			}
		}
		t.sort();
		t.look(Vec3.atCenterOf(chest));
		t.swing();
		world().playSound(null, chest, SoundEvents.CHEST_CLOSE, SoundSource.BLOCKS, 0.7F, 1.1F);
		if (more > 0) world().sendParticles(net.minecraft.core.particles.ParticleTypes.HAPPY_VILLAGER, chest.getX() + 0.5, chest.getY() + 1.1, chest.getZ() + 0.5, 6, 0.3, 0.2, 0.3, 0);
	}

	private Troop barest(EquipmentSlot slot, ItemStack than) {
		Troop best = null;
		double least = Pack.armor(than, slot) - 0.3;
		for (Troop t : war.army(team)) {
			double has = has(t, slot);
			if (has >= least) continue;
			least = has;
			best = t;
		}
		return best;
	}

	/** What he wears there, or will wear as soon as he has picked it up. */
	private double has(Troop t, EquipmentSlot slot) {
		double most = t.body == null ? 0 : Pack.armor(t.body.getItemBySlot(slot), slot);
		for (ItemStack s : war.duty(t).parcel) most = Math.max(most, Pack.armor(s, slot));
		return most;
	}

	private double blade(Troop t) {
		double most = dev.lockout.events.Human.damage(t.weapon);
		for (ItemStack s : war.duty(t).parcel) most = Math.max(most, dev.lockout.events.Human.damage(s));
		return most;
	}

	private boolean pays(int... cost) {
		for (int i = 0; i < cost.length; i += 2) if (store[cost[i]] < cost[i + 1]) return false;
		for (int i = 0; i < cost.length; i += 2) store[cost[i]] -= cost[i + 1];
		return true;
	}

	/** Makes the next thing somebody needs, and hands it to him when he is there. */
	private boolean smith(Troop t, Duty d) {
		Vec3 at = Vec3.atBottomCenterOf(anvil).add(0, 0, 1.6);
		t.doing = "smith";
		if (t.pos.distanceTo(at) > 1.6 && !t.go(at, 1.2)) return true;
		t.look(Vec3.atCenterOf(anvil));
		t.hold(new ItemStack(Items.IRON_AXE));
		if (t.age - d.since < 60 / t.haste) {
			if (t.age % 14 == 0 && d.placed > 0) {
				t.swing();
				world().playSound(null, anvil, SoundEvents.ANVIL_USE, SoundSource.BLOCKS, 0.18F, 1.3F + t.age % 3 * 0.1F);
				world().sendParticles(net.minecraft.core.particles.ParticleTypes.CRIT, anvil.getX() + 0.5, anvil.getY() + 1.1, anvil.getZ() + 0.5, 5, 0.2, 0.1, 0.2, 0.2);
			}
			return true;
		}
		d.since = t.age;
		d.placed = 0;
		List<Troop> all = new ArrayList<>(war.army(team));
		// The squads one after the other, the workers last.
		all.sort(java.util.Comparator.comparingInt(o -> (war.duty(o).squad + 3) % 4));
		for (int round = 0; round < 3; round++) for (Troop o : all) {
			ItemStack made = next(o, round);
			if (made.isEmpty()) continue;
			if (made.isDamageableItem() && !made.is(Items.SHIELD) && !made.is(Items.BOW) && pays(LAPIS, 3)) war.spell(made, 2, t.body.getRandom());
			forged++;
			d.placed = 1;
			if (o.alive() && o != t && o.pos.distanceTo(t.pos) < 9 && t.body.hasLineOfSight(o.body)) war.crew.hand(t, o, made);
			else if (o == t) t.give(made);
			else war.duty(o).parcel.add(made);
			return true;
		}
		// Everybody has everything. What is left over goes to the trader, so that work is never in vain.
		int kind = store[IRON] >= 40 ? IRON : store[WOOD] >= 50 ? WOOD : -1;
		if (kind < 0) return true;
		store[kind] -= 10;
		int pay = kind == IRON ? 4 : 2;
		coins += pay;
		sold += pay;
		d.placed = 1;
		return true;
	}

	private ItemStack next(Troop o, int round) {
		if (round == 0) {
			if (blade(o) < 5 && store[WOOD] > 0 && pays(IRON, 2, WOOD, 1)) return new ItemStack(Items.IRON_SWORD);
			if (o.role == Role.SNIPER && o.arrows + parcel(o, Items.ARROW) < 16 && pays(WOOD, 3)) return new ItemStack(Items.ARROW, 24);
			for (int i = 0; i < 4; i++) if (has(o, SLOTS.get(i)) < 1.9 - (i > 1 ? 0.5 : 0) && pays(IRON, COST[i])) return new ItemStack(STEEL[i]);
			if (o.body != null && !o.body.getOffhandItem().is(Items.SHIELD) && o.pack.count(Items.SHIELD) + parcel(o, Items.SHIELD) == 0 && pays(IRON, 1, WOOD, 2)) return new ItemStack(Items.SHIELD);
			return ItemStack.EMPTY;
		}
		if (round == 1) return o.pack.count(Items.GOLDEN_APPLE) + parcel(o, Items.GOLDEN_APPLE) < 2 && pays(GOLD, 6) ? new ItemStack(Items.GOLDEN_APPLE) : ItemStack.EMPTY;
		if (blade(o) < 6 && pays(GEMS, 2, WOOD, 1)) return new ItemStack(Items.DIAMOND_SWORD);
		for (int i = 0; i < 4; i++) if (has(o, SLOTS.get(i)) < Pack.armor(new ItemStack(JEWEL[i]), SLOTS.get(i)) - 0.1 && pays(GEMS, COST[i])) return new ItemStack(JEWEL[i]);
		return ItemStack.EMPTY;
	}

	private int parcel(Troop t, Item what) {
		int n = 0;
		for (ItemStack s : war.duty(t).parcel) if (s.is(what)) n += s.getCount();
		return n;
	}

	private boolean wall(Troop t, Duty d) {
		t.doing = "build";
		BlockPos p = t.age % 5 == t.blink % 5 || d.placed == 0 ? gap() : null;
		if (p == null) {
			if (d.placed++ > 60) {
				// All done. He stays there and has an eye on it.
				t.doing = "guard";
				d.placed = 61;
				stand(t);
			}
			return true;
		}
		d.placed = 1;
		if (t.body.getEyePosition().distanceTo(Vec3.atCenterOf(p)) > 4.6) {
			// From outside, so that nobody walls himself in.
			Vec3 out = Vec3.atCenterOf(p).subtract(bedside()).multiply(1, 0, 1).normalize();
			t.go(new Vec3(bedside().x + out.x * 5, mid.y, bedside().z + out.z * 4.4), 1);
			return true;
		}
		t.look(Vec3.atCenterOf(p));
		if (t.age - d.since < 22 / t.haste) return true;
		d.since = t.age;
		BlockState s = (walls.indexOf(p) < inner ? Blocks.DEEPSLATE_BRICKS : Blocks.STONE_BRICKS).defaultBlockState();
		t.hold(new ItemStack(s.getBlock()));
		t.swing();
		world().setBlock(p, s, 3);
		s.getSounds(world()).placeSound().ifPresent(h -> world().playSound(null, p, h.value(), SoundSource.BLOCKS, 0.8F, 0.8F));
		return true;
	}

	private boolean snare(Troop t, Duty d) {
		if (d.placed < 9 && t.has(Items.POINTED_DRIPSTONE) < 1) t.pack.add(new ItemStack(Items.POINTED_DRIPSTONE, 4));
		if (d.placed < 9 && t.role == Role.BLASTER && t.has(Items.STONE_PRESSURE_PLATE) < 1) t.pack.add(new ItemStack(Items.STONE_PRESSURE_PLATE, 2));
		if (t.trap()) return true;
		t.doing = "guard";
		stand(t);
		return true;
	}

	/** Beside the bed, everybody somewhere else. */
	void stand(Troop t) {
		Vec3 at = place(t, mid.add(-sign() * 7, 0, 0), 3.5);
		if (t.go(at, 1.6)) idle(t);
	}

	void idle(Troop t) {
		idle(t, new Vec3(-sign(), 0, 0));
	}

	/** Looks around, but mostly where they will come from. */
	void idle(Troop t, Vec3 ahead) {
		t.hold(t.role == Role.SNIPER && !t.pack.first(s -> s.is(Items.BOW)).isEmpty() ? t.pack.first(s -> s.is(Items.BOW)) : t.weapon);
		if (t.age % 60 == t.blink) t.body.setYRot(Troop.yaw(ahead) + (t.id * 37 + t.age) % 90 - 45);
	}

	/** Not all of them on the same spot. */
	Vec3 place(Troop t, Vec3 around, double far) {
		double turn = t.id * 2.399;
		double r = far * Math.sqrt((t.id % 7 + 1) / 7.0);
		return around.add(Math.cos(turn) * r, 0, Math.sin(turn) * r);
	}

	// ------------------------------------------------------------------ back at home

	/** Whoever is at the store takes what was made for him, bread, stones and arrows. */
	void supply(Troop t, Duty d) {
		if (t.pos.distanceTo(mid) > 10 || Math.abs(t.pos.y - mid.y) > 4) return;
		if (!d.parcel.isEmpty()) {
			d.parcel.forEach(t.pack::add);
			d.parcel.clear();
			t.sound(SoundEvents.ARMOR_EQUIP_IRON.value(), 0.7F, 1);
		}
		if (t.pack.count(s -> Pack.meal(s) > 0) < 3) t.pack.add(new ItemStack(Items.BREAD, 3));
		if (t.stones < 24) t.pack.add(new ItemStack(Items.COBBLESTONE, 32));
		if (!t.pack.first(s -> s.is(Items.BOW)).isEmpty() && t.arrows < 12) t.pack.add(new ItemStack(Items.ARROW, 16));
		t.sort();
		t.dress();
	}

	/** What everybody has when he comes out of the camp: the basics, and what his squad has been bought. */
	void kit(Troop t, Duty d) {
		Squad s = squads[d.squad];
		t.pack.add(new ItemStack(switch (s.weapon) {
			case 1 -> Items.IRON_SWORD;
			case 2 -> Items.DIAMOND_SWORD;
			case 3 -> Items.NETHERITE_SWORD;
			default -> Items.STONE_SWORD;
		}));
		armor(t, s.armor);
		t.pack.add(new ItemStack(d.job.equals("gems") ? Items.IRON_PICKAXE : Items.STONE_PICKAXE));
		t.pack.add(new ItemStack(Items.STONE_AXE));
		t.pack.add(new ItemStack(Items.COBBLESTONE, 48));
		t.pack.add(new ItemStack(Items.BREAD, 4));
		if (t.role == Role.WRECKER) {
			t.pack.add(new ItemStack(Items.MACE));
			t.pack.add(new ItemStack(Items.WIND_CHARGE, 8));
		}
		if (t.role == Role.BLASTER) t.pack.add(new ItemStack(Items.TNT, 2));
	}

	static void armor(Troop t, int level) {
		if (level == 0) return;
		String kind = Wares.ARMOR.get(level);
		for (String part : List.of("helmet", "chestplate", "leggings", "boots")) t.pack.add(new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(net.minecraft.resources.Identifier.withDefaultNamespace(kind + "_" + part))));
	}

	/** A bed has been hit. @return true when that was the last blow */
	boolean hit(float by) {
		if (bed <= 0) return false;
		bed = Math.max(0, bed - by);
		return bed == 0;
	}
}
