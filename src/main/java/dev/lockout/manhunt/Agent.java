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
import net.minecraft.world.item.component.ResolvableProfile;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** One hunter who is not a person: what he owns, what he is up to and how he gets after somebody through three worlds. */
class Agent {
	/** What he gets to know from the round. */
	interface Crew {
		/** Everybody who can be caught right now. */
		List<? extends LivingEntity> runners();

		/** Everybody who would notice when somebody disappears. */
		List<ServerPlayer> watchers();

		/** The last place somebody was at in that world, or null. */
		Vec3 last(LivingEntity runner, Level level);

		/** Where somebody arrived when they came into the world they are in, or null. */
		Vec3 entry(LivingEntity runner);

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

		/** Everybody he has to look out for. */
		default List<? extends LivingEntity> foes(Agent agent) {
			return List.of();
		}

		/** Somebody who runs has got to the next part of the way. */
		default void split(Agent agent, String name, int ticks) {
		}

		/** The dragon is dead and he is out. */
		default void finished(Agent agent) {
		}
	}

	static final List<EquipmentSlot> ARMOR = List.of(EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.HEAD, EquipmentSlot.FEET);
	/** Further away than this nobody watches him run, so he does it in his head. */
	private static final double FAR = 170;
	private static final Set<Item> BUILDING = Set.of(Items.COBBLESTONE, Items.COBBLED_DEEPSLATE, Items.DIRT, Items.NETHERRACK, Items.STONE, Items.GRANITE, Items.DIORITE, Items.ANDESITE, Items.TUFF, Items.END_STONE, Items.BASALT, Items.BLACKSTONE, Items.CALCITE, Items.SANDSTONE, Items.DEEPSLATE, Items.NETHER_BRICKS, Items.SOUL_SOIL, Items.WARPED_WART_BLOCK, Items.NETHER_WART_BLOCK);

	private record Flying(ItemEntity item, int due) {
	}

	final Crew crew;
	final Kind kind;
	final int number;
	final Pack pack = new Pack();
	final Survivor survivor;
	final Squad squad = new Squad(this);
	final Map<EquipmentSlot, ItemStack> wears = new HashMap<>();
	Human human;
	Puppet body;
	ServerLevel level;
	Vec3 pos;
	int dawdle;
	int deaths;
	/** Who got him the last time. */
	LivingEntity lastBy;
	float health = 20;
	int age;
	/** Ticks until he is in the world again. */
	int away;
	/** Comes back this far from the place he was heading for, or exactly there. */
	int scatter;
	/** Has everything he wants, or has run out of patience. */
	boolean ready;
	int since;
	LivingEntity prey;
	int engaged;
	int following;
	int portal;
	int riding;
	GlobalPos grave;
	int buried;
	/** What lies there, as far as he remembers. */
	List<ItemStack> lost = List.of();
	/** How sure he is that it is still there and that he gets away with it, from 0 to 1. */
	private double hope;
	/** When he set out to get it, 0 before that, and how long he gives himself. */
	private int fetching, allowed;
	private double nearest;
	private int nearestAt;
	/** Where it has gone wrong before. */
	private GlobalPos trap;
	double closest = 1e9;
	Vec3 preyAt = Vec3.ZERO;
	int gain;
	int boxed;
	int spoke = -1200;
	int upgraded;
	/** Ticks he has held back for the others. */
	int waited;
	final List<Flying> flying = new ArrayList<>();
	/** What he has made up his mind to do, until something better turns up. */
	Plan plan = Plan.GEAR;
	Plan failed;
	int planned;
	/** What he packs for a fall besides a bucket: 0 nothing, 1 a boat, 2 ladders, 3 whatever is soft. */
	int kit;
	/** Runs after somebody with nothing but his fists, because that is how it starts. */
	boolean rush;
	boolean opening;
	int rushed;
	/** When he hit somebody last, and when he got nearer to him last. */
	int struck = -9999, nearAt;
	double near = 1e9;
	/** Runs away until then. */
	int flee;
	/** The others have covered him not long ago. Not again before that. */
	int rested;
	/** Since when the other one has been in another world while he was still packing. */
	int gone;
	/** The other one is on the water, and he has no boat. */
	boolean wet;
	int leashed = -9999;
	BlockPos shore;
	boolean wide;
	/** That water led nowhere. On foot until then. */
	int dry;
	Vec3 launched = Vec3.ZERO;
	int lurking;
	/** How good he is, 0 to 3, or -1 for as good as everybody in the round. */
	int rank = -1;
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
		// Off he goes. Everything else can wait until that has failed.
		opening = ready = true;
		kit = level.getRandom().nextInt(4);
		if (skill() > 1 && kit == 0) kit = 1 + level.getRandom().nextInt(2);
		plan = Plan.draw(kind, level.getRandom(), Map.of());
		log("plan " + plan + " kit " + kit);
	}

	int skill() {
		return rank >= 0 ? rank : crew.level();
	}

	void log(String what) {
		if (logger != null) logger.accept(what);
	}

	/** Another name and another face than his job gives him, or null. */
	Component alias;
	ResolvableProfile look;

	Component name() {
		if (alias != null) return alias;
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
		if (age < flee) return "flee";
		if (human != null && human.doing.equals("sail")) return "sail";
		if (lurking > 0) return "lurk";
		if (engaged > 0) return "fight";
		if (grave != null) return "grave";
		if (prey != null && ready) return prey.level() != level ? "portal" : "hunt";
		return survivor.task() == null ? "hunt" : survivor.task().name;
	}

	LivingEntity prey() {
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

	/** Nobody walks around with ten heaps of rubble and then has no pocket left for the pearl. */
	private void tidy() {
		pack.tidy(s -> !useful(s));
		pack.thin(Agent::builds, 5);
	}

	void gain(ItemStack stack) {
		if (stack.isEmpty()) return;
		tidy();
		ItemStack rest = pack.add(stack);
		if (!rest.isEmpty() && body != null) level.addFreshEntity(new ItemEntity(level, pos.x, pos.y + 1, pos.z, rest));
	}

	/** Goes on in the same direction when he looks for something. */
	boolean steadfast() {
		return false;
	}

	/** So many beds he takes along. */
	int bunks() {
		return skill() == 0 ? 0 : 5;
	}

	/** The same blows a real player would get in this world. */
	net.minecraft.world.Difficulty grade() {
		return level.getDifficulty();
	}

	/** Something only he needs. */
	boolean fancies(ItemStack s) {
		return false;
	}

	boolean useful(ItemStack s) {
		return fancies(s) || builds(s) || Pack.meal(s) > 0 || s.is(ItemTags.LOGS) || s.is(ItemTags.PLANKS) || s.is(Items.STICK) || s.isDamageableItem() || s.is(Items.RAW_IRON) || s.is(Items.IRON_INGOT) || s.is(Items.DIAMOND)
				|| s.is(Items.COAL) || s.is(Items.CHARCOAL) || s.is(Items.FLINT) || s.is(Items.OBSIDIAN) || s.is(Items.ARROW) || s.is(Items.ENDER_PEARL) || s.is(Items.CRAFTING_TABLE) || s.is(Items.FURNACE)
				|| s.is(Items.BUCKET) || s.is(Items.WATER_BUCKET) || s.is(Items.LAVA_BUCKET) || s.is(Items.STRING) || s.is(Items.FEATHER) || s.is(Items.TOTEM_OF_UNDYING) || trick(s);
	}

	/** Not for the crafting table, but for a good moment. */
	static boolean trick(ItemStack s) {
		return s.is(ItemTags.BEDS) || s.is(ItemTags.WOOL) || s.is(ItemTags.BOATS) || s.is(ItemTags.SPEARS) || s.is(Items.HAY_BLOCK) || s.is(Items.SLIME_BLOCK) || s.is(Items.LADDER) || s.is(Items.FISHING_ROD);
	}

	/** He is a part of what is in his pockets: whatever is there he can use, and nothing else. */
	final Human.Purse purse = new Human.Purse() {
		@Override
		public void use(Item item, int amount) {
			if (amount < 0) gain(new ItemStack(item, -amount));
			else pack.take(s -> s.is(item), amount);
		}

		@Override
		public void claim(AABB where) {
			for (ItemEntity i : level.getEntitiesOfClass(ItemEntity.class, where, ItemEntity::isAlive)) {
				i.setPickUpDelay(40);
				flying.add(new Flying(i, age + 7));
			}
		}

		@Override
		public ItemStack first(java.util.function.Predicate<ItemStack> what) {
			return pack.first(what);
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

	final Human.Hands hands = new Human.Hands() {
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

	double blade(ItemStack s) {
		if (s.is(Items.MACE) || s.is(Items.TRIDENT)) return 0;
		return s.is(ItemTags.SWORDS) ? Human.damage(s) + 1.5 : s.is(ItemTags.AXES) ? Human.damage(s) * 0.6 : 0;
	}

	/** Best tool in every hand, best armour on. */
	void equip() {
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
		human.flintstone = skill() > 1 ? pack.first(s -> s.is(Items.FLINT_AND_STEEL)) : ItemStack.EMPTY;
		human.flint = !human.flintstone.isEmpty();
		if (age > boxed && human.doing.equals("wall")) boxed = age + 20 * (skill() == 3 ? 40 : 90);
		human.marksman = plan == Plan.SNIPER;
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

	void dress() {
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
		if (body.getOffhandItem().isEmpty() || skill() > 1 && body.getHealth() < 9 && pack.count(Items.TOTEM_OF_UNDYING) > 0 && !body.getOffhandItem().is(Items.TOTEM_OF_UNDYING)) {
			ItemStack totem = skill() > 1 ? pack.first(s -> s.is(Items.TOTEM_OF_UNDYING)) : ItemStack.EMPTY;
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

	void collect() {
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

	/** Somebody throws him that. Nobody else picks it up, and he only once it is there. */
	void expect(ItemEntity item, int ticks) {
		item.setPickUpDelay(40);
		flying.add(new Flying(item, age + ticks));
	}

	/** Nothing that he is doing suffers when he stops for a moment. */
	boolean calmly() {
		return human != null && age > flee && !human.sailing() && (prey == null || !ready || prey.level() != level || prey.distanceTo(body) > 30);
	}

	/** Has everything he wanted to have. */
	boolean done() {
		return ready;
	}

	void grab(ItemEntity item) {
		ItemStack rest = pack.add(item.getItem());
		int n = item.getItem().getCount() - rest.getCount();
		if (n <= 0) {
			tidy();
			return;
		}
		body.take(item, n);
		if (rest.isEmpty()) item.discard();
		else item.setItem(rest);
	}

	// ------------------------------------------------------------------ in and out of the world

	void sound(net.minecraft.sounds.SoundEvent sound, float volume, float pitch) {
		level.playSound(null, pos.x, pos.y, pos.z, sound, SoundSource.PLAYERS, volume, pitch);
	}

	void enter() {
		if (scatter > 0) {
			// Not right next to somebody. That would be no hunt for either of them.
			if (!opening && !rush && scatter < 48 && crew.runners().stream().anyMatch(p -> p.level() == level && p.position().distanceTo(pos) < 56)) scatter = 80;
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
		body = Puppet.spawn(level, pos, (float) Math.toDegrees(Math.atan2(-d.x, d.z)), look == null ? kind.face : look, name());
		body.grade = grade();
		body.setHealth(Math.max(1, health));
		for (var e : wears.entrySet()) body.setItemSlot(e.getKey(), e.getValue().copy());
		wears.clear();
		human = new Human(body, hands, level.getRandom());
		human.purse = purse;
		human.vines = false;
		human.patience = 1200;
		tune();
		following = portal = riding = 0;
		if (opening || rush) {
			rush = ready = true;
			rushed = nearAt = age;
			near = 1e9;
		}
		opening = false;
		closest = 1e9;
		gain = age;
		equip();
	}

	/** As good as the round wants him to be, also in the middle of it. */
	void tune() {
		if (human == null) return;
		int lv = skill();
		human.level(lv, kind.clumsy);
		dawdle = new int[]{20, 5, 0, 0}[lv];
	}

	/** How far he wants to get before he goes hunting. On brutal nobody comes in his shirt. */
	int wants() {
		int most = plan == Plan.RUSH ? 0 : plan == Plan.GEAR ? Math.min(2, kind.wants + 1) : kind.wants;
		return skill() == 3 ? Math.max(1, most) : most;
	}

	int stones() {
		return skill() > 1 ? Math.max(64, kind.blocks) : kind.blocks;
	}

	int meals() {
		int own = larder(), near = 0;
		for (Agent a : crew.mates()) if (a.in() && a.level == level && a.pos.distanceTo(pos) < 48) near++;
		// With company one of them does the shopping for all.
		return near < 2 || own == 0 ? own : number % 3 == 1 ? own + 6 : Math.max(2, own - 2);
	}

	private int larder() {
		return skill() == 3 ? Math.max(6, kind.meals) : skill() == 2 ? Math.max(3, kind.meals) : kind.meals;
	}

	/** Takes him out of the world for a while, with everything he has on. */
	void leave(int ticks) {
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

	/** Chunks around him that are there because of him. */
	int sight() {
		return 3;
	}

	boolean watched() {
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
		if (age % 10 == 0) level.getChunkSource().addTicketWithRadius(TicketType.ENDER_PEARL, ChunkPos.containing(body.blockPosition()), sight());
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
		if (human != null && skill() > 1) {
			// All of them from the same side would be a queue.
			Vec3 away = Vec3.ZERO;
			for (Agent a : crew.mates()) if (a != this && a.body != null && a.level == level && a.pos.distanceTo(pos) < 5) away = away.add(pos.subtract(a.pos).multiply(1, 0, 1).scale(0.6 / Math.max(0.5, a.pos.distanceTo(pos))));
			human.spread = away;
		}
		if (body != null) human.tick();
	}

	/** Beasts only know people. Somebody has to tell them that he is one. */
	void beasts() {
		if (level.getDifficulty() == net.minecraft.world.Difficulty.PEACEFUL) return;
		Mob nearest = null;
		for (Mob m : level.getEntitiesOfClass(Mob.class, body.getBoundingBox().inflate(40, 14, 40), m -> m instanceof Enemy && m.distanceTo(body) < m.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.FOLLOW_RANGE) && !(m instanceof net.minecraft.world.entity.NeutralMob) && m.isAlive())) {
			if (m.getTarget() == null && age % 40 == 0 && m.hasLineOfSight(body)) m.setTarget(body);
			if (m.getTarget() == body && m.distanceTo(body) < 4.5 && human.sees(m) && !(m instanceof Creeper) && (nearest == null || m.distanceTo(body) < nearest.distanceTo(body))) nearest = m;
		}
		if (nearest != null && engaged == 0) human.beware(nearest);
	}

	/** Nobody locks him up in a boat. */
	void boat() {
		if (!body.isPassenger()) {
			riding = 0;
			return;
		}
		if (human.sailing()) {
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
	void choose() {
		List<? extends LivingEntity> all = crew.runners();
		if (prey != null && !all.contains(prey)) prey = null;
		if (age % 20 != 0 && prey != null) return;
		double least = Double.MAX_VALUE;
		LivingEntity best = null;
		for (LivingEntity p : all) {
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

	/** Roughly how much somebody can take and hand out. */
	private static double power(LivingEntity e, ItemStack weapon) {
		return (e.getHealth() + e.getAbsorptionAmount()) / 20 * (1 + e.getArmorValue() * 0.08) * (2 + Human.damage(weapon) * 0.5) * (e.getOffhandItem().is(Items.SHIELD) ? 1.25 : 1);
	}

	double chances() {
		if (prey == null) return 1;
		double own = power(body, human.weapon);
		for (Agent a : crew.mates()) if (a != this && a.in() && a.level == level && (a.ready || a instanceof Runner) && a.pos.distanceTo(prey.position()) < 16) own += power(a.body, a.human.weapon) * 0.7;
		return own / power(prey, prey.getMainHandItem());
	}

	private static boolean floats(LivingEntity e) {
		return e.getVehicle() instanceof AbstractBoat || e.isInWater();
	}

	boolean boats() {
		return pack.count(s -> s.is(ItemTags.BOATS)) > 0;
	}

	/** Why it makes no sense to go on running after somebody like this, or null. */
	String hopeless(boolean same, double far) {
		if (!same) return "gone";
		if (far < near - 4) {
			near = far;
			nearAt = age;
		}
		if (age - rushed < 60) return null;
		if (far > 12 && (floats(prey) || wide && age - nearAt > 160) && !boats() && !human.sailing() && (far > 40 || age - nearAt > 120)) return "sea";
		double chances = chances();
		if (body.getHealth() < 8 && chances < 0.9 && human.food.isEmpty()) return "hurt";
		if (chances < 0.28 && age - rushed > 100) return "strong";
		if (far > 70 && age - nearAt > 200 || far > 28 && age - nearAt > 20 * 25) return "lost";
		if (far > 9 && age - Math.max(rushed, struck) > (plan == Plan.RUSH ? 20 * 150 : 20 * 75)) return "long";
		return null;
	}

	/** Enough of that. First he gets himself something decent. */
	void retreat(String why, double far) {
		log("gear " + why + " far " + (int) Math.min(far, 9999));
		ready = rush = false;
		engaged = 0;
		since = age;
		gone = 0;
		wet = why.equals("sea");
		if ((why.equals("hurt") || why.equals("strong")) && far < 22) flee = age + 170;
		human.forget();
		replan(true);
	}

	/** Something has happened, or some time has passed: is this still a good idea? */
	void replan(boolean now) {
		var random = level.getRandom();
		if (!now && age < planned) return;
		planned = age + 900 + random.nextInt(700);
		if (random.nextInt(now ? 4 : 2) == 0) return;
		Map<Plan, Double> w = new java.util.EnumMap<>(Plan.class);
		if (failed != null) w.merge(failed, 0.3, (a, b) -> a * b);
		int beds = pack.count(s -> s.is(ItemTags.BEDS));
		boolean over = level.dimension() == Level.OVERWORLD;
		w.merge(Plan.BOMBER, beds > 0 ? 3 : !over || skill() == 0 ? 0.05 : survivor.sheep(24) != null ? 2.5 : 1, (a, b) -> a * b);
		if (pack.count(s -> s.is(ItemTags.SPEARS)) > 0) w.merge(Plan.LANCER, 2.0, (a, b) -> a * b);
		if (pack.count(Items.FISHING_ROD) > 0) w.merge(Plan.ANGLER, 3.0, (a, b) -> a * b);
		else if (!over) w.merge(Plan.ANGLER, 0.05, (a, b) -> a * b);
		if (pack.count(Items.BOW) > 0) w.merge(Plan.SNIPER, 2.5, (a, b) -> a * b);
		else if (!over) w.merge(Plan.SNIPER, 0.05, (a, b) -> a * b);
		if (prey != null && body != null) {
			double chances = chances();
			w.merge(Plan.RUSH, chances > 1.2 ? 2.5 : chances < 0.5 ? 0.2 : 1, (a, b) -> a * b);
			w.merge(Plan.GEAR, chances < 0.5 ? 2.5 : 1, (a, b) -> a * b);
			// Whoever sails gets knocked out of his boat with a spear.
			if (prey.getVehicle() instanceof AbstractBoat) w.merge(Plan.LANCER, 1.8, (a, b) -> a * b);
			if (prey.getY() > pos.y + 8) w.merge(Plan.ANGLER, 1.6, (a, b) -> a * b);
		}
		// Not all of them the same.
		for (Agent a : crew.mates()) if (a != this) w.merge(a.plan, 0.55, (x, y) -> x * y);
		Plan next = Plan.draw(kind, random, w);
		if (next == plan) return;
		plan = next;
		log("plan " + plan);
	}

	void decide() {
		if (engaged > 0) engaged--;
		boolean same = prey != null && prey.level() == level;
		double far = same ? prey.distanceTo(body) : 1e9;
		if (same && prey.getLastHurtByMob() == body && prey.tickCount - prey.getLastHurtByMobTimestamp() < 4) struck = age;
		if (same && age % 20 == 0) wide = far > 16 && sea();
		replan(false);
		if (rush && age % 10 == 0) {
			String why = hopeless(same, far);
			if (why != null) retreat(why, far);
		}
		if (human.sailing() || same && ready && age > dry && far > 7 && boats() && (body.onGround() || body.isInWater()) && (floats(prey) && far < 90 || wide)) {
			if (sail(same, far)) return;
		}
		// Whoever stands in front of him or has just hit him comes before any furnace.
		boolean provoked = same && body.getLastHurtByMob() == prey && body.tickCount - body.getLastHurtByMobTimestamp() < 80 && far < 40;
		if (age < flee) {
			if (same && far < 34 && !(provoked && far < 3.2)) {
				Vec3 off = pos.subtract(prey.position()).multiply(1, 0, 1), to = pos.add((off.lengthSqr() < 0.1 ? new Vec3(1, 0, 0) : off.normalize()).scale(22));
				human.chore = () -> {
					if (far < 9 || !human.snack()) human.travel(to, 3);
				};
				return;
			}
			if (!same || far >= 34) flee = 0;
		}
		// Without enough in his hands he minds his own business, until somebody hits him or it looks easy.
		boolean armed = ready || !human.weapon.isEmpty() && far < 18 && body.getHealth() > 10 && chances() > 0.75;
		if (provoked || same && armed && (far < 26 && human.sees(prey) || far < 7)) {
			if (engaged == 0) {
				human.stopMining();
				speak("spot");
			}
			engaged = 140;
		}
		if (engaged > 0 && same && far < 12 && age > rested && squad.covered(prey)) {
			flee = age + 110;
			rested = age + 500;
			engaged = 0;
			return;
		}
		if (engaged > 0 && same && far < (ready ? 60 : 24)) {
			lurking = 0;
			human.target = prey;
			return;
		}
		engaged = 0;
		if (squad.tick()) return;
		if (grave != null) {
			recover();
			return;
		}
		if (!ready) {
			int limit = (int) ((skill() == 3 ? Math.max(20 * 360, kind.patience) : kind.patience) * (skill() == 0 ? 1.4 : skill() > 1 ? 0.85 : 1) * (plan == Plan.RUSH ? 0.6 : plan == Plan.GEAR ? 1.15 : 1) / Math.min(2, 1 + deaths * 0.4));
			if (prey != null && !same && level.dimension() == Level.OVERWORLD) {
				// He is through the portal. Whatever is not finished by then stays unfinished.
				if (gone == 0) {
					gone = age;
					log("hurries");
				}
				limit = Math.min(limit, gone - since + 20 * (skill() == 0 ? 130 : skill() == 3 ? 60 : 90));
			} else gone = 0;
			// With the iron already in the bag he puts it in the furnace first.
			if (pack.count(Items.RAW_IRON) > 2 && gone == 0) limit += 20 * 80;
			boolean sails = wet && boats() && same && (floats(prey) || wide);
			if (sails) {
				// Now he has one, too.
				set();
				rush = true;
				rushed = nearAt = age;
				near = 1e9;
			} else if (age - since > limit && human.weapon != ItemStack.EMPTY || level.dimension() != Level.OVERWORLD) set();
			else if (same && far > 260 && !survivor.waits() && !watched()) {
				// Too far. He packs the rest on the way, and nobody sees him run.
				log("catches up from " + (int) far);
				Vec3 at = prey.position();
				survivor.drop();
				leave((int) Math.min(2400, (far - 100) * 3.6));
				pos = at;
				scatter = 100;
				return;
			} else {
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

	/** A lot of water between the two. */
	boolean sea() {
		Vec3 d = prey.position().subtract(pos).multiply(1, 0, 1), on = d.normalize();
		int run = 0;
		for (int i = 4; i < Math.min(d.length(), 72); i += 4) {
			Vec3 p = pos.add(on.scale(i));
			int x = (int) Math.floor(p.x), z = (int) Math.floor(p.z);
			if (!level.hasChunk(x >> 4, z >> 4)) break;
			BlockPos top = new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1, z);
			run = level.getBlockState(top).is(Blocks.WATER) ? run + 1 : 0;
			if (run >= 5) return true;
		}
		return false;
	}

	/** Over the water in his own boat. @return false when he goes on foot after all */
	boolean sail(boolean same, double far) {
		if (human.sailing()) {
			if (!same || !ready) {
				human.land();
				return false;
			}
			if (!body.isPassenger()) launched = pos;
			Vec3 lead = prey.position().add(prey.getKnownMovement().multiply(1, 0, 1).scale(Math.min(20, far * 0.6)));
			human.chore = () -> {
				human.sail(prey, lead, null);
				if (!human.sailing() && launched.distanceTo(pos) < 12) dry = age + 700;
			};
			return true;
		}
		if (age % 20 == 0 || shore == null) {
			BlockPos me = body.blockPosition();
			Vec3 to = prey.position().subtract(pos).multiply(1, 0, 1).normalize();
			shore = Eyes.find(level, me, 2, 3, 10, s -> s.is(Blocks.WATER) && s.getFluidState().isSource(), (p, s) -> {
				if (!level.getBlockState(p.above()).isAir()) return -1;
				for (int i = 1; i < 7; i += 2) if (!level.getFluidState(BlockPos.containing(Vec3.atCenterOf(p).add(to.scale(i)))).isSource()) return -1;
				for (Direction d : Direction.Plane.HORIZONTAL) if (Eyes.state(level, p.relative(d)).getFluidState().isEmpty()) return Eyes.way(me, p) + 6;
				return Eyes.way(me, p);
			});
		}
		BlockPos at = shore;
		if (at == null || !at.closerThan(body.blockPosition(), 34)) return false;
		human.chore = () -> {
			if (Vec3.atCenterOf(at).distanceTo(body.getEyePosition()) < 4.2) human.sail(prey, prey.position(), at);
			else if (human.approach(at)) human.sail(prey, prey.position(), at);
		};
		return true;
	}

	/** While he is still packing: the way to go, if the other one is about to get lost. */
	Vec3 leash() {
		if (prey == null || prey.level() != level || age - leashed < 700 || level.dimension() != Level.OVERWORLD) return null;
		Vec3 d = prey.position().subtract(pos).multiply(1, 0, 1);
		if (d.length() < 130) return null;
		leashed = age;
		log("keeps up " + (int) d.length());
		Vec3 to = pos.add(d.normalize().scale(70));
		int x = (int) Math.floor(to.x), z = (int) Math.floor(to.z);
		return new Vec3(to.x, level.hasChunk(x >> 4, z >> 4) ? level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) : pos.y, to.z);
	}

	void set() {
		ready = true;
		rush = wet = false;
		gone = 0;
		upgraded = age;
		survivor.drop();
		gain = age;
		closest = 1e9;
		speak("go");
	}

	void work(int stage) {
		chore(stage, true);
		if (survivor.task() == null && prey != null && human.chore == null) set();
		else if (human.lost > 500 && !watched()) relocate(24);
	}

	/** Runs one tick of whatever the list says. Something alive is a target, everything else is a chore. */
	void chore(int stage, boolean plans) {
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

	void walk(Vec3 to, double near) {
		human.chore = () -> {
			if (!human.snack()) human.travel(to, near);
		};
	}

	/** Somewhere between flooded caves everybody loses the way. As long as nobody sees it, he turns up elsewhere. */
	void relocate(int far) {
		log("relocated");
		leave(80);
		scatter = far;
	}

	void hunt(double far) {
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
		if (far > 26 && (floats(prey) || wide) && !boats() && age % 60 == 0) {
			Survivor.Task boat = survivor.boat();
			if (boat != null) {
				survivor.order(boat);
				return;
			}
		}
		if (far > 60 && age % 50 == number * 7 % 50 && !human.sees(prey)) {
			// Something useful right beside the way.
			Survivor.Task grab = survivor.grab(13);
			if (grab != null) {
				survivor.order(grab);
				return;
			}
		}
		if (far > 45 && !rush && human.food.isEmpty() && level.dimension() == Level.OVERWORLD && age % 200 == number * 7 % 200) {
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
		double wide = Math.min(34, far * 0.35) * ((skill() > 1 ? crew.mates().indexOf(this) + 1 : number) % 3 - 1);
		Vec3 lead = prey.getKnownMovement().multiply(1, 0, 1).scale(Math.min(60, far) * 1.2);
		double most = skill() > 1 ? 44 : 28;
		if (plan == Plan.AHEAD) {
			// Not after him but in front of him.
			most = 72;
			lead = lead.scale(1.8);
		}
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

	/** How many ticks it would take to get something like this again. What he has better himself is worth nothing. */
	double worth(ItemStack s) {
		int n = s.getCount();
		double magic = s.isEnchanted() ? 400 : 0;
		for (EquipmentSlot slot : ARMOR) {
			double armor = Pack.armor(s, slot);
			if (armor > 0) return armor <= wears(slot) + 0.05 ? 0 : (armor - wears(slot)) * 170 + magic;
		}
		if (s.is(Items.TOTEM_OF_UNDYING) || s.is(Items.ENCHANTED_GOLDEN_APPLE) || s.is(Items.MACE) || s.is(Items.ELYTRA)) return 2500;
		if (s.is(Items.SHIELD)) return body.getOffhandItem().is(Items.SHIELD) || pack.count(Items.SHIELD) > 0 ? 0 : 400;
		if (s.is(Items.BOW) || s.is(Items.CROSSBOW) || s.is(Items.FLINT_AND_STEEL) || s.is(Items.FISHING_ROD)) return pack.count(s.getItem()) > 0 ? 0 : 350 + magic;
		if (s.is(Items.BUCKET) || s.is(Items.WATER_BUCKET) || s.is(Items.LAVA_BUCKET)) return 400 * n;
		if (s.isDamageableItem()) {
			if (s.is(ItemTags.SWORDS) && Human.damage(s) <= Human.damage(human.weapon)) return 0;
			BlockState stone = Blocks.STONE.defaultBlockState();
			if (s.is(ItemTags.PICKAXES) && s.getDestroySpeed(stone) <= human.pickaxe.getDestroySpeed(stone)) return 0;
			// Wood and stone grow on every corner.
			int most = s.getMaxDamage();
			return (most < 140 ? 30 : most < 200 ? 150 : most < 400 ? 500 : 1500) * (1 - (double) s.getDamageValue() / most) + (most < 140 ? 0 : magic);
		}
		if (s.is(Items.DIAMOND) || s.is(Items.GOLDEN_APPLE)) return 600 * n;
		if (s.is(Items.ENDER_PEARL) || s.is(Items.BLAZE_ROD)) return 400 * n;
		if (s.is(Items.RAW_IRON) || s.is(Items.IRON_INGOT)) return 120 * n;
		if (s.is(Items.OBSIDIAN)) return 150 * n;
		if (s.is(ItemTags.BEDS)) return 150 * n;
		if (s.is(Items.EMERALD) || s.is(Items.GOLD_INGOT)) return 50 * n;
		if (s.is(Items.ARROW)) return 10 * n;
		if (Pack.meal(s) > 0) return human.food.isEmpty() ? Math.min(250, 25 * n) : 0;
		return 0;
	}

	/** About as many ticks as the way there costs him. */
	private double trip(BlockPos at) {
		Vec3 to = Vec3.atCenterOf(at);
		double way = to.distanceTo(pos);
		// On the way to the one he is after it costs next to nothing.
		if (prey != null && prey.level() == level) way = Math.max(way * 0.4, way + to.distanceTo(prey.position()) - pos.distanceTo(prey.position()));
		// Down into some cave takes much longer than over a meadow.
		return 60 + way * 4.5 + Math.max(0, pos.y - to.y - 6) * 12;
	}

	/** Is it smart to run back for that? */
	private boolean pays(BlockPos at) {
		double sum = 0;
		for (ItemStack s : lost) sum += worth(s);
		// A handful of sticks and a wooden pickaxe: that is gone, and he makes a new one.
		if (sum < 200) return false;
		sum *= hope * new double[]{1.4, 1.15, 1, 1}[skill()];
		if (prey != null && prey.level() == level) {
			double there = prey.position().distanceTo(Vec3.atCenterOf(at));
			// Whoever has just beaten him with all that on stands right beside it.
			if (there < 20) sum *= 0.4;
			else if (rush && prey.distanceTo(body) < 50) sum *= 0.6;
		}
		double trip = trip(at);
		return age - buried + trip < 20 * 280 && sum * (fetching > 0 ? 1.4 : 1) > trip;
	}

	private void forgo(String why) {
		log("lets it lie: " + why);
		if (fetching > 0) survivor.drop();
		grave = null;
		lost = List.of();
		fetching = 0;
	}

	/** Back to where all his things are, if they are still worth it. */
	void recover() {
		BlockPos at = grave.pos();
		if (grave.dimension() != level.dimension() || age - buried > 20 * 280) {
			forgo("gone");
			return;
		}
		double far = Math.sqrt(at.distSqr(body.blockPosition()));
		if (fetching == 0 || age % 40 == 0 && far > 12) {
			if (!pays(at)) {
				forgo("junk");
				return;
			}
		}
		if (fetching == 0) {
			fetching = nearestAt = age;
			nearest = far;
			allowed = (int) (200 + trip(at) * 2);
			log("fetches his things from " + (int) far);
		}
		if (far < nearest - 2) {
			nearest = far;
			nearestAt = age;
		}
		if (age - fetching > allowed || far > 8 && age - nearestAt > 20 * 12) {
			forgo("no way there");
			return;
		}
		Survivor.Task task = survivor.task();
		if (task != null && !task.name.equals("loot") && !task.name.equals("chest")) {
			// Everything picked up, and he already has the next thing in mind.
			if (far < 16) {
				fetching = 0;
				forgo("done");
				return;
			}
			survivor.drop();
			task = null;
		}
		if (task != null) {
			chore(0, false);
			return;
		}
		if (far < 9) {
			boolean any = !level.getEntitiesOfClass(ItemEntity.class, body.getBoundingBox().inflate(14, 8, 14), i -> i.isAlive() && survivor.wanted(i.getItem())).isEmpty();
			Survivor.Task loot = any ? survivor.loot(12) : null;
			if (loot != null) {
				survivor.order(loot);
				chore(0, false);
				return;
			}
			if (!any || far < 3) {
				forgo("done");
				return;
			}
		}
		walk(Vec3.atBottomCenterOf(at), 2);
	}

	// ------------------------------------------------------------------ from world to world

	private static boolean gate(BlockState s) {
		return s.is(Blocks.NETHER_PORTAL) || s.is(Blocks.END_PORTAL);
	}

	/** Runs to the portal the other one has taken and through it. */
	void follow() {
		following++;
		if (plan == Plan.AHEAD && lurk()) return;
		lurking = 0;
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

	/** One goes in after him, and one waits where he comes out again. */
	boolean lurk() {
		Vec3 exit = crew.last(prey, level);
		if (exit == null || level.dimension() != Level.OVERWORLD || lurking > 20 * 240 || crew.mates().stream().noneMatch(a -> a != this && (a.level == prey.level() || a.ready && a.plan != Plan.AHEAD))) return false;
		following = 0;
		if (lurking == 0) log("lurks");
		lurking++;
		double angle = number * 2.1 + kind.ordinal();
		Vec3 beside = exit.add(Math.sin(angle) * 6, 0, Math.cos(angle) * 6);
		if (beside.subtract(pos).horizontalDistance() > 2.5 && lurking % 400 < 300) walk(beside, 1.5);
		else human.chore = () -> {
			if (!human.snack()) human.lurk(exit.add(0, 1, 0));
		};
		return true;
	}

	/** Somebody has put the portal out. He lights it again, if there is anything left of it. */
	void light(Vec3 exit) {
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
	void arrive() {
		log("arrives");
		Vec3 entry = crew.entry(prey);
		leave(20 * 12);
		level = (ServerLevel) prey.level();
		pos = entry == null || entry.distanceTo(prey.position()) > FAR ? prey.position() : entry;
		scatter = pos.distanceTo(prey.position()) < 24 ? 48 : 6;
	}

	/** Whether he means to go through, or only stands there. */
	boolean enters(BlockPos gate) {
		return ready && prey != null && prey.level() != level;
	}

	/** He has just come out on the other side. */
	void crossed(ServerLevel from, Vec3 at) {
	}

	/** @return true when he has just left this world through a portal */
	boolean through() {
		BlockPos in = null;
		for (BlockPos p : BlockPos.betweenClosed(BlockPos.containing(body.getBoundingBox().getMinPosition()), BlockPos.containing(body.getBoundingBox().getMaxPosition()))) if (gate(level.getBlockState(p))) in = p.immutable();
		boolean wants = enters(in);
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
		ServerLevel from = level;
		Vec3 out = pos;
		leave(8);
		level = to.newLevel();
		pos = to.position();
		crossed(from, out);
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

	void die() {
		var random = level.getRandom();
		LivingEntity by = lastBy = body.getKillCredit();
		Component how = body.getCombatTracker().getDeathMessage();
		boolean burnt = body.isInLava();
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
		GlobalPos spot = GlobalPos.of(level.dimension(), BlockPos.containing(pos));
		grave = pos.y < level.getMinY() ? null : spot;
		lost = drops.stream().filter(s -> !s.isEmpty()).map(ItemStack::copy).toList();
		fetching = 0;
		// Nothing comes out of lava again. And where he has died twice he has no business a third time.
		hope = burnt ? 0 : trap != null && trap.dimension() == spot.dimension() && trap.pos().closerThan(spot.pos(), 24) ? 0.35 : 1;
		trap = spot;
		away = crew.wait(this);
		buried = age + away;
		health = 20;
		engaged = 0;
		failed = plan;
		flee = lurking = 0;
		wet = false;
		speak("die");
		crew.died(this, by instanceof Player ? by : null, how);
		level = crew.world();
		pos = crew.home();
		scatter = 5;
		// Is he still around, it goes on right away.
		rush = prey != null && prey.level() == level && prey.position().distanceTo(pos) < 60;
		ready = false;
		replan(true);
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
		tag.putBoolean("rush", rush || opening);
		tag.putString("plan", plan.name());
		tag.putInt("kit", kit);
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
		a.rush = tag.getBooleanOr("rush", false);
		a.plan = Plan.of(tag.getStringOr("plan", ""));
		a.kit = tag.getIntOr("kit", 0);
		a.pack.load(tag.getListOrEmpty("pack"), server.registryAccess());
		var ops = server.registryAccess().createSerializationContext(NbtOps.INSTANCE);
		CompoundTag worn = tag.getCompoundOrEmpty("worn");
		for (EquipmentSlot s : EquipmentSlot.values()) if (worn.contains(s.getName())) ItemStack.CODEC.parse(ops, worn.get(s.getName())).result().ifPresent(i -> a.wears.put(s, i));
		return a;
	}
}
