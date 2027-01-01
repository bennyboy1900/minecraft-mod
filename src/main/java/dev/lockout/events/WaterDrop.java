package dev.lockout.events;

import dev.lockout.game.Marks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** 150 blocks up, and one item that can save you. Which one is luck. */
final class WaterDrop extends Run {
	private static final int HEIGHT = 150;
	private static final List<Item> CLUTCHES = List.of(Items.WATER_BUCKET, Items.OAK_BOAT, Items.SLIME_BLOCK, Items.LADDER, Items.COBWEB, Items.HAY_BLOCK, Items.POWDER_SNOW_BUCKET, Items.ENDER_PEARL);
	private static final Map<Item, Block> TRACES = Map.of(Items.WATER_BUCKET, Blocks.WATER, Items.SLIME_BLOCK, Blocks.SLIME_BLOCK, Items.LADDER, Blocks.LADDER,
			Items.COBWEB, Blocks.COBWEB, Items.HAY_BLOCK, Blocks.HAY_BLOCK, Items.POWDER_SNOW_BUCKET, Blocks.POWDER_SNOW);

	private static final class Fall {
		Item item;
		boolean flying;
		BlockPos landed;
		int at;
	}

	private final Map<UUID, Fall> falls = new HashMap<>();

	@Override
	protected void warn(int left) {
		if (left % 20 == 0) each(p -> {
			sound(p, SoundEvents.NOTE_BLOCK_PLING.value(), 1, 2 - left / 100F);
			particles(p.level(), ParticleTypes.END_ROD, p.position(), 20, 0.5, 0.15);
		});
	}

	@Override
	protected void start() {
		each(p -> {
			Inventory inv = p.getInventory();
			int slot = inv.getSelectedSlot();
			int free = inv.getItem(slot).isEmpty() ? slot : inv.getFreeSlot();
			if (free < 0 || !p.level().canSeeSky(p.blockPosition().above())) return;
			Fall fall = new Fall();
			fall.item = choose(CLUTCHES);
			falls.put(p.getUUID(), fall);
			ItemStack clutch = new ItemStack(fall.item);
			clutch.set(Marks.BORROWED, true);
			if (free != slot) inv.setItem(free, inv.getItem(slot));
			inv.setItem(slot, clutch);
			p.stopRiding();
			p.teleportTo(p.level(), p.getX(), p.getY() + HEIGHT, p.getZ(), Set.of(), p.getYRot(), 60, true);
			p.fallDistance = 0;
			hardLanding(p);
			sound(p, SoundEvents.PLAYER_TELEPORT, 1, 0.7F);
			show(p, "blink", new CompoundTag());
			p.sendOverlayMessage(net.minecraft.network.chat.Component.translatable("event.lockout.waterdrop.item", clutch.getHoverName()).withColor(0xFFC83D));
		});
	}

	@Override
	protected void tick(ServerPlayer p) {
		Fall fall = falls.get(p.getUUID());
		if (fall == null || fall.landed != null) {
			if (fall != null && time - fall.at == 50) sweep(p, fall);
			return;
		}
		if (!fall.flying) {
			fall.flying = time > 10 && !p.onGround();
			return;
		}
		if (every(6)) sound(p, SoundEvents.PHANTOM_FLAP, 0.4F, 0.6F);
		boolean soft = p.isInWater() || p.isPassenger() || p.onClimbable() || p.getInBlockState().is(Blocks.COBWEB) || p.getInBlockState().is(Blocks.POWDER_SNOW);
		if (!soft && !p.onGround()) return;
		fall.landed = p.blockPosition();
		fall.at = time;
		if (!used(p, fall)) {
			fall.landed = null;
			crash(p);
			fall.landed = p.blockPosition();
			return;
		}
		particles(p.level(), ParticleTypes.TOTEM_OF_UNDYING, p.position(), 90, 0.9, 0.4);
		passed(p);
	}

	/** The item is gone or has become an empty bucket. */
	private static boolean used(ServerPlayer p, Fall fall) {
		Inventory inv = p.getInventory();
		for (int i = 0; i < inv.getContainerSize(); i++) if (inv.getItem(i).is(fall.item) && Marks.borrowed(inv.getItem(i))) return false;
		return true;
	}

	/** Takes back what the item left in the world. */
	private void sweep(ServerPlayer p, Fall fall) {
		if (!used(p, fall)) return;
		Block trace = TRACES.get(fall.item);
		if (trace != null) for (BlockPos pos : BlockPos.betweenClosed(fall.landed.offset(-3, -3, -3), fall.landed.offset(3, 3, 3))) {
			BlockState state = p.level().getBlockState(pos);
			if (state.is(trace) && (trace != Blocks.WATER || state.getFluidState().isSource() && pos.getY() >= surfaceBelow(p, pos))) p.level().setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
		}
		if (fall.item == Items.OAK_BOAT) p.level().getEntitiesOfClass(AbstractBoat.class, p.getBoundingBox().inflate(6), b -> b.tickCount < 300).forEach(b -> {
			b.ejectPassengers();
			b.discard();
		});
	}

	/** Only water that stands on the ground was poured, a lake lies in it. */
	private static int surfaceBelow(ServerPlayer p, BlockPos pos) {
		return p.level().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.OCEAN_FLOOR, pos.getX(), pos.getZ());
	}

	@Override
	protected float damageTaken(ServerPlayer player, DamageSource source, float amount) {
		Fall fall = falls.get(player.getUUID());
		if (fall == null || !source.is(DamageTypeTags.IS_FALL)) return amount;
		// Hay only softens a fall from this height, that has to count.
		if (fall.landed == null && player.level().getBlockState(under(player)).is(Blocks.HAY_BLOCK)) return Math.min(amount, 4);
		return fall.landed == null ? splat(player, amount) : amount;
	}

	@Override
	protected boolean falls(ServerPlayer player) {
		Fall fall = falls.get(player.getUUID());
		return fall != null && fall.flying && fall.landed == null;
	}

	@Override
	protected void stop() {
		for (ServerPlayer p : match.online()) {
			Fall fall = falls.get(p.getUUID());
			if (fall != null && fall.landed != null && time - fall.at < 50) sweep(p, fall);
			Inventory inv = p.getInventory();
			for (int i = 0; i < inv.getContainerSize(); i++) if (Marks.borrowed(inv.getItem(i)) && !inv.getItem(i).is(Items.FISHING_ROD) && !inv.getItem(i).is(Marks.PORTAL_GUN)) inv.setItem(i, ItemStack.EMPTY);
			softLanding(p, 200);
		}
	}
}
