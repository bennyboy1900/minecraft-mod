package dev.lockout.manhunt;

import dev.lockout.events.Human;
import dev.lockout.events.Puppet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.equipment.trim.ArmorTrim;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * One of many in a battle. He plays with the same items, blocks and hearts as everybody, but thinks in much smaller
 * steps than a {@link Human}: one look at the blocks around him instead of a search for a way. Whoever fights in front
 * of an audience gets the big head for as long as somebody looks.
 */
class Troop implements Star {
	private static final double[] AIM = {0.55, 0.75, 0.9, 0.98}, SLOW = {1.5, 1.2, 1.05, 1}, LOOK = {14, 24, 40, 80};
	private static final int SMELT = 200;

	final War war;
	final int id, team, number, skill;
	final Role role;
	final Pack pack = new Pack();
	private final RandomSource random;
	/** Null while he is gone. */
	LivingEntity body;
	private Puppet me;
	Vec3 pos = Vec3.ZERO;
	int kills, dug, deaths;
	double dealt;
	boolean dead;
	Troop foe;
	int age;
	/** How many enemies are after him, and the how manyth he is of those after his own. */
	int after, turn;
	private Vec3 apart;
	private int regroup, wary;
	private int struck = -99, strafe = 1, eating = -1, draw = -1, tap, guard, stunned, side, cast, sprung = -1, trapped;
	int busy, blink;
	/** How much faster than others he works. */
	double haste = 1;
	ItemStack weapon = ItemStack.EMPTY, pick = ItemStack.EMPTY, axe = ItemStack.EMPTY, shovel = ItemStack.EMPTY, bow = ItemStack.EMPTY, mace = ItemStack.EMPTY;
	int stones, arrows;
	private BlockState stone = Blocks.COBBLESTONE.defaultBlockState();

	// ---- work
	Field.Good good;
	BlockPos at;
	private int since;
	int tries;
	private BlockPos oven;
	private int baked;
	private final java.util.List<ItemStack> inside = new java.util.ArrayList<>();
	private int patience;
	String doing = "wait";

	// ---- legs
	BlockPos breaking;
	private double progress;
	private int crack = -1;
	private BlockPos base;
	private Vec3 mark = Vec3.ZERO;
	private int stuck, dodge;
	private Direction aside;
	private float wish;

	/** Whom he wants to give something, see {@link Crew}. */
	Crew.Errand errand;
	/** How he gets wherever he wants to go. */
	final Paths.Way way = new Paths.Way();
	/** How often he has helped somebody. */
	int favors;

	// ---- the big head
	private Human human;
	private int headed;

	Troop(War war, int id, int team, int number, Role role, int skill) {
		this.war = war;
		this.id = id;
		this.team = team;
		this.number = number;
		this.role = role;
		this.skill = skill;
		random = RandomSource.create(id * 7919L + 13);
		patience = 20 * (new int[]{70, 100, 130, 170}[skill] + random.nextInt(50));
		strafe = random.nextBoolean() ? 1 : -1;
	}

	// ------------------------------------------------------------------ what others see

	@Override
	public int id() {
		return id;
	}

	@Override
	public int team() {
		return team;
	}

	@Override
	public Component name() {
		return Component.translatable("lockout.show.named", Names.of(id), Component.translatable("lockout.show.role." + role.id));
	}

	@Override
	public String face() {
		return "tr_" + role.id + (team == 0 ? "_red" : "_blue");
	}

	@Override
	public String role() {
		return role.id;
	}

	@Override
	public String plan() {
		return war.tactic(team).id;
	}

	@Override
	public String state() {
		return dead || body == null ? "dead" : doing;
	}

	@Override
	public int skill() {
		return skill;
	}

	@Override
	public int kills() {
		return kills;
	}

	@Override
	public int deaths() {
		return deaths;
	}

	@Override
	public LivingEntity body() {
		return dead ? null : body;
	}

	@Override
	public ServerLevel world() {
		return war.field().level;
	}

	@Override
	public Vec3 at() {
		return pos;
	}

	@Override
	public boolean out() {
		return dead;
	}

	@Override
	public List<ItemStack> pockets() {
		return pack.items;
	}

	@Override
	public ItemStack worn(EquipmentSlot slot) {
		return body == null ? ItemStack.EMPTY : body.getItemBySlot(slot);
	}

	@Override
	public Component mark() {
		return foe == null || foe.dead ? null : foe.name();
	}

	@Override
	public void give(ItemStack stack) {
		pack.add(stack);
		sort();
		dress();
	}

	boolean alive() {
		return !dead && body != null && body.isAlive();
	}

	// ------------------------------------------------------------------ coming and going

	void enter(Vec3 at, boolean named) {
		pos = at;
		body = me = Puppet.spawn(world(), at, team == 0 ? -90 : 90, war.face(this), name());
		body.setCustomNameVisible(named);
		me.troop = true;
		for (ItemStack s : role.bag()) pack.add(s);
		sort();
		dress();
		blink = random.nextInt(20);
	}

	void quit() {
		if (human != null) human.quit();
		human = null;
		if (body != null) {
			calm();
			body.discard();
		}
		body = null;
	}

	/** Lives he has left, and the ticks until he is back. */
	int lives, away;

	/** @return true while he is gone. Afterwards he starts again with what everybody has at the beginning */
	boolean waits() {
		if (away > 0 && --away == 0) {
			foe = null;
			good = null;
			at = oven = null;
			base = breaking = null;
			eating = draw = sprung = -1;
			errand = null;
			busy = guard = tap = 0;
			inside.clear();
			pack.items.clear();
			war.equip(this);
			war.join(this);
		}
		return away > 0 || body == null;
	}

	boolean left() {
		return alive() || away > 0;
	}

	void die() {
		dead = lives <= 0;
		doing = "dead";
		pos = body.position();
		if (human != null) human.quit();
		human = null;
		calm();
		if (good != null) war.release(at);
		LivingEntity by = body.getLastHurtByMob() != null ? body.getLastHurtByMob() : body.getKillCredit();
		Troop killer = (Troop) war.owner(by);
		if (killer == null && foe != null && foe.alive() && foe.body.distanceTo(body) < 7) killer = foe;
		if (killer != null && killer.team != team) killer.kills++;
		else killer = null;
		for (EquipmentSlot s : Agent.ARMOR) pack.add(body.getItemBySlot(s).copy());
		pack.add(body.getOffhandItem().copy());
		for (EquipmentSlot s : EquipmentSlot.values()) if (!body.getItemBySlot(s).isEmpty()) body.setItemSlot(s, ItemStack.EMPTY);
		war.fallen(this, killer, body.getCombatTracker().getDeathMessage());
		deaths++;
		if (dead) return;
		lives--;
		away = Math.max(1, war.back());
		body = null;
	}

	/** What he leaves behind, the best of it first. */
	void spill(int most) {
		if (!war.loot()) return;
		pack.items.sort(java.util.Comparator.comparingDouble(s -> -worth(s)));
		for (ItemStack s : pack.items) {
			if (most-- <= 0 || worth(s) < 1) break;
			ItemEntity item = new ItemEntity(world(), pos.x, pos.y + 0.6, pos.z, s.copy(), war.field().flat ? random.nextGaussian() * 0.06 : random.nextGaussian() * 0.1, 0.22, war.field().flat ? 0 : random.nextGaussian() * 0.1);
			item.setPickUpDelay(20);
			world().addFreshEntity(item);
		}
	}

	/** Takes the best of what somebody had, without a mess on the ground. */
	void inherit(Troop from) {
		if (!war.loot()) return;
		int most = 5;
		for (ItemStack s : from.pack.items) if (most > 0 && worth(s) >= 4) {
			pack.add(s.copy());
			most--;
		}
		sort();
		dress();
	}

	String weaponIcon() {
		return net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey((sprung >= 0 && !mace.isEmpty() ? mace : weapon.isEmpty() ? new ItemStack(Items.IRON_SWORD) : weapon).getItem()).getPath();
	}

	static double worth(ItemStack s) {
		if (s.is(Items.MACE) || s.is(Items.HEAVY_CORE) || s.is(Items.TOTEM_OF_UNDYING) || s.is(Items.ENCHANTED_GOLDEN_APPLE)) return 30;
		if (s.is(Items.GOLDEN_APPLE) || s.is(Items.ENDER_PEARL) || s.is(Items.WIND_CHARGE) || s.is(Items.DIAMOND)) return 8 + s.getCount();
		double armor = 0;
		for (EquipmentSlot slot : Agent.ARMOR) armor = Math.max(armor, Pack.armor(s, slot));
		if (armor > 1.5) return 4 + armor;
		if (Human.damage(s) > 4) return Human.damage(s);
		if (s.is(Items.IRON_INGOT) || s.is(Items.TNT) || s.is(Items.SHIELD) || s.is(Items.BOW)) return 3;
		return Pack.meal(s) > 3 ? 1.5 : 0;
	}

	// ------------------------------------------------------------------ pockets

	int has(Item item) {
		return pack.count(item);
	}

	void use(Item item, int n) {
		pack.take(s -> s.is(item), n);
	}

	void sort() {
		weapon = war.fond(team) == null ? ItemStack.EMPTY : pack.first(s -> s.is(war.fond(team)));
		if (weapon.isEmpty()) weapon = pack.best(s -> s.is(Items.MACE) || s.is(Items.TRIDENT) ? 0 : s.is(ItemTags.SWORDS) ? Human.damage(s) + 1.5 + s.getEnchantments().size() : s.is(ItemTags.AXES) ? Human.damage(s) * 0.6 : 0);
		pick = pack.best(s -> s.is(ItemTags.PICKAXES) ? s.getDestroySpeed(Blocks.STONE.defaultBlockState()) : 0);
		axe = pack.best(s -> s.is(ItemTags.AXES) ? s.getDestroySpeed(Blocks.OAK_LOG.defaultBlockState()) : 0);
		shovel = pack.best(s -> s.is(ItemTags.SHOVELS) ? s.getDestroySpeed(Blocks.DIRT.defaultBlockState()) : 0);
		bow = pack.first(s -> s.is(Items.BOW));
		mace = pack.first(s -> s.is(Items.MACE));
		arrows = has(Items.ARROW);
		stones = 0;
		int most = 0;
		for (ItemStack s : pack.items) {
			if (!Agent.builds(s)) continue;
			stones += s.getCount();
			if (s.getCount() > most && s.getItem() instanceof BlockItem b) {
				most = s.getCount();
				stone = b.getBlock().defaultBlockState();
			}
		}
	}

	/** Better things on, and everybody can see which side he is on. */
	void dress() {
		if (body == null) return;
		for (EquipmentSlot slot : Agent.ARMOR) {
			ItemStack better = pack.best(s -> Pack.armor(s, slot));
			if (better.isEmpty() || Pack.armor(better, slot) <= Pack.armor(body.getItemBySlot(slot), slot) + 0.05) continue;
			ItemStack old = body.getItemBySlot(slot).copy();
			pack.remove(better);
			ArmorTrim trim = war.trim(team);
			if (trim != null) better.set(net.minecraft.core.component.DataComponents.TRIM, trim);
			body.setItemSlot(slot, better);
			if (!old.isEmpty()) pack.add(old);
		}
		ItemStack off = body.getOffhandItem();
		if (off.isEmpty() || off.is(Items.SHIELD) && has(Items.TOTEM_OF_UNDYING) > 0) {
			ItemStack better = pack.first(s -> s.is(Items.TOTEM_OF_UNDYING));
			if (better.isEmpty()) better = pack.first(s -> s.is(Items.SHIELD));
			if (better.isEmpty()) return;
			pack.remove(better);
			ItemStack old = off.copy();
			body.setItemSlot(EquipmentSlot.OFFHAND, better);
			if (!old.isEmpty()) pack.add(old);
		}
	}

	void hold(ItemStack s) {
		if (body.getMainHandItem().getItem() != s.getItem()) body.setItemSlot(EquipmentSlot.MAINHAND, s.isEmpty() ? ItemStack.EMPTY : s.copyWithCount(1));
	}

	// ------------------------------------------------------------------ one tick

	void tick() {
		if (dead || waits()) return;
		age++;
		if (body.isDeadOrDying() || body.isRemoved()) {
			die();
			return;
		}
		pos = body.position();
		if (pos.y < war.field().low - 4) {
			body.hurtServer(world(), body.damageSources().fellOutOfWorld(), 1000);
			return;
		}
		body.setYHeadRot(body.getYRot());
		body.zza = body.xxa = 0;
		body.setJumping(false);
		if (war.held(this)) {
			doing = "held";
			return;
		}
		if ((age + blink) % 10 == 0) foe = war.choose(this, war.nearest(this, sight()));
		if ((age + blink) % 4 == 0) apart = war.open() && war.clever[team] && !war.field().flat ? war.room(this) : null;
		if ((age + blink) % 40 == 0) {
			sort();
			dress();
			gather();
		}
		if (body.getHealth() < body.getMaxHealth() && war.healing() > 0 && age % war.healing() == 0) body.heal(1);
		boolean fights = war.open() && foe != null && foe.alive();
		// Nobody has to stand in the middle of a giant to hit it.
		double far = fights ? Math.max(0.5, foe.pos.distanceTo(pos) - Math.max(0, foe.body.getBbWidth() / 2 - 0.3)) : 1e9;
		if ((age + blink) % 4 == 0) swarm(fights);
		if (gasp()) return;
		if (big(fights, far)) return;
		if (tap > 0) tap--;
		if (dodge > 0) dodge--;
		if (guard > 0 && --guard == 0) body.stopUsingItem();
		if (danger()) return;
		if (sprung >= 0) {
			smash();
			return;
		}
		if (crowd != null && fights && kite()) return;
		if (eating >= 0) {
			eat(far);
			return;
		}
		if (draw >= 0) {
			shoot(far);
			return;
		}
		if (busy > 0) {
			busy--;
			if (busy % 6 == 0) swing();
			return;
		}
		if (swat(far)) return;
		if (war.directs(this, fights, far)) return;
		if (war.crew.helps(this, fights, far)) return;
		if (fights && falls(far)) return;
		if (fights && (far < 26 || ready()) && fight(far)) return;
		if (age % 5 == blink % 5 && craft()) return;
		if (role == Role.TRAPPER && trap()) return;
		if (!ready() && work()) return;
		march();
	}

	private double sight() {
		return war.open() ? Math.max(LOOK[skill], ready() ? 36 : 14) : 0;
	}

	/** Has what he wanted, or no patience left. */
	boolean ready() {
		if (!war.open()) return false;
		if (war.time() > patience * war.tactic(team).greed) return true;
		int want = Math.max(role.wants, skill > 2 ? 2 : 1);
		if (war.tactic(team) == War.Tactic.STORM) want = Math.min(want, 1);
		return grade() >= want && has(Items.RAW_IRON) == 0 && inside.isEmpty();
	}

	/** 0 stone, 1 iron, 2 diamonds. */
	int grade() {
		double chest = Pack.armor(body.getItemBySlot(EquipmentSlot.CHEST), EquipmentSlot.CHEST), legs = Pack.armor(body.getItemBySlot(EquipmentSlot.LEGS), EquipmentSlot.LEGS), blade = Human.damage(weapon);
		return chest >= 8 && blade >= 6 ? 2 : chest >= 5 && legs >= 4 && blade >= 5 ? 1 : 0;
	}

	/** Somebody watches this fight from close up, so he gives everything he has. */
	private boolean big(boolean fights, double far) {
		boolean wants = fights && crowd == null && far < 13 && sprung < 0 && eating < 0 && draw < 0 && war.stage(this) && role != Role.MEDIC && !(!mace.isEmpty() && (role == Role.WRECKER || has(Items.WIND_CHARGE) > 0));
		if (human == null) {
			if (!wants || war.heads() <= 0) return false;
			calm();
			human = new Human(me, war.hands(this), random);
			human.level(skill, role == Role.NINJA ? 0.8 : 1);
			human.purse = purse;
			human.vines = false;
			human.limit = (victim, amount) -> {
				dealt += amount;
				return amount;
			};
			headed = age;
			war.head(1);
		} else if (!fights || far > 18 || !war.stage(this) && age - headed > 60 || crowd != null && age - headed > 20) {
			human.quit();
			human = null;
			war.head(-1);
			body.setShiftKeyDown(false);
			body.stopUsingItem();
			return false;
		}
		if (age % 10 == 0 || human.weapon.isEmpty()) load();
		human.target = foe.body;
		doing = "fight";
		human.tick();
		return true;
	}

	private void load() {
		human.weapon = weapon;
		human.pickaxe = pick;
		human.axe = axe;
		human.shovel = shovel;
		human.bow = bow;
		human.arrows = arrows;
		human.pearls = has(Items.ENDER_PEARL);
		human.bucket = has(Items.WATER_BUCKET) > 0;
		human.lava = has(Items.LAVA_BUCKET) > 0;
		human.flintstone = skill > 1 ? pack.first(s -> s.is(Items.FLINT_AND_STEEL)) : ItemStack.EMPTY;
		human.flint = !human.flintstone.isEmpty();
		human.blocks = stones;
		human.material = stone;
		human.food.clear();
		for (ItemStack s : pack.items) if (Pack.meal(s) > 0) human.food.add(s.copy());
	}

	private final Human.Purse purse = new Human.Purse() {
		@Override
		public void use(Item item, int amount) {
			if (amount < 0) pack.add(new ItemStack(item, -amount));
			else pack.take(s -> s.is(item), amount);
			sort();
		}

		@Override
		public void wear(ItemStack tool, int amount) {
			wearOut(tool, amount);
		}

		@Override
		public ItemStack first(java.util.function.Predicate<ItemStack> what) {
			return pack.first(what);
		}
	};

	private void wearOut(ItemStack tool, int amount) {
		if (tool.isEmpty() || !tool.isDamageableItem()) return;
		tool.setDamageValue(tool.getDamageValue() + amount);
		if (tool.getDamageValue() < tool.getMaxDamage()) return;
		pack.remove(tool);
		sound(SoundEvents.ITEM_BREAK.value(), 0.7F, 1);
		sort();
	}

	/** Fire, water over the head, lava: first things first. */
	private boolean danger() {
		if (body.isInLava()) {
			doing = "burns";
			body.setJumping(true);
			Vec3 to = war.field().home(team).subtract(pos);
			press(yaw(age % 60 < 40 ? to : to.scale(-1)), 1, 0, true);
			if (stones > 0 && age % 4 == 0) put(body.blockPosition().below(), false);
			return true;
		}
		if (body.isOnFire() && has(Items.WATER_BUCKET) > 0 && body.onGround() && age % 10 == 0 && !world().dimension().equals(net.minecraft.world.level.Level.NETHER)) {
			body.clearFire();
			swing();
			sound(SoundEvents.BUCKET_EMPTY, 0.8F, 1);
			world().sendParticles(ParticleTypes.SPLASH, pos.x, pos.y + 0.3, pos.z, 16, 0.3, 0.2, 0.3, 0.1);
		}
		return false;
	}

	// ------------------------------------------------------------------ hands

	void swing() {
		body.swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, true);
	}

	void sound(net.minecraft.sounds.SoundEvent sound, float volume, float pitch) {
		world().playSound(null, pos.x, pos.y, pos.z, sound, SoundSource.PLAYERS, volume, pitch);
	}

	void calm() {
		if (breaking != null && crack >= 0) world().destroyBlockProgress(body.getId(), breaking, -1);
		breaking = null;
		progress = 0;
		crack = -1;
	}

	private ItemStack tool(BlockState s) {
		ItemStack best = ItemStack.EMPTY;
		float speed = 1;
		for (ItemStack t : new ItemStack[]{pick, axe, shovel, weapon}) {
			if (t.isEmpty() || t.getDestroySpeed(s) <= speed) continue;
			speed = t.getDestroySpeed(s);
			best = t;
		}
		return best;
	}

	/** Hits a block until it is gone. @return true when it is, or when it never will be */
	boolean mine(BlockPos p) {
		if (war.fixed(p)) {
			calm();
			return true;
		}
		BlockState s = world().getBlockState(p);
		if (s.isAir() || s.canBeReplaced() && s.getFluidState().isEmpty() && !s.is(Blocks.COBWEB)) {
			calm();
			return true;
		}
		float hard = s.getDestroySpeed(world(), p);
		if (hard < 0) {
			calm();
			return true;
		}
		if (!p.equals(breaking)) {
			calm();
			breaking = p.immutable();
		}
		look(Vec3.atCenterOf(p));
		ItemStack t = tool(s);
		hold(t);
		boolean right = !s.requiresCorrectToolForDrops() || t.isCorrectToolForDrops(s);
		progress += hard == 0 ? 1 : Math.max(1, t.getDestroySpeed(s)) / (hard * (right ? 30 : 100)) / SLOW[skill] * haste;
		if (age % 5 == 0) swing();
		if (war.loud() && age % 4 == 0) s.getSounds(world()).hitSound().ifPresent(h -> world().playSound(null, p, h.value(), SoundSource.BLOCKS, 0.3F, 0.5F));
		int now = Math.min(9, (int) (progress * 10));
		if (now != crack && war.loud()) world().destroyBlockProgress(body.getId(), p, crack = now);
		if (progress < 1) return false;
		calm();
		List<ItemStack> drops = right ? Block.getDrops(s, world(), p, world().getBlockEntity(p), body, t) : List.of();
		if (world().getBlockEntity(p) instanceof Container c) for (int i = 0; i < c.getContainerSize(); i++) if (!c.getItem(i).isEmpty()) pack.add(c.getItem(i).copy());
		world().destroyBlock(p, false, body);
		boolean ore = Field.worth(s) != null;
		for (ItemStack d : drops) {
			if (ore) d.setCount(Math.min(d.getMaxStackSize(), d.getCount() * war.field().rich));
			pack.add(d);
		}
		if (!t.isEmpty()) wearOut(t, 1);
		dug++;
		war.taken(p);
		if (pack.items.size() > 30) pack.items.removeIf(i -> worth(i) < 1 && !Agent.builds(i) && !i.isDamageableItem() && !raw(i));
		sort();
		return true;
	}

	static boolean raw(ItemStack s) {
		return s.is(ItemTags.LOGS) || s.is(ItemTags.PLANKS) || s.is(Items.STICK) || s.is(Items.RAW_IRON) || s.is(Items.RAW_GOLD) || s.is(Items.IRON_INGOT) || s.is(Items.GOLD_INGOT) || s.is(Items.GOLD_NUGGET) || s.is(Items.DIAMOND) || s.is(Items.COAL) || s.is(Items.LAPIS_LAZULI) || s.is(Items.BREEZE_ROD) || s.is(Items.STRING)
				|| s.is(Items.APPLE) || s.is(Items.POINTED_DRIPSTONE) || s.is(Items.STONE_PRESSURE_PLATE) || s.is(Items.COBWEB) || s.is(Items.ARROW) || s.is(Items.BUCKET) || Pack.meal(s) > 0;
	}

	/** One block out of his pocket. */
	boolean put(BlockPos p, boolean careful) {
		if (stones <= 0 || !world().getBlockState(p).canBeReplaced()) return false;
		if (careful && !world().getEntitiesOfClass(LivingEntity.class, new net.minecraft.world.phys.AABB(p), e -> e.isAlive()).isEmpty()) return false;
		stones--;
		pack.take(s -> s.is(stone.getBlock().asItem()), 1);
		world().setBlock(p, stone, 3);
		stone.getSounds(world()).placeSound().ifPresent(h -> world().playSound(null, p, h.value(), SoundSource.BLOCKS, 0.8F, 0.8F));
		swing();
		if (pack.count(stone.getBlock().asItem()) == 0) sort();
		return true;
	}

	// ------------------------------------------------------------------ legs

	private boolean gasping;

	/** Out of breath, so up to the air, also from below a bridge, where up alone leads nowhere. */
	private boolean gasp() {
		if (!body.isUnderWater()) return gasping = false;
		if (body.getAirSupply() < 150) gasping = true;
		if (!gasping) return false;
		doing = "gasp";
		body.setJumping(true);
		BlockPos c = BlockPos.containing(body.getEyePosition()), best = null;
		double least = 1e9;
		for (int dx = -7; dx <= 7; dx++) for (int dz = -7; dz <= 7; dz++) {
			double d = dx * dx + dz * dz;
			if (d >= least) continue;
			BlockPos p = c.offset(dx, 0, dz);
			int k = 0;
			while (k < 14 && world().getFluidState(p.above(k)).is(FluidTags.WATER) && !solid(p.above(k))) k++;
			if (k == 0 || solid(p.above(k)) || !world().getFluidState(p.above(k)).isEmpty()) continue;
			least = d;
			best = p;
		}
		if (best != null && least > 0) press(yaw(Vec3.atCenterOf(best).subtract(pos)), 1, 0, true);
		return true;
	}

	static float yaw(Vec3 d) {
		return (float) Math.toDegrees(Math.atan2(-d.x, d.z));
	}

	void look(Vec3 to) {
		Vec3 d = to.subtract(body.getEyePosition());
		wish = yaw(d);
		body.setYRot(Mth.approachDegrees(body.getYRot(), wish, 45));
		body.setYHeadRot(body.getYRot());
		body.setXRot((float) Math.toDegrees(-Math.atan2(d.y, d.horizontalDistance())));
	}

	void press(float yaw, float forward, float left, boolean run) {
		body.setYRot(Mth.approachDegrees(body.getYRot(), yaw, 50));
		body.setYHeadRot(body.getYRot());
		if (run != body.isSprinting()) body.setSprinting(run);
		body.setSpeed((float) body.getAttributeValue(Attributes.MOVEMENT_SPEED));
		body.zza = forward * 0.98F;
		body.xxa = left * 0.98F;
	}

	boolean solid(BlockPos p) {
		BlockState s = world().getBlockState(p);
		return !s.isAir() && (!s.getCollisionShape(world(), p).isEmpty() || s.is(Blocks.COBWEB) || s.is(Blocks.POWDER_SNOW));
	}

	boolean hot(BlockPos p) {
		return world().getFluidState(p).is(FluidTags.LAVA) || world().getBlockState(p).is(BlockTags.FIRE);
	}

	/** One tick on the way there, whatever is in between. @return true when he is there */
	boolean go(Vec3 to, double near) {
		Vec3 d = to.subtract(pos);
		double h = d.horizontalDistance();
		if (h < near && Math.abs(d.y) < Math.max(1.2, near)) return true;
		Vec3 via = war.via(this, to);
		if (via != null) {
			d = via.subtract(pos);
			h = d.horizontalDistance();
		}
		if (breaking != null) {
			if (Vec3.atCenterOf(breaking).distanceTo(body.getEyePosition()) < 5) {
				mine(breaking);
				return false;
			}
			calm();
		}
		if (age % 30 == blink) {
			boolean moved = pos.distanceTo(mark) > 0.8;
			mark = pos;
			stuck = moved ? 0 : stuck + 1;
			if (stuck > 1) {
				dodge = 14 + random.nextInt(20);
				aside = war.field().flat ? null : Direction.from2DDataValue(random.nextInt(4));
				side++;
				base = null;
			}
		}
		BlockPos c = BlockPos.containing(pos.x, pos.y + 0.1, pos.z);
		if (body.isInWater()) {
			body.setJumping(d.y > -1.5 || body.isUnderWater() && body.getAirSupply() < 100);
			press(yaw(d), 1, 0, true);
			if (body.horizontalCollision) {
				BlockPos front = c.relative(Direction.fromYRot(yaw(d)));
				if (solid(front.above()) && solid(front)) mine(front.above());
				else body.setJumping(true);
			}
			return false;
		}
		// A leap or a drop is on its way already.
		if (base != null) {
			body.setJumping(body.onGround());
			steady(base);
			if (pos.y >= base.getY() + 1.0) {
				if (put(base, false)) base = null;
				else if (stones <= 0) base = null;
			}
			if (body.onGround() && pos.y < base0()) base = null;
			return false;
		}
		if (h < 0.75 && via == null) {
			if (d.y > 1) up(c);
			else if (d.y < -0.9) down(c);
			else return true;
			return false;
		}
		Direction dir = Math.abs(d.x) > Math.abs(d.z) || war.field().flat ? d.x > 0 ? Direction.EAST : Direction.WEST : d.z > 0 ? Direction.SOUTH : Direction.NORTH;
		if (dodge > 0) {
			if (aside != null) dir = aside;
			else if (side % 2 == 1) dir = dir.getOpposite();
		}
		boolean rise = d.y > 1.5 && d.y > h * 0.8, sink = d.y < -1.5 && -d.y > h * 0.8;
		BlockPos n = c.relative(dir);
		// On open ground straight at it, along a wall in rows of blocks.
		boolean plain = dodge == 0 && !solid(n) && solid(n.below());
		Vec3 way = d.multiply(1, 0, 1).normalize();
		if (plain && apart != null && apart.dot(way) > -2) way = way.add(apart.scale(Math.min(0.7, 0.55 / Math.max(0.1, apart.length()))));
		float straight = !plain ? yaw(Vec3.atBottomCenterOf(n).subtract(pos)) : yaw(way);
		if (!body.onGround()) {
			press(straight, 1, 0, true);
			return false;
		}
		if (hot(n) || hot(n.below()) || hot(n.above())) {
			if (stones > 0) {
				put(hot(n.below()) ? n.below() : n, false);
				if (hot(n)) return false;
			} else {
				dodge = 25;
				aside = war.field().flat ? null : dir.getClockWise();
				side++;
				if (war.field().flat) up(c);
				return false;
			}
		}
		if (war.fears(this, n.below())) {
			// He knows that spot. Over it.
			body.setJumping(true);
			press(straight, 1, 0, true);
			return false;
		}
		if (!solid(n) && !solid(n.above())) {
			if (solid(n.below())) {
				if (sink && middle(c)) {
					if (!deadly(n.below())) mine(n.below());
					else press(straight, 1, 0, true);
				} else press(straight, 1, 0, true);
				return false;
			}
			int deep = 1;
			while (deep < 24 && !solid(n.below(deep + 1)) && world().getFluidState(n.below(deep + 1)).isEmpty()) deep++;
			boolean lava = hot(n.below(deep + 1)), water = !lava && !world().getFluidState(n.below(deep + 1)).isEmpty();
			int most = d.y < -2 ? body.getHealth() > 12 ? 7 : 4 : 3;
			if (!lava && (water || deep <= most || has(Items.WATER_BUCKET) > 0 && skill > 1 && d.y < -5)) {
				if (deep > 5 && !water) me.caught = true;
				press(straight, 1, 0, true);
				return false;
			}
			// A hole. Something goes in there, or he climbs down.
			if (d.y < -3 && !lava && stones > 0 && deep < 24 && sink) {
				down(c);
				return false;
			}
			if (stones > 0) {
				if (Math.abs(Vec3.atCenterOf(n).subtract(pos).horizontalDistance()) > 1.15) {
					body.setShiftKeyDown(false);
					press(straight, 0.5F, 0, false);
				} else put(n.below(), false);
				return false;
			}
			if (solid(c.below()) && !deadly(c.below())) mine(c.below());
			else dodge = 20;
			return false;
		}
		if (solid(n) && !solid(n.above()) && !solid(n.above(2)) && !solid(c.above(2))) {
			body.setJumping(true);
			press(straight, 1, 0, true);
			return false;
		}
		// Not through here. Around it, as long as there is a sky above and room beside it.
		if (!war.field().flat && !rise && !sink && dodge == 0 && !solid(c.above(3)) && random.nextInt(3) > 0) {
			Direction turn = side % 2 == 0 ? dir.getClockWise() : dir.getCounterClockWise();
			BlockPos beside = c.relative(turn);
			if (!solid(beside) && !solid(beside.above()) && solid(beside.below())) {
				aside = turn;
				dodge = 9 + random.nextInt(8);
				return false;
			}
		}
		BlockPos wall = rise || solid(n) && !solid(n.above()) ? solid(c.above(2)) ? c.above(2) : solid(n.above(2)) ? n.above(2) : n.above() : solid(n.above()) ? n.above() : n;
		if (!solid(wall)) wall = solid(n.above()) ? n.above() : n;
		if (world().getBlockState(wall).getDestroySpeed(world(), wall) < 0 || war.fixed(wall)) {
			dodge = 30;
			side++;
			aside = war.field().flat ? null : dir.getClockWise();
			if (war.field().flat && !solid(c.above(2))) up(c);
			return false;
		}
		mine(wall);
		return false;
	}

	private double base0() {
		return base == null ? 0 : base.getY() - 0.5;
	}

	private boolean middle(BlockPos c) {
		return Vec3.atBottomCenterOf(c).subtract(pos).horizontalDistance() < 0.35 || steady(c);
	}

	private boolean steady(BlockPos c) {
		Vec3 off = Vec3.atBottomCenterOf(c).subtract(pos).multiply(1, 0, 1);
		if (off.length() > 0.2) press(yaw(off), 0.4F, 0, false);
		return false;
	}

	/** Whether there is something bad under that block. */
	private boolean deadly(BlockPos p) {
		for (int i = 1; i < 9; i++) {
			BlockPos b = p.below(i);
			if (hot(b)) return true;
			if (solid(b)) return i > 6 || world().getBlockState(b).is(Blocks.POINTED_DRIPSTONE);
			if (!world().getFluidState(b).isEmpty()) return false;
		}
		return true;
	}

	private void up(BlockPos c) {
		if (solid(c.above(2))) {
			mine(c.above(2));
			return;
		}
		if (stones > 0) {
			steady(c);
			if (Vec3.atBottomCenterOf(c).subtract(pos).horizontalDistance() < 0.4 && body.onGround()) {
				base = c;
				body.setJumping(true);
			}
			return;
		}
		for (Direction s : Direction.Plane.HORIZONTAL) for (int y = 1; y >= 0; y--) {
			BlockPos p = c.relative(s).above(y);
			if (!solid(p) || world().getBlockState(p).getDestroySpeed(world(), p) < 0 || war.fixed(p)) continue;
			mine(p);
			return;
		}
		if (solid(c.below()) && !deadly(c.below())) mine(c.below());
		else at = null;
	}

	private void down(BlockPos c) {
		if (!solid(c.below())) {
			steady(c);
			return;
		}
		if (deadly(c.below())) {
			dodge = 20;
			side++;
			aside = war.field().flat ? null : Direction.from2DDataValue(random.nextInt(4));
			if (war.field().flat || random.nextInt(3) == 0) at = null;
			return;
		}
		if (middle(c)) mine(c.below());
	}

	// ------------------------------------------------------------------ work

	/** What he still wants, the most urgent first. */
	private Field.Good wants() {
		Field.Good told = war.wish(this);
		if (told != null) return told;
		int logs = pack.count(s -> s.is(ItemTags.LOGS)) * 4 + pack.count(s -> s.is(ItemTags.PLANKS));
		if (pick.isEmpty() && logs + has(Items.STICK) / 2 < 6) return Field.Good.WOOD;
		if (logs < 3 && has(Items.STICK) < 4) return Field.Good.WOOD;
		int iron = has(Items.RAW_IRON) + has(Items.IRON_INGOT);
		boolean stoneTool = pick.isCorrectToolForDrops(Blocks.IRON_ORE.defaultBlockState()), ironTool = pick.isCorrectToolForDrops(Blocks.DIAMOND_ORE.defaultBlockState());
		// The one with the mace needs what is in the middle.
		if (!stoneTool) return null;
		int bare = 0;
		for (EquipmentSlot s : Agent.ARMOR) if (Pack.armor(body.getItemBySlot(s), s) < 1.9) bare++;
		boolean lucky = random.nextInt(4) == 0;
		if (role == Role.WRECKER && mace.isEmpty() && has(Items.HEAVY_CORE) == 0 && iron > 7 || lucky && skill > 0) if (war.any(this, Field.Good.CHEST)) return Field.Good.CHEST;
		if (iron > 5 && has(Items.COAL) == 0 && logs < 6) return Field.Good.COAL;
		if (bare > 0 && iron < bare * 6 + 3) return Field.Good.IRON;
		if (ironTool && has(Items.DIAMOND) < 24 && grade() < 2 && war.any(this, Field.Good.DIAMOND)) return Field.Good.DIAMOND;
		if (ironTool && skill > 0 && has(Items.LAPIS_LAZULI) < 6 && war.any(this, Field.Good.LAPIS)) return Field.Good.LAPIS;
		if (has(Items.LAPIS_LAZULI) >= 3 && plain() != null && war.any(this, Field.Good.TABLE)) return Field.Good.TABLE;
		if (ironTool && has(Items.APPLE) > 0 && has(Items.GOLD_INGOT) + has(Items.RAW_GOLD) < 8 && war.any(this, Field.Good.GOLD)) return Field.Good.GOLD;
		if (war.any(this, Field.Good.CHEST)) return Field.Good.CHEST;
		return Field.Good.IRON;
	}

	/** Something on him without a spell. */
	private ItemStack plain() {
		for (EquipmentSlot s : Agent.ARMOR) if (Pack.armor(body.getItemBySlot(s), s) > 1.9 && !body.getItemBySlot(s).isEnchanted()) return body.getItemBySlot(s);
		if (!mace.isEmpty() && !mace.isEnchanted()) return mace;
		return !weapon.isEmpty() && Human.damage(weapon) >= 5 && !weapon.isEnchanted() ? weapon : null;
	}

	/** @return false when there is nothing to do any more */
	boolean work() {
		if (oven != null && age > baked) {
			// Dinner is ready.
			doing = "oven";
			if (pos.distanceTo(Vec3.atCenterOf(oven)) < 4 || go(Vec3.atBottomCenterOf(oven), 2.5) || age - baked > 500) {
				inside.forEach(pack::add);
				inside.clear();
				if (world().getBlockState(oven).is(Blocks.FURNACE)) world().destroyBlock(oven, false);
				pack.add(new ItemStack(Items.FURNACE));
				oven = null;
				swing();
				sort();
			}
			return true;
		}
		if (at == null) {
			good = wants();
			if (good == null) {
				// Only stone is missing, and that is everywhere.
				doing = "stone";
				quarry();
				return true;
			}
			at = war.claim(this, good, pos, new double[]{34, 60, 110, 300}[skill] * (1 + tries * 0.7));
			since = age;
			if (at == null) {
				tries++;
				doing = "search";
				if (tries > 4 && war.open()) patience = 0;
				roam();
				return true;
			}
			tries = 0;
		}
		doing = good.name().toLowerCase(java.util.Locale.ROOT);
		double far = Vec3.atCenterOf(at).distanceTo(body.getEyePosition());
		boolean gone = good != Field.Good.TABLE && good != Field.Good.CHEST ? Field.worth(world().getBlockState(at)) != good : good == Field.Good.CHEST && !(world().getBlockEntity(at) instanceof Container);
		if (gone || age - since > 20 * 45) {
			if (gone) war.taken(at);
			else war.release(at);
			at = null;
			return true;
		}
		if (far < 3.6 && body.onGround() && clear(at)) {
			if (good == Field.Good.CHEST) {
				loot();
			} else if (good == Field.Good.TABLE) enchant();
			else if (mine(at)) at = null;
			return true;
		}
		if (go(Vec3.atBottomCenterOf(at), 0.4)) {
			if (good == Field.Good.CHEST || good == Field.Good.TABLE) {
				if (good == Field.Good.CHEST) loot();
				else enchant();
			} else if (mine(at)) at = null;
		}
		return true;
	}

	/** Nothing in between, or only what he would dig away anyhow. */
	boolean clear(BlockPos p) {
		var hit = world().clip(new net.minecraft.world.level.ClipContext(body.getEyePosition(), Vec3.atCenterOf(p), net.minecraft.world.level.ClipContext.Block.OUTLINE, net.minecraft.world.level.ClipContext.Fluid.NONE, body));
		return hit.getType() == net.minecraft.world.phys.HitResult.Type.MISS || hit.getBlockPos().equals(p) || breaking != null && breaking.equals(p);
	}

	private void quarry() {
		BlockPos c = body.blockPosition();
		if (breaking != null) {
			mine(breaking);
			return;
		}
		for (Direction d : war.field().flat ? new Direction[]{Direction.EAST, Direction.WEST} : new Direction[]{Direction.EAST, Direction.SOUTH, Direction.WEST, Direction.NORTH}) for (int y = 1; y >= 0; y--) {
			BlockPos p = c.relative(d).above(y);
			if (world().getBlockState(p).is(BlockTags.BASE_STONE_OVERWORLD) || world().getBlockState(p).is(Blocks.BLACKSTONE) || world().getBlockState(p).is(Blocks.COBBLESTONE) || world().getBlockState(p).is(Blocks.STONE) || world().getBlockState(p).is(Blocks.DEEPSLATE)) {
				mine(p);
				return;
			}
		}
		if (body.onGround()) {
			if (deadly(c.below())) roam();
			else if (middle(c)) mine(c.below());
		}
	}

	private Vec3 stroll = Vec3.ZERO;

	private void roam() {
		if (age % 160 == blink || stroll == Vec3.ZERO || pos.distanceTo(stroll) < 3) {
			Vec3 home = war.field().home(team);
			stroll = war.field().ground((int) (home.x - war.field().mid.getX()) + random.nextInt(41) - 20, (int) (home.z - war.field().mid.getZ()) + random.nextInt(41) - 20);
		}
		go(stroll, 2);
	}

	private void loot() {
		swing();
		busy = 10;
		if (world().getBlockEntity(at) instanceof Container c) {
			boolean any = false;
			for (int i = 0; i < c.getContainerSize(); i++) {
				ItemStack s = c.getItem(i);
				if (s.isEmpty()) continue;
				any = true;
				ItemStack rest = pack.add(s);
				c.setItem(i, rest);
			}
			world().playSound(null, at, any ? SoundEvents.CHEST_OPEN : SoundEvents.CHEST_CLOSE, SoundSource.BLOCKS, 0.6F, 1);
		}
		war.taken(at);
		at = null;
		sort();
		dress();
	}

	private void enchant() {
		look(Vec3.atCenterOf(at));
		ItemStack s = plain();
		if (s != null && has(Items.LAPIS_LAZULI) >= 3) {
			use(Items.LAPIS_LAZULI, 3);
			war.spell(s, skill, random);
			world().playSound(null, at, SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.BLOCKS, 1, 1);
			world().sendParticles(ParticleTypes.ENCHANT, pos.x, pos.y + 1, pos.z, 30, 0.4, 0.6, 0.4, 0.4);
			swing();
			busy = 25;
			sort();
		}
		war.release(at);
		at = null;
	}

	private boolean pays(Object... cost) {
		for (int i = 0; i < cost.length; i += 2) if (has((Item) cost[i]) < (Integer) cost[i + 1]) return false;
		return true;
	}

	private boolean make(Item what, int many, Object... cost) {
		if (!pays(cost)) return false;
		for (int i = 0; i < cost.length; i += 2) use((Item) cost[i], (Integer) cost[i + 1]);
		pack.add(new ItemStack(what, many));
		busy = 12;
		sound(SoundEvents.UI_STONECUTTER_TAKE_RESULT, 0.4F, 1.2F);
		sort();
		dress();
		return true;
	}

	private boolean lacks(EquipmentSlot slot, double than) {
		return Pack.armor(body.getItemBySlot(slot), slot) < than;
	}

	/** Turns what he has into what he needs, one thing at a time. */
	private boolean craft() {
		int planks = pack.count(s -> s.is(ItemTags.PLANKS));
		if (planks < 4) {
			ItemStack log = pack.first(s -> s.is(ItemTags.LOGS));
			if (!log.isEmpty()) {
				pack.take(s -> s.is(ItemTags.LOGS), 1);
				pack.add(new ItemStack(Items.OAK_PLANKS, 4));
				return false;
			}
		}
		int sticks = has(Items.STICK);
		if (sticks < 2 && planks >= 2) {
			pack.take(s -> s.is(ItemTags.PLANKS), 2);
			pack.add(new ItemStack(Items.STICK, 4));
			return false;
		}
		int iron = has(Items.IRON_INGOT), gems = has(Items.DIAMOND);
		if (sticks >= 2) {
			if (pick.isEmpty() && planks >= 3) {
				pack.take(s -> s.is(ItemTags.PLANKS), 3);
				return make(Items.WOODEN_PICKAXE, 1, Items.STICK, 2);
			}
			if (!pick.isEmpty() && !pick.isCorrectToolForDrops(Blocks.IRON_ORE.defaultBlockState()) && has(Items.COBBLESTONE) + has(Items.COBBLED_DEEPSLATE) + has(Items.BLACKSTONE) >= 3) {
				pack.take(s -> s.is(Items.COBBLESTONE) || s.is(Items.COBBLED_DEEPSLATE) || s.is(Items.BLACKSTONE), 3);
				return make(Items.STONE_PICKAXE, 1, Items.STICK, 2);
			}
			if (weapon.isEmpty() || Human.damage(weapon) < 4) if (has(Items.COBBLESTONE) + has(Items.COBBLED_DEEPSLATE) + has(Items.BLACKSTONE) >= 4) {
				pack.take(s -> s.is(Items.COBBLESTONE) || s.is(Items.COBBLED_DEEPSLATE) || s.is(Items.BLACKSTONE), 2);
				return make(Items.STONE_SWORD, 1, Items.STICK, 1);
			}
			if (!pick.isEmpty() && !pick.isCorrectToolForDrops(Blocks.DIAMOND_ORE.defaultBlockState()) && make(Items.IRON_PICKAXE, 1, Items.IRON_INGOT, 3, Items.STICK, 2)) return true;
		}
		if (!mace.isEmpty() || !make(Items.MACE, 1, Items.HEAVY_CORE, 1, Items.BREEZE_ROD, 1)) {
			if (has(Items.WIND_CHARGE) < 8 && has(Items.BREEZE_ROD) > (mace.isEmpty() && has(Items.HEAVY_CORE) > 0 ? 1 : 0) && make(Items.WIND_CHARGE, 4, Items.BREEZE_ROD, 1)) return true;
		} else return true;
		if (make(Items.GOLDEN_APPLE, 1, Items.GOLD_INGOT, 8, Items.APPLE, 1)) return true;
		if (gems >= 2 && Human.damage(weapon) < 6 && make(Items.DIAMOND_SWORD, 1, Items.DIAMOND, 2, Items.STICK, 1)) return true;
		if (gems >= 8 && lacks(EquipmentSlot.CHEST, 8.5) && make(Items.DIAMOND_CHESTPLATE, 1, Items.DIAMOND, 8)) return true;
		if (gems >= 7 && !lacks(EquipmentSlot.CHEST, 8.5) && lacks(EquipmentSlot.LEGS, 7) && make(Items.DIAMOND_LEGGINGS, 1, Items.DIAMOND, 7)) return true;
		if (gems >= 5 && !lacks(EquipmentSlot.LEGS, 7) && lacks(EquipmentSlot.HEAD, 4) && make(Items.DIAMOND_HELMET, 1, Items.DIAMOND, 5)) return true;
		if (gems >= 4 && !lacks(EquipmentSlot.HEAD, 4) && lacks(EquipmentSlot.FEET, 4) && make(Items.DIAMOND_BOOTS, 1, Items.DIAMOND, 4)) return true;
		if (iron > 0 && !pick.isEmpty() && pick.isCorrectToolForDrops(Blocks.DIAMOND_ORE.defaultBlockState())) {
			if (Human.damage(weapon) < 5 && make(Items.IRON_SWORD, 1, Items.IRON_INGOT, 2, Items.STICK, 1)) return true;
			if (lacks(EquipmentSlot.CHEST, 5) && make(Items.IRON_CHESTPLATE, 1, Items.IRON_INGOT, 8)) return true;
			if (body.getOffhandItem().isEmpty() && planks >= 6 && iron >= 1) {
				pack.take(s -> s.is(ItemTags.PLANKS), 6);
				return make(Items.SHIELD, 1, Items.IRON_INGOT, 1);
			}
			if (!lacks(EquipmentSlot.CHEST, 5)) {
				if (lacks(EquipmentSlot.LEGS, 4) && make(Items.IRON_LEGGINGS, 1, Items.IRON_INGOT, 7)) return true;
				if (!lacks(EquipmentSlot.LEGS, 4) && lacks(EquipmentSlot.HEAD, 1.9) && make(Items.IRON_HELMET, 1, Items.IRON_INGOT, 5)) return true;
				if (!lacks(EquipmentSlot.HEAD, 1.9) && lacks(EquipmentSlot.FEET, 1.9) && make(Items.IRON_BOOTS, 1, Items.IRON_INGOT, 4)) return true;
				if (!lacks(EquipmentSlot.FEET, 1.9) && Human.damage(axe) < 8 && make(Items.IRON_AXE, 1, Items.IRON_INGOT, 3, Items.STICK, 2)) return true;
			}
		}
		return bake();
	}

	/** Everything raw goes into an oven that he puts down right here. */
	private boolean bake() {
		int raw = has(Items.RAW_IRON), gold = has(Items.RAW_GOLD);
		if (oven != null || raw + gold < 3 || !body.onGround() || raw < 8 && good == Field.Good.IRON && at != null) return false;
		int fuel = has(Items.COAL) * 8 + pack.count(s -> s.is(ItemTags.PLANKS)) * 3 / 2;
		if (fuel < 3) return false;
		if (has(Items.FURNACE) == 0) {
			if (pack.count(s -> s.is(Items.COBBLESTONE) || s.is(Items.COBBLED_DEEPSLATE) || s.is(Items.BLACKSTONE)) < 8) return false;
			pack.take(s -> s.is(Items.COBBLESTONE) || s.is(Items.COBBLED_DEEPSLATE) || s.is(Items.BLACKSTONE), 8);
			pack.add(new ItemStack(Items.FURNACE));
			sort();
		}
		BlockPos c = body.blockPosition(), spot = null;
		for (Direction d : war.field().flat ? new Direction[]{Direction.EAST, Direction.WEST} : new Direction[]{Direction.EAST, Direction.SOUTH, Direction.WEST, Direction.NORTH}) for (int y = 0; y < 2 && spot == null; y++) if (world().getBlockState(c.relative(d).above(y)).canBeReplaced()) spot = c.relative(d).above(y);
		if (spot == null) return false;
		use(Items.FURNACE, 1);
		// Nobody waits for one oven when three stand side by side. One of them is enough to look at.
		int most = Math.min(raw + gold, fuel), iron = Math.min(raw, most);
		use(Items.RAW_IRON, iron);
		use(Items.RAW_GOLD, most - iron);
		if (iron > 0) inside.add(new ItemStack(Items.IRON_INGOT, iron));
		if (most > iron) inside.add(new ItemStack(Items.GOLD_INGOT, most - iron));
		int coal = Math.min(has(Items.COAL), (most + 7) / 8);
		use(Items.COAL, coal);
		if (coal * 8 < most) pack.take(s -> s.is(ItemTags.PLANKS), (most - coal * 8) * 2 / 3 + 1);
		world().setBlock(spot, Blocks.FURNACE.defaultBlockState().setValue(net.minecraft.world.level.block.AbstractFurnaceBlock.LIT, true), 3);
		oven = spot;
		baked = age + most * SMELT / 3;
		swing();
		busy = 10;
		sort();
		return true;
	}

	/** Picks up what lies around. */
	private void gather() {
		if (pack.items.size() > 33) return;
		for (ItemEntity i : world().getEntitiesOfClass(ItemEntity.class, body.getBoundingBox().inflate(1.6, 1, 1.6))) {
			if (!i.isAlive() || i.hasPickUpDelay() || worth(i.getItem()) < 1 && !raw(i.getItem())) continue;
			int n = i.getItem().getCount();
			ItemStack rest = pack.add(i.getItem());
			body.take(i, n - rest.getCount());
			if (rest.isEmpty()) i.discard();
			else i.setItem(rest);
		}
	}

	// ------------------------------------------------------------------ war

	/** Nobody near. Goes where his army goes. */
	void march() {
		if (at != null) {
			war.release(at);
			at = null;
		}
		Vec3 to = war.goal(this);
		doing = war.open() ? "march" : "waits";
		if (role == Role.MOLE && war.open()) {
			// Six blocks below everybody's feet, until he is there.
			doing = "tunnel";
			if (Math.abs(to.x - pos.x) + Math.abs(to.z - pos.z) > 5) to = new Vec3(to.x, war.field().ground((int) pos.x - war.field().mid.getX(), (int) pos.z - war.field().mid.getZ()).y - 7, to.z);
		}
		else if (war.open() && war.clever[team] && !war.field().flat) {
			// A broad line instead of a queue.
			Vec3 d = to.subtract(pos).multiply(1, 0, 1);
			if (d.length() > 16) {
				double lane = (number % 15 - 7) * Math.clamp(war.strong[team] / 15.0, 0.6, 2);
				d = d.normalize();
				to = to.add(-d.z * lane, 0, d.x * lane);
			}
		}
		if (go(to, war.open() ? 3 : 4)) {
			if (age % 50 == blink) body.setYRot(body.getYRot() + random.nextInt(120) - 60);
			hold(weapon);
		}
	}

	private double delay() {
		return weapon.is(ItemTags.AXES) ? 22 : weapon.isEmpty() ? 5 : 12.5;
	}

	/** @return false when he would rather do something else */
	boolean fight(double far) {
		boolean sees = far < 40 && ((age + blink) % 4 != 0 && seen || (seen = body.hasLineOfSight(foe.body)));
		double hp = body.getHealth() / body.getMaxHealth();
		if (hp < (skill > 1 ? 0.6 : 0.4) && far > (skill > 1 ? war.strong[team] * 3 < war.strong[1 - team] ? 9 : 4 : 6)) {
			ItemStack food = pack.best(Pack::meal);
			if (!food.isEmpty() && (food.is(Items.GOLDEN_APPLE) || food.is(Items.ENCHANTED_GOLDEN_APPLE) || hp < 0.5)) {
				eating = 0;
				return true;
			}
		}
		if (role == Role.MEDIC && heals()) return true;
		if (role == Role.BLASTER && sees && far < 7 && far > 2.5 && cast < age && has(Items.TNT) > 0) {
			// Lit, thrown, and away from there.
			cast = age + 70 + random.nextInt(60);
			use(Items.TNT, 1);
			PrimedTnt tnt = new PrimedTnt(world(), pos.x, body.getEyeY() - 0.4, pos.z, body);
			Vec3 d = foe.pos.subtract(pos);
			tnt.setDeltaMovement(d.x * 0.09, 0.28, d.z * 0.09);
			tnt.setFuse(34);
			world().addFreshEntity(tnt);
			look(foe.pos);
			swing();
			sound(SoundEvents.TNT_PRIMED, 1, 1);
			tap = 18;
			return true;
		}
		if (!mace.isEmpty() && sees && far < 9 && cast < age && has(Items.WIND_CHARGE) > 0 && body.onGround() && !solid(body.blockPosition().above(3)) && !solid(body.blockPosition().above(5))) {
			leap();
			return true;
		}
		if (role == Role.NINJA && sees && far > 9 && far < 30 && cast < age && has(Items.ENDER_PEARL) > 0) {
			cast = age + 120;
			blinkTo();
			return true;
		}
		if (role == Role.BATHER && far < 4 && cast < age && has(Items.LAVA_BUCKET) > 0 && foe.body.onGround() && world().getBlockState(foe.body.blockPosition()).canBeReplaced()) {
			// One bucket, and he takes it back after a while.
			cast = age + 160;
			BlockPos p = foe.body.blockPosition();
			hold(new ItemStack(Items.LAVA_BUCKET));
			look(foe.pos);
			swing();
			war.splash(p, Blocks.LAVA.defaultBlockState(), 70);
			world().playSound(null, p, SoundEvents.BUCKET_EMPTY_LAVA, SoundSource.PLAYERS, 1, 1);
			tap = 12;
			return true;
		}
		boolean archer = role == Role.SNIPER || far > 10;
		if (!bow.isEmpty() && arrows > 0 && sees && archer && far > 5 && far < 44 && body.onGround() && age > cast) {
			draw = 0;
			calm();
			return true;
		}
		if (role == Role.SNIPER && war.open() && !bow.isEmpty() && arrows > 0 && !sees && far > 7 && stones > 4 && !solid(body.blockPosition().above(2)) && pos.y < foe.pos.y + 6) {
			// Higher up he sees more.
			doing = "tower";
			calm();
			if (base == null) base = body.blockPosition();
			go(pos.add(0, 4, 0), 0.1);
			return true;
		}
		if (sees && far < 6.5 && far > 1.6 && turn >= 2 * Math.max(1, foe.body.getBbWidth()) && skill > 0 && mace.isEmpty() && war.clever[team] && !war.field().flat && body.hurtTime == 0) {
			circle(far);
			return true;
		}
		if (far > 4 || !sees || foe.pos.y - pos.y > 2.4) {
			doing = role == Role.MOLE ? "tunnel" : "hunt";
			Vec3 to = foe.pos;
			if (role == Role.MOLE && far > 3.5) {
				// Comes from below. The floor is the first thing he takes away.
				to = new Vec3(to.x, to.y - 3, to.z);
				BlockPos under = foe.body.blockPosition().below();
				if (Vec3.atCenterOf(under).distanceTo(body.getEyePosition()) < 3.6 && solid(under)) {
					mine(under);
					return true;
				}
			}
			if (role == Role.BOUNCER && far < 12 && far > 4 && war.tactic(team) == War.Tactic.WALL) {
				block();
				look(foe.body.getEyePosition());
				return true;
			}
			// Whoever shoots or heals has no business in the front row as long as there is one.
			if (sees && skill > 0 && far < 8 && war.clever[team] && !war.field().flat && age % 120 < 40 && (role == Role.SNIPER && arrows > 0 && !bow.isEmpty() || role == Role.MEDIC) && war.odds(pos, team, 7)[0] > 1) {
				doing = "back";
				go(pos.add(pos.subtract(foe.pos).multiply(1, 0, 1).normalize().scale(6)), 1);
				return true;
			}
			go(role == Role.MOLE ? to : flank(to, far), 1.4);
			return true;
		}
		melee(far);
		return true;
	}

	private boolean seen;

	/** Two of them are on him already. The third one goes around and waits for a gap instead of standing in the way. */
	private void circle(double far) {
		doing = "circle";
		calm();
		hold(weapon);
		look(foe.body.getEyePosition());
		Vec3 d = foe.pos.subtract(pos).multiply(1, 0, 1).normalize();
		if (apart != null) {
			double left = apart.x * d.z - apart.z * d.x;
			if (Math.abs(left) > 0.2) strafe = left > 0 ? 1 : -1;
		}
		Vec3 side = pos.add(d.z * strafe, 0, -d.x * strafe);
		if (body.onGround() && !solid(BlockPos.containing(side.x, pos.y - 0.6, side.z)) || body.horizontalCollision && age % 8 == 0) strafe = -strafe;
		body.setSprinting(false);
		body.setSpeed((float) body.getAttributeValue(Attributes.MOVEMENT_SPEED));
		body.zza = far > 5 ? 0.9F : far < 3.8 ? -0.7F : 0;
		body.xxa = strafe * 0.65F;
		if (body.zza < 0 && body.onGround() && !solid(BlockPos.containing(pos.x - d.x, pos.y - 0.6, pos.z - d.z))) body.zza = 0;
	}

	/** One of them against five is not brave. He goes back to the others and comes again with them. */
	private boolean falls(double far) {
		if (skill < 2 || !war.clever[team] || war.field().flat || role == Role.MOLE) return false;
		if (regroup > 0) {
			Vec3 home = war.hearts[team];
			if (--regroup == 0 || home == null || far < 3.5 || pos.distanceTo(home) < 7) {
				regroup = 0;
				wary = age + 260;
				return false;
			}
			doing = "regroup";
			go(home, 5);
			return true;
		}
		if (age < wary || (age + blink) % 15 != 0 || far < 7 || far > 24 || war.strong[team] < 4) return false;
		Vec3 home = war.hearts[team];
		if (home == null || pos.distanceTo(home) < 14 || war.strong[team] * 3 < war.strong[1 - team]) return false;
		int mine = war.odds(pos, team, 12)[0], theirs = war.odds(foe.pos, team, 12)[1];
		if (theirs < mine * 2 + 1) return false;
		regroup = 90;
		return false;
	}

	/** Not all of them down the same path: the first straight at him, the next ones around him on both sides. */
	private Vec3 flank(Vec3 to, double far) {
		if (!war.clever[team] || war.field().flat || skill == 0 || far < 5) return to;
		int lane = (turn + 1) / 2 * (turn % 2 == 0 ? -1 : 1);
		if (lane == 0) return to;
		Vec3 d = to.subtract(pos).multiply(1, 0, 1).normalize();
		double wide = Math.clamp(lane, -2, 2) * Math.min(5, far * 0.35);
		return to.add(-d.z * wide, 0, d.x * wide);
	}

	/** Away from all of them at once, as long as they are too many. */
	private Vec3 crowd;
	private double heading;
	private int ran;

	private void swarm(boolean fights) {
		crowd = null;
		if (!fights || skill < 2 || !war.clever[team] || war.field().flat || role == Role.MOLE || !body.onGround() && ran == 0) return;
		int mine = 0, theirs = 0;
		// So few against so many: nobody waits until they stand around him.
		boolean few = war.strong[team] * 3 < war.strong[1 - team];
		Vec3 away = Vec3.ZERO;
		for (Troop t : war.around(pos, (ran > 0 ? 8 : 6) + (few ? 1.5 : 0))) {
			if (t.team == team) {
				mine++;
				continue;
			}
			theirs++;
			Vec3 d = pos.subtract(t.pos).multiply(1, 0, 1);
			away = away.add(d.scale(1 / Math.max(0.5, d.lengthSqr())));
		}
		// Three beginners are fine for somebody who can do this. Ten are not.
		if (theirs < 3 || theirs <= mine * (few ? 0.7 : skill > 2 ? 2 : 1.6)) {
			ran = 0;
			return;
		}
		crowd = away.length() < 0.05 ? new Vec3(Math.sin(heading), 0, Math.cos(heading)) : away.normalize();
	}

	/** Nobody wins against a crowd that stands around him. He runs in a wide arc, and whoever is fastest gets there alone and regrets it. */
	private boolean kite() {
		if (ran++ > 700 + number * 13 % 300) {
			// Enough running. It has to end some time.
			if (ran > 1200) ran = 1;
			return false;
		}
		calm();
		if (eating >= 0) {
			eating = -1;
			body.stopUsingItem();
		}
		draw = -1;
		doing = "kite";
		hold(weapon);
		if ((age + blink) % 3 == 0 || ran == 1) {
			double most = -1e9;
			Vec3 mid = Vec3.atCenterOf(war.field().mid);
			for (int i = 0; i < 16; i++) {
				double a = i * Math.PI / 8;
				Vec3 d = new Vec3(Math.sin(a), 0, Math.cos(a));
				double worth = d.dot(crowd) * 2 + Math.cos(a - heading) * 0.9;
				BlockPos last = body.blockPosition();
				int free = 0;
				for (int s = 1; s < 8; s++) {
					BlockPos p = BlockPos.containing(pos.x + d.x * s, last.getY(), pos.z + d.z * s);
					if (solid(p) && !solid(p.above()) && !solid(p.above(2))) p = p.above();
					else if (!solid(p.below()) && solid(p.below(2))) p = p.below();
					else if (!solid(p.below()) && solid(p.below(3))) p = p.below(2);
					if (solid(p) || solid(p.above()) || !solid(p.below()) || hot(p) || hot(p.below())) break;
					last = p;
					free++;
				}
				worth += free * 0.35;
				// Around the middle, not into a corner.
				Vec3 then = pos.add(d.scale(8)).subtract(mid).multiply(1, 0, 1);
				worth -= Math.max(0, then.length() - pos.subtract(mid).horizontalDistance()) * 0.05;
				for (Troop t : war.around(pos.add(d.scale(6)), 4.5)) if (t.team != team) worth -= 0.7;
				if (worth <= most) continue;
				most = worth;
				heading = a;
			}
			if (most < -0.5) return false;
		}
		Vec3 way = new Vec3(Math.sin(heading), 0, Math.cos(heading));
		Troop first = null;
		int close = 0;
		for (Troop t : war.around(pos, 4)) {
			if (t.team == team) continue;
			close++;
			if (first == null || t.pos.distanceTo(pos) < first.pos.distanceTo(pos)) first = t;
		}
		if (first != null && close < 4 && first.pos.distanceTo(pos) < 3 && (age - struck) / delay() >= 1 && body.hasLineOfSight(first.body)) {
			// One turn, one blow, and gone.
			foe = first;
			struck = age;
			look(first.body.getEyePosition());
			swing();
			if (random.nextDouble() < AIM[skill]) {
				boolean crit = !body.onGround() && body.getDeltaMovement().y < 0;
				strike(weapon, (float) (1 + Human.damage(weapon)) * (crit ? 1.5F : 1), 0.6);
				sound(crit ? SoundEvents.PLAYER_ATTACK_CRIT : SoundEvents.PLAYER_ATTACK_KNOCKBACK, 0.8F, 1);
			}
			return true;
		}
		press(yaw(way), 1, 0, true);
		// Not too fast. The first of them is supposed to get there.
		boolean lures = body.getHealth() > 9 && (first == null || first.pos.distanceTo(pos) > 3.4 && close < 3);
		if (lures && first != null && (age - struck) / delay() > 0.8) body.zza *= 0.55F;
		body.setJumping(body.onGround() && (body.horizontalCollision || skill > 2 && body.isSprinting() && !lures));
		return true;
	}

	void block() {
		if (body.getOffhandItem().is(Items.SHIELD) && !body.isUsingItem()) body.startUsingItem(InteractionHand.OFF_HAND);
		guard = 8;
	}

	private net.minecraft.world.entity.Mob pest;

	/** Something bites him that nobody has invited. */
	private boolean swat(double far) {
		if ((age + blink) % 10 == 0) pest = far < 4 ? null : war.fate.guest(world(), pos, 5);
		if (pest == null || !pest.isAlive()) return false;
		double d = pest.position().distanceTo(pos);
		if (d > 6) return false;
		doing = "fight";
		calm();
		hold(weapon);
		look(pest.getEyePosition());
		body.setSpeed((float) body.getAttributeValue(Attributes.MOVEMENT_SPEED));
		body.zza = d > 2.4 ? 1 : d < 1.6 ? -0.6F : 0;
		if (body.horizontalCollision && body.onGround()) body.setJumping(true);
		if (d > 3.2 || age - struck < delay()) return true;
		struck = age;
		swing();
		if (random.nextDouble() > AIM[skill]) return true;
		pest.hurtServer(world(), body.damageSources().mobAttack(body), (float) (1 + Human.damage(weapon)));
		sound(SoundEvents.PLAYER_ATTACK_STRONG, 0.8F, 1);
		return true;
	}

	private void melee(double far) {
		doing = "fight";
		calm();
		ItemStack with = foe.body.isBlocking() && !axe.isEmpty() ? axe : weapon;
		hold(with);
		Vec3 eye = foe.body.getEyePosition(), d = foe.pos.subtract(pos);
		look(eye);
		double charge = (age - struck) / delay();
		if (random.nextInt(24) == 0) strafe = -strafe;
		float forward = tap > 0 ? -1 : charge > 0.7 ? far > 1.5 ? 1 : 0 : far < 2.9 ? skill > 0 ? -1 : 0 : far > 3.4 ? 1 : 0;
		if (guard > 0) forward *= 0.3F;
		body.setSprinting(forward > 0 && guard == 0);
		body.setSpeed((float) body.getAttributeValue(Attributes.MOVEMENT_SPEED));
		body.zza = forward;
		// Around him to where nobody stands yet, instead of all in one heap.
		if (apart != null && skill > 0 && guard == 0) {
			double left = apart.x * d.z - apart.z * d.x;
			if (Math.abs(left) > 0.25) strafe = left > 0 ? 1 : -1;
		}
		body.xxa = war.field().flat ? 0 : strafe * (skill == 0 ? 0.2F : 0.7F);
		boolean edge = body.onGround() && !solid(body.blockPosition().relative(Direction.fromYRot(yaw(d.scale(-1)))).below()) && forward < 0;
		if (edge) body.zza = 0;
		if (body.horizontalCollision && body.onGround()) body.setJumping(true);
		else if (body.onGround() && charge > 0.55 && charge < 1.1 && random.nextInt(skill > 1 ? 3 : 9) == 0) body.setJumping(true);
		// Shield up while the other one can strike and he himself cannot.
		if (guard == 0 && skill > 0 && age > stunned && charge < 0.45 && body.getOffhandItem().is(Items.SHIELD) && random.nextInt(skill > 1 ? 4 : 9) == 0) {
			body.startUsingItem(InteractionHand.OFF_HAND);
			guard = (int) (delay() * (1 - charge)) - 1;
			return;
		}
		if (guard > 0) {
			if (!body.isUsingItem()) {
				guard = 0;
				stunned = age + 100;
			}
			return;
		}
		if (charge < 1 || far > 3.1 || body.getDeltaMovement().y > 0 && !body.onGround()) return;
		struck = age + random.nextInt(skill > 1 ? 1 : 5 - skill * 2);
		swing();
		if (random.nextDouble() > AIM[skill]) {
			sound(SoundEvents.PLAYER_ATTACK_NODAMAGE, 0.6F, 1);
			return;
		}
		boolean crit = !body.onGround() && body.getDeltaMovement().y < 0 && !body.isInWater(), rush = body.isSprinting() && !crit;
		strike(with, (float) (1 + Human.damage(with)) * (crit ? 1.5F : 1) * new float[]{0.75F, 0.9F, 1, 1}[skill], rush ? 0.5 : 0);
		if (crit) world().sendParticles(ParticleTypes.CRIT, foe.pos.x, foe.pos.y + 1.2, foe.pos.z, 10, 0.3, 0.4, 0.3, 0.3);
		sound(crit ? SoundEvents.PLAYER_ATTACK_CRIT : rush ? SoundEvents.PLAYER_ATTACK_KNOCKBACK : SoundEvents.PLAYER_ATTACK_STRONG, 0.8F, 1);
		tap = rush ? 3 : random.nextInt(3) == 0 ? 4 : 0;
	}

	private void strike(ItemStack with, float amount, double push) {
		var source = body.damageSources().mobAttack(body);
		amount = net.minecraft.world.item.enchantment.EnchantmentHelper.modifyDamage(world(), with, foe.body, source, amount);
		if (foe.body.isBlocking() && with.is(ItemTags.AXES)) {
			// That shield stays down for a while.
			foe.body.stopUsingItem();
			foe.guard = 0;
			foe.stunned = foe.age + 100;
			world().playSound(null, foe.body.blockPosition(), SoundEvents.SHIELD_BREAK.value(), SoundSource.PLAYERS, 1, 1);
		}
		float before = foe.body.getHealth() + foe.body.getAbsorptionAmount();
		if (!foe.body.hurtServer(world(), source, amount)) return;
		dealt += Math.max(0, before - foe.body.getHealth() - foe.body.getAbsorptionAmount());
		if (push > 0) foe.body.knockback(push, Mth.sin(body.getYRot() * Mth.DEG_TO_RAD), -Mth.cos(body.getYRot() * Mth.DEG_TO_RAD), source, amount);
		if (with.isEnchanted()) net.minecraft.world.item.enchantment.EnchantmentHelper.doPostAttackEffectsWithItemSource(world(), foe.body, source, with);
		wearOut(with, 1);
	}

	/** Up with the wind, and then down with all of it. */
	private void leap() {
		use(Items.WIND_CHARGE, 1);
		cast = age + 45;
		sprung = 0;
		doing = "smash";
		hold(new ItemStack(Items.WIND_CHARGE));
		swing();
		Vec3 d = foe.pos.subtract(pos);
		body.setDeltaMovement(d.x * 0.035, 1.25, d.z * 0.035);
		body.needsSync = true;
		sound(SoundEvents.WIND_CHARGE_BURST.value(), 1, 1);
		world().sendParticles(ParticleTypes.GUST_EMITTER_SMALL, pos.x, pos.y, pos.z, 1, 0, 0, 0, 0);
	}

	private void smash() {
		sprung++;
		doing = "smash";
		hold(mace);
		if (foe == null || !foe.alive()) {
			if (body.onGround() || sprung > 80) sprung = -1;
			else me.caught = true;
			return;
		}
		Vec3 d = foe.pos.subtract(pos);
		look(foe.body.getEyePosition());
		press(yaw(d), d.horizontalDistance() > 0.5 ? 1 : 0, 0, true);
		if (sprung > 6 && !body.onGround()) body.setDeltaMovement(Math.clamp(d.x * 0.14, -0.42, 0.42), body.getDeltaMovement().y, Math.clamp(d.z * 0.14, -0.42, 0.42));
		double fall = body.fallDistance;
		if (fall > 1.5 && foe.body.distanceTo(body) < 3) {
			double bonus = fall <= 3 ? 4 * fall : fall <= 8 ? 12 + 2 * (fall - 3) : 22 + fall - 8;
			swing();
			strike(mace, (float) (6 + bonus), 0);
			body.resetFallDistance();
			Vec3 v = body.getDeltaMovement();
			body.setDeltaMovement(v.x, 0.01, v.z);
			world().playSound(null, foe.body.blockPosition(), fall > 5 ? SoundEvents.MACE_SMASH_GROUND_HEAVY : SoundEvents.MACE_SMASH_GROUND, SoundSource.PLAYERS, 1, 1);
			world().levelEvent(2013, foe.body.getOnPos(), 750);
			for (Troop t : war.around(foe.pos, 3.2)) if (t.team != team && t != foe && t.alive()) t.body.knockback(0.7, pos.x - t.pos.x, pos.z - t.pos.z, body.damageSources().mobAttack(body), 1);
			sprung = -1;
			struck = age;
			return;
		}
		if (sprung > 12 && body.onGround() || sprung > 90) sprung = -1;
	}

	private void blinkTo() {
		use(Items.ENDER_PEARL, 1);
		Vec3 behind = foe.pos.subtract(foe.body.getLookAngle().multiply(1, 0, 1).normalize().scale(1.8));
		BlockPos p = BlockPos.containing(behind);
		for (int y = 2; y > -3; y--) if (solid(p.above(y - 1)) && !solid(p.above(y)) && !solid(p.above(y + 1))) {
			behind = Vec3.atBottomCenterOf(p.above(y));
			break;
		}
		if (solid(BlockPos.containing(behind))) behind = foe.pos;
		look(foe.pos);
		swing();
		sound(SoundEvents.ENDER_PEARL_THROW, 0.8F, 0.6F);
		world().sendParticles(ParticleTypes.PORTAL, pos.x, pos.y + 1, pos.z, 24, 0.3, 0.6, 0.3, 0.4);
		body.teleportTo(behind.x, behind.y, behind.z);
		body.resetFallDistance();
		body.hurtServer(world(), body.damageSources().enderPearl(), 3);
		pos = body.position();
		sound(SoundEvents.PLAYER_TELEPORT, 0.8F, 1);
		struck = age - 20;
	}

	private boolean heals() {
		if (cast > age) return false;
		Troop worst = null;
		for (Troop t : war.around(pos, 12)) if (t.team == team && t.alive() && t.health() < 0.65F && (worst == null || t.health() < worst.health())) worst = t;
		if (worst == null) return false;
		cast = age + 60;
		doing = "heals";
		look(worst.body.getEyePosition());
		swing();
		hold(new ItemStack(Items.SPLASH_POTION));
		sound(SoundEvents.SPLASH_POTION_THROW, 0.7F, 1);
		Vec3 p = worst.pos;
		for (Troop t : war.around(p, 3.5)) if (t.team == team && t.alive()) t.body.heal(6);
		world().levelEvent(2007, BlockPos.containing(p), 0xF82423);
		return true;
	}

	private void eat(double far) {
		doing = "eat";
		ItemStack food = pack.best(Pack::meal);
		if (food.isEmpty() || far < 3 && eating > 8 && random.nextInt(4) == 0) {
			eating = -1;
			body.stopUsingItem();
			return;
		}
		hold(food);
		if (!body.isUsingItem()) body.startUsingItem(InteractionHand.MAIN_HAND);
		if (foe != null && far < 9) press(yaw(pos.subtract(foe.pos)), 0.4F, 0, false);
		if (++eating < 32) return;
		eating = -1;
		body.stopUsingItem();
		boolean gold = food.is(Items.GOLDEN_APPLE), god = food.is(Items.ENCHANTED_GOLDEN_APPLE);
		Item what = food.getItem();
		use(what, 1);
		if (gold || god) {
			body.addEffect(new MobEffectInstance(MobEffects.REGENERATION, god ? 400 : 100, 1));
			body.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 2400, god ? 3 : 0));
			if (god) body.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 6000, 0));
		} else body.heal(5);
		sound(SoundEvents.PLAYER_BURP, 0.5F, 1);
	}

	private void shoot(double far) {
		doing = "shoot";
		if (foe == null || !foe.alive() || bow.isEmpty() || far < 4) {
			draw = -1;
			body.stopUsingItem();
			return;
		}
		hold(bow);
		if (!body.isUsingItem()) body.startUsingItem(InteractionHand.MAIN_HAND);
		Vec3 aim = foe.body.getEyePosition().add(foe.body.getDeltaMovement().multiply(1, 0, 1).scale(far / 3)).add(0, far * far * 0.0028 - 0.2, 0);
		look(aim);
		if (++draw < 22) return;
		draw = -1;
		cast = age + (skill > 1 ? 4 : 16);
		body.stopUsingItem();
		Arrow arrow = new Arrow(world(), body, new ItemStack(Items.ARROW), bow);
		Vec3 d = aim.subtract(arrow.position());
		arrow.shoot(d.x, d.y, d.z, 3, new float[]{6, 3, 1.4F, 0.6F}[skill]);
		arrow.pickup = net.minecraft.world.entity.projectile.arrow.AbstractArrow.Pickup.DISALLOWED;
		arrow.setCritArrow(true);
		world().addFreshEntity(arrow);
		war.shot(arrow);
		use(Items.ARROW, 1);
		arrows--;
		sound(SoundEvents.ARROW_SHOOT, 0.8F, 1);
	}

	// ------------------------------------------------------------------ traps

	private BlockPos pit;
	private int stage;

	/**
	 * Things that work on everybody, because they are nothing but blocks: a hole with dripstone at the bottom and powder
	 * snow on top, or a plate on a block with TNT right under it.
	 */
	boolean trap() {
		if (age < trapped || pick.isEmpty() && shovel.isEmpty() || war.time() < 0 && war.time() < -20 * 400) return false;
		if (pit == null) {
			boolean spikes = has(Items.POINTED_DRIPSTONE) > 0, bomb = has(Items.TNT) > 0 && has(Items.STONE_PRESSURE_PLATE) > 0;
			if (!spikes && !bomb) return false;
			// Between his own people and the others, on the ground they will have to walk on.
			int sign = team == 0 ? 1 : -1, x = (int) (war.field().home(team).x - war.field().mid.getX()) + sign * (3 + random.nextInt(Math.max(4, war.field().half)));
			Vec3 g = war.field().ground(x, (int) (war.field().home(team).z - war.field().mid.getZ()) + random.nextInt(17) - 8);
			pit = BlockPos.containing(g).below();
			if (!solid(pit) || war.trapped(pit)) {
				pit = null;
				trapped = age + 20;
				return false;
			}
			stage = spikes && (!bomb || random.nextBoolean()) ? 0 : 20;
			since = age;
		}
		doing = "trap";
		if (age - since > 20 * 60) {
			pit = null;
			trapped = age + 60;
			return false;
		}
		Vec3 beside = Vec3.atBottomCenterOf(pit.above()).add(team == 0 ? -1.6 : 1.6, 0, 0);
		if (pos.distanceTo(beside) > 2.2 && Vec3.atCenterOf(pit).distanceTo(body.getEyePosition()) > 4.4) {
			go(beside, 1);
			return true;
		}
		if (stage < 4) {
			// Five deep. More than an arm, so the last one is a small miracle of reach.
			BlockPos p = pit.below(stage);
			if (mine(p)) stage++;
			return true;
		}
		if (stage == 4) {
			hold(new ItemStack(Items.POINTED_DRIPSTONE));
			swing();
			use(Items.POINTED_DRIPSTONE, 1);
			if (!solid(pit.below(4))) world().setBlock(pit.below(4), Blocks.STONE.defaultBlockState(), 3);
			world().setBlock(pit.below(3), Blocks.POINTED_DRIPSTONE.defaultBlockState(), 3);
			Blocks.POINTED_DRIPSTONE.defaultBlockState().getSounds(world()).placeSound().ifPresent(h -> world().playSound(null, pit, h.value(), SoundSource.BLOCKS, 1, 1));
			busy = 8;
			stage = 5;
			return true;
		}
		if (stage == 5) {
			// Looks like ground, and nobody can stand on it.
			hold(new ItemStack(Items.POWDER_SNOW_BUCKET));
			swing();
			world().setBlock(pit, Blocks.POWDER_SNOW.defaultBlockState(), 3);
			war.trap(pit, this);
			busy = 8;
			pit = null;
			trapped = age + 30;
			return true;
		}
		if (stage == 20) {
			if (mine(pit)) stage = 21;
			return true;
		}
		if (stage == 21) {
			if (mine(pit.below())) stage = 22;
			return true;
		}
		use(Items.TNT, 1);
		use(Items.STONE_PRESSURE_PLATE, 1);
		swing();
		world().setBlock(pit.below(), Blocks.TNT.defaultBlockState(), 2);
		world().setBlock(pit, Blocks.GRASS_BLOCK.defaultBlockState(), 2);
		world().setBlock(pit.above(), Blocks.STONE_PRESSURE_PLATE.defaultBlockState(), 2);
		Blocks.GRASS_BLOCK.defaultBlockState().getSounds(world()).placeSound().ifPresent(h -> world().playSound(null, pit, h.value(), SoundSource.BLOCKS, 1, 1));
		war.trap(pit, this);
		busy = 8;
		pit = null;
		trapped = age + 30;
		return true;
	}
}
