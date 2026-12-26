package dev.lockout.mole;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.entity.animal.sheep.Sheep;
import net.minecraft.world.entity.monster.Silverfish;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.RedstoneLampBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/** The honest work: notices what everybody does and what of it belongs to a quest. */
final class Works {
	/** Something in the town that is broken for as long as somebody has to mend it. */
	private static final class Fixture {
		final String kind;
		final int number;
		final BlockPos at;
		final BlockState broken, whole;
		boolean open;
		int rest;

		Fixture(String kind, int number, BlockPos at, BlockState broken, BlockState whole) {
			this.kind = kind;
			this.number = number;
			this.at = at;
			this.broken = broken;
			this.whole = whole;
		}
	}

	private record Regrowth(BlockPos at, BlockState state, int when) {
	}

	private final MoleMode mode;
	private final ServerLevel level;
	private final List<Fixture> fixtures = new ArrayList<>();
	private final List<Regrowth> growing = new ArrayList<>();
	private final List<Sheep> sheep = new ArrayList<>();
	private final Map<Miner, List<Silverfish>> vermin = new HashMap<>();
	private final List<Villager> villagers = new ArrayList<>();
	private int shorn;

	Works(MoleMode mode) {
		this.mode = mode;
		level = mode.level();
		BlockState air = Blocks.AIR.defaultBlockState();
		each("pipes", Town.PIPES, s -> air);
		int[][] fuse = new int[4][];
		for (int i = 0; i < 4; i++) fuse[i] = new int[] {Town.FUSE_FROM[0], 0, Town.FUSE_FROM[2] - 1 - i - (i > 1 ? 1 : 0)};
		each("fuse", fuse, s -> air);
		int[][] rails = new int[Town.RAIL_GAPS.length][];
		for (int i = 0; i < rails.length; i++) rails[i] = new int[] {Town.RAIL_GAPS[i], Town.DEEP, Town.RAIL_Z};
		each("rails", rails, s -> air);
		each("candles", Town.CANDLES, s -> s.setValue(BlockStateProperties.LIT, false));
		each("dig", Town.DIGS, s -> Blocks.SUSPICIOUS_GRAVEL.defaultBlockState());
		// The valves stand open, so the mended state is the other one.
		for (int i = 0; i < Town.VALVES.length; i++) {
			BlockPos at = Town.pos(Town.VALVES[i]);
			BlockState shut = mode.ground.original(at);
			fixtures.add(new Fixture("valves", i, at, shut, shut.hasProperty(LeverBlock.POWERED) ? shut.setValue(LeverBlock.POWERED, true) : shut));
		}
	}

	private void each(String kind, int[][] places, java.util.function.UnaryOperator<BlockState> broken) {
		for (int i = 0; i < places.length; i++) {
			BlockPos at = Town.pos(places[i]);
			BlockState whole = mode.ground.original(at);
			fixtures.add(new Fixture(kind, i, at, broken.apply(whole), whole));
		}
	}

	// ---- inhabitants

	void populate() {
		int[][] places = {{-44, -36}, {-46, -34}, {-42, -34}, {-47, -37}, {-43, -38}, {-45, -33}};
		for (int[] p : places) {
			Sheep s = spawn(EntityTypes.SHEEP, Town.vec(p[0], 0, p[1]), 0);
			if (s != null) sheep.add(s);
		}
		for (int[] p : new int[][] {{-26, -39}, {-26, -35}}) still(spawn(EntityTypes.COW, Town.vec(p[0], 0, p[1]), 90));
		villager(-15, 15, -90);
		villager(-39, 30, -90);
	}

	private void villager(double x, double z, float yaw) {
		Villager v = spawn(EntityTypes.VILLAGER, Town.vec(x, 0, z), yaw);
		if (v == null) return;
		still(v);
		villagers.add(v);
	}

	private static void still(Mob mob) {
		if (mob != null) mob.setNoAi(true);
	}

	private <T extends Mob> T spawn(EntityType<T> type, Vec3 at, float yaw) {
		T mob = type.create(level, EntitySpawnReason.EVENT);
		if (mob == null) return null;
		mob.snapTo(at.x, at.y, at.z, yaw, 0);
		mob.setYHeadRot(yaw);
		mob.setYBodyRot(yaw);
		mob.setPersistenceRequired();
		mob.setPermanentlyInvulnerable(!(mob instanceof Silverfish));
		level.addFreshEntity(mob);
		return mob;
	}

	// ---- tools

	/** Everything somebody needs for their quests, and the pickaxe everybody has. */
	void equip(Miner m) {
		if (m.player == null) return;
		give(m, tool(Items.IRON_PICKAXE), 1);
		for (Quest q : m.quests) if (!q.finished()) equip(m, q);
	}

	private void equip(Miner m, Quest q) {
		switch (q.id) {
			case "wool" -> give(m, tool(Items.SHEARS), 1);
			case "milk" -> give(m, new ItemStack(Items.BUCKET), 1);
			case "pipes" -> give(m, new ItemStack(item("waxed_oxidized_copper")), q.now().goal() - q.progress);
			case "fuse" -> give(m, new ItemStack(Items.REDSTONE), q.now().goal() - q.progress);
			case "fish" -> give(m, rod(), 1);
			case "candles" -> give(m, tool(Items.FLINT_AND_STEEL), 1);
			case "vermin" -> give(m, tool(Items.IRON_SWORD), 1);
			case "targets" -> {
				give(m, tool(Items.BOW), 1);
				give(m, new ItemStack(Items.ARROW), 32);
			}
			case "dig" -> give(m, tool(Items.BRUSH), 1);
			case "rails" -> {
				if (q.step == 0) give(m, new ItemStack(Items.RAIL), 3 - q.progress);
			}
			default -> {
			}
		}
	}

	private static ItemStack tool(Item item) {
		ItemStack stack = new ItemStack(item);
		stack.set(DataComponents.UNBREAKABLE, net.minecraft.util.Unit.INSTANCE);
		return stack;
	}

	/** Nobody wants to wait half a minute for a cod. */
	private ItemStack rod() {
		ItemStack rod = tool(Items.FISHING_ROD);
		var all = level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT);
		rod.enchant(all.getOrThrow(net.minecraft.world.item.enchantment.Enchantments.LURE), 5);
		return rod;
	}

	static Item item(String id) {
		return net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(net.minecraft.resources.Identifier.parse(id));
	}

	private void give(Miner m, ItemStack stack, int count) {
		if (m.player == null || count <= 0) return;
		stack.setCount(count);
		m.player.getInventory().add(stack);
	}

	private static int count(ServerPlayer player, Predicate<ItemStack> what) {
		int n = 0;
		var inventory = player.getInventory();
		for (int i = 0; i < inventory.getContainerSize(); i++) if (what.test(inventory.getItem(i))) n += inventory.getItem(i).getCount();
		return n;
	}

	private static void take(ServerPlayer player, Predicate<ItemStack> what, int count) {
		var inventory = player.getInventory();
		for (int i = 0; i < inventory.getContainerSize() && count > 0; i++) {
			ItemStack stack = inventory.getItem(i);
			if (!what.test(stack)) continue;
			int n = Math.min(count, stack.getCount());
			stack.shrink(n);
			count -= n;
		}
	}

	/** What a step asks for by name. Any fish is a fish and any wool is wool. */
	private static Predicate<ItemStack> matches(String id) {
		return switch (id) {
			case "cod" -> s -> s.is(ItemTags.FISHES);
			case "white_wool" -> s -> s.is(ItemTags.WOOL);
			default -> {
				Item item = item(id);
				yield s -> s.is(item);
			}
		};
	}

	// ---- progress

	private Quest doing(Miner m, String... kinds) {
		if (m == null || !m.alive) return null;
		for (Quest q : m.quests) if (!q.finished()) for (String kind : kinds) if (q.now().kind().equals(kind)) return q;
		return null;
	}

	private void progress(Miner m, Quest q, int amount) {
		String id = q.id;
		int before = q.step;
		q.advance(amount);
		if (!q.finished() && q.step != before && q.now().kind().equals("wait")) q.readyAt = mode.now() + q.now().goal();
		mode.progressed(m, q, q.step != before);
		if (q.finished()) tidy(m, id);
	}

	/** Takes back the tools nobody needs any more. */
	private void tidy(Miner m, String id) {
		if (m.player == null) return;
		String tool = switch (id) {
			case "wool" -> "shears";
			case "milk" -> "bucket";
			case "fish" -> "fishing_rod";
			case "candles" -> "flint_and_steel";
			case "vermin" -> "iron_sword";
			case "targets" -> "bow";
			case "dig" -> "brush";
			case "bread" -> "wheat";
			case "iron" -> "iron_ingot";
			default -> null;
		};
		if (tool != null) take(m.player, matches(tool), 64);
		if (id.equals("targets")) take(m.player, matches("arrow"), 64);
		if (id.equals("bread")) take(m.player, matches("bread"), 64);
	}

	/** An apprentice needs no hands: after a while the step is simply done. */
	void complete(Miner m, Quest q) {
		if (q.finished()) return;
		q.next();
		if (!q.finished() && q.now().kind().equals("wait")) q.readyAt = mode.now() + q.now().goal();
		mode.progressed(m, q, true);
	}

	// ---- every tick

	void tick() {
		int now = mode.now();
		growing.removeIf(g -> {
			if (now < g.when) return false;
			level.setBlock(g.at, g.state, Ground.FLAGS);
			return true;
		});
		if (now % 10 == 0) {
			fixtures.forEach(this::check);
			lamp();
			for (Miner m : mode.miners) if (m.alive && m.player != null) look(m);
			for (Villager v : villagers) greet(v);
		}
		if (now % 5 == 0) arrows();
		if (!sheep.isEmpty() && sheep.stream().allMatch(Sheep::isSheared) && ++shorn > 200) {
			shorn = 0;
			sheep.forEach(s -> s.setSheared(false));
		}
		vermin.entrySet().removeIf(e -> {
			e.getValue().removeIf(Entity::isRemoved);
			boolean over = doing(e.getKey(), "vermin") == null || !e.getKey().here() || e.getKey().body().position().distanceTo(Town.vec(29, 0, -31)) > 30;
			if (over) e.getValue().forEach(Entity::discard);
			return over || e.getValue().isEmpty();
		});
	}

	void greet(Villager v) {
		LivingEntity near = null;
		for (Miner m : mode.miners) if (m.here() && m.body().distanceTo(v) < 6 && (near == null || m.body().distanceTo(v) < near.distanceTo(v))) near = m.body();
		if (near == null) return;
		Vec3 way = near.position().subtract(v.position());
		float yaw = (float) Math.toDegrees(Math.atan2(-way.x, way.z));
		v.setYHeadRot(yaw);
		v.setYBodyRot(yaw);
		v.setYRot(yaw);
	}

	private void check(Fixture f) {
		boolean needed = mode.miners.stream().anyMatch(m -> wants(m, f));
		if (needed && !f.open && mode.now() >= f.rest) {
			f.open = true;
			level.setBlock(f.at, f.broken, Ground.FLAGS);
			if (f.kind.equals("pipes")) level.sendParticles(ParticleTypes.CLOUD, f.at.getX() + 0.5, f.at.getY() + 0.5, f.at.getZ() + 0.8, 12, 0.2, 0.2, 0.2, 0.05);
		} else if (!needed && f.open) {
			f.open = false;
			level.setBlock(f.at, f.whole, Ground.FLAGS);
		}
	}

	private boolean wants(Miner m, Fixture f) {
		Quest q = m.human() ? doing(m, f.kind) : null;
		return q != null && !q.done.contains(f.number) && f.number < Math.max(q.now().goal(), f.kind.equals("fuse") ? 4 : 99);
	}

	/** The lamp at the end of the fuse line shows whether there is power. */
	private void lamp() {
		boolean on = fixtures.stream().noneMatch(f -> f.kind.equals("fuse") && f.open);
		for (int y = 0; y < 2; y++) {
			BlockPos at = Town.pos(Town.FUSE_TO[0], y, Town.FUSE_TO[2]);
			BlockState state = level.getBlockState(at);
			if (state.hasProperty(RedstoneLampBlock.LIT) && state.getValue(RedstoneLampBlock.LIT) != on) level.setBlock(at, state.setValue(RedstoneLampBlock.LIT, on), Ground.FLAGS);
		}
	}

	/** Things nobody reports by themselves. */
	private void look(Miner m) {
		ServerPlayer p = m.player;
		Quest craft = doing(m, "craft");
		if (craft != null && count(p, matches("bread")) >= craft.now().goal()) progress(m, craft, craft.now().goal());
		for (Quest q : m.quests) if (!q.finished() && q.now().kind().equals("wait") && q.readyAt >= 0 && mode.now() >= q.readyAt) progress(m, q, q.now().goal());
		Quest hunt = doing(m, "vermin");
		if (hunt != null && !vermin.containsKey(m) && p.position().distanceTo(Town.vec(29, 0, -31)) < 13) {
			List<Silverfish> list = new ArrayList<>();
			int[][] holes = {{25, -34}, {32, -35}, {31, -27}, {24, -28}, {29, -33}};
			for (int i = 0; i < hunt.now().goal() - hunt.progress; i++) {
				int[] at = holes[i % holes.length];
				Silverfish s = spawn(EntityTypes.SILVERFISH, Town.vec(at[0], 0, at[1]), 0);
				if (s == null) continue;
				s.setTarget(p);
				list.add(s);
				level.sendParticles(ParticleTypes.POOF, s.getX(), s.getY() + 0.3, s.getZ(), 10, 0.3, 0.2, 0.3, 0.02);
			}
			mode.sound(p.position(), SoundEvents.SILVERFISH_AMBIENT, 1.5F, 0.7F);
			vermin.put(m, list);
		}
		// Digging leaves plain gravel behind. Whoever stands closest with a brush has done it.
		Quest dig = doing(m, "dig");
		if (dig != null) for (Fixture f : fixtures) {
			if (!f.kind.equals("dig") || !f.open || !level.getBlockState(f.at).is(Blocks.GRAVEL) || p.distanceToSqr(Vec3.atCenterOf(f.at)) > 36) continue;
			mended(m, dig, f);
			for (Entity e : level.getEntities((Entity) null, new AABB(f.at).inflate(2), e -> e instanceof net.minecraft.world.entity.item.ItemEntity)) e.discard();
		}
	}

	private void arrows() {
		for (Miner m : mode.miners) {
			Quest q = m.player == null ? null : doing(m, "shoot");
			if (q == null) continue;
			for (AbstractArrow arrow : level.getEntitiesOfClass(AbstractArrow.class, new AABB(Town.pos(Town.TARGETS[1])).inflate(8, 6, 4), a -> a.getOwner() == m.player && a.isInGround())) {
				for (int[] t : Town.TARGETS) {
					if (q.finished() || !q.now().kind().equals("shoot") || !new AABB(Town.pos(t)).inflate(0.3).contains(arrow.position())) continue;
					arrow.discard();
					mode.sound(arrow.position(), SoundEvents.ARROW_HIT_PLAYER, 1, 1);
					level.sendParticles(ParticleTypes.FIREWORK, arrow.getX(), arrow.getY(), arrow.getZ() + 0.4, 14, 0.2, 0.2, 0.2, 0.08);
					progress(m, q, 1);
					break;
				}
			}
		}
	}

	private void mended(Miner m, Quest q, Fixture f) {
		f.open = false;
		f.rest = mode.now() + 80;
		q.done.add(f.number);
		level.setBlock(f.at, f.whole, Ground.FLAGS);
		progress(m, q, 1);
	}

	// ---- hands

	/** Something is missing where they look. The ray goes through the hole, so the block behind it does not count. */
	boolean gap(Miner m) {
		ServerPlayer p = m.player;
		Vec3 eye = p.getEyePosition(), end = eye.add(p.getLookAngle().scale(4.6));
		for (Fixture f : fixtures) {
			if (!f.open || !f.broken.isAir() || !wants(m, f)) continue;
			if (new AABB(f.at).inflate(0.1).clip(eye, end).isPresent() && use(m, f.at)) return true;
		}
		return false;
	}

	/** @return true when the click meant something here */
	boolean use(Miner m, BlockPos pos) {
		ServerPlayer p = m.player;
		if (m.crate) {
			Quest q = doing(m, "carry");
			if (q != null && Vec3.atCenterOf(pos).distanceTo(Town.vec(q.now().places()[0])) < 3) {
				m.crate = false;
				take(p, matches("barrel"), 9);
				mode.placed(p.position(), Blocks.OAK_PLANKS, 1, 0.7F);
				progress(m, q, 1);
				return true;
			}
		}
		for (Fixture f : fixtures) {
			Quest q = doing(m, f.kind);
			if (q == null || f.kind.equals("dig") || q.done.contains(f.number) || !f.open) continue;
			boolean gap = f.broken.isAir();
			if (gap ? pos.distManhattan(f.at) > 1 : !pos.equals(f.at)) continue;
			switch (f.kind) {
				case "pipes", "rails", "fuse" -> {
					take(p, matches(f.kind.equals("pipes") ? "waxed_oxidized_copper" : f.kind.equals("rails") ? "rail" : "redstone"), 1);
					mode.placed(Vec3.atCenterOf(f.at), f.kind.equals("pipes") ? Blocks.COPPER_BLOCK.weathering().unaffected() : f.kind.equals("rails") ? Blocks.IRON_BLOCK : Blocks.STONE, 1, 1);
					level.sendParticles(f.kind.equals("fuse") ? ParticleTypes.ELECTRIC_SPARK : ParticleTypes.WAX_ON, f.at.getX() + 0.5, f.at.getY() + 0.4, f.at.getZ() + 0.5, 12, 0.4, 0.3, 0.4, 0.05);
				}
				case "candles" -> {
					mode.sound(Vec3.atCenterOf(f.at), SoundEvents.FLINTANDSTEEL_USE, 1, 1);
					level.sendParticles(ParticleTypes.SMALL_FLAME, f.at.getX() + 0.5, f.at.getY() + 0.6, f.at.getZ() + 0.5, 8, 0.1, 0.1, 0.1, 0.01);
				}
				default -> {
					mode.sound(Vec3.atCenterOf(f.at), SoundEvents.LEVER_CLICK, 1, 0.7F);
					mode.sound(Vec3.atCenterOf(f.at), SoundEvents.IRON_DOOR_OPEN, 0.5F, 0.6F);
					level.sendParticles(ParticleTypes.SPLASH, f.at.getX() + 0.5, f.at.getY() + 0.5, f.at.getZ() + 0.5, 30, 0.5, 0.3, 0.5, 0.1);
				}
			}
			p.swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, true);
			mended(m, q, f);
			return true;
		}
		Quest mail = doing(m, "mail");
		if (mail != null) for (int i = 0; i < mail.now().places().length; i++) {
			if (mail.done.contains(i) || !pos.equals(Town.pos(mail.now().places()[i]))) continue;
			mail.done.add(i);
			take(p, matches("paper"), 1);
			mode.sound(Vec3.atCenterOf(pos), SoundEvents.BOOK_PAGE_TURN, 1, 1);
			progress(m, mail, 1);
			return true;
		}
		for (Quest q : m.quests) {
			if (q.finished() || !q.now().kind().equals("use") && !q.now().kind().equals("give")) continue;
			boolean hit = false;
			for (int[] at : q.now().places()) hit |= pos.distManhattan(Town.pos(at)) <= 1;
			if (!hit) continue;
			station(m, q);
			return true;
		}
		return false;
	}

	/** A machine, a stove or a cupboard: something goes in or comes out. */
	private void station(Miner m, Quest q) {
		ServerPlayer p = m.player;
		String item = q.now().item();
		Vec3 at = Town.vec(q.now().places()[0]).add(0, 0.6, 0);
		if (q.now().kind().equals("give")) {
			take(p, matches(item), 64);
			mode.sound(at, q.id.equals("wool") ? SoundEvents.UI_LOOM_TAKE_RESULT : SoundEvents.FIRE_AMBIENT, 1, 1);
			if (q.id.equals("wool")) take(p, matches("white_wool"), 64);
			else level.sendParticles(ParticleTypes.FLAME, at.x, at.y, at.z, 18, 0.35, 0.3, 0.35, 0.03);
			progress(m, q, 1);
			return;
		}
		switch (q.id) {
			case "iron" -> {
				give(m, new ItemStack(Items.IRON_INGOT), 6);
				mode.sound(at, SoundEvents.ANVIL_USE, 0.5F, 1.2F);
				level.sendParticles(ParticleTypes.LAVA, at.x, at.y, at.z, 8, 0.2, 0.2, 0.2, 0.1);
			}
			case "crate" -> {
				m.crate = true;
				give(m, new ItemStack(Items.BARREL), 1);
				mode.sound(at, SoundEvents.BARREL_OPEN, 1, 0.8F);
			}
			case "post" -> {
				give(m, new ItemStack(Items.PAPER), 3);
				mode.sound(at, SoundEvents.BOOK_PAGE_TURN, 1, 0.8F);
			}
			case "sample" -> mode.sound(at, SoundEvents.BREWING_STAND_BREW, 1, q.step == 0 ? 0.9F : 1.3F);
			case "rails" -> cart(p);
			default -> {
			}
		}
		progress(m, q, 1);
	}

	/** Off it goes, along the new rails and into the straw. */
	private void cart(ServerPlayer p) {
		Vec3 at = Town.vec(Town.RAIL_FROM, Town.DEEP, Town.RAIL_Z);
		mode.sound(at, SoundEvents.LEVER_CLICK, 1, 0.8F);
		AbstractMinecart cart = EntityTypes.CHEST_MINECART.create(level, EntitySpawnReason.EVENT);
		if (cart == null) return;
		cart.snapTo(at.x, at.y + 0.1, at.z, 0, 0);
		cart.setDeltaMovement(0.7, 0, 0);
		level.addFreshEntity(cart);
		mode.later(110, () -> {
			level.sendParticles(ParticleTypes.POOF, cart.getX(), cart.getY() + 0.4, cart.getZ(), 20, 0.4, 0.3, 0.4, 0.03);
			cart.discard();
		});
	}

	/** @return true when somebody may do nothing else with it */
	boolean use(Miner m, Entity target) {
		ServerPlayer p = m.player;
		if (target instanceof Sheep s && !s.isSheared()) {
			Quest q = doing(m, "shear");
			if (q == null) return true;
			s.setSheared(true);
			give(m, new ItemStack(Items.WOOL.white()), 1);
			mode.sound(s.position(), SoundEvents.SHEEP_SHEAR, 1, 1);
			p.swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, true);
			progress(m, q, 1);
		} else if (target instanceof Cow c) {
			Quest q = doing(m, "milk");
			if (q == null) return true;
			take(p, matches("bucket"), 1);
			give(m, new ItemStack(Items.MILK_BUCKET), 1);
			mode.sound(c.position(), SoundEvents.COW_MILK, 1, 1);
			progress(m, q, 1);
		} else if (target instanceof Villager v) {
			Quest q = m.quests.stream().filter(x -> !x.finished() && x.now().kind().equals("villager") && v.position().distanceTo(Town.vec(x.now().places()[0])) < 4).findFirst().orElse(null);
			if (q == null) {
				mode.sound(v.position(), SoundEvents.VILLAGER_AMBIENT, 1, 1);
				return true;
			}
			take(p, matches(q.now().item()), 64);
			mode.sound(v.position(), SoundEvents.VILLAGER_YES, 1, 1);
			level.sendParticles(ParticleTypes.HAPPY_VILLAGER, v.getX(), v.getY() + 1.6, v.getZ(), 14, 0.4, 0.4, 0.4, 0);
			progress(m, q, 1);
		}
		return true;
	}

	boolean mayBreak(Miner m, BlockPos pos, BlockState state) {
		if (state.is(Blocks.DEEPSLATE_IRON_ORE)) return doing(m, "mine") != null && ore(m, "iron") != null;
		if (state.is(Blocks.DEEPSLATE_COAL_ORE)) return ore(m, "coal") != null;
		return state.getBlock() instanceof CropBlock crop && crop.isMaxAge(state) && doing(m, "crop") != null;
	}

	private Quest ore(Miner m, String id) {
		return m.quests.stream().filter(q -> q.id.equals(id) && !q.finished() && q.now().kind().equals("mine")).findFirst().orElse(null);
	}

	void broken(Miner m, BlockPos pos, BlockState state) {
		if (state.getBlock() instanceof CropBlock crop) {
			Quest q = doing(m, "crop");
			level.setBlock(pos, crop.getStateForAge(0), Ground.FLAGS);
			for (int age : new int[] {3, 5, 7}) growing.add(new Regrowth(pos.immutable(), crop.getStateForAge(age), mode.now() + age * 80));
			if (q == null) return;
			give(m, new ItemStack(Items.WHEAT), 1);
			progress(m, q, 1);
			return;
		}
		boolean iron = state.is(Blocks.DEEPSLATE_IRON_ORE);
		if (!iron && !state.is(Blocks.DEEPSLATE_COAL_ORE)) return;
		level.setBlock(pos, Blocks.COBBLED_DEEPSLATE.defaultBlockState(), Ground.FLAGS);
		growing.add(new Regrowth(pos.immutable(), state, mode.now() + 20 * 40));
		Quest q = ore(m, iron ? "iron" : "coal");
		if (q == null) return;
		give(m, new ItemStack(iron ? Items.RAW_IRON : Items.COAL), 1);
		progress(m, q, 1);
	}

	void killed(Miner m, LivingEntity victim) {
		Quest q = victim instanceof Silverfish ? doing(m, "vermin") : null;
		if (q != null) progress(m, q, 1);
	}

	void caught(Miner m) {
		Quest q = doing(m, "fish");
		if (q != null) progress(m, q, 1);
	}

	/** Everybody who holds a quest item for a long time can get it back, for example after a restart of the client. */
	void renew(Miner m) {
		if (m.player == null) return;
		m.player.getInventory().clearContent();
		equip(m);
		for (Quest q : m.quests) {
			if (q.finished()) continue;
			if (q.now().kind().equals("give") || q.now().kind().equals("villager")) give(m, new ItemStack(item(q.now().item())), q.now().item().equals("milk_bucket") ? 1 : 3);
			if (q.now().kind().equals("mail")) give(m, new ItemStack(Items.PAPER), 3 - q.progress);
			if (q.now().kind().equals("craft")) give(m, new ItemStack(Items.WHEAT), q.now().goal() * 3);
			if (q.now().kind().equals("carry")) {
				m.crate = true;
				give(m, new ItemStack(Items.BARREL), 1);
			}
		}
	}
}
