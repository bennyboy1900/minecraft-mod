package dev.kilabor.play;

import com.mojang.datafixers.util.Pair;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.StructureTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.enderdragon.phases.EnderDragonPhase;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Blaze;
import net.minecraft.world.entity.monster.Enderman;
import net.minecraft.world.entity.projectile.EyeOfEnder;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EndPortalFrameBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BuiltinStructures;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.structures.NetherFortressPieces;
import net.minecraft.world.level.levelgen.structure.structures.StrongholdPieces;
import net.minecraft.world.level.portal.PortalShape;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/**
 * Somebody who only wants one thing: the dragon, as fast as he can. Goes the way everybody goes who does this against
 * the clock: beds from a village, a portal poured out of a lava pool, blazes, tall men, two throws of an eye and a
 * line through both, and at the end the beds again. The better he is, the more short cuts he knows.
 */
final class Runner extends Agent {
	/** Rods and pearls that are enough for twelve frames and two throws. */
	private static final int ARROWS = 48;
	/** How he likes to do it. */
	Genes genes = new Genes();
	/** What the generations before him have found in this very world. */
	Memo memo = new Memo();
	/** How many eyes he still needs. */
	private int goal = 14;
	private boolean modest;
	/** Stands in front of the frames and knows how many are missing. */
	private boolean lacking;
	/** Half way between the nearest and the furthest stronghold of the first ring, seen from the nether. */
	private static final double RING = 215;

	static final net.minecraft.world.item.Item[] MAIL = {Items.IRON_CHESTPLATE, Items.IRON_LEGGINGS, Items.IRON_HELMET, Items.IRON_BOOTS};

	private record Throw(Vec3 from, Vec3 way) {
	}

	/** Where he came in and went out, in every world. */
	private final Map<ResourceKey<Level>, List<Vec3>> gates = new HashMap<>();
	private final Map<String, BlockPos> places = new HashMap<>();
	private final Map<String, Integer> tries = new HashMap<>();
	private final List<Throw> throwsMade = new ArrayList<>();
	private final Map<String, Integer> splits = new java.util.LinkedHashMap<>();
	/** Tall men he cannot get at, and until when. */
	private final Map<Integer, Integer> shun = new HashMap<>();
	private BlockPos target;
	private Vec3 aside;
	/** Stands in front of a portal he wants to go through. */
	private boolean through;
	private LivingEntity last;
	private boolean finished;
	private int looked = -999, begun, hitAt;
	private boolean spent, plain;
	LivingEntity foe;

	Runner(Crew crew, Kind kind, int number, ServerLevel level, Vec3 pos) {
		super(crew, kind, number, level, pos);
	}

	/** Where something is that he has found, or null. */
	BlockPos place(String what) {
		return places.get(what);
	}

	private Drill drill;

	/** Starts right in the middle of it. What comes before that counts as done. */
	void drill(Drill d) {
		drill = d;
		for (String s : new String[]{"tools", "iron", "armour", "portal", "nether", "fortress", "heap", "rods", "pearls", "back"}) if (d != Drill.NETHER && d != Drill.PORTAL || s.equals("tools") || s.equals("iron") || s.equals("armour")) splits.put(s, 0);
		d.equip(this);
	}

	/** Before he starts. */
	void teach(Genes g, Memo m) {
		genes = g;
		memo = m;
		rank = g.skill;
		goal = g.of(Gene.PEARLS);
		if (m.fortress != null) places.put("fortress", m.fortress);
		if (m.warped != null) places.put("warped", m.warped);
	}

	@Override
	void arrive(Vec3 at, int ticks) {
		super.arrive(at, ticks);
		opening = rush = ready = false;
		plan = Plan.GEAR;
		kit = 0;
		begun = age + ticks;
	}

	@Override
	int sight() {
		return 5;
	}

	@Override
	int wants() {
		return 1;
	}

	@Override
	int stones() {
		return genes.of(Gene.STONES);
	}

	private double bearing = -1;
	private int turned;

	@Override
	boolean steadfast() {
		return true;
	}

	/** Always the same way, and another one when that has not led anywhere for a while. */
	@Override
	Vec3 heading() {
		if (bearing < 0 || survivor.searches - turned > 7) {
			bearing = bearing < 0 ? level.getRandom().nextDouble() * Math.PI * 2 : (bearing + 1.8) % (Math.PI * 2);
			turned = survivor.searches;
		}
		// Not straight into the sea as long as there is land on some other side.
		for (int i = 0; i < 8 && Lane.kind(level) == Level.OVERWORLD && (sea(bearing, 22) || sea(bearing, 44)); i++) bearing = (bearing + (number % 2 == 0 ? 0.79 : 5.5)) % (Math.PI * 2);
		return pos.add(Math.sin(bearing) * 100, 0, Math.cos(bearing) * 100);
	}

	private boolean sea(double way, int far) {
		int x = (int) Math.floor(pos.x + Math.sin(way) * far), z = (int) Math.floor(pos.z + Math.cos(way) * far);
		return level.hasChunk(x >> 4, z >> 4) && !level.getFluidState(new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1, z)).isEmpty();
	}

	@Override
	void equip() {
		super.equip();
		human.pearls = Math.max(0, has(Items.ENDER_PEARL) - genes.of(Gene.PEARLS));
		human.thrifty = true;
	}

	/** As long as he deals with them the gold stays on, however thin it is. */
	@Override
	boolean keeps(EquipmentSlot slot) {
		return hoard.active() && body.getItemBySlot(slot).is(ItemTags.PIGLIN_SAFE_ARMOR);
	}

	/** With the portal right in front of him nobody looks into chests, and not while twenty piglins are watching either. */
	@Override
	boolean browses() {
		return (hall == null || hoard.active()) && !hoard.inside();
	}

	/** What he has thrown to the piglins. */
	@Override
	boolean leaves(ItemStack s) {
		return s.is(Items.GOLD_INGOT) && hoard.spends();
	}

	/** Only iron gets through gold. What is left of it is not for the rock on the way there. */
	@Override
	boolean spares(ItemStack s) {
		return hoard.active() && !hoard.inside() && s.is(Items.IRON_PICKAXE) && s.getMaxDamage() - s.getDamageValue() < 70 && pack.count(x -> x.is(Items.STONE_PICKAXE)) > 0;
	}

	@Override
	int bunks() {
		return genes.of(Gene.BEDS) + 1;
	}

	@Override
	int meals() {
		return 5;
	}

	@Override
	boolean fancies(ItemStack s) {
		return hoard.active() && (s.is(Items.GOLD_INGOT) || s.is(Items.GOLD_BLOCK) || s.is(Items.GOLDEN_HELMET) || s.is(Items.GOLDEN_BOOTS)) || s.is(Items.BLAZE_ROD) && has(Items.BLAZE_ROD) < 12 || s.is(Items.BLAZE_POWDER) || s.is(Items.ENDER_EYE) || s.is(Items.ENDER_PEARL) || skill() > 0 && s.is(ItemTags.BOATS) && pack.count(x -> x.is(ItemTags.BOATS)) < 4 || s.is(Items.OBSIDIAN) || s.is(Items.DIAMOND) || s.is(Items.GOLDEN_APPLE)
				|| s.is(ItemTags.BEDS) && pack.count(b -> b.is(ItemTags.BEDS)) < genes.of(Gene.BEDS) + 2 || s.is(ItemTags.WOOL) && pack.count(b -> b.is(ItemTags.BEDS)) < genes.of(Gene.BEDS) && pack.count(b -> b.is(ItemTags.WOOL)) < 24
				|| s.is(Items.WATER_BUCKET) || s.is(Items.BUCKET) || s.is(Items.LAVA_BUCKET) || s.is(Items.BREAD) || s.is(Items.HAY_BLOCK) && has(Items.HAY_BLOCK) < 8;
	}

	int has(net.minecraft.world.item.Item item) {
		return pack.count(item);
	}

	private int bedCount() {
		return pack.count(s -> s.is(ItemTags.BEDS));
	}

	/** Every part of the way has a time, as in every video of this kind. */
	void split(String name) {
		if (splits.putIfAbsent(name, age - begun) == null) {
			log("SPLIT " + name + " " + (age - begun));
			if (name.equals("nether")) log("carries " + pack.items.stream().map(i -> i.getCount() + " " + i.getItem().toString().replace("minecraft:", "")).toList() + " wears " + (body == null ? List.of() : java.util.Arrays.stream(EquipmentSlot.values()).map(e -> body.getItemBySlot(e).getItem().toString().replace("minecraft:", "")).toList()));
			crew.split(this, name, age - begun);
		}
	}

	Map<String, Integer> splits() {
		return splits;
	}

	boolean finished() {
		return finished;
	}

	@Override
	String state() {
		if (body == null) return "away";
		if (engaged > 0) return "fight";
		return survivor.task() == null ? "run" : survivor.task().name;
	}

	// ------------------------------------------------------------------ one tick

	@Override
	void choose() {
		if (foe != null && (!foe.isAlive() || foe.isRemoved())) foe = null;
		if (age % 10 != 0) return;
		double least = 1e9;
		LivingEntity best = null;
		for (LivingEntity e : crew.foes(this)) {
			if (e.level() != level || !e.isAlive()) continue;
			double d = e.position().distanceTo(pos);
			if (d >= least) continue;
			least = d;
			best = e;
		}
		foe = best;
	}

	@Override
	void decide() {
		if (engaged > 0) engaged--;
		Wild.tick(level, pos, age);
		human.journey = human.calm = false;
		human.journey = survivor.task() != null && survivor.task().name.equals("up");
		human.dry = Lane.kind(level) == Level.OVERWORLD;
		if (age % 20 == 0) confer();
		int fleet = pack.count(x -> x.is(ItemTags.BOATS));
		if (fleet != boats) log("boats " + boats + " to " + fleet + " at " + state() + "/" + human.doing);
		boats = fleet;
		haven();
		if (idle()) return;
		if (bothered()) return;
		if (deaths != died) {
			// Once more from the start, and this time with enough to eat.
			died = deaths;
			for (String again : List.of("fill", "thin", "larder", "roam", "tooling", "shops", "in", "fleet", "mail", "feast", "linen", "picks")) tries.remove(again);
		}
		if (last == null || last.isAlive()) for (Enderman e : level.getEntitiesOfClass(Enderman.class, body.getBoundingBox().inflate(6), e -> e.getLastHurtByMob() == body)) last = e;
		if (last != null && !last.isAlive()) {
			// The game only pays people for blazes, and he is one. Every other one of them has a rod, like for everybody else.
			if (last instanceof Blaze && last.level() == level && level.getRandom().nextBoolean()) level.addFreshEntity(new ItemEntity(level, last.getX(), last.getY() + 0.4, last.getZ(), new ItemStack(Items.BLAZE_ROD)));
			last = null;
		}
		boolean snug = survivor.task() instanceof Nook n && n.snug();
		if (snug && body.getHealth() < felt - 1.5) {
			Nook n = (Nook) survivor.task();
			StringBuilder who = new StringBuilder();
			for (Enderman e : level.getEntitiesOfClass(Enderman.class, body.getBoundingBox().inflate(4))) who.append(String.format("%.2f %.2f %.2f; ", e.getX() - n.at.getX() - 0.5, e.getY() - n.at.getY(), e.getZ() - n.at.getZ() - 0.5));
			log("ouch " + body.getLastDamageSource() + " roof " + n.roof.size() + " open " + n.roof.stream().filter(p -> level.getBlockState(p).canBeReplaced()).count() + " off " + pos.subtract(Vec3.atBottomCenterOf(n.at)) + " by " + who);
		}
		felt = body.getHealth();
		// The rods are in the bag. Whoever still shoots at him up there may do so, he is gone.
		human.calm = snug || state().equals("golem") || leaving() && nearest(net.minecraft.world.entity.Mob.class, 2.6, 2, x -> x.getTarget() == body && !(x instanceof Blaze)) == null;
		human.wary = skill() > 0 && (Lane.kind(level) == Level.NETHER || Lane.kind(level) == Level.END && pos.x * pos.x + pos.z * pos.z > 54 * 54 || state().equals("frame"));
		// Whoever stands in the flames puts them out first.
		// Out of everybody's sight she would freeze in the air, and after a minute a fresh one would take her place.
		if (age % 40 == 0 && Lane.kind(level) == Level.END) level.getChunkSource().addTicketWithRadius(net.minecraft.server.level.TicketType.PORTAL, new net.minecraft.world.level.ChunkPos(0, 0), 13);
		if (age % 5 == 0 && skill() > 0) for (BlockPos p : List.of(body.blockPosition(), body.blockPosition().above())) if (level.getBlockState(p).getBlock() instanceof net.minecraft.world.level.block.BaseFireBlock) {
			level.levelEvent(null, 1009, p, 0);
			level.removeBlock(p, false);
			human.swing();
		}
		if (Lane.kind(level) == Level.NETHER) {
			ground();
			slips();
		}
		else firm = null;
		// Something else on his mind now. That does not work sitting in a boat.
		if (human.sailing() && age - rowed > 10) human.land();
		if (skill() > 0 && Lane.kind(level) == Level.OVERWORLD && bare()) return;
		if (douse() || quench() || volley() || parry() || plug() || ward() || !snug && hidden == 0 && hex() || !snug && hidden == 0 && archery() || !snug && hidden == 0 && skiff() || !snug && brawl() || !(snug && body.getHealth() > 4) && refuge()) {
			// Sitting in cover or fighting is no reason to believe that something holds him.
			rooted = Math.min(age, rooted + 1);
			return;
		}
		if (!snug && squad.tick()) return;
		if (snug || survivor.task() instanceof Duel || rut.distanceTo(pos) > 2.4 || goods() != ruts || engaged > 0 || List.of("oven", "wait", "obsidian", "golem", "trade").contains(state()) || Lane.kind(level) == Level.END) {
			rut = pos;
			ruts = goods();
			rooted = age;
		} else if (age - rooted > (quick() ? 160 : 200)) {
			holes++;
			// Something holds him, and thinking about it harder has not helped.
			log("rooted at " + body.blockPosition().toShortString() + " " + state() + " " + human.mood() + " to " + human.goal() + map());
			// What he builds there is half done. A few steps to the side, and he goes on with it.
			boolean builds = survivor.task() instanceof Frame f && f.again();
			if (!builds) {
				if (survivor.task() != null) survivor.task().missed();
				survivor.drop();
			}
			human.forget();
			if (builds) detour = null;
			// Not out over the lava while they are shooting at him.
			else if (crowd() > 0 && holes < 3 && Lane.kind(level) == Level.NETHER) detour = null;
			else if (deep()) detour = null;
			// The first time a second look at it is enough. Nobody climbs out of the mine because of one stone in his way.
			else if (holes < 2 && Lane.kind(level) == Level.OVERWORLD) detour = null;
			else detour = Lane.kind(level) == Level.OVERWORLD && level.getRandom().nextBoolean() ? up() : survivor.search(false);
			rooted = age;
		}
		if (engaged > 0 || Lane.kind(level) == Level.END || List.of("oven", "wait", "obsidian", "golem", "trade").contains(state()) || field.distanceTo(pos) > 22 || Math.abs(goods() - crop) > 12) {
			field = pos;
			crop = goods();
			sown = age;
		} else if (age - sown > 2400) {
			// Two minutes in the same hole. Enough.
			log("rooted wide " + state());
			sown = age;
			grave = null;
			if (survivor.task() != null) survivor.task().missed();
			survivor.drop();
			relocate(30);
			return;
		}
		airs = Math.max(0, airs + (human.doing.equals("air") ? 1 : -1));
		if (human.gasped > 200 || airs > 200) {
			airs = 0;
			// Up and down in the same water, and never at the bottom.
			log("drenched " + state());
			human.gasped = 0;
			holes++;
			if (survivor.task() != null) survivor.task().missed();
			survivor.drop();
			detour = up();
		} else if (age % 400 == 0) human.gasped = 0;
		if (holes > 2 && !watched()) {
			holes = 0;
			relocate(24);
			return;
		}
		if (age % 1200 == 0 && holes > 0) holes--;
		// With bare hands it takes for ever.
		if (age % 20 == 0 && Lane.kind(level) == Level.NETHER && survivor.task() != null && !survivor.task().name.equals("tools") && !survivor.task().name.equals("wood") && picks() < 6 && tries.getOrDefault("spare", 0) < 40 && human.target == null) survivor.drop();
		if (survivor.task() == null) survivor.order(quest());
		var task = survivor.task();
		if (task != null && task.victim() != null) last = task.victim();
		chore(Survivor.ERRAND, false);
		fire();
		if (skill() > 0 && human.target instanceof Blaze b && b.distanceTo(body) < 5 && human.ready() < 0.2) human.guard(skill() > 1 ? 9 : 7);
		if (skill() > 0 && !snug && !(human.target instanceof Blaze) && body.getOffhandItem().is(Items.SHIELD) && human.ready() < (skill() > 1 ? 0.55 : 0.35) && nearest(net.minecraft.world.entity.Mob.class, 4, 3, x -> x instanceof net.minecraft.world.entity.monster.Enemy && x.getTarget() == body && !(x instanceof net.minecraft.world.entity.monster.Creeper) && human.sees(x)) != null) human.guard(6);
		if (human.lost > 700 && !watched()) relocate(16);
	}

	private Vec3 run;
	private int running;

	/** Fresh from the bed and not even a stick in his hand: he outruns them, and only then goes on with his tree. */
	private boolean bare() {
		if (pack.count(x -> x.is(ItemTags.SWORDS) || x.is(ItemTags.AXES) || x.is(ItemTags.PICKAXES)) > 0 || body.isInWater() || pos.y < level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, body.getBlockX(), body.getBlockZ()) - 3) {
			running = 0;
			return false;
		}
		if (age >= running || age % 20 == 0) {
			List<net.minecraft.world.entity.Mob> after = level.getEntitiesOfClass(net.minecraft.world.entity.Mob.class, body.getBoundingBox().inflate(26, 10, 26), m -> m instanceof net.minecraft.world.entity.monster.Enemy && m.isAlive() && m.getTarget() == body);
			double least = after.stream().mapToDouble(m -> m.distanceTo(body)).min().orElse(99);
			if (least > (age < running ? 24 : 8)) {
				running = 0;
				return false;
			}
			if (age >= running || run == null || run.subtract(pos).horizontalDistance() < 8) {
				if (survivor.task() != null) survivor.drop();
				double best = -1e9;
				for (int i = 0; i < 16; i++) {
					double a = Math.PI * i / 8;
					int x = (int) Math.floor(pos.x + Math.cos(a) * 34), z = (int) Math.floor(pos.z + Math.sin(a) * 34);
					if (!level.hasChunk(x >> 4, z >> 4)) continue;
					int y = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
					if (!level.getFluidState(new BlockPos(x, y - 1, z)).isEmpty()) continue;
					Vec3 to = new Vec3(x + 0.5, y, z + 0.5), way = to.subtract(pos).multiply(1, 0, 1).normalize();
					double v = -Math.abs(y - pos.y) * 0.15;
					for (var m : after) v -= way.dot(m.position().subtract(pos).multiply(1, 0, 1).normalize()) * 12 / Math.max(3, m.distanceTo(body));
					if (v > best) {
						best = v;
						run = to;
					}
				}
				running = age + 240;
			}
		}
		if (run == null) return false;
		human.calm = true;
		walk(run, 3);
		return true;
	}

	private Vec3 stay = Vec3.ZERO;
	private int stayed;

	/** The last resort, before anything else gets a word in: whoever has not moved for so long goes on somewhere else. */
	private boolean idle() {
		boolean may = List.of("oven", "wait", "obsidian", "golem", "trade").contains(state()) || survivor.task() instanceof Nook;
		if (stay.distanceTo(pos) > 4 || Lane.kind(level) == Level.END) {
			stay = pos;
			stayed = age;
			return false;
		}
		if (age - stayed < (may ? 2400 : 900)) return false;
		log("idle " + state());
		stayed = age;
		grave = null;
		if (survivor.task() != null) survivor.task().missed();
		survivor.drop();
		human.forget();
		relocate(30);
		return true;
	}

	/** Where the villages are, asked once for every corner of a world. Looking it up takes ages. */
	private static final Map<String, java.util.Optional<BlockPos>> VILLAGES = new java.util.concurrent.ConcurrentHashMap<>();

	private final List<BlockPos> shell = new ArrayList<>();
	private int hidden, laid;
	/** Has had enough for now and wants to eat in peace, whether somebody watches or not. */
	private boolean tired;

	/** At how many hearts he looks for cover. Endermen alone are not that bad, they hit hard but slowly, and on easy everything hits softer. */
	private int brink() {
		boolean nether = Lane.kind(level) == Level.NETHER;
		if (leaving()) return 8;
		if (skill() == 0) return 7;
		if (body.isOnFire() && nether) return 15;
		int care = genes.of(Gene.CARE), soft = School.easy() ? 2 : 0;
		if ("tall".equals(state())) return 7 + care;
		return nether ? 9 + 3 * care : 8 + 2 * care - soft;
	}

	/** Too many of them, too little left: walls all around, a lid, and something to eat. */
	private boolean refuge() {
		if (hidden == 0) {
			boolean near = Lane.kind(level) != Level.END && body.getHealth() < brink() && body.onGround() && !through && human.blocks > 8 && age > laid
					&& !level.getEntitiesOfClass(net.minecraft.world.entity.Mob.class, body.getBoundingBox().inflate(16, 8, 16), m -> m.getTarget() == body && m.isAlive() && human.sees(m)).isEmpty();
			boolean sore = Lane.kind(level) == Level.NETHER && body.onGround() && !through && human.blocks > 8 && age > laid && (tired || body.getHealth() < 9 && body.tickCount - body.getLastHurtByMobTimestamp() < 100);
			if (!near && !sore) return false;
			hidden = 1;
			posted = 0;
			mending = false;
			balks.clear();
			shell.clear();
			BlockPos me = body.blockPosition();
			for (Direction d : Direction.Plane.HORIZONTAL) for (int y = 0; y < 2; y++) shell.add(me.relative(d).above(y));
			shell.add(me.above(2));
			log("hides at " + (int) body.getHealth());
		}
		hidden++;
		if (hidden % 40 == 0) balks.clear();
		BlockPos here = body.blockPosition();
		if (!shell.isEmpty() && body.onGround() && !shell.getFirst().relative(Direction.SOUTH).equals(here) && shell.getFirst().distManhattan(here) <= 3) {
			// Somebody has knocked him out of his box. Then the box goes where he is.
			shell.clear();
			for (Direction d : Direction.Plane.HORIZONTAL) for (int y = 0; y < 2; y++) shell.add(here.relative(d).above(y));
			shell.add(here.above(2));
			balks.clear();
			gap = null;
		}
		boolean fed = body.getHealth() >= (tired ? 19 : School.easy() && quick() ? 15 : 17) || survivor.meals() == 0 && (human.hungry < 18 && hidden > 200 || quick() && body.getHealth() >= 13);
		if (fed && hidden > 0 && posted == 0 && skill() > 0 && body.getOffhandItem().is(Items.SHIELD) && crowd() > 2 && !leaving()) {
			// Out there they only wait for him. One gap in the wall, and whoever shows up in it gets hit.
			posted = age;
			gap = null;
			log("loophole for " + crowd());
		}
		if (posted > 0) {
			boolean enough = crowd() < 2 || age - posted > 1200 || age - Math.max(posted, scored) > 360;
			if (enough || shell.getFirst().distManhattan(body.blockPosition()) > 3) {
				posted = 0;
				hidden = 0;
				tired = false;
				laid = age + 60;
				human.forget();
				return false;
			}
			if (body.getHealth() < 11) mending = true;
			else if (body.getHealth() >= 17) mending = false;
			if (!mending) {
				loophole();
				return true;
			}
		} else if (fed || hidden > 900 || shell.getFirst().distManhattan(body.blockPosition()) > 3) {
			hidden = 0;
			tired = false;
			laid = age + (leaving() ? 160 : 60);
			human.forget();
			return false;
		}
		if (hidden % 80 == 0) {
			StringBuilder what = new StringBuilder("shell hp " + (int) body.getHealth() + " meals " + survivor.meals());
			for (BlockPos p : shell) what.append(' ').append(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(level.getBlockState(p).getBlock()).getPath());
			for (var m : level.getEntitiesOfClass(net.minecraft.world.entity.Mob.class, body.getBoundingBox().inflate(6), m -> m.isAlive())) what.append(String.format(" %s %.1f/%.1f/%.1f%s", m.getType().toShortString(), m.getX() - pos.x, m.getY() - pos.y, m.getZ() - pos.z, human.sees(m) ? "!" : ""));
			log(what.toString());
		}
		human.calm = true;
		Vec3 mid = Vec3.atBottomCenterOf(body.blockPosition());
		human.chore = () -> {
			human.guards();
			if (human.blocks > 2 && picks() > 0 && shell.stream().noneMatch(p -> level.getBlockState(p).canBeReplaced() && balks.getOrDefault(p, 0) < 4)) for (BlockPos p : shell) if (level.getBlockState(p).getBlock() instanceof net.minecraft.world.level.block.FenceBlock) {
				// They shoot right through a fence. Out with it, and a stone in there.
				human.fetch(p);
				return;
			}
			human.steady();
			human.doing = "hide";
			// A wall takes longer than the next blow. First the shield, then the stones.
			net.minecraft.world.entity.Mob due = human.threat();
			if (due != null) {
				human.look(due.getEyePosition());
				human.guard(3);
				return;
			}
			// Somebody is in here with him already. Changing between sword and stones all the time helps nobody, so him first.
			LivingEntity close = nearest(LivingEntity.class, 2.3, 1.5, e -> e != body && e instanceof net.minecraft.world.entity.monster.Enemy && !(e instanceof net.minecraft.world.entity.monster.Creeper) && human.sees(e) && e.distanceTo(body) < 2.4);
			// Unless the others keep shooting in through the holes: then those are shut first, as long as nobody sits in them.
			if (close != null && crowd() > 1 && human.blocks > 0) for (BlockPos p : shell) if (level.getBlockState(p).canBeReplaced() && balks.getOrDefault(p, 0) <= 3 && !new AABB(p).intersects(body.getBoundingBox()) && level.getEntitiesOfClass(LivingEntity.class, new AABB(p), e -> e.isAlive() && e != body).isEmpty()) {
				close = null;
				break;
			}
			if (close != null) {
				if (human.strike(close)) last = close;
				else if (human.ready() < 0.6) human.guard(5);
				return;
			}
			if (mid.subtract(pos).horizontalDistance() > 0.18) human.dir(mid.subtract(pos));
			LivingEntity guest = null;
			for (BlockPos p : shell) {
				BlockState wall = level.getBlockState(p);
				if (!wall.canBeReplaced() || human.blocks < 1) {
					balks.remove(p);
					continue;
				}
				// There is something in the way that he can't build into. Then he has to defend himself.
				if (balks.getOrDefault(p, 0) > 3) continue;
				var in = level.getEntitiesOfClass(LivingEntity.class, new AABB(p), e -> e.isAlive() && e != body);
				if (!in.isEmpty()) {
					// Somebody hangs in the doorway. All the other holes first, so that nobody else joins him.
					if (guest == null || in.getFirst() instanceof net.minecraft.world.entity.monster.Enemy) guest = in.getFirst();
					continue;
				}
				human.look(Vec3.atCenterOf(p));
				human.hold(new ItemStack(human.material.getBlock()));
				if (hidden % new int[]{6, 4, 2, 2}[skill()] != 0) return;
				if (new AABB(p).intersects(body.getBoundingBox())) {
					balks.merge(p, 1, Integer::sum);
					continue;
				}
				human.place(p, human.material);
				if (level.getBlockState(p).canBeReplaced()) balks.merge(p, 1, Integer::sum);
				pack.take(x -> x.is(human.material.getBlock().asItem()), 1);
				return;
			}
			if (guest == null) for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, body.getBoundingBox().inflate(0.3), e -> e.isAlive() && e != body && e instanceof net.minecraft.world.entity.monster.Enemy)) guest = e;
			// A fence or a stair in his wall, and one of them reaches through.
			if (guest == null) for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, body.getBoundingBox().inflate(2.4), e -> e.isAlive() && e != body && e instanceof net.minecraft.world.entity.monster.Enemy)) if (human.sees(e)) guest = e;
			if (guest instanceof net.minecraft.world.entity.monster.Enemy) {
				// Then him, shield up in between.
				if (human.strike(guest)) last = guest;
				else if (human.ready() < 0.3) human.guard(7);
				return;
			}
			human.feed();
		};
		return true;
	}

	private final java.util.Map<BlockPos, Integer> balks = new java.util.HashMap<>();
	private int posted, gapped, scored;
	private boolean mending;
	private BlockPos gap;

	/** Has all the rods he needs, and the blazes are still after him. */
	private boolean leaving() {
		return Lane.kind(level) == Level.NETHER && skill() > 0 && crowd() > 0 && powder() >= Math.min(part(), genes.of(Gene.RODS) * 2);
	}

	/** Blazes that wait around his box. */
	private int crowd() {
		return level.getEntitiesOfClass(Blaze.class, body.getBoundingBox().inflate(9, 6, 9), Blaze::isAlive).size();
	}

	/** One block out of the wall at the height of his eyes. The rest stays shut. */
	private void loophole() {
		Blaze near = null;
		double least = 1e9;
		for (Blaze b : level.getEntitiesOfClass(Blaze.class, body.getBoundingBox().inflate(9, 6, 9), Blaze::isAlive)) {
			double d = b.distanceTo(body) + Math.abs(b.getY() - pos.y) * 2;
			if (d < least) {
				least = d;
				near = b;
			}
		}
		if (near != null && (gap == null || age - gapped > 160)) {
			Vec3 to = near.position().subtract(pos);
			BlockPos next = shell.getFirst().relative(Direction.SOUTH).relative(Direction.getApproximateNearest(to.x, 0, to.z)).above();
			if (shell.contains(next)) gap = next;
			gapped = age;
		}
		BlockPos hole = gap;
		Blaze foe = near;
		human.target = null;
		human.calm = true;
		Vec3 mid = Vec3.atBottomCenterOf(shell.getFirst().relative(Direction.SOUTH));
		human.chore = () -> {
			human.guards();
			boolean shut = hole != null && !level.getBlockState(hole).canBeReplaced();
			for (BlockPos p : shell) shut &= p.equals(hole) || !level.getBlockState(p).canBeReplaced() || balks.getOrDefault(p, 0) > 3;
			if (shut) {
				human.fetch(hole);
				return;
			}
			human.steady();
			human.doing = "loophole";
			if (mid.subtract(pos).horizontalDistance() > 0.18) human.dir(mid.subtract(pos));
			// All the others first.
			for (BlockPos p : shell) {
				if (p.equals(hole) || !level.getBlockState(p).canBeReplaced() || human.blocks < 1 || balks.getOrDefault(p, 0) > 3) continue;
				if (new AABB(p).intersects(body.getBoundingBox()) || !level.getEntitiesOfClass(LivingEntity.class, new AABB(p), e -> e.isAlive() && e != body).isEmpty()) {
					balks.merge(p, 1, Integer::sum);
					continue;
				}
				human.look(Vec3.atCenterOf(p));
				human.hold(new ItemStack(human.material.getBlock()));
				if (age % new int[]{6, 4, 2, 2}[skill()] != 0) return;
				human.place(p, human.material);
				pack.take(x -> x.is(human.material.getBlock().asItem()), 1);
				return;
			}
			if (hole == null) return;
			for (Blaze b : level.getEntitiesOfClass(Blaze.class, body.getBoundingBox().inflate(3), Blaze::isAlive)) if (human.sees(b) && b.distanceTo(body) < 3.6) {
				if (human.strike(b)) {
					last = b;
					scored = age;
				} else if (human.ready() < 0.6) human.guard(5);
				return;
			}
			human.look(foe == null || !human.sees(foe) ? Vec3.atCenterOf(hole) : foe.getBoundingBox().getCenter());
			if (human.hungry < 18 && body.getHealth() < 17 && human.snack()) return;
		};
	}

	private int nerve;
	private float felt;

	/** For how long each of them has been glowing. */
	private final Map<Integer, Integer> glowing = new java.util.HashMap<>();

	/** A blaze glows for three seconds and then shoots three times in a row. Up with the shield right before that, and none of it hits, burns or throws him off. */
	private boolean parry() {
		if (skill() < 1 || Lane.kind(level) != Level.NETHER || !body.getOffhandItem().is(Items.SHIELD) || body.isInLava()) return false;
		Vec3 from = null;
		double least = 1e9;
		for (var b : level.getEntitiesOfClass(net.minecraft.world.entity.projectile.hurtingprojectile.SmallFireball.class, body.getBoundingBox().inflate(18), b -> b.getOwner() != body)) {
			Vec3 to = body.getEyePosition().subtract(b.position()), v = b.getDeltaMovement();
			if (v.lengthSqr() < 0.005 || v.normalize().dot(to.normalize()) < 0.9 || to.length() >= least) continue;
			least = to.length();
			from = b.position();
		}
		List<Blaze> all = level.getEntitiesOfClass(Blaze.class, body.getBoundingBox().inflate(28, 16, 28), Blaze::isAlive);
		if (all.isEmpty()) glowing.clear();
		int late = -1;
		for (Blaze b : all) {
			if (!b.isOnFire() || b.getTarget() != body) {
				glowing.remove(b.getId());
				continue;
			}
			int glows = glowing.merge(b.getId(), 1, Integer::sum);
			// It takes a moment until the shield is up, so a ball that is already in the air is too late.
			if (from == null && glows > new int[]{0, 54, 51, 49}[skill()] && glows < 85 && glows > late && human.sees(b)) late = glows;
		}
		// One of them right in front of him: hitting it helps more than hiding from the others.
		if (from == null && late > 0 && body.getHealth() > 7 && nearest(Blaze.class, 3.4, 3, human::sees) != null) return false;
		if (from == null && late > 0) for (Blaze b : all) if (glowing.getOrDefault(b.getId(), 0) == late) from = b.getEyePosition();
		if (from == null) return false;
		Vec3 at = from;
		human.target = null;
		human.calm = true;
		human.chore = () -> {
			human.guards();
			human.steady();
			human.doing = "parry";
			human.look(at);
			human.guard(6);
		};
		return true;
	}

	/** The big ones from up there can be sent back. */
	private boolean volley() {
		if (skill() < 1 || Lane.kind(level) != Level.NETHER) return false;
		net.minecraft.world.entity.projectile.hurtingprojectile.LargeFireball ball = null;
		double least = 44;
		for (var b : level.getEntitiesOfClass(net.minecraft.world.entity.projectile.hurtingprojectile.LargeFireball.class, body.getBoundingBox().inflate(44), b -> b.getOwner() != body)) {
			Vec3 to = body.getEyePosition().subtract(b.position()), v = b.getDeltaMovement();
			if (v.lengthSqr() < 0.005 || v.normalize().dot(to.normalize()) < 0.93 || to.length() >= least) continue;
			least = to.length();
			ball = b;
		}
		if (ball == null) {
			nerve = level.getRandom().nextInt(100);
			return false;
		}
		if (body.onGround() && least > 3 && narrow() && human.blocks > 5 && !drips()) {
			BlockPos hole = parapet(ball.position());
			if (hole != null) {
				// On a bridge the bang would throw him off, shield or not. Something solid in between, quickly.
				human.target = null;
				human.chore = () -> {
					human.steady();
					human.doing = "parapet";
					human.crouch();
					human.look(Vec3.atCenterOf(hole));
					human.hold(new ItemStack(human.material.getBlock()));
					if (age - stacked < new int[]{9, 5, 3, 2}[skill()] || !level.getBlockState(hole).canBeReplaced()) return;
					stacked = age;
					human.place(hole, human.material);
					pack.take(x -> x.is(human.material.getBlock().asItem()), 1);
				};
				return true;
			}
		}
		if (least > 26 || nerve >= new int[]{0, 45, 75, 95}[skill()]) return false;
		var b = ball;
		double far = least;
		human.target = null;
		human.chore = () -> {
			human.steady();
			human.doing = "volley";
			Vec3 from = b.getOwner() instanceof LivingEntity g ? g.getBoundingBox().getCenter() : b.position();
			human.look(far < 6 ? from : b.position());
			human.hold(human.weapon);
			if (far > 3.4 + b.getDeltaMovement().length()) return;
			human.swing();
			b.deflect(net.minecraft.world.entity.projectile.ProjectileDeflection.AIM_DEFLECT, body, net.minecraft.world.entity.EntityReference.of(body), true, 1.0);
			nerve = 100;
		};
		return true;
	}

	private int drawn, quiver;

	/** Draws and lets go as soon as the string is back. @return whether an arrow is on its way */
	private boolean draw(Vec3 mid) {
		return draw(mid, slope(body.getEyePosition(), mid, false));
	}

	private boolean draw(Vec3 mid, double angle) {
		human.hold(human.bow);
		human.doing = "shoot";
		Vec3 eye = body.getEyePosition(), aim = eye.add(mid.subtract(eye).multiply(1, 0, 1).normalize().scale(20 * Math.cos(angle))).add(0, 20 * Math.sin(angle), 0);
		human.look(aim);
		human.steady();
		if (!body.isUsingItem()) body.startUsingItem(net.minecraft.world.InteractionHand.MAIN_HAND);
		if (++drawn < new int[]{34, 28, 24, 22}[skill()]) return false;
		drawn = 0;
		body.stopUsingItem();
		human.loose(aim);
		return true;
	}

	/** Which way it has to leave the string so that it comes by there: straight at it, or high up and down on it. */
	private static double slope(Vec3 eye, Vec3 mid, boolean high) {
		double far = mid.subtract(eye).horizontalDistance(), up = mid.y - eye.y;
		if (high) {
			// The higher he aims the shorter it flies. Somewhere in between it fits.
			double low = Math.atan2(up, far) * 0.5 + Math.PI / 4, top = 1.56;
			for (int k = 0; k < 22; k++) {
				double mean = (low + top) / 2;
				if (drop(mean, far, null, null, null) > up) low = mean;
				else top = mean;
			}
			return low;
		}
		double angle = Math.atan2(up, far);
		for (int k = 0; k < 6; k++) {
			double y = drop(angle, far, null, null, null);
			// Nearly straight above him. No arrow gets there in a curve.
			if (Double.isNaN(y)) return Math.clamp(Math.atan2(up, far), -1.5, 1.5);
			angle += Math.atan2(up - y, far);
		}
		return Math.min(1.5, angle);
	}

	/** How high it is once it has come that far. With a level it stops at whatever is in the way: then the answer is NaN. */
	private static double drop(double angle, double far, ServerLevel level, Vec3 eye, Vec3 flat) {
		double vx = 3 * Math.cos(angle), vy = 3 * Math.sin(angle), x = 0, y = 0;
		Vec3 last = eye;
		// The last bit does not count, there is the thing itself.
		for (int t = 0; t < 260 && x < far; t++) {
			double part = Math.min(1, (far - x) / Math.max(0.01, vx));
			x += vx * part;
			y += vy * part;
			vx *= 0.99;
			vy = vy * 0.99 - 0.05;
			if (level == null) continue;
			Vec3 to = eye.add(flat.scale(x)).add(0, y, 0);
			if (level.clip(new net.minecraft.world.level.ClipContext(last, to, net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, net.minecraft.world.phys.shapes.CollisionContext.empty())).getType() != net.minecraft.world.phys.HitResult.Type.MISS) return Double.NaN;
			last = to;
		}
		return x < far - 0.1 ? Double.NaN : y;
	}

	/** The way an arrow finds from there to that, or NaN. Up on a wide tower only one that comes down from above gets there. */
	private double lane(Vec3 eye, Vec3 mid) {
		Vec3 flat = mid.subtract(eye).multiply(1, 0, 1);
		double far = flat.length();
		for (int i = 0; i < (skill() > 0 ? 2 : 1); i++) {
			double angle = slope(eye, mid, i > 0), y = drop(angle, far, level, eye, flat.scale(1 / Math.max(0.01, far)));
			if (Math.abs(y - (mid.y - eye.y)) < 0.8) return angle;
		}
		return Double.NaN;
	}

	/** Whatever shoots at him from where he cannot get at it gets an arrow for it. The rest of them are for the end. */
	private boolean archery() {
		if (human.bow.isEmpty() || !body.onGround() || body.isInLava() || Lane.kind(level) == Level.END || has(Items.ARROW) < (Lane.kind(level) == Level.NETHER ? 20 : 34)) return false;
		if (age % 5 == 0 || quiver > 0 && (archer == null || !archer.isAlive())) archer = nearest(net.minecraft.world.entity.Mob.class, 44, 30, m -> m.distanceTo(body) > 9 && m.getTarget() == body && human.sees(m)
				&& (m instanceof net.minecraft.world.entity.monster.Ghast || m instanceof Blaze b && !comes(b) || m instanceof net.minecraft.world.entity.monster.skeleton.AbstractSkeleton && !(m instanceof net.minecraft.world.entity.monster.skeleton.WitherSkeleton)));
		if (archer == null || !archer.isAlive()) {
			if (quiver > 0) {
				body.stopUsingItem();
				drawn = quiver = 0;
			}
			return false;
		}
		// Not for ever. If it does not fall, he goes on.
		if (++quiver > 220) {
			if (quiver > 700) quiver = 0;
			return false;
		}
		LivingEntity foe = archer;
		human.target = null;
		human.chore = () -> draw(foe.getBoundingBox().getCenter().add(foe.getKnownMovement().scale(foe.distanceTo(body) / 2.8)));
		return true;
	}

	private LivingEntity archer;

	private LivingEntity bully;
	private int bullied, struck, brawling;

	/** The same one hits him again and again: enough of whatever he was up to, that one goes first. */
	private boolean brawl() {
		if (body.getLastHurtByMob() instanceof net.minecraft.world.entity.monster.Enemy && body.getLastHurtByMobTimestamp() != struck) {
			struck = body.getLastHurtByMobTimestamp();
			LivingEntity by = body.getLastHurtByMob();
			bullied = by == bully ? bullied + 1 : 1;
			bully = by;
			if (bullied >= (skill() > 0 ? 2 : 4)) brawling = age + 80;
		}
		if (age > brawling || bully == null || bully instanceof Blaze || bully instanceof net.minecraft.world.entity.monster.Creeper) return false;
		if (!bully.isAlive() || bully.level() != level || bully.distanceTo(body) > 5 || bully.isPassenger() && bully.distanceTo(body) > 3 || !human.sees(bully) || body.isInLava()) {
			brawling = 0;
			bullied = 0;
			return false;
		}
		LivingEntity foe = bully;
		brawling = Math.max(brawling, age + 20);
		human.target = null;
		human.calm = true;
		human.chore = () -> {
			human.guards();
			human.steady();
			human.doing = "brawl";
			human.look(foe.getEyePosition());
			double far = foe.distanceTo(body);
			Vec3 away = pos.subtract(foe.position()).multiply(1, 0, 1).normalize();
			if (far > 2.9) human.dir(away.scale(-1));
			else if (far < 2.2 && human.ready() < 0.7 && human.floor(BlockPos.containing(pos.add(away.scale(1.1))).below())) human.dir(away);
			if (human.strike(foe)) last = foe;
			else if (human.ready() < 0.75) human.guard(6);
		};
		return true;
	}

	private int hexed;

	/** She throws poison from ten steps away and drinks herself well again. Straight at her with the sword, or out of her sight, but never just stand there. */
	private boolean hex() {
		if (skill() < 1 || Lane.kind(level) != Level.OVERWORLD || body.isInLava()) return false;
		var witch = nearest(net.minecraft.world.entity.monster.Witch.class, 15, 7, w -> w.getTarget() == body && human.sees(w));
		if (witch == null) {
			hexed = 0;
			return false;
		}
		if (++hexed > 400) return false;
		if (human.sailing()) human.land();
		boolean armed = pack.count(x -> x.is(ItemTags.SWORDS) || x.is(ItemTags.AXES)) > 0;
		double far = witch.distanceTo(body);
		human.target = null;
		human.calm = true;
		if (armed && body.getHealth() > (far < 5 ? 5 : 9) && far < 11 && Math.abs(witch.getY() - pos.y) < 4) {
			human.chore = () -> {
				human.guards();
				human.doing = "fight";
				human.look(witch.getEyePosition());
				if (human.strike(witch)) last = witch;
				if (witch.distanceTo(body) > 2.6) human.travel(witch.position(), 1.8);
				else human.steady();
			};
			return true;
		}
		Vec3 away = pos.subtract(witch.position()).multiply(1, 0, 1).normalize();
		Vec3 to = pos.add(away.yRot((hexed / 60 % 3 - 1) * 0.7F).scale(18));
		int x = (int) Math.floor(to.x), z = (int) Math.floor(to.z);
		human.travel(new Vec3(to.x, level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), to.z), 2);
		return true;
	}

	private int stacked;

	/** Lava that comes down from somewhere. Between four walls he would sit in it. */
	private boolean drips() {
		for (BlockPos p : BlockPos.betweenClosed(body.blockPosition().offset(-3, 0, -3), body.blockPosition().offset(3, 4, 3))) if (level.getFluidState(p).is(net.minecraft.tags.FluidTags.LAVA)) return true;
		return false;
	}

	/** The small ones come in threes. Shield up as soon as the first is on its way, and nothing burns. */
	private boolean ward() {
		if (skill() < 1 || !body.getOffhandItem().is(Items.SHIELD) || !body.onGround()) return false;
		net.minecraft.world.entity.projectile.hurtingprojectile.SmallFireball ball = null;
		double least = 18;
		for (var b : level.getEntitiesOfClass(net.minecraft.world.entity.projectile.hurtingprojectile.SmallFireball.class, body.getBoundingBox().inflate(18), b -> b.getOwner() != body)) {
			Vec3 to = body.getBoundingBox().getCenter().subtract(b.position()), v = b.getDeltaMovement();
			if (v.lengthSqr() < 0.0005 || to.length() >= least || v.normalize().dot(to.normalize()) < 0.85 && to.length() > 2 || !clear(b.position())) continue;
			least = to.length();
			ball = b;
		}
		if (ball != null) {
			if (ball.getId() != warded) {
				warded = ball.getId();
				alert = level.getRandom().nextInt(100) < new int[]{0, 60, 85, 96}[skill()];
			}
			if (!alert) return false;
			// Between two of them there is hardly time for anything else.
			from = ball.position();
			warding = age + 5;
		}
		if (age > warding || from == null) {
			siege = Math.max(0, siege - 1);
			return false;
		}
		Vec3 where = from;
		if (++siege > 50 && level.getEntitiesOfClass(Blaze.class, body.getBoundingBox().inflate(5), Blaze::isAlive).isEmpty()) {
			// They don't come closer and they don't stop either. A wall on that side, and on with it.
			BlockPos wall = human.blocks > 6 && !drips() ? parapet(where) : null;
			if (wall == null) {
				if (siege > 90) siege = 0;
				return false;
			}
			human.target = null;
			human.chore = () -> {
				human.steady();
				human.doing = "parapet";
				if (narrow()) human.crouch();
				human.look(Vec3.atCenterOf(wall));
				human.hold(new ItemStack(human.material.getBlock()));
				if (age - stacked < new int[]{9, 5, 3, 2}[skill()] || !level.getBlockState(wall).canBeReplaced()) return;
				stacked = age;
				human.place(wall, human.material);
				pack.take(x -> x.is(human.material.getBlock().asItem()), 1);
			};
			return true;
		}
		Vec3 at = from;
		human.target = null;
		human.chore = () -> {
			human.steady();
			human.doing = "ward";
			human.look(at);
			human.guard(4);
			human.guards();
		};
		return true;
	}

	private int warding, warded, siege;
	private boolean alert;
	private Vec3 from;

	private boolean clear(Vec3 from) {
		return level.clip(new net.minecraft.world.level.ClipContext(from, body.getEyePosition(), net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, body)).getType() == net.minecraft.world.phys.HitResult.Type.MISS;
	}

	/** Not much more than a bridge under his feet. */
	private boolean narrow() {
		int solid = 0;
		for (BlockPos p : BlockPos.betweenClosed(body.blockPosition().offset(-1, -1, -1), body.blockPosition().offset(1, -1, 1))) if (human.floor(p)) solid++;
		return solid < 7;
	}

	/** The next stone that is missing between him and that. */
	private BlockPos parapet(Vec3 from) {
		Vec3 d = from.subtract(pos).multiply(1, 0, 1);
		if (d.length() < 0.5) return null;
		d = d.normalize();
		BlockPos feet = body.blockPosition();
		List<Direction> sides = new ArrayList<>();
		if (Math.abs(d.x) > 0.4) sides.add(d.x > 0 ? Direction.EAST : Direction.WEST);
		if (Math.abs(d.z) > 0.4) sides.add(d.z > 0 ? Direction.SOUTH : Direction.NORTH);
		if (Math.abs(d.z) > Math.abs(d.x)) java.util.Collections.reverse(sides);
		for (Direction s : sides) for (int y = -1; y < 2; y++) {
			BlockPos p = feet.relative(s).above(y);
			if (!level.getBlockState(p).canBeReplaced() || new AABB(p).intersects(body.getBoundingBox())) continue;
			return p;
		}
		// And something in his back that holds him, whatever comes.
		for (Direction s : new Direction[]{sides.get(0).getOpposite(), sides.get(0).getClockWise(), sides.get(0).getCounterClockWise()}) for (int y = -1; y < 1; y++) {
			BlockPos p = feet.relative(s).above(y);
			if (level.getBlockState(p).canBeReplaced() && !new AABB(p).intersects(body.getBoundingBox())) return p;
		}
		return null;
	}

	/** Something hot is about to come his way: shield up until it is over. */
	private void fire() {
		if (!body.getOffhandItem().is(Items.SHIELD)) return;
		double far = new double[]{3.5, 5, 8, 11}[skill()], least = 1e9;
		net.minecraft.world.entity.projectile.Projectile ball = null;
		for (var p : level.getEntitiesOfClass(net.minecraft.world.entity.projectile.Projectile.class, body.getBoundingBox().inflate(far), p -> p.getOwner() != body && !(p instanceof net.minecraft.world.entity.projectile.throwableitemprojectile.ThrowableItemProjectile))) {
			Vec3 to = body.getEyePosition().subtract(p.position()), v = p.getDeltaMovement();
			if (v.lengthSqr() < 0.005 || v.normalize().dot(to.normalize()) < 0.8 || to.length() >= least) continue;
			least = to.length();
			ball = p;
		}
		if (ball != null) {
			shot = ball.position();
			shield = 5;
		}
		if (shield <= 0) return;
		shield--;
		Vec3 at = shot;
		human.target = null;
		human.chore = () -> {
			human.steady();
			human.doing = "guard";
			human.crouch();
			human.look(at);
			human.guard(4);
			human.guards();
		};
	}

	private int shield;
	private Vec3 shot;

	/** Somebody is after him. Whoever stops for that loses time, but whoever does not may lose more. */
	private boolean bothered() {
		if (foe == null) return false;
		double far = foe.distanceTo(body);
		boolean hurt = body.getLastHurtByMob() == foe && body.tickCount - body.getLastHurtByMobTimestamp() < 60;
		if (through && far > 3) return false;
		prey = foe;
		double odds = chances();
		prey = null;
		if (engaged > 0 && far > (odds > 1 ? 16 : 9)) engaged = 0;
		// Nobody lets a friend fight alone.
		if (odds > 0.8 && far < 16 && human.sees(foe)) for (Agent a : crew.mates()) if (a != this && a.in() && a.engaged > 0 && a.level == level && a.pos.distanceTo(foe.position()) < 9) engaged = 50;
		if (hurt && far < 12 || far < 5 && human.sees(foe) && odds > 0.8) engaged = 50;
		if (engaged == 0) return false;
		if (odds < 0.45 && far < 16 && body.getHealth() < 12) {
			Vec3 off = pos.subtract(foe.position()).multiply(1, 0, 1), to = pos.add((off.lengthSqr() < 0.1 ? new Vec3(1, 0, 0) : off.normalize()).scale(20));
			human.chore = () -> human.travel(to, 3);
			return true;
		}
		human.target = foe;
		return true;
	}

	Survivor.Task task(String name, int most, java.util.function.BooleanSupplier tick) {
		Survivor.Task t = new Survivor.Task(name) {
			@Override
			boolean tick() {
				return tick.getAsBoolean();
			}
		};
		t.most = most;
		return t;
	}

	// ------------------------------------------------------------------ the others who run

	/** What one of them has found, all of them know. */
	private void confer() {
		for (Agent a : crew.mates()) if (a != this && a instanceof Runner r) {
			r.gates.forEach((world, all) -> {
				List<Vec3> own = gates.computeIfAbsent(world, k -> new ArrayList<>());
				for (Vec3 g : all) if (own.stream().noneMatch(o -> o.distanceTo(g) < 8)) {
					own.addFirst(g);
					log("hears of a portal at " + BlockPos.containing(g).toShortString());
				}
			});
			r.places.forEach(places::putIfAbsent);
			if (hole == null && r.hole != null) {
				hole = r.hole;
				log("hears that the end is open");
			}
			if (target == null && r.target != null && throwsMade.isEmpty()) {
				target = r.target;
				log("hears where the stronghold is");
			}
		}
	}

	/** One of them pours the portal, or null when he is that one, or when it takes too long. */
	Runner smith() {
		if (age - begun > 20 * 60 * 9) return null;
		Runner first = null;
		for (Agent a : crew.mates()) if (a instanceof Runner r && r.body != null && r.level == level && Lane.kind(level) == Level.OVERWORLD && (first == null || r.leads && !first.leads)) first = r;
		return first == this ? null : first;
	}

	/** That one takes for ever. From now on he does it himself. */
	private void lead() {
		for (Agent a : crew.mates()) if (a instanceof Runner r) r.leads = r == this;
		log("takes over");
	}

	private boolean leads;

	/** Everybody brings his part of the eyes, and one more in case something goes wrong. */
	int part() {
		int n = crew.mates().size();
		return lacking || n < 2 ? goal : (goal + n - 1) / n + 1;
	}

	@Override
	boolean calmly() {
		return super.calmly() && engaged == 0 && human.target == null && !through && Lane.kind(level) != Level.END && !(survivor.task() instanceof Nook) && !(survivor.task() instanceof Dinghy) && !(survivor.task() instanceof Frame) && !state().equals("golem");
	}

	@Override
	boolean done() {
		return splits.containsKey("iron");
	}

	int tried(String what) {
		return tries.merge(what, 1, Integer::sum);
	}

	// ------------------------------------------------------------------ what next

	/** What has to be done before he can go on with something. */
	private Survivor.Task detour;
	private BlockPos well;

	/** On fire and nothing in the bucket: into the next water. It burns for fifteen seconds otherwise, and that is fifteen of his twenty hearts. */
	private BlockPos splash;
	private int soaked;

	/** The bucket over his own feet, and back into it once the fire is out. */
	private boolean douse() {
		if (splash != null) {
			human.look(Vec3.atBottomCenterOf(splash));
			human.steady();
			if (++soaked < 8 || body.isOnFire() && soaked < 30) return true;
			if (level.getBlockState(splash).is(Blocks.WATER) && level.getFluidState(splash).isSource() && has(Items.BUCKET) > 0) {
				level.removeBlock(splash, false);
				human.noise(splash, SoundEvents.BUCKET_FILL, 1, 1);
				human.swing();
				pack.take(s -> s.is(Items.BUCKET), 1);
				gain(new ItemStack(Items.WATER_BUCKET));
			}
			splash = null;
			return true;
		}
		BlockPos at = body.blockPosition();
		if (!body.isOnFire() || body.getRemainingFireTicks() < 30 || body.isInLava() || body.isInWater() || human.bucket || !body.onGround() || has(Items.WATER_BUCKET) == 0 || Lane.kind(level) == Level.NETHER || !level.getBlockState(at).canBeReplaced()) {
			soaked = 0;
			return false;
		}
		human.spit();
		human.steady();
		human.look(Vec3.atBottomCenterOf(at));
		human.hold(new ItemStack(Items.WATER_BUCKET));
		if (++soaked < 5) return true;
		soaked = 0;
		splash = at;
		level.setBlock(at, Blocks.WATER.defaultBlockState(), 3);
		human.noise(at, SoundEvents.BUCKET_EMPTY, 1, 1);
		human.swing();
		pack.take(s -> s.is(Items.WATER_BUCKET), 1);
		gain(new ItemStack(Items.BUCKET));
		return true;
	}

	private boolean quench() {
		if (!body.isOnFire() || body.getRemainingFireTicks() < 50 || human.bucket || body.isInLava() || Lane.kind(level) == Level.NETHER) {
			well = null;
			return false;
		}
		if (well == null || age % 10 == 0) {
			well = null;
			double least = 1e9;
			for (BlockPos p : BlockPos.betweenClosed(body.blockPosition().offset(-15, -5, -15), body.blockPosition().offset(15, 4, 15))) {
				if (!level.getFluidState(p).is(net.minecraft.tags.FluidTags.WATER) || !level.getBlockState(p).canBeReplaced()) continue;
				double d = Math.sqrt(p.distSqr(body.blockPosition())) + Math.abs(p.getY() - pos.y);
				if (d >= least) continue;
				least = d;
				well = p.immutable();
			}
		}
		if (well == null) return false;
		human.spit();
		human.travel(Vec3.atBottomCenterOf(well), 0.4);
		return true;
	}

	/** The portal he has built and not been through yet. */
	private Vec3 built;
	/** Since when he packs his bag. */
	private int packing = -1;

	private Survivor.Task quest() {
		through = false;
		if (!modest && quick()) goal = genes.of(Gene.PEARLS);
		modest = true;
		if (detour != null) {
			Survivor.Task d = detour;
			detour = null;
			return d;
		}
		Survivor.Task t = survivor.loot(Lane.kind(level) == Level.NETHER ? 12 : 8);
		if (t != null) return t;
		if (grave != null && grave.dimension() == Level.NETHER && picks() > 30 && survivor.blocks() > 11 && Lane.kind(level) == Level.OVERWORLD && age - buried < 20 * 200 && (survivor.meals() > 3 || age - buried > 20 * 100) && gates.containsKey(Level.OVERWORLD) && tried("back" + buried) < 12) return portal();
		if (grave != null) {
			t = grave();
			if (t != null) return t;
		}
		if (Lane.kind(level) == Level.END) return end();
		if (Lane.kind(level) == Level.NETHER) return nether();
		return overworld();
	}

	private Survivor.Task grave() {
		BlockPos at = grave.pos();
		if (age - buried > 20 * 290 || grave.dimension() == Level.NETHER && at.getY() < 44) grave = null;
		if (grave == null || grave.dimension() != Lane.kind(level)) return null;
		// Nobody digs down there with his bare hands.
		if (picks() < 20 && at.getY() < pos.y - 4) return null;
		grave = null;
		if (!at.closerThan(body.blockPosition(), 400)) return null;
		return survivor.walk("grave", Vec3.atBottomCenterOf(at), 2, 20 * 200);
	}

	private int powder() {
		return has(Items.BLAZE_POWDER) + has(Items.BLAZE_ROD) * 2;
	}

	/** How much of that part of the way he has behind him, 0 to 1. */
	float reach(Leg leg) {
		return switch (leg) {
			case IRON -> splits.containsKey("tools") ? 0.4F : 0;
			case PORTAL -> splits.containsKey("portal") ? 0.7F : 0;
			case NETHER -> (splits.containsKey("fortress") ? 0.1F : 0) + 0.45F * Math.min(1, splits.containsKey("rods") ? 1 : powder() / (2F * genes.of(Gene.RODS))) + 0.45F * Math.min(1, (has(Items.ENDER_PEARL) + has(Items.ENDER_EYE)) / (float) genes.of(Gene.PEARLS));
			case SEARCH -> splits.containsKey("room") ? 0.8F : 0;
			case DRAGON -> level.getEntitiesOfClass(net.minecraft.world.entity.boss.enderdragon.EnderDragon.class, new AABB(-200, 0, -200, 200, 256, 200)).stream().findFirst().map(d -> 1 - d.getHealth() / d.getMaxHealth()).orElse(0F);
		};
	}

	/** Eyes he has or could make right now. */
	private int eyes() {
		return has(Items.ENDER_EYE) + Math.min(powder(), has(Items.ENDER_PEARL));
	}

	/** The same on both sides of the portal, or he walks back and forth for ever. */
	private boolean enough() {
		if (hole != null && Lane.kind(level) == Level.NETHER) return true;
		// One is gone after the first look, and with one too few he stands in front of a dead gate. So never less than that, however late it is.
		int goal = lacking ? part() : Math.min(part(), genes.of(Gene.RODS) * 2);
		return eyes() >= goal || has(Items.ENDER_EYE) == 0 && has(Items.ENDER_PEARL) >= goal && powder() >= goal - 1;
	}

	private boolean stocked() {
		return enough() || !throwsMade.isEmpty() && eyes() > 0 || target != null && eyes() > 0;
	}

	/** The good ones leave out whatever they can do without: no iron pickaxe, no armour, no full larder. */
	private boolean quick() {
		return genes.yes(Gene.HURRY);
	}

	private boolean fit() {
		return survivor.blocks() > 20 && survivor.meals() > (tried("thin") > 16 ? 2 : quick() ? 5 : 6);
	}

	private int bargain;
	private double meadow = -1;

	/** Nothing to eat in sight. Always on in the same direction until there is, hungry in the nether is worse than a minute late. */
	private Survivor.Task graze() {
		var r = level.getRandom();
		if (meadow < 0) meadow = r.nextDouble() * Math.PI * 2;
		double least = 1e9, turn = meadow;
		Vec3 to = pos.add(Math.sin(meadow) * 48, 0, Math.cos(meadow) * 48);
		for (int i = 0; i < 12; i++) {
			double a = meadow + (i == 0 ? 0 : (r.nextDouble() - 0.5) * (i < 7 ? 1.6 : 6.28));
			int x = (int) Math.floor(pos.x + Math.sin(a) * 48), z = (int) Math.floor(pos.z + Math.cos(a) * 48);
			if (!level.hasChunk(x >> 4, z >> 4)) continue;
			int y = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
			double cost = Math.abs(y - pos.y) + (level.getFluidState(new BlockPos(x, y - 1, z)).isEmpty() ? 0 : 60) + i * 2;
			if (cost >= least) continue;
			least = cost;
			turn = a;
			to = new Vec3(x + 0.5, y, z + 0.5);
		}
		meadow = (turn + Math.PI * 4) % (Math.PI * 2);
		return trek("food", to, 6, 400);
	}

	/** Where he has come into the world. */
	private Haven cradle;

	private Survivor.Task overworld() {
		if (cradle == null) cradle = new Haven(level, pos);
		if (splits.containsKey("room")) {
			Survivor.Task r = room();
			if (r != null) return r;
			// He has been there already. Whatever has called him away, now he goes back and not out into the daylight.
			if (hall != null && (hole != null || has(Items.ENDER_EYE) > 0) && hall.closerThan(body.blockPosition(), 160) && tried("hall") < 12) return trek("room", Vec3.atBottomCenterOf(hall.above()), 4, 20 * 60 * 3);
		}
		if (stocked()) return stronghold();
		if (splits.containsKey("portal") && !splits.containsKey("rods") && picks() < 280 && !stuck() && tried("tooling") < 12) {
			Survivor.Task pick = spare(400);
			if (pick != null) return pick;
		}
		if (packing < 0 && splits.containsKey("portal") && !stuck()) packing = age;
		// Every minute up here is a minute lost, there are pigs on the other side as well.
		if (splits.containsKey("portal") && (!splits.containsKey("rods") || survivor.meals() < 4) && !stuck() && (built == null || built.distanceTo(pos) < (survivor.meals() < 8 ? 220 : 90)) && age - packing < (survivor.meals() > 9 ? 1600 : survivor.meals() > 5 ? 2600 : 4400) || survivor.baked != null && splits.containsKey("portal") && age - packing < 3600) {
			// The last chance to pack something to eat.
			// An hour over there takes about sixteen of them. What grazes right beside the portal is never left standing.
			int pack = Math.max(16, genes.of(Gene.MEALS));
			if (survivor.meals() < pack && tried("larder") < 60) {
				Survivor.Task meat = survivor.bread(pack + 2);
				if (meat == null) meat = survivor.food(pack);
				if (meat != null) return meat;
				// Without food nothing heals over there, and then the hunt for pearls takes twice as long.
				if (survivor.meals() < 10 && tried("shops") < (survivor.meals() < 4 ? 22 : survivor.meals() < 7 ? 14 : 5)) return graze();
			}
			// Roasted it is worth almost three times as much, and with a few furnaces side by side it takes no time.
			Survivor.Task roast = tried("roast") < 60 ? survivor.roast() : null;
			if (roast != null && roast != Survivor.NONE) return roast == Survivor.WAIT ? survivor.linger() : roast;
		}
		if (hole == null && splits.containsKey("portal") && picks() > 30 && fit() && tried("in") < 30) {
			BlockPos gate = gate();
			if (gate != null) return enter(gate);
		}
		Survivor s = survivor;
		Survivor.Task t;
		if (stuck()) return up();
		for (Object[] w : new Object[][]{{Survivor.WOOD_PICK, 1}, {Survivor.STONE_PICK, 1}, {Survivor.STONE_AXE, 1}, {Survivor.STONE_SHOVEL, 1}}) {
			if (quick() && w[0] == Survivor.STONE_SHOVEL) continue;
			// One trip down for both of them, not one each.
			if (quick() && w[0] == Survivor.STONE_PICK && pack.count(Survivor.STONE_PICK.is()) == 0 && pack.count(Survivor.WOOD_PICK.is()) > 0 && pack.count(Survivor.COBBLE.is()) < 6 && tried("heap6") < 3) {
				t = s.mine("cobble", Survivor.COBBLE, 6);
				if (t != Survivor.NONE) return t;
			}
			t = s.obtain((Survivor.Thing) w[0], (int) w[1]);
			if (t == Survivor.NONE) return s.search(false);
			if (t != null) return t;
		}
		if (quick() && !splits.containsKey("tools") && tried("heap20") < 3 && pack.count(Survivor.COBBLE.is()) < 20) {
			// Now that he stands in the rock with a good pickaxe: the oven, the spare ones and something to build with, all in one go.
			t = s.mine("cobble", Survivor.COBBLE, 24);
			if (t != Survivor.NONE) return t;
		}
		split("tools");
		if (quick() && !splits.containsKey("iron")) {
			// The one in the village carries all the iron he needs, so nothing else comes before that.
			if (s.blocks() < 9 && tried("bricks") < 4) {
				t = s.mine("cobble", Survivor.COBBLE, pack.count(Survivor.COBBLE.is()) + 12 - s.blocks());
				if (t != Survivor.NONE) {
					// Earth does it as well.
					Survivor.Task digs = t;
					return task("cobble", 900, () -> s.blocks() > 11 || digs.tick());
				}
			}
			t = village();
			if (t == null) t = golem();
			if (t != null) return t;
		}
		if (!boats() && tried("boat") < 5) {
			t = s.obtain(Survivor.BOAT, 1);
			if (t != null && t != Survivor.NONE) return t;
		}
		if (body.getHealth() < 11 && s.meals() == 0) {
			t = s.food(2);
			if (t != null) return t;
			if (tried("hungry") < 12) return s.search(false);
		}
		t = spare(120);
		if (t != null) return t;
		// The good ones get theirs while they dig down to the lava.
		if (s.blocks() < (quick() ? 5 : stones() / 2)) {
			t = s.mine("cobble", Survivor.COBBLE, pack.count(Survivor.COBBLE.is()) + (quick() ? 8 : 16));
			if (t != Survivor.NONE) return t;
		}
		// What the iron is for comes first. Everything else he picks up when he walks past it.
		boolean dash = quick() && !splits.containsKey("iron") && has(Items.IRON_INGOT) + 3 * pack.count(Survivor.BUCKET.is()) >= 3;
		t = quick() && s.meals() > 1 ? null : s.food(quick() ? 3 : meals());
		if (t != null) return t;
		t = village();
		if (t != null) return t;
		if (dash && pack.count(Survivor.BUCKET.is()) == 0) return s.obtain(Survivor.BUCKET, 1);
		if (dash && has(Items.IRON_INGOT) > 0 && pack.count(Survivor.LIGHTER.is()) == 0 && has(Items.FLINT) > 0 && tried("strike") < 4) {
			t = s.obtain(Survivor.LIGHTER, 1);
			if (t != null && t != Survivor.NONE) return t;
		}
		if (!splits.containsKey("iron")) {
			t = golem();
			if (t != null) return t;
		}
		if (skill() == 1 || skill() == 2 && s.meals() < 6) {
			// Those with a stopwatch have no time for a chat.
			t = s.deal();
			if (t != null) return t;
		}
		if (!splits.containsKey("iron") && age - begun < 20 * 60 * 6 + (bargain > 0 ? 1200 : 0) && (!quick() || bargain > 0 || bedCount() > 3)) {
			// The bow takes a minute and a half, but without one he climbs around on those towers for five. What he has begun he finishes.
			t = !genes.yes(Gene.BOW) || quick() && (bargain == 0 && !s.fletcher() || bargain > 0 && age - bargain > (s.taught() ? 2800 : 1500)) ? null : s.archer(ARROWS);
			if (t != null) {
				if (bargain == 0) bargain = age;
				return t;
			}
			if (has(Items.BOW) > 0) split("bow");
		}
		if (bedCount() < genes.of(Gene.BEDS) && (quick() ? age - begun < 20 * 60 * 6 && tried("linen") < 34 : age - begun < 20 * 60 * 7 || hole != null && tried("linen") < 30)) {
			t = s.bread(quick() ? 24 : 16);
			if (t != null) return t;
			t = s.grab(quick() && bedCount() > 2 ? 30 : 42);
			if (t != null) return t;
			if (quick()) t = null;
			else if (pack.count(x -> x.is(ItemTags.WOOL)) >= 3 || s.sheep(20) != null) {
				t = s.beds(genes.of(Gene.BEDS));
				if (t != null && t != Survivor.NONE && t != Survivor.WAIT) return t;
			}
		}
		if (!splits.containsKey("iron") && age - begun < 20 * 60 * 6 + (bargain > 0 ? 1200 : 0) && quick() && bargain == 0) {
			// The bow takes a minute and a half, but without one he climbs around on those towers for five. What he has begun he finishes.
			t = !genes.yes(Gene.BOW) || quick() && (bargain == 0 && !s.fletcher() || bargain > 0 && age - bargain > (s.taught() ? 2800 : 1500)) ? null : s.archer(ARROWS);
			if (t != null) {
				if (bargain == 0) bargain = age;
				return t;
			}
			if (has(Items.BOW) > 0) split("bow");
		}
		// Down there grow no trees.
		if (pack.count(Survivor.LOG.is()) * 4 + pack.count(Survivor.PLANK.is()) < 20 && pack.count(Survivor.IRON_PICK.is()) == 0) {
			t = s.mine("wood", Survivor.LOG, 6);
			if (t != Survivor.NONE) return t;
		}
		if (quick() && !splits.containsKey("iron")) {
			// Everything there is only up here, before he goes down. Afterwards it is straight on to the lava.
			t = supplies();
			if (t != null) return t;
		}
		boolean again = gates.containsKey(Level.OVERWORLD) && gates.get(Level.OVERWORLD).stream().anyMatch(g -> g.distanceTo(pos) < 700 && tries.getOrDefault("gate" + BlockPos.containing(g), 0) < 4);
		// Everything made of iron out of one furnace: pickaxe, two buckets, lighter, sword, shield.
		int need = 0;
		// Nobody with a stopwatch digs for flint. Some lava and a few boards burn as well.
		if (quick() && has(Items.FLINT) == 0) plain = true;
		boolean shield = body.getOffhandItem().is(Items.SHIELD) || pack.count(Survivor.SHIELD.is()) > 0;
		int buckets = pack.count(Survivor.BUCKET.is());
		boolean pickaxe = !quick() && pack.count(Survivor.IRON_PICK.is()) == 0, sword = !again && pack.count(Survivor.IRON_SWORD.is()) == 0;
		if (pickaxe) need += 3;
		// The others leave bucket, lighter and lava to one of them.
		boolean helps = !again && smith() != null;
		if (helps) again = true;
		// The good ones manage with one: the water waits inside the frame while he fetches the lava.
		int want = again || quick() ? 1 : 2;
		if (buckets < want) need += 3 * (want - buckets);
		if (pack.count(Survivor.LIGHTER.is()) == 0 && !plain && !again) need++;
		// Without a shield the blazes win.
		if (!shield) need++;
		if (!shield && quick() && need == 0 && has(Items.IRON_INGOT) > 0 && tried("guard") < 6) {
			t = s.obtain(Survivor.SHIELD, 1);
			if (t != null && t != Survivor.NONE) return t;
		}
		// With an axe he only gets one hit in for every two of a sword, and that is too slow for blazes.
		if (sword) need += 2;
		boolean bare = genes.of(Gene.MAIL) > 0 && wears(EquipmentSlot.CHEST) < 5 && has(Items.IRON_CHESTPLATE) == 0 && !splits.containsKey("armour");
		if (need > 0) {
			int iron = has(Items.IRON_INGOT);
			if (bare) need += 8;
			if (pickaxe && iron >= 3) return s.obtain(Survivor.IRON_PICK, 1);
			if (buckets < want && iron >= 3) return s.obtain(Survivor.BUCKET, buckets + 1);
			if (!shield && iron >= 1) return s.obtain(Survivor.SHIELD, 1);
			if (pack.count(Survivor.LIGHTER.is()) == 0 && !again && iron >= 1) {
				t = s.obtain(Survivor.LIGHTER, 1);
				if (t != null && t != Survivor.NONE) return t;
				// No gravel anywhere. Lava and a few boards do it as well.
				if (!plain) log("no flint");
				plain = true;
			}
			if (sword && iron >= 2) return s.obtain(Survivor.IRON_SWORD, 1);
			// One trip, one fire, and he stays beside it.
			if (s.baked != null) {
				t = s.collect();
				if (t == Survivor.WAIT && s.oven != null && s.oven.closerThan(body.blockPosition(), 24)) {
					// Nobody stares into the fire while there is something else to do right beside it.
					if (s.blocks() < stones()) {
						Survivor.Task more = s.mine("cobble", Survivor.COBBLE, pack.count(Survivor.COBBLE.is()) + 12);
						if (more != Survivor.NONE) return more;
					}
					Survivor.Task meat = s.meals() < 9 && tried("side") < 10 ? s.food(11) : null;
					if (meat != null) return meat;
				}
				if (t != Survivor.NONE) return t == Survivor.WAIT ? s.linger() : t;
			}
			int raw = pack.count(Survivor.RAW_IRON.is());
			if (raw + iron < need) {
				t = s.obtain(Survivor.RAW_IRON, need - iron);
				if (t != Survivor.NONE) return t;
				if (raw + iron < (bare ? need - 8 : need)) {
					// A few boards and some lava light a portal as well.
					if (need - (bare ? 8 : 0) == 1 && (shield || quick())) plain = true;
					return s.search(true);
				}
				if (raw == 0) {
					split("armour");
					return s.search(false);
				}
			}
			t = s.smelt(Survivor.RAW_IRON.is(), Items.IRON_INGOT, "iron");
			return t == null || t == Survivor.NONE ? s.search(false) : t;
		}
		split("iron");
		// Whoever goes to the blazes in his shirt comes back without it. But nobody turns over the whole mountain for that.
		var set = java.util.Arrays.copyOf(MAIL, genes.of(Gene.MAIL));
		boolean dressed = true;
		for (int i = 0; i < set.length; i++) dressed &= wears(ARMOR.get(i)) > 0;
		Survivor.Task mail = dressed || again ? null : has(Items.IRON_INGOT) >= 7 || pack.count(Survivor.RAW_IRON.is()) > 0 || tried("mail") < 8 + 5 * set.length && s.mine("iron", Survivor.RAW_IRON, 1) != Survivor.NONE ? s.armor(set, Survivor.IRON, 1) : null;
		if (mail != null && mail != Survivor.NONE) return mail == Survivor.WAIT ? s.linger() : mail;
		split("armour");
		t = arms(180);
		if (t != null) return t;
		t = s.cook();
		if (t != null && t != Survivor.WAIT && t != Survivor.NONE) return t;
		if (has(Items.WATER_BUCKET) == 0 && (!again || tried("wet") < 6)) {
			// Water only goes into an empty one.
			if (has(Items.BUCKET) == 0) {
				if (has(Items.LAVA_BUCKET) > 0) return tip();
				t = s.obtain(Survivor.BUCKET, 1);
				if (t != null) return t == Survivor.NONE ? s.search(true) : t == Survivor.WAIT ? s.linger() : t;
			}
			t = s.water();
			if (t != null) return t;
			// Nothing in sight, but he knows where he has got some before.
			if (spring != null && pos.subtract(spring).horizontalDistance() > 20 && tried("spring") < 4) return over("water", spring.x, spring.z, 6);
			return s.search(false);
		}
		if (spring == null) spring = pos;
		if (s.blocks() < (quick() ? 6 : stones())) {
			t = s.mine("cobble", Survivor.COBBLE, pack.count(Survivor.COBBLE.is()) + (quick() ? 8 : 24));
			if (t != Survivor.NONE) return t;
		}
		// Whoever runs out of food over there stays there.
		int full = quick() ? 7 : 14;
		if (s.meals() < full && tried("fill") < 20) {
			t = s.bread(full + 2);
			if (t == null) t = s.food(full + 2);
			if (t != null) return t;
			// Nothing to eat anywhere near. A look around, but not a walk over ten hills, and never past a lake of lava.
			if (!quick() || tried("roam") < 5 && lava(12) == null) return s.search(false);
		}
		t = spare(quick() ? 170 : 360);
		if (t != null) return t;
		// Where there are no trees he still needs handles.
		if (pack.count(Survivor.LOG.is()) * 4 + pack.count(Survivor.PLANK.is()) < 8 && !quick() && tried("handles") < 8) {
			t = s.mine("wood", Survivor.LOG, 3);
			return t != Survivor.NONE ? t : s.search(false);
		}
		if (hole != null) return stronghold();
		// The best thing there is against endermen. Over there no tree makes one.
		int fleet = Math.min(3, skill() + 1);
		if (pack.count(s2 -> s2.is(ItemTags.BOATS)) < fleet && !quick() && tried("fleet") < 6) {
			t = s.obtain(Survivor.BOAT, fleet);
			if (t != null && t != Survivor.NONE) return t;
		}
		if (skill() > 2 && !spent && pack.count(Survivor.DIAMOND_PICK.is()) + has(Items.OBSIDIAN) / 6 + has(Items.DIAMOND) / 3 > 0) {
			t = obsidian();
			if (t != null) return t;
		}
		Runner smith = gates.containsKey(Level.OVERWORLD) ? null : smith();
		if (smith != null && tried("company") > (skill() > 1 ? 7 : 14)) {
			lead();
			smith = null;
			// Now he needs the other bucket and a light as well.
			return s.search(true);
		}
		if (smith != null) {
			// Has everything he needs. Off to the one with the lava.
			if (smith.pos.distanceTo(pos) > 30) return trek("company", smith.pos, 14, 200);
			t = s.bread(12);
			if (t == null) t = s.food(12);
			if (t == null) t = s.grab(24);
			if (t != null && t != Survivor.NONE) return t;
			Runner with = smith;
			int[] n = {0};
			return task("company", 200, () -> {
				Vec3 off = pos.subtract(with.pos).multiply(1, 0, 1);
				// Not in his way: he builds something as big as a barn door there.
				if (with.pos.distanceTo(pos) > 17) human.travel(with.pos, 13);
				else if (off.length() < 9 && human.lost < 40) human.travel(with.pos.add((off.lengthSqr() < 0.1 ? new Vec3(1, 0, 0) : off.normalize()).yRot(number % 2 == 0 ? 0.4F : -0.4F).scale(13)), 2.5);
				else if (!human.snack()) human.steady();
				return ++n[0] > 160 || gates.containsKey(Level.OVERWORLD);
			});
		}
		return portal();
	}

	/** Wood, two boats, pickaxes and a bite to eat, as long as there are trees and cows around him. */
	private Survivor.Task supplies() {
		Survivor s = survivor;
		int boats = pack.count(x -> x.is(ItemTags.BOATS)), wood = pack.count(Survivor.LOG.is()) * 4 + pack.count(Survivor.PLANK.is());
		int fleet = 2, least = Math.max(0, fleet - boats) * 5 + 10;
		if (wood < least && tried("timber") < 6) {
			Survivor.Task t = s.mine("wood", Survivor.LOG, pack.count(Survivor.LOG.is()) + (least - wood + 3) / 4);
			if (t != Survivor.NONE) return t;
		}
		if (boats < fleet && wood >= 10 && tried("fleet") < 6) {
			Survivor.Task t = s.obtain(Survivor.BOAT, fleet);
			if (t != null && t != Survivor.NONE) return t;
		}
		if (picks() < 260 && tried("supply") < 6) {
			Survivor.Task t = spare(260);
			if (t != null) return t;
		}
		if (s.meals() < 6 && tried("lunch") < 8) {
			Survivor.Task t = s.bread(8);
			if (t == null) t = s.food(6);
			if (t != null && t != Survivor.NONE) return t;
		}
		return null;
	}

	/** He guards the village and is made of iron. From three blocks up he cannot do anything about it. */
	private int flock;

	private Survivor.Task golem() {
		if (skill() < 1 || age < noGolem || has(Items.IRON_INGOT) + 3 * pack.count(Survivor.BUCKET.is()) >= (quick() ? 4 : 7) || body.getHealth() < 10 || survivor.blocks() < 8 || tried("golem") > 12) return null;
		var g = nearest(net.minecraft.world.entity.animal.golem.IronGolem.class, 48, 14, x -> !x.isInWater() && (!shun.containsKey(x.getId()) || shun.get(x.getId()) < age));
		if (g == null) {
			tries.merge("golem", -1, Integer::sum);
			noGolem = age + 100;
			var all = level.getEntitiesOfClass(net.minecraft.world.entity.animal.golem.IronGolem.class, body.getBoundingBox().inflate(120, 60, 120));
			if (!all.isEmpty() && all.size() != flock) log("golems " + all.stream().map(x -> x.blockPosition().toShortString() + " " + x.isInWater()).toList());
			flock = all.size();
			return null;
		}
		log("golem " + (int) g.distanceTo(body) + " after " + (age - begun));
		Survivor.Task t = new Survivor.Task("golem") {
			private int off, climbs, falls, idle;
			private float worn = 1e9F;
			/** Where his feet belong while he is up there. */
			private Vec3 top;

			@Override
			boolean tick() {
				if (!g.isAlive() || g.isRemoved()) {
					log("golem down after " + age);
					Survivor.Task drops = survivor.loot(10);
					if (drops != null) survivor.order(drops);
					return true;
				}
				if (g.distanceTo(body) > 60 || body.isInWater() && g.isInWater() || falls > 5) return true;
				boolean angry = g.getTarget() == body;
				double flat = g.position().subtract(pos).horizontalDistance();
				if (top == null) {
					// Whoever is down there while he is angry gets thrown through the air. A few steps back first.
					if (angry && flat < 6 && g.getY() > pos.y - 2) {
						Vec3 off = pos.subtract(g.position()).multiply(1, 0, 1).normalize();
						Vec3 to = pos.add(off.scale(9));
						human.travel(new Vec3(to.x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) Math.floor(to.x), (int) Math.floor(to.z)), to.z), 1);
						return ++climbs > 200;
					}
					if (flat > (angry ? 14 : 2.4)) {
						human.travel(g.position(), 2);
						return human.lost > 120;
					}
					if (!body.onGround()) return false;
					BlockPos me = body.blockPosition();
					for (int y = 2; y < 7; y++) if (!level.getBlockState(me.above(y)).isAir()) {
						human.travel(g.position(), 1.2);
						return ++climbs > 200;
					}
					if (pos.y - g.getY() > 5.2) {
						human.travel(g.position(), 1);
						return ++climbs > 200;
					}
					top = new Vec3(me.getX() + 0.5, Math.max(me.getY(), g.getBlockY() + 3), me.getZ() + 0.5);
					climbs = 0;
				}
				// He walks around on hills as well. Always three above him.
				if (flat < 5 && g.onGround() && g.getBlockY() + 3 > top.y) top = new Vec3(top.x, g.getBlockY() + 3, top.z);
				Vec3 mid = top.subtract(pos).multiply(1, 0, 1);
				if (pos.y < top.y - 0.2 || !body.onGround()) {
					if (mid.length() > 1.6 || ++climbs > 90) {
						falls++;
						top = null;
						return false;
					}
					// Hop, stone, hop, stone.
					human.steady();
					if (mid.length() > 0.12) human.dir(mid.scale(0.6));
					if (pos.y > top.y + 0.2) return false;
					BlockPos under = body.blockPosition().below();
					human.look(Vec3.atCenterOf(under));
					human.hold(new ItemStack(human.material.getBlock()));
					if (body.onGround()) {
						if (pos.y < top.y - 0.2) human.hop();
					} else if (level.getBlockState(under).canBeReplaced() && human.floor(under.below()) && !new AABB(under).intersects(body.getBoundingBox())) {
						human.place(under, human.material);
						pack.take(x -> x.is(human.material.getBlock().asItem()), 1);
					}
					return false;
				}
				climbs = 0;
				human.steady();
				human.sneak = true;
				// Over the edge as far as the shift key lets him, or his own tower is in the way.
				if (flat > 0.9) mid = mid.add(g.position().subtract(top).multiply(1, 0, 1).normalize().scale(0.72));
				if (mid.length() > 0.12) human.dir(mid.scale(0.6));
				if (g.getHealth() < worn) {
					worn = g.getHealth();
					idle = 0;
				} else if (++idle > 400) {
					// He stands somewhere down there and does not come any closer.
					log("golem does not come");
					missed();
					return true;
				}
				if (Runner.this.age % 40 == 0) log(String.format("giant %.1f away %.1f below %.1f hp %s feet %.1f", flat, pos.y - g.getY(), g.getHealth(), angry, top.y - pos.y));
				if (human.snack()) return false;
				if (flat < 3.4 && pos.y - g.getY() > 2.9 && human.strike(g, false)) off = 0;
				else if (++off > (!angry ? 40 : flat < 3.4 ? 55 : 160)) {
					// Something is in the way up here, a wall or a tree. Another tower, over there.
					off = 0;
					top = null;
				}
				return false;
			}

			@Override
			void missed() {
				shun.put(g.getId(), Runner.this.age + 2400);
			}
		};
		t.most = 1500;
		return t;
	}

	private int noGolem;

	/** A sword before the last one breaks. Bare hands kill nobody. @return null when what he has is good for that many hits */
	private Survivor.Task arms(int least) {
		int left = 0;
		for (ItemStack i : pack.items) if (i.is(ItemTags.SWORDS) && Human.damage(i) >= 4) left += i.getMaxDamage() - i.getDamageValue();
		if (left >= least || tries.getOrDefault("arms", 0) > 24 && age - armed < 2400) return null;
		if (tried("arms") > 24) tries.remove("arms");
		armed = age;
		Survivor.Task t = has(Items.IRON_INGOT) > 1 ? survivor.obtain(BLADE, 1) : survivor.obtain(SWORD, 1);
		return t == Survivor.NONE ? null : t;
	}

	private int armed;
	private static final Survivor.Thing SWORD = Survivor.made("tools", s -> false, k -> Items.STONE_SWORD, 1, true, Survivor.p(Survivor.STICK, 1), Survivor.p(Survivor.COBBLE, 2));
	private static final Survivor.Thing BLADE = Survivor.made("gear", s -> false, k -> Items.IRON_SWORD, 1, true, Survivor.p(Survivor.STICK, 1), Survivor.p(Survivor.IRON, 2));

	/** Another pickaxe before the last one breaks. @return null when what he has is good for that many blocks */
	private int spared = -9999;

	private Survivor.Task spare(int least) {
		if (picks() >= least) {
			tries.remove("spare");
			return null;
		}
		// Now and then he has another go at it. Without one he gets nowhere for good.
		if (tried("spare") > 120) {
			if (age - spared < 2400) return null;
			spared = age;
			tries.remove("spare");
		}
		Survivor.Task t = survivor.obtain(PICK, 1);
		// No stone he could make one of. Wood does for the red rock.
		if (t == Survivor.NONE && picks() == 0) t = survivor.obtain(Survivor.WOOD_PICK, 1);
		return t == Survivor.NONE ? null : t;
	}

	/** Blocks all his pickaxes are still good for. */
	private int picks() {
		int left = 0;
		for (ItemStack i : pack.items) if (i.is(ItemTags.PICKAXES)) left += i.getMaxDamage() - i.getDamageValue();
		return left;
	}

	private static final Survivor.Thing PICK = Survivor.made("tools", s -> false, k -> Items.STONE_PICKAXE, 1, true, Survivor.p(Survivor.STICK, 2), Survivor.p(Survivor.COBBLE, 3));

	private Vec3 spot = Vec3.ZERO;
	private int stood;

	/** What is around him, for the test log: layers from above to below. */
	private String map() {
		StringBuilder map = new StringBuilder("\n");
		for (int z = -3; z < 4; z++) {
			for (int y = 3; y > -5; y--) {
				for (int x = -3; x < 4; x++) {
					BlockPos p = body.blockPosition().offset(x, y, z);
					BlockState b = level.getBlockState(p);
					map.append(b.isAir() ? '.' : b.getFluidState().is(net.minecraft.tags.FluidTags.LAVA) ? 'L' : b.getFluidState().is(net.minecraft.tags.FluidTags.WATER) ? 'W' : b.canBeReplaced() ? ',' : human.floor(p) ? '#' : 'o');
				}
				map.append(' ');
			}
			map.append('\n');
		}
		return map.toString();
	}

	/** Still in the same hole after a minute, and nothing to show for it. */
	private boolean stuck() {
		int goods = pack.count(x -> true) - pack.count(Survivor.COBBLE.is());
		if (spot.distanceTo(pos) > 14 || goods != wealth) {
			spot = pos;
			wealth = goods;
			stood = age;
		}
		return age - stood > 1300;
	}

	private int wealth;
	private Vec3 rut = Vec3.ZERO;
	private int ruts, rooted, holes;
	private Vec3 field = Vec3.ZERO;
	private int crop, sown;

	private int goods() {
		return pack.count(x -> true);
	}

	/** Straight up to the daylight, a few steps aside every time that did not work. */
	/** In the rock above the stronghold, or in it already. */
	private boolean deep() {
		if (target == null || Lane.kind(level) != Level.OVERWORLD || !stocked() && hole == null || target.atY(0).distSqr(body.blockPosition().atY(0)) > 90 * 90) return false;
		return level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, body.blockPosition().getX(), body.blockPosition().getZ()) - pos.y > 24;
	}

	private Survivor.Task up() {
		stood = age;
		int n = tried("up");
		log("up " + n);
		int x = 0, z = 0;
		for (int i = 0; i < 30; i++) {
			int wide = 6 * n + i * 4;
			x = (int) Math.floor(pos.x) + level.getRandom().nextInt(-wide, wide + 1);
			z = (int) Math.floor(pos.z) + level.getRandom().nextInt(-wide, wide + 1);
			// Not from below into a lake.
			if (level.getFluidState(new BlockPos(x, level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1, z)).isEmpty()) break;
		}
		human.forget();
		return survivor.walk("up", new Vec3(x + 0.5, level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z + 0.5), 3, 1200);
	}

	/** The village he comes from. There are more beds in it than he has taken. */
	private BlockPos hay;

	/** On the way to the dragon he comes past his village again. */
	private Survivor.Task linen() {
		if (!quick() || hay == null || bedCount() >= 6 || !hay.atY(0).closerThan(body.blockPosition().atY(0), 170) || body.isInWater() || tried("again") > 14) return null;
		Survivor.Task t = survivor.bread(10);
		if (t == null) t = survivor.grab(42);
		if (t != null && t != Survivor.NONE && t != Survivor.WAIT) return t;
		return !hay.atY(0).closerThan(body.blockPosition().atY(0), 24) && tried("there") < 2 ? over("village", hay.getX(), hay.getZ(), 14) : null;
	}

	/** People who do this restart until there is a village next to them. He at least looks for one. */
	private Survivor.Task village() {
		if (pack.count(Survivor.BUCKET.is()) > 0) return null;
		if (!genes.yes(Gene.VILLAGE) || places.containsKey("village") || bedCount() >= genes.of(Gene.BEDS)) return null;
		places.put("village", BlockPos.ZERO);
		BlockPos me = body.blockPosition();
		if (VILLAGES.size() > 5000) VILLAGES.clear();
		var at = VILLAGES.computeIfAbsent(level.getSeed() + " " + (me.getX() >> 7) + " " + (me.getZ() >> 7), k -> java.util.Optional.ofNullable(level.findNearestMapStructure(StructureTags.VILLAGE, me, 1, false))).orElse(null);
		double far = at == null ? 1e9 : at.atY(0).distSqr(body.blockPosition().atY(0));
		double most = new double[]{160, 260, 400, 480}[skill()];
		if (far > most * most) return null;
		log("village " + (int) Math.sqrt(far));
		hay = at;
		return over("village", at.getX(), at.getZ(), 12);
	}

	/** Through whatever is in the way, to one certain place. */
	/** At the end of his own bridge without a single block: walks back along it and takes it with him. */
	private Survivor.Task reel() {
		BlockPos[] end = {null};
		return task("reel", 20 * 60, () -> {
			if (survivor.blocks() >= 40) return true;
			BlockPos under = body.blockPosition().below();
			if (!human.floor(under)) return false;
			if (end[0] != null) {
				if (level.getBlockState(end[0]).canBeReplaced()) end[0] = null;
				else {
					human.fetch(end[0]);
					return false;
				}
			}
			BlockPos next = null;
			int many = 0;
			for (net.minecraft.core.Direction d : net.minecraft.core.Direction.Plane.HORIZONTAL) for (int y = -1; y < 2; y++) if (human.floor(under.relative(d).above(y))) {
				next = under.relative(d).above(y);
				many++;
				break;
			}
			if (many == 0 && human.floor(under.below())) {
				// On top of his own tower. That goes down again, stone by stone.
				human.fetch(under);
				return false;
			}
			// Real ground again, or an island of one stone.
			if (many != 1) return true;
			Vec3 to = Vec3.atBottomCenterOf(next.above());
			if (next.getY() != under.getY()) {
				human.travel(to, 0.4);
				return survivor.task().age > 400;
			}
			human.travel(to, 0.3);
			if (pos.distanceTo(to) < 0.35) end[0] = under;
			else if (body.blockPosition().below().equals(next)) end[0] = under.equals(next) ? null : under;
			return false;
		});
	}

	Survivor.Task trek(String name, Vec3 goal, double near, int most) {
		human.lost = 0;
		return task(name, most, () -> {
			Vec3 d = goal.subtract(pos);
			if (d.length() <= near || human.lost > 200 || !name.equals("back") && survivor.blocks() < 4 && survivor.task().age > 60) return true;
			if (d.length() < 52) aside = goal;
			else if (aside == null || (Lane.kind(level) == Level.NETHER ? age - chosen > 260 || human.lost > 40 && age - chosen > 60 : age % 50 == 0) || aside.distanceTo(pos) < (Lane.kind(level) == Level.NETHER ? 9 : 14) || aside.distanceTo(pos) > 70) {
				// Makes up his mind once and goes there, or he runs to and fro between two caves.
				chosen = age;
				aside = pos.add(d.scale(44 / d.length()));
				if (Lane.kind(level) == Level.NETHER) aside = open(d, aside);
				if (Lane.kind(level) == Level.END) {
					// Over there the way goes along the top, not through the inside of the island.
					int x = (int) Math.floor(aside.x), z = (int) Math.floor(aside.z);
					int top = level.hasChunk(x >> 4, z >> 4) ? level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) : 0;
					if (top > 40) aside = new Vec3(aside.x, top, aside.z);
				}
			}
			human.journey = true;
			human.travel(aside, d.length() < 52 ? near * 0.8 : 3);
			return false;
		});
	}

	/** Through the caves and not through the rock: somewhere ahead where he can stand. */
	private Vec3 open(Vec3 d, Vec3 straight) {
		double best = 1e9, ahead = Math.atan2(d.z, d.x);
		Vec3 to = straight;
		for (int i = 0; i < 9; i++) {
			double turn = (i + 1) / 2 * (i % 2 == 0 ? -0.22 : 0.22);
			for (double far : new double[]{42, 32}) {
				int x = (int) Math.floor(pos.x + Math.cos(ahead + turn) * far), z = (int) Math.floor(pos.z + Math.sin(ahead + turn) * far);
				if (!level.hasChunk(x >> 4, z >> 4)) continue;
				for (int y = (int) pos.y - 18; y <= pos.y + 18; y++) {
					if (y < 33 || y > 118) continue;
					BlockPos p = new BlockPos(x, y, z);
					if (!human.floor(p.below()) || !level.getBlockState(p).isAir() || !level.getBlockState(p.above()).isAir()) continue;
					// Rather a long way in the open than a short one through a wall.
					double cost = Math.abs(y - pos.y) * 0.7 + Math.abs(y - (pos.y + d.y)) * 0.1 + Math.abs(turn) * 16 + (42 - far) * 0.5;
					if (cost >= best) continue;
					Vec3 eye = pos.add(0, 1.6, 0), spot = Vec3.atBottomCenterOf(p).add(0, 1.6, 0);
					Vec3 hit = level.clip(new net.minecraft.world.level.ClipContext(eye, spot, net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, body)).getLocation();
					cost += hit.distanceTo(spot) * 0.5;
					if (cost >= best) continue;
					best = cost;
					to = Vec3.atBottomCenterOf(p);
				}
			}
		}
		return to;
	}

	/** Over land to somewhere far away. */
	private Survivor.Task over(String name, double x, double z, double near) {
		return task(name, 20 * 60 * 12, () -> {
			Vec3 d = new Vec3(x - pos.x, 0, z - pos.z);
			if (d.length() < near) return true;
			if (age % 60 == 0 && survivor.meals() < 2 && human.hungry < 17 && !body.isInWater() && !human.sailing() && Lane.kind(level) == Level.OVERWORLD && tried("snacks") < 60) {
				// With an empty stomach nobody can run, so that cow over there is no detour.
				Survivor.Task meat = survivor.food(4);
				if (meat != null) {
					detour = meat;
					return true;
				}
			}
			if (age % 40 == 0 && name.equals("stronghold") && !body.isInWater() && !human.sailing() && Lane.kind(level) == Level.OVERWORLD && bedCount() < Math.max(5, genes.of(Gene.BEDS)) && tries.getOrDefault("flock", 0) < 45) {
				// Without beds the dragon takes him ten minutes longer, and the sheep for one stand right beside the way.
				Survivor.Task bed = survivor.beds(Math.max(5, genes.of(Gene.BEDS)));
				if (bed == null) {
					bed = survivor.grab(30);
					if (bed != null && !"bed".equals(bed.name)) bed = null;
				}
				if (bed != null && bed != Survivor.NONE && bed != Survivor.WAIT) {
					tried("flock");
					detour = bed;
					return true;
				}
			}
			// The sea starts here, and he has nothing to sit in.
			if (age % 10 == 0 && ferries < 3 && !boats() && Lane.kind(level) == Level.OVERWORLD && !body.isInWater() && sea(d)) return true;
			go(d, x, z);
			return false;
		});
	}

	/** One stretch after the other. A person does not see further either. */
	private void go(Vec3 d, double x, double z) {
		double leg = Math.min(d.length(), 56);
		Vec3 to = pos.add(d.normalize().scale(leg));
		if (aside == null || age % 40 == 0 || aside.subtract(pos).multiply(1, 0, 1).length() < 14) {
			int bx = (int) Math.floor(to.x), bz = (int) Math.floor(to.z);
			double y = pos.y;
			if (level.hasChunk(bx >> 4, bz >> 4) && !level.dimensionType().hasCeiling()) y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, bx, bz);
			aside = new Vec3(to.x, y, to.z);
			if (skill() > 1 && leg > 40 && Lane.kind(level) == Level.OVERWORLD && !human.sailing()) aside = around(d, leg, aside);
		}
		if (row(d)) return;
		human.journey = true;
		human.travel(aside, 2);
	}

	/** Around the mountain and not over it, as long as that is not much of a detour. */
	private Vec3 around(Vec3 d, double leg, Vec3 straight) {
		Vec3 best = straight, on = d.normalize();
		double least = 1e9;
		for (int i = 0; i < 9; i++) {
			double turn = (i + 1) / 2 * (i % 2 == 0 ? 0.3 : -0.3);
			Vec3 way = on.yRot((float) turn);
			double climb = 0, high = pos.y, y = pos.y, wet = 0;
			boolean known = true;
			for (int k = 1; k <= 6 && known; k++) {
				int x = (int) Math.floor(pos.x + way.x * leg * k / 6), z = (int) Math.floor(pos.z + way.z * leg * k / 6);
				if (level.getChunkSource().getChunkNow(x >> 4, z >> 4) == null) {
					known = false;
					break;
				}
				y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
				if (y > high + 1) climb += y - high - 1;
				else if (y < high - 4) climb += (high - y - 4) * 0.5;
				if (level.getBlockState(new BlockPos(x, (int) y - 1, z)).is(Blocks.WATER)) wet++;
				high = y;
			}
			if (!known) continue;
			// Two blocks up cost about as much as five straight on.
			double cost = leg * (1 - Math.cos(turn)) + climb * 2.5 + (boats() ? 0 : wet * 12) + i * 0.5;
			if (cost >= least) continue;
			least = cost;
			best = new Vec3(pos.x + way.x * leg, y, pos.z + way.z * leg);
		}
		return best;
	}

	private int ferries, chosen;

	/** More water ahead than anybody likes to swim. */
	private boolean sea(Vec3 d) {
		Vec3 on = d.normalize();
		int wet = 0;
		for (int i = 3; i <= Math.min(d.length(), 63); i += 3) {
			int x = (int) Math.floor(pos.x + on.x * i), z = (int) Math.floor(pos.z + on.z * i);
			if (level.getChunkSource().getChunkNow(x >> 4, z >> 4) == null) break;
			if (level.getBlockState(new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1, z)).is(Blocks.WATER)) wet++;
		}
		return wet >= 9;
	}

	private Survivor.Task ferry(double x, double z) {
		if (ferries >= 3 || boats() || body.isInWater() || !sea(new Vec3(x - pos.x, 0, z - pos.z))) return null;
		if (tried("ferry") >= 12) {
			ferries++;
			return null;
		}
		Survivor.Task t = survivor.obtain(Survivor.BOAT, 1);
		if (t == Survivor.NONE || t == Survivor.WAIT || t == null) {
			ferries++;
			return null;
		}
		return t;
	}

	private BlockPos quay;
	private int ashore;

	/** A lot of water in the way: nobody swims that. */
	private boolean row(Vec3 d) {
		Vec3 on = d.normalize();
		if (human.sailing()) {
			rowed = age;
			quay = null;
			Vec3 to = pos.add(on.scale(Math.min(d.length(), 40)));
			human.sail(null, to, null);
			if (d.length() < 14) human.land();
			if (!human.sailing()) ashore = age;
			return true;
		}
		if (!boats() || age - ashore < 100) return false;
		if (quay == null) {
			if (age % 10 != 0) return false;
			int wet = 0;
			for (int i = 2; i <= 26; i += 3) {
				Vec3 p = pos.add(on.scale(i));
				int x = (int) Math.floor(p.x), z = (int) Math.floor(p.z);
				if (!level.hasChunk(x >> 4, z >> 4)) break;
				BlockPos top = new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1, z);
				if (!level.getBlockState(top).is(Blocks.WATER) || Math.abs(top.getY() - pos.y) > 4) {
					if (wet > 0) break;
					continue;
				}
				if (wet++ == 0) quay = top;
			}
			if (wet < 5) quay = null;
			if (quay == null) return false;
		}
		BlockPos at = quay;
		if (!at.closerThan(body.blockPosition(), 34) || !level.getBlockState(at).is(Blocks.WATER)) {
			quay = null;
			return false;
		}
		Vec3 to = pos.add(on.scale(40));
		if (Vec3.atCenterOf(at).distanceTo(body.getEyePosition()) < 4.2) {
			rowed = age;
			if (!human.sail(null, to, at)) quay = null;
		} else human.travel(Vec3.atBottomCenterOf(at.above()), 1.5);
		return true;
	}

	// ------------------------------------------------------------------ portals

	/** Ten blocks of obsidian to take along. With them he comes out of the nether wherever he wants. */
	private Survivor.Task obsidian() {
		if (has(Items.OBSIDIAN) >= 10) {
			split("obsidian");
			spent = true;
			return null;
		}
		boolean pick = pack.count(Survivor.DIAMOND_PICK.is()) > 0;
		if (tried("deep") > 60) {
			spent = true;
			return null;
		}
		// Nice to have, but nobody spends the whole race in front of a wall of it.
		if (pick && chisel == 0) chisel = age;
		if (pick && age - chisel > 20 * 60 * 2) {
			log("enough obsidian " + has(Items.OBSIDIAN));
			spent = true;
			flood = null;
			return null;
		}
		if (!pick) {
			if (has(Items.DIAMOND) >= 3) return survivor.obtain(Survivor.DIAMOND_PICK, 1);
			// Only when they lie on the way. Digging for them takes longer than the walk they save.
			if (age - begun > 20 * 60 * 14) spent = true;
			BlockPos gem = survivor.find(Survivor.DIAMOND);
			if (gem == null || Eyes.way(body.blockPosition(), gem) > (has(Items.DIAMOND) > 0 ? 60 : 40)) {
				spent = has(Items.DIAMOND) == 0;
				return null;
			}
			Survivor.Task t = survivor.mine("diamond", Survivor.DIAMOND, Math.max(3, has(Items.DIAMOND) + 1));
			return t == Survivor.NONE ? null : t;
		}
		// The water stays where it is until he has them all: whatever falls down then falls on stone.
		if (flood != null && level.getBlockState(flood).is(Blocks.WATER)) {
			Survivor.Task t = survivor.mine("obsidian", Survivor.OBSIDIAN, 10);
			if (t != Survivor.NONE && tried("dig") < 40) return t;
			flood = null;
		}
		if (has(Items.WATER_BUCKET) == 0) {
			Survivor.Task t = survivor.water();
			return t != null ? t : survivor.search(false);
		}
		Survivor.Task t = survivor.mine("obsidian", Survivor.OBSIDIAN, 10);
		if (t != Survivor.NONE) return t;
		BlockPos lava = lava(1);
		if (lava == null) return pool();
		return pour(lava);
	}

	/** The nearest lava somebody could stand next to, with enough of it around. */
	private BlockPos lava(int enough) {
		BlockPos me = body.blockPosition();
		return Eyes.find(level, me, quick() ? 8 : 5, 60, 130, s -> s.is(Blocks.LAVA) && s.getFluidState().isSource(), (p, s) -> {
			if (survivor.skip.containsKey(p) || !Eyes.state(level, p.above()).isAir()) return -1;
			if (enough > 1) {
				int n = 0;
				for (BlockPos q : BlockPos.betweenClosed(p.offset(-3, -1, -3), p.offset(3, 0, 3))) if (Eyes.state(level, q).is(Blocks.LAVA) && Eyes.state(level, q).getFluidState().isSource()) n++;
				if (n < enough) return -1;
			}
			double wet = 0;
			if (enough > 1 && Lane.kind(level) == Level.OVERWORLD) {
				// Nobody digs down through a lake.
				int top = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.OCEAN_FLOOR, p.getX(), p.getZ());
				if (top > p.getY() + 2 && !Eyes.state(level, new BlockPos(p.getX(), top, p.getZ())).getFluidState().isEmpty()) wet = quick() ? 900 : 60;
			}
			return (quick() && Lane.kind(level) == Level.OVERWORLD ? Eyes.toil(level, me, p) : Eyes.way(me, p) + Math.max(0, me.getY() - p.getY()) * 0.4) + wet;
		});
	}

	/** Where he filled his bucket the first time, more or less. */
	private Vec3 spring;

	/** The only bucket is full of lava and he needs it for water. Out with it, a few steps away from him. */
	private Survivor.Task tip() {
		int[] n = {0};
		return task("lava", 200, () -> {
			BlockPos best = null;
			for (BlockPos p : BlockPos.betweenClosed(body.blockPosition().offset(-3, -1, -3), body.blockPosition().offset(3, 1, 3))) {
				double d = Vec3.atBottomCenterOf(p).distanceTo(pos);
				if (d < 2.6 || d > 4 || !level.getBlockState(p).canBeReplaced() || !level.getFluidState(p).isEmpty() || !human.floor(p.below())) continue;
				if (best == null || d > Vec3.atBottomCenterOf(best).distanceTo(pos)) best = p.immutable();
			}
			human.steady();
			human.hold(new ItemStack(Items.LAVA_BUCKET));
			if (best != null) human.look(Vec3.atCenterOf(best));
			if (++n[0] < 6 || best == null && n[0] < 100) return false;
			if (best != null) level.setBlock(best, Blocks.LAVA.defaultBlockState(), 3);
			human.swing();
			pack.take(x -> x.is(Items.LAVA_BUCKET), 1);
			gain(new ItemStack(Items.BUCKET));
			return true;
		});
	}

	/** No lava in sight: along the surface first, then down to where there always is some. */
	private int strolled;

	private Survivor.Task pool() {
		// Somebody before him has poured his portal somewhere around here.
		if (memo.pool != null && Lane.kind(level) == Level.OVERWORLD && !memo.pool.atY(0).closerThan(body.blockPosition().atY(0), 10) && memo.pool.atY(0).closerThan(body.blockPosition().atY(0), 900) && tried("recall") < 5) return over("lava", memo.pool.getX(), memo.pool.getZ(), 8);
		if (pos.y > 40 && strolled < 4 && tried("pool") <= (skill() > 1 ? 2 : 4)) return survivor.search(false);
		double angle = level.getRandom().nextDouble() * Math.PI * 2;
		return survivor.walk("lava", new Vec3(pos.x + Math.sin(angle) * 24, -53, pos.z + Math.cos(angle) * 24), 5, 1600);
	}

	private BlockPos flood;
	private int chisel, airs, died;

	/** Water over a lake of lava makes a floor of it. */
	private Survivor.Task pour(BlockPos at) {
		return new Survivor.Task("obsidian") {
			BlockPos water;
			int wait;

			{
				most = 700;
			}

			@Override
			void missed() {
				survivor.skip.put(at, survivor.time + 6000);
			}

			@Override
			boolean tick() {
				if (water == null) {
					if (!level.getFluidState(at).is(FluidTags.LAVA) || has(Items.WATER_BUCKET) == 0) return true;
					if (!human.approach(at)) return false;
					human.hold(new ItemStack(Items.WATER_BUCKET));
					if (++wait < 6) return false;
					water = at.above();
					level.setBlock(water, Blocks.WATER.defaultBlockState(), 3);
					level.updateNeighborsAt(water, Blocks.WATER);
					human.noise(water, SoundEvents.BUCKET_EMPTY, 1, 1);
					human.swing();
					pack.take(s -> s.is(Items.WATER_BUCKET), 1);
					gain(new ItemStack(Items.BUCKET));
					wait = 0;
					return false;
				}
				human.look(Vec3.atCenterOf(water));
				if (++wait < 32) {
					human.hold(new ItemStack(Items.BUCKET));
					return false;
				}
				flood = water;
				return true;
			}
		};
	}

	private BlockPos gate() {
		BlockPos me = body.blockPosition();
		return Eyes.find(level, me, 4, 40, 40, s -> s.is(Blocks.NETHER_PORTAL), (p, s) -> survivor.skip.containsKey(p) || Eyes.state(level, p.below()).is(Blocks.NETHER_PORTAL) ? -1 : Eyes.way(me, p));
	}

	/** A ghast has shot his portal out. The frame still stands, so he lights it again. */
	private Survivor.Task rekindle() {
		List<Vec3> known = gates.get(Lane.kind(level));
		if (known == null || known.isEmpty() || known.getLast().distanceTo(pos) > 7) return null;
		BlockPos in = null;
		Direction.Axis axis = Direction.Axis.X;
		for (BlockPos p : BlockPos.withinManhattan(BlockPos.containing(known.getLast()), 6)) for (Direction.Axis a : new Direction.Axis[]{Direction.Axis.X, Direction.Axis.Z}) {
			if (in != null || !level.getBlockState(p).isAir() || PortalShape.findEmptyPortalShape(level, p, a).isEmpty()) continue;
			in = p.immutable();
			axis = a;
		}
		if (in == null) {
			// Walled up, by himself or by something that fell in there. Whatever sits inside the frame has to go.
			BlockPos mid = BlockPos.containing(known.getLast()), low = null, top = null;
			int stones = 0;
			for (BlockPos p : BlockPos.betweenClosed(mid.offset(-6, -5, -6), mid.offset(6, 6, 6))) if (level.getBlockState(p).is(Blocks.OBSIDIAN)) {
				stones++;
				low = low == null ? p.immutable() : new BlockPos(Math.min(low.getX(), p.getX()), Math.min(low.getY(), p.getY()), Math.min(low.getZ(), p.getZ()));
				top = top == null ? p.immutable() : new BlockPos(Math.max(top.getX(), p.getX()), Math.max(top.getY(), p.getY()), Math.max(top.getZ(), p.getZ()));
			}
			if (stones > 9 && (low.getX() == top.getX() || low.getZ() == top.getZ())) {
				boolean flat = low.getX() == top.getX();
				for (BlockPos p : BlockPos.betweenClosed(low.offset(flat ? 0 : 1, 1, flat ? 1 : 0), top.offset(flat ? 0 : -1, -1, flat ? -1 : 0))) if (!level.getBlockState(p).isAir() && !level.getBlockState(p).is(Blocks.NETHER_PORTAL)) {
					BlockPos junk = p.immutable();
					log("clears the frame of " + level.getBlockState(junk).getBlock());
					return task("portal", 300, () -> {
						if (level.getBlockState(junk).canBeReplaced()) {
							level.removeBlock(junk, false);
							return true;
						}
						return human.fetch(junk);
					});
				}
			}
			StringBuilder left = new StringBuilder();
			for (BlockPos p : BlockPos.betweenClosed(mid.offset(-5, -3, -5), mid.offset(5, 5, 5))) if (!level.getBlockState(p).isAir() && (level.getBlockState(p).is(Blocks.OBSIDIAN) || level.getBlockState(p).is(Blocks.NETHER_PORTAL))) left.append(' ').append(p.toShortString().replace(", ", "/")).append(level.getBlockState(p).is(Blocks.OBSIDIAN) ? "o" : "p");
			log("frame " + stones + left);
			// Nothing left of it.
			log("no frame left at " + known.getLast());
			known.removeLast();
			return null;
		}
		log("portal is out");
		BlockPos spark = in;
		Direction.Axis way = axis;
		int[] n = {0};
		return task("portal", 400, () -> {
			if (Vec3.atCenterOf(spark).distanceTo(body.getEyePosition()) > 4 && n[0] == 0) {
				human.travel(Vec3.atBottomCenterOf(spark), 2.5);
				return false;
			}
			human.steady();
			human.look(Vec3.atCenterOf(spark));
			human.hold(new ItemStack(Items.FLINT_AND_STEEL));
			// Without a lighter it is a matter of rubbing two stones together for a good while.
			if (++n[0] < (has(Items.FLINT_AND_STEEL) > 0 ? 8 : 200)) return false;
			human.swing();
			human.noise(spark, SoundEvents.FLINTANDSTEEL_USE, 1, 1);
			PortalShape.findEmptyPortalShape(level, spark, way).ifPresent(f -> f.createPortalBlocks(level));
			return true;
		});
	}

	/** Into a portal that burns already. */
	private Survivor.Task enter(BlockPos gate) {
		Vec3 in = Vec3.atBottomCenterOf(gate);
		through = true;
		Survivor.Task t = new Survivor.Task("portal") {
			private BlockPos hatch;

			@Override
			void missed() {
				survivor.skip.put(gate, survivor.time + 2400);
			}

			@Override
			boolean tick() {
				through = true;
				BlockState s = level.getBlockState(gate);
				if (!s.is(Blocks.NETHER_PORTAL) && !s.is(Blocks.END_PORTAL)) return true;
				if (s.is(Blocks.END_PORTAL) && pos.y > gate.getY() + 0.6 && in.subtract(pos).horizontalDistance() < 3.4 && (body.onGround() || hatch != null)) {
					// His own bridge goes right over the hole he wants to fall into. One spot, and he stays with it.
					if (hatch == null) {
						double least = 1e9;
						for (BlockPos p : BlockPos.betweenClosed(gate.offset(-2, 0, -2), gate.offset(2, 0, 2))) {
							double d = Vec3.atBottomCenterOf(p).subtract(pos).horizontalDistance();
							if (d >= least || !level.getBlockState(p).is(Blocks.END_PORTAL) || !human.empty(p.above()) && level.getBlockState(p.above()).getDestroySpeed(level, p.above()) < 0) continue;
							least = d;
							hatch = p.immutable();
						}
					}
					// Whatever is left of the ceiling or of his own bridge between him and the hole goes away first, from the top.
					if (hatch != null) for (int y = Math.max(hatch.getY() + 1, body.getBlockY() - 1); y > hatch.getY(); y--) if (!human.empty(hatch.atY(y))) {
						human.fetch(hatch.atY(y));
						return false;
					}
					if (hatch != null) {
						human.push(Vec3.atBottomCenterOf(hatch));
						return false;
					}
				}
				if (in.distanceTo(pos) < 2.6 && human.straight(in) || in.distanceTo(pos) < 1) human.push(in);
				else human.travel(in, 0.5);
				return false;
			}
		};
		t.most = 900;
		return t;
	}

	/** Through a portal of his own, the known one, or a new one. */
	private Survivor.Task portal() {
		BlockPos gate = gate();
		if (gate != null) return enter(gate);
		if (built != null && Lane.kind(level) == Level.OVERWORLD) {
			// He has one already, he only went for something to eat.
			double far = built.distanceTo(pos);
			if (far < 500 && far > 10 && tried("built") < 5) return Math.hypot(built.x - pos.x, built.z - pos.z) > 24 ? over("portal", built.x, built.z, 16) : trek("portal", built, 3, 20 * 60 * 2);
			built = null;
		}
		for (Vec3 g : gates.getOrDefault(Lane.kind(level), List.of())) if (g.distanceTo(pos) < 700 && g.distanceTo(pos) > 12 && tried("gate" + BlockPos.containing(g)) < 4)
			// Many of them stand deep down in a cave.
			return Math.hypot(g.x - pos.x, g.z - pos.z) > 24 ? over("portal", g.x, g.z, 16) : trek("portal", g, 3, 20 * 60 * 3);
		if (has(Items.OBSIDIAN) >= 10) return new Frame(null);
		BlockPos lava = lava(12);
		if (quick() && Lane.kind(level) == Level.OVERWORLD && smith() == null && (lava == null || Eyes.toil(level, body.blockPosition(), lava) > 260 + strolled * 90) && pos.y > level.getSeaLevel() - 6 && strolled < 4) {
			// Down there it always is, but digging that deep takes two minutes. A look over the next hills first.
			strolled++;
			return survivor.search(false);
		}
		if (lava == null) return pool();
		// Over there first, and then he looks for a good spot.
		if (Vec3.atCenterOf(lava).distanceTo(pos) > 8) {
			if (tried("lava" + lava.toShortString()) < 4) return trek("lava", Vec3.atBottomCenterOf(lava.above()), 6, 20 * 60 * 3);
			survivor.skip.put(lava, survivor.time + 12000);
			return survivor.search(false);
		}
		return new Frame(lava);
	}

	/** Two blocks wide inside, three high. Corners are for people with time. */
	private final class Frame extends Survivor.Task {
		private final BlockPos lava;
		private BlockPos base;
		private Direction along, front;
		private int next, still, dug, held, moved;
		private Vec3 spot = Vec3.ZERO;
		private final java.util.Set<BlockPos> refused = new java.util.HashSet<>();
		private boolean melted;
		/** His only bucket of water, poured into the hole in the middle so that it meets the lava there. */
		private BlockPos puddle;
		private final List<BlockPos> cells = new ArrayList<>();
		private final List<Boolean> real = new ArrayList<>();

		/** @param lava what it is poured out of, or null when he has everything with him */
		Frame(BlockPos lava) {
			super("frame");
			this.lava = lava;
			most = lava == null ? 1200 : quick() ? 2000 : 3600;
		}

		@Override
		void missed() {
			if (lava == null) return;
			for (BlockPos p : BlockPos.betweenClosed(lava.offset(-9, -3, -9), lava.offset(9, 3, 9))) if (Eyes.state(level, p).is(Blocks.LAVA)) survivor.skip.put(p.immutable(), survivor.time + 12000);
		}

		/** @return whether he wants to go on with it after all */
		boolean again() {
			if (lava == null || base == null || next < 2 || agains++ > 2) return false;
			stale = 0;
			return true;
		}

		private int agains;

		private BlockPos cell(int i, int j) {
			return base.relative(along, i).above(j);
		}

		private boolean site() {
			BlockPos near = lava == null ? body.blockPosition() : lava;
			BlockPos best = null;
			Direction way = null, face = null;
			double least = 1e9;
			int wide = lava == null ? 7 : 9;
			for (BlockPos p : BlockPos.betweenClosed(near.offset(-wide, -4, -wide), near.offset(wide, 7, wide))) for (Direction d : new Direction[]{Direction.EAST, Direction.SOUTH}) for (Direction f : new Direction[]{d.getClockWise(), d.getCounterClockWise()}) {
				if (lava != null && !p.closerThan(lava, 11) || refused.contains(p)) continue;
				BlockPos stand = p.relative(d, 1).relative(f, 1);
				if (!human.floor(stand.below())) continue;
				double cost = p.distManhattan(near) + stand.distManhattan(body.blockPosition()) * 0.6;
				// Ten times there and back with a bucket. Every step in between counts twenty times, and up and down even more.
				if (lava != null) cost += Math.max(0, Math.hypot(stand.getX() - lava.getX(), stand.getZ() - lava.getZ()) - 3) * 60 + Math.max(0, Math.abs(stand.getY() - lava.getY() - 1) - 1) * 110;
				boolean fits = true;
				for (int j = 0; j < 5 && fits; j++) for (int i = 0; i < 4 && fits; i++) for (int k = 0; k < 2 && fits; k++) {
					// The frame itself, and just enough room in front of it to stand.
					if (k > 0 && (i == 0 || i == 3 || j > 1)) continue;
					BlockPos c = p.relative(d, i).above(j).relative(f, k);
					BlockState s = Eyes.state(level, c);
					if (!s.getFluidState().isEmpty() || s.hasBlockEntity() || s.getDestroySpeed(level, c) < 0) fits = false;
					else if (!s.canBeReplaced()) {
						double dig = human.digTime(c, s);
						if (dig > 60 || !Eyes.dry(level, c) || lava != null && !Eyes.safe(level, c)) fits = false;
						cost += dig * 1.5 + 6;
					}
				}
				if (!fits || !human.floor(p.relative(d, 1).below()) || cost >= least) continue;
				// Next to a lake every stone he takes away lets the water in.
				if (lava != null) for (BlockPos q : BlockPos.betweenClosed(stand.offset(-3, -1, -3), stand.offset(3, 3, 3))) if (Eyes.state(level, q).getFluidState().is(net.minecraft.tags.FluidTags.WATER)) cost += 12;
				if (cost >= least) continue;
				least = cost;
				best = p.immutable();
				way = d;
				face = f;
			}
			if (best == null) return false;
			base = best;
			along = way;
			front = face;
			int[][] order = {{1, 0, 1}, {2, 0, 1}, {0, 0, 0}, {3, 0, 0}, {0, 1, 1}, {0, 2, 1}, {0, 3, 1}, {3, 1, 1}, {3, 2, 1}, {3, 3, 1}, {0, 4, 0}, {1, 4, 1}, {2, 4, 1}};
			for (int[] o : order) {
				cells.add(cell(o[0], o[1]));
				real.add(o[2] == 1);
			}
			log("site " + base.toShortString() + " " + along);
			return true;
		}

		@Override
		boolean tick() {
			if (base == null && !site()) {
				if (lava != null) survivor.skip.put(lava, survivor.time + 6000);
				human.travel(pos.add(level.getRandom().nextInt(17) - 8, 0, level.getRandom().nextInt(17) - 8), 1);
				return age > 60 || lava != null;
			}
			if (spot.distanceTo(pos) > 1 || human.digging() || next != moved) {
				spot = pos;
				moved = next;
				held = 0;
			} else held++;
			// What counts is that something happens: a stone more, a bucket full, some rock less.
			int now = next * 4096 + dug * 2 + has(Items.LAVA_BUCKET) + has(Items.WATER_BUCKET) * 7;
			if (now != did) {
				did = now;
				stale = 0;
			} else stale++;
			if (stale > 50 && nudge()) return false;
			if ((held > 90 || stale > 150 && source == null || stale > (source != null && !source.closerThan(base, 14) ? 800 : 320) || human.scalded() && held > 12) && refused.size() < 4 && next < cells.size()) {
				if (puddle != null) {
					level.removeBlock(puddle, false);
					puddle = null;
					if (has(Items.BUCKET) > 0) {
						pack.take(s -> s.is(Items.BUCKET), 1);
						gain(new ItemStack(Items.WATER_BUCKET));
					}
				}
				// He does not get to where he would have to stand. A few steps further, then.
				log("other site");
				stale = 0;
				refused.add(base);
				base = null;
				cells.clear();
				real.clear();
				next = held = still = 0;
				melted = false;
				human.forget();
				return false;
			}
			if (puddle != null) for (BlockPos p : BlockPos.betweenClosed(puddle.offset(-4, -4, -4), puddle.offset(4, 1, 4))) {
				// It is only there for the lava, and nobody wants to pour with wet feet.
				BlockState s = level.getBlockState(p);
				if (s.is(Blocks.WATER) && !s.getFluidState().isSource()) level.setBlock(p, Blocks.AIR.defaultBlockState(), 2 | 16 | 512);
			}
			while (next < cells.size() && (real.get(next) ? level.getBlockState(cells.get(next)).is(Blocks.OBSIDIAN) : !level.getBlockState(cells.get(next)).canBeReplaced())) next++;
			Vec3 stand = Vec3.atBottomCenterOf(cell(1, 0).relative(front, 1));
			if (next >= cells.size()) {
				if (puddle == null) return light(stand);
				if (!level.getFluidState(puddle).isSource() || has(Items.BUCKET) == 0) {
					level.removeBlock(puddle, false);
					puddle = null;
					return false;
				}
				if (Vec3.atCenterOf(puddle).distanceTo(body.getEyePosition()) > 4.2) {
					human.travel(stand, 0.6);
					return false;
				}
				human.steady();
				human.look(Vec3.atCenterOf(puddle));
				human.hold(new ItemStack(Items.BUCKET));
				if (++still < 4) return false;
				still = 0;
				level.setBlock(puddle, Blocks.AIR.defaultBlockState(), 2);
				human.noise(puddle, SoundEvents.BUCKET_FILL, 1, 1);
				human.swing();
				pack.take(s -> s.is(Items.BUCKET), 1);
				gain(new ItemStack(Items.WATER_BUCKET));
				puddle = null;
				return false;
			}
			// First the place is made ready.
			for (int j = 0; j < 5; j++) for (int i = 0; i < 4; i++) for (int k = 0; k < 2; k++) {
				if (k > 0 && (i == 0 || i == 3 || j > 1)) continue;
				BlockPos c = cell(i, j).relative(front, k);
				BlockState s = level.getBlockState(c);
				if (s.canBeReplaced() || s.is(Blocks.OBSIDIAN) || k == 0 && cells.contains(c) && !real.get(cells.indexOf(c)) || !s.getFluidState().isEmpty()) continue;
				if (++dug > 1500) return true;
				human.fetch(c);
				return false;
			}
			boolean stone = real.get(next);
			if (stone && lava != null && puddle == null && has(Items.OBSIDIAN) < 14 && has(Items.BUCKET) + has(Items.LAVA_BUCKET) == 0 && has(Items.WATER_BUCKET) > 0) {
				BlockPos in = cell(1, 2);
				if (Vec3.atCenterOf(in).distanceTo(body.getEyePosition()) > 4.2) {
					human.travel(stand, 0.6);
					return false;
				}
				human.steady();
				human.look(Vec3.atCenterOf(in));
				human.hold(new ItemStack(Items.WATER_BUCKET));
				if (++still < 5) return false;
				still = 0;
				// Stays where it is: no neighbour gets to know of it.
				level.setBlock(in, Blocks.WATER.defaultBlockState(), 2 | 16 | 512);
				human.noise(in, SoundEvents.BUCKET_EMPTY, 1, 1);
				human.swing();
				pack.take(s -> s.is(Items.WATER_BUCKET), 1);
				gain(new ItemStack(Items.BUCKET));
				puddle = in;
				log("puddle");
				return false;
			}
			if (stone && lava != null && has(Items.OBSIDIAN) < 14 && has(Items.LAVA_BUCKET) == 0) {
				scoop();
				return false;
			}
			if (stand.distanceTo(pos) > 0.7 && !(stand.distanceTo(pos) < 1.6 && still > 0)) {
				still = 0;
				if (stand.distanceTo(pos) < 2 && human.straight(stand)) {
					human.dir(stand.subtract(pos));
					human.look(Vec3.atCenterOf(cells.get(next)));
				} else human.travel(stand, 0.4);
				return false;
			}
			BlockPos at = cells.get(next);
			human.look(Vec3.atCenterOf(at));
			human.steady();
			boolean pours = stone && lava != null && has(Items.LAVA_BUCKET) > 0;
			human.hold(new ItemStack(!stone ? human.material.getBlock().asItem() : pours ? melted ? puddle != null ? Items.BUCKET : Items.WATER_BUCKET : Items.LAVA_BUCKET : Items.OBSIDIAN));
			int pace = new int[]{12, 7, 4, 3}[skill()];
			if (++still < pace) return false;
			if (still % 40 == 0) log("holds " + next + " " + at.toShortString() + " " + level.getEntitiesOfClass(LivingEntity.class, new AABB(at), LivingEntity::isAlive) + " " + pos + " to " + stand);
			if (new AABB(at).intersects(body.getBoundingBox())) {
				// His own nose is in the way.
				human.dir(stand.subtract(pos));
				return false;
			}
			if (!level.getEntitiesOfClass(LivingEntity.class, new AABB(at), LivingEntity::isAlive).isEmpty()) return false;
			if (!stone) {
				if (!builds(new ItemStack(human.material.getBlock())) || human.blocks <= 0) {
					// Out of stones. The corner is only there to hold the rest.
					real.remove(next);
					cells.remove(next);
					return false;
				}
				human.place(at, human.material);
				pack.take(s -> s.is(human.material.getBlock().asItem()), 1);
			} else if (pours) {
				if (!melted) {
					level.setBlock(at, Blocks.LAVA.defaultBlockState(), 2 | 16 | 512);
					human.noise(at, SoundEvents.BUCKET_EMPTY_LAVA, 1, 1);
					human.swing();
					melted = true;
					still = -1;
					return false;
				}
				// A splash of water from the other bucket, and it is a stone.
				melted = false;
				log("stone " + next + " of " + cells.size());
				// Half a frame is no reason to start all over somewhere else.
				most = Math.max(most, Math.min(4200, Frame.this.age + 700));
				level.setBlock(at, Blocks.OBSIDIAN.defaultBlockState(), puddle != null ? 2 | 16 : 3);
				level.levelEvent(1501, at, 0);
				human.noise(at, SoundEvents.BUCKET_EMPTY, 0.8F, 1);
				human.swing();
				pack.take(s -> s.is(Items.LAVA_BUCKET), 1);
				gain(new ItemStack(Items.BUCKET));
			} else {
				if (has(Items.OBSIDIAN) == 0) return true;
				human.place(at, Blocks.OBSIDIAN.defaultBlockState());
				pack.take(s -> s.is(Items.OBSIDIAN), 1);
			}
			still = 0;
			next++;
			return false;
		}

		private int did, stale;

		/** Right next to where he has to stand, and his feet do not find the way there. Then straight at it, and whatever is in between goes. */
		private boolean nudge() {
			if (base == null || source != null || next >= cells.size()) return false;
			Vec3 stand = Vec3.atBottomCenterOf(cell(1, 0).relative(front, 1)), off = stand.subtract(pos);
			if (off.length() < 0.7 || off.horizontalDistance() > 3.5 || Math.abs(off.y) > 1.3) return false;
			BlockPos at = BlockPos.containing(stand), step = BlockPos.containing(pos.add(off.multiply(1, 0, 1).normalize().scale(0.8)));
			for (BlockPos p : List.of(at.above(), at, step.above(), step)) if (!human.empty(p) && p.getY() >= at.getY() && !cells.contains(p)) {
				human.fetch(p);
				return true;
			}
			if (!human.safe(pos.add(off.multiply(1, 0, 1).normalize().scale(0.7)))) return false;
			human.look(Vec3.atCenterOf(cells.get(next)));
			human.dir(off.multiply(1, 0, 1));
			if (off.y > 0.5 && body.onGround() && body.horizontalCollision) human.hop();
			return true;
		}

		private BlockPos source;

		private void scoop() {
			still = 0;
			if (source == null || !level.getFluidState(source).isSource() || !level.getBlockState(source).is(Blocks.LAVA)) source = Eyes.find(level, BlockPos.containing(pos), 1, 8, 8, s -> s.is(Blocks.LAVA) && s.getFluidState().isSource(), (p, s) -> survivor.skip.containsKey(p) || !Eyes.state(level, p.above()).isAir() ? -1 : Eyes.way(body.blockPosition(), p));
			// The pool is empty and the frame half done. The next one may be further, but nobody starts all over for that.
			if (source == null && next > 2) source = Eyes.find(level, BlockPos.containing(pos), 3, 16, 24, s -> s.is(Blocks.LAVA) && s.getFluidState().isSource(), (p, s) -> survivor.skip.containsKey(p) || !Eyes.state(level, p.above()).isAir() || !p.closerThan(base, 44) ? -1 : Eyes.way(body.blockPosition(), p));
			if (source == null || has(Items.BUCKET) == 0) {
				age = most + 1;
				return;
			}
			if (!human.approach(source)) {
				if (++scooped > (source.closerThan(base, 14) ? 260 : 700)) {
					survivor.skip.put(source, survivor.time + 3000);
					source = null;
					scooped = 0;
				}
				return;
			}
			human.hold(new ItemStack(Items.BUCKET));
			if (++waits < (skill() > 1 ? 3 : 6)) return;
			waits = scooped = 0;
			level.setBlock(source, Blocks.AIR.defaultBlockState(), 3);
			human.noise(source, SoundEvents.BUCKET_FILL_LAVA, 1, 1);
			human.swing();
			pack.take(s -> s.is(Items.BUCKET), 1);
			gain(new ItemStack(Items.LAVA_BUCKET));
			source = null;
		}

		private int waits, scooped;

		private boolean light(Vec3 stand) {
			BlockPos in = cell(1, 1);
			if (level.getBlockState(in).is(Blocks.NETHER_PORTAL)) {
				split(Lane.kind(level) == Level.NETHER ? "blind" : "portal");
				if (Lane.kind(level) == Level.OVERWORLD) built = Vec3.atBottomCenterOf(in);
				return true;
			}
			// On his way to the lava he does not have to be here yet.
			boolean fetches = has(Items.FLINT_AND_STEEL) == 0 && has(Items.LAVA_BUCKET) == 0 && board == null;
			if (!fetches && stand.distanceTo(pos) > 1.6) {
				human.travel(stand, 0.6);
				return false;
			}
			if (has(Items.FLINT_AND_STEEL) == 0) {
				if (Lane.kind(level) == Level.OVERWORLD && !plain) {
					Survivor.Task flint = survivor.obtain(Survivor.LIGHTER, 1);
					if (flint != null && flint != Survivor.NONE && tried("flint") < 4) {
						next = 0;
						detour = flint;
						return true;
					}
				}
				return burn(in);
			}
			// What is left of the water has to run off first.
			if (drains < 80) for (int i = 1; i < 3; i++) for (int j = 1; j < 4; j++) if (!level.getFluidState(cell(i, j)).isEmpty()) {
				drains++;
				human.steady();
				return false;
			}
			human.look(Vec3.atCenterOf(cell(1, 0)));
			human.hold(new ItemStack(Items.FLINT_AND_STEEL));
			if (++still < 8) return false;
			still = 0;
			human.swing();
			human.noise(in, SoundEvents.FLINTANDSTEEL_USE, 1, 1);
			for (Direction.Axis a : new Direction.Axis[]{Direction.Axis.X, Direction.Axis.Z}) PortalShape.findEmptyPortalShape(level, in, a).ifPresent(f -> f.createPortalBlocks(level));
			return ++fails > 5;
		}

		private int fails, fire, drains;
		private BlockPos board;

		/** Boards against the hole, lava beside them. It takes a moment, and then the air in there burns. */
		private boolean burn(BlockPos in) {
			if (board == null) {
				if (pack.count(Survivor.PLANK.is()) + pack.count(Survivor.LOG.is()) == 0) {
					detour = survivor.mine("wood", Survivor.LOG, 1);
					if (detour == Survivor.NONE) detour = survivor.search(false);
					return true;
				}
				if (has(Items.LAVA_BUCKET) == 0 && has(Items.BUCKET) == 0 && has(Items.WATER_BUCKET) > 0) {
					// Only one bucket, and there is still water in it. Out with it, over the lava.
					if (source == null || !level.getFluidState(source).isSource()) source = Eyes.find(level, BlockPos.containing(pos), 1, 8, 8, s -> s.is(Blocks.LAVA) && s.getFluidState().isSource(), (p, s) -> !Eyes.state(level, p.above()).isAir() ? -1 : Eyes.way(body.blockPosition(), p));
					if (source != null) {
						if (++scooped < 200 && !human.approach(source)) return false;
						human.hold(new ItemStack(Items.WATER_BUCKET));
						if (++waits < 4 && scooped < 200) return false;
						level.setBlock(source, Blocks.OBSIDIAN.defaultBlockState(), 3);
						level.levelEvent(1501, source, 0);
					}
					waits = scooped = 0;
					source = null;
					human.noise(body.blockPosition(), SoundEvents.BUCKET_EMPTY, 1, 1);
					human.swing();
					pack.take(s -> s.is(Items.WATER_BUCKET), 1);
					gain(new ItemStack(Items.BUCKET));
					return false;
				}
				if (has(Items.LAVA_BUCKET) == 0) {
					scoop();
					return false;
				}
				if (Vec3.atCenterOf(in).distanceTo(pos) > 3.6) {
					human.travel(Vec3.atBottomCenterOf(cell(1, 0).relative(front, 1)), 0.6);
					return false;
				}
				ItemStack wood = pack.first(Survivor.PLANK.is());
				if (wood.isEmpty()) wood = pack.first(Survivor.LOG.is());
				BlockPos b = cell(0, 1).relative(front);
				// Rock beside the opening. That has to go first, and one after the other: hands that hold a board do not dig.
				if (!level.getBlockState(b).canBeReplaced()) {
					human.fetch(b);
					fire = 0;
					return false;
				}
				human.look(Vec3.atCenterOf(b));
				human.steady();
				human.hold(wood);
				if (++fire < (skill() > 1 ? 4 : 10)) return false;
				net.minecraft.world.item.Item of = wood.getItem();
				human.place(b, Block.byItem(of).defaultBlockState());
				pack.take(s -> s.is(of), 1);
				board = b;
				fire = 0;
				return false;
			}
			human.steady();
			human.look(Vec3.atCenterOf(in));
			human.hold(new ItemStack(Items.LAVA_BUCKET));
			fire++;
			if (fire == 10) {
				BlockPos l = cell(1, 1);
				level.setBlock(l, Blocks.LAVA.defaultBlockState().setValue(net.minecraft.world.level.block.LiquidBlock.LEVEL, 7), 2);
				human.noise(l, SoundEvents.BUCKET_EMPTY_LAVA, 1, 1);
				human.swing();
				pack.take(s -> s.is(Items.LAVA_BUCKET), 1);
				gain(new ItemStack(Items.BUCKET));
			}
			if (fire < 50) return false;
			for (int i = 1; i < 3; i++) for (int j = 1; j < 4; j++) if (!level.getFluidState(cell(i, j)).isEmpty()) level.setBlock(cell(i, j), Blocks.AIR.defaultBlockState(), 2);
			level.setBlock(board, Blocks.FIRE.defaultBlockState(), 3);
			for (Direction.Axis a : new Direction.Axis[]{Direction.Axis.X, Direction.Axis.Z}) PortalShape.findEmptyPortalShape(level, in, a).ifPresent(f -> f.createPortalBlocks(level));
			human.noise(in, SoundEvents.FIRECHARGE_USE, 0.6F, 1);
			board = null;
			fire = 0;
			return ++fails > 3;
		}
	}

	@Override
	boolean enters(BlockPos gate) {
		return through;
	}

	@Override
	void crossed(ServerLevel from, Vec3 at) {
		built = null;
		gates.computeIfAbsent(Lane.kind(from), k -> new ArrayList<>()).add(at);
		gates.computeIfAbsent(Lane.kind(level), k -> new ArrayList<>()).add(pos);
		survivor.drop();
		through = false;
		aside = null;
		if (Lane.kind(level) == Level.NETHER) {
			split("nether");
			log("brings meals " + survivor.meals() + " armour " + (body == null ? "?" : body.getArmorValue() + " off " + body.getOffhandItem()) + " blocks " + survivor.blocks() + " picks " + picks());
		}
		if (Lane.kind(level) == Level.END) split("end");
		if (Lane.kind(level) == Level.OVERWORLD) {
			if (Lane.kind(from) == Level.END) finish();
			else split("back");
			plugged = 0;
			if (Lane.kind(from) == Level.NETHER && survivor.meals() < 6) {
				// That is what he came for. He does not go back in with an empty bag.
				packing = -1;
				for (String again : List.of("larder", "shops", "in", "thin", "roam", "fill", "snacks")) tries.remove(again);
			}
		}
	}

	void finish() {
		if (finished) return;
		finished = true;
		split("done");
		crew.finished(this);
	}

	// ------------------------------------------------------------------ the nether

	BlockPos structure(ResourceKey<Structure> key, int radius) {
		return structure(level, body.blockPosition(), key, radius);
	}

	static BlockPos structure(ServerLevel level, BlockPos from, ResourceKey<Structure> key, int radius) {
		Holder<Structure> what = level.registryAccess().lookupOrThrow(Registries.STRUCTURE).getOrThrow(key);
		Pair<BlockPos, Holder<Structure>> found = level.getChunkSource().getGenerator().findNearestMapStructure(level, HolderSet.direct(what), from, radius, false);
		return found == null ? null : found.getFirst();
	}

	List<StructurePiece> pieces(ResourceKey<Structure> key, BlockPos at) {
		return pieces(level, key, at);
	}

	static List<StructurePiece> pieces(ServerLevel level, ResourceKey<Structure> key, BlockPos at) {
		Structure what = level.registryAccess().lookupOrThrow(Registries.STRUCTURE).getOrThrow(key).value();
		List<StructureStart> starts = level.structureManager().startsForStructure(SectionPos.blockToSectionCoord(at.getX()), SectionPos.blockToSectionCoord(at.getZ()), what);
		return starts.isEmpty() ? List.of() : starts.getFirst().getPieces();
	}

	/** The last place with solid ground all around. */
	private Vec3 firm;

	private final java.util.ArrayDeque<String> steps = new java.util.ArrayDeque<>();

	/** Writes down how he fell, for the test log. */
	private void slips() {
		if (body.fallDistance < 2 || steps.isEmpty()) {
			if (body.fallDistance < 2) {
				Vec3 v = body.getDeltaMovement();
				steps.addLast(String.format("%s%s%s%s%s %.1f/%.1f/%.1f %.2f/%.2f/%.2f", human.doing, human.sneak ? " sneak" : "", human.jump ? " jump" : "", body.onGround() ? "" : " air", body.hurtTime > 0 ? " hurt" + body.hurtTime : "", pos.x, pos.y, pos.z, v.x, v.y, v.z));
				if (steps.size() > 14) steps.removeFirst();
			}
			return;
		}
		if (human.doing.equals("peek")) return;
		log("fell " + state() + " " + steps);
		steps.clear();
	}

	private int stocked = -9999;

	private void ground() {
		if (age % 40 != 0 || !body.onGround()) return;
		BlockPos me = body.blockPosition();
		int solid = 0;
		for (BlockPos p : BlockPos.betweenClosed(me.offset(-3, -3, -3), me.offset(3, -1, 3))) if (human.floor(p)) solid++;
		if (solid <= 110) return;
		firm = pos;
		// Good rock under his feet and hardly anything in his pockets: fills up before the next lake.
		// With a good pickaxe this red stuff falls apart by looking at it, so whoever stands on it fills his pockets.
		boolean soft = quick() && human.pickaxe.is(Items.IRON_PICKAXE) && level.getBlockState(me.below()).is(Blocks.NETHERRACK) && nearest(Blaze.class, 24, 12, Blaze::isAlive) == null;
		if (survivor.blocks() >= (soft ? 64 : quick() ? 24 : 56) || age - stocked < (soft ? 200 : 20 * 45) || picks() < 60 || engaged > 0 || !List.of("fortress", "warped", "back", "blind").contains(state())) return;
		stocked = age;
		Survivor.Task t = survivor.mine("rubble", Survivor.RUBBLE, soft ? 128 : quick() ? 72 : 120);
		if (t == Survivor.NONE) return;
		survivor.drop();
		detour = t;
	}

	private Survivor.Task nether() {
		Survivor.Task pick = spare(60);
		if (pick == null) pick = arms(20);
		if (pick != null) return pick;
		// The big pigs down here taste as well as the ones at home.
		if (survivor.meals() < 3 && human.hungry < 19 && body.getHealth() > 12 && wears(EquipmentSlot.CHEST) + skill() > 1 && tried("pork") < 60) {
			Survivor.Task pork = survivor.food(4);
			if (pork != null) return pork;
		}
		// Two mushrooms in a bowl are a whole dinner, and they grow all over the place.
		if (survivor.meals() < 5 && skill() > 0 && hidden == 0 && tried("stew") < 90) {
			Survivor.Task stew = survivor.stew();
			if (stew != null) return stew;
		}
		// Nothing left to eat. Home only if that is round the corner, or if he starves otherwise.
		double home = gates.getOrDefault(Level.NETHER, List.of()).stream().mapToDouble(g -> g.distanceTo(pos)).min().orElse(1e9);
		if (survivor.meals() == 0 && (human.hungry < 18 && home < (body.getHealth() < 10 ? 400 : 260) || human.hungry < 11) && home < 1e9 && tried("home") < 5) {
			log("home for supper");
			tries.remove("fill");
			tries.remove("thin");
			BlockPos gate = gate();
			Survivor.Task light = gate == null ? rekindle() : null;
			return light != null ? light : gate != null ? enter(gate) : trek("back", gates.get(Level.NETHER).getLast(), 4, 20 * 60 * 4);
		}
		if (has(Items.BLAZE_ROD) + powder() / 2 >= 3) split("rods");
		if (survivor.blocks() < (quick() ? enough() ? 20 : 9 : enough() ? 40 : 20)) {
			// Everything out here is his own bridge, and without a stone in his hand he gets nowhere else.
			// First back over it to the last good rock, that is quicker than anything else.
			if (survivor.blocks() < 5 && firm != null && firm.distanceTo(pos) > 8 && firm.distanceTo(pos) < 110 && narrow() && tried("firm") < 24) return trek("back", firm, 3, 20 * 60);
			if (survivor.blocks() < 3 && narrow() && picks() > 20 && tried("reel") < 40) return reel();
			// By hand it takes for ever, so only what he needs right now.
			Survivor.Task t = survivor.mine("rubble", Survivor.RUBBLE, picks() > 0 ? quick() ? 48 : 128 : 30);
			if (t != Survivor.NONE) return t;
			if (survivor.blocks() < 3 && picks() > 20 && tried("reel") < 20) return reel();
			// Nothing out here but his own bridge. Back to where there is a mountain to eat.
			if (firm != null && firm.distanceTo(pos) > 8 && tried("firm") < 12) return trek("back", firm, 3, 20 * 60 * 2);
		}
		if (enough()) {
			split("pearls");
			return leaveNether();
		}
		if (powder() < Math.min(part(), genes.of(Gene.RODS) * 2)) {
			if (hoard.close()) {
				Survivor.Task t = hoard.next();
				if (t != null) return t;
			}
			return blazes();
		}
		split("rods");
		split("heap");
		Survivor.Task rich = hoard.next();
		if (rich != null) return rich;
		if (places.get("warped") != null && !places.get("warped").atY(0).closerThan(body.blockPosition().atY(0), 50) && survivor.blocks() < (quick() ? 40 : 90) && picks() > 200 && tried("stock") < 5) {
			// The way there leads over a lot of nothing.
			Survivor.Task t = survivor.mine("rubble", Survivor.RUBBLE, quick() ? 72 : 140);
			if (t != Survivor.NONE) return t;
		}
		return tallMen();
	}

	private Survivor.Task hunt(LivingEntity victim, String name, int most) {
		Survivor.Task t = new Survivor.Task(name) {
			@Override
			boolean tick() {
				if (victim instanceof Blaze && human.doing.matches("bridge|god.*|leap") && abyss()) {
					// Out there on a single plank they shoot him down. Let it come to him.
					shun.put(victim.getId(), age + 300);
					human.target = null;
					human.forget();
					return true;
				}
				if (victim.isAlive() && !victim.isRemoved() && victim.level() == level && victim.distanceTo(body) < 60) return false;
				Survivor.Task drops = survivor.loot(10);
				if (drops != null) survivor.order(drops);
				return true;
			}

			@Override
			LivingEntity victim() {
				return victim.isAlive() ? victim : null;
			}
		};
		t.most = most;
		return t;
	}

	/** Nothing in front of his feet for a long way down. */
	private boolean abyss() {
		BlockPos front = BlockPos.containing(pos.add(Vec3.directionFromRotation(0, body.getYRot()).scale(1.2)));
		for (BlockPos from : List.of(front, body.blockPosition(), BlockPos.containing(pos.add(body.getDeltaMovement().multiply(1, 0, 1).normalize().scale(1.2))))) {
			boolean deep = true;
			for (int i = 1; i < 6 && deep; i++) deep = !human.floor(from.below(i));
			if (deep) return true;
		}
		return false;
	}

	<T extends LivingEntity> T nearest(Class<T> type, double far, double high, Predicate<T> which) {
		T best = null;
		double least = 1e9;
		for (T e : level.getEntitiesOfClass(type, body.getBoundingBox().inflate(far, high, far), x -> x.isAlive() && which.test(x))) {
			double d = e.distanceTo(body) + Math.abs(e.getY() - pos.y) * 1.5 + (human.sees(e) ? 0 : 12);
			if (d >= least) continue;
			least = d;
			best = e;
		}
		return best;
	}

	/** Over solid ground and not out there over the lava, where only fools go after them. */
	private boolean comes(Blaze b) {
		BlockPos.MutableBlockPos p = b.blockPosition().mutable();
		for (int i = 0; i < 6; i++, p.move(Direction.DOWN)) {
			if (!level.getFluidState(p).isEmpty()) return false;
			if (human.floor(p)) return true;
		}
		return false;
	}

	/** It hovers out there and shoots. Whoever is out of its sight does not have to wait long: it comes looking. */
	private boolean cover(Blaze b) {
		Vec3 to = b.position().subtract(pos);
		Direction d = Direction.getApproximateNearest(to.x, 0, to.z);
		for (int y = 0; y < 2; y++) {
			BlockPos p = body.blockPosition().relative(d).above(y);
			if (!level.getBlockState(p).canBeReplaced() || !level.getEntitiesOfClass(LivingEntity.class, new AABB(p), LivingEntity::isAlive).isEmpty()) continue;
			if (y == 0 && !human.floor(p.below()) && !human.floor(p.relative(d.getClockWise())) && !human.floor(p.relative(d.getCounterClockWise()))) return false;
			human.steady();
			human.doing = "cover";
			human.look(Vec3.atCenterOf(p));
			human.hold(new ItemStack(human.material.getBlock()));
			if (level.getRandom().nextInt(new int[]{8, 5, 3, 2}[skill()]) != 0) return true;
			human.place(p, human.material);
			pack.take(x -> x.is(human.material.getBlock().asItem()), 1);
			return true;
		}
		return false;
	}

	private Survivor.Task tidying;

	/** All the walls he put up around the cage take the room they need to come out. */
	private boolean tidy(BlockPos cage) {
		Predicate<BlockState> own = s -> !s.isAir() && !s.is(net.minecraft.world.level.block.Blocks.NETHER_BRICKS) && Agent.builds(new ItemStack(s.getBlock()));
		java.util.function.Supplier<BlockPos> next = () -> {
			BlockPos best = null;
			for (BlockPos p : BlockPos.betweenClosed(cage.offset(-4, 0, -4), cage.offset(4, 3, 4))) if (own.test(level.getBlockState(p)) && !p.equals(body.blockPosition().below()) && shun.getOrDefault(p.hashCode(), 0) < age && (best == null || p.distSqr(body.blockPosition()) < best.distSqr(body.blockPosition()))) best = p.immutable();
			return best;
		};
		if (next.get() == null) return false;
		// Enough room is enough. He is here for the rods and not to dig the whole place free.
		java.util.function.BooleanSupplier roomy = () -> {
			int free = 0;
			for (BlockPos p : BlockPos.betweenClosed(cage.offset(-4, 0, -4), cage.offset(4, 1, 4))) if (level.getBlockState(p).isAir() && level.getBlockState(p.above()).isAir()) free++;
			return free > 50;
		};
		if (roomy.getAsBoolean()) return false;
		BlockPos[] at = {null};
		int[] n = {0};
		tidying = task("rubble", 500, () -> {
			if (nearest(Blaze.class, 14, 7, x -> human.sees(x) && x.getTarget() == body) != null) return true;
			if (at[0] == null || !own.test(level.getBlockState(at[0]))) {
				at[0] = roomy.getAsBoolean() ? null : next.get();
				n[0] = 0;
			}
			if (at[0] == null) return true;
			if (!human.fetch(at[0]) && ++n[0] > 120) {
				shun.put(at[0].hashCode(), age + 2400);
				at[0] = null;
			}
			return false;
		});
		return true;
	}

	private Survivor.Task blazes() {
		// One fight at a time, and none of them on half a heart.
		if (skill() > 0 && body.getHealth() < 15 && survivor.meals() > 0 && human.blocks > 8 && age > laid) {
			tired = true;
			return task("rest", 20, () -> body.getHealth() > 18);
		}
		Blaze b = nearest(Blaze.class, 20, 7, x -> human.sees(x) && comes(x) && shun.getOrDefault(x.getId(), 0) < age);
		BlockPos at = places.get("fortress");
		if (b != null) return hunt(b, "blaze", 500);
		if (at == null) {
			at = structure(BuiltinStructures.FORTRESS, 12);
			if (at == null) return wander("fortress");
			places.put("fortress", at);
			log("fortress " + (int) Math.sqrt(at.atY(0).distSqr(body.blockPosition().atY(0))));
		}
		BlockPos throne = null;
		double least = 1e9;
		for (StructurePiece p : pieces(BuiltinStructures.FORTRESS, at)) {
			if (!(p instanceof NetherFortressPieces.MonsterThrone)) continue;
			BlockPos c = p.getBoundingBox().getCenter().atY(p.getBoundingBox().minY() + 6);
			double d = c.distSqr(body.blockPosition());
			if (d < least) {
				least = d;
				throne = c;
			}
		}
		if (throne == null) throne = at.atY(64);
		if (throne.closerThan(body.blockPosition(), 14)) {
			split("fortress");
			// They come by themselves. Meanwhile he has something to eat.
			BlockPos mid = throne, cage = Eyes.find(level, throne, 1, 10, 10, x -> x.is(Blocks.SPAWNER), (p, x) -> Math.sqrt(p.distSqr(mid)));
			if (cage == null && throne.closerThan(body.blockPosition(), 5)) return wander("fortress");
			BlockPos by = cage == null ? throne : cage;
			if (cage != null && cage.closerThan(body.blockPosition(), 3.5) || cage == null) {
				if (cage != null && tidy(cage)) return tidying;
				int[] n = {0};
				var some = level.getEntitiesOfClass(Blaze.class, body.getBoundingBox().inflate(30, 16, 30), Blaze::isAlive);
				log("blazes " + some.size() + " seen " + some.stream().filter(human::sees).count() + " over ground " + some.stream().filter(this::comes).count() + " shunned " + some.stream().filter(x -> shun.getOrDefault(x.getId(), 0) >= age).count() + " after him " + some.stream().filter(x -> x.getTarget() == body).count());
				return task("wait", 130, () -> {
					if (!human.snack()) {
						human.steady();
						human.look(Vec3.atCenterOf(by).add(0, 1.5, 0));
					}
					Blaze sniper = nearest(Blaze.class, 36, 16, x -> human.sees(x) && !comes(x) && x.getTarget() == body);
					if (sniper != null && skill() > 0 && human.blocks > 12 && cover(sniper)) return false;
					if (++n[0] > 100) {
						Blaze any = nearest(Blaze.class, 28, 12, x -> comes(x) && shun.getOrDefault(x.getId(), 0) < age);
						if (any != null) {
							shun.put(any.getId(), age + 900);
							detour = hunt(any, "blaze", 400);
						}
						return true;
					}
					return nearest(Blaze.class, 20, 7, x -> human.sees(x) && comes(x) && shun.getOrDefault(x.getId(), 0) < age) != null;
				});
			}
			return task("cage", 400, () -> {
				if (human.approach(by) && by.closerThan(body.blockPosition(), 3.5)) return true;
				if (by.closerThan(body.blockPosition(), 5)) human.travel(Vec3.atBottomCenterOf(by.above()), 2.4);
				return human.lost > 200;
			});
		}
		return trek("fortress", Vec3.atBottomCenterOf(throne), 5, 20 * 60 * 6);
	}

	/** Where the forest with all the Endermen is, or null if there is none far and wide. */
	BlockPos forest() {
		BlockPos at = places.get("warped");
		if (at != null || age < barren) return at;
		var found = level.findClosestBiome3d(b -> b.is(Biomes.WARPED_FOREST), body.blockPosition(), 1600, 32, 64);
		if (found == null) {
			barren = age + 1200;
			return null;
		}
		// The same forest at every height, and up under the roof there is nothing but caves.
		at = found.getFirst().atY(Math.clamp(found.getFirst().getY(), 45, 75));
		places.put("warped", at);
		log("warped " + (int) Math.sqrt(at.distSqr(body.blockPosition())));
		return at;
	}

	private int barren;
	final Hoard hoard = new Hoard(this);

	void remember(String what, BlockPos at) {
		places.put(what, at);
	}

	/** Where they live the ground is blue, and there are so many that nobody has to wait for the night. */
	private Survivor.Task tallMen() {
		human.lost = 0;
		adrift.removeIf(b -> b.isRemoved() || b.level() != level);
		for (AbstractBoat b : adrift) {
			if (!b.getPassengers().isEmpty() || b.distanceTo(body) > 28 || shun.getOrDefault(b.getId(), 0) > age) continue;
			// Left behind in the heat of the moment. There is no second one over here.
			shun.put(b.getId(), age + 1200);
			return task("tall", 260, () -> {
				if (b.isRemoved() || !b.getPassengers().isEmpty()) return true;
				if (b.distanceTo(body) > 3.4) {
					human.travel(b.position(), 2.4);
					return human.lost > 100;
				}
				human.look(b.position().add(0, 0.3, 0));
				human.steady();
				human.swing();
				human.noise(b.blockPosition(), SoundEvents.ITEM_PICKUP, 0.3F, 1.2F);
				gain(b.getPickResult());
				b.discard();
				return true;
			});
		}
		// Up and down takes far longer than straight ahead, and whoever can be seen comes here by himself.
		Enderman e = level.getEntitiesOfClass(Enderman.class, body.getBoundingBox().inflate(60, 30, 60), x -> x.isAlive() && shun.getOrDefault(x.getId(), 0) < age).stream().min(java.util.Comparator.comparingDouble(x -> x.distanceTo(body) + 2 * Math.abs(x.getY() - body.getY()) + (x.getTarget() == body ? -12 : 0) + (x.distanceTo(body) < 60 && human.sees(x) ? -20 : 25))).orElse(null);
		if (e != null) {
			if (survivor.blocks() < 12) {
				Survivor.Task t = survivor.mine("rubble", Survivor.RUBBLE, 32);
				if (t != Survivor.NONE) return t;
			}
			// They feel a look from sixty blocks away, and then they come to him. Nobody climbs up a cliff for that.
			if (human.sees(e) && e.distanceTo(body) < 60) return quarrel(e);
			Enderman far = e;
			int[] n = {0, 0};
			double[] best = {far.distanceTo(body)};
			return task("tall", 400, () -> {
				Enderman mad = nearest(Enderman.class, 14, 8, x -> x.getTarget() == body && human.sees(x));
				if (mad != null) {
					detour = quarrel(mad);
					return true;
				}
				if (!far.isAlive() || human.sees(far) && far.distanceTo(body) < 56 || far.distanceTo(body) > 70) return true;
				// No step closer for a while: there is no way to that one.
				if (far.distanceTo(body) < best[0] - 2) {
					best[0] = far.distanceTo(body);
					n[1] = n[0];
				}
				if (human.lost > 60 || ++n[0] > 300 || n[0] - n[1] > 80) {
					shun.put(far.getId(), age + 900);
					return true;
				}
				if (nearest(Enderman.class, 16, 8, x -> x.getTarget() == body) != null || !human.snack()) human.travel(far.position(), 6);
				return false;
			});
		}
		BlockPos at = forest();
		if (at == null) return wander("warped");
		if (level.getBiome(body.blockPosition()).is(Biomes.WARPED_FOREST)) {
			split("warped");
			var r = level.getRandom();
			for (int i = 0; i < 12; i++) {
				BlockPos p = place(level, body.blockPosition(), 16 + r.nextInt(24));
				if (p != null && level.getBiome(p).is(Biomes.WARPED_FOREST)) return trek("warped", Vec3.atBottomCenterOf(p), 4, 400);
			}
		}
		if (at.atY(0).closerThan(body.blockPosition().atY(0), 14)) places.remove("warped");
		return trek("warped", Vec3.atBottomCenterOf(at), 10, 20 * 60 * 5);
	}

	/** They are too tall for a low roof. He stands under it and hits their legs. */
	private Survivor.Task quarrel(Enderman e) {
		if (boats() && skill() > 0 && body.getHealth() > 9 && tried("sunk") < 400) return new Dinghy(e);
		// Without a boat the good ones simply fight him, shield in one hand, sword in the other. Only a hurt one builds a roof first.
		boolean fights = body.getOffhandItem().is(Items.SHIELD) && age > bruised;
		if (age < stuffy) return fights && body.getHealth() > 9 && level.getEntitiesOfClass(Enderman.class, body.getBoundingBox().inflate(9, 4, 9), x -> x != e && x.getTarget() == body).size() < 2 ? new Duel(e) : new Nook(e);
		return !genes.yes(Gene.ROOF) && fights && body.getHealth() > 13 && nearest(Enderman.class, 9, 4, x -> x != e && x.getTarget() == body) == null ? new Duel(e) : new Nook(e);
	}

	/** Under his roof nobody came for a while. Until then he goes after them himself. */
	private int stuffy;

	/** They only jump after people by themselves. He is one, so it does. */
	private void leap(Enderman e) {
		var r = level.getRandom();
		for (int i = 0; i < 30; i++) {
			double a = r.nextDouble() * Math.PI * 2, far = 2.5 + r.nextDouble() * (i < 12 ? 2 : 8);
			if (e.teleport(pos.x + Math.sin(a) * far, pos.y + r.nextInt(i < 12 ? 3 : 7), pos.z + Math.cos(a) * far)) return;
		}
	}

	private double gap(net.minecraft.world.entity.Entity e) {
		AABB b = e.getBoundingBox();
		return Math.hypot(Math.max(0, Math.max(b.minX - pos.x, pos.x - b.maxX)), Math.max(0, Math.max(b.minZ - pos.z, pos.z - b.maxZ)));
	}

	private AbstractBoat launch(LivingEntity e) {
		ItemStack item = pack.first(s -> s.is(ItemTags.BOATS));
		if (item.isEmpty()) return null;
		var type = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getValue(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item.getItem()));
		if (!(type.create(level, net.minecraft.world.entity.EntitySpawnReason.EVENT) instanceof AbstractBoat b)) return null;
		// Nobody can put one right under him. But whoever stands close enough to a boat climbs in by himself, so: right beside him.
		Vec3 best = null;
		double least = 4.4;
		for (int i = 0; i < 40; i++) {
			double along = (i / 4 % 5 - 2) * 0.35, off = i % 2 == 0 ? 1.07 : -1.07;
			Vec3 at = e.position().add(i % 4 < 2 ? off : along, i / 20 + 0.05, i % 4 < 2 ? along : off);
			double d = at.distanceTo(body.position());
			if (d >= least) continue;
			b.setPos(at);
			if (!level.noCollision(b, b.getBoundingBox()) || !b.getBoundingBox().inflate(0.2, -0.01, 0.2).intersects(e.getBoundingBox())) continue;
			least = d;
			best = at;
		}
		if (best == null) return null;
		b.setPos(best);
		b.setYRot(body.getYRot());
		level.addFreshEntity(b);
		human.swing();
		pack.take(s -> s.is(item.getItem()), 1);
		adrift.add(b);
		return b;
	}

	private int moor, afloat;

	/** The long black ones hit hard, but sitting in a boat they reach nobody. And a blaze in a boat can't hang around up there any more. The same goes for everybody else who only has a sword. */
	private final java.util.Map<Integer, Integer> cramped = new java.util.HashMap<>();
	private int plugged, rowed;

	/** Water runs into the shaft behind him. Up and down for air takes for ever: he walls himself in, and it is gone. */
	private boolean plug() {
		if (Lane.kind(level) != Level.OVERWORLD || !body.isUnderWater() || human.blocks < 6 || plugged > 500 || !List.of("down", "room", "iron", "lava").contains(state())) return false;
		BlockPos me = body.blockPosition();
		List<BlockPos> holes = new ArrayList<>();
		int walls = 0;
		if (level.getFluidState(me.above(2)).isEmpty() && !human.floor(me.above(2)) && level.getFluidState(me.above()).isEmpty()) return false;
		holes.add(me.above(2));
		for (Direction d : Direction.Plane.HORIZONTAL) for (int y = 1; y >= 0; y--) {
			BlockPos p = me.relative(d).above(y);
			if (level.getBlockState(p).canBeReplaced()) holes.add(p);
			else walls++;
		}
		// In the open sea that is no use.
		if (walls < 5) return false;
		holes.removeIf(p -> !level.getBlockState(p).canBeReplaced() || new AABB(p).intersects(body.getBoundingBox()));
		if (holes.isEmpty()) {
			// Shut, and what is left in here is his to drink.
			for (BlockPos p : List.of(me, me.above())) if (level.getFluidState(p).isSource()) holes.add(p);
			if (holes.isEmpty()) return false;
		}
		plugged += 2;
		human.calm = true;
		human.chore = () -> {
			human.steady();
			human.doing = "plug";
			BlockPos p = holes.getFirst();
			human.look(Vec3.atCenterOf(p));
			human.hold(new ItemStack(human.material.getBlock()));
			if (plugged % new int[]{12, 8, 6, 4}[skill()] != 0) return;
			human.place(p, human.material);
			if (new AABB(p).intersects(body.getBoundingBox())) {
				// One stone in and out again soaks it up.
				level.removeBlock(p, false);
				return;
			}
			pack.take(x -> x.is(human.material.getBlock().asItem()), 1);
		};
		return true;
	}

	private boolean skiff() {
		if (skill() < 1 || Lane.kind(level) == Level.END) return false;
		net.minecraft.world.entity.Mob wild = null, tame = null;
		int others = 0;
		for (net.minecraft.world.entity.Mob m : level.getEntitiesOfClass(net.minecraft.world.entity.Mob.class, body.getBoundingBox().inflate(7, 2, 7), m -> m.isAlive() && m instanceof net.minecraft.world.entity.monster.Enemy && !(m instanceof Enderman) && !(m instanceof net.minecraft.world.entity.monster.Creeper) && !m.isHolding(Items.BOW) && human.sees(m) && cramped.getOrDefault(m.getId(), 0) < age)) {
			double d = m.distanceTo(body);
			if (m.getVehicle() instanceof AbstractBoat) {
				if (d < 5 && (tame == null || d < tame.distanceTo(body))) tame = m;
			} else if (m.getTarget() == body && !m.isPassenger() && m.getBbWidth() < 1.3) {
				others++;
				if (wild == null || d < wild.distanceTo(body)) wild = m;
			}
		}
		if (wild != null && (wild.distanceTo(body) > 4.4 || !boats() || Lane.kind(level) == Level.OVERWORLD && pack.count(s -> s.is(ItemTags.BOATS)) < 2 && splits.containsKey("pearls") || moor > 40 || !(wild instanceof net.minecraft.world.entity.monster.skeleton.WitherSkeleton) && !(wild instanceof net.minecraft.world.entity.monster.piglin.AbstractPiglin) && !(wild instanceof Blaze) && others < 2 && body.getHealth() > 9)) wild = null;
		// With half a heart there are better ideas than a boat.
		if (hidden == 0 && body.getHealth() < 9 && human.blocks > 8 && body.onGround() && crowd() > 0) return false;
		if (wild == null) moor = Math.max(0, moor - 1);
		if (wild == null && tame == null) return afloat > 0 && moorings();
		afloat = 200;
		human.target = null;
		human.calm = true;
		net.minecraft.world.entity.Mob loose = wild, foe = tame;
		human.chore = () -> {
			human.guards();
			human.steady();
			human.doing = "boat";
			if (loose != null) {
				human.look(loose.position().add(0, 0.1, 0));
				human.hold(pack.first(s -> s.is(ItemTags.BOATS)));
				if (++moor % new int[]{12, 7, 4, 3}[skill()] != 0) return;
				boolean sits = launch(loose) != null;
				log((sits ? "boat under " : "no room under ") + loose.getType().toShortString() + String.format(" %.1f", loose.distanceTo(body)));
				moor = sits ? 0 : moor + 8;
				// Under a low roof no boat fits. Then the sword, and no second thought.
				if (!sits) cramped.put(loose.getId(), age + 160);
				return;
			}
			double gap = gap(foe);
			Vec3 away = pos.subtract(foe.position()).multiply(1, 0, 1).normalize();
			if (gap > 2.7) human.dir(away.scale(-1));
			else if (gap < 1.8 && human.floor(BlockPos.containing(pos.add(away.scale(0.9))).below())) human.dir(away);
			if (human.strike(foe)) last = foe;
			else if (gap < 1.6 && human.ready() < 0.7) human.guard(5);
		};
		return true;
	}

	/** Nobody left in there: he takes his boats along again. */
	private boolean moorings() {
		afloat--;
		adrift.removeIf(b -> b.isRemoved() || b.level() != level);
		if (body.getHealth() < 9) return false;
		for (AbstractBoat b : adrift) {
			if (!b.getPassengers().isEmpty() || b.distanceTo(body) > 6) continue;
			human.target = null;
			human.chore = () -> {
				human.guards();
				human.doing = "boat";
				if (b.distanceTo(body) > 3.2) {
					human.travel(b.position(), 2.4);
					return;
				}
				human.steady();
				human.look(b.position().add(0, 0.3, 0));
				if (afloat % 5 != 0) return;
				human.swing();
				human.noise(b.blockPosition(), SoundEvents.ITEM_PICKUP, 0.3F, 1.2F);
				gain(b.getPickResult());
				b.discard();
			};
			return true;
		}
		return false;
	}

	/** A boat under his feet, and he sits in it: no jumping away any more, and his arms are shorter than a sword. */
	/** When he last had a bed ready for her. */
	int bombs = -99;
	private final List<AbstractBoat> adrift = new ArrayList<>();

	private final class Dinghy extends Survivor.Task {
		private Enderman foe;
		private final List<AbstractBoat> out = new ArrayList<>();
		private int set, stare, dull, felled;

		Dinghy(Enderman foe) {
			super("tall");
			this.foe = foe;
			most = 1200;
		}

		@Override
		void missed() {
			shun.put(foe.getId(), Runner.this.age + 600);
			fetch(true);
		}

		/** Whatever is empty and within reach goes back into the bag. */
		private boolean fetch(boolean all) {
			out.removeIf(b -> b.isRemoved() || b.level() != level);
			for (AbstractBoat b : out) {
				if (!b.getPassengers().isEmpty()) continue;
				if (b.distanceTo(body) > 3.4) {
					if (all || b.distanceTo(body) > 24) continue;
					human.travel(b.position(), 2.4);
					return true;
				}
				human.look(b.position().add(0, 0.3, 0));
				human.steady();
				if (all || ++set > 4) {
					set = 0;
					human.swing();
					human.noise(b.blockPosition(), SoundEvents.ITEM_PICKUP, 0.3F, 1.2F);
					gain(b.getPickResult());
					b.discard();
				}
				return true;
			}
			return false;
		}

		@Override
		boolean tick() {
			human.guards();
			human.calm = true;
			if (body.getHealth() < 9) {
				fetch(true);
				detour = new Nook(foe);
				return true;
			}
			if (out.isEmpty() && !roomy()) {
				// On a narrow bridge nobody can jump to him, and he falls off it.
				human.travel(foe.position(), 5);
				if (++shaky < 300) return false;
				shun.put(foe.getId(), Runner.this.age + 600);
				return true;
			}
			Enderman wild = null, tame = null, next = null;
			double least = 61;
			for (Enderman e : level.getEntitiesOfClass(Enderman.class, body.getBoundingBox().inflate(60, 30, 60), LivingEntity::isAlive)) {
				double d = e.distanceTo(body);
				if (e.getVehicle() instanceof AbstractBoat) {
					if (d < 12 && shun.getOrDefault(e.getId(), 0) < Runner.this.age && (tame == null || d < tame.distanceTo(body))) tame = e;
				} else if (e.getTarget() == body) {
					if (wild == null || d < wild.distanceTo(body)) wild = e;
				} else if (d < least && human.sees(e) && shun.getOrDefault(e.getId(), 0) < Runner.this.age) {
					least = d;
					next = e;
				}
			}
			if (wild != null && wild.distanceTo(body) < 4.6 && (dull < 50 || tame == null)) {
				foe = wild;
				if (boats() && dull < 50) {
					human.steady();
					human.look(wild.position().add(0, 0.1, 0));
					human.hold(pack.first(s -> s.is(ItemTags.BOATS)));
					dull++;
					if (++set < new int[]{12, 7, 4, 3}[skill()] || !human.sees(wild)) return false;
					set = 0;
					AbstractBoat under = launch(wild);
					boolean sits = under != null;
					if (sits) out.add(under);
					log((sits ? "boat under " : "no room under ") + wild.getId() + " " + String.format("%.1f", wild.distanceTo(body)));
					if (sits) dull = 0;
					else dull += 10;
					return false;
				}
				// No boat left for this one. Then the old way.
				if (human.strike(wild)) dull = Math.max(0, dull - 10);
				if (gap(wild) < 2 && human.ready() < 0.7) human.dir(pos.subtract(wild.position()));
				if (++idle < 160) return false;
				log("out of boats");
				shun.put(wild.getId(), Runner.this.age + 300);
				return true;
			}
			if (tame != null) {
				foe = tame;
				double gap = gap(tame);
				// A stone or a stem in between: around it, and closer.
				if (gap > 2.7 || idle > 15 && !human.sees(tame)) human.travel(tame.position(), idle > 15 ? 1.3 : 2.6);
				else if (gap < 1.7) human.dir(pos.subtract(tame.position()));
				else human.steady();
				if (human.sees(tame) && human.strike(tame)) {
					idle = 0;
					if (!tame.isAlive()) {
						felled++;
						log("felled " + felled + " in a boat");
					}
				} else if (++idle > 90) {
					log("can't reach him in his boat, " + String.format("%.1f", gap) + " " + human.sees(tame) + " " + human.ready());
					shun.put(tame.getId(), Runner.this.age + 600);
					return true;
				}
				return false;
			}
			dull = 0;
			if (wild != null) {
				// He is on his way. The boat is in the hand already.
				human.steady();
				human.look(wild.getEyePosition());
				if (boats()) human.hold(pack.first(s -> s.is(ItemTags.BOATS)));
				if (++set % 24 == 0) leap(wild);
				if (++idle < 200) return false;
				log("nobody comes, " + (int) wild.distanceTo(body));
				shun.put(wild.getId(), Runner.this.age + 600);
				return true;
			}
			Survivor.Task drops = survivor.loot(9);
			if (drops != null) {
				detour = drops;
				fetch(true);
				return true;
			}
			if (fetch(false)) return ++idle > 400;
			if (next == null || !boats()) return true;
			foe = next;
			idle = 0;
			human.steady();
			human.look(next.getEyePosition());
			if (++stare <= new int[]{16, 10, 6, 4}[skill()]) return false;
			stare = 0;
			next.setTarget(body);
			next.startPersistentAngerTimer();
			return false;
		}

		private boolean roomy() {
			int n = 0;
			BlockPos me = body.blockPosition();
			for (BlockPos p : BlockPos.betweenClosed(me.offset(-2, 0, -2), me.offset(2, 0, 2))) for (int y = -1; y < 2; y++) if (human.floor(p.above(y - 1)) && human.empty(p.above(y))) {
				n++;
				break;
			}
			return n > 13;
		}

		private int idle, shaky;
	}

	private int bruised;

	/** One tall man, eye to eye. The shield stops his arms, and in between there is time for a stroke. */
	/** How much of what is around that place is a hole, and how deep nobody knows. */
	private int holes(BlockPos p) {
		int n = 0;
		for (BlockPos q : BlockPos.betweenClosed(p.offset(-3, 0, -3), p.offset(3, 0, 3))) {
			boolean deep = true;
			for (int y = 1; y > -4 && deep; y--) deep = !human.floor(q.above(y));
			if (deep) n++;
		}
		return n;
	}

	/** Where he can take a few hits without falling off. Right here if that is good enough. */
	private BlockPos footing() {
		BlockPos me = body.blockPosition(), best = me;
		double least = holes(me);
		if (least < 3) return me;
		for (BlockPos p : BlockPos.betweenClosed(me.offset(-7, -2, -7), me.offset(7, 2, 7))) {
			if (!human.floor(p.below()) || !human.empty(p) || !human.empty(p.above())) continue;
			double d = Math.sqrt(p.distSqr(me)) * 0.6;
			if (d >= least) continue;
			double v = d + holes(p);
			if (v >= least) continue;
			least = v;
			best = p.immutable();
		}
		return best;
	}

	private final class Duel extends Survivor.Task {
		private final Enderman foe;
		private Enderman next;
		private BlockPos ground;
		private int moving;
		private int stare, idle, far, called;
		private double least = 1e9;

		Duel(Enderman foe) {
			super("tall");
			this.foe = foe;
			most = 700;
		}

		@Override
		void missed() {
			shun.put(foe.getId(), Runner.this.age + 600);
		}

		@Override
		boolean tick() {
			if (!foe.isAlive()) {
				log("duel won, hp " + (int) body.getHealth() + " pearls " + has(Items.ENDER_PEARL));
				// The next one is on his way already. What the last one dropped does not run away.
				Enderman more = nearest(Enderman.class, 16, 6, x -> x != foe && x.getTarget() == body);
				if (more != null && body.getHealth() > 9) {
					detour = new Duel(more);
					return true;
				}
				Survivor.Task drops = survivor.loot(9);
				if (drops != null) detour = drops;
				return true;
			}
			human.guards();
			human.calm = true;
			int mad = 0;
			for (Enderman e : level.getEntitiesOfClass(Enderman.class, body.getBoundingBox().inflate(9, 4, 9), LivingEntity::isAlive)) if (e.getTarget() == body) mad++;
			if (body.getHealth() < 7 || mad > (School.easy() && body.getHealth() > 12 ? 3 : 2)) {
				log("duel lost, hp " + (int) body.getHealth() + " mad " + mad);
				bruised = Runner.this.age + 400;
				detour = new Nook(foe);
				return true;
			}
			double gap = foe.distanceTo(body);
			boolean sees = human.sees(foe);
			if (ground == null) ground = footing();
			if (mad == 0 && moving < 60 && Vec3.atBottomCenterOf(ground).distanceTo(pos) > 1.2) {
				// One hit, and whoever fights at the edge lies in the lava.
				moving++;
				human.travel(Vec3.atBottomCenterOf(ground), 0.8);
				return false;
			}
			if (foe.getTarget() != body) {
				stare = sees && gap < 62 ? stare + 1 : 0;
				if (stare == 0) {
					if (gap < least - 1.5) {
						least = gap;
						far = 0;
					}
					human.travel(foe.position(), 6);
					if (++far < 90 && human.lost < 60) return false;
					missed();
					return true;
				}
				human.steady();
				human.look(foe.getEyePosition());
				if (stare > new int[]{16, 10, 6, 4}[skill()]) {
					foe.setTarget(body);
					foe.startPersistentAngerTimer();
				}
				return false;
			}
			if (gap > 5 && mad < 2 && body.getHealth() > 14 && skill() > 1) {
				// While that one is still on his way, he calls the next.
				if (next == null || !next.isAlive() || next.getTarget() == body || !human.sees(next)) next = nearest(Enderman.class, 24, 10, x -> x != foe && x.getTarget() != body && human.sees(x));
				if (next != null) {
					human.steady();
					human.look(next.getEyePosition());
					if (++called > new int[]{16, 10, 6, 4}[skill()]) {
						called = 0;
						next.setTarget(body);
						next.startPersistentAngerTimer();
					}
					if (++idle % 16 == 15) leap(foe);
					return false;
				}
			}
			human.look(foe.getEyePosition().add(0, -0.8, 0));
			if (gap > 5 || !sees) {
				human.steady();
				if (gap < 7) human.guard(5);
				else if (idle % 14 == 13) leap(foe);
				if (++idle < 120) return false;
				missed();
				return true;
			}
			human.steady();
			Vec3 away = pos.subtract(foe.position()).multiply(1, 0, 1).normalize();
			if (gap > 2.8) {
				if (human.floor(BlockPos.containing(pos.subtract(away.scale(0.9))).below())) human.dir(away.scale(-1));
			} else if (gap < 1.9 && human.ready() < 0.8 && human.floor(BlockPos.containing(pos.add(away.scale(0.9))).below())) human.dir(away);
			if (human.strike(foe)) {
				last = foe;
				idle = 0;
			} else {
				if (human.ready() < 0.75) human.guard(5);
				if (++idle > 100) {
					missed();
					return true;
				}
			}
			return false;
		}
	}

	private final class Nook extends Survivor.Task {
		private Enderman foe;
		private BlockPos at;
		private final List<BlockPos> roof = new ArrayList<>();
		private int still, stare, idle, pushed, blunt, jam, jams;

		Nook(Enderman foe) {
			super("tall");
			this.foe = foe;
			most = 900;
		}

		@Override
		void missed() {
			shun.put(foe.getId(), Runner.this.age + 600);
		}

		private boolean site() {
			BlockPos me = body.blockPosition();
			double least = 1e9;
			for (BlockPos p : BlockPos.betweenClosed(me.offset(-5, -2, -5), me.offset(5, 2, 5))) {
				if (!human.floor(p.below())) continue;
				double cost = p.distManhattan(me);
				if (cost >= least) continue;
				boolean fits = true;
				int walls = 0;
				for (BlockPos q : BlockPos.betweenClosed(p.offset(-1, 0, -1), p.offset(1, 1, 1))) {
					BlockState s = level.getBlockState(q);
					if (!s.getFluidState().isEmpty()) fits = false;
					boolean open = s.getCollisionShape(level, q).isEmpty();
					if (!open && q.getX() == p.getX() && q.getZ() == p.getZ()) fits = false;
					if (!open) walls++;
				}
				// A step down at the edge, and they fit under the roof.
				for (BlockPos q : BlockPos.betweenClosed(p.offset(-1, -1, -1), p.offset(1, -1, 1))) if (!human.floor(q)) {
					cost += 1.5;
					if (!level.getFluidState(q).isEmpty()) fits = false;
				}
				if (!fits || walls > 5 || cost + walls >= least) continue;
				least = cost + walls;
				at = p.immutable();
			}
			stare = 0;
			if (at == null) return false;
			// One post at the corner, and from there round and round.
			int[][] order = {{1, -1, 0}, {0, -1, 1}, {-1, -1, 0}, {0, -1, -1}, {1, -1, 1}, {1, -1, -1}, {-1, -1, 1}, {-1, -1, -1}, {1, 0, 1}, {1, 1, 1}, {1, 2, 1}, {0, 2, 1}, {1, 2, 0}, {0, 2, 0}, {-1, 2, 1}, {1, 2, -1}, {0, 2, -1}, {-1, 2, 0}, {-1, 2, -1}};
			for (int[] o : order) if (o[1] != -1 || !human.floor(at.offset(o[0], -1, o[2]))) roof.add(at.offset(o[0], o[1], o[2]));
			return true;
		}

		/** Under his roof, or at least on it. Nobody gets him out of there. */
		boolean snug() {
			return at != null && Vec3.atBottomCenterOf(at).distanceTo(pos) < 1.3;
		}

		@Override
		boolean tick() {
			human.guards();
			human.calm = true;
			if (at == null && !site()) {
				human.travel(foe.position(), 6);
				return age > 200;
			}
			if (out != null) {
				// From under the roof one does not see far. Three steps out, a dirty look at everybody around, and back in.
				Vec3 spot = Vec3.atBottomCenterOf(out);
				int mad = 0;
				boolean near = false;
				for (Enderman e : around()) if (e.getTarget() == body) {
					mad++;
					near |= e.distanceTo(body) < 9;
				}
				if (near || mad > 2 || ++outside > 140) {
					out = null;
				} else if (pos.distanceTo(spot) > 0.7) human.travel(spot, 0.5);
				else if (!glare(victim(9))) outside += 6;
				if (out != null) return false;
			}
			Vec3 stand = Vec3.atBottomCenterOf(at);
			if (idle > 12 && foe.isAlive() && foe.distanceTo(body) < 5.5) {
				// Just out of reach. One step towards him, the roof is wide enough for that.
				Vec3 lean = foe.position().subtract(stand).multiply(1, 0, 1);
				if (lean.length() > 0.1) stand = stand.add(lean.normalize().scale(0.7));
			}
			if (stand.distanceTo(pos) > 0.14) {
				if (stand.distanceTo(pos) < 1.5 && Math.abs(stand.y - pos.y) < 0.6) {
					human.steady();
					human.dir(stand.subtract(pos));
				} else human.travel(stand, 0.3);
				if (stand.distanceTo(pos) > 0.5) {
					// One of them stands in his place, or a stone does. Hits him, and if that does not help he builds where he is.
					if (++jam < 12) return false;
					Enderman there = nearest(Enderman.class, 3.4, 3, x -> human.sees(x));
					if (there != null && human.strike(there)) foe = there;
					if (jam > 45) {
						log("jammed");
						jam = 0;
						at = null;
						roof.clear();
						return ++jams > 2;
					}
					return false;
				}
			}
			jam = 0;
			BlockPos cell = null;
			boolean taken = false;
			for (BlockPos p : roof) {
				if (!level.getBlockState(p).canBeReplaced()) continue;
				if (!level.getEntitiesOfClass(LivingEntity.class, new AABB(p), LivingEntity::isAlive).isEmpty()) {
					taken = true;
					continue;
				}
				cell = p;
				break;
			}
			if (cell != null) {
				if (human.blocks < 1) {
					Survivor.Task t = survivor.mine("rubble", Survivor.RUBBLE, 24);
					shun.put(foe.getId(), Runner.this.age + 100);
					if (t != Survivor.NONE) detour = t;
					return true;
				}
				human.look(Vec3.atCenterOf(cell));
				human.hold(new ItemStack(human.material.getBlock()));
				if (++still < new int[]{8, 5, 3, 2}[skill()]) return false;
				still = 0;
				human.place(cell, human.material);
				pack.take(x -> x.is(human.material.getBlock().asItem()), 1);
				return false;
			}
			if (taken && ++pushed > 60) {
				// One of them stands in the middle of it. Not here, then.
				at = null;
				roof.clear();
				pushed = 0;
				return false;
			}
			human.steady();
			if (body.getHealth() < 11 && survivor.meals() > 0) {
				human.feed();
				return false;
			}
			// Whoever comes too close gets it, one after the other. Meanwhile he picks a quarrel with everybody else he can see.
			Enderman close = nearest(Enderman.class, 4.5, 3, x -> shun.getOrDefault(x.getId(), 0) < Runner.this.age), next = null;
			double least = 1e9;
			int angry = 0;
			for (Enderman e : level.getEntitiesOfClass(Enderman.class, body.getBoundingBox().inflate(60, 30, 60), LivingEntity::isAlive)) {
				double d = e.distanceTo(body);
				if (e.getTarget() == body) {
					angry++;
					if (d > 5 && (Nook.this.age + e.getId()) % 24 == 0) leap(e);
				} else if (skill() > 0 && d < least && human.sees(e)) {
					least = d;
					next = e;
				}
			}
			if (close != null) {
				foe = close;
				if (human.strike(close)) {
					hits++;
					age = Math.min(age, most - 200);
					idle = 0;
				} else idle++;
				if (idle > 70) {
					// That one stands behind his own post. The next, please, and if there is none he builds somewhere else.
					log("out of reach " + String.format("%.1f", close.distanceTo(body)) + " " + human.sees(close));
					shun.put(close.getId(), Runner.this.age + 400);
					idle = 0;
					if (++blunt < 3) return false;
					return true;
				}
				if (next == null || angry > 3 || human.ready() > 0.55) return false;
			} else if (age % 5 == 0) {
				Survivor.Task drops = survivor.loot(7);
				if (drops != null && angry == 0) {
					detour = drops;
					return true;
				}
			}
			if (next != null && angry < 5) {
				glare(next);
				bored = 0;
				return false;
			}
			if (close != null) return false;
			if (angry > 0) {
				human.look(foe.isAlive() ? foe.getEyePosition() : body.getEyePosition().add(body.getLookAngle()));
				bored += 1;
			} else bored += 4;
			if (angry == 0 && trips < 6) {
				out = lookout();
				trips++;
				outside = 0;
				if (out != null) return false;
			}
			if (bored < 240) return false;
			log("bored " + angry + " hits " + hits + " after " + age + " others " + level.getEntitiesOfClass(Enderman.class, body.getBoundingBox().inflate(40, 20, 40)).size() + " " + level.getEntitiesOfClass(Enderman.class, body.getBoundingBox().inflate(72, 48, 72)).size() + " enemies " + level.getEntitiesOfClass(net.minecraft.world.entity.Mob.class, body.getBoundingBox().inflate(72, 48, 72), m -> m instanceof net.minecraft.world.entity.monster.Enemy).size());
			if (foe.isAlive()) shun.put(foe.getId(), Runner.this.age + 600);
			if (hits < 28) stuffy = Runner.this.age + 9000;
			return true;
		}

		private BlockPos out;
		private int outside, trips;

		private List<Enderman> around() {
			return level.getEntitiesOfClass(Enderman.class, body.getBoundingBox().inflate(60, 30, 60), LivingEntity::isAlive);
		}

		/** Somebody he can see and who has nothing against him so far, but not right beside him. */
		private Enderman victim(double least) {
			Enderman best = null;
			double most = 41;
			for (Enderman e : around()) {
				double d = e.distanceTo(body);
				if (e.getTarget() == body || d < least || d >= most || !human.sees(e)) continue;
				most = d;
				best = e;
			}
			return best;
		}

		/** They cannot stand being looked at. */
		private boolean glare(Enderman e) {
			if (e == null) return false;
			if (e != glared) stare = 0;
			glared = e;
			human.steady();
			human.look(e.getEyePosition());
			if (++stare <= new int[]{16, 10, 6, 4}[skill()]) return true;
			stare = 0;
			e.setTarget(body);
			e.startPersistentAngerTimer();
			return true;
		}

		/** A place a few steps from the roof from where he can see one of them. */
		private BlockPos lookout() {
			List<Enderman> all = around().stream().filter(e -> e.distanceTo(body) > 9).sorted(java.util.Comparator.comparingDouble(e -> e.distanceTo(body))).limit(6).toList();
			BlockPos best = null;
			double least = 1e9;
			for (BlockPos p : BlockPos.betweenClosed(at.offset(-5, -1, -5), at.offset(5, 2, 5))) {
				double d = p.distManhattan(at);
				if (d < 2 || d >= least || !human.floor(p.below()) || !human.empty(p) || !human.empty(p.above())) continue;
				Vec3 eye = Vec3.atBottomCenterOf(p).add(0, 1.62, 0);
				for (Enderman e : all) {
					if (level.clip(new net.minecraft.world.level.ClipContext(eye, e.getEyePosition(), net.minecraft.world.level.ClipContext.Block.VISUAL, net.minecraft.world.level.ClipContext.Fluid.NONE, body)).getType() != net.minecraft.world.phys.HitResult.Type.MISS) continue;
					least = d;
					best = p.immutable();
					break;
				}
			}
			return best;
		}

		private int hits, bored;
		private Enderman glared;
	}

	private Survivor.Task wander(String name) {
		double a = level.getRandom().nextDouble() * Math.PI * 2;
		return trek(name, pos.add(Math.sin(a) * 60, 0, Math.cos(a) * 60), 6, 700);
	}

	/** The records are all set on easy, so that is what he gets unless somebody wants it harder. */
	@Override
	net.minecraft.world.Difficulty grade() {
		return School.easy() ? net.minecraft.world.Difficulty.EASY : net.minecraft.world.Difficulty.NORMAL;
	}

	/** Eight blocks for one. Whoever carries a portal with him comes out right next to where he wants to be. */
	private Survivor.Task leaveNether() {
		BlockPos gate = gate();
		if (has(Items.OBSIDIAN) >= 10 && has(Items.FLINT_AND_STEEL) > 0) {
			double r = Math.sqrt(pos.x * pos.x + pos.z * pos.z);
			if (Math.abs(r - RING) < 30) return gate != null && gates.getOrDefault(Level.NETHER, List.of()).stream().noneMatch(g -> g.distanceTo(Vec3.atCenterOf(gate)) < 6) ? enter(gate) : new Frame(null);
			Vec3 to = r < 4 ? new Vec3(RING, pos.y, 0) : new Vec3(pos.x / r * RING, pos.y, pos.z / r * RING);
			return trek("blind", to, 14, 20 * 60 * 6);
		}
		if (gate != null) return enter(gate);
		Survivor.Task light = rekindle();
		if (light != null) return light;
		List<Vec3> known = gates.getOrDefault(Level.NETHER, List.of());
		if (known.isEmpty()) return wander("back");
		return trek("back", known.getLast(), 4, 20 * 60 * 6);
	}

	// ------------------------------------------------------------------ the stronghold

	private Survivor.Task eyesUp() {
		int n = Math.min(powder(), has(Items.ENDER_PEARL));
		return task("eyes", 60, () -> {
			human.doing = "craft";
			human.steady();
			if (++looked < 0) return false;
			looked = -999;
			int rods = (Math.max(0, n - has(Items.BLAZE_POWDER)) + 1) / 2;
			pack.take(s -> s.is(Items.BLAZE_ROD), rods);
			if (rods > 0) pack.add(new ItemStack(Items.BLAZE_POWDER, rods * 2));
			pack.take(s -> s.is(Items.BLAZE_POWDER), n);
			pack.take(s -> s.is(Items.ENDER_PEARL), n);
			pack.add(new ItemStack(Items.ENDER_EYE, n));
			split("eyes");
			return true;
		});
	}

	/** The room with the portal to the end. */
	private BlockPos hall;
	/** Where the way to the end is open already. */
	private BlockPos hole;

	private Survivor.Task stronghold() {
		if (target == null && hole != null) target = hole;
		if (target == null && memo.stronghold != null) target = memo.stronghold;
		if (Math.min(powder(), has(Items.ENDER_PEARL)) > 0 && has(Items.ENDER_EYE) < 14) {
			looked = -14 - dawdle;
			return eyesUp();
		}
		Survivor.Task room = room();
		if (room != null) return room;
		if (target == null) {
			if (throwsMade.isEmpty()) return toss();
			Throw first = throwsMade.getFirst();
			if (skill() == 0) {
				// Follows it for a while and throws again.
				if (pos.distanceTo(throwsMade.getLast().from) > 190) return toss();
				Vec3 to = throwsMade.getLast().from.add(throwsMade.getLast().way.scale(200));
				return over("follow", to.x, to.z, 8);
			}
			if (quick()) {
				// One look and the numbers in his head, more they don't need. Not quite where it is, but close enough.
				BlockPos at = level.findNearestMapStructure(StructureTags.EYE_OF_ENDER_LOCATED, BlockPos.containing(first.from), 100, false);
				if (at == null) return toss();
				double long_ = Math.hypot(at.getX() - first.from.x, at.getZ() - first.from.z);
				target = BlockPos.containing(first.from.add(first.way.scale(long_)));
				log("reckoned " + target.toShortString() + " far " + (int) pos.distanceTo(Vec3.atCenterOf(target)));
				split("measured");
				return stronghold();
			}
			if (throwsMade.size() < 2) {
				// A bit to the side. Two lines make a point.
				Vec3 side = new Vec3(-first.way.z, 0, first.way.x), to = first.from.add(side.scale(skill() > 1 ? 42 : 60)).add(first.way.scale(40));
				if (pos.subtract(to).horizontalDistance() < 10) return toss();
				return over("measure", to.x, to.z, 8);
			}
			Throw a = throwsMade.get(throwsMade.size() - 2), b = throwsMade.getLast();
			double det = a.way.x * b.way.z - a.way.z * b.way.x;
			Vec3 between = b.from.subtract(a.from);
			double t = Math.abs(det) < 1e-4 ? 1500 : (between.x * b.way.z - between.z * b.way.x) / det;
			if (t < 0 || t > 6000) t = 600;
			target = BlockPos.containing(a.from.add(a.way.scale(t)));
			log("measured " + target.toShortString() + " far " + (int) pos.distanceTo(Vec3.atCenterOf(target)));
			split("measured");
		}
		Survivor.Task beds = linen();
		if (beds != null) return beds;
		double far = target.atY(0).distSqr(body.blockPosition().atY(0));
		// Close to it the rest is a matter of digging.
		if (far > 300 * 300 && !boats() && !body.isInWater() && tried("dinghy") < 5) {
			// Half the world is water. Better to have one on him before he stands there.
			Survivor.Task t = survivor.obtain(Survivor.BOAT, 1);
			if (t != null && t != Survivor.NONE && t != Survivor.WAIT) return t;
		}
		// The nearest land may be far off. Whoever is on his way there must not turn round half way because the stronghold is too far again.
		double near = coast != null && coastOf.atY(0).closerThan(target.atY(0), 200) ? Math.sqrt(coast.atY(0).distSqr(target.atY(0))) + 90 : 90;
		Survivor.Task boat = far > near * near ? ferry(target.getX(), target.getZ()) : null;
		if (boat != null) return boat;
		if (far > near * near) return over("stronghold", target.getX(), target.getZ(), 60);
		BlockPos real = level.findNearestMapStructure(StructureTags.EYE_OF_ENDER_LOCATED, body.blockPosition(), 30, false);
		if (real == null || real.atY(0).distSqr(body.blockPosition().atY(0)) > 600 * 600) {
			target = null;
			throwsMade.clear();
			return toss();
		}
		target = real;
		places.put("stronghold", real);
		BlockPos portal = null, any = null;
		for (StructurePiece p : pieces(BuiltinStructures.STRONGHOLD, real)) {
			BlockPos c = p.getBoundingBox().getCenter().atY(p.getBoundingBox().minY() + 1);
			if (p instanceof StrongholdPieces.PortalRoom) portal = c.above(3);
			if (any == null || level.getRandom().nextInt(6) == 0) any = c;
		}
		if (portal == null) portal = real.atY(30);
		if (skill() < 2 && any != null && tried("rooms") <= 3 - skill()) return trek("rooms", Vec3.atBottomCenterOf(any), 3, 20 * 90);
		Vec3 goal = Vec3.atBottomCenterOf(portal);
		// Once he is down there he does not come up again, whatever is in the way.
		if (pos.y > portal.getY() + 14 && !deep()) {
			// Over there grows no tree, and without a pickaxe he gets no stones either.
			if (tried("picks") < 40) {
				Survivor.Task t = spare(450);
				if (t == null) t = arms(200);
				if (t != null) return t;
			}
			// Without beds it takes for ever to bring her down.
			if (bedCount() < (skill() > 1 ? 6 : 3) && tried("linen") < 24) {
				Survivor.Task t = pack.count(x -> x.is(ItemTags.WOOL)) >= 3 || survivor.sheep(60) != null ? survivor.beds(genes.of(Gene.BEDS)) : null;
				if (t != null && t != Survivor.NONE && t != Survivor.WAIT) return t;
			}
			// There is nothing to eat over there, and wounds only close on a full stomach.
			if (survivor.meals() < 10 && tried("feast") < 14) {
				Survivor.Task t = survivor.bread(14);
				if (t == null) t = survivor.food(12);
				if (t != null && t != Survivor.NONE) return t;
			}
			// Down on dry land first, then across to it.
			BlockPos dry = coast != null && portal.equals(coastOf) ? coast : dry(portal);
			if (dry == null) dry = coast(portal);
			if (dry != null) {
				Vec3 down = Vec3.atBottomCenterOf(dry.atY(portal.getY() + 1));
				if (pos.subtract(down).horizontalDistance() > 14 || body.isInWater()) return over("shore", dry.getX(), dry.getZ(), 2);
				return trek("down", down, 5, Math.max(20 * 60 * 2, (int) (pos.y - down.y) * 26 + 900));
			}
		}
		return trek("room", goal, 5, 20 * 60 * 4);
	}

	private BlockPos coast, coastOf;

	/** Nothing but sea all around. Then from the nearest land, however far that is: a tunnel under the sea takes a few minutes, but nobody drowns in it. */
	private BlockPos coast(BlockPos to) {
		if (to.equals(coastOf)) return coast;
		coastOf = to;
		coast = null;
		var source = level.getChunkSource();
		for (int r = 96; r <= 400 && coast == null; r += 16) for (int i = 0, n = r / 6; i < n && coast == null; i++) {
			double a = Math.PI * 2 * i / n;
			int x = to.getX() + (int) (Math.cos(a) * r), z = to.getZ() + (int) (Math.sin(a) * r);
			if (source.getGenerator().getFirstFreeHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG, level, source.randomState()) > level.getSeaLevel() + 2) coast = new BlockPos(x, level.getSeaLevel(), z);
		}
		log("coast " + (coast == null ? "none" : coast.toShortString() + " far " + (int) Math.sqrt(coast.atY(0).distSqr(to.atY(0)))));
		return coast;
	}

	/** The nearest place to that one where no sea is in the way. */
	private BlockPos dry(BlockPos to) {
		BlockPos best = null;
		double least = 1e9;
		for (int x = -96; x <= 96; x += 6) for (int z = -96; z <= 96; z += 6) {
			int bx = to.getX() + x, bz = to.getZ() + z;
			if (level.getChunkSource().getChunkNow(bx >> 4, bz >> 4) == null) continue;
			int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, bx, bz);
			if (!level.getFluidState(new BlockPos(bx, top - 1, bz)).isEmpty()) continue;
			double d = Math.hypot(x, z) + 0.4 * Math.hypot(bx - pos.x, bz - pos.z);
			if (d >= least) continue;
			least = d;
			best = new BlockPos(bx, top, bz);
		}
		return best;
	}

	/** Throws an eye and looks after it. */
	private Survivor.Task toss() {
		return new Survivor.Task("eye") {
			int t;
			EyeOfEnder eye;
			Vec3 way;

			{
				most = 200;
			}

			@Override
			boolean tick() {
				human.steady();
				if (eye == null) {
					if (has(Items.ENDER_EYE) == 0) return true;
					human.hold(new ItemStack(Items.ENDER_EYE));
					human.look(body.getEyePosition().add(body.getLookAngle().multiply(1, 0, 1)).add(0, 0.5, 0));
					if (++t < 8) return false;
					BlockPos to = level.findNearestMapStructure(StructureTags.EYE_OF_ENDER_LOCATED, body.blockPosition(), 100, false);
					if (to == null) return true;
					eye = new EyeOfEnder(level, pos.x, body.getY(0.5), pos.z);
					eye.setItem(new ItemStack(Items.ENDER_EYE));
					eye.signalTo(Vec3.atLowerCornerOf(to));
					level.addFreshEntity(eye);
					human.noise(body.blockPosition(), SoundEvents.ENDER_EYE_LAUNCH, 1, 0.4F);
					human.swing();
					pack.take(s -> s.is(Items.ENDER_EYE), 1);
					double off = Math.toRadians(new double[]{2, 0.6, 0.12, 0.04}[skill()]) * level.getRandom().nextGaussian();
					way = Vec3.atLowerCornerOf(to).subtract(pos).multiply(1, 0, 1).normalize().yRot((float) off);
					t = 0;
					return false;
				}
				if (!eye.isRemoved()) human.look(eye.position());
				// He does not wait for it to come down, one look along the line is enough.
				if (++t < (skill() > 1 ? 34 : 62)) return false;
				throwsMade.add(new Throw(pos, way));
				return true;
			}
		};
	}

	/** Twelve frames and a hole in the middle. */
	private Survivor.Task room() {
		BlockPos me = body.blockPosition();
		BlockPos open = Eyes.find(level, me, 1, 10, 10, s -> s.is(Blocks.END_PORTAL), (p, s) -> Eyes.way(me, p));
		if (open != null) {
			split("open");
			hole = open;
			hall = open;
			through = true;
			return enter(open);
		}
		BlockPos frame = Eyes.find(level, me, 1, 10, 10, s -> s.is(Blocks.END_PORTAL_FRAME) && !s.getValue(EndPortalFrameBlock.HAS_EYE), (p, s) -> Eyes.way(me, p));
		if (frame == null) return null;
		split("room");
		hall = frame.immutable();
		// The towers over there are high, and there is nothing quick to dig.
		if (skill() > 0 && bedCount() < 4 && has(Items.ENDER_EYE) > 0 && survivor.blocks() < 150 && picks() > 160 && tried("stock") < 5) {
			Survivor.Task t = survivor.mine("cobble", Survivor.RUBBLE, 160);
			if (t != Survivor.NONE) return t;
		}
		if (has(Items.ENDER_EYE) == 0) {
			// Somebody else is on his way with the rest.
			if (crew.mates().stream().anyMatch(a -> a != this && a instanceof Runner r && r.eyes() > 0) && tried("company") < 40) {
				int[] n = {0};
				return task("wait", 240, () -> {
					human.steady();
					return ++n[0] > 200;
				});
			}
			// One short. Back he goes, and that hurts.
			lacking = true;
			goal = 0;
			for (BlockPos p : BlockPos.betweenClosed(me.offset(-12, -8, -12), me.offset(12, 8, 12))) {
				BlockState f = level.getBlockState(p);
				if (f.is(Blocks.END_PORTAL_FRAME) && !f.getValue(EndPortalFrameBlock.HAS_EYE)) goal++;
			}
			goal = Math.max(1, goal);
			log("short of " + goal);
			places.remove("stronghold");
			return portal();
		}
		return new Survivor.Task("frames") {
			int t;

			{
				most = 500;
			}

			@Override
			boolean tick() {
				BlockState s = level.getBlockState(frame);
				if (!s.is(Blocks.END_PORTAL_FRAME) || s.getValue(EndPortalFrameBlock.HAS_EYE) || has(Items.ENDER_EYE) == 0) return true;
				if (!human.approach(frame)) return false;
				human.hold(new ItemStack(Items.ENDER_EYE));
				if (++t < new int[]{14, 8, 4, 3}[skill()]) return false;
				BlockState filled = s.setValue(EndPortalFrameBlock.HAS_EYE, true);
				Block.pushEntitiesUp(s, filled, level, frame);
				level.setBlock(frame, filled, 2);
				level.levelEvent(1503, frame, 0);
				human.swing();
				pack.take(x -> x.is(Items.ENDER_EYE), 1);
				var match = EndPortalFrameBlock.getOrCreatePortalShape().find(level, frame);
				if (match != null) {
					BlockPos corner = match.getFrontTopLeft().offset(-3, 0, -3);
					for (int x = 0; x < 3; x++) for (int z = 0; z < 3; z++) level.setBlock(corner.offset(x, 0, z), Blocks.END_PORTAL.defaultBlockState(), 2);
					level.globalLevelEvent(1038, corner.offset(1, 0, 1), 0);
				}
				return true;
			}
		};
	}

	// ------------------------------------------------------------------ the end

	private EnderDragon dragon() {
		for (EnderDragon d : level.getDragons()) if (d.isAlive()) return d;
		return null;
	}

	private BlockPos podium() {
		// Far away the middle isn't loaded yet, and then it seems to lie at the bottom of the world.
		if (!level.hasChunk(0, 0)) return new BlockPos(0, 67, 0);
		return level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, BlockPos.ZERO);
	}

	private Survivor.Task end() {
		BlockPos me = body.blockPosition();
		Survivor.Task pick = dragon() == null ? null : picks() < 40 ? spare(40) : arms(8);
		if (pick != null) return pick;
		if (Math.sqrt(pos.x * pos.x + pos.z * pos.z) > 26) return trek("island", new Vec3(7.5, podium().getY() - 3, 0.5), 9, 20 * 60 * 3);
		EnderDragon dragon = dragon();
		if (dragon == null || dragon.getPhaseManager().getCurrentPhase().getPhase() == EnderDragonPhase.DYING) {
			BlockPos exit = Eyes.find(level, me, 2, 20, 30, s -> s.is(Blocks.END_PORTAL), (p, s) -> Eyes.way(me, p));
			if (exit != null && dragon == null) {
				split("dragon");
				return enter(exit);
			}
			int[] n = {0};
			// She may just be somewhere out there where nobody sees her.
			return task(dragon == null ? "island" : "cheer", 40, () -> {
				human.look(dragon == null ? Vec3.atCenterOf(podium()) : dragon.position());
				if (dragon != null) human.celebrate();
				return ++n[0] > 18;
			});
		}
		return new Slay();
	}

	/** Waits until she sits down, and then one bed after the other. */
	private final class Slay extends Survivor.Task {
		private BlockPos foot, head;
		private Direction side;
		private int step, wait, circle, scans;

		Slay() {
			super("dragon");
			most = 20 * 60 * 20;
		}

		@Override
		boolean tick() {
			EnderDragon dragon = dragon();
			if (dragon == null || dragon.getPhaseManager().getCurrentPhase().getPhase() == EnderDragonPhase.DYING) return true;
			var phase = dragon.getPhaseManager().getCurrentPhase();
			Vec3 mouth = dragon.head.getBoundingBox().getCenter();
			BlockPos top = podium();
			boolean sits = phase.isSitting(), comes = phase.getPhase() == EnderDragonPhase.LANDING || phase.getPhase() == EnderDragonPhase.TAKEOFF && dragon.distanceToSqr(0, top.getY(), 0) < 200 || phase.getPhase() == EnderDragonPhase.LANDING_APPROACH && dragon.distanceToSqr(0, top.getY(), 0) < 2500;
			if (age % 100 == 0) log("dragon " + (int) dragon.getHealth() + " " + phase.getPhase() + " beds " + bedCount() + " arrows " + has(Items.ARROW) + " crystals " + level.getEntitiesOfClass(EndCrystal.class, new AABB(-60, 40, -60, 60, 130, 60)).stream().map(c -> c.blockPosition().toShortString().replace(", ", "/") + (body.hasLineOfSight(c) ? "!" : "")).toList());
			// She only ever looks for people. He is one, so she stays and breathes at him instead of leaving after a moment.
			if (!sits) sat = dragon.getHealth();
			scans = phase.getPhase() == EnderDragonPhase.SITTING_SCANNING ? scans + 1 : 0;
			if (scans > 26 && dragon.distanceTo(body) < 20) {
				scans = 0;
				dragon.getPhaseManager().setPhase(EnderDragonPhase.SITTING_ATTACKING);
			}
			arrows(dragon);
			// Beds are too good for her as long as she is being healed.
			boolean bare = bedCount() < 2;
			// From where she sits no crystal reaches her. With enough beds nobody has to climb anything.
			int towers = genes.of(Gene.TOWERS);
			boolean once = towers == 0 ? bedCount() > 0 || foot != null : towers == 2 ? standing() == 0 && bedCount() > 0 : bedCount() + (foot != null ? 1 : 0) >= (standing() < 3 ? 2 : (int) Math.ceil(dragon.getHealth() / 44)) && age < 20 * 60 * 5;
			// A single one that is left gives her back everything he takes from her. So he never gives up on it for good.
			if (lamp == null && age % 1200 == 0) {
				spared.clear();
				rounds = 0;
			}
			boolean archer = !human.bow.isEmpty() && has(Items.ARROW) > 0;
			if (skill() > 0 && !once && !(archer && crystal() != null) && foot == null && (bare ? !sits && !comes || lamp != null : dragon.getHealth() > 60) && (body.getHealth() > 8 || !sits) && climb()) return false;
			// What he takes from her now those things up there give back in a minute. First things first.
			boolean early = archer && skill() > 0 && age < 20 * 60 * 3 && dragon.getHealth() > 100 && foot == null && standing() > 2;
			if (early && sits && dragon.distanceTo(body) < 16 && !lookout()) {
				human.travel(ground(pos.multiply(1, 0, 1).normalize().scale(24)), 2);
				return false;
			}
			if ((sits || comes || phase.getPhase() == EnderDragonPhase.LANDING_APPROACH) && !early) {
				if (foot == null && rests()) return false;
				// A single one that does not finish her can wait until the sword has done its part.
				if (bedCount() > 1 || foot != null || bedCount() > 0 && dragon.getHealth() < 62) {
					bombs = Runner.this.age;
					return bomb(dragon, mouth, sits);
				}
				return strike(dragon, mouth, sits);
			}
			foot = null;
			if (human.snack()) return false;
			EndCrystal crystal = !human.bow.isEmpty() && has(Items.ARROW) > 0 ? crystal() : null;
			if (crystal != null) {
				shoot(crystal.position().add(0, 1, 0), crystal);
				return false;
			}
			// From right below nobody sees what stands on top. A few steps away it looks different.
			if (!human.bow.isEmpty() && has(Items.ARROW) > 0 && lookout()) return false;
			if (!human.bow.isEmpty() && has(Items.ARROW) > (standing() == 0 ? 0 : 20) && skill() > 0 && phase.getPhase() == EnderDragonPhase.HOLDING_PATTERN) {
				// It is only a scratch each time, but it takes back what the last crystals give her.
				Vec3 fly = lately == null ? Vec3.ZERO : dragon.position().subtract(lately), at = dragon.getBoundingBox().getCenter();
				lately = dragon.position();
				double far = at.distanceTo(body.getEyePosition());
				if (far < 75 && fly.length() < 4) {
					shoot(at.add(fly.scale(far / 2.75)), null);
					return false;
				}
			}
			// Around the well, never far from it, with an eye on her.
			circle++;
			double a = Math.sin(circle / 70.0) * 0.5, r = 9;
			// Where her head is going to be. Whoever has seen her land a few times knows that.
			Vec3 nose = faces();
			Vec3 to = new Vec3(0.5 + (nose.x * Math.cos(a) - nose.z * Math.sin(a)) * r, top.getY() - 3, 0.5 + (nose.x * Math.sin(a) + nose.z * Math.cos(a)) * r);
			if (pos.subtract(to).horizontalDistance() > 2.5 || Math.abs(pos.y - to.y) > 3) human.travel(ground(to), 1.5);
			else human.steady();
			eye(dragon.position());
			return false;
		}

		/** Those that are left and not behind bars. */
		private long standing() {
			return level.getEntitiesOfClass(EndCrystal.class, new AABB(-60, 40, -60, 60, 130, 60)).stream().filter(c -> missed.getOrDefault(c.getId(), 0) < 6).count();
		}

		/** She only feels what people shoot at her, and he is people. */
		private void arrows(EnderDragon dragon) {
			if (dragon.getPhaseManager().getCurrentPhase().isSitting()) return;
			for (var a : level.getEntitiesOfClass(net.minecraft.world.entity.projectile.arrow.AbstractArrow.class, dragon.getBoundingBox().inflate(6), a -> a.getOwner() == body && a.getDeltaMovement().length() > 0.8)) {
				Vec3 from = a.position(), to = from.add(a.getDeltaMovement());
				for (var part : dragon.getSubEntities()) {
					AABB box = part.getBoundingBox().inflate(0.3);
					if (!box.contains(from) && box.clip(from, to).isEmpty()) continue;
					float was = dragon.getHealth();
					part.hurtServer(level, level.damageSources().explosion(null, body), (float) (2 * a.getDeltaMovement().length() + level.getRandom().nextInt(4)));
					log("arrow " + part.name + " " + (int) was + " to " + (int) dragon.getHealth());
					a.discard();
					break;
				}
			}
		}

		private Vec3 post;
		private int posted = -999;

		/** Walks to where he has most of them in front of him. @return true while he is on his way */
		private boolean lookout() {
			if (post == null && Runner.this.age - posted < 60) return false;
			if (post != null && (pos.subtract(post).horizontalDistance() < 1.6 || Runner.this.age - posted > 260)) {
				post = null;
				posted = Runner.this.age - 30;
				return false;
			}
			if (post == null) {
				posted = Runner.this.age;
				List<EndCrystal> left = new ArrayList<>();
				for (EndCrystal c : level.getEntitiesOfClass(EndCrystal.class, new AABB(-60, 40, -60, 60, 130, 60))) if (missed.getOrDefault(c.getId(), 0) < 6) left.add(c);
				if (left.isEmpty()) return false;
				double most = 0;
				for (double r = 6; r < 40; r += 8) for (int i = 0; i < 14; i++) {
					double a = i * Math.PI / 7 + r;
					Vec3 at = ground(new Vec3(Math.sin(a) * r, 0, Math.cos(a) * r));
					if (at.y < 50 || at.y > podium().getY() + 4) continue;
					int seen = 0;
					for (EndCrystal c : left) if (!Double.isNaN(lane(at.add(0, 1.62, 0), c.position().add(0, 1, 0)))) seen++;
					double worth = seen == 0 ? 0 : (seen + 0.5) / (30 + pos.distanceTo(at));
					if (worth <= most) continue;
					most = worth;
					post = at;
				}
				if (post == null) return false;
			}
			human.travel(post, 1.2);
			return true;
		}

		private EndCrystal lamp;
		private BlockPos ledge;
		private int climbed, rounds;
		private final java.util.Set<Integer> spared = new java.util.HashSet<>();

		/** Up beside one of the towers and hits what burns there over the edge, so that the stone takes the blast. */
		private boolean climb() {
			if (lamp != null && (lamp.isRemoved() || climbed++ > 1500)) {
				if (!lamp.isRemoved()) spared.add(lamp.getId());
				else {
					log("crystal gone");
					down = true;
				}
				lamp = null;
			}
			if (down && salvage()) return true;
			down = false;
			Vec3 land = ground(pos.scale(Math.max(0.3, 1 - 9 / Math.max(10, pos.multiply(1, 0, 1).length()))));
			if (lamp == null && pos.y > podium().getY() + 9 && ++drop < 500) {
				// First of all back to the ground, whatever comes next.
				human.travel(land, 6);
				return true;
			}
			drop = 0;
			if (lamp == null) {
				double least = 1e9;
				climbed = stale = trenched = 0;
				gap = 1e9;
				for (EndCrystal c : level.getEntitiesOfClass(EndCrystal.class, new AABB(-60, 40, -60, 60, 130, 60))) {
					double d = c.position().subtract(pos).horizontalDistance() + Math.max(0, c.getY() - pos.y);
					if (d >= least || spared.contains(c.getId())) continue;
					BlockPos on = side(c);
					if (on == null) {
						spared.add(c.getId());
						continue;
					}
					least = d;
					lamp = c;
					ledge = on;
				}
				if (lamp == null) {
					// Those he could not get at. Once more, it looks different from somewhere else.
					if (spared.isEmpty() || ++rounds > 3) return false;
					spared.clear();
					return true;
				}
				log("crystal " + lamp.blockPosition().toShortString());
			}
			int high = ledge.getY() - body.blockPosition().getY();
			if (human.blocks < Math.min(high + 3, 50) && picks() > 20 && high > 3 && body.onGround()) {
				if (pos.y > podium().getY() + 6 && !down) {
					// Halfway up, and nothing left to stand on.
					down = true;
					return true;
				}
				digging = true;
			}
			if (digging) {
				if (human.blocks < Math.min(high + 12, 64) && picks() > 20 && trench()) return true;
				digging = false;
				trenched = 0;
			}
			Vec3 to = Vec3.atBottomCenterOf(ledge);
			// On the big ones there is room enough, any spot up there will do.
			boolean flat = ledge.getY() == lamp.getBlockY() && Math.abs(pos.y - to.y) < 0.3 && pos.distanceTo(to) < 1.3 && body.onGround();
			if (!flat && pos.distanceTo(to) > (stale > 40 ? 1.05 : 0.45)) {
				human.journey = true;
				if (pos.distanceTo(to) < gap - 0.4) {
					gap = pos.distanceTo(to);
					stale = 0;
				} else stale++;
				if (stale > 340 || stale > 60 && gap > 25 && stale > 500) {
					StringBuilder map = new StringBuilder("no way up " + gap + " to " + ledge.toShortString() + " from " + pos + "\n");
					for (int y = 3; y >= -2; y--) {
						for (int z = -3; z < 4; z++) {
							for (int x = -4; x < 5; x++) {
								BlockState b = level.getBlockState(body.blockPosition().offset(x, y, z));
								map.append(b.isAir() ? '.' : b.is(Blocks.OBSIDIAN) ? 'O' : b.is(Blocks.IRON_BARS) ? '#' : b.is(Blocks.BEDROCK) ? 'B' : 's');
							}
							map.append(' ');
						}
						map.append('\n');
					}
					log(map.toString());
					climbed = 9999;
				}
				if (stale % 160 > 80 && gap < 5) {
					// One stone higher, then it looks different.
					human.travel(new Vec3(pos.x, Math.max(pos.y, ledge.getY()) + 1, pos.z), 0.3);
					return true;
				}
				Vec3 shaft = below(), foot = ground(shaft);
				boolean wide = ledge.getY() == lamp.getBlockY();
				if (pos.y < ledge.getY() - (wide ? 0.3 : 5)) human.travel(pos.subtract(shaft).horizontalDistance() > 1.2 && pos.y < ledge.getY() - 5 ? foot : wide ? shaft : shaft.add(0, -2, 0), 0.4);
				else human.travel(to, 0.3);
				return true;
			}
			if (ledge.getY() == lamp.getBlockY()) {
				// Up here only a stone in front of his knees helps, and a hole in the bars.
				BlockPos front = BlockPos.containing(lamp.position().add(pos.subtract(lamp.position()).multiply(1, 0, 1).normalize().scale(Math.max(2, Math.round(pos.subtract(lamp.position()).horizontalDistance()) - 1)))).atY(ledge.getY());
				if (level.getBlockState(front.above()).is(Blocks.IRON_BARS)) {
					human.fetch(front.above());
					return true;
				}
				if (level.getBlockState(front).canBeReplaced() && human.blocks > 0) {
					human.steady();
					human.look(Vec3.atCenterOf(front));
					human.hold(new ItemStack(human.material.getBlock()));
					if (++wait < 5) return true;
					wait = 0;
					human.place(front, human.material);
					pack.take(x -> x.is(human.material.getBlock().asItem()), 1);
					return true;
				}
				if (human.pain(lamp.position()) > body.getHealth() - 2) {
					if (human.snack()) return true;
					if (body.getHealth() > 18 || climbed > 900) {
						log("not worth it");
						climbed = 9999;
					}
					human.steady();
					return true;
				}
			}
			if (human.pain(lamp.position()) > body.getHealth() - 1.5) {
				if (human.snack()) return true;
				// That one would be his last. First something solid between himself and the bang.
				Vec3 to2 = lamp.position().subtract(pos).multiply(1, 0, 1);
				Direction d = Direction.getApproximateNearest(to2.x, 0, to2.z);
				for (int y = 1; y >= 0; y--) for (Direction s : List.of(d, d.getClockWise(), d.getCounterClockWise())) {
					BlockPos p = body.blockPosition().relative(s).above(y);
					if (human.blocks < 1 || !level.getBlockState(p).canBeReplaced() || new AABB(p).intersects(body.getBoundingBox())) continue;
					human.steady();
					human.look(Vec3.atCenterOf(p));
					human.hold(new ItemStack(human.material.getBlock()));
					if (++wait < 5) return true;
					wait = 0;
					human.place(p, human.material);
					pack.take(x -> x.is(human.material.getBlock().asItem()), 1);
					return true;
				}
				log("not worth it at " + (int) body.getHealth());
				climbed = 9999;
				return true;
			}
			human.steady();
			human.look(lamp.position().add(0, 1, 0));
			human.hold(human.weapon);
			if (++wait < 8) return true;
			wait = 0;
			human.swing();
			lamp.hurtServer(level, level.damageSources().mobAttack(body), 5);
			return true;
		}

		private boolean down, digging;
		private int trenched, spins, stale, drop;
		private double gap;
		private Direction along;

		/** Down on his own tower, and every stone of it goes back into his pockets. */
		private boolean salvage() {
			BlockPos under = body.blockPosition().below();
			if (!body.onGround()) return true;
			BlockState s = level.getBlockState(under);
			boolean own = Agent.builds(new ItemStack(s.getBlock())) && Agent.builds(new ItemStack(level.getBlockState(under.below()).getBlock()));
			if (!own || picks() < 30 || survivor.blocks() > 150) return false;
			int ground = 0;
			for (Direction d : Direction.Plane.HORIZONTAL) if (human.floor(under.relative(d)) && !level.getBlockState(under.relative(d)).is(Blocks.OBSIDIAN)) ground++;
			if (ground > 1) return false;
			human.fetch(under);
			return true;
		}

		/** Two deep and straight on: nobody gets more stone in less time. */
		private boolean trench() {
			BlockPos me = body.blockPosition();
			if (trenched++ > 1400) return false;
			if (along == null || trenched % 500 == 0) along = Direction.getApproximateNearest(-pos.x, 0, -pos.z);
			if (!body.onGround()) return true;
			BlockPos front = me.relative(along), head = front.above();
			boolean low = human.floor(front), high = human.floor(head);
			if (trenched % 100 == 0) log("trench " + along + " at " + pos + " front " + level.getBlockState(front) + " head " + level.getBlockState(head) + " below " + level.getBlockState(front.below()) + " own " + level.getBlockState(me.below()) + " " + human.mood());
			if (!human.floor(me.below())) {
				// With one foot over the edge.
				human.dir(Vec3.atBottomCenterOf(me).subtract(pos));
				return true;
			}
			if (!low && !high && human.floor(front.below())) {
				if (!human.floor(me.below(2)) || !human.floor(me.below(3)) || !human.floor(me.below(4))) {
					// Thin ice.
					human.travel(ground(new Vec3(pos.x * 0.7, pos.y, pos.z * 0.7)), 2);
					return true;
				}
				if (!human.floor(front.relative(along)) && Math.abs(pos.y - me.getY()) < 0.1) {
					human.fetch(me.below());
					return true;
				}
				human.dir(Vec3.atBottomCenterOf(front).subtract(pos));
				return true;
			}
			spins = human.floor(front.below()) ? 0 : spins + 1;
			if (spins > 6) {
				// Still up on something.
				if (spins > 60) spins = 0;
				Vec3 in = pos.scale(Math.max(0.3, 1 - 5 / Math.max(6, pos.multiply(1, 0, 1).length())));
				human.travel(ground(in), 1);
				return true;
			}
			if (!human.floor(front.below()) || !Agent.builds(new ItemStack(level.getBlockState(low ? front : head).getBlock())) || Math.sqrt(front.getX() * front.getX() + front.getZ() * front.getZ()) < 8) {
				along = along.getClockWise();
				return trenched % 40 != 39;
			}
			human.fetch(high ? head : front);
			return true;
		}


		/** Where to stand: right beside the tower with the eyes just over the edge, or on top of a wide one behind a stone. */
		private BlockPos side(EndCrystal c) {
			BlockPos mid = c.blockPosition();
			boolean cage = false;
			for (BlockPos p : BlockPos.betweenClosed(mid.offset(-2, 0, -2), mid.offset(2, 2, 2))) if (level.getBlockState(p).is(Blocks.IRON_BARS)) cage = true;
			int r = 0;
			while (r < 7 && !level.getBlockState(mid.offset(r + 1, -2, 0)).isAir()) r++;
			boolean on = r > 3 || cage;
			BlockPos best = null;
			for (Direction d : Direction.Plane.HORIZONTAL) {
				BlockPos p = on ? mid.relative(d, r > 3 && !cage ? 4 : 3) : mid.relative(d, r + 1).below(2);
				if (level.getBlockState(p).getCollisionShape(level, p).isEmpty() && (best == null || Vec3.atCenterOf(p).distanceTo(pos) < Vec3.atCenterOf(best).distanceTo(pos))) best = p;
			}
			return best;
		}

		/** Outside of the tower, where he can go straight up. */
		private Vec3 below() {
			BlockPos mid = lamp.blockPosition();
			Vec3 way = Vec3.atLowerCornerOf(ledge.subtract(mid)).multiply(1, 0, 1).normalize();
			int r = 1;
			while (r < 8 && !level.getBlockState(BlockPos.containing(Vec3.atCenterOf(mid).add(way.scale(r))).below(4)).isAir()) r++;
			return Vec3.atBottomCenterOf(BlockPos.containing(Vec3.atCenterOf(mid).add(way.scale(r))).atY(ledge.getY()));
		}

		/** Eyes on something, unless he needs them for his pickaxe. */
		private void eye(Vec3 at) {
			if (!human.doing.equals("gather") && !human.doing.equals("mine")) human.look(at);
		}

		private Vec3 ground(Vec3 at) {
			int x = (int) Math.floor(at.x), z = (int) Math.floor(at.z);
			return new Vec3(at.x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), at.z);
		}

		private EndCrystal crystal() {
			EndCrystal best = null;
			for (EndCrystal c : level.getEntitiesOfClass(EndCrystal.class, body.getBoundingBox().inflate(85, 80, 85))) {
				// One he has already sent something to: that is still on its way.
				if (Runner.this.age < flying.getOrDefault(c.getId(), 0) || missed.getOrDefault(c.getId(), 0) >= 6 || best != null && c.distanceTo(body) >= best.distanceTo(body)) continue;
				double way = lane(body.getEyePosition(), c.position().add(0, 1, 0));
				if (Double.isNaN(way)) continue;
				best = c;
				line = way;
			}
			return best;
		}

		/** Arrows spent on each of them. Some sit in a cage. */
		private final Map<Integer, Integer> missed = new HashMap<>();

		private void shoot(Vec3 mid, EndCrystal at) {
			if (!(at == null ? draw(mid) : draw(mid, line)) || at == null) return;
			double far = mid.subtract(body.getEyePosition()).horizontalDistance();
			flying.put(at.getId(), Runner.this.age + (int) (far / 2.6 / Math.max(0.1, Math.cos(line))) + 4);
			missed.merge(at.getId(), 1, Integer::sum);
			if (at.getId() != shotAt) log(String.format("shoots at %s far %.0f way %.2f", at.blockPosition().toShortString(), far, line));
			shotAt = at.getId();
		}

		private final Map<Integer, Integer> flying = new HashMap<>();
		private double line;
		private int shotAt;

		/** Right beside her head, with a stone between it and himself. */
		private boolean bomb(EnderDragon dragon, Vec3 mouth, boolean sits) {
			var phase = dragon.getPhaseManager().getCurrentPhase().getPhase();
			int pace = new int[]{14, 8, 4, 2}[skill()];
			if (foot == null) {
				double speed = lately == null ? 1 : dragon.position().distanceTo(lately);
				lately = dragon.position();
				// Whatever lies there before she has sat down gets eaten.
				if (speed > (sits || phase == EnderDragonPhase.TAKEOFF ? 0.6 : 0.2) || !find(dragon, mouth)) {
					Vec3 to = front(dragon, mouth, sits, 2.6);
					if (pos.distanceTo(to) > 0.8) human.travel(to, 0.5);
					else human.steady();
					eye(mouth);
					if (age % 10 == 0 || age - boom < 40) log(String.format(phase + " speed " + (int) (speed * 100) + " near %.1f %.1f %.1f of %.1f %.1f %.1f she %.1f %.1f %.1f", pos.x, pos.y, pos.z, mouth.x, mouth.y, mouth.z, dragon.getX(), dragon.getY(), dragon.getZ()));
					return false;
				}
				step = wait = 0;
			}
			human.steady();
			human.look(Vec3.atCenterOf(foot));
			ItemStack bed = pack.first(s -> s.is(ItemTags.BEDS));
			if (step == 0) {
				human.hold(bed.isEmpty() ? ItemStack.EMPTY : bed);
				if (++wait < pace) return false;
				if (bed.isEmpty() || !free(foot) || !free(head) || Vec3.atCenterOf(head).distanceTo(mouth) > 4.5) {
					foot = null;
					return false;
				}
				BlockState s = Block.byItem(bed.getItem()).defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, side);
				// Something has to hold it.
				if (!human.floor(foot.below()) && free(foot.below()) && human.blocks > 0) {
					human.place(foot.below(), human.material);
					pack.take(x -> x.is(human.material.getBlock().asItem()), 1);
				}
				level.setBlock(foot, s.setValue(BlockStateProperties.BED_PART, BedPart.FOOT), 18);
				human.place(head, s.setValue(BlockStateProperties.BED_PART, BedPart.HEAD));
				pack.take(x -> x.is(bed.getItem()), 1);
				step = 1;
				wait = 0;
				return false;
			}
			boolean lies = level.getBlockState(foot).is(BlockTags.BEDS);
			Vec3 at = Vec3.atCenterOf(head);
			// Waits for the head to be there. It is worth it.
			if (lies && ++wait < 30 && (wait < pace || mouth.distanceTo(at) > 3)) return false;
			if (lies && cover(at, pace)) return false;
			BlockPos f = foot;
			foot = null;
			if (!lies) return false;
			// Straight after the last one she does not feel it.
			if (dragon.hurtTime > 1 && age - boom < 10) {
				foot = f;
				return false;
			}
			if (human.pain(at) > body.getHealth() - 1) {
				// Better a lost bed than a lost run.
				log("too close");
				Vec3 off = pos.subtract(at).multiply(1, 0, 1).normalize();
				human.dir(off);
				return false;
			}
			human.swing();
			boom = age;
			level.removeBlock(f, false);
			level.removeBlock(head, false);
			float before = dragon.getHealth();
			level.explode(null, level.damageSources().badRespawnPointExplosion(at), null, at, 5, true, Level.ExplosionInteraction.BLOCK);
			log(String.format("bed %.1f from her, %.0f to %.0f, own %.1f", mouth.distanceTo(at), before, dragon.getHealth(), body.getHealth()));
			return false;
		}

		/** She comes down across from whoever is around, or always the same way when she sees nobody. */
		private Vec3 faces() {
			var p = level.getNearestPlayer(0.5, 80, 0.5, 150, x -> x instanceof net.minecraft.world.entity.player.Player q && !q.isSpectator() && !q.isCreative());
			if (p == null) return new Vec3(-1, 0, 0);
			Vec3 to = p.position().multiply(1, 0, 1);
			return to.length() < 1 ? new Vec3(-1, 0, 0) : to.normalize();
		}

		private float sat;
		private Vec3 lately;
		private int boom = -99;
		private int covers, laid;

		/** One stone after the other between himself and the bed, until it does not hurt much. @return true while he is at it */
		private boolean cover(Vec3 at, int pace) {
			double now = human.pain(at);
			if (now < 4 || now < body.getHealth() - (quick() ? 15 : 9) || covers > 9 || human.blocks < 1) {
				covers = 0;
				return false;
			}
			if (++laid < pace) return true;
			laid = 0;
			covers++;
			BlockPos me = body.blockPosition(), best = null;
			double least = now - 0.3;
			for (BlockPos p : BlockPos.betweenClosed(me.offset(-1, 0, -1), me.offset(1, 2, 1))) {
				if (p.getX() == me.getX() && p.getZ() == me.getZ() && p.getY() < me.getY() + 2 || p.equals(foot) || p.equals(head) || !free(p)) continue;
				double then = human.pain(at, p);
				if (then >= least) continue;
				least = then;
				best = p.immutable();
			}
			if (best == null) {
				covers = 10;
				return true;
			}
			human.look(Vec3.atCenterOf(best));
			human.hold(new ItemStack(human.material.getBlock()));
			human.place(best, human.material);
			pack.take(x -> x.is(human.material.getBlock().asItem()), 1);
			return true;
		}

		private boolean free(BlockPos p) {
			return level.getBlockState(p).canBeReplaced() && level.getFluidState(p).isEmpty() && level.getEntitiesOfClass(LivingEntity.class, new AABB(p), e -> e.isAlive() && !(e instanceof EnderDragon)).isEmpty();
		}

		/** Whatever is in her way she goes right through. */
		private boolean eaten(EnderDragon dragon, BlockPos p) {
			AABB box = new AABB(p);
			for (var part : dragon.getSubEntities()) if (part.getBoundingBox().inflate(0.15).intersects(box)) return true;
			return false;
		}

		private boolean find(EnderDragon dragon, Vec3 mouth) {
			Vec3 eye = body.getEyePosition();
			double most = -1e9;
			// More than a quarter of her life at once and she takes off. So the first one a bit away from her, and the second right at her nose.
			boolean soft = skill() > 0 && dragon.getHealth() > 105 && dragon.getHealth() > sat - 5;
			BlockPos me = body.blockPosition();
			for (BlockPos p : BlockPos.betweenClosed(me.offset(-4, -1, -4), me.offset(4, 5, 4))) for (Direction d : Direction.Plane.HORIZONTAL) {
				BlockPos h = p.relative(d);
				double reach = Vec3.atCenterOf(p).distanceTo(eye), hers = Vec3.atCenterOf(h).distanceTo(mouth), own = Vec3.atCenterOf(h).distanceTo(pos);
				if (reach > 4.4 || hers > (soft ? 3.3 : 3) || own < 2.3 || soft && hers < 2.68) continue;
				double worth = own * 0.6 - hers * 2.6;
				if (worth <= most || !free(p) || !free(h) || eaten(dragon, p) || eaten(dragon, h)) continue;
				most = worth;
				foot = p.immutable();
				head = h.immutable();
				side = d;
			}
			return foot != null;
		}

		/** Without beds it takes a while. */
		/** Where to stand so that her head comes to him: never past her, her wings throw everybody off. */
		private Vec3 front(EnderDragon dragon, Vec3 mouth, boolean sits, double near) {
			// She sits down across the well, with her head on the far side of where she comes from.
			Vec3 off = sits ? mouth.subtract(dragon.position()).multiply(1, 0, 1) : dragon.getPhaseManager().getCurrentPhase().getPhase() == EnderDragonPhase.LANDING ? dragon.position().multiply(-1, 0, -1) : faces();
			if (off.length() < 0.5) off = new Vec3(1, 0, 0);
			off = off.normalize();
			boolean cuts = near < 2.5, flames = dragon.getPhaseManager().getCurrentPhase().getPhase() == EnderDragonPhase.SITTING_FLAMING;
			// His own beds dig a hole there. From the bottom of it nobody gets at her head.
			if (human.blocks > 6 && pos.y < podium().getY() - 6 && body.onGround() && !human.floor(body.blockPosition().above(2)) && !human.floor(body.blockPosition().above(3))) return new Vec3(pos.x, podium().getY() - 3, pos.z);
			// Where she comes down her head hits harder than anything else. So he waits a few steps further out.
			Vec3 to = ground(sits && !flames ? mouth.add(off.scale(near)) : off.scale(sits ? 14 : 13)), flat = pos.multiply(1, 0, 1);
			if (flames && (cuts || quick()) && reachable(mouth, off)) {
				// Beside her head, out of the breath, and quickly back when she stops.
				Vec3 beside = new Vec3(-off.z, 0, off.x);
				if (pos.subtract(mouth).dot(beside) < 0) beside = beside.scale(-1);
				return ground(mouth.add(beside.scale(4.4)));
			}
			if (flat.length() > 0.5 && flat.normalize().dot(off) < 0.8) {
				double a = Math.atan2(off.x * flat.z - off.z * flat.x, off.dot(flat)), turn = -Math.signum(a) * 0.55;
				Vec3 on = flat.normalize();
				to = ground(new Vec3(on.x * Math.cos(turn) - on.z * Math.sin(turn), 0, on.x * Math.sin(turn) + on.z * Math.cos(turn)).scale(15));
			}
			return to;
		}

		/** Her wings push everybody away, also while she sits. Whoever comes from the side never gets to her head, only from the front. */
		private boolean reachable(Vec3 mouth, Vec3 nose) {
			Vec3 flat = pos.multiply(1, 0, 1);
			return pos.subtract(mouth).horizontalDistance() < 4.6 || flat.length() > 0.5 && flat.normalize().dot(nose) > 0.72 && flat.dot(nose) > 5;
		}

		/** One more bite of her and he is gone. Out of her reach first, and something to eat. @return true while he is at it */
		private boolean rests() {
			if (body.getHealth() > (rests ? 15 : 8) || survivor.meals() == 0) return rests = false;
			rests = true;
			Vec3 flat = pos.multiply(1, 0, 1);
			if (flat.length() < 19) human.travel(ground((flat.length() < 1 ? new Vec3(1, 0, 0) : flat.normalize()).scale(23)), 2);
			else if (!human.snack()) return rests = false;
			return true;
		}

		private boolean rests;

		private BlockPos perch;

		private Vec3 flat() {
			return pos.multiply(1, 0, 1);
		}

		private boolean strike(EnderDragon dragon, Vec3 mouth, boolean sits) {
			Vec3 off = pos.subtract(mouth).multiply(1, 0, 1);
			human.hold(human.weapon);
			Vec3 nose = mouth.subtract(dragon.position()).multiply(1, 0, 1).normalize();
			// Right in front of her mouth, just too far for a bite. Everywhere else her wings push him away. Her breath creeps along the ground, one stone higher it does nothing to him.
			BlockPos spot = null;
			double least = 1e9;
			for (BlockPos p : BlockPos.betweenClosed(BlockPos.containing(mouth.add(nose.scale(2.5)).add(-1, 0, -1)), BlockPos.containing(mouth.add(nose.scale(2.5)).add(1, 0, 1)))) {
				Vec3 d = Vec3.atBottomCenterOf(p).subtract(mouth).multiply(1, 0, 1);
				double ahead = d.dot(nose), cost = Math.abs(ahead - 2.5) + (ahead < 2.15 ? 3 : 0) + Math.sqrt(Math.max(0, d.lengthSqr() - ahead * ahead)) * 0.7 + (p.equals(perch) ? -0.4 : 0);
				if (cost >= least) continue;
				least = cost;
				spot = p.immutable();
			}
			perch = spot;
			Vec3 to = Vec3.atBottomCenterOf(spot);
			// With nothing to stand on he hits her from down there.
			if (human.blocks < 4 && ground(to).y < to.y) to = ground(to);
			boolean there = pos.subtract(to).horizontalDistance() < 0.9 && pos.y > to.y - 0.4, flames = dragon.getPhaseManager().getCurrentPhase().getPhase() == EnderDragonPhase.SITTING_FLAMING;
			boolean near = reachable(mouth, nose) && (!flames || there || pos.subtract(to).horizontalDistance() < 2.5 || body.getHealth() > 15);
			if (!sits || !near) {
				to = !sits ? front(dragon, mouth, false, 2.6) : flat().normalize().dot(nose) < 0.8 ? front(dragon, mouth, true, 2.6) : ground(nose.scale(15));
				if (pos.distanceTo(to) > 1) human.travel(to, 0.7);
				else human.steady();
			} else if (!there || pos.subtract(to).horizontalDistance() > 0.5) {
				if (pos.subtract(to).horizontalDistance() < 1.2 && Math.abs(to.y - pos.y) < 0.4) {
					human.steady();
					human.dir(to.subtract(pos).multiply(1, 0, 1));
				} else human.travel(to, 0.35);
			} else human.steady();
			eye(mouth);
			// The head if he gets at it, or else whatever hangs down to him.
			net.minecraft.world.entity.boss.enderdragon.EnderDragonPart part = dragon.head;
			double reach = Math.sqrt(part.getBoundingBox().distanceToSqr(body.getEyePosition()));
			if (reach > 3.2) for (var p : dragon.getSubEntities()) {
				double d = Math.sqrt(p.getBoundingBox().distanceToSqr(body.getEyePosition()));
				if (d >= reach) continue;
				part = p;
				reach = d;
			}
			if (age % 20 == 0) log(String.format("strike off %.1f up %.1f reach %.1f %s %s", off.length(), mouth.y - body.getEyeY(), Math.min(reach, 99), part == dragon.head ? "head" : part.name, human.doing) + (int) body.getHealth() + String.format(" at %.1f/%.1f/%.1f to %.1f/%.1f/%.1f mouth %.1f/%.1f she %.1f/%.1f near %s sits %s", pos.x, pos.y, pos.z, to.x, to.y, to.z, mouth.x, mouth.z, dragon.getX(), dragon.getZ(), near, sits));
			if (reach > 3.2) {
				if (body.onGround() && off.length() < 2) human.hop();
				return false;
			}
			// Not by the clock of this task: a new one starts at zero, and then he would stand there for minutes without a single blow.
			if (Runner.this.age - hitAt < 13) return false;
			hitAt = Runner.this.age;
			human.swing();
			// She only feels people and explosions, and he is people.
			float was = dragon.getHealth();
			boolean hit = part.hurtServer(level, level.damageSources().explosion(null, body), (float) (1 + Human.damage(human.weapon)) * (body.onGround() ? 1 : 1.5F));
			log("hit " + part.name + " " + hit + " " + was + " to " + dragon.getHealth() + " with " + human.weapon);
			human.noise(body.blockPosition(), SoundEvents.PLAYER_ATTACK_STRONG, 1, 1);
			return false;
		}
	}

	/** Somewhere he was fine: nothing after him, firm ground under his feet, enough hearts. */
	private record Haven(ServerLevel level, Vec3 pos) {
	}

	private final java.util.ArrayDeque<Haven> havens = new java.util.ArrayDeque<>();
	private int fell = -9999, boats;

	private void haven() {
		if (!crew.mercy() || age % 40 != 0 || through || body.getHealth() < 15 || !body.onGround() || body.isOnFire() || body.isInWater() || body.isInLava() || body.isPassenger() || narrow()) return;
		Haven now = havens.peekLast();
		if (now != null && now.level == level && now.pos.distanceTo(pos) < 20) return;
		if (!level.getEntitiesOfClass(net.minecraft.world.entity.Mob.class, body.getBoundingBox().inflate(18, 10, 18), m -> m.isAlive() && (m.getTarget() == body || m instanceof Blaze || m instanceof net.minecraft.world.entity.monster.skeleton.WitherSkeleton)).isEmpty()) return;
		for (BlockPos p : BlockPos.betweenClosed(body.blockPosition().offset(-2, -1, -2), body.blockPosition().offset(2, 2, 2))) if (level.getFluidState(p).is(net.minecraft.tags.FluidTags.LAVA) || level.getBlockState(p).getBlock() instanceof net.minecraft.world.level.block.BaseFireBlock) return;
		havens.add(new Haven(level, pos));
		if (havens.size() > 8) havens.removeFirst();
	}

	/** Keeps what he has and goes on from the last safe place. If that did not go well the last time either, from the one before. */
	private void mercy(List<ItemStack> kept, Map<EquipmentSlot, ItemStack> worn) {
		if (age - fell < 20 * 100 && havens.size() > 1) havens.removeLast();
		fell = age;
		grave = null;
		pack.items.addAll(kept);
		wears.putAll(worn);
		Haven h = havens.peekLast();
		if (h != null && cradle != null && Lane.kind(h.level) == Level.NETHER && enough()) {
			// As in the game: whoever dies over there wakes up at home. With everything in his bag that is where he wanted to go anyway.
			havens.clear();
			havens.add(h = cradle);
			survivor.drop();
			split("back");
			log("wakes up at home");
		}
		if (h == null) return;
		level = h.level;
		pos = h.pos;
		scatter = 3;
		log("mercy at " + BlockPos.containing(pos).toShortString());
	}

	@Override
	void die() {
		List<ItemStack> kept = new ArrayList<>();
		Map<EquipmentSlot, ItemStack> worn = new java.util.HashMap<>();
		if (crew.mercy()) {
			kept.addAll(pack.items);
			pack.items.clear();
			for (EquipmentSlot s : List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.OFFHAND)) if (!body.getItemBySlot(s).isEmpty()) {
				worn.put(s, body.getItemBySlot(s).copy());
				body.setItemSlot(s, ItemStack.EMPTY);
			}
		}
		log("DIED at " + BlockPos.containing(pos).toShortString() + " " + level.dimension().identifier().getPath());
		boolean gone = body != null && (body.isInLava() || level.getFluidState(BlockPos.containing(pos)).is(net.minecraft.tags.FluidTags.LAVA));
		super.die();
		// What fell into the lava nobody has to go back for.
		if (gone) grave = null;
		if (crew.mercy()) mercy(kept, worn);
		if (drill != null) {
			// He practises, so he gets the same once more.
			grave = null;
			drill.equip(this);
		}
		through = false;
		aside = null;
		rush = ready = false;
	}

	double armour() {
		double sum = 0;
		for (EquipmentSlot s : ARMOR) sum += wears(s);
		return sum;
	}
}
