package dev.lockout.events;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Interaction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** It burns all around, and in front of every fire stands an extinguisher. Whoever puts them all out gets things for fire and lava. */
final class FireDrill extends Run {
	private static final class Site {
		ServerLevel level;
		BlockPos middle;
		final List<BlockPos> spots = new ArrayList<>();
		Entity bottle, hand;
		ItemStack stack;
		boolean out;
	}

	private static final List<String> EXTRAS = List.of("lava_bucket 1", "fire_charge 6", "blaze_rod 2", "magma_cream 3");
	private final List<Site> sites = new ArrayList<>();
	private final Set<UUID> equipped = new HashSet<>();
	private int before = -1;
	private boolean done;

	@Override
	protected void start() {
		int each = players().size() == 1 ? 4 : 2;
		for (ServerPlayer p : players()) for (int i = 0; i < each; i++) site(p);
		if (sites.isEmpty()) endNow();
	}

	private void site(ServerPlayer player) {
		ServerLevel level = player.level();
		for (int attempt = 0; attempt < 12; attempt++) {
			BlockPos spot = spot(level, player.blockPosition(), 6, 15);
			if (spot == null || sites.stream().anyMatch(s -> s.level == level && s.middle.closerThan(spot, 7)) || players().stream().anyMatch(p -> p.level() == level && p.blockPosition().closerThan(spot, 4.5))) continue;
			Site site = new Site();
			site.level = level;
			site.middle = spot;
			for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) {
				if (x * x + z * z > 5) continue;
				BlockPos pos = ground(level, spot.getX() + x, spot.getZ() + z, spot.getY(), 1, 1);
				if (pos != null && level.getBlockState(pos).canBeReplaced()) site.spots.add(pos);
			}
			if (site.spots.size() < 6) continue;
			for (BlockPos pos : site.spots) if (random.nextFloat() < 0.75F) burn(site, pos);
			// On the side everybody comes from.
			Vec3 way = player.position().subtract(center(spot)).multiply(1, 0, 1).normalize(), at = center(spot).add(way.scale(3.4));
			BlockPos foot = ground(level, (int) Math.floor(at.x), (int) Math.floor(at.z), spot.getY(), 3, 3);
			if (foot != null) at = new Vec3(at.x, foot.getY(), at.z);
			site.stack = Hardware.fresh(Hardware.EXTINGUISHER, random);
			site.bottle = Props.itemDisplay(level, "lockout:extinguisher", at, 1);
			site.bottle.getSlot(0).set(site.stack.copy());
			site.bottle.setYRot((float) Math.toDegrees(Math.atan2(-way.x, way.z)));
			site.bottle.setGlowingTag(true);
			adopt(site.bottle);
			Vec3 place = at;
			site.hand = spawn(EntityTypes.INTERACTION, level, at, (Interaction e) -> {
				e.setWidth(0.9F);
				e.setHeight(1.3F);
				e.snapTo(place.x, place.y, place.z, 0, 0);
			});
			sites.add(site);
			sound(level, center(spot), SoundEvents.FIRECHARGE_USE, 1.6F, 0.8F);
			particles(level, ParticleTypes.LAVA, center(spot).add(0, 0.6, 0), 20, 0.8, 0.1);
			return;
		}
	}

	/** Fire that never gets the idea to go anywhere: nobody loses a house to this. */
	private void burn(Site site, BlockPos pos) {
		if (site.level.getBlockState(pos).getBlock() instanceof BaseFireBlock) return;
		place(site.level, pos, BaseFireBlock.getState(site.level, pos), left() + 5);
		site.level.getBlockTicks().clearArea(new BoundingBox(pos));
	}

	private static List<BlockPos> burning(Site site) {
		return site.spots.stream().filter(p -> site.level.getBlockState(p).getBlock() instanceof BaseFireBlock).toList();
	}

	@Override
	protected void tick() {
		int left = 0;
		for (Site site : sites) {
			if (site.out) continue;
			List<BlockPos> fires = burning(site);
			if (fires.isEmpty()) {
				site.out = true;
				Vec3 at = center(site.middle);
				particles(site.level, ParticleTypes.CAMPFIRE_COSY_SMOKE, at.add(0, 0.4, 0), 12, 0.8, 0.02);
				particles(site.level, ParticleTypes.HAPPY_VILLAGER, at.add(0, 1, 0), 20, 1.2, 0);
				sound(site.level, at, SoundEvents.PLAYER_LEVELUP, 1, 1.6F);
				continue;
			}
			left++;
			// Whoever only does half the job starts again.
			if (every(45) && fires.size() < site.spots.size()) burn(site, choose(site.spots));
			if (every(4)) {
				Vec3 at = center(choose(fires));
				farParticles(site.level, ParticleTypes.CAMPFIRE_SIGNAL_SMOKE, at.add(0, 1, 0), 1, 0.3, 0.01);
				particles(site.level, ParticleTypes.FLAME, at.add(0, 0.5, 0), 3, 0.3, 0.03);
			}
			if (every(25)) sound(site.level, center(site.middle), SoundEvents.FIRE_AMBIENT, 1.4F, 0.9F);
		}
		if (left != before) {
			before = left;
			int rest = left, out = sites.size() - left;
			each(p -> gauge(p, out, sites.size()));
			if (out > 0) each(p -> say(p, rest == 0 ? "done" : "left", rest));
			points();
		}
		if (left > 0 || sites.isEmpty() || done) return;
		done = true;
		each(p -> {
			mode.succeeded(p);
			Gifts.hand(p, new ItemStack(Items.FLINT_AND_STEEL));
			ItemStack potion = new ItemStack(Items.POTION);
			potion.set(DataComponents.POTION_CONTENTS, new PotionContents(Potions.LONG_FIRE_RESISTANCE));
			Gifts.hand(p, potion);
			ItemStack splash = new ItemStack(Items.SPLASH_POTION);
			splash.set(DataComponents.POTION_CONTENTS, new PotionContents(Potions.FIRE_RESISTANCE));
			Gifts.hand(p, splash);
			Gifts.hand(p, Gifts.parse(Gifts.pick(EXTRAS, random)));
			sound(p, SoundEvents.VAULT_EJECT_ITEM, 1, 1);
			particles(p.level(), ParticleTypes.HAPPY_VILLAGER, p.position().add(0, 1, 0), 24, 0.6, 0);
		});
		endNow();
	}

	/** The way to what still burns, for the marks on the screen. */
	private void points() {
		ListTag list = new ListTag();
		for (Site s : sites) if (!s.out) list.add(at(center(s.middle)));
		data.put("fires", list);
		match.markDirty();
	}

	@Override
	protected void tick(ServerPlayer player) {
		// Running into it is enough for the first one.
		if (equipped.contains(player.getUUID())) return;
		for (Site s : sites) if (s.hand != null && s.level == player.level() && s.hand.position().distanceTo(player.position()) < 1.3) {
			grab(player, s);
			return;
		}
	}

	@Override
	protected void interact(ServerPlayer player, Entity entity, ItemStack used) {
		if (!equipped.contains(player.getUUID())) for (Site s : sites) if (s.hand == entity && s.hand != null) {
			grab(player, s);
			return;
		}
	}

	private void grab(ServerPlayer player, Site site) {
		equipped.add(player.getUUID());
		Hardware.take(player, site.stack);
		remove(site);
		// One for everybody is enough. The others go as soon as nobody is without.
		if (players().stream().allMatch(p -> equipped.contains(p.getUUID()))) for (Site s : sites) remove(s);
		say(player, "use");
	}

	private static void remove(Site site) {
		if (site.hand == null) return;
		site.bottle.discard();
		site.hand.discard();
		site.hand = null;
	}

	@Override
	protected void stop() {
		for (Site site : sites) for (BlockPos pos : site.spots) if (match.temp.contains(site.level, pos)) match.temp.back(site.level, pos);
		if (!done && !sites.isEmpty()) match.online().forEach(this::failed);
	}
}
