package dev.lockout.events;

import dev.lockout.Lockout;
import dev.lockout.quiz.Props;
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
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.LookAtTradingPlayerGoal;
import net.minecraft.world.entity.npc.wanderingtrader.WanderingTrader;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/** Runs a little stand full of vapes. The first one is a present, everything after that is really expensive. */
public final class VapeSeller extends WanderingTrader {
	private static final ResourceKey<EntityType<?>> KEY = ResourceKey.create(Registries.ENTITY_TYPE, Lockout.id("vape_seller"));
	public static final EntityType<VapeSeller> TYPE = Registry.register(BuiltInRegistries.ENTITY_TYPE, KEY, EntityType.Builder.<VapeSeller>of(VapeSeller::new, MobCategory.MISC)
			.sized(0.6F, 1.8F).eyeHeight(1.62F).noSummon().noLootTable().clientTrackingRange(10).build(KEY));

	private record Price(String item, int from, int to) {
	}

	private static final List<Price> PRICES = List.of(new Price("diamond", 4, 7), new Price("emerald", 14, 24), new Price("gold_ingot", 20, 32), new Price("iron_ingot", 36, 56),
			new Price("lapis_lazuli", 40, 64), new Price("redstone", 48, 64), new Price("coal_block", 6, 10), new Price("golden_apple", 2, 3), new Price("ender_pearl", 5, 8),
			new Price("obsidian", 12, 20), new Price("experience_bottle", 20, 32), new Price("blaze_rod", 5, 8), new Price("copper_block", 10, 16), new Price("netherite_scrap", 1, 1));
	private static final int OFFERS = 6;

	/** How far the hand with the vape is at the mouth, for the pictures only. */
	public float vape, vapeBefore;
	private Visit visit;
	private int sold;

	public VapeSeller(EntityType<? extends WanderingTrader> type, Level level) {
		super(type, level);
	}

	public static void init() {
		FabricDefaultAttributeRegistry.register(TYPE, Mob.createMobAttributes());
	}

	/** He stays behind his counter. */
	@Override
	protected void registerGoals() {
		goalSelector.addGoal(1, new LookAtTradingPlayerGoal(this));
		goalSelector.addGoal(2, new LookAtPlayerGoal(this, Player.class, 12, 1));
	}

	@Override
	public boolean isPushable() {
		return false;
	}

	@Override
	public void tick() {
		super.tick();
		if (!level().isClientSide()) return;
		vapeBefore = vape;
		vape += ((isUsingItem() ? 1 : 0) - vape) * 0.4F;
	}

	/** Five different flavours and the rainbow, which costs the most. Two of the prices are things the customer could pay right now, if there are any. */
	private void stock(ServerPlayer customer, RandomSource random) {
		List<Price> have = new ArrayList<>(), rest = new ArrayList<>();
		for (Price p : PRICES) (customer.getInventory().countItem(item(p)) >= p.from ? have : rest).add(p);
		Random shuffle = new Random(random.nextLong());
		Collections.shuffle(have, shuffle);
		Collections.shuffle(rest, shuffle);
		List<Price> chosen = new ArrayList<>(have.subList(0, Math.min(2, have.size())));
		while (chosen.size() < OFFERS - 1) chosen.add(rest.isEmpty() ? have.removeLast() : rest.removeFirst());
		Collections.shuffle(chosen, shuffle);
		chosen.add(new Price("diamond", 9, 14));
		List<Flavour> flavours = new ArrayList<>(List.of(Flavour.values()));
		flavours.remove(Flavour.RAINBOW);
		Collections.shuffle(flavours, shuffle);
		flavours.add(OFFERS - 1, Flavour.RAINBOW);
		getOffers().clear();
		for (int i = 0; i < OFFERS; i++) {
			Price p = chosen.get(i);
			getOffers().add(new MerchantOffer(new ItemCost(item(p), p.from + random.nextInt(p.to - p.from + 1)), flavours.get(i).fill(new ItemStack(Stuff.VAPE)), 2, 0, 0));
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
		// The present comes first.
		if (player instanceof ServerPlayer p && (visit == null || hand == InteractionHand.MAIN_HAND && visit.gift(this, p))) return InteractionResult.CONSUME;
		return super.mobInteract(player, hand);
	}

	@Override
	public void notifyTrade(MerchantOffer offer) {
		super.notifyTrade(offer);
		if (visit != null) visit.speak(this, "sold" + sold++ % 4);
	}

	@Override
	protected SoundEvent getAmbientSound() {
		return null;
	}

	@Override
	protected SoundEvent getTradeUpdatedSound(boolean fits) {
		return SoundEvents.UI_BUTTON_CLICK.value();
	}

	@Override
	public SoundEvent getNotifyTradeSound() {
		return SoundEvents.EXPERIENCE_ORB_PICKUP;
	}

	@Override
	public boolean showProgressBar() {
		return false;
	}

	/** One stand for everybody, right in front of them. */
	static final class Visit extends Booth {
		private static final int HELLO = 10, GIFT = 90;
		/** The height of the shelves, the upper one first. */
		private static final double[] SHELVES = {2.86, 2.06};

		Visit() {
			super(2);
		}

		private final Set<UUID> gifted = new HashSet<>();

		@Override
		protected void join(ServerPlayer player) {
			Stand before = stands.get(player.getUUID());
			if (before != null && !before.seller.isRemoved() && before.level == player.level()) return;
			ServerLevel level = player.level();
			Site site = site(player);
			Vec3 at;
			float yaw;
			if (site != null) {
				at = site.point(0, 0, -1);
				yaw = site.front().toYRot();
			} else {
				// No room for a stand here, so he comes without it.
				BlockPos spot = spot(player, 2, 6);
				at = spot == null ? player.position() : center(spot);
				yaw = player.getYRot() + 180;
			}
			VapeSeller seller = spawn(TYPE, level, at, s -> {
				s.visit = this;
				s.setPermanentlyInvulnerable(true);
				s.stock(player, random);
				s.setItemSlot(EquipmentSlot.MAINHAND, Stuff.fresh(Stuff.VAPE, random));
				s.snapTo(at.x, at.y, at.z, yaw, 0);
				s.setYHeadRot(yaw);
				s.setYBodyRot(yaw);
			});
			if (seller == null) return;
			if (before != null) close(before);
			Stand stand = new Stand(seller, level, at);
			stands.put(player.getUUID(), stand);
			if (site != null) build(stand, site);
			particles(level, ParticleTypes.CLOUD, at.add(0, 1, 0), 40, 1.6, 0.02);
			sound(seller, named("block.wood.place"), 1, 0.8F);
			sound(seller, SoundEvents.BELL_BLOCK, 0.7F, 1.5F);
			match.markDirty();
		}

		/** Dark, with a lot of neon. What he has today is on the wall behind him: left and right with the prices, in the middle on the shelves. */
		private void build(Stand stand, Site site) {
			ServerLevel level = stand.level;
			stand.room = site.room();
			BlockState air = state("air"), post = state("nether_brick_fence"), wall = state("polished_blackstone_bricks"), counter = state("polished_blackstone"), black = state("black_concrete"), purple = state("purple_concrete"), lamp = state("pearlescent_froglight");
			for (int x = -2; x <= 2; x++) {
				for (int z = -2; z <= 1; z++) {
					BlockPos floor = site.at(x, -1, z);
					if (z < 1 && !level.getBlockState(floor).hasBlockEntity()) put(stand, floor, (x + z) % 2 == 0 ? black : purple);
					for (int y = 0; y <= 4; y++) {
						BlockState block = z == 1 ? air
								: y == 4 ? z == -1 && Math.abs(x) == 1 ? lamp : x % 2 == 0 ? purple : black
								: z == -2 ? wall
								: y == 0 && (z == 0 || Math.abs(x) == 2) ? counter
								: z == 0 && Math.abs(x) == 2 ? post
								: air;
						put(stand, site.at(x, y, z), block);
					}
				}
			}
			clearSign(stand, site);
			List<Decor.Piece> pieces = new ArrayList<>(List.of(awning(site, 0xC23BD6, 0x2A2238), piece(site, "stand_sign_vape", 0, 5.24, 0.63, 1.25, true), piece(site, "stand_counter_vape", 0, 0.833, 0.52, 5 / 3.0, false)));
			for (int side : new int[]{1, -1}) pieces.add(piece(site, "stand_menu_vape", 1.62 * side, MENU, -1.43, 1, true));
			for (double y : SHELVES) pieces.add(piece(site, "stand_shelf", 0, y, -1.36, 1.1, false));
			pieces.forEach(p -> adopt(Decor.spawn(level, p)));
			float yaw = site.front().toYRot();
			List<Component> first = new ArrayList<>(), second = new ArrayList<>();
			List<Flavour> flavours = new ArrayList<>(List.of(Flavour.values()));
			List<MerchantOffer> offers = ((VapeSeller) stand.seller).getOffers();
			for (int i = 0; i < offers.size(); i++) {
				Flavour flavour = Flavour.of(offers.get(i).getResult());
				flavours.remove(flavour);
				List<Component> list = i < OFFERS / 2 ? first : second;
				if (!list.isEmpty()) list.add(Component.empty());
				list.add(flavour.title().withStyle(s -> flavour == Flavour.RAINBOW ? s : s.withColor(soft(flavour.colour))));
				list.add(Decor.price(offers.get(i).getBaseCostA()));
				// The last one is the best one. It stands in the middle of the upper shelf.
				int place = i == OFFERS - 1 ? 1 : i == 1 ? OFFERS - 1 : i;
				show(level, flavour, site.point(0.46 * (1 - place % 3), SHELVES[place / 3] + 0.24, -1.33), yaw, 0.6);
			}
			menu(level, site, 1.62, Component.translatable("lockout.stand.vape.today").withColor(0x46E6FF), first, 0.52, false);
			menu(level, site, -1.62, Component.translatable("lockout.stand.vape.special").withColor(0x46E6FF), second, 0.52, false);
			easel(level, site, -1.9, 1.25, 1.1, List.of(Component.translatable("lockout.stand.vape.free0").withColor(0xF4EFE6), Component.translatable("lockout.stand.vape.free1").withColor(0xFF9BE4)), 0.5);
			// Two more on each end of the counter. Nothing stands between him and the customer.
			Collections.shuffle(flavours, new Random(random.nextLong()));
			for (int i = 0; i < 4; i++) show(level, flavours.get(i), site.point((i < 2 ? -1 : 1) * (0.85 + 0.45 * (i % 2)), 1.24, 0.1), yaw, 0.6);
		}

		/** Bright enough to be read on black. */
		private static int soft(int colour) {
			int r = colour >> 16 & 255, g = colour >> 8 & 255, b = colour & 255;
			return (r + (255 - r) * 2 / 5) << 16 | (g + (255 - g) * 2 / 5) << 8 | b + (255 - b) * 2 / 5;
		}

		private void show(ServerLevel level, Flavour flavour, Vec3 at, float yaw, double size) {
			Entity display = Props.itemDisplay(level, "lockout:vape", at, size);
			// The side with the window belongs to the customer.
			display.setYRot(yaw + 180);
			display.getSlot(0).set(flavour.fill(new ItemStack(Stuff.VAPE)));
			adopt(display);
		}

		/** @return true if this player still had one coming */
		boolean gift(VapeSeller seller, ServerPlayer player) {
			if (!gifted.add(player.getUUID())) return false;
			seller.stopUsingItem();
			seller.swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, true);
			speak(seller, "gift" + random.nextInt(2));
			Gifts.hand(player, Stuff.fresh(Stuff.VAPE, random));
			sound(player, SoundEvents.ITEM_PICKUP, 1, 0.8F);
			particles(player.level(), ParticleTypes.HAPPY_VILLAGER, player.position().add(0, 1, 0), 12, 0.5, 0);
			say(player, "free");
			return true;
		}

		@Override
		protected void tick(ServerPlayer player) {
			Stand stand = stands.get(player.getUUID());
			if (stand == null || stand.seller.isRemoved()) return;
			VapeSeller seller = (VapeSeller) stand.seller;
			int t = time - stand.since;
			if (t == HELLO) speak(seller, "hello" + random.nextInt(3));
			// Whoever has run away gets it as soon as they are back.
			if (t >= GIFT && !gifted.contains(player.getUUID()) && player.level() == stand.level && player.distanceTo(seller) < 9) gift(seller, player);
			if (seller.position().distanceToSqr(stand.spot) > 0.04) seller.teleportTo(stand.spot.x, stand.spot.y, stand.spot.z);
			smoke(seller, t % 160);
			if (left() == 80) speak(seller, "bye");
		}

		/** Tests his goods himself, but not while he is talking business. */
		private void smoke(VapeSeller seller, int t) {
			if (t == 130 && seller.getTradingPlayer() == null) seller.startUsingItem(InteractionHand.MAIN_HAND);
			if (t == 130 + Stuff.VAPE.ticks - 1 && seller.isUsingItem()) {
				seller.stopUsingItem();
				sound(seller, named("entity.player.breath"), 0.7F, 0.7F);
				mode.drugs().puff(seller, Stuff.flavour(seller.getMainHandItem()), true);
			}
		}
	}

	static List<EventDef> list() {
		Catalog.Group g = new Catalog.Group("loot");
		g.add("vape_stand", "lockout:vape", "good", 3, 90, 1.4, "place", s -> s.grounded(), Visit::new);
		return g.list;
	}
}
