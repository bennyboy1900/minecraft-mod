package dev.lockout.events;

import dev.lockout.Lockout;
import dev.lockout.game.Abilities;
import dev.lockout.game.Marks;
import dev.lockout.game.Match;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stat;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * One occurrence of an event. Subclasses only describe what happens. Attribute changes, temporary entities and blocks
 * go through the helpers here and are taken back by {@link #finish()}, no matter how the event ends.
 */
public abstract class Run {
	/** Entities with this tag belong to an event and vanish when it is over or the world is loaded again. */
	public static final String TAG = "lockout_event";
	/** Everything that currently belongs to an event. Whatever carries the tag but is missing here outlived its event. */
	private static final Set<UUID> ALIVE = new HashSet<>();

	public static boolean orphan(Entity entity) {
		return entity.entityTags().contains(TAG) && !ALIVE.contains(entity.getUUID());
	}

	/** For things that fly around after their event is long over. */
	static void guard(Entity entity) {
		ALIVE.add(entity.getUUID());
	}

	static void unguard(Entity entity) {
		ALIVE.remove(entity.getUUID());
	}

	protected EventsMode mode;
	protected Match match;
	protected RandomSource random;
	protected EventDef def;
	/** Ticks since the event began. */
	protected int time;
	protected int length;
	/** 0.6 calm, 1 normal, 1.5 wild */
	protected double power;
	/** Sent to all clients along with the event. */
	protected final CompoundTag data = new CompoundTag();
	private final Set<Holder<Attribute>> touched = new LinkedHashSet<>();
	private final List<Entity> entities = new ArrayList<>();
	private final Map<LivingEntity, Set<Holder<Attribute>>> changed = new HashMap<>();
	/** A number per player, for whatever the event counts. */
	private final Map<UUID, Integer> numbers = new HashMap<>();
	private final Map<UUID, Integer> gauges = new HashMap<>();
	private final Map<UUID, Boolean> sneaking = new HashMap<>();
	private final Map<UUID, Integer> swings = new HashMap<>();
	private final Set<UUID> winners = new HashSet<>();

	final void init(EventsMode mode, Match match, EventDef def, double power) {
		this.mode = mode;
		this.match = match;
		this.def = def;
		this.power = power;
		this.length = def.seconds() * 20;
		this.random = match.server.overworld().getRandom();
	}

	// ---- what an event can do

	/** During the announcement. Used to choose places and to show where danger will be. */
	protected void warn(int ticksLeft) {
	}

	protected void start() {
	}

	protected void tick() {
	}

	/** Once per tick for every playing player. */
	protected void tick(ServerPlayer player) {
	}

	/** A player joined, respawned or changed dimension while the event runs; also called for everyone at the start. */
	protected void join(ServerPlayer player) {
	}

	/** A player leaves the game. Whatever still belongs to them has to go into their pockets now. */
	protected void leave(ServerPlayer player) {
	}

	/** Regular or early end. Players are still there, attributes are already back to normal. */
	protected void stop() {
	}

	/** True while everybody sits at a menu of this event. The world, all players and all other events wait. */
	protected boolean halts() {
		return false;
	}

	/** Once per tick instead of everything else while {@link #halts()}. */
	protected void ponder() {
	}

	/** Extra data for one viewer. */
	protected void write(ServerPlayer viewer, CompoundTag tag) {
	}

	// ---- questions of the game, same meaning as in Mode

	protected float damageTaken(ServerPlayer player, DamageSource source, float amount) {
		return amount;
	}

	/** How hard any creature is thrown by a hit. */
	protected double knockback(LivingEntity victim, DamageSource source, double power) {
		return power;
	}

	protected float damageDealt(ServerPlayer player, LivingEntity victim, DamageSource source, float amount) {
		return amount;
	}

	/** Any creature is hit, by whatever. Asked last, players included. */
	protected float harm(LivingEntity victim, DamageSource source, float amount) {
		return amount;
	}

	/** A creature has been hurt and lives on. */
	protected void harmed(LivingEntity victim, DamageSource source, float taken) {
	}

	/** A player hits something with whatever is in the hand, even if it can not be hurt. */
	protected void struck(ServerPlayer player, Entity target) {
	}

	/** Something in the pockets has just been moved, or another slot is in the hand. */
	protected void inventory(ServerPlayer player) {
	}

	/** Nothing that is picked up may land in this slot. */
	protected boolean reserves(ServerPlayer player, int slot) {
		return false;
	}

	/** Before a player dies and drops everything. A totem may still save them. */
	protected void dying(ServerPlayer player, DamageSource source) {
	}

	/** What a crafting grid is about to offer. */
	protected ItemStack crafted(ServerPlayer player, net.minecraft.world.item.crafting.CraftingRecipe recipe, ItemStack result) {
		return result;
	}

	protected void hurt(ServerPlayer player, DamageSource source, float amount) {
	}

	protected void kill(ServerPlayer player, LivingEntity victim) {
	}

	/** Any creature dies, players included. */
	protected void fallen(LivingEntity victim) {
	}

	/** One click of the attack button. Unlike {@link #swung}, fast clicks count one by one. */
	protected void punch(ServerPlayer player) {
	}

	/** True if nobody may throw things away from the announcement to the end. */
	protected boolean holdsItems() {
		return false;
	}

	protected void eat(ServerPlayer player, ItemStack food) {
	}

	protected void stat(ServerPlayer player, Stat<?> stat, int amount) {
	}

	protected void broken(ServerPlayer player, BlockPos pos, BlockState state) {
	}

	protected List<ItemStack> drops(ServerPlayer player, BlockState state, BlockPos pos, List<ItemStack> drops) {
		return drops;
	}

	protected double visibility(ServerPlayer player) {
		return 1;
	}

	protected float healing(ServerPlayer player, float amount) {
		return amount;
	}

	protected boolean allowUse(ServerPlayer player, ItemStack stack) {
		return true;
	}

	/** @param block what is clicked, air if the item is used on nothing */
	protected boolean allowUse(ServerPlayer player, ItemStack stack, BlockState block) {
		return allowUse(player, stack);
	}

	protected boolean allowBreak(ServerPlayer player) {
		return true;
	}

	protected boolean allowPlace(ServerPlayer player) {
		return true;
	}

	/** A player has put a block somewhere. @param face the side that was clicked */
	protected void placed(ServerPlayer player, BlockPos pos, ItemStack stack, net.minecraft.core.Direction face) {
	}

	protected int experience(ServerPlayer player, int amount) {
		return amount;
	}

	protected float exhaustion(ServerPlayer player, float amount) {
		return amount;
	}

	protected int durability(ServerPlayer player, int amount) {
		return amount;
	}

	/** Right-click on a block. @return true if that was all, false to let the game go on with it */
	protected boolean useBlock(ServerPlayer player, BlockPos pos) {
		return false;
	}

	protected void interact(ServerPlayer player, Entity entity, ItemStack used) {
	}

	/** Something only the client knows: swing, sneak or an answer. */
	protected void action(ServerPlayer player, String what, int value) {
	}

	// ---- helpers

	protected List<ServerPlayer> players() {
		return match.playing().stream().filter(LivingEntity::isAlive).toList();
	}

	protected void each(Consumer<ServerPlayer> action) {
		players().forEach(action);
	}

	protected int left() {
		return length - time;
	}

	protected boolean every(int ticks) {
		return time % ticks == 0;
	}

	protected void attribute(ServerPlayer player, Holder<Attribute> attribute, double amount, AttributeModifier.Operation operation) {
		touched.add(attribute);
		Match.modifier(player, attribute, "event_" + def.id(), amount, operation);
	}

	protected void add(ServerPlayer player, Holder<Attribute> attribute, double amount) {
		attribute(player, attribute, amount, AttributeModifier.Operation.ADD_VALUE);
	}

	/** @param factor 1 for unchanged */
	protected void multiply(ServerPlayer player, Holder<Attribute> attribute, double factor) {
		attribute(player, attribute, factor - 1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
	}

	/** Damage by the event itself. It can kill, unless the host chose calm. */
	protected void hurtBy(ServerPlayer player, DamageSource source, double amount) {
		mode.gentle(player, source, amount);
	}

	/** Mistakes of a player in this event. */
	private final Map<UUID, Integer> mistakes = new HashMap<>();

	protected int mistakes(ServerPlayer player) {
		return mistakes.getOrDefault(player.getUUID(), 0);
	}

	/**
	 * Punishes a mistake, every time harder than the time before. The screen of the player says what it cost and what the next one will.
	 *
	 * @param base   damage of the first mistake
	 * @param growth share of the base that is added with every further one
	 */
	protected void punish(ServerPlayer player, double base, double growth) {
		int before = mistakes.merge(player.getUUID(), 1, Integer::sum) - 1;
		float health = player.getHealth() + player.getAbsorptionAmount();
		mode.punish(player, base * power * (1 + growth * before), EventsMode.MISTAKE);
		CompoundTag tag = new CompoundTag();
		// Half hearts that are gone from the bar, which rounds up. Resistance, a totem or an almost empty bar make it less than the price.
		float left = player.getHealth() + player.getAbsorptionAmount();
		if (left < health) tag.putInt("lost", Math.max(1, Mth.ceil(health) - Mth.ceil(left)));
		tag.putDouble("next", base * power * (1 + growth * (before + 1)));
		show(player, "mistake", tag);
	}

	/** Damage of an event that has announced itself as deadly. */
	protected void deadly(ServerPlayer player, double amount) {
		mode.punish(player, amount * Math.min(1.2, power), EventsMode.DISASTER);
	}

	/** Adds to the movement. Only the client knows how fast its player really is, so it does the sum. */
	protected void push(ServerPlayer player, Vec3 motion) {
		CompoundTag tag = new CompoundTag();
		tag.putDouble("x", motion.x);
		tag.putDouble("y", motion.y);
		tag.putDouble("z", motion.z);
		show(player, "push", tag);
	}

	protected void launch(ServerPlayer player, Vec3 motion) {
		Abilities.push(player, motion);
	}

	protected void push(Entity entity, Vec3 motion) {
		if (entity instanceof ServerPlayer player) push(player, motion);
		else {
			entity.setDeltaMovement(entity.getDeltaMovement().add(motion));
			entity.needsSync = true;
		}
	}

	/** No fall hurts at all for so long. */
	protected void featherLanding(ServerPlayer player, int ticks) {
		mode.featherLanding(player, ticks);
	}

	/** Falls caused by this event do not kill for the given time. */
	protected void softLanding(ServerPlayer player, int ticks) {
		mode.softLanding(player, ticks);
	}

	/** From here on every fall counts in full, whatever an earlier event has promised. */
	protected void hardLanding(ServerPlayer player) {
		mode.hardLanding(player);
	}

	/** The fall was meant to be survived with skill, and that did not work out. */
	protected float splat(ServerPlayer player, float amount) {
		if (match.settings.get("event_intensity").equals("calm")) return spare(player, amount);
		Inventory inv = player.getInventory();
		for (int i = 0; i < inv.getContainerSize(); i++) if (Marks.borrowed(inv.getItem(i))) inv.setItem(i, ItemStack.EMPTY);
		return Math.max(amount, 1000);
	}

	/** Real TNT that stays real, even when the event is over. */
	protected void tnt(ServerLevel level, Vec3 at, int fuse) {
		release(EntityTypes.TNT, level, at, t -> t.setFuse(fuse));
		sound(level, at, SoundEvents.TNT_PRIMED, 1.5F, 1);
	}

	protected static void particles(ServerLevel level, ParticleOptions type, Vec3 at, int count, double spread, double speed) {
		level.sendParticles(type, at.x, at.y, at.z, count, spread, spread, spread, speed);
	}

	/** Visible from far away. */
	protected static void farParticles(ServerLevel level, ParticleOptions type, Vec3 at, int count, double spread, double speed) {
		level.sendParticles(type, true, true, at.x, at.y, at.z, count, spread, spread, spread, speed);
	}

	protected static ParticleOptions dust(BlockState state) {
		return new BlockParticleOption(ParticleTypes.BLOCK, state);
	}

	protected static void sound(ServerLevel level, Vec3 at, SoundEvent sound, float volume, float pitch) {
		if (sound == null) return;
		level.playSound(null, at.x, at.y, at.z, sound, SoundSource.AMBIENT, volume, pitch);
	}

	protected static void sound(ServerLevel level, Vec3 at, Holder<SoundEvent> sound, float volume, float pitch) {
		sound(level, at, sound.value(), volume, pitch);
	}

	protected static void sound(Entity at, Holder<SoundEvent> sound, float volume, float pitch) {
		sound(at, sound.value(), volume, pitch);
	}

	/** Sounds of blocks, which have no constants of their own. */
	protected static SoundEvent named(String id) {
		return BuiltInRegistries.SOUND_EVENT.getValue(Identifier.parse(id));
	}

	protected static void sound(Entity at, SoundEvent sound, float volume, float pitch) {
		sound((ServerLevel) at.level(), at.position(), sound, volume, pitch);
	}

	protected void say(ServerPlayer player, String key, Object... args) {
		player.sendOverlayMessage(Component.translatable("event.lockout." + def.id() + "." + key, args).withColor(0xFFC83D));
	}

	/** Gone here, there at once: where the player looks, as far as nothing is in the way, and always with room to stand in. */
	protected boolean blink(ServerPlayer player, double reach) {
		ServerLevel level = player.level();
		Vec3 eye = player.getEyePosition(), look = player.getLookAngle(), before = player.position(), target = null;
		var body = player.getDimensions(net.minecraft.world.entity.Pose.STANDING);
		BlockHitResult hit = level.clip(new ClipContext(eye, eye.add(look.scale(reach)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
		double free = hit.getType() == HitResult.Type.MISS ? reach : Math.sqrt(hit.getLocation().distanceToSqr(eye));
		if (hit.getType() != HitResult.Type.MISS) {
			// On top of the block that was aimed at, if that is where the eyes were going.
			Vec3 top = Vec3.atBottomCenterOf(hit.getBlockPos().above());
			if (level.getBlockState(hit.getBlockPos().above()).getCollisionShape(level, hit.getBlockPos().above()).isEmpty() && level.noCollision(player, body.makeBoundingBox(top))) target = top;
		}
		for (double d = free; d > 1 && target == null; d -= 0.4) {
			Vec3 at = eye.add(look.scale(d)).add(0, -player.getEyeHeight(), 0);
			for (double up = 0; up <= player.getEyeHeight() + 0.2 && target == null; up += 0.4) {
				if (level.noCollision(player, body.makeBoundingBox(at.add(0, up, 0)))) target = at.add(0, up, 0);
			}
		}
		if (target == null || target.distanceToSqr(before) < 1) return false;
		sound(player, SoundEvents.PLAYER_TELEPORT, 0.8F, 1.3F);
		for (double d = 0; d < 1; d += 0.05) particles(level, ParticleTypes.REVERSE_PORTAL, before.lerp(target, d).add(0, body.height() * 0.5, 0), 3, 0.15, 0.02);
		player.stopRiding();
		player.teleportTo(target.x, target.y, target.z);
		player.fallDistance = 0;
		softLanding(player, 80);
		particles(level, ParticleTypes.PORTAL, target.add(0, body.height() * 0.5, 0), 40, 0.4, 0.5);
		sound(player, SoundEvents.PLAYER_TELEPORT, 0.8F, 1.6F);
		show(player, "blink", new CompoundTag());
		return true;
	}

	/** Tells the player how long a power needs until it can be used again. */
	protected void cooldown(ServerPlayer player, String power, int ticks) {
		CompoundTag tag = new CompoundTag();
		tag.putString("power", power);
		tag.putInt("ticks", ticks);
		show(player, "cooldown", tag);
	}

	/** A one-off happening for the client side of this event. */
	protected void show(ServerPlayer player, String what, CompoundTag tag) {
		tag.putString("id", def.id());
		tag.putString("what", what);
		match.effect(player, "event", tag);
	}

	protected void showAll(String what, CompoundTag tag) {
		match.online().forEach(p -> show(p, what, tag));
	}

	protected static CompoundTag at(Vec3 pos) {
		CompoundTag tag = new CompoundTag();
		tag.putDouble("x", pos.x);
		tag.putDouble("y", pos.y);
		tag.putDouble("z", pos.z);
		return tag;
	}

	protected int number(ServerPlayer player) {
		return numbers.getOrDefault(player.getUUID(), 0);
	}

	protected void number(ServerPlayer player, int value) {
		numbers.put(player.getUUID(), value);
	}

	protected int count(ServerPlayer player, int amount) {
		return numbers.merge(player.getUUID(), amount, Integer::sum);
	}

	/** A bar on the event card of one player. Only sent when it changes. */
	protected void gauge(ServerPlayer player, int value, int max) {
		Integer before = gauges.put(player.getUUID(), value);
		if (before != null && before == value) return;
		CompoundTag tag = new CompoundTag();
		tag.putInt("value", value);
		tag.putInt("max", max);
		show(player, "gauge", tag);
	}

	/** True in the tick in which the player starts to sneak. */
	protected boolean sneaked(ServerPlayer player) {
		boolean now = player.isShiftKeyDown();
		Boolean before = sneaking.put(player.getUUID(), now);
		return now && before != null && !before;
	}

	/** True for a single punch, not while a block is being mined. */
	protected boolean swung(ServerPlayer player) {
		if (!player.isSwinging()) return false;
		Integer before = swings.put(player.getUUID(), time);
		return before == null || time - before > 4;
	}

	protected boolean hasWon(ServerPlayer player) {
		return winners.contains(player.getUUID());
	}

	/** Rewards a player once. The event ends early when everybody has won. */
	protected void win(ServerPlayer player, int tier) {
		if (!winners.add(player.getUUID())) return;
		reward(player, tier);
		if (players().stream().allMatch(this::hasWon)) endNow();
	}

	/** Like a win, but having made it is all there is. */
	protected void passed(ServerPlayer player) {
		if (!winners.add(player.getUUID())) return;
		mode.succeeded(player);
		if (players().stream().allMatch(this::hasWon)) endNow();
	}

	/** True while this fall has to be survived with skill. No other event softens it. */
	protected boolean falls(ServerPlayer player) {
		return false;
	}

	/** Hit the ground without water. If something else has taken the fall away, it still counts. */
	protected void crash(ServerPlayer player) {
		if (player.isAlive() && !player.isCreative()) player.hurtServer(player.level(), player.damageSources().fall(), 1000);
	}

	/** Changes a creature until the event is over. */
	protected void change(LivingEntity entity, Holder<Attribute> attribute, double factor) {
		AttributeInstance instance = entity.getAttribute(attribute);
		if (instance == null) return;
		instance.addOrUpdateTransientModifier(new AttributeModifier(Lockout.id("event_" + def.id()), factor - 1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
		changed.computeIfAbsent(entity, e -> new HashSet<>()).add(attribute);
	}

	/** Forgets creatures that are gone. Only for what runs much longer than an event. */
	protected void tidy() {
		changed.keySet().removeIf(Entity::isRemoved);
	}

	protected boolean isChanged(LivingEntity entity) {
		return changed.containsKey(entity);
	}

	protected static List<Mob> monsters(ServerLevel level, Vec3 center, double radius) {
		return mobs(level, center, radius).stream().filter(m -> m instanceof Enemy).toList();
	}

	protected static List<Mob> mobs(ServerLevel level, Vec3 center, double radius) {
		return level.getEntitiesOfClass(Mob.class, AABB.ofSize(center, radius * 2, radius * 2, radius * 2), LivingEntity::isAlive);
	}

	protected <T> T choose(List<T> list) {
		return list.get(random.nextInt(list.size()));
	}

	/** Natural ground: what the world itself is made of, not what players have built. */
	protected static boolean natural(BlockState state) {
		return state.is(BlockTags.DIRT) || state.is(BlockTags.SAND) || state.is(BlockTags.BASE_STONE_OVERWORLD) || state.is(BlockTags.BASE_STONE_NETHER)
				|| state.is(BlockTags.SUBSTRATE_OVERWORLD) || state.is(Blocks.GRAVEL) || state.is(Blocks.SNOW_BLOCK) || state.is(Blocks.END_STONE)
				|| state.is(Blocks.SANDSTONE) || state.is(Blocks.CLAY) || state.is(Blocks.SOUL_SAND) || state.is(Blocks.CRIMSON_NYLIUM) || state.is(Blocks.WARPED_NYLIUM);
	}

	/** The block somebody stands on. */
	protected static BlockPos under(Entity entity) {
		return BlockPos.containing(entity.getX(), entity.getY() - 0.2, entity.getZ());
	}

	protected static Vec3 center(BlockPos pos) {
		return Vec3.atBottomCenterOf(pos);
	}

	/** Success of a challenge: sound, particles, message and a gift. */
	protected void reward(ServerPlayer player, int tier) {
		mode.succeeded(player);
		Gifts.give(player, tier, random);
	}

	protected void failed(ServerPlayer player) {
		show(player, "failed", new CompoundTag());
	}

	protected static BlockState state(String id) {
		return BuiltInRegistries.BLOCK.getValue(Identifier.parse(id)).defaultBlockState();
	}

	protected static Block block(String id) {
		return BuiltInRegistries.BLOCK.getValue(Identifier.parse(id));
	}

	protected void place(ServerLevel level, BlockPos pos, BlockState state, int ticks) {
		match.temp.put(level, pos, state, ticks);
	}

	/** For somebody who builds and digs. Everything he changes grows back. */
	Human.Hands hands() {
		return new Human.Hands() {
			@Override
			public void put(ServerLevel level, BlockPos pos, BlockState state) {
				place(level, pos, state, 900);
			}

			@Override
			public void take(ServerLevel level, BlockPos pos) {
				BlockState state = level.getBlockState(pos);
				particles(level, dust(state), Vec3.atCenterOf(pos), 24, 0.3, 0.05);
				state.getSounds(level).breakSound().ifPresent(s -> sound(level, Vec3.atCenterOf(pos), s, 1, 0.8F));
				place(level, pos, Blocks.AIR.defaultBlockState(), 900);
			}
		};
	}

	/** Lowest free block above ground near a height, or null when there is only air, water, lava or stone. */
	protected static BlockPos ground(ServerLevel level, int x, int z, int near, int up, int down) {
		for (int y = near + up; y >= near - down; y--) {
			BlockPos pos = new BlockPos(x, y, z);
			if (standable(level, pos)) return pos;
		}
		return null;
	}

	protected static boolean standable(ServerLevel level, BlockPos feet) {
		BlockState below = level.getBlockState(feet.below());
		return !below.getCollisionShape(level, feet.below()).isEmpty() && free(level, feet) && free(level, feet.above());
	}

	protected static boolean free(ServerLevel level, BlockPos pos) {
		return level.getBlockState(pos).getCollisionShape(level, pos).isEmpty() && level.getFluidState(pos).isEmpty();
	}

	/** Random standable place around a player, or null. What is in view counts first, nobody should miss the show. */
	protected BlockPos spot(ServerPlayer player, double min, double max) {
		BlockPos ahead = spot(player.level(), player.blockPosition(), min, max, Math.toRadians(-player.getYRot()), 0.6);
		return ahead != null ? ahead : spot(player.level(), player.blockPosition(), min, max);
	}

	protected BlockPos spot(ServerLevel level, BlockPos center, double min, double max) {
		return spot(level, center, min, max, 0, Math.PI);
	}

	private BlockPos spot(ServerLevel level, BlockPos center, double min, double max, double middle, double spread) {
		for (int i = 0; i < 24; i++) {
			double angle = middle + (random.nextDouble() * 2 - 1) * spread;
			double distance = min + random.nextDouble() * (max - min);
			BlockPos found = level(level, center.offset((int) (Math.sin(angle) * distance), 0, (int) (Math.cos(angle) * distance)));
			if (found != null && level.getWorldBorder().isWithinBounds(found)) return found;
		}
		return null;
	}

	/** The floor that is closest to a height. Somebody under a tree or a roof does not want anything on top of it. */
	private static BlockPos level(ServerLevel level, BlockPos at) {
		for (int step = 0; step <= 9; step++) {
			if (standable(level, at.below(step))) return at.below(step);
			if (step <= 7 && standable(level, at.above(step))) return at.above(step);
		}
		return null;
	}

	protected static int surface(ServerLevel level, int x, int z) {
		return level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
	}

	/** Whether the event has put this creature or thing into the world. */
	final boolean owns(Entity entity) {
		return entity != null && entities.stream().anyMatch(e -> e.getUUID().equals(entity.getUUID()));
	}

	/** Creates an entity that vanishes with the event. */
	protected <T extends Entity> T spawn(EntityType<T> type, ServerLevel level, Vec3 at, Consumer<T> setup) {
		T entity = create(type, level, at, setup);
		if (entity == null) return null;
		entity.addTag(TAG);
		if (entity instanceof Mob mob) {
			mob.setPersistenceRequired();
			// Plenty of them come from above.
			AttributeInstance fall = mob.getAttribute(Attributes.FALL_DAMAGE_MULTIPLIER);
			if (fall != null) fall.setBaseValue(0);
		}
		entities.add(entity);
		ALIVE.add(entity.getUUID());
		level.addFreshEntity(entity);
		return entity;
	}

	/** A few more monsters than usual, close enough to be found. They vanish with the event. */
	protected void reinforce(ServerPlayer p, int most, int more) {
		ServerLevel level = p.level();
		if (level.getDifficulty() == Difficulty.PEACEFUL || Rooms.inside(p.position()) && level.dimension() == Lockout.STAGE) return;
		int there = monsters(level, p.position(), 36).size();
		if (there >= most) return;
		List<EntityType<? extends Mob>> kinds = level.dimension() == Level.NETHER ? List.of(EntityTypes.WITHER_SKELETON, EntityTypes.MAGMA_CUBE, EntityTypes.HOGLIN, EntityTypes.BLAZE)
				: level.dimension() == Level.END ? List.of(EntityTypes.ENDERMITE, EntityTypes.SKELETON, EntityTypes.HUSK)
				: List.of(EntityTypes.ZOMBIE, EntityTypes.HUSK, EntityTypes.SKELETON, EntityTypes.SPIDER, EntityTypes.PILLAGER, EntityTypes.HUSK);
		int count = Math.min(most - there, more);
		for (int i = 0; i < count; i++) {
			BlockPos spot = spot(p, 9, 20);
			if (spot == null) continue;
			Mob mob = spawn(choose(kinds), level, center(spot), m -> {
				// The sun would take them away again.
				if (m.getItemBySlot(EquipmentSlot.HEAD).isEmpty() && (m.getType() == EntityTypes.ZOMBIE || m.getType() == EntityTypes.SKELETON)) m.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.LEATHER_HELMET));
				m.setDropChance(EquipmentSlot.HEAD, 0);
			});
			if (mob == null) continue;
			mob.setTarget(p);
			particles(level, ParticleTypes.POOF, center(spot).add(0, 1, 0), 14, 0.4, 0.03);
		}
	}

	/** Takes over an entity the game itself created. */
	protected void adopt(Entity entity) {
		entity.addTag(TAG);
		entities.add(entity);
		ALIVE.add(entity.getUUID());
	}

	/** Leaves one heart if the host chose calm. */
	protected float spare(ServerPlayer player, float amount) {
		return !match.settings.get("event_intensity").equals("calm") ? amount : Math.min(amount, Math.max(0, player.getHealth() + player.getAbsorptionAmount() - 2));
	}

	/** Creates an entity that stays in the world. */
	protected <T extends Entity> T release(EntityType<T> type, ServerLevel level, Vec3 at, Consumer<T> setup) {
		T entity = create(type, level, at, setup);
		if (entity != null) level.addFreshEntity(entity);
		return entity;
	}

	private <T extends Entity> T create(EntityType<T> type, ServerLevel level, Vec3 at, Consumer<T> setup) {
		T entity = type.create(level, EntitySpawnReason.EVENT);
		if (entity == null) return null;
		entity.snapTo(at.x, at.y, at.z, random.nextFloat() * 360, 0);
		if (entity instanceof Mob mob) mob.finalizeSpawn(level, level.getCurrentDifficultyAt(entity.blockPosition()), EntitySpawnReason.EVENT, null);
		setup.accept(entity);
		return entity;
	}

	/** Takes a temporary entity out of the care of the event, so that it stays. */
	protected void keep(Entity entity) {
		entities.removeIf(e -> e.getUUID().equals(entity.getUUID()));
		entity.removeTag(TAG);
	}

	protected static void drop(ServerLevel level, Vec3 at, ItemStack stack) {
		var item = new net.minecraft.world.entity.item.ItemEntity(level, at.x, at.y, at.z, stack);
		item.setDefaultPickUpDelay();
		level.addFreshEntity(item);
	}

	protected void endNow() {
		length = Math.min(length, time);
	}

	protected static boolean inLava(ServerLevel level, BlockPos pos) {
		return level.getFluidState(pos).is(FluidTags.LAVA);
	}

	/** Whoever has gone through a portal or was out of sight for a while comes back as a new body with the old number. */
	private Entity present(Entity known) {
		if (!known.isRemoved()) return known;
		if (known instanceof LivingEntity living && living.isDeadOrDying()) return null;
		for (ServerLevel level : match.server.getAllLevels()) {
			Entity now = level.getEntity(known.getUUID());
			if (now != null && !now.isRemoved()) return now;
		}
		return null;
	}

	/** Always runs, also after an error or an abort. */
	final void finish() {
		for (ServerPlayer player : match.online()) forget(player);
		for (Entity known : entities) {
			ALIVE.remove(known.getUUID());
			Entity entity = present(known);
			if (entity == null) continue;
			entity.ejectPassengers();
			if (entity.level() instanceof ServerLevel level) particles(level, ParticleTypes.POOF, entity.position().add(0, entity.getBbHeight() / 2, 0), 12, entity.getBbWidth() / 2, 0.03);
			entity.discard();
		}
		entities.clear();
		changed.forEach((entity, list) -> list.forEach(a -> {
			AttributeInstance instance = entity.getAttribute(a);
			if (instance != null) instance.removeModifier(Lockout.id("event_" + def.id()));
		}));
		changed.clear();
		try {
			stop();
		} catch (RuntimeException e) {
			Lockout.LOGGER.error("Event {} failed while ending", def.id(), e);
		}
	}

	final void forget(ServerPlayer player) {
		for (Holder<Attribute> attribute : touched) Match.modifier(player, attribute, "event_" + def.id(), 0, AttributeModifier.Operation.ADD_VALUE);
	}
}
