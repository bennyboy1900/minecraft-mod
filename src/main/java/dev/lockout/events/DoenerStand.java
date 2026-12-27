package dev.lockout.events;

import dev.lockout.quiz.Props;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** A döner stand comes down from the sky. The first one is free, and he only knows one answer to the question of all questions. */
final class DoenerStand extends Booth {
	/** How long it falls. The client draws it until then. */
	private static final int FALL = 30;
	/** How long he works on one. */
	private static final int MAKES = 46;
	private static final double SHARED = 24, NEAR = 7;
	/** Where he stands behind the counter. */
	private static final double PLACE = -0.6;
	/** Where the two menus hang, on the side that the spit leaves free. The first one is on the left. */
	private static final double[] MENUS = {-0.24, -1.62};

	private static final class Plan {
		final ServerLevel level;
		final Site site;
		final int lands;
		final Map<BlockPos, BlockState> blocks = new java.util.LinkedHashMap<>();
		final List<Decor.Piece> pieces = new ArrayList<>();
		Stand stand;

		Plan(ServerLevel level, Site site, int lands) {
			this.level = level;
			this.site = site;
			this.lands = lands;
		}
	}

	private static final class Order {
		final UUID player;
		final ItemStack doener;
		final Stand stand;
		int left = MAKES;

		Order(UUID player, ItemStack doener, Stand stand) {
			this.player = player;
			this.doener = doener;
			this.stand = stand;
		}
	}

	private final List<Plan> plans = new ArrayList<>();
	private final List<Order> orders = new ArrayList<>();
	private final Map<UUID, ItemStack> prices = new HashMap<>();
	private final Set<UUID> served = new HashSet<>();

	DoenerStand() {
		super(2);
	}

	@Override
	protected void join(ServerPlayer player) {
		ServerLevel level = player.level();
		for (Plan plan : plans) if (plan.level == level && plan.site.point(0, 0, 0).distanceTo(player.position()) < SHARED && (plan.stand == null || !plan.stand.seller.isRemoved())) return;
		if (near(player, SHARED) != null) return;
		Site site = site(player);
		if (site == null) {
			// No room for a stand here, so he comes on foot.
			BlockPos spot = spot(player, 2, 6);
			Vec3 at = spot == null ? player.position() : center(spot);
			stands.put(UUID.randomUUID(), seller(level, at, player.getYRot() + 180));
			return;
		}
		Plan plan = new Plan(level, site, time + FALL);
		design(plan);
		plans.add(plan);
		sound(level, site.point(0, 2, 0), named("lockout:doener.falling"), 2, 1);
		tell();
	}

	private Stand seller(ServerLevel level, Vec3 at, float yaw) {
		Trader seller = spawn(Trader.DOENERMANN, level, at, s -> {
			s.setPermanentlyInvulnerable(true);
			s.setNoAi(false);
			ItemStack knife = new ItemStack(Items.STICK);
			knife.set(DataComponents.ITEM_MODEL, dev.lockout.Lockout.id("doener_knife"));
			s.setItemSlot(EquipmentSlot.MAINHAND, knife);
			s.snapTo(at.x, at.y, at.z, yaw, 0);
			s.face(yaw);
		});
		Stand stand = new Stand(seller, level, at);
		if (seller != null) seller.asked = p -> open(stand, p);
		return stand;
	}

	/** Red and white, white tiles, and a counter with the spit next to it. The menus hang next to the spit. */
	private void design(Plan plan) {
		BlockState air = state("air"), red = state("red_concrete"), white = state("white_concrete"), tile = state("quartz_bricks"), dark = state("gray_concrete"), counter = state("smooth_quartz"), post = state("iron_bars"), lamp = state("sea_lantern");
		Site site = plan.site;
		for (int x = -2; x <= 2; x++) {
			for (int z = -2; z <= 1; z++) {
				if (z < 1) plan.blocks.put(site.at(x, -1, z), (x + z) % 2 == 0 ? white : dark);
				for (int y = 0; y <= 4; y++) {
					BlockState block = z == 1 ? air
							: y == 4 ? z == -1 && Math.abs(x) == 1 ? lamp : x % 2 == 0 ? red : white
							: z == -2 ? y == 1 ? red : tile
							: Math.abs(x) == 2 && y == 0 || z == 0 && y == 0 || z == -1 && x == 1 && y == 0 ? counter
							: Math.abs(x) == 2 && z == 0 ? post
							: air;
					plan.blocks.put(site.at(x, y, z), block);
				}
			}
		}
		plan.pieces.add(awning(site, 0xC8281E, 0xFFFFFF));
		plan.pieces.add(piece(site, "stand_sign_doener", 0, 5.24, 0.63, 1.25, true));
		plan.pieces.add(piece(site, "stand_counter_doener", 0, 0.833, 0.52, 5 / 3.0, false));
		plan.pieces.add(piece(site, "stand_case", -0.5, 1.425, 0.14, 0.85, false));
		plan.pieces.add(piece(site, "stand_bottles", 1.5, 1.27, 0.2, 0.55, false));
		for (double x : MENUS) plan.pieces.add(piece(site, "stand_menu_doener", x, MENU, -1.43, 1, true));
	}

	private void write(Plan plan) {
		List<Component> first = new ArrayList<>(), second = new ArrayList<>();
		for (String part : Doener.MEATS) first.add(entry(part));
		first.add(Component.empty());
		first.add(Component.translatable("lockout.doener.sauces").withStyle(s -> s.withBold(true).withColor(0xC8281E)));
		for (int i = 0; i < Doener.EXTRAS.size(); i++) (i < Doener.SAUCES ? second : first).add(entry(Doener.EXTRAS.get(i)));
		menu(plan.level, plan.site, MENUS[0], Component.translatable("lockout.doener.meat").withColor(0xFFFFFF), first, 0.66, true);
		menu(plan.level, plan.site, MENUS[1], Component.translatable("lockout.doener.extras").withColor(0xFFFFFF), second, 0.72, true);
		easel(plan.level, plan.site, -1.9, 1.25, 1.1, List.of(Component.translatable("lockout.stand.doener.free0").withColor(0xF4EFE6), Component.translatable("lockout.stand.doener.free1").withColor(0xFFC83D)), 0.5);
	}

	private static Component entry(String part) {
		return Component.empty().append(Decor.icon(part)).append(Component.literal(" ").append(Doener.name(part)).withColor(0x3B2A20));
	}

	/** What the client needs to draw the falling stand and the spit, which goes on turning. */
	private void tell() {
		ListTag list = new ListTag();
		int begin = match.runningTicks() - time;
		for (Plan plan : plans) {
			CompoundTag tag = at(plan.site.point(1, 1, -1.15));
			tag.putFloat("yaw", plan.site.front().toYRot());
			tag.putInt("lands", begin + plan.lands);
			if (time < plan.lands) {
				ListTag blocks = new ListTag();
				plan.blocks.forEach((pos, state) -> {
					if (!state.isAir()) blocks.add(StringTag.valueOf(pos.getX() + " " + pos.getY() + " " + pos.getZ() + " " + BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath()));
				});
				tag.put("blocks", blocks);
				ListTag pieces = new ListTag();
				plan.pieces.forEach(p -> pieces.add(p.save()));
				tag.put("pieces", pieces);
			}
			list.add(tag);
		}
		data.put("stands", list);
		match.markDirty();
	}

	private void land(Plan plan) {
		ServerLevel level = plan.level;
		Site site = plan.site;
		float yaw = site.front().toYRot();
		Stand stand = plan.stand = seller(level, site.point(PLACE, 0, -1), yaw);
		stand.room = site.room();
		stands.put(UUID.randomUUID(), stand);
		plan.blocks.forEach((pos, state) -> {
			if (pos.getY() >= site.counter().getY() || !level.getBlockState(pos).hasBlockEntity()) put(stand, pos, state);
		});
		// Whoever stood there has to step aside.
		for (ServerPlayer p : players()) if (p.level() == level && p.getBoundingBox().intersects(stand.room)) {
			Vec3 out = site.point(0, 0, 2.6);
			p.teleportTo(out.x, p.getY(), out.z);
		}
		int[] samples = {0, 0b111000011, 1, 0b010110101};
		for (int i = 0; i < 2; i++) {
			Entity display = Props.itemDisplay(level, "lockout:doener", site.point(-1.62 + 2.24 * i, 1.28, 0.1), 0.55);
			display.setYRot(yaw + 180 + (i == 0 ? 14 : -10));
			display.getSlot(0).set(Doener.make(samples[2 * i], samples[2 * i + 1], ""));
			adopt(display);
		}
		clearSign(stand, site);
		for (Decor.Piece piece : plan.pieces) adopt(Decor.spawn(level, piece));
		write(plan);
		Vec3 middle = site.point(0, 0.2, 0);
		sound(level, middle, named("lockout:doener.land"), 2.5F, 1);
		farParticles(level, ParticleTypes.CLOUD, middle, 90, 2, 0.08);
		farParticles(level, dust(level.getBlockState(site.at(0, -1, 1))), middle, 120, 2, 0.2);
		CompoundTag shake = at(middle);
		shake.putDouble("size", 7);
		showAll("wave", shake);
		tell();
	}

	@Override
	protected void tick() {
		for (Plan plan : plans) if (time == plan.lands) land(plan);
		for (Stand stand : new HashSet<>(stands.values())) {
			if (!(stand.seller instanceof Trader seller) || seller.isRemoved()) continue;
			int t = time - stand.since;
			if (t == 14) speak(seller, "hello" + random.nextInt(3));
			if (t % 260 == 200 && orders.isEmpty() && left() > 120) speak(seller, "call" + random.nextInt(4));
			if (left() == 70) speak(seller, "bye");
			if (seller.position().distanceToSqr(stand.spot) > 0.04) seller.teleportTo(stand.spot.x, stand.spot.y, stand.spot.z);
			if (t % 90 == 1 && stand.room != null) sound(stand.level, stand.spot, named("lockout:doener.sizzle"), 0.5F, 1);
			boolean cuts = orders.stream().anyMatch(o -> o.stand == stand && o.left > 12), serves = !cuts && orders.stream().anyMatch(o -> o.stand == stand);
			// In between he cuts a little, so that the meat does not burn.
			boolean bored = stand.room != null && orders.isEmpty() && t % 180 > 120 && t % 180 < 158;
			seller.busy = cuts || bored;
			if (seller.busy) {
				Vec3 spit = plans.stream().filter(p -> p.stand == stand).findFirst().map(p -> p.site.point(1, 0, -1.15)).orElse(seller.position().add(seller.getLookAngle()));
				Vec3 way = spit.subtract(seller.position());
				seller.face((float) Math.toDegrees(Math.atan2(-way.x, way.z)));
				if (time % 9 == 0) {
					sound(seller, named("lockout:doener.cut"), 0.7F, 0.9F + random.nextFloat() * 0.3F);
					if (stand.room != null) particles(stand.level, new net.minecraft.core.particles.ItemParticleOption(ParticleTypes.ITEM, Items.COOKED_BEEF), spit.add(0, 1.6, 0), 5, 0.12, 0.03);
				}
			}
			seller.act(cuts || bored ? Trader.CUTS : serves ? Trader.SERVES : Trader.NOTHING);
		}
		for (Order order : List.copyOf(orders)) {
			if (--order.left > 0) continue;
			orders.remove(order);
			ServerPlayer player = match.server.getPlayerList().getPlayer(order.player);
			if (player == null) continue;
			Gifts.hand(player, order.doener);
			sound(player, SoundEvents.ITEM_PICKUP, 1, 0.8F);
			String rare = Doener.rare(order.doener);
			speak(order.stand.seller, rare.isEmpty() ? "done" + random.nextInt(3) : rare);
			if (!rare.isEmpty()) {
				sound(player, SoundEvents.PLAYER_LEVELUP, 1, 1.2F);
				particles(player.level(), ParticleTypes.FIREWORK, player.position().add(0, 1, 0), 40, 0.4, 0.15);
			}
		}
	}

	private void open(Stand stand, ServerPlayer player) {
		if (!prices.containsKey(player.getUUID())) prices.put(player.getUUID(), Pockets.price(player, 1, random));
		CompoundTag tag = new CompoundTag();
		if (served.contains(player.getUUID())) {
			ItemStack price = prices.get(player.getUUID());
			// What was in the pockets a minute ago may be gone.
			if (player.getInventory().countItem(price.getItem()) < price.getCount()) prices.put(player.getUUID(), price = Pockets.price(player, 1, random));
			tag.putString("item", BuiltInRegistries.ITEM.getKey(price.getItem()).toString());
			tag.putInt("count", price.getCount());
		}
		tag.putInt("seller", stand.seller.getId());
		show(player, "doener_menu", tag);
	}

	@Override
	protected boolean useBlock(ServerPlayer player, BlockPos pos) {
		for (Stand stand : stands.values()) if (stand.level == player.level() && stand.blocks.contains(pos)) {
			if (!player.isShiftKeyDown() && stand.spot.distanceTo(player.position()) < NEAR) open(stand, player);
			return true;
		}
		return false;
	}

	@Override
	protected void action(ServerPlayer player, String what, int value) {
		Stand stand = near(player, NEAR);
		if (stand == null) return;
		switch (what) {
			case "doener_ask" -> speak(stand.seller, "hot");
			case "doener_no" -> speak(stand.seller, "no" + random.nextInt(3));
			case "doener" -> {
				if (orders.stream().anyMatch(o -> o.player.equals(player.getUUID()))) return;
				ItemStack price = prices.get(player.getUUID());
				if (!served.add(player.getUUID()) && (price == null || !Pockets.pay(player, price))) {
					say(player, "poor");
					return;
				}
				prices.remove(player.getUUID());
				// There is only one answer.
				orders.add(new Order(player.getUUID(), Doener.make(value & 3, value >> 2 & (1 << Doener.EXTRAS.size()) - 1 | Doener.HOT, Doener.luck(random)), stand));
				speak(stand.seller, "yes");
			}
			default -> {
			}
		}
	}

	/** Whatever has been paid for is handed out. */
	@Override
	protected void leave(ServerPlayer player) {
		for (Order order : List.copyOf(orders)) if (order.player.equals(player.getUUID())) {
			orders.remove(order);
			Gifts.hand(player, order.doener);
		}
	}

	@Override
	protected void stop() {
		players().forEach(this::leave);
		super.stop();
	}

	static List<EventDef> list() {
		Catalog.Group g = new Catalog.Group("loot");
		g.add("doener_stand", "lockout:doener", "good", 3, 90, 1.4, "place", Scene::grounded, DoenerStand::new);
		return g.list;
	}
}
