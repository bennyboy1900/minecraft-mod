package dev.lockout.market;

import dev.lockout.Lockout;
import dev.lockout.core.Market;
import dev.lockout.core.MarketDef;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SmithingTrimRecipe;
import net.minecraft.world.item.crafting.display.SlotDisplayContext;
import net.minecraft.world.item.enchantment.ItemEnchantments;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;

/** Knows what everything in Minecraft is worth: raw materials from the table, everything else from its recipe. */
public final class Goods {
	/** What working on something adds to the price of its ingredients. */
	private static final double LABOUR = 1.08;
	private static final double FUEL = 0.3;
	private static final double ENCHANTMENT = 15;
	/** Crafting results that must not get a price from their recipe. */
	private static final Set<String> NEVER = Set.of("written_book", "filled_map");

	private record Known(double price, String root, String category) {
	}

	/** One recipe. @param left what is still there afterwards, like the bucket of the milk */
	public record Work(String result, int count, List<List<String>> ingredients, List<String> left, double extra) {
	}

	/** @param units how many whole pieces the stack counts as */
	public record Worth(Market.Good good, double units) {
	}

	private Goods() {
	}

	public static String id(Item item) {
		Identifier id = BuiltInRegistries.ITEM.getKey(item);
		return id.getNamespace().equals("minecraft") ? id.getPath() : id.toString();
	}

	static Market build(ServerLevel level, double swing) {
		Market market = new Market(swing);
		Map<String, Known> known = new HashMap<>();
		Map<String, MarketDef.Price> table = Lockout.data().prices;
		List<String> all = BuiltInRegistries.ITEM.stream().map(Goods::id).toList();
		for (Map.Entry<String, MarketDef.Price> entry : listed(all).entrySet()) {
			String id = entry.getKey();
			MarketDef.Price price = entry.getValue();
			MarketDef.Price base = table.getOrDefault(price.root(), price);
			market.add(new Market.Good(id, price.price(), market.root(price.root(), price.category(), base.price()), price.buy()));
			known.put(id, new Known(price.price(), price.root(), price.category()));
		}
		Map<String, Known> made = new HashMap<>();
		List<Work> works = works(level);
		boolean changed = true;
		for (int pass = 0; pass < 24 && changed; pass++) {
			changed = false;
			for (Work work : works) {
				if (known.containsKey(work.result) || NEVER.contains(work.result)) continue;
				Known now = price(work, known, made);
				Known before = made.get(work.result);
				if (now != null && (before == null || now.price < before.price - 1e-6)) {
					made.put(work.result, now);
					changed = true;
				}
			}
		}
		made.forEach((id, k) -> market.add(new Market.Good(id, Math.round(k.price * 100) / 100.0, market.indexOf(k.root), false)));
		if (Lockout.LOGGER.isDebugEnabled()) {
			TreeSet<String> open = new TreeSet<>(all);
			open.removeAll(market.goods().keySet());
			Lockout.LOGGER.debug("Not sold on the market: {}", open);
		}
		Lockout.LOGGER.info("The market opens with {} goods in {} commodities", market.goods().size(), market.roots().size());
		return market;
	}

	/** Everything that has a price in the table, also by a pattern like *_log. */
	public static Map<String, MarketDef.Price> listed(List<String> ids) {
		Map<String, MarketDef.Price> table = Lockout.data().prices, result = new LinkedHashMap<>();
		Map<String, Pattern> patterns = new LinkedHashMap<>();
		table.values().stream().filter(p -> p.id().contains("*")).forEach(p -> patterns.put(p.id(), Pattern.compile(p.id().replace("*", ".*"))));
		for (String id : ids) {
			MarketDef.Price price = table.get(id);
			if (price == null) price = patterns.entrySet().stream().filter(e -> e.getValue().matcher(id).matches()).map(e -> table.get(e.getKey())).findFirst().orElse(null);
			if (price != null) result.put(id, price);
		}
		return result;
	}

	/** Every recipe of the game that turns plain items into a plain item. */
	public static List<Work> works(ServerLevel level) {
		var context = SlotDisplayContext.fromLevel(level);
		List<Work> works = new ArrayList<>();
		for (RecipeHolder<?> holder : level.getServer().getRecipeManager().getRecipes()) {
			Recipe<?> recipe = holder.value();
			RecipeType<?> type = recipe.getType();
			boolean oven = type == RecipeType.SMELTING;
			if (recipe instanceof SmithingTrimRecipe || !oven && type != RecipeType.CRAFTING && type != RecipeType.STONECUTTING && type != RecipeType.SMITHING) continue;
			if (recipe.display().isEmpty()) continue;
			ItemStack result = recipe.display().getFirst().result().resolveForFirstStack(context);
			if (result.isEmpty() || !result.getComponentsPatch().isEmpty()) continue;
			List<List<String>> ingredients = new ArrayList<>();
			List<String> left = new ArrayList<>();
			for (Ingredient ingredient : recipe.placementInfo().ingredients()) {
				ingredients.add(ingredient.items().map(i -> id(i.value())).toList());
				ItemStackTemplate rest = ingredient.items().findFirst().map(i -> i.value().getCraftingRemainder()).orElse(null);
				if (rest != null) left.add(id(rest.item().value()));
			}
			if (!ingredients.isEmpty()) works.add(new Work(id(result.getItem()), result.getCount(), ingredients, left, oven ? FUEL : 0));
		}
		return works;
	}

	/** The cheapest way to do it, or null while an ingredient is still unknown. */
	private static Known price(Work work, Map<String, Known> known, Map<String, Known> made) {
		double sum = work.extra;
		Known main = null;
		for (List<String> options : work.ingredients) {
			Known best = null;
			for (String option : options) {
				Known k = known.getOrDefault(option, made.get(option));
				if (k != null && (best == null || k.price < best.price)) best = k;
			}
			if (best == null) return null;
			sum += best.price;
			if (main == null || best.price > main.price) main = best;
		}
		for (String rest : work.left) {
			Known k = known.getOrDefault(rest, made.get(rest));
			if (k == null) return null;
			sum -= k.price;
		}
		return new Known(Math.max(0.05, sum * LABOUR / work.count), main.root, main.category);
	}

	/** What a stack counts as on the market, or null when nobody takes it. */
	public static Worth of(Market market, ItemStack stack) {
		if (stack.isEmpty()) return null;
		Market.Good good = market.good(id(stack.getItem()));
		if (stack.is(Items.POTION) || stack.is(Items.SPLASH_POTION) || stack.is(Items.LINGERING_POTION)) {
			PotionContents potion = stack.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY);
			// Everybody can fill a bottle with water.
			if (potion.potion().isEmpty() || potion.is(Potions.WATER) || potion.is(Potions.MUNDANE) || potion.is(Potions.THICK)) good = market.good("glass_bottle");
		}
		if (good == null) return null;
		// Nobody checks what is inside, so it has to be empty.
		if (stack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).nonEmptyItems().iterator().hasNext()) return null;
		if (!stack.getOrDefault(DataComponents.BUNDLE_CONTENTS, BundleContents.EMPTY).isEmpty()) return null;
		double condition = stack.isDamageableItem() ? 1 - stack.getDamageValue() / (double) stack.getMaxDamage() : 1;
		int levels = 0;
		for (var entry : stack.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY).entrySet()) levels += entry.getIntValue();
		for (var entry : stack.getOrDefault(DataComponents.STORED_ENCHANTMENTS, ItemEnchantments.EMPTY).entrySet()) levels += entry.getIntValue();
		return new Worth(good, stack.getCount() * Math.max(0.05, condition + levels * ENCHANTMENT / Math.max(ENCHANTMENT, good.base())));
	}

	public static String id(ItemStack stack) {
		return id(stack.getItem());
	}

	public static ItemStack stack(String id, int count) {
		return new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse(id)), count);
	}
}
