package dev.lockout.events;

import dev.lockout.Lockout;
import dev.lockout.quiz.Props;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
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
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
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
	static final class Visit extends Run {
		private static final int HELLO = 10, GIFT = 90;

		private final class Stand {
			final VapeSeller seller;
			final ServerLevel level;
			final Vec3 spot;
			final int since = time;
			final List<BlockPos> blocks = new ArrayList<>();
			AABB room;

			Stand(VapeSeller seller, ServerLevel level, Vec3 spot) {
				this.seller = seller;
				this.level = level;
				this.spot = spot;
			}
		}

		/** Where a stand could be: the middle of the counter and the way the customers come from. */
		private record Site(BlockPos counter, Direction front) {
			/** @param x to the side, @param y up, @param z towards the customers */
			BlockPos at(int x, int y, int z) {
				return counter.relative(front.getClockWise(), x).relative(front, z).above(y);
			}

			AABB room() {
				return AABB.encapsulatingFullBlocks(at(-2, 0, -2), at(2, 4, 1));
			}

			Vec3 point(double x, double y, double z) {
				Vec3 side = Vec3.atLowerCornerOf(front.getClockWise().getUnitVec3i()), ahead = Vec3.atLowerCornerOf(front.getUnitVec3i());
				return Vec3.atBottomCenterOf(counter).add(side.scale(x)).add(ahead.scale(z)).add(0, y, 0);
			}
		}

		private final Map<UUID, Stand> stands = new HashMap<>();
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
				yaw = site.front.toYRot();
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

		/** Where the player looks, if there is any way to do it: trees and hills give way and come back later. Only then further to the side. */
		private Site site(ServerPlayer player) {
			ServerLevel level = player.level();
			Site best = null;
			double least = 110;
			for (int turn = 0; turn < 16; turn++) {
				double angle = Math.toRadians(player.getYRot() + (turn % 2 == 0 ? 1 : -1) * (turn + 1) / 2 * 22.5);
				Vec3 dir = new Vec3(-Math.sin(angle), 0, Math.cos(angle));
				for (int far = 5; far <= 8; far++) {
					Vec3 to = player.position().add(dir.scale(far));
					BlockPos counter = floor(level, BlockPos.containing(to.x, player.getBlockY(), to.z));
					if (counter == null) continue;
					Site site = new Site(counter, Direction.getApproximateNearest(dir.scale(-1)));
					double cost = cost(level, site) + 4 * Math.pow((turn + 1) / 2, 2) + 4 * Math.abs(counter.getY() - player.getBlockY()) + (far - 5) + (seen(player, site) ? 0 : 25);
					if (cost < least) {
						least = cost;
						best = site;
					}
				}
			}
			return best;
		}

		/** The ground closest to the height of the customer, but not the top of a tree. */
		private static BlockPos floor(ServerLevel level, BlockPos near) {
			for (int step = 0; step <= 10; step++) {
				BlockPos pos = near.above(step % 2 == 0 ? step / 2 : -(step + 1) / 2);
				if (standable(level, pos) && !level.getBlockState(pos.below()).is(net.minecraft.tags.BlockTags.LEAVES)) return pos;
			}
			return null;
		}

		/** Nothing stands between the customer and the counter. */
		private static boolean seen(ServerPlayer player, Site site) {
			return player.level().clip(new net.minecraft.world.level.ClipContext(player.getEyePosition(), site.point(0, 1.6, 1.6), net.minecraft.world.level.ClipContext.Block.VISUAL, net.minecraft.world.level.ClipContext.Fluid.NONE, player))
					.getType() == net.minecraft.world.phys.HitResult.Type.MISS;
		}

		private double cost(ServerLevel level, Site site) {
			AABB room = site.room();
			if (stands.values().stream().anyMatch(s -> s.room != null && s.room.intersects(room)) || players().stream().anyMatch(p -> p.level() == level && p.getBoundingBox().intersects(room))) return 1000;
			double cost = 0;
			for (int x = -2; x <= 2; x++) {
				for (int z = -2; z <= 1; z++) {
					if (!level.getWorldBorder().isWithinBounds(site.at(x, 0, z))) return 1000;
					for (int y = 0; y <= 4; y++) {
						BlockPos pos = site.at(x, y, z);
						if (level.getBlockState(pos).hasBlockEntity() || match.temp.contains(level, pos)) return 1000;
						if (!free(level, pos)) cost++;
					}
					if (level.getBlockState(site.at(x, -1, z)).getCollisionShape(level, site.at(x, -1, z)).isEmpty()) cost++;
				}
			}
			return cost;
		}

		private void put(Stand stand, BlockPos pos, BlockState state) {
			if (match.temp.put(stand.level, pos, state, left() + 100)) stand.blocks.add(pos);
		}

		private void build(Stand stand, Site site) {
			ServerLevel level = stand.level;
			stand.room = site.room();
			BlockState air = state("air"), post = state("dark_oak_fence"), wall = state("dark_oak_planks"), counter = state("polished_blackstone"), lamp = state("lantern").setValue(net.minecraft.world.level.block.LanternBlock.HANGING, true);
			BlockState[] roof = {state("magenta_wool"), state("white_wool"), state("cyan_wool"), state("white_wool"), state("magenta_wool")};
			for (int x = -2; x <= 2; x++) {
				for (int z = -2; z <= 1; z++) {
					BlockPos floor = site.at(x, -1, z);
					if (z < 1 && !level.getBlockState(floor).hasBlockEntity()) put(stand, floor, wall);
					for (int y = 0; y <= 4; y++) {
						// High enough for what he has to say, and the lamps do not hang in front of it.
						BlockState block = y == 4 ? roof[x + 2]
								: z == 1 ? y == 3 && Math.abs(x) == 2 ? lamp : air
								: Math.abs(x) == 2 ? z == -1 && y > 0 ? air : post
								: z == -2 ? wall
								: z == 0 && y == 0 ? counter
								: air;
						put(stand, site.at(x, y, z), block);
					}
				}
			}
			float yaw = site.front.toYRot();
			List<Flavour> flavours = new ArrayList<>(List.of(Flavour.values()));
			flavours.remove(Flavour.RAINBOW);
			Collections.shuffle(flavours, new Random(random.nextLong()));
			// The best one hangs in the middle, right above his head.
			flavours.add(4, Flavour.RAINBOW);
			// Six on the wall behind him, two on each end of the counter. Nothing stands between him and the customer.
			for (int i = 0; i < 6; i++) show(level, flavours.get(i), site.point(i % 3 - 1, i < 3 ? 1.7 : 2.6, -1.42), yaw, 0.6);
			for (int i = 0; i < 4; i++) show(level, flavours.get(6 + i), site.point((i < 2 ? -1 : 1) * (0.75 + 0.45 * (i % 2)), 1.27, 0.1), yaw, 0.6);
			adopt(Props.textDisplay(level, "VAPES", site.point(0, 5.2, 1), 2.6, 0xFF6FD8));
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

		void speak(VapeSeller seller, String line) {
			CompoundTag tag = new CompoundTag();
			tag.putInt("entity", seller.getId());
			tag.putString("key", "vape_stand." + line);
			showAll("bubble", tag);
		}

		@Override
		protected void tick(ServerPlayer player) {
			Stand stand = stands.get(player.getUUID());
			if (stand == null || stand.seller.isRemoved()) return;
			VapeSeller seller = stand.seller;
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

		private void close(Stand stand) {
			if (stand.seller.getTradingPlayer() instanceof ServerPlayer p) p.closeContainer();
			for (BlockPos pos : stand.blocks) match.temp.back(stand.level, pos);
			if (stand.room == null) return;
			// Where the stand has been there may be a hill again.
			for (ServerPlayer p : players()) {
				if (p.level() != stand.level || !p.getBoundingBox().intersects(stand.room) || stand.level.noCollision(p)) continue;
				BlockPos up = ground(stand.level, p.getBlockX(), p.getBlockZ(), p.getBlockY(), 8, 1);
				if (up != null) p.teleportTo(p.getX(), up.getY(), p.getZ());
			}
		}

		@Override
		protected void stop() {
			stands.values().forEach(this::close);
		}
	}

	static List<EventDef> list() {
		Catalog.Group g = new Catalog.Group("loot");
		g.add("vape_stand", "lockout:vape", "good", 3, 90, 1.4, "place", s -> s.grounded(), Visit::new);
		return g.list;
	}
}
