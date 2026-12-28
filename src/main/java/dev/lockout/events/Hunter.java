package dev.lockout.events;

import dev.lockout.Lockout;
import dev.lockout.game.Marks;
import dev.lockout.game.Match;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * One more player in the world, and he is after the others. Belongs to the run like the snail, but he can be killed,
 * and then he is gone for good.
 */
final class Hunter {
	static final int AWAY = 100;
	/** Further away than this he is taken out of the world and comes back closer. */
	private static final double TOO_FAR = 190;
	private static final List<EquipmentSlot> ARMOR = List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET);

	/** Whatever he builds and breaks stays, as with any other player. */
	static final Human.Hands REAL = new Human.Hands() {
		@Override
		public void put(ServerLevel level, BlockPos pos, BlockState state) {
			level.setBlock(pos, Block.updateFromNeighbourShapes(state, level, pos), 3);
		}

		@Override
		public void take(ServerLevel level, BlockPos pos) {
			level.destroyBlock(pos, !Run.natural(level.getBlockState(pos)));
		}
	};

	private final Match match;
	private final EventsMode mode;
	private final Map<EquipmentSlot, ItemStack> wears = new HashMap<>();
	private Human human;
	private Puppet body;
	private ServerLevel level;
	private Vec3 pos;
	private float health = 20;
	private int age;
	/** Ticks until he is in the world again. */
	private int away;
	private int distance = AWAY;
	private ServerPlayer prey;
	private boolean preyDied;
	/** The last place in his world where he knows somebody was. */
	private final Map<UUID, Vec3> exits = new HashMap<>();
	private final Map<UUID, Vec3> entries = new HashMap<>();
	private final Map<UUID, ServerLevel> worlds = new HashMap<>();
	private int following;
	private int upgrade = -1;
	private int supplies;
	private int blocks = 48;
	private double closest;
	private Vec3 preyAt = Vec3.ZERO;
	private int since;

	Hunter(EventsMode mode, Match match, ServerLevel level, Vec3 pos, int away) {
		this.mode = mode;
		this.match = match;
		this.level = level;
		this.pos = pos;
		this.away = away;
	}

	static Hunter load(EventsMode mode, Match match, CompoundTag tag) {
		ServerLevel level = match.server.getLevel(ResourceKey.create(Registries.DIMENSION, Identifier.parse(tag.getStringOr("level", "minecraft:overworld"))));
		Hunter h = new Hunter(mode, match, level == null ? match.server.overworld() : level, new Vec3(tag.getDoubleOr("x", 0), tag.getDoubleOr("y", 64), tag.getDoubleOr("z", 0)), 100);
		h.health = tag.getFloatOr("health", 20);
		h.blocks = tag.getIntOr("blocks", 48);
		return h;
	}

	CompoundTag save() {
		CompoundTag tag = Run.at(pos);
		tag.putString("level", level.dimension().identifier().toString());
		tag.putFloat("health", body == null ? health : body.getHealth());
		tag.putInt("blocks", human == null ? blocks : human.blocks);
		return tag;
	}

	/** For the row on the screen. */
	CompoundTag view() {
		CompoundTag tag = save();
		tag.putBoolean("away", body == null);
		return tag;
	}

	boolean owns(Entity entity) {
		return body != null && entity == body;
	}

	Human human() {
		return human;
	}

	/** He is no part of any event, so somebody has to clean up after him. */
	void remove() {
		if (body != null) body.discard();
		body = null;
		human = null;
	}

	private boolean reachable(ServerPlayer p) {
		return p.isAlive() && !p.isCreative() && !p.isSpectator() && p.level().dimension() != Lockout.STAGE;
	}

	/** @return false once he is dead */
	boolean tick() {
		age++;
		for (ServerPlayer p : match.playing()) {
			// Remembers where everybody went through a portal and where they came out.
			ServerLevel now = p.level(), last = worlds.put(p.getUUID(), now);
			if (last != null && last != now) entries.put(p.getUUID(), p.position());
			if (now == level) exits.put(p.getUUID(), p.position());
		}
		if (body != null && body.isDeadOrDying()) {
			die();
			return false;
		}
		if (body != null && body.isRemoved()) {
			health = body.getHealth();
			body = null;
			human = null;
			away = 40;
		}
		choose();
		if (body == null) {
			if (away > 0) away--;
			else if (prey != null) enter();
		} else live();
		if (age % 5 == 0) {
			CompoundTag tag = view();
			tag.putString("id", "hunter");
			tag.putString("what", "hunter_at");
			for (ServerPlayer p : match.online()) match.effect(p, "event", tag.copy());
		}
		return true;
	}

	/** The nearest one, but nobody changes his mind all the time. */
	private void choose() {
		if (prey != null && (prey.isRemoved() || !match.playing().contains(prey))) {
			UUID id = prey.getUUID();
			prey = match.playing().stream().filter(p -> p.getUUID().equals(id)).findFirst().orElse(null);
		}
		if (prey != null && !prey.isAlive()) {
			if (!preyDied) {
				preyDied = true;
				if (human != null && prey.level() == level && prey.distanceTo(body) < 8) {
					human.celebrate();
					say("win", 2);
				}
			}
		} else preyDied = false;
		if (age % 20 != 0 && prey != null && reachable(prey)) return;
		ServerPlayer best = null;
		double least = Double.MAX_VALUE;
		for (ServerPlayer p : match.playing()) {
			if (!reachable(p)) continue;
			double d = p.level() != level ? 1e6 : p.position().distanceTo(pos) * (p == prey ? 0.65 : 1);
			if (d >= least) continue;
			least = d;
			best = p;
		}
		if (best != null) prey = best;
	}

	// ------------------------------------------------------------------ in and out of the world

	private void enter() {
		if (!reachable(prey)) return;
		if (level != prey.level() || pos.distanceTo(prey.position()) > TOO_FAR || distance == AWAY) {
			BlockPos spot = null;
			for (int far = distance; spot == null && far >= 24; far = far * 2 / 3) spot = place(prey, far);
			if (spot == null) {
				away = 40;
				return;
			}
			level = prey.level();
			pos = Vec3.atBottomCenterOf(spot);
		}
		distance = 0;
		body = new Puppet(level);
		body.tough = true;
		body.snapTo(pos.x, pos.y, pos.z, 0, 0);
		Vec3 d = prey.position().subtract(pos);
		float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
		body.setYRot(yaw);
		body.setYHeadRot(yaw);
		body.setYBodyRot(yaw);
		body.setComponent(DataComponents.PROFILE, Faces.HUNTER);
		body.setCustomName(Component.translatable("event.lockout.hunter.name"));
		body.setCustomNameVisible(true);
		body.setHideDescription(true);
		body.setHealth(Math.max(4, health));
		// On the bar with all the other players.
		body.getAttribute(Attributes.WAYPOINT_TRANSMIT_RANGE).setBaseValue(6e7);
		body.addTag(Run.TAG);
		Run.guard(body);
		human = new Human(body, REAL, level.getRandom());
		human.strength = 0.9;
		human.blocks = Math.max(24, blocks);
		human.bucket = true;
		human.boxes = 1;
		human.limit = (victim, amount) -> victim instanceof ServerPlayer p && match.settings.get("event_intensity").equals("calm") ? Math.min(amount, Math.max(0, p.getHealth() + p.getAbsorptionAmount() - 2)) : amount;
		if (wears.isEmpty()) outfit(true);
		else dress();
		following = 0;
		preyAt = Vec3.ZERO;
		closest = 1e9;
		since = age;
		level.addFreshEntity(body);
		match.markDirty();
	}

	/** A place to stand about that far from somebody: on the surface, or wherever there is room at their height. */
	private BlockPos place(ServerPlayer near, int far) {
		ServerLevel in = near.level();
		var random = in.getRandom();
		boolean roof = in.dimensionType().hasCeiling();
		for (int i = 0; i < 40; i++) {
			double angle = random.nextDouble() * Math.PI * 2;
			int x = near.getBlockX() + (int) Math.round(Math.sin(angle) * far), z = near.getBlockZ() + (int) Math.round(Math.cos(angle) * far);
			if (!in.hasChunk(x >> 4, z >> 4) || !in.getWorldBorder().isWithinBounds(new BlockPos(x, 64, z))) continue;
			if (!roof) {
				BlockPos top = new BlockPos(x, in.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
				if (Run.standable(in, top)) return top;
				continue;
			}
			BlockPos ground = Run.ground(in, x, z, near.getBlockY(), 30, 40);
			if (ground != null) return ground;
		}
		return null;
	}

	private void leave(int ticks, int distance) {
		health = body.getHealth();
		blocks = human.blocks;
		for (EquipmentSlot s : ARMOR) wears.put(s, body.getItemBySlot(s).copy());
		remove();
		away = ticks;
		this.distance = distance;
	}

	private void live() {
		pos = body.position();
		level = human.level();
		if (age % 10 == 0) level.getChunkSource().addTicketWithRadius(TicketType.ENDER_PEARL, ChunkPos.containing(body.blockPosition()), 3);
		human.target = null;
		if (prey == null || !reachable(prey)) {
			human.go(pos, 3);
			human.tick();
			return;
		}
		if (prey.level() != level) {
			follow();
			return;
		}
		following = 0;
		double far = prey.distanceTo(body);
		boolean watched = match.playing().stream().anyMatch(p -> p.level() == level && p.distanceTo(body) < 40);
		if (far > TOO_FAR && !watched) {
			// He runs all that way, only that nobody sees it.
			leave((int) Math.min(1200, (far - AWAY) * 3.6), AWAY);
			return;
		}
		if (human.lost > 400 && !watched) {
			leave(100, 60);
			return;
		}
		// Somewhere between flooded caves everybody loses the way. As long as nobody sees it, he turns up elsewhere.
		if (far < 24 || far < closest - 6 || preyAt.distanceTo(prey.position()) > 40) {
			closest = far;
			preyAt = prey.position();
			since = age;
		} else if (age - since > 1100 && !watched) {
			leave(60, 60);
			return;
		}
		if (body.getY() < level.getMinY() - 12) {
			// Nobody has pushed him, or he would be dead. Then he had a pearl.
			leave(100, 60);
			return;
		}
		human.target = prey;
		if (age % 40 == 0) shop(far);
		human.tick();
	}

	/** Runs to the portal the other one has taken, and comes out behind him. */
	private void follow() {
		Vec3 exit = exits.get(prey.getUUID());
		following++;
		if (exit != null && exit.distanceTo(pos) < TOO_FAR && following < 900 && exit.distanceTo(pos) > 1.8) {
			human.go(exit, 1.2);
			human.tick();
			return;
		}
		Vec3 entry = entries.getOrDefault(prey.getUUID(), prey.position());
		sound(SoundEvents.PORTAL_TRAVEL, 0.2F, 1.2F);
		leave(80, entry.distanceTo(prey.position()) < 12 ? 24 : 0);
		if (distance == 0) {
			level = prey.level();
			pos = entry;
			if (entry.distanceTo(prey.position()) > TOO_FAR) distance = AWAY;
		}
	}

	private void sound(net.minecraft.sounds.SoundEvent sound, float volume, float pitch) {
		level.playSound(null, pos.x, pos.y, pos.z, sound, net.minecraft.sounds.SoundSource.PLAYERS, volume, pitch);
	}

	// ------------------------------------------------------------------ gear

	/** How good a piece of armour is. */
	private static double worth(ItemStack s, EquipmentSlot slot) {
		double[] sum = {0};
		s.forEachModifier(slot, (attribute, modifier) -> {
			if (attribute.is(Attributes.ARMOR)) sum[0] += modifier.amount();
			if (attribute.is(Attributes.ARMOR_TOUGHNESS)) sum[0] += modifier.amount() * 0.6;
			if (attribute.is(Attributes.KNOCKBACK_RESISTANCE)) sum[0] += modifier.amount();
		});
		return s.isEmpty() ? -1 : sum[0] + s.getEnchantments().size() * 0.2;
	}

	private static ItemStack copy(ItemStack s) {
		ItemStack c = s.copyWithCount(1);
		c.setDamageValue(0);
		return c;
	}

	private ItemStack armor(EquipmentSlot slot) {
		ItemStack s = prey.getItemBySlot(slot);
		return s.isEmpty() || Marks.borrowed(s) || Marks.locked(s) || worth(s, slot) <= 0 ? ItemStack.EMPTY : s;
	}

	/** Sees what the other one has on, and some time later he has the same. He never gets worse. */
	private void shop(double far) {
		if (upgrade > 0) {
			upgrade -= 40;
			return;
		}
		if (upgrade == 0 || upgrade < -1) {
			if (!human.packing()) human.pack(() -> outfit(false));
			upgrade = -1;
			return;
		}
		boolean better = ARMOR.stream().anyMatch(s -> worth(armor(s), s) > worth(body.getItemBySlot(s), s) + 0.1);
		ItemStack blade = best(prey, Human::damage);
		if (better || Human.damage(blade) > Human.damage(human.weapon) + 0.1) upgrade = 120 + level.getRandom().nextInt(5) * 40;
		else if (++supplies % 30 == 0) stock();
	}

	private void outfit(boolean first) {
		for (EquipmentSlot s : ARMOR) {
			ItemStack his = armor(s);
			if (worth(his, s) > worth(body.getItemBySlot(s), s)) body.setItemSlot(s, copy(his));
		}
		arm(human, prey);
		if (first) stock();
		for (EquipmentSlot s : ARMOR) wears.put(s, body.getItemBySlot(s).copy());
	}

	private void dress() {
		for (EquipmentSlot s : ARMOR) body.setItemSlot(s, wears.getOrDefault(s, ItemStack.EMPTY).copy());
		arm(human, prey);
		stock();
	}

	private void stock() {
		human.blocks = Math.max(human.blocks, 32);
		int meals = human.food.stream().filter(s -> !s.is(Items.GOLDEN_APPLE)).mapToInt(ItemStack::getCount).sum();
		if (meals < 6) human.food.add(new ItemStack(Items.COOKED_BEEF, 6 - meals));
		int apples = 0;
		for (int i = 0; i < prey.getInventory().getContainerSize(); i++) if (prey.getInventory().getItem(i).is(Items.GOLDEN_APPLE)) apples += prey.getInventory().getItem(i).getCount();
		if (apples > 0 && human.food.stream().noneMatch(s -> s.is(Items.GOLDEN_APPLE))) human.food.add(new ItemStack(Items.GOLDEN_APPLE, Math.min(2, apples)));
	}

	private static ItemStack best(ServerPlayer from, java.util.function.ToDoubleFunction<ItemStack> worth) {
		ItemStack best = ItemStack.EMPTY;
		double most = 0;
		Inventory inv = from.getInventory();
		for (int i = 0; i < inv.getContainerSize(); i++) {
			ItemStack s = inv.getItem(i);
			// Tools of this mod that only somebody with a screen can use are of no use to him.
			if (s.isEmpty() || Marks.borrowed(s) || Marks.locked(s) || !BuiltInRegistries.ITEM.getKey(s.getItem()).getNamespace().equals("minecraft")) continue;
			double now = worth.applyAsDouble(s);
			if (now <= most) continue;
			most = now;
			best = s;
		}
		return best;
	}

	/** Weapons and tools as good as those of somebody else, but at least of stone. */
	static void arm(Human human, ServerPlayer from) {
		ItemStack blade = best(from, s -> s.is(Items.MACE) || s.is(Items.TRIDENT) ? 0 : Human.damage(s));
		if (Human.damage(blade) > Math.max(4, Human.damage(human.weapon))) human.weapon = copy(blade);
		else if (human.weapon.isEmpty()) human.weapon = new ItemStack(Items.STONE_SWORD);
		human.pickaxe = tool(human.pickaxe, best(from, s -> s.is(ItemTags.PICKAXES) ? s.getDestroySpeed(Blocks.STONE.defaultBlockState()) : 0), Items.STONE_PICKAXE, Blocks.STONE);
		human.axe = tool(human.axe, best(from, s -> s.is(ItemTags.AXES) ? s.getDestroySpeed(Blocks.OAK_LOG.defaultBlockState()) : 0), Items.STONE_AXE, Blocks.OAK_LOG);
		human.shovel = tool(human.shovel, best(from, s -> s.is(ItemTags.SHOVELS) ? s.getDestroySpeed(Blocks.DIRT.defaultBlockState()) : 0), Items.STONE_SHOVEL, Blocks.DIRT);
		ItemStack bow = best(from, s -> s.is(Items.BOW) ? 1 : 0);
		if (!bow.isEmpty() && human.bow.isEmpty()) {
			human.bow = copy(bow);
			human.arrows = 24;
		}
		if (!best(from, s -> s.is(Items.SHIELD) ? 1 : 0).isEmpty()) human.body.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
		human.hold(human.weapon);
	}

	private static ItemStack tool(ItemStack has, ItemStack his, net.minecraft.world.item.Item least, Block on) {
		ItemStack best = has.isEmpty() ? new ItemStack(least) : has;
		return !his.isEmpty() && his.getDestroySpeed(on.defaultBlockState()) > best.getDestroySpeed(on.defaultBlockState()) ? copy(his) : best;
	}

	// ------------------------------------------------------------------ the end

	private void say(String what, int count) {
		Component line = Component.translatable("event.lockout.hunter." + what + (1 + level.getRandom().nextInt(count)));
		for (ServerPlayer p : match.online()) p.sendSystemMessage(Component.translatable("chat.type.text", Component.translatable("event.lockout.hunter.name"), line));
	}

	private void die() {
		var random = level.getRandom();
		Vec3 at = body.position().add(0, 0.8, 0);
		List<ItemStack> drops = new ArrayList<>();
		// Everything he carries, as from any player. What he copied has seen better days.
		List<ItemStack> worn = new ArrayList<>(List.of(human.weapon, human.pickaxe, human.axe, human.shovel, human.bow, body.getOffhandItem()));
		for (EquipmentSlot s : ARMOR) worn.add(body.getItemBySlot(s));
		for (ItemStack s : worn) {
			if (s.isEmpty()) continue;
			ItemStack c = s.copy();
			if (c.isDamageableItem()) c.setDamageValue((int) (c.getMaxDamage() * (0.45 + random.nextDouble() * 0.45)));
			drops.add(c);
		}
		for (ItemStack s : human.food) if (!s.isEmpty()) drops.add(s.copy());
		if (human.arrows > 0) drops.add(new ItemStack(Items.ARROW, human.arrows));
		for (int n = human.blocks; n > 0; n -= 64) drops.add(new ItemStack(Items.COBBLESTONE, Math.min(64, n)));
		drops.add(new ItemStack(Items.WATER_BUCKET));
		for (ItemStack s : drops) {
			var item = new net.minecraft.world.entity.item.ItemEntity(level, at.x, at.y, at.z, s, random.nextGaussian() * 0.12, 0.25, random.nextGaussian() * 0.12);
			item.setDefaultPickUpDelay();
			level.addFreshEntity(item);
		}
		LivingEntity by = body.getKillCredit();
		Component line = by == null ? Component.translatable("event.lockout.hunter.died") : Component.translatable("event.lockout.hunter.killed", by.getDisplayName());
		for (ServerPlayer p : match.online()) {
			p.sendSystemMessage(line);
			Run.sound(p, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 0.8F, 1);
		}
		say("lose", 3);
		if (by instanceof ServerPlayer p) mode.succeeded(p);
		// The body stays for a second, as every dead body does.
		body = null;
		human = null;
	}

	/** The introduction. He himself belongs to the run. */
	static final class Arrival extends Run {
		@Override
		protected void start() {
			ServerPlayer p = choose(players());
			mode.release(new Hunter(mode, match, p.level(), p.position(), 0));
			each(x -> sound(x, SoundEvents.RAID_HORN.value(), 1.2F, 0.8F));
		}
	}
}
