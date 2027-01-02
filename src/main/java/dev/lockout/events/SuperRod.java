package dev.lockout.events;

import dev.lockout.game.Marks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Unit;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;

/** A rod that does not care about water. What is on the hook depends on where it lies, and that makes sense most of the time. */
final class SuperRod extends Run {
	/** An entry is "item count" or "@creature", with the weight in front. */
	private record Pond(Predicate<BlockState> where, List<String> fish) {
	}

	private static final List<Pond> PONDS = new ArrayList<>();
	private static final List<String> ANYWHERE = List.of("3 leather_boots 1", "2 @tnt", "2 @creeper", "2 golden_apple 1", "1 totem_of_undying 1", "2 cooked_cod 3", "1 trident 1", "2 name_tag 1");
	/** What comes off a creature that hangs on the hook. */
	private static final Map<String, String> BELONGINGS = new LinkedHashMap<>();

	private static void pond(Predicate<BlockState> where, String... fish) {
		PONDS.add(new Pond(where, List.of(fish)));
	}

	static {
		pond(s -> s.is(Blocks.GRASS_BLOCK) || s.is(Blocks.SHORT_GRASS) || s.is(Blocks.TALL_GRASS), "8 @sheep", "5 @cow", "5 @pig", "4 @chicken", "3 @rabbit", "2 @horse", "1 @llama", "4 carrot 4", "3 pumpkin 2");
		pond(s -> s.is(BlockTags.ORES), "8 diamond 1", "5 raw_iron 5", "5 raw_gold 4", "4 emerald 2");
		pond(s -> s.is(Blocks.DEEPSLATE) || s.is(Blocks.TUFF), "8 diamond 2", "5 raw_gold 5", "4 redstone 16", "4 lapis_lazuli 12", "2 echo_shard 1", "2 @silverfish");
		pond(s -> s.is(BlockTags.BASE_STONE_OVERWORLD), "9 diamond 1", "6 raw_iron 4", "5 coal 8", "4 emerald 1", "3 @bat", "2 raw_gold 3");
		pond(s -> s.is(BlockTags.LOGS) || s.is(BlockTags.LEAVES), "6 apple 4", "5 @parrot", "5 @bee", "4 honeycomb 4", "3 stick 16", "3 golden_apple 1", "3 oak_log 12");
		pond(s -> s.is(BlockTags.SAND), "5 @turtle", "4 @armadillo", "3 @camel", "4 nautilus_shell 1", "5 glass 8", "3 @husk", "3 brush 1", "2 heart_of_the_sea 1");
		pond(s -> s.is(BlockTags.SNOW) || s.is(BlockTags.ICE), "5 @snow_golem", "4 @fox", "3 @polar_bear", "4 blue_ice 4", "4 snowball 16", "2 @stray");
		pond(s -> s.is(Blocks.GRAVEL), "6 flint 6", "5 raw_iron 4", "4 @tnt", "4 arrow 12", "3 gold_nugget 14");
		pond(s -> s.is(BlockTags.BASE_STONE_NETHER) || s.is(BlockTags.NYLIUM), "5 quartz 12", "5 gold_ingot 5", "4 @piglin", "4 blaze_rod 2", "2 ancient_debris 1", "3 @magma_cube", "3 @strider");
		pond(s -> s.is(Blocks.SOUL_SAND) || s.is(Blocks.SOUL_SOIL), "5 nether_wart 6", "4 @skeleton", "2 wither_skeleton_skull 1", "4 soul_lantern 4");
		pond(s -> s.is(Blocks.END_STONE), "6 ender_pearl 3", "4 chorus_fruit 6", "3 shulker_shell 1", "3 @enderman", "2 @endermite");
		pond(s -> s.is(BlockTags.PLANKS) || s.is(BlockTags.DOORS), "6 @villager", "5 emerald 3", "4 bread 5", "3 @cat", "4 bookshelf 2");
		pond(s -> s.is(BlockTags.BEDS), "5 phantom_membrane 3", "4 @cat", "4 white_wool 3", "3 lockout:joint 1");
		pond(s -> s.is(BlockTags.WOOL), "6 @sheep", "4 shears 1", "4 string 6");
		pond(s -> s.is(BlockTags.DIRT), "6 potato 5", "5 bone 4", "4 @mole", "4 carrot 4", "3 @zombie", "3 brown_mushroom 4", "2 lockout:shrooms 1");
		for (String pair : List.of("sheep white_wool 5", "cow leather 4", "mooshroom lockout:shrooms 1", "pig cooked_porkchop 4", "chicken egg 6", "rabbit rabbit_foot 1", "horse saddle 1", "villager emerald 6",
				"wandering_trader emerald 4", "zombie iron_ingot 4", "husk iron_ingot 4", "skeleton bow 1", "stray bow 1", "creeper gunpowder 6", "spider string 8", "enderman ender_pearl 3", "witch glowstone_dust 8", "blaze blaze_rod 3",
				"piglin gold_ingot 6", "iron_golem iron_ingot 8", "drowned trident 1", "slime slime_ball 8", "ghast ghast_tear 2", "wither_skeleton wither_skeleton_skull 1", "phantom phantom_membrane 3", "squid ink_sac 4", "bee honeycomb 4", "cod cod 3", "salmon salmon 3",
				"dealer lockout:beer 1", "evoker totem_of_undying 1", "vindicator iron_axe 1", "pillager crossbow 1", "shulker shulker_shell 2", "wolf bone 5", "cat string 4")) {
			int cut = pair.indexOf(' ');
			BELONGINGS.put(pair.substring(0, cut), pair.substring(cut + 1));
		}
	}

	private static final class Line {
		FishingHook hook;
		Vec3 at = Vec3.ZERO;
		BlockState in = Blocks.AIR.defaultBlockState();
		BlockPos block;
		Entity victim;
		int rests;
		int bite;
		boolean biting;
	}

	private final Map<UUID, Line> lines = new HashMap<>();

	@Override
	protected void join(ServerPlayer player) {
		Inventory inv = player.getInventory();
		for (int i = 0; i < inv.getContainerSize(); i++) if (inv.getItem(i).is(Items.FISHING_ROD) && Marks.borrowed(inv.getItem(i))) return;
		ItemStack rod = new ItemStack(Items.FISHING_ROD);
		rod.set(Marks.BORROWED, true);
		rod.set(DataComponents.UNBREAKABLE, Unit.INSTANCE);
		rod.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
		rod.set(DataComponents.ITEM_NAME, Component.translatable("event.lockout.super_rod"));
		// Into the hand, if it is free or can be made free.
		int slot = inv.getSelectedSlot();
		ItemStack before = inv.getItem(slot);
		inv.setItem(slot, rod);
		if (!before.isEmpty()) Gifts.hand(player, before);
		sound(player, SoundEvents.FISHING_BOBBER_RETRIEVE, 1, 0.8F);
	}

	@Override
	protected void tick(ServerPlayer player) {
		Line line = lines.computeIfAbsent(player.getUUID(), id -> new Line());
		FishingHook hook = player.fishing;
		if (hook != null && !hook.isRemoved()) {
			if (line.hook != hook) {
				line.hook = hook;
				line.rests = 0;
				line.biting = false;
				line.victim = null;
				line.bite = 16 + random.nextInt(34);
			}
			watch(player, line, hook);
			return;
		}
		if (line.hook == null) return;
		line.hook = null;
		if (line.rests == 0 && line.victim == null) return;
		if (line.biting || line.victim != null) pull(player, line);
		else say(player, "early");
	}

	private void watch(ServerPlayer player, Line line, FishingHook hook) {
		ServerLevel level = player.level();
		line.at = hook.position();
		Entity victim = hook.getHookedIn();
		if (victim != null && !(victim instanceof ItemEntity)) {
			line.victim = victim;
			return;
		}
		line.victim = null;
		BlockPos pos = hook.blockPosition();
		boolean liquid = !level.getFluidState(pos).isEmpty();
		if (!liquid && !hook.onGround() && !hook.horizontalCollision) return;
		if (line.rests++ == 0) {
			line.block = pos;
			line.in = level.getBlockState(pos);
			if (!liquid) {
				BlockPos best = pos.below();
				if (!hook.onGround()) for (Direction d : Direction.Plane.HORIZONTAL) if (!level.getBlockState(pos.relative(d)).getCollisionShape(level, pos.relative(d)).isEmpty()) best = pos.relative(d);
				line.block = best;
				line.in = level.getBlockState(best);
			}
			particles(level, dust(line.in), line.at, 14, 0.2, 0.05);
		}
		if (line.rests < line.bite) {
			// Something comes closer under the ground.
			double far = (line.bite - line.rests) * 0.09, a = time * 0.35;
			if (!liquid) particles(level, dust(line.in), line.at.add(Math.sin(a) * far, 0.05, Math.cos(a) * far), 3, 0.05, 0);
			return;
		}
		int since = line.rests - line.bite;
		line.biting = since < 45;
		if (since == 0) {
			sound(hook, SoundEvents.FISHING_BOBBER_SPLASH, 0.8F, 0.8F);
			sound(player, SoundEvents.NOTE_BLOCK_BELL.value(), 1, 1.6F);
			show(player, "bite", at(line.at));
		}
		if (line.biting && since % 4 == 0) particles(level, dust(line.in), line.at, 16, 0.25, 0.1);
		if (since > 45) {
			line.rests = 1;
			line.bite = 20 + random.nextInt(30);
		}
	}

	private void pull(ServerPlayer player, Line line) {
		ServerLevel level = player.level();
		count(player, 1);
		if (line.victim instanceof LivingEntity victim && victim.isAlive()) {
			rob(player, victim);
			return;
		}
		if (line.block == null || line.rests == 0) return;
		// A chest gives what is really in it.
		if (level.getBlockEntity(line.block) instanceof net.minecraft.world.Container box && !box.isEmpty()) {
			List<Integer> full = new ArrayList<>();
			for (int i = 0; i < box.getContainerSize(); i++) if (!box.getItem(i).isEmpty()) full.add(i);
			fly(player, line.at, box.removeItemNoUpdate(choose(full)));
			box.setChanged();
			return;
		}
		List<String> fish = null;
		if (level.getFluidState(line.block).is(FluidTags.LAVA)) fish = List.of("5 blaze_rod 2", "4 magma_cream 4", "3 @strider", "3 @magma_cube", "2 netherite_scrap 1", "4 obsidian 4", "3 fire_charge 5");
		else if (level.getFluidState(line.block).is(FluidTags.WATER)) fish = List.of("6 salmon 3", "5 tropical_fish 2", "4 @squid", "3 @axolotl", "3 @dolphin", "3 @drowned", "3 nautilus_shell 2", "2 heart_of_the_sea 1", "3 prismarine_shard 8");
		else for (Pond p : PONDS) if (p.where.test(line.in)) {
			fish = p.fish;
			break;
		}
		if (fish == null) fish = List.of("4 iron_ingot 4", "4 gold_ingot 4", "3 diamond 1", "3 @villager", "4 bread 4", "3 ender_pearl 1");
		String got = roll(random.nextInt(9) == 0 ? ANYWHERE : fish);
		if (got.startsWith("@")) creature(player, line.at, got.substring(1));
		else fly(player, line.at, Gifts.parse(got));
	}

	/** Scarce things are thrown back every other time. */
	private String roll(List<String> fish) {
		String got = draw(fish);
		for (int i = 0; Gifts.scarce(got) && i < 20; i++) {
			if (i == 0 && random.nextBoolean()) return got;
			got = draw(fish);
		}
		return got;
	}

	private String draw(List<String> fish) {
		int sum = 0;
		for (String f : fish) sum += Integer.parseInt(f.substring(0, f.indexOf(' ')));
		int n = random.nextInt(sum);
		for (String f : fish) {
			n -= Integer.parseInt(f.substring(0, f.indexOf(' ')));
			if (n < 0) return f.substring(f.indexOf(' ') + 1);
		}
		return "stick 1";
	}

	/** A friend loses something from the pockets, and sometimes something nobody knew about. */
	private void rob(ServerPlayer player, LivingEntity victim) {
		Vec3 at = victim.position().add(0, victim.getBbHeight() * 0.7, 0);
		if (victim instanceof ServerPlayer other) {
			sound(other, SoundEvents.FISHING_BOBBER_RETRIEVE, 1, 0.7F);
			if (random.nextInt(4) == 0) {
				ItemStack stuff = Stuff.fresh(choose(Stuff.ALL), random);
				other.sendOverlayMessage(Component.translatable("event.lockout.super_rod.drugs", player.getDisplayName(), stuff.getHoverName()).withColor(0xFFC83D));
				fly(player, at, stuff);
				return;
			}
			Inventory inv = other.getInventory();
			List<Integer> full = new ArrayList<>();
			for (int i = 0; i < 41; i++) {
				ItemStack s = inv.getItem(i);
				// The helmet sits right there, so it goes more often.
				if (!s.isEmpty() && !Marks.locked(s) && !Marks.borrowed(s)) for (int k = 0; k < (i == 39 ? 6 : 1); k++) full.add(i);
			}
			if (full.isEmpty()) {
				say(player, "empty", other.getDisplayName());
				return;
			}
			int slot = choose(full);
			ItemStack stack = inv.getItem(slot).copy();
			inv.setItem(slot, ItemStack.EMPTY);
			other.sendOverlayMessage(Component.translatable("event.lockout.super_rod.robbed", player.getDisplayName(), stack.getHoverName()).withColor(0xFFC83D));
			fly(player, at, stack);
			return;
		}
		String has = BELONGINGS.get(BuiltInRegistries.ENTITY_TYPE.getKey(victim.getType()).getPath());
		if (has != null && (!Gifts.scarce(has) || random.nextBoolean())) fly(player, at, Gifts.parse(has));
		else fly(player, at, Gifts.roll(1, random));
	}

	private void creature(ServerPlayer player, Vec3 from, String id) {
		ServerLevel level = player.level();
		boolean mole = id.equals("mole");
		if (id.equals("tnt")) {
			release(net.minecraft.world.entity.EntityTypes.TNT, level, from.add(0, 0.6, 0), t -> {
				((PrimedTnt) t).setFuse(70);
				throwTo(t, from, player);
			});
			caught(player, new ItemStack(Items.TNT), Component.translatable("event.lockout.super_rod.tnt"));
			sound(level, from, SoundEvents.TNT_PRIMED, 1, 1);
			return;
		}
		EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.withDefaultNamespace(mole ? "rabbit" : id));
		Entity made = release(type, level, from.add(0, 0.6, 0), e -> {
			if (mole) e.setCustomName(Component.translatable("event.lockout.super_rod.mole"));
			throwTo(e, from, player);
		});
		if (made == null) return;
		if (made instanceof LivingEntity living) living.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.SLOW_FALLING, 60, 0, false, false));
		var egg = net.minecraft.world.item.SpawnEggItem.byId(type);
		caught(player, egg.map(ItemStack::new).orElse(new ItemStack(Items.FISHING_ROD)), made.getDisplayName());
		splash(level, from);
	}

	private static void throwTo(Entity e, Vec3 from, ServerPlayer player) {
		Vec3 d = player.position().subtract(from);
		double far = d.length();
		e.setDeltaMovement(d.x * 0.1, d.y * 0.1 + Math.sqrt(far) * 0.1 + 0.12, d.z * 0.1);
		e.needsSync = true;
	}

	private void fly(ServerPlayer player, Vec3 from, ItemStack stack) {
		if (stack.isEmpty()) return;
		ServerLevel level = player.level();
		ItemEntity item = new ItemEntity(level, from.x, from.y + 0.3, from.z, stack.copy());
		throwTo(item, from, player);
		item.setPickUpDelay(8);
		item.setTarget(player.getUUID());
		level.addFreshEntity(item);
		caught(player, stack, stack.getHoverName());
		splash(level, from);
	}

	private void splash(ServerLevel level, Vec3 at) {
		particles(level, ParticleTypes.POOF, at.add(0, 0.2, 0), 16, 0.3, 0.06);
		sound(level, at, SoundEvents.FISHING_BOBBER_SPLASH, 0.7F, 1.3F);
	}

	private void caught(ServerPlayer player, ItemStack stack, Component name) {
		CompoundTag tag = new CompoundTag();
		var ops = match.server.registryAccess().createSerializationContext(NbtOps.INSTANCE);
		tag.store("item", ItemStack.CODEC, ops, stack);
		tag.store("name", net.minecraft.network.chat.ComponentSerialization.CODEC, ops, name);
		tag.putInt("n", number(player));
		show(player, "catch", tag);
		sound(player, SoundEvents.EXPERIENCE_ORB_PICKUP, 0.7F, 0.8F + Math.min(1, number(player) * 0.06F));
	}

	@Override
	protected void stop() {
		for (ServerPlayer p : match.online()) {
			if (p.fishing != null) p.fishing.discard();
			Inventory inv = p.getInventory();
			for (int i = 0; i < inv.getContainerSize(); i++) if (inv.getItem(i).is(Items.FISHING_ROD) && Marks.borrowed(inv.getItem(i))) inv.setItem(i, ItemStack.EMPTY);
		}
	}
}
