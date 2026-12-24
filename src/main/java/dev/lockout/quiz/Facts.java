package dev.lockout.quiz;

import dev.lockout.Lockout;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.DefaultAttributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.item.crafting.SmeltingRecipe;
import net.minecraft.world.item.component.CookingFuel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.providers.number.ints.ResolvableInt;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.Random;
import java.util.Set;

/**
 * What the running game says about itself: life, size, durability, recipes. Questions made from it are right in every
 * version. Names stand in braces as translation keys, the clients put in their own language.
 */
public final class Facts {
	/** @param show see {@link Demo} */
	public record Thing(String name, String icon, String show, int value) {
	}

	/** Things that can be compared by one number. */
	public record Scale(String id, String more, String most, String sort, String unit, int decimals, List<Thing> things) {
		public String shown(int value) {
			return Bank.number(value, decimals) + (unit.isEmpty() ? "" : " " + unit);
		}
	}

	/** @param grid nine item ids, empty ones are empty */
	public record Recipe(String result, int count, List<String> grid) {
	}

	private static final String MOBS = "zombie skeleton creeper spider cave_spider enderman witch blaze ghast wither_skeleton piglin hoglin zoglin ravager vindicator evoker pillager "
			+ "guardian elder_guardian shulker silverfish endermite phantom drowned husk stray slime magma_cube iron_golem snow_golem warden breeze bogged creaking cow pig sheep chicken wolf cat fox panda "
			+ "polar_bear turtle bee goat axolotl frog allay sniffer armadillo camel strider dolphin squid bat rabbit parrot villager wandering_trader mooshroom ocelot llama wither ender_dragon horse donkey";
	private static final Set<String> RANDOM_LIFE = Set.of("slime", "magma_cube", "horse", "donkey", "llama");
	/** Those whose life is worth a question. Everything else would be a guess. */
	private static final Set<String> KNOWN_LIFE = Set.of("warden", "wither", "ender_dragon", "enderman", "witch", "ravager", "iron_golem", "ghast", "shulker", "blaze", "vindicator", "sniffer", "strider", "goat", "breeze", "elder_guardian");
	private static final Set<String> RANDOM_SIZE = Set.of("slime", "magma_cube", "ender_dragon", "phantom");
	private static final String TOOLS = "wooden_pickaxe stone_pickaxe iron_pickaxe golden_pickaxe diamond_pickaxe netherite_pickaxe copper_pickaxe shears flint_and_steel fishing_rod bow crossbow trident shield elytra "
			+ "mace brush carrot_on_a_stick warped_fungus_on_a_stick iron_chestplate diamond_chestplate golden_helmet leather_boots netherite_leggings turtle_helmet wolf_armor chainmail_boots copper_helmet";
	private static final String WEAPONS = "wooden_sword stone_sword iron_sword golden_sword diamond_sword netherite_sword copper_sword wooden_axe stone_axe iron_axe golden_axe diamond_axe netherite_axe trident mace iron_shovel diamond_pickaxe wooden_hoe";
	private static final String FOOD = "apple golden_apple bread cookie cooked_beef cooked_porkchop cooked_chicken cooked_mutton cooked_rabbit cooked_cod cooked_salmon beef porkchop chicken rotten_flesh spider_eye carrot golden_carrot "
			+ "potato baked_potato poisonous_potato beetroot beetroot_soup mushroom_stew rabbit_stew pumpkin_pie melon_slice sweet_berries glow_berries dried_kelp honey_bottle tropical_fish pufferfish chorus_fruit";
	private static final String FUEL = "lava_bucket coal_block dried_kelp_block blaze_rod coal charcoal oak_log oak_planks stick bamboo bookshelf crafting_table chest ladder oak_boat bow white_wool white_carpet scaffolding wooden_pickaxe oak_slab";
	private static final String BLOCKS = "dirt sand stone cobblestone oak_planks oak_log glass white_wool obsidian end_stone netherrack deepslate iron_block gold_block diamond_block netherite_block ancient_debris ice bricks tnt "
			+ "enchanting_table ender_chest anvil chest furnace bookshelf sponge hay_block slime_block honey_block amethyst_block copper_block tuff sandstone purpur_block crying_obsidian cobweb pumpkin melon terracotta white_concrete respawn_anchor";
	private static final String STACKS = "ender_pearl egg snowball honey_bottle bucket armor_stand oak_sign white_banner written_book totem_of_undying saddle cake white_bed minecart oak_boat enchanted_book potion mushroom_stew arrow golden_apple cookie torch "
			+ "music_disc_cat experience_bottle fire_charge wind_charge nether_star dragon_egg firework_rocket goat_horn bundle compass clock lead name_tag";

	private final MinecraftServer server;
	public final Map<String, Scale> scales = new LinkedHashMap<>();
	public final List<Recipe> recipes = new ArrayList<>();
	/** What goes into the furnace, and what comes out. */
	public final Map<String, String> smelting = new LinkedHashMap<>();
	private static Facts current;

	Facts(MinecraftServer server) {
		this.server = server;
		current = this;
	}

	/** Those of the running server. */
	public static Facts get() {
		return current;
	}

	// ---- names

	public static Item item(String id) {
		return BuiltInRegistries.ITEM.getValue(Identifier.parse(id));
	}

	public static Block block(String id) {
		return BuiltInRegistries.BLOCK.getValue(Identifier.parse(id));
	}

	/** Name of an item or block for the clients. */
	public static String name(String id) {
		return "{" + item(id).getDescriptionId() + "}";
	}

	public static String mob(String id) {
		return "{" + Props.type(id).getDescriptionId() + "}";
	}

	private static List<String> ids(String list, boolean mobs) {
		return java.util.Arrays.stream(list.split(" ")).filter(id -> {
			boolean known = mobs ? BuiltInRegistries.ENTITY_TYPE.containsKey(Identifier.parse(id)) : BuiltInRegistries.ITEM.containsKey(Identifier.parse(id));
			if (!known) Lockout.LOGGER.warn("Quiz: this version has no {}", id);
			return known;
		}).toList();
	}

	private static String egg(String mob) {
		String egg = mob + "_spawn_egg";
		return BuiltInRegistries.ITEM.containsKey(Identifier.parse(egg)) ? egg : "spawner";
	}

	// ---- numbers

	@SuppressWarnings("unchecked")
	public static double life(String mob) {
		return DefaultAttributes.getSupplier((EntityType<? extends LivingEntity>) Props.type(mob)).getValue(Attributes.MAX_HEALTH);
	}

	public static int durability(String item) {
		return item(item).components().getOrDefault(DataComponents.MAX_DAMAGE, 0);
	}

	public static int stack(String item) {
		return item(item).components().getOrDefault(DataComponents.MAX_STACK_SIZE, 1);
	}

	public static double damage(String item) {
		return item(item).components().getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, net.minecraft.world.item.component.ItemAttributeModifiers.EMPTY)
				.compute(Attributes.ATTACK_DAMAGE, 1, EquipmentSlot.MAINHAND);
	}

	public static int food(String item) {
		var food = item(item).components().get(DataComponents.FOOD);
		return food == null ? 0 : food.nutrition();
	}

	/** Burning time in ticks, asked the way a furnace asks. */
	public static int fuel(String item) {
		var level = get().server.overworld();
		var state = net.minecraft.world.level.block.Blocks.FURNACE.defaultBlockState();
		var pos = net.minecraft.core.BlockPos.ZERO;
		var furnace = new net.minecraft.world.level.block.entity.FurnaceBlockEntity(pos, state);
		LootContext context = new LootContext.Builder(new LootParams.Builder(level).withParameter(LootContextParams.BLOCK_STATE, state).withParameter(LootContextParams.BLOCK_ENTITY, furnace)
				.withParameter(LootContextParams.ORIGIN, net.minecraft.world.phys.Vec3.ZERO).withParameter(LootContextParams.CONTAINER, furnace).create(LootContextParamSets.CONTAINER_PROCESS)).create(java.util.Optional.empty());
		return ResolvableInt.getFromItem(new ItemStack(item(item)), DataComponents.COOKING_FUEL, CookingFuel::burnTime, context, 0);
	}

	// ---- collecting

	void collect(Bank bank) {
		scales();
		cooking();
		crafting();
		Random random = new Random(20261223);
		questions(bank, random);
		guesses(bank);
	}

	private interface Value {
		double of(String id);
	}

	private void scale(String id, String more, String most, String sort, String unit, int decimals, boolean mobs, List<String> from, Value value) {
		List<Thing> list = new ArrayList<>();
		for (String thing : from) {
			int v = (int) Math.round(value.of(thing) * Math.pow(10, decimals));
			if (v <= 0) continue;
			list.add(mobs ? new Thing(mob(thing), egg(thing), "mob:" + thing, v) : new Thing(name(thing), thing, "item:" + thing, v));
		}
		scales.put(id, new Scale(id, more, most, sort, unit, decimals, list));
	}

	private void scales() {
		List<String> mobs = ids(MOBS, true);
		scale("life", "Wer hat mehr Herzen?", "Wer hat die meisten Herzen?", "Sortiert die Mobs nach Herzen. Der mit den wenigsten zuerst.", "Herzen", 1, true, mobs.stream().filter(m -> !RANDOM_LIFE.contains(m)).toList(), m -> life(m) / 2);
		scale("height", "Wer ist größer?", "Wer ist der Größte?", "Sortiert die Mobs nach Größe. Der kleinste zuerst.", "Blöcke", 2, true, mobs.stream().filter(m -> !RANDOM_SIZE.contains(m)).toList(), m -> Props.type(m).getHeight());
		scale("durability", "Was hat mehr Haltbarkeit?", "Was hat die meiste Haltbarkeit?", "Was geht am schnellsten kaputt? Sortiert nach Haltbarkeit, die kleinste zuerst.", "Haltbarkeit", 0, false, ids(TOOLS, false), Facts::durability);
		scale("damage", "Was macht mehr Schaden?", "Was macht mit einem Schlag den meisten Schaden?", "Wie viel Schaden macht ein Schlag damit? Das Schwächste zuerst.", "Schaden", 1, false, ids(WEAPONS, false), Facts::damage);
		scale("food", "Was macht satter?", "Was macht am sattesten?", "Wie satt macht das? Was am wenigsten satt macht, zuerst.", "Hungerpunkte", 0, false, ids(FOOD, false), Facts::food);
		scale("fuel", "Was brennt länger?", "Was brennt im Ofen am längsten?", "Wie lange brennt das im Ofen? Das Kürzeste zuerst.", "Sekunden", 0, false, ids(FUEL, false), i -> fuel(i) / 20.0);
		scale("blast", "Welcher Block übersteht stärkere Explosionen?", "Welcher Block übersteht die stärksten Explosionen?", "Welche Blöcke gehen bei einer Explosion am leichtesten kaputt? Der schwächste zuerst.", "Widerstand", 1, false, ids(BLOCKS, false), b -> block(b).getExplosionResistance());
		scale("hard", "Welcher Block ist härter, dauert also länger beim Abbauen?", "Welcher Block ist am härtesten, dauert also am längsten beim Abbauen?", "Wie hart sind diese Blöcke beim Abbauen? Der weichste zuerst.", "Härte", 1, false, ids(BLOCKS, false), b -> block(b).defaultDestroyTime());
	}

	private void cooking() {
		for (RecipeHolder<?> holder : server.getRecipeManager().getRecipes()) {
			if (!(holder.value() instanceof SmeltingRecipe recipe)) continue;
			Holder<Item> input = recipe.input().items().findFirst().orElse(null);
			if (input == null) continue;
			ItemStack out = recipe.assemble(new SingleRecipeInput(new ItemStack(input.value())));
			String in = id(input.value());
			// Old tools give nuggets, which is no question anybody wants to hear twenty times.
			if (!out.isEmpty() && !id(out.getItem()).endsWith("nugget")) smelting.putIfAbsent(in, id(out.getItem()));
		}
	}

	public static String id(Item item) {
		return BuiltInRegistries.ITEM.getKey(item).getPath();
	}

	private void crafting() {
		Set<String> seen = new LinkedHashSet<>();
		for (RecipeHolder<?> holder : server.getRecipeManager().getRecipes()) {
			if (!(holder.value() instanceof ShapedRecipe recipe) || !holder.id().identifier().getNamespace().equals("minecraft")) continue;
			List<String> grid = new ArrayList<>(Collections.nCopies(9, ""));
			int w = recipe.getWidth(), h = recipe.getHeight();
			int ox = w == 1 ? 1 : 0, oy = h == 1 ? 1 : 0;
			List<ItemStack> stacks = new ArrayList<>();
			for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
				Ingredient part = recipe.getIngredients().get(y * w + x).orElse(null);
				String id = part == null ? "" : id(part.items().findFirst().orElseThrow().value());
				grid.set((y + oy) * 3 + x + ox, id);
				stacks.add(id.isEmpty() ? ItemStack.EMPTY : new ItemStack(item(id)));
			}
			ItemStack out = recipe.assemble(CraftingInput.of(w, h, stacks));
			String result = id(out.getItem());
			if (result.matches("(white|orange|magenta|light_blue|yellow|lime|pink|gray|light_gray|cyan|purple|blue|brown|green|red|black)_.*") && !result.startsWith("white_")) continue;
			if (result.matches("(spruce|birch|jungle|acacia|dark_oak|mangrove|cherry|bamboo|crimson|warped|pale_oak)_.*") || result.matches(".*(waxed|exposed|weathered|oxidized).*")) continue;
			if (seen.add(result)) recipes.add(new Recipe(result, out.getCount(), grid));
		}
		recipes.sort(java.util.Comparator.comparing(Recipe::result));
	}

	/** The nine fields as a real recipe of the running game: what comes out of them, or nothing. */
	public String craft(List<String> grid) {
		List<ItemStack> stacks = grid.stream().map(id -> id.isEmpty() ? ItemStack.EMPTY : new ItemStack(item(id))).toList();
		CraftingInput.Positioned input = CraftingInput.ofPositioned(3, 3, stacks);
		return server.getRecipeManager().getRecipeFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING, input.input(), server.overworld())
				.map(r -> id(r.value().assemble(input.input()).getItem())).orElse("");
	}

	// ---- questions out of all that

	private static Bank.Question choice(String id, String category, int level, String text, List<String> answers, String info, List<String> icons, String show) {
		return new Bank.Question(id, category, level, "choice", text, answers, 1, info, icons, show);
	}

	private void questions(Bank bank, Random random) {
		for (Scale s : scales.values()) {
			for (int i = 0; i < 8; i++) {
				List<Thing> four = distinct(s, 4, random, i < 4 ? 0.3 : 0.08);
				if (four == null) continue;
				four.sort(java.util.Comparator.comparingInt(t -> -t.value));
				String numbers = String.join(", ", four.stream().map(t -> t.name + " " + Bank.number(t.value, s.decimals)).toList());
				bank.questions.add(choice("most_" + s.id + "_" + i, s.id.equals("life") || s.id.equals("height") ? "Mobs" : s.id.equals("food") ? "Essen" : "Werte", i < 4 ? 2 : 3, s.most,
						four.stream().map(Thing::name).toList(), s.unit + ": " + numbers, four.stream().map(Thing::icon).toList(), four.getFirst().show));
			}
		}
		for (Thing t : scales.get("life").things) {
			if (!KNOWN_LIFE.contains(t.show.substring(4))) continue;
			Set<String> values = new LinkedHashSet<>();
			values.add(Bank.number(t.value, 1).replace(",0", ""));
			for (int f : new int[] {t.value * 2, t.value / 2, t.value + 50, t.value * 3 / 2, t.value + 100, t.value * 5}) {
				int rounded = Math.max(10, Math.round(f / 10F) * 10);
				if (values.size() < 4) values.add(Bank.number(rounded, 1).replace(",0", ""));
			}
			bank.questions.add(choice("life_" + t.show.substring(4), "Mobs", 2, "Wie viele Herzen hat dieser Mob: " + t.name + "?", new ArrayList<>(values), "", List.of(t.icon), t.show));
		}
		for (String id : ids(STACKS, false)) {
			int size = stack(id);
			if (size != 1 && size != 16 && size != 64) continue;
			List<String> answers = new ArrayList<>(List.of("1", "16", "64", "8"));
			answers.remove(Integer.toString(size));
			answers.addFirst(Integer.toString(size));
			bank.questions.add(choice("stack_" + id, "Gegenstände", size == 16 ? 2 : 1, "Wie viele davon passen in einen Slot: " + name(id) + "?", answers, "", List.of(id), "item:" + id));
		}
		List<String> outs = smelting.values().stream().distinct().toList();
		for (var entry : smelting.entrySet()) {
			String in = entry.getKey(), out = entry.getValue();
			if (in.matches(".*(raw_|deepslate|_ore|terracotta).*") && !in.equals("ancient_debris")) continue;
			List<String> answers = others(outs, out, 3, random);
			answers.addFirst(out);
			bank.questions.add(choice("smelt_" + in, "Crafting", 1, "Was kommt aus dem Ofen, wenn das hineinkommt: " + name(in) + "?", answers.stream().map(Facts::name).toList(), "", answers, "item:" + out));
		}
		List<String> parts = recipes.stream().flatMap(r -> r.grid.stream()).filter(s -> !s.isEmpty()).distinct().toList();
		for (Recipe r : recipes) {
			List<String> used = r.grid.stream().filter(s -> !s.isEmpty()).distinct().toList();
			if (used.size() < 3) continue;
			String wrong;
			do wrong = parts.get(random.nextInt(parts.size())); while (used.contains(wrong) || similar(wrong, used));
			List<String> answers = new ArrayList<>(List.of(wrong));
			answers.addAll(used.subList(0, 3));
			bank.questions.add(choice("without_" + r.result, "Crafting", 2, "Was gehört nicht ins Rezept: " + name(r.result) + "?", answers.stream().map(Facts::name).toList(), "", answers, "item:" + r.result));
		}
	}

	/** Different kinds of planks or stone would all work, so they are no wrong answers for each other. */
	private static boolean similar(String id, List<String> used) {
		String[] words = id.split("_");
		String last = words[words.length - 1];
		return used.stream().anyMatch(u -> u.endsWith(last)) || id.contains("stone") && used.stream().anyMatch(u -> u.contains("stone") || u.contains("deepslate"));
	}

	private static List<String> others(List<String> from, String not, int count, Random random) {
		List<String> list = new ArrayList<>(from);
		list.remove(not);
		Collections.shuffle(list, random);
		return new ArrayList<>(list.subList(0, Math.min(count, list.size())));
	}

	/** Things of a scale whose values are clearly apart, or null after too many tries. */
	public static List<Thing> distinct(Scale scale, int count, Random random, double apart) {
		for (int tries = 0; tries < 80; tries++) {
			List<Thing> list = new ArrayList<>(scale.things);
			Collections.shuffle(list, random);
			List<Thing> chosen = new ArrayList<>();
			for (Thing t : list) {
				if (chosen.stream().allMatch(c -> Math.abs(c.value - t.value) >= Math.max(1, apart * Math.max(c.value, t.value)))) chosen.add(t);
				if (chosen.size() == count) return chosen;
			}
		}
		return null;
	}

	private void guesses(Bank bank) {
		for (Thing t : scales.get("height").things) {
			String mob = t.show.substring(4);
			bank.guesses.add(new Bank.Guess("height_" + mob, 1, "Wie hoch ist dieser Mob: " + t.name + "? Gemessen wird die Trefferbox.", t.value, 2, "Blöcke", 10, 1000, "", t.icon, "ruler:" + mob));
		}
		for (Thing t : scales.get("life").things) {
			String mob = t.show.substring(4);
			int top = t.value > 500 ? 5000 : t.value > 150 ? 1000 : 300;
			bank.guesses.add(new Bank.Guess("hearts_" + mob, 1, "Wie viele Herzen hat dieser Mob: " + t.name + "?", t.value, 1, "Herzen", 5, top, "", t.icon, "mob:" + mob));
		}
		for (Thing t : scales.get("durability").things) {
			bank.guesses.add(new Bank.Guess("uses_" + t.icon, 3, "Wie viel Haltbarkeit hat das: " + t.name + "?", t.value, 0, "", 1, t.value > 700 ? 3000 : 1000, "", t.icon, "item:" + t.icon));
		}
		for (Thing t : scales.get("fuel").things) {
			bank.guesses.add(new Bank.Guess("burn_" + t.icon, 2, "Wie viele Sekunden brennt das im Ofen: " + t.name + "?", t.value, 0, "Sekunden", 1, t.value > 200 ? 2000 : 200, "Ein Gegenstand braucht 10 Sekunden.", t.icon, "item:" + t.icon));
		}
	}

	/** Value for an expression of the editors such as "life zombie", to check what they wrote. Empty when nobody can know. */
	public static OptionalInt check(String expression) {
		String[] p = expression.split(" ");
		return switch (p[0]) {
			case "life" -> OptionalInt.of((int) life(p[1]));
			case "stack" -> OptionalInt.of(stack(p[1]));
			case "durability" -> OptionalInt.of(durability(p[1]));
			case "food" -> OptionalInt.of(food(p[1]));
			case "fuel" -> OptionalInt.of(fuel(p[1]) / 20);
			case "height" -> OptionalInt.of(Math.round(Props.type(p[1]).getHeight() * 100));
			case "light" -> OptionalInt.of(block(p[1]).defaultBlockState().getLightEmission());
			case "makes" -> OptionalInt.of(get().recipes.stream().filter(r -> r.result.equals(p[1])).mapToInt(Recipe::count).findFirst().orElse(-1));
			case "exists" -> OptionalInt.of(BuiltInRegistries.ITEM.containsKey(Identifier.parse(p[1])) || BuiltInRegistries.ENTITY_TYPE.containsKey(Identifier.parse(p[1])) ? 1 : 0);
			case "smelts" -> OptionalInt.of(p[2].equals(get().smelting.get(p[1])) ? 1 : 0);
			default -> OptionalInt.empty();
		};
	}

	static boolean air(String id) {
		return item(id) == Items.AIR;
	}
}
