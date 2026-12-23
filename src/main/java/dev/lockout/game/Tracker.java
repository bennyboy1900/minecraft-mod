package dev.lockout.game;

import com.google.gson.JsonObject;
import dev.lockout.core.ObjectiveDef;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stat;
import net.minecraft.stats.Stats;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * Watches for completed tasks. Most tasks are reported by the game itself; only those about a lasting state, such as
 * the inventory or the position, are looked at twice per second, and only while such a task is open.
 */
public final class Tracker {
	/** A task one team can currently complete. */
	public record Target(int cell, ObjectiveDef task) {
	}

	public interface Board {
		List<Target> open(int team);

		void complete(ServerPlayer player, Target target);
	}

	/** What a team has done for one task so far. */
	private static final class Progress {
		double value;
		/** Best value shown to the players, never falls for tasks that count up. */
		final Set<String> seen = new HashSet<>();
		final Deque<Integer> times = new ArrayDeque<>();
	}

	/** Movement of one player since the last look. */
	private static final class Motion {
		double peak = Double.NaN;
		Vec3 last;
		Vec3 stillAt;
		int stillTicks;
		int underwater;
		int lowHealth;
		int sneaking;
		int unhurt;
		float health = Float.NaN;
		double withoutJump;
		double backwards;
		/** Turned in the same direction so far, in degrees. */
		double spun;
		float yaw = Float.NaN;
		int sunlit;
		final Map<String, Integer> standing = new HashMap<>();
		int waterPlaced = -1000;
		int pillarBase = Integer.MIN_VALUE;
		int pillarX;
		int pillarZ;
		boolean wasSafe = true;
		final Deque<Vec3> trail = new ArrayDeque<>();
	}

	private static final int LOOK = 10;
	private final Match match;
	private final Board board;
	private final Map<String, Progress> progress = new HashMap<>();
	private final Map<UUID, Motion> motions = new HashMap<>();
	private boolean changed;

	public Tracker(Match match, Board board) {
		this.match = match;
		this.board = board;
	}

	// ------------------------------------------------------------------ progress

	private Progress progress(int team, ObjectiveDef task) {
		return progress.computeIfAbsent(team + ":" + task.id(), k -> new Progress());
	}

	public int value(int team, ObjectiveDef task) {
		Progress p = progress.get(team + ":" + task.id());
		return p == null ? 0 : (int) Math.min(task.goal(), Math.max(p.value, 0));
	}

	/** True once since the last call when any shown progress moved. */
	public boolean takeChanged() {
		boolean result = changed;
		changed = false;
		return result;
	}

	public void forget(ObjectiveDef task) {
		progress.keySet().removeIf(k -> k.endsWith(":" + task.id()));
	}

	private List<Target> targets(ServerPlayer player, String type) {
		if (!match.isPlaying(player)) return List.of();
		return board.open(match.data(player).team).stream().filter(t -> type.equals(t.task().trigger().get("type").getAsString())).toList();
	}

	private void set(ServerPlayer player, Target target, double value) {
		Progress p = progress(match.data(player).team, target.task());
		if ((int) p.value != (int) value) changed = true;
		p.value = value;
		if (value >= target.task().goal() - 1e-6) board.complete(player, target);
	}

	private void add(ServerPlayer player, Target target, double amount) {
		set(player, target, progress(match.data(player).team, target.task()).value + amount);
	}

	private void distinct(ServerPlayer player, Target target, String what) {
		Progress p = progress(match.data(player).team, target.task());
		if (p.seen.add(what)) set(player, target, p.seen.size());
	}

	/** Counts once, or only new kinds when the task asks for different ones. */
	private void hit(ServerPlayer player, Target target, String what) {
		if (flag(target, "distinct")) distinct(player, target, what);
		else add(player, target, 1);
	}

	private static boolean flag(Target target, String name) {
		JsonObject t = target.task().trigger();
		return t.has(name) && t.get(name).getAsBoolean();
	}

	private static int number(Target target, String name, int fallback) {
		JsonObject t = target.task().trigger();
		return t.has(name) ? t.get(name).getAsInt() : fallback;
	}

	private static List<String> list(Target target, String name) {
		JsonObject t = target.task().trigger();
		if (!t.has(name)) return List.of();
		List<String> result = new ArrayList<>();
		t.getAsJsonArray(name).forEach(e -> result.add(e.getAsString()));
		return result;
	}

	// ------------------------------------------------------------------ matching

	private static boolean item(ItemStack stack, String id) {
		if (id.equals("#empty")) return stack.isEmpty();
		if (id.startsWith("#")) {
			String tag = switch (id) {
				case "#axe" -> "axes";
				case "#shovel" -> "shovels";
				case "#hoe" -> "hoes";
				case "#sword" -> "swords";
				case "#pickaxe" -> "pickaxes";
				case "#armor" -> null;
				case "#dye" -> "dyes";
				default -> id.substring(1);
			};
			if (tag == null) {
				return stack.is(TagKey.create(Registries.ITEM, Identifier.withDefaultNamespace("head_armor")))
						|| stack.is(TagKey.create(Registries.ITEM, Identifier.withDefaultNamespace("chest_armor")))
						|| stack.is(TagKey.create(Registries.ITEM, Identifier.withDefaultNamespace("leg_armor")))
						|| stack.is(TagKey.create(Registries.ITEM, Identifier.withDefaultNamespace("foot_armor")));
			}
			if (tag.equals("dyes")) return BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath().endsWith("_dye");
			return stack.is(TagKey.create(Registries.ITEM, Identifier.withDefaultNamespace(tag)));
		}
		return BuiltInRegistries.ITEM.getKey(stack.getItem()).equals(Identifier.parse(id));
	}

	private static boolean items(Target target, ItemStack stack) {
		List<String> ids = list(target, "items");
		return ids.isEmpty() || ids.stream().anyMatch(id -> item(stack, id));
	}

	private static boolean entity(Target target, Entity entity) {
		List<String> ids = list(target, "entities");
		return ids.isEmpty() || ids.stream().anyMatch(id -> switch (id) {
			case "#any" -> entity instanceof Mob;
			case "#hostile" -> entity.getType().getCategory() == MobCategory.MONSTER;
			default -> id(entity).equals(id);
		});
	}

	private static String id(Entity entity) {
		return EntityType.getKey(entity.getType()).getPath();
	}

	private static <T> boolean holder(Holder<T> holder, String id, net.minecraft.resources.ResourceKey<net.minecraft.core.Registry<T>> registry) {
		if (id.equals("#any")) return true;
		if (id.startsWith("#")) return holder.is(TagKey.create(registry, Identifier.parse(id.substring(1))));
		return holder.is(Identifier.parse(id));
	}

	// ------------------------------------------------------------------ reported by the game

	public void onStat(ServerPlayer player, Stat<?> stat, int amount) {
		if (amount <= 0) return;
		Object value = stat.getValue();
		if (stat.getType() == Stats.CUSTOM) {
			String id = ((Identifier) value).getPath();
			if (id.equals("jump")) motion(player).withoutJump = 0;
			for (Target t : targets(player, "stat")) {
				JsonObject trigger = t.task().trigger();
				if (trigger.get("stat").getAsString().equals(id)) add(player, t, (double) amount / trigger.get("scale").getAsInt());
			}
		} else if (stat.getType() == Stats.ITEM_CRAFTED) {
			for (Target t : targets(player, "craft")) if (items(t, ((Item) value).getDefaultInstance())) add(player, t, amount);
		} else if (stat.getType() == Stats.ITEM_BROKEN) {
			for (Target t : targets(player, "break_tool")) add(player, t, 1);
		} else if (stat.getType() == Stats.BLOCK_MINED) {
			BlockState state = ((Block) value).defaultBlockState();
			for (Target t : targets(player, "mine")) {
				if (list(t, "blocks").contains("#any") || isOre(state)) add(player, t, 1);
			}
		} else if (stat.getType() == Stats.ITEM_USED) {
			if (value == Items.WATER_BUCKET) motion(player).waterPlaced = match.runningTicks();
			for (Target t : targets(player, "use_item")) if (items(t, ((Item) value).getDefaultInstance())) add(player, t, amount);
			if (value instanceof BlockItem) {
				for (Target t : targets(player, "place")) hit(player, t, BuiltInRegistries.ITEM.getKey((Item) value).getPath());
			}
		}
	}

	public static boolean isOre(BlockState state) {
		String id = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
		return id.endsWith("_ore") || id.equals("ancient_debris");
	}

	public void onKill(ServerPlayer player, LivingEntity victim, DamageSource source) {
		if (victim.entityTags().contains("lockout_decor")) return;
		ItemStack weapon = source.getWeaponItem() == null ? ItemStack.EMPTY : source.getWeaponItem();
		int now = match.runningTicks();
		for (Target t : targets(player, "kill")) {
			if (!entity(t, victim)) continue;
			JsonObject trigger = t.task().trigger();
			if (trigger.has("weapon") && !item(weapon, trigger.get("weapon").getAsString())) continue;
			if (flag(t, "critical") && !(player.fallDistance > 0 && !player.onGround() && source.getDirectEntity() == player)) continue;
			if (trigger.has("airborne") && (player.onGround() || fallen(player) < number(t, "airborne", 0))) continue;
			if (flag(t, "burning") && !victim.isOnFire()) continue;
			if (flag(t, "riding") && !player.isPassenger()) continue;
			if (flag(t, "baby") && !victim.isBaby()) continue;
			if (flag(t, "in_water") && !player.isInWater()) continue;
			if (trigger.has("max_health") && player.getHealth() > number(t, "max_health", 20)) continue;
			if (trigger.has("min_distance") && player.distanceTo(victim) < number(t, "min_distance", 0)) continue;
			if (trigger.has("window")) {
				Deque<Integer> times = progress(match.data(player).team, t.task()).times;
				times.addLast(now);
				while (now - times.getFirst() > number(t, "window", 0)) times.removeFirst();
				set(player, t, times.size());
			} else {
				hit(player, t, id(victim));
			}
		}
	}

	public void onHurt(ServerPlayer player, DamageSource source, float damage) {
		if (!player.isAlive() || damage <= 0) return;
		String type = source.typeHolder().unwrapKey().map(k -> k.identifier().getPath()).orElse("");
		for (Target t : targets(player, "damage_from")) if (list(t, "types").contains(type)) add(player, t, 1);
		for (Target t : targets(player, "damage_types")) distinct(player, t, type);
		motion(player).unhurt = 0;
		for (Target t : targets(player, "hearts_lost")) {
			List<String> types = list(t, "types");
			if (!types.isEmpty() && !types.contains(type)) continue;
			if (flag(t, "by_mob") && !(source.getEntity() instanceof Mob)) continue;
			add(player, t, damage / 2);
		}
		if (type.equals("fall")) for (Target t : targets(player, "fall_damage")) if (damage >= t.task().goal()) set(player, t, damage);
		if (source.getEntity() != null) {
			for (Target t : targets(player, "hurt_by")) if (entity(t, source.getEntity())) hit(player, t, id(source.getEntity()));
		}
	}

	/** The player used an item on an entity and the game accepted it. */
	public void onInteract(ServerPlayer player, Entity entity, ItemStack used, boolean fed) {
		for (Target t : targets(player, "interact")) {
			if (entity(t, entity) && item(used, t.task().trigger().get("item").getAsString())) add(player, t, 1);
		}
		if (fed) for (Target t : targets(player, "feed")) hit(player, t, id(entity));
	}

	/** Tamed, bred or built something. */
	public void onEntity(ServerPlayer player, String type, Entity entity) {
		for (Target t : targets(player, type)) if (entity(t, entity)) add(player, t, 1);
	}

	public void onEat(ServerPlayer player, ItemStack food) {
		for (Target t : targets(player, "eat")) if (items(t, food)) hit(player, t, BuiltInRegistries.ITEM.getKey(food.getItem()).getPath());
	}

	/** One-off happenings without details: anvil, ignite_tnt, egg_hatch, explode_bed, use_totem. */
	public void onHappening(ServerPlayer player, String type) {
		for (Target t : targets(player, type)) add(player, t, 1);
	}

	public void onDeath(ServerPlayer player, DamageSource source) {
		String type = source.typeHolder().unwrapKey().map(k -> k.identifier().getPath()).orElse("");
		for (Target t : targets(player, "death")) {
			boolean done = list(t, "types").contains(type)
					|| source.getEntity() != null && list(t, "entities").contains(id(source.getEntity()))
					|| source.getDirectEntity() != null && list(t, "direct").contains(id(source.getDirectEntity()));
			if (done) add(player, t, 1);
		}
	}

	/** Forgets how everybody moved so far, so that a new task starts from zero for all. */
	public void restart() {
		motions.clear();
	}

	/** True when the task would be done the moment it opens, for example because the item is already there. */
	public static boolean fulfilled(Match match, ServerPlayer player, ObjectiveDef task) {
		boolean[] done = {false};
		Tracker probe = new Tracker(match, new Board() {
			@Override
			public List<Target> open(int team) {
				return List.of();
			}

			@Override
			public void complete(ServerPlayer by, Target target) {
				done[0] = true;
			}
		});
		probe.look(player, new Motion(), new Target(0, task));
		return done[0];
	}

	public void onRespawn(ServerPlayer player) {
		motions.remove(player.getUUID());
	}

	// ------------------------------------------------------------------ looked at

	private Motion motion(ServerPlayer player) {
		return motions.computeIfAbsent(player.getUUID(), k -> new Motion());
	}

	private double fallen(ServerPlayer player) {
		Motion m = motion(player);
		return Double.isNaN(m.peak) ? 0 : m.peak - player.getY();
	}

	public void tick(ServerPlayer player) {
		fall(player);
		heal(player);
		turn(player);
		if ((match.runningTicks() + player.getId()) % LOOK != 0) return;
		Motion m = motion(player);
		// A teleport is no sprint. This has to be clear before the tasks are looked at.
		if (m.last != null && Math.hypot(player.getX() - m.last.x, player.getZ() - m.last.z) > 40) m.trail.clear();
		for (Target t : List.copyOf(board.open(match.data(player).team))) {
			look(player, m, t);
			if (!match.isPlaying(player)) return;
		}
		remember(player, m);
	}

	private void heal(ServerPlayer player) {
		Motion m = motion(player);
		float health = player.getHealth();
		// The first look only remembers, otherwise joining or respawning would count as healing.
		if (health > m.health) for (Target t : targets(player, "hearts_healed")) add(player, t, (health - m.health) / 2);
		m.health = health;
	}

	/** Turning has to be followed every tick, otherwise a full circle would look like no movement. */
	private void turn(ServerPlayer player) {
		Motion m = motion(player);
		float by = Float.isNaN(m.yaw) ? 0 : Mth.wrapDegrees(player.getYRot() - m.yaw);
		m.yaw = player.getYRot();
		if (by * m.spun < 0) m.spun = 0;
		m.spun += by;
	}

	/** Landing is checked every tick, because it only lasts for one. */
	private void fall(ServerPlayer player) {
		Motion m = motion(player);
		boolean gliding = player.isFallFlying() || player.hasEffect(net.minecraft.world.effect.MobEffects.SLOW_FALLING) || player.getAbilities().flying;
		boolean safe = player.onGround() || player.isInWater() || player.isInLava() || player.isPassenger() || player.onClimbable();
		if (gliding) {
			m.peak = player.getY();
		} else if (!safe) {
			m.peak = Double.isNaN(m.peak) ? player.getY() : Math.max(m.peak, player.getY());
		} else {
			double height = fallen(player);
			if (!m.wasSafe && height > 2 && player.isAlive()) landed(player, m, height);
			m.peak = player.getY();
		}
		m.wasSafe = safe;
	}

	private void landed(ServerPlayer player, Motion m, double height) {
		for (Target t : targets(player, "fall")) {
			if (height < t.task().goal() - 0.6) continue;
			JsonObject trigger = t.task().trigger();
			BlockState below = player.level().getBlockState(player.getOnPos());
			boolean done = flag(t, "survive") || switch (trigger.has("into") ? trigger.get("into").getAsString() : "") {
				case "water_bucket" -> player.isInWater() && match.runningTicks() - m.waterPlaced < 40;
				case "boat" -> player.getVehicle() instanceof AbstractBoat;
				case "hay_block" -> below.is(Blocks.HAY_BLOCK);
				case "slime_block" -> below.is(Blocks.SLIME_BLOCK);
				default -> false;
			};
			if (done) set(player, t, t.task().goal());
		}
	}

	private void look(ServerPlayer player, Motion m, Target t) {
		JsonObject trigger = t.task().trigger();
		int goal = t.task().goal();
		switch (trigger.get("type").getAsString()) {
			case "obtain" -> set(player, t, holding(player, t));
			case "distinct_items" -> {
				Set<Item> kinds = new HashSet<>();
				for (int i = 0; i < 36; i++) if (Marks.earned(player.getInventory().getItem(i))) kinds.add(player.getInventory().getItem(i).getItem());
				set(player, t, kinds.size());
			}
			case "wear" -> {
				long worn = armor(player).stream().filter(s -> Marks.earned(s) && items(t, s)).count();
				set(player, t, flag(t, "all") ? worn : Math.min(1, worn));
			}
			case "armor_materials" -> {
				List<ItemStack> armor = armor(player).stream().filter(Marks::earned).toList();
				set(player, t, armor.stream().map(s -> BuiltInRegistries.ITEM.getKey(s.getItem()).getPath().split("_")[0]).distinct().count());
			}
			case "advancement" -> {
				var advancement = match.server.getAdvancements().get(Identifier.parse(trigger.get("id").getAsString()));
				if (advancement != null && player.getAdvancements().getOrStartProgress(advancement).isDone()) set(player, t, goal);
			}
			case "structure" -> structure(player, t);
			case "biome" -> {
				Holder<net.minecraft.world.level.biome.Biome> biome = player.level().getBiome(player.blockPosition());
				if (list(t, "biomes").stream().anyMatch(b -> holder(biome, b, Registries.BIOME))) {
					hit(player, t, biome.unwrapKey().map(k -> k.identifier().getPath()).orElse("?"));
				}
			}
			case "spawn_distance" -> {
				BlockPos start = match.spawnOf(player);
				if (player.level() == match.server.overworld()) best(player, t, Math.hypot(player.getX() - start.getX(), player.getZ() - start.getZ()));
			}
			case "height" -> height(player, t, trigger);
			case "stand_on" -> {
				String below = BuiltInRegistries.BLOCK.getKey(player.level().getBlockState(player.getOnPos()).getBlock()).getPath();
				boolean on = player.onGround() && list(t, "blocks").contains(below);
				if (flag(t, "seconds")) {
					int ticks = on ? m.standing.getOrDefault(t.task().id(), 0) + LOOK : 0;
					m.standing.put(t.task().id(), ticks);
					set(player, t, ticks / 20.0);
				} else if (on) {
					set(player, t, goal);
				}
			}
			case "ride" -> {
				Entity vehicle = player.getVehicle();
				if (vehicle == null || !entity(t, vehicle)) return;
				if (flag(t, "steered") && !(vehicle instanceof Pig pig && pig.getControllingPassenger() == player)) return;
				set(player, t, goal);
			}
			case "boat_passenger" -> {
				for (AbstractBoat boat : player.level().getEntitiesOfClass(AbstractBoat.class, player.getBoundingBox().inflate(6))) {
					if (boat.getPassengers().stream().anyMatch(e -> entity(t, e))) set(player, t, goal);
				}
			}
			case "near_mobs" -> {
				for (Mob mob : player.level().getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(7))) distinct(player, t, id(mob));
			}
			case "crowd" -> set(player, t, player.level().getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(9, 5, 9),
					mob -> mob.isAlive() && entity(t, mob) && !mob.entityTags().contains("lockout_decor")).size());
			case "backwards" -> set(player, t, m.backwards);
			case "spin" -> set(player, t, Math.abs(m.spun) / 360);
			case "stare_sun" -> {
				m.sunlit = staresAtSun(player) ? m.sunlit + LOOK : 0;
				set(player, t, m.sunlit / 20.0);
			}
			case "level" -> best(player, t, player.experienceLevel);
			case "effects" -> {
				MobEffectCategory wanted = trigger.get("kind").getAsString().equals("harmful") ? MobEffectCategory.HARMFUL : MobEffectCategory.BENEFICIAL;
				set(player, t, player.getActiveEffects().stream().filter(e -> e.isVisible() && e.getEffect().value().getCategory() == wanted).count());
			}
			case "submerged" -> {
				m.underwater = player.isEyeInFluid(FluidTags.WATER) ? m.underwater + LOOK : 0;
				set(player, t, m.underwater / 20.0);
			}
			case "low_health" -> {
				m.lowHealth = player.getHealth() <= number(t, "max", 1) ? m.lowHealth + LOOK : 0;
				set(player, t, m.lowHealth / 20.0);
			}
			case "unhurt" -> set(player, t, m.unhurt / 20.0);
			case "hungry" -> set(player, t, player.getFoodData().getFoodLevel() <= number(t, "max", 0) ? goal : 0);
			case "still" -> set(player, t, m.stillTicks / 20.0);
			case "no_jump" -> set(player, t, m.withoutJump);
			case "speed" -> {
				if (m.trail.isEmpty()) return;
				double far = m.trail.stream().mapToDouble(v -> Math.hypot(v.x - player.getX(), v.z - player.getZ())).max().orElse(0);
				set(player, t, Math.min(far, goal));
			}
			case "sneak_holding" -> {
				boolean holds = items(t, player.getMainHandItem()) || items(t, player.getOffhandItem());
				m.sneaking = player.isShiftKeyDown() && holds ? m.sneaking + LOOK : 0;
				set(player, t, m.sneaking / 20.0);
			}
			case "pillar" -> pillar(player, m, t);
			default -> {
			}
		}
	}

	/** By day, with nothing in between. The sun moves from east to west, a little slower around noon and midnight. */
	private static boolean staresAtSun(ServerPlayer player) {
		var level = player.level();
		if (level.dimension() != net.minecraft.world.level.Level.OVERWORLD || !level.isBrightOutside() || level.isRaining()) return false;
		double day = Mth.frac(level.getDefaultClockTime() / 24000.0 - 0.25);
		double angle = (day * 2 + 0.5 - Math.cos(day * Math.PI) / 2) / 3 * Math.PI * 2;
		Vec3 sun = new Vec3(-Math.sin(angle), Math.cos(angle), 0);
		if (player.getLookAngle().dot(sun) < 0.985) return false;
		Vec3 eye = player.getEyePosition();
		return level.clip(new net.minecraft.world.level.ClipContext(eye, eye.add(sun.scale(120)), net.minecraft.world.level.ClipContext.Block.VISUAL,
				net.minecraft.world.level.ClipContext.Fluid.NONE, player)).getType() == net.minecraft.world.phys.HitResult.Type.MISS;
	}

	/** For tasks where only the furthest point counts. */
	private void best(ServerPlayer player, Target t, double value) {
		if (value > progress(match.data(player).team, t.task()).value) set(player, t, value);
	}

	private void height(ServerPlayer player, Target t, JsonObject trigger) {
		String dimension = trigger.has("dimension") ? trigger.get("dimension").getAsString() : "overworld";
		if (!player.level().dimension().identifier().getPath().equals(dimension)) return;
		if (trigger.has("exact")) {
			if (player.onGround() && player.getBlockY() == trigger.get("exact").getAsInt()) set(player, t, t.task().goal());
			return;
		}
		if (trigger.has("max")) best(player, t, player.getY() <= trigger.get("max").getAsInt() ? t.task().goal() : Math.max(0, -player.getY()));
		else best(player, t, player.getY() >= trigger.get("min").getAsInt() ? t.task().goal() : player.getY());
	}

	private void structure(ServerPlayer player, Target t) {
		BlockPos pos = player.blockPosition();
		if (trigger(t).has("max_y") && pos.getY() > number(t, "max_y", 0)) return;
		List<String> wanted = list(t, "structures");
		Predicate<Holder<Structure>> filter = h -> wanted.stream().anyMatch(id -> holder(h, id, Registries.STRUCTURE));
		var start = player.level().structureManager().getStructureWithPieceAt(pos, filter);
		if (start == null) {
			// Villages, ruins and wrecks are "found" when standing between their parts.
			var starts = player.level().structureManager().getAllStructuresAt(pos);
			var registry = player.level().registryAccess().lookupOrThrow(Registries.STRUCTURE);
			for (Structure structure : starts.keySet()) {
				if (!filter.test(registry.wrapAsHolder(structure))) continue;
				var around = player.level().structureManager().getStructureAt(pos, structure);
				if (around != null) {
					hit(player, t, registry.getKey(structure).getPath());
					return;
				}
			}
			return;
		}
		hit(player, t, player.level().registryAccess().lookupOrThrow(Registries.STRUCTURE).getKey(start.getStructure()).getPath());
	}

	private static JsonObject trigger(Target t) {
		return t.task().trigger();
	}

	private void pillar(ServerPlayer player, Motion m, Target t) {
		BlockPos pos = player.blockPosition();
		if (m.pillarBase == Integer.MIN_VALUE || Math.abs(pos.getX() - m.pillarX) > 1 || Math.abs(pos.getZ() - m.pillarZ) > 1 || pos.getY() < m.pillarBase) {
			m.pillarBase = pos.getY();
			m.pillarX = pos.getX();
			m.pillarZ = pos.getZ();
		}
		set(player, t, pos.getY() - m.pillarBase);
	}

	private double holding(ServerPlayer player, Target t) {
		int count = 0;
		Set<Item> kinds = new HashSet<>();
		for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
			ItemStack stack = player.getInventory().getItem(i);
			if (!Marks.earned(stack) || !items(t, stack)) continue;
			count += stack.getCount();
			kinds.add(stack.getItem());
		}
		return flag(t, "distinct") ? kinds.size() : count;
	}

	private static List<ItemStack> armor(ServerPlayer player) {
		return List.of(player.getItemBySlot(EquipmentSlot.HEAD), player.getItemBySlot(EquipmentSlot.CHEST),
				player.getItemBySlot(EquipmentSlot.LEGS), player.getItemBySlot(EquipmentSlot.FEET));
	}

	private void remember(ServerPlayer player, Motion m) {
		m.unhurt += LOOK;
		Vec3 pos = player.position();
		if (m.stillAt == null || m.stillAt.distanceTo(pos) > 0.3) {
			m.stillAt = pos;
			m.stillTicks = 0;
		} else {
			m.stillTicks += LOOK;
		}
		if (m.last != null) {
			double step = Math.hypot(pos.x - m.last.x, pos.z - m.last.z);
			if (step < 20 && !player.isPassenger()) m.withoutJump += step;
			if (step > 0.2 && step < 6 && !player.isPassenger()) {
				double yaw = Math.toRadians(player.getYRot());
				double along = (-Math.sin(yaw) * (pos.x - m.last.x) + Math.cos(yaw) * (pos.z - m.last.z)) / step;
				if (along < -0.8) m.backwards += step;
			}
		}
		m.last = pos;
		m.trail.addLast(pos);
		while (m.trail.size() > 300 / LOOK) m.trail.removeFirst();
	}

	// ------------------------------------------------------------------ persistence

	public CompoundTag save() {
		CompoundTag tag = new CompoundTag();
		progress.forEach((key, p) -> {
			CompoundTag entry = new CompoundTag();
			entry.putDouble("value", p.value);
			ListTag seen = new ListTag();
			p.seen.forEach(s -> seen.add(StringTag.valueOf(s)));
			entry.put("seen", seen);
			tag.put(key, entry);
		});
		return tag;
	}

	public void load(CompoundTag tag) {
		tag.keySet().forEach(key -> {
			Progress p = new Progress();
			CompoundTag entry = tag.getCompoundOrEmpty(key);
			p.value = entry.getDoubleOr("value", 0);
			entry.getListOrEmpty("seen").forEach(s -> s.asString().ifPresent(p.seen::add));
			progress.put(key, p);
		});
	}
}
