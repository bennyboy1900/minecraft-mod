package dev.lockout.manhunt;

import dev.lockout.events.Human;
import dev.lockout.events.Puppet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Portal;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.portal.PortalShape;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** One hunter who is not a person: what he owns, what he is up to and how he gets after somebody through three worlds. */
final class Agent {
	/** What he gets to know from the round. */
	interface Crew {
		/** Everybody who can be caught right now. */
		List<ServerPlayer> runners();

		/** Everybody who would notice when somebody disappears. */
		List<ServerPlayer> watchers();

		/** The last place somebody was at in that world, or null. */
		Vec3 last(ServerPlayer runner, Level level);

		/** Where somebody arrived when they came into the world they are in, or null. */
		Vec3 entry(ServerPlayer runner);

		/** Where everybody starts over. */
		Vec3 home();

		ServerLevel world();

		/** 0 easy, 1 normal, 2 hard, 3 brutal */
		int level();

		/** Ticks until the dead come back. */
		int wait(Agent agent);

		void say(Agent agent, String what);

		/** All of them, himself included. */
		default List<Agent> mates() {
			return List.of();
		}

		void died(Agent agent, LivingEntity by, Component how);
	}

	static final List<EquipmentSlot> ARMOR = List.of(EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.HEAD, EquipmentSlot.FEET);
	/** Further away than this nobody watches him run, so he does it in his head. */
	private static final double FAR = 170;
	private static final Set<Item> BUILDING = Set.of(Items.COBBLESTONE, Items.COBBLED_DEEPSLATE, Items.DIRT, Items.NETHERRACK, Items.STONE, Items.GRANITE, Items.DIORITE, Items.ANDESITE, Items.TUFF, Items.END_STONE, Items.BASALT, Items.BLACKSTONE, Items.CALCITE, Items.SANDSTONE, Items.DEEPSLATE);

	private record Flying(ItemEntity item, int due) {
	}

	final Crew crew;
	final Kind kind;
	final int number;
	final Pack pack = new Pack();
	private final Survivor survivor;
	private final Map<EquipmentSlot, ItemStack> wears = new HashMap<>();
	Human human;
	Puppet body;
	ServerLevel level;
	Vec3 pos;
	int dawdle;
	int deaths;
	private float health = 20;
	private int age;
	/** Ticks until he is in the world again. */
	private int away;
	/** Comes back this far from the place he was heading for, or exactly there. */
	private int scatter;
	/** Has everything he wants, or has run out of patience. */
	private boolean ready;
	private int since;
	private ServerPlayer prey;
	private int engaged;
	private int following;
	private int portal;
	private int riding;
	private GlobalPos grave;
	private int buried;
	private double closest = 1e9;
	private Vec3 preyAt = Vec3.ZERO;
	private int gain;
	private int boxed;
	private int spoke = -1200;
	private int upgraded;
	/** Ticks he has held back for the others. */
	private int waited;
	private final List<Flying> flying = new ArrayList<>();
	/** For the tests. */
	java.util.function.Consumer<String> logger;

	Agent(Crew crew, Kind kind, int number, ServerLevel level, Vec3 pos) {
		this.crew = crew;
		this.kind = kind;
		this.number = number;
		this.level = level;
		this.pos = pos;
		survivor = new Survivor(this);
	}

	/** The first time in the world, after so many ticks. */
	void arrive(Vec3 at, int ticks) {
		pos = at;
		away = ticks;
		scatter = 6;
		since = age + ticks;
	}

	void log(String what) {
		if (logger != null) logger.accept(what);
	}

	Component name() {
		Component name = Component.translatable("lockout.manhunt.bot." + kind.id);
		return number < 2 ? name : Component.translatable("lockout.manhunt.bot_n", name, number);
	}

	boolean in() {
		return body != null;
	}

	boolean owns(net.minecraft.world.entity.Entity e) {
		return e != null && e == body;
	}

	/** What the list on the screen says about him. */
	String state() {
		if (body == null) return "away";
		if (engaged > 0) return "fight";
		if (grave != null) return "grave";
		if (prey != null && ready) return prey.level() != level ? "portal" : "hunt";
		return survivor.task() == null ? "hunt" : survivor.task().name;
	}

	ServerPlayer prey() {
		return prey;
	}

	float health() {
		return body == null ? health : body.getHealth();
	}

	// ------------------------------------------------------------------ pockets

	static boolean builds(ItemStack s) {
		return BUILDING.contains(s.getItem());
	}

	double wears(EquipmentSlot slot) {
		return body == null ? 0 : Pack.armor(body.getItemBySlot(slot), slot);
	}

	void gain(ItemStack stack) {
		if (stack.isEmpty()) return;
		pack.tidy(s -> !useful(s));
		ItemStack rest = pack.add(stack);
		if (!rest.isEmpty() && body != null) level.addFreshEntity(new ItemEntity(level, pos.x, pos.y + 1, pos.z, rest));
	}

	private boolean useful(ItemStack s) {
		return builds(s) || Pack.meal(s) > 0 || s.is(ItemTags.LOGS) || s.is(ItemTags.PLANKS) || s.is(Items.STICK) || s.isDamageableItem() || s.is(Items.RAW_IRON) || s.is(Items.IRON_INGOT) || s.is(Items.DIAMOND)
				|| s.is(Items.COAL) || s.is(Items.CHARCOAL) || s.is(Items.FLINT) || s.is(Items.OBSIDIAN) || s.is(Items.ARROW) || s.is(Items.ENDER_PEARL) || s.is(Items.CRAFTING_TABLE) || s.is(Items.FURNACE)
				|| s.is(Items.BUCKET) || s.is(Items.WATER_BUCKET) || s.is(Items.LAVA_BUCKET) || s.is(Items.STRING) || s.is(Items.FEATHER) || s.is(Items.TOTEM_OF_UNDYING);
	}

	/** He is a part of what is in his pockets: whatever is there he can use, and nothing else. */
	private final Human.Purse purse = new Human.Purse() {
		@Override
		public void use(Item item, int amount) {
			if (amount < 0) gain(new ItemStack(item, -amount));
			else pack.take(s -> s.is(item), amount);
		}

		@Override
		public void wear(ItemStack tool, int amount) {
			if (tool.isEmpty() || !tool.isDamageableItem()) return;
			tool.setDamageValue(tool.getDamageValue() + amount);
			if (tool.getDamageValue() < tool.getMaxDamage()) return;
			pack.remove(tool);
			sound(SoundEvents.ITEM_BREAK.value(), 0.8F, 1);
			equip();
		}
	};

	private final Human.Hands hands = new Human.Hands() {
		@Override
		public void put(ServerLevel level, BlockPos pos, BlockState state) {
			level.setBlock(pos, Block.updateFromNeighbourShapes(state, level, pos), 3);
		}

		@Override
		public void take(ServerLevel level, BlockPos pos) {
			BlockState s = level.getBlockState(pos);
			ItemStack tool = body.getMainHandItem();
			List<ItemStack> drops = !s.requiresCorrectToolForDrops() || tool.isCorrectToolForDrops(s) ? Block.getDrops(s, level, pos, level.getBlockEntity(pos), body, tool) : List.of();
			level.destroyBlock(pos, false);
			for (ItemStack d : drops) {
				ItemEntity item = new ItemEntity(level, pos.getX() + 0.5, pos.getY() + 0.3, pos.getZ() + 0.5, d, 0, 0.12, 0);
				item.setPickUpDelay(40);
				level.addFreshEntity(item);
				// A block at arm's length: a person would take that one step.
				flying.add(new Flying(item, age + 7));
			}
		}
	};

	private double blade(ItemStack s) {
		if (s.is(Items.MACE) || s.is(Items.TRIDENT)) return 0;
		return s.is(ItemTags.SWORDS) ? Human.damage(s) + 1.5 : s.is(ItemTags.AXES) ? Human.damage(s) * 0.6 : 0;
	}

	/** Best tool in every hand, best armour on. */
	private void equip() {
		human.weapon = pack.best(this::blade);
		human.pickaxe = pack.best(s -> s.is(ItemTags.PICKAXES) ? s.getDestroySpeed(Blocks.STONE.defaultBlockState()) : 0);
		human.axe = pack.best(s -> s.is(ItemTags.AXES) ? s.getDestroySpeed(Blocks.OAK_LOG.defaultBlockState()) : 0);
		human.shovel = pack.best(s -> s.is(ItemTags.SHOVELS) ? s.getDestroySpeed(Blocks.DIRT.defaultBlockState()) : 0);
		human.bow = pack.first(s -> s.is(Items.BOW));
		human.arrows = pack.count(Items.ARROW);
		human.pearls = pack.count(Items.ENDER_PEARL);
		human.bucket = pack.count(Items.WATER_BUCKET) > 0;
		human.lava = pack.count(Items.LAVA_BUCKET) > 0;
		human.boxes = age > boxed ? 1 : 0;
		human.flintstone = crew.level() > 1 ? pack.first(s -> s.is(Items.FLINT_AND_STEEL)) : ItemStack.EMPTY;
		human.flint = !human.flintstone.isEmpty();
		if (age > boxed && human.doing.equals("wall")) boxed = age + 20 * (crew.level() == 3 ? 40 : 90);
		human.food.clear();
		for (ItemStack s : pack.items) if (Pack.meal(s) > 0) human.food.add(s.copy());
		ItemStack best = ItemStack.EMPTY;
		int most = 0;
		for (ItemStack s : pack.items) {
			if (!builds(s)) continue;
			int n = pack.count(s.getItem());
			if (n > most) {
				most = n;
				best = s;
			}
		}
		if (best.getItem() instanceof BlockItem b) human.material = b.getBlock().defaultBlockState();
		human.blocks = pack.count(Agent::builds);
	}

	private void dress() {
		for (EquipmentSlot slot : ARMOR) {
			ItemStack better = pack.best(s -> Pack.armor(s, slot));
			if (better.isEmpty() || Pack.armor(better, slot) <= wears(slot) + 0.05) continue;
			ItemStack old = body.getItemBySlot(slot).copy();
			pack.remove(better);
			body.setItemSlot(slot, better);
			gain(old);
			sound(SoundEvents.ARMOR_EQUIP_IRON.value(), 1, 1);
			human.swing();
			return;
		}
		if (body.getOffhandItem().isEmpty() || crew.level() > 1 && body.getHealth() < 9 && pack.count(Items.TOTEM_OF_UNDYING) > 0 && !body.getOffhandItem().is(Items.TOTEM_OF_UNDYING)) {
			ItemStack totem = crew.level() > 1 ? pack.first(s -> s.is(Items.TOTEM_OF_UNDYING)) : ItemStack.EMPTY;
			if (!totem.isEmpty()) {
				ItemStack old = body.getOffhandItem().copy();
				pack.remove(totem);
				body.setItemSlot(EquipmentSlot.OFFHAND, totem);
				gain(old);
				return;
			}
			ItemStack shield = pack.first(s -> s.is(Items.SHIELD));
			if (shield.isEmpty()) return;
			pack.remove(shield);
			body.setItemSlot(EquipmentSlot.OFFHAND, shield);
		}
	}

	private void collect() {
		flying.removeIf(f -> {
			if (!f.item.isAlive() || f.item.level() != level) return true;
			if (f.due > age) return false;
			if (f.item.distanceTo(body) < 6) grab(f.item);
			else f.item.setDefaultPickUpDelay();
			return true;
		});
		if (age % 3 != 0) return;
		for (ItemEntity i : level.getEntitiesOfClass(ItemEntity.class, body.getBoundingBox().inflate(1, 0.5, 1))) if (i.isAlive() && !i.hasPickUpDelay() && useful(i.getItem())) grab(i);
	}

	private void grab(ItemEntity item) {
		ItemStack rest = pack.add(item.getItem());
		int n = item.getItem().getCount() - rest.getCount();
		if (n <= 0) {
			pack.tidy(s -> !useful(s));
			return;
		}
		body.take(item, n);
		if (rest.isEmpty()) item.discard();
		else item.setItem(rest);
	}

	// ------------------------------------------------------------------ in and out of the world

	private void sound(net.minecraft.sounds.SoundEvent sound, float volume, float pitch) {
		level.playSound(null, pos.x, pos.y, pos.z, sound, SoundSource.PLAYERS, volume, pitch);
	}

	private void enter() {
		if (scatter > 0) {
			// Not right next to somebody. That would be no hunt for either of them.
			if (scatter < 48 && crew.runners().stream().anyMatch(p -> p.level() == level && p.position().distanceTo(pos) < 56)) scatter = 80;
			BlockPos spot = null;
			for (int far = scatter; spot == null && far >= 3; far = far * 2 / 3) spot = place(level, BlockPos.containing(pos), far);
			if (spot == null) {
				// The world is not there yet.
				level.getChunkSource().addTicketWithRadius(TicketType.ENDER_PEARL, ChunkPos.containing(BlockPos.containing(pos)), 5);
				away = 30;
				return;
			}
			pos = Vec3.atBottomCenterOf(spot);
		}
		scatter = 0;
		Vec3 d = prey == null ? new Vec3(0, 0, 1) : prey.position().subtract(pos);
		body = Puppet.spawn(level, pos, (float) Math.toDegrees(Math.atan2(-d.x, d.z)), kind.face, name());
		body.setHealth(Math.max(1, health));
		for (var e : wears.entrySet()) body.setItemSlot(e.getKey(), e.getValue().copy());
		wears.clear();
		human = new Human(body, hands, level.getRandom());
		human.purse = purse;
		human.vines = false;
		human.patience = 1200;
		tune();
		following = portal = riding = 0;
		closest = 1e9;
		gain = age;
		equip();
	}

	/** As good as the round wants him to be, also in the middle of it. */
	void tune() {
		if (human == null) return;
		int lv = crew.level();
		human.level(lv, kind.clumsy);
		dawdle = new int[]{20, 5, 0, 0}[lv];
	}

	/** How far he wants to get before he goes hunting. On brutal nobody comes in his shirt. */
	int wants() {
		return crew.level() == 3 ? Math.max(1, kind.wants) : kind.wants;
	}

	int stones() {
		return crew.level() > 1 ? Math.max(64, kind.blocks) : kind.blocks;
	}

	int meals() {
		return crew.level() == 3 ? Math.max(6, kind.meals) : crew.level() == 2 ? Math.max(3, kind.meals) : kind.meals;
	}

	/** Takes him out of the world for a while, with everything he has on. */
	private void leave(int ticks) {
		health = body.getHealth();
		wears.clear();
		for (EquipmentSlot s : ARMOR) wears.put(s, body.getItemBySlot(s).copy());
		wears.put(EquipmentSlot.OFFHAND, body.getOffhandItem().copy());
		remove();
		away = ticks;
	}

	void remove() {
		if (human != null) human.quit();
		if (body != null) body.discard();
		for (Flying f : flying) if (f.item.isAlive()) f.item.setDefaultPickUpDelay();
		flying.clear();
		body = null;
		human = null;
	}

	static boolean stands(ServerLevel level, BlockPos feet) {
		BlockState below = level.getBlockState(feet.below());
		return below.isFaceSturdy(level, feet.below(), Direction.UP) && level.getBlockState(feet).getCollisionShape(level, feet).isEmpty() && level.getBlockState(feet.above()).getCollisionShape(level, feet.above()).isEmpty()
				&& level.getFluidState(feet).isEmpty() && level.getFluidState(feet.above()).isEmpty() && !below.is(Blocks.MAGMA_BLOCK) && !below.is(BlockTags.CAMPFIRES) && !level.getBlockState(feet).is(BlockTags.FIRE);
	}

	/** A place to stand about that far from somewhere: on the surface, or wherever there is room at that height. */
	static BlockPos place(ServerLevel in, BlockPos near, int far) {
		var random = in.getRandom();
		boolean roof = in.dimensionType().hasCeiling();
		for (int i = 0; i < 40; i++) {
			double angle = random.nextDouble() * Math.PI * 2;
			int x = near.getX() + (int) Math.round(Math.sin(angle) * far), z = near.getZ() + (int) Math.round(Math.cos(angle) * far);
			if (!in.hasChunk(x >> 4, z >> 4) || !in.getWorldBorder().isWithinBounds(new BlockPos(x, 64, z))) continue;
			if (!roof) {
				BlockPos top = new BlockPos(x, in.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
				if (stands(in, top)) return top;
				continue;
			}
			for (int dy = 0; dy < 40; dy++) for (int s = -1; s <= 1; s += 2) {
				BlockPos p = new BlockPos(x, near.getY() + dy * s, z);
				if (p.getY() > in.getMinY() + 1 && p.getY() < 120 && stands(in, p)) return p;
			}
		}
		return null;
	}

	private boolean watched() {
		for (ServerPlayer p : crew.watchers()) if (p.level() == level && p.distanceTo(body) < 56) return true;
		return false;
	}

	// ------------------------------------------------------------------ one tick

	void tick() {
		age++;
		choose();
		if (body != null && body.isDeadOrDying()) {
			die();
			return;
		}
		if (body != null && body.isRemoved()) leave(40);
		if (body == null) {
			survivor.rest();
			if (away > 0) away--;
			else enter();
			return;
		}
		pos = body.position();
		if (age % 10 == 0) level.getChunkSource().addTicketWithRadius(TicketType.ENDER_PEARL, ChunkPos.containing(body.blockPosition()), 3);
		if (pos.y < level.getMinY() - 40) {
			body.hurtServer(level, body.damageSources().fellOutOfWorld(), 1000);
			return;
		}
		if (through()) return;
		boat();
		collect();
		equip();
		if (age % 30 == 0 && (engaged == 0 || prey == null || prey.level() != level || prey.distanceTo(body) > 9)) dress();
		if (age % 10 == 0) beasts();
		human.chore = null;
		human.target = null;
		human.rival = ready ? prey : null;
		decide();
		if (human != null && crew.level() > 1) {
			// All of them from the same side would be a queue.
			Vec3 away = Vec3.ZERO;
			for (Agent a : crew.mates()) if (a != this && a.body != null && a.level == level && a.pos.distanceTo(pos) < 5) away = away.add(pos.subtract(a.pos).multiply(1, 0, 1).scale(0.6 / Math.max(0.5, a.pos.distanceTo(pos))));
			human.spread = away;
		}
		if (body != null) human.tick();
	}

	/** Beasts only know people. Somebody has to tell them that he is one. */
	private void beasts() {
		if (level.getDifficulty() == net.minecraft.world.Difficulty.PEACEFUL) return;
		Mob nearest = null;
		for (Mob m : level.getEntitiesOfClass(Mob.class, body.getBoundingBox().inflate(16, 6, 16), m -> m instanceof Enemy && !(m instanceof net.minecraft.world.entity.NeutralMob) && m.isAlive())) {
			if (m.getTarget() == null && age % 40 == 0 && m.hasLineOfSight(body)) m.setTarget(body);
			if (m.getTarget() == body && m.distanceTo(body) < 4.5 && human.sees(m) && !(m instanceof Creeper) && (nearest == null || m.distanceTo(body) < nearest.distanceTo(body))) nearest = m;
		}
		if (nearest != null && engaged == 0) human.beware(nearest);
	}

	/** Nobody locks him up in a boat. */
	private void boat() {
		if (!body.isPassenger()) {
			riding = 0;
			return;
		}
		if (++riding < 14 + dawdle) return;
		var in = body.getVehicle();
		body.stopRiding();
		if (in instanceof AbstractBoat b) {
			human.swing();
			b.hurtServer(level, body.damageSources().mobAttack(body), 100);
		}
	}

	/** The nearest one, but nobody changes his mind all the time. */
	private void choose() {
		List<ServerPlayer> all = crew.runners();
		if (prey != null && !all.contains(prey)) prey = null;
		if (age % 20 != 0 && prey != null) return;
		double least = Double.MAX_VALUE;
		ServerPlayer best = null;
		for (ServerPlayer p : all) {
			double d = (p.level() != level ? 1e5 : 0) + p.position().distanceTo(pos) * (p == prey ? 0.65 : 1);
			if (d >= least) continue;
			least = d;
			best = p;
		}
		prey = best;
	}

	/** Which way the others are, for somebody who has a compass. */
	Vec3 heading() {
		if (prey == null) return null;
		return prey.level() == level ? prey.position() : crew.last(prey, level);
	}

	private void decide() {
		if (engaged > 0) engaged--;
		boolean same = prey != null && prey.level() == level;
		double far = same ? prey.distanceTo(body) : 1e9;
		// Whoever stands in front of him or has just hit him comes before any furnace.
		boolean provoked = same && body.getLastHurtByMob() == prey && body.tickCount - body.getLastHurtByMobTimestamp() < 80 && far < 40;
		// With empty hands he minds his own business, until somebody hits him.
		boolean armed = ready || !human.weapon.isEmpty() && far < 10;
		if (provoked || same && armed && (far < 26 && human.sees(prey) || far < 7)) {
			if (engaged == 0) {
				human.stopMining();
				speak("spot");
			}
			engaged = 140;
		}
		if (engaged > 0 && same && far < (ready ? 60 : 24)) {
			human.target = prey;
			return;
		}
		engaged = 0;
		if (grave != null) {
			recover();
			return;
		}
		if (!ready) {
			int limit = (int) ((crew.level() == 3 ? Math.max(20 * 360, kind.patience) : kind.patience) * (crew.level() == 0 ? 1.4 : crew.level() > 1 ? 0.85 : 1) / Math.min(2, 1 + deaths * 0.4));
			if (age - since > limit && human.weapon != ItemStack.EMPTY || level.dimension() != Level.OVERWORLD) set();
			else {
				// Whoever has been beaten twice wants something better first.
				work(Math.min(2, wants() + (age > 20 * 1200 ? 1 : 0) + (deaths > 1 ? 1 : 0)));
				return;
			}
		}
		if (prey == null) {
			work(2);
			return;
		}
		if (survivor.task() != null) {
			// Finishes what the hunt needs.
			chore(Survivor.ERRAND, false);
			return;
		}
		if (!same) follow();
		else hunt(far);
	}

	void set() {
		ready = true;
		upgraded = age;
		survivor.drop();
		gain = age;
		closest = 1e9;
		speak("go");
	}

	private void work(int stage) {
		chore(stage, true);
		if (survivor.task() == null && prey != null && human.chore == null) set();
		else if (human.lost > 500 && !watched()) relocate(24);
	}

	/** Runs one tick of whatever the list says. Something alive is a target, everything else is a chore. */
	private void chore(int stage, boolean plans) {
		Survivor.Task task = survivor.task();
		if (task != null && task.victim() != null) {
			human.target = task.victim();
			survivor.tick(stage);
			return;
		}
		if (task == null && !plans) return;
		if (task == null) {
			// Decides outside of his turn, so that nobody waits a tick for a chicken.
			if (!survivor.tick(stage)) return;
		}
		human.chore = () -> {
			if (!human.snack()) survivor.tick(stage);
		};
	}

	private void walk(Vec3 to, double near) {
		human.chore = () -> {
			if (!human.snack()) human.travel(to, near);
		};
	}

	/** Somewhere between flooded caves everybody loses the way. As long as nobody sees it, he turns up elsewhere. */
	private void relocate(int far) {
		log("relocated");
		leave(80);
		scatter = far;
	}

	private void hunt(double far) {
		following = 0;
		Vec3 at = prey.position();
		boolean watched = far < 60 || watched();
		if (far > FAR && !watched) {
			// He runs all that way, only that nobody sees it.
			leave((int) Math.min(2400, (far - 90) * 4));
			pos = at;
			scatter = 90;
			return;
		}
		if (far < 24 || far < closest - 6 || preyAt.distanceTo(at) > 40) {
			closest = far;
			preyAt = at;
			gain = age;
		} else if ((age - gain > 1300 || human.lost > 400) && !watched) {
			leave(100);
			pos = at;
			scatter = 64;
			return;
		}
		if (far > 80 && age - upgraded > 20 * 420 && wears(EquipmentSlot.CHEST) < 5) {
			// Still in his shirt after all this time. That has to change first.
			ready = false;
			since = age - kind.patience * 2 / 3;
			return;
		}
		if (far > 45 && human.food.isEmpty() && level.dimension() == Level.OVERWORLD && age % 200 == number * 7 % 200) {
			Survivor.Task food = survivor.meal();
			if (food != null) {
				survivor.order(food);
				return;
			}
		}
		if (far < 62 && far > 24 && waited < 20 * 20 && human.lost < 60 && prey.getArmorValue() > body.getArmorValue() && !human.sees(prey)) {
			// Better not alone. Somebody else is on his way.
			Agent friend = null;
			for (Agent a : crew.mates()) if (a != this && a.in() && a.ready && a.level == level && a.pos.distanceTo(at) > far + 12 && a.pos.distanceTo(at) < 170 && (friend == null || a.pos.distanceTo(at) < friend.pos.distanceTo(at))) friend = a;
			if (friend != null) {
				waited++;
				Vec3 with = friend.pos;
				if (with.distanceTo(pos) > 14) human.chore = () -> {
					if (!human.snack()) human.travel(with, 8);
				};
				return;
			}
		}
		if (far > 120) waited = 0;
		if (far < 34) {
			human.target = prey;
			return;
		}
		// Everybody comes from another side, and to where the other one will be.
		Vec3 to = at.subtract(pos).multiply(1, 0, 1).normalize(), side = new Vec3(-to.z, 0, to.x);
		double wide = Math.min(34, far * 0.35) * ((crew.level() > 1 ? crew.mates().indexOf(this) + 1 : number) % 3 - 1);
		Vec3 lead = prey.getKnownMovement().multiply(1, 0, 1).scale(Math.min(60, far) * 1.2);
		double most = crew.level() > 1 ? 44 : 28;
		if (lead.length() > most) lead = lead.normalize().scale(most);
		Vec3 goal = at.add(side.scale(wide)).add(lead);
		if (far > 60 && level.hasChunkAt(BlockPos.containing(goal)) && !level.dimensionType().hasCeiling()) {
			int x = (int) Math.floor(goal.x), z = (int) Math.floor(goal.z), y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
			goal = new Vec3(goal.x, Math.abs(y - at.y) < 24 ? y : at.y, goal.z);
		}
		Vec3 go = goal;
		human.chore = () -> {
			if (human.snack()) return;
			human.travel(go, 5);
			// A look at the compass now and then, like every hunter.
			if (age % 300 < 30 && human.doing.equals("travel")) human.hold(new ItemStack(Items.COMPASS));
		};
	}

	/** Back to where all his things are, if they are still worth it. */
	private void recover() {
		BlockPos at = grave.pos();
		boolean gone = grave.dimension() != level.dimension() || age - buried > 20 * 280 || !at.closerThan(body.blockPosition(), 260);
		if (!gone && at.closerThan(body.blockPosition(), 3)) {
			Survivor.Task loot = survivor.loot(12);
			if (loot != null) {
				survivor.order(loot);
			} else gone = true;
		}
		if (survivor.task() != null) {
			chore(0, false);
			return;
		}
		if (gone) {
			grave = null;
			return;
		}
		walk(Vec3.atBottomCenterOf(at), 2);
	}

	// ------------------------------------------------------------------ from world to world

	private static boolean gate(BlockState s) {
		return s.is(Blocks.NETHER_PORTAL) || s.is(Blocks.END_PORTAL);
	}

	/** Runs to the portal the other one has taken and through it. */
	private void follow() {
		following++;
		Vec3 exit = crew.last(prey, level);
		boolean watched = watched();
		if (exit == null || following > 20 * 200) {
			// There is no way from here. He finds one, and nobody sees which.
			if (!watched) arrive();
			else walk(exit == null ? pos : exit, 3);
			return;
		}
		double far = exit.distanceTo(pos);
		if (far > FAR && !watched) {
			leave((int) Math.min(2400, (far - 40) * 4));
			pos = exit;
			scatter = 40;
			return;
		}
		if (human.lost > 300 && !watched && far > 30) {
			leave(80);
			pos = exit;
			scatter = 24;
			return;
		}
		BlockPos gate = age % 10 == 0 || portal != 0 || far < 12 ? Eyes.find(level, BlockPos.containing(exit), 1, 6, 8, Agent::gate, (p, s) -> Eyes.way(BlockPos.containing(exit), p)) : null;
		if (gate != null && (Vec3.atBottomCenterOf(gate).distanceTo(pos) < 0.9 || Vec3.atBottomCenterOf(gate).distanceTo(pos) < 2.6 && human.straight(Vec3.atBottomCenterOf(gate)))) {
			Vec3 in = Vec3.atBottomCenterOf(gate);
			human.chore = () -> human.push(in);
			return;
		}
		if (far > 5 || gate != null) {
			walk(gate != null ? Vec3.atBottomCenterOf(gate) : exit, gate != null ? 0.6 : 3);
			return;
		}
		light(exit);
	}

	/** Somebody has put the portal out. He lights it again, if there is anything left of it. */
	private void light(Vec3 exit) {
		BlockPos near = BlockPos.containing(exit);
		PortalShape shape = null;
		BlockPos in = null;
		for (BlockPos p : BlockPos.betweenClosed(near.offset(-3, -2, -3), near.offset(3, 2, 3))) {
			if (!level.getBlockState(p).isAir()) continue;
			var found = PortalShape.findEmptyPortalShape(level, p, Direction.Axis.X);
			if (found.isEmpty()) continue;
			shape = found.get();
			in = p.immutable();
			break;
		}
		if (shape == null || level.dimension() == Level.END) {
			if (!watched() && following > 300) arrive();
			else human.go(exit, 2);
			return;
		}
		if (pack.count(Items.FLINT_AND_STEEL) == 0) {
			if (level.dimension() == Level.OVERWORLD) survivor.order(survivor.lighter());
			else if (!watched()) arrive();
			return;
		}
		PortalShape lit = shape;
		BlockPos at = in;
		human.chore = () -> {
			human.look(Vec3.atCenterOf(at));
			human.hold(new ItemStack(Items.FLINT_AND_STEEL));
			if (age % 20 != 0) return;
			human.swing();
			human.noise(at, SoundEvents.FLINTANDSTEEL_USE, 1, 1);
			lit.createPortalBlocks(level);
		};
	}

	/** Turns up where the other one has come out. */
	private void arrive() {
		log("arrives");
		Vec3 entry = crew.entry(prey);
		leave(20 * 12);
		level = prey.level();
		pos = entry == null || entry.distanceTo(prey.position()) > FAR ? prey.position() : entry;
		scatter = pos.distanceTo(prey.position()) < 24 ? 48 : 6;
	}

	/** @return true when he has just left this world through a portal */
	private boolean through() {
		BlockPos in = null;
		for (BlockPos p : BlockPos.betweenClosed(BlockPos.containing(body.getBoundingBox().getMinPosition()), BlockPos.containing(body.getBoundingBox().getMaxPosition()))) if (gate(level.getBlockState(p))) in = p.immutable();
		boolean wants = ready && prey != null && prey.level() != level;
		if (in == null || !wants) {
			portal = 0;
			return false;
		}
		BlockState s = level.getBlockState(in);
		if (++portal < (s.is(Blocks.END_PORTAL) ? 2 : 80)) {
			if (portal == 1) sound(SoundEvents.PORTAL_TRIGGER, 0.3F, 1);
			return false;
		}
		TeleportTransition to = ((Portal) s.getBlock()).getPortalDestination(level, body, in);
		if (to == null) return false;
		sound(SoundEvents.PORTAL_TRAVEL, 0.2F, 1.2F);
		leave(8);
		level = to.newLevel();
		pos = to.position();
		level.getChunkSource().addTicketWithRadius(TicketType.PORTAL, ChunkPos.containing(BlockPos.containing(pos)), 3);
		log("portal to " + level.dimension().identifier().getPath());
		return true;
	}

	// ------------------------------------------------------------------ the end and what comes after it

	void speak(String what) {
		if (age - spoke < 20 * 45 && !what.equals("die") && !what.equals("win")) return;
		spoke = age;
		crew.say(this, what);
	}

	/** Somebody has been caught, and he was close. */
	void cheer() {
		if (human == null) return;
		human.celebrate();
		speak("win");
	}

	private void die() {
		var random = level.getRandom();
		LivingEntity by = body.getKillCredit();
		Component how = body.getCombatTracker().getDeathMessage();
		List<ItemStack> drops = new ArrayList<>(pack.items);
		for (EquipmentSlot s : ARMOR) drops.add(body.getItemBySlot(s).copy());
		drops.add(body.getOffhandItem().copy());
		for (ItemStack s : drops) {
			if (s.isEmpty()) continue;
			ItemEntity item = new ItemEntity(level, pos.x, pos.y + 0.8, pos.z, s, random.nextGaussian() * 0.12, 0.25, random.nextGaussian() * 0.12);
			item.setDefaultPickUpDelay();
			level.addFreshEntity(item);
		}
		pack.items.clear();
		wears.clear();
		for (EquipmentSlot s : EquipmentSlot.values()) if (!body.getItemBySlot(s).isEmpty()) body.setItemSlot(s, ItemStack.EMPTY);
		if (human != null) human.quit();
		survivor.drop();
		deaths++;
		// A body stays for a second, as every dead body does.
		body = null;
		human = null;
		grave = pos.y < level.getMinY() ? null : GlobalPos.of(level.dimension(), BlockPos.containing(pos));
		away = crew.wait(this);
		buried = age + away;
		health = 20;
		engaged = 0;
		speak("die");
		crew.died(this, by instanceof Player ? by : null, how);
		level = crew.world();
		pos = crew.home();
		scatter = 5;
		ready = false;
		waited = 0;
		since = age + away;
	}

	CompoundTag save(net.minecraft.core.HolderLookup.Provider access) {
		CompoundTag tag = new CompoundTag();
		tag.putString("kind", kind.id);
		tag.putInt("number", number);
		tag.putString("level", level.dimension().identifier().toString());
		tag.putDouble("x", pos.x);
		tag.putDouble("y", pos.y);
		tag.putDouble("z", pos.z);
		tag.putFloat("health", health());
		tag.putInt("age", age);
		tag.putInt("since", since);
		tag.putInt("deaths", deaths);
		tag.putInt("away", away);
		tag.putInt("scatter", scatter);
		tag.putBoolean("ready", ready);
		tag.put("pack", pack.save(access));
		var ops = access.createSerializationContext(NbtOps.INSTANCE);
		CompoundTag worn = new CompoundTag();
		for (EquipmentSlot s : List.of(EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.HEAD, EquipmentSlot.FEET, EquipmentSlot.OFFHAND)) {
			ItemStack i = body == null ? wears.getOrDefault(s, ItemStack.EMPTY) : body.getItemBySlot(s);
			if (!i.isEmpty()) ItemStack.CODEC.encodeStart(ops, i).result().ifPresent(t -> worn.put(s.getName(), t));
		}
		tag.put("worn", worn);
		return tag;
	}

	static Agent load(Crew crew, CompoundTag tag, net.minecraft.server.MinecraftServer server) {
		ServerLevel level = server.getLevel(ResourceKey.create(Registries.DIMENSION, Identifier.parse(tag.getStringOr("level", "minecraft:overworld"))));
		Agent a = new Agent(crew, Kind.of(tag.getStringOr("kind", "")), tag.getIntOr("number", 1), level == null ? server.overworld() : level, new Vec3(tag.getDoubleOr("x", 0), tag.getDoubleOr("y", 64), tag.getDoubleOr("z", 0)));
		a.health = Math.max(1, tag.getFloatOr("health", 20));
		a.age = tag.getIntOr("age", 0);
		a.since = tag.getIntOr("since", 0);
		a.deaths = tag.getIntOr("deaths", 0);
		a.away = Math.max(40, tag.getIntOr("away", 40));
		a.scatter = tag.getIntOr("scatter", 0);
		a.ready = tag.getBooleanOr("ready", false);
		a.pack.load(tag.getListOrEmpty("pack"), server.registryAccess());
		var ops = server.registryAccess().createSerializationContext(NbtOps.INSTANCE);
		CompoundTag worn = tag.getCompoundOrEmpty("worn");
		for (EquipmentSlot s : EquipmentSlot.values()) if (worn.contains(s.getName())) ItemStack.CODEC.parse(ops, worn.get(s.getName())).result().ifPresent(i -> a.wears.put(s, i));
		return a;
	}
}
