package dev.lockout.events;

import dev.lockout.Lockout;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.LookAtTradingPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.TradeWithPlayerGoal;
import net.minecraft.world.entity.npc.wanderingtrader.WanderingTrader;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/** Everybody gets one of these. He has six things under his coat, each of them once. */
public final class Dealer extends WanderingTrader {
	private static final ResourceKey<EntityType<?>> KEY = ResourceKey.create(Registries.ENTITY_TYPE, Lockout.id("dealer"));
	public static final EntityType<Dealer> TYPE = Registry.register(BuiltInRegistries.ENTITY_TYPE, KEY, EntityType.Builder.<Dealer>of(Dealer::new, MobCategory.MISC)
			.sized(0.6F, 1.95F).eyeHeight(1.62F).noSummon().noLootTable().clientTrackingRange(10).build(KEY));

	private record Price(String item, int from, int to) {
	}

	/** What he takes. Nothing here is hard to get, but he never asks for the same twice. */
	private static final List<Price> PRICES = List.of(new Price("iron_ingot", 4, 12), new Price("gold_ingot", 3, 9), new Price("diamond", 1, 2), new Price("emerald", 2, 5),
			new Price("coal", 10, 24), new Price("cobblestone", 32, 64), new Price("oak_log", 12, 28), new Price("bread", 3, 7), new Price("redstone", 10, 24), new Price("lapis_lazuli", 6, 14),
			new Price("copper_ingot", 10, 28), new Price("string", 4, 10), new Price("bone", 5, 12), new Price("gunpowder", 3, 7), new Price("leather", 3, 8), new Price("apple", 2, 5),
			new Price("cooked_beef", 3, 7), new Price("arrow", 8, 20), new Price("rotten_flesh", 5, 14), new Price("sand", 24, 48), new Price("stick", 24, 48), new Price("wheat", 6, 16),
			new Price("white_wool", 4, 10), new Price("cooked_porkchop", 3, 7), new Price("raw_iron", 5, 12), new Price("cobbled_deepslate", 24, 56), new Price("flint", 4, 9));

	UUID owner;
	int sold;

	public Dealer(EntityType<? extends WanderingTrader> type, Level level) {
		super(type, level);
	}

	public static void init() {
		FabricDefaultAttributeRegistry.register(TYPE, Mob.createMobAttributes());
	}

	@Override
	protected void registerGoals() {
		goalSelector.addGoal(0, new FloatGoal(this));
		goalSelector.addGoal(1, new TradeWithPlayerGoal(this));
		goalSelector.addGoal(1, new LookAtTradingPlayerGoal(this));
		goalSelector.addGoal(2, new LookAtPlayerGoal(this, Player.class, 7));
		goalSelector.addGoal(3, new RandomLookAroundGoal(this));
	}

	/** Half of the prices are things the customer has in the pockets, the other half has to be found first. */
	void stock(ServerPlayer customer, RandomSource random) {
		List<Price> have = new ArrayList<>(), rest = new ArrayList<>();
		for (Price p : PRICES) (customer.getInventory().countItem(item(p)) >= p.from ? have : rest).add(p);
		Random shuffle = new Random(random.nextLong());
		Collections.shuffle(have, shuffle);
		Collections.shuffle(rest, shuffle);
		List<Price> chosen = new ArrayList<>(have.subList(0, Math.min(3, have.size())));
		while (chosen.size() < 6) chosen.add(rest.isEmpty() ? have.removeLast() : rest.removeFirst());
		Collections.shuffle(chosen, shuffle);
		getOffers().clear();
		for (int i = 0; i < 6; i++) {
			Price p = chosen.get(i);
			getOffers().add(new MerchantOffer(new ItemCost(item(p), p.from + random.nextInt(p.to - p.from + 1)), Stuff.fresh(Stuff.ALL.get(i), random), 1, 0, 0));
		}
	}

	private static Item item(Price p) {
		return BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(p.item));
	}

	@Override
	protected void updateTrades(ServerLevel level) {
	}

	@Override
	public InteractionResult mobInteract(Player player, InteractionHand hand) {
		if (player instanceof ServerPlayer p && owner != null && !owner.equals(p.getUUID())) {
			if (hand == InteractionHand.MAIN_HAND) {
				p.sendOverlayMessage(Component.translatable("event.lockout.dealer.other").withColor(0xFFC83D));
				makeSound(SoundEvents.WANDERING_TRADER_NO);
			}
			return InteractionResult.CONSUME;
		}
		return super.mobInteract(player, hand);
	}

	@Override
	public void notifyTrade(MerchantOffer offer) {
		super.notifyTrade(offer);
		sold++;
		if (getTradingPlayer() instanceof ServerPlayer p) p.sendOverlayMessage(Component.translatable("event.lockout.dealer.sold" + Math.min(6, sold)).withColor(0xFFC83D));
	}

	/** Has smoked a few himself. */
	@Override
	public float getVoicePitch() {
		return 0.62F + random.nextFloat() * 0.08F;
	}

	@Override
	public boolean showProgressBar() {
		return false;
	}

	/** One dealer for everybody, each in front of his customer. */
	static final class Visit extends Run {
		private final Map<UUID, Dealer> dealers = new HashMap<>();

		@Override
		protected void join(ServerPlayer player) {
			Dealer before = dealers.get(player.getUUID());
			if (before != null && !before.isRemoved()) return;
			BlockPos spot = spot(player, 3, 6);
			if (spot == null) spot = player.blockPosition();
			Dealer dealer = spawn(TYPE, player.level(), center(spot), d -> {
				d.owner = player.getUUID();
				d.setPermanentlyInvulnerable(true);
				d.stock(player, random);
			});
			if (dealer == null) return;
			dealers.put(player.getUUID(), dealer);
			dealer.getLookControl().setLookAt(player);
			particles(player.level(), ParticleTypes.CAMPFIRE_COSY_SMOKE, center(spot).add(0, 0.8, 0), 16, 0.35, 0.01);
			sound(dealer, SoundEvents.WANDERING_TRADER_REAPPEARED, 1, 0.6F);
			say(player, "hello");
			match.markDirty();
		}

		@Override
		protected void tick(ServerPlayer player) {
			Dealer dealer = dealers.get(player.getUUID());
			if (dealer == null || dealer.isRemoved()) return;
			if (every(9) && random.nextInt(3) == 0) particles(player.level(), ParticleTypes.CAMPFIRE_COSY_SMOKE, dealer.position().add(dealer.getLookAngle().scale(0.4)).add(0, 1.5, 0), 1, 0.02, 0.004);
			if (time == length / 2 && dealer.sold == 0) say(player, "waiting");
			if (left() == 200) {
				say(player, "leaving");
				sound(dealer, SoundEvents.WANDERING_TRADER_AMBIENT, 1, 0.6F);
			}
			// Sold out, so he has no reason to stay.
			if (dealer.sold >= 6 && dealer.getTradingPlayer() == null && dealers.values().stream().allMatch(d -> d.sold >= 6)) endNow();
		}

		@Override
		protected void write(ServerPlayer viewer, CompoundTag tag) {
			Dealer dealer = dealers.get(viewer.getUUID());
			if (dealer != null) tag.putInt("dealer", dealer.getId());
		}

		@Override
		protected void stop() {
			for (Dealer d : dealers.values()) {
				if (d.getTradingPlayer() instanceof ServerPlayer p) p.closeContainer();
			}
		}
	}

	static List<EventDef> list() {
		Catalog.Group g = new Catalog.Group("loot");
		g.add("rollercoaster", "powered_rail", "good", 8, 60, 1.3, "place input camera", s -> s.outside() && s.grounded() && s.sameLevel(), RollerCoaster::new);
		g.add("homing_bow", "bow", "good", 3, 75, 1.4, "bow", s -> true, HomingBow::new);
		g.add("super_rod", "fishing_rod", "good", 3, 75, 1.4, "", s -> true, SuperRod::new);
		g.add("dealer", "campfire", "mixed", 3, 90, 1.6, "", s -> s.grounded(), Visit::new);
		return g.list;
	}

	/** Everybody who looks like a person and is none. */
	static List<EventDef> figures() {
		Catalog.Group g = new Catalog.Group("mobs");
		g.add("sahur", "spruce_log", "bad", 4, 64, 1.2, "", s -> s.grounded(), Sahur.Hunt::new);
		g.add("vape_kid", "lockout:vape", "good", 0, 75, 1.4, "", s -> s.grounded(), VapeKid.Visit::new);
		g.add("backrooms", "yellow_wool", "bad", 5, 125, 1.2, "place input camera hotbar", s -> s.grounded(), Backrooms::new);
		g.add("self_duel", "iron_sword", "bad", 5, 120, 1.2, "", s -> s.grounded(), Duel::new);
		g.add("doppelganger", "player_head", "mixed", 0, 150, 1.4, "", s -> s.group() && s.grounded(), Doubles::new);
		return g.list;
	}
}
