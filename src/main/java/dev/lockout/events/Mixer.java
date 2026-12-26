package dev.lockout.events;

import dev.lockout.game.Marks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.BambooStalkBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.CactusBlock;
import net.minecraft.world.level.block.ChorusFlowerBlock;
import net.minecraft.world.level.block.GrowingPlantBlock;
import net.minecraft.world.level.block.SugarCaneBlock;
import net.minecraft.world.level.block.VegetationBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/** Five sliders for the rules of the whole world, and everybody has the same mixing desk in the hand. See MixerView for the other half. */
public final class Mixer extends Run {
	public static final int SLIDERS = 5;
	/** How far around the players creatures follow the sliders. */
	private static final double NEAR = 48;

	/** Everything that can be turned. The value of a normal world is always among the notches. */
	public enum Rule {
		GRAVITY("feather", true, fine(0.1, 3)),
		/** Counts the height and not the speed of a jump. */
		JUMP("slime_block", true, fine(0.2, 5)),
		SIZE("armor_stand", true, fine(0.2, 3)),
		SLIP("ice", true, fine(0, 4)),
		REACH("iron_sword", true, fine(0.2, 5)),
		/** In blocks. */
		STEP("oak_stairs", true, 0, 0.3, 0.6, 1, 1.5, 2, 2.5, 3, 3.5, 4, 4.5, 5),
		DIG("iron_pickaxe", false, fine(0.2, 10)),
		HIT("golden_sword", false, fine(0.2, 5)),
		KNOCK("piston", false, fine(0, 8)),
		BOOM("tnt", false, fine(0, 3)),
		MOBS("spawner", false, fine(0.2, 4)),
		HEADS("carved_pumpkin", false, fine(0.3, 4)),
		PLANTS("wheat", false, 0, 0.5, 1, 2, 3, 5, 10, 20, 30, 50),
		OVENS("furnace", false, 0, 0.5, 1, 2, 3, 5, 10, 20),
		FALL("leather_boots", false, fine(0, 5));

		public final String id = name().toLowerCase(Locale.ROOT);
		public final String icon;
		/** Everybody notices it right away, wherever they are. */
		private final boolean direct;
		private final double[] notches;
		public final int normal;

		Rule(String icon, boolean direct, double... notches) {
			this.icon = icon;
			this.direct = direct;
			this.notches = notches;
			this.normal = Arrays.binarySearch(notches, usual());
		}

		private double usual() {
			return name().equals("STEP") ? 0.6 : 1;
		}

		public int last() {
			return notches.length - 1;
		}

		public double value(int notch) {
			return notches[Math.clamp(notch, 0, last())];
		}

		/** What the display says. */
		public String text(int notch) {
			double v = value(notch);
			return String.format(Locale.ROOT, v >= 10 ? "%.0f" : "%.1f", v) + (this == STEP ? "" : "x");
		}

		/** Small steps up to twice as much, bigger ones after that. */
		private static double[] fine(double least, double most) {
			List<Double> list = new ArrayList<>();
			for (int tenths = (int) Math.round(least * 10); tenths <= Math.round(most * 10); tenths += tenths < 20 ? 1 : tenths < 50 ? 5 : 10) list.add(tenths / 10.0);
			return list.stream().mapToDouble(d -> d).toArray();
		}
	}

	/** The sliders of the last time, so that the next desk has others. */
	private static final Set<Rule> LAST = new HashSet<>();
	private static volatile Mixer current;

	private final List<Rule> rules = new ArrayList<>();
	private final int[] notches = new int[SLIDERS];
	/** Grows with every change. Whoever has an older number still has to follow. */
	private int version = 1;
	private final Map<LivingEntity, Integer> followed = new WeakHashMap<>();
	private final Map<LivingEntity, Double> sizes = new WeakHashMap<>();
	/** What had to leave the hand for the desk, and where it went. */
	private final Map<java.util.UUID, Moved> moved = new java.util.HashMap<>();

	private record Moved(ItemStack stack, int slot) {
	}

	// ------------------------------------------------------------------ what the rest of the game asks

	/** @return 1 if nobody turns this rule on that server right now */
	private static double of(MinecraftServer server, Rule rule) {
		Mixer mixer = current;
		return mixer == null || mixer.match.server != server ? 1 : mixer.value(rule);
	}

	public static float blast(ServerLevel level, float radius) {
		return (float) (radius * of(level.getServer(), Rule.BOOM));
	}

	/** How many steps an oven does in this tick. */
	public static int oven(ServerLevel level) {
		double speed = of(level.getServer(), Rule.OVENS);
		long now = level.getGameTime();
		return speed == 1 ? 1 : (int) (Math.floor((now + 1) * speed) - Math.floor(now * speed));
	}

	/** Whether this block has to skip its chance to grow. */
	public static boolean rests(ServerLevel level, BlockState state) {
		double speed = of(level.getServer(), Rule.PLANTS);
		return speed < 1 && plant(state) && level.getRandom().nextDouble() >= speed;
	}

	private static boolean plant(BlockState state) {
		Block b = state.getBlock();
		return b instanceof BonemealableBlock || b instanceof VegetationBlock || b instanceof SugarCaneBlock || b instanceof CactusBlock || b instanceof BambooStalkBlock
				|| b instanceof GrowingPlantBlock || b instanceof ChorusFlowerBlock || b instanceof VineBlock;
	}

	// ------------------------------------------------------------------ flow

	private double value(Rule rule) {
		int i = rules.indexOf(rule);
		return i < 0 ? rule.value(rule.normal) : rule.value(notches[i]);
	}

	@Override
	protected void start() {
		List<Rule> fresh = new ArrayList<>(List.of(Rule.values()));
		fresh.removeAll(LAST);
		Collections.shuffle(fresh, new java.util.Random(random.nextLong()));
		// Two that everybody feels at once, then whatever comes.
		fresh.stream().filter(r -> r.direct).limit(2).forEach(rules::add);
		for (Rule r : fresh) if (rules.size() < SLIDERS && !rules.contains(r)) rules.add(r);
		Collections.shuffle(rules, new java.util.Random(random.nextLong()));
		LAST.clear();
		LAST.addAll(rules);
		for (int i = 0; i < SLIDERS; i++) notches[i] = rules.get(i).normal;
		data.putString("rules", String.join(",", rules.stream().map(r -> r.id).toList()));
		current = this;
		tell(null, -1, 0);
	}

	@Override
	protected void join(ServerPlayer p) {
		give(p);
		followed.remove(p);
		follow(p);
	}

	@Override
	protected void tick() {
		if (every(20)) each(p -> {
			if (find(p) < 0) give(p);
		});
		if (every(10)) creatures();
		if (value(Rule.PLANTS) > 1) grow();
	}

	@Override
	protected void tick(ServerPlayer p) {
		if (every(5)) follow(p);
	}

	@Override
	protected double knockback(LivingEntity victim, DamageSource source, double power) {
		return power * value(Rule.KNOCK);
	}

	/** @param what "mixer" and the number of the slider */
	@Override
	protected void action(ServerPlayer p, String what, int value) {
		if (!what.startsWith("mixer") || what.length() != 6 || value == 0 || !p.isAlive() || !p.getMainHandItem().is(Marks.MIXER)) return;
		int i = what.charAt(5) - '0';
		if (i < 0 || i >= SLIDERS) return;
		Rule rule = rules.get(i);
		int next = Math.clamp((long) notches[i] + Math.clamp(value, -100, 100), 0, rule.last()), turned = next - notches[i];
		notches[i] = next;
		if (turned != 0) {
			version++;
			if (rule == Rule.HEADS) Heads.grow(false, (float) value(Rule.HEADS), false);
			each(this::follow);
			creatures();
		}
		tell(p, i, turned);
		sound(p, SoundEvents.NOTE_BLOCK_HAT.value(), 0.7F, 0.6F + 1.3F * next / rule.last());
		if (turned == 0) sound(p, SoundEvents.DISPENSER_FAIL, 0.5F, 1.4F);
		else if (next == rule.normal) sound(p, SoundEvents.NOTE_BLOCK_BIT.value(), 0.35F, 1.2F);
	}

	private void tell(ServerPlayer by, int slider, int turned) {
		data.putIntArray("notches", notches.clone());
		if (by != null && turned != 0) {
			data.putString("who", by.getPlainTextName());
			data.putInt("slider", slider);
		}
		match.markDirty();
		CompoundTag tag = data.copy();
		if (by != null) {
			tag.putInt("entity", by.getId());
			tag.putInt("moved", slider);
			tag.putInt("turned", turned);
		}
		showAll("mixer", tag);
	}

	@Override
	protected void stop() {
		if (current == this) current = null;
		Heads.set(false, false);
		for (ServerPlayer p : match.online()) {
			giveBack(p);
			softLanding(p, 100);
			BodyEvents.free(p);
			sound(p, SoundEvents.BEACON_DEACTIVATE, 0.8F, 1.3F);
		}
	}

	// ------------------------------------------------------------------ bodies

	private void follow(ServerPlayer p) {
		if (followed.getOrDefault(p, 0) == version) return;
		double gravity = value(Rule.GRAVITY), jump = value(Rule.JUMP), size = fit(p, value(Rule.SIZE));
		multiply(p, Attributes.GRAVITY, gravity);
		multiply(p, Attributes.JUMP_STRENGTH, Math.sqrt(jump));
		// Nobody gets hurt by an ordinary jump, however high it goes.
		add(p, Attributes.SAFE_FALL_DISTANCE, Math.clamp(Math.max(3 / gravity, 1.25 * jump / gravity + 1.75) - 3, 0, 80));
		multiply(p, Attributes.SCALE, size);
		multiply(p, Attributes.FRICTION_MODIFIER, slip());
		multiply(p, Attributes.BLOCK_INTERACTION_RANGE, value(Rule.REACH));
		multiply(p, Attributes.ENTITY_INTERACTION_RANGE, value(Rule.REACH));
		add(p, Attributes.STEP_HEIGHT, value(Rule.STEP) - 0.6);
		multiply(p, Attributes.BLOCK_BREAK_SPEED, value(Rule.DIG));
		multiply(p, Attributes.ATTACK_SPEED, value(Rule.HIT));
		multiply(p, Attributes.FALL_DAMAGE_MULTIPLIER, value(Rule.FALL));
		if (size == value(Rule.SIZE)) followed.put(p, version);
	}

	/** Below 1 the shoes stick to the ground, at 2.5 the world is made of ice. */
	private double slip() {
		double slip = value(Rule.SLIP);
		return slip <= 1 ? 2 - slip : Math.pow(10, (1 - slip) * 0.8);
	}

	private void creatures() {
		each(p -> {
			for (Mob m : mobs(p.level(), p.position(), NEAR)) {
				if (m instanceof EnderDragon || followed.getOrDefault(m, version == 1 ? 1 : 0) == version) continue;
				double size = fit(m, value(Rule.MOBS));
				change(m, Attributes.GRAVITY, value(Rule.GRAVITY));
				change(m, Attributes.JUMP_STRENGTH, Math.sqrt(value(Rule.JUMP)));
				change(m, Attributes.FRICTION_MODIFIER, slip());
				change(m, Attributes.FALL_DAMAGE_MULTIPLIER, value(Rule.FALL));
				change(m, Attributes.SCALE, size);
				if (size == value(Rule.MOBS)) followed.put(m, version);
			}
		});
	}

	/** Under a low ceiling nobody grows into the stone. Whoever has no room yet is asked again later. */
	private double fit(LivingEntity e, double wanted) {
		double have = sizes.getOrDefault(e, 1.0), size = wanted;
		if (wanted > have) {
			AABB box = e.getBoundingBox().deflate(0.1, 0, 0.1);
			for (; size > have; size -= 0.1) {
				if (e.level().noBlockCollision(e, box.setMinY(box.minY + 0.05).setMaxY(e.getY() + e.getBbHeight() * size / have))) break;
			}
			size = Math.max(size, have);
		}
		sizes.put(e, size);
		return size;
	}

	/** Around the players all plants get so many more chances to grow. */
	private void grow() {
		record Place(ServerLevel level, long chunk, int section) {
		}
		Set<Place> places = new HashSet<>();
		each(p -> {
			for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) for (int y = -1; y <= 1; y++) {
				places.add(new Place(p.level(), ChunkPos.pack(p.chunkPosition().x() + x, p.chunkPosition().z() + z), SectionPos.blockToSectionCoord(p.getBlockY()) + y));
			}
		});
		for (Place place : places) {
			ServerLevel level = place.level;
			LevelChunk chunk = level.getChunkSource().getChunkNow(ChunkPos.getX(place.chunk), ChunkPos.getZ(place.chunk));
			int index = level.getSectionIndexFromSectionY(place.section);
			if (chunk == null || index < 0 || index >= chunk.getSections().length || !chunk.getSection(index).isRandomlyTicking()) continue;
			int tries = (int) (level.getGameRules().get(GameRules.RANDOM_TICK_SPEED) * (value(Rule.PLANTS) - 1));
			for (int i = 0; i < tries; i++) {
				int x = random.nextInt(16), y = random.nextInt(16), z = random.nextInt(16);
				BlockState state = chunk.getSection(index).getBlockState(x, y, z);
				if (!state.isRandomlyTicking() || !plant(state)) continue;
				BlockPos pos = chunk.getPos().getBlockAt(x, SectionPos.sectionToBlockCoord(place.section) + y, z);
				state.randomTick(level, pos, random);
				if (level.getBlockState(pos) != state) particles(level, ParticleTypes.HAPPY_VILLAGER, center(pos).add(0, 0.5, 0), 4, 0.3, 0);
			}
		}
	}

	// ------------------------------------------------------------------ the desk in the pockets

	private static int find(ServerPlayer p) {
		Inventory inv = p.getInventory();
		for (int i = 0; i < inv.getContainerSize(); i++) if (inv.getItem(i).is(Marks.MIXER)) return i;
		return -1;
	}

	/** Always finds room in the hand. With full pockets the least valuable thing waits inside of the desk until the event is over. */
	private void give(ServerPlayer p) {
		Inventory inv = p.getInventory();
		int slot = inv.getSelectedSlot();
		if (find(p) >= 0 || p.containerMenu.getCarried().is(Marks.MIXER) || Marks.fixed(inv.getItem(slot))) return;
		ItemStack desk = new ItemStack(Marks.MIXER);
		desk.set(Marks.BORROWED, true);
		ItemStack hand = inv.getItem(slot);
		if (!hand.isEmpty()) {
			int free = inv.getFreeSlot();
			if (free < 0) {
				free = cheapest(p);
				if (free < 0) return;
				ItemStack aside = inv.getItem(free);
				desk.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(aside.copy())));
				say(p, "aside", aside.getHoverName());
			}
			if (free != slot) {
				inv.setItem(free, hand);
				moved.put(p.getUUID(), new Moved(hand.copy(), free));
			}
		}
		inv.setItem(slot, desk);
		sound(p, SoundEvents.BEACON_ACTIVATE, 0.7F, 1.7F);
	}

	/** Bags with something in them never count as cheap. */
	private static int cheapest(ServerPlayer p) {
		Values values = Values.of(p.level());
		int best = -1;
		double least = Double.MAX_VALUE;
		for (int i = 0; i < Inventory.INVENTORY_SIZE; i++) {
			ItemStack stack = p.getInventory().getItem(i);
			if (Marks.fixed(stack)) continue;
			double value = values.of(stack) + (Values.takes(stack) ? 0 : 1e6);
			if (value < least) {
				least = value;
				best = i;
			}
		}
		return best;
	}

	/** What waits in the desk, or nothing. */
	public static ItemStack inside(ItemStack desk) {
		return desk.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).copyOne();
	}

	/** Everything goes back to where it was, unless somebody has tidied up in the meantime. */
	private void giveBack(ServerPlayer p) {
		Inventory inv = p.getInventory();
		Moved away = moved.remove(p.getUUID());
		for (int i = 0; i < inv.getContainerSize(); i++) {
			if (!inv.getItem(i).is(Marks.MIXER)) continue;
			ItemStack back = inside(inv.getItem(i));
			if (away != null && ItemStack.isSameItem(inv.getItem(away.slot), away.stack)) {
				inv.setItem(i, inv.getItem(away.slot));
				inv.setItem(away.slot, back);
			} else inv.setItem(i, back);
		}
		if (p.containerMenu.getCarried().is(Marks.MIXER)) p.containerMenu.setCarried(inside(p.containerMenu.getCarried()));
	}
}
