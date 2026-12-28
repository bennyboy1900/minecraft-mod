package dev.lockout.events;

import dev.lockout.game.Marks;
import dev.lockout.game.Match;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Shields that slide down hills with their owner on top. The event hands them out, and they stay like that for good. */
final class ShieldSurf extends Run {
	private final Set<UUID> given = new HashSet<>();

	static List<EventDef> list() {
		Catalog.Group g = new Catalog.Group("mechanics");
		g.add("shield_surf", "shield", "good", 3, 60, 1.2, "speed", s -> true, ShieldSurf::new);
		return g.list;
	}

	@Override
	protected void join(ServerPlayer p) {
		if (!given.add(p.getUUID())) return;
		boolean any = false;
		Inventory inv = p.getInventory();
		for (int i = 0; i < inv.getContainerSize(); i++) any |= bless(inv.getItem(i));
		if (!any) {
			ItemStack shield = new ItemStack(Items.SHIELD);
			bless(shield);
			// It works in either hand, and this one is usually empty.
			if (p.getOffhandItem().isEmpty()) p.setItemInHand(InteractionHand.OFF_HAND, shield);
			else Hardware.take(p, shield);
		}
		p.inventoryMenu.broadcastChanges();
		sound(p, SoundEvents.ARMOR_EQUIP_IRON, 1, 1.2F);
		sound(p, SoundEvents.PLAYER_LEVELUP, 0.5F, 1.5F);
		particles(p.level(), ParticleTypes.WAX_OFF, p.position().add(0, 1, 0), 24, 0.5, 4);
	}

	/** One that slides, without the event. */
	static ItemStack shield() {
		ItemStack shield = new ItemStack(Items.SHIELD);
		bless(shield);
		return shield;
	}

	private static boolean bless(ItemStack stack) {
		if (!stack.is(Items.SHIELD) || Marks.borrowed(stack) || Marks.locked(stack)) return false;
		if (stack.has(Marks.SURF)) return true;
		stack.set(Marks.SURF, true);
		ItemLore lore = stack.getOrDefault(DataComponents.LORE, ItemLore.EMPTY);
		for (int i = 0; i < 2; i++) {
			int color = i == 0 ? 0x7FD8FF : 0xB9B4C4;
			lore = lore.withLineAdded(Component.translatable("event.lockout.shield_surf.lore" + i).withStyle(s -> s.withItalic(false).withColor(color)));
		}
		stack.set(DataComponents.LORE, lore);
		return true;
	}

	/** Everybody who is on a shield, whether the event is still running or not. */
	static final class Riders {
		private final Match match;
		private final Set<UUID> riders = new HashSet<>();

		Riders(Match match) {
			this.match = match;
		}

		private void tell(ServerPlayer p, int what) {
			CompoundTag tag = new CompoundTag();
			tag.putString("id", "shield_surf");
			tag.putString("what", "surf");
			tag.putInt("entity", p.getId());
			tag.putInt("value", what);
			match.effect("event", tag);
		}

		/** @return true if that was meant for one of these */
		boolean action(ServerPlayer p, String what, int value) {
			if (!what.equals("surf")) return false;
			if (value == Board.OFF) leave(p);
			else if (ready(p)) {
				boolean fresh = riders.add(p.getUUID());
				Board.set(p, true);
				p.stopUsingItem();
				if (fresh || value != Board.ON) tell(p, value);
			} else tell(p, Board.OFF);
			return true;
		}

		private static boolean ready(ServerPlayer p) {
			return p.isAlive() && !p.isSpectator() && !p.isPassenger() && !p.isFallFlying() && Board.hand(p) != null;
		}

		private void leave(ServerPlayer p) {
			Board.set(p, false);
			if (riders.remove(p.getUUID())) tell(p, Board.OFF);
		}

		boolean rides(ServerPlayer p) {
			return Board.on(p);
		}

		/** The shield takes most of it, but nobody survives everything. */
		float fall(ServerPlayer p, float amount) {
			return rides(p) ? Math.max(0, amount - 6) * 0.5F : amount;
		}

		void tick() {
			if (riders.isEmpty()) return;
			for (ServerPlayer p : match.online()) {
				if (!riders.contains(p.getUUID())) continue;
				if (!ready(p)) {
					leave(p);
					continue;
				}
				// Over water and lava nothing ends a fall for the game.
				if (p.getKnownMovement().y > -0.08 && !p.level().getFluidState(BlockPos.containing(p.getX(), p.getY() - 0.3, p.getZ())).isEmpty()) p.resetFallDistance();
				// For those who have just come close enough to see it.
				if (match.runningTicks() % 20 == 0) tell(p, Board.ON);
			}
			riders.removeIf(id -> match.server.getPlayerList().getPlayer(id) == null);
		}

		void clear() {
			riders.clear();
			Board.clear(false);
		}
	}
}
