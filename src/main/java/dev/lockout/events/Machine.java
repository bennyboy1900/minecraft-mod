package dev.lockout.events;

import dev.lockout.Lockout;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/** A big thing that has fallen from the sky and stays for good: sells drinks, presses rubbish or lets people try their luck. */
public final class Machine extends Entity {
	private static final ResourceKey<EntityType<?>> KEY = ResourceKey.create(Registries.ENTITY_TYPE, Lockout.id("machine"));
	public static final EntityType<Machine> TYPE = Registry.register(BuiltInRegistries.ENTITY_TYPE, KEY, EntityType.Builder.<Machine>of(Machine::new, MobCategory.MISC)
			.sized(1.4F, 2.6F).fireImmune().noSummon().noLootTable().clientTrackingRange(12).updateInterval(1).build(KEY));

	public enum Kind {
		/** Width, height and depth of the solid body. */
		VENDING(1.375, 2.5, 1), PRESS(2.125, 3.4375, 2.125), WHEEL(5, 6.4, 0.9), CUBE(0.9, 0.9, 0.9);

		public final double wide, high, deep;

		Kind(double wide, double high, double deep) {
			this.wide = wide;
			this.high = high;
			this.deep = deep;
		}
	}

	/** What a machine is busy with. */
	public static final int IDLE = 0, FALLING = 1, BUSY = 2, STUCK = 3;
	public static final int FIELDS = 10, SPIN = 170, PRESSING = 84, VENDS = 44, SPINS = 3, FILL = 10;

	private static final EntityDataAccessor<Integer> KIND = SynchedEntityData.defineId(Machine.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> STATE = SynchedEntityData.defineId(Machine.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> NUMBER = SynchedEntityData.defineId(Machine.class, EntityDataSerializers.INT);
	/** Counts up with every knock, so that everybody sees it shake. */
	private static final EntityDataAccessor<Integer> KNOCKS = SynchedEntityData.defineId(Machine.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<ItemStack> ITEM = SynchedEntityData.defineId(Machine.class, EntityDataSerializers.ITEM_STACK);
	private static final EntityDataAccessor<String> TEXT = SynchedEntityData.defineId(Machine.class, EntityDataSerializers.STRING);

	private static final List<String> PRICES = List.of("cobblestone 8", "apple 3", "string 5", "dirt 16", "stick 12", "rotten_flesh 4", "bread 2", "coal 6", "oak_log 5", "wheat_seeds 9", "sand 10",
			"feather 3", "bone 4", "leather 2", "egg 2", "gravel 9", "iron_ingot 2", "copper_ingot 5", "torch 7", "andesite 8", "porkchop 2", "white_wool 2", "flint 3", "sugar_cane 5", "granite 8", "beef 2");

	/** Everything the wheel can show: name, picture, good or bad. */
	public record Field(String id, String icon, boolean good) {
	}

	public static final List<Field> POOL = List.of(new Field("diamonds", "diamond", true), new Field("pearls", "ender_pearl", true), new Field("iron", "iron_ingot", true), new Field("apple", "golden_apple", true),
			new Field("steak", "cooked_beef", true), new Field("heal", "glistering_melon_slice", true), new Field("levels", "experience_bottle", true), new Field("drinks", "lockout:white_monster", true),
			new Field("speed", "sugar", true), new Field("wolves", "wolf_spawn_egg", true), new Field("totem", "totem_of_undying", true), new Field("jackpot", "gold_block", true),
			new Field("rockets", "elytra", true), new Field("blaze", "blaze_rod", true),
			new Field("tnt", "tnt", false), new Field("chickens", "egg", false), new Field("zombies", "zombie_head", false), new Field("creeper", "creeper_head", false), new Field("lightning", "lightning_rod", false),
			new Field("launch", "slime_block", false), new Field("potato", "poisonous_potato", false), new Field("anvils", "anvil", false), new Field("hunger", "rotten_flesh", false),
			new Field("cobwebs", "cobweb", false), new Field("half", "wither_rose", false), new Field("dark", "ink_sac", false));

	/** Only this side: when the current state began, in ticks of this entity. */
	public int since;
	public int knocked = -100;
	public float lastAngle;
	private final Map<UUID, Integer> used = new HashMap<>();
	private UUID user;
	private int landing = Integer.MIN_VALUE;
	private int hits;
	private double turned;
	private final List<ItemStack> inside = new ArrayList<>();

	public Machine(EntityType<?> type, Level level) {
		super(type, level);
	}

	public static void init() {
	}

	/** @param floor where it is going to stand, or the height itself to start standing */
	static Machine drop(ServerLevel level, Kind kind, Vec3 at, double height, float yaw) {
		Machine m = TYPE.create(level, EntitySpawnReason.EVENT);
		if (m == null) return null;
		m.entityData.set(KIND, kind.ordinal());
		m.snapTo(at.x, at.y + height, at.z, Math.round(yaw / 90) * 90F, 0);
		m.setBoundingBox(m.makeBoundingBox());
		if (height > 0) {
			m.landing = (int) Math.round(at.y);
			m.entityData.set(STATE, FALLING);
			m.setDeltaMovement(0, -0.6, 0);
		}
		m.stock();
		level.addFreshEntity(m);
		return m;
	}

	private void stock() {
		if (kind() == Kind.VENDING) {
			ItemStack before = price(), next;
			do next = Gifts.parse(PRICES.get(random.nextInt(PRICES.size()))); while (ItemStack.isSameItem(before, next));
			entityData.set(ITEM, next);
		}
		if (kind() == Kind.WHEEL) {
			List<Integer> good = new ArrayList<>(), bad = new ArrayList<>();
			for (int i = 0; i < POOL.size(); i++) if (!rare(i)) (POOL.get(i).good ? good : bad).add(i);
			Random shuffle = new Random(random.nextLong());
			Collections.shuffle(good, shuffle);
			Collections.shuffle(bad, shuffle);
			StringBuilder text = new StringBuilder();
			// One after the other, so that no side of the wheel is safe.
			for (int i = 0; i < FIELDS; i++) text.append(i == 0 ? "" : ",").append(i % 2 == 0 ? good.get(i / 2) : bad.get(i / 2));
			entityData.set(TEXT, text.toString());
		}
	}

	/** Every other time such a field is left out. */
	private boolean rare(int field) {
		return Gifts.scarce(POOL.get(field).icon) && random.nextBoolean();
	}

	// ------------------------------------------------------------------ what everybody knows

	public Kind kind() {
		return Kind.values()[Math.clamp(entityData.get(KIND), 0, Kind.values().length - 1)];
	}

	public int state() {
		return entityData.get(STATE);
	}

	/** The field the wheel will stop at, how full the press is, or how good a cube is. */
	public int number() {
		return entityData.get(NUMBER);
	}

	public ItemStack price() {
		return entityData.get(ITEM);
	}

	/** Fields of the wheel or things in the press. */
	public List<String> list() {
		String text = entityData.get(TEXT);
		return text.isEmpty() ? List.of() : List.of(text.split(","));
	}

	private void state(int state) {
		entityData.set(STATE, state);
		since = tickCount;
	}

	/** Turns of the wheel in degrees since it was pushed: fast at first, and then every field takes longer than the one before. */
	public static float angle(float from, int goal, float t) {
		float rest = goal(from, goal) - from;
		float k = Math.clamp(t / (SPIN - 14F), 0, 1);
		return from + rest * (1 - (float) Math.pow(1 - k, 3.6));
	}

	/** The angle at which this field is under the pointer, after some full turns. */
	private static float goal(float from, int field) {
		float at = -(field >> 8) * 360F / FIELDS + ((field & 255) - 128) / 128F * 360F / FIELDS * 0.42F;
		float full = (float) Math.ceil((from - at) / 360F) * 360F;
		return at + full + 360 * 6;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder data) {
		data.define(KIND, 0);
		data.define(STATE, IDLE);
		data.define(NUMBER, 0);
		data.define(KNOCKS, 0);
		data.define(ITEM, ItemStack.EMPTY);
		data.define(TEXT, "");
	}

	@Override
	public void onSyncedDataUpdated(EntityDataAccessor<?> accessor) {
		super.onSyncedDataUpdated(accessor);
		if (accessor.equals(KIND)) setBoundingBox(makeBoundingBox());
		if (accessor.equals(KNOCKS)) knocked = tickCount;
		if (accessor.equals(STATE) && level().isClientSide()) {
			// The wheel goes on from where it has stopped.
			if (kind() == Kind.WHEEL && state() == IDLE && number() != 0) lastAngle = angle(lastAngle, number(), SPIN) % 360;
			since = tickCount;
		}
	}

	@Override
	protected void readAdditionalSaveData(ValueInput in) {
		entityData.set(KIND, in.getIntOr("kind", 0));
		entityData.set(NUMBER, kind() == Kind.CUBE ? in.getIntOr("number", 0) : 0);
		entityData.set(ITEM, in.read("item", ItemStack.CODEC).orElse(ItemStack.EMPTY));
		entityData.set(TEXT, in.getStringOr("text", ""));
		landing = in.getIntOr("landing", Integer.MIN_VALUE);
		entityData.set(STATE, landing != Integer.MIN_VALUE ? FALLING : in.getBooleanOr("stuck", false) ? STUCK : IDLE);
		inside.clear();
		in.read("inside", ItemStack.CODEC.listOf()).ifPresent(inside::addAll);
		if (kind() == Kind.PRESS) entityData.set(NUMBER, inside.size());
		used.clear();
		for (String entry : in.getStringOr("used", "").split(",")) {
			if (entry.length() > 37) used.put(UUID.fromString(entry.substring(0, 36)), entry.charAt(37) - '0');
		}
		setBoundingBox(makeBoundingBox());
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput out) {
		out.putInt("kind", entityData.get(KIND));
		out.putInt("number", number());
		if (!price().isEmpty()) out.store("item", ItemStack.CODEC, price());
		out.putString("text", entityData.get(TEXT));
		out.putInt("landing", landing);
		out.putBoolean("stuck", state() == STUCK);
		if (!inside.isEmpty()) out.store("inside", ItemStack.CODEC.listOf(), inside);
		StringBuilder text = new StringBuilder();
		used.forEach((id, n) -> text.append(text.isEmpty() ? "" : ",").append(id).append(' ').append(n));
		out.putString("used", text.toString());
	}

	// ------------------------------------------------------------------ body

	/** Wide in front and flat at the side, exactly like what one sees. */
	@Override
	protected AABB makeBoundingBox(Vec3 at) {
		if (entityData == null) return super.makeBoundingBox(at);
		Kind k = kind();
		boolean turned = Math.abs(Math.round(getYRot() / 90)) % 2 == 1;
		double x = (turned ? k.deep : k.wide) / 2, z = (turned ? k.wide : k.deep) / 2;
		return new AABB(at.x - x, at.y, at.z - z, at.x + x, at.y + k.high, at.z + z);
	}

	@Override
	public boolean canBeCollidedWith(@Nullable Entity other) {
		return state() != FALLING && isAlive();
	}

	@Override
	public boolean isPickable() {
		return !isRemoved();
	}

	@Override
	protected net.minecraft.network.chat.Component getTypeName() {
		return net.minecraft.network.chat.Component.translatable("lockout.machine.name." + kind().name().toLowerCase(java.util.Locale.ROOT));
	}

	@Override
	public boolean isPushable() {
		return false;
	}

	@Override
	public PushReaction getPistonPushReaction() {
		return PushReaction.IGNORE_ENTITY;
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
		return false;
	}

	/** The direction it looks at people. */
	public Vec3 front() {
		return Vec3.directionFromRotation(0, getYRot());
	}

	// ------------------------------------------------------------------ time

	@Override
	public void tick() {
		super.tick();
		if (!(level() instanceof ServerLevel level)) return;
		if (state() == FALLING) {
			fall(level);
			return;
		}
		if (getDeltaMovement().lengthSqr() > 0 || tickCount % 10 == 0 || !onGround()) {
			applyGravity();
			move(MoverType.SELF, getDeltaMovement());
			if (onGround()) setDeltaMovement(Vec3.ZERO);
			else setDeltaMovement(getDeltaMovement().multiply(0.6, 0.98, 0.6));
		}
		int t = tickCount - since;
		switch (kind()) {
			case VENDING -> vending(level, t);
			case PRESS -> press(level, t);
			case WHEEL -> wheel(level, t);
			default -> {
				if (tickCount % 12 == 0 && number() >= 2) level.sendParticles(ParticleTypes.WAX_ON, getX(), getY() + 0.5, getZ(), 2, 0.4, 0.4, 0.4, 0);
			}
		}
	}

	@Override
	protected double getDefaultGravity() {
		return 0.06;
	}

	/** Straight through trees, and down with a bang. */
	private void fall(ServerLevel level) {
		Vec3 v = getDeltaMovement().add(0, -0.05, 0);
		if (v.y < -2.2) v = new Vec3(0, -2.2, 0);
		setDeltaMovement(v);
		setPos(getX(), Math.max(landing, getY() + v.y), getZ());
		if (tickCount % 2 == 0) level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, true, true, getX(), getY() + kind().high, getZ(), 3, 0.3, 0.3, 0.3, 0.01);
		if (tickCount % 6 == 0) play("entity.elytra.flying", 1.6F, 0.6F + tickCount * 0.02F);
		for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(getBoundingBox().getMinPosition()), BlockPos.containing(getBoundingBox().getMaxPosition()))) {
			BlockState state = level.getBlockState(pos);
			if (state.isAir() || !state.getFluidState().isEmpty() || !(state.is(BlockTags.LEAVES) || state.is(BlockTags.LOGS) || state.canBeReplaced() || state.getCollisionShape(level, pos).isEmpty())) continue;
			level.destroyBlock(pos, true);
		}
		if (getY() > landing) return;
		landing = Integer.MIN_VALUE;
		setDeltaMovement(Vec3.ZERO);
		state(IDLE);
		knock();
		BlockState ground = level.getBlockState(BlockPos.containing(getX(), getY() - 0.5, getZ()));
		for (int i = 0; i < 48; i++) {
			double a = Math.PI * 2 * i / 48, r = kind().wide / 2 + 0.4;
			if (!ground.isAir()) level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, ground), true, true, getX() + Math.cos(a) * r, getY() + 0.1, getZ() + Math.sin(a) * r, 4, 0.2, 0.1, 0.2, 0.3);
			if (i % 3 == 0) level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, true, true, getX() + Math.cos(a) * r, getY() + 0.2, getZ() + Math.sin(a) * r, 0, Math.cos(a), 0.15, Math.sin(a), 0.12);
		}
		level.sendParticles(ParticleTypes.EXPLOSION, true, true, getX(), getY() + 0.5, getZ(), 4, 1, 0.3, 1, 0);
		play("entity.generic.explode", 1.6F, 0.6F);
		play("block.anvil.land", 1.6F, 0.5F);
		play("item.mace.smash_ground_heavy", 1.6F, 0.7F);
		for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(1.6), LivingEntity::isAlive)) {
			boolean below = e.getBoundingBox().intersects(getBoundingBox());
			Vec3 out = e.position().subtract(position()).multiply(1, 0, 1);
			out = out.lengthSqr() < 0.01 ? front() : out.normalize();
			if (below) {
				// Whoever stands under it is squeezed out at the side.
				Vec3 beside = position().add(front().scale(kind().deep / 2 + 0.9));
				if (e instanceof ServerPlayer p) p.teleportTo(beside.x, getY(), beside.z);
				else e.setPos(beside);
			}
			e.hurtServer(level, level.damageSources().fallingBlock(this), below ? 12 : 4);
			if (!(e instanceof ServerPlayer)) e.setDeltaMovement(out.scale(0.7).add(0, 0.4, 0));
		}
	}

	private void knock() {
		entityData.set(KNOCKS, entityData.get(KNOCKS) + 1);
	}

	private void play(String id, float volume, float pitch) {
		Run.sound((ServerLevel) level(), getBoundingBox().getCenter(), Run.named(id), volume, pitch);
	}

	private void tell(Player p, String key, Object... args) {
		if (p instanceof ServerPlayer s) s.sendOverlayMessage(Component.translatable("lockout.machine." + key, args).withColor(0xFFC83D));
	}

	private void particles(ParticleOptions type, Vec3 at, int count, double spread, double speed) {
		((ServerLevel) level()).sendParticles(type, at.x, at.y, at.z, count, spread, spread, spread, speed);
	}

	// ------------------------------------------------------------------ hands

	@Override
	public InteractionResult interact(Player player, InteractionHand hand, Vec3 location) {
		if (hand != InteractionHand.MAIN_HAND || player.isSpectator()) return InteractionResult.PASS;
		if (player instanceof ServerPlayer p) use(p, false);
		return InteractionResult.SUCCESS;
	}

	@Override
	public boolean skipAttackInteraction(Entity source) {
		if (source instanceof ServerPlayer p) use(p, true);
		return true;
	}

	private void use(ServerPlayer p, boolean hit) {
		if (state() == FALLING) return;
		switch (kind()) {
			case VENDING -> {
				if (hit) bang(p);
				else buy(p);
			}
			case PRESS -> {
				if (state() == BUSY) return;
				if (hit) {
					knock();
					play("block.copper.hit", 1, 0.7F);
				} else feed(p, p.getMainHandItem(), true);
			}
			case WHEEL -> spin(p);
			default -> crack(p);
		}
	}

	// ------------------------------------------------------------------ drinks

	private void buy(ServerPlayer p) {
		if (state() == STUCK) {
			tell(p, "stuck");
			play("block.dispenser.fail", 1, 0.8F);
			return;
		}
		if (state() == BUSY) return;
		ItemStack price = price();
		boolean has = p.getInventory().countItem(price.getItem()) >= price.getCount();
		if (has || !p.isCreative()) {
			if (!has) {
				tell(p, "price", price.getCount(), price.getHoverName());
				play("block.dispenser.fail", 1, 0.8F);
				return;
			}
			p.getInventory().clearOrCountMatchingItems(s -> s.is(price.getItem()), false, price.getCount(), p.inventoryMenu.getCraftSlots());
			p.inventoryMenu.broadcastChanges();
		}
		user = p.getUUID();
		entityData.set(NUMBER, random.nextInt(2));
		hits = 0;
		play("item.bundle.insert", 1, 1);
		play("block.copper_trapdoor.close", 1, 1.4F);
		state(BUSY);
	}

	private void vending(ServerLevel level, int t) {
		if (state() != BUSY) {
			if (state() == STUCK && t % 30 == 12) {
				knock();
				play("block.piston.contract", 0.4F, 1.8F);
				particles(ParticleTypes.SMOKE, position().add(0, 2.6, 0), 4, 0.2, 0.01);
			}
			return;
		}
		if (t % 7 == 3 && t < VENDS - 8) {
			knock();
			play("block.copper.step", 0.9F, 0.6F + t * 0.02F);
			play("block.chain.step", 0.9F, 0.8F);
		}
		if (t == 26 && random.nextInt(4) == 0) {
			hits = 2 + random.nextInt(2);
			play("block.piston.extend", 0.8F, 0.6F);
			play("block.dispenser.fail", 1, 0.6F);
			ServerPlayer p = level.getServer().getPlayerList().getPlayer(user == null ? new UUID(0, 0) : user);
			if (p != null) tell(p, "stuck");
			state(STUCK);
			return;
		}
		if (t < VENDS) return;
		pour(1);
		stock();
		state(IDLE);
	}

	/** A can rolls out at the bottom. */
	private void pour(int count) {
		Vec3 at = position().add(front().scale(kind().deep / 2 + 0.2)).add(0, 0.35, 0);
		for (int i = 0; i < count; i++) {
			ItemStack can = Stuff.fresh((number() + i) % 2 == 0 ? Stuff.BEER : Stuff.WHITE_MONSTER, random);
			ItemEntity item = new ItemEntity(level(), at.x, at.y, at.z, can);
			item.setDeltaMovement(front().scale(0.16).add(random.nextGaussian() * 0.03, 0.06, random.nextGaussian() * 0.03));
			item.setPickUpDelay(12);
			level().addFreshEntity(item);
		}
		play("block.copper.fall", 1.2F, 1.5F);
		play("block.barrel.open", 0.8F, 1.6F);
		play("block.note_block.bell", 0.8F, 1.6F);
	}

	private void bang(ServerPlayer p) {
		knock();
		play("entity.iron_golem.damage", 0.8F, 1.1F);
		play("block.copper.hit", 1.2F, 0.6F);
		particles(ParticleTypes.CRIT, p.getEyePosition().add(p.getLookAngle().scale(1.6)), 8, 0.2, 0.2);
		if (state() == STUCK && --hits <= 0) {
			// It feels guilty and adds one.
			boolean two = random.nextInt(3) == 0;
			pour(two ? 2 : 1);
			tell(p, two ? "two" : "works");
			stock();
			state(IDLE);
		} else if (state() == IDLE && random.nextInt(40) == 0) {
			pour(1);
			tell(p, "free");
		}
	}

	// ------------------------------------------------------------------ rubbish

	private void feed(@Nullable ServerPlayer p, ItemStack stack, boolean one) {
		if (state() == BUSY) return;
		if (stack.isEmpty()) {
			if (p != null) tell(p, "feed", FILL - inside.size());
			return;
		}
		int take = p != null && p.isShiftKeyDown() ? Math.min(stack.getCount(), FILL - inside.size()) : one ? 1 : Math.min(stack.getCount(), FILL - inside.size());
		for (int i = 0; i < take; i++) inside.add(stack.copyWithCount(1));
		particles(new ItemParticleOption(ParticleTypes.ITEM, net.minecraft.world.item.ItemStackTemplate.fromNonEmptyStack(stack.copyWithCount(1))), position().add(0, 2.6, 0), 8, 0.2, 0.08);
		stack.shrink(take);
		StringBuilder text = new StringBuilder();
		for (ItemStack s : inside) text.append(text.isEmpty() ? "" : ",").append(BuiltInRegistries.ITEM.getKey(s.getItem()));
		entityData.set(TEXT, text.toString());
		entityData.set(NUMBER, inside.size());
		play("block.decorated_pot.insert", 1, 0.7F + inside.size() * 0.06F);
		play("block.copper.step", 1, 0.8F);
		if (p != null && inside.size() < FILL) tell(p, "count", inside.size(), FILL);
		if (inside.size() < FILL) return;
		play("block.iron_door.close", 1.2F, 0.6F);
		play("block.piston.extend", 1, 0.5F);
		state(BUSY);
	}

	private void press(ServerLevel level, int t) {
		if (state() == IDLE) {
			if (tickCount % 4 != 0) return;
			// Whatever is thrown at it goes in.
			for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, getBoundingBox().inflate(0.35, 0.6, 0.35), i -> i.isAlive() && i.tickCount > 6 && !i.entityTags().contains("lockout_pressed"))) {
				if (state() != IDLE) break;
				ItemStack stack = item.getItem().copy();
				feed(null, stack, false);
				if (stack.isEmpty()) item.discard();
				else item.setItem(stack);
			}
			return;
		}
		if (t == 16 || t == 34 || t == 52) {
			knock();
			play("block.anvil.land", 1.3F, t == 52 ? 0.5F : 0.7F);
			play("item.mace.smash_ground", 1, 0.8F);
			play("block.gravel.break", 1.2F, 0.6F);
			for (ItemStack s : inside) particles(new ItemParticleOption(ParticleTypes.ITEM, net.minecraft.world.item.ItemStackTemplate.fromNonEmptyStack(s)), position().add(0, 1.1, 0), 5, 0.5, 0.15);
			level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, getX(), getY() + 1, getZ(), 6, 0.9, 0.3, 0.9, 0.02);
		}
		if (t == 64) play("block.fire.extinguish", 0.8F, 0.6F);
		if (t % 8 == 4 && t < 60) play("block.piston.contract", 0.6F, 0.5F);
		if (t < PRESSING) return;
		double worth = 0;
		for (ItemStack s : inside) worth += worth(s);
		// Luck counts a little too, otherwise nobody would press dirt.
		worth *= 0.75 + random.nextDouble() * 0.5;
		int tier = random.nextInt(14) == 0 ? 2 : worth < 9 ? 0 : worth < 24 ? 1 : worth < 62 ? 2 : 3;
		Vec3 at = position().add(front().scale(kind().deep / 2 + 0.75));
		Machine cube = drop(level, Kind.CUBE, at.add(0, 0.6, 0), 0, getYRot());
		if (cube != null) {
			cube.entityData.set(TEXT, entityData.get(TEXT));
			cube.entityData.set(NUMBER, tier);
			cube.setDeltaMovement(front().scale(0.22).add(0, 0.12, 0));
		}
		play("block.iron_door.open", 1.2F, 0.7F);
		play("block.barrel.open", 1, 0.7F);
		inside.clear();
		entityData.set(TEXT, "");
		entityData.set(NUMBER, 0);
		state(IDLE);
	}

	/** About as much as it takes to get it. */
	private static double worth(ItemStack stack) {
		String id = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
		double v = id.contains("netherite") ? 30 : id.contains("diamond") ? 10 : id.contains("emerald") ? 6 : id.contains("totem") || id.contains("elytra") || id.contains("nether_star") ? 40
				: id.contains("ender_") || id.contains("blaze") || id.contains("enchanted_golden") ? 7 : id.contains("obsidian") || id.contains("golden_apple") ? 6 : id.contains("gold") ? 3.5
				: id.contains("iron") || id.contains("shulker") ? 3 : id.contains("lapis") || id.contains("redstone") || id.contains("copper") || id.contains("quartz") ? 1.4
				: id.contains("cooked") || id.equals("bread") || id.contains("leather") || id.contains("book") ? 1.4 : id.contains("dirt") || id.contains("cobble") || id.contains("stone") || id.contains("sand") || id.contains("seeds") || id.equals("stick") ? 0.35 : 0.9;
		if (id.endsWith("_block") && v >= 3) v *= 6;
		if (stack.isEnchanted()) v += 6;
		return v;
	}

	private static final List<String> SCRAP = List.of("coal 4", "stick 6", "iron_nugget 9", "bone_meal 5", "bread 1", "arrow 4", "torch 5", "string 2", "clay_ball 6", "charcoal 3", "apple 1", "poisonous_potato 1", "leather_boots 1", "copper_ingot 3");

	/** Three hits and it bursts. */
	private void crack(ServerPlayer p) {
		if (isRemoved()) return;
		knock();
		hits++;
		ServerLevel level = (ServerLevel) level();
		for (String id : list()) {
			ItemStack s = new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse(id)));
			if (!s.isEmpty()) particles(new ItemParticleOption(ParticleTypes.ITEM, net.minecraft.world.item.ItemStackTemplate.fromNonEmptyStack(s)), position().add(0, 0.5, 0), hits < 3 ? 2 : 8, 0.3, 0.12);
		}
		play("block.copper.hit", 1, 0.8F + hits * 0.2F);
		play("block.gravel.hit", 1, 0.8F);
		if (hits < 3) return;
		int tier = number();
		play("entity.item.break", 1.2F, 0.7F);
		play(tier >= 2 ? "entity.player.levelup" : "block.vault.eject_item", 1, tier >= 2 ? 1.2F : 0.9F);
		if (tier >= 2) particles(ParticleTypes.TOTEM_OF_UNDYING, position().add(0, 0.5, 0), 50, 0.3, 0.4);
		for (int i = 0; i < Math.max(1, tier); i++) {
			ItemEntity item = new ItemEntity(level, getX(), getY() + 0.4, getZ(), tier == 0 ? Gifts.parse(SCRAP.get(random.nextInt(SCRAP.size()))) : Gifts.roll(Math.max(1, tier - i), random));
			item.setDeltaMovement(random.nextGaussian() * 0.05, 0.28, random.nextGaussian() * 0.05);
			item.addTag("lockout_pressed");
			level.addFreshEntity(item);
		}
		discard();
	}

	// ------------------------------------------------------------------ luck

	private void spin(ServerPlayer p) {
		if (state() == BUSY) return;
		int n = used.getOrDefault(p.getUUID(), 0);
		if (n >= SPINS) {
			tell(p, "no_spins");
			play("block.dispenser.fail", 1, 0.8F);
			return;
		}
		used.put(p.getUUID(), n + 1);
		user = p.getUUID();
		// Where in the field it stops is luck as well: sometimes only just.
		entityData.set(NUMBER, random.nextInt(FIELDS) << 8 | 1 + random.nextInt(255));
		turned = Math.floor(turned % 360 / (360.0 / FIELDS));
		tell(p, "spins", SPINS - n - 1);
		play("entity.breeze.slide", 1.2F, 0.8F);
		state(BUSY);
	}

	private void wheel(ServerLevel level, int t) {
		if (state() != BUSY) return;
		// The same sum as on the screens, so that every tick of the pointer is heard when it is seen.
		double peg = Math.floor((angle(lastAngle, number(), t) + 180.0 / FIELDS) / (360.0 / FIELDS));
		if (peg != turned) {
			play("block.wooden_button.click_on", 1.6F, 1.2F);
			play("block.note_block.hat", 1.2F, 1.4F);
		}
		turned = peg;
		if (t == SPIN - 13) {
			play("block.note_block.bell", 1.4F, 1.2F);
			play("block.note_block.chime", 1.4F, 1.6F);
		}
		if (t < SPIN) return;
		lastAngle = angle(lastAngle, number(), SPIN) % 360;
		state(IDLE);
		List<String> fields = new ArrayList<>(list());
		int at = number() >> 8;
		if (at >= fields.size()) return;
		Field field = POOL.get(Integer.parseInt(fields.get(at)));
		ServerPlayer p = level.getServer().getPlayerList().getPlayer(user == null ? new UUID(0, 0) : user);
		if (p == null || !p.isAlive() || p.level() != level) return;
		tell(p, "field." + field.id);
		happen(level, p, field);
		// What has come once makes room for something new of the same kind.
		List<Integer> rest = new ArrayList<>();
		for (int i = 0; i < POOL.size(); i++) if (POOL.get(i).good == field.good && !fields.contains("" + i) && !rare(i)) rest.add(i);
		fields.set(at, "" + rest.get(random.nextInt(rest.size())));
		entityData.set(TEXT, String.join(",", fields));
	}

	private void give(ServerPlayer p, String... items) {
		// It comes flying out of the middle of the wheel.
		for (String i : items) {
			ItemStack stack = i.startsWith("lockout:") ? Stuff.fresh(i.contains("beer") ? Stuff.BEER : Stuff.WHITE_MONSTER, random) : Gifts.parse(i);
			Vec3 at = position().add(0, 3.8, 0).add(front().scale(0.8));
			ItemEntity item = new ItemEntity(level(), at.x, at.y, at.z, stack);
			Vec3 to = p.position().subtract(at);
			item.setDeltaMovement(to.x * 0.055 + random.nextGaussian() * 0.02, 0.2, to.z * 0.055 + random.nextGaussian() * 0.02);
			level().addFreshEntity(item);
		}
		play("entity.player.levelup", 0.8F, 1.3F);
		particles(ParticleTypes.TOTEM_OF_UNDYING, position().add(0, 3.8, 0).add(front().scale(0.6)), 40, 0.8, 0.3);
	}

	private void happen(ServerLevel level, ServerPlayer p, Field field) {
		Vec3 at = p.position();
		if (!field.good) play("entity.wither.ambient", 0.6F, 1.6F);
		switch (field.id) {
			case "diamonds" -> give(p, "diamond 3");
			case "pearls" -> give(p, "ender_pearl 4");
			case "iron" -> give(p, "iron_ingot 12");
			case "apple" -> give(p, "golden_apple 2");
			case "steak" -> give(p, "cooked_beef 16");
			case "drinks" -> give(p, "lockout:beer", "lockout:white_monster");
			case "totem" -> give(p, "totem_of_undying 1");
			case "blaze" -> give(p, "blaze_rod 3");
			case "rockets" -> give(p, "elytra 1", "firework_rocket 12");
			case "jackpot" -> give(p, "gold_ingot 16", "diamond 5", "enchanted_golden_apple 1", "emerald 8");
			case "heal" -> {
				p.setHealth(p.getMaxHealth());
				p.getFoodData().eat(20, 1);
				p.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 1200, 1));
				particles(ParticleTypes.HEART, at.add(0, 1.4, 0), 20, 0.6, 0);
				play("entity.player.levelup", 1, 1);
			}
			case "levels" -> {
				p.giveExperienceLevels(10);
				play("entity.player.levelup", 1, 1);
			}
			case "speed" -> p.addEffect(new MobEffectInstance(MobEffects.SPEED, 1800, 2));
			case "wolves" -> {
				for (int i = 0; i < 2; i++) {
					var wolf = around(EntityTypes.WOLF, p, 2);
					if (wolf != null) wolf.tame(p);
				}
			}
			case "tnt" -> {
				for (int i = 0; i < 4; i++) {
					var tnt = EntityTypes.TNT.create(level, EntitySpawnReason.EVENT);
					if (tnt == null) continue;
					double a = Math.PI / 2 * i;
					tnt.snapTo(at.x + Math.cos(a) * 2, at.y + 1, at.z + Math.sin(a) * 2, 0, 0);
					tnt.setFuse(50 + i * 6);
					level.addFreshEntity(tnt);
				}
				play("entity.tnt.primed", 1.4F, 1);
			}
			case "chickens" -> {
				for (int i = 0; i < 30; i++) {
					Entity e = EntityTypes.CHICKEN.create(level, EntitySpawnReason.EVENT);
					if (e == null) continue;
					e.snapTo(at.x + random.nextGaussian() * 5, at.y + 9 + random.nextDouble() * 12, at.z + random.nextGaussian() * 5, random.nextFloat() * 360, 0);
					if (level.noCollision(e)) level.addFreshEntity(e);
				}
				play("entity.chicken.hurt", 1.5F, 0.8F);
			}
			case "zombies" -> {
				for (int i = 0; i < 5; i++) {
					Mob z = around(EntityTypes.ZOMBIE, p, 5);
					if (z != null) z.setTarget(p);
				}
			}
			case "creeper" -> {
				Mob c = around(EntityTypes.CREEPER, p, 4);
				if (c != null) c.setTarget(p);
				c = around(EntityTypes.CREEPER, p, 4);
				if (c != null) c.setTarget(p);
			}
			case "lightning" -> {
				var bolt = EntityTypes.LIGHTNING_BOLT.create(level, EntitySpawnReason.EVENT);
				if (bolt != null) {
					bolt.snapTo(at.x, at.y, at.z, 0, 0);
					level.addFreshEntity(bolt);
				}
			}
			case "launch" -> {
				dev.lockout.game.Abilities.push(p, new Vec3(0, 2.6, 0));
				play("entity.breeze.jump", 1.6F, 0.7F);
			}
			case "potato" -> give(p, "poisonous_potato 1");
			case "anvils" -> {
				for (int i = 0; i < 12; i++) {
					BlockPos pos = BlockPos.containing(at.x + random.nextGaussian() * 2.6, at.y + 14 + i, at.z + random.nextGaussian() * 2.6);
					if (!level.getBlockState(pos).isAir() || i == 0 && !level.canSeeSky(p.blockPosition())) continue;
					var anvil = net.minecraft.world.entity.item.FallingBlockEntity.fall(level, pos, Blocks.ANVIL.defaultBlockState());
					anvil.setHurtsEntities(2, 30);
					anvil.dropItem = false;
				}
			}
			case "hunger" -> {
				p.getFoodData().setFoodLevel(2);
				p.addEffect(new MobEffectInstance(MobEffects.HUNGER, 400, 1));
			}
			case "cobwebs" -> {
				for (BlockPos pos : BlockPos.betweenClosed(p.blockPosition().offset(-1, 0, -1), p.blockPosition().offset(1, 1, 1))) {
					if (level.getBlockState(pos).canBeReplaced() && level.getFluidState(pos).isEmpty()) level.setBlock(pos, Blocks.COBWEB.defaultBlockState(), 3);
				}
			}
			case "half" -> {
				p.setHealth(1);
				play("entity.player.hurt", 1, 0.8F);
			}
			default -> p.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 400, 0));
		}
	}

	private <T extends Mob> @Nullable T around(EntityType<T> type, ServerPlayer p, double far) {
		ServerLevel level = p.level();
		for (int i = 0; i < 12; i++) {
			double a = random.nextDouble() * Math.PI * 2;
			BlockPos pos = Run.ground(level, (int) Math.floor(p.getX() + Math.cos(a) * far), (int) Math.floor(p.getZ() + Math.sin(a) * far), p.getBlockY(), 4, 5);
			if (pos == null) continue;
			T mob = type.create(level, EntitySpawnReason.EVENT);
			if (mob == null) return null;
			mob.snapTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, random.nextFloat() * 360, 0);
			mob.finalizeSpawn(level, level.getCurrentDifficultyAt(pos), EntitySpawnReason.EVENT, null);
			level.addFreshEntity(mob);
			particles(ParticleTypes.POOF, mob.position().add(0, 0.8, 0), 16, 0.4, 0.05);
			return mob;
		}
		return null;
	}

	// ------------------------------------------------------------------ event

	/** It comes down next to the players. Where several stand together one is enough. */
	static final class Arrival extends Run {
		private final Kind kind;
		private final List<Vec3> spots = new ArrayList<>();
		private final List<ServerLevel> levels = new ArrayList<>();

		Arrival(Kind kind) {
			this.kind = kind;
		}

		@Override
		protected void start() {
			for (ServerPlayer p : players()) {
				ServerLevel level = p.level();
				boolean near = false;
				for (int i = 0; i < spots.size(); i++) near |= levels.get(i) == level && spots.get(i).distanceTo(p.position()) < 40;
				if (near) continue;
				BlockPos spot = place(p);
				if (spot == null) continue;
				double high = 0;
				BlockPos.MutableBlockPos up = spot.mutable();
				while (high < 60 && (level.getBlockState(up).getCollisionShape(level, up).isEmpty() || level.getBlockState(up).is(BlockTags.LEAVES))) {
					up.move(0, 1, 0);
					high++;
				}
				Vec3 at = Vec3.atBottomCenterOf(spot);
				spots.add(at);
				levels.add(level);
				Vec3 to = p.position().subtract(at);
				Machine.drop(level, kind, at, Math.max(1, high - kind.high), (float) Math.toDegrees(Math.atan2(-to.x, to.z)));
			}
		}

		/** Flat enough and with room on all sides. */
		private BlockPos place(ServerPlayer p) {
			ServerLevel level = p.level();
			BlockPos best = null;
			int worst = Integer.MAX_VALUE, r = (int) Math.ceil(kind.wide / 2);
			for (int i = 0; i < 40; i++) {
				BlockPos pos = spot(p, 5 + kind.wide / 2, 9 + kind.wide);
				if (pos == null) continue;
				int bad = 0;
				for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) {
					BlockPos at = pos.offset(x, 0, z);
					if (!level.getBlockState(at).getCollisionShape(level, at).isEmpty()) bad += 4;
					if (level.getBlockState(at.below()).getCollisionShape(level, at.below()).isEmpty()) bad++;
					for (int y = 1; y < kind.high; y++) if (!level.getBlockState(at.above(y)).getCollisionShape(level, at.above(y)).isEmpty() && !level.getBlockState(at.above(y)).is(BlockTags.LEAVES)) bad += 3;
				}
				if (bad >= worst) continue;
				worst = bad;
				best = pos;
				if (bad == 0) break;
			}
			return best;
		}
	}

	static List<EventDef> events() {
		Catalog.Group g = new Catalog.Group("loot");
		g.add("vending", "lockout:beer", "good", 2, 45, 1.2, "", Scene::grounded, () -> new Arrival(Kind.VENDING));
		g.add("trash_press", "piston", "good", 2, 60, 1.2, "", Scene::grounded, () -> new Arrival(Kind.PRESS));
		g.add("fortune_wheel", "clock", "mixed", 2, 60, 1.3, "", Scene::grounded, () -> new Arrival(Kind.WHEEL));
		return g.list;
	}
}
