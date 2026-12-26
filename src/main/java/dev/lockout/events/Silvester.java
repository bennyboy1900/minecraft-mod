package dev.lockout.events;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.clock.WorldClocks;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.FireworkExplosion;
import net.minecraft.world.item.component.Fireworks;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.Merchant;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** The day runs out within seconds, and at midnight somebody sells firecrackers out of the boot of his car. Entirely legal. */
final class Silvester extends Booth {
	/** Until midnight. */
	private static final int LAPSE = 80, DAY = 24000, MIDNIGHT = 18000;
	/** Ticks before the end: he packs up, gets in, starts the engine, is gone. */
	private static final int PACKS = 230, WALKS = 205, SITS = 150, STARTS = 128, DRIVES = 100;
	private static final int[] COLORS = {0xFF4D5E, 0xFFC83D, 0x5CE08A, 0x4DB8FF, 0xC77DFF, 0xFF8AD0, 0xFFFFFF};

	/** One customer and what the things cost for them. */
	private final class Deal implements Merchant {
		private final Trader seller;
		private MerchantOffers offers = new MerchantOffers();
		private Player customer;

		Deal(Trader seller, ServerPlayer player) {
			this.seller = seller;
			Set<Item> taken = new HashSet<>();
			double[] worth = {1, 1.6, 2.6, 4, 6.5};
			int[] count = {4, 3, 2, 2, 1}, often = {4, 4, 3, 2, 2};
			for (Boeller.Kind kind : Boeller.Kind.values()) {
				int i = kind.ordinal();
				ItemStack price = Pockets.price(player, worth[i], taken, random);
				taken.add(price.getItem());
				offers.add(new MerchantOffer(new ItemCost(price.getItem(), price.getCount()), Boeller.make(kind, count[i], Doener.luck(random)), often[i], 0, 0));
			}
		}

		@Override
		public void setTradingPlayer(Player player) {
			customer = player;
		}

		@Override
		public Player getTradingPlayer() {
			return customer;
		}

		@Override
		public MerchantOffers getOffers() {
			return offers;
		}

		@Override
		public void overrideOffers(MerchantOffers offers) {
			this.offers = offers;
		}

		@Override
		public void notifyTrade(MerchantOffer offer) {
			offer.increaseUses();
			boolean big = offer.getResult().getItem() instanceof Boeller b && b.kind == Boeller.Kind.UNINSTALLER;
			speak(seller, big ? "sold_big" : "sold" + random.nextInt(4));
			sound(seller, SoundEvents.EXPERIENCE_ORB_PICKUP, 0.6F, 0.9F);
		}

		@Override
		public void notifyTradeUpdated(ItemStack stack) {
		}

		@Override
		public int getVillagerXp() {
			return 0;
		}

		@Override
		public void overrideXp(int xp) {
		}

		@Override
		public boolean showProgressBar() {
			return false;
		}

		@Override
		public SoundEvent getNotifyTradeSound() {
			return SoundEvents.EXPERIENCE_ORB_PICKUP;
		}

		@Override
		public boolean isClientSide() {
			return false;
		}

		@Override
		public boolean stillValid(Player player) {
			return !seller.isRemoved() && left() > PACKS && player.distanceTo(seller) < 9;
		}
	}

	private static final class Ride {
		final Stand stand;
		final Corsa car;

		Ride(Stand stand, Corsa car) {
			this.stand = stand;
			this.car = car;
		}
	}

	private final List<Ride> rides = new ArrayList<>();
	private final Map<UUID, Deal> deals = new HashMap<>();
	private final Set<UUID> gifted = new HashSet<>();

	Silvester() {
		super(4);
	}

	// ------------------------------------------------------------------ midnight

	private long now() {
		return match.server.overworld().getOverworldClockTime();
	}

	@Override
	protected void start() {
		long left = Math.floorMod(MIDNIGHT - now(), (long) DAY);
		WorldEvents.clock(match.server, Math.max(1, left / (float) LAPSE));
	}

	private void midnight() {
		WorldEvents.normalClock(match.server);
		match.server.clockManager().setTotalTicks(match.server.registryAccess().lookupOrThrow(Registries.WORLD_CLOCK).getOrThrow(WorldClocks.OVERWORLD), Math.floorDiv(now() + DAY / 2, (long) DAY) * DAY - DAY / 2 + (MIDNIGHT - DAY / 2));
		each(p -> {
			say(p, "midnight");
			sound(p, named("lockout:boeller.midnight"), 1.2F, 1);
			for (int i = 0; i < 6; i++) rocket(p, 10 + random.nextInt(18));
		});
	}

	/** Far enough away to be nothing but beautiful. */
	private void rocket(ServerPlayer p, double far) {
		ServerLevel level = p.level();
		double angle = random.nextDouble() * Math.PI * 2;
		int x = (int) (p.getX() + Math.cos(angle) * far), z = (int) (p.getZ() + Math.sin(angle) * far);
		int top = surface(level, x, z);
		// Under a roof there is no sky.
		if (!level.canSeeSky(p.blockPosition()) || top > p.getY() + 24) return;
		List<FireworkExplosion> list = new ArrayList<>();
		for (int i = 0; i < 1 + random.nextInt(3); i++) {
			list.add(new FireworkExplosion(FireworkExplosion.Shape.values()[random.nextInt(FireworkExplosion.Shape.values().length)], IntArrayList.of(COLORS[random.nextInt(COLORS.length)], COLORS[random.nextInt(COLORS.length)]),
					IntArrayList.of(COLORS[random.nextInt(COLORS.length)]), random.nextBoolean(), random.nextInt(3) == 0));
		}
		ItemStack stack = new ItemStack(Items.FIREWORK_ROCKET);
		stack.set(DataComponents.FIREWORKS, new Fireworks(2 + random.nextInt(2), list));
		level.addFreshEntity(new FireworkRocketEntity(level, x + 0.5, Math.max(top, p.getY()), z + 0.5, stack));
	}

	// ------------------------------------------------------------------ the car

	@Override
	protected void join(ServerPlayer player) {
		if (near(player, 30) != null || left() < PACKS) return;
		ServerLevel level = player.level();
		Site site = site(player);
		Vec3 at;
		float yaw = player.getYRot() + 180;
		if (site != null) {
			at = site.point(-1.35, 0, 0.75);
			yaw = site.front().toYRot();
		} else {
			// Down here there is no way in for a car.
			BlockPos spot = spot(player, 2, 6);
			at = spot == null ? player.position() : center(spot);
		}
		float to = yaw;
		Trader seller = spawn(Trader.BOELLER_DEALER, level, at, s -> {
			s.setPermanentlyInvulnerable(true);
			s.snapTo(at.x, at.y, at.z, to, 0);
			s.face(to);
		});
		if (seller == null) return;
		Stand stand = new Stand(seller, level, at);
		seller.asked = p -> deal(stand, p);
		stands.put(UUID.randomUUID(), stand);
		particles(level, ParticleTypes.CLOUD, at.add(0, 1, 0), 30, 1, 0.02);
		if (site == null) return;
		stand.room = site.room();
		BlockState air = state("air"), road = state("gravel");
		for (int x = -2; x <= 2; x++) for (int z = -4; z <= 1; z++) {
			BlockPos floor = site.at(x, -1, z);
			if (level.getBlockState(floor).getCollisionShape(level, floor).isEmpty()) put(stand, floor, road);
			for (int y = 0; y <= 2; y++) if (!level.getBlockState(site.at(x, y, z)).isAir()) put(stand, site.at(x, y, z), air);
		}
		// A lamp in the boot, or nobody sees at midnight what they are buying.
		put(stand, site.at(0, 2, 0), state("light"));
		// Its front is where it is going to drive to, the open boot is for the customers.
		Vec3 middle = site.point(0.35, 0, -1.75);
		Corsa car = spawn(Corsa.TYPE, level, middle, c -> {
			c.snapTo(middle.x, middle.y, middle.z, to + 180, 0);
			c.setBoundingBox(c.getBoundingBox());
		});
		if (car == null) return;
		car.asked = p -> deal(stand, p);
		rides.add(new Ride(stand, car));
		sound(level, middle, named("lockout:boeller.arrive"), 2, 1);
	}

	private void deal(Stand stand, ServerPlayer player) {
		if (!(stand.seller instanceof Trader seller) || left() <= PACKS) return;
		// The first ones are a sample.
		if (gifted.add(player.getUUID())) {
			Gifts.hand(player, Boeller.make(Boeller.Kind.LIL_POP, 3, ""));
			sound(player, SoundEvents.ITEM_PICKUP, 1, 0.8F);
			speak(seller, "gift");
			say(player, "hint");
		}
		Deal deal = deals.computeIfAbsent(player.getUUID(), id -> new Deal(seller, player));
		deal.setTradingPlayer(player);
		deal.openTradingScreen(player, Component.translatable("event.lockout.silvester.shop"), 1);
	}

	@Override
	protected void tick() {
		if (time < LAPSE && every(4)) each(p -> sound(p, SoundEvents.NOTE_BLOCK_HAT.value(), 0.3F, time % 8 == 0 ? 1 : 1.3F));
		if (time == LAPSE) midnight();
		if (time > LAPSE && time % 34 == 0) each(p -> {
			if (random.nextInt(3) > 0) rocket(p, 26 + random.nextInt(22));
		});
		for (Stand stand : stands.values()) {
			if (!(stand.seller instanceof Trader seller) || seller.isRemoved()) continue;
			int t = time - stand.since;
			if (t == 16) speak(seller, "hello" + random.nextInt(2));
			if (t == 130) speak(seller, "legal");
			if (t > 200 && t % 240 == 0 && left() > PACKS + 60) speak(seller, "call" + random.nextInt(4));
			if (left() == PACKS) {
				deals.values().forEach(d -> {
					if (d.customer instanceof ServerPlayer p && d.seller == seller) p.closeContainer();
				});
				speak(seller, "bye");
			}
			if (left() > WALKS && seller.position().distanceToSqr(stand.spot) > 0.04) seller.teleportTo(stand.spot.x, stand.spot.y, stand.spot.z);
			// Without a car all that is left is a cloud of smoke.
			if (left() == 40 && rides.stream().noneMatch(r -> r.stand == stand)) {
				farParticles(stand.level, ParticleTypes.CAMPFIRE_COSY_SMOKE, seller.position().add(0, 1, 0), 60, 0.5, 0.02);
				sound(seller, named("lockout:boeller.lil_pop"), 1.5F, 1);
				seller.discard();
			}
		}
		rides.forEach(this::ride);
	}

	/** Boot, door, engine, gone. */
	private void ride(Ride ride) {
		Corsa car = ride.car;
		if (car.isRemoved() || !(ride.stand.seller instanceof Trader seller)) return;
		int left = left();
		if (left == WALKS + 12) {
			car.boot(false);
			sound(car, named("lockout:boeller.boot"), 1, 1);
			seller.swing(net.minecraft.world.InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, true);
		}
		if (left <= WALKS && left > SITS && !seller.isPassenger()) {
			// Around the corner of the car and to the door of the driver.
			seller.busy = true;
			seller.setNoAi(true);
			Vec3 corner = car.point(-1.35, 0, -1.6), door = car.point(-1.25, 0, 0.15);
			Vec3 goal = left > SITS + 34 ? corner : door, way = goal.subtract(seller.position()).multiply(1, 0, 1);
			double step = Math.min(way.length(), 0.13);
			if (step > 0.01) {
				Vec3 next = seller.position().add(way.normalize().scale(step));
				seller.setPos(next.x, seller.getY(), next.z);
				seller.face((float) Math.toDegrees(Math.atan2(-way.x, way.z)));
			}
			if (left == SITS + 16) {
				car.door(true);
				sound(car, named("lockout:boeller.door_open"), 1, 1);
			}
		}
		if (left == SITS) seller.startRiding(car, true, true);
		if (left == SITS - 8) {
			car.door(false);
			sound(car, named("lockout:boeller.door"), 1, 1);
		}
		if (left == STARTS) {
			car.start();
			sound(car, named("lockout:boeller.engine"), 2, 1);
		}
		if (left == DRIVES + 4) sound(car, named("lockout:boeller.horn"), 2, 1);
		if (left == DRIVES) sound(car, named("lockout:boeller.tires"), 1.5F, 1);
		if (left < DRIVES) car.drive((ServerLevel) car.level());
		else if (car.runs()) {
			Vec3 pipe = car.point(-0.6, 0.25, -2);
			particles((ServerLevel) car.level(), ParticleTypes.SMOKE, pipe, 2, 0.06, 0.01);
		}
	}

	@Override
	protected void stop() {
		if (time < LAPSE) WorldEvents.normalClock(match.server);
		super.stop();
	}

	static List<EventDef> list() {
		Catalog.Group g = new Catalog.Group("loot");
		g.add("silvester", "lockout:noise_complaint", "good", 3, 90, 1.4, "place clock", Scene::grounded, Silvester::new);
		return g.list;
	}
}
