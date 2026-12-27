package dev.lockout.events;

import dev.lockout.Lockout;
import dev.lockout.Sounds;
import dev.lockout.events.Catalog.Group;
import dev.lockout.game.Marks;
import dev.lockout.game.Tracker;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Seven hundred little robots that listen to one player. The server only knows the groups they work in: where each of them
 * is, what it has turned into and what it carries. The single bots are up to the clients.
 */
public final class Nanobots extends Run {
	/** What a group can be told. */
	public enum Task {
		IDLE, MINE, WOOD, FOOD, HUNT, FIND, DEFEND, RECALL
	}

	/** What a group can be at the moment. */
	public enum Form {
		SWARM, PICK, DRILL, AXE, SICKLE, CLAW, SWORD, SPEAR, HAMMER, SHIELD, ARMOR, SPHERE, WHEEL
	}

	/** What a group is up to, for the screen. */
	public enum Doing {
		WAITING, SEARCHING, MOVING, WORKING, CARRYING, NOTHING, GUARDING, COVERING
	}

	/** Bots of one player. Can be shared evenly by one to four groups. */
	public static final int BOTS = 720;
	public static final int GROUPS = 4;
	/** Ticks until the bots have become a tool. */
	public static final int BUILD = 12;
	/** Where in a stroke the tool hits. */
	public static final float IMPACT = 0.6F;
	/** Numbers per group in the message to the clients. */
	public static final int FIELDS = 21;
	/** Positions are sent as whole numbers, this many to a block. */
	public static final double GRID = 32;

	private static final int GATHER = 100;
	private static final int FINALE = 34;
	private static final int OPENING = 26;
	private static final int DANGER = 100;

	/** All bots of one player. */
	static final class Swarm {
		final UUID id;
		ServerPlayer owner;
		ServerLevel level;
		int alive = BOTS;
		final List<NanoSquad> squads = new ArrayList<>();
		final NanoRadar radar = new NanoRadar();
		/** What led to nothing, and when it may be tried again. */
		final Map<Object, Integer> useless = new HashMap<>();
		int danger;
		int hit = -100;
		int parried = -100;
		int[] sent = {};
		int sentAt = -100;

		Swarm(ServerPlayer owner) {
			this.id = owner.getUUID();
			this.owner = owner;
			this.level = owner.level();
		}
	}

	private final Map<UUID, Swarm> swarms = new LinkedHashMap<>();
	/** What a kind of block or creature leaves behind, tried out once. */
	private final Map<Block, Set<Item>> yields = new HashMap<>();
	private final Map<EntityType<?>, Set<Item>> prey = new HashMap<>();
	private int thoughts;

	static List<EventDef> list() {
		Group g = new Group("mechanics");
		g.add("nanobots", "netherite_scrap", "good", 4, 120, 1.3, "nanobots", s -> true, Nanobots::new);
		return g.list;
	}

	// ------------------------------------------------------------------ life

	@Override
	protected void join(ServerPlayer p) {
		Swarm s = swarms.get(p.getUUID());
		if (s == null) {
			swarms.put(p.getUUID(), s = new Swarm(p));
			s.squads.add(new NanoSquad(this, s));
			sound(p, Sounds.nano("burst"), 1, 1);
		}
		arrive(s, p);
	}

	/** The swarm is where its owner is, whatever happened to either of them. */
	private void arrive(Swarm s, ServerPlayer p) {
		s.owner = p;
		s.level = p.level();
		s.radar.forget();
		s.useless.clear();
		s.danger = 0;
		s.sentAt = -100;
		for (NanoSquad q : s.squads) q.arrive(p.position());
	}

	@Override
	protected void dying(ServerPlayer p, DamageSource source) {
		Swarm s = swarms.get(p.getUUID());
		if (s == null) return;
		for (NanoSquad q : s.squads) {
			q.spill();
			q.rest();
		}
	}

	@Override
	protected void leave(ServerPlayer p) {
		Swarm s = swarms.remove(p.getUUID());
		if (s != null) for (NanoSquad q : s.squads) q.pocket(p);
	}

	@Override
	protected void stop() {
		for (Swarm s : swarms.values()) {
			for (NanoSquad q : s.squads) {
				q.clearCracks();
				if (s.owner.isAlive() && !s.owner.hasDisconnected()) q.pocket(s.owner);
				else q.spill();
			}
			CompoundTag tag = at(s.squads.getFirst().at);
			tag.putInt("owner", s.owner.getId());
			tag.putBoolean("whole", time >= length - 2);
			watchers(s).forEach(v -> show(v, "nano_end", tag.copy()));
			sound(s.level, s.owner.position(), Sounds.nano("end"), 1.2F, 1);
		}
		swarms.clear();
	}

	@Override
	protected void tick() {
		thoughts = 3200;
		for (Swarm s : swarms.values()) {
			if (!s.owner.isAlive() || s.owner.hasDisconnected()) {
				send(s);
				continue;
			}
			if (s.owner.level() != s.level) arrive(s, s.owner);
			if (left() == GATHER) for (NanoSquad q : s.squads) q.order(Task.RECALL, 0, null);
			if (time > OPENING) {
				s.radar.tick(s.level, s.owner.blockPosition());
				learn(s);
				watch(s);
			}
			for (NanoSquad q : List.copyOf(s.squads)) {
				if (time <= OPENING || left() <= FINALE) q.gather(s.owner);
				else q.tick();
			}
			if (time == OPENING) sound(s.owner, Sounds.nano("burst"), 1, 1.2F);
			if (left() == FINALE) sound(s.owner, Sounds.nano("gather"), 1.2F, 1);
			// They mend each other as long as nobody disturbs them.
			if (s.danger == 0 && s.alive < BOTS && every(4)) s.alive++;
			send(s);
		}
	}

	boolean ending() {
		return left() <= GATHER;
	}

	int now() {
		return match.runningTicks();
	}

	EventsMode mode() {
		return mode;
	}

	dev.lockout.game.Match match() {
		return match;
	}

	net.minecraft.util.RandomSource random() {
		return random;
	}

	/** Looking for a way is expensive, so all groups share what may be thought about per tick. */
	int thoughts() {
		int some = Math.min(1300, thoughts);
		thoughts -= some;
		return some;
	}

	// ------------------------------------------------------------------ orders

	@Override
	protected void action(ServerPlayer p, String what, int value) {
		Swarm s = swarms.get(p.getUUID());
		if (s == null || !what.startsWith("nano_") || !p.isAlive()) return;
		if (what.equals("nano_look")) {
			look(s);
			return;
		}
		if (ending()) return;
		if (what.equals("nano_groups")) {
			split(s, Math.clamp(value, 1, GROUPS));
			return;
		}
		Item item = null;
		int task = value >> 3 & 7;
		if (what.startsWith("nano_find:")) {
			Identifier id = Identifier.tryParse(what.substring(10));
			item = id == null ? null : BuiltInRegistries.ITEM.getOptional(id).orElse(null);
			if (item == null || item == Items.AIR) return;
			task = Task.FIND.ordinal();
		} else if (!what.equals("nano_task") || task == Task.FIND.ordinal()) return;
		int group = value & 7;
		if (group != 7 && group >= s.squads.size()) return;
		for (int i = 0; i < s.squads.size(); i++) if (group == 7 || group == i) s.squads.get(i).order(Task.values()[task], Math.clamp(value >> 6, 0, 2), item);
		sound(p, Sounds.nano("order"), 0.8F, 0.9F + group % 7 * 0.1F);
	}

	private void split(Swarm s, int groups) {
		int before = s.squads.size();
		if (groups == before) return;
		for (int i = before; i < groups; i++) {
			NanoSquad q = new NanoSquad(this, s);
			q.arrive(s.squads.get(i % before).at);
			s.squads.add(q);
		}
		while (s.squads.size() > groups) {
			NanoSquad q = s.squads.removeLast();
			q.clearCracks();
			s.squads.get(s.squads.size() % groups).take(q);
		}
		sound(s.owner, Sounds.nano("burst"), 0.7F, 1.4F);
	}

	// ------------------------------------------------------------------ what there is

	/** Tries out what blocks and creatures nearby would leave behind. A few kinds per tick. */
	private void learn(Swarm s) {
		int tries = 3;
		for (var e : s.radar.finds().kinds.entrySet()) {
			if (yields.containsKey(e.getKey())) continue;
			Set<Item> items = new HashSet<>();
			BlockPos pos = e.getValue().getFirst();
			BlockState state = s.level.getBlockState(pos);
			if (!state.is(e.getKey())) continue;
			if (!state.hasBlockEntity() && state.getDestroySpeed(s.level, pos) >= 0 && state.getFluidState().isEmpty()) {
				for (int i = 0; i < 40; i++) for (ItemStack drop : Block.getDrops(state, s.level, pos, null, s.owner, NanoSquad.pick())) items.add(drop.getItem());
				Item own = e.getKey().asItem();
				if (own != Items.AIR) items.add(own);
			}
			yields.put(e.getKey(), items);
			if (--tries == 0) break;
		}
		if (!every(10)) return;
		for (Mob mob : mobs(s.level, s.owner.position(), 40)) {
			if (prey.containsKey(mob.getType()) || !NanoSquad.wild(mob)) continue;
			Set<Item> items = new HashSet<>();
			mob.getLootTable().ifPresent(key -> {
				DamageSource by = s.level.damageSources().playerAttack(s.owner);
				LootParams params = new LootParams.Builder(s.level).withParameter(LootContextParams.THIS_ENTITY, mob).withParameter(LootContextParams.ORIGIN, mob.position())
						.withParameter(LootContextParams.DAMAGE_SOURCE, by).withOptionalParameter(LootContextParams.ATTACKING_ENTITY, s.owner).withOptionalParameter(LootContextParams.DIRECT_ATTACKING_ENTITY, s.owner)
						.withParameter(LootContextParams.LAST_DAMAGE_PLAYER, s.owner).create(LootContextParamSets.ENTITY);
				var table = match.server.reloadableRegistries().getLootTable(key);
				for (int i = 0; i < 30; i++) for (ItemStack drop : table.getRandomItems(params)) items.add(drop.getItem());
			});
			prey.put(mob.getType(), items);
			break;
		}
	}

	boolean yields(Block block, Item item) {
		return yields.getOrDefault(block, Set.of()).contains(item);
	}

	boolean yields(Mob mob, Item item) {
		return prey.getOrDefault(mob.getType(), Set.of()).contains(item);
	}

	/** Everything the swarm knows how to get, for the list the player chooses from. The nearest first. */
	private void look(Swarm s) {
		Map<Item, Integer> far = new HashMap<>();
		Vec3 me = s.owner.position();
		for (ItemEntity e : s.level.getEntitiesOfClass(ItemEntity.class, AABB.ofSize(me, 64, 40, 64))) if (free(e)) far.merge(e.getItem().getItem(), (int) e.distanceTo(s.owner), Math::min);
		for (BlockPos pos : s.radar.finds().boxes) {
			if (!(s.level.getBlockEntity(pos) instanceof RandomizableContainerBlockEntity box) || box.getLootTable() != null) continue;
			int d = (int) Math.sqrt(pos.distToCenterSqr(me));
			for (int i = 0; i < box.getContainerSize(); i++) if (!box.getItem(i).isEmpty()) far.merge(box.getItem(i).getItem(), d, Math::min);
		}
		s.radar.finds().kinds.forEach((block, spots) -> {
			int d = (int) Math.sqrt(spots.getFirst().distToCenterSqr(me));
			for (Item item : yields.getOrDefault(block, Set.of())) far.merge(item, d, Math::min);
		});
		for (Mob mob : mobs(s.level, me, 32)) if (NanoSquad.wild(mob)) for (Item item : prey.getOrDefault(mob.getType(), Set.of())) far.merge(item, (int) mob.distanceTo(s.owner), Math::min);
		StringBuilder text = new StringBuilder();
		far.entrySet().stream().filter(e -> e.getKey() != Items.AIR).sorted(Map.Entry.comparingByValue()).limit(150)
				.forEach(e -> text.append(text.isEmpty() ? "" : ";").append(BuiltInRegistries.ITEM.getKey(e.getKey())).append('=').append(e.getValue()));
		CompoundTag tag = new CompoundTag();
		tag.putString("items", text.toString());
		show(s.owner, "nano_near", tag);
	}

	/** Lies around for anybody, and is not part of some event. */
	static boolean free(ItemEntity e) {
		return e.isAlive() && !e.getItem().isEmpty() && !e.entityTags().contains(TAG) && !Marks.borrowed(e.getItem());
	}

	/** Whether the swarm may take this block out of the ground. */
	boolean digs(Swarm s, BlockPos pos) {
		BlockState state = s.level.getBlockState(pos);
		return (natural(state) || Tracker.isOre(state)) && loose(s, pos, state);
	}

	/** Whether taking this block does no harm to anybody. */
	boolean loose(Swarm s, BlockPos pos, BlockState state) {
		if (state.isAir() || state.hasBlockEntity() || !state.getFluidState().isEmpty() || s.level.dimension() == Lockout.STAGE || match.temp.contains(s.level, pos) || !s.level.getWorldBorder().isWithinBounds(pos)) return false;
		float hardness = state.getDestroySpeed(s.level, pos);
		if (hardness < 0 || hardness > 50) return false;
		// On the bottom of a lake is fine, but nobody gets a leak in the ceiling, and lava stays where it is.
		boolean wet = false, dry = false;
		for (Direction d : Direction.values()) {
			BlockState beside = s.level.getBlockState(pos.relative(d));
			if (beside.getFluidState().is(FluidTags.LAVA) && d != Direction.DOWN) return false;
			if (d != Direction.DOWN && !beside.getFluidState().isEmpty()) wet = true;
			else if (beside.isAir()) dry = true;
		}
		if (wet && dry) return false;
		// Nobody loses the ground under the feet.
		for (ServerPlayer p : s.level.players()) if (pos.getY() < p.getY() && p.getY() - pos.getY() < 4 && Math.abs(pos.getX() + 0.5 - p.getX()) < 1.4 && Math.abs(pos.getZ() + 0.5 - p.getZ()) < 1.4) return false;
		return true;
	}

	// ------------------------------------------------------------------ protection

	/** Sees trouble before it arrives. */
	private void watch(Swarm s) {
		ServerPlayer p = s.owner;
		if (s.danger > 0) s.danger--;
		if (p.isCreative() || p.isSpectator()) return;
		if (every(4)) for (Mob mob : mobs(s.level, p.position(), 9)) {
			if (mob.getTarget() != p) continue;
			boolean fuse = mob instanceof Creeper creeper && creeper.getSwellDir() > 0;
			if (fuse || mob instanceof Enemy && mob.distanceTo(p) < 5 && mob.hasLineOfSight(p)) alarm(s);
		}
		boolean guarded = s.squads.stream().anyMatch(q -> q.guards());
		for (Projectile shot : s.level.getEntitiesOfClass(Projectile.class, p.getBoundingBox().inflate(guarded ? 4.5 : 9), e -> e.isAlive() && e.getOwner() != p)) {
			Vec3 way = shot.getDeltaMovement(), to = p.getBoundingBox().getCenter().subtract(shot.position());
			if (way.lengthSqr() < 0.04 || way.normalize().dot(to.normalize()) < 0.8) continue;
			if (!guarded) alarm(s);
			else if (time - s.parried >= 5 && to.length() < 3.4 + way.length()) {
				s.parried = time;
				shot.setDeltaMovement(way.scale(-0.8));
				shot.setOwner(p);
				shot.needsSync = true;
				spark(s, shot.position());
			}
		}
	}

	private void alarm(Swarm s) {
		if (ending()) return;
		s.danger = DANGER;
		if (s.squads.stream().anyMatch(q -> q.form == Form.ARMOR)) return;
		// Whoever has nothing else to do, and if everybody is busy, whoever is closest.
		boolean any = false;
		for (NanoSquad q : s.squads) if (q.task == Task.IDLE || q.task == Task.RECALL || q.task == Task.DEFEND) any |= q.protect();
		if (!any) s.squads.stream().min(Comparator.comparingDouble(q -> q.at.distanceToSqr(s.owner.position()))).ifPresent(NanoSquad::protect);
		sound(s.owner, Sounds.nano("alarm"), 0.8F, 1);
	}

	@Override
	protected float damageTaken(ServerPlayer p, DamageSource source, float amount) {
		Swarm s = swarms.get(p.getUUID());
		if (s == null || amount <= 0 || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return amount;
		if (source.getEntity() != null && source.getEntity() != p || source.is(DamageTypeTags.IS_EXPLOSION) || source.is(DamageTypeTags.IS_PROJECTILE)) alarm(s);
		if (source.is(DamageTypeTags.IS_DROWNING) || source.is(DamageTypes.STARVE) || source.is(DamageTypes.MAGIC) || source.is(DamageTypes.WITHER)) return amount;
		double share = 0, cover = 0;
		for (NanoSquad q : s.squads) {
			share += q.cover * s.alive / s.squads.size();
			cover = Math.max(cover, q.cover);
		}
		if (cover <= 0) return amount;
		float taken = (float) (amount * (0.35 * cover + 0.35 * share / BOTS));
		if (time - s.hit >= 8) {
			s.hit = time;
			s.alive = Math.max(BOTS / 4, s.alive - (int) Math.ceil(Math.min(40, taken * 4)));
			CompoundTag tag = new CompoundTag();
			tag.putInt("owner", p.getId());
			tag.putFloat("n", taken);
			Vec3 from = source.getSourcePosition();
			if (from != null) {
				tag.putDouble("x", from.x);
				tag.putDouble("z", from.z);
			}
			watchers(s).forEach(v -> show(v, "nano_hit", tag.copy()));
			sound(p, Sounds.nano("clank"), 0.9F, 0.9F + random.nextFloat() * 0.2F);
		}
		return amount - taken;
	}

	void spark(Swarm s, Vec3 at) {
		CompoundTag tag = at(at);
		tag.putInt("owner", s.owner.getId());
		watchers(s).forEach(v -> show(v, "nano_spark", tag.copy()));
		sound(s.level, at, Sounds.nano("clank"), 0.8F, 1.2F + random.nextFloat() * 0.2F);
	}

	/** Damage in the name of the owner, but not by the owner's hand. */
	boolean hit(Swarm s, LivingEntity victim, float damage) {
		return victim.hurtServer(s.level, new DamageSource(s.level.damageSources().playerAttack(s.owner).typeHolder(), null, s.owner), damage);
	}

	// ------------------------------------------------------------------ telling the clients

	List<ServerPlayer> watchers(Swarm s) {
		return match.online().stream().filter(v -> v == s.owner || v.level() == s.level && (v.distanceToSqr(s.owner) < 96 * 96 || s.squads.stream().anyMatch(q -> v.distanceToSqr(q.at) < 64 * 64))).toList();
	}

	private void send(Swarm s) {
		if (time - s.sentAt < 2) return;
		int[] now = new int[s.squads.size() * FIELDS];
		for (int i = 0; i < s.squads.size(); i++) s.squads.get(i).write(now, i * FIELDS);
		if (time - s.sentAt < 10 && java.util.Arrays.equals(now, s.sent)) return;
		s.sent = now;
		s.sentAt = time;
		CompoundTag tag = new CompoundTag();
		tag.putInt("owner", s.owner.getId());
		tag.putInt("alive", s.alive);
		tag.putInt("danger", s.danger);
		tag.putIntArray("squads", now);
		watchers(s).forEach(v -> show(v, "nano", tag.copy()));
	}
}
