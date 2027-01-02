package dev.lockout.events;

import dev.lockout.Lockout;
import dev.lockout.core.SpokenMobs;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.enderdragon.phases.EnderDragonPhase;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.hoglin.Hoglin;
import net.minecraft.world.entity.monster.piglin.AbstractPiglin;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Say a creature and it is there. "Sheep" brings one, "ten sheep" ten, and whoever says it again gets more.
 * They come out of the ground around whoever has called them, and all of them vanish with the event.
 */
final class MobCall extends VoiceEvent {
	static final String ID = "mob_call";
	private static final int SECONDS = 120;
	/** Blocks around the player. */
	private static final double NEAR = 2.5, FAR = 10;
	/** At once, and how many may be there at the same time. Whoever wants more loses the oldest. */
	private static final int MOST_BOSSES = 10, ROOM = 250, BOSS_ROOM = 20;
	/** In one tick, and how long the server may work on it. */
	private static final int PER_TICK = 6;
	private static final long MOST_NANOS = 12_000_000;
	private static final Set<EntityType<?>> BOSSES = Set.of(EntityTypes.WITHER, EntityTypes.WARDEN, EntityTypes.ENDER_DRAGON);
	/** How far above the ground those begin that fly and need a lot of air. */
	private static final Map<EntityType<?>, Integer> HIGH = Map.of(EntityTypes.ENDER_DRAGON, 16, EntityTypes.WITHER, 3, EntityTypes.GHAST, 9, EntityTypes.HAPPY_GHAST, 7, EntityTypes.PHANTOM, 9);
	private static SpokenMobs spoken;

	/** What somebody still has to get. */
	private static final class Order {
		final ServerPlayer player;
		final String mob;
		int left, done;

		Order(ServerPlayer player, String mob, int left) {
			this.player = player;
			this.mob = mob;
			this.left = left;
		}
	}

	private final Deque<Order> orders = new ArrayDeque<>();
	private final Deque<Mob> crowd = new ArrayDeque<>(), bosses = new ArrayDeque<>();
	private final Map<UUID, Integer> last = new HashMap<>();
	private final Map<UUID, Integer> called = new LinkedHashMap<>();
	private final Map<UUID, String> names = new HashMap<>();

	static List<EventDef> list() {
		Catalog.Group g = new Catalog.Group("mobs");
		g.add(ID, "sheep_spawn_egg", "mixed", 3, SECONDS, 1.3, "mobs place", s -> s.players().stream().noneMatch(p -> p.level().dimension() == Lockout.STAGE), MobCall::new);
		return g.list;
	}

	private static SpokenMobs spoken() {
		if (spoken == null) spoken = new SpokenMobs();
		return spoken;
	}

	private static EntityType<?> type(String id) {
		return BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.withDefaultNamespace(id));
	}

	@Override
	protected void closed() {
		each(p -> sound(p, SoundEvents.EVOKER_PREPARE_SUMMON, 0.8F, 1.2F));
	}

	@Override
	protected void said(ServerPlayer player, String what) {
		Integer before = last.put(player.getUUID(), time);
		if (before != null && time - before < 4 || player.level().dimension() == Lockout.STAGE) return;
		for (SpokenMobs.Call call : spoken().unpack(what)) {
			int count = !call.mob().startsWith("?") && BOSSES.contains(type(call.mob())) ? Math.min(MOST_BOSSES, call.count()) : call.count();
			// Nobody has to wait for what was called an hour ago.
			int waiting = orders.stream().filter(o -> o.player == player).mapToInt(o -> o.left).sum();
			count = Math.min(count, ROOM - waiting);
			if (count <= 0) continue;
			orders.add(new Order(player, call.mob(), count));
			called.merge(player.getUUID(), count, Integer::sum);
			names.put(player.getUUID(), player.getGameProfile().name());
			sound(player, SoundEvents.EVOKER_CAST_SPELL, 1, 1);
			CompoundTag tag = person(player);
			tag.remove("id");
			tag.putString("who", player.getUUID().toString());
			tag.putString("mob", call.mob());
			tag.putInt("count", count);
			for (ServerPlayer p : match.online()) show(p, "mob_word", tag.copy());
		}
	}

	@Override
	protected void tick() {
		if (time == GRACE) showAll("mob_go", new CompoundTag());
		long end = System.nanoTime() + MOST_NANOS;
		// In turns, so that a hundred sheep do not keep the others waiting.
		for (int i = 0; i < PER_TICK && !orders.isEmpty() && System.nanoTime() < end; i++) {
			Order order = orders.poll();
			if (!order.player.isAlive() || order.player.hasDisconnected() || order.player.level().dimension() == Lockout.STAGE) continue;
			boolean boss = call(order);
			order.done++;
			if (--order.left > 0) orders.add(order);
			// One of them is enough for a tick.
			if (boss) break;
		}
	}

	// ------------------------------------------------------------------ creatures

	private EntityType<?> pick(String mob) {
		if (!mob.startsWith("?")) return type(mob);
		List<EntityType<?>> list = new ArrayList<>();
		for (String id : spoken().mobs()) {
			if (id.startsWith("?")) continue;
			EntityType<?> type = type(id);
			boolean monster = !type.getCategory().isFriendly();
			if (BOSSES.contains(type) || mob.equals("?monster") && !monster || mob.equals("?animal") && (monster || type.getCategory() == MobCategory.MISC)) continue;
			list.add(type);
		}
		return choose(list);
	}

	/** @return whether it was one of the big ones */
	@SuppressWarnings("unchecked")
	private boolean call(Order order) {
		EntityType<?> type = pick(order.mob);
		boolean boss = BOSSES.contains(type);
		ServerPlayer player = order.player;
		ServerLevel level = player.level();
		Vec3 at = place(player, type);
		Mob mob = spawn((EntityType<? extends Mob>) type, level, at, m -> prepare(m, player));
		if (mob == null) return boss;
		// Some come with somebody on their back.
		for (Entity other : mob.getIndirectPassengers()) if (!owns(other)) adopt(other);
		if (mob.getVehicle() != null && !owns(mob.getVehicle())) adopt(mob.getVehicle());
		Vec3 middle = at.add(0, mob.getBbHeight() / 2, 0);
		particles(level, ParticleTypes.POOF, middle, boss ? 40 : 6, mob.getBbWidth() * 0.4, 0.04);
		particles(level, ParticleTypes.WITCH, middle, 4, mob.getBbWidth() * 0.5, 0.1);
		// A hundred at once would only be noise.
		if (order.done < 5 || order.done % 12 == 0) {
			sound(level, at, SoundEvents.CHICKEN_EGG, 0.7F, 0.7F + random.nextFloat() * 0.6F);
			mob.playAmbientSound();
		}
		if (order.done == 0 && type == EntityTypes.WITHER) sound(level, at, SoundEvents.WITHER_SPAWN, 0.8F, 1);
		if (order.done == 0 && type == EntityTypes.ENDER_DRAGON) sound(level, at, SoundEvents.ENDER_DRAGON_GROWL, 2, 1);
		if (order.done == 0 && type == EntityTypes.WARDEN) sound(level, at, SoundEvents.WARDEN_EMERGE, 2, 1);
		Deque<Mob> group = boss ? bosses : crowd;
		group.add(mob);
		if (group.size() > (boss ? BOSS_ROOM : ROOM)) {
			group.removeIf(m -> m.isRemoved() || !m.isAlive());
			while (group.size() > (boss ? BOSS_ROOM : ROOM)) vanish(group.poll());
		}
		return boss;
	}

	private void vanish(Mob mob) {
		if (mob.level() instanceof ServerLevel level) particles(level, ParticleTypes.POOF, mob.position().add(0, mob.getBbHeight() / 2, 0), 8, mob.getBbWidth() / 2, 0.03);
		mob.ejectPassengers();
		mob.discard();
	}

	private void prepare(Mob mob, ServerPlayer player) {
		// They would turn into something else here, and that would no longer belong to the event.
		if (mob instanceof AbstractPiglin piglin) piglin.setImmuneToZombification(true);
		if (mob instanceof Hoglin hoglin) hoglin.setImmuneToZombification(true);
		// Fifty zombies that burn down right away are no fun. Nobody sees a button inside of a head.
		if (mob.is(EntityTypeTags.BURN_IN_DAYLIGHT) && mob.getItemBySlot(EquipmentSlot.HEAD).isEmpty()) {
			mob.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.STONE_BUTTON));
			mob.setDropChance(EquipmentSlot.HEAD, 0);
		}
		if (mob instanceof EnderDragon dragon) settle(dragon, player);
		else if (mob instanceof Warden warden) warden.increaseAngerAt(player, 60, false);
		else if (mob instanceof Enemy && !(mob instanceof NeutralMob) && !player.isCreative() && !player.isSpectator()) mob.setTarget(player);
	}

	/** Dragons circle around the middle of the world. This one has its own middle: whoever has called it. */
	private static void settle(EnderDragon dragon, ServerPlayer player) {
		ServerLevel level = player.level();
		BlockPos middle = player.blockPosition();
		dragon.findClosestNode();
		for (int i = 0; i < dragon.nodes.length; i++) {
			Node node = dragon.nodes[i];
			int x = node.x / 2 + middle.getX(), z = node.z / 2 + middle.getZ(), y = middle.getY() + (i < 12 ? 16 : 11);
			if (!level.dimensionType().hasCeiling()) y = Math.max(y, surface(level, x, z) + 9);
			dragon.nodes[i] = new Node(x, y, z);
		}
		dragon.setFightOrigin(middle);
		dragon.getPhaseManager().setPhase(EnderDragonPhase.HOLDING_PATTERN);
	}

	// ------------------------------------------------------------------ places

	private Vec3 place(ServerPlayer player, EntityType<?> type) {
		ServerLevel level = player.level();
		int high = HIGH.getOrDefault(type, 0);
		if (Surprises.swims(type)) {
			for (int i = 0; i < 30; i++) {
				BlockPos pos = BlockPos.containing(around(player, NEAR, FAR).add(0, random.nextInt(9) - 6, 0));
				if (level.getFluidState(pos).is(FluidTags.WATER) && fits(level, type, center(pos))) return center(pos);
			}
		}
		Vec3 found = null;
		for (int i = 0; i < 10; i++) {
			BlockPos pos = spot(level, player.blockPosition(), NEAR + type.getWidth() / 2, FAR);
			if (pos == null) break;
			found = center(pos);
			if (high > 0) for (int up = high; up > 0; up -= 2) if (fits(level, type, found.add(0, up, 0))) return found.add(0, up, 0);
			if (fits(level, type, found)) return found;
		}
		if (found != null) return found;
		// Nothing to stand on: in the air, on the water, in a hole.
		for (int i = 0; i < 20; i++) {
			Vec3 at = around(player, 1 + type.getWidth() / 2, FAR - i * 0.4).add(0, random.nextInt(3) + Math.min(high, 20 - i), 0);
			if (fits(level, type, at)) return at;
		}
		return player.position();
	}

	private Vec3 around(ServerPlayer player, double min, double max) {
		double angle = random.nextDouble() * Math.PI * 2, distance = min + random.nextDouble() * Math.max(0, max - min);
		return player.position().add(Math.sin(angle) * distance, 0, Math.cos(angle) * distance);
	}

	private static boolean fits(ServerLevel level, EntityType<?> type, Vec3 at) {
		return level.getWorldBorder().isWithinBounds(BlockPos.containing(at)) && level.noCollision(type.getDimensions().makeBoundingBox(at).deflate(0.05));
	}

	// ------------------------------------------------------------------ the end

	@Override
	protected void stop() {
		orders.clear();
		crowd.clear();
		bosses.clear();
		if (called.isEmpty()) return;
		ListTag list = new ListTag();
		called.entrySet().stream().sorted(Map.Entry.<UUID, Integer>comparingByValue().reversed()).limit(3).forEach(e -> {
			CompoundTag t = new CompoundTag();
			t.putString("id", e.getKey().toString());
			t.putString("name", names.getOrDefault(e.getKey(), ""));
			t.putInt("count", e.getValue());
			list.add(t);
		});
		CompoundTag tag = new CompoundTag();
		tag.put("best", list);
		showAll("mob_end", tag);
	}
}
